# The sync in the player

A sync restarts a square wave by changing its tone period. This guide
follows the five writes at a timer tick. [SPEC.md](SPEC.md) 1.12.3
defines the operation. For the choice of sync length, see
[YMXS](https://github.com/odipar/YMXS/blob/main/doc/SPEC.md#39-a-sync)
and the [waveforms](https://github.com/odipar/YMXS/blob/main/doc/square-sync.md).

## The tone generator

Each voice has a counter. One step spans 8 chip cycles, or 32 cycles
on an 8 MHz 68000. Add 1 to the count at each step. If it reaches or
exceeds the period, reverse the level and clear the count. Period 0
counts as 1.

Writing a period changes the next comparison but preserves the count
and level. At period 2 the square turns over n times in 2n steps. The
new period begins with the resulting count.

## The five writes

![Figure 1: the tick's code beside the tone generator's steps at each sync length from 1 to 16](sync/1-tick-and-steps.svg)

Figure 1 follows RhYMe's copy from frame on voice A for sync lengths 1 to
16, 1.2 seconds each. At start `ymxr_scopy` (sync.S) directs the handler's
first branch to write 1.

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

The ST divides the 68000 clock by 4. Each step of 8 chip cycles spans 32
processor cycles. Phase depends on machine startup, but 64n cycles always
span 2n step edges. Write 2 occurs less than a step after write 1.

- If all 2n steps follow write 2, period 2 produces n turnovers.
- If one step precedes write 2, it uses the old coarse value with fine 2.
  A turnover then leaves n - 1 more in 2n - 1 steps. Otherwise the count
  reaches at least 1 and those steps produce n turnovers.

Either way the final level is predictable. At write 3 the count is 0 or 1.
At most two steps precede write 5, at periods 3,842 and 3,840 plus fine. A
direct fine write of 0 to 2 or coarse write of 0 could leave the period at
2 or less.

An STE clocks the chip apart from the 68000, and a step there is 32.0425
cycles. The 64n cycles from write 1 to write 3 then contain 2n step edges
at most phases and 2n - 1 at a few, and those 2n - 1 all come from write 2
on: the steps at period 2 still turn the square over n times where the
count at write 1 is 1 or more (SPEC.md 1.12.3). The sync of 0.24.2, n steps
at period 0, turned the square over at every step, so a step fewer left the
other level.

## The sync length

The steps at period 2 turn the square over n times, so the level after a
sync is the level before it turned over n times: in figure 1 the square
leaves the sync at the other level with n = 3 and at the level it had with
n = 4. Between two syncs the square turns over at the row's period as
well, as often as the period fits the time from one tick to the next. Each
tick restarts the square at the level of the tick before where the
turnovers from one sync to the next are even in number: those of the
stretch, which the period and the timer's rate set, and those of the sync,
which n sets. A writer sets on each row the sync length, 1 to 16, that
keeps that count even with a margin of up to 5 steps either way, for the
latency of the timer's interrupt (YMXS SPEC.md 3.9.4).

A new period changes the turnovers of a stretch, and so the sync length
that keeps their count even. The frame writes a new row's sync length at
`rowl`, and the tick moves it to `first` after its sync: the first tick
after a frame ends a stretch the voice played at the period of the row
before, and syncs at that row's length, and the ticks after it at the
row's (SPEC.md 5.1). A row's length is then part of the next row's
condition, and a writer chooses the lengths of all rows together.

## Why the steps at period 2 are not heard

At a period of 2 the square turns over at every second step, a cycle every
four steps: 2,005,311 Hz divided by 32, 62,666 Hz on an ST, more than three
times the highest pitch a person hears. The 2n steps last 4 microseconds
each, 128 at a sync length of 16, a few cycles of that tone, and they sound
as their average, a level halfway between the square's two. The ear hears
the restart: the square's level after the sync, and its period counted from
write 3, at the timer's rate.

## What a tick costs

Under copy from frame a tick is 192 cycles at a sync length of 1, 64 more
for each step past the first, and 1,152 at 16; on a source's rows it is 332
and 1,292 ([performance.md](performance.md), *A tick of a target of a
sync*). From write 1 to write 5 the tick masks every other timer, so a tick
of another timer due then waits up to that long (SPEC.md 5.1).

## At a start

A select that starts the timer of a target of a sync on a whole period
makes the same five writes through the frame's sync code,
`ymxr_ssync`, 168 cycles after the select's write (SPEC.md 4.3 step 7;
[performance.md](performance.md), *A sync at a start*). That code writes
from the 68000's registers, so writes 1 and 2 are 16 cycles apart there
and writes 2 and 3 64n - 16, and the frame's syncs (SPEC.md 4.4.1) run the
same code.

## The figure

Figure 1 is drawn from the tone counter of the first section, with an old
period of 5, a new period of 3 and the first step 14 cycles after write 1,
and from the handler of a target of a sync in 68k/player/ticks.S, macro
`TICKW`, as a start of copy from frame leaves it. It shows one sync length
after another by SVG animation, which needs no script; a viewer without the
animation shows the figure at n = 3.
