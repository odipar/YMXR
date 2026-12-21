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

Claim or restore makes a timer *explicit*. By default the tune
reserves *implicit* timers from init to player shutdown (SPEC.md
2.3.3). See [host calls](BINARIES.md#5-driving-play-the-hosts-side)
and [automatic claims](#43-automatic-entries).

## 3. YMXS

### 3.1 The structure

Rows add two sets.

```java
record Row(Map<Register, Integer> registers,
           Map<Timer, Operation> operations,
           Set<Voice> syncs, Map<Voice, Integer> syncSteps,
           Set<Timer> claims, Set<Timer> restores) { }
```

A `Start`, claim or restore makes a timer part of the tune (YMXS,
SPEC.md 1.6, 1.10). Put the timer in `claims` or `restores` and the
`Start` or `Stop` in `operations` to combine them on one row.

### 3.2 When a timer changes hands

In YMXS, claim a timer before row N's operations (frame step 3).
Restore after the last write (step 5). Stop the effect and discard
pending starts. Preserve place and kept values. Repeat transfers
on each loop. Claim and restore on one row reserve one frame.

Save host settings at claim and restore them on return to resume
host interrupts at the original rate. While claimed, interrupts
drive tune ticks. YMXS, SPEC.md 3.3.6 and 8.4 leave MC68901 sequencing
to the player. See [YMXR claim timing](#41-the-claim-list).

### 3.3 Ownership errors

Explicit timers start with the host. After each row's sync lengths,
check A to D. Under `Timer X: ` check claim, operation and restore
in order. Reject repeated transfers and host-owned `Start`, `Change`
or `Stop`. Final owners must match those before repeat. See
[YMXS 1.11 and 1.12][errors] for the seven diagnostics.

[errors]: https://github.com/odipar/YMXS/blob/main/doc/SPEC.md#structure-errors

### 3.4 Restore and Stop

A restore counts as a stop. A subsequent `Stop` before `Start`
violates rule 3(c) except at the repeat row (YMXS, SPEC.md 6,
rule 3(a)). A host-owned timer still requires a claim (3.3).

### 3.5 Forms and records

YMXS 0.14.0 introduced claims with structure version 14. Version 15,
from YMXS 0.16.0, has one column in place of two. A reader reads both.
Files of an earlier version use implicit timers and reject the columns.

| Format | Location | Encoding |
|---|---|---|
| JSON (YMXS, json.md 6.1) | After `stop` | Emit `claimRestore` where a row claims or restores the timer. 1 claims, 2 restores, 3 claims and restores, and -n is a run of n clear cells (json.md 1.9). |
| CSV (YMXS, csv.md 3.10) | After `stop` | The same column and values, with a blank for a clear cell. |
| Version 14, JSON and CSV | After `stop` | `claim`, then `restore`, each 1 at its rows. |
| Record (YMXS, SPEC.md 7.4) | After `lengths` | `claims` and `restores` list timer letters. Omit empty arrays. |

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
0 to 3. Store row, effect, operation. Claim at init for row 0,
after row N - 1 for row N > 0. For a claim at the repeat row RR,
also claim after the last row of each pass (SPEC.md 3.6.3).
Restore after the indicated row.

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

Use `-lazy` to delay the first claim. With `-restore[G]`, return
the timer after a `Stop` before at least G idle frames (default 50,
zero means 1) or after the final `Stop` in a play-once tune. Entries
can move to free calls within the same stretch of idle frames.
See [placement rules](tools.md#4-the-packers-flags-the-padding-and-the-fill).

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

A `Stop` alone preserves ownership. Natural source end still needs
`Stop` for `-restore[G]`. Both records place `claims` and `restores`
before `e`. YMXS lists timer letters (3.5 above). YMXR lists effect
numbers in ascending order (SPEC.md 7.3).

In the [claims example](conformance/SOURCES.md), row 2 claims and
restores Timer D. The YMXS record lists `"D"` in both arrays. The
YMXR record lists 1 in both, although the player claims D after
row 1 and again after each last row.

Shared-call reporting and cycle budgets remain open.
