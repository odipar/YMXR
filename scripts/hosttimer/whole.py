"""The nearest whole frame length L for a rate that BINARIES.md 4.10
misses: a timer of prescaler d and count n (1 to 256) ticking k times a
frame, L = k d n MFP cycles, k R at most 400 (the stub's ticks). The
error is the frame rate's against the tune's, (L0 - L) / L, L0 =
2,457,600 / R. Then following's flips where the host plays at L and the
model reads L0 (the header's 0): floor(R T / Lq) + 1 against
floor(R T / L) + 1 over every source of a start that plays once.

Usage: whole.py"""
from fractions import Fraction

import numpy as np

CLOCK = 2457600
DIV = [4, 10, 16, 50, 64, 100, 200]
TS = sorted({p * c for p in DIV for c in range(1, 257)})


def exact(R):
    """4.10: (ticks, d, n), or None where it arms the 200 Hz clock."""
    for ticks in range(R, 401, R):
        if CLOCK % ticks:
            continue
        per = CLOCK // ticks
        for d in DIV:
            if per % d == 0 and 1 <= per // d <= 256:
                return ticks, d, per // d
    return None


def nearest(R, most_k=None):
    """(error, k, d, n, L): the least |k d n - L0|, the smallest k, then
    the prescalers in 4.10's order, among equals."""
    L0 = Fraction(CLOCK, R)
    best = None
    k = 1
    while k * R <= 400 or k == 1:
        if most_k and k > most_k:
            break
        for d in DIV:
            n0 = int(L0 / (k * d))
            for n in (n0, n0 + 1):
                if 1 <= n <= 256:
                    e = abs(k * d * n - L0)
                    if best is None or e < best[0]:
                        best = (e, k, d, n, k * d * n)
        k += 1
    if best is None:
        return None
    e, k, d, n, L = best
    return float((L0 - L) / L), k, d, n, L


def flips(R, L):
    Lu = CLOCK * 65536 // R                   # minit's L0 in 1/65,536
    Rr = np.arange(1, 65536, dtype=np.int64)
    count = total = 0
    shortest = None
    for T in TS:
        rt = Rr * T
        rt = rt[rt < (1 << 31)]
        bad = (rt * 65536) // Lu != rt // L
        total += rt.size
        c = int(bad.sum())
        if c:
            count += c
            m = int(rt[bad].min())
            shortest = m if shortest is None else min(shortest, m)
    return count, total, shortest


if __name__ == "__main__":
    missed = [R for R in range(1, 401) if exact(R) is None]
    print("rates 1 to 400 that 4.10 misses: %d" % len(missed))
    for most_k, label in ((1, "one tick a frame"), (None, "k R up to 400")):
        errs = []
        none = []
        for R in missed:
            got = nearest(R, most_k)
            if got is None:
                none.append(R)
            else:
                errs.append((abs(got[0]), R, got))
        errs.sort()
        print("%s: %d rates have a timer, %d have none (%s...)" % (
            label, len(errs), len(none), none[:6]))
        if errs:
            print("  error at most %.4f%% (%d Hz %s), median %.4f%%" % (
                100 * errs[-1][0], errs[-1][1], errs[-1][2], 100 * errs[len(errs) // 2][0]))
    for R in (56, 70, 88, 124):
        for most_k in (1, None):
            e, k, d, n, L = nearest(R, most_k)
            c, t, s = flips(R, L)
            print("%3d Hz, %s: k %d, prescaler %d, count %d, L %d against L0 %.4f, %.3f Hz,"
                  " error %+.4f%%; at L0 in the header %d of %d sources flip (%.2f%%), the"
                  " shortest R T %s (%.2f s)" % (
                      R, "k 1" if most_k else "best k", k, d, n, L, CLOCK / R, CLOCK / L,
                      100 * e, c, t, 100.0 * c / t, s, (s or 0) / CLOCK))
