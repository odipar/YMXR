"""Cycles of one frame of the buffered core by routine: usage prof.py frame tune [detail] (ABS=1, MAP=1)."""
import sys, bisect
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3a/tools')
from common import *
t.PCREL = os.environ.get('ABS') != '1'
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
want = int(sys.argv[1])
detail = len(sys.argv) > 3
pair = t.buffered_pair(sys.argv[2], WORK, plain, buffered, 1)
_, one, other = pair
sym = buffered[1]
labels = sorted((sym[n], n) for n in sym.text if not n.startswith('.') and '_' in n)
addrs = [a for a, _ in labels]
def routine(pc):
    k = bisect.bisect_right(addrs, pc - t.CODE) - 1
    return labels[k][1] if k >= 0 else hex(pc)
c = t.CyclesOn(test_dtx)
c.attach(other)
rec = []
inner = c.counter._settle
def settle(next_pc):
    p = c.counter.pending
    before = c.counter.cycles
    inner(next_pc)
    if p is not None and rec is not None:
        rec.append((p[0], c.counter.cycles - before))
c.counter._settle = settle
for f in range(want + 1):
    for call in ('advance', 'play'):
        rec.clear()
        other.call(call, a0=t.BUFFERED_WS)
        c.counter._settle(None)
        if f == want:
            by = {}
            for pc, cy in rec:
                r = routine(pc)
                by[r] = by.get(r, 0) + cy
            print('%s frame %d: %d cycles' % (call, f, sum(cy for _, cy in rec)))
            for r, cy in sorted(by.items(), key=lambda x: -x[1]):
                print('   %6d %s' % (cy, r))
            if detail:
                for pc, cy in rec:
                    if not (other.FILE if False else 0):
                        pass
                    print('      %06x %4d %s' % (pc - t.CODE, cy, routine(pc)))
    one.call('play', a0=t.BUFFERED_WS)
