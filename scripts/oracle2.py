"""-timed with each MFP write of the buffered play call at the plain call's
cycle of it: usage oracle.py [the rig's switches] [tunes].

The plain machine plays a frame first and records the cycle of each MFP
write of its call from the call's start. The buffered machine then plays
the frame, and before an instruction that writes the MFP it waits until
the cycle of the plain call's write of the same place in the call's MFP
writes: the CPU cycles advance, and each tick due in the wait fires at its
time whatever the mask, as where the wait comes before a window. A write
the buffered call reaches after that cycle is late, and comes where it
comes. Then -timed compares the two players as it does on main. A line a
tune on stderr: the writes waited for, the cycles waited, the writes late.
"""
import math, os, sys

ROOT = "/Users/rapido/git/YMXR"
sys.path.insert(0, os.path.join(ROOT, "68k", "test", "emu"))
sys.argv = ["test_ymxr.py", "-timed"] + sys.argv[1:]
import test_ymxr as T
from unicorn.m68k_const import UC_M68K_REG_D0, UC_M68K_REG_A0

Plain = T.TimedTicks
MFP_LOW, MFP_HIGH = 0xFFFFFA00, 0xFFFFFA40
shared = {"targets": [], "tune": None}
stats = []


def ext_words(mode, reg, size):
    """The extension words of an effective address."""
    if mode in (5, 6):
        return 1
    if mode == 7:
        return {0: 1, 1: 2, 2: 1, 3: 1, 4: 2 if size == 4 else 1}.get(reg, 0)
    return 0


def address_of(mu, mode, reg, words, at):
    """The address of a memory destination, its extension words from at."""
    an = lambda n: mu.reg_read(UC_M68K_REG_A0 + n) & 0xFFFFFFFF
    dn = lambda n: mu.reg_read(UC_M68K_REG_D0 + n) & 0xFFFFFFFF
    sx = lambda v: v - 0x10000 if v & 0x8000 else v
    if mode in (2, 3):
        return an(reg)
    if mode == 4:
        return an(reg) - 1
    if mode == 5:
        return (an(reg) + sx(words[at])) & 0xFFFFFFFF
    if mode == 6:
        e = words[at]
        x = (an if e & 0x8000 else dn)((e >> 12) & 7)
        if not e & 0x0800:
            x = sx(x & 0xFFFF)
        d = e & 0xFF
        return (an(reg) + x + (d - 0x100 if d & 0x80 else d)) & 0xFFFFFFFF
    if mode == 7 and reg == 0:
        return sx(words[at]) & 0xFFFFFFFF
    if mode == 7 and reg == 1:
        return words[at] << 16 | words[at + 1]
    return None


def dest_of(mu, pc):
    """The memory the instruction at pc writes, (address, bytes), or None:
    a move, an immediate operation, a bit operation, clr, st or sf, and
    movep."""
    words = [int.from_bytes(mu.mem_read(pc + 2 * k, 2), "big") for k in range(5)]
    op = words[0]
    top = op >> 12
    dest = None
    if top in (1, 2, 3):                        # move.b, move.l, move.w
        size = {1: 1, 2: 4, 3: 2}[top]
        smode, sreg = (op >> 3) & 7, op & 7
        dmode, dreg = (op >> 6) & 7, (op >> 9) & 7
        if dmode >= 2:
            dest = address_of(mu, dmode, dreg, words, 1 + ext_words(smode, sreg, size))
            span = size
    elif top == 0:
        mode, reg = (op >> 3) & 7, op & 7
        if op & 0x0138 == 0x0108:               # movep
            if op & 0x0080:
                a = mu.reg_read(UC_M68K_REG_A0 + reg) & 0xFFFFFFFF
                d = words[1] - 0x10000 if words[1] & 0x8000 else words[1]
                dest, span = (a + d) & 0xFFFFFFFF, 8
        elif op & 0x0F00 in (0x0000, 0x0200, 0x0A00, 0x0400, 0x0600) and mode >= 2:
            size = {0: 1, 1: 2, 2: 4}.get((op >> 6) & 3)
            if size:                            # ori, andi, eori, subi, addi
                dest = address_of(mu, mode, reg, words, 2 if size < 4 else 3)
                span = size
        elif op & 0x0F00 == 0x0800 and op & 0x00C0 and mode >= 2:
            dest, span = address_of(mu, mode, reg, words, 2), 1   # bchg, bclr, bset #n
        elif op & 0x0100 and op & 0x00C0 and mode >= 2:
            dest, span = address_of(mu, mode, reg, words, 1), 1   # bchg, bclr, bset dn
    elif op & 0xFF00 == 0x4200 and (op >> 3) & 7 >= 2:              # clr
        size = {0: 1, 1: 2, 2: 4}.get((op >> 6) & 3)
        if size:
            dest, span = address_of(mu, (op >> 3) & 7, op & 7, words, 1), size
    elif op & 0xF0C0 == 0x50C0 and (op >> 3) & 7 >= 2:              # scc
        dest, span = address_of(mu, (op >> 3) & 7, op & 7, words, 1), 1
    if dest is None:
        return None
    return dest, span


def writes_mfp(mu, pc):
    """Whether the instruction at pc writes a byte of the MFP."""
    d = dest_of(mu, pc)
    return d is not None and d[0] < MFP_HIGH and d[0] + d[1] > MFP_LOW


ALL = os.environ.get("ORACLE_ALL") == "1"


class Keys:
    """A core's addresses as the text label before them and the offset
    past it, so the two cores' handlers pair; a vector as itself."""

    def __init__(self, m):
        import bisect
        self.bisect = bisect
        labels = sorted((T.CODE + v, k) for k, v in m.symbols.items() if k in m.symbols.text)
        self.at = [a for a, _ in labels]
        self.names = [k for _, k in labels]
        self.low, self.high = T.CODE, T.CODE + m.size

    def key(self, address):
        if address < 0x1000:
            return ("vector", address)
        if self.low <= address < self.high:
            i = self.bisect.bisect_right(self.at, address) - 1
            return (self.names[i], address - self.at[i]) if i >= 0 else None
        return None


def watch(t, m):
    """The call's writes a tick reads, each (key, cycles from the call's
    start), into t.memory."""
    keys = Keys(m)
    t.keys, t.memory = keys, []

    def written(mu, access, address, size, value, data):
        if t.calling and m.rte_at is None:
            k = keys.key(address)
            if k is not None:
                if t.c.pending is not None:
                    pass
                t.memory.append((k, t.c.cycles - t.call_start))

    for begin, end in ((0, 0xFFF), (keys.low, keys.high - 1)):
        m.mu.hook_add(T.UC_HOOK_MEM_WRITE, written, begin=begin, end=end)


class Recorded(Plain):
    """The plain machine: each call's MFP writes, cycles from its start,
    and with ALL its writes a tick reads by key."""

    def __init__(self, module, m, timers):
        super().__init__(module, m, timers)
        self.call_start = 0
        if ALL:
            watch(self, m)

    def play(self):
        if self.c.pending is not None:
            self.c._settle(None)
        start = self.call_start = self.c.cycles
        if ALL:
            self.memory = []
        result = super().play()
        shared["targets"] = [c - start for c, _, w in self.m.timed if w[0] == "mfp"]
        if ALL:
            by = {}
            for k, at in self.memory:
                by.setdefault(k, []).append(at)
            shared["memory"] = by
        return result


class Stalled(Plain):
    """The buffered machine: each MFP write of a call at its target."""

    def __init__(self, module, m, timers):
        self.k, self.targets, self.call_start, self.stall_fire = 0, [], 0, False
        self.counts = dict(tune=shared["tune"], waited=0, cycles=0, late=0, most_late=0,
                           writes=0, unmatched=0, mwaited=0, mlate=0, munpaired=0)
        stats.append(self.counts)
        self.window = False
        self.paired_pc = None
        super().__init__(module, m, timers)
        if ALL:
            self.mkeys = Keys(m)

    def play(self):
        if self.c.pending is not None:
            self.c._settle(None)
        self.call_start = self.c.cycles
        self.k, self.targets = 0, list(shared["targets"])
        self.mtargets = {k: list(v) for k, v in shared.get("memory", {}).items()}
        self.window = False
        self.paired_pc = None
        result = super().play()
        mine = sum(1 for _, _, w in self.m.timed if w[0] == "mfp")
        self.counts["writes"] += mine
        if mine != len(self.targets):
            self.counts["unmatched"] += 1
        return result

    def wrote(self, address, value):
        if self.calling and self.m.rte_at is None:
            self.k += 1
        super().wrote(address, value)

    def target_of(self, mu, address):
        """The plain call's cycle of the write at address, or None."""
        d = dest_of(mu, address)
        if d is None:
            return None, None
        if d[0] < MFP_HIGH and d[0] + d[1] > MFP_LOW:
            if self.k < len(self.targets):
                return "mfp", self.targets[self.k]
            return None, None
        if ALL:
            k = self.mkeys.key(d[0])
            if k is not None:
                left = self.mtargets.get(k)
                if left:
                    return "memory", left[0]
                self.counts["munpaired"] += 1
        return None, None

    def code(self, mu, address, size, data):
        kind = None
        if self.calling and self.m.rte_at is None and not self.firing:
            if address == self.paired_pc:
                kind = None             # a write paired before a tick stopped it
            else:
                self.paired_pc = None
                kind, at = self.target_of(mu, address)
            if self.window and mu.reg_read(T.UC_M68K_REG_SR) & 0x0700 < 0x0600:
                self.window = False
        if kind is not None:
            c = self.c
            if c.pending is not None and c.pending[0] != address:
                c._settle(address)
            target = self.call_start + at
            masked = mu.reg_read(T.UC_M68K_REG_SR) & 0x0700 >= 0x0600
            if masked and self.window:
                # a later write of a window whose first write waited: the
                # ticks stay held, as in the plain player's window
                if c.cycles < target:
                    self.counts["mwaited" if kind == "memory" else "waited"] += 1
                    self.counts["cycles"] += target - c.cycles
                    c.cycles = target
                elif c.cycles > target:
                    self.counts["mlate" if kind == "memory" else "late"] += 1
                if kind == "memory":
                    self.consume(mu, address)
                return super().code(mu, address, size, data)
            if c.cycles < target:
                due = None
                if self.next is not None:
                    due = math.ceil(self.at + (self.next - self.base) / T.MFP_PER_CPU)
                if due is not None and due < target:
                    if due > c.cycles:
                        self.counts["cycles"] += due - c.cycles
                        c.cycles = due
                    self.stall_fire = self.firing = True
                    self.m.restart = address
                    mu.emu_stop()
                    return
                self.counts["mwaited" if kind == "memory" else "waited"] += 1
                self.counts["cycles"] += target - c.cycles
                c.cycles = target
            elif c.cycles > target:
                self.counts["mlate" if kind == "memory" else "late"] += 1
                if kind == "mfp":
                    self.counts["most_late"] = max(self.counts["most_late"], c.cycles - target)
            if masked:
                self.window = True
            if kind == "memory":
                self.consume(mu, address)
        super().code(mu, address, size, data)

    def consume(self, mu, address):
        """The plain write the write at address pairs with, used up."""
        d = dest_of(mu, address)
        k = self.mkeys.key(d[0])
        self.mtargets[k].pop(0)
        self.paired_pc = address

    def between(self, at):
        if self.stall_fire:
            self.stall_fire = self.firing = False
            now = self.now()
            i = self.timers.fire_soonest(now + 1e-6)
            if i is not None:
                self.inside += 1
                self.fire(i, now, len(self.m.timed))
            self.soonest()
            return
        super().between(at)


made = [0]


def ticks(module, m, timers):
    made[0] += 1
    return (Recorded if made[0] % 2 else Stalled)(module, m, timers)


_pair = T.buffered_pair


def pair(path, *rest):
    shared["tune"] = os.path.basename(path)
    return _pair(path, *rest)


T.TimedTicks = ticks
T.buffered_pair = pair
T.tempfile.tempdir = T.tempfile.mkdtemp(prefix="ymxr-oracle-run-")
try:
    T.main()
finally:
    for s in stats:
        print("%-40s waited %d writes, %d cycles; %d of %d writes late, the most %d; "
              "%d calls of another count of MFP writes; memory: waited %d, late %d, "
              "unpaired %d" % (
                  (s["tune"] or "?")[:40], s["waited"], s["cycles"], s["late"], s["writes"],
                  s["most_late"], s["unmatched"], s["mwaited"], s["mlate"], s["munpaired"]),
              file=sys.stderr)
