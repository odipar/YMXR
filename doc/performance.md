# Playback costs

**Does the play call fit in the interrupt?** Compare its *peak*, the
longest call of the tune, with the time that the other interrupts leave.
The peak depends on the format of the table. The default is DTX7, and a
flag selects another format (tools.md 4.9). For the basic call, all
tunes of `ym/test` stay within the budget of [requirement
R4.5](requirements.md), 6,656 cycles, in every format.

![The longest call falls from 4,684 cycles in DTX3 to 3,754 in DTX7, 56% of the budget.](performance/play.svg)

The chart has the longest call of each tune over [all
passes](#the-play-call) of its loop. In DTX7 it is shorter than in DTX3
on ten of the eleven tunes, and 10% longer on Circus Attractions 2. The
table is for the same tunes: the mean of their mean calls, and the
longest call of all, which is one of Synergy Credits in every format.
The figures are in 68000 cycles, without ticks and waits for the bus.

| flags of `ymxs-to-ymxr` | format | unit | mean call | its advance | longest call | spare to 6,656 |
|---|---|---:|---:|---:|---:|---:|
| none | DTX7 | 1 | 888 | 281 | 3,754 | 2,902 |
| `-k2` | DTX7 | 2 | 855 | 249 | 3,184 | 3,472 |
| `-pairs` | DTX7 | 1 | 921 | 314 | 4,154 | 2,502 |
| `-k2 -pairs` | DTX7 | 2 | 881 | 274 | 3,384 | 3,272 |
| `-m64` | DTX7 | 1 | 967 | 360 | 3,952 | 2,704 |
| `-dtx6` | DTX6 | 2 | 1,094 | 487 | 3,676 | 2,980 |
| `-dtx5` | DTX5 | 2 | 1,241 | 634 | 5,226 | 1,430 |
| `-dtx5 -k1` | DTX5 | 1 | 1,386 | 780 | 5,580 | 1,076 |
| `-dtx4` | DTX4 | 2 | 1,227 | 621 | 4,626 | 2,030 |
| `-dtx3` | DTX3 | 2 | 1,246 | 639 | 4,684 | 1,972 |

**When does the longest call come?** It can be hours after the start.
Synergy Credits lasts 108 seconds at 50 Hz and repeats, and in each pass
the refills come at other rows. In DTX7 its longest call comes after
almost three and a half hours. In the first two passes, no call of the
eleven tunes in DTX7 is longer than 3,346 cycles.

**Which rows are for `ymxs-to-sndh`?** Those with `-pairs`.
`ymxs-to-sndh` and `ymxs-to-prg` pack one tune with this flag, for a
smaller state block (tools.md 4.9). The writer then chooses shorter
rings, and a call can need more cycles. On Turrican - world 4-3 the SNDH
file is 1,504 bytes smaller, 12,366 against 13,870, and the mean call is
1,061 cycles in place of 866. For the shorter call, pack and link in two
steps:

    ymxs-to-ymxr < tune.ymxs > tune.ymxr
    ymxr-sndh -cCOMPOSER tune.ymxr > tune.sndh

The title in the SNDH file is then the name of the tune file, and the
composer is that of `-c`.

**How much CPU time does playback use?** Add up the play calls, the
clock of the program and the ticks of the timers, over the same time.
For each timer, multiply the number of its ticks by the [cycles of a
tick on the ST](#the-cycles-of-a-tick-on-the-st), which include entry,
return and waits for the bus. With buffering, add the advance.

R4.5 counts some parts of the play call separately: mapped starts,
remaps, starts under a cut, recuts, starts of copy from frame, the
[tests beside one that waits](#copy-from-frame), starts of sources with
two or three columns, and the [work for a sync](#a-sync-at-a-start).
Count them once in the total.

**Can a digidrum lose ticks?** Yes, if its period is shorter than the
longest time that its interrupt waits. At 8,000 ticks a second the
period is 1,003 cycles. Beside most effects on other timers a tick waits
less than that. It can wait longer beside a long sync and, in the
buffered player, beside a deferred start ([the longest wait of a
tick](#the-longest-wait-of-a-tick)).

**What if the peak is too high?** Pack the tune with `-k2` ([which
flags](../README.md#choice)). In DTX7 the longest call of each of the
eleven tunes is then 8% to 32% shorter. A higher `-extraN` also makes it
shorter (tools.md 4.9). Both make the tune file larger:

| flags, in DTX7 | longest call over all passes, mean of the eleven tunes | their tune files in bytes |
|---|---:|---:|
| none, as with `-extra10` | 2,579 | 30,440 |
| `-extra50` | 2,454 | 31,372 |
| `-extra100` | 2,418 | 31,812 |
| `-k2` | 2,171 | 32,948 |
| `-k2 -extra50` | 2,072 | 33,676 |

If the call is still too long, use [buffering](buffered.md), which needs
7 to 8 KB more memory, or 13 to 24 KB with deferred starts, mappings,
cuts, copies from frame or pitch sources
([measured](choice.md#buffered-play)). The main loop then prepares
frames in advance and puts them in a ring, and the play call in the
interrupt only writes the next one to the chip. The main loop must keep
frames in the ring. If it is empty, play can have to prepare a frame as
well. These tables are for the default units, 1 in DTX7 and 2 in DTX3.

| Synergy Credits in DTX7, first 3,000 frames without ticks | Direct | Buffered |
|---|---:|---:|
| Peak play call (cycles) | 3,072 | 822 |
| Mean play call (cycles) | 1,189 | 325 |
| Mean advance outside play (cycles) | Included in play | 1,662 |

| Synergy Credits in DTX3, first 3,000 frames without ticks | Direct | Buffered |
|---|---:|---:|
| Peak play call (cycles) | 3,902 | 822 |
| Mean play call (cycles) | 1,728 | 325 |
| Mean advance outside play (cycles) | Included in play | 2,202 |

The peak in the interrupt fell, but the total work rose. For the average
cost, add the mean of play and the mean of the advance. Do not add the
two peaks, since they can be in different frames. The buffered play call
costs the same in both formats, and in DTX7 the advance needs a quarter
fewer cycles.

**Why is the peak of Synergy Credits higher in the chart?** The chart is
about all passes of the loop. The longest call comes after the 3,000
frames of these tables, and also after the end of the [run in
Hatari](#against-ymx). The figures from Hatari also include waits for
the bus.

**Can I reduce the average?** Yes, a little. With `-k2` the mean call of
the eleven tunes is 4% shorter in DTX7. The format makes a larger
difference: in DTX7 the mean call of each tune is 22% to 36% shorter
than in DTX3, because the advance needs 281 cycles on average in place
of 639.

![DTX7 needs 56% fewer cycles for the advance, and the rest of the call is equal.](performance/mean.svg)

In DTX3 to DTX6 a longer [refill period](#a-period-multiple) also lowers
the mean. There are fewer refills then, but each is longer, which can
raise the peak. In DTX3, with four times the period, the peak of
Turrican - world 4-3 was more than twice as high. A DTX7 table always
has a period of 32 rows, and the tools ignore `-periodQ` for it.

If memory is the limit, compare [DTX4](dtx4.md), [DTX5](dtx5.md),
[DTX7](dtx7.md) and the [sizes of linked players](sizes.md). If the time
of the play call is, compare [DTX6](dtx6.md) and [DTX7](dtx7.md).

**Can I see how much of a frame the music uses?** Yes, in a program made
with `ymxs-to-prg -perf`. The [red band](#reading-the-bar) is the play
call, and the yellow one an estimate of the time for the ticks. Add
`-raster` to see each tick.

**Does a set of tunes play slower than one tune?** No. One reader is
enough for all tables of a set that differ only in their period, because
the [front](BINARIES.md#3-the-sndh-file) of the file writes the period
at init. The kit's 30 DTX3 tunes at 50 Hz need 6 readers without a
front, and 1 with it, if each is packed separately. In DTX7 the period
is 32 rows in every tune, so the same tunes need 1 reader without a
front. A set can also be too long for PC-relative ticks to reach all of
it. Init then copies a subtune that is out of reach into a *room* near
the player. That saves [12 cycles](#a-tick-through-an-absolute-address)
for each column that a tick reads, on a step or a loop. See [a set with
a front](#a-set-with-a-front).

## Appendix - measurements

Costs are in 68000 cycles unless labelled otherwise. Ticks, starts and
the rest of the [frame procedure](#frame-procedure) cost the same in
every DTX format. Where a figure depends on the format, the section or
the caption has the format and its unit.

<details>
<summary>Play calls, refills and memory since 0.4.22</summary>

## The play call

These are the calls of each tune of `ym/test`, over the tune and its
loop once more. The DTX advance is a part of the call. Waits are not
counted (tools.md 17).

**In DTX7 at unit 1, the default**

| tune, DTX7 at unit 1 | frames | on average | at most | the advance on average | in the costliest frame |
|---|---:|---:|---:|---:|---:|
| Big - Samantha Fox Strip Poker 6 | 430 | 565 | 1,948 | 188 | 1,582 |
| Chambers of Shaolin 5 - you blew it! | 1,000 | 668 | 2,466 | 252 | 2,084 |
| Circus Attractions 2 | 8 | 791 | 884 | 316 | 348 |
| DBA 2 | 19,442 | 962 | 2,586 | 269 | 1,744 |
| DBA 5 | 22,262 | 1,049 | 2,686 | 339 | 1,534 |
| Digidrum preempt, built | 800 | 951 | 2,578 | 296 | 1,162 |
| Retrigger retune, built | 1,200 | 939 | 2,190 | 278 | 1,540 |
| Synergy Credits | 10,754 | 1,260 | 3,346 | 320 | 1,614 |
| Turrican - world 4-3 | 3,680 | 865 | 2,114 | 205 | 1,540 |
| Turrican 2 - world completed 1 | 179 | 896 | 1,940 | 358 | 1,482 |
| capture | 1,842 | 819 | 2,252 | 270 | 1,620 |

**In DTX7 at unit 2, with `-k2`**

| tune, DTX7 at unit 2 | frames | on average | at most | the advance on average | in the costliest frame |
|---|---:|---:|---:|---:|---:|
| Big - Samantha Fox Strip Poker 6 | 432 | 543 | 1,422 | 165 | 1,004 |
| Chambers of Shaolin 5 - you blew it! | 1,000 | 635 | 1,854 | 219 | 1,472 |
| Circus Attractions 2 | 8 | 791 | 884 | 316 | 348 |
| DBA 2 | 19,444 | 931 | 2,158 | 239 | 1,452 |
| DBA 5 | 22,264 | 1,004 | 2,324 | 294 | 1,172 |
| Digidrum preempt, built | 800 | 927 | 2,316 | 272 | 900 |
| Retrigger retune, built | 1,200 | 901 | 1,830 | 240 | 676 |
| Synergy Credits | 10,756 | 1,218 | 2,846 | 278 | 1,662 |
| Turrican - world 4-3 | 3,680 | 850 | 1,914 | 190 | 1,340 |
| Turrican 2 - world completed 1 | 182 | 829 | 1,790 | 291 | 532 |
| capture | 1,844 | 779 | 2,016 | 230 | 1,562 |

**In DTX3 at unit 2, with `-dtx3`**

| tune | frames | on average | at most | the advance on average | in the costliest frame |
|---|---|---|---|---|---|
| Big - Samantha Fox Strip Poker 6 | 432 | 728 | 2636 | 351 | 2270 |
| Chambers of Shaolin 5 - you blew it! | 1000 | 924 | 3674 | 509 | 3128 |
| Circus Attractions 2 | 8 | 1086 | 1302 | 610 | 766 |
| DBA 2 | 19444 | 1356 | 4028 | 664 | 3386 |
| DBA 5 | 22264 | 1429 | 3576 | 719 | 2734 |
| Digidrum preempt, built | 800 | 1332 | 3612 | 677 | 2196 |
| Retrigger retune, built | 1200 | 1302 | 2746 | 641 | 2096 |
| Synergy Credits | 10756 | 1804 | 4656 | 865 | 2924 |
| Turrican - world 4-3 | 3680 | 1354 | 4316 | 694 | 3716 |
| Turrican 2 - world completed 1 | 182 | 1177 | 3966 | 639 | 3456 |
| capture | 1844 | 1213 | 3502 | 663 | 3048 |

**Can a later pass have a longer call?** Yes. The refills go on with
their period of P rows at a repeat, so in the next pass they come at
other rows, and at another place in the ring of N rows. Both are the
same again after R + lcm(R - RR, P, N) frames. For Synergy Credits in
DTX7 these are 1,037,761 frames, almost six hours at 50 Hz. In this
table *two passes* are the frames of the tables above, and *all passes*
those until the refills repeat (`-passes`, tools.md 17.1).

**The longest call (cycles)**

| tune, longest call | DTX7, two passes | DTX7, all passes | DTX7 `-k2`, two passes | DTX7 `-k2`, all passes | DTX3, two passes | DTX3, all passes |
|---|---:|---:|---:|---:|---:|---:|
| Synergy Credits | 3,346 | 3,754 | 2,846 | 3,184 | 4,656 | 4,684 |
| DBA 5 | 2,686 | 3,168 | 2,324 | 2,534 | 3,576 | 3,832 |
| DBA 2 | 2,586 | 2,960 | 2,158 | 2,648 | 4,028 | 4,330 |
| Digidrum preempt, built | 2,578 | 2,726 | 2,316 | 2,480 | 3,612 | 3,612 |
| capture | 2,252 | 2,662 | 2,016 | 2,322 | 3,502 | 3,770 |
| Retrigger retune, built | 2,190 | 2,624 | 1,830 | 2,122 | 2,746 | 2,746 |
| Chambers of Shaolin 5 - you blew it! | 2,466 | 2,556 | 1,854 | 1,998 | 3,674 | 3,674 |
| Big - Samantha Fox Strip Poker 6 | 1,948 | 2,214 | 1,422 | 1,500 | 2,636 | 2,830 |
| Turrican - world 4-3 | 2,114 | 2,114 | 1,914 | 1,914 | 4,316 | 4,320 |
| Turrican 2 - world completed 1 | 1,940 | 1,940 | 1,790 | 1,790 | 3,966 | 3,966 |
| Circus Attractions 2 | 884 | 1,650 | 884 | 1,384 | 1,302 | 1,504 |

Circus Attractions 2 and Turrican 2 have a loop that is shorter than the
ring, and their refills repeat later: every 1,024 frames in DTX7, or
2,048 with `-k2`, and every 262,140 frames in DTX3, where such a loop is
one match of 131,070 rows.

### The advance of DTX7

A *refill* unpacks the next rows of one column into its ring. In DTX7
these are 32 rows, and a period has 32 rows. Each live column is
refilled once in it, and the rows that are left have an idle turn. With
more than 32 live columns some rows refill two (SPEC.md 3.3.3). A
constant column does not need a ring or refills, since its value is in
an instruction.

In 85% of the rows of the eleven tunes the advance does not read a
token: the turn is idle, or a skip or a match goes on. The other 15%
need about half of the cycles of the advance.

**The turns by their cycles, in the first 3,000 frames of each tune**

| a turn in DTX7 | rows, unit 1 | cycles, unit 1 | rows, unit 2 | cycles, unit 2 |
|---|---:|---:|---:|---:|
| idle, no column is refilled | 45.4% | 92 | 45.4% | 92 |
| the last idle turn of a period | 3.1% | 120 to 152 | 3.1% | 120 to 152 |
| a refill inside a skip | 22.3% | 124 | 23.9% | 124 |
| a refill inside a match | 13.4% | 294 to 376 | 11.5% | 294 to 376 |
| the same, with a source across the end of the ring | 0.5% | 492 | 0.5% | 492 to 500 |
| the other refills, nearly all of which read tokens | 15.3% | 396 to 2,084 | 15.6% | 380 to 1,628 |
| the mean of these other refills | | 922 | | 733 |

These are 17,459 rows at unit 1 and 17,466 at unit 2, since short tunes
have fewer than 3,000 frames.

### The advance of DTX3

In DTX3 a *refill* unpacks the next rows of one column into its ring. At
unit 2 these are fifteen units of two bytes, for thirty rows (tools.md
4). The figures are for unit 2, apart from the row with the name `Unit
1`.

| Refill work | Cycles |
|---|---:|
| Refill outside decoder | 454 |
| Loop fits ring | 416 |
| Ring end surcharge | 16 |
| Copy a long match | 12 per unit |
| Idle turn | 144 |
| Short operation (approx.) | 200 to 260 |

Outside the decoder, a refill saves and loads eight registers, moves the
mark and selects the next column. ST4 replays a loop that is longer than
a back reference reaches (DTX abi.md 4). Two of the tunes have a loop
that fits in the ring:

| Loop in ring | Rows |
|---|---|
| Circus Attractions 2 | 4 |
| Turrican 2 - world completed 1 | 2 |

A ring of sixty bytes is two periods long. Every second refill therefore
ends at the end of the ring, and sets the pointer back by N. Circus
Attractions 2 has seven live columns. Init refills one of them when it
reads row 0, and the first six of the eight frames refill the others.
All six do:

| Short run | Frames with a refill | Cycles outside decoder |
|---|---|---|
| Circus Attractions 2 | 6 | 432 |

A refill that goes on with a match from the one before it does not parse
an operation. It only copies. If the source is before the start of the
ring, ST4 adds the size of the ring to the address (`source_wrapped`). A
copy across the start is done in two parts.

| Copy source | Cycles | Extra cycles |
|---|---|---|
| After ring start | 334 | Baseline |
| Before ring start | 378 | 44 |
| Across ring start | 516 | 182 |
| Unit 1 | 576 | - |

What does an operation cost? The slope in the next table is a least
squares fit of the cycles in the decoder to the number of operations,
over all refills. In a refill with few operations the fixed costs are
the largest part. The endpoint estimates are therefore from the tunes
that have refills with ten operations or more.

| Across tunes | Low | High |
|---|---|---|
| Live columns | 6 | 22 |
| Slope (cycles per operation) | 195 | 256 |
| Tune at slope limit | Turrican 2 - world completed 1 | DBA 2 |
| Endpoint estimate | 179 | 213 |

| Decoder | Peak | Above copy | Operations | Cycles per operation |
|---|---|---|---|---|
| Turrican - world 4-3 | 3,246 | 2,912 | 14 | 208 |

### Packing unit

Turrican - world 4-3 in DTX7, in bytes and 68000 cycles, over the tune
and its loop once more.

| measure in DTX7 | unit 1 | unit 2 |
|---|---:|---:|
| Bytes of the packed table | 1,163 | 1,328 |
| Mean advance | 205 | 190 |
| Advance in the costliest frame | 1,540 | 1,340 |
| Mean call | 865 | 850 |
| Peak call | 2,114 | 1,914 |

In DTX7 unit 1 is the default. The eleven tunes of `ym/test` all fit in
the budget at both units, and `-k2` makes their mean call 4% shorter.

The same tune in DTX3:

| Measure | Unit 1 | Unit 2 |
|---|---:|---:|
| Bytes of the packed table | 2,792 | 2,980 |
| Mean advance | 822 | 694 |
| Advance in the costliest frame | 4,202 | 3,716 |
| Mean call | 1,482 | 1,354 |
| Peak call | 4,828 | 4,316 |

In DTX3 unit 1 (`-k1`) saves space, but five of the eleven Scavenger
tunes were over the budget of R4.5 with it. DBA 4 had a peak of 7,248.
At unit 2 all of them fit.

### Frame procedure

The mean of play minus the mean of the advance is the cost of the [frame
procedure](plan.md): entry and exit, the tests of fourteen registers,
the writes and the effects. The player saves cycles in it as follows:

- An effect that the tune does not use is skipped with one branch. For
  one that it uses, init writes the first read of the effect over that
  branch, so this test costs no cycles. Three set bits are tested
  together, and if they are 0, only the count is read. A [linked
  player](LINKER.md#pieces) tests only the columns that its tunes need.
- For a tone period the fine column is read first. If it is not 0, only
  the set bit of the coarse column is still tested. If both columns are
  0, the row leaves the period.
- One test covers R11, R12 and the shape in a row that leaves all three.
  In a tune that never sets them, init writes branches past their steps.
- A bit that marks a 0 is only tested for a value of 0, and a select is
  only made for a write.
- Init writes constant values into the instructions. That costs 8
  cycles, against 12 through the row pointer.

In DTX3 the refill in the longest call is usually the longest one of the
tune, or within a few hundred cycles of it. In DTX7 it was up to 830
cycles shorter than the longest one, because the packer puts a long
refill in a row with few other cycles (tools.md 4.9).

In DTX3 the state of each decoder is restored at its first refill after
a repeat, so that there is at most one such copy in a row. In DTX7 a
[loop token][loop] at the end of the stream goes back to the repeat row.

[loop]: https://github.com/odipar/MAAT/blob/main/doc/SPEC.md#37-loop-token

These are the longest calls, in DTX3 at unit 2 and in DTX7 at unit 1.
The first row is for the tune and its loop once more.

| Closest to R4.5 | Tunes | Budget | Peak | Spare |
|---|---|---|---|---|
| Synergy Credits | 11 | 6,656 | 4,656 | 2,000 |
| Synergy Credits, all passes | 11 | 6,656 | 4,684 | 1,972 |
| Synergy Credits in DTX7, all passes | 11 | 6,656 | 3,754 | 2,902 |

### Comparison with release 0.4.22

Both releases were measured in the same way, at unit 2, this release
with a DTX3 table. In 0.4.22 each column had a ring of 960 bytes.

**Mean and peak calls in DTX3 compared with 0.4.22 (cycles)**

| tune | on average, 0.4.22 | on average | at most, 0.4.22 | at most |
|---|---|---|---|---|
| Big - Samantha Fox Strip Poker 6 | 1292 | 728 | 1924 | 2636 |
| Chambers of Shaolin 5 - you blew it! | 1367 | 924 | 3258 | 3674 |
| Circus Attractions 2 | 1446 | 1086 | 1648 | 1302 |
| DBA 2 | 1674 | 1356 | 4272 | 4028 |
| DBA 5 | 1754 | 1429 | 3606 | 3576 |
| Digidrum preempt, built | 1627 | 1332 | 2762 | 3612 |
| Retrigger retune, built | 1490 | 1302 | 2220 | 2746 |
| Synergy Credits | 2030 | 1804 | 5094 | 4656 |
| Turrican - world 4-3 | 1606 | 1354 | 4532 | 4316 |
| Turrican 2 - world completed 1 | 1606 | 1177 | 4060 | 3966 |
| capture | 1414 | 1213 | 3422 | 3502 |

The mean fell on every tune, by 188 to 564 cycles. The peak rose on five
tunes, by 80 to 850 cycles, and fell on six, by 30 to 438. The smallest
margin in 0.4.22 was 1,562 cycles.

The state block includes the rings (BINARIES.md 1).

**Bound tune and state block in DTX3 compared with 0.4.22 (bytes)**

| tune | bound tune, 0.4.22 | state block, 0.4.22 | bound tune | state block | the two against 0.4.22 |
|---|---|---|---|---|---|
| Big - Samantha Fox Strip Poker 6 | 3448 | 30312 | 1828 | 960 | -92% |
| Chambers of Shaolin 5 - you blew it! | 3904 | 30312 | 2408 | 1520 | -89% |
| Circus Attractions 2 | 3292 | 30312 | 1760 | 876 | -92% |
| DBA 2 | 9740 | 31272 | 12512 | 5560 | -56% |
| DBA 5 | 14932 | 31272 | 17724 | 5560 | -50% |
| Digidrum preempt, built | 4096 | 30312 | 2516 | 2500 | -85% |
| Retrigger retune, built | 3952 | 30312 | 3524 | 2500 | -82% |
| Synergy Credits | 9600 | 31272 | 11296 | 4520 | -61% |
| Turrican - world 4-3 | 5084 | 31272 | 5152 | 2220 | -80% |
| Turrican 2 - world completed 1 | 4084 | 30312 | 2716 | 1632 | -87% |
| capture | 4328 | 30312 | 3372 | 1940 | -85% |

With a shorter ring, a back reference reaches less far, so the packed
tune can be larger (tools.md 4.2). Now that the rings are 60 to 240
bytes for each live column, instead of thirty of 960 bytes, four tunes
are larger, by up to 2,792 bytes. DBA 5 was also measured with only the
ring changed. With 240 bytes instead of `-m960`, the tune went from
12,888 to 17,724 bytes, and the state block from 17,800 to 5,560.

</details>

<details>
<summary>Raster colours, clock overhead and YMX in Hatari</summary>

## The raster monitor

The raster monitor shows each tick as a stripe of colour. Use
`ymxr-sndh -raster`, or assemble `68k/YMXR.S` with `rmac -dYMXR_PERF=1`.
The clock stays the same. Each handler changes the background colour
with an exclusive or at its entry, and changes it back before the end of
interrupt. When one tick interrupts another, their colours combine. The
four colours are easy to tell apart on black, and on the red and yellow
bands.

| Effect | Timer | On black |
|---|---|---|
| 0 | A | Dark green |
| 1 | D | Pink |
| 2 | B | Orange |
| 3 | C | Cyan |

### Reading the bar

With `-perf`, a YMXS converter stores the cost of the ticks in the tune,
in the bar column. For each group of four rows it is an estimate for the
most expensive frame of the group: the cost of all its ticks, with entry
and return, but without the colour changes ([encoding of the
bar](SPEC.md#113-the-bar)).

A program made with `ymxr-prg -perf` or `ymxs-to-prg -perf` shows it, on
a colour display at 50 Hz. The VBL reads the estimate. At the first
visible line, the HBL handler sets the background to red, calls play,
and then sets it to dark yellow. The yellow band is two scanlines for
each unit of 1,024 cycles. Without a bar column it is zero lines. The
band only shows a total: the ticks can come anywhere in the frame
(BINARIES.md 4.12).

| ST cycles | Scanline | Entry | `rte` | Colour per tick |
|---|---|---|---|---|
| Raster monitor | 512 | 44 | 20 | 40 |

### Measuring from the VBL

`ym/cost.sh` builds a core with `-raster` and a program with `-perf`,
and traces the writes of the background colour in cycle-exact Hatari.
`ym/cost.py` reads the time from red to yellow. It subtracts the bands
of the ticks in that time, and the cycles that the SNDH entry adds. The
result is the time of a play call of the player alone, as in the other
tables. The entry and the return of a tick are outside its band, so they
are counted if they come during play. In this program, the writes to the
chip come later than in plain playback from the VBL, because play waits
for the first visible line.

| Overhead | Mean cycles | Profiler tolerance (cycles) |
|---|---:|---:|
| SNDH entry | 241 | 1 |

In a program a play call has the `jsr` of the stub, the branch at offset
8 of the core, saving the registers, the address of the workspace and
the call of the row. These cost 329 cycles, with the return. The player
alone has a test for the end of the tune and saves one register, which
is 88 cycles, so the SNDH entry adds 241. For the estimate at run time,
its overhead and the bounds of the error, see the [earlier
monitor][previous].

[previous]: https://github.com/odipar/YMXR/blob/b07631381936431f7d8635854b710d33fd0c67bc/doc/performance.md#the-raster-monitor

YMX and YMXR both write to the chip before they decode. For YMXR:

| First write after VBL | Frames | Earliest (cycles) |
|---|---|---|
| DBA 2 | 3,000 | 508 |

## The program's clock

| Rate | Ticks per row | Ticks/s | Handler incl. `rte` | With entry | Cycles/s | CPU |
|---|---|---|---|---|---|---|
| 50 Hz | 3 | 150 | 183 | 227 | 45,650 | 0.57% |
| 60 Hz | 4 | 240 | 172 | 216 | 65,760 | 0.82% |

The program calls play from Timer C, or from Timer D if the tune claims
Timer C, with the same handler (BINARIES.md 4.8). The figures are from
several thousand ticks in Hatari for each rate (`test_ymxr.py -clock`).

The cost of the clock is the number of ticks in a second times the
cycles of a tick with entry, plus the cycles to save and restore the
registers, once for each row. The play call is counted separately.

| Clock | CPU cycles/s | Save and restore | Handler without row |
|---|---|---|---|
| Timer stub | 8,021,247 | 232 | 140 |

In each frame the VBL handler of such a program waits for one scanline
and writes the background (BINARIES.md 4.7). With its entry that is 633
cycles, or 0.39% of the CPU at 50 Hz.

Before 0.4.11 the clock ran at 200 Hz. For a tune at 50 Hz, that was 50
ticks a second more than now. At 60 Hz it was 40 fewer, but the rows
were not evenly spaced (BINARIES.md 4.10).

| Old clock | Extra cycles/s at 50 Hz | Saved cycles/s at 60 Hz |
|---|---|---|
| Approximate cost | 9,200 | 7,400 |

From the VBL, the handler runs once in each frame, at 50 Hz, with the
frame procedure (BINARIES.md 4.8).

## Against YMX

Both players played the same dumps in cycle-exact Hatari, and the times
are from a trace of the colour palette. For YMX 0.10.1 the time is from
the end of its first test to yellow. For YMXR it is the whole play
routine, with a DTX3 table at unit 2 (`ym/cost.sh`). Hatari 2.6.1 ran
YMX with TOS 2.06, and YMXR with EmuTOS 1.4.

| Run | VBLs | YMX calls | YMXR calls |
|---|---|---|---|
| Hatari | 2300 | 2,019 | 2,039 |

**How exact are these figures?** At the edge of a call, the entry and
the `rte` of a tick can be inside it or outside, which is 64 cycles for
a tick. This changes with the version of TOS, of Hatari and of the
program. The longest call of Synergy Credits can also have one tick more
or less of each of two timers. An earlier player measured 4,597 to 4,849
cycles for it, depending on the frame in which it started. `-cost`
starts without the details (BINARIES.md 4.13), because their text moves
the start frame. In release 0.45.0 the mean of Turrican was 1,432.6 to
1,436.7 cycles in runs with a longer title, another TOS and another time
for its boot.

| Tolerance | Mean | 99th call | Longest call |
|---|---|---|---|
| `-cost` | 4 | 64 | 128 |

| tune | player | on average | the 99th call in a hundred | at most |
|---|---|---|---|---|
| Synergy Credits | YMX 0.10.1 | 2330 | 3680 | 4716 |
| Synergy Credits | YMXR | 1776 | 3251 | 4079 |
| Turrican - world 4-3 | YMX 0.10.1 | 1897 | 3360 | 4284 |
| Turrican - world 4-3 | YMXR | 1439 | 3475 | 4523 |

These figures differ from those of the [play call](#the-play-call) in
DTX3. There the rig counts whole tunes, without waits. This run in
Hatari includes the waits for the shifter, and stops before the peak of
Synergy Credits. By the count of the rig, the mean call in DTX7 is 30%
shorter than in DTX3 on Synergy Credits, and 36% on Turrican - world
4-3.

| YMXR against YMX | Mean saving | Peak change |
|---|---|---|
| Turrican - world 4-3 | 1/4 | +6% |
| Synergy Credits | 1/4 | -14% |

**Where does the difference come from?** YMX writes all fourteen
registers, each with a `movep`. YMXR tests the columns, writes the
registers that are set, and reads the effects. On Turrican - world 4-3:

| Measure | YMX | YMXR |
|---|---|---|
| Mean excluding decode | 908 | 660 |
| Turns per period | 24 | 30 |
| Live turns | 21 | 15 |
| Idle turns | 3 | 15 |
| Bytes per group | 24 | 30 |
| Two-byte units per refill | 12 | 15 |
| Operations in the heaviest refill | 12 | 14 |

| YMX on Turrican | Calls | Mean cycles |
|---|---|---|
| Idle | 252 | 1,012 |
| Refill | 1,767 | 2,023 |

A refill parses at most one operation for each unit, and a refill of
YMXR has more units.

At unit 2, YMX plays one frame twice, and YMXR inserts a row in which
every register is unset (SPEC.md 6, rule 6). The run at unit 1, also in
DTX3, used the same length of the sample.

| Synergy Credits | Unit 2 peak frame, full tune | Units per refill at unit 1 | Unit 1 peak, Hatari |
|---|---|---|---|
| YMXR | 5,347 | 30 | 5,162 |

**Why does YMXR not write every register as well?** Clauses 1.1 to 1.7
of SPEC.md would have to change, and five bits would get another
meaning, against R6.2. YMXR only makes a select for a write:

| Dense register test | Write | Effect gate | Old test |
|---|---|---|---|
| Cycles | 36 | 22 | 30 |

| Change per frame | Tunes | Low | High |
|---|---|---|---|
| Extra cycles | 11 | 16 | 277 |

</details>

<details>
<summary>Ordinary, lean and buffered tick handlers</summary>

## A tick

These are the cycles of a handler. Add 44 for the entry of the interrupt
and 20 for the `rte`. For figures with waits see the [cycles on the
ST](#the-cycles-of-a-tick-on-the-st).

| tick | highest effect | other effects | lean |
|---|---|---|---|
| a row written, the place stepped | 80 | 96 | 64 |
| the marker, the place to row `RR` | 82 | 82 | 66 |
| the marker, the timer stopped | 108 | 108 | 92 |
| a square's two rows, no place stepped | 56 | 72 | 40 |
| a source of one row, no place stepped | 40 | 56 | 24 |

A tick that first writes 15 to the coarse register of a tone period
(SPEC.md 5.1.3) costs 24 cycles more than the tables of this document
have for its number of columns.

**Why are there two columns for the default player?** After a tick has
written its row, it lowers the interrupt level, so that a timer of
higher priority can interrupt the rest of it (SPEC.md 5.1.2). The
*highest effect* of a tune is the one whose timer has the highest
priority. No other timer of the tune can interrupt its ticks, so they
leave the level as it is and are 16 cycles shorter. The MFP has the
timers in the order A, B, C and D, which are effects 0, 2, 3 and 1. A
tick that ends a source never lowers the level. A table of ticks in this
document without a column for the highest effect is for the other
effects.

A timer of the host with a higher priority than the highest effect waits
until that tick returns. That is at most 20 cycles more than it waits
for a tick that lowers the level.

In two cases the ticks of the highest effect also lower the level, and
cost as much as those of the other effects:

- The effect has a callback (BINARIES.md 2.11). In a tune with only one
  effect its ticks have two nops instead, and cost 8 cycles less than
  that.
- A handler of the host interrupts a tick of that effect, and calls init
  for the next subtune. This lasts until the init after that.

With the default PC-relative addresses, a tick of the highest effect
that writes one column costs 144 cycles with entry and `rte`, and 168
[on the ST](#the-cycles-of-a-tick-on-the-st), with the waits for the
bus. On an ST, a digidrum at 8,000 ticks a second uses 17% of the time,
or 2.1% for each 1,000 ticks.

A square does not read rows. It has two handlers, one for each row
(`SQUARE` in 68k/player/ticks.S). Each has the value of its row in an
instruction, and then aims the vector at the other one. This is the same
in every core. The next table has the cycles that a square saves against
the handler that reads rows.

| Square ticks | Highest effect, ticks/frame | Other effect, ticks/frame | Saved cycles/frame |
|---|---|---|---|
| Synergy Credits | 13.9 | 15.6 | 613 |
| DBA 2 | 24.8 | 0 | 620 |
| DBA 5 | 20.2 | 0 | 505 |

A handler does two things for its host. It writes the end of interrupt,
since TOS uses the MFP in that mode. And below another effect it lowers
the interrupt level, so that ticks can nest. For a host that does not
need either, there is the *lean* player, with `YMXR_NEST=0` and
`YMXR_AEOI=1` (BINARIES.md 2.1).

**What does the lean player save?** 16 cycles in every tick, and 16 more
where a tick lowers the level. In a frame that is 722 cycles on average
on Synergy Credits, 397 on DBA 2 and 323 on DBA 5. Use both switches
together. With the automatic end of interrupt the in-service bit is
cleared, and then only the level keeps timers of lower priority waiting.
Init claims the vector register of the MFP, and stop restores it.

**Which programs have it?** Those with one timer, and those with a pitch
source ([tools.md 13.1](tools.md#13-ymxr-prg)). A pitch source has the
most ticks: a wave of 32 rows at 440 Hz has 282 in a frame of 50 Hz.
With 20 cycles less for each on the ST, a frame costs 5,640 cycles less.

**Do the cores write the same values?** Yes, but a tick can come before
a row on one core and after it on another. Four cores of 0.45.0 (the
default, `-lean`, `-abs` and `-raster`) played Synergy Credits in
Hatari. Each made about 14,600 writes in the 900 frames from the first
write. Every register except R10 had the same sequence. On R10, which a
timer writes, the sequence was different at fewer than 100 places in
10,800 writes, where a tick and a row came close together.
`ym/writes.py` reports the first of these places.

**Nesting.** A handler completes its step in the source before it lowers
the interrupt level (SPEC.md 5.1.2). A frame that interrupts the rest of
the tick then reads the new place.

**Deferred starts in the buffered player.** The handlers count the
passes of a source. At the end of a pass, `PASSEND` in
`68k/player/ticks.S` adds 1 to the count and then lowers the level,
after the writes to the chip and before the end of interrupt. A frame
that interrupts the tick from there on reads the new count when it arms
a start. Until the end of interrupt, the in-service bit keeps this timer
and those of lower priority waiting. For the highest effect there are
nops in place of the drop.

Which effects count their passes? The arming of a start reads only the
count of its effect. In a carried core, all effects of a tune with
deferred starts count. In a linked core only the effects that defer a
start do (LINKER.md). For an effect that counts, init writes the add and
the level drop into the handlers. In the one-row handler, two nops
replace the other drop, because every tick of it reaches the end of a
pass. For an effect that does not count, init writes branches over the
add and the drop, also in the handler for copy from frame. The second
handler of a square has the add only if its effect counts.

| Extra cycles over unbuffered | Skip count | Count passes | Highest effect, skip | Highest effect, count |
|---|---|---|---|---|
| Pass end | 20 | 46 | 20 | 38 |
| One-row source | 20 | 38 | 28 | 46 |
| Halt | 10 | 36 | 10 | 28 |
| Square row 1 | 0 | 20 | 0 | 20 |
| Copy from frame | 10 | 20 | 10 | 20 |

| Special cases | Extra cycles |
|---|---|
| Clear count on deferred start | 20 |
| Counted handler in place of the general one | 20 |

The last row is about tunes with cuts. After some recuts and in some
deferred starts, the buffered core runs a source on the [counted
handler](#a-cut), where the unbuffered core has it on the general one.
Each of its ticks is then longer.

The one-row handler of an unbuffered core leaves out the drop for the
highest effect. In a buffered core it has two nops there, which are 8
cycles.

**Starts.** The start of a square writes the register and the row of
each of its two handlers with one `move.l`. A start over a running
square writes only the two rows, unless a row has set the target since
the last start. The register, the vector and the phase then stay as they
are, and interrupts stay enabled. In Synergy Credits, DBA 2 and DBA 5
each effect starts one square at row 0, and starts the others over a
running one. The table has the cycles of a start up to the rate of the
timer.

| Start up to the rate | Row 0 | Running row |
|---|---|---|
| One column | 316 | 434 |
| Square | 264 | 408 |
| Square over a running square | - | 150 |
| Two columns | 1,268 | - |
| Counted, one column | 874 | - |

The kit's tune voices starts four sources of two and three columns in
row 32. That call costs 8,128 cycles in DTX3 at unit 2, and it is the
only one of the kit over the limit of R4.5 without a mapping, a cut,
copy from frame or a sync.

**Loops of one row.** For a source of one row that repeats, `ONEROW`
(68k/player/ticks.S) has the value of row 0 in an instruction (SPEC.md
3.2). A tick then costs 40 cycles for the highest effect, or 56 for
another, instead of 82. On `retune`, a buzzer of 383 Hz with 7.7 ticks a
frame, this saves 323 cycles a frame. Only that tune, which was built
for it, and the kit have such a source. None of the 83 tunes of the
corpus with sources has one.

**The choice of a handler.** A start writes the target into the handler,
from the record of the effect. The test for the three shapes costs 12
cycles for a source that steps a place, 30 for a square and 28 for a
source of one row. If a tune has only one of the special shapes, squares
or sources of one row, init selects a direct branch. There are two more
tests for a start without a place reset. In 0.1.0 they cost 3 cycles a
frame on DBA 2 and DBA 5 and 5 on Synergy Credits, and 8 at the peaks of
the last two.

**The workspace.** For each source, init stores the addresses of the
first row and of the loop cell in the workspace, in two longs. To find a
source then costs 48 cycles, instead of 100 through the index and the
header. In 0.1.0 this saved 38 cycles a frame on Synergy Credits, 22 on
DBA 2 and 21 on DBA 5, and 60 to 94 at the peaks.

The number of a source has seven bits, so there is room for 127. A
second table of the same size has the loop cells and strides of sources
with several columns. The record of an effect grew from 8 to 20 bytes,
of which the last 4 are for the number of rows. With deferred starts a
record is 64 bytes, of which the last 44 are for those starts.
BINARIES.md 2 has the size of the workspace, `YMXR_FIXED`, for each
core.

</details>

<details>
<summary>Transformations, remaps and 34 columns</summary>

## A tick through a transformation

A player with `YMXR_MAP=1` has the *lookup*, and reads tunes of version
10 (BINARIES.md 2.1). A source through the identity, mapping 0, uses the
ordinary handlers. The handlers `TICKL` and `TICKWL`
(68k/player/lookup_ticks.S) are for sources through a transformation.
They write the value of the source, the *key*, into the instruction
`move.b page(pc),$FFFF8802.w`, as the low byte of its displacement. The
high byte selects the page, which is after the core (BINARIES.md 5.6).

**General handler.** The table compares ways to do this. The last column
is the whole tick that writes a row and steps the place, below another
effect.

| the row's read and the marker's branch | cycles | bytes | the handler |
|---|---|---|---|
| through the identity: `move.b place(pc),port`, `bmi.s` | 28 | 8 | 96 |
| through a transformation: `move.b place(pc),key.l`, then `move.b page(pc),port`, `bmi.s` | 52 | 16 | 120 |
| for comparison: `lea` the table, an indexed read, d0 and a0 saved | 94 | 26 | 162 |
| for comparison: an indexed read through the program counter, d0 saved | 62 | 18 | 130 |

The write of the key does not need a register. The indexed read through
the program counter was the alternative, but it only reaches the page
next to the handler.

| Mapped example | Rows/s | Extra cycles/frame | Hz |
|---|---|---|---|
| One source | 8,192 | 3,932 | 50 |

**Lookup cycles per tick**

| tick through a transformation | as it is | lean | absolute |
|---|---|---|---|
| a row written, the place stepped | 120 | 88 | 132 |
| the marker, the place to row `RR` | 106 | 90 | 118 |
| the marker, the timer stopped | 142 | 126 | 146 |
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

A tick that stops the timer has a `bra.w` more, which is 10 cycles
(68k/player/lookup_ticks.S, TICKL).

| Lookup overhead | Write or loop | Stop | Counted vs general (one column) |
|---|---|---|---|
| Extra cycles | 24 | 34 | 20 |

| Lookup read | Key write | Page read | Saved on read | Identity read |
|---|---|---|---|---|
| Absolute | 28 | 20 | 4 | 24 |

In the default and the lean build, the write of the key is the whole
difference. It does not matter which of the columns goes through the
lookup: the last one of `setToneX` and `setEnvelope`, the first of
`setNoiseX`, the last of `setBuzzer`, the middle one of `setVoiceX`, or
one of a counted pair. Squares and sources of one row cost the same as
through the identity, because their handlers have the transformed values
in the instructions.

## Short loops

A linked player can have a handler for each row of a *short loop*, a
source of 3 to 16 rows that repeats from row 0. The linker selects these
handlers for the effects that they make cheaper
([LINKER.md](LINKER.md#short-loops)). Each has its row in an
instruction, also a row through a transformation, and then aims the
vector at the handler of the next row. So a tick costs what a tick of a
square costs.

| A row of a short loop | Highest effect | Other effects | Lean |
|---|---:|---:|---:|
| A handler for each row | 56 | 72 | 40 |
| The general handler | 80 | 96 | 64 |
| Saved | 24 | 24 | 24 |
| The handler with the lookup | 104 | 120 | 88 |
| Saved through a transformation | 48 | 48 | 48 |

At the last row, the general handler moves its place back to row 0. That
costs 82 cycles, or 66 in the lean player, so the last row of a loop
saves 10 to 26 cycles, and through a transformation 34 to 50. With
absolute addresses every other row saves 36 or 60, because the general
handler costs 12 cycles more there.

**What does a start cost?** It writes every row of the source, and so
does a remap. The table has the cycles that this adds to a frame,
against the same frame with the general handler. A negative number is a
saving. The loop of two rows is a square, which starts in the same way
in such a player.

| Added to a frame, by rows | 2 | 4 | 8 | 16 |
|---|---:|---:|---:|---:|
| The first start | 502 | 556 | 726 | 860 |
| A start over a loop with as many rows | 238 | 58 | 226 | 562 |
| The same with a place reset | 304 | 356 | 524 | 860 |
| A start over a source of one row | 424 | 506 | 674 | 1,010 |
| A start over a loop with one row more | 756 | 820 | 990 | 1,184 |

| Added through a transformation, by rows | 2 | 4 | 8 | 16 |
|---|---:|---:|---:|---:|
| The first start | 440 | 624 | 882 | 1,192 |
| A start over a loop with as many rows | -154 | 6 | 262 | 774 |
| The same with a place reset | 242 | 494 | 750 | 1,262 |
| A start over a source of one row | 320 | 514 | 770 | 1,282 |
| A start over a loop with one row more | 756 | 936 | 1,194 | 1,564 |
| A remap | 48 | 670 | 926 | 1,438 |
| A remap to the identity | 134 | -586 | -418 | -82 |
| A remap from the identity | 42 | -838 | -582 | -70 |

The rig counts these on Timer A (`-onlyloops`). The model of the linker
has [figures](LINKER.md#short-loops) close to these.

**Can a tick come between two rows?** Yes, because interrupts stay
enabled while most of the rows are written, in the order in which the
ticks play them. A row costs 42 cycles, or 64 through a transformation,
which is less than a tick. So after the first tick that plays a new row,
every tick finds its row written, and the change comes between two
ticks. If other handlers use all the time between two ticks, the second
one can still play an old row.

**What does it cost in memory?** The handlers are in the player, and the
rows are written into them.

| Bytes for short loops | Plain core | Lookup core |
|---|---:|---:|
| For all effects | 508 | 556 |
| Start, for each effect that starts a square or a short loop | 54 | 54 |
| Rows 2 and 3, for each effect with short loops | 56 | 56 |
| Rows 4 to 7, 8 to 11 and 12 to 15, each | 112 | 112 |

The start of a square is left out in exchange. A source that has a
handler for each row does not need a page of its transformation. For two
songs see the [measured gain](opportunities.md#short-loops).

## A remap at the frame

A start and a remap prepare the lookup in the frame, at the step of the
effect (SPEC.md 1.10.2). Init has filled pages, and a table has a byte
for each of them, by effect, fill kind and transformation (BINARIES.md
5.6). A page that is missing is copied at this point, with interrupts
enabled. The operands and the vector are written at level 7, or for a
counted source and for several columns with the timer of the effect
masked (68k/player/lookup_start.S to lookup_kinds.S).

**The cache.** The record of an effect ends with a cache for the lookup.
Init writes the three table addresses and the first fallback page in it.

| Lookup storage | Cache | Record | Deferred record | Page |
|---|---|---|---|---|
| Bytes | 28 | 56 | 100 | 256 |

- It begins with the address of the page byte in the instance, the
  transformation, the fill kind and the page byte of the reference.
- Then there are the flag that it is valid, the address of the table for
  the fill kind, the three table addresses, the page byte to write and
  the first fallback page. The last two of the 28 bytes are the kept cut
  and the running cut (SPEC.md 1.11.3).
- With deferred starts there is also a byte for the bank, before these
  fields.

The cache becomes invalid when the handler changes or a start is
scheduled. A remap from one transformation to another tests the cache
and the timer, and then only switches the page. Any other remap finds
the kind and the instance that run, and writes the cache if the source
goes to the lookup.

For a marked source of one column, a start has the instance, the page
byte of the reference and the vector as constants. For the other kinds
it reads them by index: the instance from the table of descriptors, and
the page byte from the table of page bytes.

**With one effect**, a remap and a start cost the following. A remap is
counted up to its last branch, and a start up to its return. The
selection, the fill and the copy of a page are not included.

| the row | one column | a square | a source of one row |
|---|---|---|---|
| a start at row 0 | 448 to 520 | 574 | 462 |
| a remap between two transformations | 202 to 236 | 696 to 716 | 588 |
| a remap from the identity | 1570 | 696 to 702 | 588 |
| a remap to the identity | 1286 | 476 to 496 | 440 |

The ranges are for different effects, with and without a timer reset,
for sources that repeat or play once, for the two phases of a square,
and with the cache valid or not. With bit 5 clear, a start also reads
the current row, and for one column calculates its remainder by R
(SPEC.md 1.8.4). On a stopped timer, a remap only stores the mapping.

| Running start | One column | Square |
|---|---|---|
| Keep place | 632 to 860 | 706 to 746 |

Counted sources and those of several columns cost more, since each
column has a register, a place and a loop cell.

| Source | Start at row 0 | Between transformations | From identity | To identity |
|---|---|---|---|---|
| Counted or multiple columns | 1,174 to 1,902 | 202 | 1,658 to 2,166 | 1,348 to 1,882 |

For a marked column, the next table is from the start of the effect up
to the rate. It includes the read of the table, the write of the cache
if needed, the call and the page byte.

| Start at row 0 | Identity | Page found |
|---|---|---|
| Marked column | 418 | 586 to 676 |

If the byte in the table is 0, init has not filled the page. The
transformation and the fill kind are then compared with those of the two
fallback pages. If neither has them, the page that is not in use is
filled. A remap to or from the identity moves the registers, loop cells
and places from one handler to the other.

| Remap operation | Cycles |
|---|---|
| Stopped timer | 86 to 130 |
| Select page from identity | 140 |
| Atomic page change | 8 |
| Move one column | 500 |
| Move three columns | 1,028 to 1,046 |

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

**A change of volume.** One way is to start another copy of the source,
of the same length, at the running row. The other is a remap to a page
that init has filled. The table compares them for a marked column, with
the timer running and control bits 6 and 5 clear, up to the rate. A core
with deferred starts reads the handler through the vector.

| Start point | Copy | Deferred copy | Remap | Saving vs copy |
|---|---|---|---|---|
| Effect start | 434 | 442 | - | - |
| Effect 0 source test | 466 | 474 | 254 | 212 |

From this saving, subtract what the lookup costs more for each effect
and each tick.

A page that is not in the list goes into the fallback page that is not
in use (BINARIES.md 5.6). These are the costs for a marked column. A
start is counted up to its return, and a remap up to its last branch.

| Fallback | the transformation's entries | the routines | the copy | the rest |
|---|---|---|---|---|
| a remap between two transformations | 16 | 1062 | 374 | 688 |
| the same | 32 | 1326 | 638 | 688 |
| a start at row 0 | 16 | 1368 | 374 | 994 |
| the same | 32 | 1632 | 638 | 994 |

The rest is the cost of the routines minus that of the copy at init, for
the same number of entries and the same form.

**What does the lookup cost a tune without mappings?** Its ticks run the
ordinary handlers and cost the same. The frame costs more at the paths
in this table, which is for the default build and tunes of version 9.

| a path of the frame | cycles more |
|---|---|
| the head of each effect the tune runs, a frame | 8 |
| a start at row 0 | 10 |
| a start at the running source's row, after a source that steps a place | 18 |
| a start of a counted source or of one of several columns | 12 |
| a square's start at row 0 | 72 |
| a square's start at the running source's row, after a source that steps a place | 72 |
| a square's start over a running square | 30 |
| a place's reset | 8 |
| a square's place reset | 0 |
| a counted source's place reset | 216 |
| a place's reset of a source of several columns | 362 |

The head of an effect reads mapping 0, and init directs the starts to
the identity. A start without a place reset, and a place reset, read the
vector. In the plain core, init has already put the two rows of each
square into the form in which a start writes them. This core needs the
address of the rows, because a remap reads them again. Its starts of a
square therefore make that form each time. The offset of an effect
record is a multiplication, which costs two cycles for each bit that is
set in the factor: three bits, against two in the plain player.

| Effect record | Lookup bytes | Plain bytes | Extra multiply cycles |
|---|---|---|---|
| Start offset | 56 | 20 | 2 |

The place resets of counted sources and those of several columns are one
routine, which finds the kind by index (`ymxr_widereset` in
68k/player/start.S, `ymxr_kindof` in lookup_kinds.S).

| Lookup core | Path fixtures | Dump fixtures | Mean increase | Peak increase |
|---|---|---|---|---|
| Version 9 | 3 | 11 | 0 to 35 | 0 to 76 |

## The cost of 34 columns

In DTX3 to DTX6 the period of a table is at least its number of columns
(DTX abi.md 4), so a table with more columns has longer refills. In DTX7
it is 32 rows, and with more than 32 live columns some rows refill two
(SPEC.md 3.3.3). The tunes from dumps are of version 9 and use the
identity. Version 10 adds the mapping columns (SPEC.md 3.3).

| Format | Base columns | Mapping columns | Unit | Period | Units per refill |
|---|---|---|---|---|---|
| Version 9 | 30 | - | 2 | 30 | 15 |
| Version 10 | 30 | 4 | 2 | 34 | 17 |
| Version 10 in DTX7 | 30 | 4 | 1 | 32 | 32 |

R4.5 counts the routines for starts and remaps separately, so the last
column is the one to compare with the budget. The rig makes the tunes of
the next two tables (tools.md 17.1, `-cycles -map`).

**Peak calls with and without start and remap routines, in DTX3 at unit 2
(cycles)**

| tune | the costliest call | the costliest, the starts and remaps apart |
|---|---|---|
| a fade on setR8 | 2418 | 1832 |
| a fade of setVoiceA's volume | 3734 | 1832 |
| a mapped square and its remap | 2406 | 1832 |
| a mapped source of one row and its remap | 2294 | 1832 |
| a source remapped from the identity to T, to T' and back | 3126 | 2094 |
| a remap on an idle timer and on a stopped one, each kept by a start | 2298 | 1844 |
| an 8-bit sample on setR10 through 256 entries | 3024 | 1842 |
| the coarse nibble of setToneA | 3506 | 2432 |
| the shape of setBuzzer | 3770 | 1904 |
| the volume of setNoiseA | 3552 | 1900 |
| the high byte of setEnvelope | 3586 | 2552 |
| a table of 10 entries on setR9 | 2352 | 1832 |
| setR7 through a transformation | 3016 | 2334 |
| a start through T on setToneA, the target alone to setNoiseA, a place's reset and a remap | 3552 | 1900 |
| a start through T on setVoiceA, the target alone to setBuzzer, a place's reset and a remap | 3766 | 1900 |
| a counted source on setR7 remapped from the identity after the target alone | 3318 | 2654 |
| starts through a new mapping with placeReset clear while a source ticks | 2676 | 1832 |
| a remap and a retune with timerReset on a running timer | 2352 | 1832 |
| a remap and a retune with timerReset on a stopped timer, kept by a start | 2360 | 1854 |
| a place's reset on a mapped square, loop and counted source, three effects | 5362 | 3086 |
| one transformation through the mirror and through the plain fill | 2708 | 1868 |
| a transformation of 32 entries through the mirror and through the plain fill | 2708 | 1868 |
| squares and a loop started through a new mapping with placeReset clear | 2406 | 1832 |
| starts with placeReset clear while a source of several columns runs | 3734 | 1832 |
| remaps on Timers C and D, which share a control register, each idle while the other runs | 2894 | 1990 |
| a remap and a retune with timerReset on a running square | 2406 | 1832 |
| a stop row with the mapping column set, then a start with it unset | 2352 | 1844 |
| a remap in the row that sets the target to setNoiseA | 3534 | 1882 |
| a marked source on setEnvelope through T, a remap, a place's reset and a remap from the identity | 3482 | 2512 |
| counted sources of two columns on setToneA and setNoiseA through T, a remap, a place's reset and a remap from the identity | 6022 | 3728 |
| sources that play once on seven lookup kinds and loop on five, two effects | 6202 | 2440 |
| sources that play once on seven lookup kinds, one effect | 3674 | 1900 |
| four sources through 256 entries remapped in one row | 8474 | 3746 |

| Mapped calls | Tunes | Whole calls over budget | Starts at peak | Remapped | Remap cycles |
|---|---|---|---|---|---|
| Made by the rig | 33 | 1 | 4 | 4 | 2,868 |

Only one tune is over the budget with these routines included, in its
first row, which starts several mapped sources. In the call with the
peak these are counted sources.

</details>

<details>
<summary>Counted ticks, sync and absolute addressing</summary>

## A counted tick of two columns

`setEnvelope` uses all eight bits of R11 and R12 (SPEC.md 2.1.3), so bit
7 is not free to mark the last row. A *counted* handler compares the
place of the first column with the last row instead.

For the highest effect of a tune, a tick that writes a row is 16 cycles
shorter than in this table ([A tick](#a-tick)). The last two columns are
with absolute addresses.

| tick | marked | counted | marked, absolute | counted, absolute |
|---|---|---|---|---|
| a row written, the places stepped | 152 | 172 | 176 | 196 |
| the end, the places to row `RR` | 138 | 158 | 162 | 182 |
| the end, the timer stopped | 144 | 164 | 152 | 172 |

| Extra cycles | Write | Loop |
|---|---|---|
| Counted handler | 20 | 20 |

What does the marker do to the sound? In a marked source, bit 7 of R12
is set in the last row, which makes the envelope period there much too
long. A counted handler writes the right period. For example, these are
the last periods of `envelope` in the kit:

| Envelope period | Marker bit | Penultimate | Last marked | Last unmarked |
|---|---|---|---|---|
| First source | 32,768 | 800 | 33,696 | 928 |

For each width, of one, two or three columns, there are four counted
handlers, so twelve in total. The first two sizes in this table are of a
handler of two columns.

| Build (bytes) | Counted | Marked | Player | All counted instances |
|---|---|---|---|---|
| PC-relative | 110 | 102 | 15,766 | 1,288 |
| Absolute | 118 | 110 | 15,464 | 1,384 |

## A tick of a target of a sync

For targets 25 to 27 (`syncToneA` to `syncToneC`), the handler is the
counted one for two columns, with five writes of constants added
(SPEC.md 1.12.3, LINKER.md). Before write 1, it copies the fine and the
coarse byte of the row into writes 4 and 5, without a register. Between
writes 2 and 3 there are 15 *pads* that make the time of the sync
length. A pad is four `tst.l` instructions on RAM, which are 64 cycles
in 16 bytes, or two steps of the tone generator.

With copy from frame, the constants are written when the row becomes
current (SPEC.md 4.4.1, 5.1). A tick then only does writes 1 to 5 and
the end of interrupt.

The table is for sync lengths 1, 8 and 16, with the tunes of the kit and
the default player. Each step of the length is 64 cycles.

| tick | 1 | 8 | 16 |
|---|---|---|---|
| a row written, the places stepped | 332 | 780 | 1,292 |
| the end, the places to row `RR` | 318 | 766 | 1,278 |
| copy from frame | 192 | 640 | 1,152 |

Release 0.24.2 had four writes, and n steps of 32 cycles at period 0. At
lengths 1, 8 and 16, a tick that writes a row cost 312, 536 and 792
cycles, and copy from frame 172, 396 and 652.

Release 0.21.0 saved three registers and read the row through a0. A tick
that writes a row cost 394, 618 and 874 cycles, and one at the end of a
pass, which includes copy from frame, 380, 604 and 860.

## A sync at a start

A start that begins with a full period of the timer also syncs at once
(SPEC.md 4.3 step 7). `ymxr_ssel` in `sync.S` does this. If the timer
already counts, or another handler runs, it leaves the write of the
select to its caller. Otherwise it applies the place reset, reads the
columns of the voice and the sync length, and then writes the select at
level 7. Write 1 comes after the select in about the time that it comes
after a timeout in a tick, plus the colour change of the raster monitor,
if any. For copy from frame that time is 60 cycles shorter, because its
tick does not read a row. In a tune without a sync, the two instructions
of the select are as before.

The table has starts of the kit on Timer A or B, at sync lengths 1, 8
and 16, from the `bsr.w` to the return. Each figure is the lowest of all
cores. On the ST the bus rounds each access up to a multiple of 4
cycles.

| the start | 1 | 8 | 16 |
|---|---|---|---|
| a source's rows | 1,146 | 1,594 | 2,106 |
| copy from frame | 1,082 | 1,530 | 2,042 |

| Start overhead | Select to write 1, rows (ST) | Select to write 1, copy (ST) | Voice read | Timer C | Timer D | Reset | Reset with lookup |
|---|---|---|---|---|---|---|---|
| Cycles | 168 | 108 | 132 to 160 | 50 | 40 | 732 | 1,016 |

| Caller sets select | Other handler | Counting timer |
|---|---|---|
| Cycles | 170 | 208 |

R4.5 counts three routines of a sync separately: `ymxr_syncwide`, the
start on a sync target, `ymxr_ssel`, the sync at a start, and
`ymxr_sfirst`, which writes the sync length and the frame values for the
next tick. The first call of `square-sync` is its longest. The row sets
every register and starts an effect that syncs at once. The table has
the tunes with a sync that have a call over the budget. As R4.5 counts
it, each of these calls is within the budget.

| tune | the costliest call | as R4.5 counts it |
|---|---|---|
| sync-starts | 7,986 | 3,334 |
| sync-copies | 8,940 | 5,684 |
| sync-start-copies | 11,302 | 5,900 |
| sync-heads | 8,560 | 4,330 |
| sync-targets | 8,474 | 4,262 |
| square-sync, DTX3 | 8,942 | 5,526 |

## A tick through an absolute address

A PC-relative read reaches a source within a signed word of the player.
For sources farther away, build with `YMXR_PCREL=0`, which uses absolute
addresses (`68k/player/switches.S`, BINARIES.md 5.5). An absolute read
costs 24 cycles instead of 20. The step to the next row costs 28 with
`addq.l`, instead of 20 with `addq.w`, and so does the move of the loop
cell. Squares and loops of one row do not read a row in either build.

| tick | highest effect | other effects | lean |
|---|---|---|---|
| a row written, the place stepped | 92 | 108 | 76 |
| the marker, the place to row `RR` | 94 | 94 | 78 |
| the marker, the timer stopped | 112 | 112 | 96 |
| a square's two rows, no place stepped | 56 | 72 | 40 |
| a source of one row, no place stepped | 40 | 56 | 24 |

For each column, PC-relative addresses save 12 cycles on a step or a
loop, also in counted handlers, and 4 on a stop. For a digidrum of one
column at 6,000 ticks a second that is 1,440 cycles a frame, and two or
three times that with two or three columns. The estimate in the bar is
for PC-relative addresses. With absolute ones, add 12 cycles for each
column.

With absolute addresses a start of a source of one column is shorter by
up to eight instructions at level 7, which calculate displacements. It
therefore delays a tick less.

If a source is beyond the reach of 32,767 bytes, init of the PC-relative
player returns -1 (BINARIES.md 1.5). The rows are closer to the player
if the DTX1 tables, or the subtunes, are placed before the images. A
PC-relative place is one word, but the frame code needs instructions for
the displacements and for the check of the reach.

| PC-relative vs absolute | Handler saving per timer | Extra frame code per timer | Extra shared code |
|---|---|---|---|
| Bytes | 48 | 28 | 382 |

Both builds write the same. Over 900 frames of Turrican - world 4-3 from
the first write, all 12,354 writes were the same, in the order of each
register. So were those of the two cores of 0.4.22. With absolute
addresses the median write came 1,184 cycles earlier after the VBL
(`ym/writes.py`).

To repeat these measurements, use the options of the rig: `-cycles`,
with or without `-abs`, for the cycles of the instructions, `-clock` for
the clock, `-cost` for the comparison with YMX, and `-hatari` for
cycle-exact playback with the MFP.

</details>

<details>
<summary>ST tick costs, extra cycles, CPU limits and waits</summary>

## The cycles of a tick on the ST

Use these figures for the load of the CPU. They include the 64 cycles
for the entry and the `rte`, the waits for the bus and the
acknowledgement of the interrupt. They were measured in cycle-exact
Hatari at 8 MHz, with ticks of one kind that came as fast as the CPU
could run them. The time of a tick is that between two writes by the
same instruction.

![Without a sync target a tick costs 104 to 332 cycles, and each column after the first adds 64.](performance/ticks.svg)

**All ST tick costs, including sync targets (cycles)**

| a tick of | highest effect | other effects | lean |
|---|---|---|---|
| a source of one row | 124 | 140 | 104 |
| a square | 140 | 156 | 120 |
| one column | 168 | 184 | 148 |
| two columns | 232 | 248 | 212 |
| three columns | 296 | 312 | 276 |
| one column, counted or under a cut | 188 | 204 | 168 |
| two columns, counted or under a cut | 252 | 268 | 232 |
| three columns, counted or under a cut | 316 | 332 | 296 |
| copy from frame, one column | 192 | 192 | 172 |
| copy from frame, two columns | 256 | 256 | 236 |
| copy from frame, three columns | 320 | 320 | 300 |
| copy from frame, one column, faster handler | 124 | 140 | 104 |
| copy from frame, two columns, faster handler | 152 | 168 | 132 |
| copy from frame, three columns, faster handler | 180 | 196 | 160 |
| a target of a sync | 424 | 440 | 404 |
| copy from frame on a target of a sync | 300 | 300 | 280 |
| a pitch source, no register written | 112 | 112 | 92 |
| a pitch source, one register | 140 | 140 | 120 |
| a pitch source, two registers | 168 | 168 | 148 |
| a pitch source, three registers | 196 | 196 | 176 |

If the next interrupt comes before the return, the figure still includes
the 20 cycles of the `rte`. Copy from frame runs the counted handler for
at most four frames after a row that changes an effect. After them it
runs the [faster one](#copy-from-frame), except through a transformation
and for the targets listed there. The figures for a sync have a length
of 1. Add the following where they apply:

| a tick with | cycles more |
|---|---|
| a step of the sync length past the first | 64 |
| a transformation | 24 |
| the write of 15 before a tone period | 28 |
| the raster monitor | 40 |
| the raster monitor, copy from frame on the faster handler | 52 |
| the raster monitor, a pitch source | 68 |
| the raster monitor, a pitch source below the highest effect | 84 |
| a column read through an absolute address | 12 |

The write of 15 (SPEC.md 5.1.3) and the ticks of a [pitch
source](#a-pitch-source) were not measured in Hatari. Their cycles are
from the model of the ST in the rig (`-waits`), which has the figures of
the first table for ticks of one and of three columns.

In a buffered core with deferred starts, the last tick of a pass is
longer. These cycles are added, for an effect that does not count its
passes and for one that does. An effect counts its passes if a row
defers a start on it.

| the last tick of a pass | highest effect | highest, counted | other effects | others, counted |
|---|---|---|---|---|
| a source of several rows | 24 | 40 | 24 | 48 |
| a source of one row | 32 | 48 | 24 | 40 |
| row 1 of a square | 0 | 20 | 0 | 20 |
| copy from frame, faster handler | 12 | 20 | 12 | 20 |

Sources of one row and squares cost the same through a transformation.
Sources of one row, squares, and copy from frame on a sync cost the same
with absolute addresses. For the two columns of the default player see [A
tick](#a-tick).

**What happens at 100%?** Play cannot finish any more. With two timers
the ticks also interrupt each other before they return, and the
supervisor stack grows until it overflows. With one timer the stack stays
level, because no tick of the highest effect lowers the interrupt level.
These limits are from Hatari, with the default player from the VBL.

| ticks | a second | of the CPU | the stack |
|---|---|---|---|
| two columns, one timer | 38,400 | 111% | level |
| two columns, one timer | 34,133 | 99% | level |
| two columns, two timers | 34,133 | 102% | grows each frame |
| two columns, two timers | 33,211 | 99% | level |
| one column, two timers | 47,262 | 104% | grows each frame |
| one column, two timers | 45,511 | 100% | level |

The tools print a warning if the ticks leave less time for play than the
[budget of R4.5](#frame-procedure) (tools.md 12.6).

## The longest wait of a tick

A tick waits while the player changes a timer or a handler with the
interrupts blocked, and while another tick writes. If its timer runs out
again before the tick is served, a tick is lost, also at a low load of
the CPU. The period of a timer must therefore be longer than the longest
wait. A wait of N cycles allows 8,021,247 / N ticks a second. At 8,000 a
second the period is 1,003 cycles.

The table has the longest waits in cycles of the ST, in tunes with one
of these operations in each row. The sources of three columns are for
`setVoice` and have several coarse values, so their ticks first write 15
(SPEC.md 5.1.3). Waits above 1,003 cycles are in bold. In the plain
player a wait can be longer on the timer of the operation itself than on
another timer. In the buffered player it is the same on all timers. Only
for a recut of a pitch source it is shorter on another timer, 196 cycles
as in the plain player.

| a tick waits for | plain, the same timer | plain, another timer | buffered |
|---|---:|---:|---:|
| a tick of one column | - | 172 | 196 |
| a tick of three columns | - | 328 | 352 |
| a start of one column | 181 | 184 | 144 |
| a start of three columns | 994 | 300 | 440 |
| a start of one column without a place reset | 314 | 316 | 288 |
| a start of three columns without a place reset | **1,256** | 328 | 596 |
| a mapped start of three columns under a cut, without a place reset | **1,773** | 372 | 980 |
| a start of copy from frame, three columns | 840 | 320 | 428 |
| a recut of one column | 342 | 348 | 216 |
| a recut of three columns | 768 | 348 | 456 |
| a deferred start of one column | 335 | 336 | 420 |
| a deferred start of three columns | 333 | 448 | 664 |
| a deferred mapped start of three columns | 335 | 472 | 944 |
| the same, with the switch at a play call | - | - | **1,376** |
| a recut of three columns beside a pending start | **3,735** | 520 | 760 |
| a recut of three columns beside a pending mapped start | **4,383** | 520 | 940 |
| a tick of a pitch source | - | 168 | 168 |
| a start of a pitch source | 86 | 168 | 168 |
| a new note of a pitch source | 94 | 168 | 168 |
| a new note of a pitch source, the fine bytes alone | 94 | 168 | 168 |
| a recut of a pitch source | 524 | 196 | 554 |
| a deferred start of a pitch source | 144 | 304 | 324 |
| a deferred start of the pitch source that runs | 141 | 304 | 324 |
| a sync of length 1 | - | 184 | 184 |
| a sync of length 16 | - | **1,144** | **1,144** |
| a start on a sync target, length 1 | - | 420 | 520 |
| a start on a sync target, length 16 | - | **1,380** | **1,360** |
| a tick of a sync target, length 1 | - | 428 | 452 |
| a tick of a sync target, length 16 | - | **1,388** | **1,412** |

The figures are for the complete core with the lookup and deferred
starts. A core that a tool links for a tune has the same waits or
shorter ones. On another timer the ticks are those of a digidrum on
Timer A, with the operation on Timers B, C and D. Play is called at
interrupt level 5 or lower (BINARIES.md 5.2).

**What makes a wait shorter?**

- A shorter sync. Each step of the sync length is 64 cycles. A digidrum
  at 8,000 ticks a second has no lost ticks up to length 13, and beside
  the ticks of a sync target up to length 9.
- The buffered player, for an effect with several columns on a fast
  timer.
- Timer A for the fastest effect. The MFP serves the timers in the order
  A, B, C, D, so a tick of Timer D also waits for the ticks of the other
  three that are due.

**How often does a switch come at a play call?** In the buffered player,
play makes a deferred start itself if the pass before it ends within G
of the call ([events near a frame
boundary](buffered.md#events-near-a-frame-boundary)). With the G of a
program, 102 MFP cycles, that is one pass in 240 at 50 Hz, if the passes
end at random times in the frame. If a pass is exactly as long as a
frame, it can be every pass. A row that arms a start also makes it
itself if that tick has come earlier in the same play call.

</details>

<details>
<summary>Deferred starts and cuts</summary>

## A deferred start

A tune with bit 4 of its effects byte set needs a player with
`YMXR_DEFER=1` (SPEC.md 4.8, BINARIES.md 2.1). In another player init
returns -1. Each handler has a stub after it, which only the tick that
makes the switch runs. The five ordinary paths of a handler cost the
same as before.

A deferred start has three parts. The table after them has the cycles
with PC-relative addresses, from the start of the path at the end of a
source.

**Arming.** If the timer runs, the frame prepares the handler in the
bank that is not in use, and writes the rate into the installer. It then
places the hook: the first word of the path for the last row becomes a
`bra.s` to the stub, or a `nop` if the stub is directly after it.

**The last tick** of the old source runs the stub, which calls the
installer. The installer restores the word, stops the timer if there is
a timer reset, and writes the count and the vector. It reads the data
register directly before it writes the select (SPEC.md 1.9).

**A stop while a start is pending** restores the word and cancels the
start. Otherwise the start would be installed in the next subtune.

| the tick that reads the last row | cycles |
|---|---|
| No pending start, repeat at row `RR` | 56 |
| No pending start, stop the timer | 82 |
| the switch on Timer A or B | 154 |
| the same, with `timerReset` | 184 |
| the switch on Timer C or D, whose control register is shared | 194 |
| the same, with `timerReset` | 224 |

Timers C and D share a control register. The installer reads it, masks
it and writes it back, which costs 40 cycles more. A tick of the other
timer cannot come between the read and the write, because the installer
runs before the tick lowers its level.

The figures above include the 20 cycles of the `rte`. The whole tick,
without entry and `rte`, costs 26 cycles more if a loop of one column
ends, and 4 more if a square ends:

| The whole tick with the switch | A loop ends | A square ends |
|---|---:|---:|
| Timer A or B | 180 | 158 |
| Timer A or B, with `timerReset` | 210 | 188 |
| Timer C or D | 220 | 198 |
| Timer C or D, with `timerReset` | 250 | 228 |

In a square with an armed start, only the handler of row 1 has the hook.
Its tick runs the installer, and the tick of row 0 costs the same as
before.

**What does it cost in the frame?** In a tune with bit 4 clear, the
branches stay as they are. A place reset tests the record of the effect
again at level 7, and squares and sources of several columns start
through routines that also arm a deferred start. With bit 4 set, a
start, a stop and a timer reset test whether a start is pending. The
table has the cycles that the core with deferred starts adds for one
effect, against the core without them, if no start is pending. Its
starts have `timerReset`:

| Extra cycles in the frame | Bit 4 clear | Bit 4 set |
|---|---:|---:|
| A start of one column at row 0 | 0 | 108 |
| A start of one column with bit 5 clear | 8 | 116 |
| A start of a square | 62 | 170 |
| A start of a square over a square | 20 | 128 |
| A start of several columns | 62 | 170 |
| A place reset, one column | 68 | 100 |
| A place reset, a square | 130 | 162 |
| A place reset, several columns | 58 | 90 |
| A row with `timerReset`, without a start | 0 | 68 |
| A stop | 0 | 32 |

With bit 4 set, a start without `timerReset` costs 36 cycles less than
in the table, or 68 less if its row does not set the control either. A
place reset with `timerReset` costs 36 more.

All eleven tunes played the same as in the version 7 player without
deferred starts. Compare these figures with the [ordinary
calls](#the-play-call) in DTX3 at unit 2:

| Deferred build | Mean call | Peak call |
|---|---|---|
| Synergy Credits | 1,817 | 4,696 |

After a source that steps a place, a start with bit 5 clear costs 32
cycles more in both builds, to compare the row with R.

The player with deferred starts is larger by the second bank, the
installers, the stubs of the handlers, and the code that restores the
word at a stop.

These are the sizes of the player alone. The cores of `ymxr-sndh` also
have the entries of an SNDH file, and their sizes are in
[LINKER.md](LINKER.md#figures).

| Player bytes | PC-relative | Absolute |
|---|---|---|
| Plain | 15,766 | 15,464 |
| Deferred | 21,062 | 20,940 |
| Lookup | 40,290 | 40,314 |
| Lookup and deferred | 54,866 | 56,670 |

| PC-relative handler bytes | With stub | Without stub |
|---|---|---|
| Wide | 114 | 110 |
| Marked pair | 106 | 102 |

## A cut

The cuts of version 11 need a player with `YMXR_MAP=1` (SPEC.md 1.11,
BINARIES.md 2.1). Under cuts 1 to 127 a source runs a counted handler.
Cut 0 is the whole table, and a start under it uses the same handler as
in version 10 (68k/player/cut.S). These figures are without deferred
starts.

| tick | a marked source under cut 0 | under a cut |
|---|---|---|
| one column, a row written | 96 | 116 |
| one column, the end of a pass, the place to its loop row | 82 | 102 |
| one column, the end of a pass, the timer stopped | 108 | 128 |
| two columns, a row written | 152 | 172 |
| two columns, the end of a pass, the places to its loop row | 138 | 158 |
| three columns, a row written | 208 | 228 |
| three columns, the end of a pass, the places to its loop row | 194 | 214 |

The comparison of the place with the last row costs the same for one,
two and three columns, and for every number of effects. A counted source
runs the same handler under cut 0. A square that is cut to one row
changes to the counted handler, and stays there also after a recut to
both rows. A square in its ordinary handler that is recut to both rows,
and a source of one row, stay in the handler that they have.

| Tick cost | Write | Pass end |
|---|---|---|
| Comparison overhead | 20 | 20 |
| Square after one-row cut | 116 | 102 |
| Mapping overhead | 24 | 24 |
| Mapped column | 140 | 126 |

A start or a recut in `68k/player/cut.S` reads the rows of the cut and
the loop row of the source. It then sets the place and the loop cell of
each column, the loop word, and the place of the last row.

- Starts through the identity use `ymxr_kone`, and recuts of one column
  through the identity the first path of `ymxr_recut`. With several
  columns the registers must be set too, at the offsets in the
  descriptor.
- A recut of a source that already runs a counted handler leaves the
  registers, the page byte and the vector as they are.
- All other starts use the general path, which first reads the shape and
  the kind. So do recuts that move a mapped source, or one of several
  columns, to a counted handler.

A start is counted from the first instruction of the effect in the frame
code, and a recut from the branch on the set bit of the source column.
Both are counted up to the rate.

| the source | a start under a cut | a recut on the counted handler |
|---|---|---|
| one column | 900 to 976 | 1062 to 1144 |
| two columns | 1706 to 1740 | 1806 to 1840 |
| three columns | 1962 | 1950 to 1976 |
| one column, through a transformation | 2296 to 2362 | 1530 to 1556 |

The ranges are for different effects, shapes and cuts. These starts
begin at row F. A start without a place reset also reads the running
row, and calculates its remainder by R:

| Operation | One column | Two columns | Three columns |
|---|---|---|---|
| Start with place kept | 1,286 to 1,306 | 2,070 | - |
| Recut to counted, identity | 1,080 to 1,158 | 2,074 | 2,322 |

With several columns, these figures are for marked sources. A square
with a mapping uses the general path.

| Other operations | Cycles |
|---|---|
| Mapped square to counted | 3,048 |
| Keep square handler | 426 |
| Keep one-row handler | 314 |
| Stopped timer | 116 |
| Marked column at row 0 under cut 0 | 486 |

If the source stays in its handler, a recut only stores the new cut. If
the timer is stopped, the cut is stored for the next start.

R4.5 counts the routines for starts and recuts separately. The last
column is the one to compare with the budget.

**Peak calls with cuts, in DTX3 at unit 2 (cycles)**

| tune | the costliest call | as R4.5 counts it |
|---|---|---|
| place resets for a cut starting after row 0 that excludes the repeat row, after a recut to the whole table and for a one-row source under cut 0 | 4040 | 2556 |
| starts at the running row, inside a cut and outside it | 2878 | 2152 |
| a source that plays once under a cut, started again by a select | 2566 | 1866 |
| a square, one row and a counted source under a cut, recut to the whole table | 4960 | 3448 |
| a recut on a stopped timer, read by the start after it | 2608 | 1866 |
| starts under the whole table after a cut, each place reset after, and recuts of a loop and a square started under it | 5944 | 4432 |
| sources of two and three columns under a cut and under the whole table, recut, and a place's reset | 10202 | 5238 |
| starts through a transformation under a cut, remaps under it, and recuts, beside a timer that maps a source under the whole table | 10066 | 4096 |
| a recut and a remap in one row | 5494 | 2664 |
| recuts on the timers that share a control register | 4122 | 2638 |
| a recut that lengthens a followed source, then a recut past the first halt | 2566 | 1866 |
| a recut that shortens a followed source, then a recut and a select after its halt | 2566 | 1866 |
| recuts to cut 0 of one, two and three columns, with more cuts than rows | 3888 | 2126 |
| recuts to cut 0 through a transformation, after a remap to the identity and of a source that plays once | 4836 | 2492 |

| Cut sample | Tunes | Whole calls over budget | Starts each | Mapped in one | Cuts in the same one | Wide cuts in the other |
|---|---|---|---|---|---|---|
| First rows | 14 | 2 | 4 | 4 | 2 | 4 |

As R4.5 counts them, all calls fit. A wide cut is one of a source with
two or three columns.

**How much larger is the player?** These are the sizes of the player
with every feature. The linker includes a feature only if the tune uses
it (LINKER.md).

| Lookup core (bytes) | Without deferred starts | With deferred starts |
|---|---|---|
| PC-relative in 0.15.0 | 21,966 | 35,908 |
| Absolute in 0.15.0 | 23,256 | 37,954 |
| PC-relative growth | 18,324 | 18,958 |
| Cuts | 3,558 | 4,122 |
| Copy from frame | 2,868 | 2,986 |
| Sync and handlers | 5,696 | 5,922 |
| Claim list | 1,464 | 1,552 |
| Pitch sources | 4,894 | 6,242 |

| Cut code | Routines | Frame code per effect |
|---|---|---|
| Without deferred starts | 3,022 | 134 |

</details>

<details>
<summary>Copy from frame and timer claims</summary>

## Copy from frame

Copy from frame, in version 12, needs a player with `YMXR_MAP=1`
(SPEC.md 3.1.7, BINARIES.md 2.1). It is a counted source of one row, so
each tick is the end of a pass. With a transformation it uses the
lookup.

Through the identity there is a faster handler, which has the frame
value in its instructions. It cannot be used for sync targets, nor for
R0 to R5 in a tune with a sync. For those, `copysync` only writes the
frame values (SPEC.md 4.4.1).

Only a tune with copy from frame runs the code of the block `copy`, in
the frame, the starts and the effects (LINKER.md). The register steps
mask each value to the width of its register. They write it to the chip
only if copy from frame does not run on that register, which is a bit in
the *copy mask*.

These are the ticks of tunes that the rig makes, on the core with the
lookup.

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

Through the identity, a source begins on the counted handler, until the
frame writes the vector of the faster one (copy.S, `ymxr_cxon`). From
then on a tick is one `move.l` for each column. The ticks on the counted
handler, and those of one mapped column, cost the same as the [end of a
pass under a cut](#a-cut).

In the frame, `CPUT` (columns.S) stores the frame values and writes them
into the instructions of the ticks. The first row of the table is the
extra cost of the register steps, compared with the same rows without
copy from frame and without ticks.

| Frame operation | Cycles |
|---|---|
| Extra register work | 74 to 442 |
| Test handler and set vector | 36 to 1,892 |
| Mark row and restore vector | 70 to 144 |

Before the writes, the frame needs the copy mask. After a row that sets
a column of an effect, or that has an entry of the claim list, it reads
the records of the effects again. It also does so in every frame from
the arming of a deferred start until that start is settled. In other
frames it uses the mask as it is, and in a build with deferred starts it
tests whether a start is pending.

| Frame mask | Ordinary | Deferred |
|---|---|---|
| Read records | 634 to 1,634 | 844 to 1,434 |
| Reuse mask | 62 | 142 |

**What does a start that waits add?** The tick that makes a deferred
start can come inside the play call. If the timer copies a register
before or after that start, the frame therefore tests just before it
writes the register whether the start has been made (SPEC.md 4.4). The
table has the cycles of these tests in a play call that arms the start.
The ticks cost the same as before.

| A row that arms a start and sets | plain | buffered |
|---|---:|---:|
| one of these registers | 328 to 340 | 360 |
| three of these registers | 652 to 792 | 568 |

When does an effect get the faster handler? A read of the records marks
all four effects for a test. Each later frame without such a read tests
one of them, from effect 3 on (`ymxr_cxon`), so the frame with the start
does not cost more. Before a row changes such an effect, a stub writes
the vector of the counted handler back (`ymxr_csome`, called with a
`bsr.w` at the head of the effect).

This is the cost of a start for targets of one to three registers, from
the start of the effect up to the rate.

| columns | the player as it is | with the deferred start in |
|---|---|---|
| one | 788 to 868 | 954 to 1012 |
| two | 1110 to 1150 | 1336 to 1354 |
| three | 1366 | 1532 |

| Mapped start | Ordinary | Deferred |
|---|---|---|
| One column | 1,328 | 1,452 to 1,722 |

R4.5 does not count `ymxr_copystart`, the start through the identity,
`ymxr_copylook`, that through a transformation, and the tests beside a
start that waits. These calls are in DTX3 at unit 2.

| tune | the costliest call | as R4.5 counts it |
|---|---|---|
| copy from frame on a register of each kind of handler | 9488 | 6188 |
| copy from frame on targets of two and three registers | 9970 | 6288 |
| copy from frame replaced and replacing, at the frame and deferred, and recut | 8264 | 6222 |
| copy from frame beside a mapped source, its timer remapped to mapping 0 | 4834 | 3662 |
| copy from frame through transformations, remapped, deferred and beside a mapped source | 10936 | 6584 |
| copy from frame on a register that another timer copied before | 6132 | 4370 |

| Copy sample | Tunes | Deferred | Whole calls over budget | Effects at start |
|---|---|---|---|---|
| First rows | 6 | 2 | 4 | 3 or 4 |

## The claim list

The claim list of version 16 has an entry for each claim and restore,
with its row and effect, in the order of the rows (SPEC.md 3.6). The
player performs the entries of a row after its last write. The cycles
were counted on seven tunes of the kit, bound with `-lazy -restore2`,
with all four timers, with and without the lookup (tools.md 17.1).

At the end of a call, the player compares the row with that of the next
entry. It does not do so if the list is empty, nor after the last entry
if all entries are before RR. With an empty list only the branch over
the comparison is left, and a plain core runs that only for a tune that
plays once. If all lists of a set are empty, the linker leaves out the
branch as well (LINKER.md).

These costs include the comparison, but not the entries and the writes
of the masks.

| Call path | Cycles |
|---|---|
| Skip comparison | 10 |
| Later row | 44 |
| Entries then later row | 498 |
| Entries then loop | 458 |
| Entries then skip | 442 |
| Each additional entry | 176 |

What a restore costs depends on the enable and mask bits that were
saved. These figures are with a count of 0 from the host. In a core with
deferred starts, a restore also tests whether a start is pending. A core
with the lookup also writes the masks that the syncs of copy from frame
read.

| Entry | Cycles | Level 7 cycles |
|---|---|---|
| Claim | 310 | 180 |
| Claim with saved handler | 304 | 180 |
| Restore | 364 or 380 | 334 or 350 |
| Deferred restore surcharge | 22 | 0 |

| Mask writes | Low | High |
|---|---|---|
| Default | 356 | 372 |
| Lookup | 516 | 540 |

All ticks wait while the player is at level 7 ([the longest wait of a
tick](#the-longest-wait-of-a-tick)).

In release 0.26.0, a player with `-lazy` read the next row in every call
until all timers were claimed. That cost 100 cycles, plus 26 to 106 for
each effect (lazy.md). With a claim list, only the comparison of the row
is left until the next claim.

</details>

<details>
<summary>Pitch sources</summary>

## A pitch source

A pitch source has a level in each row. The note and the detune of its
timer select a period for each level (SPEC.md 1.14). It needs a player
with `YMXR_MAP=1`. A tune without pitch sources runs the same code as on
a player without that feature, and its ticks and play calls cost the
same.

Init makes a tick handler for each row (BINARIES.md 1.6). The period of
the row is in its instructions, and a tick leaves out each register that
keeps its value (SPEC.md 5.1.4). For a tone that is up to two registers,
and for the buzzer one to three, because each tick writes the shape.
These cycles are without the entry and the `rte`:

| Registers written | Normal | Lean |
|---|---|---|
| none | 32 | 16 |
| one | 56 | 40 |
| two | 80 | 64 |
| three | 104 | 88 |

The handlers keep the interrupt level, so an effect costs the same as
the highest one. With callbacks a tick is 12 cycles longer on the
highest effect, and 28 on the others. The [cycles on the
ST](#the-cycles-of-a-tick-on-the-st) include the entry and the waits for
the bus.

**What does a note cost?** At a start, and at another note or detune, the
frame calculates the period of each level and writes it into the handlers.
These are the cycles above those of a row that sets no column. A start
includes the reset of the timer and of the place, and its count. With a
coarse bit of 0 the frame only writes the low bytes. The high bytes are
the same as before.

| Source | Start | Another note or detune | The same with a coarse bit of 0 | Init |
|---|---|---|---|---|
| 8 rows, 8 levels | 1,538 to 1,768 | 1,106 to 1,336 | 490 | 40,160 to 40,780 |
| 16 rows, 8 levels | 1,710 to 1,992 | 1,278 to 1,560 | 614 | 67,250 to 68,774 |
| 32 rows, 16 levels | 2,318 to 2,752 | 2,152 to 2,320 | 966 | 192,376 |
| 64 rows, 16 levels | 3,106 to 3,708 | 2,978 to 3,276 | 1,354 | 376,590 |
| 64 rows, 16 levels, in steps of 5 | 3,286 to 4,580 | 3,224 to 4,148 | 1,354 | 382,056 |

From one row to the next the level changes by 1, and in the last source
by 5. The sources play with two detunes, whose levels are 1 and 16
entries apart, on a scale with 128 entries in an octave. The more
handlers change their high byte, the more cycles a start and a new note
cost. The limit for the play call does not include these cycles
([R4.5](requirements.md)).

**What does a pitch source cost at init?** The time in the last column,
once for each effect that plays it, and that of the scales. A source of 64
rows and 16 levels needs 47 ms at 8 MHz.

**What does a cut cost?** A tick under a cut writes the same registers as
in the whole source, for the same number of cycles. The first tick after
another cut costs 104 cycles, as one that writes three registers. On an
effect on which a cut of the source or a deferred start comes at any time
in the tune, a start and a new note cost more:

| Source, under a cut | Start | Another note or detune | The same with a coarse bit of 0 | Another cut | Init |
|---|---|---|---|---|---|
| 8 rows, 8 levels | 2,296 to 2,930 | 2,050 to 2,356 | 780 to 782 | 2,890 to 3,198 | 43,368 to 43,740 |
| 16 rows, 8 levels | 2,468 to 3,170 | 2,222 to 2,596 | 904 to 906 | 3,062 to 3,348 | 70,458 to 71,734 |
| 32 rows, 16 levels | 3,076 to 3,870 | 3,096 to 3,338 | 1,256 | 3,670 to 3,970 | 195,584 |
| 64 rows, 16 levels | 3,864 to 4,740 | 3,922 to 4,220 | 1,644 | 4,458 to 4,882 | 379,798 |
| 64 rows, 16 levels, in steps of 5 | 4,044 to 5,732 | 4,168 to 5,146 | 1,644 | 4,638 to 5,008 | 385,264 |

These cycles are for a player without deferred starts. With deferred
starts in the player each of them is 92 to 172 cycles more, except init.
The other effects of the tune cost what they do without a cut.

**What does a deferred start cost?** The frame of its row fills the
handlers, as for an immediate start. It also prepares the switch, and
replaces a start that still waits. This table is for a player with
deferred starts:

| Source, with a deferred start | Immediate start | Deferred start after another pitch source | After a source of volumes | After the same source | Init | Init with a third chain |
|---|---|---|---|---|---|---|
| 8 rows, 8 levels | 2,474 to 3,430 | 4,782 to 5,728 | 5,420 to 5,558 | 5,524 to 5,682 | 44,630 to 44,878 | 51,118 to 51,550 |
| 16 rows, 8 levels | 2,646 to 3,590 | 4,954 to 5,888 | 5,584 to 5,710 | 5,724 to 5,878 | 71,720 to 72,872 | 82,316 to 84,184 |
| 32 rows, 16 levels | 3,554 to 4,302 | 5,828 to 6,550 | 6,372 | 6,540 to 6,598 | 196,846 | 215,826 |
| 64 rows, 16 levels | 4,412 to 5,192 | 6,654 to 7,440 | 7,262 | 7,424 to 7,496 | 381,060 | 416,836 |
| 64 rows, 16 levels, in steps of 5 | 4,724 to 5,768 | 7,032 to 8,148 | 7,706 to 7,978 | 7,670 to 8,104 | 386,526 | 422,610 |

A source has a third chain of handlers if a deferred start of it can come
while it runs (BINARIES.md 1.6).

| Other cycles of a pitch source | Cycles |
|---|---|
| a reset of the place | 754 |
| a row that sets no column, with 1 timer | 96 |
| a row that sets no column, with 2 timers | 100 |
| a row that sets no column, with 3 timers | 104 |
| a row that sets no column, with 4 timers | 108 |
| 1,000 entries of a scale, at init | 86,000 |
| a deferred start of a source of volumes, after a pitch source | 3,168 |
| the switch of a deferred start on Timer A or B | 104 |
| the switch of a deferred start on Timer A or B, with `timerReset` | 134 |
| the switch of a deferred start on Timer C or D | 144 |
| the switch of a deferred start on Timer C or D, with `timerReset` | 174 |

The twelve columns of the note and the detune are the largest part of the
cost of a row that sets no column. The cycles of a switch are those above
the same tick without the switch.

</details>

<details>
<summary>Buffering on the eleven dumps and seven conformance tunes</summary>

## A buffered core

These tables compare the buffered core (BINARIES.md 2.12) with the plain
one. For the total work, see [play and advance
together](buffered.md#against-the-core-without-the-ring).

The rig counted 3,000 frames of each tune, without the cycles of the
ticks (`-split`, tools.md 17.1). After the advance and both play calls
of a frame, it checked that the writes to the chip and the MFP were the
same. The first table has the eleven tunes of `ym/test` in DTX7 at unit
1, the default, on `YMXR_sndh-buf.bin` and `YMXR_sndh.bin`.

**Play and advance for the eleven dumps in DTX7 (cycles)**

| tune, in DTX7 | core | frames | without the ring, on average | at most | the buffered play call, on average | at most | the advance, on average | at most |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| Big - Samantha Fox Strip Poker 6 | -dtx7 | 3,000 | 562 | 2,214 | 196 | 330 | 755 | 2,404 |
| Chambers of Shaolin 5 - you blew it! | -dtx7 | 3,000 | 670 | 2,556 | 215 | 426 | 859 | 2,750 |
| Circus Attractions  2 | -dtx7 | 3,000 | 584 | 1,650 | 270 | 330 | 764 | 1,836 |
| DBA 2 | -dtx7 | 3,000 | 938 | 2,374 | 262 | 678 | 1,330 | 3,034 |
| DBA 5 | -dtx7 | 3,000 | 1,035 | 2,516 | 273 | 584 | 1,399 | 3,188 |
| Digidrum preempt, built | -dtx7 | 3,000 | 952 | 2,726 | 274 | 640 | 1,245 | 4,236 |
| Retrigger retune, built | -dtx7 | 3,000 | 938 | 2,358 | 287 | 562 | 1,119 | 2,712 |
| Synergy Credits | -dtx7 | 3,000 | 1,189 | 3,072 | 325 | 822 | 1,662 | 4,142 |
| Turrican - world 4-3 | -dtx7 | 3,000 | 864 | 2,114 | 289 | 724 | 1,163 | 3,136 |
| Turrican 2 - world completed 1 | -dtx7 | 3,000 | 702 | 1,940 | 280 | 700 | 884 | 2,834 |
| capture | -dtx7 | 3,000 | 825 | 2,272 | 267 | 474 | 1,005 | 2,446 |

**Play and advance for the eleven dumps in DTX3 at unit 2 (cycles)**

| tune | core | frames | without the ring, on average | at most | the buffered play call, on average | at most | the advance, on average | at most |
|---|---|---|---|---|---|---|---|---|
| Big - Samantha Fox Strip Poker 6 | plain | 3,000 | 724 | 2,830 | 196 | 330 | 916 | 3,024 |
| Chambers of Shaolin 5 - you blew it! | plain | 3,000 | 916 | 3,674 | 215 | 426 | 1,105 | 3,844 |
| Circus Attractions  2 | plain | 3,000 | 793 | 1,468 | 270 | 330 | 973 | 1,638 |
| DBA 2 | plain | 3,000 | 1,320 | 4,028 | 262 | 678 | 1,712 | 4,252 |
| DBA 5 | plain | 3,000 | 1,417 | 3,454 | 273 | 584 | 1,782 | 4,076 |
| Digidrum preempt, built | plain | 3,000 | 1,321 | 3,612 | 274 | 640 | 1,615 | 4,788 |
| Retrigger retune, built | plain | 3,000 | 1,302 | 2,746 | 287 | 562 | 1,483 | 2,924 |
| Synergy Credits | plain | 3,000 | 1,728 | 3,902 | 325 | 822 | 2,202 | 4,908 |
| Turrican - world 4-3 | plain | 3,000 | 1,351 | 4,316 | 289 | 724 | 1,651 | 4,498 |
| Turrican 2 - world completed 1 | plain | 3,000 | 1,061 | 3,966 | 280 | 700 | 1,243 | 4,152 |
| capture | plain | 3,000 | 1,208 | 3,602 | 267 | 474 | 1,388 | 3,760 |

**Combined overhead and the split test limit**

With buffering, play runs the code of a slot and writes the register
block of that slot. The advance makes both. It also advances DTX, and it
calculates where the ticks will be.

| Advance minus unbuffered play | Mean range | Peak range |
|---|---|---|
| Eleven dumps | 180 to 474 | 158 to 1,176 |
| Eleven dumps in DTX7 | 180 to 473 | 174 to 1,510 |
| Kit | 395 to 2,248 | 506 to 4,514 |
| Kit in DTX7 | 395 to 2,248 | 506 to 4,514 |

**What does `-split` accept?** The overhead of buffering is the cost of
play and the advance together, minus that of unbuffered play. F is the
least overhead, of a frame without code and without register writes. The
table has the limits for the overhead of a tune, in cycles above F.

The limits are in cycles, because the overhead depends on what the rows
do. With a [longer refill period](#a-period-multiple) unbuffered play is
cheaper, and the overhead is the same.

| Split limit | F (cycles) | Mean above F | Peak above F |
|---|---|---|---|
| `-split` | 380 | 1,000 | 2,700 |
| `-split`, a deferred start | 380 | 2,700 | 6,300 |
| `-split`, a pitch source | 380 | 1,500 | 4,200 |
| `-split`, a deferred start from or to a pitch source | 380 | 3,800 | 7,000 |

The second row is for a tune with deferred starts. The advance follows
the running timer in each frame in which a start waits, and it prepares
the tests of the registers beside that start. In the next two tables
these tunes are `deferred`, `mapped`, `cuts`, `sync` and `sync-copies`.
The third row is for a tune with a pitch source, because the advance
fills a chain of handlers for a new note. In the last row it also
prepares the switch, for example in `pitch-deferred` of the kit.

The next two tables have seven tunes of the kit, with deferred starts,
mappings, cuts, copy from frame and syncs. They ran on
`YMXR_sndh-defer-map-buf.bin` and `YMXR_sndh-defer-map.bin`. The files
of the kit are in DTX3 at unit 2. For DTX7 each was packed again at the
same unit with `ymxr-multi -dtx7`, and cut out of the multi file
(BINARIES.md 0.2).

**Play and advance for the seven conformance tunes in DTX7 at unit 2
(cycles)**

| kit tune, in DTX7 | core | frames | without the ring, on average | at most | the buffered play call, on average | at most | the advance, on average | at most |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| deferred | -defer -map -dtx7 | 3,000 | 897 | 3,862 | 294 | 1,170 | 1,537 | 8,376 |
| mapped | -defer -map -dtx7 | 3,000 | 1,573 | 6,126 | 394 | 1,612 | 1,968 | 7,748 |
| cut | -defer -map -dtx7 | 3,000 | 1,663 | 2,384 | 388 | 612 | 2,120 | 2,890 |
| cuts | -defer -map -dtx7 | 3,000 | 2,970 | 5,214 | 696 | 1,080 | 5,218 | 8,630 |
| copy-from-frame | -defer -map -dtx7 | 3,000 | 2,908 | 4,694 | 622 | 1,124 | 3,533 | 5,920 |
| sync | -defer -map -dtx7 | 3,000 | 3,590 | 6,474 | 541 | 1,356 | 4,245 | 10,464 |
| sync-copies | -defer -map -dtx7 | 3,000 | 5,530 | 8,992 | 1,119 | 2,052 | 6,417 | 13,260 |

**Play and advance for the seven conformance tunes in DTX3 at unit 2
(cycles)**

| tune | core | frames | without the ring, on average | at most | the buffered play call, on average | at most | the advance, on average | at most |
|---|---|---|---|---|---|---|---|---|
| deferred | -defer -map | 3,000 | 1,199 | 4,206 | 294 | 1,170 | 1,840 | 8,720 |
| mapped | -defer -map | 3,000 | 2,168 | 6,390 | 394 | 1,612 | 2,563 | 8,020 |
| cut | -defer -map | 3,000 | 1,866 | 2,738 | 388 | 612 | 2,323 | 3,244 |
| cuts | -defer -map | 3,000 | 3,271 | 5,268 | 696 | 1,080 | 5,519 | 8,860 |
| copy-from-frame | -defer -map | 3,000 | 3,362 | 4,952 | 622 | 1,124 | 3,987 | 6,178 |
| sync | -defer -map | 3,000 | 4,044 | 6,804 | 541 | 1,356 | 4,699 | 10,820 |
| sync-copies | -defer -map | 3,000 | 6,092 | 9,044 | 1,119 | 2,052 | 6,979 | 13,488 |

In a tune with deferred starts, a carried core follows the rows and
recuts of every effect whose source loops. A linked core only follows
the effects that defer a start (buffered.md).

</details>

<details>
<summary>Refill periods with and without buffering</summary>

## A period multiple

In DTX3 to DTX5 the period with `-periodQ` is the number of columns times
Q, rounded up to the packing unit (tools.md 4.10). DTX6 rounds it up to a
power of two. A DTX7 table always has a period of 32 rows, and `-dtx7`
ignores the flag. Each live column is refilled once in a period, and the
turns that are left are idle.

The table has the tunes of `ym/test` in DTX3 at unit 2, each played over
the tune and its loop once more, on `YMXR_sndh.bin`, with
`YMXR_FLAGS=-periodQ` (`-cycles`, tools.md 17.1). The last two columns
are the bytes of the bound tune and of the state block.

![Turrican world 4-3 exceeds the budget at Q = 2 and 4. DBA 2, DBA 5 and Synergy Credits exceed it at Q = 4.](performance/period.svg)

At Q = 4 Chambers of Shaolin 5 (7,566 cycles) and capture (7,162) exceed
it as well, in a [later pass](#the-play-call) of the loop.

**All three periods by tune in DTX3, including file and state sizes**

| tune | Q | frames | on average | at most | the advance on average | in the costliest frame | the bound tune | the state block |
|---|---|---|---|---|---|---|---|---|
| Big - Samantha Fox Strip Poker 6 | 1 | 432 | 728 | 2,636 | 351 | 2,270 | 1,828 | 960 |
| Big - Samantha Fox Strip Poker 6 | 2 | 432 | 683 | 3,750 | 305 | 3,384 | 1,824 | 1,320 |
| Big - Samantha Fox Strip Poker 6 | 4 | 432 | 596 | 2,160 | 218 | 1,628 | 1,848 | 1,848 |
| Chambers of Shaolin 5 - you blew it! | 1 | 1,000 | 924 | 3,674 | 509 | 3,128 | 2,408 | 1,520 |
| Chambers of Shaolin 5 - you blew it! | 2 | 1,000 | 830 | 5,204 | 415 | 4,744 | 2,380 | 2,120 |
| Chambers of Shaolin 5 - you blew it! | 4 | 1,000 | 795 | 6,142 | 380 | 5,760 | 2,344 | 3,320 |
| Circus Attractions 2 | 1 | 8 | 1,086 | 1,302 | 610 | 766 | 1,760 | 876 |
| Circus Attractions 2 | 2 | 8 | 1,267 | 1,544 | 792 | 1,008 | 1,760 | 1,296 |
| Circus Attractions 2 | 4 | 8 | 1,564 | 1,940 | 1,089 | 1,404 | 1,760 | 2,136 |
| DBA 2 | 1 | 19,444 | 1,356 | 4,028 | 664 | 3,386 | 12,512 | 5,560 |
| DBA 2 | 2 | 19,444 | 1,232 | 6,564 | 540 | 5,922 | 12,512 | 5,560 |
| DBA 2 | 4 | 19,444 | 1,163 | 8,362 | 470 | 7,842 | 12,512 | 5,560 |
| DBA 5 | 1 | 22,264 | 1,429 | 3,576 | 719 | 2,734 | 17,724 | 5,560 |
| DBA 5 | 2 | 22,264 | 1,303 | 5,012 | 593 | 4,436 | 17,724 | 5,560 |
| DBA 5 | 4 | 22,264 | 1,235 | 7,106 | 524 | 6,234 | 17,724 | 5,560 |
| Digidrum preempt, built | 1 | 800 | 1,332 | 3,612 | 677 | 2,196 | 2,516 | 2,500 |
| Digidrum preempt, built | 2 | 800 | 1,177 | 3,720 | 522 | 2,304 | 2,464 | 3,520 |
| Digidrum preempt, built | 4 | 800 | 1,078 | 5,086 | 423 | 4,454 | 2,408 | 5,560 |
| Retrigger retune, built | 1 | 1,200 | 1,302 | 2,746 | 641 | 2,096 | 3,524 | 2,500 |
| Retrigger retune, built | 2 | 1,200 | 1,141 | 3,138 | 480 | 2,488 | 2,948 | 3,520 |
| Retrigger retune, built | 4 | 1,200 | 1,055 | 4,164 | 394 | 3,514 | 2,920 | 5,560 |
| Synergy Credits | 1 | 10,756 | 1,804 | 4,656 | 865 | 2,924 | 11,296 | 4,520 |
| Synergy Credits | 2 | 10,756 | 1,645 | 5,934 | 706 | 4,952 | 11,296 | 4,520 |
| Synergy Credits | 4 | 10,756 | 1,496 | 7,928 | 556 | 6,894 | 9,476 | 7,160 |
| Turrican - world 4-3 | 1 | 3,680 | 1,354 | 4,316 | 694 | 3,716 | 5,152 | 2,220 |
| Turrican - world 4-3 | 2 | 3,680 | 1,202 | 7,550 | 542 | 6,950 | 4,728 | 3,120 |
| Turrican - world 4-3 | 4 | 3,680 | 1,063 | 11,108 | 403 | 10,534 | 3,860 | 4,920 |
| Turrican 2 - world completed 1 | 1 | 182 | 1,177 | 3,966 | 639 | 3,456 | 2,716 | 1,632 |
| Turrican 2 - world completed 1 | 2 | 182 | 1,022 | 4,700 | 484 | 4,190 | 2,716 | 2,472 |
| Turrican 2 - world completed 1 | 4 | 182 | 933 | 5,074 | 395 | 4,534 | 2,716 | 4,152 |
| capture | 1 | 1,844 | 1,213 | 3,502 | 663 | 3,048 | 3,372 | 1,940 |
| capture | 2 | 1,844 | 1,055 | 4,984 | 506 | 4,348 | 3,140 | 2,720 |
| capture | 4 | 1,844 | 985 | 6,224 | 436 | 5,644 | 2,984 | 4,280 |

**Why does the mean fall?** An idle turn costs 144 cycles, and a refill
454 outside the decoder. At Q = 4 only 6 to 22 of the 120 turns are
refills. The mean of Circus Attractions 2 rose. It has only eight
frames, and six of them need a first refill.

At Q = 2 the peak rose on every tune, and at Q = 4 on all but Big -
Samantha Fox Strip Poker 6, where it fell from 2,636 to 2,160. The rings
became larger, except for DBA 2 and DBA 5, which have the same rings at
every Q, and Synergy Credits at Q = 2. In a larger ring, back references
reach farther, so the bound tune became larger for only one tune, at Q =
4.

### Buffered playback at Q = 4

With buffering, the higher peak is outside the interrupt: play only
contains the DTX advance if the ring is empty. The rig measured this on
the [same cores](#a-buffered-core) with `-split`.

**Buffered and unbuffered costs in DTX3 at Q = 4 (cycles)**

| tune | core | frames | without the ring, on average | at most | the buffered play call, on average | at most | the advance, on average | at most |
|---|---|---|---|---|---|---|---|---|
| Big - Samantha Fox Strip Poker 6 | -period4 | 3,000 | 592 | 2,160 | 196 | 330 | 784 | 2,330 |
| Chambers of Shaolin 5 - you blew it! | -period4 | 3,000 | 778 | 7,566 | 215 | 426 | 968 | 7,748 |
| Circus Attractions  2 | -period4 | 3,000 | 700 | 2,106 | 270 | 330 | 880 | 2,276 |
| DBA 2 | -period4 | 3,000 | 1,134 | 8,030 | 262 | 678 | 1,526 | 8,258 |
| DBA 5 | -period4 | 3,000 | 1,232 | 6,520 | 273 | 584 | 1,597 | 7,108 |
| Digidrum preempt, built | -period4 | 3,000 | 1,065 | 5,086 | 274 | 640 | 1,358 | 5,310 |
| Retrigger retune, built | -period4 | 3,000 | 1,055 | 4,164 | 287 | 562 | 1,236 | 4,342 |
| Synergy Credits | -period4 | 3,000 | 1,433 | 7,552 | 325 | 822 | 1,907 | 8,576 |
| Turrican - world 4-3 | -period4 | 3,000 | 1,059 | 11,108 | 289 | 724 | 1,359 | 11,294 |
| Turrican 2 - world completed 1 | -period4 | 3,000 | 875 | 5,074 | 280 | 700 | 1,057 | 5,256 |
| capture | -period4 | 3,000 | 973 | 7,072 | 267 | 474 | 1,154 | 7,238 |

The buffered play call costs the same at Q = 4 as at Q = 1. The mean of
the advance fell on all eleven tunes, and its peak rose on ten.

</details>

<details>
<summary>The start of a tune with Timer D</summary>

## The count of Timer D at init

Timer D is the clock of the serial port under TOS. Init of a tune with
effect 1 reads its data register until the largest value is the count
that TOS wrote (BINARIES.md 2.7), so that exit can restore it. A tune
without that effect starts without these reads. The table has their
cycles on an ST, where each one is 32 cycles. If the timer is stopped,
init reads it once.

| Speed of the serial port | Count | Cycles |
|---|---:|---:|
| 19,200 baud | 1 | 1,088 |
| 9,600 baud | 2 | 2,208 |
| 2,400 baud | 8 | 8,512 |
| 300 baud | 64 | 71,392 |
| 110 baud | 175 | 183,776 |

</details>

<details>
<summary>A set with a front: one reader, a room, init</summary>

## A set with a front

The front is 250 bytes, before the core, and each bound tune has 4 bytes
more before it (BINARIES.md 3.5). The play entry of the file branches
past the front, so a play call costs the same as without one.

**The kit's 30 DTX3 tunes at 50 Hz, each packed separately, `ymxr-sndh
-carried` (bytes)**

| file | readers | images | file |
|---|---:|---:|---:|
| DTX3 at unit 2, without a front | 6 | 42,752 | 149,278 |
| DTX3 at unit 2, with a front | 1 | 35,452 | 142,346 |
| DTX7 at unit 2, without a front | 1 | 27,064 | 108,314 |

The readers had 30, 33, 34, 37, 42 and 50 columns. The file shrank by
6,932 bytes, 4.6%. In DTX7 the period is 32 rows for each number of
columns, so one reader is enough for the same tunes without a front.

`ymxr-multi` packs a set together (tools.md 4.7). The file of these
tunes at unit 2 is then 111,322 bytes in DTX3 with a front, and 108,314
bytes in DTX7.

**Six synthetic tunes past the reach, `set_front.py`.** Each tune has a
sample of 6,000 rows (tools.md, A set with a front). Two of them are
copied into a room of 6,580 bytes, and four play in place. The room is
the same size in DTX3 and in DTX7. Without a room every tick reads a row
through an absolute address.

**Init.** The front writes the period in 20 cycles. A copy is 38 cycles a
long: `move.l (a1)+,(a3)+`, `subq.l #1,d0` and `bne.s` as it branches. A
room of 6,580 bytes costs 62,510 cycles of copy at init, under half a
frame at 50 Hz.

</details>
