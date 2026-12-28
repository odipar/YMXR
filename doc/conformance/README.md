# Check a tune reader

**1. What it is for.** This kit tests a program that reads `.ymxr`
files. Your reader writes a record of each tune in the kit, and that
must be equal to the reference, byte for byte. Each [tune](tunes) is a
`.ymxr` file with a `.rows` file, which is its table without packing.
The table counts the lines of all records, with their first lines.

| Kit | Tunes | Entries |
|---|---:|---:|
| Total | 33 | 19,166 |

**2. Coverage.** The record is defined in section 7 of
[SPEC.md](../SPEC.md), which builds on the [YMXS
specification](https://github.com/odipar/YMXS/blob/main/doc/SPEC.md).
Use both in the versions of the kit: the `SPEC.md` of the same release,
and YMXS as in [the table of
dependencies](../tools.md#19-the-two-trees). The record has the register
writes and the effect columns of each frame (R2.4). It does not have
ticks. For those there is a test of a player, in section 7 below.

**3. The files.**

| file | what it is |
|---|---|
| [TASK.md](TASK.md) | Instructions, version, rate, column count and lines per file |
| `tunes/X.ymxr` | the tune file of tune `X` |
| `tunes/X.rows` | DTX0 table (DTX, SPEC.md 2.1). See [layout](TASK.md). Empty for `wrong-version`. |
| `X.jsonl` | the reference record of tune `X`, outside the kit: `MANIFEST.txt` records its sha256 and bytes |
| `MANIFEST.txt` | `# sha256  bytes  file`, then a line each for `tunes/X.ymxr`, `tunes/X.rows` and `X.jsonl` of every tune |
| [SOURCES.md](SOURCES.md) | Inputs, credits, flags, byte counts, first 16 SHA256 digits and coverage |

Seven `ym/test` dumps yield nine tunes. Five published dumps credit
Jochen Hippel, Mad Max and Scavenger. One provides both `circus` and
`plays-once`, and one both `turrican-2` and `turrican-2-dtx7`. The table
of `turrican-2-dtx7` is DTX7, and those of the other tunes are DTX3. The
two built dumps are `preempt` and `retune`. Published music belongs to
the composers. LICENSE excludes it. Use kit copies only for the
exercise.

The tunes from `fine-zero` to `deferred` in [SOURCES.md](SOURCES.md) and
those from `pitch` to `pitch-deferred` were built for the kit, column by
column. Those from `mapped` to `claims` were converted by `ymxs-to-ymxr`.
The tunes `cut` and `cuts` have the rows of `doc/tunes/cut.json` of YMXS
and of `cuts.json` in its kit, with another title. `claims` is
`claims.json` of that kit, and `sync-targets` is its `sync.json` with the
identity and prescaler 10 on A and C.

**4. Independent implementation.** The kit is also a test of the
specification: can somebody write a reader from the documents alone? For
that you need an implementer who has not seen the three repositories,
nor any implementation of YMXR, YMXS, DTX or ST4.

1. Make a directory for each implementer, with `TASK.md`, `tunes/`,
   `../SPEC.md`, and the YMXS specification as `YMXS-SPEC.md`. Leave out
   the manifest, the sources and the reference records.
2. Tell the implementer which directories have YMXR, YMXS and DTX, since
   these are excluded (rule 2 of the task). What the implementer has
   already read goes in `READ.md`.
3. Collect `decode.py`, `READ.md` and `NOTES.md`.
4. For each tune X and line count L in the task, run
   `python3 decode.py tunes/X.ymxr tunes/X.rows L`. Compare the output
   with `bin/ymxr-trace -silent < tunes/X.ymxr` or the SHA256 and byte
   count for `X.jsonl` in `MANIFEST.txt`. For `wrong-version` the
   reference tool exits 1 with empty output.

**5. Pass criteria.** Every byte matches, also in the empty record.
`READ.md` lists only documents. Every entry in `NOTES.md` is marked
*leaves output as it is*. An entry marked *decides output* is an
assumption that the specification should have made unnecessary, so the
run fails even if the bytes match.

**Can matching output still fail?** Yes. All readers below used only the
documents, and matched every byte, also in the empty record of
`wrong-version`. But only run 10 did so without an assumption that
decides the output.

<details>
<summary>Independent reader results</summary>

Every run had a new implementer, and a specification with the
corrections from the runs before it. The [full reports][history] have
the original clauses and the corrections.

[history]: https://github.com/odipar/YMXR/blob/8cf41017d08e74f80a1954389c3e2ada1c1fe2c1/doc/conformance/README.md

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

**Which mistakes affect output?** These figures refer to the kits
and format versions used for the runs.

- **Versions.** In run 1 (177 lines of `decode.py`), accepting only
  version 3 would drop 290 lines from two version 4 records.
- **Stride.** For R = 5, `dtx-write` reported DTX1 sizes of 21, 27 and
  33 bytes for C = 1, 2 and 3. Payload is `(C - 1) × align(R) + R`. Reading
  `voices.ymxr` source 2 contiguously yields `[4,9,14,19,152,0,15,12,10,8]`
  instead of `[4,15,9,12,14,10,19,8,152,6]`. Tick order for source 1
  is 0, 2, 1. Report in column order.
- **Source rows.** Flatten C × R values. Nested lists changed three
  records. Index bits 30 to 0 encode byte offsets. Omit bit 31
  (counted in version 5 onward, clear in 3 and 4) from reports.
  Version 4 `envelope` has two marked sources on target 20. In
  versions 4 and 5, R12 spans 0 to 127 before the last tick, which
  also writes bit 7. Counted envelope sources (version 6 onward)
  cover R12 values 0 to 255 (periods 0 to 65,535).
- **Offsets.** Counting longs instead of bytes placed a source at
  6,352 in the 1,756-byte `counted.ymxr`.
- **Registers.** In nine tunes 872 rows had column 13 unset with
  bit 6 or 5 set. Keeping bits 6 to 0 changed twelve rows in five
  tunes (`chambers` row 0, `$EA` yields 10 instead of 106).
- **Effects.** Stops cleared 228 source numbers in 1 to 127. In
  3,574 starts the target was unset. In `synergy.ymxr`, 1,685 starts
  omitted control. Stripping bit 7 changed 3,368 counts
  above 127 in six tunes. Ignoring the control set bit changed 8,322
  entries in eight tunes.
- **`four-timers`.** Three rows mark nonzero bytes. Twelve store
  unset data, including `$07` in unset control. Row 8 reports `{}`.
  Reading raw bytes adds two registers and an effect. Rows 34 and 42
  distinguish bits 6 and 5. Stopping at the early marker in source 2
  reports 2 of 40 values. Row 30 sets R8, R9 and R10 while starting
  effects on them (rule 1(a)).
- **Drums.** Count 0 means 256. `ConversionTest` covers 256 frames.
  All starts imported from 543 dumps used 1 to 255.

Run 9 measured the effect of alternate interpretations.

| Interpretation changed | Lines |
|---|---:|
| Bit 7 in a full-byte column | 10,966 |
| Effects in `e` | 4,150 |
| Marking bit on an unset column | 1,741 |
| Each of five other cases | 2 to 8 |

The 254-line reader in run 10 agreed on every entry with a second
checker based on tables 1.1.2, 1.1.3, 1.9.1 and 7.3.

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
