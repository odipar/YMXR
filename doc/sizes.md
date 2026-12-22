# Player sizes

The [linker](LINKER.md) puts only the code in a player that its tunes
need. This document has the size of each part.

**How much RAM does the player need?** Add four sizes: the code that
every player has, called the *floor*, the code for the effects of the
tune, the bound tune, and the workspace. Most tunes need little code. Of
544 dumps, 461 needed only the floor of the plain core, 1,464 bytes.

**What did sharing code save?** Steps 6 and 7 of a play call write the
last registers. One copy of them instead of two saved 130 bytes in each
player. The mean play call became 24 to 40 cycles longer, and ticks cost
the same as before.

## Appendix - linked bytes and cycle counts

<details>
<summary>Corpus totals, fixed code and effect blocks</summary>

## The corpus

Every dump of the corpus of experiments.md is linked from the plain
core. `YM_CORPUS` is the folder of that corpus.

| blocks kept | dumps | bytes |
|---|---|---|
| none | 461 | 1,464 |
| effect1, effects | 69 | 2,862 |
| square, square0, effect0, effects | 12 | 3,116 |
| square, square0, square1, effect0, effect1, effects | 2 | 3,960 |

Two changes made the floor smaller. The work for the effects became a
separate block, `effects`, and steps 6 and 7 are there once. Before
both, the floor was 2,752 bytes. The single entry for play
(BINARIES.md 2.9) later added 110 bytes to every player.

| Corpus | Dumps | Player bytes | Floor share | Previous bytes | Reduction |
|---|---|---|---|---|---|
| Plain core | 544 | 917,694 | 87% | 1,543,122 | 41% |

## The floor

The floor has the entries of the SNDH core, the frame procedure, and the
part of init and stop that every tune needs. Init and stop run once for
each tune, so they do not count for the limit of a play call
(requirements.md R4.5).

## The work for the effects

Each block `effect0` to `effect3` has the code for one timer. The block
`effects` has the code of init and stop that all effects share.

| work | piece | bytes |
|---|---|---|
| the SNDH core's claim of the timer | `effectN_6` | 10 |
| the SNDH core's put-back of the timer | `effectN_7` | 68 |
| init's claim of the timer | `effectN_8` | 40 |
| stop's release of the timer | `effectN_9` | 32 |
| the loop that resolves the sources | `effects_1` | 154 |
| the check of a source's reach | `effects_2` | 76 |
| the highest effect of the tune, and the links of the general handler | `effects_3` | 82 |
| the second bank's pass and the effects' records cleared | `effects_4` | 42 |
| the shape tests and the effects' heads | `effects_5` | 166 |
| the routines that link a general handler and write the end of a handler | `effects_6` | 84 |
| the tables of the heads and the resets | `effects_7` | 32 |
| `ymxr_rem` | `effects_8` | 64 |
| the timers' table | `effects_9` | 32 |

| Plain core block | Bytes |
|---|---|
| Timer per effect | 150 |
| Shared effects | 732 |
| Frame, handler and timer per effect | 648 to 668 |
| `several` | 1,502 |

</details>

<details>
<summary>Cost of sharing register writes and other possible savings</summary>

## One copy of steps 6 and 7

Steps 6 and 7 write registers 11, 12, 8 to 10 and 7. Bits of the shape
column mark a 0 in registers 11 and 12. An earlier player had a second
copy of the two steps, for rows whose shape byte is 0, which did not
test these bits. `68k/test/sizes/two-copies.patch` puts that copy back.

With one copy every row tests the bits. A row with a nonzero shape byte
no longer needs the branch to the second copy, so some calls are shorter
(plan.md).

| Change | Dumps | Frames per dump | Mean call (cycles) | Single call (cycles) | Tick (cycles) | Bytes saved |
|---|---|---|---|---|---|---|
| One copy | 11 | 1,000 | +24 to +40 | -22 to +40 | 0 | 130 |

## A few cycles more

Two more savings are possible. What they would cost in cycles is not
measured.

- The effects could share their code. Each step would then read a
  register more.
- `several` could use a loop over the columns. Each start would then be
  longer.

The handlers of the ticks should stay as they are. A digidrum has
thousands of ticks a second, so there every cycle counts.

</details>

<details>
<summary>Sizes by dump, lookup code and checks</summary>

## The dumps of ym/test

| dump | blocks kept | bytes | with the second copy |
|---|---|---|---|
| Big - Samantha Fox Strip Poker 6 | none | 1,464 | 1,594 |
| Chambers of Shaolin 5 - you blew it! | none | 1,464 | 1,594 |
| Circus Attractions  2 | none | 1,464 | 1,594 |
| DBA 2 | square, square0, effect0, effects | 3,116 | 3,246 |
| DBA 5 | square, square0, effect0, effects | 3,116 | 3,246 |
| Digidrum preempt, built | square, square0, effect0, effect1, effects | 3,782 | 3,912 |
| Retrigger retune, built | one, one0, effect0, effects | 2,936 | 3,066 |
| Synergy Credits | square, square0, square1, effect0, effect1, effects | 3,960 | 4,090 |
| Turrican - world 4-3 | effect1, effects | 2,862 | 2,992 |
| Turrican 2 - world completed 1 | effect1, effects | 2,862 | 2,992 |
| capture | none | 1,464 | 1,594 |

| Floor | Bytes |
|---|---|
| Plain | 1,464 |
| Plain with two copies | 1,594 |
| Deferred | 2,262 |
| Lookup | 2,610 |
| Lookup and deferred | 3,880 |

## The cores with the lookup

A tune with cuts needs a core with the lookup (LINKER.md). But the block
`lookup`, with the code for transformations, is linked only if a tune
also has a mapping, or is of version 10. The floor of these cores has
the descriptors of the kinds of source, `ymxr_kindof` and `ymxr_runrow`,
which starts and changes of the cut use.

| Linked bytes | Lookup only | Lookup and deferred |
|---|---|---|
| `lookup` block | 2,710 | 3,034 |

| Tune | Without block | With block |
|---|---|---|
| `cut.ymxr` | 7,478 | 10,188 |

## The check

- `SizesTest` compares the tables here with `go/binaries/data`, and with
  a player that it assembles from a patched copy of `68k`. It also
  checks which blocks each dump of `ym/test` needs. With `YM_CORPUS` set
  it checks the counts of the corpus.
- `-onlysizes` in the rig plays both players against the model, and
  counts their cycles.

</details>
