# DTX7 playback with timer and voice preparation

Build a 68000 player for one local YMXS export. RMAC assembles the
timer, register and sync steps with the rest of the player. The player
streams DTX7 during playback.

## Build the player

Set the [tools and paths](#appendix---measurements). Set `AIRWOLF`,
`NIGHTRIDER` or `HARD` to the corresponding export. The label `hard`
is Hard to Recognize. Use an empty directory outside the repository.

    root="$PWD/68k"
    out=$(mktemp -d)
    python3 68k/test/emu/rhyme_stream.py hard --build "$out"

Add `--buffer rows` or `--buffer code` for the buffered players. With
`--buffer code`, add `--specialize` to [compile timer changes](#compile-timer-changes).
Use `--pairs` for paired rings. Keep the output directory private.
The player includes records from the tune.

| File | Contents |
|---|---|
| `rhyme.inc` | Switches, column offsets, sync targets and timer records |
| `tune.bin` | Bound tune with the recoded DTX7 stream |
| `player.bin` | Complete player for that tune |
| `player.o` | RMAC object with symbols for the comparison |

**How do I assemble it again?** Run RMAC in the output directory with
the [68000 source](../68k/test/emu/rhyme_stream.S). This step needs
only RMAC, the sources and `rhyme.inc`.

    (
        cd "$out" || exit 1
        rmac -m68000 -fr -i"$root" -o again.bin "$root/test/emu/rhyme_stream.S"
        cmp player.bin again.bin
    )

Load `player.bin` in writable memory and pass the matching `tune.bin`
to init. Use the [player entry points](../68k/YMXR.S). Init still
sets up the column reads and handlers. The benchmark loads the
assembled bytes and calls init without replacing instructions.

## Compare playback

Run the [benchmark](../68k/test/emu/rhyme_stream.py) from the repository
root. The `sync-copies` test uses the conformance tune in this repository.

    python3 68k/test/emu/rhyme_stream.py sync-copies --check

For the full runs, set all three paths. The benchmark prints measurements
and removes the temporary builds.

    for tune in airwolf nightrider hard
    do
        python3 68k/test/emu/rhyme_stream.py "$tune" --check
        python3 68k/test/emu/rhyme_stream.py "$tune" --varied --check
        python3 68k/test/emu/rhyme_stream.py "$tune" --pairs --check
        python3 68k/test/emu/rhyme_stream.py "$tune" --buffer rows --check
        python3 68k/test/emu/rhyme_stream.py "$tune" --buffer code --check
        python3 68k/test/emu/rhyme_stream.py "$tune" --buffer code --specialize --check
        python3 68k/test/emu/rhyme_stream.py "$tune" --buffer code --specialize --varied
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

**Can the trial replace the general player?** Only for the matching
export. The build checks the column layout and sync targets. The row
trial omits the editable register block. It requires a host that
leaves the words in the slot unchanged.

## Assembly

The [offline encoder](../68k/test/emu/rhyme_stream.py) packs the
columns and writes the include. The prototype defines `YMXR_RHYME`
before including the general source. The standard build omits these
paths.

| Macro | Operation |
|---|---|
| `RH_TIMER` | Read a command and apply a timer reset if set. |
| `RH_COPY` | Check which tone registers a running sync writes. |
| `RH_PREPARE` | Read the tone periods and sync length. |
| `RH_REGS` | Write the tone registers or append them to the block. |
| `RH_SLOT` | Prepare the displacements and frame values. |
| `RH_PLAY_SYNC` | Apply protected writes in the player with code slots. |

The timer records replace part of the unused register path. Padding
keeps the handlers at the offsets of the general player. Assembly
fails if the code and records exceed that space. The build compares
the raw binary with the text of the object and checks both words of
the fixed sync displacement before emulation.

## Work before playback

1. Collect each distinct combination of timer control, target and source
   per timer. Reserve a fourth byte for a tag. Stream a scaled index in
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

## Compile timer changes

**Which work can move offline?** The encoder can choose the writer
for frequent changes and calculate the source offset or timer select. The
`compiled` build uses the fourth byte of each timer record for this.
The `trial` build leaves that byte at zero. Both stream the same bound
tune. The extra code fits in the padding before the handlers.

| Tune | Timer | Compiled operation |
|---|---|---|
| Airwolf | A, D, B | Write both halves of a square and keep its phase. |
| Nightrider | D | Change a loop of one column and keep the running place. |
| Hard to Recognize | A | Start a source of one row on R13 after a reset. |
| Hard to Recognize | D | Reset the timer and emit the sync of voice C. |
| Hard to Recognize | B | Emit the count and select for a rate change. |

The choice of paths is specific to these exports. For each index the
encoder checks the source, the control bits and whether each use sets
a count. A change of target uses the general path. A zero tag also
selects that path. At advance, the short paths test the running state
they require. A failed test returns to the general path before the
first write to the slot.

**How much work remains?** The timer steps cost less on all three
tunes. Play has the same mean and peak. Peak advance rises on Airwolf
and Nightrider. Compare the [measurements](#appendix---measurements)
before choosing the build for a refill deadline.

**Why keep the model?** The scheduled scan runs rarely on these
exports. A change can also require the model within a timer step.
Advance still tracks the running source, pending cut changes and
the count. Play reads the live place of a loop. The short paths
preserve the protected writes and the order of the envelope writes.

**Why generate instructions at advance?** The set of distinct timer
fragments alone exceeds the available padding on each tune. The
fragments include live addresses and operands. Storing one copy of
each would also require an index. The measurements cover the emitted
bytes before compression. They do not bound the size of a different
encoding.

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

Use this branch with DTX at `b03b9d53` and YMXS at `bd92ab90`.
Build the Java tools and set `DTX_REPO` and `YMXS_REPO` to the two
checkouts. Set `DTX_WRITE` to the Go writer from DTX `go/v1.0.0`.
Use RMAC and Python with Unicorn as in the
[68000 tests](../68k/test/emu/test_ymxr.py).

The reference builds match the bytes of YMXR main at `a5183629`.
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
the regular period. Both the plain player and the compiled code slots
use single rings for this check. Ticks run between calls.

The benchmark compares ordered PSG and MFP writes, vectors and sync
gaps after each play and tick. It compares effect records, voice data
and frame values after each play. The comparison uses the
symbols `ymxr_park` and `ymxr_nomap` for two addresses that move in
the effect records. It preserves the pitch select in the high byte.
The benchmark checks each packed table against its input and compares
the RAM totals. With `--check` it also compares the measurements with
the tables here.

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
| airwolf | single | trial | 2573.8 | 8794 | 400.9 | 13124 |
| airwolf | pairs | main | 4227.4 | 11040 | 411.0 | 10938 |
| airwolf | pairs | trial | 2593.7 | 8802 | 420.8 | 10580 |
| nightrider | single | main | 3635.1 | 11500 | 334.7 | 21580 |
| nightrider | single | trial | 1839.9 | 9414 | 321.0 | 20019 |
| nightrider | pairs | main | 3683.4 | 11500 | 382.9 | 19195 |
| nightrider | pairs | trial | 1882.9 | 9414 | 364.1 | 18424 |
| hard | single | main | 5097.5 | 11914 | 473.9 | 49988 |
| hard | single | trial | 3493.7 | 10056 | 444.4 | 48639 |
| hard | pairs | main | 5152.2 | 11986 | 528.5 | 46255 |
| hard | pairs | trial | 3551.3 | 10064 | 502.0 | 45616 |

RAM is the DTX image plus the variable workspace. The image includes
the packed table. The core includes the records in the last column of
the size table. The workspace includes the state block and, for Hard
to Recognize, alignment and the pitch handlers.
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
| airwolf | single | code | trial | 654.8 | 3064 | 2973.0 | 7658 | 3627.8 |
| airwolf | single | code | compiled | 654.8 | 3064 | 2702.7 | 7736 | 3357.5 |
| airwolf | single | rows | main | 3357.0 | 9254 | 2928.9 | 4590 | 6285.9 |
| airwolf | single | rows | trial | 2112.8 | 7178 | 1876.6 | 3610 | 3989.4 |
| nightrider | single | code | main | 549.2 | 3852 | 3816.3 | 10604 | 4365.5 |
| nightrider | single | code | trial | 534.5 | 3798 | 2667.6 | 9374 | 3202.1 |
| nightrider | single | code | compiled | 534.5 | 3798 | 2461.9 | 9400 | 2996.3 |
| nightrider | single | rows | main | 2948.1 | 10908 | 2840.0 | 4656 | 5788.1 |
| nightrider | single | rows | trial | 1514.3 | 9012 | 1738.2 | 3594 | 3252.6 |
| hard | single | code | main | 1062.2 | 3318 | 5348.9 | 12456 | 6411.1 |
| hard | single | code | trial | 1027.2 | 3264 | 3804.4 | 10486 | 4831.6 |
| hard | single | code | compiled | 1027.2 | 3264 | 3583.9 | 10442 | 4611.1 |
| hard | single | rows | main | 4216.4 | 11298 | 3134.9 | 5658 | 7351.4 |
| hard | single | rows | trial | 3006.0 | 9460 | 2020.7 | 3602 | 5026.7 |

The fixed workspace includes the internal ring. RAM uses the same
definition as for plain play. Add the core and fixed workspace once
to include those parts of the player.

| Tune | Buffer | Build | Core (bytes) | Fixed (bytes) | Slot (bytes) | RAM (bytes) |
|---|---|---|---:|---:|---:|---:|
| airwolf | code | main | 52496 | 4892 | 686 | 14162 |
| airwolf | code | trial | 52496 | 4892 | 686 | 13124 |
| airwolf | code | compiled | 52496 | 4892 | 686 | 13124 |
| airwolf | rows | main | 58894 | 3120 | 272 | 14162 |
| airwolf | rows | trial | 58894 | 3120 | 272 | 13124 |
| nightrider | code | main | 52476 | 5036 | 704 | 21580 |
| nightrider | code | trial | 52476 | 5036 | 704 | 20019 |
| nightrider | code | compiled | 52476 | 5036 | 704 | 20019 |
| nightrider | rows | main | 60686 | 3120 | 272 | 21580 |
| nightrider | rows | trial | 60686 | 3120 | 272 | 20019 |
| hard | code | main | 52496 | 4892 | 686 | 49988 |
| hard | code | trial | 52496 | 4892 | 686 | 48639 |
| hard | code | compiled | 52496 | 4892 | 686 | 48639 |
| hard | rows | main | 58894 | 3120 | 272 | 49988 |
| hard | rows | trial | 58894 | 3120 | 272 | 48639 |

</details>

<details open>
<summary>Timer work and storage with code slots</summary>

Timer cycles cover all effects from the first timer to the register
steps, including calls within that interval. Scans count entries to
`ymxr_bmodel` over the tune. Padding is the unused space before
`ymxr_ref`. The two builds have the same core size, fixed workspace,
slot size and variable RAM for each tune.

| Tune | Build | Timer mean (cycles) | Scans | Padding (bytes) | Emitted (bytes) | Distinct (bytes) |
|---|---|---:|---:|---:|---:|---:|
| airwolf | trial | 890.8 | 0 | 1142 | 74486 | 4580 |
| airwolf | compiled | 620.5 | 0 | 668 | 74486 | 4580 |
| nightrider | trial | 677.3 | 1 | 1028 | 170114 | 9594 |
| nightrider | compiled | 471.5 | 1 | 878 | 170114 | 9594 |
| hard | trial | 1240.1 | 0 | 1208 | 89570 | 13426 |
| hard | compiled | 1019.6 | 0 | 770 | 89570 | 12170 |

A fragment is the sequence appended to the code slot by one timer in
one frame. Emitted sums all fragment lengths. Distinct counts each
byte sequence once across the three timers. The comparison includes
unused high bytes in immediate operands. These can differ between
builds even when the chip writes match.

The following means are cycles per frame. The scan comes before the
timer steps. The other columns measure parts of the timer steps.

| Tune | Build | Scheduled scan | Model routines | Slot writes |
|---|---|---:|---:|---:|
| airwolf | trial | 0.0 | 10.2 | 164.8 |
| airwolf | compiled | 0.0 | 10.2 | 136.9 |
| nightrider | trial | 0.1 | 3.4 | 79.3 |
| nightrider | compiled | 0.1 | 3.4 | 92.6 |
| hard | trial | 0.0 | 13.7 | 153.4 |
| hard | compiled | 0.0 | 13.7 | 149.0 |

The scan runs from `ymxr_bmodel` up to `ymxr_bmodeled`. The model
routines span `ymxr_mtakek` up to `ymxr_mpre` and `ymxr_bres` up to
`ymxr_bstop`. Slot writes count MOVE and CLR to `(a6)+`. Tests in
the caller, address calculations and the rest of the instruction
generation remain in the timer mean.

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
| Copy checks | trial | 124.1 |
| Copy checks | compiled | 124.1 |
| DTX | main | 473.9 |
| DTX | trial | 444.4 |
| DTX | compiled | 444.4 |
| Pitch changes | main | 503.7 |
| Pitch changes | trial | 503.7 |
| Pitch changes | compiled | 503.7 |
| Register block | main | 617.2 |
| Register block | trial | 499.8 |
| Register block | compiled | 499.8 |
| Ring and calls | main | 488.0 |
| Ring and calls | trial | 488.0 |
| Ring and calls | compiled | 488.0 |
| Timer steps | main | 1375.8 |
| Timer steps | trial | 1240.1 |
| Timer steps | compiled | 1019.6 |
| Voice preparation | main | 1276.7 |
| Voice preparation | trial | 504.3 |
| Voice preparation | compiled | 504.3 |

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
