# Conversion through YMXS

Use [YMXS](https://github.com/odipar/YMXS) JSON to inspect or edit
a tune before packing it. Start here if your tracker already exports
JSON. Otherwise convert a dump with `ym-to-ymxs`.

```mermaid
flowchart TD
    dump["YM dump"] -->|ym-to-ymxs| json["YMXS JSON"]
    json -->|ymxs-to-ymxr| tune["Tune file or multi file"]
    json -->|ymxs-to-sndh| music["SNDH file"]
    json -->|ymxs-to-prg| prg["TOS program"]
```

`ym-to-ymxr` combines import and packing. `YmxsTest` compares the
result with the two commands in sequence for each dump in `ym/test`.

## The two stages

**Import.** [YM import rules](https://github.com/odipar/YMXS/blob/main/doc/ym.md)
cover YM3!, YM3b, YM5! and YM6!, including drum duration, preemption,
register ownership and repeat rows. YM3 stores fourteen register
vectors after its signature. The importer uses 50 Hz, a clock of
2,000,000 and zero for R14 and R15. YM3b appends a long for the
repeat frame.

**Encoding.** Convert register writes and effects to columns. Select
the file version by the first matching condition in SPEC.md 3.3.5.
A more recent layout can include features from earlier ones.

## From YMXS operations to columns

| YMXS input | YMXR encoding |
|---|---|
| Register write | Set the register column. For a full-byte zero, set the companion bit (1.1, 1.2, 1.7). |
| Count 0 | Write 0 and set control bit 4. The MFP counts 256 (1.9). |
| `Start` | Set the source. Write a supplied target if it differs from the kept target. Write control and count for a reset, deferral, rate change or possibly stopped timer. |
| Inherited value differs across the wrap | Leave the column unset if playback preserves both values (rule 2(l)). |
| Deferred start | Set control bit 3 (4.8). |
| Rate change on a running timer | Set control for a changed select, reset or change to count 0. Write a changed count. |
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
| Sources | Number from 1 in order of first start (3.1). |
| Claims and restores | [Claim list](claims.md#41-the-claim-list) |

## Kept values

The schema tracks each effect's target, select, count and mapping, and
omits columns whose values can be reused. A change that sets only a
nonzero count, with both resets clear, leaves the control column unset.

A start runs with the target, the prescaler, the count and the parts the
timer keeps after its row (YMXS, SPEC.md 1.7). Where one of them differs
between the first pass and the loop, the schema leaves its column unset
and reads the columns back in both passes: the player keeps the value of
each pass there, or the conversion is an error (SPEC.md 6, rule 2(l)). A
change on an idle timer sets the values the timer keeps and leaves the
rate columns unset, and the next start writes them.

For mappings, it tracks the kept value for later starts, the running
value for ticks, and a pending deferred start's snapshot. After deferring
a change, the running mapping may be unknown: the rows do not determine
which tick reaches the source boundary. The next change of the mapping
then writes its column even if its mapping equals the kept value
(SPEC.md 6, rule 2(g)).

Kept values survive the wrap. At the repeat row the schema marks targets
and, for each effect that uses a transformation, all three mapping values
as unknown. The first subsequent start or change of the mapping writes
the required mapping. For select, count and timer-running state, it
compares the values before the repeat row with those after the last row.
Equal values can be reused; differing values require later rate-column
writes (SPEC.md 6, rule 4(e)).

## The place's reset

Control bit 5 encodes `placeReset`. A reset begins at the first row
of the cut. Otherwise reduce the previous place modulo the new source
length. If the result lies outside the cut, use its first row. The
rule also applies across a wrap (SPEC.md 1.8.4).

Version 7 set bit 5 outside its old rule 3(a). With the bit clear
the source length stayed the same, so playback agrees.

## A deferred start

A deferred start sets control bit 3 (SPEC.md 4.8). On a running
timer the old effect continues until the tick that reads its last
row. That tick applies the pending start. With `placeReset` clear,
use the previous cut's last row plus one, modulo the new source
length, then apply the new cut. YMXS version 5 reads as version 6.
YMXR version 8 reads as version 9.

The converter cannot determine the switch tick from tune rows alone.
After a deferred start, the next rate write must set both columns.
If a later change differs from the pending rate, write the differing
fields again at the next change, even for equal successive changes.
Until the next start, rule 4(e) of SPEC.md 6 applies.

- With either reset, supply any uncertain prescaler.
- With `timerReset`, also supply any uncertain count.
- Supplying both fields resolves this ambiguity.

A pending start retains its original mapping. A remap before the
switch changes the running and kept mappings. At the switch, apply
the saved mapping and preserve the kept mapping for later starts
(SPEC.md 1.10.3).

## Optional transformations

A timer begins with identity for every register. YMXR permits a
lookup only for the target's last register. On `setVoiceA`, a lookup
for R8 changes the volume while preserving pitch. On `setR8`, it
changes the only value.

For a fade, select successive volume tables without restarting the
sample. Two timers can share a sample at different levels. A lookup
can also convert 8-bit sample keys, change buzzer shapes or scale
noise volume. Timing, source length and repeats stay unchanged.

| Selection | YMXS JSON | YMXR |
|---|---|---|
| Preserve kept mapping | Omit the change | `$00` |
| Select identity | 0 | `$80` |
| Select a transformation | Positive index | Set bit and transformation number |

Version 10 adds transformed playback to version 9. Other features
can require a later layout. See [key ranges](writing.md#5-the-sources)
and SPEC.md 6, rule 2(g).

## Cuts

A start selects cut 0 for the whole source. Write it only if the
kept cut differs. For a change, use a numbered cut even for the whole
source. After a deferred start, the running source may differ when the
change occurs (SPEC.md 6, rule 2(i)).

Track kept, running and pending cuts separately. At the repeat row,
treat all three as unknown for effects using cuts 1 to 127. In
version 11, cut columns occupy 30 to 33 without mapping columns and
34 to 37 with them. Use SPEC.md 3.3.5 for later layouts.

<a id="what-is-an-error"></a>

## Conversion errors

For a valid YMXS tune that YMXR cannot encode, the tool reports the
error and exits 1. Check these limits first. References are
to [the specification](SPEC.md).

| Data | Limit | Reason |
|---|---|---|
| Frame rate | 1 to 65,535 | Word at offset 6 (3.3) |
| Sources | 127 | Source numbers 1 to 127 (1.8) |
| Selected transformations used by starts or remaps | 127 | Mapping numbers 1 to 127 (1.10) |
| Distinct cuts requiring a number | 127 | Cut numbers 1 to 127 (1.11) |
| Rows in a numbered cut | 65,535 | Word count (section 8) |
| Rows in a counted source | 65,535 | Word count (section 8) |
| Rows in a source with two or three columns | 65,534 | Column stride align(R) must fit a word (3.1.3, section 8) |
| Timer count | 0 to 255 | One byte in the data register (1.9) |
| Value in a marked source's marker column | 127 | Bit 7 marks the end (3.2) |
| Transformed `setR7` key | 63 | Bits 7 and 6 set the port directions (6, rule 2(f)) |
| Source value | 255 | One byte per column (3.1.3) |

**Targets and mappings.**

- A start or remap can transform only the target's last register
  (1.10). A mapping change must select the same part number for
  every possible target of that effect on that row.
- A start can select targets 0 to 27. Targets 28 to 30 (`syncVoiceA`
  to `syncVoiceC`) are reserved with the rest of 28 to 127 (2.1, 8).
- For sync targets 25 to 27, use the whole source and identity
  mapping. Start immediately and leave the cut unchanged (6, rule 2(k)).
- A shared source needs the same marker column on both targets
  (6, rule 2(d)). A source for `setR7` cannot also serve `setR0`,
  `setR2`, `setR4`, `setR11` or `setR12`. Each `setR7` row sets the two
  port directions (6, rule 2(f)).

**Loops.** Each column encodes one value per row. Compare the first
pass with the loop.

- If a start inherits different values, the player must retain the
  right value on each pass (6, rule 2(l)).
- A voice synced by a frame or tick needs the same sync length on
  both passes (1.12.2).
- If a rate change writes the control column, the timer must have
  the same running state on both passes. Writing a select to an idle
  timer starts it. Specify the prescaler if the kept select is
  uncertain. With `timerReset`, specify an uncertain count as well
  (6, rule 4(e)).

## The tools

Use standard input for a single dump or structure. Redirect standard
output to a file. Reports go to standard error.

For a multi, each tune becomes a subtune. The packer selects rings
for the set (tools.md 4.7). `ymxs-to-sndh` combines the tunes with
one core. For an intermediate file, use `ymxs-to-ymxr` to write a
multi file (BINARIES.md 0), then read it with `ymxr-sndh`.

```bash
bin/ym-to-ymxs < tune.ym | bin/ymxs-to-prg > TUNE.PRG
bin/ym-to-ymxs < tune.ym > tune.ymxs
bin/ymxs-to-sndh -tTitle < tune.ymxs > tune.sndh
```

Use `ym/play-ymxs.sh` to play a `.ymxs` file in Hatari. For a recording,
pass a WAV file name (tools.md 16.2).

```bash
ym/play-ymxs.sh tune.ymxs
bin/ym-to-ymxs < tune.ym | ym/play-ymxs.sh -v3000 run.wav
```

## Building

For Java, install `org.ymx:ymxs` and DTX with `mvn install` in each
checkout. See [build instructions](tools.md#19-the-two-trees).
