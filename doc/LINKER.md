# The linker

Most tunes use only a part of the player: one or two timers, and one or
two kinds of source. The linker makes a player with only the parts that
the subtunes of a file need. The tools that write an SNDH file or a
program do this by default. With `-carried` they write the [whole
core](BINARIES.md#2-the-sndh-core). For the sizes that result see
[player sizes](sizes.md).

The parts that can be left out are effects, kinds of handlers, their
variants for mappings, remaps, deferred starts and cuts. In a core with
two banks of handlers, the same parts are left out of both. If no
subtune has an effect, the code that sets effects up and stops them is
left out too.

The linker also makes [the workspace](#the-workspace) smaller, to the
size that the subtunes need.

If the tunes have short loops, the linker can also select a handler for
each row of them, for [cheaper ticks](#short-loops). The whole core has
that code, but only a linked player uses it.

The sizes below are those of cores without `-callbacks` and `-buffered`.

<a id="the-player-today"></a>

## Sizes before linking

The whole core has all handlers for all four effects. The table has the
size in bytes of the parts that the linker can leave out, in the plain
core and in the core with the lookup. A [block](#blocks) is the unit in
which it does so. `LinkTest` compares the table with the cores.

| Part | Blocks | Plain | With the lookup |
|---|---|---|---|
| Always kept | | 1,570 | 2,726 |
| Shared code of the effects | `effects` | 944 | 1,184 |
| Effects 0 to 3, each with its timer | `effect0` to `effect3` | 2,252 | 2,356 |
| Sources on the general handler, start | `general0` to `general3` | 640 | 640 |
| Another prescaler and count for a running timer | `rate0` to `rate3`, `ratesync0` to `ratesync3` | 278 | 278 |
| Effects on R13 | `buzzer`, `buzzer0` to `buzzer3`, `buzzercopy` | 1,192 | 1,344 |
| Square sources | `square`, `square0` to `square3` | 838 | 910 |
| Short loops | `loop`, `loop0` to `loop3`, `four0` to `four3`, `eight0` to `eight3`, `twelve0` to `twelve3`, `sixteen0` to `sixteen3` | 2,292 | 2,340 |
| Sources of one row | `one`, `one0` to `one3` | 278 | 278 |
| Counted, one column | `counted`, `counted0` to `counted3` | 392 | 392 |
| Several columns, start | `several` | 1,636 | 1,452 |
| Two columns | `two`, `two0` to `two3` | 462 | 462 |
| Three columns | `three`, `three0` to `three3` | 578 | 578 |
| Counted, two columns | `envelope`, `envelope0` to `envelope3` | 502 | 502 |
| Counted, three columns | `countedthree`, `countedthree0` to `countedthree3` | 618 | 618 |
| Sync of a row | `sync`, `copysync` | 1,172 | 2,156 |
| Targets of a sync | `synced`, `synced0` to `synced3` | 3,070 | 3,544 |
| Claim list | `claims`, `claim0` to `claim3`, `claimsync`, `claimcopysync` | 1,430 | 1,508 |
| Copy from frame | `copy` | 8 | 2,872 |
| Mappings | `lookup`, `map0` to `map3` |  | 3,702 |
| Lookup handlers, ten kinds | the [lookup kinds](#blocks), each for effects 0 to 3 |  | 6,520 |
| Cuts | `cut`, `cut0` to `cut3` |  | 3,558 |
| Pitch sources | `pitch`, `pitch0` to `pitch3` | | 3,384 |
| Cuts of pitch sources | `pitchcut`, `pitchcut0` to `pitchcut3` | | 1,510 |
| Whole core | | 20,152 | 44,814 |

Of the plain core, 4,352 bytes are the tick handlers for sources, and
1,624 those for the targets of a sync. The handlers for rows 2 to 15 of
the short loops are 1,568 bytes of the first number. A song with only
general and square sources uses 496 of them.

## Blocks

A *block* is the code and the data of one feature. It is in the linked
player if one of the subtunes needs it. The bits in this table are those
of the effects byte of a tune. Three kinds of block do not have any
code: the linker only writes a bit for them.

| Block | Include when | Contents |
|---|---|---|
| `effect0` to `effect3` | Corresponding bit 0 to 3 set | Effect frame code, general handler, timer claim at init, SNDH save and restore, release at stop |
| `effects` | Any effect block included | Shared init and stop, source resolution and reach checks, general handler links, handler ends, records, shape tests, effect heads, `ymxr_rem` and timer table |
| `general0` to `general3` | The effect starts a source that plays on the general handler, or a player with short loops has the effect | Its start in the effect frame code |
| `target0` to `target3` | A row sets the target column of the effect, or its cut column if `cut0` to `cut3` is included, and leaves its source column unset | A bit in `ymxr_k_target` |
| `control0` to `control3` | A row sets the mapping column of the effect, or its control column with a count of 0, and leaves its source column unset | A bit in `ymxr_k_control` |
| `count0` to `count3` | A row has a count other than 0 for the effect, and leaves its source column unset | A bit in `ymxr_k_count` |
| `map0` to `map3` | Lookup core, bit 5 set and a row sets this mapping column, or `cut0` to `cut3` of the effect included | Mapped starts and remaps |
| `defer0` to `defer3` | Deferred core, bit 4 set and this control column sets bits 7 and 3 (SPEC.md 1.9) | Arm and read the pending start, then install it |
| `rate0` to `rate3` | A row sets a count and this control column with bits 6 and 3 clear, and the rows of the effect have more than one prescaler (SPEC.md 1.9) | Write both at interrupt level 7 |
| `ratesync0` to `ratesync3` | `rate` and one of `synced` and `buzzer` of the effect included | Test whether the timer runs |
| `buzzer0` to `buzzer3` | The effect runs on `setR13`, `setBuzzer` or `pitchBuzzer`, and a row [stops it or changes its timer](#effects-on-r13) | The calls at its stop and at the write of its select |
| `buzzer` | Any effect block of these included | The [start and the stop](#effects-on-r13) of such an effect, their init, and the stops after the four effects |
| `buzzercopy` | `buzzer` and `copy` included | The same for a tune with copy from frame |
| `cut0` to `cut3` | Lookup core, bit 6 set and a row sets this cut column (version 11 onward, SPEC.md 1.11). In bound version 13 a condition is added, [below](#pitch-cuts). | Read the cut column |
| `cut` | Any effect cut block included, with the [same condition](#pitch-cuts) in version 13 | Shared cut, deferred start and remap paths under cuts |
| `pitch0` to `pitch3` | Lookup core, version 12 or 13 and a pair of this effect in the pitch block (SPEC.md 3.7.3) | Start of a pitch source, and another note or detune, with the reads of the note columns |
| `pitch` | Any effect pitch block included | At init, the scales, the handlers and the code for each source. In a frame, the start, the new note and the place reset |
| `pitchcut0` to `pitchcut3` | Version 13 and a pair of this effect with bit 15 set | Another cut of a pitch source in a row with a note, with the read of the cut column |
| `pitchcut` | Version 13 | At init, chains with more handlers (BINARIES.md 1.6). In a frame, the start, the new note and the place reset under a cut |
| `pitchwait0` to `pitchwait3` | `pitchcut0` to `pitchcut3` and `defer0` to `defer3` of the effect included for one tune | A row that defers a start from or to a pitch source |
| `pitchwait` | Any effect block of these included | At init, the handlers for the switch. In a frame, the arming of such a start |
| `lookup` | Version 10 or bit 5 set | Mapped starts, remaps, page routines and tables, initial page fill and lookup loops |
| `several` | Counted or multi-column start | Multi-column start, its supporting routines, and the test at init for several coarse values (SPEC.md 5.1.3) |
| `loop` | An effect has the handlers for [short loops](#short-loops) | The tags of short loops at init, the links of their handlers, the start and the remap |
| `loop0` to `loop3` | As `loop`, and the effect starts a short loop or a square | Start in the effect frame code, and the state of its handlers |
| `four0` to `four3` | The effect has the handlers for short loops | Handlers of rows 2 and 3, and a bit in `ymxr_k_four` |
| `eight0` to `eight3` | As `four`, and one of its short loops has more than 4 rows | Handlers of rows 4 to 7 |
| `twelve0` to `twelve3` | As `four`, and one of its short loops has more than 8 rows | Handlers of rows 8 to 11 |
| `sixteen0` to `sixteen3` | As `four`, and one of its short loops has more than 12 rows | Handlers of rows 12 to 15 |

**Handlers.** The linker goes through the starts in the rows (bit 7 set,
with the number of a source, SPEC.md 1.8.3). The effect and the kind of
the source determine the handler, for example `square1` for a square on
effect 1. Its block also has the start code, for a square or a source of
one row. The loop in init for that kind is a separate block, `square`.
If a start or a remap selects a transformation (SPEC.md 1.10), the
handler with the lookup is needed too, the *lookup instance*, such as
`lt1`, with the gap before it, and its loop in init, `lt`.

<a id="short-loops"></a>

**Short loops.** A *short loop* is a source of 3 to 16 rows, with one
column and a marker, that repeats from row 0. The linker can select a
handler for each of its rows, as for the two rows of a square. A tick
then costs what a tick of a square [costs](performance.md#short-loops).
In exchange a start and a remap write every row, and in such a player
those of a square cost more as well.

The linker therefore plays the tunes on a model, and counts the cycles
that this saves in a frame. The number is the mean of all frames that
the model plays: the first pass and one pass of the loop of each tune,
and at least 3,000 frames.

| Short loop | Cycles | Through a transformation |
|---|---:|---:|
| Saved by a tick | 24 | 48 |
| Saved by the tick of the last row | 10 | 34 |
| The same for the highest effect | 26 | 50 |
| Added by a start or a remap, for each row | 42 | 64 |
| Added by a start over a loop with as many rows | -110 | -224 |
| Added by any other start | 190 | 240 |
| Added if that start does not reset the place | 60 | 60 |
| Added if the place is then not row 0 | 200 | 200 |
| Added if the last loop had another number of rows | 200 | 200 |
| Added by a remap to the identity | -690 | |
| Added by a remap from the identity | | -1,030 |
| Added by a remap between two transformations | | 410 |
| Added by a start of a square over a square | 240 | -150 |
| Added by a remap of a square | 100 | 100 |

The figures are close to the [table of the
starts](performance.md#short-loops). The largest difference is at the
first start of an effect. A start or a remap adds the cycles for each row
and those of its case. The case of a loop with as many rows is a start
that does not reset the place. For the last two lines, about squares, the
cycles for each row are included. A remap to or from the identity saves
cycles, because without these handlers it replaces the general handler.

| Least saving | Cycles |
|---|---:|
| Of an effect in a frame | 25 |
| Of a player in a frame | 100 |

An effect gets these handlers if its short loops save 25 cycles or more
in a frame. The sum over these effects, less the cycles that the starts
of squares add, must be 100 or more. Otherwise the player gets none of
this code. A tune plays the same writes in both cases.

In a player with this code, an effect without the handlers plays its
short loops on the general handler. The player has its block out of
`loop0` to `loop3` as well, because init writes the tag of a square for
each short loop.

The general handler plays every other source of one column: one of more
than 16 rows, one that repeats from another row than 0, and one in a
tune with cuts. A core with deferred starts or with the ring does not
have the code for short loops.

**Heads.** The *head* of an effect is the start of its frame code. It
tests whether the row sets a column of the effect. The test of the
source column finds every start and every stop. For the other columns,
the linker reads the rows that leave the source column unset. A test is
only needed if one of these rows sets its column. The blocks `target0`
to `count3` are these tests, and with fewer of them init writes a
shorter head (see [Pieces](#pieces)).

**Rates.** If a row changes the prescaler and the count of a running
timer, no tick of the timer may come between the two writes (SPEC.md
1.9.4). The block `rate0` makes them for effect 0 at interrupt level 7.
An effect whose rows all have the same prescaler does not have the
block, and a row then costs the cycles that it does for a stopped timer.
A deferred start does not need it, because a tick writes its count and
its select. If a tune of the set starts a source of the effect on a sync
target, the row first tests whether the timer runs (`ratesync0`). If it
is stopped, the row makes the first write of the sync too. The same test
is in a link with `buzzer0`, for the restart of the envelope.

<a id="effects-on-r13"></a>

**Effects on R13.** A row that starts the timer of such an effect and
sets R13 restarts the envelope at the start of the period (SPEC.md 4.3
step 8). The block `buzzer0` calls the code for it where effect 0 writes
its select. That code writes the volumes of the row without the
envelope, then R11, R12, the select and R13, and then the volumes with
the envelope. The register steps of the row leave R11 to R13 out. A row
that stops the effect makes the stop after the four effects (SPEC.md 4.3
step 3). Both calls come after the test of one bit, which is set if the
last start of effect 0 was on a target with R13.

An effect has the block if its last start was on a target with R13, and
a row stops it without a control column, or sets R13 together with its
source or control column. Byte 11 of a bound tune has a bit for each
such effect (BINARIES.md 1.1). For these, init writes a call over the
instruction that masks the source column, which sets the bit above. If a
row starts a source on a target without R13, that code also ends the
effect on R13. For the other effects, init aims the branch after a timer
reset past the block. A stop that waits puts a branch over the first
instruction of the register steps, in that row only.

**Cuts.** A start with a cut 1 to 127, and a recut, need `cut`, the
remap block of the effect, and the counted handler for that number of
columns, with its loop in init. With a transformation it is the lookup
instance of that handler. If a counted handler remains after a recut to
0, a core without the ring needs `several` as well, since a place reset
then calls `ymxr_widereset`. With the ring that routine is outside the
blocks.

If a row sets the cut and the mapping of a running source, the player
makes the recut before the remap. The link then needs two handlers: the
one for the mapping before the row, and the one for the mapping after
it.

With the ring, a tune with cuts also starts a source of one column that
plays once on the counted handler, if no mapping runs. This is so on
each effect that any tune of the file cuts. It needs `counted` and the
counted handler of the effect.

For a source under a cut, a buffered core reads `ymxr_at_counted`, the
table of the counted handlers of one column. In such a core the table is
a piece of `counted`, and in the others a part of `several`.

Which sources go on with the same handler after a recut? A square does
if the cut is 0 or rows 0 and 1. A source of one row and one column that
repeats does with every valid cut. A source of one row with several
columns, and one that plays once, change to a counted handler.

**Sync targets.** For targets 25 to 27 there is one handler, for sources
of every shape. It is the counted handler for two columns, with the sync
before it, in the block `synced`, with its loop in init and three rows
of the target map. For copy from frame it has a separate path (SPEC.md
5.1). In a tune with syncs, init changes the following:

- A start for several columns, also of copy from frame, uses the sync
  handler if the target is one of a sync. For other targets the start is
  the same as before.
- The end of a counted start, and a place reset, write the second place
  at the head of the handler.
- At level 7, a frame writes the sync lengths. For copy from frame it
  also writes the frame values of the voice and the constants in the
  instructions that write them (SPEC.md 4.4.1, 5.1).
- Where a select is written, the row of the voice is read for a sync at
  the start (SPEC.md 4.3 step 7).

**Copy from frame.** If bit 7 is set and a row starts copy from frame
(SPEC.md 3.1.7), a core with the lookup is needed. A linked core without
the lookup does not have the test in init that returns -1 for such a
tune. The blocks are:

- `copy`: a part of init, the frame values, the starts without and with
  a mapping, and the register steps that leave a write to the ticks.
- `copydefer`: if an effect with copy from frame also has a deferred
  start, the test of the registers that a row sets while that start
  waits (SPEC.md 4.4). In a tune that syncs a voice, `copysyncdefer` has
  the same test for R0 to R5.
- `several`, and `counted`, `envelope` or `countedthree`, for a target
  of one, two or three registers, with the handler of the effect. With a
  transformation there is also the counted lookup instance, and after a
  recut the counted kind that it needs.

**Pitch sources.** If a row starts a pitch target (SPEC.md 1.14), a core
with the lookup is needed. The tick handlers of a pitch source are not
in the player. Init makes them in the workspace, with the code that
writes their periods (BINARIES.md 1.6). For a tune with a pitch source
init also writes the branches from the frame code to these blocks. A
tune without one runs the same code as on a player without them.

<a id="pitch-cuts"></a>

**Cuts of pitch sources.** In bound version 13 the blocks `pitchcut` read
the cut column for a pitch source, at a start and with a note. An effect
then needs `cut0` to `cut3` only if one of these is also true:

- It starts a source that is not a pitch source.
- It defers a start.
- It is in the claim list.
- A row sets its cut column without a start, and without a note for a
  pitch source that runs.

Such an effect needs `cut` too, with one exception. It is left out if the
effect only starts pitch sources, is not in the claim list, and does not
have the last case before its first start. A buffered core always has
`cut` for a tune of version 13, because its model reads the rows of a cut
there.

**Other blocks.** The bits in this table are those of byte 10 of the
bound tune, for each subtune (BINARIES.md 1.1, 1.5).

| Block | Include when | Contents |
|---|---|---|
| `sync` | Bit 7 set, versions 13, 14, 15 or sync-enabled 16 | Init, register steps and frame values for R0 to R5, and voice lengths (SPEC.md 3.3, 4.4.1) |
| `copysync` | Lookup core, sync and copy from frame | Combined R0 to R5 steps and init |
| `copydefer` | Lookup core with deferred starts, copy from frame and a deferred start on the same effect | Test registers of a row beside a start that waits, and init |
| `copysyncdefer` | The same, and sync | Test R0 to R5 after their frame values have changed with the sync lengths |
| `claims` | Bit 5 set | Read the claim list at init, apply initial claims and end-of-call entries, write select masks and exclude explicit timers from the SNDH claims byte (SPEC.md 3.6) |
| `claim0` to `claim3` | Claim list includes this effect | Claim and restore its timer, defer init to the list and restore at stop instead of releasing |
| `claimsync` | Claims and sync | Write select masks in sync tests |
| `claimcopysync` | Lookup core, claims, sync and copy from frame | Write select masks in sync tests under copy from frame |
| `align` | Every song on a deferred lookup core | Gap before the second bank |

<a id="buffered-blocks"></a>

**Blocks for the ring.** These are only for a buffered core without
deferred starts (BINARIES.md 2.12). The advance of such a core follows
the timers in a model, to find the frame in which a source ends.

| Block | Include when | Contents |
|---|---|---|
| `change` | A row [changes a timer](#timer-changes) that can run | The model reads the row and the time of a running timer |
| `wide` | `several` or `synced` included | The writers of the places for several columns |
| `recut` | Bit 6 set | The writers for a start and a recut under a cut, and the list of the recuts that the model has not read |

<a id="timer-changes"></a>

**Which rows change a timer?** For `change` the linker goes through the
rows of each effect. Each of these is a change:

- a start whose control byte has bit 6 or bit 5 clear;
- a control byte or a count other than 0 in a row without a start;
- with the lookup, a stop, or a restore of the claim list.

In a core without the lookup, the model stops at the first change of a
source that repeats. If all sources of an effect repeat, the linker
therefore only goes through the rows up to its first start with bits 7
to 5 set.

| kind | a handler | its start in the frame code | a source of the kind |
|---|---|---|---|
| `square` | 56 | 130 | one column, two rows, repeating to row 0 |
| `one` | 20 | 42 | one column, one row, repeating to row 0 |
| `counted` | 76 | in `several` | counted, one column |
| `two` | 102 | in `several` | marked, two columns |
| `three` | 128 | in `several` | marked, three columns |
| `envelope` | 110 | in `several` | counted, two columns |
| `countedthree` | 136 | in `several` | counted, three columns |
| `synced` | 406 | in `several` | two columns on a target of a sync, at every shape (SPEC.md 5.1) |

The table above has the sizes in bytes of a handler and of its start.
The start for the general handler is 160 bytes, in the block `general0`.
Besides those, each effect needs 312 to 336 bytes of frame code in the
plain core, a general handler of 68 bytes, and [code for its
timer](sizes.md). `several` is 1,508 bytes of routines and 128 of
tables.

| lookup kind | an instance | init's loop | a source of the kind, mapped to a target |
|---|---|---|---|
| `lk` | 60 | 74 | one column, of the general handler |
| `lc` | 68 | 82 | counted, one column |
| `lt` | 94 | 86 | marked, two columns, below `setNoiseA` |
| `ln` | 94 | 86 | marked, two columns, `setNoiseA` or past it |
| `lb` | 120 | 98 | marked, three columns, `setBuzzer` |
| `lv` | 120 | 98 | marked, three columns, another target |
| `le` | 102 | 94 | counted, two columns, below `setNoiseA` |
| `lf` | 102 | 94 | counted, two columns, `setNoiseA` or past it |
| `lg` | 128 | 106 | counted, three columns, `setBuzzer` |
| `lh` | 128 | 106 | counted, three columns, another target |

These sizes are those without deferred starts. The gap before an
instance is 0 to 255 bytes. Squares, sources of one row and short loops
with a handler for each row play without an instance: their handlers
have the transformed values in them.

**Which lookup instances does a tune need?** The linker follows the
target, the mapping and the possible sources of each effect, from row 0
on. A source of a deferred start is possible from its row on, and a
remap applies to all possible sources of a timer that runs. In a tune
that repeats, it goes through the loop until the state of all four
effects at the repeat row is one that it has seen before.

**Common code** is in every linked player: the entries of the SNDH file,
`YMXR_play`, the parts of init and `YMXR_stop` that are not about
effects, the register steps and their tables, the mask words and the
parked place. A core with the lookup also has the references of the
effects, the descriptors of the kinds, and `ymxr_kindof` and
`ymxr_runrow`, for starts and recuts.

For each tune, init selects the branches to the starts, by the effect
and the shapes of its sources. A counted source, and one of several
columns, starts through `several`. A source of one column without a
special handler uses the general one.

### Pieces

The code of a block is not in one place, so a block has several
*pieces*, with a number each. In the source a piece is between `PIECE`
and `ENDPIECE`, two macros in `68k/player/pieces.S`. They only define
labels, `ymxr_p_<piece>` and `ymxr_e_<piece>`, and do not add bytes. For
example, `square_1` is the code in init that links squares, and
`square0_2` has the two square handlers of effect 0. A block without
code does not have a piece.

**Handler layout.** The handlers of a kind have the same size and are
directly after one another. The loop in init goes through a mask with a
bit for each effect, for example `ymxr_k_square`. For each bit that is
set it links one handler and goes to the next. Deferred starts, and
starts of several columns, use a table with four offsets instead, for
example `ymxr_at_two`, which the linker changes for the handlers that
were left out.

For nested ticks, each loop also writes the end of the handlers that it
links: with the instruction that lowers the interrupt level, or without
it for the [highest effect](performance.md#a-tick) of the tune. A loop
does this for each effect in its mask, although only the handlers of
claimed timers run.

**The order in the frame code.** These are the pieces of effect 0. The
other effects are made with the same macro. The head, the branch for the
shape, the rest and the general handler are the block `effect0`.

| Piece | Path |
|---|---|
| `effect0_1` | Head |
| `general0_1` | Start for the general handler |
| `effect0_20` | Start of several columns, and the branch for the shape |
| `square0_3` | Square start |
| `loop0_2` | Start of a square or a short loop, in a player with short loops |
| `one0_3` | One-row start |
| `cut0_1` | Read cut column in lookup core |
| `map0_1` | Mapped start and remap in lookup core |
| `defer0_1` | Arm or read pending start in deferred core |
| `buzzer0_1` | Test for a stop that waits, for an effect on R13 |
| `effect0_5` | Stop, count alone, and count of a row that resets the timer |
| `rate0_1` | Test for a count beside a select |
| `ratesync0_1` | Test whether the timer runs |
| `rate0_2` | Write count and select at level 7 |
| `effect0_11` | Count beside a select |
| `buzzer0_2` | Start of an effect on R13 |
| `effect0_31` | Select, and the reset of the place |

Code that reaches the end of a piece goes on in the next one that is
linked: the last start in `cut0_1` in `map0_1`, a row with a select in
`effect0_5` in `rate0_1` or in `effect0_11`, and each effect in the next
effect.

Init must write branches from the head to these pieces. A distance is
the sum of three: from the branch to the end of the head, from there to
the piece, and from the start of the piece to the label. The first and
the last are the same for all effects. The linker changes only the
second, which is in `ymxr_resets`, for each effect, for the one-row
start, the cut, the remap, the deferred start and the rest. The branch
to the one-row start goes across the square start and is a `bne.w`. The
size of `general0_1`, or 0 without it, is in `ymxr_generals`. Init adds
it to the distances into and out of `effect0_20`.

Each path has a mask, with the effects for which it was linked. Init
uses the path only if the bit is set and the condition for the tune is
true.

| Path | Mask | Tune condition | Otherwise |
|---|---|---|---|
| Remap | `ymxr_k_map` | Maps a value | Use identity |
| Cut | `ymxr_k_cut` | Version 11 | Use the uncut head branch and place reset |
| Deferred start | `ymxr_k_defer` | Defers a start | No pending start |

**Shorter heads.** The head in the whole core has every test. If the bit
of an effect in `ymxr_k_target` is 0, init copies one of three shorter
heads over it. The two other masks select which one:

| `ymxr_k_control` | `ymxr_k_count` | Tests of the head |
|---|---|---|
| 1 | 0 or 1 | The source, the control and the mapping together, then the count |
| 0 | 1 | The source, then the count, then the control |
| 0 | 0 | The source |

The three heads are in `effects_7`, and the code that copies one is
`effects_12`. A shorter head has the size of the part that it replaces,
up to the write of a count. Init then writes its reads for the columns
of the tune, and its branch to the next effect. A buffered core always
has the head with every test, and does not have these three masks.

The routines for cuts are in `cut_1`, and `cut_4` reads the rows of a
cut. While an effect plays under a cut, a remap goes through `cut_2` and
the arming of a deferred start through `cut_3`.

An installer is the code that makes the switch of a deferred start. In a
core with callbacks, init tests `ymxr_k_defer` before it writes the end
of one.

The model of the timers in a buffered core is in `effects_14` to
`effects_24`, between the pieces of `change` and `recut`.

In a buffered core with deferred starts, `defer0_9` is the part of
advance that writes the event of effect 0 (BINARIES.md 2.12).

| Piece | Contents |
|---|---|
| `lookup_1` | Mapped start up to that of a square |
| `lookup_8` | Mapped start of a square |
| `lookup_9` | Rest of the mapped start, and remap up to that of a square |
| `lookup_10` | Remap of a square |
| `lookup_11` | Remap up to `cut_2` |
| `lookup_2` | Remap after `cut_2` |
| `lookup_3` | Page routines except `ymxr_runrow` |
| `lookup_4` | Init page fill after the transformation block test |
| `lookup_5` | Fill error return (-1) and list entry read |
| `lookup_6` | Lookup kind loop routines |
| `lookup_7` | Fill kind table without pages |

**The pieces for short loops.** `loop0_1` has the words with the number
of handlers of effect 0, before the handler of row 0. The other pieces
of `loop` are:

| Piece | Contents |
|---|---|
| `loop_1` | At init, write the tag of a square for each short loop |
| `loop_2` | The mask `ymxr_k_four`, and without the lookup the table of the first handlers |
| `loop_3` | At init, aim each handler at that of the next row, in place of the code in `square_1` |
| `loop_4` | Mapped start, after `lookup_8` |
| `loop_5` | The start, and the routine that writes the rows |
| `loop_6` | Remap, after `lookup_10` |

**The pieces for pitch sources.** In a player without `-buffered`:

| Piece | Contents |
|---|---|
| `pitch0_1` | The start. A source of another kind goes on at its start in the frame code |
| `pitch0_2` | Another note or detune in a row that leaves the source column unset |
| `pitch0_3` | The reads of the first two, each with its column |
| `pitch0_4` | The branches in the frame code of effect 0 that init aims at these blocks |
| `pitch0_5` | The register of a pitch source for the sync of a voice |
| `pitch0_6` | The places in the frame code that call `pitch0_5` |
| `pitch_1` to `pitch_3` | In init, the calls of `pitch_8`, and the numbers of the note columns |
| `pitch_4` | The routines for a frame |
| `pitch_7` | A place reset, a remap and a recut of a pitch source. It comes directly after the frame code |
| `pitch_8` to `pitch_10` | The routines for init. They come before all other code |

A buffered core without deferred starts has `pitch0_7` in place of
`pitch0_5` and `pitch0_6`: the test at the start of an advance
(BINARIES.md 2.12), with `pitch_5` and `pitch_6` around those of the
four effects.

The pieces for cuts and deferred starts of pitch sources are between
these:

| Pieces | Contents |
|---|---|
| `pitchcut0_1` | The read of the cut in a row with a note |
| `pitchwait0_1` | The reads in a row that defers a start |
| `pitchcut0_2`, `pitchcut0_3`, `pitchwait0_2` to `pitchwait0_4` | The entries of effect 0 in the tables from which init writes these reads and the branches to them |
| `pitchcut_3`, `pitchcut_7`, `pitchcut_8`, `pitchcut_10` to `pitchcut_12` | The cut, the fill of a chain, the start and the new note |
| `pitchwait_1`, `pitchwait_8`, `pitchwait_10` to `pitchwait_12` | The parts of these for a deferred start |
| `pitchwait_2` | The arming of a deferred start |
| `pitchcut_1`, `pitchcut_2`, `pitchcut_5`, `pitchwait_3`, `pitchwait_6` | The calls in init |
| `pitchcut_4`, `pitchcut_6`, `pitchwait_4`, `pitchwait_5`, `pitchwait_7` | The routines for init, and the entries for all effects in its tables |

In a core with deferred starts, `ymxr_rehook` is between `lookup_2` and
`lookup_3`. Init calls the fill of the pages for every tune. It returns
at its first test if the tune does not have a block of transformations,
as in version 11 without mappings (BINARIES.md 1.2).

**Handler banks.** A core with deferred starts has each handler twice,
in two *banks* with the same layout. In `handlers.S`, `PIECE2` marks a
handler of the second bank as the *twin* of the one in the first. Either
both are linked or neither. BANK, the distance between the banks, is
then smaller by the bytes that were left out of the first one. An
installer belongs to the block for deferred starts of its effect.

Init writes the places where a row is read, the branches in the heads
and the place resets, from three tables with an entry for each effect.
`ymxr_kept` in `68k/player/init.S` skips the effects whose bit in
`ymxr_k_effect` is 0. In the whole core all four are 1. The branch of an
effect that the tune does not use goes to the next one that it does use,
or to the register steps.

**Alignment for the lookup.** An instance reads a page at an offset that
must be correct modulo 256 (BINARIES.md 5.6). The linker therefore
changes the gap of zeros before each instance. `lt0_1` is such a gap,
and `lt0_2` the instance after it. It can also choose the reference of
each effect. Init and the routines for pages read these from
`ymxr_refat`, one word for each effect, relative to `ymxr_ref`.

**Selection of the instances.** The block of each lookup kind has a loop
in init. For each of the four instances it reads, in `ymxr_kinds`, the
distance from `ymxr_tick0`, the general handler of effect 0. The linker
has changed these distances. It links the instance if the bit of the
effect is set in the mask of the kind, for example `ymxr_k_lt` for two
columns. The byte for page 0 follows from the address of the instance
and the reference.

A start and a remap use the same descriptor. For squares it is
`ymxr_at_square`, and for sources of one row `ymxr_at_one`.

**Deferred starts with the lookup.** The second bank has the gaps and
the instances too. The offsets into a page are only the same there if
BANK is a multiple of 256. For that, `align_1` is a gap that puts the
first handler of the second bank at the same address modulo 256 as
`ymxr_tick0`.

**The claim list.** `claims` has these pieces:

| Piece | Operation |
|---|---|
| `claims_1` | At the end of a call, compare the key and call the entries. |
| `claims_2` | Read the list at init. |
| `claims_3` | Write the next entry's key and update the call site. |
| `claims_4` | Loop over entries using the table of claims and restores. |
| `claims_5` | Write select masks in the timer table. |
| `claims_6` | Return. |
| `claims_7` | Perform claims at init and write masks. |
| `claims_8` | In the SNDH core, clear explicit timers in the claims byte, and write the counts of Timers C and D for their restores. |

Between `claims_5` and `claims_6` two pieces write the masks that the
tests of a sync read: `claimsync_1`, in the block `claimsync`, and in a
core with the lookup `claimcopysync_1`, in `claimcopysync`, for copy
from frame.

Each effect also has a block, `claim0` for effect 0. It has the claim
(`claim0_1`), the restore (`claim0_2`), the test at the stop
(`claim0_3`) and that at init (`claim0_4`). These two tests are for
explicit timers, for which init uses the list, and stop restores the
timer.

Without the block `claims` its call is left out as well. A tune that
plays once then goes on from its last write to `ymxr_clpast`, which
counts the rows. Every other tune without a claim list goes on directly
to the next row, with or without the block. Init goes on to the claims,
and stop to the releases.

## The library

The linker does not read the source. It works on the binary of the whole
core and a text file that describes it, `<core>.pieces`. The build
writes both for each core, to `go/binaries/data`. Each line of the text
file is one record, for example:

```
piece square_1 1644 1738
piece square0_1 9696 9752
mask 15414 square
zero 15638 synced
twin square0_2 square0_1
align lt0_1 28 21078 0 20942
field 52 2 claims_8..effect3_6+1
sources 8 1122 1134 1142
slots 2 20 6840 7998
```

The offsets differ from release to release.

**Record types.** An offset is counted from the first byte of the core.

| Record | Fields in order | Link operation |
|---|---|---|
| `piece` | Name, start, exclusive end | Process pieces in core order. |
| `mask` | Offset of `ymxr_k_<prefix>`, prefix | Set bit i in the word if the tunes need the block `<prefix>i`. |
| `zero` | Offset of `ymxr_z_<prefix>`, prefix | For each omitted `<prefix>i`, set word i of the four-word table to 0, the offset of the table's first byte. |
| `twin` | Second-bank piece, first-bank piece | Copy the first-bank piece into the second bank. |
| `align` | Gap, B, A, N, optional W | Adjust the gap length to preserve page alignment. |
| `field` | Offset, width in bytes, pieces with coefficients | Adjust a signed byte or word for omitted pieces. |
| `sources` | Coefficient, offsets of words | Adjust each word for a workspace with room for fewer sources. |
| `slots` | Coefficient, offsets of words | Adjust each word for a workspace with smaller slots. Only for a buffered core without deferred starts. |

**Alignment.** In both cores, `(end of gap + B) mod 256` must equal `(A +
N) mod 256`.

- For the gap of a lookup instance, B is the distance from the end of
  the gap to the base of the read of the page. A is the offset of
  `ymxr_ref`, and N the reference of the effect, relative to A. W is the
  offset of the word in `ymxr_refat` that has N.
- For `align_1`, B and N are 0 and A is the offset of `ymxr_tick0`.

**Fields.** A field is a number in the core that changes if a piece is
left out: a displacement relative to the program counter, a branch, or
the difference of two labels in a table. Its record has the pieces
between the two ends of that distance, each with a coefficient c. If a
piece of L bytes is left out, `-c × L` is added to the field. Several
pieces that follow one another in the list, with the same coefficient,
are written as the first and the last name with `..` between them, and
then c.

**The words of the workspace.** A `sources` record has the words that
become c smaller for each source for which the workspace has less room,
and a `slots` record those that become c smaller for each byte that a
slot is smaller. Most of these words are displacements from the first
byte of the workspace. For them c is 8 or 16, and 2 for the slots. The
build finds them by assembling the core with `YMXR_SOURCES` 1 lower, and
with `YMXR_SLOT` 2 lower. It then assembles the core with 0 sources and
with the smallest slot, 42 bytes. If the length of the core changes, or
if a word does not change in proportion, the build stops.

**How does the build find the fields?** It assembles the core, and reads
the labels of the pieces from an object file of rmac. With
`-dYMXR_PAD_<piece>=1` an assembly has P more zero bytes at the
`ENDPIECE` of that piece, where P is `YMXR_PADSIZE`. All labels after it
move by P, and a field across the end of the piece changes by c × P.

A field is the distance between two labels. The pieces across which it
refers therefore follow one another in the core, and have the same c: 1
if the field becomes larger, and -1 if it becomes smaller. With an
assembly for each piece the build would find them one by one, but a core
has up to 517 pieces. It finds them from a few assemblies instead:

1. It makes 16 sets of pieces. Each piece is in two of them. A random
   generator with a fixed seed draws these two.
2. It assembles the core for each set, with 256 bytes after each piece of
   the set. If rmac fails because a displacement is out of range, or if
   the set has more than 127 pieces, it splits the set in two halves.
3. A field is a word whose high byte changes. The change is the number of
   padded pieces between the two labels. The build compares these numbers,
   one for each assembly, with those of every run of pieces.
4. If the numbers fit two runs, it makes one more set, which has another
   number for each of the two, and goes back to step 2.
5. It assembles a core without the lookup once more, with 2 bytes after
   every piece, and compares each byte with its value according to the
   fields. A field of a single byte only changes here.

The core with the lookup has gaps, which only keep their lengths if P is
a multiple of 256. Step 5 is left out for this core. In a core above 32
KB a word is compared modulo 2^16, because with the added bytes, and
before pieces are left out, it can be outside the signed range. A short
branch across 256 bytes cannot be assembled, or is found here. All
fields in the files of the 96 cores are words. `ymxr_envinit`
(`68k/player/play.S`) uses distances of one byte between the labels
`ymxr_noise` and `ymxr_played`, so a new piece must not begin or end
between them.

- A size such as `TW2_SIZE` in `68k/player/handlers.S` must be measured
  from the first handler to the end of its piece. Measured to the next
  handler, it would change if the first one is left out.
- For twins the bytes are added to both, so that the banks have the same
  layout. The record has their coefficient together, with the name of
  the first one. That is enough, because they have the same length and
  are always left out together.
- If the size of the core changes in another way, if the numbers of a
  word fit none of the runs, or if step 5 finds a difference, the build
  stops. The cause can be a branch for which rmac uses another size at
  another distance. Write its size in the source.
- rmac writes a `lea` with a forward displacement of 32,768 to 65,535
  bytes without an error, and its address is then wrong. If a core has
  such a displacement, the build stops. Load the address in two steps
  there, as `68k/player/init.S` does for `ymxr_env0`.

## The link

The switches determine the core and its text file. From that core the
linker copies the pieces of the blocks that are needed, in the same
order, and everything that is not in a piece. The *loss* of a piece is
its size before the link minus that after it. It can be negative, since
a gap can become longer. The new offset of a byte is the old one minus
the losses of all pieces before it.

**The gaps.** The linker sets the length of each gap, in order, to
`(A + N - B - gap start) mod 256`, with the new offsets. If two twins
would have different losses, that is an error. It does this in two ways,
and keeps the shorter result, or the first if they are the same:

1. With the reference N that each effect has in the whole core.
2. With a new N, chosen at the first gap of each W so that this gap is 0
   bytes. If another effect already has that N, it is increased by 2,
   modulo 256, until it is free. A W without a gap begins with its N of
   the whole core, and is changed in the same way if needed.

The N that was chosen is written at W. The four references must be
different modulo 256, because the pages are placed by them (BINARIES.md
5.6).

**Short loops.** With the block `loop`, the start and the remap of a
square are left out as well: the pieces `square0_3` to `square3_3`,
`lookup_8` and `lookup_10`. The code of `loop` comes directly after them
and does both, for a square and for a short loop. In the whole core the
pieces of a square come first and `ymxr_k_four` is 0, so it plays as a
core without short loops.

**The fields.** From each field that was kept, c × loss is subtracted
for each piece in its record. If the result does not fit the field, that
is an error. Then the masks are written, and the `zero` records are
applied.

<a id="the-workspace"></a>

**The workspace.** The whole core has room in its workspace for 127
sources, 16 bytes each, because a source column has seven bits. A
buffered core also has two slots of `FRAME_MAX` bytes there (BINARIES.md
2.12). An SNDH file plays only the subtunes in it, so the linker
reduces both:

- With S sources in the subtune that has the most, the workspace is
  2,032 - 16 × S bytes smaller. Copy from frame counts as a source.
- The two slots get the size of the largest slot that a subtune needs
  with a G of 0. In a core with deferred starts every slot is 272 bytes,
  and the slots keep that size.

The linker subtracts c times the difference from each word in the
`sources` and `slots` records. One of these words is the size of the
workspace at offset 20 of the core. A field with `FRAME_MAX` in the
descriptor keeps its value. The number of cycles stays the same, because
only displacements and constants change.

A host player (BINARIES.md 7) keeps the workspace of the whole core,
because a host can load a tune with more sources than the tunes for
which the player was linked.

**What are the `zero` records for?** A reference to a label in a piece
that was left out is, after the link, one to the next byte that was
kept, plus the offset of the label. That can be the address of another
handler. A start on a sync target compares the running handler with the
entries of a table, and must not find such an address. The entries of
handlers that were left out are therefore 0, the address of the table
itself. The table of `buzzer` has the size of a call in the code of each
effect. Init writes instructions into the code of an effect whose word is
not 0.

**The descriptor** is the first 40 bytes of the core, before all pieces,
and its flags do not change (BINARIES.md 2.2). Init measures the reach
of the ticks from the first handler that was kept, which can be the head
of a sync handler, to the last. In a core with the lookup and in a
buffered core, the offset of the first handler, at 26, is changed. The
area for the pages comes directly after the linked core, in the size that
is needed (BINARIES.md 3.1).

## Figures

How much does the link save? The first table has the sizes of the whole
cores, and the third one the size of the linked core for each tune. A
tune without effects needs only the common code.

| Core | Complete bytes |
|---|---:|
| plain | 20,152 |
| the deferred start | 23,238 |
| the lookup | 44,814 |
| the lookup and the deferred start | 57,198 |

| Plain core | Linked bytes | Share | Block bytes omitted |
|---|---:|---:|---:|
| Tune without effects | 1,570 | 8% | 18,582 |

| tune | the core | the blocks kept | bytes |
|---|---|---|---|
| `chambers.ymxr` | plain | none | 1,570 |
| `circus.ymxr` | plain | none | 1,570 |
| `copy-from-frame.ymxr` | the lookup | square, square2, counted, counted0, countedthree, countedthree1, several, effect0, effect1, effect2, effects, copy, buzzer, buzzer0, buzzercopy | 11,906 |
| `sync-targets.ymxr` | the lookup | synced, synced0, synced2, synced3, several, effect0, effect2, effect3, effects, copy, sync, copysync | 15,244 |
| `sync.ymxr` | the lookup and the deferred start | two, two2, envelope, envelope0, general2, several, effect0, effect2, effects, defer2, copy, sync, copysync, align | 14,410 |
| `sync-volume.ymxr` | the lookup and the deferred start | synced, synced0, general1, general2, several, effect0, effect1, effect2, effects, map1, map2, defer1, lookup, lk, lk1, lk2, sync, align | 17,220 |
| `sync-even.ymxr` | plain | synced, synced0, several, effect0, effects, sync | 7,704 |
| `sync-heads.ymxr` | the lookup | synced, synced0, synced2, synced3, several, effect0, effect2, effect3, effects, copy, sync, copysync | 15,244 |
| `sync-copies.ymxr` | the lookup and the deferred start | synced, synced0, synced2, synced3, general0, several, effect0, effect2, effect3, effects, defer0, copy, copydefer, sync, copysync, copysyncdefer, align | 18,372 |
| `sync-starts.ymxr` | plain | square, square1, synced, synced0, synced2, synced3, several, effect0, effect1, effect2, effect3, effects, rate0, ratesync0, sync | 10,582 |
| `sync-start-copies.ymxr` | the lookup and the deferred start | synced, synced0, synced1, synced3, general2, several, effect0, effect1, effect2, effect3, effects, map2, defer2, lookup, lk, lk2, copy, sync, copysync, align | 22,168 |
| `counted.ymxr` | plain | square, square1, counted, counted0, counted1, counted2, counted3, several, effect0, effect1, effect2, effect3, effects | 7,074 |
| `cut.ymxr` | the lookup | counted, counted0, general0, effect0, effects, map0, cut, cut0 | 8,174 |
| `cuts.ymxr` | the lookup and the deferred start | counted, counted0, general0, general2, effect0, effect2, effects, map0, defer0, cut, cut0, align | 11,674 |
| `deferred.ymxr` | the deferred start | general0, general3, effect0, effect3, effects, defer0, defer3 | 5,624 |
| `envelope-counted.ymxr` | plain | envelope, envelope0, several, effect0, effects | 4,852 |
| `envelope.ymxr` | plain | two, two0, several, effect0, effects | 4,836 |
| `fine-zero.ymxr` | plain | none | 1,570 |
| `four-timers.ymxr` | plain | square, square0, one, one2, general0, general1, general3, effect0, effect1, effect2, effect3, effects, buzzer, buzzer2 | 6,714 |
| `mapped.ymxr` | the lookup and the deferred start | square, square2, counted, counted1, two, two3, general0, general2, several, effect0, effect1, effect2, effect3, effects, map0, map1, map2, map3, defer2, lookup, lk, lk0, lk2, lc, lc1, lt, lt3, align | 16,302 |
| `plays-once.ymxr` | plain | none | 1,570 |
| `preempt.ymxr` | plain | square, square0, general1, effect0, effect1, effects | 4,098 |
| `retune.ymxr` | plain | one, one0, effect0, effects, rate0, ratesync0, buzzer, buzzer0 | 4,296 |
| `synergy.ymxr` | plain | square, square0, square1, effect0, effect1, effects, rate0, rate1 | 4,244 |
| `turrican-2-dtx7.ymxr` | plain | general1, effect1, effects | 3,288 |
| `turrican-2.ymxr` | plain | general1, effect1, effects | 3,288 |
| `turrican.ymxr` | plain | general1, effect1, effects | 3,288 |
| `voices.ymxr` | plain | two, two1, two3, three, three0, three2, several, effect0, effect1, effect2, effect3, effects, buzzer, buzzer2 | 8,078 |
| `claims.ymxr` | plain | square, square0, square1, square3, effect0, effect1, effect3, effects, claims, claim1, claim3 | 5,790 |
| `pitch-cut.ymxr` | the lookup | general3, effect0, effect1, effect2, effect3, effects, map3, cut, cut3, lookup, lk, lk3, lc, lc3, pitch, pitch0, pitch1, pitch2 | 16,220 |
| `pitch.ymxr` | the lookup | effect0, effect1, effect2, effects, pitch, pitch0, pitch1, pitch2 | 8,802 |
| `pitch-deferred.ymxr` | the lookup and the deferred start | general3, effect0, effect1, effect2, effect3, effects, map0, map3, defer0, cut, cut0, cut3, lookup, lk, lk3, lc, lc3, pitch, pitch0, pitch1, pitch2, pitchcut, pitchcut0, pitchcut1, pitchwait, pitchwait0, align | 22,600 |

`voices.ymxr` is a large one, because it uses all four effects, each
with a handler for two or three columns, and the start for several
columns.

For tunes with mappings, this table compares the blocks of the lookup
and the gaps with those of the whole core. The last column is by how
much the gaps that remain are shorter.

| Mapping tune | Instances kept | Kinds kept | Instances omitted | Init loops omitted | Bytes omitted | Gap reduction (bytes) |
|---|---:|---:|---:|---:|---:|---:|
| `mapped.ymxr` | 4 | 3 | 36 | 7 | 11,262 | 258 |
| `sync-volume.ymxr` | 2 | 1 | 38 | 9 | 11,890 | 176 |
| `sync-start-copies.ymxr` | 1 | 1 | 39 | 9 | 12,138 | 50 |
| `pitch-cut.ymxr` | 2 | 2 | 38 | 8 | 6,124 | -84 |
| `pitch-deferred.ymxr` | 2 | 2 | 38 | 8 | 11,808 | -222 |

## The check

The text files are written in each build. `LinkTest` checks that the
copy in the Java tool is the same as `go/binaries/data`, and checks the
figures above. It also checks that a link with every block is the whole
core again, byte for byte. In a core with the code for short loops, that
link is the core assembled with `-dYMXR_LOOPS=1`, and a link without
their blocks is the one with `-dYMXR_LOOPS=0`. `ParityTest` compares the
files and reports of `ymxr-sndh` in Java and Go, for every tune of the
kit, every switch, a set of two tunes, and ten tunes about short loops.

With `-linked`, the [rig](tools.md#linked-players) tests the player in
an SNDH file. It links the core itself too, with separate code, and
compares the two. The report of the tool does not list the blocks
without code, so the rig finds these in the rows of the tunes. Only
longs that the tool patches can differ. It compares the player with one
that was assembled for the tune, and what it plays with the model. The
tunes are:

| Input | Tunes | Options |
|---|---|---|
| Kit | 32 | Each combination below, full length |
| `ym/test` | 11 | Plain core |
| Deferred starts | 20 | `-defer -map`, each combination, every tick |
| Mappings | 33 | `-map`, each combination, every tick |
| Cuts | 18 | `-map`, each combination, every tick |
| Pitch sources | 27 | `-map`, each combination, every tick |
| Copy from frame | 7 | `-map`, each combination, every tick |
| Sample of `YM_CORPUS` | Varies | `-linked -corpus` |

The combinations are plain, `-lean`, `-abs -perf`, `-lean -abs` and
`-perf -lean`.

`RigCallsTest` runs the rig for all sixteen combinations of `-abs`,
`-lean`, `-perf` and the fill `-lazy -restore2`. The tunes determine
whether there are deferred starts and the lookup, so this tests all 32
cores, with and without the fill.

- Two jobs, `linked`, run `-linked -kit -defer -map` with `-frames24`, on
  the kit and the tunes with deferred starts, mappings, cuts and pitch
  sources.
- One job, `generated`, runs `-linked -generated20 -seed0`. Each tick is
  compared with the model, and each frame with the record of the reader.
  Every operation, shape, effect and target must occur in these tunes.
  How they are made is in [generated tunes](tools.md#generated-tunes).
- The job `rig` runs `-onlyloops`, with and without `-linked`. A tune
  starts every kind of source over every other one, on players with a
  handler for each row of the short loops. Each tick is compared with
  the model.
- The same job runs `-ticked -linked -map` on `cut.ymxr` and
  `cuts.ymxr`. Each frame and each tick of the linked buffered player is
  compared with the plain player.
- The same job runs `-blocks -map` on six kit tunes, with and without
  `-abs`, and with and without the fill `-lazy -restore2`. Init, stop, a
  switch and a restore of the linked buffered player are compared with
  those of the whole core. A [use of a block that was left
  out](tools.md#linked-players) is an error.

<a id="plan"></a>

## Linker design

The first linkers, in Java and Go, were behind the flag
`ymxr-sndh -link`. They were for 32 cores, and `RigCallsTest` had eight
combinations of switches. Since #342 linking is the default for the
tools that write SNDH files, and for the binaries kit.

**Why is there no block for each register?** Because most of them would
almost never be left out. The first frame of a dump sets the tone
periods, the volumes and R7. Only R6 and R11 to R13 stay unset in a tune
that is never heard with noise or with the envelope
([tools.md 7.7](tools.md#7-ymxs-to-ymxr-ymxs-to-sndh-and-ymxs-to-prg)).

A block for R11 to R13 would leave out 138 bytes in 442 of the 544 dumps
of the corpus. It needs new pieces, a rule in each linker, and a second
form of the code in init that reads these columns. Instead, init writes
branches past the steps of the three registers (`ymxr_envinit`) if no
row of the tune sets one. The steps stay in the player, because another
tune of the set can use them.

**Why does each effect have a reference that the linker can choose?**
The first instance of an effect then does not need a gap. Only the later
ones do, for the same offsets into a page modulo 256. When this was
built, the instances and the gaps together stayed at 4,188 bytes. The
words of the descriptors, the masks and the loops in init made
`YMXR_sndh-map.bin` 270 bytes larger than with a fixed distance,
`LOOK_STRIDE`. The first table has the sizes today.

Later changes were the blocks for each effect (#340), the search of the
rows for counted handlers (#366) and `several` (#367). What the blocks
`effects` and `lookup` save is in [sizes](sizes.md).
