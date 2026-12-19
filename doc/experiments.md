# Packing and playback experiments

These experiments cover older file layouts and player versions. For
current choices see [playback costs](performance.md), [DTX4](dtx4.md)
and [DTX5](dtx5.md).

**Does a smaller file save RAM?** Count the decoder workspace as well.
Subtunes share it, so a smaller ring saves RAM once but can increase
the size of every tune.

**What does a shorter packing unit cost?** In the four-tune comparison,
unit 1 increased average play time by about a fifth against unit 2.
One tune's peak doubled.

**Does padding change playback?** Adding a frame can slow a short loop.
The writer repeats loops shorter than 64 rows to preserve their timing
when padding is needed (SPEC.md 6, rule 6).

## Appendix - experiments by topic

<details>
<summary>Corpus, DTX2 sizes, copies and shared workspace</summary>

## Everything fits

Unless a release is specified, the rig checked 200 frames of each of the
544 YM files from YMX 0.8.3. The converter supports `capture.ym` (YM3)
from 0.4.13 (ymxs.md). `YM_CORPUS` excludes four subdirectories named like
dumps.

The `corpus`, `envelope` and `frame` reports from `ym/convert.py` supply
the totals and ratios. DTX 0.4.0's `dtx-write` (`go/cmd/dtx-write`)
encoded text columns as DTX2 with the default 960-byte ring, also used for
every `.ymx` below.

All effects run through the identity mapping. Every tune uses the thirty
columns of version 9 (SPEC.md 3.3.5).

All files converted in full. The 411 YM5! and 132 YM6! dumps encode their
two effect slots differently. Both use two of four effects. The single
YM3! dump ends at R13. Each sound register uses one column.

The seven-bit source number allows 127 sources. The largest count was 16.
The longest digidrum used a few thousand rows against the 32,768 limit in
this experiment. Unset values were encoded as 0 (R3.6).

`ym/convert.py` counted each tune once per kind. Of 83 tunes with sources,
14 used two-row squares repeating to 0 and 69 used play-once digidrums.
The corpus lacked sinus SID, sync buzzer and one-row loops (writing.md
5.5).

---

## What it packs to

All columns use one unit `k` and decoder (DTX, R5.2). File sizes include
the DTX2 header, `N`, `k`, flags, offsets and one long-aligned ST4 data
set per column.

| | bytes | a frame | against raw |
|---|---|---|---|
| raw rows, 544 tunes, 3,790,133 frames | 113,703,990 | 30.00 | |
| DTX2 files at `k` = 1 | 2,602,692 | 0.69 | 43.7x |
| DTX2 files at `k` = 2 | 3,080,776 | 0.81 | 36.9x |
| DTX2 files at `k` = 4 | 4,193,040 | 1.11 | 27.1x |

Unit 1 minimises file size and divides every `R` (DTX, R5.6). At unit
2, 149 of 544 tunes need an extra frame. Unit 4 needs 511 frames across
251 tunes and packs worse.

The converter defaults to unit 2. Unit 1 raises mean play cost by
about a seventh on Turrican - world 4-3. Odd row counts or repeat
rows formerly forced unit 1. Now the writer inserts unset rows at the
repeat row, then repeats short loops or pads the end (SPEC.md 6, rule
6, [padding](#where-a-padded-tunes-added-frame-lands)).

At `k` = 1, the three tone periods, fine and coarse together, are 21.9%,
18.0% and 19.3% of the packed bytes, 59.2% between them. The sixteen effect
columns are 15.7%, and the envelope shape 1.4%. Every corpus tune runs two
effects at most, so columns 22 to 29 are zero throughout and pack to 20,320
bytes each: the least a column costs, mostly the 28-byte ST4 header of its
data set, one a tune.

The gain over YMX, on the 42 tunes it ships with both files and their
391,193 frames. The `.ymx` files are YMX 0.10.1's, format 0.9, every one
packed at a 960-byte ring without copies from its literal stream, so the
two sides pack alike. Eight of them start over at a frame other than
the first, where a DTX2 file here does not repeat.

| | bytes | a frame | of YMX |
|---|---|---|---|
| YMX 0.10.1, the `.ymx` files | 404,752 | 1.03 | 1.00x |
| YMXR, DTX2 files at `k` = 1 | 319,024 | 0.82 | 0.79x |
| YMXR, DTX2 files at `k` = 2 | 373,300 | 0.95 | 0.92x |
| YMXR, DTX2 files at `k` = 4 | 540,668 | 1.38 | 1.34x |

DTX2 saved 8% at unit 2 (default) and 21% at unit 1. These margins
overestimate the savings for tune files. The `.ymx` includes samples.
DTX2 here covers only the table, excluding sources (SPEC.md 3.3).

## Copies from the literal stream

With `-copies` (tools.md), the packer writes a match beyond the ring as a
copy from the column's literal stream; the format block records the
choice, and the binder selects the reader for it. The flag is off by
default.

Copies save more as the ring shrinks, since a smaller ring puts more
matches beyond it. DBA 5 at `k` = 1, the tune file's bytes, against the
state block the ring requires of a host:

| ring | packed | with copies | saved | the state block |
|---|---|---|---|---|
| 960 | 13,908 | 13,484 | 424 | 31,272 |
| 480 | 16,856 | 16,352 | 504 | 16,872 |
| 240 | 19,272 | 18,420 | 852 | 9,672 |
| 120 | 21,596 | 20,580 | 1,016 | 6,072 |

At every ring the table saved more than the extra 32 bytes of reader
code (1,512 against 1,480). At the default ring, file size changed by
-4.08% on 5th Gear 1 title and -3.33% on Last Ninja (long tunes), 0.00%
on Big - Delta 6 and Spaceball 1 (short tunes), -0.48% on DBA 2 and
+0.26% on Crapman level 3. Packing took 4 to 38 times as long.
`-copiesS` searches S extra seconds and can vary by run.

### A set shares one workspace

A multi-tune program allocates a single workspace, sized for the largest
of its tunes: `YMXR_FIXED` plus the largest state block over the set
(BINARIES.md). So a smaller ring saves those bytes once for a set of any
size, while the larger file it packs to is paid for every tune, and at
some size the two cross. Measured as programs, using Deeper (9,984 rows),
DitherDance (4,044) and low (9,903), repeated in that order to fill the
set:

| tunes | ring 960, no copies | ring 120 with copies | smaller by |
|---|---|---|---|
| 1 | 53,320 | 33,992 | 36.2% |
| 2 | 69,480 | 51,208 | 26.3% |
| 3 | 82,826 | 70,816 | 14.5% |
| 4 | 95,878 | 89,710 | 6.4% |
| 6 | 123,918 | 125,034 | -0.9% |
| 9 | 165,012 | 179,254 | -8.6% |
| 12 | 206,104 | 233,472 | -13.3% |

The workspace saved is 25,200 bytes, once: 31,272 bytes at a ring of 960
against 6,072 at 120. The bytes a tune adds are 13,889 at the defaults and
18,135 at the small ring, 4,246 more a tune. The two meet at 25,200 over
4,246, near six tunes, where the table turns negative.

The crossing depends on the length of the tunes: the ring sets the
workspace and the rows set the file, so a set of short tunes adds less a
tune and crosses later than these three, which are long. `-m120 -copies`
is for a program of one tune or a few, and the defaults are for a set.

</details>

<details>
<summary>Frame costs, envelopes, packing units and loop padding</summary>

## What a frame costs

R4.5 budgets the worst frame at what 13 scanlines cover. `ym/convert.py
frame` counts, for every frame of every tune, the columns a row sets and
the register writes the frame procedure of SPEC.md 4 makes for them: one
a column for the fourteen registers, and for an effect one for a stop,
three for a start or a timer's reset, and one each for a count or a
select written to a running timer (SPEC.md 1.9).

| | columns set, of 30 | YM writes | MFP writes |
|---|---|---|---|
| the average frame | 3.91 | 3.81 | 0.10 |
| the 99th frame in a hundred | | 10 together | |
| the worst frame in the corpus | 18 | 12 | 6 |

The worst frame is `Synergy Odyssey`, which sets twelve registers and
starts both its effects, each a source, a control and a count. Fourteen is
the ceiling for register writes in any format, since the chip has fourteen
sound registers, and a start adds the three writes a
timer's reset costs.

One PAL frame is 160,256 cycles and one scanline 512, so R4.5's 13
scanlines are 6,656. Two byte writes reach a YM register, and at 32
cycles for the pair, an upper figure, the worst frame's 18 writes are
about 580 cycles, with another 370 to test thirty columns: near 950
cycles, under two scanlines, and R4.5's budget is seven times that.

That estimate covers the frame procedure alone. performance.md measures
the whole call on the rig, DTX's advance with it.

---

## The envelope period's reserved 0

The period's two bytes fill their columns, so 0 marks a row that leaves one
unset, and bits 6 and 5 of the shape column mark a 0 as a value (SPEC.md
1.1, 1.7). The other way is a set bit for each byte, placed in the shape
column, which then changes whenever a byte moves between set and unset
(SPEC.md 1.7). Packed both ways at the same ring and at `k` = 1, the three
envelope columns cost 123,822 bytes as SPEC.md has them, and 131,814 under
set bits in the shape column. The reservation saves 7,992 bytes, 0.3% of the
2,602,692 the corpus packs to at that unit.

The saving is smaller than the 27,362 of an earlier measurement. That one
set the period as one column of two bytes against a plain column of four
with a set bit beside it, and a column of four bytes is outside a table of
one-byte values (R1.1).

---

## One unit across a set of subtunes

Subtunes can share an image when fixed settings agree (BINARIES.md 1).
Before padding (SPEC.md 6, rule 6), odd lengths or repeat rows forced
unit 1. Mixed sets needed two images unless all used `-k1`. Both
settings now need one. This earlier test used every ninth tune from
the corpus, twenty in all.

| | images | the file |
|---|---|---|
| as they come | 2 | 150,816 |
| every dump at `-k1` | 1 | 136,668 |

Of 14,148 bytes saved (9.4 per cent), 1,492 came from the image and
the rest from tables. For twenty-eight tunes normally at unit 2, unit
1 saved 14.4 per cent (133,340 bytes against 155,748). Savings ranged
from 0.8 per cent on Masterblazer 6 to 43.6 on Union Demo - Megadist 2.

Hatari play calls in cycles, unit 2 to unit 1:

| tune | on average | at most |
|---|---|---|
| 5th Gear 1 title | 1,410 to 1,669 | 3,484 to 4,244 |
| A Prehistoric Tale 5 | 1,439 to 1,695 | 2,556 to 5,156 |
| A Prehistoric Tale 14 | 1,468 to 1,726 | 4,080 to 4,424 |
| Ancient Zone | 1,446 to 1,707 | 3,168 to 4,600 |

Unit 1 cost about a fifth more per call on average, against a seventh
on Turrican - world 4-3. One peak doubled. Twelve other tunes peaked
at 3,016 to 5,496 cycles against R4.5's 6,656. With padding only the
table savings remain. `-k1` is optional for sets.

## Where a padded tune's added frame lands

Release 0.3.11 padded 161 of 543 dumps. In 137, the extra frame fell
inside the loop. Thirteen one-row loops sustained their ending.
In 121 loops of 95 rows or more, one frame added under one per cent.
Three short loops changed every row.

| Tune | Effect | Rows | Slowdown | Padded bytes | Repeated bytes |
|---|---|---:|---:|---:|---:|
| Masterblazer 7 | Slide on all three tones | 7 | 14% | 1,768 | 1,816 |
| A Prehistoric Tale 6 | Vibrato on B | 9 | 11% | 1,452 | 1,508 |
| Crapman game over | Arpeggio | 17 | 6% | 2,448 | 2,508 |

Both versions sounded alike under Hatari. Since 0.4.13 the corpus
also includes `capture.ym`, whose 921 rows repeat to row 0.

Rule 6 repeats loops shorter than 64 rows. This preserves timing on
the sixteen short loops and leaves the extra frame on the 121 long
ones. Matches in each column kept the increase below four per cent
on these three tunes and Turrican 2 - world completed 1 (2,164 to
2,180 bytes). Four of the thirteen one-row loops cost 0 to 16 extra
bytes.

</details>

<details>
<summary>Square starts and stops</summary>

## What a square does when it starts

A SID voice alternates its volume between a level and 0. YM leaves
the transition between notes to the player.

- **ym2149-rs** writes 0 on a fresh start. The first tick writes the
  loud half one timer period later.
- **maxYMiser** preserves level and phase. In a Hatari trace of
  *Chipping for Ca$h*, the player updated R0 to R10 each frame except
  the active volume register during the 218 square frames. The first
  tick wrote the wave's first value. Each frame rewrote timer count
  and control while running. Release cleared the mask but left the
  counter running through the gap.

Applying the fresh-start rule to every source change split the current
half-wave. Each volume change can start a source (2.2). The DBA 5 lead
started one on 957 of 1,575 rows and Synergy Credits on 3,396 of 5,377.
These counts cover 1,575 frames of DBA 5.

| the row that starts a square | edges | halves short | halves long | off |
|---|---|---|---|---|
| moves the place and writes 0 to the voice | 16,906 | 351 | 52 | 2.4% |
| moves the place alone | 16,266 | 7 | 313 | 2.0% |
| leaves the place and the level as they are | 16,625 | 5 | 29 | 0.2% |
| the reference player | 16,625 | 4 | 28 | 0.2% |

Resetting place while loud can repeat a loud half, doubling its length.
Adding a write of 0 replaced 313 long halves with 351 short ones. The
third row follows the current rule. If the last effect was a square
on the same target, leave bit 5 clear and the volume column unset.
The next tick uses the new source after a full period (SPEC.md 1.3,
1.9, 6 rule 3).

### The place across a stop

A stop sets select 0 and drops the latched tick. It preserves the
handler's place and the source's first row. With bit 5 clear a start
uses that place in the new source. The converter tracks each effect's
last kind and target across stops.

An alternative cleared enable on stop or source end and reprogrammed
the timer after a gap only if the prescaler changed. Keeping phase cost
64 bytes and an enable write. On Synergy Credits a call cost 2,502
cycles against 2,469, or 2,457 against 2,421 with the raster monitor.
The drum preempt tune stops and starts a square 191 times. The
two builds produced 2,873 and 2,874 edges. Keeping the counter running
shortened three halves because the first tick used the rest of a
period. Restarting costs less and restores the full period.

### Four rules from the defect

1. **Check the sound.** A model and its fixtures can reproduce the
   same conversion error. Correcting it cut `synergy.ymxr` by 244 bytes.
2. **Check intervals.** Register values, write order, counts and timer
   settings at frame boundaries all matched. `ym/halves.py` exposed
   the change in spacing between writes to one register.
3. **Check phase.** Over two days of tests, identical output scored
   0.70 and 0.28 on per-second loudness correlation. Only the start
   position in the frame differed.
4. **Distinguish starts from retunes and resumes.** The reference
   player resets phase only for a fresh square.

</details>

<details>
<summary>Listening tests with multiple registers and whole bytes</summary>

## The targets of several registers, heard

`dist/ab/AB.PRG` plays three 1,536-row subtunes at 50 Hz. They sounded
alike in Hatari. Version 3 needs one effect per
register. A target of several registers drives a voice from one effect
(SPEC.md 2.1).

| Subtune | File bytes | Sources | Timers |
|---|---:|---:|---:|
| Version 3 | 3,356 | 48 | 2 |
| `setVoiceA` | 3,108 | 24 | 1 |
| `setToneA` with fine and coarse together | 3,116 | 24 | 1 |

Of 3,072 recorded frames, 3,024 matched byte for byte. Only R0 differed
on the 48 starts. Version 3 writes R0 in the frame while separate ticks
write R1 and R8. A voice tick writes all three. The first tick follows
after 1.95 ms at select 4 and count 96. Frame records omit ticks (YMXS,
SPEC.md 7.1). The files beside the program in `dist/` and the corpus in
`YM_CORPUS` are outside the repository.

## A timer on a whole byte, heard

Bit 7 marks the end of a source, limiting values to seven bits before
version 5. Counted sources can use all eight bits for six registers
(SPEC.md 3.1.6). Version 6 counts multiple columns so one timer can
write both envelope period bytes (SPEC.md 2.1.3).

    python3 ym/whole-byte.py | bin/ymxs-to-prg -r4800 > dist/whole/TUNE.PRG
    ym/hatari.sh dist/whole

The six 800-row sections last 16 seconds each at 50 Hz. Voice B plays
one melody. Sweeping the fine byte over periods 256 to 511 covers an
octave. For the middle twelve seconds of each section in Hatari, the
table reports the forty strongest bins as a share of magnitude up to
12 kHz.

| section | what a timer drives | the ticks | the forty strongest bins |
|---|---|---|---|
| 1 | the rows alone, voice A at 440 Hz | none | 9.1% |
| 2 | `setR0`, the tone's fine byte | 768 a second, then 3,072 | 6.7% |
| 3 | `setR4`, voice C's fine byte | 1,536 a second, then 6,144 | 8.1% |
| 4 | `setR11`, the envelope period's low byte | 320 a second | 3.8% |
| 5 | `setR7`, the mixer gating voice A | 384 a second | 4.2% |
| 6 | `setEnvelope`, both period bytes | 64 a second | 4.8% |

A steady tone keeps its energy in a few bins and a swept one spreads it,
so the figure falls as a section moves its register faster over a wider
range: the envelope sweeping 1,953 Hz down to 30 five times a second
spreads it furthest. The six sections have one loudness, 3,292 to
4,317 rms, so the spread is the pitch moving rather than a section
playing louder.

The sixth section is the range version 6 adds. Its source is 512 rows of two
columns on `setEnvelope`, stepping the period from 64 to 65,535 over eight
seconds at 64 ticks a second, and it plays once, so the chip keeps the last
row's period for the eight seconds after it. Under Hatari the player writes
those 512 periods, 52 of them above 32,767 - above the range a marked source
reaches before its last row (SPEC.md 2.1.4) - and the last is one cycle in
8.39 seconds, heard as a swell over voice A's tone rather than as a pitch.

The tune file is 2,804 bytes at version 6, with five counted sources of
32, 16, 64, 2 and 512 rows, the last of two columns. The two rows of the
fourth are `$FC` and `$FD`: the mixer's 60 and 61 with the two port
directions the writer sets (rule 2(f)). `dist/` is outside the
repository.

</details>
