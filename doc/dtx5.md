# DTX5 against DTX3 and DTX4

The ten tunes of [dtx4.md](dtx4.md) written as DTX3, DTX4 and DTX5 tune
files, the DTX5 files by release 0.31.0 (DTX 0.16.0, MAAT 0.3.0): the
bytes of each file and of its state block at each unit and at rings up to
1,024 bytes, then what a play call costs on the rig. A DTX5 table is
DTX4's layout with every live column a MAAT stream whose calls may contain
calls, at most D frames open at once (tools.md 4.9): a call that is the
last token of a span goes on in the frame of the call around it. The
writer packs DTX5 with at most 6 calls open at once, and the payload
records the depth of each column, the most frames its stream has open at
once, and as D the deepest of them. The rest of a tune file is the same
under the three variants.

## The tunes

The ten of dtx4.md, nine demo songs of Rhyme and `square-sync`, the Rhyme
song in `ym/square-sync`; dtx4.md lists their rates, rows and effects.
Under DTX5 at unit 2 on the writer's ring, the depths of the live columns
are:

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

The state block of a DTX5 table is DTX4's at the same ring plus a stack of
4 bytes for each frame of a column's depth, 4 S bytes (DTX abi.md 3). The
ten stacks come to 2,460 bytes, against 3,612 under release 0.30.0, whose
depth counted calls, and 10,576 under release 0.29.0, whose stack was 8 D
bytes for each live column. Over the 180 DTX5 files of this report D is 6
in 9, 5 in 22, 4 in 68, 3 in 42, 2 in 21 and 1 in 18.

## How the figures were made

As in dtx4.md. Rhyme's `YmxsExporter` wrote each song's YMXS, through a
short program that calls `RhymeSongFileReader.Load` and
`YmxsExporter.Export`, and each YMXS was converted 54 times:

    ymxs-to-ymxr -dtx5 -k2 -m256 < tune.ymxs > tune.ymxr

under `-dtx3`, `-dtx4` and `-dtx5`, at `-k1`, `-k2` and `-k4`, and at
`-m64`, `-m128`, `-m256`, `-m512`, `-m1024` or no `-m`, where the writer
chooses the ring whose table and state block come to the least (tools.md
4.2). The file is the tune file's bytes: header, sources and packed
table. The state block is the RAM the player claims at init, outside the
file; both figures are the ones the tool reports. The DTX3 and DTX4
figures below are the ones of dtx4.md.

The cycles are the rig's (tools.md 17), over the first 3,000 frames of
each tune, square-sync's 768 rows played to 1,536 frames:

    DTX_WRITE=dtx-write python3 68k/test/emu/test_ymxr.py \
        -onlytunes -frames3000 -cycles tune.ymxr

at each unit on the writer's ring, and at unit 2 on each ring.
Dopaminehufter and En Route play on the `-abs` build and the other eight
on the default build, as in dtx4.md. The ticks cost the same under the
three variants at every setting measured, so the figures are the play
call alone. The p99 comes from the cost of every frame, through a copy of
`test_ymxr.py` with one line added to its report, as in dtx4.md. Every
tune of the 240 runs played as the specification reads.

## The size of the ten tunes

The ten tune files summed, and their state blocks:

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

At one ring DTX5 writes the smallest files of the three at every setting
but ring 1,024 at unit 1, where DTX3's are 0.5% smaller. DTX5 is smaller
than DTX4 by 1.9% to 16.9%, by the most at the smallest rings, and its
state block is larger by the stacks: 1,188 to 2,912 bytes over the ten
tunes. On the writer's ring the state blocks of DTX5 are the least of the
three, because the writer chooses smaller rings under DTX5.

![Figure 1: the ten tune files summed under DTX3, DTX4 and DTX5, by ring, at units 1, 2 and 4](dtx5/1-ten-tunes-by-ring.svg)

A tune needs its file and its state block in RAM at once, so the sum of
the two is the memory a tune costs:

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

DTX5 costs the least memory of the three at every setting but ring 1,024
at unit 1, where DTX3 costs 0.6% less; at unit 2 DTX5 costs 96 bytes less
there. On the writer's ring DTX5 costs 5.3% to 10.4% less than DTX4 and
14.5% to 19.4% less than DTX3. Against DTX5 of release 0.30.0 the ten
tunes cost 500 to 1,364 bytes less at each setting, the stacks alone: the
files and the rings the writer chooses are 0.30.0's.

![Figure 2: the ten tune files and their state blocks summed under DTX3, DTX4 and DTX5, by ring, at units 1, 2 and 4](dtx5/2-file-and-state-by-ring.svg)

## The size of each tune

At unit 2 on the writer's ring:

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

The writer chooses a smaller ring under DTX5 than under DTX4 for five of
the ten tunes, and the same ring for the other five; the largest DTX5 ring
at any unit is 144 bytes. The file and state block of nine tunes come to
less under DTX5 than under DTX4, by 1.3% for En Route to 22.6% for
Hiscore. square-sync costs 0.7% more: on its DTX4 ring, its file is 20
bytes larger and its stacks 8 bytes.

![Figure 3: the change in file and state block bytes from DTX3 and from DTX4 to DTX5 of each tune at unit 2 on the writer's ring](dtx5/3-change-per-tune.svg)

## The play call over the ten tunes

The p99 of a tune is the cost that at most 1% of its frames exceed: of
its n frames sorted by cost, the one at rank 0.99 n rounded up. The mean
and the p99 below are the averages of the ten tunes' figures, and the
most is the costliest frame of any of the ten:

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

At one ring a DTX5 play call costs 0.1% to 0.7% more than a DTX4 one on
the mean, and its p99 0.2% to 2.9% more, the most at the smallest ring. On
the writer's ring the mean is 2.6% to 3.2% higher and the p99 3.9% to 5.4%
higher, because the writer chooses smaller rings under DTX5 and a smaller
ring costs more a call: DTX5's mean at unit 2 is 2,096 cycles at ring 64
and 1,880 at 1,024. The costliest frame is square-sync's first under the
three variants, and DTX5's is DTX4's at every setting. Against DTX5 of
release 0.30.0 the p99 summed over the ten tunes moves by -0.24% to +0.01%
at each setting: a call that is the last token of a span adds to the stack
in 6 cycles less than a push, and any other call costs 8 cycles more to
open, 2 outside a call (MAAT RELEASES.md, go/v0.3.0).

![Figure 4: the mean and the p99 of the play call over the ten tunes under DTX3, DTX4 and DTX5, by ring, at unit 2](dtx5/4-play-call-by-ring.svg)

## The play call of each tune

At unit 2 on the writer's ring. The advance is the part of the call in
DTX's advance, the reader's turn a row:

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

The five tunes on a smaller DTX5 ring cost 2.2% to 12.6% more a call on
the mean than under DTX4, Jazz Type Thing the most on a ring of 60 bytes
against 240, and the advance of each rises by about as many cycles as its
call. The five on the same ring cost 0.0% to 0.4% more.

![Figure 5: the p99 of the play call of each tune under DTX3, DTX4 and DTX5 at unit 2 on the writer's ring](dtx5/5-p99-per-tune.svg)

## Summary

DTX5 costs the least memory, file and state block together, at every
setting measured but ring 1,024 at unit 1. On the writer's ring the ten
tunes come to 423,532 bytes at unit 2 under DTX5, against 456,288 under
DTX4 and 495,648 under DTX3. At one ring the DTX5 files are 1.9% to 16.9%
smaller than DTX4's, and the state blocks larger by 4 bytes for each frame
of a column's depth. The play call costs within 1% of DTX4's on the mean
at one ring, and 2.6% to 3.2% more on the writer's ring, where the rings
are smaller.

Some considerations for converting a tune:

- The writer chooses a ring by the bytes of table and state block, and
  leaves the play call out. Under DTX5 it chooses rings of 60 to 144
  bytes, and a tune on a ring a quarter of DTX4's, as Dopaminehufter and
  Jazz Type Thing are at unit 2, costs 11.0% and 12.6% more a call on the
  mean. `-m` with a larger ring lowers the call at the cost of RAM.
- The stacks cost 4 bytes for each frame of a column's depth, so a short
  tune with few calls gains least: square-sync, 768 rows and an S of 2,
  costs more under DTX5 than under DTX4.
- Where the player shares a frame with other code, the costliest frame
  bounds the raster time it needs: 8,824 cycles at unit 2 under DTX4 and
  DTX5, against 9,222 under DTX3.
- The figures cover ten tunes and the first 3,000 frames of each, with the
  writer's 6 calls open at once at the most. Dopaminehufter and En Route
  ran on the `-abs` build.
