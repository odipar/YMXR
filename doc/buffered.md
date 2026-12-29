# The buffered player

A normal player computes each frame in the interrupt that plays it. A
buffered player computes the frames ahead of time, in the main loop, and
the interrupt only applies one that is ready. Use it when a game or demo
shares the VBL or the Timer C interrupt with the music, and needs that
interrupt to be short.

Buffering lowers the longest time in the interrupt, but the total work
grows. An SNDH file of one tune is 4 to 7 KB larger, or 7 to 10 KB with
mappings, cuts, copies from frame or pitch sources. A tune with deferred
starts needs 3 KB more, but its play call becomes less short
([sizes](choice.md#buffered-play),
[cycles](#against-the-core-without-the-ring)). A tune without effects
needs 1 KB more. If the call is only slightly too long, try `-k2` first
([which flags](../README.md#choice)).

## The switch

Pass `-buffered` to `ymxs-to-sndh`, `ymxs-to-prg`, `ymxr-sndh` or
`ymxr-prg` (tools.md 7.5, 7.6, 12, 13). The tool then links a player for
the tunes. Add `-carried` for a complete core instead.

There are 32 cores without `-lean`, and each has a buffered variant with
`-buf` in its name, such as `YMXR_sndh-buf.bin`. To assemble one, set
`-dYMXR_BUFFERED=1`; the default is 0. Bit 7 (128) of the descriptor
marks a buffered core. BINARIES.md 2.1 to 2.3 has the [sizes and
`FRAME_MAX`](BINARIES.md#2-the-sndh-core).

## A frame in two calls

**In the main loop**, [`YMXR_advance`](../68k/player/play.S) prepares a
frame. It writes a *slot* in a ring in memory. A slot has 68000 code,
which writes the timers, their vectors, the handlers and the mappings,
and a block of words, each with a register and its value. When the slot
is complete, advance moves the write index, so that play can use it.
Only then does it read the next row of the table.

**In the interrupt**, [`YMXR_play`](../68k/player/buffer.S) runs the
code of the slot, writes the registers, and moves the read index to the
next slot. Some values are only known at that moment. A start that goes
on at the current place of the source is an example, and play reads that
place itself.

A tune with deferred starts has another player, whose slot is a row of
the tune without code ([deferred starts](#deferred-starts)). A file has
one player, so if one of its tunes has deferred starts, all of them use
this player.

**Why does one slot stay free?** Equal indexes mean that the ring is
empty. If advance filled the last free slot too, the write index would
be equal to the read index, and a full ring would look empty. In the
figure, that would happen with one more frame after C. While the ring is
full, advance returns 0.

![After play runs A in slot 3, the read index wraps to B in slot 0. C follows in slot 1.](buffered/ring.svg)

**What if play is called too early?** That depends on whether advance is
at work:

| Ring at the play call | Result |
|---|---|
| Slot ready | Run the next slot. |
| Empty, advance idle | Prepare one frame and run it in this call. |
| Empty, advance running | Leave the chip and timers unchanged. Play the frame on the next call. |

## The ticks between the two calls

This section is about tunes without deferred starts. Advance needs the
state of the timers at the time of play: which source runs, and whether
it has ended. It therefore models the prescaler and the handler of each
timer, and predicts the ticks. For this it needs L, the time from one
frame to the next in MFP cycles. With L at 0 it uses 2,457,600 divided
by the frame rate of the tune.

### Events near a frame boundary

The tick that stops the timer of a source that plays once can come so
close to a play call that it is uncertain which of them is first. G is
how close that is, in MFP cycles. Set it to the largest variation in the
start of play over the length of the ring. Programs use these values,
which were measured for the VBL and for Timer C:

| G (MFP cycles) | Without effects | Voice sync | Other effects |
|---|---|---|---|
| Program | 0 | 506 | 102 |

If that tick is within G of the start of a frame, play tests whether the
timer has stopped. If it has not, play runs the ticks up to that one
itself, at most G cycles too early. If the frame changes the cut that
ends, and the tick comes after the play call, the tick reads the new cut.
Play then leaves it to the timer.

The model assumes that all writes of play are at the start of the frame.
Play starts a source some time after its call, so the ticks of the
source come as much later than in the model. If play is late, or ticks
have shifted, a tick and a write can also be in the other order than
predicted. The prediction can then be wrong by one tick, until a reset
of both the timer and the place.

### Following a source

At init every timer is stopped, and every place is 0. From its first
start on, the model follows a source, marked or counted, with one to
three columns, even if that start does not reset the timer or the place.

- **A source that plays once.** The model counts the ticks until it
  stops. Under cut 0 a marked source stops at the first marker after its
  place, at the latest in its last row (SPEC.md 3.2.2). A change of the
  control or the count changes the prediction, and so do a stop, a
  restore of the timer and a start that keeps the timer or the place. A
  write of the same count by itself does not (SPEC.md 1.9).
- **A source that repeats.** The model follows the place from a start
  that resets both the timer and the place, and through later starts
  that keep them (SPEC.md 4.3, 1.8.4). After a source that plays once it
  also follows a square wave and a source of one row.

The model rounds the time of a tick to 1/65,536 of an MFP cycle. A row
that sets another prescaler on a running timer multiplies the error by
the new prescaler over the old.

The model stops at a change of the timer that is not part of a start or
of a changed cut, and that keeps the timer or the place. A later start
that depends on that history is not predicted. If such a start is on a
target from 25 to 27, and the timer has stopped where the prediction is
that it runs, the voice does not sync. The tools print a warning for such
a frame (tools.md 12.5).

### Pitch sources

A pitch source has two *chains* of tick handlers (BINARIES.md 1.6). A
start, and another note that changes a coarse half of a period, write
the periods into the chain that does not run. Advance does this, and
play then moves the vector to that chain. Until play has made this move,
the other chain runs, and advance cannot write to either of them.

The ring therefore has at most one such move for each effect. If the
next row needs another one, advance returns as if the ring were full,
and goes on after play has made the first. A tune that makes such a move
in every row has one frame in the ring. For another note that only
changes fine halves, play writes them into the chain that runs, and
advance goes on.

A recut of a pitch source also fills a chain. In a tune with deferred
starts, play fills the chains itself.

### Checking predictions

Two checks compare the predictions with the ticks. The rig does so with
the actual ticks (`-ticked`), and the tools with a model, from which
they print a warning (tools.md 12.5). A warning does not change the
file. Both found the same frames in the conformance kit and the tunes of
`ym/ticked`.

Neither check counts three cases: a stop, a write of only the count, and
a change of the cut of a running source whose start the model has not
read yet. In the last case the writes are those of the normal player,
whether play or advance reads the state of the timer.

## Deferred starts

A deferred start happens at the last tick of the running cut (SPEC.md
4.8). Only play can test whether that tick has come. The player for a
tune with deferred starts therefore divides the work in another way, and
uses neither L nor G:

- **Advance** reads the row into the slot, makes the words of the
  register block, and reads the next row of the table. For each effect
  whose start the row defers, it writes an *armed event*: the routine for
  the start, the handler, the source, and the bytes for the MFP. In a tune
  that syncs a voice it also calculates the frame values and the sync
  lengths.
- **Play** does the frame of the normal player with that row. It arms a
  start from its event. If an earlier start still waits, the new one
  replaces it.
- **The tick** makes the start, at the same cycles as on the normal
  player.

A play call that comes early or late has the same result as on the normal
player, because this player does not predict a tick. Play does more work
than with a slot of code, and [the costs](performance.md#a-buffered-core)
are between those of the other two players.

## The ring

The host has a header of 24 bytes, and the ring itself. Both must be at
even addresses, and must stay in place from init to exit.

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

Init uses at most 32,766 bytes and links the slots in a circle. S is the
size of a slot. It is the size of the largest frame of the subtune,
which depends on its effects, syncs, claims, copy from frame and G, and
is never more than `FRAME_MAX` (BINARIES.md 2.12). For a tune with
deferred starts S is 272. An index moves with one write of a word, so an
interrupt never reads half of one.

A ring of k slots has room for k - 1 frames, since one slot stays free.
If the host does not have a ring, the player uses two slots in its
workspace. They have room for one frame, with L at its default and G at
0. The whole core has 2 × `FRAME_MAX` bytes for them, and a linked
player only [what its tunes need](LINKER.md#the-workspace).

## A slot

| offset | bytes | field of the slot |
|---|---|---|
| 0 | 4 | Block address (slot + 4), 0 at end |
| 4 | 2 | 56 |
| 6 | 2 | -6 × n |
| 8 | 28 | n words, high byte register and low byte value |
| 36 | 2 | Next slot index |
| 38 | | Frame code ending `jmp (a5)` |

In a tune with deferred starts, these fields come after the first 38
bytes:

| offset | bytes | field of the slot |
|---|---|---|
| 38 | 54 | The row of the table |
| 92 | 112 | An armed event of 28 bytes for each effect |
| 204 | 68 | The voices of the syncs, and a copy of the register block |

If a host has changed the block, play writes its words back into the row
and calculates the voices again. The code of a frame has these parts:

| Slot operation | 68000 code |
|---|---|
| Write MFP register | Immediate `move.b` to register address |
| Write the control register of Timers C and D | `jsr` through `a4` to a core routine that changes the bits of one timer |
| Patch handler | `lea` of handler, then immediate `move` to operand |
| Start requiring live timer state | `jsr` through `a4` to core routine, followed by prepared values |
| Claim list entries | `jsr` to write the block before the first entry. Skip the usual write on return (SPEC.md 4.2 steps 4 and 5). |
| End of tune | Block address 0. Play returns -1. |

## The host's side

To play a buffered SNDH file (BINARIES.md 5.4):

1. Fill in the header: the address and size of the ring, L with its
   fraction, and G. For a timer, L is the divisor × the count × the
   ticks for each row. G must include the interrupt latency and the time
   of any handler that runs before play.
2. Call init with the subtune in `d0.w`, `YMXR` (`$594D5852`) in both
   `d1.l` and `d2.l`, and the address of the header in `a4`. It returns
   the address of advance in `a0`, and leaves the other registers as
   they are (BINARIES.md 2.7 step 8). The ring is then empty.
3. Call play from the VBL or from Timer C, at the rate of the clock tag.
4. Call advance from the main loop only. `d0.w` is the most frames that
   it prepares, or 0 to fill the ring. It returns the number of frames
   in `d0.l`, and leaves the other registers as they are. The number is
   0 if bit 0 of the state is 0, if the slot for the end of the tune is
   already there, if the ring is full, or if the next row waits for a
   frame in the ring ([pitch sources](#pitch-sources)).
5. Call exit, or init with another subtune. Frames that are still in the
   ring are dropped.

Do not call advance while it runs. Play can interrupt it at any
instruction. If play finds the ring empty while advance is busy (-1), it
returns without a write (BINARIES.md 2.12). A host that never calls
advance still hears the tune, because play then prepares every frame
itself.

Do not call init or exit from an interrupt while advance runs. After the
interrupt, advance goes on with the old tune, and writes its rows and
predictions over those of the new one. The new tune is then wrong, or
the program crashes. Change the tune in one of these ways:

- The interrupt sets a flag. The main loop reads the flag before it
  calls advance, and calls init or exit itself.
- The interrupt reads the busy byte, at 12 of the header. If it is 0,
  the interrupt calls init or exit. If it is -1, the interrupt leaves
  the change to its next call.

After an init or exit from an interrupt, keep the old file, header and
ring in place until the call of advance has returned.

| Clock source | L | Shortfall |
|---|---|---|
| PAL VBL | 49,100.24 MFP cycles | - |
| 88 Hz timer | 27,904 MFP cycles | 0.08% |

One call of advance for each frame, with `d0.w` at 0, keeps the ring
full. With a larger ring the calls can be less regular. A tune with
pitch sources can have fewer frames in the ring ([pitch
sources](#pitch-sources)), and then needs the call in every frame. Each
frame in the ring adds one frame between the preparation and the sound.

## The register block of the next frame

A game can play a sound effect on one voice while the music goes on, by
changing the block of the next frame before play writes it. Choose a
voice without syncs and without an effect on a timer. Leave out R6 and
R11 to R13, which all voices share. In the interrupt, before each play
call (BINARIES.md 2.12):

1. Compare the read index with the write index. If they are equal the
   ring is empty, and play follows [these rules](#a-frame-in-two-calls).
   Otherwise read the long at the start of the ring + the read index. A
   zero is the end of the tune.
2. That long is the address of the block: 56, then -6 × n, and then n
   words with a register and its value. Save the values of the music in
   every frame. For a register that is not in the block, keep the last
   value. Until the tune has set a register, use the value that a stop
   leaves: 0, and `$FF` for R7. With `$FF` every tone and noise is off,
   and both ports are outputs.
3. For an effect on voice A, replace the low bytes of the words for R0,
   R1 and R8. In R7 change only the bits of voice A, so that the other
   voices play on. This is also so if the block does not have R7, and
   you add it from the saved value.
4. Add a word for each register that is not there yet, with the register
   in the high byte and the value in the low byte. A register has at
   most one word, so there are at most 14. Write the new -6 × n last.
   Then call play.
5. In the first frame after the effect, put the music back: add the
   words that are not there, with the saved values.

The [example for voice A](../68k/examples/sfx.S) has three routines.
Call `sfx_start` from the main loop, `sfx_over` right before play, and
`sfx_after` right after it. The last one saves the values of the music
where the ring was empty.

## A program

With a buffered core `ymxr-prg` and `ymxs-to-prg` reserve the ring in
the BSS, with slots for the largest frame of all subtunes (tools.md
13.1).

| Option | Capacity |
|---|---|
| Default or `-fill` | 4 frames ahead (five slots) |
| `-fillN` | N bytes |
| `-fillNf` | N frames ahead (N + 1 slots) |

The program is the host here, and does the work of the previous
sections. Before each init it sets the G of the subtune, and L for the
PAL VBL or the nearest timer. After init it fills the ring before the
first tick (`d0.w` = 0), and then again in its key loop between the
calls (BINARIES.md 4.7 step 2, 4.6 step 4, 4.10, 4.11). With `-perf` it
fills one frame at a time (`d0.w` = 1), so that it can save the value of
the bar for each (BINARIES.md 4.12).

## Timing

**Does a buffered player write at the same moment?** No. Play writes the
handlers and the timers at another point in the call. A tick between the
two moments sees the row before a start with one player and the row
after it with the other. Where the write of a timer moves, there can be
one tick more or less before the next write. The place of the source, a
value of copy from frame (as in `sync-starts`) and the last value of a
register can then differ by one row.

Both orders are correct under SPEC.md 4.2.1. In the rig, `-timed`
accepts these differences and rejects all others, and `-ring` reports
every difference from the normal player. To write at the same moments,
advance would have to count cycles and play would have to wait before
each write. A write that is already late would still be late.

**And copy from frame?** Buffered play makes all values of the frame
available before it writes the block. The normal player does so one
register at a time. A tick in between can therefore read a new value
with the one and the old value with the other. The next tick reads the
new value with both (SPEC.md 4.4). It would be possible to write each
register in the code of the slot, but then a host could not change the
block.

A tick can make a deferred start during the play call, and with it start
or end copy from frame on a register of the frame. If the model has that
start near the call, play tests before the write of each such register
whether it has been made. Advance selects the voices that the frame
syncs. If a tick makes the start just before the sync, that selection
stays as it is.

## Appendix - playback measurements

The sections below have the measurements for each setting, and the tests.

## A period multiple

In DTX3 to DTX6 `-periodQ` makes the period of the table about Q times as
long (tools.md 4.10). With Q at 2 or 4 each packed column is refilled
once in that longer period. The cost of play is the same as with 1.
[Compare the mean and the peak of
advance](performance.md#a-period-multiple).

A DTX7 table always has a period of 32 rows, and `-dtx7` ignores the
flag.

## Against the core without the ring

The [complete tables](performance.md#a-buffered-core) cover 3,000 frames
of each tune, without the cycles of the ticks (`-split`, tools.md 17.1).
They are for DTX7 and for DTX3. The three figures below are for DTX3 at
unit 2.

**How far did the peak of play fall?** By 64% to 85% on the eleven tunes
of `ym/test` in DTX7 at unit 1, and by 78% to 88% in DTX3 at unit 2. The
buffered play call costs the same in both formats. The advance needs 755
to 1,662 cycles on average in DTX7, and 916 to 2,202 in DTX3.

![Figure 1. Buffering lowers the longest play call of every dump to less than a third](buffered/1-play-call-at-most.svg)

**Does total work fall?** No. Compare the mean of normal play with the
sum of the means of buffered play and advance. The peaks of those two
can be in different frames, so do not add them.

![Figure 2. With buffering a frame costs more in all, and most of it is outside the interrupt](buffered/2-frame-on-average.svg)

**And on the tunes of the kit?** Buffering lowered both the mean and the
peak of play on all seven. The peak fell most without deferred starts,
by 78% and 80%. On the five tunes with them it fell by 15% to 33%,
because play then does the frame of the row and reads the timers. Play
and the advance together have [a limit](performance.md#a-buffered-core).

![Figure 3. Buffering lowers the mean play call of all seven tunes of the kit](buffered/3-kit-play-call.svg)

## Tests

The command guide has the [options of the
emulator](tools.md#buffered-playback): `-advance`, `-ticked`, `-near`,
`-split` and [`-sfx`](tools.md#sound-effects). Tunes with deferred
starts need the two cores that support them, and `-ticked` plays them a
second time with every second call 1 ms late. [Traces from
Hatari](tools.md#ring-traces) compare `-ring` with `ymxr-prg -vbl`, with
4 frames ahead and with two slots.

**The order of ticks.** `-timed` calls advance once for each frame.
Where the result differs, it plays the frame again on the normal core,
with the ticks at the same points between the writes and with the same
frame values (SPEC.md 4.4). If the writes are then equal, the difference
is allowed (SPEC.md 4.2.1). If not, it reports the tick, the writes and
both positions. `-timedN` lists the first N allowed differences of each
tune.

After `-ticked`, a second pass moves one tick earlier by a few cycles in
each call. It covers starts, stops, changes of the rate, the mapping and
the cut, and values of copy from frame.

**Events near a frame.** These use the G of the header, 2,048 MFP cycles
by default. A source that play stops early is compared with one whose
ticks come at most G earlier. `-near` leaves out tunes with deferred
starts.

- `-nearj` delays every second call by G / 2.
- `-neara` makes the tick of the event pending in every second call that
  acts on one.
