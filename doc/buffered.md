# The buffered player

Use a buffered core when a game or demo shares the VBL or Timer C
interrupt with music. Prepare frames in the main loop, then apply one
prepared frame per interrupt.

![Move the write index before reading ahead so play can use the completed slot](buffered/ring.svg)

## Why

Budget for peak play time. Moving the frame procedure and DTX refill
out of the interrupt increases total work. Compare
[both costs](#against-the-core-without-the-ring).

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

[Advance](../68k/player/play.S) prepares code for MFP, vector, handler
and lookup writes plus a block of register/value words. It moves the
write index before reading the next DTX row.

[Play](../68k/player/buffer.S) executes the slot. Operations that
depend on live state, such as a start retaining the running source
position, read it here.

| Ring at the play call | Result |
|---|---|
| Slot ready | Run the next slot. |
| Empty, advance idle | Prepare one frame and run it in this call. |
| Empty, advance running | Leave the chip and timers unchanged. Play the frame on the next call. |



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

Keep the 24-byte header and external ring on even addresses from
init to exit.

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

Init links slots in a circle using up to 32,766 bytes. Slot size S
fits the subtune's largest frame, at most `FRAME_MAX`. It depends
on effects, sync, claims, copy from frame and G (BINARIES.md 2.12).

- After each slot, advance or play updates its index with one atomic
  word write on the 68000.
- Equal indices mean empty. The ring is full when the next write
  would make them equal. Thus k slots store k - 1 frames.
- Without an external ring, init uses two S-byte slots within the
  workspace's 2 × `FRAME_MAX` bytes. This buffers one frame with
  L = L0 and G = 0.

## A slot

| offset | bytes | field of the slot |
|---|---|---|
| 0 | 4 | the address of the register block: the slot's byte 4 |
| 4 | 2 | 56 |
| 6 | 2 | -6 times n, n the block's words |
| 8 | 28 | the block: n words, a register in the high byte and its value in the low byte |
| 36 | 2 | the index of the next slot |
| 38 | | the frame's code, ending `jmp (a5)` |

| Slot operation | 68000 code |
|---|---|
| Write MFP register | Immediate `move.b` to register address |
| Patch handler | `lea` of handler, then immediate `move` to operand |
| Start requiring live timer state | `jsr` through `a4` to core routine, followed by prepared values |
| Claim list entries | `jsr` to write the block before the first entry. Skip the usual write on return (SPEC.md 4.2 steps 4 and 5). |
| End of tune | Block address 0. Play returns -1. |

## The host's side

For buffered SNDH (BINARIES.md 5.4) follow this sequence.

1. Fill in the ring address, byte count, L including its fraction
   and G. For a timer, L = divisor × count × ticks per row.
   Include interrupt latency and preceding handlers in G.
2. Init an empty ring with subtune in `d0.w`, `YMXR` ($594D5852) in
   both `d1.l` and `d2.l`, header in `a4`. Only `a0` changes, returning
   the advance address (BINARIES.md 2.7 step 8).
3. Call play from the VBL or Timer C at the clock tag rate.
4. Call advance only from the main loop. Pass a frame limit in `d0.w`
   or 0 to fill the ring. Only `d0.l` changes, returning frames
   written. Expect 0 if state bit 0 is clear, the end slot is already
   written or the ring is full on entry.
5. Exit or init of another subtune discards queued frames.

Advance is nonreentrant. Play can interrupt it at any instruction.
With busy = -1 and an empty ring, play returns without writing
(BINARIES.md 2.12). Without advance, play prepares every frame.

| Clock source | L | Shortfall |
|---|---|---|
| PAL VBL | 49,100.24 MFP cycles | - |
| 88 Hz timer | 27,904 MFP cycles | 0.08% |

Call advance once per frame with `d0.w` = 0 to keep the ring full.
A larger ring allows less frequent calls. Each queued frame adds one
frame of latency between preparation and chip writes.

## The register block of the next frame

To override a voice for a sound effect, edit the prepared block in
the play interrupt before calling play (BINARIES.md 2.12).

1. If the indices match, there is no prepared block. Follow the
   [empty ring rules](#a-frame-in-two-calls).
2. Otherwise read the long at ring start + read index. Zero marks
   tune end. A nonzero address points to 56, -6 × n and n
   register/value words (see [slot layout](#a-slot)).
3. Replace each affected low byte. For voice A, change R0 and R1
   (period), R8 (volume) and only A's mixer bits in R7.
4. Call play to write the edited block.

Omitted registers retain their last values. Write those registers
any time in the frame, preserving the other voices' last mixer bits
in R7. Avoid shared noise and envelope registers (R6, R11 to R13)
and voices driven by timer ticks, which write directly to the chip.

## A program

For buffered cores `ymxr-prg` and `ymxs-to-prg` allocate the ring in
BSS using the largest S among subtunes (tools.md 13.1).

| Option | Capacity |
|---|---|
| Default or `-fill` | 4 frames ahead (five slots) |
| `-fillN` | N bytes |
| `-fillNf` | N frames ahead (N + 1 slots) |

Before each init, copy the subtune's G from program data and set L
to the PAL VBL interval or nearest timer interval. Fill the ring with
`d0.w` = 0 after init before the first tick, then from the key loop
between calls (BINARIES.md 4.7 step 2, 4.6 step 4, 4.10, 4.11).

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
