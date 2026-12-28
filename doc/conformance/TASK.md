# Implement a YMXR tune reader

**1. Read** `SPEC.md` for the file format and `YMXS-SPEC.md` for playback.
`(YMXS, SPEC.md 3.4)` refers to section 3.4 of the latter.

Produce the YMXR column record (SPEC.md 7). Include the transformations,
cuts, syncs, lengths, claims and pitch pairs of the versions that have
them, and track the kept mapping, note and detune of each effect. Omit
ticks and pending snapshots.

**2. What to produce.** `decode.py` in this directory, run as

    python3 decode.py <file.ymxr> <file.rows> <lines>

Count the header as the first of `<lines>` lines. Then emit at most
`<lines>` - 1 frames. Include the frame reporting -1 and stop there.
F in `SPEC.md` 7.4 counts only frames.

Emit an empty record for versions outside this range (SPEC.md 3.3.5).

| Input | Minimum | Maximum |
|---|---|---|
| Version word | $0007 | $0012 |
| Target | 0 | 34 |

Output must match byte for byte. Use decimal integers, keys in
specification order and register names in ascending numeric order.
End each line with a line feed. In Python, insert keys in order and
use `json.dumps(entry, separators=(",", ":"))` without sorting.

**3. The rows file.** Substitute `<file.rows>` for the packed table.
Read all other fields from `<file.ymxr>` (SPEC.md 3). Read integers
most significant byte first. Offsets start at byte 0.

| Field | Offset | Bytes | Meaning |
|---|---|---|---|
| R | 4 | 4 | Row count |
| C | 8 | 2 | Column count |
| RR | 10 | 4 | Repeat row, R for play once |
| W | 14 | 1 | Bytes per column value, always 1 |
| Rows | 16 | C × R | Rows 0 to R - 1 in order, columns adjacent |

Use bits 5 and 6 of the effects byte for mapping and cuts where
available (SPEC.md 1, 3.3.5).

| Version | Possible C | Selection |
|---|---|---|
| 7 to 9 | 30 | Base |
| 10 | 34 | Mapping |
| 11 | 34, 38 | Cuts, optional mapping |
| 12 to 14 | 30, 34, 38 | Optional mapping and cuts |
| 15 | 33, 37, 41 | Three extra sync length columns |
| 16 | 30, 33, 34, 37, 38, 41, and one more with a bar | As 15 if bit 14 of the word at 10 is set, otherwise as 13. Bit 13 adds the bar |
| 17 | 42, 45, 46, 49, 50, 53, and one more with a bar | As 16, with twelve pitch columns before the lengths |
| 18 | 42, 45, 46, 49, 50, 53, and one more with a bar | As 17 |

**4. The tunes.** Use selects 1 to 7, sources 0 to `S` (0 stops),
mappings 0 to `T` (0 selects identity) and cuts 0 to `U` (0 selects the
whole table). The tunes follow the rules of SPEC.md 6, with three
exceptions in two tunes. In `four-timers` a source has bit 7 set before
its last row, and the repeat row sets the registers of the effects that
it starts. The sources of `envelope` are marked, as in versions 4 and 5
(SPEC.md 2.1.4). Other malformed inputs are outside this exercise.

| File | Version | Hz | Columns | Lines |
|---|---:|---:|---:|---:|
| `chambers.ymxr` | 9 | 50 | 30 | 1,001 |
| `circus.ymxr` | 9 | 50 | 30 | 9 |
| `plays-once.ymxr` | 9 | 50 | 30 | 6 |
| `turrican.ymxr` | 9 | 50 | 30 | 3,681 |
| `turrican-2.ymxr` | 9 | 50 | 30 | 183 |
| `turrican-2-dtx7.ymxr` | 9 | 50 | 30 | 180 |
| `synergy.ymxr` | 9 | 50 | 30 | 10,757 |
| `preempt.ymxr` | 9 | 50 | 30 | 801 |
| `retune.ymxr` | 9 | 50 | 30 | 1,201 |
| `fine-zero.ymxr` | 9 | 50 | 30 | 65 |
| `four-timers.ymxr` | 9 | 60 | 30 | 211 |
| `voices.ymxr` | 9 | 50 | 30 | 161 |
| `envelope.ymxr` | 9 | 50 | 30 | 129 |
| `envelope-counted.ymxr` | 9 | 50 | 30 | 129 |
| `counted.ymxr` | 9 | 50 | 30 | 81 |
| `deferred.ymxr` | 9 | 50 | 30 | 97 |
| `mapped.ymxr` | 10 | 50 | 34 | 65 |
| `cut.ymxr` | 11 | 50 | 34 | 25 |
| `cuts.ymxr` | 11 | 50 | 34 | 21 |
| `copy-from-frame.ymxr` | 12 | 50 | 30 | 9 |
| `sync.ymxr` | 13 | 50 | 30 | 33 |
| `sync-targets.ymxr` | 13 | 50 | 30 | 17 |
| `sync-volume.ymxr` | 13 | 50 | 34 | 25 |
| `sync-even.ymxr` | 15 | 50 | 33 | 33 |
| `sync-heads.ymxr` | 15 | 50 | 33 | 33 |
| `sync-copies.ymxr` | 15 | 50 | 33 | 41 |
| `sync-starts.ymxr` | 15 | 50 | 33 | 49 |
| `sync-start-copies.ymxr` | 15 | 50 | 37 | 49 |
| `claims.ymxr` | 16 | 50 | 30 | 11 |
| `pitch.ymxr` | 17 | 50 | 42 | 21 |
| `pitch-cut.ymxr` | 17 | 50 | 50 | 21 |
| `pitch-deferred.ymxr` | 18 | 50 | 50 | 21 |
| `wrong-version.ymxr` | $0013 | - | - | 0 |

For valid files count the header plus R + (R - RR) frames for a
loop, or R + 1 frames for play once (SPEC.md 7).

**5. The rules.**

1. Work from `SPEC.md` and `YMXS-SPEC.md` alone.
2. Exclude the YMXR, YMXS and DTX repositories and all local and online
   implementations of the format, the underlying structure, DTX and its
   compression. The *setter* identifies the three repository directories.
3. The reference output is outside the task: the setter checks an
   answer.

**6. Also produce.** `READ.md`: every file and page read, listed; where
an implementation of anything was read, the list names it.

`NOTES.md`: every place the specification left a choice. For each, the
section, what it omits, what was assumed, and the wording proposed. Mark
each entry **decides output** or **leaves output as it is**, by whether
the assumption changed a byte emitted.
