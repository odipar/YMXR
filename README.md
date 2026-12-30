# YMXR - play chiptunes on the Atari ST

YMXR packs your **[RhYMe](https://rhyme.st/)** music and the player into
one Atari ST program.

**AI wrote most of YMXR.** See [attribution](#attribution) and
[LICENSE](LICENSE).

<a id="play-a-tune"></a>

## Getting started

1. [Download YMXR](https://github.com/odipar/YMXR/releases) for Windows,
   macOS or Linux (x64 or arm64). Unzip it and add the tools folder to
   your `PATH`. The YMXS editing tools are included. macOS blocks tools
   that a browser downloaded, because they are not signed by a
   registered developer. Allow them once, in Terminal, with
   `xattr -dr com.apple.quarantine FOLDER`, in which FOLDER is the tools
   folder.
2. Save Steen's [*Hydrophobic Sealant*][song] as `hydrophobic.ymxs`. To
   play your music, export **YMXS** from [RhYMe](https://rhyme.st/) and
   use the name of that file.
3. Open a terminal in the song folder (Command Prompt on Windows).

```bash
ymxs-to-prg hydrophobic.ymxs > TUNE.PRG
```

The tool prints a report. The five warnings are about places in this
tune where two timers write one register, or where a silent voice gets a
tone period ([the rules of YMXS][rules]). `TUNE.PRG` is complete.

Copy just `TUNE.PRG` to the ST or a drive mounted in Hatari.
Double-click it on the Atari desktop. *Hydrophobic Sealant* plays
once. Press SPACE or ESC to exit.

[song]: https://raw.githubusercontent.com/odipar/YMXS/main/doc/tunes/hydrophobic.ymxs
[rules]: https://github.com/odipar/YMXS/blob/main/doc/SPEC.md#6-the-rules-a-writer-satisfies

<a id="converting-and-playing"></a>

## Compare two versions

[Create `loop.ymxs` in a spreadsheet][edit]. From the song folder,
combine the original and the edit.

```bash
ymxs-to-prg hydrophobic.ymxs loop.ymxs > SET.PRG
```

Run `SET.PRG`. The original plays first, then `Sealant loop` repeats.
Press 1 or 2 to switch between them, or use LEFT and RIGHT.

The screen lists the tunes. For the one that plays it prints the author,
composer, writer and length, then the comments in its file. DOWN and UP
turn the pages of a longer text. To print a note in place of the
comments, add `-note` for each tune, in the order of the files.

```bash
ymxs-to-prg "-noteThe original." "-noteA loop." hydrophobic.ymxs loop.ymxs > SET.PRG
```

To see how much of each frame the music uses, add `-perf` to
`ymxs-to-prg` on a 50 Hz colour display. Add `-raster` to see
individual timer ticks.
[Read the bands](doc/performance.md#the-raster-monitor).

[edit]: https://github.com/odipar/YMXS#edit-loop

<a id="choice"></a>

## Choose an output and its flags

[![Three questions lead to the output, and two to its flags](doc/choice.svg)](doc/choice.svg)

| End | Commands | Measured |
|---|---|---|
| A, one tune | `ymxs-to-prg tune.ymxs > TUNE.PRG` | *Hydrophobic Sealant*: 20,922 bytes |
| A, a set | `ymxs-to-prg a.ymxs b.ymxs > SET.PRG` | Twelve tunes: 52,798 bytes |
| B | `ymxs-to-sndh a.ymxs b.ymxs > MUSIC.SND` | Twelve tunes: 54,362 bytes |
| C | The command of B. Call init with the number of the tune | The twelve tunes in memory: 54,362 bytes |
| D | For each tune `ymxs-to-ymxr a.ymxs > a.ymxr` and `ymxr-bind -host < a.ymxr > A.YMT`. Once, with all tunes, `ymxr-sndh -host a.ymxr b.ymxr > PLAYER.BIN` | One of the twelve tunes in memory: 28,498 bytes |
| E | Those of D, with `ymxr-sndh -bank a.ymxr b.ymxr > GAME.YMI` after the tunes are packed, and `-useGAME.YMI` after each `-host` | Three tunes with the same sample of 6,000 bytes: 20,688 bytes on disk, and 32,514 as in D |
| F | `-k2` on each `ymxs-to-` command | The longest call is 8% to 32% shorter. One file of the twelve tunes is 5% larger |
| G | `-buffered` on `ymxs-to-prg`, `ymxs-to-sndh` or `ymxr-sndh -host`. A game or demo then calls [the advance](doc/buffered.md) in its main loop | The longest call is 64% to 85% shorter. An SNDH file is 4 to 7 KB larger |
| I | `-m64` on `ymxs-to-prg` or `ymxs-to-sndh` with one tune | *Hydrophobic Sealant* as an SNDH file: 20,880 bytes, and 23,644 without the flag |
| J | `-dtx5 -k1` on `ymxs-to-ymxr`, for all tunes of the game | One of the twelve tunes in memory: 25,298 bytes. The mean call is 56% longer |

All tunes of one host player have the same format and unit. Samples are
long if their second copies need more bytes than
[the bank adds](doc/BINARIES.md#7-the-host-player-and-the-host-tune). The
[sizes](doc/choice.md) are for twelve tunes, and the
[play calls](doc/performance.md) for eleven of them.

<a id="game-player"></a>

## Music in a game or demo

| Output | Command |
|---|---|
| SNDH music file with player | `ymxs-to-sndh hydrophobic.ymxs > tune.sndh` |
| Packed tune | `ymxs-to-ymxr hydrophobic.ymxs > tune.ymxr` |
| One player for several tunes | `ymxr-sndh -host a.ymxr b.ymxr > PLAYER.BIN` |
| A tune for that player | `ymxr-bind -host < a.ymxr > A.YMT` |
| The source tables several tunes share, once on disk | `ymxr-sndh -bank a.ymxr b.ymxr > GAME.YMI` |
| Data for the separate 68000 player | `ymxr-bind < tune.ymxr > tune.ymxb` |

For a game that loads its tunes, use the
[one player](doc/BINARIES.md#7-the-host-player-and-the-host-tune). Load a
tune at any even address, pass that address and a workspace to init, and
call play at the rate of the tune. [The example](68k/examples/game.S) has
the three calls.

If all the tunes are in memory together, use one SNDH file:
`ymxs-to-sndh a.ymxs b.ymxs > MUSIC.SND`. The source tables that the
tunes share are in it once. If the game loads its tunes one at a time and
they share long samples, a [resident
bank](doc/BINARIES.md#7-the-host-player-and-the-host-tune) saves space on
disk. Add `-useGAME.YMI` to both commands with `-host`, and pass the
address of the bank to init.

For the [separate player](doc/BINARIES.md#5-driving-play-the-hosts-side),
load `tune.ymxb` at any even address, pass that address and a workspace
to init, and call play at the rate of the tune. See [sharing
timers](doc/claims.md) and [preparing frames in the main
loop](doc/buffered.md).

See the [command guide](doc/tools.md) or use `-help` for options.

<a id="the-parts-in-memory"></a>

## The parts in memory

[![At each frame the player writes a row of the tune from the workspace to the chips, and at each timer tick a handler writes a row of an uncompressed source to the YM2149](doc/memory.svg)](doc/memory.svg)

`TUNE.PRG` is the player, the tune and the workspace in one block. A set
and buffered playback add parts to it, and a game has
[the parts in three blocks](doc/BINARIES.md#the-parts-in-memory).

**Where does each part come from?** The tools on the PC write it.
[YMX's diagram][projects] shows how YMXS, YMXR, DTX, ST4 and MAAT bring a
tune from the PC to the chips.

[projects]: https://github.com/odipar/YMX#how-the-parts-fit-together

<a id="reading-and-playback"></a>
<a id="why-the-volume-changes-between-frames"></a>
<a id="what-happens-between-frames"></a>

<details>
<summary>Inspect playback one frame at a time</summary>

[Trace the opening](doc/tools.md#14-the-pipe) of *Hydrophobic Sealant*.
Use `ymxr-trace -r4 < tune.ymxr` for the first four frames. The
[frame records](doc/SPEC.md#73-a-frames-entry) list register writes
(`w`) and effect commands (`e`). Both are empty on row 2. The
[trace](doc/tools.md#9-ymxr-trace-and-ymxr-layout) omits the
[timer ticks][rows] that change the volume between frames.

Use Hatari's `--trace psg_write` to see the individual writes.

[rows]: https://github.com/odipar/YMXS#reading-and-playback

See [effect encoding](doc/ymxs.md),
[tone values](doc/writing.md#6-packing-the-table) and the
[tick handler](68k/player/ticks.S).

</details>

<a id="the-documents"></a>

<details>
<summary>Format, player and design references</summary>

| Task | Guide |
|---|---|
| Import YM3, YM5 or YM6 | [`ym-to-ymxs < tune.ym > tune.ymxs`](doc/tools.md#6-ym-to-ymxs) |
| Export from a tracker | [Writing a tune file](doc/writing.md) |
| Implement a reader | [Format specification](doc/SPEC.md) and [conformance kit](doc/conformance) |
| Check a binary | [Binary examples](doc/conformance-binaries) |
| Compare playback costs | [Performance](doc/performance.md) |
| Compare file sizes | [The size of each output](doc/choice.md) |
| Link a player | [Linker](doc/LINKER.md) and [sizes](doc/sizes.md) |
| Synchronise a voice | [Square sync](doc/sync.md) |
| Play one vibrato on every note | [Pitch sources](doc/ymxs.md#pitch-targets) and [their costs](doc/performance.md#a-pitch-source) |
| Use a browser or Node | [WebAssembly](wasm/README.md) |

The default format is [DTX7](doc/dtx7.md), with the fewest cycles a play
call on average. The flags `-dtx3` to `-dtx6` select another one, such as
[DTX4](doc/dtx4.md) or [DTX6](doc/dtx6.md). One tune with its player is
often smaller in [DTX5](doc/dtx5.md) with `-k1` ([sizes](doc/choice.md)).
DTX3 uses [ST4](https://github.com/odipar/ST4), and DTX4 to DTX7 use
[MAAT](https://github.com/odipar/MAAT).

See the [glossary](doc/glossary.md) and
[chip terminology](doc/terminology.md).
For design history see [requirements](doc/requirements.md),
[experiments](doc/experiments.md), [estimates](doc/history/plan.md),
[68000 prototype results](doc/history/68k-optimizations.md) and the
[earlier lazy core](doc/history/lazy.md).
For proposals that save cycles, memory or code see
[opportunities](doc/history/opportunities.md).
See [reported failures](doc/history/ordinary-tune-failures.md)
and [releases](doc/RELEASES.md) for version differences.

</details>

<a id="building-and-testing"></a>

<details>
<summary>Building and testing</summary>

For the [Java tools](src/main/java/org/ymxr), use Maven, rmac and the
Java release in [pom.xml](pom.xml). It also has the versions of
[DTX](https://github.com/odipar/DTX) and
[YMXS](https://github.com/odipar/YMXS) that you need. Check out both,
and run `mvn install -DskipTests` in each. Run the [scripts](bin) from
the YMXR root. See [playing and recording in
Hatari](doc/ymxs.md#the-tools).

For the [Go tools](go), use the versions in [go.mod](go/go.mod).
From the repository root, save the executables in `dist/`.

```bash
(cd go && go build -o ../dist/ ./cmd/...)
```

See [builds and tests](doc/tools.md#19-the-two-trees) for the Java
suite and [rigs](doc/tools.md#17-the-rigs) for emulation.

[68k/YMXR.S](68k/YMXR.S) includes the [player](68k/player).
The [SNDH core](68k/YMXR_sndh.S) calls the player. The
[program stub](68k/YMXR_prg.S) runs the SNDH file under TOS.

</details>

## License

You may implement the format and use the player and tools in commercial
programs. Credit YMXR in your documentation. Each program, SNDH file and
host player that the tools make contains the YMXR player, the DTX reader
and a decoder. The data for the separate player, `tune.ymxb`, contains
the reader and the decoder. If you ship one of these files, credit DTX
and the decoder too: ZX1 via ST4 for DTX3, and MAAT for DTX4 to DTX7.
Credit YMXS if you use its tools.

See [LICENSE](LICENSE) for the full terms and third-party notices.
Published music in the test dumps and conformance kits remains outside
this licence.

## Attribution

YMXR © 2026 Robbert van Dalen. Claude (Anthropic's Claude Code) wrote
the original player, tools, tests and documentation under his direction.
[YMX](https://github.com/odipar/YMX) describes the related projects.

ST4 derives from Einar Saukas's [ZX1](https://github.com/einar-saukas/ZX1),
with thanks to introspec/spke. Arnaud Carré (Leonard/Oxygene) created
the YM formats. The YMXS depacker derives from his ST-Sound library
and LZH code by Haruhiko Okumura (1991) and Kerwin F. Medina (1996).
