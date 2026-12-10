# Stage 3 of odipar/YMXR#473: the tick model and the report

The working tree of ~/git/YMXR-473 (on 2628548), spot checks only, with
the scripts in `s3-design/tools/`. Cycles are 68000 cycles, times MFP's.

## 1. The halt and what reads it

A source that plays once ends at the tick that reads past its last row
(TICK's marker row through the loop word TICK_ONCEW, TICKC's compared
place, the lookup kinds through `ymxr_tickN_halt`; SQUARE and ONEROW never
halt). The halt writes select 0 (`andi.b #keep,ctrl`, C and D keep the
other timer's bits), clears the pending bit and returns; vector, IER, IMR,
data register, loop word and place keep their values, so a later select
without a start runs one tick at the last row and halts again. The model's
halt sets FX_SELECT to 0 at its time; today FX_SELECT keeps the select.

Frame-time reads of "the timer counts", of FX_SELECT when buffered:
`_remap`, `_rmk`, `_xunset` (2c), SBUSY, `ymxr_ssel`, `ymxr_cread`,
`ymxr_cregs`, `ymxr_cxon`, `ymxr_remap`, the arming (stage 4).

halts.py (plain core, -ticked's ticks, 400 frames): counted, the two
envelopes, four-timers, the two preempts, the three turricans and voices
halt 6 to 23 times, with masked writes alone after. The others:

| tune | halts | reads after a halt |
|---|---|---|
| sync-starts | 34 | `ymxr_ssel` 34, each after a reset in its row |
| map: a remap and a retune with timerReset on a stopped timer kept by a start | 51 | `_rmk` 50, `_remap` 17 |
| map: sources that play once on seven lookup kinds, two effects | 117 | `_rmk` 116 |
| map: sources that play once on seven lookup kinds, one effect | 118 | `_rmk` 117 |
| map: starts through a new mapping with placeReset clear while a source ticks | 33 | `_rmk` 16 |
| cuts-nodefer (2c) | 80 | `_xunset` 80, `_rmk` 79 |
| sync-nodefer (2d) | 25 | `ymxr_tbusy_1` 149, `ymxr_cread` 74, `ymxr_cxon` 50 |

`-map -ticked -frames120` passes on the remap fixture and the one-effect
fixture (330 and 410 ticks): the starts after a halt rewrite the page, so
the stale select reaches the record (FX_RUN, the page byte) and not the
chip.

## 2. The rig's tick conventions

`Timers` (test_ymxr.py 1894 to 2020): `phase`, the time from the frame's
start to the next tick, moves by the period at each fire (`phase <
clocks`, time order, a pending count reloaded) and by `-clocks` after the
frame for running timers; play-call writes apply at `now` 0; a select on
a timer loaded while stopped restarts at `now + period`, any other keeps
`phase`. Against the MFP (SPEC.md 1.9):

1. A stop at a tick at `t` freezes `phase` at `t + T`, so a later select
   without a load fires `t + T` into the restart frame; the MFP's counter
   is full after the reload and fires `T` after the restart.
2. `scaled` is False in -ticked: a select on a running timer keeps the
   remaining time, where the MFP keeps the count. The Hatari check sets it.
3. A data register reads as the value written.
4. IPR writes are ignored.
5. Ticks fall between play calls: G is 0.

Stage 3 changes 3 (the issue: "the rig reads a timer's data register as
its count at the read"): a read hook returns `ceil(phase / P)` while the
timer runs. 1 and 2 move both cores' reference alike (question 3).

## 3. The model

The model follows a source whose end is an event: a source that plays
once, a cut's source (2c), an armed start's running source (stage 4). For
a repeating source FX_SELECT records whether the timer counts.

Times are longs of whole MFP cycles. Workspace: WS_L, the frame's length
from the rate (49,152 at 50 Hz) with a byte of 1/256, 0 at every rate
dividing 2,457,600; WS_NEXT, the earliest event's time; WS_LEFT, the time
from the frame being prepared to it, with a byte of 1/256. Per effect, 16
bytes more: FX_MARK, a byte the start writes; FX_T, prescaler x count, a
word; FX_TICK, a tick's time; FX_END, the halt's time; FX_FROM, FX_FIRST
at the setup: a start of another source changes FX_FIRST and so ends the
following.

Setup, in the model pass at the head of the next advance:
`FX_TICK = start + T`, the start at the play call;
`FX_END = FX_TICK + (R - 1 - p) x T`, p the row the start writes, one
`mulu`; WS_NEXT and WS_LEFT to the earlier event. Pass 3a checks each
kind's halt tick against the rig. Event: where WS_LEFT goes negative, the
pass sets FX_SELECT to 0 for each followed effect whose FX_END is before
the frame's start (the plain core reads 0 at play after the tick) and
finds the next event.

A row that changes a followed timer without starting a source marks it on
a path a start does not run: a reset (restart at the play call), a count
(the period changes after the next tick), a select (rescaled where
`scaled`), a stop (the following ends). A select on a halted timer runs
one tick at the last row, then the halt; convention 1 sets its time.

The gap: a source that plays once started with the control column unset, or
bit 5 at 0, inherits the phase and place of the source before it, and a
repeating source has no anchor. In scope: map "starts through a new
mapping", rows 5 and 18 (source 2, R 16, after source 1, R 4, reset at row
0, T 5,000). Every other start of a source that plays once (kept.py) is at
row 0 after a reset, apart from select starts (bit 7, a count, no reset) in
2c and 2d tunes. An anchor at every restart closes it (question 2), as
stage 4's armed starts need.

## 4. The per-frame update and its cost

Each advance subtracts WS_L from WS_LEFT (`sub.b`, `subx.l`) and branches:
50 to 70 cycles in every frame of every tune. F (decision 2) is measured on
the same advances, so F and every frame rise alike and the margins stay as
they are, while the ST pays the constant each frame; patched in only where
a source is followed, it counts in full against those tunes. Per followed
source: the mark, one store of 12 to 16 cycles on the plays-once branch of
the start's emitters (`bne.s .loop` in ymxr_etick, ymxr_elk, ymxr_elkind);
the setup, about 400 with a `divu` for L mod T (section 5), in the next
frame; the event, about 300, after the halt.

Four-timers sets the margin. Rows 30 and 930 start all four effects with
a reset; effect 1 starts source 2 there (plays once, R 40, T 10,000, 9.8
frames to its halt). split1.py:

| build | plain most | both most | over | allowed, F + 40% | margin |
|---|---|---|---|---|---|
| -abs, 3000 frames | 4382 | 6484, frame 930 | 2102 | 2119, F 366 | 17 |
| PC, 40 frames | 4388 | 6412, frame 30 | 2024 | 2125, F 370 | 101 |

On average (-abs) 418 over against 781 allowed; sync-starts and map
"sources that play once ... two effects" have 2,000 and 1,000 to spare at
most (120 frames each). Row 30 pays one mark, inside the 17. An anchor at
each restart (four there) costs 48 to 64 and misses -abs by 31 to 47.
Counting each running timer each frame (the issue's "a few operations for
each running timer in a frame"), 30 to 60 a timer with three or four
running at row 30, misses by 70 or more.

## 5. The report

The play call writes, for each followed timer, the data register (the
count), the pending bit and the handler's place into a report area past the
frame's code in its slot, through reads the advance appends at the frame's
end in one level-7 window: 100 to 130 cycles a timer, or about 85 without
the window and with a second read of the count to detect a tick between.
The advance reads a slot's report when it reuses the slot, four frames
behind, and appends no reads to a frame whose row starts or changes that
effect: four-timers' row 30 has none.

A count c places the next tick in ((c - 1)P, cP] after the play call; the
pending bit and the place fix the tick's number where drift passes a
period. The model's phase at that play is the phase at the last report less
`n x (L mod T)`, n the frames between: one `mulu`, at most n adds. A report
whose interval has the model's phase matches; in the rig every report
does. Otherwise the advance moves FX_TICK and FX_END by the least shift
into the interval, adds it to a sum, and sets WS_L to the nominal length
plus the sum over the frames since the first report (decision 4: the mean,
one `divs`). About 200 cycles a report. Four-timers follows effect 1 for
about 35 frames of each 90-row pass: 117 cycles on average against the
margin of 363; a report every fourth frame, about 30.

## 6. The rig check

After each advance the rig reads WS_LEFT, WS_NEXT, WS_L and per effect
FX_SELECT, FX_MARK, FX_T, FX_TICK, FX_END under the serial of the frame
prepared. Once that frame is played and its ticks fired:

- count: per followed effect, the ticks `FX_TICK + kT` in the frame up to
  FX_END against the ticks the rig fired on that timer;
- halt: the rig's halt (a `_halt` label hit) against FX_END;
- select: per effect, FX_SELECT not 0 against the rig's mode not 0;
- report: every report matches, WS_L stays nominal. A variant with play
  calls off the nominal times (another clock, a jitter) exercises the
  correction, a tick off allowed for four frames after one.

## 7. G

G is at least the variation of the play call's time over the ring's four
frames (decision 1): stage 3 measures it, stage 4 uses it, the rig runs at
G 0. Under Hatari (2.6.1, TOS 2.06) 8,021,247 Hz and 160,256 CPU cycles a
frame make a VBL of 50.053 Hz: 49,100 MFP cycles a frame against 49,152,
a drift of 52 a frame the length estimate removes. G is the largest spread
within four frames of the reports' residuals against the model, over a
few hundred frames of a tune with Timer A at prescaler 4. The tools have
no -buffered before stage 5: the rig's Hatari host calls the advance and
the play call, or a breakpoint at the play call's entry logs Hatari's
frame cycles (the entry's jitter alone). This study ran neither. On an ST
the user runs a PRG that logs each report for a few minutes (or Timer C's
count at the play call, 64-cycle steps, where TOS keeps Timer C), writes
the log to a file and copies it back; the figure is valid for that host.

## 8. Test tunes

In scope, with halts: four-timers (the bound), counted, envelope-counted,
envelope, preempt, Digidrum preempt, the three turricans, voices,
sync-starts, and the four mapped fixtures of section 1. After 2c and 2d:
cuts-nodefer, the cut plays-once fixture, sync-nodefer,
sync-copies-nodefer, sync-start-copies-nodefer. plays-once.ymxr has no
effect.

Missing: a frame-time read of a halted timer in a row without a reset.
Three variants of "sources that play once ... one effect", made as in stage
2b's section 5: V1 a remap after the halt, V2 a select alone on the halted
timer, V3 a count change while the source plays. With the model in, the
select check passes on the mapped fixtures, F moves by 50 to 70, and
-ticked still passes (the record changes alone).

## 9. Passes

Each pass ends with split1.py `-abs` on four-timers, 40 frames (frame 30),
at a margin of 0 or more.
- 3a. The rig: data register reads, the count, halt and select checks.
  The model: WS_L, WS_NEXT, WS_LEFT, the mark, the setup after a reset
  with bit 5 set, the event. Spot checks: `-ticked -frames60`
  four-timers; `-map -ticked -frames120` on each mapped fixture.
- 3b. Rows without a start (reset, count, select, stop, a select on a
  halted timer), the gap as question 2 settles it, V1 to V3. Spot
  checks: `-map -ticked -frames60` on "starts through a new mapping" and
  each variant.
- 3c. The report and the length, the drifting variant, G under Hatari
  (one tune, 300 frames), the ST log build. Spot checks: four-timers
  `-ticked -frames60` with the report check; the drifting variant on
  counted, 200 frames.

## 10. Risks

- Four-timers -abs at most: 17 cycles (section 4).
- A length that is not whole: the rig adds floats, the model 1/256, and
  a tick near a frame's edge can move frames on a long run; a 16-bit
  fraction removes it.
- A kind's halt tick can be one off; G on an ST depends on the host.
- With conventions 1 and 2 kept, the model matches the rig and moves the
  ST's ticks by up to `t` at each restart after a halt.

## 11. Questions for the user

1. Follow only sources whose end is an event, rather than each running
   timer as the issue's tick model defines? The count check then covers the
   followed timers, the select check every timer.
2. The gap: (a) an anchor at every restart through a call init writes
   over `_sel` in the tunes that need it, as for ymxr_ssel (no cost
   elsewhere, four-timers included);
   (b) an anchor at every restart in every tune (four-timers misses -abs
   by 31 to 47); (c) leave it to stage 4, the rig check reporting it.
3. The rig to the MFP for conventions 1 and 2 (both cores' reference)?
4. A report every frame or every fourth, from followed timers alone
   (decision 4: "the running timers")?
5. The constant of 50 to 70 cycles in every tune (inside F), or patched in
   where a source is followed (outside F)?
6. G on an ST: which host, and will you run the log build?
