# Timer load warnings

The tools warn if the ticks of a tune leave less than 6,656 cycles of a
frame for the play call on an 8 MHz ST (tools.md 12.6).
[loads.json](loads.json) tests that warning. It has 22 YMXS tunes of two
rows, each with a constant tick rate.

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
| l21, l22 | sources of two and three columns whose coarse half has four values |

In l4, l5, l9, l10, l19 and l20 the coarse half has one value, so their
ticks do not have the write of 15 (SPEC.md 5.1.3).

All tunes except l20 leave less than that, so each must have a warning,
for a player that has one handler for all rows of a source. The linker
selects [a handler for each row](../../doc/LINKER.md#short-loops) for
the sources of one column in l3 and l17, and with these the two have no
warning. Tune l20 needs 92% of the time, and must not have one.
`LoadTest` and `load_test.go` calculate the warnings from [the cost of a
tick on the
ST](../../doc/performance.md#the-cycles-of-a-tick-on-the-st), and
`ParityTest` compares those of Java and Go.

[changes.json](changes.json) has eleven tunes of one timer. In most of
them the handler, the mapping or the sync length changes while a source
runs, or a buffered core has longer ticks.
