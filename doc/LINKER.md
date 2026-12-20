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

<a id="the-player-today"></a>

## Player sizes before linking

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

In the plain core each effect needs 436 to 456 bytes of frame code
(excluding square and one-row starts), a 68-byte general handler and
[timer code](sizes.md). `several` adds 1,374 bytes of routines and
128 of tables.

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

Lookup sizes are in bytes without deferred starts. Gaps span 0 to 255
bytes.
Squares and one-row sources store entries in the handler.

**Find the lookup instances.** Follow playback from row 0. Track each
effect's target, mapping and possible sources. On a running timer add
the deferred source to the set a remap can reach. At each wrap resume
at the repeat row. Stop when the combined state of all four effects
recurs there.

**Common code.** Always include the SNDH entries, init and `YMXR_stop`
outside effect processing, `YMXR_play`, register steps and tables, mask
words and parked place. Lookup cores also retain effect references,
kind descriptors, `ymxr_kindof` and `ymxr_runrow` for starts and recuts.

Init selects start branches from the source shapes in each tune. Only
a start of the corresponding kind on that effect reaches a specialised
handler. Counted and multi-column starts call `several`. Other
one-column sources use the general handler.

### Pieces

A block groups byte ranges called *pieces*. In `68k/player/pieces.S`,
`PIECE` and `ENDPIECE` define `ymxr_p_<piece>` and `ymxr_e_<piece>`
without emitting bytes. Number pieces within a block. For example,
`square_1` links squares at init and `square_2` contains four squares.

**Handler layout.** Each kind has a separate init loop and consecutive
equal-sized handlers. Visit the four effects. Link and advance one
handler only for a set mask bit (`ymxr_k_square` for squares). Deferred
and multi-column starts read a four-entry table (`ymxr_at_two` for
two columns). Each entry is relative to the table and changes when
handlers are omitted.

For nested ticks the general, square and one-row loops patch the level
drop in all four handlers. Unclaimed timers never run those handlers.

**Frame order for effect 0.** The head, remainder and general handler
belong to `effect0`. Other effects use the same macro.

| Piece | Path |
|---|---|
| `effect0_1` | Head through the shape branch |
| `square0_3` | Square start |
| `one0_3` | One-row start |
| `cut0_1` | Read cut column in lookup core |
| `map0_1` | Mapped start and remap in lookup core |
| `defer0_1` | Arm or read pending start in deferred core |
| `effect0_5` | Remainder |

The last start path in `cut0_1` falls through to `map0_1`. Each effect
falls through to the next retained effect.

Init derives all four branch displacements from one layout. Add the
distance to the head's end, the linked distance to the destination
piece and the offset within it. Only the middle term changes. Per
effect, `ymxr_resets` stores that term for the one-row start, cut,
remap, deferred start and remainder. Use `bne.w` to reach the one-row
start across the square start.

The linker sets one bit per retained effect in each mask word. Init
selects a path only if both the tune condition and the effect bit match.

| Path | Mask | Tune condition | Otherwise |
|---|---|---|---|
| Remap | `ymxr_k_map` | Maps a value | Use identity |
| Cut | `ymxr_k_cut` | Version 11 | Use the uncut head branch and place reset |
| Deferred start | `ymxr_k_defer` | Defers a start | No pending start |

Effects without mapping columns retain identity. Only effects with
deferred starts can have a pending start. `cut_1` contains the cut
routines. After a start or recut under a cut, remap uses `cut_2` and
arming a deferred start uses `cut_3`.

| Piece | Contents |
|---|---|
| `lookup_1` | Mapped start and remap up to `cut_2` |
| `lookup_2` | Remap after `cut_2` |
| `lookup_3` | Page routines except `ymxr_runrow` |
| `lookup_4` | Init page fill after the transformation block test |
| `lookup_5` | Fill error return (-1) and list entry read |
| `lookup_6` | Lookup kind loop routines |
| `lookup_7` | Fill kind table without pages |

Deferred cores place `ymxr_rehook` between `lookup_2` and `lookup_3`.
Init calls fill for every tune. Without a transformation block, as in
version 11 without mappings, fill returns at the test (BINARIES.md 1.2).

**Handler banks.** In `deferred.S`, `PIECE2` pairs each handler with
its twin in the first bank. Keep or omit both. The banks retain the
same order and layout. Their separation BANK decreases by the bytes
removed from the first bank. Each installer belongs to its effect's
deferred start block.

Init patches read sites, head branches and place resets from three
four-effect tables. `ymxr_kept` in `68k/player/init.S` skips entries
with a clear `ymxr_k_effect` bit. The full core sets all four. An
unused effect branches to the next active effect or the register steps.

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

For each of the original 32 cores the build stored the full binary
and a `<core>.pieces` text file in `go/binaries/data`. Each line is
one record.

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

**Finding fields.** Assemble the marked core and read the piece
labels from rmac's listing. Reassemble for each piece with
`-dYMXR_PAD_<piece>=1`. At `ENDPIECE` insert P = `YMXR_PADSIZE`
zero bytes. Later labels move by P and crossing fields by c × P.

| Core | Pads in bytes | Field detection |
|---|---|---|
| Without lookup | 2 and 256 | Changed bytes at 2 locate fields. At 256 a word's high byte changes and a byte field stays constant. |
| With lookup | 256 and 512 | Gaps keep their lengths. The changed high byte locates a word at an even offset. |

Both changes must equal c × P. Beyond 32 KB compare words modulo 2^16.
Padding can exceed signed range before linking removes pieces. A
256-byte pad cannot detect a byte-sized label difference. The source
uses none. A short branch across such a pad fails assembly or field
detection. All 32 tables contain only word fields.

- Measure sizes such as `TW2_SIZE` in `68k/player/handlers.S` from the
  first handler to its piece end. Measuring to the next handler would
  change the size when the first is omitted.
- Pad both twins together to preserve the bank layout. Record their
  combined coefficient under the first twin. Equal lengths and joint
  removal make one adjustment sufficient.
- Reject unexpected size changes or bytes unexplained by both pads.
  Specify branch sizes explicitly if rmac changes one with distance.

## The link

Select the core and table for the requested switches. Keep pieces of
required blocks in core order. Define a piece's loss as original size
minus linked size. A gap can grow, making its loss negative. Subtract
all preceding losses to locate any retained byte.

**Place gaps.** In order, use the linked offsets to set each retained
gap's length to `(A + N - B - gap start) mod 256`. Reject unequal losses
between twins. Try two layouts and keep the shorter, first on a tie.

1. Use the original reference N for each effect.
2. At the first retained gap for each W, choose N for zero gap. If
   already used, advance by 2 modulo 256 until free. For W without a
   retained gap start at the original N and resolve collisions likewise.

Write the chosen N at each W. Page placement requires four distinct
references modulo 256 (BINARIES.md 5.6).

**Patch retained fields.** Subtract c × loss for each crossed piece.
Reject values outside the field's range. Skip fields in omitted pieces.
Update masks and apply `zero` records.

A label in an omitted piece retains its offset from the piece start,
now the next retained byte. This can alias a retained handler. For
sync targets a start compares the running handler with table entries.
Zero omitted entries so they point to the table itself.

**Descriptor.** Keep the original flags in the first 40 bytes before
all pieces (BINARIES.md 2.2). Init measures reach from the first
retained handler (a sync handler head if present) to the last. For
lookup cores adjust the first handler offset at 26. Size and place
the page area immediately after the linked core (BINARIES.md 3.1).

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

Each build generates the link tables. `LinkTest` compares the Java
resources with `go/binaries/data`, checks the figures above and requires
a link with every block to reproduce the core byte for byte.
`ParityTest` compares Java and Go `ymxr-sndh` files and reports for
every kit tune, switch and a two-tune set.

With `-linked`, the rig extracts the player from the SNDH. It compares
the core with an independent link except for patched longs, and the
player with a separate assembly. It then compares playback with the model.

| Input | Tunes | Options |
|---|---|---|
| Kit | 28 | Each combination below, full length |
| `ym/test` | 11 | Plain core |
| Deferred starts | 20 | `-defer -map`, each combination, every tick |
| Mappings | 33 | `-map`, each combination, every tick |
| Cuts | 17 | `-map`, each combination, every tick |
| Copy from frame | 5 | `-map`, each combination, every tick |
| Sample of `YM_CORPUS` | Varies | `-linked -corpus` |

The combinations are plain, `-lean`, `-abs -perf`, `-lean -abs` and
`-perf -lean`.

`RigCallsTest` covers all sixteen combinations of `-abs`, `-lean`,
`-perf` and the fill `-lazy -restore2`. Tune effects select deferred
starts and lookups, covering 32 cores with and without the fill.

- Four `linked` jobs run `-linked -kit -defer -map` with `-frames24`
  on the kit, deferred starts, mappings and cuts.
- Two `generated` jobs run `-linked -generated20 -seed0`. Compare each
  tick with the model and each frame with the reader's record. Require
  every operation, shape, effect and target in the coverage line. See
  [generated tunes](tools.md#generated-tunes) for the inputs and rules.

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
