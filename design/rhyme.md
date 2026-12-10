# RhYMe's demo songs against the tick model (odipar/YMXR#473)

`buffered-473-wip` (46309af) in `tree/`, RhYMe at dd87ae24f in `rhyme/`,
both archives in the scratchpad. Cycles are 68000 cycles at -abs over
every frame of a tune; margins are against decision 2's bound at F = 398
(`prof3.py`); d and drift are MFP cycles.

## The export

A console project (`exporter/`) loads each song with
`RhymeSongFileReader.Load` and calls `YmxsExporter.Export` (File > Export
for Atari ST > YMXS Structure; `ymxs-check` runs, YMXS 14 is written). All
18 export and convert: 17 songs and `Instruments.rhs` (384 rows, no timer
effects). Dopaminehufter is byte for byte `ym/rhyme`'s; Hydrophobic
Sealant differs from `ym/rhyme`'s in the version word alone (14 against
13).

## Every song

Case by `classify.py`, reads by `exact.py`, both over the whole tune. No
song syncs, cuts, copies from frame or defers a start; every song but
Imperium is at 50 Hz. Places, which both cores read at play:
Dopaminehufter 1,209, Eeyore 28,648, Imperium 5.

| song | rows | effects | case | lookup | halts | reads: counts, vector | differ | after a halt | smallest d | drift + G | hard |
|---|---|---|---|---|---|---|---|---|---|---|---|
| A New Sound | 4,096 | $07 | F | no | 32 | 0, 0 | 0 | - | - | - | no |
| Deeper - DDrums | 9,984 | $07 | F | no | 230 | 0, 0 | 0 | - | - | - | no |
| En Route - Flashback | 11,136 | $07 | F | no | 1 | 0, 0 | 0 | - | - | - | no |
| En Route - The players | 11,136 | $07 | F | no | 232 | 0, 0 | 0 | - | - | - | no |
| I need rest | 10,752 | $07 | F | no | 3 | 0, 0 | 0 | - | - | - | no |
| Dopaminehufter | 9,954 | $27 | T | yes | 238 | 1,926, 2,578 | 0 | 238 | 18,668 | 6,490 | no |
| Eeyore | 98,304 | $27 | N | yes | 0 | 12,210, 40,907 | 0 | 0 | - | - | no |
| Imperium, 88 Hz | 17,688 | $07 | N | no | 0 | 0, 0 | 0 | - | - | - | no |
| Deeper, Dilemma, Hydrophobic Sealant, Jazz Type Thing, Low Signals | 8,064 to 12,800 | $07 | N | no | 0 | 0, 0 | 0 | - | - | - | no |
| Hiscore, Mission Complete, My Classics, No Worries, Instruments | 384 to 11,472 | $00 | N | no | - | - | - | - | - | - | no |

## The F and T songs: the choice in figures

`-ticked` (-abs, every row, the advance every frame and every other frame)
passes on all six, and the rig's rule (3e, section 3) finds no read that
following answers wrong. "Schedule" forces a schedule of every effect
(ALL=1): the column of the halts and 56 cycles a frame (`ymxr_mpath`) in
place of following's model. Under a refusal of F and T each plays on the
plain player.

| song | following: margin average, most | its model: average, most | schedule: margin average, most |
|---|---|---|---|
| A New Sound | 272, 1,010 | 16, 1,526 | 269, 1,834 |
| Deeper - DDrums | **-62**, 479 | 98, 1,584 | 2, **-387** |
| En Route - Flashback | 228, 919 | 0, 1,522 | 199, 567 |
| En Route - The players | 105, 592 | 115, 2,250 | 187, 496 |
| I need rest | 157, 890 | 1, 1,534 | 126, 656 |
| Dopaminehufter | 92, 299 | 140, 2,246 | 184, 27 |

`-split` over the whole tune agrees: Deeper - DDrums is 1,013 cycles over
on average, 63 past F + 25%. Its worst frame under the schedule (1,590)
costs 7,614 cycles, 56 of them the schedule's, against 6,748 for
following's worst: the column is a 31st in a table of unit 2, the period
grows from 30 to 32 bytes, every column packs again, and `colcost.py`
finds +844 at most from the column alone. Dopaminehufter's schedule has
tau 1,436 cycles a frame, 2.92% of L0, from 238 reads.

| song | schedule bytes: total, the halts | DTX3 decoding a frame: average, most | init: following, schedule's extra, the fallback |
|---|---|---|---|
| A New Sound | -252, +32 | -11, +42 | 157,050, +2,412, 6,559,956 |
| Deeper - DDrums | -8, +172 | -7, +844 | 219,458, +2,002, 16,700,098 |
| En Route - Flashback | +12, +32 | -9, +222 | 2,284,412, +2,974, 20,709,386 |
| En Route - The players | +264, +300 | -6, +220 | 3,532,034, +4,606, 22,426,120 |
| I need rest | -276, +40 | -9, +622 | 486,468, +3,258, 17,825,228 |
| Dopaminehufter | +196, +212 | +1, -4 | 2,273,032, +5,898, 19,272,492 |

Bytes: the table packed as the rig packs it, without and with the column,
plus the 8-byte block; the halts against a column of 0. The change of
period moves the image by -324 to -24 bytes. Decoding: the advance with
and without the column at one ring, -11 to +1 cycles a frame on average.
The fallback's init is the scan (`ymxr_mscan`), at a host 10% long.

Refusing hard subtunes keeps all 18 songs: none is hard. Refusing F and
T loses 6 of 18 songs, refusing T 1. Five of the six are within both
bounds under following and the same five under the schedule,
Dopaminehufter 27 cycles inside at most; Deeper - DDrums is past one bound
either way.

## square-sync

The survey's static rule makes it N (one source, a square that loops), and
the survey ran `exact.py` on F and T tunes alone, so its syncs' reads were
not covered. Over 1,538 frames (a pass and a pass of the loop): 20 reads
of whether a timer counts (`ymxr_ssel` 7, `ymxr_cread` 7, `ymxr_cxon` 6)
and 1,545 of a vector (`ymxr_sfirst` 1,538, `ymxr_ssel` 7), 0 differ;
Timer A never halts, so no tick changes an answer. Not hard. `ymxr_scopy`
reads 3 places, 0 differ.

The rig leaves it out of `-ticked` (-abs and PCREL) and `-split`, 768
frames: "copy from frame is stage 2d's", so the buffered core has no
figures before stage 2d. The plain core with the lookup in, 1,536 frames:
2,926 cycles on average, 9,090 at most; the bound over it 1,130 and 4,034.

## Imperium at 88 Hz

The tune file's rate word at 6 is 88; init computes L0 from it, 27,927
cycles and 17,873/65,536 (`ymxr_minit`). `-ticked` over all 17,688 rows,
-abs and PCREL, passes at L0 (0 in the header), `-length28000` and
`-length27800`: 510,401, 511,726 and 508,152 ticks a run. No source plays
once: no halt, no read of a select. `-split`: the plain call 1,777 on
average and 5,324 at most, the advance and play call together +30.7% and
+18.1%: margins 296 and 1,562. Following has no model to run.

The 5 places where the cheap model differs are starts that keep the place
(bit 5 at 0): effect 1 at frames 9,480, 9,522, 9,565 and 9,608
(`ymxr_tick1_same`), effect 2 at 11,544 (`ymxr_tick2_same`). The cheap
model has no place for 3 and another place for 2; neither core uses it.
Both cores read the place at play from the handler (the buffered start's
entry that reads the row at play, `ymxr_pt` and `ymxr_pw`). Compared after
each of the 5 play calls (`placecheck.py`), the buffered place equals the
plain player's at L0, 28,000 and 27,800. d = 29 is effect 1's tick 29
cycles before frame 9,608's play call.

The rig fires ticks between play calls. On an ST a tick can come inside a
call: the plain call reads the place 141 to 532 MFP cycles in, the
buffered call 65 to 280. At frames 9,480, 9,565 and 11,544 the next tick
(102, 92 and 367 cycles after the call starts) comes between the two
reads, and the plain player reads one row further than the buffered one: a
timing difference of where the read is in the call, not a hard read.

What assumes 50 Hz: of the rig's modes, `-hatari` alone, which requires
50 Hz. The conversion writes 88 at 6, and init computes L0 from it. The
SNDH tag is `TC88`. 2,457,600 divided by 88, 176, 264 or 352 is not a
whole number, so the program stub arms Timer C at the operating system's
200 Hz (BINARIES.md 4.10), and its accumulator (4.8) places play calls 2
or 3 ticks apart, 24,576 or 36,864 cycles, each 0 to 12,288 cycles after a
multiple of L0; the rig plays a constant L and does not check that
pattern. The ring's look-ahead is a count of frames: the rig's 4 frames
are 45 ms at 88 Hz (80 at 50), the ring without a host header 2 frames,
23 ms.

## Notes on the rig

`-ticked` over every frame of a tune that plays once fails at its end
frame (`TickModel.before` indexes past its heads), so the runs use
`-frames R`. 600 frames of `-ticked` reach no start of A New Sound (row
2,832) or of En Route - Flashback (row 3,648).
