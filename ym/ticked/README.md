# Buffered playback tests

Each file lists consecutive single-tune YMXS structures. The 68000 rig's
`effects_tune` combines starts, recuts and remaps. `bin/ymxs-to-ymxr`
converts them for the [buffered tick check](../../doc/buffered.md#tests).

Use lookup for timer stops and warnings. Deferred cases also need
deferred start support.

## Timer stops and warnings

| File | Cases | Coverage |
|---|---|---|
| `probes.json` | p1 to p10 | Recut, remap and restart a play-once source around halt. |
| `deferred-probes.json` | p11 to p14 | Same probes around a deferred start. |
| `warned.json` | w1 | A count-only row after a loop ends the model's count. Start a play-once source without resetting place, then remap after halt. Check warning reads. |
| `lengths.json` | w2 | w1 at 108 Hz. Halt after 22,770 MFP cycles falls between L0 (22,755.6) and Timer C frame end (22,784). Only the program warns. |
| `loops.json` | s12 | Start a loop resetting timer and place. The model counts from here. Start a play-once source preserving place. Remap and select after halt. |
| `loops.json` | s2 | Same start without a preceding source. |
| `resolves.json` | s15 | Remap after a recut lookup source halts. Recut resolution writes select. |
| `rows.json` | q1 to q12 | Timer changes without restarting a play-once source. Other starts preserve timer or place. |
| `gaps.json` | g1 to g6 | Gaps between play-once and square or one-row sources in both directions. First square can preserve timer and place. |
| `gaps.json` | g7 | Gap between squares ends the model's count. Check warning reads. |

## Columns and markers

In `columns.json` the first register's place is past the source's
first row. Cases h2 to h6 use lookup and deferred starts.

- h1 uses a two-column play-once `setNoiseA` with rate change and
  immediate start on every core.
- h2 to h4 defer starts from and to two-column `setNoiseA`.
- h5 and h6 defer two starts after copy from frame on `syncToneC`,
  after a rate change or a gap before a loop.

In `markers.json` (e1 to e8), set bit 7 of row 5 after conversion
to mark the play-once source `fall` early (SPEC.md 3.2.2). Check
select, gap, deferred start and remap. Cases e5 to e7 use
lookup and e8 adds deferred support.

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

**`dropped-starts.json`.** Drop a deferred start before switching.
Defer again after a source started then or later halts. Cases m1
to m4 drop by start (play once or loop) or stop after a rate write,
beside a play-once source or after switching. Case m5 adds a cut,
recut while pending and Timer D start resetting timer and place.

## Comparison

`-ticked` reports select reads where the timer and buffered model differ.
`TickedTest` and `ticked_test.go` check the tools' predictions.
`ParityTest` compares Java and Go warnings.
