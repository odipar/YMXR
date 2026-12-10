# Pass 3c of odipar/YMXR#473: the report, the frame's length and G

On stage3-design.md (5 to 7), pass 3b (2e6d32a), g/g-measure.md and
mfp/mfp-check.md; sections 3 and 4 from s3c-design/sim. Times are MFP
cycles, costs 68000 cycles. P is a timer's prescaler, T its period, L the
frame's length, L0 its start value, Lh the host's, J the variation of the
play call's entry over the ring's frames, D a start's place in its frame.

## 1. Where the play call reads the report

Per followed source the advance needs: the ticks since its start, the place's
row less the start's row plus the timer's pending bit (IPRA or IPRB, set from
a reload until the handler runs); the phase, a count c putting the next reload
in ((c - 1)P, cP] past the read; and for L, two reports with no row on the
timer between them, which are (reloads between) x T + (c1 - c2) x P apart. A
level-7 window reads the pending bit, the count, the bit again and the place:
where the bits differ, a count above half the data register came after the
reload. A tick the MFP drops (a reload while one is pending) shows in the
place alone, so the place sets the ticks left.

G over the ring's 4 frames is J where the reads are the frame's first code:
50 to 102, 506 in sync-starts, about 650 for two sync handlers. After the
code and the register block it is J plus up to 487 (four-timers), 477
(counted), 165 (DBA 5) and 664 (sync-starts). At the entry the reads
precede the frame's writes, so a frame whose row starts or changes a
followed timer reports the source before that row. D (up to 543 in
four-timers, 811 in sync-starts) enters a start's time until the source's
first report reaches the advance; read at the end, it enters every report.
Choice 1: the entry; the issue's tick model has the end.

## 2. The cost

A report is an event of the model: WS_LEFT counts the frames to the earlier
of the next event and the next report, so the other frames cost as at pass
3b. The pass emits, as the frame's first code, the call of a play-call
routine with each followed timer's effect and place address after it, and
writes the model's time of that play call into the workspace's report area,
where the routine writes the reads. Estimates from the 68000's timings:

| where | operation | cycles |
|---|---|---|
| play | the call, the window, the return; each timer three `move.b`, the place | 100 + 120 a timer |
| advance | the event, the row's start bits, the call and its values | 230 + 45 a timer |
| advance | a report inside the model's interval (the rig) | 200 a timer |
| advance | a report outside it (an ST): least shift, baseline, mean | 700 a timer |

A report of one timer: about 700 in the rig, 1,200 on an ST. Pass 3b leaves
147 a frame on average in preempt (a source followed 15 frames of 20), 255 in
counted, 388 in four-timers (35 of 90). Every frame misses preempt by about
380; every fourth frame costs about 130 a frame there, 15 inside the bound.
The cost-cut pass moves these margins.

For the bound at the most, the model moves a report a frame on where the row
starts an effect (bit 7 of a source column) or the pass sets up or ends a
source: a source's first report comes two frames after its start, and
four-timers' frames 30 and 31 keep their margins (3 and 13). The advance reads
the report of frame f at its first pass from frame f + 4 on (that slot's frame
has played) whose row starts no effect. Choice 2: every fourth frame, followed
timers alone (decision 8); every eighth where `-split` misses an average.

## 3. The frame's length

L0 is 2,457,600 over the tune's rate (the word at 6); the SNDH tag selects
the host's interrupt alone. A report inside the model's interval, within a
cycle (section 4), leaves the model as it is. Outside it, the advance moves
the source's times by the least shift into the interval and sets L to the
mean of the baselines (a sum of times and of frames, halved past 32,768
frames); a row that writes the timer ends a baseline. In the rig L is L0.

lsim.py: one source from frame 0, play calls at k Lh plus 0 to 12 and J in
15% of the frames (the Hatari traces' shape), report r read at advance r+4.
The largest error of the model's time of the first tick after a play call,
J 100, T 10,000, P 50, every fourth frame (every frame):

| Lh against L0 | frames 4 to 7 | 8 to 15 | 16 to 49 | 50 on |
|---|---|---|---|---|
| 50 Hz tune, PAL VBL, -0.106% | 357 (248) | 411 (230) | 183 (120) | 110 |
| 71 Hz tune, mono, -0.67% | 1,393 (928) | 1,626 (211) | 207 (101) | 111 |
| 50 Hz tune, 1% either way | 2,985 (2,066) | 3,479 (167) | 206 (106) | 111 |
| 50 Hz tune, 60 Hz VBL, -16.7% | 49,317 (32,878) | 57,538 (207) | 199 (109) | 119 |
| 50 Hz tune, mono, -30% | 88,621 (59,080) | 103,392 (211) | 207 (101) | 111 |

T 256 at P 4, T 51,200 at P 200 and every eighth frame reach the same error
from frame 50 on, 520 to 700 at J 506. L is within 2 cycles of Lh by frame
64, 1 by 128 (by 512 at J 506); from frame 50 on the error is J.

Before the mean the band nE covers a host within 1% of the tune's rate, E 1%
of L0 (491 at 50 Hz), then (J+P) over the baseline. In frames s+1 to s+5,
prepared before the first report of a source started at s reaches the advance,
the model times the start at the play call, and the band is G+D+nE. A host far
from the tune's rate puts the first followed source's events off by up to two
(60 Hz) to four (mono) frames until the first mean (s+10), and the effect
plays wrong until its next start; later sources use the measured L. Choice 3:
(a) that; (b) the host writes Lh into the ring's header after init, a change
to the interface of 0.33.0; (c) L from any running timer in the tune's first
16 frames, a change to decision 4.

A model in frames or ticks reads the same report: the place sets the ticks
left, the count the phase x, and the event's frame is r + ceil((x + (ticks
left minus 1) T) / L), one `divu` on a report outside the interval, whose
remainder places the event against the band. L remains MFP cycles.

## 4. L's fraction

At 1/256 of a cycle L at 59, 61, 70 and 71 Hz is off by 0.75, 0.30, 0.29 and
0.63 of 1/256 a frame, a cycle in 343, 868, 896 and 404 frames; at 16 bits in
71,600 to 458,700 frames (20 to 109 minutes); rates dividing 2,457,600 are
exact. On an ST a report moves the phase by up to J, so the drift is harmless.
In the rig the play calls are exact, and where one falls on a whole cycle
(each seventh frame at 70 Hz) a read can fall on a count's edge, where a model
a fraction early reads the next count: the check allows a cycle. tol.py then
finds no report off in 20,000 frames at 16 bits, and at 1/256 the first from
frame 354 (59 Hz) to 915 (61 Hz). Choice 4: 16 bits, the same instructions
(`add.w` for `add.b`), FX_TF, WS_NF and WS_LF words, and a second `divu` for
the mean's fraction.

## 5. The rig

- `-ticked` at G 0: a report outside the model's interval by more than a
  cycle, or WS_L and WS_LF off L0, fails the run.
- `-host Lh -jitter J`: play call k at k Lh + j(k), j as in lsim.py or from
  g-measure's traces. It fails where L is off Lh by more than (J + P) over
  the baseline, or where, 16 frames past the first report, a frame's ticks
  differ from the model's outside a band; it counts those inside for stage
  4, and under `-split` measures the ST's cost of the advance.
- The rig and the model count MFP cycles, so an STE whose MFP runs from
  another clock is another Lh; Hatari runs both MFPs at 2,457,600 Hz.
- After Hatari's restart of a count at a prescaler change, the next report
  moves the phase; the row ends the baseline, so L is kept.

## 6. G

At the entry G is the floor (8 to 12) and one tick handler between the
host's interrupt and the call (50 to 75): up to 102 in a tune that does not
sync a voice, 506 in sync-starts, about 650 for two sync handlers. An
event's band is G + P + nE, plus D before the source's first report; P
leaves it after a few reports where L is not a multiple of P. Choice 5:

- A. One constant, 650: five times the other tunes' band and C's wait.
- B. 110, and 650 in a tune that syncs a voice, which init selects; the
  tools as they are.
- C. Per tune, G from the longest handler of the tune's starts, which the
  tools write into the file (a field in BINARIES.md).
- D. B, and G in the ring's header for a host with longer interrupts
  (ACIA, rasters, level-7 code) to raise after init.

B is the design. G on an ST and an STE comes from g-measure's log program
(choice 6: its build and the machines).

## 7. Passes

- 3c-1, the rig: the report check, `-host`, `-jitter`, 16-bit fractions in
  TickModel. Spot: four-timers `-ticked -frames60`.
- 3c-2, the core: 16-bit fractions, the report event, the routine, reports
  inside the interval. Spot: four-timers `-frames60` and counted `-frames120`
  under `-ticked` with the report check; split1.py `-abs` four-timers 40
  frames, margin 0 or more; `-split` preempt and counted 120 frames.
- 3c-3, the correction. Spot: counted, 200 frames, Lh 49,100.2 at J 100 and
  40,934.4; L against lsim.py's.
- 3c-4, G: a buffered build of g-measure's program under Hatari, one tune, 300
  frames, the report area logged and read against the model; the ST log build
  once the user approves it.