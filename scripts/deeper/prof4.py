"""The split of one tune with the model's share: usage prof3.py frames tune (ABS=1, MAP=1, F).
Per frame: plain, advance, play, the model's cycles in the advance (ymxr_model to
ymxr_mcols, and the frame code's calls into it). Then the margins with and without
the model, and the worst frames."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/deeper/tools')
from common import *
t.PCREL = os.environ.get('ABS') != '1'
t.MOST_FRAMES = int(sys.argv[1])
t.SCHEDULE_ALL = os.environ.get('ALL') == '1'
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
sym = buffered[1]
lo, hi = sym['ymxr_model'], sym[os.environ.get('END', 'ymxr_mcols')]
at = sorted(set((a, n) for n, a in sym.items() if lo <= a < hi and n.startswith('ymxr_m')))
seen = {}
for a, n in at:
    seen.setdefault(a, n)
at = sorted((a, n) for a, n in seen.items())
regions = {n: (t.CODE + a, t.CODE + (at[i + 1][0] if i + 1 < len(at) else hi))
           for i, (a, n) in enumerate(at)}
pair = t.buffered_pair(sys.argv[2], WORK, plain, buffered, 1)
_, one, other = pair
c1 = t.CyclesOn(test_dtx)
c1.attach(one)
c = t.CyclesOn(test_dtx)
c.attach(other, regions=regions)
def spent(cc, m, call):
    cc._settle(None)
    b = cc.cycles
    d0 = m.call(call, a0=t.BUFFERED_WS)
    cc._settle(None)
    return d0, cc.cycles - b
rows = []
tot = {}
for f in range(int(sys.argv[1])):
    was = dict(c.spent)
    _, a = spent(c, other, 'advance')
    d0, p = spent(c1, one, 'play')
    _, b = spent(c, other, 'play')
    if d0 == 0xFFFFFFFF:
        break
    sp = {n: c.spent[n] - was[n] for n in c.spent if c.spent[n] != was[n]}
    for n, v in sp.items():
        tot[n] = tot.get(n, 0) + v
    rows.append((f, p, a, b, sum(sp.values()), sp))
n = len(rows)
F = int(os.environ.get('F', '398'))
P = [r[1] for r in rows]; B = [r[2] + r[3] for r in rows]; M = [r[4] for r in rows]
avg = lambda x: sum(x) / float(len(x))
print('frames %d plain avg %.0f most %d; both avg %.0f most %d; model avg %.0f most %d' % (
    n, avg(P), max(P), avg(B), max(B), avg(M), max(M)))
aa, am = F + 0.25 * avg(P), F + 0.4 * max(P)
print('margin avg %.0f most %.0f (allowed %.0f %.0f); without the model avg %.0f most %.0f' % (
    aa - (avg(B) - avg(P)), am - (max(B) - max(P)),
    aa, am, aa - (avg(B) - avg(M) - avg(P)), am - (max(b - m for b, m in zip(B, M)) - max(P))))
print('model by routine', ' '.join('%s=%d' % (k[5:], v) for k, v in sorted(tot.items(), key=lambda x: -x[1])))
for r in (rows if os.environ.get("ALLROWS") else sorted(rows, key=lambda r: -(r[2] + r[3]))[:int(os.environ.get("TOP", "4"))]):
    print('  frame %d plain %d adv %d play %d both %d model %d: %s' % (
        r[0], r[1], r[2], r[3], r[2] + r[3], r[4], ' '.join('%s=%d' % (k[5:], v) for k, v in sorted(r[5].items()))))
