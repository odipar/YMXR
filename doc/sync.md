# The sync in the player

This document is an account of the sync of a voice as the player writes it
at a tick of a target of a sync: the tone generator, the five writes and
the code of the tick that makes them, why write 3 comes 2n steps after
write 1, the sync length, and why the steps at period 2 are not heard.
[SPEC.md](SPEC.md) 1.12.3 defines the sync, and YMXS's
[SPEC.md](https://github.com/odipar/YMXS/blob/main/doc/SPEC.md) 3.9 and
[square-sync.md](https://github.com/odipar/YMXS/blob/main/doc/square-sync.md)
the format's side of it. This document is informative: where it and
SPEC.md differ, SPEC.md is the rule.

## The tone generator

A voice of the YM2149 is a counter and a square. At each step, 8 cycles of
the chip's clock and 32 cycles of an 8 MHz 68000, the count goes up by 1,
and at a count of the period or more the square turns over and the count
is 0. A period of 0 counts as 1. A write of the period sets the number the
next step compares the count with, and leaves the count and the level as
they are, so a new period alone continues the square from where the old
one left it. A sync restarts the square through the period: at period 2
the square turns over at every second step, n times in 2n steps, and the
count it leaves is the count the row's period starts from.

## The five writes

![Figure 1: the tick's code beside the tone generator's steps at each sync length from 1 to 16](sync/1-tick-and-steps.svg)

Figure 1 shows the tick of a target of a sync under copy from frame on
voice A, the path of a tune RhYMe writes, beside the tone generator's
steps at each sync length from 1 to 16 in turn, 1.2 seconds each. A start
of copy from frame sets the handler's first branch to write 1 (sync.S,
`ymxr_scopy`). In order:

1. `f1`, write 1: a `move.l` to $FF8800 writes the register number, R0,
   and its value, 2, in one instruction. Until write 2 the period is the
   chip's coarse value with a fine value of 2, which in the figure, where
   the coarse value is 0, is 2.
2. `c1`, write 2, 28 cycles later: R1 is 0, and so the period is 2. The
   square turns over at every second step.
3. `first`: a `bra.w` into 15 pads, each four `tst.l` of a long of RAM, 64
   cycles, two steps. Its displacement is set from the sync length n, so
   n - 1 pads run and write 3 comes 64n - 28 cycles after write 2, 64n
   after write 1.
4. `w3`, write 3: a `move.b` to $FF8802 writes 15 to R1, the register
   write 2 selected. The period is 3,842, a coarse value of 15 and a fine
   value of 2, and the count goes on from where the steps at period 2 left
   it.
5. `f2`, write 4, 28 cycles later: R0 is the row's fine value. The period
   is 3,840 and the fine value.
6. `c2`, write 5, 28 cycles later: R1 is the row's coarse value. The
   period is the row's, counted on from the count write 3 left: the square
   has restarted.
7. `rowl`: the row's sync length, an immediate the frame writes, into the
   displacement at `first`, for the ticks after this one.

The register numbers, the row's fine and coarse values and the sync length
are words of the code, which the start and the frame write (sync.S,
`ymxr_sfirst`), so the five writes use no register of the 68000. Write 3 is
a constant, so a tick writes the same registers in the same order at every
value of the row. The rig checks each gap on Hatari's bus: 28, 64n - 28, 28
and 28 cycles.

## Why write 3 comes 2n steps after write 1

The chip's clock is the 68000's divided by 4, and a step is 8 of its
cycles, so a step edge comes every 32 cycles of the 68000, at a phase fixed
when the machine starts. The 64n cycles from write 1 to write 3 contain 2n
step edges at every phase, and write 2 comes less than a step after write
1, so of those 2n steps either one comes between writes 1 and 2 and 2n - 1
from write 2 to write 3, or all 2n come from write 2 on.

Between writes 1 and 2 the period is the chip's coarse value with a fine
value of 2. A step there turns the square over where the count reaches that
period, and the 2n - 1 steps at period 2 after it turn the square over n -
1 times; where the step leaves the square as it is, the count is 1 or more,
and those steps turn the square over n times. Where all 2n steps come from
write 2 on, they turn the square over n times at every count. A sync
therefore turns the square over n times at every count and phase, and the
level after it is a known one.

The steps after write 3 leave the square as it is: the count is 0 or 1 at
write 3, two steps at most come before write 5, and the periods until then
are 3,842 and 3,840 and the fine value. Write 3 ends the steps at period 2
at every value of the row: the row's fine value written there would leave
a period of 2 or less where it is 0 to 2, and the row's coarse value would
leave the period at 2 where it is 0.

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
