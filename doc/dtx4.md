# DTX4 against DTX3

Ten tunes written as DTX3 and as DTX4 tune files by release 0.28.2 (DTX
0.13.2, MAAT 0.1.3): the bytes of each file and of its state block at
each unit and at rings up to 1,024 bytes, then what a play call costs on
the rig. A DTX3 table packs each live column as an ST4 stream and a DTX4
table as a MAAT stream (tools.md 4.9); the rest of a tune file is the same
under both.

## The tunes

Nine are demo songs of Rhyme, the tracker, under its `examples/songs`. No
demo song there syncs a square, so the tenth is `square-sync`, the Rhyme
song in `ym/square-sync`. The effects are counted from each tune's YMXS: a
square source runs a SID voice, an envelope source the sync-buzzer, a
transformation is a volume lookup, and a tune with `syncSteps` syncs a
square. A sample source is a digidrum, and a wavetable source a waveform
played through a volume register.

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

Rhyme's `YmxsExporter` wrote each song's YMXS; Rhyme has no command for
it, so a short program calls `RhymeSongFileReader.Load` and
`YmxsExporter.Export`. Each YMXS was then converted 36 times:

    ymxs-to-ymxr -dtx3 -k2 -m256 < tune.ymxs > tune.ymxr

under `-dtx3` and `-dtx4`, at `-k1`, `-k2` and `-k4`, and at `-m64`,
`-m128`, `-m256`, `-m512`, `-m1024` or no `-m`, where the writer chooses
the ring whose table and state block come to the least (tools.md 4.2).
The file is the tune file's bytes: header, sources and packed table. The
table is the packed table alone, and the state block is the RAM the
player claims at init, outside the file; both figures are the ones the
tool reports. A ring is a multiple of the period, so the ring of a file
can differ from N: `-m64` wrote rings of 60 to 72 bytes and `-m512` rings
of 504 to 528. The ring the writer chose was at most 576 bytes.

The cycles are the rig's (tools.md 17), over the first 3,000 frames of
each tune, square-sync's 768 rows played to 1,536 frames:

    DTX_WRITE=dtx-write python3 68k/test/emu/test_ymxr.py \
        -onlytunes -frames3000 -cycles tune.ymxr

at each unit on the writer's ring, and at unit 2 on each ring.
Dopaminehufter and En Route end more than 32,767 bytes past the core's
first byte, beyond the row read through the program counter (BINARIES.md
1.5, switch 2), and init rejects them on the default build. The rig plays
those two with `-abs`, the build with `YMXR_PCREL=0`, and the other eight
on the default build; the per-tune table below names the build. The
ticks cost the same under both variants at every setting measured, so
the figures are the play call alone. The rig reports a tune's mean and
costliest call; the p99 comes from the cost of every frame, which the rig
records, through a copy of `test_ymxr.py` with one line added to its
report. A second run of all sixteen settings repeated every mean, most
and advance of the first.

## The size of the ten tunes

The ten tune files summed, and their state blocks:

| unit | ring | DTX3 file | DTX4 file | change | DTX3 state block | DTX4 state block |
|---|---|---|---|---|---|---|
| 1 | the writer's | 399,404 | 396,536 | -0.7% | 75,062 | 46,866 |
| 1 | 64 | 536,224 | 441,980 | -17.6% | 28,462 | 28,462 |
| 1 | 128 | 455,452 | 402,700 | -11.6% | 43,356 | 43,356 |
| 1 | 256 | 406,444 | 381,932 | -6.0% | 78,124 | 78,124 |
| 1 | 512 | 367,136 | 372,844 | +1.6% | 135,728 | 135,728 |
| 1 | 1,024 | 341,196 | 368,052 | +7.9% | 256,913 | 256,913 |
| 2 | the writer's | 412,668 | 393,616 | -4.6% | 82,980 | 62,672 |
| 2 | 64 | 583,348 | 466,088 | -20.1% | 28,492 | 28,492 |
| 2 | 128 | 488,500 | 418,220 | -14.4% | 43,416 | 43,416 |
| 2 | 256 | 431,196 | 392,488 | -9.0% | 78,244 | 78,244 |
| 2 | 512 | 385,932 | 370,008 | -4.1% | 135,458 | 135,458 |
| 2 | 1,024 | 352,996 | 363,732 | +3.0% | 256,868 | 256,868 |
| 4 | the writer's | 469,140 | 422,984 | -9.8% | 105,208 | 65,752 |
| 4 | 64 | 751,060 | 498,880 | -33.6% | 29,448 | 29,448 |
| 4 | 128 | 600,968 | 449,604 | -25.2% | 45,328 | 45,328 |
| 4 | 256 | 529,880 | 426,292 | -19.5% | 74,460 | 74,460 |
| 4 | 512 | 452,040 | 397,040 | -12.2% | 135,352 | 135,352 |
| 4 | 1,024 | 416,656 | 385,656 | -7.4% | 256,656 | 256,656 |

At one ring the state block is the same size under both variants, so the
file alone changes. DTX4 is smaller the smaller the ring: at 64 bytes by
a fifth at unit 2 and a third at unit 4. At 1,024 bytes DTX4 is larger
at units 1 and 2. On the writer's ring the files of the two variants
differ by less, and the state blocks by more: the writer chooses a ring of
half the bytes under DTX4 for five of the ten tunes at unit 2.

## The size of each tune

At unit 2 on the writer's ring:

| tune | DTX3 ring | DTX4 ring | DTX3 table | DTX4 table | DTX3 state block | DTX4 state block | DTX3 file | DTX4 file | change |
|---|---|---|---|---|---|---|---|---|---|
| Dopaminehufter | 544 | 272 | 16,448 | 22,830 | 17,288 | 9,400 | 79,788 | 86,172 | +8.0% |
| Eeyore | 544 | 544 | 91,672 | 83,422 | 17,288 | 17,288 | 94,748 | 86,500 | -8.7% |
| Imperium | 480 | 240 | 25,924 | 26,760 | 13,848 | 7,608 | 26,540 | 27,376 | +3.1% |
| Deeper - DDrums | 240 | 120 | 16,940 | 16,170 | 7,608 | 4,488 | 20,416 | 19,648 | -3.8% |
| En Route - The players | 120 | 120 | 26,540 | 19,724 | 4,488 | 4,488 | 127,356 | 120,540 | -5.4% |
| Low Signals | 120 | 120 | 19,080 | 15,798 | 4,488 | 4,488 | 19,516 | 16,236 | -16.8% |
| Jazz Type Thing | 240 | 240 | 26,040 | 19,576 | 7,032 | 7,032 | 26,456 | 19,992 | -24.4% |
| A New Sound | 120 | 60 | 8,536 | 8,818 | 4,320 | 2,820 | 10,156 | 10,440 | +2.8% |
| Hiscore | 240 | 120 | 6,376 | 5,212 | 4,280 | 2,720 | 6,400 | 5,236 | -18.2% |
| square-sync | 68 | 68 | 1,252 | 1,436 | 2,340 | 2,340 | 1,292 | 1,476 | +14.2% |

The four tunes whose DTX4 file is larger each have a DTX4 ring of half
the DTX3 ring, except square-sync, whose ring is the least the writer
reaches under both, and whose table is the shortest of the ten, 768
rows. The sources of En Route, 100,666 bytes of digidrums, are most of
its file under either variant.

## The play call over the ten tunes

The p99 of a tune is the cost that at most 1% of its frames exceed: of
its n frames sorted by cost, the one at rank 0.99 n rounded up. The mean
and the p99 below are the averages of the ten tunes' figures, and the
most is the costliest frame of any of the ten:

| unit | ring | DTX3 mean | DTX4 mean | change | DTX3 p99 | DTX4 p99 | change | DTX3 most | DTX4 most | change |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | the writer's | 2,207 | 2,204 | -0.1% | 4,482 | 4,013 | -10.5% | 8,998 | 8,658 | -3.8% |
| 2 | the writer's | 1,981 | 1,971 | -0.5% | 3,753 | 3,435 | -8.5% | 9,222 | 8,824 | -4.3% |
| 4 | the writer's | 1,870 | 1,901 | +1.7% | 3,292 | 3,356 | +1.9% | 8,874 | 8,910 | +0.4% |
| 2 | 64 | 2,130 | 2,081 | -2.3% | 4,018 | 3,702 | -7.9% | 9,222 | 8,824 | -4.3% |
| 2 | 128 | 2,036 | 1,990 | -2.3% | 3,886 | 3,464 | -10.9% | 9,176 | 8,808 | -4.0% |
| 2 | 256 | 1,969 | 1,934 | -1.8% | 3,707 | 3,358 | -9.4% | 9,206 | 8,808 | -4.3% |
| 2 | 512 | 1,936 | 1,905 | -1.6% | 3,636 | 3,287 | -9.6% | 9,206 | 8,808 | -4.3% |
| 2 | 1,024 | 1,902 | 1,878 | -1.3% | 3,483 | 3,162 | -9.2% | 9,168 | 8,770 | -4.3% |

At one ring a DTX4 play call costs 1.3% to 2.3% less on the mean than a
DTX3 one at unit 2, and its p99 7.9% to 10.9% less. On the writer's ring
the means are within 2% at every unit: the writer chooses smaller rings
under DTX4, and a smaller ring costs more a call under either variant,
2,081 cycles on the mean at 64 bytes against 1,878 at 1,024 for DTX4. At
unit 4 the p99 of DTX4 is 1.9% higher. square-sync weighs on the p99:
without it the change at unit 2 is -4.4% on the writer's ring and -4.0%
to -7.6% at one ring. The costliest frame at unit 2 is square-sync's
first under both variants.

## The play call of each tune

At unit 2 on the writer's ring. The advance is the part of the call in
DTX's advance, the reader's turn a row:

| tune | build | DTX3 mean | DTX4 mean | change | DTX3 p99 | DTX4 p99 | change | DTX3 most | DTX4 most | DTX3 advance | DTX4 advance |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Dopaminehufter | absolute | 2,025 | 2,049 | +1.2% | 3,770 | 3,652 | -3.1% | 4,560 | 4,420 | 941 | 965 |
| Eeyore | pc-relative | 2,061 | 2,045 | -0.8% | 3,698 | 3,432 | -7.2% | 4,980 | 4,902 | 830 | 814 |
| Imperium | pc-relative | 1,625 | 1,655 | +1.8% | 2,844 | 2,734 | -3.9% | 4,180 | 3,432 | 770 | 799 |
| Deeper - DDrums | pc-relative | 2,159 | 2,183 | +1.1% | 4,002 | 3,866 | -3.4% | 4,882 | 5,186 | 899 | 923 |
| En Route - The players | absolute | 2,042 | 2,003 | -1.9% | 3,752 | 3,550 | -5.4% | 4,876 | 4,510 | 941 | 902 |
| Low Signals | pc-relative | 2,254 | 2,204 | -2.2% | 4,150 | 3,892 | -6.2% | 4,954 | 4,764 | 970 | 920 |
| Jazz Type Thing | pc-relative | 1,616 | 1,587 | -1.8% | 3,132 | 2,844 | -9.2% | 3,692 | 3,546 | 815 | 787 |
| A New Sound | pc-relative | 1,848 | 1,884 | +1.9% | 3,304 | 3,330 | +0.8% | 4,444 | 4,484 | 876 | 911 |
| Hiscore | pc-relative | 1,172 | 1,192 | +1.7% | 2,564 | 2,544 | -0.8% | 2,954 | 2,860 | 544 | 564 |
| square-sync | pc-relative | 3,005 | 2,908 | -3.2% | 6,314 | 4,504 | -28.7% | 9,222 | 8,824 | 656 | 558 |

The five tunes whose DTX4 call costs more on the mean are the five on a
DTX4 ring of half the DTX3 ring, and Deeper's costliest frame rises with
it. Where the writer keeps one ring under both, DTX4's call costs less.
The p99 of DTX4 is lower for nine of the ten tunes, A New Sound the
exception, and at each of the five settings of one ring for all ten.
