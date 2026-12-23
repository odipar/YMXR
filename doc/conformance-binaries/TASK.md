# Implement a binary layout reader

**1. Read** `BINARIES.md`. Use section 6 to report the parts of
multi files (0), bound tunes (1), SNDH files (3), TOS programs (4) and
the files for a host (7).

Report offsets and sizes for tunes inside multi files and DTX images
inside SNDH files. Record any need for `SPEC.md` or DTX documentation in
`NOTES.md`.

**2. Write** `layout.py` in this directory. Run it as

    python3 layout.py <file>

Write one JSON line per part. Use decimal integers, the key order of
section 6 and spaces only in strings. End each line with a line feed.
In Python, insert keys in order and use
`json.dumps(part, separators=(",", ":"))` without sorting.

**3. The files.** The project tools built sixteen files of seven kinds
from the tune kit.

| file | what it is | lines to produce |
|---|---|---:|
| `set.ymxr` | a multi file of two tunes, named | 4 |
| `named.ymxr` | the same, its names above $7E | 4 |
| `one.ymxb` | a bound tune written alone | 3 |
| `one.snd` | an SNDH file of one subtune that plays once | 15 |
| `two.snd` | two subtunes, a composer and their names | 18 |
| `timers.snd` | one subtune claiming four timers, at 60 Hz | 20 |
| `perf.snd` | one subtune behind the core with the raster monitor in | 15 |
| `abs.snd` | one subtune behind the core whose ticks read an address | 15 |
| `two.prg` | a program around `two.snd`, 2,000 rows | 21 |
| `timers.prg` | a release 0.4.10 program, the VBL asked for | 22 |
| `armed.prg` | a release 0.4.11 program with the same SNDH file and a later stub | 22 |
| `rates.prg` | a program with three subtunes at different rates | 24 |
| `bank.ymi` | a resident bank of three tables | 5 |
| `player.bin` | a host player for five tunes | 7 |
| `banked.ymt` | a host tune with a table in `bank.ymi` | 11 |
| `cuts.ymt` | a host tune with an empty claim list and cuts | 8 |

**4. The rules.**

1. Work from `BINARIES.md` alone.
2. Use the document alone to derive the record. Exclude the YMXR, YMXS and
   DTX repositories and all local and online implementations of these
   files, the tune format, DTX and its compression. The *setter*
   identifies the three repository directories.
3. The reference output is outside the task: the setter checks an
   answer.

**5. Also produce.** `READ.md`: every file and page read, listed; where
an implementation of anything was read, the list names it.

`NOTES.md`: every place the specification left a choice. For each, the
section, what it omits, what was assumed, and the wording proposed. Mark
each entry **decides output** or **leaves output as it is**, by whether
the assumption changed a byte emitted.
