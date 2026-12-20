# The buffered player

A buffered core splits a frame in two calls. The *advance*, which a host
calls from its main loop, runs the frame procedure of SPEC.md 4 ahead of
play and writes each frame into a *slot* of a ring: the frame's register
block and the 68000 code of its other writes. The play call runs one
slot. The costly part of a frame, the frame procedure and DTX's advance,
then runs outside the interrupt that calls play. This document describes
the parts and the host's side; BINARIES.md 2.12 defines the ring's
header, the slot and the advance's steps byte for byte.

## Why

A player called from the VBL or Timer C runs its whole frame inside that
interrupt, and a demo or a game that shares the interrupt leaves room
for the costliest frame. On a buffered core the play call runs the
frame's writes alone, and the advance runs where the host has the time
(Against the core without the ring, below).

## The switch

| part | buffered core |
|---|---|
| assembly switch | `YMXR_BUFFERED=1` (rmac `-dYMXR_BUFFERED=1`); 0 by default |
| tool flag | `-buffered`, of `ymxs-to-sndh`, `ymxs-to-prg`, `ymxr-sndh` and `ymxr-prg` (tools.md 7.5, 7.6, 12, 13) |
| descriptor flag | bit 7 of the SNDH core's flags word, 128 (BINARIES.md 2.3) |
| core name | `-buf` before `.bin`: `YMXR_sndh-buf.bin` |
| cores | a twin of each of the thirty-two cores without the lean tick (BINARIES.md 2.1) |
| linking | a tool links a buffered core for the set, and `-carried` writes the whole core (tools.md 12.1) |

BINARIES.md 2.1 lists the size of two twins against their cores. The
descriptor records `FRAME_MAX`, the bytes of the largest slot (BINARIES.md
2.2).

## A frame in two calls

The advance runs the frame procedure for the next row. Each write of the
frame to a register of the chip goes into the slot's register block, a
word of the register and its value; each write to the MFP, a vector, a
handler or a page of the lookup goes into the slot's code, as the
instructions play runs. The advance leaves the chip, the MFP, the vectors
and the handlers as they are. After the frame it moves the write index to
the next slot.

The play call runs the slot's code, writes the register block to the
chip, and moves the read index to the next slot. A write whose value
depends on the state of the timers at play, such as the row of a running
handler at a start, is code that reads that state as play runs it.

Where the ring is empty at a play call, play runs the advance for one
frame and then the frame's slot, so a host that never calls the advance
plays the tune, and each play call costs the advance and the slot. Where
the ring is empty while an advance runs, play returns with the chip and
the timers as they are: the frame comes at the next call.

## The ticks between the two calls

The advance prepares a frame before the ticks of the frames ahead of it
have run. Where the frames after a frame depend on what the ticks do, the
advance reads a model of them: each timer's select, the running handler,
and the time of the next tick of each source whose end is an event,
counted at L, the time from one play call to the next, a frame. The host
writes L in the ring's header; 0 is 2,457,600 MFP cycles over the
tune's rate.

An event the model puts within G MFP cycles of a frame's start gets a
test at the head of that frame's code. Where the tick has not performed
the event, play performs it at once, up to G MFP cycles early, and does
not wait for the tick. A switch performed so aims the timer's vector at
a routine of the core, which makes the switch's writes of the timer at
the timer's tick, so the timer's later ticks come where the model puts
them. Where the frame writes the effect's timer or vector after the
test, play makes the switch's writes and starts the timer on the count
it reloads, as a timeout at the call leaves it. The timer's later ticks
then come up to G MFP cycles early, until a start resets the timer. G is
the most the play call's start moves over the frames in the ring, which
a host writes in the header. The tools write G of each subtune into a
program: 0 for a subtune that runs no effect, 506 MFP cycles for one
that syncs a voice, and 102 for any other, the most the start moved on a
VBL and a Timer C host.

The model has the rows of a frame at the frame's start. A play call that
comes late, or a timer whose ticks come early or late, can put a tick on
the other side of a row than the model has it. Where the row writes the
effect of that timer, the model is a tick off on the effect until a
start at the frame resets the timer and the place. A deferred start
before then can begin at another tick than the plain player's.

The model follows the timer of a source that plays once from its start
and from each row after it that changes the timer: a row that sets the
control column or a count, a stop, and a start whose row leaves the
timer or the place as it is (SPEC.md 4.3, 1.8.4). A count alone equal to
the one the counting timer reloads leaves the ticks as they are (SPEC.md
1.9), and the model follows on as before the row. Before its first start
a timer is stopped at place 0, so the model follows a first start of
that kind too, of a source of one to three columns, counted or not. The
model counts the ticks to the row that stops the timer: for a source the
marker ends, under cut 0, the first row from the place whose marker is
set, the last row at the latest (SPEC.md 3.2.2). After a start of a
source that loops whose row resets the timer and the place, the model
counts the place from that start and follows a start of that kind after
it. After a source that plays once the model follows a start of that
kind of a square or of a source of one row in the same way. A deferred
start is pending until the tick that reads the last row of the running
cut (SPEC.md 4.8), and the model predicts that tick from the timer it
follows. The count and the select of a row while the start is pending
are the running timer's, so the model predicts the tick again from that
row, and the start keeps the count and the select of the row that armed
it. A start at the frame or a stop drops the pending start, and the
model follows the running timer on from that row. On an effect that
defers a start the model therefore follows each row and each recut on a
source that loops; a linked core marks the effects that do (LINKER.md),
and a carried core every effect of a tune that defers a start. On
another effect a row that changes the timer without a start, a recut, or
a start of another source that loops whose row leaves the timer or the
place as it is ends the count on a source that loops, and a start after
it is not followed. On a few test tunes the frame code reads the select
before the frame writes it, and the model answers that read otherwise.
The rig and the tools leave out a recut's read of a select other than 0
of a start the model has not read: the recut joins the list, whose code
reads the timer at play, or the list resolves first, so the frame writes
as the plain player's. They leave out the model's reads of a select as
well, at a count alone and at a stop. The rig's `-ticked` run plays each
tune against the plain player with the ticks fired and reports a read
that the model answers otherwise. A tool that writes a file of the
buffered core plays each subtune on a model of the ticks without a 68000
and writes a warning that names such a subtune and the frames of those
reads, and the file as without the warning (tools.md 12.5). On the kit,
the rig's cases of a deferred start and the tunes of ym/ticked, the
tools' model counts the reads of the rig and answers otherwise at the
same frames.

## Against the core without the ring

The figures are those of performance.md, A buffered core, measured by the
rig's `-split` mode (tools.md 17.1) over 3,000 frames of each tune with
no tick fired, and the tables there list every value.

![Figure 1: the play call at most on the eleven tunes, without the ring and on the buffered core](buffered/1-play-call-at-most.svg)

An interrupt that calls play leaves room for the costliest play call. On
each of the eleven tunes of `ym/test` the buffered play call at most is
under a third of the call without the ring: 1,044 cycles against 4,610
on Synergy Credits.

![Figure 2: a frame on average on the eleven tunes, the play call without the ring against the buffered play call and the advance](buffered/2-frame-on-average.svg)

The buffered core moves the work out of the play call; it does not
remove it. A frame on average costs more in all, the buffered play call
and the advance together, than the call without the ring: 418 and 2,172
cycles against 1,963 on Synergy Credits. The advance writes the frame's
register writes into the slot's block and its other writes as code, and
runs the model of the ticks; play then runs the code and writes the
block.

![Figure 3: the play call on average on seven tunes of the conformance kit, without the ring and on the buffered core](buffered/3-kit-play-call.svg)

On each of the seven tunes of the kit, which defer a start, map a value,
cut a source, copy from frame and sync a voice, the buffered play call
is under the call without the ring, on average and at most: 512 cycles
against 4,249 on average on `sync`. The advance is over the call without
the ring on six of them, and level with it on `sync-copies`: 6,532
cycles against 6,533 on average. The two calls together are within the
bound of `-split` on `mapped`, `cut`, `copy-from-frame`, `sync` and
`sync-copies`. The two others are within the tolerance past it, 100
cycles or 10% of the bound, the larger, and on `cuts` 153 cycles on
average: `deferred` is 84 cycles past the bound on average and within it
at most, and `cuts` 90 on average (performance.md, A buffered core).

## The ring

The host provides a header of 24 bytes on an even address and the
ring's bytes, and keeps both from init to exit:

| offset | bytes | field | written by |
|---|---|---|---|
| 0 | 4 | the address of the ring's first byte, even | the host |
| 4 | 4 | the ring's bytes, two slots of S or more | the host |
| 8 | 2 | the read index | play |
| 10 | 2 | the write index | the advance |
| 12 | 1 | busy | the advance |
| 13 | 3 | 0 | init |
| 16 | 4 | L, the frame's length in MFP cycles | the host |
| 20 | 2 | L's fraction, in 1/65,536 | the host |
| 22 | 2 | G, in MFP cycles | the host |

Init divides the bytes, up to 32,766, into slots of S, the bytes of the
subtune's largest frame, and links each to the next, the last to the
first. S follows from the effects the subtune runs, whether it syncs a
voice, has a claim list or copies from frame, and G, and is `FRAME_MAX` at
most (BINARIES.md 2.12). Each side writes one index as one word, after the
slot, so the 68000 needs no lock between the advance and play. A ring of k
slots has room for k - 1 frames: the slot after the last frame written is
the slot play reads next. A ring N frames ahead is N + 1 slots of S
(`-fillNf`, tools.md 13.1).

Without a ring, init uses two slots of S in the workspace, within its 2
`FRAME_MAX` bytes, a frame ahead, with L0 and G 0.

## A slot

A slot is the address of its register block, the block, the index of
the next slot and the frame's code:

| offset | bytes | field of the slot |
|---|---|---|
| 0 | 4 | the address of the register block: the slot's byte 4 |
| 4 | 2 | 56 |
| 6 | 2 | -6 times n, n the block's words |
| 8 | 28 | the block: n words, a register in the high byte and its value in the low byte |
| 36 | 2 | the index of the next slot |
| 38 | | the frame's code, ending `jmp (a5)` |

The code is 68000 instructions: a write to an MFP register is a `move.b`
of an immediate to its address, a write to a handler a `lea` of the
handler and a `move` of an immediate to its operand, and a start, whose
writes read the timers at play, a `jsr` through `a4` to a writer of the
core, with the values the advance prepared after it. Where the row has
entries of the claim list, a `jsr` that writes the block to the chip comes
before the calls of the claims, and play then skips its write of the block
(SPEC.md 4.2, steps 4 and 5). The frame of the end of the tune is a slot
whose block address is 0 and whose code returns -1 from play.

## The host's side

A host drives a buffered SNDH file as any SNDH file (BINARIES.md 5.4),
with two additions at init and a fourth call:

1. Write the ring's header: the address, the bytes, L and its fraction,
   and G.
2. Call init with `d0.w` the subtune, `d1.l` and `d2.l` both `YMXR`,
   $594D5852, and `a4` the header. Init keeps every register but `a0`,
   and returns in `a0` the address of the advance (BINARIES.md 2.7 step
   8). Init leaves the ring empty.
3. Call play at the rate of the clock tag, from the VBL or Timer C, as
   for any SNDH file.
4. Call the advance from the main loop, outside the play call, with
   `d0.w` the most frames to write, 0 for as many as the ring has room
   for. It returns `d0.l`, the frames it wrote, and keeps every other
   register. It returns 0 where the state byte has bit 0 clear, where the
   frame of the end of the tune is written, and where the ring is full at
   the call.
5. Call exit at the end. Exit empties the ring, and so does init of
   another subtune.

A play call can interrupt the advance at any instruction: busy is -1
while the advance runs, and a play call that finds the ring empty then
returns (BINARIES.md 2.12). The advance is not reentrant: a host calls it
from the main loop alone, never from the play interrupt.

L is the time from one play call to the next: 49,100.24 MFP cycles from
a PAL VBL, and from a timer the prescaler's divisor times the count times
the ticks a row. G is the most the play call's start moves over the
frames in the ring: the host's interrupt latency and the cycles of the
handlers that run before play.

A host that calls the advance once a frame with `d0.w` 0 keeps the ring
full; a host with a slack frame now and then can call it less often with
a larger ring. The ring's frames are the frames of latency between the
advance and the chip, and a subtune change or exit discards them.

## The register block of the next frame

A host that writes a voice of the chip itself, a sound effect on one voice
among them, changes the register block of the frame the next play call
executes, and the play call writes the chip, each register once. Where
the read index and the write index differ, the long at the ring's first
byte plus the read index is the address of that block: the word 56, the
word -6 times n, then n words, each a register in its high byte and a
value in its low byte (BINARIES.md 2.12). The block has room for 14 words
and at most one word of each register. In the interrupt that calls play,
before the call:

1. Read the read index and the write index; where they are equal, the
   next play call runs a frame itself, and its writes reach the chip as
   it makes them.
2. Read the long at the ring's first byte plus the read index; where it
   is 0, the frame is the end of the tune.
3. For each word of the block whose register is one of the voice's,
   write the host's value to its low byte: for voice A, R0 and R1, the
   period, and R8, the volume. In a word of R7, write the voice's bits of
   the mixer.
4. Append a word for each of the voice's registers the block lacks, R7
   among them, and write the count, -6 times the words, last.
5. Call play, which writes the block as changed.

A register the row does not set has no word in the block, and the chip
keeps the value written last. So the host reads the music's value of each
of the voice's registers out of the block of every frame: an appended R7
then keeps the mixer bits of the other voices as the player wrote them
last, and the frame after the effect's last appends the music's value of
each of the voice's registers its block lacks. The noise period and the
envelope, R6 and R11 to R13, are shared by the three voices, and an
effect's timer and a sync write the chip from a tick or the frame's code:
a voice the host writes uses neither.

`68k/examples/sfx.S` is an example: a tone on voice A, started from the
main loop, with a routine for the host to call before each play call and
one after it. The one after reads the music's values of the frame a play
call runs itself on the empty ring. The rig's `-sfx` run checks it
(Tests).

## A program

`ymxr-prg` and `ymxs-to-prg` put a ring in the program's BSS on a file of
a buffered core: 4 frames ahead, five slots of the largest S of the file's
subtunes, by default and with `-fill`, `-fillN` a ring of N bytes and
`-fillNf` a ring N frames ahead (tools.md 13.1). The program's data is G
of each subtune. Before each init the stub writes L, the PAL VBL's or the
frame of its timer, and the subtune's G into the header; it calls the
advance with `d0.w` 0 after each init, which fills the ring before the
first tick, and again from its key loop, which fills the ring between the
play calls (BINARIES.md 4.7 step 2, 4.6 step 4, 4.11). At a rate the MFP
counts no multiple of, the frame is the nearest a timer counts: 27,904 MFP
cycles at 88 Hz, 0.08% short (BINARIES.md 4.10).

## Timing

Play writes the operands and timers of a frame the advance ran at other
points in the call than the core without the ring. A tick that comes
between the two points falls after a write on one core and before it on
the other. Where the write is an operand, the tick reads the row after a
start on one core and the row before it on the other, and its writes
land in the frame before or after. Where the write is a timer's, the
ticks of that timer before its next write can be one more on one core,
and its source is then a row apart: the frame's writes of the source's
row differ, as on `sync-starts`, and so does the row its last tick
leaves in a register until the next write to it. Both orders are within
SPEC.md 4.2.1, under which a tick falls between any two operations of a
frame. The rig's `-timed` run passes a frame in either order and fails
on any other difference, and its `-ring` run reports them against the
core without the ring. Writes at that core's cycles would cost the
advance a count of that core's cycles through each frame and the play
call a wait before each write, and a write that play makes after that
core's cycle would stay late.

In a tune that copies from frame the play call sets the frame values of
the row before it writes the register block, and the core without the
ring sets each as it writes its register, two orders SPEC.md 4.4 allows.
A tick of copy from frame that comes between the two writes the row's
value on the buffered core and the value before it on the other, and the
next tick writes the row's value on both. In the order of the core
without the ring each register write would be in the slot's code, and a
host could not change it in the block.

## A period multiple

`-periodQ` with Q 2 or 4 packs the tables at a period of Q times the
column count, so a column refills every Q periods (tools.md 4.10). Under
`-buffered` the refills run in the advance, and the play call is the
same as at a Q of 1. At a Q of 4 on Synergy Credits the advance is 1,881
cycles on average against 2,172, and 8,220 at most against 4,824
(performance.md, A period multiple).

## Tests

The rig of tools.md 17.1 has these modes for the buffered core. In the
emulated 68000 a tune that defers a start plays on the two cores with the
deferred start in, and every other tune on the two cores of the run's
switches:

| mode | what it checks |
|---|---|
| `-advance` | in the emulated 68000, on the kit's tunes, the fixtures and ym/square-sync, and with `-corpus` a spread of the corpus, the advance and the play call on a ring of a header and on the ring of the workspace against the core without the ring, each frame's chip and MFP writes, init's slot against S (BINARIES.md 2.12), and each frame within its slot |
| `-ticked` | the same with the ticks fired, the advance once a frame and two frames every other frame; it reports each read the model answers otherwise than the plain player, and the tools warn of the same reads (tools.md 12.5) |
| `-timed` | each tick at the cycle of each player's writes, the advance once a frame. Where a frame's ticks and writes come in another order than in the core without the ring, or with other values, that core plays the frame again, each tick between the two writes of the call where the buffered core had it and with the frame values that core had set (SPEC.md 4.4). The frame passes where the two then write the same, an order SPEC.md 4.2.1 allows, and is otherwise a fault, reported with the tick, its writes and its place among the writes of the call in each core. After the tunes of `-ticked` it plays tunes whose tick comes a few cycles earlier in the play call each frame, while the rows start, stop, retune, remap or recut its timer or set the registers it copies from frame, so a tick comes between the writes of each of these. `-timedN` lists the first N allowed orders of each tune |
| `-near` | with `-ticked`, G in the ring's header, 2,048 MFP cycles unless G sets it: each test whose event is to come performs it at play, against the plain player whose ticks of the event came up to G earlier; where play makes a switch's writes, the rig checks the timer's later ticks too, each at the same time on both players and up to G before the model's; with `-nearj` the odd calls come G / 2 late, with `-neara` every second call that acts finds the event's tick latched, and with `-neart` every second call whose arming's tail tests the effect's pass count finds that effect's tick latched |
| `-split` | the cycles of the advance and of the play call against the plain play call, for performance.md |
| `-sfx` | in the emulated 68000, on the tunes of `-advance`, `68k/examples/sfx.S` on the buffered core against the buffered core without it, with effects through each tune and the ring emptied now and then: after each play call the chip is the music's, with the effect's R0, R1 and R8 and voice A's bits of R7 in its frames and the music's four registers from the frame after its last; each of the four is written at most once a call, and the other chip writes and the MFP's are the core's. A tune whose frame writes voice A outside its register block is left out |
| `-ring` | under Hatari, through `ymxr-prg -vbl`, the chip and MFP writes of the buffered core against the core without the ring, the key loop filling a ring 4 frames ahead and one of two slots |
