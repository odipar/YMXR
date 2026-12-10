# The timer schedule in the Go tools (odipar/YMXR#473)

A prototype in a copy of main (0.37.0, 31e8e37), package `go/schedule`:
`/private/tmp/claude-504/s/030295990810/scratchpad/sched/main/go/schedule`.
The repositories and their git state are as they were.

## 1. A reference player in the tools

Neither side has one that steps timers tick by tick. `go/trace/replay.go`
(used by `go/check`) and `src/main/java/org/ymxr/Replay.java` model the
reader of SPEC.md 7 a frame at a time; their comments place ticks, source
places and pending starts outside the model. They lack the MFP state of
each timer (mode, count, pending data, phase), source places, ticks, the
running cut, pending starts and halts. The only tick-level reader is the
rig's `class Model` with `class Timers` in `68k/test/emu/test_ymxr.py`.
The package ports it.

## 2. The package

- `timers.go`: `Timers`, the rig's MFP model (decision 9) in float64 with
  frame-relative phases; Python's float floor division is `floorDiv`.
- `player.go`: the reference player. Per frame, SPEC.md 4.3 for each
  effect, the copy and sync reads, then the ticks of 5.1 to the frame's
  end. It records each halt (frame, effect, cycle, frames since restart)
  and each frame-time read with the exact answer, whether the timer counts
  at the play call before the row. Kinds: remap, recut, arming, sync
  start, copy, busy, and two the frame leaves unused, reset (a reset row
  of a tune that maps a value) and voices (a sync row, an effect whose
  target is off the synced voice). A tune with a claim list is an error.
- `following.go`: following, as buffer.S's `ymxr_model`, and the same
  model without the halt (the rows alone).
- `schedule.go`: `Build(tune, g)` plays the first pass and one loop pass
  at L0 = 2,457,600 / rate and returns a `Schedule`:
  - `Hard`: effects where following answers a used read other than the
    exact model (rule step 2). Hard is not 0: the subtune is hard.
  - `Strict`: the same over every read, unused ones included.
  - `Effects`: Hard plus each effect the rows alone answer wrong (step 3).
  - `Follows`, `Tracked`: the cost input. Effects that start a source
    that plays once (following runs), and those pass 3a tracks.
  - `Verdict`, `Bits` (a byte a row), `Changes` (row, halt, frames since
    restart, margin), `Tau` (step 5, 4,095 cycles at most).

## 3. Parity

References: `ref/ref.py` (the plain core under the rig's Timers) and
`ref/ref3e.py` (pass 3e, 46309af: `schedule_run` and `wrong_reads`, the
buffered core without a block, so it runs following), both in
`/private/tmp/claude-504/s/030295990810/scratchpad/sched/ref`. Test data:
67 tunes (54 of s3b, s3d and s3-design, 10 kit, Dopaminehufter, 2
crafted), in `testdata/{reference,verdict,classes}.jsonl`.

| test | checks | result |
|---|---|---|
| TestHaltsAsTheRig | every halt (frame, effect, cycle) as the rig's, exact float | 67 of 67 |
| TestHaltsAsTheRig | each exact answer against the plain core's first read of the control register | 67 of 67 |
| TestFollowingAsTheBufferedCore | following's answer each frame as the 3e core's select | 59 of 59 |
| TestFollowingAsTheBufferedCore | each read of the 3e core a model read, and back | 59 of 59 |
| TestFollowingAsTheBufferedCore | Strict as `wrong_reads` | 59 of 59 |
| TestCostAsTheSurvey | Follows and Tracked as the survey's classify.py | 65 of 65 |
| TestVerdicts, TestSchedules | the figures per tune below | pass |

The 3e core does not run 8 tunes: fallback (init -1) and 7 kit tunes with
a deferred start, a cut or copy from frame. Their verdicts rest on the
halts and the exact answers. Dopaminehufter: 9,954 frames, 238 halts,
1,926 reads of the 3e core, which runs it in 100 s.

Hard, Strict and Effects are masks, bit e for effect e; tau in cycles.

| tune | Hard | Strict | Effects | verdict | rows of the column | tau |
|---|---|---|---|---|---|---|
| kit-cuts (4 recut reads) | 1 | 1 | 1 | scheduled | 3, 8 | 648 |
| kit-deferred (2 arming reads) | 1 | 1 | 1 | scheduled | 5, 32 | 4,095 |
| crafted-gapped | 1 | 1 | 1 | scheduled | 1, 9 | 4,095 |
| crafted-drifting | 1 | 1 | 1 | tracking | | |
| map-v2, v4, v5, v6, v8, two more map tunes | 0 | 1 or 4 | 0 | following | | |
| kit-sync (4 voices reads; the 3e core leaves it to later) | 0 | 4 | 0 | following | | |

Every other tune: following, each set 0. Dopaminehufter is not hard;
Follows 7, Tracked 3. The map tunes differ only at reset reads: the 3e
core reads the select on each reset row of a tune that maps a value and
uses it for the row's remap alone, and these rows have none. kit-sync
differs at voices reads. The rig's verdict counts every read, Strict;
Hard counts the reads of the issue's table.

## 4. The Java side

`Replay.java` is frame only, so Java needs a port of the four files,
1,128 lines of Go without tests, and the test data above. The halts
compare as exact doubles. Go on arm64 may fuse a multiply and the add
after it, and Java does not; the halts agree on this arm64 Mac, and a
port that rounds each product before its sum matches the rig's Python.

## 5. Left for stage 5

- The block and the column (design note, section 4): the 8 bytes, tau in
  1/16 of a cycle, column C - 1 packed with the table, version 17.
- Tracking: here a set bit at a play call where the timer counts and
  did not halt the frame before. The note's test, other bits in the
  loop's pass, agrees on the four tunes above; it marks tracking where a
  halt falls in frame R - 1, which sets row RR in the loop pass alone.
- Claim lists; G above 0 (the rig's is 0); the correction (section 6).
- Hard or Strict as the rule: 8 tunes differ, each at an unused read.
- A choice on cost: Follows is the input; the cycles are the rig's.
- Regenerating test data needs the rig: WRITE=1 writes the crafted tunes,
  then ref.py and ref3e.py (ABS=1 for Dopaminehufter).
