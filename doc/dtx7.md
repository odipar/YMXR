# DTX7 against DTX3 and DTX6

DTX7 packs all live columns of a table together, in one MAAT file. Its
mean play call is the shortest of all formats, and most tunes need less
memory than with DTX3 or [DTX6](dtx6.md). The [questions in the
README](../README.md#choice) lead to the cases for other flags.

    ymxs-to-ymxr -dtx7 < tune.ymxs > tune.ymxr

DTX7 is the default since 0.46.0, so the flag can be left out. The unit
is 1 by default, and `-k2` selects 2. Every tool with `-dtx6` has `-dtx7`
([command guide](tools.md), 4.9).

## Summary

The table compares the formats on ten tunes. The sizes are the sum of
the files, each with a separate state block. The mean is that of the ten
mean play calls, and the peak the highest of all ten tunes. DTX3 and
DTX7 use automatic rings, and unit 2 is the default of DTX3 and DTX6.
The play calls are those of the first 3,000 frames of each tune, and a
longer tune can have a longer call after them. The figures are from DTX
0.19.0, and the state blocks and the reader code of DTX7 from 0.19.3.
Since 0.47.0 the peak of DTX7 is lower than in the table, 6,992 cycles
at both units against 8,108 in DTX6.

| Format | Unit | Files plus state blocks (bytes) | Mean play (cycles) | Peak play (cycles) |
|---|---:|---:|---:|---:|
| DTX3 | 2 | 495,484 | 1,982 | 9,286 |
| DTX6 | 2 | 436,496 | 1,773 | 8,452 |
| DTX7 | 1 | 407,818 | 1,488 | 8,862 |
| DTX7 | 2 | 424,266 | 1,444 | 7,422 |

**How much CPU time does it save?** The mean play call fell by 16.1%
against DTX6 and by 25.0% against DTX3. It fell on every tune.

**Is the longest call shorter too?** Since 0.47.0 it is on nine of the
ten tunes, by 3% to 23% against DTX6. The packer now puts a long refill
in a row with few other cycles (tools.md 4.9). Hiscore had 2,454 cycles
in place of 2,216. If the longest call is important, use `-k2`. It was
then as long as with DTX6 for Hiscore, and 14% to 30% shorter on the
other nine ([each tune](dtx7/measurements.md#the-longest-call-since-0470)).

**Does it need more memory?** Not for the ten tunes together. Files and
state blocks are 6.6% smaller than with DTX6, and 17.7% smaller than
with DTX3. A New Sound and `square-sync` need more than with DTX3 (174
and 1,350 bytes), which uses smaller rings there. [DTX5](dtx5.md) at
unit 1 needed the least, 397,334 bytes.

**And for a set of tunes?** At unit 1 the tables and the shared state
block came to 176,269 bytes, 8.6% below DTX6.

**And for one tune with its player?** Less memory. The state block in an
SNDH file or a program of one tune can be smaller. `ymxs-to-sndh` and
`ymxs-to-prg` pack one tune for that, and `ymxs-to-ymxr` does so with
`-pairs`. At unit 1 the files and the state blocks of the ten tunes are
then 3.4% smaller together, and the mean play call is 0.9% longer. They
need fewer bytes than with DTX5, but the reader of DTX7 is larger, by
320 to 900 bytes: twelve SNDH files of one tune each are 136,786 bytes,
and 131,902 with `-dtx5 -k1` ([sizes](choice.md#the-flags)). See the
[figures](dtx7/measurements.md#one-tune-with-its-player).

**How do units 1 and 2 differ?** At unit 1 the files are 4.0% smaller.
At unit 2 the mean play call is 2.9% shorter, the reader code 516 bytes
smaller, and packing faster.

**What about more than 32 live columns?** Some rows then refill two
columns (SPEC.md 3.3.3). A test tune with 34 live columns needed 2,797
cycles on average and 6,208 at most, against 3,038 and 6,354 with DTX6.

**Is packing slower?** It is about as fast as with DTX6. Dopaminehufter
needed 5.0 seconds of processor time, against 4.5 with DTX6 and 2.1 at
unit 2. Eeyore, with 98,304 rows, needed 77 seconds, against 103 with
DTX6.

**Which flags are an error?** `-copies`, `-capT` and `-periodQ`. With
`-mN` the ring is a multiple of 32 bytes from 64 to 256, and packing is
faster.

**Does a limit on nested calls save memory?** Hardly. With `-d3` the ten
tunes, each with its player, needed 52 bytes less than by default, of
392,876, and with `-d1` 4.6% more. See the
[figures](dtx7/measurements.md#a-limit-on-nested-calls).

**Which players read it?** Those of release 0.44.0 and later. An SNDH
file or a program has its player inside.

## Appendix

[Method](dtx7/measurements.md#how-the-figures-were-made) ·
[Memory](dtx7/measurements.md#memory) ·
[A set of tunes](dtx7/measurements.md#a-set-of-tunes) ·
[Play calls](dtx7/measurements.md#the-play-call) ·
[The longest call since 0.47.0](dtx7/measurements.md#the-longest-call-since-0470) ·
[One tune with its player](dtx7/measurements.md#one-tune-with-its-player) ·
[Nested calls](dtx7/measurements.md#a-limit-on-nested-calls) ·
[Packing](dtx7/measurements.md#packing-time)
