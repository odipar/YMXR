# Appendix - DTX6 measurements

[DTX6 guide](../dtx6.md) · [Method](#how-the-figures-were-made) ·
[Memory](#memory) · [A set of tunes](#a-set-of-tunes) ·
[Play calls](#the-play-call)

YMXR after 0.41.1 with DTX 0.18.0 and MAAT 0.4.0, on the same [ten
tunes](../dtx4/measurements.md#the-tunes) as DTX4 and DTX5. The [DTX5
measurements](../dtx5/measurements.md) are from 0.31.0 and differ
slightly from the DTX5 figures here.

## How the figures were made

Convert each tune under each variant, at units 1, 2 and 4.

    ymxs-to-ymxr -dtx6 -k2 < tune.ymxs > tune.ymxr

DTX3, DTX4 and DTX5 use automatic rings, and DTX5 also `-m256`, which
selects 252 to 272 bytes by the period. The state block is the
packing report's (tools.md 4.5).

Count the play call without ticks (tools.md 17), up to 3,000 frames per
tune and 1,536 on `square-sync`.

    DTX_WRITE=dtx-write python3 68k/test/emu/test_ymxr.py \
        -onlytunes -frames3000 -cycles tune.ymxr

Dopaminehufter and En Route needed `-abs`. A script around the rig read
the cost of each frame for p99. All 140 runs matched the specification.

The reader code is 2,000 bytes at unit 2, against 1,528 for DTX5. It is
outside the totals below, and a set has it once.

## Memory

Sums over the ten tunes, in bytes. Auto means the writer chose the ring.

<details>
<summary>Files and state blocks by unit</summary>

| Unit | Format | Ring | Files | State blocks | Sum | Sum against DTX5, auto |
|---|---|---|---:|---:|---:|---:|
| 1 | DTX3 | Auto | 399,304 | 75,062 | 474,366 | +19.4% |
| 1 | DTX4 | Auto | 396,408 | 46,866 | 443,274 | +11.6% |
| 1 | DTX5 | Auto | 359,476 | 37,858 | 397,334 |  |
| 1 | DTX5 | 256 | 348,028 | 80,428 | 428,456 | +7.8% |
| 1 | DTX6 | 256 | 344,152 | 79,476 | 423,628 | +6.6% |
| 2 | DTX3 | Auto | 412,504 | 82,980 | 495,484 | +17.0% |
| 2 | DTX4 | Auto | 393,420 | 62,672 | 456,092 | +7.7% |
| 2 | DTX5 | Auto | 384,172 | 39,160 | 423,332 |  |
| 2 | DTX5 | 256 | 368,840 | 80,220 | 449,060 | +6.1% |
| 2 | DTX6 | 256 | 357,192 | 79,304 | 436,496 | +3.1% |
| 4 | DTX3 | Auto | 468,920 | 105,208 | 574,128 | +24.1% |
| 4 | DTX4 | Auto | 422,772 | 65,752 | 488,524 | +5.6% |
| 4 | DTX5 | Auto | 422,072 | 40,560 | 462,632 |  |
| 4 | DTX5 | 256 | 406,188 | 76,376 | 482,564 | +4.3% |
| 4 | DTX6 | 256 | 398,760 | 79,176 | 477,936 | +3.3% |

</details>

The next table is at unit 2 with automatic rings. The number in a heading
is the DTX variant.

<details>
<summary>Rings, tables, state blocks and files of each tune</summary>

| Tune | Live columns | Ring 5 | Table 5 | Table 6 | State 5 | State 6 | File 5 | File 6 | Sum 6 against 5 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Dopaminehufter | 29 | 68 | 24,730 | 19,492 | 3,828 | 9,440 | 88,072 | 82,832 | +0.4% |
| Eeyore | 29 | 136 | 80,148 | 73,166 | 5,892 | 9,580 | 83,224 | 76,244 | -3.7% |
| Imperium | 26 | 120 | 25,782 | 22,288 | 4,788 | 8,516 | 26,400 | 22,904 | +0.7% |
| Deeper - DDrums | 26 | 120 | 14,710 | 12,592 | 4,720 | 8,468 | 18,188 | 16,068 | +7.1% |
| En Route - The players | 26 | 120 | 17,880 | 16,192 | 4,744 | 8,500 | 118,696 | 117,008 | +1.7% |
| Low Signals | 26 | 120 | 14,128 | 12,730 | 4,724 | 8,484 | 14,564 | 13,168 | +12.3% |
| Jazz Type Thing | 24 | 60 | 19,470 | 15,584 | 3,004 | 7,920 | 19,888 | 16,000 | +4.5% |
| A New Sound | 25 | 60 | 8,176 | 6,870 | 3,004 | 8,092 | 9,796 | 8,492 | +29.6% |
| Hiscore | 13 | 60 | 4,018 | 3,458 | 2,112 | 4,852 | 4,044 | 3,484 | +35.4% |
| square-sync | 15 | 68 | 1,260 | 950 | 2,344 | 5,452 | 1,300 | 992 | +76.8% |

</details>

On Eeyore, the longest tune, DTX6 needs less than DTX5. The rings are
most of a state block, 256 bytes a live column, so a short tune has the
largest increase.

## A set of tunes

`ymxr-multi` packed the ten tunes as one set at unit 2, with one state
block for all of them.

| Format | Rings | Tables (bytes) | State block (bytes) | Sum (bytes) |
|---|---|---:|---:|---:|
| DTX3 | 544 to 1,920 | 177,878 | 33,064 | 210,942 |
| DTX4 | 480 to 960 | 195,636 | 17,288 | 212,924 |
| DTX5 | 480 to 960 | 179,482 | 17,692 | 197,174 |
| DTX5, `-m256` | 270 to 272 | 194,970 | 9,828 | 204,798 |
| DTX6 | 256 | 183,322 | 9,580 | 192,902 |

## The play call

Mean and p99 are averages of the ten tunes' figures, and the peak is the
costliest frame of all ten. The first frame of `square-sync` set every
peak. Its row sets every register and starts an effect that syncs at
once (performance.md, A sync at a start). Without that tune the peak at
unit 2 with automatic rings was 5,282 cycles under DTX5, and under DTX6
it was 4,194.

<details>
<summary>Mean, p99 and peak by unit</summary>

| Unit | Format | Ring | Mean | P99 | Peak |
|---|---|---|---:|---:|---:|
| 1 | DTX5 | Auto | 2,263 | 4,208 | 8,722 |
| 1 | DTX5 | 256 | 2,152 | 3,822 | 8,706 |
| 1 | DTX6 | 256 | 1,928 | 3,436 | 8,680 |
| 2 | DTX3 | Auto | 1,982 | 3,766 | 9,286 |
| 2 | DTX4 | Auto | 1,973 | 3,420 | 8,888 |
| 2 | DTX5 | Auto | 2,036 | 3,597 | 8,888 |
| 2 | DTX5 | 256 | 1,940 | 3,361 | 8,872 |
| 2 | DTX6 | 256 | 1,773 | 3,046 | 8,452 |
| 2 | DTX6, `-period2` | 256 | 1,695 | 3,587 | 9,168 |
| 4 | DTX5 | Auto | 1,962 | 3,479 | 8,974 |
| 4 | DTX5 | 256 | 1,877 | 3,311 | 8,958 |
| 4 | DTX6 | 256 | 1,728 | 2,953 | 8,252 |

</details>

![Figure 1. DTX6 has the lowest mean play cost on every tune.](1-mean-play-per-tune.svg)

At rings of about 256 bytes in both formats DTX6 was 8.6% below DTX5 on
average. The decoder is thus about two thirds of the 12.9%, and the
larger ring the rest.

<details>
<summary>Mean, p99 and peak of each tune at unit 2</summary>

| Tune | Build | Mean 3 | Mean 5 | Mean 6 | 6 against 5 | P99 5 | P99 6 | Peak 3 | Peak 5 | Peak 6 |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Dopaminehufter | absolute | 2,028 | 2,277 | 1,757 | -22.9% | 4,120 | 3,506 | 4,584 | 4,774 | 4,194 |
| Eeyore | pc-relative | 2,065 | 2,096 | 1,829 | -12.7% | 3,726 | 3,436 | 4,992 | 4,952 | 3,986 |
| Imperium | pc-relative | 1,627 | 1,723 | 1,527 | -11.4% | 2,912 | 2,466 | 4,180 | 3,758 | 3,284 |
| Deeper - DDrums | pc-relative | 2,165 | 2,196 | 1,960 | -10.8% | 3,906 | 3,572 | 4,924 | 5,282 | 3,946 |
| En Route - The players | absolute | 2,047 | 2,016 | 1,803 | -10.6% | 3,582 | 3,120 | 4,888 | 4,564 | 3,808 |
| Low Signals | pc-relative | 2,258 | 2,218 | 1,992 | -10.2% | 3,974 | 3,592 | 4,996 | 5,196 | 4,094 |
| Jazz Type Thing | pc-relative | 1,617 | 1,788 | 1,436 | -19.7% | 3,374 | 2,342 | 3,692 | 3,964 | 2,854 |
| A New Sound | pc-relative | 1,851 | 1,895 | 1,621 | -14.5% | 3,378 | 2,532 | 4,468 | 4,550 | 3,220 |
| Hiscore | pc-relative | 1,173 | 1,252 | 1,078 | -13.8% | 2,782 | 1,958 | 2,954 | 3,498 | 2,312 |
| square-sync | pc-relative | 2,992 | 2,897 | 2,732 | -5.7% | 4,216 | 3,936 | 9,286 | 8,888 | 8,452 |

</details>
