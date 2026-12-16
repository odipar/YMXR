# Conversion through YMXS

[YMXS](https://github.com/odipar/YMXS) is the tune data structure: rows of
registers and effects, the sources those effects run, and one rate a tune.
YMXS defines it once, in records, and encodes it as JSON, and every
conversion here passes through it.

    ym ──► ym-to-ymxs ──► YMXS ──► ymxs-to-ymxr ──► a tune file, or a
                                    │              multi file of several
                                    ├──► ymxs-to-sndh ──► an SNDH file
                                    └──► ymxs-to-prg  ──► a TOS program

`ym-to-ymxr` runs both stages in one call and writes the pipeline's
bytes, which `YmxsTest` reads back on every tune under `ym/test`.

A tracker can emit YMXS JSON for conversion to YMXR.

## The two stages

**Reading.** `Ym` converts a YM3!, YM3b, YM5! or YM6! dump into register
rows, effects, sources and a repeat row. Import rules cover drums preempting
square waves, drum duration from source rows and rate, effect volume
registers, and repeat rows that restore registers and restart effects
running through the wrap. A YM3 dump is fourteen vectors of one register
each and no header: the rate is 50 Hz, the clock 2,000,000, and R14 and R15
are zero, so it runs no effect; YM3b names the frame it repeats to in a long
after the vectors.

**Encoding.** `Schema` converts the structure into the columns of SPEC.md
1: set bits, bits marking zero values in full-byte columns, effect
columns, mapping columns, cut columns, source markers or counts, and timer
assignments.

## What each column is written from

| the structure | the columns |
|---|---|
| a row's registers | each in its column, with the set bit, and the bit beside it where a column that fills its byte is 0 (1.1, 1.2, 1.7) |
| a count of 0 | the count column at 0, and bit 4 of the control column beside it, which marks that 0 as the value the MFP counts 256 for (1.1, 1.9) |
| `Start` | source; target where it has one that differs from the kept target; control and count, at the prescaler and the count the timer keeps after the row (YMXS, SPEC.md 1.7), if a reset is set, the start is deferred, the rate changes or the timer may be stopped |
| a value a `Start` leaves to its timer that differs between the first pass and the loop | its column left unset, where the player keeps the value of each pass there (SPEC.md 6, rule 2(l)) |
| `deferred` of a `Start` | bit 3 of the control column, which the start sets (1.9, 4.8) |
| a `Change` of the rate on a running timer of the tune | control if the select changes, a reset is set or the count changes to 0; count if changed |
| a `Change` of the rate on an idle timer | the rate columns left unset; the next `Start` writes the rate the timer keeps (SPEC.md 6, rule 4(e)) |
| `Stop` | the source column at `$80`, the rate columns left unset (1.8) |
| the mapping of a `Start` | the mapping column, the number of the part the timer keeps after the row for the last register of the target, where it differs from the kept mapping (1.10; SPEC.md 6, rule 2(g)) |
| a `Change` of the mapping on a timer of the tune | the mapping column with the source column unset, the number of its part for the last register of the target, where the effect may run through another mapping (1.10; SPEC.md 6, rule 2(g)) |
| the cut of a `Start` | the cut column, 0 where it has no cut or its cut is the whole table of its source and the number of the cut otherwise, where it differs from the kept cut (1.11; SPEC.md 6, rule 2(i)) |
| a `Change` of the cut on a timer of the tune | the cut column at the number of its cut, with the source column unset, where it differs from the running cut (1.11.2; SPEC.md 6, rule 2(i)) |
| a `Change` on a timer outside the tune | every column left unset (SPEC.md 6, rule 2(a)) |
| the tune's cuts | numbered 1 upward in first-use order, in a tune file of version 11 where a row selects a cut 1 to 127 (3.3.5, 3.5) |
| the tune's transformations | those a part selects, numbered 1 upward in the order of the tune's list (YMXS, SPEC.md 1.9), in a tune file of version 10 where a row sets a mapping column to one (3.3.5, 3.4) |
| a source | a column a register of its target (3.1.3), repeating at its repeat row: bit 7 of the marker's column set on the last row (3.2), or, where that register reads its whole byte, rows a player counts and bit 31 of the index entry (3.1.6) |
| a source of one column every `Start` maps through a transformation, with a key of 128 or more | rows a player counts and bit 31 of the index entry (3.1.6) |
| a source a `Start` on `setR7` maps through a transformation | each key k as k + 192, the two port directions set (SPEC.md 6, rule 2(f)) |
| Timer A, D, B, C | effects 0, 1, 2, 3 (2.3) |
| the tune's sources | numbered 1 upward in the order a row first starts each (3.1) |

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

A start sets bit 5 of its control column where the structure sets
`placeReset`, and leaves it at 0 where the structure clears it: the
place keeps its row number modulo the row count of the source started,
on any target and across the wrap (SPEC.md 1.8.4; YMXS, SPEC.md 3.4.3).
A tune file of version 7 set bit 5 on every start outside the old rule
3(a), where the place it left was undefined; every such file reads as it
played, since its starts with bit 5 at 0 name a source of the row count
of the one before.

## A deferred start

A start with `deferred` set sets the control column with bit 3 (SPEC.md
4.8): a player arms it on a running timer and performs it at the tick
that reads the last row of the running source. Until that tick the timer
counts at the rate of the effect before it, so the schema counts the
rate as open after a deferred start, and the next row that sets a rate
column of the effect sets both. With `placeReset` clear the source
started continues the count of the rows the running source played, at
its row count modulo R of the source started (YMXS, SPEC.md 3.5.3,
version 6). A structure of version 5 reads as version 6, and a tune file
of version 8 as version 9.

A change of the rate after a deferred start sets the timer, and the tick
that performs the start then sets the start's rate. The rows leave that
tick open, so up to the next start the schema counts a prescaler or a
count of a change as open where it differs from the start's, and the next
change writes it again, even where the two changes are equal (SPEC.md 6,
rule 4(e)). A change with `timerReset` or `placeReset` that leaves out an
open prescaler, or with `timerReset` that leaves out an open count, is an
error; one that sets both fields converts.

A deferred start captures its row's mapping. A change of the mapping
while it is pending changes the running effect and the kept mapping; the
pending start retains its snapshot. At the source boundary it installs
that snapshot, leaving the kept mapping for subsequent starts (SPEC.md
1.10.3).

## Optional transformations

A timer keeps a part for each register, the identity until a start or a
change sets another: source values reach the register unchanged. A
transformation is an optional lookup table, selected by a part. YMXR
permits it only on the target's last register; the part of every earlier
register is the identity. On `setVoiceA` a part for R8 changes the volume
and leaves the pitch; on `setR8` it changes the sole value.

Use volume tables to play a sample at different levels without copying
its source. Successive changes of the mapping produce a fade without
restarting it; independent timers can run the same sample at separate
levels. A table can also convert 8-bit sample keys to YM volume values,
change buzzer shapes, or scale a noise effect's volume. The table changes
values alone; source timing, length and repetition remain unchanged.

In YMXS JSON, 0 denotes identity and a positive number selects a
transformation. In YMXR columns, the set bit distinguishes an explicit
identity selection (`$80`) from an unset mapping (`$00`, preserve the
kept value). The schema emits version 10 only when a row selects a
transformation; identity-only tunes remain version 9. [writing.md](writing.md)
5.7 covers key ranges and [SPEC.md](SPEC.md) 6, rule 2(g) defines the
column-write algorithm.

## Cuts

A `Start` without a cut, or under the whole table of its source, runs as
it does in version 10: its cut is 0, and the schema writes its cut column
only where the kept cut is another. A `Start` under another cut, and a
`Change` of the cut on a timer of the tune, select a cut of the index,
numbered in first-use order, two of the same rows one cut. A `Change` of
the cut writes the number of its cut where the cut is the whole table of
the running source too: after a deferred start the rows leave the running
source open, and a numbered cut reads the same rows (SPEC.md 6, rule
2(i)).

The schema tracks the kept, the running and the pending cut of each effect
as it tracks the mapping, and at the repeat row opens the three of each
effect that runs under a cut 1 to 127. It emits version 11 where a row
selects a cut 1 to 127: the cut columns at 30 to 33 where no row maps a
value, and at 34 to 37 after the mapping columns where one does (SPEC.md
3.3.5).

## What is an error

A structure this format cannot encode is an error: the tool reports the
row or the source and exits 1.

| the structure | why |
|---|---|
| more than 127 sources | the source column numbers 1 to 127 (1.8) |
| more than 127 transformations a part selects, and a start, or a change of the mapping on a timer of the tune, through one | the mapping column numbers 1 to 127 (1.10) |
| more than 127 cuts, and a start, or a change of the cut on a timer of the tune, under one | the cut column numbers 1 to 127 (1.11) |
| a cut of more than 65,535 rows, and a start, or a change of the cut on a timer of the tune, under it | a player counts a cut's rows in a word (section 8) |
| a counted source of more than 65,535 rows | a player counts its rows in a word (section 8) |
| a source of two or three columns of more than 65,534 rows | a player keeps the stride of its columns, align(R), in a word (3.1.3, section 8) |
| a count past 255 | the count column is the timer's data register, a byte (1.9) |
| a start, or a change of the mapping on a timer of the tune, with a transformation for a register other than the last of its target | the mapping column maps the last value alone (1.10) |
| a start on `syncVoiceA` to `syncVoiceC`, targets 28 to 30 | the target column numbers 0 to 27, and 28 to 127 are left to a later version (2.1, section 8) |
| a value a start leaves to its timer that differs between the first pass and the loop, where the player keeps another there | a column is one value a row (SPEC.md 6, rule 2(l)) |
| a sync length that differs between the first pass and the loop, on a voice a frame or a tick syncs | a sync length column is one value a row (1.12.2) |
| a change of the mapping on an effect that may run on two targets, to parts of two numbers for their last registers | a mapping column is one number a row (1.10) |
| a change of the rate that writes the control column where the timer runs in one pass and is idle in the other, or where the select or the count it counts at differs between the passes | a select written to an idle timer starts it, and the control column has one select (SPEC.md 6, rule 4(e)) |
| a source on two targets whose markers are in different columns | a source has one marker column (SPEC.md 6, rule 2(d)) |
| a source on `setR7` and on `setR0`, `setR2`, `setR4`, `setR11` or `setR12` | every row of a source on `setR7` has the two port directions, bits 7 and 6 (SPEC.md 6, rule 2(f)) |
| a value past 127 in the marker's column of a marked source | bit 7 of that column is the marker (3.2) |
| a key past 63 of a source a start on `setR7` maps through a transformation | bits 7 and 6 of each row are the two port directions (SPEC.md 6, rule 2(f)) |
| a value past 255 | a column of a source is one byte (3.1.3) |

## The tools

The tools read standard input, write standard output and report on
standard error (tools.md).

A YMXS multi of several tunes is a set of subtunes, one tune file each,
their rings chosen for the set (tools.md 4.7), which `ymxs-to-sndh` puts
behind one core. `ymxs-to-ymxr` writes those tune files as one multi file
(BINARIES.md 0), which `ymxr-sndh` reads.

```bash
bin/ym-to-ymxs < tune.ym | bin/ymxs-to-prg > TUNE.PRG
bin/ym-to-ymxs < tune.ym > tune.ymxs
bin/ymxs-to-sndh -tTitle < tune.ymxs > tune.sndh
```

`ym/play-ymxs.sh` runs the first of those under Hatari, from a file or
from standard input, and records the run to a WAV it is named
(tools.md 16.2):

```bash
ym/play-ymxs.sh tune.ymxs
bin/ym-to-ymxs < tune.ym | ym/play-ymxs.sh -v3000 run.wav
```

## Building

YMXS is a Maven dependency, `org.ymx:ymxs`, so a build needs `mvn
install` in the YMXS checkout, as it does in DTX's.
