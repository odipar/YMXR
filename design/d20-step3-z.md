# Decision 2's bound on the test tunes z1 to z4

The tree z/tree is buffered-473-wip (fce006b) with the reach fix of
YMXR-473 (ymxr_mend's cut path in ymxr_mcut, z/pad-move.diff); z/base
is the same before any edit of this pass, and z/z.patch is the change
against it (`diff -ruN --exclude=target base tree`: buffer.S, effect.S
and equates.S). The tools in z are copies of s3's pointed at z: rig.sh,
runs.sh and cmp.sh, prof/hot.sh, and tools/cores473.sh, bvar.sh,
reachall.sh, tails.sh and padall.sh. spot.sh runs -map -ticked on z1 to
z4 and profiles them at 600 frames; its logs are logs/e1 to logs/e4,
one for each change below.

## Results

-map -split at G 0, 3000 frames (hot.py), over at most or on average,
the bound in brackets.

| tune | measure | fce006b | now |
|---|---|--:|--:|
| z1 | at most | 7,906 (1,973) | 1,506 |
| z1 | on average | 1,756 (1,014) | 1,011 |
| z2 | at most | 2,836 (3,047) | 2,836 |
| z2 | on average | 1,784 (1,046) | 1,760 |
| z3 | at most | 2,946 (2,500) | 2,080 |
| z3 | on average | 1,686 (1,077) | 1,379 |
| z4 | at most | 4,896 (1,935) | 4,544 |
| z4 | on average | 1,395 (913) | 1,102 |

z1 is within its bound at most and on average, and z3 and z2 at most.
z2, z3 and z4 stay past on average, by 714, 302 and 189 cycles, and z4
by 2,609 at most (Open for the user). From change 3 to change 4 z2's
average rose 14 cycles at 600 frames (logs/e3-hot.log, e4-hot.log), the
class test on its joins under a mapping; at fce006b it was 1,784.

## What changed

1. A recut that joins the list appends its entry in ymxr_bxsel: its
   frame less s and its kept cut, and the count in FX_XN. ymxr_brecut
   reads MARK_RECUTS after the join and goes to the class's writer with
   the testing entry (.listed): cnt where the shape is 4 or 7 through
   the identity, and .within otherwise. ymxr_bfol leaves a list as it is
   (logs/e1). Before, each joined recut ran the class dispatch of
   ymxr_brecut and ymxr_bfol's append, about 250 cycles.
2. The list has seven entries in the same 16 bytes of the record
   (logs/e2): the first entry's frame less s in FX_XD, the last entry's
   in FX_XE, the frames from each entry to the next as a nibble in
   FX_XDD, three bytes, and the cuts in FX_XC, seven bytes. A recut or a
   select 16 frames or more past the last entry resolves the list first,
   as a full list does. The resolve writes each entry's frame less s
   into a word on the stack first, about 40 cycles an entry, and its loop
   reads them as before. At fce006b the list had four entries; z1's
   lists have up to seven a start, so row 5 resolved both lists, about
   2,850 cycles each.
3. cnt's writer with the testing entry, ymxr_blcnt: the call of ymxr_pnct
   and the test's values of the effect out of the table of ymxr_btest
   (ymxr_btests), then ymxr_bkc past BTEST (ymxr_bkc1). BTEST makes the
   same entry for a joined recut, since FX_XN is 2 or more after a join;
   ymxr_blcnt leaves out its tests and the call (logs/e3), about 110
   cycles a recut.
4. ymxr_bxsel returns -1 for a joined recut under cnt, without a
   deferred start pending, and _xunset (effect.S) calls ymxr_blcnt
   directly; every other recut reads 7 or the select, as before
   (logs/e4). The join skips the row's reset tests, the dispatch of
   ymxr_brecut and its tests, about 110 cycles.
5. ymxr_mone to ymxr_mtimes, 650 bytes of the model of a start that
   plays once, move ahead of the play's routines of the lookup. The
   nearest of buffer.S's calls of cut.S and copy.S across a piece's end
   is 31,700 bytes from its target, against 32,076 at fce006b (Checks).

Each is exact by construction:

- 1, 3 and 4 reach the writer and the entry that ymxr_brecut's dispatch
  reached for the same record. ymxr_bxsel's join requires BXROOM: the
  running cut or the recut's cut is not 0, the shape is 4 or more, and
  the lookup instance is clear where the shape is 4 or 7 through the
  identity. On those records the dispatch goes .fclass, .fone and .fcnt
  to ymxr_bkc for shapes 4 and 7 through the identity, and .fkind to
  .within for the rest; .cut's two tests for .none (FX_FIRST is the
  listed source's first row, and cut 0 to cut 0) and the tests for
  .fwhole and .fkeep (a square, below 0, and shape 1) fail on them.
  FX_XN is 1 or more on a list (ymxr_bfol writes 1, .head XN_LIST plus
  1, and only an append adds to it), so FX_XN is 2 or more after the
  join, and BTEST makes ymxr_pnct's entry. ymxr_bxsel returns -1 only
  with FX_PENDING clear, where ymxr_brecut's first test passes, and a
  row that resets the timer, the case of _xunset's tests of d2,
  resolves the list before a join.
- 2 keeps the frames the resolve reads: each nibble is the difference of
  two entries' frames less s, 0 to 15, and their sum from FX_XD is each
  entry's frame less s. A recut that does not fit resolves first, which
  the tree did already for a full list.
- 5 moves code that assembles to the same instructions, and the rig's
  range of the list's routines (ymxr_bfol to ymxr_brest) keeps its
  routines.

The rig's correctness runs are the evidence: every frame, tick and
register block plays as the plain player (Checks).

## Checks

- The correctness runs (runs.sh, logs in z/logs/final, 59 minutes)
  against step 3's (cmp.sh, s3/logs/final): map-ticked, map-ticked-abs,
  map-advance, map-advance-abs, fix-ticked, fixmap-near2048,
  fix-near2048, fixmap-nearj2048, fixmap-neara2048 and fixmap-advance
  end in the same summary line. z-map-ticked plays every frame, tick
  and register block as the plain player, with 0 reads of a select of
  another state than the timer's; four counts of the model differ, as
  the lists of seven entries resolve less often. Selects checked
  against the timers: 16,010 to 9,514. Selects of a resolve: 3,500 to
  2,000. Reads of a select by the frame code: 12,510 to 10,014. Starts
  that end unread: 2,492 to 3,488.
- cores473: 131 compared, 0 differing (logs/cores473.log).
- bvar: every buffered variant assembles (logs/bvar.log). The -defer-map
  cores are 274 bytes larger than at fce006b, the -map ones 264, and the
  others are as they were (logs/bvar-base.log).
- reachall: no reference past 32,760 bytes (logs/reachall.log, empty).
- tails: mapdefabs buf ref-to-handlers 4,978, plain 4,974, as at step 3
  (logs/tails.log).
- padall: padfar 0 in the 32 cores (logs/pad-final.log). The nearest is
  ymxr_banchor's call of ymxr_xrows in buf-defer-map-perf-cb, 31,700
  bytes from its target, against 32,076 at fce006b (logs/pad-base.log):
  555 bytes to the limit of 32,255.
- style: 0 hits on buffer.S, effect.S, equates.S and this file.

## Open for the user

1. z4 at most. Frame 1, and each pass's frame 13 after it, recuts A and
   C in the row after their starts. A's start is a start the model has
   not read (decision 19), and its source, of one column through the
   identity, moves to cnt at the recut (ymxr_brecut, .fmove), whose
   writer ymxr_pwk does not read the timer at play. ymxr_bxsel therefore
   resolves the start first (ymxr_bres, ymxr_bsts, ymxr_mone and the
   marker's test, about 1,300 cycles), then ymxr_bfol lists the recut and
   the class moves, about 1,750 cycles in the advance and 490 at play.
   The frame needs about 2,600 cycles less. The choices:
   - a writer of the move with a testing entry, ymxr_pwk reading the
     timer in the recut's window as ymxr_pnct does, so the move joins the
     list and the start stays unread: about 1,300 cycles less, not enough
     alone;
   - with it, a start of a source of one column through the identity
     under a cut in cnt from the start, so its recuts join as cnt's do:
     the start writes cnt's handler where the plain frame writes the
     handler of one column, and the frame's writes remain the plain
     frame's; this changes the class of a start, which the rig checks
     by its writes alone;
   - z4 past the bound at most: a source at the quick rate recut in
     each of the four rows after its start.
   Recommended: the first, measured on z4 and the eleven tunes, then the
   second only where a song needs it. Neither is built in this pass:
   the first alone leaves frame 1 about 1,300 cycles past.
2. On average z2, z3 and z4 stay past. A joined recut now costs about
   1,375 cycles against the plain recut's 1,120: _xunset 180,
   ymxr_bxsel 480 (600 where it lists an unread start), ymxr_blcnt,
   ymxr_bkc1 and ymxr_bkloop 500, and ymxr_pnct with ymxr_pnc1 215 at
   play, near the bound's 1.25 times the plain cost. z3 adds a stop, a
   retune and two starts a pass that resolve the lists, about 2,000
   cycles each, and the starts' writers (ymxr_bkcnt, 570); z2 recuts
   through a mapping (.within, 730) and each remap resolves (ymxr_bstl,
   2,560). Trims that keep decisions 18 and 19, not built: CUT and CRUN
   in one word test in BXROOM (12 cycles a join); the class of the
   join before kept for the list (about 65), which needs the proof that
   no event between two joins writes FX_SHAPE, FX_RUN or FX_BLOOK
   without a resolve; a direct path for .within as ymxr_blcnt is for cnt
   (about 100 a join of z2); and a cheaper resolve.
3. The list of seven entries (change 2) is a format of decision 18's
   record, which the decision leaves to the implementation. It adds a
   reason to resolve early: a recut 16 frames or more past the last
   entry. The alternatives: a list of four words, which leaves z1 at
   most 8,262 past (logs/e1); a fold of the oldest entry into the head
   on a full list, about 1,300 cycles a fold, which leaves z1's frame 5
   past; and a larger record, which moves the workspace's offsets.
