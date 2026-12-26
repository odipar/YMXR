# Packing and playback experiments

These experiments decided how a tune is packed and played. They are of
older versions of the format and the player, so use them for the reasons
and not for current figures. Those are in [playback
costs](performance.md), [DTX4](dtx4.md), [DTX5](dtx5.md),
[DTX6](dtx6.md) and [DTX7](dtx7.md).

**Does a smaller file save RAM?** Not always, because the decoder also
needs memory. A smaller ring lowers that, but makes each tune larger.
All tunes of a set share one decoder, so the ring saves memory once, and
the tunes cost memory each time.

**What does a shorter packing unit cost?** Time. On four tunes the mean
play call was about a fifth longer at unit 1 than at unit 2. The longest
call of one tune doubled.

**Does padding change playback?** A little. One more frame makes a short
loop longer, by up to a seventh in the corpus, which was not heard in
Hatari. Where a loop has fewer than 64 rows, the writer therefore
repeats the loop until its length fits, and its timing stays the same
(SPEC.md 6, rule 6).

## Appendix - experiments by topic

<details>
<summary>Corpus, DTX2 sizes, copies and shared workspace</summary>

## Everything fits

All 544 dumps of YMX 0.8.3 could be converted. The rig checked 200
frames of each, unless a section says otherwise. Since 0.4.13
`capture.ym`, a YM3 dump, is one of them. `YM_CORPUS` does not include
four subdirectories whose names look like dumps.

- Reports from `ym/convert.py` include `corpus`, `envelope` and `frame`.
- DTX 0.4.0 `dtx-write` (`go/cmd/dtx-write`) packed text columns as DTX2.
  All `.ymx` and DTX2 baselines used 960-byte rings.
- Version 9 uses thirty columns, one per sound register plus effect
  columns (SPEC.md 3.3.5). All mappings were identity. Unset values
  encoded as 0 (R3.6).
- The 411 YM5! and the 132 YM6! dumps have two effect slots, which the
  two formats encode differently. They become two of the four effects of
  a tune. The single YM3! dump ends at R13.

No tune comes near the limits. The most sources in a tune is 16, where
127 fit, and the longest drum has a few thousand rows, where 32,768 fit.
Of the 83 tunes with sources, 14 have squares and 69 have digidrums.
None has a sinus SID, a sync buzzer or a loop of one row (writing.md
5.5).

---

## What it packs to

All columns of a table have the same unit `k` and the same decoder (DTX,
R5.2). A file has the DTX2 header, `N`, `k`, the flags, the offsets, and
the packed data of each column.

| | bytes | a frame | against raw |
|---|---|---|---|
| raw rows, 544 tunes, 3,790,133 frames | 113,703,990 | 30.00 | |
| DTX2 files at `k` = 1 | 2,602,692 | 0.69 | 43.7x |
| DTX2 files at `k` = 2 | 3,080,776 | 0.81 | 36.9x |
| DTX2 files at `k` = 4 | 4,193,040 | 1.11 | 27.1x |

Every tune fits unit 1 (DTX R5.6). For unit 2 one frame has to be added
to 149 of the 544 tunes, and for unit 4 a total of 511 frames to 251
tunes. [Padding](#where-a-padded-tunes-added-frame-lands) permits
default unit 2 with odd lengths or repeat rows (SPEC.md 6, rule 6).

The next table is for `k` = 1. A tone is its fine and its coarse column
together. A dump has at most two effects, so columns 22 to 29 only have
zeros. Even so each of them needs 20,320 bytes, mostly for the ST4
header of 28 bytes in every tune.

| Share | Tone A | Tone B | Tone C | All tones | 16 effect columns | Envelope shape |
|---|---|---|---|---|---|---|
| Packed bytes | 21.9% | 18.0% | 19.3% | 59.2% | 15.7% | 1.4% |

YMX 0.10.1 (format 0.9) used the same ring and disabled literal copies.
Eight `.ymx` files loop to a later frame. DTX2 here omits repeats.

| Sample | Tunes | Frames |
|---|---|---|
| Paired files | 42 | 391,193 |

| | bytes | a frame | of YMX |
|---|---|---|---|
| YMX 0.10.1, the `.ymx` files | 404,752 | 1.03 | 1.00x |
| YMXR, DTX2 files at `k` = 1 | 319,024 | 0.82 | 0.79x |
| YMXR, DTX2 files at `k` = 2 | 373,300 | 0.95 | 0.92x |
| YMXR, DTX2 files at `k` = 4 | 540,668 | 1.38 | 1.34x |

The savings are 8% at the default unit 2 and 21% at unit 1. For complete
files they would be smaller: a `.ymx` file has the samples in it, and
these DTX2 files do not have the sources (SPEC.md 3.3).

## Copies from the literal stream

A match normally copies from the ring, and so can only reach as far back
as the ring is long. With `-copies` it can also copy from the literals
in the packed data. The smaller the ring, the more of these there are. A
tune that uses them needs another reader, which binding selects
(tools.md).

**DBA 5, `k` = 1 (bytes)**

| ring | packed | with copies | saved | the state block |
|---|---|---|---|---|
| 960 | 13,908 | 13,484 | 424 | 31,272 |
| 480 | 16,856 | 16,352 | 504 | 16,872 |
| 240 | 19,272 | 18,420 | 852 | 9,672 |
| 120 | 21,596 | 20,580 | 1,016 | 6,072 |

That reader is 32 bytes larger, 1,512 against 1,480. DBA 5 saved more
than that at every ring size. Packing was 4 to 38 times slower, and
`-copiesS` searches for up to S more seconds for each live column, or up
to twice S if the loop is packed separately. Not every tune gains:

| Tune at default ring | File size change |
|---|---:|
| 5th Gear 1 title (long) | -4.08% |
| Last Ninja (long) | -3.33% |
| Big - Delta 6 (short) | 0.00% |
| Spaceball 1 (short) | 0.00% |
| DBA 2 | -0.48% |
| Crapman level 3 | +0.26% |

### A set shares one workspace

The workspace is `YMXR_FIXED` plus the largest state block of the set
(BINARIES.md). A smaller ring saves that memory once, but makes every
file larger. The programs in this table repeat three tunes in turn:
Deeper (9,984 rows), DitherDance (4,044) and low (9,903).

| tunes | ring 960, no copies | ring 120 with copies | smaller by |
|---|---|---|---|
| 1 | 53,320 | 33,992 | 36.2% |
| 2 | 69,480 | 51,208 | 26.3% |
| 3 | 82,826 | 70,816 | 14.5% |
| 4 | 95,878 | 89,710 | 6.4% |
| 6 | 123,918 | 125,034 | -0.9% |
| 9 | 165,012 | 179,254 | -8.6% |
| 12 | 206,104 | 233,472 | -13.3% |

| Cost | Ring 960 | Ring 120 with copies | Difference |
|---|---|---|---|
| Workspace bytes | 31,272 | 6,072 | 25,200 saved |
| Bytes per extra tune | 13,889 | 18,135 | 4,246 more |

The saving divided by the extra bytes of each tune is about six, so from
six tunes on the small ring does not save memory. With short tunes that
point comes later. These figures are from when 960 was the default. The
tools now choose the rings for the whole set (tools.md 4.7).

</details>

<details>
<summary>Frame costs, envelopes, packing units and loop padding</summary>

## What a frame costs

`ym/convert.py frame` counts the columns that a frame sets, and the
writes to the chips (SPEC.md 4, 1.9). A register is one write, a stop
one, a start or a reset three, and a count or a select on a running
timer one.

| | columns set, of 30 | YM writes | MFP writes |
|---|---|---|---|
| the average frame | 3.91 | 3.81 | 0.10 |
| the 99th frame in a hundred | | 10 together | |
| the worst frame in the corpus | 18 | 12 | 6 |

`Synergy Odyssey` set twelve of fourteen sound registers and started
both effects (source, control and count each).

A PAL frame is 160,256 cycles, and a scanline 512. The limit of R4.5 is
13 scanlines, or 6,656 cycles. The 18 writes of the worst frame cost
about 580 of them, at 32 cycles or less for each. The tests of thirty
columns cost 370 more. Together that is about 950 cycles, less than two
scanlines, and about a seventh of the limit. [Measured
calls](performance.md) include DTX advance.

---

## The envelope period's reserved 0

In the two period columns a 0 means unset, unless bit 6 or 5 of the
shape column marks it as a value (SPEC.md 1.1, 1.7). The other choice
was a set bit for each of them in the shape column. That column would
then change whenever a row begins or stops setting the period, which
packs worse. The table compares both, with the same ring at `k` = 1.

| Three columns | Reserved 0 (bytes) | Set bits (bytes) | Saved (bytes) | Corpus share saved |
|---|---|---|---|---|
| Envelope | 123,822 | 131,814 | 7,992 | 0.3% |

An earlier version of this document had a saving of 27,362 bytes. That
compared a period column of two bytes with one of four that included a
set bit, before all columns were one byte.

---

## One unit across a set of subtunes

Tunes can share an image, the code that reads a table, only if they have
the same unit (BINARIES.md 1). Before the writer could add rows, a set
with odd and even tunes needed two images, unless all of them used
`-k1`. Now the writer adds the rows, so that an odd number of rows does
not need a second image. The comparison used twenty tunes, every ninth
of the corpus.

| Before padding | Images | File bytes |
|---|---|---|
| as they come | 2 | 150,816 |
| every dump at `-k1` | 1 | 136,668 |

Of 14,148 bytes saved (9.4%), 1,492 came from the image. Across
twenty-eight unit 2 tunes, unit 1 saved 14.4% (133,340 against
155,748 bytes), from 0.8% on Masterblazer 6 to 43.6% on
Union Demo - Megadist 2.

**Hatari play cycles, unit 2 to unit 1**

| tune | on average | at most |
|---|---|---|
| 5th Gear 1 title | 1,410 to 1,669 | 3,484 to 4,244 |
| A Prehistoric Tale 5 | 1,439 to 1,695 | 2,556 to 5,156 |
| A Prehistoric Tale 14 | 1,468 to 1,726 | 4,080 to 4,424 |
| Ancient Zone | 1,446 to 1,707 | 3,168 to 4,600 |

Unit 1 made the mean call about a fifth longer, on Turrican - world 4-3
a seventh, and doubled one of the longest calls. Those of twelve other
tunes were 3,016 to 5,496 cycles, where the limit of R4.5 is 6,656. Now
that rows can be added, `-k1` only saves bytes in the table.

## Where a padded tune's added frame lands

Release 0.3.11 added a frame to 161 of 543 dumps. In 137 of them it was
inside the loop. In 13 the loop is one row, a note that goes on, where
one frame more does not matter. In 121 the loop has 95 rows or more, and
became at most 1.1% longer. In the other three the loop is short, and
every row of it changes something:

| Tune | Effect | Rows | Slowdown | Padded bytes | Repeated bytes |
|---|---|---:|---:|---:|---:|
| Masterblazer 7 | Slide on all three tones | 7 | 14% | 1,768 | 1,816 |
| A Prehistoric Tale 6 | Vibrato on B | 9 | 11% | 1,452 | 1,508 |
| Crapman game over | Arpeggio | 17 | 6% | 2,448 | 2,508 |

In Hatari the two versions sounded alike. Since 0.4.13 the corpus also
has `capture.ym`, with 921 rows that repeat from row 0.

Rule 6 now repeats a loop of fewer than 64 rows. The sixteen short loops
keep their timing that way, and the 121 long ones still have the extra
frame. Since the repeated rows are equal they pack well. The files grew
by less than four per cent, also Turrican 2 - world completed 1 (2,164
to 2,180 bytes). Four loops of one row grew by 0 to 16 bytes.

</details>

<details>
<summary>Square starts and stops</summary>

## What a square does when it starts

A SID voice alternates the volume between a level and 0. What happens at
the change of a note is not in a YM file, and differs from player to
player.

- **ym2149-rs** writes 0 at start, then the loud half one period later.
- **maxYMiser** preserves level and phase. In Hatari, all 218 square
  frames of *Chipping for Ca$h* updated R0 to R10 except active volume
  and rewrote timer count and control. The first tick wrote the first
  wave value. Release cleared the mask but kept the counter running.

If every start resets the wave, a half of the wave is cut short each
time. And there are many starts, because even a change of the volume is
another source (SPEC.md 2.2). The lead of DBA 5 has a start in 957 of
1,575 rows, and Synergy Credits in 3,396 of 5,377.

**DBA 5, 1,575 frames**

| the row that starts a square | edges | halves short | halves long | off |
|---|---|---|---|---|
| moves the place and writes 0 to the voice | 16,906 | 351 | 52 | 2.4% |
| moves the place alone | 16,266 | 7 | 313 | 2.0% |
| leaves the place and the level as they are | 16,625 | 5 | 29 | 0.2% |
| the reference player | 16,625 | 4 | 28 | 0.2% |

A reset of the place can make a loud half twice as long. A 0 written at
the same time replaces 313 halves that are too long by 351 that are too
short. The converter now does what is in the third row of the table.
Where a square follows another one on the same target, it leaves bit 5
clear and the volume unset. The new square begins at the next tick,
after a full period (SPEC.md 1.3, 1.9, 6 rule 3).

### The place across a stop

A stop sets the select to 0 and drops a tick that is pending. The place
stays as it is, and a later start with bit 5 clear goes on from there.
The converter therefore remembers the kind and the target of each effect
across stops.

Another way was tried: a stop only disables the interrupt, and the timer
runs on. It is written again only if the prescaler changes. That keeps
the phase too, but costs 64 bytes and one more write. Synergy Credits
used 2,502 cycles against 2,469 (2,457 against 2,421 with raster
monitor). Across 191 square restarts on drum preempt the builds produced
2,873 and 2,874 edges. With the running timer three halves were too
short, since a start can come in the middle of a period. With a restart
the first period is always complete.

### Four rules from the defect

1. **Listen.** If the converter is wrong, the model and the test files
   are wrong in the same way. The correction also made `synergy.ymxr`
   244 bytes smaller.
2. **Check intervals.** At the frames all values, their order, the
   counts and the timers were right. Only `ym/halves.py`, which measures
   the time between writes, showed the fault.
3. **Check phase.** Do not compare recordings by loudness in each
   second. Over two days the same output, begun at other frames, scored
   0.70 and 0.28.
4. **Tell a start from a change of pitch and from a continuation.** In
   the reference player only a new square begins a new phase.

</details>

<details>
<summary>Listening tests with multiple registers and whole bytes</summary>

## The targets of several registers, heard

In version 3 a target is one register, so a wave of tone and volume
needs several effects. A target with several registers needs one
(SPEC.md 2.1). `dist/ab/AB.PRG` had the same music in three subtunes of
1,536 rows, at 50 Hz. In Hatari they sounded alike.

| Subtune | File bytes | Sources | Timers |
|---|---:|---:|---:|
| Version 3 | 3,356 | 48 | 2 |
| `setVoiceA` | 3,108 | 24 | 1 |
| `setToneA` with fine and coarse together | 3,116 | 24 | 1 |

Of 3,072 frames, 3,024 were equal. The other 48 are starts, and differ
in R0 only. Version 3 writes R0 in the frame, and R1 and R8 at two
ticks. With `setVoiceA` the first tick writes all three, 1.95 ms after
the frame (select 4, count 96). A record does not have ticks (YMXS,
SPEC.md 7.1). `dist/` and the folder of `YM_CORPUS` are not in this
repository.

## A timer on a whole byte, heard

Before version 5 of the tune file, bit 7 marked the end of every source,
so a timer could not write a complete byte. A counted source does not
need the marker, which makes all eight bits available on six registers
(SPEC.md 3.1.6). Version 6 added counted sources with several columns,
so that one timer can write both bytes of the envelope period (SPEC.md
2.1.3). The [generator](../ym/whole-byte.py) makes an example, as YMXS
version 4.

[Build the example](tools.md#whole-byte) with `-r4800`, then play
it in Hatari from the repository root.

    ym/hatari.sh dist/whole

Six 800-row sections last 16 seconds each at 50 Hz. Voice B repeats
a melody. Periods 256 to 511 span an octave. Hatari figures measure
the forty strongest bins as a share of magnitude up to 12 kHz over
the middle twelve seconds.

| section | what a timer drives | the ticks | the forty strongest bins |
|---|---|---|---|
| 1 | the rows alone, voice A at 440 Hz | none | 9.1% |
| 2 | `setR0`, the tone's fine byte | 768 a second, then 3,072 | 6.7% |
| 3 | `setR4`, voice C's fine byte | 1,536 a second, then 6,144 | 8.1% |
| 4 | `setR11`, the envelope period's low byte | 320 a second | 5.5% |
| 5 | `setR7`, the mixer gating voice A | 384 a second | 4.2% |
| 6 | `setEnvelope`, both period bytes | 64 a second | 4.8% |

The faster and wider a sweep is, the more it spreads over the spectrum,
and the smaller the share of the strongest bins. The loudness of the
sections is about the same, 3,292 to 4,317 rms.

In section six a two-column `setEnvelope` source wrote 512 periods from
64 to 65,535 in Hatari (64 ticks per second for eight seconds). Of
these, 52 are above 32,767, the limit of a marked source (SPEC.md
2.1.4). The final period lasted eight seconds. One cycle per 8.39
seconds produced a swell over voice A.

The original 2,804-byte YMXR version 6 file had counted sources of
32, 16, 64, 2 and 512 rows. Source four used `$FC` and `$FD` (mixer
values 60 and 61 with port directions set, rule 2(f)).

</details>
