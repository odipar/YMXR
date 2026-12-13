# Rig and tools of 0.40.0 (#473): notes

The tree is `v40/rigtools`, a copy of `v40/base` (0.39.0, 508eeab), with
the files of section 4 copied from YMXR-473-r4 since. The patch is
`v40/rigtools.patch`, the diff of YMXR-473-r4 against rigtools (section
5).

## 1. The rig: `-advance` with `-defer`

### The fault

`advance_tune` plays the buffered core (`other`) and the core without the
ring (`one`) frame by frame and fires no tick. With `-defer`, `halted()`
ran after the buffered core's play call and before the plain core's, and
on the plain core alone:

- the installer `ymxr_inst%d` of a start the plain core has pending, where
  the model makes the switch in that frame (`FX_PF == at`), through the
  spare vector `$3FC`;
- the stop of a timer the model has stopped (`model.select(at, e) & 7 ==
  0`), in the control register.

The buffered core kept the timers as its frames left them. Where a frame
reads and writes a control register two timers share, the two cores then
write different bytes. On `counted.ymxr` frame 6 the model has stopped
Timer D (select 0 from the head of frame 4); the plain core's register
`$FA1D` has D's select cleared and the buffered core's keeps 6, so the
frame that writes Timer C writes 0 and 64 on the plain core and 6 and 70
on the buffered core:

    counted.ymxr frame 6: (0, [], [(FA1D, 0), (FA0D, 223), (FA23, 150), (FA1D, 64)])
                 against (0, [], [(FA1D, 6), (FA0D, 223), (FA23, 150), (FA1D, 70)])

`four-timers.ymxr` frame 100 is the same fault: `$FA1D` 0 on the plain
core and 7 on the buffered core.

### The change

`68k/test/emu/test_ymxr.py`, in `advance_tune`, `halted()` and a new
helper `install()` beside them, and the docstring of `advance_runs`:

- the buffered core's play call stops at `ymxr_bframe`, the frame code,
  past the advance a play call on the empty ring runs (`Machine.call`
  with `stops`, which had no caller before); `halted(at, True)` runs
  there and the call goes on (`Machine.go_on`). Where the call ends
  before the frame code (busy set, or an advance that returns 0),
  `halted(at, False)` runs after it, as before;
- `halted()` runs the installer of the switch in both cores: in the plain
  core through `interrupt` as before, and in the buffered core through
  `fire` inside the stopped play call, the installer's writes left out of
  the call's lists as `interrupt` leaves them out of the plain core's;
- the stop of a timer the model has stopped is written into the control
  register of both cores.

So both cores run what a tick runs, and their timers are as a tick
leaves them before each frame's code. The head of the frame the model
reads (`heads[at]`) is known at the stop, since the advance of the
empty ring has run.

The late routines `ymxr_late0` to `ymxr_late3` are not involved: the
buffered core runs them only with near events, G other than 0 in the
ring's header (#473, decision 1 and 28), and the rig accepts `-near` with
`-ticked` and `-split` alone, so `-advance` runs at G 0 and a tick on the
buffered core runs the hooked word and the installer, as on the plain
core.

### The runs

Each tune alone, three at a time (`s3/rig.sh` with `TREE`), over the kit
(29), the fix set `s4impl/fix`, z1 to z4 (`rap/tunes/z`) and the probes
(`z2/tunes`, `p3b/tunes`): 79 tunes.

| run | tree | tunes run | pass | fail |
|---|---|---|---|---|
| `-advance -defer` | base | 42 | 40 | counted (frame 6), four-timers (frame 100) |
| `-advance -defer` | rigtools | 42 | 42 | 0 |
| `-advance -defer -map` | base | 78 | 75 | counted (frame 6), four-timers (frame 100), p11 (frame 2) |
| `-advance -defer -map` | rigtools | 78 | 77 | p11 (frame 2) |

Without `-map` 37 tunes are left out: 36 need the lookup, and
`wrong-version` the binder rejects. With `-map` `wrong-version` is the one
left out.

On `counted.ymxr` the 16 runs of `-advance -defer` with and without
`-map`, `-abs`, `-perf` and `-cb` pass in rigtools: 370 starts followed,
the largest slot 228 bytes of 632. On the 79 tunes the two surveys ran on
the default switches (PC-relative, without `-perf` and `-cb`).

### Other failures

**p11 (`z2/tunes`) under `-advance -defer -map`, frame 2: the rig's
fault**, in base and in rigtools alike.

    p11.ymxr frame 2: (0, [], []) against (0, [], [(FA1F, 64), (FA19, 4)])

p11 plays the source `fall` once on Timer A: row 0 a deferred start at
the quick rate (50, 64), row 1 a recut to rows 2 to 14, row 2 the deferred
start again, row 3 a recut to cut 0, row 5 a stop. The start of frame 0
finds Timer A stopped and starts at once. The core's record lists it as a
start the model reads later (FX_MARK 2, decision 19); at frame 2 the
record has the recut's resolve (FX_XN 65, FX_FSTART 1), the source has
halted before frame 2's play call, and the buffered core starts the
deferred start of frame 2 at once: Timer A's data 64 and control 4. With
the ticks fired the plain player does the same: `-ticked -defer -map` on
p11 plays its 22,000 ticks as the plain player.

Under `-advance` the plain core's timer runs on, and halted() stops it
where `TickModel.select` reports select 0. Here it reports 4: the rig's
`TickModel.rows` does not follow a deferred start (`ctl & 0x88 == 0x88`
marks the effect `loose`), also where the start begins at once on a
stopped timer, so `start_halts` has no halt for it and `select(2, 0)` is
the head's FX_SELECT, 4. The plain core finds Timer A counting, arms the
start (FX_PENDING $FF) and leaves the MFP as it is. The fix is in
TickModel: follow a deferred start that begins at once as a start that
plays once, so `start_later` records its halt and the recut moves it
(`refollow`). TickModel is the other agent's, so this patch left it as it
was; the core agent's rule (a deferred start of a source that plays once,
on a stopped timer, followed as a start) is in test_ymxr.py of branch
buffered-plain-040, copied into this tree for the next task.

### The near sweep: `-ticked` with `-near`

Added by the coordinator: `-ticked -map` with `-near102`, `-near506` and
`-near2048`, with and without `-defer`, each tune alone on the same 79
tunes, in rigtools (the rig change above leaves `-ticked` as it was). A
tune whose effects set bit 4 plays on the cores with the deferred start
with and without `-defer`; `-defer` puts every tune on them.

| cell | tunes run | pass | frames with a test | tests whose event is to come | late routines | time |
|---|---|---|---|---|---|---|
| `-near102` | 78 | 78 | 0 | 0 | 0 | 812 s |
| `-near102 -defer` | 78 | 78 | 0 | 0 | 0 | 828 s |
| `-near506` | 78 | 78 | 0 | 0 | 0 | 1,028 s |
| `-near506 -defer` | 78 | 78 | 0 | 0 | 0 | 910 s |
| `-near2048` | 78 | 78 | 2,126 | 1,500 | 1,500 | 744 s |
| `-near2048 -defer` | 78 | 78 | 2,126 | 1,500 | 1,500 | 729 s |

`wrong-version` is left out of each (the binder rejects it). Each cell
plays 8,666,276 ticks. At G 102 and G 506, the G the tools write (#473,
decision 12), no frame of these tunes has a test. At G 2048 eight tunes
have frames with a test: six of the fix set, `deferred` and `q9`; four of
them perform events to come at play, 1,500 in all (A 1,000, D 500), each
with its late routine and its timeouts:

| tune | frames with a test | events to come | late routines A, D |
|---|---|---|---|
| a-pending-start-replaced-by-one-through-a-mapping | 250 | 500 | 250, 250 |
| a-remap-before-the-switch-a-retune-after-it-a-start-that-keeps-the-mapping | 250 | 250 | 250, 0 |
| a-square-after-a-fall | 250 | 250 | 250, 0 |
| remaps-between-the-identity-and-a-transformation-while-a-start-is-pending | 250 | 500 | 250, 250 |
| a-fall-after-a-loop, a-retune-before-the-switch | 250 each | 0 | 0 |
| deferred (kit) | 126 | 0 | 0 |
| q9 (p3b) | 500 | 0 | 0 |

No cell fails, so the sweep finds no frame where the buffered core with
a near event departs from the plain player on these tunes. The sweep ran
on the cores of `-ticked -map`, PC-relative, without `-perf` and `-cb`.

## 2. The warning of a program around an SNDH file

Step 2 is dropped from 0.40.0 by a change of priority (0.40.0 focuses on
the buffered core playing as the plain player). The work had started: its
files are left in rigtools as they were when the step stopped, and are
part of the patch. They are listed below as they are; the checks of
section 3 ran with them in the tree.

### What the file has

An SNDH file of `ymxr-sndh` has what the model of 12.5 reads, each
subtune in its bound tune (BINARIES.md 1.2, 2.5):

- the rate, at +6;
- the effects byte, at +8, and the marks of byte 10: the sync (bit 7),
  the sync lengths (bit 6) and the claim list (bit 5), the bits `SYNCS`,
  `LENGTHS` and `CLAIMS` of the model;
- the table, a DTX file at the field at 20 within the image the field at
  16 points to; the sources, through the index (at 24, 28 in version 10,
  32 in version 11), each offset from the bound tune's start, bit 31 the
  counted mark;
- in version 11 the cut index (field at 28): the first and the last row
  of each cut;
- the claim list after the index where byte 10 sets bit 5, with the
  claims the tool filled in for `-lazy` and `-restore` among them, in the
  layout of the claims block;
- the core's flags word: the ring (bit 7), the deferred start (bit 3) and
  the lookup (bit 4), the model's `mapped` and `defers`.

Three things the model has from a tune file are not in the file, and the
model does not need them:

- linked or carried: the file does not record it. The tool compares the
  file's core with the carried core of its flags word, byte for byte but
  the offsets a tool patches (fields 28 to 35, and 36 to 39 with the
  lookup in); equal is carried, else linked for the subtunes read back.
  A linked core that keeps every block is the carried core, and the model
  of each is the same;
- the evens mark of version 14 (bit 9 above the effects byte): the bound
  tune does not mark it, and the model does not read it;
- the transformations: the model does not read them. G is not read
  either: the model plays at G 0.

### The change

- Java: `Ticked.warnings(byte[] sndh, byte[] prg)`, `Ticked.tunes(byte[]
  sndh)` (each subtune read back out of its bound tune into a
  `TuneFile`), `Ticked.carried(sndh, core, flags)`; `Prg.main` prints the
  warnings of an SNDH input through the new overload. A bound tune outside
  the layout (an `IllegalArgumentException` or an index out of bounds)
  leaves the warning out.
- Go: `sndh.ProgramWarnings(file, prg)`, `sndh.TunesOf(file)`,
  `carriedAt`, and the call in `internal/cli/ymxrprg` where the input is
  an SNDH file. A read past the file's end is an error, and the warning
  is left out.

The lengths are those of the tune-file path (`lengths(rate, prg)`,
`frameLengths`): the VBL's where bit 1 of the stub's flags is set, the
field at 34 from Timer C on a stub of one rate, L0 on the mixed stub, and
both of the first two with `-pal`.

### A fixture where L0 and the program's L differ

None of the tunes named has one. The model was run at L0 and at the
VBL's L (49,100.24 MFP cycles) on each tune of the kit, `probes.json`,
`deferred-probes.json`, `deferred-starts.json` (each structure alone),
`rows.json`, z1 to z4, `z2/tunes`, `p3b/tunes` and `s4impl/fix`, and with
`ymxs-to-sndh -vbl`, `ymxs-to-prg -vbl`, `ymxr-sndh -vbl` and `ymxr-prg
-vbl`: each warns the same at both. The probes p1, p2, p3, p5, p6 and p7
warn at both, Timer A in frames 1 or 2, then one every 12. At 50, 60 and
200 Hz Timer C's frame from the stub is L0 exactly. The tests instead read
the warning of the SNDH file back against that of the tune files at the
program's L.

### The tests

- `TickedTest.aProgramAroundAnSndhFileReadsItsSubtunesBack`: each of the
  28 tunes of the kit (all but `wrong-version`), on the buffered core
  linked and carried, with no fill and with `-lazy`: the rate, the effects
  (the bits the bound tune marks), the table, the sources, the counted
  marks, the cuts and the claims read back equal those of the tune file
  as the tool binds it; the carried core reads as carried; and the
  warning of `Ticked.warnings(sndh, prg)` equals the tune-file path at the
  program's L, but `four-timers`, which claims Timer C at 60 Hz, where a
  program is an error.
- `TickedTest.aProgramAroundAnSndhFileWarnsAsAroundItsTunes`: the probes
  p1 to p10, linked and carried, with Timer C, `-vbl` and `-pal`: the core
  of the lookup read as linked or carried as built, 6 warnings, equal to
  the tune-file path; and the core without the ring has none.
- `ParityTest.theWarningOfTheTicksIsTheSameInBothTrees`: `ymxr-prg` around
  an SNDH file of the probes, linked (Timer C and `-vbl`) and carried
  (`-pal`), writes the six lines in both trees; around a file of the core
  without the ring, none.
- go/sndh `TestAProgramAroundAnSndhFileReadsItsSubtunesBack` and
  `TestAProgramAroundAnSndhFileWarnsAsAroundItsTunes`, the same as the
  two of TickedTest; `export_test.go` opens `carriedAt` to them.

### The doc sentences

tools.md 13.1, before:

> On tune files and multi files the warning of 12.5 is at the L the stub
> writes (BINARIES.md 4.11): [...] A program around an SNDH file has no
> warning: the tool that wrote the file warns at L0.

after:

> The warning of 12.5 is at the L the stub writes (BINARIES.md 4.11):
> [...]. On an SNDH file the tool reads each subtune back out of its bound
> tune (BINARIES.md 1.2, 2.5): the rate; the effects byte and the marks of
> byte 10; the table and each source at their offsets, a source counted
> where bit 31 of its entry is set; in version 11 the cuts; and the claim
> list, the claims the tool that wrote the file filled in among them. The
> core of the model is the core as carried that the flags word selects
> (12.1) where the file's core is that core byte for byte but the offsets
> a tool patches, the fields at 28 and 32 and with the lookup in the field
> at 36 (BINARIES.md 2.2), and the core linked for those subtunes
> otherwise. A bound tune outside the layout of BINARIES.md 1.2 leaves the
> warning out.

tools.md 17, the row of `-advance`, a sentence added:

> With `-defer`, before the code of the frame where the model of the ticks
> makes the switch of a start, the rig runs the installer of the start in
> each player through a spare vector, and stops in each player a timer the
> model has stopped, as the tick leaves the timers

The help text of `ymxr-prg` (go/help/ymxr-prg.txt): the warning moves
from `-buffered` to the description, for tune files and SNDH files alike:

> On a buffered core a warning names each subtune whose reads of a select
> the core's model of the ticks answers otherwise than the timer at the
> program's frame, and the frames: of the tunes it links, and of an SNDH
> file each subtune read back out of its bound tune.

The Javadoc of `Prg.main` and the comment of the Go `Main` add the same.

## 3. Checks

- go/ (with the files of section 2): `go test ./...` passes, and `go vet
  ./...` and `gofmt -l .` print no line.
- The Java build (`mvn -q process-classes`) compiles the files of section
  2. The Java tests were not run: step 2 was dropped before the end
  checks, so TickedTest, ParityTest and the classes that call Prg have
  not run with its tests, and `mvn -q test` did not run.
- stylecheck: 0 hits in each file written or changed but test_ymxr.py,
  which reports 34, the same 34 as base's and the branch's copies, all in
  names of other runs (`own`, `held`, `given`, `refused`, `hold`,
  `touched`); the lines of this work add none.
- The quick gate on rigtools after section 4 (logs in quick/logs/rigtools):
  0 cells failing in 612 s, the ten rig cells PASS. Static: bvar 0
  failing, far 0 in 96 cores, padfar 0 in 32 of 32, 32 cut and 0 failed;
  cores473.sh reports 131 compared and 2 differing or failing, and so
  does it on the branch's tree YMXR-473-r4, so the 2 come with the
  branch's player files and not with this work, which leaves 68k/player
  as the branch has it.

## 4. Decision 28: the open cases (brief-a28.md)

### The tree

From branch buffered-plain-040 (the tree YMXR-473-r4, draft PR #476),
copied over rigtools before this task: `68k/test/emu/test_ymxr.py` (the
`-advance` change of section 1 merged with the core agent's TickModel rule
for p11), `68k/player/buffer.S`, `effect.S`, `emits.S` and `sync.S`,
`target/classes/org/ymxr/68k`, and with them, so the tree's tests read
the cores it assembles, `doc/BINARIES.md` and `go/binaries/data`. The
files of the warning of section 2 stay as they were. rigtools then
differs from the branch in those files and in the sentence of section 1
in the `-advance` row of tools.md, which the branch does not have.

### The probes

`v40/tunes/a28/mkn.py` writes them into `v40/tunes/a28` (12 rows at
50 Hz, L 49,152 MFP cycles), and `run.sh` runs each at G 102, 506 and
2048, `-ticked -map` with and without `-defer`. The switch of each comes
96 MFP cycles past the play call of frame 2: Timer A plays a source of 24
rows that plays once at T 4,100 (prescaler 50, count 82), so it reads its
last row at 98,400, 2 L + 96, and a start of the square armed in frame 1
switches there. An event 96 cycles past the call is within each G.

- `s1`, the switch alone: at each G, 8 frames with a test in 48, each
  event to come, one run each, 8 late routines of Timer A; the run plays
  as the plain player.

#### Case 2: an arming whose tail is ymxr_ptailn, with a late routine

The arming of a probe in the frame of a switch's test (`c2a`, `c2b` and
`c2c`: a deferred start of Timer A at row 2 over the square the switch
starts, at T 2,400, 4,800 and 600) has the tail ymxr_ptail at each G: the
rig counts 0 armings whose tail tests the count. So does any tune.
ymxr_bnarm writes the tail ymxr_ptailn only where the running timer's T
less its prescaler P' is G or more, and where the tick that reads the
running source's last row comes within G of the play call. In the frame of
a switch's test the running source is the one the switch starts (an event
within G past the call counts as before it, buffer.S, ymxr_mnear), its
anchor at the switch's tick: tick 0 there, at most G past the call, and
tick 1, the first that reads a row, T past it, more than G + P' past the
call. So that arming's tail is ymxr_ptail, which keeps the late routine on
the vector (ymxr_parm writes it back), and the case does not occur. The
count test of ymxr_ptailn reads a running timer within G of a tick that
comes before the frame's play call, where no late routine is pending.

#### Case 3: a call that reaches the bound of 32 runs

The bound needs the event more than 32 periods past the call, a timer
whose period T is under G / 32: under 3.2 MFP cycles at G 102 and 15.8 at
G 506, the G the tools write. The shortest period of the MFP is 4 cycles
(prescaler 4, count 1), so at G 102 the case does not occur. At G 506 it
needs T of 4 to 12 MFP cycles (prescaler 4 and count 1 to 3, or prescaler
10 and count 1): 13 to 39 cycles of the 68000 at 8,021,247 Hz, under the
64 cycles of an interrupt's entry and `rte` alone (the rig's ENTRY), so
neither player serves such a timer, and the plain player loses its ticks
too. At G 2048, the rig's, T under 64 MFP cycles (208 cycles of the
68000) is in reach of a handler; no tune the tools write has that G. This
patch leaves the bound as it is, and a fix to the user: the act would
need to run past 32 ticks or make the event's writes itself, as the plain
player's handler would after a lost tick.

#### Case 1: a switch whose frame writes the timer after the test

`c1`, `s1` with a retune of Timer A at row 2 (count 150, prescaler 200),
reaches it at G 102, 506 and 2048, with and without `-defer`: the frame's
row sets ENEAR, the test's value is $FF, the act makes the installer's
writes at play, and the rig ends the run at frame 2 (`run ended: c1.ymxr:
frame 2, effect 0, the switch's writes at play`), so the rig compares the
frames before it alone.

What it departs by: the restart comes at the play call, Δ before the
switch's tick, Δ at most G (the test marks an event at most G past the
call), and each later tick of the timer comes Δ before the model's. By the
near rule the frames after it read the timer as the plain player's do,
which no run checks yet: an event the model puts more than G past a call
comes more than G - Δ past it, so after the call, and one within G past a
call has a test, which finds it done where the tick came first. A later
switch of this kind restarts the timer at its call again, at most G before
the model's tick, so the distance does not add up past G. On that reading
the case stays within what decision 28 allows, an event up to G early,
applied to the timer's phase. To check it, the rig would fire the plain
machine's switch at the call (Timers.fire_now, as for a halt) and move the
model's later ticks of the timer by Δ before it compares the frames after
it; this patch does not build that, and the run still ends there.

#### Case 4: a vector written in the frame of a switch's test

Two probes, and neither reaches the case:

- `c4s`, a stop of Timer A at row 2, the frame of the switch's test: the
  stop's write of the timer sets ENEAR, so the test's value is $FF and
  the frame is case 1 (the rig ends the run at frame 2, `the switch's
  writes at play`), at each G, with and without `-defer`. With the claims
  filled in, the restore of the vector comes with that stop.
- `c4`, a start of copy from frame (source 0, version 12) on Timer A at
  row 2: the rig fails at frame 0 under `-ticked` without `-near` too, in
  its model of the ticks (`frame 0, effect 0: the frame code reads the
  select at $6598 of a record whose recuts or start the model has not
  resolved`), so the frame of the test is not reached. That failure is
  of the rig's TickModel with this tune, outside the near test, and is
  left to the TickModel owner.

The notes of decision 28 name a claim's restore and copy from frame. A
restore comes at a stop, which sets ENEAR. A start of copy from frame is
the open one; this patch does not show whether its path sets ENEAR.

#### Case 5: Timer C and D's shared control register

`c5`: Timer C's switch 96 cycles past the call of frame 2 (the source of
24 rows at 50 x 82 on Timer C, the square armed at row 1), and a start of
Timer D at row 2, which writes D's bits of $FFFFFA1D. At each G, with and
without `-defer`, 8 tests act with 8 late routines of Timer C, and 10
frames write $FFFFFA1D with C's bits other than the plain machine's.

The rig compared those writes with C's bits left out (`shared_free`).
The change (near_runs, after the buffered call): the bits it leaves out,
those of a timer whose switch is to come, are compared with the register
before the call, so the frame keeps C's old select, and the late routine
writes C's new select at C's tick, where the rig already compares it with
the plain machine's installer, D's bits kept. What it allows: C's select
up to G late in $FFFFFA1D, from the call to C's tick, the time decision
28 allows the switch. `c5` passes with the change at each G, with and
without `-defer`. The core keeps the register as it is.

#### What changed, and what is left

- The core (68k/player): unchanged. No case showed a departure past what
  decision 28 allows on a tune the tools write; case 3 needs a period no
  68000 serves at the tools' G, and its fix is left to the user's
  decision. So the cores keep their bytes and cycles, and the checks of a
  changed player (`-map -split` before and after, BinariesTest, LinkTest,
  ReachTest, BufferedDocTest, cutbuf.sh) did not run.
- The rig: near_runs compares the bits of $FFFFFA1D of a timer whose
  switch is to come with the register before the call (case 5). Edits
  outside TickModel and outside advance_tune and halted().
- Left: the rig's check of case 1 past the switch (fire the plain
  switch at the call, the model's later ticks moved by Δ); a probe of
  case 4 through copy from frame, which needs the rig's model to play a
  start of copy from frame beside a deferred start; and step 3 of the
  brief, the reads of p1 to p3 and p5 to p7, not begun.

#### The documents

buffered.md, The ticks between the two calls: no sentence changes, since
the core is as the branch has it.

a28/notes.md, Open, as it then reads (a proposal; the file is outside
rigtools and this patch leaves it as it is):

- Case 1 (a switch whose frame writes the effect's timer or vector after
  the test, a stop among them, or tests its halt): reached by `c1` and
  `c4s` at G 102, 506 and 2048. The restart comes up to G early and the
  timer's later ticks move by as much, within G of the model's; the rig
  ends the run there and counts it, and does not yet check the frames
  after it.
- Case 2 (an arming whose tail is ymxr_ptailn while a late routine is
  pending): does not occur, since in the frame of a switch's test the
  running source's first tick that reads a row is more than G + P' past
  the call, and the tail is ymxr_ptail.
- Case 3 (the bound of 32 runs): needs T under G / 32, under 4 MFP cycles
  at G 102 and 15.8 at G 506, a timer no 68000 serves; left to the
  user's decision.
- Case 4 (a vector written without ENEAR in the frame of the test): a
  claim's restore comes at a stop, which sets ENEAR (case 1); copy from
  frame is still open, the rig failing on its probe in TickModel.
- Case 5 (shared $FFFFFA1D): the frame keeps the switching timer's old
  bits until the late routine writes them at its tick, up to G after the
  call; the rig compares all bits of the register.

## 5. The reads of p1 to p3 and p5 to p7 (brief-a28.md, step 3)

### Case 1 past the switch: dropped

At the user's word the work narrowed to what can change what the player
writes, and the check of case 1 past the switch stopped. Its edit of
near_runs is in `v40/case1-wip.patch`, a diff of the branch's
test_ymxr.py (YMXR-473-r4) against the edited one: a switch whose
installer's writes the call makes at play fires its ticks on the plain
machine at the call, as a halt's, the installer's writes with them, and
where the frame's writes do not start the timer again the model's later
ticks of the timer move by the switch's tick less the call (the model's
shift); the summary line reports the most cycles they move by. One run
was made before the stop: `c1` at G 2048 with `-defer` and `-map` plays
as the plain player, 8 switches with the writes at play, the timer's
later ticks up to 96 cycles before the model's. After a deferred start
the rig's TickModel pauses the effect's checks, so on the probes the
checks do not read the shift. rigtools' test_ymxr.py is the branch's
again.

### Which model answers the reads

The core's, in buffer.S. TickModel hooks each access of the frame code
to an effect's FX_SELECT, from ymxr_bmodeled to ymxr_bread, and compares
the first one of a frame with the rig's timer before the frame's play
call; the read itself is an instruction of the core. A debug run of
`-ticked -map`, with and without `-defer`, 48 frames, on each of the six
probes puts every read of another state at one instruction:

| tune | frame of the first read | select read | timer |
|---|---|---|---|
| p1 | 1 | 4 | stopped |
| p2 | 1 | 4 | stopped |
| p3 | 2 | 4 | stopped |
| p5 | 1 | 6 | stopped |
| p6 | 1 | 6 | stopped |
| p7 | 1 | 6 | stopped |

The instruction is `and.b FX_SELECT(a3),d0` at `.head` of ymxr_bxsel,
ymxr_bxsel + 236 ($1396), and ymxr_bxsel + 250 ($1EF6) in the core with
the deferred start; effect 0, in the frame named and every 12 frames
after it.

### Why it answers otherwise

Each probe starts a source of 16 rows that plays once, and its timer
halts before the frame of the recut after it: in p1 and p2 three rows at
T 3,200 MFP cycles (50, 64), 9,600 cycles to the halt; in p5 to p7 four
rows at T 10,000 (100, 100), 40,000; in p3 16 rows at T 3,200, 51,200,
which is in frame 1 at L 49,152. With the lookup the model reads a start
at the first read that sets later frames (decision 19): the start writes
the head (emits.S, EHEAD), FX_MARK MARK_RECUTS and FX_XN XN_START, and
FX_SELECT keeps the select of the start's row. A row without a start
that writes the select resolves the start first (effect.S, `_sel` and
ETAKEK), so up to the start's read FX_SELECT is the start's select. The
recut (effect.S, `_xunset`) calls ymxr_bxsel, whose `.head` reads that
select before the start's halt is known: the start's select is 4 or 6,
the timer halted.

The answer differs in this direction alone. A start whose select is 0
leaves the timer stopped, and the select of a start the model has not
read is the start's.

### Whether the answer reaches a write

It does not, in any tune. The read at `.head` selects a path, and each
path writes what the timer selects at the play call:

- Select 0: `.hres`, ymxr_bres first. The recut then reads the resolved
  select, which the rig compares with the timer at each resolve.
- Select other than 0: the recut joins the list, FX_XN XN_LIST + 1, and
  ymxr_bxsel returns in d0 the recut's class (JCLASS: 7, or -1 for cnt),
  in place of the select. ymxr_brecut's `.listed` sends the recut to
  ymxr_blcnt or `.within`, and each appends the call of the testing
  entry (ymxr_pnct, ymxr_pxkt; BTEST, FX_XN 2 or more). At play the
  testing entry's PTEST reads the timer's control register and, where
  the timer's bits are 0, returns past the writer's values: the stopped
  timer keeps its handler and its cut. The plain player's `_xunset`
  reads the same register and skips ymxr_recut where those bits are 0.
  Where the timer counts, the writer runs as the plain recut does.
- A row that resets the timer, bits 7 and 6 of the control byte, does
  not reach `.head`: ymxr_bxsel tests the reset first and resolves, and
  the select before the reset is the resolved one.

BXROOM sends a recut of cut 0 to cut 0 and a recut of a source of shape
below 4, whose writers have no testing entry, to `.hres`. A start the
model has not read has no deferred start pending (an arming resolves the
list first, deferred.S, ymxr_pend, and a start that is not deferred
drops a pending one), so JCLASS's test of FX_PENDING finds 0 from
`.head`.

Every other read of FX_SELECT by the frame code that tests whether the
timer counts resolves a record that lists recuts first (effect.S
`_remap` through ymxr_brest; sync.S, SBUSY and the sync's select;
play.S; buffer.S, the read at a sync's target; deferred.S, ymxr_pend),
or reads the select of a record whose FX_MARK is another mark (effect.S
`_xunset` and `_rmk`), which TickModel.before compares with the timer at
each head and fails on a difference. The comment of ymxr_bres defines
the design: a start that halts before the first recut's play call leaves
every recut out, and a recut's writer reads the timer at play.

Under `-near` the play call's tests can perform a halt up to G MFP
cycles early, before the testing entry reads the timer, as decision 28
allows.

### Probes

`v40/tunes/a28/mkr.py` writes r1 to r6, each a start of the source of 16
rows under the cut (0, 2) at T 3,200 (r3 the whole table at T 40,000),
then recuts and selects:

| probe | rows after the start | reads of another state | testing entries at play |
|---|---|---|---|
| r1 | recut (0, 15) at row 1; select (50, 64) at row 2; recut (1, 9) at row 3 | 4 | 16 of ymxr_pnct, each skipped |
| r2 | recuts at rows 1 and 2; select and a place reset at row 3; recut (2, 12) at row 4 | 4 | 16 of ymxr_pnct, each skipped |
| r3 | the whole table at T 40,000: recuts at rows 1, 2 and 5; select at row 3 | 0 | 16 of ymxr_pnct, each made |
| r4 | r1 through a mapping | 4 | 16 of ymxr_pxkt, each skipped |
| r5 | r1 with the select (200, 255) and a place reset at row 2 | 4 | 8 of ymxr_pnct, each skipped |
| r6 | r5 through a mapping | 4 | 8 of ymxr_pxkt, each skipped |

Each runs `-ticked -map -frames48`, with and without `-defer`, and plays
as the plain player. r1, r2 and r4 read at `.head` of ymxr_bxsel as p1
does, and r5 and r6 count the same 4 reads. In r1, r2 and r4 the select
starts the timer again from the place where it halted, and the recut
after it finds the timer stopped again: each testing entry is skipped.
In r5 and r6 the restarted timer counts at T 51,000 into the frame of
the recut (1, 9), which calls no testing entry; the plain player recuts
the counting timer in that frame, and the ticks after it match. p1 to p3
and p5 to p7 play as the plain player in the runs of the table above,
and in p1 the 16 testing entries at play are each skipped.

The counts of testing entries come from a debug hook outside the tree,
at the entry of ymxr_pnct and ymxr_pxkt, which reads the timer's bits
as PTEST reads them.

### The rule that answers them as the timer, and its cost

A read at `.head` would answer as the timer where the recut of a start
the model has not read resolves the start first: in ymxr_bxsel the
branches to `.other` and to `.raw` go to `.res`, and ymxr_bres reads the
start (ymxr_bsts; the recut's frame n is past the start's frame s). A
halt in frame n or before it then clears the select, the recut reads 0
and appends no code, as the plain player skips it; on a counting timer
the recut is the first entry of the start's following, its writer
without the testing entry. The tools' model of the reads (Ticked.java,
ticked.go) needs the same rule, so the warning drops for these six
probes.

Its cost, measured in `-ticked -map -frames48` runs of p1, p5 and p8:

| path | calls | cycles |
|---|---|---|
| the join at `.head` | 20 | 562 to 598, 569 on average |
| a start's read, ymxr_bsts to ymxr_bstq or ymxr_bste | 10 | 926 to 1,480, 1,037 on average |
| the later resolve of a start's list | 16 | 1,866 to 2,466 |

The advance of the recut's frame pays a start's read in place of the
join, about 470 cycles more on average; the later read then resolves a
followed list without the start's read, and a start that would end
unread is read at its first recut. The play call of a recut on a
counting timer saves the testing entry's PTEST. In bytes, ymxr_bxsel
loses `.other` to its end, the paths of a start the model has not read:
192 bytes, 198 in the core with the deferred start, `.head`'s join 150
and 156 of them. The rule is not built: whether a frame of the kit then
passes decision 2's bound needs `-map -split` before and after.

The reads at `.head` do not reach a write, so the tools could leave them
out of the warning instead, at no cost to the core: the warning would
then name a read only where its answer decides a write.

### The tree, the patch and the documents

`doc/tools.md` is the branch's, with the paragraph of 13.1 on the
warning of a program around an SNDH file put back (section 2), and
test_ymxr.py is the branch's: rigtools differs from YMXR-473-r4 in the
files of section 2 alone. This task changes no file of the tree: the
core, TickModel and near_runs are the branch's. `v40/rigtools.patch` is
`diff -ruN` of YMXR-473-r4 against rigtools, target, `.git`, dist and
`__pycache__` left out. The probes and mkr.py are in `v40/tunes/a28`.

The quick gate on rigtools after this section (`quick.sh rigtools 3`):
0 cells failing in 665 s, the ten rig cells PASS; static 131 compared and
2 differing or failing, the same 2 as on YMXR-473-r4, bvar 0, far 0 in 96
cores, padfar 0 in 32 of 32, disp8 0 of 160, and 32 cut, 0 failed.

buffered.md, The ticks between the two calls, as a proposal: after "and
the model answers that read otherwise." add "Each such read is a recut's
of a start the model has not read, and the recut's code reads the timer
at play, so the frame writes as the plain player's."

## 6. u2: a remap after the halt of a start the model does not follow

u1 and u2 come from `v40/tunes/a28/mkr.py`. Each starts the source of
16 rows under the cut (0, 2) at T 3,200 (50, 64) with the timer's reset
and without the place's reset, a control byte below $E0: a start the
model does not follow (emits.S, EMARK, FX_MARK 0). The source halts in
frame 0, after three ticks. u1 recuts it at row 1 (0, 15) and stops at
row 3. u2 starts it through the mapping V10, remaps it to the identity
at row 1, selects T 51,000 (200, 255) with the place's reset at row 2,
and stops at row 5.

### The runs

`-ticked -map`, with and without `-defer`, 3,000 frames:

| tree | u1 | u2 |
|---|---|---|
| `v40/base`, 0.39.0 | PASS | fails in frame 3 |
| `v40/rigtools`, the branch's player and rig | PASS | fails in frame 3 |

Each u2 run fails on the same line:

    frame 3, a tick of effect 0: ([(8, 10)], [(FFFFFA0F, 223)])
      against ([(8, 15)], [(FFFFFA0F, 223)])

The rig writes the player without the ring's writes first: the plain
player writes R8 10, the value 15 through V10, and the buffered core
writes 15, the value through the identity.

### Where it departs

The departure is the core's, in the remap of row 1 (effect.S, `_remap`,
the buffered branch). The record's FX_MARK is 0, so `.rsel` reads
FX_SELECT without a resolve, at ymxr_tick0_remap+18 ($3C9E on the
branch, $3CA4 on 0.39.0; $4D56 and $4D62 with `-defer`). The record
keeps the select the start wrote, 4, while Timer A halted in frame 0:
the model does not follow the start, so the halt leaves the record as
it is. With the select other than 0 and the running mapping 1 against
the new 0, the remap goes to ymxr_rmove (lookup_remap.S), which appends
the move from the lookup handler to the identity's to frame 1's code.
The play call of frame 1 makes it: Timer A's vector goes from ymxr_e_lc0_1
to ymxr_cnt0. The plain player reads the control register, 0, and keeps
the mapping alone: FX_MAP 0, FX_RUN 1, the vector at ymxr_e_lc0_1. Row 2
restarts the timer and resets the place of the running handler, so the
tick of frame 3 writes the first value through V10 on the plain player
and through the identity on the buffered core.

This read is the one the rig and the tools warn of in frame 1 (1 read of
another state in the run, value 4, the timer stopped). The read at `.head`
of ymxr_bxsel is not in the path: u2 has no recut, and the record does not
list recuts. The rig's model is not in it either: the failure compares the
writes of the two cores.

### Why u1 passes

u1's recut at row 1 reads the same stale select, 4, in `_xunset`
(FX_MARK 0, so without ymxr_bxsel), and the rig and the tools count it
as a read of another state: 500 of the 1,000 reads of the two runs, 250
of 500 in a run. The recut's code at play is the testing entry: in
`-ticked -map -frames48` the 8 entries at ymxr_pnct read Timer A
stopped and skip the writer's values, as the plain player's `_xunset`
leaves a stopped timer's cut, place and handler. The remap's writes
have no such test at play: the advance decides them from the record's
select.

### The fix

Open. Section 5 finds that the reads at `.head` and u1's recut do not
decide a write; u2's remap decides one. The remap of a record the model
does not follow sets FX_RUN and the handler at the advance, and later rows
read them there (ymxr_brun), so a test at play alone would leave the
record and the handler at play apart where it skips.

## 7. The reads of a select whose start the model does not follow

### The records

The model follows a source that plays once from a start with the
timer's and the place's reset, a control byte of $E0 or more (emits.S,
EMARK), and from a start below $E0 on a record it follows already, the
gap (ETAKES, ymxr_mtakes), where the source is of one column and not
counted. Every other start of a source that plays once leaves FX_MARK
0. Its halt then comes at play, and the record keeps the select the
start wrote until a row writes the select: the frame code reads a
select other than 0 of a stopped timer. The rig counts such starts as
"starts and rows change a timer the model does not follow": 0 in each
of the 85 tunes of the survey with `-defer` (the kit, the fix set, z1
to z4, p1 to p14, q1 to q12, r1 to r6), 500 in u1.

### The probes

`v40/tunes/a28/mka.py` writes the probes, each in the form of version
8, or of version 13 where a row sets the fields of two operations or a
voice's sync. Each starts a source of 16 rows at T 3,200 without the
place's reset (s13 with it, s15 at T 10,000), under the cut (0, 2),
which halts in frame 0, or under the whole table, which halts in frame
1; a later row reads the select, and a select with the place's reset at
T 51,000 after it plays the handler the plain player keeps:

| probe | the start | the rows after the halt |
|---|---|---|
| s1 | through V10 | remap to V5; select with the place's reset |
| s2 | through the identity | remap to V10; select with the place's reset |
| s3 | through V10 | remap to the identity in a select with both resets |
| s4 | through the identity | recut (5, 9) in a select with both resets |
| s5 | the whole table | recut (5, 9); select with the place's reset |
| s6 | under (0, 2) | recut (5, 9); select with the place's reset |
| s7 | the whole table through V10 | recut (5, 9); select with the place's reset |
| s8 | under (0, 2) | a deferred start of the source at T 51,000 |
| s9 | under (0, 2) | a start of copy from frame that keeps the select |
| s10 | on R0 | a sync of voice A at rows 2 and 4 |
| s11 | the whole table on syncToneA | a select at T 51,000 |
| s12 | after a source that loops, under (0, 2) | s2's remap and select |
| s13 | two columns on R2 and R3, both resets | s5's rows |
| s14 | two columns on R2 and R3 | s5's rows |
| s15 | through V10 at T 10,000 | recut (5, 15); remap to the identity; after the halt recut (5, 9) and a select with the place's reset |
| u1 | under (0, 2) | recut (0, 15) |
| u2 | through V10 | remap to the identity; select with the place's reset |

n8, n10 and n11 are s8, s10 and s11 without a cut, for the cores
without the lookup. Each runs `-ticked -map` with and without `-defer`
on rigtools, the n probes `-ticked` with and without `-defer`, 3,000
frames, through a debug script outside the tree that lists each read of
a select by the frame code, before the frame writes it, whose select and
the timer differ in whether the timer counts.

### The reads

The addresses are effect 0's in the core with the lookup, then with the
deferred start as well; the n probes' are of the cores without the
lookup.

| read | routine | decides a write | tested at play | probe | result |
|---|---|---|---|---|---|
| the recut's select, ymxr_e_one0_3+24 ($3B92, $4C28) | effect.S `_xunset`, then ymxr_brecut `.general`, ymxr_plk | the move to the counted lookup kind | no | s7 | fails in frame 4 |
| the same | ymxr_brecut `.fwide`, ymxr_pwk | the move to cwide | no | s14 | fails in frame 4 |
| the same | ymxr_brecut `.fmove`, ymxr_pn | the move to cnt | no | - | not reached (s15) |
| the same | ymxr_brecut, ymxr_bkc, ymxr_pnc | the recut in cnt | yes, ymxr_pnct | u1 | passes |
| the same | ymxr_brecut, ymxr_bkc, ymxr_pnc | the running cut at the advance, which a later place's reset reads | the recut's writes alone | s5, s6 | fail in frames 4 and 3 |
| the same | ymxr_brecut `.within`, ymxr_pxk | the recut in another counted kind | yes, ymxr_pxkt | - | not probed; its running cut as for cnt |
| the remap's select, ymxr_tick0_remap+18 ($3C9E, $4D56) | effect.S `_remap`, `_rpage` | the page byte | no | s1 | fails in frame 3 |
| the same | `_rslow`, ymxr_remap, ymxr_rmove | the move from the identity | no | s2 | fails in frame 3 |
| the same | `_rid`, ymxr_rmove | the move to the identity | no | u2 | fails in frame 3 |
| the same, after a source that loops | `_rslow`, ymxr_remap, ymxr_rmove | the move from the identity | no | s12 | fails in frame 5 |
| the select before the timer's reset, ymxr_tick0_rmk+16 ($3D38, $4DFA) | effect.S `_rmk`, then `_rreset` | the remap in the reset's row | no | s3 | fails in frame 2 |
| the same | `_rmk`, then `.xrun` and ymxr_pnc | the recut in the reset's row | the entry reads the timer after the reset | s4 | fails in frame 2 |
| the arming's select, ymxr_arm+48 ($70E2; $5B42 without the lookup) | deferred.S ymxr_arm | an arming in place of a start at the frame | no | s8, n8 | each fails at the deferred start's frame |
| the voices' select, ymxr_e_synced_7+50 ($5D4C, $77A6; +30 and +110 without the lookup) | sync.S SBUSY | the voices a sync writes | no | s10, n10 | each fails at the sync's frame |
| the sync's select, ymxr_ssel+60 ($680A, $830E; +48 without the lookup) | sync.S ymxr_ssel | the start of the target of a sync at a select | no | s11, n11 | each fails in frame 3 |
| the registers' select | play.S ymxr_cread | the registers copy from frame leaves to its ticks | - | s9 | passes |
| the aim's select | buffer.S ymxr_bcxon | the aim of copy from frame | - | s9 | passes |
| a start not read, ymxr_bxsel+236 ($1396, $1EF6) | buffer.S ymxr_bxsel `.head` | the join (section 5) | yes, the testing entries | s13 | passes |

`.fmove` runs where the identity runs a shape other than cnt's, or cnt
after `.general` (FX_BLOOK). s15 aims at it: its remap to the identity
moves to cnt (ymxr_rmove), so its recut runs through ymxr_bkc. The first
pass plays as the plain player, where the cut the plain player keeps,
(5, 15), and the recut's (5, 9) start at row 5. The second pass starts
at the place the first left, the remap's read in frame 14 is of the
halted timer, u2's read, and the run fails in frame 18.

Each failing run fails on the plain player's writes against the
buffered core's, with and without `-defer`. In s8 and n8 the plain
player writes the timer, `$FFFFFA1F` 255 and `$FFFFFA19` 7, and the
buffered core arms the start on the halted timer and writes neither. In
s10 and n10 the plain player syncs voice A and the buffered core leaves
the voice out of the sync; in s11 and n11 the plain player writes the
sync of the start and the buffered core leaves the registers as they
are.

ymxr_cread and ymxr_bcxon read the select of each effect, but their
answer sets a register's bit only for a handler whose columns are frame
values, copy from frame, and a start of copy from frame starts the
timer: in s9 the start keeps the select, the timer counts, and the
debug script lists no read of another state. A halted handler is a
source's, whose columns are not frame values. The read at `.head`
(s13; section 5) is of a start the model follows. The other reads of
the select are the model's, of records it follows (ymxr_mnew,
ymxr_mone, ymxr_mperf, ymxr_bres), the arming's of the select it wrote
(deferred.S, two), a mirror's FX_AMAP (cut.S), and the reads after a
resolve (ymxr_bxsel `.res`, ymxr_brest), where FX_MARK 0 follows the
start of a source that loops, whose row wrote the select. copy.S reads
the select through SBUSY alone.

### The state a later row reads

- The recut sets the running cut FX_CRUN at the advance in every class,
  and the classes that move set FX_SHAPE, FX_LOK, FX_BLOOK and the
  running handler (ymxr_brun): a later place's reset writes the place
  of that cut into that handler (s5, s6, s7, s14).
- The remap sets FX_RUN and, for a move, the handler and FX_LOK: a later
  remap compares FX_RUN, and a place's reset writes into that handler
  (s1, s2, u2, s12).
- The arming sets FX_PENDING, FX_ASEL, FX_ABANK and the hook: a later
  row of the effect settles or drops the pending start (ymxr_pend), and
  SBUSY and ymxr_cread read FX_ASEL.
- SBUSY and ymxr_ssel decide the frame's writes and the select ymxr_ssel
  writes into the record (`.start`).

### Option (a): the model follows these starts' halts

To follow a start below $E0 the model needs the place at the start's
frame where the row does not reset the place, and the timer's phase and
count where it does not reset the timer. The advance has them:

- for a record before its first start: the timer is stopped and the
  place is 0. Two tests leave the record unfollowed: the gap follows a
  start only where FX_MARK is not 0 (ETAKES), and ymxr_mat ends the
  following at another source's start, FX_FIRST other than FX_FROM.
  With the records at MARK_STOP at init, the place 0 in FX_FHALT and the
  init's count in FX_FPH, and ymxr_mat following another source's start
  on a stopped timer from the place and count in FX_FHALT and FX_FPH
  (a1), each probe above but s12 starts on such a record;
- for a source of two or three columns, or a counted one: as for one
  column, but the gap follows a source whose loop cell is 0 alone
  (ymxr_mtakes) (a2). s13, with both resets, is followed; s14, without
  the place's reset, is not.

The advance does not have them after a source that loops (s12), or
after the model stops following (65,536 frames, R past a word): the
place comes from ticks the model does not count. Following a source
that loops (a3) computes the place, the ticks from its anchor modulo
the loop, and its phase.

Cost, measured where the path exists and estimated where a build would
measure it:

- a1: about 30 to 50 bytes (an estimate): the marks at init and the
  test of a stopped timer before ymxr_mat's test of another source, about
  12 to 20 cycles at a row of pass 3b. Each such start then costs the
  gap, measured on q9 and q12 (`-ticked -map -frames300`): ymxr_mtakes
  592 to 3,040 cycles, 1,092 and 1,919 on average, in the start's frame,
  and ymxr_mnew 1,052 to 3,008, 1,634 and 2,099 on average, in the next
  pass. A row of pass 3b before a first start, which the model now
  leaves alone, costs the same once its record is followed.
- a2: about 100 to 200 bytes (an estimate), the gap's cycles and the
  rows of several columns (ymxr_mrows).
- a3: about 200 to 400 bytes (an estimate), an anchor at each start of a
  source that loops, and a division for the place at a start of the gap
  after it, outside the frame's loops.

TickModel: no change to its checks. These starts move from "starts and
rows change a timer the model does not follow" to "starts of the gap",
and their records leave the loose ones, so the rig checks their select
at each head. The tools' model: the record's mark at init (markStop),
the start of another source on a stopped timer, gapStart's condition
for a2, and the following of a source that loops for a3, in
Ticked.java and ticked.go alike; ParityTest and TickedTest change where
a tune has such starts, 0 of the 85 tunes.

Risk: a1 low to moderate, a path that exists, with three points to
verify: the count of a timer before its first start, for a start that
keeps the count (version 13 or later); the place of a start under a
cut, where the place a row left is outside the cut; and the corpus frames
with a row of pass 3b before a first start, which gain the gap's
cycles. a2 moderate: the gap's rows of several columns. a3 high: a new
following.

### Option (b): the decision moves to play

Each read above appends both answers behind a test of the timer at play
(PTEST): a stopped timer leaves the writes out, as the plain player
does, and a counting one makes them. The record at the advance then
keeps both outcomes, FX_RUN, FX_MAP, FX_CRUN and the handler of each,
until a start replaces the handler. In u2 the remap at row 1 appends
the move to the identity behind the test; row 2's place's reset reads
two candidate handlers, the lookup instance through V10 and cnt through
the identity, so it appends the place for each and a test at play of
the vector, which names the handler the move left. Every later reader
of the handler needs that form: a remap, a recut of each class, a
place's reset, SBUSY's target, ymxr_cread, ymxr_bcxon and an arming.

Cost, each an estimate: about 60 to 120 bytes of core code for each of
about ten readers, 600 to 1,200 bytes; at play about 42 cycles for
PTEST on a counting timer and 74 on a stopped one (its instructions),
and about 30 for a test of the vector; at the advance each such reader
appends both answers. TickModel: the select at the advance stays of
another state, so the rig keeps listing these reads, and its check of
the writes judges the change. The tools' model needs a rule for each
read tested at play, as for `.head` (section 5). Risk: high, ten
readers, an outcome that a second such read doubles, and the deferred
start's arming on a record of two outcomes.

### Recommendation

Option (a): the select at the advance then follows the halt, for every
reader of this section at once, and play is as it is. a1 covers each
probe but s12 and s14, a2 s14, at about 130 to 250 bytes for both (an
estimate) and the gap's cycles at such a start; a3 covers s12's class,
a start below $E0 after a source the model does not follow. The rig
counts 0 such starts in the 85 tunes, so a1 changes a frame of the
survey only where a row of pass 3b comes before a first start; decision
2's bound needs `-map -split` on the kit and the probes once built.
