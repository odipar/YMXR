# Buffered playback tests

These tunes test the ticks of a buffered core. Such a core prepares
frames ahead, and so has to predict what each timer will be doing. Each
case is a situation where that prediction is difficult. A file is a list
of YMXS structures with one tune each. The [buffered tick
check](../../doc/buffered.md#tests) converts them with
`bin/ymxs-to-ymxr`. The rig also makes tunes at random, in
`generated_tune` (`-generated`), with starts, recuts and remaps
together.

The cases for timer stops and warnings need a core with lookup, and the
deferred cases also one with deferred starts.

## Timer stops and warnings

| File | Cases | Coverage |
|---|---|---|
| `probes.json` | p1 to p10 | Recut, remap and restart a play-once source around halt. |
| `deferred-probes.json` | p11 to p14 | Same probes around a deferred start. |
| `warned.json` | w1 | A count-only row after a loop ends the model's count. Start a play-once source without resetting place, then remap after halt. Check warning reads. |
| `lengths.json` | w2 | w1 at 108 Hz. Halt after 22,770 MFP cycles falls between L0 (22,755.6) and Timer C frame end (22,784). Only the program warns. |
| `loops.json` | s12 | Start a loop resetting timer and place. The model counts from here. Start a play-once source preserving place. Remap and select after halt. |
| `loops.json` | s2 | Same start without a preceding source. |
| `loops.json` | s13 | Start a play-once source preserving timer and place after copy from frame through a transformation. |
| `resolves.json` | s15 | Remap after a recut lookup source halts. Recut resolution writes select. |
| `rows.json` | q1 to q12 | Timer changes without restarting a play-once source. Other starts preserve timer or place. |
| `gaps.json` | g1 to g6 | Gaps between play-once and square or one-row sources in both directions. First square can preserve timer and place. |
| `gaps.json` | g7 | Gap between squares ends the model's count. Check warning reads. |

In s12, s2, s15, q4, q7 and e2 a row changes the rate after the end of a
source. The converter leaves the columns of that row unset, so the test
sets them in the tune file, as release 0.45.0 wrote them.

## Columns and markers

In `columns.json` the first register's place is past the source's
first row. Cases h2 to h6 use lookup and deferred starts.

- h1 uses a two-column play-once `setNoiseA` with rate change and
  immediate start on every core.
- h2 to h4 defer starts from and to two-column `setNoiseA`.
- h5 and h6 defer two starts after copy from frame on `syncToneC`,
  after a rate change or a gap before a loop.

In `markers.json` (e1 to e10), set bit 7 of row 5 after conversion
to mark the play-once source `fall` early (SPEC.md 3.2.2). Check
select, gap, deferred start and remap. Cases e5 to e7, e9 and e10
use lookup and e8 adds deferred support. In e9 (`setNoiseA`) and e10
(`setVoiceA`) the marker is not in the last column (SPEC.md 2.1).

## Deferred starts

- `deferred-starts.json` covers the twenty `deferred` checks, one
  at 200 Hz.
- `copies.json` combines copy from frame and deferred starts (c4,
  c4p, c4b, c5). Cases include a start missed by the model in the
  same frame, one or two deferred starts after a rate change and a
  pending start on another timer.
- `deferred-rows.json` d1 to d14 defer after select, count, gap,
  recut or switch. Only the rig detects d10 and d11 failures by
  comparing switch frames. In d15 and d16 a switch starts a
  play-once source. After halt, defer, restart and recut. In d17
  switch to a square cut to row two, stop and start.

The next two files use three timers per tune.

**`pending-rows.json`.** Write count and select on the running
timer during a pending start (SPEC.md 4.8). Cases n1 to n4 cover
count, prescaler, timer and place resets, rows after switching,
play-once sources and replaced or dropped starts. Case n5 covers
a recut between counts, play once under a cut and a post-switch gap.
Case n6 covers a mapping in one row with a prescaler, a place reset
and both resets.

**`dropped-starts.json`.** Drop a deferred start before switching.
Defer again after a source started then or later halts. Cases m1
to m4 drop by start (play once or loop) or stop after a rate write,
beside a play-once source or after switching. Case m5 adds a cut,
recut while pending and Timer D start resetting timer and place.

**`restored-starts.json`.** Restore a timer and claim it again. Cases
r1 to r3 restore after a switch, before a later deferred start and
with no start pending. Case r4 restores while a play-once source runs,
case r5 in the row of a deferred start, and case r6 in the row of a
start that resets timer and place.

**`fractions.json`.** Change the prescaler before and after a deferred
start. In `near` the play call makes the start (`-near102`).

## Recuts near a frame

**`near-recuts.json`.** Cut a play-once source to one row. Three timer
periods are one frame, so the next tick is due at the play call and
comes after it. Cases k1 to k6 also write the count, mapping,
prescaler, place reset or timer reset in that row. `-near102` and
`-near506` test them.

## Recuts with a timer reset

**`reset-recuts.json`.** Start a play-once source without resetting
place, so that the model does not follow it. The next row recuts it and
resets the timer. Cases v2 to v5 add a start without a cut, a mapping
and two columns. In v6 a deferred start is pending. In v7 the source has
ended, and its old cut stays.

## Starts after a source that plays once

**`later-starts.json`.** A play-once source halts, and a row starts
another source with a new prescaler and count. That row resets the
place, the timer or neither. In u2 the start is on a sync target, and
the voice must sync there. In u4 it is of a pitch source of one row.
Each tune has a cut, so that the core has the lookup.

## A recut and a remap in one row

`recut-remap.json` has six tunes for the linker: r1 to r6. In each, a
row sets the cut and the mapping of a running source. The source has one
column (r1, r2), two (r3, r4) or three (r5, r6). The mapping goes from
the identity to a transformation in r1, r3 and r5, and back in the
others. They play on linked players, and are not part of the buffered
tick check.

## A restore of the timer of copy from frame

`restored-copies.json` has two tunes in which copy from frame runs on a
timer that the claim list restores: on R8 (c6), and on R0, R1 and R8
(c7). The rows after the restore write these registers again (SPEC.md
4.1.1, 4.4).

## Sources that play once, beside cuts

`once-and-cuts.json` has a source that plays once, a reset of its place
and a mapped cut on one timer (o1). For `LinkTest` and `loops_test.go`,
o2 and o3 are a set: o2 has a cut on Timer A, and o3 has a source that
plays once on Timer A and a cut on Timer B.

## A new prescaler on a running timer

`prescalers.json` has three tunes for each timer. In t1 to t4 a row sets
another prescaler on the running timer. In t5 to t8 deferred starts do
that, in a play call and in the routine for a late one. Before such a
write the player reads the data register (SPEC.md 1.9.4). The rig
requires that read of both players, in every tune.

In t9 to t12 every row sets another prescaler and another count:
prescaler 4 with count 71, or prescaler 64 with count 4. A tick of the
timer must not come between the two writes (SPEC.md 1.9.4). With the new
count 4 at the old prescaler 4 its period is about 52 cycles. That is
shorter than a tick, so the play call does not end. With `-timed` a play
call of 1,000 ticks is an error. With `-masked` the interrupt level must
be 6 or 7 from the first write to the second.

## The time that interrupts wait

`masked.json` has four tunes for `-masked`, each with an operation in
every row beside a sample of 7,979 Hz on Timer A. In m1 that is a sync
of length 16 on three voices. In the others it is an operation on Timer
B: a recut beside a pending start (m2), a start of three columns with a
cut and a transformation (m3), and a deferred start that replaces a
pending one (m4).

## Comparison

`-ticked` reports each read of a select where the timer and the model of
the buffered core differ. The tools warn about such tunes. `TickedTest`
and `ticked_test.go` check these warnings, and `ParityTest` compares
those of Java and Go.
