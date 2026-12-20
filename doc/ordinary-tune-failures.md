# Ordinary tune failures

Tested with YMXS 0.7.1 and YMXR 0.14.0, and again with YMXS 0.11.0 and
YMXR 0.20.0 on 2026-11-27. The inputs are valid tunes and ordinary file
conversions. The proposed changes below are for follow-up.

Each section describes a failure at 0.14.0 and ends with the result of
the same reproduction at YMXR 0.20.0 and YMXS 0.11.0. The program shell,
[YMXR_prg.S](../68k/YMXR_prg.S), is the same file at both releases. A
failure run again after 0.40.0 has that result last, and the third column
is empty for the others.

| failure | at 0.20.0 | after 0.40.0 |
|---|---|---|
| [A counted sample stops after one tick](#a-counted-sample-stops-after-one-tick) | the converter reports it | |
| [A two-column source reads its first column twice](#a-two-column-source-reads-its-first-column-twice) | the converter reports it | |
| [A UTF-8 signature blocks ordinary file imports](#a-utf-8-signature-blocks-ordinary-file-imports) | fails | fixed |
| [A PRG row limit restarts at each subtune](#a-prg-row-limit-restarts-at-each-subtune) | fails | fixed |
| [A title can hide the subtune names](#a-title-can-hide-the-subtune-names) | fails | fixed |
| [Automatic advance discards a digit](#automatic-advance-discards-a-digit) | fails | fixed |
| [The number entry timeout depends on the tune rate](#the-number-entry-timeout-depends-on-the-tune-rate) | fails | fixed |
| [A 50 Hz tune speeds up on a monochrome ST](#a-50-hz-tune-speeds-up-on-a-monochrome-st) | fails | fixed |
| [Two fast tone effects can stall an 8 MHz ST](#two-fast-tone-effects-can-stall-an-8-mhz-st) | fails | the tools warn of it |
| [The yellow raster bar undercounts wide effects](#the-yellow-raster-bar-undercounts-wide-effects) | fails | fixed |
| [Shift can stay active after playback ends](#shift-can-stay-active-after-playback-ends) | fails | fixed |

## A counted sample stops after one tick

A 50 Hz tune plays a mapped 8-bit sample on R8 at 25,600 ticks per second.
The YMXS checker accepts it. A 65,536-row sample starts with volume
writes 8, 9, 10, 11. Add one sample row and the first four calls to the
timer vector write 8, 8, 8, 8. The sample stops after the first write
and the vector serves the parked value on later calls. Hatari also
recorded one R8 write for the failing size using the linked PRG at
9,600 ticks per second. The control played consecutive sample rows.

The absolute player stores the number of rows left as a 16-bit value.
The count of 65,536 rolls through zero for a full pass, but the count of
65,537 becomes 1. The lookup handler decrements that word on each tick.
See the counted source setup in [init.S](../68k/player/init.S) and the
counted lookup handlers in [lookup_ticks.S](../68k/player/lookup_ticks.S).

**At 0.20.0.** Since 0.17.0 the converter reports the sample (SPEC.md
8.8): `ymxs-to-sndh` exits 1 in Go and Java with `the source Sample
fills its byte and has 65537 rows, and such a source is 65535 rows at
most`. It exits 1 the same way on the 65,536-row sample, which 0.14.0
played, and the 65,535-row sample starts with volume writes 8, 9, 10,
11. The YMXS 0.11.0 checker accepts all three sizes.

**Open.** Playback of a counted source of more than 65,535 rows.
Chunked playback, below, is one way.

## A two-column source reads its first column twice

The source of a `setToneA` effect has a low and a high byte per row.
The YMXS checker and YMXR exporter accept both sizes below. These are
the first four register pairs written by the absolute player.

| Source rows | R0 and R1 pairs |
|---:|---|
| 65,534 | (200, 4), (201, 5), (202, 6), (203, 7) |
| 65,535 | (200, 200), (200, 200), (200, 200), (200, 200) |

Each DTX1 column is padded to a word. The stride of a 65,535-row column
is 65,536, which becomes zero when written to the 16-bit stride field
in [init.S](../68k/player/init.S). The slot setup uses the zero stride
for the second column in [start.S](../68k/player/start.S). It also reads
the marker from the wrong column. Hatari recorded one R1 write of
200 in the linked PRG. The shorter control started with 4, 5, 6, 7.

**At 0.20.0.** Since 0.17.0 the converter reports the 65,535-row source
(SPEC.md 8.8): `ymxs-to-sndh` exits 1 in Go and Java with `the source
Sample has 2 columns and 65535 rows, and such a source is 65534 rows at
most`. The 65,534-row source writes (200, 4), (201, 5), (202, 6),
(203, 7). The YMXS 0.11.0 checker accepts both sizes.

**Open.** Playback of a source of two or three columns of more than
65,534 rows: keep the full column offsets through init and the start
routines, or play the source in chunks.

## Chunked playback for long sources

As another way to support long sources, YMXR could split any sample or
wavetable of one, two, or three columns at whole-row boundaries. Size
each chunk to fit the handler's row counter and padded column stride.
Keep one logical source so the columns advance together and loop
points, position resets, and remaps use the original row numbers.

At a chunk boundary, the timer handler would switch the row addresses
so the next tick reads the next row at the same rate. The timer keeps
running through the switch. Sources that fit in one chunk could use the
existing handler. Check playback across chunk boundaries, including
loops, position resets, and remaps.

## A UTF-8 signature blocks ordinary file imports

An unchanged tune is accepted by the Go and Java tools. Add a UTF-8
byte order mark at the start of its CSV and both versions of
`ymxs-csv-to-json` exit 1 with `a row before any table opens`. The
same prefix on JSON causes `ymxs-check` and `ymxs-to-prg` to exit 1
with a JSON syntax error. This is a file interoperability case.

**At 0.20.0.** The same. Both versions of `ymxs-csv-to-json` exit 1
with `a row before any table opens`, `ymxs-check` and `ymxs-to-prg`
exit 1 with a JSON syntax error in Go and Java, and so do the Go
`ymxs-to-sndh` and `ymxs-to-ymxr`.

**After 0.40.0.** Fixed. The tools read their input through YMXS 0.14.1,
whose readers skip one byte order mark at the start of a CSV or a JSON
file. The four calls of the reproduction exit 0 in Go and Java. A CSV
file that LibreOffice saved failed for another reason: it fills each line
with commas to the length of the longest, so `### multi` is saved as
`### multi,,,,,,`. YMXS 0.14.1 reads such a file, and carriage returns at
the ends of its lines. `ParityTest` runs a marked JSON file through six
tools, and a CSV file with the mark, the commas and the carriage returns
through `ymxs-csv-to-json`.

## A PRG row limit restarts at each subtune

Export two four-row tunes that each play once with `ymxs-to-prg -r8`.
Hatari plays both tunes and then repeats them past the limit. Over the
250-VBL run, the 50/50 Hz set wrote 120 tune rows, and the 50/60 Hz
set wrote 126. With `-r3` or `-r4`, both sets stopped after the requested
number of rows in the first subtune. Go and Java emitted identical
programs, and 0.13.0 reproduced the same output bytes.

In the program of 0.20.0, [YMXR_prg.S](../68k/YMXR_prg.S), automatic
advance calls `start`, which resets `rows_left` to the original limit. The
limit therefore never reaches zero where every subtune ends before it. The
tool documents `-rROWS` as the number of rows the program plays in
[tools.md, section 13](tools.md#13-ymxr-prg).

**At 0.20.0.** The same. In a 375-VBL run whose first row plays at
VBL 239, the 50/50 Hz set writes 110 tune rows and the 50/60 Hz set
120. With `-r3` and `-r4` both sets stop after the requested number of
rows.

**After 0.40.0.** Fixed. The program counts down one limit over the whole
run, and leaves the call that marks a subtune's end out of it. Both sets
write the eight rows at `-r8` and end. `test_ymxr.py -onlyprogram` runs
two four-row subtunes at 50/50 and 50/60 Hz, with limits before, at and
past the end of each subtune.

To reproduce, create the two versions of the set and open the PRGs in
Hatari. The first tune writes R0 values 64 through 67 and the second
writes 96 through 99. Both programs should end after one pass through
those eight values.

~~~sh
work=$(mktemp -d)
for rate in 50 60; do
    python3 -B - "$rate" <<'PY' >"$work/set.json"
import json
import sys

def tune(title, rate, first):
    return dict(title=title, composer="", writer="", rate=rate, rows=4,
                repeat=None, sources=[], transformations=[],
                registers=dict(r0=list(range(first, first + 4))))

print(json.dumps(dict(format="ymxs", version=7, tunes=[
    tune("First", 50, 64), tune("Second", int(sys.argv[1]), 96),
])))
PY
    ymxs-to-prg -silent -r8 <"$work/set.json" >"$work/RATE$rate.PRG"
done
printf '%s\n' "$work"
~~~

## A title can hide the subtune names

A set with the titles `HDNS Intro` and `Outro` exports with both names
in the SNDH `!#SN` table. The standalone program in Hatari lists
`HDNS Intro` for both subtunes. The same set with `Intro` or
`XHDNS Intro` as its first title lists `Outro` correctly.

The `names` routine of 0.20.0 in [YMXR_prg.S](../68k/YMXR_prg.S) checks
every even offset for `!#SN` and `HDNS`. The first title starts at offset
20, so the letters `HDNS` there end the search. The fallback uses the file
title for every subtune.

**At 0.20.0.** The same. The program lists `HDNS Intro` for both
subtunes. With `XHDNS Intro` or `Intro` as the first title it lists
`Outro` second. The first title starts at offset 20.

**After 0.40.0.** Fixed. The program reads the tag block from one tag to
the next by each tag's length or zero byte, as far as the core. It lists
`Outro` second in the three sets. `test_ymxr.py -onlyprogram` reads the
list with `HDNS`, `!#SN`, `FRMS` and `TIME` in titles and composers, at
even and odd offsets.

## Automatic advance discards a digit

Start the second cue in a set of twelve 50 Hz cues and press `1` while
it plays. The player waits 25 rows for a second digit because the set
includes 10, 11, and 12. If the cue ends after 16 rows, the player
advances to cues 3 and 4. With the same cue set to repeat, the pause
ends and the player selects cue 1.

In the program of 0.20.0, [YMXR_prg.S](../68k/YMXR_prg.S), automatic
advance calls `start`, which clears both the digit and its timeout. The
key loop therefore loses the digit before it can select the subtune.

**At 0.20.0.** The same, with the keys sent through Hatari's command
FIFO. In the set of one-shot cues the player advances from cue 2
through cues 3 to 12, and the digit is lost. In the repeating set it
selects cue 1 when the pause ends.

**After 0.40.0.** Fixed. The digit and the time left on its timeout keep
their values when a tune ends, and a manual selection clears them. In the
set of one-shot cues the player starts cue 3 and then selects cue 1.
`test_ymxr.py -onlyprogram` types one digit and a pair over a change of
cue.

## The number entry timeout depends on the tune rate

In a set of twelve repeating cues, select cue 2 and type `1` and `2`
180 ms apart. With cue 2 at 50 Hz the player selects cue 12. With cue 2
at 200 Hz it selects cue 1 and then cue 2. Both cues repeat, so this
happens during one manual selection.

The key loop of 0.20.0 in [YMXR_prg.S](../68k/YMXR_prg.S) waits 25 played
rows after the first digit. This is 500 ms at 50 Hz and 125 ms at 200 Hz.

**At 0.20.0.** The same: with cue 2 at 50 Hz the player selects cue
12, and with cue 2 at 200 Hz cue 1 and then cue 2.

**After 0.40.0.** Fixed. The pause is half the rate of the clock the
program plays from, counted in that clock's ticks, so it is half a second
at each rate. The player selects cue 12 with cue 2 at 50 Hz and at 200 Hz.
`test_ymxr.py -onlyprogram` types one digit and a pair at 50, 60 and
200 Hz.

## Reproduce the subtune menu failures

Run with the released YMXR tools on the path. The first group of
programs shows the titles on startup. For the second group, open each
program in Hatari, press Right to start cue 2, then immediately press
`1`. Wait about half a second. The repeating set returns to cue 1 and
the set of one-shot cues continues to advance.

For the timeout, open `LOOP.PRG` and then `FAST.PRG`. In each, use Right
to select cue 2, then type `1` and `2` about 180 ms apart. `LOOP.PRG`
selects cue 12. `FAST.PRG` selects cue 1 and then cue 2.

Headless, Hatari reads the keys from a command FIFO (`--cmd-fifo`):
`hatari-event keydown 77` and `hatari-event keyup 77` press and release
Right by its scancode, and `hatari-event keydown 1` the key of the
character 1.

~~~sh
work=$(mktemp -d)
python3 -B - "$work" <<'PY'
import json
from pathlib import Path
import sys

root = Path(sys.argv[1])

def tune(title, rows, repeat, r0):
    return dict(title=title, composer="", writer="", rate=50, rows=rows,
                repeat=repeat, sources=[], transformations=[],
                registers=dict(r0=[r0] + [-1] * (rows - 1)))

def write(name, tunes):
    (root / (name + ".json")).write_text(
        json.dumps(dict(format="ymxs", version=7, tunes=tunes)))

for name, title in (("EVEN", "HDNS Intro"), ("ODD", "XHDNS Intro"),
                    ("PLAIN", "Intro")):
    write(name, [tune(title, 4, 0, 64), tune("Outro", 4, 0, 96)])

for name, repeat in (("SHORT", None), ("LOOP", 0)):
    write(name, [tune(f"Cue {i}", 180 if i == 1 else 16, repeat, 30 + i)
                 for i in range(1, 13)])
fast = [tune(f"Cue {i}", 180 if i == 1 else 16, 0, 30 + i)
        for i in range(1, 13)]
fast[1]["rate"] = 200
write("FAST", fast)
PY
for name in EVEN ODD PLAIN; do
    ymxs-to-prg -silent -r4 <"$work/$name.json" >"$work/$name.PRG"
done
for name in SHORT LOOP FAST; do
    ymxs-to-prg -silent <"$work/$name.json" >"$work/$name.PRG"
done
ymxr-layout -silent <"$work/EVEN.PRG"
printf '%s\n' "$work"
~~~

## A 50 Hz tune speeds up on a monochrome ST

A 50 Hz tune uses Timer C to play a four-row volume waveform at
2,560 ticks a second. Its standalone export uses the VBL for tune
rows because the effect claims Timer C. In Hatari the rows play at
about 50 Hz with the color monitor and 71.5 Hz with the monochrome
monitor. The Timer C effect still runs at 2,560 Hz in monochrome.
The same 50 Hz tune without the effect uses Timer C for its rows
and plays at 50 Hz on both monitors.

The VBL handler in [YMXR_prg.S](../68k/YMXR_prg.S) plays one row at
each display refresh. The 50 Hz assumption also affects an explicit
`-vbl` export and a 50 Hz export with `-perf`.

**At 0.20.0.** The same. The 40 rows play at 50.2 rows a second with
the color monitor and 71.5 with the monochrome monitor, and the Timer C
effect at 2,562 and 2,559 ticks a second. Without the effect the rows
play at 50.0 rows a second on both.

**Proposed fix.** Check the display refresh when the program selects
the VBL. For fixed-rate playback on a display with a different
refresh, use a free MFP timer when one is available. Report a rate
mismatch where VBL timing is required and the requested rate cannot
be met. Test 50 Hz rows with Timer C in use on both monitor types.

**After 0.40.0.** Fixed. Where the display is other than a colour
display at 50 Hz, the program plays the rows from Timer C, or from Timer
D where an effect claims Timer C. With the Timer C effect the rows play
at 50 rows a second on both monitors in Hatari, from the VBL on the
color monitor and from Timer D on the monochrome one. A 50 Hz tune whose
effects claim Timers C and D, an explicit `-vbl` export and one with
`-perf` print `This tune needs a 50 Hz colour display` on another
display and end at a key.

## Two fast tone effects can stall an 8 MHz ST

A 50 Hz tune starts two 16-row tone wavetables on Timers A and D.
Each timer runs at 19,200 Hz. YMXS accepts the tune and reports that
it satisfies the tune rules. YMXR exports a PRG. On an 8 MHz ST in
Hatari, the timer handlers write their tone periods throughout the
run and the first frame never reaches its R6 write. The same PRG at
16 MHz writes all 20 frame markers and exits. At 8 MHz, reducing
both timers to 15,360 Hz also lets the program finish.

The two-column handler spends 152 cycles on an ordinary row before
interrupt entry and return. With those 64 cycles, the two timers
already require about 8.29 million cycles a second, before loop
boundaries and frame processing. See [performance.md](performance.md).
The default PRG export has no check for that combined load.

**At 0.20.0.** The same. At 8 MHz `P32.PRG` writes tone periods
throughout the run and never reaches its first R6 write, and `P40.PRG`
writes all 20 markers; at 16 MHz `P32.PRG` writes all 20. The tick
bands of the next section have the widths they had at 0.14.0.

At 8 MHz the 15,360 Hz control also stalls when exported with
`-perf`. The plain `-vbl` export writes all 20 markers. The raster
version keeps writing tone periods but never writes the first frame
marker. The monitor adds 96 cycles per effect tick, so the two
handlers and their interrupt overhead require about 9.58 million
cycles a second at that rate.

At 0.20.0 the `-perf` build of `P40.json` also never reaches its first
R6 write at 8 MHz, and the `-vbl` build writes all 20 markers.

**After 0.40.0.** Each tool that writes an SNDH file or a PRG warns of
the load ([tools.md](tools.md) 12.6), and writes the file for a faster
machine. `P32.json` has the warning at 119% of the cycles of an 8 MHz ST.
`P40.json` has it with `-perf` alone, at 110%. With Timer A alone both
export without one. The cycles of each kind of tick on the ST, and the
stack against the load, are in [performance.md](performance.md).

The player is the same. At such a load the play call never ends, and the
ticks, which drop the interrupt level, enter one inside another until the
supervisor stack overflows. A guard in the ticks would cost every tune
cycles, and a tune at such a load would still stall.

## Reproduce the timer issues

Export the three tunes below. In Hatari, run `CLAIMC.PRG` on an 8 MHz
ST with `--monitor rgb` and `--monitor mono`. Trace
`psg_write,video_vbl` and compare the time spanned by the 40 R0 writes.
For `P32.PRG` and `P40.PRG`, use the RGB monitor and trace R6. The low
five bits should count from 1 to 20. At 8 MHz only `P40.PRG` writes
those values. At 16 MHz both programs write them. Export `P40.json`
with `-vbl -r20` and `-perf -r20` to compare the two builds at 8 MHz.

~~~sh
work=$(mktemp -d)
python3 -B - "$work" <<'PY'
import json
from pathlib import Path
import sys

root = Path(sys.argv[1])

def tune(title, rows, registers):
    return dict(title=title, composer="", writer="", rate=50, rows=rows,
                repeat=0, sources=[], transformations=[],
                registers=registers)

def start(t, timer, target, count, values):
    n = len(t["sources"]) + 1
    name = "Steps" if target == 8 else f"Wave {n}"
    t["sources"].append(dict(name=name, repeat=0, values=values))
    op = dict(shape=0, source=n, target=target, prescaler=4, count=count,
              timerReset=1, placeReset=1, deferred=0, mapping=0)
    t["timer" + timer] = {k: [v] + [-1] * (t["rows"] - 1)
                          for k, v in op.items()}

def write(name, t):
    (root / (name + ".json")).write_text(
        json.dumps(dict(format="ymxs", version=7, tunes=[t])))

t = tune("Timer C effect", 48, dict(r0=list(range(30, 78))))
start(t, "C", 8, 240, [1, 2, 3, 4])
write("CLAIMC", t)

for count in (32, 40):
    t = tune("L32AD", 20, dict(r6=list(range(1, 21))))
    for i, timer in enumerate("AD"):
        start(t, timer, 14 + i, count, [[30 + i + j, 1 + i]
                                       for j in range(16)])
    write(f"P{count}", t)
PY
ymxs-to-prg -silent -r40 <"$work/CLAIMC.json" >"$work/CLAIMC.PRG"
for name in P32 P40; do
    ymxs-check <"$work/$name.json" >/dev/null
    ymxs-to-prg -silent -r20 <"$work/$name.json" >"$work/$name.PRG"
done
printf '%s\n' "$work"
~~~

## The yellow raster bar undercounts wide effects

Three 50 Hz tunes each run one looping wavetable on Timer A at 600 Hz.
They write one, two or three registers per tick. The yellow bars in
Hatari all average about 1,530 cycles after the first frame. The green
tick bands average 144, 216 and 280 cycles respectively.

The 68000 instruction counter measured these costs on a tick that
advances the source. The handler cost excludes interrupt entry and
return, which the bar also leaves out.

| Registers | Plain handler | Raster handler | Cycles charged to the bar |
|---:|---:|---:|---:|
| 1 | 88 | 184 | 100 |
| 2 | 152 | 248 | 100 |
| 3 | 208 | 304 | 100 |

The wide handlers in [ticks.S](../68k/player/ticks.S) charge the same
`PERF_ON` value as the one-column handler. The wide lookup handlers in
[lookup_ticks.S](../68k/player/lookup_ticks.S) do the same. The bar for
a three-column source charges about half the plain handler's cost.

**At 0.20.0.** The same. The green tick bands average 144, 216 and 280
cycles, and the yellow bars 1,536, 1,521 and 1,521, measured with
[ym/cost.sh](../ym/cost.sh). The handlers of two and three columns in
both files still charge `PERF_ON`.

**Proposed fix.** Set the raster count for each handler path from its
measured cost, including source width, lookup and addressing mode.
Compare the counter with measured instruction cycles for row writes,
wraps and stops. Keep the cycle counts in the raster build.

**After 0.40.0.** Fixed. The ticks count no cycles. The play call computes
the load of the frame ahead from each running timer's rate and the cycles
of a tick of its handler, which each handler of the raster build has in
the word before it, and draws the bar from that (`load.S`). The 12 ticks
of a frame need 2,208, 2,976 and 3,744 cycles, and the bars in Hatari are
2,216, 2,952 and 3,688 cycles where no tick comes in the bar, and 2,293,
3,081 and 3,869 on average over 1,240 frames. `test_ymxr.py -onlybars`
compares the bar with the ticks of 18 tunes, and the word before each
handler with the cycles of its ticks.

**After 0.41.1.** The tune file's bar column replaces that computation
(SPEC.md 1.13): the writer counts the ticks of each frame under `-perf`,
and the program of `ymxr-prg -perf` draws the bar from the column
(BINARIES.md 4.12). The player marks the ticks alone, and `load.S` is
deleted.

To reproduce, use a looping 128-row waveform with Timer A at divisor
64 and count 64. Use `setR8`, `setToneA` and `setVoiceA` in separate
tunes. Export with `-perf -r40` and trace `video_color` under Hatari.
Compare the green and yellow spans after the first frame.

## The raster monitor's cost

This section is information, measured at 0.14.0.

Three songs from `ym/test` ran for 400 rows each in cycle-exact
Hatari on a PAL 8 MHz ST. Both builds used the VBL. A test stub
wrote the same palette markers before and after the SNDH play call
in both runs. The elapsed cycles include the wait for the display
and any effect interrupts during the call.

| Tune | Plain cycles | Raster cycles | Extra cycles | Increase |
|---|---:|---:|---:|---:|
| DBA 2 | 1,669 | 33,527 | 31,858 | 1,909% |
| Synergy Credits | 2,095 | 34,405 | 32,310 | 1,542% |
| Turrican - world 4-3 | 2,009 | 34,782 | 32,773 | 1,631% |

The extra time occupies about 20% of a 160,256-cycle PAL frame.
About 31,900 cycles elapse before the red mark, chiefly while the
player polls for the display beam. The marks and counter add
96 cycles per effect tick. With entry and return included, the
three ticks in the previous section cost 152, 216 and 272 cycles
without the monitor, so the increases are 63%, 44% and 35%. After 0.40.0
a tick's colour costs 40 cycles, and the count in the tick is gone: the
increases are 26%, 19% and 15%.

## Shift can stay active after playback ends

Press left Shift, start a 40-row PRG from TOS, and release the key
while the tune plays. In Hatari with EmuTOS, the caller's BIOS
`Kbshift(-1)` reports left Shift still down after the PRG exits and
again two seconds later. If the key stays down until the PRG exits,
releasing it then clears the bit.

The trace shows TOS reading the press byte `$2A` and the PRG reading
the release byte `$AA`. The key loop in
[YMXR_prg.S](../68k/YMXR_prg.S) reads the keyboard directly with the
TOS keyboard interrupt masked. The press changes the BIOS modifier
state and the release never reaches the BIOS handler.

**At 0.20.0.** The same, in Hatari with TOS 2.06. TOS reads `$2A`, the
program reads `$AA`, and the shift byte, at the address in the ROM
header's `os_kbshift`, has bit 1 set after the program exits and two
seconds later. Where the release comes before the program starts or
after it exits, TOS clears the bit.

**After 0.40.0.** Fixed. The key loop calls TOS's keyboard routine for
each byte that arrives, so TOS reads the release, and the loop reads the
keys pressed from the BIOS ([BINARIES.md](BINARIES.md) 4.6). Before the
fix Control and Alternate stayed down as Shift did, and a letter key down
at the start and released during the tune repeated after the program: 36
characters in two seconds under TOS 1.04 and 2.06, and 46 under EmuTOS.
Under the same three, both Shift keys, Control and Alternate are now up as
the program ends, and the repeat of the letter key has ended.
`test_ymxr.py -onlyprogram` has five keys down at the start, one a run,
and releases each during the tune and at the end.

To reproduce, export a looping 50 Hz tune with `-r40`. From a TOS
launcher, wait until bit 1 of `Kbshift(-1)` is set, then start the
PRG with GEMDOS `Pexec`. Release Shift after the playing line appears.
Read bit 1 again after `Pexec` returns. Repeat with the release after
`Pexec` returns for the control. Hatari's `ikbd_acia` trace shows which
program reads each scan code.

Through Hatari's command FIFO, `hatari-event keydown 42` and
`hatari-event keyup 42` press and release left Shift, and
`hatari-debug m $10c9` reads the shift byte of TOS 2.06. A key event
sent at once after a `hatari-debug` command is lost, so leave a pause
between them.

## Reproduce the long sources

Run from the YMXR root with the released YMXS and YMXR tools on the
path. The probe uses the carried absolute core to compare the same timer
handlers at each size. It requires rmac and Python with Unicorn. At
0.20.0 the converter reports three of the five tunes and writes the
other two, which the probe plays.

~~~sh
work=$(mktemp -d)
python3 -B - "$work" <<'PY'
import json
from pathlib import Path
import sys

root = Path(sys.argv[1])
for wide, sizes in ((False, (65535, 65536, 65537)), (True, (65534, 65535))):
    for size in sizes:
        start = dict(shape=0, source=1, target=14 if wide else 8,
                     prescaler=4, count=24, timerReset=1, placeReset=1,
                     deferred=0, mapping=0 if wide else [1])
        values = ([[200 + i % 8, 4 + i % 4] for i in range(size)] if wide
                  else [128 + 16 * (i % 8) for i in range(size)])
        source = dict(name="Sample", repeat=None, values=values)
        volume = dict(name="Volume", entries=[i >> 4 for i in range(256)])
        tune = dict(title="Sample", composer="", writer="", rate=50,
                    rows=4, repeat=0, registers={}, sources=[source],
                    transformations=[] if wide else [volume],
                    timerA={k: [v, -1, -1, -1] for k, v in start.items()})
        file = root / f"{'wide' if wide else 'counted'}-{size}.json"
        file.write_text(json.dumps(dict(format="ymxs", version=7,
                                        tunes=[tune])))
PY
for file in "$work"/*.json; do
    ymxs-check -silent <"$file" >/dev/null
    ymxs-to-sndh -silent -abs -carried <"$file" >"${file%.json}.sndh" ||
        rm -f "${file%.json}.sndh"
done

ulimit -c 0
python3 -B -X faulthandler - "$work" <<'PY'
from pathlib import Path
import sys

sys.path.insert(0, "68k/test/emu")
from test_ymxr import Machine, TIMER, assemble

for file in sorted(Path(sys.argv[1]).glob("*.sndh")):
    flags = ["-dYMXR_PCREL=0"]
    if file.name.startswith("counted"):
        flags.append("-dYMXR_MAP=1")
    code, symbols = assemble("YMXR_sndh.S", flags)
    data = file.read_bytes()
    core = data.index(b"YMXS", data.index(b"HDNS")) - 12
    assert data[core:core + 28] == code[:28]
    machine = Machine(data, {k: at + core for k, at in symbols.items()}, b"")
    machine.call("core-init", d0=1)
    machine.call("core-play")
    writes = []
    for _ in range(4):
        machine.interrupt(TIMER[0]["vector"])
        writes.append(machine.psg)
    print(file.name, writes)
PY
~~~

## Reproduce the UTF-8 signature

Set `YMXS_REPO` to the YMXS checkout.

~~~sh
work=$(mktemp -d)
input="$YMXS_REPO/doc/conformance/tunes/one-row.json"
ymxs-json-to-csv -silent <"$input" >"$work/plain.csv"
{ printf '\357\273\277'; cat "$work/plain.csv"; } >"$work/bom.csv"
{ printf '\357\273\277'; cat "$input"; } >"$work/bom.json"
ymxs-csv-to-json -silent <"$work/plain.csv" >/dev/null
ymxs-csv-to-json -silent <"$work/bom.csv" >/dev/null
ymxs-check -silent <"$work/bom.json" >/dev/null
ymxs-to-prg -silent <"$work/bom.json" >/dev/null
~~~

## Other coverage

At 0.14.0:

- Both importers and the default YMXR PRG exporter completed on 544
  regular corpus files. The corpus sample is the `YM_CORPUS` collection
  described in [tools.md](tools.md).
- The linked emulator rig played 60 corpus tunes for up to 64 frames
  each, and generated seeds 20 to 119 covered 140 subtunes.
- The linked absolute player matched the reference on 120 generated
  tunes, covering 164 subtunes. A separate linked run matched through
  seed 167. At seed 168 the test generator stopped with a
  `KeyError: 'mapping'` before exporting the tune.
- For 11 YM fixtures, direct export to YMXR and export through YMXS
  produced identical bytes with each of `-k1`, `-k2`, and `-k4`.
  Three multitune or conformance fixtures produced identical native
  and WebAssembly PRGs with each of `-k1`, `-k4`, and `-m960`.
- A linked run from seeds 169 to 319 matched the reference on 214
  subtunes, including 555 retunes and 833 stops. The mixed-rate
  regression passed with SNDH callbacks and in Hatari. Hatari also
  wrote all 48 rows in order on each side of the 50/59 and 50/240 Hz
  test sets. Go and Java produced identical PRGs for the monochrome,
  timer load and 200 Hz number entry examples.
