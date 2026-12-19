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

- 4.1 step 1 read "a version other than 3" where 3.3.5 reads 3 and 4, so
  a reader following it wrote an empty record for both version 4 tunes,
  290 lines. That clause was the one defect of the run.
- 3.1.3 named DTX's SPEC.md for the stride of a source's columns, a
  document the kit leaves out, so the implementer recovered the stride
  from the files: at a stride of R the table of one source leaves a byte
  3.3.1 requires to be 0. 3.1.3 defines the stride now.
- 3.1.2's header table read C as 1 and its payload as R bytes, the
  layout of a source of one column, against 3.1.3.
- 7.2's `repeat` is the RR of the header, and the record of the
  structure writes `null` for the same key on a source that plays once
  (YMXS, SPEC.md 7.3).
- 7.3's `source` read "the last start or stop", where a stop is a source
  column set to 0 in the Terms and stopping the timer in 4.3 step 1, and
  4.3 step 4's "write it and keep it" read as keeping a count of 0. Row
  42 of `four-timers` is the one row of the kit under both.

The seventh entry read 7.3's mask of a register's width as
underspecified, where the clause defines it; that clause is.

**5.2** Two choices remained open. Seven required reading two clauses
together. The reader applied all six corrections from 5.1.

Three clauses changed for it.

- 3.1.2's payload row, which 5.1 had written as C times align(R), is a
  byte too long for an odd R: `dtx-write` reports a DTX1 table of 21, 27
  and 33 bytes for C of 1, 2 and 3 at R = 5, so the last column of a
  table has no padding after it and the payload is (C - 1) times
  align(R) plus R. The run caught a defect the fix of the first run had
  put there.
- 4.3 step 4 said what the kept count becomes on a row that writes one
  and left the rest to the reader, while 7.3 reports the kept count on
  every row. The step covers every row now, in one condition rather than
  two branches.
- `TASK.md` 2 asked for "at most `<lines>` lines" without saying whether
  the figure counts the lines or the frames of 7.4, which differ by the
  first line. It says the lines.

**5.3** The reader applied the earlier corrections. Two clauses still
allowed competing interpretations.

- 7.2 fixed the rows of a source by row and left the order inside a row
  to inference, where 2.1.1 defines another order for the same bytes: a
  tick writes the columns with the marker's column last. A reader
  following the tick reports the columns of `voices` source 1 as 0, 2, 1.
  7.2 names column order and says which of the two it is.
- 7.4 read that the record of a file with an error of 3.3.4 is empty,
  while 3.3.4 has a reader report a line for that error, and where the
  line appears was left open. It is outside the record.

The third entry that changed bytes was whether a row setting a column to
the value the register keeps is reported, which 1.1.1 allows and 7.3
reports through 4.4; the reading that passes is the one the clauses have,
and they remain.

**5.4** The kit added `counted`. The reader handled version 5, index
bit 31, DTX1 tables before the image and counted sources on all six
targets. Two clauses changed.

- 7.3 defined `source` as the number the last row set the column to and
  then named two events that leave it as it is, neither of them a stop
  through the source column. The rule covers that stop, since the number
  the row sets is 0, and the two exceptions invite the reading that a
  stop keeps the number of the source it stopped: 228 rows of these tunes
  set the source column to 0 over an earlier 1 to 127. The clause names
  the stop now.
- 3.1.1 reads an index entry as bits 30 to 0 the offset and bit 31 the
  mark of a counted source, where a reader of a version 3 or 4 file could
  read the four bytes as one offset, since 3.1.6 keeps bit 31 at 0 there.
  The clause reads "whichever the version" now.

**5.5** The kit added `envelope-counted`. The reader handled version
6, counted sources of several columns and bits 7 and 6 of counted
`setR7` sources (rule 2(f)). Seven passages changed.

- The Conventions read "an offset counts from the first byte of the file,
  and an offset *on a long* divides by 4", where "divides by 4" reads as
  a unit as well as an alignment and no clause fixes the unit of a source
  index entry. A unit of longs puts the first source of `counted.ymxr` at
  byte 6,352 of a 1,756-byte file. An offset counts bytes now, and one on
  a long is a multiple of 4.
- 3.1.2's row-layout cell gave the size of a source's rows and left where
  a column begins to 3.1.3, which cites DTX's SPEC.md for the stride, a
  document outside the exercise. The cell has the offset of row n of
  column i now. Read row by row, source 2 of `voices.ymxr` reports
  `[4,9,14,19,152,0,15,12,10,8]` for `[4,15,9,12,14,10,19,8,152,6]`.
- 1.1.2's table assigned the nine marking bits and 1.1.4 alone said that
  five of them are read on every row and four where the row sets the
  control column. The table has the condition a row now, and 1.1.4 reads
  it off the table. 872 rows of nine tunes leave column 13 unset with bit
  6 or bit 5 at 1.
- 1.9.1 read "the count column is the count, the byte written to the
  timer's data register", where a reader carrying the set bit of 1.1.1
  across reports bits 6 to 0. The clause reads 0 to 255 now, as 3,368
  count columns of six tunes are above 127.
- 7.3 defined the effects of `e` twice, as "the effects the row sets a
  column of" and as those whose target, source or control column is set
  or whose count column is other than 0. The second is alone now.
- 7.3's four numbers read as the row's four columns, each being the kept
  value: 3,574 starts leave the target column unset and 1,685 starts in
  `synergy.ymxr` leave the control column unset. The clause defines the
  four as kept values before it reads them one by one, and a Note records
  that the width of a register column drops the marking bits of 1.1.2.
- 7.4 put the line of an error of the file "outside the record" without
  saying where it goes, which decides the output of `wrong-version.ymxr`
  on one stream. A reader that writes the record to a stream writes that
  line to another.

8.3 changed beside them: it left a source whose RR is above R to a later
version and left a tune's table with RR above R unnamed, where 3.3.3
defines that RR as the repeat row or R. It names both now.

**5.6** The reader wrote the 3.3.4 line to a separate stream. All
seven disputed rules spanned clauses. Five cited section 7. The
reader applied all seven correctly. Seven passages changed.

- 1.1.2's table reads as though the marking bit were the set bit of the
  column beside it, which 1.1.3 defines otherwise: three rows of
  `four-timers` mark a byte other than 0. The clause reads that the bit
  marks a 0 alone.
- 7.3 read "bits 6 to 0 masked to the register's width", where the two
  readings part on the twelve rows of five tunes that set a column with a
  marking bit in it: `chambers` row 0 has column 13 at `$EA`, which the
  width reports as 10 and bits 6 to 0 as 106. The rule reads the byte
  masked to the width.
- 7.3 read the keys of `w` off 4.4 and left a column the row leaves unset
  to 1.1.1 by way of that clause. Twelve rows of `four-timers` write a
  value into an unset column, and row 8 reports `{}` where a reader keyed
  on the byte reports two registers and an effect. The clause reads that
  such a register is absent.
- 7.2 gave `rows` an order and left its shape to the count in the sentence
  after it, so a list of rows read as well as one flat list: three records
  of the kit differ between the two. `rows` is one list of C times R
  integers now.
- 3.1.2's offset of row n of column i reads align(R), which 3.1.3 defined
  a clause later. The definition is beside the offset now and 3.1.3
  cites it.
- 7.2 left what a reader does with a source whose bit 7 is before its
  last row, which a reader following 3.2.2 cuts at the first marker:
  source 2 of `four-timers` reads 2 values in place of 40. 7.2 reads
  every row of the table.
- 7.2 left whether the mark of a counted source reaches the record. A
  counted source and a marked one report alike now, and bit 31 of an
  index entry is absent from it.

Three clauses changed beside them. 2.1.2 named R7 among the registers
that read every bit of their byte while 4.4 reads R7 as six, which 1.4.2
and rule 2(f) reconcile: the clause reads the two ports' directions in
bits 7 and 6. 4.1 step 4 set the kept target, select and count of an
effect and left the kept source, which 7.3 reports from the first frame.
7.4 read that the line of an error of the file goes to another stream and
left which to the reader; the host names it.

`TASK.md` 4 read that every tune satisfies SPEC.md 6, where source 2 of
`four-timers` is the condition 6.4 reports, and it repeated two rules of
SPEC.md that the clauses above now define: it describes the tunes and
leaves the rules to the documents.

**5.7** `TASK.md` omitted the two rules moved into SPEC.md in 5.6.
This run exposed the first contradiction since 5.1. Four other
passages changed.

- Rule 2(e) read "A source on `setEnvelope` is counted, so both its
  columns are whole bytes", and 2.1.3 read the same flat, while 2.1.4
  has a file of version 4 or 5 write a marked source on that target and
  the kit's `envelope` tune is one: version 4, two marked sources on
  target 20. The rule and 2.1.3 name the version now, and 2.1.4's "a
  writer of this version" is version 6.
- 2.1.3's range, "it writes R12 a value of 0 to 255 and reaches an
  envelope period of 0 to 65,535", is the counted form's alone. The
  clause reads the marked form's 0 to 127 beside it.
- 1.9.2's table reads bits 2 to 0 of the control column as the select
  and leaves the condition on the set bit to 1.1.1 and 1.9.3. A
  reader that follows the table alone reads a select off an unset
  column: `four-timers` has `$07` there on twelve rows, and 8,322
  entries of eight tunes change. The clause names the condition where
  the table is.
- 7.2's `repeat` ended "RR equal to R included (3.1.4), where the record
  of the structure writes `null` for a source that plays once", which
  reads as a condition on the same key. The structure's record is a Note
  beside it now.
- 7.3 gave `timer` and `place` as bits of the control column and then
  read both as `false` where the row leaves that column unset. The
  clause reads the condition first.

Two of the run's readings remain. 3.1.2 sets the size of a source's rows
at (C - 1) times align(R) + R, which reads as a stride of R until the
offset of row n of column i in the same cell settles it, and that offset
remains. 3.3.4 requires the first condition present to be reported where
three of its eleven read the DTX2 table, which `TASK.md` 3 replaces with
the rows file: the conditions are a reader's with the table in front of
it, and none of the three is present in a tune of the kit.

**5.8** Two disputed clauses changed in 5.7. One remained unchanged.

- 7.3 read "`timer` and `place`, each `true` or `false`: bits 6 and 5 of
  the row's control column where the row sets it", which pairs the two
  names with the two bits by word order alone, and 7.5's one example has
  both bits at 1. Rows 34 and 42 of `four-timers` have one bit each, and
  a reader that paired them the other way writes both entries
  differently. The clause names bit 6 as `timer` and bit 5 as `place`.
- 7.2 reads `rows` as C times R integers and left the stride to 3.1.2,
  so a reader that lays the payload out as adjoining bytes matches the
  sentence and reads `voices` source 2 wrong. The clause names the
  stride.
- 7.4 read that a reader writes the error line "to another, which the
  host names", where the host of this exercise names one stream. The
  clause reads that the stream with the record on it has 0 bytes, and
  the line goes to another.

Two more places changed. 6.4's reckoning of a digidrum's end row reads
the count C where YMXS's 6.4 reads counted(C), which is 256 for a count
of 0 (1.9.1): the two documents parted on that count, and the reckoning
of both trees read C. The clause and the two trees read counted(C) now,
and `ConversionTest` reads a count of 0 as 256 frames' worth. The fix
moves what a structure written by hand reckons and leaves the corpus as
it was: over its 543 dumps every start has a count of 1 to 255, measured
through `ym-to-ymxs`. 3.3.4's
condition on the table's variant names DTX's SPEC.md 2.3 for the header
the three conditions of that kind read.

The run also found row 30 of `four-timers`, the repeat row, setting R8,
R9 and R10 while starting effects on those three registers, which rule
1(a) forbids and 6.4 reports. The row is the tune's, as its early marker
is; section 6 of this document and `TASK.md` 4 name both now.

**5.9** The implementer ran each alternative interpretation over
the kit and compared records. Changed lines numbered 10,966 for bit
7 of a full-byte column, 4,150 for the effects in `e`, 1,741 for a
marking bit on an unset column and 2 to 8 for each of the other five
cases. The reader applied all eight rules and all three corrections
from 5.8.

Five places changed, all where a rule is away from the clause that
needs it:

- 7.4 read that a reader "writes the record to a stream writes 0 bytes to
  it and that line to another", which leaves open which stream has the
  record. A reader writes the record to one stream, which has the record
  alone on it, and reports the line on another.
- 3.3.4 reports the first condition present "in the order of the table",
  where five of its conditions read a source number N and the sweep over
  N was left open. The clause reads ascending N.
- 7.3 named the effects of `e` by a count column "other than 0" where 1.1
  defines when a row sets a column, and the two pick the same effects
  through 1.1.3. The clause reads the four columns the row sets.
- 4.5 read that the wrap preserves "kept values", which 4.1 step 4 names
  and 7.3 reports. The clause names the four.
- 7.3 has a register an effect runs on in `w` where the row sets its
  column, which rule 1(a) tells a writer to leave unset: a Note reads
  that a reader reports the row it reads, and row 30 of `four-timers` is
  one.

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
