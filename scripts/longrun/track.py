"""Tracking over long runs and its edge cases: the port's rows
(ymxr_msome and the pass) against exact rational arithmetic.

  wrap   starts with a reset of a source that plays once on a tracked
         effect in a tune that syncs a voice (WS_SKIP clear), no row on the
         effect until the halt: the frame whose head clears the select
         against the exact one, over a run, with and without the fix of
         mend and mnext (bcs/bcc to bmi/bpl).
  scale  a source that plays once, its prescaler changed every frame on the
         running timer (ymxr_mscale): the model's halt against the exact
         one after each row, and how the difference grows.
  still  a repeating source started, then no row on the effect for K
         frames, then a select change (ymxr_mrb): the model's next tick and
         place against the exact ones, by K.

Usage: track.py wrap|scale|still [args]"""
import random
import sys
from fractions import Fraction

from sim import Sim, CLOCK, T_of, header, L0_exact, signed, WS
from port import MPRE

M32 = 0xFFFFFFFF


def wrap(rate, Lhead, hours, fixes=(), seed=3, label=""):
    """WS_SKIP clear, starts on effect 0, the source's R and T random below
    a few frames; a start every gap frames."""
    rng = random.Random(seed)
    sim = Sim(rate, Lhead, sources=[(1, 1)], tracked=1, skip=False, sync=0x80)
    sim.p.fix = set(fixes)
    Lu = sim.L()
    horizon = int(hours * 3600 * CLOCK * 65536 // Lu)
    p = sim.p
    gap = 37
    nxt, pending = 1, None
    late, starts, worst = [], 0, 0
    while sim.frame < horizon:
        sim.skip(nxt)
        sim.head()
        g = sim.frame - 1
        if pending is not None and sim.select(0) == 0:
            f, RT = pending
            gq = f + RT * 65536 // Lu + 1
            starts += 1
            if g != gq:
                late.append((f, gq, g))
                worst = max(worst, g - gq)
            pending = None
            nxt = g + 1 + rng.randint(0, gap)
        if g == nxt and pending is None:
            sel, count = rng.randint(1, 7), rng.randint(1, 255)
            T = T_of(sel, count)
            R = rng.randint(1, max(1, 4 * Lu // 65536 // T))
            p.wl(sim.payload[0] - 16 + 4, R)
            p.wl(sim.payload[0] - 16 + 10, R)
            sim.row(0, src=0x81, count=count, control=0xE0 | sel)
            pending = (g, R * T)
            nxt = horizon + 1
            if sim.select(0) == 0:          # halted in the row itself
                pending = None
    wraps = [int(-(-(k << 48) // Lu)) for k in range(1, 4)]
    print("%-24s %s: %d frames, %d halts, %d late (first %s), the latest %d frames late;"
          " times wrap at frames %s" % (label, "fix" if fixes else "as built", horizon, starts,
                                        len(late), late[:2], worst, wraps[:2]))
    return late


def scale(rate, Lhead, frames, sels=(7, 1), count=256, R=40000, checkpoints=(), seed=5,
          label="", restart=None):
    """A source of R rows started with a reset at frame 1, then every frame
    a row that writes the next select of sels to the running timer. After
    each row: the model's halt (FX_END, FX_TF) against the exact halt at
    the model's L. Restarted where it halts, or every restart frames."""
    sim = Sim(rate, Lhead, sources=[(R, R)], tracked=1, skip=True)
    p = sim.p
    Lq = Fraction(sim.L(), 65536)
    out = []
    worst, flips, rows = Fraction(0), 0, 0
    ex = None
    k = 0
    started = None
    for g in range(1, frames):
        sim.skip(g)
        sim.head()
        c = g * Lq
        if ex is not None and ex["run"]:
            # the exact ticks before c
            tau, T, pl = ex["tau"], ex["T"], ex["p"]
            H = tau + (R - 1 - pl) * T
            if H < c:
                ex["run"] = False
            elif tau < c:
                n = -((tau - c) // T)
                ex["tau"] = tau + n * T
                ex["p"] = pl + n
        need = ex is None or not ex["run"] or (restart and g - started >= restart)
        if need:
            sel = sels[0]
            sim.row(0, src=0x81, count=count & 0xFF, control=0xE0 | sel)
            T = T_of(sel, count & 0xFF)
            ex = {"run": True, "tau": c + T, "T": Fraction(T), "p": 0, "pre": MPRE[sel]}
            started = g
            k = 1
        else:
            sel = sels[k % len(sels)]
            k += 1
            sim.row(0, control=0x80 | sel)
            new = MPRE[sel]
            ex["tau"] = c + (ex["tau"] - c) * new / ex["pre"]
            ex["T"] = Fraction(new * (count or 256))
            ex["pre"] = new
            rows += 1
        H = ex["tau"] + (R - 1 - ex["p"]) * ex["T"]
        model = Fraction(sim.halt(0), 65536)
        d = (model - H) % (1 << 32)
        err = min(d, (1 << 32) - d)
        worst = max(worst, err)
        if g in checkpoints:
            out.append((g, float(worst)))
    print("%-24s %d frames, %d rescales: the halt's error at most %.6f cycles (%.1f units of"
          " 1/65,536); by frame %s" % (label, frames, rows, float(worst), float(worst) * 65536,
                                       ", ".join("%d: %.6f" % x for x in out)))
    return worst


def still(rate, Lhead, K, sel=7, count=256, R=3, RR=0, fixes=(), label=""):
    """A repeating source (R rows, repeating to RR) started with a reset at
    frame 1, no row for K frames, then a row that writes select 6 over 7
    (a change of the prescaler): the model's FX_TICK and FX_P against the
    exact next tick at or past c and its row, before the rescale."""
    sim = Sim(rate, Lhead, sources=[(R, RR)], tracked=1, skip=True)
    p = sim.p
    p.fix = set(fixes)
    Lq = Fraction(sim.L(), 65536)
    sim.skip(1)
    sim.head()
    sim.row(0, src=0x81, count=count & 0xFF, control=0xE0 | sel)
    T = T_of(sel, count & 0xFF)
    tau0 = Lq + T
    g = 1 + K
    while sim.frame <= g:
        sim.skip(g)
        sim.head()
    c = g * Lq
    # the model's ymxr_mrb alone, at c, through the select's row
    p.a[0] = WS
    p.a[3] = sim.rec(0)
    sim.p.mnow()
    p.mrb()
    tick = Fraction(p.rl(sim.f(0, "FX_TICK")) * 65536 + p.rw(sim.f(0, "FX_TF")), 65536)
    place = p.rw(sim.f(0, "FX_P"))
    n = max(0, -((tau0 - c) // T))
    exact = tau0 + n * T
    if n <= R - 1:
        row = n
    else:
        row = RR + (n - R) % (R - RR)
    d = (tick - exact) % (1 << 32)
    ok = d == 0 and place == row
    print("%-24s untouched %d frames (%.1f min, %.3g cycles): next tick %s, place %d against"
          " %d%s" % (label, K, K * float(Lq) / CLOCK / 60, float(K * Lq),
                     "right" if d == 0 else "off by %.1f cycles" % float(min(d, (1 << 32) - d)),
                     place, row, "" if ok else "  WRONG"))
    return ok


if __name__ == "__main__":
    what = sys.argv[1]
    if what == "wrap":
        hours = float(sys.argv[2]) if len(sys.argv) > 2 else 1
        for rate in (50, 200, 25):
            for fixes in ((), ("wrap",)):
                wrap(rate, 0, hours, fixes, label="%d Hz L0" % rate)
        wrap(50, header(Fraction("49100.24")), hours, (), label="50 Hz PAL 49100.24")
        wrap(50, header(Fraction("49100.24")), hours, ("wrap",), label="50 Hz PAL 49100.24")
    elif what == "scale":
        frames = int(sys.argv[2]) if len(sys.argv) > 2 else 20000
        cps = sorted({frames // 100, frames // 10, frames - 1})
        for sels, count in (((7, 1), 256), ((7, 6), 256), ((5, 3), 200), ((2, 7, 4), 37)):
            scale(50, 0, frames, sels=sels, count=count, checkpoints=cps,
                  label="50 Hz sels %s count %d" % (sels, count))
        scale(50, header(Fraction("49100.24")), frames, sels=(7, 1), checkpoints=cps,
              label="PAL sels (7, 1)")
    elif what == "still":
        for rate in (50, 25, 1):
            L0 = L0_exact(rate)
            lim = int((1 << 31) / L0)
            for K in (1000, lim - 2, lim + 2, int((1 << 32) / L0) - 3):
                for fixes in ((), ("untouched",)):
                    still(rate, 0, K, fixes=fixes, label="%d Hz %s" % (
                        rate, "fix" if fixes else "as built"))
