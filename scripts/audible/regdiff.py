"""Intervals where the chip registers of the two write streams differ.
Usage: regdiff.py name [from_s to_s]"""
import sys
MFP = 2457600
MASK = [0xFF, 0x0F, 0xFF, 0x0F, 0xFF, 0x0F, 0x1F, 0x3F, 0x1F, 0x1F, 0x1F, 0xFF, 0xFF, 0x0F, 0xFF, 0xFF]
D = '/private/tmp/claude-504/s/030295990810/scratchpad/audible/out/'
def load(p):
    return [(float(a), int(b), int(c)) for a, b, c in (l.split() for l in open(p))]
name = sys.argv[1]
lo = float(sys.argv[2]) if len(sys.argv) > 2 else 0
hi = float(sys.argv[3]) if len(sys.argv) > 3 else 1e9
A = load(D + name + '_plain.writes'); B = load(D + name + '_following.writes')
ev = sorted([(t, 0, r, v) for t, r, v in A] + [(t, 1, r, v) for t, r, v in B])
regs = [[0] * 16, [0] * 16]
open_ = {}
out = []
shape = [0, 0]
for t, w, r, v in ev:
    regs[w][r] = v & MASK[r]
    if r == 13:
        shape[w] += 1        # a shape write restarts the envelope
    for k in range(14):
        d = regs[0][k] != regs[1][k]
        if d and k not in open_:
            open_[k] = (t, regs[0][k], regs[1][k])
        elif not d and k in open_:
            t0, a, b = open_.pop(k)
            out.append((t0, t, k, a, b))
for k, (t0, a, b) in open_.items():
    out.append((t0, None, k, a, b))
out.sort()
for t0, t1, k, a, b in out:
    if lo <= t0 / MFP < hi and (t1 is None or t1 - t0 > 1):
        print('R%-2d %8.1f ms .. %s: plain %3d following %3d' % (
            k, t0 / MFP * 1000, '%8.1f ms' % (t1 / MFP * 1000) if t1 else 'end', a, b))
