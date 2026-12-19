# Player sizes

**How much RAM does the player need?** A [linked player](LINKER.md)
includes a fixed part (the floor) plus the code for the tune's effects.
Of 544 dumps, 461 used just the 1,354-byte floor of the plain core.
Include the bound tune and workspace separately when budgeting RAM.

**What did sharing code save?** Sharing the register writes in steps
6 and 7 saved 130 bytes per player. Mean play cost rose by 24 to 40
cycles per call. Tick costs stayed the same.

## Appendix - linked bytes and cycle counts

<details>
<summary>Corpus totals, fixed code and effect blocks</summary>

## The corpus

Each dump links from the plain core. `YM_CORPUS` selects the
experiments.md corpus.

| blocks kept | dumps | bytes |
|---|---|---|
| none | 461 | 1,354 |
| effect1, effects | 69 | 2,698 |
| square, square0, effect0, effects | 12 | 2,868 |
| square, square0, square1, effect0, effect1, effects | 2 | 3,692 |

Before sharing the effects block and steps 6 and 7 (LINKER.md, item 14),
the floor was 2,752 bytes.

| Corpus | Dumps | Player bytes | Floor share | Previous bytes | Reduction |
|---|---|---|---|---|---|
| Plain core | 544 | 852,156 | 86% | 1,543,122 | 45% |

## The floor

The floor includes SNDH entries, the frame procedure and non-effect init
and stop code. Init and stop run once per song outside ticks and the R4.5
play budget.

## The work for the effects

`effect0` to `effect3` include per-effect timer code. `effects` adds
shared init and stop code.

| work | piece | bytes |
|---|---|---|
| the SNDH core's claim of the timer | `effectN_6` | 10 |
| the SNDH core's put-back of the timer | `effectN_7` | 68 |
| init's claim of the timer | `effectN_8` | 40 |
| stop's release of the timer | `effectN_9` | 32 |
| the loop that resolves the sources | `effects_1` | 154 |
| the check of a source's reach | `effects_2` | 76 |
| the level's drop or its nops, and the links of the general handler | `effects_3` | 64 |
| the second bank's pass and the effects' records cleared | `effects_4` | 42 |
| the shape tests and the effects' heads | `effects_5` | 166 |
| the routine that links a general handler | `effects_6` | 42 |
| the tables of the heads and the resets | `effects_7` | 32 |
| `ymxr_rem` | `effects_8` | 64 |
| the timers' table | `effects_9` | 32 |

| Plain core block | Bytes |
|---|---|
| Timer per effect | 150 |
| Shared effects | 672 |
| Frame, handler and timer per effect | 654 to 674 |
| `several` | 1,502 |

</details>

<details>
<summary>Cost of sharing register writes and other possible savings</summary>

## One copy of steps 6 and 7

Steps 6 and 7 write registers 11, 12, 8 to 10 and 7. Both paths test shape
bits. `68k/test/sizes/two-copies.patch` restores the path that skips tests
for shape 0.

With one copy, nonzero shapes skip the old branch (plan.md).

| Change | Dumps | Frames per dump | Mean call (cycles) | Single call (cycles) | Tick (cycles) | Bytes saved |
|---|---|---|---|---|---|---|
| One copy | 11 | 1,000 | +24 to +40 | -22 to +40 | 0 | 130 |

## A few cycles more

Two further savings have unmeasured cycle costs.

- Sharing effect code adds a register read per step.
- Looping over columns in `several` adds work at each start.

Digidrums run thousands of ticks per second. Keep the handlers unchanged.

</details>

<details>
<summary>Sizes by dump, lookup code and checks</summary>

## The dumps of ym/test

| dump | blocks kept | bytes | with the second copy |
|---|---|---|---|
| Big - Samantha Fox Strip Poker 6 | none | 1,354 | 1,484 |
| Chambers of Shaolin 5 - you blew it! | none | 1,354 | 1,484 |
| Circus Attractions  2 | none | 1,354 | 1,484 |
| DBA 2 | square, square0, effect0, effects | 2,868 | 2,998 |
| DBA 5 | square, square0, effect0, effects | 2,868 | 2,998 |
| Digidrum preempt, built | square, square0, effect0, effect1, effects | 3,540 | 3,670 |
| Retrigger retune, built | one, one0, effect0, effects | 2,772 | 2,902 |
| Synergy Credits | square, square0, square1, effect0, effect1, effects | 3,692 | 3,822 |
| Turrican - world 4-3 | effect1, effects | 2,698 | 2,828 |
| Turrican 2 - world completed 1 | effect1, effects | 2,698 | 2,828 |
| capture | none | 1,354 | 1,484 |

| Floor | Bytes |
|---|---|
| Plain | 1,354 |
| Plain with two copies | 1,484 |
| Deferred | 2,160 |
| Lookup | 2,498 |
| Lookup and deferred | 3,768 |

## The cores with the lookup

Cuts require a lookup core (LINKER.md). Only version 10 or mapping needs
the `lookup` block (transformations, remap, page routines and fill, lookup
loops). The floor retains kind descriptors, `ymxr_kindof` and
`ymxr_runrow` for starts and recuts.

| Linked bytes | Lookup only | Lookup and deferred |
|---|---|---|
| `lookup` block | 2,710 | 3,034 |

| Tune | Without block | With block |
|---|---|---|
| `cut.ymxr` | 7,298 | 10,008 |

## The check

- SizesTest checks `go/binaries/data` and a patched `68k` copy with the
  same table layout as the build. It matches block sets to `ym/test` dumps
  and checks corpus counts when `YM_CORPUS` is set.
- `-onlysizes` compares both players with the model and counts cycles.

</details>
