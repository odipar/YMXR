# The sync in the player

This document is an account of the sync of a voice as the player writes it
at a tick of a target of a sync: the tone generator, the four writes and
the code of the tick that makes them, why the writes are a whole number of
steps apart, the sync length, and why the steps at period 0 are not heard.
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
one left it. A sync restarts the square through the period: at period 0
the count is 0 after every step and the square turns over at every step,
and the first step at the new period counts from 0.

## The four writes

![Figure 1: the tick's code beside the tone generator's steps at each sync length from 1 to 16](sync/1-tick-and-steps.svg)

Figure 1 shows the tick of a target of a sync under copy from frame on
voice A, the path of a tune RhYMe writes, beside the tone generator's
steps at each sync length from 1 to 16 in turn, 1.2 seconds each. A start
of copy from frame sets the handler's first branch to write 1 (sync.S,
`ymxr_scopy`). In order:

1. `c1`, write 1: a `move.l` to $FF8800 writes the register number, R1,
   and its value, 0, in one instruction. For one step the period is the
   old fine value alone, 5 in the figure. The `nop` makes the gap to write
   2 32 cycles on the ST's bus.
2. `f1`, write 2: R0 is 0, and so is the period. The square turns over at
   each step.
3. `first`: a `bra.w` into 15 pads, each two `tst.l` of a long of RAM, 32
   cycles. Its displacement is set from the sync length n, so n - 1 pads
   run and write 3 comes 32n cycles after write 2.
4. `w3`, write 3: a `move.b` to $FF8802 writes the row's fine value to R0,
   the register write 2 selected. For one step the period is the new fine
   value alone.
5. `c2`, write 4: R1 is the row's coarse value. The period is the row's,
   counted from 0: the square has restarted.
6. `rowl`: the row's sync length, an immediate the frame writes, into the
   displacement at `first`, for the ticks after this one.

The register numbers, the row's fine and coarse values and the sync length
are words of the code, which the start and the frame write (sync.S,
`ymxr_sfirst`), so the four writes use no register of the 68000. The rig
checks each gap on Hatari's bus: 32, 32n and 32 cycles.

## Why the writes are a whole number of steps apart

A period is two registers and the chip sets one register a write, so
between writes 1 and 2 the period is the old fine value alone, and between
writes 3 and 4 the new fine value alone. The chip's clock is the 68000's
divided by 4, and a step is 8 of its cycles, so a step edge comes every 32
cycles of the 68000, at a phase fixed when the machine starts. Two writes
32 cycles apart are one step apart at every phase; two writes 14 cycles
apart are in one step at some phases and in two at others (YMXS
square-sync.md, figure 4). With every gap a whole number of steps, the
period is the old fine value alone for one step, 0 for n steps and the new
fine value alone for one step at every phase, so the turnovers of a sync
are a known number, and so is the level after it.

## The sync length

At each of the n steps at period 0 the square turns over, so the level
after a sync is the level before it turned over n times: in figure 1 the
square restarts at the other level with n = 3 and at the level it had with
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

## Why the steps at period 0 are not heard

At a period of 1, and 0 counts as 1, the square turns over at every step,
a cycle every two steps: 2,005,311 Hz divided by 16, 125,332 Hz on an ST,
more than six times the highest pitch a person hears. The n steps last 4
microseconds each, 64 at a sync length of 16, a few cycles of that tone,
and they sound as their average, a level halfway between the square's two.
The steps at a fine value alone last 4 microseconds each. The ear hears
the restart: the square's level after the sync, and its period counted
from 0, at the timer's rate.

## What a tick costs

Under copy from frame a tick is 172 cycles at a sync length of 1, 32 more
for each step past the first, and 652 at 16; on a source's rows it is 312
and 792 ([performance.md](performance.md), *A tick of a target of a
sync*).

## At a start

Since 0.23.0 a select that starts the timer of a target of a sync on a
whole period makes the same four writes through the frame's sync code,
`ymxr_ssync`, 168 cycles after the select's write (SPEC.md 4.3 step 7;
[performance.md](performance.md), *A sync at a start*).

## The figure

Figure 1 is drawn from the tone counter of the first section, with an old
period of 5 and a new period of 3, and from the handler of a target of a
sync in 68k/player/ticks.S, macro `TICKW`, as a start of copy from frame
leaves it. It shows one sync length after another by SVG animation, which
needs no script; a viewer without the animation shows the figure at n = 3.
