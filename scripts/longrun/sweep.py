"""Following's flips at the tune's rate itself (header 0, minit's L0
truncated to 1/65,536 of a cycle), the host exactly at L0: every rate 1 to
400 whose L0 is not a whole number of cycles, over every source flips.py
reads. Usage: sweep.py [last rate]"""
import sys
from fractions import Fraction

from flips import flips
from sim import CLOCK

last = int(sys.argv[1]) if len(sys.argv) > 1 else 400
hit = []
for r in range(1, last + 1):
    if CLOCK % r == 0:
        continue
    Lu, count, shortest, past = flips(r, Fraction(CLOCK, r), 0)
    if count:
        hit.append((r, count, shortest[0], shortest[3]))
        print("%3d Hz: %d sources flip, the shortest R T %d cycles (%.1f s) at frame %d" % (
            r, count, shortest[0], shortest[0] / CLOCK, shortest[3]))
        sys.stdout.flush()
print("rates 1 to %d with L0 not whole: %d rates where following flips at L0" % (last, len(hit)))
