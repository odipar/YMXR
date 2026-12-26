# Appendix - DTX5 measurements

[DTX5 guide](../dtx5.md) · [Memory](#the-size-of-the-ten-tunes) ·
[Play calls](#the-play-call-over-the-ten-tunes) ·
[Per-tune costs](#the-play-call-of-each-tune)

The DTX5 figures are from YMXR 0.31.0 with DTX 0.16.0 and MAAT 0.3.0,
and those of DTX3 and DTX4 from YMXR 0.28.2 with DTX 0.13.2 and MAAT
0.1.3. All are of the same [ten
tunes](../dtx4/measurements.md#the-tunes): nine demo songs of
[RhYMe](https://rhyme.st/) and `square-sync`.

## The tunes

In DTX5 a span of the packed data can contain calls, and calls can nest.
By default at most 6 can be open at once (tools.md 4.9). A call at the
end of a span uses the frame of its caller again. D in the table is the
largest depth over the live columns of the payload.

**Unit 2, automatic rings**

| tune | live columns | D | S, the depths summed | stack bytes, 4 S |
|---|---|---|---|---|
| Dopaminehufter | 29 | 4 | 86 | 344 |
| Eeyore | 29 | 5 | 109 | 436 |
| Imperium | 26 | 4 | 75 | 300 |
| Deeper - DDrums | 26 | 3 | 58 | 232 |
| En Route - The players | 26 | 4 | 64 | 256 |
| Low Signals | 26 | 3 | 59 | 236 |
| Jazz Type Thing | 24 | 5 | 73 | 292 |
| A New Sound | 25 | 3 | 46 | 184 |
| Hiscore | 13 | 4 | 43 | 172 |
| square-sync | 15 | 1 | 2 | 8 |

With the same rings, DTX5 needs `4 × S` bytes more than DTX4, for its
stacks (DTX abi.md 3). Over the ten tunes the stacks were 10,576 bytes
in 0.29.0, with 8 × D for each live column. In 0.30.0, where the depth
counts the calls, they were 3,612, and in this release 2,460.

| Maximum depth D | Files out of 180 |
|---:|---:|
| 6 | 9 |
| 5 | 22 |
| 4 | 68 |
| 3 | 42 |
| 2 | 21 |
| 1 | 18 |

## How the figures were made

The figures were made as [those for
DTX4](../dtx4/measurements.md#how-the-figures-were-made), with `-dtx5`
besides `-dtx3` and `-dtx4`. That made 54 conversions for each song.

    ymxs-to-ymxr -dtx5 -k2 -m256 < tune.ymxs > tune.ymxr

Each format was used at `-k1`, `-k2` and `-k4`, with automatic rings and
with `-m64`, `-m128`, `-m256`, `-m512` and `-m1024` (tools.md 4.2). An
automatic ring is the one for which the packed table and the state block
are smallest together.

The cycles are those of the play calls, without ticks (tools.md 17),
over at most 3,000 frames of each tune, and 1,536 on `square-sync`,
which has 768 rows.

    DTX_WRITE=dtx-write python3 68k/test/emu/test_ymxr.py \
        -onlytunes -frames3000 -cycles tune.ymxr

Automatic rings were measured at all units, and fixed rings only at unit
2. Dopaminehufter and En Route needed `-abs`. For p99, a local copy of
`test_ymxr.py` printed the cost of each frame. All 240 runs matched the
specification.

## The size of the ten tunes

The sizes of the files include the headers, the sources and the packed
tables. In these and the following comparisons, 3, 4 and 5 denote DTX3,
DTX4 and DTX5. Read “4 vs 3” as the percentage change from DTX3 to DTX4,
and “5 vs 4” from DTX4 to DTX5. Ring sizes are in bytes. Auto means the
writer chose the ring size (tools.md 4.2).

**File bytes**

| Unit | Ring | DTX3 | DTX4 | DTX5 | 4 vs 3 | 5 vs 4 |
|---|---:|---:|---:|---:|---:|---:|
| 1 | Auto | 399,404 | 396,536 | 359,604 | -0.7% | -9.3% |
| 1 | 64 | 536,224 | 441,980 | 367,096 | -17.6% | -16.9% |
| 1 | 128 | 455,452 | 402,700 | 356,044 | -11.6% | -11.6% |
| 1 | 256 | 406,444 | 381,932 | 348,140 | -6.0% | -8.8% |
| 1 | 512 | 367,136 | 372,844 | 344,088 | +1.6% | -7.7% |
| 1 | 1,024 | 341,196 | 368,052 | 342,900 | +7.9% | -6.8% |
| 2 | Auto | 412,668 | 393,616 | 384,368 | -4.6% | -2.3% |
| 2 | 64 | 583,348 | 466,088 | 396,816 | -20.1% | -14.9% |
| 2 | 128 | 488,500 | 418,220 | 381,048 | -14.4% | -8.9% |
| 2 | 256 | 431,196 | 392,488 | 369,000 | -9.0% | -6.0% |
| 2 | 512 | 385,932 | 370,008 | 353,732 | -4.1% | -4.4% |
| 2 | 1,024 | 352,996 | 363,732 | 351,440 | +3.0% | -3.4% |
| 4 | Auto | 469,140 | 422,984 | 422,284 | -9.8% | -0.2% |
| 4 | 64 | 751,060 | 498,880 | 435,396 | -33.6% | -12.7% |
| 4 | 128 | 600,968 | 449,604 | 418,184 | -25.2% | -7.0% |
| 4 | 256 | 529,880 | 426,292 | 406,360 | -19.5% | -4.7% |
| 4 | 512 | 452,040 | 397,040 | 386,036 | -12.2% | -2.8% |
| 4 | 1,024 | 416,656 | 385,656 | 378,264 | -7.4% | -1.9% |

DTX3 has smaller files than DTX5 in only one case: at unit 1 with a ring
of 1,024 bytes, by 0.5%.

![Figure 1. DTX5 has the smallest files at every ring size and unit, except at unit 1 with a 1,024-byte ring.](1-ten-tunes-by-ring.svg)

**State block bytes**

| Unit | Ring | DTX3 | DTX4 | DTX5 |
|---|---:|---:|---:|---:|
| 1 | Auto | 75,062 | 46,866 | 37,862 |
| 1 | 64 | 28,462 | 28,462 | 31,374 |
| 1 | 128 | 43,356 | 43,356 | 45,932 |
| 1 | 256 | 78,124 | 78,124 | 80,428 |
| 1 | 512 | 135,728 | 135,728 | 137,956 |
| 1 | 1,024 | 256,913 | 256,913 | 259,021 |
| 2 | Auto | 82,980 | 62,672 | 39,164 |
| 2 | 64 | 28,492 | 28,492 | 31,204 |
| 2 | 128 | 43,416 | 43,416 | 45,764 |
| 2 | 256 | 78,244 | 78,244 | 80,220 |
| 2 | 512 | 135,458 | 135,458 | 137,166 |
| 2 | 1,024 | 256,868 | 256,868 | 258,328 |
| 4 | Auto | 105,208 | 65,752 | 40,564 |
| 4 | 64 | 29,448 | 29,448 | 32,096 |
| 4 | 128 | 45,328 | 45,328 | 47,576 |
| 4 | 256 | 74,460 | 74,460 | 76,376 |
| 4 | 512 | 135,352 | 135,352 | 136,856 |
| 4 | 1,024 | 256,656 | 256,656 | 257,844 |

With equal rings, the stacks of DTX5 added 1,188 to 2,912 bytes.

**RAM at playback, file plus state block (bytes)**

| unit | ring | DTX3 | DTX4 | DTX5 | DTX5 against DTX3 | DTX5 against DTX4 |
|---|---|---|---|---|---|---|
| 1 | Auto | 474,466 | 443,402 | 397,466 | -16.2% | -10.4% |
| 1 | 64 | 564,686 | 470,442 | 398,470 | -29.4% | -15.3% |
| 1 | 128 | 498,808 | 446,056 | 401,976 | -19.4% | -9.9% |
| 1 | 256 | 484,568 | 460,056 | 428,568 | -11.6% | -6.8% |
| 1 | 512 | 502,864 | 508,572 | 482,044 | -4.1% | -5.2% |
| 1 | 1,024 | 598,109 | 624,965 | 601,921 | +0.6% | -3.7% |
| 2 | Auto | 495,648 | 456,288 | 423,532 | -14.5% | -7.2% |
| 2 | 64 | 611,840 | 494,580 | 428,020 | -30.0% | -13.5% |
| 2 | 128 | 531,916 | 461,636 | 426,812 | -19.8% | -7.5% |
| 2 | 256 | 509,440 | 470,732 | 449,220 | -11.8% | -4.6% |
| 2 | 512 | 521,390 | 505,466 | 490,898 | -5.8% | -2.9% |
| 2 | 1,024 | 609,864 | 620,600 | 609,768 | -0.0% | -1.7% |
| 4 | Auto | 574,348 | 488,736 | 462,848 | -19.4% | -5.3% |
| 4 | 64 | 780,508 | 528,328 | 467,492 | -40.1% | -11.5% |
| 4 | 128 | 646,296 | 494,932 | 465,760 | -27.9% | -5.9% |
| 4 | 256 | 604,340 | 500,752 | 482,736 | -20.1% | -3.6% |
| 4 | 512 | 587,392 | 532,392 | 522,892 | -11.0% | -1.8% |
| 4 | 1,024 | 673,312 | 642,312 | 636,108 | -5.5% | -1.0% |

With a ring of 1,024 bytes at unit 2, DTX5 needs only 96 bytes less than
DTX3. Compared with 0.30.0, only the stacks changed. They are smaller by
500 to 1,364 bytes, depending on the setting.

![Figure 2. DTX5 uses the least RAM except at unit 1 with a 1,024-byte ring.](2-file-and-state-by-ring.svg)

## The size of each tune

Unit 2, automatic rings.

**Rings and packed tables (bytes)**

| Tune | Ring 3 | Ring 4 | Ring 5 | Depth D | Table 3 | Table 4 | Table 5 |
|---|---:|---:|---:|---:|---:|---:|---:|
| Dopaminehufter | 544 | 272 | 68 | 4 | 16,448 | 22,830 | 24,730 |
| Eeyore | 544 | 544 | 136 | 5 | 91,672 | 83,422 | 80,148 |
| Imperium | 480 | 240 | 120 | 4 | 25,924 | 26,760 | 25,782 |
| Deeper - DDrums | 240 | 120 | 120 | 3 | 16,940 | 16,170 | 14,710 |
| En Route - The players | 120 | 120 | 120 | 4 | 26,540 | 19,724 | 17,880 |
| Low Signals | 120 | 120 | 120 | 3 | 19,080 | 15,798 | 14,128 |
| Jazz Type Thing | 240 | 240 | 60 | 5 | 26,040 | 19,576 | 19,470 |
| A New Sound | 120 | 60 | 60 | 3 | 8,536 | 8,818 | 8,176 |
| Hiscore | 240 | 120 | 60 | 4 | 6,376 | 5,212 | 4,018 |
| square-sync | 68 | 68 | 68 | 1 | 1,252 | 1,436 | 1,456 |

**State blocks and files (bytes)**

| Tune | State 3 | State 4 | State 5 | File 3 | File 4 | File 5 | File 4 vs 3 |
|---|---:|---:|---:|---:|---:|---:|---:|
| Dopaminehufter | 17,288 | 9,400 | 3,828 | 79,788 | 86,172 | 88,072 | +8.0% |
| Eeyore | 17,288 | 17,288 | 5,892 | 94,748 | 86,500 | 83,224 | -8.7% |
| Imperium | 13,848 | 7,608 | 4,788 | 26,540 | 27,376 | 26,400 | +3.1% |
| Deeper - DDrums | 7,608 | 4,488 | 4,720 | 20,416 | 19,648 | 18,188 | -3.8% |
| En Route - The players | 4,488 | 4,488 | 4,744 | 127,356 | 120,540 | 118,696 | -5.4% |
| Low Signals | 4,488 | 4,488 | 4,724 | 19,516 | 16,236 | 14,564 | -16.8% |
| Jazz Type Thing | 7,032 | 7,032 | 3,004 | 26,456 | 19,992 | 19,888 | -24.4% |
| A New Sound | 4,320 | 2,820 | 3,004 | 10,156 | 10,440 | 9,796 | +2.8% |
| Hiscore | 4,280 | 2,720 | 2,112 | 6,400 | 5,236 | 4,044 | -18.2% |
| square-sync | 2,340 | 2,340 | 2,348 | 1,292 | 1,476 | 1,496 | +14.2% |

The automatic rings of DTX5 were 60 to 136 bytes. Nine tunes needed less
memory in total than with DTX4, from 1.3% less for En Route to 22.6% for
Hiscore. `square-sync` needed 0.7% more: 20 bytes in the file and 8 for
the stacks.

![Figure 3. At unit 2 with automatic rings, only square-sync uses more RAM with DTX5 than with DTX4.](3-change-per-tune.svg)

## The play call over the ten tunes

The p99 of a tune is the cost that at most 1% of its frames exceed: of
the n costs in order, the one at 0.99 n, rounded up. The mean and the
p99 here are averages of the figures of the ten tunes. The peak is the
highest cost of any frame.

**Mean cycles**

| Unit | Ring | DTX3 | DTX4 | DTX5 | 4 vs 3 | 5 vs 4 |
|---|---:|---:|---:|---:|---:|---:|
| 1 | Auto | 2,207 | 2,204 | 2,262 | -0.1% | +2.6% |
| 2 | Auto | 1,981 | 1,971 | 2,034 | -0.5% | +3.2% |
| 4 | Auto | 1,870 | 1,901 | 1,960 | +1.7% | +3.1% |
| 2 | 64 | 2,130 | 2,081 | 2,096 | -2.3% | +0.7% |
| 2 | 128 | 2,036 | 1,990 | 1,997 | -2.3% | +0.4% |
| 2 | 256 | 1,969 | 1,934 | 1,938 | -1.8% | +0.2% |
| 2 | 512 | 1,936 | 1,905 | 1,907 | -1.6% | +0.1% |
| 2 | 1,024 | 1,902 | 1,878 | 1,880 | -1.3% | +0.1% |

**P99 cycles**

| Unit | Ring | DTX3 | DTX4 | DTX5 | 4 vs 3 | 5 vs 4 |
|---|---:|---:|---:|---:|---:|---:|
| 1 | Auto | 4,482 | 4,013 | 4,197 | -10.5% | +4.6% |
| 2 | Auto | 3,753 | 3,435 | 3,620 | -8.5% | +5.4% |
| 4 | Auto | 3,292 | 3,356 | 3,488 | +1.9% | +3.9% |
| 2 | 64 | 4,018 | 3,702 | 3,811 | -7.9% | +2.9% |
| 2 | 128 | 3,886 | 3,464 | 3,507 | -10.9% | +1.2% |
| 2 | 256 | 3,707 | 3,358 | 3,377 | -9.4% | +0.6% |
| 2 | 512 | 3,636 | 3,287 | 3,305 | -9.6% | +0.5% |
| 2 | 1,024 | 3,483 | 3,162 | 3,168 | -9.2% | +0.2% |

![Figure 4. At unit 2, the mean cost of DTX4 and DTX5 differs by less than 1% at every fixed ring size, and the p99 by up to 2.9%.](4-play-call-by-ring.svg)

**Peak cycles**

| Unit | Ring | DTX3 | DTX4 | DTX5 | 4 vs 3 |
|---|---:|---:|---:|---:|---:|
| 1 | Auto | 8,998 | 8,658 | 8,658 | -3.8% |
| 2 | Auto | 9,222 | 8,824 | 8,824 | -4.3% |
| 4 | Auto | 8,874 | 8,910 | 8,910 | +0.4% |
| 2 | 64 | 9,222 | 8,824 | 8,824 | -4.3% |
| 2 | 128 | 9,176 | 8,808 | 8,808 | -4.0% |
| 2 | 256 | 9,206 | 8,808 | 8,808 | -4.3% |
| 2 | 512 | 9,206 | 8,808 | 8,808 | -4.3% |
| 2 | 1,024 | 9,168 | 8,770 | 8,770 | -4.3% |

Every peak is the first frame of `square-sync`. Compared with 0.30.0,
the sum of the p99s changed by -0.24% to +0.01%. A call at the end of a
span uses a frame again, which saves 6 cycles compared with a push.
Every other call costs 8 cycles more to open, or 2 if it is not inside
another call (MAAT RELEASES.md, go/v0.3.0).

## The play call of each tune

Unit 2, automatic rings. Play includes DTX advance (one turn per row).
Column numbers identify DTX3, DTX4 and DTX5.

**Mean and p99 cycles**

| Tune | Mean 3 | Mean 4 | Mean 5 | Mean 4 vs 3 | P99 3 | P99 4 | P99 5 | P99 4 vs 3 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Dopaminehufter | 2,025 | 2,049 | 2,274 | +1.2% | 3,770 | 3,652 | 4,102 | -3.1% |
| Eeyore | 2,061 | 2,045 | 2,091 | -0.8% | 3,698 | 3,432 | 3,724 | -7.2% |
| Imperium | 1,625 | 1,655 | 1,721 | +1.8% | 2,844 | 2,734 | 2,906 | -3.9% |
| Deeper - DDrums | 2,159 | 2,183 | 2,190 | +1.1% | 4,002 | 3,866 | 3,880 | -3.4% |
| En Route - The players | 2,042 | 2,003 | 2,010 | -1.9% | 3,752 | 3,550 | 3,566 | -5.4% |
| Low Signals | 2,254 | 2,204 | 2,213 | -2.2% | 4,150 | 3,892 | 3,926 | -6.2% |
| Jazz Type Thing | 1,616 | 1,587 | 1,787 | -1.8% | 3,132 | 2,844 | 3,372 | -9.2% |
| A New Sound | 1,848 | 1,884 | 1,892 | +1.9% | 3,304 | 3,330 | 3,368 | +0.8% |
| Hiscore | 1,172 | 1,192 | 1,251 | +1.7% | 2,564 | 2,544 | 2,782 | -0.8% |
| square-sync | 3,005 | 2,908 | 2,908 | -3.2% | 6,314 | 4,504 | 4,572 | -28.7% |

![Figure 5. At unit 2 with automatic rings, square-sync has the highest p99 in all three formats.](5-p99-per-tune.svg)

**Peak play and mean advance cycles**

| Tune | Build | Peak 3 | Peak 4 | Peak 5 | Advance 3 | Advance 4 | Advance 5 |
|---|---:|---:|---:|---:|---:|---:|---:|
| Dopaminehufter | absolute | 4,560 | 4,420 | 4,762 | 941 | 965 | 1,189 |
| Eeyore | pc-relative | 4,980 | 4,902 | 4,922 | 830 | 814 | 861 |
| Imperium | pc-relative | 4,180 | 3,432 | 3,746 | 770 | 799 | 866 |
| Deeper - DDrums | pc-relative | 4,882 | 5,186 | 5,228 | 899 | 923 | 931 |
| En Route - The players | absolute | 4,876 | 4,510 | 4,540 | 941 | 902 | 909 |
| Low Signals | pc-relative | 4,954 | 4,764 | 5,172 | 970 | 920 | 930 |
| Jazz Type Thing | pc-relative | 3,692 | 3,546 | 3,964 | 815 | 787 | 986 |
| A New Sound | pc-relative | 4,444 | 4,484 | 4,528 | 876 | 911 | 920 |
| Hiscore | pc-relative | 2,954 | 2,860 | 3,498 | 544 | 564 | 623 |
| square-sync | pc-relative | 9,222 | 8,824 | 8,824 | 656 | 558 | 558 |

Compared with DTX4, the mean rose by 2.2% to 12.6% on the five tunes
with a smaller ring, mostly in the advance, and by 0.0% to 0.4% where
the ring is the same. The largest increases are 11.0% for
Dopaminehufter, with 68 bytes instead of 272, and 12.6% for Jazz Type
Thing, with 60 instead of 240. Eeyore also has a quarter of the ring,
but 136 bytes are left, and its mean rose by 2.2%. With equal rings, the
means differ by at most 1%.
