# Appendix - DTX4 measurements

[DTX4 guide](../dtx4.md) · [File sizes](#the-size-of-the-ten-tunes) ·
[Play calls](#the-play-call-over-the-ten-tunes) ·
[Copies and caps](#copies-and-a-cap) · [Multi files](#multi-files)

YMXR 0.28.2, DTX 0.13.2 and MAAT 0.1.3. The rings were up to 1,024 bytes
for single tunes, and up to 4,096 for sets. In the shared [comparison
tables](../dtx5/measurements.md), read the DTX3, DTX4 and “4 vs 3”
columns. Auto means the writer chose the ring size.

## The tunes

The ten tunes are `ym/square-sync` and the YMXS exports of nine songs
from the `examples/songs` of [RhYMe](https://rhyme.st/). Together they
use SID voices (squares), sync buzzers (envelopes), digidrums (samples),
wavetables that write volumes, volume lookups (transformations) and
square sync (`syncSteps`).

In the measurements of DTX4 to DTX7, each volume of a sample is a
separate source. The tools now need `-separate` for that ([tools.md
7.8](../tools.md#7-ymxs-to-ymxr-ymxs-to-sndh-and-ymxs-to-prg)). Of these
tunes it matters for Dopaminehufter alone.

| tune | rate | rows | timers | square sources | wavetables | digidrums | envelope sources | volume lookups | square sync |
|---|---|---|---|---|---|---|---|---|---|
| Dopaminehufter | 50 Hz | 9,954 | 3 | 11 | 25 | 41 | 2 | 16 | no |
| Eeyore | 50 Hz | 98,304 | 3 | 6 | 83 | 0 | 4 | 15 | no |
| Imperium | 88 Hz | 17,688 | 3 | 17 | 5 | 0 | 0 | 0 | no |
| Deeper - DDrums | 50 Hz | 9,984 | 3 | 16 | 0 | 3 | 1 | 0 | no |
| En Route - The players | 50 Hz | 11,136 | 3 | 12 | 0 | 6 | 1 | 0 | no |
| Low Signals | 50 Hz | 9,903 | 3 | 16 | 0 | 0 | 1 | 0 | no |
| Jazz Type Thing | 50 Hz | 12,800 | 3 | 16 | 0 | 0 | 0 | 0 | no |
| A New Sound | 50 Hz | 4,096 | 3 | 16 | 0 | 1 | 1 | 0 | no |
| Hiscore | 50 Hz | 5,120 | 0 | 0 | 0 | 0 | 0 | 0 | no |
| square-sync | 50 Hz | 768 | 1 | 0 | 0 | 0 | 0 | 0 | yes |

## How the figures were made

The [RhYMe](https://rhyme.st/) build of this comparison did not have a
command for the export, so the test called `RhymeSongFileReader.Load`
and `YmxsExporter.Export`. Each song was then converted 36 times.

    ymxs-to-ymxr -dtx3 -k2 -m256 < tune.ymxs > tune.ymxr

These are the combinations of `-dtx3` and `-dtx4`, of `-k1`, `-k2` and
`-k4`, and of automatic rings, `-m64`, `-m128`, `-m256`, `-m512` and
`-m1024` (tools.md 4.2).

The size of a file includes the header, the sources and the packed
table. An automatic ring is the one for which the table and the state
block, the RAM at init, are smallest together. The largest was 576
bytes. A ring is a whole number of periods, so `-m64` made rings of 60
to 72 bytes, and `-m512` of 504 to 528.

The cycles are those of the play calls (tools.md 17), over the first
3,000 frames of each tune, and 1,536 for `square-sync`, which has 768
rows. Ticks are not included, since they cost the same in both formats.

    DTX_WRITE=dtx-write python3 68k/test/emu/test_ymxr.py \
        -onlytunes -frames3000 -cycles tune.ymxr

Automatic rings were measured at all units, and fixed rings only at unit
2. Dopaminehufter and En Route are longer than the reach of the default
build, 32,767 bytes, so they needed `-abs` (`YMXR_PCREL=0`, BINARIES.md
1.5, switch 2).

For p99, a local copy of `test_ymxr.py` printed the cost of each frame.
A second run of all sixteen settings had the same means, peaks and
advances.

## The size of the ten tunes

[File and state totals by unit and
ring](../dtx5/measurements.md#the-size-of-the-ten-tunes)

With equal rings, both formats need the same state block. At 64 bytes,
the files of DTX4 are about a fifth smaller at unit 2 and a third at
unit 4.

![Figure 1. DTX4 saves the most space at small rings. DTX3 is smaller at 1,024 bytes for units 1 and 2, and at 512 bytes for unit 1.](1-ten-tunes-by-ring.svg)

## The size of each tune

Unit 2, automatic rings.

[Ring, table, state and file bytes per
tune](../dtx5/measurements.md#the-size-of-each-tune)

In both formats, 100,666 bytes of En Route are digidrums.

![Figure 2. At unit 2 with automatic rings, Jazz Type Thing has the largest file saving with DTX4.](2-change-per-tune.svg)

## The play call over the ten tunes

The p99 of a tune is the cost that at most 1% of its frames exceed: of
the n costs in order, the one at 0.99 n, rounded up. The mean and the
p99 here are averages of the figures of the ten tunes. The peak is the
highest cost of any frame.

[Mean, p99 and peak cycles by unit and
ring](../dtx5/measurements.md#the-play-call-over-the-ten-tunes)

In both formats the peak is the first frame of `square-sync`. Without
that tune, the difference in p99 at unit 2 is -4.4% with automatic
rings, and -4.0% to -7.6% with equal rings.

![Figure 3. At unit 2, DTX4 reduces mean p99 play cost at every fixed ring size.](3-play-call-by-ring.svg)

## The play call of each tune

Unit 2, automatic rings. Play includes DTX advance (one turn per row).

[Play and advance cycles per
tune](../dtx5/measurements.md#the-play-call-of-each-tune)

The mean rose only on the five tunes for which DTX4 has a ring of half
the size.

## Copies and a cap

`-copies` lets DTX3 use copies (tools.md 4.3). `-capT` limits each
refill of DTX4 to T tokens (tools.md 4.9). Only caps of 4 and 2 are in
the tables. A cap of 8 made hardly a difference: on Low Signals, Eeyore,
Dopaminehufter and `square-sync` the sizes were within 52 bytes of those
without a cap.

Eeyore is left out of all five variants. It has 98,304 rows, and with
`-copies` each conversion needed more than 20 minutes.

**Nine files combined by variant (bytes)**

| unit | ring | DTX3 | DTX3 -copies | DTX4 | DTX4 -cap4 | DTX4 -cap2 |
|---|---|---|---|---|---|---|
| 1 | Auto | 314,180 | 309,972 | 294,392 | 300,980 | 336,128 |
| 1 | 64 | 411,100 | 378,952 | 328,724 | 348,568 | 404,764 |
| 1 | 128 | 352,092 | 329,396 | 300,556 | 313,824 | 358,164 |
| 1 | 256 | 310,156 | 297,444 | 283,264 | 291,980 | 325,240 |
| 1 | 512 | 281,800 | 276,036 | 278,128 | 284,340 | 310,388 |
| 1 | 1,024 | 258,500 | 256,388 | 272,740 | 276,208 | 293,944 |
| 2 | Auto | 317,920 | 313,628 | 307,116 | 317,112 | 347,744 |
| 2 | 64 | 438,392 | 380,984 | 352,496 | 372,020 | 422,656 |
| 2 | 128 | 368,932 | 332,588 | 318,432 | 330,928 | 372,732 |
| 2 | 256 | 321,864 | 301,456 | 296,932 | 304,036 | 336,492 |
| 2 | 512 | 290,876 | 279,916 | 283,488 | 287,996 | 311,732 |
| 2 | 1,024 | 264,112 | 260,752 | 276,176 | 278,708 | 295,288 |
| 4 | Auto | 334,244 | 325,200 | 326,560 | 333,172 | 358,044 |
| 4 | 64 | 538,108 | 407,264 | 373,632 | 387,936 | 429,044 |
| 4 | 128 | 432,080 | 357,556 | 338,360 | 347,116 | 382,812 |
| 4 | 256 | 371,916 | 328,036 | 318,564 | 324,360 | 351,168 |
| 4 | 512 | 316,348 | 298,168 | 300,352 | 303,540 | 324,468 |
| 4 | 1,024 | 289,404 | 282,680 | 290,112 | 292,216 | 309,440 |

Copies made the DTX3 files 0.8% to 24.3% smaller. With a cap the DTX4
files are larger, by 0.7% to 6.0% with cap 4 and by 6.7% to 23.1% with
cap 2.

These are the nine tunes at unit 2, with the averages and the peak as
defined above.

**Mean play call (cycles)**

| ring | DTX3 | DTX3 -copies | DTX4 | DTX4 -cap4 | DTX4 -cap2 |
|---|---|---|---|---|---|
| Auto | 1,972 | 2,008 | 1,963 | 1,955 | 1,907 |
| 64 | 2,128 | 2,132 | 2,075 | 2,043 | 1,978 |
| 128 | 2,029 | 2,034 | 1,979 | 1,965 | 1,925 |
| 256 | 1,956 | 1,968 | 1,920 | 1,910 | 1,885 |
| 512 | 1,922 | 1,933 | 1,889 | 1,882 | 1,862 |
| 1,024 | 1,885 | 1,898 | 1,860 | 1,855 | 1,842 |

**Mean p99 (cycles)**

| ring | DTX3 | DTX3 -copies | DTX4 | DTX4 -cap4 | DTX4 -cap2 |
|---|---|---|---|---|---|
| Auto | 3,759 | 3,639 | 3,435 | 3,258 | 3,088 |
| 64 | 4,022 | 3,834 | 3,696 | 3,430 | 3,202 |
| 128 | 3,872 | 3,688 | 3,448 | 3,277 | 3,112 |
| 256 | 3,689 | 3,683 | 3,330 | 3,176 | 3,018 |
| 512 | 3,625 | 3,625 | 3,264 | 3,139 | 3,008 |
| 1,024 | 3,462 | 3,476 | 3,136 | 3,054 | 2,930 |

![Figure 4. At unit 2 with automatic rings, DTX4 -cap2 has the lowest mean p99 across the nine tunes.](4-copies-and-caps.svg)

**Peak call (cycles)**

| ring | DTX3 | DTX3 -copies | DTX4 | DTX4 -cap4 | DTX4 -cap2 |
|---|---|---|---|---|---|
| Auto | 9,222 | 9,302 | 8,824 | 8,486 | 8,198 |
| 64 | 9,222 | 9,302 | 8,824 | 8,486 | 8,198 |
| 128 | 9,176 | 9,256 | 8,808 | 8,470 | 8,182 |
| 256 | 9,206 | 9,206 | 8,808 | 8,470 | 8,182 |
| 512 | 9,206 | 9,206 | 8,808 | 8,470 | 8,182 |
| 1,024 | 9,168 | 9,168 | 8,770 | 8,432 | 8,144 |

With automatic rings, cap 2 lowered the mean by 2.8%, the p99 by 10.1%
and the peak by 7.1%. With cap 4 these were 0.4%, 5.2% and 3.8%. In a
ring of 64 bytes, cap 2 lowered the p99 by 13.4%.

With copies, the mean of DTX3 rose by 0.2% to 1.9%. Its p99 fell by 3.2%
to 4.7% with automatic rings and rings of 64 and 128 bytes. From 256
bytes on it changed by at most 0.4%. Every peak is the first frame of
`square-sync`.

## Multi files

Here `ymxs-to-ymxr` made one file of four YMXS tunes (BINARIES.md 0).
The tunes of such a set share one workspace, as large as the largest
state block, and the automatic ring is chosen for the whole set
(tools.md 4.7).

**Mixed at unit 2 (bytes)**

| Ring | DTX3 with copies | DTX4 | State block |
|---|---:|---:|---:|
| 2,048 | 35,224 | 42,268 | 35,112 |
| 256 | 55,516 | 50,792 | 8,388 |

For Imperium a ring was at most 1,290 bytes, and for Jazz Type Thing
1,410, with `-m2048` as well as with `-m4096`. The files of *Effects*
and *SID and buzzer* are therefore the same with both.

In *Mixed*, `-m4096` made larger rings for Hiscore, 2,730 bytes, and for
`square-sync`, 2,312. Only the state block grew, from 35,112 to 36,650
bytes.

| multi | tunes |
|---|---|
| Effects | Dopaminehufter, Eeyore, Imperium, Deeper - DDrums |
| SID and buzzer | En Route - The players, Low Signals, Jazz Type Thing, A New Sound |
| Mixed | Hiscore, square-sync, Imperium, Jazz Type Thing |

The tables are at unit 2. At each ring size, all variants of a set have
a state block of the same size. *Effects* includes Eeyore, so it was not
made with `-copies`.

**Effects (bytes)**

| ring | DTX3 | DTX3 -copies | DTX4 | DTX4 -cap4 | DTX4 -cap2 | state block |
|---|---|---|---|---|---|---|
| 64 | 344,540 | - | 271,784 | 286,804 | 340,036 | 3,484 |
| 128 | 285,724 | - | 241,820 | 251,732 | 296,268 | 5,456 |
| 256 | 251,260 | - | 226,652 | 233,496 | 270,288 | 9,400 |
| 512 | 218,652 | - | 210,044 | 214,928 | 242,344 | 16,302 |
| 1,024 | 201,932 | - | 208,268 | 212,236 | 235,576 | 31,092 |
| 2,048 | 201,032 | - | 208,292 | 212,180 | 234,960 | 35,036 |
| 4,096 | 201,032 | - | 208,292 | 212,180 | 234,960 | 35,036 |

**SID and buzzer (bytes)**

| ring | DTX3 | DTX3 -copies | DTX4 | DTX4 -cap4 | DTX4 -cap2 | state block |
|---|---|---|---|---|---|---|
| 64 | 224,376 | 199,312 | 186,900 | 194,692 | 216,404 | 2,928 |
| 128 | 192,152 | 175,080 | 169,948 | 175,812 | 194,420 | 4,488 |
| 256 | 172,856 | 162,328 | 160,756 | 163,788 | 179,084 | 8,388 |
| 512 | 161,692 | 155,104 | 155,480 | 157,536 | 169,460 | 14,628 |
| 1,024 | 146,660 | 144,712 | 151,472 | 152,496 | 159,960 | 27,888 |
| 2,048 | 145,064 | 143,424 | 150,532 | 151,488 | 158,536 | 35,112 |
| 4,096 | 145,064 | 143,424 | 150,532 | 151,488 | 158,536 | 35,112 |

**Mixed (bytes)**

| ring | DTX3 | DTX3 -copies | DTX4 | DTX4 -cap4 | DTX4 -cap2 | state block |
|---|---|---|---|---|---|---|
| 64 | 117,924 | 88,892 | 74,964 | 82,488 | 100,732 | 2,928 |
| 128 | 91,124 | 72,488 | 62,340 | 67,864 | 86,112 | 4,488 |
| 256 | 63,452 | 55,516 | 50,792 | 53,652 | 67,660 | 8,388 |
| 512 | 53,112 | 48,724 | 47,332 | 49,548 | 60,484 | 14,628 |
| 1,024 | 38,096 | 36,948 | 42,976 | 44,016 | 50,372 | 27,888 |
| 2,048 | 35,984 | 35,224 | 42,268 | 43,144 | 48,780 | 35,112 |
| 4,096 | 35,984 | 35,224 | 42,268 | 43,144 | 48,780 | 36,650 |

Above a ring of 1,024 bytes the size of a DTX4 file without a cap changes
by less than 2%.

**Automatic rings, multi file versus separate files (bytes)**

| multi | unit | variant | multi file | multi state block | tunes apart, files | tunes apart, largest state block |
|---|---|---|---|---|---|---|
| Effects | 1 | DTX3 | 203,888 | 17,288 | 214,516 | 17,288 |
| Effects | 1 | DTX4 | 220,772 | 9,400 | 229,532 | 7,608 |
| Effects | 1 | DTX4 -cap4 | 219,824 | 17,288 | 230,168 | 9,400 |
| Effects | 1 | DTX4 -cap2 | 248,488 | 17,288 | 257,140 | 17,288 |
| Effects | 2 | DTX3 | 201,632 | 33,064 | 221,492 | 17,288 |
| Effects | 2 | DTX4 | 210,100 | 17,288 | 219,696 | 17,288 |
| Effects | 2 | DTX4 -cap4 | 215,108 | 17,288 | 226,900 | 17,288 |
| Effects | 2 | DTX4 -cap2 | 242,264 | 17,288 | 256,732 | 17,288 |
| Effects | 4 | DTX3 | 251,196 | 34,920 | 278,480 | 18,216 |
| Effects | 4 | DTX4 | 229,568 | 18,216 | 240,880 | 18,216 |
| Effects | 4 | DTX4 -cap4 | 233,984 | 18,216 | 247,076 | 18,216 |
| Effects | 4 | DTX4 -cap2 | 269,876 | 18,216 | 283,736 | 18,216 |
| SID and buzzer | 1 | DTX3 | 144,780 | 26,328 | 177,768 | 7,032 |
| SID and buzzer | 1 | DTX3 -copies | 143,584 | 26,328 | 170,772 | 7,032 |
| SID and buzzer | 1 | DTX4 | 157,696 | 7,608 | 160,812 | 7,032 |
| SID and buzzer | 1 | DTX4 -cap4 | 162,228 | 7,608 | 165,892 | 7,032 |
| SID and buzzer | 1 | DTX4 -cap2 | 170,172 | 13,848 | 184,844 | 7,032 |
| SID and buzzer | 2 | DTX3 | 146,844 | 26,328 | 183,484 | 7,032 |
| SID and buzzer | 2 | DTX3 -copies | 144,724 | 26,328 | 171,280 | 7,032 |
| SID and buzzer | 2 | DTX4 | 155,568 | 13,848 | 167,208 | 7,032 |
| SID and buzzer | 2 | DTX4 -cap4 | 157,660 | 13,848 | 171,792 | 7,032 |
| SID and buzzer | 2 | DTX4 -cap2 | 169,512 | 13,848 | 188,060 | 7,032 |
| SID and buzzer | 4 | DTX3 | 169,752 | 14,680 | 180,528 | 14,680 |
| SID and buzzer | 4 | DTX3 -copies | 159,580 | 14,680 | 170,288 | 13,560 |
| SID and buzzer | 4 | DTX4 | 161,680 | 14,680 | 174,444 | 7,416 |
| SID and buzzer | 4 | DTX4 -cap4 | 163,300 | 14,680 | 177,692 | 7,416 |
| SID and buzzer | 4 | DTX4 -cap2 | 171,956 | 14,680 | 189,228 | 7,416 |
| Mixed | 1 | DTX3 | 34,876 | 26,328 | 55,980 | 13,848 |
| Mixed | 1 | DTX3 -copies | 34,460 | 26,328 | 57,656 | 7,608 |
| Mixed | 1 | DTX4 | 47,508 | 7,608 | 49,008 | 7,608 |
| Mixed | 1 | DTX4 -cap4 | 51,848 | 7,608 | 53,432 | 7,608 |
| Mixed | 1 | DTX4 -cap2 | 60,168 | 13,848 | 68,648 | 7,608 |
| Mixed | 2 | DTX3 | 37,240 | 26,328 | 60,688 | 13,848 |
| Mixed | 2 | DTX3 -copies | 36,296 | 26,328 | 58,792 | 7,608 |
| Mixed | 2 | DTX4 | 52,216 | 7,608 | 54,080 | 7,608 |
| Mixed | 2 | DTX4 -cap4 | 49,012 | 13,848 | 58,520 | 7,608 |
| Mixed | 2 | DTX4 -cap2 | 59,684 | 13,848 | 72,580 | 7,608 |
| Mixed | 4 | DTX3 | 56,204 | 14,680 | 60,256 | 14,680 |
| Mixed | 4 | DTX3 -copies | 50,132 | 14,680 | 56,776 | 13,560 |
| Mixed | 4 | DTX4 | 49,384 | 14,680 | 57,972 | 8,024 |
| Mixed | 4 | DTX4 -cap4 | 50,472 | 14,680 | 59,652 | 8,024 |
| Mixed | 4 | DTX4 -cap2 | 57,740 | 14,680 | 68,820 | 8,024 |

For the play calls, each tune was extracted from its set, at unit 2. A
p99 is the average of those of the four tunes.

**Mean p99 by set and ring (cycles)**

| multi | ring | DTX3 | DTX3 -copies | DTX4 | DTX4 -cap4 | DTX4 -cap2 |
|---|---|---|---|---|---|---|
| Effects | Auto | 3,536 | - | 3,312 | 3,254 | 3,184 |
| Effects | 64 | 3,981 | - | 3,796 | 3,574 | 3,383 |
| Effects | 256 | 3,668 | - | 3,438 | 3,320 | 3,224 |
| Effects | 1,024 | 3,541 | - | 3,272 | 3,233 | 3,159 |
| Effects | 2,048 | 3,547 | - | 3,278 | 3,236 | 3,164 |
| SID and buzzer | Auto | 3,336 | 3,345 | 3,236 | 3,057 | 2,920 |
| SID and buzzer | 64 | 3,802 | 3,716 | 3,684 | 3,370 | 3,152 |
| SID and buzzer | 256 | 3,526 | 3,476 | 3,275 | 3,093 | 2,920 |
| SID and buzzer | 1,024 | 3,344 | 3,347 | 3,102 | 2,987 | 2,878 |
| SID and buzzer | 2,048 | 3,325 | 3,348 | 3,079 | 2,972 | 2,862 |
| Mixed | Auto | 3,402 | 3,422 | 3,062 | 2,833 | 2,632 |
| Mixed | 64 | 3,942 | 3,566 | 3,382 | 3,074 | 2,797 |
| Mixed | 256 | 3,586 | 3,586 | 3,063 | 2,876 | 2,668 |
| Mixed | 1,024 | 3,251 | 3,256 | 2,844 | 2,748 | 2,537 |
| Mixed | 2,048 | 3,224 | 3,266 | 2,803 | 2,708 | 2,520 |

![Figure 5. At unit 2 with automatic rings, DTX4 -cap2 has a lower mean p99 than DTX3 in all three sets.](5-multi-play-call.svg)

**Peak by set and ring (cycles)**

| multi | ring | DTX3 | DTX3 -copies | DTX4 | DTX4 -cap4 | DTX4 -cap2 |
|---|---|---|---|---|---|---|
| Effects | Auto | 5,088 | - | 4,902 | 4,304 | 3,996 |
| Effects | 64 | 5,534 | - | 5,020 | 4,566 | 4,132 |
| Effects | 256 | 4,980 | - | 4,902 | 4,304 | 3,980 |
| Effects | 1,024 | 5,088 | - | 4,632 | 4,250 | 3,848 |
| Effects | 2,048 | 5,088 | - | 4,534 | 4,268 | 3,848 |
| SID and buzzer | Auto | 5,352 | 4,824 | 4,600 | 4,196 | 3,982 |
| SID and buzzer | 64 | 5,272 | 5,250 | 4,972 | 4,530 | 4,178 |
| SID and buzzer | 256 | 5,114 | 4,684 | 4,718 | 4,364 | 4,022 |
| SID and buzzer | 1,024 | 5,352 | 4,824 | 4,600 | 4,142 | 3,950 |
| SID and buzzer | 2,048 | 5,060 | 4,824 | 4,492 | 4,196 | 3,896 |
| Mixed | Auto | 9,206 | 9,206 | 8,808 | 8,470 | 8,182 |
| Mixed | 64 | 9,222 | 9,302 | 8,824 | 8,486 | 8,198 |
| Mixed | 256 | 9,206 | 9,206 | 8,808 | 8,470 | 8,182 |
| Mixed | 1,024 | 9,168 | 9,168 | 8,770 | 8,432 | 8,144 |
| Mixed | 2,048 | 9,168 | 9,168 | 8,770 | 8,432 | 8,144 |
