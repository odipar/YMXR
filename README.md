# YMXR - play chiptunes on the Atari ST

Convert a YM dump or [YMXS tune](https://github.com/odipar/YMXS) to a
TOS program, an SNDH music file or tune data for a 68000 player.

**AI wrote most of YMXR.** See [attribution](#attribution) and
[LICENSE](LICENSE).

## Getting started

Download the [release](https://github.com/odipar/YMXR/releases) for
Windows, macOS or Linux on x64 or arm64. Unzip the tools and add their
directory to your path. Try a [sample dump](ym/test) or your file.

```bash
ym-to-ymxs < tune.ym | ymxs-to-prg > TUNE.PRG
```

Run `TUNE.PRG` on an Atari ST or in Hatari. Select a subtune with the
arrow keys or its number. Press SPACE or ESC to stop.

## Converting and playing

| Output | Use it for | Command |
|---|---|---|
| YMXS JSON | Editing | `ym-to-ymxs < tune.ym > tune.json` |
| Tune file | Storing data without the player | `ym-to-ymxr < tune.ym > tune.ymxr` |
| SNDH | Playing music in an SNDH host | `ymxr-sndh -t"The title" < tune.ymxr > tune.sndh` |
| TOS program | Running the SNDH on the ST | `ymxr-prg < tune.sndh > TUNE.PRG` |

For YMXS JSON, use `ymxs-to-ymxr`, `ymxs-to-sndh` or `ymxs-to-prg`.
To combine several tunes, pass file names in playback order.

```bash
ymxs-to-prg one.json two.json > SET.PRG
ymxr-prg one.ymxr two.ymxr > SET.PRG
```

Use `-help` for flags. Redirect standard output to a file. `-silent`
suppresses reports and summaries on standard error. See the [command
guide](doc/tools.md) for exit codes.

- **Did the conversion work?** Run
  [`ymxr-check`](doc/tools.md#8-ymxr-check) on the dump or tune. Inspect
  four frames with `ymxr-trace -r4 < tune.ymxr`.
- **Which format should I try?** Start with DTX3
  ([ST4](https://github.com/odipar/ST4)). If RAM is tight, compare
  [DTX4](doc/dtx4.md) and [DTX5](doc/dtx5.md). Both use
  [MAAT](https://github.com/odipar/MAAT).
  Check [peak cost](doc/performance.md).
- **Which clock do I need?** Mixed rates require Timer C. The raster
  monitor (`-perf`) requires a 50 Hz colour display. See
  [program clocks](doc/tools.md#13-ymxr-prg).

<a id="reading-and-playback"></a>

## Why the volume changes between frames

The host calls the player once per **frame** to play one row.
In [Four rows, one square](https://github.com/odipar/YMXS/blob/main/doc/tunes/example.csv)
that happens 50 times a second.

Row 0 starts Timer A. Each timer interrupt, or **tick**, switches
the volume of voice A (R8) between 13 and 0. Row 1 changes the
tick rate.

[`ymxr-trace`](doc/tools.md#9-ymxr-trace-and-ymxr-layout) records
frames and omits individual ticks. Look at the
[record for row 2](doc/SPEC.md#73-a-frames-entry).

```json
{"result":0,"w":{"0":251,"1":4},"e":{}}
```

The register writes (`w`) set the tone period of voice A in R0 and R1.
The empty `e` means the row sends no new commands to Timer A.
The volume keeps alternating until row 3 stops the timer and sets
R8 to 12.

See [how the effect is encoded](doc/ymxs.md) and
[how DTX supplies the tone values](doc/writing.md#6-packing-the-table).

<details>
<summary>Playback in the 68000 source</summary>

- [Init](68k/player/init.S) prepares row 0.
- [Unbuffered play](68k/player/play.S) applies effects 0 to 3
  (timers A, D, B, C), writes registers, processes claims and
  restores, then advances or repeats if another row follows.
- [Effect setup](68k/player/effect.S) selects a
  [tick handler](68k/player/ticks.S). A mapping can reduce drum
  volume by changing the last value without restarting playback.
  At cut end, switch to a pending start, repeat or stop.
- [Buffered play](doc/buffered.md) lets the main loop prepare frames
  before the interrupt.

A tick can interrupt the frame between the R0 and R1 writes. To see
the order of YM2149 writes, use Hatari's `--trace psg_write`.

</details>

## The documents

| Task | Guide |
|---|---|
| Export from a tracker | [Writing a tune file](doc/writing.md) |
| Convert effects | [YMXS to YMXR](doc/ymxs.md) |
| Read columns and file headers | [Format specification](doc/SPEC.md) |
| Check a reader | [Tune files](doc/conformance) |
| Inspect binary layouts | [Binary files](doc/conformance-binaries) |
| Integrate the player | [Binary layouts and host calls](doc/BINARIES.md) |
| Link a player for a set | [Linker](doc/LINKER.md) |
| Move frame preparation outside the interrupt | [Buffered player](doc/buffered.md) |
| Share timers | [Claims and restores](doc/claims.md) |
| Synchronise a voice | [Square sync](doc/sync.md) |
| Use a browser or Node | [WebAssembly](wasm/README.md) |
| Compare cycle counts | [Performance](doc/performance.md) |
| Compare linked players | [Sizes](doc/sizes.md) |

See the [glossary](doc/glossary.md) for definitions and
[terminology](doc/terminology.md) for the chips. Design references
include [requirements](doc/requirements.md), [experiments](doc/experiments.md),
[estimates](doc/plan.md), [68000 prototype results](doc/68k-optimizations.md)
and [the earlier lazy core](doc/lazy.md). For version-specific behaviour
see [reported failures](doc/ordinary-tune-failures.md) and
[releases](doc/RELEASES.md).

## Building and testing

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
