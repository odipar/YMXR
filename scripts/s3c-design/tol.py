"""frac.py with the report check's tolerance of one cycle: a report differs
where the model's time to the next reload is outside the count's interval
((c - 1)P, cP] widened by a cycle each way. The first such report and the
count in the run, over frames from a start at frame 0."""
import math, sys
from fractions import Fraction as F

def misses(rate, frac, T, P, frames, tol=1):
    Lx = F(2457600, rate)
    Lm = F(math.floor(Lx * frac), frac)
    first, n = None, 0
    for g in range(1, frames):
        xt = (-(g * Lx)) % T
        xm = (-(g * Lm)) % T
        c = max(1, math.ceil(xt / P))
        lo, hi = (c - 1) * P - tol, c * P + tol
        d = xm if xm > lo else xm + T
        if not (lo < xm <= hi or lo < xm - T <= hi or lo < xm + T <= hi):
            n += 1
            if first is None:
                first = g
    return first, n

frames = int(sys.argv[1]) if len(sys.argv) > 1 else 20000
for rate in (59, 61, 70, 71, 97):
    for frac in (256, 65536):
        row = []
        for T, P in ((10000, 50), (256, 4), (1000, 4), (12800, 64), (51200, 200)):
            f, n = misses(rate, frac, T, P, frames)
            row.append("T%d/P%d: %s,%d" % (T, P, f, n))
        print(rate, frac, " ".join(row))
