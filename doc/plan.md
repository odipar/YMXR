# Reducing playback cost

These estimates use the rig or the 68000 manual. See [measured
calls](performance.md) and [optimisation proposals](68k-optimizations.md).

All times are in 68000 cycles. R4.5 budgets 6,656 a frame. A call is
1,098 to 2,035 cycles on average by tune, and the costliest frame of a
tune is 1,658 to 5,072.

**Where should I look first?** For a high peak, inspect the ST4 refill.
For frequent ticks, compare handler paths. See [estimated and
measured savings](#the-order).

## Appendix - estimates and results

<details>
<summary>Refill, register and tick costs</summary>

## Where the time is

DTX's advance is 44 to 51 per cent of an average call and 46 to 85 per
cent of the costliest frame: 3,716 of Turrican - world 4-3's 4,412 and
2,924 of Synergy Credits' 5,072. Version 9 has thirty columns. At unit 2 a
refill parses at most fifteen ST4 operations at 190 to 260 cycles each.

The frame procedure is the rest, 551 to 1,132. A column the row leaves
unset costs 22 cycles and a tone pair 46. On average a row sets 0.6 to
13.0 of the fourteen register columns, 3.3 on the median tune. Sample size
was 40,000 rows per tune.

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

The volume group is unset on 40 per cent of the rows or more on nine of
the eleven and the envelope group on 62 per cent or more on eight; on the
rest a gate reads the bit and finds the group set.

---

## What a sample's tick costs

A square's tick is in place: 80 cycles of instructions against 96 and 82,
and 144 with the 68000's entry and the `rte` against 160 and 146.

A digidrum's source is many rows played once, so its tick is the row path
every time, 160 cycles, and its place must step. Of the 96 its instructions
cost, 36 are the chip writes, 20 the step, 16 the end of interrupt, 16 the
level dropped and 8 the marker test. The lean core removes the end of
interrupt and the level dropped, 32 (performance.md). A further cut needs a
register the player lacks: reading and stepping through an address
register, `move.b (a0)+,YM_SELECT+2.w`, is 16 against the 40 the read
through the program counter and its step cost, but a library cannot claim
four of its host's registers.

</details>

<details>
<summary>Changes tested and set aside</summary>

## What was measured and left

**Two gate bits in columns fixed at zero.** A set bit marks a group with
at least one write. Skip the group otherwise. Initial estimate (#48) was
62 cycles saved per frame over nine tunes.

After entry, call, branch and first-read changes, it saves 19 cycles a
frame on the mean of the eleven fixtures, and it costs two of them. What
is left to gate is the volume group's three columns, 66 cycles.

Only `d2` (column 13) still has row data at step 6. Set its bit for any
volume write. Steps 5 to 8 share one path (sizes.md), so only the test
costs extra. Over 40,000 rows per tune, `-cycles` counts a gate that skips
at 20 cycles and one that does not at 18.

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
| the mean of the eleven | | -19 |

Putting the bit in column 6 instead, which costs a read of 12 on every row
and leaves column 13 alone, reads -7 as the mean against column 13's -19,
and costs four tunes: Circus Attractions 2, Turrican - world 4-3, Turrican
2 - world completed 1 and capture. Gating the tone group rather than the
volumes, its bit read the same way, reads +7: its six columns are idle on
0 to 58 per cent of rows, and the 106 it saves on a sixth of them does not
pay the 30 it costs on the rest.

19 cycles a frame, the better gate, is a version of the tune file, a bit's
meaning in SPEC.md 1.5 and 1.7, the converter, the conformance kit's
tunes, and two tunes that read slower. The gate is left out.

**A thirty-first mask column (#48).** Skipping all three groups saved 216
cycles. The ring is 960 bytes and 960 does not divide by 31, so the period
goes from 30 to 32: a refill grows one unit at unit 2 and two at unit 1.
The state block grew from 1,056 to 1,088 bytes and packed tables by 2.7 to
12.4 per cent. Refill windows shifted. DBA 2 peaked at 21 operations, up
from 18. Its estimated peak call cost 6,150 to 6,330 against the budget's
6,656 (residuals ±367). A mask also violates the one-value rule
(requirements.md R3.5).

**ST4 decoder.** All three measured fusions at gamma exit were incorrect
(one-unit literal run, one-unit rep match, two-unit new-offset match).
Peak refill needs separate analysis at fifteen operations at 190 to 260
cycles each.

</details>

<details>
<summary>The order of changes and measured savings</summary>

## The order

All steps shipped. Sharing steps 6 and 7 later restored the shape test to
save 130 bytes per player (sizes.md).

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

The first four estimates matched measurements. Synergy Credits reads 2,035
cycles a call against the 2,469 this document opened at and 4,250 cycles
of ticks against 5,380, so 6,285 a frame against 7,849. See `-cycles` and
performance.md.

Peak refill still costs up to one operation per unit at 190 to 260 cycles
each (ST4 research.md, "A penalty a block, against the costliest frame").

The window is 30 units at unit 1 and 15 at unit 2 (version 9). Turrican 2
- world completed 1 reached the latter limit. The heaviest refill of the
eleven tunes cost 3,826 cycles at unit 2, 57 per cent of R4.5's
6,656-cycle budget, against 4,754 at unit 1 and 71 per cent (#171).

Odd row counts or repeat rows once forced unit 1. Removing one row from
`low` enabled unit 2 and cut peak operations from 15 to 9. At unit 1, `st4
-p8` cut 15 to 12 for two per cent more bytes. It helped little at unit 2.
A DTX default would require three packer changes.

SPEC.md 6, rule 6 aligns the repeat row with unset rows, then repeats
loops shorter than 64 rows or pads the end. Unset rows preserve registers
and running timers. All eleven tunes then used unit 2 (15 units per
window, tools.md 4.4). Six moved from unit 1. Mean costs fell by a ninth
to a sixth, peaks by a fifteenth to over a quarter. Synergy Credits fell
from 5,778 to 5,094, then the highest peak, 1,562 cycles under budget.

DTX3 skips constant columns and shares a 60 to 240 byte ring across live
columns (DTX SPEC.md 2.4). Combined tune and state sizes fell 46 to 90 per
cent (performance.md). Release 0.5.0 used unit 1 (30 units). Five
Scavenger tunes exceeded budget, including DBA 4 at 7,214. At the restored
default of unit 2, a refill of Turrican 2 - world completed 1 parses
fifteen operations at its heaviest. The costliest frame of the eleven is
Synergy Credits' 5,072, 1,584 cycles under the budget.

</details>
