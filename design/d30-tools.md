# Decision 17's warning in the tools (#473, 0.39.0)

The patch is `tools.patch`, `diff -ruN --exclude=target
--exclude=node_modules base tree` run in this folder. base is main at
ddf8122; the reference is the rig of `rig/`, the 68000 worktree at wip
c02b9ca, whose `test_ymxr.py` prints every read frame where `READS_DIR`
is set (that copy alone).

## What was built

| file | what it is |
|---|---|
| `src/main/java/org/ymxr/Ticked.java` | the model of the ticks, the warning's text, and the lengths of a frame of a file and of a program |
| `go/sndh/ticked.go` | the same model in Go, line for line |
| `Sndh.java`, `Prg.java`, `YmxsToSndh.java`, `YmxsToPrg.java` | the warning in `ymxr-sndh`, `ymxr-prg`, `ymxs-to-sndh` and `ymxs-to-prg` |
| `go/flags/flags.go`, `go/internal/cli/{ymxrsndh,ymxrprg,ymxstosndh,ymxstoprg}` | the same in the Go tools; `flags.Made` keeps the tune files and the options under the SNDH file |
| `src/test/java/org/ymxr/TickedTest.java`, `go/sndh/ticked_test.go` | the model against the rig's figures |
| `ParityTest.java` | the warning of the four tools in both trees |
| `ym/ticked/` | the probes p1 to p14 and the rig's twenty deferred cases as YMXS JSON, with a README |
| `doc/tools.md`, `doc/buffered.md`, `go/help/*.txt`, `Sndh.g`, `sndh.G` | the warning in the documents |

The file each tool writes is the same as without the warning, and the exit
is the same. The warning is a line on standard error, as YMXS's warnings
are:

```
ymxr-sndh: warning: tune 1: the buffered core's model of the ticks answers
reads of a select otherwise than the timer: Timer A in frames 1, 13, 25,
37, 49 and 245 more
```

(one line in the output), `tune N: ` where the file has several subtunes,
a timer after another joined by `; `, `frame F` for one frame, the first
five frames and `and N more` for the rest, frames from 0. `-silent` leaves
the lines, as it leaves YMXS's warnings.

## The model

The model plays each subtune twice, frame by frame, without a 68000.

- **The plain player's side** (`Plain`, `Timers`): the timers as SPEC.md 4
  and 5.1 define them, tick by tick, in the MFP model of the rig's
  `TickModel`: a timer's next tick in MFP cycles from the current play
  call as a float, a count written while the timer counts at its next
  tick, a control change that rescales the time to the next tick by the
  prescalers, a stopped timer that keeps its counter, the claims of the
  claim list at the end of the call, and a deferred start's switch at the
  tick that reads the last row, recorded with its cycles and the row the
  next tick reads.
- **The buffered core's side** (`Following`): each effect's record as
  `buffer.S` computes it: the start's mark (EMARK, EHEAD), the pass at the
  head of the advance (`ymxr_mfol`, `ymxr_mone`), the lists of recuts and
  their resolves (decisions 18 and 19: `ymxr_bres`, `ymxr_bxsel`,
  `ymxr_bxrun`, `ymxr_bfol`, `ymxr_brecut`), the deferred start's arming,
  its anchor and its switch (`ymxr_arm`, `ymxr_banchor`, `ymxr_pend`,
  `ymxr_mperf`), and every read of a select by the frame code: a recut, a
  remap, a sync's busy voices, copy from frame's read and test, a claim,
  and a start's write.
- **The comparison**: in each frame, the first access of the frame code to
  each select of an effect the tune has claimed, before the frame's play
  call. Where that access is a read and its select and the timer's control
  register differ in whether the timer counts, the model answers the read
  otherwise, a *mismatch* below. This is the definition of the rig's
  `-ticked` check.

The core is the one the tool writes: with the lookup where a subtune maps,
cuts or copies from frame, with the deferred start where a subtune defers
one, and its paths those the link keeps (`Link.blocks`), or every path
under `-carried`. The rig runs the cores as carried. On every tune of the
reference sets the linked core and the carried core give the same
mismatches.

The model runs 3,000 frames, the rig's run, or the first pass and one pass
of the loop where those are more. Past frame 3,000 no tune of the reference
sets has such a read: the corpus tunes over their full length have no read
of a select.

### Why it answers as the rig does

The model began as a Python prototype (`proto/`, outside the patch) read
against dumps of the rig: for each frame and effect, the select and the
mark at the head of the frame, the first access of the frame code, and the
reads the rig answers otherwise. The prototype and then both ports match
those dumps on every frame of every reference tune, with one exception
below. Three corrections came from the dumps, each in the deferred start:
the arming clears the mark (the switch replaces the halt) and adds 4 to
the count of pending switches; the switch happens at the next frame's
pass where the pending byte is $FF, which the frame after the arming sets
from $80 where the anchor is valid; and the halt of a switched source that
plays once is computed from the anchor, frame and cycles, with mark 4 on
the core with the lookup and 1 on the others. The probes p11 to p14 match
once the deferred start is read from bit 4 of the tune's effects, since
their dumps do not record the core.

## The timing convention and L

The convention is the rig's: play calls exactly L apart, the first at 0,
G 0, each timer's ticks at its nominal MFP period, and a tick due at the
instant of a play call after it. L is in 1 / 65,536 of an MFP cycle.

| tool and input | L of a subtune |
|---|---|
| `ymxr-sndh`, `ymxs-to-sndh` | L0, 2,457,600 × 65,536 / rate rounded down, which a host writing 0 gets (BINARIES.md 2.12) |
| a program, flags word bit 1 set (`-vbl`, a `!V` tag, `c` in FLAG) | the PAL VBL, 49,100 + 15,729 / 65,536 MFP cycles |
| a program of one rate from Timer C | the stub's field at 34, whole MFP cycles |
| a mixed-rate program | L0 of each subtune's rate (the stub writes 0) |
| a program with `-pal` | both the VBL's and the field at 34: a subtune's frames those at either |
| `ymxr-prg` on an SNDH file | no warning: the program has bound tunes, and the tools have no reader of a bound image back to rows; the tool that wrote the SNDH file warned at L0 |

The rig's `-ticked` run uses L0 unless `-hostc -lengthL` sets another, and
G 0 unless `-near` tests events near a frame's start. The files carry G of
102 or 506 for the near test of the 68000 core; the default `-ticked` run
and the model leave it out.

## The reference sets

Each dump's reads are those of one run; the rig plays each tune twice
(the advance once a frame, and two frames every other frame), and its
log counts both, twice the figures here. Every comparison is frame by
frame: select, mark, first access and the mismatches, Java
and Go each against the dumps.

| set | tunes | core | reads | mismatches | model |
|---|---|---|---|---|---|
| the kit, `-map -ticked` | 28 | lookup, and the deferred start for 22 | 43,624 | 0 | the same |
| the kit, on the cores the tools choose | 28 | plain for 17, deferred start for 1, lookup for 4, both for 6 | 43,624 | 0 | the same |
| the fix set (`s4impl/fix`), `-map -defer` | 20 | both | 5,875 | 0 | the same |
| the fix set, on the cores the tools choose | 20 | deferred start for 14, both for 6 | 5,875 | 0 | the same |
| the probes p1 to p14 | 14 | lookup, with the deferred start for p11 to p14 | 10,000 | 1,500: p1, p2, p5, p6 and p7 from frame 1 and p3 from frame 2, Timer A, every 12th frame | the same |
| z1 to z4 | 4 | lookup | 5,007 | 0 | the same |
| ym/test | 11 | as the tools choose | 0 | 0 | the same |
| the corpus, as `-corpus` spreads it | 40 | as the tools choose | 0 | 0 | the same |

At the PAL VBL's L, the L of a program that plays from the VBL, the rig
was run on the probes, the fix set and z1 to z4 with
`-length49100.2400054931640625` (`ref/runs4.sh`, L 3,217,833,329 in the
dumps): the same six probes from the same frames, 250 mismatches each,
and none on the others; both models match those 38 dumps frame by frame.
Timer C at 50 Hz and at 200 Hz counts L0 exactly (49,152 and 12,288 MFP
cycles), so a Timer C program of the reference sets has the SNDH file's
L.

The tools themselves, Go and Java, write a warning on p1, p2, p3, p5, p6
and p7 alone, with the rig's frames, and none on the kit, the fix set, z1
to z4, ym/test and the 40 corpus tunes.

### Where the rig and the model differ: z2 and z3 on the core with both

On the core with the lookup and the deferred start (`-map -defer`), the
rig fails z2 and z3 at wip c02b9ca (`ref/logs/zdefer.log`):

- z2: frame 3, effect 0, `recuts the model resolves, the halt in frame 13
  and the row 4294967281, and for 9 ticks the halt in frame 8`;
- z3: one mismatch, frame 3, effect 1, `the model's select
  6, and the timer's 0`.

The dumps have mark $10 on effects 0 and 1 at frame 3, after frame 2's
recuts joined the lists; on the core with the lookup alone the same frames
have mark 2, and both tunes pass. The model answers z3's read as the timer
does. The rig's check fails the tune, so this is a fault of the 68000
core with both paths in (or of the rig), not of the model: a warning of
the tools cannot follow a run that fails. The tools build z1 to z4 on the
core with the lookup alone, where the rig and the model agree. This is a
finding for the 68000 side.

## The choices measured

- **Linked or carried masks.** The tools' core is linked; the rig's is
  carried. Both give the same mismatches on every reference tune, so the
  model uses the core the file has.
- **Frames.** 3,000, or the first pass and one loop where longer. Frames
  past 3,000 leave the mismatches of the reference sets as they are; the
  bound covers a long tune whose loop starts late.
- **`-pal`.** A program that plays from either clock gets the frames of
  both lengths in one line.

## Tests

- `TickedTest` (Java) and `ticked_test.go` (Go), the same five tests: the
  kit's 28 tunes have the rig's reads, tune by tune, and 0 mismatches,
  with an empty warning list on the linked core; the twenty deferred cases
  have the rig's reads and 0 mismatches; p1 to p14 have the
  rig's reads and the rig's frames; the warning's text; an SNDH file warns
  on a buffered core alone.
- `ParityTest.theWarningOfTheTicksIsTheSameInBothTrees`: `ymxs-to-sndh`,
  `ymxs-to-prg` (plain, `-pal`, `-vbl -fill`), `ymxr-sndh` and `ymxr-prg`
  (plain and `-tc`) on p1 to p10 in both trees: the same bytes, exit and
  standard error, six warnings, the first one's text; and no warning on
  the core without the ring or on p11 to p14.
- `ym/ticked/*.json` rebuilds the tune files of `z2/tunes` and
  `s4impl/fix` byte for byte through `ymxs-to-ymxr`.

## Checks run

- `mvn -q test` in tree: exit 0; 503 tests, 0 failures, 107 skipped
  where the machine lacks a tool: 106 of `RigCallsTest` without
  `dtx-write` on the path, and the YMXS kit case of `ParityTest` without
  `../YMXS`. `TickedTest` 5 of 5, `ParityTest` 52 of 53 with the new case,
  `HouseStyleTest` and `BufferedDocTest` pass.
- `go test ./...` and `go vet ./...` in tree/go: every package ok, gofmt
  clean.
- `stylecheck.py base/STRUCK.md`: 0 hits on each file of the patch (the
  JSON aside) and on these notes; no em dash in either.
- The rig: the runs above, one at a time, `-j1` for the last ones.

## Documents

- tools.md 12.5, new: the warning of the ticks, the model, L0, the reads,
  the line's form.
- tools.md 13.1: L of a program; no warning around an SNDH file.
- tools.md 7.2: `ymxs-to-sndh` and `ymxs-to-prg` write it after the report.
- tools.md 17.1, the `-ticked` row: the tools' warning lists the same
  reads at the same L.
- buffered.md: the paragraph that left the warning to a later version, and
  the Tests table's `-ticked` row.
- The help of the four tools, under `-buffered`.
- `Sndh.g` and `sndh.G`: the sentence on decision 24 now points to the
  warning of decision 17.
- `Sndh.build` and `sndh.around`: the parameter `given`, a struck word,
  is `named`, so each changed file has no hit of the style check.

## Left for the user

- **`ymxr-prg` on an SNDH file** does not write a warning: it would need
  a reader of the bound images back to rows in both trees. A program at
  another L than L0 (`-vbl`, a Timer C field) can differ from the SNDH
  file's warning.
- **z2 and z3 on the core with both paths** fail the rig at c02b9ca (above).
- **G.** The model has G 0, as the default `-ticked` run; the near test of
  the 68000 core at the files' G of 102 and 506 is outside it.
- **Release notes.** RELEASES.md has no line for the warning yet.

# Decision 29 in the tools: a slot of each subtune's bytes

The core's init computes S, the bytes of the subtune's largest frame, and
divides the ring into slots of S (rig/68k/player/buffer.S, ymxr_bslot).
The tools carry the figures of S for each family of buffered cores,
compute S of each subtune as init does, and size a program's ring by the
largest S of the file's subtunes.

## What was built

- **The figures and the rule**, Java `Sndh` and Go `sndh`: the six terms
  of S (`SLOT_FRAME` 40, `SLOT_END` 42, `SLOT_SYNC` 76, `SLOT_CLAIMS` 52,
  `SLOT_COPY` 236, `SLOT_NEAR` 48; Go `SlotFrame` and the rest), the 16
  words of `ymxr_sbe` for each family (`Sndh.longest(flags)`,
  `sndh.Longest`), S of a subtune (`Sndh.slot(flags, effects, sync, g)`,
  `sndh.Slot`), S of subtune s of a file at the G a program writes
  (`Sndh.slot(bytes, core, s)`, `sndh.SlotOf`), and the largest S of a
  file (`Sndh.largestSlot`, `sndh.LargestSlot`).
- **The program's ring**, `Prg.filled` and `sndh.Filled`, used by
  `ymxr-prg` and `ymxs-to-prg`: 5 slots of the largest S without `-fill`
  and with `-fill`; `-fillNf` N + 1 slots of it; `-fillN` N bytes. The
  errors name that S: `-fillNf: N frames ahead are N + 1 slots of M
  bytes, ...` and `-fillB: the ring is L to 32766 bytes, two slots at
  least`, L two slots of the largest S. The report's `the key loop` row
  divides the ring by the largest S.
- **`ymxr-sndh`'s report** of a buffered core reads `slots of B bytes at
  most`, B `FRAME_MAX`, both trees.

The table has six columns, since the 32 buffered cores read as six
families: the raster monitor and callbacks leave the 16 words as they
are, and so do the ticks of a core without the lookup.

| core | `FRAME_MAX` | rows 0 to 7 | rows 8 to 15 |
|---|---|---|---|
| without the lookup | 600 | 86 | 96 |
| the deferred start | 632 | 86 98 86 98 86 98 86 98 | 96 104 96 104 96 104 96 104 |
| the lookup, PC-relative ticks | 1,116 | 98 98 98 98 156 156 156 156 | 108 108 108 108 166 166 166 166 |
| the lookup, absolute ticks | 1,188 | 104 104 104 104 174 174 174 174 | 114 114 114 114 184 184 184 184 |
| both, PC-relative ticks | 1,412 | 98 106 98 188 156 206 156 230 | 108 116 108 188 166 216 166 240 |
| both, absolute ticks | 1,508 | 104 112 104 206 174 230 174 254 | 114 122 114 206 184 240 184 264 |

`FRAME_MAX` of each family is S at its largest: four effects at row 15,
a sync, a claim list, copy from frame with the lookup in, and G other
than 0. A test reads this against the 32 cores of the tree.

## Tests

- `SlotTest` (Java, 4 tests):
  - `theSlotOfEachTuneOfTheKitIsTheRigs`: S of the 28 tunes of the kit on
    six cores at G 0, 102 and 506, 504 figures, against
    `ym/slots/kit.txt`, the rig's figures (test_ymxr.py, `slot_bytes`, on
    the rig's cores), from bytes 8 and 10 of each bound tune.
  - `theFiguresOfEachBufferedCoreAreTheCores`: each of the 32 buffered
    cores assembled with rmac and a listing, as `ReachTest` does: the 16
    words at `ymxr_sbe` and the equates `SB_FRAME`, `SB_END`, `SB_SYNC`,
    `SB_CLAIMS`, `FX_COPY`, `FX_NEAR` against the tools' figures. The
    sources are `68k`, or the folder of `YMXR_SLOTS_68K`; a source
    without `ymxr_sbe` skips the test, so on the tree's `68k` (main) it
    skips, and with `YMXR_SLOTS_68K=$W/tools/rig/68k` it runs and passes
    (32 cores, 14 s).
  - `binariesMdDefinesTheSlotOfTheTools`: the five steps of S in
    BINARIES.md 2.12 carry the tools' terms, and its table is
    `Sndh.longest`, row by row and column by column.
  - `frameMaxIsTheLargestSlot`: `FRAME_MAX` in the descriptor of each of
    the 32 buffered cores of the tree is `Sndh.slot` at its largest.
- Go: `TestTheSlotOfEachTuneOfTheKitIsTheRigs` (the same fixture),
  `TestARingIsFiveSlotsOfTheLargestSlot` (chambers at G 0, 42 bytes, and
  counted at G 102, 432 bytes: a ring of 5 times 432), and
  `TestAProgramOnABufferedCoreFillsARing` now sizes by the largest S.
- `ParityTest.aRingOfFramesIsTheSameInBothTrees` sizes its five slots,
  the -fill flags and the errors by the largest S, and checks it is under
  `FRAME_MAX`.

## Checks run

| check | result |
|---|---|
| the 32 buffered cores of rig/68k, assembled with rmac: `ymxr_sbe` and the six equates | six families, the table above; `FRAME_MAX` 600, 632, 1,116, 1,188, 1,412, 1,508 |
| the rig's `slot_bytes` on the rig's cores, 28 tunes, 6 families, G 0, 102, 506 | 504 figures, written to `ym/slots/kit.txt` |
| `kit.txt` at G 0 against init's slot in the memory pass's runs (`$W/mem/logs/bound-frames-{map,mapabs,plain}.log`) | 74 lines, 0 differences; each largest frame within its slot |
| the ring of each tool, 28 tunes, `-buffered` with and without `-abs`, no `-fill`, `-fill1f` and `-fill9f`: N + 1 times the rig's S at the program's G | Go 168 programs, 0 differences; Java 168, 0 differences, output the same as Go's |
| `SlotTest`, `BufferedDocTest`, `HouseStyleTest` and `BinariesTest` with `YMXR_SLOTS_68K` at rig/68k | 80 tests, 0 failures, 0 skipped |
| `mvn -q test` | exit 0: 507 tests, 0 failures, 108 skipped (106 `RigCallsTest` without dtx-write, 1 `ParityTest` without the YMXS kit, 1 `SlotTest` on main's 68k) |
| `go test ./...`, `go vet ./...`, `gofmt -l` | all ok |
| style check of each changed file | 0 hits |

The rig's `-advance` sizes its ring as (frames + 1) times `slot_bytes`
at its G and asserts that init's first slot is that S; the tools' rule is
the same with the subtune's G. The rig at c02b9ca has no `-ring` mode;
main's `-ring` passes `-fill` and `-fill1f`, which now follow from S.

## Documents

- BINARIES.md 2.12: the header's field at 4 in S; init without a ring
  uses two slots of S within the workspace's 2 `FRAME_MAX`; a slot is S
  bytes, at a multiple of S; S's five steps and the table of the longest
  path of an effect (16 rows, six columns); `FRAME_MAX`, at 36 or 40 of
  the descriptor, is the largest S (this replaces the line at the end of
  2.12). 2.2's field at 36: the bytes of the largest slot.
- BINARIES.md 4.11: the stub's field at 30 is 5 slots of the largest S,
  each subtune at its G, or the ring `-fill` sets; the two `-fill` errors
  name the largest S.
- buffered.md: the descriptor's `FRAME_MAX` is the largest slot; the
  header table's two slots of S; init divides into slots of S, and what S
  follows from; N + 1 slots of S; the workspace's two slots of S; a
  program's five slots of the largest S; the Tests table's `-advance` row.
- tools.md: 12 (ymxr-sndh's report, `slots of B bytes at most`); 13.1 (5
  slots of the largest S, N + 1 slots of S, the error's M); 13.3 (the
  report's M); 17.1, the `-ring` row (`-fill1f`, two slots of the largest
  S) and the `-advance` row (init's slot S, each frame within a slot).
- The help of `ymxr-prg` and `ymxs-to-prg`: `-fillNf` is N + 1 slots, each
  the bytes of the largest frame of the subtunes.

## Left for the user

- **The order of the merge.** The tree's `68k` is main's: its init divides
  the ring by `FRAME_MAX`. A program the patched tools write on main's
  core has a ring of 5 S, under two slots of `FRAME_MAX` for most tunes,
  and init reports -1. The tools' change goes in with the 68k of decision
  29, not before it. The rig's `YMXR_sndh.S` and `YMXR_prg.S` at c02b9ca
  lack main's descriptor field of `FRAME_MAX` and the stub's ring, so the
  68k merge reconciles the two.
- **The figures in the core or in the tools.** The tools carry a table,
  checked against the core by `SlotTest` where `YMXR_SLOTS_68K` names
  the 68k of decision 29; once that 68k is the tree's, the test runs
  without the variable. A descriptor field with the address of
  `ymxr_sbe` would let a tool read the words from the core.
- **The report of ymxr-sndh** now reads `slots of B bytes at most`; the
  other choice is to drop the figure.
