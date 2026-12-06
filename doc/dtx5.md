# DTX5 against DTX3 and DTX4

The ten tunes of [dtx4.md](dtx4.md) written as DTX3, DTX4 and DTX5 tune
files by release 0.29.0 (DTX 0.14.0, MAAT 0.2.0): the bytes of each file
and of its state block at each unit and at rings up to 1,024 bytes, then
what a play call costs on the rig. A DTX5 table is DTX4's layout with
every live column a MAAT stream whose calls may contain calls, at most D
open at once (tools.md 4.9). The writer packs DTX5 at a D of 6, and the
payload records the deepest a column reaches. The rest of a tune file is
the same under the three variants.

## The tunes

The ten of dtx4.md, nine demo songs of Rhyme and `square-sync`, the Rhyme
song in `ym/square-sync`; dtx4.md lists their rates, rows and effects.
Under DTX5 at unit 2 on the writer's ring, the deepest call of a column
is:

| tune | live columns | D | stack bytes, 8 D a live column |
|---|---|---|---|
| Dopaminehufter | 29 | 6 | 1,392 |
| Eeyore | 29 | 6 | 1,392 |
| Imperium | 26 | 6 | 1,248 |
| Deeper - DDrums | 26 | 5 | 1,040 |
| En Route - The players | 26 | 6 | 1,248 |
| Low Signals | 26 | 5 | 1,040 |
| Jazz Type Thing | 24 | 6 | 1,152 |
| A New Sound | 25 | 6 | 1,200 |
| Hiscore | 13 | 6 | 624 |
| square-sync | 15 | 2 | 240 |

The state block of a DTX5 table is DTX4's at the same ring plus a stack
of 8 D bytes for each live column (DTX abi.md 3). Over the 180 DTX5 files
of this report D is 6 in 88, 5 in 31, 4 in 23, 3 in 14, 2 in 8 and 1 in
16.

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
| 1 | the writer's | 399,404 | 396,536 | 359,344 | -9.4% | 75,062 | 46,866 | 45,530 |
| 1 | 64 | 536,224 | 441,980 | 366,836 | -17.0% | 28,462 | 28,462 | 39,294 |
| 1 | 128 | 455,452 | 402,700 | 355,784 | -11.7% | 43,356 | 43,356 | 53,532 |
| 1 | 256 | 406,444 | 381,932 | 347,880 | -8.9% | 78,124 | 78,124 | 87,972 |
| 1 | 512 | 367,136 | 372,844 | 343,828 | -7.8% | 135,728 | 135,728 | 145,344 |
| 1 | 1,024 | 341,196 | 368,052 | 342,640 | -6.9% | 256,913 | 256,913 | 266,425 |
| 2 | the writer's | 412,668 | 393,616 | 384,108 | -2.4% | 82,980 | 62,672 | 47,280 |
| 2 | 64 | 583,348 | 466,088 | 396,556 | -14.9% | 28,492 | 28,492 | 39,484 |
| 2 | 128 | 488,500 | 418,220 | 380,788 | -9.0% | 43,416 | 43,416 | 53,272 |
| 2 | 256 | 431,196 | 392,488 | 368,740 | -6.1% | 78,244 | 78,244 | 87,516 |
| 2 | 512 | 385,932 | 370,008 | 353,472 | -4.5% | 135,458 | 135,458 | 143,122 |
| 2 | 1,024 | 352,996 | 363,732 | 351,180 | -3.5% | 256,868 | 256,868 | 263,972 |
| 4 | the writer's | 469,140 | 422,984 | 422,024 | -0.2% | 105,208 | 65,752 | 48,256 |
| 4 | 64 | 751,060 | 498,880 | 435,136 | -12.8% | 29,448 | 29,448 | 39,720 |
| 4 | 128 | 600,968 | 449,604 | 417,924 | -7.0% | 45,328 | 45,328 | 55,392 |
| 4 | 256 | 529,880 | 426,292 | 406,100 | -4.7% | 74,460 | 74,460 | 82,668 |
| 4 | 512 | 452,040 | 397,040 | 385,776 | -2.8% | 135,352 | 135,352 | 142,584 |
| 4 | 1,024 | 416,656 | 385,656 | 378,004 | -2.0% | 256,656 | 256,656 | 262,864 |

At one ring DTX5 writes the smallest files of the three at every setting
but ring 1,024 at unit 1, where DTX3's are 0.4% smaller. DTX5 is smaller
than DTX4 by 2.0% to 17.0%, by the most at the smallest rings, and its
state block is larger by the stacks: 6,208 to 10,992 bytes over the ten
tunes. On the writer's ring the state blocks of DTX5 are the least of the
three, because the writer chooses smaller rings under DTX5.

![Figure 1: the ten tune files summed under DTX3, DTX4 and DTX5, by ring, at units 1, 2 and 4](dtx5/1-ten-tunes-by-ring.svg)

A tune needs its file and its state block in RAM at once, so the sum of
the two is the memory a tune costs:

| unit | ring | DTX3 | DTX4 | DTX5 | DTX5 against DTX3 | DTX5 against DTX4 |
|---|---|---|---|---|---|---|
| 1 | the writer's | 474,466 | 443,402 | 404,874 | -14.7% | -8.7% |
| 1 | 64 | 564,686 | 470,442 | 406,130 | -28.1% | -13.7% |
| 1 | 128 | 498,808 | 446,056 | 409,316 | -17.9% | -8.2% |
| 1 | 256 | 484,568 | 460,056 | 435,852 | -10.1% | -5.3% |
| 1 | 512 | 502,864 | 508,572 | 489,172 | -2.7% | -3.8% |
| 1 | 1,024 | 598,109 | 624,965 | 609,065 | +1.8% | -2.5% |
| 2 | the writer's | 495,648 | 456,288 | 431,388 | -13.0% | -5.5% |
| 2 | 64 | 611,840 | 494,580 | 436,040 | -28.7% | -11.8% |
| 2 | 128 | 531,916 | 461,636 | 434,060 | -18.4% | -6.0% |
| 2 | 256 | 509,440 | 470,732 | 456,256 | -10.4% | -3.1% |
| 2 | 512 | 521,390 | 505,466 | 496,594 | -4.8% | -1.8% |
| 2 | 1,024 | 609,864 | 620,600 | 615,152 | +0.9% | -0.9% |
| 4 | the writer's | 574,348 | 488,736 | 470,280 | -18.1% | -3.8% |
| 4 | 64 | 780,508 | 528,328 | 474,856 | -39.2% | -10.1% |
| 4 | 128 | 646,296 | 494,932 | 473,316 | -26.8% | -4.4% |
| 4 | 256 | 604,340 | 500,752 | 488,768 | -19.1% | -2.4% |
| 4 | 512 | 587,392 | 532,392 | 528,360 | -10.0% | -0.8% |
| 4 | 1,024 | 673,312 | 642,312 | 640,868 | -4.8% | -0.2% |

DTX5 costs the least memory of the three at every setting but ring 1,024
at units 1 and 2, where DTX3 costs 1.8% and 0.9% less. On the writer's
ring DTX5 costs 3.8% to 8.7% less than DTX4 and 13.0% to 18.1% less than
DTX3.

![Figure 2: the ten tune files and their state blocks summed under DTX3, DTX4 and DTX5, by ring, at units 1, 2 and 4](dtx5/2-file-and-state-by-ring.svg)

## The size of each tune

At unit 2 on the writer's ring:

| tune | DTX3 ring | DTX4 ring | DTX5 ring | D | DTX3 table | DTX4 table | DTX5 table | DTX3 state block | DTX4 state block | DTX5 state block | DTX3 file | DTX4 file | DTX5 file |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Dopaminehufter | 544 | 272 | 68 | 6 | 16,448 | 22,830 | 24,698 | 17,288 | 9,400 | 4,876 | 79,788 | 86,172 | 88,040 |
| Eeyore | 544 | 544 | 136 | 6 | 91,672 | 83,422 | 80,116 | 17,288 | 17,288 | 6,848 | 94,748 | 86,500 | 83,192 |
| Imperium | 480 | 240 | 120 | 6 | 25,924 | 26,760 | 25,754 | 13,848 | 7,608 | 5,736 | 26,540 | 27,376 | 26,372 |
| Deeper - DDrums | 240 | 120 | 120 | 5 | 16,940 | 16,170 | 14,682 | 7,608 | 4,488 | 5,528 | 20,416 | 19,648 | 18,160 |
| En Route - The players | 120 | 120 | 120 | 6 | 26,540 | 19,724 | 17,852 | 4,488 | 4,488 | 5,736 | 127,356 | 120,540 | 118,668 |
| Low Signals | 120 | 120 | 120 | 5 | 19,080 | 15,798 | 14,100 | 4,488 | 4,488 | 5,528 | 19,516 | 16,236 | 14,536 |
| Jazz Type Thing | 240 | 240 | 60 | 6 | 26,040 | 19,576 | 19,446 | 7,032 | 7,032 | 3,864 | 26,456 | 19,992 | 19,864 |
| A New Sound | 120 | 60 | 60 | 6 | 8,536 | 8,818 | 8,148 | 4,320 | 2,820 | 4,020 | 10,156 | 10,440 | 9,768 |
| Hiscore | 240 | 120 | 60 | 6 | 6,376 | 5,212 | 4,002 | 4,280 | 2,720 | 2,564 | 6,400 | 5,236 | 4,028 |
| square-sync | 68 | 68 | 68 | 2 | 1,252 | 1,436 | 1,440 | 2,340 | 2,340 | 2,580 | 1,292 | 1,476 | 1,480 |

The writer chooses a smaller ring under DTX5 than under DTX4 for five of
the ten tunes, and the same ring for the other five; the largest DTX5
ring at any unit is 144 bytes. The file and state block of eight tunes
come to less under DTX5 than under DTX4, by 0.5% for En Route to 17.1%
for Hiscore. A New Sound costs 4.0% more and square-sync 6.4% more. Each
is on its DTX4 ring, where the file of A New Sound is 672 bytes smaller
and its stacks 1,200 bytes, and the file of square-sync 4 bytes larger
and its stacks 240 bytes.

![Figure 3: the change in file and state block bytes from DTX3 and from DTX4 to DTX5 of each tune at unit 2 on the writer's ring](dtx5/3-change-per-tune.svg)

## The play call over the ten tunes

The p99 of a tune is the cost that at most 1% of its frames exceed: of
its n frames sorted by cost, the one at rank 0.99 n rounded up. The mean
and the p99 below are the averages of the ten tunes' figures, and the
most is the costliest frame of any of the ten:

| unit | ring | DTX3 mean | DTX4 mean | DTX5 mean | DTX5 against DTX4 | DTX3 p99 | DTX4 p99 | DTX5 p99 | DTX5 against DTX4 | DTX3 most | DTX4 most | DTX5 most |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | the writer's | 2,207 | 2,204 | 2,260 | +2.5% | 4,482 | 4,013 | 4,185 | +4.3% | 8,998 | 8,658 | 8,658 |
| 2 | the writer's | 1,981 | 1,971 | 2,032 | +3.1% | 3,753 | 3,435 | 3,616 | +5.3% | 9,222 | 8,824 | 8,824 |
| 4 | the writer's | 1,870 | 1,901 | 1,958 | +3.0% | 3,292 | 3,356 | 3,483 | +3.8% | 8,874 | 8,910 | 8,910 |
| 2 | 64 | 2,130 | 2,081 | 2,094 | +0.6% | 4,018 | 3,702 | 3,794 | +2.5% | 9,222 | 8,824 | 8,824 |
| 2 | 128 | 2,036 | 1,990 | 1,996 | +0.3% | 3,886 | 3,464 | 3,502 | +1.1% | 9,176 | 8,808 | 8,808 |
| 2 | 256 | 1,969 | 1,934 | 1,937 | +0.2% | 3,707 | 3,358 | 3,378 | +0.6% | 9,206 | 8,808 | 8,808 |
| 2 | 512 | 1,936 | 1,905 | 1,906 | +0.1% | 3,636 | 3,287 | 3,302 | +0.5% | 9,206 | 8,808 | 8,808 |
| 2 | 1,024 | 1,902 | 1,878 | 1,879 | +0.1% | 3,483 | 3,162 | 3,165 | +0.1% | 9,168 | 8,770 | 8,770 |

At one ring a DTX5 play call costs 0.1% to 0.6% more than a DTX4 one on
the mean, and its p99 0.1% to 2.5% more, the most at the smallest ring.
On the writer's ring the mean is 2.5% to 3.1% higher and the p99 3.8% to
5.3% higher, because the writer chooses smaller rings under DTX5 and a
smaller ring costs more a call: DTX5's mean at unit 2 is 2,094 cycles at
ring 64 and 1,879 at 1,024. The costliest frame is square-sync's first
under the three variants, and DTX5's is DTX4's at every setting.

![Figure 4: the mean and the p99 of the play call over the ten tunes under DTX3, DTX4 and DTX5, by ring, at unit 2](dtx5/4-play-call-by-ring.svg)

## The play call of each tune

At unit 2 on the writer's ring. The advance is the part of the call in
DTX's advance, the reader's turn a row:

| tune | build | DTX3 mean | DTX4 mean | DTX5 mean | DTX3 p99 | DTX4 p99 | DTX5 p99 | DTX3 most | DTX4 most | DTX5 most | DTX3 advance | DTX4 advance | DTX5 advance |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Dopaminehufter | absolute | 2,025 | 2,049 | 2,270 | 3,770 | 3,652 | 4,078 | 4,560 | 4,420 | 4,728 | 941 | 965 | 1,185 |
| Eeyore | pc-relative | 2,061 | 2,045 | 2,090 | 3,698 | 3,432 | 3,724 | 4,980 | 4,902 | 4,900 | 830 | 814 | 860 |
| Imperium | pc-relative | 1,625 | 1,655 | 1,720 | 2,844 | 2,734 | 2,906 | 4,180 | 3,432 | 3,698 | 770 | 799 | 865 |
| Deeper - DDrums | pc-relative | 2,159 | 2,183 | 2,189 | 4,002 | 3,866 | 3,880 | 4,882 | 5,186 | 5,206 | 899 | 923 | 929 |
| En Route - The players | absolute | 2,042 | 2,003 | 2,009 | 3,752 | 3,550 | 3,566 | 4,876 | 4,510 | 4,536 | 941 | 902 | 908 |
| Low Signals | pc-relative | 2,254 | 2,204 | 2,212 | 4,150 | 3,892 | 3,950 | 4,954 | 4,764 | 5,150 | 970 | 920 | 928 |
| Jazz Type Thing | pc-relative | 1,616 | 1,587 | 1,784 | 3,132 | 2,844 | 3,346 | 3,692 | 3,546 | 3,938 | 815 | 787 | 984 |
| A New Sound | pc-relative | 1,848 | 1,884 | 1,890 | 3,304 | 3,330 | 3,356 | 4,444 | 4,484 | 4,504 | 876 | 911 | 918 |
| Hiscore | pc-relative | 1,172 | 1,192 | 1,249 | 2,564 | 2,544 | 2,778 | 2,954 | 2,860 | 3,402 | 544 | 564 | 621 |
| square-sync | pc-relative | 3,005 | 2,908 | 2,908 | 6,314 | 4,504 | 4,572 | 9,222 | 8,824 | 8,824 | 656 | 558 | 558 |

The five tunes on a smaller DTX5 ring cost 2.2% to 12.4% more a call on
the mean than under DTX4, Jazz Type Thing the most on a ring of 60 bytes
against 240, and the advance of each rises by about as many cycles as
its call. The five on the same ring cost 0.0% to 0.4% more.

![Figure 5: the p99 of the play call of each tune under DTX3, DTX4 and DTX5 at unit 2 on the writer's ring](dtx5/5-p99-per-tune.svg)

## Summary

DTX5 costs the least memory, file and state block together, at every
setting measured but ring 1,024 at units 1 and 2. On the writer's ring
the ten tunes come to 431,388 bytes at unit 2 under DTX5, against 456,288
under DTX4 and 495,648 under DTX3. At one ring the DTX5 files are 2.0% to
17.0% smaller than DTX4's, and the state blocks larger by 8 D bytes a
live column. The play call costs within 1% of DTX4's on the mean at one
ring, and 2.5% to 3.1% more on the writer's ring, where the rings are
smaller.

Some considerations for converting a tune:

- The writer chooses a ring by the bytes of table and state block, and
  leaves the play call out. Under DTX5 it chooses rings of 60 to 144
  bytes, and a tune on a ring a quarter of DTX4's, as Dopaminehufter and
  Jazz Type Thing are at unit 2, costs 10.8% and 12.4% more a call on the
  mean. `-m` with a larger ring lowers the call at the cost of RAM.
- The stacks cost a fixed 8 D bytes a live column, so a short tune with
  few calls gains least: square-sync, 768 rows and a D of 2, and A New
  Sound cost more under DTX5 than under DTX4.
- Where the player shares a frame with other code, the costliest frame
  bounds the raster time it needs: 8,824 cycles at unit 2 under DTX4 and
  DTX5, against 9,222 under DTX3.
- The figures cover ten tunes and the first 3,000 frames of each, at the
  writer's D of 6. Dopaminehufter and En Route ran on the `-abs` build.
