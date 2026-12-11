# Stage 4 of odipar/YMXR#473: implementation, passes 4a and 4b without the lookup

Uncommitted in ~/git/YMXR-473 (8f0f4b8's tree plus this pass). Stopped at
4b: the buffered core with YMXR_DEFER and without YMXR_MAP plays every
deferred tune it runs as the plain player, -ticked and -advance, PCREL and
-abs, but -split is past decision 2's bound on 12 of 15 deferred tunes.
Not done: the arming of the lookup and of cuts (the core with -map), 4c
(events near a frame's start), fixture 05 and rule 1.

## In the tree

- Rig (test_ymxr.py, 34 style hits): a tune with bit 4 plays without -map
  on the two YMXR_DEFER cores (deferring_builds) and is left out with -map
  (BUFFERED_DEFER). TickModel pauses an effect's checks at a deferred
  start and, on a defer core, hooks each installer: a switch in frame f
  requires the head of frame f + 1 to have FX_PENDING 0 and FX_PF f + 1.
  -advance plays the buffered frame first, then before the plain call runs
  the plain installer (spare vector $3FC) where the plain core has a start
  pending and the model switches in that frame, and stops a plain timer
  the model has stopped.
- Arming at the advance (deferred.S, buffered ymxr_arm): `jsr ymxr_parm`
  and the vector, the start's writer aimed at the bank FX_BBANK does not
  name (ymxr_pga, ymxr_ps0, ymxr_pone, or widestart into the mirror with
  ymxr_pwa for the place), then ymxr_ptail: the installer's count, select
  and skip, and at the first arming the hook (ymxr_bhook, ymxr_bhooks).
  A replacement reuses the hook; a drop is `jsr ymxr_pdrop`.
- Model (buffer.S): the anchor of rule 4 (FX_ANCHOR) set by ymxr_banchor
  at a start with bits 7, 6 and 5, cleared by a new count (ANEW) or a
  stop; ymxr_mpf in the pass after the arming ($80 to $FF with FX_PF, or
  $FE); ymxr_mperf in the pass of frame FX_PF: ymxr_take, the new anchor,
  and the halt of a source that plays once (FX_MARK 1).
- Deviation from decision 3: ymxr_take runs in the pass of frame FX_PF,
  not at the next row that reads the record. Every row reads the same
  record; FX_PENDING has no value 1.
- Stop: UNHOOK calls ymxr_bunhook, which writes INST_BACKW back where the
  hook site still has the window's branch (FX_HOOKW); init points each
  INST_BACKA at the INST_BACKW word of the same installer.
- FRAME_MAX: FX_ARM (86 bytes) checked against FX_LONGEST, FX_DROP (8)
  added: 548 bytes without the lookup, 516 before.
- switches.S: an error for YMXR_BUFFERED with YMXR_MAP and YMXR_DEFER.

## Checks

- cores473: compared 131, differing or failing 0.
- bvar: 48 library variants and 2 SNDH cores assemble, 16 of them
  buf-defer (22,514 bytes PCREL, 22,484 -abs); tail.py bad 0 (map cores).
- The 20 cases and the kit's deferred.ymxr without -map (6 cases are
  lookup cases, left out): -ticked PCREL and -abs, 108,384 ticks, each
  frame and tick as the plain player, 5,128 deferred starts, 3,752
  switches in the model's frame; -advance PCREL and -abs pass, largest
  slot 114 and 120 bytes.
- Stage 2d's checks (s2d.sh) as before: square-sync and six sync tunes
  -ticked and -advance, PCREL and -abs, pass; sync-copies and
  sync-start-copies are left out under -map, as before.
- Pass 3f's spots (spots3f.sh), 28 runs, all pass.

## -split, decision 2's bound (PCREL; -abs within 50 cycles)

Within: a-deferred-start-on-a-stopped-timer, a-retune-before-the-switch,
a-stop-before-the-switch. Past, over at most against F + 40%: the falls
after a loop 1,790 to 2,034 against 1,515 to 1,580; after one row 2,190
against 1,540; square after a fall 2,326 against 1,521; start before the
switch 2,522 against 1,529; second start 2,860 against 1,581; two timers
2,864 against 1,950 (and 846 on average against 701); deferred.ymxr 1,866
against 1,856. Three tunes past on average alone, by 12 to 69 cycles.

Where the cycles go (a-fall-after-a-loop): the arming frame, advance
3,354 and play 778 against the plain 2,792, within the bound; the next
frame, advance 4,388 against 912 without a pass: the pass about 570, and
ymxr_mpf with ymxr_mperf about 2,900 (two divisions, four
multiplications, ymxr_mend twice), both in one pass where the switch
comes before the next play call. A rewrite with one-step divisions and
multiplications cut that frame from 5,466. The design estimated 600 to
1,000 and 450. Two timers arming in adjacent frames add two such passes.

## Options

1. Follow the switched source's halt in a later pass (saves about 700 in
   the switch's pass).
2. Repeated subtraction for k and q where they are below 4 (about 200).
