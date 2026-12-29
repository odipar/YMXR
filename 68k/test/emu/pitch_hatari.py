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

In one tune (waiting) each source has a cut, and each start after the first is
deferred. Such a start must come at the end of the pass that runs at the play
call of its row, and its note must begin with it.

- After the writes of a tick, the registers must have the expected period. In
  the play call of a frame, a tick can still have the note of the row before.
- A tick without a write must have the level of the tick before it, or the
  same period.
- Each tick for pitchBuzzer writes the shape of its row.
- Every write of a handler must belong to a tick. With -buffered, a play call
  that arms a start can run the next tick itself, before its time
  (doc/buffered.md).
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
from pitch_tunes import PITCH_BUZZER, PITCH_TONE, written, written_tunes
from test_ymxr import (ACCESS, BANNER, CPU_CLOCK, HATARI, HATARI_ENV, HATARI_FLAGS, MFP_CLOCK,
                       MFPW, ROM, TIMER, TOS, VBL_AT, VBLV, VIDEO_CYC, VIDEO_FRAME, WRITE, scale_of,
                       spawned)

FRAMES = 200
FORMS = ([], ["-lean"], ["-buffered"], ["-carried"])

# The tunes whose timers all start in row 0 and keep their rate and source.
PLAYED = ("three voices", "one level", "long", "two timers")

# The starts of the two timers in the tune of waiting. Each has its row, the
# source, the first and the last row of the cut, the prescaler, the count and the
# note. A pass of each cut is shorter than a frame.
WAITING = {"A": ((0, 1, 3, 9, 50, 61, 512), (4, 2, 5, 8, 50, 49, 600), (8, 1, 0, 15, 50, 40, 540),
                 (12, 1, 6, 6, 64, 53, 700), (16, 2, 1, 12, 50, 77, 480)),
           "D": ((0, 3, 1, 6, 64, 60, 300), (5, 4, 0, 3, 64, 71, 340), (9, 4, 2, 7, 100, 48, 320),
                 (13, 3, 4, 4, 50, 99, 280), (17, 3, 0, 7, 64, 50, 310))}

PRESCALERS = (0, 4, 10, 16, 50, 64, 100, 200)

# The most cycles from the start of a frame to the end of its play call, and
# those from a tick to its last write if the timer is then stopped.
CALL, LATE = 16000, 3000


def waiting():
    """A tune in which each start of Timers A and D after the first waits for
    the end of a pass of the cut before it. The tune repeats from row 4, where
    the first of these starts is."""
    waves = [list(range(16)), [15 - row for row in range(16)],
             [[row, (8, 10, 12, 14)[row % 4]] for row in range(8)],
             [[7 - row, (14, 8, 10)[row % 3]] for row in range(8)]]
    names, timers = ("source", "first", "last", "prescaler", "count", "note"), {}
    for letter, starts in WAITING.items():
        timer = {name: {one[0]: one[k] for one in starts} for k, name in enumerate(names, 1)}
        every = {one[0]: 1 for one in starts}
        timer.update(target={0: {"A": PITCH_TONE, "D": PITCH_BUZZER}[letter]}, timerReset=every,
                     placeReset=every, deferred={row: 1 for row in every if row}, detune={0: 1})
        timers[letter] = timer
    return written("starts that wait", 20, waves, [[5 * level for level in range(16)]], timers,
                   repeat=4)


def row_at(tune, frame):
    """The row that a frame of the tune plays."""
    rows, repeat = tune["rows"], tune["repeat"]
    return frame if frame < rows else repeat + (frame - rows) % (rows - repeat)


def starts_of(tune, timer, frames):
    """The starts of a timer in this number of frames, each as its frame and the
    rows of its source from the first to the last of its cut."""
    starts = []
    for frame in range(frames):
        row = row_at(tune, frame)
        if timer["source"][row] > 0:
            values = tune["sources"][timer["source"][row] - 1]["values"]
            if "first" in timer:
                values = values[timer["first"][row]:timer["last"][row] + 1]
            starts.append((frame, values))
    return starts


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
    of these handlers. The writes of TOS are left out.

    The cycles count the video frames, as in under_hatari of test_ymxr.py. The
    trace also has the clock at the exception of each VBL. The exception waits
    while a handler of a timer runs (34 to 142 cycles, in 6 or 7 of 200
    frames), so its clock does not show when the video frame began."""
    events, began = [], 0
    for line in lines:
        begin, at = VBLV.match(line), VIDEO_CYC.search(line)
        if begin:
            began += VIDEO_FRAME
            events.append((began + int(begin.group(1)), "frame", 0, 0, False))
        elif at:
            # Before VBL_AT the trace does not have the line of the new frame
            # yet. Some times in it are a few cycles late (LATE_BY in
            # test_ymxr.py).
            video = int(at.group(1))
            access, chip, mfp = ACCESS.search(line), WRITE.search(line), MFPW.search(line)
            cycle = began + video + (VIDEO_FRAME if video < VBL_AT else 0) \
                + (int(access.group(1)) if access else 0)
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


def compared(tune, letter, events, frames, buffered):
    """Compares the ticks of a timer with its sources. Returns the number of
    its ticks, and of those with a write."""
    timer, effect = tune["timer" + letter], "ADBC".index(letter)
    target, waits = timer["target"][0], "deferred" in timer
    buzzer = target == PITCH_BUZZER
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

    where, ticks, writing, early = 0, 0, 0, 0
    runs = [run for run in runs_of(events, effect) if run[0] >= frames[0]]
    # a program can play one frame more, and its last start can still wait
    starts = starts_of(tune, timer, FRAMES + 1)
    assert len(starts) - 1 <= len(runs) <= len(starts), "Timer %s has %d runs for %d starts" % (
        letter, len(runs), len(starts))
    for k, (start, end, step) in enumerate(runs):
        begun, rows = starts[k]
        rows = rows if buzzer else [[level] for level in rows]
        if waits and k + 1 < len(runs):
            called = frames[starts[k + 1][0]]
            assert int((end - start) / step) % len(rows) == 0 \
                and called < end < called + CALL + len(rows) * step, \
                "run %d of Timer %s has %.2f ticks for %d rows, and ends %d cycles after the" \
                " frame of the next start" % (k, letter, (end - start) / step, len(rows),
                                              end - called)
        def by_play(time):
            """Whether a write is in the play call that arms the next start."""
            return buffered and waits and k + 1 < len(runs) and called <= time < called + CALL

        last = None
        for n in range(1, int((end - start) / step) + 1):
            at, level = start + n * step, rows[(n - 1) % len(rows)][0]
            frame = begun if waits else bisect.bisect_right(frames, at) - 1
            row = row_at(tune, frame)
            allowed = {period(row, level)}
            if not waits and at < frames[frame] + CALL:
                allowed.add(period(row_at(tune, frame - 1), level))
            begin, wrong = where, None
            while where < len(own) and times[own[where]] < min(at + step, end):
                time = times[own[where]]
                if time > at + LATE and by_play(time):
                    break               # play runs the next tick here
                if time < at:
                    early += 1
                    if not by_play(time):
                        wrong = "a write comes before it"
                where += 1
            mine = own[begin:where]
            ticks += 1
            writing += bool(mine)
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
    return ticks, writing, early


def played(run):
    """Plays a tune in one form of the player and compares all its timers.
    Returns the line about the run, and whether it is right."""
    structure, flags = run
    tune = structure["tunes"][0]
    name = "%-16s %-10s" % (tune["title"], " ".join(flags) or "linked")
    with tempfile.TemporaryDirectory(prefix="ymxr-pitch") as work:
        events = trace_of(structure, flags, work)
    # Timer A starts in row 0. Timers C and D can run before that, for the
    # clock of TOS and for the serial port.
    frames = [cycle for cycle, kind, *_ in events if kind == "frame"]
    frames = frames[bisect.bisect_right(frames, runs_of(events, 0)[0][0]) - 1:]
    try:
        counted = [compared(tune, letter, events, frames, "-buffered" in flags) for letter in "ABCD"
                   if "timer" + letter in tune]
    except AssertionError as error:
        return "%s %s" % (name, error), False
    return "%s %4d frames, %5d ticks on Hatari's MFP, %5d with a write," \
        " %d writes early in a play call" % (
        name, len(frames), *map(sum, zip(*counted))), True


def main():
    if sys.argv[1:]:
        raise SystemExit(__doc__)
    structures = [one for _, one in written_tunes() if one["tunes"][0]["title"] in PLAYED]
    assert len(structures) == len(PLAYED), "pitch_tunes.py has other titles than PLAYED"
    structures.append(waiting())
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
