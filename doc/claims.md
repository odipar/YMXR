# Claims and restores

Use claims to share a timer during playback. For example, restore
Timer C to the operating system's 200 Hz clock between drum passages.

## 1. Why

Before YMXS 0.14.0, tunes reserved timers from init to stop. YMXR
0.26.0 added 32 [lazy cores](lazy.md) to claim timers one call before
first use. Look-ahead cost 100 cycles plus 82 to 106 per unclaimed
effect. A [claim list](SPEC.md#36-the-claim-list) replaces look-ahead
and allows repeated claims and restores.

## 2. Terms

An *explicit* timer has a claim or restore on at least one row.
The player reserves *implicit* timers from init to stop (SPEC.md
2.3.3). See [binary layouts](BINARIES.md) for the host interface
and [tools](tools.md) for automatic claims.

## 3. YMXS

### 3.1 The structure

Rows add two sets.

```java
record Row(Map<Register, Integer> registers,
           Map<Timer, Operation> operations,
           Set<Voice> syncs, Map<Voice, Integer> syncSteps,
           Set<Timer> claims, Set<Timer> restores) { }
```

A row can claim and start a timer or stop and restore it with one
`operations` entry (SPEC.md 1.6). Include every timer with a `Start`,
claim or restore (YMXS, SPEC.md 1.10).

### 3.2 When a timer changes hands

| YMXS row N | When | Action |
|---|---|---|
| Claim | Before playback for row 0, otherwise after the last write of frame N - 1 | Save host settings. Assign the stopped timer to the tune. |
| Restore | After the last write of frame N, before frame N + 1 | Stop the effect, discard pending starts and restore host settings. |

Keep tune values across both changes. Repeat on each loop. Ticks go
to the tune while claimed and to the host at its original rate
otherwise. Claim and restore together reserve just one frame. YMXS,
SPEC.md 3.3.6 and 8.4 leave MC68901 sequencing to the player.

### 3.3 Ownership errors

Explicit timers start with the host. After each row's sync lengths,
check A to D. Under `Timer X: ` check claim, operation, then restore.
Reject double claims, host-owned `Start`, `Change` or `Stop`, and
double restores. At end compare each owner with the owner before the
repeat row to catch either mismatch in one pass. See [YMXS
errors](https://github.com/odipar/YMXS/blob/main/doc/SPEC.md) 1.11
and 1.12 for all seven diagnostics.

### 3.4 Restore and Stop

The effect still runs during step 4 writes. Restore stops it in the
next step. A `Stop` before the next `Start` violates rule 3(c) like
a second stop (YMXS, SPEC.md 6.2 and 6.3).

### 3.5 Forms and records

YMXS 0.14.0 introduced structure version 14. Earlier files use implicit
timers and reject the new columns.

| Format | Location | Encoding |
|---|---|---|
| JSON (json.md 6.1) | After `stop` | Emit `claim` or `restore` if used. Set 1 on those rows and -1 elsewhere. |
| CSV (csv.md 3) | After `stop` for explicit timers | `claim` and `restore` use 1 or blank. |
| Record (SPEC.md 7.4) | After `lengths` | `claims` and `restores` list timer letters. Omit empty arrays. |

### 3.6 Implementations

Java and Go validate, read, write and record ownership. The kit tests
first pass and wrap. See YMXS SPEC.md 1.1, 1.6 and 1.10 for fields,
3.3.6, 4.1, 4.2 and 4.7 for playback, 8.4 for player choices.

## 4. YMXR

### 4.1 The claim list

Claim lists require version 16. For implicit timers alone, columns
determine the version. The long at offset 24 locates the list
(SPEC.md 3.6.1). Binding places it after the source index and sets
byte 10 bit 5 (BINARIES.md 1.1).

Write entry count, initial claim mask byte and zero byte. Each
six-byte entry contains row, effect and operation (0 claim, 1 restore).
Sort by row, restores before claims, then effect 0 to 3.

| YMXS | YMXR entry |
|---|---|
| Claim at row 0 | Set bit i for effect i at init. |
| Claim at row N ≥ 1 | Claim after call N - 1. |
| Claim at repeat row RR | Also claim after the last call before each loop. |
| Restore at row N | Restore after call N. |

### 4.2 The player

- **Init.** Claim used implicit timers (SPEC.md 4.1 step 6) and
  explicit timers in the initial mask. Select masks make host timers
  appear stopped. Empty lists skip comparison via a 10-cycle branch.
- **Call end.** After the last write compare the row with the next entry.
  Process each match at level 7, saving before claim and cancelling
  pending starts on restore (4.8). Then update all four masks once.
- **Wrap.** Resume at the first entry at or after RR.
- **Stop.** Release implicit timers (4.7 step 1) and restore remaining
  explicit timers.

`68k/player/ticks.S` uses `KEEP` for claims, `RESTORE` and `UNHOOK`
for restores.

### 4.3 Automatic entries

`ymxs-to-ymxr`, `ymxs-to-sndh` and `ymxs-to-prg` preserve explicit
entries. For versions 9 to 16, `ymxr-bind`, `ymxr-sndh` and `ymxr-prg` can
decode the packed table and add implicit timers to the bound list.

Use `-lazy` to delay a claim until just before first use. Use
`-restore[G]` for idle intervals of at least G frames after a `Stop`
(default 50, zero means 1). The tools spread entries across free calls
without crossing the wrap. See [placement and tie
rules](tools.md#4-the-packers-flags-the-padding-and-the-fill) 4.8.

### 4.4 The cores

Claim lists replaced the 32 separate lazy cores of 0.26.0, returning
the SNDH total to 32 at the time. All [current
cores](BINARIES.md#2-the-sndh-core) support lists.

| Within one tune | Linked blocks (LINKER.md) |
|---|---|
| Claim list | `claims` for list routines and timer table masks |
| Effect in list | Corresponding claim and restore block (`claim0` to `claim3`) |
| List and voice sync | `claimsync` for sync test masks |
| Claim list, voice sync and copy from frame on a lookup core | `claimcopysync` for copy sync test masks |

Implicit-only sets link default code. `-carried` retains all pieces.
See [block sizes](performance.md#a-cut) and BINARIES.md 5.2 for workspace.

### 4.5 Costs

[Measurements](performance.md#the-claim-list) cover empty lists,
pending comparisons, entry calls, claims, restores, mask writes and
level 7 intervals. Other ticks wait through these intervals. Changes
share a call only by writer choice or when every call in the idle
interval already has an entry.

### 4.6 Timing

Processing entries after writes preserves [frame timing](lazy.md#timing)
and tick handlers. As in 0.26.0, sync uses five writes at level 7 and
starts find a stopped timer. Copy from frame and sync tests use select
masks.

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
