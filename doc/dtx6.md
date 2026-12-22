# DTX6 against DTX3 and DTX5

DTX6 is [DTX5](dtx5.md) with a faster decoder and a ring of 256 bytes for
each live column. Use it where the play call needs fewer cycles.

    ymxs-to-ymxr -dtx6 < tune.ymxs > tune.ymxr

Every tool with `-dtx5` has `-dtx6`. It ignores `-m`, `-copies` and
`-capT` ([command guide](tools.md), 4.9).

## Summary

The table compares ten tunes at unit 2, each file with a separate state
block. It has the mean of the ten mean play calls and the highest peak.
DTX3 and DTX5 use automatic rings. The figures are from DTX 0.18.0.

| Format | Files plus state blocks (bytes) | Mean play (cycles) | Peak play (cycles) |
|---|---:|---:|---:|
| DTX3 | 495,484 | 1,982 | 9,286 |
| DTX5 | 423,332 | 2,036 | 8,888 |
| DTX6 | 436,496 | 1,773 | 8,452 |

**How much CPU time does it save?** The mean play call fell by 12.9%
against DTX5 and by 10.5% against DTX3. The mean and the peak fell on
every tune.

**Does it need more memory?** For one tune, usually. The files shrank by
7.0% against DTX5, but the state blocks doubled, since DTX5 used rings of
60 to 136 bytes. Together they grew by 3.1%. The increase is largest for
short tunes and tunes with few live columns, at 35% for Hiscore.

**And for a set of tunes?** DTX6 needed the least. Subtunes share one
state block, and the writer selects larger DTX5 rings for a set. The
tables and the shared block came to 192,902 bytes, 2.2% below DTX5.

**Can a longer period save more?** On average. With `-period2` the mean
fell by a further 4.4%, and the p99 rose by 17.8%. With `-period4` a
table needs 32 columns or fewer (tools.md 4.10).

**Is packing slower?** Yes. Dopaminehufter needed 10 seconds of processor
time, against 6 under DTX5 with automatic rings.

**Which players read it?** A player from release 0.42.0 or later. An SNDH
file or a program has its player inside.

## Appendix

[Method](dtx6/measurements.md#how-the-figures-were-made) ·
[Memory](dtx6/measurements.md#memory) ·
[A set of tunes](dtx6/measurements.md#a-set-of-tunes) ·
[Play calls](dtx6/measurements.md#the-play-call)
