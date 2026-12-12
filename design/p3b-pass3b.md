# Pass 3b: following the gap and a timer change without a start

#473, 0.39.0. The rows the rig left to pass 3b, and the rule following
uses for each.

## The rows

A row of pass 3b is a row of effect e in frame r, a row the rig counts
as left to pass 3b before this pass:

- the gap: a start of a source that plays once whose control byte is
  unset or has bit 6 or bit 5 clear, other than a deferred start;
- a timer change without a start: a row that leaves the source column
  unset, on an effect whose last start is of a source that plays once
  or of source 0, and that sets the control column, a count of 1 to
  255, or the cut column (other than a recut alone of a followed
  source, which rule 2 of stage 2c and decision 18 refollow).

The scan of the kit, the fix set, z1 to z4 and p1 to p14 (`-map
-ticked`, 600 frames) finds three such rows, 50 times each: z3 (control
byte C7 without a start: the timer's reset, the place continues), p9
(A7 without a start: the place's reset, the timer continues) and p10
(a start of the gap, C7 and a count: the timer's reset, the place
continues from the source before).

## The timer as following counts it

The timers count as decision 9 has them: a select written to a running
timer keeps its count, and its phase scales by the new prescaler over the
old; a count written to a running timer reloads at the next timeout; a
stop leaves the main counter at the time to the next tick in periods of
the prescaler, rounded up, at least 1; a halt at a tick leaves the count;
a count written to a stopped timer loads it; a select written to a
stopped timer starts it, its first tick the prescaler times the main
counter on.

A followed timer is one of three:

- counting: tick i, from 1 on, comes O + i T after the play call of
  frame a, T the prescaler times the count; tick 1 reads row P, and tick
  J reads the row that stops the timer and halts it. A tick at a play
  call comes after it. The halt is in frame a + 1 + q, q (O + J T) over
  L rounded down, by the near rule where G is not 0 (decision 1).
- halted: tick J halted the timer; the place is the row that stops it,
  P + J - 1, and the main counter the count.
- stopped by a row: the main counter c and the place p.

The row that stops the timer from place p: under a running cut 1 to 127
and a handler of shape 4 to 10, the cut's last row L; otherwise R - 1,
R the source's rows.

## The rule at a row of pass 3b

At the row, frame r, before the row writes the timer:

1. Where the record lists recuts or a start the model has not read, the
   list resolves for frame r (ymxr_bres).
2. The timer at frame r's play call. Counting: k the ticks before the
   play call, the i of 1 or more with O + i T before (r - a) L. Where k
   is J or more the timer is halted. Otherwise the next tick comes phi
   after the play call, phi = O + (k + 1) T - (r - a) L, 0 <= phi < T
   where k is 1 or more, and reads row p = P + k. phi is in MFP cycles
   and 1/65,536 of a cycle.
3. The row writes the timer in the order of SPEC.md 4.3:
   - a stop, source 0: a counting timer stops, c = phi over the old
     prescaler rounded up, at least 1; the place stays;
   - the timer's reset, the control column with bit 6: the count, then
     the select; a select other than 0 counts from frame r, the first
     tick T after the play call; select 0 leaves the timer stopped with
     c the count;
   - a select without the reset: on a counting timer a select of 0
     stops it as a stop does; the same select leaves phi; another
     select scales phi by the new prescaler over the old. On a stopped
     timer a select other than 0 starts it, the first tick the new
     prescaler times c on, c the count where the row writes a count;
   - a count without a select: on a counting timer the tick at phi
     comes, and T is the prescaler times the new count after it; on a
     stopped timer c is the count.
4. The place: at a start of a source that plays once the place is its
   row modulo R of the new source, and row F of the cut where that row
   is outside it, or row F where the control column has bit 5; at a row
   without a start and with bit 5 it is row F of the running cut, and at
   one without bit 5 it remains, row F where a recut leaves it outside
   the running cut. Row F is row 0 under cut 0 and on shapes below 4.
5. The new following: counting, a = r, O = phi - T, T the period after
   the next tick, P the place, J the row that stops the timer less P,
   plus 1; or stopped with c and the place.

A start of a source that loops, or a deferred start, ends the
following. A timer that following does not follow at the row stays
unfollowed: the select of the record is the select the row writes. A
stop is a start of source 0 that leaves the handler and its place: the
rule follows the rows after it as rows of the source before. After a
stop of a handler of a source that loops, which does not halt the
timer, the record's select is the timer's after every row.

## Stage 1: a timer change without a start

The rule above, for every row of pass 3b but the gap. A stop is a start
of source 0: the handler and its place stay, so a later select starts
the timer on the handler of the source before, which halts it at its
row that stops the timer. The rows of source 0 after a stop of a
handler of a source that loops are not followed: that handler does not
halt the timer, and the record's select is the timer's after each row.

### In the core

- At the row (effect.S): a stop (`_stop`), a count alone (`_count` and
  `.live`), the control column (`_rate`) and the count of a reset
  (`.put`) call ETAKE, ETAKEK or set FX_ROWF bit 4 before they write the
  timer. ETAKE tests FX_MARK first: 0 is a timer the model does not
  follow, and the row costs that test.
- ymxr_mat reads the timer at the row's play call out of the following
  (step 2 of the rule), into FX_FPH and FX_FPHF (phi, or the main
  counter where the timer is stopped) and FX_FHALT (the place), with
  FX_ROWF bit 0 set where it counts, and makes FX_MARK MARK_ROW and adds
  4 to the high byte of WS_LEFT, so the advance of the next frame runs
  the pass of every record. The row's flags are or'ed into FX_ROWF.
- ymxr_mnew, in the pass of the frame after the row (ymxr_mscan),
  applies the writes in the order of SPEC.md 4.3 and the place rule, and
  makes FX_MARK 3 (a following from the row: FX_FSTART r + 1, O in
  FX_FPH and FX_FPHF, FX_FSTOP -J, FX_KEY, the halt by ymxr_mqn and
  ymxr_mqf) or MARK_STOP.
- A halt keeps the following: ymxr_mone, ymxr_mscan and ymxr_bres add
  MARK_DONE to FX_MARK where they cleared it, and ymxr_mone and the
  shortcut of ymxr_mfol write FX_FSTART without the lookup. ymxr_mperf
  writes MARK_SWITCH without the lookup too, a following ymxr_mat does
  not read.
- With the lookup the list resolves at the row (ymxr_bres), and
  FX_FPH and FX_FPHF are part of every resolve: a following of pass 3b
  has tick 0 at a fraction of a cycle (ymxr_mqf corrects q by it).
  ymxr_bfol leaves a record of MARK_STOP or more as it is.
- With the deferred start the row clears the anchor (FX_AOK): a deferred
  start after it is left pending, as one after a gap is today.

### In the rig

TickModel follows each such row from the head of the frame after it
(follow_rows): FX_MARK 3 with J -FX_FSTOP, T FX_T and the next tick
FX_FPH and FX_FPHF plus T past the row's play call, and the halt in the
frame after the last tick; or MARK_STOP with the main counter and the
place; or, for a timer halted before the row that the row leaves
stopped, MARK_DONE and the halt in that frame or before. With the ticks
fired the next tick, the period and the main counter are the timer's
after the row, to 1/65,536 of a cycle, and each later tick and the halt
are checked as a start's. A row on a timer the model does not follow
pauses the checks of the effect until the next start, as before.

### Probes

p3b/probe/mkq.py writes q1 to q7 into p3b/tunes: a select on a running
timer, a count on a running timer, a stop and a select after it, a
select after the halt, a stop and the timer's reset after it, a select
and the place's reset under a cut with recuts, and a stop of a source
that loops (the converter drops the later rows of q7, so it plays no
row of source 0).

### Checks of stage 1

p3b-1.patch is stage 1 alone. The quick gate passes every cell on it:
the static checks (131 compared, 0 differing; bvar 0 failing; reachall
0; padfar 0 in 32 of 32; disp8 0 of 160; logs/gate1.log) and the cells
(logs/gate1b.log, after a fix of the rig's read of a halt before the
row). `-map -defer -ticked -frames600 -j3` on q1 to q7, z3 and p9:
2,100 rows followed, 1,000 of them against the timer's next tick
(logs/s1b-md.log).

## Stage 2: the gap

The rule above at a start of a source that plays once whose control
byte has bit 6 or bit 5 clear: the timer as the row writes it, and the
place modulo R of the new source.

- At a start (effect.S, `_now`), ETAKES tests FX_MARK and calls
  ymxr_mtakes where the model follows the timer. ymxr_mtakes reads the
  row as the gap where the control byte is below $E0 and the new
  source's loop cell is 0, a source that plays once other than a square
  or a source of one row, and calls ymxr_mtake with ROW_START and, where
  the row sets the control column, its bits 7 to 5. The start's EMARK
  then leaves MARK_ROW.
- ymxr_mnew reads FX_ROWF bit 3 as a start: the record's source is the
  new one, and the place is first modulo R of it (a division at the
  pass of a frame after a row: cold), then row F of the running cut where
  it is outside it.
- The rig puts a start of the gap on a followed timer among the rows of
  pass 3b (follow_rows), and one on a timer the model does not follow
  pauses the checks of the effect until the next start.
- Probes q8 to q12 (p3b/probe/mkq.py): the gap with the timer's reset
  (C7), without a reset (85, 87), with the place's reset (A6), under a
  cut, and after a stop and after the halt.

The `-map -defer -ticked -frames600 -j3` spot check on q1 to q12, z3,
p9 and p10 follows 2,800 rows without a start and 900 starts of the
gap, 1,900 of them against the timer's next tick, and leaves 0
unfollowed (logs/s2-md.log).

## Why the rule is exact

The rig's timers (decision 9) are the reference, and the rule computes
what they do from the same inputs:

- Every time is exact. Play calls are f L apart, L in 1/65,536 of an
  MFP cycle, and a timer started at a play call ticks a whole number of
  cycles after it, so every tick is a whole number of cycles plus the
  fraction of some f L. Following keeps that fraction: FX_FPHF next to
  FX_FPH, ymxr_mtimes for (r - a) L, and ymxr_mqf for the halt frame
  where D has a fraction (ymxr_bres reads FX_FPHF too). k, phi and p
  are a quotient and a remainder of exact values.
- A tick at a play call comes after it, as in the timers: k counts the
  ticks strictly before (Y over T rounded up, less 1), and phi is 0
  there.
- The writes follow the order of SPEC.md 4.3 and the MFP as the timers
  model it: a stop leaves phi over the prescaler rounded up, at least 1
  (the main counter); a select on a counting timer scales phi (the 48 bit
  product over the old prescaler, rounded down to 1/65,536 of a cycle);
  a count on a counting timer reloads at the next timeout, so the next
  tick is phi and T changes after it; a select on a stopped timer counts
  the prescaler times the main counter.
- The place is the handler's: tick i of a following reads row P + i - 1,
  the halt leaves the place at the row that stops the timer (q4 restarts
  it there and the rig reads the one tick and the halt), a recut keeps a
  place inside the new cut and moves one outside it to F, and a start of
  the gap is at the place modulo R of the new source (SPEC.md 1.8.4).
- The new following's halt is a start's: tick J reads the row that stops
  the timer, and the halt is in the first frame whose play call comes
  after it, by the near rule where G is not 0.

The rig reads each of these against the timers: the next tick to
1/65,536 of a cycle, T and the main counter after the row, then each
tick and the halt.

## Bytes

- The routines (ymxr_mtakes to ymxr_mnew, and ymxr_mqf): 1,070 bytes in
  the core with the lookup and the deferred start; the hooks: 5 calls
  an effect, 14 to 18 bytes each, and the test of the count of a reset.
  The buffered cores (YMXR.S assembled): 17,702 to 19,240 bytes, with
  the deferred start 25,664 to 27,176, with the lookup 44,176 to 45,872,
  with both 61,668 to 63,294. The plain cores are byte for byte.
- A record grows by FX_FPHF and FX_ROWF, and without the lookup by
  FX_FSTART and FX_FPH: FX_SIZE 48 to 60, 114 to 126 with the deferred
  start, 108 to 116 with the lookup, 188 to 192 with both. YMXR_FIXED of
  a buffered core: 3,564 to 3,612, 3,892 to 3,940 with the deferred
  start, 4,840 to 4,872 with the lookup (4,984 to 5,016 with ticks that
  read an absolute address), 5,752 to 5,768 with both (5,944 to 5,960).
- The reach (padall.sh): base's nearest bsr.w across padded pieces was
  32,138 of 32,255 (buf-defer-map-perf-cb, banchor's bsr.w ymxr_xrows).
  The layout fix: banchor reads F out of the cut index itself (as
  ymxr_bres does), and ymxr_prow, ymxr_pmv and ymxr_pfill, writers the
  frame code reaches through ymxr_bbase, move to the end of buffer.S,
  so the pieces' far calls come closer to cut.S and copy.S. The nearest
  is now 31,634 (bsr.w ymxr_widereset), 621 bytes left; padfar is 0 in
  the 32 cores.

## The advance's cycles

`-map -split -j3` (split.sh) on base and tree, one after the other: the
kit, the eleven tunes of ym/test and the probes. The advance in cycles
on average and at most; the last two columns are the advance and the
play call at most over the plain call at most, the figure the bound
(decision 2: F + 40%) reads. F is 366 cycles on both.

Kit and ym/test, no row of pass 3b but stops of a followed timer:

| tune | plain avg | adv avg base | adv avg tree | adv most base | adv most tree | over at most base | over at most tree |
|---|---|---|---|---|---|---|---|
| chambers.ymxr | 1172 | 1342 | 1342 | 3986 | 3986 | 12.7% | 12.7% |
| circus.ymxr | 1164 | 1318 | 1318 | 1952 | 1952 | 34.3% | 34.3% |
| claims.ymxr | 2913 | 2957 | 2995 | 3810 | 3876 | 31.1% | 32.9% |
| copy-from-frame.ymxr | 3272 | 3724 | 3768 | 5446 | 5490 | 35.8% | 36.7% |
| counted.ymxr | 1806 | 2022 | 2036 | 6416 | 6562 | 38.0% | 40.5% |
| cut.ymxr | 1958 | 2161 | 2178 | 3072 | 3094 | 29.5% | 30.3% |
| cuts.ymxr | 3362 | 3716 | 3847 | 5540 | 5596 | 11.7% | 11.7% |
| deferred.ymxr | 1314 | 1659 | 1671 | 4452 | 4480 | 24.5% | 25.9% |
| envelope-counted.ymxr | 968 | 1154 | 1156 | 3306 | 3386 | 32.8% | 35.5% |
| envelope.ymxr | 965 | 1150 | 1153 | 3204 | 3284 | 33.1% | 35.8% |
| fine-zero.ymxr | 1086 | 1264 | 1264 | 3178 | 3178 | 12.2% | 12.2% |
| four-timers.ymxr | 1694 | 1888 | 1893 | 5042 | 5188 | 47.7% | 51.0% |
| mapped.ymxr | 2293 | 2597 | 2613 | 7702 | 7768 | 45.6% | 46.6% |
| plays-once.ymxr | 824 | 992 | 992 | 1164 | 1164 | 60.4% | 60.4% |
| preempt.ymxr | 1664 | 1858 | 1936 | 4496 | 5450 | 27.0% | 48.5% |
| retune.ymxr | 1421 | 1582 | 1583 | 2998 | 2998 | 16.4% | 16.4% |
| sync-copies.ymxr | 6533 | 5958 | 5993 | 8854 | 8858 | 15.8% | 15.8% |
| sync-even.ymxr | 3295 | 2990 | 2993 | 5672 | 5694 | 18.7% | 19.1% |
| sync-heads.ymxr | 5296 | 5009 | 5020 | 8108 | 8130 | 15.3% | 15.5% |
| sync-start-copies.ymxr | 7300 | 6678 | 6712 | 11398 | 11476 | 19.3% | 20.0% |
| sync-starts.ymxr | 5491 | 4944 | 4974 | 7378 | 7422 | 17.5% | 18.0% |
| sync-targets.ymxr | 6441 | 6052 | 6074 | 8108 | 8130 | 15.3% | 15.5% |
| sync-volume.ymxr | 3976 | 3878 | 3890 | 6652 | 6656 | 19.1% | 19.2% |
| sync.ymxr | 4248 | 4449 | 4493 | 7086 | 7114 | 16.5% | 16.5% |
| synergy.ymxr | 1998 | 2217 | 2255 | 4912 | 5008 | 26.5% | 28.6% |
| turrican-2.ymxr | 1526 | 1657 | 1660 | 4302 | 5044 | 9.8% | 28.7% |
| turrican.ymxr | 1553 | 1739 | 1851 | 4588 | 5068 | 9.6% | 22.4% |
| voices.ymxr | 1510 | 1699 | 1725 | 8454 | 8600 | 34.0% | 35.8% |
| Big - Samantha Fox Strip Poker 6.y | 1086 | 1264 | 1264 | 3178 | 3178 | 12.2% | 12.2% |
| Chambers of Shaolin 5 - you blew i | 1172 | 1342 | 1342 | 3986 | 3986 | 12.7% | 12.7% |
| Circus Attractions  2.ym | 1164 | 1318 | 1318 | 1952 | 1952 | 34.3% | 34.3% |
| DBA 2.ym | 1514 | 1715 | 1728 | 4338 | 4360 | 11.8% | 12.4% |
| DBA 5.ym | 1608 | 1808 | 1822 | 4066 | 4114 | 21.9% | 23.2% |
| Digidrum preempt, built.ym | 1664 | 1858 | 1936 | 4496 | 5450 | 27.0% | 48.5% |
| Retrigger retune, built.ym | 1421 | 1582 | 1583 | 2998 | 2998 | 16.4% | 16.4% |
| Synergy Credits.ym | 1998 | 2217 | 2255 | 4912 | 5008 | 26.5% | 28.6% |
| Turrican - world 4-3.ym | 1553 | 1739 | 1851 | 4588 | 5068 | 9.6% | 22.4% |
| Turrican 2 - world completed 1.ym | 1526 | 1657 | 1660 | 4302 | 5044 | 9.8% | 28.7% |
| capture.ym | 1290 | 1457 | 1457 | 3842 | 3842 | 14.8% | 14.8% |
mean adv: base 2477 tree 2503 (+25) over 39 tunes

- The start of every source pays the test of the gap (ETAKES at
  `_now`: a test of FX_MARK, and with the mark set a call of
  ymxr_mtakes that tests the control byte), 22 cycles a start where the
  model does not follow the timer and about 80 where it does. A row
  that sets a count or the control column, or stops the timer, pays a
  test of FX_MARK, 22 cycles.
- four-timers gains 146 cycles at most (5,042 to 5,188): a frame of
  four starts, one of them on a followed timer (frame 30 by
  probe/where.py), and ends 130 cycles past the bound of F + 40% at
  most (2,302 against 2,172; base 2,154). mapped gains 66 (three
  starts, frame 0) and ends 50 past (2,918 against 2,868; base 2,853).
  Both were within 20 cycles of the bound on base. The user accepts
  this cost; a measured alternative is in Decisions left.
- turrican, turrican-2 and preempt (and their ym/test twins) gain 480 to
  950 cycles at most and stay within the bound. The kit has no row that
  base left to pass 3b, so these are stops of a followed timer, now rows
  of pass 3b (read at the row by ymxr_mat, applied in the next frame by
  ymxr_mnew); their frames were not traced.

The probes, every one of them with rows of pass 3b every 2 to 12
frames:

| tune | plain avg | adv avg base | adv avg tree | adv most base | adv most tree | over at most base | over at most tree |
|---|---|---|---|---|---|---|---|
| z3.ymxr | 2715 | 3509 | 4330 | 6248 | 8560 | 40.2% | 67.8% |
| p9.ymxr | 1060 | 1678 | 2298 | 4334 | 5956 | 77.8% | 140.1% |
| p10.ymxr | 1108 | 1426 | 2360 | 3396 | 6460 | 57.4% | 175.0% |
| q1.ymxr | 939 | 1266 | 2167 | 3270 | 5032 | 75.0% | 163.0% |
| q2.ymxr | 911 | 1234 | 2180 | 3080 | 4598 | 65.4% | 141.9% |
| q3.ymxr | 918 | 1139 | 1516 | 2394 | 4764 | 42.7% | 151.3% |
| q4.ymxr | 926 | 1223 | 1612 | 3006 | 4524 | 64.3% | 140.8% |
| q5.ymxr | 918 | 1139 | 1516 | 2394 | 4764 | 42.7% | 151.3% |
| q6.ymxr | 1217 | 1932 | 2539 | 4646 | 6506 | 81.6% | 154.1% |
| q7.ymxr | 1167 | 1523 | 2143 | 3374 | 4948 | 41.7% | 80.6% |
| q8.ymxr | 966 | 1201 | 1942 | 2574 | 5676 | 52.4% | 203.1% |
| q9.ymxr | 1020 | 1279 | 2463 | 2674 | 5654 | 46.7% | 183.2% |
| q10.ymxr | 952 | 1168 | 1972 | 2394 | 5326 | 42.7% | 187.5% |
| q11.ymxr | 1177 | 1457 | 2405 | 3402 | 6468 | 39.0% | 142.8% |
| q12.ymxr | 1035 | 1311 | 2599 | 2740 | 4764 | 48.5% | 124.2% |
mean adv: base 1499 tree 2269 (+770) over 15 tunes

At a row the advance reads the timer (ymxr_mat, about 3,000 cycles with
a list of recuts resolved), and in the frame after it the pass applies
the row (ymxr_mnew, 1,600 to 3,100): p10 by frame, base against tree,
+3,000 at the row, +3,100 after it, +3,400 at the count row and +1,600
after it, every 12 frames (probe/costs.py). A following from the row
then costs the frames after it what a start's costs. On base these
rows left the timer unfollowed, so base's figures are the cost of not
following them; z3, p9, p10 and q1, q2, q4 and q6 are past the bound
on base as well.

## Checks

On the tree of p3b.patch, base for comparison:

- The quick gate after stage 2 (logs/gate2.log): static 131 compared,
  0 differing; bvar 0 failing; reachall 0; padall padfar 0 in 32 of 32;
  disp8 160 scanned, 0 out of range; the ten cells pass.
- The nearest far branch (padall): 31,634 of 32,255
  (buf-defer-map-perf-cb, bsr.w ymxr_widereset); base 32,138.
- End runs, -j3, one at a time (final.sh, logs/final-*.log), on z1 to
  z4, p1 to p14, the fix set, the kit and q1 to q12, 78 tunes, 1 left
  out (wrong-version.ymxr, which the binder rejects):
  - `-map -ticked`: base passes with 4,500 starts of the gap and 3,500
    rows left to pass 3b; tree passes, follows 19,268 rows without a
    start and 4,500 starts of the gap, 9,500 of them against the timer's
    next tick, and leaves 0 unfollowed. Ticks checked 272,122 to
    314,122, halts 11,214 to 14,714, selects 414,760 to 447,756; starts
    that end unread 9,916 to 4,672.
  - `-map -defer -ticked`: the same lines as `-map -ticked`, on base and
    on tree.
  - `-map -ticked -near2048` on the fix set: base and tree pass with the
    same figures; the fix set has no row of pass 3b.
- Spot checks: `-map -defer -ticked -frames600 -j3` on q1 to q12, z3,
  p9 and p10 (logs/s2-md.log).
- House style: 0 hits on buffer.S, effect.S, emits.S, equates.S, the
  notes, the probes and the scripts. test_ymxr.py reports 37, the same
  37 as base (identifiers that predate the pass); the patch itself
  reports 0.

## Reads the tools warn of

The model of the tree reads a select of another state than the timer's
on six tunes, 250 reads each on the tune's line and 3,000 in the
summary, the same as base:

| tune | first read |
|---|---|
| p1 | frame 1, effect 0 |
| p2 | frame 1, effect 0 |
| p3 | frame 2, effect 0 |
| p5 | frame 1, effect 0 |
| p6 | frame 1, effect 0 |
| p7 | frame 1, effect 0 |

Every other tune of the end runs reads 0. These are reads of the select
by the frame code before the frame writes it; the rows of pass 3b add
none. A port of the rules to the tools (Ticked.java) keeps the warning
for these six and drops it for the rows of pass 3b.

## Sentences of the docs on main that change

Main is origin/main at ddf8122 (0.38.0); the tree's docs of 0.39.0 may
word them otherwise.

- buffered.md, The ticks between the two calls: "The model follows the
  ticks as the plain player reads them on the real tunes measured, and
  on a few test tunes answers a read otherwise." becomes "The model
  follows the timer of a source that plays once from its start and
  from each row after it that changes the timer: a row that sets the
  control column or a count, a stop, and a start whose row leaves the
  timer or the place as it is (SPEC.md 4.3, 1.8.4). On a few test tunes
  the frame code reads the select before the frame writes it, and the
  model answers that read otherwise." The sentence on the tools' warning
  changes with the port of the tools (Ticked.java).
- BINARIES.md 2.12: "the time of the next tick of each source whose
  end is an event, a source that plays once, a cut's source and the
  running source of an armed start, counted at L a frame" ends
  "counted at L a frame from its start or from the last row that
  changed its timer". The descriptor's `YMXR_FIXED` of a buffered core:
  3,564 to 3,612; 3,892 to 3,940 with the deferred start; 4,840 to
  4,872 with the lookup; 4,984 to 5,016 with the lookup and ticks that
  read an absolute address; 5,752 to 5,768 with the deferred start and
  the lookup; 5,944 to 5,960 with those and ticks that read an absolute
  address.
- tools.md, the rig's `-ticked`: "Each read the model answers otherwise
  than the ticks fired is listed with the model's halt and the timer's,
  and fails the tune" gains "; the rig reads the next tick, the period
  and the main counter after each row that changes a followed timer
  against the timer's, and then its ticks and its halt", and the
  summary line counts those rows and the starts of the gap where it
  counted the rows left to pass 3b.

## Decisions left

1. A near halt (G not 0) at a row: where the pass counted a halt within
   G after the row's play call as before it (decision 1), ymxr_mat reads
   the timer as halted, though it has one tick left at the row. The
   row's writes then follow a stopped timer. The tools write G 102 (506
   for a subtune that syncs a voice); the near runs of the fix set have
   no such row. The other answer: such a row leaves FX_MARK 0, a test of
   WS_NEARH at the row.
2. The gap to a square or a source of one row (loop cell -1 or -2) stays
   unfollowed: their places are a bit of the immediate and row 0, which
   a separate rule would cover.
3. A deferred start after a row of pass 3b is not followed: the row
   clears the anchor. Following it needs an anchor out of the row's
   following, its tick 0 with a fraction of a cycle.
4. The cost in bytes: about 1,500 bytes of code in each buffered core
   and 16 to 48 bytes of workspace. A smaller rule leaves unfollowed a
   select that changes the prescaler of a counting timer (the 48 bit
   scale, about 100 bytes), or the gap (ymxr_mtakes and the modulo).
5. The cost of the test at a start. Testing the control byte first
   (`cmp.b #$E0,d2`, a start of $E0 or more skips the rest) and folding
   the tests into the tests the record has today (at a start the recut
   test of the lookup core and ymxr_banchor; at a row ECOUNT's test of
   the mark, one test of FX_MARK for both) brings four-timers to 16
   cycles over base at most, within the bound, and a row without a
   start of a timer the model does not follow below base's cost with the
   lookup (22 cycles against 26). Built and spot-checked during this
   pass (the gap probes pass), then removed by the user's decision to
   accept the cost; p3b.patch is without it.
6. A source with a marker before its last row (SPEC.md 3.2.2 reports it
   as malformed): a following of pass 3b counts to row R - 1 or the
   cut's last row, where a start's following under WS_EARLY counts to
   the marker.
