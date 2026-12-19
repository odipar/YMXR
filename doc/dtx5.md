# DTX5 against DTX3 and DTX4

DTX5 uses the DTX4 layout and permits nested calls in MAAT streams.
The rest of the tune file stays the same. Compare
[combined memory](#the-size-of-the-ten-tunes),
[play calls](#the-play-call-over-the-ten-tunes) or the [summary](#summary).

The test used the ten [DTX4 comparison tunes](dtx4.md), nine RhYMe
demos and `square-sync`, at rings up to 1,024 bytes. Release 0.31.0
(DTX 0.16.0, MAAT 0.3.0) produced the DTX5 files.

## Summary

**Memory.** DTX5 used the least combined file and state block memory
except at ring 1,024 and unit 1. At unit 2 with writer-selected rings,
the ten tunes used 423,532 bytes under DTX5, 456,288 under DTX4 and
495,648 under DTX3.

**Equal rings.** DTX5 files were 1.9% to 16.9% smaller than DTX4
files. The stack adds 4 bytes per frame of column depth. For a short
tune such as `square-sync` (768 rows, S of 2), DTX5 used more memory
than DTX4. Mean play costs differed by at most 1% at the same ring.

**Writer-selected rings.** The writer minimises table and state block
bytes. It chose 60 to 144 bytes under DTX5. The mean play call cost
2.6% to 3.2% more than under DTX4. At unit 2, Dopaminehufter and
Jazz Type Thing used a quarter of the DTX4 ring and cost 11.0% and
12.6% more per call respectively. A larger ring (`-m`) trades RAM
for a lower mean.

**Interrupt budget.** At unit 2 the costliest frame was 8,824 cycles
under DTX4 and DTX5, against 9,222 under DTX3. The comparison covers
the first 3,000 frames per tune with at most 6 calls open. Dopaminehufter
and En Route used the `-abs` build.

## The tunes

The writer permits at most 6 open calls (tools.md 4.9). A call at
the end of a span reuses its caller's frame. The payload records the
maximum depth per live column. D is the greatest of these depths.
The table uses unit 2 and the writer's ring.

<details>
<summary>Stack depth by tune</summary>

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

</details>

At equal rings, DTX5 adds 4 S bytes to DTX4 for stacks (DTX abi.md 3). The
ten stacks total 2,460 bytes. Release 0.30.0 counted calls for depth and
used 3,612. Release 0.29.0 allocated 8 D bytes per live column, totalling
10,576. Across 180 files, D was 6 in 9, 5 in 22, 4 in 68, 3 in 42, 2 in 21
and 1 in 18.

## How the figures were made

As in [DTX4](dtx4.md#how-the-figures-were-made), a short program called
RhYMe's `RhymeSongFileReader.Load` and `YmxsExporter.Export`. Each song
had 54 conversions, for example

    ymxs-to-ymxr -dtx5 -k2 -m256 < tune.ymxs > tune.ymxr

Combine `-dtx3`, `-dtx4` or `-dtx5` with `-k1`, `-k2` or `-k4` and `-m64`,
`-m128`, `-m256`, `-m512`, `-m1024` or automatic ring selection (tools.md
4.2). Automatic selection minimises table plus state block. The file
includes header, sources and packed table. The state block uses separate
RAM at init. DTX3 and DTX4 figures come from dtx4.md.

The rig measured up to 3,000 frames per tune (tools.md 17), or 1,536 for
the 768 rows of `square-sync`.

    DTX_WRITE=dtx-write python3 68k/test/emu/test_ymxr.py \
        -onlytunes -frames3000 -cycles tune.ymxr

All units used automatic rings. Unit 2 also used every fixed setting.
Dopaminehufter and En Route used `-abs`, the other eight the default
build. Only play costs differed across variants. As in dtx4.md, an extra
report line in a copy of `test_ymxr.py` supplied frame costs for p99. All
240 runs matched the specification.

## The size of the ten tunes

The ten tune files summed, and their state blocks:

<details>
<summary>File and state totals by unit and ring (bytes)</summary>

| unit | ring | DTX3 file | DTX4 file | DTX5 file | DTX5 against DTX4 | DTX3 state block | DTX4 state block | DTX5 state block |
|---|---|---|---|---|---|---|---|---|
| 1 | the writer's | 399,404 | 396,536 | 359,604 | -9.3% | 75,062 | 46,866 | 37,862 |
| 1 | 64 | 536,224 | 441,980 | 367,096 | -16.9% | 28,462 | 28,462 | 31,374 |
| 1 | 128 | 455,452 | 402,700 | 356,044 | -11.6% | 43,356 | 43,356 | 45,932 |
| 1 | 256 | 406,444 | 381,932 | 348,140 | -8.8% | 78,124 | 78,124 | 80,428 |
| 1 | 512 | 367,136 | 372,844 | 344,088 | -7.7% | 135,728 | 135,728 | 137,956 |
| 1 | 1,024 | 341,196 | 368,052 | 342,900 | -6.8% | 256,913 | 256,913 | 259,021 |
| 2 | the writer's | 412,668 | 393,616 | 384,368 | -2.3% | 82,980 | 62,672 | 39,164 |
| 2 | 64 | 583,348 | 466,088 | 396,816 | -14.9% | 28,492 | 28,492 | 31,204 |
| 2 | 128 | 488,500 | 418,220 | 381,048 | -8.9% | 43,416 | 43,416 | 45,764 |
| 2 | 256 | 431,196 | 392,488 | 369,000 | -6.0% | 78,244 | 78,244 | 80,220 |
| 2 | 512 | 385,932 | 370,008 | 353,732 | -4.4% | 135,458 | 135,458 | 137,166 |
| 2 | 1,024 | 352,996 | 363,732 | 351,440 | -3.4% | 256,868 | 256,868 | 258,328 |
| 4 | the writer's | 469,140 | 422,984 | 422,284 | -0.2% | 105,208 | 65,752 | 40,564 |
| 4 | 64 | 751,060 | 498,880 | 435,396 | -12.7% | 29,448 | 29,448 | 32,096 |
| 4 | 128 | 600,968 | 449,604 | 418,184 | -7.0% | 45,328 | 45,328 | 47,576 |
| 4 | 256 | 529,880 | 426,292 | 406,360 | -4.7% | 74,460 | 74,460 | 76,376 |
| 4 | 512 | 452,040 | 397,040 | 386,036 | -2.8% | 135,352 | 135,352 | 136,856 |
| 4 | 1,024 | 416,656 | 385,656 | 378,264 | -1.9% | 256,656 | 256,656 | 257,844 |

</details>

At equal rings DTX5 files were smallest except at unit 1, ring 1,024,
where DTX3 saved 0.5%. Savings over DTX4 ranged from 1.9% to 16.9%,
highest at small rings. Stacks added 1,188 to 2,912 bytes across ten
tunes. With automatic selection DTX5 used smaller rings and the least
state memory.

![Figure 1: the ten tune files summed under DTX3, DTX4 and DTX5, by ring, at units 1, 2 and 4](dtx5/1-ten-tunes-by-ring.svg)

Playback needs file and state block in RAM together.

<details>
<summary>Combined memory by unit and ring (bytes)</summary>

| unit | ring | DTX3 | DTX4 | DTX5 | DTX5 against DTX3 | DTX5 against DTX4 |
|---|---|---|---|---|---|---|
| 1 | the writer's | 474,466 | 443,402 | 397,466 | -16.2% | -10.4% |
| 1 | 64 | 564,686 | 470,442 | 398,470 | -29.4% | -15.3% |
| 1 | 128 | 498,808 | 446,056 | 401,976 | -19.4% | -9.9% |
| 1 | 256 | 484,568 | 460,056 | 428,568 | -11.6% | -6.8% |
| 1 | 512 | 502,864 | 508,572 | 482,044 | -4.1% | -5.2% |
| 1 | 1,024 | 598,109 | 624,965 | 601,921 | +0.6% | -3.7% |
| 2 | the writer's | 495,648 | 456,288 | 423,532 | -14.5% | -7.2% |
| 2 | 64 | 611,840 | 494,580 | 428,020 | -30.0% | -13.5% |
| 2 | 128 | 531,916 | 461,636 | 426,812 | -19.8% | -7.5% |
| 2 | 256 | 509,440 | 470,732 | 449,220 | -11.8% | -4.6% |
| 2 | 512 | 521,390 | 505,466 | 490,898 | -5.8% | -2.9% |
| 2 | 1,024 | 609,864 | 620,600 | 609,768 | -0.0% | -1.7% |
| 4 | the writer's | 574,348 | 488,736 | 462,848 | -19.4% | -5.3% |
| 4 | 64 | 780,508 | 528,328 | 467,492 | -40.1% | -11.5% |
| 4 | 128 | 646,296 | 494,932 | 465,760 | -27.9% | -5.9% |
| 4 | 256 | 604,340 | 500,752 | 482,736 | -20.1% | -3.6% |
| 4 | 512 | 587,392 | 532,392 | 522,892 | -11.0% | -1.8% |
| 4 | 1,024 | 673,312 | 642,312 | 636,108 | -5.5% | -1.0% |

</details>

DTX5 costs the least memory of the three at every setting but ring 1,024
at unit 1, where DTX3 costs 0.6% less; at unit 2 DTX5 costs 96 bytes less
there. On the writer's ring DTX5 costs 5.3% to 10.4% less than DTX4 and
14.5% to 19.4% less than DTX3. Against DTX5 of release 0.30.0 the ten
tunes cost 500 to 1,364 bytes less at each setting, the stacks alone: the
files and the rings the writer chooses are 0.30.0's.

![Figure 2: the ten tune files and their state blocks summed under DTX3, DTX4 and DTX5, by ring, at units 1, 2 and 4](dtx5/2-file-and-state-by-ring.svg)

## The size of each tune

At unit 2 on the writer's ring:

<details>
<summary>Ring, file and memory by tune (bytes)</summary>

| tune | DTX3 ring | DTX4 ring | DTX5 ring | D | DTX3 table | DTX4 table | DTX5 table | DTX3 state block | DTX4 state block | DTX5 state block | DTX3 file | DTX4 file | DTX5 file |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Dopaminehufter | 544 | 272 | 68 | 4 | 16,448 | 22,830 | 24,730 | 17,288 | 9,400 | 3,828 | 79,788 | 86,172 | 88,072 |
| Eeyore | 544 | 544 | 136 | 5 | 91,672 | 83,422 | 80,148 | 17,288 | 17,288 | 5,892 | 94,748 | 86,500 | 83,224 |
| Imperium | 480 | 240 | 120 | 4 | 25,924 | 26,760 | 25,782 | 13,848 | 7,608 | 4,788 | 26,540 | 27,376 | 26,400 |
| Deeper - DDrums | 240 | 120 | 120 | 3 | 16,940 | 16,170 | 14,710 | 7,608 | 4,488 | 4,720 | 20,416 | 19,648 | 18,188 |
| En Route - The players | 120 | 120 | 120 | 4 | 26,540 | 19,724 | 17,880 | 4,488 | 4,488 | 4,744 | 127,356 | 120,540 | 118,696 |
| Low Signals | 120 | 120 | 120 | 3 | 19,080 | 15,798 | 14,128 | 4,488 | 4,488 | 4,724 | 19,516 | 16,236 | 14,564 |
| Jazz Type Thing | 240 | 240 | 60 | 5 | 26,040 | 19,576 | 19,470 | 7,032 | 7,032 | 3,004 | 26,456 | 19,992 | 19,888 |
| A New Sound | 120 | 60 | 60 | 3 | 8,536 | 8,818 | 8,176 | 4,320 | 2,820 | 3,004 | 10,156 | 10,440 | 9,796 |
| Hiscore | 240 | 120 | 60 | 4 | 6,376 | 5,212 | 4,018 | 4,280 | 2,720 | 2,112 | 6,400 | 5,236 | 4,044 |
| square-sync | 68 | 68 | 68 | 1 | 1,252 | 1,436 | 1,456 | 2,340 | 2,340 | 2,348 | 1,292 | 1,476 | 1,496 |

</details>

DTX5 reduced the ring for five tunes and matched DTX4 on five. No ring
exceeded 144 bytes. Combined savings ranged from 1.3% for En Route to
22.6% for Hiscore across nine tunes. At the same ring, square-sync needed
0.7% more, 20 extra file bytes and 8 stack bytes.

![Figure 3: the change in file and state block bytes from DTX3 and from DTX4 to DTX5 of each tune at unit 2 on the writer's ring](dtx5/3-change-per-tune.svg)

## The play call over the ten tunes

For each tune, sort n frame costs and round rank 0.99 n up to find p99. At
most 1% of frames cost more. Average the ten means and the ten p99 values
separately. The peak is the costliest frame across all tunes.

<details>
<summary>Mean, p99 and peak by unit and ring (cycles)</summary>

| unit | ring | DTX3 mean | DTX4 mean | DTX5 mean | DTX5 against DTX4 | DTX3 p99 | DTX4 p99 | DTX5 p99 | DTX5 against DTX4 | DTX3 most | DTX4 most | DTX5 most |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | the writer's | 2,207 | 2,204 | 2,262 | +2.6% | 4,482 | 4,013 | 4,197 | +4.6% | 8,998 | 8,658 | 8,658 |
| 2 | the writer's | 1,981 | 1,971 | 2,034 | +3.2% | 3,753 | 3,435 | 3,620 | +5.4% | 9,222 | 8,824 | 8,824 |
| 4 | the writer's | 1,870 | 1,901 | 1,960 | +3.1% | 3,292 | 3,356 | 3,488 | +3.9% | 8,874 | 8,910 | 8,910 |
| 2 | 64 | 2,130 | 2,081 | 2,096 | +0.7% | 4,018 | 3,702 | 3,811 | +2.9% | 9,222 | 8,824 | 8,824 |
| 2 | 128 | 2,036 | 1,990 | 1,997 | +0.4% | 3,886 | 3,464 | 3,507 | +1.2% | 9,176 | 8,808 | 8,808 |
| 2 | 256 | 1,969 | 1,934 | 1,938 | +0.2% | 3,707 | 3,358 | 3,377 | +0.6% | 9,206 | 8,808 | 8,808 |
| 2 | 512 | 1,936 | 1,905 | 1,907 | +0.1% | 3,636 | 3,287 | 3,305 | +0.5% | 9,206 | 8,808 | 8,808 |
| 2 | 1,024 | 1,902 | 1,878 | 1,880 | +0.1% | 3,483 | 3,162 | 3,168 | +0.2% | 9,168 | 8,770 | 8,770 |

</details>

Compared with DTX4 at equal rings, DTX5 raised the mean by 0.1% to 0.7%
and p99 by 0.2% to 2.9%, most at the smallest ring. Smaller automatic
rings raised the mean by 2.6% to 3.2% and p99 by 3.9% to 5.4%. At unit 2
the DTX5 mean fell from 2,096 cycles at ring 64 to 1,880 at 1,024.

The first square-sync frame set the peak for all three variants. DTX4 and
DTX5 peaks matched at every setting. Against release 0.30.0, summed p99
changed by -0.24% to +0.01%. At span end a call saves 6 cycles over a
push. Other calls cost 8 extra cycles to open, 2 outside a call (MAAT
RELEASES.md, go/v0.3.0).

![Figure 4: the mean and the p99 of the play call over the ten tunes under DTX3, DTX4 and DTX5, by ring, at unit 2](dtx5/4-play-call-by-ring.svg)

## The play call of each tune

At unit 2 on the writer's ring. The advance is the part of the call in
DTX's advance, the reader's turn a row:

<details>
<summary>Build and play costs by tune (cycles)</summary>

| tune | build | DTX3 mean | DTX4 mean | DTX5 mean | DTX3 p99 | DTX4 p99 | DTX5 p99 | DTX3 most | DTX4 most | DTX5 most | DTX3 advance | DTX4 advance | DTX5 advance |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Dopaminehufter | absolute | 2,025 | 2,049 | 2,274 | 3,770 | 3,652 | 4,102 | 4,560 | 4,420 | 4,762 | 941 | 965 | 1,189 |
| Eeyore | pc-relative | 2,061 | 2,045 | 2,091 | 3,698 | 3,432 | 3,724 | 4,980 | 4,902 | 4,922 | 830 | 814 | 861 |
| Imperium | pc-relative | 1,625 | 1,655 | 1,721 | 2,844 | 2,734 | 2,906 | 4,180 | 3,432 | 3,746 | 770 | 799 | 866 |
| Deeper - DDrums | pc-relative | 2,159 | 2,183 | 2,190 | 4,002 | 3,866 | 3,880 | 4,882 | 5,186 | 5,228 | 899 | 923 | 931 |
| En Route - The players | absolute | 2,042 | 2,003 | 2,010 | 3,752 | 3,550 | 3,566 | 4,876 | 4,510 | 4,540 | 941 | 902 | 909 |
| Low Signals | pc-relative | 2,254 | 2,204 | 2,213 | 4,150 | 3,892 | 3,926 | 4,954 | 4,764 | 5,172 | 970 | 920 | 930 |
| Jazz Type Thing | pc-relative | 1,616 | 1,587 | 1,787 | 3,132 | 2,844 | 3,372 | 3,692 | 3,546 | 3,964 | 815 | 787 | 986 |
| A New Sound | pc-relative | 1,848 | 1,884 | 1,892 | 3,304 | 3,330 | 3,368 | 4,444 | 4,484 | 4,528 | 876 | 911 | 920 |
| Hiscore | pc-relative | 1,172 | 1,192 | 1,251 | 2,564 | 2,544 | 2,782 | 2,954 | 2,860 | 3,498 | 544 | 564 | 623 |
| square-sync | pc-relative | 3,005 | 2,908 | 2,908 | 6,314 | 4,504 | 4,572 | 9,222 | 8,824 | 8,824 | 656 | 558 | 558 |

</details>

Mean cost rose 2.2% to 12.6% on the five smaller rings, almost all in
advance. Jazz Type Thing rose most (60 bytes against 240). The other five
rose 0.0% to 0.4%.

![Figure 5: the p99 of the play call of each tune under DTX3, DTX4 and DTX5 at unit 2 on the writer's ring](dtx5/5-p99-per-tune.svg)
