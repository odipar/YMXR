# Playback costs

Use the maximum play call to budget interrupt time. For total CPU
use, include timer ticks and, with buffering, the advance outside
the interrupt.

| Question | Results |
|---|---|
| How much work occurs in a frame? | [Play call](#the-play-call) |
| What does the display show? | [Raster monitor](#the-raster-monitor) |
| What does each interrupt cost? | [Ticks](#a-tick) and [ST cycles](#the-cycles-of-a-tick-on-the-st) |
| What changes with buffering? | [Buffered core](#a-buffered-core) |
| How does the refill interval matter? | [Period multiple](#a-period-multiple) |

## The play call

For all eleven tunes in `ym/test`, the rig counted 68000 cycles
with no wait state through one wrap (tools.md 17). The handler cost
covers the instructions from the vector up to `rte`. Allow another
44 cycles for interrupt entry and 20 for the `rte`.

The last two columns isolate the DTX advance within the play call.
Each turn refills one live column from its ST4 stream for a period of
rows, or runs idle after the last column.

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

A table packs at unit 2 and a period of thirty rows, the column count, so
a refill is fifteen units of two bytes, and a period's thirty turns are one
a live column and the rest idle (tools.md 4). A column whose rows are one
value is constant: the payload has its value, the player reads it as an
immediate, and it has neither ring nor refill. On these tunes 12 to 22 of
the thirty columns are live. A turn past the last slot costs the advance
144 cycles.

The cost of a refill depends on how the column packed: a run of long
matches costs 12 cycles a unit to copy, and a short operation, a length
and an offset read bit by bit, about 190 to 260 an operation to parse.
The advance spends 454 cycles a refill outside the decoder, loading and
storing the decoder's eight registers, moving its mark and stepping to
the next; 416 where a column fits the ring, since the mark the advance
moves is a replayed loop and ST4 replays a loop only past the reach of a
back reference (DTX, abi.md 4). Two of the eleven tunes fit: Circus
Attractions 2, whose loop is four rows, and Turrican 2 - world completed
1, whose loop is two. A refill that ends at the ring's end costs 16 more,
which puts the pointer back by N, and at a ring of sixty bytes, two
periods, every other refill ends there. Circus Attractions 2 plays eight
frames, each a slot's first refill after the seed and each ending at the
ring's end, and reads 432.

A refill that parses no new operation copies inside a match the ring
already has, at one of three costs by where the match's source lies: 334
cycles inside the decoder where the match's source is after the ring's
start, 378 where it is before that start, and 516 where it crosses that
start. The 44 and the 182 above the first are the ring's size added to the
source (ST4's `source_wrapped`) and, at the crossing, the copy cut into two
segments. A refill at unit 1 is 576.

The 190 to 260 is a least-squares fit of the decoder's cycles against the
operations parsed, over every refill of a tune: 190 on Turrican 2 - world
completed 1 and 259 on Big - Samantha Fox Strip Poker 6. The endpoints of
a tune whose heaviest refill parses ten operations or more read lower, 179
to 213: the fit counts every refill, and a refill that parses few
operations is mostly the fixed part. On Turrican - world 4-3 the 334 above
and 3,246 at its heaviest are 2,912 over fourteen operations, about 208
each. A refill of 454 outside, 16 more at the ring's end, and the heaviest
3,246 inside are the 3,716 the table above reads as Turrican's advance in
its costliest frame.

Unit 1 packs a table smaller and costs more to decode: Turrican - world 4-3
packs to 3,332 bytes at `-k1` against 3,600, its advance reads 929 on
average and 4,136 in the costliest frame against 779 and 3,716, and the
play call 1,697 on average and 4,888 at most against 1,547 and 4,412.
`-k1` packs at unit 1. Five of the eleven tunes of Scavenger's in the
corpus pass R4.5's budget at unit 1, DBA 4's costliest frame the furthest
at 7,248, and none of them at unit 2.

The frame procedure is the rest, from 551 to 1,132 cycles on average: the
fourteen register columns' tests and the writes they admit, the effects'
columns and the call's entry and exit. The call jumps over an effect the
tune leaves unused, and two nops replace the jump at the head of its columns
where the tune runs it; an effect it runs tests its three set-bit columns in
one pass and reads its count alone where none is set; a tone period and the
envelope period branch on a zero byte before the bit beside it; a column's
select is formed only where the column is set; init writes a constant
column's value into each read of it, 8 cycles where a read through the row
pointer is 12; and the frame procedure is inline in the call.

The costliest frame of a tune is its heaviest refill, or a frame
within a few hundred cycles of it: the column and the period whose fifteen
units packed as the most operations. A table that repeats puts each live
column's decoder back to what it was at the loop's first row at that
column's next refill, one column a turn over the period after the pass's
end, so each row pays for one decoder's copy at most.

R4.5 budgets 6,656 cycles a frame. Every frame of every tune is within it:
the averages by more than two thirds of it, and the costliest frame of
every tune by 1,584 cycles or more, Synergy Credits' 5,072 the nearest.
The ticks of a frame come on top of the call, and A tick below counts them.

Release 0.4.22 packed every column at unit 2 through a ring of 960 bytes.
Its play call, counted the same way on its player, against the table above:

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

The call costs less on average on eight of the eleven, and more on three:
5 cycles on Synergy Credits, 34 on Digidrum preempt, built and 49 on
Circus Attractions 2. Its costliest frame is higher on eight, by 10 to
1,316 cycles, and lower on three, by 22 to 156. Under 0.4.22 the nearest
frame to the budget was 1,562 cycles under it, and is 1,584 under it now.

A tune needs its bound tune (BINARIES.md 1) and a state block in the
workspace, the rings among them. The tools of 0.4.22 and of this release
write these, in bytes:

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

The state block was a ring of 960 bytes for each of the thirty columns,
and is now a ring of 60 to 240 for each live column, the ring of tools.md
4.2 whose state block and table come to the least. A smaller ring reaches
fewer rows back to copy from, and four bound tunes grow by up to 4,408
bytes: DBA 5's is 13,720 bytes at `-m960` and 19,340 at the 240 the writer
chooses, against a state block of 17,800 and 5,560. The two together are
46 to 90 per cent smaller on every tune.

## The raster monitor

The figures above are the rig's, counted instruction by instruction under an
emulated 68000. A second measure runs on a cycle-exact machine, and the
player is built with it: `rmac -dYMXR_PERF=1` puts the raster monitor in
(`68k/YMXR.S`), and `bin/ymxr-sndh -perf` puts that core in an SNDH file.
The call paints the background red while its work runs, one scanline to 512
cycles, and then burns a yellow bar for the cycles the ticks of the frame
ahead need, so the red band and the bar together are the load of a frame.

Each tick handler combines a colour with the background where the beam is,
by an exclusive or at its start, and the same colour again before its end of
interrupt, which puts the background back: 40 cycles a tick. Over black,
effect 0 is green, effect 1 blue, effect 2 magenta and effect 3 white; over
the white of the desktop they are purple, orange, green and black. Over
those two, over the red band and over the bar, the four are apart from one
another and from red and yellow. A tick inside another shows the two
combined.

No tick counts for the bar. The call computes it once a frame, after the
advance and between the two bands, with the background put back: from the
rate of each running timer the player has, the rows its source has left,
and the cycles of a tick of its handler (The cycles of a tick on the ST),
the interrupt's entry and its `rte` among them. The call computes it in
404 cycles where no timer runs, and in 4,134 at most over the 18 tunes of
the rig's check. The bar leaves the 40 cycles of a tick's colour out.

The ticks that come inside the bar make it longer, so the call burns it
shorter by the share of the CPU the ticks need. For a load of S turns of 32
cycles that share is S over 4,096, one multiplication: at 50 Hz it is within
22% of the share the ticks need, which is 3% of the bar at most at a load of
a tenth of the frame. At another rate R the share is 50/R of that.

The call waits for the display to start before it paints, since the VBL
fires far above the screen and an unsynced bar lands in the top border, out
of sight; the wait is before the red mark, so it is outside the figures, and
it is bounded, so a call from anywhere runs on. The wait and the bar repeat
instructions of 4 and 8 cycles, so a tick that comes in one starts at most 8
cycles late. With the switch off, the default, the player is byte for byte
the player without it.

`ym/cost.sh` builds a program with that core, runs it under Hatari tracing
the writes to the background, and `ym/cost.py` reads every call's span back:
the red mark to the write that puts the background back is the call's work,
less each tick band inside it, and the yellow mark to the next such write
is the bar. What the method leaves out: what a tick costs beyond its band,
the 44 cycles of the interrupt's entry and the 20 of its `rte`, falls where
the tick landed, inside the call's work where it landed there; and the wait
moves the call's writes in time, which is why the monitor is a build for
reading a run rather than one to play a tune with.

The bar is an estimate in three cases: a source that plays once and starts
past row 0 counts from row 0, one with a marker before its last row counts
to the last row, and the frame of a deferred start's switch counts at the
rate before it. Outside the last case, the rig compares each bar with the
ticks that then come (`-onlybars`), and finds it within a tick of each
effect and 72 cycles, the 22% aside.

A call writes the row the call before it read, and reads the next once its
writes are made (68k/YMXR.S), so a row's refill comes after that row's
writes. Measured on DBA 2 over 3,000 frames,
the call's first register write is at least 772 cycles after the VBL.
YMX writes its fourteen registers before it decodes for the same reason.

Measure from the VBL, at the tune's rate. Where the program plays from Timer
C, a call runs inside the tick handler the timer interrupted, since a handler
drops the level once its write is made (SPEC.md 5), and the wait then keeps
that handler open for as long as it runs: that timer's next ticks wait with
it, and the tune's sound changes. A file whose clock tag names the VBL, which
`-perf` and `-vbl` write (BINARIES.md 3.2), plays from it, and every call then
runs outside the tick handlers.

## The program's clock

The tick a program plays from costs the CPU what its handler runs, and the
stub arms its timer at a multiple of the tune's rate (BINARIES.md 4.10):
Timer C, or Timer D where the tune claims Timer C, whose handler branches
to that of Timer C. Read by Hatari's profiler on its cycle-exact CPU over
a few thousand ticks of a tune at each rate: at 50 Hz, where a row lands
every third tick, the handler runs 192 cycles a tick on average, its `rte`
among them, and at 60 Hz, a row every fourth, 181. The routine around the
play call, which saves every register before the call and restores them
after, runs 416 cycles a row, the call apart. The profiler reads
instructions, and the 44 cycles of the interrupt's entry come on top of
each tick. `test_ymxr.py -clock` reads the three figures back.

A 50 Hz tune ticks 150 times a second, so the clock costs 150 x 236 +
50 x 416 = 56,200 cycles a second, 0.70 per cent of the 8,021,247 the
CPU runs. A 60 Hz tune ticks 240 times, 240 x 225 + 60 x 416 = 78,960
cycles a second, 0.98 per cent.

The two averages put a tick without a row at 148 or 149 cycles of the
handler, by the operating system under the program, whose code the `rte`
returns into. The 200 Hz clock the stub armed before 0.4.11 ran 50 such
ticks a second more for a 50 Hz tune, about 9,600 cycles with their
entries, and 40 fewer for a 60 Hz tune than the 240 of the even spacing
(4.10), about 7,700 cycles.

The VBL costs the handler of BINARIES.md 4.8 once a frame, 50 ticks a
second, and the row lands where the frame procedure runs.

## Against YMX

YMX 0.10.1 measured its player the same way, painting the background red
while a call runs and reading the palette writes back from a cycle-exact
Hatari. So the two players were read by one method, on the same dumps, each
over a `VBLS=2300` run: 2,019 calls of YMX and 2,040 of YMXR. YMX is a
design document now, and its rows are in this document alone, measured on
the player of its 0.10.1 release; YMXR's are of its 0.40.0 release,
`ym/cost.sh` over the two tunes under TOS 2.06 and Hatari 2.6.1.
`test_ymxr.py -cost` measures them again over the first 2,040 calls, under
the operating system `TOS` names: a tick's entry and `rte` fall inside a
call or outside it by where the tick lands, and where it lands moves with
the operating system and the build of Hatari, so an average there reads
within 2 cycles of the table and a single call within 64.

| tune | player | on average | the 99th call in a hundred | at most |
|---|---|---|---|---|
| Synergy Credits | YMX 0.10.1 | 2330 | 3680 | 4716 |
| Synergy Credits | YMXR | 1966 | 3592 | 4572 |
| Turrican - world 4-3 | YMX 0.10.1 | 1897 | 3360 | 4284 |
| Turrican - world 4-3 | YMXR | 1585 | 3608 | 4572 |

These figures and the rig's are two samples: the rig counts every frame
of the tune in 68000 cycles with no wait state, and these are the first
2,040 calls on a machine that stalls the processor while the shifter
fetches. Synergy Credits' costliest frame is its 5,347th, past the end of
this run.

YMXR costs a sixth less on average on Turrican - world 4-3 and a sixth less
on Synergy Credits, and at their worst 7 per cent more on Turrican - world
4-3 and 3 per cent less on Synergy Credits, and the figures have two
causes. The frame procedure here tests the fourteen register columns and
writes the ones they admit, reads the effects' columns and enters and leaves
the call, where YMX writes its fourteen registers unconditionally, one
`movep` each, and its whole call with no decode in it is 908, the writes
included. Fourteen tests and a few writes cost what fourteen writes cost,
which YMX's measurement found and its design follows; the schema adds the
effects' columns and the entry. So YMXR's frame procedure costs less on the
rows that set few columns, 768 on average on that tune, the rig's call there
less its advance, against YMX's 908, and its average is the lower.

The refill is the second cause. YMXR refills fifteen units of two bytes on
the turns that refill a live column, seventeen in thirty on Turrican -
world 4-3, and runs an idle turn on the rest; YMX serves a round-robin of
twenty-four slots, twenty-one of them a live stream, so its group is
twenty-four bytes, twelve units at unit 2, and it refills on twenty-one
rows in twenty-four: the three slots without a stream refill no column and
cost 1,012 cycles a call over 252 of the 2,019 calls on Turrican - world
4-3, against 2,023 on the 1,767 calls that refill. YMX's refill is the
smaller of the two, twelve units against fifteen. A refill parses at most
one operation a unit, so its unit count bounds the parse: YMX's worst frame
parses twelve operations of twelve, and Turrican - world 4-3's heaviest
refill here fourteen of fifteen. On Synergy Credits the run ends before
YMXR's costliest frame, so its 4,572 at most is not that frame, which the
rig counts at 5,072. Both players pad this tune to unit 2, YMX by
duplicating a frame and YMXR by an unset row (SPEC.md 6, rule 6). At `-k1`
YMXR packs it at unit 1: the refill is thirty units, and a run of the same
length reads 5,600 at most.

YMX alone writes its register columns unconditionally, dense, with the
effects behind one bit. Counted by the rig against the player as it is,
each register written as the player writes a set column, in 36 cycles, and
the effects' steps behind a test of 22, that costs 22 to 141 cycles a
frame on seven of the eleven fixtures and saves 2 to 56 on the other four,
for rewriting 1.1 to 1.7 and redefining five bits against R6.2. YMX's
finding that a test costs what a write costs applies to a 30-cycle test
and not to the 22 of a test that forms the select only where it writes.

---

## A tick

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

A tick reads its row through the program counter by default; the section
below measures an absolute address instead.
With the interrupt's entry and its `rte`, a tick is 160 cycles: 12% of an
8 MHz 68000 at a digidrum's 6,000 ticks a second, and 51% at 25,600.

A source of two rows repeating to row 0 runs a separate handler
(68k/player/ticks.S, SQUARE), which encodes both rows as immediates and
moves between them by their difference: 80 cycles, 144 with the entry and
the `rte`, against the 160 and 146 the two paths of the general handler
cost. A tune whose effects are all such sources ticks 29.4 times a frame
on Synergy Credits, 24.8 on DBA 2 and 20.2 on DBA 5, so 735, 620 and 505
cycles a frame come off those tunes, against a play call of 2,035, 1,506
and 1,601 (the table above).

A tick drops the interrupt level and writes an end of interrupt because the
MFP runs in software end-of-interrupt mode, as TOS leaves it, and because a
faster timer may nest inside a slower one. A host that requires neither
uses the core assembled with `YMXR_NEST=0` and `YMXR_AEOI=1` (BINARIES.md
2.1), where a tick writes its two chip registers and returns:

| tick | as it is | lean |
|---|---|---|
| a row written, the place stepped | 96 | 64 |
| the marker, the place to row `RR` | 82 | 66 |
| the marker, the timer stopped | 108 | 92 |
| a square's two rows, no place stepped | 80 | 48 |
| a source of one row, no place stepped | 56 | 24 |

The level is dropped on the three paths that write a row's value and the end
of interrupt is written on all five, so those three lose 32 cycles and the
two that end a source lose 16, and 24 where the tune runs one effect and the
nops below are already in place. A source ends once a pass and its rows are
written many times, so 32 a tick bounds what comes off a frame: 941 cycles
on Synergy Credits, 595 on DBA 2, 485 on DBA 5 and 295 on Turrican - world
4-3. The two switches go together, since automatic end of interrupt leaves
the in-service bit clear and the level a tick sets is then all that keeps a
lower timer out, and the player claims the MFP's vector register at init and
restores it at stop.

The four cores write one tune the same. Traced under Hatari over 900 frames
of Synergy Credits, counted from the frame the player first writes in,
every register receives the same values in the same order from all four,
15,022 writes in all, the two registers a timer drives among them; 10 to 18
writes fall in another order between registers, a tick's write landing at
another point among a row's. A square's toggle can also land the other side
of a frame's edge, a tick of another length returning inside the call at
another point, which lengthens one half of the wave and shortens the next;
`ym/writes.py` reads two traces back this way, and reports such a toggle as
a register parting at one write.

A tune that runs one effect has no second timer to nest inside a tick, so
init writes two nops where that effect's handlers drop the interrupt level:
8 cycles a tick, the drop costing 16 and the nops 8. Only a path that
writes a row's value drops the level, so the two marker rows of the second
five equal those of the first five. A tune
running two or more effects keeps the drop, since a faster timer waits
behind a slower one without it.

In a buffered core with the deferred start, the end of every path that
ends a pass drops the level too (68k/player/ticks.S, PASSEND), after the
path's writes to the chip and before the pass count's add and the end of
interrupt; init writes the nops there as well for a tune of one effect.
The in-service bit masks that timer and every lower one until the end of
interrupt, so a faster timer nests there as it nests in a step.

An arming reads the pass count of its effect alone. An effect counts its
passes where the tune defers a start and, in a linked core (LINKER.md),
the effect's rows defer one; init writes the drop and the add there. On
every other effect init writes a `bra.s` over the drop and the add, over
a square's add and over copy from frame's, and its ticks end at the level
of the interrupt as in the core without the ring. A tick that ends a pass
there costs 20 cycles more than in the core without the ring, against 46
on an effect that counts its passes and 38 in a tune of one effect; a
halt 10 more, against 36; a square's tick of row 1 10 more, against 28;
and a tick of copy from frame 10 more, against 20. A deferred start runs
on an effect that counts its passes, and its tick costs 20 cycles more,
the clear of the count.

A tune whose sources are of other shapes pays 2 to 4 cycles a frame for the
vector each start now writes, and a tune of squares 3 to 22 for the two
values and the difference each start patches, against the 343 to 500 its
ticks no longer cost.

A source of one row repeating runs a separate handler the same way
(68k/player/ticks.S, ONEROW). A source of one row is the marker alone
(SPEC.md 3.2) and its place is at row 0, so the handler encodes that row
as an immediate, writes it, and moves no place: 48 cycles against the 82
the general handler's marker path costs, and 56 against 82 where the tune
runs more than one effect. The kit's `retune` ticks 7.7 times a frame, a
383 Hz buzzer, so 506 cycles a frame come off it against a play call of
1,379. `retune` is a built tune: every source the corpus names has another
shape, 83 tunes of it naming any source (experiments.md), so what the
handler saves is measured on this tune and the conformance kit alone. The
target belongs to the effect on all three handlers, patched at a start out
of the effect's record, so the handler follows the source's shape alone.

A start separates three shapes off one cell, which would cost every start
16 cycles. Init already walks every source to resolve it, so it reads there
which of the two shapes the tune's sources have and settles the branch that
leaves the general handler's path: a tune using one of them and not the
other jumps straight to that shape's block. The two tests left are the ones
that separate a square's kept place from a one-row source's, 3 cycles a
frame on DBA 2 and DBA 5 and 5 on Synergy Credits, and 8 on the costliest
frame of DBA 5 and Synergy Credits. The handler, its start and init's
reading of the shapes are 400 bytes, the SNDH core going to 4,600 from
4,200.

Init resolves every source the tune names into its first row and its loop
cell, eight bytes each in the workspace, so a start reads two longs where it
walked the tune's index and read the source's header: 48 cycles against 100.
That is 38 a frame on Synergy Credits, 22 on DBA 2 and 21 on DBA 5, and 60
to 94 off their costliest frames. The source column's seven bits reach 127,
so the room is sized for 127 sources. A second table of the same room is
beside it, where a source of several columns has its loop cell and the
stride from one column to the next, and an effect's record is 20 bytes where
it was 8, the last 4 its source's row count, so YMXR_FIXED is 2,136 bytes
against 56. With the deferred start in, the record is 64 bytes, the last 44
a pending start's, and YMXR_FIXED 2,312 (A deferred start).

## A tick through a transformation

`YMXR_MAP=1` enables optional lookup support and version 10 playback
(BINARIES.md 2.1). Identity uses the ordinary handlers measured in A tick;
a transformation uses the matching lookup instance
(68k/player/lookup_ticks.S, TICKL and TICKWL). A tick writes its source key
into the low displacement byte of `move.b page(pc),$FFFF8802.w`. The high
byte selects a page of 256 bytes, which init filled in the page area after
the core (BINARIES.md 5.6); the read writes the selected entry.

The general handler's source read and marker test, with and without a
lookup:

| the row's read and the marker's branch | cycles | bytes | the handler |
|---|---|---|---|
| through the identity: `move.b place(pc),port`, `bmi.s` | 28 | 8 | 96 |
| through a transformation: `move.b place(pc),key.l`, then `move.b page(pc),port`, `bmi.s` | 52 | 16 | 120 |
| for comparison: `lea` the table, an indexed read, d0 and a0 saved | 94 | 26 | 162 |
| for comparison: an indexed read through the program counter, d0 saved | 62 | 18 | 130 |

The handler is the tick that writes a row and steps the place on a tune of
several effects, and each row for comparison is that handler with its read
in place of the identity's. The key's write costs 24 cycles a tick and uses
no register. An indexed read through the program counter reaches one page,
the one beside the read, so it has no second page for a remap to switch to.
A source of 8,192 rows a second through a transformation costs 3,932 cycles
a frame more at 50 Hz.

Every lookup kind, on the three builds the rig counts: as it is, lean (A
tick) and with the row read through an absolute address (A tick through an
absolute address):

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

Each figure is the tick of the identity's handler of that shape and 24
cycles, and 34 when a source stops: the 10 more is the lookup handler's
bra.w to the halt, which its loop word reaches (68k/player/lookup_ticks.S,
TICKL). As it is and lean, the 24 is the key's write; on the absolute
build the key's write is 28 cycles, and the page read through the program
counter, 20, is 4 less than the identity's read of an absolute address,
24. Init writes nops in place of the level's drop in the general instance
on a tune that runs one effect, as it does in the general handler (A
tick), and in no other lookup kind. The counted instance of one column
costs 20 cycles a row more than the general one on a tune of several
effects. The two kinds of two columns, the value mapped written last
(`setToneX`, `setEnvelope`) or first (`setNoiseX`), cost the same, and so
do the two of three, the value mapped last (`setBuzzer`) or in the middle
(`setVoiceX`), and the two counted kinds of two columns. A square and a
source of one row through a transformation run their handler of the
identity, with entries in its immediates, and tick at the cost A tick
counts.

## A remap at the frame

Starts through a transformation and remaps prepare lookups during the
frame's effect step (SPEC.md 1.10.2). Init fills each page of the bound
tune's list in the page area (BINARIES.md 5.6), with a table for each
effect and fill kind of the list, a byte a transformation, so a start
and a remap read their page in one byte and write its page byte; a page
outside the list is copied into the fallback, the page not in use, with
interrupts enabled. Patch handler operands and the vector at level 7, as
for identity starts (68k/player/lookup_start.S to lookup_kinds.S).

A start of a source that steps a place caches its lookup instance, and
init writes the addresses of the effect's three tables and the page of
its fallback, in the last 28 bytes of the effect's record, which is 56
bytes, and 100 with the deferred start in: the address of the instance's
page byte, the source's transformation and fill kind, the page byte of
the effect's reference for the instance, a byte set while the cache
names the running handler and no start is pending, the address of the
table of its fill kind, the three tables' addresses, the page byte a
start writes, the page of the effect's first fallback page, and two
bytes to a long; with the deferred start in, the bank of the cache is a
byte before them. A start of any other handler and the arming of a
deferred start clear that byte. A remap between two transformations, in
each effect's frame code, tests the byte and the timer, reads the new
transformation's page in the table, or else compares the fallback page
the instance does not read with it, and writes the page byte. Every
other remap runs the routine that resolves the running kind and its
instance, and writes the cache where it moves the source into a lookup
instance.

A start of a marked source of one column, the general kind, reads the
effect's instance, the page byte of its first fallback page and its
vector as constants of the effect's frame code, and writes its operands
at the offsets of that kind. Every other kind reads its descriptor, its
instance and its page byte by index from two tables and the table of
page bytes.

The following costs run from the remap's first instruction in the frame
code to the branch it ends at, or from the start's first instruction to
its return, excluding the routine that selects or fills a page and the
copy, for rows that start or remap one effect:

| the row | one column | a square | a source of one row |
|---|---|---|---|
| a start at row 0 | 448 to 520 | 574 | 462 |
| a remap between two transformations | 202 to 236 | 766 to 786 | 588 |
| a remap from the identity | 1506 | 766 | 588 |
| a remap to the identity | 1222 | 548 to 566 | 440 |

The ranges are the effect, a row that resets the timer, a source that
plays once, the half a square is at and the cache the start finds. A start
at the running source's row, with bit 5 of the control column clear, reads
that row as well, and on one column its remainder by R of the source
(SPEC.md 1.8.4): 632 to 834 cycles on one column, and 702 to 716 on a
square. A remap on a stopped timer sets the kept mapping alone, 86 to 130
cycles. The counted kinds and the kinds of several columns write a
register, a place and a loop cell a column: a start at row 0 is 1,076 to
1,698 cycles on them, a remap between two transformations 202, from the
identity 1,594 to 2,078 and to the identity 1,284 to 1,794.

Through the identity, a start at row 0 of a marked source of one column
costs 422 cycles from the effect's start in the frame code to its rate,
and through a transformation, the page found, 586 to 676. The lookup adds
the page's read in the table; the cache, written where it names another
instance; the call; and the page byte.

A start and a remap between two transformations read the page in the table
of the source's fill kind, and where it has 0 they compare the
transformation and the fill kind of the effect's two fallback pages with
the source's and fill the page not in use. A remap from the identity
selects its page in a separate routine, 140 cycles. Switching between two
transformations changes one page byte atomically, 8 cycles. Switching
between identity and a lookup also moves registers, loop cells and places
between handlers: 462 cycles on one column to 990 on three. Init copies
each page of the list, at these costs:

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

So the routines of a volume's remap between two transformations, a marked
source of one column, cost 202 to 236 cycles, its page filled at init.
Without the lookup a source at several volumes is a separate copy at each,
and a change of volume is a start of another copy at the running source's
row. On a marked source of one column, the copy as long as the running
one, with the timer running and bits 6 and 5 of the control column clear,
that start costs 438 cycles from the effect's start in the frame code to
its rate, and 446 with the deferred start in, where the start reads the
running handler through the vector. On one span, from effect 0's branch on
the set bit of its source column to its rate, the copy's start costs 470
cycles, and 478 with the deferred start in, and a remap between two
transformations, its page found and the timer running, 254 on the core
with the lookup: a change of volume through a transformation costs 216
cycles less there than a change of copy. Beyond that span the core with
the lookup costs more at the head of each effect, in the table below, and
on each tick (A tick through a transformation).

A page outside the area is copied at the frame, into the effect's
fallback page not in use (BINARIES.md 5.6). With that copy, the routines
of a start and a remap of a marked source of one column cost, from the
remap's first instruction in the frame code to the branch it ends at, or
from the start's first instruction to its return:

| the row | the transformation's entries | the routines | the copy | the rest |
|---|---|---|---|---|
| a remap between two transformations | 16 | 1062 | 374 | 688 |
| the same | 32 | 1326 | 638 | 688 |
| a start at row 0 | 16 | 1368 | 374 | 994 |
| the same | 32 | 1632 | 638 | 994 |

The copy costs what init's copy of as many entries in the same form
costs in the table above, and the rest is the routines less the copy.

Identity-only tunes still run ordinary tick handlers on a lookup core.
Frame processing costs more than on the core without lookup support.
These differences are measured on the default build with the rig's three
version 9 fixtures, covering each source shape and place reset:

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

The head reads the constant 0 of the effect's mapping column, and a
start runs the branch init aims at the start through the identity, 10
cycles. A start at the running source's row and a place's reset read the
running handler through the vector, 8 cycles, where the core without the
lookup reads its address. A start of a counted source or of one of
several columns multiplies by the size of the effect's record, 56 bytes
where it is 20, 2 cycles more: the multiply costs 2 cycles a bit set in
the size, and 56 has three where 20 has two. A square's start writes row
0's level into the effect's record, 12 cycles, and its place's reset
then writes it in one move, 12 cycles less. The place's reset of a
counted source or of one of several columns runs one routine for every
kind, through the kind the source runs (ymxr_widereset in
68k/player/start.S, ymxr_kindof in lookup_kinds.S), where the core without
the lookup runs a routine for each shape. Over the eleven fixtures, the
play call counts 0 to 40 cycles more on average on this core than the table
of The play call, and 0 to 92 more at most.

## The cost of 34 columns

Version 10 adds four mapping columns to version 9's thirty (SPEC.md 3.3).
DTX's period is at least the column count (DTX, abi.md 4). The rig's lookup
tunes pack at unit 2 with a period of thirty-four rows: seventeen units
per refill, against fifteen for thirty columns (The play call). The
eleven dump fixtures use identity and retain thirty columns.

The routines of A remap at the frame run inside the play call. The
costliest call of each tune the rig plays through a transformation, and its
costliest with the routines of its starts and its remaps counted apart, as
R4.5 counts them:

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

Of the 33, one passes R4.5's 6,656, at its first row, which starts sources
on two or more effects through a transformation, and with the routines
counted apart every call is within it. The costliest starts four counted
sources, and its frame that remaps the four to another transformation
costs 2,970.

## A counted tick of two columns

`setEnvelope` writes R11 and R12, and both read every bit of their byte,
so a source on that target is counted: its rows are whole bytes and a tick
counts them (SPEC.md 2.1.3). The wide handler runs that source with a
compare of its first place with the last row's place where the marked one
tests bit 7, 102 bytes an instance against 94, and four instances of it
are beside the two marked shapes.

Both tunes of the kit that sweep the envelope period run one effect. Init
writes the nops in the general handler, the square's and the one-row
source's alone (A tick), so these ticks drop the level as on a tune of
several effects, and the figures are of the player as it is. The last two
columns are the player whose ticks read a row through an absolute address
(A tick through an absolute address):

| tick | marked | counted | marked, absolute | counted, absolute |
|---|---|---|---|---|
| a row written, the places stepped | 152 | 172 | 176 | 196 |
| the end, the places to row `RR` | 138 | 158 | 162 | 182 |
| the end, the timer stopped | 144 | 164 | 152 | 172 |

So 20 cycles a tick that writes a row, as the counted handler of one
column costs against the general one, and 20 on the path that loops: the
compare of the place with the last row's place. The counted handler
reaches the half of the envelope period above a marked source's range, and
plays the last row as written: the tick that reads the last row of a
marked source on this target writes the marker's bit into R12 with the
value, a period 32,768 more than the row's, which the kit's `envelope`
tune does on its first source's last two rows, 800 and then 33,696, its
928 with the marker.

The player is 14,356 bytes, 1,224 of them the counted shapes' twelve
instances, four each of one, two and three columns. Where a tick reads an
absolute address, 14,014 bytes and 1,320, instances of 110 bytes against
the marked shape's 102 for two columns.

## A tick of a target of a sync

A start on `syncToneA` to `syncToneC`, targets 25 to 27, runs the counted
handler of two columns with the sync of SPEC.md 1.12.3 at its head, the
handler of a target of a sync (LINKER.md). Its five writes are moves of
immediates, and the head uses no register: before write 1 a move copies the
row's fine from the first place into the immediate of write 4, and one the
row's coarse from the second place into that of write 5, and each of the 15
pads between writes 2 and 3 is four `tst.l` of a long of RAM, 64 cycles in
16 bytes, two steps of the tone generator. On copy from frame the handler
runs a separate path, writes 1 to 5 and the end of interrupt: the frame
writes the row's fine and coarse into the two immediates in the stretch
that makes the row current at the targets of a sync (SPEC.md 4.4.1, 5.1).

The rig counts these on the kit's tunes, on the player as it is, at sync
lengths of 1, 8 and 16, a pad of 64 cycles a step of the sync length
between them:

| tick | 1 | 8 | 16 |
|---|---|---|---|
| a row written, the places stepped | 332 | 780 | 1,292 |
| the end, the places to row `RR` | 318 | 766 | 1,278 |
| copy from frame | 192 | 640 | 1,152 |

In 0.24.2 the sync was four writes, with n steps at period 0 and a pad of
32 cycles a step: 312, 536 and 792 cycles on the path that writes a row,
and 172, 396 and 652 on copy from frame. In 0.21.0 the head saved three
registers on the stack and read the row through a0: 394, 618 and 874
cycles on the path that writes a row, and 380, 604 and 860 on the path that
ends a pass, which copy from frame ran.

## A sync at a start

A select that starts the timer of a target of a sync on a whole period
syncs the voice at once (SPEC.md 4.3 step 7). In a tune that syncs a voice
each effect's select site calls a routine (sync.S, `ymxr_ssel`): where the
timer counts, or runs a handler other than the effect's handler of a
target of a sync, the routine leaves the select to the site; otherwise it
keeps the select, resets the place where the row resets it, reads the
voice's columns of the row and its sync length, and at level 7 writes the
select and, 168 cycles later on the ST's bus, write 1 of the sync: about
the cycles from a timeout to a tick's write 1, which the raster monitor's
mark lengthens by its cycles. Every other tune runs the site's two
instructions, at the cycles they ran before.

The rig counts the routine on the kit's starts, on the player as it is,
from the site's `bsr.w` to the instruction after it, on Timer A or B, the
least over the cores, at the sync lengths 1, 8 and 16, by the 68000's
table, which the ST's bus rounds up to whole 4 cycles in the wait:

| the start | 1 | 8 | 16 |
|---|---|---|---|
| a source's rows | 1,138 | 1,586 | 2,098 |
| copy from frame | 1,112 | 1,560 | 2,072 |

Beside these, the read of the voice's row is 132 to 160 cycles more, by the
columns the row sets; Timer C adds 50 cycles and Timer D 40, the read and
the write back of the control register the two share; and the place's
reset adds 706, and 990 with the lookup in. A select the routine leaves to
the site costs 170 cycles where the timer's handler is another, and 208
where the timer counts.

## A tick through an absolute address

`YMXR_PCREL=0` assembles a player whose tick reads its row through an
absolute address rather than through a signed word displacement from the
instruction that reads it (68k/player/switches.S; BINARIES.md 5.5), for a
host that places a tune further off than a displacement reaches. The read
costs 20 cycles where a displacement costs 16; the step that moves the
place is an `addq.l` on a long address, 28 against the 20 an `addq.w` on a
displacement costs; and the loop's move of a column's loop cell, an
immediate, costs 28 against 20. A square's handler and a one-row source's
write a value the start patched into them, so both cost the same in either
build:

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

The lean tick of the table above leaves the same two writes out of these
paths, the level's drop on the three that write a row's value and the end
of interrupt on all five:

| tick | as it is | lean |
|---|---|---|
| a row written, the place stepped | 108 | 76 |
| the marker, the place to row `RR` | 94 | 78 |
| the marker, the timer stopped | 112 | 96 |
| a square's two rows, no place stepped | 80 | 48 |
| a source of one row, no place stepped | 56 | 24 |

So the player as it is saves 12 cycles a tick that writes a row and steps
its place, 12 on the loop and 4 on the stop: at a digidrum's 6,000 ticks a
second, 1,440 cycles a frame. A handler of two columns saves twice that a
tick and one of three three times, since each column is a read and a step;
the counted handler saves the same 12 as the general one.

The raster monitor's bar is longer on this build by the same 12 cycles a
column of a tick (The cycles of a tick on the ST).

A start writes the place it patches behind level 7, so that a tick reads
a handler once it is made, and in the player as it is the arithmetic
that turns a row's address into a displacement is in that window as
well: a dozen instructions this build leaves out, which a tick of a timer
due inside it waits for.

The displacement is a signed word, so every row of every source is within
32,767 bytes of the handlers. Init measures each source against them and
reports -1 for one further off (BINARIES.md 1.5), and the layouts put a
tune's DTX1 tables before its image and a set's subtunes before the
images, so the rows of the tune a host loads are beside the player at any
length of image. A host that places them further off assembles this build,
which is 14,014 bytes against 14,356. Two figures move against each other:
a place is a word where it was a long, which shortens a timer's handlers
by 48 bytes, and a start does the arithmetic that turns a row's address
into a displacement, 38 bytes more of the timer's frame code. The init and
the routines the four timers share, the reach check among them, are 382
bytes more.

What the two cores do to a tune, under Hatari over 900 frames of Turrican -
world 4-3, counted from the frame the player first writes in: both write
12,354 values, the same value to the same register in the same order, and
the two cores of 0.4.22 write the same. A write lands at another cycle: the
arithmetic a start does to turn a row's address into a displacement, and a
tick of another length returning inside the call at another point, move it,
and the median write of the absolute core's run is 1,184 cycles earlier
against the VBL. `ym/writes.py` reads the two traces back.

The rig reads these figures back: `-cycles` and `-cycles -abs` its counts,
`-clock` the program's clock and `-cost` the comparison with YMX under
Hatari; `-hatari` plays the same tunes on a cycle-exact machine, where the
MFP fires the ticks.

## The cycles of a tick on the ST

The sections above count a tick by the 68000's table, its interrupt's
entry and its `rte`, 64 cycles, left out. On the ST a tick also waits on
the bus and on the interrupt's acknowledge. Under Hatari, cycle-exact at
8 MHz, a tune with one kind of tick, at a rate above the CPU's, plays one
tick after another, and the cycles between two writes of one instruction
are those of a tick:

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

As it is, a tick that writes a row of a source drops the level, and at
such a rate the next one enters before its `rte`: those figures are the
cycles measured and the 20 of the `rte`. Copy from frame is on the
counted handler, which a start runs until a frame aims the vector at the
handler of copy from frame (Copy from frame). A target of a sync is at a
sync length of 1. These add to a tick:

| a tick with | cycles more |
|---|---|
| a step of the sync length past the first | 64 |
| a transformation | 24 |
| the raster monitor | 40 |
| a column read through an absolute address | 12 |

A source of one row, a square, and copy from frame on a target of a sync
read no row, and cost the same on either address. On a tune of one effect
a source of one row, a square and one column cost 8 cycles less (A tick).

Where the ticks need every cycle, the play call never ends, and where
they drop the level each enters inside the one before it, until the
supervisor stack overflows. Under Hatari, played from the VBL as it is,
the stack against the share of the CPU the ticks need:

| ticks | a second | of the CPU | the stack |
|---|---|---|---|
| two columns, one timer | 34,133 | 106% | grows each frame |
| two columns, one timer | 30,720 | 95% | level |
| two columns, two timers | 34,133 | 106% | grows each frame |
| two columns, two timers | 32,337 | 100% | grows each frame |
| two columns, two timers | 31,508 | 97% | level |
| one column, two timers | 43,886 | 101% | grows each frame |
| one column, two timers | 42,372 | 97% | level |

The tools add the figures of this section over each frame of a tune, and
warn where the ticks leave the play call less than the 6,656 cycles of
R4.5 (tools.md 12.6).

## A deferred start

`YMXR_DEFER=1` assembles a player with the deferred start (SPEC.md 4.8)
in, and the tools put a core of that build under a file only where a
subtune's effects byte sets bit 4 (BINARIES.md 2.1). Init of a player
without it reports -1 for such a tune. The deferred start leaves the
five paths of A tick as they are: the handlers keep their instructions,
each gains a stub after its last one, and the stub runs on one tick
alone. The figures below are counted from the 68000's instruction
timings, on that build with the row read through the program counter,
and start at the head of the path that ends a source.

At the frame of a deferred start on a running timer the player patches the
handler of the start's shape in the bank its vector does not point into,
writes the rate into the effect's installer, and writes one word into the
running handler, at the head of its last row's path: a `bra.s` to its
stub, or a `nop` where the stub follows the word. The tick that reads the
last row runs the stub and the installer, which writes the word back,
stops the timer where the start sets the timer's reset, writes the count
and the vector, reads the data register just before it writes the select
(SPEC.md 1.9), and returns; the next tick runs the armed handler. A stop
with a start pending writes the word back and drops the start, since a set
inits one loaded player for each subtune: a word left in place sends the
next subtune's tick at its last row into the installer of the start armed
before.

| the tick that reads the last row | cycles |
|---|---|
| today's, to row `RR` | 56 |
| today's, the timer stopped | 82 |
| the switch on Timer A or B | 154 |
| the same, with `timerReset` | 184 |
| the switch on Timer C or D, whose control register is shared | 214 |
| the same, with `timerReset` | 244 |

On Timer C or D the installer reads, masks and writes the control
register at level 7, as the frame procedure does: a tick of the other
timer of the pair nests inside the installer and writes the register too.
The rig counts the tick whole, 26 cycles more than the table on the
general handler's path and 44 on a square's: 180 and 270 on the
conformance kit's `deferred`, and 198, 228 and 258 on Synergy Credits with
every start deferred.

A square's stub tests the row it wrote: the tick that writes row 0 after
the start is armed costs 48 cycles more than a square's tick, and the
tick that writes row 1 runs the installer.

A tune whose rows defer no start has bit 4 of its effects used at 0
(SPEC.md 3.3), and init of this build leaves its frame the branches the
assembler wrote. A start with bit 5 at 0 and a row that resets the place
read the running handler through the vector, 8 or 16 cycles more than
the build without the deferred start, which reads it at its address as
version 7 did. On that build the play call of each of the eleven
fixtures counts the cycles of version 7, and on this build the play call
of Synergy Credits counts 2,046 cycles on average and 5,104 at most,
against 2,035 and 5,072. On either build a start with bit 5 at 0, after
a source whose handler steps a place, compares the row number with R, 32
cycles. A tune with bit 4 set runs each row that sets an effect's
target, source or control column through a test of the pending start,
about 50 cycles a start and 22 a stop or a retune.

The second bank, the installers, the stubs and the stop's write-back make
the player 19,318 bytes against 14,356, and 19,156 against 14,014 where a
tick reads an absolute address. Each handler gains a stub: an instance of
the wide handler is 106 bytes against 102, and of the marked shape of two
columns 98 against 94.

The lookup in, `YMXR_MAP=1`, makes the player 33,522 bytes against 14,356,
and 32,970 against 14,014 where a tick reads an absolute address. With the
deferred start in as well, 46,520 against 19,318, and 45,958 against
19,156.

## A cut

`YMXR_MAP=1` plays a tune that cuts a source as well, a tune of version 11
(SPEC.md 1.11; BINARIES.md 2.1). A start or a recut under a cut 1 to 127
runs the counted handler of the source's columns at every shape of source
(68k/player/cut.S), and a start under cut 0 runs the handler of the
source's shape, as in version 10. The rig counts the figures below on the
eleven tunes of its check of cuts that defer no start, on the player as it
is.

| tick | a marked source under cut 0 | under a cut |
|---|---|---|
| one column, a row written | 96 | 116 |
| one column, the end of a pass, the place to its loop row | 82 | 102 |
| one column, the end of a pass, the timer stopped | 108 | 128 |
| two columns, a row written | 152 | 172 |
| two columns, the end of a pass, the places to its loop row | 138 | 158 |
| three columns, a row written | 208 | 228 |
| three columns, the end of a pass, the places to its loop row | 194 | 214 |

The compare of the place with the last row's place costs 20 cycles a row
written on each of the three, and 20 at the end of a pass (A counted tick
of two columns). A square that a start or a recut puts under a cut of one
of its rows runs the counted handler, and ticks at 116 and 102 in turn
under its two rows after that, against 80 on its handler. A recut to its
two rows of a square on its handler, and every recut of a source of one
row, leave that handler running. A counted source runs the counted handler
under cut 0 as well, and ticks at the same figures under a cut. Through a
transformation a tick under a cut costs 24 cycles more a row written and
24 more at the end of a pass, 140 and 126 on one column. The column under
cut 0 is of a tune of several effects; the counted handler drops the level
on a tune of one effect as well, so a tick under a cut costs the same on
either (A tick).

A start under a cut and a recut each run a routine of the cut
(68k/player/cut.S). A source of one column through the identity starts and
recuts on a separate path (ymxr_kone, and the first path of ymxr_recut),
which reads the cut's rows and the source's loop row and writes the place,
the loop cell, the loop word and the last row's place of the counted
handler of one column. A source of two or three columns through the
identity starts on a second path of ymxr_kone, which reads the same and
writes each column's register, place and loop cell, and the loop word and
the last row's place, of the counted handler of its columns, at the
offsets the kind's descriptor lists. A recut of a source the counted
handler already runs writes the places, the loop cells, the loop word and
the last row's place of that handler, and leaves its registers, its page
byte and the vector as they are. Every other start, and a recut that moves
a source of several columns or through a transformation to the counted
handler, runs the general routine, which reads the source's shape and its
kind first. A start is counted from the effect's start in the frame code
to its rate, and a recut from the effect's branch on the set bit of its
source column to its rate:

| the source | a start under a cut | a recut on the counted handler |
|---|---|---|
| one column | 822 to 892 | 1066 to 1096 |
| two columns | 1552 to 1558 | 1712 to 1752 |
| three columns | 1774 | 1856 |
| one column, through a transformation | 2176 to 2242 | 1442 |

The ranges are the effect, the source's shape and the cut. The table's
start puts the place at row F of the cut; a start with the place kept
reads the running row and its remainder by R as well, 1,182 to 1,202
cycles on one column and 1,890 on two. A recut that moves a source from
another handler to the counted handler runs the path of one column through
the identity on such a source, 1,058 to 1,136 cycles, the path of several
columns through the identity on a marked source of two or three columns,
1,894 cycles on two and 2,142 on three, and the general routine on every
other, 3,030 cycles on a square through a transformation. A recut that
leaves a square's or a one-row source's handler running sets the running
cut alone: 426 cycles on a square and 314 on a source of one row. A recut
on a stopped timer sets the kept cut alone, 116 cycles. On the same span a
start under cut 0 at row 0 of a marked source of one column costs 490
cycles.

The routines run inside the play call, and R4.5 counts them apart, as it
counts those of a start or a remap through a transformation. Each tune's
costliest call, whole and as R4.5 counts it:

| tune | the costliest call | as R4.5 counts it |
|---|---|---|
| a cut past row 0 that excludes the repeat row, its place reset, one after a recut to the whole table, and one of a source of one row under cut 0 | 3972 | 2628 |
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

Every call of the eleven is within R4.5's 6,656 as it counts them, the
costliest at 5,032. Counted whole, two pass it, each at its first row,
which starts four sources: 9,772 cycles, four through a transformation,
two of them under a cut, and 9,562, four of two and three columns under a
cut.

The player with the lookup in is 33,522 bytes against 21,966 in release
0.15.0, before the cut, and 32,970 against 23,256 where a tick reads an
absolute address; with the deferred start in as well, 46,520 against
35,908, and 45,958 against 37,954. Of the 11,556 bytes it is longer than in
that release, 3,264 are the cut's blocks, which a link leaves out of the
player of a song that cuts no source (LINKER.md): 2,744 of routines and
130 of each effect's frame code. With the deferred start in, the blocks
are 3,740 of the 10,612. The blocks of copy from frame, which a link keeps
only for a song that copies from frame, are 2,816 bytes of the rest, and
2,926 with the deferred start in (Copy from frame). The blocks of the sync
and of the handler of its targets, which a link keeps only for a song that
syncs a voice, are 5,506 bytes, and 5,804 with the deferred start in
(LINKER.md). The blocks of the claim list, which a link keeps only for a
song with a claim list, are 1,460 bytes, and 1,532 with the deferred start
in.

## Copy from frame

`YMXR_MAP=1` plays a tune that copies from frame as well, a tune of
version 12 (SPEC.md 3.1.7; BINARIES.md 2.1). A start of copy from frame
aims the counted handler of its target's columns at their frame values, a
source of one row with one row a pass, whose ticks run the counted
handler's path at the end of a pass (A tick, A counted tick of two
columns), and through a transformation the counted lookup instance's.
Through the identity, on a target other than a target of a sync, and in a
tune that syncs a voice on a target of registers other than R0 to R5, the
frame then aims the timer's vector at the timer's handler of copy from
frame: a `move.l` a column, whose immediates are the column's register and
its frame value. The register steps write each frame value to its
immediate as well; in a tune that syncs a voice the block `copysync`
writes the frame values of R0 to R5 (LINKER.md, SPEC.md 4.4.1), and no
immediate with them. The vector goes back to the counted handler at the
head of the paths of a row that sets a column of the effect, the paths
that read the handler through the vector (copy.S, ymxr_cxon, ymxr_csome).
A frame of such a tune runs the register steps of the block `copy` in
place of the frame's (LINKER.md): they find the registers copy from frame
runs on (below), keep each value they read, masked to its register's
width, as its frame value, and write the chip where the register is
outside those. Init aims the frame, the starts and the head of each
effect's paths at the block only for a tune that copies from frame, so
every other tune runs the frame and the ticks it ran in the release
before, at the same cycles, and a song of such tunes links the same player
as in that release.

The rig counts the figures below on the five tunes of its check of copy
from frame, on the player as it is with the lookup in, and with the
deferred start in as well on the two that defer a start. A tick:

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

Through the identity a tick runs the handler of copy from frame of its
timer, a `move.l` of a register and its frame value a column, from the
frame that aims the vector at it (copy.S, ymxr_cxon), and the counted
handler before that frame. On the counted handler and on one column
through a transformation, each figure is the counted handler's at the end
of a pass under a cut (A cut).

A frame runs the block's register steps, and the steps a register cost 54
to 418 cycles more than the frame's steps on the same rows, which the rig
counts by playing each tune again with the frame's steps and without a
tick. Each keeps the value it reads as the frame value, tests whether a
tick writes the register, and where one does, writes it to its immediate
as well (columns.S, CPUT). The steps end in the test of one effect for its
handler of copy from frame, and the aim of the effect's vector at it where
the effect can run it, on a frame that reads no record (copy.S,
ymxr_cxon): 36 to 1,490 cycles a frame. A frame that reads the records
marks the four effects for the test, and each next frame that reads no
record tests one, effect 3 first: the frame of a start runs neither the
test nor the aim. Before the steps, the frame finds the registers the
ticks write. It reads the effects' records for them again on two kinds of
frame: after a row that sets a column of an effect, which can start, stop,
aim or settle the effect's handler, and from the row that arms a deferred
start to the row that settles it, since a tick performs the start in
between (A deferred start). Such a read costs 634 to 1,634 cycles, and 904
to 1,482 with the deferred start in, by the effects whose timers count and
the columns of their handlers. Every other frame tests the mark of such a
row and uses the mask the last read found: 62 cycles, and 142 with the
deferred start in, where it tests each effect's pending start as well. A
row marks the frame in a stub of each effect whose columns it sets
(ymxr_csome), 70 to 144 cycles, which init reaches from a `bsr.w` over the
read at the head of the effect's paths; where the frame aimed the effect's
vector at its handler of copy from frame, the stub aims it back at the
counted handler before the read.

A start of copy from frame at the frame, counted from the effect's start
in the frame code to its rate as A cut counts one, by its target's
columns:

| columns | the player as it is | with the deferred start in |
|---|---|---|
| one | 726 to 806 | 892 to 950 |
| two | 1044 to 1084 | 1270 to 1288 |
| three | 1300 | 1466 |

On the same span a start under cut 0 at row 0 of a marked source of one
column costs 490 cycles (A cut). Through a transformation, on the player
with the deferred start in, a start of one column costs 1,354 to 1,598
cycles.

A start of copy from frame runs a routine inside the play call,
ymxr_copystart through the identity and ymxr_copylook through a
transformation, and R4.5 counts both apart, as it counts those of a cut (A
cut). Each tune's costliest call, whole and as R4.5 counts it:

| tune | the costliest call | as R4.5 counts it |
|---|---|---|
| copy from frame on a register of each kind of handler | 9172 | 6048 |
| copy from frame on targets of two and three registers | 9650 | 6148 |
| copy from frame replaced and replacing, at the frame and deferred, and recut | 8028 | 6172 |
| copy from frame beside a mapped source, its timer remapped to mapping 0 | 4740 | 3610 |
| copy from frame through transformations, remapped, deferred and beside a mapped source | 10614 | 6504 |

Every call of the five is within R4.5's 6,656 as it counts them, the
costliest at 6,504. Counted whole, four pass it, each at its first row,
which starts copy from frame on three or four effects.

## The claim list

A tune file of version 16 has a claim list (SPEC.md 3.6): entries in row
order, each a row, an effect, and a claim or a restore. The end of each
play call, after the call's last write, performs the entries of the
call's row. The rig counts the figures below with DTX's cycle counter on
seven tunes of the conformance kit, each bound with `-lazy -restore2`,
which between them claim and restore each of the four timers, on the
player as it is and with the lookup in (tools.md 17.1).

The site after the call's last write is the comparison while an entry is
to come, and a branch past the comparison otherwise: for an empty list,
and after the last entry where every entry comes before row RR. The
branch past the comparison is 10 cycles, and the comparison where the
next entry is of a later row 44. Against the default core of release
0.26.0, a tune whose list is empty runs 10 cycles a call more on the
player as it is and on a core written with `-carried`. A player linked
for a set whose lists are all empty leaves the site out (LINKER.md), and
ends a call as the default core of release 0.26.0 does.

A call that performs entries spends 498 cycles besides the entries and the
masks, the comparison included, where the next entry is of a later row of
the pass, 458 where the call's entries end the list and the place goes
back to the first entry of the loop, and 442 where the loop has no entry
and the call writes the branch past the comparison; each entry after the
first adds 176. A claim runs 310 cycles, from its first instruction to its
return, and 304 where it aims the vector at the handler a restore kept; a
restore 364 or 380 by the enable and mask bits the claim kept, with the
host's count at 0. With the deferred start in, a restore tests the
effect's pending start as well, 22 cycles more. The writes of the masks
are 340 to 356 cycles by the timers the tune has, 500 to 524 with the
lookup in, which writes the sync's masks under copy from frame as well.

The window at level 7 of a claim is 180 cycles, and of a restore 334 or
350, 22 more with the deferred start in. A tick of another timer due
inside a window waits for its end.

The lazy core of release 0.26.0 read the next row again at the end of
each call until it had claimed every effect: 100 cycles, and 26 to 106 an
effect (lazy.md). With `-lazy`, a call while a claim is to come runs the
comparison, 44 cycles, and the call of a claim the 498 or 458 above
besides the claim and the masks.

## A buffered core

A buffered core (BINARIES.md 2.12) runs a frame in two calls: the
advance, which a host calls from its main loop, runs the frame procedure
and DTX's advance and writes the frame into a slot of the ring, and the
play call runs one slot. The rig counts the two with DTX's cycle counter
in the emulated 68000, with no tick fired (`-split`, tools.md 17.1): for
3,000 frames of each tune, the advance for one frame, then the play call
of the core without the ring and the play call of the buffered core,
which write the same values to the chip and the MFP at each frame. Each
line reads the three, on average and at most, in cycles.

The eleven tunes under `ym/test`, on `YMXR_sndh-buf.bin` and
`YMXR_sndh.bin`:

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

On each of the eleven, the buffered play call is under the call without
the ring, on average and at most: it runs the slot's code and writes the
register block, and the frame procedure and DTX's advance run in the
advance. The advance is over the call without the ring by 133 to 277
cycles on average and by 128 to 488 at most: it writes the frame's
register writes into the slot's block and its other writes as code, where
the core without the ring writes the chip and the MFP, and runs the model
of the ticks (BINARIES.md 2.12). The bound of `-split` (tools.md 17.1) is
F + 25% of the call without the ring on average and F + 40% at most, F the
least a frame without code and without a register write costs over the
call without the ring: 366 cycles on these tunes. On each of the eleven
the two calls together are within it.

Seven tunes of the conformance kit, which between them defer a start, map
a value, cut a source, copy from frame and sync a voice, on
`YMXR_sndh-defer-map-buf.bin` and `YMXR_sndh-defer-map.bin`:

| tune | core | frames | without the ring, on average | at most | the buffered play call, on average | at most | the advance, on average | at most |
|---|---|---|---|---|---|---|---|---|
| deferred | -defer -map | 3,000 | 1,315 | 3,996 | 263 | 946 | 1,830 | 4,960 |
| mapped | -defer -map | 3,000 | 2,295 | 6,292 | 407 | 1,628 | 2,625 | 7,424 |
| cut | -defer -map | 3,000 | 1,981 | 2,784 | 384 | 556 | 2,335 | 3,282 |
| cuts | -defer -map | 3,000 | 3,367 | 5,400 | 538 | 1,034 | 4,127 | 6,194 |
| copy-from-frame | -defer -map | 3,000 | 3,360 | 4,904 | 632 | 1,178 | 3,898 | 5,834 |
| sync | -defer -map | 3,000 | 4,249 | 6,842 | 512 | 1,310 | 4,478 | 7,506 |
| sync-copies | -defer -map | 3,000 | 6,533 | 9,292 | 1,103 | 2,044 | 6,532 | 10,750 |

On each of the seven, the buffered play call is under the call without
the ring, on average and at most. On six of them the advance is over the
call without the ring by 229 to 760 cycles on average, and on
`sync-copies` level with it, 6,532 cycles against 6,533. At most the
advance is over it by 498 to 1,458 cycles on each of the seven.
`mapped`, `cut`, `copy-from-frame`, `sync` and `sync-copies` are within
the bound of `-split`, F 366 cycles on these tunes as well. The run
allows a tolerance past it: a tune within 100 cycles or 10% of the bound
past it, the larger, counts as within it (tools.md 17.1), and `cuts` has
a tolerance of 153 cycles on average. The two others are within the
tolerance. The cycles of the two calls together past the bound:

| tune | on average | at most |
|---|---|---|
| deferred | 84 | within |
| cuts | 90 | within |

This core is a carried one, and its model follows each row and each
recut on a source that loops on every effect of a tune that defers a
start. A linked core follows them only on the effects that defer a start
(buffered.md, The ticks between the two calls): with a link's masks the
same two tunes are past the bound and within the tolerance.

## A period multiple

A table packed under `-periodQ` (tools.md 4.10) has a period of Q times
its column count, rounded up to the unit: a refill decodes Q times the
rows of one column, and of a period's turns one a live column refills and
the rest are idle. The rig counts the play call of `YMXR_sndh.bin` as The
play call counts it, on the eleven tunes under `ym/test` at a unit of 2,
each packed with `YMXR_FLAGS=-periodQ` (`-cycles`, tools.md 17.1), and
the bound tune and its state block in bytes as the binder writes them:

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

On ten of the eleven, a Q of 2 or 4 lowers the call on average: a turn
past the last slot costs the advance 144 cycles where a refill costs 454
outside the decoder, and at a Q of 4 a period has 120 turns, 12 to 22 of
them a refill. The costliest frame rises on ten of them, since its
refill decodes Q periods' rows at once: on Turrican - world 4-3, 4,412
cycles at a Q of 1 are 11,234 at a Q of 4. On Circus Attractions 2 the
call rises on average as well: each of its eight frames is a slot's
first refill. The state block grows with the rings, except on DBA 2 and
DBA 5 at each Q and on Synergy Credits at a Q of 2, which pack through
the ring of a Q of 1; a longer ring reaches further back, so at a Q of 4
the bound tune is as large or smaller on ten of the eleven.

A buffered core (above) runs DTX's advance in the advance, from the
host's main loop, and the play call runs an advance only on an empty
ring. The rig counts the eleven packed at a Q of 4 under `-split` on the
cores of A buffered core:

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

On each of the eleven the buffered play call counts the cycles of a Q of
1, on average and at most. The advance is lower on average than at a Q of
1 on each of them, and higher at most on ten: on Turrican - world 4-3,
4,580 cycles at a Q of 1 are 11,402 at a Q of 4.
