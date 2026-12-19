# Writing a tune file

If your tracker exports YMXS, start with the converter. If you need
direct control over the columns, use the [specification](SPEC.md).
The examples in sections 3 to 6 use versions 9 and 10. For later
features, select the layout in SPEC.md 3.3.5.

## 1. Two routes

**1.1** [YMXS](https://github.com/odipar/YMXS) defines tune data,
rates, chip values and writer rules. YMXR encodes that structure.

**1.2** Export [YMXS JSON](ymxs.md). Check it and pack the result.

```bash
ymxs-check < tune.json | ymxs-to-ymxr > tune.ymxr
```

**1.3** For direct output, choose the file version before allocating
columns. Encode the registers, timer operations and sources, then
pack the table. Check the result using section 8.

## 2. What a writer produces

**2.1** A tune file contains a header, a DTX3, DTX4 or DTX5 tune
table, a source index and one DTX1 table per stored source. Include
transformations, cuts and a claim list as required by the layout
(SPEC.md 3.3 to 3.6). Binding adds the DTX reader for playback
(BINARIES.md 1).

| Feature | Encoding |
|---|---|
| Mapping | [Transformations](SPEC.md#34-the-transformations) |
| Partial source | [Cut index](SPEC.md#35-the-cuts) |
| Copy from frame | [Source index](SPEC.md#31-the-source-index) |
| Square sync | [Sync procedure](sync.md) |
| Explicit timer ownership | [Claim list](SPEC.md#36-the-claim-list) |

---

## 3. The table

**3.1** Encode one row per frame at the header rate (SPEC.md 3.3).
Number effects i from 0 to 3 (1.10).

| Field | Versions in this example | Columns | First column for effect i |
|---|---|---|---|
| R0 to R13 | 9, 10 | 0 to 13 | - |
| Effect | 9, 10 | 14 to 29 | `14 + 4 * i` |
| Mapping | 10 | 30 to 33 | `30 + i` |

**3.2** Bit 7 usually marks a set column. With bit 7 clear, ignore the
value bits but retain any independent flags. Nine full-byte columns use 0
for unset and a companion bit to mark an explicit zero (SPEC.md 1.1). For
register layouts see SPEC.md 1.2 to 1.7.

**3.3** An unset row leaves registers unchanged and timers running.
Preserve explicit writes, even repeated values such as R13.

---

## 4. The effects

**4.1** Each effect has target, source, control and count (SPEC.md 1.8,
1.9). Targets 0 to 13 write one register, 14 to 24 write two or three
(2.1).

| Source byte | Operation |
|---|---|
| 0 | Leave source unchanged |
| `$80` | Stop (set bit with source 0) |
| Bit 7 set with source 1 to 127 | Start |

**4.2** Control bits 2 to 0 select the prescaler. Bit 3 defers a start,
bit 4 marks count 0 (256), bit 5 resets the place and bit 6 resets the
timer (SPEC.md 1.9, 4.8).

**4.3** Effects 0 to 3 use timers A, D, B and C (SPEC.md 2.3). Apply
rule 2(g) to the mapping column.

| Effect 0 alone | Use | Leave unset |
|---|---|---|
| Effect | 14 to 17 | 18 to 29 |
| Mapping (version 10) | 30 | 31 to 33 |

**4.4** Follow SPEC.md 6 for column selection and start flags. Players
apply set columns even on a rule violation (6.1). Rule 1 corresponds to
YMXS rule 1. The converter warns on YMXS violations (tools.md 7.2). Rules
2 to 6 apply to YMXR.

---

## 5. The sources

**5.1** A source is a DTX1 table with `R` rows and one column per target
register. Each value is one byte, so `W` is 1 and `C` is 1, 2 or 3
(SPEC.md 2.2, 3.1.3). Repeat from row `RR` or play once if `RR` equals
`R`.

**5.2** A source ends at a marker or a row count. For a marked source, set
bit 7 on the last row and clear it on all other rows (SPEC.md 3.2). Use
the column assigned in SPEC.md 2.1. Its register reads at most seven bits.
The single-register targets with markers are `setR1`, `setR3`, `setR5`,
`setR6`, `setR8` to `setR10` and `setR13`.

**5.3** Use a counted source for single-register targets that read all
eight bits (`setR0`, `setR2`, `setR4`, `setR7`, `setR11` and `setR12`).
Set bit 31 of the index entry. Since every bit in the row is data, count
`R` rows at playback (SPEC.md 3.1.6). For `setR7`, set bits 7 and 6 on
every row to set the port directions (SPEC.md 6, rule 2(f)).

The two-column `setEnvelope` source is also counted. Versions 4 and 5 used
a marker in bit 7 of the R12 column (SPEC.md 2.1.3, 2.1.4). Later layouts
use targets 25 to 27 for voice sync. See SPEC.md 2.1 for the supported
targets.

**5.4** For these examples, choose the version below (SPEC.md 3.3.5).
A version 7 player ignores bit 3 of the control column and misses
deferred starts.

| Example | File version |
|---|---|
| Without mapping | 9 |
| With mapping | 10 |
| First deferred start support | 8 |

**5.5** The shape of a source sets its sound (SPEC.md 2.2):

| the source | the sound |
|---|---|
| one row repeating | R13 rewritten at the timer's rate, restarting the envelope: a sync buzzer |
| two rows repeating to row 0 | a volume moving between a level and 0 at the timer's rate: a SID voice |
| many rows played once | a recording through a volume register: a digidrum |

**5.6** Without a lookup, source values are written unchanged. Different
sample levels then require different sources. An optional transformation
can change those levels while reusing the source.

**5.7 Transformations.** A source value becomes a lookup key: key k
selects entry k of the chosen transformation. A mapping selects the
lookup; mapping 0 is identity. YMXR can transform only the target's last
value: volume on `setVoiceX` or `setNoiseX`, shape on `setBuzzer`, the coarse
nibble on `setToneX`, the high byte on `setEnvelope`, or the sole value on
`setRn`. Values follow source-column order; earlier mapping parts must
be identity.

| Sample volume | Keys k | Levels n | Vn[k] |
|---|---|---|---|
| Register code | 0 to 15 | 0 to 15 | `floor(k * n / 15)` |

The chip's output levels are close to logarithmic (terminology.md 1).
Start a sample on `setR8` through `Vn`, or a `setVoiceA` source through
`[identity, identity, Vn]`. To fade, remap through lower levels while the
sample continues from its current place. The same source can play on
separate timers at different levels. For 8-bit sample keys, use a table
of 256 entries that converts each key to a YM volume. Transformations
can also change envelope shapes or noise-effect volume; they do not
change timing, source length or repeat position.

Write the mapping column with its set bit when a start changes the kept
mapping, or a remap changes the running mapping. A remap leaves the source
column unset. Byte `$00` preserves the kept mapping; `$80` explicitly
selects identity. Stops leave the mapping column unset. A deferred start
captures its mapping; subsequent remaps affect current ticks, and the
pending start retains its snapshot (SPEC.md 6, rule 2(g)).

| source column | key range | encoding |
|---|---|---|
| marker column of a marked source | 0 to 127 | key in bits 6 to 0, marker in bit 7 |
| `setR7` | 0 to 63 | key k stored as k + 192, port directions set |
| any other column | 0 to 255 | whole byte |

Check keys against the last entry. Preserve marker and port bits
(SPEC.md 2.1.5). For a single column, counted rows free the marker bit
for the key (3.1.6).

| Mapping | Transformation numbers | Example version (5.4) | Counted from key |
|---|---|---|---|
| One column, transformations only | 1 to 127 | 10 | 128 |

---

## 6. Packing the table

**6.1** In [Four rows, one square](ymxs.md), a frame sets the tone
period from two columns. Follow row 2 across both buffers. The labels
show effective register values after decoding the set bits (SPEC.md 1.1).

![Row 2 supplies 251 for R0 and 4 for R1 from separate rings](packing.svg)

The [encoder](../go/ymxr/tune.go) stores constant columns once. The
[binder](../go/sndh/bound.go) includes the decoder for the changing
columns. DTX3 uses ST4. DTX4 and DTX5 use MAAT. DTX5 permits nested
calls. [Packing flags](tools.md#4-the-packers-flags-the-padding-and-the-fill)
select the variant. These examples use DTX3 at the default period
multiple.

| setting | what it requires |
|---|---|
| the unit K | `R` and `RR` divide by K, DTX's `k` (DTX R8.9); rule 6 of SPEC.md 6 lengthens a tune until they do |
| Ring bytes per live column | Multiple of P, at least 2P, within reach (SPEC.md 3.3.3) |
| Period P | Column count rounded up to a multiple of K |

**6.2** A larger ring costs workspace but can reduce packed bytes.
See tools.md 4.2 for candidate sizes and 4.7 for sharing one workspace
across a set.

---

## 7. What a reader rejects

Use the version table in SPEC.md 3.3.5. Report the first file error
(3.3.4) and emit an empty record (7). Each stored source needs one,
two or three single-byte columns.

---

## 8. Checking a file

**8.1** Four checks:

```bash
bin/ymxr-trace -r4 < tune.ymxr        # the reader's record (SPEC.md 7)
bin/ymxr-bind < tune.ymxr > tune.bin  # bound with DTX's reader, or rejected
python3 68k/test/emu/test_ymxr.py tune.ymxr
ym/play.sh tune.ymxr                  # under Hatari, with its sound on
```

**8.2** The third plays the file on an emulated 68000 and checks every
frame against a model of SPEC.md 4 and 5 built from the tune's tables,
and reports the frame and the register that differ; `-hatari` plays it on
a real MFP (tools.md 17.1).

**8.3** [Kit versions and line counts](conformance/TASK.md) cover
valid files and the empty record for `wrong-version.ymxr`. Compare the
length and SHA256 of each record with `MANIFEST.txt`.

---

## 9. The order to read

Read [requirements](requirements.md) R3, then the
[column rules](SPEC.md#1-the-columns) starting at 1.1. Use
[the maps](SPEC.md#2-the-maps) to interpret the columns and
[the file layout](SPEC.md#33-the-tune-file) to locate the data.
Check section 6 against the frame and tick procedures in sections
4 and 5. See the [glossary](glossary.md) for definitions and
[terminology](terminology.md) for chip behaviour.
