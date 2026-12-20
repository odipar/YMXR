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

- The only defect was in the reference records. Workspace ends at
  the SNDH boundary (6.4, 6.5). Counting to program end included
  4 relocation bytes (4.4 step 4). The reader correctly reported
  `align(2120 + 30312) + 2` = 32,434 (2.6). Both `two.prg` and
  `timers.prg` records changed to 32,434. The latter still uses it.
- 6.1 counted offsets from file start and 6.3 converted only field 16.
  The reader and reference already used the 1.2 exception for `table`,
  relative to the image. Both clauses now include it.

Eleven clarifications left output unchanged.

- SNDH first core byte (6.4), `~` in `FLAG`, leading rate digits and
  `!#SN` name order (4.5 step 2).
- Order of four tests (6.1), violations of 0.4 or 4.5 and text above $7E.
- Image number, lowest image offset and bound tune image in a set.
- Zero after the 4 bytes of `##` (4.5 step 2, as in 3.2).

Tables mark signed fields (0.2) and the unsigned index (1.2).

**6.2** After 13 corrections, four rules still spanned two clauses.

- Exclude five 4.5 checks requiring the stub, caller's `rows` or clock
  from SNDH file checks (6.1). Reporting the clock error would replace
  each `timers.snd` and `timers.prg` record with one error line.
- Subtune `at` is the offset stored for subtune i plus H (6.4).
- Include the tilde in `FLAG` text (6.4). Only the tool filters the
  letters after it (4.5 step 2).
- Inside a program omit the 6.1 kind line and retain `entry` (6.5).

Six clarifications left output unchanged. They cover T (3.1), unsigned
fields (1.2, 2.5), `!#SN` names starting immediately after the offset
words, unknown file kinds, the single line for invalid files and the
SNDH scan from 28 in steps of 2.

**6.3** Release 0.4.11 with ten corrections from 6.2 exposed one
obsolete check and two layout conflicts.

- 4.5 required version 1 at 8 and at least 24 stub bytes, matching
  both 0.4.10 programs but rejecting 4.2 version 2. Timer fields at
  24, 26 and 28 require 30 bytes. Only the tool applies the four
  updated checks. Report V from the file, including 1 (6.5).
  This was the only defect.
- For a bound tune in a set, 6.3 used the tune start for `I` because
  field 16 is zero (1.4). SNDH patches that field in every kit
  subtune (3.1).
- Field 16 is positive in every written subtune. Applying 6.3 there
  duplicated image lines. Omit those lines within subtunes (6.4).

Eight other notes required no change.

**6.4** The tenth file added the later descriptor. After the three
corrections, three ambiguities remained in 6.4.

- Include the SNDH base in program `bra.w` targets (`to`, 6.1).
  Without it, 1,906, 1,910 and 1,914 become 118, 122 and 126.
- Report each distinct image offset once. Both two-subtune files
  share an image between subtunes. Reporting per subtune adds a line.
- Runs 2, 3 and 4 raised the `FLAG` tilde. 4.5 now explicitly limits
  filtering to the tool.

Checks confirmed the `armed.prg` prescaler, count and ticks at 60 Hz
(4.10), 2,457,600 / 240 = 10,240 = 64 x 160, and the 32,434-byte
workspaces (2.6, see run 6.1).

**6.5** Both readers matched all 20 records combined and raised
three common questions.

- Numbering entries from 1 placed them at 4, 8 and 12 under `4i`,
  the third inside the tags. Both marked *decides output*. Use
  0, 4 and 8 (6.4).
- For invalid UTF-8, Java replaced bytes with U+FFFD but US-ASCII
  output converted it to `?`. Go emitted `\ufffd`. 6.1 now defines
  replacement and escaping. Java escapes every character above $7E.
  `named.ymxr` tests two such names.
- `FRMS` longs are unsigned. Both marked *leaves output as it is*.

One reader also marked tag `at` as *decides output*. Report program
offsets (6.5) even when reading SNDH offsets (4.5, 6.4). The other
fourteen notes differed between readers and required no change.

**6.6** All 22 records matched. A was the first reader in six runs
to meet rule 3.

- B's one open choice affected 16 of 20 `two.prg` lines. 6.5 then
  listed the program offsets under 6.1, including entry `to`, every
  `at`, core `state`, `subtunetable` and `work`, subtunes `tunes`
  and tune `image`.
- Both readers found overloaded keys. Across eleven records, retain
  core `state` for the state byte offset. Use `stateblock` for tune
  state bytes. Split `subtunes` into core `subtunetable` (offset)
  and `##` tag `count`.

The other twenty-five notes differed between readers and required
no change.

**6.7** All 22 records matched. Four decisions required other clauses.

- Use core U and W including H for subtune table and workspace `at`.
  With raw fields `one.snd` reports offsets 8,844 and 12,024 and a
  32,510-byte workspace.
- Apply 4.5 step 2 tag lengths in 6.4 to locate `!#SN`, `HDNS` and
  the first core byte.
- Report `##` count and clock rate as decimal integers (6.1).
  For example, `"count":"01"` incorrectly encodes a string.

Twenty-three notes left output unchanged. The first seven runs led to
26 changes. All nine readers after the first matched every byte.

**6.8** The 357-line reader led to three changes.

- Reject entry and tune ends above F (0.4). Equality is valid for
  the last tunes in `set.ymxr` (1416 + 1260 = 2676) and `named.ymxr`
  (1420 + 1260 = 2680).
- Follow 6.1 for key order and the applicable clause in 6.2 to 6.5
  for line order.
- `TASK.md` prohibits spaces only outside text. Eight records contain
  `YMXR (ym-to-ymxr)`. Escape $7F (6.1) even if `json.dumps` emits
  the byte unchanged.

`TIME` dates from 0.4.15 (3.2). Kit files from 0.4.10 and 0.4.11
lack that tag.

</details>
