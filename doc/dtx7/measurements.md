# Appendix - DTX7 measurements

[DTX7 guide](../dtx7.md) · [Method](#how-the-figures-were-made) ·
[Memory](#memory) · [A set of tunes](#a-set-of-tunes) ·
[Play calls](#the-play-call) ·
[The longest call since 0.47.0](#the-longest-call-since-0470) ·
[One tune with its player](#one-tune-with-its-player) ·
[A limit on nested calls](#a-limit-on-nested-calls) ·
[Packing time](#packing-time)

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
The player has a [shorter play
call](../history/opportunities.md#in-the-player) since then, for every
DTX variant.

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
peak. Its row sets every register and starts an effect that syncs at
once (performance.md, A sync at a start). The last column is the peak of
the other nine tunes.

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

## The longest call since 0.47.0

Since 0.47.0 the tools calculate the cycles of each row, and DTX packs
the table for them (tools.md 4.9). The table has the longest play call
of the same frames as above, with the player of 0.47.0. The files are
from the tools of the two releases, and those in DTX6 are the same in
both. Dopaminehufter and En Route needed `-abs` again.

| Tune | DTX6 k2 | DTX7 k1, 0.46.0 | DTX7 k1, 0.47.0 | DTX7 k2, 0.46.0 | DTX7 k2, 0.47.0 |
|---|---:|---:|---:|---:|---:|
| Dopaminehufter | 4,194 | 3,962 | 3,294 | 3,780 | 3,024 |
| Eeyore | 4,060 | 3,790 | 3,486 | 3,490 | 3,206 |
| Imperium | 2,858 | 2,836 | 2,540 | 2,604 | 2,398 |
| Deeper - DDrums | 3,784 | 4,088 | 3,152 | 3,310 | 3,042 |
| En Route - The players | 3,648 | 3,452 | 2,804 | 3,282 | 2,742 |
| Low Signals | 3,696 | 3,916 | 2,994 | 3,542 | 2,830 |
| Jazz Type Thing | 2,764 | 3,156 | 2,678 | 2,832 | 2,358 |
| A New Sound | 3,124 | 3,702 | 2,794 | 2,822 | 2,200 |
| Hiscore | 2,216 | 3,066 | 2,454 | 2,530 | 2,216 |
| square-sync | 8,108 | 8,518 | 6,992 | 7,078 | 6,992 |
| Mean of the ten | 3,845 | 4,049 | 3,319 | 3,527 | 3,101 |

The longest call of a tune was 18% shorter on average at unit 1, and 13%
at unit 2. For this the ten files had 0.4% and 0.3% more bytes together,
and none more than 0.9%. The mean call of each tune was the same within
two cycles.

## One tune with its player

An SNDH file or a program of one tune can have a smaller state block
than a set or a host player. If its rings have 128 bytes or less, the
reader can have two of them in a page of 256 bytes ([command
guide](../tools.md), 4.9). The table is for the ten tunes at unit 1.

| Rings in a page | Files (bytes) | State blocks (bytes) | Sum (bytes) | SNDH files (bytes) | Mean play (cycles) | P99 (cycles) | Peak play (cycles) | Peak without `square-sync` |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| One | 342,444 | 64,240 | 406,684 | 531,864 | 1,407 | 2,853 | 8,576 | 4,068 |
| Two, up to 128 bytes | 345,196 | 47,680 | 392,876 | 518,416 | 1,419 | 2,925 | 8,640 | 3,950 |
| Two, all of 96 bytes | 349,072 | 38,052 | 387,124 | 512,904 | 1,473 | 3,018 | 8,640 | 4,258 |

**Which tunes have two with `-pairs`?** Six of the ten. For the other
four the packer keeps a longer ring, which needs more bytes and fewer
cycles. In its price a byte of the table counts as 160 cycles of a whole
pass of the tune, and a byte of the state block as 320 (command guide,
4.2).

**What needs the fewest bytes?** A ring of 64 or 96 bytes. In every tune
one of the two needed fewer than a ring of 128, and in four of them
fewer than the longer ring that the packer chose. With `-pairs -m96` the
sum was 4.8% smaller than with one ring in a page, and the mean play
call 4.7% longer. Hiscore, for example, needed 12.5% fewer bytes than
with `-pairs` alone, and 13.8% more cycles.

**And against DTX5?** At unit 1 the ten tunes needed 396,606 bytes with
the same tools and automatic rings, more than DTX7 with `-pairs`. These
sums are without the reader code: 1,536 bytes in DTX5 at unit 1, and
2,376 here, or 2,436 with two rings in a page. With it, DTX5 needs
411,966 bytes and DTX7 416,996, or 411,484 with `-pairs -m96`. Since DTX
0.19.8 the reader of one tune can be smaller, 1,856 or 1,908 bytes
([command guide](../tools.md), 4.9).

In the headings below, 1 is one ring in a page, 2 is `-pairs`, and 96 is
`-pairs -m96`.

<details>
<summary>Rings, tables, state blocks and files of each tune</summary>

| Tune, memory in bytes | Live columns | Ring 1 | Ring 2 | Table 1 | Table 2 | State 1 | State 2 | File 1 | File 2 | Sum 2 against 1 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Dopaminehufter | 29 | 160 | 160 | 16,973 | 16,973 | 7,598 | 7,598 | 80,316 | 80,316 | 0.0% |
| Eeyore | 29 | 96 | 96 | 71,247 | 71,346 | 7,534 | 4,942 | 74,324 | 74,424 | -3.0% |
| Imperium | 26 | 192 | 192 | 19,809 | 19,809 | 6,862 | 6,862 | 20,428 | 20,428 | 0.0% |
| Deeper - DDrums | 25 | 192 | 96 | 11,396 | 12,488 | 6,606 | 3,878 | 14,872 | 15,964 | -7.6% |
| En Route - The players | 26 | 192 | 96 | 14,933 | 15,260 | 6,862 | 4,234 | 115,752 | 116,076 | -1.9% |
| Low Signals | 26 | 192 | 96 | 11,537 | 12,036 | 6,862 | 4,022 | 11,976 | 12,472 | -12.4% |
| Jazz Type Thing | 23 | 256 | 256 | 13,488 | 13,488 | 7,238 | 7,238 | 13,904 | 13,904 | 0.0% |
| A New Sound | 25 | 256 | 64 | 5,387 | 6,055 | 7,642 | 3,470 | 7,008 | 7,676 | -23.9% |
| Hiscore | 13 | 160 | 160 | 3,095 | 3,095 | 3,502 | 3,502 | 3,120 | 3,120 | 0.0% |
| square-sync | 13 | 192 | 64 | 704 | 775 | 3,534 | 1,934 | 744 | 816 | -35.7% |

</details>

<details>
<summary>Mean, p99 and peak of each tune</summary>

| Tune, play call in cycles | Mean 1 | Mean 2 | 2 against 1 | P99 1 | P99 2 | Peak 1 | Peak 2 |
|---|---:|---:|---:|---:|---:|---:|---:|
| Dopaminehufter | 1,506 | 1,506 | 0.0% | 3,010 | 3,010 | 3,766 | 3,766 |
| Eeyore | 1,419 | 1,422 | +0.2% | 2,818 | 2,816 | 3,442 | 3,458 |
| Imperium | 1,116 | 1,116 | 0.0% | 2,306 | 2,306 | 2,832 | 2,832 |
| Deeper - DDrums | 1,516 | 1,562 | +3.0% | 3,206 | 3,388 | 4,068 | 3,950 |
| En Route - The players | 1,423 | 1,413 | -0.7% | 2,926 | 2,914 | 3,432 | 3,800 |
| Low Signals | 1,527 | 1,536 | +0.6% | 3,130 | 3,140 | 3,912 | 3,878 |
| Jazz Type Thing | 980 | 980 | 0.0% | 2,312 | 2,312 | 3,156 | 3,156 |
| A New Sound | 1,266 | 1,323 | +4.5% | 2,652 | 2,814 | 3,484 | 3,860 |
| Hiscore | 795 | 795 | 0.0% | 2,054 | 2,054 | 3,066 | 3,066 |
| square-sync | 2,519 | 2,539 | +0.8% | 4,114 | 4,492 | 8,576 | 8,640 |

</details>

<details>
<summary>The same with a ring of 96 bytes in every tune</summary>

| Tune, with 96 bytes | Table 96 | State 96 | File 96 | Sum 96 against 1 | Mean 96 | 96 against 1 | P99 96 | Peak 96 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Dopaminehufter | 17,637 | 4,702 | 80,980 | -2.5% | 1,731 | +14.9% | 3,450 | 4,258 |
| Eeyore | 71,346 | 4,942 | 74,424 | -3.0% | 1,422 | +0.2% | 2,816 | 3,458 |
| Imperium | 20,751 | 4,234 | 21,368 | -6.2% | 1,160 | +3.9% | 2,384 | 2,716 |
| Deeper - DDrums | 12,488 | 3,878 | 15,964 | -7.6% | 1,562 | +3.0% | 3,388 | 3,950 |
| En Route - The players | 15,260 | 4,234 | 116,076 | -1.9% | 1,413 | -0.7% | 2,914 | 3,800 |
| Low Signals | 12,036 | 4,022 | 12,472 | -12.4% | 1,536 | +0.6% | 3,140 | 3,878 |
| Jazz Type Thing | 15,292 | 3,958 | 15,708 | -7.0% | 1,119 | +14.2% | 2,586 | 3,336 |
| A New Sound | 6,100 | 3,678 | 7,720 | -22.2% | 1,332 | +5.2% | 2,798 | 3,824 |
| Hiscore | 3,513 | 2,254 | 3,540 | -12.5% | 905 | +13.8% | 2,224 | 3,090 |
| square-sync | 779 | 2,150 | 820 | -30.6% | 2,545 | +1.0% | 4,484 | 8,640 |

</details>

**What does the reader itself cost?** On the same file a play call was
2.6 to 5.8 cycles longer with two rings in a page than with one, on
average over 1,500 frames, in ten files. The state block of such a file
was 23% to 47% smaller, and the code of the reader is 60 bytes larger.

**How were these figures made?** Like those above, but with newer tools
and DTX 0.19.4, the first with two rings in a page:

    ymxs-to-ymxr -dtx7 -k1 -separate -pairs < tune.ymxs > tune.ymxr
    ymxr-sndh < tune.ymxr > tune.sndh

`-separate` is for Dopaminehufter, of which the tool now writes one
source for a sample at several volumes. The figures for one ring in a
page are from the last tools and player without two, and without
`-pairs`. They differ from those above for two reasons. The [play
call](../history/opportunities.md#in-the-player) is shorter since then,
and registers that are never heard stay unset, so Deeper - DDrums, Jazz
Type Thing and `square-sync` have one or two live columns fewer.

## A limit on nested calls

A packed column can call parts of itself, and `-dD` limits the calls
that are open at once ([command guide](../tools.md), 4.9). The table is
for the same ten tunes with `-dtx7 -k1 -separate -pairs`.

| Calls open at once | Files (bytes) | State blocks (bytes) | Sum (bytes) | Sum against the default |
|---|---:|---:|---:|---:|
| At most 1 | 366,156 | 44,900 | 411,056 | +4.6% |
| At most 2 | 349,832 | 45,940 | 395,772 | +0.7% |
| At most 3 | 345,836 | 46,988 | 392,824 | 0.0% |
| At most 6, the default | 345,196 | 47,680 | 392,876 | |

The mean play call was 1,419 cycles in all four, and each tune had the
same ring. In five of the ten tunes every stack is behind a ring, and
the state block keeps its size. At most 5 calls were open at once, and
`-d12` wrote the same files as the default.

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
