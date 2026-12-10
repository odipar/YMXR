"""Per-instruction cycles of the model in frames A to B: usage prof4.py A B tune (ABS=1, MAP=1).
Each instruction's address as symbol+offset, the times it ran and its cycles."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3d/tools')
from common import *
t.PCREL = os.environ.get('ABS') != '1'
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
sym = buffered[1]
lo, hi = t.CODE + sym['ymxr_model'], t.CODE + sym['ymxr_mcols']
names = sorted((t.CODE + a, n) for n, a in sym.items() if lo <= t.CODE + a < hi and n.startswith('ymxr_m'))
pair = t.buffered_pair(sys.argv[3], WORK, plain, buffered, 1)
_, one, other = pair
c = t.CyclesOn(test_dtx)
c.attach(other)
per = {}
on = [False]
inner = c.counter._settle
def settle(next_pc):
    pending = c.counter.pending
    before = c.counter.cycles
    inner(next_pc)
    if pending is not None and on[0] and lo <= pending[0] < hi:
        n, k = per.get(pending[0], (0, 0))
        per[pending[0]] = (n + 1, k + c.counter.cycles - before)
c.counter._settle = settle
A, B = int(sys.argv[1]), int(sys.argv[2])
for f in range(B + 1):
    on[0] = A <= f
    c._settle(None)
    other.call('advance', a0=t.BUFFERED_WS)
    c._settle(None)
    other.call('play', a0=t.BUFFERED_WS)
import bisect
keys = [a for a, _ in names]
for pc in sorted(per):
    i = bisect.bisect_right(keys, pc) - 1
    n, k = per[pc]
    print('%-14s +%-4d ran %3d cycles %5d each %4d' % (names[i][1][5:], pc - names[i][0], n, k, k // n))
