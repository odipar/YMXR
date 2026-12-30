# Writing a tune file

This guide is for a program that writes `.ymxr` files, such as the export
of a tracker. It explains what goes in the file and why, and refers to the
[specification](SPEC.md) for each rule.

## 1. Two routes

**1.1** A `.ymxr` file encodes a tune as
[YMXS](https://github.com/odipar/YMXS/blob/main/doc/SPEC.md) defines it.
YMXS has the rates, the register values and the rules for a writer, and
they apply here too.

**1.2** The short route is to write [YMXS JSON](ymxs.md), and to let the
tools check and pack it. Try it with Steen's [*Hydrophobic Sealant*][song],
which section 6 also uses as its example.

[song]: https://raw.githubusercontent.com/odipar/YMXS/main/doc/tunes/hydrophobic.ymxs

```bash
ymxs-check < hydrophobic.ymxs | ymxs-to-ymxr > tune.ymxr
```

**1.3** The other route is to write the file directly, as the rest of this
guide describes. Choose the [version](SPEC.md#tune-versions) first,
because the columns of the table depend on it. Then encode the registers,
the effects and the sources, pack the table, and check the result (section
8). The examples in section 3 are of versions 9 and 10.

## 2. What a writer produces

**2.1** Every file has a header, a table of the tune in one of the formats
DTX3 to DTX7, and an index of its sources, which are DTX1 tables (SPEC.md
3.3). A tune that uses one of these features needs more:

| Feature | Encoding |
|---|---|
| Mapping | [Transformations](SPEC.md#34-the-transformations) |
| Partial source | [Cut index](SPEC.md#35-the-cuts) |
| Copy from frame | [Source index](SPEC.md#31-the-source-index) |
| Square sync | [Sync procedure](sync.md) |
| Explicit timer ownership | [Claim list](SPEC.md#36-the-claim-list) |
| Pitch target | [Pitch block](SPEC.md#37-the-pitch-block) |

The file has only data. Binding adds the code that reads the table
(BINARIES.md 1).

---

## 3. The table

**3.1** The table has one row for each frame, at the frame rate in the
header (SPEC.md 3.3). The effects are numbered i = 0 to 3 (SPEC.md 1.8).

| Field | Versions in this example | Columns | First column for effect i |
|---|---|---|---|
| R0 to R13 | 9, 10 | 0 to 13 | - |
| Effect | 9, 10 | 14 to 29 | `14 + 4 * i` |
| Mapping | 10 | 30 to 33 | `30 + i` |

**3.2** In most columns bit 7 is 1 where the row sets the column. Where
bit 7 is 0 a player ignores the value, but still reads the flags that some
columns have beside it, so write those in every row.

Nine columns need all eight bits for their value. There the byte 0 means
that the row leaves the column unset. A flag in another column marks a 0
that is meant as a value (SPEC.md 1.1). SPEC.md 1.2 to 1.7 has the layout
of each register column.

**3.3** Where a row leaves everything unset, the registers keep their
values and the timers go on. A write of the value that a register has
already can still be audible, so do not leave it out. In *Hydrophobic
Sealant*, rows 3,840 and 3,841 both set R13 to 13, and each write restarts
the envelope.

---

## 4. The effects

**4.1** An effect has four columns: target, source, control and count
(SPEC.md 1.8, 1.9). The target selects the registers that a tick writes:

- 0 to 13 write one register.
- 14 to 24 write two or three.
- 25 to 27 sync the tone of voice A, B or C, and need sync enabled (2.1).
- 31 to 34 write the period of a level, and need a pitch block (5.8).

The YMXS targets 28 to 30 cannot be encoded (rule 2(k)). The source byte
selects what the row does:

| Source byte | Operation |
|---|---|
| 0 | Leave source unchanged |
| `$80` | Stop (set bit with source 0) |
| Bit 7 set with source 1 to 127 | Start |

**4.2** The control byte has the prescaler in bits 2 to 0, and four flags
(SPEC.md 1.9, 4.8):

| Bit | Meaning |
|---|---|
| 3 | The start is deferred. |
| 4 | A count of 0 is meant as a value, and is 256 steps. |
| 5 | The place in the source is reset. |
| 6 | The timer is reset. |

**4.3** Effects 0 to 3 are on Timers A, D, B and C, in that order (SPEC.md
2.3). A tune with effect 0 alone uses these columns:

| Effect 0 alone | Use | Leave unset |
|---|---|---|
| Effect | 14 to 17 | 18 to 29 |
| Mapping (version 10) | 30 | 31 to 33 |

Rule 2(g) defines when a row sets the mapping column.

**4.4** Section 6 of SPEC.md has the rules for which columns a row sets,
and for the flags of a start. Follow them closely: a player does not check
them, and plays every column that is set (SPEC.md 6.1). Rule 1 is the same
as rule 1 of YMXS, where the converter warns (tools.md 7.2). Rules 2 to 7
are about this format only.

---

## 5. The sources

**5.1** A source is a DTX1 table with one column for each register of its
target, so one, two or three, and one byte for each value (SPEC.md 2.2,
3.1.3). `R` is its number of rows. `RR` is the row it repeats from, or `R`
for a source that plays once.

Number the sources from 1, in the order in which the rows first start
them. Where one row starts several, Timer A comes first and Timer D last.
Copy from frame does not have a table. It is always the last number, and
its entry in the index is 0 (SPEC.md 3.1.7).

**5.2** A tick tests whether the row that it writes is the last one. Where
the target has a register with a spare bit, bit 7 of that register's
column marks the last row, and only that row (SPEC.md 2.1, 3.2). Such a
source is *marked*. Of the targets with one register these are `setR1`,
`setR3`, `setR5`, `setR6`, `setR8` to `setR10` and `setR13`.

**5.3** Where all eight bits are needed, the player counts the rows
instead. Such a source is *counted*, and has bit 31 of its index entry set
(SPEC.md 3.1.6). These are `setR0`, `setR2`, `setR4`, `setR7`, `setR11`,
`setR12` and `setEnvelope`. In a source for `setR7` every row has bits 7
and 6 set, which keep the two ports as outputs (rule 2(f)).

Files of versions 4 and 5 marked `setEnvelope` in bit 7 of R12 instead
(SPEC.md 2.1.3, 2.1.4).

**5.4** SPEC.md 3.3.5 selects the version of a file. The last row that
applies is the version:

| The tune has | File version |
|---|---|
| Any other feature, such as a deferred start | 9 |
| A mapping | 10 |
| A partial source | 11 |
| Copy from frame | 12 |
| A sync | 13 |
| A sync length above 1 | 15 |
| Explicit timer ownership, or the bar | 16 |
| A source on a pitch target | 17 |
| A partial source on a pitch target, or a deferred start from or to one | 18 |

A player for version 7 ignores the flag for a deferred start, and would
start the source too early.

**5.5** Three kinds of source are common (SPEC.md 2.2):

| Source | Sound |
|---|---|
| One repeating row | Sync buzzer, restart envelope via R13 each tick |
| Two rows that repeat from row 0 | SID voice, alternating a volume level and level 0 |
| Play once | Digidrum, recorded volume sequence |

**5.6** A start uses the values of its source as they are, unless it maps
them. A transformation maps each value to another one, so that one sample
can be played at several volumes.

**5.7 Transformations.** A transformation is a table of at most 256
entries. The value in the source is the key, and for key k the tick writes
entry k. In the mapping column 0 is the identity, which leaves
the value as it is.

Only one register of a target can be mapped, the last one in the order of
its columns: the volume for `setVoiceX` and `setNoiseX`, the shape for
`setBuzzer`, the coarse byte for `setToneX`, the high byte for
`setEnvelope`, and the only register for `setRn`.

The most common use is a volume. Table `Vn` scales a sample to volume n:

| Sample volume | Keys k | Levels n | Vn[k] |
|---|---|---|---|
| Register code | 0 to 15 | 0 to 15 | `floor(k * n / 15)` |

The output levels of the chip are nearly logarithmic (terminology.md 1),
so an equal step in n is not an equal step in loudness. Map `setR8` with
`Vn`, or `setVoiceA` with `[identity, identity, Vn]`. A fade is a series
of changes to lower n, and timers can play the same sample at different
volumes. Samples with 8-bit values need a table of 256 entries. A mapping
does not change the timing, the length or the repeat of a source.

**When does a row set the mapping column?** At a start, where the mapping
differs from the one that the effect keeps. While an effect runs, where
the mapping of the running source changes. That change is a *remap*, and
leaves the source column unset. A stop leaves the mapping column unset.
Write `$00` to leave the mapping as it is, and `$80` for the identity.
After a deferred start the running mapping is not always known. See
[a deferred start](ymxs.md#a-deferred-start) and rule 2(g).

A key has to fit the column beside its marker or port bits:

| source column | key range | encoding |
|---|---|---|
| marker column of a marked source | 0 to 127 | key in bits 6 to 0, marker in bit 7 |
| `setR7` | 0 to 63 | key k stored as k + 192, port directions set |
| any other column | 0 to 255 | whole byte |

Every key also needs an entry in the table, so the largest key must be
below the number of entries. A tick leaves the marker and the port bits as
they are (SPEC.md 2.1.5). A source with one column that is mapped at every
start can have larger keys, because it is counted and does not need the
marker (SPEC.md 3.1.6):

| Mapping | Transformation numbers | Example version (5.4) | Counted from key |
|---|---|---|---|
| One column, transformations only | 1 to 127 | 10 | 128 |

**5.8 Pitch sources.** A source on a pitch target has one column with a
level in each row, and bit 7 of the last row is the marker. For
`pitchBuzzer` the level is in bits 6 to 4, and bits 3 to 0 have the shape
(SPEC.md 2.1.6). The source has 2 to 64 rows and repeats from row 0. For
such sources the file has a pitch block (SPEC.md 3.7):

- The two numbers of each scale from the tune, and the number of entries
  that the tune uses.
- A pair for each effect on which rows start the source, with its target
  and its number of levels. In version 18 a pair also has flags for cuts
  and deferred starts (SPEC.md 3.7.3).
- For each pair a list with the detunes that rows select on it.

Every start of a pitch source sets the note and the detune, in the pitch
columns of its effect (SPEC.md 1.14). To play another note, set these
columns alone. The source goes on at its place, and the timer at its rate.
A row that sets another cut while the source runs sets these columns too.

The mapping column does not apply to a pitch source. If a mapping of the
tune changes its levels or its shapes (YMXS, SPEC.md 3.10.4), write the
result: a detune with the entries for the changed levels, or a source with
the changed shapes. A change of the shapes is then a start of the other
source.

If a deferred start is from or to a pitch source, the rows after it leave
the pitch columns and the cut column of the effect unset, as long as the
start can wait. SPEC.md 6.2 defines how long that is (rule 7(d)).

The coarse bit can be 1 in each row that sets the note. A frame needs
fewer cycles where it is 0. For that, compare the periods of all levels
before and after the row (SPEC.md 1.14.3).

---

<a id="frame-rings"></a>

## 6. Packing the table

**6.1** Most of a tune table is empty or repeated, and packing makes use
of that. A column that has the same value in every row is stored once.
Every other column is packed, in DTX3 to DTX6 separately and in DTX7
together with the others, and at playback is unpacked into a small
buffer, its *ring*. All rings are at the same position, so that the
player reads one row across them.

Sections 1 and 2.2 to 2.8 of [DTX, SPEC.md][dtx] define the layout of a
packed table. The packed columns are streams of ST4 (DTX3) or MAAT (DTX4
to DTX7), each with a specification. The libraries of DTX in Java and Go
write such a table.

[dtx]: https://github.com/odipar/DTX/blob/v0.19.9/doc/SPEC.md

These are the first rows of the two tone columns of voice A, as register
values, so without the set bits (SPEC.md 1.1):

| *Hydrophobic Sealant* | Row 0 | Row 1 | Rows 2 to 5 | Row 6 |
|---|---:|---:|---|---:|
| R0 (fine) | 239 | 224 | Unset | 119 |
| R1 (coarse) | 0 | 1 | Unset | 0 |

R1 is written in row 1 and keeps its 1 in rows 2 to 5. Row 6 writes a 0.
Between the frames Timer A changes the volume, from the
[tables of its sources](ymxs.md#following-one-effect). Those are not
packed, and do not need a ring.

In [Four rows, one square][four] every row sets both tone columns, and no
row sets R9. R9 is therefore a constant column. It does not need a ring,
and neither does the square wave on the timer, with its values 13 and 0.

| Register | Row 0 | Row 1 | Row 2 | Row 3 |
|---|---:|---:|---:|---:|
| R0 (fine) | 163 | 142 | **251** | 89 |
| R1 (coarse) | 2 | 12 | **4** | 2 |

[four]: https://github.com/odipar/YMXS/blob/main/doc/tunes/example.csv

The [encoder](../go/internal/ymxr/tune.go) writes the constant columns,
and the [binder](../go/internal/sndh/bound.go) adds the decoder for the
others. DTX3 uses ST4, and DTX4 to DTX7 use MAAT. The [packing
flags](tools.md#4-the-packers-flags-the-padding-and-the-fill) select one
of them. The examples here use DTX3 with a period multiple of 1 (`-dtx3
-period1`).

| setting | what it requires |
|---|---|
| the unit K | `R` and `RR` divide by K, DTX's `k` (DTX R8.9); rule 6 of SPEC.md 6 lengthens a tune until they do |
| Ring bytes per live column | Multiple of P, at least 2P, within reach (SPEC.md 3.3.3) |
| Period P, DTX3 to DTX5 | The column count times the period multiple, rounded up to a multiple of K (tools.md 4.10) |
| Period P, DTX6 | A power of two of at most 128 rows (tools.md 4.10) |
| Period P, DTX7 | 32 rows (SPEC.md 3.3.3) |

**6.2** A larger ring needs more memory, but can make the file smaller.
See tools.md 4.2 for the sizes that the packer tries, and 4.7 for a set of
tunes that shares one workspace.

---

## 7. What a reader rejects

A reader accepts the versions in the table of SPEC.md 3.3.5, and sources
with one, two or three columns of one byte. It reports the first error of
a file (SPEC.md 3.3.4), and its record is then empty (SPEC.md 7.4).

---

## 8. Checking a file

**8.1** With the [release tools](../README.md#getting-started), check the
`tune.ymxr` from 1.2, trace its first four frames, and bind the tune to
its DTX reader:

```bash
ymxr-check tune.ymxr
ymxr-trace -r4 < tune.ymxr
ymxr-bind < tune.ymxr > tune.ymxb
```

`ymxr-check` checks the numbers of sources, mappings and cuts, the rows of
a cut, the mapping and the cut of a stop, and the rules for pitch targets
(SPEC.md 6.4). It leaves out the other rules of SPEC.md 6.

In a source checkout, put `bin/` before these commands. There you can also
play the tune on [an emulated 68000 and in Hatari](tools.md#17-the-rigs).
Run these from the root of the repository, with `tune.ymxr` there:

```bash
python3 68k/test/emu/test_ymxr.py tune.ymxr
ym/play.sh tune.ymxr                  # under Hatari, with its sound on
```

**8.2** The first compares every frame that the 68000 plays with a model
of SPEC.md 4 and 5, and reports each frame and register that differs. With
`-hatari` it uses Hatari's emulation of the timers (tools.md 17.1).

**8.3** To test a reader, use the [conformance kit](conformance/TASK.md).
It has valid files and one invalid file, `wrong-version.ymxr`, whose
record is empty. Compare the length and the SHA256 of each record with
`MANIFEST.txt`. The file `four-timers.ymxr` breaks two rules for writers,
to test a reader: a source has early markers, and a row sets a register
and starts an effect on it.

---

## 9. The order to read

To write a reader or a writer, read the documents in this order:

1. [Requirements](requirements.md), R3, for what the format has to do.
2. SPEC.md, [the columns](SPEC.md#1-the-columns) and
   [the maps](SPEC.md#2-the-maps), for what a row means.
3. [The layout of the file](SPEC.md#33-the-tune-file), to find the data.
4. DTX, SPEC.md 1 and 2.2 to 2.8, for the tables, and the specification of
   ST4 or MAAT for the packed columns.
5. SPEC.md 4 and 5, for what happens in a frame and in a tick, and then
   section 6, the rules that follow from them.

The [glossary](glossary.md) defines the terms, and
[terminology](terminology.md) explains the chips.
