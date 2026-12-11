# Decision 19 built in the worktree (#473)

The worktree ~/git/YMXR-473 starts at snapshot 0b37321 (stage 4 with the
lookup, the cost study and decision 18). The passes follow lazy-events.md,
adapted to this tree. Each pass's logs are in scratchpad/s19/<pass>, the
patches in s19/patch; the checks of passes 1 and 2 are in s19/check.sh,
and spot checks follow each later pass.

## Pass 1: the empty list

The list of decision 18 is already in both lookup layouts (FX_FSTART to
FX_FPH), so the pass adds what the list lacks:

- XC_ARM ($FE), the kind of an arming's entry, for pass 4.
- An empty list: FX_MARK MARK_RECUTS with FX_XN 0 is a start the model
  has not read. ymxr_bres resolves it as the pass after a start read it
  before (ymxr_mone, from frame s + 1 in FX_FSTART): FX_MARK 1 and the
  halt in FX_FHALT, a halt in frame n or before it clearing the select,
  and a later halt the next event where it comes first. ymxr_bstq and
  ymxr_bste mark its two ends for the rig.
- ymxr_bxsel and ymxr_bxrun resolve an empty list first; ymxr_bstop, for
  a stop, ends an empty list unread and resolves any other.

No code writes an empty list yet, so every run is as before the pass.

## Pass 2: the head at the start

With the lookup a followed start writes the head of a list, and the first
read that sets later frames resolves it; the pass no longer reads starts.
Without the lookup every core is as before. Adapted from lazy-events.md:

- The head (emits.S, EHEAD, from EMARK): FX_MARK MARK_RECUTS and FX_XN
  XN_START ($FF), WS_NEXT and WS_LEFT into FX_FSTART and FX_FHALT, and the
  source's first row into the first long of FX_XD. XN_START, not the
  design's FX_XN 0: ymxr_bxsel's test of a full list (XN_MOST) covers it.
  The first row goes into FX_XD, not FX_FROM: FX_FROM and FX_FSTOP keep
  the row ymxr_mrows found last, and a resolve of the same source reuses
  it.
- An arming (WS_ARMING, a3 the mirror) writes FX_AMARK and adds 2 to
  WS_LEFT as before: the mirror's FX_XN and FX_XD lie past the record.
- EMARK has the source's first row as an operand: a4 where FX_FIRST is
  written after it (the general start, start.S's TICKC_ONCEW),
  FX_FIRST(a3) elsewhere. ymxr_elkind writes the head after its column
  loop, which writes FX_FIRST, without the arming's test; an arming there
  skips it (it added 2 to WS_LEFT beside the arming's 4, and wrote
  FX_AMARK, which no code reads).
- The pass: mfol's one-start path, ymxr_mlater and the scan's start paths
  are assembled without the lookup alone. ymxr_mone, ymxr_mpre and
  ymxr_mrows move before ymxr_lwmap, beside ymxr_bres.
- ymxr_bres resolves a start from s + 1 (pass 1's path, ymxr_bsts to
  ymxr_bstq or ymxr_bste); another source's start, FX_FIRST other than
  the head's first row, ends it; a read in frame s returns.
- The readers. A row without a start that changes the count or the
  select resolves a start first (effect.S, ECOUNT at _count and _rate);
  the start tails go to _rated, past it. _sel leaves a start to its
  resolve: the select of the start's row is the start's. A stop and a
  claim end a start unread (ymxr_bstop; play.S's claim calls it). Every
  other reader of the list resolves a start as it resolves a list.
  ymxr_bfol skips a later entry on a start, a recut in the start's frame,
  which one row a frame per effect rules out: a guard.
- The rig (test_ymxr.py): a head with FX_XN XN_START is a start the model
  reads later; the rig computes its following from the period and the
  source, and reads each resolve (ymxr_bstq, ymxr_bste) against it, or
  counts it ended unread at the next start of the effect. The frame
  code's select reads inside a resolve are left out.

Cost. The head costs about 100 cycles more than the old EMARK (the
design: 66), and a resolve about 850 (the design: 434), most of it
ymxr_bres's twelve registers and the start path. A first version wrote
the head in the pass after the start and resolved at every start row's
select: V3 went from 742 to 881 over (allowed 749). With the start rows'
reads skipped (_rated, _sel) and the head at the start, V3 is at 717.

Checks, on a copy and then in the worktree (s19/pass2):

- The plain cores are byte for byte as before. copy.S's displacement to
  ymxr_lwmap has 116 bytes of room in the defer and copy core, PCREL (108
  after pass 1), 476 in the defer core.
- -map -ticked and -advance, PCREL and -abs: y1 to y6, z1 to z4, w1 to w3
  and V1 to V8 pass as before, with the same warnings (V 1,250 reads of a
  select of another state than the timer's, y z w 428). V: 14,000 starts
  read later, 12,984 of them end unread; y z w: 12,000 and 498.
- The kit, cut and fixture groups -map -ticked: as pass 1, sync-copies
  frame 12 and fixture 05 frame 13 the known failures.
- lz.py, over average PCREL (allowed): V1 737 to 691 (752), V3 742 to 717
  (749), V5 783 to 701 (761), V7 763 to 682 (754), V8 786 to 761 (763);
  V1 to V8 are within their average now, three of them over before. Their
  most rises from 1,206 to 1,328 (allowed 1,880): the head adds to a
  heavy frame with a start. Dopaminehufter -abs: 755 to 685 average
  (920), 1,638 to 2,190 most (2,565). four-timers, V9, Hydrophobic
  Sealant, the gap and square-sync are within a cycle of pass 1.

Fixes after the pass's checks (s19/pass2, s19/p2e; patches pass2c_rig.py,
pass2d_68k.py, pass2e_68k.py, pass2e_rig.py and pass2f_68k.py):

- -advance: fixmap's a-deferred-start-on-a-stopped-timer, frame 8, and
  the kit's deferred-starts-between-a-cut-and-the-whole-table, frame 1,
  failed, PCREL and -abs. The rig's halted() read the select of a head,
  so the plain core's timer ran past the start's halt, while the
  buffered core resolved the start and started the timer at once. The
  rig reads the select through TickModel.select, 0 from the halt it
  computes for the start, after the followings of the frames before.
  fixmap's 21 tunes and the kit's 10 pass -advance, PCREL and -abs.
- A far reference: init.S's lea of ymxr_cwide0, 33,002 bytes in the
  SNDH core with the map, and past the reach in buf-defer-map-perf-cb.
  With the map in the buffered core the lea goes to ymxr_tick0 and an
  adda.w adds the distance. reachall and both SNDH cores: no far
  reference.
- The bound of x1 and x2, -map -split. Each start of the two tunes is
  recut two frames later, and the recut resolved the start: the start
  path of ymxr_bres, about 1,070 cycles, and ymxr_bxsel's 140, in the
  recut's frame, where pass 1's model read the start in a lighter frame
  after it. A start on a running timer now becomes the head of a list
  that the recut joins, the design's head as a list (ymxr_bxsel), under
  the tests of a recut that joins a list (BXROOM): FX_FSTART s + 1,
  FX_FROM the first row, FX_XR the start's cut, and FX_XN XN_LIST ($40)
  plus the entries, so the recuts keep the list's four entries.
  ymxr_bres computes T first, as ymxr_mone computes it under FX_KEY, and
  writes FPH 0, as ymxr_bfol writes it for a first entry. A start on a
  stopped timer, after the timer's reset, 65,536 frames or more back or
  of another source resolves as before.
- The start's halt is unknown at the recut, so the recut's writer reads
  the timer at play (BTEST, which tests XN_LIST too), about 300 cycles a
  testing entry. ymxr_btest reads the
  test's values from a table of the four timers, and ymxr_bkc writes the
  length of its values as a constant, 14 bytes PCREL and 20 with -abs,
  as ymxr_pnc1 reads them, without BTLEN. A recut through ymxr_bkc
  without a testing entry costs 38 cycles less too.

Over, -map -split, PCREL (allowed):

| Tune | 0b37321 | Pass 2 | Fixed |
|---|---|---|---|
| x1, average | 635 | 697 | 590 (684) |
| x1, most | 1,209 | 2,438 | 1,249 (1,480) |
| x2, average | 676 | 743 | 637 (691) |
| x2, most | 1,209 | 2,438 | 1,249 (1,480) |

With -abs:

| Tune | 0b37321 | Pass 2 | Fixed |
|---|---|---|---|
| x1, average | 645 | 708 | 602 (683) |
| x1, most | 1,248 | 2,478 | 1,289 (1,476) |
| x2, average | 687 | 755 | 649 (690) |
| x2, most | 1,248 | 2,478 | 1,289 (1,476) |

A first version listed the start as the list's first entry: the fourth
recut after a start the model has not read found the list full and
resolved it in its frame, and z1's frames 52, 64 and 88 cost 2.09 times
0b37321's (10,846 against 5,196 cycles), z4's 1.67 times. With the
start as the head, z1 to z4, -map, 300 frames against 0b37321:

| Tune | Over on average | 0b37321 | Costliest frame against 0b37321 |
|---|---|---|---|
| z1 | 1,744 | 1,816 | 1.07 times |
| z2 | 1,766 | 1,729 | 1.06 times |
| z3 | 1,698 | 1,901 | 1.06 times |
| z4 | 1,389 | 1,370 | 1.06 times |

Spot checks, PCREL and -abs. On a copy with pass 3 and the first
version: x1 and x2 -map -ticked over 600 frames, as the plain player;
the two cut fixtures of a recut past a halt -map -ticked, over their
whole length; a-deferred-start-on-a-stopped-timer and
deferred-starts-between-a-cut-and-the-whole-table -map -advance. With
the start as the head: x1, x2, z1 and z4 -map -ticked over 600 frames on
a copy, and in the worktree z1 and z4 -map -ticked over their whole
length (2,000 starts read later, 498 end unread), the plain cores byte
for byte (131 compared), every buffered variant assembled, reachall
without a far reference, tails, and 0 hits in buffer.S, equates.S and
emits.S (s19/pass2v4w).

## Pass 3: the sync's first word at play

The plain player writes the row's sync length into the first word of a
handler of a target of a sync after a start since the frame before, and
also while a start is pending on the timer, FX_PENDING; the buffered
ymxr_sfirst tested the first alone (sync-copies, -map -ticked, frame 12).
Phase 1's probe read the model's FX_PENDING at the advance and broke
sync-starts. The pass reads the vector at play:

- Where the model has a start pending on the timer, ymxr_sfirst marks
  the slot, bit 0 of its address, and writes the vector, the current
  length's first word and the row's before the immediate, and aims the
  frame's call at ymxr_pfirstp, or ymxr_pfirstcp in a tune that copies
  from frame. At level 7 ymxr_ppend writes the row's word where the
  vector names this handler, the start not performed, and the current
  one otherwise. A frame without a pending start calls ymxr_pfirst or
  ymxr_pfirstc as before, at no cost.
- A place's reset of a square in a buffered core with the deferred start
  read the vector to find the square's bank (effect.S, _reset): an
  advance read Timer D's vector at that instruction in sync-starts, run
  after sync-copies in one -map -ticked run; alone it passes. Phase 1's
  probe failed on that read, and so does pass 2. The square is now in
  the model's bank, FX_BBANK, as _place reads it.
- The model's section of buffer.S (ymxr_mfol to the end of the file)
  moves before the list of recuts, ahead of ymxr_lwmap: copy.S's
  displacement to ymxr_lwmap had 116 bytes of room in the defer and copy
  core, and has 1,672 after the move.

Left on the model, as the design moves them to play with the lazy switch
of pass 4: SKEEP's running target and SBUSY's select (FX_ASEL) in the
sync, ymxr_cread's select and record in copy from frame, copy.S's pending
test, and the hook of a second arming. Each reads FX_PENDING, which the
model clears in the frame of the switch.

Checks. On a copy with pass 3 alone (s19/tree3): the eight sync tunes of
the kit -map -ticked, PCREL and -abs, play as the plain player (4,022,632
ticks, 3,148,174 syncs), sync-copies' frame 12 among them, and -map
-advance passes (the largest slot 198 bytes). In the worktree, with the
fixes of pass 2 (s19/pass3w): the plain cores byte for byte (131 compared,
0 differing), every buffered variant and both SNDH cores assembled
(17,406 and 43,510 bytes), reachall without a far reference, tails, 0
hits in the player files and 34 in test_ymxr.py; sync-copies and
sync-start-copies -map -ticked, PCREL and -abs, as the plain player
(1,117,100 ticks, 1,042,500 syncs).

## Pass 4: a recut of a source the model does not follow

Decision 20 puts correctness first: pass 4 builds the one fix of the
list that the test tunes need, and the lazy switch waits for the cost
phase (below).

Fixture 05 (cut_cases, a source that plays once under a cut, started
again by a select) failed -map -ticked at frame 13, at 0b37321 too. The
row of frame 8 resets the timer of the halted source without a start:
it resolves the start first (ECOUNT), whose halt came before the row,
FX_MARK 0, and its select restarts the timer. The plain timer runs one
tick, reads row L again and halts; the model keeps the row's select. At
frame 12 the recut found select 4 in the record and appended the writer
without a test, where the plain frame leaves the stopped timer's handler
and cut as they are, and the tick of frame 13 differed.

BTEST now appends the testing entry also where FX_MARK is 0 and the
source plays once (RR at R): the model does not follow it and does not
know its halt, so the writer reads the timer at play (ymxr_pnc,
ymxr_pxk). The test of the header costs a recut of a record without
following about 70 cycles; a followed record's costs as before.

Checks (s19/p4, s19/pass4w): fixture 05 -map -ticked, PCREL and -abs, as
the plain player; the 23 cut tunes -map -ticked (s2c/tunes, x1, x2,
s4impl/tunes3) as the plain player; in the worktree the plain cores byte
for byte, every buffered variant assembled, reachall, tails, and 0 hits
in buffer.S. The fixture's warning remains: the tune breaks a writing
rule, and the model reads 498 selects of another state than the timer's.

## Pass 5: events near the start of a frame

Pass 5 leaves the tree as it is. Decision 1's test, the wait of C and
A past its bound, is not in the tree: stage 4 left pass 4c and rule 1
unbuilt, and decision 18 replaced them. G is a figure of an ST, measured
in stage 3; in the rig the ticks fall at the model's times, G is 0, and
the rig cannot check a near-start case.

- At the resolve: with the switch as today (pass 4), a switch sets the
  frames of FX_PF's pass as at 0b37321. A resolve of a start (pass 2)
  computes the halt that 0b37321 computed in the start's pass, and a
  frame near the halt reads the record's select as at 0b37321.
- 4c (i)(a): the arming's writers (ymxr_parm, ymxr_ptail) hook the
  running handler at level 7 without testing whether the place has left
  the last row. On an ST, after a last-row tick within G before the
  arming's play call, the hook then performs the start later than the
  plain player. The test, about 40 cycles an arming, comes with decision
  1's test.

## Pass 6: the rig

Of the design's three rig items, one is new in pass 6 (patch
pass6_rig.py), and the other two are already in the rig or wait for the
lazy switch:

- A read of the model finds a resolved record, the test of lz.py: the
  rig now fails a read of a select by the frame code, outside a resolve,
  in a record whose FX_MARK is MARK_RECUTS, a list or a start the model
  has not read. The routines of the list, ymxr_bfol to ymxr_bstop, read
  the record as the list's state and are left out: ymxr_bxsel reads the
  start's select where a recut converts the head into a list (pass 2,
  v4), the one such read the check found, in y1 and y3.
- TickModel checks resolved records alone: the select check of each
  frame skips a record under MARK_RECUTS, as at 0b37321, and pass 2
  reads each resolve of a start against the rig's following.
- The switch check at the resolve waits for the lazy switch; the switch
  is in the frame of the model's pass, and the rig checks it there.

Checks on a copy (s19/p6): -map -ticked, PCREL, of the 31 fixture and
kit tunes (s4impl/fix, deferred, cuts, mapped, the four sync tunes and
s4b/cuts), and of z1, z4, y1, y3 and w1 to w3: as the plain player, and
the check finds no read. test_ymxr.py has 34 style hits, as before.

## The full check

On the worktree, 850713f with v4 and passes 4a and 6 (s19/full).

### Every event as the plain player

check.sh: the plain cores byte for byte (131 compared, 0 differing),
every buffered variant assembled (bvar, 66), reachall and tails clean,
the 68k files changed at 0 style hits and test_ymxr.py at 34. -ticked
and -advance, PCREL and -abs, play as the plain player in every group:
the 21 fixtures with -map and 15 without (6 left out without the map,
as before), the 10 kit tunes, sync-copies and sync-start-copies among
them, the 23 cut tunes with fixture 05 and x1 and x2, y1 to y6 and z1
to z4, and w1 to w3. The rig's new read check fails no run. The largest
slot is 306 bytes, cut -advance -abs, of FRAME_MAX's 1,136.

### Decision 2's bound

-split (s19/split11.sh) of the kit, the eleven tunes of ym/test,
square-sync and the two songs of ym/rhyme, F 398. Without -map the 30
tunes are within, PCREL and -abs. With -map, the mapped fixtures, the
copy and cut cases join them: 102 tunes PCREL and 103 -abs, against
0b37321 run the same way (s19/snap). The eleven are within in each run.
Left out: wrong-version, which the binder rejects, and Dopaminehufter
-map PCREL, whose plain core's init reports -1, at 0b37321 too.

Kit tunes past the bound, cycles over (allowed), the worktree against
0b37321:

| Tune, -map | Over avg | 0b37321 | Over most | 0b37321 |
|---|---|---|---|---|
| four-timers | 459 (822) | 484 | 2,362 (2,204) | 2,244 |
| mapped | 730 (971) | 709 | 3,147 (2,900) | 3,128 |
| four-timers, -abs | 460 (821) | 486 | 2,430 (2,184) | 2,313 |
| mapped, -abs | 727 (969) | 707 | 3,101 (2,899) | 3,088 |
| counted, -abs | 601 (846) | 614 | 2,785 (2,676) | 2,763 |
| voices, -abs | 470 (774) | 482 | 3,797 (3,436) | 3,668 |
| copy-from-frame, -abs | 1,222 (1,207) | 1,203 | 1,957 (2,284) | 1,957 |

Each was past at 0b37321 too, except copy-from-frame -abs: 15 cycles
past its average, where 0b37321 was 4 within it. The fixtures past are
the ones past at 0b37321, less sources-that-play-once-on-seven (908 over
on average, at 900 allowed, now 821); the two cut tunes with a recut
while pending remain at 12,954 and 13,690 over at most (allowed 4,660
and 5,287), the cut entries of the cost phase.

Other changes of 20 cycles or more in a kit tune's average: cut 517 to
601, sync-copies 419 to 511, sync-start-copies 721 to 810, sync-starts
747 to 818, sync-volume 479 to 520, claims 903 to 922, cuts 829 to 861,
sync-heads and sync-targets about 30 more; turrican 584 to 519, preempt
603 to 573, four-timers 484 to 459. At most: sync-starts 2,307 to
1,678, Dopaminehufter -abs 1,965 to 1,395, preempt 1,035 to 1,178.

### The tunes of single events

split.sh, -map, over the plain call (allowed), the worktree against
pass 1, whose costs are 0b37321's:

- x1 and x2 within: 591 and 637 over on average (684 and 692), about
  1,250 at most (1,480); -abs 602 and 649, about 1,290 (1,476).
- z1 to z4 past, as at 0b37321: over on average 1,745, 1,766, 1,699 and
  1,388 against 1,833, 1,736, 1,911 and 1,381; at most z1 7,738 against
  7,154, z3 2,946 against 4,994, z4 4,850 against 4,904. -abs alike.
- The deferred fixtures with -map: the set past the bound is pass 1's,
  plus a-remap-before-the-switch-a-retune-after-it on average, 703
  (693). Three rose at most in pass 2, where the arming's frame
  resolves a start: remaps-between-the-identity-and-a-transformation
  4,744 to 7,386 (3,313), a frame 1.22 times pass 1's;
  a-remap-before-the-switch 2,746 to 4,046 (2,146), 1.18 times;
  a-square-after-a-fall 2,318 to 2,736 (1,683). Without -map as pass 1,
  within 10 cycles.

lz.py (lzall.sh) as after pass 2: V1 to V8 within their average (V8 761
at 763), four-timers, V9, the gap, Hydrophobic Sealant and square-sync
within, Dopaminehufter -abs 685 (920) and 2,190 at most (2,565).

## For the cost phase

Figures from lazy-events.md, measured at f30f521 and 0243bd7. Each item
saves cost and keeps the plain player's events; today's switch plays
correctly, its prediction in the pass after the arming and the switch at
the FX_PF event, so FX_PENDING is exact in every frame.

- The lazy switch: no pass after an arming and FX_PF no event; the
  switch resolves at a read, or in the next advance whose frame has no
  arming, start or recut. A deferred start's switch pass costs 1,422 to
  2,394 cycles, about 500 of them the scan, and its halt pass 450 to
  1,180.
- The reads of FX_PENDING or FX_ASEL that move to play, or resolve the
  switch first, once the switch is lazy: sync.S, SKEEP, SBUSY and the
  row's length of a sync's first word near line 1773; copy.S, the test
  of a pending start near line 531; play.S, ymxr_cread; cut.S, the four
  tests near lines 677, 926, 1067 and 1083; lookup_remap.S, FX_LOK near
  line 170 and ymxr_rehook; deferred.S, the second arming's hook,
  ymxr_belock and ymxr_brehook; effect.S, _check, _drop and _retune;
  buffer.S, ymxr_brecut's test, ymxr_bkbank and ymxr_bkzero. Twenty in
  all.
- Cut entries while pending: a recut or remap while a start is pending
  appends a cut entry instead of running ymxr_mpf twice (ymxr_bxrecut).
  The cut tunes' frame 3 ran ymxr_mpf six times, 14,248 and 13,584 over
  (allowed 5,287 and 4,660); with cut entries about 4,400 and 3,550.
- The compare at a second arming: before the first's switch resolves,
  the first's switch tick, AO + J T, against the second's play call,
  (a - AS) L, two products, about 250 cycles against 830.
- The arming as an XC_ARM entry of the record's list, which ymxr_bres
  resolves with ymxr_mpf and ymxr_mperf, instead of an arming that ends
  the list: the structure the four items above need.
