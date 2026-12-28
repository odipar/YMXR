"""Checks the core with the pitch table (SPEC.md 9, a proposal), under
emulation. It runs for a few seconds.

Usage: test_pitch.py

The check makes tunes with small moves, far moves, changes of the depth and
changes of the table that keep the place in the cycle, on one voice and on
three. pitch-to-ymxr writes the tune file and ymxr-sndh the SNDH file. The
model of the test calculates the period of each level from the definition in
SPEC.md 9.2.

The ticks come after a random number of instructions, also inside the play
call where the interrupt level allows it. After each tick the test checks:

- The voice has the period of the next row of the source. Inside a play call
  this can be the period of the frame before. A row with the level of the row
  before leaves the chip as it is, so there it can be the period of the last
  tick.
- During the writes, the period is never below both the old and the new one.

After each play call it checks that no write of the call left a voice with a
period below the one before the call and all those of its source, in this frame
and in the one before. At
the end it checks that the player has written only to its workspace.
"""
import json
import math
import os
import random
import struct
import subprocess
import sys
import tempfile

from unicorn import (UC_ARCH_M68K, UC_HOOK_MEM_WRITE, UC_MODE_BIG_ENDIAN, Uc)
from unicorn.m68k_const import (UC_CPU_M68K_M68000, UC_M68K_REG_A0, UC_M68K_REG_A7,
                                UC_M68K_REG_D0, UC_M68K_REG_D7, UC_M68K_REG_PC,
                                UC_M68K_REG_SR)

GO = os.path.join(os.path.dirname(os.path.abspath(__file__)), *[os.pardir] * 3, "go")
LOAD, STACK, DONE = 0x20000, 0x1F000, 0x1000
VECTOR = (0x134, 0x110, 0x120)          # of effects 0, 1 and 2
RTE = 0x4E73
REGISTERS = [*range(UC_M68K_REG_D0, UC_M68K_REG_D7 + 1),
             *range(UC_M68K_REG_A0, UC_M68K_REG_A7 + 1)]
SINE = [round(8 + 7 * math.sin(2 * math.pi * i / 32)) for i in range(32)]
HALF = [8 + (level - 8) // 2 for level in SINE]
SAW = list(range(15, -1, -1))
JUMPS = [8, 11, 0, 14, 7, 7, 1, 5, 3, 11, 15, 12]


def period(position, depth, level):
    """SPEC.md 9.2: the entry of a level, and its period."""
    entry = 2 * position + ((65536 + (level - 8) * depth * (3 * 65536 + 3121)) >> 17)
    return min(4095, math.floor(4096 * 2 ** (-entry / 1024) + 0.5))


def tune_of(voices):
    """The rows for pitch-to-ymxr. A frame of a voice is its table, its
    position, its depth and whether the note begins."""
    frames = len(voices[0])
    column = [[0] * frames for _ in range(33)]
    column[7][0] = 0x80 | 56
    sources = []
    for v, notes in enumerate(voices):
        column[8 + v][0] = 0x80 | 12
        before = None
        for f, (levels, position, depth, begins) in enumerate(notes):
            if levels not in sources:
                sources.append(levels)
            if (levels, position, depth) != before or begins:
                column[2 * v][f] = position & 0xFF
                column[2 * v + 1][f] = 0x90 | position >> 8
            column[30 + v][f] = depth
            if before is None or begins or levels != before[0]:
                column[14 + 4 * v][f] = 0x80 | 28 + v
                column[15 + 4 * v][f] = 0x80 | sources.index(levels) + 1
                column[16 + 4 * v][f] = 0x80 | (0x60 if begins else 0) | 4
                column[17 + 4 * v][f] = 100
            before = levels, position, depth
    return dict(Rate=50, Repeat=0, Effects=(1 << len(voices)) - 1, Columns=column,
                Sources=sources)


class Player:
    """The file in memory, with the chip and the ticks."""

    def __init__(self, file):
        self.mu = Uc(UC_ARCH_M68K, UC_MODE_BIG_ENDIAN)
        self.mu.ctl_set_cpu_model(UC_CPU_M68K_M68000)
        self.mu.mem_map(0, 0x100000)
        self.mu.mem_map(0xFFFF0000, 0x10000)
        self.mu.mem_write(LOAD, file)
        self.mu.hook_add(UC_HOOK_MEM_WRITE, self.wrote, begin=0xFFFF8800, end=0xFFFF88FF)
        self.mu.hook_add(UC_HOOK_MEM_WRITE, self.outside, begin=LOAD + len(file), end=0xFFFFF)
        self.past = []
        self.select, self.chip, self.seen, self.writes = 0, [0] * 16, [], []
        self.context = self.mu.context_save()

    def wrote(self, mu, access, at, size, value, data):
        """A write to the chip: the select register and the data register
        come every four bytes."""
        for i, byte in enumerate((value & (1 << 8 * size) - 1).to_bytes(size, "big")):
            if (at + i) & 3 == 0:
                self.select = byte & 15
            elif (at + i) & 3 == 2:
                self.chip[self.select] = byte
                if self.select < 6:
                    self.seen.append((self.select >> 1, self.tone(self.select >> 1)))
                    self.writes.append(self.seen[-1])

    def outside(self, mu, access, at, size, value, data):
        """A write after the file. The area that init fills is at its end."""
        self.past.append(at - LOAD)

    def tone(self, voice):
        return (self.chip[2 * voice + 1] & 15) << 8 | self.chip[2 * voice]

    def call(self, entry, d0=0, between=None):
        """Calls an entry. between is called at random places. Each instruction
        then runs separately, because the place where the emulator stops after
        several of them is not exact. A read of the status register in Unicorn
        changes the condition codes (test_ymxr.py, status), so the context of
        the CPU is saved before it and restored after it."""
        mu = self.mu
        mu.reg_write(UC_M68K_REG_SR, 0x2300)
        mu.reg_write(UC_M68K_REG_A7, STACK)
        mu.mem_write(STACK, struct.pack(">I", DONE))
        mu.reg_write(UC_M68K_REG_D0, d0)
        at = LOAD + entry
        if between is None:
            mu.emu_start(at, DONE)
            return
        while True:
            for _ in range(random.randrange(1, 60)):
                mu.emu_start(at, DONE, count=1)
                at = mu.reg_read(UC_M68K_REG_PC)
                if at == DONE:
                    return
            mu.context_update(self.context)
            if mu.reg_read(UC_M68K_REG_SR) >> 8 & 7 < 6:
                between()
            mu.context_restore(self.context)

    def tick(self, voice):
        """Runs the handler in the vector of an effect up to its rte. It must
        leave the registers as they are, because it saves none."""
        at = struct.unpack(">I", self.mu.mem_read(VECTOR[voice], 4))[0]
        kept = [self.mu.reg_read(one) for one in REGISTERS]
        for _ in range(8):
            if struct.unpack(">H", self.mu.mem_read(at, 2))[0] == RTE:
                assert kept == [self.mu.reg_read(one) for one in REGISTERS], \
                    "a tick of voice %d changes a register" % voice
                return
            self.mu.emu_start(at, 0, count=1)
            at = self.mu.reg_read(UC_M68K_REG_PC)
        raise AssertionError("a tick of voice %d does not end" % voice)


def check(name, voices, tools):
    """Plays the frames of a tune, and compares every tick with the model."""
    def made(tool, data, *args):
        return subprocess.run([os.path.join(tools, tool), *args], input=data, check=True,
                              stdout=subprocess.PIPE).stdout
    file = made("ymxr-sndh", made("pitch-to-ymxr", json.dumps(tune_of(voices)).encode()), "-vbl")
    player = Player(file)
    player.call(0, 1)
    count = len(voices)
    place, now, old, last = [0] * count, [None] * count, [None] * count, [0] * count
    checked = [0]

    def tick(voice):
        """One tick, of a source that runs."""
        if old[voice] is None:
            return
        before = player.tone(voice)
        player.seen.clear()
        player.tick(voice)
        after = player.tone(voice)
        levels, position, depth = now[voice][:3]
        row = place[voice] % len(levels)
        expected = {period(position, depth, levels[row])}
        if player.playing:
            levels, position, depth = old[voice][:3]
            expected.add(period(position, depth, levels[old_place[voice] % len(levels)]))
        if levels[row] == levels[row - 1]:
            expected.add(last[voice])
        assert after in expected, "%s: frame %d, voice %d, row %d: %d, and not %s" % (
            name, frame, voice, row, after, sorted(expected))
        low = [one for v, one in player.seen if one < min(before, after)]
        assert not low, "%s: frame %d, voice %d: %s between %d and %d" % (
            name, frame, voice, low, before, after)
        last[voice] = after
        place[voice] += 1
        old_place[voice] += 1
        checked[0] += 1

    def between():
        """A tick inside the play call, of a voice without a start in this
        frame: a start stops the timer or has another place."""
        voice = random.randrange(count)
        if not begins[voice]:
            tick(voice)

    for frame in range(len(voices[0])):
        old = now
        now = [notes[frame] for notes in voices]
        begins = [old[v] is None or now[v][3] or now[v][0] != old[v][0] for v in range(count)]
        old_place = place[:]
        for v in range(count):
            if old[v] is None or now[v][3]:
                place[v] = 0
            elif now[v][0] != old[v][0]:
                place[v] = place[v] % len(old[v][0]) * len(now[v][0]) // len(old[v][0])
        old_place = [p if b else q for p, q, b in zip(place, place, begins)]
        player.playing = True
        chip = [player.tone(v) for v in range(count)]
        player.writes.clear()
        player.call(8, between=between)
        player.playing = False
        for v in range(count):
            shortest = min(chip[v], *(
                period(position, depth, level) for one in (old[v], now[v]) if one
                for levels, position, depth, _ in [one] for level in levels))
            low = [one for voice, one in player.writes if voice == v and one < shortest]
            assert not low or old[v] is None, "%s: frame %d, voice %d: the call leaves %s," \
                " and the shortest period is %d" % (name, frame, v, low, shortest)
        old = now
        for _ in range(random.randrange(20, 80)):
            tick(random.randrange(count))
    assert not player.past, "%s: a write %d bytes after the end of the workspace" % (
        name, max(player.past) - len(file) + 1)
    return checked[0]


def main():
    random.seed(9)
    with tempfile.TemporaryDirectory() as tools:
        for tool in ("pitch-to-ymxr", "ymxr-sndh"):
            subprocess.run(["go", "build", "-o", os.path.join(tools, tool), "./cmd/" + tool],
                           cwd=GO, check=True)
        near = [(SINE, 1457 + round(9 * math.sin(i / 3)), 48, i == 0) for i in range(60)]
        far = [(SAW, 1100 + 43 * random.randrange(24), 96, i % 9 == 0) for i in range(60)]
        deep = [(JUMPS, 900 + i // 2, 4 * i, i == 0) for i in range(60)]
        other = [((SINE, HALF, SAW, JUMPS)[i // 5 % 4], 1300 + i // 5 * 20, 96, i % 30 == 0)
                 for i in range(60)]
        # Two rows, and then one level. A level in many places. A small depth, with
        # another coarse half in each frame: period 768 is at position 1,237.
        odd = [[([3, 12] if i < 30 else [9] * 8, 1200 + i, 60 - 2 * i if i < 30 else 0, i == 0)
                for i in range(60)],
               [([5, 11] * 16, 900 + 3 * i, 48, i == 0) for i in range(60)],
               [(JUMPS, 1236 + i % 2 * 2, i % 3, i == 0) for i in range(60)]]
        for name, voices in (("small moves", [near]), ("far moves", [far]), ("depth", [deep]),
                             ("other tables", [other]), ("three voices", [near, far, deep]),
                             ("odd tables", odd)):
            print("%-14s %5d ticks, each with the period of its row" % (
                name, check(name, voices, tools)))


if __name__ == "__main__":
    try:
        main()
    except AssertionError as failed:
        sys.exit("test_pitch: " + str(failed))
