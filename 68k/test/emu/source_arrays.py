"""Checks arrays of sources (SPEC.md, "Proposal: arrays of sources"), under
emulation.

Usage: source_arrays.py [-framesN]

The Go tools make the files, because the Java reference does not read arrays.
There are four checks.

- The same tune with the flag -arrays and without it. It has 120 sources: tone
  periods with several numbers of rows, one source that plays once, volumes,
  and sources for a voice, for the envelope with its shape, and for the noise
  with a volume. Its rows start, retune and stop three timers, on changing
  targets, with a reset of the place and without one. The tune repeats from a
  third of its rows, and the check goes on after the repeat. Both files must
  write the same values to the chip in each frame and in each tick.
- A tune with 1,400 sources, more than a source column numbers. Its arrays are
  in groups with a room for the handlers in each. Each tick must write
  the fine value and then the coarse value of the row that the model below
  calculates from the tune.
- Two tunes with sources whose coarse values change in few rows: one of 300
  sources with five numbers of rows, and one of 1,000. Their arrays have lists
  of runs. After each tick, the chip must have the period of the row, and
  between two writes of a tick the period must not be below both the old and
  the new one. The rows start, retune and stop the timers, start one on the
  voice of a stopped one, set the period of a voice, and reset the place or go
  on from it. Each tune plays a second time with ticks inside the play call,
  directly before a start or a reset of the place masks the interrupts.
- Small tunes with one row that a list of runs does not allow (arrays.go,
  listsPlay). Their arrays must have the coarse columns, and the tunes must
  play as without arrays. Without that row they have lists of runs.

After each run, every byte of the arrays outside the rooms must be the same as
in the file.
"""
import json
import os
import subprocess
import sys
import tempfile

from unicorn import UC_HOOK_CODE, m68k_const

from loaded_tunes import PLAYER, ROOT, VECTORS, Machine, alone, long, parts, word
from test_ymxr import TIMER, Draws, effects_tune

MAGIC = b"YMXA"
ROOMS = {2: 448, 1: 576}        # the bytes of a room (arrays.go, RoomBytes),
                                # by the columns in the header of an array
VERSION = 12                    # of a bound tune with arrays
TIMERS = ((0, "A"), (1, "D"), (2, "B"))     # an effect and its timer
# move.w sr,d5 or move.w sr,-(sp), and then move.w #$2700,sr
MASKS = bytes.fromhex("40C546FC2700"), bytes.fromhex("40E746FC2700")
REGISTERS = [getattr(m68k_const, "UC_M68K_REG_" + name) for name in
             ("SR", "PC", *("D%d" % i for i in range(8)), *("A%d" % i for i in range(8)))]


class Interrupted(Machine):
    """A machine with ticks inside the play call, directly before the player
    masks the interrupts (MASKS). No flag is in use there. In the log, "call"
    follows the writes of such a tick."""

    def __init__(self):
        super().__init__()
        self.rng, self.stopped, self.passed = Draws(45), False, False

    def begins(self, code):
        """Stops at each of the MASKS in the code, which is at PLAYER."""
        def stop(*_):
            self.stopped = not self.passed
            self.passed = False
            if self.stopped:
                self.mu.emu_stop()
        for at in range(0, len(code), 2):
            if code[at:at + 6] in MASKS:
                self.mu.hook_add(UC_HOOK_CODE, stop, None, PLAYER + at, PLAYER + at)

    def run(self, at):
        mu = self.mu
        while True:
            self.stopped = False
            super().run(at)
            if not self.stopped:
                return
            at, self.passed = mu.reg_read(REGISTERS[1]), True
            kept = [mu.reg_read(one) for one in REGISTERS]
            for effect, _ in TIMERS:
                timer = TIMER[effect]
                if self.rng.randint(0, 1) and self.byte(timer["ctrl"]) >> timer["shift"] & 7 \
                        and self.byte(timer["ier"]) & self.byte(timer["ier"] + 12) \
                        & 1 << timer["bit"]:
                    self.tick(VECTORS[effect])
                    self.log.append("call")
            for register, value in zip(REGISTERS, kept):
                mu.reg_write(register, value)


def tools(work):
    """Builds the two tools, and returns a function that runs one."""
    subprocess.run(["go", "build", "-o", work + os.sep, "./cmd/ymxs-to-ymxr",
                    "./cmd/ymxr-sndh"], cwd=os.path.join(ROOT, "go"), check=True)

    def run(name, *args, data=b""):
        done = subprocess.run([os.path.join(work, name), "-silent", *args], input=data,
                              capture_output=True)
        assert done.returncode == 0, "%s %s: %s" % (name, args, done.stderr.decode())
        return done.stdout
    return run


def signed(data, at):
    """The signed long at an offset."""
    return int.from_bytes(data[at:at + 4], "big", signed=True)


def period_source(rng, rows, coarse=None):
    """A source of tone periods, one [fine, coarse] for each row."""
    high = coarse or [rng.randint(0, 15) for _ in range(rows)]
    return [[rng.randint(0, 255), one] for one in high]


def mixed_tune(frames):
    """The tune of the first check."""
    rng, sources = Draws(41), []
    for i in range(80):
        sources.append(("tone", period_source(rng, (8, 16, 24, 32, 1)[i % 5]), 0))
    sources.append(("once", period_source(rng, 40), None))
    for i in range(19):
        sources.append(("volume", [rng.randint(0, 15) for _ in range((2, 16, 1)[i % 3])], 0))
    # sources 101 to 120: a voice, an envelope with its shape, and a noise with
    # a volume; the second value of a voice and of an envelope is the same in
    # many of them
    for i in range(20):
        rows = (4, 8, 12)[i // 3 % 3]
        kind, most = (("voice", (255, 15, 15)), ("buzzer", (255, 1, 15)),
                      ("noise", (31, 15)))[i % 3 if i < 18 else 0]
        sources.append((kind, [[rng.randint(0, high) for high in most]
                               for _ in range(rows)], 0))
    kinds = {kind: [n for n, source in enumerate(sources, 1) if source[0] == kind]
             for kind in ("tone", "once", "volume", "voice", "buzzer", "noise")}
    first = {"tone": 14, "once": 14, "volume": 8, "voice": 17, "buzzer": 21, "noise": 22}
    timers = {}
    for (_, letter), voice in zip(TIMERS, (0, 1, 2)):
        ops, running = {}, False
        for row in range(frames):
            kind = rng.random()
            if not running or kind < 0.6:
                # runs of one kind, so that a start over a source of the same
                # kind is the most common
                if not running or rng.random() < 0.3:
                    name = ("tone", "tone", "tone", "once", "volume", "voice", "noise",
                            "buzzer" if letter == "A" else "voice")[rng.randint(0, 7)]
                source = kinds[name][rng.randint(0, len(kinds[name]) - 1)]
                ops[row] = ("start", source, first[name] + voice * (name != "buzzer"), 200,
                            rng.randint(20, 90), int(rng.random() < 0.3),
                            int(rng.random() < 0.3), 0)
                running = True
            elif kind < 0.7:
                ops[row] = ("retune", 200, rng.randint(20, 90), 0, int(rng.random() < 0.5))
            elif kind < 0.75:
                ops[row], running = ("stop",), False
        timers[letter] = ops
    return effects_tune("arrays and other sources", frames, sources, timers,
                        repeat=frames // 3)


def large_tune(frames):
    """The tune of the second check."""
    rng = Draws(42)
    highs = [[rng.randint(0, 15) for _ in range(64)] for _ in range(30)]
    sources = [("tone", period_source(rng, 64, highs[i % 30]), 0) for i in range(1300)]
    sources += [("short", period_source(rng, 8), 0) for i in range(100)]
    left = list(range(1, 1401))
    timers = {}
    for (_, letter), voice in zip(TIMERS, (0, 1, 2)):
        timers[letter] = {}
    for row in range(frames):
        for (_, letter), voice in zip(TIMERS, (0, 1, 2)):
            # the first rows start every source once, the later ones any of them
            source = left.pop(0) if left else rng.randint(1, 1400)
            first = row == 0
            timers[letter][row] = ("start", source, 14 + voice, 200, rng.randint(40, 120),
                                   int(first or rng.random() < 0.1),
                                   int(first or rng.random() < 0.1), 0)
    return effects_tune("more sources than a column numbers", frames, sources, timers)


def steps(rng, rows, most):
    """Coarse values with at most `most` runs."""
    out, value = [], rng.randint(0, 15)
    ends = sorted({rng.randint(1, rows) for _ in range(rng.randint(1, most) - 1)} | {rows})
    for end in ends:
        out += [value] * (end - len(out))
        value = min(15, max(0, value + rng.randint(-2, 2)))
    return out


def listed_tune(frames, count, lengths, most, by=200, fast=20, slow=90):
    """A tune of the third check, and the operations on its timers. The timers
    have the divisor by, and a count from fast to slow."""
    rng, sources = Draws(43), []
    for i in range(count):
        rows = lengths[i % len(lengths)]
        sources.append(("tone %d" % i, period_source(rng, rows, steps(rng, rows, most)), 0))
    left = list(range(1, count + 1))
    letters, voices = [letter for _, letter in TIMERS], [0, 1, 2]
    timers = {letter: {} for letter in letters}
    registers = {"r%d" % r: [-1] * frames for r in range(6)}
    registers["r7"] = [56] + [-1] * (frames - 1)
    running = [False] * 3
    for row in range(frames - 1):
        # a running timer starts on the voice of a stopped one, which starts
        # on the other voice, in the same row if its effect comes later
        moved, waits = None, None
        if row and not all(running) and any(running) and rng.random() < 0.5:
            stopped = running.index(False)
            moved = running.index(True)
            voices[stopped], voices[moved] = voices[moved], voices[stopped]
            waits = stopped if stopped < moved else None
        for i, letter in enumerate(letters):
            kind = rng.random()
            if rng.random() < 0.2:
                registers["r%d" % (2 * voices[i])][row] = rng.randint(0, 255)
                registers["r%d" % (2 * voices[i] + 1)][row] = rng.randint(0, 15)
            if i == waits or i != moved and not running[i] and row and kind < 0.5:
                continue
            if i == moved or not running[i] or kind < 0.8:
                source = left.pop(0) if left else rng.randint(1, count)
                reset = int(not running[i] or rng.random() < 0.1)
                timers[letter][row] = ("start", source, 14 + voices[i], by,
                                       rng.randint(fast, slow), int(rng.random() < 0.2),
                                       reset, 0)
                running[i] = True
            elif kind < 0.9:
                timers[letter][row] = ("retune", by, rng.randint(fast, slow), 0,
                                       int(rng.random() < 0.5))
            elif kind < 0.95:
                timers[letter][row] = ("stop",)
                running[i] = False
    # at the repeat the voices are in another order
    for i, letter in enumerate(letters):
        if running[i]:
            timers[letter][frames - 1] = ("stop",)
    return effects_tune("lists of runs", frames, sources, timers, registers), timers


def excluded(frames):
    """The small tunes of the fourth check, each as (what the row does, the
    tune, its timers, whether it has lists of runs)."""
    rng = Draws(44)
    tones = [period_source(rng, 32, steps(rng, 32, 4)) for _ in range(2)]
    sources = [("one", tones[0], 0), ("other", tones[1], 0),
               ("volume", [rng.randint(0, 15) for _ in range(8)], 0),
               ("coarse", [rng.randint(0, 15) for _ in range(8)], 0),
               ("noise", [[rng.randint(0, 31), rng.randint(0, 15)] for _ in range(8)], 0)]

    def start(source, target, reset):
        return ("start", source, target, 200, 40, 0, reset, 0)
    first = {"A": {0: start(1, 14, 1), 9: start(2, 14, 0)}, "D": {0: start(2, 15, 1)}}
    for what, lists, more, registers in (
            ("only starts on two voices", True, {}, {}),
            ("a start with a reset after a stop", True,
             {"D": {12: ("stop",), 15: start(1, 15, 1)}}, {}),
            ("a voice that an earlier effect leaves", True,
             {"A": {12: start(2, 16, 0)}, "D": {12: start(1, 14, 0)}}, {}),
            ("a coarse register on each voice", True, {}, {"r1": {12: 3}, "r3": {9: 1},
                                                           "r5": {12: 3}}),
            ("a coarse register in the row of a start", True,
             {"A": {12: start(1, 14, 1)}}, {"r1": {12: 3}}),
            ("a start after a stop, at the old place", False,
             {"D": {12: ("stop",), 15: start(1, 15, 0)}}, {}),
            ("a start after a volume, at the old place", False,
             {"D": {12: start(3, 9, 1), 15: start(1, 15, 0)}}, {}),
            ("a volume at the old place", False, {"D": {12: start(3, 9, 0)}}, {}),
            ("a member for the noise and a volume", False, {"B": {12: start(5, 22, 1)}}, {}),
            ("another timer on the voice", False, {"B": {12: start(4, 1, 1)}}, {}),
            ("a voice that a later effect leaves", False,
             {"A": {12: start(2, 15, 0)}, "D": {12: start(1, 14, 0)}}, {})):
        timers = {letter: {**first.get(letter, {}), **more.get(letter, {})} for letter in "ADB"}
        # a tune file only has the sources that a row starts
        used = sorted({op[1] for ops in timers.values() for op in ops.values()
                       if op[0] == "start"})
        timers = {letter: {row: (op[0], used.index(op[1]) + 1, *op[2:]) if op[0] == "start"
                           else op for row, op in ops.items()} for letter, ops in timers.items()}
        for ops in timers.values():
            if ops:
                ops[frames - 1] = ("stop",)     # before the repeat from row 0
        columns = {"r7": [56] + [-1] * (frames - 1)}
        for register, rows in registers.items():
            columns[register] = [rows.get(row, -1) for row in range(frames)]
        yield what, effects_tune(what, frames, [sources[one - 1] for one in used], timers,
                                 columns), timers, lists


def written(log):
    """The writes of a list as pairs of a register and a value."""
    selects, values = log[::2], log[1::2]
    assert all(at == 0x8800 for at, _ in selects) and all(at == 0x8802 for at, _ in values)
    return [(select, value) for (_, select), (_, value) in zip(selects, values)]


def periods(tune, timers, rows, played):
    """Compares the period of the voice after each tick, and between the
    writes of a tick, with the rows of the sources. The tune has rows rows, and
    repeats from the first. Returns the number of ticks, and that of the ticks
    with one write.

    A tick inside the play call can come before or after the operation of the
    row on its timer. So each timer has two sets: what it can play before the
    operation, for the ticks inside the call, and what it can play after it. An
    entry is the source, the place and the fine register."""
    values = [source["values"] for source in tune["tunes"][0]["sources"]]

    def after(op, state):
        if op is None or op[0] == "stop":
            return None if op else state
        if op[0] == "start":
            place = 0 if op[6] else state[1] % len(values[op[1] - 1])
            return op[1] - 1, place, 2 * (op[2] - 14)
        return (state[0], 0, state[2]) if state and op[4] else state

    def stepped(entries, chip, bits):
        """The entries whose next row is on the chip, each at the row after it."""
        out = set()
        for source, place, fine in filter(None, entries):
            row = values[source][place]
            if (chip[fine + 1] << 8 | chip[fine]) & bits == (row[1] << 8 | row[0]) & bits:
                out.add((source, (place + 1) % len(values[source]), fine))
        return out
    now = {VECTORS[effect]: {None} for effect, _ in TIMERS}
    # the voices whose coarse register the row has set, up to the write after it
    chip, waits, count, short = [0] * 16, set(), 0, 0
    for row, log in enumerate(played):
        ops = {VECTORS[effect]: timers[letter].get(row % rows) for effect, letter in TIMERS}
        before = {vector: now[vector] if op else set() for vector, op in ops.items()}
        now = {vector: {after(op, one) for one in now[vector]} for vector, op in ops.items()}
        marks = [at for at, entry in enumerate(log) if isinstance(entry, str)] + [len(log)]
        ticks = [log[at] for at in marks[:-1]]
        inside = len(ticks) - 1 - ticks[::-1].index("call") if "call" in ticks else -1
        for k, (at, end) in enumerate(zip([-1] + marks, marks)):
            pairs = written(log[at + 1:end])
            if at < 0 or log[at] == "call":
                for n, (register, value) in enumerate(pairs):
                    if register in (1, 3, 5):
                        # a write of 15 begins the three of a start, or after a row
                        waits = waits - {register} if value == 15 else waits | {register} \
                            if n < 2 or pairs[n - 2] != (register, 15) else waits
                        value &= 15             # above it are flags of the column
                    chip[register] = value
                continue
            vector = int(log[at].split()[1], 16)
            fine = pairs[0][0] & 14
            old = low = chip[fine + 1] << 8 | chip[fine]
            assert [register for register, _ in pairs] in ([fine], [fine + 1, fine, fine + 1]), \
                "row %d: a tick writes %s" % (row, pairs)
            for register, value in pairs:
                chip[register] = value & 15 if register & 1 else value
                low = min(low, chip[fine + 1] << 8 | chip[fine])
            waits -= {fine + 1} if len(pairs) == 3 else set()
            bits = 0xFF if fine + 1 in waits else 0xFFF
            early = stepped(before[vector], chip, bits) if k <= inside else set()
            late = stepped(now[vector], chip, bits)
            got = chip[fine + 1] << 8 | chip[fine]
            assert (early or late) and low >= min(old, got), "row %d, %s: the period is %03X" \
                " after %s, and the source, the place and the register are %s" % (
                    row, log[at], got, pairs, now[vector])
            before[vector], now[vector] = early, late | {after(ops[vector], one) for one in early}
            count, short = count + 1, short + (len(pairs) == 1)
    return count, short


def expected(tune, frames, played):
    """Compares the ticks of the frames with the rows of the sources. Returns
    the number of ticks."""
    one = tune["tunes"][0]
    values = [source["values"] for source in one["sources"]]
    state = {VECTORS[effect]: [None, 0, 0] for effect, _ in TIMERS}
    count = 0
    for row in range(frames):
        for effect, letter in TIMERS:
            column = one["timer" + letter]
            now = state[VECTORS[effect]]
            now[0] = values[column["source"][row] - 1]
            now[1] = 0 if column["placeReset"][row] == 1 else now[1] % len(now[0])
            now[2] = 2 * (column["target"][row] - 14)
        log = played[row]
        for at, entry in enumerate(log):
            if not isinstance(entry, str):
                continue
            now = state[int(entry.split()[1], 16)]
            source, place, register = now
            fine, coarse = source[place]
            coarse |= 0x80 * (place == len(source) - 1)
            want = ((0x8800, register), (0x8802, fine), (0x8800, register + 1),
                    (0x8802, coarse))
            assert log[at + 1:at + 5] == want, "row %d, %s: a tick writes %s, and row %d of" \
                " its source is %s" % (row, entry, log[at + 1:at + 5], place, want)
            now[1] = (place + 1) % len(source)
            count += 1
    return count


def rooms(sndh):
    """The number of arrays in an SNDH file, that of the rooms, and the bytes
    for the columns in the headers of the arrays."""
    at, found, places, kinds = sndh.find(MAGIC, sndh.find(parts(sndh)[2])), 0, set(), set()
    while at >= 0:
        found += 1
        kinds.add(sndh[at + 4])
        room = signed(sndh, at + 12)
        if room:
            places.add(at + room)
        at = sndh.find(MAGIC, at + 4)
    return found, len(places), kinds


def played(name, sndh, frames, machine=Machine):
    """The frames of a tune. The arrays must be the same after the run, except
    for the rooms."""
    m = machine()
    m.mu.mem_write(PLAYER, sndh)
    at, core, tune = parts(sndh)
    if machine is Interrupted:
        m.begins(sndh[:sndh.find(tune)])
    ring = m.ring(core, tune)
    _, advance = m.call(PLAYER + at, d0=1, a4=ring or 0)
    assert m.read(PLAYER + at + word(core, 24), 1)[0] & 1, "%s: the core's init fails" % name
    out = m.frames(PLAYER + at + 8, frames, advance if ring else 0, tune)
    rows, rooms = set(), set()
    header = sndh.find(MAGIC, sndh.find(tune))
    while header >= 0:
        members, first = word(sndh, header + 6), header + long(sndh, header + 8)
        low, high = (header + signed(sndh, header + at) for at in (16, 20))
        columns, size = sndh[header + 4], 1 << sndh[header + 24]
        rows.update(range(header, first + members * (size + (columns == 1))), range(low, high + 1))
        room = header + signed(sndh, header + 12)
        if room != header:
            rooms.update(range(room, room + ROOMS[columns]))
        header = sndh.find(MAGIC, header + 4)
    after = m.read(PLAYER, len(sndh))
    changed = sorted(at for at in rows - rooms if after[at] != sndh[at])
    assert not changed, "%s: the player writes %d bytes of the arrays, the first at %d" % (
        name, len(changed), changed[0])
    return out


def main():
    frames = next((int(a[len("-frames"):]) for a in sys.argv[1:]
                   if a.startswith("-frames")), 600)
    run = tools(tempfile.mkdtemp())
    tune = json.dumps(mixed_tune(frames)).encode()
    plain, arrays = run("ymxs-to-ymxr", data=tune), run("ymxs-to-ymxr", "-arrays", data=tune)
    files = [run("ymxr-sndh", data=one) for one in (plain, arrays)]
    assert word(parts(files[1])[2], 4) == VERSION, "the tune has no arrays"
    first = alone("the mixed tune", files[0], 3 * frames // 2)
    second = played("the mixed tune with arrays", files[1], 3 * frames // 2)
    for frame, (mine, other) in enumerate(zip(second, first)):
        assert mine == other, "frame %d writes %s with arrays, and %s without" % (
            frame, mine[:12], other[:12])
    ticks = sum(isinstance(one, str) for frame in first for one in frame)
    tune = large_tune(frames)
    file = run("ymxr-sndh", data=run("ymxs-to-ymxr", data=json.dumps(tune).encode()))
    count = expected(tune, frames, played("the large tune", file, frames))
    found, places, kinds = rooms(file)
    assert places > 1 and kinds == {2}, "the arrays have %d rooms" % places
    said = []
    for sources, lengths, most, least in ((300, (8, 16, 24, 32, 64), 6, 0), (1000, (64,), 12, 2)):
        tune, timers = listed_tune(frames, sources, lengths, most)
        file = run("ymxr-sndh", data=run("ymxs-to-ymxr", data=json.dumps(tune).encode()))
        found2, places2, kinds = rooms(file)
        assert kinds == {1} and places2 >= least, "the arrays have the columns %s and %d rooms" % (
            kinds, places2)
        counts = [periods(tune, timers, frames, played("lists", file, 3 * frames // 2, machine))
                  for machine in (Machine, Interrupted)]
        said.append("%d sources with lists of runs in %d arrays and %d rooms, %d ticks, %d with"
                    " one write, and %d more ticks inside the play call" % (
                        sources, found2, places2, *counts[0], counts[1][0] - counts[0][0]))
    small = 0
    for what, tune, timers, lists in excluded(40):
        text = json.dumps(tune).encode()
        files = [run("ymxr-sndh", data=run("ymxs-to-ymxr", *flags, data=text))
                 for flags in ((), ("-arrays",))]
        kinds = rooms(files[1])[2]
        assert kinds == ({1} if lists else {2}), "%s: the arrays have the columns %s" % (what,
                                                                                         kinds)
        with_arrays = played(what, files[1], 60)
        if lists:
            periods(tune, timers, 40, with_arrays)
        else:
            assert with_arrays == alone(what, files[0], 60), "%s: the writes differ" % what
            small += 1
    print("arrays: %d frames and %d ticks as without arrays; 1400 sources in %d arrays and"
          " %d rooms, %d ticks write the rows of the model; %s; %d small tunes without lists of"
          " runs" % (len(first), ticks, found, places, count, "; ".join(said), small))


if __name__ == "__main__":
    main()
