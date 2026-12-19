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

Unless noted, the rig checked 200 frames per file across 544 YMX 0.8.3
dumps. Conversion includes `capture.ym` (YM3) since 0.4.13 (ymxs.md).
`YM_CORPUS` excludes four dump-named subdirectories.

Source reports from `ym/convert.py` are `corpus`, `envelope` and `frame`.
DTX 0.4.0 `dtx-write` (`go/cmd/dtx-write`) packed text columns as DTX2.
All `.ymx` and DTX2 baselines use 960-byte rings.

Version 9 uses thirty columns (SPEC.md 3.3.5). All effects use identity
mapping.

All files converted. The 411 YM5! and 132 YM6! dumps encode two of four
effect slots differently. The single YM3! dump ends at R13. Each sound
register has one column.

Peak use was 16 of 127 sources (seven bits) and a few thousand of 32,768
digidrum rows. Unset values encoded as 0 (R3.6).

Of 83 tunes with sources, 14 used two-row squares repeating to 0 and 69
used play-once digidrums (one count per kind per tune). Sinus SID, sync
buzzer and one-row loops were absent (writing.md 5.5).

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

Unit 1 divides every `R` (DTX R5.6). Unit 2 needs one extra frame for 149
of 544 tunes. Unit 4 needs 511 across 251 tunes.

Unit 1 costs about a seventh more per call on Turrican - world 4-3.
[Padding](#where-a-padded-tunes-added-frame-lands) enables the unit 2
default with odd lengths or repeat rows (SPEC.md 6, rule 6).

At `k` = 1, the three tone periods, fine and coarse together, are 21.9%,
18.0% and 19.3% of the packed bytes, 59.2% between them. The sixteen effect
columns are 15.7%, and the envelope shape 1.4%. Every corpus tune runs two
effects at most, so columns 22 to 29 are zero throughout and pack to 20,320
bytes each: the least a column costs, mostly the 28-byte ST4 header of its
data set, one a tune.

Paired files cover 42 tunes and 391,193 frames. YMX 0.10.1 (format 0.9)
used the same ring and disabled literal copies. Eight `.ymx` files loop to
a later frame. DTX2 here omits repeats.

| | bytes | a frame | of YMX |
|---|---|---|---|
| YMX 0.10.1, the `.ymx` files | 404,752 | 1.03 | 1.00x |
| YMXR, DTX2 files at `k` = 1 | 319,024 | 0.82 | 0.79x |
| YMXR, DTX2 files at `k` = 2 | 373,300 | 0.95 | 0.92x |
| YMXR, DTX2 files at `k` = 4 | 540,668 | 1.38 | 1.34x |

Savings of 8% (default unit 2) and 21% (unit 1) overestimate whole-file
savings. `.ymx` includes samples. DTX2 excludes sources (SPEC.md 3.3).

## Copies from the literal stream

Optional `-copies` encodes matches beyond the ring as literal stream
copies. The binder selects a reader from the format block (tools.md).

Smaller rings put more matches beyond reach. DBA 5, `k` = 1 (bytes).

| ring | packed | with copies | saved | the state block |
|---|---|---|---|---|
| 960 | 13,908 | 13,484 | 424 | 31,272 |
| 480 | 16,856 | 16,352 | 504 | 16,872 |
| 240 | 19,272 | 18,420 | 852 | 9,672 |
| 120 | 21,596 | 20,580 | 1,016 | 6,072 |

Savings exceeded the extra 32 reader bytes (1,512 against 1,480) at every
ring. At the default ring, file size changed by -4.08% on 5th Gear 1 title
and -3.33% on Last Ninja (long), 0.00% on Big - Delta 6 and Spaceball 1
(short), -0.48% on DBA 2 and +0.26% on Crapman level 3. Packing time
increased by a factor of 4 to 38. `-copiesS` adds S seconds of search.
Results vary.

### A set shares one workspace

Workspace is `YMXR_FIXED` plus the largest state block (BINARIES.md). The
smaller ring saved workspace once but increased each file. Programs repeat
Deeper (9,984 rows), DitherDance (4,044) and low (9,903) in order.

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

Short tunes add fewer bytes, so the crossing comes later. Use `-m120
-copies` for small sets and defaults for larger sets.

</details>

<details>
<summary>Frame costs, envelopes, packing units and loop padding</summary>

## What a frame costs

`ym/convert.py frame` counts set columns and writes per frame (SPEC.md 4,
1.9). Each of fourteen registers costs one write. Effects add one per
stop, three per start or reset and one per count or select written to a
running timer.

| | columns set, of 30 | YM writes | MFP writes |
|---|---|---|---|
| the average frame | 3.91 | 3.81 | 0.10 |
| the 99th frame in a hundred | | 10 together | |
| the worst frame in the corpus | 18 | 12 | 6 |

`Synergy Odyssey` set twelve registers and started both effects (source,
control and count each). The chip limits sound register writes to
fourteen.

PAL has 160,256 cycles per frame and 512 per scanline. R4.5 allows 13
scanlines (6,656 cycles). At up to 32 cycles per byte pair, 18 writes cost
about 580 cycles. Testing thirty columns adds 370. The total near 950 is
under two scanlines, about a seventh of budget.

See performance.md for measured calls including DTX advance.

---

## The envelope period's reserved 0

Period byte 0 means unset unless shape bit 6 or 5 marks an explicit 0
(SPEC.md 1.1, 1.7). Separate set bits would change shape on every
set/unset transition. Packed both ways at the same ring and at `k` = 1,
the three envelope columns cost 123,822 bytes as SPEC.md has them, and
131,814 under set bits in the shape column. The reservation saves 7,992
bytes, 0.3% of the 2,602,692 the corpus packs to at that unit.

The earlier 27,362-byte saving compared a two-byte period column with four
bytes including a set bit. R1.1 requires one-byte columns.

---

## One unit across a set of subtunes

Images require matching fixed settings (BINARIES.md 1). Before padding,
mixed sets needed two images unless all used `-k1`. Both settings now need
one. This test sampled every ninth tune, twenty in all.

| | images | the file |
|---|---|---|
| as they come | 2 | 150,816 |
| every dump at `-k1` | 1 | 136,668 |

Of 14,148 bytes saved (9.4 per cent), 1,492 came from the image. Across
twenty-eight unit 2 tunes, unit 1 saved 14.4 per cent (133,340 against
155,748 bytes), from 0.8 per cent on Masterblazer 6 to 43.6 on Union Demo
- Megadist 2.

Hatari play calls in cycles, unit 2 to unit 1:

| tune | on average | at most |
|---|---|---|
| 5th Gear 1 title | 1,410 to 1,669 | 3,484 to 4,244 |
| A Prehistoric Tale 5 | 1,439 to 1,695 | 2,556 to 5,156 |
| A Prehistoric Tale 14 | 1,468 to 1,726 | 4,080 to 4,424 |
| Ancient Zone | 1,446 to 1,707 | 3,168 to 4,600 |

Unit 1 raised mean costs about a fifth (a seventh on Turrican - world 4-3)
and doubled one peak. Twelve other peaks ranged from 3,016 to 5,496 cycles
against R4.5's 6,656. With padding, optional `-k1` saves table bytes only.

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

Rule 6 repeats loops under 64 rows, preserving timing on sixteen short
loops. The 121 long loops retain the extra frame. Column matches limited
growth to under four per cent here and on Turrican 2 - world completed 1
(2,164 to 2,180 bytes). Four one-row loops grew by 0 to 16 bytes.

</details>

<details>
<summary>Square starts and stops</summary>

## What a square does when it starts

A SID voice alternates its volume between a level and 0. YM leaves
the transition between notes to the player.

- **ym2149-rs** writes 0 at start and the loud half one period later.
- **maxYMiser** preserves level and phase. During 218 square frames of
  *Chipping for Ca$h* in Hatari, each frame updated R0 to R10 except
  active volume and rewrote timer count and control. The first tick wrote
  the first wave value. Release cleared the mask and left the counter
  running.

Restarting on source changes split half-waves. Volume changes can start
sources (2.2). The DBA 5 lead started on 957 of 1,575 rows and Synergy
Credits on 3,396 of 5,377. The table covers 1,575 DBA 5 frames.

| the row that starts a square | edges | halves short | halves long | off |
|---|---|---|---|---|
| moves the place and writes 0 to the voice | 16,906 | 351 | 52 | 2.4% |
| moves the place alone | 16,266 | 7 | 313 | 2.0% |
| leaves the place and the level as they are | 16,625 | 5 | 29 | 0.2% |
| the reference player | 16,625 | 4 | 28 | 0.2% |

Resetting place can double a loud half. Writing 0 replaced 313 long halves
with 351 short ones. For a previous square on the same target, clear bit 5
and omit volume (third row). The new source starts on the next tick after
a full period (SPEC.md 1.3, 1.9, 6 rule 3).

### The place across a stop

Stop sets select 0 and drops the latched tick, preserving place and first
row. Bit 5 clear reuses that place. The converter tracks kind and target
per effect across stops.

Clearing enable at stop or end and reprogramming only for prescaler
changes preserved phase for 64 bytes and an enable write. Synergy Credits
cost 2,502 cycles against 2,469 (2,457 against 2,421 with raster monitor).
Across 191 square restarts on drum preempt the builds produced 2,873 and
2,874 edges. A running counter shortened three halves by using partial
periods. Restarting restores the full period.

### Four rules from the defect

1. **Listen.** Models and fixtures can share conversion errors. The fix
   saved 244 bytes on `synergy.ymxr`.
2. **Check intervals.** Values, order, counts and timer settings matched
   at frame boundaries. `ym/halves.py` exposed write spacing changes.
3. **Check phase.** Over two days identical output at different frame
   offsets scored 0.70 and 0.28 on per-second loudness correlation.
4. **Distinguish starts from retunes and resumes.** Only fresh squares
   reset phase in the reference player.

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

Of 3,072 frames, 3,024 matched. Only R0 differed on 48 starts. Version 3
writes R0 in-frame and R1 and R8 on separate ticks. The first voice tick
writes all three after 1.95 ms (select 4, count 96). Frame records omit
ticks (YMXS SPEC.md 7.1). `dist/` and `YM_CORPUS` are external.

## A timer on a whole byte, heard

Before version 5, bit 7 marked source end. Counted sources allow eight
bits on six registers (SPEC.md 3.1.6). Version 6 counts multiple columns
for one timer to write both envelope bytes (SPEC.md 2.1.3).

    python3 ym/whole-byte.py | bin/ymxs-to-prg -r4800 > dist/whole/TUNE.PRG
    ym/hatari.sh dist/whole

Six 800-row sections last 16 seconds each at 50 Hz. Voice B repeats a
melody. Periods 256 to 511 span an octave. Hatari results cover the middle
twelve seconds, measuring the forty strongest bins as a share of magnitude
up to 12 kHz.

| section | what a timer drives | the ticks | the forty strongest bins |
|---|---|---|---|
| 1 | the rows alone, voice A at 440 Hz | none | 9.1% |
| 2 | `setR0`, the tone's fine byte | 768 a second, then 3,072 | 6.7% |
| 3 | `setR4`, voice C's fine byte | 1,536 a second, then 6,144 | 8.1% |
| 4 | `setR11`, the envelope period's low byte | 320 a second | 3.8% |
| 5 | `setR7`, the mixer gating voice A | 384 a second | 4.2% |
| 6 | `setEnvelope`, both period bytes | 64 a second | 4.8% |

Faster, wider pitch sweeps spread energy across more bins. The 1,953 Hz to
30 Hz envelope sweep five times per second spread it furthest. Loudness
stayed within 3,292 to 4,317 rms.

Section six uses a two-column `setEnvelope` source. Hatari wrote 512
periods from 64 to 65,535 at 64 ticks per second for eight seconds. Of
these, 52 exceeded the marked-source limit of 32,767 before the last row
(SPEC.md 2.1.4). The final period persisted for eight seconds. One cycle
per 8.39 seconds produced a swell over voice A.

The 2,804-byte version 6 file has counted sources of 32, 16, 64, 2 and 512
rows. Source four uses `$FC` and `$FD`, mixer values 60 and 61 with port
directions set (rule 2(f)).

</details>
