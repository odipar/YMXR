"""The port (port.py) against the emulator: the rig (test_ymxr.py of the
tree's copy) runs as its arguments name it, and on every buffered
machine the rig makes, each entry of a routine of the model runs the
port's routine on the port's copy of the model's fields, and each return
compares every byte of the fields and each byte the port wrote outside
them with the emulator's memory.

The port's copy of the fields (the shadow) is loaded from the emulator at
each init (ymxr_minit's entry: the fields as init's clear leaves them);
from then on the emulator's writes to them outside the model's routines
(the emitters' FX_MARK and the high byte of WS_LEFT) are copied into it,
and the model's writes are the port's alone. FX_TRK and WS_SKIP, which
init's scan writes (ymxr_mscan, not arithmetic), are copied at
ymxr_minit's return. Usage: validate.py <the rig's arguments>; the
summary goes to stdout after the rig's own lines.
"""
import os
import sys
import struct

HERE = os.path.dirname(os.path.abspath(__file__))
LONGRUN = os.path.dirname(HERE)
TREE = os.environ.get("TREE", os.path.join(LONGRUN, "tree"))
os.environ.setdefault("TMPDIR", os.path.join(LONGRUN, "tmp"))
import tempfile
tempfile.tempdir = os.environ["TMPDIR"]
os.environ.setdefault("DTX_REPO", os.path.expanduser("~/git/DTX"))
os.environ.setdefault("DTX_WRITE", os.path.expanduser("~/git/DTX/bin/dtx-write"))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(TREE, "68k", "test", "emu"))
import test_ymxr as t
from unicorn import UC_HOOK_CODE, UC_HOOK_MEM_WRITE
from unicorn.m68k_const import *
from port import Port

NAMES = ("WS_FX FX_SIZE FX_MODEL FX_MARK FX_TRK FX_TF FX_T FX_SF FX_TICK FX_END FX_FROM"
         " FX_ST FX_PS FX_MC FX_RP FX_P FX_R FX_RR FX_LEFT FX_PEND FX_SELECT FX_COUNT"
         " FX_SHAPE FX_FIRST FX_ROWS WS_LF WS_NF WS_LW WS_L WS_NEXT WS_LEFT WS_EARLY"
         " WS_SKIP WS_SOURCES WS_WIDE WS_TUNE WS_EFFECTS DT_ROWS DT_REPEAT DT_PAYLOAD"
         " TF_RATE TF_EFFECTS TF_SOURCES TF_SYNC TF_VERSION TF_INDEX").split()
DREG = [UC_M68K_REG_D0 + i for i in range(8)]
AREG = [UC_M68K_REG_A0 + i for i in range(8)]

TOTAL = {"checks": 0, "machines": 0, "bytes": 0, "frames": 0, "fail": [], "notes": [],
         "paths": {}}
for routine in ("minit", "model", "msome", "mcount", "bhead", "bsch"):
    TOTAL["paths"].setdefault(routine, 0)


class Hybrid:
    """The port's memory: the shadow for the model's fields, an overlay
    for the bytes the port writes elsewhere, the emulator for the rest."""

    def __init__(self, m, owned):
        self.m, self.owned = m, owned
        self.shadow, self.overlay = {}, {}

    def rb(self, at):
        if at in self.owned:
            return self.shadow[at]
        if at in self.overlay:
            return self.overlay[at]
        return self.m.mu.mem_read(at, 1)[0]

    def wb(self, at, v):
        if at in self.owned:
            self.shadow[at] = v
        else:
            self.overlay[at] = v


def bsr_sites(code, target):
    """Each bsr.w in code to the offset target: the offsets past them."""
    out = []
    for x in range(0, len(code) - 3, 2):
        if code[x] == 0x61 and code[x + 1] == 0x00:
            disp = struct.unpack(">h", code[x + 2:x + 4])[0]
            if x + 2 + disp == target:
                out.append(x + 4)
    return out


class Checker:
    def __init__(self, m):
        self.m = m
        s = m.symbols
        self.eq = {n: t.equate(n, s) for n in NAMES}
        eq = self.eq
        ws = t.BUFFERED_WS
        self.ws = ws
        owned = set()
        self.records = [ws + eq["WS_FX"] + e * eq["FX_SIZE"] for e in range(4)]
        for r in self.records:
            owned.update(range(r + eq["FX_MODEL"], r + eq["FX_MODEL"] + 36))
        owned.update(range(ws + eq["WS_LF"], ws + eq["WS_SKIP"] + 1))
        self.owned = owned
        self.mem = Hybrid(m, owned)
        self.port = Port(self.mem, eq)
        self.inside = None              # the routine running, or None
        self.expect = None              # (return address, sp) of it
        self.left_model = False
        C = t.CODE
        self.C = C
        code = bytes(m.mu.mem_read(C, m.size))
        self.code = code
        self.port.pre0 = struct.unpack(">H", code[s["ymxr_mpre"] - 2:s["ymxr_mpre"]])[0]
        mu = m.mu
        hook = lambda at, f: mu.hook_add(UC_HOOK_CODE, f, begin=C + at, end=C + at)
        hook(s["ymxr_minit"], self.e_minit)
        hook(s["ymxr_model"], self.e_model)
        hook(s["ymxr_msome"], self.e_msome)
        hook(s["ymxr_mcount"], self.e_mcount)
        hook(s["ymxr_bhead"], self.e_bhead)
        hook(s["ymxr_bschrd"] + 4, self.e_bsch)
        exits = set(bsr_sites(code, s["ymxr_minit"]) + bsr_sites(code, s["ymxr_model"]))
        exits.add(s["ymxr_bhead"] + 4)
        for site in ("c_16", "c_20", "c_24", "c_28", "ymxr_tick0_cnt", "ymxr_tick1_cnt",
                     "ymxr_tick2_cnt", "ymxr_tick3_cnt"):
            if site in s:
                exits.add(s[site] + 4)
        for at in exits:
            hook(at, self.exit)
        for r in self.records:
            mu.hook_add(UC_HOOK_MEM_WRITE, self.write, begin=r + eq["FX_MODEL"],
                        end=r + eq["FX_MODEL"] + 35)
        mu.hook_add(UC_HOOK_MEM_WRITE, self.write, begin=ws + eq["WS_LF"],
                    end=ws + eq["WS_SKIP"])
        TOTAL["machines"] += 1
        self.dead = False

    # the emulator's writes to the fields outside the model
    def write(self, mu, access, address, size, value, data):
        if self.inside is None:
            for i in range(size):
                at = address + i
                if at in self.owned:
                    self.mem.shadow[at] = (value >> (8 * (size - 1 - i))) & 0xFF

    def regs(self, mu):
        p = self.port
        p.d = [mu.reg_read(r) & 0xFFFFFFFF for r in DREG]
        p.a = [mu.reg_read(r) & 0xFFFFFFFF for r in AREG]
        sr = mu.reg_read(UC_M68K_REG_SR)
        p.C, p.V, p.Z, p.N, p.X = (sr & 1), (sr >> 1) & 1, (sr >> 2) & 1, (sr >> 3) & 1, \
            (sr >> 4) & 1

    def enter(self, mu, routine, ret=None):
        if self.dead:
            return False
        if self.inside is not None:
            self.fail(mu, "%s entered inside %s" % (routine, self.inside))
            return False
        self.regs(mu)
        sp = mu.reg_read(UC_M68K_REG_A7)
        if ret is None:
            ret = struct.unpack(">I", bytes(mu.mem_read(sp, 4)))[0]
            sp += 4
        self.inside = routine
        self.expect = (ret, sp)
        self.mem.overlay = {}
        TOTAL["paths"][routine] += 1
        return True

    def e_minit(self, mu, address, size, data):
        if not self.enter(mu, "minit"):
            return
        # the fields as init leaves them before ymxr_minit
        for at in self.owned:
            self.mem.shadow[at] = mu.mem_read(at, 1)[0]
        p = self.port
        eq = self.eq
        tune = struct.unpack(">I", bytes(mu.mem_read(p.a[6] + eq["WS_TUNE"], 4)))[0]
        rate = struct.unpack(">H", bytes(mu.mem_read(tune + eq["TF_RATE"], 2)))[0]
        sync = mu.mem_read(tune + eq["TF_SYNC"], 1)[0]
        p.block = None
        if sync & 0x10:
            n = mu.mem_read(tune + eq["TF_SOURCES"], 1)[0] * 4
            if t.MAP:
                version = struct.unpack(">H", bytes(mu.mem_read(tune + eq["TF_VERSION"], 2)))[0]
                if version - 9 > 0:
                    n += 4 * (version - 9)
            p.block = bytes(mu.mem_read(tune + eq["TF_INDEX"] + n, 8))
        self.path = p.minit(rate)

    def e_model(self, mu, address, size, data):
        if self.enter(mu, "model"):
            self.port.model()

    def e_msome(self, mu, address, size, data):
        if self.enter(mu, "msome"):
            self.port.msome()

    def e_mcount(self, mu, address, size, data):
        if self.enter(mu, "mcount"):
            self.port.mcount()

    def e_bhead(self, mu, address, size, data):
        op = struct.unpack(">H", bytes(mu.mem_read(address, 2)))[0]
        if op == 0x6100:
            return                      # the call of ymxr_bsch: e_bsch
        if not self.enter(mu, "bhead", ret=address + 4):
            return
        self.expect = (address + 4, mu.reg_read(UC_M68K_REG_A7))
        p = self.port
        at = p.a[0] + self.eq["WS_LEFT"]
        p.wl(at, p.add(1, p.rl(at), 4))   # play.S:28 addq.l #1,WS_LEFT(a0)
        self.model_due = not p.N

    def e_bsch(self, mu, address, size, data):
        # past ymxr_bschrd's read: d1.b the row's byte of the column
        if self.dead:
            return
        sp = mu.reg_read(UC_M68K_REG_A7)
        ret = struct.unpack(">I", bytes(mu.mem_read(sp, 4)))[0]
        if not self.enter(mu, "bsch", ret=ret):
            return
        self.expect = (ret, sp + 4)
        p = self.port
        p.column = p.d[1] & 0xFF
        p.bsch()

    def exit(self, mu, address, size, data):
        if self.inside is None or self.dead:
            return
        ret, sp = self.expect
        if address != ret or mu.reg_read(UC_M68K_REG_A7) != sp:
            return
        routine = self.inside
        self.compare(mu, routine)
        if routine == "minit":
            eq = self.eq
            for r in self.records:
                self.mem.shadow[r + eq["FX_TRK"]] = mu.mem_read(r + eq["FX_TRK"], 1)[0]
            self.mem.shadow[self.ws + eq["WS_SKIP"]] = mu.mem_read(self.ws + eq["WS_SKIP"], 1)[0]
            s = self.m.symbols
            mfx = struct.unpack(">H", bytes(mu.mem_read(self.C + s["ymxr_mfx"], 2)))[0]
            head = struct.unpack(">H", bytes(mu.mem_read(self.C + s["ymxr_bhead"], 2)))[0]
            self.port.tracking = mfx == 0x6000
            self.port.scheduled = head == 0x6100
            if self.port.scheduled != (self.path == "sched"):
                self.fail(mu, "the path: the port's %s, and the core's bhead %04X" % (
                    self.path, head))
        if routine == "bhead":
            TOTAL["frames"] += 1
        self.inside = None
        self.mem.overlay = {}

    def compare(self, mu, routine):
        TOTAL["checks"] += 1
        bad = []
        for at in sorted(self.owned):
            if routine == "minit" and (at - self.ws - self.eq["WS_FX"]) % self.eq["FX_SIZE"] \
                    == self.eq["FX_TRK"] and at < self.ws + self.eq["WS_LF"]:
                continue
            if routine == "minit" and at == self.ws + self.eq["WS_SKIP"]:
                continue
            got = mu.mem_read(at, 1)[0]
            if got != self.mem.shadow[at]:
                bad.append((at, self.mem.shadow[at], got))
        for at, v in self.mem.overlay.items():
            got = mu.mem_read(at, 1)[0]
            if got != v:
                bad.append((at, v, got))
        TOTAL["bytes"] += len(self.owned) + len(self.mem.overlay)
        if self.port.notes:
            TOTAL["notes"].extend(self.port.notes)
            self.port.notes = []
        if bad:
            self.fail(mu, "after %s: %s" % (routine, ", ".join(
                "%s port %02X core %02X" % (self.name(at), a, b) for at, a, b in bad[:8])))

    def name(self, at):
        eq = self.eq
        for e, r in enumerate(self.records):
            if r <= at < r + eq["FX_SIZE"]:
                off = at - r
                best = max((v, k) for k, v in eq.items() if k.startswith("FX_") and k not in
                           ("FX_SIZE", "FX_MODEL") and v <= off)
                return "fx%d.%s+%d" % (e, best[1], off - best[0])
        off = at - self.ws
        best = max((v, k) for k, v in eq.items() if k.startswith("WS_") and v <= off)
        return "%s+%d" % (best[1], off - best[0])

    def fail(self, mu, what):
        TOTAL["fail"].append(what)
        print("PORT MISMATCH: %s (frame %d)" % (what, TOTAL["frames"]))
        self.dead = True


_init = t.Machine.__init__


def machine(self, code, symbols, tune_bytes):
    _init(self, code, symbols, tune_bytes)
    if "ymxr_minit" in symbols:
        Checker(self)


t.Machine.__init__ = machine
# ALL=1: a timer schedule of every effect (the rig's SCHEDULE_ALL), so a
# host length past tau runs tracking on every tune
if os.environ.get("ALL") == "1":
    t.SCHEDULE_ALL = True

if __name__ == "__main__":
    sys.argv = ["test_ymxr.py"] + sys.argv[1:]
    try:
        t.main()
    finally:
        print("PORT: %d machines, %d advances counted, %d returns compared (%s), %d bytes"
              " compared, %d mismatches; notes %s" % (
                  TOTAL["machines"], TOTAL["frames"], TOTAL["checks"],
                  ", ".join("%s %d" % kv for kv in TOTAL["paths"].items()),
                  TOTAL["bytes"], len(TOTAL["fail"]),
                  sorted(set(TOTAL["notes"]))[:6]))
