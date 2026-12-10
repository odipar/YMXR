"""The program stub's Timer C with the accumulator (BINARIES.md 4.8,
4.10) as the host: for a rate R where no `ticks` up to 400 makes a whole
2,457,600 / ticks of a prescaler times a count, Timer C runs at 200 Hz
(12,288 cycles) and adds R to the accumulator each tick; a play call
comes at the tick where the accumulator reaches 200. Play call k (k from
1, Timer C started at init) is at Tc ceil(N k / R), N = ticks, Tc =
2,457,600 / N. The model's frame 0 is the first play call, and frame k
is k L past it at the model's L (the header's 0: minit's L0).

  - the play call's error: the real play call against the model's, over
    an hour of frames
  - following's answer at a read, on every source a plays-once start can
    have (R rows to 65,535, T = prescaler x count, R T below 2^31), at
    every phase of the accumulator: the model's halt frame floor(R T /
    Lq) + 1 against the real one, the first play call past the start's
    play call plus R T

Usage: timerc.py [rate ...]"""
import sys
from fractions import Fraction
from math import ceil, gcd

import numpy as np

from flips import TS
from sim import Sim, CLOCK

DIV = [4, 10, 16, 50, 64, 100, 200]


def timer(R):
    """BINARIES.md 4.10: (ticks, prescaler, count) for the rate R."""
    for ticks in range(R, 401, R):
        if CLOCK % ticks:
            continue
        per = CLOCK // ticks
        for p in DIV:
            if per % p == 0 and 1 <= per // p <= 256:
                return ticks, p, per // p
    return 200, 64, 192


def run(R, N=None):
    ticks, p, c = timer(R)
    if N is None:
        N = ticks
    elif N != ticks:
        p, c = 64, CLOCK // 64 // N
    Tc = CLOCK // N
    Lu = Sim(R, 0).L()
    Lq = Fraction(Lu, 65536)
    q = R // gcd(N, R)
    # the play call's error over an hour, frames 0 on
    frames = 3600 * R
    k = np.arange(1, frames + 2, dtype=np.int64)
    P = Tc * (-((-N * k) // R))
    real = P - P[0]
    model_num = np.arange(0, frames + 1, dtype=np.int64) * Lu   # in 1/65,536
    err = real * 65536 - model_num
    lo, hi = err.min() / 65536.0, err.max() / 65536.0
    gaps = sorted(set((np.diff(P[:4 * q + 4]) // Tc).tolist()))
    # following, every phase f of the accumulator
    Rr = np.arange(1, 65536, dtype=np.int64)
    total = flips = 0
    shortest = None
    late = early = 0
    for f in range(1, q + 1):
        jf = -((-N * f) // R)
        for T in TS:
            rt = Rr * T
            rt = rt[rt < (1 << 31)]
            nm = (rt * 65536) // Lu + 1
            m = rt // Tc + jf
            nr = (m * R) // N + 1 - f
            bad = nm != nr
            total += rt.size
            nb = int(bad.sum())
            if nb:
                flips += nb
                late += int((nm > nr).sum())
                early += int((nm < nr).sum())
                x = int(rt[bad].min())
                if shortest is None or x < shortest[0]:
                    shortest = (x, T, f)
    print("%3d Hz: Timer C %d ticks a second (prescaler %d, count %d), play calls %s ticks"
          " of %d cycles apart; the model's L %.4f; over an hour the real play call is %.1f to"
          " %.1f cycles from the model's" % (R, N, p, c, gaps, Tc, float(Lq), lo, hi))
    said = "        following: %d of %d (start phase, source) pairs flip (%.2f%%)" % (
        flips, total, 100.0 * flips / total)
    if flips:
        said += ": %d where the model halts a frame late, %d a frame early; the shortest R T" \
                " %d cycles (T %d, phase %d)" % (late, early, shortest[0], shortest[1], shortest[2])
    print(said)
    sys.stdout.flush()


def check(R, trials=20000, seed=1):
    """The closed form of the real halt frame against a walk over the
    play calls."""
    import random
    rng = random.Random(seed)
    N = timer(R)[0]
    Tc = CLOCK // N
    for _ in range(trials):
        f = rng.randint(1, 500)
        rt = rng.randint(1, 3 * CLOCK)
        Pf = Tc * ceil(Fraction(N * f, R))
        n = 1
        while not Pf + rt < Tc * ceil(Fraction(N * (f + n), R)):
            n += 1
        jf = -((-N * f) // R)
        assert (rt // Tc + jf) * R // N + 1 - f == n, (R, f, rt)


if __name__ == "__main__":
    rates = [int(x) for x in sys.argv[1:]] or [88, 124, 70, 50]
    for R in rates:
        check(R, 2000)
    for R in rates:
        run(R)
    run(50, 200)
    fall = [R for R in range(1, 401) if timer(R)[0] == 200 and 200 % R]
    print("rates 1 to 400 on Timer C at 200 Hz with the accumulator, 200 not a multiple of"
          " the rate: %d, the first %s" % (len(fall), fall[:12]))
