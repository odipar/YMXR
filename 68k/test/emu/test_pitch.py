"""Checks the pitch tables of the core YMXR_sndh-pitch.bin (a proposal, SPEC.md 8.11), under emulation.

Usage: test_pitch.py [-frames=N]

The tune has three voices on three timers, or a voice and the envelope. A row of the tune changes the note, the depth or
the table, or begins a note. The check runs each tick at the rate of its timer, and compares the chip after the tick
with the row that comes next in the source:

- The period is that of the level of this row, from the table of periods that the writer has calculated.
- If the coarse half stays, the tick only writes the fine half. If the level stays, it writes neither.
- If both halves change, the period between the two writes is not below both the old and the new one.
- A row for the envelope writes the shape last.
- After a row that changes the table, the part of the cycle is the same. A note that begins starts at row 0.
- After a stop the table starts again at the row where it was, and after a source for the volume at row 0.
- Init, the play call and the ticks write only in the file of the player, which includes its workspace, and to the
  vectors of the timers and of the spurious interrupt (BINARIES.md 2.7).

The first tune also plays at 16 addresses, 4 KB apart. The rows of a pair do not cross a multiple of 64 KB, so the
player places them later at some of these addresses.

The tools are those of bin, or of the folder in YMXR_BIN.
"""
import math
import os
import subprocess
import sys

from unicorn import UC_HOOK_MEM_WRITE

import pitch
from loaded_tunes import MFP_CLOCK, PLAYER, ROOT, STACK, VECTORS, Machine, parts, word
from test_ymxr import SPURIOUS

BIN = os.environ.get("YMXR_BIN", os.path.join(ROOT, "bin"))


class Frame:
    def __init__(self, wave, period=0, depth=0, begin=False, reset=False, other=None):
        self.wave, self.period, self.depth, self.begin, self.reset = wave, period, depth, begin, reset
        self.other = other

    def differs(self, last):
        """Whether the first tick of the frame writes both halves, after the frame last."""
        return (last is None or self.begin or self.reset or
                (self.wave, self.period, self.depth) != (last.wave, last.period, last.depth))


SINE = [round(8 + 7 * math.sin(2 * math.pi * i / 32)) for i in range(32)]
PEAK = [1 + round(14 * (i if i < 16 else 32 - i) / 16) for i in range(32)]
SAW = [15 - i for i in range(16)]
STEP = [15, 15, 12, 12, 8, 8, 1, 1]
SPEED = [(1.0, 8), (0.25, 10), (2.0, 12), (0.5, 14)]


def timer(wave, period):
    """The prescaler and the count for one tick a row, and one cycle in each period of the note."""
    rate, best = len(wave) * 125000.0 / period, None
    for one in pitch.SELECT[1:]:
        count = max(1, min(256, round(MFP_CLOCK / one / rate)))
        away = abs(MFP_CLOCK / one / count - rate)
        if best is None or away < best[0]:
            best = (away, one, count)
    return best[1:]


def note(wave, period, depth, frames, cents=0, swell=False):
    """A note with a vibrato of this size, or a depth that grows from 0."""
    return [Frame(wave, round(period * 2 ** (cents / 1200 * math.sin(2 * math.pi * i / 8))),
                  round(depth * i / (frames - 1)) if swell else depth, i == 0) for i in range(frames)]


def tables(waves, period, depth, frames):
    """A note that changes its table in every third frame, without a reset of the place. Every sixteenth frame sets the
    place to row 0, and starts no source."""
    return [Frame(waves[i // 3 % len(waves)], period, depth, i == 0, i % 16 == 7) for i in range(frames)]


def stops(first, second, volume):
    """A note whose timer stops, starts again at the place where it was, and then runs a source for the volume. The
    pitch table after that source starts at row 0."""
    def go(wave, frames):
        return [Frame(wave, 568, 96) for i in range(frames)]
    return ([Frame(first, 568, 96, True)] + go(first, 4) + go(None, 3) + go(first, 4) + go(None, 1) + go(second, 4) +
            [Frame(None, other=(volume, [15, 9, 4, 0, 6], (50, 99)))] * 4 + go(second, 3))


def played(voices, effects, count, player=PLAYER):
    """Plays the tune with the file at this address, and checks each tick. Returns the number of ticks and of those that
    write one half alone."""
    tune = pitch.Tune(voices, timer, effects)
    done = subprocess.run([os.path.join(BIN, "ymxr-sndh"), "-carried", "-pitch", "-vbl"], input=tune.file(BIN),
                          capture_output=True)
    assert done.returncode == 0, done.stderr.decode()
    m = Machine()
    m.mu.mem_write(player, done.stdout)
    at, core, bound = parts(done.stdout)
    assert word(core, 22) & 256, "the core has no code for a pitch block"
    strays = []

    def wrote(mu, access, where, size, value, data):
        if not (player <= where and where + size <= player + len(done.stdout) or STACK - 1024 <= where < STACK or
                any(v <= where < v + 4 for v in (SPURIOUS, *VECTORS))):
            strays.append(where)

    m.mu.hook_add(UC_HOOK_MEM_WRITE, wrote, begin=0, end=0x7FFFFF)
    m.call(player, d0=1)
    m.timers.effects = bound[8] & 15
    chip, select = [0] * 16, [0]
    row, rows = [0] * len(voices), [1] * len(voices)
    ticks = alone = 0

    def writes():
        """The registers that the log writes, with their values, in order."""
        out = []
        for one in m.log:
            if isinstance(one, str):
                continue
            where, value = one
            if where & 2:
                chip[select[0]] = value
                out.append((select[0], value))
            else:
                select[0] = value & 15
        m.log.clear()
        return out

    for f in range(count):
        m.log.clear()
        m.call(player + 8)
        changed = [False] * len(voices)
        for k, frames in enumerate(voices):
            now, last = frames[f], frames[f - 1] if f else None
            changed[k] = now.differs(last)
            if now.begin or now.reset or last.other is not now.other:
                row[k] = 0
            elif now.wave:
                row[k] = row[k] * len(now.wave) // rows[k]
            if now.wave:
                rows[k] = len(now.wave)
        writes()
        for effect in m.timers.due(MFP_CLOCK / 50):
            k = effects.index(effect)
            frame, periods = voices[k][f], tune.plays[k][f]
            where = "voice %d, frame %d, row %d" % (k, f, row[k])
            if frame.other:
                m.tick(VECTORS[effect])
                out = [(register, value & 0x7F) for register, value in writes()]
                want = [(frame.other[0], frame.other[1][row[k]])]
                assert out == want, "%s: the other source writes %s, not %s" % (where, out, want)
                row[k] = (row[k] + 1) % len(frame.other[1])
                continue
            assert frame.wave, where + ": a tick after a stop"
            envelope = pitch.is_envelope(frame.wave)
            fine, coarse = (11, 12) if envelope else (2 * k, 2 * k + 1)
            old = chip[coarse] << 8 | chip[fine]
            m.tick(VECTORS[effect])
            out, new = writes(), chip[coarse] << 8 | chip[fine]
            assert new == periods[row[k]], "%s: the period is %d, not %d" % (where, new, periods[row[k]])
            registers = [r for r, value in out]
            if envelope:
                assert registers[-1:] == [13] and out[-1][1] == frame.wave[row[k]][1], where + ": the shape"
                registers.pop()
            if not changed[k]:
                before = pitch.keys(frame.wave)[row[k] - 1] == pitch.keys(frame.wave)[row[k]]
                want = [] if before else [fine] if old >> 8 == new >> 8 else sorted([fine, coarse])
                assert sorted(registers) == want, "%s: writes %s, not %s" % (where, registers, want)
                if len(registers) == 2 and not envelope:
                    between = old & 0xF00 | new & 0xFF if registers[0] == fine else new & 0xF00 | old & 0xFF
                    assert between >= min(old, new), "%s: %d comes between %d and %d" % (where, between, old, new)
                alone += registers == [fine]
            changed[k] = False
            row[k] = (row[k] + 1) % len(frame.wave)
            ticks += 1
    assert not strays, "writes at %s" % ", ".join("$%X" % where for where in strays[:8])
    return ticks, alone


def main(args):
    count = 48
    for one in args:
        assert one.startswith("-frames="), "not a flag: " + one
        count = int(one[8:])
    cases = {
        "three voices": ([note(SINE, 379, 96, 24, 30) + note(SINE, 1136, 96, 24),
                          note(SAW, 568, 48, 12) + note(SAW, 451, 96, 36, swell=True),
                          note(STEP, 284, 96, 48, 40)], (0, 1, 2)),
        "other tables": ([tables([SINE, PEAK, SAW, STEP], 568, 96, 48), tables([SAW, SINE], 902, 40, 48)], (0, 1)),
        "the envelope": ([note(SINE, 716, 48, 48, 20), note(SPEED, 568, 96, 24, 30) +
                          note(SPEED, 426, 200, 24, swell=True)], (0, 1)),
        "stops": ([stops(SINE, PEAK, 8), stops(SAW, SINE, 9), stops(STEP, SAW, 10)], (3, 0, 1)),
    }
    for name, (voices, effects) in cases.items():
        ticks, alone = played([v * (count // len(v) + 1) for v in voices], effects, count)
        print("%s: %d ticks in %d frames have the period of their row, %d of them with the fine half alone" % (
            name, ticks, count, alone))
    voices, effects = cases["three voices"]
    for k in range(16):
        played(voices, effects, 3, PLAYER + 4096 * k)
    print("the first tune plays the same at 16 addresses")


if __name__ == "__main__":
    main(sys.argv[1:])
