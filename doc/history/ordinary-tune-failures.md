# Conversion and playback failures by release

These are failures that were found with ordinary tunes, what caused
each, and the release that corrected it. Read it if an older file or
program does not play as it should. The tests were first done with YMXS
0.7.1 and YMXR 0.14.0, and again on 2026-11-27 with YMXS 0.11.0 and YMXR
0.20.0. Both used the same [program stub](../../68k/YMXR_prg.S). An
earlier version of this document has [the investigations and five
scripts that reproduce them][history].

[history]: https://github.com/odipar/YMXR/blob/8cf41017d08e74f80a1954389c3e2ada1c1fe2c1/doc/ordinary-tune-failures.md

**Limits in release 0.49.0.** Two of these remain. A [very long
source](#a-counted-sample-stops-after-one-tick) is an error of the
conversion. [Very fast
effects](#two-fast-tone-effects-can-stall-an-8-mhz-st) can stall the
playback, and the tools warn about them. Where a section has "after
0.40.0", release 0.41.0 was the first with the correction.

## A counted sample stops after one tick

The test is a sample with 8-bit values and a mapping, which plays on R8
at 25,600 ticks a second. YMXS 0.11.0 accepted all three lengths in the
table. But the player counts the remaining rows in 16 bits.
[init.S](../../68k/player/init.S) sets that number, and the
[handler](../../68k/player/lookup_ticks.S) lowers it at each tick. With
65,537 rows it begins at 1.

| Rows | First four vector calls | Count at start |
|---:|---|---|
| 65,535 | 8, 9, 10, 11 (0.20.0) | 65,535 |
| 65,536 | 8, 9, 10, 11 | 0, wraps for a full pass |
| 65,537 | 8, 8, 8, 8 | 1, then parked after one write |

In Hatari, at 9,600 ticks a second, a linked program wrote R8 only once
at the length that fails. With a length that fits it played one row
after another.

**Since 0.17.0** such a source is an error. `ymxs-to-sndh` exits with 1
above 65,535 rows, in Go and in Java (SPEC.md 8.8). For example, `the
source Sample fills its byte and has 65537 rows, and such a source is
65535 rows at most`. Longer sources cannot be played yet. See [a
possible way](#chunked-playback-for-long-sources).

## A two-column source reads its first column twice

The test is a source with two columns on `setToneA`, for R0 and R1. YMXS
and the exporter of that time accepted both lengths in the table. The
longer one wrote the value of R0 to R1 as well.

| Source rows | R0 and R1 pairs |
|---:|---|
| 65,534 | (200, 4), (201, 5), (202, 6), (203, 7) |
| 65,535 | (200, 200), (200, 200), (200, 200), (200, 200) |

A column begins at an even offset, so 65,535 rows need 65,536 bytes.
[init.S](../../68k/player/init.S) kept that distance in 16 bits, where
it is 0. [start.S](../../68k/player/start.S) then read the first column
in place of the second, also for the marker at the end. In Hatari a
linked program wrote R1 once, with 200. With the shorter source it began
with 4, 5, 6, 7.

**Since 0.17.0** the longer source is an error, in Go and in Java
(SPEC.md 8.8). `ymxs-to-sndh` exits with 1 and `the source Sample has 2
columns and 65535 rows, and such a source is 65534 rows at most`.

To play sources of two or three columns with more than 65,534 rows, init
and start would need larger offsets, or the source would have to be
split.

## Chunked playback for long sources

Sources beyond these limits still cannot be played. An [earlier
proposal][chunks] was to split them between two rows.

[chunks]: https://github.com/odipar/YMXR/blob/8cf41017d08e74f80a1954389c3e2ada1c1fe2c1/doc/ordinary-tune-failures.md#chunked-playback-for-long-sources

## A UTF-8 signature blocks ordinary file imports

Some editors put a byte order mark at the start of a UTF-8 file. Up to
0.20.0 such a file was an error in both languages, and the same file
without the mark was read.

| Input | Commands | Error |
|---|---|---|
| CSV | `ymxs-csv-to-json` | `a row before any table opens` |
| JSON | `ymxs-check`, `ymxs-to-prg` | JSON syntax error |
| JSON, Go at 0.20.0 | `ymxs-to-sndh`, `ymxs-to-ymxr` | JSON syntax error |

**Since YMXS 0.14.1** the tools skip one such mark. In CSV they also
accept the commas that LibreOffice adds (`### multi,,,,,,`), and a CR at
the end of a line. All four commands now succeed, in Java and in Go.
`ParityTest` has a CSV file with all three together, and JSON with the
mark in six tools.

## A PRG row limit restarts at each subtune

`-rROWS` [stops a program][limit] after that number of rows. When a
subtune ended and the next one began, the count began again. A limit
longer than every subtune was therefore never reached. The test is two
tunes of four rows that play once, with `ymxs-to-prg -r8`. Release
0.13.0 did the same, and so did the Go and the Java tools.

[limit]: ../tools.md#13-ymxr-prg

| Hatari run at `-r8` | Rows at 50/50 Hz | Rows at 50/60 Hz |
|---|---:|---:|
| Original, 250 VBLs | 120 | 126 |
| 0.20.0, 375 VBLs, first row at VBL 239 | 110 | 120 |
| After 0.40.0 | 8 | 8 |

With `-r3` and `-r4` the program did stop, in the first subtune. **After
0.40.0** there is one count for all subtunes, and the call that reports
an end is not a row. R0 is then 64 to 67, and 96 to 99.
`test_ymxr.py -onlyprogram` checks limits before, at and after the end
of a subtune, for both pairs of rates, and also the menu cases below.

## A title can hide the subtune names

A program finds the names of its subtunes in the tag `!#SN`. Up to
0.20.0 it looked for that tag, and for the last tag `HDNS`, at every
even offset, also inside other texts. With the title `HDNS Intro` it
found `HDNS` in the title, and stopped there. The second subtune,
`Outro`, was then shown with the title of the set. With `Intro` or
`XHDNS Intro` it was shown correctly. The program now reads the length
of each tag and skips its text. The tests have `HDNS`, `!#SN`, `FRMS`
and `TIME` in titles and composers, at odd and even offsets.

## Automatic advance discards a digit

In a set of twelve tunes a `1` can be the start of 10, 11 or 12, so the
program waits half a second for another digit. Up to 0.20.0 it forgot
the `1` if the current tune ended in that time. In the test, tune 2
ended 16 rows after the key, and the program went on through 3 to 12.
Since 0.41.0 it remembers the digit, and plays 3 and then 1. If you
select another tune by hand, the digit is dropped.

## The number entry timeout depends on the tune rate

The time that the program waits for a second digit was 25 rows, up to
0.20.0. In a tune with a high frame rate that is too short to type 12.
In the test the digits `1` and `2` came 180 ms apart, while tune 2 of
twelve played.

| Cue 2 rate | Old timeout | Old selection | After 0.40.0 |
|---|---:|---|---|
| 50 Hz | 500 ms | 12 | 12 |
| 200 Hz | 125 ms | 1 then 2 | 12 |

**After 0.40.0** it is always half a second. `test_ymxr.py -onlyprogram`
checks one digit and two digits at 50, 60 and 200 Hz.

[Two scripts][menu] reproduce the menu failures.

[menu]: https://github.com/odipar/YMXR/blob/8cf41017d08e74f80a1954389c3e2ada1c1fe2c1/doc/ordinary-tune-failures.md#reproduce-the-subtune-menu-failures

## A 50 Hz tune speeds up on a monochrome ST

A program normally plays its rows from Timer C. If an effect needs that
timer, it used the VBL instead, one row for each screen. But a
monochrome monitor has 71.5 screens a second, so a tune of 50 Hz played
too fast. `-vbl` had the same fault, and so did `-perf` at 50 Hz. The
test has a wave of four rows on Timer C, at 2,560 ticks a second.

| Hatari measurement | Colour | Monochrome |
|---|---:|---:|
| Original rows/s with effect | About 50 | 71.5 |
| Original rows/s without effect (Timer C) | 50 | 50 |
| 0.20.0 rows/s with effect, 40 rows | 50.2 | 71.5 |
| 0.20.0 effect ticks/s | 2,562 | 2,559 |
| 0.20.0 rows/s without effect | 50.0 | 50.0 |
| After 0.40.0 rows/s with effect | 50 (VBL) | 50 (Timer D) |

Only the rows were too fast. The effect itself still ran at 2,560 Hz.

**After 0.40.0.** On any display other than 50 Hz colour, the program
uses Timer C, or Timer D if an effect has Timer C. If effects have both,
or if `-vbl` or `-perf` needs the VBL, it prints
`This tune needs a 50 Hz colour display`, and ends at a key press.

## Two fast tone effects can stall an 8 MHz ST

Two fast effects together can need more time than an 8 MHz ST has. The
test has two waves of 16 rows on the tone, on Timers A and D, in a tune
of 50 Hz. YMXS finds no fault in it, and both programs can be made. In a
*stall* the waves go on, but the first frame never comes to its write of
R6. In a *pass* all 20 frames write their marker to R6, and the program
ends.

| Hatari, 0.14.0 and 0.20.0 | Hz per timer | 8 MHz | 16 MHz |
|---|---:|---|---|
| `P32.PRG` | 19,200 | Stall | Pass |
| `P40.PRG` | 15,360 | Pass | |
| `P40.json` with `-vbl` | 15,360 | Pass | |
| `P40.json` with `-perf` | 15,360 | Stall | |

A tick with two columns costs 152 cycles, and 64 more to enter and leave
the interrupt. At 19,200 Hz the two timers need about 8.29 million
cycles a second, before any work for the frames. That is more than an 8
MHz ST has. This is a count of the instructions. With the waits for the
bus such a tick costs 232 or 248 cycles
([performance.md](../performance.md#the-cycles-of-a-tick-on-the-st)), so
the warning below has a higher figure. The monitor added 96 cycles to
each tick, so with it 15,360 Hz was already too much, at about 9.58
million. Both releases measured the same.

After 0.40.0 the tools [warn about the load](../tools.md#12-ymxr-sndh)
(tools.md 12.6). They still write the file, because a faster machine can
play it. In 0.45.0 the warning for 8 MHz has 115% for `P32.json`, and
108% for `P40.json` with `-raster`, the monitor that `-perf` had up to
0.41.1. Without `-raster` there is no warning for `P40.json`. With Timer
A alone there is no warning for either.

The player itself is the same. In a stall its ticks interrupt each
other, until the supervisor stack is full. A test for that in the player
would cost cycles in every tune, and the tune would still stall. See
[the costs of a tick](../performance.md).

The [scripts for this][timers] compare 40 writes of R0 and the markers 1
to 20 in R6, also with `-vbl -r20` and `-perf -r20`.

[timers]: https://github.com/odipar/YMXR/blob/8cf41017d08e74f80a1954389c3e2ada1c1fe2c1/doc/ordinary-tune-failures.md#reproduce-the-timer-issues

## The yellow raster bar undercounts wide effects

The yellow bar of `-perf` shows the time that ticks need in a frame. Up
to 0.20.0 every tick counted the same, 100 cycles (`PERF_ON`), in the
[normal](../../68k/player/ticks.S) and the
[lookup](../../68k/player/lookup_ticks.S) handlers. But a tick that
writes three registers costs about twice that, so the bar was too short.
The test is three tunes of 50 Hz with a wave on Timer A at 600 Hz, on
one, two and three registers. All three had a yellow bar of about 1,530
cycles. The green bar, for the play call, was the same in both releases.

The table has the cycles of a tick that goes to the next row, without
the entry and the return. The means are from
[ym/cost.sh](../../ym/cost.sh) in Hatari.

| Registers | Plain | Raster | Charged | Green mean | Yellow mean at 0.20.0 |
|---:|---:|---:|---:|---:|---:|
| 1 | 88 | 184 | 100 | 144 | 1,536 |
| 2 | 152 | 248 | 100 | 216 | 1,521 |
| 3 | 208 | 304 | 100 | 280 | 1,521 |

**After 0.40.0 through 0.41.1.** The ticks no longer counted. The player
calculated the bar of the next frame from the rate of each timer that
runs, and from the cost of its handler, a word in front of the handler.

| Registers | Cycles for 12 ticks | Hatari bar without an overlapping tick | Mean bar over 1,240 frames |
|---:|---:|---:|---:|
| 1 | 2,208 | 2,216 | 2,293 |
| 2 | 2,976 | 2,952 | 3,081 |
| 3 | 3,744 | 3,688 | 3,869 |

`test_ymxr.py -onlybars` compared the bar with ticks on 18 tunes and
checked each handler's cost word against its tick cycles.

To repeat the measurement with that version, make three tunes with a
wave of 128 rows on Timer A, at divisor 64 and count 64. Use `setR8` in
one, `setToneA` in another and `setVoiceA` in the third. Export them
with `-perf -r40`, trace `video_color` in Hatari, and compare the green
and the yellow time from the second frame on.

**From 0.42.0.** The tool that writes the tune calculates the bar, and
puts it in a [column of the table](../SPEC.md#113-the-bar). The program
only draws it. To see the ticks themselves use `-raster`. The next
section is about the old monitor.

## The raster monitor's cost

This was measured with release 0.14.0, in Hatari with exact cycles, as
an 8 MHz ST with a PAL display. Each tune of `ym/test` played for 400
rows from the VBL, with and without the monitor. The counts are from the
start to the end of the play call. They include the wait for the display
and the ticks in between.

| Tune | Plain cycles | Raster cycles | Extra cycles | Increase |
|---|---:|---:|---:|---:|
| DBA 2 | 1,669 | 33,527 | 31,858 | 1,909% |
| Synergy Credits | 2,095 | 34,405 | 32,310 | 1,542% |
| Turrican - world 4-3 | 2,009 | 34,782 | 32,773 | 1,631% |

The extra time is about 20% of a PAL frame of 160,256 cycles. Most of
it, about 31,900 cycles, is before the red mark, where the player waits
for the beam. In a tick the colours and the counter cost 96 cycles. The
three ticks of the previous section are 152, 216 and 272 cycles with
entry and return, so they became 63%, 44% and 35% longer. After 0.40.0
the counter is gone, and the colours cost 40 cycles, which is 26%, 19%
and 15%.

## Shift can stay active after playback ends

If a key was released while a program played, TOS did not always read
the release. TOS had read that Shift went down (`$2A`), but the program
itself read the release (`$AA`), with interrupts off. After the program
ended, Shift was still active for TOS. In 0.20.0 bit 1 of `Kbshift(-1)`
was still set after two seconds, in EmuTOS and TOS 2.06. Control and
Alternate had the same fault. A letter went on repeating: 36 times in
two seconds in TOS 1.04 and 2.06, and 46 times in EmuTOS.

**After 0.40.0** TOS receives every byte of the keyboard
([BINARIES.md](../BINARIES.md) 4.6). In all three systems both Shift
keys and the other three are now released at the end. `test_ymxr.py
-onlyprogram` checks a release during playback and one at the end. See
the [Hatari trace procedure][keys].

[keys]: https://github.com/odipar/YMXR/blob/8cf41017d08e74f80a1954389c3e2ada1c1fe2c1/doc/ordinary-tune-failures.md#shift-can-stay-active-after-playback-ends

## Reproduction files

There are scripts for [the long sources][long] and for [the UTF-8
mark][bom]. Of the five long sources the converter of 0.20.0 rejected
three, and the complete core with absolute addresses played the other
two. For the UTF-8 script set `YMXS_REPO` to a checkout of YMXS.

[long]: https://github.com/odipar/YMXR/blob/8cf41017d08e74f80a1954389c3e2ada1c1fe2c1/doc/ordinary-tune-failures.md#reproduce-the-long-sources
[bom]: https://github.com/odipar/YMXR/blob/8cf41017d08e74f80a1954389c3e2ada1c1fe2c1/doc/ordinary-tune-failures.md#reproduce-the-utf-8-signature

## Other coverage

Release 0.14.0 also passed these tests:

- Both importers and the default YMXR PRG exporter completed on 544
  regular corpus files. The corpus sample is the `YM_CORPUS` collection
  described in [tools.md](../tools.md).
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
