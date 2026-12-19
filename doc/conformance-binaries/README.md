# Check a binary layout reader

**1.** Implement section 6 using [BINARIES.md](../BINARIES.md) alone.
Compare [inputs](files) with [reference output](records).

| Binary kit | Files | Record lines |
|---|---:|---:|
| Total | 11 | 159 |

**2. Coverage.** Emit one JSON line per part. Include applicable tags,
descriptors, subtune table, tune fields, sources, images and workspace.
For programs include the PRG header and SNDH offset.

**Do I decode embedded tunes or images?** Report only location and size.
Separate emulation tests cover core execution (2.7 to 2.9) and programs
(4.6 to 4.9).

**3. The files.**

| file | what it is |
|---|---|
| [TASK.md](TASK.md) | Instructions and lines per file |
| `files/X` | Input |
| `records/X.jsonl` | Reference record (BINARIES.md 6) |
| `MANIFEST.txt` | SHA256, bytes and path for every input and record |
| [SOURCES.md](SOURCES.md) | Command, input, bytes, first 16 SHA256 digits and coverage |

The tunes come from
`circus`, `plays-once` and `four-timers` in the [tune kit](../conformance).
Nine files use the repository tools. `timers.prg` uses release 0.4.10
and `armed.prg` uses 0.4.11, covering both stub descriptors.
`named.ymxr` tests escaping characters above $7E. The music belongs
to its composers and is included only for this exercise.

**4. Independent implementation.** Choose implementers unfamiliar with
the repositories and implementations of these files, YMXR, DTX and ST4.

1. Prepare a separate directory for each implementer containing only
   `TASK.md`, `files/` and `../BINARIES.md`.
2. Identify the excluded YMXR, YMXS and DTX checkout paths (task rule 4).
3. Collect `layout.py`, `READ.md` and `NOTES.md`.
4. Compare `python3 layout.py files/X` with `records/X.jsonl` for each X.
   Use `bin/ymxr-layout -silent < files/X` (tools.md 9.5).

**5. Pass criteria.** All records match byte for byte. `READ.md`
lists only documents. Each `NOTES.md` entry is marked *leaves output
as it is*. An assumption marked *decides output* fails even if the
bytes match.

**6. Run history.**

<details>
<summary>Eight runs and the resulting layout clarifications</summary>

Each implementer used only documents. Each run included the preceding
corrections. In runs 5 to 7, two implementers worked independently
in separate directories (4 rule 3). The last column counts notes
marked *decides output* (5 rule 3).

| Run | Date | Reader | Files | Matches | Notes | Decides output |
|---|---|---|---:|---:|---:|---:|
| 1 | 2026-09-20 | A | 9 | 7 | 13 | 2 |
| 2 | 2026-09-20 | A | 9 | 9 | 10 | 4 |
| 3 | 2026-09-21 | A | 9 | 9 | 11 | 3 |
| 4 | 2026-09-21 | A | 10 | 10 | 11 | 3 |
| 5 | 2026-09-22 | A | 10 | 10 | 9 | 2 |
| 5 | 2026-09-22 | B | 10 | 10 | 12 | 1 |
| 6 | 2026-09-22 | A | 11 | 11 | 13 | 0 |
| 6 | 2026-09-22 | B | 11 | 11 | 14 | 1 |
| 7 | 2026-09-22 | A | 11 | 11 | 11 | 2 |
| 7 | 2026-09-22 | B | 11 | 11 | 16 | 2 |
| 8 | 2026-09-29 | A | 11 | 11 | 25 | 3 |

**6.1** The 291-line `layout.py` matched all nine line counts.
Two records differed by one value each.

- 6.4's workspace read `B the file's bytes less W`, which inside a
  program is the program's bytes: the relocation table of 4.4 step 4
  is after the SNDH file, so the reference this repository wrote
  counted those 4 bytes into the workspace and the implementer's 32,434
  was right against 2.6's `align(2120 + 30312) + 2`. The clause reads
  `the bytes from W to the end of the SNDH file` now, 6.5 says where
  that end is, and the records of `two.prg` and `timers.prg` carried
  32,434; `timers.prg`'s still does. That was the one defect of the run.
- 6.1 read that every offset of the record counts from the file's first
  byte, `the fields of 1.2 among them`, where `table` is an offset from
  the image's first byte (1.2) and 6.3 converted the field at 16 alone.
  The implementer read the silence the way this tree writes it, so the
  output is; 6.1 excepts `table` now and 6.3 defines it.

Eleven entries marked *leaves output as it is* carried eleven sentences
into the document: where the core's first byte is (6.4), the `~` of the
`FLAG` text against 4.5 step 2, the leading digits of a rate, the names
of `!#SN` read as 4.5 reads them, the order of 6.1's four tests, a file
that breaks a rule of 0.4 or 4.5, an image's number and the image at the
lowest offset, the image of a bound tune of a set, a text above $7E, and
in 4.5 step 2 that `##` is 4 bytes and a zero byte, which 3.2 writes and
that step read as four. The signed fields of 0.2 and the unsigned index
of 1.2 are marked in their tables.

**6.2** After 13 corrections, four rules still required reading two
clauses together. Each now appears in one place.

- 6.1 sent a reader of an SNDH file to the conditions of 4.5, five of
  which read the stub, the caller's `rows` or the caller's clock rather
  than the file. Reporting the clock row would have replaced the records
  of `timers.snd` and `timers.prg` with one error line. 4.5 says which
  conditions a reader reports now.
- 6.4 gave a subtune's `at` as `its offset from the subtune table`,
  which reads as the offset the table has or as the file offset it
  names. It reads `the offset subtune i has in the subtune table, plus
  H` now.
- 6.4 put the `~` in a tag's text and named 4.5 step 2, which keeps the
  letters after it, so the two clauses read as one instruction to drop
  it.
- 6.5's `its first line left out` named either 6.1's kind line or 6.4's
  `entry` line. It names 6.1's now.

Six entries marked *leaves output as it is* carried six sentences: what
T counts in 3.1, the unsigned fields of 1.2 and 2.5, the `!#SN` names
read from the byte after the offset words, a file that meets none of the
four kinds, the line of a file outside the rules alone, and
the scan for the SNDH file inside a program stepping by 2
from 28.

**6.3** The test used the 0.4.11 document with ten corrections from
6.2. Two rules in section 6 conflicted with the layout. One in 4.5
was out of date.

- 4.2 reads the stub's descriptor version 2, with the fields at 24, 26
  and 28 the timer is armed from, where 4.5 reported an error for a
  field at 8 other than 1 and a stub under 24 bytes. The kit's two
  programs are 0.4.10's, their stubs 24 bytes reading 1, so a reader
  that followed 4.5 as it was reported an error line for what 4.2
  defines. The row reads
  30 bytes and version 2 now, those four conditions are the tool's
  alone, and 6.5 reads V as the file has it: a program of an earlier
  release reads 1. That was the one defect of the run.
- 6.3 read `I` as the tune's first byte for a bound tune of a set, which
  1.4 writes the field 0 for, where 3.1 patches that field in an SNDH
  file and every subtune of the kit has it patched.
- 6.3's image line is where the field at 16 is above 0, which every
  subtune of a written file meets, so a reader that applied 6.3 whole
  inside 6.4 wrote an image line a subtune beside the images. 6.4 leaves
  that line out now.

Eight entries marked *leaves output as it is* read as the document
defines them.

**6.4** The tenth file used the later program descriptor. After the
three corrections from 6.3, section 6.4 had three ambiguous rules.

- `to` reports three targets of a `bra.w`, and 6.1's rule covers an
  offset: a reader of a program that left the SNDH file's first byte off
  reported 118, 122 and 126 where the reference reads 1,906, 1,910 and
  1,914. The clause names the base now.
- The image lines read as one an offset or one a subtune naming it; the
  kit's two files of two subtunes share an image, so the two readings
  differ by a line. The clause reads one line a distinct offset.
- The text of `FLAG` was raised by the second, the third and this run:
  6.4 put the `~` in the text and cited 4.5 step 2, which keeps the
  letters after it, so the two read as one instruction. 4.5's reading is
  marked the tool's, outside the record.

Two figures the run checked against the document and reported: the
prescaler, the count and the ticks of `armed.prg` are 4.10's for 60 Hz,
2,457,600 / 240 = 10,240 = 64 x 160, and every workspace of 32,434 bytes
is 2.6's align(2120 + 30312) + 2.

**6.5** Both readers matched all 20 records between them. The notes
overlapped in three places.

- Both stopped at the entry line, and both marked it *decides output*:
  6.4 read `entry i at 4i` where the Conventions count an ordinal from
  1, which puts the three at 4, 8 and 12, the third word inside the tag
  block. The clause names 0, 4 and 8 now.
- Both stopped at a text outside UTF-8, and this tree wrote two answers:
  the Java tool replaced the bytes with U+FFFD and then wrote the record
  in US-ASCII, which put a `?` where the Go tool wrote `\ufffd`. 6.1
  defines the escape and the replacement character now, the Java tool
  escapes every character above $7E, and `named.ymxr` has two names
  above $7E in it, so that a reader is read against them.
- Both stopped at the longs of `FRMS`, marked *leaves output as it is*
  by each: they are unsigned, as the clause reads now.
- One stopped at what a tag line's `at` counts from inside a program,
  marked *decides output*: 6.4 cites 4.5, whose offsets count from the
  SNDH file, and 6.5 counts from the program's first byte. 6.5 says
  which governs.

The other fourteen notes are readings the document settles, and the two
readers stop at different ones.

**6.6** All 22 records matched. Reader A was the first in six runs
to meet rule 3. Reader B identified one open choice.

- 6.1 reads every `at` and every other offset the record reports from
  the file's first byte, and 6.5 counts them from the program's first
  byte, and neither said which values those are. The second reader
  enumerated them and the enumeration decided 16 of the 20 lines of
  `two.prg`. 6.5 lists them now: the entry line's `to`, every `at`, the
  core line's `state`, `subtunetable` and `work`, the subtunes line's
  `tunes` and a tune line's `image`.
- One key had two meanings twice over, which both readers stopped at:
  `state` was the state byte's offset on the core line and the state
  block's bytes on a tune line, and `subtunes` was the subtune table's
  offset on the core line and the count of the `##` tag. The tune line
  reads `stateblock` now, the core line `subtunetable`, and the tag line
  `count`, so one key means one thing. The eleven records carry the new
  keys.

The other twenty-five notes are readings the document settles, and the
two readers stop at different ones.

**6.7** All 22 records matched. The four disputed rules required a
letter or length from another clause.

- The core line reports `U` and `W` with H among them, and the subtunes
  line and the workspace line wrote `at` as those letters without
  saying so, so a reader could read the raw fields: `one.snd` would then
  report the subtune table at 8,844 and the workspace at 12,024 for
  32,510 bytes. Both lines say `as the core line reports it` now.
- 6.4 listed what each tag line reports and left each tag's length to
  4.5 step 2 without naming it, which fixes the `at` of `!#SN` and
  `HDNS` and with them the core's first byte. The clause reads `each tag
  as long as 4.5 step 2 reads it`.
- The `##` count and a clock tag's rate read as digits against 6.1's
  integers in decimal, so a reader could report `"count":"01"`. Each is
  the number its digits spell now.

Twenty-three entries marked *leaves output as it is* between the two.
The first seven runs led to 26 changes. All nine readers after the
first matched each record byte for byte.

**6.8** The 357-line reader led to three changes.

- 0.4 read "past the file's F bytes" for the end of the entries and of a
  tune file, which also reads as at or above F, and the last tune file of
  `set.ymxr` and of `named.ymxr` ends at the file's last byte: 1416 +
  1260 is 2676, and 1420 + 1260 is 2680. The conditions read "above F".
- 6.1 set the order of the keys and left the order of the lines to the
  order of the items. The lines follow the section of 6.2 to 6.5 for the
  kind, in its order.
- `TASK.md` read each line "free of spaces", where 6.1 keeps a space
  inside a text, and `YMXR (ym-to-ymxr)` is in eight records. It reads
  "outside a text" now, and names the escape of $7F, which 6.1 escapes
  and `json.dumps` prints as it is.

Clause 3.2 now dates `TIME` to release 0.4.15. Kit files from 0.4.10 and
0.4.11 lack that tag.

</details>
