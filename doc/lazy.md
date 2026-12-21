# Lazy claims in 0.26.0

Since 0.27.0, `-lazy` uses [claim lists](claims.md) (tools.md 4.8).
SNDH files built with `-lazy` in 0.26.0 embed the
[0.26.0 player][archive]. Its
`YMXR_LAZY=1` switch (default 0, descriptor bit 5) doubled the
32 cores to 64. The program stub stopped all four timers before init.

[archive]: https://github.com/odipar/YMXR/blob/8cf41017d08e74f80a1954389c3e2ada1c1fe2c1/doc/lazy.md

In 0.26.0 `-lazy` supported `-perf` (now `-raster`), `-lean`, `-abs`
and tune-selected switches.

Unlike default init (SPEC.md 4.1 step 6), the old lazy player
claimed each timer one call before first use. This left
Timer C's 200 Hz system clock and Timer D's serial clock available
until then. Init checked row 0. After the last frame write, check the
next row in effect order 0 to 3 (SPEC.md 4.1.1). Claim for a set
source, control, mapping or cut, or nonzero count. Target alone skips
the claim. By the first wrap all running effects have timers.

## Timing

Until the last claim, add 100 cycles per call plus the following
costs per linked effect.

| Effect | Extra cycles |
|---|---:|
| Already claimed or unused | 26 |
| Unclaimed, row leaves it unchanged | 82 |
| Same with lookup (also reads mapping and cut) | 106 |

Constant or absent columns saved 4 cycles each through immediate
operands (98 cycles for unchanged unclaimed lookup in version 9).
After the final claim a 10-cycle branch skipped the reads.

At level 7, save vector, control, enable and mask before the five
claim writes (SPEC.md 2.3.3). Save the register values to workspace
and restore masks afterwards.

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

Ticks wait one level 7 interval per claim. A length 16 sync exceeds
1,000 cycles at that level. Tick handlers, periods, frame writes and
select reads cost the same as in the default core. Both used
`SSTART_CYCLES` from select to write 1, all five sync writes at
level 7 and 2n steps from write 1 to 3 (SPEC.md 1.12.3).

## Compatibility

- Descriptor field 20 includes 44 extra bytes before the state block,
  10 per effect plus claimed and remaining effects.
- A claim can drop one pending tick. At stop restore claimed timers
  in order 0 to 3 at level 7. A supplied host count of 1 to 256
  (256 as 0) replaces the player's last reload. Restoration starts
  a new period. SNDH exposes only three calls.
- Init installed `rte` at `$60`. Exit restored it after stop. Play
  wrote `$DF` to ISRB. Clock and `FLAG` reserved listed timers for
  the whole tune (BINARIES.md 2.7 to 2.9).

The rig covered all four effects, two built tunes per lazy core,
linked kit and generated players over twenty parallel jobs. Timer C
retained TOS control `$50` until effect 3 claimed it. The cycle
comparison used six kit tunes with and without lookup.
