# Check a tune reader

**1.** Each [tune](tunes) has a `.ymxr` file and a `.rows` file.
Counts include the first line of each record.

| Kit | Tunes | Entries |
|---|---:|---:|
| Total | 29 | 19,291 |

**2. Coverage.** Implement [SPEC.md](../SPEC.md) section 7 using
that document and the [YMXS specification](https://github.com/odipar/YMXS/blob/main/doc/SPEC.md).
Record each frame's register writes and effect columns (R2.4).
The record excludes ticks. Section 7 below describes the separate
player check.

**3. The files.**

| file | what it is |
|---|---|
| [TASK.md](TASK.md) | Instructions, version, rate, column count and lines per file |
| `tunes/X.ymxr` | the tune file of tune `X` |
| `tunes/X.rows` | DTX0 table (DTX, SPEC.md 2.1). See [layout](TASK.md). Empty for `wrong-version`. |
| `X.jsonl` | the reference record of tune `X`, outside the kit: `MANIFEST.txt` records its sha256 and bytes |
| `MANIFEST.txt` | `# sha256  bytes  file`, then a line each for `tunes/X.ymxr`, `tunes/X.rows` and `X.jsonl` of every tune |
| [SOURCES.md](SOURCES.md) | Inputs, credits, flags, byte counts, first 16 SHA256 digits and coverage |

Eight `ym/test` dumps yield nine tunes. Six published dumps credit Jochen
Hippel, Mad Max and Scavenger. One provides both `circus` and
`plays-once`. The two built dumps are `preempt` and `retune`. Published
music belongs to the composers. LICENSE excludes it. Use kit copies only
for the exercise.

The built columns run from `four-timers` through `deferred` in
[SOURCES.md](SOURCES.md). From `mapped` through `claims`, the kit
uses the `ymxs-to-ymxr` schema. Inputs include YMXS `doc/tunes/cut.json`
and the kit files `cuts.json`, `sync.json` (identity and prescaler 10
on A and C for `sync-targets`) and `claims.json`.

**4. Independent implementation.** Choose implementers unfamiliar
with the three repositories and with implementations of YMXR, YMXS,
DTX and ST4.

1. Prepare a separate directory for each implementer. Copy `TASK.md`,
   `tunes/`, `../SPEC.md` and the YMXS specification. Name the last
   file `YMXS-SPEC.md`. Withhold the manifest, sources and references.
2. Identify the excluded YMXR, YMXS and DTX checkout paths (task
   rule 2). Record any material already read in `READ.md`.
3. Collect `decode.py`, `READ.md` and `NOTES.md`.
4. For each tune X and line count L in the task, run
   `python3 decode.py tunes/X.ymxr tunes/X.rows L`. Compare the output
   with `bin/ymxr-trace -silent < tunes/X.ymxr` or the SHA256 and byte
   count for `X.jsonl` in `MANIFEST.txt`. For `wrong-version` the
   reference tool exits 1 with empty output.

**5. Pass criteria.** Match every byte, including the empty record.
`READ.md` must list only documents. Each `NOTES.md` entry must be
marked *leaves output as it is*. An assumption marked *decides output*
fails even when the bytes match.

**Can matching output still fail?** Yes. On 2026-09-18 all 13 records
matched, but seven assumptions affected output. The tenth run passed on a
later 15-tune kit.

<details>
<summary>Ten historical runs and the resulting specification changes</summary>

Each run used a new implementer and the preceding corrections.
All records matched byte for byte, including empty `wrong-version`.
The reported reading lists contained only documents. A nonzero
*decides output* count failed rule 3.

| Run | Date | Tunes | Notes | Decides output |
|---|---|---:|---:|---:|
| 1 | 2026-09-18 | 13 | 18 | 7 |
| 2 | 2026-09-18 | 13 | 24 | 9 |
| 3 | 2026-09-18 | 13 | 17 | 8 |
| 4 | 2026-09-18 | 14 | 10 | 1 |
| 5 | 2026-09-19 | 15 | 20 | 7 |
| 6 | 2026-09-19 | 15 | 17 | 7 |
| 7 | 2026-09-19 | 15 | 26 | 14 |
| 8 | 2026-09-19 | 15 | 11 | 3 |
| 9 | 2026-09-19 | 15 | 21 | 8 |
| 10 | 2026-09-29 | 15 | 15 | 0 |

**5.1** The 177-line `decode.py` led to six clause changes.

- 4.1 step 1 accepted only version 3, contradicting 3.3.5 (3 and 4).
  Following it would erase 290 lines from two version 4 records.
  This was the only defect.
- 3.1.3 now defines stride locally. The kit excluded the DTX spec.
  Assuming stride R left a nonzero byte where 3.3.1 required zero.
- 3.1.2 had assumed C = 1 and R payload bytes even for wider sources.
- 7.2 reports header RR for `repeat`. YMXS, SPEC.md 7.3 uses `null`
  for play once.
- 7.3 used “stop” for both `source` = 0 and a stopped timer (4.3
  step 1). Step 4 also left open whether to keep count 0. Only
  `four-timers` row 42 exercised both cases.

The seventh question concerned register width. The mask in 7.3
already resolved it.

**5.2** All six corrections applied. Two choices remained open and
seven needed two clauses. Three changes followed.

- The first fix added a spurious byte for odd R. At R = 5,
  `dtx-write` reported DTX1 sizes 21, 27 and 33 for C = 1, 2 and 3.
  The last column needs no padding. Replace C × align(R) with
  (C - 1) × align(R) + R in 3.1.2.
- 4.3 step 4 now defines the kept count on every row in one condition,
  including rows without count writes (7.3).
- `TASK.md` 2 counts `<lines>` including the header. Frame counts in
  7.4 exclude that line.

**5.3** Two ambiguities remained after earlier corrections.

- 7.2 reports source values in column order. Tick order puts the marker
  last (2.1.1), yielding 0, 2, 1 for `voices` source 1.
- The 3.3.4 error line goes outside the empty record (7.4).

The third choice changed bytes but needed no edit. Report writes even
when the value is unchanged (1.1.1, 4.4, 7.3).

**5.4** Added `counted`. The reader handled version 5, index bit 31,
DTX1 tables before the image and counted sources on six targets.

- 7.3 now specifies 0 on a source-column stop. The two exceptions
  preserving a source number had suggested otherwise. In 228 rows a
  zero replaced a number from 1 to 127.
- 3.1.1 uses bits 30 to 0 for offsets in every version. Bit 31 marks
  counted sources and stays clear in versions 3 and 4 (3.1.6).

**5.5** Added `envelope-counted`. The reader handled version 6,
multi-column counted sources and `setR7` bits 7 and 6 (rule 2(f)).
Seven passages changed.

1. Offsets count bytes from file start. Long alignment means divisible
   by 4. Counting longs placed the first source at byte 6,352 in the
   1,756-byte `counted.ymxr`.
2. 3.1.2 now locates row n of column i without the external DTX rule
   in 3.1.3. Reading `voices.ymxr` source 2 as contiguous rows yields
   `[4,9,14,19,152,0,15,12,10,8]` instead of `[4,15,9,12,14,10,19,8,152,6]`.
3. 1.1.2 now lists the conditions from 1.1.4 for all nine marking
   bits. Five apply every row, four only with control set. In nine
   tunes 872 rows leave column 13 unset with bit 6 or 5 set.
4. 1.9.1 reads counts from 0 to 255. Applying 1.1.1 to strip bit 7
   would change 3,368 counts above 127 in six tunes.
5. 7.3 kept one definition of `e`. Include effects with target, source
   or control set or a nonzero count column.
6. 7.3 reports four kept values. In 3,574 starts target is unset.
   In `synergy.ymxr` 1,685 starts omit control. Register width masks
   out marking bits (1.1.2).
7. 7.4 sends file errors to a separate stream for `wrong-version.ymxr`.

Also, 8.3 reserves RR > R for both source and tune tables (3.3.3).

**5.6** The reader separated the 3.3.4 error stream and resolved all
seven cross-clause questions correctly. Five concerned section 7.

1. A marking bit marks only zero (1.1.2, 1.1.3). Three `four-timers`
   rows mark nonzero bytes.
2. 7.3 masks the byte to register width. Keeping bits 6 to 0 changes
   twelve rows in five tunes. In `chambers` row 0, column 13 contains
   `$EA`. Report 10 instead of 106.
3. Omit unset registers from `w` (1.1.1, 4.4, 7.3). Twelve rows of
   `four-timers` store data in unset columns. Row 8 reports `{}`.
   Using byte values alone adds two registers and an effect.
4. 7.2 flattens `rows` to C × R integers. Nested lists change three
   records.
5. Define align(R) beside the column offset in 3.1.2 and cite it
   from 3.1.3.
6. Report every source row (7.2). Stopping at the first marker
   (3.2.2) yields 2 of 40 values for `four-timers` source 2.
7. Report counted and marked sources alike. Omit index bit 31 (7.2).

Three further edits clarified R7 port directions in bits 7 and 6
(2.1.2, 4.4, 1.4.2, rule 2(f)), initial kept source alongside target,
select and count (4.1 step 4, 7.3), and host choice of error stream
(7.4). `TASK.md` 4 dropped two duplicate rules and the claim that
every tune satisfies SPEC.md 6. Section 6.4 flags the early marker
in `four-timers` source 2.

**5.7** Without those two task rules, the run exposed the first
contradiction since 5.1 and prompted four further edits.

- Rule 2(e) and 2.1.3 required counted `setEnvelope` sources in
  all versions. Section 2.1.4 permits marked sources in 4 and 5.
  `envelope` has two on target 20 in version 4. Specify version 6
  for the counted writer.
- Counted R12 spans 0 to 255 (period 0 to 65,535). Marked R12 spans
  0 to 127 (2.1.3).
- Read select bits 2 to 0 only with control set (1.1.1, 1.9.2,
  1.9.3). Twelve `four-timers` rows have `$07` in unset control.
  Ignoring the set bit changes 8,322 entries across eight tunes.
- 7.2 includes RR = R (3.1.4). Move the YMXS `null` comparison to a note.
- 7.3 checks control first. If unset, `timer` and `place` are `false`.

Two cautions remain. Use the row n, column i offset in 3.1.2.
`align(R)` is the stride and `(C - 1) × align(R) + R` the total
payload. In 3.3.4 report the first applicable error. Three of eleven
checks need the original DTX2 table in place of the rows file
from `TASK.md` 3. None occurs in the kit.

**5.8** Two of the three disputed clauses had changed in 5.7.

- 7.3 reports `true` for `timer` on bit 6 and `place` on bit 5
  when control is set. Both are 1 in 7.5. Reversing them changes
  `four-timers` rows 34 and 42, each with one bit set.
- 7.2 specifies the stride from 3.1.2. Reading C × R adjacent bytes
  corrupts `voices` source 2.
- 7.4 requires 0 bytes on the record stream for file errors. Use a
  separate stream for the diagnostic even if the task names only one.

Two other corrections followed. For digidrum end rows both specs
(6.4) and implementations now use counted(C), 256 at C = 0 (1.9.1).
YMXR and both implementations previously used C directly.
`ConversionTest` checks 256 frames' worth. This affects hand-written
structures. All starts in 543 dumps imported with `ym-to-ymxs` used
1 to 255. Section 3.3.4 now cites DTX, SPEC.md 2.3 for the header
needed by the three table checks.

Section 6 here and `TASK.md` 4 also identify the early marker and
`four-timers` repeat row 30. It sets R8, R9 and R10 while starting
effects on them, violating rule 1(a) (6.4).

**5.9** The reader applied all eight rules and all three corrections
from 5.8. Trying each alternative changed these line counts.

| Interpretation changed | Lines |
|---|---:|
| Bit 7 in a full-byte column | 10,966 |
| Effects in `e` | 4,150 |
| Marking bit on an unset column | 1,741 |
| Each of five other cases | 2 to 8 |

Five edits put rules at the point of use.

- 7.4 reserves one stream for the record alone.
- 3.3.4 checks errors in table order, ascending N in the five
  conditions involving a source number.
- 7.3 selects `e` by the four column set conditions, equivalent to
  the earlier nonzero count test under 1.1 and 1.1.3.
- 4.5 lists all four values preserved at wrap (4.1 step 4, 7.3).
- 7.3 includes an active effect's register in `w` if the row sets
  it, even in violation of rule 1(a) as in `four-timers` row 30.

**5.10** The 254-line reader passed. A second checker based on
tables 1.1.2, 1.1.3, 1.9.1 and 7.3 agreed on every entry.

Two clarifications left output unchanged.

- Clauses 1.1.1 and 1.1.4 implied all flags applied on every row. Under
  1.1.2 and 1.9.1 control bit 4 applies only when control is set. Both
  clauses now distinguish unconditional flags.
- Under 3.1.3, source width C must match the target. This is writer rule
  2(b), outside the file errors in 3.3.4.

</details>

<a id="mapped-transformations"></a>

**6. Tune coverage.** See [cases by tune](SOURCES.md) and
[the four timers in `mapped`](SOURCES.md#mapped-transformations).

**7. Kit checks.**

1. `ConformanceTest` checks source metadata, headers and line counts.
   Under `mvn test` it also rebuilds the tunes and compares the files
   and manifest byte for byte. It writes missing tune and rows files
   and saves differences in `SOURCES.generated.md` or
   `MANIFEST.generated.txt`.
2. The reference is the record of `bin/ymxr-trace` (SPEC.md 7).
3. `68k/test/emu/test_ymxr.py -kit` plays every tune but `wrong-version`
   on the 68000 player and requires the player's frames, the rig's model
   of section 4 and the reference to agree.
4. `ConformanceTest` replays every tune converted from a dump against the
   dump through `ymxr-check` at its options.
