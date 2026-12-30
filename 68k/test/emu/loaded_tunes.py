"""Checks one host player with tunes that a host loads (BINARIES.md 7), under
emulation.

Usage: loaded_tunes.py [-framesN] [flag ...] [tune.ymxr ...]
       loaded_tunes.py -dtx7 [-kK] [-mN] [-framesN] [flag ...]

Without tunes in the arguments, these are the tunes of the conformance kit.
ymxr-sndh -host writes one player for them, with the flags in the
arguments, and ymxr-bind -host makes a host tune of each.

The tunes of the kit are DTX3, except turrican-2-dtx7, for which there is a
second player with the reader of DTX7. With -dtx7 the tunes are the dumps in
DUMPS and the one of wide_tune, packed as DTX7 at unit K, 1 or 2. The reader
places its data in the workspace by the number of live columns, the ring
and the depth of the tune, and these tunes differ in all three. With -mN
all have a ring of N bytes. The rings are 256 bytes apart in the host
player, and 128 in the SNDH file of a tune whose ring is 128 bytes or less.

The check loads the player once, and then one tune after another, each at
the next of five addresses. It compares the chip writes of the frames,
including those of ticks, with the same tune in an SNDH file on the full
core. The ticks come at the rate of each timer, from the model of the MFP
in test_ymxr.py. All tunes use one workspace, and a write past the bytes of
the player and of the tune is an error.

The calls go through the example host in 68k/examples/game.S. With
-buffered or -callbacks they go to the entries of the player, because init
then reads more registers. In a tick, each instruction runs separately and
is translated again, because a tick of the lookup writes the operand of its
next instruction (68k/player/lookup_ticks.S, LKEY).
"""
import json
import os
import re
import struct
import subprocess
import sys
import tempfile
from concurrent.futures import ThreadPoolExecutor

from unicorn import (UC_ARCH_M68K, UC_HOOK_MEM_READ, UC_HOOK_MEM_WRITE, UC_MODE_BIG_ENDIAN,
                     Uc)
from unicorn.m68k_const import (
    UC_CPU_M68K_M68000, UC_M68K_REG_A0, UC_M68K_REG_A1, UC_M68K_REG_A2, UC_M68K_REG_A3,
    UC_M68K_REG_A4, UC_M68K_REG_A5, UC_M68K_REG_A6, UC_M68K_REG_A7, UC_M68K_REG_D0,
    UC_M68K_REG_D1, UC_M68K_REG_D2, UC_M68K_REG_D3, UC_M68K_REG_PC, UC_M68K_REG_SR)

from test_ymxr import (MFP_CLOCK, TIMER, Draws, Timers, assemble, effects_tune, leaves_hosts,
                       leaves_interrupts, leaves_ports)

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.dirname(
    os.path.abspath(__file__)))))
STACK, DONE = 0xE0000, 0xF0000
PLAYER, WORK, HEADER, RING = 0x100002, 0x600000, 0x700000, 0x700100
GAME, VARIABLES = 0xD0000, 0xD8000
MAGIC = 0x594D5852
RELEASE = 10                    # where a host tune has its release
OWN, MEMORY, HEAD = 36, 24, 28     # where the size of the player's part of the
                                   # workspace is, that of a tune's, and a
                                   # tune's near part
SLOTS = 8                       # the slots in the ring of a buffered player
MEMORY_END = 0x800000           # the end of the memory of a machine
# The dumps of ym/test for -dtx7, with 6 to 22 live columns. In this order
# larger and smaller state blocks come after each other.
DUMPS = ("Big - Samantha Fox Strip Poker 6", "Digidrum preempt, built", "Synergy Credits",
         "Turrican - world 4-3", "Turrican 2 - world completed 1")
VECTORS = [timer["vector"] for timer in TIMER]
KEPT = (UC_M68K_REG_D1, UC_M68K_REG_D2, UC_M68K_REG_D3, UC_M68K_REG_A1, UC_M68K_REG_A2,
        UC_M68K_REG_A3, UC_M68K_REG_A4, UC_M68K_REG_A5, UC_M68K_REG_A6)


def word(data, at):
    return struct.unpack(">H", data[at:at + 2])[0]


def long(data, at):
    return struct.unpack(">I", data[at:at + 4])[0]


def tool(name, *args, data=b"", code=0):
    run = subprocess.run([os.path.join(ROOT, "bin", name), "-silent", *args], input=data,
                         capture_output=True)
    assert run.returncode == code, "%s %s: %s" % (name, args, run.stderr.decode())
    return run.stdout


class Machine:
    """A 68000 with 8 MB. log has the writes to the chip in order. A write to a
    port of the chip or to an interrupt of the host is an error, and so is a
    read of the hardware of the host (test_ymxr.py, HOSTS)."""

    def __init__(self):
        self.mu = mu = Uc(UC_ARCH_M68K, UC_MODE_BIG_ENDIAN)
        mu.ctl_set_cpu_model(UC_CPU_M68K_M68000)
        for at, size in ((0, 0x800000), (0xFFFF8000, 0x1000), (0xFFFFF000, 0x1000)):
            mu.mem_map(at, size)
        self.log, self.mfp, self.select = [], [], 0
        self.timers = Timers.of_machine(self, 0)
        self.data = {timer["data"]: i for i, timer in enumerate(TIMER)}
        mu.hook_add(UC_HOOK_MEM_WRITE, self._chip, begin=0xFFFF8800, end=0xFFFF8803)
        mu.hook_add(UC_HOOK_MEM_WRITE, self._wrote, begin=0xFFFFFA00, end=0xFFFFFA2F)
        mu.hook_add(UC_HOOK_MEM_READ, self._reads, begin=0xFFFFFA00, end=0xFFFFFA2F)
        leaves_hosts(mu)

    def _chip(self, mu, access, at, size, value, data):
        """Logs the bytes at the even addresses. The chip ignores the byte at
        an odd one, in which a handler can have the number of its row
        (ticks.S, SQROW)."""
        for lane in range(size):
            if not (at + lane) & 1:
                byte = value >> 8 * (size - 1 - lane) & 0xFF
                if (at + lane) & 2:
                    leaves_ports(self.select, byte)
                else:
                    self.select = byte
                self.log.append(((at + lane) & 0xFFFF, byte))

    def _wrote(self, mu, access, at, size, value, data):
        for lane in range(size):
            byte = value >> 8 * (size - 1 - lane) & 0xFF
            leaves_interrupts(at + lane, byte, self.byte(at + lane))
            self.mfp.append((at + lane, byte))

    def _reads(self, mu, access, at, size, value, data):
        """Sets the MFP registers for a read. The pending and in-service
        registers are 0, because each tick runs to its rte before the next
        read. A data register is the count of its timer."""
        for one in range(at, at + size):
            if 0xFFFFFA0B <= one <= 0xFFFFFA11:
                mu.mem_write(one, b"\0")
            elif one in self.data:
                mu.mem_write(one, bytes([self.timers.counter(self.data[one]) & 0xFF]))

    def byte(self, at):
        return self.read(at, 1)[0]

    def programmed(self):
        """Sends the MFP writes since the last call to the model of the
        timers."""
        self.timers.apply(self.mfp)
        self.mfp.clear()

    def read(self, at, size):
        return bytes(self.mu.mem_read(at, size))

    def call(self, at, d0=0, a0=-1, a1=-1, a4=0, a5=0, a6=0, magic=MAGIC,
             d3=0x1234567):
        """Calls the code at `at` and returns d0 and a0. Every other register
        must be unchanged after it."""
        mu = self.mu
        mu.ctl_flush_tb()
        before = (magic, magic, d3, a1, -1, -1, a4, a5, a6)
        for register, value in zip(KEPT, before):
            mu.reg_write(register, value & 0xFFFFFFFF)
        mu.reg_write(UC_M68K_REG_A0, a0 & 0xFFFFFFFF)
        mu.reg_write(UC_M68K_REG_D0, d0)
        mu.reg_write(UC_M68K_REG_SR, 0x2700)
        mu.mem_write(STACK, struct.pack(">I", DONE))
        mu.reg_write(UC_M68K_REG_A7, STACK)
        mu.emu_start(at, DONE, count=4000000)
        assert mu.reg_read(UC_M68K_REG_PC) == DONE, "a call that does not return"
        assert [mu.reg_read(one) for one in KEPT] == [v & 0xFFFFFFFF for v in before], \
            "a call left a register other than d0 and a0 changed"
        self.programmed()
        return mu.reg_read(UC_M68K_REG_D0), mu.reg_read(UC_M68K_REG_A0)

    def tick(self, vector):
        mu, at = self.mu, long(self.read(vector, 4), 0)
        mu.reg_write(UC_M68K_REG_SR, 0x2700)
        self.log.append("tick %X" % vector)
        for _ in range(1000):
            if self.read(at, 2) == b"\x4e\x73":
                self.programmed()
                return
            mu.ctl_flush_tb()
            mu.emu_start(at, 0, count=1)
            at = mu.reg_read(UC_M68K_REG_PC)
        raise AssertionError("a tick that does not reach its rte")

    def frames(self, play, count, advance, tune, **registers):
        """Plays count frames of the bound tune whose header is in tune.
        Returns the chip writes, with one list for each frame. The ticks of
        a frame come after its play call, which gets the registers in
        registers."""
        out = []
        self.timers.effects = tune[8] & 15
        for _ in range(count):
            if advance:
                self.call(advance, d0=1)
            self.log.clear()
            self.call(play, **registers)
            for effect in self.timers.due(MFP_CLOCK / word(tune, 6)):
                self.tick(VECTORS[effect])
            out.append(tuple(self.log))
        return out

    def ring(self, core, tune):
        """Makes the ring for a buffered core, and returns the address of its
        header for a4 (BINARIES.md 2.12). For another core the result is
        None. tune is the header of the bound tune."""
        flags = word(core, 22)
        if not flags & 128:
            return None
        slot = word(core, 40 if flags & 16 else 36)
        self.behind = RING + slot * SLOTS
        self.mu.mem_write(self.behind, b"\x5A" * (MEMORY_END - self.behind))
        g = 0 if not tune[8] & 15 else 506 if tune[10] & 128 else 102
        self.mu.mem_write(HEADER, struct.pack(">IIHHIIHH", RING, slot * SLOTS, 0, 0, 0, 0, 0, g))
        return HEADER


def parts(sndh):
    """The offset of the core in an SNDH file, the bytes from the core on, and
    those from its first bound tune on."""
    at = sndh.index(b"YMXS") - 12
    core = sndh[at:]
    return at, core, core[long(core, long(core, 28) + 2):]


def stride(image):
    """The bytes from one ring to the next in the reader of an image, from its
    format block (DTX, abi.md 1)."""
    return long(image, 40)


def alone(file, sndh, count):
    """The frames of a tune in an SNDH file."""
    m = Machine()
    m.mu.mem_write(PLAYER, sndh)
    at, core, tune = parts(sndh)
    ring = m.ring(core, tune)
    _, advance = m.call(PLAYER + at, d0=1, a4=ring or 0)
    assert m.read(PLAYER + at + word(core, 24), 1)[0] & 1, "%s: the core's init fails" % file
    return m.frames(PLAYER + at + 8, count, advance if ring else 0, tune)


def wide_tune():
    """A tune as YMXS JSON with 34 live columns, which is more than the 32
    rows of a refill of DTX7. The rows set every register, and each timer
    starts its source again and again, with a mapping. A row only sets the
    register of a timer while that timer is stopped."""
    rng, rows = Draws(34), 320
    highest = (255, 15, 255, 15, 255, 15, 31, 63, 31, 31, 31, 255, 255, 15)
    registers = {"r%d" % r: [rng.randint(0, high) if f % 16 > 9 and rng.random() < 0.5 else -1
                             for f in range(rows)] for r, high in enumerate(highest)}
    timers = {letter: {f + at: op for f in range(0, rows, 16) for at, op in (
        (0, ("start", 1, target, 50, rng.randint(100, 255), 1, 1, 0, [1])), (8, ("stop",)))}
              for letter, target in zip("ABCD", (8, 9, 10, 6))}
    registers["r7"][0] = 56
    return effects_tune("34 live columns", rows, [("fall", list(range(15, -1, -1)), 0)],
                        timers, registers, transformations=[("half", [v // 2 for v in range(32)])])


def packed(flags, work):
    """Makes the tune files for -dtx7 in the folder work, with these flags.
    Returns their paths and the number of live columns of each."""
    paths, live = [], []
    inputs = [(name, "ym-to-ymxr", os.path.join(ROOT, "ym", "test", name + ".ym"))
              for name in DUMPS]
    wide = os.path.join(work, "wide.json")
    with open(wide, "w") as f:
        json.dump(wide_tune(), f)
    for name, converter, file in inputs + [("wide", "ymxs-to-ymxr", wide)]:
        with open(file, "rb") as f:
            run = subprocess.run([os.path.join(ROOT, "bin", converter), *flags],
                                 input=f.read(), capture_output=True)
        assert run.returncode == 0, "%s %s: %s" % (converter, name, run.stderr.decode())
        live.append(int(re.search(r", (\d+) live columns, as DTX7", run.stderr.decode())[1]))
        paths.append(os.path.join(work, name + ".ymxr"))
        with open(paths[-1], "wb") as f:
            f.write(run.stdout)
    assert max(live) > 32, "no tune has more columns than a refill has rows: %s" % live
    return paths, live


def without_the_lookup(host):
    """Whether a core without the lookup plays this host tune. It does not
    have a deferred start, a mapping, a cut, copy from frame or a pitch
    source."""
    return not host[HEAD + 8] & 0xF0 and word(host, HEAD + 4) < 12


def past_the_room(files, count):
    """Checks a tune whose near part is larger than the room. Init then uses
    that part in the host tune. So the tune must play directly after the
    player, and init must return -1 for an address that is out of the reach
    of the ticks. The player is the full core for the tune with the
    smallest near part, so only tunes for a core without the lookup are
    used."""
    plain = []
    for file in files:
        host = tool("ymxr-bind", "-host", data=open(file, "rb").read())
        if without_the_lookup(host):
            plain.append((long(host, 12), file, host))
    small, large = min(plain), max(plain)
    assert small[0] < large[0], "the tunes have near parts of one size"
    player = tool("ymxr-sndh", "-host", "-carried", small[1])
    m = Machine()
    m.mu.mem_write(PLAYER, player)
    # the workspace of the larger tune, if that of the player is smaller
    own, needs = long(player, OWN), long(large[2], MEMORY)
    m.mu.mem_write(PLAYER + 20, struct.pack(">I", max(long(player, 20), own + needs)))
    far, near = 0x400000, (PLAYER + len(player) + 1) & ~1
    for at in (far, near):
        m.mu.mem_write(at, large[2])
    assert m.call(PLAYER, a5=far, a6=WORK)[0] == 0xFFFFFFFF, \
        "init starts a tune whose sources are past the reach of the ticks"
    assert m.call(PLAYER, a5=near, a6=WORK)[0] == 0, \
        "init fails for a tune within the reach of the ticks"
    got = m.frames(PLAYER + 8, count, 0, large[2][HEAD:])
    assert got == alone(large[1], tool("ymxr-sndh", "-carried", large[1]), count), \
        "%s plays otherwise in place than in its SNDH file" % os.path.basename(large[1])
    return "; %s, %d bytes near for a room of %d, in the host tune" % (
        os.path.basename(large[1]), large[0], small[0])


def past_the_workspace(files, count):
    """Checks a tune that needs more than the workspace of the player. Init
    must return -1 and leave the workspace. After the host has written the
    size of a larger workspace to the player, init must start the tune. The
    player is the full core for the tune that needs the least, so only tunes
    for a core without the lookup are used."""
    plain = []
    for file in files:
        host = tool("ymxr-bind", "-host", data=open(file, "rb").read())
        if without_the_lookup(host):
            plain.append((long(host, MEMORY), file, host))
    small, large = min(plain), max(plain)
    assert small[0] < large[0], "the tunes need workspaces of one size"
    player = tool("ymxr-sndh", "-host", "-carried", "-abs", small[1])
    own, size = long(player, OWN), long(player, 20)
    assert size == own + small[0], "the workspace is not the sum of the two"
    m = Machine()
    m.mu.mem_write(PLAYER, player)
    m.mu.mem_write(0x200000, large[2])
    m.mu.mem_write(WORK, b"\x5A" * (own + large[0] + 256))
    assert m.call(PLAYER, a5=0x200000, a6=WORK)[0] == 0xFFFFFFFF, \
        "init starts a tune that needs more than the workspace"
    assert m.read(WORK, own + large[0] + 256) == b"\x5A" * (own + large[0] + 256), \
        "init writes the workspace of a tune it does not start"
    m.mu.mem_write(PLAYER + 20, struct.pack(">I", own + large[0]))
    assert m.call(PLAYER, a5=0x200000, a6=WORK)[0] == 0, \
        "init fails for a tune that needs the whole workspace"
    got = m.frames(PLAYER + 8, count, 0, large[2][HEAD:])
    assert got == alone(large[1], tool("ymxr-sndh", "-carried", large[1]), count), \
        "%s plays otherwise than in its SNDH file" % os.path.basename(large[1])
    assert m.read(WORK + own + large[0], 256) == b"\x5A" * 256, \
        "a write past the sum of the player's bytes and the tune's"
    return "; %s, which needs %d bytes, once the workspace of %d has them" % (
        os.path.basename(large[1]), own + large[0], size)


def main():
    packing = [a for a in sys.argv[1:] if a == "-dtx7" or re.fullmatch(r"-k\d|-m\d+", a)]
    flags = [a for a in sys.argv[1:] if a.startswith("-") and not a.startswith("-frames")
             and a not in packing]
    count = next((int(a[len("-frames"):]) for a in sys.argv[1:] if a.startswith("-frames")), 24)
    kit = os.path.join(ROOT, "doc", "conformance", "tunes")
    files = [a for a in sys.argv[1:] if not a.startswith("-")]
    work = tempfile.mkdtemp()
    live = []
    if packing:
        if files or "-dtx7" not in packing:
            raise SystemExit("-dtx7 has its tunes, and -k and -m are the unit and the ring"
                             " for them")
        files, live = packed(packing, work)
    files = files or sorted(os.path.join(kit, one) for one in os.listdir(kit)
                            if one.endswith(".ymxr") and one != "wrong-version.ymxr")
    # the first tool of the run builds the classes if that is needed
    tool("ymxr-bind", "-host", data=open(files[0], "rb").read())
    with ThreadPoolExecutor(4) as pool:
        # a player with a list for the implicit timers needs tunes with one
        # (BINARIES.md 7)
        fills = [a for a in flags if a == "-lazy" or a.startswith("-restore")]
        tunes = list(pool.map(lambda file: tool("ymxr-bind", "-host", *fills,
                                                data=open(file, "rb").read()), files))
        # a player has one reader, so there is a player for each variant and
        # unit
        shapes = {}
        for file, tune in zip(files, tunes):
            shapes.setdefault(bytes(tune[6:8]), []).append((file, tune))
        # The tunes are compared with the full core, so it shows if the link
        # has left out a block that a tune needs.
        sndhs = dict(zip(files, pool.map(lambda file: tool(
            "ymxr-sndh", "-carried", *flags, file), files)))
        players = dict(zip(shapes, pool.map(lambda one: tool(
            "ymxr-sndh", "-host", *flags, *[file for file, _ in one]), shapes.values())))
    direct = bool({"-buffered", "-callbacks"} & set(flags))
    game, _ = assemble("game.S", sources=os.path.join(ROOT, "68k", "examples"))
    played = moved = 0
    for shape, of in shapes.items():
        player = players[shape]
        core = player[word(player, 18):]
        size, room, own = long(player, 20), long(player, 28), long(player, OWN)
        m = Machine()
        m.mu.mem_write(PLAYER, player)
        m.mu.mem_write(GAME, game)
        m.mu.mem_write(VARIABLES, struct.pack(">IIHI", PLAYER, WORK, 0, 0))
        for vector in VECTORS:
            m.mu.mem_write(vector, struct.pack(">I", 0xC0DE00 + vector))
        host = [m.read(vector, 4) for vector in VECTORS]
        places = (0x200000, 0x20002, (PLAYER + len(player) + 3) & ~3, 0x400000, 0x480006)
        assert m.call(PLAYER, a5=0x200000, a6=WORK, magic=0)[0] == 0xFFFFFFFF, \
            "init without YMXR in d1 and d2 starts a tune"
        for n, (file, tune) in enumerate(of + of[:3]):
            name, at = os.path.basename(file), places[n % len(places)]
            ring = m.ring(core, tune[HEAD:])
            if n % 2:
                if direct:
                    m.call(PLAYER + 4)
                else:
                    m.call(GAME + 8, a1=VARIABLES)
                assert [m.read(vector, 4) for vector in VECTORS] == host, \
                    "%s: exit leaves a vector of the tune" % name
            m.mu.mem_write(at, tune)
            # the bytes behind those of this tune, up to the ring. The ones
            # before them are as the last tune left them
            needs = own + long(tune, MEMORY)
            behind = b"\x5A" * (HEADER - WORK - needs)
            m.mu.mem_write(WORK + needs, behind)
            if direct:
                said, advance = m.call(PLAYER, a4=ring or 0, a5=at, a6=WORK)
                got = m.frames(PLAYER + 8, count, advance if ring else 0, tune[HEAD:])
            else:
                said, _ = m.call(GAME, a0=at, a1=VARIABLES)
                got = m.frames(GAME + 4, count, 0, tune[HEAD:], a1=VARIABLES)
            assert said == 0, "%s: the host player's init fails" % name
            want = alone(file, sndhs[file], count)
            for frame, (one, other) in enumerate(zip(got, want)):
                assert one == other, "%s at $%X plays frame %d otherwise than in its SNDH" \
                    " file: %s where %s" % (name, at, frame, one[:8], other[:8])
            left = bytearray(m.read(at, len(tune)))
            if long(tune, 12) <= room:
                moved += 1
            else:                       # init wrote its three offsets
                past = HEAD + (28 if long(tune, 20) else 24)
                left[HEAD + 16:past] = tune[HEAD + 16:past]
            assert left == tune, "%s: the player writes in the host tune" % name
            assert m.read(WORK + needs, len(behind)) == behind, \
                "%s: a write past the %d bytes that it needs of the workspace" % (name, needs)
            assert not ring or not m.read(m.behind, MEMORY_END - m.behind).strip(b"\x5A"), \
                "%s: a write past the ring" % name
            played += 1
        # a tune of another variant, which the reader cannot read
        m.mu.mem_write(0x200000, bytes(of[0][1][:6]) + bytes([shape[0] ^ 1]) + of[0][1][7:])
        assert m.call(PLAYER, a5=0x200000, a6=WORK)[0] == 0xFFFFFFFF, \
            "init reads a tune that needs another reader"
        # a tune of the next release, and one from before the number was there
        for release in (word(of[0][1], RELEASE) + 1, 0):
            m.mu.mem_write(0x200000, of[0][1])
            m.mu.mem_write(0x200000 + RELEASE, struct.pack(">H", release))
            assert m.call(PLAYER, a5=0x200000, a6=WORK)[0] == 0xFFFFFFFF, \
                "init starts a tune of another release"
        m.log.clear()
        m.call(PLAYER + 8)
        assert not m.log, "play writes the chip where init failed"
        assert direct or m.call(GAME, a0=0x200000, a1=VARIABLES)[0] == 0xFFFFFFFF, \
            "the example starts a tune the player does not read"
        m.call(GAME + 4, a1=VARIABLES)
        assert not m.log, "the example plays where init failed"
    in_place = past_the_room(files, count) + past_the_workspace(files, count) \
        if not flags and len(files) > 1 else ""
    columns = ""
    if live:
        apart = {stride(player[long(player, 32):]) for player in players.values()}
        assert apart == {256}, "the rings of a host player are %s bytes apart" % apart
        images = [tune[long(tune, 16):] for _, _, tune in map(parts, sndhs.values())]
        columns = "; DTX%d at unit %d, %d to %d live columns, rings 256 bytes apart in the" \
            " player and 128 in %d of the SNDH files" % (*next(iter(shapes)), min(live),
                                                         max(live), sum(stride(image) == 128
                                                                        for image in images))
    print("%d host player%s of ymxr-sndh -host%s, %d tunes loaded one after another at five"
          " addresses, %d of them copied near the ticks: each plays its first %d frames as in"
          " its SNDH file on the full core%s%s" % (len(shapes), "s" if len(shapes) > 1 else "",
                              "".join(" " + one for one in flags), played, moved, count,
                              in_place, columns))


if __name__ == "__main__":
    main()
