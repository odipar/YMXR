"""The advance's cycles a frame by routine of the model: usage prof2.py frames tune (ABS=1, MAP=1).
Each line: frame, the advance's cycles, the model's sum, then each routine's cycles."""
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
lo, hi = sym['ymxr_model'], sym[os.environ.get('END', 'ymxr_mcols')]
at = sorted((a, n) for n, a in sym.items() if lo <= a < hi and n.startswith('ymxr_m'))
seen = {}
for a, n in at:
    seen.setdefault(a, n)
at = sorted((a, n) for a, n in seen.items())
regions = {n: (t.CODE + a, t.CODE + (at[i + 1][0] if i + 1 < len(at) else hi))
           for i, (a, n) in enumerate(at)}
pair = t.buffered_pair(sys.argv[2], WORK, plain, buffered, 1)
_, one, other = pair
c = t.CyclesOn(test_dtx)
c.attach(other, regions=regions)
tot = {}
for f in range(int(sys.argv[1])):
    c._settle(None)
    before = c.cycles
    was = dict(c.spent)
    other.call('advance', a0=t.BUFFERED_WS)
    c._settle(None)
    one.call('play', a0=t.BUFFERED_WS)
    d0 = other.call('play', a0=t.BUFFERED_WS)
    spent = {n: c.spent[n] - was[n] for n in c.spent if c.spent[n] != was[n]}
    for n, v in spent.items():
        tot[n] = tot.get(n, 0) + v
    print(f, c.cycles - before, sum(spent.values()), ' '.join('%s=%d' % (n[5:], v) for n, v in sorted(spent.items())))
    if d0 == 0xFFFFFFFF:
        break
print('total', ' '.join('%s=%d' % (n[5:], v) for n, v in sorted(tot.items(), key=lambda x: -x[1])), 'sum', sum(tot.values()), 'frames', f + 1)
