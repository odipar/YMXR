# Decision 20, step 2: the arming frame at G other than 0

Main's brief: deferred.ymxr at G 512 is 3,808 cycles over at most
against 1,996 allowed, and the cause is the switch computed at the
arming. Bring the arming frame at G other than 0 within the bound,
decision 21 allowing about 100 cycles. Work in a copy of 5a9e726 under
arm/, deliver a patch against 5a9e726.

Layout of this folder:

- base/: 5a9e726 as git archive writes it, for the patch.
- tree/: the copy the changes are made in.
- rig.sh, near.sh: the rig of tree/, and the correctness runs of the fix
  set (logs in logs/).
- prof/: prof.py, the cycles of each routine in the armings' advances at
  G and at G 0 and in the advance after each; params.py, the anchor, T,
  C and the result at each arming; sprof.py, the -split frames with the
  most cycles at G, the same frames at G 0, and the cycles of each
  routine.
- cmpnear.sh: the summaries of the correctness runs against 5a9e726's.
- splittab.py, table.md: the -split figures side by side.
- tools/: copies of the static checks (bvar, cores473, reachall, tails)
  with their scratch folders under arm/.
- edits/: the scripts that made the changes.
- arm.patch: the patch against 5a9e726.

## The cause, measured

prof.py on deferred.ymxr, -map, G 512 against G 0, the costliest
arming (advance 8): 7,026 cycles at G 512 and 4,516 at G 0. The 2,510
more are ymxr_mpf at the arming: its body 1,148, ymxr_bnarm 350 (the
movem of 11 registers and the call), the near rule 824 (ymxr_mnear 294,
ymxr_mqn 254, ymxr_mtimes 120, ymxr_meff 92, ymxr_msset 64), ymxr_mend
162. The advance after it costs 1,334 less at G 512, the switch already
computed.

params.py: every arming of deferred.ymxr and of the three fix tunes
tried (a-fall-after-a-loop, two-timers-one-deferred-start-each,
a-loop-after-a-loop-the-general-handler-in-both-banks) has its last-row
tick in the first pass, 10,176 to 137,088 cycles after the arming's
play call (T 40,000, L 49,152), or a cleared anchor: none is within G
of the play call at G 512.

## Design

The arming computes the switch only where the last-row tick comes
within G of the arming's play call; otherwise the record keeps
FX_PENDING $80 and the next advance's pass computes the switch, as at
G 0.

Why the next pass computes the same switch: where the first tick at C - G
or later that reads E comes more than G after the play call, the first
tick at C or later is that tick, so PD from the play call, the anchor
and the near rule (ymxr_mqn) are those the arming computed; a switch at
frame a + 1 that the arming left to the next pass is performed in that
pass (.now) instead of from FX_PENDING $FF in the same pass. Where T
less P' is below G, the arming computed the switch as the next pass
does (WS_ARMN 3, the hook as at G 0). Where ymxr_mpf went to ymxr_mpfs
(AR past E, m or a quotient past a word, a source that plays once
past its end), ymxr_mpfs reads neither WS_ARMN nor G less C, so the
next pass computes the same.

The test comes in two steps, written with the registers ymxr_arm frees
(d0, d3 to d7, a1, a4, a5; the arming restores d3, d6, d7 and a1 and
sets d0):

1. Whether any tick of the running timer comes within G of the play
   call. Ticks come every T cycles from tick 0, so with x = (C - G)
   modulo T, one comes from G before the play call to G after it where x
   is 0 or T - x is at most 2 G: one division (two where C - G is 65,536
   T or more). Where none comes, the last-row tick does not either: the
   record keeps FX_PENDING $80. At G 512 and T 40,000 a tick comes
   within G of the play call in 1,024 of the 40,000 phases of the timer,
   2.6%. The step costs one divu where the search below costs ymxr_mend,
   two mulu and, past the first pass, ymxr_mloop.
2. Where one comes, or C - G is 0 or below: ymxr_mpf's computation of
   PD' from C - G (ymxr_mend, m, m T, the loop by ymxr_mloop), without
   its movem, WS_ARMN and the near rule. Where PD' is at most 2 G, the
   near case, ymxr_bnarm writes what ymxr_mpf's .gpd wrote (FX_PD, the
   anchor at frame a, FX_PF a + 1, FX_PENDING $FF, the switch's bit of
   WS_NEARS cleared) and the tail (ymxr_ptailn, the effect's offset, the
   threshold).

T less P' below G, the hook as at G 0, is tested first: one sub and one
cmp, where 5a9e726 tested it inside ymxr_mpf after C.

A first form without step 1 (edits/e2_bnarm.py) cost 1,064 cycles more
than G 0 at deferred.ymxr's costliest arming (ymxr_bnarm 708, ymxr_mloop
168, ymxr_mend 162, the call 26): that arming's last-row tick is past
the first pass, and the search alone is past the 697 cycles the bound
leaves.

One comparison differs from 5a9e726: PD' less G against G is unsigned
here, where ymxr_mpf's was signed (bgt), which put a PD' of 2^31 + G or
more within G. Such a PD' needs m T past 2^31, m near 65,535 rows at T
near 51,200; no tune reaches it.

Changes:

- buffer.S, ymxr_bnarm: rewritten as above (edits/e2_bnarm.py, then
  edits/e3_phase.py for step 1).
- buffer.S, ymxr_mpf: the arming's code out (WS_ARMN at .c, .psc,
  .hook, the near case at .g, .ceil, .gpd, .anchor); at G other than 0
  only the near rule (.g, the former .gq with the anchor written in
  place). The loop's modulo moved to ymxr_mloop, which ymxr_bnarm
  calls too.
- buffer.S, ymxr_mloop: new, the loop code of ymxr_mpf with its checks
  of the loop's rows; CS where ymxr_mpf went to .slow.
- buffer.S, ymxr_mqn: where L is a whole word and G is not 0, q by
  subtraction below 2 and otherwise one divu, whose remainder is D less
  q L; the rule then compares words with G, without ymxr_mnear's movem
  and ymxr_mtimes (edits/e4_near.py). With L in a fraction, as before.
- buffer.S, ymxr_mhset and ymxr_msset: where they clear a bit and the
  byte is 0, they return before ymxr_meff (edits/e4_near.py).
- equates.S: BF_ARMN, BF_ARMT, WS_ARMN and WS_ARMT out; the two bytes
  stay spare, so BF_RING stays 56.

## Build log

1. Copy of 5a9e726 (git archive) into base/ and tree/.
2. prof.py and params.py: the cause above.
3. ymxr_mpf and ymxr_mloop (edits/e1_mpf.py), ymxr_bnarm
   (edits/e2_bnarm.py), equates.S.
4. A beq.s out of range in ymxr_bnarm: the exit moved up after the
   first pass's branch, the count of 0 as 256 by subq.b and addq.w.
5. Static: bvar 66 assembled, 0 failing; cores473 131 compared, 0
   differing; reachall clean; tails mapdefabs buf 19818, plain 19822
   (buffered core 90 bytes longer, before ymxr_ref); style 0 hits in
   buffer.S, equates.S, deferred.S.
6. Profile of the first form (prof2): deferred.ymxr's advance 8, 5,580
   at G 512 against 4,516 at G 0 (+1,064); the advance after it 4,830
   against 4,256 (+574, the near rule, ymxr_mnear 294, ymxr_mqn 254,
   ymxr_mtimes 120, ymxr_meff 92, ymxr_msset 64, less ymxr_mq 208).
7. Step 1 added (edits/e3_phase.py); static checks as in 5, the
   buffered -abs core 36 bytes longer again, tails unchanged.
8. Profile (prof3), deferred.ymxr, -map, G 512 against G 0:

| advance | at G 512 | at G 0 | more | the next at G 512 | at G 0 | more |
|--:|--:|--:|--:|--:|--:|--:|
| 3 | 4,622 | 4,002 | 620 | 172 | 172 | 0 |
| 8 | 5,136 | 4,516 | 620 | 4,830 | 4,256 | 574 |
| 53 | 4,110 | 3,490 | 620 | 4,980 | 3,562 | 1,418 |

   Each arming costs ymxr_bnarm 594 and the call 26 more. In 5a9e726
   advance 8 cost 7,026. The advance after advance 53 has the switch's
   near rule and a halt's (ymxr_mnear 574 in two calls, ymxr_mqn 324,
   ymxr_mtimes 238, ymxr_meff 124, ymxr_mhset 64, ymxr_msset 64): the
   near rule of decision 1 at the next pass, which 5a9e726 ran at the
   arming.
9. Spot checks of the build of 8: fix -near8192 and fixmap -near8192
   pass with the counts of 5a9e726 (108,134 and 219,384 ticks, 250 and
   1,750 waits, 376 armings whose tail tests the count, 376 starts made
   at play).
10. -split, -map, all fix tunes, G 512, the build of 8 (logs/
    arm-split512.log) against 5a9e726 (logs/base-split512.log) and G 0
    (logs/arm-split0.log), over at most: deferred.ymxr 2,054 (5a9e726
    3,808, G 0 1,299 in decision 1's run, bound 1,996), two-timers
    3,908 (5a9e726 3,314, G 0 2,210, bound 1,972). -split's over at
    most is the costliest frame's advance and play call less the
    costliest plain call.
11. sprof.py, the -split frames with the cycles of each routine
    (logs/sprof1-512.log): the costliest frame at G 512 is now the pass
    after an arming, which computes the switch with the near rule, and
    in two-timers a halt's as well: deferred.ymxr frame 4, +1,418 over G
    0 (ymxr_mnear 574, ymxr_mqn 324, ymxr_mtimes 238, ymxr_meff 124,
    ymxr_mhset 64, ymxr_msset 64); two-timers frame 4, +1,962
    (ymxr_mnear 868, ymxr_mqn 578, ymxr_mtimes 362, ymxr_meff 202,
    ymxr_mhset 128, ymxr_msset 64, less ymxr_mq 208). 5a9e726 had paid
    the switch's rule at the arming.
12. The near rule's fast path and the early return of ymxr_mhset and
    ymxr_msset (edits/e4_near.py); static checks as in 5 (bvar 0
    failing, cores473 0 differing, reachall clean, tails 19818 against
    19822, style 0 hits). fix -near2048 passes with the counts of
    5a9e726 (108,384 ticks, 250 waits).
13. sprof.py again (logs/sprof2-512.log), the costliest frame, G 512
    against G 0: deferred.ymxr frame 4 +426 (ymxr_mqn 296, ymxr_mhset
    50, ymxr_msset 50, ymxr_mpf 54); two-timers frame 4 +558 (ymxr_mqn
    648 in three calls, less ymxr_mq 208); remaps-between frame 2 +1,680
    (two armings, ymxr_bnarm 1,188 and the calls 52, ymxr_mqn 704, less
    ymxr_mmarker 264), past the bound at G 0 already.
14. Correctness of the build of 12 (logs/), each summary as 5a9e726's
    (d1/logs for -near, s19/d1/mchk-logs for -ticked and -advance;
    cmpnear.sh compares them up to the halts of a late start, the text
    both versions of the rig print): fix and fixmap at -near8192 and
    -near2048, -nearj2048, -neara2048, and at G 0 -ticked and -advance.
    fixmap -near8192: 219,384 ticks, 1,750 waits, 376 armings whose tail
    tests the count, 376 starts made at play.
15. -split, -map, the fix set (21 tunes), the build of 12 at G 512, G 100
    and G 0, 5a9e726 at G 512 and G 100 (logs/arm2-split*.log,
    logs/base-split*.log). Over at most, as -split computes it: the most
    of the advance and the play call of one frame, less the plain call's
    most; the bound F + 40% of the plain call's most, F 398:

| tune | bound | 5a9e726 G 512 | 5a9e726 G 100 | G 512 | G 100 | G 0 |
|---|--:|--:|--:|--:|--:|--:|
| a-deferred-start-on-a-stopped-time | 1,745 | 1,364 | 1,364 | 1,061 | 1,061 | 1,061 |
| a-deferred-start-through-a-mapping | 2,477 | 4,626 | 4,423 | 4,257 | 2,552 | 1,928 |
| a-fall-after-a-loop-on-imer- | 1,680 | 3,448 | 3,448 | 1,916 | 1,916 | 1,294 |
| a-fall-after-a-loop-the-place-kept | 1,733 | 3,405 | 3,405 | 1,903 | 1,903 | 1,282 |
| a-fall-after-a-loop | 1,665 | 3,412 | 3,412 | 1,910 | 1,910 | 1,289 |
| a-fall-after-a-square | 1,686 | 3,841 | 3,841 | 2,035 | 2,035 | 1,417 |
| a-fall-after-one-row | 1,611 | 3,705 | 3,705 | 2,053 | 2,053 | 1,434 |
| a-loop-after-a-loop-the-general-ha | 1,807 | 3,578 | 3,578 | 1,905 | 1,905 | 1,286 |
| a-pending-start-replaced-by-one-th | 3,975 | 9,568 | 9,568 | 5,499 | 5,499 | 4,838 |
| a-remap-before-the-switch-a-retune | 2,146 | 6,970 | 6,970 | 4,942 | 4,942 | 4,103 |
| a-remap-of-a-square-while-a-start- | 1,777 | 3,682 | 3,682 | 2,079 | 2,079 | 1,459 |
| a-retune-before-the-switch | 1,680 | 3,579 | 3,579 | 1,903 | 1,903 | 1,282 |
| a-second-deferred-start-before-the | 1,680 | 3,579 | 3,579 | 2,506 | 2,506 | 2,297 |
| a-square-after-a-fall | 1,683 | 5,656 | 5,656 | 3,633 | 3,633 | 2,794 |
| a-square-after-a-square-both-banks | 1,875 | 3,570 | 3,570 | 1,960 | 1,960 | 1,340 |
| a-start-before-the-switch | 1,680 | 3,579 | 3,579 | 1,942 | 1,942 | 1,733 |
| a-stop-before-the-switch | 1,680 | 3,579 | 3,579 | 1,903 | 1,903 | 1,282 |
| deferred-starts-through-a-mapping- | 3,416 | 8,404 | 8,404 | 5,371 | 5,371 | 4,127 |
| remaps-between-the-identity-and-a- | 3,313 | 13,250 | 13,250 | 9,183 | 9,183 | 7,499 |
| two-timers-one-deferred-start-each | 1,972 | 3,314 | 3,314 | 3,039 | 3,039 | 2,208 |
| deferred | 1,996 | 3,808 | 3,808 | 1,918 | 1,918 | 1,299 |

16. sprof.py ranked by the advance and the play call of a frame, as
    -split's bound reads it (logs/sprof3-512.log), G 512 against G 0:
    - a-fall-after-a-loop and a-fall-after-one-row: the arming, +620
      (ymxr_bnarm 594, the call 26), a tick far from the play call.
    - two-timers: the arming, +828 (ymxr_bnarm 594, the near rule of the
      other timer's record 170, ymxr_msset 50, the call 26).
    - a-deferred-start-through-a-mapping: an arming whose last-row tick
      comes within G of its play call, the near case: the advance +1,934
      (ymxr_bnarm 1,334, ymxr_mloop 362, ymxr_mend 162, ymxr_msset 50,
      the call 26) and the play call +452 (ymxr_ptailn 432 and the start
      at play 310 in place of ymxr_ptail's 290).
17. prof.py at G 8192 (logs/prof4-8192.log), where most armings of
    deferred.ymxr are near: the arming +1,726 (ymxr_bnarm 1,336,
    ymxr_mend 162, ymxr_mloop 152, ymxr_msset 50, the call 26), the
    advance after it 690 less.
18. 5a9e726 at G 0 (logs/base-split0.log) against the build of 12:
    over at most and on average within 44 cycles in every tune of the
    fix set; deferred.ymxr 1,299 in both.

## Results

- deferred.ymxr at G 512 and G 100: 1,918 over at most against 1,996,
  within; 5a9e726 3,808. At G 0 1,299, as 5a9e726.
- An arming whose running timer has no tick within G of its play call
  costs 620 more than at G 0 (ymxr_bnarm's test and the call); 5a9e726
  2,510 more at deferred.ymxr. The pass after it costs the near rule of
  the switch, +426 at deferred.ymxr after edits/e4_near.py.
- The near case, a last-row tick within G of the arming's play call,
  costs 1,700 to 2,400 more in its frame: ymxr_bnarm computes the switch
  there, and the play call tests the count.
- Every summary of the correctness runs is 5a9e726's.

Past the bound by more than decision 21's 100 cycles at G 512 and G
100, and within it at G 0: nine of the single-event fix tunes, by 170 to
440, at an arming (a-fall-after-a-loop and its two variants,
a-fall-after-a-square, a-fall-after-one-row, a-remap-of-a-square,
a-retune-before-the-switch, a-stop-before-the-switch, and
a-start-before-the-switch, 53 past at G 0); and
a-deferred-start-through-a-mapping at G 512 by 1,780, a near case, 75
past at G 100. The tunes past at G 0 stay past, each by less than in
5a9e726. On average, a-fall-after-a-square and a-retune-before-the-switch
come 30 and 6 past at G 512, within at G 0.

## Open for the user

1. The arming's test at G other than 0 costs about 600 cycles in every
   arming, which leaves nine single-event fix tunes 170 to 440 past at
   G 512 and G 100 (within at G 0). Built: the test at the arming, as
   above. Other answers:
   - Keep each anchored record's phase from frame to frame at G other
     than 0: an add and a compare of the play call's offset modulo T in
     each advance, about 30 to 40 cycles a record a frame, and the
     arming's test a compare. It moves the cost from the arming to every
     frame of a tune with an anchored source, F included, and needs a
     separate form where L has a fraction.
   - The tools (decision 15): the test depends on the frame of the
     source's start and the host's L (decision 11), and the tools have
     no model of the ticks (decision 24), so a constant per source does
     not decide it.
   - Accept: these are decision 20's third step, the cost of the test
     tunes made for a single event; 5a9e726 left them 1,700 to 2,100
     past at G 512.
2. The near case costs 1,700 to 2,400 more in its frame (17 above; at G
   512 a tick comes within G of a play call in 2.6% of the phases at T
   40,000). The arming computes the switch, and its frame's play call
   writes the count test. About 150 cycles of it can be saved (the
   threshold by a multiply in place of the divu, the registers around
   ymxr_mloop in place of the movem), short of the bound in
   a-deferred-start-through-a-mapping. Not built.
3. One comparison differs from 5a9e726 (Design above): PD' less G
   against G unsigned.
