"""The edge cases of following, each against the halt frame at the model's
L: floor(R T / Lq) + 1 frames past the start, a halt on a play call left
to the next frame (decision 9).

  long     the longest sources: R T at 2^31 and past it, and 65,535 rows
           of 51,200 cycles
  short    one row of 4 cycles
  restart  a start on the same effect every frame
  tie      a halt exactly on a play call
  rate     minit at every rate, 1 to 65,535, and a subtune's init at
           another rate in the middle of a run

Usage: edges.py"""
import random
from fractions import Fraction

from sim import Sim, CLOCK, T_of, WS, TUNE, HEAD, PARK, EQ, header


def halt_frame(sim, e, f, limit):
    """Frames from f on until the head leaves the select of e at 0."""
    while sim.frame < limit:
        sim.skip(limit)
        if sim.frame >= limit:
            break
        sim.head()
        if sim.select(e) == 0:
            return sim.frame - 1
    return None


def one(rate, R, sel, count, f=5, Lhead=0):
    sim = Sim(rate, Lhead, sources=[(1, 1)])
    p = sim.p
    sim.skip(f)
    sim.head()
    p.wl(sim.payload[0] - 16 + 4, R)
    p.wl(sim.payload[0] - 16 + 10, R)
    sim.start(0, 0, sel, count)
    RT = R * T_of(sel, count)
    want = f + RT * 65536 // sim.L() + 1
    got = halt_frame(sim, 0, f, want + 10)
    return RT, want, got


def long_():
    for R, sel, count in ((41943, 7, 0), (41944, 7, 0), (65535, 7, 0), (32768, 7, 0)):
        RT, want, got = one(50, R, sel, count)
        print("long: %5d rows of %d cycles, R T %d (%s 2^31): halt at frame %s, the exact %d%s" % (
            R, T_of(sel, count), RT, "below" if RT < 1 << 31 else "at or past", got, want,
            "" if got == want else "  WRONG"))


def short():
    for rate in (50, 1, 65535):
        RT, want, got = one(rate, 1, 1, 1)
        print("short: %5d Hz, one row of 4 cycles: halt at frame %s, the exact %d%s" % (
            rate, got, want, "" if got == want else "  WRONG"))


def restart(frames=3000, seed=7):
    """Effect 0 started every frame, the source of each start random: a
    halt clears the select only where the last start's exact halt frame
    has come."""
    rng = random.Random(seed)
    for rate, Lhead in ((50, 0), (50, header(Fraction("49100.24"))), (200, 0)):
        sim = Sim(rate, Lhead, sources=[(1, 1)])
        p = sim.p
        Lu = sim.L()
        wrong, last, halts = 0, None, 0
        sim.skip(1)
        for g in range(1, frames):
            sim.head()
            if last is not None:
                f, want = last
                cleared = sim.select(0) == 0
                if cleared != (g >= want):
                    wrong += 1
                if cleared:
                    halts += 1
            if rng.random() < 0.9:
                sel, count = rng.randint(1, 7), rng.randint(0, 255)
                T = T_of(sel, count)
                R = rng.randint(1, max(1, 3 * Lu // 65536 // T))
                p.wl(sim.payload[0] - 16 + 4, R)
                p.wl(sim.payload[0] - 16 + 10, R)
                sim.start(0, 0, sel, count)
                last = (g, g + R * T * 65536 // Lu + 1)
            elif last is not None and sim.select(0) == 0:
                last = None
        print("restart: %d Hz L %.5f, a start in 90%% of %d frames: %d heads where the select"
              " differs from the exact, %d halts" % (rate, Lu / 65536, frames, wrong, halts))


def tie():
    for rate, R, sel, count in ((50, 48, 1, 0), (50, 144, 1, 0), (50, 1, 7, 0), (60, 40, 1, 0)):
        RT, want, got = one(rate, R, sel, count)
        L = CLOCK // rate
        print("tie: %d Hz, R T %d = %s L: halt at frame %s, the exact %d (5 + %d)%s" % (
            rate, RT, Fraction(RT, L), got, want, want - 5, "" if got == want else "  WRONG"))


def rate():
    sim = Sim(50, 0, sources=[(1, 1)])
    p = sim.p
    bad = []
    for r in range(1, 65536):
        p.ww(TUNE + EQ["TF_RATE"], r)
        p.wl(HEAD + 16, 0)
        p.ww(HEAD + 20, 0)
        p.a[0] = p.a[6] = WS
        p.a[3] = HEAD
        p.minit(r)
        Lu = sim.L()
        if Lu != CLOCK * 65536 // r:
            bad.append(r)
    print("rate: minit's L at every rate 1 to 65,535 against floor(2,457,600 x 65,536 /"
          " rate): %d differ%s; notes %s" % (len(bad), " %s" % bad[:5] if bad else "",
                                            p.notes[:3]))
    # a subtune's init at 70 Hz past frame 1,000 at 50 Hz, a start pending
    sim = Sim(50, 0, sources=[(1, 1)])
    p = sim.p
    sim.skip(900)
    sim.head()
    p.wl(sim.payload[0] - 16 + 4, 30000)
    p.wl(sim.payload[0] - 16 + 10, 30000)
    sim.start(0, 0, 7, 0)
    sim.skip(1000)
    sim.head()
    for at in range(EQ["WS_FX"], EQ["WS_FX"] + 4 * EQ["FX_SIZE"], 4):    # init.S: each record
        p.wl(WS + at, 0)
    for e in range(4):
        p.wl(sim.rec(e) + EQ["FX_FIRST"], PARK)
    p.wl(sim.payload[0] - 16 + 4, 1)          # the subtune's source: one row
    p.wl(sim.payload[0] - 16 + 10, 1)
    p.ww(TUNE + EQ["TF_RATE"], 70)
    p.a[0] = p.a[6] = WS
    p.a[3] = HEAD
    p.minit(70)
    sim.frame = 0
    RT, f = 300 * 51200, 3
    sim.skip(f)
    sim.head()
    p.wl(sim.payload[0] - 16 + 4, 300)
    p.wl(sim.payload[0] - 16 + 10, 300)
    sim.start(0, 0, 7, 0)
    want = f + RT * 65536 // sim.L() + 1
    got = halt_frame(sim, 0, f, want + 10)
    print("rate: init at 70 Hz at frame 1,000 of a 50 Hz run, a start pending: L %.4f, a start"
          " at frame 3 halts at %s, the exact %d%s" % (sim.L() / 65536, got, want,
                                                       "" if got == want else "  WRONG"))


if __name__ == "__main__":
    long_()
    short()
    restart()
    tie()
    rate()
