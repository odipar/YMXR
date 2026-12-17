# load

The tunes of the warning of the load (tools.md 12.6): `loads.json`, a
YMXS structure of twenty tunes of two rows, each with the ticks of one
kind at a steady rate.

| tunes | what they are |
|---|---|
| l1, l2 | a source of one row, and a square |
| l3 to l5 | sources of one to three columns |
| l6, l7 | counted sources of one and two columns |
| l8 to l10 | sources of one to three columns under a cut |
| l11 to l13 | copy from frame on targets of one to three columns |
| l14 to l16 | a target of a sync at 1 and at 4 steps, and copy from frame on one |
| l17, l18 | sources of one and two columns through a transformation |
| l19, l20 | two timers of two columns, at 19,200 and at 15,360 ticks a second |

The ticks of l1 to l19 need more cycles than an 8 MHz ST has, and those
of l20 need 95% of them. `LoadTest` and `load_test.go` compute each tune's
warning from the figures of performance.md, The cycles of a tick on the
ST, and `ParityTest` requires the same warnings of the Java and the Go
tools.
