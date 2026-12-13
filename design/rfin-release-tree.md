# The release tree of 0.39.0 after pass 3b

The tree is ~/git/YMXR-473-r4, release-0.39.0 at ddf8122 with every
change uncommitted: pass 3b, its port to the tools and the fix of copy.S.
rpre/rerun.sh writes its logs into rpre/logs as TAG-NAME, TAG post for
this run; rfin/logs/post has copies of them, and rfin/logs the other
logs of this run. The figures below are in three columns: 0.38.0 (main
at ddf8122, rpre/performance.md.main), before pass 3b (the run of rpre
on this tree, rpre/performance.md.pre) and after it (this run).

## 1. Measure

`sh rpre/rerun.sh measure` (logs/post/post-runs.txt):

| Step | Exit | Time | Result |
|---|---|---|---|
| undefined.py | 0 | | 0 names the rig reads and does not define |
| binaries, `mvn -q process-classes` | 0 | 94 s | 32 buffered cores moved, 67 binaries kept their bytes |
| sizes.sh -w | 0 | | BINARIES.md 2.1: 5,020 and 16,910 bytes |
| split, `-split` on the kit and ym/test | 1 | 27 s | 29 within the bound; the exit is the move of preempt's most by more than 5% (4,304 to 4,866) |
| splitmap, `-map -split` | 0 | 62 s | 39 tunes, 2 within the tolerance |
| splitdm, `-defer -map -split` on seven kit tunes | 0 | 32 s | 5 within the bound, 2 within the tolerance |
| splitq4, `-split` at `-period4` | 1 | 11 s | 11 within the bound; the exit is the move of preempt's most |
| near, `-ticked -near2048` | 0 | 17 s | |
| nearmap, `-map -ticked -near2048` | 0 | 51 s | |
| slots, `-map -advance` | 0 | 22 s | the slot lines of rpre |

splitdocs.py wrote the rows of performance.md, prose.py the prose
figures, svgfig.py figure 2 of buffered.md. The play call, the call
without the ring and F (366 cycles) keep their values on every run; the
advance alone moved.

The cores pass 3b moved, against the build of rpre: 1,538 bytes in the
plain, abs and perf cores with and without callbacks, 1,512 with the
deferred start, 1,696 with the lookup, 1,626 with both. Against 0.38.0:
1,644, 2,148, 2,224 to 2,268 and 2,692 to 2,736.

## Figures that moved

The advance, cycles on average and at most, 0.38.0 / before / after:

| Tune | Average | At most |
|---|---|---|
| Big | 1,296 / 1,264 / 1,264 | 3,210 / 3,178 / 3,178 |
| Chambers | 1,374 / 1,342 / 1,342 | 4,018 / 3,986 / 3,986 |
| Circus | 1,350 / 1,318 / 1,318 | 1,984 / 1,952 / 1,952 |
| DBA 2 | 1,695 / 1,663 / 1,677 | 4,336 / 4,304 / 4,326 |
| DBA 5 | 1,792 / 1,760 / 1,775 | 3,996 / 3,964 / 4,012 |
| Digidrum preempt | 1,897 / 1,865 / 1,904 | 4,336 / 4,304 / 4,866 |
| Retrigger | 1,604 / 1,572 / 1,573 | 3,022 / 2,990 / 2,990 |
| Synergy Credits | 2,159 / 2,127 / 2,165 | 4,740 / 4,708 / 4,804 |
| Turrican 4-3 | 1,828 / 1,796 / 1,838 | 4,612 / 4,580 / 4,580 |
| Turrican 2 | 1,683 / 1,651 / 1,652 | 4,326 / 4,294 / 4,294 |
| capture | 1,489 / 1,457 / 1,457 | 3,874 / 3,842 / 3,842 |

The kit at `-defer -map`:

| Tune | Average | At most |
|---|---|---|
| deferred | 1,719 / 1,659 / 1,671 | 4,560 / 4,452 / 4,480 |
| mapped | 2,610 / 2,597 / 2,613 | 7,674 / 7,702 / 7,768 |
| cut | 2,248 / 2,248 / 2,258 | 3,482 / 3,492 / 3,434 |
| cuts | 3,760 / 3,716 / 3,847 | 5,642 / 5,540 / 5,596 |
| copy-from-frame | 4,084 / 3,994 / 4,037 | 6,118 / 6,032 / 6,076 |
| sync | 4,521 / 4,449 / 4,493 | 7,226 / 7,086 / 7,114 |
| sync-copies | 6,004 / 5,958 / 5,993 | 8,866 / 8,854 / 8,858 |

At a Q of 4:

| Tune | Average | At most |
|---|---|---|
| Synergy Credits | 1,868 / 1,836 / 1,874 | 8,156 / 8,124 / 8,194 |
| Digidrum preempt | 1,599 / 1,567 / 1,605 | 5,574 / 5,542 / 6,104 |
| DBA 2 | 1,509 / 1,477 / 1,491 | 8,342 / 8,310 / 8,332 |
| DBA 5 | 1,608 / 1,576 / 1,590 | 7,298 / 7,266 / 7,314 |
| Retrigger | 1,344 / 1,312 / 1,313 | as before |
| Turrican 4-3 | 1,496 / 1,464 / 1,506 | 11,434 / 11,402 / 11,402 |
| Turrican 2 | 1,472 / 1,440 / 1,442 | 6,200 / 6,168 / 6,248 |

The other tunes at a Q of 4 are 32 cycles under 0.38.0, as before pass
3b.

The prose figures, 0.38.0 / before / after:

| Figure | Value |
|---|---|
| the eleven's advance over the call without the ring, on average | 165 to 283 / 133 to 251 / 134 to 293 |
| the eleven's advance over it at most | 154 to 270 / 122 to 238 / 128 to 800 |
| the kit's advance over it on six tunes, on average | 268 to 733 / 201 to 643 / 245 to 686 |
| the kit's advance over it at most | 242 to 1,418 / 140 to 1,446 / 196 to 1,512 |
| sync-copies under it, on average | 529 / 575 / 540 |
| sync-copies under it at most | 426 / 438 / 434 |
| copy-from-frame past the bound on average | 73 / 15 / 59 |
| mapped past the bound at most, `-defer -map` | within / within / 50 |

The tolerance is 120 cycles on copy-from-frame and 287 on mapped.
prose.py wrote 58 for copy-from-frame from the rounded rows; the rig
measures 59 (BufferedDocTest reads it within 2), and the docs have 59.

`-map -split` on 39 tunes: four-timers is 130 cycles past the bound at
most (tolerance 217) and mapped 50 (tolerance 287). The advance is 25.4
cycles more on average over the 39 (2,477.2 to 2,502.6), 0 to 131 by
tune; at most it is up to 954 more (preempt 4,496 to 5,450, turrican
4,588 to 5,068, turrican-2 4,302 to 5,044). Plain `-split` on 29 tunes:
15 more on average, up to 562 more at most.

The deferred start at G 2,048, before / after pass 3b: one test that
acts 1,464 to 1,484 without the lookup, 1,476 to 1,496 with it (1,488
to 1,508 at most); two tests that act 2,782 to 2,822; either 2,129 to
2,159; the run of the switch 150 to 170 without the lookup, 162 to 182
with it (174 to 194 at most); the late routine 293 to 313 (320 to 340);
event-done 328 as before.

These keep their value: the ring 4 frames ahead (1,869 at G 0, 2,075 at
the G of the tools, 5,950 in 0.38.0), the slots, and the kit's
`-advance` run, which follows 768 rows without a start.

The probe tunes, `-map -split` (logs/probes-split.log, exit 1 as each
of the 15 is past the bound): the figures of the p3b tree. On the 14
tunes of ym/ticked the advance is 2,122.3 cycles on average against
1,355.4 before pass 3b.

## Edits of the docs

### Steps 1 and 2: the hand edits and the tolerance

- performance.md: "On `copy-from-frame` the two calls together are 59
  cycles past the bound on average ...; on `mapped` they are 50 cycles
  past it at most. Both are within the tolerance of `-split`: a tune
  within 100 cycles or 10% of the bound past it, the larger, counts as
  within it (tools.md 17.1)."
- buffered.md, the sentence of the bound: "`copy-from-frame` within the
  tolerance of 100 cycles or 10% of the bound, the larger: 59 cycles
  past it on average, and `mapped` 50 cycles past it at most".

### Step 3: the sentences of pass 3b

- buffered.md: "The model follows the timer of a source that plays once
  from its start and from each row after it that changes the timer: a
  row that sets the control column or a count, a stop, and a start
  whose row leaves the timer or the place as it is (SPEC.md 4.3, 1.8.4).
  On a few test tunes the frame code reads the select before the frame
  writes it, and the model answers that read otherwise."
- BINARIES.md 2.12: the next tick is "counted at L a frame from its
  start or from the last row that changed its timer".
- BINARIES.md, the row of `YMXR_FIXED` and 5.2: 3,612 to 5,960 bytes in
  a buffered core (3,612, 3,940, 4,872, 5,016, 5,768 and 5,960), read
  from the word at 20 of each core.
- tools.md 17.1, `-ticked`: "; the rig reads the next tick, the period
  and the main counter after each row that changes a followed timer
  against the timer's, and then its ticks and its halt".

### Step 4: RELEASES.md

The entry of 0.39.0, dated 2026-12-13, before 0.38.0's: decisions 28
and 29 with the twenty cases of a deferred start (1,496 cycles against
3,780) and the ring (2,075 bytes against 5,950); pass 3b with its rule,
its tests (22 cycles, about 80 where they follow a timer), the kit and
ym/test over 39 tunes (25 more on average, 0 to 131 by tune, 480 to 954
more at most on three tunes), four-timers 130 and mapped 50 within the
tolerance, the probe tunes (2,122 against 1,355) and the code (1,512 to
1,696 bytes, each record 4 to 12 bytes larger); the fix of the recut
list; decision 30; the figures.

Two corrections of the draft (r4/releases-039-draft.md):

- The recut list: 8 buffered cores have the lookup and the deferred
  start; the draft counted 24 assemblies of YMXR.S, the lean ones among
  them.
- The fields of the list in the record of 0.38.0 are at 168 and 176
  (zfix/logs/disp8-rel038.log); 172 and 175 are those of the work
  branch.

### Step 5: 68k-optimizations.md

The anchors that moved with the code, each to the label it named:
play.S L33 to L54 (YMXR_play), L71 to L92 (ymxr_regs), L214 to L224
(claims_4), L458 to L468 (ymxr_cregs); copy.S L485 to L495
(ymxr_cxon); play.S L16 to L39 (YMXR_advance); buffer.S L5367 to L6457
(ymxr_bring, already off its label on main); deferred.S L519 to L523.
The glossary and LINKER.md have no sentence that pass 3b makes false.

Each file edited by hand has 0 hits of stylecheck.py.

## Step 6: the doc tests

`mvn -q test -Dtest='BufferedDocTest,BinariesTest,GlossaryTest,HouseStyleTest,ConsistencyTest,SlotTest,TickedTest,LinkTest'`
(logs/doctests.log, 116 s): 140 tests, 1 error, in LinkTest. The three
`-split` read-backs pass.

## The reach of four cores: LinkTest and ReachTest

LinkTest.aLinkOfEveryBlockIsTheCore failed in the doc tests: "the word
field at 20632 is -62638 linked". The suite adds
ReachTest.everyDisplacementOfAWordReachesItsLabel, which reads 4
displacements past 32,767 bytes. Both come from pass 3b: its code in
the effects' frame code (1,512 to 1,696 bytes a core) moves the lookup
instances `ymxr_lk0` to `ymxr_lk3` and `ymxr_env0` past the reach of a
displacement in three cores with the monitor, the deferred start and
the lookup in. rmac assembles the operand with its low 16 bits and no
error, and the core then reaches an address 65,536 bytes below the
label: at a start through a transformation in the frame code, and in
init for `ymxr_env0`. Distances from the program counter, ReachTest's:

| Core | Operand | After pass 3b | Before pass 3b |
|---|---|---|---|
| `YMXR_sndh-perf-defer-map-buf.bin` | `lea ymxr_lk0(pc),a5`, effect 0's start through a transformation | 32,822 | 32,436 |
| `YMXR_sndh-perf-defer-map-cb-buf.bin` | `lea ymxr_env0(pc),a5`, init | 33,118 | 32,694 |
| `YMXR_sndh-perf-defer-map-cb-buf.bin` | `lea ymxr_lk0(pc),a5` | 33,094 | 32,708 |
| `YMXR_sndh-perf-abs-defer-map-cb-buf.bin` | `lea ymxr_lk0(pc),a5` | 33,046 | 32,660 |

A second fault fails the same link on `YMXR_sndh-defer-map-cb-buf.bin`
(and on the perf core with callbacks): the immediate of `add.w
#ymxr_pws-ymxr_pw,2(a2)` (sync.S, ymxr_syncenv, the writer of a synced
handler) is 32,950 (32,982). The add is modulo 65,536 and right at run
time, but the link reads the field as a signed word: "the word field at
34576 is -47750 linked" with no block.

The tools fail such a link where a tune leaves a block out: the Go
`ymxr-sndh` fails 48 times over the fix set and the kit, on `-buffered
-perf`, `-callbacks`, `-perf -callbacks` and `-perf -abs -callbacks`
(logs/tool-links.log; "the word field at 20632 is -54042 linked" on
mapped.ymxr). logs/linkfix-tree.log has the 4 failures of LinkTest on
the 8 cores with the deferred start and the lookup, assembled and cut
from the tree's sources.

The quick gate of r3 reports "reachall 0" from the exit of the `rm -rf`
at the end of reachall.sh, so that gate does not report a far
reference.

### The fix (68k, three places)

The form of init.S for `ymxr_cwide0` and `ymxr_lhalt0`: a displacement
to a label in reach and a word added to it.

- effect.S, EFFECT, `_look`: under
  `YMXR_BUFFERED&YMXR_DEFER&YMXR_MAP&YMXR_PERF`, `lea \tick(pc),a5` and
  `adda.w #\lk-\tick,a5` in place of `lea \lk(pc),a5`.
- init.S, piece envelope_1: under the same switches, `lea
  ymxr_tick0(pc),a5` and `adda.w #ymxr_env0-ymxr_tick0,a5`.
- sync.S, ymxr_syncenv: under `YMXR_DEFER&YMXR_MAP&YMXR_CALLBACKS`,
  `sub.w #ymxr_pw-ymxr_bbase,2(a2)` and `add.w
  #ymxr_pws-ymxr_bbase,2(a2)`, each immediate a signed word.

rfin/fix/reach.patch is the change, rfin/tools/reachfix.py writes it,
rfin/fix/orig has the three files before it. The comments have 0 hits
of stylecheck.py. 68k-optimizations.md: the anchor of "Sync at a start"
moves from sync.S L1541 to L1546 (ymxr_sfirst).

Cost: in the four perf cores 4 bytes and 12 cycles a start through a
transformation in the frame code, and 4 bytes of init; in the four
cores with callbacks one more instruction of 6 bytes where a start's
call is aimed at ymxr_pws. The build moves 6 cores and their tables:
perf-defer-map and perf-abs-defer-map by 20 bytes, perf-defer-map-cb
and perf-abs-defer-map-cb by 26, defer-map-cb and abs-defer-map-cb by
6. The other 26 buffered cores keep their bytes, the cores the rig
measures for the docs among them, and every figure above keeps its value.
RELEASES.md: each buffered core is now 1,644 to 2,762 bytes larger than
in 0.38.0 (2,736 before the fix).

After the fix (logs/margins-fix.log): every pc-relative reference of the
8 cores is in reach. The nearest: `ymxr_bbase` 32,696 bytes from the
start of the core in each, `ymxr_three0` 32,442 in perf-defer-map-cb;
`ymxr_pws-ymxr_pw` is 32,590 in defer-map-buf and 32,612 in
perf-defer-map-buf, which an `add.w` without callbacks still reads as
one word: 155 bytes of code more between the two and those cores fail
the link as defer-map-cb did.

### The checks of the fix

- LinkFix (rfin/linkcheck/src2, logs/linkfix.log and
  logs/linkfix-tree.log): the 8 cores with the deferred start and the
  lookup, assembled and cut from the sources, each linked with every
  block and with none. The tree's sources: 4 fail; the fixed sources: 0
  fail.
- far.sh and margins.sh (rfin/tools): 0 references past the reach in
  the 32 buffered cores after the fix.
- `mvn -q process-classes` (logs/fix-binaries.log, 94 s): the 6 cores
  above and their tables move, every other binary keeps its bytes.
- cutbuf.sh (logs/cutbuf-fix.log): 32 cut, 0 failed, 160 s.
- The Go `ymxr-sndh`, built again, on each tune of the fix set and the
  kit with each of the 8 switch sets of a buffered core
  (logs/tool-links-fix.log): 0 failures, 48 before the fix.
- The rig (logs/spots.txt): `-ticked -defer -map` on the 20 tunes of
  the fix set passes on each of the 6 cores; `-ticked -defer -map` on
  the 28 tunes of the kit passes on the plain core and on `-perf -cb`,
  `-perf -abs -cb` and `-cb`, each 8,218,026 ticks and 6,022 values
  as the plain player.
- The doc tests with LinkTest and ReachTest (logs/doctests-fix.log,
  148 s): 142 tests, 0 failures.

`-advance -defer -map` fails on counted.ymxr at frame 6 on each core,
the plain one among them, with a write of 0 to TCDCR where the player
without the ring writes 6. The same run fails the same way on p3b/base
(before pass 3b) and on rpre/main (0.38.0): the failure comes before
this release, and no check of the brief runs `-advance` with `-defer`.

## Step 7: the final checks

`sh rpre/rerun.sh check` before the fix (logs/check.out,
logs/post):

| Step | Exit | Time | Result |
|---|---|---|---|
| doctests | 0 | 116 s | |
| split, splitdm, splitq4 read-backs | 0 | 29, 31 and 11 s | each reads performance.md back |
| go test, vet, gofmt | 0 | 2 s | |
| `bin/suite -o` | 1 | 2,043 s | 508 tests: ReachTest 1 failure, LinkTest 1 error |

`sh rpre/rerun.sh check fix` after the fix (logs/check-fix.out,
logs/fix):

| Step | Exit | Time | Result |
|---|---|---|---|
| doctests | 0 | 109 s | |
| split, splitdm, splitq4 read-backs | 0 | 27, 32 and 10 s | 29 within the bound; 5 within it and copy-from-frame and mapped within the tolerance; 11 within it |
| go test, vet, gofmt | 0 | 2 s | |
| `bin/suite -o` | 0 | 2,014 s | 508 tests, 0 failures, 0 skipped |

Then `mvn -q test` with `DTX_WRITE`, `DTX_REPO` and `YMXS_REPO` set as
rpre/rig.sh and rerun.sh set them (logs/mvn-test.log): exit 0, 2,012 s,
508 tests, 0 failures, 0 errors, 0 skipped; RigCallsTest runs its 111
tests in 1,472 s.

## Step 8: the table cut

`sh r3/cutbuf.sh ~/git/YMXR-473-r4` (logs/cutbuf.log): 32 cut, 0
failed, 160 s.

After the fix (logs/cutbuf-fix.log): 32 cut, 0 failed, 160 s.

## Short report

Every step of the brief is done and every check passes on the tree.

- Measure: 32 buffered cores moved by pass 3b, 67 binaries kept their
  bytes. The advance alone moved: up to 954 cycles more at most on three
  tunes, 25 more on average over the 39 tunes of `-map -split`; the play
  call, the call without the ring and F (366) kept their values.
  four-timers is 130 cycles past the bound at most and mapped 50, both
  within the tolerance; copy-from-frame is 59 past on average (prose.py
  wrote 58; the docs have 59).
- The docs: the hand edits, the sentences of pass 3b (buffered.md,
  BINARIES.md 2.12, `YMXR_FIXED` 3,612 to 5,960, tools.md 17.1), the
  0.39.0 entry of RELEASES.md dated 2026-12-13, and the anchors of
  68k-optimizations.md. Two corrections of the draft: 8 cores, not 24,
  wrote the recut list out of place, and its fields in 0.38.0 are at
  168 and 176.
- One fault, from pass 3b: in three cores with the monitor, the
  deferred start and the lookup, `lea ymxr_lk0(pc)` and `lea
  ymxr_env0(pc)` are past the reach of a displacement (32,822 to 33,118
  bytes), which rmac assembles without an error; and the link reads the
  immediate `ymxr_pws-ymxr_pw` (32,950) of the cores with callbacks as
  a signed word. LinkTest and ReachTest failed, and the tools failed to
  link those cores for 48 tunes and switch sets. Fixed in 68k
  (effect.S, init.S, sync.S, rfin/fix/reach.patch) as init.S reaches
  `ymxr_cwide0`: 6 cores move by 6 to 26 bytes, the 26 other buffered
  cores keep their bytes, and every measured figure keeps its value.
- After the fix: `rerun.sh check` exit 0 (`bin/suite -o` 508 tests, 0
  failures, 0 skipped); `mvn -q test` with `DTX_WRITE` 508 tests, 0
  failures; cutbuf.sh 32 cut, 0 failed.
- Left: `ymxr_pws-ymxr_pw` is 32,590 and 32,612 bytes in the defer-map
  cores without callbacks, 155 bytes from the same fault. The quick gate
  of r3 reports the exit of `rm -rf` as reachall's. `-advance -defer
  -map` fails on counted.ymxr as on 0.38.0.
