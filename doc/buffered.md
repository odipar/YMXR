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
descriptor records `FRAME_MAX`, the most bytes of one frame's commands
(BINARIES.md 2.2).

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
2.12 lists them:

- every frame of a tune whose effects byte sets bit 7, which copies from
  frame, or which syncs a voice;
- in a core with the deferred start or the lookup, a frame with a start
  pending, or whose row sets the target, source, control, mapping or cut
  column of an effect the tune runs.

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
under two fifths of the call without the ring: 1,748 cycles against 4,586
on Synergy Credits.

![Figure 2: a frame on average on the eleven tunes, the play call without the ring against the buffered play call and the advance](buffered/2-frame-on-average.svg)

The buffered core moves the work out of the play call; it does not
remove it. A frame on average costs more in all, the buffered play call
and the advance together, than the call without the ring: 645 and 2,539
cycles against 1,959 on Synergy Credits. The advance appends each write
as a command where the core without the ring writes with one
instruction, and play then executes the command.

![Figure 3: the play call on average on seven tunes of the conformance kit, without the ring and on the buffered core](buffered/3-left-to-play.svg)

On a tune whose frames are left to play, the buffered play call runs the
frames itself and costs more than the call without the ring: 4,786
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
room to the end is under `FRAME_MAX` + 2, the advance writes the command
of the wrap and puts the frame at the ring's first byte. A ring of N
frames is N times `FRAME_MAX` and 2 bytes (`-fillNf`, tools.md 13.1).

Without a ring, init uses one in the workspace of `FRAME_MAX` + 4 bytes,
room for one frame.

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
same as at a Q of 1. At a Q of 4 on Synergy Credits the advance is 2,248
cycles on average against 2,539, and 8,668 at most against 5,300
(performance.md, A period multiple).

## Tests

The rig of tools.md 17.1 has three modes for the buffered core:

| mode | what it checks |
|---|---|
| `-advance` | in the emulated 68000, on the kit and the corpus, that the advance leaves the chip, the MFP, the vectors and the handlers as they are, that each buffered play call writes the chip and the MFP as the core without the ring does, and that each frame's commands are `FRAME_MAX` bytes or fewer |
| `-ring` | under Hatari, through `ymxr-prg -vbl`, the chip and MFP writes of the buffered core against the core without the ring, with the workspace's ring, with `-fill`, and with a ring that wraps at each frame |
| `-split` | the cycles of the advance and of the two play calls, for performance.md |
