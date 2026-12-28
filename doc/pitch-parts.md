# Cuts, mappings and deferred starts on a pitch source

This is the design for YMXR 0.48.0. A source on a pitch target, 31 to 34
([SPEC.md 3.7](SPEC.md#37-the-pitch-block)), gets three operations that
every other source has already. [Issue
685](https://github.com/odipar/YMXR/issues/685) compares their use with
their cost.

## 1. What a tune gets

| Operation | On a pitch source |
|---|---|
| Cut | The ticks play rows F to L. A change can move the cut while the source plays. |
| Mapping | It changes the level of each row, and on `pitchBuzzer` the shape, before the detune. |
| Deferred start | A start waits for the last row of the source before it. One of the two, or both, are pitch sources. |

In 0.47.2 the converter reports an error for a cut and for a deferred
start, and a pitch target does not use the mapping.

## 2. YMXS

A cut and a deferred start are defined for a pitch target already (YMXS,
SPEC.md 3.5, 3.7), and the check accepts them.

A mapping needs a new rule and a new version of the YMXS file. A mapping
has a part for each register. The proposal is that the part of the first
period register maps the level, and on `pitchBuzzer` the part of R13 the
shape. In an older file a pitch target goes on without the mapping, so
such a tune keeps its sound.

## 3. The tune file

A new version, 18, defines a cut and a deferred start on a pitch source.
Version 17 reserves them (SPEC.md 8.11), and a player for version 17 must
reject such a file. The columns are the same as in version 17: the cut
column (1.11) and bit 3 of the control column (4.8).

A mapping of a pitch source is not in the file. The converter writes one
detune for each combination of a mapping and a detune that the tune uses.

## 4. The converter

- **Mapping.** The distance of level l in the new detune is that of the
  mapped level in the old one. A change of the mapping is then a change
  of the detune in the file. The levels must have one order in all
  detunes of a tone, as today (6.2, rule 7). A mapped shape on
  `pitchBuzzer` needs a second source with the new shapes.
- **Cut and deferred start.** The columns are those of every other
  source, and the errors of 0.47.2 go.

## 5. The player

A pair has two chains, with a handler for each row
([BINARIES.md 1.6](BINARIES.md)). A handler writes only what changes from
the row before it, and aims the vector at the next one.

**A cut.** Row F comes after row L, so its handler has to write a
complete period. Each chain gets one more handler for this, the *entry*.
Row L aims at the entry, and the entry at row F + 1. A row that moves the
cut does this with the timer masked:

1. Aim the old row L at the row after it.
2. Write the level of the new row F to the entry, and its aim.
3. Aim the new row L at the entry.
4. If the place is outside the new cut, aim the vector at the entry.

A new note also writes the period of the entry. The memory is one
handler for each chain, 32 bytes for a tone and 64 for `pitchBuzzer`.

**A deferred start from a pitch source.** The handler of row L jumps to
the code that makes the switch, in place of its aim. If the next source
is a pitch source at the same rate, row L can aim at its first handler,
and the tick costs the same as every other one.

**A deferred start to a pitch source.** The frame fills a chain that does
not run. The switch of the other sources then writes the vector of that
chain, the count and the select.

**The ring.** With `-buffered` the advance does the same steps ahead of
the row. The ring has at most one move of a vector for each effect, and a
pending start counts as one.

## 6. What it costs

These are estimates, from the size of similar code in 0.47.2. A linked
player only has the code that its tunes use.

| Player code, bytes | Without a ring | With `-buffered` |
|---|---|---|
| Cut | 400 to 550 | 550 to 700 |
| Deferred start | 550 to 650 | 800 to 1,100 |
| Mapping | 0 | 0 |

The tick of the entry is up to 56 cycles longer than the usual tick of
that row, and the longest tick of a tone stays 168 cycles. Every tick
outside a cut and a switch costs the same as in 0.47.2.

One of the largest complete players has 49 bytes left for a distance in
its code. Other code has to move there before this fits.

## 7. The order of the work

1. The rule for the mapping in YMXS, with a tune for its kit.
2. The mapping in the converter, in Go and in Java.
3. The cut: the format, the model of the rig, the player and the
   converter.
4. The deferred start, in the same order.
5. The cycles and the sizes, the documents, and one full test.

## 8. Open questions

| Question | Proposal |
|---|---|
| Which part of a mapping changes the level? | That of the first period register: R0, R2, R4 or R11 |
| A source runs, and its next start waits. Can a row still change its note? | Report an error. The two chains are in use then, and a third one needs 1 KB for 32 rows of a tone. |
| Can a pitch source play once, or repeat from a later row? | Not in 0.48.0. Row L of a cut would be the place to add it. |
