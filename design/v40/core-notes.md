# 0.40.0, the core: the start test, the sync's writer and a near halt

#473, 0.40.0, on $W/v40/core from 0.39.0 ($W/v40/base, commit 508eeab).
The brief's steps 1 to 3. While step 1 and step 2 were in their checks,
the user moved the release's focus to the buffered core playing as the
plain player: step 1, done, stays; step 3 comes next, then step 2; step
4 (decisions 2, 3 and 6, the rows that stay unfollowed) is left out.
After step 3 the coordinator added a rule of TickModel, a deferred start
that begins at once, for p11 under `-advance -defer -map`.

## What plays and what costs

| step | what plays | the cost |
|---|---|---|
| 1, the start test (decision 5) | the same: the model reads the same rows at the same frames, and the frame code is the same | the advance's tests at a start and at a row |
| 2, the sync's writer | the same: the writer writes the same displacement | 6 bytes in 28 buffered cores |
| 3, a near halt at a row (decision 1) | the same: no change to the core | none |
| TickModel, a deferred start that begins at once (p11) | the same: a rule of the rig, no change to the core | none |

## Step 1: the start test (decision 5)

Changes the cost only. Built from the description of decision 5:
$W/p3b/tmp/check.patch has the lines of p3b.patch (the same hunks, other
times), so the version of the test the pass built and removed is not in
it.

### The rule in the core

The advance tests the control byte of a start first, and one test of
FX_MARK serves the tests the record had at a start and at a row.

- A start (effect.S, `_now`, ETAKES in emits.S), without the deferred
  start: `cmp.b #$E0,d2`, and a control byte of $E0 or more, which
  resets the timer and the place, skips the rest; below it, a test of
  FX_MARK, and where it is not 0 ymxr_mtakes: the gap, or with the
  lookup, where the source is not the gap's and the row leaves the
  select as it is, the end of a list of recuts (ymxr_bres). The lookup's
  separate test of the select at `_now` is folded into ymxr_mtakes.
- A start with the deferred start: ymxr_banchor tests the control byte
  for the anchor as before, and below $E0 the anchor's `.off` tests
  FX_MARK and goes to ymxr_mtakes; its test of the list of recuts is
  folded into ymxr_mtakes.
- A row without a start, with the lookup (ETAKEK at `_rate`): one test
  of FX_MARK, and where it is not 0 ymxr_mtakek, which reads the control
  byte: set, the row of pass 3b as before; unset, a start the model has
  not read (MARK_RECUTS, FX_XN XN_START) resolves (ymxr_bres). ECOUNT,
  the test of a start the model has not read at `_count` and `_rate`, is
  gone: ymxr_mat resolves it at `_count` and at a stop, and ymxr_mtakek
  at `_rate`. Without the lookup ETAKEK tests the control byte, then
  FX_MARK, as in 0.39.0.
- A stop (`_stop`): ETAKE alone. The lookup's test of the list of recuts
  there (ymxr_bstop) was a second test of the same case: ymxr_mat
  resolves a list of recuts first, and ymxr_bres leaves MARK_RECUTS only
  for a start the model has not read, which ymxr_mat then reads as
  another source's start. ymxr_bstop stays, for play.S.
- A count of a row with the control column set (`.put`): `bset
  #4,FX_ROWF` without the test of MARK_ROW. ymxr_mat writes FX_ROWF
  before it makes a row MARK_ROW, and ymxr_mnew reads it only then.

### TickModel

No change: the model reads the same rows at the same frames.

### The tests' cycles

The advance's cycles of the tests at a row of a timer the model does not
follow (FX_MARK 0), read off the instructions (68000 timings: `tst.b`
and `cmp.b #` of a byte at d16(An) 12 and 16, `cmp.b #,Dn` 8, `tst.b Dn`
4, a short branch 10 where it branches and 8 where it does not, `bset #`
at d16(An) 20). Without the deferred start:

| row | lookup | 0.38.0 | 0.39.0 | 0.40.0 |
|---|---|---|---|---|
| a start, control byte $E0 or more | yes | 14 | 36 | 18 |
| a start, control byte $80 to $DF | yes | 14 | 36 | 38 |
| a start, control byte below $80 | yes | 38 | 60 | 38 |
| a start, control byte $E0 or more | no | 0 | 22 | 18 |
| a start, control byte below $E0 | no | 0 | 22 | 38 |
| the control column set, no start | yes | 26 | 60 | 22 |
| a count alone | yes | 26 | 48 | 22 |
| a stop | yes | 52 | 88 or 108 | 44 |
| a count and the control column unset, with another column | yes | 26 | 62 | 44 |
| a count with the control column set, no reset, added | both | 0 | 26 | 20 |
| the control column set, no start | no | 0 | 34 | 34 |
| a count alone | no | 0 | 22 | 22 |

The row of the brief's target, a row without a start of a timer the
model does not follow, is at or below 0.38.0 with the lookup where the
row sets the control column or a count alone, or stops the timer. Two
kinds remain above it: a count with another column and the control
column unset (44 against 26, two tests: ETAKEK at `_rate` for a start
the model has not read, ETAKE at the count), and a count with the
control column set (20 more, the bit of the count). On a followed timer
with the lookup a row that leaves the control column unset now calls
ymxr_mtakek, 100 cycles against 40 in 0.39.0. Without the lookup the
costs are 0.39.0's but the count's, 6 cycles less.

### The advance's cycles

`-map -split -j3` (scratchpad split.sh) on 0.39.0 (b39-split.log) and on
the tree with step 1 alone (s1-split.log), one after the other: the kit,
the eleven tunes of ym/test and the probes of pass 3b. The advance in
cycles on average and at most; the last two columns are the advance and
the play call at most over the plain call at most, the figure the bound
(decision 2: F + 40%) reads. F is 366 cycles on both.

Kit and ym/test:

| tune | plain avg | adv avg base | adv avg tree | adv most base | adv most tree | over at most base | over at most tree |
|---|---|---|---|---|---|---|---|
| chambers.ymxr | 1172 | 1342 | 1342 | 3986 | 3986 | 12.7% | 12.7% |
| circus.ymxr | 1164 | 1318 | 1318 | 1952 | 1952 | 34.3% | 34.3% |
| claims.ymxr | 2913 | 2995 | 2965 | 3876 | 3806 | 32.9% | 31.0% |
| copy-from-frame.ymxr | 3272 | 3768 | 3721 | 5490 | 5454 | 36.7% | 36.0% |
| counted.ymxr | 1806 | 2036 | 2023 | 6562 | 6432 | 40.5% | 38.2% |
| cut.ymxr | 1958 | 2178 | 2157 | 3094 | 3076 | 30.3% | 29.7% |
| cuts.ymxr | 3362 | 3847 | 3848 | 5596 | 5656 | 11.7% | 11.7% |
| deferred.ymxr | 1314 | 1671 | 1666 | 4480 | 4480 | 25.9% | 24.5% |
| envelope-counted.ymxr | 968 | 1156 | 1154 | 3386 | 3310 | 35.5% | 33.0% |
| envelope.ymxr | 965 | 1153 | 1151 | 3284 | 3208 | 35.8% | 33.2% |
| fine-zero.ymxr | 1086 | 1264 | 1264 | 3178 | 3178 | 12.2% | 12.2% |
| four-timers.ymxr | 1694 | 1893 | 1888 | 5188 | 5058 | 51.0% | 48.1% |
| mapped.ymxr | 2293 | 2613 | 2594 | 7768 | 7702 | 46.6% | 45.6% |
| plays-once.ymxr | 824 | 992 | 992 | 1164 | 1164 | 60.4% | 60.4% |
| preempt.ymxr | 1664 | 1936 | 1927 | 5450 | 5486 | 48.5% | 49.4% |
| retune.ymxr | 1421 | 1583 | 1583 | 2998 | 2998 | 16.4% | 16.4% |
| sync-copies.ymxr | 6533 | 5993 | 5979 | 8858 | 8836 | 15.8% | 15.6% |
| sync-even.ymxr | 3295 | 2993 | 2989 | 5694 | 5676 | 19.1% | 18.8% |
| sync-heads.ymxr | 5296 | 5020 | 5009 | 8130 | 8112 | 15.5% | 15.3% |
| sync-start-copies.ymxr | 7300 | 6712 | 6694 | 11476 | 11374 | 20.0% | 19.1% |
| sync-starts.ymxr | 5491 | 4974 | 4945 | 7422 | 7386 | 18.0% | 17.6% |
| sync-targets.ymxr | 6441 | 6074 | 6051 | 8130 | 8112 | 15.5% | 15.3% |
| sync-volume.ymxr | 3976 | 3890 | 3873 | 6656 | 6634 | 19.2% | 18.9% |
| sync.ymxr | 4248 | 4493 | 4486 | 7114 | 7114 | 16.5% | 16.5% |
| synergy.ymxr | 1998 | 2255 | 2230 | 5008 | 5000 | 28.6% | 28.4% |
| turrican-2.ymxr | 1526 | 1660 | 1660 | 5044 | 5078 | 28.7% | 29.5% |
| turrican.ymxr | 1553 | 1851 | 1849 | 5068 | 5102 | 22.4% | 23.2% |
| voices.ymxr | 1510 | 1725 | 1723 | 8600 | 8470 | 35.8% | 34.2% |
| Big - Samantha Fox Strip Poker 6.y | 1086 | 1264 | 1264 | 3178 | 3178 | 12.2% | 12.2% |
| Chambers of Shaolin 5 - you blew i | 1172 | 1342 | 1342 | 3986 | 3986 | 12.7% | 12.7% |
| Circus Attractions  2.ym | 1164 | 1318 | 1318 | 1952 | 1952 | 34.3% | 34.3% |
| DBA 2.ym | 1514 | 1728 | 1718 | 4360 | 4334 | 12.4% | 11.7% |
| DBA 5.ym | 1608 | 1822 | 1811 | 4114 | 4110 | 23.2% | 23.1% |
| Digidrum preempt, built.ym | 1664 | 1936 | 1927 | 5450 | 5486 | 48.5% | 49.4% |
| Retrigger retune, built.ym | 1421 | 1583 | 1583 | 2998 | 2998 | 16.4% | 16.4% |
| Synergy Credits.ym | 1998 | 2255 | 2230 | 5008 | 5000 | 28.6% | 28.4% |
| Turrican - world 4-3.ym | 1553 | 1851 | 1849 | 5068 | 5102 | 22.4% | 23.2% |
| Turrican 2 - world completed 1.ym | 1526 | 1660 | 1660 | 5044 | 5078 | 28.7% | 29.5% |
| capture.ym | 1290 | 1457 | 1457 | 3842 | 3842 | 14.8% | 14.8% |

The probes:

| tune | plain avg | adv avg base | adv avg tree | adv most base | adv most tree | over at most base | over at most tree |
|---|---|---|---|---|---|---|---|
| z3.ymxr | 2715 | 4330 | 4349 | 8560 | 8516 | 67.8% | 66.9% |
| p9.ymxr | 1060 | 2298 | 2297 | 5956 | 5928 | 140.1% | 139.0% |
| p10.ymxr | 1108 | 2360 | 2360 | 6460 | 6446 | 175.0% | 174.5% |
| q1.ymxr | 939 | 2167 | 2159 | 5032 | 5032 | 163.0% | 163.0% |
| q10.ymxr | 952 | 1972 | 1966 | 5326 | 5288 | 187.5% | 185.6% |
| q11.ymxr | 1177 | 2405 | 2397 | 6468 | 6454 | 142.8% | 142.3% |
| q12.ymxr | 1035 | 2599 | 2594 | 4764 | 4798 | 124.2% | 125.7% |
| q2.ymxr | 911 | 2180 | 2171 | 4598 | 4568 | 141.9% | 140.4% |
| q3.ymxr | 918 | 1516 | 1516 | 4764 | 4798 | 151.3% | 153.0% |
| q4.ymxr | 926 | 1612 | 1606 | 4524 | 4496 | 140.8% | 139.4% |
| q5.ymxr | 918 | 1516 | 1516 | 4764 | 4798 | 151.3% | 153.0% |
| q6.ymxr | 1217 | 2539 | 2539 | 6506 | 6568 | 154.1% | 156.4% |
| q7.ymxr | 1167 | 2143 | 2123 | 4948 | 4934 | 80.6% | 79.6% |
| q8.ymxr | 966 | 1942 | 1938 | 5676 | 5662 | 203.1% | 202.4% |
| q9.ymxr | 1020 | 2463 | 2453 | 5654 | 5616 | 183.2% | 181.5% |

mean adv: base 2437 tree 2430 (-7) over 54 tunes (0.39.0 against step 1)

- four-timers: 5,058 cycles at most, 16 over 0.38.0 (5,042) and 130
  under 0.39.0 (5,188); its advance and play call over the plain call at
  most, 2,172 cycles, is at the bound of F + 40%, 2,172 (0.38.0 2,156,
  0.39.0 2,302). mapped: 7,702 at most, 0.38.0's (0.39.0 7,768), within
  the bound.
- preempt and its ym/test twin: 5,486 at most against 5,450 in 0.39.0
  and 4,496 in 0.38.0; 2,022 over the plain call at most, 19 past the
  bound of 2,003 and within its tolerance of 200 (0.39.0 1,985, within
  the bound). The frame was not traced; the kinds of row above whose
  test costs more than in 0.39.0 are a start below $80 with the lookup,
  a count with another column, and a row on a followed timer that leaves
  the control column unset.
- On the 39 tunes of the kit and ym/test the advance is 2,494 cycles on
  average, against 2,503 in 0.39.0 and 2,477 in 0.38.0; on the 15 probes
  2,266, against 2,269 and 1,499.

### Bytes

Step 1 removes 14 bytes of each buffered core without the lookup and the
deferred start, 86 with the deferred start, 314 with the lookup and 320
with both (the four ECOUNT and the four tests at `_now` and `_stop`
inline in each core's four effects). YMXR_FIXED is 0.39.0's.

## Step 2: the sync's writer

Changes the bytes only: the writer writes the same displacement.

ymxr_syncenv (sync.S) moves the displacement of the call of the frame
code's writer, the word at 2(a2) of ymxr_scall, from ymxr_pw to
ymxr_pws. 0.39.0 added ymxr_pws less ymxr_pw, 32,590 and 32,612 in the
cores with the deferred start and the lookup without callbacks, and
subtracted, then added, the two displacements from ymxr_bbase in the
four with callbacks. Every buffered core now has the two words of the
cores with callbacks:

    sub.w   #ymxr_pw-ymxr_bbase,2(a2)
    add.w   #ymxr_pws-ymxr_bbase,2(a2)

Each immediate is a displacement of a call from ymxr_bbase, which is a
signed word in every core, as the displacement of the call: ymxr_pw less
ymxr_bbase is -31,998 in the core with the deferred start and the lookup
(-31,942, -31,966 and -31,910 under `-perf`, `-abs` and both), and
ymxr_pws less ymxr_bbase is above it. The largest immediate of each
buffered core (quick/imm.py) is the first of the two; 0 out of range.

TickModel: no change.

Bytes: 6 more in each of the 28 buffered cores without both callbacks
and the lookup with the deferred start; the 4 with them keep their
bytes. The 64 cores without the ring are 0.39.0's (cores473.sh compares
131 binaries against commit 2628548 and finds 2 differing, YMXR_prg and
YMXR_prg-mixed, which differ in 0.39.0 as well: their assembly in base
and in the tree is the same, byte for byte).

The advance: a sync's start costs 20 cycles more, one more `sub.w` of a
word at d16(An). `-map -split -j3` of the tree with step 1 (s1) against
the tree with steps 1 and 2 (s12); the rows that differ:

| tune | plain avg | adv avg base | adv avg tree | adv most base | adv most tree | over at most base | over at most tree |
|---|---|---|---|---|---|---|---|
| sync-copies.ymxr | 6533 | 5979 | 5981 | 8836 | 8856 | 15.6% | 15.8% |
| sync-even.ymxr | 3295 | 2989 | 2991 | 5676 | 5696 | 18.8% | 19.1% |
| sync-heads.ymxr | 5296 | 5009 | 5010 | 8112 | 8132 | 15.3% | 15.5% |
| sync-start-copies.ymxr | 7300 | 6694 | 6695 | 11374 | 11394 | 19.1% | 19.2% |
| sync-starts.ymxr | 5491 | 4945 | 4952 | 7386 | 7406 | 17.6% | 17.9% |
| sync-targets.ymxr | 6441 | 6051 | 6053 | 8112 | 8132 | 15.3% | 15.5% |
| sync-volume.ymxr | 3976 | 3873 | 3875 | 6634 | 6654 | 18.9% | 19.2% |

mean adv: base 2430 tree 2430 (+0) over 54 tunes

## Step 3: a near halt at a row (decision 1)

Changes neither what plays nor the cost: the core already follows such a
row as the timer has it, and 0.40.0 leaves the core as it is. Of the two
answers of the brief this is the first, the model following the timer
exactly; the second, FX_MARK 0 with a test of WS_NEARH, is not built.

### The probes

n1 to n6 in $W/v40/tunes, written by tunes/probe/mkv.py with 0.39.0's
converter. Each starts `fall`, 16 rows, on Timer A at 50 times 123
cycles: the 16th tick, which halts the timer, is 96 cycles past the play
call of frame 2. Each has a row of pass 3b in frame 2 and ends with a
stop:

| probe | the row of frame 2 |
|---|---|
| n1 | a select (64, 123) |
| n2 | a count (50, 200) |
| n3 | a stop, then a select at 4 and a stop at 8 |
| n4 | the timer's reset (64, 100) |
| n5 | the gap: a start of `short` without the resets (64, 123) |
| n6 | a select (64, 123), after the same rate at row 1 |

### The model at the row

tunes/probe/rowread.py runs the rig and prints, at the pass after each
row of pass 3b (ymxr_mnew), the timer ymxr_mat recorded at the row.
Under `-map -defer -ticked`, at frame 2 of each probe and the same again
at frame 14:

| probe | G 0 | G 102 and G 2048 |
|---|---|---|
| n1, n2, n4, n5, n6 | counting, the next tick 96 cycles past the play call, reading row 15 | stopped, main counter 123, place 15 |
| n3 | counting, as above | a stop of a halted timer: the row is not a row of pass 3b |

With G 0 the timer has one tick left at the row, and the model reads
that tick to the cycle. With G 102 or more the near rule counts the halt
96 cycles past frame 2's play call as frame 2's (ymxr_mqn), and the pass
of frame 2 puts the halt's test at the head of the frame's code
(ymxr_mhnow, ymxr_bnset); with `-map` the resolve of the start at the
row does (ymxr_bres), as the model reads the start later (decision 19).
The model reads the timer stopped at the row, and at play the test runs
first: it reads the control register and, the timer counting, performs
the halt (ymxr_pnhalt, ymxr_pnact) before the row's writes. The timer is
stopped at the row on the buffered core, as the model has it. The plain
player still has one tick left there; the buffered core plays that tick
up to G earlier, within decision 1, and the rig's near run compares
against the plain player with that tick moved to the call, whose timer
is then stopped at the row as well. The frame's code does not depend on
what the test finds: where the tick has come before the call, the timer
is stopped and the test leaves it as it is.

### The runs

`-ticked -nearG` on n1 to n6, G 102, 506 and 2048, with and without
`-defer` and `-map` (scratchpad near.sh): 12 runs, each 6 tunes, 0 left
out, 52,000 ticks, 0 failing lines, each frame and each tick playing as
the plain player whose event's ticks came up to G earlier. In every run:
3,000 frames with a test, each test's event to come, 3,000 ticks the
calls performed, 0 latched; the model follows 3,000 starts, 5,000 halts,
5,500 rows of pass 3b and 500 starts of the gap, and 0 starts and rows
change a timer the model does not follow. With `-map` the model reads
the 3,000 starts at a later read (decision 19).

The play call of the frames whose test acts, in cycles:

| core | at most | on average | the halt's code at most |
|---|---|---|---|
| without `-defer`, with or without `-map` | 1,620 | 1,195 | 638 |
| with `-defer`, with or without `-map` | 1,634 | 1,209 | 652 |

The same at each G. G 0, the end runs of steps 1 and 2 and of step 3
(below): n1 to n6 play as the plain player under `-map -ticked` and
`-map -defer -ticked`.

### TickModel

No change for this step: NearModel's rule counts a halt within G after a
play call as that frame's (as ymxr_mqn), and the rows of pass 3b are
read after the frame's writes (follow_rows), where the test has stopped
the timer.

## TickModel: a deferred start that begins at once (p11)

Added on the coordinator's request after step 3. Changes neither what
plays nor the cost: a rule of the rig's model, which then follows more
starts.

p11 ($W/z2/tunes) failed `-advance -defer -map` at frame 2, in base as
well:

    p11.ymxr frame 2: (0, [], []) against (0, [], [(4294965791, 64), (4294965785, 4)])

TickModel.read_row marked every deferred start (control byte bits 7 and
3, `ctl & 0x88 == 0x88`, on a core with the deferred start) loose, also
one that begins at once on a stopped timer. start_halts then had no halt
for p11's start of frame 0, select(2, 0) read the head's FX_SELECT, 4,
and halted() left the plain core's Timer A counting, where the plain
core armed the start of frame 2 and the buffered core started it at
once. The buffered core's advance (deferred.S, ymxr_arm) starts a
deferred start at once where the model's select is 0: no source before
the first start, or a following that has halted.

The rule, in read_row at a row that starts source n in effect e (the
source column set), for the port to Ticked.java and ticked.go:

1. Before the effect's state is reset for the start, `stopped`: true
   where the effect has had no start (`last[e]` None), or where the
   effect is not loose, it is followed (`follows[e]` not None) and the
   frame of the halt of the following's last tick, `halt_frame(last,
   last[e], e)`, is the row's frame f or an earlier one.
2. After the reset, a deferred start adds 1 to `deferred`, as before.
3. A deferred start of a source that plays once (`once[e]`), whose
   control byte has bits 7, 6 and 5 set (`ctl & 0xE0 == 0xE0`), where
   `stopped` is true, goes on as a start that is not deferred: the
   branch of the tune's last row, otherwise `pending`, which follow
   reads against the next head (start_later with the lookup, which
   records the halt in start_halts; refollow moves it at a recut).
4. Every other deferred start makes the effect loose, as before.

Results, p11 with this rule and the rig agent's hunks of test_ymxr.py
(advance_tune, halted, install; the diff of $W/v40/rigtools against
base, as rigtools.patch was not yet written):

| run | base | the rule |
|---|---|---|
| `-advance -defer -map` | frame 2 fails (above) | 0 failing; 1,000 starts followed, 1,000 read later, 500 rows of pass 3b |
| `-ticked -defer -map` | 22,000 ticks as the plain player; 0 starts followed, 0 ticks and 0 halts against the model | 22,000 ticks as the plain player; 1,000 starts followed, 22,000 ticks and 1,000 halts against the model, 500 rows of pass 3b |

Each run counts 1,000 deferred starts, as before. The rule alone,
without the rig agent's hunks, prints the same two lines. The rig leaves
p11 out without `-map`: cuts are in the core with the lookup. core.patch
has the rule alone; the rig agent's hunks are in rigtools.patch, and the
runs of the checks below ran with both in the tree.

## Step 4: the rows that stay unfollowed

Left out of 0.40.0 by the change of priority: those rows cost cycles and
play as the plain player. mkv.py writes its probes into
$W/v40/tunes/step4: g1 to g5 the gap to a square and to a source of one
row (decision 2), d1 to d4 a deferred start after a row of pass 3b
(decision 3), e1 to e4 a marker before the last row (decision 6). They
were not run. A scan of the logs of pass 3b found 0 gaps from a followed
source that plays once to a square or to a source of one row in the kit,
the fix set, z and p.

## Checks

Steps 1 and 2, test_ymxr.py as in base:

- The quick gate: 0 cells failing, 1,092 s. Static: cores473 compares
  131 and finds 2 differing, YMXR_prg and YMXR_prg-mixed, as in 0.39.0
  (above); bvar 0 failing; far 0 in 96 cores, the nearest 32,098; padfar
  0 in 32 of 32; disp8 0 of 160 out of range; 32 cut, 0 failed.
- `-ticked -map` and `-ticked -map -defer` on the fix set, z1 to z4, p1
  to p14, q1 to q12 and n1 to n6: each 56 tunes, 0 left out, 497,750
  ticks, 0 failing lines, playing as the plain player.

Step 3 and the rule of TickModel, test_ymxr.py with the rule and the rig
agent's hunks:

- The 12 near runs of step 3 (above).
- The quick gate: 0 cells failing, 765 s; the static checks as above.
- `-ticked -map` and `-ticked -map -defer` on the same 56 tunes: each 0
  left out, 497,750 ticks, 0 failing lines, playing as the plain player.
  The model follows 22,750 starts (21,750 with test_ymxr.py as in base),
  261,750 ticks (239,750), 16,250 halts (15,250) and 24,500 rows of pass
  3b (24,000); 10,000 deferred starts; 0 starts and rows change a timer
  the model does not follow.
- `-advance -map -defer` on the same 56 tunes: 0 failing lines; 22,750
  starts followed, 10,000 deferred starts.

At the end, test_ymxr.py with the rule alone, as core.patch has it:

- p11 under `-advance -defer -map` and `-ticked -defer -map`: the table
  above.
- `mvn -q process-classes`: exit 0.
- `mvn -q test -Dtest='BinariesTest,LinkTest,ReachTest,BufferedDocTest'`:
  the first run failed
  BinariesTest.aBufferedTwinIsTheSizeTheDocumentReads,
  `expected: <5020> but was: <5012>`: BINARIES.md 2.1 has the bytes the
  ring adds, which steps 1 and 2 change (the docs, below). With the two
  figures updated: 77 tests, 0 failures (BinariesTest 51,
  BufferedDocTest 7, LinkTest 17, ReachTest 2).
- `sh $W/r3/cutbuf.sh $W/v40/core`: 32 cut, 0 failed.
- The style check: 0 hits in buffer.S, effect.S, emits.S, sync.S,
  doc/BINARIES.md, these notes, mkv.py, table.py and rowread.py.
  test_ymxr.py has 34 hits, the 34 of base's: 0 in the lines changed.

## The docs

One sentence of doc/ changes, BINARIES.md 2.1, the bytes the ring adds,
which BinariesTest reads:

    `YMXR_sndh-buf.bin` is 5,012 bytes larger than `YMXR_sndh.bin`, and
    `YMXR_sndh-defer-map-buf.bin` 16,596 bytes larger than
    `YMXR_sndh-defer-map.bin`.

0.39.0 has 5,020 and 16,910. The same 5,020 in RELEASES.md is of the
0.39.0 entry, and stays. No other sentence describes a rule these steps
change: buffered.md describes the following without the cost of its
tests, and tools.md's `-advance` and `-ticked` do not describe which
deferred starts the model follows.

## The patch

$W/v40/core.patch, `diff -ruN --exclude=target base core` from $W/v40:
buffer.S, effect.S, emits.S and sync.S; test_ymxr.py with the rule of
TickModel alone; doc/BINARIES.md; and go/binaries/data of the 32
buffered cores as the build and the cut wrote them, the .bin files
listed as differing and the .pieces files as text, most of its 78,408
lines. Applied to base's test_ymxr.py with the hunks of the rig agent
(advance_tune, halted, install), in either order, the diff of
test_ymxr.py makes the file the checks of step 3 ran with.
