# YMXR command guide

This is the reference of the YMXR commands. If you have not used them
before, start with [building an Atari ST
program](../README.md#getting-started). To find the command for a job,
look for its input and output in [the table of commands](#2-commands).
`-help` prints the flags of a command.

| Task | Reference |
|---|---|
| Interpret reports and exit codes | [Invocation](#3-an-invocation) |
| Choose compression and memory use | [Packing](#4-the-packers-flags-the-padding-and-the-fill) |
| Convert YMXS JSON | [Tune, SNDH and program output](#7-ymxs-to-ymxr-ymxs-to-sndh-and-ymxs-to-prg) |
| Inspect a file | [Trace and layout](#9-ymxr-trace-and-ymxr-layout) |
| Select a clock | [SNDH](#12-ymxr-sndh) or [TOS program](#13-ymxr-prg) |
| Call the player | [Player interface](#15-the-player) |
| Build or install | [Java and Go](#19-the-two-trees), [release](#20-a-release), [environment](#21-the-environment) |

A *structure* is a [YMXS multi](ymxs.md) in JSON. A *dump* is a YM file:
YM3!, YM3b, YM5! or YM6!, as it is or in an LHA archive. Other terms are
defined with the [format](SPEC.md) and the [binary
layouts](BINARIES.md).

**Conventions.** A number such as 8.3 is a clause of this document. In a
quoted line a capital letter is a value and `<x>` a text, and the clause
explains both. A number is decimal. A format such as `%7d` is that of
`printf` in C. `Note:` marks text that explains and does not define.

---

## 1. Definitions

**1.1** A tool reads standard input, and some commands also read files
that you name (3.9). The output goes to standard output, and all
messages to standard error. `ymxr-multi` reads only named files (11),
and `ymxr-check` also directories (8). All messages, and the lines of
`ymxr-check`, are UTF-8 in every locale.

**1.2** An *invocation* is one run of a tool, with its arguments and its
input. It ends with an exit code (3.6).

**1.3** The *summary line* on standard error reports success. It begins
with `<tool>: `, and the rest is defined with each tool. Notes can come
after it (3.7).

**1.4** In the *report* a tool prints details about its work. The
summary, the notes and the warnings are not part of it. It has
*headings*, which begin at the left margin, and *rows*. A row is
`  %-22s %s`: two spaces, a name in 22 characters, a space and a value.

**1.5** A *note* is about something in the input that does not stop the
tool. In a report it is a line with `  note: ` and the text, at the
point where the tool finds it. With `-silent` it comes at the end, after
two spaces. *Counted notes* (5.6) always come last, also after two
spaces.

**1.6** A *warning* comes from the check of a structure (7.2, YMXS,
doc/tools.md 5), or from a model of how the subtunes will play, for an
SNDH file or a program (12.5, 12.6).

**1.7** An *error* in the input, the invocation, reading or writing ends
the tool, and standard output is then empty. The message begins with
`<tool>: `. If it has several lines, only the first one does (7.1).

**1.8** A *progress line* is `  <what> N of M (P%)`: N of M steps are
done, which is P percent. It is printed when another tenth is done, and
at most once a second. `<what>` is `read` in `ymxr-check` (8.5). While a
table is packed it is `packing the columns`, where M is the number of
packings: one for each live column with each ring and each packer that
is tried.

**1.9** The texts below have the plural. For the number 1, summaries,
reports and notes have the singular: `1 row`, but `0 rows` and `2 rows`.

---

<a id="2-the-sixteen-tools"></a>

## 2. Commands

Every command has `-silent` and `-help`, and the eleven commands of YMXR
also `-version`. Where the column with the flags has the name of a
command, all flags of that command apply. Input is standard input,
unless the table has something else (3.9). The three commands of section
7 read named files, or several JSON structures one after another.
`ymxr-sndh` and `ymxr-prg` read named tune or multi files, or one file
on standard input.

| Command | Input | Output | Flags |
|---|---|---|---|
| `ym-to-ymxr` | Dump | Tune (SPEC.md 3.3) | `-kK`, `-periodQ`, `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-dtx6`, `-dtx7`, `-pairs`, `-extraN`, `-capT`, `-dD`, `-rRR`, `-r` |
| `ym-to-ymxs` | Dump | Single-tune structure (6) | `-rROW`, `-r` |
| `ymxs-to-ymxr` | Structures | Tune or multi (BINARIES.md 0) | `-unheard`, `-kK`, `-periodQ`, `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-dtx6`, `-dtx7`, `-pairs`, `-extraN`, `-capT`, `-dD`, `-perf`, `-share`, `-separate` |
| `ymxs-to-sndh` | Structures | SNDH (BINARIES.md 3) | `ymxs-to-ymxr`, `ymxr-sndh` except `-host`, `-bank[N]` and `-useFILE` |
| `ymxs-to-prg` | Structures | TOS program (BINARIES.md 4) | `ymxs-to-sndh`, `-rROWS`, `-pal`, `-fill[N]`, `-fillNf`, `-noteTEXT` |
| `ymxr-check` | Dump, tune or named paths | Verdict per file | `ym-to-ymxr` |
| `ymxr-trace` | Tune | Record (SPEC.md 7) | `-rROWS` |
| `ymxr-layout` | Multi, bound tune, SNDH, program, host player, host tune or resident bank | Record (BINARIES.md 6) | - |
| `ymxr-bind` | Tune | Bound tune (BINARIES.md 1), host tune (BINARIES.md 7) | `-lazy`, `-restore[G]`, `-host`, `-useFILE` |
| `ymxr-multi` | Named tunes | Multi | `-nNAME`, `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-dtx6`, `-dtx7`, `-extraN`, `-capT`, `-dD` |
| `ymxr-sndh` | Tunes or multis | SNDH, host player or resident bank (BINARIES.md 7) | `-tTITLE`, `-cCOMPOSER`, `-wWRITER`, `-raster`, `-lean`, `-pcrel`, `-abs`, `-callbacks`, `-buffered`, `-lazy`, `-restore[G]`, `-vbl`, `-tc`, `-carried`, `-host`, `-bank[N]`, `-useFILE` |
| `ymxr-prg` | SNDH, tunes or multis | TOS program | `-rROWS`, `-vbl`, `-tc`, `-pal`, `-fill[N]`, `-fillNf`, `-perf`, `-noteTEXT`, plus `ymxr-sndh` except `-host`, `-bank[N]` and `-useFILE` for tunes and multis |
| `ymxs-check` | Structure | Original text, or with `-unheard` the filtered structure (YMXS tools.md 6) | `-unheard` |
| `ymxs-merge` | Successive structures | Combined structure (YMXS tools.md 8) | `-unheard` |
| `ymxs-json-to-csv` | JSON | CSV (YMXS tools.md 7) | `-unheard` |
| `ymxs-csv-to-json` | CSV | JSON (YMXS tools.md 7) | `-unheard` |

**2.1** In the Java tree, the script `bin/<tool>` calls `bin/run` with
the class in this table. In the Go tree the program has the same name,
under `go/cmd/<tool>` (19).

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

**3.1 Arguments.** Help comes before everything else (3.8). `-silent`
can be anywhere among the arguments. The other flags are in section 2.
An argument that does not begin with `-` is the name of a file, for
`ymxr-check`, `ymxr-multi`, `ymxr-sndh`, `ymxr-prg` and the tools of
section 7. If `-rROWS` or `-copies[S]` comes more than once, the last
one counts.

**3.2 A wrong call** prints one line and exits with code 2. X is the
argument. The five tools of YMXS have the messages of YMXS (22). When is
a flag checked?

- An unknown flag is an error before the input is read.
- A flag with a number is checked before the input is read, in
  `ym-to-ymxr`, `ymxr-check`, `ymxr-trace`, `ymxr-sndh`, `ymxr-prg`,
  `ymxr-bind`, `ymxs-to-prg` and `ymxr-multi`, with these exceptions.
- The tools of section 7 check `-kK`, `-periodQ`, `-mN`, `-capT`, `-dD`,
  `-extraN`, `-copies[S]` and `-restore[G]` after the structure, and
  `ymxs-to-sndh` also `-vbl` with `-tc`. If the structure has an error
  too, that one is reported, with exit code 1.
- `ymxr-prg` must read its input to identify an SNDH file, for which the
  flags of `ymxr-sndh` are an error (13.1).

| Applies to | Condition | Diagnostic |
|---|---|---|
| Except YMXS tools (22) | Unknown flag | `not a flag of the tool: X` |
| `ymxr-sndh`, `ymxr-prg` | X begins `-copies` or `-cap` | `not a flag of the tool: X; a tune file is packed already` |
| `ymxr-sndh -host` | X begins `-t`, `-c`, `-w` or `-vbl` and is neither `-callbacks` nor `-carried` | `a host player has no tag block: -host leaves out X` |
| `ymxr-sndh -bank` | N is a decimal integer below 2, or another text | `-bank reads a number of tunes, 2 or more: X` |
| `ymxr-sndh -bank` | Any other flag except `-silent` | `-bank writes the source tables that tunes share, and reads no other flag` |
| `-useFILE` | No name after `-use` | `-use names the file of a bank: -useGAME.YMI` |
| `-useFILE` | `-host` is absent | `a bank is for a host player and its tunes: -use needs -host` |
| `-kK`, `-mN`, `-capT`, `-dD`, `-extraN`, `-periodQ` | Invalid decimal integer | `not a number: X` |
| `-copies[S]` | Invalid decimal number | `not a number: X` |
| `-dtx` prefix | Other than `-dtx3`, `-dtx4`, `-dtx5`, `-dtx6`, `-dtx7` | `not a flag of the tool: X` |
| `-capT` | T outside 0 to 65,535 | `the cap is 0 to 65535, not T` |
| `-dD` | D outside 1 to 255 | `the depth is 1 to 255, not D` |
| `-extraN` | N outside 0 to 1,000 | `the extra is 0 to 1000 thousandths, not N` |
| `-kK`, DTX3 to DTX6 (4.9) | K outside 1, 2, 4 | `the unit is 1, 2 or 4, not K` |
| `-kK`, DTX7 | K outside 1, 2 | `the unit of DTX7 is 1 or 2, not K` |
| `-periodQ` | Q outside 1, 2, 4 | `the period multiple is 1, 2 or 4, not Q` |
| `-restore[G]` | G is not a number of at most nine digits | `not a gap of frames: X` |
| `ym-to-ymxr`, `ymxr-check` | Text after `-r` that is not a whole number of 0 or more (bare flag allowed) | `X is not a row number` |
| `ym-to-ymxr`, `ymxr-check` | Two repeat options, X then Y | `X and Y are two repeat options, and one is the most` |
| `ymxr-trace`, `ymxr-prg`, `ymxs-to-prg` | Missing or invalid decimal integer after `-r` | `not a row count: X` |
| `ymxr-multi` | Zero files | `ymxr-multi tune.ymxr [more.ymxr ...] [-nNAME]... [-mN] [-copies[S]] [-dtx3\|-dtx4\|-dtx5\|-dtx6\|-dtx7] [-extraN] [-capT] [-dD]` |
| `ymxr-multi` | Excess `-nNAME` flags | `N names for M tune files` |
| `ymxr-prg` | Tune-only `ymxr-sndh` flag on SNDH input (13.1) | `X is a flag of a tune file or a multi file, and the input is an SNDH file` |

The messages of `-fill` are in 13.1, and those about two clocks in 12.1
and 13.1.

**3.3 `-silent`** leaves out the report and the summary. Notes (1.5,
3.7), warnings and errors are still printed. The verdicts and the
summary of `ymxr-check` (8.5) are its output, and are still printed.

**3.4 Reading.** A tool reads all of standard input before it prints
anything, except the message of a wrong call. If reading fails, the
message is `cannot read standard input: ` and the error of the system,
with exit code 2.

**3.5 Writing.** The output is written once, at the end. Only `ymxr-trace`
writes its record while it makes it (9.1). If a write fails, the message
is `cannot write standard output`, with exit code 2.

**3.6 Exit codes.**

| Exit | Result |
|---|---|
| 0 | Output and warnings complete |
| 1 | Invalid input, unencodable structure (7.1) or failed dump check (8) |
| 2 | Invalid invocation, I/O failure or failed subprocess |

**3.7 The order on standard error** is: the warnings about the input
(7.2), the report in the order of the work, the summary, the notes that
`-silent` moved to the end (1.5), and the counted notes. In 5, 6, 7.4 and
11 these notes come before the file is written, and in 7.5 and 7.6 after
it. For the warnings about load and ticks see 7.2.

**3.8 `-help` and `-version`.** If one of the arguments is `-help`, `-h`
or `--help`, the tool prints its help on standard output and exits with
code 0. It does not look at the other arguments or at the input. If the
help cannot be written, the message is `cannot write standard output`,
with exit code 2.

The text is in `go/help/<tool>.txt`: the input and the output, the forms
of the command, details about the input, one line for each flag, and the
section of this document. The Go tool has the file inside it, and the
Java build copies it to the class path, so both print the same bytes.
The word `VERSION` in the link of the file is the release, so the link
is to this document in that release. The five commands of YMXS (22)
print the texts of YMXS.

`-version` and `--version` print the name of the tool and the release in
`go/help/version.txt`, such as `ymxr-prg 0.48.3`, in the same way as the
help. With both flags the tool prints the help. The five commands of
YMXS do not have this flag.

**3.9 Named files** are read in the order of the arguments. Without a
name, a tool reads standard input, if the command allows that. If file F
cannot be read, the message is `cannot read F: ` and the error of the
system, with exit code 2. An error in a structure (7) or in a multi file
(12, 13) has `F: ` before it. For a tune file it is `subtune N:
<message>`, where N is its place in the set (12.2).

A YMXS structure in JSON is an error in a tool that reads a tune file,
with exit code 1. The message is `this is a YMXS structure: ` and one of
these, with `F: ` before it for a named file:

| Tool that reads it | End of the message |
|---|---|
| `ymxr-prg` | `ymxs-to-prg reads it` |
| `ymxr-sndh` | `ymxs-to-sndh reads it` |
| `ymxr-sndh -host` and `-bank`, `ymxr-bind`, `ymxr-multi`, `ymxr-trace` | `ymxs-to-ymxr makes a tune file from it` |

---

## 4. The packer's flags, the padding and the fill

| Operation | Commands |
|---|---|
| Pack and pad (4.1 to 4.5) | `ym-to-ymxr`, `ymxs-to-ymxr`, `ymxs-to-sndh`, `ymxs-to-prg`, dump conversion in `ymxr-check` |
| Repack with the recorded unit and period multiple (11.1) | `ymxr-multi` with `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-dtx6`, `-dtx7`, `-extraN`, `-capT` or `-dD` |
| Add claims and restores when binding (4.8) | `ymxs-to-sndh`, `ymxs-to-prg`, `ymxr-bind`, `ymxr-sndh`, `ymxr-prg` when linking tune files |

**4.1 `-kK`.** K is the unit the table packs at, DTX's `k`. In DTX7 it
is 1 or 2, and 1 by default (DTX, SPEC.md 2.8). In DTX3 to DTX6 it is 1,
2 or 4, and 2 by default (DTX, SPEC.md 2.4 to 2.7).

**4.2 `-mN`** sets the size of the ring in bytes. In DTX3 to DTX5 the
ring must be a multiple of the period P, at least 2P (4.4), and within
the reach of the player. The tool uses the size nearest to N for which
this is true. If that is not N, it reports `the ring is A bytes: a
multiple of the period within the player's reach`, where A is the size.

Without `-m`, or with `-m0`, the tool tries several sizes: 2P, 4P and so
on, up to 64P, as far as the player can reach them. If DTX cannot pack
the table with a size, the tool skips it and reports `no table through a
ring of A: <message>`. If no size is left, the message of DTX is the
error, with exit code 1.

| Columns | Candidate rings in bytes at unit 2 |
|---|---|
| 30 | 60, 120, 240, 480, 960, 1,920 |
| 34 | 68, 136, 272, 544, 1,088, 2,176 |
| 38 | 76, 152, 304, 608, 1,216, 2,432 |
| 42 | 84, 168, 336, 672, 1,344, 2,688 |
| 46 | 92, 184, 368, 736, 1,472, 2,944 |
| 50 | 100, 200, 400, 800, 1,600, 3,200 |

Of these it keeps the one for which the table and the state block
together are the smallest. With `-copies` it packs the best two again
with copies, and keeps the smaller result. For a set of tunes see 4.7.
The largest ring depends on the number of live columns, because the
player reaches the last one with a signed 16-bit displacement (SPEC.md
3.3.3). For DTX3 to DTX5 a ring is also at most 32,512 bytes:

| Live columns | Maximum ring bytes | Example version |
|---|---|---|
| 2 or fewer | 32,512 | All |
| 30 | 1,129 | 9 |
| 34 | 992 | 10 |
| 38 | 885 | 11 |
| 41 | 819 | 15 |
| 42 | 799 | 16 with bar |
| 53 | 630 | 17 |
| 54 | 618 | 17 with bar |

**DTX6 and DTX7.** The ring of a DTX6 table is always 256 bytes. If
`-mN` is another number, the tool reports `the ring is 256 bytes: the
ring of DTX6`.

The ring of a DTX7 table is a multiple of 32 bytes, from 64 to 256
(SPEC.md 3.3.3). The tool uses the one nearest to N. If that is not N,
it reports `the ring is A bytes: DTX7 has the multiples of 32 from 64 to
256`. Without `-m`, or with `-m0`, DTX packs the table with each of the
seven sizes, and keeps the one with the lowest price: 160 cycles for
each byte of the table, and the cycles of its refills (DTX, tools.md).
With `-pairs` it adds 320 cycles for each byte of the state block (4.9).
These prices are without the calls of 4.9, which make a table smaller
but not a state block, so a byte of the state block counts twice. The
ring is chosen before the longest play call is made shorter (`-extraN`,
4.9).

**4.3 `-copies[S]`** lets the packer copy from the literals of a column
too, and not only from the ring. It packs each live column with and
without such copies, and keeps the smaller one. If one column has them,
bit 0 of the payload flags is set (DTX, SPEC.md 2.4). With S the packer
searches up to S seconds longer for each live column, and up to twice S
if the loop begins after row 0 and is longer than the ring. Without `-m`
it does so for two rings, and in a set for one ring of each tune. S is a
decimal number, such as `2`, `0.5` or `1e-2`. The result can differ from
run to run. Without the flag there are no such copies, and packing is
faster. Only a DTX3 table can have them, so the flag is an error for the
other variants (4.9).

**4.4 Padding.** The number of rows and the repeat row must be multiples
of the unit K (SPEC.md 6, rule 6). If they are not, the tool adds rows
before it encodes the tune. With K = 1 this is never needed. An unset
row is a row in which all columns are unset.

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

In DTX3 to DTX5 the period P is the number of columns C, rounded up to a
multiple of K (DTX, abi.md 4). With `-periodQ` it is Q × C, rounded up
(4.10). In DTX6 it is rounded up to a power of two, and in DTX7 it is 32
for every number of columns. For examples at unit 2 see SPEC.md 3.3.3.

**4.5 The packing report.** For each tune the first line begins with
`the table: C columns of R rows, B bytes, packed at unit K`, where B = C
× R. These parts can follow, in this order:

| Condition | Text |
|---|---|
| Q = 2 or 4 (4.10) | ` and period multiple Q` |
| Always | ` through a ring of A` |
| Set optimisation, DTX3 to DTX5 (4.7) | `, the one the writer chose for the set` |
| Otherwise without `-m`, every variant except DTX6 | `, the one the writer chose` |
| Always | `, L live columns` |
| DTX variant V = 4 to 7 | `, as DTXV` |
| Positive cap | ` under a cap of T` |
| DTX5 to DTX7, depth N above 0 (4.9) | `, D of N` |
| `-pairs`, for a reader with two rings in a page (4.9) | `, two rings a page` |

Then there is one row for each column, in the order of the file (SPEC.md
3.3.5). The names are `R0` to `R13`, and for effects i = 0 to 3
`effect i target`, `effect i source`, `effect i timer control` and
`effect i timer count`. The columns that a file can also have are
`effect i mapping`, `effect i cut`, `voice A sync length` to
`voice C sync length`, and `the bar`.

- For a constant column with value V it is `%7d -> constant V`, with R.
- For a live column it is `%7d -> %6d bytes  (%5.1f%%)`, with R, the
  packed size b, and 100b/R. There are two spaces before the
  parenthesis.

The last two lines are `the sources: N tables of R rows, B bytes`, with
the totals of all sources, and `packed X bytes into Y (Z%), the state
block S bytes, the file F bytes`. X is the size of the table before
packing, C × R, and Y after it. Z is 100Y/X, with one decimal. S is the
size of the state block of the reader (DTX, abi.md 3), with `-pairs` of
the one for this tune alone (4.9). F is the size of the tune file.

**4.6 The name** of a tune comes from the input that each command
defines. Characters below a space are removed, and then the white space
before and after the name. What remains is cut at 255 bytes of UTF-8,
between two characters. If it is empty, the offset of the name is 0
(SPEC.md 3.3).

**4.7 The rings of a set.** In a set only one subtune plays at a time,
so all use the same memory for the state block, and it has the size of
the largest one (BINARIES.md 3.1). A smaller ring in one tune is then of
little use if another tune has a large one. Without `-m`, `ymxr-multi`
and the tools of section 7 therefore choose the rings for the whole set:

1. Pack each table with each ring size of 4.2, without copies.
2. Every size of a state block that results is tried as a limit B. For
   each tune, use the smallest table whose state block is within B. If
   two are the same, use the one with the smaller ring.
3. Use the B for which B and all tables together are the smallest. If
   two are the same, use the smaller B.
4. With `-copies`, pack each table again as in 4.3, with the ring that
   was chosen.

In DTX7 each table keeps the ring that DTX chooses for it (4.2), and the
state blocks are not compared. A set has one ring in a page of 256 bytes
(4.9), so the rings begin 256 bytes apart at every size. The reader's
data for a column is behind a ring where it fits (DTX, abi.md 3), so a
smaller ring can make the state block smaller.

For a single tune the ring is that of 4.2. After the reports of the
tunes (4.5) comes the line
`the set: N tunes, the tables T bytes, the state block S bytes`. T is
the size of all packed tables of the tunes together, without the
sources, and S that of the largest state block.

**4.8 `-lazy` and `-restore[G]`.** Without a claim list, a player claims
the timers of a tune at init and releases them when it stops. With these
flags, the tool adds claims and restores to the list of the bound tune,
so that the host has a timer while the tune does not need it. This is
called the *fill*. It applies to the implicit timers of files of
versions 7 to 18 (SPEC.md 3.6, BINARIES.md 1.1). Entries that the tune
already has stay as they are.

| Flag | Implicit timer |
|---|---|
| Neither | Claim at init and release at player shutdown (SPEC.md 4.1, 4.7). A row `Stop` ends the effect only. |
| `-lazy` | Delay the first claim until the call before first use (SPEC.md 4.1.1), as in 0.26.0. |
| `-restore[G]` | Restore after a `Stop` with at least G idle frames or the last `Stop` in a nonrepeating tune. Reclaim before reuse. First claim at init unless combined with `-lazy`. G defaults to 50. Read 0 as 1. |

How does the tool find where the host can have a timer? It marks each
call after which the timer can run, in any pass, and also the call
before the first use. The calls between them are the idle *stretches*.
The flags determine which of these the host gets.

The loop repeats the entries of its rows, so a stretch does not go
across the repeat row RR. It is within rows 0 to RR - 1, or within RR
to R - 1. After row R - 1 the same side must have the timer as after
row RR - 1. The host has it there only if it gets the stretches on both
sides.

A restore belongs in the first call of a stretch, and a claim in the
last. A call gets at most one entry, if possible. The entries of the
tune are placed first, and then the added ones, row by row, and in a row
effects 0 to 3 in turn. If the call already has an entry, the tool looks
further within the stretch, later for a restore and earlier for a claim.
If every call has one, it uses the first choice. A claim in the call for
row RR stays there, because an earlier call is not in the loop. A claim
before row 0 becomes one at init.

- With more than 65,535 entries the tool exits with code 1 and `the tune
  claims and restores a timer N times, and a claim list has 65535
  entries`.
- G is a number of at most nine digits. Otherwise the message is `not a
  gap of frames: -restoreG` (3.2).

**4.9 `-dtx3`, `-dtx4`, `-dtx5`, `-dtx6`, `-dtx7`, `-pairs`, `-extraN`,
`-capT` and `-dD`.** The flags `-dtx3` to `-dtx7` select the variant of
DTX in which the table is packed (SPEC.md 3.3.3). The default is
`-dtx7`, and if there are several, the last one counts.

| Flag | Live column | `-kK` | `-periodQ` | `-mN` | `-copies[S]` | `-capT` | `-dD` | `-pairs` | `-extraN` |
|---|---|---|---|---|---|---|---|---|---|
| `-dtx3` | ST4 (DTX, SPEC.md 2.4) | 1, 2 or 4, default 2 | Available | Available | Available | Error | Error | Error | Error |
| `-dtx4` | MAAT format version 1 (DTX, SPEC.md 2.5) | 1, 2 or 4, default 2 | Available | Available | Error | Available | Error | Error | Error |
| `-dtx5` | MAAT format version 3 (DTX, SPEC.md 2.6) | 1, 2 or 4, default 2 | Available | Available | Error | Available | Available | Error | Error |
| `-dtx6` | MAAT format version 4 (DTX, SPEC.md 2.7) | 1, 2 or 4, default 2 | Available | Error, always 256 bytes | Error | Error | Available | Error | Error |
| `-dtx7` | MAAT format version 5 (DTX, SPEC.md 2.8) | 1 or 2, default 1 | Error | 64 to 256 bytes (4.2) | Error | Error | Available | Available for one tune | Available, default 10 |

A flag with *Error* in the row of the variant is a wrong call (3.2). The
value of a flag is checked before that. X is the flag without its value,
V the variant of the call, and T the variants that have the flag, such
as `DTX4 and DTX5`: `X is a flag for T, and the table is DTXV`.

**Which one?** On the ten tunes of the guides, `-dtx7` had the shortest
mean play call. For the fewest bytes with one tune in memory use
`-dtx5 -k1`. For one tune in an SNDH file or a program there is also
`-dtx7 -m64`: twelve SNDH files are then 2% larger than with
`-dtx5 -k1` ([sizes](choice.md#the-flags)), and the mean play call is
30% shorter ([the formats](performance.md)). For a shorter longest call
use `-dtx7 -k2`. The [questions in the README](../README.md#choice) lead
to an output and its flags. See the comparisons in [dtx5.md](dtx5.md),
[dtx6.md](dtx6.md) and [dtx7.md](dtx7.md). The last two also have a set
of tunes.

**`-dD`** limits the calls that are open at once, 1 to 255. The default
is 6. In DTX5 to DTX7 a packed column can call parts of itself, and such
calls can be nested. The depth in the table is the deepest nesting of
any live column. It can be less than D, and is at least 1 in DTX5 and
DTX6, and 0 in DTX7. For each live column the state block has a stack,
of 4 bytes for each level in DTX5 and DTX6, and of 8 in DTX7 (DTX,
abi.md 3).

With a smaller D the table is often larger, and the state block can be
smaller. In DTX7 the stack of a column can also be behind its ring, and
the state block then keeps its size. The ten tunes of the guides, each
in DTX7 with its player, needed 52 bytes less with `-d3`, of 392,876,
and more with `-d1` and `-d2`
([measured](dtx7/measurements.md#a-limit-on-nested-calls)).

`-capT` limits the work of one refill, which unpacks P rows of a column.
T is 0 to 65,535, and 0, as without the flag, is without a limit. With a
cap, a refill has at most T tokens in the first pass, twice T in a pass
that is played again, and three times T across the end of a pass. With a
T of 1 some tunes that repeat cannot be packed, because the end of the
loop needs a token too. The error is then `no parse of units A to B
keeps a cap of T tokens in N units`. The ring for DTX3 to DTX5 is chosen
by the size of the table and the state block (4.2, 4.7). It is at most
32,512 bytes.

**`-extraN`** makes the longest play call of a DTX7 table shorter, and
the table can have up to N thousandths more bytes for it. N is 0 to
1,000. The default is 10, which is 1%. A call has the work of its row
and the advance to the next one, which refills a column. The tool
calculates the cycles of the first ([the cycles of a
row](#the-cycles-of-a-row)), and DTX adds those of the second (DTX,
tools.md). Then DTX changes two things to make the longest call shorter:

- the order in which the columns are refilled in a period, so that a
  long refill comes in a row with less work
- the tokens of a column, so that a long refill reads fewer of them. The
  column can then have more bytes.

A tune that repeats has its refills at other rows in each pass. The
calls of the later passes are therefore counted too, until the refills
come at the same rows again or 1,048,576 rows are counted. With
`-extra0` the packed columns together have at most the bytes that they
have without this step. For a higher N see [the peak in
performance.md](performance.md#playback-costs).

**`-pairs`** is for a DTX7 tune that has the player for itself. Its
reader can have two rings in a page of 256 bytes, if they are 128 bytes
or less (SPEC.md 3.3.3). With two live columns or more the state block
is then smaller, and a play call can need some cycles more. The flag
packs the tune for that reader:

- Without `-m` the state block is in the price of a ring (4.2). The
  result is a short ring with two in a page, or a longer one that costs
  fewer cycles.
- With `-mN` and a ring of 128 bytes or less, the packer counts the
  cycles of that reader, so the file can differ from the one without the
  flag. With a longer ring the file is the same.
- The packer also packs the table without one token of MAAT, the added
  match (DTX, tools.md). A reader for such a table is 520 or 528
  bytes smaller at unit 1, and 376 or 384 at unit 2. The packer keeps
  this table if it is smaller together with its state block and reader.

For the fewest bytes, compare `-m64` and `-m96`. On the ten tunes of the
guides one of the two needed fewer bytes than `-m128`, and no more than
the packer's choice. Where that was a longer ring, it needed fewer
cycles ([measured](dtx7/measurements.md#one-tune-with-its-player)).

| `-pairs` for one DTX7 tune | Commands |
|---|---|
| The default | `ymxs-to-sndh`, `ymxs-to-prg` |
| With the flag | `ym-to-ymxr`, `ymxs-to-ymxr`, the conversion of a dump in `ymxr-check` |

With several tunes the flag is a wrong call, after the structures are
read: `-pairs is for one tune, and the call has N`. The tunes share a
state block, which is as large as that of the largest tune (4.7).

**Which reader does a file have?** For one DTX7 tune `ymxr-sndh`,
`ymxr-prg` and `ymxr-bind` use the reader that needs the smaller state
block, also if the tune was packed without the flag. With two rings in a
page the state block of the same file was 23% to 47% smaller in the
tunes of the guides, and a play call 3 to 6 cycles longer on average
([measured](dtx7/measurements.md#one-tune-with-its-player)). If the
table is without the added match, the file has the smaller reader. A
set, a host player and a host tune have one ring in a page and the
reader with the added match, and can play a tune that was packed with
the flag.

The report of `ym-to-ymxr` (5.3) has these rows about the variant, DTXV.
Those from `-dtxV` on come after the row `-r, the repeat row`.

| Row | Variant | Value |
|---|---|---|
| `-m, the ring` without `-m` | DTX6 | `256 bytes, the ring of DTX6` |
| `-dtxV, the variant` | DTX3 | `DTX3, asked for` |
| `-dtxV, the variant` | DTX4 | `DTX4, asked for, without a cap` or `DTX4, asked for, under a cap of T tokens a refill` |
| `-dtxV, the variant` | DTX5 | As for DTX4, followed by `, at most D calls open at once` |
| `-dtxV, the variant` | DTX6 | `DTX6, asked for, at most D calls open at once` |
| `-dtxV, the variant` | DTX7 | `DTX7, the default, at most D calls open at once`, or with `asked for` if the call has the flag |
| `-pairs`, only if the flag was used | DTX7 | `yes: two rings in a page of 256 bytes, if they are 128 bytes or less` |
| `-extra`, only if the flag was used | DTX7 | `at most N thousandths more bytes, for a shorter longest play call` |
| `-copies` | DTX4 to DTX7 | `no: DTXV packs a live column with MAAT` |

**4.10 `-periodQ`** makes the period longer. Q is 1, 2 or 4, with 1 as
the default, for DTX3 to DTX6 (DTX, SPEC.md 2.4 to 2.7), which need the
format flag (4.9). The period is then Q × C rows, rounded up to a
multiple of the unit K (DTX, abi.md 4). Rings are again 2 to 64 periods
(4.2, 4.7), and for `-mN` the nearest multiple of the period.

A DTX7 table does not have a period multiple. Its period is always the
32 rows of a refill (SPEC.md 3.3.3), and the flag is an error (4.9).

A DTX6 period is a power of two of at most 128 rows: the ring of 256
bytes is a whole number of periods, two or more.

| Columns | Period at Q = 1 | At Q = 2 | At Q = 4 |
|---|---|---|---|
| 30 to 32 | 32 | 64 | 128 |
| 33 to 64 | 64 | 128 | Exit 1 with `no period from Q times C, 4 times C, up meets N of 256 and k of K: ...` |

**Why can a longer period raise the peak?** In each frame one live
column gets a refill, which unpacks that column for a whole period. With
Q = 2 or 4 a period has more frames than there are live columns. The
extra frames do not have a refill, but each refill unpacks more rows,
and so is longer. See [the
comparison](performance.md#a-period-multiple).

---

## 5. ym-to-ymxr

**5.1** This tool converts a dump to a tune file (ymxs.md). It imports
the dump as `ym-to-ymxs` does (6), adds the padding (4.4), and encodes
the tune. The name is the song name of the dump (4.6). With the same
repeat option and packing flags, the result is the same as that of
`ym-to-ymxs | ymxs-to-ymxr -separate`, byte for byte. The exception is a
dump with a timer above 125,000 ticks a second: this tool converts it,
and `ymxs-to-ymxr` has an error (YMXS, SPEC.md 3.3.4). Each volume of a
sample is a separate source here (7.8).

Every frame of a dump has values for all registers. In the tune, the
registers that are never heard are unset (7.7).

**5.2 The repeat row.** F is the number of frames of the dump, and L the
loop frame in its header. The rules are those of `ym-to-ymxs` (YMXS,
doc/tools.md 9.2). A call can have one repeat option:

| Option | Result |
|---|---|
| `-r` | Play once |
| `-rRR`, 0 ≤ RR < F | Repeat at RR |
| `-rRR`, RR ≥ F | Exit 2 with `row RR is outside the dump, whose rows are 0 to <F - 1>` |
| Omitted, L < F | Repeat at L |
| Omitted, L ≥ F | Repeat at 0 and note `the dump's loop frame L is past its last frame: the tune repeats to row 0` |

**5.3 The report** begins with `<format>: <title>`. The format is
`YM3!`, `YM3b`, `YM5!` or `YM6!`. The title is the song name, without
white space around it, or `(untitled)`. If the dump has an author, ` by
<author>` follows. Then come these rows:

| Row | Value |
|---|---|
| `frames` | `F at H Hz (m:ss)` followed by `, interleaved` or `, a record a frame` |
| `the loop frame` | `L of the dump's header` |
| `digidrums` (if any) | `N of B bytes in all` |

The next heading is `the flags: <flags>`, with the arguments of the
call, or `none, so the defaults below`.

| Row | Default | Explicit |
|---|---|---|
| `-k, the unit` | `K, the default` | `K, asked for` unless K equals the default |
| `-period, the multiple` | `Q, the default` | `Q, asked for` |
| `-m, the ring` | `the one the writer chooses, the default` | `N bytes, asked for` |
| `-r, the repeat row` | `RR, the dump's loop frame`, or `0, the first row` for L ≥ F | `RR, asked for` or `none, the tune plays once` for bare `-r` |

In DTX7 the row `-period, the multiple` is left out. The rows of 4.9
about the variant follow. The last row is `-copies`, for DTX3 with one of
these values:

- Without the flag,
  `no, the default: a live column packs without copies`.
- With 0 seconds, `yes, the opening passes alone, where copies pack a
  live column smaller`.
- With S seconds, `yes, S seconds of search, which packs another parse a
  run, where copies pack a live column smaller`.

Then comes the heading
`the effects: E of 4 run, S sources, at most 127`. Below it is a row
`N, R rows in all` for each kind of source that the tune has:
`square waves`, `digidrums`, `sinus SIDs` and `buzzers`. The packing
report is the last part (4.5).

**5.4 The summary line** is `ym-to-ymxr: F frames at H Hz, S sources,
effects <bits>, repeats at row RR: B bytes`, where F is the number of
frames of the dump, S that of the sources, `<bits>` the effects byte in
binary, and RR the repeat row after the padding. For a tune that plays
once it has `no row` in place of `row RR`.

**5.5 Errors.** For a dump that is not valid, the tool prints the
message of the reader and exits with code 1. For errors of the encoding
see 7.1.

**5.6 Counted notes.** A note is printed only if its number is above 0.

| note | counts |
|---|---|
| `N sinus SID frames dropped: the reference player runs an empty handler for them` | frames whose slot flags a sinus SID |
| `N digidrum triggers dropped: the file has no sample at that number` | frames whose slot flags a digidrum past the dump's samples |
| `N digidrums stopped at the row the tune repeats to` | drums running when the repeat row is read |
| `N frames on which a drum kept a SID from running on its voice` | frames of YMXS, ym.md 7.3 |

---

<a id="ym-import"></a>

## 6. ym-to-ymxs

**6.1** `ym-to-ymxs` is a command of YMXS (22). Its flags, its report
and its errors are in YMXS, doc/tools.md 9, and how a dump is imported
in YMXS, [doc/ym.md][ym-import]. For what YMXR makes of the effects see
[effect conversion](ymxs.md#encoding-a-tune).

**6.2** The structure has one row for each frame of the dump, without
the padding of 4.4.

[ym-import]: https://github.com/odipar/YMXS/blob/main/doc/ym.md

---

## 7. ymxs-to-ymxr, ymxs-to-sndh and ymxs-to-prg

**7.1 Reading a structure.** These three tools read named files or
standard input (3.9). The input can have several JSON structures one
after another, and each is checked, in order (YMXS tools.md 8.1).
`ymxs-check` is different: it checks only the first, and copies the
whole input.

If a structure has an error, the message is all lines of the check (YMXS
tools.md 4), and the exit code is 1. For empty input it is
`this is not JSON: EOF`, also with code 1. Input that is not UTF-8 is an
error with the line and the first wrong byte (YMXS tools.md 1.7), also
with code 1. For a named file, its name comes before each message.

The tunes of all structures together, in the order of the input, are the
set. Each is padded (4.4) and [encoded](ymxs.md). If that is not
possible the exit code is 1. All errors and their messages are in
[SPEC.md 6.5](SPEC.md#65-errors-of-a-writer). A row N in such a message
is a row before the padding. If there are several tunes, `tune N: `
comes before the message, and before each note of the padding (4.4).

- The writer checks the starts, the mappings, the cuts, the pitch targets
  and the limits of the sources. A change counts only if its timer is one
  of the tune.
- Some errors depend on the loop: a value after row N is one number in
  the first pass and another in the loop. For the kept target,
  prescaler, count and transformation of the last register this is rule
  2(l). For a pitch target it is also the case for the note, the detune
  and the two parts of the mapping ([ymxs.md](ymxs.md#conversion-errors)).

A mapping can select a transformation only for the last value of a
target. A tune in which a row does so is version 10, or higher if it uses
a later feature. Without such a row, and without a later feature, it is
version 9 (SPEC.md 3.3.5). For keys, volumes and fades see
[writing.md](writing.md) 5.7.

A tune with a start on a pitch target, 31 to 34, is version 17. It is
version 18 if a source there plays under a cut from 1 to 127, or if a
deferred start is from or to such a source. For these targets a mapping
can also have a level part, and for `pitchBuzzer` a shape part. These are
in the detunes and the sources of the file, and do not change its version.
The levels of a source can have other numbers in the file than in the
tune, and the file has only the detunes that rows select
([ymxs.md](ymxs.md#pitch-targets)).

**7.2 The warnings.** If a tune breaks a rule for writers of YMXS (YMXS,
SPEC.md 6.3), the tool prints `<tool>: warning: <finding>`, after the
check and before the report. If there are several tunes, `tune N: `
comes before the finding. During the report comes a warning for a change
of the rate in a row where a source that plays once can already have
ended. The converter calculates the end from the rate, and the result is
not exact. If the source has ended, the player starts its timer again:

    <tool>: warning: row N: Timer T changes the rate of a source that can have ended before this row, and a select written to an idle timer starts it

Another warning is for a register that a row sets while a pitch source
runs on it. The file leaves it out ([ymxs.md](ymxs.md#pitch-targets)). It
comes once for each timer, target and register, with the first such row.
If there are M more of these rows, the line ends with `, as in M more`:

    <tool>: warning: row N: the row sets Rn while Timer T plays on TARGET, and the file leaves the register out

After a deferred start in row S, the pitch source before it can still
run. If a row then sets a register of its target, the register stays in
the file, with this warning:

    <tool>: warning: row N: the row sets Rn while the start of row S can still wait, and Timer T plays on TARGET until its switch

The tools for SNDH files and programs also have warnings after the
report: about the load of the ticks (12.6), and for a buffered core about
its model of the ticks (12.5, 13.1). `-silent` does not remove warnings.

**`-unheard`** leaves out the periods that rows set while the tone or the
noise is silent, by the filter of YMXS (YMXS tools.md 3.9). The file and
the warnings are those of the structure that `ymxs-check -unheard` writes.
Before the warnings comes a line with the number of values that the
filter left out, which `-silent` removes.

    <tool>: N period values of silent voices left out

`placeReset` of a start is bit 5 of the control. If it is 0, the new
source goes on from the place modulo its length (SPEC.md 1.8.4).

**7.3 The tune file** has the title of the tune as its name (4.6). For
each tune the tool prints the packing report (4.5), and then a row with
the title, or `(untitled)`, and `R rows at H Hz, S sources: B bytes`. R
is without the padding. For a set, without `-m`, the rings are chosen
together (4.7). All tunes are then packed before the first report, and
the line of the set comes after the last.

**7.4 `ymxs-to-ymxr`** has the packing flags of section 2, such as
`-kK`, `-mN` and `-copies[S]`. For a DTX7 tune that will have the player
for itself, add `-pairs` (4.9). With `-perf` each tune also has the bar
column (SPEC.md 1.13). `-share` and `-separate` are for samples that play
at several volumes (7.8). For one tune the output is a tune file, without
a summary. For several it is a multi file (BINARIES.md 0), in the order of
the input, with the title of each, without the characters below a space
(4.6), or `(untitled)`. The summary is then `ymxs-to-ymxr: N tunes in a
multi file, B bytes`. 100 tunes or more are an error, with exit code 1
(11.2).

**7.5 `ymxs-to-sndh`** makes the tune files of 7.3 and puts them in one
SNDH file (12), with a subtune for each tune, in the order of the input.
One tune in DTX7 is packed with `-pairs` (4.9). To the flags of 7.4
the tool adds `-tTITLE`, `-cCOMPOSER`, `-wWRITER`, `-raster`, `-lean`,
`-pcrel`, `-abs`, `-callbacks`, `-buffered`, `-lazy`, `-restore[G]`
(4.8), `-vbl`, `-tc` and `-carried` (the whole core, 12.1).

| Field | Default without override |
|---|---|
| Title | First tune's title or `(untitled)` |
| Composer | First tune's author, or its composer for a blank author (BINARIES.md 3.2), if it is not blank |
| Converter | First tune's writer after trimming, then the default in 12.1 |
| Subtune names for multiple tunes | Each title or `(untitled)` |

The report is that of 7.3, without a summary. The errors of 12.2 have
exit code 1.

**7.6 `ymxs-to-prg`** makes the SNDH file of 7.5, with the ticks of
13.1, and puts it in the program of section 13. It adds the flags
`-rROWS` (0 by default), `-pal`, `-fill[N]` and `-fillNf` (13.1). With
`-perf` the program also shows the bands (13.1). The note of a tune is
its comments, unless a `-noteTEXT` sets another one, which can be empty
(13.1). The author, the composer and the writer in the details are those
of each tune, unless `-cCOMPOSER` or `-wWRITER` sets one for all. The
errors of 13.2 have exit code 1. The report is that of 7.3, with `the
details` (13.3) and `the program` added, without a summary. The value of
`the program` is `B bytes, until a key stops it` for ROWS 0, and
otherwise `B bytes, ROWS rows`.

**7.7 Registers that are never heard** are unset in every row of the
tune file. Their columns are then constant. The table and the state
block are smaller, and a call of play is shorter.

| Registers | Unset if | Row 0 must set |
|---|---|---|
| R6 | The noise of all voices is off in every row (bits 3 to 5 of R7 are 1) | R7 |
| R11, R12, R13 | All volumes are without the envelope, in every row and every tick (bit 4 of R8 to R10 is 0) | R8, R9, R10 |

The chip keeps its values from before the tune. Row 0 must therefore
set the registers in the last column, or start an effect on them. An
effect on R6 or R7 counts as noise, and one on R11, R12 or R13 as the
envelope. A transformation counts as the envelope if one of its entries
has bit 4.

**7.8 Samples at several volumes.** A song can have the same sample as
several sources, one for each volume. The tool can keep one of these
sources. The starts of the others then use it, through a transformation
from its volumes to theirs (SPEC.md 1.10). The ticks write the same
values as before, but a tick through a transformation needs [more
cycles](performance.md#a-tick-through-a-transformation).

| Flag | The volumes of a sample are |
|---|---|
| Default | One source if that saves bytes, by the table below |
| `-share` | One source |
| `-separate` | Separate sources |

If both flags are present, the last one counts.

A tune with a transformation needs a core with lookup (BINARIES.md 2.1).
`ymxs-to-sndh` and `ymxs-to-prg` link one if a tune needs it. For a host
with a core that is without lookup, use `-separate`.

Two sources can share if they have the same number of rows, the same
repeat row, and one map from the volumes of the first to those of the
second. For both, these conditions apply:

- They have 1,024 rows or more, one byte each. A transformation needs a
  page of 256 bytes in the workspace for each timer that uses it
  (BINARIES.md 5.6), so this is the size of the pages for four timers.
- Every start is on `setR8`, `setR9` or `setR10` with the identity. A
  change of the mapping while they can run excludes them.

The transformations of the tune are used first. If none of them fits,
the tool adds one with the name `volumes N`, up to 127 in all. If a
start has one mapping in the first pass and another in the loop, the
tune stays as it is.

By default the tool adds up bytes before it packs a tune. The tunes share
if the first row is at least as large as the others together. This is one
decision for all tunes of the call, because they have one player and one
workspace. `ymxr-multi` combines tune files as they are.

| Part | Bytes |
|---|---:|
| Saved: a source that every tune leaves out | 20, and 1 for each row |
| A transformation that a tune adds | 40 |
| A timer with its first mapping, in the tune file | 1 for each 32 rows of the tune |
| A timer with its first mapping, in the workspace | 1,024 |
| A transformation that a timer adds, in the workspace | 256 |
| The lookups in the player, if these samples bring the first transformation of the call | 6,144 |
| The same with `-buffered` or `-fill` | 2,048 more |
| The same with `-carried` | 18,432 more |
| The same with `-carried` and one of `-buffered` and `-fill` | 6,144 more than both |

For the workspace, the tune with the most bytes counts. `ymxs-to-ymxr`
writes a tune file alone, and counts the player that `ymxs-to-sndh` links
by default. The sum is above the real cost, by less than 5 KB in the
tunes of `ShareTest`, or 7 KB with `-buffered -carried`. It is an
estimate, because the tool does not pack the tunes for it, and in other
tunes it can be below the real cost. With `-dtx3` to `-dtx6` this can
happen with many starts at changing volumes, or with a long ring (`-m`).
In every format it can happen with `-carried`, `-callbacks` and `-raster`
together. The SNDH file can then be a few KB larger than with
`-separate`.

The report begins with one of these lines, where N is for all tunes of
the call. If the tunes have no such sample, the first one is present with
`-share` alone, and N is 0.

```
the samples: N replaced by another one at its volume
the samples: N kept, because using another one at its volume needs more bytes
```

---

## 8. ymxr-check

**8.1 Input.** The tool reads standard input, or the paths that you
name, in that order. For a directory it reads the `.ym` and `.ymxr`
files directly in it, sorted by name. Upper and lower case are the same.
A file that begins with `YMXR` is a tune file (8.7). Every other file is
read as a dump (8.3).

**8.2 The verdict** goes to standard output. `<name>` is the name of the
file without its directory, or `standard input`.

| Result | Output |
|---|---|
| Dump passes | `<name>: replays to its dump` |
| Tune passes | `<name>: the source, mapping and cut numbers pass the check` |
| Tune with a pitch block passes | `<name>: the source, mapping, cut and pitch numbers pass the check` |
| Neither after unpacking | `<name>: neither a YM3!/YM3b/YM5!/YM6! dump nor a tune file` |
| Failure | `<name>:` then each diagnostic on a new line indented two spaces |

**8.3 A dump** is converted as `ym-to-ymxr` does, with the same flags.
The tool then reads the tune file back and compares it with the dump, by
the [checks of the format](SPEC.md#64-the-check). The converter reads
the dump through YMXS, and the check has a separate reader for the
frames, the slots and the sources. After an error in the header or the
sources it stops. Otherwise it compares one pass and one loop, R + (R -
RR) frames, or R + 1 for a tune that plays once. After the frame with
the 20th error it stops too.

Each row is compared with its frame in the dump. A row of the padding
(4.4) must not write any of R0 to R13. The period of a silent tone, or
of silent noise, is compared only if the row sets it. R11 to R13 are left
out if they are unset in every row (7.7). For which of two effects on
one register plays, and how long a drum is, see YMXS, ym.md 7.3 and 7.4
step 4.

**8.4 Files that cannot be read or converted** have one line each:

| Failure | Diagnostic |
|---|---|
| Read | `unreadable: <message>` |
| Unpack | `the archive does not unpack: <message>` |
| Convert | `the converter fails on it: <message>` |

A repeat row outside the dump (5.2) has the message of the converter here
too, and exit code 1. For what is different in the Go tool see 19.5.

**8.5 Named paths.** Standard error has the line `N files to read`, with
`, at <flags>` after it if there are flags, and then progress lines with
`read` (1.8). The Java tool reads several files at the same time, and
the Go tool one after another. Both print the verdicts in the order of
the input, and then a summary on standard output:

- It begins with `N dumps, M wrong`.
- If there are tune files, `, T tune files, U wrong` follows.
- If there are other files, `, K files neither a dump nor a tune file`
  follows.

**8.6 The exit code** is 2 if standard input cannot be read or the
verdicts cannot be written (3.4, 3.5), if a directory cannot be listed,
or if the Go tool does not find a named file. It is also 2 for a
directory without `.ym` and `.ymxr` files. The message is then `no .ym
or .ymxr file in ` and the directory, and the tool does not check the
other paths. It is 1 if a check failed, or if standard input is neither
a dump nor a tune file, and 0 otherwise. A named file that is neither
only counts in K.

**8.7 A tune file** with a [file error](SPEC.md#file-errors) has the
line `the tune file does not read: <message>`. In any other the tool
checks the columns row by row, by the [checks of the
format](SPEC.md#tune-check): the numbers of sources, mappings and cuts,
the columns of a stop, and whether each cut is within its source. In a
tune with pitch targets it also checks the sources and the pairs of the
pitch block, and the rows that start such a source, or set a note or a
cut for it. For a deferred start it calculates the longest wait, in which
the note and the cut must be unset (SPEC.md 6.2, rule 7(d)). A start with
bit 5 of the control at 0 is correct for every place, because the place is
used modulo the length of the source (SPEC.md 1.8.4).

---

## 9. ymxr-trace and ymxr-layout

**9.1 `ymxr-trace`** reads one tune file and writes its record, a line
about the tune and a line for each call of play (SPEC.md 7.4). `-rROWS`
is the largest number of calls, and with `-r0` there is only the first
line. Without the flag, or with a negative number, there are R + (R -
RR) calls for a tune that repeats, and R + 1 for one that plays once.
The record always ends after the first `{"result":-1}`. It can be 100
times as large as the tune file, and the tool writes it in blocks of
64 KB, so the memory does not grow with it.

**9.2 The report** has the heading `the tune file: B bytes`, with these
rows:

| Row | Value |
|---|---|
| `the table` | `R rows of C columns, repeating at row RR`, or `R rows of C columns, playing once` |
| `the frame rate` | `H Hz` |
| `the sources` | `S` |
| `the rows to record` | `one pass and the loop once`, `one pass` for a tune that plays once, or ROWS |

C is 30 to 54 (SPEC.md 3.3.3).
The summary is `ymxr-trace: B bytes of rows`, after the last block.

**9.3 Errors**, with exit code 1:

- For a multi file the message is `this is a multi file of several
  tunes, and a record is of one tune`.
- For a tune file with an error (SPEC.md 3.3.4, R6.1) it is `no record:
  <message>`.

**9.4** The records of the [conformance kit](conformance/README.md),
with which other readers are compared, are made with this tool.

**9.5 `ymxr-layout`** reads a multi file, a bound tune, an SNDH file, a
TOS program (BINARIES.md 0, 1, 3, 4), or a host player, a host tune or a
resident bank (BINARIES.md 7), and writes one line of JSON for each part
of it (BINARIES.md 6). Its only flag is `-silent`.

The parts are those of BINARIES.md 6.2 to 6.8, as far as the file has
them.

**9.6 The report** has the heading `the file: B bytes, kind K`, where K
is `multi`, `bound`, `sndh`, `program`, `hostplayer`, `hosttune` or
`bank`. The rows `the tags`, `the tunes`, `the sources`, `the images` and
`the tables` have the number of lines of each. A row with 0 is left out,
and for 1 the name is singular. The summary is `ymxr-layout: N lines`.

**9.7 Errors**, with exit code 1:

- For a file of another kind (BINARIES.md 6.1) the message is `not a
  file BINARIES.md defines: no YMXM, YMXB, YMXT, YMXI, $601A, YMXH or
  SNDH`.
- For a multi file with an error it is the line in [BINARIES.md
  0.4](BINARIES.md#multi-errors).
- For a file with a part past its end, such as a cut SNDH file, it is
  `the record runs past the file's B bytes`.
- For a tag that fails [the check of an SNDH
  file](BINARIES.md#program-errors) it is the line in that table.

**9.8** The records of the [binaries
kit](conformance-binaries/README.md) are made with this tool.

---

## 10. ymxr-bind

**10.1** This tool converts one tune file to a bound tune, which has the
DTX reader in it that unpacks its table (BINARIES.md 1). For a DTX7
table that is the reader with the smaller state block (4.9). The claim
list of the tune stays, and `-lazy` and `-restore[G]` add entries for
the implicit timers (4.8).

**10.2 The report** begins with the heading and the first three rows of
9.2. The next heading is
`bound: DTX's reader for the table in place of the table`, with the rows
below. A is an offset in the bound tune. A part that the tune does not
have is left out.

| Row | Value | Meaning |
|---|---|---|
| `the reader's image` | `at A, B bytes` | From A to the transformation block or end of file |
| `the source tables` | `N of B bytes` | N sources from source 1 to the image |
| `the transformations` | `at A, T of B bytes` | T transformations from A to end of file, including padding |
| `the claim list` | `at A, N entries` | Append init claims if present |
| `the pitch block` | `at A, B bytes, and R bytes in the state block` | R bytes for the scales and the pitch sources (BINARIES.md 1.6) |
| `the state block` | `B bytes, which the host finds the workspace for` | Host workspace |
| `in all` | `B bytes, D over the tune file` | D = bound size minus input size |

If there are claims at init, the row of the claim list ends with
`, the claims at init of effect E`, or
`, the claims at init of effects E, F` for several. The summary is
`ymxr-bind: B bytes`.

**10.3 Errors**, with exit code 1. For a tune file with an error it is
the message of the reader. For a multi file it is `this is a multi file
of several tunes, and a bound tune is one tune: ymxr-sndh reads a multi
file`.

**10.4 `-host`** writes a host tune in place of the bound tune. It is
for a host that has one player and loads tunes one after another, and
the reader is in that player (BINARIES.md 7.2). The heading is then
`bound: a host tune, without the reader`, with these rows and then the
size:

| Row | Value |
|---|---|
| `the reader it needs` | `DTXV at unit K, a period of P rows` |
| `the near part` | `at A, B bytes` |
| `the resident bank` | `K source tables of it, B bytes`, if the tune has tables in the bank |
| `the packed table` | `at A, B bytes` |
| `the transformations` | `at A, B bytes` |
| `the workspace` | `B bytes, and those of the player` |

**10.5 `-useFILE`** leaves out the source tables that are in the resident
bank FILE (BINARIES.md 7.7). It is only for a host tune, so it needs
`-host`. The errors are:

| condition | exit | line |
|---|---|---|
| FILE cannot be read | 2 | `cannot read FILE: <message>` |
| FILE is not a bank | 1 | `FILE: not a YMXI file, which ymxr-sndh -bank writes` |
| the bank has another version | 1 | `FILE: version V of a bank is not 1` |
| the tables have changed | 1 | `FILE: the tables of the bank do not match its id` |
| table N ends after the end of the file | 1 | `FILE: table N of the bank is outside the file` |

---

## 11. ymxr-multi

**11.1** This tool puts several tune files in one multi file
(BINARIES.md 0), in the order of the arguments. The name of subtune i is
the i-th `-nNAME`. Without that flag it is the name in the tune file
(SPEC.md 3.3), and if that is empty the name of the file, from after the
last `/` to before the last `.`.

Each table is packed again, at the unit that it has. DTX7 does not have
a unit of 4, so in DTX7 such a table is packed at 2, and the tool
reports `packed at unit 2: the unit of DTX7 is 1 or 2`. The rings are
chosen for the set (4.7), unless `-mN` sets their size (4.2). For
`-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-dtx6`, `-dtx7`, `-extraN`,
`-capT` and `-dD` see 4.3 and 4.9. The rest of each tune file stays the
same.

The version of the multi file is the highest bound version in the set,
and at least 9 (BINARIES.md 1.2). For a tune of version 10 or 11 the
bound version is the same. For versions 12 to 16 it is 11 if the tune
has cuts, otherwise 10 if it has mappings, and otherwise 9. For version
17 it is 12, and for version 18 it is 13.

**11.2 Errors.** If file F cannot be read, the message is
`cannot read F: <message>`, with exit code 2. A tune file with an error
has `subtune N: ` and the message of the reader (writing.md 7), with
exit code 1. For 100 tunes or more the exit code is also 1, before
anything is packed, and the message is
`N tunes, and a multi file has 99 at most`.

**11.3 The report** has the packing report of each tune (4.5), in the
order of the input, and then the line of the set (4.7). The summary is a
line `ymxr-multi: <name>: B bytes` for each tune, and then
`ymxr-multi: N tunes, B bytes`.

**11.4 Reading a multi file.** A file of at least 8 bytes that begins
with `YMXM` is a multi file. The tools that read one check its version,
its count and its entries, in the order of [BINARIES.md
0.4](BINARIES.md#multi-errors). The first error is reported, with exit
code 1. A reader accepts versions 7 to 18, although a writer uses only 9
to 13 (11.1).

---

## 12. ymxr-sndh

**12.1 Input.** The subtunes are the tunes of all files, in the order of
the arguments (3.9). In a multi file each tune has a name. The name of a
tune file is as in 11.1, and a tune from standard input does not have
one.

**Output.** An SNDH file (BINARIES.md 3), with a player, the *core*, and
the subtunes. These switches change the player, and can be combined:

| Switch | Effect |
|---|---|
| `-raster` | Mark each timer tick in colour without changing the clock (performance.md). |
| `-lean` | Omit the interrupt-level drop and end-of-interrupt write at ticks. |
| `-pcrel` | Read source rows relative to the program counter (BINARIES.md 5.5). |
| `-abs` | Read rows at absolute addresses. Of `-pcrel` and `-abs` the last one counts. |
| `-callbacks` | Include callbacks (BINARIES.md 2.11). |
| `-buffered` | Prepare each frame in advance. Play executes its ring slot (BINARIES.md 2.12). |
| `-lazy`, `-restore[G]` | Insert claims and restores for implicit timers (4.8). |
| `-carried` | Write the entire selected core. |

**When are the ticks lean?** In an SNDH file and in a host player only
with `-lean`. Lean ticks switch the MFP to automatic end of interrupt,
and that also changes the interrupts of the host (BINARIES.md 5.2). In a
program the stub is the host, and the ticks can be lean without the flag
(13.1).

**What is in the core?** Only the blocks that the tunes need: the tool
links them (LINKER.md). `-carried` writes the whole core.

- The ticks read the rows of a source relative to the program counter,
  if every row is within reach. That is the case if the end of the last
  bound tune is at most 32,767 bytes after the first handler, which is
  at the start of the core plus field 26 (BINARIES.md 2.2). If it is
  further, a set gets a *room* within reach, and init copies a subtune
  that is too far away into it. If the room would be too far away as
  well, the ticks read at absolute addresses (BINARIES.md 3.5).
- Tables that differ only in their period share one reader. A part
  before the core, the *front*, writes the period into it at init
  (BINARIES.md 3.5).
- One tune in DTX7 has the reader with the smaller state block, also if
  its file was packed without `-pairs` (4.9). An SNDH file and a program
  have the state block in them, so both are smaller too.
- If bit 4 of the effects byte is set in one of the subtunes, the core
  has deferred starts. If bit 5, 6 or 7 is, or if a subtune has a pitch
  block, it has the *lookup*, for mappings, cuts, copy from frame and
  pitch targets. What the tunes do not use is left out (BINARIES.md 2.1).
- A core with the lookup has an area for the pages after it, as large as
  the subtune with the largest one needs. Its offset is in field 36. It
  is within reach of the first handler, and has T bytes for each pair of
  effect and form in the list, where T is the number of transformations,
  256 bytes for each page, filled or fallback, and 255 more. An effect
  whose page is not within reach uses a fallback (BINARIES.md 3.1, 5.6).

**The clock** is Timer C, if no subtune claims that timer, and otherwise
the VBL. `-vbl` and `-tc` select one. Both together are an error, `-vbl
and -tc name two clocks`, with exit code 2. For `-tc` with a tune that
claims Timer C see 12.2.

In a file with several subtunes, the VBL can be the clock only if all of
them are 50 Hz. For any other rate Timer C must be free. If the rates
differ, Timer C has one rate for the whole file, and each subtune still
plays at the rate it has (BINARIES.md 3.4).

**Tags.** Only characters $20 to $7E go into the file. A letter with an
accent becomes the letter without it, `ß` becomes `ss`, and typographic
quotes and dashes become `'`, `"` and `-`. Any other character is left
out, and a title without any is `(untitled)`. If the tag of a title, a
composer, a converter or a subtune then differs from the text, there is a
warning, also with `-silent`. In the programs of section 13 the details of
a tune keep the letters that the font of the ST has.

    <tool>: warning: the title in the tags is "Uber alles": a tag has only the characters $20 to $7E
    <tool>: warning: the composer is not in the tags: a tag has only the characters $20 to $7E

The report (12.4) has the text as you wrote it, without the white space
around it, or the default for a blank text.

| Tag | Option | Default |
|---|---|---|
| Title | `-tTITLE` | First name or `(untitled)` for a blank name |
| Composer | `-cCOMPOSER` | Omit |
| Converter | `-wWRITER` | `YMXR (ym-to-ymxr)` for absent or blank text |

A composer that begins with `ap` or `opies` would be the flag `-cap` or
`-copies`, `arried` and `allbacks` would be `-carried` and `-callbacks`,
and the title `c` would be `-tc`. Put a space before such a text, as in
`-c" apache"`. White space around a text is left out, and a blank text
counts as absent.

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
| the tag block and the front of a set (BINARIES.md 3.5) together exceed a `bra.w` | `the play entry branches B bytes, over the tag block and the front, and a bra.w reaches 32767` |
| Timer C is asked for and the claims byte of the set has it | `the set claims Timer C and the clock asked for is Timer C: the player's handler has that timer` |
| the core's descriptor fails its check (12.3) | the line of 12.3 |
| Forced `-pcrel` exceeds reach | [Core errors](BINARIES.md#core-errors), field 26 zero or positive |
| Lookup pages exceed reach | [Page area error](BINARIES.md#core-errors) |
| `-buffered` with `-lean` | `-buffered is built without the lean ticks: -lean names another core` |

**12.3 The descriptor of the core.** Before it links, the tool checks
the core that it has: its size, `YMXS` at 12, descriptor version 1, the
bound version, and the flags at 22 that the tunes need (bits 0 to 4, 6
and 7). The message is the first that applies in [BINARIES.md
2.10](BINARIES.md#core-errors).

`-pcrel` is an error if a row is not within reach (12.1). The tables of
the lookup, and the fallback of each effect, have a separate check
(BINARIES.md 5.6).

**12.4 The report** has these parts, in this order.

**Core.** The heading is
`the core: <file> linked for the set, B bytes of C`, where C is the size
of the whole core, and then `, the blocks left out: <blocks>` or
`, every block kept`. With `-carried` it is `the core: <file>, B bytes`.

**Switches.** The row `the switches` has the entries below that apply,
in this order. One of the three about how a row is read is always there.

| Condition | Text |
|---|---|
| `-raster` | `-raster, the raster monitor in` |
| `-lean` | `-lean, ticks that neither drop the interrupt level nor write an end of interrupt` |
| Lean ticks without the flag, in a program for a pitch source (13.1) | `ticks that neither drop the interrupt level nor write an end of interrupt: a tune has a source on a pitch target` |
| The same, in a program for one timer | `ticks that neither drop the interrupt level nor write an end of interrupt: a tune uses one timer at most` |
| PC-relative | `ticks that read a row through the program counter` |
| Explicit absolute | `-abs, ticks that read a row through an absolute address` |
| Automatic absolute (12.1) | `ticks that read a row through an absolute address: the tunes end past the 32767 bytes a displacement reaches` |
| Deferred start | `the deferred start in: a subtune defers a start` |
| Lookup | `the lookup in: a subtune maps a value, cuts a source, copies from frame or uses a pitch target` |
| [Short loops](LINKER.md#short-loops) | `a handler for each row of the short loops on <timers>` |
| Callbacks | `-callbacks, the room after each handler's rte for a jmp to a host's callback` |
| Buffered, B = `FRAME_MAX` | `-buffered, the ring the advance fills ahead of play, slots of B bytes at most` |
| `-lazy` | `-lazy, each implicit timer claimed in the call before the first row that runs its effect` |
| `-restore[G]` | `-restoreG, each implicit timer restored at a Stop followed by G frames or more before its effect runs again` |

`; ` separates the entries. G is the gap, and for G = 1 the text has
`1 frame`. `<timers>` is `Timer X` for each timer with these handlers, in
the order A, D, B, C, with `, ` between them.

**Tags.** The line begins with `the tags: TITL <title>`. If there is a
composer, `, COMM <composer>` follows. Then come `, CONV <converter>`,
`, <clock><rate>` and `, FLAG ~<letters>`, and for several subtunes
`, !#SN with N names`.

**Front.** If the file has a front, the line is `the front: B bytes,
which writes the period of the subtune into its reader at init`. If it
has a room, there is a row `the room` with `B bytes within the reach of
the ticks, into which init copies <names>`. The names are those of the
subtunes that are copied, as in their rows below, with `, ` between them.

**Subtunes.** Each subtune has a row with its name and `B bytes bound to
B2, its table in image I`. A blank name is `the tune` in a file with one
subtune, and otherwise `subtune N`, with N from 1. B is the size of the
tune file, and B2 that of the bound tune. Images are numbered from 1.
For a buffered core without deferred starts `, G X MFP cycles` follows,
where X is the G of the subtune (BINARIES.md 4.11). If subtunes share
the tables of sources, a row `the shared sources` with `B bytes` comes
after them.

**Images.** An image is a DTX reader. The heading is `the images: N
images of B bytes, DTX's reader once a set of tunes that share one`, and
each image has a row `image I` with `<shape>, N tunes`. The shape is:

- `DTXV at unit K`, with V = 3 to 7,
- `, C columns`, if C is not 30, for DTX3 to DTX6,
- `, period multiple Q`, for Q = 2 or 4 (BINARIES.md 1.4),
- `, values of W`, with W in bytes,
- and `, two rings a page`, for a reader with two rings in a page (4.9).

With a front (BINARIES.md 3.5) the row is without the columns and the
period multiple, because one reader reads tables that differ in both.

**Totals.** The last line is `the file: B bytes, the core C, the images
I, the tunes T, the workspace and the rest W`, all in bytes. The summary
is `ymxr-sndh: B bytes, N subtunes`.

**12.5 Warnings about buffered timers.** A buffered core without
deferred starts prepares a frame before it plays. It must therefore
predict what each timer will be doing by then, and now and then a
prediction can be wrong ([buffered play](buffered.md)). The tool looks
for such frames. A core with deferred starts reads the timers at play,
so its tunes are left out. For each subtune, with its final claims, it
compares the timers of the plain player (SPEC.md 4, 5.1) with the
predictions of the core that goes into the file. This is a model, and
not an emulation of the 68000.

- The first call of play is at 0, and the next ones follow at a distance
  of L MFP cycles. If a tick comes at the same time as a call, the call
  is first. L is L0 = 2,457,600 / the rate of the subtune, which is the
  frame length for a host that sets 0 (BINARIES.md 2.12). For programs
  see 13.1.
- The model plays 3,000 frames, or one pass and one loop if that is
  longer.
- For each timer that the tune has claimed, only the first access to its
  select in a frame counts, and only if it is a read, before play has
  written it. One case is left out: a recut that reads a select other
  than 0, if the model has not read the start of that source yet. The
  core has that recut in a list, which play checks again. The next
  access is then the first.
- There is a warning if the timer counts and the prediction is that it
  does not, or the other way. With the same L, the rig option `-ticked`,
  without `-hostc` or `-near`, reports the same reads (17.1).

`<tool>: warning: the buffered core's model of the ticks answers reads
of a select otherwise than the timer: <timers>`

`<timers>` is `Timer X in <frames>` for each such timer, in the order A,
D, B, C, with `; ` between them.

**12.6 Warnings about the load of the ticks.** If the ticks of a frame
need too much time, there is not enough left for the play call. The tool
looks for such frames for every core, with the model of the plain
timers, the frames and the L of 12.5. It adds up the cycles of all ticks
in a frame, as this core needs them for each handler, transformation and
sync length (performance.md). The frame has
`floor(L × 8,021,247 / 2,457,600)` cycles. If fewer than 6,656 remain,
there is a warning (requirements.md R4.5). P is the highest percentage
for the ticks, rounded. A row with a [sync](performance.md#a-sync-at-a-start)
can need more than 6,656 cycles.

`<tool>: warning: the ticks use up to P% of the cycles of an 8 MHz ST
and leave the play call less than 6656 cycles in <frames>`

From 1,206 Hz a frame has fewer than 6,656 cycles. The warning then has
the number of these cycles as N:

`<tool>: warning: a frame has N cycles on an 8 MHz ST, and a play call
can need 6656`

**What happens then?** The next row can be late. If the ticks fill
several frames one after another, play cannot finish. With two or more
timers the supervisor stack then overflows as well, except on a lean
core. A faster machine can play the file.

**Can a timer lose ticks without a warning?** Yes. Both warnings are
about the load only. At a lower load a fast timer can lose a tick beside
some features ([the longest wait of a
tick](performance.md#the-longest-wait-of-a-tick)).

**Both warnings** are one line for each subtune, on standard error,
between the report and the summary. The load comes before the timers. If
there are several subtunes, `tune N: ` comes before `the`. Frames are
counted from 0, as `frame F` or `frames F1, F2 and F3`. If there are
more than five, the first five are listed, with `and N more`. The file
and the exit code are the same as without the warning, and `-silent`
does not remove it.

**12.7 `-host`** writes a host player: a player without tunes, for a
program that loads tunes one after another (BINARIES.md 7.1). Name all
tunes that it must be able to play. It is linked for those, unless there
is `-carried`. The flags are those of the core and of the claims. Then
write each tune with `ymxr-bind -host`, with the same flags for the
claims. The warnings of 12.5 and 12.6 are not printed. For those, run
`ymxr-sndh` on the same tunes without `-host`.

The errors for a tune and for the core are those of 12.2, except those
about the number of tunes, the rates, the clock and the tags. These are
added, all with exit code 1:

| condition | line |
|---|---|
| zero tune files | `no tune files: a host player is linked for one tune at least` |
| tune N fails to read | `tune N: <message>` |
| tables of two variants or units | `a host player has one reader, of DTXV at unit K here, and tune N is DTXV at unit K: pack each tune with the same -dtx and -k` |
| forced `-pcrel` exceeds reach | `the room of the tunes ends B bytes past the core's first handler, and a tick that reads a row through the program counter reaches 32767` |

The report has the heading `a host player for N tunes`, with the core,
the area for the pages if there is one, the room, the reader and the
workspace. The summary is `ymxr-sndh: B bytes, for N tunes`.

With `-useFILE` the player can play tunes whose source tables are in the
resident bank FILE. Write those tunes with `ymxr-bind -host` and the same
`-useFILE`. The host passes the address of the bank to init. The errors
are those of 10.5.

**12.8 `-bank[N]`** writes a resident bank (BINARIES.md 7.7). It has the
source tables that N or more of the tunes named use, and the default of N
is 2. Name every tune of the game. The report has the title `a resident
bank of the source tables that N tunes or more use`, with the rows below.
The summary is `ymxr-sndh: B bytes, for T tunes`.

| Row | Value |
|---|---|
| `the bank` | `K tables, B bytes` |
| `left in the tunes` | `K tables, B bytes` |
| `without a bank` | `B bytes in the tunes` |

The exit code of each of these errors is 1:

| condition | line |
|---|---|
| fewer than two tunes | `a bank has the source tables that tunes share: name two tunes or more` |
| tune N cannot be read | `tune N: <message>` |
| no table is in N tunes or more | `every source table is in fewer than N of the tunes, so the bank has none` |

---

## 13. ymxr-prg

**13.1 Input and output.** The tool writes a program for TOS that plays
the tunes. Its input is an SNDH file, or tune and multi files. A single
file that begins with `YMXR` is a tune file, and one that begins with
`YMXM` a multi file. Any other single file is read as an SNDH file, for
which only the flags of the program are valid (3.2). For tune and multi
files the tool first makes an SNDH file, with the flags of `ymxr-sndh`,
and prints that report too (12.1).

The program is a *stub* with the SNDH file after it (BINARIES.md 4). The
tool writes into the stub the number of subtunes, the clock rate and the
FLAG letters, all from the tags, the offset of the core, and `-rROWS`,
which is 0 by default.

**Playback.** SPACE or ESC ends the program. In a set, LEFT, RIGHT or a
number selects a subtune. The two digits of a number must come within
half a second. After a subtune that plays once comes the next one, and
after the last the first.

**The floppy drives and the serial port.** Change a disk before the
program starts or after it ends, because TOS does not see a change while
the program plays (BINARIES.md 4.7). The serial port remains on, except
in a subtune that uses Timer D (BINARIES.md 4.14).

**Details.** The program shows the author, the composer, the writer, the
length and the note of the subtune that plays. If the texts of all
subtunes fit below the list, they are shown there. Otherwise DOWN shows
the first page and then each page after it, and UP goes back to the list
(BINARIES.md 4.13). `-noteTEXT` sets a note. The first one is for
subtune 1, the second for subtune 2, and so on, and an empty one leaves
a subtune without a note. A line feed in TEXT begins a new line. For
tune and multi files, `-cCOMPOSER` and `-wWRITER` set the composer and
the writer. In an SNDH file these are the tags COMM and CONV.

![Low resolution above has the list and a page of notes, medium below has both on one screen](program/screens.png)

**How long does the program play?** Until a key ends it, unless `-rROWS`
sets a limit, 1 to 4,294,967,295 (BINARIES.md 4.6 to 4.8). With 0 there
is no limit. What counts as a row?

- With one tune, each call of play, also after the end of the tune.
- With several, the rows of all subtunes together. A call after the end
  of a subtune does not count.

**The clock.** The program has a *frame timer*: Timer C, or Timer D if
`FLAG` has a `c`, which means that a tune claims Timer C. If the
subtunes have different rates, each plays with the timer setting for its
rate, from Timer D if that subtune claims Timer C (BINARIES.md 4.15).
The time between its rows is then the same as in a program with that
tune alone. Use at most one of the flags for the clock. For `-vbl` and
`-pal` every subtune must be 50 Hz.

| First matching case | Clock |
|---|---|
| `-tc` | Timer C, which must be free |
| A subtune with a rate other than 50 Hz | Frame timer |
| `-perf`, `-vbl` or the set claims both C and D | VBL only |
| `-pal` | Depends on the display |
| Set claims C | Depends on the display |
| `!V` tag | VBL only |
| Otherwise | Timer C |

Where the clock depends on the display, it is the VBL on a colour
display at 50 Hz, and otherwise the frame timer (BINARIES.md 4.3, 4.7).
A program that can only use the VBL prints
`This tune needs a 50 Hz colour display` on any other display, and ends
at a key. Two flags for the clock are an error,
`X and Y name two clocks`, with exit code 2. X and Y are the first two
of `-vbl`, `-tc` and `-pal`, in that order.

**Which ticks?** The program has lean ticks, as with `-lean` (12.1), in
two cases. A lean tick is [16 cycles shorter](performance.md#a-tick), or
20 on the ST.

- One of the tunes has a source on a pitch target (SPEC.md 3.7). Such a
  source has a tick for each row of its wave, so it has the most ticks.
  They are lean with several timers too. Beside a pitch source a tick of
  another timer waits no longer for them than for the normal ones, and
  the rig compares the two (`-waits`).
- One of the tunes uses a timer for its effects, and none uses two or
  more. Bits 0 to 3 of the effects byte are the timers of a tune
  (SPEC.md 3.3).

In every other program they are normal:

- For other tunes with several timers the ticks are lean only with
  `-lean`. A lean tick cannot be interrupted, so a tick of another timer
  waits until it has finished.
- For tunes without effects a lean core is 4 bytes larger, so the
  program has the other one.
- A buffered core does not have lean ticks (12.2).
- An SNDH file keeps its core. To make a program without lean ticks for
  such a tune, make that file first:
  `ymxr-sndh tune.ymxr | ymxr-prg > TUNE.PRG`.

The stub works with both kinds of ticks (BINARIES.md 4.14).

**`-perf`** shows on the screen how much time the player needs. A red
band is the time of play, and a yellow one the time that the ticks of
the frame are estimated to need, from the bar column of the tune
(BINARIES.md 4.12). In a tune without that column the yellow band has
height 0. The column has the cost of ticks that are not lean. With lean
ticks the band is 20 cycles too high for each tick, and 36 for a tick
that lowers the interrupt level without `-lean` ([The cycles of a tick on
the ST](performance.md#the-cycles-of-a-tick-on-the-st)).
`ymxs-to-prg -perf` writes the column and shows the bands. The program
needs a colour display at 50 Hz, and the default clock or `-vbl`.

**`-fill`** makes a program that prepares frames in advance. For tune
and multi files it includes `-buffered`. An SNDH file must already have
a buffered core. The prepared frames are in a ring, which is filled at
the start and then in the loop that waits for a key. S is the size of a
slot in the ring, that of the subtune with the largest one (BINARIES.md
2.12).

| Buffered core | Ring size |
|---|---|
| Default or `-fill` | 4 frames ahead, 5 slots of S bytes |
| `-fillN` | N bytes |
| `-fillNf` | N frames ahead, N + 1 slots of S bytes |

In the program, bit 3 of the flags is then set, and the size of the ring
is at offset 30. The BSS then also has the bytes of the ring and 2 more. With
`-perf` it also has floor(ring bytes / 32) + 1 bytes for the values of
the bar. The data have the G of each subtune (BINARIES.md 4.11). The MFP
cycles of a frame of the timer are at 34 (BINARIES.md 4.10), and if the
rates differ also in the clock of each subtune (BINARIES.md 4.15).

A flag X with a size that is not valid is an error, with exit code 2. For
`-fillNf` these messages have `frames` in place of `bytes`.

- If the size is not a number: `-fill reads a number of bytes: X`
- If it is below 1: `-fill reads a number of bytes, 1 or more: X`

If the ring for `-fillNf` would be above 32,766 bytes, the exit code
is 1. In the message, a [ring error](BINARIES.md#ring-errors), M is S
and K the largest number of frames ahead.

**Warnings.** For tune and multi files the tool has the warnings of 12.5
and 12.6. L is then the frame length of the program (BINARIES.md 4.11):

| Clock | L |
|---|---|
| VBL (bit 1) | 49,100.24 MFP cycles |
| Frame timer | Timer frame length at the rate of the subtune |
| Display selection (bit 2) | Check both lengths and include frames that qualify at either |

For 12.6 it is the same, and for bit 2 the shorter of the two. The
subtunes of an SNDH file are checked too, with the cores of this
version. If the core in the file is not the whole core, it is treated as
one that was linked for the set. Both checks are left out if a subtune
is not of a version in BINARIES.md 1.2.

**13.2 Errors**, with exit code 1. These are the errors of the link
(12.2), [of the stub and the SNDH file](BINARIES.md#program-errors), and
[of the ring](BINARIES.md#ring-errors). Their messages and their order
are in BINARIES.md 4.5 and 4.11. They include a `-rROWS` that is not 0
to 4,294,967,295, and a rate or a `FLAG` that does not fit the clock
(13.1). If there are more notes than subtunes, the message is
`K notes for N subtunes`. `-perf` is an error if a subtune is not 50 Hz,
and together with `-tc` or `-pal` (BINARIES.md 4.5).

**13.3 The report** begins with
`the SNDH file: B bytes, N subtunes at H Hz, FLAG <letters>`. If the
rates differ, it has `callbacks at H Hz` in place of `at H Hz`, the rate
for other hosts (BINARIES.md 3.4). Then comes the heading `the stub: B
bytes, patched`, with these rows:

| Row | Value |
|---|---|
| `the subtunes` | N |
| `the rows to play` | `0, until a key stops it` or ROWS |
| `it plays from` | Clock description below |
| `the timers` (different rates) | `C, D`: the frame timer of each subtune |
| `the rates` (different rates) | `R1, R2 Hz` |
| `the ticks` (different rates) | `T1, T2 a second`, with T as below |
| `the key loop` (bit 3) | `fills a ring of B bytes, N slots of M, K frames ahead, through the advance of the buffered core`. M is the largest slot size (13.1). |
| `the frame` (bit 3, one rate) | Frame length below |
| `the frames` (bit 3, different rates) | `L1, L2 MFP cycles`, with L as below |
| `G of the subtunes` (bit 3) | `G1, G2 MFP cycles`, in data order |
| `the screen` | `cleared before the banner` |
| `the details` | `B bytes of text, a note for K of N subtunes`. B includes the offsets. K counts the notes with text. |

In the row `it plays from`, the clock is `the frame timer of each
subtune` if the rates differ. If they are the same it is `Timer C, T
ticks a second and a row every K`, or the same with Timer D. T is the
field at 28, and K is T divided by the rate (BINARIES.md 4.10). The
flags of the program add to this text:

- With `-tc`, `, asked for` follows.
- If the clock depends on the display (bit 2), the text begins with `the
  VBL on a 50 Hz colour display, otherwise `.
- If the clock is only the VBL (bit 1), the text is
  `the VBL on a 50 Hz colour display alone, ` and the reason, the first
  of these that applies: `-perf`, `asked for`, `the file's clock tag` or
  `the set claims Timers C and D`.

In the row `the frame` the length is `L MFP cycles` for a timer, where L
is the field at 34, and `49,100.24 MFP cycles` for the VBL. For bit 2 it
is `49,100.24 MFP cycles from the VBL, L from Timer C`, or the same with
Timer D.

The last heading is `the program: B bytes`. The summary is
`ymxr-prg: B bytes, until a key stops it` or `ymxr-prg: B bytes, ROWS rows`.

---

## 14. The pipe

**14.1** The output of one command can be the input of the next. For
example, with [`hydrophobic.ymxs`](../README.md#getting-started) in the
current folder, this shows the first seven rows of the tune:

```bash
ymxs-to-ymxr < hydrophobic.ymxs | ymxr-trace -r7
```

Each row is a line in the [record](SPEC.md#73-a-frames-entry). In row 1,
effect 0 starts, on Timer A. In row 6, `e["0"].source` is 0, so Timer A
stops, and `w["8"]` is 12, so the frame sets the volume of voice A.

A YM dump can be converted directly, or through JSON. Both ways have the
same tune file as their result, if all three commands are from the same
YMXR package. A timer above 125,000 ticks a second is an error in the
second way only (5.1). In another package the [default for the loop can
differ](#ym-import). `ym-to-ymxr` has a separate source for each volume
of a sample (7.8), so the second way needs `-separate`.

```bash
ym-to-ymxr < tune.ym > direct.ymxr
ym-to-ymxs < tune.ym | ymxs-to-ymxr -separate > staged.ymxr
```

**14.2** After an error, a tool leaves standard output empty. The next
tool then prints an error about its input, such as `not a YMXR file` or
`this is not JSON: EOF`, so look at the first message. The exit code of
the whole pipe depends on the shell.

**14.3** For a set of dumps, `bin/ymxr-set` makes these calls, and
writes a program on standard output (16.6).

---

## 15. The player

**15.1** Assemble `68k/YMXR.S` with `rmac -m68000 -fr -i68k`. The player
begins with three `bra.w` instructions, one for each call. Call them in
supervisor mode. For the registers that they read, the pages of the
lookup and who has which timer, see [host
calls](BINARIES.md#5-driving-play-the-hosts-side).

| Offset | Call | Result |
|---|---|---|
| 0 | `YMXR_init` | `d0` = 0 on success, -1 on failure (BINARIES.md 1.5) |
| 4 | `YMXR_play` | `d0` = 0 or -1 after the last nonrepeating row. On -1 leave chip and MFP unchanged. |
| 8 | `YMXR_stop` | Release or restore timers and silence the chip (15.4) |

**15.2** All calls change `d0` to `d5` and `a0` to `a5`, and keep `d6`,
`d7` and `a6`. Call play at interrupt level 5 or lower (BINARIES.md
5.2). Init reads row 0, and claims the first timers at level 7. Play
writes the row that was read before, and then reads the next one. For
buffered play see BINARIES.md 2.12.

**15.3 The workspace** must be on a long. Its size is `YMXR_FIXED`,
which depends on the build (BINARIES.md 2.2), plus the size of the state
block, at offset 12 of the bound tune.

**15.4** Stop releases the implicit timers, restores the explicit ones
that the tune still has, and silences the YM2149, in the order of
BINARIES.md 5.3. With `YMXR_AEOI=1` it also restores the vector register
of the MFP.

**15.5** The host must save the settings of the implicit timers before
init and restore them after stop (BINARIES.md 5.2). In an SNDH file the
core does this for the host.

---

## 16. The scripts

**16.1 `ym/play.sh [options] tune [more ...] [out.wav]`** plays dumps
and tune files in Hatari, with sound. Every further name that ends in
`.ym` or `.ymxr`, in upper or lower case, is another subtune. Any other
name is a file to record to. `ym/avi.py` then writes the sound to it as
WAV, and the last frame of the screen to a PNG with the same name.

Several inputs become a set, through `ymxr-multi`, in which each subtune
has the name of its file. In DTX7 and without `-kK` the dumps of a set
are converted at unit 1, as a single dump is. The converter writes them
as DTX3, and `ymxr-multi` packs them again. The keys are those of 13.1.
The files are made in a temporary directory, which is reported on
standard error: `ym/play.sh: TUNE.SND and TUNE.PRG are under <dir>`. A
set does not have a `TUNE.SND` if a subtune is not at 50 Hz and one uses
Timer C (BINARIES.md 3.3). Its program is made from the tune files, with
lean ticks as in 13.1.

| Options | Destination |
|---|---|
| `-kK`, `-mN`, `-rRR`, `-r`, `-periodQ`, `-copies[S]`, `-dtxV`, `-capT`, `-dD`, `-extraN` | `ym-to-ymxr` for dumps only. For sets pass `-mN`, `-copies[S]`, `-dtxV`, `-capT`, `-dD` and `-extraN` only to `ymxr-multi`. |
| `-pairs` | `ym-to-ymxr` for one dump. In DTX7 it is the default there. For sets it is an error. |
| `-tTITLE`, `-cCOMPOSER`, `-raster`, `-lean`, `-vbl`, `-tc`, `-carried` | `ymxr-sndh`, and `ymxr-prg` for a set without an SNDH file. Default title is the first file stem, and `C` for the stem `c`, because `-tc` is a flag. |
| `-vN` | Stop after N frames. Parse `-vbl` first. |
| `-silent` | Every tool |
| `-h` | Print script header and exit 0. Missing input prints it and exits 2. |

These errors have exit code 2.

| Condition | Message |
|---|---|
| Packing flags with a tune file | `ym/play.sh: <name> is a tune file, and -k, -m and -r pack one` |
| Two recording names | `ym/play.sh: <a> and <b> both name a file to record to` |
| Both `-vbl` and `-tc` | `ym/play.sh: -vbl and -tc name two clocks` |
| Unknown flag | `ym/play.sh does not read <option>` |

**16.2 `ym/play-ymxs.sh [options] [tune.ymxs] [out.wav]`** plays a
structure, from a `.ymxs` or `.json` file, in upper or lower case, or
from standard input. It runs `ymxs-to-prg`, and then Hatari as in 16.1.
Two errors have exit code 2: a second input,
`<a> and <b> both name a structure; a multi's tunes are its subtunes`,
and a second name for a recording,
`<a> and <b> both name a file to record to`.

The script itself reads `-rROWS`, `-vN`, `-silent` and `-h`. It passes
these flags on to `ymxs-to-prg`: `-kK`, `-mN`, `-periodQ`, `-copies[S]`,
`-dtxV`, `-capT`, `-dD`, `-extraN`, `-pairs`, `-tTITLE`, `-cCOMPOSER`,
`-perf`, `-raster`, `-lean`, `-pcrel`, `-abs`, `-vbl`, `-tc` and
`-carried`.
`-vbl` is not read as a `-vN`.

**16.3 `ym/hatari.sh WORK [VBLS] [out.wav]`** runs `WORK/TUNE.PRG` in
Hatari. Both play scripts call it. Hatari has these options:

```sh
--tos $TOS --machine st --cpuclock 8 --cpu-exact on --compatible on
--memsize 4 --sound 44100 --ym-mixing model --fast-boot on
--fastfdc on --disk-a "" --disk-b "" --confirm-quit off
--alert-level fatal --log-level fatal
```

With `--fast-boot on` TOS 2.06 skips its test of the memory, which lasts
more than a minute.

With VBLS there is also `--run-vbls VBLS`. To record, the script adds
`--fast-forward on --avirecord --avi-vcodec png --png-level 1 --avi-file
WORK/run.avi`, and then writes the WAV as in 16.1.

These errors have exit code 2. `ym/cost.sh` has the first three, with
its name in the message. If Hatari reports an error, the script ends
with the exit code of Hatari.

| Condition | Message |
|---|---|
| Hatari is missing | `ym/hatari.sh: no <HATARI> on the path` |
| The TOS image is missing | `ym/hatari.sh: no TOS image at <TOS>` |
| VBLS is not a number | `ym/hatari.sh: <VBLS> is not a number of frames` |
| The program is missing | `ym/hatari.sh: no TUNE.PRG in <WORK>` |
| Hatari does not record, because it was built without libpng | `ym/hatari.sh: Hatari did not record the run. A recording needs a Hatari with libpng` |

**16.4 `ym/cost.sh [-lean] [-silent] tune.ymxr [more ...]`** measures
the cost of play for each tune (performance.md). It makes an SNDH file
with `-carried -raster`, so with the whole core, and with `-lean` if you
pass it, and a program from that with `ymxr-prg -perf`. Hatari runs it
for `VBLS` frames, 1,500 by default, with fast boot and fast access to
the drives on and both drives off. It traces the writes of the
background colour, from which `ym/cost.py` computes the cost. The
message for an unknown option is `ym/cost.sh does not read <option>`,
with exit code 2. Without a tune the script prints its header and exits
with code 2. For a tune with the name `c.ymxr` the title in the program
is `C` (16.1).

**16.5 `Binaries DIR... [-aRMAC] [-sSOURCES]`** is the class
`org.ymxr.Binaries`. It assembles the cores, the stub, the clock, the
two fronts of a host player and the front of a set, with
`rmac -m68000 -fr -i68k <defines> -o`, and writes them to each DIR.
`-aRMAC` is another assembler than the `rmac` on the path, and
`-sSOURCES` another directory than `68k`. Each binary has a line
`%-38s %5d bytes`. The Maven build runs it for
`target/classes/org/ymxr/68k` and `go/binaries/data`.

For an unknown flag, or without a directory, it prints how to call it
and exits with code 2. If a source cannot be assembled, the exit code is
1 and the message `binaries: no <file> assembled from <source> with an
assembler at <rmac>: <message>. The build needs rmac, and -Drmac=PATH
names another.` If the table of its pieces cannot be made, the message
is `binaries: no table cut from <file>: <message>`.

**16.6 `bin/ymxr-set [options] tune.ym [more.ym ...]`** makes one TOS
program of several dumps, with the commands of 14.1, and writes it to
standard output. The subtunes are in the order of the dumps, with the
names that these have (11.1).

The script uses the Go tools. It builds them into `target/go` when it
runs for the first time (19.3), and again when a Go source, a module
file or a binary is newer. The output of the build goes to standard
error. Since `-rRR` is the repeat row of a dump, the length of the
program is `-rowsN` here.

| option | reaches |
|---|---|
| `-kK`, `-periodQ`, `-rRR`, `-r` | `ym-to-ymxr` with `-dtx3` (4, 5). In DTX7 and without `-kK` it gets `-k1` |
| `-mN` | `ymxr-multi` (4.2, 11.1) |
| `-copies[S]`, `-dtxV`, `-capT`, `-dD`, `-extraN` | `ymxr-multi`, which packs each table again through the set's ring (4.3, 4.7, 4.9) |
| `-nNAME`, the i-th naming the i-th dump | `ymxr-multi` (11.1) |
| `-tTITLE`, `-cCOMPOSER`, `-wWRITER`, `-raster`, `-lean`, `-pcrel`, `-abs`, `-vbl`, `-tc`, `-carried` | `ymxr-sndh` (12) |
| `-rowsN`, the rows the program plays | `ymxr-prg` as `-rN` (13.1) |
| `-silent` | every tool (3.3) |

`-h`, `-help` and `--help` print the text at the top of the script, with
exit code 0. If a tool fails, the script exits with the code of that
tool, and standard output is empty.

| Condition | Exit | Standard error |
|---|---|---|
| No dumps | 2 | Script header |
| Unknown flag | 2 | `bin/ymxr-set does not read <option>` |
| `-vbl` and `-tc` | 2 | `<script>: -vbl and -tc name two clocks` |
| 100 or more dumps | 1 | `bin/ymxr-set: N dumps, and an SNDH file has 99 subtunes at most` |
| Go missing at build time | 2 | `bin/ymxr-set: the Go tools need go on the path` |

---

## 17. The rigs

**17.1 `68k/test/emu/test_ymxr.py [mode] [tune ...]`** tests the player,
by running it on an emulated 68000 (Unicorn). The tunes are dumps (5.1)
and `.ymxs` files (7), which it converts, or `.ymxr` files, and it binds
them with `ymxr-bind`.
It compares what the player does with a model that plays the table by
SPEC.md 4 and 5. After a failure it reports the tune and goes on with
the next. A format that the player does not support is reported
separately from an error in playback.

- **Frame.** The writes to the chip must be the same, in the same order.
  So must the settings of the timers, the places of the handlers, and
  the sync at a start, after each effect (SPEC.md 4.3 step 7). For a
  tune that plays once, one more call must return -1 without a change to
  a register.
- **Ticks** come at the times of the model. Every write is checked, and
  before the tick also the length in each sync handler (SPEC.md 5.1). A
  tick before the first start must write `$80` to R0 and stop the timer
  (SPEC.md 5.2.1).
- **Within a frame.** If a row changes what a tick writes, the rig runs
  a tick before the step of its effect or after the last step, once for
  each such point of the player. It reports how many such points it has
  tested (SPEC.md 4.2.1).
- **The hardware of the host.** A write to a port of the YM2149 or to an
  interrupt of the host is an error in every run, and so is a read of
  the floppy controller, the serial port or an ACIA (BINARIES.md 2.13).
- **Made cases.** Some cases do not occur in dumps, so the rig makes
  tunes for them: a first start with `placeReset` at 0 (SPEC.md 4.1 step
  4), and twenty tunes with deferred starts (SPEC.md 4.8, sizes in
  performance.md).
- **The tick of a deferred start.** The rig also makes rows that set a
  register or use a timer while a deferred start waits. It plays them on
  both players, with the tick of the switch at every instruction of the
  play call where its place in the call can change a write.

The rig also reads the figures in performance.md and history/plan.md.
Cycles must be within 5% of them. Sizes, and the numbers of frames,
ticks and pages, must be the same.

| Rig option | Value | Meaning |
|---|---|---|
| `-generated` | 20 | Number of tunes, by default |
| `-seed` | 0 | First seed, by default |
| `-onlyswitches` | 24 | Frames after each switch |

| Option | Coverage |
|---|---|
| Default | Named dumps or eleven `ym/test` fixtures |
| `-corpus[N]` | Without named tunes, sort F files directly in `YM_CORPUS` by name (`.ym` case insensitive). From 0 sample up to N (default 40) at stride max(1, floor(F/N)). |
| `-generated[N]` | [Generate N tunes](#generated-tunes) instead of fixtures. Skip preliminary checks. |
| `-seedS` | Tune I uses seed S + I from I = 0. |
| `-framesN` | Limit each tune to N frames. |
| `-passes` | Play a tune that repeats until its refills meet the same rows at the same place in the ring again, for R + lcm(R - RR, P, N) frames, and at least 262,200 if the loop is shorter than the ring. With `-cycles` that is the longest call of all passes. A long dump needs over an hour. |
| `-onlyNAMES` | [Select checks](#selecting-checks) for one build. |
| `-cycles` | [Compare cycles](#cycle-counts). |
| `-heads` | Give the player the constants for the [shorter effect heads](LINKER.md#pieces), as a link does for the tune. |
| `-loops` | Build with a handler for each row of the [short loops](LINKER.md#short-loops) on every effect (`YMXR_LOOPS=1`) versus model. |
| `-refill` | Also count parsed operations and refill costs inside and outside ST4 (performance.md, beyond play-call table). Compare all eleven fixtures together, separating tunes shorter than their image period. Check others individually. Needs a DTX3 table. |
| `-hatari` | [VBL writes versus model](#hatari-trace-checks) |
| `-stub` | [Timer C versus VBL at 50 Hz, timer at 60 Hz](#program-clocks) |
| `-ring` | [Buffered versus plain Hatari traces](#ring-traces) |
| `-advance` | [Buffered 68000 playback](#buffered-playback) without ticks |
| `-ticked` | Add ticks and compare predictions with actual timers. |
| `-timed[N]` | As `-ticked`, with each tick at the CPU cycle at which it comes. A write in another order must be one that SPEC.md 4.2.1 allows ([tick order](buffered.md#tests)). Print N of them for each tune. A play call with 1,000 ticks does not end, and is an error. |
| `-masked` | Compare the longest time at interrupt level 6 or 7 in each frame of buffered and plain play with a limit. With `-defer` a tune whose play calls come late also runs. Check that a tick cannot come between a new count and a new select of a running timer (SPEC.md 1.9.4). |
| `-waits` | With `-map -defer`, measure how long a tick waits beside each feature, on the plain and the buffered player, and compare with [performance.md](performance.md#the-longest-wait-of-a-tick). Beside a pitch source, compare the player with lean ticks too. |
| `-jN` | Run N checks and tunes at the same time, each in a process, with the output of a run in one process. `-generated`, `-near`, `-ring`, `-clock`, `-mixed-clock`, `-cost` and `-xpatch` always run in one process. |
| `-kdefer` | With `-advance`, `-ticked` and `-split`, select deferred starts for each effect as the linker does (LINKER.md). |
| `-split` | Advance, buffered and plain play on 12 tunes of the kit for 100 frames each, on named files for up to 3,000 frames, or with `-corpus` on the `-advance` inputs. Ticks only run in a tune with deferred starts, and their cycles are not counted. Report means, peaks and combined overhead. Enforce [limits](performance.md#a-buffered-core), which are for the kit and are too low for some of the generated tunes, per published build (`plain` without switches; a converted tune adds the flags in `YMXR_FLAGS`, and a tune file adds `-dtxV` if its table is not DTX3). With `-near` include peak and mean play on frames starting with a test. With `-framesN` it does not compare the tables. |
| `-mixed-clock` | 50/60 Hz at 300 callbacks/s through SNDH entries, and as a Hatari program. Check rates, switches and row limit. Then check the time between rows in a Hatari program at 124, 50, 88 and 60 Hz, with two subtunes on Timer D. |
| `-clock` | [Timer C profile](#program-clocks) |
| `-blocks` | [Linked buffered player versus whole core](#linked-players) at init, stop, switch and restore |
| `-sfx` | [Voice A in the next buffered frame](#sound-effects) |
| `-cost` | [Raster monitor](#raster-monitor-measurements) |
| `-xpatch` | Build `68k/test/st` with `build.py`. Two cycle-exact Hatari runs (8 MHz ST, `TOS` image) create then append `XPATCH.TXT` in one directory. Compare console and file, then cases, levels, N, O, X and example lines with `68k/test/st/README.md`. |
| `-perf` | Raster build versus model |
| `-cb` | Build with callbacks (`YMXR_CALLBACKS=1`) versus model |
| `-lean` | `YMXR_NEST=0`, `YMXR_AEOI=1` versus model |
| `-defer` | Force `YMXR_DEFER=1`. Default retries after init -1 for effects bit 4. |
| `-map` | Force `YMXR_MAP=1`. Default retries after init -1 for effects bit 5. |
| `-lazy`, `-restore[G]` | [Compare claims](#claim-checks) added by `ymxr-bind` (4.8) with model. |
| `-kit` | Named tunes or kit versus `ymxr-trace` header and frames. Skip `wrong-version.ymxr` playback. Require nonzero trace exit, empty output and `ymxr-bind` rejection. |
| `-linked` | [Embedded SNDH player](#linked-players) versus model (LINKER.md) |

The number after `-corpus`, `-generated` and `-seed` can be attached or
a separate argument. An unknown flag is an error before the first check,
with exit code 2.

### Generated tunes

`-generated[N]` makes N tunes at random and tests the player with them.
It can be used with `-linked`, `-seedS` and `-framesN`, but not with
named tunes, `-corpus`, `-kit`, `-only` or a mode of the buffered
player.

**Inputs.** All choices come from the `random()` of Python with seed T,
so the same seed makes the same tunes. The generator makes YMXS tunes
and sets, and converts them with `ymxs-to-ymxr`. The only warnings they
may get (7.2) are about a period that is set in silence, which the
player writes as any other, and about a sync that is left to an effect,
which the player leaves out. Then the generator changes rows and the
layout of sources in the result. A subtune repeats or plays once. The
tunes have:

- One number of columns for each timer, and different registers for
  each. At the repeat row every timer is started or stopped.
- Sources of all shapes, with immediate and deferred starts, on timers
  that run and that are idle. Some rows set only a target. Some starts
  set only the source, without a reset, at the rate that the timer has.
- Changes of the rate, stops, and changes of the mapping, also to the
  identity. Cuts and recuts are made in a separate step, so that a tune
  without cuts stays the same for a seed. Some recuts are to cut 0
  (SPEC.md 1.11.1).
- In half of the subtunes, rows that sync a voice, with lengths from 1 to
  16. They come more often after a row that only sets a target, and in
  the second of two rows that defer a start on one timer (SPEC.md
  4.4.1).
- With `-loops` and `-linked`, also [short
  loops](LINKER.md#short-loops). The rest of a tune is the same as
  without these flags.

**Checks.** A subtune plays one pass and one loop, or `-framesN` frames
if that is fewer. The frames are compared with the record, and the ticks
with the model, also those within a frame. The report has the number of
both for each subtune. With `-linked` each set is linked as one, and its
core and the blocks that were left out are printed before the subtunes.

**Results.** At the end the rig prints how often each operation was in a
row that was played, how many tunes repeat or play once, and how many
sets there were. It prints how many of the shapes, the effects and the
targets were started. For each linked core it prints the number of
tunes, and the blocks that all of them left out. The last lines are the
number of tunes and subtunes that passed, the seed and the version of
Python.

**Failures.** The report has the number of the tune in the run, its seed
T, the version of Python, and a directory `ymxr-generated-T-` with the
structure, the tune file, the changes and the layouts of each subtune.
The directory is in `YMXR_GENERATED`, or in the temporary directory of
the system. To run that tune again, use `-generated1 -seedT`.

### Selecting checks

`-onlyNAMES` runs only some of the checks. NAMES is a list with commas,
and an unknown name is an error. The rig builds the player once and runs
the checks in the order below. With `tunes` in the list it plays the
tunes after them.

`cores`, `sets`, `switches`, `serial`, `unplaced`, `keptcount`,
`ramps`, `deferred`, `cutting`, `copying`, `mapped`, `syncing`,
`fallbacks`, `rejected`, `deferred_sizes`, `mapped_sizes`,
`absolute_sizes`, `halves`, `loops`, `voices`, `tones`, `pitches`,
`widekept`, `envelope`, `wholebyte`, `outofreach`, `heads`, `sizes`,
`claims`, `program`, `tunes`.

`switches`, `serial`, `loops`, `sizes`, `claims` and `program` run only
if NAMES has them, and `pitches` also with `-map`.

- `cores` reads the places that init writes in the SNDH core, for each
  subtune, with and without callbacks. It also interrupts a tick after it
  has lowered the interrupt level, and calls play and init there. The
  tick must then still write its end of interrupt, and return.
- `ramps` plays twelve tunes whose ticks restart the envelope, on the linked
  players with and without the ring, with each tick at its cycle. The
  time between two restarts must be a period of the timer, to half of one
  of the 32 steps of a ramp, also where a row starts or stops the timer
  (SPEC.md 4.3 step 8).
- `syncing` plays four tunes in which a row syncs a voice beside a timer
  that runs, after a row that has set another target (SPEC.md 4.4.1).
- `rejected` calls init with a tune that needs pages and has no area for
  them, and with a ring that is too small. Init must return -1 and leave
  the chip, the MFP and the vectors as they are.
- `heads` plays four tunes on every head that init can write for an
  effect ([LINKER.md](LINKER.md#pieces)), on each of the four timers. The
  branch at each head after init must be the one of the head that the
  constants select.
- `loops` plays squares and [short loops](LINKER.md#short-loops) of 3 to
  16 rows over each other and over other sources, with and without
  transformations, on all four timers. It also interrupts a start between
  two rows. A complete core must play the same tunes without these
  handlers. Without other flags the check also counts the starts and the
  remaps on Timer A, and compares them with
  [performance.md](performance.md#short-loops). With `-linked`, each
  effect must have the handlers for its longest short loop. In two more
  tunes, one effect has these handlers and another one does not.
- `tones` plays tunes in which a tick changes the coarse half of a tone
  period (SPEC.md 5.1.3). A period between two writes of a tick that is
  below both the old and the new one is an error.
- `pitches` plays nine written tunes with pitch sources and eighteen
  random ones, nine of version 17 and nine of version 18. It compares each
  frame and each tick with the model, and each frame with the record of
  `ymxr-trace`. It also plays one tune with the workspace at five more
  addresses, and three with their handlers at the ends of 64 KB
  (BINARIES.md 1.6). For two tunes with fifteen long sources, one of them
  with cuts, init must not write after the workspace. In the written tunes
  a tick comes inside a play call: before each instruction with
  `-onlypitches`, and before one of 24 without it. In five cores with
  deferred starts, the instructions that init writes for a tune before
  version 18 must be those of the core. The tunes with deferred starts are
  also played too fast, with 0 to 7 ticks between two play calls. Each
  start must be done after the last call, and play must not write outside
  its memory.
- `sizes` compares the calls and ticks of the tunes in `ym/test` on the
  default player and on the [patched
  ones](sizes.md#one-copy-of-steps-3-to-5).
- `switches` puts the kit tunes of 50 Hz in one SNDH file, and switches
  from each to each one, also to itself, as in BINARIES.md 4.7. It does
  so after frames 1 and 13 of a subtune, and when a deferred start
  becomes pending. The frames after a switch are compared with those of
  the tune alone, with ticks.
- `serial` calls init, play and exit of the SNDH core with each speed
  that TOS has for the serial port, while the data registers of Timers C
  and D count down. After exit, and after each restore of an explicit
  timer, both must have the count of the host again (BINARIES.md 2.8).
  The check compares the cycles of the reads with
  [performance.md](performance.md#the-count-of-timer-d-at-init).
- `claims` binds seven kit tunes with `-lazy -restore2`, with and
  without the lookup, and with the other flags the same. It compares the
  cycles of the end of a call, of claims and restores, of the times at
  level 7 and of the masks, with performance.md.
- `program` runs complete programs of `ymxs-to-prg` with several
  subtunes, with a model of TOS, the VBL, the four timers and the keys.
  It checks `-rROWS` across switches between 50 and 60 Hz, and names
  that begin like a tag. In a set with four rates, each subtune must
  have an equal time between its rows, from the timer that its effects
  leave free. It checks the time for the second digit, at 50, 60
  and 200 Hz and across the end of a tune, and a key that is still down
  at the start and is released during play or at the end. Each screen of
  the details (BINARIES.md 4.13) is compared with a model of its text,
  for sets of 1 to 99 subtunes in the three resolutions. At the end of
  each interrupt, all data and address registers must have the values
  from before it. The check also compares the ticks of each program with
  the rule of 13.1, and at its end the vectors and the registers of the
  MFP with those from before it. In each subtune the interrupts and the
  clock of the serial port must be as BINARIES.md 4.14 has them.

### Cycle counts

`-cycles` counts the cycles of the player, with the counter in
`DTX_REPO/68k/test/emu`, and compares them with performance.md. That is
done for the whole default tunes. With `-frames` or `-passes`, or with
`YMXR_FLAGS` other than `-periodQ`, `-dtx3`, `-dtx7` and `-dtx7 -k2`, it
only reports them.

| Case | Comparison |
|---|---|
| Each frame | Play, DTX advance, ticks, effect and register steps. Dense baseline writes fourteen columns and tests before empty effect groups. |
| Eleven fixtures | Column costs, savings, writes and both test costs against YMX comparison |
| `envelope`, `envelope-counted`, `counted` | Marked and counted ticks, handler and player sizes against two-column figures for assembled build (`-cycles -abs` uses absolute tables) |
| history/plan.md | Match register instructions to rig cycles on every fixture row. Check unset groups, three gates and sample tick components over 40,000 rows per tune. |
| `-cycles -map` | Fixture remaps and mapped ticks by build (default, `-lean`, `-abs`) |
| Default build | Reads, starts and remaps via pages, copies or switches. Include out-of-reach frame copies. Without lookup start a source copy at current row immediately and deferred. |
| Default build | Ticks, starts, changes, place resets and init of pitch sources by rows and levels, and the cycles of their columns in a row that leaves them unset |
| Default build | Starts, changes and recuts of pitch sources on an effect with a cut, their deferred starts, and the ticks that perform these |
| Default build | Peaks, periods and units against remap and 34-column sections. Without deferral check cut ticks, starts, recuts and peaks. |
| `-kit -cycles`, no tune | Sync ticks and starts by source, length and timer. Count select-site `bsr.w` through return. Separate voice row read and check every remaining select. |
| `-kit -cycles`, no tune | The tick that makes a deferred start, and the cycles that the core with deferred starts adds to a frame |
| `-kit -cycles`, no tune | The play calls of `68k/test/row-cycles.txt` without their advance ([the cycles of a row](#the-cycles-of-a-row)) |

### The cycles of a row

For `-extraN` (4.9) the converters and `ymxr-multi` calculate the cycles
of a play call without its advance. To those of a row that leaves every
column unset they add a number for each register, start, change and stop
in the row. These numbers are from the counts of the rig, for the player
without `-buffered`. In these cases the number is an average:

- a sync, a deferred start or a cut
- a start in a tune with a sync, and one of a counted source, of a
  source with several columns or of copy from frame
- a start of a pitch source, and a change of its note, its detune or its
  cut. The numbers are higher on an effect that has a cut or a deferred
  start on such a source.

`68k/test/row-cycles.txt` has the rig's counts for 52 rows of the
conformance tunes. The rig compares them with the player, and the tests
of both trees compare the differences between these rows with the
calculated ones. They allow a difference of 100 cycles and a twentieth
of the cycles.

### Program clocks

**`-stub`** compares the clocks of a program in Hatari. The tune must
leave Timer C free. At 50 Hz it makes two programs of 600 rows, one with
Timer C and one with `-vbl`.
The writes of the frames must be the same, in the same order. Ticks are
counted separately. At 60 Hz the clock must have 240 ticks a second, one
in 4.167 ms (BINARIES.md 4.10), and not the 200 of the system clock, one
in 5 ms. The rig sees this from the writes that clear the in-service bit
of the MFP.

**`-clock`** measures the cost of the clock, with the profiler of
Hatari, on `Circus Attractions 2` for 1,000 VBLs at each rate. There is
a call of play at every third tick at 50 Hz, and at every fourth at 60
Hz. The cost of a tick, and of the code around a call, must be that in
performance.md, to within one cycle. The cost of a tick without a call
follows from the two runs, and must be that in performance.md to within
two cycles. The cost of the VBL handler with its entry must be right to
within one cycle.

### Ring traces

`-ring` compares buffered with plain play in Hatari. It makes three
programs with `ymxr-prg -vbl`, of 500 rows at 50 Hz, and traces the
writes to the chip and the MFP over 900 VBLs. The unbuffered program is
made from an SNDH file, so its ticks are not lean (13.1), like those of
the buffered ones.

| Build | Ring |
|---|---|
| Linked, unbuffered | None |
| Buffered, `-fill` | Key loop fills 4 frames ahead. Header uses PAL VBL length and subtune G. |
| Buffered, `-fill1f` | One frame ahead in two slots of the largest subtune S (13.1). |

The writes of the ticks are counted separately. These are the ones made
from `ymxr_handlers` to the code of a start or the end of the core. In
buffered play a start is written earlier, so a tick can read another
row.

The plain player masks the timer of a start while it writes the
operands, and the buffered player does not. The rig leaves out the
writes of these masks.

In the other writes, the one to ISRB marks a call of play. Before the
first mark, the registers, the values, the order and the frames must be
the same. After it they must be the same for each call, and so must the
frames in which the calls come. Two differences at the start are
reported, but are not errors:

- If the start goes across a VBL, all buffered calls can be one frame
  later.
- If the ring is empty at a call, there is a mark without writes. The
  rig leaves out that call, compares the later ones with one frame of
  difference, and leaves out the last plain frame and the buffered stop.
  After two frames have played, an empty ring is an error.

The default tunes are `chambers`, `claims`, `counted`, `envelope`,
`envelope-counted`, `preempt`, `plays-once`, `Turrican - world 4-3` and
`Synergy Credits`. `-abs`, `-cb` and `-perf` select the core. Deferred
starts and the lookup are in it if the tune needs them.

### Buffered playback

**`-advance`** compares the buffered player with the plain one, without
ticks. The tunes are those you name, or the kit, the fixtures,
`ym/square-sync`, the tunes of the checks `syncing` and `tones` and, if
it is there, `ym/rhyme`. `-abs`, `-defer` and `-map` select the build.
`-map` adds the tunes that the rig makes for the lookup, and ten tunes of
the check `pitches`. `-corpus` adds a sample of the corpus. A tune for
which the plain init returns -1 is skipped.

1. Advance until 4 frames are ahead. The next advance must return 0.
   Then each play call must return the same as the plain one, and make
   the same writes to the chip and the MFP.
2. Empty the ring. If busy is set, a play call must not change the chip,
   the MFP or the read index. If it is clear, play must prepare one
   frame and play it.
3. Play to the end of the tune, with two advances in every other frame.
   In each fourth frame an interrupt comes in the second advance, after
   1 to 2,000 instructions. It plays the frames in the ring, and then
   calls play once more on the empty ring. Then play the tune again
   without the header of a ring. Init then uses the two slots in the
   workspace, and each play call advances.

For both rings the number of slots must be the one that follows from the
size of the ring, and S for the G used (BINARIES.md 2.12). Every frame
must fit in its slot. Advance must not read or write the chip, the MFP
or the vectors of the timers.

With `-defer` the installers of both players run before the frame in
which the model switches, called through vectors that are not in use.
Both must have the same result, and stop the same timers.

**`-ticked`** adds the ticks. It plays each tune twice: with one advance
in each frame, and with two in every other frame. The writes of each
call and each tick must be those of the plain player. The rig also
changes the value of a register in the next slot, and checks that play
writes that value to the chip.

In a tune with deferred starts play reads the timers, and only the
writes are compared. Every second call then comes 1 ms late in the second
of the two runs.

After each change of a timer that the core follows, the rig compares the
prediction with the timer: the next tick, the period, the main counter,
the later ticks, and when the timer halts. If play reads a select for
which the two differ, that is a failure, and both halt times are
reported. With the same L these are the reads for which the tools have a
warning (12.5). Both leave out the recut that 12.5 describes.

| Option | Play timing |
|---|---|
| `-hostc` | Use the program stub's timer calls with L set to 0 in the header. |
| `-hostcl` | Use the same calls with L set to the timer frame length. |
| `-hostc200` | As `-hostc`, with Timer C at 200 Hz for every rate. |
| `-hostcl200` | As `-hostc200`, with L set to L0. |
| `-lengthL` | Space calls L apart. |
| `-near` | Test events at frame start with G set to 2,048 MFP cycles unless overridden. |

For `-nearj` and `-neara` see [near events](buffered.md#tests). With
`-neara` the tick is pending at level 6. The number of sources that play
ended must be that of the rig. `-near` runs without `-defer`.

### Claim checks

These are checked for files from version 16 on, with each of the fills
(4.8) and without one. Init must claim the implicit timers, and those
that the list has for init. The entries of a row are applied at the end of
the call. Until a listed timer is claimed, and between a restore and the
next claim, its vector must be that of the host. The next claim installs
the handler again. After stop, the vectors and the control, enable and
mask registers must be as they were before init.

### Linked players

`-linked` tests the linker (LINKER.md). The rig links the core itself
too, and compares it with the one that the tool wrote. Only longs that
the tool patches can differ. Then it compares the player in the SNDH
file with one that was assembled for the tune. Tunes with deferred
starts, mappings and cuts come first. `-corpus` and `-generated` can be
tested in the same way.

With `-advance`, `-ticked`, `-timed`, `-masked` or `-split`, `-linked`
plays each tune on the buffered player `ymxr-sndh -buffered` links for
it. The unbuffered player is the assembled one.

**`-blocks`** compares the linked buffered player with the whole core.
For each tune of `-advance` it makes a file of two subtunes, of which
the second is a kit tune without a deferred start, and plays it with
ticks:

1. Play subtune 1 until a start is pending, at most 60 frames, and stop.
2. Play 24 frames of subtune 2 and stop.
3. Play the first 24 frames of subtune 1 again and stop.

The writes to the chip and the MFP must be the same for each call and
each tick. If a linked player has a reference into a block that was left
out, it is to the next byte that was kept. The run therefore fails if an
instruction reads or writes a byte of such a block on the whole core,
and in the linked player a byte that it does not use on the whole core.
With `-lazy -restore2` the restores of a claim list are tested too.

### Sound effects

`-sfx` tests [the example that plays sound effects on voice
A](../68k/examples/sfx.S). It compares two buffered players, one of them
with the example, without ticks. The tunes are those of `-advance`, or
the files you name, and one that sets R7 only after the first effect.
Each plays for as many frames as `-split` plays. A tune that writes to
voice A outside the register block, as a sync does, is skipped.

The rig starts an effect from time to time. Now and then it does not
advance until the ring is empty, with busy set at the first call after
that. After each call the two chips are compared. During an effect only
R0, R1, R8 and the bits of voice A in R7 can differ, and in the frame
after it all four must be those of the tune again. A call can write each
of them only once. All other writes to the chip and the MFP must be the
same. The example itself must not write to either. Its constants for a
slot must be those of the core. The rig reports the cycles that the
example adds before play: without an effect, during one, and when the
registers go back.

With `-map` the rig also plays a tune with deferred starts and syncs, and
empties the register block before each play call. Play must then only
write R0 to R5, for the syncs.

### Host player

`loaded_tunes.py` tests a host player, which loads tunes one after
another (BINARIES.md 7). It loads one player, and then the tunes of the
conformance kit at five addresses. After that come a tune that is too
large for the room and one that is too large for the workspace. For 24
frames of each tune, with ticks, the writes to the chip are compared
with those of an SNDH file with the whole core. All tunes use one
workspace, and a write past the bytes of the player and of the tune is
an error. The arguments are flags of `ymxr-sndh`, tune files, or
`-framesN`. A player without `-callbacks` and `-buffered` is called
through [the example host](../68k/examples/game.S). For the whole kit
nearly every block is linked. To test a player with fewer, pass one
tune.

The tunes of the kit are DTX3, except `turrican-2-dtx7`. The program
makes a player for each format and unit, because a host player has one
reader. With `-dtx7` it packs six other tunes in DTX7, at unit 1, or at
2 with `-k2`: five dumps of `ym/test`, and a tune with more live columns
than a refill has rows. Their columns, rings and depths differ, and so
do the places of the reader's data. With `-mN` they all have a ring of N
bytes. Up to 128 the SNDH file of a tune has two rings in a page
(SPEC.md 3.3.3) and the host player has one, so the two readers are
compared.

`resident_bank.py` makes the same comparison with a resident bank
(BINARIES.md 7.7), once below the player in memory and once above it. It
starts each tune twice, first with a direct call to the player and then
through the example host. For another bank init must return -1. With
`-all` the bank has every source table of the tunes.

### A set with a front

`set_front.py` tests SNDH files with a front (BINARIES.md 3.5). It makes
three. The first has the DTX3 tunes of the kit at 50 Hz, which share one
reader at several periods. The second has six tunes made for the test,
with two rates, some of them out of the reach of the ticks, so that the
file has a room. The third has `voices.ymxr` and a tune with pitch
sources, whose state block is smaller. The arguments are flags of
`ymxr-sndh`, or `-framesN`. With `-abs` the second file is left out.

1. Init each subtune in turn, every second one after an exit.
2. Play 24 frames and fire the ticks.
3. Compare the chip writes of each frame with those of the tune alone in
   an SNDH file on the full core.
4. After the last subtune compare the bound tunes with the file.

### Raster monitor measurements

`-cost` measures play in the way of `ym/cost.sh`, by the colours that a
`-raster` core writes (16.4), and compares the results with
performance.md. `ym/cost.py` subtracts the number of cycles that the
entry of the SNDH file adds to a play call of the player alone. On
`Synergy Credits` the rig measures the entry with the profiler of
Hatari, and counts the instructions that the player alone has in its
place. The difference must be within one cycle of that number.

- **Monitor.** For `Synergy Credits` and `Turrican - world 4-3` use the
  YMX comparison VBL and initial call counts. Match YMXR mean, 99th
  percentile and maximum, plus the unit 1 peak for `Synergy Credits`.
  Allow 4 cycles for the mean, 64 for the 99th percentile and 128 for
  the maximum. `TOS` can shift tick entry and `rte` across call
  boundaries.
- **Plain.** Play `DBA 2` from VBL for the raster monitor frame count.
  Match minimum delay to the frame procedure's first chip write
  within one shifter bus slot (4 cycles for VBL phase).

### Hatari trace checks

`-hatari` makes a program with `ymxr-sndh -vbl` and `ymxr-prg`, runs
2,000 rows of it at 50 Hz in Hatari, and compares the writes to the
chip, VBL by VBL, with the model. The default tunes are the fixtures,
`ym/square-sync` and the kit tunes below, which have targets and
operations that do not occur in dumps.

`voices`, `counted`, `envelope-counted`, `deferred`, `mapped`, `cut`,
`cuts`, `copy-from-frame`, `sync`, `sync-targets`, `sync-volume`,
`sync-even`, `sync-heads`, `sync-copies`, `sync-starts` and
`sync-start-copies`.

Bit 4 of the effects byte selects the build with deferred starts, and
bits 5 to 7 the one with the lookup. The writes of an installer count
for the tick that called it. A recut or a remap does not write to a
timer, so the trace does not show when it came. The rig then uses the
latest tick that fits the ticks after it. A source that plays once stops
at its last row. In a frame without writes to the chip, step 4 of the
frame can be before or after a tick.

A tick between the two writes of a stop still reads the source that
ends, and moves the place from which a later start can go on (SPEC.md
1.8.4, 4.2.1).

The five writes of a sync of length n must come at these times (SPEC.md
1.12.3):

| Write | Value | Timing |
|---|---|---|
| Fine | 2 | First write |
| Coarse | 0 | Less than 32 cycles later |
| Coarse | 15 | 64n cycles after first write |
| Fine | Fine value | Less than 32 cycles later |
| Coarse | Coarse value | Less than 32 cycles later |

A sync in a frame has the current length. For a sync at a tick, it is
uncertain between which two ticks the row changed, so the rig tries
every position (SPEC.md 4.4.1, 5.1). There the length changes, and so do
the values of copy from frame. The first tick after a start or a change
has a separate rule.

A sync at a start counts as one of the frame, within the step of the
effect (SPEC.md 4.3 step 7). The rig measures the time from the write of
the select to write 1 (`SSTART_CYCLES`, and `SSTART_COPIED` for copy
from frame). For the first tick it measures to write 1 of that tick and
subtracts one period, from the prescaler and the count of the start.

| Start sync | Default cycles | `-perf` cycles | Median tolerance across starts |
|---|---|---|---|
| Write 1, a source's rows | 168 | 188 | 5 steps |
| Write 1, copy from frame | 108 | 128 | 5 steps |

A first tick can wait for a tick of another timer or for a sync of the
frame. In the three tunes of `STARTS_ALONE` in the rig, more than a
quarter of the first ticks of each kind of source come without such a
wait. There the lower quartile for each kind is within one step.

On two lines of a frame the times in the trace are not exact. Hatari
2.6.1 (`src/video.c`) has an interrupt at cycle 56 of these lines, at
which it restarts the video counter: on line 260 at 60 Hz, and on line
310 at 50 Hz. If it comes during an access to the MFP, the times are too
late until the interrupt at the end of the line, by the time that the
access had already used. A distance across such times is reported
separately, and is not checked.

| Trace line | First write cycles | Next write from | Restart | End of line | End of interrupt delay |
|---|---|---|---|---|---|
| 260 | 56 to 411 | 400 | 56 | 400 | 12 |
| 310 | 56 to 411 | 400 | 56 | 400 | 12 |

This was found with `sync-volume` under `-abs`, with the sync of four
writes of 0.24.2. By the clock of the sound chip, all 163,585 syncs had
distances of 32, 32n and 32 cycles. In the trace, ten had a first
distance of 20 cycles, with write 1 at cycle 384 of line 310. That write
had reached the chip 12 cycles before the time in the trace. In
`sync-copies` some syncs of length 16 start at cycle 168 of line 260,
and are 1,012 cycles in the trace instead of 1,024.

**`pitch_hatari.py`** plays five tunes with pitch sources in Hatari, for
200 frames each: with a linked player, with one for `-lean`, with one
for `-buffered`, and with the complete player with the lookup. From the
start of a timer and its rate follows the time of each tick, and from
the JSON file of the tune the period and the shape for it. After the
writes of a tick the registers must have these values. In the play call
of a frame a tick can still have the note of the row before. In one of
the tunes each source has a cut, and each start after the first is
deferred. Such a start must come at the end of the pass that runs at the
play call of its row.

**17.2 `ym/keys.py [--keep]`** tests the keys of a program with twelve
subtunes, in Hatari without a window (BINARIES.md 4.6 step 4). It sends
the keys through the command FIFO of Hatari, and sees from the writes to
R0 which subtune plays.

- RIGHT and DOWN go to the next subtune, and LEFT and UP to the one
  before. Both go around at the end.
- Two digits within the pause select subtune 12. A digit that cannot be
  the first of two selects a subtune at once.
- SPACE ends the program: the writes to R0 stop.

Hatari ends at its limit of VBLs, without a dialog, and a run that is
much longer is killed. With `--keep` the working directory stays. The
exit code is 2 without `HATARI` or `TOS` (16.3) or if the program does
not start, and 1 if a key does not have its effect.

### Build checks

The build runs the rigs through `RigCallsTest`, as in this table. The
rig converts dumps and `.ymxs` files to DTX3. `YMXR_FLAGS` adds flags to
that conversion, for example `-dtx7`. A tune file is read as it is. How
the runs are divided over jobs is in 19.2 and 19.6.

| Input | Run |
|---|---|
| Two built tunes | `-frames24` on all 32 combinations of `-abs`, `-lean`, `-perf`, `-defer` and `-map`, including plain, each with and without `-lazy -restore2` (4.8, 12.1) |
| Kit | `-kit -frames24` |
| Kit, buffered | `-advance -frames120` on the four combinations of `-defer` and `-map` |
| Kit, deferred starts, mappings and cuts | `-linked -kit -defer -map` with `-frames24` |
| Generated tunes | `-linked -generated20 -seed0` |
| Tunes with pitch sources | `-onlypitches -map`, also with `-perf -defer`, and with `-linked -lean -abs -cb` |
| Nine written tunes with pitch sources, buffered | `-advance -frames300`, `-ticked -frames200`, also with `-linked`, and `-timed -frames60`, each with `-map` |
| Full `Turrican 2 - world completed 1` | `-refill` against performance.md, including a source refill |
| Full `Turrican 2 - world completed 1` and `Chambers of Shaolin 5` | `-cycles -onlytunes` in one process and with `-j2`, which print the same lines |

The two linked rows are run for all sixteen combinations of `-abs`,
`-lean`, `-perf` and the fill. The workflow also runs `-refill` on the
eleven fixtures, `-cycles -abs` for the build with absolute addresses,
`-cycles -map` for lookups and cuts, `-cycles -kit` for syncs and
deferred starts, and `-cycles -onlytunes` in DTX7 for the play call.

For `-stub`, `-hatari`, `-ring`, `-clock`, `-mixed-clock`, `-cost` and
`-xpatch` the workflow uses Hatari 2.6.1, built from its tag, with the
PAL version of EmuTOS 1.4, which starts at 50 Hz. To use TOS 2.06 on
your computer, set `TOS` to the image. The rig passes these settings to
Hatari:

- `--fast-boot on` skips the memory test of TOS 2.06, so that the
  program starts within the limit of VBLs. `--drive-a off --drive-b off`
  turns the disk drives off. TOS 2.06 also waits for drives that are
  off, and with `--fastfdc on` that wait is shorter.
- `--confirm-quit off --alert-level fatal` leaves only dialogs for fatal
  errors. Standard input is closed, and a run that hangs is ended after
  a time.
- `SDL_VIDEODRIVER` and `SDL_AUDIODRIVER` default to `dummy` for
  headless, silent playback.

---

## 18. The measurements

**18.1 `ym/convert.py corpus|envelope|frame`** converts the corpus and
prints the figures of experiments.md. These variables set how: `JOBS` is
the number of conversions at the same time, `DTX_WRITE` the packer,
`DTX_RING` the ring and `DTX_COPIES` the flag for copies.

**18.2 `ym/cost.py trace.txt`** computes the length of each call of
play. Its input is a trace of the background colour
(`--trace video_color` of Hatari), for a program of `ymxr-prg -perf`
with a `-raster` core. A call is the time from red to yellow, without
the ticks in it, which have other colours, and without the cycles that
the entry of the SNDH file adds (performance.md).

**18.3 `ym/halves.py trace.txt`** examines square waves that a tune
makes with a volume register. It reads a trace of `psg_write,video_vbl`.
For each volume register it reports the number of edges, the median of
the half-periods, and those that are far from it.

**18.4 `ym/writes.py a.txt b.txt`** compares two such traces. For each
register it reports whether the values are the same, in the same order,
and where they begin to differ. Frames are counted from the first one in
which the player writes.

**18.5 `ym/avi.py in.avi out.wav [frame.png]`** writes the sound of a
recording of Hatari as WAV and, if you name a file for it, the last
frame as PNG.

<a id="whole-byte"></a>

**18.6 [`ym/whole-byte.py`](../ym/whole-byte.py)** writes a tune to
listen to, for effects on registers that need all eight bits. It is YMXS
version 4, with six sections of 800 rows at 50 Hz. The first has only
writes of the frames. In the next four a timer writes one such register
(possible since tune version 5, SPEC.md 3.1.6). In the sixth one timer
writes both bytes of the envelope period (since version 6, SPEC.md
2.1.3). See the [original
measurements](experiments.md#a-timer-on-a-whole-byte-heard).

```sh
mkdir -p dist/whole
python3 ym/whole-byte.py | bin/ymxs-to-prg -r4800 > dist/whole/TUNE.PRG
```

**18.7 `ym/measure.py`** counts how often the registers change from
frame to frame in the dumps of `YM_CORPUS`, for the choice of the
columns (SPEC.md 1.2 to 1.7). Its reader is that of `ym/convert.py`. It
counts:

- For each voice, the frames in which the coarse period changes and the
  fine one does not, the fine one becomes 0, the level changes, or only
  the envelope bit changes.
- The writes of the envelope shape, and how many of them repeat the
  shape. It compares the changes of the shape column for three layouts:
  alone, with flags beside the bytes of the period, and with separate
  set bits for the period.
- The tunes in which the envelope period or the noise period never
  changes. It also counts the frames with an envelope period of 0, and
  those of them in which a voice uses the envelope.

---

## 19. The two trees

**19.1** All tools exist twice, in Java and in Go, with the same output.
The Java sources are the reference, in
[`src/main/java/org/ymxr/`](../src/main/java/org/ymxr). The Go module
`github.com/odipar/ymxr/go` is in [`go/`](../go). A release has a tag
for each at the same commit, for example `v0.1.0` and `go/v0.1.0`
(20.3).

**19.2 Java.** You need Maven, Java 23 and rmac. `-Drmac=PATH` is an
rmac that is not on the path. For each dependency below, check out the
version that is in [pom.xml](../pom.xml), and run
`mvn install -DskipTests` there. Without that option the tests of DTX
run too, for about an hour if the tools of its rig are installed. The
versions in [go.mod](../go/go.mod) must be the same.

Each `bin/<tool>` calls `bin/run` with its class (2.1) and the
arguments. That script builds the tools if needed. It does so if
`target/classes/.built`, `target/classpath` or a core in
`target/classes/org/ymxr/68k` is missing. It also does so if `pom.xml`,
a `68k/*.S` source, or a file under `src/main/java`, `go/help` or
`68k/player` is newer. The steps are:

1. Create `target/.building` as a lock, so that only one build runs at a
   time. If it exists, try again every second. After 180 seconds, exit
   with code 2 and `run: a build has kept <lock> for three minutes: if no
   build runs, remove that directory`.
2. Run `mvn -q process-classes dependency:build-classpath`, with
   standard input closed, and remove the lock. If the build fails, print
   its output on standard error, then `run: the build failed`, and exit
   with code 2.
3. Run the class with `java -ea`. The flags send a warning of the JVM to
   standard error, because a tool writes its file to standard output.

| Dependency | Maven version | Go module |
|---|---|---|
| DTX | 0.19.8 | `github.com/odipar/dtx/go v0.19.8` |
| MAAT | Included in DTX | `github.com/odipar/maat/go v0.5.8` |
| YMXS | 0.19.6 | `github.com/odipar/ymxs/go v0.19.6` |

**The tests on GitHub.** A push does not start them. Start
`.github/workflows/test.yml` in Actions, or with
`gh workflow run test.yml`. The first job saves the plugins and
libraries from Maven Central for the others. The other nineteen jobs
then run at the same time: GitHub runs at most twenty for a public
repository. Each has four processors, Go, rmac, unicorn and the
`dtx-write` of DTX.

| Jobs | Checks |
|---|---|
| 1 | `bin/suite '-Dtest=!RigCallsTest,!ParityTest,!WasmTest'` |
| 1 | `bin/suite -Dtest=ParityTest` |
| 1 | `bin/suite -Dtest=WasmTest` |
| 2 | `bin/suite -Dtest=RigCallsTest -Drig.shard=none`, one with the tests that have the tag `subtunes` and one with the others |
| 4 | Built tunes in 64 runs (32 cores with and without `-lazy -restore2`) |
| 2 | Linked kit on 16 switch combinations |
| 1 | Linked generated tunes on 16 combinations |
| 1 | `test_ymxr.py -refill` on eleven fixtures |
| 1 | `-cycles -abs` for the absolute build |
| 1 | `-cycles -map` for lookup and cuts |
| 1 | `-cycles -kit` for syncs, the longest calls with one, and deferred starts |
| 1 | `-cycles -onlytunes` with `-dtx7` in `YMXR_FLAGS`, for the play calls in DTX7 |
| 1 | `-waits -map -defer` for the longest waits of a tick |
| 1 | `-onlytunes -stub`, `-onlytunes -hatari`, `-ring`, `-clock`, `-mixed-clock`, `-cost`, `-xpatch` and `pitch_hatari.py` under Hatari and EmuTOS (17), and then a recording with `ym/play.sh`, `ym/cost.sh` and `ym/keys.py` |

The jobs for the built tunes, the linked kit and the generated tunes
each run a part of one method of `RigCallsTest`, through `bin/suite`
with `-Drig.shard=k/n` (19.6). The runs of `-refill`, `-cycles`,
`-waits`, `-stub` and `-hatari` play four tunes at the same time
(`-j4`).

**19.3 Go.** In `go/`, `go build ./cmd/...` downloads the modules above
and checks that everything compiles, but does not save the tools. [This
command](../README.md#building-and-testing) saves them. Each is one
file, with the 68000 binaries and the 115 images of DTX inside
it.

The module is for these tools. Other Go programs can only import
`go/binaries`, with the 68000 binaries, and `go/help`, with the help
texts. All other packages are in `go/internal` and can change in every
release.

**19.4 Parity.** `ParityTest` checks that the Java and the Go tools do
the same. It compares the exit code, the output byte for byte, and
standard error without the progress lines. Without `go` on the path, or
without a Java build, it is skipped.

- For each dump in `ym/test`: `ym-to-ymxs`, `ym-to-ymxr`,
  `ymxs-to-ymxr`, `ymxr-bind`, `ymxr-sndh`, `ymxr-prg`,
  `ymxr-trace -r200` and `ymxr-check`.
- With flags, such as `-k1`, `-m480`, `-r`, `-r100`, `-copies`,
  `-k1 -m1129 -copies`, `-tOne -cTwo -raster`, `-lean` and `-r2000`.
- With two tune files: `ymxr-multi`, `ymxr-sndh` and `ymxr-prg`.

**19.5 Where the trees differ.**

| input | the Java tree | the Go tree |
|---|---|---|
| `ymxr-check` on a named file that is absent | the verdict `unreadable: <message>`, counted as a dump, exit 1 | the error `cannot read F: <message>`, exit 2, before any verdict |
| `ymxr-check` on several files | read in parallel | read in order |
| a directory as standard input | `cannot read standard input: Is a directory` | `cannot read standard input: read /dev/stdin: is a directory` |
| invalid JSON, in the tools of section 7 | `this is not JSON: ` and the message of Jackson | `this is not JSON: ` and the message of `encoding/json` |

**19.6 The whole suite.** `bin/suite [maven argument ...]` runs all
tests on your computer. The dependencies must be the releases in
`pom.xml` (19.2), because another DTX packer can write other bytes.

1. It checks that everything is there: `go`, `node`, `python3` with
   unicorn, `7z`, rmac (on the path or in `RMAC`), the packer (on the
   path or in `DTX_WRITE`), a `DTX_REPO` that is built, and a checkout
   of YMXS in `YMXS_REPO`, for the conformance checks in both languages
   and for two of the tunes in [choice.md](choice.md). If something is
   missing, or if `gofmt -l go` lists a file, the exit code is 2.
2. It runs `go test ./...` in `go/`. If that fails, the exit code is 1.
3. If `clean` is an argument, it runs `mvn clean` first, before there
   are logs in `target/`. Then it builds the cores, the classpath and
   `.built`, as in 19.2.
4. It runs the Maven tests, with `-Dexec.skip=true` so that the cores
   are not assembled again. A test that was skipped is reported, and the
   exit code is then 1.

`RigCallsTest` has 64 runs for the built tunes, and 16 combinations of
switches for each linked set (17). `-Drig.shard=k/n` runs only every
n-th of them, those whose number modulo n is k (0 ≤ k < n), and `none`
skips them all.

The tests of `RigCallsTest`, `ParityTest`, `WasmTest` and
`FieldSearchTest` run other programs, and most of their time they wait
for them. They therefore run at the same time. `-Drig.parallel=N` is the
largest number of these programs, by default the number of processors
that the JVM reports. `RigCallsTest` also keeps the output of the tools
and the assembled cores for the other tests in the run, in the folder in
`YMXR_CACHE` or in a temporary one.

---

## 20. A release

**20.1** `release/publish.sh [version]` builds the sixteen Go tools for
every platform, and writes one `ymxr-tools-<platform>-v<version>.zip`
for each to `dist/release`. Without an argument the version is the first
`<version>` in `pom.xml`. Each archive also has the licence,
`LICENSE.txt`.

- The platforms are `win-x64`, `win-arm64`, `osx-x64`, `osx-arm64`,
  `linux-x64` and `linux-arm64`. The tools for Windows end in `.exe`.
- The seventh is `wasm`, with the WebAssembly module and its scripts
  (20.5 to 20.7).
- `TARGETS` is a list of the ones to build, with spaces between them.
  `OUT` is a directory in place of `dist`.

Every binary in the list of `go/binaries/binaries.go` must be in
`go/binaries/data`. These errors have exit code 1:

| Condition | Message |
|---|---|
| Unknown target | `publish: <target> is not a platform this builds` |
| Target without `-x64` or `-arm64`, such as `win-x86` | `publish: <target> does not name an architecture` |
| No version in `pom.xml` | `publish: pom.xml does not name a version` |
| Missing binary | `publish: <path> is not built: run mvn process-classes` |
| Empty list | `publish: go/binaries/binaries.go names no binary` |

After the archives it writes the manifest (20.2). Then it tests the
tools for the computer that it runs on, if that is macOS or Linux on x64
or arm64, and they were built. In a directory outside the repository,
with an empty environment, it converts `ym/test/Turrican - world 4-3.ym`
with `ym-to-ymxs` and `ymxs-to-prg`, and prints the size of the program.
If `wasm` was built, and `node` is on the path, it does the same with
Node (20.6).

**20.2** `release/manifest.sh VERSION DIR` writes archive names, sizes,
SHA256 hashes, contents and commit (`COMMIT` or `HEAD`) to
`DIR/MANIFEST.txt`.

**20.3 To make a release,** first set the version in `pom.xml`, in
`go/help/version.txt`, in the banner of `68k/YMXR_prg.S` and at
`release` in `68k/YMXR_host.S`, where it is a number (BINARIES.md 7.1).
`BinariesTest` checks that the four are the same. If a screen of the
program changed, make the picture of 13.1 again. Then tag the commit
with `v<version>`, with the message `YMXR <version>`, and with
`go/v<version>` for the Go module (19.1). Publish all seven archives and
`MANIFEST.txt`.

**20.4** The text of the release is the newest entry of
[RELEASES.md](RELEASES.md).

**20.5 WebAssembly.** The module `ymxr.wasm` has all sixteen tools, for
a web page or Node. It is `go/wasm`, built with
`GOOS=wasip1 GOARCH=wasm`, and needs WASI preview 1. The first argument
is the name of a tool, and the others are those of that tool. For an
unknown name it prints `ymxr: the first argument names a tool:` and the
sixteen names, and exits with code 2. A page can check a tune with
`ymxs-check` (22) before it exports it.

`WasmTest` runs the module under Node and compares the output, the
reports and the exit codes with those of the native tools. Every dump
goes through `ym-to-ymxs` and `ym-to-ymxr`, and each structure through
`ymxs-to-ymxr`, `ymxs-to-sndh`, `ymxs-to-prg` and `ymxs-check`. The nine
commands that read a dump, a tune file or an SNDH file are tested with
one dump, and with named files. Other cases are a core with the lookup,
for mappings, a warning, and input with an error.

A call that needs more than 600 seconds is ended, and the test fails,
with the command in its message.

The messages of the system for a file differ in the first letter: WASI
has `No such file or directory`, and macOS and Linux
`no such file or directory`. After each failed read of standard input,
the error in the message of `ymxr-node.mjs` is
`read /dev/stdin: I/O error`.

**20.6 Scripts in `wasm/`.**

| Script | Function |
|---|---|
| `ymxr-wasi.js` | Implements 20 WASI imports for workers and Node. Buffers standard input, output and error. Mounts caller files read-only at `/`. |
| `ymxr-worker.js` | Runs page tools and the jobs of a packing for both runners. |
| `ymxr.js` | Exports the page interface below as an ES module. |
| `ymxr-node.mjs` | Runs the native command line under Node. Loads the adjacent module or `YMXR_WASM`. Makes file and directory arguments available to the tool. Turns off the background compiles of JavaScript, on which Node can hang at exit. |

`run(tool, flags, input, options)` runs a tool, and resolves to
`{ exitCode, output, report }`. The options are `onReport`, `files` and
`signal`. If you need only the callback,
`runTool(tool, flags, input, onReport)` is shorter. The calls of a page
run one after another, in the order in which they were made. A call
copies its input, its flags and its files, so the page can change them at
once. `signal` cancels its call, and `stop()` the oldest call that has
not ended. If that call has started, its workers end, and the next call
starts a new one.

For a large `ymxs-to-prg`, both runners divide the live columns over up
to eight workers. The tool then chooses the ring and writes the program.
In DTX4 to DTX6 all live columns are packed together (4.9), so this is
done by one tool.

In DTX7 the workers pack for `ymxs-to-ymxr` and `ymxs-to-sndh` too, in
rounds of jobs. A round starts after the last job of the round before.

| Round | Jobs for a live column |
|---|---|
| The size of the ring, without `-mN` | Two, each with half of the sizes |
| Each of the four passes of the packer | One |

A worker runs all its jobs in one instance of the module, and sets the
memory back to its first bytes before each of them. The report of an
export can have two warnings about the workers, with `-silent` too. The
output is right in both cases.

| Warning | Cause |
|---|---|
| `one thread packs the columns, because a worker failed` | A worker did not load, or a job ended with an error. The reason is behind it. |
| `the tool packed a table again that the workers had packed` | The tool did not find a table or a column of the workers, a fault in the module. |

`src/test/js/ymxr.test.mjs` tests the interface for pages under Node,
with worker threads: the output, the reports, the order of the calls,
wrong calls and cancelling.

**20.7** `ymxr-tools-wasm-v<version>.zip` has the module, the four
scripts, a `package.json`, by which Node reads the scripts as ES modules,
the licence, and a [README](../wasm/README.md) about how to serve and use
them.

---

## 21. The environment

| variable | names | read by |
|---|---|---|
| `YMXR_68K` | a directory with the `.bin` and `.pieces` files of a build, in place of the embedded ones | the Go tools |
| `YMXR_FLAGS` | flags added to the rig's conversions | `test_ymxr.py`, `RigCallsTest` |
| `YMXR_CACHE` | the folder that keeps the output of the tools and the assembled cores for later runs | `test_ymxr.py`, `RigCallsTest` |
| `YMXR_LONGEST` | the file to which each process adds its longest run | `test_ymxr.py` |
| `YMXR_SLOTS_68K` | the directory of the 68000 sources, `68k` by default | `SlotTest` |
| `YMXR_WASM` | the module to load | `wasm/ymxr-node.mjs`, `ymxr.test.mjs` |
| `YMXR_JVM_FLAGS` | JVM flags added to each run of a Java tool, empty by default; `test_ymxr.py` and `bin/suite` set `-XX:TieredStopAtLevel=1` for the tools they start where it is unset | `bin/run` |
| `YMXR_TICKS` | set, each frame whose tick count differs from the rates' by more than 1 is printed | `test_ymxr.py -hatari` |
| `YMXR_GENERATED` | the folder a failing tune of the generator is written to, the system's temporary folder by default | `test_ymxr.py -generated` |
| `YMXR_TOOLS` | the folder of the tools, `bin` by default | `resident_bank.py` |
| `COMMIT` | the source commit recorded, `HEAD` by default | `release/manifest.sh` |
| `TARGETS`, `OUT` | 20.1 | `release/publish.sh` |
| `YM_CORPUS` | the corpus directory | `test_ymxr.py -corpus`, `ym/convert.py`, `ym/measure.py`, `SizesTest` |
| `RMAC` | the assembler, `rmac` by default | `test_ymxr.py`, `68k/test/st/build.py`, `RigCallsTest`, `FieldSearchTest`, `LinkTest`, `ReachTest`, `SizesTest`, `SlotTest`, `bin/suite` |
| `DTX_WRITE` | DTX's `dtx-write`, `dtx-write` by default | `test_ymxr.py`, `ym/convert.py`, `RigCallsTest`, `bin/suite` |
| `DTX_REPO` | the DTX checkout, `../DTX` by default | `test_ymxr.py` with `-cycles`, `-refill`, `-ticked`, `-timed`, `-masked`, `-waits`, `-split`, `-sfx` or `-cost`, and its checks `sizes`, `claims` and `loops`; `RigCallsTest`, `bin/suite` |
| `YMXS_REPO` | the YMXS checkout, `../YMXS` by default | `ChoiceTest`, `ParityTest`, `bin/suite` |
| `DTX_RING`, `DTX_COPIES`, `JOBS` | 18.1 | `ym/convert.py` |
| `HATARI`, `TOS` | the emulator, `hatari`, and a TOS image, `~/hatari-2.6.1_macos/tos-2.06.rom` | `ym/hatari.sh`, `ym/cost.sh`, `ym/keys.py`, `test_ymxr.py`, `pitch_hatari.py` |
| `SDL_VIDEODRIVER`, `SDL_AUDIODRIVER` | the drivers of Hatari, `dummy` by default | `ym/cost.sh`, `ym/keys.py`, `test_ymxr.py`, `pitch_hatari.py` |
| `VBLS` | the frames a run plays | `ym/cost.sh` |

---

<a id="ymxs-tools"></a>

## 22. YMXS's tools

**22.1** Of the sixteen commands, eleven are of YMXR and five of YMXS:
`ym-to-ymxs`, `ymxs-check`, `ymxs-merge`, `ymxs-json-to-csv` and
`ymxs-csv-to-json`. Their input, output, reports, errors and help are in
the `doc/tools.md` of YMXS, in the version that [pom.xml](../pom.xml)
and [go.mod](../go/go.mod) have (19.2).

- The scripts under `bin/` run the YMXS classes (2.1).
- The Go commands and the WebAssembly module (20.5) run the packages of
  `github.com/odipar/ymxs/go/cli`.

**22.2** YMXS has a list of cases for `ym-to-ymxs`, `go/cases` in its
module. `ParityTest` and `WasmTest` run them in Java, in Go and in
WebAssembly, and compare the exit code, the output and the report.
