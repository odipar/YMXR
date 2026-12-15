# ticked

The tunes of the buffered core's check of the ticks (buffered.md, decision
17): YMXS structures, each a multi of one tune a structure, one structure
after another. `effects_tune` of the 68000 rig (`68k/test/emu/test_ymxr.py`)
wrote each from a table of the starts, the recuts and the remaps of its
timers, and `bin/ymxs-to-ymxr` converts each to the tune file the rig
plays.

| file | what it is |
|---|---|
| `probes.json` | p1 to p10: starts of a source that plays once, recut, remapped and restarted around the halt, on the core with the lookup |
| `deferred-probes.json` | p11 to p14: the same around a deferred start, on the core with the lookup and the deferred start |
| `warned.json` | w1: a remap after the halt of a start of a source that plays once whose row leaves the place as it is, after a source that loops and a row that writes the count alone, which ends the model's count, on the core with the lookup: the reads of the warning |
| `loops.json` | s12: a remap and a select after the halt of a start of a source that plays once whose row leaves the place as it is, after a start of a source that loops whose row resets the timer and the place, from which the model counts the place; s2: the same start after no source; on the core with the lookup |
| `copies.json` | c4, c4p and c4b: copy from frame beside a deferred start, in the frame of a start the model has not read, over a start the model leaves pending, and while another timer has a start pending, on the core with the lookup and the deferred start |
| `resolves.json` | s15: a remap after the halt of a recut of a lookup kind, whose resolve of the recuts writes the select, on the core with the lookup |
| `deferred-starts.json` | the twenty cases of the rig's check `deferred`, one at 200 Hz |
| `rows.json` | q1 to q12: rows that change the timer of a source that plays once without a start, and starts whose row leaves the timer or the place as it is, on the core with the lookup |
| `markers.json` | e1 to e6: a select, the gap and a remap on the fall, a source that plays once, with bit 7 of its row 5 set in the tune file after the converter writes it, a marker before the last row (SPEC.md 3.2.2); e5 and e6 on the core with the lookup |

The rig plays each at `-ticked` and reports the reads of a select where
the buffered core's model of the ticks and the timer differ.
`TickedTest` and `ticked_test.go` require the same reads of the tools'
model, and `ParityTest` the same warnings of the Java and the Go tools.
