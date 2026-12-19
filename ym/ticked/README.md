# Buffered playback tests

Each file lists consecutive single-tune YMXS structures. The 68000 rig's
`effects_tune` combines starts, recuts and remaps. `bin/ymxs-to-ymxr`
converts them for the [buffered tick check](../../doc/buffered.md#tests).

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
| `rows.json` | q1 to q12 use lookup. Rows change a timer without restarting a source that plays once. Other starts preserve the timer or place. |
| `gaps.json` | g1 to g6 test gaps from a source that plays once to a square or a one-row source and back. The first square start can preserve the timer and place. In g7 a gap between squares ends the model's count and tests the reads in the warning. All use lookup. |
| `deferred-rows.json` | d1 to d14 defer a start after a select, count, gap, recut or switch. In d15 and d16 a switch starts a source that plays once. After it halts, the rows defer a start, start again and recut. In d17 a switch selects a square cut to its second row, followed by a stop and start. All use lookup and deferred start. Only the rig reports failures for d10 and d11 because it compares the frame of each switch. |
| `pending-rows.json` | n1 to n5 use three timers per tune with lookup and deferred start. While a start is pending, rows write the running timer's count and select (SPEC.md 4.8). Cases n1 to n4 cover a count, prescaler, timer reset, place reset, rows after the switch, a source that plays once and replaced or dropped starts. Case n5 covers a recut between two counts, a source that plays once under a cut and the gap after the switch. |
| `dropped-starts.json` | m1 to m5: a row that drops a deferred start before its switch, and a deferred start after the halt of the source that row or a later one started, three timers a tune. m1 to m4 drop it by a start of a source that plays once or loops and by a stop, after a row that wrote the rate, beside a running source that plays once, and after a switch; m5 has a cut, a recut while the start is pending, and on Timer D a start that resets the timer and the place; on the core with the lookup and the deferred start |
| `markers.json` | e1 to e8: a select, the gap, a deferred start and a remap on the fall, a source that plays once, with bit 7 of its row 5 set in the tune file after the converter writes it, a marker before the last row (SPEC.md 3.2.2); e5 to e7 on the core with the lookup, e8 on the core with the lookup and the deferred start |

`-ticked` reports select reads where the timer and buffered model differ.
`TickedTest` and `ticked_test.go` check the tools' predictions.
`ParityTest` compares Java and Go warnings.
