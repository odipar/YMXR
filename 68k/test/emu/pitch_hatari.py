"""Plays tunes with pitch sources under Hatari, and compares each of their
ticks with the tune.

Usage: pitch_hatari.py

It needs Hatari and a TOS image, as -hatari of test_ymxr.py does (HATARI,
TOS), and an ST that starts at 50 Hz.

Each tune becomes a program with a linked player: the normal one, one with
-lean, one with -buffered, and the complete player with the lookup. The trace
of Hatari has each write to the chip and to the timers, with its time. From
the start of a timer on, its tick n comes n periods later, and plays row
n - 1 of the source. The expected period is that of the level of this row,
from the note, the detune and the scale of the tune, and not from the file
that the player reads.

- After the writes of a tick, the registers must have the expected period. In
  the play call of a frame, a tick can still have the note of the row before.
- A tick without a write must have the level of the tick before it, or the
  same period.
- Each tick for pitchBuzzer writes the shape of its row.
- Every write of a handler must belong to a tick.
"""
import bisect
import json
import os
import re
import struct
import subprocess
import sys
import tempfile
from concurrent.futures import ThreadPoolExecutor

from loaded_tunes import tool
from pitch_tunes import PITCH_BUZZER, PITCH_TONE, written_tunes
from test_ymxr import (ACCESS, BANNER, CPU_CLOCK, HATARI, HATARI_ENV, HATARI_FLAGS, MFP_CLOCK,
                       MFPW, ROM, TIMER, TOS, VBLA, VBLV, VIDEO_CYC, VIDEO_FRAME, WRITE, scale_of,
                       spawned)

FRAMES = 200
FORMS = ([], ["-lean"], ["-buffered"], ["-carried"])

# The tunes whose timers all start in row 0 and keep their rate and source.
PLAYED = ("three voices", "one level", "long", "two timers")

PRESCALERS = (0, 4, 10, 16, 50, 64, 100, 200)

# The most cycles from the start of a frame to the end of its play call, and
# those from a tick to its last write if the timer is then stopped.
CALL, LATE = 16000, 3000


def trace_of(structure, flags, work):
    """Plays a tune as a program under Hatari. Returns the events of the trace
    (events_of)."""
    file = tool("ymxs-to-ymxr", data=json.dumps(structure).encode())
    sndh = tool("ymxr-sndh", "-vbl", *flags, data=file)
    program = tool("ymxr-prg", "-r%d" % FRAMES, data=sndh)
    for name, data in (("TUNE.SND", sndh), ("YMXR.PRG", program)):
        with open(os.path.join(work, name), "wb") as out:
            out.write(data)
    trace = os.path.join(work, "trace.txt")
    run = spawned([HATARI, "--tos", TOS, "--machine", "st", "--cpuclock", "8", "--cpu-exact", "on",
                   "--compatible", "on", "--memsize", "4", *HATARI_FLAGS, "--sound", "off",
                   "--conout", "2", "--fast-forward", "on", "--disable-video", "1",
                   "--run-vbls", str(FRAMES + 400), "--log-level", "fatal",
                   "--trace", "psg_write,video_vbl,mfp_write", "--trace-file", trace, "YMXR.PRG"],
                  cwd=work, env=HATARI_ENV, stdin=subprocess.DEVNULL, capture_output=True,
                  timeout=600)
    said = re.search(BANNER, run.stdout.decode(errors="replace"))
    assert said, "the program did not print its address: %r" % run.stdout[-300:]
    core = sndh.find(b"YMXS") - 12
    # the handlers of the pitch sources are in the workspace (BINARIES.md 1.6)
    handlers = int(said.group(1), 16) + core + struct.unpack(">I", sndh[core + 32:core + 36])[0]
    with open(trace, errors="replace") as lines:
        return events_of(lines, handlers)


def events_of(lines, handlers):
    """The frames and the writes in a trace, each as (cycle, kind, register,
    value, whether a pitch handler wrote it). handlers is the first address
    of these handlers. The writes of TOS are left out."""
    events, clock, exception, seen = [], 0, 0, 0
    for line in lines:
        # The exception of a frame has two lines: its video cycle, and then
        # the clock at that time.
        begin, now, at = VBLV.match(line), VBLA.match(line), VIDEO_CYC.search(line)
        if begin:
            exception = int(begin.group(1))
        elif now:
            # clock is the time at video cycle 0 of this frame
            events.append((int(now.group(2)), "frame", 0, 0, False))
            clock, seen = int(now.group(2)) - exception, exception
        elif at:
            # The video cycle starts again at 0 shortly before the exception,
            # and a tick can come between them. Some times in the trace are a
            # few cycles late (LATE_BY in test_ymxr.py).
            video = int(at.group(1))
            clock += VIDEO_FRAME * (video < seen - 64)
            seen = video
            access, chip, mfp = ACCESS.search(line), WRITE.search(line), MFPW.search(line)
            cycle = clock + video + (int(access.group(1)) if access else 0)
            if chip and int(chip.group(3), 16) < ROM:
                events.append((cycle, "chip", int(chip.group(1), 16), int(chip.group(2), 16),
                               int(chip.group(3), 16) >= handlers))
            elif mfp and int(mfp.group(4), 16) < ROM:
                events.append((cycle, "mfp", 0xFF000000 | int(mfp.group(1), 16),
                               int(mfp.group(2), 16), False))
    return events


def runs_of(events, effect):
    """The runs of a timer, each as (start, end, cycles from tick to tick)."""
    timer, count, on, runs, since, played = TIMER[effect], 0, 0, [], 0, 0
    for cycle, kind, register, value, _ in events:
        if kind != "mfp":
            continue
        if register == timer["data"]:
            count = value or 256
        if register == timer["ctrl"]:
            select = value >> timer["shift"] & (7 if timer["shift"] or effect == 1 else 15)
            if on and not select:
                runs.append((since, cycle, PRESCALERS[on] * played * CPU_CLOCK / MFP_CLOCK))
            elif select and not on:
                since, played = cycle, count
            on = select
    return runs


def compared(tune, letter, events, frames):
    """Compares the ticks of a timer with its source. Returns the number of
    its ticks, and of those with a write."""
    timer, effect = tune["timer" + letter], "ADBC".index(letter)
    target, rows = timer["target"][0], tune["sources"][timer["source"][0] - 1]["values"]
    buzzer = target == PITCH_BUZZER
    rows = rows if buzzer else [[level] for level in rows]
    low = 11 if buzzer else 2 * (target - PITCH_TONE)
    scale = tune["buzzerScale" if buzzer else "toneScale"]
    periods = scale_of(scale["period"], 16 * scale["octave"], scale["octave"])
    notes, now = [], [0, 0]
    for row in range(tune["rows"]):
        for n, name in enumerate(("note", "detune")):
            now[n] = timer[name][row] if timer[name][row] >= 0 else now[n]
        notes.append(tuple(now))

    def period(row, level):
        note, detune = notes[row]
        return periods[note + tune["detunes"][detune - 1]["entries"][level]]

    # the registers after each write to them, and the writes of the handlers
    chip = [one for one in events if one[1] == "chip" and one[2] in (low, low + 1, 13)]
    state, after, times = [0, 0], [], []
    for cycle, _, register, value, _ in chip:
        if register != 13:
            state[register - low] = value
        times.append(cycle)
        after.append(state[1] << 8 | state[0])
    own = [n for n, one in enumerate(chip) if one[4] and (buzzer or one[2] != 13)]

    def near(at, step):
        """The writes to these registers from two ticks before this one to the
        one after it, with their cycles from it."""
        return "\n  ".join("%+8d  R%d = %02x by the %s" % (
            cycle - at, register, value, "tick" if handler else "frame")
            for cycle, _, register, value, handler in chip if -2 * step < cycle - at < 1.5 * step)

    where, ticks, written = 0, 0, 0
    for start, end, step in runs_of(events, effect):
        if start < frames[0]:
            continue
        last = None
        for n in range(1, int((end - start) / step) + 1):
            at, level = start + n * step, rows[(n - 1) % len(rows)][0]
            frame = bisect.bisect_right(frames, at) - 1
            row = frame % tune["rows"]
            allowed = {period(row, level)}
            if at < frames[frame] + CALL:
                allowed.add(period((frame - 1) % tune["rows"], level))
            begin, wrong = where, None
            while where < len(own) and times[own[where]] < min(at + step, end):
                if times[own[where]] < at:
                    wrong = "a write comes before it"
                where += 1
            mine = own[begin:where]
            ticks += 1
            written += bool(mine)
            if mine:
                if after[mine[-1]] not in allowed:
                    wrong = "the period is %d, and not %s" % (after[mine[-1]], allowed)
            elif at < end - LATE:
                have = after[bisect.bisect_right(times, at) - 1]
                if level != last and have not in allowed:
                    wrong = "it has no write, the period is %d, and not %s" % (have, allowed)
            if buzzer and at < end - LATE:
                shapes = [chip[k][3] for k in mine if chip[k][2] == 13]
                if shapes != [rows[(n - 1) % len(rows)][1]]:
                    wrong = "it writes the shapes %s" % shapes
            assert not wrong, "tick %d of Timer %s, at row %d, with level %d: %s\n  %s" % (
                n, letter, row, level, wrong, near(at, step))
            last = level
    assert where == len(own), "%d writes of Timer %s after its last tick" % (
        len(own) - where, letter)
    return ticks, written


def played(run):
    """Plays a tune in one form of the player and compares all its timers.
    Returns the line about the run, and whether it is right."""
    structure, flags = run
    tune = structure["tunes"][0]
    name = "%-12s %-10s" % (tune["title"], " ".join(flags) or "linked")
    with tempfile.TemporaryDirectory(prefix="ymxr-pitch") as work:
        events = trace_of(structure, flags, work)
    # Timer A starts in row 0. Timers C and D can run before that, for the
    # clock of TOS and for the serial port.
    frames = [cycle for cycle, kind, *_ in events if kind == "frame"]
    frames = frames[bisect.bisect_right(frames, runs_of(events, 0)[0][0]) - 1:]
    try:
        counted = [compared(tune, letter, events, frames) for letter in "ABCD"
                   if "timer" + letter in tune]
    except AssertionError as error:
        return "%s %s" % (name, error), False
    return "%s %4d frames, %5d ticks on Hatari's MFP, %5d with a write" % (
        name, len(frames), *map(sum, zip(*counted))), True


def main():
    if sys.argv[1:]:
        raise SystemExit(__doc__)
    structures = [one for _, one in written_tunes() if one["tunes"][0]["title"] in PLAYED]
    assert len(structures) == len(PLAYED), "pitch_tunes.py has other titles than PLAYED"
    wrong = 0
    with ThreadPoolExecutor(4) as pool:
        for line, right in pool.map(played, [(one, flags) for one in structures
                                             for flags in FORMS]):
            print(line)
            wrong += not right
    if wrong:
        raise SystemExit("%d of the runs above are wrong" % wrong)


if __name__ == "__main__":
    main()
