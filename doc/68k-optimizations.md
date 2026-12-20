# 68000 prototype results

These measurements used temporary copies of `3e4970c` (0.36.0).
Costs are in 68000 cycles unless marked otherwise. See the
[original review][review] for the proposed changes and
[performance](performance.md) for full passes with ticks.

[review]: https://github.com/odipar/YMXR/blob/d56ce152361344c44667b0e6e7dedc6a16a4b8da/doc/68k-optimizations.md

## Costs and limits in 0.36.0

| Operation or resource | Cost or bound |
|---|---|
| [Mapped tick](../68k/player/lookup_ticks.S#L16) | 24 extra cycles to store the key before the PC-relative read, excluding setup and remaps |
| [Counted tick](../68k/player/ticks.S#L192) | Omitting the end comparison saves at most 20 cycles per ordinary tick, before copying and setup. An end marker needs bit 7 free. |
| Prepacked writes (estimate) | `2 + 2w` bytes per frame for a count and `w` select/value words, before indexing or compression |
| `WS_SOURCES` (starts and loops) and `WS_WIDE` | 2,032 bytes reserved |
| [Buffered program](buffered.md#events-near-a-frame-boundary) | G in MFP cycles, 506 for voice sync and 102 for other effects |

## Measurements

### Direct play

First 1,024 successful calls per tune, ticks disabled. Prebuilt Go tools
converted and bound tunes. rmac assembled plain players for dumps and
deferred and lookup players for kit tunes. Unicorn used DTX cycle counts.
P99 uses nearest rank. One PSG write pairs select and value.

| Tune | Mean play | p99 play | Max play | Mean PSG writes |
| --- | ---: | ---: | ---: | ---: |
| Big - Samantha Fox Strip Poker 6 | 1,082.6 | 2,572 | 2,820 | 0.59 |
| Synergy Credits | 1,783.5 | 3,020 | 3,260 | 2.06 |
| Turrican - world 4-3 | 1,525.0 | 3,076 | 4,354 | 3.65 |
| Turrican 2 - world completed 1 | 1,505.2 | 2,662 | 4,122 | 11.17 |
| voices | 1,529.2 | 7,996 | 8,178 | 0.08 |
| cuts | 3,364.2 | 5,400 | 5,400 | 0.60 |
| sync-copies | 6,537.7 | 9,292 | 9,292 | 1.98 |

`voices` peaked above all four dumps despite fewer PSG writes per call.

### PRG register save

PRG `tick` uses `d0/a0-a1`. SNDH preserves the rest. Two `MOVEM.L` masks
reduced saves from `d0-d7/a0-a6` without changing either stub's size.
Hatari counted ordinary Timer C wrapper instructions on the clock fixture,
excluding SNDH play. Paired runs matched ticks and rows.

| Rate | Timer ticks per run | Rows per run | Baseline cycles per row | Prototype cycles per row |
| --- | ---: | ---: | ---: | ---: |
| 50 Hz | 2,161 | 720 | 416 | 224 |
| 60 Hz | 3,458 | 864 | 416 | 224 |

The [mixed-rate stub](../68k/YMXR_prg.S#L713) was assembled only.

### Effect record lookup

A workspace offset table in the same linker piece added 16 bytes per
core. It replaced index arithmetic in [`ymxr_widestart` and both
`ymxr_widereset` builds](../68k/player/start.S#L480). Direct play
returned the same values and preserved PSG and MFP write order on
eleven dumps and ten kit tunes. The dumps showed zero savings.

| Tune | Mean saved | Most saved in one call |
| --- | ---: | ---: |
| voices | 2.13 | 104 |
| counted | 6.35 | 78 |
| sync | 1.62 | 26 |
| sync-copies | 1.29 | 26 |
| sync-starts | 2.18 | 26 |

### Repeating tunes

[`YMXR_play`](../68k/player/play.S#L54) tests `WS_ROWS` at entry,
decrements it after writes and reloads it at wrap. For repeating tunes
without claims, [DTX supplies the repeat row](../68k/player/init.S#L88).
The prototype omitted both checks and assumed all inputs qualified.
With ticks disabled, status and ordered PSG and MFP writes matched
across wraps.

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
