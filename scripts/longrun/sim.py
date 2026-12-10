"""The port (port.py) on a memory of its own: a workspace, a tune's
header, a ring's header and sources, and a driver of the frames that
writes what the frame code and the emitters write. Frames without a pass
are run as the addq they are, many at once (Sim.skip)."""
import json
import os
from fractions import Fraction

from port import Port, M32, MPRE

HERE = os.path.dirname(os.path.abspath(__file__))
EQ = json.load(open(os.path.join(HERE, "eq.json")))
CLOCK = 2457600
WS, TUNE, HEAD, PARK, SRC = 0x1000, 0x8000, 0x9000, 0xA000, 0x10000


class Flat:
    def __init__(self, size=1 << 22):
        self.b = bytearray(size)

    def rb(self, at):
        return self.b[at]

    def wb(self, at, v):
        self.b[at] = v


def signed(v):
    return v - (1 << 32) if v & 0x80000000 else v


class Sim:
    """rate the tune's; L the header's length in 1/65,536 of a cycle, 0
    for L0; sources (R, RR) each, a marker in each source's last row;
    tracked the effects FX_TRK marks 1 (bits), skip WS_SKIP."""

    def __init__(self, rate, L=0, sources=(), tracked=0, skip=True, sync=0):
        self.mem = Flat()
        p = self.p = Port(self.mem, EQ)
        p.pre0 = EQ["pre0"]
        p.wl(WS + EQ["WS_TUNE"], TUNE)
        p.ww(TUNE + EQ["TF_RATE"], rate)
        p.wb(TUNE + EQ["TF_EFFECTS"], 0x0F)
        p.wb(TUNE + EQ["TF_SOURCES"], len(sources))
        p.wb(TUNE + EQ["TF_SYNC"], sync)
        at = SRC
        self.payload = []
        for n, (R, RR) in enumerate(sources):
            payload = at + 16
            p.wl(payload - EQ["DT_PAYLOAD"] + EQ["DT_ROWS"], R)
            p.wl(payload - EQ["DT_PAYLOAD"] + EQ["DT_REPEAT"], RR)
            p.wb(payload + R - 1, 0x80)
            p.wl(WS + EQ["WS_SOURCES"] + 8 * n, payload)
            p.wl(WS + EQ["WS_SOURCES"] + 8 * n + 4, 0 if RR == R else payload + RR)
            self.payload.append(payload)
            at = (payload + R + 16) & ~15
        for e in range(4):
            p.wl(self.rec(e) + EQ["FX_FIRST"], PARK)
        p.wl(HEAD + 16, L >> 16)
        p.ww(HEAD + 20, L & 0xFFFF)
        p.a[0] = p.a[6] = WS
        p.a[3] = HEAD
        p.block = None
        p.minit(rate)
        p.tracking = bool(tracked)
        for e in range(4):
            if tracked & 1 << e:
                p.wb(self.rec(e) + EQ["FX_TRK"], 1)
        p.wb(WS + EQ["WS_SKIP"], 0xFF if skip else 0)
        self.frame = 0                  # the frame whose advance comes next
        self.passes = 0

    @staticmethod
    def rec(e):
        return WS + EQ["WS_FX"] + e * EQ["FX_SIZE"]

    def f(self, e, name):
        return self.rec(e) + EQ[name]

    def w(self, name):
        return WS + EQ[name]

    def L(self):
        """The model's L in 1/65,536 of a cycle."""
        p = self.p
        return p.rl(self.w("WS_L")) * 65536 + p.rw(self.w("WS_LF"))

    def left(self):
        return signed(self.p.rl(self.w("WS_LEFT")))

    def head(self):
        """The head of the next advance: its count, and the model's pass
        where it runs. True where the pass ran."""
        p = self.p
        p.a[0] = WS
        ran = p.bhead()
        self.passes += ran
        self.frame += 1
        return ran

    def skip(self, upto):
        """The heads of the frames before frame upto that run no pass, as
        one addition: the count stays below 0 and nothing else changes.
        Returns the frames skipped."""
        left = self.left()
        k = min(-left - 1, upto - self.frame)
        if k > 0:
            self.p.wl(self.w("WS_LEFT"), (left + k) & M32)
            self.frame += k
            return k
        return 0

    def select(self, e):
        return self.p.rb(self.f(e, "FX_SELECT"))

    def start(self, e, n, sel, count, control=None):
        """A start of source n (0 up) on effect e in the frame code of the
        frame whose head just ran: the row's select and count, the place
        at row 0, and the emitter's mark (EWLOOP)."""
        p = self.p
        p.wb(self.f(e, "FX_SELECT"), sel)
        p.wb(self.f(e, "FX_COUNT"), count & 0xFF)
        p.wl(self.f(e, "FX_FIRST"), self.payload[n])
        p.wb(self.f(e, "FX_SHAPE"), 0)
        p.wb(self.f(e, "FX_MARK"), 0xE0 | sel if control is None else control)
        p.wb(self.w("WS_LEFT"), 0x34)

    def row(self, e, src=0, count=0, control=0):
        """A row on tracked effect e in the frame code: ymxr_msome with the
        three columns, then the frame code's writes of the select and the
        count."""
        p = self.p
        p.a[0] = WS
        p.a[3] = self.rec(e)
        p.d[0], p.d[1], p.d[2] = src, count, control
        p.msome()
        if control & 0x80:
            p.wb(self.f(e, "FX_SELECT"), control & 7)
        if src & 0x80 and src & 0x7F:
            p.wl(self.f(e, "FX_FIRST"), self.payload[(src & 0x7F) - 1])
        if count or control & 0x90 == 0x90:
            p.wb(self.f(e, "FX_COUNT"), count)

    def halt(self, e):
        """The model's predicted halt of effect e: FX_END and FX_TF, in
        1/65,536 of a cycle, modulo 2^48."""
        p = self.p
        return p.rl(self.f(e, "FX_END")) * 65536 + p.rw(self.f(e, "FX_TF"))

    def play(self, g):
        """The model's play call of frame g as WS_NEXT has it, modulo
        2^48: the frame being prepared is self.frame - 1."""
        p = self.p
        r = (-self.left()) & 0xFFFFFF
        nxt = p.rl(self.w("WS_NEXT")) * 65536 + p.rw(self.w("WS_NF"))
        return (nxt - (r + (self.frame - 1) - g) * self.L()) % (1 << 48)


def L0_exact(rate):
    return Fraction(CLOCK, rate)


def header(L):
    """The header's L of a length in cycles, truncated to 1/65,536."""
    return int(Fraction(L) * 65536)


def T_of(sel, count):
    return MPRE[sel] * (count or 256)
