# The buffered player

Use a buffered core when a game or demo shares the VBL or Timer C
interrupt with music. Prepare frames in the main loop, then apply one
prepared frame per interrupt.

```mermaid
flowchart TD
    main["Main loop · Advance"] --> decode["Read tune row and refill DTX"]
    decode --> slot["Prepare slot code and register block"]
    slot --> ready["Move write index"]
    ready -.->|ready slot in ring| code
    irq["Frame interrupt · Play"] --> read["Check ring for a ready slot"]
    read -->|ready| code["Run slot code<br/>Update MFP and handlers"]
    read -->|empty| busy{"Advance running?"}
    busy -->|yes| wait["Retry next frame"]
    busy -->|no| now["Prepare one slot"]
    now --> code
    code --> chips["Write register block to YM2149"]
    chips --> release["Move read index"]
```

This path shows a normal frame. For a row with claim list entries, the
slot code writes the register block before processing the entries. Play
writes the block only once (BINARIES.md 2.12).

## Why

Use the peak play call to budget interrupt time. Advance moves the frame
procedure and DTX refill into the main loop, increasing total work.
Compare [both costs](#against-the-core-without-the-ring) before choosing
a core. BINARIES.md 2.12 defines the layout.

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

**Advance** prepares the next row without changing the chips,
vectors or handlers. A slot contains a register block (one word per
register and value pair) and code for writes to the MFP, vectors,
handlers and lookup pages. Advance then moves the write index.

**Play** executes the slot code, writes the register block to the
chip and advances the read index. The code reads live timer values
when needed, for example the row of a running handler at a start.

| Ring at the play call | Result |
|---|---|
| Slot ready | Run the next slot. |
| Empty, advance idle | Prepare one frame and run it in this call. |
| Empty, advance running | Leave the chip and timers unchanged. Play the frame on the next call. |

A host that omits advance pays for both preparation and playback
inside each play call.

## The ticks between the two calls

Advance prepares frames before earlier ticks have run. It models each
timer's select and running handler. For sources with an end event, it
also predicts the next tick. The host sets the frame interval L in the
ring header. Zero means 2,457,600 MFP cycles divided by the tune rate.

### Events near a frame boundary

Set G to the maximum variation in play start time across the ring.
Programs use the observed maxima for VBL and Timer C hosts.

| G (MFP cycles) | Without effects | Voice sync | Other effects |
|---|---|---|---|
| Program | 0 | 506 | 102 |

For an event predicted within G MFP cycles of frame start, advance
inserts a test before the frame code. If the event is still pending,
play performs it immediately, up to G cycles early.

- **Switch only.** Redirect the timer vector to a core routine that
  writes the timer at the actual tick. Later ticks follow the predicted
  schedule.
- **The frame also writes the timer or vector.** Apply the switch writes
  and restart from the reload count as for a timeout at the call. Later
  ticks can arrive up to G MFP cycles early until a start resets the
  timer.

The model places row writes at frame start. A late play call or a shift
in tick time can reverse the order of a tick and a write to its effect.
The model can then differ by one tick until a frame start resets both
timer and place. A deferred start can switch on a different tick from
the plain player.

### Following a source

For a source that plays once, track ticks from its start. Update the
prediction on a control or count write, a stop or a start preserving
timer or place (SPEC.md 4.3, 1.8.4). Rewriting the same reload count
alone preserves tick times (SPEC.md 1.9).

- Before the first start the timer is stopped at place 0. Track the
  first start even if it preserves timer or place, for marked or counted
  sources of one to three columns.
- Count ticks to the stopping row. For a marked source under cut 0, use
  the first marker from the current place, at latest the last row
  (SPEC.md 3.2.2).
- For a looping source started with both resets, count the place from
  that start. Continue tracking a subsequent start preserving timer or
  place. After a nonrepeating source, do the same for a square or a
  one-row source.

### Deferred starts

Predict the switch at the last tick of the running cut (SPEC.md 4.8). A
count or select written while pending affects the running timer.
Recalculate the switch tick but preserve the saved start rate. A frame
start or stop cancels the pending start. Continue from that row.

For effects with deferred starts, track every row and recut on looping
sources. Linked cores mark those effects (LINKER.md). Carried cores mark
every effect in a tune with a deferred start.

For other effects, stop tracking a loop on a timer change without a
start, a recut or a switch to another loop preserving timer or place.
The model then skips subsequent starts that depend on that history.

### Checking predictions

Some frames read the select before writing it. The model can return a
different value. Both the rig and the tools exclude the model's reads at
count-only writes and stops. They also exclude a recut reading a nonzero
select from an untracked start. Either the recut joins the list and
reads the real timer at play, or the list resolves first. Both produce
the plain player's writes.

The rig's `-ticked` run compares with the plain player using actual
ticks. The tools model each subtune without a 68000 and warn about
affected frames without changing the file (tools.md 12.5). The reads and
differing frames agreed on the kit, the rig's deferred starts and
`ym/ticked`.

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

L is the interval between play calls. For a timer, multiply prescaler
divisor, count and ticks per row. G covers interrupt latency and earlier
handlers.

| Clock source | L | Shortfall |
|---|---|---|
| PAL VBL | 49,100.24 MFP cycles | - |
| 88 Hz timer | 27,904 MFP cycles | 0.08% |

A host that calls the advance once a frame with `d0.w` 0 keeps the ring
full; a host with a slack frame now and then can call it less often with
a larger ring. The ring's frames are the frames of latency between the
advance and the chip, and a subtune change or exit discards them.

## The register block of the next frame

A host that writes a voice of the chip itself, a sound effect on one voice
among them, changes the player's writes of that voice before they reach
the chip. Where the read index and the write index differ, the long at the
ring's first byte plus the read index is the address of the register block
of the frame the next play call executes: the word 56, the word -6 times
n, then n words, each a register in its high byte and a value in its low
byte (BINARIES.md 2.12). In the interrupt that calls play, before the
call:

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

`ymxr-prg` and `ymxs-to-prg` put a ring in the program's BSS on a file of
a buffered core: 4 frames ahead, five slots of the largest S of the file's
subtunes, by default and with `-fill`, `-fillN` a ring of N bytes and
`-fillNf` a ring N frames ahead (tools.md 13.1). The program's data is G
of each subtune. Before each init the stub writes L, the PAL VBL's or the
frame of its timer, and the subtune's G into the header; it calls the
advance with `d0.w` 0 after each init, which fills the ring before the
first tick, and again from its key loop, which fills the ring between the
play calls (BINARIES.md 4.7 step 2, 4.6 step 4, 4.11). The timer uses
its nearest available interval (BINARIES.md 4.10).

## Timing

Buffering changes when play writes operands and timers. A tick between
the two possible write times can read the row before or after a start.
Changing the timer write can shift the tick count by one before the next
write. Source position, frame values (as on `sync-starts`) and the last
register value can then differ by one row.

SPEC.md 4.2.1 permits either order. `-timed` rejects other differences.
`-ring` reports differences from direct play. Matching direct write times
would require counting cycles during advance and waiting before each
write. A late write would remain late.

With copy from frame, buffered play sets all frame values before writing
the block. Direct play sets each value at its register write. A tick in
between can therefore see the new value during buffered play and the
previous value during direct play. The next tick sees the new value on
both (SPEC.md 4.4). Moving each register write into slot code would
prevent the host from editing the block.

## Appendix - playback measurements

## A period multiple

`-periodQ` rounds Q times the column count up to the packing unit
(tools.md 4.10). At Q = 2 or 4 each live column refills once per extended
period. Prepared play costs match Q = 1. [Compare mean and peak
advance](performance.md#a-period-multiple).

## Against the core without the ring

The [full tables](performance.md#a-buffered-core) cover 3,000 frames per
tune without ticks (`-split`, tools.md 17.1).

![Figure 1: the play call at most on the eleven tunes, without the ring and on the buffered core](buffered/1-play-call-at-most.svg)

**How far did peak play cost fall?** Below a third of unbuffered play on
all eleven `ym/test` tunes.

![Figure 2: a frame on average on the eleven tunes, the play call without the ring against the buffered play call and the advance](buffered/2-frame-on-average.svg)

**Does total work fall?** No. Add mean play and advance. Separate peaks
can occur on different frames.

![Figure 3: the play call on average on seven tunes of the conformance kit, without the ring and on the buffered core](buffered/3-kit-play-call.svg)

Buffering reduced mean and peak play costs on all seven kit tunes.
See the [combined limits](performance.md#a-buffered-core) for `deferred`
and `cuts`.

## Tests

In the 68000 emulator (tools.md 17.1), deferred starts require both
deferred cores. Run switches select the cores for other tunes.

| mode | what it checks |
|---|---|
| `-advance` | Compare buffered and plain 68000 emulation with both host and workspace rings. |
| `-ticked` | Add ticks. Run advance once per frame, then two frames every other frame. Report reads where the model and plain player differ (warnings in tools.md 12.5). |
| `-timed` | Compare tick order and values at the actual write cycles. Use `-timedN` to list the first N allowed orders per tune. |
| `-near` | With `-ticked`, test events close to frame start. |
| `-split` | Compare advance and play cycles with plain play (performance.md). |
| `-ring` | Under Hatari, compare chip and MFP writes with `ymxr-prg -vbl`. The key loop fills one ring 4 frames ahead and another with two slots. |

**Advance.** Run the kit, fixtures and ym/square-sync. Add `-corpus` for a
sample of the corpus. Compare chip and MFP writes each frame, check the
slot size at init against S (BINARIES.md 2.12) and verify that each frame
fits.

**Tick order.** Run advance once per frame. If the order or values differ,
replay the frame on the plain core. Insert each tick between the same two
writes as on the buffered core and use the same frame values (SPEC.md
4.4). Matching writes then pass (4.2.1). On failure report the tick, its
writes and its position among the writes on each core.

After the `-ticked` tunes, move a tick a few cycles earlier in each
successive play call. This tests interruptions between writes during
starts, stops, retunes, remaps, recuts and changes to registers copied
from the frame.

**Near events.** Use G from the ring header (default 2,048 MFP cycles).
Compare each event performed early at play with the plain player running
its tick up to G earlier. After an early switch, check subsequent ticks at
the same time on both players, up to G before the model predicts.

- `-nearj` delays odd calls by G / 2.
- `-neara` latches the event tick on every second call that acts.
- `-neart` latches the effect tick on every second call that tests the
  effect's pass count at the end of arming.
