"""The start of a followed source under a lazy halt: lz.py frames tune
(MAP=1, ABS=1). Runs the plain and the buffered core as rprof does, and
on the buffered core:
- the model's passes (ymxr_bmodel to ymxr_bmodeled) by kind, out of the
  high byte of WS_LEFT at the pass, and their cycles;
- each followed start (EMARK's write of FX_MARK at $E0 or more), and the
  reads of that effect's select by the frame code before the frame writes
  it, while the start is the effect's last: the first such read is a
  resolve under a lazy halt, each later one a compare;
- what ends a start: another start, a stop or claim (a write of select
  0), a select written alone, a count written alone.
Prints totals and the margins of decision 2."""
import sys, os, bisect, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *
from unicorn import UC_HOOK_CODE, UC_HOOK_MEM_READ, UC_HOOK_MEM_WRITE, UC_MEM_WRITE
t.PCREL = os.environ.get('ABS') != '1'
frames = int(sys.argv[1])
t.MOST_FRAMES = frames
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
t.DEFINES[:] = defs
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])


def table(built):
    code, sym = built
    seen = {}
    for n, v in sym.items():
        if n in sym.text and '.' not in n and 0 <= v < len(code):
            if v not in seen or (seen[v].startswith('ymxr_') is False and n.startswith('ymxr_')):
                seen[v] = n
    at = sorted(seen.items())
    return [t.CODE + a for a, _ in at], [n for _, n in at], t.CODE + len(code)


class Prof:
    def __init__(self, m, built):
        self.addr, self.names, self.end = table(built)
        self.spent = collections.Counter()
        c = t.CyclesOn(test_dtx)
        c.attach(m)
        self.c = c
        counter = c.counter
        inner = counter._settle
        addr, names, end, spent = self.addr, self.names, self.end, self.spent

        def settle(next_pc):
            pending = counter.pending
            before = counter.cycles
            inner(next_pc)
            if pending is None:
                return
            pc = pending[0]
            if t.CODE <= pc < end:
                k = bisect.bisect_right(addr, pc) - 1
                spent[names[k] if k >= 0 else 'head'] += counter.cycles - before
            else:
                spent['out'] += counter.cycles - before
        counter._settle = settle

    def label(self, pc):
        k = bisect.bisect_right(self.addr, pc) - 1
        return self.names[k] if k >= 0 else 'head'

    def call(self, m, name):
        self.c._settle(None)
        was = collections.Counter(self.spent)
        b = self.c.cycles
        d0 = m.call(name, a0=t.BUFFERED_WS)
        self.c._settle(None)
        d = collections.Counter(self.spent)
        d.subtract(was)
        return d0, self.c.cycles - b, +d


r = t.buffered_pair(sys.argv[2], WORK, plain, buffered, 1)
if isinstance(r, str):
    print(os.path.basename(sys.argv[2]), 'left out:', r)
    sys.exit(0)
_, one, other = r
pp, pb = Prof(one, (one.code, one.symbols)), Prof(other, (other.code, other.symbols))
sym = other.symbols if hasattr(other, 'symbols') else buffered[1]
eq = lambda n: t.equate(n, sym)
WS = t.BUFFERED_WS
FX, SIZE = WS + eq('WS_FX'), eq('FX_SIZE')
OFF = {'sel': eq('FX_SELECT'), 'cnt': eq('FX_COUNT'), 'mark': eq('FX_MARK'), 'first': eq('FX_FIRST')}
LEFT = WS + eq('WS_LEFT')
st = {'inside': False, 'events': [], 'pass': None}
MODEL = {'ymxr_bmodel', 'ymxr_mfol', 'ymxr_mone', 'ymxr_mrow', 'ymxr_mmarker', 'ymxr_mlater',
         'ymxr_mscan', 'ymxr_mrows', 'ymxr_mfq', 'ymxr_mtimes', 'ymxr_bone', 'ymxr_bref', 'ymxr_mpf',
         'ymxr_mpfs', 'ymxr_mperf', 'ymxr_mend', 'ymxr_mmul', 'ymxr_mq', 'ymxr_mlim'}


def access(mu, kind, address, size, value, data):
    if not st['inside']:
        return
    pc = pb.c.counter.pending[0] if pb.c.counter.pending else 0
    e, field = data
    v = value if kind == UC_MEM_WRITE else other.byte(address)
    st['events'].append(('w' if kind == UC_MEM_WRITE else 'r', field, e, v, pc))


for e in range(4):
    base = FX + e * SIZE
    for field, off in OFF.items():
        n = 4 if field == 'first' else 1
        other.mu.hook_add(UC_HOOK_MEM_READ | UC_HOOK_MEM_WRITE, access, user_data=(e, field),
                          begin=base + off, end=base + off + n - 1)


def modeled(mu, address, size, data):
    st['inside'] = True


def model(mu, address, size, data):
    st['pass'] = other.byte(LEFT)


for name in ('ymxr_pend', 'ymxr_arm', 'ymxr_mpf', 'ymxr_mperf', 'ymxr_cread', 'ymxr_mpfs', 'ymxr_take'):
    if name in sym:
        other.mu.hook_add(UC_HOOK_CODE, lambda mu, a, sz, nm: entries.update([nm]), user_data=name,
                          begin=t.CODE + sym[name], end=t.CODE + sym[name])
other.mu.hook_add(UC_HOOK_CODE, modeled, begin=t.CODE + sym['ymxr_bmodeled'],
                  end=t.CODE + sym['ymxr_bmodeled'])
other.mu.hook_add(UC_HOOK_CODE, model, begin=t.CODE + sym['ymxr_bmodel'],
                  end=t.CODE + sym['ymxr_bmodel'])

inst = [None] * 4           # the live start of each effect: [frame, resolved]
C = collections.Counter()
readers = collections.Counter()     # resolves by reader
compares = collections.Counter()
passes = collections.Counter()      # the high byte at the pass
pass_cycles = collections.Counter()
routines = collections.Counter()
entries = collections.Counter()
rows = []
for f in range(frames):
    st['events'], st['pass'], st['inside'] = [], None, False
    arms0 = entries['ymxr_arm']
    _, a, ra = pb.call(other, 'advance')
    st['inside'] = False
    d0, p, rp = pp.call(one, 'play')
    _, b, rb = pb.call(other, 'play')
    if d0 == 0xFFFFFFFF:
        break
    mc = sum(v for k, v in ra.items() if k in MODEL)
    routines.update({k: v for k, v in ra.items() if k in MODEL})
    fr = {'p': p, 'both': a + b, 'mc': mc, 'fs': 0, 'rd': 0, 'rs': 0, 'arms': entries['ymxr_arm'] - arms0}
    rows.append(fr)
    before = (C['followed starts'], C['reads'], C['resolves'])
    if st['pass'] is not None:
        kind = {1: 'one start', 0: 'event', 2: 'start+event', 3: 'two starts or recut'}.get(
            st['pass'], 'byte %d' % st['pass'])
        passes[kind] += 1
        pass_cycles[kind] += mc
    ev = st['events']
    for e in range(4):
        mine = [x for x in ev if x[2] == e]
        if not mine:
            continue
        wsel = [i for i, x in enumerate(mine) if x[0] == 'w' and x[1] == 'sel']
        first_w = wsel[0] if wsel else len(mine)
        marked = [x for x in mine if x[0] == 'w' and x[1] == 'mark']
        followed = any(x[3] >= 0xE0 for x in marked)
        cleared = any(x[3] == 0 for x in marked)
        started = any(x[0] == 'w' and x[1] == 'first' for x in mine)
        wcnt = any(x[0] == 'w' and x[1] == 'cnt' for x in mine)
        reads = [x for i, x in enumerate(mine) if x[0] == 'r' and x[1] == 'sel' and i < first_w]
        C['reads'] += len([x for x in mine if x[0] == 'r' and x[1] == 'sel'])
        if inst[e] is not None:
            if reads and (started or followed):
                C['reads on a start row'] += len(reads)
            elif reads:
                for x in reads:
                    lab = pb.label(x[4])
                    if not inst[e][1]:
                        inst[e][1] = True
                        readers[lab] += 1
                        C['resolves'] += 1
                    else:
                        compares[lab] += 1
                        C['compares'] += 1
        if followed:
            if inst[e] is not None:
                C['ended by a start' + ('' if inst[e][1] else ', unresolved')] += 1
            inst[e] = [f, False]
            C['followed starts'] += 1
        elif inst[e] is not None and (started or cleared):
            C['ended by a start' + ('' if inst[e][1] else ', unresolved')] += 1
            inst[e] = None
        elif inst[e] is not None and wsel:
            v = mine[wsel[-1]][3]
            if v & 7 == 0:
                C['ended by a stop or claim' + ('' if inst[e][1] else ', unresolved')] += 1
                inst[e] = None
            else:
                C['select alone' + ('' if inst[e][1] else ', unresolved')] += 1
                if not inst[e][1]:
                    C['resolves'] += 1
                    readers['(select alone)'] += 1
                    inst[e][1] = True
        elif inst[e] is not None and wcnt:
            C['count alone' + ('' if inst[e][1] else ', unresolved')] += 1
            if not inst[e][1]:
                C['resolves'] += 1
                readers['(count alone)'] += 1
                inst[e][1] = True
    fr['fs'] = C['followed starts'] - before[0]
    fr['rd'] = C['reads'] - before[1]
    fr['rs'] = C['resolves'] - before[2]
for e in range(4):
    if inst[e] is not None:
        C['live at the end' + ('' if inst[e][1] else ', unresolved')] += 1
n = len(rows)
F = int(os.environ.get('F', '398'))
P = [x['p'] for x in rows]
B = [x['both'] for x in rows]
EM, RD, EV = int(os.environ.get('EM', '66')), int(os.environ.get('RD', '20')), int(os.environ.get('EV', '520'))
one = pass_cycles['one start'] / float(passes['one start']) if passes['one start'] else 900
RES = one + 90
Z = [x['both'] - x['mc'] + EM * x['fs'] + RD * x['rd'] + RES * x['rs'] for x in rows]
Zavg = (sum(Z) + EV * C['resolves']) / float(len(Z))
avg = lambda x: sum(x) / float(len(x))
print('%s: frames %d plain avg %.0f most %d; over avg %.0f (allowed %.0f) most %d (allowed %.0f)' % (
    os.path.basename(sys.argv[2]), n, avg(P), max(P), avg(B) - avg(P), F + 0.25 * avg(P),
    max(B) - max(P), F + 0.4 * max(P)))
print('  lazy estimate (EMARK +%d, a read +%d, a resolve %.0f, its halt event %d): over avg %.0f most %.0f'
      % (EM, RD, RES, EV, Zavg - avg(P), max(Z) - max(P)))
print('  counts:', ', '.join('%s %d' % kv for kv in sorted(C.items())))
print('  passes:', ', '.join('%s %d (%d cycles, %.0f each)' % (k, v, pass_cycles[k], pass_cycles[k] / float(v))
                             for k, v in sorted(passes.items())))
print('  model cycles a frame: %.1f' % (sum(pass_cycles.values()) / float(n)))
AP = int(os.environ.get('AP', '40'))
W = [x['both'] - x['mc'] + AP * x['arms'] for x in rows]
wi = max(range(len(W)), key=lambda i: W[i])
print('  without the model, an arming +%d: most %d (frame %d), today frame %d over %d' % (AP, max(W) - max(P), wi, max(range(len(B)), key=lambda i: B[i]), max(B) - max(P)))
WA = [W[i] for i in range(len(W)) if rows[i]['arms']]
WN = [W[i] for i in range(len(W)) if not rows[i]['arms']]
print('  arming frames: most %d; other frames: most %d; heaviest has armings %d' % ((max(WA) if WA else 0) - max(P), max(WN) - max(P), rows[wi]['arms']))
print('  model routines a frame:', ' '.join('%s=%.1f' % (k.replace('ymxr_', ''), v / float(n)) for k, v in routines.most_common()))
print('  entries:', ' '.join('%s=%d' % kv for kv in sorted(entries.items())))
print('  resolves by reader:', ', '.join('%s %d' % kv for kv in readers.most_common()))
print('  compares by reader:', ', '.join('%s %d' % kv for kv in compares.most_common()))
