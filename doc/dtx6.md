# DTX6 against DTX3 and DTX5

DTX6 is [DTX5](dtx5.md) with a faster decoder and a ring of 256 bytes for
each live column. Its play call needs fewer cycles than that of DTX3 and
DTX5. The mean play call of [DTX7](dtx7.md) is shorter still, and the
[questions in the README](../README.md#choice) lead to DTX7 or DTX5.

    ymxs-to-ymxr -dtx6 < tune.ymxs > tune.ymxr

Every tool with `-dtx5` has `-dtx6`. With it, `-m`, `-copies` and
`-capT` do not have an effect ([command guide](tools.md), 4.9).

## Summary

The table compares the formats on ten tunes at unit 2. The sizes are the
sum of the files, each with a separate state block. The mean is that of
the ten mean play calls, and the peak the highest of all ten tunes. DTX3
and DTX5 use automatic rings. The figures are from DTX 0.18.0. The play
calls are those of the first 3,000 frames of each tune, and a longer
tune can have a longer call after them.

| Format | Files plus state blocks (bytes) | Mean play (cycles) | Peak play (cycles) |
|---|---:|---:|---:|
| DTX3 | 495,484 | 1,982 | 9,286 |
| DTX5 | 423,332 | 2,036 | 8,888 |
| DTX6 | 436,496 | 1,773 | 8,452 |

**How much CPU time does it save?** The mean play call fell by 12.9%
against DTX5 and by 10.5% against DTX3. The mean and the peak fell on
every tune.

**Does it need more memory?** For one tune, usually. The files are 7.0%
smaller than with DTX5, but the state blocks are twice as large, since
DTX5 used rings of 60 to 136 bytes. Together they are 3.1% larger. The
increase is largest for short tunes and tunes with few live columns: 77%
for `square-sync` and 35% for Hiscore.

**And for a set of tunes?** At unit 2 DTX6 needed less than DTX3 to
DTX5. The subtunes share one state block, and for DTX5 the writer
selects larger rings in a set than for one tune. The tables and the
shared block came to 192,902 bytes, 2.2% below DTX5. [DTX7](dtx7.md) at
unit 1 needed 176,269.

**Can a longer period save more?** On average, but not in the longest
calls. With `-period2` the mean fell by a further 4.4%, and the p99 rose
by 17.8%. With `-period4` a table needs 32 columns or fewer (tools.md
4.10).

**Is packing slower?** Yes. Dopaminehufter needed 10 seconds of processor
time, against 6 under DTX5 with automatic rings.

**Which players read it?** A player from release 0.42.0 or later. An SNDH
file or a program has its player inside.

## Appendix

[Method](dtx6/measurements.md#how-the-figures-were-made) ·
[Memory](dtx6/measurements.md#memory) ·
[A set of tunes](dtx6/measurements.md#a-set-of-tunes) ·
[Play calls](dtx6/measurements.md#the-play-call)
