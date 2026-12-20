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

**6. Reader results.** All readers after the first matched every byte.
In run 1 both differences were errors in the reference workspaces.
Reader A in run 6 also met the assumption rule (5).

<details>
<summary>Independent layout results</summary>

Each reader used only documents. Runs included prior corrections.
A and B worked independently. Runs 1 to 7 led to 26 changes.
All nine readers after the first in those runs matched every byte.
Run 8 led to three more changes. See the [full reports][history] for
the original ambiguities, corrections and examples.

[history]: https://github.com/odipar/YMXR/blob/8cf41017d08e74f80a1954389c3e2ada1c1fe2c1/doc/conformance-binaries/README.md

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

**Common errors in earlier kits**

- **Workspace.** The 291-line reader excluded the 4 relocation bytes
  in `two.prg` and `timers.prg`. Both references needed
  `align(2120 + 30312) + 2` = 32,434 bytes.
- **Descriptor.** Version 1 in 0.4.10 required 24 bytes. Version 2 in
  0.4.11 needs 30 for timer fields at 24, 26 and 28.
  At 60 Hz `armed.prg` used 2,457,600 / 240 = 10,240 = 64 × 160.
- **Program offsets.** Omitting the SNDH base changed branch targets
  1,906, 1,910 and 1,914 to 118, 122 and 126. The offset convention
  affected 16 of 20 `two.prg` lines. Raw U and W in `one.snd` yield
  8,844 and 12,024 and a 32,510-byte workspace.
- **Entries.** Use 0, 4 and 8. Starting at 1 puts the third entry
  inside the tags at 12. Count each shared image once.
- **File ends.** The 357-line reader encountered two tunes ending
  exactly at F, `set.ymxr` (1416 + 1260 = 2676) and `named.ymxr`
  (1420 + 1260 = 2680). Both are valid.
- **Text.** Escape characters above $7E, including $7F and U+FFFD.
  Keep spaces in `YMXR (ym-to-ymxr)` (eight records). `TIME` dates
  from 0.4.15 and is absent from both earlier releases.

</details>
