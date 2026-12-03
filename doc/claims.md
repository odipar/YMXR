# Claims and restores

This document is the design of claims and restores: two fields of a YMXS
row, with which a writer sets the frames at which each timer is the
tune's and the frames at which it is the host's, and the list of them in
a YMXR tune file, which the player reads. It is informative: YMXS's
SPEC.md, [SPEC.md](SPEC.md), [BINARIES.md](BINARIES.md) and
[tools.md](tools.md) define it, and where this document and those differ,
they are the rule. It replaces the lazy core of [lazy.md](lazy.md), which
reads ahead for its claims; section 6 covers the move from release
0.26.0, and section 7 the questions the build settled.

## 1. Why

Before YMXS 0.14.0, a tune had each of its timers for the whole tune:
YMXS's SPEC.md 4.1 claimed the timers of the tune (YMXS, SPEC.md 1.10)
before the first frame, and the player released them at stop. The lazy
core of release 0.26.0 claims each one call before the first row that
runs its effect, and restores each at stop; to find that row it reads the
next row at the end of every call, 100 cycles and 82 to 106 for each
effect still to claim, in 32 more SNDH cores (lazy.md).

With claims and restores in the structure, the writer of a tune sets where
each timer changes hands, as often as the tune needs: a tune that runs a
digidrum on Timer C for a minute and then rests for two can return Timer C
to the operating system's 200 Hz clock for those two minutes. A tool fills
in the timers a writer leaves alone, and spreads the changes it fills in
over separate calls. The player performs the changes from a list the tool
writes, each at the end of a call, in place of reading ahead.

## 2. Terms

- A *claim* of timer X at row N: X is the tune's from frame N on.
- A *restore* of timer X at row N: X is the host's after frame N, with the
  settings the host had at the claim before it.
- A timer is the tune's or the host's at each frame. A timer of the tune
  is *explicit* where some row of the tune claims or restores it, and
  *implicit* otherwise.

YMXR's SPEC.md 2.3.3 has the five operations on a timer these build on:
a claim is *keeping* the timer and then *claiming* it, and a restore is
*restoring* it. *Releasing*, the default core's step at stop, remains as
it is, for implicit timers.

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

They are fields of the row beside `operations`, so a row may claim a
timer and start it, and restore a timer and stop it: SPEC.md 1.6 allows
one operation on each timer a row.

The timers of a tune (YMXS, SPEC.md 1.10) become the timers on which some
row performs a `Start`, a claim or a restore.

### 3.2 When a timer changes hands

- **A claim at row N.** Between the last write of frame N - 1 and the
  first write of frame N, the player keeps the host's settings of the
  timer and claims it; for row 0, before the first frame (YMXS, SPEC.md
  4.1). The operation of row N on the timer runs on a timer of the tune,
  stopped, with every value the timer keeps (YMXS, SPEC.md 1.7) as the
  row before left it.
- **A restore at row N.** Between the last write of frame N and the first
  write of frame N + 1: the player stops the timer, discards the `Start`
  pending on it (YMXS, SPEC.md 3.5), and restores the settings it kept at
  the claim. The values the timer keeps remain for a later claim.
- **Both at row N.** The timer is the tune's for frame N alone.
- **The wrap.** A row's claims and restores apply each time the row plays,
  in the pass and in every loop.
- **An implicit timer** is claimed before the first frame and the host
  has it again after the last, as YMXS's SPEC.md 4.1 defines today.

The ticks of a timer between its claim and its restore are the tune's
(YMXS, SPEC.md 5); outside them the host's handler runs at the host's
rate. YMXS's SPEC.md 3.3.6 and 8.4 leave what a claim writes to the
MC68901 to a player, and this design keeps that: YMXS defines when a
timer changes hands, and a player how.

### 3.3 Errors of the structure

A check follows which of the two has each explicit timer at each row, in
row order; before row 0 the host has every explicit timer. Seven
conditions join YMXS's SPEC.md 1.11:

| condition | reported as |
|---|---|
| a claim of a timer the tune has at its row | `a claim of a timer the tune has already` |
| a `Start` on a timer the host has at its row | `a start on a timer the host has` |
| a `Change` on a timer the host has at its row | `a change on a timer the host has` |
| a `Stop` on a timer the host has at its row | `a stop on a timer the host has` |
| a restore of a timer the host has at its row | `a restore of a timer the host has already` |
| in a tune whose repeat row RR is one of its rows, a timer the tune has after the last row and the host has before row RR | `the tune has Timer X after the last row, and the host before the repeat row` |
| in a tune whose repeat row RR is one of its rows, a timer the host has after the last row and the tune has before row RR | `the host has Timer X after the last row, and the tune before the repeat row` |

The first five are errors of a row, reported under the row's `Timer X: `
prefix after the sync lengths of the row, a timer at a time, A to D: its
claim, then its operation, then its restore. The last two are errors of
the tune, reported after the rows (YMXS, SPEC.md 1.12). They make the pass
and every loop read alike, so a check reads one pass.

### 3.4 The rules

A restore ends an effect as a `Stop` does, one step later: an effect
running at a restore runs at step 4 of the frame, the register writes of
its row, and ends after it, and the restore discards the `Start` pending
on the timer (YMXS, SPEC.md 6.2, 6.3). A `Stop` after a restore, before
the next `Start` on the timer, breaks rule 3, as a second `Stop` does
(rule 3(c)).

### 3.5 Forms and records

- **JSON** (YMXS, json.md 6.1): each timer object has two more columns,
  `claim` and `restore` after `stop`, 1 at a row that claims or restores
  the timer and -1 at every other row; an emitter writes each where some
  row sets it.
- **CSV** (YMXS, csv.md 3): the block of an explicit timer has two more
  columns, `claim` and `restore` after `stop`, a cell of `1` or empty; the
  block of an implicit timer is as before.
- **The record** (YMXS, SPEC.md 7.4): a frame's line has `"claims":[...]`
  and `"restores":[...]` after `lengths`, each the timers of the row by
  letter, where the row has one.
- **The version** is 14. A reader of version 14 reads a file of version 13
  or before with every row's two sets empty, so every timer of such a tune
  is implicit; a `claim` or a `restore` column in such a file is an error
  of the form.

### 3.6 What building it changes in YMXS

| part | change |
|---|---|
| SPEC.md | 1.1 the two fields; 1.6 and 1.10; 3.3.6 and 4.1 the claim and the restore; 4.2 the two places in a frame; 1.11 and 1.12 the seven conditions; 4.7 a claim and a restore; 6.2, 6.3 and rule 3(c); 7.4 the record; 8.4 |
| json.md, csv.md | the two columns, version 14 |
| the check, the readers, the emitters, the recorder | Java and Go |
| the conformance tunes | a tune that claims and restores a timer, in the pass and across the wrap, and the record of it |
| a release | YMXS 0.14.0, which YMXR's `pom.xml` and `go.mod` require |

## 4. YMXR

### 4.1 The claim list

A tune file of version 16 has the changes of its explicit timers in the
*claim list*: the count of entries, a byte of the claims at init and a
byte 0, then the entries, six bytes each: a row, an effect, and 0 for a
claim or 1 for a restore, performed at the end of that row's call. The
entries are in row order and, within a row, restores before claims and
effects 0 to 3. The header's long at 24 is the list's offset (SPEC.md
3.6.1). A writer writes
version 16 for a tune with a claim list, and the version its columns need
for a tune whose timers are all implicit. A bound tune has the list after
its source index, and bit 5 of byte 10 marks it (BINARIES.md 1.1).

The writer computes the list from the structure:

| YMXS | YMXR entry |
|---|---|
| a claim at row 0 | bit i of the claims at init, effect i on the timer |
| a claim at row N, N 1 or more | a claim at the end of call N - 1 |
| a claim at row RR of a tune that repeats to RR | as above, and a claim at the end of the last row's call as well, the call before each loop |
| a restore at row N | a restore at the end of call N |

The YMXR entry comes at the end of the call before the frame of the
YMXS claim, after that call's last write, so every write of every frame
comes at the cycle at which the default core makes it (lazy.md, Timing).

### 4.2 The player

- **Init** claims the implicit timers among the effects used, as SPEC.md
  4.1 step 6 does today, and keeps and claims the explicit timers of the
  claims at init. Init writes the select masks that lazy.md, Before the
  claim, defines, so the timer of an explicit effect the host has reads as
  stopped.
- **The end of each call**, after its last write, compares the row with
  the row of the next entry, and performs each entry of that row at
  interrupt level 7: a claim keeps the timer and claims it, a restore
  stops it, discards its pending start (SPEC.md 4.8) and restores it.
  The call then writes the four timers' masks once.
- **The wrap** sets the list's place to its first entry whose row is RR
  or later.
- **Stop** releases each implicit timer (SPEC.md 4.7 step 1), and
  restores each explicit timer the tune has.
- **An empty list.** Init aims a branch past the comparison, as the lazy
  core aims its branch of 10 cycles once every effect is claimed.

The look-ahead of release 0.26.0 goes, and SPEC.md 4.1.1 defines the
claim list in its place. A claim is the macro `KEEP` of
`68k/player/ticks.S`, and a restore the macros `RESTORE` and `UNHOOK`.

### 4.3 The tools fill in

`ymxs-to-ymxr`, `ymxs-to-sndh` and `ymxs-to-prg` write the list of the
explicit timers of the structure as the writer set them. A flag fills in
the implicit timers:

| flag | each implicit timer |
|---|---|
| absent | claimed at init and released at stop, as the default core does |
| `-lazy` | claimed at the first row that runs its effect (SPEC.md 4.1.1), as release 0.26.0 claims it |
| `-restore[G]` | restored at each `Stop` followed by G frames or more before its effect runs again, and at the last `Stop` of a tune that plays once; claimed again at the row that next runs it; 50 frames where G is absent, and 0 reads as 1. Its first claim is at init, or with `-lazy` at the first row that runs its effect |

A timer explicit in the structure is the writer's: the tools leave its
claims and restores as they are, at every flag.

A tool places each change of an implicit timer in a *stretch* (tools.md
4.8): calls after which the timer stays stopped until the call before a
row that runs its effect. The tune plays the same with the change at any
call of its stretch.

A claim comes at the last call of the stretch it ends and a restore at the
first call of the stretch it begins, so the host has the timer for the
most frames. Where that call has an entry already, the writer's or one
placed before it, a claim moves one call earlier and a restore one call
later, within its stretch, until it is the only entry of its call; a claim
moved before row 0 joins the claims at init, before the first frame. Where
every call of the stretch has an entry, the change stays at the call it
begins at. The tool places the changes in row order, and within a row
effects 0 to 3.

A stretch ends at the wrap: in a tune that repeats to row RR, a change
stays within rows 0 to RR - 1 or within rows RR to the last row, so the
loops perform the same changes.

`ymxr-bind`, `ymxr-sndh` and `ymxr-prg` read tune files packed already.
With `-lazy` or `-restore[G]` they compute the claims and restores of each
implicit timer from the tune file's table, which the reader decodes,
place them by the same rule, and write them into the list of the bound
tune, so the flags read a tune file of version 9 to 16. A tune file's
explicit timers keep the list the file has.

### 4.4 The cores

Every core reads the list, so the 32 lazy cores of release 0.26.0 go,
and the SNDH cores are 32 again. The list's pieces are blocks of the
linker (LINKER.md): `claims`, the list's routines and the writes of the
masks in the timers' table; `claim0` to `claim3`, the claim and the
restore of each effect's timer; and `claimsync` and `claimcopysync`, the
writes of the masks in the sync's tests. A song links `claims` and the
block of each effect a list names where a tune of it has a claim list,
`claimsync` where that tune syncs a voice as well, and `claimcopysync`
where it also copies from frame; a linked set of tunes whose timers are
all implicit runs the code of the default core. A core written with
`-carried` has every piece, and init aims the branch past the comparison
where a tune's list is empty. performance.md, A cut, has the bytes of the
blocks, and BINARIES.md 5.2 the claims block of the workspace.

### 4.5 What it costs

The rig counts the cycles of the list on DTX's cycle counter, and
performance.md, The claim list, has them: the branch past the comparison
for an empty list, the comparison while an entry is to come, a call that
performs entries, a claim, a restore, the writes of the masks, and the
window at level 7 of a claim and of a restore. A tick of another timer due
inside a window waits for its end. The reads of lazy.md, The claim, go;
with `-lazy`, a call while a claim is to come runs the comparison in their
place.

Spread (4.3), the changes of implicit timers come one to a call where
their stretches allow, so a call pays for one claim or one restore. Two or
more share a call where the writer set them on one row, or where a stretch
has an entry at each of its calls.

### 4.6 What stays the same

- every write of every frame, at the cycle of the default core (4.1);
- the square sync: its five writes are one routine at level 7, a claim
  comes one call before the start it serves, and a start finds its
  timer stopped, as in both cores of release 0.26.0 (lazy.md, The square
  sync);
- copy from frame and the sync's tests, which read an effect the host has
  as a stopped timer through the masks;
- every tick: the handlers are the same code.

### 4.7 What the host sees

- its interrupts on its handler between a restore and the next claim,
  at the count the host wrote last (lazy.md, What the MFP leaves to the
  host);
- one latched tick dropped at each claim, which clears the pending bit
  (SPEC.md 2.3.3);
- a new period of its timer at each restore;
- on Timer C, the operating system's clock, short by the ticks of the
  frames the tune has it;
- the SNDH file's `FLAG` and clock tags as in release 0.26.0: `FLAG`
  lists each timer the set's effects run (BINARIES.md 3.2), and a host
  leaves those to the player at the frames the player has them.

## 5. Tests

- **YMXS.** The seven conditions and rule 3(c), each in the check of both
  trees; the two columns read back from JSON and CSV; the record of the
  conformance tune; a file of version 13 read with every timer implicit.
- **The rig.** Each tune with explicit timers plays against the model
  tick by tick, with the owner of each timer at each frame; after each
  restore, the vector, the control register, the enable register and the
  mask register are the host's as they were at the claim; each claim
  comes at the end of the call before its frame; and the cycles of 4.5
  against DTX's cycle counter.
- **The Java and Go trees.** The list each writer computes, the same in
  both, for the cases of the table of 4.1, the wrap included, and for each
  flag of 4.3; the place of each change of an implicit timer in its gap,
  beside the writer's changes, at the wrap and in a gap with a change at
  each call; the reader's record of the list (SPEC.md 7).
- **The conformance kit.** A tune file of version 16 with a claim, a
  restore and a claim at the repeat row.

## 6. From release 0.26.0

- `-lazy` keeps its name on `ymxs-to-sndh`, `ymxs-to-prg`, `ymxr-sndh`
  and `ymxr-prg`, and writes the claims of 4.3 in place of selecting a
  core; `ymxr-bind` reads it and `-restore[G]` as well.
- Bit 5 of the flags word (BINARIES.md 2.3) is 0 in every core: an SNDH
  file of release 0.26.0 has its lazy core in it and plays as before, and
  `ymxr-layout` reads its bit 5 as it did.
- lazy.md is the record of the lazy core of release 0.26.0, and this
  document the design that replaced it.

## 7. Questions settled

1. **The names.** YMXS 0.14.0 names the two fields `claims` and
   `restores`, after SPEC.md 2.3.3, and their JSON and CSV columns `claim`
   and `restore`.
2. **A claimed timer that stays stopped** is an explicit timer of the
   tune (YMXS, SPEC.md 1.10): a claim of it stops the host's timer for the
   frames the tune has it.
3. **What `-restore[G]` restores after** is a `Stop` alone (tools.md
   4.8): a source that plays once and has run out leaves its timer to the
   tune until a `Stop`.
4. **The record's keys** are `claims` and `restores`, beside the
   one-letter keys `w`, `e` and `s`, in YMXS's record and in the reader's
   (SPEC.md 7.3).
5. **A report of shared calls**, each call at which two or more of the
   writer's changes come, is left to a later version.
6. **The measure** is one change a call (4.3); a budget of cycles a call
   is left to a later version.
