# Reducing playback cost

These estimates use the rig or the 68000 manual. See [measured
calls](performance.md) and [prototype results](68k-optimizations.md).

All times are in 68000 cycles. Ticks are separate from the play call.

| Across tunes | Minimum | Maximum | DTX share |
|---|---|---|---|
| Mean call | 1,098 | 2,035 | 44% to 51% |
| Peak call | 1,658 | 5,072 | 46% to 85% |
| Mean frame procedure | 551 | 1,132 | Excluded |

**Where should I look first?** For a high peak, inspect the ST4 refill.
For frequent ticks, compare handler paths. See [estimated and
measured savings](#measured-savings).

## Appendix - estimates and results

<details>
<summary>Refill, register and tick costs</summary>

## Where the time is

The [play table](performance.md#the-play-call) includes advance. Subtract
it to find the frame procedure cost.

Each of the eleven tunes contributed 40,000 rows. The last column counts
writes to the fourteen register columns.

| tune | tone unset | volume unset | envelope unset | columns a row |
|---|---|---|---|---|
| Big - Samantha Fox Strip Poker 6 | 58% | 94% | 100% | 0.6 |
| Chambers of Shaolin 5 - you blew it! | 21% | 86% | 100% | 2.4 |
| Circus Attractions 2 | 0% | 0% | 75% | 6.5 |
| DBA 2 | 23% | 56% | 98% | 2.2 |
| DBA 5 | 31% | 51% | 95% | 2.8 |
| Digidrum preempt, built | 0% | 100% | 0% | 5.1 |
| Retrigger retune, built | 0% | 98% | 0% | 5.0 |
| Synergy Credits | 26% | 82% | 62% | 3.2 |
| Turrican - world 4-3 | 0% | 40% | 94% | 3.7 |
| Turrican 2 - world completed 1 | 0% | 0% | 0% | 13.0 |
| capture | 27% | 42% | 88% | 3.3 |

| Register tests | Unset column | Tone pair | Volume group |
|---|---|---|---|
| Cycles per test | 22 | 46 | 66 |

| Rows by tune | Low | Median | High |
|---|---|---|---|
| Registers set | 0.6 | 3.3 | 13.0 |

| Group | Minimum unset share | Tunes reaching it |
|---|---|---|
| Volume | 40% | 9 |
| Envelope | 62% | 8 |

---

## What a sample's tick costs

| Handler | Instructions | With entry and `rte` |
|---|---|---|
| Square | 80 | 144 |
| Row (digidrum) | 96 | 160 |
| Loop marker | 82 | 146 |

Digidrums step through a source once. The lean core omits level drop and
end of interrupt, saving 32 cycles. Using `move.b (a0)+,YM_SELECT+2.w`
would require four host registers.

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

**Two gate bits in columns fixed at zero.** A set bit marks a group with
at least one write. Skip the group otherwise. Initial estimate (#48) was
62 cycles saved per frame over nine tunes.

Changes to entry, calls, branches and first reads left only three volume
columns to skip.

At step 6 only `d2` retains row data (column 13). Set its bit for any
volume write. Steps 5 to 8 share one path (sizes.md), so the gate needs
only a test.

| tune | rows with the volume unset | net a frame |
|---|---|---|
| Retrigger retune, built | 98% | -45 |
| Big - Samantha Fox Strip Poker 6 | 94% | -42 |
| Digidrum preempt, built | 100% | -42 |
| Chambers of Shaolin 5 - you blew it! | 86% | -37 |
| Synergy Credits | 82% | -34 |
| DBA 2 | 56% | -18 |
| DBA 5 | 51% | -15 |
| capture | 42% | -9 |
| Turrican - world 4-3 | 40% | -8 |
| Circus Attractions 2 | 0% | **+18** |
| Turrican 2 - world completed 1 | 0% | **+18** |

| Gate | Extra read | Skip | Continue | Mean change | Slower tunes |
|---|---|---|---|---|---|
| Volume in column 13 | 0 | 20 | 18 | -19 | 2 |
| Volume in column 6 | 12 | 20 | 18 | -7 | 4 |

| Column 6 | Slower tunes |
|---|---|
| Volume gate | Circus Attractions 2, Turrican - world 4-3, Turrican 2 - world completed 1, capture |

| Gate | Idle rows | Mean idle share | Saved on skip | Cost otherwise | Mean change |
|---|---|---|---|---|---|
| Six tone columns | 0% to 58% | 1/6 | 106 | 30 | +7 |

The faster gate still requires a new file version, changes to SPEC.md 1.5
and 1.7, the converter and kit tunes.

**Mask column (#48).** Skipping all three groups saved 216 cycles. The
extra column shifted refill windows. DBA 2 peaked at 21 operations, up
from 18. Estimated peak cost was 6,150 to 6,330 cycles (residuals ±367). A
mask violates the one-value rule (requirements.md R3.5).

| Columns | Ring | Period | State bytes | Table growth |
|---|---|---|---|---|
| 30 | 960 | 30 | 1,056 | Baseline |
| 31 | 960 | 32 | 1,088 | 2.7% to 12.4% |

**ST4 decoder.** All three fusions at gamma exit were incorrect (one-unit
literal run, one-unit rep match, two-unit new-offset match). See [refill
costs](performance.md#dtx-advance).

</details>

<details>
<summary>Measured savings</summary>

<a id="the-order"></a>

## Measured savings

All changes shipped. [Sharing steps 6 and 7][shared] later restored
the shape test to save space.

[shared]: sizes.md#one-copy-of-steps-6-and-7

| step | counted | measured |
|---|---|---|
| the frame on `a0` | 44 | 44 on every tune |
| the advance called at its address | 24 | 24 on every tune |
| one branch over a run of effects | 19 | 30, 20 or 10 by the effects a tune runs |
| an effect's head is its first read | 8 an effect | 16, 8 or 0 |
| the shape's test dropped | 14 | 12 to 14, no tune more |
| a separate tick for a square | 31 a tick | 80 against 96 and 82 |
| every source resolved at init | 52 a start | 21 to 38 a frame |
| DTX's state block in a6 | 36 | 36 off the advance, 12 off the call |
| a separate tick for a one-row source | 74 a tick | 506 a frame on the kit's retune |

The rig measured savings with `-cycles`.

| Synergy Credits | Play | Ticks | Frame |
|---|---|---|---|
| Before changes | 2,469 | 5,380 | 7,849 |
| After changes | 2,035 | 4,250 | 6,285 |

Version 9 allows one ST4 operation per unit (ST4 research.md). The last
column measures refill growth with the extra mask column.

| Peak refill (#171) | Window (units) | Cycles | R4.5 share | Extra units |
|---|---|---|---|---|
| Unit 1 | 30 | 4,754 | 71% | 2 |
| Unit 2 | 15 | 3,826 | 57% | 1 |

Odd row counts or repeat rows once forced unit 1. Removing one row from
`low` enabled unit 2 and cut peak operations from 15 to 9. At unit 1, `st4
-p8` cut 15 to 12 for two per cent more bytes. It helped little at unit 2.

To align the repeat row, insert unset rows. Then repeat loops shorter than
64 rows or pad the end (SPEC.md 6, rule 6). Unset rows preserve registers
and running timers.

Six tunes moved from unit 1 to unit 2. All eleven then used 15 units per
window (tools.md 4.4). Mean costs fell by a ninth to a sixth and peaks by
a fifteenth to over a quarter. Synergy Credits dropped from 5,778 to 5,094
cycles. This was the highest remaining peak, 1,562 cycles under budget.

DTX3 skips constant columns. Each live column uses a ring of the same
size (DTX SPEC.md 2.4). In this comparison, rings ranged from 60 to
240 bytes. Combined tune and state sizes fell 46 to 90 per cent.
Release 0.5.0 used unit 1. Five Scavenger tunes exceeded budget,
including DBA 4 at 7,214. Unit 2 is again the default. See [current
limits](performance.md#frame-procedure).

| Unit 2 refill | Peak operations |
|---|---|
| Turrican 2 - world completed 1 | 15 |

</details>
