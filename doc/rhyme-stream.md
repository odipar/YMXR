# DTX7 playback with timer and voice preparation

Run the [benchmark](../68k/test/emu/rhyme_stream.py) from the repository
root. The `sync-copies` test uses the conformance tune in this repository.

    python3 68k/test/emu/rhyme_stream.py sync-copies --check

For the full runs, set `AIRWOLF`, `NIGHTRIDER` and `HARD` to the paths of
local YMXS exports. The label `hard` is Hard to Recognize. See the
[build and inputs](#appendix---measurements).
The benchmark prints measurements. The tune files stay local.

    for tune in airwolf nightrider hard
    do
        python3 68k/test/emu/rhyme_stream.py "$tune" --check
        python3 68k/test/emu/rhyme_stream.py "$tune" --varied --check
        python3 68k/test/emu/rhyme_stream.py "$tune" --pairs --check
        python3 68k/test/emu/rhyme_stream.py "$tune" --buffer rows --check
        python3 68k/test/emu/rhyme_stream.py "$tune" --buffer code --check
    done

## Which player costs least?

**For the whole frame?** The plain trial has the lowest mean on all
three tunes. It streams the register, timer and sync columns together
through [DTX7](dtx7.md). The trial uses less RAM than the corresponding
main build even with the table of timer records.

**For the interrupt?** The [buffered player](buffered.md) with code in
each slot has the shortest mean and peak play calls. Most of the saving
in this trial comes in advance, outside the interrupt. The ring of rows
also cuts the interrupt cost compared with the plain trial, but the
total includes a separate advance.

**Can the trial replace the player?** It applies to these tunes.
The benchmark replaces instructions in the emulator after init. A tool
could select these paths at link time after checking the columns. Keep
the general paths for other tunes. In particular, the row trial omits
the editable register block. It requires a host that leaves the words
in the slot unchanged.

## Prototype code

The [68000 source](../68k/test/emu/rhyme_stream.S) has four steps.
The benchmark assembles them with RMAC for the offsets of the selected
core. The Python code packs the columns, generates the register reads
and connects the steps to that core.

| Label | Operation |
|---|---|
| `timer_record` | Read a command and apply a timer reset if set. |
| `copy_mask` | Check which tone registers a running sync writes. |
| `sync_slot` | Prepare the displacements and frame values. |
| `play_sync` | Apply protected writes in the player with code slots. |

**Why replace instructions after init?** This keeps the core size and
the surrounding code fixed for each comparison. Init has already set
the read sites and the handlers. The benchmark can then replace the
selected steps in memory and compare the two runs. Those sites depend
on the assembly of this revision. A release would need the selection
in the build or linker and tests of init, stop and changes of tune.

## Work before playback

1. Collect each distinct combination of timer control, target and source
   per timer. Store each with a padding byte. Stream a scaled index in
   the target column. Zero selects the count path. Counts still come from
   the stream.
2. On Airwolf and Hard to Recognize, use the spare source column for a
   mask of the tone writes and a bit for the other writes. On
   Nightrider every coarse write has a fine write. A zero coarse byte
   skips both. Bit 6 alone marks a fine write and bit 7 marks both.
   A positive marker in R7 selects the other register steps on a row
   without a mixer write.
3. Restrict the checks for copy from frame to the timers that can start
   one. Airwolf uses voices A and B. The other tunes use C. Only one voice
   per tune changes sync length. The running vector and timer select
   still depend on playback.

Hard to Recognize also uses pitch sources. The pitch step tests the
source bit before changing a note. Put the records with a source above
the others in memory. Bias the base address so that the first such
record has offset 128. The sign bit of the index then replaces the
source bit. The records remain adjacent.

## Buffered playback

**Which work moves to advance?** Both trials use the same stream as
the plain trial. In the ring of rows, advance prepares the voice values
in the slot before play starts a sync. Play checks the running handler
and writes the chip.

In the ring of code, advance reads the timer records, prepares the
voices and builds the register block. It tests the timer model before
emitting a sync slot. A single possible sync has a fixed slot length.
Play runs at most two groups of protected writes on Airwolf and one
on each other tune.

**Which copy checks remain?** Airwolf and Hard to Recognize need only
the checks for their sync timers. On Nightrider the full scan resolves
recuts in the timer model. Skipping it changed the effect records. Each
timer command therefore marks the frame for the original scan.

**What limits advance on Hard to Recognize?** Timer changes cost the
most. Advance models the timers and emits instructions for play. A
pitch change can also require a new chain of instructions. The index
removes the tests of individual columns. It leaves the live timer
state and the choice of chain to advance. See the [costs by
step](#appendix---measurements).

## Why does sync-copies cost more?

The fixture exercises deferred starts and concurrent syncs. Preparing
the running handlers in `ymxr_sfirst` costs more than reading DTX.
The player also checks which registers the timers copy from the frame
and whether a vector needs to change. Packing the writes alone leaves
these checks in play. The [profile](#appendix---measurements) separates
them from the sync of a voice requested by the row.

## Appendix - measurements

<details open>
<summary>Build, inputs and checks</summary>

Use YMXR at `a5183629`, DTX at `b03b9d53` and YMXS at `bd92ab90`.
Build the Java tools and set `DTX_REPO` and `YMXS_REPO` to the two
checkouts. Set `DTX_WRITE` to the Go writer from DTX `go/v1.0.0`.
Use RMAC and Python with Unicorn as in the
[68000 tests](../68k/test/emu/test_ymxr.py).

Each run compares the same assembled core before and after the changes.
Airwolf and Hard to Recognize use PC-relative addressing. Nightrider
uses absolute addressing for the reach to its sources. All builds
include mappings. The plain core and the ring of rows include deferred
starts. The ring of code omits them. Each buffered run uses the
internal ring with one advance before each play.

| Tune | Frames | Rate (Hz) | Schedule | Ticks |
|---|---:|---:|---|---:|
| airwolf | 3168 | 50 | regular | 59245 |
| airwolf | 3168 | 50 | varied | 59256 |
| nightrider | 9536 | 124 | regular | 366515 |
| nightrider | 9536 | 124 | varied | 366531 |
| hard | 3264 | 50 | regular | 174363 |
| hard | 3264 | 50 | varied | 174382 |

The varied run repeats frame intervals of 75%, 125%, 100% and 100% of
the regular period on the plain core with single rings. Ticks run
between calls. The benchmark compares ordered PSG and MFP writes,
vectors and sync gaps after each play and tick, and effect records,
voice data and frame values after each play. It checks each packed
table against its input and compares the RAM totals. With `--check`
it also compares the measurements with the tables here.

Cycles are 68000 estimates from the emulator. They exclude tick service
and init. The tests do not cover interrupts inside a call, changes by
a host, an empty ring or hardware timing.

</details>

<details open>
<summary>Plain play calls and memory</summary>

Single rings use `-m256`. Pairs use `-pairs -m128`. Both use
`-v7 -w1 -k1`. All live columns share one MAAT file of format version 5.
The separate timer records are read directly. The reader mean is part
of the play mean. Peaks are the largest calls over the full tune.

| Tune | Rings | Build | Mean (cycles) | Peak (cycles) | Reader mean (cycles) | RAM (bytes) |
|---|---|---|---:|---:|---:|---:|
| airwolf | single | main | 4211.6 | 11032 | 395.2 | 14162 |
| airwolf | single | trial | 2651.7 | 8874 | 400.9 | 13328 |
| airwolf | pairs | main | 4227.4 | 11040 | 411.0 | 10938 |
| airwolf | pairs | trial | 2671.6 | 8882 | 420.8 | 10784 |
| nightrider | single | main | 3635.1 | 11500 | 334.7 | 21580 |
| nightrider | single | trial | 1900.4 | 9498 | 321.0 | 20555 |
| nightrider | pairs | main | 3683.4 | 11500 | 382.9 | 19195 |
| nightrider | pairs | trial | 1943.4 | 9498 | 364.1 | 18960 |
| hard | single | main | 5097.5 | 11914 | 473.9 | 49988 |
| hard | single | trial | 3567.1 | 10102 | 444.4 | 48943 |
| hard | pairs | main | 5152.2 | 11986 | 528.5 | 46255 |
| hard | pairs | trial | 3624.7 | 10110 | 502.0 | 45920 |

RAM is the DTX image plus the variable workspace and the timer records.
The image includes the packed table. The workspace includes the state
block and, for Hard to Recognize, alignment and the pitch handlers.
The packed table grows, but fewer live columns reduce the state block.
The core and fixed workspace have the same size in each comparison.
RAM excludes those, the unchanged parts of the tune, the stack and
emulator allocation padding.

| Tune | Rings | Build | Live columns | Table (bytes) | Image (bytes) | Workspace (bytes) | Records (bytes) |
|---|---|---|---:|---:|---:|---:|---:|
| airwolf | single | main | 26 | 3846 | 6222 | 7940 | 0 |
| airwolf | single | trial | 21 | 4298 | 6674 | 6450 | 204 |
| airwolf | pairs | main | 26 | 3906 | 6342 | 4596 | 0 |
| airwolf | pairs | trial | 21 | 4380 | 6816 | 3764 | 204 |
| nightrider | single | main | 26 | 11048 | 13424 | 8156 | 0 |
| nightrider | single | trial | 20 | 11323 | 13699 | 6320 | 536 |
| nightrider | pairs | main | 26 | 11955 | 14391 | 4804 | 0 |
| nightrider | pairs | trial | 20 | 12230 | 14666 | 3758 | 536 |
| hard | single | main | 33 | 5776 | 8152 | 41836 | 0 |
| hard | single | trial | 28 | 5935 | 8311 | 40328 | 304 |
| hard | pairs | main | 33 | 6223 | 8659 | 37596 | 0 |
| hard | pairs | trial | 28 | 6452 | 8888 | 36728 | 304 |

</details>

<details open>
<summary>Buffered play and advance</summary>

All times are in cycles. Total is the mean of the sum per frame.
The peaks of the two calls can occur on different frames.

| Tune | Rings | Slot | Build | Play mean | Play peak | Advance mean | Advance peak | Total |
|---|---|---|---|---:|---:|---:|---:|---:|
| airwolf | single | code | main | 688.6 | 3106 | 4455.0 | 9892 | 5143.6 |
| airwolf | single | code | trial | 654.8 | 3064 | 3040.3 | 7698 | 3695.2 |
| airwolf | single | rows | main | 3357.0 | 9254 | 2928.9 | 4590 | 6285.9 |
| airwolf | single | rows | trial | 2199.5 | 7270 | 1885.8 | 3620 | 4085.3 |
| nightrider | single | code | main | 549.2 | 3852 | 3816.3 | 10604 | 4365.5 |
| nightrider | single | code | trial | 534.5 | 3798 | 2708.2 | 9390 | 3242.7 |
| nightrider | single | rows | main | 2948.1 | 10908 | 2840.0 | 4656 | 5788.1 |
| nightrider | single | rows | trial | 1577.1 | 9104 | 1748.1 | 3604 | 3325.2 |
| hard | single | code | main | 1062.2 | 3318 | 5348.9 | 12456 | 6411.1 |
| hard | single | code | trial | 1027.2 | 3264 | 3837.4 | 10500 | 4864.6 |
| hard | single | rows | main | 4216.4 | 11298 | 3134.9 | 5658 | 7351.4 |
| hard | single | rows | trial | 3088.2 | 9514 | 2029.9 | 3612 | 5118.1 |

The fixed workspace includes the internal ring. RAM uses the same
definition as for plain play. Add the core and fixed workspace once
to include those parts of the player.

| Tune | Buffer | Build | Core (bytes) | Fixed (bytes) | Slot (bytes) | RAM (bytes) |
|---|---|---|---:|---:|---:|---:|
| airwolf | code | main | 52496 | 4892 | 686 | 14162 |
| airwolf | code | trial | 52496 | 4892 | 686 | 13328 |
| airwolf | rows | main | 58894 | 3120 | 272 | 14162 |
| airwolf | rows | trial | 58894 | 3120 | 272 | 13328 |
| nightrider | code | main | 52476 | 5036 | 704 | 21580 |
| nightrider | code | trial | 52476 | 5036 | 704 | 20555 |
| nightrider | rows | main | 60686 | 3120 | 272 | 21580 |
| nightrider | rows | trial | 60686 | 3120 | 272 | 20555 |
| hard | code | main | 52496 | 4892 | 686 | 49988 |
| hard | code | trial | 52496 | 4892 | 686 | 48943 |
| hard | rows | main | 58894 | 3120 | 272 | 49988 |
| hard | rows | trial | 58894 | 3120 | 272 | 48943 |

</details>

<details open>
<summary>Advance on Hard to Recognize with code slots</summary>

The benchmark counts from entry to a step up to the next step. A
subroutine counts with the step that calls it. DTX counts separately.
The timer steps include the code emitted for the three timers. Ring
and calls includes entry, the check for a free slot, the write index
and return. Each row is a mean over all frames.

| Step | Build | Mean (cycles) |
|---|---|---:|
| Copy checks | main | 613.6 |
| Copy checks | trial | 122.1 |
| DTX | main | 473.9 |
| DTX | trial | 444.4 |
| Pitch changes | main | 503.7 |
| Pitch changes | trial | 503.7 |
| Register block | main | 617.2 |
| Register block | trial | 497.0 |
| Ring and calls | main | 488.0 |
| Ring and calls | trial | 488.0 |
| Timer steps | main | 1375.8 |
| Timer steps | trial | 1268.7 |
| Voice preparation | main | 1276.7 |
| Voice preparation | trial | 513.5 |

</details>

<details>
<summary>Selected costs of sync-copies</summary>

The plain main build ran 512 calls with single rings. Each part starts
at the entry to the step and ends at the next step. The reader has a
separate count. The table lists selected parts of the play total.

| Step | Mean (cycles) |
|---|---:|
| play | 5668.4 |
| ymxr_sfirst | 1990.0 |
| ymxr_cregs | 716.5 |
| ymxr_cxon | 216.9 |
| lengths and sync | 113.2 |
| DTX | 301.5 |

</details>
