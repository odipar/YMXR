"""Following's answer against the host's true L, over every source a
plays-once start can have: R rows, 1 to 65,535, and T = prescaler x
count, the halt R T past the start's play call. Following's halt frame,
n frames past the start, is floor(R T / Lq) + 1 at the model's L (Lq, the
header's 1/65,536 of a cycle, or minit's L0 where it is 0), which the
port matches at every start of the long runs (follow.py); the exact one
is floor(R T / L) + 1 at the true L. A flip is a source where the two
differ. Sources of R T of 2^31 cycles or more are counted apart: the
model's signed difference halts them at the first pass.

Usage: flips.py [case ...]"""
import sys
from fractions import Fraction

import numpy as np

from follow import cases
from sim import Sim

PRE = [4, 10, 16, 50, 64, 100, 200]
TS = sorted({p * c for p in PRE for c in range(1, 257)})


def flips(rate, Ltrue, Lhead):
    sim = Sim(rate, Lhead)
    Lu = sim.L()                                # Lq in 1/65,536 of a cycle
    a, b = Ltrue.numerator, Ltrue.denominator
    R = np.arange(1, 65536, dtype=np.int64)
    count, shortest, longest_ok, past = 0, None, 0, 0
    first_n = None
    for T in TS:
        k = R * T
        ok = k < (1 << 31)
        past += int((~ok).sum())
        k = k[ok]
        nq = (k * 65536) // Lu
        nt = (k * b) // a
        bad = nq != nt
        c = int(bad.sum())
        if c:
            count += c
            kk = k[bad]
            m = int(kk.min())
            if shortest is None or m < shortest[0]:
                shortest = (m, T, m // T, int(nq[bad][kk.argmin()]) + 1)
    return Lu, count, shortest, past


if __name__ == "__main__":
    picked = sys.argv[1:]
    total = len(TS) * 65535
    for label, rate, Ltrue, Lhead in cases():
        if picked and not any(x in label for x in picked):
            continue
        Lu, count, shortest, past = flips(rate, Ltrue, Lhead)
        delta = Ltrue - Fraction(Lu, 65536)
        said = "%-22s Lq %.6f, true L %.6f (%.3g cycles a frame): %d of %d sources flip" % (
            label, Lu / 65536.0, float(Ltrue), float(delta), count, total)
        if shortest:
            said += "; the shortest R T %d cycles (%.1f s), T %d, R %d, at frame %d of the start" % (
                shortest[0], shortest[0] / 2457600.0, shortest[1], shortest[2], shortest[3])
        said += "; %d sources of 2^31 cycles or more" % past
        print(said)
        sys.stdout.flush()
