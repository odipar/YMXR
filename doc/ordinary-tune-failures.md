# Conversion and playback failures by release

The first comparison used YMXS 0.7.1 and YMXR 0.14.0. On 2026-11-27
YMXS 0.11.0 and YMXR 0.20.0 used the same [PRG shell](../68k/YMXR_prg.S).
See the [investigations and five reproduction scripts][history].

[history]: https://github.com/odipar/YMXR/blob/8cf41017d08e74f80a1954389c3e2ada1c1fe2c1/doc/ordinary-tune-failures.md

**Limits in the 0.41.1 release.** Conversion rejects
[oversized sources](#a-counted-sample-stops-after-one-tick).
[Fast effects](#two-fast-tone-effects-can-stall-an-8-mhz-st) can
stall playback. The program fixes after 0.40.0 shipped in 0.41.0.

## A counted sample stops after one tick

At 50 Hz a mapped 8-bit sample drives R8 at 25,600 ticks per second.
YMXS 0.11.0 accepts all three sizes. The absolute player in 0.14.0
uses a 16-bit remaining count in [init.S](../68k/player/init.S).
The [lookup handler](../68k/player/lookup_ticks.S) decrements it
each tick.

| Rows | First four vector calls | Count at start |
|---:|---|---|
| 65,535 | 8, 9, 10, 11 (0.20.0) | 65,535 |
| 65,536 | 8, 9, 10, 11 | 0, wraps for a full pass |
| 65,537 | 8, 8, 8, 8 | 1, then parked after one write |

In Hatari at 9,600 ticks per second the linked PRG wrote R8 once
for the failing size. The control played consecutive rows.

Since 0.17.0, Go and Java `ymxs-to-sndh` exit 1 above 65,535 rows
(SPEC.md 8.8). For example, `the source Sample fills its byte and has
65537 rows, and such a source is 65535 rows at most`. Playback of
longer sources remains open. See
[chunking](#chunked-playback-for-long-sources).

## A two-column source reads its first column twice

YMXS and the original exporter accept both `setToneA` sources.
The absolute player writes low and high bytes to R0 and R1.

| Source rows | R0 and R1 pairs |
|---:|---|
| 65,534 | (200, 4), (201, 5), (202, 6), (203, 7) |
| 65,535 | (200, 200), (200, 200), (200, 200), (200, 200) |

Word padding increases the 65,535-row DTX1 stride to 65,536.
The 16-bit field in [init.S](../68k/player/init.S) truncates it to
zero. [start.S](../68k/player/start.S) reads the first column twice,
including the wrong marker. Hatari recorded one R1 write of 200 in
the linked PRG. The control began with 4, 5, 6, 7.

YMXS 0.11.0 accepts both. Since 0.17.0 the shorter source plays as
above. For the longer one both `ymxs-to-sndh` implementations exit 1
(SPEC.md 8.8) with `the source Sample has 2 columns and 65535 rows,
and such a source is 65534 rows at most`.

For two or three columns above 65,534 rows, preserve full offsets
through init and start or split the source.

## Chunked playback for long sources

Playback beyond the limits remains unsupported. See the [original
proposal][chunks] for splitting sources on row boundaries.

[chunks]: https://github.com/odipar/YMXR/blob/8cf41017d08e74f80a1954389c3e2ada1c1fe2c1/doc/ordinary-tune-failures.md#chunked-playback-for-long-sources

## A UTF-8 signature blocks ordinary file imports

Through 0.20.0 a leading UTF-8 byte order mark caused exit 1 in
both languages. Unmarked files worked.

| Input | Commands | Error |
|---|---|---|
| CSV | `ymxs-csv-to-json` | `a row before any table opens` |
| JSON | `ymxs-check`, `ymxs-to-prg` | JSON syntax error |
| JSON, Go at 0.20.0 | `ymxs-to-sndh`, `ymxs-to-ymxr` | JSON syntax error |

YMXS 0.14.1 skips one initial mark and accepts LibreOffice padding
(`### multi,,,,,,`) and trailing CR in CSV. All four calls exit 0 in
Java and Go. `ParityTest` covers all three cases together and marked
JSON in six tools.

## A PRG row limit restarts at each subtune

Automatic advance reset `rows_left` on each `start`. A [limit][limit]
longer than each subtune never expired. Two four-row play-once tunes
(`ymxs-to-prg -r8`) produced identical Go and Java bytes, also in 0.13.0.

[limit]: tools.md#13-ymxr-prg

| Hatari run at `-r8` | Rows at 50/50 Hz | Rows at 50/60 Hz |
|---|---:|---:|
| Original, 250 VBLs | 120 | 126 |
| 0.20.0, 375 VBLs, first row at VBL 239 | 110 | 120 |
| After 0.40.0 | 8 | 8 |

`-r3` and `-r4` stopped in the first subtune. After 0.40.0 one counter
spans subtunes, excluding end calls. R0 runs from 64 to 67 then 96
to 99. `test_ymxr.py -onlyprogram` checks both rate pairs before, at
and beyond subtune ends, plus the menu cases below.

## A title can hide the subtune names

Through 0.20.0 the PRG scanned even offsets for `!#SN` and `HDNS`.
`HDNS Intro` at 20 hid the second name despite a valid table. Hatari
repeated the title. `Intro` and `XHDNS Intro` displayed `Outro` second.
Reading tag lengths preserves `Outro` in all three sets. Checks
include `HDNS`, `!#SN`, `FRMS` and `TIME` at odd and even offsets in
titles and composers.

## Automatic advance discards a digit

In twelve 50 Hz cues, `1` during cue 2 waits 25 rows for a possible
10, 11 or 12. A loop allows selection of 1. Through 0.20.0, ending
cue 2 after 16 rows cleared the digit and timeout. Hatari advanced
through cues 3 to 12. In 0.41.0 automatic advance preserves both
(3 then 1). Manual selection clears both.

## The number entry timeout depends on the tune rate

For cue 2 of twelve loops, digits `1` and `2` arrived 180 ms apart.
Through 0.20.0 the timeout was 25 rows.

| Cue 2 rate | Old timeout | Old selection | After 0.40.0 |
|---|---:|---|---|
| 50 Hz | 500 ms | 12 | 12 |
| 200 Hz | 125 ms | 1 then 2 | 12 |

The corrected timeout counts half the playback clock rate in ticks,
always half a second. `test_ymxr.py -onlyprogram` checks single and
paired digits at 50, 60 and 200 Hz.

[Menu reproduction scripts][menu] cover single and paired digits.

[menu]: https://github.com/odipar/YMXR/blob/8cf41017d08e74f80a1954389c3e2ada1c1fe2c1/doc/ordinary-tune-failures.md#reproduce-the-subtune-menu-failures

## A 50 Hz tune speeds up on a monochrome ST

A four-row volume waveform on Timer C at 2,560 ticks per second
forces 50 Hz row playback onto the VBL. Through 0.20.0 each refresh
plays one row. The same assumption affects `-vbl` and 50 Hz `-perf`.

| Hatari measurement | Colour | Monochrome |
|---|---:|---:|
| Original rows/s with effect | About 50 | 71.5 |
| Original rows/s without effect (Timer C) | 50 | 50 |
| 0.20.0 rows/s with effect, 40 rows | 50.2 | 71.5 |
| 0.20.0 effect ticks/s | 2,562 | 2,559 |
| 0.20.0 rows/s without effect | 50.0 | 50.0 |
| After 0.40.0 rows/s with effect | 50 (VBL) | 50 (Timer D) |

Originally the effect still ran at 2,560 Hz in monochrome.

**After 0.40.0.** Outside 50 Hz colour mode, use Timer C if free,
otherwise D. If effects claim both, or `-vbl` or `-perf` requires
the VBL, print
`This tune needs a 50 Hz colour display` and exit on a key press.

## Two fast tone effects can stall an 8 MHz ST

YMXS accepts two 16-row tone wavetables on Timers A and D at 50 Hz
and reports all rules satisfied. YMXR exports both PRGs. A stall
means tone periods continue but the first frame never writes R6.
A pass means all 20 markers appear and playback ends.

| Hatari, 0.14.0 and 0.20.0 | Hz per timer | 8 MHz | 16 MHz |
|---|---:|---|---|
| `P32.PRG` | 19,200 | Stall | Pass |
| `P40.PRG` | 15,360 | Pass | |
| `P40.json` with `-vbl` | 15,360 | Pass | |
| `P40.json` with `-perf` | 15,360 | Stall | |

Tick band widths matched across releases. Each ordinary two-column
tick costs 152 cycles plus 64 for interrupt entry and return.
At 19,200 Hz both timers need about 8.29 million cycles/s before
wraps and frame work. The monitor adds 96 cycles per tick, bringing
the 15,360 Hz load to about 9.58 million cycles/s.

**After 0.40.0.** SNDH and PRG writers
[warn about the load](tools.md#12-ymxr-sndh) (12.6) but still export
for faster machines. At 8 MHz the warnings report
119% for `P32.json` and 110% for `P40.json` with `-perf` only.
Neither warns with Timer A alone.

Playback is unchanged. Ticks lower the interrupt level and nest until
the supervisor stack overflows. A guard would cost cycles on every
tune without preventing the stall. See [tick costs](performance.md).

The [timer probes][timers] compare 40 R0 writes and R6 markers 1 to
20, including `-vbl -r20` and `-perf -r20`.

[timers]: https://github.com/odipar/YMXR/blob/8cf41017d08e74f80a1954389c3e2ada1c1fe2c1/doc/ordinary-tune-failures.md#reproduce-the-timer-issues

## The yellow raster bar undercounts wide effects

Three 50 Hz tunes run looping Timer A wavetables at 600 Hz. Through
0.20.0, [ordinary](../68k/player/ticks.S) and
[lookup](../68k/player/lookup_ticks.S) handlers charged `PERF_ON`
regardless of width, about half the plain three-column cost. After
frame one the original yellow bars averaged about 1,530 cycles.
Mean green bar lengths matched across releases.

The 68000 instruction counts cover a tick advancing one row. Handler
and charged cycles exclude entry and return. Hatari means come from
[ym/cost.sh](../ym/cost.sh).

| Registers | Plain | Raster | Charged | Green mean | Yellow mean at 0.20.0 |
|---:|---:|---:|---:|---:|---:|
| 1 | 88 | 184 | 100 | 144 | 1,536 |
| 2 | 152 | 248 | 100 | 216 | 1,521 |
| 3 | 208 | 304 | 100 | 280 | 1,521 |

**After 0.40.0 through 0.41.1.** The player estimated the next
frame from each running timer's rate and the cost word before its
handler. Ticks stopped counting cycles.

| Registers | Cycles for 12 ticks | Hatari bar without an overlapping tick | Mean bar over 1,240 frames |
|---:|---:|---:|---:|
| 1 | 2,208 | 2,216 | 2,293 |
| 2 | 2,976 | 2,952 | 3,081 |
| 3 | 3,744 | 3,688 | 3,869 |

`test_ymxr.py -onlybars` compared the bar with ticks on 18 tunes and
checked each handler's cost word against its tick cycles.

On that version, loop a 128-row waveform with Timer A at divisor
64 and count 64. Use `setR8`, `setToneA` and `setVoiceA` in separate
tunes. Export with `-perf -r40` and trace `video_color` under Hatari.
Compare the green and yellow spans after the first frame.

**After 0.41.1.** The writer computes the [bar column](SPEC.md#113-the-bar).
The program draws it in yellow. Use `-raster` for individual ticks.
The earlier measurements below refer to the old monitor.

## The raster monitor's cost

At 0.14.0 each `ym/test` tune ran for 400 rows in cycle-exact
Hatari on a PAL 8 MHz ST. Both builds used VBL and identical stub
palette markers around SNDH play. Counts include display wait and
effect interrupts.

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
without the monitor. The increases are 63%, 44% and 35%. After
0.40.0 the colour change costs 40 cycles per tick. Removing the tick
counter reduces the increases to 26%, 19% and 15%.

## Shift can stay active after playback ends

During a 40-row PRG, TOS read Shift down (`$2A`) but the PRG read
release (`$AA`) with interrupts masked. At 0.20.0 EmuTOS and TOS 2.06
retained bit 1 of `Kbshift(-1)` for at least two seconds after exit.
Control and Alternate also stuck. Released letters repeated for 36
characters in two seconds under TOS 1.04 and 2.06, 46 under EmuTOS.

After 0.40.0 TOS receives each byte ([BIOS loop](BINARIES.md) 4.6).
All five keys cleared by exit on all three systems, including both
Shift keys. `test_ymxr.py -onlyprogram` checks releases during playback
and at exit. See the [Hatari trace procedure][keys].

[keys]: https://github.com/odipar/YMXR/blob/8cf41017d08e74f80a1954389c3e2ada1c1fe2c1/doc/ordinary-tune-failures.md#shift-can-stay-active-after-playback-ends

## Reproduction files

At 0.20.0 the converter rejected three of five [long sources][long].
The carried absolute core played the other two. For [UTF-8 tests][bom],
set `YMXS_REPO` to the YMXS checkout.

[long]: https://github.com/odipar/YMXR/blob/8cf41017d08e74f80a1954389c3e2ada1c1fe2c1/doc/ordinary-tune-failures.md#reproduce-the-long-sources
[bom]: https://github.com/odipar/YMXR/blob/8cf41017d08e74f80a1954389c3e2ada1c1fe2c1/doc/ordinary-tune-failures.md#reproduce-the-utf-8-signature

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
