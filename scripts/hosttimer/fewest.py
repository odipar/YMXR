"""NearestTimer's rule over the rates 1 to 400 that 4.10 misses: the
fewest ticks a frame, then the nearest frame. Usage: fewest.py"""
import sys
import os; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from whole import exact, CLOCK, DIV
from fractions import Fraction

rows = []
for R in range(1, 401):
    if exact(R):
        continue
    k = 1
    while True:
        best = None
        for d in DIV:
            per = k * d * R
            for n in (CLOCK // per, CLOCK // per + 1):
                if 1 <= n <= 256:
                    off = abs(n * per - CLOCK)
                    if best is None or off < best[0]:
                        best = (off, d, n)
        if best:
            break
        k += 1
    L = k * best[1] * best[2]
    rows.append((abs(float((Fraction(CLOCK, R) - L) / L)), R, k, best[1], best[2], L))
rows.sort()
print("rates %d, k above 1: %d (the largest k %d), error median %.4f%%, at most %.4f%% (%s)" % (
    len(rows), sum(r[2] > 1 for r in rows), max(r[2] for r in rows),
    100 * rows[len(rows) // 2][0], 100 * rows[-1][0], rows[-1][1:]))
print("under 0.1%%: %d, under 0.2%%: %d" % (sum(r[0] < 0.001 for r in rows),
                                           sum(r[0] < 0.002 for r in rows)))
