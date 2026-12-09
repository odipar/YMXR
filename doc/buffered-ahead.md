# Every frame ahead of play

A design for the buffered core (buffered.md, BINARIES.md 2.12): the
advance computes every frame, and the play call runs a frame itself only
where the ring is empty. Today a frame is *left to play* where the core
has the lookup or the deferred start and the row sets an effect's target,
source, control, mapping or cut column, and in every frame of a tune that
copies from frame or syncs a voice. The advance stops before such a frame
however full the ring is.

## What it costs today

Dopaminehufter, version 10, maps values on three effects. It plays on
`YMXR_sndh-abs-map-buf.bin`. In the emulated 68000, its first 3,000
frames, the advance one frame ahead of play:

| frames | count | without the ring, on average | at most | the buffered play call, on average | at most |
|---|---|---|---|---|---|
| left to play | 1,220 | 2,402 | 4,482 | 3,400 | 6,130 |
| run ahead | 1,780 | 1,755 | 3,740 | 259 | 488 |

A frame left to play costs about 1,000 cycles more than on the core
without the ring, and the six costliest play calls of the run are such
frames. Run ahead, the play call is 259 cycles on average.

## Why a frame is left to play

A frame is computed ahead of the play call that executes it, by up to the
ring's length. Between the two, the timers tick. A frame that reads state
a tick writes reads a value the advance cannot know, and the code of the
lookup, the deferred start, the cut, copy from frame and the sync reads
such state and writes the handlers and the timers directly, through none
of the commands of puts.S:

| file | lines | writes through a command |
|---|---|---|
| lookup_start.S | 486 | none |
| lookup_remap.S | 379 | none |
| lookup_pages.S | 205 | none |
| cut.S | 1,241 | none |
| deferred.S | 466 | none |
| copy.S | 586 | none |
| sync.S | 1,220 | none |

The rest of the frame procedure writes through PUTB to PUTPL and the
commands of a start (C_SQUARE, C_TICK, C_ONE): a core without the lookup
and the deferred start runs every frame of a tune ahead, but for a tune
that syncs a voice.

## Two kinds of state

The design rests on one division of the player's state by its writer.

*Frame state* is written by frames alone: the kept target, mapping and
cut of each effect, the rate, the select and count a row sets, each
handler's operands other than its place, each timer's vector, the claims,
the pages and every register of the chip a row sets. The advance computes
it exactly, from the rows, ahead of play.

*Tick state* is written by the ticks. Measured against the tick handlers
(ticks.S, lookup_ticks.S), it is four values of each effect:

| tick state | written by | read by a frame that |
|---|---|---|
| the place: the row the handler reads next, a pointer or a key byte | every tick | starts a source with placeReset clear, recuts, remaps a stepping source |
| a square's half, bit 7 of its value | every tick of a square | remaps a square, writing its level to the chip |
| the halt: a source that plays once ends at its last row, and the tick clears the timer's select and its pending bit | the tick of the last row | remaps, recuts, or starts with the control column unset |
| the install: a deferred start performed, the vector, count and select written | the tick of the last row of the running cut | acts on an effect with a start pending |

The rule: the advance computes all frame state, and every operation that
reads tick state becomes a command that reads it at play. Such a command
writes the handler, the timer or the chip, and leaves frame state as the
advance computed it, so the advance's model never depends on a tick.

Each operation keeps this rule:

- A start, a recut or a remap moves the place. The place is tick state
  before the command and after it, so the advance never models it.
- A remap or a recut of a halted timer: SPEC.md 1.10.2 and 1.11.2 change
  the kept mapping and cut on a stopped timer and leave the place, and
  on a running one change the running ones as well. Writing the handler's
  operands of a halted timer leaves the chip as it is, since the timer
  does not count. The difference is the place, moved into the new cut
  only on a running timer: the command that moves it tests the select.
- A start with the control column unset leaves the timer counting at the
  kept select. A halted timer counts again only where the select is
  written: the command tests the select and writes it where it is 0.
- A row that acts on an effect with a start pending: before the install
  it changes the kept and the running values and the armed start keeps
  its captured ones; after it, the running values are the armed start's.
  The advance models the pending start until the frame that is certain to
  follow the install (below), and each command in between acts on both
  banks, guarded on the vector.

## The commands

The ring has C_ROW, C_PLACEW, C_PLACEL and C_PICK, which read the place
and a square's half at play for the core without the lookup. The design
adds:

| command | operands | at play |
|---|---|---|
| C_CARRY | from.l, to.l, R.l, F.w, L.w, shape.w | reads the place at `from`, the handler the advance models as running, reduces it modulo R, moves it to F where it is outside F to L, and writes it at `to` |
| C_IFRUN | control.w, mask.b, skip.w | executes the next `skip` bytes of commands where the timer's select bits under `mask` are other than 0, and skips them otherwise |
| C_IFIDLE | control.w, mask.b, skip.w | the converse |
| C_IFVEC | vector.w, handler.l, skip.w | executes the next `skip` bytes where the vector is `handler`: the install has run |
| C_SKIP | skip.w | the `else` of the three above |

C_CARRY replaces the frame's `ymxr_runrow`, which reads the vector to find
the running handler: the advance knows the running handler from its frame
state, and C_IFVEC covers the one case where a tick changes it. Each
command runs at level 7 where the operation it replaces runs in a window
at level 7 (SPEC.md 1.8.4, 4.8), so a tick lands before or after it.

Every frame stays at most FRAME_MAX bytes; the -advance check measures
the largest frame, as it does today.

## The pages

A lookup instance reads a page of 256 bytes through its page byte, frame
state. Today a frame fills the other of an effect's two fallback pages,
with interrupts on, and switches to it. Filled ahead, a page can be one
the running instance still reads: a frame not yet played switches away
from it. Two ways out:

1. **The advance tracks each page's last reader.** The advance records,
   for each page, the ring offset of the frame that switches away from
   it, and fills the page only once the read index is past that frame.
   Until then the advance returns, with the frames before it in the ring:
   the ring is shorter for a moment, and play executes commands.
2. **The tool writes the pages.** Every page a tune selects is known from
   its rows: the tool writes each into the file, and no frame fills one.
   The file grows by 256 bytes a page, and the advance's fill time goes.

The first costs no bytes; the second removes the fill from every core. A
tune's page count decides: the tool reports it, and a flag selects 2.

## Copy from frame and the sync

The ticks of copy from frame read the frame values, `ymxr_fv`, which a
frame writes. Written ahead, a tick would read a later frame's values:
the frame's writes of `ymxr_fv` become C_STB commands, made at play. A
start of copy from frame reads the place, C_CARRY. The sync aims the
register steps of R0 to R5 at the sync's; its one read of tick state is
the kept target while a deferred start is armed and not installed, which
C_IFVEC guards. With both converted, mode 2 of `ymxr_modes`, every frame
left to play, goes.

## What moves offline

The tool reads every row before the player runs one. Three things it can
compute:

1. **The pages** (above).
2. **The halts and the installs.** A timer at select s and count n ticks
   every n times the divisor of s, at 2,457,600 Hz. From the frame of a
   start, the tick that reads the last row of a source of R rows comes R
   ticks later, and the frame it falls in is known up to the latency of
   the play call's writes, a few hundred cycles of a frame of 160,256.
   Where the tick falls clear of a frame's boundary by that margin, the
   tool marks the frame: before it the timer counts, after it the timer
   is halted or the start installed. A guard of a marked frame is left
   out; a guard near a boundary stays.
3. **The frames that act on an effect.** The advance reads them from the
   row as today; this needs no offline work.

Computed by the advance instead of the tool, 2 needs the same arithmetic
at run time, in the main loop. Either way the guards stay correct where
the prediction is uncertain; the prediction only removes guards.

Considered and set aside: the tool writes every frame's commands into the
file, and the player reads them. Dopaminehufter's frames run ahead are
14.6 bytes on average, measured, and a frame that acts on an effect is
more: its 9,954 frames are 145,000 bytes or more, against the 16,708 of
its packed table.

## The play call after the change

The play call computes a frame only where the ring is empty: the main loop
has not kept up. A program built with `-fill` calls the advance in its key
loop, so on a tune whose frames the advance computes in less time than a
frame, the ring stays full. The direct path of buffer.S remains for that
case alone.

Dopaminehufter's play call would be the run-ahead figures above plus the
new commands of the rows that act on an effect: a guard is a compare and
a branch, C_CARRY the arithmetic of C_ROW today. The target: the costliest
play call under the 4,482 of the core without the ring, and the average
under 400.

## Stages

1. **The lookup without the deferred start** (versions 10 and 11, the cut
   included): lookup_start.S, lookup_remap.S, lookup_pages.S and cut.S
   write through commands; C_CARRY, C_IFRUN, C_IFIDLE and C_SKIP; the
   pages by way 1. Mode 1 of `ymxr_modes` goes for a core without the
   deferred start. Dopaminehufter is this stage.
2. **The deferred start**: deferred.S through commands, C_IFVEC, the
   pending start modelled to its install.
3. **Copy from frame and the sync**: copy.S and sync.S through commands;
   mode 2 goes.
4. **Offline**: the pages in the file (way 2) and the marks of the halts
   and the installs, each behind a flag of the tool.

## How each stage is checked

- `-advance` (561 tunes, `-abs`, `-defer -map`): each frame the buffered
  player writes is the frame of the player without the ring, and the
  count of frames left to play is 0 on every tune the stage covers.
- A rig mode that fires ticks between the advance and play at varied
  points: the guards' two ways each run, and the chip and the MFP match
  the player without the ring. Today's -advance fires none, so a guard's
  live branch runs only under it and under Hatari.
- `-ring` under Hatari, on a real MFP.
- `-split` on Dopaminehufter and the kit: the play call's average and
  maximum against the table above.
