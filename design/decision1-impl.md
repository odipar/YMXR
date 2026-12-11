# Decision 1 of odipar/YMXR#473: an event near the start of a frame

Rewritten on 11 December from the notes of the session, after the
scratchpad was lost in a reboot. The worktree ~/git/YMXR-473 equals
snapshot 867626a (branch buffered-473-wip) plus the edits below; the
plain player is 2628548 (branch buffered-473). Helper scripts are in d1.

## Design

Decision 1 is C, with A past its bound. Where the model puts an event (a
deferred start's switch, or the halt of a source that plays once) within
G MFP cycles of a frame's start, the advance counts it as before the
frame, and the frame gets a test of the event. Where the tick has not
yet performed the event, the play call repeats the test with interrupts
at the host's level until the tick performs it. Where the tick cannot
fire during the play call, or past the core's bound, the play call
performs the event itself (A).

### G

G is a figure of each tune, in MFP cycles: the word at 22 of the ring's
header, which grows to 24 bytes in stage 5 (decisions 11 and 16): 0 the
ring, 4 its size, 8 the read index, 10 the write index, 12 busy, 16 L in
cycles, 20 L's fraction, 22 G. G 0 turns decision 1 off, and every path
is as at 867626a. ymxr_minit reads G, up to 32,767, and computes the
wait's bound WS_GB: 2G and a tick's 75, up to 65,535 MFP cycles, at 6.75
MFP cycles a pass of the shorter loop, (min(2G + 75, 65,535) x 9,710) >>
16 by mulu. The tools write the header later; the rig writes it under
-near.

### The model's rule

An event D cycles past the play call of base frame s, q = D / L rounded
down (ymxr_mqn, then ymxr_mnear):

- q 1 or more and D - qL at most G: the event comes within G after frame
  s + q's call and counts as before it. Its frame is s + q, with a test.
- (q + 1)L - D at most G: the event comes within G before frame s + q +
  1's call. Its frame is s + q + 1, with a test.
- Otherwise its frame is s + q + 1, as now, without a test.

Where q is past a word, or G is 0, the rule is off. The halt sites:
ymxr_mone, ymxr_mscan's halt, ymxr_mperf, and with the lookup ymxr_bres
(.got, .fol, .ended). The switch sites: ymxr_mpf, ymxr_mpfs and
ymxr_mperf. A near halt sets bit e of WS_NEARH and a near switch bit e
of WS_NEARS, e the record's effect; the pass that prepares the event's
frame moves the bit to WS_NEARM (ymxr_mhnow for a halt, ymxr_mperf for
a switch), and a pass after that frame clears it.

### Where the test goes

At the frame's head (main's answer 2): C executes the frame after the
tick. The first bit of WS_NEARM in a frame (ymxr_bnset) writes a bra.w
(ymxr_bnbra) over the frame's last instruction (play.S, ymxr_clpast) to
ymxr_bnmove. ymxr_bnmove moves the frame's code up 6 bytes a test and
writes the tests at its head, the switches first: the call of
ymxr_pnswitch or ymxr_pnhalt through a4 and the effect's offset, e x 8,
in ymxr_pntab. It clears WS_NEARM, writes ymxr_clpast back and continues
there. FX_NEAR, 8 tests of 6 bytes, is in FRAME_MAX.

### The play call's test and the wait

- ymxr_pnhalt: the halt is performed where the timer's select bits in
  its control register are 0.
- ymxr_pnswitch: the switch is performed where the timer's vector is the
  installer's (INST_VEC).

Where the test is met the call returns. Otherwise ymxr_pnfire: the tick
cannot fire where the SR's level is 6 or more, or where VR bit 3 is set
and an in-service bit (ISRA and ISRB by movep) at or above the timer's
channel is set. Where it can fire, WS_NWAIT + 1 and the wait: up to
WS_GB passes of the test (ymxr_pnhw, 22 cycles a pass; ymxr_pnsw, 24).
Past the bound, or where the tick cannot fire: A (ymxr_pnact).

ymxr_pntab, 8 bytes an effect: the IPR's address, the byte that drops
the timer's pending bit, the byte of the other bits, the data register,
the ISR mask.

| effect | IPR | drop | keep | data | ISR mask |
|---|---|---|---|---|---|
| A | $FA0B | $DF | $F0 | $FA1F | $E000 |
| D | $FA0D | $EF | $F0 | $FA25 | $FFF0 |
| B | $FA0B | $FE | $F0 | $FA21 | $FF00 |
| C | $FA0D | $DF | $0F | $FA23 | $FFE0 |

### The arming, 4c (i)(a)

The arming's writers hook the running handler at level 7 without a test
of whether the last-row tick has come. After a last-row tick within G
before the arming's play call, the hook then performs the start later
than the plain player (stage19-impl.md, pass 5). With G not 0, after the
first arming's hook (deferred.S), ymxr_bnarm computes the switch at
once: ymxr_mpf with n = a + 1, WS_ARMN 1, its search from G before frame
a's call. Where the last-row tick comes within G of that call, the
switch counts at frame a + 1 (WS_ARMN 2) and the arming's tail is
ymxr_ptailn: the tail call's target written over ymxr_ptail's, 24 bytes
before a6, and the effect's offset and a threshold (WS_ARMT) appended.

At play, at level 7, ymxr_ptailn reads the running timer's count c.
Where c - 1, as an unsigned byte, is the threshold or more, the tick has
come: WS_NARM + 1, and ymxr_pstart makes the installer's writes (where
INST_SKIP is a nop, the stop and the drop of the pending bit; the count,
the vector, the select). Otherwise it writes the hook as ymxr_ptail.

### A start in a frame that waited

The frame's writes, its starts included, come at the end of the wait, up
to 2G after f L. A timer started there runs late against the model by as
much, so its later events can lie up to 2G outside the band of G.
Decision 1 bounds the outcome of the waiting frame; for later frames the
rig measures and records what happens, without widening the band.

### The rig mode

`-near[G]` with -ticked, G 1 to 32,767, 2,048 by default:

- The header's word at 22 is G. The play calls come at f L; the ticks
  come from Timers as now, driven by the plain player's writes.
- A frame whose code begins with a test: the buffered call runs first
  and stops at the wait loop (ymxr_pnhw, ymxr_pnsw); the rig fires the
  soonest tick within 2G, on both machines, while the loop runs. The
  plain machine's call comes after the last tick fired, the plain player
  for a VBL up to 2G later, and the frame's MFP writes apply at that
  time. The frames compare as before.
- Ticks within G before a frame's start fire before both calls, and the
  test is met at once: both sides. `-nearj` places the odd frames' calls
  late, so a tick the model counts before a frame can also fall inside
  its call; calls are kept on time where an arming's hook needs it.
- The wait ends: the core's counts of waits and acts are the rig's, and
  A's count is 0 under -near and -nearj.
- `-neara`: every second wait the rig leaves the tick to A; the loop runs
  to its bound and A performs the event. One call at level 6 for a frame
  with an acting test: A at once, the bound not run.
- The ISR registers read 0 on the buffered machine (the rig's MFP keeps
  the last byte written); the play call's SR is below 6.
- TickModel applies the same near rule to the halt and the switch it
  checks (NearModel).

### Cost per frame (the design's estimates)

| frame | advance | play call |
|---|--:|--:|
| no near event, G 0 | as now | as now |
| no near event, G not 0 | a remainder compare a halt or switch computed, about 40 to 80 | as now |
| near event, tick already performed | the code's move, about 6 a byte (a 400-byte frame 2,400) | about 60 a test |
| near event, the wait | as above | about 60, and up to 2G at 3.3 cycles an MFP cycle |
| near event, A | as above | the bound's wait, then about 150 |
| arming, G not 0 | the switch's computation, 1,400 to 2,400, and 40 | about 40 |

A frame has a near event with chance about 2G over L for each event it
reads: 0.4% at G 100, 2% at 506.

## Questions sent to main

1. The arming: compute the switch at the arming where G is not 0?
2. The test at the frame's head (the code moved at the frame's end), or
   inline at the resolve?
3. A start in a frame that waited: measure only?

## Main's answers (the approval)

1. The arming's test: yes, under decision 20. Record the arming frame's
   cost with G not 0 on the deferred tunes; moving it later goes on
   stage19-impl.md's cost-phase list. With G 0 every path stays as now:
   the -ticked runs without -near match 867626a.
2. The test at the frame's head.
3. The late starts: measured and recorded; the -near runs include cases
   where a later event of that timer falls outside the band.
4. A performs the event as the tick does, the tick's two PSG writes
   included (the target's select and the marker byte); -neara compares
   against the plain player without the "less the tick's two PSG writes"
   exception.

Scope as designed; spot checks while building; the full check at the
end (s19/check.sh d1, plus -near, -nearj and -neara on the deferred and
cut tunes and the kit).

## Changes against the design

- A is a tick made by the play call: at level 7 the test again, the
  timer's pending bit dropped, and the running handler run through the
  vector with a pushed exception frame, up to 4 times until the test is
  met (ymxr_pnact). It makes the tick's PSG writes, the halt or the
  installer, the end of interrupt and any callback.
- The arming's test reads the running timer's count rather than the
  place. ymxr_mpf at the arming starts its search G before the call only
  where T - P' is G or more (P' the running prescaler); otherwise
  WS_ARMN is 3 and the hook is written as now, with the plain search.
  Where the tick comes before the call, the threshold is 0 and the
  start is made at play; the model's PD is 0. Where it comes up to G
  after the call, the threshold is PD over P' rounded up (divu, at the
  arming only) and the model's PD is the tick's: at a call up to G late
  a count above the threshold finds the tick come, as T - P' is G or
  more. The first build used a threshold of half the count, or 0 where T
  is at most 4G, and failed the -near12800 run of deferred.ymxr (step 3).
- The arming's switch: ymxr_mpf at the arming (ymxr_bnarm); mpf's slow
  path (ymxr_mpfs) keeps the plain search, so the hook is written as now
  there.
- Not covered: a replacement arming (the hook stays); a recut or a remap
  in the arming's row after the arming, which the switch computed at the
  arming does not read; an arming where T - P' is below G (the hook as
  now).

## Build log

1. Core, 11 December. equates.S: BF_G 44 to BF_ARMT 55 (G, the bound,
   NEARM, NEARH, NEARS, the three counts, ARMN, ARMT), BF_RING 56,
   FX_ARM + 4, FX_NEAR 48 in FRAME_MAX. buffer.S: ymxr_ptailn and
   ymxr_pstart (DEFER), ymxr_pnswitch (DEFER), ymxr_pnhalt, ymxr_pnfire,
   ymxr_pnact, ymxr_pntest, ymxr_pntab; ymxr_mnear, ymxr_mqn, ymxr_meff,
   ymxr_mhset, ymxr_msset, ymxr_mhnow, ymxr_mnow, ymxr_bnset,
   ymxr_bnmove, ymxr_bnend, ymxr_bnarm (DEFER), after the DEFER block of
   the model; G and the bound in ymxr_minit; the near rule in ymxr_mone,
   ymxr_mscan's halt, ymxr_mperf (the switch's test and the halt),
   ymxr_mpf and ymxr_mpfs, ymxr_bres (.got, .fol, .ended). play.S:
   ymxr_bnbra and the bra.w range check. deferred.S: ymxr_bnarm after the
   first arming's hook where G is not 0. Spot checks: bvar 0 failing;
   cores473 131 compared, 0 differing; reachall clean; tails as s19
   (mapdefabs buf tail 19818, plain 19822); -map -ticked deferred.ymxr
   and 01-cut.ymxr at G 0 pass (1,706,884 ticks).
2. The rig, test_ymxr.py: -near[j|a][G] (NEAR), Machine's stops and
   go_on, isr_zero, Timers.soonest and fire_soonest, TickModel.halt_frame and
   edge at its four sites, ring_header's G, Advances.ends, NearModel and
   near_runs. The -near runs of deferred.ymxr passed with 0 waits and 0
   tested armings at G 2,048 and 200.
3. Debugging, 11 December. G reaches the core (WS_G and the header's word
   at 22 agree; the bound 617 at G 2,048). At G 8,192 deferred.ymxr's 64
   starts and 28 switches give 7 near halts, each tested at a frame's
   head and met at the call, and 14 tested armings. The multiset compare
   of a start made at play compared the data registers and the vectors:
   a data register reads the timer's count, and the two cores have their
   handlers at other addresses; it compares the control registers now.
   The arming's threshold failed at G 12,800 (T 40,000, at most 4G:
   made at play while the plain player's tick had not come) and was
   reworked as above. Spot checks after: -ticked -near12800 of
   deferred.ymxr and plays-once.ymxr, -map -ticked -near12800 and
   -near2048 of deferred.ymxr pass; 28 armings with a count test, 14
   starts made at play. Main's checks of the worktree after the reboot:
   cores473 131 compared, 0 differing; reachall clean; tails as before;
   -map -ticked -frames200 deferred.ymxr passes.
4. Coverage so far: 0 waits in every run. With the lookup a halt
   resolves at the first read of the select that sets later frames
   (decision 19), in 05-a-source-that-plays-once 7 frames after the halt
   (ymxr_mhnow at -7), so the halt's test comes only where that read is
   in the halt's frame. x1's source that plays once under a mapping is
   not followed (FX_MARK 0): the frame code reads the select at play, and
   that read needs no test.
5. The rig after the reboot. near_runs read d4 at a wait without the
   name's import. Unicorn's 68000 raises an exception on an rte inside a
   call (A runs the handler through ymxr_pnact): Machine makes such an
   rte (rte_call, set for the buffered machine of a -near run). Three
   names of the rig that the style check strikes are renamed (kept_tick,
   armt, Timers.fire_soonest): test_ymxr.py at 34 hits, as 867626a.
6. The fix set without the lookup, G 2,048 and 8,192: in
   a-square-after-a-fall frame 1 waited to the bound. Without the lookup
   ymxr_mlater, after a start's halt later than frame n, returned
   through a4, which ymxr_mfol sets to ymxr_mnow for the halt in frame
   n: the near halt's test went into frame n. ymxr_mlater now goes to
   the advance at once, and ymxr_mnow tests WS_NEARH before the call.
   Spot checks: bvar 0 failing; cores473 131 compared, 0 differing;
   reachall clean; tails as before.
7. -neara on the fix set: A's drop of the latched tick (ymxr_pnact) is
   an MFP write that a tick through the interrupt does not show, since
   the MFP clears the pending bit at the acknowledge. buffer.S labels the
   write ymxr_pndrop (no byte changes), and the rig leaves the writes
   there out of the compare. The tick's PSG writes and the handler's
   writes are compared as they come, without exception (main's answer 4).
8. Late starts. Fixtures in d1/tunes (d1/mknear.py): a fall at 200 by
   200 halts 640,000 cycles after its start, 1,024 past the play call 13
   frames on, so frame 13 tests the halt and waits; a fall started on
   another timer in frame 13, the same timer started again there, and a
   square deferred after a fall started there. The rig counts a near halt
   of a late start more than G after its frame's call. At G 1,536 each of
   the 600 halts of a late start is past the band of G, and each is
   inside its frame and its wait (the bound 2G + 75): the frames play as
   the plain player for a VBL up to 2G later.
9. The arming's cost (d1/armcost.sh, the ticks at the timers' times,
   300 frames). The arming's advance with G 2,048 or 8,192 costs 430 to
   2,490 cycles more than at G 0, where it costs 2,744 to 5,024
   (deferred.ymxr 20 armings, a-fall-after-a-loop 13,
   two-timers-one-deferred-start-each 26). The switch's later pass costs
   up to 1,314 less in 7 of deferred.ymxr's frames. A play call with a
   halt's test met at once costs 130 cycles more; one whose count's test
   makes the start at play 484 more than ymxr_ptail. The design's
   estimates were 1,400 to 2,400, about 60 and about 40. Moving the
   switch's computation later is on stage19-impl.md's cost-phase list.
10. The kit at G 2,048: sync.ymxr, sync-copies.ymxr and
    sync-start-copies.ymxr failed at frame 0 on copy from frame. near_runs
    read the copy's state with the symbols of the run's first builds; a
    tune that defers or copies has a pair of other builds. near_runs now
    reads each pair's builds, as ticked_runs does; sync.ymxr and
    sync-copies.ymxr pass 40 frames. near_runs does not compare the
    gaps of a sync (ticked_runs does, at G 0): a test comes before the
    frame's writes, and a wait moves them together.

## Results of the -near runs

| run | tunes | ticks | waits | left to A | level 6 | count's tests | starts at play | result |
|---|--:|--:|--:|--:|--:|--:|--:|---|
| fix -near2048 | 15 (6 left out) | 108,384 | 250 | 0 | 0 | 0 | 0 | pass |
| fix -near8192 | 15 (6 left out) | 108,134 | 250 | 0 | 0 | 376 | 376 | pass |
| fix -nearj2048 | 15 (6 left out) | 108,384 | 250 | 0 | 0 | 0 | 0 | pass |
| fix -neara2048 | 15 (6 left out) | 108,384 | 248 | 124 | 2 | 0 | 0 | pass |
| fixmap -near2048 | 21 | 219,634 | 1,500 | 0 | 0 | 250 | 0 | pass |
| cut -near2048 (without y1 to y6) | 17 | 2,735,134 | 0 | 0 | 0 | 0 | 0 | pass |
| d1/tunes -near2048 | 3 | 21,718 | 1,050 | 0 | 0 | 0 | 0 | pass |
| d1/tunes -neara2048 | 3 | 21,718 | 1,044 | 520 | 6 | 0 | 0 | pass |
| d1/tunes -near1536 | 3 | 21,718 | 1,050 | 0 | 0 | 0 | 0 | pass |
| d1/tunes -nearj1536 | 3 | 21,718 | 1,050 | 0 | 0 | 0 | 0 | pass |
| d1/tunes -map -near2048 | 3 | 21,568 | 150 | 0 | 0 | 0 | 0 | pass |
| fixmap -near8192 | 21 | 219,384 | 1,750 | 0 | 0 | 376 | 376 | pass |
| fixmap -nearj2048 | 21 | 219,634 | 1,500 | 0 | 0 | 250 | 0 | pass |
| fixmap -neara2048 | 21 | 219,634 | 1,488 | 744 | 8 | 250 | 0 | pass |
| cut -near8192 | 23 | 2,789,134 | 0 | 0 | 0 | 0 | 0 | pass |
| cut -nearj2048 | 23 | 2,792,400 | 0 | 0 | 0 | 0 | 0 | pass |
| cut -neara2048 | 23 | 2,789,134 | 0 | 0 | 0 | 0 | 0 | pass |
| kit -near2048 | 6 | 3,255,804 | 0 | 0 | 0 | 0 | 0 | pass |
| kit -nearj2048 | 6 | 3,254,750 | 0 | 0 | 0 | 0 | 0 | pass |
| kit -neara2048 | 6 | 3,255,804 | 0 | 0 | 0 | 0 | 0 | pass |

The fix set runs without the lookup, fixmap and the cut set and the kit
with it; the cut set is s2c/tunes, x1, x2 and y1 to y6 (rap/tunes/s2c3,
the maker of s4impl/tunes3), the kit the six kit tunes (s4b/cuts was not
restored). -nearj2048 kept 2,876 calls on time on fixmap and 976 on the
kit. With the lookup a halt resolves at a read of the select, and the
cut set and the kit have no read in a near halt's frame: 0 waits there,
at G 8,192 too. The fix set and fixmap have the waits, A, level 6 and
the count's test that makes the start at play.

-nearj2048 on the fix set kept 2,376 calls on time for an arming's hook.
The d1/tunes runs have 600 halts of a late start; at G 1,536 each is
more than G after its frame's call and inside the frame and its wait.

## The full check

d1/check.sh d1 and then d1/check2.sh, logs in s19/d1: s19/check.sh with
one rig run at a time (two once the kit study ended), y1 to y6 from
rap/tunes/s2c3 for s4impl/tunes3, and without s4b/cuts, the lz runs of
lazy/tunes, the -split runs (main: the cost phase) and the 867626a kit
run (main: the four G 0 counts match). Static checks: cores473 131
compared, 0 differing; bvar 0 failing; reachall clean; tails as before
(mapdefabs buffered 19,818, plain 19,822); style 0 hits in the 68k
files, 34 in test_ymxr.py. The G 0 -ticked runs, PCREL and -abs, match
867626a: cut 23 tunes and 2,789,134 ticks, fix 15 tunes (6 left out) and
108,384, fixmap 21 tunes and 219,634, the kit 6 tunes, 3,255,804 ticks
and 1,538,750 syncs. The -advance runs of the four sets pass, PCREL and
-abs; y1 to y6 and z1 to z4 pass -ticked (121,500 ticks) and -advance,
and w1 to w3 -ticked (58,426 ticks) and -advance, PCREL and -abs
(s19/d1/mchk-summary.txt and the logs beside it).

lz.py (d1/lzsome.sh), over the plain call against decision 2's
allowance: four-timers and V9 489 on average (836) and 2,006 at most
(2,153); the gap 481 (637) and 992 (1,277); V1 to V7 660 to 721 on
average (749 to 761) and 1,328 at most (1,880); V8 764 on average
against 763, where decision 19's pass 2 measured 761 (stage19-impl.md),
and 1,328 at most. -abs within 7 cycles of PCREL. The 3 cycles are of
the order of the tests of G that run at G 0, below decision 21's
interest.

## -split at G 512 (decision 2)

test_ymxr.py reads -near with -split too (main's request), and the
rig's machines then make an rte inside a call. -split runs with -near: G goes into the header and the run fires no
tick, so a test whose event is to come would wait to the bound; the play
call's figures are the same at G 0 and at G 512, so none waited. -map,
PCREL, deferred.ymxr and four-timers; the over is the advance and the
play call less the plain call, F 398 cycles.

| tune | G | over on average | bound on average (F + 25%) | over at most | bound at most (F + 40%) |
|---|--:|--:|--:|--:|--:|
| deferred.ymxr | 0 | 639 | 727 | 1,299 | 1,996 |
| deferred.ymxr | 512 | 715 | 727 | 3,808 | 1,996 |
| four-timers | 0 | 459 | 822 | 2,362 | 2,204 |
| four-timers | 512 | 459 | 822 | 2,362 | 2,204 |

At G 512 deferred.ymxr's most costly advance is an arming's, 7,026
cycles against 4,516 at G 0: the switch computed at the arming puts the
tune 1,812 cycles past the bound at most, and 12 inside it on average.
four-timers has no deferred start and is past the bound at most at G 0
as well.
