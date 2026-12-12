# Decision 20, step 3: the cost of the deferred start's arming

Main's brief: the cost of the deferred start's arming and of its model
in the single-event fix tunes (target 1), in
copy-from-frame-replaced-and-replacing-at-the-frame-and-deferred-and-recut
(target 2) and in the near case of arm/notes.md's Open 2 (target 3).
Decision 21: about 100 cycles is not a finding. Work in a copy of
c0bc70a under arm2/, away from the routines of the lists of recuts
(z2/), and deliver a patch against c0bc70a.

Layout of this folder:

- base/: c0bc70a as git archive writes it, for the patch.
- tree/: the copy the changes are made in.
- rig.sh, runs.sh, spot.sh, near.sh: the rig of tree/ (TREE selects
  another copy), the correctness set of z/runs.sh (logs in
  logs/final/), single runs of it, and arm/near.sh's runs.
- cmp.sh, cmpnear.sh: the summaries against z/logs/final and arm/logs.
- queue2.sh, queue3.sh: the runs after runs.sh, one at a time.
- ninetab.py, t1tab.py: target 1's tables out of nine.sh's logs;
  boundcmp.py: the rows of two -split logs, each tune's rise.
- prof/: hot.py and hot.sh, the -split frames with the most cycles
  and each routine's cycles (s3/prof's, with a list of frames to
  trace); nine.sh, the fix tunes of target 1 at a G.
- splittab.py: the -split figures side by side (arm/'s).
- tools/: the static checks with their scratch folders under arm2/,
  and sizes.sh, the size of each -defer-map core.
- static.sh: the five static checks, logs/TAG-*.
- edits/: the scripts of the third and fourth passes; the first two
  were made by hand, and arm2.patch has all four.
- arm2.patch: the patch against c0bc70a.

## Results

Over at most and over on average, as -split computes them: the
advance and the play call of a frame less the plain call; the bounds
F + 40% of the plain call's most and F + 25% of its average, F 398.
hot.py, 300 frames, c0bc70a (base/) against the patch (tree/).

Target 2, copy-from-frame-replaced-and-replacing-at-the-frame-and-
deferred-and-recut, -map at G 0 (logs/cff-*.log):

| build | over on average | bound | over at most | bound |
|---|--:|--:|--:|--:|
| c0bc70a | 1,808 | 1,599 | 3,324 | 3,714 |
| patch | 1,623 | 1,599 | 2,940 | 3,714 |
| c0bc70a -abs | 1,838 | 1,591 | 3,440 | 3,666 |
| patch -abs | 1,659 | 1,591 | 3,104 | 3,666 |

On average 24 and 68 past, within decision 21's 100 (c0bc70a 209 and
247). Over the whole tune, in the bound set below: 1,606 against 1,596
(c0bc70a 1,788) and under -abs 1,643 against 1,589 (c0bc70a 1,819).
Per routine over the 300 frames (PCREL): the arming, ymxr_arm to
ymxr_armdone with ymxr_bhook, 205,900 cycles in c0bc70a and 176,834 in
the patch, 253 less an arming of 115 (46 of it the record's table and
the cut's test before the window); ymxr_bcopystart 15,720 less (125 a
call of 126); the buffered ymxr_widestart 1,900 less (38 a call of
50); ymxr_mperf 4,560 less (40 a pass of 114); ymxr_mloop 1,596 less
(14); ymxr_mscan 1,368 less (12); ymxr_mpf 1,368 less (12).

Target 1, the single-event fix tunes (logs/nine-*.log: c0bc70a in
base300, the patch in e4 at G 512 and fin at G 0). At G 100 every tune
has its G 512 figures in both builds (logs/nine-*-100*.log). Over at
most without the lookup:

| tune | bound | c0bc70a G 512 | patch G 512 | c0bc70a G 0 | patch G 0 |
|---|--:|--:|--:|--:|--:|
| a-fall-after-a-loop-on-imer- | 1,529 | 1,978 | 1,604 | 1,358 | 1,038 |
| a-fall-after-a-loop-the-place-kept | 1,580 | 1,964 | 1,590 | 1,344 | 1,024 |
| a-fall-after-a-loop | 1,515 | 1,972 | 1,598 | 1,352 | 1,032 |
| a-fall-after-a-square | 1,608 | 1,962 | 1,580 | 1,342 | 1,106 |
| a-fall-after-one-row | 1,540 | 1,936 | 1,562 | 1,316 | 996 |
| a-retune-before-the-switch | 1,529 | 1,964 | 1,590 | 1,344 | 1,024 |
| a-stop-before-the-switch | 1,529 | 1,964 | 1,590 | 1,344 | 1,024 |
| a-start-before-the-switch | 1,529 | 1,964 | 1,718 | 1,752 | 1,696 |

Over on average without the lookup:

| tune | bound | c0bc70a G 512 | patch G 512 | c0bc70a G 0 | patch G 0 |
|---|--:|--:|--:|--:|--:|
| a-fall-after-a-loop-on-imer- | 635 | 623 | 605 | 576 | 560 |
| a-fall-after-a-loop-the-place-kept | 635 | 621 | 603 | 575 | 559 |
| a-fall-after-a-loop | 633 | 625 | 607 | 579 | 562 |
| a-fall-after-a-square | 634 | 679 | 660 | 636 | 619 |
| a-fall-after-one-row | 633 | 624 | 606 | 578 | 562 |
| a-retune-before-the-switch | 640 | 664 | 644 | 621 | 603 |
| a-stop-before-the-switch | 643 | 587 | 569 | 560 | 543 |
| a-start-before-the-switch | 641 | 586 | 567 | 558 | 542 |

Over at most with the lookup (-map):

| tune | bound | c0bc70a G 512 | patch G 512 | c0bc70a G 0 | patch G 0 |
|---|--:|--:|--:|--:|--:|
| a-fall-after-a-loop-on-imer- | 1,680 | 1,916 | 1,496 | 1,296 | 930 |
| a-fall-after-a-loop-the-place-kept | 1,733 | 1,902 | 1,482 | 1,282 | 916 |
| a-fall-after-a-loop | 1,665 | 1,910 | 1,490 | 1,290 | 924 |
| a-fall-after-a-square | 1,686 | 2,036 | 1,616 | 1,416 | 1,080 |
| a-fall-after-one-row | 1,611 | 2,054 | 1,634 | 1,434 | 1,068 |
| a-remap-of-a-square-while-a-start- | 1,777 | 2,078 | 1,674 | 1,458 | 1,108 |
| a-retune-before-the-switch | 1,680 | 1,902 | 1,482 | 1,282 | 916 |
| a-stop-before-the-switch | 1,680 | 1,902 | 1,482 | 1,282 | 916 |
| a-start-before-the-switch | 1,680 | 1,902 | 1,520 | 1,556 | 1,498 |

Over on average with the lookup:

| tune | bound | c0bc70a G 512 | patch G 512 | c0bc70a G 0 | patch G 0 |
|---|--:|--:|--:|--:|--:|
| a-fall-after-a-loop-on-imer- | 641 | 632 | 612 | 586 | 567 |
| a-fall-after-a-loop-the-place-kept | 641 | 630 | 610 | 584 | 565 |
| a-fall-after-a-loop | 639 | 634 | 614 | 588 | 569 |
| a-fall-after-a-square | 638 | 695 | 675 | 653 | 634 |
| a-fall-after-one-row | 637 | 641 | 621 | 595 | 576 |
| a-remap-of-a-square-while-a-start- | 664 | 650 | 629 | 615 | 596 |
| a-retune-before-the-switch | 646 | 677 | 654 | 634 | 613 |
| a-stop-before-the-switch | 649 | 595 | 574 | 567 | 549 |
| a-start-before-the-switch | 648 | 592 | 571 | 564 | 546 |

At G 512 and G 100 the arming frames are within decision 21's 100:
without the lookup a-fall-after-a-loop is 83 past, on-imer 75,
a-retune-before-the-switch and a-stop-before-the-switch 61; with the
lookup a-fall-after-one-row is 23 past and the rest within. c0bc70a has
them 354 to 457 past without the lookup and 169 to 443 with it. The
arming frame of a-fall-after-a-loop at G 512: ymxr_arm 742, its tail
650, ymxr_bnarm 594 and ymxr_bhook 254 in c0bc70a, 2,240; ymxr_arm 786,
its tail 458, ymxr_armdone 64 and ymxr_bnarm 558 in the patch, 1,866
(374 less). On average a-fall-after-a-square and
a-retune-before-the-switch stay past at G 512, by 26 and 4 without the
lookup and 37 and 8 with it, as in c0bc70a (45 and 24, 57 and 31).
a-start-before-the-switch without the lookup: Open 2 below.

The fix set's -split -map over the whole of each tune
(logs/base-split*.log, logs/tree-split*.log) has the same at most
figures; there the arming frames of a-loop-after-a-loop-the-general-
handler-in-both-banks (1,904 in c0bc70a, bound 1,807) and
a-square-after-a-square-both-banks (1,948, bound 1,875) come within at
G 512 and G 100 as well. Every tune of the fix set is lower in the
patch at each G; the tunes past at G 0 in c0bc70a stay past at every
G (a-remap-before-the-switch-a-retune-after-it, a-second-deferred-
start-before-the-switch, a-square-after-a-fall, deferred-starts-
through-a-mapping, remaps-between-the-identity-and-a-transformation,
two-timers-one-deferred-start-each), each by less.

Target 3, the near case: a-deferred-start-through-a-mapping-in-both-
banks, -split -map over the whole tune (logs/*-split*.log), over at
most against the bound 2,477 and on average against 697:

| G | c0bc70a at most | patch at most | c0bc70a on average | patch on average |
|--:|--:|--:|--:|--:|
| 512 | 4,104 | 3,836 | 843 | 817 |
| 100 | within | within | 833 | 809 |
| 0 | within | within | 761 | 739 |

At G 512 its arming's last-row tick comes within G of the play call:
268 less in the patch, 1,359 past (c0bc70a 1,627). Its frame 36
(logs/two-*-512map.log): ymxr_bnarm 1,334 to 1,274, ymxr_arm 720 to
674, its tail with ymxr_bhook 810 to 662, ymxr_mloop 362 to 348; the
play call 1,430 in both. On average it is past at G 0 already, in both
builds.

## The changes

All in buffered code (deferred.S, buffer.S, the buffered part of
start.S); cores473 compares every plain core byte for byte. Cycles are
counted from the 68000's tables for the path named, then measured
(below). Each writes the same frame code and the same record as
c0bc70a.

The arming (deferred.S, ymxr_arm):

1. The record by a table of FX_SIZE times the effect (ymxr_afx) in place
   of mulu #FX_SIZE: 38 a call with the lookup, 36 without; 46 in
   ymxr_pend, which also drops its push and pop of d4. The same table in
   the buffered ymxr_widestart (ymxr_wfx) and in ymxr_bcopystart
   (ymxr_bcfx), each in reach of its index.
2. The vector's word address: the effect's timer computed once into a1
   at the window's head and read again at .single, in place of three
   calls of .vector (78 each). 162 an arming of the general handler, a
   square or one row; 34 an arming of several columns. .vector stays
   for the path of the lookup instance, under YMXR_MAP.
3. The handler in the bank FX_ABANK as a macro (AHANDLER) in place of
   the call of .handler: 34.
4. The hook (ymxr_bhook, called only from the arming) inline after the
   window's end: the call and the return 34, FX_SHAPE read once 20,
   lea and a move.l in place of pea and a pop 16, the square's word by
   smi 22 to 30, the record's offset in words 4. The square's word is
   $00FF in place of $FF00; ymxr_ptail and ymxr_ptailn test it as a
   word, other than 0.
5. The select at the timer's bits: lsl.b Dx shifts by the count modulo
   64, so bit 7 of the shift drops out without the and.b, and bit 7 is
   tested in the register: 16.
6. With the lookup, the cut's test reads d4, the cut times 8 since
   .placed, in place of FX_CUT (8); the identity's FX_BLOOK writes d5,
   the target since the general handler's register (16).
7. ymxr_bnarm entered by a branch and ending at the arming's end
   (ymxr_armdone): the call, the return and the branch, 24. The anchor
   tested first, and the prescaler's test of 0 dropped: the arming
   copies FX_SELECT to FX_ASEL after a test of 0 (8). The frame a
   by swap, ext.w and swap of WS_LEFT's low 24 bits (4); where those
   bits are negative this equals c0bc70a's or.l #$FF000000, and an
   arming comes before its next event. C - G modulo T by one divu, and
   on its overflow, which leaves the register as it was, the two
   divisions of c0bc70a (18). The far exit, 54 in all.

The model (buffer.S):

8. ymxr_mperf's copy of the armed start (COPYARM) inline: the four longs
   from FX_FIRST to FX_ROWS by two movem in place of four move.l (28),
   the cut's bit 7 cleared in a register (8), and FX_FIRST kept in a5
   for the test of the source's repeat (8 to 12). An assembly test
   (.error) fails the build where the four longs are apart.
9. ymxr_mscan reads FX_PENDING once into d0 (12 a pending record a
   pass).
10. ymxr_mpf reads L once (12 to .known); ymxr_mpfl loads it into d1
   for .known (8 there, 4 more at G other than 0).
11. ymxr_mloop: after the division, the remainder's test by swap's
   flags and the return inline (14).
12. ymxr_bnarm's near path keeps d1 and d3 in a4 and a5 and P' in the
   high word of d5 around ymxr_mloop, in place of two movem (24).

The start of copy from frame (buffer.S, ymxr_bcopystart):

13. Each column by BCDATA in place of EWDATA (emits.S): the loop cell of
   copy from frame is the place at row 0, so the loop cell's add and
   its test drop out, and 14 times the column is 16 times it less 2
   times it in place of a mulu: 62 a column, 38 under -abs. The handler
   lookup as a macro (BCINST) in place of the call of .instance (34),
   and the one-register target's mulu #FV_STRIDE as the same shifts
   (22). An assembly test fails the build where FV_STRIDE is not 14.

## Checks

Static, on the final tree (logs/fin-*):

| check | c0bc70a | patch |
|---|---|---|
| cores473 | 131 compared, 0 differing | 131 compared, 0 differing |
| bvar | 66 assembled, 0 failing | 66 assembled, 0 failing |
| reachall | clean | clean |
| tails, -map -defer -abs buffered | tail 19,818, to handlers 4,978 | tail 19,818, to handlers 4,978 |
| padall: padfar 0 | 32 of 32 | 32 of 32 |
| padall: nearest, limit 32,255 | 31,700 | 31,716 |
| style, deferred.S buffer.S start.S | 0 hits | 0 hits |

The pass that added the assembly test of the four longs (edits/e5.py)
leaves all 32 buffered cores as before, md5 for md5
(logs/hash-e4.log, logs/hash-e5.log).

Size of each -defer-map core (tools/sizes.sh, logs/size-*.log):

| core | c0bc70a | patch | growth |
|---|--:|--:|--:|
| buf-defer-map | 61,648 | 61,652 | 4 |
| buf-defer-map-cb | 62,624 | 62,628 | 4 |
| buf-defer-map-abs | 61,094 | 61,148 | 54 |
| buf-defer-map-abs-cb | 65,652 | 65,706 | 54 |
| buf-defer-map-perf | 70,226 | 70,230 | 4 |
| buf-defer-map-perf-cb | 71,232 | 71,236 | 4 |
| buf-defer-map-perf-abs | 69,926 | 69,980 | 54 |
| buf-defer-map-perf-abs-cb | 71,444 | 71,498 | 54 |

The merge onto the main line (~/git/YMXR-473, c0bc70a with z2.patch,
read and copied into the scratchpad, left as it was): git merge-file of
deferred.S, buffer.S and start.S against c0bc70a, 0 conflicts; the
merged copy assembles in all 66 variants (bvar), and padall has padfar
0 in all 32 cores, nearest 31,980 (the main line alone 31,964).

## Correctness

arm2/runs.sh, z/runs.sh's set on tree/ (logs/final/): every summary
line as z/logs/final's (cmp.sh). Each run's line that the frames, the
ticks and the values written play as the plain player:

- map-ticked and map-ticked-abs: 48 tunes, 8,420,276 ticks, 6,022
  values written into a register block, as the plain player.
- map-advance and map-advance-abs: 48 tunes, no advance reads or
  writes the chip, the MFP or a timer's vector.
- fix-ticked: 15 tunes, 108,384 ticks, as the plain player.
- fixmap-near2048, fix-near2048, fixmap-nearj2048, fixmap-neara2048,
  fixmap-advance: as z.
- z-map-ticked: z1 to z4, 67,500 ticks, as the plain player.

The near forms of arm/near.sh that runs.sh leaves out (logs/fix-*.log,
logs/fixmap-*.log, cmpnear.sh against arm/logs): fix and fixmap
-near8192, fix -nearj2048, fix -neara2048 and fixmap -ticked as
arm/logs. fixmap -near8192: 219,384 ticks, 1,750 waits, 376 armings
whose tail tests the count, 376 starts made at play. fix -advance
differs from arm/logs in FRAME_MAX alone, 600 bytes against 596, and
its summary is c0bc70a's (logs/base-fix-advance.log).

## The bound set

-split -map over every built tune, PCREL and -abs, of c0bc70a and of
the patch (logs/base-bound-map*.log, logs/bound-map*.log; boundcmp.py
compares the rows): in 102 tunes PCREL and 103 under -abs the patch's
advance and play call, on average and at most, are at or below
c0bc70a's in every tune. 97 tunes within in both builds, among them
the 11 .ym tunes and Hydrophobic Sealant.ymxs, and under -abs
Dopaminehufter.ymxs (left out PCREL in both: the plain core's init
reports -1). Past the bound in both, each by less or as much in the
patch:

| tune | form | c0bc70a | patch | bound |
|---|---|--:|--:|--:|
| copy-from-frame-replaced-and-repla, on average | PCREL | 1,788 | 1,606 | 1,596 |
| copy-from-frame-replaced-and-repla, on average | -abs | 1,819 | 1,643 | 1,589 |
| deferred-starts-under-a-cut-at-1-o, on average | PCREL | 1,035 | 991 | 849 |
| deferred-starts-under-a-cut-at-1-o, on average | -abs | 1,036 | 991 | 849 |
| recuts-while-a-start-is-pending-th, on average | PCREL | 1,490 | 1,432 | 1,036 |
| recuts-while-a-start-is-pending-th, on average | -abs | 1,489 | 1,431 | 1,035 |
| deferred-starts-under-a-cut-throug, on average | PCREL | 1,670 | 1,620 | 1,063 |
| deferred-starts-under-a-cut-throug, on average | -abs | 1,667 | 1,616 | 1,062 |
| four-sources-through-256-entries-r, at most | PCREL | 3,754 | 3,754 | 3,694 |
| four-sources-through-256-entries-r, at most | -abs | 3,658 | 3,658 | 3,656 |
| four-timers, at most | -abs | 2,254 | 2,254 | 2,184 |

## Open for the user

1. arm/notes.md's Open 1, the phase of each anchored record kept from
   frame to frame at G other than 0: not built. The changes above
   leave the arming frames of the single-event fix tunes within
   decision 21's 100 cycles at G 512 and G 100 (worst
   a-fall-after-a-loop, 83 past without the lookup), and ymxr_bnarm's
   far exit costs 558 there in place of 594. The alternative moves
   about 30 to 40 cycles a record into every frame of a tune with an
   anchored source, needs a separate form where L has a fraction, and
   would save at most ymxr_bnarm's 558 less its compare at an arming.
2. a-start-before-the-switch without the lookup stays past: its worst
   frame is not an arming but the pass after it (ymxr_mpf, ymxr_mscan)
   and in the same frame a start that drops the pending one
   (ymxr_pend, ymxr_banchor, the square's start). c0bc70a has it 223
   past at G 0 and 435 at G 512; now 189 at G 512 and 167 at G 0. With
   the lookup it is within.
3. The near case (arm/notes.md's Open 2): the registers around
   ymxr_mloop are built (12 above, 24 cycles). The threshold by a
   multiply is not: a multiplier and a shift exact for every count up
   to G + 199 exist for each prescaler (R 2^16 / P' at P' 4, 16 and 64;
   26,215 >> 18 at 10; 5,243 >> 18, 19 and 20 at 50, 100 and 200), but
   their lookup, the mulu and the shift come to about 125 cycles
   against the divu's 76 to 140, no saving on the 68000.
4. copy-from-frame-replaced... under -abs stays 68 past on average
   over 300 frames and 54 over the whole tune, within decision 21's
   100. Further, not built: ymxr_mend inline in ymxr_mpf (34 a pass,
   114 passes in 300 frames, about 13 a frame); T of the running source
   kept in the record at the arming in place of ymxr_mpf's lookup and
   mulu (about 60 a pass), a field the record does not have;
   ymxr_mloop's three subtractions before its division, which this
   tune always passes (48 a pass) but which spare the division where D
   is below 3 P in other tunes.
5. a-pending-start-replaced-by-one-through-a-mapping, outside the
   brief's list: 721 past at G 512 and G 100 (c0bc70a 1,371), within at
   G 0. Its frame 2 has two armings, each with ymxr_bnarm's far exit
   (558 each), and the near rule of the pass (ymxr_mqn, 704 in two
   calls). Open 1's alternative would replace the two tests by
   compares.
