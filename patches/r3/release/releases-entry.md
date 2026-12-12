### 0.38.0, 2026-12-12

<https://github.com/odipar/YMXR/releases/tag/v0.38.0>, built from the
commit tagged `v0.38.0`.

A buffered core of a ring of slots (#473), in place of the ring of frame
commands. The advance runs every frame, the frame procedure, DTX's advance
and a model of the ticks, and writes it into a slot of the ring: the
frame's register block and the 68000 code of its other writes. Play runs
the slot's code and writes the block to the chip. A write that depends on
the timers at play is code that reads them as play runs it, where 0.33.0
to 0.37.0 left a frame that reads the timers or the vectors to play. An
event the model puts within G MFP cycles of a frame's start gets a test at
the head of that frame's code. A recut while a start is pending appends an
entry, and the next advance replays it: on the rig's tune of two such
recuts in a frame, that frame is about 5,100 cycles over the call without
the ring, within the bound of `-split` at most, 5,287, and about 13,800
without the entry. The ring's header is 24 bytes, with L, the time from
one play call to the next, at 16 and G at 22 (BINARIES.md 2.12,
buffered.md). `FRAME_MAX`, the bytes of a slot, is 600, 632 with the
deferred start, and 1,116 to 1,508 with the lookup. `YMXR_sndh-buf.bin` is
3,376 bytes larger than `YMXR_sndh.bin`. The sixty-four cores without the
ring are 0.37.0's, byte for byte, and so is an SNDH file of one.

The program stub, version 4, and 5 for mixed rates, writes L and the
subtune's G into the ring's header before each init, and `ymxr-prg` and
`ymxs-to-prg` write G of each subtune into the program: 0, 102 or 506 MFP
cycles (BINARIES.md 4.11). On a buffered core Timer C counts each frame as
a whole number of MFP cycles, the nearest to the rate: 28,000 at 88 Hz
(BINARIES.md 4.10). A program on a buffered core has a ring 4 frames ahead
with `-fill` and without it. `-buffered` with `-carried`, an error in
0.37.0, writes the whole buffered core. A warning of the tools for a
subtune whose reads the model answers otherwise is left to a later
version; the rig's `-ticked` lists such reads. A program of a core without
the ring is 96 bytes larger, 72 for mixed rates: the stub's code that
writes the header.

On Synergy Credits the buffered play call is 418 cycles on average against
593 in 0.37.0, and 1,044 at most against 1,696; the advance is 2,159 on
average against 2,379. On the seven tunes of the kit, of which 0.37.0 left
1,316 to 3,000 frames of 3,000 to play, the buffered play call is under
the call without the ring on average and at most: on `sync` 493 cycles on
average against 4,884 in 0.37.0 and 4,248 without the ring
(performance.md, A buffered core). A tune within 100 cycles past the bound
of `-split` counts as within it (#473, decision 21): `copy-from-frame` is
73 cycles past it on average.

