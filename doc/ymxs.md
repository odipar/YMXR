# Conversion through YMXS

[Play the RhYMe export](../README.md#getting-started) or
[inspect the first seven rows](tools.md#14-the-pipe).

## Following one effect

In the opening of Steen's [*Hydrophobic Sealant*][song], Timer A
controls the volume of voice A. The [encoder](../go/schema/schema.go)
maps Timer A to effect 0. Columns 14 to 17 encode target, source,
control and count.

[song]: https://github.com/odipar/YMXS/blob/main/doc/tunes/hydrophobic.ymxs

| Tune row | Timer A | What changes in the effect columns |
|---|---|---|
| 1 | Start `square 15` on R8 | Set target 8, source 1, both resets, prescaler 50 and count 93 |
| 2 | Continue | Leave all four columns unset |
| 3 | Switch to `square 14` | Set source 2 only |
| 4 | Switch to `square 13` | Set source 3 only |
| 5 | Switch to `square 11` | Set source 4 only |
| 6 | Stop before the frame writes 12 to R8 | Set the source byte to `80` (hex) |

**Why does `80` mean both zero volume and stop?** Compare the source
selected on row 4 with the stop on row 6.

| Location | Bytes (hex) | Meaning |
|---|---|---|
| DTX1 source 3 | `0D 80` | Volume 13, then 0 with the end bit set |
| Tune row 6, column 15 | `80` | Stop Timer A |

Rows 3 to 5 keep the timer running at the same rate. At each start,
the [frame code](../68k/player/effect.S) reads both source bytes.
On each tick the [square handler](../68k/player/ticks.S) writes the
current byte to R8, then toggles it with the XOR of those bytes.
On row 4, the volume alternates between 13 and 0 without another
table read.

See [four rows in hex](SPEC.md#square-example) for a separate
version 9 example.

<a id="the-two-stages"></a>

## Encoding a tune

Convert register writes and effects to columns. Choose the first
matching [YMXR version](SPEC.md#tune-versions) (3.3.5). Later layouts
can include earlier features. For example, an explicit claim requires
version 16 even if the tune uses only a square wave. So does
`-perf`, which adds a [bar column](SPEC.md#113-the-bar).

**Optional YM import.** Use YMXR's [`ym-to-ymxs`](tools.md#ym-import)
to edit a dump before encoding. `ym-to-ymxr` combines both steps.
`YmxsTest` compares the [two routes](tools.md#14-the-pipe) with
default options on every `ym/test` dump.

See [YMXS import rules][ym] for YM3!, YM3b, YM5! and YM6! layouts,
drum duration, preemption and register ownership. Use the YMXR
rules above for loops and metadata. YM3 stores fourteen register
vectors after its signature. Use 50 Hz, a clock of 2,000,000 and
zero for R14 and R15. YM3b appends a long for the repeat frame.

[ym]: https://github.com/odipar/YMXS/blob/main/doc/ym.md

## From YMXS operations to columns

| YMXS input | YMXR encoding |
|---|---|
| Register write | Set the register column. For a full-byte zero, set the companion bit (1.1, 1.2, 1.7). |
| Count 0 | Write 0 with control set and bit 4 set. Count 256 divided clock steps per tick (1.9). |
| `Start` | Set the source. Write a supplied target if it differs from the kept target. Write control and count for a reset, deferral, rate change or possibly stopped timer. |
| Inherited value differs across the wrap | Leave the column unset if playback preserves both values (rule 2(l)). |
| Deferred start | Set control bit 3 (4.8). |
| `Change` on a running timer | Write a changed count. Set control for a changed select, either reset or a zero count write (rule 4(e)). |
| Rate change on an idle timer | Leave rate columns unset until the next start (rule 4(e)). |
| `Stop` | Set source to `$80`. Leave rate columns unset (1.8). |
| Mapping at a start | Write the kept part for the last target register if it differs from the kept mapping (rule 2(g)). |
| Remap | Leave source unset. Write the new part if the effect might use another mapping (rule 2(g)). |
| Cut at a start | Write a changed cut. Use 0 for the whole table (rule 2(i)). |
| Recut | Leave source unset. Write the cut number if the running cut differs (1.11.2). |
| Change outside the tune's timers | Leave every column unset (rule 2(a)). |
| Cuts | Number distinct cuts from 1 in first-use order (3.5). |
| Transformations | Number selected transformations from 1 in tune list order (3.4). |
| Stored source | One column per target register. Mark the last row with bit 7 or count rows and set index bit 31 (3.1.6, 3.2). |
| Single column always mapped, key at least 128 | Count rows and set index bit 31 (3.1.6). |
| Transformed `setR7` | Store k + 192 for key k to set both port directions (rule 2(f)). |
| Timers A, D, B, C | Effects 0, 1, 2, 3 respectively (2.3). |
| Stored source numbers | Number from 1 by first start, then timer A to D on ties. Skip unused sources and retain distinct duplicates (3.1.5). |
| Copy from frame (YMXS source 0) | Reserve the last number S with index entry 0. A YMXR source byte of `$80` stops the effect (3.1.7). |
| Claims and restores | [Claim list](claims.md#41-the-claim-list) |

## Kept values

Resolve fields after each start row (YMXS, SPEC.md 1.7). A running
timer needs only the count column for a new nonzero count without
resets or a pending start. Idle changes apply at the next start.

At wrap, preserve playback values but mark targets unknown for
encoding. Compare select, count and activity before repeat and after
the last row. Reuse equal values. Differences require later writes
(rule 4(e)). Omit pass-dependent fields only if playback preserves
both values (rule 2(l)).

Track kept, running and pending mappings separately for mapped
effects. At repeat mark all three unknown, forcing the next start
or mapping change to write. Do likewise for cuts 1 to 127.

## The place's reset

With control bit 5 (`placeReset`) start at cut start. Otherwise use
place modulo new length, falling back to cut start if outside, even
across wrap (SPEC.md 1.8.4). Version 7 cleared bit 5 only for equal
lengths under old rule 3(a).

## A deferred start

With bit 3 set, switch running effects on the last tick of the old
cut (SPEC.md 4.8). Without place reset use last row plus one before
applying the modulo rule. Read YMXS 5 as 6, YMXR 8 as 9.

Rows alone cannot locate the switch tick. Until the next start
apply these rules (4(e)).

- Set both columns at the next rate write. Reassert fields differing
  from the pending rate at subsequent changes, even repeated ones.
- Specify uncertain prescaler on either reset and uncertain count
  on `timerReset`.
- A remap updates running and kept mappings. If the pending mapping
  might differ, mark the running mapping unknown and write the next
  remap even if repeated (rule 2(g)). The switch installs the saved
  mapping and preserves the kept one (SPEC.md 1.10.3).

## Optional transformations

Start with identity on every register. Transform only the last,
R8 for both `setVoiceA` and `setR8`. See [sample fades, 8-bit keys,
noise and buzzer mappings](writing.md#5-the-sources).

| Selection | YMXS JSON | YMXR |
|---|---|---|
| Preserve kept mapping | Omit the change | `$00` |
| Select identity | 0 | `$80` |
| Select a transformation | Positive index | Set bit and transformation number |

Version 10 adds lookup to version 9 (SPEC.md 6, rule 2(g)).

## Cuts

For the whole source use cut 0 at start but a numbered cut on
change. A deferred switch can change the running source before a
recut (rule 2(i)). In version 11 cuts occupy columns 30 to 33
without mappings, 34 to 37 with them. See SPEC.md 3.3.5 for later
layouts.

<a id="what-is-an-error"></a>

## Conversion errors

For unencodable YMXS exit 1. See [messages](SPEC.md#65-errors-of-a-writer).

| Data | Limit | Reason |
|---|---|---|
| Frame rate | 1 to 65,535 | Word at offset 6 (3.3) |
| Sources used | 127 | Numbers 1 to 127 include copy from frame if used (3.1.5). |
| Selected transformations used by starts or remaps | 127 | Mapping numbers 1 to 127 (1.10) |
| Distinct cuts requiring a number | 127 | Cut numbers 1 to 127 (1.11) |
| Rows in a numbered cut | 65,535 | Word count (section 8) |
| Rows in a counted source | 65,535 | Word count (section 8) |
| Rows in a source with two or three columns | 65,534 | Column stride align(R) must fit a word (3.1.3, section 8) |
| Timer count | 0 to 255 | One byte in the data register (1.9) |
| Value in a marked source's marker column | 127 | Bit 7 marks the end (3.2) |
| Transformed `setR7` key | 63 | Bits 7 and 6 set the port directions (6, rule 2(f)) |
| Source value | 255 | One byte per column (3.1.3) |

**Sharing.** Require the same marker column across targets (rule
2(d)) and the same final part number across possible remap targets.
Port directions exclude sharing `setR7` with `setR0`, `setR2`,
`setR4`, `setR11` or `setR12` (rule 2(f)).

**Sync.** Targets 0 to 27 are available (2.1, 8). Reserved targets
28 to 127 include `syncVoiceA` to `syncVoiceC` (28 to 30). For 25
to 27 use identity, start immediately on the whole source and leave
cuts unchanged (rule 2(k)). Sync lengths must match across passes
(1.12.2). For example, the YMXS kit tune `sync.json` maps
`syncToneC`. The [YMXR case](conformance/README.md) uses identity
and prescaler 10 on A and C.

**Loops.** Control writes for rate changes require the same running
state on both passes. A select starts an idle timer (rule 4(e)).

## The tools

Use `ymxs-to-ymxr` for tunes or multis (then `ymxr-sndh`), or
`ymxs-to-sndh` for one core per set. `ymxs-to-prg` adds a TOS stub.
Each tune becomes a subtune. Select rings together (tools.md 4.7).
Reports go to standard error.

The [program](../README.md#getting-started) and
[SNDH](../README.md#music-in-a-game-or-demo) commands use the title
and composer from the export. Override the title with `-tTitle`.
In a built checkout, prefix the commands with `bin/`.

To play the export in Hatari from the repository root, save
`hydrophobic.ymxs` there. For a recording, add a WAV file name
([tools.md 16.2](tools.md#16-the-scripts)).

```bash
ym/play-ymxs.sh hydrophobic.ymxs
ym/play-ymxs.sh -v3000 hydrophobic.ymxs run.wav
```

## Building

For Java, use the [dependency versions](tools.md#19-the-two-trees)
for `org.ymx:ymxs` and DTX. Run `mvn install` in each checkout.
