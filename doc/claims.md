# Claims and restores

This document is the design of claims and restores: two fields of a YMXS
row, with which a writer sets the frames at which each timer is the
tune's and the frames at which it is the host's, and the list of them in
a YMXR tune file, which the player reads. It is informative and a
proposal: once built, YMXS's SPEC.md, [SPEC.md](SPEC.md),
[BINARIES.md](BINARIES.md) and [tools.md](tools.md) define it, and where
this document and those differ, they are the rule. It replaces the lazy
core of [lazy.md](lazy.md), which reads ahead for its claims; section 6
covers the move from release 0.26.0.

## 1. Why

A tune has each of its timers for the whole tune. YMXS's SPEC.md 4.1
claims the timers of the tune (YMXS, SPEC.md 1.10) before the first frame,
and the player releases them at stop. The lazy core of release 0.26.0
claims each one call before the first row that runs its effect, and
restores each at stop; to find that row it reads the next row at the end
of every call, 82 to 106 cycles for each effect still to claim, in 32
more SNDH cores (lazy.md).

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
| a release | YMXS 0.14.0, which YMXR's `pom.xml` and `go.mod` then require |

## 4. YMXR

### 4.1 The claim list

A tune file of version 16 has the changes of its explicit timers in the
*claim list*: a byte of the claims at init, then entries, each a row, an
effect, and claim or restore, performed at the end of that row's call.
The entries are in row order and, within a row, restores before claims
and effects 0 to 3. A long of the header is the list's offset, 0 for a
tune whose timers are all implicit; SPEC.md 3.3 fixes its place, and
BINARIES.md 1 a field of the bound tune for it.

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
  Each writes its timer's masks.
- **The wrap** sets the list's place to its first entry whose row is RR
  or later.
- **Stop** releases each implicit timer (SPEC.md 4.7 step 1), and
  restores each explicit timer the tune has.
- **An empty list.** Init aims a branch past the comparison, as the lazy
  core aims its branch of 10 cycles once every effect is claimed.

The look-ahead of SPEC.md 4.1.1 goes. The claim and the restore are the
code of the lazy core, `LZCLAIM` and `LZRESTORE` in
`68k/player/ticks.S`.

### 4.3 The tools fill in

`ymxs-to-ymxr`, `ymxs-to-sndh` and `ymxs-to-prg` write the list of the
explicit timers of the structure as the writer set them. A flag fills in
the implicit timers:

| flag | each implicit timer |
|---|---|
| absent | claimed at init and released at stop, as the default core does |
| `-lazy` | claimed at the first row that runs its effect (SPEC.md 4.1.1), as release 0.26.0 claims it |
| `-restore[G]` | restored at each `Stop` followed by G frames or more before its effect runs again, and at the `Stop` after its last run; claimed again at the row that next runs it; 50 frames where G is absent. Its first claim is at init, or with `-lazy` at the first row that runs its effect |

A timer explicit in the structure is the writer's: the tools leave its
claims and restores as they are, at every flag.

A tool places each change of an implicit timer in the timer's *gap*: for a
claim, the calls from the restore before it, or from init, to the call
before the row that runs its effect; for a restore, the calls from its
`Stop` to the call before the next claim, or to the last call. The timer
is stopped at the end of each call of a gap, so the tune plays the same at
any of them.

A claim comes at the latest call of its gap and a restore at the earliest,
so the host has the timer for the most frames. Where that call has a
change already, the writer's or one placed before it, a claim moves one
call earlier and a restore one call later, until it is the only change of
its call; a claim moved before row 0 joins the claims at init, before the
first frame. Where every call of the gap has a change, the change stays at
its first call. The tool places the changes in row order,
and within a row effects 0 to 3.

A gap ends at the wrap: in a tune that repeats to row RR, a change stays
within rows 0 to RR - 1 or within rows RR to the last row, so the loops
perform the same changes.

`ymxr-sndh` and `ymxr-prg` read tune files packed already. With `-lazy` or
`-restore[G]` they compute the claims and restores of each implicit timer
from the tune file's table, which the reader decodes, place them by the
same rule, and write them into the list of the bound tune, so the flags
read a tune file of any version, as `-lazy` does in release 0.26.0. A tune
file's explicit timers keep the list the file has.

### 4.4 The cores

Every core reads the list, so the 32 lazy cores of release 0.26.0 go,
and the SNDH cores are 32 again. The linker (LINKER.md) leaves the
pieces of the list out of a set whose tunes have every timer implicit,
so a linked set of such tunes runs the code of the default core. A core
written with `-carried` has the pieces, and init aims the branch past
them where a tune's list is empty.

### 4.5 What it costs

| part | cycles |
|---|---|
| a call with an empty list | 10, the branch past the comparison |
| a call with entries left in the list | the comparison, to measure |
| a claim | 296 from its first instruction to the writes of the masks (lazy.md, The claim), and the masks: 328 to 340, 490 to 508 with the lookup in |
| a restore | to measure; `LZRESTORE` in a window at level 7, and the masks |
| the reads of lazy.md, The claim | gone: 82 to 106 a call for each effect still to claim |

The window at level 7 of a claim is 180 cycles (lazy.md); a tick of
another timer due inside it waits for its end, once for each claim and
each restore.

Spread (4.3), the changes of implicit timers come one to a call where
their gaps allow, so a call pays for one claim or one restore. Two or more
share a call where the writer set them on one row, or where a gap has a
change at each of its calls.

### 4.6 What stays the same

- every write of every frame, at the cycle of the default core (4.1);
- the square sync: its five writes are one routine at level 7, a claim
  comes one call before the start it serves, and a start finds its
  timer stopped, as in both cores today (lazy.md, The square sync);
- copy from frame and `SBUSY`, which read an effect the host has as a
  stopped timer through the masks;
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
- the SNDH file's `FLAG` and clock tags as today: they list each timer
  the set claims at some row, and a host leaves those to the player at
  the frames the player has them.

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

- `-lazy` keeps its name on `ymxs-to-sndh`, `ymxr-sndh` and
  `ymxs-to-prg`, and writes the claims of 4.3 in place of selecting a
  core.
- Bit 5 of the flags word (BINARIES.md 2.3) is retired: an SNDH file of
  release 0.26.0 has its lazy core in it and plays as before, and
  `ymxr-layout` reads its bit 5 as it does today.
- lazy.md becomes the record of the lazy core of release 0.26.0, and this
  document the design that replaces it.

## 7. Questions to settle

1. **The names.** `claims` and `restores` follow SPEC.md 2.3.3; YMXS has
   neither word yet.
2. **A claimed timer that stays stopped.** A claim of it stops the host's
   timer for the frames the tune has it. The design reads it as an
   explicit timer of the tune; an error of the structure is the other
   choice.
3. **What `-restore[G]` restores after.** A `Stop` alone, or also a source
   that plays once and has run out (YMXS, SPEC.md 6.2), which the tool
   computes from the source's rows and the timer's rate.
4. **The record's keys.** `claims` and `restores` beside the one-letter
   keys `w`, `e` and `s`.
5. **A report of shared calls.** The tools could report each call at which
   two or more of the writer's changes come, with their cycles, so a
   writer sees which one to move to another row.
6. **The measure.** One change a call, or a budget of cycles a call, which
   would let two restores share a call once the cost of a restore is
   measured.
