"""The frame's length from the reports: a model of one followed timer.

The host's play calls come at k * LH + j(k), j the entry's variation. The
timer runs from a start written at play call 0 plus delta, period T,
prescaler P. A report at a play call's entry reads the count (the time to
the next reload in periods of P, rounded up) and the ticks done (place and
pending). Report r reaches the advance that prepares frame r + 4. The
model's estimate of the frame's length L is the mean over the baseline
from the first report, L0 before two reports. For each frame k the advance
prepares, the error is the model's time of the first tick after play call
k, relative to that call, against the true time: the side of the frame an
event at that tick falls on."""
import math, random

MFP = 2457600.0


def run(LH, L0, T, P, J, every, frames=2000, delta=0.0, spike=0.15, seed=1,
        frac=None, rig=False):
    rnd = random.Random(seed)
    jit = [0.0] * (frames + 16)
    if not rig:
        for k in range(len(jit)):
            jit[k] = rnd.uniform(0, 12) + (J if rnd.random() < spike else 0.0)
    play = [k * LH + jit[k] for k in range(len(jit))]
    first = play[0] + delta + T     # tick 0, the first reload

    def after(t):                   # index of the first tick at or after t
        return max(0, math.ceil((t - first) / T))

    def q(x):                       # L kept to 1/frac of a cycle
        return x if frac is None else math.floor(x * frac) / frac

    L = q(L0)
    anchor = None                   # (frame, count, ticks) of the first report
    model = (0, T, 0)               # (frame r0, x0, tick n0): tick n0 at x0
    errs = []                       # past play call r0, in model time
    pend = [r for r in range(1, frames) if (r - 1) % every == 0]
    for k in range(4, frames):      # the advance that prepares frame k
        while pend and pend[0] + 4 <= k:
            r = pend.pop(0)
            n = after(play[r])      # reloads before the read: place + pending
            c = max(1, math.ceil((first + n * T - play[r]) / P))
            if anchor is None:
                anchor = (r, c, n)
            else:
                a, ca, na = anchor
                L = q(((n - na) * T + (ca - c) * P) / (r - a))
            r0, x0, n0 = model
            pred = x0 + (n - n0) * T - (r - r0) * L
            pred = min(max(pred, (c - 1) * P + 1e-6), c * P)
            model = (r, pred, n)
        r0, x0, n0 = model
        m = after(play[k])
        pred = x0 + (m - n0) * T - (k - r0) * L
        errs.append((k, pred - (first + m * T - play[k]), L))
    return errs


def table(LH, L0, T, P, J, every, **kw):
    errs = run(LH, L0, T, P, J, every, **kw)
    out = []
    for a, b in ((4, 8), (8, 16), (16, 50), (50, 200), (200, 2000)):
        sel = [abs(e) for k, e, L in errs if a <= k < b]
        if sel:
            out.append("%d-%d %.0f" % (a, b, max(sel)))
    return "; ".join(out) + " | L %.1f" % errs[-1][2]


CASES = [
    ("50 Hz tune, PAL VBL", 49100.24, 49152.0),
    ("50 Hz tune, timer 200x246", 49200.0, 49152.0),
    ("50 Hz tune, -1%", 49152.0 * 0.99, 49152.0),
    ("50 Hz tune, +1%", 49152.0 * 1.01, 49152.0),
    ("71 Hz tune, mono", 34383.9, MFP / 71),
    ("50 Hz tune, 60 Hz VBL", 40934.4, 49152.0),
    ("50 Hz tune, mono", 34383.9, 49152.0),
]

if __name__ == "__main__":
    for T, P in ((10000, 50), (256, 4), (51200, 200)):
        for J, spike in ((100, 0.15), (506, 0.4)):
            for every in (1, 4):
                print("== T %d P %d J %d every %d (max |error| by frames prepared)" % (
                    T, P, J, every))
                for name, LH, L0 in CASES:
                    print("  %-26s %s" % (name, table(LH, L0, T, P, J, every, spike=spike)))
