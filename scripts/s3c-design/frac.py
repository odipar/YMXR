"""The rig's reports against a model whose L is 2,457,600 / rate kept to
1/256 or 1/65,536 of a cycle: play calls at exact times, a timer started
at a play call (period T, prescaler P), the count read at each later play
call as the rig reads it, max(1, ceil(x / P)), x the time to the next
reload. The first report whose count differs from the model's, and the
count of such reports in 20,000 frames."""
import math, sys
from fractions import Fraction as F

def misses(rate, frac, T, P, frames):
    Lx = F(2457600, rate)
    Lm = F(math.floor(Lx * frac), frac)
    first, n = None, 0
    for g in range(1, frames):
        xt = (-(g * Lx)) % T
        xm = (-(g * Lm)) % T
        ct, cm = max(1, math.ceil(xt / P)), max(1, math.ceil(xm / P))
        if ct != cm:
            n += 1
            if first is None:
                first = g
    return first, n

frames = int(sys.argv[1]) if len(sys.argv) > 1 else 20000
for rate in (70, 71, 59, 97, 61, 49, 300, 1000):
    for frac in (256, 65536):
        row = []
        for T, P in ((10000, 50), (256, 4), (1000, 4), (12800, 64), (51200, 200)):
            f, n = misses(rate, frac, T, P, frames)
            row.append("T%d/P%d: %s,%d" % (T, P, f, n))
        print(rate, frac, " ".join(row))
