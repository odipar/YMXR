# Claims and restores

A claim assigns a timer to the tune. A restore returns it to the
host with the settings saved at the claim. Use them to share a timer
during playback. For example, return Timer C to the operating system's
200 Hz clock between drum passages.

## 1. Why

Before YMXS 0.14.0, tunes reserved timers from initialisation to stop.
The [lazy core](lazy.md) of YMXR 0.26.0 claimed each timer one call
before first use. Reading ahead cost 100 cycles plus 82 to 106 per
unclaimed effect and required 32 additional SNDH cores.

A [claim list](SPEC.md#36-the-claim-list) records the changes in the
tune file. The player processes entries at the end of a call. It can
return a timer before the tune ends and claim it again later.

## 2. Terms

| YMXS row N | Timer ownership | YMXR operation |
|---|---|---|
| Claim | Tune from frame N | Keep the host settings, then claim the timer |
| Restore | Host after frame N | Stop the effect and restore the host settings |

A timer is *explicit* if any row claims or restores it. Other timers
of the tune are *implicit*. The player releases implicit timers at
stop (SPEC.md 2.3.3). See [binary layouts](BINARIES.md) for the host
interface and [tools](tools.md) for automatic claims.

---

## 3. YMXS

### 3.1 The structure

A row has two more fields, the timers it claims and the timers it
restores:

```java
record Row(Map<Register, Integer> registers,
           Map<Timer, Operation> operations,
           Set<Voice> syncs, Map<Voice, Integer> syncSteps,
           Set<Timer> claims, Set<Timer> restores) { }
```

Claims and restores are separate from `operations`. A row can claim and
start a timer or stop and restore it while still using one operation per
timer (SPEC.md 1.6).

Include every timer with a `Start`, claim or restore (YMXS, SPEC.md 1.10).

### 3.2 When a timer changes hands

1. Before frame N, save the host settings and claim the timer. For
   row 0 do this before playback. Otherwise wait until the last write
   of frame N - 1. The timer begins stopped with its kept values intact.
2. While claimed, route ticks to the tune. A claim and restore on
   the same row reserve the timer for just that frame.
3. To restore at row N, stop the timer after the last write of frame N
   and before frame N + 1. Discard any pending start and restore the
   saved host settings. Retain the tune's kept values for a later claim.

Repeat these operations on every loop. The host handler runs at its
original rate outside the claimed interval. Implicit timers remain
claimed from initialisation until stop. YMXS, SPEC.md 3.3.6 and 8.4
leave the MC68901 register sequence to the player.

### 3.3 Errors of the structure

Start with every explicit timer assigned to the host. Check each row after
its sync lengths, in timer order A to D. Under `Timer X: `, check the
claim, operation and restore in that order. Reject a second claim, a
host-owned timer's `Start`, `Change` or `Stop`, or a second restore.

After the rows, check that each owner at the end matches the owner before
the repeat row. This covers both possible mismatches in one pass. See
[YMXS errors](https://github.com/odipar/YMXS/blob/main/doc/SPEC.md) 1.11
and 1.12 for all seven diagnostics.

### 3.4 The rules

An effect still runs during step 4 writes on its restore row. Restore
stops it one step later and cancels pending starts. A `Stop` before the
next `Start` then violates rule 3(c), like a second stop (YMXS, SPEC.md
6.2 and 6.3).

### 3.5 Forms and records

YMXS 0.14.0 introduced structure version 14. Earlier files use implicit
timers and reject the new columns.

| Format | Location | Encoding |
|---|---|---|
| JSON (json.md 6.1) | After `stop` | Emit `claim` or `restore` if used. Set 1 on those rows and -1 elsewhere. |
| CSV (csv.md 3) | After `stop` for explicit timers | `claim` and `restore` use 1 or blank. |
| Record (SPEC.md 7.4) | After `lengths` | `claims` and `restores` list timer letters. Omit empty arrays. |

### 3.6 What building it changes in YMXS

Both Java and Go check, read, write and record ownership. The conformance
tune exercises the first pass and wrap. See YMXS SPEC.md 1.1, 1.6 and 1.10
for fields, 3.3.6, 4.1, 4.2 and 4.7 for playback, and 8.4 for player
choices.

## 4. YMXR

### 4.1 The claim list

Use version 16 for a claim list. With only implicit timers, select
the version by the columns. The long at offset 24 locates the list
(SPEC.md 3.6.1). A bound tune stores it after the source index and
sets bit 5 of byte 10 (BINARIES.md 1.1).

Write the entry count, the claims at init byte and a zero byte.
Each six-byte entry records the row, effect and operation (0 for a
claim, 1 for a restore). Sort by row, then restores before claims,
then effect 0 to 3. Perform the entries at the end of the listed
row's call.

| YMXS | YMXR entry |
|---|---|
| Claim at row 0 | Set bit i for effect i at init. |
| Claim at row N ≥ 1 | Claim after call N - 1. |
| Claim at repeat row RR | Also claim after the last call before each loop. |
| Restore at row N | Restore after call N. |

Processing entries after the last write preserves default write timing
([Timing](lazy.md#timing)).

### 4.2 The player

- **Init.** Claim used implicit timers (SPEC.md 4.1 step 6). Save and
  claim the explicit timers listed at init. Select masks make host timers
  appear stopped. For an empty list a 10-cycle branch skips the
  comparison.
- **Call end.** After the last write, compare the current row with the
  next entry. Process matching entries at level 7. Save before claiming.
  On restore, stop and cancel pending starts (SPEC.md 4.8). Update all
  four masks once.
- **Wrap.** Resume at the first entry at or after RR.
- **Stop.** Release implicit timers (4.7 step 1) and restore any explicit
  timers still claimed.

In `68k/player/ticks.S`, claims use `KEEP` and restores use `RESTORE` and
`UNHOOK`.

### 4.3 The tools fill in

`ymxs-to-ymxr`, `ymxs-to-sndh` and `ymxs-to-prg` preserve explicit
entries. For versions 9 to 16, `ymxr-bind`, `ymxr-sndh` and `ymxr-prg` can
decode the packed table and add implicit timers to the bound list.

Use `-lazy` to delay a claim until just before first use. Use
`-restore[G]` for idle intervals of at least G frames after a `Stop`
(default 50, zero means 1). The tools spread entries across free calls
without crossing the wrap. See [placement and tie
rules](tools.md#4-the-packers-flags-the-padding-and-the-fill) 4.8.

### 4.4 The cores

All cores read claim lists. This removes the 32 separate lazy cores of
release 0.26.0 and brings the SNDH total back to 32.

| Tune feature | Blocks included by the linker (LINKER.md) |
|---|---|
| Claim list | `claims` for list routines and timer table masks |
| Effect in the list | Corresponding claim and restore block (`claim0` to `claim3`) |
| Same tune also syncs a voice | `claimsync` for sync test masks |
| Same tune also copies from frame | `claimcopysync` for copy sync test masks |

A linked set with only implicit timers runs the default code. With
`-carried`, all pieces remain and init skips the comparison for an empty
list. See performance.md, A cut, for block sizes and BINARIES.md 5.2 for
the workspace.

### 4.5 What it costs

[Claim list measurements](performance.md#the-claim-list) cover the empty branch, pending comparison, entry calls, claims, restores, mask writes and level 7 windows. Other ticks wait through these windows. With `-lazy`, the comparison replaces look-ahead reads.

Changes share a call only when the writer groups them or every call in the
idle interval already has an entry.

### 4.6 What stays the same

Frame write cycles and tick handlers stay unchanged. As in 0.26.0, sync
uses five writes at level 7 and starts find a stopped timer. Copy from
frame and sync tests use the select masks.

### 4.7 What the host sees

The host handler runs between restore and claim at its last count. Restore
starts a new period. Claim clears the pending bit, dropping one latched
tick (SPEC.md 2.3.3). The system clock misses Timer C ticks during tune
ownership.

As in 0.26.0, SNDH clock tags and `FLAG` describe the set (BINARIES.md
3.2). Reserve listed timers for the player during its claims.

## 5. Tests

- YMXS checks the seven errors, rule 3(c), both forms, the kit record and
  implicit timers in version 13 in both implementations.
- The rig compares ticks and ownership with the model, checks claim timing
  and restored vector, control, enable and mask values, and counts cycles
  with DTX.
- Java and Go compare lists and records across flags, wraps, occupied gaps
  and writer entries (SPEC.md 7). The version 16 fixture includes a
  restore and a claim at repeat.

## 6. From release 0.26.0

`-lazy` now adds entries on `ymxs-to-sndh`, `ymxs-to-prg`, `ymxr-sndh` and
`ymxr-prg`. `ymxr-bind` also accepts it and `-restore[G]`. Current cores
clear flag bit 5 (BINARIES.md 2.3). Older SNDH files retain the [lazy
core](lazy.md) and `ymxr-layout` still reads the bit.

## 7. Questions settled

- A stopped but claimed timer remains explicit. The host cannot use it.
- A source ending naturally keeps its timer until `Stop` for
  `-restore[G]`.
- The record keys `claims` and `restores` accompany `w`, `e` and `s` in
  both formats (SPEC.md 7.3).
- Placement targets one change per call. Shared-call reporting and cycle
  budgets remain open.
