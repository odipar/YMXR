# Claims and restores

A tune and its host can share a timer. The tune *claims* the timer when
it needs it, and *restores* it to the host afterwards. A tune can use
Timer C for a few drums, for example, and leave the 200 Hz clock of the
system running in the passages between them.

This is not the same as starting and stopping an effect. A timer that is
stopped can still belong to the tune.

## 1. Why

Before YMXS 0.14.0, a tune had its timers from beginning to end. YMXR
0.26.0 added 32 [lazy cores](history/lazy.md), which claimed a timer
only when a row needed it. To claim it in time, they read the rows one
call ahead, which cost 100 cycles plus 82 to 106 for each effect that
was not claimed yet.

A [claim list](SPEC.md#36-the-claim-list) in the file makes that search
unnecessary, and a timer can go back and forth any number of times.

## 2. Terms

A timer that the tune claims or restores in some row is *explicit*. Any
other timer of the tune is *implicit*: the tune has it from init until
the player stops (SPEC.md 2.3.3). For the calls of a host see [the
host's side](BINARIES.md#5-driving-play-the-hosts-side). A tool can also
add claims to a tune [automatically](#43-automatic-entries).

## 3. YMXS

### 3.1 The structure

A row has two sets for this, `claims` and `restores`:

```java
record Row(Map<Register, Integer> registers,
           Map<Timer, Operation> operations,
           Set<Voice> syncs, Map<Voice, Integer> syncSteps,
           Set<Timer> claims, Set<Timer> restores) { }
```

A start, a claim or a restore makes a timer part of the tune (YMXS,
SPEC.md 1.6, 1.10). A row can claim a timer and start it, or stop it and
restore it: put the timer in the set and the `Start` or `Stop` in
`operations`.

### 3.2 When a timer changes hands

A claim in row N comes before the operations of that row (step 3 of a
frame). A restore comes after the last write of the row (step 5). It
stops the effect and drops a pending start, but the place in the source
and the values of the timer do not change. A tune that repeats does all
of this again in each pass. A row that both claims and restores has the
timer for one frame.

At a claim the player saves the settings of the host, and at a restore
it puts them back, so that the interrupts of the host go on at their old
rate. Between the two, the interrupts of the timer are ticks of the
tune. YMXS, SPEC.md 3.3.6 and 8.4 leave the exact writes to the MC68901
to the player. [The claim list](#41-the-claim-list) has the timing in
YMXR.

### 3.3 Ownership errors

An explicit timer begins with the host. The check visits each row after
its sync lengths, and Timers A to D in turn. For each it checks the
claim, then the operation, then the restore. It is an error to claim a
timer that the tune has, to restore one that the host has, and to start,
change or stop one that the host has. In a tune that repeats, each timer
must have the same owner before the repeat row as after the last row.
[YMXS 1.11 and 1.12][errors] have the seven messages. The five about a
row begin with `row N: Timer X: `.

[errors]: https://github.com/odipar/YMXS/blob/main/doc/SPEC.md#structure-errors

### 3.4 Restore and Stop

A restore is also a stop. Another `Stop` before the next `Start`
therefore breaks rule 3(c), except in the repeat row (YMXS, SPEC.md 6,
rule 3(a)). If the host has the timer, a claim has to come first (3.3).

### 3.5 Forms and records

Claims came with YMXS 0.14.0 and version 14 of the structure. That
version has two columns in a file, one for claims and one for restores.
Version 15, from YMXS 0.16.0, has a single column for both. A reader
reads both versions. In a file of an earlier version every timer is
implicit, and the columns are an error.

| Format | Location | Encoding |
|---|---|---|
| JSON (YMXS, json.md 6.1) | After `stop` | Emit `claimRestore` where a row claims or restores the timer. 1 claims, 2 restores, 3 claims and restores, and -n is a run of n clear cells (json.md 1.9). |
| CSV (YMXS, csv.md 3.9) | After `stop` | The same column and values, with a blank for a clear cell. |
| Version 14, JSON and CSV | After `stop` | `claim`, then `restore`, each 1 at its rows. |
| Record (YMXS, SPEC.md 7.4) | After `lengths` | `claims` and `restores` list timer letters. Omit empty arrays. |

### 3.6 Implementations

The Java tree and the Go tree both check claims, and both write them in
the record. YMXS, SPEC.md 1.1, 1.6 and 1.10 describe the fields, and
3.3.6, 4.1, 4.2 and 4.7 the playback.

## 4. YMXR

### 4.1 The claim list

From version 16 on a file has the offset of the list in the long at 24
(SPEC.md 3.6.1). If all timers are implicit, the other columns select
the version. Binding sets bit 5 of byte 10, and puts the list after the
index (BINARIES.md 1.1).

The list begins with the number of entries, a byte with the timers that
are claimed at init, and a zero byte. Then come the entries of six
bytes: the row, the effect, and 0 for a claim or 1 for a restore. They
are in the order of the rows. In one row, restores come before claims,
and effect 0 before effect 3.

The player makes these changes at the end of a call, so a claim is in
the list one row earlier than in the tune (SPEC.md 3.6.3):

- A claim in row 0 is made at init.
- A claim in row N, from 1 on, is made after row N - 1.
- A claim in the repeat row RR is also made after the last row, in each
  pass.
- A restore in row N is made after row N.

### 4.2 The player

- **At init** it claims the implicit timers that the tune uses (SPEC.md
  4.1 step 6), and the explicit ones that the list has for init. A mask
  for each timer makes the timers of the host look stopped. If the list
  is empty, a branch of 10 cycles skips the rest of this work. A plain
  core runs it only for a tune that plays once, and the linker leaves it
  out if all lists of a set are empty
  ([costs](performance.md#the-claim-list)).
- **At the end of a call**, after the last write, it compares the row
  with the next entry. It performs each entry for this row at level 7.
  Before a claim it saves the settings of the host, and at a restore it
  drops a pending start (SPEC.md 4.8). Then it updates all four masks at
  once.
- **At the repeat** it goes on with the first entry at or after RR.
- **At the stop** it releases the implicit timers (SPEC.md 4.7 step 1),
  and restores the explicit ones that the tune still has.

In `68k/player/ticks.S`, the macro `KEEP` is for claims, and `RESTORE`,
`UNHOOKP`, `UNHOOKW` and `UNHOOKR` are for restores.

### 4.3 Automatic entries

`ymxs-to-ymxr`, `ymxs-to-sndh` and `ymxs-to-prg` keep the claims that
are in the tune. For a tune with implicit timers, the last two of these,
`ymxr-bind`, `ymxr-sndh` and `ymxr-prg` can compute from the table when
each timer is needed, and add entries for it. They do so for files of
versions 7 to 18.

- `-lazy` makes the first claim as late as possible.
- `-restore[G]` restores a timer after a `Stop` if it is idle for at
  least G frames, 50 by default, where 0 means 1. In a tune that plays
  once it also does so after the last `Stop`.

If a call already has an entry, the new one can move to another call in
the same idle stretch. See [the rules for
this](tools.md#4-the-packers-flags-the-padding-and-the-fill).

**When can a game use Timer B?** In Steen's [*Hydrophobic
Sealant*][song] the first operation on `timerB` is in row 769. The
export is of version 13, so its timers are implicit, and the player
claims Timer B at init. With `-lazy` the host has it until the end of
frame 768.

[song]: https://github.com/odipar/YMXS/blob/main/doc/tunes/hydrophobic.ymxs

### 4.4 The cores

Since 0.27.0 every [SNDH core](BINARIES.md#2-the-sndh-core) supports
claim lists. For a set with entries, [the linker](LINKER.md#blocks)
keeps the block `claims` and those of `claim0` to `claim3` that it
needs. With sync it also keeps `claimsync`, and with sync, lookup and
copy from frame `claimcopysync`. A set with only implicit timers does
not have this code. With `-carried` all of it is there. See [the
sizes](performance.md#a-cut) and BINARIES.md 5.2.

### 4.5 Costs

The [measured costs](performance.md#the-claim-list) are for an empty
list, a comparison, an entry, a change of owner and the masks. Ticks
wait while the player is at level 7. So that these costs do not add up
in one call, an added entry shares a call with another one only if every
call of its idle stretch has an entry, or if it is a claim in the call
for the repeat row RR.

### 4.6 Timing

Because the changes come at the end of a call, the [times of the other
writes](history/lazy.md#timing) and the handlers of the ticks stay the
same. A sync still makes its five writes at level 7. A timer is stopped
when it is claimed, and is started later. Copy from frame and sync use
the masks to skip timers of the host.

### 4.7 What the host sees

After a restore the timer begins a new period, with the count of the
host (BINARIES.md 2.8, 5.2). A claim can lose one tick that was pending
(SPEC.md 2.3.3). While the tune has Timer C, the clock of the system
does not count, and while it has Timer D, the serial port has another
speed. The clock tag and the `FLAG` tag of an SNDH file are for all its
tunes together (BINARIES.md 3.2).

## 5. Tests

YMXS tests the seven errors, rule 3(c), the records, and version 13,
where all timers are implicit. The rig compares the player with the
model: the owner of each timer, the ticks, the timing and the restored
settings, with the cycle counts of DTX. The Java and the Go tools must
write the same lists and records, for all flags, for stretches where a
call already has an entry, for claims in the tune, and across the
repeat, also where version 16 has a claim and a restore in the repeat
row.

## 6. From release 0.26.0

In YMXR 0.27.0 the claim lists took the place of the lazy cores of
0.26.0, which halved the number of cores to 32. [BINARIES.md
2](BINARIES.md#2-the-sndh-core) lists those that were added later. Bit 5
of the descriptor, which marked a lazy core, is now 0, but `ymxr-layout`
still reads it for old files (BINARIES.md 2.3). `-lazy` now adds entries
to the list (4.3), in `ymxr-bind` and in the commands for SNDH files and
programs.

## 7. Questions settled

**Does a `Stop` restore a timer?** No, the tune still has it.

**Does `-restore[G]` see the end of a source that plays once?** No, it
needs a `Stop`.

**How do the records show claims?** Both the YMXS and the YMXR record
have `claims` and `restores` before `e`. YMXS lists the letters of the
timers (3.5), and YMXR the numbers of the effects, from low to high
(SPEC.md 7.3).

**What if one row does both?** In the [claims
example](conformance/SOURCES.md), row 2 claims and restores Timer D. The
YMXS record of that row has `"D"` in both lists, and the YMXR record has
1 in both. The player, though, claims Timer D after row 1, and again
after every last row.

Two questions are still open: how to report entries that share a call,
and how many cycles they may cost.
