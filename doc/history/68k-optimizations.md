# 68000 prototype results

A review of the player proposed several changes, and each was tried in a
prototype. This document has what they saved. The prototypes were
temporary copies of commit `3e4970c`, release 0.36.0. Costs are in
cycles of the 68000 unless a table says otherwise. The [review][review]
describes the changes, and [performance](../performance.md) has the
costs of the current player, with ticks.

[review]: https://github.com/odipar/YMXR/blob/d56ce152361344c44667b0e6e7dedc6a16a4b8da/doc/68k-optimizations.md

## Costs and limits in 0.36.0

| Operation or resource | Cost or bound |
|---|---|
| [Mapped tick, `LKEY`](../../68k/player/lookup_ticks.S) | 24 extra cycles to store the key before the PC-relative read, excluding setup and remaps |
| [Counted tick, `TICKC`](../../68k/player/ticks.S) | Omitting the end comparison saves at most 20 cycles per ordinary tick, before copying and setup. An end marker needs bit 7 free. |
| Prepacked writes (estimate) | `2 + 2w` bytes per frame for a count and `w` select/value words, before indexing or compression |
| `WS_SOURCES` (starts and loops) and `WS_WIDE` | 2,032 bytes reserved, and in a linked player 16 for each source |
| [Buffered program](../buffered.md#events-near-a-frame-boundary) | G in MFP cycles, 506 for voice sync and 102 for other effects |

## Measurements

### Direct play

The table has the first 1,024 calls of each tune, without ticks. The
dumps used a plain player, and the tunes of the kit one with deferred
starts and lookup. They ran in Unicorn, with the cycle counts of DTX.
The p99 is by nearest rank. The select and the value of a register count
as one PSG write.

| Tune | Mean play | p99 play | Max play | Mean PSG writes |
| --- | ---: | ---: | ---: | ---: |
| Big - Samantha Fox Strip Poker 6 | 1,082.6 | 2,572 | 2,820 | 0.59 |
| Synergy Credits | 1,783.5 | 3,020 | 3,260 | 2.06 |
| Turrican - world 4-3 | 1,525.0 | 3,076 | 4,354 | 3.65 |
| Turrican 2 - world completed 1 | 1,505.2 | 2,662 | 4,122 | 11.17 |
| voices | 1,529.2 | 7,996 | 8,178 | 0.08 |
| cuts | 3,364.2 | 5,400 | 5,400 | 0.60 |
| sync-copies | 6,537.7 | 9,292 | 9,292 | 1.98 |

The longest calls are not those with the most writes. `voices` has a
higher peak than all four dumps, with fewer writes in each call. Its
longest call starts four sources of two and three columns.

### PRG register save

The routine `tick` of a program saved all registers, `d0-d7/a0-a6`, but
uses only `d0/a0-a1`. The SNDH player keeps the others as they are. Two
shorter `MOVEM.L` masks therefore saved time, and the stub stayed the
same size. The table counts the instructions around the play call, on
Timer C in Hatari. Both runs had the same ticks and rows.

| Rate | Timer ticks per run | Rows per run | Baseline cycles per row | Prototype cycles per row |
| --- | ---: | ---: | ---: | ---: |
| 50 Hz | 2,161 | 720 | 416 | 224 |
| 60 Hz | 3,458 | 864 | 416 | 224 |

The [stub](../../68k/YMXR_prg.S) has the shorter masks at `tick` since
0.44.0.

### Effect record lookup

In the prototype a table of offsets replaced a multiplication in
[`ymxr_widestart` and both versions of
`ymxr_widereset`](../../68k/player/start.S). The player still has the
multiplication. The table added 16 bytes to a core. On eleven dumps and
ten tunes of the kit the player returned the same values, and wrote to
the chips in the same order. The dumps were not faster. These tunes of
the kit were:

| Tune | Mean saved | Most saved in one call |
| --- | ---: | ---: |
| voices | 2.13 | 104 |
| counted | 6.35 | 78 |
| sync | 1.62 | 26 |
| sync-copies | 1.29 | 26 |
| sync-starts | 2.18 | 26 |

### Repeating tunes

Up to 0.43.0 [`YMXR_play`](../../68k/player/play.S) counted the rows in
`WS_ROWS` for every tune. It tested the number at entry, lowered it
after the writes, and set it again when the tune repeated. For a tune
that repeats and has no claims this is not needed, because [DTX goes to
the repeat row by itself](../../68k/player/init.S). The prototype left
the counting out, and assumed that every tune was such a tune. Without
ticks, the result and the order of the writes were the same, also across
a repeat. Since 0.44.0 the player leaves the counting out for such a
tune.

| Tune | DTX image | Calls | Mean cycles saved | Cycles saved at wrap |
| --- | ---: | ---: | ---: | ---: |
| Circus Attractions 2 | 3 | 1,024 | 76.00 | 118 |
| Circus Attractions 2 | 4 | 1,024 | 76.00 | 118 |
| Circus Attractions 2 | 5 | 1,024 | 76.00 | 118 |
| Turrican - world 4-3 | 3 | 3,840 | 62.03 | 118 |

| Ordinary call between wraps, MC68000 timings | Cycles |
| --- | ---: |
| Entry test and word branch that falls through | 28 |
| Long decrement and short branch to advance | 34 |
| Measured saving with both checks omitted | 62 |

### Peak refill

| Published Turrican - world 4-3 peak call | Cycles |
| --- | ---: |
| DTX advance | 3,716 |
| Total call | 4,412 |

### Two handlers for a square

Since 0.44.0 each effect has two handlers for a square, one for each row
([`SQUARE`](../../68k/player/ticks.S)). A handler writes its row and
then aims the vector at the other one. The plain core had them first.
The table has the change when the other cores got them too. The sizes
are those of the core before linking, without the monitor.

| Core | Bytes | Cycles a tick | Cycles of a start over a running square |
| --- | ---: | ---: | ---: |
| Lookup | +426 | -8 | -174 |
| Deferred starts | +394 | -8 | -162 |
| Lookup and deferred starts | +264 | -8 | - |
| Ring | +58 | -8 | - |
| Ring, lookup and deferred starts | -96 | -8 | - |

Where is the place of a square? In the vector. A start without a place
reset reads the vector, and a deferred start waits in the handler of row
1 alone.

### A handler for each row of a short loop

A source of 3 to 16 rows can have [the same
form](../../68k/player/loops.S), with one handler for each row. In place
of stepping a pointer and testing for the end, a tick writes a word into
the vector. That saves 24 cycles, or 48 through a transformation,
because the row in the instruction is already transformed.

What does it cost? A start writes every row, at 42 cycles a row, or 64
through a transformation. The linker therefore selects these handlers
[by a model of the tune](../LINKER.md#short-loops), and a core that is
not linked plays as before. See the [cycles of a tick and of a
start](../performance.md#short-loops) and the [gain in two
songs](opportunities.md#short-loops).

| Handlers of one effect | Bytes |
| --- | ---: |
| Rows 0 and 1, as for a square | 56 |
| Rows 2 and 3 | 56 |
| Four more rows | 112 |
