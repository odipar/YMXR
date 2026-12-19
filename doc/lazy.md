# Lazy claims

**Historical design for release 0.26.0.** The current `-lazy` option
fills in a [claim list](claims.md) (tools.md 4.8). The references
below describe the earlier `YMXR_LAZY=1` core.

## Why

The default core claimed every timer marked in the effects used byte
at init (SPEC.md 4.1 step 6). That could interrupt the operating
system's 200 Hz clock on Timer C or the serial clock on Timer D long
before the first effect.

The lazy core saved and claimed each timer one call before first use.
It restored the saved settings at stop.

## The switch

| part | lazy core |
|---|---|
| assembly switch | `YMXR_LAZY=1` (rmac `-dYMXR_LAZY=1`); 0 by default |
| tool flag | `-lazy`, of `ymxs-to-sndh`, `ymxr-sndh` and `ymxs-to-prg` |
| name in the documents | lazy claims |
| descriptor flag | bit 5 of the SNDH core's flags word (BINARIES.md 2.3) |
| cores | one for each combination of the other switches: 32 SNDH cores become 64 |

`-lazy` combined with `-perf`, `-lean`, `-abs` and tune-selected switches.
The stub stopped all four timers before init (BINARIES.md 4), so both
cores played alike. `ymxs-to-prg` accepted the flag for testing on Hatari
or an ST. `ymxr-prg` kept the input SNDH core.

## When a timer is claimed

A row *runs* effect i when it sets source, control, mapping or cut, or
writes a nonzero count byte (SPEC.md 4.1.1). Starts write the select and
vector, count changes write the data register, stops and resets write the
select. Remaps and recuts read the select. Target alone leaves the timer
unchanged (SPEC.md 4.3).

The lazy core claimed timers in effect order 0 to 3.

1. At init, read row 0 and claim the timers it uses.
2. After each advance, claim any remaining timers the next row uses.

Claims follow the last write, preserving default write times. The host
retains the timer until one frame before first use.

Until all timers in the effects used byte are claimed, each call rereads
the next row after the last write. Start with 100 cycles, then add the
cost for each effect in the core.

| Effect | Extra cycles |
|---|---:|
| Already claimed or unused | 26 |
| Unclaimed, row leaves it unchanged | 82 |
| Same with lookup (also reads mapping and cut) | 106 |

Init patches these reads like the frame reads. A constant or absent column
uses an immediate operand and saves 4 cycles. In version 9, an unclaimed
effect with lookup therefore costs 98 cycles when the row leaves it
unchanged.

Once all used timers are claimed, a 10-cycle branch skips the reads. The
rig measured a core with all four effects (Tests). A linked core includes
only the effects used in the set.

The first pass through the rows reaches every row, so by the time a tune
that repeats reads row RR again, every effect it runs is claimed.

## Before the claim

The host may still run a timer, especially Timer C under TOS. Treat an
unclaimed select as 0 so sync includes the voice and copy from frame
skips the inactive record.

- At each subtune init, clear the select masks in `SBUSY` and
  `ymxr_timers`. Restore them at claim. A zero mask costs the same
  `and.b` as a live mask. This covers sync and `ymxr_cread` in copy.S.
- `ymxr_sfirst` compares the vector with a sync handler. A host vector
  fails the comparison like the default core's initial tick vector.

## The claim

At level 7 read the host vector, control, enable and mask into registers,
then perform the five default claim writes (SPEC.md 2.3.3). After the
window save those values to workspace and restore the masks.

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

A tick due inside the window waits until it ends, once per claimed
timer. For comparison, a length 16 sync exceeds 1,000 cycles at level 7
(SPEC.md 1.12.3).

The 44 bytes before the state block include 10 per effect in order
(vector, control, enable, mask, spare byte and host count word), then
claimed and remaining effects. Descriptor field 20 includes this
space (BINARIES.md 2.2, 5.2).

## The restore at stop

Replace SPEC.md 4.7 step 1 with the following sequence for each claimed
effect in order 0 to 3 at level 7.

1. Clear the timer's control nibble and pending bit.
2. If the host supplied a count from 1 to 256, write it to the stopped
   timer's data register (256 as 0). This sets both count and reload.
3. Restore the vector, then enable and mask bits, then control nibble.

Clear the claims. Leave other timers unchanged.

## What the MFP leaves to the host

- Clearing pending at claim drops at most one host tick. Otherwise that
  tick could run the player's handler.
- Reading the data register returns the countdown. Reload is write-only.
  Supply the host count in workspace between init and stop or the last
  player count applies. SNDH exposes only three calls (BINARIES.md 2.8).
  Restore starts a new period.
- Preserve the other nibble of the shared C/D register. Rewriting a
  running select preserves its count (SPEC.md 1.9). Change enable and
  mask bits individually at level 7.
- Clearing pending during an interrupt request can invoke vector `$60`
  (SPEC.md 2.3.4). A direct host installs `rte` there during playback.

## Timing

Tick handlers, periods, frame write times and select read costs match
the default core. Host interrupts continue until claim. After the last
frame write, add the reads and any claim costs above, or 10 cycles once
all timers are claimed.

### The square sync

The claim precedes the start by one call. Both cores start a stopped
timer. In both, the interval from select to write 1 is `SSTART_CYCLES`.
All five writes run together at level 7, with 2n steps from write 1 to
write 3. Tick sync uses the same handler. `SBUSY` masks host timers.

## The SNDH core

Init saves only vector `$60` and installs `rte`. Each claim saves its
timer. Exit calls stop before restoring `$60`. Play still writes `$DF`
to ISRB. Clock and `FLAG` tags reserve every listed timer for the full
tune (BINARIES.md 2.7 to 2.9).

## What the change edits

| In release 0.26.0 | Change |
|---|---|
| `68k/player/switches.S`, `equates.S` | Build switch and workspace |
| `init.S`, `play.S` | Clear state, patch masks and branch, check row 0 then each next row |
| `ticks.S`, `stop.S`, `sync.S` | Row reads, claims, restores and sync mask sites |
| `68k/YMXR_sndh.S` | Init and exit |
| LINKER.md | Per-effect read, claim and restore pieces |
| Java, Go and `go/binaries/data` | Flag, descriptor and 32 lazy cores with pieces alongside 32 unchanged defaults |
| SPEC.md | 2.3.3, 4.1.1 and 4.7 step 1 |
| BINARIES.md | 2.1 to 2.3, 2.7, 2.8, 5.2 and 5.3 |
| README.md, tools.md, glossary.md and terminology.md | Design, flags and terms |

## Tests

`RigCallsTest` ran `68k/test/emu/test_ymxr.py -lazy` on two built tunes
per lazy core and on linked kit and generated players. The workflow
doubled runs across twenty parallel jobs.

Compare all frame and tick writes with the model. Check row 0 claims,
other host vectors, subsequent claim timing and TOS control `$50`
until effect 3 claims Timer C. Stop must restore vectors, control,
enable and mask registers and clear claims.

The `lazy` check used DTX's cycle counter on six kit tunes with and
without lookup, including the 4-cycle immediate saving (tools.md 17.1).
Java and Go checked names, flags and bit 5. `BinariesTest` verified
sizes and flags against BINARIES.md 2.1.
