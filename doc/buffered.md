# The buffered player

Use a buffered core when a game or demo shares the VBL or Timer C
interrupt with music. Prepare frames in the main loop, then apply one
prepared frame per interrupt.

Buffering reduces peak interrupt time but increases total work.
[Compare the costs](#against-the-core-without-the-ring).

## The switch

Pass `-buffered` to `ymxs-to-sndh`, `ymxs-to-prg`, `ymxr-sndh` or
`ymxr-prg` (tools.md 7.5, 7.6, 12, 13). Add `-carried` for a whole
core instead of linking for the set.

Each of 32 non-lean cores has a `-buf` variant (`YMXR_sndh-buf.bin`).
Assemble with `-dYMXR_BUFFERED=1` (default 0). Descriptor bit 7
(128) identifies it. See [core sizes and
`FRAME_MAX`](BINARIES.md#2-the-sndh-core) in 2.1 to 2.3.

## A frame in two calls

In the main loop, [`YMXR_advance`](../68k/player/play.S) prepares
slot code for MFP, vector, handler and lookup writes plus a block of
register/value words. Moving the write index makes the slot available
to play before advance reads the next DTX row.

In the interrupt, [`YMXR_play`](../68k/player/buffer.S) runs the slot
code and applies the register writes. Operations that depend on live
state, such as a start retaining the running source position, read it
here. Play then moves the read index to the next slot.

**Why leave one slot free?** Equal indexes mean empty. In the example,
after advance queues C, writing another frame would move the write
index to the read index. While the ring is full, advance returns 0.

![After play runs A in slot 3, the read index wraps to B in slot 0. C follows in slot 1.](buffered/ring.svg)

| Ring at the play call | Result |
|---|---|
| Slot ready | Run the next slot. |
| Empty, advance idle | Prepare one frame and run it in this call. |
| Empty, advance running | Leave the chip and timers unchanged. Play the frame on the next call. |

## The ticks between the two calls

Advance models each timer's select and handler and predicts ticks
for end events. Set L to the frame interval in MFP cycles. Zero
selects 2,457,600 divided by tune rate.

### Events near a frame boundary

Set G to the maximum play start variation across the ring. Programs
use these measured VBL and Timer C limits.

| G (MFP cycles) | Without effects | Voice sync | Other effects |
|---|---|---|---|
| Program | 0 | 506 | 102 |

For events within G MFP cycles of frame start, play tests whether
the event is pending. If so, it acts up to G cycles early.

- **Switch only.** A temporary vector delays timer writes until
  the actual tick, preserving the schedule.
- **Frame also writes timer or vector.** Apply switch writes and
  restart from reload as for a timeout now. Ticks may run up to G
  cycles early until timer reset.

The model assumes writes at frame start. A late call or shifted
tick can reverse tick and write order. Predictions may differ by one
tick until both timer and place reset, including at a deferred switch.

### Following a source

Start stopped at place 0. Track the first start even without resets
for marked and counted sources of one to three columns.

- **Play once.** Count ticks to stop. For marked cut 0 use the first
  marker from the current place, at latest the last row (SPEC.md
  3.2.2). Update on control or count changes, stops and starts
  preserving timer or place. Rewriting the same count alone preserves
  timing (1.9).
- **Loops.** Track place from a start with both resets. Continue on
  starts preserving timer or place (4.3, 1.8.4). After play once
  also track a square or one-row source.

### Deferred starts

Switch on the last tick of the running cut (SPEC.md 4.8). Count or
select writes change the prediction but preserve the saved start
rate. A frame start or stop cancels the switch.

Track every loop row and recut on effects with deferred starts.
Linked cores mark those effects (LINKER.md), carried cores all
effects in such tunes. Otherwise stop tracking on a timer change
without start, recut or loop switch preserving timer or place.
Skip later starts dependent on that history.

### Checking predictions

Exclude select reads at stops, count-only writes and recuts reading
nonzero select after an untracked start. Whether a recut reads live
state at play or resolves earlier, writes match direct play.

The rig (`-ticked`, actual ticks) and tools (model only, warnings in
tools.md 12.5) agreed on differing reads and frames across kit,
deferred starts and `ym/ticked`. Warnings leave files unchanged.

## The ring

Keep the 24-byte header and external ring on even addresses from
init to exit.

| offset | bytes | field | written by |
|---|---|---|---|
| 0 | 4 | Even ring address | Host |
| 4 | 4 | Bytes, at least 2 × S | Host |
| 8 | 2 | Read index | Play |
| 10 | 2 | Write index | Advance |
| 12 | 1 | Busy | Advance |
| 13 | 3 | 0 | Init |
| 16 | 4 | L, whole MFP cycles | Host |
| 20 | 2 | L fraction in 1/65,536 | Host |
| 22 | 2 | G, MFP cycles | Host |

Init links up to 32,766 bytes in a circle. Slot size S covers the
largest subtune frame (effects, sync, claims, copy and G), bounded
by `FRAME_MAX` (BINARIES.md 2.12). One atomic word write advances
each index. Leave one slot free to distinguish full from empty
(equal indexes). Capacity is k - 1 frames for k slots. Without a
host ring, two S-byte slots within 2 × `FRAME_MAX` workspace bytes
buffer one frame at L0 and G = 0.

## A slot

| offset | bytes | field of the slot |
|---|---|---|
| 0 | 4 | Block address (slot + 4), 0 at end |
| 4 | 2 | 56 |
| 6 | 2 | -6 × n |
| 8 | 28 | n words, high byte register and low byte value |
| 36 | 2 | Next slot index |
| 38 | | Frame code ending `jmp (a5)` |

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

Use a voice without sync or timer writes. Avoid R6 and R11 to R13,
which all voices share. In the play interrupt, before each call
(BINARIES.md 2.12), edit the next frame as follows.

1. If read and write indices match, follow the [empty ring
   rules](#a-frame-in-two-calls). Otherwise read the long at ring
   start + read index. Zero marks tune end.
2. The long points to 56, -6 × n and n register/value words.
   Save the music values each frame, retaining the last value for
   each omitted register.
3. For an effect on A replace the low bytes for R0, R1 and R8.
   Change only A's mixer bits in R7. Preserve the other voices
   even when adding R7 from the saved mixer value.
4. Append missing words with register in the high byte and value
   in the low byte. Allow one word per register, 14 at most.
   Update -6 × n last. Call play to write the block.
5. On the first frame after the effect, restore the music by
   adding any missing words with their saved values.

In the [voice A example](../68k/examples/sfx.S), call `sfx_start`
from the main loop, `sfx_over` just before play and `sfx_after`
immediately afterwards. The last routine saves music values on
an empty ring.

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
With `-perf`, fill one frame per call (`d0.w` = 1) and save its bar
value before each call (BINARIES.md 4.12).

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

**How far did peak play cost fall?** Below a third of unbuffered play on
all eleven `ym/test` tunes.

![Figure 1. Peak play cycles before and after buffering for each dump](buffered/1-play-call-at-most.svg)

**Does total work fall?** No. Compare mean unbuffered play with the
sum of mean buffered play and mean advance. The peaks can occur on
different frames.

![Figure 2. Stacked bars split the mean frame cost into play and advance](buffered/2-frame-on-average.svg)

Buffering reduced mean and peak play costs on all seven kit tunes.
See the [combined limits](performance.md#a-buffered-core) for `deferred`
and `cuts`.

![Figure 3. Mean play cycles with and without buffering on the seven conformance tunes](buffered/3-kit-play-call.svg)

## Tests

See [emulator options](tools.md#buffered-playback) for `-advance`,
`-ticked`, `-near`, `-split` and [`-sfx`](tools.md#sound-effects).
Deferred starts require both deferred
cores. [Hatari traces](tools.md#ring-traces) compare `-ring` with
`ymxr-prg -vbl` at 4 frames ahead and with two slots.

**Tick order.** With `-timed`, advance once per frame. Replay any
difference on the plain core at the same tick positions between
writes and with the same frame values (SPEC.md 4.4). Accept matching
writes (4.2.1). Otherwise report the tick, writes and both positions.
`-timedN` lists the first N allowed orders per tune.

After `-ticked`, moving one tick earlier by a few cycles per call
covers starts, stops, retunes, remaps, recuts and copied values.

**Near events.** Use header G (default 2,048 MFP cycles). Compare
early events with a plain tick up to G earlier. Check later ticks
after a switch at identical times, up to G ahead of prediction.

- `-nearj` delays odd calls by G / 2.
- `-neara` latches the event tick on every second call that acts.
- `-neart` latches the effect tick on every second pass-count test
  at the end of arming.
