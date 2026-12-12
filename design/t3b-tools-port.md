# Port of pass 3b to the tools' model of the ticks

#473, 0.39.0. The tools' model of the ticks (Ticked.java, ticked.go)
follows the rows of pass 3b as the core and the rig of `$W/p3b/p3b.patch`
do: a row that changes the timer of a followed source without a start
(stage 1), and a start of a source that plays once whose control byte is
below $E0 (stage 2, the gap). The rules are those of `$W/p3b/notes.md`;
the rig's TickModel and the 68000 routines named below are the reference.
Java and Go perform the same operations, line for line.

The rig is `$W/t3b/rig`, a copy of `$W/p3b/tree` at 23:32, after p3b.patch
(22:32). Its 68000 files are those of p3b.patch, and equal those of
`$W/p3b/tree` at 00:15 (diff of buffer.S, effect.S, emits.S and equates.S:
0 lines). The copy adds a dump to test_ymxr.py, the head of each frame's
records and the frame code's first access to each select, in `READS_DIR`.
t3b.patch and p3b.patch change separate files, and t3b.patch applies to
base with `patch -p1`.

## What the port changes

The record of an effect:

- FPH and FPHF: at a row, phi, the time from the play call of the row's
  frame to the timer's next tick, in cycles and 1 / 65,536 of a cycle;
  from the pass after the row, O, phi less T. For a stopped timer FPH is
  the count.
- The row's flags: bits 7 to 5 of the control column, a start of the gap
  (8), a count (`$10`), a stop (2), and bit 0 for a timer that counts at
  the row.
- The marks: 6 for a timer a row leaves stopped, 7 for a row until the
  pass of the next frame, and bit `$10` for a following whose timer has
  halted. A halt in ymxr_mone, in the pass, in a resolve and at an event
  sets bit `$10` and the select 0, and leaves the mark, FHALT and the
  source as they are, so a later row reads the halted timer. Base set the
  mark 0 there.

The effect's rows (emits.S and effect.S):

- `timerRow` (ETAKE, ymxr_mtake): a count alone, a count on the live
  select, and a stop (before the stop's writes). The first row of a frame
  reads the timer at the row (`at`, ymxr_mat); a later row of the frame
  adds its flags.
- `controlRow` (ETAKEK): a row that sets the control column without a
  start, bits 7 to 5 as flags, and the stop's control byte after the stop.
- `gapStart` (ETAKES, ymxr_mtakes): a start of a source of one column, not
  counted, that plays once (repeat equal to rows), control byte below $E0,
  on a followed effect.
- A row that writes the select with a count, on a record that a row of
  the frame left at mark 7, adds the count flag.

The new steps of the advance (buffer.S):

- `at` (ymxr_mat): the timer at frame n's play call, from the record: `Y =
  (n - FSTART + 1) L - O`, `k = (Y - 1) / T` for Y above 0; a counting
  timer leaves `phi = (k + 1) T - Y` in FPH and FPHF and row `P + k` in
  FHALT; a halted one leaves the count in FPH and `P + J - 1` in FHALT.
  Marks 1 and 3 and the stopped mark are read; a list (mark 2) is resolved
  first; another source or another mark leaves the mark 0.
- `fresh` (ymxr_mnew), in the pass of frame n + 1: the row's stop, reset
  or select, count and place in the order of SPEC.md 4.3; a select on a
  counting timer scales phi by the new prescaler over the old; a stop
  leaves the main counter (`stopped`). A counting timer has mark 3,
  `FSTART = n`, `FSTOP = -J` and the halt `n + qf((J - 1) T + w, fr)`; a
  stopped one mark 6, the count in FPH and the place in FHALT.
- `qf` (ymxr_mqf): q of d cycles and a fraction of a cycle.
- `last` (ymxr_mlast): row F and the row that stops the timer, of the
  running cut on shapes 4 to 10.

Changes to steps of base:

- The resolve of a list adds O to each entry's Y and FPH to the halt, and
  a list's count at or above XN_LIST clears FPH.
- `follow` clears FPH and FPHF at mark 1 and at a switch's mark.
- A switch leaves mark 4 (SWITCHED) on both cores; base left 1 on the core
  without the lookup.
- A start adds 2 to the high byte of WS_LEFT (leftHi), as EMARK does,
  where base set it to 2, so a row's 4 in the frame remains; a start
  leaves mark 7 as it is.
- The pass sets FSTART at a start's first frame, follows a record of mark
  7 from its row (`fresh`), and skips mark 6.
- `one` (ymxr_mone): a halt in the start's frame leaves mark `$11`.

## The comparison against the rig

Each set ran on the rig with `-j3`. The rig plays each tune twice, the
advance once a frame and two frames every other frame, and the dump is of
the first run. For each frame of each tune the tools'
model (traced copies of the tree's Ticked.java and ticked.go,
proto/jtrace.py and proto/gotrace.py) is read against the dump: the select
and the mark of each record after the pass, the frame code's first access
to each select, the reads, and the reads the model answers otherwise.
FHALT and T are compared at mark 1, and FHALT, FPH, FPHF, FSTOP, T and
FSTART at mark 3 (FSTART on the core with the lookup only), FHALT and FPH
at mark 6. At a halted following (bit `$10`) a later row reads the row
that stops the timer, and the comparison skips the fields there.

The tunes: z1 to z4 (`$W/rap/tunes/z`), p1 to p14 (`$W/z2/tunes`), q1 to
q12 (`$W/p3b/tunes`, the probes of pass 3b), the fix set (`$W/s4impl/fix`,
20 tunes) and the kit (doc/conformance/tunes, 29 tunes; the binder rejects
wrong-version.ymxr). The core without the lookup leaves out a tune with a
cut: its sets are z, p and q (10 tunes run, 20 left out) and the 32 tunes
of the kit and the fix set without a cut (ref/plainlist.txt).

The comparison of each set, the run the rig dumps; a mismatch is a select,
a mark, a first access, a field, or a read the model answers otherwise,
that differs (proto/cmp.py, `-go` for Go). Fields counts the lines of
marks 1, 3 and 6, where the fields are compared:

| set | the rig's flags | tunes | lines | reads | otherwise | fields | Java | Go |
|---|---|---|---|---|---|---|---|---|
| map | `-map -ticked` | 78: z, p, q, the fix set, the kit | 360,000 | 66,005 | 1,500 | 29,239 | 0 | 0 |
| mapdefer | `-map -defer -ticked` | 30: z, p, q | 111,000 | 16,506 | 1,500 | 29,239 | 0 | 0 |
| plainz | `-ticked` | 10 of z, p, q | 33,000 | 0 | 0 | 24,242 | 0 | 0 |
| plain | `-ticked` | 32 of the kit and the fix set | 138,000 | 5,316 | 0 | 3,278 | 0 | 0 |
| vblmap | `-map -ticked`, L of the VBL | 50: z, p, q, the fix set | 183,000 | 22,381 | 1,500 | 29,239 | 0 | 0 |
| vblplain | `-ticked`, L of the VBL | 10 of z, p, q | 33,000 | 0 | 0 | 24,242 | 0 | 0 |

A line is a frame and an effect. The map set ran twice; the first run
(23:32) dumped the lines without the fields, and its sel, mark and first
match as well.

The rig's summary lines, both runs added; every run passes, and the
otherwise reads are the rig's warnings, 250 a run on each of p1, p2, p3,
p5, p6 and p7:

| set | rows without a start | starts of the gap | against the next tick | not followed | reads | otherwise |
|---|---|---|---|---|---|---|
| map | 19,268 | 4,500 | 9,500 | 0 | 132,010 | 3,000 |
| mapdefer | 18,500 | 4,500 | 9,500 | 0 | 33,012 | 3,000 |
| plainz | 9,500 | 3,000 | 6,000 | 0 | 0 | 0 |
| plain | 768 | 0 | 0 | 0 | 10,632 | 0 |
| vblmap | 18,500 | 4,500 | 9,500 | 0 | 44,762 | 3,000 |
| vblplain | 9,500 | 3,000 | 6,000 | 0 | 0 | 0 |

The sets at L of the VBL run with `-length49100.2400054931640625`,
49,100.24 MFP cycles a frame against 49,152 at L0 of 50 Hz.

## Reads and warnings before and after

Base is the tools' model of `$W/t3b/base`, tree the port; the rig is pass
3b's (proto/before.py):

| set | reads: rig | base | tree | otherwise: rig | base | tree |
|---|---|---|---|---|---|---|
| map | 66,005 | 65,256 | 66,005 | 1,500 | 1,500 | 1,500 |
| mapdefer | 16,506 | 15,757 | 16,506 | 1,500 | 1,500 | 1,500 |
| plainz | 0 | 0 | 0 | 0 | 0 | 0 |
| plain | 5,316 | 5,316 | 5,316 | 0 | 0 | 0 |
| vblmap | 22,381 | 21,632 | 22,381 | 1,500 | 1,500 | 1,500 |
| vblplain | 0 | 0 | 0 | 0 | 0 | 0 |

The tunes where base and tree differ:

| tune | reads: rig | base | tree |
|---|---|---|---|
| z3, map, mapdefer and vblmap | 2,002 | 1,503 | 2,002 |
| q6, map, mapdefer and vblmap | 750 | 500 | 750 |

After the rows of z3 and q6 the rig of pass 3b follows the timer, and the
frame code reads the select from the model: 499 more reads in z3 and 250
in q6. Base leaves those timers unfollowed and counts none of these reads;
the port counts each and answers it as the timer. p9 and p10 have 500
reads on base and on tree, and both answer each as the timer. The warnings
before and after are the same: p1, p2, p3, p5, p6 and p7, 250 reads each
on Timer A, one every 12 frames from the frame of the table below, on the
core with the lookup and on that core with the deferred start. A cut in
each of these tunes leaves them out of the sets of the core without the
lookup. These are the reads of the select by the frame code before the
frame writes it, which p3b's notes list under "Reads the tools warn of";
the rows of pass 3b add none.

| tune | first read |
|---|---|
| p1 | frame 1, Timer A |
| p2 | frame 1, Timer A |
| p3 | frame 2, Timer A |
| p5 | frame 1, Timer A |
| p6 | frame 1, Timer A |
| p7 | frame 1, Timer A |

## The tools

`ymxr-sndh -buffered` built from base and from tree, on each tune alone
(the core linked for it), on z1 to z4, p1 to p14, q1 to q12, the fix set
and the kit (83 tunes): the SNDH files are the same byte for byte, the
exits are the same, and the warnings are the same lines, on p1, p2, p3,
p5, p6 and p7, `Timer A in frames 1, 13, 25, 37, 49 and 245 more` (p3 from
frame 2). `ymxs-to-sndh -buffered` of base and of tree on the private
songs kept outside the repository writes the same files, with no warning.
The Go model of tree counts the reads of p1 to p14 and z3 that the rig
counts in the map set, and answers the same reads otherwise, on the core
linked for each tune as on the core carried; base differs on z3 alone,
1,503 reads on both cores (proto/linkbase, proto/linktree).

## The tests

- ym/ticked/rows.json: q1 to q12 as YMXS structures, written by
  `effects_tune` of the rig (proto/genrows.py from the cases of
  `$W/p3b/probe/mkq.py`); README.md lists it.
- TickedTest:
  `theRowsOfPass3bHaveTheReadsOfTheRigAndAnswerEachAsTheTimer`, the reads
  of q1 to q12 as the rig counts them (q6 750, q11 250, the others 0), and
  the model answers each as the timer. ticked_test.go:
  `TestTheRowsOfPass3bHaveTheReadsOfTheRigAndAnswerEachAsTheTimer`, the
  same. The figures of the kit, the deferred starts and p1 to p14 in both
  remain as they were.

The runs, in tree:

- `go test ./...` in go/: every package passes. `go vet ./...` exits 0
  with an empty report, and `gofmt -l .` prints an empty list.
- `mvn -q test -Dtest=TickedTest,ParityTest,SlotTest`: TickedTest 6
  tests, ParityTest 53, SlotTest 4, 0 failures and 0 errors. ParityTest
  skips `everyTuneOfTheYmxsKitConvertsTheSameInBothTrees`: the copy has
  no YMXS checkout at ../YMXS.
- `mvn -q test` once, without DTX_WRITE: 31 classes, 508 tests, 0
  failures and 0 errors. 107 skip: the 106 cases of RigCallsTest, which
  run where DTX_WRITE names dtx-write, and the ParityTest case above.

## The sentences of the docs that change

- buffered.md, the ticks between the two calls: "On the kit, the rig's
  cases of a deferred start and the probes of ym/ticked, the tools' model
  counts the reads of the rig and answers otherwise at the same frames."
  becomes "On the kit, the rig's cases of a deferred start, and the probes
  and the rows of ym/ticked, the tools' model counts the reads of the rig
  and answers otherwise at the same frames."
- The headers of Ticked.java and ticked.go: the model "follows the timer
  of each source that plays once from its start, and from each row after
  it that changes the timer, to its halt", and the core's side adds "the
  rows that change its timer without a start (pass 3b)".
- tools.md 12.5 and the help texts of `-buffered` (ymxr-sndh.txt,
  ymxs-to-sndh.txt, ymxr-prg.txt, ymxs-to-prg.txt) define the warning by
  the reads the model answers otherwise, and remain true after the port:
  this patch leaves them as they are.
- The sentences of `$W/p3b/notes.md` on the core (buffered.md "The model
  follows the ticks as the plain player reads them...", BINARIES.md 2.12,
  tools.md `-ticked`) change with p3b.patch; this patch leaves them, as
  the tree's 68000 files are those of base.

## Left as it was

- A switch's following (mark 4) on the core with the deferred start: the
  model approximates the core's AO (the offset of the switch's first tick)
  by 0, as base does. The comparison of FHALT and FPH skips mark 4 and a
  halted mark 4 (`$14`); sel, mark and first match there.
- Decisions 2 and 3 of p3b's notes leave the gap to a square or a source
  of one row, and a deferred start after a row, unfollowed in the core,
  and the model as well: `gapStart` requires a source of one column, and
  a row clears the anchor of a deferred start. Decision 1, a near halt at
  a row, concerns G, which the tools' model leaves out, as the rig's
  `-ticked` does without `-near` (tools.md 12.5).

## Style

`python3 $W/stylecheck.py $W/t3b/base/STRUCK.md FILE`: 0 hits for
Ticked.java, ticked.go, TickedTest.java, ticked_test.go, buffered.md,
ym/ticked/README.md, rows.json and these notes. The methods of the rows
are `timerRow`, `controlRow` and `gapStart`, as the 68000 names (ETAKE,
ETAKEK, ETAKES) are struck verbs in prose.
