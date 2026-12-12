# Decision 20 step 3: the cost of the test tunes of a single event

The tree s3/tree is b802d41 with the rig's near_flag rename and the
rig-speed patch (main's rsync); s3/base is its copy before any edit, and
s3/s3.patch is the change against it (buffer.S, deferred.S and
lookup_start.S). Edit scripts in s3/edits, in order e1 to e9; e1b and
the tails of e5 and e8 were applied by hand, as each says, and e9
revises e7 and e8. Static checks in s3/tools (copies of arm/tools
pointed at s3); the profiler s3/prof/hot.py (hot.sh), which records each
frame's advance, play and plain call and the cycles and entries of each
routine, and with SUM a run's totals of each routine.

## Results

-map -split at G 0, 300 frames (hot.py), over at most or on average, the
bound in brackets. The -abs figures of b802d41 are the rig's -split over
the whole tune (km/logs/split-map-abs.log).

| tune | build | b802d41 | now |
|---|---|--:|--:|
| deferred-starts-under-a-cut-...-recut-while-pending, at most | PCREL | 13,826 (5,287) | 5,084 (5,287) |
| the same, at most | -abs | | 5,024 (5,277) |
| the same, on average | PCREL | 1,679 (1,069) | 1,689 (1,069) |
| recuts-while-a-start-is-pending-the-hook-and-the-armed-place-move, at most | PCREL | 13,124 (4,660) | 4,590 (4,660) |
| the same, at most | -abs | 13,082 (4,656) | 4,538 (4,656) |
| the same, on average | PCREL | 1,533 (1,040) | 1,505 (1,040) |
| four-sources-through-256-entries-remapped-in-one-row, at most | PCREL | 4,162 (3,694) | 3,754 (3,694) |
| the same, at most | -abs | 4,066 (3,656) | 3,658 (3,656) |
| copy-from-frame-replaced-and-replacing-...-and-recut, on average | PCREL | 1,762 (1,599) | 1,805 (1,599) |
| the same, on average | -abs | 1,769 (1,589) | 1,835 (1,591) |
| copy-from-frame-through-transformations-...-mapped-source, at most | -abs | 4,768 (4,741) | 4,572 (4,741) |

At most, every tune of the list is within its bound or within decision
21's 100 cycles of it: four-sources 60 past under PCREL and 2 under
-abs. On average the two cut tunes and copy-from-frame-replaced stay
past (Other targets).

## The two cut tunes, frame 39

Both tunes arm two starts in row 2 (frame 38), and row 3 (frame 39)
recuts both running sources while the starts are pending. At b802d41,
frame 39 ran the model six times: the pass predicted both switches
(ymxr_mpf), and each recut while pending (ymxr_bxrecut) moved the anchor
under the old cut and predicted again under the new one, two ymxr_mpfs
each, about 3,300 to 3,550 cycles a recut. The model was about 9,950 of
the advance's 23,680.

## What changed

1. A recut while pending appends an entry and leaves the model to the
   next advance's pass: FX_PENDING $82, and E and RR of ymxr_mend under
   the cut before the recut as words in FX_PF. The pass makes the same
   sequence as the recut made at b802d41 (ymxr_mleft): the anchor moved
   to the recut's frame under the old cut (ymxr_mpfw, which reads E and
   RR through a5), row AR at row F of the new cut where that cut excludes
   it (ymxr_bxfix, which the recut's path in the frame calls as well),
   and the switch predicted under the new cut (ymxr_mpfs). A second recut
   of the record in the frame completes the first entry, then appends a
   second. Where E or RR is past a word, the recut moves the anchor and
   predicts in its frame, as at b802d41.
2. The pass after an arming (ymxr_mpf, which the pass calls only at
   FX_PENDING $80) leaves the switch to the next pass where L is a whole
   word and PD is past L + G. Under the near rule q is then 1 or more,
   since the rule lowers q by one only where D less q L is G or less.
   FX_PENDING is then $81, FX_PD is PD, the anchor stays, and d4 is 1,
   the next frame's pass. That pass predicts from FX_PD (ymxr_mpfl, from
   ymxr_mleft): C again from the anchor, then the anchor moved, q and the
   switch as ymxr_mpf. With the lookup, ymxr_mpf writes E and RR as words
   in FX_PF, which a recut later in the frame reads in place of
   ymxr_mend; where either is past a word, ymxr_mpfs computes the switch.
   A pass that predicts the switch pays 82 cycles more in ymxr_mpf (the
   test and the words) and 30 more in ymxr_mscan, the totals of
   copy-from-frame-replaced over 114 passes (logs/hot9.log against
   logs/sum-cff-base.log).
3. FX_AOK: a select written alone, a timer's reset and a count other than
   the record's written to the running timer clear it while a start is
   pending (effect.S, emits.S ANEW), so the frame after a pass or a recut
   can clear it before the replay. The replay sets it while it runs and
   restores it after, as it was when the pass or the recut read it; a
   recut that finds it clear makes the start unpredictable, $FE, as
   ymxr_mpfs makes it at b802d41.
4. Fewer cycles around both: bxrecut's common path falls through and
   keeps d4 and a5 as they came; ymxr_bxplace keeps the effect alone
   (bxrecut restores the other registers), 92 cycles a recut, and reads
   ymxr_bbase by lea; ymxr_brehw, ymxr_brehook's window past its save of
   d1 and a2; and bxrecut's tail reads ymxr_kindof once in place of
   ymxr_brun and ymxr_kindof.
5. four-sources (e6), each lookup start of a source through a table of
   256 entries: ymxr_lkind's two products of constants as shifts, under
   .if YMXR_BUFFERED with an .error where KD_SIZE or LOOK_KINDS changes,
   so the plain cores keep their bytes; ymxr_elkind's base offset by lea
   in place of pea, FX_BSEL written in the path of one column only, and
   the column loop's mulu skipped for column 0. About 100 cycles a
   start; frames 0 and 48 make four starts each.

e7 and e8 measured two other forms of item 2. e7 moved the anchor at the
pass and left only q's division (PD 2 L or more): frame 39 rose to 5,460
and 5,222, since its PD needs no division. e8 is item 2 with ymxr_mpf's
tests of $80 and the pass's test of $81 after it: 5,212 and 4,718.

Why the replay is exact: between the pass or the recut and the next pass,
the readers of the model's inputs are the record's cut fields (a recut
appends an entry, a start drops the pending start or makes the switch, a
remap leaves them as they are), FX_AOK (item 3), WS_EARLY (init only),
and the anchor (a replacing arming leaves it and FX_PENDING as they are,
deferred.S .kept). ymxr_mpfl's C, r L less AO, is the pass's C: the
anchor stays from that pass to this one, and r was a word there. WS_NEARS
is read by ymxr_mperf alone, at the pass of the switch, so its bit set
one pass later is in time. FX_PF of a record at $81 or $82 is E and RR,
and FX_PD at $81 is PD: bfol reads them under MARK_SWITCH, which a
pending record does not have, and the rig reads them where FX_PENDING is
0.

## Other targets

copy-from-frame-replaced, on average: the tune arms 114 starts in 300
frames, and the model costs about 4,100 cycles an arming at b802d41
(totals, logs/sum-cff-base.log): ymxr_arm 744, its tail from
ymxr_arm_wide 558, ymxr_mperf 729, ymxr_mpf 697, ymxr_mscan 482,
ymxr_mloop 360, ymxr_bhook 320 and ymxr_mend 202, about 1,555 a frame on
average against the bound's 1,599. Item 2 adds about 110 an arming
here, 43 on average (1,762 to 1,805), under decision 21's 100. Within
the bound needs a model of fewer cycles an arming, not a trim.

The fix tunes at G 512 (logs/hot-nine512.log, without -map; the remap
of a square needs -map and is left out there): the arming's frame 1,936
to 1,978 against 1,515 to 1,608, 354 to 457 past, and within at G 0.
ymxr_bnarm is 594 of it: about 260 to C, a divu of C - G modulo T about
140, and the tests. The E tick first costs more (ymxr_mend 162, a mulu,
and ymxr_mloop where the source repeats), and trims of the arming
(ymxr_arm's three calls of .vector at 78 cycles, its mulu by FX_SIZE)
reach about 150 to 200 of the 250 to 360 needed. Not built;
arm/notes.md Open 1 lists the answers.

z1 to z4 (logs/hot-z.log, 600 frames), at most: z1 7,906 against 1,973,
z4 4,896 against 1,935, z3 2,946 against 2,500, z2 within. z1's frame 5
resolves two lists of recuts, 2,854 cycles each from ymxr_bstl on: a
division or up to XD_STEPS steps an entry, ymxr_xrows an entry, and the
halt's division. On average all four are past (1,756, 1,784, 1,687 and
1,396 against 1,014, 1,046, 1,078 and 913). The list's resolve is stage
19's design; not changed here.

## Checks

After every edit: every buffered variant assembled (bvar), the plain
cores byte for byte (cores473, 131 compared), reachall without a far
reference, tails (mapdefabs buf ref-to-handlers 4,978, plain 4,974),
and 0 hits in buffer.S, deferred.S and lookup_start.S. -map -ticked spot
checks of the tunes each edit changes, as the plain player.

The final runs (runs.sh, logs/final; cmp.sh compares the summary lines):
the kit and the fix set -map -ticked, PCREL and -abs, and the fix set
-ticked and -map -ticked -near2048 have km/logs's summaries; the fix set
-ticked -near2048 and -map -ticked -nearj2048 and -neara2048 have
arm/logs's; z1 to z4 -map -ticked play as the plain player. The kit's
-map -advance, PCREL and -abs, and the fix set's -map -advance differ
from those logs in FRAME_MAX alone, 1,116 against 1,112 and 1,188
against 1,184: equates.S is the same in s3/base and s3/tree, and both
assemble FRAME_MAX to the same value, so the 4 bytes come from the
worktree between those runs and the copy.

## Open for the user

- The averages of the two cut tunes and of copy-from-frame-replaced
  stay past: the replay moves about 7,000 cycles to frame 40 rather than
  removing them, and the model costs about 4,100 cycles an arming.
  Decision 19's switch at a read or at play (build plan step 6) removes
  the model's passes from these frames: the recut window would choose
  its handler at play, and the rig's switch check would move to the
  resolve. It needs a second window and a rig change, so it is not built
  here.
- The fix tunes at G other than 0: as arm/notes.md Open 1. Recommended
  there and here: accept for this release, decision 20's third step.
