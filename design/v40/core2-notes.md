# 0.40.0, core2: copy from frame beside a switch (c4)

#473, 0.40.0, on $W/v40/core2, a copy of /Users/rapido/git/YMXR-473-r4
(branch buffered-plain-040, draft PR odipar/YMXR#476) with its target
and without .git and dist. While the work ran, r4 changed test_ymxr.py
and doc/tools.md (near_runs, case 5, 10:51); core2 has that change, and
core2.patch is against r4 with it.

The rig agent's probe c4 ($W/v40/tunes/a28/c4.ymxr, made by mkn.py)
fails under `-ticked -map` at frame 0:

    frame 0, effect 0: the frame code reads the select at $6598 of a
    record whose recuts or start the model has not resolved

## What plays and what costs

| change | what plays | the cost |
|---|---|---|
| TickModel: a read of the select in the frame of a lazy start (c4) | the same: a rule of the rig | none |
| TickModel: a switch the model leaves pending, $FE (c4p) | the same: a rule of the rig | none |
| the core: the aim of copy from frame leaves a record with a start pending (c4p) | changed: before it, c4p's ticks write R8 0 where the plain player writes 7 | 8 bytes in the 8 buffered cores with the deferred start and the lookup; 0 to 2 cycles on the advance's average |

## 1. What the core writes on c4

As the plain player. diag.py runs the rig in this process and, with
DROP=1, drops the reads the model flags so the run goes on: c4 under
`-ticked -map` and `-ticked -map -defer` plays 17,500 ticks, each frame
and each tick as the plain player.

## 2. Whose failure: the model's

The read at $6598 is ymxr_cread+$24 (play.S), `move.b FX_SELECT(a4),d5`
right after the test of MARK_RECUTS and the call of ymxr_bres. It comes
in frames 0, 12, 24 and so on: the frame of the start at row 0 of the
source of 24 rows, which plays once, so the model reads it later (#473,
decision 19). The head of frame 0 has FX_MARK MARK_RECUTS, FX_XN $FF
(XN_START), FX_FHALT $FFFF0001 and FX_FSTART $FFFF: the start's frame s
is (FX_FHALT | $FF000000) + FX_FSTART modulo 2^32, 0.

ymxr_bres resolves a start at the first read that sets a later frame. In
frame s it leaves the start unread (buffer.S, ymxr_bsts: `cmp.l d2,d0;
bgt.s .out`): the select there is the one the start wrote, the timer's at
the play call. The core's marks are right and the probe is a valid tune.
The model's check of an unresolved read lacks that case.

The rule, for the port to Ticked.java and ticked.go: a read of FX_SELECT
by the frame code outside ymxr_bfol to ymxr_brest, in a record whose
FX_MARK is MARK_RECUTS, is unresolved, except where the record's FX_XN is
$FF and the frame being prepared is s = ((FX_FHALT | $FF000000) +
FX_FSTART) modulo 2^32.

## 3. The fix: a rule of TickModel

test_ymxr.py, TickModel, the code of this rule:

- the class docstring: the last sentence adds the frame of the start;
- `__init__`: a closure `started(e)` before `access`, true where the
  model reads starts later (`self.lazy`), the record's FX_XN is $FF and s
  is the frame being prepared, `len(self.first) - 1`;
- `access`: a read in a record with the recuts mark is unresolved where
  `started(e)` is false.

c4 with the rule:

| run | before | the rule |
|---|---|---|
| `-ticked -map` | frame 0 fails (above) | 0 failing; 17,500 ticks as the plain player; 500 starts followed, 5,500 of their ticks, 1,000 reads of a select, 500 deferred starts, 500 starts read later |
| `-ticked -map -defer` | frame 0 fails | 0 failing |
| `-advance -map -defer` | frame 0 fails | 0 failing |

## 4. Copy from frame and ENEAR (decision 28, case 4)

A start of copy from frame at once sets ENEAR. Each path of a start ends
at `_rated` (effect.S), which runs ENEAR: `_one`, the sources' paths and
`_widen` (ymxr_widestart, aimed at ymxr_copywide, then ymxr_copystart for
copy from frame). The test's value is then $FF and the frame is case 1:
c4 at G 102, 506 and 2048, with `-map`, with and without `-defer`, ends
at frame 2 with `the switch's writes at play`, 46 ticks, 2 frames with a
test, 0 failing lines. Without `-map` the rig leaves c4 out: cuts are in
the core with the lookup.

A deferred start of copy from frame does not set ENEAR. `_defer` arms
(ymxr_arm) and goes to `_done`, past `_rated`, and leaves WS_NEARW as it
is. c4d (mkc.py) has that arming at row 2, the frame of the switch's
test. With the copy check reported (copydiag.py), each run plays 18,000
ticks as the plain player:

| run | frames with a test | tests acting | late routines of A | switches with the writes at play | play call of an acting frame |
|---|---|---|---|---|---|
| `-ticked -map`, with and without `-defer` | 0 | 0 | 0 | 0 | |
| `-near102 -map`, with and without `-defer` | 500 | 500 | 500 | 0 | 2,182 cycles |
| `-near506 -map`, with and without `-defer` | 500 | 500 | 500 | 0 | 2,182 cycles |
| `-near2048 -map`, with and without `-defer` | 500 | 500 | 500 | 0 | 2,182 cycles |

The rig's copy check fails c4d at frame 7 under `-ticked` and at frame 8
under `-near` (section 6).

Case 4 is a vector of copy from frame written in the frame of the same
effect's switch's test. Copy from frame writes a vector at two places,
and c4d is the nearest a probe comes to either:

- The aim (buffer.S, ymxr_bcxon) tests one effect a frame, effect 3 to
  0, from the frame after the last read of the records (ymxr_cread writes
  $8F to ymxr_xnew). The test of a switch comes from ymxr_mperf, whose
  copy of the armed start sets WS_CDIRTY with the lookup, so the frame of
  the test reads the records again, and its aim clears bit 7 of
  ymxr_xnew and returns.
- The restore at a row of an aimed effect (copy.S, CSOME). An effect is
  aimed and has a start pending only where the aim came while the start
  was pending: the row that arms restores the vector first. The aim
  requires each column of the record among the frame values, so the
  effect runs copy from frame. A start armed over copy from frame, a
  source of one row,
  switches at the next tick, and T is at most 51,200 MFP cycles, under 2
  L, so the switch comes in the frame of the arming or the next one. The
  aim comes 4 frames after the last row. With the change of section 5,
  the aim also leaves a record with a start pending.

nearaim.py counts it on the buffered machine: the frames where
ymxr_bnset marks a switch's test, and the effect ymxr_bcxon tests in
each frame. With the copy check left out, `-ticked -near2048 -map
-defer`:

| tune | frames with a switch's test | tests of the aim | aims | tests of the aim in a frame testing the same effect's switch |
|---|---|---|---|---|
| c4d | 501 | 2,500 | 500 | 0 |
| c4b | 501 | 2,000 | 500 | 0 |
| c4p | 0 | 2,502 | 0 | 0 |
| copy-from-frame (kit) | 0 | 1,501 | 0 | 0 |

The trace of c4d's first pass (TRACE=13), the frame of each call:

| frame | `-ticked` | `-near2048` |
|---|---|---|
| 0, 1 | rows, ymxr_cread; the aim clears bit 7 | the same |
| 2 | row 2 (the arming), ymxr_cread; the aim clears bit 7 | ymxr_mperf with the test, ymxr_cread; the aim clears bit 7 |
| 3 | ymxr_mperf, ymxr_cread; the aim clears bit 7 | the aim tests effect 3 |
| 4 | the aim tests effect 3 | ymxr_mperf, ymxr_cread; the aim clears bit 7 |
| 5 to 7 | effects 2, 1 and 0: Timer A aimed at frame 7 | effects 3, 2 and 1 |
| 8 | | effect 0: Timer A aimed |
| 12 | row 0, ymxr_cread, Timer A's vector restored | the same |

## 5. c4p: an aim over a start the model leaves pending

c4p (mkc.py): copy from frame on Timer A from row 0 at 200 x 200, a new
count at row 1 (200 x 100), which clears the anchor (FX_AOK, ANEW), and a
deferred start of a loop of 4 rows at row 2. Without the anchor the model
leaves the start pending: FX_PENDING $FE (buffer.S, ymxr_mpf). A tick
of frame 2 performs it.

Under `-ticked -map -defer`, test_ymxr.py with the rule of section 3:

1. TickModel.check fails at frame 2: `a switch, and in the next frame's
   head the model's pending byte FE and switch in frame 0`.
2. With that check left out (pendiag.py), the copy check fails at frame
   6: the plain player's Timer A is not aimed, the buffered core's is
   aimed at its handler of copy from frame.
3. With the copy check also reported (FREE=1): frame 6, a tick of effect
   0 writes R8 0, where the plain player writes 7.

The plain player's aim (copy.S, ymxr_cxon) leaves a record with
FX_PENDING set, under YMXR_DEFER: a start armed, whose hook the counted
handler's path reaches. ymxr_bcxon lacks that test. At frame 6 it aimed
Timer A's vector at its handler of copy from frame over the handler of
the loop the tick had installed, and the ticks after it copied the
frame's R8.

The change, buffer.S, ymxr_bcxon, at `.tone`, under YMXR_DEFER:

    tst.b   FX_PENDING(a1)          ; a start pending: its switch
    bne.w   .out                    ; to come, or $FE

The model clears FX_PENDING at the switch it predicts, so the test leaves
out an effect from its arming to its switch, and with $FE until a row
reads the record. The comment above ymxr_bcxon describes it.

TickModel.check requires each switch the ticks perform to be in the
model's frame: the next head's FX_PENDING 0 and FX_PF the next frame. The
model does not predict a switch it leaves at $FE, so the rule is: where
the next head's FX_PENDING is $FE, the check of the switch's frame is left
out. For the port: TickModel.check, a switch of effect e in frame f, the
head of frame f + 1 with FX_PENDING $FE.

c4p with both changes: `-ticked -map` and `-ticked -map -defer` play
13,500 ticks as the plain player, 0 failing; `-advance -map -defer` 0
failing.

### The cost

Bytes: the 32 buffered cores assembled before and after. The 8 with
YMXR_DEFER and YMXR_MAP grow by 8 bytes, `tst.b d16(a1)` and `bne.w`;
the other 24 keep their bytes, and YMXR_FIXED keeps its value in each.
YMXR_sndh-defer-map-buf.bin is 16,604 bytes larger than
YMXR_sndh-defer-map.bin, 16,596 before: doc/BINARIES.md 2.1 has the new
figure.

Cycles: `-map -split -j3` before and after on the kit, ym/test, z3, p9,
p10, q1 to q12, c4d and c4 (56 tunes, wrong-version left out). The mean
advance is 2,424 cycles on both. Four tunes differ, within the tolerance
of 10 to 100 cycles; the advance at most and the play call at most keep
their figures:

| tune | plain call on average | advance on average, before | after |
|---|---|---|---|
| sync-start-copies.ymxr | 7,300 | 6,695 | 6,696 |
| sync.ymxr | 4,248 | 4,486 | 4,488 |
| c4d.ymxr | 1,969 | 2,368 | 2,370 |
| c4.ymxr | 1,668 | 2,154 | 2,156 |

The split's verdict is the same before and after: 35 tunes within F +
25% of the plain call on average and F + 40% at most, 5 within the
tolerance past it, and 16 past the bound, the same 16.

## 6. c4d and c4b: an aim where the plain player reads the records again

The copy check fails c4d and c4b at frame 7 under `-ticked -map`, with
and without `-defer`: c4d before the change of section 5 and after it,
c4b after it. What plays is the same.

The plain player reads the effects' records again at each frame where
any record has FX_PENDING set (play.S, ymxr_cregs, `.if
YMXR_DEFER&(YMXR_BUFFERED=0)`), and keeps FX_PENDING after the tick that
performs the start, until a row of the effect reads the record. Each read
writes $8F to ymxr_xnew, so the plain player aims no effect from an
arming to the next row of its effect after the switch. The buffered core
reads the records again at a row and at the model's switch, and the
model clears FX_PENDING at the switch: its aim tests effects 3 to 0 in
the 4 frames after the switch.

- c4d: the switch to copy from frame at frame 2, the next row of Timer A
  at frame 12. The buffered core aims Timer A at ymxr_cx0_w1 from frame
  7; the plain player keeps the counted handler to frame 12. 2,500 calls
  differ under `-ticked`, 2,000 at each G.
- c4b (mkc.py): copy from frame on Timer A from row 0, and on Timer B the
  source of 24 rows from row 0 with a deferred start of the square at row
  1. The buffered core aims Timer A at frame 7, while the plain player
  reads the records again for Timer B's start.

Each plays as the plain player with the copy check reported
(copydiag.py), with `-map`, with and without `-defer`:

| tune | run | ticks | frames with a test | late routines | calls whose handlers differ |
|---|---|---|---|---|---|
| c4d | `-ticked` | 18,000 | 0 | 0 | 2,500 |
| c4d | `-near102`, `-near506`, `-near2048` | 18,000 | 500 | 500 of A | 2,000 |
| c4b | `-ticked` | 25,000 | 0 | 0 | 2,500 |
| c4b | `-near102`, `-near506`, `-near2048` | 25,000 | 500 | 500 of B | 3,000 |

Two fixes, each left to a decision:

1. The rig's copy check allows the aim of an effect where the plain
   player reads the records again because of a start pending on another
   effect, or on this effect after its switch. The rig agent owns the
   check (copy_differs and copy_state, outside TickModel).
2. The core aims as the plain player: ymxr_bcxon returns while any
   record has a start pending, and the model keeps, for each effect, a
   start a tick performed until the next row of the effect. A byte a
   record, set at the model's switch and cleared at the effect's row.

## Checks

On core2 with both rules of TickModel and the change to ymxr_bcxon:

- The quick gate: 0 cells failing, 638 s. Static: cores473 compares 131
  and finds 2 differing, as at each gate of this branch; bvar 0 failing;
  far 0 in 96 cores, the nearest 32,098; padfar 0 in 32 of 32; disp8 0
  of 160 out of range; the cut of the 32 buffered cores (r3/cutbuf.sh),
  32 cut, 0 failed.
- `-ticked -map` and `-ticked -map -defer` on the fix set, z1 to z4, p1
  to p14, q1 to q12 and n1 to n6: each 56 tunes, 0 left out, 497,750
  ticks, 0 failing lines, playing as the plain player; 22,750 starts
  followed, 261,750 ticks, 16,250 halts, 10,000 deferred starts, 7,500
  switches in the model's frame.
- The same two runs on the 17 probes of $W/v40/tunes/a28 and c4b, c4d
  and c4p: 0 failing lines but c4b and c4d, the copy check at frame 7
  (section 6).
- `mvn -q process-classes`: exit 0. `mvn -q test
  -Dtest='BinariesTest,LinkTest,ReachTest,BufferedDocTest'`: exit 0, 77
  tests, 0 failures (BinariesTest 51, BufferedDocTest 7, LinkTest 17,
  ReachTest 2), with BINARIES.md 2.1 at 16,604.
- `sh $W/r3/cutbuf.sh $W/v40/core2` after the build: 32 cut, 0 failed.
- The style check: 0 hits in buffer.S, doc/BINARIES.md, these notes,
  diag.py, copydiag.py, pendiag.py, nearaim.py and mkc.py. test_ymxr.py has 34 hits,
  r4's 34: 0 in the lines changed.

## The patch

$W/v40/core2.patch, `diff -ruN --exclude=target --exclude=.git
--exclude=dist r4/ core2/`, 31,222 lines, applies with `patch -p1` in r4:
68k/player/buffer.S, 68k/test/emu/test_ymxr.py (the two rules of
TickModel), doc/BINARIES.md, and go/binaries/data of the 8 buffered cores
with the deferred start and the lookup as the build and the cut wrote
them, the .bin files listed as differing and the .pieces files as text.

The edits of test_ymxr.py are in TickModel alone, for the merge with the
rig agent's copy:

1. the class docstring, its last sentence (section 3);
2. `__init__`: the closure `started(e)` and the condition of `access`
   (section 3);
3. `check`: the docstring's last sentence and the condition of the
   switch's frame, FX_PENDING $FE (section 5).

The probes and the tools, outside the tree: $W/v40/tunes/core2/c4b.ymxr,
c4d.ymxr and c4p.ymxr, made by $W/v40/tunes/probe/mkc.py; diag.py,
copydiag.py, pendiag.py and nearaim.py in $W/v40/tunes/probe, each run of
the rig in one process with a check reported or left out.

## 7. The copy check's window (core3)

On the coordinator's choice of fix 1 of section 6: the rig's copy check
passes an aim of the buffered core where the plain player aims later. On
core2 at f02d05e (r4 and core2 the same), test_ymxr.py alone. The aim
selects a handler that writes the same registers and frame values as the
counted handler; c4d and c4b write as the plain player in every run.

### The rule

copy_differs compares copy_state of the two machines after each play
call. Where they differ, an effect e that the buffered machine has aimed
and the plain machine has not passes where copy_later is true, and the
call counts in the run's line. Every other difference fails, as before:
other frame values, an effect the plain machine has aimed and the
buffered one has not, or two aims that differ.

copy_later, on a core with the deferred start (`ymxr_arm` in the plain
machine's symbols), reads the plain machine:

1. The window. One of:
   - e's record has FX_PENDING set and the vector of e's timer is at
     FX_ARMED: a tick performed the start, and e's next row has not come;
   - e's FX_PENDING is 0 and another record's is set: the plain player
     reads the records again in each such frame (play.S, ymxr_cregs);
   - e's bit of ymxr_xnew is set: the plain player read the records again
     at the window's end, and its test of e comes in a later frame.
   e's FX_PENDING set with the vector elsewhere, a start whose switch is
   to come, fails.
2. The aim ymxr_cxon makes of that state, its FX_PENDING test left out:
   e in WS_EFFECTS; e's timer running (the control register under the
   mask of ymxr_timers); the target under 25, and in a tune that syncs a
   voice 6 to 13 or 20 and over; the mapping 0 (FX_RUN, or FX_AMAP for a
   start a tick performed); a shape of 4 to 6; each column among the
   frame values; and each register's owner (ymxr_cown) e, none, or an
   effect the plain machine has not aimed. Where the tick performed the
   start, the target, shape and places are the mirror's, at ARMOFF.
3. The buffered machine's aim is that one: the entry 6 - shape, each
   slot's register and value, `RR00VV00`, the frame value of the
   column's register, and e + 1 in the buffered machine's ymxr_cown at
   each register.

The third part of the window is past what section 6 describes: where the
window ends at a row of another effect, the plain player's aim of e
comes up to 4 frames later, its bit of ymxr_xnew set in between. c4w
(mkc.py) is c4b with a new count of Timer B at row 9, a row that reads
B's record after the switch: without the third part it fails at frame 9.
laterdiag.py counts the passes by part, `-ticked -map`:

| tune | e's start performed | another record pending | e's bit of ymxr_xnew |
|---|---|---|---|
| c4d | 2,500 | 0 | 0 |
| c4b | 0 | 2,500 | 0 |
| c4w | 0 | 1,000 | 1,500 |

### c4p's fault

A scratch copy of core2 without the test of FX_PENDING in ymxr_bcxon
(/private/tmp/claude-504/s/030295990810/scratchpad/c2nofix), `-ticked -map -defer`:

    c4p.ymxr                                 the advance every 1 frames, frame 6: the frame values and the handlers of copy from frame ('00000000000000f8000000000000', [None, None, None, None]) against ('00000000000000f8000000000000', [(2, '08000000'), None, None, None])
    -ticked: c4p.ymxr

Frame 6 is in the window, Timer A's start performed (laterdiag.py: 1
call, failed): the mirror has the loop, whose places are its rows and
outside the frame values, so ymxr_cxon would leave Timer A as it is.

### The runs

On core2, `-map`, each with and without `-defer`:

| tunes | run | failing | ticks | calls passed by copy_later |
|---|---|---|---|---|
| c4b, c4d, c4w | `-ticked` | 0 | 68,000 | 7,500 |
| c4b, c4d, c4w | `-near102`, `-near506`, `-near2048` | 0 | 68,000 | 8,000 |

Alone under `-ticked -map`: c4d 2,500 calls, c4b 2,500, c4w 2,500, c4p
0. At each G: 1,500 frames with a test, 1,500 tests acting, 1,500 late
routines (A 500, B 1,000), 0 switches with the writes at play.

The 56 tunes of the end runs, `-ticked -map` and `-ticked -map -defer`:
each 0 left out, 497,750 ticks, 0 failing lines, 0 calls passed by
copy_later. The 19 probes of $W/v40/tunes/a28 (with u1 and u2, which the
rig agent added at 11:36) and c4b, c4d, c4p and c4w:

| run | failing | calls passed by copy_later |
|---|---|---|
| `-ticked -map` | u2 | 7,500 |
| `-ticked -map -defer` | u2 | 7,500 |
| `-advance -map -defer` | none | 7,500 |

u2 fails a tick's write at frame 3, before the copy check:

    u2.ymxr                                  the advance every 1 frames, frame 3, a tick of effect 0: ([(8, 10)], [(4294965775, 223)]) against ([(8, 15)], [(4294965775, 223)])

It is the rig agent's probe of the reads the model answers otherwise
than the timer (mkr.py: a start without the place's reset, which the
model does not follow, then a recut or a remap after its halt), outside
the copy check. It fails the same line on YMXR-473-r4 at f02d05e, run
from the worktree YMXR-473-aim before any edit there, so it predates
the edit. The other probes, a run of each after the gate, pass both
runs: 22 tunes, 0 left out, 274,494 ticks, 0 failing lines, 7,500 calls
passed by copy_later.

The quick gate on core2: 0 cells failing, 763 s. Static: 131 compared,
2 differing as at each gate of this branch; bvar 0 failing; far 0 in 96
cores, the nearest 32,098; the cut of the 32 buffered cores, 32 cut, 0
failed.

### The edit

test_ymxr.py, outside TickModel:

1. `copy_later`, new, before copy_differs: the window and the aim of
   ymxr_cxon (above).
2. `copy_differs`: a parameter `model`; a difference whose every effect
   is the same or aimed on the buffered machine alone where copy_later
   is true passes and adds 1 to the model's `copies_later`.
3. `copies_later`, new: the sum over a run's models.
4. The three callers (advance_tune, ticked_runs, near_runs) pass their
   model, and the three summaries print `N calls whose aim of copy from
   frame comes before the plain player's (copy_later)`.
5. `Parted`: the pickle of a model of another process has its
   `copies_later` next to Counts.NAMES, so the count survives `-j`.

tools.md: the rows of `-advance` and `-ticked` have no sentence on the
copy check, so the edit leaves them as they are.

The tools, outside the tree: $W/v40/tunes/probe/laterdiag.py (the passes
by part), and c4w in mkc.py.

### The patch

$W/v40/core3.patch, `diff -ruN --exclude=target --exclude=.git
--exclude=dist --exclude=__pycache__` of YMXR-473-r4 at f02d05e and
core2: test_ymxr.py alone, 193 lines; it applies with `patch -p1`
in r4.
