# Timer load warnings

[loads.json](loads.json) contains twenty YMXS tunes of two rows each.
Each uses a steady tick rate to test the load warning (tools.md 12.6).

| tunes | what they are |
|---|---|
| l1, l2 | a source of one row, and a square |
| l3 to l5 | sources of one to three columns |
| l6, l7 | counted sources of one and two columns |
| l8 to l10 | sources of one to three columns under a cut |
| l11 to l13 | copy from frame on targets of one to three columns |
| l14 to l16 | a target of a sync at 1 and at 4 steps, and copy from frame on one |
| l17, l18 | sources of one and two columns through a transformation |
| l19, l20 | Two timers with two-column sources. Each timer runs at 19,200 ticks per second in l19 and 15,360 in l20. |

Cases l1 to l19 exceed the 8 MHz ST budget. Case l20 uses 95%. `LoadTest`
and `load_test.go` derive warnings from [ST tick
costs](../../doc/performance.md#the-cycles-of-a-tick-on-the-st).
`ParityTest` compares Java and Go warnings.
