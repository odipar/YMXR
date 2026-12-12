# Goals 1 and 2 on z1 to z4

z2/base is c0bc70a (buffered-473-wip), z2/tree the same with the
changes below, and z2/z2.patch the change against base (`diff -ruN
--exclude=target base tree`: buffer.S and effect.S). The tools are
copies of z's pointed at z2: rig.sh, runs.sh, cmp.sh, prof/hot.sh
(TRACE accepts a list of frames), and tools/cores473.sh, bvar.sh,
reachall.sh, tails.sh, padall.sh and asm.sh. spot.sh NAME runs -map
-ticked on z1 to z4 and profiles them at 600 frames, into
logs/NAME-ticked.log and logs/NAME-hot.log. mkp.py builds the probes p1
to p14 into z2/tunes, and split11.sh runs -map -split on the eleven
tunes of ym/test.

## Results

-map -split at G 0, 3,000 frames (hot.py, logs/final-hot.log), cycles
over the plain call; c0bc70a's figures are z's (z/logs/hot-final.log).

| tune | measure | c0bc70a | now | bound |
|---|---|--:|--:|--:|
| z1 | at most | 1,506 | 1,550 | 1,973 |
| z1 | on average | 1,011 | 976 | 1,014 |
| z2 | at most | 2,836 | 2,900 | 3,047 |
| z2 | on average | 1,760 | 1,741 | 1,046 |
| z3 | at most | 2,080 | 2,146 | 2,500 |
| z3 | on average | 1,379 | 1,364 | 1,077 |
| z4 | at most | 4,544 | 1,764 | 1,935 |
| z4 | on average | 1,102 | 863 | 913 |

z4 is within its bound at most and on average, and so is z1. z2 and z3
are within at most and past on average, by 695 and 287 cycles (Open for
the user, 2). At most z1, z2 and z3 rise 44, 64 and 66 cycles with
changes 2 and 3 (logs/f0-hot.log, logs/bii-hot.log), less than decision
21's 100.

## What changed

1. Fix 0, as in relfix (relfix/notes.md, for 4e601f9): the resolve of a
   start's list (ymxr_bres) begins with J, the ticks to the halt, at the
   start's halt, R as ymxr_mone reads it: L - F + 1 under the start's
   cut FX_XR, and the source's R under cut 0. FX_CRUN is FX_XR first, so
   a list whose entries all come past the halt leaves the start's cut
   running. A following's list keeps J at -1. At c0bc70a probe p7 fails
   in frame 2 (logs/probe-base7.log): a start under cut (0, 3) at 100
   Hz, recut in frame 1, resolved to select 6 and a halt two frames
   late. With the fix z2 and z3 rise 10 and 5 cycles on average at 600
   frames (logs/base-hot.log, logs/f0-hot.log), the reads of R.
2. The move to cnt (ymxr_brecut, .fmove), a source of one column
   through the identity, appends the call of ymxr_pn, cnt's writer of a
   start under a cut, and its values out of the model (ymxr_bkmv): the
   values of ymxr_erow, F and L of the kept cut, the handler, the
   running register, the place at row F, the loop word and cell, the
   last row's place and the vector. Before, it appended ymxr_pwk's call
   through ymxr_bkind, ymxr_xcut, ymxr_bloop, ymxr_bfl and ymxr_ekput.
   z4's frame 1 at 24 frames costs 7,508 cycles with 1, 2 and 4 to 6,
   against 8,386 at c0bc70a (logs/tb-z4-frames.log, the copy z2/tb with
   base's effect.S; logs/base-z4-frames.log): 3,770 past at most, and
   ymxr_bkmv 536 cycles of it.
3. A start under cut 0 of a marked source of one column that plays
   once, through the identity, with WS_EARLY clear, starts in cnt from
   row 0 to row R - 1, as a start under a cut 1 to 127 does (effect.S,
   _xnow to _xcut; ymxr_bkcnt reads F as 0 and L as R - 1 under cut 0).
   Its recuts then join the list through ymxr_blcnt, so z4's recut in
   the row after the start leaves the start unread. z4 at 24 frames:
   frame 1 7,508 to 5,182 cycles, frame 0 5,068 to 5,522, the start's
   writer in cnt (logs/tree-z4-frames.log). A start through a mapping
   under cut 0 goes on to the general lookup kind (_look), as before.
4. BXROOM and ymxr_brecut's .cut test FX_CUT and FX_CRUN as one word
   (`tst.w`), 12 cycles less a test. An assembly check requires the two
   bytes to make one even word.
5. ymxr_bxsel computes the class of a joined recut in the pass of
   BXROOM's tests (BXJOIN), where it read FX_PENDING, FX_RUN and
   FX_SHAPE again after the join. With 4, a join costs 35 cycles less in
   z1, 26 in z3, 33 in z4 and 20 in z2 (logs/bii-hot.log,
   logs/trims2-hot.log, cycles of ymxr_bxsel an entry).
6. The resolve's loop reads F' and L' of each entry left in out of the
   cut index, loaded into a1 before the loop and again after ymxr_mfq,
   where it called ymxr_xrows; under cut 0 it reads FX_ROWS. In z2 the
   calls of ymxr_xrows fall from 700 to 450 in 600 frames, and the
   resolve costs about 160 cycles less.

Changes 4 to 6 lower each tune's average by 25 to 38 cycles (600
frames), less than decision 21's 100. They are kept since each saves
cycles and the rig finds every write as the plain player's.

Built, measured and removed: the move to cnt with a testing entry
(ymxr_pnt, ymxr_bxmove and the path .hmove of ymxr_bxsel), so the move
of a start the model has not read joins the list. With 2 and without 3
z4 is 2,964 cycles past at most, frame 1 (logs/c-z4-frames.log). With
3 no recut of z1 to z4 reaches it, and spot runs with and without it
match (logs/ii-hot.log, logs/bii-hot.log). alt/fix0-b-c-ii.patch is
the tree with 1, 2, 3 and it.

Not built:

- The class of the join before. The class adds 4 to 38 cycles a join
  to BXROOM's tests (4 through a mapping, 24 for shape 4 and 38 for
  shape 7), the most a kept class saves; z1 joins 3,250 recuts in 3,000
  frames. Keeping the class needs the proof that no event between two
  joins writes FX_SHAPE, FX_RUN or FX_BLOOK without a resolve.
- A direct path for .within as ymxr_blcnt is for cnt. It would leave
  out BTEST's tests and the calls of ymxr_btest and ymxr_btlen. In z2
  the two calls cost 66 and 72 cycles, 1,000 of each in 3,000 frames,
  46 cycles a frame, so the path saves about 60 cycles a frame at most,
  less than decision 21's 100.

## Why each is exact

- 1: the plain frame leaves out a recut whose play call finds the timer
  stopped, and the start's halt is the first stop of a start's list.
  Under cut 0 the source is of a counted kind (BXROOM), whose R
  ymxr_mone reads without the marker's scan: DT_ROWS for shape 0 and
  FX_ROWS otherwise. A following's first entry is on a counting timer
  (ymxr_bfol).
- 2: ymxr_pn is a writer ymxr_bkcnt appends for a start of cnt under a
  cut, and reads the running row at play (ymxr_prow) and places it
  under F to L (ymxr_pcut), as ymxr_pwk does for kind 11, cnt. The
  record after the move is as before: cnt in bank 0, or in the running
  bank where a start is pending, shape 4 or 7, FX_ROWS R, FX_LOK and
  FX_BLOOK clear.
- 3: under cut 0 the rows are 0 to R - 1 (SPEC.md 1.11.4), and the
  player tests the marker in every row it writes (3.2.2). With WS_EARLY
  clear, the source's first marked row is its last, so cnt's end at L
  + 1 is the marker's end. The plain player's handler and cnt write the
  same values at the same ticks; the handler differs (Open for the
  user, 1).
- 4: FX_CUT is byte 98 and FX_CRUN 99; the word is 0 exactly where both
  bytes are, the condition of the `or.b` it replaces.
- 5: BXJOIN branches to the resolve on the records BXROOM sends there,
  and sets the class as .joined did: 7 through a mapping, where a
  deferred start is pending, and for a shape other than 4 and 7; -1
  otherwise. _xunset reads the class as a byte, and the join path keeps
  it in d0's high word across XDAY and XNIB (`move.w` for the entry's
  index, which `moveq` would sign-extend into it).
- 6: the loop reads the two longs ymxr_xrows reads, at 8 n - 6 and 8 n
  - 2 of the cut index, n the cut read with `moveq #0` and `move.b`;
  ymxr_mfq writes a1, and ymxr_mtimes leaves it as it is.

The rig's correctness runs are the evidence: every frame, tick and
register block plays as the plain player (Checks).

## Checks

- The correctness runs (runs.sh, logs in z2/logs/final, 59 minutes)
  against z's (cmp.sh, z/logs/final): map-ticked, map-ticked-abs,
  map-advance, map-advance-abs, fix-ticked, fixmap-near2048,
  fix-near2048, fixmap-nearj2048, fixmap-neara2048 and fixmap-advance
  end in the same summary line. z-map-ticked plays every frame, tick
  and register block as the plain player, with 0 reads of a select of
  another state than the timer's; two counts of the model differ, as
  z4's starts in cnt stay unread through their recuts (change 3).
  Selects of a resolve: 2,000 to 1,500. Starts that end unread: 3,488
  to 3,986.
- The probes p1 to p14, -map -ticked, PCREL (logs/probe-trims2.log,
  logs/probe-1314.log) and -abs (logs/probe-abs.log): each frame, tick
  and register block plays as the plain player. p13 moves a source to
  cnt while a deferred start is pending (ymxr_bxrecut, ymxr_bkmv and
  ymxr_bkbank, logs/hot-1314.log), and p14 recuts a source after a
  deferred start under cut 0. p1 to p3 and p5 to p7 warn of 250 reads
  of a select of another state than the timer's, and p9 and p10 have
  rows left to pass 3b, as at c0bc70a (logs/probe-base.log,
  probe-base56.log, probe-base812.log), where p7 fails in frame 2
  (probe-base7.log).
- -map -split of the eleven tunes of ym/test: the same figures, line
  for line, at c0bc70a and now; the 11 are within
  (logs/base-split11.log, logs/tree-split11.log).
- -map -split of the kit (logs/base-splitkit.log,
  logs/tree-splitkit.log): 28 within, 1 left out (wrong-version), as at
  c0bc70a. cut and cuts differ: cut's advance 2,201 to 2,193 cycles on
  average and 3,082 to 3,104 at most, cuts' 3,765 to 3,780 on average;
  the other 26 have the same figures. -map -split -abs of the two songs
  of ym/rhyme: the same figures, both within
  (logs/base-splitsongs.log, logs/tree-splitsongs.log).
- cores473: 131 compared, 0 differing (logs/cores473.log).
- bvar: every buffered variant assembles (logs/bvar.log). The -map
  cores are 248 to 264 bytes larger than at c0bc70a, and the others are
  as they were (logs/bvar-base.log).
- reachall: no reference past 32,760 bytes (logs/reachall.log, empty).
- tails: mapdefabs buf ref-to-handlers 4,978, plain 4,974, as at
  c0bc70a (logs/tails.log, logs/tails-base.log).
- padall: padfar 0 in the 32 cores (logs/pad-final.log). The nearest is
  ymxr_banchor's call of ymxr_xrows in buf-defer-map-perf-cb, 31,964
  bytes from its target, against 31,700 at c0bc70a (logs/pad-base.log):
  291 bytes to the limit of 32,255.
- The patch adds no `divu` or `divs`.
- style: 0 hits on buffer.S, effect.S and this file.

## Open for the user

1. Change 3 changes the handler of a start. Under cut 0 a marked source
   of one column that plays once, through the identity and with
   WS_EARLY clear, starts in cnt, where the plain frame starts it in the
   handler of one column. The chip and the MFP get the plain frame's
   writes (Checks), but the frame's vector and handler differ from the
   plain frame's, and the design ("What the frame writes") lists a
   vector and a handler's code among the writes the frame has of the
   plain frame. The plain cores are as they were (cores473). The cost:
   z4's frame 0 rises 454 cycles, the start's writer in cnt; z1 to z3
   rise 44 to 66 cycles at most with changes 2 and 3; the eleven tunes,
   the kit and the two songs stay within, with the same figures but for
   cut and cuts (Checks). The choices:
   - change 3, built: z4 within its bound at most;
   - the move to cnt with a testing entry in its place
     (alt/fix0-b-c-ii.patch less change 3): the handler is the plain
     frame's, and z4 is 2,964 cycles past at most, frame 1 at 24 frames
     (logs/c-z4-frames.log);
   - neither: z4 3,770 past at most with change 2
     (logs/tb-z4-frames.log).
   Recommended: change 3, with the design's sentence on the handler
   amended for cnt under cut 0.
2. z2 and z3 on average. z2 remaps 1,000 times in 3,000 frames, and 750
   remaps resolve a list (ymxr_brest): 500 of them through the entries
   (ymxr_bstl, 2,702 cycles each), and with ymxr_bres's entry and
   ymxr_bresd the resolves cost about 560 cycles a frame of the 695
   past. Decision 18 lists a remap among the reads that resolve. z3
   joins 2,500 recuts, about 1,200 cycles each in the advance (_xunset,
   ymxr_bxsel, ymxr_blcnt, ymxr_bkc1 and ymxr_bkloop), starts 1,000
   sources in cnt (ymxr_bkcnt, 580 each) and resolves 250 lists, about
   210 cycles a frame. The trims left (Not built) save less than
   decision 21's 100. The choices: z2 and z3 past on average, as test
   tunes made for one event (decision 20); or a remap's read moved to
   play, as decision 19 moves the reads whose answer sets the frame's
   writes alone, a change of decision 18. Recommended: z2 and z3 past
   on average.
3. Changes 4 to 6 move each average by less than decision 21's 100. The
   choices: keep them, as here, or leave them out of the release; each
   is exact.
4. Change 1 alone for 4e601f9 is relfix/fix0.patch (relfix/notes.md).
