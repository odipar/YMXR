# Writing a tune file

## 1. Two routes

**1.1** YMXR encodes the tune data, rates and chip values defined
by [YMXS](https://github.com/odipar/YMXS/blob/main/doc/SPEC.md), subject to
its writer rules.

**1.2** Check and pack [YMXS JSON](ymxs.md). To follow the packing
example in section 6, download Steen's [*Hydrophobic Sealant*][song].

[song]: https://raw.githubusercontent.com/odipar/YMXS/main/doc/tunes/hydrophobic.ymxs

```bash
ymxs-check < hydrophobic.ymxs | ymxs-to-ymxr > tune.ymxr
```

**1.3** For direct export choose the
[tune version](SPEC.md#tune-versions) before allocating columns.
Section 3 illustrates versions 9 and 10. Encode registers, operations
and sources, pack, then check (8).

## 2. What a writer produces

**2.1** Include header, DTX3 to DTX6 tune table, indexed DTX1 sources
and the applicable features below (SPEC.md 3.3 to 3.6). Binding adds
the reader (BINARIES.md 1).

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
Preserve repeated writes. In *Hydrophobic Sealant*, rows 3,840 and
3,841 both set R13 to 13. Each write restarts the envelope.

---

## 4. The effects

**4.1** Each effect has target, source, control and count (SPEC.md 1.8,
1.9). Targets 0 to 13 write one register, 14 to 24 write two or three.
With sync enabled, 25 to 27 sync tone A to C (2.1). YMXS targets 28
to 30 have no YMXR encoding (rule 2(k)).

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
apply set columns even on a rule violation (SPEC.md 6.1). Rule 1
corresponds to YMXS rule 1. The converter warns on YMXS violations
(tools.md 7.2). Rules 2 to 6 apply to YMXR.

---

## 5. The sources

**5.1** Number stored sources by first start, then timer A to D
on ties. Use DTX1, `R` rows, `W` = 1, `C` = 1, 2 or 3 (one column per
target register). Repeat at `RR` or play once for `RR` = `R`
(SPEC.md 2.2, 3.1.3). For copy from frame reserve the last source
number and write a zero index entry instead of a table (3.1.7).

**5.2** For marked sources set bit 7 only on the last row in the
column from SPEC.md 2.1 and 3.2. Single-register cases are `setR1`,
`setR3`, `setR5`, `setR6`, `setR8` to `setR10` and `setR13`.

**5.3** For full bytes set index bit 31 and count `R` rows (3.1.6).
This covers `setR0`, `setR2`, `setR4`, `setR7` (set port bits 7 and
6 throughout, rule 2(f)), `setR11`, `setR12` and `setEnvelope`.
Versions 4 and 5 marked R12 bit 7 on `setEnvelope` (2.1.3, 2.1.4).
For sync targets 25 to 27 see 4.1.

**5.4** Example versions (SPEC.md 3.3.5). Version 7 ignores control
bit 3 and misses deferrals.

| Example | File version |
|---|---|
| Without mapping | 9 |
| With mapping | 10 |
| First deferred start support | 8 |

**5.5** Typical sources (SPEC.md 2.2).

| Source | Sound |
|---|---|
| One repeating row | Sync buzzer, restart envelope via R13 each tick |
| Two rows repeating to 0 | SID voice, alternate volume level and 0 |
| Play once | Digidrum, recorded volume sequence |

**5.6** Identity writes unchanged values. Use transformations to
share samples across volume levels.

**5.7 Transformations.** Key k selects entry k. Mapping 0 is identity.
Only the final register in source-column order permits lookup.
For `setVoiceX` and `setNoiseX` transform volume, for `setBuzzer`
shape, `setToneX` coarse, `setEnvelope` high byte and `setRn` its
sole value.

| Sample volume | Keys k | Levels n | Vn[k] |
|---|---|---|---|
| Register code | 0 to 15 | 0 to 15 | `floor(k * n / 15)` |

Output levels are nearly logarithmic (terminology.md 1). Map
`setR8` through `Vn` or `setVoiceA` through `[identity, identity, Vn]`.
Remap to lower levels for a fade. Timers may share the same sample
at different volumes. For 8-bit keys use 256 volume entries.
Mapping preserves timing, length and repeat.

Set the mapping bit for changed kept mappings at start or changed
running mappings at remap. A remap omits source. Stops omit mapping.
Use `$00` to preserve mapping and `$80` for identity. See [pending
starts](ymxs.md#a-deferred-start) for snapshot rules (rule 2(g)).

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

<a id="frame-rings"></a>

## 6. Packing the table

**6.1** Each changing column decodes into a separate ring. Read the
same position in both tone columns. These are register values after
decoding the set bits (SPEC.md 1.1).

| *Hydrophobic Sealant* | Row 0 | Row 1 | Rows 2 to 5 | Row 6 |
|---|---:|---:|---|---:|
| R0 (fine) | 239 | 224 | Unset | 119 |
| R1 (coarse) | 0 | 1 | Unset | 0 |

R1 retains 1 on rows 2 to 5. Row 6 writes 0. Meanwhile Timer A
changes the volume using [source tables](ymxs.md#following-one-effect)
outside the frame rings.

For comparison, [Four rows, one square][four] sets both tone
columns on every row. R9 is always unset. Neither R9 nor the
timer's square wave (13 and 0) needs a frame ring.

| Register | Row 0 | Row 1 | Row 2 | Row 3 |
|---|---:|---:|---:|---:|
| R0 (fine) | 163 | 142 | **251** | 89 |
| R1 (coarse) | 2 | 12 | **4** | 2 |

[four]: https://github.com/odipar/YMXS/blob/main/doc/tunes/example.csv

The [encoder](../go/ymxr/tune.go) stores constant columns once. The
[binder](../go/sndh/bound.go) includes the decoder for the changing
columns. DTX3 uses ST4. DTX4 to DTX6 use MAAT. DTX5 and DTX6 permit nested
calls. [Packing flags](tools.md#4-the-packers-flags-the-padding-and-the-fill)
select the variant. These examples use DTX3 with period multiple 1
(`-period1`, the default).

| setting | what it requires |
|---|---|
| the unit K | `R` and `RR` divide by K, DTX's `k` (DTX R8.9); rule 6 of SPEC.md 6 lengthens a tune until they do |
| Ring bytes per live column | Multiple of P, at least 2P, within reach (SPEC.md 3.3.3) |
| Period P | Round the column count times the period multiple up to a multiple of K (tools.md 4.10). |

**6.2** A larger ring costs workspace but can reduce packed bytes.
See tools.md 4.2 for candidate sizes and 4.7 for sharing one workspace
across a set.

---

## 7. What a reader rejects

Use the version table in SPEC.md 3.3.5. Each stored source needs
one, two or three single-byte columns. Report the first file error
(SPEC.md 3.3.4) and emit an empty record (SPEC.md 7.4).

---

## 8. Checking a file

**8.1** With the [release tools](../README.md#getting-started), trace
the first four frames of `tune.ymxr` from 1.2 and bind the tune to
its DTX reader.

```bash
ymxr-trace -r4 < tune.ymxr
ymxr-bind < tune.ymxr > tune.ymxb
```

For the same checks from a source checkout, prefix both commands
with `bin/`. For the [emulator and Hatari](tools.md#17-the-rigs),
run from the repository root with `tune.ymxr` there.

```bash
python3 68k/test/emu/test_ymxr.py tune.ymxr
ym/play.sh tune.ymxr                  # under Hatari, with its sound on
```

**8.2** The emulator compares each 68000 frame with the tune table
model (SPEC.md 4 and 5), identifying differing frames and registers.
`-hatari` uses Hatari's MFP emulation (tools.md 17.1).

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
