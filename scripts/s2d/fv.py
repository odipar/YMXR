"""Copy from frame's frame-time work on the plain map core, ticks fired between
play calls as -ticked fires them: per frame the frame values the frame writes
(all, and those of a register a copy record reads), the CX immediates, the
vectors, W4 and W5 of the handlers of a target of a sync, and the hits of the
copy routines. usage: [ABS=1] fv.py frames tune..."""
import sys, re, struct
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s2d/tools')
from common import *
from unicorn import UC_HOOK_CODE, UC_HOOK_MEM_WRITE
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
ABS = os.environ.get('ABS') == '1'
defs = ['-dYMXR_PCREL=0'] if ABS else []
code, sym = t.build(t.switched(defs, lookup=True))
lst = D + '/work/map%s.lst' % ('abs' if ABS else '')
if not os.path.exists(lst):
    os.system('rmac -m68000 -fr -l%s -i%s/68k %s -dYMXR_MAP=1 -o %s/work/x.bin %s/68k/YMXR.S'
              % (lst, TREE, ' '.join(defs), D, TREE))
labels, glob = {}, None
for line in open(lst):
    m = re.match(r'\s*\d+\s+([0-9A-F]{8})\s+[0-9A-F]*\s+([.A-Za-z_][\w.]*):', line)
    if not m:
        continue
    addr, name = int(m.group(1), 16), m.group(2)
    if name.startswith('.'):
        if glob:
            labels.setdefault(glob + name, addr)
    else:
        glob = name
        labels.setdefault(name, addr)
def S(n):
    return t.CODE + labels.get(n, sym.get(n))
FV = S('ymxr_fv'); STRIDE = sym['FV_STRIDE']
CX0 = S('ymxr_cx0'); CXS = sym['ymxr_cx1'] - sym['ymxr_cx0']
WANT = ['ymxr_cread', 'ymxr_cxon.col', 'ymxr_copystart', 'ymxr_copylook', 'ymxr_scopy',
        'ymxr_ssel.copy', 'ymxr_ssel.start', 'ymxr_sfirst', 'ymxr_ssync', 'ymxr_syncreset']
at = {S(n): n for n in WANT if (n in labels or n in sym)}
CSOME = S('ymxr_csome'); CSZ = sym['ymxr_csome2'] - sym['ymxr_csome']
for k in range(4):
    at[CSOME + k * CSZ + 12] = 'csome-restore'
VECTORS = (0x110, 0x114, 0x120, 0x134)

def synced(m):
    """The handlers of a target of a sync, effects 0 to 3."""
    tab = S('ymxr_at_synced')
    return [tab + struct.unpack('>h', bytes(m.mu.mem_read(tab + 2 * e, 2)))[0] for e in range(4)]

def copied(m, ws, effects):
    """The registers a copy record reads: its columns' places among the frame values."""
    regs = set()
    for e in range(4):
        if not effects >> e & 1:
            continue
        rec = ws + sym['WS_FX'] + e * sym['FX_SIZE']
        shape = m.byte(rec + sym['FX_SHAPE'])
        cols = {0: 1, 4: 1, 7: 1, 2: 2, 5: 2, 8: 2, 3: 3, 6: 3, 9: 3}.get(shape, 0)
        for c in range(cols):
            p = m.long(rec + sym['FX_FIRST'] + 4 * c)
            if FV <= p < FV + 14 * STRIDE and (p - FV) % STRIDE == 0:
                regs.add((p - FV) // STRIDE)
    return regs

def run(path, frames):
    file, _ = t.convert(path, WORK)
    bound = t.bind(file, WORK)
    tune = t.Tune(bound, WORK)
    m = t.Machine(code, sym, bound)
    ws = t.WORK + 0x100
    assert m.call('init', a0=t.FILE, a1=ws) == 0
    c = t.CyclesOn(test_dtx); c.attach(m)
    w4 = set()
    for h in synced(m):
        w4.add(h + sym['TWS_W4'] - (1 << 64)); w4.add(h + sym['TWS_W5'] - (1 << 64))
    cur = {}
    inframe = [True]
    def hook(mu, address, size, data):
        if inframe[0]:
            n = at[address]
            cur[n] = cur.get(n, 0) + 1
    for a in at:
        m.mu.hook_add(UC_HOOK_CODE, hook, begin=a, end=a)
    def write(mu, access, address, size, value, data):
        if not inframe[0]:
            return
        if FV <= address < FV + 14 * STRIDE and (address - FV) % STRIDE == 0:
            cur.setdefault('fvregs', []).append((address - FV) // STRIDE)
        elif CX0 <= address < CX0 + 4 * CXS:
            cur['cx-bytes'] = cur.get('cx-bytes', 0) + size
        elif address in VECTORS:
            cur['vector'] = cur.get('vector', 0) + 1
        elif address in w4:
            cur['w4w5'] = cur.get('w4w5', 0) + 1
    m.mu.hook_add(UC_HOOK_MEM_WRITE, write)
    timers = t.Timers.of_machine(m, tune.effects, t.claims_of(m, ws, sym,
                                                             tune.claim_list is not None))
    timers.apply(m.mfp)
    clocks = t.MFP_CLOCK / tune.rate
    rows = []
    for f in range(frames):
        inframe[0] = True
        cur.clear()
        cp = copied(m, ws, tune.effects)
        c._settle(None); b = c.cycles
        r = m.call('play', a0=ws)
        c._settle(None)
        if r == 0xFFFFFFFF:
            break
        inframe[0] = False
        d = dict(cur)
        d['cycles'] = c.cycles - b
        d['psg'] = len(m.psg)
        regs = d.pop('fvregs', [])
        d['fv'] = len(regs)
        d['fv-copied'] = sum(1 for r_ in regs if r_ in cp | copied(m, ws, tune.effects))
        rows.append(d)
        timers.apply(m.mfp)
        for i in timers.due(clocks):
            m.interrupt(t.TIMER[i]['vector'])
            timers.apply(m.mfp)
    return rows

def summary(rows):
    keys = sorted(set(k for r in rows for k in r))
    out = []
    for k in keys:
        v = [r.get(k, 0) for r in rows]
        out.append('%s %.2f/%d' % (k, sum(v) / len(v), max(v)))
    return ', '.join(out)

if __name__ == '__main__':
    frames = int(sys.argv[1])
    for p in sys.argv[2:]:
        rows = run(p, frames)
        print('%s (%d frames): %s' % (os.path.basename(p), len(rows), summary(rows)))
        sys.stdout.flush()
