"""Following over long runs: the port's model against exact rational
arithmetic. For each rate and host length, sources that play once are
started on the four effects over the run (and around each wrap of the
model's times at 2^32 cycles); each start's halt frame, the first frame
whose head leaves the select 0, is compared with the exact frame at the
model's L (the header's, 1/65,536 of a cycle) and at the host's true L.

Usage: follow.py hours [case ...]; prints a line a case."""
import random
import sys
from fractions import Fraction

from sim import Sim, CLOCK, T_of, header, L0_exact, signed

SELS = range(1, 8)
PRE = [None, 4, 10, 16, 50, 64, 100, 200]


def cases():
    out = []
    for rate in (25, 50, 60, 70, 200, 1, 65535):
        L0 = L0_exact(rate)
        out.append(("%d Hz L0" % rate, rate, L0, 0))
        out.append(("%d Hz L0+1%%" % rate, rate, L0 * Fraction(101, 100),
                    header(L0 * Fraction(101, 100))))
        out.append(("%d Hz L0-1%%" % rate, rate, L0 * Fraction(99, 100),
                    header(L0 * Fraction(99, 100))))
    out.append(("50 Hz PAL 49100.24", 50, Fraction("49100.24"), header(Fraction("49100.24"))))
    falcon = Fraction(CLOCK) / Fraction("59.568")
    out.append(("60 Hz on 59.568 Hz", 60, falcon, header(falcon)))
    return out


def source(rng, kind, Lq):
    """(R, sel, count) of a kind: 0 below a frame, 1 a few frames, 2 up to
    2^31 cycles, 3 anything below 2^31 cycles."""
    while True:
        sel, count = rng.choice(SELS), rng.randint(1, 256)
        T = T_of(sel, count % 256)
        if kind == 0:
            R = rng.randint(1, max(1, int(Lq // T)))
        elif kind == 1:
            R = rng.randint(1, min(65535, max(1, int(20 * Lq // T))))
        elif kind == 2:
            R = rng.randint(max(1, min(65535, (1 << 30) // T)), 65535)
        else:
            R = rng.randint(1, 65535)
        if R * T < (1 << 31):
            return R, sel, count % 256


def run(label, rate, Ltrue, Lhead, hours, seed=1, starts=300, quiet=False):
    rng = random.Random(seed)
    horizon = int(Fraction(hours * 3600 * CLOCK) / Ltrue)
    sim = Sim(rate, Lhead, sources=[(1, 1)] * 4)
    Lq = Fraction(sim.L(), 65536)
    p = sim.p
    wraps = [int(-(-(k << 48) // sim.L())) for k in range(1, 1 + int(horizon * sim.L() >> 48) + 1)]
    wraps = [w for w in wraps if w < horizon]
    nxt = {e: 1 + e for e in range(4)}
    extra = []
    for w in wraps:
        extra += [(w - 2, 1), (w - 3, 3)]
    pending = {}
    gap = max(2, horizon // starts)
    out = {"starts": 0, "model": 0, "flips": [], "abs": Fraction(0), "rel": Fraction(0),
           "passes": 0, "first": None}
    plan = {}
    while sim.frame < horizon:
        due = min(list(nxt.values()) + [f for f, _ in extra] + [horizon])
        sim.skip(due)
        if sim.frame >= horizon:
            break
        sim.head()
        g = sim.frame - 1
        for e in list(pending):
            f, RT, H = pending[e]
            if H is None:
                pending[e] = (f, RT, sim.halt(e))
                f, RT, H = pending[e]
            if sim.select(e) == 0:
                del pending[e]
                gq = f + RT * 65536 // sim.L() + 1
                gt = f + int(Fraction(RT) / Ltrue) + 1
                out["starts"] += 1
                if g != gq:
                    out["model"] += 1
                    if out["first"] is None:
                        out["first"] = (e, f, RT, g, gq)
                if gq != gt:
                    out["flips"].append((f, gq - f, RT))
                exact = f * Ltrue + RT
                d = (Fraction(H, 65536) - exact) % (1 << 32)
                err = min(d, (1 << 32) - d)
                out["abs"] = max(out["abs"], err)
                out["rel"] = max(out["rel"], (gq - f) * (Ltrue - Lq))
                nxt[e] = max(g + 1, f + gap + rng.randint(0, gap))
        for e in range(4):
            starting = nxt[e] == g
            for f, ee in extra:
                if f == g and ee == e and e not in pending:
                    starting = True
            if starting and e not in pending:
                kind = e if not any(f == g and ee == e for f, ee in extra) else (0 if e == 1 else 1)
                R, sel, count = source(rng, kind, Lq)
                n = e
                p.wl(sim.payload[n] - 16 + 4, R)
                p.wl(sim.payload[n] - 16 + 10, R)
                sim.start(e, n, sel, count)
                pending[e] = (g, R * T_of(sel, count), None)
                nxt[e] = horizon + 1
        extra = [(f, e) for f, e in extra if f > g]
    out["passes"] = sim.passes
    out["horizon"] = horizon
    out["wraps"] = wraps
    if not quiet:
        fl = out["flips"]
        print("%-22s %6.2f h %11d frames, %6d passes, %4d halts: model against exact at"
              " its L %d differ%s; flips at the true L %d%s; halt error at most %.4f cycles"
              " absolute, %.6f against the play calls; times wrap at frames %s" % (
                  label, hours, horizon, out["passes"], out["starts"], out["model"],
                  "" if out["first"] is None else " (first %r)" % (out["first"],),
                  len(fl), "" if not fl else " (first: start %d, %d frames, RT %d)" % fl[0],
                  float(out["abs"]), float(out["rel"]), wraps[:3]))
        sys.stdout.flush()
    return out


if __name__ == "__main__":
    hours = float(sys.argv[1]) if len(sys.argv) > 1 else 1
    picked = sys.argv[2:]
    for label, rate, Ltrue, Lhead in cases():
        if picked and not any(x in label for x in picked):
            continue
        run(label, rate, Ltrue, Lhead, hours)
