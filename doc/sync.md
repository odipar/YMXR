# Square sync on the 68000

Five tone-period writes restart a square wave ([SPEC.md](SPEC.md)
1.12.3). See [YMXS timing][ymxs] and [waveforms][waves] for the
choice of length.

[ymxs]: https://github.com/odipar/YMXS/blob/main/doc/SPEC.md#square-sync
[waves]: https://github.com/odipar/YMXS/blob/main/doc/square-sync.md

## The tone generator

Every 8 chip cycles (32 cycles on an 8 MHz ST), increment the voice
counter. At or above the period, reverse the level and clear the
counter. Period 0 counts as 1. Changing the period preserves count
and level until the next comparison.

## The five writes

For [RhYMe](https://rhyme.st/)'s copy from frame on voice A, `ymxr_scopy`
(sync.S) sets the handler's first branch to write 1 at start.

| Label | Operation | Result |
|---|---|---|
| `f1` | Write 1, `move.l` to $FF8800 | Select R0 and write fine 2. With coarse 0 the period is 2. |
| `c1` | Write 2 after 28 cycles | Set R1 to 0. The square changes level every second step. |
| `first` | `bra.w` into 15 pads | Run n - 1 pads, each four `tst.l` on RAM, 64 cycles or two steps. |
| `w3` | Write 3 after 64n - 28 cycles, 64n after write 1 | `move.b` to $FF8802 sets R1 to 15. Period 3,842 preserves the count. |
| `f2` | Write 4 after 28 cycles | Set R0 to the row's fine value. Period becomes 3,840 plus fine. |
| `c2` | Write 5 after 28 cycles | Set R1 to the row's coarse value. Continue at the new period. |
| `rowl` | Copy the frame's immediate length to `first` | Set the displacement for subsequent ticks. |

Start and frame patch register numbers, period bytes and length
(`ymxr_sfirst` in sync.S). All five writes use the same order without a
68000 register. The rig checks Hatari bus gaps of 28, 64n - 28, 28 and 28
cycles.

## Why write 3 comes 2n steps after write 1

On an ST the chip clock is the CPU clock divided by 4. In 64n cycles
the generator advances 2n steps and reverses n times at any phase.

| Steps before write 2 | Reversals before write 2 | Reversals at period 2 |
|---|---|---|
| 0 | 0 | n |
| 1 with old coarse and fine 2 | 1 | n - 1 |
| 1 leaving count ≥ 1 | 0 | n |

Write 3 finds count 0 or 1. At most two steps remain before write 5.
Temporary periods 3,842 and 3,840 plus fine prevent another reversal.
Writing fine 0 to 2 or coarse 0 directly could leave period ≤ 2.

On an STE separate clocks yield 32.0425 CPU cycles per step. Some
phases fit only 2n - 1 steps, all after write 2. Initial count ≥ 1
still produces n reversals, count 0 produces n - 1. In 0.24.2 each
of n steps at period 0 reversed the level. Any lost step reversed
the final result.

## The sync length

In figure 1, n = 3 reverses the level and n = 4 restores it.
For the same restart level, choose n from 1 to 16 so the reversals
between syncs plus n are even. Allow up to 5 steps either way for
interrupt latency (YMXS SPEC.md 3.9.4).

Choose adjacent rows together. The frame patches `rowl`. After sync,
the tick copies that length to `first`. The first tick normally ends
the preceding period at the previous length. Use the current length
for later ticks and for a start, start sync or pending start (5.1).

## Why the steps at period 2 are not heard

One cycle spans four steps, 2,005,311 Hz divided by 32 = 62,666 Hz,
over three times the upper audible limit. At 4 microseconds per step
the 2n steps last up to 128 microseconds (n = 16). The audible result
is the average level followed by the restart at the timer rate.

## What a tick costs

| Source | Cycles at n = 1 | Extra per step | Cycles at n = 16 |
|---|---:|---:|---:|
| Copy from frame | 192 | 64 | 1,152 |
| Stored rows | 332 | 64 | 1,292 |

Other timers wait from write 1 through 5 (SPEC.md 5.1).
See [tick costs](performance.md#a-tick-of-a-target-of-a-sync).

## At a start

For a full period, `ymxr_ssync` starts 168 cycles after select
(SPEC.md 4.3 step 7). Frame syncs use the same code (4.4.1).
Writes from CPU registers put 16 cycles between 1 and 2, then
64n - 16 before 3. See [start costs](performance.md#a-sync-at-a-start).

<a id="the-figure"></a>

<details>
<summary>Figure 1. Watch the five writes at sync lengths 1 to 16</summary>

Follow `TICKW` in `68k/player/ticks.S` after a copy start. The period
changes from 5 to 3. The first step follows write 1 by 14 cycles.
Each extra pad delays write 3 by two steps. The SVG advances every
1.2 seconds without scripts. Static viewers show n = 3.

![Code and tone generator steps aligned at each of the five writes](sync/1-tick-and-steps.svg)

</details>
