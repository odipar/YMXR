# The tools

Commands, flags, reports and exit codes (1 to 13), pipes (14), player
calls (15), scripts (16), rigs (17), measurements (18), Java and Go
implementations (19), releases (20), environment (21), and YMXS's tools
(22).

Terms follow [SPEC.md](SPEC.md) and [BINARIES.md](BINARIES.md). A
*structure* is a YMXS multi as JSON ([ymxs.md](ymxs.md)); a *dump* is
YM3!, YM3b, YM5! or YM6!, bare or in an LHA archive.

**Conventions.** A clause is cited by number, 8.3. In a quoted line a
capital letter is a decimal figure defined beside the line or in the
clause, and `<x>` a text the clause names; a format is that of C's
`printf`. `Note:` begins an informative sentence.

---

## 1. Definitions

**1.1** A *tool* reads one input from standard input, writes one output
to standard output, and writes lines to standard error. `ymxr-multi`
reads the files its arguments name (11), and `ymxr-check` reads the files
and directories its arguments name where it has any (8).

**1.2** An *invocation* is one execution of a tool with a list of
arguments and an input; it ends with an exit code (3.6).

**1.3** A *summary line* is `<tool>: ` and a text, written on standard
error where the invocation completes; each tool's section defines it.

**1.4** The *report* is every line a tool writes on standard error other
than the summary line, the notes and the warnings: a *heading* at the
left margin, and under it *rows*, each two spaces, a name padded to 22
characters, a space and a value, the format `  %-22s %s`.

**1.5** A *note* is a line about the input that the invocation continues
past: in the report, `  note: ` and the text where the condition arises;
with the report off (3.3), `  ` and the text after the output, the
summary line absent. A *counted note* is a note of 5.6, written after
the summary line in every case.

**1.6** A *warning* is a line of YMXS's check (YMXS, doc/tools.md 5),
written by a tool that reads a structure (7.2), or a line of a model of
the subtunes, written by a tool that writes an SNDH file or a program
(12.5, 12.6).

**1.7** An *error* is a fault of the input, of the call, or of a read or
a write; it is written as `<tool>: ` and its text, ends the invocation,
and leaves standard output empty. An error of several lines (7.1) has the
tool's name before its first line alone.

**1.8** A *progress line* is `  <what> N of M (P%)`, N the steps done of
M and P the percentage, written where the tenth of the run has moved
since the last progress line and a second has passed since the start of
the run or that line; `ymxr-check` writes them as `read` (8.5), and
every tool that writes a tune file as `packing the columns`, N of 30,
within the packing report (4.5).

**1.9** A count in a summary line, the report or a note is followed by
its noun, singular for a count of 1 and plural for any other: `1 row`,
`0 rows`, `2 rows`. The templates below write the plural.

---

## 2. The sixteen tools

| tool | reads | writes | flags other than `-silent` and `-help` |
|---|---|---|---|
| `ym-to-ymxr` | a dump | a tune file (SPEC.md 3.3) | `-kK`, `-periodQ`, `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-capT`, `-rRR`, `-r` |
| `ym-to-ymxs` | a dump | a structure of one tune | `-rRR`, `-r` |
| `ymxs-to-ymxr` | the structures of the files named, or of standard input | a tune file, or a multi file (BINARIES.md 0) of several | `-kK`, `-periodQ`, `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-capT`, `-perf` |
| `ymxs-to-sndh` | the structures of the files named, or of standard input | an SNDH file (BINARIES.md 3) | `-kK`, `-periodQ`, `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-capT`, `-perf`, `-tTITLE`, `-cCOMPOSER`, `-wWRITER`, `-raster`, `-lean`, `-pcrel`, `-abs`, `-callbacks`, `-buffered`, `-lazy`, `-restore[G]`, `-vbl`, `-tc`, `-carried` |
| `ymxs-to-prg` | the structures of the files named, or of standard input | a TOS program (BINARIES.md 4) | the flags of `ymxs-to-sndh`, `-rROWS`, `-pal`, `-fill[N]` and `-fillNf` |
| `ymxr-check` | a dump or a tune file, or the files named | one verdict a file, on standard output | `-kK`, `-periodQ`, `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-capT`, `-rRR`, `-r` |
| `ymxr-trace` | a tune file | the record of SPEC.md 7 | `-rROWS` |
| `ymxr-layout` | a multi file, a bound tune, an SNDH file or a program | the record of BINARIES.md 6 | - |
| `ymxr-bind` | a tune file | a bound tune (BINARIES.md 1) | `-lazy`, `-restore[G]` |
| `ymxr-multi` | the tune files named | a multi file | `-nNAME`, `-mN`, `-copies[S]`, `-dtx3`, `-dtx4`, `-dtx5`, `-capT` |
| `ymxr-sndh` | the tune files and multi files named, or one on standard input | an SNDH file | `-tTITLE`, `-cCOMPOSER`, `-wWRITER`, `-raster`, `-lean`, `-pcrel`, `-abs`, `-callbacks`, `-buffered`, `-lazy`, `-restore[G]`, `-vbl`, `-tc`, `-carried` |
| `ymxr-prg` | an SNDH file, or the tune files and multi files named or one on standard input | a TOS program | `-rROWS`, `-vbl`, `-tc`, `-pal`, `-fill[N]`, `-fillNf`, `-perf`, and for a tune file or a multi file the flags of `ymxr-sndh` |
| `ymxs-check` | a structure | the text read (YMXS, doc/tools.md 6) | - |
| `ymxs-merge` | structures, one after another | a structure of their tunes (YMXS, doc/tools.md 8) | - |
| `ymxs-json-to-csv` | a structure as JSON | the structure as CSV (YMXS, doc/tools.md 7) | - |
| `ymxs-csv-to-json` | a structure as CSV | the structure as JSON (YMXS, doc/tools.md 7) | - |

**2.1** Each tool is written twice, under one name, in the two trees of
section 19: in Java as the script `bin/<tool>`, one line running
`bin/run` with the class below; in Go as the executable built from the
command directory `go/cmd/<tool>`.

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

**3.1 The arguments.** `-silent` is a flag of every tool and is removed
from the arguments wherever it is, and `-help` is a flag of every tool
under three names (3.8). Every other argument is a flag of the tool,
listed in section 2, or makes the call wrong (3.2); for `ymxr-check`,
`ymxr-multi`, the three tools of section 7, `ymxr-sndh` and `ymxr-prg` an
argument that begins with a character other than `-` names a file (3.9).

**3.2 A wrong call** writes one line and exits with 2. A tool reads a flag
outside its flags before standard input, `ymxr-check` excepted (8.4), and
`ym-to-ymxr`, `ymxr-check`, `ymxr-trace`, `ymxr-prg` and `ymxs-to-prg` the
numbers of their flags before it, standard input then unread, and
`ymxr-multi` before it reads a file; `ymxs-to-ymxr`, `ymxs-to-sndh` and
`ymxs-to-prg` read the numbers of `-kK`, `-periodQ`, `-mN` and
`-copies[S]` after reading and checking the structure (7.1), so an error
of the structure is reported first, exit 1, and `ymxr-prg` reads a flag
of `ymxr-sndh` against an SNDH file after reading the file (13.1). YMXS's
four tools write YMXS's line (22). X is the argument.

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

**3.3 `-silent`.** With `-silent` a tool omits the report and the summary
line, and writes each note after the output as 1.5 defines; the flag
leaves an error and a warning as they are.

**3.4 Reading.** A tool reads standard input to its end before writing
to standard output or standard error, a wrong call excepted; where the
read fails it writes `cannot read standard input: ` and the message of
the failure, and exits with 2.

**3.5 Writing.** The output is one write. Where it fails, the tool writes
`cannot write standard output` and exits with 2.

**3.6 The exit code.**

| exit | the invocation |
|---|---|
| 0 | completed: the output is written, and every warning found is reported |
| 1 | ended with an error of the input: a file outside the format the tool reads, a structure this format leaves unencoded (7.1), or a dump that fails its check (8) |
| 2 | ended with a wrong call, or a failed read, write or run of another program |

**3.7 The order** of the lines on standard error: the warnings (7.2),
the report's lines in the order of the work, the summary line, the notes
of 1.5 that remain, the counted notes.

**3.8 `-help`.** Where an argument is `-help`, `-h` or `--help`, the tool
writes its help on standard output and exits with 0, before it reads any
other argument or standard input. The help of a tool is the file
`go/help/<tool>.txt`: a line of what the tool reads and writes, its
calls, a paragraph on its input, a line a flag, and the section here, or
in YMXS's tools.md, that defines it. The Go tree embeds the files and the
Java build copies them onto the class path, so both trees write the same
bytes. A write that fails is `cannot write standard output`, exit 2.

**3.9 Files named.** A tool that reads the files named reads them in the
order named, and standard input where the call names none. A file that
fails to read is `cannot read F: <message>`, exit 2, F as named and
`<message>` the system's. Where files are named, an error that a tool of
section 7 finds in a structure, or `ymxr-sndh` or `ymxr-prg` in a multi
file, is written `F: ` and the line of the error; an error of a tune file
is the line of 12.2, `subtune N: <message>`, N its place in the set.

---

## 4. The packer's flags, the padding and the fill

The tools that write a tune file share the packer's flags and the padding:
`ym-to-ymxr`, `ymxs-to-ymxr`, `ymxs-to-sndh`, `ymxs-to-prg`, and
`ymxr-check` for the conversion it checks. `ymxr-multi` packs the tables
of the tune files it reads again, through `-mN`, `-copies[S]`, `-dtx3`,
`-dtx4` or `-dtx5`, and `-capT` (11.1), at the unit and the period
multiple each table's payload records. The tools that bind a tune read
the flags of the fill (4.8): `ymxs-to-sndh`, `ymxs-to-prg`, `ymxr-bind`,
`ymxr-sndh`, and `ymxr-prg` for the tune files it links.

**4.1 `-kK`.** K is the unit the table packs at, DTX's `k`, 1, 2 or 4
(DTX, SPEC.md 2.4), 2 by default.

**4.2 `-mN`.** N is the ring in bytes. Without `-m` the writer chooses one:
it packs the table through each ring the player reaches of 2P bytes and
each double of that up to 64P, P the period (4.4), and keeps the one whose
table and state block come to the least. At unit 2 those are each ring the
player reaches of 60, 120, 240, 480, 960 and 1,920 bytes, or of 68, 136,
272, 544, 1,088 and 2,176 for a table of 34 columns, and of 76, 152, 304,
608, 1,216 and 2,432 for one of 38. Under `-copies` that pass is without
copies, and the writer then packs with copies where they pay through the
two that came to the least and keeps the one of the two that comes to the
less. Each of those rings is a multiple of P, so the packager finds a
period for it (DTX, abi.md 4); a ring it finds none for is left out, and
the tool notes `a ring of A has no period at unit K`. With `-mN` the table
packs through the multiple of P nearest N, at least 2P and at most the
largest the player reaches; where that differs from N the tool notes `the
ring is A bytes: a multiple of the period within the player's reach`, A the
ring used. The tunes of a set have their rings chosen for the set instead
(4.7).

Note: the player reaches slot L less 1's ring through a 16-bit
displacement from slot 0's, L the live columns, so the largest ring is
32,767 divided by L less 1: 1,129 at 30 live columns, the most a tune of
version 9 has, 992 at 34 in version 10, 885 at 38 in version 11, 819 at 41
in version 15, and 32,512, DTX3's bound, at 2 or fewer.

**4.3 `-copies[S]`.** Each live column packs with copies from its
literal stream and without, and the smaller is kept; a payload with one
column of copies sets bit 0 of its flags byte (DTX, SPEC.md 2.4). S, a
decimal number of seconds, is the time the packer searches for a better
parse with copies; with S above 0 the parse differs from run to run.
With S absent the packer reads its opening passes alone. Without the flag
a live column packs without copies, which converts a tune in a fraction
of the time.

**4.4 The padding.** Before a tune is encoded, the tool performs rule 6
of SPEC.md 6 on it, R its row count, RR its repeat row where it repeats,
K the unit, an *unset row* a row with every column unset:

1. Where K is above 1, the tune repeats and RR fails to divide by K:
   insert K minus RR modulo K unset rows at RR, and move RR past
   them. Note `padded: N unset rows at row RR, before the repeat row,
   so the table packs at unit K`, N the rows inserted, `row` for 1 and
   `rows` otherwise.
2. Where K is above 1 and R fails to divide by K, L = R minus RR for a
   tune that repeats and 0 for one that plays once:
   - where L is 1 to 63: append the loop's rows again until R divides by
     K. Note `padded: the loop's L rows written T`, T `twice` or `N
     times`, then `, so the table packs at unit K`;
   - otherwise: append K minus R modulo K unset rows. Note
     `padded: N unset rows at row R, so the table packs at unit K`.

The period P of the DTX3 table is its column count C rounded up to a
multiple of K, the least period DTX's packager writes at unit K (DTX,
abi.md 4): at unit 2, P is C for 30, 34 or 38 columns, and 34, 38 or 42 for
the 33, 37 or 41 columns of version 15. Under `-periodQ` it is Q C rounded
up to a multiple of K (4.10).

**4.5 The packing report.** A tool that writes a tune file reports, per
tune: the heading `the table: C columns of R rows, B bytes, packed at unit
K through a ring of A`, with ` and period multiple Q` after `unit K` where
the payload's period multiple Q is 2 or 4 (4.10), C 30, 34 in version 10,
and 34 or 38 in version 11, B = C R, then `, the one the writer chose`
where `-m` is absent, or `, the one the writer chose for the set` where
4.7 chose it, then `, L live columns`, and for a DTX4 or DTX5 table `, as
DTXV`, V the variant, then ` under a cap of T` where the payload sets a
cap, and for a DTX5 table `, D of N`, N the payload's D (4.9); a row a
column, named `R0` to `R13` and `effect i target`, `effect i source`,
`effect i timer control`, `effect i timer count` for i 0 to 3, `effect i
mapping` where the tune maps a value, and `effect i cut` in version 11,
the value `%7d -> constant V` for a constant column, V its value, and
`%7d -> %6d bytes  (%5.1f%%)` for a live one, two spaces before the
parenthesis, of the rows in, the bytes of its slot's streams and their
ratio; the heading `the sources: N tables of R rows, B bytes`; and the
heading `packed X bytes into Y (Z%), the state block S bytes, the file F
bytes`, X = C R, Y the table, S the state block its reader needs (DTX,
abi.md 3), F the tune file.

**4.6 The name** of a tune file (SPEC.md 3.3) is the text the tool's
section names, its characters below space dropped, stripped of
surrounding white space, and cut to 255 bytes of UTF-8 on a character
boundary; where the text is then empty the name word is 0.

**4.7 A set's rings.** A set's subtunes share one workspace, which has
the largest state block among them (BINARIES.md 3.1). Where a tool writes
the tune files of a set, `ymxr-multi` (11) and a tool of section 7 on a
multi of several tunes (7.3), and `-m` is absent, the writer chooses each
table's ring for the set:

1. It packs each table without copies through each ring 4.2 packs it
   through.
2. For each state block B one of those packings needs, each tune packs
   through the ring whose table is the fewest bytes among those whose state
   block is B or less, the smaller ring of two of the same bytes.
3. It keeps the B whose tables and B come to the fewest bytes, the
   smaller B of two that come to the same.
4. Under `-copies` each table then packs with copies through its ring
   where they pay (4.3).

A set of one tune comes to the ring 4.2 chooses. After the packing
report of each tune (4.5) the report has the heading `the set: N tunes,
the tables T bytes, the state block S bytes`, T the bytes of the DTX3
tables and S the largest state block.

**4.8 The fill.** Two flags fill in claims and restores of the implicit
timers of each tune, those the claim list leaves out (SPEC.md 3.6), and
the tool writes them into the claim list of the tune's bound tune
(BINARIES.md 1.1). The explicit timers keep the entries the list has, at
every flag. A tool reads the table of a tune file of any version, so the
flags fill in a tune file of version 9 to 16:

| flag | each implicit timer |
|---|---|
| absent | claimed at init and released at stop (SPEC.md 4.1, 4.7) |
| `-lazy` | claimed at the end of the call before the first row that runs its effect (SPEC.md 4.1.1), as release 0.26.0 claims it |
| `-restore[G]` | restored at the end of the call of each `Stop` followed by G frames or more before its effect runs again, and of the last `Stop` of a tune that plays once, and claimed again at the end of the call before the row that next runs its effect; claimed first at init, or with `-lazy` as above. G is a whole number of frames, 50 where absent, and 0 reads as 1 |

The tune has the timer of an effect after each call where the timer may
run after it, in the first pass or in a loop, and after each call before a
row that runs the effect. The other calls come in *stretches*, and the
fill returns a stretch to the host: with `-lazy` the stretch before the
first run of the effect; with `-restore` the stretch after the last `Stop`
of a tune that plays once, and a stretch between a `Stop` and the next run
of G frames or more. The tune has the timer in every other stretch. A
stretch ends at the wrap: in a tune that repeats to row RR, a stretch is
within the calls of rows 0 to RR - 1 or within those of rows RR to R - 1,
so every loop performs the same entries. The one of the two that has the
timer after the call of row R - 1 has it after the call of row RR - 1 as
well: the host where the fill returns both stretches through the wrap to
the host, and the tune otherwise.

A claim comes at the last call of the stretch it ends and a restore at the
first call of the stretch it begins, so the host has the timer for the
most frames. The tool places the changes in row order, within a row
effects 0 to 3, after the entries of the explicit timers: where the call
has an entry already, a claim moves one call earlier and a restore one
call later, within its stretch, until it is the only entry of its call,
and a claim moved before row 0 joins the claims at init. Where every call
of the stretch has an entry, the change stays at the call it begins at. A
tune whose list would pass 65,535 entries is the error `the tune claims
and restores a timer N times, and a claim list has 65535 entries`, exit 1.
`-restoreG` with G other than decimal digits, or of more than nine, is a
wrong call, `not a gap of frames: -restoreG` (3.2).

**4.9 `-dtx3`, `-dtx4`, `-dtx5` and `-capT`.** The variant of the tune's
table (SPEC.md 3.3.3). Under `-dtx3`, the default, the table is DTX3: each
live column an ST4 stream (DTX, SPEC.md 2.4). Under `-dtx4` it is DTX4:
each live column a MAAT stream (DTX, SPEC.md 2.5), and `-copies[S]` is
ignored. Under `-dtx5` it is DTX5: each live column a MAAT stream of
format version 3, packed with at most 6 calls open at once, DTX's default,
and the payload's D the most frames any live column opens, 1 to 6 (DTX,
SPEC.md 2.6); `-copies[S]` is ignored. Of the three flags the last one named
applies. T of `-capT`, a decimal integer 0 to 65,535, is the payload's cap
under `-dtx4` and `-dtx5`: a refill of P rows of the first pass reads at
most T tokens, a refill of a replayed pass at most twice T, and the refill
the end of a pass falls inside at most three times T; 0 or `-cap` absent
sets no cap, and under `-dtx3` `-capT` is ignored. The writer chooses
among the rings of 4.2 and 4.7 under each variant, each bound at DTX3's
32,512, by the table and the state block its image defines, which under
DTX5 has a stack a live column more, 4 bytes for each frame of its
depth (DTX, abi.md 3). Under `-dtx4` and `-dtx5` the flags report of
`ym-to-ymxr` (5.3) has the row `-dtxV, the variant`, V 4 or 5, `DTXV,
asked for, without a cap` or `DTXV, asked for, under a cap of T tokens a
refill`, under `-dtx5` followed by `, at most 6 calls open at once`, and
the row `-copies` is `no: DTXV packs a live column with MAAT`, or
`ignored: DTXV packs a live column with MAAT` where `-copies` is named.
Under `-dtx3` with `-capT` named it has the row `-cap`, `ignored: the cap
is DTX4's and DTX5's, and the table is DTX3`, before the row `-copies`.

**4.10 `-periodQ`.** Q is the payload's period multiple, 1, 2 or 4, 1 by
default (DTX, SPEC.md 2.4 to 2.6), under each variant. The table packs at
the least period of Q C rows or more that DTX's packager writes at unit
K: Q C rounded up to a multiple of K (DTX, abi.md 4). The rings of 4.2
and 4.7 are two of those periods and each double of that, to 64 periods,
and a ring `-mN` names is the multiple of that period nearest N. A refill
decodes a period's rows of one column, and a period has a turn for each
of its rows: at Q of 2 or 4 the turns past the live columns are idle,
through a ring Q times as long (performance.md).

---

## 5. ym-to-ymxr

**5.1** The input is a dump; the output the tune file of the tune the two
stages of ymxs.md read and encode from it, padded (4.4) between them and
named by the dump's song name (4.6).

**5.2 The repeat row.** `-r` writes a tune that plays once. `-rRR`
writes one that repeats to row RR; RR above the dump's frame count F is
the error `the repeat row RR is past the dump's F frames`, exit 1, RR
equal to F a tune that plays once, and RR below 0 is read as both flags
absent. With both flags absent the tune repeats to the dump's loop frame;
where that is at or above F the tune plays once and the tool notes `the
dump's loop frame L is past its last frame: the tune plays once`.

**5.3 The report**, in order:

1. The heading `<format>: <title>`, `<format>` the dump's `YM5!` or
   `YM6!`, `<title>` its song name stripped of surrounding white space, or
   `(untitled)` where blank, then ` by <author>` where the author is
   present. Rows: `frames`, `F at H Hz (m:ss)` and `, interleaved` or `,
   a record a frame`; `the loop frame`, `L of the dump's header`;
   `digidrums`, `N of B bytes in all`, where the dump has any.
2. The heading `the flags: <flags>`, the arguments as passed, or `none, so
   the defaults below`. Rows: `-k, the unit`, `K, the default` or `K,
   asked for`; `-period, the multiple`, `Q, the default` or `Q, asked
   for`; `-m, the ring`, `the one the writer chooses, the default`
   or `N bytes, asked for`;
   `-r, the repeat row`, `none, the tune plays once`, `RR, asked for` or
   `RR, the dump's loop frame`; `-copies`, `no, the default: a live column
   packs without copies`, `yes, the opening passes alone, where copies
   pack a live column smaller` or `yes, S seconds of search, which packs
   another parse a run, where copies pack a live column smaller`; under
   `-dtx4` and `-dtx5` the two rows of 4.9 in place of the row `-copies`,
   and under `-dtx3` the row `-cap` of 4.9 before it where `-capT` is
   named.
3. The heading `the effects: E of 4 run, S sources, at most 127`. Rows
   for each kind present: `square waves`, `digidrums`, `sinus SIDs`,
   `buzzers`, the value `N, R rows in all`.
4. The packing report (4.5).

**5.4 The summary line** is `ym-to-ymxr: F frames at H Hz, S sources,
effects <bits>, repeats at row RR: B bytes`, F the dump's frames, S the
sources, `<bits>` the effects-used byte in binary, RR the repeat row after
padding, and `no row` in place of `row RR` for a tune that plays once.

**5.5 Errors.** A dump the reader rejects is its message, exit 1; the
errors of the encoding are those of 7.1.

**5.6 The counted notes**, each where its count is above 0:

| note | counts |
|---|---|
| `N sinus SID frames dropped: the reference player runs an empty handler for them` | frames whose slot flags a sinus SID |
| `N digidrum triggers dropped: the file has no sample at that number` | frames whose slot flags a digidrum past the dump's samples |
| `N effect frames dropped: a tune names at most 127 sources` | frames whose slot names a 128th source |
| `N digidrums stopped at the row the tune repeats to` | drums running when the repeat row is read |
| `N frames on which a drum kept a SID from running on its voice` | frames of YMXS, ym.md 7.3 |

---

## 6. ym-to-ymxs

**6.1** The input is a dump; the output a structure of one tune, its
title the dump's song name, its composer the author, both stripped of
surrounding white space, its writer `ym-to-ymxs`, its rate the dump's,
its rows the dump's frames as ymxs.md reads them, unpadded, each
operation without the fields its timer keeps already (YMXS, ym.md 8.4).
`-r` and `-rRR` are those of 5.2, with the same error, except that RR
below 0 is written as the repeat row, which a tool reading the structure
reports as an error (YMXS, SPEC.md 1.11).

**6.2 The summary line** is `ym-to-ymxs: <format> "<name>", F rows at H
Hz, S sources`, `<name>` the song name stripped. The counted notes of 5.6
follow it. The tool writes the structure before any check of it.

---

## 7. ymxs-to-ymxr, ymxs-to-sndh and ymxs-to-prg

**7.1 Reading a structure.** The input is the files named, else
standard input (3.9). The tool reads each as JSON (YMXS, json.md), every
structure in it one after another, as `ymxs-merge` reads them (YMXS,
doc/tools.md 8.1), and checks each structure: an error of the form or of
the structure (YMXS, doc/tools.md 4) is written as the lines of the check
joined, exit 1, and a text with no structure in it is `this is not JSON:
EOF`, exit 1. The multi read is the tunes of the structures in the order
read, so several files, or several structures concatenated, are one set.
Each tune is then padded (4.4) and encoded (ymxs.md);
a structure this format leaves unencoded is an error, exit 1, with the
row of the structure where it arises, numbered before the padding:

| condition | line |
|---|---|
| the tune starts more than 127 sources | `the tune runs N sources, and a source column numbers 127` |
| the tune has more than 127 transformations a part selects, and a `Start`, or a `Change` on a timer of the tune, maps through one | `the tune maps through N transformations, and a mapping column numbers 127` |
| row N has a count outside 0 to 255 | `row N: a count of C, and the count column reaches 0 to 255` |
| row N performs a `Start`, or a `Change` on a timer of the tune, whose parts have a transformation for the register of value I, before the last value J of the target | `row N: the mapping maps value I of <target>, and a mapping column maps its value J alone` |
| row N performs a `Start` on a target of a sync, or a `Change` of the mapping on a timer of the tune whose target is one, through a transformation | `row N: the mapping maps <target> through a transformation, which this version leaves to a later one (SPEC.md section 8)` |
| row N starts a target of a sync under a cut other than the whole table of its source, or changes the cut of a timer whose last start is on one | `row N: <target> runs under a cut, which this version leaves to a later one (SPEC.md section 8)` |
| row N starts a target of a sync deferred | `row N: <target> starts deferred, which this version leaves to a later one (SPEC.md section 8)` |
| row N starts Timer X on `syncVoiceA` to `syncVoiceC`, targets 28 to 30 (SPEC.md 6, rule 2(k)) | `row N: Timer X starts on <target>, and the player has no routine for targets 28 to 30` |
| row N starts Timer X and writes its control column, and the prescaler the timer keeps after the row has divisor D in the first pass and E in the loop (SPEC.md 6, rule 2(l)) | `row N: Timer X starts at the prescaler the timer keeps, divisor D in the first pass and E in the loop, and the control column of a row has one select` |
| row N starts Timer X and leaves the column of <field> unset, `the target the timer keeps`, `the prescaler the timer keeps`, `the count the timer keeps` or `the transformation the timer keeps for Rn`, A after the row in the first pass and B in the loop, and the player keeps another value there in a pass (SPEC.md 6, rule 2(l)) | `row N: Timer X starts with <field>, A in the first pass and B in the loop, and the player keeps another where the row leaves its column unset` |
| voice V, which a frame or a tick syncs, has the sync length A after row N in the first pass and B in the loop (SPEC.md 1.12.2) | `row N: voice V has a sync length of A in the first pass and of B in the loop, and a row has one sync length column a voice` |
| row N changes the mapping on Timer X, whose effect may run on <targets>, to parts of two numbers for their last registers, or to a part for the last register of one alone (SPEC.md 6, rule 2(g)) | `row N: Timer X changes the parts of an effect on <targets> to other parts for their last values, and a mapping column is one number a row` |
| row N changes the rate on Timer X and writes its control column, and the timer runs in one pass and is idle in the other (SPEC.md 6, rule 4(e)) | `row N: Timer X changes the rate of an effect that runs in one pass and is idle in the other, and a select written to an idle timer starts it` |
| row N changes the rate on Timer X without a prescaler and writes its control column, and the select it counts at is open (SPEC.md 6, rule 4(e)) | `row N: Timer X changes the effect at the prescaler it counts at, which the rows leave open, and the control column of a row has one select` |
| row N changes the rate on Timer X with `timerReset` and without a count, and the count it counts at is open (SPEC.md 6, rule 4(e)) | `row N: Timer X changes the effect with timerReset at the count it counts at, which the rows leave open, and bit 6 of the control column writes the kept count` |
| a source runs on two targets whose markers are in different columns | `the source <source> runs on targets that mark column A and column B, and a source has one marker column (SPEC.md rule 2(d))` |
| a source runs on `setR7` and on `setR0`, `setR2`, `setR4`, `setR11` or `setR12` | `the source <source> runs on setR7 and on <target>, and every row of a source on setR7 has bits 7 and 6 set (SPEC.md rule 2(f))` |
| a marked source has a value past 127 in its marker's column | `the source <source> has the value V in row R of column C, and bit 7 of the marker's column is the marker` |
| a source a `Start` on `setR7` maps through a transformation has a key past 63 | `the source <source> has the key K in row R on setR7, and a key on setR7 is 0 to 63` |
| a source has a value past 255 | `the source <source> has the value V in row R of column C, and a column is one byte` |

Transformation lookups are optional. A row selecting one produces version
10; identity-only tunes remain version 9 (SPEC.md 3.3.5). Only the last
target value can use a lookup. [writing.md](writing.md) 5.7 covers sample
volume, fades and key encoding; [ymxs.md](ymxs.md) covers conversion.

**7.2 The warnings.** After the check and before the report, each
finding of YMXS's check of the writing rules (YMXS, SPEC.md 6.3) is a
line `<tool>: warning: <finding>`, with `tune N: ` between `warning: `
and the finding where the multi has more than one tune. `-silent` leaves
them. After the report `ymxs-to-sndh` and `ymxs-to-prg` write the warning
of the load (12.6), and on a buffered core the warning of the ticks
(12.5, 13.1). A start is written with bit 5 of its control column where
the structure sets `placeReset` (ymxs.md): a start with it clear leaves
the place at its number modulo the row count of the source it starts
(SPEC.md 1.8.4).

**7.3 The tune file** of a tune is named by the tune's title (4.6). The
report per tune: the packing report (4.5), then the row `<title>`,
`(untitled)` where blank, with the value
`R rows at H Hz, S sources: B bytes`, R the row count before padding. A
multi of several tunes is a set, and without `-m` its rings are chosen for
it (4.7): every tune is packed before the first tune's report, and the set's
heading follows the last.

**7.4 `ymxs-to-ymxr`.** The flags are `-kK`, `-mN`, `-copies[S]` and
`-perf`, which writes the bar column in each tune file (SPEC.md 1.13). A
multi of one tune writes that tune file and omits the summary line. A
multi of several writes a multi file (BINARIES.md 0) of the tune files in
the multi's order, each named by its title, `(untitled)` where blank; the
summary line is `ymxs-to-ymxr: N tunes in a multi file, B bytes`, and a
multi of 100 tunes or more is the error of 11.2, exit 1.

**7.5 `ymxs-to-sndh`.** The flags are those of 7.4 and `-tTITLE`,
`-cCOMPOSER`, `-wWRITER`, `-raster`, `-lean`, `-pcrel`, `-abs`,
`-callbacks`, `-buffered`, `-lazy` and `-restore[G]` (4.8), `-vbl`, `-tc`
and `-carried`, which writes the full core as 12.1 defines. The output is
the SNDH file of section 12 around the tune files of 7.3, one subtune a
tune in the multi's order, with: the title `-tTITLE`, or the first tune's
title, `(untitled)` where blank; the composer `-cCOMPOSER`, or the first
tune's where present after stripping; the converter `-wWRITER`, or the
first tune's writer where present after stripping, the default of 12.1
where both are blank; the subtune names the titles, `(untitled)` where
blank, where the multi has more than one tune. The errors of 12.2 are exit
1. The report is that of 7.3 alone; the tool omits a summary line.

**7.6 `ymxs-to-prg`.** The flags are those of 7.5, `-rROWS`, ROWS the rows
the program plays, 0 by default, and `-pal` and `-fill[N]` as 13.1 defines
them; under `-perf` the program paints the bands of 13.1. The output is
the program of section 13 around the SNDH file of 7.5; the errors of 13.2
are exit 1. The report is that of 7.3 and the row `the program`, `B bytes,
until a key stops it` for ROWS 0 and `B bytes, ROWS rows` otherwise; the
tool omits a summary line.

---

## 8. ymxr-check

**8.1** The input is a dump or a tune file on standard input, or the
files the arguments name, and for a directory named every file directly
under it whose name ends `.ym` or `.ymxr` in either case, in name order.
A file whose first four bytes are `YMXR` is read as a tune file (8.7),
and every other file as a dump. The flags are those of `ym-to-ymxr`; a
dump is converted at them and the conversion replayed against the dump
(8.3).

**8.2 The verdict** of a dump is written on standard output: `<name>:
replays to its dump`, or `<name>:` and one line of 8.3 under it, each
two spaces in; `<name>` is `standard input` or the file's name. A file
that is neither a dump after unpacking nor a tune file is `<name>:
neither a YM3!/YM3b/YM5!/YM6! dump nor a tune file`.

**8.3 The check** converts the dump as `ym-to-ymxr` does, reads the tune
file back, and steps a model of SPEC.md 4 through one pass and one loop
of its table, R + R - RR frames, or R + 1 where the tune plays once,
each row against the dump's frame it was read from; a row of the
padding (4.4) is checked by the two `a row that sets no column` lines
alone. Where any of the first six lines arises the check ends with them;
otherwise the per-frame lines follow, the check ending at the first
frame after which the lines number 20 or more. The lines, in order:

| line | condition |
|---|---|
| `the frame rate is H, not P` | the file's rate H differs from the dump's P |
| `the table has R rows, not N` | the file's row count differs from the padded row count N |
| `the table repeats at RR, not X` | the file's repeat row differs from the padded one X |
| `the file has N sources, not M` | the file's source count differs from the conversion's M |
| `source N is C columns of R rows, not one of W` | source N's table is another shape than one column of W rows |
| `source N row R is a marker`, `source N row R is not the marker` | bit 7 of row R differs from the marker's place, the last row |
| `r: a row that sets no column wrote Rc`, `r: a row that sets no column wrote R13` | row r of the padding writes a register |
| `f: effect i runs source S under a drum on its voice` | at frame f the model runs a SID where the dump's other slot runs a drum on that voice (YMXS, ym.md 7.3) |
| `f: effect i runs no source where the dump flags kind K` | the dump flags an effect on slot i and the model's effect i is idle |
| `f: effect i runs source S (kind K value V) on Rt at sel/cnt, not source N (kind K2 value V2) on Rt2 at sel2/cnt2` | the model's effect differs from the dump's slot in source, target, select or count |
| `f: the drum is not started` | the dump flags a drum on slot i and row f leaves the source column of effect i unset |
| `f: effect i runs source S where the dump flags no effect` | the model's effect i runs where the dump's slot i is empty, a drum within its F frames (below) excepted |
| `f: Rc's column is set to V while an effect runs on it` | row f sets a volume register an effect runs on (SPEC.md 6, rule 1) |
| `f: Rc is V, not W` | the model's register c differs from the dump's, R7 with `$09` shifted by the voice ORed in while a drum runs there |
| `f: R13 written V, the dump writes W`, with `not written` and `does not write` for either side absent | the model's write of R13 differs from the dump's |

A drum runs from its start frame for the F frames YMXS, ym.md 7.4 step 4
reckons.

**8.4 A file that fails to read** is a verdict of one line: `unreadable:
<message>`, `the archive does not unpack: <message>`, or `the converter
fails on it: <message>` for a dump the converter rejects. A flag
outside the converter's is that verdict with the message `not a flag of
the tool: X`, exit 1, in place of the wrong call of 3.2 (19.5).

**8.5 Several files.** The report is the heading `N files to read`,
then `, at <flags>` where flags were passed; the progress lines `read`
(1.8); the verdicts in the order the arguments name the files, a
directory's `.ym` and `.ymxr` files sorted by name within it; and on
standard output after them `N dumps, M wrong`, then `, T tune files, U
wrong` where T is above 0, then `, K files neither a dump nor a tune
file` where K is above 0. The Java tree reads the files in parallel, the
Go tree in order; the verdicts are in that order in both.

**8.6 The exit** is 0 where every dump replays and every tune file
follows rule 3, 1 where any dump fails, any tune file has a line of 8.7,
or standard input is neither, and 2 where a directory fails to list or,
in the Go tree, a named file fails to stat (19.5).

**8.7 A tune file** is read as SPEC.md 3.3 defines, and its rows as SPEC.md
6.4 defines: its verdict is `<name>: every start follows rule 3`, or
`<name>:` and a line under it for each start that names a source past the
file's, in row order, whose rows are unknown. A start that leaves bit 5 of
the control column at 0 leaves the place at its number modulo the row
count of the source it starts (SPEC.md 1.8.4), so every other start reads
a row of its source. Where the file has mapping columns a line is also
each row whose mapping column numbers a transformation past the file's,
and each stop that sets the mapping column; in version 11 each row whose
cut column numbers a cut past the file's, each stop that sets the cut
column, and each start or recut under a cut that ends past the last row of
the source it runs (SPEC.md 6.4). A tune file that fails to read is the
line `the tune file does not read: <message>`, the message a line of
SPEC.md 3.3.4. The lines, `r` the row, `i` the effect, `S` the source and
`N` the transformation or the cut, `U` the cut count, `s` and `R` a source
and its rows, and `G` and `L` the rows of cut N:

| line | condition |
|---|---|
| `r: effect i starts source S, and the file has K sources` | S is past the file's source count (SPEC.md 8.5) |
| `r: effect i stops and sets its mapping column, and a stop leaves the mapping as it is` | row r stops effect i and sets its mapping column (SPEC.md 6, rule 3(c)) |
| `r: effect i maps through transformation N, and the file has T transformations` | otherwise, N is past the file's transformation count T (SPEC.md 6, rule 2(b)) |
| `r: effect i stops and sets its cut column, and a stop leaves the cut as it is` | row r stops effect i and sets its cut column (SPEC.md 6, rule 3(c)) |
| `r: effect i runs under cut N, and the file has U cuts` | otherwise, N is past the file's cut count U (SPEC.md 6, rule 2(b)) |
| `r: effect i runs source s of R rows under cut N, rows G to L` | otherwise, row r starts source s on effect i, or recuts it with s the source last started on it, and the kept cut N ends at row L, R or above (SPEC.md 6, rule 2(i)) |

---

## 9. ymxr-trace and ymxr-layout

**9.1** The input is a tune file; the output its record (SPEC.md 7):
the first line, then one entry a frame for ROWS frames, `-rROWS`, or by
default R + R - RR frames for a tune that repeats and R + 1 for one that
plays once, the entry `{"result":-1}` ending the record where the tune
ends before ROWS frames (SPEC.md 7).

**9.2 The report** is the heading `the tune file: B bytes` and the rows
`the table`, `R rows of C columns, repeating at row RR`, C 30, 34 or 38;
`the frame rate`, `H Hz`; `the sources`, `S`; `the rows to record`, `one
pass and the loop once` or ROWS. For a file the reader rejects the heading
is `the tune file: B bytes, which this reader does not read: <message>`.
The summary line is `ymxr-trace: B bytes of rows`.

**9.3 Errors.** A multi file is `this is a multi file of several tunes,
and a record is of one tune`, exit 1. A file the reader rejects (SPEC.md
3.3, R6.1) is `no record: this reader does not read the file`, exit 1,
after the report.

**9.4** The conformance kit's references are this tool's output
([conformance/README.md](conformance/README.md)).

**9.5 `ymxr-layout`.** The input is a file of BINARIES.md 0, 1, 3 or 4,
a multi file, a bound tune, an SNDH file or a TOS program; the output is
its record (BINARIES.md 6), one line of JSON a part: the tags and their
values, the core's descriptor, the subtune table, each bound tune with its
sources, the images, the cut index of a bound tune of version 11, the
transformation block of a bound tune written alone that maps a value, and
the workspace, and of a program the PRG header, the stub's descriptor and
where the SNDH file begins. The tool reads a file, so `-silent` is its one
flag.

**9.6 The report** is the heading `the file: B bytes, kind K`, K one of
`multi`, `bound`, `sndh` and `program`, and a row for each part the
record has one or more of: `the tags`, `the tunes`, `the sources` and
`the images`, each the lines of that part and named in the singular
where it counts one. The summary line is `ymxr-layout: N lines`.

**9.7 Errors.** A file of no kind of 6.1 is `not a file BINARIES.md
defines: no YMXM, YMXB, $601A or SNDH`, exit 1; a file whose record runs
past its end is `the record runs past the file's B bytes`, exit 1.

**9.8** The binaries kit's references are this tool's output
([conformance-binaries/README.md](conformance-binaries/README.md)).

---

## 10. ymxr-bind

**10.1** The input is a tune file; the output its bound tune (BINARIES.md
1), with the claim list of the tune file, and the claims and restores of
its implicit timers `-lazy` and `-restore[G]` fill in (4.8).

**10.2 The report:** the heading `the tune file: B bytes` with the rows
`the table`, `the frame rate` and `the sources` of 9.2; the heading
`bound: DTX's reader for the table in place of the table` with the rows
`the reader's image`, `at A, B bytes`, A the image's offset in the bound
tune and B its bytes to the transformation block, or to the bound tune's
end where it has none; `the source tables`, `N of B bytes`, B the bytes
from source 1 to the image, where the tune has sources; `the
transformations`, `at A, T of B bytes`, T the transformation count and B
the bytes from A to the bound tune's end, the block and its pad, for a
tune file that maps a value; `the claim list`, `at A, N entries`, A its
offset in the bound tune, with `, the claims at init of effect E`, or
`effects E, F` for several, where the list claims a timer at init, for a
bound tune with a claim list; `the state block`, `B bytes, which the host
finds the workspace for`; `in all`, `B bytes, D over the tune file`, D the
bound tune's bytes less the tune file's. The summary line is `ymxr-bind: B
bytes`.

**10.3 Errors.** A multi file is `this is a multi file of several tunes,
and a bound tune is one tune: ymxr-sndh reads a multi file`, exit 1; a
file the reader rejects is its message, exit 1.

---

## 11. ymxr-multi

**11.1** The arguments name tune files, one subtune each in the order
named, `-nNAME` flags, the i-th naming the i-th file, and the packer's
`-mN` and `-copies[S]` (4.2, 4.3); the output is the multi file
(BINARIES.md 0), version 11 where a tune file of it is version 11, 10
where one is version 10 and none 11, and 9 otherwise, a tune file of
version 12 counted at the version it binds at: 11 where a row cuts a
source, 10 where a row maps a value, and 9 otherwise (BINARIES.md 1.2).
Each table is unpacked and packed again at the unit its tune file packs
at: through the rings chosen for the set (4.7) where `-m` is absent, and
through the ring `-mN` names as 4.2 reads it otherwise. Every other part
of a tune file is as the file has it. A tune is named by its `-nNAME`,
else by the name its tune file records (SPEC.md 3.3), else by the stem of
its file name: the name after the last `/`, up to its last `.`.

**11.2 Errors.** A file that fails to read is `cannot read F: <message>`,
exit 2; a file the reader rejects (writing.md 7) is its message, exit 1; a
hundred tune files or more is `N tunes, and a multi file has 99 at most`,
exit 1, before a table is packed.

**11.3 The report** is each tune's packing report (4.5), in the order named,
then the set's heading of 4.7. The summary lines are
`ymxr-multi: <name>: B bytes` for each tune, then
`ymxr-multi: N tunes, B bytes`.

**11.4 Reading a multi file.** A file of 8 bytes or more beginning `YMXM`
is read as a multi file (BINARIES.md 0), and a tool that reads one
rejects, with the line, exit 1: a version word of 3 to 6, `version V has
DTX2 tables, and this reads 7, 8, 9, 10 or 11: write the tunes again with
ym-to-ymxr or ymxs-to-ymxr`; any other version word but 7 to 11, `version
V is not 7, 8, 9, 10 or 11`; a count outside 1 to 99, `N tunes, and a
multi file has 1 to 99`; an index past the file's end, `the entries of N
tunes end past the file's B bytes`; an entry outside the file, `tune N is
at A for B bytes, and the file has F`, A its offset.

---

## 12. ymxr-sndh

**12.1** The input is the files named, else one file on standard input
(3.9): a tune file, one subtune, or a multi file, its tunes the subtunes
in order, each named by the name the multi file records. A tune file named
is named by the name it records, else by the stem of its file name, as
`ymxr-multi` names it (11.1), and a tune file on standard input by the
empty name. The subtunes of several files come in the order named, each as
its file has it. The output is the SNDH file of BINARIES.md 3 around the
core the switches select: `-raster` the core with the raster monitor in;
`-lean` the core whose ticks omit the interrupt-level drop and the
end-of-interrupt write (performance.md); `-pcrel` the core whose ticks
read a row through the program counter and `-abs` the core whose ticks
read an absolute address (BINARIES.md 5.5); `-callbacks` the twin with
callbacks (BINARIES.md 2.11); `-buffered` the twin with the ring
(BINARIES.md 2.12); and several together the core that is those. On the
buffered core the advance runs each frame of each subtune, and the play
call runs its slot (BINARIES.md 2.12; performance.md). `-lazy` and
`-restore[G]` fill in the claims and restores of the implicit timers of
each subtune (4.8). Where neither `-pcrel` nor `-abs` is passed the tool
reads the file's last bound tune against the core's first byte plus its
field at 26, where its handlers begin (BINARIES.md 2.2): within 32,767
bytes it writes the core that reads through the program counter, and
further off the core that reads an address. Deferred-start support is
selected when any subtune sets effects bit 4; lookup support is selected
when any subtune sets bit 5. Other files use the smaller cores without
those features (BINARIES.md 2.1). The tool links the core for the set by
default, keeping the blocks the subtunes use (LINKER.md). `-carried`
writes the full core selected by the switches. All three writers accept
the former `-link` flag. `-carried` selects the full core when both flags
are passed. On a core with the lookup the tool reserves the page area
right after the core, the largest a subtune's list needs within the reach
of the core's first handler: a table of T bytes for each effect and form
of the list, T the transformations, 256 bytes for each page it fills and
for each page of the fallbacks of the effects whose pages pass the reach,
and 255 more; and patches the core's field at 36 with its offset
(BINARIES.md 3.1, 5.6). The clock defaults to Timer C where the tunes
leave it free. `-vbl` or `-tc` selects the clock explicitly. On a set of
several subtunes, `-vbl` requires every subtune to play at 50 Hz. A set
with another rate needs Timer C free for playback. A mixed-rate set uses
one Timer C callback rate and advances each subtune at its recorded rate
(BINARIES.md 3.4). `-vbl` and `-tc` together are `-vbl and -tc name two
clocks`, exit 2. A single tune or all-50 Hz set that claims Timer C names
the VBL. With `-tc` it reports the error of 12.2. The title is `-tTITLE`,
else the first name, `(untitled)` where the name is blank; the composer
`-cCOMPOSER`, or absent; the converter `-wWRITER`, or `YMXR (ym-to-ymxr)`
where it is absent or blank. In the tags (BINARIES.md 3) each text is
reduced to its characters $20 to $7E; the report of 12.4 prints the text
as passed.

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
| `-pcrel` was passed, the core's field at 26 is 0, and the last bound tune ends B bytes past the core's first byte, B above 32,767; the tool that was passed neither switch writes the other core instead (12.1) | `the tunes end B bytes past the core's first byte, and a tick that reads a row through the program counter reaches 32767` |
| `-pcrel` was passed, the core's field at 26 is F, above 0, and the last bound tune ends B bytes past the core's first byte plus F, B above 32,767; the tool that was passed neither switch writes the other core instead (12.1) | `the tunes end B bytes past the core's first handler, at F, and a tick that reads a row through the program counter reaches 32767` |
| the core has the lookup in, its field at 26 is F, and a subtune's list needs a page area whose tables and fallbacks alone end B bytes past the core's first byte plus F, past the reach (BINARIES.md 5.6) | `the page area ends B bytes past the core's first handler, at F, and a tick's page read reaches 32767` |
| `-buffered` and `-lean` were passed | `-buffered is built without the lean ticks: -lean names another core` |

**12.3 The core's descriptor** (BINARIES.md 2) is checked before the
combine: `not an SNDH core: no YMXS at 12`; `the core's descriptor is
version V, and this writes 1`; `the core reads bound tunes to version V,
and this binds at W`, W the version the tune binds at; `the core's flags
at 22 read F, and the raster monitor asked for needs bit 0 set`; `... the
lean tick asked for needs bit 1 set`, `... the row read through the
program counter asked for needs bit 2 set`, `... a subtune that defers a
start needs bit 3 set`, `... a subtune that maps a value, cuts a source or
copies from frame needs bit 4 set`, `... the callbacks asked for need
bit 6 set`, or `... the ring asked for needs bit 7 set`.

**12.4 The report:** the heading `the core: <file>, B bytes` under
`-carried`, and `the core: <file> linked for the set, B bytes of C` and
then `, the blocks left out: <blocks>` or `, every block kept`, C the
bytes of the core as carried, with the row `the switches`, of `-raster,
the raster monitor in` and `-lean, ticks that neither drop the interrupt
level nor write an end of interrupt` where those were passed, and then one
of `ticks that read a row through the program counter`, `-abs, ticks that
read a row through an absolute address` where that was passed, and `ticks
that read a row through an absolute address: the tunes end past the 32767
bytes a displacement reaches` where the tool chose it (12.1), `the
deferred start in: a subtune defers a start` where the core has it, and
`the lookup in: a subtune maps a value, cuts a source or copies from
frame` where the core has it, `-callbacks, the room after each handler's
rte for a jmp to a host's callback` where the core has it, `-buffered, the
ring the advance fills ahead of play, slots of B bytes at most`, B the
core's `FRAME_MAX`, where the core has it, `-lazy, each implicit timer
claimed at the first row that runs its effect` where that was passed, and
`-restoreG, each implicit timer restored at a Stop followed by G frames or
more before its effect runs again` where `-restore[G]` was passed, G its
gap, `1 frame` for G 1, joined by `; `; the heading `the tags: TITL
<title>`, then `, COMM <composer>` where present, `, CONV <converter>`, `,
<clock><rate>` and `, FLAG ~<letters>`, then `, !#SN with N names` for
several subtunes; a row a subtune, its name or `the tune`, `B bytes bound
to B2, its table in image I`, B the tune file's bytes, B2 the bound
tune's, I the number of its image from 1, and on a buffered core `, G X
MFP cycles` after it, X the subtune's G (BINARIES.md 4.11); the heading
`the images: N images of B bytes, DTX's reader once a set of tunes that
share one` with a row an image, `image I`, `<shape>, N tunes`, the shape
`DTX3 at unit K, values of W`, W the width of a value in bytes, and `DTX3
at unit K, C columns, values of W` for a table of C columns, 34 or 38,
with `, period multiple Q` before `, values` for a table of a period
multiple Q of 2 or 4 (BINARIES.md 1.4); the heading `the file: B bytes,
the core C, the images I, the tunes T, the workspace and the rest W`, C,
I, T and W the bytes of the core, the images, the bound tunes, and the
remainder. The summary line is `ymxr-sndh: B bytes, N subtunes`.

**12.5 The warning of the ticks.** On a buffered core the tool plays each
subtune, its claims filled in as the file has them, on a model of the
ticks without a 68000 (buffered.md): the timers of the plain player, tick
by tick as SPEC.md 4 and 5.1 define them, against the buffered core's
model of the ticks on the core the file has, linked or carried. Each
timer counts in MFP cycles; the play calls are L apart, the first at 0,
and a tick at the instant of a play call comes after it. The host of an
SNDH file writes L, and the model's L is L0, 2,457,600 MFP cycles over
the subtune's rate, that of a host that writes 0 (BINARIES.md 2.12). The
model plays 3,000 frames, or the first pass and one pass of the loop
where those are more. A read is the first access of a frame's code to the
select of an effect whose timer the subtune has claimed, where that
access reads the select before the frame's play call; the model answers
the read otherwise where the select it reads and the timer's control
register differ in whether the timer counts. A recut's read of a select
other than 0 of a start the model has not read is left out, and the
frame's next access is then its first: the recut joins the list, whose
code reads the timer at play, or the list resolves first (buffered.md).
Each subtune with such reads is a line on standard error after the report
and before the summary line, `<tool>: warning: the buffered core's model
of the ticks answers reads of a select otherwise than the timer:
<timers>`, with `tune N: ` before `the` where the file has several
subtunes: <timers> is `Timer X in <frames>` for each timer with such
reads, A, D, B and C in that order, joined by `; `, and <frames> is
`frame F` for one frame and otherwise `frames F1, F2 and F3`, the first
five and then `and N more`, the frames numbered from 0. `-silent` leaves
the lines. The file and the exit are those without the warning. The 68000
rig's `-ticked` run without `-hostc` and `-near` (17.1) reports the same
reads at the same L.

**12.6 The warning of the load.** On every core the tool plays each
subtune on the plain player's timers of 12.5, over the same frames at the
same L, and adds the cycles of each tick of a frame on the ST, by the
kind of its handler, its transformation and its sync length, on the core
the file has (performance.md, The cycles of a tick on the ST). A frame is
L x 8,021,247 / 2,457,600 cycles of an 8 MHz ST, rounded down. Each
subtune with a frame whose ticks leave the play call less than 6,656 of
them, the most a play call costs (requirements.md R4.5), is a line on
standard error after the report and before the lines of 12.5, `<tool>:
warning: the ticks use up to P% of the cycles of an 8 MHz ST and leave
the play call less than 6656 cycles in <frames>`, with `tune N: ` before
`the` where the file has several subtunes: P is the largest share of a
frame, rounded to the nearest whole number, and <frames> is that of 12.5.
The row after such a frame can come late; where the ticks need every
cycle of one frame after another the play call never ends, and the
supervisor stack overflows on a core whose ticks drop the level.
`-silent` leaves the lines. The file and the exit are those without the
warning: the file plays on a faster machine.

---

## 13. ymxr-prg

**13.1** The input is the files named, else standard input (3.9). One file
whose first four bytes are other than `YMXR` and `YMXM` is an SNDH file of
section 12. Tune files and multi files, and every file where several are
named, are linked into an SNDH file as `ymxr-sndh` links them (12.1), at
the flags of `ymxr-sndh` the call has, its report before this tool's; a
flag of `ymxr-sndh` beside an SNDH file is a wrong call (3.2). The output
is the program of BINARIES.md 4 around the SNDH file: the stub patched
with the subtune count, the rate of the clock tag and the FLAG letters
read from the tags, ROWS from `-rROWS`, 0 by default, and the core's
offset. The program plays the rows at the rate of the clock tag on every
display (BINARIES.md 4.3). A set at another rate than 50 Hz plays from the
*frame timer*, Timer C, and Timer D where the FLAG letters have `c`. A set
at 50 Hz plays from Timer C where it leaves that timer free, and otherwise
from the VBL on a colour display at 50 Hz and from the frame timer on
another, read at each start (BINARIES.md 4.7). `-tc` names Timer C, and
`-pal` the VBL or the frame timer as the display is. `-vbl` names the VBL
alone, as a clock tag of `!V` does where Timer C is free: on another
display than colour at 50 Hz the program prints `This tune needs a 50 Hz
colour display` and ends at a key, and so does a set that claims Timers C
and D. Two or three of `-vbl`, `-tc` and `-pal` together are exit 2, with
the line `X and Y name two clocks`, X and Y the first two of them in that
order. `-perf` plays from the VBL alone and paints each play call red and
the cycles of the ticks of its frame yellow after it, from the bar column
of each subtune, 0 lines where a subtune has none (BINARIES.md 4.12). It
plays ROWS rows and stops, the rows of every subtune counted, or plays on
until SPACE or ESC for ROWS 0; lists the subtunes; selects one on LEFT,
RIGHT, UP, DOWN or a typed number, whose second digit comes within half a
second of the first; and starts the next subtune where a subtune that
plays once has ended. `-vbl` and `-pal` each require every subtune to play
at 50 Hz, a single tune's included. A mixed-rate program runs from Timer C
and counts rows played toward `-rROWS`. Timer C callbacks with no row
leave the count as it is. On a file of a buffered core the tool sets bit 3
of the flags word, the stub's field at 30 to the ring's bytes, the
program's BSS to those bytes and 2, and the program's data to G of each
subtune (BINARIES.md 4.11): each start and the key loop fill the ring
through the advance of the core. The ring is 4 frames ahead, 5 slots of S,
the largest slot of the file's subtunes (BINARIES.md 2.12), where the call
has no `-fill`, or `-fill` alone; `-fillN` sets a ring of N bytes, and
`-fillNf` a ring N frames ahead, N + 1 slots of S. On a stub of one rate
the tool writes the MFP cycles of a frame of the timer at 34 (BINARIES.md
4.10). On tune files and multi files `-fill[N]` selects the buffered core
as `-buffered` does; an SNDH file needs one. `-fill` with a number that is
not one, or below 1, is exit 2: `-fill reads a number of bytes: F` and
`-fill reads a number of bytes, 1 or more: F`, F the flag, and `frames`
for `bytes` in the form with `f`. A ring N frames ahead over 32,766 bytes
is exit 1: `-fillNf: N frames ahead are N + 1 slots of M bytes, B bytes,
and a ring is 32766 at most: K frames`, M that S and K the most frames. On
tune files and multi files the warning of 12.5 is at the L the stub writes
(BINARIES.md 4.11): the VBL's, 49,100.24 MFP cycles, where bit 1 of the
flags word is set; the frame timer's where a program of one rate plays
from it; L0 of each subtune's rate in a mixed-rate program; and both of
the first two where bit 2 is set, a subtune's frames those at either. The
warning of 12.6 is at the same L, at the shorter of the two where bit 2 is
set. On an SNDH file the two warnings are at the same L, its subtunes read
from the file. The model is that of the cores of this version, and a core
with other bytes than the carried one is read as linked for the file's
subtunes. The tool leaves the warnings out where a subtune of the file is
outside the layout of BINARIES.md 1.2.

**13.2 Errors**, each exit 1: those of 12.2 where the tool links the SNDH
file; the lines of BINARIES.md 4's tag reader for a file outside the
layout (`not an SNDH file: no SNDH at 12`, `the SNDH file's tags have no
'##' subtune count`, `the SNDH file's tags have no TC or !V rate`, `the
SNDH file's FRMS tag at A comes before the '##' count that sizes it`, the
same with `TIME` and with `!#SN`, `the SNDH file's tag X at A is not one
this reads`, `not an SNDH file: no HDNS ends its tags`, `the SNDH file has
no core: no YMXS past its tags`, `the core begins at C, and the entry
triple reaches R`, `the core begins at C and the file ends B bytes on,
short of the core's descriptor, 36 bytes`); `rows N does not fit a long`
for ROWS outside 0 to 4,294,967,295; `the set claims Timers C and D at H
Hz: the program's VBL is a 50 Hz clock, so this set needs a separate host`
where the FLAG letters have `c` and `d` and the rate is other than 50;
`-perf paints the play call from the VBL, and every subtune plays at 50 Hz
there` where `-perf` is passed and the rate is other than 50; `-perf
paints the play call from the VBL, and X names another clock` where
`-perf` is passed with X, `-pal` or `-tc`; and on a file with a subtune at
a rate other than 50 Hz, a mixed-rate file included, `-vbl requires every
subtune to play at 50 Hz`, or the same line with `-pal`. The tool reports
`the set claims Timer C and the clock asked for is Timer C: the player's
handler has that timer` where `-tc` is passed and the FLAG letters have
`c`; and the lines of BINARIES.md 4.11 for the ring.

**13.3 The report:** the heading `the SNDH file: B bytes, N subtunes at H
Hz, FLAG <letters>`; the heading `the stub: B bytes, patched` with the
rows `the subtunes`, N; `the rows to play`, `0, until a key stops it` or
ROWS; `it plays from`, one of `Timer C, T ticks a second and a row every
K`, or `Timer D` in place of `Timer C` as the frame timer is, T the stub's
field at 28 and K T divided by the rate (BINARIES.md 4.10), the same with
`, asked for` after it where `-tc` named the clock, the same after `the
VBL on a 50 Hz colour display, otherwise ` where bit 2 is set, and where
bit 1 is set `the VBL on a 50 Hz colour display alone, ` and one of
`-perf`, `asked for`, `the file's clock tag` and `the set claims Timers C
and D`; `the key loop`, `fills a ring of B bytes, N slots of M, K frames
ahead, through the advance of the buffered core`, M the largest slot of
the file's subtunes (13.1), where bit 3 is set, and then `the frame`, `L
MFP cycles`, L the field at 34, from the frame timer, `49,100.24 MFP
cycles` from the VBL, and `49,100.24 MFP cycles from the VBL, L from Timer
C` where bit 2 is set, with the frame timer in place of Timer C, in a
program of one rate, and `G of the subtunes`, `G1, G2 MFP cycles`, the
words of the data in order; `the screen`, `cleared before the banner`; the
heading `the program: B bytes`. The summary line is `ymxr-prg: B bytes,
until a key stops it` or `ymxr-prg: B bytes, ROWS rows`.

---

## 14. The pipe

**14.1** The output of one tool is the input of the next; README.md,
Converting and playing, lists the calls. Every conversion passes through
the structure (ymxs.md), and `ym-to-ymxr` writes the bytes `ym-to-ymxs
| ymxs-to-ymxr` writes.

**14.2** A tool that ends with an error leaves standard output empty, so
the next tool reads an empty input and reports the error of its format.
The exit code of a pipe is the shell's.

**14.3** `bin/ymxr-set` runs these calls over a set of dumps and writes
the program on standard output (16.6).

---

## 15. The player

**15.1** `68k/YMXR.S`, assembled with `rmac -m68000 -fr -i68k`, is the
player. It includes the files under `68k/player`, which rmac finds
through `-i68k`. Its first three longs are `bra.w` to the calls, and the
SNDH core (BINARIES.md 2) and the rigs call them.

| offset | call | in | out |
|---|---|---|---|
| 0 | `YMXR_init` | `a0` the bound tune (BINARIES.md 1), on an even address; `a1` the workspace, on a long | `d0` 0, or -1 for a bound tune of another magic or version, whose image's variant byte is other than 2, or with a source past the handlers' reach (BINARIES.md 1.5) |
| 4 | `YMXR_play` | `a0` the workspace | `d0` 0, or -1 where the tune has played its last row and plays once; that call leaves every register as it is |
| 8 | `YMXR_stop` | `a0` the workspace | - |

**15.2** Every call clobbers `d0` to `d5` and `a0` to `a5`, and leaves
`d6`, `d7` and `a6` as they were. `YMXR_play` runs in supervisor mode at
any interrupt level. `YMXR_init` reads the first row and claims each timer
of the effects-used byte at level 7; a call writes the row the call
before it read, then reads the next.

**15.3 The workspace** is `YMXR_FIXED`, 2,120 bytes, then the state
block of the bound tune's image, whose length the bound tune records at
offset 12 (BINARIES.md 1); a host allocates the sum, on a long.

**15.4 `YMXR_stop`** releases each claimed timer: stopped, its interrupt
disabled and masked, its pending bit cleared; then writes R8, R9 and R10
to 0, R13 down to R0 to 0, and R7 to `$FF`; and restores the MFP's
vector register where the build defines `YMXR_AEOI` as 1.

**15.5** The player leaves every vector, timer control register and
interrupt enable for the host to keep and restore, and leaves a timer the
tune leaves unused alone; BINARIES.md 5 defines the host's side, and the
SNDH core performs it.

---

## 16. The scripts

**16.1 `ym/play.sh [options] tune [more ...] [out.wav]`** converts,
combines and runs under Hatari with the emulator's sound on. The first
name is a dump or a tune file; a later name ending `.ym` or `.ymxr` in
either case is another, one subtune each in the order named, each named by
its file; any other name records the run instead: Hatari writes an AVI,
`ym/avi.py` reads its sound out as that WAV and its last frame as a PNG of
the same stem. The options `-kK`, `-mN`, `-rRR`, `-r`, `-copies[S]` reach
`ym-to-ymxr`, and with a tune file among the names are the error
`ym/play.sh: <name> is a tune file, and -k, -m and -r pack one`, exit 2;
where several names are a set, `-mN` reaches `ymxr-multi` beside
`ym-to-ymxr`, and `-copies[S]` reaches `ymxr-multi` in place of it;
`-tTITLE` and `-cCOMPOSER`, `-raster`, `-lean`, `-vbl`, `-tc` and
`-carried` reach `ymxr-sndh`, the title the first name's stem by default;
`-vN` stops the run after N frames, and `-vbl` is read as the clock before
it; `-silent` reaches every tool; `-h` prints the head of the script, exit
0, and a call with zero names prints it, exit 2. Several tunes go through
`ymxr-multi`, each named by its stem, and the program picks between them
as 13.1 defines. The script writes `TUNE.SND` and `TUNE.PRG` under a
temporary directory: `ym/play.sh: TUNE.SND and TUNE.PRG are under <dir>`
on standard error. A second name to record to is the error `ym/play.sh:
<a> and <b> both name a file to record to`, exit 2; an option outside
these is `ym/play.sh does not read <option>`, exit 2.

**16.2 `ym/play-ymxs.sh [options] [tune.ymxs] [out.wav]`** runs
`ymxs-to-prg` on the file named, or on standard input otherwise, and the
program under Hatari as 16.1 runs one; `-rROWS`, `-vN`, `-silent`, `-h`
are the script's, and `-kK`, `-mN`, `-copies[S]`, `-tTITLE`, `-cCOMPOSER`,
`-perf`, `-raster`, `-lean`, `-pcrel`, `-abs`, `-vbl`, `-tc`, `-carried`
reach `ymxs-to-prg`, and `-vbl` is read as the clock before `-vN`. A name
ending `.ymxs` or `.json` is the structure; a second is the error `<a> and
<b> both name a structure; a multi's tunes are its subtunes`, exit 2.

**16.3 `ym/hatari.sh WORK [VBLS] [out.wav]`** runs `TUNE.PRG` under `WORK`
with `--tos $TOS --machine st --cpuclock 8 --cpu-exact on --compatible on
--memsize 4 --sound 44100 --ym-mixing model --disk-a "" --disk-b ""
--confirm-quit off --alert-level fatal --log-level fatal`, `--run-vbls VBLS`
where VBLS is present, and with a third name `--fast-forward on --avirecord
--avi-vcodec png --png-level 1 --avi-file WORK/run.avi`, the AVI then read
out as 16.1 defines. Both play scripts end in it.

**16.4 `ym/cost.sh [-lean] [-silent] tune.ymxr [more ...]`** measures the
play call (performance.md): for each tune file an SNDH file on the
`-raster` core, `-lean` with it where passed, a program of `ymxr-prg
-perf` around it, a run under Hatari for `VBLS` frames, 1,500 by default,
with both floppy drives off, tracing the writes to the background colour,
and `ym/cost.py` on the trace, one line a tune. An option outside the two
is `ym/cost.sh does not read <option>`, exit 2.

**16.5 `Binaries DIR... [-aRMAC] [-sSOURCES]`**, class
`org.ymxr.Binaries`, assembles the cores, stubs and clock with
`rmac -m68000 -fr -i68k <defines> -o` into each directory named, one
line each `%-38s %5d bytes`; the assembler is `rmac` on the path or
`-aRMAC`, the sources `68k` or `-sSOURCES`. A failure is `binaries: no
<file> assembled from <source> with an assembler at <rmac>: <message>.
The build needs rmac, and -Drmac=PATH names another.`, exit 1; a call
with another flag or zero directories prints the usage, exit 2. The
Maven build runs it into `target/classes/org/ymxr/68k` and
`go/binaries/data`.

**16.6 `bin/ymxr-set [options] tune.ym [more.ym ...]`** writes a TOS
program of the dumps named on standard output, a subtune each in the
order named, each under the name its tune file records (11.1): the calls
of 14.1 run over one set. The tools are the Go tree's (19.3), built by
`go build` into `target/go` on the first call and again where a Go
source, the module files or an assembled binary is newer than that
build, which writes on standard error.

Every option of the four tools is the script's, under the tool's name
but for the program's row count, which `-rRR` already spells for the
converter:

| option | reaches |
|---|---|
| `-kK`, `-rRR`, `-r` | `ym-to-ymxr` (4, 5) |
| `-mN` | `ym-to-ymxr` and `ymxr-multi` (4.2, 11.1) |
| `-copies[S]` | `ymxr-multi`, which packs each table again through the set's ring (4.3, 4.7) |
| `-nNAME`, the i-th naming the i-th dump | `ymxr-multi` (11.1) |
| `-tTITLE`, `-cCOMPOSER`, `-wWRITER`, `-raster`, `-lean`, `-pcrel`, `-abs`, `-vbl`, `-tc`, `-carried` | `ymxr-sndh` (12) |
| `-rowsN`, the rows the program plays | `ymxr-prg` as `-rN` (13.1) |
| `-silent` | every tool (3.3) |

`-h` prints the head of the script, exit 0, and a call that names zero
dumps prints it on standard error, exit 2. An option outside these is
`bin/ymxr-set does not read <option>`, exit 2; a hundred dumps or more
is `bin/ymxr-set: N dumps, and an SNDH file has 99 subtunes at most`,
exit 1; `go` off the path is `bin/ymxr-set: the Go tools need go on the
path`, exit 2. A tool that ends with an error ends the script at that
tool's exit code, standard output empty.

---

## 17. The rigs

**17.1 `68k/test/emu/test_ymxr.py [mode] [tune ...]`** converts each dump
named, or every dump under `ym/test`, and a dump the converter reads as
another format (5.1) is outside the run, named on a line and counted apart
from the tunes that played wrong. The rig binds each tune through
`ymxr-bind` and plays it row by row on an emulated 68000 (unicorn),
against a model of SPEC.md 4 and 5 built from the tune's tables: every
frame's chip writes in order, each timer's programming, each handler's
place, every tick's write, before each tick of a target of a sync the word
of its handler that sets the tick's sync length (SPEC.md 5.1), and each
sync at a start among the frame's writes, after its effect's step (SPEC.md
4.3 step 7). The rig fires each tick at the time the model computes, in
place of the interrupt the emulator lacks. It fires two ticks the tune's
timers do not: a tick of a timer no row has started, which writes `$80` to
R0 and stops the timer (SPEC.md 5.2.1), and a tick inside a frame, which
the rig stops at the head of each effect's step and after the last of them
(SPEC.md 4.2.1). The frame it stops in is one whose row moves what the
effect's tick writes, so the reading before that effect's step and the
reading after it differ, and the run reports how many of the boundaries a
tick was fired at. A name ending `.ymxr` is played as it is, and a run
writes such tunes itself: a start that moves no place with no start on
that timer before it, which no conversion of a dump writes, to read the
place against SPEC.md 4.1 step 4, and fourteen tunes of deferred starts on
the player with the deferred start in, against SPEC.md 4.8, with the sizes
of that player against performance.md. A tune whose RR equals R is played
one frame past its last row, where the call reports -1 and leaves every
register as it is. A tune that fails is named and the run continues.

A cycle figure that performance.md or plan.md reads is true where it is
within 5% of the cycles the rig counts: a change to the player moves a
path by a few cycles, and the documents follow at the next measure. A
size, a count of frames, ticks or pages, a word and the text around a
figure are read exactly.

| mode | reads |
|---|---|
| absent | the dumps named, or the eleven under `ym/test` |
| `-corpus[N]` | N tunes spread over the corpus, `YM_CORPUS`: of its F files by name, every (F divided by N)-th, the first N of those; 40 with N absent. N follows the flag or is the argument after it, as for `-generated` and `-seed` |
| `-generated[N]` | N tunes the rig's generator draws, in place of the fixtures, the checks before the tunes left out; 20 with N absent. Tune T is drawn from a generator seeded with T, each draw made of Python's `random()` alone: a tune, or a set of subtunes, each mapping a value or not and deferring a start or not, of rows repeating to a row or playing once, written through `ymxs-to-ymxr` and following every rule of YMXS's check of the writing rules (7.2), its rows edited and its sources reformed after. Each timer of a tune runs on targets of one width, with registers no other timer of the tune writes, and its rows perform starts of each source shape at the frame and deferred, on an idle timer and a running one, at times at the running rate with both resets clear and setting the source column alone; retunes, stops, and remaps between transformations and to and from the identity; starts under a cut and recuts, drawn from a separate generator, so a tune drawn without it is the tune drawn before cuts; a row sets the target column alone at times, and the repeat row starts or stops every timer. Each subtune plays one pass and one loop at most, which `-framesN` caps, every tick against the model and every frame against the reader's record, ticks inside a frame among them, and the run prints its frames and ticks on a line. Under `-linked` each tune plays on the player `ymxr-sndh` links for it, a set linked as one, a line before its subtunes naming the core and the blocks left out. The run then prints its coverage line: the count of each operation of the rows played, of the tunes that repeat and that play once and of the sets, and the shapes, the effects and the targets started; under `-linked` a line a core, the tunes linked from it and the blocks every one of them leaves out; and last the count of the tunes and the subtunes that play as the specification reads, with the seed and the version of Python. A tune that fails is written to a new folder, its name beginning `ymxr-generated-T-`, in the folder `YMXR_GENERATED` names, or in the system's temporary folder where it is unset: each subtune's structure, its tune file and the edits and forms of its rows and sources. The run prints the folder's path, the seed, the version of Python and the tune's place in the run, and `-generated1 -seedT` plays it alone. A tune named, `-corpus`, `-kit` and `-only` with it are an error |
| `-seedS` | with `-generated`, the tunes from tune S on: tune I of the run is tune S + I; 0 with S absent |
| `-framesN` | each tune for N frames at most |
| `-onlyNAMES` | the checks NAMES names alone, a comma between two, after one build of the player and with no tune played: of `cores`, `sets`, `switches`, `unplaced`, `deferred`, `cutting`, `copying`, `mapped`, `fallbacks`, `deferred_sizes`, `mapped_sizes`, `absolute_sizes`, `halves`, `voices`, `widekept`, `envelope`, `wholebyte`, `outofreach`, `sizes`, `claims`, `bars`, `program` and `tunes`, in that order; another name is an error, and `tunes` plays the tunes after the checks the others name. A run makes `sizes` where `-only` names it, on the player with no switch: the eleven dumps of `ym/test` over 1,000 frames each, every call and every tick counted on the player as it is and on the player of the patch of `68k/test/sizes`, against sizes.md. It makes `switches` where `-only` names it too: the conformance kit's tunes at 50 Hz in one SNDH file, each subtune switched to each as the program stub does (BINARIES.md 4.7), at frames of its play and where a deferred start's hook is in a handler, and the subtune after each plays its first 24 frames as it plays alone, its ticks fired as its timers run. It makes `claims` where `-only` names it: seven tunes of the kit, each bound with `-lazy -restore2`, on the player and on that player with the lookup in, the run's other switches kept, every end of a call, claim, restore, window at level 7 and write of the masks counted with DTX's cycle counter against performance.md's section on the claim list. It makes `bars` where `-only` names it: 18 tunes on the raster monitor's player, 400 frames each at most, their cycles counted with DTX's cycle counter, the cycles before each handler against its ticks and each yellow bar against the load of the ticks that come in its frame, and the cycles the call computes the bar in against performance.md's section on the raster monitor. It makes `program` where `-only` names it: programs of `ymxs-to-prg` with several subtunes, each run whole on the emulated 68000 with the calls of TOS it makes, its VBL, Timer C and the bytes of its keys: `-rROWS` over a change of subtune at 50 and at 60 Hz, the list's names where a title begins with the letters of a tag, and a digit typed, its pause at 50, 60 and 200 Hz and over the end of a subtune, and a key down at the start, whose release TOS reads during the tune and at the end |
| `-cycles` | the play call, DTX's advance and the tick handlers counted with DTX's cycle counter under `DTX_REPO/68k/test/emu`, against performance.md's figures; the frame procedure's effect steps and register steps counted apart, frame by frame, against dense register columns: fourteen writes of a set column's form, and the effects' steps behind the test of a column's set bit on the rows whose effect columns are all clear. A run of the eleven fixtures reads what the columns cost and save a frame, the write, the test and the test the player had before, against the section on YMX; and it plays the kit's `envelope`, `envelope-counted` and `counted` tunes, counting the marked and the counted ticks, against the section on a counted tick of two columns, the columns of the build assembled, with the handlers' sizes and the player's. `-cycles -abs` reads the absolute build's tables the same way. `-cycles -map` plays the fixtures on the player with the lookup in, against the section on a remap at the frame, and the tunes that map a value, their ticks against the section on a tick through a transformation, the column of the build assembled, as it is, `-lean` or `-abs`; on the player as it is it reads the row's read, the routines of a start and a remap with the page, the copy and the switch, the starts and remaps that copy a page at the frame in a tune whose pages pass the reach, a start of another copy of a source at the running source's row on the players without the lookup, with the deferred start in and without it, and each tune's costliest call, period and unit against the sections on a remap at the frame and the cost of 34 columns. On the player as it is it plays the tunes of the check of cuts that defer no start as well, against the section on a cut: each tick under a cut, a start under a cut and a recut at the frame, and each tune's costliest call. A run of the fixtures also walks each row through the frame procedure's register steps, the player's instructions counted with the same table and equal to the rig's count on every frame, and reads plan.md against the walk over 40,000 rows a tune: the groups a row leaves unset, the three gates, and a sample's tick in parts. `-kit -cycles` with no tune named reads the kit's ticks of a target of a sync against the section on such a tick, and its syncs at a start against the section on a sync at a start: each from the select site's `bsr.w` to the instruction after it, by the source, the sync length and the timer, the read of the voice's row apart, and each select the routine leaves to the site. The documents' figures are of whole tunes packed at the writer's defaults, so a run with a flag in `YMXR_FLAGS` other than `-periodQ`, or with `-frames`, prints its figures alone |
| `-refill` | `-cycles` and the advance's parts off one pass: what a refill spends outside ST4's decoder and inside it, and the operations it parses, against the figures of performance.md's play-call section that its table does not carry. A run of the eleven fixtures reads the claims over the set, and a tune that plays fewer frames than the period of its image apart; a run of other tunes reads each tune alone |
| `-hatari` | each tune, at 50 Hz alone, through `ymxr-sndh -vbl` and `ymxr-prg` with 2,000 rows, run under Hatari, the trace of every chip write cut into frames at the VBL and read against the model; `-vbl` names the VBL as the clock the program plays from (BINARIES.md 4.3), which the frames are cut at; a run that names no tune plays the conformance kit's `voices`, `counted`, `envelope-counted`, `deferred`, `mapped`, `cut`, `cuts`, `copy-from-frame`, `sync`, `sync-targets`, `sync-volume`, `sync-even`, `sync-heads`, `sync-copies`, `sync-starts` and `sync-start-copies` after the fixtures, and `ym/square-sync` after them, since no dump converts to a target of several registers, a counted source, a deferred start, a mapped value, a cut, copy from frame or a sync. A tune whose effects byte sets bit 4 plays on the core with the deferred start in, the installer's timer writes counted from the tick that runs it, and one whose effects byte sets bit 5, 6 or 7 on the core with the lookup in. A step that leaves its timer's registers alone, as a recut and a remap do, has no place in the trace, and the replay steps it at the latest tick of its effect that the ticks after it agree with; a tune that plays once is read to its last row; in a tune that syncs a voice, each sync, at a frame or at a tick, writes 2 to the fine register, 0 to the coarse one less than 32 cycles later, 15 to the coarse one 64n cycles after the first write, and the fine value and the coarse value, each less than 32 cycles after the write before, n the sync length of SPEC.md 1.12.3: the row's at a frame, and at a tick the row's or the row before's, and once a tick of an effect in the frame has the row's, each later one of it has the row's too (5.1), and a frame the trace has no chip write of is read with its step 4 before its ticks or after them; a sync with a gap from a write stamped at cycles 56 to 411 of line 310 to one stamped at cycle 400 or later is counted apart and reported, that gap read for the count alone: Hatari 2.6.1 restarts the video counter through an interrupt at cycle 56 of that line, and where the interrupt comes during an MFP access, each stamp up to the end-of-line interrupt at cycle 400 is late by the cycles the access had run, 12 for an end of interrupt (Hatari's src/video.c); on `sync-volume` under `-abs`, with the sync of four writes of 0.24.2, Hatari's sound clock read its 163,585 syncs at 32, 32n and 32 cycles, the trace read 10 with a first gap of 20 cycles, each with write 1 stamped at cycle 384 of line 310, and the one matched across the two reached the chip 12 cycles before its stamp; each tick of a target of a sync syncs with the sync length and, copying from frame, to the frame values of one side of the operation that makes the row current at the targets of a sync (SPEC.md 4.4.1, 5.1): the row before's before it and the row's after it, the first tick after a start or after the operation at the length of its first tick and every later one at the length of the ticks after it, the operation placed among the frame's ticks at each place no tick contradicts; a sync at a start (SPEC.md 4.3 step 7) is among the frame's syncs, at the row's sync length, its writes those of its effect's step, and its write 1 `SSTART_CYCLES` after the bus access of the select's write that starts the timer, 168 cycles and 200 under `-perf`; and the first tick's write 1 after it, less a period, the median of the stretches between the seven ticks after that, is a median within 5 steps over the tune's starts; a tick between the two writes of a stop reads the source the stop ends |
| `-stub` | each tune, at 50 Hz alone, through `ymxr-sndh` and then `ymxr-prg` twice, 600 rows each: one program playing from Timer C, which the file's clock tag names, and one from the VBL, which `-vbl` names. Both run under Hatari, and the writes the frame procedure makes are one stream in one order under either clock, over the same frames but for the phase of the first row and the last. A tick's writes are counted apart: an effect's handler writes the chip from its timer, which the two clocks interleave among the rows differently. Then the same tune at 60 Hz, a rate no multiple of the operating system's clock: the tool arms 240 ticks a second (BINARIES.md 4.10), and the gaps between the in-service bit the stub's handler clears read that period on Hatari's MFP, 4.167 ms, against the 5 ms of the 200 Hz clock |
| `-ring` | the buffered core against the core without the ring (BINARIES.md 2.12): each tune, at 50 Hz, through `ymxr-prg -vbl` with 500 rows, run under Hatari for 900 VBLs three times: on the linked core without the ring; on the buffered core with `-fill`, a ring 4 frames ahead the key loop fills, with the PAL VBL's length and the subtune's G in the header; and with `-fill1f`, two slots of the largest S of the file's subtunes (13.1), a ring a frame ahead. The trace has the chip and the MFP. A write from the handlers of the linked core, from `ymxr_handlers` to the start code or to the core's end, is a tick write, and every other write a frame write. A frame write of $DF to ISRB marks each play call: the writes before the first play call pair by frame, frames counted from the program's first write, and the writes from each mark to the next by play call, at their frame past the mark. Each buffered run writes the frame writes of the run without the ring, the same registers and values in the same order and frame, and each play call at the frame of its twin. Two differences at the start are reported and allowed: the first play call a frame later, where the buffered start runs past a VBL, every later play call moving with it; and a play call on the empty ring, the mark alone where the run without the ring plays a frame, which the pairing leaves out, every later play call a frame later, and the run without the ring's last frame and the buffered run's stop not compared. A play call on the empty ring after the buffered run has played two frames is an error. The tick writes are counted: play writes a start's operands and timers earlier in the frame than the core without the ring, so a tick between the two points reads the other row. A run that names no tune plays the kit's `chambers`, `claims`, `counted`, `envelope`, `envelope-counted`, `preempt` and `plays-once`, and the dumps `Turrican - world 4-3` and `Synergy Credits`; `-abs`, `-cb` and `-perf` select the other buffered cores, and a tune's effects the deferred start and the lookup |
| `-advance` | the buffered player against the player without the ring in the emulated 68000, with no tick fired: the conformance kit's tunes, the fixtures, `ym/square-sync` and `ym/rhyme` where the folder is there, with `-corpus` a spread of the corpus, or the tunes named. For each tune, on a ring 4 frames ahead: advances fill the ring and the next returns 0; each play call writes the chip and the MFP as the other's call does and reports what it reports; on the empty ring a play call with busy set leaves the chip, the MFP and the read index as they are, and with busy clear runs the advance and plays its frame; then the advance two frames every other frame to the tune's end. Without a header, init uses a ring of two slots in the workspace. On either ring init divides the bytes into slots of S, the tune's slot at the ring's G (BINARIES.md 2.12), and every frame fits a slot. No advance reads or writes the chip, the MFP or a timer's vector. A tune whose init reports -1 on the player without the ring is left out; `-abs`, `-defer` and `-map` select the players. With `-defer`, before the code of the frame where the model of the ticks makes the switch of a start, the rig runs the installer of the start in each player through a spare vector, and stops in each player a timer the model has stopped, as the tick leaves the timers |
| `-ticked` | the runs of `-advance` with the ticks fired, the advance once a frame and two frames every other frame: each play call and each tick writes the chip and the MFP as the player without the ring does, and a value the rig writes into the register block of the next frame reaches the chip at play. Each read the model answers otherwise than the ticks fired is listed with the model's halt and the timer's, and fails the tune; the rig reads the next tick, the period and the main counter after each row that changes a followed timer against the timer's, and then its ticks and its halt; the warning of the tools (12.5) lists the same reads at the same L, both without a recut's read of a select other than 0 of a start the model has not read. With `-hostc` the play calls come where the program stub's timer handler makes them, the header's L 0, or with `-hostcl` the timer's frame, with `-lengthL` L apart, and with `-near` the events near the start of a frame are tested at play, G 2,048 MFP cycles unless G sets it: each test whose event is to come performs it at play, against the player without the ring whose ticks of the event came up to G earlier, and the core's count of acts against the rig's; the timer's ticks after a switch whose writes play makes come at the same time on both players, up to G before the model's; the bits of `$FFFFFA1D` of a timer whose switch is to come keep their value from before the call until the late routine writes the switch's select at the timer's tick, up to G past the call; with `-nearj` the odd calls come G / 2 late, with `-neara` every second call that acts finds the event's tick latched, at level 6, and with `-neart` every second call whose arming's tail tests the effect's pass count finds that effect's tick latched |
| `-split` | the cycles of the buffered core's two parts in the emulated 68000, with no tick fired: the tunes of `-advance` or the tunes named, for up to 3,000 frames, each frame the advance for one frame, play on the buffered player and play on the player without the ring. A line reads the play call without the ring, the advance and the buffered play call, each on average and at most, and the two together over the call without the ring. F is the least cost over the call without the ring of a frame without code and without a register write; a tune whose two calls cost more than F and 25% of the call without the ring on average, or F and 40% at most, is past the bound: within 100 cycles or 10% of the bound past it, the larger, or on `cuts` within 153 cycles on average, the run lists the tune within the tolerance, and further past it the run fails. Last, a line of each tune as performance.md reads it, its core cell the run's switches, `-periodQ` of `YMXR_FLAGS` among them, or `plain`; performance.md's tables of a buffered core read each line they have, the frames exactly and the cycles within 5%. With `-near` the run prints the play call at most and on average in the frames whose code begins with a test |
| `-sfx` | `68k/examples/sfx.S`, a host's tone on voice A through the register block of the next frame (buffered.md), on the buffered player in the emulated 68000, with no tick fired: the tunes of `-advance` or the tunes named, for the frames of `-split`, on two buffered players, the second with the example. An effect starts at intervals, and now and then the rig leaves out the advance until the ring is empty, the first play call on the empty ring with busy set. After each play call the second player's chip is the first's, with the effect's R0, R1 and R8 and voice A's bits of R7 in an effect's frame, and the first's four registers from the frame after the effect's last; each of the four is written at most once a call, the other chip writes and the MFP's are the first player's, and the example writes neither the chip nor the MFP. The example's equates of a slot are the core's. A tune whose frame writes voice A outside its register block, by a sync for one, is left out. A line of each tune reads the cycles of the routine before the play call in the frames without an effect, in an effect's frames and in the frame after one |
| `-mixed-clock` | a 50/60 Hz set on the SNDH play entries at 300 callbacks a second and in a program under Hatari. The rig checks each rate, the change of subtune and the row limit |
| `-clock` | the stub's Timer C handler under Hatari's profiler: `Circus Attractions 2` in a program at 50 Hz and at 60 Hz, a row every third tick and every fourth, 1,000 VBLs each; each run measures the handler's cycles a tick and the routine around the play call's a row, which performance.md's section on the program's clock reads within a cycle, and the two runs together solve for a tick without a row, which it reads as one of two figures |
| `-cost` | the runs of performance.md of a program of `ymxr-prg -perf`, as `ym/cost.sh` builds and runs them: the cycles of the SNDH entry around the player's play, a call on average, by Hatari's profiler on `Synergy Credits`, against those `ym/cost.py` subtracts and the section reads, within 1 cycle; `Synergy Credits` and `Turrican - world 4-3` on the `-raster` core over the VBLs the section against YMX names, the first calls, as many as the section counts, on average, at the 99th in a hundred and at most against the table's YMXR rows, and `Synergy Credits` packed at unit 1 over the same run against its figure at most, an average within 2 cycles and a single call within 64: a tick's entry and `rte` fall inside a call or outside it by where the tick lands, which moves with the operating system `TOS` names; then `DBA 2` on the plain core, played from the VBL, the least cycles from the VBL to the frame procedure's first chip write over the frames the raster monitor's paragraph names, which that paragraph reads within one of the shifter's bus slots, 4 cycles: the least moves with the phase the VBL lands at |
| `-xpatch` | the real-ST program of `68k/test/st`, built by its `build.py` and run twice in one folder under Hatari on an ST at 8 MHz, cycle-exact, under the TOS image `TOS` names, the first run creating `XPATCH.TXT` and the second appending to it: each case's line of the file, a case at a level with its counts N, O and X, against the table of `68k/test/st/README.md`, a run's first line and a case's line as that file quotes them, and each run's console lines against that run's lines in the file |
| `-perf` | the player assembled with the raster monitor, against the model |
| `-lean` | the player assembled with `YMXR_NEST=0` and `YMXR_AEOI=1`, against the model |
| `-defer` | every tune on the player assembled with `YMXR_DEFER=1`, against the model; without it, a tune whose effects byte sets bit 4 plays on that player after the player without it reports -1 at its init, and every other tune on the player without it |
| `-map` | every tune on the player assembled with `YMXR_MAP=1`, against the model; without it, a tune whose effects byte sets bit 5 plays on that player after the player without it reports -1 at its init, and every other tune on the player without it |
| `-lazy`, `-restore[G]` | every tune bound by `ymxr-bind` with the fill (4.8), against the model, and under each fill and the absent one the claim list of a tune file of version 16: init claims the implicit timers and the claims at init, each timer the list names keeps the host's vector until its claim and from each restore to the next claim, each entry comes at the end of the call of its row, a claim after a restore aims the vector at the handler the restore replaced, and stop leaves every vector, control register, enable register and mask register as the host had it before init |
| `-kit` | the tune files named, or the conformance kit's, each frame the player produces against the reader's record from `ymxr-trace`, and the record's first line against the tune's header; `wrong-version.ymxr` is left out of the tunes played, and the rig requires `ymxr-trace` to exit other than 0 with an empty output on it and `ymxr-bind` to reject it |
| `-linked` | each tune on the player `ymxr-sndh` links for it (LINKER.md), cut out of the SNDH file, against the model; the rig first requires the tool's core to be the rig's link of the assembled core, its patched longs aside, and the player in the core to be the player assembled alone. Of the checks the run makes before the tunes it runs the deferred starts', the tunes that map a value and the cuts alone, each of their tunes on the player linked for it. With `-corpus` the dumps of the corpus play the same way, and with `-generated` the generator's tunes |

**17.2 `ym/keys.py [--keep]`** presses the program's keys. It writes a
program of twelve subtunes, each writing the number it is to R0, starts
Hatari headless with a command fifo and a trace of the chip writes, and
presses the keys of BINARIES.md 4.6 step 4 through the fifo: RIGHT and DOWN
step on, LEFT and UP step back, both wrap, two digits typed inside the pause
reach subtune 12, and a digit no second can grow starts at once. The trace
records which subtune plays, and each check reads the chip's writes. Hatari
ends the run itself at a VBL count, with no dialog to answer, and a run that
outlives it is killed. `--keep` leaves the work directory, and `HATARI` and
`TOS` name the emulator and a TOS image as 16.3 reads them; a missing one is
exit 2, a key that lands on another subtune exit 1.

`YMXR_FLAGS` adds flags to the conversion. `RigCallsTest` runs, on every
build, the two built tunes at `-frames24` on each of the thirty-two cores
of 12.1, each with and without the fill `-lazy -restore2` (4.8), `-abs`,
`-lean`, `-perf`, `-defer`, `-map` and the fill alone and together and the
plain core; the conformance kit at `-frames24` under `-kit`; the kit and
the checks of deferred starts, of tunes that map a value and of cuts at
`-frames24` under `-linked -kit -defer -map`, with each of the sixteen
sets of `-abs`, `-lean`, `-perf` and the fill; the generator's tunes under
`-linked -generated20 -seed0`, with each of the sixteen sets; and
`-refill` over `Turrican 2 - world completed 1` whole, which reads the
tune's row of performance.md and a refill of a tune with a source. The
workflow runs the matrix of cores, of linked players and of the
generator's tunes in jobs of a shard each (19.2), `-refill` over the
eleven fixtures whole in a separate job, which reads the sentences over
the set, and `-cycles -abs` over them, which reads the absolute build's
tables. The workflow then runs `-stub`, `-hatari`, `-clock`, `-cost` and
`-xpatch` under Hatari 2.6.1, built from its tag, and the PAL image of
EmuTOS 1.4, which boots the ST at the 50 Hz the two modes require; a
caller runs them under TOS 2.06, which `TOS` names. Each mode starts
Hatari with `--fast-boot on`: TOS 2.06 then skips its test of the memory,
which with fast boot off in the emulator's configuration outlasts the VBLs
a run allows before the program starts. Both floppy drives are off
(`--drive-a off --drive-b off`), so TOS addresses no disk; Hatari quits
with no confirmation (`--confirm-quit off`) and opens a dialog only for a
fatal message (`--alert-level fatal`). Where `SDL_VIDEODRIVER` and
`SDL_AUDIODRIVER` are unset, Hatari runs headless and silent, with SDL's
dummy video and audio drivers. Its input is closed, and a time limit ends
a run that waits on a dialog.

---

## 18. The measurements

**18.1 `ym/convert.py corpus|envelope|frame`** converts the corpus and
prints the figures of experiments.md. `JOBS` is the tunes converted at
once, `DTX_WRITE` DTX's writer, `DTX_RING` the ring, and `DTX_COPIES` the
copies flag.

**18.2 `ym/cost.py trace.txt`** reads a Hatari trace of the background
colour's writes, `--trace video_color`, from a program of `ymxr-prg -perf`
on a `-raster` core, and prints each call's span from the red mark to the
yellow, less the cycles of the SNDH entry (performance.md).

**18.3 `ym/halves.py trace.txt`** reads a trace of `psg_write,video_vbl`
and prints, for every volume register written, the edges among the
writes, the median half and the halves far from it: the length of each
half of a square wave.

**18.4 `ym/writes.py a.txt b.txt`** reads two such traces and prints, for
every register, whether the values come in the same order and where they
part, counted from the frame the player first writes in.

**18.5 `ym/avi.py in.avi out.wav [frame.png]`** writes the sound of a
Hatari recording as a WAV and its last frame as a PNG.

**18.6 `ym/whole-byte.py`** writes the structure of a tune a timer drives
a whole byte with, six sections of 800 rows at 50 Hz: four on a register
version 5 opened (SPEC.md 3.1.6), one on the envelope period's two bytes
from one timer, which version 6 counts (SPEC.md 2.1.3), and one written
by rows alone. `python3 ym/whole-byte.py | bin/ymxs-to-prg -r4800 >
dist/whole/TUNE.PRG` makes a program of it, and experiments.md reads what
the sections come to.

**18.7 `ym/measure.py`** reads every dump of the corpus under `YM_CORPUS`
and prints, over its frame steps, how the registers move: each voice's
coarse tone byte moving while its fine byte stays, its level moving, and its
envelope bit moving alone; the envelope shape's writes, and those that write
the shape in effect; the tunes whose envelope period and whose noise period
stay throughout; the frames of envelope period 0, and those among them with
a voice on the envelope; the shape column's changes, alone, with the bits
beside the period bytes, and with a set bit for each period byte; and each
voice's fine tone byte moving to 0. SPEC.md 1.2 to 1.7 define the columns
these movements are encoded in, and `ym/convert.py` reads the corpus through
this script's reader.

---

## 19. The two trees

**19.1** The tools are written in Java under `src/main/java/org/ymxr/`,
the reference, and in Go under `go/`, module `github.com/odipar/ymxr/go`,
a version of it a tag of that directory, `go/v0.1.0` beside `v0.1.0`.

**19.2 A Java tool** is the script `bin/<tool>`, one line running `bin/run`
with the class of 2.1 and the arguments. `bin/run` builds where
`target/classes/.built` or `target/classpath` is absent, a core of
BINARIES.md is absent from `target/classes/org/ymxr/68k`, or a file under
`src/main/java` or `go/help`, `pom.xml` or a `68k/*.S` source is newer than
`.built`:
`mvn -q process-classes dependency:build-classpath` with standard input
closed, under the lock `target/.building`, a directory one process creates
and the others wait for, one second at a time, up to 180 seconds, after
which a waiting process writes `run: a build has kept <lock> for three
minutes` and exits with 2. Then it runs the class with `java -ea`. The build
needs Java 23, Maven, rmac (`-Drmac=PATH` names another), and DTX `0.17.0`
and YMXS `0.14.1` in the local Maven repository, `mvn install` in each
checkout. `.github/workflows/test.yml` does that on GitHub runners, in jobs
that run at once, each with Go, rmac, unicorn and DTX's `dtx-write` on it so
that no check skips: `bin/suite` (19.6) with `-Dtest=!RigCallsTest`, every
test but RigCallsTest; `bin/suite` with `-Dtest=RigCallsTest
-Drig.shard=none`, every test of RigCallsTest but its matrix; and the
matrix in jobs of a shard each, `bin/suite` with one test of RigCallsTest
and `-Drig.shard=k/n` for k from 0 to n - 1: the built tunes on the
sixty-four cores in eight jobs, the kit on linked players with each of the
sixteen sets of switches in four, and the generated tunes on linked
players with each of the sixteen sets in two; `test_ymxr.py -refill` over
the eleven fixtures whole, which reads performance.md's sentences over the
set, `-cycles -abs`, which reads the absolute build's tables, and `-cycles
-map`, which reads the lookup's and the cut's, a job each; and `-stub`,
`-hatari`, `-clock`, `-cost` and `-xpatch` under Hatari and EmuTOS (17),
in one job. That is twenty jobs, as many as GitHub runs at once for a
public repository. A first job downloads the plugins and libraries from
Maven Central into a cache of the local Maven repository, and the twenty
restore it. No push starts it: a caller starts it from the Actions tab or
by `gh workflow run test.yml`.

**19.3 A Go tool** is one executable, built from `go/` by `go build
./cmd/...`, with the 68000 binaries and DTX's fifty-eight images embedded;
it runs by itself. The Go tree requires the modules
`github.com/odipar/dtx/go v0.17.0` and `github.com/odipar/ymxs/go
v0.14.1`, which a build fetches.

**19.4 Parity.** `ParityTest` runs the two trees on one input and
requires the same exit code, the same bytes on standard output and, with
the progress lines dropped, the same text on standard error: every dump
under `ym/test` through `ym-to-ymxs`, `ym-to-ymxr`, `ymxs-to-ymxr`,
`ymxr-bind`, `ymxr-sndh`, `ymxr-prg`, `ymxr-trace -r200` and
`ymxr-check`; the flags `-k1`, `-m480`, `-r`, `-r100`, `-copies`, `-k1
-m1129 -copies`, `-tOne -cTwo -raster`, `-lean`, `-r2000`; two tune files
through `ymxr-multi`, `ymxr-sndh` and `ymxr-prg`. Skipped where `go` is
off the path or the Java tree is unbuilt.

**19.5 Where the trees differ.**

| input | the Java tree | the Go tree |
|---|---|---|
| a dump whose slots name a 128th source | the counted note `N effect frames dropped: a tune names at most 127 sources` | `... at most 0 sources` |
| `ymxr-check` on a named file that is absent | the verdict `unreadable: <message>`, counted as a dump, exit 1 | the error `<stat message>`, exit 2, before any verdict |
| `ymxr-check` on a named file that is present and fails to read | `unreadable: <message>` | `unreadable: <file name>` |
| `ymxr-check` with a flag the converter rejects | the verdict `the converter fails on it: not a flag of the tool: X` (8.4) | the verdict `not a flag of the tool: X` |
| `ymxr-check` on an LHA archive that fails to unpack | `the archive does not unpack: <message>`, counted as a dump | `neither a YM3!/YM3b/YM5!/YM6! dump nor a tune file`, uncounted |
| `ymxr-check` on several files | read in parallel | read in order |
| the ring of `-mN` | `Math.round` of a float | a float64 plus 0.5, equal for N of 0 upward |

**19.6 The whole suite.** `bin/suite [maven argument ...]` runs the suite
of 19.2 on the caller's machine. A skipped test is a check that did not
run, so the script requires go on the path, python3 with unicorn in it,
rmac on the path or at `RMAC`, DTX's packer on the path or at `DTX_WRITE`,
a built DTX checkout at `DTX_REPO`, and a YMXS checkout at `YMXS_REPO`,
whose conformance kit ParityTest runs through both trees, exit 2 where one
of them is absent; it reads `gofmt -l go` beside them and ends with 2
where a file would be rewritten, and runs `go test ./...` in `go`, exit 1
where a Go test fails. The maven argument `clean` runs as a separate `mvn
clean` before the run, since it removes `target`, the folder of the run's
log. It then builds as `bin/run` does (19.2), the cores,
`target/classpath` and `.built`, so a tool a test runs finds the build
done, and runs the suite with `-Dexec.skip=true`, which leaves out the
assembly that build made. After the run it reads the count of skipped
tests from the log, exit 1 and the lines that report it where the count is
above 0. `pom.xml` requires one release of DTX and one of YMXS, and the
messages name them: another release of DTX's packer is another set of
bytes. The maven argument `-Drig.shard=k/n` runs RigCallsTest's matrix on
the cores whose index leaves k after a division by n, and its linked runs
on the sets of switches whose index does, `-Drig.shard=none` on none, and
the matrix runs on all sixty-four cores and all sixteen sets without it.
`-Drig.parallel=N` runs at most N of a factory's rig runs of RigCallsTest
at once, and as many as the processors the JVM counts without it; each
test of the factory reads the output of its run.

---

## 20. A release

**20.1** `release/publish.sh [version]` builds the sixteen tools from the Go
tree for `win-x64`, `win-arm64`, `osx-x64`, `osx-arm64`, `linux-x64` and
`linux-arm64`, one zip a platform in `dist/release`, named
`ymxr-tools-<platform>-v<version>.zip`, the Windows executables with `.exe`,
and for `wasm` the WebAssembly module of 20.5 and its scripts in
`ymxr-tools-wasm-v<version>.zip`. The version is the argument, or the first
`<version>` of `pom.xml`. `TARGETS`, a space-separated list, limits the seven;
`OUT` replaces `dist`. A target outside the seven is `publish: <target> is not
a platform this builds`, exit 1. The binaries it requires under
`go/binaries/data` are the ones `go/binaries/binaries.go` names, so the two
lists agree: a missing one is `publish: <path> is not built: run mvn
process-classes` and a Go file naming none is `publish:
go/binaries/binaries.go names no binary`, exit 1 either way. After the zips
the script runs `manifest.sh` (20.2); then, where the host is macOS or Linux
on x64 or arm64 and its platform was built, it runs the host's executables
from a directory outside the repository with an empty environment,
`ym/test/Turrican - world 4-3.ym` through `ym-to-ymxs` and `ymxs-to-prg`, and
prints the byte count of the program; where `wasm` was built and `node` is on
the path, it runs the same through the module under Node (20.6).

**20.2** `release/manifest.sh VERSION DIR` writes `DIR/MANIFEST.txt`:
each zip's name, size and sha256, its contents, and the source commit,
`COMMIT` or `HEAD`.

**20.3** A release is the commit tagged `v<version>`, the tag's message
`YMXR <version>`, and the Go tree of that commit is tagged
`go/v<version>` beside it (19.1), which is the version a caller reaches
the module at. The published release has the seven zips and the
`MANIFEST.txt` of 20.1 under it, and its text is the newest entry of
[RELEASES.md](RELEASES.md).

**20.4** [RELEASES.md](RELEASES.md) lists the releases.

**20.5 The WebAssembly module.** `ymxr.wasm` is the sixteen tools in one
WASI preview 1 command module, built from
`go/wasm` with `GOOS=wasip1 GOARCH=wasm`: its first argument names the
tool and the arguments after it are that tool's, read as the executable
reads them. It reads standard input, writes standard output and standard
error, and exits with the tool's exit code. An unknown first argument is
`ymxr: the first argument names a tool: ` and the sixteen names, exit 2.
A page runs `ymxs-check` (22) to check a structure before writing a file
of it. The tools write the same bytes, report and exit
code as the executables; `WasmTest` runs the calls of a page that writes
a file, every dump's structure through `ymxs-to-ymxr`, `ymxs-to-sndh` and
`ymxs-to-prg`, the other nine on one dump, a structure that maps a value
through the tools that put a core with the lookup in under it, the two
that read named files, and `ymxs-check` over every dump's structure, a
structure it warns of and text outside the form, under Node against the
executables, YMXS's among them. A message of the system, the one for a
missing file among them, is the WASI runtime's, which writes
`No such file or directory` where macOS and Linux write
`no such file or directory`.

**20.6 The scripts.** Four scripts in `wasm/` run the module:

| script | what it is |
|---|---|
| `ymxr-wasi.js` | the 21 WASI functions the module imports, standard input from a buffer, standard output and standard error to buffers, and a read-only directory of the files a caller passes, open as `/`; it runs in a Web Worker and under Node |
| `ymxr-worker.js` | the worker that runs the tools in a page and packs groups of columns under the page and Node runners |
| `ymxr.js` | the page's interface, an ES module: `run(tool, flags, input, options)` resolves to `{ exitCode, output, report }`, the options `onReport`, `files` and `signal`; `runTool(tool, flags, input, onReport)` is the same with the callback as an argument; `stop()` stops the run in progress as its signal would |
| `ymxr-node.mjs` | a tool run under Node as its executable runs, the module beside it or at `YMXR_WASM`; an argument naming a file or a directory puts it in the tool's directory |

A page runs one tool at a time in the order the runs are asked for. For a
large `ymxs-to-prg` export, the page and Node runners send live columns to
up to eight workers; under `-dtx4` and `-dtx5` the tool runs alone, since
DTX4 and DTX5 pack the live columns of a table in one call (4.9). The
writer chooses the ring and assembles the program from the packed columns.
A page run stopped through its signal or `stop()` ends the workers, and
the next run starts a worker again. `src/test/js/ymxr.test.mjs` runs the
page script under Node with threads for its workers and checks output,
reports, queue order, invalid calls and cancellation.

**20.7 The zip** `ymxr-tools-wasm-v<version>.zip` has `ymxr.wasm`, the
four scripts and `README.md`, which tells a page how to serve the folder
and call the tools.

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

**22.1** `ymxs-check`, `ymxs-merge`, `ymxs-json-to-csv` and
`ymxs-csv-to-json` are YMXS's tools at the release `pom.xml` and `go.mod`
require, built in both trees here so a release ships them beside the
twelve: the Java class of 2.1 runs YMXS's class of the tool, and the Go
package under `go/internal/cli` of the tool's name without its dashes,
`ymxsmerge` for `ymxs-merge`, is the main of YMXS's command line for
line, over the same packages. YMXS's doc/tools.md defines them: what each
reads and writes, its report and its errors.

**22.2** Each reads `-help`, `-h` and `--help` first (3.8), and every other
argument as YMXS's tool reads it: `-silent`, and for any other the line of
YMXS's doc/tools.md 3.2, exit 2.
