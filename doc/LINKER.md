# The linker

By default the SNDH tools link a player for the entire set of
subtunes. Use `-carried` to include the full core selected by the
switches. See [the binary layouts](BINARIES.md#2-the-sndh-core) for
core variants and [player sizes](sizes.md) for the comparison.

The linker includes code according to the effects in the set.

- An unused effect needs no timer code, frame code or handlers.
  A set without effects also omits effect setup and cleanup.
- A handler and its start code apply only to sources of that kind.
  Lookup code applies only to mapped sources of that kind.
- Remaps, deferred starts and cuts require their corresponding paths.
  The selection applies to both banks of a deferred-start core.

The design below records the original 32 cores of issue #329. Read
the counts and assembly listings in that context.

## The player today

`68k/YMXR.S` assembles all handlers for four effects. These sizes in bytes
come from rmac's plain and lookup listings.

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
| the player | 14,356 | 33,522 |

The handlers are 2,544 bytes of the plain player. A song whose sources are
general and square sources runs 384 of them.

## Blocks

Each block contains code and data for one feature. Include it if any
subtune needs it. Bits below refer to the tune's effects byte.

| Block | Include when | Contents |
|---|---|---|
| `effect0` to `effect3` | Corresponding bit 0 to 3 set | Effect frame code, general handler, timer claim at init, SNDH save and restore, release at stop |
| `effects` | Any effect block included | Shared init and stop, source resolution and reach checks, general handler links, level drop, records, shape tests, effect heads, `ymxr_rem` and timer table |
| `map0` to `map3` | Lookup core, bit 5 set and a row sets this mapping column | Mapped starts and remaps |
| `defer0` to `defer3` | Deferred core, bit 4 set and this control column sets bits 7 and 3 (SPEC.md 1.9) | Arm and read the pending start, then install it |
| `cut0` to `cut3` | Lookup core, bit 6 set and a row sets this cut column (version 11 onward, SPEC.md 1.11) | Read the cut column |
| `cut` | Any effect cut block included | Shared cut, deferred start and remap paths under cuts |
| `lookup` | Version 10 or bit 5 set | Mapped starts, remaps, page routines and tables, initial page fill and lookup loops |
| `several` | Counted or multi-column start | Multi-column start and its supporting routines |

**Handlers.** Scan source starts (set bit 7 and source number, SPEC.md
1.8.3). Include one handler per effect and kind, such as `square1`, and
the initialisation loop for that kind (`square`). Square and one-row
blocks also include the start code.

For a nonzero mapping at start or a remap to a nonzero mapping (SPEC.md
1.10), include the matching lookup instance and preceding gap (`lt1`, for
example) and its kind's init loop (`lt`).

**Cuts.** Scan starts under cuts 1 to 127 and recuts. Include the counted
handler for each source width or its counted lookup instance for a
transformation, plus the corresponding init loop. Include the effect's
remap block and `cut`. Add `several` if a recut to cut 0 retains a counted
handler, since place reset then calls `ymxr_widereset`.

Two recuts retain the original handler. A square can use cut 0 or rows 0
and 1. A repeating one-row, one-column source can use any valid cut. A
one-row source with several columns or a play-once source switches to the
counted handler.

**Sync targets.** `synced` uses the counted two-column handler with a sync
first for targets 25 to 27 at every source width. Copy from frame uses a
separate path (SPEC.md 5.1). Include the init loop and three target map
rows. In a tune with sync, init redirects these operations.

- Multi-column starts select the sync handler for sync targets and the
  original start otherwise. Include copy from frame starts on that
  handler.
- Counted start completion and place reset write the second place into the
  handler head.
- At level 7, frame updates write sync lengths and, with copy from frame,
  voice frame values and write immediates (SPEC.md 4.4.1, 5.1).
- Select sites read the voice row for sync at start (SPEC.md 4.3 step 7).

**Copy from frame.** Include `copy` with bit 7 set and a copy start
(SPEC.md 3.1.7). It covers init, frame values, ordinary and mapped starts
and register steps that leave writes to ticks. Include `counted`,
`envelope` or `countedthree` by target width, the kind block and
`several`. Include the counted lookup instance for a transformation and
the required counted kind after a recut. Such tunes use a lookup core.
Other linked cores omit the init test that returns -1 for this feature.

**Other blocks** depend on bound byte 10 (BINARIES.md 1.1, 1.5). Test
combinations within each subtune.

| Block | Include when | Contents |
|---|---|---|
| `sync` | Bit 7 set, versions 13, 14, 15 or sync-enabled 16 | Init, register steps and frame values for R0 to R5, voice lengths and running targets (SPEC.md 3.3, 4.4.1) |
| `copysync` | Lookup core, sync and copy from frame | Combined R0 to R5 steps and init |
| `claims` | Bit 5 set | Read the claim list at init, apply initial claims and end-of-call entries, write select masks and exclude explicit timers from the SNDH claims byte (SPEC.md 3.6) |
| `claim0` to `claim3` | Claim list includes this effect | Claim and restore its timer, defer init to the list and restore at stop instead of releasing |
| `claimsync` | Claims and sync | Write select masks in sync tests |
| `claimcopysync` | Lookup core, claims, sync and copy from frame | Write select masks in sync tests under copy from frame |
| `align` | Every song on a deferred lookup core | Gap before the second bank |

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

The linker sets one bit per retained effect in each mask word. Init
selects a path only if both the tune condition and the effect bit match.

| Path | Mask | Tune condition | Otherwise |
|---|---|---|---|
| Remap | `ymxr_k_map` | Maps a value | Use identity |
| Cut | `ymxr_k_cut` | Version 11 | Use the uncut head branch and place reset |
| Deferred start | `ymxr_k_defer` | Defers a start | No pending start |

A tune can use a feature on just one effect. Other effects keep the
identity mapping if their rows omit the mapping column. A start is pending
only on an effect with a deferred start.

`cut_1` contains the cut routines. After a start or recut under a cut,
remap uses `cut_2` and arming a deferred start uses `cut_3`.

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

**Lookup alignment.** Each effect has a reference that fixes the offset of
its page reads modulo 256 (BINARIES.md 5.6). For each retained instance
the linker adjusts the zero padding (`lt0_1`) before the instance
(`lt0_2`) to preserve that offset. The linker can select each reference.
Init and the page routines read the four offsets from `ymxr_refat`, one
word per effect relative to `ymxr_ref`.

**Lookup selection.** Init loops over the four instances of each lookup
kind. The loop is part of that kind's block.

1. Read each instance's displacement from `ymxr_tick0`, the general
   handler for effect 0. The linker adjusts these words in the kind's
   descriptor in `ymxr_kinds`.
2. Link the instance if the effect bit is set in the kind's mask
   (`ymxr_k_lt` for two columns).
3. Compute the page byte for page 0 from the instance address and effect
   reference.

A start or remap uses the same descriptor to find the instance. For
squares use `ymxr_at_square`. For one-row sources use `ymxr_at_one`.

**Deferred start.** The second bank duplicates the gaps and instances in
the first. The gap `align_1` aligns its first handler with `ymxr_tick0`
modulo 256. BANK is a multiple of 256, so both banks read pages at the
same offset.

**Claim list.** The `claims` block contains these pieces.

| Piece | Operation |
|---|---|
| `claims_1` | At the end of a call, compare the key and call the entries. |
| `claims_2` | Read the list at init. |
| `claims_3` | Write the next entry's key and update the call site. |
| `claims_4` | Loop over entries using the table of claims and restores. |
| `claims_5` | Write select masks in the timer table. |
| `claims_6` | Return. |
| `claims_7` | Perform claims at init and write masks. |
| `claims_8` | In the SNDH core, clear explicit timers in the claims byte. |

Between `claims_5` and `claims_6`, `claimsync_1` in `claimsync` writes the
sync test masks. With lookup, `claimcopysync_1` in `claimcopysync` writes
the sync test masks used by copy from frame.

Each effect also has a block. For effect 0, `claim0` contains the claim
(`claim0_1`), restore (`claim0_2`), stop test (`claim0_3`) and init test
(`claim0_4`). For an explicit timer, stop restores it in place of release
and init leaves the claim to the list.

Omitting `claims` removes the call site. After the last write, control
reaches `ymxr_clpast`. Init falls through to each claim and stop to each
release, as in the default core of release 0.26.0.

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

**Record types.** Offsets count from the first byte of the core.

| Record | Fields in order | Link operation |
|---|---|---|
| `piece` | Name, start, exclusive end | Process pieces in core order. |
| `mask` | Offset of `ymxr_k_<prefix>`, prefix | Set bit i in the word for each retained block `<prefix>i`. |
| `zero` | Offset of `ymxr_z_<prefix>`, prefix | For each omitted `<prefix>i`, set word i of the four-word table to 0, the offset of the table's first byte. |
| `twin` | Second-bank piece, first-bank piece | Copy the first-bank piece into the second bank. |
| `align` | Gap, B, A, N, optional W | Adjust the gap length to preserve page alignment. |
| `field` | Offset, width in bytes, pieces with coefficients | Adjust a signed byte or word for omitted pieces. |

**Alignment.** In both cores, `(end of gap + B) mod 256` must equal `(A +
N) mod 256`.

- For a lookup gap, B is the distance from the gap's end to the base of
  the page read. A is the offset of `ymxr_ref`. N is the effect's
  reference relative to A. W is the offset of the word in `ymxr_refat`
  containing N.
- For `align_1`, B and N are 0 and A is the offset of `ymxr_tick0`.

**Fields.** A field can encode a PC-relative displacement, a branch or a
difference between two labels in a table. List each piece whose end the
reference crosses, with coefficient c. For consecutive `piece` records
with the same coefficient, write the first and last names separated by
`..`, followed by c. For each omitted piece of L bytes, add `-c × L` to
the field.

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

Compare the complete core with the linked bytes in each tune row.
For general sources without effects, the plain core links only the
common code.

| Core | Complete bytes |
|---|---:|
| plain | 15,060 |
| the deferred start | 20,022 |
| the lookup | 34,244 |
| the lookup and the deferred start | 47,242 |

| Plain core | Linked bytes | Share | Block bytes omitted |
|---|---:|---:|---:|
| General sources without effects | 1,354 | 9% | 13,706 |

| tune | the core | the blocks kept | bytes |
|---|---|---|---|
| `chambers.ymxr` | plain | none | 1,354 |
| `circus.ymxr` | plain | none | 1,354 |
| `copy-from-frame.ymxr` | the lookup | square, square2, counted, counted0, countedthree, countedthree1, several, effect0, effect1, effect2, effects, copy | 10,088 |
| `sync-targets.ymxr` | the lookup | synced, synced0, synced2, synced3, several, effect0, effect2, effect3, effects, copy, sync, copysync | 14,648 |
| `sync.ymxr` | the lookup and the deferred start | two, two2, envelope, envelope0, several, effect0, effect2, effects, defer2, copy, sync, copysync, align | 13,656 |
| `sync-volume.ymxr` | the lookup and the deferred start | synced, synced0, several, effect0, effect1, effect2, effects, map1, map2, defer1, lookup, lk, lk1, lk2, sync, align | 16,228 |
| `sync-even.ymxr` | plain | synced, synced0, several, effect0, effects, sync | 7,118 |
| `sync-heads.ymxr` | the lookup | synced, synced0, synced2, synced3, several, effect0, effect2, effect3, effects, copy, sync, copysync | 14,648 |
| `sync-copies.ymxr` | the lookup and the deferred start | synced, synced0, synced2, synced3, several, effect0, effect2, effect3, effects, defer0, copy, sync, copysync, align | 17,252 |
| `sync-starts.ymxr` | plain | square, square1, synced, synced0, synced2, synced3, several, effect0, effect1, effect2, effect3, effects, sync | 10,118 |
| `sync-start-copies.ymxr` | the lookup and the deferred start | synced, synced0, synced1, synced3, several, effect0, effect1, effect2, effect3, effects, map2, defer2, lookup, lk, lk2, copy, sync, copysync, align | 21,386 |
| `counted.ymxr` | plain | square, square1, counted, counted0, counted1, counted2, counted3, several, effect0, effect1, effect2, effect3, effects | 6,756 |
| `cut.ymxr` | the lookup | counted, counted0, effect0, effects, map0, cut, cut0 | 7,298 |
| `cuts.ymxr` | the lookup and the deferred start | counted, counted0, effect0, effect2, effects, map0, defer0, cut, cut0, align | 10,540 |
| `deferred.ymxr` | the deferred start | effect0, effect3, effects, defer0, defer3 | 4,856 |
| `envelope-counted.ymxr` | plain | envelope, envelope0, several, effect0, effects | 4,340 |
| `envelope.ymxr` | plain | two, two0, several, effect0, effects | 4,324 |
| `fine-zero.ymxr` | plain | none | 1,354 |
| `four-timers.ymxr` | plain | square, square0, one, one2, effect0, effect1, effect2, effect3, effects | 4,960 |
| `mapped.ymxr` | the lookup and the deferred start | square, square2, counted, counted1, two, two3, several, effect0, effect1, effect2, effect3, effects, map0, map1, map2, map3, defer2, lookup, lk, lk0, lk2, lc, lc1, lt, lt3, align | 15,218 |
| `plays-once.ymxr` | plain | none | 1,354 |
| `preempt.ymxr` | plain | square, square0, effect0, effect1, effects | 3,540 |
| `retune.ymxr` | plain | one, one0, effect0, effects | 2,772 |
| `synergy.ymxr` | plain | square, square0, square1, effect0, effect1, effects | 3,692 |
| `turrican-2.ymxr` | plain | effect1, effects | 2,698 |
| `turrican.ymxr` | plain | effect1, effects | 2,698 |
| `voices.ymxr` | plain | two, two1, two3, three, three0, three2, several, effect0, effect1, effect2, effect3, effects | 6,718 |
| `claims.ymxr` | plain | square, square0, square1, square3, effect0, effect1, effect3, effects, claims, claim1, claim3 | 5,384 |

`voices.ymxr` uses all four effects, a two- or three-column handler
for each and the start for several columns.

For tunes with mappings, compare the lookup blocks and padding with
the complete core. The last column is the reduction in the gaps that
remain after linking.

| Mapping tune | Instances kept | Kinds kept | Instances omitted | Init loops omitted | Bytes omitted | Gap reduction (bytes) |
|---|---:|---:|---:|---:|---:|---:|
| `mapped.ymxr` | 4 | 3 | 36 | 7 | 11,804 | 378 |
| `sync-volume.ymxr` | 2 | 1 | 38 | 9 | 12,452 | 280 |
| `sync-start-copies.ymxr` | 1 | 1 | 39 | 9 | 12,684 | 166 |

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

The original work covered 32 cores. These steps record what shipped and
the one optimisation left out.

1. Defined blocks, library format and linking.
2. Marked pieces in the source. Generated tables for frame code,
   handlers and lookup instances in all 32 cores.
3. Implemented Java and Go linkers and `ymxr-sndh -link`. Each set's
   sources and effects select the blocks.
4. Checked each fixture's linked player against the model.
5. Omitted per-register blocks. Dumps set all registers on the first
   frame, including R11 and R12 through shape bits 6 and 5. Only one of
   the eleven `ym/test` fixtures, built by hand, omits a register. The
   extra init test would enlarge every player for songs using all
   registers.
6. Added gaps to preserve lookup page offsets modulo 256. Descriptor
   words per effect, masks and init loops add 270 bytes to the carried
   `YMXR_sndh-map.bin` compared with `LOOK_STRIDE` spacing. Instances
   and gaps still total 4,188 bytes.
7. Chose a reference per effect so the first retained instance needs no
   gap.
8. Checked all eight switch combinations in `RigCallsTest`.
9. Split square and one-row starts into handler pieces. Split remaps and
   deferred starts into per-effect blocks (#340). Init sums retained
   piece sizes and locates the retained paths independently for each
   effect.
10. Made linking the default for SNDH writers and used linked cores in
    the binaries kit (#342).
11. Split cut paths and routines into blocks. Init locates each retained
    cut piece. Version 11 tunes use lookup-capable cores.
12. Scanned rows for counted handlers under cuts as for lookup instances
    (#366). Sources used only as whole tables need no extra counted
    handler.
13. Used the same scan for `several` (#367). Resetting place leaves a
    single row unchanged. For cuts on general sources, retain `several`
    only if a recut to 0 leaves a source on the counted handler.
14. Split timer code by effect. Grouped init and stop in `effects` for
    songs using effects. Play and tick instructions are unchanged.
15. Grouped lookup routines and tables in `lookup`. Retain them for
    version 10 or any mapping. A song with cuts alone omits them. See
    [sizes](sizes.md) for savings from both changes.
