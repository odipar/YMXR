# Conversion through YMXS

`ymxs-to-ymxr` converts a YMXS tune, such as an export of
[RhYMe](https://rhyme.st/), to a `.ymxr` file. This guide explains what
each part of a tune becomes, and which tunes cannot be converted. To hear
an export, see [Getting started](../README.md#getting-started). To see the
result in numbers, [trace the first seven rows](tools.md#14-the-pipe).

Clause numbers without a document are those of [SPEC.md](SPEC.md).

## Following one effect

In the opening of Steen's [*Hydrophobic Sealant*][song], Timer A changes
the volume of voice A. The [converter](../go/internal/schema/schema.go)
makes this effect 0, which has columns 14 to 17: target, source, control
and count.

[song]: https://github.com/odipar/YMXS/blob/main/doc/tunes/hydrophobic.ymxs

| Tune row | Timer A | What changes in the effect columns |
|---|---|---|
| 1 | Start `square 15` on R8 | Set target 8, source 1, both resets, prescaler 50 and count 93 |
| 2 | Continue | Leave all four columns unset |
| 3 | Switch to `square 14` | Set source 2 only |
| 4 | Switch to `square 13` | Set source 3 only |
| 5 | Switch to `square 11` | Set source 4 only |
| 6 | Stop before the frame writes 12 to R8 | Set the source byte to `80` (hex) |

In rows 3 to 5 only the source changes, so the timer goes on at the same
rate.

**Why does `80` mean both zero volume and stop?** The byte is in two
different places, and means something else in each:

| Location | Bytes (hex) | Meaning |
|---|---|---|
| DTX1 source 3 | `0D 80` | Volume 13, then 0 with the end bit set |
| Tune row 6, column 15 | `80` | Stop Timer A |

**What happens at a tick?** At each start the
[frame code](../68k/player/effect.S) writes the two bytes of the source
into the two [square handlers](../68k/player/ticks.S). At each tick one of
them writes its byte to R8 and sets the vector of the timer to the other.
After row 4 the volume therefore alternates between 13 and 0, and the tick
does not read the table again.

See [four rows in hex](SPEC.md#square-example) for a smaller example, in
version 9.

<a id="the-two-stages"></a>

## Encoding a tune

The converter writes the register writes and the effects of each row as
columns. It then selects the [version](SPEC.md#tune-versions) of the file,
the lowest one that has every feature of the tune (3.3.5). A later version
includes the earlier features. A tune with an explicit claim needs version
16, for example, even if it only plays a square wave. So does a tune with
the [bar column](SPEC.md#113-the-bar) of `-perf`. A tune with a start on a
[pitch target](#pitch-targets) needs version 17. If a source there plays
under a cut from 1 to 127, or a deferred start is from or to it, the tune
needs version 18.

**Can I convert a YM file?** Yes. To edit the tune first, use
[`ym-to-ymxs`](tools.md#ym-import) of YMXS. `ym-to-ymxr` does both steps
at once, with the same importer. `ParityTest` compares the
[two routes](tools.md#14-the-pipe) for every dump in `ym/test`, and for the
cases that YMXS shares.

The [import rules of YMXS][ym] describe the formats YM3!, YM3b, YM5! and
YM6!, and what happens to loops, names, drums and registers that two
effects use.

[ym]: https://github.com/odipar/YMXS/blob/main/doc/ym.md

## From YMXS operations to columns

A row sets a column only where the player needs the value. Everything else
stays unset, which packs well.

| YMXS input | YMXR encoding |
|---|---|
| Register write | Set the register column, unless the tune never makes the register heard ([tools.md 7.7](tools.md#7-ymxs-to-ymxr-ymxs-to-sndh-and-ymxs-to-prg)). For a full-byte zero, set the companion bit (1.1, 1.2, 1.7). |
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
| Start on a pitch target | Also set the note and the detune, with a coarse bit of 1 (1.14). The mapping is the identity. |
| Change of the note, the detune or the level part of a pitch source that runs | Set the note and the detune if one of the three is another one than before (1.14). |
| Recut of a pitch source that runs | If the running cut differs, write the cut number, and set the note and the detune with a coarse bit of 1 (1.14.3). |
| Change of the shape part of a pitch source that runs | If a shape of the source changes, start the source with the new shapes. Leave the target unset, and set the rate columns as for every other change. Set the note and the detune with a coarse bit of 1. |
| Change of the note, the detune, the level part or the shape part on an idle timer, or while a source runs on another target | Leave the pitch columns unset until the next start on a pitch target. |
| Remap on a timer whose last source is on a pitch target | Leave the mapping column unset until the next start on another target. |
| Recut on an idle timer whose last source is on a pitch target | Leave the cut column unset until the next start. |
| Change outside the tune's timers | Leave every column unset (rule 2(a)). |
| Cuts | Number distinct cuts from 1 in first-use order (3.5). |
| Transformations | Number those that a part of a register selects, from 1 in tune list order (3.4). |
| Scales | The pitch block has the two numbers of each scale, and the number of entries that the tune uses (3.7.2). |
| Detunes | The pitch block has those that rows select, each through its level part (3.7.4). |
| Stored source | One column per target register. Mark the last row with bit 7 or count rows and set index bit 31 (3.1.6, 3.2). |
| Source on a pitch target | One column with the levels, which have new numbers, and for `pitchBuzzer` with the shapes through the shape part (3.7) |
| Single column always mapped, key at least 128 | Count rows and set index bit 31 (3.1.6). |
| Transformed `setR7` | Store k + 192 for key k to set both port directions (rule 2(f)). |
| Timers A, D, B, C | Effects 0, 1, 2, 3 respectively (2.3). |
| Stored source numbers | Number from 1 by first start in the file, then timer A to D on ties. Skip unused sources and retain distinct duplicates (3.1.5). |
| Copy from frame (YMXS source 0) | Reserve the last number S with index entry 0. A YMXR source byte of `$80` stops the effect (3.1.7). |
| Claims and restores | [Claim list](claims.md#41-the-claim-list) |

## Kept values

A timer keeps its target, prescaler, count, note and detune, and each part
of its mapping: those of the registers, the level part and the shape part
(YMXS, SPEC.md 1.7). A start can leave these out, and the converter first
computes their values after each row. It then compares them with what the
player has. A start without a cut plays the whole table.

- On a running timer, a change of only the count sets only the count
  column. A reset and a count of 0 need the control column too.
- On an idle timer, a new prescaler or count is written at the next start,
  and a new mapping or cut in the row of the change (rules 2(g) and 2(i)).
  If the last source is on a pitch target, that row leaves these two to a
  later start as well. A timer is also idle after a source that plays once
  has ended.

**What happens at the repeat row?** The player can reach it in two ways:
from the row before it, and from the last row. A value can be left out
there only if it is the same both times. The converter compares the
prescaler, the count and whether the timer runs, and writes them again
later where they differ (rule 4(e)). The next start that has a target
always writes it. Where a start leaves out a value that is different in
the two passes, the column stays unset, provided that the player then
has the right value in both (rule 2(l)).

**What about mappings and cuts?** The converter tracks three of each: the
kept one, the one that the running source uses, and the one of a pending
start. For an effect with transformations, all three mappings count as
unknown at the repeat row, so that the next start or change writes the
column. The same is true of cuts for an effect with a cut from 1 to 127.

## The place's reset

A start with `placeReset`, control bit 5, begins at the first row of its
cut. Without it the source goes on at the place where the timer was,
modulo the length of the new source. If that is outside the cut, it begins
at the first row of the cut. This is also so after the tune repeats
(1.8.4).

In version 7 the converter could leave bit 5 clear only between sources of
the same length, because of an older rule 3(a).

The player has the place of a pitch source separately from that of every
other one. A start from a pitch target to another target therefore needs
`placeReset`, and so does one the other way round. A deferred start after
a source that repeats is correct without it, because its place follows
from the last row of that source. Before the first start of a timer the
place is 0.

## A deferred start

A deferred start, control bit 3, waits until the running source is at the
last row of its cut (4.8). Without `placeReset` its place is then the row
after that last row, to which the modulo applies as above. YMXS files of
version 5 are read as version 6, and YMXR files of version 8 as version 9.

The tick of the switch is not in the rows, so after a deferred start it is
uncertain which values the timer uses. Until the next start the converter
follows these rules (4(e)):

- The next change writes the prescaler and the count that it has, even
  where they are the same as before. A later change does so again where
  they differ from those of the pending start.
- A reset needs a known prescaler, and `timerReset` also a known count.
  The change has to have them.
- A remap changes the mapping of the running source and the kept one. If
  the pending start has another mapping, the running mapping is unknown
  from then on, and the next remap is written even if it is the same (rule
  2(g)). At the switch the saved mapping is installed, and the kept one
  does not change (1.10.3).

If the running source or that of the pending start is on a pitch target,
fewer values can change before the switch
([Pitch targets](#pitch-targets)).

## Optional transformations

Every register begins with the identity, which leaves the values of a
source as they are. A mapping can change only the last register of a
target, such as R8 for both `setVoiceA` and `setR8`. The guide for writers
has [examples](writing.md#5-the-sources): fades of a sample, 8-bit keys,
and mappings for noise and the buzzer. If a song has a sample as a
separate source for each volume, the tools can use one of them with a
transformation for each other volume ([tools.md
7.8](tools.md#7-ymxs-to-ymxr-ymxs-to-sndh-and-ymxs-to-prg)).

| Selection | YMXS JSON | YMXR |
|---|---|---|
| Preserve kept mapping | Omit the change | `$00` |
| Select identity | 0 | `$80` |
| Select a transformation | Positive index | Set bit and transformation number |

Version 10 is version 9 with transformations (3.3.5).

## Cuts

A start that plays the whole table uses cut 0. A change always uses a
numbered cut, also for the whole table, because a deferred start can
have replaced the running source by then, and cut 0 would mean the whole of
the new one (rule 2(i)).

In version 11 the cuts are in columns 30 to 33, or in 34 to 37 if the tune
has mappings. See 3.3.5 for later versions.

## Pitch targets

A source on a pitch target, 31 to 34, has levels in place of periods. The
scale of the tune, and the note and the detune of the timer, define the
period of each level (YMXS, SPEC.md 3.10). In the file the scales and the
detunes are in the pitch block (3.7), and the note and the detune of a row
are in the pitch columns (1.14). The player calculates the periods.

**What does the file have for a level part and a shape part?** The mapping
column is only for the parts of registers. The converter applies the other
two:

- A level part replaces each level by another one (YMXS, SPEC.md 3.10.4).
  The file has the result as a detune, in which a level has the entry of
  the one that replaces it. A change of the level part is a change of the
  detune there.
- A shape part replaces the shapes in the rows of a source on
  `pitchBuzzer`. The file has the source once for each list of shapes. If
  the shape part alone changes while the source runs, the file has a start
  of the source with the new shapes, at the same place and rate.

In this example a tune of four rows plays once, with a source on
`pitchBuzzer`. Transformation 1 maps every level to 1, which stops the
vibrato, and transformation 2 maps shape 8 to shape 12. In a column -N is
N rows that leave the field unset (YMXS, json.md 1.9). The scale, the rate
and the resets are left out here.

```json
"sources": [
  {"name": "wave", "repeat": 0, "values": [[0,8],[1,8],[2,8],[1,8]]}
],
"transformations": [
  {"name": "still", "entries": [1,1,1]},
  {"name": "up", "entries": [0,0,0,0,0,0,0,0,12]}
],
"detunes": [{"name": "vibrato", "entries": [-14,0,14]}],
"timerA": {
  "source": [1,-3], "target": [34,-3],
  "mapping": {"level": [1,0,-2], "shape": [0,-1,2,-1]},
  "first": [-3,0], "last": [-3,1],
  "note": [1024,-3], "detune": [1,-3]
}
```

The rows of the file have these values:

| Row | Timer A | Source | Cut | Note | Detune | Coarse bit |
|---:|---|---|---|---:|---:|---:|
| 0 | Start with level part 1 | 1 | Unset | 1,024 | 0 | 1 |
| 1 | Level part 0 | Unset | Unset | 1,024 | 1 | 0 |
| 2 | Shape part 2 | 2 | Unset | 1,024 | 0 | 1 |
| 3 | Cut to rows 0 and 1 | Unset | 1 | 1,024 | 0 | 1 |

Source 1 of the file has shape 8 in each row, and its list has the detunes
0, 0, 0 and -14, 0, 14. Source 2 has shape 12, and its list has only the
second detune, as number 0. The file is version 18, because of the cut in
row 3. Without that cut it is version 17.

**Which numbers do the levels have?** For a tone the converter numbers them
again in the order of their entries in the scale, the lowest first. The
player writes the two halves of a period in an order that depends on which
of two levels has the higher pitch, and one order must fit all detunes of
the source, each through its level part. Two levels with the same entry in
each of these detunes become one. For `pitchBuzzer` the levels are in the
order of their numbers in the tune. A level that no row of the source has
is left out.

**Which detunes does the file have?** Those that a row selects while a
pitch source runs, once for each level part. Each source has a list of
them, in the order of their first use, and the row has the number of a
detune in that list. Detunes with the same entries are one, and sources
with the same list share it.

**When is a source in the file more than once?** If a timer starts it on
two pitch targets, on a pitch target and another one, or on `pitchBuzzer`
with two lists of shapes. Two timers share it on pitch targets if the
shapes are the same, if one order of the levels fits the detunes of both,
and if the [limits](#conversion-errors) for levels and detunes allow it.

A source of one row has that row twice, and a source with one level has a
second level that no row uses. The player needs two of each (3.7). After a
source of one row, an immediate start of a longer one resets the place in
the file, also without `placeReset` in the tune. The place in the tune is
0 then.

**Can a pitch source have a cut?** Yes. A start can play a part of the
source, and a change can set another cut while it runs. The row of such a
change also sets the note and the detune, because the player makes the
handlers of the source again, as for a new note.

**Can a start be deferred?** Yes, to a pitch source, from one, or both. The
player makes the handlers of the new source in the row of the start, and
uses those of the source before it until the switch. Until then a change
can set the rate, the resets, and the mapping of a source on another
target. Another note, detune, level part, shape part or cut for one of the
two sources is an error. Set it in the row of the start, or after the wait.

The converter calculates from the rates and the cuts in which rows the
start can still wait (6.2, rule 7(d)). For example, the source before it
plays at prescaler 50 and count 61 in a tune of 50 Hz. If its cut has 15
rows, the row after the start can set another note. If the cut has 16
rows, that is an error.

**When does the frame write the period?** In these rows. If such a row sets
the note and the detune, its coarse bit is 1 (1.14).

- A row that starts a pitch source at its frame, or resets its place. In
  the file, a change of the shape part is such a start.
- A row that changes the note, the detune or the level part, if the high
  byte of the period of a level changes, in the first pass or in the loop.
- Each row that changes one of these three, if all rows of the cut have the
  same level through the level part. This also applies if the file has one
  level for two that the level part maps to different ones.

After every other change the new period comes with a tick: the next one
whose row has another level than the row before it (YMXS, SPEC.md 3.10.6).
After a change of the cut and at the switch of a deferred start, the next
tick writes the period, also for the same level (4.3.3, 4.8).

**What if a row sets a register of the target?** While a pitch source runs,
the file leaves out R0 to R5, R11 and R12 if they are a register of its
target. The player writes the registers of a row after its effects, and a
tick writes the high byte of a period only if it changes, so the register
could keep the value of the row. The tool prints a
[warning](tools.md#7-ymxs-to-ymxr-ymxs-to-sndh-and-ymxs-to-prg), except for
the row that starts the source, where the start writes the period.

- A row that restores the timer keeps its registers. They are the values
  for after the source.
- If copy from frame or a frame sync later reads the value of such a
  register, the row in which it does so sets the register.
- The frame sync of a voice is left out while a pitch source runs on its
  period (YMXS, SPEC.md 3.9.3).
- After a deferred start that waits, this is about the new source from the
  next row on. The registers of the source before it stay in the file, and
  the tool prints a warning if that source can still run.

**What if a second timer writes the same period?** That is an error if its
source is known to run at the same time: one that repeats, copy from
frame, or one that starts while the pitch source runs. A source that plays
once can end before the pitch source starts, and a deferred start can come
after it. For both there is only the warning of YMXS rule 2. The same is
true of a pitch source as long as its deferred start can wait. A second
timer can write R13 beside `pitchBuzzer`.

**What about the parts of registers?** A pitch target does not use them.
The timer keeps them for the next start on another target, which then sets
the mapping column.

<a id="what-is-an-error"></a>

## Conversion errors

Some valid YMXS tunes cannot be encoded. The converter then exits with 1
and one of [these messages](SPEC.md#65-errors-of-a-writer).

| Data | Limit | Reason |
|---|---|---|
| Frame rate | 1 to 65,535 | Word at offset 6 (3.3) |
| Sources in the file | 127 | Numbers 1 to 127 include copy from frame if used (3.1.5). |
| Transformations that a start or a remap selects for a register | 127 | Mapping numbers 1 to 127 (1.10) |
| Distinct cuts requiring a number | 127 | Cut numbers 1 to 127 (1.11) |
| Rows in a numbered cut | 65,535 | Word count (section 8) |
| Rows in a counted source | 65,535 | Word count (section 8) |
| Rows in a source with two or three columns | 65,534 | Column stride align(R) must fit a word (3.1.3, section 8) |
| Entries of the claim list | 65,535 | Word count (3.6) |
| Timer count | 0 to 255 | One byte in the data register (1.9) |
| Value in a marked source's marker column | 127 | Bit 7 marks the end (3.2) |
| Transformed `setR7` key | 63 | Bits 7 and 6 set the port directions (6, rule 2(f)) |
| Rows of a pitch source | 64 | The workspace of the player has a handler for each row (3.7). |
| Levels of a source on `pitchBuzzer` in the file | 8 | Bits 6 to 4 of a row (3.7) |
| Detunes of a pitch source in the file | 256 | The detune column is one byte (1.14). |
| Bytes of the pitch block | 65,535 | Its offsets are words (3.7). |
| Bytes from a list to one of its detunes | 32,767 | The player adds this word with its sign (3.7). |
| Source value | 255 | One byte per column (3.1.3) |

**Can several targets share a source?** Yes, if the marker is in the same
column for all of them (rule 2(d)). A source of one column can be shared
by all registers except R7: a source on `setR7` also sets the direction
of the ports, and cannot be used for another register (rule 2(f)). A
remap can come where more than one target is possible. It then has to
select the same transformation for the last register of each. If no
deferred start can be pending, it can also leave the part of each as it
was. A source on a pitch target is in the file separately, so it can also
be used for every other target of one column.

**Which pitch sources can be used?** Those that repeat from row 0. For a
tone, two levels must be in the same order in all detunes that rows select
for the source on that timer, each through its level part. If a song needs
two orders, start the source on another timer, or use a second source for
the detunes with the other order.

**Which sync targets can be used?** `syncToneA` to `syncToneC`, 25 to 27.
Their starts cannot be deferred, and play the whole table with the
identity, and later changes leave the cut as it is (rule 2(k)). If a
deferred start follows a sync on the same timer, a new cut is an error
until the next immediate start, stop or restore of that timer.
`syncVoiceA` to `syncVoiceC`, 28 to 30, are reserved (2.1, 8). The tune
`sync.json` of the YMXS kit cannot be converted, for example, because it
maps `syncToneC`. The [case in the YMXR kit](conformance/README.md) uses the
identity instead, with a prescaler of 10 on Timers A and C.

**What can go wrong in a loop?** A row of the file has one value for the
first pass and for the loop. If the two passes need different values, the
tune can be an error ([SPEC.md 6.5](SPEC.md#65-errors-of-a-writer)):

- A start leaves out its target, prescaler, count or mapping, and the
  timer keeps another value in the loop.
- A change needs the kept prescaler or count, and the timer keeps another
  one in the loop.
- A change of the mapping needs unequal numbers for the targets of the two
  passes (rule 2(g)).
- A change writes the control column, and the timer runs in only one of
  the passes. That write starts an idle timer (rule 4(e)).
- The length of a sync is different in the loop (1.12.2).
- A row sets only some of the note, the detune and the level part of a
  pitch source, and the timer keeps another value of the rest in the loop.
- A start on `pitchBuzzer` leaves out the shape part, and the timer keeps
  another one in the loop.
- A pitch source runs in only one of the passes, in a row that changes its
  note, its detune, its cut or one of the two parts, sets a register of
  its target, or syncs its voice.

To prevent the first two, begin the loop of a timer with an immediate
start that sets all four values. For a pitch source, also set the note and
the detune there, and the level part and the shape part if the tune has
them.

## The tools

| Tool | Output |
|---|---|
| `ymxs-to-ymxr` | A tune file, or a multi for several tunes, which `ymxr-sndh` reads |
| `ymxs-to-sndh` | An SNDH file with one player for all tunes |
| `ymxs-to-prg` | The same as a program for TOS |

Each tune is a subtune. The rings are chosen for the whole set, and can
differ from tune to tune (tools.md 4.7).
Reports go to standard error. The title comes from the export, and so does
the composer: it is the author, or the composer of the export where the
author is empty. `-tTitle` and `-cName` replace them. The README has the
commands for [a program](../README.md#getting-started) and
[an SNDH file](../README.md#music-in-a-game-or-demo). In a built checkout,
put `bin/` before them.

To play an export in Hatari, save `hydrophobic.ymxs` in the root of the
repository and run the first command there. With the name of a WAV file
the script also records it ([tools.md 16.2](tools.md#16-the-scripts)).

```bash
ym/play-ymxs.sh hydrophobic.ymxs
ym/play-ymxs.sh -v3000 hydrophobic.ymxs run.wav
```

## Building

The Java build needs DTX and `org.ymx:ymxs` in the [versions that it
depends on](tools.md#19-the-two-trees). Run `mvn install -DskipTests` in a
checkout of each.
