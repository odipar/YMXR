# Player sizes

The [linker](LINKER.md) puts only the code in a player that its tunes
need. This document has the size of each part.

**How much RAM does the player need?** Add four sizes: the code that
every player has, called the *floor*, the code for the effects of the
tune, the bound tune, and the workspace. Most tunes need little code. Of
544 dumps, 461 needed only the floor of the plain core, 1,596 bytes.

**What did sharing code save?** Steps 3 to 5 of the register columns
(SPEC.md 4.4) write the envelope period, the volumes and the mixer. One
copy of them instead of two saves 112 bytes in each player. The mean
play call is up to 24 cycles longer, and ticks cost the same.

## Appendix - linked bytes and cycle counts

<details>
<summary>Corpus totals, fixed code and effect blocks</summary>

## The corpus

Every dump of the corpus of experiments.md is linked from the plain
core. `YM_CORPUS` is the folder of that corpus.

| blocks kept | dumps | bytes |
|---|---|---|
| none | 461 | 1,596 |
| general1, effect1, effects | 68 | 3,314 |
| general1, effect1, effects, rate1 | 1 | 3,378 |
| square, square0, effect0, effects | 1 | 3,350 |
| square, square0, effect0, effects, rate0 | 11 | 3,406 |
| square, square0, square1, effect0, effect1, effects, rate0, rate1 | 2 | 4,270 |

Two changes made the floor smaller. The work for the effects became a
separate block, `effects`, and steps 3 to 5 are there once. Before both,
the floor was 2,752 bytes. Release 0.44.0 added 210 bytes to the plain
core: 110 for the single entry for play (BINARIES.md 2.9), 88 for
cheaper steps for the registers, and 12 for DTX7. The other floors grew
by 182 to 216 bytes. The start of the envelope before a timer (SPEC.md
4.3.4) added 26 bytes to every floor.

| Corpus | Dumps | Player bytes | Floor share | Previous bytes | Reduction |
|---|---|---|---|---|---|
| Plain core | 544 | 1,013,842 | 86% | 1,543,122 | 34% |

## The floor

The floor has the entries of the SNDH core, the frame procedure, and the
part of init and stop that every tune needs. Init and stop run once for
each tune, so they do not count for the limit of a play call
(requirements.md R4.5).

## The work for the effects

Each block `effect0` to `effect3` has the code for one timer. The block
`effects` has the code of init and stop that all effects share. Exit of
the core also restores the counts of Timers C and D (BINARIES.md 2.8),
so effects 3 and 1 have more code.

| work | piece | bytes |
|---|---|---|
| the SNDH core's claim of the timer | `effectN_6` | 10 |
| the SNDH core's put-back of Timers A and B | `effectN_7` | 68 |
| that of Timer D, with the count that init found | `effect1_7` | 80 |
| that of Timer C, with the count 192 | `effect3_7` | 92 |
| init's claim of the timer | `effectN_8` | 40 |
| stop's release of the timer | `effectN_9` | 32 |
| the SNDH core's reads for the count of Timer D | `effect1_10` | 50 |
| the loop that resolves the sources | `effects_1` | 166 |
| the check of a source's reach | `effects_2` | 76 |
| the highest effect of the tune, and the links of the general handler | `effects_3` | 82 |
| the second bank's pass and the effects' records cleared | `effects_4` | 42 |
| the shape tests and the effects' heads | `effects_5` | 174 |
| the routines that link a general handler and write the end of a handler | `effects_6` | 84 |
| the tables of the heads and the resets, and the three shorter heads | `effects_7` | 114 |
| `ymxr_rem` | `effects_8` | 64 |
| the timers' table | `effects_9` | 32 |
| the copy of a shorter head | `effects_12` | 106 |
| the branch at the end of the loop that resolves the sources | `effects_13` | 4 |

| Plain core block | Bytes |
|---|---|
| Timer A or B | 150 |
| Timer C | 174 |
| Timer D | 212 |
| Shared effects | 944 |
| Frame, handler and timer per effect | 530 to 614 |
| `general0` to `general3`, each | 160 |
| `rate0` to `rate3`, each | 56 to 66 |
| `several` | 1,636 |

</details>

<details>
<summary>Cost of sharing register writes and other possible savings</summary>

## One copy of steps 3 to 5

Steps 3 to 5 (SPEC.md 4.4) write registers 11, 12, 8 to 10 and 7. Bits
of the shape column mark a 0 in registers 11 and 12. An earlier player
had a second copy of the three steps, for rows whose shape byte is 0,
which did not test these bits. `68k/test/sizes/two-copies.patch` puts
that copy back.

With one copy, one test covers registers 11 and 12 and the shape. Only a
row that sets one of the three tests the bits. A row with a nonzero
shape byte no longer needs the branch to the second copy, so some calls
are shorter (history/plan.md).

| Change | Dumps | Frames per dump | Mean call (cycles) | Single call (cycles) | Tick (cycles) | Bytes saved |
|---|---|---|---|---|---|---|
| One copy | 11 | 1,000 | +0 to +24 | -22 to +24 | 0 | 112 |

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
| Big - Samantha Fox Strip Poker 6 | none | 1,596 | 1,708 |
| Chambers of Shaolin 5 - you blew it! | none | 1,596 | 1,708 |
| Circus Attractions  2 | none | 1,596 | 1,708 |
| DBA 2 | square, square0, effect0, effects, rate0 | 3,406 | 3,518 |
| DBA 5 | square, square0, effect0, effects, rate0 | 3,406 | 3,518 |
| Digidrum preempt, built | square, square0, general1, effect0, effect1, effects | 4,124 | 4,236 |
| Retrigger retune, built | one, one0, effect0, effects, rate0 | 3,218 | 3,330 |
| Synergy Credits | square, square0, square1, effect0, effect1, effects, rate0, rate1 | 4,270 | 4,382 |
| Turrican - world 4-3 | general1, effect1, effects | 3,314 | 3,426 |
| Turrican 2 - world completed 1 | general1, effect1, effects | 3,314 | 3,426 |
| capture | none | 1,596 | 1,708 |

| Floor | Bytes |
|---|---|
| Plain | 1,596 |
| Plain with two copies | 1,708 |
| Deferred | 2,460 |
| Lookup | 2,752 |
| Lookup and deferred | 4,060 |

## The cores with the lookup

A tune with cuts needs a core with the lookup (LINKER.md). But the block
`lookup`, with the code for transformations, is linked only if a tune
also has a mapping, or is of version 10. The floor of these cores has
the descriptors of the kinds of source, `ymxr_kindof` and `ymxr_runrow`,
which starts and changes of the cut use.

| Linked bytes | Lookup only | Lookup and deferred |
|---|---|---|
| `lookup` block | 2,790 | 3,170 |

| Tune | Without block | With block |
|---|---|---|
| `cut.ymxr` | 8,200 | 10,990 |

## The check

- `SizesTest` compares the tables here with `go/binaries/data`, and with
  a player that it assembles from a patched copy of `68k`. It also
  checks which blocks each dump of `ym/test` needs. With `YM_CORPUS` set
  it checks the counts of the corpus.
- `-onlysizes` in the rig plays both players against the model, and
  counts their cycles.

</details>
