# Reducing playback cost

This document has ideas for a faster player, with an estimate of what
each would save, and what the ones that were built did save. The
estimates come from the rig or from the 68000 manual. For the player of
today see [the measured calls](../performance.md), and for later ideas
[the prototypes](68k-optimizations.md) and [the
opportunities](opportunities.md).

All times are in cycles of the 68000. The play call does not include
ticks. The tables have the smallest and the largest figure of the eleven
tunes of `ym/test`, each counted over the tune and its loop once more.

In DTX7 at unit 1, the default:

| Across tunes in DTX7 | Minimum | Maximum | DTX share |
|---|---|---|---|
| Mean call | 565 | 1,260 | 24% to 40% |
| Peak call | 884 | 3,346 | 39% to 85% |
| Mean frame procedure | 377 | 940 | Excluded |

In DTX3 at unit 2:

| Across tunes | Minimum | Maximum | DTX share |
|---|---|---|---|
| Mean call | 728 | 1,804 | 48% to 56% |
| Peak call | 1,302 | 4,656 | 59% to 87% |
| Mean frame procedure | 377 | 939 | Excluded |

**Where should I look first?** If the longest call is the problem, look
at the refill: that of ST4 in DTX3, and that of MAAT in the other
formats. If a tune has many ticks, compare the paths through the
handlers. See [what each change saved](#measured-savings).

## Appendix - estimates and results

<details>
<summary>Refill, register and tick costs</summary>

## Where the time is

The [table of play calls](../performance.md#the-play-call) includes the
advance of DTX. Subtract that to find the cost of the frame procedure.

The table has 40,000 rows of each of the eleven tunes. The last column
is the mean number of register columns that a row sets, out of fourteen.

| tune | tone unset | volume unset | envelope unset | columns a row |
|---|---|---|---|---|
| Big - Samantha Fox Strip Poker 6 | 66% | 94% | 100% | 0.4 |
| Chambers of Shaolin 5 - you blew it! | 62% | 86% | 100% | 1.2 |
| Circus Attractions 2 | 50% | 0% | 100% | 3.5 |
| DBA 2 | 23% | 56% | 98% | 2.2 |
| DBA 5 | 31% | 51% | 95% | 2.6 |
| Digidrum preempt, built | 0% | 100% | 100% | 2.4 |
| Retrigger retune, built | 0% | 98% | 0% | 4.0 |
| Synergy Credits | 26% | 82% | 62% | 2.5 |
| Turrican - world 4-3 | 2% | 40% | 94% | 3.3 |
| Turrican 2 - world completed 1 | 100% | 0% | 100% | 4.0 |
| capture | 27% | 42% | 88% | 3.3 |

| Register tests | Unset column | Tone pair | Volume group |
|---|---|---|---|
| Cycles per test | 22 | 42 | 66 |

| Rows by tune | Low | Median | High |
|---|---|---|---|
| Registers set | 0.4 | 2.6 | 4.0 |

| Group | Minimum unset share | Tunes reaching it |
|---|---|---|
| Volume | 40% | 9 |
| Envelope | 62% | 10 |

---

## What a sample's tick costs

| Handler | Instructions | With entry and `rte` |
|---|---|---|
| Square | 72 | 136 |
| Row (digidrum) | 96 | 160 |
| Loop marker | 82 | 146 |

These are the ticks below another effect. A digidrum plays each row of
its source once. For the [highest effect](../performance.md#a-tick) of a
tune the square and the row leave the interrupt level as it is, which
saves 16 cycles, and the lean core saves 32. For the loop marker only
the lean core saves, 16 cycles. A read with `move.b (a0)+,YM_SELECT+2.w`
would be faster still, but needs four registers that the host must then
leave free.

| Tick | Chip writes | Step | End of interrupt | Level drop | Marker test |
|---|---|---|---|---|---|
| Digidrum | 36 | 20 | 16 | 16 | 8 |

| Read and step | Address register | Program counter |
|---|---|---|
| Cycles per sample | 16 | 40 |

</details>

<details>
<summary>Changes tested and set aside</summary>

## What was measured and left

**Two gate bits in columns fixed at zero.** A gate bit is 1 if the row
sets at least one column of a group. If it is 0 the player can skip the
whole group. The first estimate (#48) was 62 cycles saved in each frame,
over nine tunes.

Later changes to the entry, the calls, the branches and the first reads
made most groups faster anyway. Only the three volume columns were left
to skip.

At step 4 (SPEC.md 4.4) the only data of the row still in a register is
column 13, in `d2`. The gate for the volumes would be a bit there. Steps
3 to 5 are in the player once (sizes.md), so the gate costs one test.

The bit also makes column 13 nonzero. In a row that sets a volume and
leaves R11, R12 and the shape, the shared test of these three then
fails, and the player tests R11 and R12 separately.

| tune | rows with the volume unset | net a frame |
|---|---|---|
| Retrigger retune, built | 98% | -45 |
| Digidrum preempt, built | 100% | -42 |
| Big - Samantha Fox Strip Poker 6 | 94% | -42 |
| Chambers of Shaolin 5 - you blew it! | 86% | -37 |
| Synergy Credits | 82% | -32 |
| DBA 2 | 56% | **+7** |
| DBA 5 | 51% | **+11** |
| capture | 42% | **+17** |
| Turrican 2 - world completed 1 | 0% | **+18** |
| Circus Attractions 2 | 0% | **+18** |
| Turrican - world 4-3 | 40% | **+24** |

| Gate | Extra read | Skip | Continue | Mean change | Slower tunes |
|---|---|---|---|---|---|
| Volume in column 13 | 0 | 20 | 18 | -9 | 6 |
| Volume in column 6 | 12 | 20 | 18 | -7 | 4 |

| Column 6 | Slower tunes |
|---|---|
| Volume gate | Circus Attractions 2, Turrican - world 4-3, Turrican 2 - world completed 1, capture |

| Gate | Idle rows | Mean idle share | Saved on skip | Cost otherwise | Mean change |
|---|---|---|---|---|---|
| Six tone columns | 0% to 100% | 1/3 | 94 | 30 | -12 |

Since YMXS 0.19.0 the import of a dump leaves the periods of silent
voices unset. The gate for the tones therefore saves more than those for
the volumes, but it still makes four tunes slower, by up to 30 cycles a
frame.

Even the faster gate would need a new version of the file, with changes
to SPEC.md 1.5 and 1.7, to the converter and to the tunes of the kit.

**Mask column (#48).** One more column would have a bit for each group.
A row that skips all three groups would save 216 cycles. But the extra
column moves the refills, and the longest refill of DBA 2 went from 18
to 21 operations. The estimate for the peak was 6,150 to 6,330 cycles
(residuals ±367). A mask is also more than one value in a column, which
requirements.md R3.5 does not allow.

| Columns | Ring | Period | State bytes | Table growth |
|---|---|---|---|---|
| 30 | 960 | 30 | 1,056 | Baseline |
| 31 | 960 | 32 | 1,088 | 2.7% to 12.4% |

**ST4 decoder.** Three attempts to combine two steps at the end of a
gamma code all decoded wrongly: a literal run of one unit, a repeated
match of one unit, and a new match of two units. See [refill
costs](../performance.md#the-advance-of-dtx3).

</details>

<details>
<summary>Measured savings</summary>

<a id="the-order"></a>

## Measured savings

All of these changes are in the player. Later, [one copy of steps 3 to
5][shared] brought the test of the shape back, to save space.

[shared]: ../sizes.md#one-copy-of-steps-3-to-5

| step | counted | measured |
|---|---|---|
| the frame on `a0` | 44 | 44 on every tune |
| the advance called at its address | 24 | 24 on every tune |
| one branch over a run of effects | 19 | 30, 20 or 10 by the effects a tune runs |
| an effect's head is its first read | 8 an effect | 16, 8 or 0 |
| the shape's test dropped | 14 | 12 to 14, no tune more |
| a separate tick for a square | 31 a tick | 72 against 96 and 82 |
| every source resolved at init | 52 a start | 21 to 38 a frame |
| DTX's state block in a6 | 36 | 36 off the advance, 12 off the call |
| a separate tick for a one-row source | 74 a tick | 506 a frame on the kit's retune |

The rig measured savings with `-cycles`. The play call after the changes
is that of a DTX3 table at unit 2.

| Synergy Credits | Play | Ticks | Frame |
|---|---|---|---|
| Before changes | 2,469 | 5,380 | 7,849 |
| After changes | 1,804 | 3,792 | 5,596 |

Of the difference, 55 cycles come from the tune, whose rows no longer set
the periods of silent voices.

In DTX3 a refill does at most one ST4 operation for each unit in its
window (ST4, research.md). The last column is how much larger the window
would be with the mask column.

| Peak refill (#171) | Window (units) | Cycles | R4.5 share | Extra units |
|---|---|---|---|---|
| Unit 1 | 30 | 4,754 | 71% | 2 |
| Unit 2 | 15 | 3,826 | 57% | 1 |

Unit 2 needs an even number of rows and an even repeat row. A tune
without them once had to use unit 1. With one row less, `low` could use
unit 2, and its longest refill went from 15 to 9 operations. At unit 1,
`st4 -p8` lowered it from 15 to 12 for two per cent more bytes. At unit
2 that option helped little.

The writer now adds rows where they are needed (SPEC.md 6, rule 6). It
moves the repeat row with unset rows. Then it repeats a loop shorter
than 64 rows, or adds unset rows at the end. An unset row leaves the
registers and the timers as they are.

Six tunes could then change from unit 1 to unit 2, so that all eleven
had 15 units in a window (tools.md 4.4). For these six the mean call
became a ninth to a sixth shorter, and the longest call a fifteenth to
more than a quarter. Synergy Credits went from 5,778 to 5,094 cycles.
That was then the longest call of all, 1,562 cycles below the limit.

DTX3 does not decode constant columns. The changing columns all have a
ring of the same size (DTX, SPEC.md 2.4). In this comparison the rings
were 60 to 240 bytes, and a tune with its state block became 46 to 90
per cent smaller. Release 0.5.0 therefore used unit 1. With it five
tunes by Scavenger went over the limit, among them DBA 4 with 7,214
cycles, so unit 2 is the default again. See [current
limits](../performance.md#frame-procedure).

| Unit 2 refill | Peak operations |
|---|---|
| Turrican 2 - world completed 1 | 15 |

</details>
