"""Halts on the plain core, and the frame's reads of a halted timer's
control register: usage halts.py frames tune...  (MAP=1 for the map core,
ABS=1 for YMXR_PCREL=0)."""
import sys, re, bisect
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3-design/tools')
from common import *
from unicorn import UC_HOOK_CODE, UC_HOOK_MEM_READ, UC_HOOK_MEM_WRITE
defs = (['-dYMXR_PCREL=0'] if os.environ.get('ABS') == '1' else [])
code, sym = t.build(t.switched(defs, lookup=os.environ.get('MAP') == '1'))
HALT = re.compile(r'ymxr_([a-z]+)(\d)_halt$')
halts = {}
for n in sym.text:
    m = HALT.match(n)
    if m:
        halts[t.CODE + sym[n]] = (m.group(1), int(m.group(2)))
labels = sorted((sym[n], n) for n in sym.text if not n.startswith('.'))
addrs = [a for a, _ in labels]
def routine(pc):
    k = bisect.bisect_right(addrs, pc - t.CODE) - 1
    return labels[k][1] if k >= 0 else hex(pc)
CTRL = {0xFFFFFA19: [0], 0xFFFFFA1B: [2], 0xFFFFFA1D: [1, 3]}

def run(path, frames):
    file, bound, tune = info(path)
    m = t.Machine(code, sym, bound)
    if m.call('init', a0=t.FILE, a1=t.WORK + 0x100) != 0:
        return None
    st = dict(halted=[False] * 4, inframe=False, frame=0, nh=0, kinds={}, reads={},
              restart={}, starts=0, ticks=0, first=None)
    def hhook(mu, address, size, data):
        kind, e = halts[address]
        if kind.startswith('l') and kind not in ('lhalt',):
            st['kinds']['look ' + kind] = st['kinds'].get('look ' + kind, 0) + 1
            return
        st['halted'][e] = True
        st['nh'] += 1
        st['kinds'][kind] = st['kinds'].get(kind, 0) + 1
        if st['first'] is None:
            st['first'] = st['frame']
    for a in halts:
        m.mu.hook_add(UC_HOOK_CODE, hhook, begin=a, end=a)
    def mem(mu, access, address, size, value, data):
        if address not in CTRL or not st['inframe']:
            return
        pc = mu.reg_read(t.UC_M68K_REG_PC)
        for e in CTRL[address]:
            if not st['halted'][e]:
                continue
            if access == UC_MEM_WRITE_:
                sel = (value >> (4 if e == 3 else 0)) & 7
                if sel:
                    k = 'select after halt e%d' % e
                    st['restart'][k] = st['restart'].get(k, 0) + 1
                    st['halted'][e] = False
            else:
                k = '%s e%d' % (routine(pc), e)
                st['reads'][k] = st['reads'].get(k, 0) + 1
    m.mu.hook_add(UC_HOOK_MEM_READ | UC_HOOK_MEM_WRITE, mem, begin=0xFFFFFA19, end=0xFFFFFA1D)
    timers = t.Timers.of_machine(m, tune.effects, t.claims_of(
        m, t.WORK + 0x100, sym, tune.claim_list is not None))
    timers.apply(m.mfp)
    clocks = t.MFP_CLOCK / tune.rate
    for f in range(frames):
        st['frame'] = f
        st['inframe'] = True
        r = m.call('play', a0=t.WORK + 0x100)
        st['inframe'] = False
        if r == 0xFFFFFFFF:
            break
        timers.apply(m.mfp)
        for i in timers.due(clocks):
            m.interrupt(t.TIMER[i]['vector'])
            st['ticks'] += 1
            timers.apply(m.mfp)
    return tune, st, f + 1

from unicorn import UC_MEM_WRITE as UC_MEM_WRITE_
if __name__ == '__main__':
    frames = int(sys.argv[1])
    for p in sys.argv[2:]:
        try:
            r = run(p, frames)
        except Exception as e:
            print('%-44s error %s' % (os.path.basename(p)[:44], str(e)[:80]))
            continue
        if r is None:
            print('%-44s init -1' % os.path.basename(p)[:44])
            continue
        tune, st, n = r
        print('%-44s eff %s sync %d frames %d ticks %d halts %d first %s %s' % (
            os.path.basename(p)[:44], format(tune.effects, '08b'), bool(tune.syncs), n,
            st['ticks'], st['nh'], st['first'], st['kinds']))
        if st['reads'] or st['restart']:
            print('      reads after a halt:', st['reads'], st['restart'])
