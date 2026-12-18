# Check a binary layout reader

**1.** The kit contains eleven [files](files) and 159 lines of
[reference output](records). Use [BINARIES.md](../BINARIES.md) alone
to implement the reader in section 6.

**2. Coverage.** Report one JSON line per part. For a multi file,
bound tune, SNDH file or TOS program, include the applicable tags,
descriptors, subtune table, tune fields, sources, images and workspace.
For a program include the PRG header and SNDH offset.

Report the location and size of embedded tune files and DTX images.
Leave their contents opaque. Execution of the core (2.7 to 2.9)
and program (4.6 to 4.9) belongs to the separate emulation tests.

**3. The files.**

| file | what it is |
|---|---|
| `TASK.md` | the task an implementer receives, with the line count of each file |
| `files/X` | the file `X`, written by the tools of the repository |
| `records/X.jsonl` | the reference record of `X` (BINARIES.md 6) |
| `MANIFEST.txt` | `# sha256  bytes  file`, then a line each for every file and every record |
| `SOURCES.md` | a row a file: its name, the tool call that wrote it, its input, its bytes, the first 16 hexadecimal digits of its sha256, and what it reaches |

[SOURCES.md](SOURCES.md) lists the commands. The inputs come from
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

**6.1 The first run**, 2026-09-20, against the kit as it is. The
implementer wrote a `layout.py` of 291 lines and produced the line count
of every one of the nine files; seven records came back byte for byte
and two differed in one value. `READ.md` named documents alone, and
`NOTES.md` had 13 entries with 2 marked *decides output*, so the run
failed rule 3 of 5.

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

**6.2 The second run**, the same day, against the kit with the thirteen
places of 6.1 written into it and a fresh implementer. Every record
byte for byte, all nine, and `READ.md` named documents alone.
`NOTES.md` had 10 entries with 4 marked *decides output*, so the run
failed rule 3 again; the four are readings the document settles once two
clauses are read together, and each was settled in one place.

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

**6.3 The third run**, 2026-09-21, against the document release 0.4.11
ships, the ten places of 6.2 written into it and a fresh implementer.
Every record byte for byte again, all nine, and `READ.md` documents
alone. `NOTES.md` had 11 entries with 3 marked *decides output*, so the
run failed rule 3; the three are two clauses of 6 pulling against the
layout they report, and one clause of 4.5 left behind by a release.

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

**6.4 The fourth run**, 2026-09-21, against the kit at ten files, the
tenth a program of the later descriptor version, and the three places of
6.3 written into the document. Every record byte for byte, all ten, and
`READ.md` documents alone. `NOTES.md` had 11 entries with 3 marked
*decides output*, each a clause of 6.4 that reads two ways, and each
reads one way now.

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

**6.5 The fifth run**, 2026-09-22, two implementers at once against the
kit at ten files, each in a separate directory (4 rule 3). Every
record byte for byte from both, twenty against twenty, and `READ.md`
documents alone. The first wrote 9 notes with 2 marked *decides output*
and the second 12 with 1, and the two lists overlap in three places.
Two readers buy that overlap: a clause both stop at is the document's,
and one only one stops at is a reading.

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

**6.6 The sixth run**, 2026-09-22, two implementers at once against the
kit at eleven files. Every record byte for byte from both, twenty-two
against twenty-two, and `READ.md` documents alone. The first wrote 13
notes and marked every one *leaves output as it is*, the first reader of
the six to meet rule 3 of 5; the second wrote 14 with 1 marked *decides
output*, and that one names what the document left open.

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

**6.7 The seventh run**, 2026-09-22, two implementers at once. Every
record byte for byte from both, twenty-two against twenty-two, and
`READ.md` documents alone. The first wrote 11 notes with 2 marked
*decides output* and the second 16 with 2, and the four are one kind:
a letter or a length the clause left the reader to carry over.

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
Over the seven runs the document moved in 26 places, and the record of
every file came back byte for byte from every one of the nine readers.

**6.8 The eighth run**, 2026-09-29, one implementer against the kit at
eleven files. The reader was 357 lines. Every record byte for byte,
eleven against eleven, and `READ.md` documents alone. `NOTES.md` had 25
entries with 3 marked *decides output*, and each changed:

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

3.2 listed `TIME` in every tag block, where the SNDH files of this kit,
written by 0.4.10 and 0.4.11, have none. `TIME` is in the block from
release 0.4.15, and 3.2 reads so.
