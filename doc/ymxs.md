# Conversion through YMXS

`ymxs-to-ymxr` converts a YMXS tune, such as an export of
[RhYMe](https://rhyme.st/), to a `.ymxr` file. This guide explains what
each part of a tune becomes, and which tunes cannot be converted. To hear
an export, see [Getting started](../README.md#getting-started). To see the
result in numbers, [trace the first seven rows](tools.md#14-the-pipe).

Clause numbers without a document are those of [SPEC.md](SPEC.md).

## Following one effect

In the opening of Steen's [*Hydrophobic Sealant*][song], Timer A changes
the volume of voice A. The [converter](../go/schema/schema.go) makes this
effect 0, which has columns 14 to 17: target, source, control and count.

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
[pitch target](#pitch-targets) needs version 17.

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
| Start on a pitch target | Also set the note and the detune, with a coarse bit of 1 (1.14). |
| Change of the note or the detune of a pitch source that runs | Set both if one of the two is another one than before (1.14). |
| The same on an idle timer or under another effect | Leave both unset until the next start on a pitch target. |
| Change outside the tune's timers | Leave every column unset (rule 2(a)). |
| Cuts | Number distinct cuts from 1 in first-use order (3.5). |
| Transformations | Number selected transformations from 1 in tune list order (3.4). |
| Scales and detunes | The pitch block has the part that the tune uses (3.7). |
| Stored source | One column per target register. Mark the last row with bit 7 or count rows and set index bit 31 (3.1.6, 3.2). |
| Source on a pitch target | One column with the levels, which have new numbers, and with the shape for `pitchBuzzer` (3.7) |
| Single column always mapped, key at least 128 | Count rows and set index bit 31 (3.1.6). |
| Transformed `setR7` | Store k + 192 for key k to set both port directions (rule 2(f)). |
| Timers A, D, B, C | Effects 0, 1, 2, 3 respectively (2.3). |
| Stored source numbers | Number from 1 by first start, then timer A to D on ties. Skip unused sources and retain distinct duplicates (3.1.5). |
| Copy from frame (YMXS source 0) | Reserve the last number S with index entry 0. A YMXR source byte of `$80` stops the effect (3.1.7). |
| Claims and restores | [Claim list](claims.md#41-the-claim-list) |

## Kept values

A timer keeps its target, prescaler, count, mapping, note and detune
(YMXS, SPEC.md 1.7). A start can leave these out, and the converter first
computes their values after each row. It then compares them with what the
player has. A start without a cut plays the whole table.

- On a running timer, a change of only the count sets only the count
  column. A reset and a count of 0 need the control column too.
- On an idle timer, a new prescaler or count is written at the next start,
  and a new mapping or cut in the row of the change (rules 2(g) and 2(i)).
  A timer is also idle after a source that plays once has ended.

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
`placeReset`, and so does one the other way round. The first start of a
timer begins at row 0 in both cases.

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

**Which numbers do the levels have?** For a tone the converter numbers them
again in the order of their entries in the scale, the lowest first. The
player writes the two halves of a period in an order that depends on which
of two levels has the higher pitch, and one order must fit all detunes of
the source. Two levels with the same entry in each of these detunes become
one. For `pitchBuzzer` the levels are in the order of their numbers in the
tune. A level that no row of the source has is left out.

**Which detunes does the file have?** Those that a row selects while a
pitch source runs. Each source has a list of them, in the order of their
first use, and the row has the number of a detune in that list. Detunes
with the same entries are one, and sources with the same list share it.

**When is a source in the file twice?** If a timer starts it on two pitch
targets, or on a pitch target and another one. Two timers share it on pitch
targets if one order of the levels fits the detunes of both.

A source of one row has that row twice, and a source with one level has a
second level that no row uses. The player needs two of each (3.7).

**When does the frame write the period?** In these rows. If such a row sets
the note and the detune, its coarse bit is 1 (1.14).

- A row that starts a pitch source or resets its place.
- A row that changes the note or the detune, if the high byte of the period
  of a level changes, in the first pass or in the loop.
- Each row that changes the note or the detune of a source with one level,
  or of one with fewer levels in the file than in the tune.

After every other change the new period comes with a tick: the next one
whose row has another level than the row before it (YMXS, SPEC.md 3.10.6).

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

**What if a second timer writes the same period?** That is an error if its
source is known to run at the same time: one that repeats, copy from
frame, or one that starts while the pitch source runs. A source that plays
once can end before the pitch source starts, and a deferred start can come
after it. For both there is only the warning of YMXS rule 2. A second timer
can write R13 beside `pitchBuzzer`.

**What about the mapping and the cut?** A pitch target does not use the
mapping, and plays its whole source. The timer keeps both for the next
start on another target, which then sets the columns.

<a id="what-is-an-error"></a>

## Conversion errors

Some valid YMXS tunes cannot be encoded. The converter then exits with 1
and one of [these messages](SPEC.md#65-errors-of-a-writer).

| Data | Limit | Reason |
|---|---|---|
| Frame rate | 1 to 65,535 | Word at offset 6 (3.3) |
| Sources used | 127 | Numbers 1 to 127 include copy from frame if used (3.1.5). |
| Selected transformations used by starts or remaps | 127 | Mapping numbers 1 to 127 (1.10) |
| Distinct cuts requiring a number | 127 | Cut numbers 1 to 127 (1.11) |
| Rows in a numbered cut | 65,535 | Word count (section 8) |
| Rows in a counted source | 65,535 | Word count (section 8) |
| Rows in a source with two or three columns | 65,534 | Column stride align(R) must fit a word (3.1.3, section 8) |
| Entries of the claim list | 65,535 | Word count (3.6) |
| Timer count | 0 to 255 | One byte in the data register (1.9) |
| Value in a marked source's marker column | 127 | Bit 7 marks the end (3.2) |
| Transformed `setR7` key | 63 | Bits 7 and 6 set the port directions (6, rule 2(f)) |
| Rows of a pitch source | 64 | The workspace of the player has a handler for each row (3.7). |
| Levels of a source on `pitchBuzzer` | 8 | Bits 6 to 4 of a row (3.7) |
| Detunes of a pitch source | 256 | The detune column is one byte (1.14). |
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

**Which pitch sources can be used?** Those that repeat from row 0, play the
whole source and start immediately. While one runs, a deferred start on its
timer is an error too. For a tone, two levels must be in the same order in
all detunes that rows select for the source on that timer. If a song needs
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
- A row sets only one of the note and the detune of a pitch source, and
  the timer keeps another value of the second one in the loop.
- A pitch source runs in only one of the passes, in a row that changes its
  note or its detune, sets a register of its target, or syncs its voice.

To prevent the first two, begin the loop of a timer with an immediate
start that sets all four values. For a pitch source, also set the note and
the detune there.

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
