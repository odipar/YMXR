# YMXR - play chiptunes on the Atari ST

YMXR packages your music with a player for the Atari ST. You can
play a single tune or switch between several in one program.

**AI wrote most of YMXR.** See [attribution](#attribution) and
[LICENSE](LICENSE).

## Getting started

[Download YMXR](https://github.com/odipar/YMXR/releases) for Windows,
macOS or Linux (x64 or arm64). The package includes the YMXS tools.
Unzip it and add its directory to your `PATH`.

Save a YM3, YM5 or YM6 file or [the sample tune][sample] as `tune.ym`.
Open a terminal in the same folder. On Windows, use Command Prompt.

[sample]: ym/test/Turrican%20-%20world%204-3.ym

```bash
ym-to-ymxs < tune.ym | ymxs-to-prg > TUNE.PRG
```

Run `TUNE.PRG` on an Atari ST or in the Hatari emulator. Press SPACE
or ESC to stop.

## Converting and playing

For [an edited tune][edit] or a tracker export, use the JSON file
directly. Replace `edited.json` with your filename.

| I want to | Command |
|---|---|
| Run the music on the ST | `ymxs-to-prg < edited.json > EDITED.PRG` |
| Play it in an SNDH music player | `ymxs-to-sndh < edited.json > tune.sndh` |
| Load packed data into a separate player | `ymxs-to-ymxr < edited.json > tune.ymxr` |

To make a set, list the files in playback order. Run `SET.PRG` and
use the arrow keys or a number to select a tune.

```bash
ymxs-to-prg one.json two.json > SET.PRG
```

See the [command guide](doc/tools.md) for other inputs, options and
examples. Use `-help` for a command's flags.

[edit]: https://github.com/odipar/YMXS

## Music in a game or demo

You can [call the 68000 player](doc/BINARIES.md#5-driving-play-the-hosts-side)
from your program once per frame. See [sharing timers](doc/claims.md)
and [preparing frames in the main loop](doc/buffered.md).

<a id="reading-and-playback"></a>
<a id="why-the-volume-changes-between-frames"></a>
<a id="what-happens-between-frames"></a>

<details>
<summary>Inspect playback one frame at a time</summary>

Save [example.json][example] from [Four rows, one square][rows].
To see which registers the player writes on each frame, run

[rows]: https://github.com/odipar/YMXS#reading-and-playback

```bash
ymxs-to-ymxr < example.json | ymxr-trace -r4
```

[example]: https://github.com/odipar/YMXS/blob/f00e04a78f6d549e74900f26bf1d9d76f32123b9/doc/tunes/example.json

The [trace](doc/tools.md#9-ymxr-trace-and-ymxr-layout) records frames
and omits timer ticks. Here is [row 2](doc/SPEC.md#73-a-frames-entry).

```json
{"result":0,"w":{"0":251,"1":4},"e":{}}
```

The writes (`w`) change the pitch through registers R0 and R1. The
empty `e` means the row sends no new effect command. Timer A keeps
changing the volume until row 3 stops it and sets R8 to 12.

See [effect encoding](doc/ymxs.md),
[tone values](doc/writing.md#6-packing-the-table)
and the [tick handler](68k/player/ticks.S). A tick can interrupt
playback between the R0 and R1 writes. To see the order of YM2149
writes, use Hatari's `--trace psg_write`.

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
