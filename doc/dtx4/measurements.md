# Appendix - DTX4 measurements

[DTX4 guide](../dtx4.md) · [File sizes](#the-size-of-the-ten-tunes) ·
[Play calls](#the-play-call-over-the-ten-tunes) ·
[Copies and caps](#copies-and-a-cap) · [Multi files](#multi-files)

YMXR 0.28.2, DTX 0.13.2 and MAAT 0.1.3. Single-tune rings reached 1,024
bytes. Sets used up to 4,096.

## The tunes

YMXS exports from nine RhYMe `examples/songs` and `ym/square-sync`.
Squares drive SID voices, envelopes drive sync buzzers, samples trigger
digidrums and wavetables write volumes. Transformations select volume
lookups. `syncSteps` marks square sync.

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

RhYMe lacked an export command. The test used `RhymeSongFileReader.Load`
and `YmxsExporter.Export`, then 36 conversions per song.

    ymxs-to-ymxr -dtx3 -k2 -m256 < tune.ymxs > tune.ymxr

Combine `-dtx3` or `-dtx4`, `-k1`, `-k2` or `-k4`, and automatic rings or
`-m64`, `-m128`, `-m256`, `-m512`, `-m1024` (tools.md 4.2).

File bytes include header, sources and packed table. Automatic rings
minimise table plus state block (RAM at init) and reached 576 bytes.
Rounding to whole periods yielded 60 to 72 bytes for `-m64` and 504 to 528
for `-m512`.

Play calls only (tools.md 17). First 3,000 frames per tune, or 1,536 for
`square-sync` (768 rows). Ticks cost the same in both formats.

    DTX_WRITE=dtx-write python3 68k/test/emu/test_ymxr.py \
        -onlytunes -frames3000 -cycles tune.ymxr

All units used automatic rings. Only unit 2 also used fixed rings.
Dopaminehufter and En Route exceeded the default build's 32,767-byte reach
and needed `-abs` (`YMXR_PCREL=0`, BINARIES.md 1.5, switch 2).

A local `test_ymxr.py` copy reported per-frame costs for p99. Repeating
all sixteen settings reproduced means, peaks and advances.

## The size of the ten tunes

**Totals in bytes**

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

Equal rings use equal state memory. At 64 bytes DTX4 saves about a fifth
of file size at unit 2 and a third at unit 4.

![Figure 1: the ten tune files summed under DTX3 and DTX4, by ring, at units 1, 2 and 4](1-ten-tunes-by-ring.svg)

## The size of each tune

**Unit 2, automatic rings (bytes)**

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

En Route includes 100,666 bytes of digidrums in either format.

![Figure 2: the change in file bytes from DTX3 to DTX4 of each tune at unit 2 on the writer's ring](2-change-per-tune.svg)

## The play call over the ten tunes

For n sorted frame costs per tune, p99 is rank 0.99 n rounded up. At most
1% cost more. Average means and p99s separately. Peak is the highest
single cost.

**Cycles per call**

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

The first `square-sync` frame set both peaks. Excluding that tune changes
the unit 2 p99 difference to -4.4% with automatic rings and -4.0% to -7.6%
with equal rings.

![Figure 3: the mean and the p99 of the play call over the ten tunes under DTX3 and DTX4, by ring, at unit 2](3-play-call-by-ring.svg)

## The play call of each tune

Unit 2, automatic rings. Play includes DTX advance (one turn per row).

**Cycles per call**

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

Mean cost rose only on the five tunes whose DTX4 ring halved.

## Copies and a cap

`-copies` enables DTX3 copies (tools.md 4.3). `-capT` limits each DTX4
refill to T tokens (4.9). Cap 8 came within 52 bytes of uncapped sizes on
Low Signals, Eeyore, Dopaminehufter and `square-sync`.

All five variants exclude Eeyore (98,304 rows). With `-copies` each
conversion exceeded 20 minutes.

**Nine files combined by variant (bytes)**

| unit | ring | DTX3 | DTX3 -copies | DTX4 | DTX4 -cap4 | DTX4 -cap2 |
|---|---|---|---|---|---|---|
| 1 | the writer's | 314,180 | 309,972 | 294,392 | 300,980 | 336,128 |
| 1 | 64 | 411,100 | 378,952 | 328,724 | 348,568 | 404,764 |
| 1 | 128 | 352,092 | 329,396 | 300,556 | 313,824 | 358,164 |
| 1 | 256 | 310,156 | 297,444 | 283,264 | 291,980 | 325,240 |
| 1 | 512 | 281,800 | 276,036 | 278,128 | 284,340 | 310,388 |
| 1 | 1,024 | 258,500 | 256,388 | 272,740 | 276,208 | 293,944 |
| 2 | the writer's | 317,920 | 313,628 | 307,116 | 317,112 | 347,744 |
| 2 | 64 | 438,392 | 380,984 | 352,496 | 372,020 | 422,656 |
| 2 | 128 | 368,932 | 332,588 | 318,432 | 330,928 | 372,732 |
| 2 | 256 | 321,864 | 301,456 | 296,932 | 304,036 | 336,492 |
| 2 | 512 | 290,876 | 279,916 | 283,488 | 287,996 | 311,732 |
| 2 | 1,024 | 264,112 | 260,752 | 276,176 | 278,708 | 295,288 |
| 4 | the writer's | 334,244 | 325,200 | 326,560 | 333,172 | 358,044 |
| 4 | 64 | 538,108 | 407,264 | 373,632 | 387,936 | 429,044 |
| 4 | 128 | 432,080 | 357,556 | 338,360 | 347,116 | 382,812 |
| 4 | 256 | 371,916 | 328,036 | 318,564 | 324,360 | 351,168 |
| 4 | 512 | 316,348 | 298,168 | 300,352 | 303,540 | 324,468 |
| 4 | 1,024 | 289,404 | 282,680 | 290,112 | 292,216 | 309,440 |

Copies saved 0.8% to 24.3% on DTX3. DTX4 grew by 0.7% to 6.0% with cap 4
and 6.7% to 23.1% with cap 2.

Unit 2, nine tunes. Use the same averaging and peak rules as above.

**Mean play call (cycles)**

| ring | DTX3 | DTX3 -copies | DTX4 | DTX4 -cap4 | DTX4 -cap2 |
|---|---|---|---|---|---|
| the writer's | 1,972 | 2,008 | 1,963 | 1,955 | 1,907 |
| 64 | 2,128 | 2,132 | 2,075 | 2,043 | 1,978 |
| 128 | 2,029 | 2,034 | 1,979 | 1,965 | 1,925 |
| 256 | 1,956 | 1,968 | 1,920 | 1,910 | 1,885 |
| 512 | 1,922 | 1,933 | 1,889 | 1,882 | 1,862 |
| 1,024 | 1,885 | 1,898 | 1,860 | 1,855 | 1,842 |

**Mean p99 (cycles)**

| ring | DTX3 | DTX3 -copies | DTX4 | DTX4 -cap4 | DTX4 -cap2 |
|---|---|---|---|---|---|
| the writer's | 3,759 | 3,639 | 3,435 | 3,258 | 3,088 |
| 64 | 4,022 | 3,834 | 3,696 | 3,430 | 3,202 |
| 128 | 3,872 | 3,688 | 3,448 | 3,277 | 3,112 |
| 256 | 3,689 | 3,683 | 3,330 | 3,176 | 3,018 |
| 512 | 3,625 | 3,625 | 3,264 | 3,139 | 3,008 |
| 1,024 | 3,462 | 3,476 | 3,136 | 3,054 | 2,930 |

**Peak call (cycles)**

| ring | DTX3 | DTX3 -copies | DTX4 | DTX4 -cap4 | DTX4 -cap2 |
|---|---|---|---|---|---|
| the writer's | 9,222 | 9,302 | 8,824 | 8,486 | 8,198 |
| 64 | 9,222 | 9,302 | 8,824 | 8,486 | 8,198 |
| 128 | 9,176 | 9,256 | 8,808 | 8,470 | 8,182 |
| 256 | 9,206 | 9,206 | 8,808 | 8,470 | 8,182 |
| 512 | 9,206 | 9,206 | 8,808 | 8,470 | 8,182 |
| 1,024 | 9,168 | 9,168 | 8,770 | 8,432 | 8,144 |

With automatic rings, cap 2 cut mean, p99 and peak by 2.8%, 10.1% and
7.1%. Cap 4 cut them by 0.4%, 5.2% and 3.8%. At ring 64, cap 2 cut p99 by
13.4%.

DTX3 copies raised the mean by 0.2% to 1.9%. P99 fell by 3.2% to 4.7% on
automatic rings, 64 and 128, and changed by at most 0.4% from 256 up.
Every peak occurred on the first `square-sync` frame.

![Figure 4: the nine tune files summed and their p99 under five variants, by ring, at unit 2](4-copies-and-caps.svg)

## Multi files

`ymxs-to-ymxr` combined four YMXS inputs per file (BINARIES.md 0). Each
set shares one workspace sized for its largest state block. Automatic ring
selection covers the set (tools.md 4.7).

**Mixed at unit 2 (bytes)**

| Ring | DTX3 with copies | DTX4 | State block |
|---|---:|---:|---:|
| 2,048 | 35,224 | 42,268 | 35,112 |
| 256 | 55,516 | 50,792 | 8,388 |

Both `-m2048` and `-m4096` capped the rings at 1,290 bytes for Imperium
and 1,410 for Jazz Type Thing. Switching between these settings left the
*Effects* and *SID and buzzer* files unchanged.

For *Mixed*, `-m4096` increased the rings to 2,730 bytes for Hiscore and
2,312 for `square-sync`. Only the state block grew, from 35,112 to 36,650
bytes.

| multi | tunes |
|---|---|
| Effects | Dopaminehufter, Eeyore, Imperium, Deeper - DDrums |
| SID and buzzer | En Route - The players, Low Signals, Jazz Type Thing, A New Sound |
| Mixed | Hiscore, square-sync, Imperium, Jazz Type Thing |

Unit 2. At each ring size all variants of a set share the same state size.
*Effects* includes Eeyore, so the comparison omits `-copies` for that set.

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

![Figure 5: the bytes of each multi file under five variants, by ring, at unit 2](5-multi-files.svg)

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

Unit 2, extracted tunes. Each p99 is the mean of four tune p99s.

**Mean p99 by set and ring (cycles)**

| multi | ring | DTX3 | DTX3 -copies | DTX4 | DTX4 -cap4 | DTX4 -cap2 |
|---|---|---|---|---|---|---|
| Effects | the writer's | 3,536 | - | 3,312 | 3,254 | 3,184 |
| Effects | 64 | 3,981 | - | 3,796 | 3,574 | 3,383 |
| Effects | 256 | 3,668 | - | 3,438 | 3,320 | 3,224 |
| Effects | 1,024 | 3,541 | - | 3,272 | 3,233 | 3,159 |
| Effects | 2,048 | 3,547 | - | 3,278 | 3,236 | 3,164 |
| SID and buzzer | the writer's | 3,336 | 3,345 | 3,236 | 3,057 | 2,920 |
| SID and buzzer | 64 | 3,802 | 3,716 | 3,684 | 3,370 | 3,152 |
| SID and buzzer | 256 | 3,526 | 3,476 | 3,275 | 3,093 | 2,920 |
| SID and buzzer | 1,024 | 3,344 | 3,347 | 3,102 | 2,987 | 2,878 |
| SID and buzzer | 2,048 | 3,325 | 3,348 | 3,079 | 2,972 | 2,862 |
| Mixed | the writer's | 3,402 | 3,422 | 3,062 | 2,833 | 2,632 |
| Mixed | 64 | 3,942 | 3,566 | 3,382 | 3,074 | 2,797 |
| Mixed | 256 | 3,586 | 3,586 | 3,063 | 2,876 | 2,668 |
| Mixed | 1,024 | 3,251 | 3,256 | 2,844 | 2,748 | 2,537 |
| Mixed | 2,048 | 3,224 | 3,266 | 2,803 | 2,708 | 2,520 |

**Peak by set and ring (cycles)**

| multi | ring | DTX3 | DTX3 -copies | DTX4 | DTX4 -cap4 | DTX4 -cap2 |
|---|---|---|---|---|---|---|
| Effects | the writer's | 5,088 | - | 4,902 | 4,304 | 3,996 |
| Effects | 64 | 5,534 | - | 5,020 | 4,566 | 4,132 |
| Effects | 256 | 4,980 | - | 4,902 | 4,304 | 3,980 |
| Effects | 1,024 | 5,088 | - | 4,632 | 4,250 | 3,848 |
| Effects | 2,048 | 5,088 | - | 4,534 | 4,268 | 3,848 |
| SID and buzzer | the writer's | 5,352 | 4,824 | 4,600 | 4,196 | 3,982 |
| SID and buzzer | 64 | 5,272 | 5,250 | 4,972 | 4,530 | 4,178 |
| SID and buzzer | 256 | 5,114 | 4,684 | 4,718 | 4,364 | 4,022 |
| SID and buzzer | 1,024 | 5,352 | 4,824 | 4,600 | 4,142 | 3,950 |
| SID and buzzer | 2,048 | 5,060 | 4,824 | 4,492 | 4,196 | 3,896 |
| Mixed | the writer's | 9,206 | 9,206 | 8,808 | 8,470 | 8,182 |
| Mixed | 64 | 9,222 | 9,302 | 8,824 | 8,486 | 8,198 |
| Mixed | 256 | 9,206 | 9,206 | 8,808 | 8,470 | 8,182 |
| Mixed | 1,024 | 9,168 | 9,168 | 8,770 | 8,432 | 8,144 |
| Mixed | 2,048 | 9,168 | 9,168 | 8,770 | 8,432 | 8,144 |

![Figure 6: the p99 of each multi file's tunes under five variants, by ring, at unit 2](6-multi-play-call.svg)
