# Square sync on the 68000

A square wave of the YM2149 cannot be restarted with a single write.
Five writes to the tone period of a voice do it ([SPEC.md](SPEC.md)
1.12.3). This document explains how the player makes them, and why they
work. For the choice of a sync length, see [the timing in YMXS][ymxs]
and [the waveforms][waves].

[ymxs]: https://github.com/odipar/YMXS/blob/main/doc/SPEC.md#square-sync
[waves]: https://github.com/odipar/YMXS/blob/main/doc/square-sync.md

## The tone generator

Each voice has a counter that goes up by one in every *step*. A step is
8 cycles of the chip, or 32 cycles of the CPU on an 8 MHz ST. When the
counter is at the period or past it, the wave changes level and the
counter goes back to 0. A period of 0 is the same as 1. A write of the
period does not change the counter or the level until the next
comparison.

## The five writes

This is the handler for [RhYMe](https://rhyme.st/)'s copy from frame on
voice A. n is the sync length.

| Label | Operation | Result |
|---|---|---|
| `f1` | Write 1, `move.l` to $FF8800 | Select R0 and write fine 2. With coarse 0 the period is 2. |
| `c1` | Write 2 after 28 cycles | Set R1 to 0. The square changes level every second step. |
| `first` | `bra.w` into 15 pads | Run n - 1 pads, each four `tst.l` on RAM, 64 cycles or two steps. |
| `w3` | Write 3 after 64n - 28 cycles, 64n after write 1 | `move.b` to $FF8802 sets R1 to 15. Period 3,842 preserves the count. |
| `f2` | Write 4 after 28 cycles | Set R0 to the row's fine value. Period becomes 3,840 plus fine. |
| `c2` | Write 5 after 28 cycles | Set R1 to the row's coarse value. Continue at the new period. |
| `rowl` | Copy the frame's immediate length to `first` | Set the displacement for subsequent ticks. |

A start writes the register numbers and the length into this code
(`ymxr_syncwide` in `sync.S`), and each frame writes the length again
(`ymxr_sfirst`). For copy from frame both also write the bytes of the
period. At a start, `ymxr_scopy` also sets the first branch of the
handler to write 1. All five writes are always made, in this order, and
they do not need a register of the 68000. In Hatari the distances
between them are 28, 64n - 28, 28 and 28 cycles. The rig checks that
write 3 comes 64n cycles after write 1, and that the other distances are
below 32.

## Why write 3 comes 2n steps after write 1

On an ST the clock of the chip is that of the CPU divided by 4. In 64n
cycles the generator therefore makes exactly 2n steps. With period 2 the
level changes n times in them, at any value of the counter:

| Steps before write 2 | Reversals before write 2 | Reversals at period 2 |
|---|---|---|
| 0 | 0 | n |
| 1 with old coarse and fine 2 | 1 | n - 1 |
| 1 leaving count ≥ 1 | 0 | n |

Write 3 finds the counter at 0 or 1, and write 5 comes at most two steps
later. In between the period is 3,842, and then 3,840 plus the fine
byte. Both are far above the counter, so the level cannot change once
more. That is why the coarse byte is not written directly: with a coarse
byte of 0 and a fine byte of 0 to 2 the period could be 2 or less.

**And on an STE?** There the two clocks are separate, and a step is
32.0425 cycles of the CPU. In some cases only 2n - 1 steps fit, all of
them after write 2. If the counter was 1 or more the level still changes
n times. If it was 0, it changes n - 1 times. Release 0.24.2 used n
steps with period 0, where every step changes the level, so one lost
step always inverted the result.

## The sync length

In figure 1, n = 3 inverts the level and n = 4 does not. For a wave that
always restarts at the same level, the number of level changes between
two syncs plus n must be even. Choose n from 1 to 16 accordingly, and
leave room for 5 steps either way, because an interrupt can be late
(YMXS, SPEC.md 3.9.4).

Choose the lengths of neighbouring rows together. A frame writes its
length into `rowl`, and a tick copies it to `first` after its sync. The
first tick after a frame normally ends a period that began in the row
before, and so uses the length of that row. The later ticks use the new
length. So do a start, a sync at a start and a pending start (SPEC.md
5.1).

## Why the steps at period 2 are not heard

With period 2 a full wave is four steps, which is 2,005,311 Hz divided
by 32, or 62,666 Hz. That is more than three times the highest audible
frequency. A step is 4 microseconds, so 2n steps are at most 128
microseconds (n = 16). What you hear is the mean level for that time,
and then the restart at the rate of the timer.

## What a tick costs

| Source | Cycles at n = 1 | Extra for each further n | Cycles at n = 16 |
|---|---:|---:|---:|
| Copy from frame | 192 | 64 | 1,152 |
| Stored rows | 332 | 64 | 1,292 |

Other timers have to wait from write 1 to write 5 (SPEC.md 5.1). See
[the costs of a tick](performance.md#a-tick-of-a-target-of-a-sync).

## At a start

The first tick comes a full period after the start. The start itself
therefore syncs too, with `ymxr_ssync`, 168 cycles after it writes the
prescaler (SPEC.md 4.3 step 7). The syncs of a frame use the same code
(SPEC.md 4.4.1). It writes from registers of the CPU, so there are 16
cycles from write 1 to write 2, and 64n - 16 from write 2 to write 3.
See [the costs of a start](performance.md#a-sync-at-a-start).

<a id="the-figure"></a>

<details>
<summary>Figure 1. Watch the five writes at sync lengths 1 to 16</summary>

The figure follows the code of `TICKW` in `68k/player/ticks.S`, after a
start of copy from frame, while the period changes from 5 to 3. The first
step of the generator is 14 cycles after write 1. Each extra pad delays
write 3 by two steps. The picture moves on every 1.2 seconds. A viewer
without animation shows n = 3.

![Code and tone generator steps aligned at each of the five writes](sync/1-tick-and-steps.svg)

</details>
