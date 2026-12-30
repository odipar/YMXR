# Lazy claims in 0.26.0

This document is about files that release 0.26.0 made with `-lazy`. They
have a player that claims a timer only when a row needs it. Since 0.27.0
`-lazy` uses [claim lists](../claims.md) instead (tools.md 4.8), and the
lazy player is no longer built. Its source is in [release
0.26.0][source], and an [earlier version of this document][archive] has
more details.

[source]: https://github.com/odipar/YMXR/tree/v0.26.0/68k
[archive]: https://github.com/odipar/YMXR/blob/8cf41017d08e74f80a1954389c3e2ada1c1fe2c1/doc/lazy.md

The switch in the source was `YMXR_LAZY=1`, 0 by default, and bit 5 of
the descriptor marked such a core. It doubled the number of cores, to 64
instead of 32. `-lazy` could be combined with `-perf` (now `-raster`),
with `-lean` and `-abs`, and with the switches that depend on the tune.
The program stub stopped all four timers before init.

**What was different?** A normal player claims all timers of a tune at
init (SPEC.md 4.1 step 6). The lazy player claimed each one a call
before its first use. Until then the system still had its 200 Hz clock
on Timer C, and the clock of the serial port on Timer D.

**When did it claim a timer?** Init examined row 0. In every call, after
the last write, the player examined the next row, for effects 0 to 3 in
turn (SPEC.md 4.1.1). It claimed the timer if the row set the source,
the control, the mapping or the cut, or had a count other than 0. A
target by itself was not a reason. At the first repeat every effect that
runs already had its timer.

## Timing

As long as some timer was not claimed, each call cost 100 cycles more,
plus this for each effect in the player:

| Effect | Extra cycles |
|---|---:|
| Already claimed or unused | 26 |
| Unclaimed, row leaves it unchanged | 82 |
| Same with lookup (also reads mapping and cut) | 106 |

A column that was constant or absent was read as an immediate value,
which saved 4 cycles. In version 9, for example, an effect with the
lookup that was not claimed and not used by the row cost 98 cycles.
After the last claim a branch of 10 cycles skipped all of this.

For a claim the player went to level 7. There it saved the vector, the
control, the enable bit and the mask, and then made the five writes of a
claim (SPEC.md 2.3.3). It saved the values in the workspace, and wrote
the masks afterwards.

| Work | Cycles |
|---|---:|
| Read host settings | 52 |
| Claim writes | 92 |
| Whole level 7 window including level changes | 180 |
| Claim up to mask writes, effects 0 to 2 | 296 |
| Same, effect 3 | 286 |
| Write all masks, depending on timers claimed | 328 to 340 |
| Same with lookup | 490 to 508 |
| Patch branch on final claim | 30 extra |

A tick had to wait for the time at level 7 of each claim. That is not
much beside a sync of length 16, which is at level 7 for more than 1,000
cycles. The handlers of the ticks, their periods, the writes of a frame
and the reads of the prescaler cost the same as in the default core. So
did a sync: `SSTART_CYCLES` from the start to write 1, all five writes
at level 7, and 2n steps from write 1 to write 3 (SPEC.md 1.12.3).

## Compatibility

- The field at 20 of the descriptor includes 44 more bytes before the
  state block: 10 for each effect, a byte with a bit for each claimed
  effect, one with a bit for each remaining effect, and 2 unused bytes.
- A claim could lose one tick that was pending. At the stop the player
  restored the claimed timers, 0 to 3 in turn, at level 7. If the host
  had set a count from 1 to 256 (with 256 as 0), the timer got that
  count in place of the last one of the player. It then began a new
  period. An SNDH file has only the three calls, and no way to set the
  count.
- Init put an `rte` at `$60`, and exit put the old vector back after the
  stop. Play wrote `$DF` to ISRB. The clock tag and the `FLAG` tag
  reserved the timers that they list for the whole tune (BINARIES.md 2.7
  to 2.9).

The rig tested all four effects, two built tunes for each lazy core, the
linked kit, and generated players in twenty parallel runs. In these
tests Timer C had the setting of TOS, `$50`, until effect 3 claimed it.
The cycles were compared on six tunes of the kit, with and without the
lookup.
