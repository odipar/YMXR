# Lazy claims

**Release 0.26.0.** The `YMXR_LAZY=1` core below predates the
[claim list](claims.md) now used by `-lazy` (tools.md 4.8).

## Why

By default, init claimed all timers in the effects used byte (SPEC.md
4.1 step 6). This could interrupt Timer C's 200 Hz system clock or
Timer D's serial clock long before playback needed them. The lazy core
saved and claimed each timer one call before first use and restored
it at stop.

## The switch

| part | lazy core |
|---|---|
| assembly switch | `YMXR_LAZY=1` (rmac `-dYMXR_LAZY=1`); 0 by default |
| tool flag | `-lazy`, of `ymxs-to-sndh`, `ymxr-sndh` and `ymxs-to-prg` |
| name in the documents | lazy claims |
| descriptor flag | bit 5 of the SNDH core's flags word (BINARIES.md 2.3) |
| cores | one for each combination of the other switches: 32 SNDH cores become 64 |

`-lazy` supported `-perf`, `-lean`, `-abs` and tune-selected switches.
The stub stopped all four timers before init (BINARIES.md 4), so both
cores played alike. `ymxs-to-prg` accepted `-lazy` for Hatari or ST
testing. `ymxr-prg` retained the input SNDH core.

## When a timer is claimed

A row *runs* effect i by setting source, control, mapping or cut, or
writing a nonzero count byte (SPEC.md 4.1.1). Target alone leaves the
timer unchanged (4.3).

| Operation | Timer access |
|---|---|
| Start | Write select and vector |
| Count change | Write data register |
| Stop or reset | Write select |
| Remap or recut | Read select |

Claim in effect order 0 to 3. Init checks row 0. After each advance,
reread the next row after the last write and claim remaining timers
it uses. This preserves write times and host access until one frame
before first use. All running effects have timers by the first wrap
to RR.

Until all timers in the effects used byte are claimed, each call
costs 100 extra cycles plus these costs per effect in the core.

| Effect | Extra cycles |
|---|---:|
| Already claimed or unused | 26 |
| Unclaimed, row leaves it unchanged | 82 |
| Same with lookup (also reads mapping and cut) | 106 |

Init patches these reads like frame reads. Each constant or absent
column uses an immediate, saving 4 cycles. An unchanged, unclaimed
effect with lookup thus costs 98 cycles in version 9. After the last
claim a 10-cycle branch skips the reads. The rig used all four effects
(Tests). Linking retains only effects used in the set.

## Before the claim

Treat host selects as 0 so sync includes the voice and copy from frame
skips the inactive record, even with Timer C running under TOS.

- At subtune init clear select masks in `SBUSY` and `ymxr_timers`.
  Restore at claim. Zero and live masks cost the same `and.b` in
  sync and `ymxr_cread` (copy.S).
- `ymxr_sfirst` compares the vector with a sync handler. Host and
  default initial tick vectors both fail that comparison.

## The claim

At level 7 read host vector, control, enable and mask into registers,
then issue the five default claim writes (SPEC.md 2.3.3). Afterwards
save the values in workspace and restore masks.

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

Ticks wait through one level 7 interval per claim. A length 16
sync exceeds 1,000 cycles at that level (SPEC.md 1.12.3).

Descriptor field 20 includes 44 bytes before the state block
(BINARIES.md 2.2, 5.2). Allocate 10 bytes per effect in order
(vector, control, enable, mask, spare byte, host count word), then
claimed and remaining effects.

## The restore at stop

In place of SPEC.md 4.7 step 1, process claimed effects 0 to 3
at level 7.

1. Clear control nibble and pending bit.
2. If supplied, write host count 1 to 256 (256 as 0) to the stopped
   timer's data register, setting both count and reload.
3. Restore vector, enable and mask bits, then control nibble.

Clear claims. Leave other timers unchanged.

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
the default core. Host interrupts continue until claim. Add reads and
claims after the last frame write, or 10 cycles after all claims.

### The square sync

Claim one call before start. Both cores start a stopped timer with
`SSTART_CYCLES` from select to write 1. All five writes run together
at level 7 with 2n steps from write 1 to 3. Tick sync uses the same
handler. `SBUSY` masks host timers.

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
