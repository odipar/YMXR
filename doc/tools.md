# YMXR command guide

[Choose a tool](#2-commands) by input and output. For a first
conversion, [build an Atari ST program](../README.md#getting-started).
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

**1.3** A *summary line* reports success on standard error. Each
tool defines the text after `<tool>: `. Notes can follow (3.7).

**1.4** The *report* excludes summaries, notes and warnings. Each
*heading* begins at the left margin. Each *row* uses `  %-22s %s`, two
spaces, a name padded to 22 characters, a space and a value.

**1.5** A *note* describes input without stopping processing. With
reports enabled, print `  note: ` followed by the text as it occurs.
With `-silent`, defer the note and prefix it with two spaces. Print
*counted notes* (5.6) last in either mode, also with two spaces.

**1.6** A *warning* comes from checking a structure (7.2, YMXS,
doc/tools.md 5) or modelling subtunes for SNDH or program output (12.5,
12.6).

**1.7** An *error* in input, invocation, reading or writing ends
processing with empty standard output. Prefix only the first line with
`<tool>: ` (7.1).

**1.8** Print `  <what> N of M (P%)` when the completed tenth
changes and at least one second has passed since start or the last
progress line. N of M steps are complete (P percent). Use `read` in
`ymxr-check` (8.5), `packing the columns` and M = 30 in 4.5.

**1.9** In summaries, reports and notes use singular only for 1
(`1 row`, `0 rows`, `2 rows`). Templates show plurals.

---

<a id="2-the-sixteen-tools"></a>

## 2. Commands

All commands accept `-silent` and `-help`. In the Flags column, a
command name includes all its flags. Use standard input unless
otherwise indicated (3.9). Section 7 accepts named files or successive
JSON structures. For `ymxr-sndh` and `ymxr-prg`, supply tune or multi
files or one file on standard input.

| Command | Input | Output | Flags |
|---|---|---|---|
| `ym-to-ymxr` | Dump | Tune (SPEC.md 3.3) | `-kK`, `-periodQ`, `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-dtx6`, `-capT`, `-rRR`, `-r` |
| `ym-to-ymxs` | Dump | Single-tune structure (6) | `-rROW`, `-r` |
| `ymxs-to-ymxr` | Structures | Tune or multi (BINARIES.md 0) | `-kK`, `-periodQ`, `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-dtx6`, `-capT`, `-perf` |
| `ymxs-to-sndh` | Structures | SNDH (BINARIES.md 3) | `ymxs-to-ymxr`, `ymxr-sndh` except `-host`, `-bank[N]` and `-useFILE` |
| `ymxs-to-prg` | Structures | TOS program (BINARIES.md 4) | `ymxs-to-sndh`, `-rROWS`, `-pal`, `-fill[N]`, `-fillNf`, `-noteTEXT` |
| `ymxr-check` | Dump, tune or named paths | Verdict per file | `ym-to-ymxr` |
| `ymxr-trace` | Tune | Record (SPEC.md 7) | `-rROWS` |
| `ymxr-layout` | Multi, bound tune, SNDH or program | Record (BINARIES.md 6) | - |
| `ymxr-bind` | Tune | Bound tune (BINARIES.md 1), host tune (BINARIES.md 7) | `-lazy`, `-restore[G]`, `-host`, `-useFILE` |
| `ymxr-multi` | Named tunes | Multi | `-nNAME`, `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-dtx6`, `-capT` |
| `ymxr-sndh` | Tunes or multis | SNDH, host player or resident bank (BINARIES.md 7) | `-tTITLE`, `-cCOMPOSER`, `-wWRITER`, `-raster`, `-lean`, `-pcrel`, `-abs`, `-callbacks`, `-buffered`, `-lazy`, `-restore[G]`, `-vbl`, `-tc`, `-carried`, `-host`, `-bank[N]`, `-useFILE` |
| `ymxr-prg` | SNDH, tunes or multis | TOS program | `-rROWS`, `-vbl`, `-tc`, `-pal`, `-fill[N]`, `-fillNf`, `-perf`, `-noteTEXT`, plus `ymxr-sndh` except `-host`, `-bank[N]` and `-useFILE` for tunes and multis |
| `ymxs-check` | Structure | Original text (YMXS tools.md 6) | - |
| `ymxs-merge` | Successive structures | Combined structure (YMXS tools.md 8) | - |
| `ymxs-json-to-csv` | JSON | CSV (YMXS tools.md 7) | - |
| `ymxs-csv-to-json` | CSV | JSON (YMXS tools.md 7) | - |

**2.1** Java scripts `bin/<tool>` invoke `bin/run` with the class below.
Go executables use the same names under `go/cmd/<tool>` (19).

| tool | Java class |
|---|---|
| `ym-to-ymxr` | `org.ymxr.YmToYmxr` |
| `ym-to-ymxs` | `org.ymxs.ym.Main` |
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
| `ymxs-check` | `org.ymxs.tool.Checking` |
| `ymxs-merge` | `org.ymxs.tool.Merge` |
| `ymxs-json-to-csv` | `org.ymxs.tool.ToCsv` |
| `ymxs-csv-to-json` | `org.ymxs.tool.ToJson` |

---

## 3. An invocation

**3.1 Arguments.** Handle help first (3.8) and remove `-silent` anywhere.
Accept the flags in section 2. Arguments without a leading `-` name files
for `ymxr-check`, `ymxr-multi`, section 7 tools, `ymxr-sndh` and
`ymxr-prg`.

**3.2 A wrong call** prints one line and exits 2. X is the argument. Use
YMXS diagnostics for its five tools (22).

- Reject unknown flags before reading input except in `ymxr-check` (8.4).
- Check numeric flags before input in `ym-to-ymxr`, `ymxr-check`,
  `ymxr-trace`, `ymxr-prg`, `ymxs-to-prg` and `ymxr-multi`, subject to the
  following exceptions.
- Section 7 tools check `-kK`, `-periodQ`, `-mN` and `-copies[S]` after
  validating the structure. Structure errors therefore exit 1 first.
- `ymxr-prg` checks SNDH input against `ymxr-sndh` flags after reading it
  (13.1).

| Applies to | Condition | Diagnostic |
|---|---|---|
| Except `ymxr-check` (8.4) and YMXS tools (22) | Unknown flag | `not a flag of the tool: X` |
| `ymxr-sndh` | X begins `-copies`, `-cap` or `-period` | `not a flag of the tool: X; a tune file is packed already` |
| `ymxr-sndh -host` | X begins `-t`, `-c`, `-w` or `-vbl` and is neither `-callbacks` nor `-carried` | `a host player has no tag block: -host leaves out X` |
| `ymxr-sndh -bank` | N is a decimal integer below 2, or another text | `-bank reads a number of tunes, 2 or more: X` |
| `ymxr-sndh -bank` | Any other flag except `-silent` | `-bank writes the source tables that tunes share, and reads no other flag` |
| `-useFILE` | FILE is empty | `-use names the file of a bank: -useGAME.YMI` |
| `-useFILE` | `-host` is absent | `a bank is for a host player and its tunes: -use needs -host` |
| `-kK`, `-mN`, `-capT`, `-periodQ` | Invalid decimal integer | `not a number: X` |
| `-copies[S]` | Invalid decimal number | `not a number: X` |
| `-dtx` prefix | Other than `-dtx3`, `-dtx4`, `-dtx5`, `-dtx6` | `not a flag of the tool: X` |
| `-capT` | T outside 0 to 65,535 | `the cap is 0 to 65535, not T` |
| `-periodQ` | Q outside 1, 2, 4 | `the period multiple is 1, 2 or 4, not Q` |
| `ym-to-ymxr`, `ymxr-check` | Text after `-r` that is not a whole number of 0 or more (bare flag allowed) | `X is not a row number` |
| `ym-to-ymxr`, `ymxr-check` | Two repeat options, X then Y | `X and Y are two repeat options, and one is the most` |
| `ymxr-trace`, `ymxr-prg`, `ymxs-to-prg` | Missing or invalid decimal integer after `-r` | `not a row count: X` |
| `ymxr-multi` | Zero files | `ymxr-multi tune.ymxr [more.ymxr ...] [-nNAME]... [-mN] [-copies[S]] [-dtx3\|-dtx4\|-dtx5\|-dtx6] [-capT]` |
| `ymxr-multi` | Excess `-nNAME` flags | `N names for M tune files` |
| `ymxr-prg` | Tune-only `ymxr-sndh` flag on SNDH input (13.1) | `X is a flag of a tune file or a multi file, and the input is an SNDH file` |

**3.3 `-silent`.** Suppress the report and summary. Preserve notes
(1.5, 3.7), warnings and errors.

**3.4 Reading.** Except for a wrong call, finish reading standard input
before writing output or diagnostics. On failure report `cannot read
standard input: ` followed by the error message and exit 2.

**3.5 Writing.** Write output once. On failure report `cannot write
standard output` and exit 2.

**3.6 Exit codes.**

| Exit | Result |
|---|---|
| 0 | Output and warnings complete |
| 1 | Invalid input, unencodable structure (7.1) or failed dump check (8) |
| 2 | Invalid invocation, I/O failure or failed subprocess |

**3.7 Standard error order.** Print input warnings (7.2), the report
in processing order, the summary if present, deferred notes (1.5)
and counted notes. Print deferred and counted notes before writing
the file in sections 5, 6 and 7.4, after it in 7.5 and 7.6. For load
and tick warnings see 7.2.

**3.8 `-help`.** If any argument is `-help`, `-h` or `--help`, print help
to standard output and exit 0 before processing other arguments or reading
standard input. A write failure reports `cannot write standard output` and
exits 2.

`go/help/<tool>.txt` lists input and output, command forms, input details,
one line per flag and the relevant section of this guide. Go embeds the
file and Java copies it to the class path. Both print identical bytes. The
five commands of YMXS (22) print the texts of YMXS.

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
| Repack with the recorded unit and period multiple (11.1) | `ymxr-multi` with `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-dtx6` or `-capT` |
| Add claims and restores when binding (4.8) | `ymxs-to-sndh`, `ymxs-to-prg`, `ymxr-bind`, `ymxr-sndh`, `ymxr-prg` when linking tune files |

**4.1 `-kK`.** K is the unit the table packs at, DTX's `k`, 1, 2 or 4
(DTX, SPEC.md 2.4), 2 by default.

**4.2 `-mN`.** Choose the reachable multiple of P nearest N bytes, at
least 2P (4.4). If the size changes, report `the ring is A bytes: a
multiple of the period within the player's reach`, with A the size used.

Without `-m`, try 2P through 64P by doubling. Skip unreachable rings.
If the packager finds no period, skip the ring and report `a ring of A
has no period at unit K` (DTX, abi.md 4).

A DTX6 table always packs through a ring of 256 bytes. For another
`-mN` report `the ring is 256 bytes: the ring of DTX6`.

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
| 42 | 799 | 16 with bar |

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
| Set optimisation, DTX3 to DTX5 (4.7) | `, the one the writer chose for the set` |
| Otherwise without `-m`, DTX3 to DTX5 | `, the one the writer chose` |
| Always | `, L live columns` |
| DTX variant V = 4 to 6 | `, as DTXV` |
| Positive cap | ` under a cap of T` |
| DTX5 or DTX6 depth N (4.9) | `, D of N` |

Print one row per column in file order (SPEC.md 3.3.5). Use `R0` to
`R13`, then `effect i` followed by `target`, `source`, `timer control`
or `timer count` for i = 0 to 3. Optional groups use `effect i mapping`
and `effect i cut`. Both implementations label sync lengths
`voice A sync length` through `voice C sync length` at 30 to 32,
34 to 36 or 38 to 40 (SPEC.md 3.3.5). The final bar column is
`the bar`.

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
the packed frame tables (DTX3 to DTX6). S is the largest state block.

**4.8 The fill.** Decode tune files of versions 9 to 16. Add entries for
implicit timers to the bound list (SPEC.md 3.6, BINARIES.md 1.1). Preserve
explicit entries.

| Flag | Implicit timer |
|---|---|
| Neither | Claim at init and release at player shutdown (SPEC.md 4.1, 4.7). A row `Stop` ends the effect only. |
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

**4.9 `-dtx3`, `-dtx4`, `-dtx5`, `-dtx6` and `-capT`.** The last variant
flag selects the tune table (SPEC.md 3.3.3). The default is `-dtx3`.

| Flag | Live column | `-mN` | `-copies[S]` | `-capT` |
|---|---|---|---|---|
| `-dtx3` | ST4 (DTX, SPEC.md 2.4) | Available | Available | Ignored |
| `-dtx4` | MAAT (DTX, SPEC.md 2.5) | Available | Ignored | Available |
| `-dtx5` | MAAT format version 3 (DTX, SPEC.md 2.6) | Available | Ignored | Available |
| `-dtx6` | MAAT format version 4 (DTX, SPEC.md 2.7) | Ignored, 256 bytes | Ignored | Ignored |

**Which one?** `-dtx5` with automatic rings uses the least memory in most
tunes, and `-dtx6` costs the play call the fewest cycles. See the
comparisons in [dtx5.md](dtx5.md) and [dtx6.md](dtx6.md).

For DTX5 and DTX6, the writer permits at most 6 open calls. D is the
greatest depth of any live column, 1 to 6. Each live column needs a stack
of 4 bytes per frame of depth in the state block (DTX, abi.md 3).

T is a decimal integer from 0 to 65,535. Omit the flag or use 0 for
unlimited tokens. A positive cap limits a refill of P rows to T tokens
on the first pass, twice T on a replayed pass and three times T across
a pass boundary. For DTX3 to DTX5, choose a ring by table and state
block size (4.2, 4.7), subject to the DTX3 limit of 32,512.

Under `-dtx4` and `-dtx5` the flags report of
`ym-to-ymxr` (5.3) has the row `-dtxV, the variant`, V 4 or 5, `DTXV,
asked for, without a cap` or `DTXV, asked for, under a cap of T tokens a
refill`, under `-dtx5` followed by `, at most 6 calls open at once`, and
the row `-copies` is `no: DTXV packs a live column with MAAT`, or
`ignored: DTXV packs a live column with MAAT` where `-copies` is named.
Under `-dtx6` the first row is `DTX6, asked for, at most 6 calls open at
once`, and `-m, the ring` is `256 bytes, the ring of DTX6` where `-m` is
absent. Under `-dtx3` and `-dtx6` with `-capT` named the report has the
row `-cap`, `ignored: the cap is DTX4's and DTX5's, and the table is
DTXV`, before the row `-copies`.

**4.10 `-periodQ`.** All variants accept Q = 1 (default), 2 or 4 (DTX,
SPEC.md 2.4 to 2.7). Round Q × C rows up to a multiple of unit K for the
period (DTX, abi.md 4). Rings double from two to 64 periods (4.2, 4.7).
`-mN` selects the nearest period multiple to N.

A DTX6 period is a power of two of at most 128 rows: the ring of 256
bytes is a whole number of periods, two or more.

| Columns | Period at Q = 1 | At Q = 2 | At Q = 4 |
|---|---|---|---|
| 30 to 32 | 32 | 64 | 128 |
| 33 to 64 | 64 | 128 | Exit 1 with `no period from Q times C, 4 times C, up meets N of 256 and k of K: ...` |

**Why can a longer period raise the peak?** A refill decodes one column
for the full period. Each row provides one turn. At Q = 2 or 4, extra
turns after the live columns are idle but each refill decodes more rows.
See [the comparison](performance.md#a-period-multiple).

---

## 5. ym-to-ymxr

**5.1** Convert a dump to a tune file (ymxs.md) through the importer of
`ym-to-ymxs` (6). Pad between import and encoding (4.4). Use the dump's
song name (4.6). With the same repeat option and packing flags the bytes
are those of `ym-to-ymxs | ymxs-to-ymxr`.

**5.2 The repeat row.** F is the frame count and L the header loop
frame. The rules are those of `ym-to-ymxs` (YMXS, doc/tools.md 9.2). A
call has one repeat option at most.

| Option | Result |
|---|---|
| `-r` | Play once |
| `-rRR`, 0 ≤ RR < F | Repeat at RR |
| `-rRR`, RR ≥ F | Exit 2 with `row RR is outside the dump, whose rows are 0 to <F - 1>` |
| Omitted, L < F | Repeat at L |
| Omitted, L ≥ F | Repeat at 0 and note `the dump's loop frame L is past its last frame: the tune repeats to row 0` |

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
| `-r, the repeat row` | `RR, the dump's loop frame`, or `0, the first row` for L ≥ F | `RR, asked for` or `none, the tune plays once` for bare `-r` |

For DTX4 to DTX6 print the rows in 4.9. For DTX3 print `-cap`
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

**5.5 Errors.** For an invalid dump, report the reader's message and
exit 1. For encoding errors see 7.1.

**5.6 Counted notes.** Report only positive counts.

| note | counts |
|---|---|
| `N sinus SID frames dropped: the reference player runs an empty handler for them` | frames whose slot flags a sinus SID |
| `N digidrum triggers dropped: the file has no sample at that number` | frames whose slot flags a digidrum past the dump's samples |
| `N digidrums stopped at the row the tune repeats to` | drums running when the repeat row is read |
| `N frames on which a drum kept a SID from running on its voice` | frames of YMXS, ym.md 7.3 |

---

<a id="ym-import"></a>

## 6. ym-to-ymxs

**6.1** `ym-to-ymxs` is a command of YMXS (22). YMXS, doc/tools.md 9
defines its flags, report and errors. YMXS, [doc/ym.md][ym-import]
defines the import of a dump. See [effect conversion](ymxs.md#encoding-a-tune).

**6.2** The rows of the structure are the frames of the dump, before the
padding of 4.4.

[ym-import]: https://github.com/odipar/YMXS/blob/main/doc/ym.md

---

## 7. ymxs-to-ymxr, ymxs-to-sndh and ymxs-to-prg

**7.1 Reading a structure.** Read named files or standard input (3.9).
Check every successive JSON structure in order (YMXS tools.md 8.1).
`ymxs-check` checks only the first and copies the full input.

On a form or structure error, join the check lines (YMXS tools.md 4)
and exit 1. For empty input report `this is not JSON: EOF` and exit 1.

Combine tunes in input order, pad each (4.4) and [encode](ymxs.md).
On failure exit 1. See the [complete list of encoding errors and
messages](SPEC.md#65-errors-of-a-writer). Row N precedes padding.

- Check starts, mappings, cuts and source limits. Count changes
  only for timers of the tune.
- For loop-dependent errors compare first-pass and loop values
  after row N. Rule 2(l) covers the kept target, prescaler, count
  and transformation of the last register.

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
`-kK`, `-mN` and `-copies[S]`. Add `-perf` for the bar column in each
tune (SPEC.md 1.13). One tune produces a tune file without a
summary. For several tunes, write a multi file (BINARIES.md 0) in input
order, using titles or `(untitled)`. Report `ymxs-to-ymxr: N tunes in a
multi file, B bytes`. At 100 tunes or more, exit 1 (11.2).

**7.5 `ymxs-to-sndh`.** Add `-tTITLE`, `-cCOMPOSER`, `-wWRITER`, `-raster`,
`-lean`, `-pcrel`, `-abs`, `-callbacks`, `-buffered`, `-lazy`,
`-restore[G]` (4.8), `-vbl`, `-tc` and `-carried` (full core, 12.1) to
7.4. Wrap the files from 7.3 in SNDH (12), one subtune per tune in input
order.

| Field | Default without override |
|---|---|
| Title | First tune's title or `(untitled)` |
| Composer | First tune's author, or its composer for an empty author, if nonempty after trimming |
| Converter | First tune's writer after trimming, then the default in 12.1 |
| Subtune names for multiple tunes | Each title or `(untitled)` |

Use report 7.3 without a summary. Exit 1 for errors in 12.2.

**7.6 `ymxs-to-prg`.** Wrap the SNDH from 7.5 in the program of section
13. Add `-rROWS` (default 0), `-pal` and the fill options `-fill[N]` and
`-fillNf` (13.1). With `-perf` also display the bands (13.1). The note
of each tune is its comments, unless a `-noteTEXT` (13.1) sets one,
empty included. The author, composer and writer in the details are
those of each tune, unless `-cCOMPOSER` or `-wWRITER` sets one for
all. Exit 1 for errors in 13.2. Append `the details` (13.3) and
`the program` to report 7.3 without a summary. Use `B bytes, until a key
stops it` for ROWS 0 or `B bytes, ROWS rows` otherwise.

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
in order. The converter reads the dump through YMXS, and the check reads
its frames, slots and sources with a separate reader. Stop on header or
source errors. Otherwise compare one pass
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
conversion message and exit 1 (exception to 3.2). A repeat row outside
the dump (5.2) is a conversion failure as well. See 19.5 for Go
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
record per call (SPEC.md 7.4). `-rROWS` limits the call count. With
`-r0` write only the header. With a negative limit or none, record
R + (R - RR) calls for a repeating tune or R + 1 for play once.
Stop after the first `{"result":-1}`.

**9.2 Report.** Under `the tune file: B bytes`, print these rows.

| Row | Value |
|---|---|
| `the table` | `R rows of C columns, repeating at row RR` |
| `the frame rate` | `H Hz` |
| `the sources` | `S` |
| `the rows to record` | `one pass and the loop once` or ROWS |

C is 30 to 42 (SPEC.md 3.3.3).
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

**9.7 Errors.** Exit 1 for these errors.

- For an unknown kind (BINARIES.md 6.1), print `not a file BINARIES.md
  defines: no YMXM, YMXB, $601A or SNDH`.
- For truncated input, print `the record runs past the file's B bytes`.
- For a tag that fails [the check of an SNDH file](BINARIES.md#program-errors),
  print the line there.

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

**10.4 `-host`** writes a host tune (BINARIES.md 7.2) in place of the
bound tune. Under `bound: a host tune, without the reader`, print the
rows below, then the size.

| Row | Value |
|---|---|
| `the reader it needs` | `DTXV at unit K, a period of P rows` |
| `the near part` | `at A, B bytes` |
| `the resident bank` | `K source tables of it, B bytes`, where the tune has tables in the bank |
| `the packed table` | `at A, B bytes` |
| `the transformations` | `at A, B bytes` |
| `the workspace` | `B bytes, and those of the player` |

**10.5 `-useFILE`** leaves out the source tables of the resident bank
FILE (BINARIES.md 7.7). Use it with `-host`. The errors, FILE first in
the last three:

| condition | exit | line |
|---|---|---|
| FILE does not read | 2 | `cannot read FILE: <message>` |
| other than a bank | 1 | `FILE: not a YMXI file, which ymxr-sndh -bank writes` |
| another version | 1 | `FILE: version V of a bank is not 1` |
| damaged tables | 1 | `FILE: the tables of the bank do not match its id`, or `FILE: table N of the bank is outside the file` |

---

## 11. ymxr-multi

**11.1** Write one multi file (BINARIES.md 0) in argument order.
For subtune i use the i-th `-nNAME`, then the embedded name (SPEC.md
3.3), then the file stem (after the last `/` and before the last `.`),
in order of preference.

Repack each table at its original unit. Choose rings for the set (4.7)
unless `-mN` sets a size (4.2). For `-copies[S]`, `-dtx3`, `-dtx4`,
`-dtx5`, `-dtx6` and `-capT`, see 4.3 and 4.9. Keep the rest of each tune
file.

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

**12.1 Input.** Append subtunes in file order (3.9). Use recorded
names for multis. For named tune files use stored name or file stem
(11.1). Tunes on standard input have empty names.

**Output.** SNDH (BINARIES.md 3). Combine compatible switches.

| Switch | Effect |
|---|---|
| `-raster` | Mark each timer tick in colour without changing the clock (performance.md). |
| `-lean` | Omit the interrupt-level drop and end-of-interrupt write at ticks. |
| `-pcrel` | Read source rows relative to the program counter (BINARIES.md 5.5). |
| `-abs` | Read rows at absolute addresses. |
| `-callbacks` | Include callbacks (BINARIES.md 2.11). |
| `-buffered` | Prepare each frame in advance. Play executes its ring slot (BINARIES.md 2.12). |
| `-lazy`, `-restore[G]` | Insert claims and restores for implicit timers (4.8). |
| `-carried` | Write the entire selected core. |

**Core selection.** Link used blocks by default (LINKER.md).
All three writers accept the old `-link`. `-carried` overrides it.

- Use PC-relative reads through 32,767 bytes from the first handler
  (core start plus field 26) to the end of the last bound tune
  (BINARIES.md 2.2). Beyond that write a room for a set and copy the
  subtunes past the reach into it at init, or read rows at absolute
  addresses where the room is past the reach too (BINARIES.md 3.5).
- Write one reader for tables that differ in their period alone, with
  the front that writes the period at init (BINARIES.md 3.5).
- Across subtunes, effects bit 4 selects deferred starts. Bits 5, 6
  or 7 select lookup for mapping, cut or copy from frame. Omit unused
  features (BINARIES.md 2.1).
- Reserve the largest subtune page area after the lookup core.
  Write its offset at 36. Within first-handler reach allow T bytes
  per effect and form in the list (T transformations), 256 per
  filled or fallback page and 255 extra. Use fallbacks for effects
  beyond reach (BINARIES.md 3.1, 5.6).

**Clock.** Default to free Timer C, VBL for claimed C.
Override with `-vbl` or `-tc`. Together they produce `-vbl and -tc
name two clocks`, exit 2. For `-tc` with claimed C see 12.2.

Multiple subtunes require 50 Hz throughout for `-vbl`.
Other rates require free C. Mixed sets share a Timer C callback
rate but retain subtune row rates (BINARIES.md 3.4).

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
| a set has a non-50 Hz subtune and uses `-vbl` or claims Timer C, or a mixed-rate set has a rate above 400 Hz or exceeds the `FRMS` count | the line of BINARIES.md 3.3 |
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

Beyond reach (12.1), forced `-pcrel` fails. Check lookup tables
and per-effect fallbacks separately (BINARIES.md 5.6).

**12.4 The report.** Print the following parts in order.

**Core.** With `-carried`, use `the core: <file>, B bytes`. Otherwise use
`the core: <file> linked for the set, B bytes of C` followed by `, the
blocks left out: <blocks>` or `, every block kept`. C is the size of the
complete core.

**Switches.** In the row `the switches`, include the applicable entries in
order. Use exactly one addressing mode.

| Condition | Text |
|---|---|
| `-raster` | `-raster, the raster monitor in` |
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

**Front.** For a file with a front print `the front: B bytes, which
writes the period of the subtune into its reader at init`. With a room
print the row `the room` and `B bytes within the reach of the ticks, into
which init copies <names>`, the names of the subtunes copied joined with
`, `.

**Subtunes.** Print one row per subtune with its name or `the tune` and `B
bytes bound to B2, its table in image I`. B and B2 are the file sizes
before and after binding. Number images from 1. For a buffered core append
`, G X MFP cycles`, where X is the subtune's G (BINARIES.md 4.11).

**Images.** Use the heading `the images: N images of B bytes, DTX's reader
once a set of tunes that share one`. For each image print `image I` and
`<shape>, N tunes`.

- Start with `DTXV at unit K`, V = 3 to 6.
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

**12.7 `-host`** writes a host player (BINARIES.md 7.1) for the tunes
named, linked for them unless `-carried` is present. Pass the flags of
the core and of the claims. Write each tune with `ymxr-bind -host` and
the same claim flags. Run `ymxr-sndh` without `-host` for the warnings
of 12.5 and 12.6.

The errors are those of 12.2 for a tune and for the core, and these,
each exit 1:

| condition | line |
|---|---|
| zero tune files | `no tune files: a host player is linked for one tune at least` |
| tune N fails to read | `tune N: <message>` |
| tables of two variants or units | `a host player has one reader, of DTXV at unit K here, and tune N is DTXV at unit K: pack each tune with the same -dtx and -k` |
| forced `-pcrel` exceeds reach | `the room of the tunes ends B bytes past the core's first handler, and a tick that reads a row through the program counter reaches 32767` |

Report the core, the page area where there is one, the room, the reader
and the workspace, under `a host player for N tunes`. The summary is
`ymxr-sndh: B bytes, for N tunes`.

With `-useFILE` the player reads the resident bank FILE, which the host
passes to init. Write its tunes with `ymxr-bind -host` and the same
`-useFILE`. The errors are those of 10.5.

**12.8 `-bank[N]`** writes a resident bank (BINARIES.md 7.7): the source
tables that N or more of the tunes named use, 2 where N is absent. Name
every tune of the game. Under `a resident bank of the source tables that
N tunes or more use`, print the rows below. The summary is
`ymxr-sndh: B bytes, for T tunes`.

| Row | Value |
|---|---|
| `the bank` | `K tables, B bytes` |
| `left in the tunes` | `K tables, B bytes` |
| `without a bank` | `B bytes in the tunes` |

Each error exits 1:

| condition | line |
|---|---|
| fewer than two tunes | `a bank has the source tables that tunes share: name two tunes or more` |
| tune N fails to read | `tune N: <message>` |
| zero tables | `every source table is in fewer than N of the tunes, so the bank has none` |

---

## 13. ymxr-prg

**13.1 Input and output.** A single input (3.9) starting with
`YMXR` is a tune, `YMXM` a multi. Treat other single inputs as SNDH
(program flags only, 3.2). For tunes, multis or multiple files,
link first with the supplied `ymxr-sndh` flags and print its report
(12.1).

The TOS stub (BINARIES.md 4) uses subtune count, clock rate and
FLAG letters from tags, core offset and `-rROWS` (default 0).

**Playback.** SPACE or ESC exits. In a set, select with LEFT, RIGHT or
a number. Enter paired digits within half a second.
After a play-once subtune, advance to the next, wrapping to the first.

**Details.** The program prints author, composer, writer, length and
note of the subtune that plays, wrapped at words. If every text fits under the
list, it is there. Otherwise DOWN shows the first page and each page
after it, and UP returns to the list (BINARIES.md 4.13). `-noteTEXT`
sets a note. The first is for subtune 1, the next for subtune 2. An
empty one skips a subtune. A line feed in TEXT starts a new line. For
tunes and multis `-cCOMPOSER` and `-wWRITER` set composer and writer.
For an SNDH they are the COMM and CONV tags.

![Low resolution above has the list and a page of notes, medium below has both on one screen](program/screens.png)

**Program length** (BINARIES.md 4.6 to 4.8). Use `-rROWS` with 0 to
4,294,967,295. Zero disables the limit. For a positive limit count
as follows.

- One tune. Count each play call, even after the tune ends.
- Several tunes. Count rows across subtunes. Skip end calls and
  mixed-rate callbacks without a row.

**Clock.** Mixed rates require Timer C. Single rates use C as frame
timer unless FLAG includes `c`, then D. Choose at most one clock flag.
`-vbl` and `-pal` require 50 Hz throughout.

| First matching case | Clock |
|---|---|
| `-tc` | Timer C, which must be free |
| Rate other than 50 Hz | Frame timer |
| `-perf`, `-vbl` or the set claims both C and D | VBL only |
| `-pal` | Depends on the display |
| Set claims C | Depends on the display |
| `!V` tag | VBL only |
| Otherwise | Timer C |

At each display check use VBL on 50 Hz colour, otherwise the frame
timer (BINARIES.md 4.3, 4.7). On incompatible displays, VBL-only
programs print `This tune needs a 50 Hz colour display` and exit on
a key press. Conflicting flags produce `X and Y name two clocks`,
exit 2. Report the first two in `-vbl`, `-tc`, `-pal` order.

**Display.** `-perf` requires 50 Hz colour and the default clock
or `-vbl`. Red shows play. Yellow shows the predicted tick cost
from the bar column (BINARIES.md 4.12). Without that column the
yellow band has zero height. Use `ymxs-to-prg -perf` to include
both the column and the display.

**Buffer.** Any `-fill` form selects `-buffered` for tunes and multis
and requires an already buffered SNDH otherwise. Advance fills the
ring at startup and in the key loop. S is the largest subtune slot
size (BINARIES.md 2.12).

| Buffered core | Ring size |
|---|---|
| Default or `-fill` | 4 frames ahead, 5 slots of S bytes |
| `-fillN` | N bytes |
| `-fillNf` | N frames ahead, N + 1 slots of S bytes |

Set flag bit 3 and ring size at offset 30. Reserve ring bytes plus
2 in BSS. With `-perf` add floor(ring bytes / 32) + 1 bytes for
bar values. Write each subtune's G in data (BINARIES.md 4.11).
For single rates write MFP cycles per timer frame at 34 (4.10).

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

For 12.6 use the same L, shorter for bit 2. Apply both checks to
embedded SNDH subtunes using current cores. Treat any core differing
from the carried core as linked for the set. Skip both checks if any
subtune falls outside BINARIES.md 1.2.

**13.2 Errors.** Exit 1 for link (12.2), [stub or SNDH
errors](BINARIES.md#program-errors) or
[ring errors](BINARIES.md#ring-errors). Follow BINARIES.md 4.5
and 4.11 for messages and order. Check `rows` (0 to 4,294,967,295),
every subtune rate and `FLAG` (13.1). For more notes than subtunes
print `K notes for N subtunes`. For `-perf` reject any non-50 Hz
subtune and either `-tc` or `-pal` (BINARIES.md 4.5).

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
| `the details` | `B bytes of text, a note for K of N subtunes`. B includes the offsets. K counts the notes with text. |

The clock description for mixed rates is `Timer C at the subtunes'
rates`. For a single rate the timer description is `Timer C, T ticks
a second and a row every K`, with D in place of C for Timer D.
T is the field at 28 and K is T divided by the rate (BINARIES.md 4.10).

- With `-tc`, append `, asked for`.
- For bit 2, prefix the timer description with `the VBL on a 50 Hz
  colour display, otherwise `.
- For bit 1, use `the VBL on a 50 Hz colour display alone, ` followed
  by `-perf`, `asked for`, `the file's clock tag` or `the set claims
  Timers C and D`, in that order of precedence.

The frame length is `L MFP cycles` for a timer (L at 34),
`49,100.24 MFP cycles` for the VBL or `49,100.24 MFP cycles from the
VBL, L from Timer C` for bit 2, with D in place of C for Timer D.

The last heading is `the program: B bytes`. The summary is
`ymxr-prg: B bytes, until a key stops it` or `ymxr-prg: B bytes, ROWS rows`.

---

## 14. The pipe

**14.1** Pipe standard output to the next command's standard input.
With [`hydrophobic.ymxs`](../README.md#getting-started) in the current
folder, trace the first seven rows.

```bash
ymxs-to-ymxr < hydrophobic.ymxs | ymxr-trace -r7
```

In the [frame records](SPEC.md#73-a-frames-entry), effect 0 starts
Timer A on row 1. On row 6, `e["0"].source` is 0 (Timer A stops)
and `w["8"]` is 12 (the frame sets the volume of voice A).

For a YM dump, use all three commands from the same YMXR package
to produce the same tune file directly or through JSON. The
[loop defaults differ between packages](#ym-import).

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
| `-kK`, `-mN`, `-rRR`, `-r`, `-periodQ`, `-copies[S]`, `-dtxV`, `-capT` | `ym-to-ymxr` for dumps only. For sets also pass `-mN` to `ymxr-multi` and pass `-copies[S]`, `-dtxV` and `-capT` only there. |
| `-tTITLE`, `-cCOMPOSER`, `-raster`, `-lean`, `-vbl`, `-tc`, `-carried` | `ymxr-sndh`. Default title is the first file stem. |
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
`-mN`, `-periodQ`, `-copies[S]`, `-dtxV`, `-capT`, `-tTITLE`,
`-cCOMPOSER`, `-perf`, `-raster`, `-lean`, `-pcrel`, `-abs`, `-vbl`, `-tc`
and `-carried`. Parse `-vbl` before `-vN`.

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
SNDH with `-raster` and optional `-lean`, then wrap it with
`ymxr-prg -perf`. Trace background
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
| `-tTITLE`, `-cCOMPOSER`, `-wWRITER`, `-raster`, `-lean`, `-pcrel`, `-abs`, `-vbl`, `-tc`, `-carried` | `ymxr-sndh` (12) |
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
(5.1) or reads `.ymxr`. Bind with `ymxr-bind`. Compare the Unicorn
68000 with the table model (SPEC.md 4 and 5). Name failures and
continue, distinguishing unsupported formats from playback errors.

- **Frame.** Compare ordered chip writes, timer programming, handler
  positions and start syncs after each effect (4.3 step 7). For RR = R,
  one extra call must return -1 without register changes.
- **Ticks.** Schedule at model times. Check every write and each
  sync handler's length word before the tick (5.1). Before any
  start, expect `$80` on R0 and timer stop (5.2.1).
- **Within a frame.** On a row changing tick output, fire before
  each effect step and after the last. Report boundaries tested
  (4.2.1).
- **Generated cases.** First start with place reset clear (absent
  from dumps, 4.1 step 4), fourteen deferred-start tunes with
  deferral enabled (4.8, sizes in performance.md).

Compare cycles with performance.md and plan.md within 5%. Require
exact sizes and frame, tick and page counts.

| Rig option | Value | Unit |
|---|---|---|
| `-generated` | 20 | Tunes by default |
| `-seed` | 0 | First seed by default |
| `-onlyswitches` | 24 | Frames after a switch |

| Option | Coverage |
|---|---|
| Default | Named dumps or eleven `ym/test` fixtures |
| `-corpus[N]` | Without named tunes, sort F files directly in `YM_CORPUS` by name (`.ym` case insensitive). From 0 sample up to N (default 40) at stride max(1, floor(F/N)). |
| `-generated[N]` | [Generate N tunes](#generated-tunes) instead of fixtures. Skip preliminary checks. |
| `-seedS` | Tune I uses seed S + I from I = 0. |
| `-framesN` | Limit each tune to N frames. |
| `-onlyNAMES` | [Select checks](#selecting-checks) for one build. |
| `-cycles` | [Compare cycles](#cycle-counts). |
| `-refill` | Also count parsed operations and refill costs inside and outside ST4 (performance.md, beyond play-call table). Compare all eleven fixtures together, separating tunes shorter than their image period. Check others individually. |
| `-hatari` | [VBL writes versus model](#hatari-trace-checks) |
| `-stub` | [Timer C versus VBL at 50 Hz, timer at 60 Hz](#program-clocks) |
| `-ring` | [Buffered versus plain Hatari traces](#ring-traces) |
| `-advance` | [Buffered 68000 playback](#buffered-playback) without ticks |
| `-ticked` | Add ticks and compare predictions with actual timers. |
| `-split` | Advance, buffered and plain play without ticks on `-advance` inputs or named files, up to 3,000 frames each. Report means, peaks, combined overhead and exceptions. Enforce [limits](performance.md#a-buffered-core) per published build (default `plain`, including `-periodQ` in `YMXR_FLAGS`). With `-near` include peak and mean play on frames starting with a test. |
| `-mixed-clock` | 50/60 Hz at 300 callbacks/s through SNDH entries and Hatari program. Check rates, switches and row limit. |
| `-clock` | [Timer C profile](#program-clocks) |
| `-blocks` | [Linked buffered player versus whole core](#linked-players) at init, stop, switch and restore |
| `-sfx` | [Voice A in the next buffered frame](#sound-effects) |
| `-cost` | [Raster monitor](#raster-monitor-measurements) |
| `-xpatch` | Build `68k/test/st` with `build.py`. Two cycle-exact Hatari runs (8 MHz ST, `TOS` image) create then append `XPATCH.TXT` in one directory. Compare console and file, then cases, levels, N, O, X and example lines with `68k/test/st/README.md`. |
| `-perf` | Raster build versus model |
| `-lean` | `YMXR_NEST=0`, `YMXR_AEOI=1` versus model |
| `-defer` | Force `YMXR_DEFER=1`. Default retries after init -1 for effects bit 4. |
| `-map` | Force `YMXR_MAP=1`. Default retries after init -1 for effects bit 5. |
| `-lazy`, `-restore[G]` | [Compare claims](#claim-checks) added by `ymxr-bind` (4.8) with model. |
| `-kit` | Named tunes or kit versus `ymxr-trace` header and frames. Skip `wrong-version.ymxr` playback. Require nonzero trace exit, empty output and `ymxr-bind` rejection. |
| `-linked` | [Embedded SNDH player](#linked-players) versus model (LINKER.md) |

Supply `-corpus`, `-generated` and `-seed` numbers attached or separately.

### Generated tunes

Combine `-generated[N]` with `-linked`, `-seedS` or `-framesN`.
Exclude named tunes, `-corpus`, `-kit` and `-only`.

**Inputs.** Seed T drives Python `random()` exclusively. Validate
YMXS tunes and sets (7.2), convert with `ymxs-to-ymxr`, then edit
rows and source layouts. Subtunes repeat or play once.

- One width per timer, disjoint registers. Start or stop every
  timer at repeat.
- All source shapes, running or idle, immediate or deferred.
  Include target-only rows and source-only starts at the running
  rate without resets.
- Retunes, stops and mapping switches including identity. Generate
  cuts and recuts separately to preserve sequences without cuts.

**Checks.** Limit each subtune to one pass plus one loop and
`-framesN`. Compare frames with the record and ticks, including
mid-frame, with the model. Report both counts per subtune.
`-linked` links each set together and prints core and omitted
blocks before its subtunes.

**Results.** Count operations on played rows, repeating and single-pass
tunes and sets. List started shapes, effects and targets. For each
linked core list tunes and commonly omitted blocks. Finish with
passing tune and subtune counts, seed and Python version.

**Failures.** The report identifies run position, seed, Python
version and `ymxr-generated-T-` directory in `YMXR_GENERATED` or
system temporary storage. It contains each subtune's structure, tune
file, edits and layouts. Reproduce with `-generated1 -seedT`.

### Selecting checks

Pass a comma-separated list to `-onlyNAMES`. Unknown names are errors. The
rig builds once and runs the selected checks in this order. Add `tunes` to
play the requested tunes after the checks.

`cores`, `sets`, `switches`, `unplaced`, `deferred`, `cutting`, `copying`,
`mapped`, `fallbacks`, `deferred_sizes`, `mapped_sizes`, `absolute_sizes`,
`halves`, `voices`, `widekept`, `envelope`, `wholebyte`, `outofreach`,
`sizes`, `claims`, `program`, `tunes`.

- `-onlysizes` compares `ym/test` calls and ticks on default and
  [patched players](sizes.md#one-copy-of-steps-6-and-7).
- `switches` combines 50 Hz kit tunes in one SNDH. For every pair
  switch as in BINARIES.md 4.7, including mid-play and with a
  deferred hook. Compare the listed frames with standalone playback
  including live ticks.
- `claims` binds seven kit tunes (`-lazy -restore2`) with and without
  lookup, other flags fixed. Check DTX cycles for call ends, claims,
  restores, level 7 windows and masks against performance.md.
- `program` emulates complete multi-subtune `ymxs-to-prg` output
  including TOS, VBL, Timer C and keys. Check `-rROWS` across 50
  and 60 Hz switches, tag prefixes in names, digit timeout at 50,
  60 and 200 Hz and across ends, and startup key release during
  play or at end. Compare each screen of the details (BINARIES.md
  4.13) with a model of its text, for sets of 1 to 99 subtunes on
  the three resolutions.

### Cycle counts

`-cycles` compares `DTX_REPO/68k/test/emu` counts for complete default
tunes with performance.md. With `-frames` or `YMXR_FLAGS` other than
`-periodQ`, report only.

| Case | Comparison |
|---|---|
| Each frame | Play, DTX advance, ticks, effect and register steps. Dense baseline writes fourteen columns and tests before empty effect groups. |
| Eleven fixtures | Column costs, savings, writes and both test costs against YMX comparison |
| `envelope`, `envelope-counted`, `counted` | Marked and counted ticks, handler and player sizes against two-column figures for assembled build (`-cycles -abs` uses absolute tables) |
| plan.md | Match register instructions to rig cycles on every fixture row. Check unset groups, three gates and sample tick components over 40,000 rows per tune. |
| `-cycles -map` | Fixture remaps and mapped ticks by build (default, `-lean`, `-abs`) |
| Default build | Reads, starts and remaps via pages, copies or switches. Include out-of-reach frame copies. Without lookup start a source copy at current row immediately and deferred. |
| Default build | Peaks, periods and units against remap and 34-column sections. Without deferral check cut ticks, starts, recuts and peaks. |
| `-kit -cycles`, no tune | Sync ticks and starts by source, length and timer. Count select-site `bsr.w` through return. Separate voice row read and check every remaining select. |

### Program clocks

**`-stub`.** At 50 Hz compare 600-row `ymxr-prg` builds from
`ymxr-sndh` using tagged Timer C and `-vbl`. Match ordered Hatari
frame writes allowing first and last row phase. Count ticks separately.
At 60 Hz compare MFP in-service clears at 240 ticks/s (4.167 ms,
BINARIES.md 4.10) with the 200 Hz system clock (5 ms).

**`-clock`.** Profile `Circus Attractions 2` for 1,000 VBLs per rate.
Play every third tick at 50 Hz and fourth at 60 Hz. Match tick and
per-row wrapper costs in performance.md within one cycle. Derive a
tick without play from both runs and match either published value.

### Ring traces

Use `-ring` for 500-row, 50 Hz `ymxr-prg -vbl` programs. Trace chip
and MFP writes over 900 Hatari VBLs per build.

| Build | Ring |
|---|---|
| Linked, unbuffered | None |
| Buffered, `-fill` | Key loop fills 4 frames ahead. Header uses PAL VBL length and subtune G. |
| Buffered, `-fill1f` | One frame ahead in two slots of the largest subtune S (13.1). |

Count writes from `ymxr_handlers` to start code or core end separately.
These ticks can read different rows because buffered play writes
start operands and timers earlier.

For remaining writes, `$DF` to ISRB marks play. Match registers,
values, order and frame positions from first write until first mark,
then by call and frame relative to each mark. Match call frames too.
Report and allow two startup differences.

- Crossing a VBL can delay all buffered calls one frame.
- For an empty ring (mark alone), skip the call, shift later calls
  one frame and exclude the last unbuffered frame and buffered stop.
  Fail on empty calls after two played frames.

Default tunes are `chambers`, `claims`, `counted`, `envelope`,
`envelope-counted`, `preempt`, `plays-once`, `Turrican - world 4-3`
and `Synergy Credits`. Select cores with `-abs`, `-cb` and `-perf`.
Effects select deferred start and lookup.

### Buffered playback

**`-advance`.** Use named tunes or the kit, fixtures, `ym/square-sync`
and `ym/rhyme` if present. Add `-corpus` for a sample. Select `-abs`,
`-defer` or `-map` as needed. Skip unbuffered init failures (-1).

1. Fill 4 frames ahead. The next advance returns 0. Match each play
   result and chip and MFP writes against unbuffered play.
2. With an empty ring and busy set, play preserves chip, MFP and read
   index. With busy clear, play prepares and runs one frame.
3. Advance two frames every other frame to tune end. Without a header
   init uses two workspace slots.

For both rings check slot count from ring size and S at selected G
(BINARIES.md 2.12). Every frame must fit. Advance must avoid all
access to chip, MFP and timer vectors.

With `-defer`, run both installers via spare vectors before the
model's switch frame. Match tick results by stopping the same timers.

**`-ticked`.** Advance once per frame, then twice every other frame.
Match chip and MFP writes per call and tick. Verify play writes an
injected next-slot register value to the chip.

After tracked timer changes compare predicted and actual next tick,
period, main counter, later ticks and halt. Fail on differing reads
and report both halt times. At equal L, warnings (12.5) cover the
same reads. Both exclude recuts reading a nonzero select after a
missed start.

| Option | Play timing |
|---|---|
| `-hostc` | Use the program stub's timer calls with L set to 0 in the header. |
| `-hostcl` | Use the same calls with L set to the timer frame length. |
| `-lengthL` | Space calls L apart. |
| `-near` | Test events at frame start with G set to 2,048 MFP cycles unless overridden. |

For `-nearj`, `-neara` and `-neart` see [near events](buffered.md#tests).
`-neara` latches the tick at level 6. Match early event counts with
the rig. Pending switches preserve timer bits of `$FFFFFA1D` until
the late routine writes select at the tick, up to G after the call.

### Claim checks

Check version 16 with each fill and without fill. Init claims implicit
and init-listed timers. Apply entries at call end. Listed timers retain
host vectors until claimed and between restore and reclaim. Reclaim
reinstalls the replaced handler. Stop restores pre-init vectors,
control, enable and mask registers.

### Linked players

`-linked` compares the output core with the rig's independent link
except for patched longs, then the embedded player with standalone
assembly. Check deferred starts, mappings and cuts first on their
tune-specific players. Compare `-corpus` and `-generated` likewise.

With `-advance`, `-ticked`, `-timed`, `-masked` or `-split`, `-linked`
plays each tune on the buffered player `ymxr-sndh -buffered` links for
it. The unbuffered player is the assembled one.

**`-blocks`.** Compare the linked buffered player with the whole core,
one file of two subtunes for each `-advance` tune. The second subtune is
a kit tune without a deferred start. Fire the ticks.

1. Play subtune 1 until a start is pending, at most 60 frames, and stop.
2. Play 24 frames of subtune 2 and stop.
3. Play the first 24 frames of subtune 1 again and stop.

Match the chip and MFP writes of each call and tick. In a linked player
a reference into a block left out is a reference to the next byte kept.
Fail where an instruction reads or writes such a byte, and on the whole
core a byte of a block left out. Add `-lazy -restore2` for the restores
of a claim list.

### Sound effects

`-sfx` compares two buffered players without ticks, one with
[the voice A example](../68k/examples/sfx.S). Use `-advance` tunes
or named files for the `-split` frame count. Skip tunes with A
writes outside the register block, including sync.

Start effects at intervals. Occasionally omit advance until the
ring empties, with busy set on the first empty play. Compare
after each call. Only R0, R1, R8 and A's R7 bits may differ during
the effect. Restore all four on the next frame. Write each at most
once per call. Other chip and MFP writes must match. The example
writes neither device. Check slot equates against the core. Report
pre-play cycles when idle, during the effect and on restoration.

### Host player

`loaded_tunes.py` loads one host player and the conformance kit's tunes
one after another at five addresses (BINARIES.md 7), then a tune past
the room and one past the workspace. It compares the chip writes of 24
frames of each, ticks included, with those of the tune's SNDH file on
the full core. Pass the flags of `ymxr-sndh`, tune files, or `-framesN`.
It drives a player without `-callbacks` and `-buffered` through
[the example host](../68k/examples/game.S). The link for the whole kit
keeps nearly every block, so pass one tune to test a link for it alone.

`resident_bank.py` repeats that comparison with a resident bank
(BINARIES.md 7.7), below and above the player. It starts each tune twice,
first at the player's entries and then through the example host. Init must
return -1 for another bank. Pass `-all` for a bank of every source table
of the tunes.

### A set with a front

`set_front.py` writes two SNDH files with a front (BINARIES.md 3.5): the
kit's tunes at 50 Hz, which share one reader at several periods, and six
synthetic tunes of two rates past the reach of the ticks, which have a
room. Pass the flags of `ymxr-sndh` or `-framesN`. With `-abs` it writes
the first file alone.

1. Init each subtune in turn, every second one after an exit.
2. Play 24 frames and fire the ticks.
3. Compare the chip writes of each frame with those of the tune alone in
   an SNDH file on the full core.
4. After the last subtune compare the bound tunes with the file.

### Raster monitor measurements

`-cost` checks `ym/cost.sh` (`ymxr-prg -perf` on a `-raster` core)
against performance.md. On `Synergy Credits` compare the average
SNDH entry overhead from Hatari's profiler with the documented
subtraction in `ym/cost.py` to within one cycle.

- **Monitor.** For `Synergy Credits` and `Turrican - world 4-3` use
  the YMX comparison VBL and initial call counts. Match YMXR mean,
  99th percentile and maximum, plus the unit 1 peak for `Synergy
  Credits`. Allow 2 cycles per mean and 64 per call. `TOS` can shift
  tick entry and `rte` across call boundaries.
- **Plain.** Play `DBA 2` from VBL for the raster monitor frame count.
  Match minimum delay to the frame procedure's first chip write
  within one shifter bus slot (4 cycles for VBL phase).

### Hatari trace checks

At 50 Hz run `ymxr-sndh -vbl` and `ymxr-prg` for 2,000 rows. Group
chip writes by VBL. Default inputs are fixtures, the following kit
tunes and `ym/square-sync`, covering targets and operations missing
from dumps.

`voices`, `counted`, `envelope-counted`, `deferred`, `mapped`, `cut`,
`cuts`, `copy-from-frame`, `sync`, `sync-targets`, `sync-volume`,
`sync-even`, `sync-heads`, `sync-copies`, `sync-starts` and
`sync-start-copies`.

Effects bit 4 selects deferred starts. Count installer writes in the
invoking tick. Bits 5 to 7 select lookup. For recuts or remaps without
timer writes choose the latest tick consistent with later ticks.
Play-once sources stop at the last row. In frames without chip writes
allow step 4 either side of ticks.

Check successive sync writes at length n (SPEC.md 1.12.3).

| Write | Value | Timing |
|---|---|---|
| Fine | 2 | First write |
| Coarse | 0 | Less than 32 cycles later |
| Coarse | 15 | 64n cycles after first write |
| Fine | Fine value | Less than 32 cycles later |
| Coarse | Coarse value | Less than 32 cycles later |

Frame syncs use current length. For tick syncs try every row-change
position among ticks (SPEC.md 4.4.1, 5.1). Switch length and copied
values there. Distinguish the first tick after start or change.

Start sync counts as frame sync within the effect step (SPEC.md
4.3 step 7). Measure select bus access to write 1 (`SSTART_CYCLES`).
For the first tick's write 1 subtract one period, estimated from
median spacing of the next seven ticks. A tick between stop writes
reads the ending source.

| Start sync | Default cycles | `-perf` cycles | Median tolerance across starts |
|---|---|---|---|
| Write 1 | 168 | 200 | 5 steps |

Report gaps crossing these stamps separately and exclude them from
timing checks. In Hatari 2.6.1 (`src/video.c`) video counter restart
during MFP access delays stamps by elapsed access time until the
end-of-line interrupt.

| Trace line | First write cycles | Next write from | Restart | End of line | End of interrupt delay |
|---|---|---|---|---|---|
| 310 | 56 to 411 | 400 | 56 | 400 | 12 |

For `sync-volume` under `-abs` with the four-write sync of 0.24.2,
the sound clock recorded 163,585 syncs at intervals of 32, 32n and 32
cycles. Ten traces had a first gap of 20 cycles with write 1 stamped
at cycle 384 of line 310. The matched write reached the chip 12 cycles
before its stamp.

**17.2 `ym/keys.py [--keep]`** checks twelve subtunes in headless
Hatari (BINARIES.md 4.6 step 4). Send keys via command FIFO and read
subtune numbers from the R0 trace.

- RIGHT and DOWN advance. LEFT and UP go back. Both wrap.
- Two digits within the pause select 12. A digit that cannot begin
  a valid pair selects immediately.

Exit Hatari at the VBL limit without dialogs. Kill overdue runs.
`--keep` preserves the work directory. Exit 2 for missing `HATARI` or
`TOS` (16.3), 1 for wrong selection.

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
Hatari background writes (`--trace video_color`) for `ymxr-prg -perf`
with `-raster`. Count from red to yellow, subtracting tick bands and
SNDH entry overhead (performance.md).

**18.3 `ym/halves.py trace.txt`** reads `psg_write,video_vbl`. For each
written volume register report square wave edges, median half-period
and outliers.

**18.4 `ym/writes.py a.txt b.txt`** compares two such traces per
register. Report whether value sequences match and where they diverge,
counting from the first frame with a player write.

**18.5 `ym/avi.py in.avi out.wav [frame.png]`** extracts Hatari audio
as WAV and optionally the last frame as PNG.

<a id="whole-byte"></a>

**18.6 [`ym/whole-byte.py`](../ym/whole-byte.py)** emits YMXS version 4
with six 800-row sections at 50 Hz. The first uses frame writes alone.
The next four use full-byte registers (introduced in YMXR tune version
5, SPEC.md 3.1.6). In the sixth one timer writes both envelope bytes
(YMXR tune version 6, SPEC.md 2.1.3). See the
[original measurements](experiments.md#a-timer-on-a-whole-byte-heard).

```sh
mkdir -p dist/whole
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

**19.1** The Java reference sources are in
[`src/main/java/org/ymxr/`](../src/main/java/org/ymxr).
The Go module `github.com/odipar/ymxr/go` is in [`go/`](../go).
Tag both at the same commit, e.g. `v0.1.0` and `go/v0.1.0` (20.3).

**19.2 Java.** Use Maven, Java 23 and rmac (`-Drmac=PATH`).
For each dependency below, check out the version in
[pom.xml](../pom.xml) and run `mvn install` in that checkout.
The versions in [go.mod](../go/go.mod) must match.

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
| DTX | 0.18.0 | `github.com/odipar/dtx/go v0.18.0` |
| YMXS | 0.17.0 | `github.com/odipar/ymxs/go v0.17.0` |

Start `.github/workflows/test.yml` manually in Actions or with
`gh workflow run test.yml`. Pushes do not trigger it. The first job
caches Maven Central plugins and libraries. Twenty jobs can then run
in parallel in a public repository with Go, rmac, unicorn and DTX's
`dtx-write`.

| Jobs | Checks |
|---|---|
| 1 | `bin/suite '-Dtest=!RigCallsTest'` |
| 1 | `bin/suite -Dtest=RigCallsTest -Drig.shard=none` |
| 8 | Built tunes in 64 runs (32 cores with and without `-lazy -restore2`) |
| 4 | Linked kit on 16 switch combinations |
| 2 | Linked generated tunes on 16 combinations |
| 1 | `test_ymxr.py -refill` on eleven fixtures |
| 1 | `-cycles -abs` for the absolute build |
| 1 | `-cycles -map` for lookup and cuts |
| 1 | `-stub`, `-hatari`, `-clock`, `-cost`, `-xpatch` under Hatari and EmuTOS (17) |

Each matrix job runs one `RigCallsTest` method via `bin/suite` with
`-Drig.shard=k/n` (19.6).

**19.3 Go.** From `go/`, `go build ./cmd/...` fetches the modules
above and checks compilation. To save standalone executables with
the 68000 binaries and DTX's sixty-seven images embedded, use
[the build command](../README.md#building-and-testing).

**19.4 Parity.** `ParityTest` compares Java and Go exit codes, output
bytes and standard error excluding progress. It skips without `go`
on the path or a Java build.

- For each `ym/test` dump check `ym-to-ymxs`, `ym-to-ymxr`,
  `ymxs-to-ymxr`, `ymxr-bind`, `ymxr-sndh`, `ymxr-prg`,
  `ymxr-trace -r200` and `ymxr-check`.
- Flag cases include `-k1`, `-m480`, `-r`, `-r100`, `-copies`,
  `-k1 -m1129 -copies`, `-tOne -cTwo -raster`, `-lean` and `-r2000`.
- Check two tune files through `ymxr-multi`, `ymxr-sndh` and `ymxr-prg`.

**19.5 Where the trees differ.**

| input | the Java tree | the Go tree |
|---|---|---|
| `ymxr-check` on a named file that is absent | the verdict `unreadable: <message>`, counted as a dump, exit 1 | the error `<stat message>`, exit 2, before any verdict |
| `ymxr-check` on a named file that is present and fails to read | `unreadable: <message>` | `unreadable: <file name>` |
| `ymxr-check` on several files | read in parallel | read in order |
| the ring of `-mN` | `Math.round` of a float | a float64 plus 0.5, equal for N of 0 upward |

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

By default `RigCallsTest` uses 64 runs for built tunes and 16 switch
combinations per linked set (17).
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

**20.3** Set the version in `pom.xml` and in the banner of
`68k/YMXR_prg.S`. `BinariesTest` compares the two. Tag the release
commit `v<version>` with message `YMXR <version>` and the module tag
`go/v<version>` (19.1). Publish all seven archives and `MANIFEST.txt`.

**20.4** Use the newest [release entry](RELEASES.md) as release text.

**20.5 WebAssembly.** Build `go/wasm` with `GOOS=wasip1 GOARCH=wasm`.
The WASI preview 1 module `ymxr.wasm` runs any of the sixteen tools.
Pass the tool name first, then its usual arguments. An unknown name
prints `ymxr: the first argument names a tool:` and the sixteen names,
then exits 2. Use `ymxs-check` (22) before exporting from a page.

`WasmTest` compares bytes, reports and exit codes under Node with the
native tools. It checks every dump through `ym-to-ymxs` and `ym-to-ymxr`,
then each structure through `ymxs-to-ymxr`, `ymxs-to-sndh`, `ymxs-to-prg`
and `ymxs-check`. For the nine commands of a dump, a tune file or an
SNDH file, coverage includes one sample dump and named files. Other cases
cover lookup cores with mappings, a warning and invalid input.

A call past 600 seconds ends, and the test fails with the command.

WASI prints `No such file or directory` where macOS and Linux print
`no such file or directory`.

**20.6 Scripts in `wasm/`.**

| Script | Function |
|---|---|
| `ymxr-wasi.js` | Implements 21 WASI imports for workers and Node. Buffers standard input, output and error. Mounts caller files read-only at `/`. |
| `ymxr-worker.js` | Runs page tools and packs column groups for both runners. |
| `ymxr.js` | Exports the page interface below as an ES module. |
| `ymxr-node.mjs` | Runs the native command line under Node. Loads the adjacent module or `YMXR_WASM`. Makes file and directory arguments available to the tool. Turns off the background compiles of JavaScript, on which Node can hang at exit. |

`run(tool, flags, input, options)` resolves to
`{ exitCode, output, report }`. Options are `onReport`, `files` and
`signal`. Use `runTool(tool, flags, input, onReport)` for a callback
alone. Page calls run sequentially in request order. Cancelling via
`signal` or `stop()` ends the workers. The next call starts a new worker.

For large `ymxs-to-prg` exports both runners distribute live columns
among up to eight workers. DTX4 to DTX6 pack all live columns together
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

<a id="ymxs-tools"></a>

## 22. YMXS's tools

**22.1** Both trees include five YMXS commands alongside the
eleven YMXR commands. For `ym-to-ymxs`, `ymxs-check`, `ymxs-merge`,
`ymxs-json-to-csv` and `ymxs-csv-to-json` use the inputs, outputs,
reports, errors and help in the YMXS command guide (`doc/tools.md`) at
the dependency version in [pom.xml](../pom.xml) and
[go.mod](../go/go.mod) (19.2).

- The scripts under `bin/` run the YMXS classes (2.1).
- The Go commands and the WebAssembly module (20.5) run the packages of
  `github.com/odipar/ymxs/go/cli`.

**22.2** `ParityTest` and `WasmTest` run the shared cases of YMXS,
`go/cases` in its module, on `ym-to-ymxs` in Java, Go and WebAssembly.
Each case compares the exit code, the output and the report.
