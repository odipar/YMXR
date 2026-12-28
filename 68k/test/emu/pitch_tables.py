"""Checks pitch tables and envelope tables (SPEC.md 9, a proposal), under
emulation.

Usage: pitch_tables.py [flag ...]

ymxr-pitch makes an SNDH file from a test tune, with the flags in the
arguments. Without a flag the check runs for no flag, -joined, -lean, and both.
The tune has a pitch table on each voice. In a second file one voice has an
envelope table, and in a third one a source for the volume, as every tune can
have it. In every row the note or the depth of a voice changes. Some rows
change the table and keep the place in the cycle, and some stop it.

Ticks come after a random number of instructions of the play call, and after
the call. The check calculates every period itself. A tick in the call has the
values of its row before the change or after it, and a tick after the call has
those after it. A tick only writes a period if its level is not that of the row
before. If it writes both halves of a tone period, the period between the two
writes must not be below both the old and the new one. The data register of a
timer must have the length of the interval that begins at the next tick. The
bound tune must be unchanged at the end.
"""
import json
import math
import os
import random
import struct
import subprocess
import sys

from unicorn.m68k_const import UC_M68K_REG_A7, UC_M68K_REG_PC, UC_M68K_REG_SR

from loaded_tunes import DONE, PLAYER, ROOT, STACK, VECTORS, Machine, long
from test_ymxr import status

DATA = (0xFFFFFA1F, 0xFFFFFA25, 0xFFFFFA21)     # of Timers A, D and B
STEPS = [round(2 ** (15.5 - i / 24)) for i in range(24)]
PARTS = [round(2 ** (15.5 - j / 672)) for j in range(28)]
SINE = [round(8 + 7 * math.sin(math.pi * i / 16)) for i in range(32)]
SHORT = SINE[::2]
SAW = [15 - i for i in range(16)]
STEPPED = [8, 15, 15, 12, 12, 12, 3, 3, 1, 1, 1, 1, 6, 6, 9, 9]
LONG = [8] + 4 * [15] + 5 * [12] + 3 * [3] + 8 * [1] + 4 * [6] + 6 * [9] + [8]
SHAPES = [[(8, 1, False), (12, 2, True), (10, 0.5, True), (14, 4, True)],
          [(9, 2, False), (13, 1 / 16, True), (11, 8, True), (15, 1, True)]]


def halves(product, shift):
    """The product shifted right, rounded."""
    return (product >> shift) + (product >> shift - 1 & 1 if shift else 0)


def tone(n):
    """The tone period at a position (SPEC.md 9.2)."""
    return halves(STEPS[n // 28 % 24] * PARTS[n % 28] >> 16, 3 + n // 672)


def envelope(n):
    """The envelope period at a position (SPEC.md 9.5)."""
    return max(1, halves(STEPS[n // 2 % 24] * (45677 if n & 1 else 46341) >> 16, n // 48))


def far(ratio):
    return round(48 * math.log2(ratio))


class Pitch:
    """The rows of a pitch table with a note and a depth: for each row its
    length and the values that its tick writes."""

    def __init__(self, levels, period, depth, longest):
        ratios = [2 ** ((v - 8) * depth / 672) for v in levels]
        note = round(672 * (12 - math.log2(period * sum(ratios) / len(ratios))))
        self.rows = []
        i = 0
        while i < len(levels):
            n = 1
            while 0 < i and n < longest and i + n < len(levels) - 1 and levels[i + n] == levels[i]:
                n += 1
            self.rows.append((n, tone(note + (levels[i] - 8) * depth), levels[i]))
            i += n
        mean = sum(n / p for n, p, _ in self.rows) / len(levels)
        self.cents = abs(1200 * math.log2(mean * period))

    def check(self, k, chip, wrote, voice):
        """Whether the writes of a tick are those of row k. chip is the chip
        before the tick, and changes with the writes."""
        level, before = self.rows[k][2], self.rows[k - 1][2]
        fine, period = 2 * voice, self.rows[k][1]
        old = chip[fine + 1] << 8 | chip[fine]
        for n, (register, value) in enumerate(wrote):
            chip[register] = value
            now = chip[fine + 1] << 8 | chip[fine]
            if register >> 1 != voice or now < min(old, period):
                return False
        return bool(wrote) == (level != before) and now_is(chip, fine, period, wrote)


def now_is(chip, fine, period, wrote):
    return not wrote or chip[fine + 1] << 8 | chip[fine] == period


class Shapes:
    """The rows of an envelope table with a note and a depth."""

    def __init__(self, table, period, depth, longest):
        note = far(32768 / (period / 64))
        scaled = note + far(depth / 96)
        self.rows = [(1, envelope((scaled if s else note) + far(ramps)), shape)
                     for shape, ramps, s in table]
        self.cents = 0

    def check(self, k, chip, wrote, voice):
        for register, value in wrote:
            chip[register] = value
        return [r for r, _ in wrote] in ([11, 13], [11, 12, 13]) and \
            (chip[12] << 8 | chip[11], chip[13]) == self.rows[k][1:]


class Volume:
    """The rows of a source for the volume of a voice."""

    def __init__(self, table, period, depth, longest):
        self.rows, self.cents = [(1, value) for value in table], 0

    def check(self, k, chip, wrote, voice):
        end = 0x80 if k == len(self.rows) - 1 else 0        # the marker
        return wrote == [(8 + voice, self.rows[k][1] | end)]


def timer(rows, period):
    """The count for one tick a row with the prescaler 4."""
    return min(256, round(2457600 / 4 * period / 125000 / rows))


def song(third):
    """The voices of a tune: for each row the kind of the table, the table, the
    period of the note, the depth, and 1 if the note begins or 2 if it ends.
    third is the kind of the table on the last voice."""
    voices = []
    for v, tables in enumerate(((SINE, SHORT), (SAW, STEPPED), (LONG,))):
        rows = []
        for i in range(48):
            table = tables[i // 5 % len(tables) if v < 2 else 0]
            rows.append((Pitch, table, round((568, 300, 420)[v] * 2 ** (0.4 * math.sin(i / (v + 2)))),
                         (i * 7 + 40 * v) % 160, {0: 1, (17, 14, 20)[v]: 2}.get(i % 20, 0)))
        voices.append(rows)
    if third is Volume:
        voices[2] = [(Volume, SAW, 500, 0, {0: 1, 13: 2}.get(i % 16, 0)) for i in range(48)]
    if third is Shapes:
        voices[2] = [(Shapes, SHAPES[i // 6 % 2], round(700 * 2 ** (0.5 * math.sin(i / 5))),
                      24 + i * 5 % 100, int(i % 20 == 0)) for i in range(48)]
    return voices


def tune(voices):
    """The voices as ymxr-pitch reads them. Voice v is on effect v."""
    tables, out, shapes, plain = [], [], None, []
    for v, rows in enumerate(voices):
        if rows[0][0] is Volume:
            plain.append(dict(effect=v, target=8 + v, values=rows[0][1], prescaler=4,
                              count=timer(len(rows[0][1]), rows[0][2]) & 255,
                              frames=[row[4] for row in rows]))
            continue
        frames = []
        for kind, table, period, depth, begin in rows:
            known = SHAPES if kind is Shapes else tables
            if table not in known:
                known.append(table)
            frames.append([known.index(table), period, depth, begin, 4,
                           timer(len(table), period)])
        if rows[0][0] is Shapes:
            shapes = dict(voice=v, effect=v, frames=frames)
        else:
            out.append(dict(effect=v, frames=frames))
    made = dict(rate=50, tables=tables, voices=out, plain=plain)
    if shapes:
        made.update(envelope=shapes, shapes=[[dict(shape=s, ramps=r, scaled=d) for s, r, d in one]
                                             for one in SHAPES])
    return json.dumps(made).encode()


class Player(Machine):
    """A machine whose ticks can come in the play call. counts has the last
    value that was written to the data register of each effect's timer."""

    def __init__(self):
        self.counts = [None] * len(DATA)
        super().__init__()

    def _wrote(self, mu, access, at, size, value, data):
        super()._wrote(mu, access, at, size, value, data)
        if at in DATA:
            self.counts[DATA.index(at)] = value & 255

    def writes(self):
        """The writes to the chip since the last time, as registers and
        values. A write of the register comes before that of the value."""
        out, register = [], None
        for one in self.log:
            if isinstance(one, tuple):
                if one[0] & 2:
                    out.append((register, one[1]))
                else:
                    register = one[1]
        self.log.clear()
        return out

    def broken(self, at, ticks, tick):
        """Calls the code at `at`. tick runs after each number of instructions
        in ticks, if the level is below 6. The context of the CPU is saved
        before the tick and restored after it (test_ymxr.py, status)."""
        mu = self.mu
        mu.ctl_flush_tb()
        mu.reg_write(UC_M68K_REG_SR, 0x2400)
        mu.mem_write(STACK, struct.pack(">I", DONE))
        mu.reg_write(UC_M68K_REG_A7, STACK)
        context = mu.context_save()
        for n in ticks:
            mu.emu_start(at, DONE, count=n)
            at = mu.reg_read(UC_M68K_REG_PC)
            if at == DONE:
                break
            if status(mu, context) >> 8 & 7 < 6:
                tick()
                mu.context_restore(context)
                mu.ctl_flush_tb()
        if at != DONE:
            mu.emu_start(at, DONE, count=1000000)
        assert mu.reg_read(UC_M68K_REG_PC) == DONE, "a play call that does not return"
        self.programmed()


def play(flags, third, seed=1):
    """Plays a tune and checks it. Returns the number of ticks, the number of
    those in a play call, and how far a note is from its frequency at most, in
    cents. The notes have periods of 200 and more, and a period is a whole
    number."""
    draw, voices = random.Random(seed), song(third)
    run = subprocess.run(["go", "run", "./cmd/ymxr-pitch", *flags], input=tune(voices),
                         cwd=os.path.join(ROOT, "go"), capture_output=True)
    assert run.returncode == 0, run.stderr.decode()
    m, chip = Player(), [0] * 16
    m.mu.mem_write(PLAYER, run.stdout)
    m.call(PLAYER, d0=1)
    for register, value in m.writes():
        chip[register] = value
    counted, inside, places = 0, 0, [None] * len(voices)
    joined = "-joined" in flags

    def longest(v, i):
        """Up to how many rows of one level are one row in the note of row i."""
        begin = max(r for r in range(i + 1) if voices[v][r][4])
        end = next((r for r in range(i + 1, len(voices[v])) if voices[v][r][4]), len(voices[v]))
        note = voices[v][begin:end]
        if not joined or note[0][0] is not Pitch or any(one[1] != note[0][1] for one in note):
            return 1
        return max(1, min(8, 256 // max(timer(len(one[1]), one[2]) for one in note)))

    made = [[kind(table, period, depth, longest(v, i))
             for i, (kind, table, period, depth, begin) in enumerate(rows)]
            for v, rows in enumerate(voices)]
    for turn in range(60):                          # the tune repeats after 48 rows
        i = turn % len(voices[0])
        now, begins = [rows[i] for rows in made], [rows[i][4] for rows in voices]
        runs = [v for v in range(len(voices)) if begins[v] == 1 or places[v] and not begins[v]]

        def after(v, place):
            """The place of a voice after its change in this row."""
            table, k = place
            return now[v], k * len(now[v].rows) // len(table.rows)

        def counts(v, *periods):
            """Whether the data register has the length of the interval that
            begins at the next tick, in counts of the timer."""
            right = {timer(len(voices[v][r][1]), voices[v][r][2]) * table.rows[k][0] & 255
                     for table, k in places[v] for r in periods}
            assert m.counts[v] in right, "row %d, voice %d: the data register is %d, not %s" % (
                i, v, m.counts[v], right)

        def tick(v):
            nonlocal counted
            for register, value in m.writes():      # those of the call
                chip[register] = value
            m.tick(VECTORS[v])
            wrote, good, last = m.writes(), set(), None
            for table, k in places[v]:
                if table.check(k, last := list(chip), wrote, v):
                    good.add((table, (k + 1) % len(table.rows)))
            assert good, "row %d, voice %d: a tick wrote %s, and the rows are %s" % (
                i, v, wrote, [(k, table.rows[k]) for table, k in places[v]])
            for register, value in wrote:
                chip[register] = value
            places[v] = good
            counted += 1

        def early():
            nonlocal inside
            v = draw.randrange(len(voices))
            if begins[v] or v not in runs:
                return                              # the row stops the timer
            places[v] = {p for one in places[v] for p in (one, after(v, one))}
            counts(v, i - 1, i)
            tick(v)
            inside += 1

        m.broken(PLAYER + 8, [draw.randrange(1, draw.choice((4, 90))) for _ in range(60)], early)
        for register, value in m.writes():
            chip[register] = value
        for v in range(len(voices)):
            if v not in runs:
                places[v] = None
                assert voices[v][i][0] is not Pitch or begins[v] != 2 or \
                    (chip[2 * v + 1] & 15) << 8 | chip[2 * v] == voices[v][i][2], \
                    "row %d, voice %d: the tone period after the stop is wrong" % (i, v)
                continue
            places[v] = {(now[v], 0)} if begins[v] else {
                one if one[0] is now[v] else after(v, one) for one in places[v]}
        for n in range(40):
            v = runs[n] if n < len(runs) else draw.choice(runs)
            if n >= len(runs):
                tick(v)
            counts(v, i)
    # neither init nor a call nor a tick writes into the bound tune
    at = run.stdout.index(b"YMXB\0\x0C")           # version 12
    size = long(run.stdout, at + 16)
    assert m.read(PLAYER + at, size) == run.stdout[at:at + size], "the bound tune has changed"
    worst = max(one.cents for rows in made for one in rows)
    assert worst < 5, "a note is %.2f cents beside its frequency" % worst
    return counted, inside, worst


def main():
    asked = [a for a in sys.argv[1:] if a.startswith("-")]
    for flags in [asked] if asked else [[], ["-joined"], ["-lean"], ["-lean", "-joined"]]:
        counted, inside, cents = zip(*(play(flags, third) for third in (Pitch, Shapes, Volume)))
        print("ymxr-pitch%s: %d ticks have the values of their rows, %d of them in a play call, "
              "and each note is within %.1f cents"
              % ("".join(" " + one for one in flags), sum(counted), sum(inside), max(cents)))


if __name__ == "__main__":
    main()
