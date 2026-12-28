"""Checks the pitch tables of the core YMXR_sndh-pitch.bin (a proposal, SPEC.md 8.11), under emulation.

Usage: test_pitch.py [-frames=N]

The tune has three voices on three timers, or a voice and the envelope. A row of the tune changes the note, the depth or
the table, or begins a note. The check runs each tick at the rate of its timer, and compares the chip after the tick
with the row that comes next in the source:

- The period is that of the level of this row, from the table of periods that the writer has calculated.
- If the coarse half stays, the tick only writes the fine half. If the level stays, it writes neither.
- If both halves change, the period between the two writes is not below both the old and the new one. This is so for each
  tick, also for the first one after a change.
- After a play call that starts a source, resets the place or changes a coarse half, the chip has the period of the row
  before the one that comes next. The periods between the writes of the call are not below both either. Every other play
  call leaves the period as it is. If the next rows then have the level of the row before, the period stays until a row
  with another level.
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
import struct
import subprocess
import sys

from unicorn import UC_HOOK_MEM_WRITE
from unicorn.m68k_const import UC_M68K_REG_A7, UC_M68K_REG_D0, UC_M68K_REG_PC, UC_M68K_REG_SR

import pitch
from loaded_tunes import DONE, HEADER, MFP_CLOCK, PLAYER, ROOT, SLOTS, STACK, VECTORS, Machine, parts, word
from test_ymxr import SPURIOUS, TIMER, status

BIN = os.environ.get("YMXR_BIN", os.path.join(ROOT, "bin"))


class Frame:
    def __init__(self, wave, period=0, depth=0, begin=False, reset=False, other=None):
        self.wave, self.period, self.depth, self.begin, self.reset = wave, period, depth, begin, reset
        self.other = other


SINE = [round(8 + 7 * math.sin(2 * math.pi * i / 32)) for i in range(32)]
PEAK = [1 + round(14 * (i if i < 16 else 32 - i) / 16) for i in range(32)]
SAW = [15 - i for i in range(16)]
STEP = [15, 15, 12, 12, 8, 8, 1, 1]
LONG = [round(8 + 7 * math.sin(2 * math.pi * i / 64)) for i in range(64)]
PULSE = [12, 4, 4]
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


class Ahead:
    """A host that calls advance of the buffered player (BINARIES.md 2.12). rng selects when, and for how many frames.
    count is the number of frames that the ring has for the play call, and waits that of the calls of advance that
    append fewer frames than the ring has room for."""

    def __init__(self, m, rng, advance, play):
        self.m, self.rng, self.advance, self.play = m, rng, advance, play
        self.count = self.waits = self.inside = 0
        self.stopped = m.mu.context_save()

    def prepare(self):
        """A call of advance between two ticks. It writes to the workspace and the ring only."""
        most = self.rng.choice((0, 0, 1, 2, 3))
        applied, self.m.programmed = self.m.programmed, lambda: None
        done, _ = self.m.call(self.advance, d0=most)
        self.m.programmed = applied
        self.wrote(done, most)
        assert done or self.count, "advance leaves an empty ring as it is"

    def wrote(self, done, most):
        assert not self.m.log and not self.m.mfp, "advance writes to the chip or to a timer"
        self.count += done
        self.waits += done < (most or SLOTS - 1) and self.count < SLOTS - 1

    def next(self):
        """The play call. If the ring has a frame, the call can also interrupt advance after some of its instructions."""
        if not self.count or self.rng.random() < .5:
            self.m.call(self.play)
            self.count -= self.count > 0
            return
        mu, most = self.m.mu, self.rng.choice((0, 1, 2))
        self.start(self.advance, STACK, most)
        mu.emu_start(self.advance, DONE, count=self.rng.randint(1, self.rng.choice((40, 400, 4000))))
        at = mu.reg_read(UC_M68K_REG_PC)
        if at != DONE:
            mu.context_update(self.stopped)
            self.start(self.play, mu.reg_read(UC_M68K_REG_A7) - 64, 0)
            assert not self.m.log and not self.m.mfp, "advance writes to the chip or to a timer"
            mu.emu_start(self.play, DONE, count=100000)
            assert mu.reg_read(UC_M68K_REG_PC) == DONE, "a play call that does not return"
            log, mfp = list(self.m.log), list(self.m.mfp)
            self.m.log.clear()
            self.m.mfp.clear()
            mu.context_restore(self.stopped)
            mu.ctl_flush_tb()
            mu.emu_start(at, DONE, count=400000)
            assert mu.reg_read(UC_M68K_REG_PC) == DONE, "an advance that does not return"
            self.inside += 1
            self.wrote(mu.reg_read(UC_M68K_REG_D0), most)
            self.m.log[:], self.m.mfp[:] = log, mfp
            self.m.programmed()
        else:
            self.wrote(mu.reg_read(UC_M68K_REG_D0), most)
            self.m.call(self.play)
        self.count -= 1

    def start(self, at, stack, d0):
        mu = self.m.mu
        mu.ctl_flush_tb()
        mu.reg_write(UC_M68K_REG_SR, 0x2700)
        mu.reg_write(UC_M68K_REG_D0, d0)
        mu.mem_write(stack, struct.pack(">I", DONE))
        mu.reg_write(UC_M68K_REG_A7, stack)


def played(voices, effects, count, player=PLAYER, flags=("-carried",), ahead=None):
    """Plays the tune with the file at this address, and checks each tick. flags is the form of the player. With ahead,
    a random.Random, the player is a buffered one and the host calls its advance. Returns the number of ticks and of
    those that write one half alone, and then the host."""
    tune = pitch.Tune(voices, timer, effects)
    done = subprocess.run([os.path.join(BIN, "ymxr-sndh"), "-vbl", *flags], input=tune.file(BIN), capture_output=True)
    assert done.returncode == 0, done.stderr.decode()
    m = Machine()
    m.mu.mem_write(player, done.stdout)
    at, core, bound = parts(done.stdout)
    strays = []

    def wrote(mu, access, where, size, value, data):
        if not (player <= where and where + size <= player + len(done.stdout) or STACK - 1024 <= where < STACK or
                any(v <= where < v + 4 for v in (SPURIOUS, *VECTORS)) or ahead and HEADER <= where < m.behind):
            strays.append(where)

    m.mu.hook_add(UC_HOOK_MEM_WRITE, wrote, begin=0, end=0x7FFFFF)
    host = None
    if ahead:
        host = Ahead(m, ahead, m.call(player, d0=1, a4=m.ring(core, bound))[1], player + 8)
    else:
        m.call(player, d0=1)
    m.timers.effects = bound[8] & 15
    chip, select = [0] * 16, [0]
    row, rows, stale = [0] * len(voices), [1] * len(voices), [False] * len(voices)
    ticks = alone = 0

    def writes(steps=False):
        """The registers that the log writes, with their values, in order. With steps, the chip after each write."""
        out = []
        for one in m.log:
            if isinstance(one, str):
                continue
            where, value = one
            if where & 2:
                chip[select[0]] = value
                out.append(list(chip) if steps else (select[0], value))
            else:
                select[0] = value & 15
        m.log.clear()
        return out

    for f in range(count):
        m.log.clear()
        if host:
            if ahead.random() < .5:
                host.prepare()
            host.next()
        else:
            m.call(player + 8)
        before = list(chip)
        steps = writes(True)
        for k, frames in enumerate(voices):
            now, last, place = frames[f], frames[f - 1] if f else None, row[k]
            if now.begin or now.reset or last.other is not now.other:
                row[k] = 0
            elif now.wave:
                row[k] %= len(now.wave)
            if not now.wave:
                continue
            rows[k] = len(now.wave)
            fine, coarse = (11, 12) if pitch.is_envelope(now.wave) else (2 * k, 2 * k + 1)
            old, new = before[coarse] << 8 | before[fine], chip[coarse] << 8 | chip[fine]
            where = "voice %d, frame %d, row %d" % (k, f, row[k])
            if not tune.whole[k][f] and not now.reset:
                assert new == old, "%s: the call leaves the period %d, not %d" % (where, new, old)
                stale[k] = True
                continue
            stale[k] = False
            want = tune.plays[k][f][row[k] - 1]
            assert new == want, "%s: the call writes the period %d, not %d" % (where, new, want)
            # a row with a reset first changes the note at the place of before
            least = min([old, new] + ([tune.plays[k][f][place % rows[k] - 1]] if now.reset and not now.begin else []))
            for at in steps:
                between = at[coarse] << 8 | at[fine]
                assert between >= least, "%s: %d comes between %d and %d" % (where, between, old, new)
        due = list(m.timers.due(MFP_CLOCK / 50))
        pause = ahead.randrange(len(due) + 1) if ahead and ahead.random() < .7 else -1
        for i, effect in enumerate(due):
            if i == pause:
                host.prepare()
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
            same = pitch.keys(frame.wave)[row[k] - 1] == pitch.keys(frame.wave)[row[k]]
            stale[k] = stale[k] and same
            want = old if stale[k] else periods[row[k]]
            assert new == want, "%s: the period is %d, not %d" % (where, new, want)
            registers = [r for r, value in out]
            if envelope:
                assert registers[-1:] == [13] and out[-1][1] == frame.wave[row[k]][1], where + ": the shape"
                registers.pop()
            stays = periods[row[k] - 1] >> 8 == new >> 8
            want = [] if same else [fine] if stays else sorted([fine, coarse])
            if row[k] == 0 and len(set(pitch.keys(frame.wave))) == 1 and not envelope:
                want = sorted([fine, coarse])   # a source with one level
            assert sorted(registers) == want, "%s: writes %s, not %s" % (where, registers, want)
            if len(registers) == 2 and not envelope:
                between = old & 0xF00 | new & 0xFF if registers[0] == fine else new & 0xF00 | old & 0xFF
                assert between >= min(old, new), "%s: %d comes between %d and %d" % (where, between, old, new)
            alone += registers == [fine]
            row[k] = (row[k] + 1) % len(frame.wave)
            ticks += 1
    assert not strays, "writes at %s" % ", ".join("$%X" % where for where in strays[:8])
    return (ticks, alone, host) if host else (ticks, alone)


def interrupted(voices, effects, count, flags=("-carried",)):
    """Plays the first frames of a tune, and plays each call once more for each of its instructions, with a tick of the
    first voice before that instruction. A tick only comes where the timer runs and its interrupt is enabled. Checks the
    period after the call and those of the next two ticks. Returns the number of these calls."""
    tune = pitch.Tune(voices, timer, effects)
    done = subprocess.run([os.path.join(BIN, "ymxr-sndh"), "-vbl", *flags], input=tune.file(BIN), capture_output=True)
    assert done.returncode == 0, done.stderr.decode()
    m, player, size = Machine(), PLAYER, len(done.stdout)
    mu, one, vector = m.mu, TIMER[effects[0]], VECTORS[effects[0]]
    mu.mem_write(player, done.stdout)
    m.call(player, d0=1)
    m.timers.effects = parts(done.stdout)[2][8] & 15
    frames, row, rows, calls = voices[0], 0, 1, 0
    chip, select = [0] * 16, [0]
    stopped, spare = mu.context_save(), mu.context_save()

    def writes():
        for where, value in (x for x in m.log if not isinstance(x, str)):
            if where & 2:
                chip[select[0]] = value
            else:
                select[0] = value & 15
        m.log.clear()

    def state():
        return [(at, m.read(at, n)) for at, n in ((player, size), (0x100, 0x40), (0xFFFFFA00, 0x30))]

    def enabled():
        """Whether the timer runs, and the processor and the MFP accept its interrupt."""
        return ((status(mu, spare) >> 8 & 7) < 6 and m.byte(one["ctrl"]) >> one["shift"] & 7 and
                m.byte(one["ier"]) >> one["bit"] & 1 and m.byte(one["ier"] + 12) >> one["bit"] & 1)

    aims = [0]                                      # the writes of the player to the vector

    def aimed(mu, access, where, size, value, data):
        aims[0] += 1

    mu.hook_add(UC_HOOK_MEM_WRITE, aimed, begin=vector, end=vector + 3)

    def called(steps):
        """The play call at level 3, with a tick after this number of instructions, or without one where steps is None.
        Returns the number of writes to the vector before the tick, or None where the call has ended before. The number
        is -1 where a tick cannot come."""
        mu.ctl_flush_tb()
        mu.reg_write(UC_M68K_REG_SR, 0x2300)
        mu.mem_write(STACK, struct.pack(">I", DONE))
        mu.reg_write(UC_M68K_REG_A7, STACK)
        aims[0] = 0
        if steps != 0:
            mu.emu_start(player + 8, DONE, count=steps or 100000)
        else:
            mu.reg_write(UC_M68K_REG_PC, player + 8)
        at = mu.reg_read(UC_M68K_REG_PC)
        if at == DONE:
            return None if steps is not None else aims[0]
        done = aims[0] if enabled() else -1
        if done >= 0:
            mu.context_update(stopped)
            m.tick(vector)
            mu.context_restore(stopped)
        mu.ctl_flush_tb()
        mu.emu_start(at, DONE, count=100000)
        assert mu.reg_read(UC_M68K_REG_PC) == DONE, "a call that does not return"
        return done

    applied = m.programmed
    for f in range(count):
        now, before, old = frames[f], state(), list(chip)
        start = select[0]
        length, key = len(now.wave), pitch.keys(now.wave)
        fine, coarse = (11, 12) if pitch.is_envelope(now.wave) else (0, 1)
        zero, periods = now.begin or now.reset, tune.plays[0][f]
        m.programmed = m.mfp.clear                      # these calls do not reach the model of the timers
        steps, last = 0, called(None) if f else 0
        while f:
            for at, data in before:
                mu.mem_write(at, data)
            chip[:], select[0] = old, start
            m.log.clear()
            done = called(steps)
            if done is None:
                break
            steps += 1
            if done < 0:
                continue
            calls += 1
            switched = done == last > 0             # the tick comes after the last aim of the call
            if zero:
                following = int(switched)
            elif switched:
                following = row % length + 1
            else:
                following = (row + 1) % rows
            following %= length
            writes()
            where = "frame %d, instruction %d, row %d after the call" % (f, steps, following)
            got, stale = chip[coarse] << 8 | chip[fine], not (tune.whole[0][f] or now.reset)
            assert stale or got == periods[following - 1], "%s: the period is %d, not %d" % (
                where, got, periods[following - 1])
            for i in range(2):
                m.tick(vector)
                writes()
                stale = stale and key[following] == key[following - 1]
                old_period, got = got, chip[coarse] << 8 | chip[fine]
                want = old_period if stale else periods[following]
                assert got == want, "%s, tick %d: the period is %d, not %d" % (where, i + 1, got, want)
                following = (following + 1) % length
        for at, data in before:
            mu.mem_write(at, data)
        chip[:], select[0] = old, start
        m.programmed = applied
        m.mfp.clear()
        m.log.clear()
        m.call(player + 8)
        row, rows = 0 if zero else row % length, length
        for effect in m.timers.due(MFP_CLOCK / 50):
            m.tick(VECTORS[effect])
            row = (row + (effect == effects[0])) % rows
        writes()
    return calls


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
        "short and long": ([tables([LONG, PULSE], 568, 96, 48), tables([[15, 0], LONG, STEP], 902, 40, 48)], (2, 3)),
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
    cases = {
        "a slide": [Frame(SINE, period, 96, i == 0, i == 6) for i, period in
                    enumerate((568, 566, 470, 474, 900, 640, 638, 700, 520))],
        "tables of one length": [Frame((SINE, PEAK)[i % 2], 500 + 9 * i, 96, i in (0, 5)) for i in range(8)],
        "tables of other lengths": [Frame((SINE, STEP, LONG, PULSE)[i % 4], 600, 96, i == 0) for i in range(9)],
        "the envelope": [Frame((SPEED, SPEED[:2])[i // 2 % 2], 568 + 40 * i, 96, i == 0) for i in range(8)],
    }
    for name, frames in cases.items():
        print("%s: %d calls with a tick inside have the periods of their rows" % (
            name, interrupted([frames], (0,), len(frames))))


if __name__ == "__main__":
    main(sys.argv[1:])
