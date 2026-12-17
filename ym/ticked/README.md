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
| `lengths.json` | w2: w1 at 108 Hz, whose source halts 22,770 MFP cycles after its start, past L0 of 22,755.6 and before the 22,784 of the program's frame from Timer C, on the core with the lookup: the reads of the warning in a program alone |
| `loops.json` | s12: a remap and a select after the halt of a start of a source that plays once whose row leaves the place as it is, after a start of a source that loops whose row resets the timer and the place, from which the model counts the place; s2: the same start after no source; on the core with the lookup |
| `copies.json` | c4, c4p, c4b and c5: copy from frame beside a deferred start, in the frame of a start the model has not read, before a deferred start after a rate change, while another timer has a start pending, and before two deferred starts after a rate change, on the core with the lookup and the deferred start |
| `columns.json` | h1 to h6: a target whose first register's place is past the source's first row. h1 is a source of two columns that plays once on setNoiseA, with a rate change and no deferred start, on every core; h2 to h4 are deferred starts from and to a source of two columns on setNoiseA, and h5 and h6 two deferred starts after copy from frame on syncToneC, on the core with the lookup and the deferred start |
| `resolves.json` | s15: a remap after the halt of a recut of a lookup kind, whose resolve of the recuts writes the select, on the core with the lookup |
| `deferred-starts.json` | the twenty cases of the rig's check `deferred`, one at 200 Hz |
| `rows.json` | q1 to q12: rows that change the timer of a source that plays once without a start, and starts whose row leaves the timer or the place as it is, on the core with the lookup |
| `gaps.json` | g1 to g6: the gap from a source that plays once to a square or a source of one row, and back, and a first start of a square whose row leaves the timer and the place as they are; g7: the gap from a square to a square, which ends the model's count: the reads of the warning; on the core with the lookup |
| `deferred-rows.json` | d1 to d14: a deferred start after a select, a count, the gap, a recut or a switch; d15 and d16: a deferred start after the halt of a source that plays once, which a switch started, and another start and a recut after it; d17: a stop and a start after a switch to a square under a cut of its second row; on the core with the lookup and the deferred start; d10 and d11 fail on the rig alone, which compares the frame of each switch |
| `pending-rows.json` | n1 to n5: rows that write the running timer while a deferred start is pending, whose count and select are the running timer's (SPEC.md 4.8), three timers a tune. n1 to n4 have a count, a prescaler, a timer reset and a place reset, rows after the switch, a running source that plays once, a start replaced and one dropped; n5 has a recut between two counts, a source that plays once under a cut, and the gap after the switch; on the core with the lookup and the deferred start |
| `dropped-starts.json` | m1 to m5: a row that drops a deferred start before its switch, and a deferred start after the halt of the source that row or a later one started, three timers a tune. m1 to m4 drop it by a start of a source that plays once or loops and by a stop, after a row that wrote the rate, beside a running source that plays once, and after a switch; m5 has a cut, a recut while the start is pending, and on Timer D a start that resets the timer and the place; on the core with the lookup and the deferred start |
| `markers.json` | e1 to e8: a select, the gap, a deferred start and a remap on the fall, a source that plays once, with bit 7 of its row 5 set in the tune file after the converter writes it, a marker before the last row (SPEC.md 3.2.2); e5 to e7 on the core with the lookup, e8 on the core with the lookup and the deferred start |

The rig plays each at `-ticked` and reports the reads of a select where
the buffered core's model of the ticks and the timer differ.
`TickedTest` and `ticked_test.go` require the same reads of the tools'
model, and `ParityTest` the same warnings of the Java and the Go tools.
