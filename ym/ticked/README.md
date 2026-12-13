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
| `deferred-starts.json` | the twenty cases of the rig's check `deferred`, one at 200 Hz |
| `rows.json` | q1 to q12: rows that change the timer of a source that plays once without a start, and starts whose row leaves the timer or the place as it is, on the core with the lookup |

The rig plays each at `-ticked` and reports the reads of a select where
the buffered core's model of the ticks and the timer differ.
`TickedTest` and `ticked_test.go` require the same reads of the tools'
model, and `ParityTest` the same warnings of the Java and the Go tools.
