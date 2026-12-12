The buffered player of #456 (0.33.0 to 0.37.0, PR #472 and the unmerged
parts after it) is to be built again from 2628548 (Release 0.32.0, before
`-buffered`). This issue is the design, for review before any code.

## Requirements

Against the player without the ring, the plain player:

1. The advance call does most or all of the work of a frame and appends
   the frame to the ring. It does not read or write a register of the
   YM2149 or the MFP.
2. The play call executes one frame of the ring and makes every write to
   the YM2149 and the MFP.
3. The advance and the play call together cost close to the plain
   player's call, with a small overhead.
4. The play call runs the advance only where the ring is empty, and the
   ring is never empty while a tune plays.
5. The plain player's cycles and fidelity stay as they are: its writes,
   their order, and the cycles between the timed writes of a sync (SPEC.md
   1.12), the square's in particular. The plain player may change to share
   code with the buffered one where its writes stay the same and its
   cycles stay the same or within a slight margin.
6. Code for the buffered player alone is allowed. Code of the plain player
   is used again where it fits, which is preferred and not required.
7. Lessons of the first implementation apply where they meet these
   requirements, which lead.
8. The buffered player writes the YM2149 as close to the plain player as
   the split allows: the same values in the same order, at the times of
   the play call and the ticks. The split moves when a frame's writes
   happen, so on an ST the match is close, not exact.

The plain player at 2628548 is the reference from here on, for the
buffered player's writes and for a later plain player.

## Measurements of the first implementation

- Cores without the lookup or the deferred start, the eleven tunes under
  `ym/test` (performance.md at 0.37.0, `-split`, no tick fired): the play
  call costs 230 to 593 cycles on average and the advance 1,426 to 2,379,
  against 1,086 to 1,959 for the plain player. The two together are 1.45
  to 1.57 times the plain player on each tune.
- Cores with the deferred start, a scratch build of part 3b on the stress
  tune deferall (`-defer`, 400 frames, no tick fired): the advance costs
  48,898 cycles a frame against 5,101 for the plain player. About 32,500
  of them maintain the worlds, the copies of an effect's record for each
  outcome of a check the advance cannot resolve, although most frames have
  2 or 3 worlds on one effect.

The causes:

- Each write of the frame procedure became a command: a code, an address
  and a value, appended by the advance, then read, dispatched and written
  by the play call. A frame adds fixed costs: its long, the register
  block's head and the write index.
- The frame procedure reads state the ticks change between frames: the
  running handler through the vector, the running source's place, a
  square's half, and whether a timer counts. Each such read became a
  command that reads at play, or for the deferred start a set of worlds.
- The switch put about 90 paths of the shared frame procedure under
  conditions, across 32 buffered cores.

## Design

### The advance and the play call

- The advance runs the frame procedure, DTX's advance and the model below.
  Where the plain frame reads the chip, the MFP, a vector or a handler
  operand, the advance reads the model or appends a read at play (below).
  It appends the frame's writes to the ring.
- The play call executes the frame's writes in order, then writes the
  report (below).
- A claim saves the host's vector and MFP registers before it writes them
  (SPEC.md 3.6, 4.1.1). The play call makes the claim: this read of the MFP
  is at play.

### What the frame writes

A tick reads the chip's registers, the MFP, its vector, its handler's code
and operands, the source rows, the frame values of copy from frame (3.1.7)
and the pages of the lookup (1.10). The frame has every write of the plain
frame to these, and the play call executes them:

- the chip and the MFP;
- a vector, and a handler's code and operands, a deferred start's hook
  and installer included;
- the frame values of copy from frame, written at play from the frame;
- a page of the lookup in use.

The advance writes the workspace, and memory no tick reads until a write
of the frame aims a handler at it. A page that a start or a remap fills
(the fallback page of a transformation that init leaves out, 1.10) is
filled by the play call (decision 7): the advance picks the page as the
plain frame does and appends the call of a writer with the page, the
transformation and the fill's kind. The play calls run in the frames'
order, so the page is the one the plain frame fills, and a tick reads
another page until the frame aims a handler at it.

### What the frame reads back

The plain frame reads state the ticks change between frames. Where only
the frame's writes depend on the read, the play call makes it, as the
plain player does, and writes one of the values the advance prepared.
Where the frames after it depend on the read as well, the advance computes
the answer from the tick model below, since it prepares those frames
before the play call of the frame that reads.

| what the plain frame reads | the plain player's read | the buffered player |
|---|---|---|
| the place of the running source, at a start with bit 5 of K at 0 (1.8.4) | the handler's place operand | the play call reads the operand and writes the start's place, in the level-7 window of the start |
| a square's half | `SQ_VAL` in the square's handler | the play call reads it and writes one of two values the advance prepared |
| the select bits of the other timer, at a write of the control register of timers C and D | the control register | the play call writes the register by a read-modify-write |
| whether a timer counts at a recut | the timer's control register | the play call reads it in the recut's window and writes the recut where the timer counts, as the plain frame does (decision 18) |
| whether a timer counts: a remap, a sync's busy voices, copy from frame, the arming of a deferred start | the timer's control register | the model: the select in the effect's record, which the advance writes at a select and sets to 0 at a stop and a claim; a sync at a start reads a reset in the row as a stop; stage 3 sets it to 0 at the tick where a source that plays once ends |
| the running handler: a deferred start, a cut, a recut, a place's reset | the vector | the model: the handler the last start, or the tick that performed a deferred start, aimed the vector at |
| a deferred start performed (4.8) | the vector against the armed handler | the model: the tick at which the place reaches the last row of the running cut |

### A sync

A sync's writes keep their cycles (SPEC.md 1.12.3): the play call runs the
plain player's timed sequence of 2628548, at level 7, with the same gaps
between writes, and the advance computes its operands, its voices and its
pads. Whether another effect's timer writes the voice is read from the
model, as the plain player reads it from the control register and the
running target. The advance appends the call of a writer with the values
after it:

- The frame's sync: for each voice the pads to leave out, the coarse
  register and value and the fine register and value, then -1. In one
  window the writer runs the plain sequence for each voice. The writes of
  the voices the sync leaves out are words of the register block.
- A sync at a start: the handler, the pads, the timer's control register,
  the fine register, the select and the other timer's bits, 0 where the
  register is the timer's alone. The writer reads the row at the handler's
  two places, then in one window writes the select and, after the plain
  player's wait, the voice's sync.
- A start of a handler of a target of a sync: the values of the several
  columns' writer for two columns, then the displacement of the sync
  length and the fine register. In the same window the writer writes the
  handler's sync operands.
- The first words of the handlers of a target of a sync: for each the
  address of its first word, the word and the row length's word, then a
  long of 0.

### The tick model

A timer's period is its prescaler times its data, in cycles of the MFP's
2,457,600 Hz clock, and a frame is the time between two play calls, at
first that clock over the tune's rate: 49,152 cycles at 50 Hz (decision
4). The model follows each source whose end is an event: a source that
plays once, a cut's source, and the running source of an armed start
(decision 8). For each it keeps the time of its next tick and the time of
the tick at which the place reaches the last row of the running cut; for
every other timer the select in the effect's record is whether it counts.
Each advance subtracts the frame's length from the time to the earliest
event (decision 10); where that time passes within the frame, the event is
in the frame: a pending start performed, or a source that plays once
ended, whose timer then reads as stopped. The cost is a test in every
frame, and a few operations for each start of a followed source and each
event.

Following is the model at the advance: the halt of a source that plays
once, started with a reset, at its start and its rows times its period,
counted in frames. The 68000 computes the model neither at init nor from
row to row (decision 15), and following is the only model (decision 17).

The rig fires ticks at the nominal rates, and the model counts the same
ticks: a rig check fails a run where the model's count for a frame
differs from the ticks the rig fired on a followed timer, or where the
select in an effect's record differs from the rig's timer. The rig's
timers follow the MFP (decision 9).

On an ST the VBL and the MFP run on separate clocks, a host may call the
play call at a rate other than the tune's, and an interrupt delays a call
by a varying number of cycles, so the model's phase drifts from the
timer's. The play call writes a report each frame: the place of each
followed source, read from its handler in memory, and the count of its
timer, read from its data register. From the places and the
model's tick count the advance counts the ticks since the last report,
and from the counts the phase within a tick, so it measures the time
between the last two play calls to the prescaler of the timer. It keeps a
mean of that time as the frame's length, and sets each timer's phase from
the report of the last frame played. The error is then the variation of
the play call's time over the frames in the ring. Where the play
call read the place of a start, the model's place of that source may
differ from the chip's by a tick until the report of that frame reaches
the advance, and the advance counts an event of that source in those
frames as near the start of a frame (below).

### An event near the start of a frame

The plain player reads, at the frame and at level 7, whether a tick has
performed a pending start (the vector against the armed handler) and
whether a timer counts (its control register), and acts on what the ticks
did up to that point: a tick may fall on either side of the frame (SPEC.md
4.2.1), and the plain player follows the side it fell on. The advance
prepares a frame up to four frames before its play call and computes the
same two answers from the tick model. Far from the frame's start the answer
is the chip's. Within G MFP cycles of it the answer may differ from the
chip's on an ST, since the VBL and the MFP run on separate clocks and an
interrupt delays the play call by a varying number of cycles. A frame
prepared with the other answer writes the operands of the handler it
counts as running while the other one runs, and that effect plays wrong
until its next start. The answer sets more than the frame that reads it:
the effect's record, the timer's rate and the running handler, from which
the advance prepares the frames after it. A read at play alone leaves
those frames prepared for one answer, so the advance continues only once
the answer is certain at play. For one event the chance is about G over the frame's
length, 49,152 MFP cycles at 50 Hz, and it matters only where that frame
reads the state. In the rig the ticks fall at the model's times, between
play calls, so G is 0 there.

Where the model puts an event within G MFP cycles of a frame's start,
before or after it, three ways keep the frame and the chip consistent
(decision 1):

- A. The model's outcome, made true at play. The advance counts such an
  event as before the frame. The frame then has a test of the event: where
  the tick has not yet performed the pending start, the play call performs
  it, as the tick's installer does; where a source that plays once still
  counts, the play call stops its timer. The event then happens up to G
  cycles early, as on a plain player whose tick fell up to G cycles
  earlier. A frame without such an event has no test, and the model never
  has a second record.
- B. Both outcomes. The frame has the effect's operations for each
  outcome, behind a test at play of the vector or the control register,
  and each later frame has them for each outcome until the report of that
  frame reaches the advance: at most two records of the effect, for at
  most the frames in the ring. The writes follow the chip's timing, at the
  cost of a second pass of the effect's row in those frames, as with the
  worlds of the first implementation.
- C. The play call waits for the tick. The advance counts such an event as
  before the frame, as in A, and the frame has the same test. Where the
  tick has not yet performed the event, the play call repeats the test,
  with interrupts at the host's level, until the tick performs it, then
  executes the frame. The tick writes the chip as on the plain player, and
  the frame's writes come up to 2G MFP cycles later: the outcome is the
  plain player's for a VBL that much later. Where the tick cannot fire
  during the play call, as where the host calls the play call from an
  interrupt of the MFP above the timer's, or past a bound of the core, the
  play call performs the event as A does.

Decision 1: C, with A past its bound, under requirement 8. G is a
figure of each tune, which the tools compute from the handlers the tune
runs and record with it (decision 12): at least the variation of the
play call's time over the frames in the ring. Under Hatari it is 50 to
102 MFP cycles from the VBL or Timer C, and 506 in a tune whose handler
syncs a voice. In the rig the ticks fall at the model's times, and G at 0
leaves no event to move.

### The frame

Requirement 3 sets the format: the play call runs a frame at a cost near
the plain player's writes, and the advance appends a write at a cost near
one store. A frame is a slot of the ring, `FRAME_MAX` bytes:

| Offset | Bytes | Field |
|---|---|---|
| 0 | 4 | the address of the register block, which init writes; 0 in the frame of the end of the tune |
| 4 | 32 | the register block as 0.36.0 has it: the word 56, the word -6 times n, and room for 14 words |
| 36 | 2 | the index of the next slot, which init writes |
| 38 | | the 68000 code of the frame's other writes, which ends in `jmp (a5)` |

- The advance emits a write to an MFP register as one instruction with the
  value as an immediate: `move.b #v,abs.w`, and `andi.b #v,abs.w` where a
  stop clears bits of a control register. A place's reset is `move.x
  #v,d16(a1)` after a `lea` of the handler inside a level-7 window, or
  `move.x #v,abs.l` where the frame writes one operand of a handler.
- A start is `jsr d16(a4)`, the call of a writer of the play call, with
  the start's values after the call. A writer pops the address of the
  values, opens a level-7 window, writes the values into the handler,
  aims the vector at it, closes the window and returns past the values.
  Four writers cover the shapes: the general handler; a square; the
  handler of one row; and one writer for the handlers of two and three
  columns and the counted handlers, whose columns' register and place
  operands are a fixed distance apart.
- The values of a start: the handler's address, each column's register,
  place at row 0 and loop cell, the loop word, the offset of the last
  row's place and that place where the handler counts, and the vector's
  word address. The several columns' writer writes column k's register
  and place k times a fixed distance into the handler, and its loop cell
  k cells past the first cell, whose offset in the handler is one of the
  values.
- The play call runs the code with a4 the core's first byte and a5 the
  address after it, writes the block with a jump into the plain player's
  unrolled writes, and moves the read index to the next slot.
- A frame's fixed costs are the read index against the write index, the
  jump into the code and back, the jump into the writes, and the next
  slot's index.

### The reads at play

- The place of a start with bit 5 of K at 0. The general handler's, a
  square's and the several columns' writers each have two entries: the
  first reads the row the running handler's place is at, out of the
  running handler, R and the place at row 0 after the call, or a square's
  half, bit 7 of its value; the second writes the source from row 0, for
  a start with bit 5 at 1 or after a source of one row.
- The control register of timers C and D: the call of a writer with the
  mask of the other timer's bits and the select after it, which reads,
  masks and writes the register inside a window.
- At a sync at a start, the row at the two places of the handler of a
  target of a sync: the writer reads it before its window.
- With the lookup, a start through a transformation with bit 5 of K at 0
  reads the row as the starts above do, and a remap's move between the
  handler of the identity and the lookup's reads the running places and
  loop cells in its window; a square's remap reads its half there.
- Stages 2 to 4 add the tests of decision 1, the claim's saves and the
  report.

### The size of a frame

`FRAME_MAX` is 548 bytes: 38 before the code; each of the four effects'
longest path, a stop (12 bytes), a start of a counted source of three
columns under `YMXR_PCREL=0` that reads the row at play (62), a count (6)
and a select (6), or in a tune that syncs a voice a sync at a start in the
select's place (16); the first words of four handlers of a target of a
sync (40); the frame's sync of three voices (36); eight entries of the
claim list (6 each); and the last instruction (2). The largest frame of
the tunes of stage 1 and of the syncs is 308 bytes under `YMXR_PCREL=0`
and 268 bytes otherwise (`-advance`).

With the lookup in (`YMXR_MAP=1`), an effect's longest path is a remap in
a row that resets the place: the fill (10 bytes), the write of the page
byte (8), the move (18) and the reset of three columns, so `FRAME_MAX` is
596 bytes, and 620 under `YMXR_PCREL=0`. Each core without the lookup
keeps 548.

### The register block and sound effects

A host that plays sound effects over a tune changes the frame's register
writes before the play call executes the frame (#451). As in 0.36.0, the
frame's first long is the address of its register block, so the host finds
the block without reading the frame's other writes. The block's layout is
decision 6:

- A. As 0.36.0, with room for 14 words: the count, then a word for each
  register the frame writes, the register in the high byte, which the play
  call writes with a jump into the unrolled writes. The count is -6 times
  the words. A host replaces a value in place, or adds a register with a
  word after the last and 6 subtracted from the count.
- B. A mask, then a byte for each of the 14 registers in SPEC.md 4.4 order.
  A host sets a register's bit and its byte, and the play call tests each
  bit, at a cost of a test a register in every frame.

Decision 6: A. The play call's cost stays at the unrolled writes', and
the room costs 28 bytes a frame of the ring. The writes of a sync are outside
the block, at their place in the frame, and a tick writes the chip from its
handler: for a voice an effect's timer writes, the timer callbacks of
0.32.0 (`-cb` cores) run after each tick.

### The code

- A plain core assembles byte for byte as at 2628548 where the shared
  frame procedure expands without the switch. Where a shared path
  changes, the core's writes, their order and a sync's gaps stay as at
  2628548, and `-split` measures its cycles against 0.32.0 within
  decision 3's margin.
- The model, the tick model, the frame's writer and the play call are new
  code of the buffered cores.
- The buffered cores are twins of the 32 cores without the lean tick, as
  at 0.33.0, with `-buf` before `.bin`: 8 in stage 1, the cores without
  the deferred start and the lookup.
- The host interface of 0.33.0 stays: the ring's header, the advance's
  address returned by SNDH init, the library's jump table entry at +12,
  the busy byte, and the play call's frame on an empty ring.

## Checks in the rig, one a requirement

1. `-advance` and `-ticked` fail a run where an advance reads or writes
   `$FFFF8800` to `$FFFF8803` or `$FFFFFA00` to `$FFFFFA3F`.
2. `-ticked`, with G at 0: each play call and each tick write the chip
   and the MFP as the plain core assembled from 2628548 does, and the
   cycles between the writes of each sync are those of that core. With the
   ST's G, the rig reports each event moved and each frame whose writes
   differ from that core's. Each frame's first long is the address of its
   register block, and a value the rig writes into the block reaches the
   chip at play.
3. `-split`: the advance and the play call against the plain call, on
   average and at most, on the eleven tunes and the kit, against decision
   2's bound, with F measured on the frames without code and without a
   register write.
4. `-ticked` counts the frames played with the ring empty: 0 on every
   tune, the corpus included, with the advance called once a frame and a
   ring of 4 frames, and in a second run called every other frame for 2
   frames (decision 5).
5. Every plain core byte for byte against 2628548; a core whose shared
   path changed writes as the core of 2628548 does under `-ticked`, with
   the same gaps in each sync, and costs within decision 3's margin under
   `-split`.

The tick model has the count check above, under `-ticked`.

## Stages

1. The frame's format and the play call on the 8 cores without the
   deferred start and the lookup, for tunes without a cut, copy from frame
   or a sync, with the reads at play these tunes use: the place, a
   square's half and the control register of timers C and D. Checks 1 to
   5. A review follows where check 3 misses the bound.
2. The state the frames write into the model: select bits, vectors and
   banks; then the lookup, cuts, copy from frame and syncs.
3. The tick model and the report: the frame's length measured from the
   counts (the rig reads a timer's data register as its
   count at the read), and a source that plays once.
4. The deferred start, and events near the start of a frame (decision 1).
5. The tools in Java and Go, BINARIES.md 2.12, tools.md, performance.md,
   and a release.

## Decisions

1. Settled: C, the play call waits for the tick, and performs the event
   as A does where the tick cannot fire during the play call or past the
   bound of the core. The ST's G is measured in stage 3.
2. Settled: the advance and the play call together within F + 25% of
   the plain call on average, and within F + 40% at most, on the eleven
   tunes and the kit. F is the cost over the plain call of a frame without
   code and without a register write, which `-split` measures: 370 cycles
   in stage 1. A relative bound alone misses on every tune whose plain
   call costs less than four times F (the review of stage 1).
3. Settled: where a shared path changes, the plain cores within 3% of
   2628548 on average under `-split`, with their writes and a sync's gaps
   as at 2628548.
4. Settled: the advance measures the frame's length from the counts of
   the followed timers in each report, starting at the frame's length the
   host writes (decision 11).
5. Settled: the rig calls the advance once a frame with a ring of 4
   frames, and in a second run every other frame for 2 frames.
6. Settled: A, the register block as 0.36.0 has it with room for 14 words.
7. Settled: the play call fills a fallback page of the lookup, so the
   page area, BINARIES.md and the tools are as at 2628548. A frame that
   fills costs its play call the fill's 374 to 2228 cycles. The
   alternative, a fallback page for each frame of the ring filled at the
   advance, needs 3 more pages for the rig's ring for each effect that
   fills, and init then fills 3 fewer pages of the tune's list.
8. Settled: the tick model follows the sources whose end is an event,
   and the select in the effect's record is whether every other timer
   counts. Counting the ticks of each running timer in each frame costs
   30 to 60 cycles a timer, which puts four-timers past decision 2's
   bound under `YMXR_PCREL=0` by 70 cycles or more.
9. Settled: the rig's timers follow the MFP where they differed from it: a
   select after a stop resumes from the count the stop left (after a halt
   at a tick, the count reloaded from the data register), and a select
   written to a running timer keeps its count. The plain and the buffered
   core run under the same timers. Hatari 2.6.1 counts a whole period of
   the count of the timer's last start at the new prescaler after a
   select written to a running timer.
10. Settled: the advance of every tune makes the test of the next event,
    so F has its cost, and the advance keeps the test as short as it
    can. Made only in the tunes with a followed source, it puts
    four-timers past the bound under `YMXR_PCREL=0`.
11. Settled: the host writes the frame's length into the ring's header,
    in MFP cycles with a fraction of 16 bits, before the init of each
    subtune; 0 there is 2,457,600 over the tune's rate. A VBL is 49,100.2
    MFP cycles on a PAL machine under Hatari, 0.1% short of 50 Hz's. The
    host interface of 0.33.0 gains the field.
12. Settled: the tools compute G of each subtune from the handlers it
    runs and record it with the subtune.
13. Settled: the play call reads the report at its entry, before the
    frame's code, every fourth frame, from the followed timers; the
    frame's length keeps a fraction of 16 bits. Read after the frame's
    code, the report adds up to 664 MFP cycles to G.
14. Replaced by decision 17: for each subtune whose rows the model tracks (a source that
    plays once started without a reset, or its timer changed without a
    start), the tools run the model over the subtune at its nominal frame
    length and write, in a buffered build, the timer schedule: extra DTX
    columns of the subtune's frames: the select of each effect each frame reads, and for
    a change the frames from its timer's last restart and its distance
    from the frame's start, from which the 68000 corrects it for the
    frame's length the host writes (decision 11). A change the correction
    leaves within its error and G of a frame's start plays as an event
    near the start of a frame (decision 1). The advance reads the columns
    with the frame's rows, so DTX spreads their cost over the frames.
    The tools write the columns only for a subtune and an effect where the
    model's answer at a read differs from the answer of the followed
    sources of pass 3a, which every other subtune plays as before, and
    record the margin of each read to the nearest tick that changes it. An exact update of a row at the advance costs 600 to 2,400
    cycles in the row's frame against 130 to 360 a frame the bound leaves
    those tunes. A buffered build of a subtune whose timers at the loop
    differ from the pass before is an error of the tools.
15. Settled: the model at the advance from row to row, and the scan of a
    subtune's rows at init that selects it, are removed from the 68000:
    in pass 3e they cost 6.6 to 22.4 million cycles at init. Following
    uses the frame length the host writes; a subtune with a schedule
    plays it at every host length.
16. Settled: a buffered build of a tune whose rate the program stub
    plays from the 200 Hz Timer C and its accumulator (no multiple of
    the rate up to 400 Hz is an exact count) plays from Timer C at the
    whole frame length nearest the tune's, and the tools write that
    length into the ring's header: 28,000 MFP cycles at 88 Hz, 0.26%
    slow, and within 0.41% at every such rate up to 400 Hz. Under the
    accumulator, play calls come up to 11,892 cycles off the frame's
    length, and following answers 14.5% of sources wrong at 88 Hz. A
    plain build keeps the accumulator. The stub's ring header grows to
    24 bytes in stage 5: the core reads the length at 16 and 20.
17. Settled: the buffered core plays every subtune with following alone,
    without a timer schedule. A buffered build of a subtune where
    following answers a read otherwise is not an error: the tools print
    a warning that names the subtune and the frames of those reads.
    Following answers as the plain player does at every read of the real
    tunes measured: the 555 of the corpus, the 18 demo songs of RhYMe,
    square-sync and two other songs, more than 100,000 reads. Of the 14
    test tunes where it answers a read otherwise, 2 write the chip
    otherwise, both at a deferred start, which stage 4's rules answer:
    a note left out, and a voice 46 cents flat for 80 ms. Rendered and
    heard, the note left out is audible and the flat voice is not. The
    design of the timer schedule remains on the branch buffered-473-notes.
18. Settled: a recut reads at play whether its timer counts. The
    recut's writer reads the control register inside its window and
    leaves the handler as it is where the timer is stopped, as the plain
    frame does. For a source that following follows, the advance records
    the recut's frame and cut in the effect's record, and computes the
    halt from them at the first later read of the select that sets later
    frames: a remap, a sync's busy voices, a write of the control register
    of timers C and D, copy from frame, a place's reset under a cut, or
    the arming of a deferred start. This replaces rule 2 of stage 2c, the
    halt computed again after each recut. On x1, a test tune that recuts
    a followed source in a loop, that rule leaves the average 119 cycles
    past decision 2's bound after its cost pass; the recut at play
    measures 161 cycles within without the record of the recuts, and an
    estimate with it is 153 within. About 40 cycles a recut move to the
    play call.
19. Settled: the method of decision 18 applies to every event of
    following. A read whose answer sets the frame's writes alone moves to
    play, as the plain frame reads it: whether a deferred start has
    switched (the vector against the armed handler), a deferred start on
    a stopped timer, copy from frame, a sync's row length, and the
    windows of a recut or a remap while a start is pending. The list of
    decision 18 also records a start of a followed source and an arming,
    and the readers that set later frames resolve it. The halt of a
    source that plays once is computed at its first read instead of
    after each start: in Dopaminehufter 758 of 792 followed starts end
    unread. The switch of a deferred start is computed at a read or in
    the next advance whose frame has no arming, start or recut, since its
    first reader, the next arming, is the heaviest frame in 14 of 15 test
    cases; the record switches at the next row that reads it. The halt is
    no longer an event of decisions 8 and 10, and the test in every frame
    remains. Decision 1's wait remains where a resolve sets a frame's
    writes within G of a tick. On the test tunes, partly estimated:
    two-timers 772 to 671 cycles over on average against 702 allowed,
    and the worst frames of the three deferred cases past the bound
    within it.
20. Settled: the order of the remaining work. First every event of the
    test tunes and the kit plays as the plain player in the rig, at a
    cost near the cost before decision 19. Then decision 2's bound on the
    eleven tunes and the kit, measured with `-split` on the finished
    tree. Then the cost of the test tunes made for a single event, past
    the bound today: z1 to z4, the cut tunes and the deferred cases.
21. Settled: a difference of about 100 cycles or less is not a finding.
    A tune within about 100 cycles of decision 2's bound counts as
    within, and a change that moves a frame's cost by less than that is
    neither a saving nor a regression.
22. Settled: stage 5 puts #473 onto main. main's buffered 68k and rig
    are replaced by #473's; `-periodQ`, #468 and the tool code of the
    first implementation remain.
23. Settled: the tools accept `-buffered` with `-carried`.
24. Settled: the first release of the buffered player leaves out
    decision 17's warning. The tools have no model of the ticks, and a
    port of following and of the plain player's timers to Java and Go
    is a separate task after the release. Until then the rig's -ticked
    run reports a read that following answers otherwise, and tools.md
    and buffered.md describe that check.

## The first implementation

PR #472 and the unmerged parts 3a and 3b are left as they are until this
design is settled. This design keeps their host interface, the rig's
`-advance`, `-ticked` and `-split`, and the tools' `-buffered`; the 68k code
starts again from 2628548.
























