# Playback costs

**Will the play call fit in the interrupt?** Compare its **peak** with
the time left after other interrupt work. All `ym/test` tunes fit the
[R4.5 budget](requirements.md) for the basic call. Synergy Credits had
the [smallest margin](#frame-procedure). The rig counted one wrap per
tune without bus waits or ticks.

![All peaks fall below 6,656 cycles. Synergy Credits has the highest peak.](performance/play.svg)

**How much CPU time does playback use?** Count play, clock overhead
and timer ticks over the same interval. For each timer, multiply its
tick count by the [ST cycles per tick](#the-cycles-of-a-tick-on-the-st).
These include entry, return and bus waits. Add advance if buffered.

R4.5 counts mapped starts, remaps, starts under a cut, recuts and
copy-from-frame starts separately. Include them once in the total.

**What if the peak is too high?** With [buffering](buffered.md), prepare
the next frame in the main loop. Play applies it in the interrupt. Keep
the ring supplied or play may have to prepare a frame too.

| Synergy Credits, first 3,000 frames without ticks | Direct | Buffered |
|---|---:|---:|
| Peak play call (cycles) | 4,610 | 1,044 |
| Mean play call (cycles) | 1,963 | 418 |
| Mean advance outside play (cycles) | Included in play | 2,172 |

Buffering cut the interrupt peak but increased total work. Add mean
play and mean advance for average cost. Their peaks can occur in
different frames.

**Why does the chart show a higher peak?** Synergy Credits peaks after
both the buffering sample and the [Hatari run](#against-ymx) end.
Hatari also includes bus delays.

**Can I reduce the average?** A longer [refill period](#a-period-multiple)
means fewer refills but can raise the peak. On Turrican - world 4-3,
quadrupling the period more than doubled the peak.

For memory limits, compare [DTX4](dtx4.md), [DTX5](dtx5.md) and
[linked player sizes](sizes.md). For fewer cycles a play call, see
[DTX6](dtx6.md).

**How much of a frame does the music use?** `ymxs-to-prg -perf`
shows play in red and estimated tick time in yellow. Add `-raster`
to [see individual ticks](#reading-the-bar).

**Does a set of tunes play slower than one tune?** No. A set whose tables
differ in their period alone has one reader and a
[front](BINARIES.md#3-the-sndh-file) that writes the period at init. The
kit's 27 tunes at 50 Hz need 4 readers without it and 1 with it. A set
that ends past the reach of the PC-relative ticks copies a subtune into a
room at init, so every tick that reads a row saves
[12 cycles](#a-tick-through-an-absolute-address). See
[a set with a front](#a-set-with-a-front).

## Appendix - measurements

Costs are in 68000 cycles unless labelled otherwise.

<details>
<summary>Play calls, ST4 refills and memory since 0.4.22</summary>

## The play call

One wrap per `ym/test` tune, including DTX advance. No waits (tools.md 17).

| tune | frames | on average | at most | the advance on average | in the costliest frame |
|---|---|---|---|---|---|
| Big - Samantha Fox Strip Poker 6 | 432 | 1098 | 2804 | 547 | 2270 |
| Chambers of Shaolin 5 - you blew it! | 1000 | 1181 | 3830 | 575 | 3128 |
| Circus Attractions 2 | 8 | 1495 | 1658 | 766 | 766 |
| DBA 2 | 19444 | 1506 | 4116 | 664 | 3386 |
| DBA 5 | 22264 | 1601 | 3834 | 740 | 2734 |
| Digidrum preempt, built | 800 | 1661 | 4078 | 777 | 2424 |
| Retrigger retune, built | 1200 | 1413 | 2830 | 668 | 2096 |
| Synergy Credits | 10756 | 2035 | 5072 | 903 | 2924 |
| Turrican - world 4-3 | 3680 | 1547 | 4412 | 779 | 3716 |
| Turrican 2 - world completed 1 | 182 | 1412 | 4122 | 697 | 3456 |
| capture | 1844 | 1296 | 3586 | 663 | 3048 |

### DTX advance

At unit 2, fifteen two-byte units cover thirty rows per refill (tools.md
4). Constants use immediates and skip rings and refills.

| Refill work | Cycles |
|---|---:|
| Refill outside decoder | 454 |
| Loop fits ring | 416 |
| Ring end surcharge | 16 |
| Copy a long match | 12 per unit |
| Idle turn | 144 |
| Short operation (approx.) | 190 to 260 |

Refills save and load eight registers, move the mark and select the next
column. ST4 replays loops beyond back-reference reach (DTX abi.md 4). Only
two loops fit the ring.

| Loop in ring | Rows |
|---|---|
| Circus Attractions 2 | 4 |
| Turrican 2 - world completed 1 | 2 |

A sixty-byte ring spans two periods. Every other refill resets the
pointer by N. In Circus Attractions 2 the first refill of every frame
ends at the boundary.

| Short run | Frames | Cycles outside decoder |
|---|---|---|
| Circus Attractions 2 | 8 | 432 |

Copying an existing match needs no parse. ST4 adds the ring size to
wrapped addresses (`source_wrapped`) and splits crossing copies.

| Copy source | Cycles | Extra cycles |
|---|---|---|
| After ring start | 334 | Baseline |
| Before ring start | 378 | 44 |
| Across ring start | 516 | 182 |
| Unit 1 | 576 | - |

Least squares fits decoder cycles to operation counts over all refills.
Fixed costs dominate short refills. Endpoint estimates use tunes
reaching at least ten operations.

| Across tunes | Low | High |
|---|---|---|
| Live columns | 12 | 22 |
| Slope (cycles per operation) | 190 | 259 |
| Tune at slope limit | Turrican 2 - world completed 1 | Big - Samantha Fox Strip Poker 6 |
| Endpoint estimate | 179 | 213 |

| Decoder | Peak | Above copy | Operations | Cycles per operation |
|---|---|---|---|---|
| Turrican - world 4-3 | 3,246 | 2,912 | 14 | 208 |

### Packing unit

Turrican - world 4-3, in bytes and 68000 cycles.

| Measure | Unit 1 | Unit 2 |
|---|---:|---:|
| File bytes | 3,332 | 3,600 |
| Mean advance | 929 | 779 |
| Advance in the costliest frame | 4,136 | 3,716 |
| Mean call | 1,697 | 1,547 |
| Peak call | 4,888 | 4,412 |

Unit 1 (`-k1`) saved space. Five of eleven Scavenger tunes exceeded R4.5
at this unit (DBA 4 peaked at 7,248). All fit at unit 2.

### Frame procedure

Mean play less mean advance is the [frame procedure](plan.md) cost
(entry, exit, fourteen register tests, writes and effects).

- Skip unused effects. For used effects replace the jump with two nops.
  Test three set bits together. If clear, read only the count.
- Test tone and envelope bytes before companion bits. Form selects
  only for writes.
- Init inserts constants inline (8 cycles against 12 via row pointer).

Peaks usually fall within a few hundred cycles of the busiest refill.
Restoring each decoder on its first refill after wrap limits copies to one
per row.

| Closest to R4.5 | Tunes | Budget | Peak | Spare |
|---|---|---|---|---|
| Synergy Credits | 11 | 6,656 | 5,072 | 1,584 |

### Comparison with release 0.4.22

Same method, unit 2 and a 960-byte ring per column in 0.4.22.

**Mean and peak calls compared with 0.4.22 (cycles)**

| tune | on average, 0.4.22 | on average | at most, 0.4.22 | at most |
|---|---|---|---|---|
| Big - Samantha Fox Strip Poker 6 | 1292 | 1098 | 1924 | 2804 |
| Chambers of Shaolin 5 - you blew it! | 1367 | 1181 | 3258 | 3830 |
| Circus Attractions 2 | 1446 | 1495 | 1648 | 1658 |
| DBA 2 | 1674 | 1506 | 4272 | 4116 |
| DBA 5 | 1754 | 1601 | 3606 | 3834 |
| Digidrum preempt, built | 1627 | 1661 | 2762 | 4078 |
| Retrigger retune, built | 1490 | 1413 | 2220 | 2830 |
| Synergy Credits | 2030 | 2035 | 5094 | 5072 |
| Turrican - world 4-3 | 1606 | 1547 | 4532 | 4412 |
| Turrican 2 - world completed 1 | 1606 | 1412 | 4060 | 4122 |
| capture | 1414 | 1296 | 3422 | 3586 |

Mean increases (cycles) were 5 on Synergy Credits, 34 on Digidrum
preempt and 49 on Circus Attractions 2. Peaks rose by 10 to 1,316 on
eight tunes and fell by 22 to 156 on three. Previous minimum margin
was 1,562 cycles.

State includes rings (BINARIES.md 1).

**Bound tune and state block compared with 0.4.22 (bytes)**

| tune | bound tune, 0.4.22 | state block, 0.4.22 | bound tune | state block | the two against 0.4.22 |
|---|---|---|---|---|---|
| Big - Samantha Fox Strip Poker 6 | 3448 | 30312 | 2004 | 1800 | -89% |
| Chambers of Shaolin 5 - you blew it! | 3904 | 30312 | 2564 | 1800 | -87% |
| Circus Attractions 2 | 3292 | 30312 | 1892 | 1416 | -90% |
| DBA 2 | 9740 | 31272 | 12548 | 5560 | -56% |
| DBA 5 | 14932 | 31272 | 19340 | 5560 | -46% |
| Digidrum preempt, built | 4096 | 30312 | 3344 | 3060 | -81% |
| Retrigger retune, built | 3952 | 30312 | 3584 | 2640 | -82% |
| Synergy Credits | 9600 | 31272 | 12956 | 4520 | -57% |
| Turrican - world 4-3 | 5084 | 31272 | 5772 | 2500 | -77% |
| Turrican 2 - world completed 1 | 4084 | 30312 | 2792 | 1848 | -87% |
| capture | 4328 | 30312 | 3368 | 1940 | -85% |

Shorter rings limit back references (tools.md 4.2). Replacing thirty
960-byte rings with 60 to 240 bytes per live column added up to 4,408
bytes on four tunes. Separately, reducing DBA 5 from `-m960` to 240
bytes raised tune size from 13,720 to 19,340 bytes and cut state from
17,800 to 5,560.

</details>

<details>
<summary>Raster colours, clock overhead and YMX in Hatari</summary>

## The raster monitor

Use `ymxr-sndh -raster` or assemble `68k/YMXR.S` with
`rmac -dYMXR_PERF=1`. The clock stays the same. Each tick handler
XORs the background at entry and again before end of interrupt.
Nested colours combine. The four remain distinct over black,
white and the red and yellow bands.

| Effect | Timer | On black | On white |
|---|---|---|---|
| 0 | A | Dark green | Pink |
| 1 | D | Pink | Dark green |
| 2 | B | Orange | Blue |
| 3 | C | White | Black |

### Reading the bar

Use `-perf` with a YMXS converter to store tick costs in the tune.
For each four-row group the writer estimates the highest total
tick cost in a frame, including entry and return but excluding
colour changes ([bar encoding](SPEC.md#113-the-bar)).

With `ymxr-prg -perf` or `ymxs-to-prg -perf` the 50 Hz colour VBL
reads the estimate. At the first visible line the HBL handler
sets red, calls play and sets dark yellow. Yellow lasts two
scanlines per unit of 1,024 cycles, zero lines without a bar column.
Ticks can occur anywhere in the frame (BINARIES.md 4.12).

| ST cycles | Scanline | Entry | `rte` | Colour per tick |
|---|---|---|---|---|
| Raster monitor | 512 | 44 | 20 | 40 |

### Measuring from the VBL

`ym/cost.sh` builds a `-raster` core and a `-perf` program, then traces
background writes under cycle-exact Hatari. From red to yellow,
`ym/cost.py` subtracts overlapping tick bands and the average SNDH
entry cost. The result covers the first instruction of play through
`rts`. Tick entry and return outside the coloured tick band count
where they occur. The display delays writes until the first visible
line compared with plain VBL playback.

| Overhead | Mean cycles | Profiler tolerance (cycles) |
|---|---:|---:|
| SNDH entry | 487 | 1 |

The overhead includes the stub's `jsr`, the branch at SNDH offset 8,
register saves, workspace lookup and call to play.
See the [earlier monitor][previous]
for the runtime estimate, overhead and error bounds.

[previous]: https://github.com/odipar/YMXR/blob/b07631381936431f7d8635854b710d33fd0c67bc/doc/performance.md#the-raster-monitor

YMX and YMXR write before decoding.

| First write after VBL | Frames | Earliest (cycles) |
|---|---|---|
| DBA 2 | 3,000 | 772 |

## The program's clock

| Rate | Ticks per row | Ticks/s | Handler incl. `rte` | With entry | Cycles/s | CPU |
|---|---|---|---|---|---|---|
| 50 Hz | 3 | 150 | 192 | 236 | 56,200 | 0.70% |
| 60 Hz | 4 | 240 | 181 | 225 | 78,960 | 0.98% |

Timer C runs the stub unless claimed. Timer D then branches to C's handler
(BINARIES.md 4.10). Hatari sampled several thousand ticks per rate
(`test_ymxr.py -clock`).

Clock cost is ticks per second times cycles including entry, plus one
register save and restore per row. Count play separately.

| Clock | CPU cycles/s | Save and restore | Handler without row (OS dependent) |
|---|---|---|---|
| Timer stub | 8,021,247 | 416 | 148 to 149 |

Before 0.4.11 the clock ran at 200 Hz. At 50 Hz it added 50 ticks per
second. At 60 Hz it saved 40 at the expense of even spacing (4.10).

| Old clock | Extra cycles/s at 50 Hz | Saved cycles/s at 60 Hz |
|---|---|---|
| Approximate cost | 9,600 | 7,700 |

VBL runs the handler once per frame at 50 Hz with the frame procedure
(BINARIES.md 4.8).

## Against YMX

Cycle-exact Hatari palette traces cover identical dumps. YMX 0.10.1
measured from after the first test to yellow. YMXR spans the full
play routine (`ym/cost.sh`, TOS 2.06, Hatari 2.6.1).

| Run | VBLs | YMX calls | YMXR calls |
|---|---|---|---|
| Hatari | 2300 | 2,019 | 2,039 |

OS, Hatari and program builds shift tick entry and `rte` across call
boundaries, 64 cycles for a tick. The longest call of Synergy Credits
can have one tick more or less of each of two timers. The same player
measures 4,597 to 4,849 cycles for it from different start frames.
`-cost` starts without the details (BINARIES.md 4.13), whose text moves
the start frame.

| Tolerance | Mean | 99th call | Longest call |
|---|---|---|---|
| `-cost` | 2 | 64 | 128 |

| tune | player | on average | the 99th call in a hundred | at most |
|---|---|---|---|---|
| Synergy Credits | YMX 0.10.1 | 2330 | 3680 | 4716 |
| Synergy Credits | YMXR | 2033 | 3689 | 4713 |
| Turrican - world 4-3 | YMX 0.10.1 | 1897 | 3360 | 4284 |
| Turrican - world 4-3 | YMXR | 1649 | 3665 | 4629 |

The rig counts full tunes without waits. The unit 2 Hatari run includes
shifter waits and stops before the Synergy Credits peak.

| YMXR against YMX | Mean saving | Peak change |
|---|---|---|
| Turrican - world 4-3 | 1/8 | +8% |
| Synergy Credits | 1/8 | -3 cycles |

On Turrican - world 4-3, YMX writes fourteen registers (`movep` each).
YMXR tests columns, writes set registers and reads effects.

| Measure | YMX | YMXR |
|---|---|---|
| Mean excluding decode | 908 | 768 |
| Turns per period | 24 | 30 |
| Live turns | 21 | 17 |
| Idle turns | 3 | - |
| Bytes per group | 24 | 30 |
| Two-byte units per refill | 12 | 15 |
| Operations in the heaviest refill | 12 | 14 |

| YMX on Turrican | Calls | Mean cycles |
|---|---|---|
| Idle | 252 | 1,012 |
| Refill | 1,767 | 2,023 |

A refill parses at most one operation per unit.

At unit 2, YMX duplicates a frame and YMXR inserts an unset row (SPEC.md
6, rule 6). The unit 1 run used the same sample length.

| Synergy Credits | Unit 2 peak frame, full tune | Units per refill at unit 1 | Unit 1 peak, Hatari |
|---|---|---|---|
| YMXR | 5,347 | 30 | 5,749 |

Unconditional writes would require revising 1.1 to 1.7 and redefining five
bits against R6.2. YMXR forms a select only on writes.

| Dense register test | Write | Effect gate | Old test |
|---|---|---|---|
| Cycles | 36 | 22 | 30 |

| Change per frame | Tunes | Low | High |
|---|---|---|---|
| Extra cycles | 7 | 22 | 141 |
| Saved cycles | 4 | 2 | 56 |

</details>

<details>
<summary>Ordinary, lean and buffered tick handlers</summary>

## A tick

Add 44 cycles for interrupt entry and 20 for `rte`. For waits see
[ST cycles](#the-cycles-of-a-tick-on-the-st).

| tick | cycles |
|---|---|
| a row written, the place stepped | 96 |
| the marker, the place to row `RR` | 82 |
| the marker, the timer stopped | 108 |
| a square's two rows, no place stepped | 80 |
| a source of one row, no place stepped | 56 |
| a row written, the tune running one effect | 88 |
| the marker to row `RR`, one effect | 82 |
| the marker and the stop, one effect | 108 |
| a square's two rows, one effect | 72 |
| a source of one row, one effect | 48 |

With default PC-relative addressing, a one-column step including entry
and `rte` costs 160 cycles (multiple effects). At 8 MHz a digidrum uses
12% of the 68000 at 6,000 ticks per second and 51% at 25,600.

`SQUARE` (68k/player/ticks.S) alternates two immediate values by their
difference, repeating from row 0. See [full handler
costs](plan.md#what-a-samples-tick-costs).

| Square ticks | Ticks/frame | Saved cycles/frame |
|---|---|---|
| Synergy Credits | 29.4 | 735 |
| DBA 2 | 24.8 | 620 |
| DBA 5 | 20.2 | 505 |

TOS uses software end of interrupt. Dropping the level permits nesting.
Hosts without either requirement can use `YMXR_NEST=0` and `YMXR_AEOI=1`
(BINARIES.md 2.1).

| tick | as it is | lean |
|---|---|---|
| a row written, the place stepped | 96 | 64 |
| the marker, the place to row `RR` | 82 | 66 |
| the marker, the timer stopped | 108 | 92 |
| a square's two rows, no place stepped | 80 | 48 |
| a source of one row, no place stepped | 56 | 24 |

**Lean handlers.** Omitting both operations saves 32 cycles on three
write paths (24 for one effect) and 16 on two end paths. Maximum
savings per frame are 941 cycles on Synergy Credits, 595 on DBA 2, 485
on DBA 5 and 295 on Turrican - world 4-3. Use both switches together.
Automatic end of interrupt clears the in-service bit. Only the level
then blocks lower timers. Init claims the vector register, stop restores it.

**Write order.** In Hatari each of four cores made 15,022 writes in
900 Synergy Credits frames from first write. Per-register sequences
matched, including both registers driven by timers. Across registers,
10 to 18 writes changed order. A toggle crossing a frame boundary
lengthens one half-wave and shortens the next. `ym/writes.py` reports
a one-write difference.

**Nesting.** Finish the source step before lowering the interrupt
level (SPEC.md 5.1.2). For one effect, two nops replace the 16-cycle
level drop, saving 8 per write tick. Marker paths are unchanged.

**Buffered deferred starts.** At pass end `PASSEND` in
`68k/player/ticks.S` lowers the level after chip writes and the
pass increment, before end of interrupt. A nested frame reads
the updated count when arming a start. The in-service bit blocks
this timer and lower priorities. One effect uses nops.

Arming reads only the effect's pass count. Deferred tunes count
all effects in carried cores. Linked cores count only effects
with deferred starts (LINKER.md). On counted paths init installs
the add and level drop. Two nops replace the one-row handler's
drop because every tick reaches the pass end. For other effects
init branches over the add and drop, including the square and
copy increments.

| Extra cycles over unbuffered | Skip count | Count passes |
|---|---|---|
| Pass end | 20 | 46 |
| One-row source | 20 | 38 |
| Halt | 10 | 36 |
| Square row 1 | 10 | 28 |
| Copy from frame | 10 | 20 |

| Special cases | Extra cycles |
|---|---|
| Pass end with one effect counting | 38 |
| Clear count on deferred start | 20 |

**Start costs.** Patching two square values and their difference
costs 3 to 22 cycles per frame and saves 343 to 500 on ticks.
Other sources add 2 to 4 cycles for the vector write.

**One-row loops.** `ONEROW` (68k/player/ticks.S) writes an immediate
marker at row 0 (SPEC.md 3.2). Cost falls from 82 cycles to 48 with
one effect or 56 with more. On `retune`, a 383 Hz buzzer at 7.7 ticks
per frame saves 506 cycles against 1,379 for play. Only the built tune
and kit cover this case. All 83 corpus tunes with sources lack it.

**Handler selection.** Starts patch the target from the effect record.
Testing three shapes costs 16 cycles. For one special shape (square
or one-row), init selects a direct branch. Two retained-place tests
cost 3 cycles per frame on DBA 2 and DBA 5, 5 on Synergy Credits and
8 on peaks of the latter two. SNDH grew 400 bytes from 4,200 to 4,600.

**Workspace.** Init caches first row and loop cell in two longs
(eight bytes per source). Lookup falls from 100 cycles via index and
header to 48. Savings per frame were 38 on Synergy Credits, 22 on
DBA 2 and 21 on DBA 5, with 60 to 94 saved on peaks.

Seven bits allow 127 sources. A second table of equal size stores loop
cells and strides for multiple columns. Effect records grew from 8 to
20 bytes (last 4 for row count), `YMXR_FIXED` from 56 to 2,136 bytes.
Deferred starts use the last 44 bytes of a 64-byte record, raising
`YMXR_FIXED` to 2,312.

</details>

<details>
<summary>Transformations, remaps and 34 columns</summary>

## A tick through a transformation

`YMXR_MAP=1` enables lookup and version 10 (BINARIES.md 2.1). Identity
uses ordinary handlers. `TICKL` and `TICKWL` (68k/player/lookup_ticks.S)
patch the low displacement byte of `move.b page(pc),$FFFF8802.w` with
the source key. The high byte selects a page after the core (5.6).

**General handler.** Last column includes row write and advance with
multiple effects.

| the row's read and the marker's branch | cycles | bytes | the handler |
|---|---|---|---|
| through the identity: `move.b place(pc),port`, `bmi.s` | 28 | 8 | 96 |
| through a transformation: `move.b place(pc),key.l`, then `move.b page(pc),port`, `bmi.s` | 52 | 16 | 120 |
| for comparison: `lea` the table, an indexed read, d0 and a0 saved | 94 | 26 | 162 |
| for comparison: an indexed read through the program counter, d0 saved | 62 | 18 | 130 |

The key write uses no register. Indexed PC-relative reads reach only the
adjacent page.

| Mapped example | Rows/s | Extra cycles/frame | Hz |
|---|---|---|---|
| One source | 8,192 | 3,932 | 50 |

**Lookup cycles per tick**

| tick through a transformation | as it is | lean | absolute |
|---|---|---|---|
| a row written, the place stepped | 120 | 88 | 132 |
| the marker, the place to row `RR` | 106 | 90 | 118 |
| the marker, the timer stopped | 142 | 126 | 146 |
| a row written, the tune running one effect | 112 | 88 | 124 |
| counted, a row written | 140 | 108 | 152 |
| counted, the end, the place to row `RR` | 126 | 110 | 138 |
| counted, the end, the timer stopped | 162 | 146 | 166 |
| two columns, a row written | 176 | 144 | 200 |
| two columns, the marker, the places to row `RR` | 162 | 146 | 186 |
| two columns, the marker, the timer stopped | 178 | 162 | 186 |
| three columns, a row written | 232 | 200 | 268 |
| three columns, the marker, the places to row `RR` | 218 | 202 | 254 |
| three columns, the marker, the timer stopped | 214 | 198 | 226 |
| two counted columns, a row written | 196 | 164 | 220 |
| two counted columns, the end, the places to row `RR` | 182 | 166 | 206 |
| two counted columns, the end, the timer stopped | 198 | 182 | 206 |

Only the general instance replaces the level drop with nops for one
effect. Stopping adds a 10-cycle `bra.w` (68k/player/lookup_ticks.S,
TICKL).

| Lookup overhead | Write or loop | Stop | Counted vs general (one column) |
|---|---|---|---|
| Extra cycles | 24 | 34 | 20 |

| Lookup read | Key write | Page read | Saved on read | Identity read |
|---|---|---|---|---|
| Absolute | 28 | 20 | 4 | 24 |

In default and lean builds the key write accounts for all overhead.
Column order leaves costs unchanged for pairs (`setToneX`, `setEnvelope`
last, `setNoiseX` first), triples (`setBuzzer` last, `setVoiceX` middle)
and counted pairs. Mapped squares and one-row sources use immediates
at identity cost.

## A remap at the frame

Starts and remaps prepare lookups at the effect step (SPEC.md 1.10.2).
Init fills pages indexed by effect, fill kind and transformation (one
byte each, BINARIES.md 5.6). Copy missing pages with interrupts enabled.
Patch operands and vector at level 7 (68k/player/lookup_start.S to
lookup_kinds.S).

**Lookup cache.** Init stores three table addresses and a fallback page at
the end of the effect record.

| Lookup storage | Cache | Record | Deferred record | Page |
|---|---|---|---|---|
| Bytes | 28 | 56 | 100 | 256 |

- Instance page-byte address, transformation, fill kind and reference
  page byte.
- Valid flag, fill table address, three table addresses, page byte to
  write, first fallback page and two padding bytes for long alignment.
- Bank byte before these fields for deferred starts.

Changing handler or scheduling a start invalidates the cache. Between
transformations check validity and timer before switching pages. Other
remaps resolve running kind and instance and update the cache on entry
to lookup.

For instance, first fallback page byte and vector, marked one-column
starts use fixed offsets and constants. Other kinds index descriptor,
instance and page-byte tables.

**One effect.** Count remaps through the final branch and starts
through return. Exclude page selection, fill and copy.

| the row | one column | a square | a source of one row |
|---|---|---|---|
| a start at row 0 | 448 to 520 | 574 | 462 |
| a remap between two transformations | 202 to 236 | 766 to 786 | 588 |
| a remap from the identity | 1506 | 766 | 588 |
| a remap to the identity | 1222 | 548 to 566 | 440 |

Ranges reflect effect, timer reset, play-once status, square phase and
cache. With bit 5 clear, read the current row and, for one column, its
remainder by R (SPEC.md 1.8.4). A stopped timer retains only the mapping.

| Running start | One column | Square |
|---|---|---|
| Keep place | 632 to 834 | 702 to 716 |

Counted and multi-column sources need a register, place and loop cell per
column.

| Source | Start at row 0 | Between transformations | From identity | To identity |
|---|---|---|---|---|
| Counted or multiple columns | 1,076 to 1,698 | 202 | 1,594 to 2,078 | 1,284 to 1,794 |

For a marked column, count from effect start to rate, including table
read, cache update if needed, call and page byte.

| Start at row 0 | Identity | Page found |
|---|---|---|
| Marked column | 422 | 586 to 676 |

On table byte 0, match the transformation and fill kind against both
fallback pages. On a miss fill the unused page. Switching to or from
identity moves registers, loop cells and places between handlers.

| Remap operation | Cycles |
|---|---|
| Stopped timer | 86 to 130 |
| Select page from identity | 140 |
| Atomic page change | 8 |
| Move one column | 462 |
| Move three columns | 990 |

**Page copies at init**

| the copy | the transformation's entries | cycles |
|---|---|---|
| entry k at k | 256 | 1582 |
| the same | 32 | 392 |
| the same | 16 | 214 |
| a marked column's: entry k at k, and at k + 128 with bit 7 set | 256 | 2228 |
| the same | 32 | 638 |
| the same | 16 | 374 |
| the same | 10 | 308 |
| a counted source on `setR7`: entry k at k + 192, bits 7 and 6 set | 64 | 916 |

**Volume change.** Compare an equal-length copy starting at the running
row with a prefilled remap. Count to the rate on a marked column with
timer running and control bits 6 and 5 clear. Deferred starts read the
handler through the vector.

| Start point | Copy | Deferred copy | Remap | Saving vs copy |
|---|---|---|---|---|
| Effect start | 438 | 446 | - | - |
| Effect 0 source test | 470 | 478 | 254 | 216 |

The saving excludes the extra cost per effect and tick.

Unlisted pages use the idle fallback (BINARIES.md 5.6). For a marked
column, count starts through return and remaps through the final branch.

| Fallback | the transformation's entries | the routines | the copy | the rest |
|---|---|---|---|---|
| a remap between two transformations | 16 | 1062 | 374 | 688 |
| the same | 32 | 1326 | 638 | 688 |
| a start at row 0 | 16 | 1368 | 374 | 994 |
| the same | 32 | 1632 | 638 | 994 |

Subtract init copy cost for the same entry count and form to isolate
routine cost.

**Identity on a lookup core.** Default build, version 9 fixtures,
ordinary tick handlers.

| a path of the frame | cycles more |
|---|---|
| the head of each effect the tune runs, a frame | 8 |
| a start at row 0 | 10 |
| a start at the running source's row, after a source that steps a place | 18 |
| a start of a counted source or of one of several columns | 12 |
| a square's start at row 0 | 22 |
| a square's start at the running source's row, after a source that steps a place | 30 |
| a place's reset | 8 |
| a square's place reset | -12 |
| a counted source's place reset | 216 |
| a place's reset of a source of several columns | 362 |

The head reads mapping 0. Init directs starts to identity. Keeping or
resetting a place reads the vector. Square starts store row 0's level for
a single-move reset. Multiplication costs two cycles per set bit (three
against two).

| Effect record | Lookup bytes | Plain bytes | Extra multiply cycles |
|---|---|---|---|
| Start offset | 56 | 20 | 2 |

| Square level | Extra start cycles | Saved reset cycles |
|---|---|---|
| Row 0 | 12 | 12 |

Counted and multi-column resets share one routine indexed by kind
(`ymxr_widereset` in 68k/player/start.S, `ymxr_kindof` in lookup_kinds.S).

| Lookup core | Path fixtures | Dump fixtures | Mean increase | Peak increase |
|---|---|---|---|---|
| Version 9 | 3 | 11 | 0 to 40 | 0 to 92 |

## The cost of 34 columns

DTX periods cover at least the column count (DTX abi.md 4). The dump
fixtures use version 9 and identity. Version 10 adds mapping columns
(SPEC.md 3.3).

| Format | Base columns | Mapping columns | Unit | Period | Units per refill |
|---|---|---|---|---|---|
| Version 9 | 30 | - | 2 | 30 | 15 |
| Version 10 | 30 | 4 | 2 | 34 | 17 |

R4.5 counts start and remap routines separately.

**Peak calls with and without start and remap routines (cycles)**

| tune | the costliest call | the costliest, the starts and remaps apart |
|---|---|---|
| a fade on setR8 | 2480 | 1934 |
| a fade of setVoiceA's volume | 3632 | 1934 |
| a mapped square and its remap | 2508 | 1934 |
| a mapped source of one row and its remap | 2396 | 1934 |
| a source remapped from the identity to T, to T' and back | 3188 | 2200 |
| a remap on an idle timer and on a stopped one, each kept by a start | 2418 | 1968 |
| an 8-bit sample on setR10 through 256 entries | 3028 | 1944 |
| the coarse nibble of setToneA | 3404 | 2502 |
| the shape of setBuzzer | 3718 | 2022 |
| the volume of setNoiseA | 3500 | 2018 |
| the high byte of setEnvelope | 3518 | 2582 |
| a table of 10 entries on setR9 | 2454 | 1934 |
| setR7 through a transformation | 3020 | 2410 |
| a start through T on setToneA, the target alone to setNoiseA, a place's reset and a remap | 3486 | 2004 |
| a start through T on setVoiceA, the target alone to setBuzzer, a place's reset and a remap | 3700 | 2004 |
| a counted source on setR7 remapped from the identity after the target alone | 3380 | 2678 |
| starts through a new mapping with placeReset clear while a source ticks | 2752 | 1934 |
| a remap and a retune with timerReset on a running timer | 2454 | 1934 |
| a remap and a retune with timerReset on a stopped timer, kept by a start | 2462 | 1978 |
| a place's reset on a mapped square, loop and counted source, three effects | 5322 | 3144 |
| one transformation through the mirror and through the plain fill | 2588 | 1934 |
| a transformation of 32 entries through the mirror and through the plain fill | 2588 | 1934 |
| squares and a loop started through a new mapping with placeReset clear | 2508 | 1934 |
| starts with placeReset clear while a source of several columns runs | 3632 | 1934 |
| remaps on Timers C and D, which share a control register, each idle while the other runs | 2956 | 2130 |
| a remap and a retune with timerReset on a running square | 2508 | 1934 |
| a stop row with the mapping column set, then a start with it unset | 2454 | 1968 |
| a remap in the row that sets the target to setNoiseA | 3468 | 1986 |
| a marked source on setEnvelope through T, a remap, a place's reset and a remap from the identity | 3414 | 2542 |
| counted sources of two columns on setToneA and setNoiseA through T, a remap, a place's reset and a remap from the identity | 5938 | 3748 |
| sources that play once on seven lookup kinds and loop on five, two effects | 5868 | 2512 |
| sources that play once on seven lookup kinds, one effect | 3574 | 2004 |
| four sources through 256 entries remapped in one row | 8126 | 3790 |

| Mapped calls | Tunes | Whole calls over budget | Starts at peak | Remapped | Remap cycles |
|---|---|---|---|---|---|
| Kit | 33 | 1 | 4 | 4 | 2,970 |

Only the first row with multiple mapped starts exceeded budget before
exclusions. The peak started counted sources.

</details>

<details>
<summary>Counted ticks, sync and absolute addressing</summary>

## A counted tick of two columns

`setEnvelope` uses all eight bits of R11 and R12 (SPEC.md 2.1.3). Compare
first-column place to last row instead of testing bit 7.

Both sweeps use one effect but still lower the level. Last two columns use
absolute addressing.

| tick | marked | counted | marked, absolute | counted, absolute |
|---|---|---|---|---|
| a row written, the places stepped | 152 | 172 | 176 | 196 |
| the end, the places to row `RR` | 138 | 158 | 162 | 182 |
| the end, the timer stopped | 144 | 164 | 152 | 172 |

| Extra cycles | Write | Loop |
|---|---|---|
| Counted handler | 20 | 20 |

A marked final row sets bit 7 of R12. Counted handlers write the full
period. The kit's `envelope` example ends as follows.

| Envelope period | Marker bit | Penultimate | Last marked | Last unmarked |
|---|---|---|---|---|
| First source | 32,768 | 800 | 33,696 | 928 |

Four instances per counted width (one, two or three columns) make twelve.
Instance sizes below compare the two-column handlers.

| Build (bytes) | Counted | Marked | Player | All counted instances |
|---|---|---|---|---|
| PC-relative | 102 | 94 | 14,370 | 1,224 |
| Absolute | 110 | 102 | 14,028 | 1,320 |

## A tick of a target of a sync

Targets 25 to 27 (`syncToneA` to `syncToneC`) add five immediate writes to
the counted two-column handler (SPEC.md 1.12.3, LINKER.md). Before write
1, copy fine and coarse bytes into writes 4 and 5 without a register.
Between writes 2 and 3, each of 15 pads uses four RAM `tst.l` instructions
(64 cycles, 16 bytes, two tone generator steps).

Copy from frame sets immediates when the row becomes current (SPEC.md
4.4.1, 5.1). Ticks run writes 1 to 5 and signal end of interrupt.

Kit tunes, default player. Each sync length step adds 64 cycles.

| tick | 1 | 8 | 16 |
|---|---|---|---|
| a row written, the places stepped | 332 | 780 | 1,292 |
| the end, the places to row `RR` | 318 | 766 | 1,278 |
| copy from frame | 192 | 640 | 1,152 |

At lengths 1, 8 and 16, release 0.24.2 used four writes and n steps at
period 0 (32 cycles per step). Row writes cost 312, 536 and 792 cycles.
Copy from frame cost 172, 396 and 652.

Release 0.21.0 saved three registers and read through a0. Row writes cost
394, 618 and 874 cycles. Pass ends including copy from frame cost 380, 604
and 860.

## A sync at a start

A full-period start syncs immediately (SPEC.md 4.3 step 7). For a counting
timer or another active handler, `ymxr_ssel` (`sync.S`) leaves select to
the caller. Otherwise it applies place reset, reads voice columns and sync
length, then writes select at level 7. Write 1 follows near the tick delay
from timeout, plus any raster mark. Tunes without sync retain the two
instructions.

Kit starts on Timer A or B, lengths 1, 8 and 16. Minimum across cores from
`bsr.w` through return. The ST bus rounds 68000 waits up to multiples of 4
cycles.

| the start | 1 | 8 | 16 |
|---|---|---|---|
| a source's rows | 1,138 | 1,586 | 2,098 |
| copy from frame | 1,112 | 1,560 | 2,072 |

| Start overhead | Select to write 1 (ST) | Voice read | Timer C | Timer D | Reset | Reset with lookup |
|---|---|---|---|---|---|---|
| Cycles | 168 | 132 to 160 | 50 | 40 | 706 | 990 |

| Caller sets select | Other handler | Counting timer |
|---|---|---|
| Cycles | 170 | 208 |

## A tick through an absolute address

Use `YMXR_PCREL=0` for sources beyond signed word reach
(`68k/player/switches.S`, BINARIES.md 5.5). Absolute reads cost 20
cycles against 16. Advancing with `addq.l` costs 28 against 20 with
`addq.w`. Moving an immediate loop cell also costs 28 against 20.
Squares and one-row loops use patched values in both builds.

| tick | cycles |
|---|---|
| a row written, the place stepped | 108 |
| the marker, the place to row `RR` | 94 |
| the marker, the timer stopped | 112 |
| a square's two rows, no place stepped | 80 |
| a source of one row, no place stepped | 56 |
| a row written, the tune running one effect | 100 |
| the marker to row `RR`, one effect | 94 |
| the marker and the stop, one effect | 112 |
| a square's two rows, one effect | 72 |
| a source of one row, one effect | 48 |

Lean handlers omit the level drop on three write paths and end of
interrupt on all five.

| tick | as it is | lean |
|---|---|---|
| a row written, the place stepped | 108 | 76 |
| the marker, the place to row `RR` | 94 | 78 |
| the marker, the timer stopped | 112 | 96 |
| a square's two rows, no place stepped | 80 | 48 |
| a source of one row, no place stepped | 56 | 24 |

PC-relative addressing saves 12 cycles per column on steps and loops
(including counted) and 4 on stops. At 6,000 ticks per second a one-column
digidrum saves 1,440 cycles per frame. Two or three columns double or
triple the saving. Absolute reads cost 12 more cycles per column than the
PC-relative bar estimate.

Absolute starts skip a dozen displacement instructions at level 7,
reducing tick delay.

Init returns -1 for sources beyond the 32,767-byte reach (BINARIES.md
1.5). Placing DTX1 tables or subtunes before images keeps rows near the
player. PC-relative addressing uses a word per place but adds displacement
arithmetic and a reach check.

| PC-relative vs absolute | Handler saving per timer | Extra frame code per timer | Extra shared code |
|---|---|---|---|
| Bytes | 48 | 38 | 382 |

Both builds matched 12,354 writes in register order over 900 Turrican -
world 4-3 frames from first write, as did both 0.4.22 cores. The median
absolute write occurred 1,184 cycles earlier relative to VBL
(`ym/writes.py`).

Use `-cycles` with or without `-abs` for instruction counts, `-clock` for
timing, `-cost` for YMX comparison and `-hatari` for cycle-exact MFP
playback.

</details>

<details>
<summary>ST tick costs, extra cycles per feature and CPU limits</summary>

## The cycles of a tick on the ST

**CPU load.** These costs include 64 cycles for entry and `rte`, bus waits
and interrupt acknowledgement. Cycle-exact Hatari at 8 MHz saturated one
tick kind at a time. Consecutive writes by the same instruction delimit a
tick.

![Default and lean tick costs by source, excluding sync targets](performance/ticks.svg)

**All ST tick costs, including sync targets (cycles)**

| a tick of | as it is | lean |
|---|---|---|
| a source of one row | 140 | 104 |
| a square | 164 | 128 |
| one column | 184 | 148 |
| two columns | 248 | 212 |
| three columns | 312 | 276 |
| one column, counted or under a cut | 204 | 168 |
| two columns, counted or under a cut | 268 | 232 |
| three columns, counted or under a cut | 332 | 296 |
| copy from frame, one column | 192 | 172 |
| copy from frame, two columns | 256 | 236 |
| copy from frame, three columns | 320 | 300 |
| a target of a sync | 440 | 404 |
| copy from frame on a target of a sync | 300 | 280 |

For interrupts before return, counts include the 20 cycles of `rte`. Copy
from frame uses the counted handler until the vector changes. Add
increments below to sync length 1.

| a tick with | cycles more |
|---|---|
| a step of the sync length past the first | 64 |
| a transformation | 24 |
| the raster monitor | 40 |
| a column read through an absolute address | 12 |

Addressing leaves one-row, square and sync copy from frame costs
unchanged. With one effect, one-row, square and one-column ticks save 8
cycles (A tick).

At saturation play cannot finish. Nesting before return overflows the
supervisor stack. Hatari limits use the default VBL player.

| ticks | a second | of the CPU | the stack |
|---|---|---|---|
| two columns, one timer | 34,133 | 106% | grows each frame |
| two columns, one timer | 30,720 | 95% | level |
| two columns, two timers | 34,133 | 106% | grows each frame |
| two columns, two timers | 32,337 | 100% | grows each frame |
| two columns, two timers | 31,508 | 97% | level |
| one column, two timers | 43,886 | 101% | grows each frame |
| one column, two timers | 42,372 | 97% | level |

The tools warn when ticks leave less than the [R4.5
budget](#frame-procedure) for play (tools.md 12.6).

</details>

<details>
<summary>Deferred starts and cuts</summary>

## A deferred start

Effects bit 4 selects `YMXR_DEFER=1` (SPEC.md 4.8, BINARIES.md 2.1).
Without support init returns -1. Only the switch tick runs the stub after
each handler. Five ordinary paths are unchanged.

PC-relative cycles from the start of the end-of-source path.

**Arming.** For a running timer, prepare the inactive bank and installer
rate. Patch the last-row path's first word to `bra.s` to the stub or `nop`
if adjacent.

**Last tick.** The stub calls the installer. Restore the word, stop on
reset, write count and vector, then read the data register immediately
before select (SPEC.md 1.9).

**Stop while pending.** Restore the word and cancel the start to prevent
installation in the next subtune.

| the tick that reads the last row | cycles |
|---|---|
| No pending start, repeat at row `RR` | 56 |
| No pending start, stop the timer | 82 |
| the switch on Timer A or B | 154 |
| the same, with `timerReset` | 184 |
| the switch on Timer C or D, whose control register is shared | 214 |
| the same, with `timerReset` | 244 |

Timers C and D share a control register. At level 7 the installer reads,
masks and writes it to exclude nested updates. Whole ticks add 26 cycles
to the general path and 44 to a square. Totals were 180 and 270 on
`deferred`, and 198, 228 and 258 on Synergy Credits with all starts
deferred.

After arming a square, row 0 costs 48 extra cycles for the test. Row 1
runs the installer.

**Frame cost.** With bit 4 clear, branches stay intact. Bit 5 clear at
start or a place reset adds 8 or 16 cycles to read the vector. All eleven
fixtures matched version 7 without deferred support. Compare [ordinary
calls](#the-play-call).

| Deferred build | Mean call | Peak call |
|---|---|---|
| Synergy Credits | 2,046 | 5,104 |

After an advancing source, bit 5 clear adds 32 cycles to compare row with
R on either build. With bit 4 set, pending checks on target, source and
control changes cost about 50 per start and 22 per stop or retune.

The deferred build adds a second bank, installers, handler stubs and stop
write-back.

| Player bytes | PC-relative | Absolute |
|---|---|---|
| Plain | 14,370 | 14,028 |
| Deferred | 19,332 | 19,170 |
| Lookup | 33,546 | 32,994 |
| Lookup and deferred | 46,544 | 45,982 |

| PC-relative handler bytes | With stub | Without stub |
|---|---|---|
| Wide | 106 | 102 |
| Marked pair | 98 | 94 |

## A cut

Version 11 cuts require `YMXR_MAP=1` (SPEC.md 1.11, BINARIES.md 2.1). Cuts
1 to 127 use counted handlers. Starts under cut 0 use the version 10
handler for the source shape (68k/player/cut.S). The sample excludes
deferred starts.

| tick | a marked source under cut 0 | under a cut |
|---|---|---|
| one column, a row written | 96 | 116 |
| one column, the end of a pass, the place to its loop row | 82 | 102 |
| one column, the end of a pass, the timer stopped | 108 | 128 |
| two columns, a row written | 152 | 172 |
| two columns, the end of a pass, the places to its loop row | 138 | 158 |
| three columns, a row written | 208 | 228 |
| three columns, the end of a pass, the places to its loop row | 194 | 214 |

Comparing place with the last row costs the same across all three widths
and effect counts. Counted sources keep their handler under cut 0. Cutting
a square to one row selects the counted handler even after restoring both
rows. A full recut of an ordinary square or a recut of a one-row source
preserves the handler.

| Tick cost | Write | Pass end |
|---|---|---|
| Comparison overhead | 20 | 20 |
| Square after one-row cut | 116 | 102 |
| Mapping overhead | 24 | 24 |
| Mapped column | 140 | 126 |

`68k/player/cut.S` reads cut rows and source loop row, then sets place and
loop cell per column, loop word and last row's place.

- Identity starts use `ymxr_kone`. One-column identity recuts use the
  first `ymxr_recut` path. Multiple columns also require registers at
  descriptor offsets.
- Recuts on an active counted handler preserve registers, page byte and
  vector.
- The general path reads shape and kind first for all other starts and for
  recuts moving mapped or multi-column sources to counted handlers.

Count to the rate from the effect's start in frame code or, for recuts,
the branch on the source column's set bit.

| the source | a start under a cut | a recut on the counted handler |
|---|---|---|
| one column | 822 to 892 | 1066 to 1096 |
| two columns | 1552 to 1558 | 1712 to 1752 |
| three columns | 1774 | 1856 |
| one column, through a transformation | 2176 to 2242 | 1442 |

Ranges vary by effect, shape and cut. Starts use row F. Keeping place adds
a running-row read and remainder by R.

| Operation | One column | Two columns | Three columns |
|---|---|---|---|
| Start with place kept | 1,182 to 1,202 | 1,890 | - |
| Recut to counted, identity | 1,058 to 1,136 | 1,894 | 2,142 |

Multi-column identity figures cover marked sources. Mapped squares use the
general path.

| Other operations | Cycles |
|---|---|
| Mapped square to counted | 3,030 |
| Keep square handler | 426 |
| Keep one-row handler | 314 |
| Stopped timer | 116 |
| Marked column at row 0 under cut 0 | 490 |

Keeping the handler changes only the running cut. A stopped timer retains
the cut for the next start.

R4.5 counts start and recut routines separately.

**Peak calls with cuts (cycles)**

| tune | the costliest call | as R4.5 counts it |
|---|---|---|
| place resets for a cut starting after row 0 that excludes the repeat row, after a recut to the whole table and for a one-row source under cut 0 | 3972 | 2628 |
| starts at the running row, inside a cut and outside it | 2898 | 2258 |
| a source that plays once under a cut, started again by a select | 2590 | 1960 |
| a square, one row and a counted source under a cut, recut to the whole table | 4880 | 3508 |
| a recut on a stopped timer, read by the start after it | 2632 | 1960 |
| starts under the whole table after a cut, each place reset after, and recuts of a loop and a square started under it | 5826 | 4454 |
| sources of two and three columns under a cut and under the whole table, recut, and a place's reset | 9562 | 5032 |
| starts through a transformation under a cut, remaps under it, and recuts, beside a timer that maps a source under the whole table | 9772 | 4124 |
| recuts on the timers that share a control register | 4070 | 2726 |
| a recut that lengthens a followed source, then a recut past the first halt | 2600 | 1970 |
| a recut that shortens a followed source, then a recut and a select after its halt | 2600 | 1970 |

| Cut sample | Tunes | Whole calls over budget | Starts each | Mapped in first | Cut in first | Wide cuts in second |
|---|---|---|---|---|---|---|
| First rows by cost | 11 | 2 | 4 | 4 | 2 | 4 |

All calls fit after exclusions. Wide cuts use two or three columns.

**Linked size.** The linker includes each feature only when used
(LINKER.md).

| Lookup core (bytes) | Without deferred starts | With deferred starts |
|---|---|---|
| PC-relative in 0.15.0 | 21,966 | 35,908 |
| Absolute in 0.15.0 | 23,256 | 37,954 |
| PC-relative growth | 11,580 | 10,636 |
| Cuts | 3,264 | 3,740 |
| Copy from frame | 2,816 | 2,926 |
| Sync and handlers | 5,520 | 5,818 |
| Claim list | 1,460 | 1,532 |

| Cut code | Routines | Frame code per effect |
|---|---|---|
| Without deferred starts | 2,744 | 130 |

</details>

<details>
<summary>Copy from frame and timer claims</summary>

## Copy from frame

Version 12 copy from frame requires `YMXR_MAP=1` (SPEC.md 3.1.7,
BINARIES.md 2.1). Start selects a one-row counted source, using lookup for
transformations. Each tick ends a pass.

Identity can switch to immediate writes except for sync targets and, on
sync tunes, R0 to R5. `copysync` updates only their frame values (SPEC.md
4.4.1).

Only tunes with copy from frame use `copy` for frames, starts and effects
(LINKER.md). Mask to register width and write the chip only outside the
copy mask.

The kit uses the lookup core.

| tick | cycles |
|---|---|
| one column | 56 |
| two columns | 80 |
| three columns | 104 |
| one column, on the counted handler | 102 |
| two columns, on the counted handler | 158 |
| three columns, on the counted handler | 214 |
| one column, through a transformation | 126 |
| three columns, through a transformation | 238 |

Until the frame switches the vector, identity uses the counted handler.
Then each tick writes one `move.l` per column (copy.S, `ymxr_cxon`).
Counted ticks and mapped one-column ticks match [pass ends under a
cut](#a-cut).

`CPUT` (columns.S) saves frame values and updates immediates for tick
writes. Compare register steps with the same rows without copy or ticks.

| Frame operation | Cycles |
|---|---|
| Extra register work | 54 to 418 |
| Test handler and set vector | 36 to 1,490 |
| Mark row and restore vector | 70 to 144 |

Before writes, read records after any row that sets an effect column and
from arming through settlement of a deferred start. Otherwise reuse the
mask and check pending starts on deferred builds.

| Frame mask | Ordinary | Deferred |
|---|---|---|
| Read records | 634 to 1,634 | 904 to 1,482 |
| Reuse mask | 62 | 142 |

A read marks all four effects. Later frames without reads test one each
from effect 3 (`ymxr_cxon`). Start frames skip this test. Each affected
stub restores the counted vector before the read (`ymxr_csome`, `bsr.w` at
entry).

Start costs by target width, from effect start to rate.

| columns | the player as it is | with the deferred start in |
|---|---|---|
| one | 726 to 806 | 892 to 950 |
| two | 1044 to 1084 | 1270 to 1288 |
| three | 1300 | 1466 |

| Mapped start | Deferred cycles |
|---|---|
| One column | 1,354 to 1,598 |

R4.5 excludes `ymxr_copystart` for identity and `ymxr_copylook` for
transformations.

| tune | the costliest call | as R4.5 counts it |
|---|---|---|
| copy from frame on a register of each kind of handler | 9172 | 6048 |
| copy from frame on targets of two and three registers | 9650 | 6148 |
| copy from frame replaced and replacing, at the frame and deferred, and recut | 8028 | 6172 |
| copy from frame beside a mapped source, its timer remapped to mapping 0 | 4740 | 3610 |
| copy from frame through transformations, remapped, deferred and beside a mapped source | 10614 | 6504 |

| Copy sample | Tunes | Deferred | Whole calls over budget | Effects at start |
|---|---|---|---|---|
| First rows | 5 | 2 | 4 | 3 or 4 |

## The claim list

Version 16 claim lists record row, effect and claim or restore in row
order (SPEC.md 3.6). Process entries after the last write of each row. DTX
counted seven kit tunes bound with `-lazy -restore2`, covering all four
timers with and without lookup (tools.md 17.1).

Skip comparison for empty lists or after the last entry if all precede RR.
Empty lists add the branch cost over release 0.26.0 on default and
`-carried` cores. Linked sets with only empty lists omit the branch
(LINKER.md).

Call costs include comparison and exclude entries and mask writes.

| Call path | Cycles |
|---|---|
| Skip comparison | 10 |
| Later row | 44 |
| Entries then later row | 498 |
| Entries then loop | 458 |
| Entries then skip | 442 |
| Each additional entry | 176 |

Restore depends on saved enable and mask bits (host count 0). Deferred
restore checks pending starts. With lookup, copy from frame also writes
sync masks.

| Entry | Cycles | Level 7 cycles |
|---|---|---|
| Claim | 310 | 180 |
| Claim with saved handler | 304 | 180 |
| Restore | 364 or 380 | 334 or 350 |
| Deferred restore surcharge | 22 | 22 |

| Mask writes | Low | High |
|---|---|---|
| Default | 340 | 356 |
| Lookup | 500 | 524 |

Other timers wait until level 7 ends.

Until all claims, release 0.26.0 reread the next row for 100 cycles plus
26 to 106 per effect (lazy.md). With a claim list, `-lazy` uses the
row comparison until the next claim.

</details>

<details>
<summary>Buffering on the eleven dumps and seven conformance tunes</summary>

## A buffered core

Compare [mean play and advance](buffered.md#against-the-core-without-the-ring)
for total work (BINARIES.md 2.12).

DTX counted 3,000 frames per tune without ticks (`-split`, tools.md 17.1),
checking matching chip and MFP writes after advance and both play calls.
The eleven `ym/test` tunes used `YMXR_sndh-buf.bin` and `YMXR_sndh.bin`.

**Play and advance for the eleven dumps (cycles)**

| tune | core | frames | without the ring, on average | at most | the buffered play call, on average | at most | the advance, on average | at most |
|---|---|---|---|---|---|---|---|---|
| Big - Samantha Fox Strip Poker 6 | plain | 3,000 | 1,086 | 2,998 | 200 | 498 | 1,264 | 3,178 |
| Chambers of Shaolin 5 - you blew it! | plain | 3,000 | 1,172 | 3,830 | 245 | 522 | 1,342 | 3,986 |
| Circus Attractions  2 | plain | 3,000 | 1,164 | 1,824 | 342 | 498 | 1,318 | 1,952 |
| DBA 2 | plain | 3,000 | 1,490 | 4,116 | 321 | 738 | 1,684 | 4,326 |
| DBA 5 | plain | 3,000 | 1,587 | 3,796 | 325 | 714 | 1,780 | 4,022 |
| Digidrum preempt, built | plain | 3,000 | 1,647 | 4,078 | 344 | 724 | 1,891 | 4,566 |
| Retrigger retune, built | plain | 3,000 | 1,413 | 2,830 | 311 | 534 | 1,574 | 2,990 |
| Synergy Credits | plain | 3,000 | 1,963 | 4,610 | 418 | 1,044 | 2,172 | 4,824 |
| Turrican - world 4-3 | plain | 3,000 | 1,545 | 4,412 | 298 | 808 | 1,822 | 4,580 |
| Turrican 2 - world completed 1 | plain | 3,000 | 1,518 | 4,122 | 484 | 832 | 1,651 | 4,294 |
| capture | plain | 3,000 | 1,290 | 3,698 | 267 | 498 | 1,457 | 3,842 |

**Combined overhead and the split test limit**

Buffered play runs slot code and writes the register block. Advance builds
both, advances DTX and models ticks.

| Advance minus unbuffered play | Mean range | Peak range |
|---|---|---|
| Eleven dumps | 133 to 277 | 128 to 488 |
| Kit | 229 to 760 | 498 to 1,458 |

The kit mean range excludes `sync-copies`, within 0.1% of unbuffered play.
The peak range includes all seven tunes.

For both sets, compare combined overhead with F plus a share of unbuffered
play. F is the minimum overhead without code or register writes. Use the
larger of the two tolerances, except for the `cuts` mean (tools.md 17.1).

| Split limit | F (cycles) | Mean | Peak | Tolerance (cycles) | Tolerance (% of limit) | `cuts` mean tolerance (cycles) |
|---|---|---|---|---|---|---|
| `-split` | 366 | 25% | 40% | 100 | 10% | 153 |

Seven kit tunes cover deferred starts, mapping, cuts, copy from frame and
sync on `YMXR_sndh-defer-map-buf.bin` and `YMXR_sndh-defer-map.bin`.

**Play and advance for the seven conformance tunes (cycles)**

| tune | core | frames | without the ring, on average | at most | the buffered play call, on average | at most | the advance, on average | at most |
|---|---|---|---|---|---|---|---|---|
| deferred | -defer -map | 3,000 | 1,315 | 3,996 | 263 | 946 | 1,830 | 4,960 |
| mapped | -defer -map | 3,000 | 2,295 | 6,292 | 407 | 1,628 | 2,625 | 7,424 |
| cut | -defer -map | 3,000 | 1,981 | 2,784 | 384 | 556 | 2,335 | 3,282 |
| cuts | -defer -map | 3,000 | 3,367 | 5,400 | 538 | 1,034 | 4,127 | 6,194 |
| copy-from-frame | -defer -map | 3,000 | 3,360 | 4,904 | 632 | 1,178 | 3,898 | 5,834 |
| sync | -defer -map | 3,000 | 4,249 | 6,842 | 512 | 1,310 | 4,478 | 7,506 |
| sync-copies | -defer -map | 3,000 | 6,533 | 9,292 | 1,103 | 2,044 | 6,532 | 10,750 |

**Cycles over the bound, within tolerance**

| tune | on average | at most |
|---|---|---|
| deferred | 84 | within |
| cuts | 90 | within |

Carried cores track every looping effect's rows and recuts in deferred
tunes. Linked cores track only effects with deferred starts (buffered.md).
Both builds exceeded the bound on the same tunes.

</details>

<details>
<summary>Refill periods with and without buffering</summary>

## A period multiple

`-periodQ` multiplies the column count by Q, then rounds up to the
packing unit (tools.md 4.10). Each live column refills once per
period. Remaining turns are idle.

[One wrap](#the-play-call) per `ym/test` tune on `YMXR_sndh.bin`, unit 2,
`YMXR_FLAGS=-periodQ` (`-cycles`, tools.md 17.1). Final columns measure
bound tune and state block bytes.

![Turrican world 4-3 exceeds the budget at Q = 2 and 4. DBA 2, DBA 5 and Synergy Credits exceed it at Q = 4.](performance/period.svg)

**All three periods by tune, including file and state sizes**

| tune | Q | frames | on average | at most | the advance on average | in the costliest frame | the bound tune | the state block |
|---|---|---|---|---|---|---|---|---|
| Big - Samantha Fox Strip Poker 6 | 1 | 432 | 1,098 | 2,804 | 547 | 2,270 | 2,004 | 1,800 |
| Big - Samantha Fox Strip Poker 6 | 2 | 432 | 1,013 | 3,918 | 462 | 3,384 | 2,000 | 2,520 |
| Big - Samantha Fox Strip Poker 6 | 4 | 432 | 846 | 2,544 | 295 | 1,652 | 2,048 | 3,576 |
| Chambers of Shaolin 5 - you blew it! | 1 | 1,000 | 1,181 | 3,830 | 575 | 3,128 | 2,564 | 1,800 |
| Chambers of Shaolin 5 - you blew it! | 2 | 1,000 | 1,069 | 5,308 | 463 | 4,744 | 2,536 | 2,520 |
| Chambers of Shaolin 5 - you blew it! | 4 | 1,000 | 1,026 | 6,384 | 420 | 5,760 | 2,500 | 3,960 |
| Circus Attractions 2 | 1 | 8 | 1,495 | 1,658 | 766 | 766 | 1,892 | 1,416 |
| Circus Attractions 2 | 2 | 8 | 1,737 | 1,900 | 1,008 | 1,008 | 1,892 | 2,136 |
| Circus Attractions 2 | 4 | 8 | 2,133 | 2,296 | 1,404 | 1,404 | 1,892 | 3,576 |
| DBA 2 | 1 | 19,444 | 1,506 | 4,116 | 664 | 3,386 | 12,548 | 5,560 |
| DBA 2 | 2 | 19,444 | 1,382 | 6,652 | 540 | 5,922 | 12,548 | 5,560 |
| DBA 2 | 4 | 19,444 | 1,312 | 8,446 | 471 | 7,842 | 12,548 | 5,560 |
| DBA 5 | 1 | 22,264 | 1,601 | 3,834 | 740 | 2,734 | 19,340 | 5,560 |
| DBA 5 | 2 | 22,264 | 1,474 | 5,130 | 614 | 4,030 | 19,340 | 5,560 |
| DBA 5 | 4 | 22,264 | 1,406 | 7,878 | 546 | 6,576 | 19,340 | 5,560 |
| Digidrum preempt, built | 1 | 800 | 1,661 | 4,078 | 777 | 2,424 | 3,344 | 3,060 |
| Digidrum preempt, built | 2 | 800 | 1,472 | 4,152 | 589 | 2,560 | 2,988 | 4,320 |
| Digidrum preempt, built | 4 | 800 | 1,364 | 4,782 | 481 | 3,986 | 2,992 | 6,840 |
| Retrigger retune, built | 1 | 1,200 | 1,413 | 2,830 | 668 | 2,096 | 3,584 | 2,640 |
| Retrigger retune, built | 2 | 1,200 | 1,243 | 3,222 | 498 | 2,488 | 3,008 | 3,720 |
| Retrigger retune, built | 4 | 1,200 | 1,152 | 4,248 | 407 | 3,514 | 2,980 | 5,880 |
| Synergy Credits | 1 | 10,756 | 2,035 | 5,072 | 903 | 2,924 | 12,956 | 4,520 |
| Synergy Credits | 2 | 10,756 | 1,871 | 6,282 | 744 | 4,208 | 12,956 | 4,520 |
| Synergy Credits | 4 | 10,756 | 1,724 | 8,026 | 596 | 7,260 | 11,088 | 7,160 |
| Turrican - world 4-3 | 1 | 3,680 | 1,547 | 4,412 | 779 | 3,716 | 5,772 | 2,500 |
| Turrican - world 4-3 | 2 | 3,680 | 1,365 | 7,676 | 599 | 6,950 | 5,112 | 3,520 |
| Turrican - world 4-3 | 4 | 3,680 | 1,218 | 11,234 | 451 | 10,534 | 4,236 | 5,560 |
| Turrican 2 - world completed 1 | 1 | 182 | 1,412 | 4,122 | 697 | 3,456 | 2,792 | 1,848 |
| Turrican 2 - world completed 1 | 2 | 182 | 1,237 | 4,970 | 522 | 3,492 | 2,792 | 2,808 |
| Turrican 2 - world completed 1 | 4 | 182 | 1,150 | 6,012 | 435 | 4,534 | 2,792 | 4,728 |
| capture | 1 | 1,844 | 1,296 | 3,586 | 663 | 3,048 | 3,368 | 1,940 |
| capture | 2 | 1,844 | 1,139 | 5,042 | 506 | 4,348 | 3,136 | 2,720 |
| capture | 4 | 1,844 | 1,068 | 6,282 | 436 | 5,644 | 2,980 | 4,280 |

Idle turns cost 144 cycles against 454 outside the decoder per refill. At
Q = 4 only 12 to 22 of 120 turns refill. Circus Attractions 2 needs a
first refill on all eight frames, raising its mean.

Ten peaks rose. DBA 2 and DBA 5 kept their Q = 1 rings throughout, Synergy
Credits only at Q = 2. Longer back references limited bound tune growth to
one tune at Q = 4.

### Buffered playback at Q = 4

With buffering, only an empty ring can put DTX advance inside play.
The rig used the [same cores](#a-buffered-core) and `-split`.

**Buffered and unbuffered costs at Q = 4 (cycles)**

| tune | core | frames | without the ring, on average | at most | the buffered play call, on average | at most | the advance, on average | at most |
|---|---|---|---|---|---|---|---|---|
| Big - Samantha Fox Strip Poker 6 | -period4 | 3,000 | 834 | 2,544 | 200 | 498 | 1,012 | 2,672 |
| Chambers of Shaolin 5 - you blew it! | -period4 | 3,000 | 1,007 | 7,670 | 245 | 522 | 1,178 | 7,846 |
| Circus Attractions  2 | -period4 | 3,000 | 1,009 | 2,462 | 342 | 498 | 1,163 | 2,590 |
| DBA 2 | -period4 | 3,000 | 1,304 | 8,118 | 321 | 738 | 1,497 | 8,332 |
| DBA 5 | -period4 | 3,000 | 1,403 | 7,082 | 325 | 714 | 1,596 | 7,324 |
| Digidrum preempt, built | -period4 | 3,000 | 1,348 | 5,176 | 344 | 724 | 1,592 | 5,804 |
| Retrigger retune, built | -period4 | 3,000 | 1,152 | 4,248 | 311 | 534 | 1,313 | 4,408 |
| Synergy Credits | -period4 | 3,000 | 1,673 | 8,018 | 418 | 1,044 | 1,881 | 8,220 |
| Turrican - world 4-3 | -period4 | 3,000 | 1,213 | 11,234 | 298 | 808 | 1,490 | 11,402 |
| Turrican 2 - world completed 1 | -period4 | 3,000 | 1,308 | 6,024 | 484 | 832 | 1,441 | 6,260 |
| capture | -period4 | 3,000 | 1,056 | 7,168 | 267 | 498 | 1,223 | 7,320 |

At Q = 4 buffered play costs match Q = 1. Mean advance fell on all eleven
tunes and peak advance rose on ten.

</details>

<details>
<summary>A set with a front: the bytes of one reader and of a room, and the cycles of init</summary>

## A set with a front

The front is 250 bytes before the core, and each bound tune behind it has
4 bytes before it (BINARIES.md 3.5). The play entry of the file branches
past the front, so play costs what it costs without one.

**The kit's 27 tunes at 50 Hz, `ymxr-sndh -carried`, DTX3 at unit 2
(bytes)**

| file | readers | images | file |
|---|---:|---:|---:|
| without a front | 4 | 40,224 | 123,444 |
| with a front | 1 | 35,844 | 119,424 |

The four readers were of 30, 33, 34 and 37 columns. The file shrank by
4,020 bytes, 3.3%.

**Six synthetic tunes past the reach, `set_front.py`.** Each tune has a
sample of 6,000 rows (tools.md, A set with a front). Two of them are
copied into a room of 6,580 bytes, and four play in place.
Without a room every tick reads a row through an absolute address.

**Init.** The front writes the period in 20 cycles. A copy is 38 cycles a
long: `move.l (a1)+,(a3)+`, `subq.l #1,d0` and `bne.s` as it branches. A room of
6,580 bytes costs 62,510 cycles of copy at init, under half a frame at
50 Hz.

</details>
