# Appendix - DTX7 measurements

[DTX7 guide](../dtx7.md) · [Method](#how-the-figures-were-made) ·
[Memory](#memory) · [A set of tunes](#a-set-of-tunes) ·
[Play calls](#the-play-call) · [Packing time](#packing-time)

YMXR after 0.43.0 with DTX 0.19.0 and MAAT 0.5.0, on the same [ten
tunes](../dtx4/measurements.md#the-tunes) as DTX4 to DTX6. The figures
of DTX3 and DTX6 are the same as in the [DTX6
measurements](../dtx6/measurements.md). DTX 0.19.2 with MAAT 0.5.2
writes the same files, and the packing time is of these two. The state
blocks and the reader code of DTX7 are those of DTX 0.19.3. It also
writes the same files, and a play call of the ten tunes needs the same
cycles.

## How the figures were made

Convert each tune in DTX3 at unit 2, and in DTX6 and DTX7 at units 1 and
2.

    ymxs-to-ymxr -dtx7 -k1 < tune.ymxs > tune.ymxr

DTX3 and DTX7 use automatic rings (tools.md 4.2). The state block is the
packing report's (tools.md 4.5).

Count the play call without ticks (tools.md 17), up to 3,000 frames per
tune and 1,536 on `square-sync`.

    DTX_WRITE=dtx-write python3 68k/test/emu/test_ymxr.py \
        -onlytunes -frames3000 -cycles tune.ymxr

Dopaminehufter and En Route needed `-abs`. A script around the rig read
the cost of each frame for p99. All 50 runs matched the specification.
The player has a [shorter play call](../opportunities.md#in-the-player)
since then, for every DTX variant.

The reader code is outside the totals below, and a set has it once. Its
size in bytes:

| Format | Unit 1 | Unit 2 |
|---|---:|---:|
| DTX3 | 1,448 | 1,460 |
| DTX6 | 2,268 | 2,000 |
| DTX7 | 2,376 | 1,860 |

## Memory

Sums over the ten tunes, in bytes.

<details>
<summary>Files and state blocks by unit</summary>

| Unit | Format | Rings | Files | State blocks | Sum | Sum against DTX6 at unit 2 |
|---|---|---|---:|---:|---:|---:|
| 1 | DTX6 | 256 | 344,152 | 79,476 | 423,628 | -2.9% |
| 1 | DTX7 | 96 to 256 | 342,504 | 65,314 | 407,818 | -6.6% |
| 2 | DTX3 | 68 to 544 | 412,504 | 82,980 | 495,484 | +13.5% |
| 2 | DTX6 | 256 | 357,192 | 79,304 | 436,496 |  |
| 2 | DTX7 | 160 to 256 | 356,596 | 67,670 | 424,266 | -2.8% |

</details>

The next table compares DTX6 at unit 2 and DTX7 at unit 1, the defaults.
The number in a heading is the DTX variant.

<details>
<summary>Rings, tables, state blocks and files of each tune</summary>

| Tune | Live columns | Ring 7 | Table 6 | Table 7 | State 6 | State 7 | File 6 | File 7 | Sum 7 against 6 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Dopaminehufter | 29 | 160 | 19,492 | 16,973 | 9,440 | 7,598 | 82,832 | 80,316 | -4.7% |
| Eeyore | 29 | 96 | 73,166 | 71,247 | 9,580 | 7,534 | 76,244 | 74,324 | -4.6% |
| Imperium | 26 | 192 | 22,288 | 19,809 | 8,516 | 6,862 | 22,904 | 20,428 | -13.1% |
| Deeper - DDrums | 26 | 192 | 12,592 | 11,412 | 8,468 | 6,862 | 16,068 | 14,888 | -11.4% |
| En Route - The players | 26 | 192 | 16,192 | 14,933 | 8,500 | 6,862 | 117,008 | 115,752 | -2.3% |
| Low Signals | 26 | 192 | 12,730 | 11,537 | 8,484 | 6,862 | 13,168 | 11,976 | -13.0% |
| Jazz Type Thing | 24 | 256 | 15,584 | 13,502 | 7,920 | 7,544 | 16,000 | 13,920 | -10.3% |
| A New Sound | 25 | 256 | 6,870 | 5,387 | 8,092 | 7,642 | 8,492 | 7,008 | -11.7% |
| Hiscore | 13 | 160 | 3,458 | 3,095 | 4,852 | 3,502 | 3,484 | 3,120 | -20.6% |
| square-sync | 15 | 192 | 950 | 732 | 5,452 | 4,046 | 992 | 772 | -25.2% |

</details>

The next table has only DTX7, at units 1 and 2 (k1 and k2).

<details>
<summary>Rings, tables, state blocks and files in DTX7 by unit</summary>

| Tune | Ring k1 | Ring k2 | Table k1 | Table k2 | State k1 | State k2 | File k1 | File k2 | Sum k2 against k1 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Dopaminehufter | 160 | 160 | 16,973 | 19,288 | 7,598 | 7,598 | 80,316 | 82,628 | +2.6% |
| Eeyore | 96 | 192 | 71,247 | 76,464 | 7,534 | 9,490 | 74,324 | 79,540 | +8.8% |
| Imperium | 192 | 192 | 19,809 | 21,546 | 6,862 | 6,862 | 20,428 | 22,164 | +6.4% |
| Deeper - DDrums | 192 | 192 | 11,412 | 12,204 | 6,862 | 6,862 | 14,888 | 15,680 | +3.6% |
| En Route - The players | 192 | 192 | 14,933 | 16,052 | 6,862 | 6,862 | 115,752 | 116,868 | +0.9% |
| Low Signals | 192 | 192 | 11,537 | 12,218 | 6,862 | 6,862 | 11,976 | 12,656 | +3.6% |
| Jazz Type Thing | 256 | 256 | 13,502 | 14,876 | 7,544 | 7,944 | 13,920 | 15,292 | +8.3% |
| A New Sound | 256 | 256 | 5,387 | 5,908 | 7,642 | 7,642 | 7,008 | 7,528 | +3.5% |
| Hiscore | 160 | 160 | 3,095 | 3,310 | 3,502 | 3,502 | 3,120 | 3,336 | +3.3% |
| square-sync | 192 | 192 | 732 | 864 | 4,046 | 4,046 | 772 | 904 | +2.7% |

</details>

**Why does Eeyore need a larger state block at unit 2?** With at most 32
live columns, the reader's data for a column is 30 bytes and 8 for each
level of D. It is behind a ring where it fits (DTX, abi.md 3). Eeyore
has a D of 5, so 70 bytes. They fit behind a ring of 96 bytes at unit 1,
but not behind one of 192 at unit 2, which leaves 64. The rings of Jazz
Type Thing and A New Sound fill all 256 bytes.

## A set of tunes

`ymxr-multi` packed the ten tunes as one set, with one state block for
all of them.

| Format | Unit | Rings | Tables (bytes) | State block (bytes) | Sum (bytes) |
|---|---:|---|---:|---:|---:|
| DTX3 | 2 | 544 to 1,920 | 177,878 | 33,064 | 210,942 |
| DTX6 | 2 | 256 | 183,322 | 9,580 | 192,902 |
| DTX7 | 1 | 96 to 256 | 168,627 | 7,642 | 176,269 |
| DTX7 | 2 | 160 to 256 | 182,730 | 9,490 | 192,220 |

## The play call

Mean and p99 are averages of the ten tunes' figures, and the peak is the
costliest frame of all ten. The first frame of `square-sync` set every
peak. The last column is the peak of the other nine tunes.

<details>
<summary>Mean, p99 and peak by unit</summary>

| Unit | Format | Mean | P99 | Peak | Peak without `square-sync` |
|---|---|---:|---:|---:|---:|
| 1 | DTX6 | 1,928 | 3,436 | 8,680 | 5,208 |
| 1 | DTX7 | 1,488 | 2,962 | 8,862 | 4,106 |
| 2 | DTX3 | 1,982 | 3,766 | 9,286 | 4,996 |
| 2 | DTX6 | 1,773 | 3,046 | 8,452 | 4,194 |
| 2 | DTX7 | 1,444 | 2,695 | 7,422 | 3,834 |

</details>

![Figure 1. DTX7 has the lowest mean play cost on every tune.](1-mean-play-per-tune.svg)

<details>
<summary>Mean, p99 and peak of each tune at the default unit</summary>

| Tune | Build | Mean 3 | Mean 6 | Mean 7 | 7 against 6 | P99 3 | P99 6 | P99 7 | Peak 3 | Peak 6 | Peak 7 |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Dopaminehufter | absolute | 2,028 | 1,757 | 1,554 | -11.5% | 3,788 | 3,506 | 3,080 | 4,584 | 4,194 | 3,770 |
| Eeyore | pc-relative | 2,065 | 1,829 | 1,502 | -17.8% | 3,708 | 3,436 | 2,960 | 4,992 | 3,986 | 3,702 |
| Imperium | pc-relative | 1,627 | 1,527 | 1,155 | -24.3% | 2,844 | 2,466 | 2,362 | 4,180 | 3,284 | 3,112 |
| Deeper - DDrums | pc-relative | 2,165 | 1,960 | 1,642 | -16.2% | 4,026 | 3,572 | 3,334 | 4,924 | 3,946 | 3,756 |
| En Route - The players | absolute | 2,047 | 1,803 | 1,493 | -17.2% | 3,798 | 3,120 | 3,086 | 4,888 | 3,808 | 3,634 |
| Low Signals | pc-relative | 2,258 | 1,992 | 1,688 | -15.2% | 4,182 | 3,592 | 3,352 | 4,996 | 4,094 | 4,106 |
| Jazz Type Thing | pc-relative | 1,617 | 1,436 | 1,075 | -25.1% | 3,132 | 2,342 | 2,414 | 3,692 | 2,854 | 3,248 |
| A New Sound | pc-relative | 1,851 | 1,621 | 1,311 | -19.1% | 3,306 | 2,532 | 2,718 | 4,468 | 3,220 | 3,482 |
| Hiscore | pc-relative | 1,173 | 1,078 | 879 | -18.5% | 2,564 | 1,958 | 2,142 | 2,954 | 2,312 | 3,128 |
| square-sync | pc-relative | 2,992 | 2,732 | 2,577 | -5.7% | 6,314 | 3,936 | 4,172 | 9,286 | 8,452 | 8,862 |

</details>

<details>
<summary>Mean, p99 and peak of each tune in DTX7, k1 and k2</summary>

| Tune | Mean k1 | Mean k2 | k2 against k1 | P99 k1 | P99 k2 | Peak k1 | Peak k2 |
|---|---:|---:|---:|---:|---:|---:|---:|
| Dopaminehufter | 1,554 | 1,491 | -4.1% | 3,080 | 2,920 | 3,770 | 3,638 |
| Eeyore | 1,502 | 1,485 | -1.2% | 2,960 | 2,768 | 3,702 | 3,290 |
| Imperium | 1,155 | 1,123 | -2.8% | 2,362 | 2,192 | 3,112 | 3,030 |
| Deeper - DDrums | 1,642 | 1,589 | -3.2% | 3,334 | 3,168 | 3,756 | 3,646 |
| En Route - The players | 1,493 | 1,438 | -3.7% | 3,086 | 2,892 | 3,634 | 3,462 |
| Low Signals | 1,688 | 1,632 | -3.3% | 3,352 | 3,190 | 4,106 | 3,834 |
| Jazz Type Thing | 1,075 | 1,039 | -3.3% | 2,414 | 2,152 | 3,248 | 2,924 |
| A New Sound | 1,311 | 1,256 | -4.2% | 2,718 | 2,348 | 3,482 | 2,830 |
| Hiscore | 879 | 848 | -3.5% | 2,142 | 1,862 | 3,128 | 2,592 |
| square-sync | 2,577 | 2,540 | -1.4% | 4,172 | 3,454 | 8,862 | 7,422 |

</details>

**Where does the saving come from?** From the DTX advance, the part of
the call that reads the next row. In DTX7 at unit 1 its mean is 329
cycles, and in DTX6 at unit 2 614. The rest of the call costs the same
in every format.

<details>
<summary>Mean cycles of the advance and of the rest of the call</summary>

| Tune | DTX3 | DTX6 | DTX7 k1 | DTX7 k2 | Rest of the call |
|---|---:|---:|---:|---:|---:|
| Dopaminehufter | 941 | 670 | 467 | 404 | 1,087 |
| Eeyore | 831 | 594 | 268 | 250 | 1,235 |
| Imperium | 770 | 671 | 299 | 266 | 857 |
| Deeper - DDrums | 899 | 695 | 377 | 324 | 1,265 |
| En Route - The players | 941 | 697 | 386 | 332 | 1,106 |
| Low Signals | 971 | 704 | 401 | 344 | 1,287 |
| Jazz Type Thing | 816 | 635 | 273 | 238 | 801 |
| A New Sound | 876 | 646 | 337 | 282 | 975 |
| Hiscore | 544 | 450 | 251 | 220 | 628 |
| square-sync | 642 | 382 | 227 | 190 | 2,350 |
| Mean of the ten | 823 | 614 | 329 | 285 | 1,159 |

</details>

**What about tunes with few live columns?** Hiscore has 13 and
`square-sync` 15. At unit 1 their peaks were higher than with DTX6,
3,128 cycles against 2,312 and 8,862 against 8,452. At unit 2 they were
2,592 and 7,422. For so few columns DTX can also write refills of 16
bytes, which are shorter, but in a tune they are always 32 bytes
(SPEC.md 3.3.3).

**And with more than 32?** The ten tunes have at most 29 live columns.
The next table is for a test tune with 41 columns, 34 of them live, over
800 frames. It has mappings, cuts and sync lengths, so the test needed
`-map`. The period stays 32 rows in DTX7, and is 64 in DTX6 above 32
columns.

| Format | Unit | File (bytes) | State block (bytes) | Mean play (cycles) | Peak play (cycles) | Mean advance (cycles) | Peak advance (cycles) |
|---|---:|---:|---:|---:|---:|---:|---:|
| DTX6 | 2 | 18,960 | 10,856 | 3,038 | 6,354 | 757 | 2,348 |
| DTX7 | 1 | 18,360 | 8,878 | 2,797 | 6,208 | 516 | 2,390 |
| DTX7 | 2 | 18,940 | 8,878 | 2,733 | 5,778 | 452 | 2,206 |

## Packing time

Processor time of the conversion of Dopaminehufter, 9,954 rows, on two
processors. Each figure is the median of three runs. All runs followed
each other, on a computer that also did other work.

| Format | Unit | Processor time (seconds) |
|---|---:|---:|
| DTX3 | 2 | 2.0 |
| DTX6 | 1 | 9.0 |
| DTX6 | 2 | 4.5 |
| DTX7 | 1 | 5.0 |
| DTX7 | 2 | 2.1 |

Eeyore has 98,304 rows, the most of the ten tunes. On ten processors DTX6
needed 103 seconds at unit 2, the median of three runs, and DTX7 77 at
unit 1, in one run.
