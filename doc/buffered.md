# The buffered player

A buffered core splits a frame in two calls. The *advance*, which a host
calls from its main loop, runs the frame procedure of SPEC.md 4 ahead of
play and appends each frame's writes to a *ring of frame commands*; the
play call executes one frame of those commands. The costly part of a
frame, the frame procedure and DTX's advance, then runs outside the
interrupt that calls play. This document describes the parts and the
host's side; BINARIES.md 2.12 defines the ring's header, the advance's
steps and the commands byte for byte.

## Why

A player called from the VBL or Timer C runs its whole frame inside that
interrupt, and a demo or a game that shares the interrupt leaves room
for the costliest frame. On a buffered core the play call executes
stores and the register block alone, and the advance runs where the host
has the time (Against the core without the ring, below).

## The switch

| part | buffered core |
|---|---|
| assembly switch | `YMXR_BUFFERED=1` (rmac `-dYMXR_BUFFERED=1`); 0 by default |
| tool flag | `-buffered`, of `ymxs-to-sndh`, `ymxs-to-prg` and `ymxr-sndh` (tools.md 7.5, 7.6, 12) |
| descriptor flag | bit 7 of the SNDH core's flags word, 128 (BINARIES.md 2.3) |
| core name | `-buf` before `.bin`: `YMXR_sndh-buf.bin` |
| cores | a twin of each of the thirty-two cores without the lean tick (BINARIES.md 2.1) |
| linking | a tool writes a buffered core linked for the set; `-carried` with `-buffered` is an error (tools.md 12.2) |

BINARIES.md 2.1 lists the size of each twin against its core. The
descriptor records `FRAME_MAX`, the most bytes of a frame and the long
after it (BINARIES.md 2.2).

## A frame in two calls

The advance runs the frame procedure for the next row. Each write of the
frame to the chip, the MFP, a vector or a handler's operand becomes a
command in the ring: a word, its code, then its operands. The advance
leaves every register of the chip and the MFP as it is. After the
frame's writes it appends the command of the end of a frame and moves
the write index past the frame.

The play call executes the commands of one frame and moves the read
index past them. A write whose value depends on the state of the timers
at play, such as the row of a running handler at a start, is a command
that reads that state when play executes it (codes 32 to 44, 64 and
68).

Where the ring is empty at a play call, play runs the next frame itself,
so a host that never calls the advance plays the tune, at the cost of a
play call that runs every frame. Where the ring is empty while an
advance runs, play returns with the chip and the timers as they are: the
frame comes at the next call.

## Frames left to play

A frame that reads the timers or the vectors as it runs is *left to
play*: the play call runs it, and the advance stops before it. BINARIES.md
2.12 lists them, all in a core with the deferred start:

- every frame of a tune whose effects byte sets bit 7, which copies from
  frame, or which syncs a voice;
- a frame with a start pending, or whose row sets the target, source,
  control, mapping or cut column of an effect the tune runs.

In a core without the deferred start the advance runs every frame. A
frame of a tune that syncs a voice reads at play whether a timer counts
and whether a start has synced a voice since the frame before, through
the commands 116 to 132.

A recut or a remap of a source that plays once tests whether its timer
counts, and a tick stops the timer at the source's last row at a time
between the advance and play. The advance appends the commands of the
recut or the remap after a guard, a command that runs them where the
timer counts at play. The frames after a guard depend on whether the
timer counted, and the advance runs the next frame once the play call
has run the guard's frame.

A frame left to play costs more on a buffered core than on the core
without the ring: the play call tests the ring, makes each write as the
frame procedure reaches it, and writes the register block through the
ring's first bytes. Figure 3 below compares the two on the kit's tunes.

## Against the core without the ring

The figures are those of performance.md, A buffered core, measured by the
rig's `-split` mode (tools.md 17.1) over 3,000 frames of each tune with
no tick fired, and the tables there list every value.

![Figure 1: the play call at most on the eleven tunes, without the ring and on the buffered core](buffered/1-play-call-at-most.svg)

An interrupt that calls play leaves room for the costliest play call. On
each of the eleven tunes of `ym/test` the buffered play call at most is
under two fifths of the call without the ring: 1,696 cycles against 4,586
on Synergy Credits.

![Figure 2: a frame on average on the eleven tunes, the play call without the ring against the buffered play call and the advance](buffered/2-frame-on-average.svg)

The buffered core moves the work out of the play call; it does not
remove it. A frame on average costs more in all, the buffered play call
and the advance together, than the call without the ring: 593 and 2,379
cycles against 1,959 on Synergy Credits. The advance appends each write
as a command where the core without the ring writes with one
instruction, and play then executes the command.

![Figure 3: the play call on average on seven tunes of the conformance kit, without the ring and on the buffered core](buffered/3-left-to-play.svg)

On a tune whose frames are left to play, the buffered play call runs the
frames itself and costs more than the call without the ring: 4,884
cycles against 4,248 on average on `sync`, where every frame is left to
play. On `mapped` the advance runs part of the frames, and the play call
on average is under the call without the ring.

## The ring

The host provides a header of 16 bytes on an even address and the ring's
bytes, `FRAME_MAX` + 2 to 65,536, and keeps both from init to exit:

| offset | bytes | field | written by |
|---|---|---|---|
| 0 | 4 | the address of the ring's first byte, even | the host |
| 4 | 4 | the ring's bytes | the host |
| 8 | 2 | the read index | play |
| 10 | 2 | the write index | the advance |
| 12 | 1 | busy | the advance and play |
| 13 | 3 | 0 | the host |

The host writes 0 to bytes 8 to 15 before init. Each side writes one
index as one word, after the data, so the 68000 needs no lock between
the advance and play. A frame does not cross the ring's end: where the
room to the end is under `FRAME_MAX` + 2, the advance writes the frame's
long and the command of the wrap after it, and puts the frame's commands
at the ring's first byte. A ring of N frames is N times `FRAME_MAX` and
2 bytes (`-fillNf`, tools.md 13.1).

Without a ring, init uses one in the workspace of `FRAME_MAX` + 4 bytes,
room for one frame.

## The commands

A command is a word, its code, then its operands, each a byte, a word or a
long. Every command is a whole number of words, so each one begins on an
even offset of the ring, and a frame is a long, then its commands one
after the other with no padding. The code is the offset of the command's
entry in a table of branches, one `bra.w` of 4 bytes each, so every code
is a multiple of 4: play executes a command with `move.w (a1)+,d0` and
`jmp (a2,d0.w)`, and the entry reads the operands after the code.

Offsets in the table count from the command's first byte, the code at 0.
BINARIES.md 2.12 defines what play does with each operand.

| code | bytes | operands, at their offsets | at play |
|---|---|---|---|
| 0 | 2 | none | the end of a frame |
| 4 | 2 | none | the wrap: the next command is at the ring's first byte |
| 8 | 8 | 2 address, a long; 6 value, a word | the value's high byte stored at the address |
| 12 | 8 | 2 address, a long; 6 value, a word | the value stored at the address |
| 16 | 10 | 2 address, a long; 6 value, a long | the value stored at the address |
| 20 | 8 | 2 address, a long; 6 or, a byte; 7 and, a byte | at level 7, the byte at the address read, its bits and the and, or the or, written back |
| 24 | 2 | none | level 7 to the next command 28 |
| 28 | 2 | none | the level back as it was, and the row 0 |
| 32 | 16 | 2 where, a long; 6 shape, a word; 8 first, a long; 12 R, a long | the row of a running handler read, for the commands 36 to 44 after it |
| 36 | 8 | 2 address, a long; 6 value, a word | the value plus the row stored at the address |
| 40 | 10 | 2 address, a long; 6 value, a long | the value plus the row stored at the address |
| 44 | 10 | 2 address, a long; 6 even, a word; 8 odd, a word | the high byte of even or of odd, by the row, stored at the address |
| 48 | 4 | 2 effect, a word | the effect's timer claimed |
| 52 | 4 | 2 effect, a word | the effect's timer restored |
| 56 | 4 + 2n | 2 -6 times n, a word; 4 n words | n chip writes, each word's high byte the register and its low byte the value |
| 60 | 2 | none | the end of the tune |
| 64 | 22 | 2 square, a long; 6 vector, a word; 8 target, a byte; 9 mask, a byte; 10 first, a byte; 11 second, a byte; 12 where, a long; 16 shape, a word; 18 place, a long | a square's start at level 7 |
| 68 | 30 | 2 handler, a long; 6 vector, a word; 8 target, a word; 10 where, a long; 14 shape, a word; 16 first, a long; 20 R, a long; 24 place, a word; 26 loop cell, a word; 28 loop word, a word | a general handler's start at level 7, in a core that reads a row through the program counter |
| 68 | 34 | as 30 bytes, with 24 place, a long; 28 loop cell, a long; 32 loop word, a word | the same, in a core that reads a row through an absolute address |
| 72 | 10 | 2 handler, a long; 6 vector, a word; 8 target, a byte; 9 row, a byte | a start of a source of one row at level 7 |
| 76 | 8 | 2 page, a long; 6 transformation, a byte; 7 fill kind, a byte | the page filled from the transformation, and the row 0 |
| 80 | 24 | 2 where, a long; 6 shape, a word; 8 first, a long; 12 R, a long; 16 F, a long; 20 L, a long | the row of a running handler read as 32 reads it, and F where it is outside F to L, for the commands 36 to 44 after it |
| 84 | 10 | 2 vector, a word; 4 offset, a word; 6 address, a long | a byte of the running handler copied to the address |
| 88 | 16 | 2 vector, a word; 4 handler, a long; 8 running kind, a long; 12 kind, a long | the running source moved to the handler, and the vector aimed at it |
| 92 | 8 | 2 control, a word; 4 mask, a byte; 5 before, a byte; 6 span, a word | the span's commands run where the timer counts, and skipped where it has stopped |
| 96 | 4 | 2 control, a word | the timer's control register read before the row's reset |
| 100 | 4 + 2n | 2 n less 1, a word; 4 n pairs: offset, a byte, and value, a byte | the frame values of copy from frame stored |
| 104 | 10 | 2 from, a long; 6 to, a long | a byte copied |
| 108 | 10 | 2 from, a long; 6 to, a long | a long copied |
| 112 | 12 | 2 from, a long; 6 to, a long; 10 add, a word | a word copied, plus add |
| 116 | 4 + 10n | 2 n less 1, a word; 4 n entries: first, a long; effect, a word; current, a word; row, a word | the first word of each handler of a target of a sync, by the mark of a start |
| 120 | 4 + 16n | as 116, each entry with value, a long; fine, a byte; coarse, a byte | the same, and the voice's frame values |
| 124 | 54 | 2 voices, a byte; 3 writes, a byte; 4 masks, 8 bytes: of each effect its mask, a byte, and its voices, a byte; 12 voices, 42 bytes: of each voice A to C its skip, a word; fine, a long; coarse, a long; fine write, a word; coarse write, a word | the row's syncs, and its writes of R0 to R5 |
| 128 | 8 | 2 effect, a byte; 3 mask, a byte; 4 select, a byte; 5 keep, a byte; 6 control, a word | a select where a start may sync a voice |
| 132 | 18 | 2 handler, a long; 6 skip, a word; 8 control, a word; 10 effect, a byte; 11 voice, a byte; 12 fine, a byte; 13 coarse, a byte; 14 select, a byte; 15 keep, a byte; 16 copy, a byte; 17 0, a byte | the sync at a start, where the command 128 before it found the timer stopped |

A command 56 is the frame's register block, and its n is 0 to 14. Its
first operand is the offset of the n-th write before the end of an
unrolled run of fourteen writes, each `move.w (a1)+,d0` and `movep.w
d0,0(a3)`, 6 bytes: play jumps to that offset and writes the n words to
the chip. A frame whose row sets no register has a command 56 with n 0.

The row of the commands 36 to 44 is that of the last command 32 after the
last command 28, or 0. A command 64 or 68 whose where is 0 starts at
row 0: play skips the operands that read the row, the shape and the long
after it in a command 64, and the shape, first and R in a command 68.

## A frame of commands

A frame is a long, the address of its command 56, then its commands in
the order of the frame procedure (SPEC.md 4.2): the writes of each effect
in turn, a start's window at level 7 among them, then the command 56 of
the register block (step 4), then a command 48 or 52 for each entry of
the claim list at the row (step 5), then the command 0. The frame after
it begins at the next byte. Past a wrap, the frame's long is at the write
index with the command 4 after it, and its commands begin at the ring's
first byte. The long of a frame of the end of the tune alone, a command
60, is 0.

Frame 0 of the kit's `preempt.ymxr` on `YMXR_sndh-buf.bin` is 88 bytes,
as the advance appends it in the rig's emulated 68000, with the ring at
$70100. It starts a square on Timer A:

| offset | bytes | command | what it does at play |
|---|---|---|---|
| 0 | `0007 013a` | the long, $7013A: the command 56 at offset 58 | none |
| 4 | `0014 ffff fa19 00f0` | 20, TACR, or $00, and $F0 | stops Timer A |
| 12 | `0008 ffff fa0b df00` | 8, IPRA, $DF | clears Timer A's pending bit |
| 20 | `0040 0000 429e 0134 088d 0d80 0000 0000 0000 0000 0000` | 64, the square handler, at $429E in the rig, the vector $134, target $08, mask $8D, first $0D, second $80, where 0 | starts the square at row 0, its value $0D, and writes its address to Timer A's vector |
| 42 | `0008 ffff fa1f 3c00` | 8, TADR, $3C | sets Timer A's count |
| 50 | `0008 ffff fa19 0400` | 8, TACR, $04 | starts Timer A |
| 58 | `0038 ffb8 0040 0181 0230 0382 0420 0583 0680 0b00 0c00 098c 0a8b 07f8` | 56, n 12 | writes R0, R1, R2, R3, R4, R5, R6, R11, R12, R9, R10 and R7 |
| 86 | `0000` | 0 | ends the frame |

Frame 1, at offset 88, sets Timer A's count and five registers, 28
bytes:

| offset | bytes | command |
|---|---|---|
| 88 | `0007 0164` | the long, $70164: the command 56 at offset 100 |
| 92 | `0008 ffff fa1f 3d00` | 8, TADR, $3D |
| 100 | `0038 ffe2 0041 0231 0421 0681 0b03` | 56, n 5: R0, R2, R4, R6 and R11 |
| 114 | `0000` | 0 |

## The host's side

A host drives a buffered SNDH file as any SNDH file (BINARIES.md 5.4),
with two additions at init and a fourth call:

1. Write the ring's header: the address, the bytes, and 0 to the rest.
2. Call init with `d0.w` the subtune, `d1.l` and `d2.l` both `YMXR`,
   $594D5852, and `a4` the header. Init keeps every register but `a0`,
   and returns in `a0` the address of the advance (BINARIES.md 2.7 step
   8). Init leaves the ring empty.
3. Call play at the rate of the clock tag, from the VBL or Timer C, as
   for any SNDH file.
4. Call the advance from the main loop, outside the play call, with
   `d0.w` the most frames to append, 0 for as many as the ring has room
   for. It returns `d0.l`, the frames it appended, and keeps every other
   register. It returns 0 where the state byte has bit 0 clear, where the
   tune has ended, where the next frame is left to play, and where the
   ring is full at the call.
5. Call exit at the end. Exit empties the ring, and so does init of
   another subtune.

A play call can interrupt the advance at any instruction: the busy byte
records where the advance is, and play reads it to select between
executing a frame of commands, running the frame itself, and returning
(BINARIES.md 2.12). The advance is not reentrant: a host calls it from
the main loop alone, never from the play interrupt.

A host that calls the advance once a frame with `d0.w` 0 keeps the ring
full; a host with a slack frame now and then can call it less often with
a larger ring. The ring's frames are the frames of latency between the
advance and the chip, and a subtune change or exit discards them.

## The register block of the next frame

A host that writes a voice of the chip itself, a sound effect on one
voice among them, changes the player's writes of that voice before they
reach the chip. Where the read index and the write index differ, the
long at the ring's first byte plus the read index is the address of the
register block of the frame the next play call executes: the command
56, the word -6 times n, then n words, each a register in its high byte
and a value in its low byte (BINARIES.md 2.12). In the interrupt that
calls play, before the call:

1. Read the read index and the write index; where they are equal, the
   next play call runs a frame itself, and its writes reach the chip as
   it makes them.
2. Read the long at the ring's first byte plus the read index; where it
   is 0, the frame is the end of the tune.
3. For each word of the block whose register is one of the voice's,
   write the host's value to its low byte: for voice A, R0 and R1, the
   period, and R8, the volume. In a word of R7, write the voice's bits of
   the mixer.
4. Call play, which writes the block as changed.

A register the row does not set has no word in the block, and the chip
keeps the value the host wrote last. The host writes the voice's
registers the row does not set at any point of the frame, R7 among them
with the mixer bits of the other voices as the player wrote them last.
The noise period and the envelope, R6 and R11 to R13, are shared by the
three voices, and an effect's timer writes the chip from its tick: a
voice the host writes uses neither.

## A program

`ymxr-prg -fill[N]` puts a ring of N bytes, 8,192 by default, in the
program's BSS, and `-fillNf` a ring of N frames (tools.md 13.1). The
stub passes the ring's header to init and calls the advance with `d0.w` 0
from its key loop, which fills the ring between the play calls
(BINARIES.md 4.6 step 4, 4.11). A program without `-fill` on a buffered
core plays through the workspace's ring of one frame.

## Timing

Play writes the operands and timers of a frame the advance ran earlier
in the frame than the core without the ring. A tick that comes between
the two points reads the row after a start on one core and the row before
it on the other: each frame's chip writes are the same, and a tick's
writes can land in the frame before or after. Both orders are within
SPEC.md 4.2.1, under which a tick falls between any two operations of a
frame.

## A period multiple

`-periodQ` with Q 2 or 4 packs the tables at a period of Q times the
column count, so a column refills every Q periods (tools.md 4.10). Under
`-buffered` the refills run in the advance, and the play call is the
same as at a Q of 1. At a Q of 4 on Synergy Credits the advance is 2,088
cycles on average against 2,379, and 8,508 at most against 5,140
(performance.md, A period multiple).

## Tests

The rig of tools.md 17.1 has three modes for the buffered core:

| mode | what it checks |
|---|---|
| `-advance` | in the emulated 68000, on the kit and the corpus, that the advance leaves the chip, the MFP, the vectors and the handlers as they are, that each buffered play call writes the chip and the MFP as the core without the ring does, and that each frame's commands are `FRAME_MAX` bytes or fewer |
| `-ring` | under Hatari, through `ymxr-prg -vbl`, the chip and MFP writes of the buffered core against the core without the ring, with the workspace's ring, with `-fill`, and with a ring that wraps at each frame |
| `-split` | the cycles of the advance and of the two play calls, for performance.md |
