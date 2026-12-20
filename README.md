# YMXR - a chiptune format and player for the Atari ST

## Read this first

**AI wrote most of YMXR.** Claude (Anthropic's Claude Code) wrote the two
tool trees, the 68000 player and the two files around it, the tests, the
emulation rig and most of these documents. Robbert van Dalen directed the
work: he requested, read and merged every change. [LICENSE](LICENSE) sets
the terms, and its attribution records who did what. This section informs
the reader's decision to use software written this way.

YMXR builds on older work. DTX defines the table and the 68000 readers a
tool binds a tune with, and the ST4 compressor beneath DTX derives from
Einar Saukas's ZX1. Arnaud Carré defined the YM5 and YM6 register-dump
formats, and SNDH is the Atari ST scene's shared music container.

## What YMXR is

YMXR plays chiptunes on the Atari ST. It converts a YM dump, the sound
chip's registers recorded one frame at a time, into a tune file, and a
tune file into an SNDH file or a TOS program for an Atari ST or an
emulator. The 68000 player writes the YM2149 once a frame and runs effects
on the timers of the MC68901 (MFP) at rates above the frame rate.

The format encodes a YMXS tune as DTX tables and defines how each column
reaches the YM2149 or the MFP.

## Getting started

The [releases](https://github.com/odipar/YMXR/releases) ship the sixteen
tools, twelve of YMXR and four of YMXS, as executables for Windows, macOS
and Linux, on x64 and arm64, one zip a platform. Each writes its calls and
flags with `-help`. This call makes a program that plays a dump:

```bash
ym-to-ymxs < tune.ym | ymxs-to-prg > TUNE.PRG
```

`TUNE.PRG` runs on an Atari ST or under Hatari, an Atari ST emulator, and
plays until SPACE or ESC. A checkout has the same tools under
[`bin/`](bin); [`ym/play.sh`](ym/play.sh) converts a dump and plays it
under Hatari in one call, and [`ym/test/`](ym/test) has eleven dumps to
try.

## Converting and playing

```bash
bin/ym-to-ymxr < tune.ym > tune.ymxr
bin/ymxr-sndh -t"The title" < tune.ymxr > tune.sndh
bin/ymxr-prg < tune.sndh > TUNE.PRG

bin/ym-to-ymxs < tune.ym | bin/ymxs-to-prg > TUNE.PRG
bin/ymxs-to-prg -lazy -restore one.ymxs two.ymxs > SET.PRG
bin/ymxr-prg one.ymxr two.ymxr > SET.PRG
bin/ymxr-multi one.ymxr two.ymxr | bin/ymxr-sndh | bin/ymxr-prg > SET.PRG
bin/ymxr-set one.ym two.ym > SET.PRG
bin/ymxr-trace -r4 < tune.ymxr
ym/play.sh tune.ym
```

A tune file has tables alone. An SNDH file adds DTX's reader and the
player, and a TOS program plays the SNDH file on a bare machine.
The tools link the player for the subtunes by default. Pass `-carried`
to write the full core selected by the switches ([LINKER.md](doc/LINKER.md)).
[`bin/ymxr-set`](bin/ymxr-set) runs those calls over a set of dumps with
the Go tools ([tools.md](doc/tools.md) 16.6). Timer C is the default
where the tunes leave it free, and a set with a non-50 Hz subtune requires
Timer C. `-raster` marks each tick on the screen, and `-perf` paints the
load of each frame from the VBL ([performance.md](doc/performance.md)).

`ymxr-check` compares a converted tune with its dump, and reads the source
and mapping columns of a tune file alone against rule 2(b) and the mapping
column of a stop against rule 3(c) of the specification. `ymxr-trace`
prints the frame record the conformance kit uses. A release also has the
sixteen as one WebAssembly module, which a web page runs in a worker
([wasm/README.md](wasm/README.md)). A tool writes its output to standard
output and its report to standard error; `-silent` drops the report and
the summary and keeps the output and the notes ([tools.md](doc/tools.md)
3.3).

## Words used here

| word | definition |
|---|---|
| YM dump | a YM5 or YM6 file: the registers of the YM2149, recorded one frame at a time |
| tune file | the values fixed for a tune, its name, its DTX3, DTX4 or DTX5 table, one DTX1 table a source and, in version 10, its transformations, in one file |
| SNDH file | tunes with DTX's reader and the player added, in SNDH, the Atari ST scene's shared music container |
| TOS program | an SNDH file behind a program stub, which runs on an Atari ST |
| player | the program that reads the tune's table one row a frame, writes the columns that row sets to the YM2149 and the MFP, and at each tick of a timer writes one row of its source |
| frame | one call of the player, at the tune's rate |
| tick | one interrupt of a timer, at the rate of an effect |
| conformance kit | the tune files under `doc/conformance/tunes`, each with its table unpacked beside it, that an independent reader is written against |

## Reading and playback

The host calls the player at the tune's frame rate. A frame applies an
unpacked row of the tune: the effect columns, then the register columns.
The MFP's interrupts run the tick at each effect's rate.

```mermaid
flowchart TD
    host[Host: frame clock] -->|frame| frame[Player: apply tune row]
    dtx[DTX3 tune table] -->|unpack row| frame
    frame -->|register columns| ym[YM2149 sound chip]
    frame -->|start / stop / rate| mfp[MC68901 MFP timers]
    frame -->|start / remap| mapping[Active mapping per effect]
    tables[Optional transformation tables] -->|prepare lookup at frame| mapping
    mfp -->|tick| tick[Player: read source row]
    source[DTX1 source tables] -->|row at place| tick
    mapping -->|identity or selected lookup| write[Map last value; preserve other values]
    tick --> write
    write -->|target registers| ym
```

A tick writes a source row through its target and advances the *place*.
At the last row, detected by a marker or row count, it repeats the source,
stops its timer, or installs a pending deferred start. [SPEC.md](doc/SPEC.md) sections
4 and 5 define the order and where a tick may fall. A YMXR reader records
the frames instead of writing the chips, and its record leaves the ticks
out (section 7).

Transformation lookups are optional. Mapping 0 writes source values
unchanged. In version 10, an effect can select a lookup table for its
target's last value: sample volume, for example. A remap can fade a sample
while playback continues from its current place. [writing.md](doc/writing.md)
5.7 covers uses and encoding; [SPEC.md](doc/SPEC.md) 1.10, 2.1.5 and 3.4
define the column, tick processing and table layout. SNDH tools select a
core with lookup support when required.

## The documents

To write a player, start with [requirements.md](doc/requirements.md),
[SPEC.md](doc/SPEC.md) sections 1 to 5 and [BINARIES.md](doc/BINARIES.md);
to write a reader, SPEC.md sections 1 to 3 and 7, then the [conformance
kit](doc/conformance). Read SPEC.md beside [YMXS's
specification](https://github.com/odipar/YMXS/blob/main/doc/SPEC.md). To
run the frame procedure in a host's main loop and keep the play call
short, see [buffered.md](doc/buffered.md).

| document | contents |
|---|---|
| [requirements.md](doc/requirements.md) | format and repository requirements |
| [SPEC.md](doc/SPEC.md) | columns, frames, ticks, writer rules and reader output |
| [BINARIES.md](doc/BINARIES.md) | binary layouts, assembly and host calls |
| [buffered.md](doc/buffered.md) | the buffered core: the advance, the ring of slots, the host's side, and the play call against the core without the ring in figures |
| [doc/conformance/](doc/conformance) | independent reader tests |
| [writing.md](doc/writing.md) | producing tune files from a tracker or converter |
| [tools.md](doc/tools.md) | commands, flags, reports and exit codes |
| [ymxs.md](doc/ymxs.md) | conversion through YMXS |
| [glossary.md](doc/glossary.md) | term definitions |
| [terminology.md](doc/terminology.md) | chip and format terminology |
| [performance.md](doc/performance.md) | measured playback costs |
| [sync.md](doc/sync.md) | the sync of a voice: the tick's code and the tone generator's steps |
| [claims.md](doc/claims.md) | the design of claims and restores: the claim list a player performs at the end of a call, and the fill of the implicit timers |
| [lazy.md](doc/lazy.md) | the lazy core of release 0.26.0: a timer claimed a call before its first row, kept and restored |
| [experiments.md](doc/experiments.md) | experiments and measurements |
| [plan.md](doc/plan.md) | estimated costs and possible reductions |
| [sizes.md](doc/sizes.md) | linked player sizes and what makes them smaller |
| [dtx4.md](doc/dtx4.md) | ten tunes and three multi files as DTX3 and DTX4, with copies and a cap: file, state block and play call |
| [dtx5.md](doc/dtx5.md) | ten tunes as DTX3, DTX4 and DTX5: file, state block and play call |
| [RELEASES.md](doc/RELEASES.md) | release history |

## What is here

| source | contents |
|---|---|
| [`src/main/java/org/ymxr/`](src/main/java/org/ymxr) | the sixteen tools in Java, the reference: the converters, the check, the two records, the binder and the combiners, and YMXS's four over YMXS's classes |
| [`go/`](go) | the same sixteen in Go, the executables a release ships, and [`go/help/`](go/help) the text each writes for `-help` |
| [`bin/`](bin) | the sixteen as scripts, each writing standard output and reading standard input or the files named ([tools.md](doc/tools.md) 3.9), and `ymxr-set` runs the calls of a whole set (16.6) |
| [`68k/YMXR.S`](68k/YMXR.S) | the player; `YMXR_PERF` builds the raster monitor in |
| [`68k/player/`](68k/player) | the parts of the player, which `YMXR.S` includes in the order rmac assembles them |
| [`68k/YMXR_sndh.S`](68k/YMXR_sndh.S), [`68k/YMXR_prg.S`](68k/YMXR_prg.S) | the SNDH core around the player and the program stub, assembled once and combined with a tune by a tool |
| [`ym/`](ym) | the measurement and play scripts ([tools.md](doc/tools.md) 18), and [`ym/test`](ym/test), eleven dumps the tests run on |
| [`release/`](release) | the scripts that build and list a release |

## Building and testing

The Java tree needs Java 23, Maven and rmac, with DTX and YMXS installed
in the local Maven repository by `mvn install` in each checkout. The Go
tree builds with `go build ./cmd/...` under [`go/`](go) and fetches its
modules ([tools.md](doc/tools.md) 19).

| what runs | what it reads |
|---|---|
| `mvn test` | document consistency and style; dump conversion and replay; conformance files byte for byte; assembled cores, stub, SNDH and PRG layouts; Java/Go parity |
| [`68k/test/emu/test_ymxr.py`](68k/test/emu/test_ymxr.py) | emulated 68000 frames, timer programming and ticks against the specification model; corpus and build flags in [tools.md](doc/tools.md) 17 |

## Related repositories

[YMXS](https://github.com/odipar/YMXS) defines the tune a YMXR tune file
encodes, and how it plays. [DTX](https://github.com/odipar/DTX) is the
table format: `R` rows and `C` columns, every value `W` bytes, in one of
three variants. [YMX](https://github.com/odipar/YMX), the family this
repository belongs to, is a design document of how YMXS, YMXR, DTX and ST4
fit together. It was a format and a player until 0.10.1, and YMXR
replaces both.

## License

Anyone may implement the format. [SPEC.md](doc/SPEC.md) and
[BINARIES.md](doc/BINARIES.md) define it, and an independent writer,
player or reader owes only the acknowledgement of condition 2 of
[LICENSE](LICENSE): documentation that indicates the use of YMXR. The
player, the tools and the tests under `68k/`, `src/`, `go/`, `bin/`, `ym/`
and `release/`, and the executables and 68000 binaries of a release, are
free to use in any program, for any platform, commercial releases
included, on the same condition. Where a program ships a DTX image, its
documentation also indicates the use of ZX1 through ST4 through DTX. The
licence excludes the published music in the tunes under `ym/test` and in
the two conformance kits. LICENSE has the full terms and the notices that
cover the LHA depacker.

## Attribution

YMXR, its specification, its player, its tools and its tests are © 2026
Robbert van Dalen, written by Claude (Anthropic's Claude Code) under
Robbert van Dalen's direction.

[DTX](https://github.com/odipar/DTX), © 2026 Robbert van Dalen, is the table
format a tune is laid out in, and a release ships its 68000 images. Each
image has a decoder of [ST4](https://github.com/odipar/ST4), © 2026 Robbert
van Dalen, which packs a DTX3 table's live columns. The ST4 compressor
derives from the [ZX1](https://github.com/einar-saukas/ZX1) format and
algorithm by Einar Saukas (© 2021), with thanks to introspec/spke; the BSD
3-Clause License that covers it is in the licence files of ST4 and DTX.

Arnaud Carré (Leonard/Oxygene) defined the YM5 and YM6 register-dump
formats that `ym-to-ymxr` reads. The LHA depacker in `Lha.java` and
`go/ym/dump.go` is a port of the LZH code of the ST-Sound library by
Arnaud Carré, based on LZH code by Haruhiko Okumura (1991) and Kerwin F.
Medina (1996).

SNDH, the music container of the Atari ST scene, is the file structure
`ymxr-sndh` and `ymxs-to-sndh` write ([BINARIES.md](doc/BINARIES.md) 3).
