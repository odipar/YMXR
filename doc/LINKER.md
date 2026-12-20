# The linker

A tool links a player for one song out of blocks, the blocks the song
runs, where a release ships 32 cores today and a tool picks one by the
song's effects byte (issue #329). This document defines the blocks, the
library they come in, the link, and how a linked player is checked.

The SNDH writers link by default. `-carried` writes the full core
selected by the switches. A player linked from any of the 32 cores
leaves out the frame code, the handlers and the timer code of each
effect the song does not run, and init's and stop's work for the effects
where the song runs none; each handler of an effect whose rows start no
source of the handler's kind, with its start in the effect's frame code;
each lookup instance of an effect that maps no source of the instance's
kind; the remap and the deferred start of an effect that maps no value
or defers no start, in both banks of a core with the deferred start; and
the paths that read the cut column of an effect that cuts no source,
with the cut's routines where the song cuts none. The plan at the end
lists what is done and what follows.

## The player today

The player is one assembly, `68k/YMXR.S`, and each core has every handler
kind for all four effects. Its regions, from rmac's listing of the plain
player and of the player with the lookup in:

| region | plain | with the lookup |
|---|---|---|
| the jump table | 12 | 12 |
| init | 1,574 | 2,810 |
| `YMXR_stop` and `YMXR_play` | 208 | 208 |
| the frame | 2,774 | 5,006 |
| the frame's read-site tables | 156 | 284 |
| the general handler, four effects | 272 | 272 |
| the square's | 112 | 112 |
| the one-row source's | 80 | 80 |
| the counted handler of one column | 304 | 304 |
| the handler of two columns | 376 | 376 |
| the handler of three columns | 480 | 480 |
| the counted handler of two columns | 408 | 408 |
| the counted handler of three columns | 512 | 512 |
| the place's reset of several columns | 308 | 124 |
| the start of several columns | 1,066 | 1,066 |
| `ymxr_rem` | 64 | 64 |
| the mask words | 16 | 40 |
| the tables of the instances of the general handler, the square and the one-row source | | 24 |
| the timers' table, the tables of instances and the parked place | 162 | 162 |
| the lookup's routines | | 3,496 |
| the cut's routines | | 2,730 |
| copy from frame's routines, handlers and frame values | | 1,852 |
| the sync's register steps, frame values, sync lengths and init's work | 1,088 | 1,088 |
| the register steps of a tune that syncs and copies from frame | | 882 |
| the handlers of a target of a sync, four effects, their start, their map's rows, the frame's writes of their sync lengths and frame values, the sync at a start and init's loop | 3,066 | 3,536 |
| the lookup instances and the gaps before them, ten kinds | | 6,182 |
| the claim list's routines, each effect's claim and restore, and the writes of the select masks | 1,382 | 1,460 |
| the player | 14,370 | 33,546 |

The handlers are 2,544 bytes of the plain player. A song whose sources are
general and square sources runs 384 of them.

## Blocks

A block is the code and data a player runs for one part of a song:

- an effect's block, `effect0` to `effect3`, is its frame code but for
  the pieces below, its general handler and its timer code: the claim of
  its timer at init, the record of the claim and the put-back of the
  timer in the SNDH core, and its release at stop. A song needs it where
  its effects byte sets the effect's bit, bits 0 to 3, in a tune of the
  song;
- `effects` is init's and stop's work for the effects: the loop that
  resolves the sources and the check of their reach, the links of the
  general handlers and the level's drop, the effects' records, the shape
  tests and the effects' heads, `ymxr_rem` and the timers' table, which a
  song needs where it needs an effect's block;
- an effect's remap's block, `map0` to `map3`, in a core with the
  lookup, is the start through a transformation and the remap in the
  effect's frame code, which a song needs where a tune maps a value, bit
  5 of its effects byte, and a row sets the effect's mapping column;
- an effect's deferred start's block, `defer0` to `defer3`, in a core
  with the deferred start, is the paths of the effect's frame code that
  arm and read a pending start, and the effect's installer, which a song
  needs where a tune defers a start, bit 4, and a row of the effect does:
  its control column with bit 7 and bit 3 set (SPEC.md 1.9);
- an effect's cut block, `cut0` to `cut3`, in a core with the lookup, is
  the paths of the effect's frame code that read the cut column, which a
  song needs where a tune of version 11, bit 6 of its effects byte, has
  a row that sets the effect's cut column (SPEC.md 1.11). A start and a
  recut under a cut run the counted kind of the source's columns, so the
  effect then needs, for each source a start under a cut 1 to 127 or a
  recut puts on the counted handler, the counted handler of its columns
  through the identity, or the counted lookup instance of its columns
  where a transformation runs it, each with its kind's loop of init. The
  link reads which by a walk of the rows, as for the lookup instances. A
  recut leaves two handlers running, which need no counted kind: the
  square's under cut 0 or its rows 0 and 1, and the one-row source's, of
  one column repeating its row, under any cut. A source of one row and
  several columns, or one that plays once, runs another handler, which a
  recut moves to the counted kind of its columns. The song needs the
  effect's remap's block and `cut`, and `several` where a recut to cut 0
  leaves a source on the counted handler, whose place's reset under cut
  0 runs `ymxr_widereset`;
- `cut`, in a core with the lookup, is the cut's routines and the paths
  of the deferred start and the remap under a cut, which a song needs
  where it needs an effect's cut block;
- `lookup`, in a core with the lookup, is the lookup's routines and
  tables: the start through a transformation, the remap, the page
  routines, init's fill of the pages and the routines of the lookup
  kinds' loops, which a song needs where a tune is of version 10 or maps
  a value, bit 5 of its effects byte;
- a handler's block, such as `square1`, is one handler of one kind on
  one effect, and for a square and a source of one row the start of the
  kind in the effect's frame code, which a song needs where the effect's
  rows start a source of that kind: its source column with bit 7 set and
  the source's number (SPEC.md 1.8.3);
- a kind's block, such as `square`, is init's loop over the kind's
  handlers, which a song needs where it needs a handler of the kind;
- `synced` is the kind of the handler of a target of a sync, the counted
  handler of two columns with the sync at its head, which a start on a
  target of a sync, 25 to 27, runs at every shape of source, and copy from
  frame on a separate path (SPEC.md 5.1): beside init's loop, the map's
  rows of the three targets, the start of several columns init aims each
  effect's call at for a tune that syncs a voice, which sends such a start
  to the handler and every other start on to the start it ran before, the
  start of copy from frame on the handler, the end of the counted start and
  the place's reset init aims each effect's calls at for such a tune, which
  write the second place into the handler's head, and the frame's writes of
  each handler's sync lengths and, in a tune that copies from frame, of its
  voice's frame values and of the immediates of its writes, at level 7
  (SPEC.md 4.4.1, 5.1), and the sync at a start, which init aims each
  effect's select site at for such a tune, with its read of a voice's row
  (SPEC.md 4.3 step 7);
- `several` is the start of a source of several columns and the routines
  it calls, which a song needs where a start is of a counted source or of
  one of several columns;
- a lookup instance's block, such as `lt1`, is one instance of one lookup
  kind on one effect and the gap before it, which a song needs where the
  effect maps a source of that kind through a transformation: a start of
  the source with the effect's mapping not 0, or a remap of the running
  source to a mapping not 0 (SPEC.md 1.10);
- a lookup kind's block, such as `lt`, is init's loop over the kind's
  instances, which a song needs where it needs an instance of the kind;
- `copy`, in a core with the lookup, is copy from frame: the frame values,
  the start of copy from frame, at the frame and through a
  transformation, the frame's register steps that leave a register copy
  from frame runs on to the ticks, and init's work for a tune that copies
  from frame, which a song needs where a row of a tune starts it, bit 7 of
  the tune's effects byte (SPEC.md 3.1.7). Copy from frame runs the counted
  handler of its target's columns, `counted`, `envelope` or
  `countedthree`, so the effect needs that handler's block on it, its
  kind's block and `several`; through a transformation, the counted lookup
  instance of its columns, as the lookup instances below read them; and
  where a recut moves it under a cut, the counted kind the effect's cut
  block reads. In a core without the lookup, `copy` is init's test that
  reports -1 for a tune that copies from frame, which a link leaves out,
  since such a song links on the core with the lookup;
- `sync` is the sync at a frame: the register steps of R0 to R5 of a tune
  that syncs a voice, their frame values, the voices' sync lengths, the
  target each effect's running handler writes, and init's work for such a
  tune, bit 7 of byte 10 of its bound tune (BINARIES.md 1.5), which a song
  needs where a tune of it syncs a voice, a tune of version 13, 14 or 15,
  or of version 16 that marks the sync (SPEC.md 3.3, 4.4.1);
- `copysync`, in a core with the lookup, is the register steps of R0 to
  R5 of a tune that syncs a voice and copies from frame, and init's work
  for them, which a song needs where a tune of it does both;
- `claims` is the claim list: the comparison at the end of a call and the
  entries it performs, init's read of the list and its claims at init, the
  writes of the select masks in the timers' table, and the SNDH core's
  test that leaves the explicit timers out of its claims byte, which a
  song needs where a bound tune of it has a claim list, bit 5 of byte 10
  (BINARIES.md 1.1; SPEC.md 3.6);
- an effect's claims block, `claim0` to `claim3`, is the claim and the
  restore of the effect's timer, init's test that leaves the effect to the
  list and stop's restore in place of the release, which a song needs
  where the claim list of a tune of it names the effect;
- `claimsync` is the writes of the select masks in the sync's tests, which
  a song needs where a tune of it has a claim list and syncs a voice;
- `claimcopysync`, in a core with the lookup, is the writes of the select
  masks in the tests of the sync under copy from frame, which a song needs
  where a tune of it has a claim list, syncs a voice and copies from
  frame;
- `align`, in a core with the deferred start and the lookup, is the gap
  before the second bank, which every song needs.

| kind | a handler | its start in the frame code | a source of the kind |
|---|---|---|---|
| `square` | 28 | 124 | one column, two rows, repeating to row 0 |
| `one` | 20 | 44 | one column, one row, repeating to row 0 |
| `counted` | 76 | in `several` | counted, one column |
| `two` | 94 | in `several` | marked, two columns |
| `three` | 120 | in `several` | marked, three columns |
| `envelope` | 102 | in `several` | counted, two columns |
| `countedthree` | 128 | in `several` | counted, three columns |
| `synced` | 406 | in `several` | two columns on a target of a sync, at every shape (SPEC.md 5.1) |

Sizes are in bytes, of the plain core. An effect's block is its frame
code but for the two starts, 436 to 456 bytes, its general handler, 68,
and its timer code, which sizes.md lists with the pieces of `effects`;
`several` is 1,374 bytes of routines and 128 of tables.

| lookup kind | an instance | init's loop | a source of the kind, mapped to a target |
|---|---|---|---|
| `lk` | 60 | 72 | one column, of the general handler |
| `lc` | 68 | 76 | counted, one column |
| `lt` | 86 | 80 | marked, two columns, below `setNoiseA` |
| `ln` | 86 | 80 | marked, two columns, `setNoiseA` or past it |
| `lb` | 112 | 92 | marked, three columns, `setBuzzer` |
| `lv` | 112 | 92 | marked, three columns, another target |
| `le` | 94 | 88 | counted, two columns, below `setNoiseA` |
| `lf` | 94 | 88 | counted, two columns, `setNoiseA` or past it |
| `lg` | 120 | 100 | counted, three columns, `setBuzzer` |
| `lh` | 120 | 100 | counted, three columns, another target |

Sizes are in bytes, of the core with the lookup in and without the
deferred start. A gap is 0 to 255 bytes. A square and a source of one
row keep their entries in their handler, and run no lookup instance.

A song's lookup instances are read from its rows as a player reads
them: each effect's target, its mapping and the sources it runs, row by
row, and past the last row from the repeat row again until the four
effects' state at the repeat row is one they have had there before. A
deferred start on a running timer adds its source to the ones a remap
reaches.

The rest is in every linked player: the SNDH core's entries, init and
`YMXR_stop` but for their work for the effects, `YMXR_play`, the frame's
register steps and its tables, the mask words and the parked place, and
in a core with the lookup the effects' references and the table of the
kinds' descriptors, `ymxr_kindof` and `ymxr_runrow`, which a start and a
recut under a cut read. A source of one column that is none of the
shapes above runs the general handler. The frame reaches an effect's
handler of a kind on a start on that effect of a source of that kind
alone. Init writes the branch that picks a start's shape from the shapes
of every source of the tune, and a start of a source of several columns
or a counted source calls the routines of `several`. A path to a block
the song does not need is a path no row of the song runs.

### Pieces

A block is one or more pieces: runs of bytes of the core, each between
the labels `ymxr_p_<piece>` and `ymxr_e_<piece>`, which the macros
`PIECE` and `ENDPIECE` of `68k/player/pieces.S` define. A piece is named
for its block and numbered within it: `square_1` is init's loop over the
squares, `square_2` the four squares. Neither macro writes a byte, so the
core a release ships is the same with the pieces marked.

Init links each handler kind in a loop over its four handlers, and each
loop is a piece of the kind's block. The handlers of one kind are one
after the other, all of one size, so the handlers a player keeps are too:
the loop walks the four effects, and links a handler and steps past it
where the effect's bit in the kind's mask, `ymxr_k_square` for the
square, is set. The start of several columns and the deferred start read
an effect's handler out of a table of the kind's four, `ymxr_at_two` for
two columns, each entry the handler's distance from the table, which the
link moves as it leaves handlers out. The level drop of a tick that nests
is written in the loop of each kind it is in: the general handler, the
square and the one-row source. The word is written into all four
effects' handlers, since a timer the tune does not run is left
unclaimed and its handlers do not run.

Each effect's frame code is pieces, one after another: the head,
`effect0_1` for effect 0, up to the branch that tells the two shapes
apart; the start of a square, `square0_3`, a piece of the effect's
square's block; the start of a source of one row, `one0_3`, of the
effect's one-row source's block; in a core with the lookup, the paths
that read the cut column, `cut0_1`, a piece of the effect's cut block,
and the start through a transformation and the remap, `map0_1`; in a
core with the deferred start, the paths that arm and read a pending
start, `defer0_1`; and the rest, `effect0_5`. The head, the rest and the
general handler are pieces of the effect's block, and an effect's frame
code falls through to the next one the player has. The last path of the
cut's piece, a start, falls through into the remap's piece.

Init writes the branches of every effect out of one effect's distances,
since one macro lays the four out. A distance from a site in the head to
a target past it is the distance to the head's end and from the first
byte of the target's piece, which a link keeps as they are, and init
adds the bytes from the head's end to that piece in the effect:
`ymxr_resets` lists them an effect, to the one-row source's start, the
cut's piece, the remap's, the deferred start's and the rest, words the
link moves as it leaves a piece out. The branch that tells the shapes
apart is a word, `bne.w`, as it reaches the one-row source's start past
the square's.

Init aims an effect's branches at the remap's piece where the tune maps
a value and the effect's bit in the word `ymxr_k_map` is set, at the
cut's where the tune is of version 11 and its bit in `ymxr_k_cut` is,
and at the deferred start's where the tune defers a start and its bit in
`ymxr_k_defer` is; the other paths otherwise, the ones a tune that maps
no value or defers no start runs. A link writes each word with the
effects it keeps the piece of. An effect whose mapping column no row
sets keeps the identity, and one whose rows defer no start has no start
pending, so on those paths it runs as it did on the others. An effect
whose bit in `ymxr_k_cut` is clear runs a tune of version 11 as one that
cuts no source, its head's branch and its place's reset included. The
cut's routines are the piece `cut_1`, and its paths in the deferred
start's arming and in the remap `cut_3` and `cut_2`, which run where a
start or a recut under a cut has run.

The lookup's routines and tables are the pieces `lookup_1` to
`lookup_7`: the start through a transformation and the remap up to
`cut_2`, the remap past it, the page routines but for `ymxr_runrow`,
init's fill of the pages past its test of the transformation block, the
fill's return of -1 and its read of a list's entry, the routines of the
lookup kinds' loops, and the table of a fill kind without pages. In a
core with the deferred start, `ymxr_rehook`, which a deferred start
runs, is between the second piece and the third. Init calls the fill for
every tune, and the fill returns at its test where the bound tune has no
transformation block, as a tune of version 11 that maps no value has
none (BINARIES.md 1.2).

A core with the deferred start has a second bank of handlers, BANK bytes
past the first, the same handlers in the same order (deferred.S). Each
handler of the second bank is a piece of its twin's block, marked by
`PIECE2`, which names the twin: a link leaves both out or keeps both,
so the banks keep one layout, and BANK, a difference of two labels,
moves by the bytes the first bank loses. Each effect's installer is a
piece of the effect's deferred start's block. Init writes each effect's
read sites, the branch at its head and its place's reset out of three
tables, which list all four effects. The word `ymxr_k_effect` has a bit
an effect the player has, all four in a core as carried, and init
leaves the entries of an effect whose bit is clear as they are
(`ymxr_kept` in `68k/player/init.S`). The branch at the head of an
effect a tune does not run reaches the next effect the tune runs, or
the register steps past the last.

A lookup instance reads its pages at an offset modulo 256 that its
effect's reference sets (BINARIES.md 5.6). Each instance is two pieces
of its block: the gap before it, `lt0_1`, zero bytes that put the
instance's page read on that offset, and the instance, `lt0_2`. A link
keeps the gap of an instance it keeps at the length that puts the page
read on the offset in the linked player, and can pick each effect's
reference: init and the page routines read the four out of `ymxr_refat`,
a word an effect past `ymxr_ref`. Init links each lookup kind in a loop
over its four instances, a piece of the kind's block: it reads each
instance's distance from `ymxr_tick0`, the general handler of effect 0,
out of the kind's descriptor in `ymxr_kinds`, a word an effect, which
the link moves, links the instance where the effect's bit in the kind's
mask, `ymxr_k_lt` for two columns, is set, and computes the page byte of
the instance's page 0 from the instance's address and its effect's
reference. A start and a remap read the instance out of the same
descriptor, and a square's or a one-row source's out of `ymxr_at_square`
and `ymxr_at_one`. In a core with the deferred start, each gap and each
instance of the second bank is a twin of the first bank's, and
`align_1`, the gap before the second bank, puts its first handler on the
offset modulo 256 of `ymxr_tick0`, the handler it copies: BANK is a
multiple of 256, and the two banks read their pages at one offset.

The claim list's pieces are the block `claims`: the site at the end of a
call, its comparison and the call of the entries, `claims_1`; init's read
of the list, `claims_2`; the write of the next entry's key and of the
site, `claims_3`; the loop over a call's entries and its table of the
claims and the restores, `claims_4`; the writes of the select masks in
the timers' table, `claims_5`, then the return, `claims_6`; init's claims
at init and its writes of the masks, `claims_7`; and the SNDH core's test
that clears the explicit timers in its claims byte, `claims_8`. Between
`claims_5` and `claims_6` come the writes of the masks in the sync's
tests, `claimsync_1`, the block `claimsync`, and with the lookup in, in
the tests of the sync under copy from frame, `claimcopysync_1`, the block
`claimcopysync`. Each effect's claim, `claim0_1` for effect 0, its
restore, `claim0_2`, stop's test that restores an explicit timer in place
of the release, `claim0_3`, and init's test that leaves an explicit effect
to the list, `claim0_4`, are the effect's claims block, `claim0`. A link
that leaves `claims` out leaves the site out, and the end of a call
reaches `ymxr_clpast` after the last write; init and stop then fall
through each effect's test into its claim at init and its release, as the
default core of release 0.26.0 does.

## The library

The library of a core is the core as carried and a table of its pieces
and fields, `<core>.pieces` beside it in `go/binaries/data`. The build
cuts it from the assembly of each of the 32 cores as it assembles them.

The table is text, a line each:

```
piece square_1 1172 1208
piece square0_1 5626 5654
mask 8776 square
zero 12660 synced
twin square0_2 square0_1
align lt0_1 28 13850 0
field 52 2 claims_8..effect3_6+1
```

A `piece` line is the piece's name, its first byte and the byte past its
last, offsets from the core's first byte, in the core's order. A `mask`
line is the offset of a word at the label `ymxr_k_<prefix>` and the
prefix: a link writes the word with bit i set where it keeps the block
`<prefix>i`. A `zero` line is the offset of a table of four words at the
label `ymxr_z_<prefix>` and the prefix: a link writes word i with 0, the
table's first byte, where it leaves the block `<prefix>i` out. A `twin`
line is a piece of the second bank and the piece of the first it copies.
An `align` line is a gap, a piece whose length a link sets, and three
numbers B, A and N: the byte B past the gap's end is N bytes past the
byte at offset A, modulo 256, in the core and in a linked core. For a
lookup instance's gap B is the distance from the gap's end to the base
of the instance's page read, A the offset of `ymxr_ref` and N its
effect's reference past it, and a fifth number W is the offset of the
word of `ymxr_refat` that is N; for `align_1` B is 0, A the offset of
`ymxr_tick0` and N 0. A `field` line is a value of the core that moves
where a piece is left out: its offset, its width in bytes, a word or a
byte, and for each piece whose end it refers across, the piece's name
and the coefficient c. A run of pieces that follow one another in the
table's `piece` lines with one coefficient is one word: the first
piece's name, `..`, the last piece's name and c. The value is signed,
and a link that leaves out a piece of L bytes moves it by -c times L: a
displacement through the program counter, a branch, or a difference of
two labels in a table.

The build cuts the table with pads. It assembles the core once with the
pieces marked, reads each piece's labels from rmac's listing, and then
assembles the core once for each piece with `-dYMXR_PAD_<piece>=1`, where
`ENDPIECE` writes YMXR_PADSIZE zero bytes past the piece's last byte. A
pad of P moves every label past the piece's end P bytes on, so a value
that refers across the end moves by c times P. Two pads define each field:

- with a pad of 2, every byte that moves belongs to a field;
- with a pad of 256, the high byte of a word field moves, and a byte
  field moves by 0;
- the field moves by c times 2 and by c times 256 exactly.

A value the source means as a size, such as `TW2_SIZE`, the bytes of a
handler of two columns, is a difference of two labels in one piece: one
measured from the first handler to the second would move when the first
is left out, as a distance does. The sizes in `68k/player/handlers.S` are
measured to the end of the first handler's piece.

A piece of the second bank is padded with its twin, both at once, since
a pad past one alone breaks the layout the assembly checks: the field
moves by c times 2 for the two together, and the table records c under
the twin of the first bank. A link leaves the two out together, and
the two are one length, so a field moves by c times that length.

A core with the lookup is padded 256 and 512 bytes, which leave each
gap's length as it is: a field moves by c times 256 and c times 512, and
is a word at an even offset, its high byte the byte that moves. A field
of a core past 32 KB is read modulo 2^16: a pad moves its value past the
range of a signed word, and a link that leaves pieces out moves it back.
A byte field across a pad of 256 would move by 0: the source has no byte
that is a difference of two labels, and a branch of a byte's
displacement across the pad is out of its reach, an error of the
assembly or of the cut.

The cut fails where a padded core is not P bytes longer, which a branch
whose size rmac picks by its distance makes, or where a byte moves that
no field of the two pads explains. The source then names the branch's
size. The 32 tables of this version have word fields alone.

## The link

The link reads the core of the song's switches, its table and the blocks
the song needs. It writes the core's bytes in order with every piece of a
block the song does not need left out and each gap it keeps at the
length its align line sets, moves each field in the bytes it keeps by -c
times the bytes each piece it refers across loses, writes each mask with
the blocks it keeps, and writes the table of each zero line with 0 for
each block it leaves out.

The link sets the gaps in the core's order: a gap's length is the
distance, modulo 256, from the gap's first byte in the linked core to
the byte its align line names there, less B, where the linked offset of
a byte is its offset less the bytes each piece before it loses. A gap
loses its length in the core less its length linked, which can be less
than 0. A piece of the second bank loses what its twin loses, and the
link fails where it does not.

The link sets the gaps twice, and keeps the setting with fewer bytes,
the first on a tie:

1. on each effect's reference as the core has it, N of each align line;
2. on each effect's reference picked at the first gap of a W the link
   keeps, in the core's order: the N that gap is 0 bytes for, or the
   first 2 bytes on from it, modulo 256, that no reference picked
   before is on. A W of no gap the link keeps is the core's N, or the
   first 2 bytes on from it that no reference picked is on.

The link writes each W with the N of the setting it keeps. The four
references are on four offsets modulo 256, as the page area places the
effects' pages by them (BINARIES.md 5.6).

Pieces leave and none moves, so a field refers to the same label it did.
A field for a label in a piece left out keeps the label's distance from
the piece's first byte, counted from the next byte the link keeps. That
byte can be the label of a handler the link keeps, so the table of the
handlers of a target of a sync, which a start compares the running
handler with, has a zero line: the entry of a handler left out is the
table's first byte, apart from every handler. The link fails where a
value no longer fits its field. A field in a piece left out is left out
with it.

The descriptor of BINARIES.md 2.2 is in the first 40 bytes, before every
piece, and a linked core is read as the core it was linked from: the
flags word is the core's, and init measures the reach from the first
handler kept, the head of a handler of a target of a sync where the link
keeps one, to the last. In a core with the lookup the word at 26, the
offset of the first handler kept, is a field, which the link moves. The
page area follows the linked core (BINARIES.md 3.1), and a writer
measures it against the linked core.

## Figures

The blocks of its core each tune of the conformance kit keeps, the core
it links, and the bytes of that core linked for it: the plain core, of
15,074 bytes, the core with the deferred start in, of 20,036 bytes, the
core with the lookup in, of 34,268 bytes, or the core with the lookup
and the deferred start in, of 47,266 bytes.

| tune | the core | the blocks kept | bytes |
|---|---|---|---|
| `chambers.ymxr` | plain | none | 1,354 |
| `circus.ymxr` | plain | none | 1,354 |
| `copy-from-frame.ymxr` | the lookup | square, square2, counted, counted0, countedthree, countedthree1, several, effect0, effect1, effect2, effects, copy | 10,098 |
| `sync-targets.ymxr` | the lookup | synced, synced0, synced2, synced3, several, effect0, effect2, effect3, effects, copy, sync, copysync | 14,672 |
| `sync.ymxr` | the lookup and the deferred start | two, two2, envelope, envelope0, several, effect0, effect2, effects, defer2, copy, sync, copysync, align | 13,680 |
| `sync-volume.ymxr` | the lookup and the deferred start | synced, synced0, several, effect0, effect1, effect2, effects, map1, map2, defer1, lookup, lk, lk1, lk2, sync, align | 16,252 |
| `sync-even.ymxr` | plain | synced, synced0, several, effect0, effects, sync | 7,132 |
| `sync-heads.ymxr` | the lookup | synced, synced0, synced2, synced3, several, effect0, effect2, effect3, effects, copy, sync, copysync | 14,672 |
| `sync-copies.ymxr` | the lookup and the deferred start | synced, synced0, synced2, synced3, several, effect0, effect2, effect3, effects, defer0, copy, sync, copysync, align | 17,276 |
| `sync-starts.ymxr` | plain | square, square1, synced, synced0, synced2, synced3, several, effect0, effect1, effect2, effect3, effects, sync | 10,132 |
| `sync-start-copies.ymxr` | the lookup and the deferred start | synced, synced0, synced1, synced3, several, effect0, effect1, effect2, effect3, effects, map2, defer2, lookup, lk, lk2, copy, sync, copysync, align | 21,410 |
| `counted.ymxr` | plain | square, square1, counted, counted0, counted1, counted2, counted3, several, effect0, effect1, effect2, effect3, effects | 6,756 |
| `cut.ymxr` | the lookup | counted, counted0, effect0, effects, map0, cut, cut0 | 7,308 |
| `cuts.ymxr` | the lookup and the deferred start | counted, counted0, effect0, effect2, effects, map0, defer0, cut, cut0, align | 10,550 |
| `deferred.ymxr` | the deferred start | effect0, effect3, effects, defer0, defer3 | 4,856 |
| `envelope-counted.ymxr` | plain | envelope, envelope0, several, effect0, effects | 4,340 |
| `envelope.ymxr` | plain | two, two0, several, effect0, effects | 4,324 |
| `fine-zero.ymxr` | plain | none | 1,354 |
| `four-timers.ymxr` | plain | square, square0, one, one2, effect0, effect1, effect2, effect3, effects | 4,960 |
| `mapped.ymxr` | the lookup and the deferred start | square, square2, counted, counted1, two, two3, several, effect0, effect1, effect2, effect3, effects, map0, map1, map2, map3, defer2, lookup, lk, lk0, lk2, lc, lc1, lt, lt3, align | 15,228 |
| `plays-once.ymxr` | plain | none | 1,354 |
| `preempt.ymxr` | plain | square, square0, effect0, effect1, effects | 3,540 |
| `retune.ymxr` | plain | one, one0, effect0, effects | 2,772 |
| `synergy.ymxr` | plain | square, square0, square1, effect0, effect1, effects | 3,692 |
| `turrican-2.ymxr` | plain | effect1, effects | 2,698 |
| `turrican.ymxr` | plain | effect1, effects | 2,698 |
| `voices.ymxr` | plain | two, two1, two3, three, three0, three2, several, effect0, effect1, effect2, effect3, effects | 6,718 |
| `claims.ymxr` | plain | square, square0, square1, square3, effect0, effect1, effect3, effects, claims, claim1, claim3 | 5,384 |

A tune of general sources alone, with no effect, links 1,354 bytes, 9% of
the core: the blocks are 13,720 bytes of it. `voices.ymxr` runs all four
effects, keeps a handler of two or three columns on each and the start of
several columns, and links 6,718. `mapped.ymxr` keeps 4 lookup instances
of 3 kinds and links 15,228 bytes of 47,266: the 36 instances and the 7
loops of init it leaves out are 11,804 bytes, and the gaps it keeps are
378 bytes shorter than in the core. `sync-volume.ymxr` keeps 2 lookup
instances of 1 kind and links 16,252 bytes of 47,266: the 38 instances and
the 9 loops of init it leaves out are 12,452 bytes, and the gaps it keeps
are 280 bytes shorter than in the core. `sync-start-copies.ymxr` keeps 1
lookup instance of 1 kind and links 21,410 bytes of 47,266: the 39
instances and the 9 loops of init it leaves out are 12,684 bytes, and the
gaps it keeps are 166 bytes shorter than in the core.

## The check

- The build cuts each table in every build, and LinkTest requires the
  table under `go/binaries/data` to be the one the classes carry.
- LinkTest requires a link that keeps every block to be the core byte
  for byte, and reads the figures above.
- ParityTest requires `ymxr-sndh` to write the same file and
  report in the Java and the Go trees, for each tune of the kit, each
  switch and a set of two.
- The rig's `-linked` plays each tune on the player `ymxr-sndh` links for
  it, cut out of the SNDH file, against the model. It first requires the
  tool's core to be the rig's link of the assembled core, its patched
  longs aside, and the player in the core to be the player assembled
  alone. The 28 tunes of the kit play their whole length as the
  specification reads on linked players of the plain core, `-lean`, `-abs
  -perf`, `-lean -abs` and `-perf -lean`, and the 11 dumps of `ym/test` on
  the plain core. Under `-defer -map` the 20 tunes of the check of
  deferred starts, and under `-map` the 33 tunes of the check of tunes
  that map a value, the 17 of the check of cuts and the 5 of the check of
  copy from frame, play every tick against the model on the players linked
  for them, with each of those switches.
- RigCallsTest runs `-linked -kit -defer -map` at `-frames24` with each of
  the sixteen sets of `-abs`, `-lean`, `-perf` and the fill `-lazy
  -restore2`, in the four jobs `linked` of the workflow: the kit, the 20
  tunes of the deferred starts, the 33 that map a value and the 17 that
  cut a source on the players linked for them. A tune's effects pick the
  deferred start and the lookup, so the sixteen sets run the 32 cores of a
  linked player, each with and without the fill.
- The rig's `-generated` plays tunes its generator draws over the rows
  the specification allows, each written through `ymxs-to-ymxr` and
  following every rule of YMXS's check: starts of each source shape on
  each effect, at the frame and deferred, on an idle timer and a running
  one, at the running rate and setting the source column alone; retunes,
  stops, remaps between transformations and to and from the identity,
  starts under a cut and recuts, rows that set the target column alone,
  repeat rows, and sets of several subtunes, each mapping a value or not
  and deferring a start or not, which `-linked` links as one.
  RigCallsTest runs `-linked -generated20 -seed0` with each of the
  sixteen sets, in the two jobs `generated` of the workflow, every tick
  against the model and every frame against the reader's record, and
  requires each of those operations, each shape, each effect and each
  target in the coverage line of the run.
- `-linked -corpus` plays a spread of the dumps of `YM_CORPUS` on the
  players linked for them.

## Plan

1. The design: the blocks, the library's format and the link. Done.
2. The library: the pieces marked in the source and the tables cut by
   the build. Done for each effect's frame code, each handler and each
   lookup instance, in the 32 cores.
3. The linker, in the Java and the Go trees: the blocks a set needs,
   read from its sources and its effects, the link, and `ymxr-sndh
   -link`. Done.
4. The check: the rig plays the player linked for each fixture against
   the model. Done.
5. A register's steps as a block, for the registers no tune of a song
   sets, is left out. A dump writes every register on its first frame,
   R11 and R12 through bits 6 and 5 of the shape's column, and of the
   eleven fixtures of `ym/test` one, built by hand, leaves a register
   unset. The test of a register's bit that init needs costs every player
   more bytes than it saves a song that sets every register.
6. The cores with the lookup, whose instances keep their page offset
   modulo 256 through a gap the link sets. Done. The descriptors' words
   an effect, the masks and init's loops make `YMXR_sndh-map.bin` as
   carried 270 bytes larger than with the instances LOOK_STRIDE apart,
   and the instances and their gaps 4,188 bytes, as before.
7. Each effect's reference picked by the link, so the first instance
   of each effect it keeps needs no gap. Done.
8. RigCallsTest's matrix on linked players: each of the eight sets of
   switches. Done.
9. The starts of a square and of a source of one row as pieces of the
   handler's block, and each effect's remap and deferred start as blocks
   (#340). Done: init adds the bytes of the pieces an effect keeps, so
   two effects can keep different pieces, and aims an effect at the
   remap and the deferred start where the link keeps them.
10. The SNDH writers link by default (#342). The SNDH files of the
    binaries kit use the linked cores. Done.
11. The cut's paths of each effect's frame code and the cut's routines as
    blocks. Done: init aims an effect at the cut's piece where the link
    keeps it, and a tune of version 11 links from the cores with the
    lookup.
12. The counted kinds under a cut by a walk of the rows, as for the
    lookup instances (#366). Done: a source an effect starts under its
    whole table alone keeps its counted kind out of the link.
13. `several` beside an effect's cut block by the same walk (#367).
    Done: the cut's place's reset leaves a source of one row as it is,
    and a link keeps `several` for a song that cuts general sources only
    where a recut to cut 0 leaves one on the counted handler.
14. Each effect's timer code as pieces of the effect's block, and init's
    and stop's work for the effects as a block, `effects`, which a song
    that runs an effect keeps. Done: the pieces leave every instruction of
    the play call and the ticks as it is, and sizes.md has the bytes a
    song saves.
15. The lookup's routines and tables as a block, `lookup`, which a song
    keeps where a tune is of version 10 or maps a value. Done: a song that
    cuts a source and maps no value leaves it out, and sizes.md has the
    bytes it saves.
