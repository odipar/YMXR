# Releases

## What a release contains

[Download YMXR](https://github.com/odipar/YMXR/releases) for Windows,
macOS or Linux (x64 or arm64), or use [WebAssembly](../wasm/README.md)
in browsers and Node. Each of the six native packages includes
sixteen tools (eleven YMXR, five YMXS), the 68000 binaries and DTX's
sixty-seven images. Only the assembly step requires rmac.
`BinariesTest` compares `go/binaries/data` with the assembly output.

For flags in your release, run the command with `-help`. See the
[command guide](tools.md), [packaging and manifests](tools.md#20-a-release),
[playback costs](performance.md) and [release notes](#published).

After 0.41.1, use `-raster` for tick colours. For frame load use
`ymxs-to-prg -perf`. It adds the bar column and displays the bands
on a 50 Hz colour screen. [Read the bands](performance.md#reading-the-bar).

After 0.41.1, a program prints the composer, writer and length of the
subtune that plays. Add a [note](tools.md#13-ymxr-prg) for each with
`-noteTEXT`. UP and DOWN turn the pages of a longer text, and LEFT and
RIGHT select a subtune. The screen is black with white text, and the
estimate of `-perf` is dark yellow under it. The program restores the
[palette](BINARIES.md#4-the-program-stub) at its end.

After 0.41.1, the link of a [buffered player](buffered.md) keeps the
table of the counted handlers for a source under a cut. Through 0.41.1
it left the table out, except in a set with a counted source or a source
of several columns, and the deferred start of a source under a cut could
set a volume register to 0. Link such a set again.

After 0.41.1, init, a stop and a restore of a linked
[buffered player](buffered.md) skip the code of the deferred start on an
effect that defers none, which the link leaves out. Through 0.41.1,
where another effect of the set deferred a start, init wrote four bytes
into other code of the player, and a stop or a restore read an address
there. Link each buffered set with a deferred start again. A file
written with `-carried` plays as before.

After 0.41.1, `ym-to-ymxs` is the command of
[YMXS 0.17.0](https://github.com/odipar/YMXS/releases/tag/v0.17.0), and
`ym-to-ymxr` reads a dump through the same importer. Both packages write
the same structure and the same report for a dump. See
[changed imports](#changed-imports).

After 0.41.1, `ymxr-node.mjs` exits once its output is written. Where
V8's Maglev compiler is on, as in Node 23.3.0, a call could write its
whole output and then hang.

After 0.41.1, `ymxr-sndh -host` and `ymxr-bind -host` write
[one player and its tunes](BINARIES.md#7-the-host-player-and-the-host-tune)
for a game that loads tunes itself. Existing files are unchanged.

After 0.41.1, an SNDH file of tunes whose tables differ in their period
alone has one DTX reader, and a set past the reach of the PC-relative
ticks copies a subtune into a room within it at init. Both have a
[front](BINARIES.md#3-the-sndh-file) before the core, flags bit 8 in its
descriptor. Play costs the same. Every other file is unchanged. See
[a set with a front](performance.md#a-set-with-a-front).

For the previous figures see the [monitor and timing tables][old-time],
[workspace and slots][old-bin], [core sizes][old-core] and
[linked sizes][old-size].

[old-time]: https://github.com/odipar/YMXR/blob/b07631381936431f7d8635854b710d33fd0c67bc/doc/performance.md
[old-bin]: https://github.com/odipar/YMXR/blob/b07631381936431f7d8635854b710d33fd0c67bc/doc/BINARIES.md
[old-core]: https://github.com/odipar/YMXR/blob/b07631381936431f7d8635854b710d33fd0c67bc/doc/LINKER.md
[old-size]: https://github.com/odipar/YMXR/blob/b07631381936431f7d8635854b710d33fd0c67bc/doc/sizes.md

## File compatibility

The release tag identifies the tools. A [`YMXR` tune][version] has
a two-byte version at offset 4. The [writer](SPEC.md#tune-versions)
selects it from the features used. The YMXS input version and the
DTX compression option do not select the tune version.

[Bound tunes](BINARIES.md#1-the-bound-tune) and
[multi files](BINARIES.md#0-the-multi-file) have separate layouts.

[version]: SPEC.md#33-the-tune-file

| Input | How to read or convert it |
|---|---|
| Old `.ymx` | Use [0.3.12](https://github.com/odipar/YMXR/releases/tag/v0.3.12), the last release with `ymx-to-ymxs` and `ymx-to-ymxr`. |
| DTX2, tune versions 3 to 6 | Since 0.5.0, reconvert from the dump or YMXS with `ym-to-ymxr` or `ymxs-to-ymxr`. This also applies to multis. |
| Versions 7 to 9 | Version 7 introduced DTX3. Read version 8 as 9. On a deferred switch with bit 5 clear, use old length R modulo the new length, replacing R - 1. |
| Version 10 | Transformations. |
| Version 11 | Cuts. |
| Version 12 | Copy from frame. |
| Version 13 | Frame sync and sync tone targets 25 to 27. YMXR cannot encode YMXS sync voice targets 28 to 30. |
| Version 14 | Read even syncs from releases 0.19.0 and 0.20.0. The writer uses version 15 for lengths above 1 unless claims or the bar require 16. |
| Version 15 | Per-voice sync length columns. |
| Version 16 | [Explicit timer claims](claims.md) or a [bar column](SPEC.md#113-the-bar). Older SNDH files with the [0.26.0 lazy core](lazy.md) run their embedded player. |

**Which decoder applies?** DTX1 stores source tables. DTX3 uses ST4.
[DTX4](dtx4.md), [DTX5](dtx5.md) and [DTX6](dtx6.md) use MAAT. Releases
up to 0.41.1 report a DTX6 table as an error. DTX5 from 0.29.0 predates
per-column depths. On the following error, reconvert from YMXS or the
dump. Release 0.31.0 reads 0.30.0 DTX5 and writes stream version 3.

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

**Which imports changed?** After 0.41.1, `ym-to-ymxs`, `ym-to-ymxr` and
`ymxr-check` follow the import rules of YMXS (doc/ym.md 8, doc/tools.md
9). The tune files of the `ym/test` dumps are those of 0.41.1.

| Input | Through 0.41.1 | After 0.41.1 |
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

For the structure version YMXS 0.17.0 writes see [claims](claims.md) 3.5.

**Which credits does a program show?** After 0.41.1 a tune of YMXS
0.17.0 has an author and comments, and a program shows them
([BINARIES.md 4.13](BINARIES.md#4-the-program-stub)).

| Output | Through 0.41.1 | After 0.41.1 |
|---|---|---|
| Rows of the details | Composer, writer, length | Author where it differs from the composer, composer, writer, length |
| Length in the details | `M:SS, R rows at H Hz, ` and `plays once`, `repeats` or `repeats from row Q` | `M:SS at H Hz, ` and `once`, `loops` or `loops to M:SS` |
| Note of a tune in `ymxs-to-prg` | `-noteTEXT` alone | The tune's comments, unless `-noteTEXT` sets one |
| COMM of `ymxs-to-sndh` and `ymxs-to-prg` | First tune's composer | First tune's author, or its composer for an empty author |

## Published

[Full notes through 0.41.1](https://github.com/odipar/YMXR/blob/ccac8eb10969e1f659e8469767956540ca644d9e/doc/RELEASES.md)
include the original timings, sizes and test results for each release.

### 0.41.1, 2026-12-18

[v0.41.1](https://github.com/odipar/YMXR/releases/tag/v0.41.1)

Fixed zero yellow bars without a claim list (#517). In 0.41.0, `ymxr-sndh
-perf` and program tools omitted the claims block unless `-carried` kept
it. In 0.41.1 monitor init sets load bits from effects. The list overrides
them when present.

Each of 48 monitor cores grew 10 bytes. Play instructions, 48 other cores
and stubs match 0.41.0. The rig requires at least one turn for monitored
runs with at least one tick per call.
