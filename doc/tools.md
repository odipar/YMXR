# YMXR command guide

[Choose a tool](#2-commands) by input and output. For a first
conversion, see [the examples](../README.md#converting-and-playing).
Use `-help` for a command's flags.

| Task | Reference |
|---|---|
| Interpret reports and exit codes | [Invocation](#3-an-invocation) |
| Choose compression and memory use | [Packing](#4-the-packers-flags-the-padding-and-the-fill) |
| Convert YMXS JSON | [Tune, SNDH and program output](#7-ymxs-to-ymxr-ymxs-to-sndh-and-ymxs-to-prg) |
| Inspect a file | [Trace and layout](#9-ymxr-trace-and-ymxr-layout) |
| Select a clock | [SNDH](#12-ymxr-sndh) or [TOS program](#13-ymxr-prg) |
| Call the player | [Player interface](#15-the-player) |
| Build or install | [Java and Go](#19-the-two-trees), [release](#20-a-release), [environment](#21-the-environment) |

A *structure* is a [YMXS multi](ymxs.md) encoded as JSON. A *dump*
is YM3!, YM3b, YM5! or YM6!, bare or in an LHA archive. See the
[format](SPEC.md) and [binary layouts](BINARIES.md) for other terms.

**Conventions.** Numbers such as 8.3 refer to clauses. In quoted lines,
capital letters denote decimal numbers and `<x>` denotes text defined
in the clause. Formats use C `printf` syntax. `Note:` marks information.

---

## 1. Definitions

**1.1** Tools read standard input unless a command accepts named
files (3.9). They write output to standard output and diagnostics to
standard error. `ymxr-multi` reads named files (11). `ymxr-check`
also accepts directories (8).

**1.2** An *invocation* runs one tool with arguments and input. It
returns an exit code (3.6).

**1.3** A *summary line* ends a successful invocation on standard error.
Each tool defines the text after `<tool>: `.

**1.4** The *report* excludes summaries, notes and warnings. Each
*heading* begins at the left margin. Each *row* uses `  %-22s %s`, two
spaces, a name padded to 22 characters, a space and a value.

**1.5** A *note* describes input without stopping processing. With reports
enabled, print `  note: ` followed by the text when the condition occurs.
With `-silent`, print two spaces and the text after output (3.3). Print
*counted notes* (5.6) last in either mode.

**1.6** A *warning* comes from checking a structure (7.2, YMXS,
doc/tools.md 5) or modelling subtunes for SNDH or program output (12.5,
12.6).

**1.7** An *error* in input, invocation, reading or writing ends
processing with empty standard output. Prefix only the first line with
`<tool>: ` (7.1).

**1.8** Write a *progress line* `  <what> N of M (P%)` when the completed
tenth changes and at least a second has elapsed since the previous line or
start. N counts completed steps, M all steps and P the percentage. Use
`read` for `ymxr-check` (8.5) and `packing the columns` for tune writers,
N of 30 in the packing report (4.5).

**1.9** A count in a summary line, the report or a note is followed by
its noun, singular for a count of 1 and plural for any other: `1 row`,
`0 rows`, `2 rows`. The templates below write the plural.

---

<a id="2-the-sixteen-tools"></a>

## 2. Commands

| Command | reads | writes | flags other than `-silent` and `-help` |
|---|---|---|---|
| `ym-to-ymxr` | a dump | a tune file (SPEC.md 3.3) | `-kK`, `-periodQ`, `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-capT`, `-rRR`, `-r` |
| `ym-to-ymxs` | a dump | a structure of one tune | `-rRR`, `-r` |
| `ymxs-to-ymxr` | the structures of the files named, or of standard input | a tune file, or a multi file (BINARIES.md 0) of several | `-kK`, `-periodQ`, `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-capT` |
| `ymxs-to-sndh` | the structures of the files named, or of standard input | an SNDH file (BINARIES.md 3) | `-kK`, `-periodQ`, `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-capT`, `-tTITLE`, `-cCOMPOSER`, `-wWRITER`, `-perf`, `-lean`, `-pcrel`, `-abs`, `-callbacks`, `-buffered`, `-lazy`, `-restore[G]`, `-vbl`, `-tc`, `-carried` |
| `ymxs-to-prg` | the structures of the files named, or of standard input | a TOS program (BINARIES.md 4) | the flags of `ymxs-to-sndh`, `-rROWS`, `-pal`, `-fill[N]` and `-fillNf` |
| `ymxr-check` | a dump or a tune file, or the files named | one verdict a file, on standard output | `-kK`, `-periodQ`, `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-capT`, `-rRR`, `-r` |
| `ymxr-trace` | a tune file | the record of SPEC.md 7 | `-rROWS` |
| `ymxr-layout` | a multi file, a bound tune, an SNDH file or a program | the record of BINARIES.md 6 | - |
| `ymxr-bind` | a tune file | a bound tune (BINARIES.md 1) | `-lazy`, `-restore[G]` |
| `ymxr-multi` | the tune files named | a multi file | `-nNAME`, `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-capT` |
| `ymxr-sndh` | the tune files and multi files named, or one on standard input | an SNDH file | `-tTITLE`, `-cCOMPOSER`, `-wWRITER`, `-perf`, `-lean`, `-pcrel`, `-abs`, `-callbacks`, `-buffered`, `-lazy`, `-restore[G]`, `-vbl`, `-tc`, `-carried` |
| `ymxr-prg` | an SNDH file, or the tune files and multi files named or one on standard input | a TOS program | `-rROWS`, `-vbl`, `-tc`, `-pal`, `-fill[N]`, `-fillNf`, and for a tune file or a multi file the flags of `ymxr-sndh` |
| `ymxs-check` | a structure | the text read (YMXS, doc/tools.md 6) | - |
| `ymxs-merge` | structures, one after another | a structure of their tunes (YMXS, doc/tools.md 8) | - |
| `ymxs-json-to-csv` | a structure as JSON | the structure as CSV (YMXS, doc/tools.md 7) | - |
| `ymxs-csv-to-json` | a structure as CSV | the structure as JSON (YMXS, doc/tools.md 7) | - |

**2.1** Java scripts `bin/<tool>` invoke `bin/run` with the class below.
Go executables use the same names under `go/cmd/<tool>` (19).

| tool | Java class |
|---|---|
| `ym-to-ymxr` | `org.ymxr.YmToYmxr` |
| `ym-to-ymxs` | `org.ymxr.YmToYmxs` |
| `ymxs-to-ymxr` | `org.ymxr.YmxsToYmxr` |
| `ymxs-to-sndh` | `org.ymxr.YmxsToSndh` |
| `ymxs-to-prg` | `org.ymxr.YmxsToPrg` |
| `ymxr-check` | `org.ymxr.Check` |
| `ymxr-trace` | `org.ymxr.Trace` |
| `ymxr-layout` | `org.ymxr.Layout` |
| `ymxr-bind` | `org.ymxr.Bind` |
| `ymxr-multi` | `org.ymxr.Multi` |
| `ymxr-sndh` | `org.ymxr.Sndh` |
| `ymxr-prg` | `org.ymxr.Prg` |
| `ymxs-check` | `org.ymxr.YmxsCheck` |
| `ymxs-merge` | `org.ymxr.YmxsMerge` |
| `ymxs-json-to-csv` | `org.ymxr.YmxsJsonToCsv` |
| `ymxs-csv-to-json` | `org.ymxr.YmxsCsvToJson` |

---

## 3. An invocation

**3.1 Arguments.** Handle help first (3.8) and remove `-silent` anywhere.
Accept the flags in section 2. Arguments without a leading `-` name files
for `ymxr-check`, `ymxr-multi`, section 7 tools, `ymxr-sndh` and
`ymxr-prg`.

**3.2 A wrong call** prints one line and exits 2. X is the argument. Use
YMXS diagnostics for its four tools (22).

- Reject unknown flags before reading input except in `ymxr-check` (8.4).
- Check numeric flags before input in `ym-to-ymxr`, `ymxr-check`,
  `ymxr-trace`, `ymxr-prg`, `ymxs-to-prg` and `ymxr-multi`, subject to the
  following exceptions.
- Section 7 tools check `-kK`, `-periodQ`, `-mN` and `-copies[S]` after
  validating the structure. Structure errors therefore exit 1 first.
- `ymxr-prg` checks SNDH input against `ymxr-sndh` flags after reading it
  (13.1).

| tool | condition | line |
|---|---|---|
| every tool but `ymxr-check` (8.4) and YMXS's four (22) | X is outside the flags of the tool | `not a flag of the tool: X` |
| `ymxr-sndh` | X begins `-copies`, `-cap` or `-period` | `not a flag of the tool: X; a tune file is packed already` |
| a tool with `-kK`, `-mN` or `-copies[S]` | the rest of X after `-k` or `-m` is other than a decimal integer, or after `-copies` other than a decimal number | `not a number: X` |
| a tool with `-dtx3`, `-dtx4` and `-dtx5` | X begins `-dtx` and is other than `-dtx3`, `-dtx4` and `-dtx5` | `not a flag of the tool: X` |
| a tool with `-capT` | the rest of X after `-cap` is other than a decimal integer | `not a number: X` |
| a tool with `-capT` | T is below 0 or above 65,535 | `the cap is 0 to 65535, not T` |
| a tool with `-periodQ` | the rest of X after `-period` is other than a decimal integer | `not a number: X` |
| a tool with `-periodQ` | Q is other than 1, 2 and 4 | `the period multiple is 1, 2 or 4, not Q` |
| `ym-to-ymxr`, `ymxr-check` | the rest of X after `-r` is other than a decimal integer, `-r` alone excepted | `not a row count: X` |
| `ymxr-trace`, `ymxr-prg`, `ymxs-to-prg` | the rest of X after `-r` is other than a decimal integer, `-r` alone included | `not a row count: X` |
| `ym-to-ymxs` | the rest of X after `-r` is other than a decimal integer, `-r` alone excepted | `not a row number: X` |
| `ymxr-multi` | X names zero files | `ymxr-multi tune.ymxr [more.ymxr ...] [-nNAME]... [-mN] [-copies[S]] [-dtx3\|-dtx4\|-dtx5] [-capT]` |
| `ymxr-multi` | more `-nNAME` flags than files | `N names for M tune files` |
| `ymxr-prg` | X is a flag of `ymxr-sndh`, and the input is an SNDH file (13.1) | `X is a flag of a tune file or a multi file, and the input is an SNDH file` |

**3.3 `-silent`.** Suppress the report and summary. Print notes after
output (1.5). Preserve warnings and errors.

**3.4 Reading.** Except for a wrong call, finish reading standard input
before writing output or diagnostics. On failure report `cannot read
standard input: ` followed by the error message and exit 2.

**3.5 Writing.** Write output once. On failure report `cannot write
standard output` and exit 2.

**3.6 The exit code.**

| exit | the invocation |
|---|---|
| 0 | completed: the output is written, and every warning found is reported |
| 1 | ended with an error of the input: a file outside the format the tool reads, a structure this format leaves unencoded (7.1), or a dump that fails its check (8) |
| 2 | ended with a wrong call, or a failed read, write or run of another program |

**3.7 The order** of the lines on standard error: the warnings (7.2),
the report's lines in the order of the work, the summary line, the notes
of 1.5 that remain, the counted notes.

**3.8 `-help`.** If any argument is `-help`, `-h` or `--help`, print help
to standard output and exit 0 before processing other arguments or reading
standard input. A write failure reports `cannot write standard output` and
exits 2.

`go/help/<tool>.txt` lists input and output, command forms, input details,
one line per flag and the relevant section of this guide or YMXS's
tools.md. Go embeds the file and Java copies it to the class path. Both
print identical bytes.

**3.9 Named files.** Read files in argument order, otherwise use standard
input where allowed. A read failure exits 2 with `cannot read F:
<message>` using the supplied path and system error. Prefix structure
errors (7) and multi-file errors (12, 13) with `F: `. For tune files use
`subtune N: <message>` with the position in the set (12.2).

---

## 4. The packer's flags, the padding and the fill

| Operation | Commands |
|---|---|
| Pack and pad (4.1 to 4.5) | `ym-to-ymxr`, `ymxs-to-ymxr`, `ymxs-to-sndh`, `ymxs-to-prg`, dump conversion in `ymxr-check` |
| Repack with the recorded unit and period multiple (11.1) | `ymxr-multi` with `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5` or `-capT` |
| Add claims and restores when binding (4.8) | `ymxs-to-sndh`, `ymxs-to-prg`, `ymxr-bind`, `ymxr-sndh`, `ymxr-prg` when linking tune files |

**4.1 `-kK`.** K is the unit the table packs at, DTX's `k`, 1, 2 or 4
(DTX, SPEC.md 2.4), 2 by default.

**4.2 `-mN`.** Choose the reachable multiple of P nearest N bytes, at
least 2P (4.4). If the size changes, report `the ring is A bytes: a
multiple of the period within the player's reach`, with A the size used.

Without `-m`, try 2P through 64P by doubling. Skip unreachable rings.
If the packager finds no period, skip the ring and report `a ring of A
has no period at unit K` (DTX, abi.md 4).

| Columns | Candidate rings in bytes at unit 2 |
|---|---|
| 30 | 60, 120, 240, 480, 960, 1,920 |
| 34 | 68, 136, 272, 544, 1,088, 2,176 |
| 38 | 76, 152, 304, 608, 1,216, 2,432 |

Minimise combined table and state bytes. With `-copies`, try the two
smallest results again with copies and keep the smaller. See 4.7 for
sets. A signed 16-bit displacement must reach the last live column
(SPEC.md 3.3.3). DTX3 also limits ring size.

| Live columns | Maximum ring bytes | Example version |
|---|---|---|
| 2 or fewer | 32,512 | All |
| 30 | 1,129 | 9 |
| 34 | 992 | 10 |
| 38 | 885 | 11 |
| 41 | 819 | 15 |

**4.3 `-copies[S]`.** For each live column, keep the smaller encoding with
or without literal stream copies. Any copies set payload flag bit 0 (DTX,
SPEC.md 2.4). Without S, use only the opening passes. Positive S adds that
many seconds of search and results can vary. Omit the flag for faster
packing without copies.

**4.4 Padding.** Apply SPEC.md 6 rule 6 before encoding. Skip padding for
unit K = 1. Unset rows leave all columns unset.

1. For a misaligned repeat row RR, insert `N = K - (RR mod K)` unset rows
   there and advance RR by N. Report `padded: N unset rows at row RR,
   before the repeat row, so the table packs at unit K` (singular `row`
   for 1).
2. If the resulting row count R is misaligned, use loop length L = R minus
   RR, or 0 for a single pass.
   - For L from 1 to 63, append complete loops until K divides R. Report
     `padded: the loop's L rows written T, so the table packs at unit K`
     with T = `twice` or `N times`.
   - Otherwise append `N = K - (R mod K)` unset rows. Report `padded: N
     unset rows at row R, so the table packs at unit K`.

Round the column count C up to a multiple of K for period P (DTX,
abi.md 4). With `-periodQ`, round up Q × C instead (4.10). See SPEC.md
3.3.3 for unit 2 examples.

**4.5 Packing report.** For each tune, start with `the table: C
columns of R rows, B bytes, packed at unit K`. B = C × R. Append
these fragments in order.

| Condition | Text |
|---|---|
| Q = 2 or 4 (4.10) | ` and period multiple Q` |
| Always | ` through a ring of A` |
| Set optimisation (4.7) | `, the one the writer chose for the set` |
| Otherwise without `-m` | `, the one the writer chose` |
| Always | `, L live columns` |
| DTX variant V = 4 or 5 | `, as DTXV` |
| Positive cap | ` under a cap of T` |
| DTX5 depth N (4.9) | `, D of N` |

Print one row per column in file order (SPEC.md 3.3.5). Use `R0` to
`R13`, then `effect i` followed by `target`, `source`, `timer control`
or `timer count` for i = 0 to 3. Optional groups use `effect i mapping`
and `effect i cut`. For sync length labels see 19.5.

- Constant V, `%7d -> constant V` with R rows.
- Live column, `%7d -> %6d bytes  (%5.1f%%)` with R, slot stream
  bytes b and 100b/R. Use two spaces before the parenthesis.

End with `the sources: N tables of R rows, B bytes` (source totals),
then `packed X bytes into Y (Z%), the state block S bytes, the file F
bytes`. X is the unpacked table size C × R, Y the packed size and
Z = 100Y/X to one decimal place. S is the reader's state block size
(DTX, abi.md 3), F the tune file size.

**4.6 Name.** Use the input specified for each command. Drop characters
below space, trim white space and truncate to 255 UTF-8 bytes at a
character boundary. For an empty result set the name word to 0
(SPEC.md 3.3).

**4.7 A set's rings.** Subtunes share the largest state block (BINARIES.md
3.1). Without `-m`, `ymxr-multi` and the section 7 writers optimise the
whole set.

1. Pack each table without copies at each candidate ring size (4.2).
2. Try each resulting state size as a limit B. For each tune, minimise
   table size within B. Break ties with the smaller ring.
3. Minimise B plus total table bytes. Break ties with the smaller B.
4. With `-copies`, retry each selected ring using 4.3.

One tune uses the ring from 4.2. After the individual reports (4.5), print
`the set: N tunes, the tables T bytes, the state block S bytes`. T totals
DTX3 tables and S is the largest state block.

**4.8 The fill.** Decode tune files of versions 9 to 16. Add entries for
implicit timers to the bound list (SPEC.md 3.6, BINARIES.md 1.1). Preserve
explicit entries.

| Flag | Implicit timer |
|---|---|
| Neither | Claim at init, release at stop (SPEC.md 4.1, 4.7). |
| `-lazy` | Delay the first claim until the call before first use (SPEC.md 4.1.1), as in 0.26.0. |
| `-restore[G]` | Restore after a `Stop` with at least G idle frames or the last `Stop` in a nonrepeating tune. Reclaim before reuse. First claim at init unless combined with `-lazy`. G defaults to 50. Read 0 as 1. |

Reserve each call after which the timer might run on any pass, including
the call before use. The remaining calls form idle stretches. Return only
stretches selected by the flags to the host.

Split at repeat row RR. Keep each change within rows 0 to RR - 1 or RR to
R - 1 so loops repeat the same entries. Ownership must match after R - 1
and RR - 1. The host owns the timer there only if both adjoining stretches
return it.

Place explicit entries first. Process additions in row order, then effect
order 0 to 3. Start at the last call of a stretch for claims and the first
for restores. If occupied, search earlier for claims and later for
restores within the stretch. A claim before row 0 joins init. If every
call is occupied, use the original call.

- Above 65,535 entries, exit 1 with `the tune claims and restores a timer
  N times, and a claim list has 65535 entries`.
- G must contain at most nine decimal digits. Otherwise report `not a gap
  of frames: -restoreG` (3.2).

**4.9 `-dtx3`, `-dtx4`, `-dtx5` and `-capT`.** The last variant flag
selects the tune table (SPEC.md 3.3.3). The default is `-dtx3`.

| Flag | Live column | `-copies[S]` | `-capT` |
|---|---|---|---|
| `-dtx3` | ST4 (DTX, SPEC.md 2.4) | Available | Ignored |
| `-dtx4` | MAAT (DTX, SPEC.md 2.5) | Ignored | Available |
| `-dtx5` | MAAT format version 3 (DTX, SPEC.md 2.6) | Ignored | Available |

For DTX5, the writer permits at most 6 open calls. D is the greatest
depth of any live column, 1 to 6. Each live column needs a stack of
4 bytes per frame of depth in the state block (DTX, abi.md 3).

T is a decimal integer from 0 to 65,535. Omit the flag or use 0 for
unlimited tokens. A positive cap limits a refill of P rows to T tokens
on the first pass, twice T on a replayed pass and three times T across
a pass boundary. For all variants, choose a ring by table and state
block size (4.2, 4.7), subject to the DTX3 limit of 32,512.

Under `-dtx4` and `-dtx5` the flags report of
`ym-to-ymxr` (5.3) has the row `-dtxV, the variant`, V 4 or 5, `DTXV,
asked for, without a cap` or `DTXV, asked for, under a cap of T tokens a
refill`, under `-dtx5` followed by `, at most 6 calls open at once`, and
the row `-copies` is `no: DTXV packs a live column with MAAT`, or
`ignored: DTXV packs a live column with MAAT` where `-copies` is named.
Under `-dtx3` with `-capT` named it has the row `-cap`, `ignored: the cap
is DTX4's and DTX5's, and the table is DTX3`, before the row `-copies`.

**4.10 `-periodQ`.** All variants accept Q = 1 (default), 2 or 4 (DTX,
SPEC.md 2.4 to 2.6). Round Q × C rows up to a multiple of unit K for the
period (DTX, abi.md 4). Rings double from two to 64 periods (4.2, 4.7).
`-mN` selects the nearest period multiple to N.

**Why can a longer period raise the peak?** A refill decodes one column
for the full period. Each row provides one turn. At Q = 2 or 4, extra
turns after the live columns are idle but each refill decodes more rows.
See [the comparison](performance.md#a-period-multiple).

---

## 5. ym-to-ymxr

**5.1** Convert a dump to a tune file (ymxs.md). Pad between import and
encoding (4.4). Use the dump's song name (4.6).

**5.2 The repeat row.** F is the frame count and L the header loop
frame. Any bare `-r` overrides all numeric rows. Otherwise use the
last `-rRR`.

| Option | Result |
|---|---|
| `-r` | Play once |
| `-rRR`, 0 ≤ RR < F | Repeat at RR |
| RR = F | Play once |
| RR > F | Exit 1 with `the repeat row RR is past the dump's F frames` |
| Omitted or RR < 0 | Repeat at L if L < F |

For the default with L ≥ F, play once and report `the dump's loop frame
L is past its last frame: the tune plays once`.

**5.3 Report order.** Begin with `<format>: <title>`. The format is
`YM3!`, `YM3b`, `YM5!` or `YM6!`. Trim the song name, use `(untitled)`
if blank and append ` by <author>` if present.

| Row | Value |
|---|---|
| `frames` | `F at H Hz (m:ss)` followed by `, interleaved` or `, a record a frame` |
| `the loop frame` | `L of the dump's header` |
| `digidrums` (if any) | `N of B bytes in all` |

Next print `the flags: <flags>` with the arguments as passed or
`none, so the defaults below`.

| Row | Default | Explicit |
|---|---|---|
| `-k, the unit` | `K, the default` | `K, asked for` unless K equals the default |
| `-period, the multiple` | `Q, the default` | `Q, asked for` |
| `-m, the ring` | `the one the writer chooses, the default` | `N bytes, asked for` |
| `-r, the repeat row` | `RR, the dump's loop frame` | `RR, asked for` or `none, the tune plays once` for bare `-r` |

For DTX4 and DTX5 print the two rows in 4.9. For DTX3 print `-cap`
(4.9) if supplied, then `-copies` with one of these values.

- Omitted, `no, the default: a live column packs without copies`.
- Zero seconds, `yes, the opening passes alone, where copies pack a
  live column smaller`.
- S seconds, `yes, S seconds of search, which packs another parse a
  run, where copies pack a live column smaller`.

Print `the effects: E of 4 run, S sources, at most 127`. For each kind
present (`square waves`, `digidrums`, `sinus SIDs`, `buzzers`) print
`N, R rows in all`. End with the packing report (4.5).

**5.4 The summary line** is `ym-to-ymxr: F frames at H Hz, S sources,
effects <bits>, repeats at row RR: B bytes`, F the dump's frames, S the
sources, `<bits>` the effects-used byte in binary, RR the repeat row after
padding, and `no row` in place of `row RR` for a tune that plays once.

**5.5 Errors.** A dump the reader rejects is its message, exit 1; the
errors of the encoding are those of 7.1.

**5.6 Counted notes.** Report only positive counts.

| note | counts |
|---|---|
| `N sinus SID frames dropped: the reference player runs an empty handler for them` | frames whose slot flags a sinus SID |
| `N digidrum triggers dropped: the file has no sample at that number` | frames whose slot flags a digidrum past the dump's samples |
| `N effect frames dropped: a tune names at most 127 sources` | frames whose slot names a 128th source |
| `N digidrums stopped at the row the tune repeats to` | drums running when the repeat row is read |
| `N frames on which a drum kept a SID from running on its voice` | frames of YMXS, ym.md 7.3 |

---

## 6. ym-to-ymxs

**6.1** Convert a dump to one unpadded tune. Trim the song name and
author for the title and composer. Set the writer to `ym-to-ymxs`.
Keep the dump rate and convert each frame to a row (ymxs.md). Omit
fields the timer already keeps (YMXS, ym.md 8.4).

Use the first repeat option. Apply 5.2 except for negative RR.
`-r-1` means play once. Write RR below -1 unchanged. The resulting
structure fails validation (YMXS, SPEC.md 1.11).

**6.2 The summary line** is `ym-to-ymxs: <format> "<name>", F rows at H
Hz, S sources`, `<name>` the song name stripped. The counted notes of 5.6
follow it. The tool writes the structure before any check of it.

---

## 7. ymxs-to-ymxr, ymxs-to-sndh and ymxs-to-prg

**7.1 Reading a structure.** Read named files or standard input (3.9).
Parse successive JSON structures as in YMXS tools.md 8.1. Check each
in order. On a form or structure error, join the check lines (YMXS
tools.md 4) and exit 1. Empty input reports `this is not JSON: EOF`,
exit 1.

Combine all tunes in input order, pad each (4.4) and encode it
([ymxs.md](ymxs.md)). Exit 1 for
[encoding errors](SPEC.md#65-errors-of-a-writer).
In row messages N is the row before padding. For mapping errors,
consider changes on timers of the tune.
For rule 2(l), `<field>` is `the target the timer keeps`, `the prescaler
the timer keeps`, `the count the timer keeps` or `the transformation
the timer keeps for Rn`.

| condition | line |
|---|---|
| More than 127 started sources | `the tune runs N sources, and a source column numbers 127` |
| Over 127 selected transformations and at least one mapped start or change | `the tune maps through N transformations, and a mapping column numbers 127` |
| Count outside 0 to 255 | `row N: a count of C, and the count column reaches 0 to 255` |
| Start or change transforms value I before the last target value J | `row N: the mapping maps value I of <target>, and a mapping column maps its value J alone` |
| Start or change maps a sync target through a transformation | `row N: the mapping maps <target> through a transformation, which this version leaves to a later one (SPEC.md section 8)` |
| Partial cut on a sync start or cut change after a sync start | `row N: <target> runs under a cut, which this version leaves to a later one (SPEC.md section 8)` |
| Deferred sync start | `row N: <target> starts deferred, which this version leaves to a later one (SPEC.md section 8)` |
| Timer X starts `syncVoiceA` to `syncVoiceC` (28 to 30, rule 2(k)) | `row N: Timer X starts on <target>, and the player has no routine for targets 28 to 30` |
| Start writes control but the retained divisor differs by pass (D and E, rule 2(l)) | `row N: Timer X starts at the prescaler the timer keeps, divisor D in the first pass and E in the loop, and the control column of a row has one select` |
| Start omits `<field>` and playback differs from the required values A and B on either pass (rule 2(l)) | `row N: Timer X starts with <field>, A in the first pass and B in the loop, and the player keeps another where the row leaves its column unset` |
| Frame or tick syncs V but length after row N differs by pass (A and B, SPEC.md 1.12.2) | `row N: voice V has a sync length of A in the first pass and of B in the loop, and a row has one sync length column a voice` |
| Remap assigns different parts to possible last registers, or updates only one (rule 2(g)) | `row N: Timer X changes the parts of an effect on <targets> to other parts for their last values, and a mapping column is one number a row` |
| Rate change writes control for a timer idle in one pass only (rule 4(e)) | `row N: Timer X changes the rate of an effect that runs in one pass and is idle in the other, and a select written to an idle timer starts it` |
| Rate change writes control without a prescaler and select is open (rule 4(e)) | `row N: Timer X changes the effect at the prescaler it counts at, which the rows leave open, and the control column of a row has one select` |
| Rate change sets `timerReset` without a count and count is open (rule 4(e)) | `row N: Timer X changes the effect with timerReset at the count it counts at, which the rows leave open, and bit 6 of the control column writes the kept count` |
| Targets require different marker columns | `the source <source> runs on targets that mark column A and column B, and a source has one marker column (SPEC.md rule 2(d))` |
| Source shared by `setR7` and `setR0`, `setR2`, `setR4`, `setR11` or `setR12` | `the source <source> runs on setR7 and on <target>, and every row of a source on setR7 has bits 7 and 6 set (SPEC.md rule 2(f))` |
| Marker column value above 127 | `the source <source> has the value V in row R of column C, and bit 7 of the marker's column is the marker` |
| Transformed `setR7` key above 63 | `the source <source> has the key K in row R on setR7, and a key on setR7 is 0 to 63` |
| Source value above 255 | `the source <source> has the value V in row R of column C, and a column is one byte` |

Only the last target value supports a lookup. With no later feature,
identity uses version 9 and a lookup uses version 10 (SPEC.md 3.3.5).
See [writing.md](writing.md) 5.7 for keys, volume and fades.

**7.2 The warnings.** After validation and before the report, write
`<tool>: warning: <finding>` per YMXS writer finding (SPEC.md 6.3).
Insert `tune N: ` before the finding for multiple tunes. `-silent`
preserves warnings. After the report the SNDH and program tools warn
about load (12.6) and, for buffered cores, ticks (12.5, 13.1).

Start control bit 5 encodes `placeReset`. When clear, reduce the place
modulo the new source length (SPEC.md 1.8.4).

**7.3 The tune file** uses the tune title (4.6). For each tune write the
packing report (4.5), then `<title>` or `(untitled)` with `R rows at H Hz,
S sources: B bytes`. R excludes padding. For a set without `-m`, select
rings together (4.7). Pack all tunes before reporting the first. Print the
set heading after the last.

**7.4 `ymxs-to-ymxr`.** Use the packing flags in section 2, including
`-kK`, `-mN` and `-copies[S]`. One tune produces a tune file without a
summary. For several tunes, write a multi file (BINARIES.md 0) in input
order, using titles or `(untitled)`. Report `ymxs-to-ymxr: N tunes in a
multi file, B bytes`. At 100 tunes or more, exit 1 (11.2).

**7.5 `ymxs-to-sndh`.** Add `-tTITLE`, `-cCOMPOSER`, `-wWRITER`, `-perf`,
`-lean`, `-pcrel`, `-abs`, `-callbacks`, `-buffered`, `-lazy`,
`-restore[G]` (4.8), `-vbl`, `-tc` and `-carried` (full core, 12.1) to
7.4. Wrap the files from 7.3 in SNDH (12), one subtune per tune in input
order.

| Field | Default without override |
|---|---|
| Title | First tune's title or `(untitled)` |
| Composer | First tune's composer if nonempty after trimming |
| Converter | First tune's writer after trimming, then the default in 12.1 |
| Subtune names for multiple tunes | Each title or `(untitled)` |

Use report 7.3 without a summary. Exit 1 for errors in 12.2.

**7.6 `ymxs-to-prg`.** Wrap the SNDH from 7.5 in the program of section
13. Add `-rROWS` (default 0), `-pal` and the fill options `-fill[N]` and
`-fillNf` (13.1). Exit 1 for errors in 13.2. Append `the program` to
report 7.3 without a summary. Use `B bytes, until a key stops it` for ROWS
0 or `B bytes, ROWS rows` otherwise.

---

## 8. ymxr-check

**8.1 Input.** Read standard input or named paths in argument order.
For a directory, include only its immediate `.ym` and `.ymxr` files
(case insensitive), sorted by name. Read a file beginning with `YMXR`
as a tune file (8.7). Try all others as dumps (8.3).

**8.2 Verdict.** On standard output use the basename or `standard
input` for `<name>`.

| Result | Output |
|---|---|
| Dump passes | `<name>: replays to its dump` |
| Tune passes | `<name>: every start follows rule 3` |
| Neither after unpacking | `<name>: neither a YM3!/YM3b/YM5!/YM6! dump nor a tune file` |
| Failure | `<name>:` then each diagnostic on a new line indented two spaces |

**8.3 Dump.** Convert with the flags and rules of `ym-to-ymxr`. Read
back the tune file and apply the [dump checks](SPEC.md#64-the-check)
in order. Stop on header or source errors. Otherwise compare one pass
and one loop, R + (R - RR) frames, or R + 1 for a tune that plays
once. Finish the frame that brings the error count to 20 or more.

Compare each row with its original frame. For unset padding (4.4)
check only for writes to R0 through R13. For SID suppression and drum
duration see YMXS, ym.md 7.3 and 7.4 step 4.

**8.4 Read and conversion failures.** Print one diagnostic per file.

| Failure | Diagnostic |
|---|---|
| Read | `unreadable: <message>` |
| Unpack | `the archive does not unpack: <message>` |
| Convert | `the converter fails on it: <message>` |

For an unknown converter flag use `not a flag of the tool: X` as the
conversion message and exit 1 (exception to 3.2). See 19.5 for Go
differences.

**8.5 Named paths.** On standard error report `N files to read`,
append `, at <flags>` if supplied and report `read` progress (1.8).
Java reads in parallel and Go in order. Both print verdicts in input
order, then one summary line on standard output.

- Start with `N dumps, M wrong`.
- For T > 0 append `, T tune files, U wrong`.
- For K > 0 append `, K files neither a dump nor a tune file`.

**8.6 Exit.** Exit 2 if a directory listing fails or Go cannot stat
a named file. Exit 1 for any failed check or unrecognized standard
input. Otherwise exit 0. Unrecognized named files count only toward K.

**8.7 Tune file.** On a [file error](SPEC.md#file-errors) print
`the tune file does not read: <message>`. Otherwise apply the
[tune checks](SPEC.md#tune-check) in row order. These cover source,
mapping and cut numbers, stops and cut bounds. With control bit 5
clear, reduce the kept place modulo the new source length (SPEC.md
1.8.4).

---

## 9. ymxr-trace and ymxr-layout

**9.1 `ymxr-trace`.** Read one tune file. Write the header and one
record per frame (SPEC.md 7). Use `-rROWS` to limit the call count.
By default, record R + (R - RR) calls for a repeating tune or R + 1
for a tune that plays once. Stop at `{"result":-1}` if the tune ends.

**9.2 Report.** Under `the tune file: B bytes`, print these rows.

| Row | Value |
|---|---|
| `the table` | `R rows of C columns, repeating at row RR` |
| `the frame rate` | `H Hz` |
| `the sources` | `S` |
| `the rows to record` | `one pass and the loop once` or ROWS |

C is 30, 33, 34, 37, 38 or 41 (SPEC.md 3.3.3).
The summary is `ymxr-trace: B bytes of rows`.

**9.3 Errors.** Exit 1 for either error.

- For a multi file, print `this is a multi file of several tunes, and a
  record is of one tune`.
- For an invalid tune (SPEC.md 3.3, R6.1), report `the tune file: B
  bytes, which this reader does not read: <message>`, then `no record:
  this reader does not read the file`.

**9.4** The [conformance kit](conformance/README.md) uses these records
as references.

**9.5 `ymxr-layout`.** Read a multi file, bound tune, SNDH or TOS
program (BINARIES.md 0, 1, 3, 4). The only flag is `-silent`. Write
one JSON line per part (BINARIES.md 6).

- Include tags and values, core descriptor, subtune table, bound tunes,
  sources, images and workspace where present.
- Include the cut index for bound version 11 and the transformation
  block for a standalone bound tune with mappings.
- For a program, include the PRG header, stub descriptor and SNDH offset.

**9.6 Report.** Print `the file: B bytes, kind K` with K = `multi`,
`bound`, `sndh` or `program`. Count lines for `the tags`, `the tunes`,
`the sources` and `the images`. Skip zero counts and use the singular
for one. The summary is `ymxr-layout: N lines`.

**9.7 Errors.** Exit 1 for either error.

- For an unknown kind (BINARIES.md 6.1), print `not a file BINARIES.md
  defines: no YMXM, YMXB, $601A or SNDH`.
- For truncated input, print `the record runs past the file's B bytes`.

**9.8** The [binaries kit](conformance-binaries/README.md) uses these
records as references.

---

## 10. ymxr-bind

**10.1** Convert one tune file to a bound tune (BINARIES.md 1).
Keep the claim list and apply `-lazy` and `-restore[G]` to implicit
timers (4.8).

**10.2 Report.** Print the heading and first three rows of 9.2. Under
`bound: DTX's reader for the table in place of the table`, print the
rows below. A is an offset in the bound tune. Omit absent parts.

| Row | Value | Meaning |
|---|---|---|
| `the reader's image` | `at A, B bytes` | From A to the transformation block or end of file |
| `the source tables` | `N of B bytes` | N sources from source 1 to the image |
| `the transformations` | `at A, T of B bytes` | T transformations from A to end of file, including padding |
| `the claim list` | `at A, N entries` | Append init claims if present |
| `the state block` | `B bytes, which the host finds the workspace for` | Host workspace |
| `in all` | `B bytes, D over the tune file` | D = bound size minus input size |

For init claims append `, the claims at init of effect E` or
`, the claims at init of effects E, F` for several effects.
The summary is `ymxr-bind: B bytes`.

**10.3 Errors.** Exit 1 with the reader's message for invalid input.
For a multi file, exit 1 with `this is a multi file of several tunes,
and a bound tune is one tune: ymxr-sndh reads a multi file`.

---

## 11. ymxr-multi

**11.1** Write one multi file (BINARIES.md 0) in argument order.
For subtune i use the i-th `-nNAME`, then the embedded name (SPEC.md
3.3), then the file stem (after the last `/` and before the last `.`),
in order of preference.

Repack each table at its original unit. Choose rings for the set (4.7)
unless `-mN` sets a size (4.2). For `-copies[S]`, `-dtx3`, `-dtx4`,
`-dtx5` and `-capT`, see 4.3 and 4.9. Keep the rest of each tune file.

Use the highest bound version in the set, at least 9 (BINARIES.md 1.2).
Versions 10 and 11 retain their number. For version 12 and later use 11
for cuts, otherwise 10 for mappings, otherwise 9.

**11.2 Errors.** On read failure exit 2 with `cannot read F: <message>`.
For invalid input exit 1 with the reader's message (writing.md 7).
For N ≥ 100 exit 1 before packing with
`N tunes, and a multi file has 99 at most`.

**11.3 Report.** Print the packing reports (4.5) in input order,
then the set heading (4.7). For the summary print
`ymxr-multi: <name>: B bytes` for each tune, then
`ymxr-multi: N tunes, B bytes`.

**11.4 Reading a multi file.** Treat at least 8 bytes starting with
`YMXM` as a multi. Check version, count and entries in [BINARIES.md
0.4 order](BINARIES.md#multi-errors). Exit 1 with the first matching
message. A reader accepts versions 7 to 16 even though the writer
selects 9 to 11 (11.1).

---

## 12. ymxr-sndh

**12.1** **Input.** Pass file names or read one file from standard input
(3.9). Append subtunes in file order. A multi file supplies the recorded
names in subtune order. For a named tune file, use the stored name or
the file stem (11.1). A tune file on standard input has an empty name.

**Output.** Build an SNDH file (BINARIES.md 3). Combine compatible
switches.

| Switch | Effect |
|---|---|
| `-perf` | Include the raster monitor (performance.md). |
| `-lean` | Omit the interrupt-level drop and end-of-interrupt write at ticks. |
| `-pcrel` | Read source rows relative to the program counter (BINARIES.md 5.5). |
| `-abs` | Read rows at absolute addresses. |
| `-callbacks` | Include callbacks (BINARIES.md 2.11). |
| `-buffered` | Prepare each frame in advance. Play executes its ring slot (BINARIES.md 2.12). |
| `-lazy`, `-restore[G]` | Insert claims and restores for implicit timers (4.8). |
| `-carried` | Write the entire selected core. |

**Core selection.** By default, link only the blocks used by the set
(LINKER.md). All three writers accept the old `-link` flag. If both are
present, `-carried` wins.

- For automatic addressing, measure from the core start plus field 26
  (first handler) to the end of the last bound tune. Use
  program-relative reads within 32,767 bytes and absolute reads beyond
  (BINARIES.md 2.2).
- Include deferred starts if any subtune sets effects bit 4. Include
  lookup support for bit 5, 6 or 7 (mapping, cut or copy from frame).
  Omit unused features (BINARIES.md 2.1).
- For lookup, reserve the largest page area needed by any subtune
  directly after the core. Patch field 36 with its offset. Within
  first-handler reach, allow T bytes per effect and form in the list (T
  transformations), 256 bytes per filled or fallback page and 255 extra
  bytes. Use fallbacks for effects whose pages exceed reach (BINARIES.md
  3.1, 5.6).

**Clock.** Default to Timer C when free, or the VBL with `-perf`.
Override with `-vbl` or `-tc`. Combining them produces `-vbl and -tc
name two clocks`, exit 2.

- For multiple subtunes, `-vbl` and `-perf` require 50 Hz throughout.
  Any other rate in a set requires Timer C free. Mixed rates use a
  common Timer C callback rate and each subtune's recorded row rate
  (BINARIES.md 3.4).
- A single tune or all-50 Hz set claiming Timer C uses the VBL. With
  `-tc` report the error in 12.2.

**Tags.** Keep characters $20 to $7E in the file. The report (12.4)
prints the original text.

| Tag | Option | Default |
|---|---|---|
| Title | `-tTITLE` | First name or `(untitled)` for a blank name |
| Composer | `-cCOMPOSER` | Omit |
| Converter | `-wWRITER` | `YMXR (ym-to-ymxr)` for absent or blank text |

**12.2 Errors**, each exit 1:

| condition | line |
|---|---|
| the multi file fails to read | the line of 11.4, after `F: ` where files are named (3.9) |
| zero tune files | `no tune files: an SNDH file has one subtune at least` |
| more than 99 | `N tune files: the '##' tag's two digits count at most 99 subtunes` |
| subtune N fails to read | `subtune N: <message>` |
| subtune N has a rate of 0 | `subtune N plays at 0 Hz: an SNDH file records a rate of 1 Hz or more` |
| a set has a non-50 Hz subtune and uses `-vbl`, uses `-perf` or claims Timer C, or a mixed-rate set has a rate above 400 Hz or exceeds the `FRMS` count | the line of BINARIES.md 3.3 |
| the tag block exceeds a `bra.w` | `the tag block is B bytes, and a bra.w reaches 32767` |
| Timer C is asked for and the claims byte of the set has it | `the set claims Timer C and the clock asked for is Timer C: the player's handler has that timer` |
| the core's descriptor fails its check (12.3) | the line of 12.3 |
| Forced `-pcrel` exceeds reach | [Core errors](BINARIES.md#core-errors), field 26 zero or positive |
| Lookup pages exceed reach | [Page area error](BINARIES.md#core-errors) |
| `-buffered` with `-lean` | `-buffered is built without the lean ticks: -lean names another core` |

**12.3 Core descriptor.** Before linking, check size, `YMXS` at 12,
descriptor version 1, bound version and required flags at 22 (bits 0
to 4, 6 and 7). Use the first matching [diagnostic in BINARIES.md
2.10](BINARIES.md#core-errors).

For PC-relative reads, measure from the core start plus field 26 to
the end of the bound tunes. Above 32,767 bytes, switch to absolute
addressing unless `-pcrel` forces an error (12.1). Check lookup
tables and per-effect fallbacks separately (BINARIES.md 5.6).

**12.4 The report.** Print the following parts in order.

**Core.** With `-carried`, use `the core: <file>, B bytes`. Otherwise use
`the core: <file> linked for the set, B bytes of C` followed by `, the
blocks left out: <blocks>` or `, every block kept`. C is the size of the
complete core.

**Switches.** In the row `the switches`, include the applicable entries in
order. Use exactly one addressing mode.

| Condition | Text |
|---|---|
| `-perf` | `-perf, the raster monitor in` |
| `-lean` | `-lean, ticks that neither drop the interrupt level nor write an end of interrupt` |
| PC-relative | `ticks that read a row through the program counter` |
| Explicit absolute | `-abs, ticks that read a row through an absolute address` |
| Automatic absolute (12.1) | `ticks that read a row through an absolute address: the tunes end past the 32767 bytes a displacement reaches` |
| Deferred start | `the deferred start in: a subtune defers a start` |
| Lookup | `the lookup in: a subtune maps a value, cuts a source or copies from frame` |
| Callbacks | `-callbacks, the room after each handler's rte for a jmp to a host's callback` |
| Buffered, B = `FRAME_MAX` | `-buffered, the ring the advance fills ahead of play, slots of B bytes at most` |
| `-lazy` | `-lazy, each implicit timer claimed at the first row that runs its effect` |
| `-restore[G]` | `-restoreG, each implicit timer restored at a Stop followed by G frames or more before its effect runs again` |

Join the entries with `; `. G is the gap. Use `1 frame` for G = 1.

**Tags.** Start with `the tags: TITL <title>`. Append `, COMM <composer>`
if present, then `, CONV <converter>`, `, <clock><rate>` and `, FLAG
~<letters>`. For several subtunes append `, !#SN with N names`.

**Subtunes.** Print one row per subtune with its name or `the tune` and `B
bytes bound to B2, its table in image I`. B and B2 are the file sizes
before and after binding. Number images from 1. For a buffered core append
`, G X MFP cycles`, where X is the subtune's G (BINARIES.md 4.11).

**Images.** Use the heading `the images: N images of B bytes, DTX's reader
once a set of tunes that share one`. For each image print `image I` and
`<shape>, N tunes`.

- Start with `DTXV at unit K`, V = 3, 4 or 5.
- For C other than 30 (including 34 or 38), append `, C columns`.
- For Q = 2 or 4 append `, period multiple Q` (BINARIES.md 1.4).
- End with `, values of W`, W in bytes.

**Totals.** Print `the file: B bytes, the core C, the images I, the tunes
T, the workspace and the rest W`. C, I, T and W count bytes in the core,
images, bound tunes and remainder. End with `ymxr-sndh: B bytes, N
subtunes`.

**12.5 Buffered timer warnings.** Model each subtune with its final
claims, without emulating the 68000. Compare the plain player's
timers (SPEC.md 4, 5.1) with the actual linked or carried buffered
core's predictions ([buffered play](buffered.md)).

- Start play calls at 0, spaced L MFP cycles apart. Process a simultaneous
  tick after the call. Use L = L0 = 2,457,600 / subtune rate, the
  interval for host setting 0 (BINARIES.md 2.12). For programs see 13.1.
- Model 3,000 frames or one pass plus one loop, whichever is longer.
- For each claimed timer consider the frame's first select access only
  if it reads before play. Skip a recut reading a nonzero select for
  a start still unresolved in the model. The recut joins a list checked
  at play or resolved earlier. Treat the next access as first.
- Warn when predicted and actual selects disagree on whether the timer
  counts. At the same L, `-ticked` without `-hostc` or `-near` reports
  the same reads (17.1).

`<tool>: warning: the buffered core's model of the ticks answers reads
of a select otherwise than the timer: <timers>`

List affected timers as `Timer X in <frames>` in A, D, B, C order,
joined by `; `.

**12.6 Tick load warnings.** On every core use the plain timer model,
frames and L from 12.5. Sum tick cycles per frame for the actual core
by handler, transformation and sync length (performance.md). Warn if
`floor(L × 8,021,247 / 2,457,600)` minus that sum falls below 6,656
cycles (requirements.md R4.5). P is the largest tick percentage,
rounded to the nearest integer.

`<tool>: warning: the ticks use up to P% of the cycles of an 8 MHz ST
and leave the play call less than 6656 cycles in <frames>`

The next row may run late. If ticks exhaust consecutive frames, play
cannot finish and the supervisor stack overflows on cores that lower
the interrupt level. A faster machine can play the file.

**Both warnings.** Print one line per affected subtune on standard
error between report and summary, load before timer warnings. For
multiple subtunes insert `tune N: ` before `the`. Number frames from
0. Use `frame F` or `frames F1, F2 and F3`. Above five, list the first
five and append `and N more`. Warnings survive `-silent` and leave
the file and exit code unchanged.

---

## 13. ymxr-prg

**13.1 Input and output.** Pass file names or use standard input (3.9).
For a single file, the first four bytes identify a tune (`YMXR`) or
multi file (`YMXM`). The tool reads any other single input as SNDH.
Use only program flags for SNDH input (3.2). For tune files, multi
files or several inputs, the tool runs the link step of 12.1 first,
with the supplied `ymxr-sndh` flags, and prints its report.

The output is a TOS program (BINARIES.md 4). The stub uses the subtune
count, clock rate and FLAG letters from the tags, the core offset and
the row limit from `-rROWS` (default 0).

**Playback.** Select a subtune from the list with LEFT, RIGHT, UP,
DOWN or a number. For two digits, type the second within half a second.
When a subtune plays once, playback continues with the next subtune.
SPACE or ESC stops playback. A positive row limit stops the program
after ROWS rows across all subtunes. A callback without a row leaves
the count unchanged.

**Clock.** A mixed-rate set requires Timer C. For a single rate the
frame timer is Timer C unless FLAG includes `c`, in which case it is
Timer D. Choose at most one clock flag. Both `-vbl` and `-pal` require
every subtune to play at 50 Hz.

| First matching case | Clock |
|---|---|
| `-tc` | Timer C, which must be free |
| Rate other than 50 Hz | Frame timer |
| `-vbl` or the set claims both C and D | VBL only |
| `-pal` | Depends on the display |
| Set claims C, except with both `-perf` and a `!V` tag | Depends on the display |
| `!V` tag | VBL only |
| Otherwise | Timer C |

At each start the display check selects the VBL on a 50 Hz colour
display and the frame timer elsewhere (BINARIES.md 4.3, 4.7). A
VBL-only program on another display prints `This tune needs a 50 Hz
colour display` and exits on a key press. Two or more clock flags
produce exit 2 and `X and Y name two clocks`, with the first two
flags in the order `-vbl`, `-tc`, `-pal`.

**Buffer.** For tune and multi files, `-fill` with or without a size
selects the buffered core like `-buffered`. An SNDH input must already
have that core to use `-fill`. At startup and in the key loop, the
program fills the ring through the core's advance. S is the largest
slot size among the subtunes (BINARIES.md 2.12).

| Buffered core | Ring size |
|---|---|
| Default or `-fill` | 4 frames ahead, 5 slots of S bytes |
| `-fillN` | N bytes |
| `-fillNf` | N frames ahead, N + 1 slots of S bytes |

The tool sets flag bit 3, writes the ring size at offset 30, reserves
the ring size plus 2 bytes in BSS and writes G for each subtune in
the data segment (BINARIES.md 4.11). For a single rate it writes the
MFP cycles per timer frame at offset 34 (BINARIES.md 4.10).

An invalid size F produces exit 2. For `-fillNf`, replace `bytes` with
`frames` in these messages.

- Non-numeric size - `-fill reads a number of bytes: F`
- Size below 1 - `-fill reads a number of bytes, 1 or more: F`

For `-fillNf` above 32,766 bytes, exit 1. In the
[ring error](BINARIES.md#ring-errors), M = S and K = maximum frames
ahead.

**Warnings.** For tune and multi files, the warning in 12.5 uses the
stub's frame length L (BINARIES.md 4.11).

| Clock | L |
|---|---|
| VBL (bit 1) | 49,100.24 MFP cycles |
| Frame timer, single rate | Timer frame length |
| Mixed rates | L0 at each subtune's rate |
| Display selection (bit 2) | Check both lengths and include frames that qualify at either |

The warning in 12.6 uses the same L, or the shorter length for bit 2.
For SNDH input, both checks use the same rules and read the subtunes
from the file. The model uses the current cores and treats any core
that differs from the carried core as linked for those subtunes.
The tool skips both warnings if any subtune falls outside the layout
in BINARIES.md 1.2.

**13.2 Errors.** Exit 1 for link errors (12.2), [stub and SNDH
errors](BINARIES.md#program-errors) or
[ring errors](BINARIES.md#ring-errors).
The tables in BINARIES.md 4.5 and 4.11 define the exact messages
and order. Check `rows` against 0 to 4,294,967,295. For clock errors
check every subtune, including mixed rates, and the `FLAG` letters
under 13.1. With `-tc`, ignore the raster monitor's `!V` rate check.

**13.3 Report.** The first line is `the SNDH file: B bytes, N subtunes
at H Hz, FLAG <letters>`. For mixed rates, `Timer C callbacks at H Hz`
replaces `at H Hz`. The heading `the stub: B bytes, patched` precedes
these rows.

| Row | Value |
|---|---|
| `the subtunes` | N |
| `the rows to play` | `0, until a key stops it` or ROWS |
| `it plays from` | Clock description below |
| `the key loop` (bit 3) | `fills a ring of B bytes, N slots of M, K frames ahead, through the advance of the buffered core`. M is the largest slot size (13.1). |
| `the frame` (bit 3, single rate) | Frame length below |
| `G of the subtunes` (bit 3) | `G1, G2 MFP cycles`, in data order |
| `the screen` | `cleared before the banner` |

The clock description for mixed rates is `Timer C at the subtunes'
rates`. For a single rate the timer description is `Timer C, T ticks
a second and a row every K`, with D in place of C for Timer D.
T is the field at 28 and K is T divided by the rate (BINARIES.md 4.10).

- With `-tc`, append `, asked for`.
- For bit 2, prefix the timer description with `the VBL on a 50 Hz
  colour display, otherwise `.
- For bit 1, use `the VBL on a 50 Hz colour display alone, ` followed
  by `asked for`, `the file's clock tag` or `the set claims Timers C and D`.

The frame length is `L MFP cycles` for a timer (L at 34),
`49,100.24 MFP cycles` for the VBL or `49,100.24 MFP cycles from the
VBL, L from Timer C` for bit 2, with D in place of C for Timer D.

The last heading is `the program: B bytes`. The summary is
`ymxr-prg: B bytes, until a key stops it` or `ymxr-prg: B bytes, ROWS rows`.

---

## 14. The pipe

**14.1** Pipe standard output to the next command's standard input.
Both routes below produce the same tune file ([ymxs.md](ymxs.md)).

```bash
ym-to-ymxr < tune.ym > direct.ymxr
ym-to-ymxs < tune.ym | ymxs-to-ymxr > staged.ymxr
```

**14.2** An input error leaves standard output empty. The next tool
then reports an empty input in its format. The shell determines the
pipeline exit code.

**14.3** `bin/ymxr-set` runs these calls over a set of dumps and writes
the program on standard output (16.6).

---

## 15. The player

**15.1** Assemble `68k/YMXR.S` with `rmac -m68000 -fr -i68k`.
The SNDH core and rigs call three `bra.w` entries in supervisor mode.
See [host calls](BINARIES.md#5-driving-play-the-hosts-side) for register
inputs, lookup pages and timer ownership.

| Offset | Call | Result |
|---|---|---|
| 0 | `YMXR_init` | `d0` = 0 on success, -1 on failure (BINARIES.md 1.5) |
| 4 | `YMXR_play` | `d0` = 0 or -1 after the last nonrepeating row. On -1 leave chip and MFP unchanged. |
| 8 | `YMXR_stop` | Release or restore timers and silence the chip (15.4) |

**15.2** All calls clobber `d0` to `d5` and `a0` to `a5`. Preserve
`d6`, `d7` and `a6`. Play accepts any interrupt level. Init prepares
row 0 and makes initial claims at level 7. Unbuffered play applies
the prepared row before advancing. For buffered play see BINARIES.md 2.12.

**15.3 The workspace.** Align on a long. Add the build's `YMXR_FIXED`
(BINARIES.md 2.2) to the state size at bound offset 12.

**15.4** Stop releases implicit timers, restores explicit timers still
claimed and silences the YM2149 in the order in BINARIES.md 5.3.
With `YMXR_AEOI=1` also restore the MFP vector register.

**15.5** Save and restore implicit timer settings as in BINARIES.md
5.2. The SNDH core performs these duties for its host.

---

## 16. The scripts

**16.1 `ym/play.sh [options] tune [more ...] [out.wav]`** plays
dumps and tune files under Hatari with sound. After the first input,
`.ym` and `.ymxr` names (case insensitive) add subtunes in order.
Any other name selects recording. `ym/avi.py` extracts WAV audio and
the last frame as a PNG with the same stem.

Use `ymxr-multi` for several inputs. Name subtunes by file stem.
Select them as in 13.1. Report the temporary directory on standard
error as `ym/play.sh: TUNE.SND and TUNE.PRG are under <dir>`.

| Options | Destination |
|---|---|
| `-kK`, `-mN`, `-rRR`, `-r`, `-copies[S]` | `ym-to-ymxr` for dumps only. For sets also pass `-mN` to `ymxr-multi` and pass `-copies[S]` only there. |
| `-tTITLE`, `-cCOMPOSER`, `-perf`, `-lean`, `-vbl`, `-tc`, `-carried` | `ymxr-sndh`. Default title is the first file stem. |
| `-vN` | Stop after N frames. Parse `-vbl` first. |
| `-silent` | Every tool |
| `-h` | Print script header and exit 0. Missing input prints it and exits 2. |

Exit 2 on these errors.

| Condition | Message |
|---|---|
| Packing flags with a tune file | `ym/play.sh: <name> is a tune file, and -k, -m and -r pack one` |
| Two recording names | `ym/play.sh: <a> and <b> both name a file to record to` |
| Unknown flag | `ym/play.sh does not read <option>` |

**16.2 `ym/play-ymxs.sh [options] [tune.ymxs] [out.wav]`** reads a
`.ymxs` or `.json` file or standard input. Run `ymxs-to-prg`, then
Hatari as in 16.1. A second input reports `<a> and <b> both name a
structure; a multi's tunes are its subtunes`, exit 2.

The script handles `-rROWS`, `-vN`, `-silent` and `-h`. Forward `-kK`,
`-mN`, `-copies[S]`, `-tTITLE`, `-cCOMPOSER`, `-perf`, `-lean`,
`-pcrel`, `-abs`, `-vbl`, `-tc` and `-carried`. Parse `-vbl` before
`-vN`.

**16.3 `ym/hatari.sh WORK [VBLS] [out.wav]`** runs `WORK/TUNE.PRG`
for both play scripts. Use these Hatari options.

```sh
--tos $TOS --machine st --cpuclock 8 --cpu-exact on --compatible on
--memsize 4 --sound 44100 --ym-mixing model --disk-a "" --disk-b ""
--confirm-quit off --alert-level fatal --log-level fatal
```

For VBLS add `--run-vbls VBLS`. For WAV output also add
`--fast-forward on --avirecord --avi-vcodec png --png-level 1
--avi-file WORK/run.avi` and extract audio as in 16.1.

**16.4 `ym/cost.sh [-lean] [-silent] tune.ymxr [more ...]`** reports
one play cost per tune via `ym/cost.py` (performance.md). Build an
SNDH with `-perf` and optional `-lean`, then a program. Trace background
colour writes in Hatari for `VBLS` frames (default 1,500), both drives
off. Unknown option prints `ym/cost.sh does not read <option>`, exit 2.

**16.5 `Binaries DIR... [-aRMAC] [-sSOURCES]`** runs `org.ymxr.Binaries`.
Assemble cores, stubs and clock into each DIR with
`rmac -m68000 -fr -i68k <defines> -o`. Override `rmac` on the path
with `-aRMAC` and `68k` with `-sSOURCES`. Report `%-38s %5d bytes` per
binary. Maven writes `target/classes/org/ymxr/68k` and `go/binaries/data`.

Unknown flags or missing directories print usage, exit 2. Assembly
failure exits 1 with `binaries: no <file> assembled from <source> with
an assembler at <rmac>: <message>. The build needs rmac, and
-Drmac=PATH names another.`

**16.6 `bin/ymxr-set [options] tune.ym [more.ym ...]`** runs the
pipeline (14.1) on one set. Write the TOS program to standard output.
Use dump order and recorded names (11.1).

On first use run `go build` into `target/go` (19.3). Rebuild for newer
Go sources, module files or binaries. Build output goes to standard
error. Use `-rowsN` for program length because `-rRR` sets repeat.

| option | reaches |
|---|---|
| `-kK`, `-rRR`, `-r` | `ym-to-ymxr` (4, 5) |
| `-mN` | `ym-to-ymxr` and `ymxr-multi` (4.2, 11.1) |
| `-copies[S]` | `ymxr-multi`, which packs each table again through the set's ring (4.3, 4.7) |
| `-nNAME`, the i-th naming the i-th dump | `ymxr-multi` (11.1) |
| `-tTITLE`, `-cCOMPOSER`, `-wWRITER`, `-perf`, `-lean`, `-pcrel`, `-abs`, `-vbl`, `-tc`, `-carried` | `ymxr-sndh` (12) |
| `-rowsN`, the rows the program plays | `ymxr-prg` as `-rN` (13.1) |
| `-silent` | every tool (3.3) |

`-h`, `-help` and `--help` print the script header and exit 0.
Ignore `-link`. A tool failure propagates its exit code with empty
standard output.

| Condition | Exit | Standard error |
|---|---|---|
| No dumps | 2 | Script header |
| Unknown flag | 2 | `bin/ymxr-set does not read <option>` |
| `-vbl` and `-tc` | 2 | `<script>: -vbl and -tc name two clocks` |
| 100 or more dumps | 1 | `bin/ymxr-set: N dumps, and an SNDH file has 99 subtunes at most` |
| Go missing at build time | 2 | `bin/ymxr-set: the Go tools need go on the path` |

---

## 17. The rigs

**17.1 `68k/test/emu/test_ymxr.py [mode] [tune ...]`** converts dumps
(5.1) and reads `.ymxr` files directly. Report unsupported formats
separately from playback failures. Name each failed tune and continue.

Bind each tune with `ymxr-bind`. Compare the emulated 68000 (Unicorn)
with a model of SPEC.md 4 and 5 built from the tune tables.

- Per frame, compare chip writes in order, timer programming and
  handler positions. Include each start sync after its effect step
  (SPEC.md 4.3 step 7).
- Schedule ticks at model times in place of hardware interrupts.
  Check every tick write and, before each sync tick, the handler's
  sync length word (SPEC.md 5.1).
- For RR = R, call play once more after the last row. Require -1
  and unchanged registers.

| Additional case | Check |
|---|---|
| Tick before any start | Write `$80` to R0 and stop the timer (SPEC.md 5.2.1). |
| Tick during a frame | Choose a row that changes the tick write. Fire before each effect step and after the last. Report the number of boundaries tested (SPEC.md 4.2.1). |
| First start with place reset clear | Generate a tune to check the initial place (SPEC.md 4.1 step 4). Dump conversion omits this case. |
| Fourteen deferred start tunes | Generate and play with deferred starts enabled (SPEC.md 4.8). Compare sizes with performance.md. |

Compare cycle costs in performance.md and plan.md within 5%. Compare
sizes and counts of frames, ticks and pages exactly.

| Rig option | Value | Unit |
|---|---|---|
| `-generated` | 20 | Tunes by default |
| `-seed` | 0 | First seed by default |
| `-onlyswitches` | 24 | Frames after a switch |

| Option | What to run |
|---|---|
| No option | Named dumps or the eleven in `ym/test` |
| `-corpus[N]` | Without named tunes, sort the F `.ym` files directly under `YM_CORPUS` by name (extension case insensitive). From index 0 select up to N files (default 40) at stride max(1, floor(F/N)). |
| `-generated[N]` | [Generate N tunes](#generated-tunes) in place of fixtures. Skip preliminary checks. |
| `-seedS` | Tune I uses seed S + I, starting at I = 0. |
| `-framesN` | Limit each tune to N frames. |
| `-onlyNAMES` | [Select checks by name](#selecting-checks) after one player build. |
| `-cycles` | [Compare cycle costs](#cycle-counts) with performance.md and plan.md. |
| `-refill` | Add refill costs inside and outside the ST4 decoder and count parsed operations in the same pass. Compare with the figures outside the play-call table in performance.md. Check the eleven fixtures as a set, separating tunes shorter than their image period. Check other tunes individually. |
| `-hatari` | Compare VBL frames with the model under Hatari. See [trace checks](#hatari-trace-checks). |
| `-stub` | Compare Timer C and VBL playback at 50 Hz, then check the timer at 60 Hz. See [program clocks](#program-clocks). |
| `-ring` | Compare buffered and plain playback under Hatari. See [ring traces](#ring-traces). |
| `-advance` | Check [buffered playback](#buffered-playback) without ticks on the emulated 68000. |
| `-ticked` | Repeat `-advance` with ticks and compare timer predictions with the running timers. |
| `-split` | Compare advance, buffered play and unbuffered play on the emulated 68000 without ticks. Use the `-advance` tunes or named files, up to 3,000 frames each. Report means, peaks and combined overhead. List exceptions within the [split limits](performance.md#a-buffered-core) and fail beyond tolerance. Check each published row against the matching core switches (`plain` by default, including `-periodQ` from `YMXR_FLAGS` when set). Frame counts must match and cycles must agree within 5%. With `-near`, also report peak and mean play for frames starting with a test. |
| `-mixed-clock` | Check a 50/60 Hz set at 300 callbacks per second through the SNDH play entries and in a program under Hatari. Verify both rates, subtune changes and the row limit. |
| `-clock` | Profile the [Timer C handler](#program-clocks) in Hatari. |
| `-cost` | Check [raster monitor measurements](#raster-monitor-measurements) against performance.md. |
| `-xpatch` | Build `68k/test/st` with its `build.py`. Run twice in the same directory under cycle-exact Hatari (8 MHz ST, image from `TOS`). Create `XPATCH.TXT` on the first run and append on the second. Compare each case, level and counts N, O and X with `68k/test/st/README.md`. Check its example opening and case lines and compare each run's console lines with the file. |
| `-perf` | Compare the raster monitor build with the model. |
| `-lean` | Compare the `YMXR_NEST=0`, `YMXR_AEOI=1` build with the model. |
| `-defer` | Use `YMXR_DEFER=1` for every tune. By default, use it only for effects byte bit 4 after init returns -1 on the build without it. |
| `-map` | Use `YMXR_MAP=1` for every tune. By default, use it only for effects byte bit 5 after init returns -1 on the build without it. |
| `-lazy`, `-restore[G]` | Compare `ymxr-bind` output with the model after adding implicit claims (4.8). See [claim checks](#claim-checks). |
| `-kit` | Compare named tune files or the conformance kit with `ymxr-trace` frame by frame. Check the first record line against the header. Skip playback of `wrong-version.ymxr`. Require a nonzero exit and empty output from `ymxr-trace` and rejection by `ymxr-bind`. |
| `-linked` | Compare the model with the player extracted from each tune's linked SNDH file (LINKER.md). See [linked players](#linked-players). |

Pass the number directly after `-corpus`, `-generated` or `-seed`, or as
the next argument.

### Generated tunes

Use `-generated[N]` alone or with `-linked`, `-seedS` and `-framesN`. A
named tune, `-corpus`, `-kit` or `-only` conflicts with `-generated`.

**Inputs.** For seed T use only Python's `random()` for draws.
Each generated tune or subtune set passes the YMXS writer checks (7.2)
before conversion with `ymxs-to-ymxr`. The generator then edits rows and
changes source layouts. Subtunes can repeat or play once, use mappings or
identity and start immediately or defer a start.

- Each timer uses targets of one width and a separate set of registers.
  The repeat row starts or stops every timer.
- Starts cover every source shape on idle and running timers, both
  immediate and deferred. Some set only the source column at the running
  rate with both resets clear. Some rows set only the target.
- Other rows retune, stop or switch mappings between transformations or to
  and from identity. Starts under a cut and recuts use a separate
  generator so disabling cuts reproduces the earlier sequences.

**Checks.** Play at most one pass and one loop per subtune, subject to
`-framesN`. Compare each frame with the reader's record and each tick with
the model, including ticks within a frame. Print frames and ticks per
subtune. With `-linked`, link a set as one and print the core and omitted
blocks before its subtunes.

**Results.** Report operation counts for played rows, totals for repeating
tunes, tunes that play once and sets, and the shapes, effects and targets
started. With `-linked`, list each core, the tunes linked from it and the
blocks omitted by all of them. Finish with passing tune and subtune
counts, the seed and Python version.

**Reproducing a failure.** Find the printed `ymxr-generated-T-` directory
under `YMXR_GENERATED` or the system temporary directory. It contains each
subtune's structure, tune file, row edits and source layouts. The report
includes the path, seed, Python version and position in the run. Use
`-generated1 -seedT` for that tune alone.

### Selecting checks

Pass a comma-separated list to `-onlyNAMES`. Unknown names are errors. The
rig builds once and runs the selected checks in this order. Add `tunes` to
play the requested tunes after the checks.

`cores`, `sets`, `switches`, `unplaced`, `deferred`, `cutting`, `copying`,
`mapped`, `fallbacks`, `deferred_sizes`, `mapped_sizes`, `absolute_sizes`,
`halves`, `voices`, `widekept`, `envelope`, `wholebyte`, `outofreach`,
`sizes`, `claims`, `bars`, `program`, `tunes`.

- `-onlysizes` counts calls and ticks on `ym/test` with the default and
  [patched players](sizes.md#one-copy-of-steps-6-and-7).
- `switches` combines the 50 Hz kit tunes in one SNDH file. Switch between
  every pair as the program stub does (BINARIES.md 4.7), including during
  playback and with a deferred start hook in a handler. Compare the next
  subtune with standalone playback for the frame count above, firing ticks
  as the timers run.
- `claims` binds seven kit tunes with `-lazy -restore2`. Compare builds
  with and without lookup, retaining other switches. Check every call end,
  claim, restore, level 7 window and mask write with the DTX cycle counter
  against the claim list section of performance.md.
- `bars` runs 18 raster monitor tunes for up to 400 frames each. Use DTX
  cycles to check each handler's preceding cost word against its ticks,
  each yellow bar against the frame's tick load and bar calculation costs
  against performance.md.
- `program` runs complete `ymxs-to-prg` programs with several subtunes on
  the emulated 68000 with TOS calls, VBL, Timer C and key bytes. Test
  `-rROWS` across subtune changes at 50 and 60 Hz and names beginning with
  tag letters. Check the digit entry pause at 50, 60 and 200 Hz and across
  a subtune end. For a key pressed at startup, test release during the
  tune and at the end.

### Cycle counts

`-cycles` uses the DTX counter in `DTX_REPO/68k/test/emu`. Compare whole
tunes packed with default settings against performance.md. With `-frames`
or any `YMXR_FLAGS` option except `-periodQ`, print measurements only.

**Frame and tick costs.** Count play, DTX advance and tick handlers.
Separate effect and register steps on each frame. The dense comparison
uses fourteen set-column writes and a set-bit test before effect steps on
rows with all effect columns clear.

- For the eleven fixtures, compare per-frame column costs and savings,
  write costs and current and previous test costs with the YMX comparison.
- For `envelope`, `envelope-counted` and `counted`, compare marked and
  counted ticks with the two-column counted tick figures. Use the
  assembled build's column and check handler and player sizes. `-cycles
  -abs` uses the absolute build's tables.
- For plan.md, count register steps instruction by instruction on every
  fixture row with the same cycle table. Require equality with the rig on
  every frame. Over 40,000 rows per tune, check unset groups, the three
  gates and the parts of a sample tick.

**Lookup and cuts.** With `-cycles -map`, compare the fixtures with frame
remap costs. For tunes that map values, check ticks through a
transformation in the matching build column (default, `-lean` or `-abs`).

On the default build also check these cases.

- Compare row reads, starts and remaps using a page, a copy or a switch.
  Include page copies at frame time when pages exceed reach. On players
  without lookup, start another copy of a source at the running row with
  and without deferred start.
- Compare each tune's peak call, period and unit with the frame remap and
  34-column sections.
- For cut tests without deferred starts, compare ticks and starts under a
  cut, recuts at the frame and each tune's peak call with the cut section.

**Sync.** With no tune argument, `-kit -cycles` checks ticks on sync
targets and syncs at a start. Count from the select site's `bsr.w` to the
next instruction, grouped by source, sync length and timer. Count the
voice row read separately and check every select left to the call site.

### Program clocks

**`-stub`.** At 50 Hz, convert each tune with `ymxr-sndh` and build two
600-row programs with `ymxr-prg`. Use Timer C from the clock tag for one
and `-vbl` for the other. Compare the ordered frame writes under Hatari,
allowing for the phase of the first and last rows. Count tick writes
separately because their positions between rows vary by clock.

At 60 Hz, check the gaps between clears of the MFP in-service bit. The
stub uses 240 ticks per second (BINARIES.md 4.10), or 4.167 ms per tick.
The operating system's 200 Hz clock uses 5 ms.

**`-clock`.** Profile `Circus Attractions 2` for 1,000 VBLs at each rate.
At 50 Hz the handler plays a row every third tick and at 60 Hz every
fourth tick. Compare cycles per tick and the routine around play per row
with the program clock figures in performance.md, within one cycle. Use
both runs to calculate the cost of a tick without a row and match one of
the two published values.

### Ring traces

`-ring` builds 500-row programs at 50 Hz with `ymxr-prg -vbl`. Trace the
chip and MFP for 900 VBLs under Hatari in each configuration.

| Build | Ring |
|---|---|
| Linked, unbuffered | None |
| Buffered, `-fill` | Key loop fills 4 frames ahead. Header uses PAL VBL length and subtune G. |
| Buffered, `-fill1f` | One frame ahead in two slots of the largest subtune S (13.1). |

Count writes from `ymxr_handlers` up to the start code or core end as tick
writes. All others are frame writes. Tick counts are separate because
buffered play writes start operands and timers earlier. An intervening
tick can read a different row.

A frame write of $DF to ISRB marks a play call. Before the first mark,
pair writes by frame from the program's first write. Between marks, pair
them by call and frame relative to the mark. Require equal registers,
values, order and frame positions, including the frame of each play call.

Report and allow two startup differences.

- If buffered startup crosses a VBL, the first play call and all later
  calls can occur one frame later.
- If an empty ring produces just a mark, omit that call from pairing and
  shift later calls by one frame. Omit the final unbuffered frame and
  buffered stop. An empty call after two played frames is an error.

Without tune arguments, use `chambers`, `claims`, `counted`, `envelope`,
`envelope-counted`, `preempt`, `plays-once`, `Turrican - world 4-3` and
`Synergy Credits`. Select other cores with `-abs`, `-cb` and `-perf`. Tune
effects select deferred start and lookup.

### Buffered playback

**`-advance`.** Use named tunes or the kit, fixtures, `ym/square-sync` and
`ym/rhyme` if present. Add `-corpus` for a sample. Select builds with
`-abs`, `-defer` and `-map`. Skip tunes whose unbuffered init returns -1.

1. Fill a ring 4 frames ahead. The next advance returns 0. Compare each
   play call's result and chip and MFP writes with unbuffered play.
2. On an empty ring with busy set, play leaves the chip, MFP and read
   index unchanged. With busy clear, play prepares and runs one frame.
3. Advance two frames every other frame to the end of the tune. Without a
   header, init uses two slots in the workspace.

For both rings, verify the slot count from the ring size and S at the
selected G (BINARIES.md 2.12). Every frame must fit. Advance must leave
the chip, MFP and timer vectors unread and unchanged.

With `-defer`, before the frame in which the model switches a start, run
its installer on each player through a spare vector. Stop each timer the
model has stopped, matching the tick's result.

**`-ticked`.** Run advance once per frame, then two frames every other
frame. Compare chip and MFP writes at each call and tick. Verify that a
value written into the next slot's register block reaches the chip at
play.

After a row changes a tracked timer, compare the predicted next tick,
period, main counter, subsequent ticks and halt with the timer. Report
each differing read with both halt times and fail the tune. The warnings
in 12.5 list the same reads at the same L. Both exclude a recut's read of
a nonzero select for a start the model missed.

| Option | Play timing |
|---|---|
| `-hostc` | Use the program stub's timer calls with L set to 0 in the header. |
| `-hostcl` | Use the same calls with L set to the timer frame length. |
| `-lengthL` | Space calls L apart. |
| `-near` | Test events at frame start with G set to 2,048 MFP cycles unless overridden. |

See [near events](buffered.md#tests) for `-nearj`, `-neara` and `-neart`.
With `-neara` the tick is latched at level 6. Compare the number of early
events with the rig. For a pending switch, preserve the timer bits of
`$FFFFFA1D` until the late routine writes the select at the tick, up to G
after the call.

### Claim checks

For version 16, check the list with each fill option and with neither.
Init claims implicit timers and those listed for init. A listed timer
retains the host vector until its claim and between each restore and the
next claim. Entries run at the end of the row's call. A new claim sets the
vector back to the handler that the restore replaced. Stop restores all
host vectors, control registers, enable registers and mask registers to
their pre-init values.

### Linked players

`-linked` first compares the tool's core with the rig's link of the
assembled core, apart from patched longs. The embedded player must match
the standalone assembly. Preliminary checks cover only deferred starts,
mapped tunes and cuts, each on the player linked for that tune. The same
comparison applies to `-corpus` dumps and `-generated` tunes.

### Raster monitor measurements

`-cost` uses `ym/cost.sh` for the runs in performance.md.

- On the monitor core, use the VBL and initial call counts in the YMX
  comparison for `Synergy Credits` and `Turrican - world 4-3`. Compare the
  mean, 99th percentile and maximum with the YMXR rows. Check the peak for
  `Synergy Credits` at unit 1 over the same run.
- Allow 2 cycles for a mean and 64 for a single call. Depending on the
  operating system selected by `TOS`, tick entry and `rte` can fall inside
  or outside the call.
- On the plain core, play `DBA 2` from the VBL for the frame count in the
  raster monitor section. Compare the shortest delay from VBL to the first
  chip write of the frame procedure. Allow one shifter bus slot (4 cycles)
  for VBL phase.

### Hatari trace checks

At 50 Hz run `ymxr-sndh -vbl` and `ymxr-prg` with 2,000 rows. Split
chip writes at each VBL. Without file arguments, run the fixtures,
then these kit tunes, then `ym/square-sync`. The extra tunes cover
targets and operations absent from the dumps.

`voices`, `counted`, `envelope-counted`, `deferred`, `mapped`, `cut`,
`cuts`, `copy-from-frame`, `sync`, `sync-targets`, `sync-volume`,
`sync-even`, `sync-heads`, `sync-copies`, `sync-starts` and
`sync-start-copies`.

Effects bit 4 selects deferred starts. Count installer writes in the
invoking tick. Bits 5 to 7 select lookup. For steps without timer
writes (recuts or remaps), use the latest tick consistent with later
ticks. Stop at the last row for play once. In frames without chip writes
allow step 4 before or after ticks.

For sync length n (SPEC.md 1.12.3), check successive writes.

| Write | Value | Timing |
|---|---|---|
| Fine | 2 | First write |
| Coarse | 0 | Less than 32 cycles later |
| Coarse | 15 | 64n cycles after first write |
| Fine | Fine value | Less than 32 cycles later |
| Coarse | Coarse value | Less than 32 cycles later |

Frame syncs use the current length. For tick syncs, try each position
of the row change among the ticks (SPEC.md 4.4.1, 5.1). Use the previous
length and copied values before that point and current ones after.
Distinguish the first tick after a start or change from later ticks.

Count sync at start among frame syncs and use the row's length
(SPEC.md 4.3 step 7). The effect step includes the writes. Measure from
the timer select bus access to write 1 (`SSTART_CYCLES`). Subtract one
period from the delay to the first tick's write 1. Estimate the period
from the median spacing of the next seven ticks. A tick between stop
writes reads the ending source.

| Start sync | Default cycles | `-perf` cycles | Median tolerance across starts |
|---|---|---|---|
| Write 1 | 168 | 200 | 5 steps |

Count and report gaps across the following stamps separately. Exclude
them from timing checks. In Hatari 2.6.1 (`src/video.c`), video counter
restart during MFP access delays stamps until the end-of-line interrupt
by the elapsed access time.

| Trace line | First write cycles | Next write from | Restart | End of line | End of interrupt delay |
|---|---|---|---|---|---|
| 310 | 56 to 411 | 400 | 56 | 400 | 12 |

For `sync-volume` under `-abs` with the four-write sync of 0.24.2,
the sound clock recorded 163,585 syncs at intervals of 32, 32n and 32
cycles. Ten traces had a first gap of 20 cycles with write 1 stamped
at cycle 384 of line 310. The matched write reached the chip 12 cycles
before its stamp.

**17.2 `ym/keys.py [--keep]`** checks subtune selection (BINARIES.md
4.6 step 4). Run twelve subtunes in headless Hatari. Each writes its
number to R0. Send keys through the command FIFO and check the chip
trace.

- RIGHT and DOWN advance. LEFT and UP go back. Both directions wrap.
- Two digits within the pause select 12. A digit that cannot begin
  a valid two-digit number selects immediately.

Hatari exits at the VBL limit without a dialog. Kill overdue runs.
`--keep` preserves the work directory. Exit 2 for missing `HATARI` or
`TOS` (16.3), 1 for a wrong subtune.

### Build checks

`YMXR_FLAGS` adds conversion flags. Each build runs `RigCallsTest`.
For job counts and sharding see 19.2 and 19.6.

| Input | Run |
|---|---|
| Two built tunes | `-frames24` on all 32 combinations of `-abs`, `-lean`, `-perf`, `-defer` and `-map`, including plain, each with and without `-lazy -restore2` (4.8, 12.1) |
| Kit | `-kit -frames24` |
| Kit, deferred starts, mappings and cuts | `-linked -kit -defer -map` with `-frames24` |
| Generated tunes | `-linked -generated20 -seed0` |
| Full `Turrican 2 - world completed 1` | `-refill` against performance.md, including a source refill |

Both linked runs cover all sixteen combinations of `-abs`, `-lean`,
`-perf` and the fill. The workflow also checks the eleven refill
fixtures and the absolute build (`-cycles -abs`).

For `-stub`, `-hatari`, `-clock`, `-cost` and `-xpatch`, the workflow
uses Hatari 2.6.1 built from its tag with PAL EmuTOS 1.4 for a 50 Hz
boot. For local TOS 2.06 set `TOS` to the image.

- `--fast-boot on` skips the TOS 2.06 memory test to meet the startup
  VBL limit. `--drive-a off --drive-b off` disables disk access.
- `--confirm-quit off --alert-level fatal` limits dialogs to fatal
  messages. Close standard input and time out stalled runs.
- `SDL_VIDEODRIVER` and `SDL_AUDIODRIVER` default to `dummy` for
  headless, silent playback.

---

## 18. The measurements

**18.1 `ym/convert.py corpus|envelope|frame`** converts the corpus and
prints the figures in experiments.md. `JOBS` sets concurrency,
`DTX_WRITE` the writer, `DTX_RING` the ring and `DTX_COPIES` the copies
flag.

**18.2 `ym/cost.py trace.txt`** reports each play call's span from
Hatari background writes (`-perf`, `--trace video_color`, performance.md).

**18.3 `ym/halves.py trace.txt`** reads `psg_write,video_vbl`. For each
written volume register report square wave edges, median half-period
and outliers.

**18.4 `ym/writes.py a.txt b.txt`** compares two such traces per
register. Report whether value sequences match and where they diverge,
counting from the first frame with a player write.

**18.5 `ym/avi.py in.avi out.wav [frame.png]`** extracts Hatari audio
as WAV and optionally the last frame as PNG.

**18.6 `ym/whole-byte.py`** generates six 800-row sections at 50 Hz.
The first uses frame writes alone. The next four exercise version 5
full-byte registers (SPEC.md 3.1.6). In the sixth one timer writes
both envelope bytes (version 6, SPEC.md 2.1.3). See experiments.md.

```sh
python3 ym/whole-byte.py | bin/ymxs-to-prg -r4800 > dist/whole/TUNE.PRG
```

**18.7 `ym/measure.py`** scans `YM_CORPUS` with the reader also used
by `ym/convert.py`. Count these events across frames (SPEC.md 1.2
to 1.7).

- Per voice, coarse changes with fine unchanged, fine changes to 0,
  level changes and envelope-bit-only changes.
- Shape writes and repeats of the current shape. Compare shape column
  changes alone, with flags beside the period bytes and with separate
  period set bits.
- Tunes with constant envelope or noise period. Count frames at
  envelope period 0 and the subset with a voice using the envelope.

---

## 19. The two trees

**19.1** Java reference sources are in `src/main/java/org/ymxr/`.
The Go module `github.com/odipar/ymxr/go` is in `go/`. Tag its version
alongside the release, e.g. `go/v0.1.0` and `v0.1.0`.

**19.2 Java.** Install Java 23, Maven and rmac (`-Drmac=PATH`).
Run `mvn install` in each dependency checkout below.

Each `bin/<tool>` passes the class (2.1) and arguments to `bin/run`.
Rebuild if `target/classes/.built`, `target/classpath` or a required
core in `target/classes/org/ymxr/68k` is missing. Also rebuild for
newer files under `src/main/java`, `go/help` or `68k/player`, newer
`68k/*.S` sources or a newer `pom.xml`.

1. Lock by creating `target/.building`. Retry every second for 180
   seconds, then exit 2 with `run: a build has kept <lock> for three
   minutes`.
2. Run `mvn -q process-classes dependency:build-classpath` with standard
   input closed. Release the lock.
3. Run the class with `java -ea`.

| Dependency | Maven version | Go module |
|---|---|---|
| DTX | 0.17.0 | `github.com/odipar/dtx/go v0.17.0` |
| YMXS | 0.14.1 | `github.com/odipar/ymxs/go v0.14.1` |

Start `.github/workflows/test.yml` manually in Actions or with
`gh workflow run test.yml`. Pushes do not trigger it. The first job
caches Maven Central plugins and libraries. Twenty jobs can then run
in parallel in a public repository with Go, rmac, unicorn and DTX's
`dtx-write`.

| Jobs | Checks |
|---|---|
| 1 | `bin/suite '-Dtest=!RigCallsTest'` |
| 1 | `bin/suite -Dtest=RigCallsTest -Drig.shard=none` |
| 8 | Built tunes on 64 cores |
| 4 | Linked kit on 16 switch combinations |
| 2 | Linked generated tunes on 16 combinations |
| 1 | `test_ymxr.py -refill` on eleven fixtures |
| 1 | `-cycles -abs` for the absolute build |
| 1 | `-cycles -map` for lookup and cuts |
| 1 | `-stub`, `-hatari`, `-clock`, `-cost`, `-xpatch` under Hatari and EmuTOS (17) |

Each matrix job runs one `RigCallsTest` method via `bin/suite` with
`-Drig.shard=k/n` (19.6).

**19.3 Go.** From `go/`, `go build ./cmd/...` fetches the modules
above and builds standalone commands with the 68000 binaries and
DTX's fifty-eight images embedded.

**19.4 Parity.** `ParityTest` compares Java and Go exit codes, output
bytes and standard error excluding progress. It skips without `go`
on the path or a Java build.

- For each `ym/test` dump check `ym-to-ymxs`, `ym-to-ymxr`,
  `ymxs-to-ymxr`, `ymxr-bind`, `ymxr-sndh`, `ymxr-prg`,
  `ymxr-trace -r200` and `ymxr-check`.
- Flag cases include `-k1`, `-m480`, `-r`, `-r100`, `-copies`,
  `-k1 -m1129 -copies`, `-tOne -cTwo -perf`, `-lean` and `-r2000`.
- Check two tune files through `ymxr-multi`, `ymxr-sndh` and `ymxr-prg`.

**19.5 Where the trees differ.**

| input | the Java tree | the Go tree |
|---|---|---|
| a dump whose slots name a 128th source | the counted note `N effect frames dropped: a tune names at most 127 sources` | `... at most 0 sources` |
| `ymxr-check` on a named file that is absent | the verdict `unreadable: <message>`, counted as a dump, exit 1 | the error `<stat message>`, exit 2, before any verdict |
| `ymxr-check` on a named file that is present and fails to read | `unreadable: <message>` | `unreadable: <file name>` |
| `ymxr-check` with a flag the converter rejects | the verdict `the converter fails on it: not a flag of the tool: X` (8.4) | the verdict `not a flag of the tool: X` |
| `ymxr-check` on an LHA archive that fails to unpack | `the archive does not unpack: <message>`, counted as a dump | `neither a YM3!/YM3b/YM5!/YM6! dump nor a tune file`, uncounted |
| `ymxr-check` on several files | read in parallel | read in order |
| Packing report, sync length columns 38 to 40 | `voice A sync length` through `voice C sync length` | `effect 4 cut` through `effect 6 cut` |
| the ring of `-mN` | `Math.round` of a float | a float64 plus 0.5, equal for N of 0 upward |

In both trees the packing report labels sync lengths at 30 to 32 as
mappings 0 to 2. At 34 to 36 it labels them as cuts 0 to 2 with
mappings or cuts 4 to 6 without mappings. Use the column layout in
SPEC.md 3.3.5 to identify lengths.

**19.6 Full suite.** `bin/suite [maven argument ...]` runs locally.
Use the `pom.xml` dependency releases (19.2). Other DTX packers may
produce different bytes.

1. Require `go`, `python3` with unicorn, rmac (path or `RMAC`), the
   packer (path or `DTX_WRITE`), a built `DTX_REPO` and a `YMXS_REPO`
   checkout for conformance checks in both languages. Exit 2 for a
   missing prerequisite or files listed by `gofmt -l go`.
2. Run `go test ./...` in `go/`. Exit 1 on failure.
3. If requested, run `mvn clean` separately before creating logs in
   `target/`. Build the cores, classpath and `.built` as in 19.2.
4. Run Maven tests with `-Dexec.skip=true` to avoid reassembly.
   Report skipped tests from the log and exit 1 if any skipped.

By default `RigCallsTest` covers 64 cores and 16 switch combinations.
`-Drig.shard=k/n` selects indices with remainder k modulo n (0 ≤ k < n).
`none` skips the matrix. `-Drig.parallel=N` limits concurrent runs per
factory to N, defaulting to the JVM processor count. Each test reads
the output of its run.

---

## 20. A release

**20.1** `release/publish.sh [version]` builds sixteen Go tools. Use
the first `<version>` in `pom.xml` if omitted. Write one
`ymxr-tools-<platform>-v<version>.zip` per platform under `dist/release`.

- Native targets are `win-x64`, `win-arm64`, `osx-x64`, `osx-arm64`,
  `linux-x64` and `linux-arm64`. Windows executables end in `.exe`.
- `wasm` packages the module and scripts (20.5 to 20.7).
- `TARGETS` restricts the seven targets to a space-separated list.
  `OUT` replaces `dist`.

Require each binary listed in `go/binaries/binaries.go` under
`go/binaries/data`. Exit 1 for these errors.

| Condition | Message |
|---|---|
| Unknown target | `publish: <target> is not a platform this builds` |
| Missing binary | `publish: <path> is not built: run mvn process-classes` |
| Empty list | `publish: go/binaries/binaries.go names no binary` |

After packaging, write the manifest (20.2). On macOS or Linux x64 or
arm64 with a matching build, run `ym/test/Turrican - world 4-3.ym`
through `ym-to-ymxs` and `ymxs-to-prg` from outside the repository
with an empty environment. Print program bytes. Repeat under Node if
`wasm` was built and `node` is on the path (20.6).

**20.2** `release/manifest.sh VERSION DIR` writes archive names, sizes,
SHA256 hashes, contents and commit (`COMMIT` or `HEAD`) to
`DIR/MANIFEST.txt`.

**20.3** Tag the release commit `v<version>` with message
`YMXR <version>` and the module tag `go/v<version>` (19.1). Publish
all seven archives and `MANIFEST.txt`.

**20.4** Use the newest [release entry](RELEASES.md) as release text.

**20.5 WebAssembly.** Build `go/wasm` with `GOOS=wasip1 GOARCH=wasm`.
The WASI preview 1 module `ymxr.wasm` runs any of the sixteen tools.
Pass the tool name first, then its usual arguments. An unknown name
prints `ymxr: the first argument names a tool:` and the sixteen names,
then exits 2. Use `ymxs-check` (22) before exporting from a page.

`WasmTest` compares bytes, reports and exit codes under Node with the
native tools. It checks every dump through `ym-to-ymxs` and `ym-to-ymxr`,
then each structure through `ymxs-to-ymxr`, `ymxs-to-sndh`, `ymxs-to-prg`
and `ymxs-check`. For the nine YMXR commands outside the three YMXS
exports, coverage includes one sample dump and named files. Other cases
cover lookup cores with mappings, a warning and invalid input.

WASI prints `No such file or directory` where macOS and Linux print
`no such file or directory`.

**20.6 Scripts in `wasm/`.**

| Script | Function |
|---|---|
| `ymxr-wasi.js` | Implements 21 WASI imports for workers and Node. Buffers standard input, output and error. Mounts caller files read-only at `/`. |
| `ymxr-worker.js` | Runs page tools and packs column groups for both runners. |
| `ymxr.js` | Exports the page interface below as an ES module. |
| `ymxr-node.mjs` | Runs the native command line under Node. Loads the adjacent module or `YMXR_WASM`. Makes file and directory arguments available to the tool. |

`run(tool, flags, input, options)` resolves to
`{ exitCode, output, report }`. Options are `onReport`, `files` and
`signal`. Use `runTool(tool, flags, input, onReport)` for a callback
alone. Page calls run sequentially in request order. Cancelling via
`signal` or `stop()` ends the workers. The next call starts a new worker.

For large `ymxs-to-prg` exports both runners distribute live columns
among up to eight workers. DTX4 and DTX5 pack all live columns together
(4.9) in a single tool. The writer selects the ring and assembles the
program. Under Node, `src/test/js/ymxr.test.mjs` uses worker threads to
check page output, reports, queue order, invalid calls and cancellation.

**20.7** `ymxr-tools-wasm-v<version>.zip` includes the module, four
scripts and [serving and usage instructions](../wasm/README.md).

---

## 21. The environment

| variable | names | read by |
|---|---|---|
| `YMXR_68K` | a directory of binaries in place of the embedded ones | the Go tools |
| `YMXR_FLAGS` | flags added to the rig's conversions | `test_ymxr.py` |
| `YMXR_JVM_FLAGS` | JVM flags added to each run of a Java tool, empty by default; `test_ymxr.py` sets `-XX:TieredStopAtLevel=1` for the tools it starts where it is unset | `bin/run` |
| `YMXR_TICKS` | set, each frame whose tick count differs from the rates' by more than 1 is printed | `test_ymxr.py -hatari` |
| `YMXR_GENERATED` | the folder a failing tune of the generator is written to, the system's temporary folder by default | `test_ymxr.py -generated` |
| `COMMIT` | the source commit recorded, `HEAD` by default | `release/manifest.sh` |
| `TARGETS`, `OUT` | 20.1 | `release/publish.sh` |
| `YM_CORPUS` | the corpus directory | `test_ymxr.py -corpus`, `ym/convert.py`, `ym/measure.py` |
| `RMAC` | the assembler, `rmac` by default | `test_ymxr.py` |
| `DTX_WRITE` | DTX's `dtx-write`, `dtx-write` by default | `test_ymxr.py`, `ym/convert.py` |
| `DTX_REPO` | the DTX checkout, `../DTX` by default | `test_ymxr.py -cycles`, `RigCallsTest`, `bin/suite` |
| `YMXS_REPO` | the YMXS checkout, `../YMXS` by default | `ParityTest`, `bin/suite` |
| `DTX_RING`, `DTX_COPIES`, `JOBS` | 18.1 | `ym/convert.py` |
| `HATARI`, `TOS` | the emulator, `hatari`, and a TOS image, `~/hatari-2.6.1_macos/tos-2.06.rom` | `ym/hatari.sh`, `ym/cost.sh`, `test_ymxr.py` |
| `VBLS` | the frames a run plays | `ym/cost.sh` |

---

## 22. YMXS's tools

**22.1** Both trees include four YMXS commands alongside the
twelve YMXR commands. For `ymxs-check`, `ymxs-merge`,
`ymxs-json-to-csv` and `ymxs-csv-to-json` use the inputs, outputs,
reports and errors in YMXS, doc/tools.md at the dependency version
in `pom.xml` and `go.mod` (19.2).

- Java classes (2.1) invoke the corresponding YMXS classes.
- Go copies each YMXS command's main function and uses the same
  packages. Remove dashes for the directory under `go/internal/cli`
  (`ymxsmerge` for `ymxs-merge`).

**22.2** Check `-help`, `-h` and `--help` first (3.8). Accept `-silent`.
For other arguments report the error in YMXS, doc/tools.md 3.2 and
exit 2.
