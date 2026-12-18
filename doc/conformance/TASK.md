# Implement a YMXR tune reader

**1. Read** `SPEC.md` for the file format and `YMXS-SPEC.md` for
tune data and playback. A reference such as `(YMXS, SPEC.md 3.4)`
points to section 3.4 in the second file.

Produce the YMXR column record in `SPEC.md` section 7. The YMXS
structure record is a different output. In version 10 include
transformation entries in the header and track the kept mapping of
each effect. Omit ticks and pending-start snapshots.

**2. What to produce.** `decode.py` in this directory, run as

    python3 decode.py <file.ymxr> <file.rows> <lines>

Count the header as the first of `<lines>` lines. Then emit at most
`<lines>` - 1 frames. Include the frame reporting -1 and stop there.
F in `SPEC.md` 7.4 counts only frames.

Accept version words $0007, $0008, $0009, $000A, $000B, $000C, $000D,
$000E, $000F and $0010 (`SPEC.md` 3.3.5). For any other version emit
an empty record.

Output must match byte for byte. Use decimal integers, keys in
specification order and register names in ascending numeric order.
End each line with a line feed. In Python, insert keys in order and
use `json.dumps(entry, separators=(",", ":"))` without sorting.

**3. The rows file.** `<file.rows>` is the tune's table: a 16-byte header,
then row 0 to `R` - 1, each its `C` columns in order, one byte a column,
the rows adjoining: 30 columns in a tune file of versions 7 to 9, and 34
in one of version 10 (`SPEC.md` 1), 34 or 38 in one of version 11 by bit 5
of the effects used, 30, 34 or 38 in one of versions 12 to 14 by bits 5
and 6, 33, 37 or 41 in one of version 15, and in one of version 16 those
of version 13, or of version 15 where bit 14 of the word at 10 is 1
(`SPEC.md` 3.3.5).

| offset | bytes | what it is |
|---|---|---|
| 4 | 4 | `R`, the row count, most significant byte first |
| 8 | 2 | `C`, the column count, most significant byte first |
| 10 | 4 | `RR`, the row the table repeats to, most significant byte first; `R` where the tune plays once |
| 16 | `C` times `R` | the rows |

Read the table from it. The frame rate, the effects used, the source
index, the sources' tables and, in version 10, the transformations, and in
version 11 the cuts and, where bit 5 is set, the transformations, and in
version 16 the claim list, are in the tune file as `SPEC.md` 3 lays it
out. The DTX3 table in the tune file packs the same rows in a form another
format defines; the rows file replaces it.

**4. The tunes.** Each is a `.ymxr` beside its `.rows`; the tunes differ
in what they reach. Every tune names the targets `SPEC.md` 2.1 assigns, 0
to 27, selects 1 to 7, sources 0 to `S`, 0 the stop (`SPEC.md` 1.8), in
version 10 mappings 0 to `T`, 0 the identity (`SPEC.md` 1.10), and in
version 11 cuts 0 to `U`, 0 the whole table (`SPEC.md` 1.11), and
satisfies `SPEC.md` 6 but for two conditions in one tune: a source with
bit 7 set on rows before its last, and a row that sets the column of a
register an effect starts on at that row, each of which 6.4 reports; what
a reader does with a file outside those is outside this task.

| file | lines to produce |
|---|---:|
| `chambers.ymxr` | 1,001 |
| `circus.ymxr` | 9 |
| `plays-once.ymxr` | 6 |
| `turrican.ymxr` | 3,681 |
| `turrican-2.ymxr` | 183 |
| `synergy.ymxr` | 10,757 |
| `preempt.ymxr` | 801 |
| `retune.ymxr` | 1,201 |
| `fine-zero.ymxr` | 433 |
| `four-timers.ymxr` | 211 |
| `voices.ymxr` | 161 |
| `envelope.ymxr` | 129 |
| `envelope-counted.ymxr` | 129 |
| `counted.ymxr` | 81 |
| `deferred.ymxr` | 97 |
| `mapped.ymxr` | 65 |
| `cut.ymxr` | 25 |
| `cuts.ymxr` | 21 |
| `copy-from-frame.ymxr` | 9 |
| `sync.ymxr` | 33 |
| `sync-targets.ymxr` | 17 |
| `sync-volume.ymxr` | 25 |
| `sync-even.ymxr` | 33 |
| `sync-heads.ymxr` | 33 |
| `sync-copies.ymxr` | 41 |
| `sync-starts.ymxr` | 49 |
| `sync-start-copies.ymxr` | 49 |
| `claims.ymxr` | 11 |
| `wrong-version.ymxr` | 0 |

The count is the first line and `R` + `R` - `RR` frames for a tune that
repeats, or `R` + 1 for one that plays once, `R` and `RR` the table's
(`SPEC.md` 7).

**5. The rules.**

1. Work from `SPEC.md` and `YMXS-SPEC.md` alone.
2. The YMXR, YMXS and DTX repositories are outside the task, as is every
   implementation of this format, of the structure under it, of DTX and
   of the compression under them, in those repositories or on the web.
   The task tests whether the two documents alone define the record. The
   *setter* names the directories of the three repositories.
3. The reference output is outside the task: the setter checks an
   answer.

**6. Also produce.** `READ.md`: every file and page read, listed; where
an implementation of anything was read, the list names it.

`NOTES.md`: every place the specification left a choice. For each, the
section, what it omits, what was assumed, and the wording proposed. Mark
each entry **decides output** or **leaves output as it is**, by whether
the assumption changed a byte emitted.
