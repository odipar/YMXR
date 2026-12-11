# Decision 18 merged into the worktree (#473)

~/git/YMXR-473 is f810440 with decision 18 (rap/rap.diff) merged, the
switch's anchor written for a recut, one division of L by T per resolve,
and a cheaper first entry. Seven files change: buffer.S, deferred.S,
effect.S, equates.S, play.S, sync.S and test_ymxr.py. The working copies
are in rapm/merge, the scripts in rapm/scripts and the logs in rapm/logs;
rapm/before is f810440.

## The merge

`git merge-file` per file: base rap/base, decision 18 rap/tree, ours the
worktree. deferred.S, effect.S, equates.S and test_ymxr.py merge without
a conflict. The conflicts:

- buffer.S, ymxr_brecut's head: f810440's branch to ymxr_bxrecut while a
  start is pending, then ymxr_brecut0, under decision 18's comment.
- buffer.S, ymxr_bone and ymxr_bref: decision 18 removes both. f810440's
  fix in ymxr_bone keeps predicted switches in the next event. With the
  list a recut leaves WS_NEXT as it was, the resolve moves WS_NEXT to an
  earlier frame only, and ymxr_mscan reads FX_PF of each pending start at
  every event, so a predicted switch stays in the next event.
- play.S, ymxr_cread: the resolve of a list first, then the deferred
  start's select (FX_ASEL while FX_PENDING).
- sync.S: the two comments joined.

## The record

With the lookup and the deferred start: FX_FSTART 164, FX_XD 168 (four
words), FX_XC 176 (four bytes), FX_XN 180, FX_XR 181, FX_FPH 184, FX_SIZE
188 (168 in f810440), WS_TRANS 2808, WS_BASE 2812. With the lookup alone:
FX_FSTART 88, FX_XN 104, FX_XR 105, FX_SIZE 108 (92), WS_TRANS 2488,
WS_BASE 2492. equates.S checks each field against the next. FX_XR is the
cut whose row F the first tick reads, or $FF where FX_FSTOP has P0
complemented. FX_FPH is the cycles from frame s's play call to tick 0.

## The switch (step 2)

A recut after a switch resolves from the anchor: s + 1 = AS + 1, FPH =
AO, P0 = AR, and FX_T = T'. Three changes against the brief:

- ymxr_mperf marks the record MARK_SWITCH (4) in place of FX_MARK 3 with
  FX_FSTOP -(L - AR + 1). FX_MARK 3 marks FX_FSTOP as -J of a resolve,
  and the rig checks each mark-3 record against the timers. With WS_EARLY
  set the switch's last row E is the first marked row, below L, so -(L -
  AR + 1) is not J. FX_FSTOP below 0 also makes ymxr_mrows scan the
  source again at the next start.
- The first recut writes FX_FSTART, FX_FPH and FX_FSTOP from the anchor
  (ymxr_bfol, MARK_SWITCH), and ymxr_mperf writes FX_T only where it
  differs from T', with FX_KEY -1. A write of FX_KEY -1 at every switch
  cleared FX_RLIM and FX_RQ for the next start: 556 cycles more in frame
  25 of a-remap-before-the-switch, past the average bound (703 against
  693). With the comparison the tune is within it: in a profile of 300
  frames the average over is 686 in f810440, 709 with the write and 687
  now.
- A start's following leaves FX_FPH as it was, and the first entry of a
  start writes 0 there, so a start costs the cycles it cost in f810440.

Three spot tunes of recuts after a switch, rapm/tunes/w (scripts/mkw.py),
under -map -ticked: f810440 fails w1 (frame 10) and w3 (frame 11), and
the merge passes all three.

## Placement

The list, its resolve, ymxr_btest, ymxr_btlen, ymxr_mfq and ymxr_mtimes
come before ymxr_lwmap in buffer.S. With the list's routines between
ymxr_lwmap and ymxr_wcopy the deferred map cores failed at copy.S line
290, and the -cb core at cut.S line 1176 too. A new ymxr_brest runs the
resolve for _remap and _rmk in one bsr.w; _now skips its lea under the
deferred start, where a3 is the record already. The margins of the two
displacements, in bytes:

| Core | copy.S 290, f810440 | copy.S 290, now | cut.S 1176, f810440 | cut.S 1176, now |
|---|---|---|---|---|
| map, deferred | 432 | 468 | 1250 | 1286 |
| map, deferred, -cb | 72 | 108 | 890 | 926 |
| map, deferred, -abs | 1078 | 1114 | 1862 | 1898 |
| map, deferred, -cb -abs | 718 | 754 | 1502 | 1538 |

The tails are as in f810440: from ymxr_handlers to the end the buffered
core is 4 bytes shorter than the plain one (10110 against 10114 -map,
10274 against 10278 -map -abs, 19648 against 19652 and 19818 against
19822 with the deferred start), and ymxr_ref to ymxr_handlers is 4674,
4528, 5128 and 4978 bytes. The buffered -map core grows by 1,268 bytes
(25842 to 27110), with the deferred start by 1,348 (31300 to 32648); the
plain cores are byte for byte those of 2628548.

## One division per resolve (step 3)

The first entry, and an entry more than XD_STEPS (4) frames past the
last, divides Y = d L - FPH by T: kq the quotient, r.f the remainder and
the fraction in 16.16. Another entry adds L over T, divided once a
resolve, a frame at a time: Lq to kq and Lr.f to r.f, with T less and kq
1 more where r.f reaches T. J T and FPH are added once, after the last
entry. Cycles of ymxr_bres over 1,000 frames of -split -map, with the old
loop and with the new:

| Tune | Frames with a resolve | Old | New | Most in a frame, old | Most, new |
|---|---|---|---|---|---|
| z1 | 83 | 508,624 | 477,416 | 6,128 | 5,752 |
| z2 | 251 | 463,998 | 470,174 | 2,092 | 2,134 |
| z3 | 83 | 168,490 | 171,976 | 2,030 | 2,072 |
| z4 | 83 | 159,858 | 167,660 | 1,926 | 2,020 |

z1 resolves lists of four entries, 6.1% fewer cycles; z2 to z4 resolve
lists of one entry, where the division of L by T and the stack frame
cost 1.3% to 4.9% more. x1 and x2 have no resolve in the advance. The
final tree reads a start's row F in the resolve, out of the recut (step
4): ymxr_bres then runs 487,708, 482,748, 177,122 and 171,146 cycles.

## Recuts after the halt (step 4)

In each 12 frames of x2 the final tree spends, against f810440, 1,794
cycles more in frame 5, a recut after the halt, and 1,270 fewer in frame
3, which runs no refollow. f810440's refollow placed the halt before
frame 5 and left the recut out; the list emits it with a writer that
reads the timer at play (230 cycles at play). The first merge also
computed P0 at a start's first recut (502 cycles, 262 in f810440), and
ymxr_bxsel and ymxr_bfol each ran XDAY for a later entry. The average
over in cycles, PCREL, for the merge, two variants and the final tree:

| Tune | f810440 | Merge | v2 | v4 | Final | Bound |
|---|---|---|---|---|---|---|
| x1 | 803 | 657 | 824 | 673 | 634 | 684 |
| x2 | 580 | 698 | 675 | 714 | 675 | 691 |
| cut.ymxr | 428 | 517 | 517 | 496 | 517 | 887 |
| z1 | 1319 | 1886 | 2039 | 1978 | 1812 | 1014 |
| z2 | 1560 | 1747 | 1880 | 1808 | 1727 | 1046 |
| z3 | 1954 | 1992 | 2303 | 2158 | 1898 | 1077 |
| z4 | 1116 | 1439 | 1439 | 1471 | 1368 | 913 |

- v2 resolves at a recut or restart whose frame is past the last entry's.
- v4 records at the first entry the earliest possible halt, J T + FPH
  with J = L' - max(P0, F') + 1. A recut or restart whose frame may come
  after it resolves the list first; one before it reads the select in
  the record without an entry, and every writer is the plain one.
- Final: a later entry reads the frame ymxr_bxsel writes, and ymxr_bfol
  tests MARK_RECUTS first; a start's first entry writes the cut in FX_XR,
  and the resolve reads row F from it.

A full list resolves at the recut already (ymxr_bxsel, XN_MOST). With
-abs the final tree is within too: x1 646 against 683, x2 687 against
690, cut.ymxr 580. z1 to z4 are past the average bound in f810440 and
in the final tree, with -abs 1369, 1563, 2008 and 1145 in f810440 and
1871, 1729, 1958 and 1405 now, against 1008, 1045, 1071 and 908. The
advance over 1,000 frames: z1 3,951,376 cycles with the old loop,
3,845,878 now; x2 1,623,490 and 1,600,746.

The deferred tunes, -split -map: the tunes past a bound are those of
f810440. Average over against f810440: a-pending-start-replaced 872
(870), remaps-between 961 (959), a-deferred-start-through-a-mapping 760
(769), a-square-after-a-square 665 (678). Most over: deferred-starts-
through-a-mapping and remaps-between 108 cycles more, a-second-deferred-
start-before-the-switch 214 fewer. Without -map the logs equal those of
f810440.

## Checks

On the worktree:

- mchk/run.sh (deferred, kit and cut tunes, -ticked and -advance, PCREL
  and -abs): every log equals f810440's except the cut tunes' -ticked
  logs, where x2's warning of 249 reads of a select of another state
  than the timer's is gone. The -advance logs list 0 failures; the cut
  tunes refollow 0 resolves there, against 8,250 recuts in f810440.
- y1 to y6 and z1 to z4, -map -ticked and -advance, PCREL and -abs
  (scripts/yz.sh): 10 tunes, 0 left out, without a failure. -ticked
  refollows 1,000 resolves, 120,500 of their ticks and 10,500 halts, with
  18,534 reads of a select by the frame code, 0 of another state.
- w1 to w3, -map -ticked, in a copy whose cores are those of the
  worktree: without a failure.
- cores473: 131 plain cores equal those of 2628548.
- s4b/bvar.sh: the 66 variants assemble. s4b/reachall.sh: no far
  reference. s4fix/tails.sh: as under Placement.
- The style check: 0 hits in the six 68k files and in this note, 34 in
  test_ymxr.py, as in f810440.
- -split, PCREL and -abs: the tables above; logs rapm/logs/sp-after-*.

The last edit, a comment in ymxr_bxsel, came after the rigs: the 66
buffered variants assemble byte for byte as before it.

Known failures, as in f810440: sync-copies -map -ticked at frame 12, and
fixture 05 at frame 13.
