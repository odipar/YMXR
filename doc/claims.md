# Claims and restores

A stopped timer can still belong to the tune. To share Timer C
with the 200 Hz system clock, claim it for drums and restore it
between passages.

## 1. Why

Before YMXS 0.14.0, tunes reserved timers throughout playback.
YMXR 0.26.0 added 32 [lazy cores](lazy.md). Looking ahead one call
cost 100 cycles plus 82 to 106 per unclaimed effect. A [claim
list](SPEC.md#36-the-claim-list) permits repeated transfers without
look-ahead.

## 2. Terms

Claim or restore makes a timer *explicit*. Reserve *implicit* timers
from init to stop (SPEC.md 2.3.3). See [host calls](BINARIES.md)
and [automatic claims](tools.md).

## 3. YMXS

### 3.1 The structure

Rows add two sets.

```java
record Row(Map<Register, Integer> registers,
           Map<Timer, Operation> operations,
           Set<Voice> syncs, Map<Voice, Integer> syncSteps,
           Set<Timer> claims, Set<Timer> restores) { }
```

Include timers with `Start`, claim or restore (YMXS, SPEC.md 1.6,
1.10). One `operations` entry suffices to claim and start or
stop and restore on the same row.

### 3.2 When a timer changes hands

Claim before row N (init for 0, after frame N - 1 otherwise).
Save host settings and assign the stopped timer to the tune.
Restore after the last write of frame N. Stop the effect, discard
pending starts and restore host settings. Preserve tune values.
Repeat on each loop. Claim and restore on one row reserve one frame.
Ticks go to the tune while claimed, otherwise to the host at the
original rate. YMXS, SPEC.md 3.3.6 and 8.4 leave MC68901 sequencing
to the player.

### 3.3 Ownership errors

Explicit timers start with the host. After each row's sync lengths,
check A to D. Under `Timer X: ` check claim, operation and restore
in order. Reject repeated transfers and host-owned `Start`, `Change`
or `Stop`. Final owners must match those before repeat. See
[YMXS 1.11 and 1.12][errors] for the seven diagnostics.

[errors]: https://github.com/odipar/YMXS/blob/main/doc/SPEC.md#structure-errors

### 3.4 Restore and Stop

Restore follows step 4 writes. A subsequent `Stop` before `Start`
violates rule 3(c) (YMXS, SPEC.md 6.2 and 6.3).

### 3.5 Forms and records

YMXS 0.14.0 introduced structure version 14. Earlier files use implicit
timers and reject the new columns.

| Format | Location | Encoding |
|---|---|---|
| JSON (json.md 6.1) | After `stop` | Emit `claim` or `restore` if used. Set 1 on those rows and -1 elsewhere. |
| CSV (csv.md 3) | After `stop` for explicit timers | `claim` and `restore` use 1 or blank. |
| Record (SPEC.md 7.4) | After `lengths` | `claims` and `restores` list timer letters. Omit empty arrays. |

### 3.6 Implementations

Java and Go validate and record both forms. See YMXS SPEC.md 1.1,
1.6 and 1.10 for fields, 3.3.6, 4.1, 4.2 and 4.7 for playback.

## 4. YMXR

### 4.1 The claim list

Version 16 uses the long at 24 for the list (SPEC.md 3.6.1).
With implicit timers alone, columns determine version. Binding sets
byte 10 bit 5 and places the list after the index (BINARIES.md 1.1).

Write count, initial mask byte (claim row 0) and zero byte. Sort
six-byte entries by row, restore (1) before claim (0), then effect
0 to 3. Store row, effect, operation. Follow 3.2 above. Also claim
at the end of each pass for claims on the repeat row RR.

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
without crossing the wrap. See the placement rules in
[tools.md 4.8](tools.md#4-the-packers-flags-the-padding-and-the-fill).

**When can a game use Timer B?** The first `timerB` operation in
Steen's [*Hydrophobic Sealant*][song] is on row 769. The original
version 13 export uses implicit timers. By default the player claims
Timer B at init. With `-lazy` alone, the host keeps it until the
end of frame 768.

[song]: https://github.com/odipar/YMXS/blob/main/doc/tunes/hydrophobic.ymxs

### 4.4 The cores

All [SNDH cores](BINARIES.md#2-the-sndh-core) since 0.27.0 support lists.
[Linking](LINKER.md#blocks) keeps `claims`, required `claim0` to
`claim3` blocks and, for sync, `claimsync` plus `claimcopysync` with
lookup and copy. Implicit-only sets use default code. `-carried`
keeps all pieces. See [sizes](performance.md#a-cut) and BINARIES.md
5.2.

### 4.5 Costs

[Measured costs](performance.md#the-claim-list) include empty lists,
comparisons, entries, transfers and masks. Ticks wait at level 7.
Share calls only by request or when all idle calls have entries.

### 4.6 Timing

End-of-call transfers preserve [write timing](lazy.md#timing) and
tick handlers. Sync uses five level 7 writes. Starts follow claims
on stopped timers. Copy and sync use select masks.

### 4.7 What the host sees

Restore starts a new period at the host count. Claim can drop one
pending tick (SPEC.md 2.3.3). The system clock misses C ticks during
claims. SNDH clock and `FLAG` tags cover the set (BINARIES.md 3.2).

## 5. Tests

YMXS covers seven errors, rule 3(c), records and version 13 implicit
timers. The rig checks ownership, ticks, timing and restored settings
against the model with DTX cycle counts. Java and Go compare lists
and records across flags, occupied gaps, writer entries and wrap,
including both operations at repeat in version 16.

## 6. From release 0.26.0

YMXR 0.27.0 replaced the 0.26.0 lazy cores with claim lists, reducing
the count to 32. See [core variants](BINARIES.md#2-the-sndh-core)
for later additions. The writer clears bit 5. `ymxr-layout` reads it
for older cores (BINARIES.md 2.3). With `-lazy`, the SNDH and program
commands and `ymxr-bind` add list entries (4.3).

## 7. Questions settled

Stop alone preserves ownership. Natural source end still needs
`Stop` for `-restore[G]`. Both records use `claims` and `restores`
beside `w`, `e` and `s` (SPEC.md 7.3). Shared-call reporting and cycle
budgets remain open.
