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
  after it. A start on a running timer now becomes a list where the
  recut joins it, the design's head as a list (ymxr_bxsel): its first
  entry is the start's cut in frame s, FX_FSTART s + 1 and FX_FROM the
  first row, under the tests of a recut that joins a list (BXROOM).
  ymxr_bres computes T for that entry as ymxr_mone computes it under
  FX_KEY, and writes FX_XR and FPH as ymxr_bfol writes them for a first
  entry. A start on a stopped timer, after the timer's reset, 65,536
  frames or more back or of another source resolves as before.
- The recut is the list's second entry, so its writer reads the timer at
  play (BTEST), about 300 cycles a testing entry. ymxr_btest reads the
  test's values from a table of the four timers, and ymxr_bkc writes the
  length of its values as a constant, 14 bytes PCREL and 20 with -abs,
  as ymxr_pnc1 reads them, without BTLEN. A recut through ymxr_bkc
  without a testing entry costs 38 cycles less too.

Over, -map -split, PCREL (allowed):

| Tune | 0b37321 | Pass 2 | Fixed |
|---|---|---|---|
| x1, average | 635 | 697 | 585 (684) |
| x1, most | 1,209 | 2,438 | 1,241 (1,480) |
| x2, average | 676 | 743 | 632 (691) |
| x2, most | 1,209 | 2,438 | 1,241 (1,480) |

With -abs:

| Tune | 0b37321 | Pass 2 | Fixed |
|---|---|---|---|
| x1, average | 645 | 708 | 596 (683) |
| x1, most | 1,248 | 2,478 | 1,283 (1,476) |
| x2, average | 687 | 755 | 642 (690) |
| x2, most | 1,248 | 2,478 | 1,283 (1,476) |

Per frame of x1, against 0b37321: the recut's frame is 1,302 over
against 850, and the frames after a start, where 0b37321's model read
it, are 398 against 1,062 and 780.

The start's entry is one of the list's XN_MOST entries, so the fourth
recut after a start the model has not read finds the list full and
resolves it in its frame. z1 to z4, -map, 300 frames against 0b37321,
over on average and the costliest frame against 0b37321's:

| Tune | Over on average | 0b37321 | Costliest frame, cycles | 0b37321 |
|---|---|---|---|---|
| z1 | 1,593 | 1,816 | 10,846 | 5,196 |
| z2 | 1,869 | 1,729 | 6,558 | 5,692 |
| z3 | 1,885 | 1,901 | 8,490 | 6,816 |
| z4 | 1,710 | 1,370 | 8,644 | 5,182 |

z1's frames 52, 64 and 88 are 2.09 times 0b37321's: two resolves of a
full list in one frame, about 3,000 cycles each, where 0b37321 added
both recuts to their lists. A start as the list's head, FX_XN XN_LIST
plus the entries and FX_XR its cut, keeps four entries for the recuts
(s19/tmp/pass2e_68k_v4.py, not built).

Spot checks on a copy with pass 3 (s19/tree4), the worktree after it:
x1 and x2 -map -ticked over 600 frames, PCREL and -abs, as the plain
player (200 starts read later, 196 end unread); the two cut fixtures of
a recut past a halt -map -ticked, over their whole length;
a-deferred-start-on-a-stopped-timer and
deferred-starts-between-a-cut-and-the-whole-table -map -advance; the
nine variants assembled, the plain one byte for byte; reachall; tails.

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
