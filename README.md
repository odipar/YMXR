# YMXR - play chiptunes on the Atari ST

YMXR turns **RhYMe** exports into playable Atari ST programs.
Try a tune on its own or switch between several in one program.

**AI wrote most of YMXR.** See [attribution](#attribution) and
[LICENSE](LICENSE).

## Getting started

[Download YMXR](https://github.com/odipar/YMXR/releases) for Windows,
macOS or Linux (x64 or arm64). The package includes the YMXS tools.
Unzip it and add its directory to your `PATH`.

Download Steen's [*Hydrophobic Sealant*][song]. Open a terminal in
the same folder (Command Prompt on Windows). For your own RhYMe
export, replace `hydrophobic.ymxs` with its filename.

[song]: https://github.com/odipar/YMXS/blob/169ecf25bd47723e8a71c43fca53dba1dbe9f81b/doc/tunes/hydrophobic.ymxs

```bash
ymxs-to-prg < hydrophobic.ymxs > TUNE.PRG
```

Run `TUNE.PRG` on an Atari ST or in the Hatari emulator. Press SPACE
or ESC to stop.

You can also [import YM5 or YM6 files](doc/tools.md#6-ym-to-ymxs)
with `ym-to-ymxs < tune.ym > tune.ymxs`.

## Converting and playing

To compare the original with [the looping version][edit], put both
in one program. List the files in playback order.

```bash
ymxs-to-prg hydrophobic.ymxs loop.ymxs > SET.PRG
```

Run `SET.PRG`. Press 1 for the original or 2 for the loop. The arrow
keys also switch tunes.

| Other outputs | Command |
|---|---|
| SNDH music file | `ymxs-to-sndh < hydrophobic.ymxs > tune.sndh` |
| Packed data for a separate player | `ymxs-to-ymxr < hydrophobic.ymxs > tune.ymxr` |

See the [command guide](doc/tools.md) or use `-help` for options.

[edit]: https://github.com/odipar/YMXS#change-where-the-music-loops

## Music in a game or demo

You can [call the 68000 player](doc/BINARIES.md#5-driving-play-the-hosts-side)
from your program once per frame. See [sharing timers](doc/claims.md)
and [preparing frames in the main loop](doc/buffered.md).

<a id="reading-and-playback"></a>
<a id="why-the-volume-changes-between-frames"></a>
<a id="what-happens-between-frames"></a>

<details>
<summary>Inspect playback one frame at a time</summary>

Trace the first four frames of *Hydrophobic Sealant*.

```bash
ymxs-to-ymxr < hydrophobic.ymxs | ymxr-trace -r4
```

Each [frame record](doc/SPEC.md#73-a-frames-entry) lists register
writes (`w`) and effect commands (`e`). On row 1, effect 0 starts
Timer A. On row 2 both `w` and `e` are empty, but
[the volume keeps changing][rows].

The [trace](doc/tools.md#9-ymxr-trace-and-ymxr-layout) omits timer
ticks. Use Hatari's `--trace psg_write` to see the individual writes.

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
| Export from a tracker | [Writing a tune file](doc/writing.md) |
| Implement a reader | [Format specification](doc/SPEC.md) and [conformance kit](doc/conformance) |
| Check a binary | [Binary examples](doc/conformance-binaries) |
| Compare playback costs | [Performance](doc/performance.md) |
| Link a player | [Linker](doc/LINKER.md) and [sizes](doc/sizes.md) |
| Synchronise a voice | [Square sync](doc/sync.md) |
| Use a browser or Node | [WebAssembly](wasm/README.md) |

For smaller files or lower memory use, compare the default DTX3
([ST4](https://github.com/odipar/ST4)) with [DTX4](doc/dtx4.md) and
[DTX5](doc/dtx5.md). Both use [MAAT](https://github.com/odipar/MAAT).

See the [glossary](doc/glossary.md) and
[chip terminology](doc/terminology.md).
For design history see [requirements](doc/requirements.md),
[experiments](doc/experiments.md), [estimates](doc/plan.md),
[68000 prototype results](doc/68k-optimizations.md) and the
[earlier lazy core](doc/lazy.md).
See [reported failures](doc/ordinary-tune-failures.md)
and [releases](doc/RELEASES.md) for version differences.

</details>

<a id="building-and-testing"></a>

<details>
<summary>Building and testing</summary>

The [Java tools](src/main/java/org/ymxr) require Java 23, Maven and rmac.
Check [pom.xml](pom.xml) for the required
[DTX](https://github.com/odipar/DTX) and YMXS versions. Run `mvn install`
in each dependency checkout.

Run the [scripts](bin) from the YMXR repository root. For example,
`ym/play.sh tune.ym` converts a dump and starts Hatari.

Build the [Go tools](go) with `go build ./cmd/...` from `go/`.
See [builds and tests](doc/tools.md#19-the-two-trees) for the Java
suite and [rigs](doc/tools.md#17-the-rigs) for emulation.

[68k/YMXR.S](68k/YMXR.S) includes the [player](68k/player).
The [SNDH core](68k/YMXR_sndh.S) calls the player. The
[program stub](68k/YMXR_prg.S) runs the SNDH file under TOS.

</details>

## License

You may implement the format and use the player and tools in commercial
programs. Credit YMXR in your documentation. If you ship a DTX image,
credit DTX and each decoder included. Credit ZX1 via ST4 for the ST4
decoder and MAAT for the MAAT decoder.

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
