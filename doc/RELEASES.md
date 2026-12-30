# Releases

## What a release contains

[Download YMXR](https://github.com/odipar/YMXR/releases) for Windows,
macOS or Linux (x64 or arm64), or use [WebAssembly](../wasm/README.md)
in browsers and Node. Each of the six native packages includes
sixteen tools (eleven YMXR, five YMXS), the 68000 binaries, DTX's
115 images and the licence. Only the assembly step requires rmac.
`BinariesTest` compares `go/binaries/data` with the assembly output.

For flags in your release, run the command with `-help`. See the
[command guide](tools.md), [packaging and manifests](tools.md#20-a-release),
[playback costs](performance.md) and [release notes](#published).

For the previous figures see the [monitor and timing tables][old-time],
[workspace and slots][old-bin], [core sizes][old-core] and
[linked sizes][old-size].

[old-time]: https://github.com/odipar/YMXR/blob/b07631381936431f7d8635854b710d33fd0c67bc/doc/performance.md
[old-bin]: https://github.com/odipar/YMXR/blob/b07631381936431f7d8635854b710d33fd0c67bc/doc/BINARIES.md
[old-core]: https://github.com/odipar/YMXR/blob/b07631381936431f7d8635854b710d33fd0c67bc/doc/LINKER.md
[old-size]: https://github.com/odipar/YMXR/blob/b07631381936431f7d8635854b710d33fd0c67bc/doc/sizes.md

## Version 1.0

Five projects have the number 1.0.0 together. YMXR reads a tune of YMXS,
and uses DTX and MAAT for its tables:

| Project | Release | What it contains |
|---|---|---|
| [MAAT](https://github.com/odipar/MAAT) | [`go/v1.0.0`](https://github.com/odipar/MAAT/releases/tag/go/v1.0.0) | The packer, and its decoders for the 68000 |
| [DTX](https://github.com/odipar/DTX) | [`v1.0.0`](https://github.com/odipar/DTX/releases/tag/v1.0.0) | The tables, and their readers for the 68000 |
| [YMXS](https://github.com/odipar/YMXS) | [`v1.0.0`](https://github.com/odipar/YMXS/releases/tag/v1.0.0) | The tune as text, and the rules of its playback |
| [YMXR](https://github.com/odipar/YMXR) | [`v1.0.0`](https://github.com/odipar/YMXR/releases/tag/v1.0.0) | The encoder, and the 68000 player |
| [YMX](https://github.com/odipar/YMX) | [`v1.0.0`](https://github.com/odipar/YMX/releases/tag/v1.0.0) | The overview of the projects |

The tune file is complete in 1.0.0. Every later release 1.x reads the
tune versions 7 to 18. A new feature needs a new version, and a tune
without it keeps the older number.

## File compatibility

The release tag identifies the tools. A [`YMXR` tune][version] has
a two-byte version at offset 4. The [writer](SPEC.md#tune-versions)
selects it from the features used. The YMXS input version and the
DTX compression option do not select the tune version.

[Bound tunes](BINARIES.md#1-the-bound-tune) and
[multi files](BINARIES.md#0-the-multi-file) have separate layouts.

[version]: SPEC.md#33-the-tune-file

The tools of this release read versions 7 to 18. The first release that
reads each version is 0.5.0 for 7, 0.6.0 for 8, 0.7.0 for 9, 0.8.0 for
10, 0.16.0 for 11, 0.18.0 for 12 and 13, 0.19.0 for 14, 0.21.0 for 15,
0.27.0 for 16, 0.47.2 for 17, and 0.48.0 for 18. A file with a bar column
needs 0.42.0.

| Input | How to read or convert it |
|---|---|
| Old `.ymx` of format 0.9 | Use [0.3.12](https://github.com/odipar/YMXR/releases/tag/v0.3.12), the last release with `ymx-to-ymxs` and `ymx-to-ymxr`. |
| Old `.ymx` of formats 0.4 to 0.8 | Convert the YM dump of the tune again. |
| DTX2, tune versions 3 to 6 | Since 0.5.0, reconvert from the dump or YMXS with `ym-to-ymxr` or `ymxs-to-ymxr`. This also applies to multis. |
| Versions 7 to 9 | Version 7 introduced DTX3. Read version 8 as 9. On a deferred switch with bit 5 clear, use old length R modulo the new length, replacing R - 1. |
| Version 10 | Transformations. |
| Version 11 | Cuts. |
| Version 12 | Copy from frame. |
| Version 13 | Frame sync and sync tone targets 25 to 27. YMXR cannot encode YMXS sync voice targets 28 to 30. |
| Version 14 | Read even syncs from releases 0.19.0 and 0.20.0. The writer uses version 15 for lengths above 1 unless claims or the bar require 16. |
| Version 15 | Per-voice sync length columns. |
| Version 16 | [Explicit timer claims](claims.md) or a [bar column](SPEC.md#113-the-bar). Older SNDH files with the [0.26.0 lazy core](history/lazy.md) run their embedded player. |
| Version 17 | [Pitch sources](SPEC.md#114-note-and-detune). The writer uses it only for a tune that has one. |
| Version 18 | A pitch source under a cut, or a deferred start from or to one. |

**Which decoder applies?** DTX1 stores source tables. DTX3 uses ST4.
[DTX4](dtx4.md), [DTX5](dtx5.md), [DTX6](dtx6.md) and [DTX7](dtx7.md)
use MAAT. Without a format flag the tools write DTX7 since 0.46.0, and
DTX3 in earlier releases. A host player reads one format, so write all
its tunes again with the player, or use `-dtx3`.

Releases up to 0.41.1 report a DTX6 table as an error, and releases up
to 0.43.0 a DTX7 table. The tools of 0.44.0 and 0.45.0 do so for most
DTX7 tables of [0.47.0](#0470-2026-12-27) and later. DTX5 from 0.29.0
predates per-column depths. On the following error, reconvert from YMXS
or the dump. Release 0.31.0 reads 0.30.0 DTX5 and writes stream
version 3.

    D is X, the deepest of the slots' depths or 1, not Y

**Which player fits?** In lookup cores, measure the 32,767-byte
PC-relative reach from core start plus the offset at 26. Since 0.22.0
this includes sync handlers before the first general handler. Only
retained handlers reduce space for lookup pages. Sizes in 0.22.0 follow.

| Sync handlers | Minimum bytes | Maximum bytes |
|---|---:|---:|
| `YMXR_sndh-map.bin` | 1,624 | 1,624 |
| Four, across 16 cores | 1,536 | 1,912 |
| Each in a linked core | 384 | 478 |

**Which host interface applies?** Check the core descriptor before
using [callbacks](BINARIES.md#2-the-sndh-core) (0.32.0) or
[buffered play](buffered.md) (0.33.0). Since 0.38.0 buffered slots
contain a register block and 68000 code. The 24-byte ring header
stores L at 16 and G at 22.

<a id="changed-imports"></a>

**Which imports changed?** From 0.42.0, `ym-to-ymxs`, `ym-to-ymxr` and
`ymxr-check` follow the import rules of YMXS (doc/ym.md 8, doc/tools.md
9). In 0.42.0 and 0.43.0 the tune files of the `ym/test` dumps are those
of 0.41.1. Since 0.44.0 the converter also leaves out registers and
periods that are never heard.

| Input | Through 0.41.1 | From 0.42.0 |
|---|---|---|
| Loop frame past the last row, YM5 or YM6 | Play once | Repeat at row 0, with a note |
| Loop frame past the last row, YM3b | Exit 1 | Repeat at row 0, with a note |
| Several repeat options | `ym-to-ymxs` used the first. `ym-to-ymxr` played once for any `-r`, otherwise used the last | Exit 2 |
| `-rRR`, RR the frame count | Play once | Exit 2. Use `-r` to play once |
| `-rRR`, RR above the frame count | Exit 1 | Exit 2 |
| `-rRR`, RR below 0 | `ym-to-ymxr` used the loop frame. `ym-to-ymxs` played once for -1 and failed below it | Exit 2 |
| Title and composer in `ym-to-ymxs` | Trimmed | As the dump has them |
| Digidrum N in `ym-to-ymxs` | Source `drum N` | Source `recording N` |
| Report of `ym-to-ymxs` | One line, then counted notes | One line with the counts in it |
| A dump that does not read | The messages of YMXR | The messages of YMXS (doc/ym.md 3) |

From 0.46.0 they follow YMXS 0.19.2. The level of a byte in an 8-bit
sample is the one with the nearest amplitude (doc/ym.md 2.2), where it
was the high four bits. The loop frame of YM3b has its least significant
byte first (doc/ym.md 2.6). A tune file of a dump with such a sample or
loop is therefore different from that of 0.45.0.

From 0.47.0 they follow YMXS 0.19.3. Where two effects of a dump set one
register, the tune has one of them (doc/ym.md 7.3).

YMXS 0.19.6 writes structure 17 for a multi in which a row sets a level
part or a shape part, 16 for any other multi with a pitch target, and 15
for every other one. For structure 15 see [claims](claims.md) 3.5.

## Published

[Full notes through 0.41.1](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md)
include the original timings, sizes and test results for each release.

### 1.0.0, 2026-12-30

[v1.0.0](https://github.com/odipar/YMXR/releases/tag/v1.0.0)

The tools and the player have the code of 0.49.0. The number is that of
the [five projects](#version-10). The libraries are [DTX
1.0.0](https://github.com/odipar/DTX/releases/tag/v1.0.0), [MAAT
1.0.0](https://github.com/odipar/MAAT/releases/tag/go/v1.0.0) and [YMXS
1.0.0](https://github.com/odipar/YMXS/releases/tag/v1.0.0).

- A `.ymxr` file, an SNDH file or a program of 0.49.0 can stay in use.
- A host player and its host tunes have the number of the release in
  them ([BINARIES.md](BINARIES.md) 7.3). Make the tunes of a game again
  together with the player.
- The program on the ST shows `YMXR 1.0.0` in its first line.

The player was tested on an emulated 68000 and in the Hatari emulator,
and not yet on an Atari ST.

### 0.49.0, 2026-12-30

[v0.49.0](https://github.com/odipar/YMXR/releases/tag/v0.49.0)

A tune whose timers restart the envelope plays without the crackles of
earlier releases. Several errors in the use of the tools now end with a
message. Make each tune of a game again together with its player: a host
player no longer plays a tune of another release. The libraries are [DTX
0.19.9](https://github.com/odipar/DTX/releases/tag/v0.19.9) and [YMXS
0.19.7](https://github.com/odipar/YMXS/releases/tag/v0.19.7).

**The envelope in a row that starts or stops its timer.** The ticks of
an effect on `setR13`, `setBuzzer` or `pitchBuzzer` restart the
envelope. A row that set R13 and also started or stopped such an effect
wrote R13 as the last register of the frame, up to some hundred
microseconds after the change of the timer. The ramp before it ran on
past its end, which could be heard as a crackle
([#702](https://github.com/odipar/YMXR/issues/702)). R13 now comes at
the change of the timer ([SPEC.md](SPEC.md) 4.3). A voice that leaves
the envelope in that row leaves it before R13, and one that joins it
joins directly after R13. In 800 frames of one tune at 50 Hz, without
`-buffered`, 156 of the 187 first ramps were too short by a step or
more. Now it is 1 of 270.

- The code is only in the files of tunes that need it. The table has the
  bytes of SNDH files:

| Tune | 0.48.3 | 0.49.0 | 0.48.3, `-buffered` | 0.49.0, `-buffered` |
|---|---:|---:|---:|---:|
| Hydrophobic Sealant | 22,720 | 23,864 | 27,576 | 28,932 |
| Retrigger retune, built | 8,924 | 10,028 | 13,016 | 14,332 |
| Synergy Credits | 17,474 | 17,474 | 21,850 | 21,822 |
| DBA 5 | 19,134 | 19,134 | 23,174 | 23,146 |

- A timer tick costs the same cycles. A play call of the measured tune,
  which restarts such an effect in about 900 of its 3,264 rows, is 4,946
  cycles on average in place of 4,680, and 12,104 at most in place of
  10,952, in an SNDH file without `-buffered`.
- A tune with such an effect needs a new SNDH file or program for this
  correction. A `.ymxr` file of an earlier release can stay in use.

**A host player checks the release of a tune.** A host player and a host
tune of two releases could need another workspace, and the player then
wrote past it. Both files now have the number of the release that wrote
them, and init returns -1 if they differ ([BINARIES.md](BINARIES.md)
7.3). A host tune of 0.48.3 or earlier has the number 0, and init
returns -1 for it too. The front of the host player is 14 bytes larger.

**The tools.**

- `-copies`, `-cap`, `-d`, `-period`, `-pairs`, `-extra` and `-m` are
  each for some of the DTX variants. With another variant a tool now
  exits with code 2 and a message. Earlier the tools that read YMXS
  packed the tune without one. `-pairs` for several tunes is an error
  too.
- `-link` is removed. It had no effect, since linking is the default.
- Letters with an accent stay in the tags as plain letters. The title
  "Über alles" is `Uber alles` in place of `ber alles`, with a warning.
- `-version` prints the release.
- A tool that reads a YMXS file by mistake prints which tool to use.
- `ymxr-check` exits with code 2 for a directory without tunes. It was
  0.

**Smaller.** A file with `-buffered` that had the routine `ymxr_msset`
is 28 bytes smaller. The routine had no caller.

**For developers.** The Go packages of the tools are in `go/internal`,
and other programs can import `go/binaries` and `go/help`. Five
documents of the development are in `doc/history`.

### 0.48.3, 2026-12-30

[v0.48.3](https://github.com/odipar/YMXR/releases/tag/v0.48.3)

Programs are smaller, and so are SNDH files of tunes with square waves on
a timer. The tunes play as before, and a play call and a timer tick cost
the same cycles. The libraries are those of 0.48.2.

**Programs without the workspace.** A program had the workspace of the
player as zero bytes at its end. These bytes are now in the BSS, which
TOS clears ([BINARIES.md](BINARIES.md) 4.4). The memory after the start
is the same as before. By calculation the start is about 3 ms longer on
an 8 MHz ST. The table has the bytes of programs without flags:

| Tune | 0.48.2 | 0.48.3 |
|---|---:|---:|
| Turrican - world 4-3 | 14,374 | 12,038 |
| Synergy Credits | 22,372 | 18,360 |
| DBA 5 | 23,748 | 20,620 |
| Hydrophobic Sealant | 27,734 | 19,998 |
| Twelve tunes in one program | 59,454 | 51,874 |

- With `-buffered` the four single tunes are 12% to 25% smaller.
- The descriptor of the program stub is version 8. `ymxr-layout` reads
  the programs of older releases as before.

**Start code only where a tune needs it.** The start for the general
handler is now a block of the linker ([LINKER.md](LINKER.md)). It is 160
bytes for each effect, and a tune whose effect only plays squares, or
other sources with a separate handler, does not need it.

- An SNDH file of DBA 5 is 144 bytes smaller, and one of Hydrophobic
  Sealant 464: 22,720 bytes in place of 23,184.
- A player in which every effect needs this start is 16 bytes larger, as
  with Turrican. Of the 544 dumps of the corpus these are 69. The 14 with
  square waves are 144 to 304 bytes smaller, and the 461 without effects
  keep their size.
- An SNDH file or a program of 0.48.2 can stay in use, and is smaller if
  it is written again.

### 0.48.2, 2026-12-30

[v0.48.2](https://github.com/odipar/YMXR/releases/tag/v0.48.2)

SNDH files and programs of one tune are smaller, because the reader of
their table is. The tunes play as before. The libraries are [DTX
0.19.8](https://github.com/odipar/DTX/releases/tag/v0.19.8) and [YMXS
0.19.6](https://github.com/odipar/YMXS/releases/tag/v0.19.6).

**A smaller reader for one tune.** One token of the packed table, the
added match, needs 520 or 528 bytes of the reader at unit 1. For one
tune the packer now also packs the table without it, and keeps the
smaller result of table, state block and reader ([tools.md](tools.md)
4.9). The table has the bytes of SNDH files:

| Tune | 0.48.1 | 0.48.2 |
|---|---:|---:|
| Turrican - world 4-3 | 10,382 | 9,854 |
| Synergy Credits | 18,066 | 17,778 |
| DBA 2 | 17,174 | 17,174 |
| Hydrophobic Sealant | 23,624 | 23,184 |

- With `-buffered` a file has the same number of bytes less.
- The longest play call of the eleven dumps in DTX7 is 3,888 cycles in
  place of 4,154 at unit 1, and 3,384 as before at unit 2.
- A file with several tunes, a host player and a host tune keep their
  size.
- Packing one tune needs up to 1.5 times as long: 1.8 seconds in place
  of 1.2 for DBA 5 on a Mac, and 17 in place of 13 for Eeyore, which has
  98,304 rows.
- An SNDH file or a program of 0.48.1 can stay in use, and is smaller if
  it is written again.

**The Java and Go code** reads the title, composer, writer, author and
comments of a tune from its `Metadata`, the new record of YMXS. A program
that uses the YMXS library with YMXR needs that edit too ([YMXS
0.19.6](https://github.com/odipar/YMXS/blob/v0.19.6/doc/RELEASES.md)).

### 0.48.1, 2026-12-30

[v0.48.1](https://github.com/odipar/YMXR/releases/tag/v0.48.1)

Two faults of deferred starts are repaired, and SNDH files and programs
are smaller. With `-buffered`, the player now makes a deferred start in
another way, and the longest play call of such a tune is longer. The
YMXS tools of this release are those of
[YMXS 0.19.5](https://github.com/odipar/YMXS/releases/tag/v0.19.5), as in
0.48.0.

**Write the SNDH files and programs of some tunes again:** those with a
deferred start, if they are made with `-buffered` or have a source on a
pitch target. The player is in them, and it has the repairs. Any other
file of 0.48.0 plays as before, and is smaller if it is written again. A
tune file (`.ymxr`) needs no change.

**Repairs.**

- **With `-buffered`, a source that began at the wrong row.** A start is
  deferred, and a later row resets the place while it waits. If the tick
  of the switch came in the play call of that row, before the reset, the
  new source went on from the place of the old one. It now begins at its
  first row (#688).
- **A deferred start that did not come.** It waited for ever behind a
  source on the buzzer pitch target (34) that has more than two rows and
  plays under a cut of two (#689).

**Smaller files.** An SNDH file now has a workspace for its tunes only,
and with `-buffered` the linker leaves out more of the player (#692,
#693). The table has the bytes of SNDH files:

| Tune | 0.48.0 | 0.48.1 | 0.48.0, `-buffered` | 0.48.1, `-buffered` |
|---|---:|---:|---:|---:|
| Turrican - world 4-3 | 12,940 | 10,956 | 20,092 | 14,752 |
| Synergy Credits | 22,660 | 20,772 | 29,732 | 24,896 |
| `pitch`, a pitch source | 46,006 | 44,022 | 61,650 | 50,918 |
| `deferred`, deferred starts | 23,344 | 21,384 | 35,596 | 24,140 |

With `-carried` a file keeps the room for any tune. With `-buffered` or
`-fill` the tools keep one copy of a sample that plays at several volumes
in more cases, because the lookups for it now cost less there
([tools.md](tools.md) 7.8).

**Deferred starts with `-buffered`.** The advance prepares the start,
play arms it, and the last tick of the old source makes it. The advance
does not calculate the ticks of the timers for these tunes, so a play
call that comes early or late has no effect on the start (#690). A tick
costs the same as without `-buffered`. If one tune of a file defers a
start, all its tunes use this player.

- The longest advance is shorter, and the longest play call is longer.
  For `deferred` in DTX3 the advance is 8,720 cycles at most in 0.48.0
  and 2,970 now, and the play call 1,170 and 2,670. Without
  `-buffered` that call is 4,004 ([the
  costs](performance.md#a-buffered-core)).
- A slot of the ring is 272 bytes for each of these tunes. A host that
  calculates the size of a slot needs the new rule
  ([BINARIES.md](BINARIES.md) 2.12).

**Fewer cycles.**

- `ymxr-prg` and `ymxs-to-prg` select the lean ticks for a set with a
  pitch source, also if a tune uses several timers. Such a tick is 20
  cycles shorter on the ST. SNDH files and programs with `-buffered` keep
  the ticks that they had (#689).
- Init of the buffered player reads long samples faster: 162,576 cycles
  in place of 585,686 for 16,000 rows, 20 ms in place of 73 ms at 8 MHz
  (#692).

### 0.48.0, 2026-12-29

[v0.48.0](https://github.com/odipar/YMXR/releases/tag/v0.48.0)

A pitch source can now play a part of its rows, begin at the end of the
source before it, and play through a mapping. In 0.47.2 it could only
start at once and play all its rows. Three faults of deferred starts and
copy from frame are repaired. The YMXS tools of this release are those of
[YMXS 0.19.5](https://github.com/odipar/YMXS/releases/tag/v0.19.5)
(#685).

**Write the SNDH files and programs of some tunes again:** those of tunes
with a deferred start or copy from frame. The player is in them, and it
has the repairs. Every other SNDH file and program of 0.47.2 remains as it
is, and so does every tune file.

A tune without these parts has the same file, and its ticks and play calls
cost the same. Its linked player has the same size, or is up to 20 bytes
smaller. A complete player with the lookup (`-carried`) is 1,524 bytes
larger, and 3,312 with deferred starts in it.

**Cuts.** A start on a pitch target can have a `first` and a `last` row,
and a change can set another cut while the source plays. A long source can
so have a part for each vibrato or arpeggio.

- A tick under a cut costs the same as in the whole source.
- A start and a new note cost more on an effect with a cut, for example
  3,076 to 3,870 cycles for a start of 32 rows, and 2,318 to 2,752
  without one ([the costs](performance.md#a-pitch-source)).

**Deferred starts.** The source before the switch, the one after it, or
both can be pitch sources. The frame prepares the handlers of the new
source, and the last tick of the old one changes to them.

- That tick is 104 to 174 cycles longer.
- Up to the switch a row cannot change the note, the detune or the cut.
  The converter calculates from the rates how long that is, and reports an
  error for such a row ([Pitch targets](ymxs.md#pitch-targets)).
- If a source starts itself again, it needs a third chain of handlers. For
  a tone of 32 rows that is 1,216 bytes more.

**Mappings.** YMXS has two new parts of a mapping. The `level` part
replaces the levels of a source, and the `shape` part its shapes on
`pitchBuzzer`. A tune can so make a vibrato deeper or weaker without
another source. The converter writes the result as detunes and sources, so
these need no code in the player.

**Repairs.** No tick is longer.

- **A register that kept its old value.** A timer copies a register from
  the frame, and its next start is deferred. If a row set that register
  while the start waited, and the tick of the switch came inside the play
  call, the register could keep its old value until a later row set it.
  For a sync buzzer at 200 Hz that is 636 of about 40,100 cycles between
  two ticks, and 40 with `-buffered`. The play call of such a row is now
  328 to 792 cycles longer, and 360 to 568 with `-buffered`.
- **The value of another register.** If a timer copied R8 and later R9, and
  a second timer then copied R8, the first one wrote the value of R8 to R9.
- **With `-buffered`, a start that did not come.** The advance predicts
  whether a tick comes before or after a row. If a tick near the play call
  came in the other order, a deferred start or the start of a later row
  could be left out. After a square wave the program could then stop.

With `-buffered`, a tick now waits less long beside a deferred start: 420
cycles for a source of one column, and 472 in 0.47.2.

**File versions.** A tune with a cut on a pitch source, or with a deferred
start from or to one, is version 18, and its bound tune version 13. Older
players reject both.

**Two corrections in the specification.** In the [checks of a tune
file](SPEC.md#tune-check) the pairs of the pitch block begin at A + 24,
where the text of 0.47.2 had A + 20. A block with 0 pairs is now in that
list as an error. The tools of 0.47.2 read both right.

### 0.47.2, 2026-12-28

[v0.47.2](https://github.com/odipar/YMXR/releases/tag/v0.47.2)

A timer can play a pitch effect, such as a fast vibrato, with one source
for every note. A tick of a tone period no longer makes a short period
between its writes, and a play call always ends if a row changes the
rate of a timer. The YMXS tools of this release are those of [YMXS
0.19.4](https://github.com/odipar/YMXS/releases/tag/v0.19.4).

**Write SNDH files and programs again for the two repairs.** The player
is in them. Also write the host player again, with the binaries of this
release. Tune files remain as they are.

**Pitch sources.** On the targets `pitchToneA` to `pitchToneC` and
`pitchBuzzer` of YMXS, a source has a level in each row, and a row of the
tune sets a note and a detune for the timer ([SPEC.md
1.14](SPEC.md#114-note-and-detune)). With `setTone` the source has
the periods, so a tune needs it again for every note. The file of such a
tune is version 17 (#684).

- The frame calculates the period of each level, and the ticks only write
  it. On an ST a tick of a tone period is 112 to 168 cycles, and 232 to
  276 with `setTone` ([the costs](performance.md#a-pitch-source)).
- A new note leaves the timer at its place and its rate.
- They play on all four timers, with and without `-buffered`, and beside
  every other kind of source.
- Only one timer can write a period. `ymxs-to-ymxr` reports an error for a
  second timer on the period of a pitch source.
- The handlers of the ticks are in the workspace ([the
  sizes](BINARIES.md#1-the-bound-tune), 1.6). For a source of 32 rows on
  one timer they need about 4 KB.

A tune without a pitch source has the same ticks and play calls as on a
player without this feature. Its linked player has the same size, or up
to 12 bytes more with `-buffered` and the lookup. A complete player with
the lookup (`-carried`) is 3,396 bytes larger.

**No short period between two writes.** A tone period has two registers,
and a tick wrote the low byte first. If the high bits rise and the low
byte falls, the voice had a very short period until the second write, and
the wave flipped early. A tick of `setTone` or `setVoice` now writes 15 to
the high bits first ([SPEC.md 5.1.3](SPEC.md#51-a-tick)). That
is 28 cycles more on an ST. It does so only if the source has several
values of the high bits, and every other tick costs the same (#678).

**A play call always ends after a new count and a new prescaler.** A row
can set both for a timer that runs. The player wrote the count first, and
the prescaler 60 to 120 cycles later. If the timer ended a period between
the two, the next one was the new count at the old prescaler. If that was
shorter than a tick, the ticks followed one another and the play call did
not end, so the program stopped (#683). Both conditions are necessary,
and they need a high rate:

| Tick of the timer with the highest priority | Cycles | Ticks a second for a change from prescaler 4 to 10 |
|---|---:|---:|
| `setTone` | 232 | 14,500 |
| `setR8` to `setR10` | 168 | 20,500 |

If the timer runs, the player now writes both at interrupt level 7, so a
tick comes before the two or after them. In a linked player such a row
costs 30 cycles more on Timers A and B, and 8 fewer on C and D. The linker
includes the code only for a tune that needs it, with 56 to 66 bytes for
each timer. Every other player is 2 bytes larger for each effect.

**Three faults of `-buffered` with mappings or cuts.** After a deferred
start on effect 1, 2 or 3, a later start with a mapping could use the
handlers of effect 0. A start with a mapping of a source of one row could
keep the register of the effect before it, and the later syncs of that
voice were then left out. The third one is a start on a sync target after
the end of a source that plays once on that timer. It was without its
sync if it set a prescaler and did not reset the timer. The tools printed
a warning for such a tune ([tools.md 12.5](tools.md#12-ymxr-sndh)).

### 0.47.1, 2026-12-27

[v0.47.1](https://github.com/odipar/YMXR/releases/tag/v0.47.1)

The serial port and the 200 Hz clock of TOS have their speeds again
after a tune. The format of a tune file and the ticks are those of
0.47.0.

**Write SNDH files and programs again for this change.** The player is
in them. Also write the host player again, with the binaries of this
release. Tune files remain as they are.

**Under TOS two timers have another task.** Timer D is the clock of the
serial port, and Timer C is the 200 Hz clock, which TOS 1.06 and later
also use for timeouts of the floppy drives. The player uses Timer D for
effect 1, such as the second digidrum or square of a dump, and Timer C
for effect 3. Exit of an SNDH file stopped both and restored their
prescalers, but not their counts:

| Count after exit | 0.47.0 | 0.47.1 |
|---|---|---|
| Timer D, tune with effect 1 | The last one of the tune | The one from before the tune |
| Timer C, tune with effect 3 | The last one of the tune | 192 if its prescaler is 64, as under TOS |

The core finds the count of Timer D at init ([BINARIES.md
2.7](BINARIES.md#2-the-sndh-core)). At 9,600 baud this is about 2,200
cycles, once for each start of such a tune. A timer that a tune claims
and releases while it plays also has its count again after the release.

**A program keeps the serial port on.** Before, a `.PRG` switched the
interrupts of the serial port off while it played. Now TOS can receive
and send bytes during a tune. If a subtune or its frame timer uses Timer
D, the port has another speed, so the program masks these interrupts
until the next subtune ([BINARIES.md
4.14](BINARIES.md#4-the-program-stub)).

**The floppy drives are for the host.** The player writes registers 0 to
13 of the YM2149 and the timers of the tune. [BINARIES.md
2.13](BINARIES.md#2-the-sndh-core) lists the hardware that it writes,
and what a host must know of Timers C and D. The tests now stop at a
write to the ports of the YM2149 or to an interrupt of the host, and at
a read of the floppy controller or the serial port.

**Sizes.** A linked player with effect 1 is 62 bytes larger, one with
effect 3 is 24 larger, and one with a claim list 36. A player without
them has the same size as before.

### 0.47.0, 2026-12-27

[v0.47.0](https://github.com/odipar/YMXR/releases/tag/v0.47.0)

The longest play call of a tune in DTX7, the default format, is shorter.
YMXR requires [DTX
0.19.7](https://github.com/odipar/DTX/releases/tag/v0.19.7) and [YMXS
0.19.3](https://github.com/odipar/YMXS/releases/tag/v0.19.3). The player
and the format of a tune file are those of 0.46.0.

**Pack a tune again for the shorter call.** A play call has the work of
its row and the advance, which refills a column. The tools now calculate
the cycles of each row, and DTX puts a long refill in a row with few
other cycles. The table has the longest play call in cycles, as the mean
of the tunes. The mean call is as long as before.

| Tunes in DTX7 | 0.46.0 | 0.47.0 | One tune |
|---|---:|---:|---:|
| Eleven dumps of `ym/test`, all passes | 2,777 | 2,575 | Up to 22% shorter |
| The same with `-k2` | 2,378 | 2,160 | Up to 21% shorter |
| [Ten tunes](dtx7/measurements.md#the-longest-call-since-0470), 3,000 frames each | 4,049 | 3,319 | Up to 25% shorter |
| The same with `-k2` | 3,527 | 3,101 | Up to 22% shorter |

In these measurements the longest call of each tune is at most as long
as before.

**The flag `-extraN`** is new ([tools.md
4.9](tools.md#4-the-packers-flags-the-padding-and-the-fill)). It is the
limit on the additional bytes of the packed columns, in thousandths, and
10 by default. The tune files of the eleven dumps have 0.7% more bytes,
and twelve SNDH files 0.2%. A higher N can make the longest call shorter
again ([playback costs](performance.md#playback-costs)).

**Older tools.** The tools of 0.44.0 and 0.45.0 also read DTX7, but
report an error for most of the new files, because the columns have their
refills in another order. Those of 0.46.0 read them. The message is:

    column 0 maps to slot 5, and the slots are numbered in the order of their first columns: 0 is the next

**Packing** needs about 6% more processor time, and about 20% for a tune
with a loop whose length is not a multiple of 32 rows. It also needs
more memory: 640 MB in place of 407 for Eeyore, which has 98,304 rows.

**With YMXS 0.19.3** the import of a dump and the check of a tune are
different in these cases:

- A damaged archive is an error. It could become another tune, with exit
  code 0.
- Where two effects of a dump set one register, the tune has one of them
  (YMXS, ym.md 7.3). `ymxr-check` has the same rule. Before, two timers
  could write the volume of one voice in turn. Convert such a dump again.
- A tune where a change after a deferred start has a rate above 125,000
  ticks a second is an error.
- `ymxs-check` also has the warnings of an effect that goes on in the
  loop.

The [notes of YMXS 0.19.3][ymxs-0193] have the rest.

[ymxs-0193]: https://github.com/odipar/YMXS/blob/v0.19.3/doc/RELEASES.md#0193-2026-12-27

### 0.46.0, 2026-12-27

[v0.46.0](https://github.com/odipar/YMXR/releases/tag/v0.46.0)

DTX7 is the default format of the tools, and 85 issues from a review of
the player, the linker, the tools and the documents are closed. YMXR
requires [DTX
0.19.6](https://github.com/odipar/DTX/releases/tag/v0.19.6) and [YMXS
0.19.2](https://github.com/odipar/YMXS/releases/tag/v0.19.2). The format
of a tune file is that of 0.45.0. SNDH files and programs from earlier
releases play as before, because the player is in them.

**Without a format flag the tools write DTX7.** It was DTX3. A host
player reads one format, so write all its tunes again with the player,
or use `-dtx3`. These are the sizes of twelve tunes together, the eleven
dumps of `ym/test` and one tune of YMXS, in bytes:

| Files | 0.45.0 | 0.46.0 |
|---|---:|---:|
| Tune files, `ymxs-to-ymxr` | 60,524 | 38,468 |
| SNDH files, `ymxs-to-sndh` | 179,298 | 164,938 |
| Programs, `ymxs-to-prg` | 231,426 | 218,386 |

The player and the workspace of DTX7 are larger. An SNDH file has both
in it, so the SNDH files of the six smallest tunes are 380 to 1,288
bytes larger than before. With `-dtx5 -k1` the twelve SNDH files are
155,726 bytes ([the size of each output](choice.md)). The mean play call
of the eleven dumps is 886 cycles, where it is 1,244 in DTX3, and the
longest is 3,792 in place of 4,610 ([playback costs](performance.md)).

**Convert these tunes again.** The converter of 0.45.0 wrote a fault in
their files:

| A tune with | The fault |
|---|---|
| A start after a `restore`, at the same rate as before | The start is silent |
| Another rate in a row after the end of a source that plays once | Its timer starts again |
| A change of the mapping in the loop, where the timer plays on another voice than in the first pass | The change plays at a wrong volume |
| A dump with samples of 8 bits, or a YM3b dump with a loop | [Which imports changed](#changed-imports) |

**Make these SNDH files and programs again.** In the first three cases
the linker left out code that the player needs:

| A file with | What the player did |
|---|---|
| One timer with the handlers for short loops, and a short loop on another timer without them | It repeated a row of the loop, or left the loop out |
| A row that changes the cut and the mapping of a running source | It wrote into its code |
| `-buffered`, and a source that plays once on a timer that a tune of the file cuts | The first tick ran other code |
| `-restore`, and two effects that start in the row after the repeat row | From the second pass on, it used a timer of the host |

**Ticks wait less for the effects of other timers.** In 0.45.0 a start
of a source with three columns blocked all interrupts for 1,126 cycles,
and a recut for up to 4,108. A digidrum at 8,000 ticks a second has a
period of 1,003 cycles, so it could lose a tick. These operations now
block only the timer of the effect, and each voice has its sync
separately. [The longest wait of a
tick](performance.md#the-longest-wait-of-a-tick) has the cycles for 22
operations. Every kind of tick costs the same as in 0.45.0.

**After a program** the computer is as it was before. In 0.45.0 the
keyboard and the mouse did not work if a byte had come in at the MIDI
port, the serial port had another speed if the tune used Timer D, and
TOS wrote the first text of the next program to memory that was free.
The light of the drive now goes out when a program from a floppy disk
plays. When a tune stops, port A of the YM2149 remains an output. It has
the drive select, and was an input for 492 cycles.

**Rows that played wrong.** Each of these had a fault in a rare order of
rows: a start without a count or after a restore, a restore after copy
from frame, a deferred start beside syncs or after a loop of more than
14 minutes, and with `-buffered` a cut, a mapping or a change of the
prescaler beside a deferred start.

**A rule for hosts of the buffered player.** An interrupt must not call
init or exit while advance runs ([buffered.md](buffered.md)). Such a call
ends in a crash or in wrong registers, in earlier releases too. Only the
rule is new.

**The tools report more errors.** `ymxr-check` reports a packed source,
rings that the player does not reach, and a drum that stops too early or
starts twice. A damaged file is an error in one line in the Java tools
too, and so is a flag with a wrong value. Each tool of YMXR reports a
write that fails, with exit code 2.

**A program is longer.** In DTX3 the programs of the twelve tunes are
114 to 190 bytes longer than those of 0.45.0, and the SNDH files 4 to 80
bytes.

**Playing in Hatari.** With TOS 2.06 `ym/play.sh` plays the first sound
after about 6 seconds, where it was 88.

**The WebAssembly package** needs Node 18.14 or later. It now also runs
in a project of CommonJS modules.

### 0.45.0, 2026-12-23

[v0.45.0](https://github.com/odipar/YMXR/releases/tag/v0.45.0)

A program with tunes of different rates plays each tune at its rate, and
the ticks in a program wait less for its frame timer. YMXR requires DTX
0.19.4 and
[YMXS 0.19.0](https://github.com/odipar/YMXS/releases/tag/v0.19.0), the
same as 0.44.0. Tune files, SNDH files and programs from earlier
releases play as before.

**Each tune in a program has the timer setting for its rate.** In 0.44.0
a program with tunes of different rates had one clock for all of them,
of 200 calls a second for 50, 88 and 124 Hz. A row at 124 Hz could only
come 5 or 10 ms after the one before. Now each tune plays with the timer
setting of a program with that tune alone ([BINARIES.md
4.15](BINARIES.md#4-the-program-stub)). These are the shortest and the
longest time between two rows in Hatari, in a set of nineteen tunes:

| Rate | Tunes | 0.44.0 (ms) | 0.45.0 (ms) |
|---|---:|---:|---:|
| 50 Hz | 17 | 19.77 to 20.22 | 19.86 to 20.18 |
| 88 Hz | 1 | 9.98 to 15.02 | 11.33 to 11.38 |
| 124 Hz | 1 | 4.91 to 10.08 | 8.00 to 8.12 |

A timer cannot count every rate exactly. At 124 Hz the tune plays 124.12
rows a second, and at 88 Hz 88.07.

**A tune in such a program can use Timer C for its effects.** It then
plays from Timer D, and the other tunes from Timer C. In 0.44.0 this was
an error. It is still one if the effects of one tune use both timers.
An SNDH file has one clock for all its tunes, as before, so there Timer
C must be free in every tune if a rate differs from 50 Hz.

**One program stub.** `YMXR_prg.bin` is 4,254 bytes and also plays sets
with different rates, so a release no longer has `YMXR_prg-mixed.bin`. A
program is 148 bytes larger than in 0.44.0, or with different rates 176
bytes and another 14 for each tune.

**The stripe of Timer C is cyan.** With `-raster`, a tick on Timer C was
white over black, and so is the text of a program. The colours of the
other timers are the same as before ([the raster
monitor](performance.md#the-raster-monitor)).

**A program with `-perf` plays every frame.** The yellow band of a frame
with many ticks lasts until the VBL. If that came while the program
counted a line of the band, the next frame did not play. One tune lost 8
of 3,936 play calls in this way. The HBL handler now runs at level 4, so
that the VBL waits for it ([BINARIES.md
4.12](BINARIES.md#4-the-program-stub)).

**A tick of an effect waits less for the frame timer of a program.** The
handler of that timer now lowers the interrupt level in its first
instruction, and not after it has counted for the next row. It also has
fewer instructions, and at 50 Hz a tick of it needs 183 cycles in place
of 192. These are the cycles that a tick waited if it was due when the
handler started, in two tunes in Hatari with that timer on Timer D
([BINARIES.md 4.8](BINARIES.md#4-the-program-stub)):

| Timer | 0.44.0, mean | 0.44.0, longest | 0.45.0, mean | 0.45.0, longest |
|---|---:|---:|---:|---:|
| A | 103 to 122 | 176 | 20 to 23 | 160 |
| B | 115 to 117 | 356 | 22 to 25 | 356 |
| C | 129 to 133 | 636 | 24 to 25 | 420 |

**The raster monitor in Hatari shows the top of the screen in black.** If
a tick began in the first 64 cycles of a frame, Hatari drew the frame
before with the colour of that tick, from the top down to the next tick.
A film of 18 tunes had 20 such pictures, with 11 to 190 lines in one
colour. On an ST these lines are black. The VBL handler of a program now
writes the background before the first visible line ([BINARIES.md
4.7](BINARIES.md#4-the-program-stub)).

### 0.44.0, 2026-12-23

[v0.44.0](https://github.com/odipar/YMXR/releases/tag/v0.44.0)

DTX7, a table format for less memory and fewer cycles, a shorter play
call and shorter ticks, and smaller tunes from dumps. YMXR requires DTX
0.19.4, which packs with MAAT 0.5.4, and
[YMXS 0.19.0](https://github.com/odipar/YMXS/releases/tag/v0.19.0). An
SNDH file or a program that was made with 0.43.0 plays as before.

**DTX7.** `-dtx7` packs the table of a tune as DTX7 of DTX 0.19.4. All
columns that change are then in one MAAT file of format version 5
([SPEC.md 3.3.3](SPEC.md#33-the-tune-file)). Ten tunes together needed
17.7% less memory than with DTX3, and a play call 25.0% fewer cycles on
average ([dtx7.md](dtx7.md#summary)). The mean play call is the shortest
of all variants, but the longest call can be shorter with DTX6. Without
a flag the table is still DTX3.

With `-dtx7` these flags differ
([tools.md 4.9](tools.md#4-the-packers-flags-the-padding-and-the-fill)):

| Flag | With `-dtx7` |
|---|---|
| `-kK` | 1, the default, or 2 |
| `-mN` | The nearest multiple of 32 bytes from 64 to 256 |
| `-periodQ` | Ignored: the period is always 32 rows |
| `-copies[S]` | Ignored |
| `-capT` | Ignored |

`ymxr-multi -dtx7` keeps the unit of each tune, but packs a table of
unit 4 at 2, with a note.

**One DTX7 tune with its player needs less memory.** The reader in an
SNDH file or a program of one tune can have two rings in a page of 256
bytes, and its state block is then smaller. `ymxs-to-sndh` and
`ymxs-to-prg` pack one tune for this reader, with the state block in the
price of each ring. The new flag `-pairs` does the same in
`ymxs-to-ymxr`, `ym-to-ymxr` and `ymxr-check` ([tools.md
4.9](tools.md#4-the-packers-flags-the-padding-and-the-fill)). At unit 1
the files and the state blocks of ten tunes are 3.4% smaller together,
and the mean play call is 0.9% longer
([measured](dtx7/measurements.md#one-tune-with-its-player)). A host
player and a file with several tunes have one ring in a page, because
their tunes share a state block.

**A limit on nested calls.** In DTX5 to DTX7 a packed column can call
parts of itself. The new flag `-dD` sets the most calls that are open at
once, 1 to 255 ([tools.md
4.9](tools.md#4-the-packers-flags-the-padding-and-the-fill)). The
default is 6, as before.

**The scripts read all flags for the packer.** `bin/ymxr-set` now also
reads `-periodQ`, `-dtxV`, `-capT` and `-dD`, and packs a set with
`-dtx7` at unit 1. `ym/play.sh` and `ym/play-ymxs.sh` read `-dD` and
`-pairs` ([tools.md 16](tools.md#16-the-scripts)). With `-dtx7`,
`ym/play.sh` packs a single dump for a reader with two rings in a page,
as `ymxs-to-prg` does with one tune.

**A set needs a front less often.** In DTX7 the tables with 30 and with
34 columns have the same period. An SNDH file with both shares one reader
without a [front](BINARIES.md#3-the-sndh-file).

**Which releases read a DTX7 table?** This one and later. The tools of
0.43.0 report it as an error. For a game, write the host player again
together with the DTX7 tunes, because a host player has the reader of
one variant.

**In a browser or Node, workers pack a DTX7 table.** For a large tune,
`ymxs-to-ymxr`, `ymxs-to-sndh` and `ymxs-to-prg` of the WebAssembly
module divide the work over up to eight workers ([tools.md
20.6](tools.md#20-a-release)). The file is the same byte for byte. In a
browser on a computer with ten processors, five tunes needed 0.8 to 67
seconds, and 2.3 to 192 on one thread. The workers need more memory: in
Chrome, a set of five tunes needed 580 MB, and 208 MB on one thread.

**An export continues if a worker does not load.** One thread then packs
the columns, and the report has a warning. In 0.43.0, `ymxs-to-prg` in a
browser ended with an error.

**Init reads a DTX7 table.** It finds the column map and the rings of
such a table, and the program stub the bar column. This makes each core
12 bytes longer, and each stub 14.

**A shorter play call and shorter ticks.** A frame of the tunes in
`ym/test` costs 12% to 28% less, and 22% to 45% less with `-dtx7`
([before and after](history/opportunities.md#in-the-player)). In the
player:

| Part | Cycles less |
|---|---|
| The play call of an SNDH file | 272 |
| The same for a tune that plays once | 190 |
| The same in a buffered core | 164 |
| The advance of a buffered core, in a tune that repeats and has no claim list | 24 |
| Each tone period that a row leaves as it is, or of which it sets the fine byte alone | 4 |
| The envelope, in a row that leaves it as it is | 34 |
| The same in a tune that never sets it | 94 |
| Each effect that a row leaves as it is, in a linked player | 12 to 44, or 56 with the lookup |
| A square that starts over a running one, in a core without a ring | 162 to 186 |
| A remap of a square, in a core with the lookup | 66 to 70 |
| A tick that writes a row, on the timer of the tune with the highest priority | 16, or 8 in a tune with one timer |
| A tick of a square | Another 8 |
| The play call in a [program](history/68k-optimizations.md#prg-register-save) | 192 |

A row that sets the target of an effect costs 20 cycles more. A linked
player without the lookup and without deferred starts is 198 bytes
larger, and one with effects 454 to 560 in the tunes of `ym/test`. The
entries of a core and the order of the writes to the chip are as they
were. If a game has a handler with a higher priority than the timers of
the tune, that handler can start up to 20 cycles later than before.

In a buffered core the advance now prepares the start of a square. The
longest play call of `Synergy Credits` is 768 cycles instead of 1,044,
and the longest advance 324 cycles longer.

Init is longer, by 3,800 to 11,500 cycles in the tunes of `ym/test`, or
4% to 11%, because it now writes the end of every handler for the tune.

In a tune that uses Timer C, the play call now leaves the in-service bit
of that timer ([BINARIES.md 2.9](BINARIES.md#2-the-sndh-core)).

**A program for one timer has lean ticks.** If one of the tunes uses a
timer for its effects and none uses two or more, `ymxr-prg` and
`ymxs-to-prg` now select the core of `-lean` ([tools.md
13.1](tools.md#13-ymxr-prg)). A tick is another 16 cycles shorter: 397
cycles a frame in DBA 2, and 196 in Turrican - world 4-3. The program is
92 to 132 bytes smaller in five tunes of `ym/test`, and writes the same
values to the chip. SNDH files and host players keep the ticks that they
had, because lean ticks also change the interrupts of the host. Buffered
programs, and those for tunes with several timers, are as before. For
one timer, `ymxr-sndh tune.ymxr | ymxr-prg` still makes a program
without lean ticks.

**Short loops have a handler for each row.** A linked player can have
these handlers for sources of 3 to 16 rows that repeat from row 0, such
as wavetables ([LINKER.md](LINKER.md#short-loops)). A tick then costs 24
cycles less, or 48 through a transformation, and a start costs more. The
tools that write an SNDH file, a program or a host player select them if
they save 100 cycles or more in a frame, and the report of `ymxr-sndh`
then has `a handler for each row of the short loops on` with the timers.
In one song a frame costs 1,917 cycles less and the file is 5% smaller,
and in another a frame costs 216 less
([measured](history/opportunities.md#short-loops)). With `-carried` or
`-buffered`, and in tunes with deferred starts or cuts, one handler
plays all rows of such a source.

**Registers that are never heard stay unset.** The first frame of a dump
sets every register. If the noise is off for every voice in the whole
tune, `ym-to-ymxr` and the tools for YMXS now leave out R6, and if no
voice uses the envelope, R11 to R13. In 68 dumps this makes the tune
files 2% and their state blocks 6% smaller, and a play call 26 to 173
cycles shorter. `ymxr-check` skips such a register.

**A period in silence stays unset.** Many tunes go on setting the period
of a tone while that tone is off or its volume is 0. `ym-to-ymxr` now
leaves such a period out, and R6 while no voice has noise ([YMXS,
SPEC.md 6, rule 5][silent]). In another sample of 68 dumps the tune files
become 5% smaller again, 470,536 bytes in place of 496,636. The row in
which the tone is heard again sets the period, so pitch and timing are
those of the dump. After the silence the wave can go on at another phase,
as it can between two starts of one tune. `ymxr-check` compares a period
in silence only in a row that sets it ([SPEC.md
6.4](SPEC.md#64-the-check)). For a tune from another writer see
`-unheard` below.

[silent]: https://github.com/odipar/YMXS/blob/v0.19.0/doc/SPEC.md#6-the-rules-a-writer-satisfies

**The conformance kit.** Because of these two rules eleven tunes of the
[kit](conformance/README.md) are new. Two of them now cover cases that
the dumps no longer have. `envelope` sets a shape with a period of 0, and
`fine-zero`, which was a dump, is built and has fine bytes of 0 in voices
that are heard.

**One source for a sample at several volumes.** The tools `ymxs-to-ymxr`,
`ymxs-to-sndh` and `ymxs-to-prg` replace a sample that is another one at
a different volume by that other one, with a transformation. They do so
if the files, the workspace and the player are then not larger together.
In one song of 17 this makes the tune file 46% smaller, 43,348 bytes
instead of 79,788, and its ticks need 4% more cycles, 667 a frame. The
other songs keep their files. `-separate` keeps a source for each volume,
and `-share` replaces the samples even if that needs more bytes
([tools.md 7.8](tools.md#7-ymxs-to-ymxr-ymxs-to-sndh-and-ymxs-to-prg)).
A tune with its first transformation needs a core with lookup, so use
`-separate` for a host whose core is without it.

**An init that returns -1 leaves the timers of the host.** Through 0.43.0
two errors were found too late. With a ring of fewer than two slots, a
buffered core had already stopped the timers that the tune uses, also
Timer C of the system. With mappings and a page area that is too small, a
lean core left the MFP in automatic end-of-interrupt mode. Init now finds
both errors before its first write to the MFP ([BINARIES.md
1.5](BINARIES.md#1-the-bound-tune)).

**A place reset while a start is pending.** A row can reset the place of
a source on a timer with a deferred start that is still pending. Through
0.43.0 the tick that makes this start could come inside the play call,
between the test for the start and the reset. The reset then wrote the
first row of the old source into the handler of the new one. That source
played the values of the old one, or the player crashed. The player now
tests the start again at the reset, at interrupt level 7. In a core with
deferred starts and without a ring, a row that resets a place without a
start costs 72 cycles more for this, and up to 314 while a start is
pending. `ym-to-ymxr` only writes immediate starts, so this is about
tunes from YMXS.

**`ymxr-layout` reads the files for a host.** These are the host player,
the host tune and the resident bank. Through 0.43.0 the message was `not
a file BINARIES.md defines`. The records are in [BINARIES.md 6.6 to
6.8](BINARIES.md#6-what-a-reader-reports), and the
[kit](conformance-binaries/README.md) for a reader has four more files.

**`ymxr-trace` writes its record while it makes it.** The memory does not
grow with the record. For a tune of 98,304 rows, with a record of 11 MB,
the tool needs 18 MB, which was 57 MB. The record is the same byte for
byte. The summary line now comes after the record.

**The Java `ymxr-layout` reads a damaged offset as the Go one does.** For
an offset or a size of 2 GB or more it wrote a negative number, and for
an SNDH file without a subtune it printed a stack trace.

**`-unheard` leaves out what nobody hears.** `ymxs-to-ymxr`,
`ymxs-to-sndh` and `ymxs-to-prg` have this new flag. It leaves out the
periods that rows set while the tone or the noise is silent, and the first
row after the silence sets the period where it has changed. Each heard row
keeps its pitch. The four YMXS tools for structures have the same flag
([tools.md 7.2](tools.md#7-ymxs-to-ymxr-ymxs-to-sndh-and-ymxs-to-prg)).

### 0.43.0, 2026-12-22

[v0.43.0](https://github.com/odipar/YMXR/releases/tag/v0.43.0)

A resident bank for the tunes of a game, clear errors for damaged input,
and documents that are easier to read. YMXR requires
[YMXS 0.18.0](https://github.com/odipar/YMXS/releases/tag/v0.18.0) and
DTX 0.18.0. An SNDH file or a program that was made with 0.42.0 plays as
before.

**A resident bank for a game.** Tunes of one game often have the same
source tables. `ymxr-sndh -bank` writes those tables to one file, the
bank, which the game loads once
([BINARIES.md 7.7](BINARIES.md#7-the-host-player-and-the-host-tune),
#543). Make the host player and the host tunes with `-useFILE`, in which
FILE is the bank, and pass its address to init in `d3.l`. If all tunes
are in memory, the 50 tunes of Turrican need 22,098 bytes less, and the 7
of Synth Dream 16,950 bytes less. These figures include the larger
player. Without `-useFILE` every byte of a host tune is as before.
`68k/examples/game.S` can pass a bank to init. Its variables are now 14
bytes, and were 10.

**Init of every core changed.** It reads the offset of a source table as
a signed number, so that a table can be below the tune in memory. Five
bytes differ in each core, and the length is the same. Play and the ticks
did not change.

**Input that is an error now.** Each of these is one line and an exit
code (#542, #549).

| Input | Through 0.42.0 | From 0.43.0 |
|---|---|---|
| `-kK` with K other than 1, 2 or 4 | `ym-to-ymxr` added rows up to a multiple of K first, which could use all memory | Exit 2, before the input is read |
| A damaged `-lh5-` dump | A stack trace, or zero bytes to the end | Exit 1 |
| A dump of more than 1,048,576 frames, or a YMXS tune of more rows | Memory by the count | Exit 1 |
| A tune file with a table of more than 1,048,768 rows ([SPEC.md 3.3.3](SPEC.md#33-the-tune-file)) | More than 2 GB of memory | Exit 1 |
| A YMXS file that is not UTF-8 | Each such letter was replaced | Exit 1, with the line and the byte. Save the file as UTF-8 |
| An SNDH file with an offset past its end, to `ymxr-prg` | A stack trace | Exit 1 |

Only the Go tools are in the packages. The Java tools now also report a
digit of another script in a flag, such as `-r` with an Arabic 3, as the
Go tools did.

**Fixes.**

| Fault through 0.42.0 | From 0.43.0 |
|---|---|
| `ymxr-prg` crashed on a tune with a source that has no marker (#542) | It writes the program |
| `ymxr-check` and `ymxr-bind -lazy` were slow on a very long tune (#542) | A tune of 458,932 rows is checked in 0.2 seconds, which was 56 |
| `ymxr-layout` wrote `&`, `<` and `>` in a text as escapes, and an emoji as text that is not JSON (#549) | It writes the three as they are, and the emoji as its two `\uXXXX` |
| A no-break space at an end of a tune's name was removed (#549) | It is part of the name ([SPEC.md 3.3.2](SPEC.md#33-the-tune-file)) |

**Documents and help.** The documents, the comments in the code and the
text of `-help` are in plainer words, and were checked against the code
(#544 to #547). BINARIES.md has two new figures of the parts in memory
(#542). [opportunities.md](history/opportunities.md) has ideas for later
savings (#550).

### 0.42.0, 2026-12-22

[v0.42.0](https://github.com/odipar/YMXR/releases/tag/v0.42.0)

A player for a game, one DTX reader for an SNDH set, the DTX6 table
format, and a program that shows the tune it plays. YMXR requires
YMXS 0.17.0 and DTX 0.18.0. Every core and stub changed except the
mixed-rate clock: make an SNDH file or a program again for the fixes
below.

**One player for a game.** `ymxr-sndh -host` writes one player for the
tunes a game loads and frees itself, and `ymxr-bind -host` writes each
tune (#535,
[BINARIES.md 7](BINARIES.md#7-the-host-player-and-the-host-tune)). The
game calls init, exit and play at 0, 4 and 8, as in an SNDH file. Init
reads the tune in `a5`, at any even address, and the workspace in `a6`.
A tune far from the player plays at the cycles of a near one: init
copies the part the ticks read into a room behind the player.
`68k/examples/game.S` starts a tune, plays it and stops it.

**One reader and a room in an SNDH set.** An SNDH file of tunes whose
tables differ in their period alone has one DTX reader, where it had one
for each period. In a set past the 32,767 bytes a PC-relative tick
reaches, init copies the subtune that starts, with the source tables it
reads, into a room within the reach, and the largest subtunes play in
place (#539). Both add a [front](BINARIES.md#3-the-sndh-file) of 250
bytes before the core, flags bit 8 in its descriptor. Play costs the
same. A set that read its rows through absolute addresses saves 12
cycles on each tick that reads a row. Every other file is written as
before, byte for byte.
See [a set with a front](performance.md#a-set-with-a-front).

**DTX6.** `-dtx6` packs a tune's table as DTX6 of DTX 0.18.0: DTX5's
layout with each live column in MAAT's jump form, through a ring of 256
bytes (#531). On ten tunes the mean play call is 1,773 cycles against
2,036 under DTX5, and the files and state blocks are 436,496 bytes
against 423,332 ([dtx6.md](dtx6.md)). A player of 0.41.1 reports a DTX6
table as an error.

**The tune on the screen.** A program prints the details of the subtune
that plays: its author, composer, writer, length and notes (#533, #540,
[BINARIES.md 4.13](BINARIES.md#4-the-program-stub)). The author has a
line where it differs from the composer. In `ymxs-to-prg` the comments
of a YMXS 0.17.0 tune are its notes, and `-noteTEXT` sets a note in
their place. A length reads `3:21 at 88 Hz, once` and fits one line of
the 39 columns of low resolution. Where every text fits under the list
it is there. Otherwise DOWN and UP turn the pages, and LEFT and RIGHT
select a subtune. The screen is black with white text, and the program
restores the palette at its end.

**The load of a frame.** `-perf` writes the bar column of a tune file of
version 16 ([SPEC.md 1.13](SPEC.md#113-the-bar)). A program of `-perf`
plays from the VBL at 50 Hz and paints the bands from the HBL: red while
play runs, then a yellow bar of 2V lines for the ticks of the frame
(#522). The bar has the same height on the buffered core as on the plain
one (#525). [Read the bands](performance.md#reading-the-bar). `-raster`
colours the ticks of each timer, in colours that differ from one another
over white and over the bands (#527).

**A sound effect over the buffered player.** `68k/examples/sfx.S` plays
a tone on voice A over a tune (#526, for #520). Right before the play
call it writes the effect's registers into the register block of the
frame that call plays ([buffered.md](buffered.md)). The player is
unchanged.

**One importer.** `ym-to-ymxs` is the command of
[YMXS 0.17.0](https://github.com/odipar/YMXS/releases/tag/v0.17.0), and
`ym-to-ymxr` reads a dump through the same importer (#532, #528). Both
packages write the same structure and the same report for a dump, and
`ym-to-ymxs` copies a dump's comment to the tune's comments.

**A script may need a change.**
[Changed imports](#changed-imports) lists every import that changed.

| Call | Through 0.41.1 | From 0.42.0 |
|---|---|---|
| Two repeat options | `ym-to-ymxs` used the first. `ym-to-ymxr` played once for any `-r`, otherwise used the last | Exit 2 |
| `-rRR`, RR the frame count | Play once | Exit 2. Use `-r` to play once |
| `-rRR`, RR above the frame count | Exit 1 | Exit 2 |
| COMM of `ymxs-to-sndh` and `ymxs-to-prg` | The first tune's composer | The first tune's author, or its composer for an empty author |

**Fixes.** Make each buffered SNDH file, program and host player again.
A file written with `-carried` plays as before.

| Fault through 0.41.1 | From 0.42.0 |
|---|---|
| A linked buffered player could set a volume register to 0 where a source under a cut starts deferred (#538) | The link keeps the table of the counted handlers |
| Init of a linked buffered player wrote 4 bytes into other code where one effect deferred a start and another deferred none (#538) | Init, a stop and a restore skip the deferred start of an effect that defers none |
| A frame inside a tick on a timer of lower priority could start the tick's source at its second row (#524) | The tick steps its place before it lowers the interrupt level |
| A program playing from Timer D kept TOS's VBL handler, which on TOS 2.06 could stop the advance of a buffered core once Timer C stopped (#523) | The VBL returns at once while a timer plays |
| `ymxr-node.mjs` under Node 23.3.0 could write its output and then hang (#537) | It exits once the output is written |

**Documents.** The README explains conversion and playback and credits
the included decoders (#519). A new document has the layout of those in
`doc/`, and `AGENTS.md` defines it (#530).

### 0.41.1, 2026-12-18

[v0.41.1](https://github.com/odipar/YMXR/releases/tag/v0.41.1)

Fixed zero yellow bars without a claim list (#517). In 0.41.0, `ymxr-sndh
-perf` and program tools omitted the claims block unless `-carried` kept
it. In 0.41.1 monitor init sets load bits from effects. The list overrides
them when present.

Each of 48 monitor cores grew 10 bytes. Play instructions, 48 other cores
and stubs match 0.41.0. The rig requires at least one turn for monitored
runs with at least one tick per call.
