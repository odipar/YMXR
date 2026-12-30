# The YMXR format

YMXR is a file format for music on the Atari ST. A tune file has a YMXS
tune, encoded in DTX tables. A player reads one row of the main table in
each frame, and writes it to the YM2149, the sound chip. Between frames,
timers of the MC68901 (MFP) play the effects.

| Task | Sections |
|---|---|
| Decode a file | [Layout](#33-the-tune-file), [columns](#1-the-columns), [maps](#2-the-maps) |
| Play a tune | [Frame](#4-the-frame), [tick](#5-the-tick) |
| Encode and check a tune | [Writer rules](#6-the-rules-a-writer-satisfies) |
| Compare reader output | [Frame record](#7-what-a-reader-reports) |

What a tune is, which values a register can have, and how a tune plays,
is defined by
[YMXS](https://github.com/odipar/YMXS/blob/main/doc/SPEC.md). This
document defines how that is written in a file. The version and the flags
of the file determine which columns a row has (3.3.5). Every column is
one byte (R1.1).

**Conventions.** A reference is the number of a clause, a step such as
4.3 step 2, or a rule of section 6, such as rule 1 or rule 1(a). A
reference to another specification begins with its project: YMXS,
SPEC.md 3.4, or DTX, SPEC.md 1. `Note:` marks text that explains and
does not define. The version of DTX is 0.19.9, with its [table
format][dtx] and [calling convention][abi].

[dtx]: https://github.com/odipar/DTX/blob/v0.19.9/doc/SPEC.md
[abi]: https://github.com/odipar/DTX/blob/v0.19.9/doc/abi.md

- Ranges include both ends. `$` prefixes hexadecimal numbers.
- Bit 7 of a byte is the most significant. A word is two bytes and a
  long four, with the most significant byte first.
- An offset is a number of bytes from the start of the file. *On a long*
  means at a multiple of 4.
- Whether a column is *set* or *unset* in a row is defined in 1.1.
- In a message, `Rn` is a register. Another capital letter is a value,
  which is explained with the message. X in `Timer X` is A to D, and V in
  `voice V` is A to C. A number is decimal.

**Roles.**

| Role | Operation |
|---|---|
| Writer | Encode a valid YMXS structure (YMXS, SPEC.md 1.11) under section 6. |
| Check | Report the lines of 6.4 for a file alone or with its recording. |
| Reader | Read a tune file (3.3) and record each frame's register writes and effect columns (4, 7.3, R2.4). |
| Player | Apply frames and ticks to the chips (4, 5). |
| Host | Call the player at the frame rate (3.3). Retain timers outside the tune and registers outside R0 to R13. |

See [bound tunes](BINARIES.md#1-the-bound-tune) for the player input
and [player calls](tools.md#15-the-player) for the host interface.

**Terms.** A *frame* is one call of the player (4.2), and a *tick* one
interrupt of a timer (5.1). A *row* is one entry of a table. There are
four effects. Each *effect i* has a group of columns (1.8) and a timer
(2.3). It can also have a *mapping column* (1.10), a *cut column* (1.11)
and three *pitch columns* (1.14). A row does something to an effect by
the columns that it sets:

| Operation | Columns set by the row |
|---|---|
| *Start* | Source 1 to 127 (1.8.3) |
| *Stop* | Source 0 (1.8.3) |
| *Remap* | Mapping set, source unset (1.10.2) |
| *Recut* | Cut set, source unset (1.11.2) |
| *Note change* | Note set, source unset (1.14.2) |

The *kept* target, select and count of an effect are the last ones that
a row set (R4.6). For the *kept mapping* see 1.10.3, for the *kept cut*
and the *running cut* 1.11.3, and for the *kept note* and the *kept
detune* 1.14.2. The *place* of a timer is the row of the source that its
next tick reads (YMXS, SPEC.md 3.4.2).

A *pitch source* is a source that runs on a *pitch target* (2.1.6). Its
rows have levels in place of the values of registers.

A writer can also make a tune from a *recording*, such as a YM file.
That is a list of frames, each with R0 to R12, optionally R13, and
optionally a flag for effect 0 and one for effect 1 (6.4).

| Terms | Definition |
|---|---|
| *Transformation*, *entry*, *key*, *last key*, *identity*, *mapping* | YMXS, SPEC.md 3.6 |
| *Cut*, *whole table* | YMXS, SPEC.md 3.7.1 |
| *Copy from frame*, *frame value* | YMXS, SPEC.md 3.8, encoded in 3.1.7 |
| *Level*, *scale*, *note*, *detune* | YMXS, SPEC.md 3.10, encoded in 2.1.6, 3.7 and 1.14 |
| *Coarse bit* | 1.14.3 |
| *Stopping*, *claiming*, *releasing*, *keeping* and *restoring* a timer | 2.3 |
| *Source index*, *index entry* | 3.1 |
| *Marker* | 3.2 |
| *Cut index* | 3.5 |
| *Claim list*, *explicit* and *implicit* timers | 3.6 |
| *Pitch block*, *pair* | 3.7 |
| Row that *runs* an effect | 4.1.1 |
| *Unset row* | 6.3 |

---

## 1. The columns

A row has these groups of columns, in this order. Which groups are
present depends on the version and the flags of the file (3.3.5). i is
the effect, 0 to 3.

| Group | Columns | Effect i | First version |
|---|---|---|---|
| Registers | 0 to 13 | - | 7 |
| Effects | 14 to 29 | 14 + 4i to 17 + 4i | 7 |
| Mapping | 30 to 33 | 30 + i | 10 |
| Cut without mapping | 30 to 33 | 30 + i | 11 |
| Cut with mapping | 34 to 37 | 34 + i | 11 |
| Pitch | Next twelve, three per effect (1.14) | B + i, B + 4 + i and B + 8 + i | 17 |
| Sync length | Next three, one per voice (1.12.2) | - | 15 |
| Bar | Last (1.13) | - | 16 |

| Layout | Bytes per row |
|---|---:|
| Full version 15 | 41 |
| Full version 16 with bar (1.13) | 42 |
| Full versions 17 and 18 | 53 |
| Full versions 17 and 18 with bar | 54 |

A table has at most 128 columns (R3.4).

A writer writes 0 to unassigned bits. This version does not define what a
player does with a 1 there (section 8).

| column | what it reaches |
|---|---|
| 0 | R0, voice A tone period, fine |
| 1 | R1, voice A tone period, coarse |
| 2 | R2, voice B tone period, fine |
| 3 | R3, voice B tone period, coarse |
| 4 | R4, voice C tone period, fine |
| 5 | R5, voice C tone period, coarse |
| 6 | R6, noise period |
| 7 | R7, mixing |
| 8 | R8, voice A volume |
| 9 | R9, voice B volume |
| 10 | R10, voice C volume |
| 11 | R11, envelope period, fine |
| 12 | R12, envelope period, coarse |
| 13 | R13, envelope shape |
| 14 | effect 0 target |
| 15 | effect 0 source |
| 16 | effect 0 timer control, Timer A's control register |
| 17 | effect 0 timer count, Timer A's data register |
| 18 to 21 | effect 1, the four above in the same order, on Timer D |
| 22 to 25 | effect 2, the same, on Timer B |
| 26 to 29 | effect 3, the same, on Timer C |
| 30 | effect 0 mapping, if present (1.10) |
| 31 | effect 1 mapping |
| 32 | effect 2 mapping |
| 33 | effect 3 mapping |
| 34 to 37 | effect 0 to 3 cut, at 30 to 33 without mappings (1.11) |
| 38 to 41 | effect 0 to 3 detune, if present, at B + i (1.14) |
| 42 to 45 | effect 0 to 3 note, high bits and flags, at B + 4 + i |
| 46 to 49 | effect 0 to 3 note, low bits, at B + 8 + i |
| 50 | voice A sync length, if present, at K (1.12.2) |
| 51 | voice B sync length, at K + 1 |
| 52 | voice C sync length, at K + 2 |
| C - 1 | bar, if present (1.13) |

### 1.1 The set bit

**1.1.1** Bit 7 of a column is its *set bit*. If it is 1 the column is
set, and the player uses bits 6 to 0, even if they are the same as
before (R3.6). If it is 0 the column is unset, and only the flags of
1.1.4 are read. The exceptions are the columns of 1.1.2, 1.12.2 and
1.13, and the detune and the low bits of the note, which have one set
bit with the high bits (1.14.1). A writer must write the flags of 1.1.2
and 1.12, also in an unset column, and 0 to unassigned bits. All other
bits of an unset column can have any value.

**1.1.2** Nine columns need all eight bits, and so do not have a set
bit. In these a 0 means unset. If the value 0 itself is needed, a bit in
a related column, the companion, marks it (R3.7).

| Column | Companion column | Zero bit | Read bit |
|---|---|---|---|
| 0, 2, 4 | 1, 3, 5 respectively | 6 | Every row |
| 11 | 13 | 6 | Every row |
| 12 | 13 | 5 | Every row |
| 17, 21, 25, 29 | 16, 20, 24, 28 respectively | 4 | Only when control is set |

**1.1.3** The player writes such a column if it is not 0, or if it is 0
and the companion bit is 1 (4.3, 4.4).

**1.1.4** Some flags are read in every row, also if their column is
unset. These are bit 6 of a coarse column and bits 6 and 5 of column 13,
which mark a zero. If sync is enabled, bit 5 of a coarse column is one
too, and in version 14 also bit 4 (1.12).

### 1.2 Tone period

**1.2.1** The tone period of a voice is two columns, fine and coarse: 0
and 1 for voice A, 2 and 3 for B, 4 and 5 for C. The fine column is bits
7 to 0 of the period, for R0, R2 or R4.

**1.2.2** The coarse column has the other four bits of the period, and
flags.

| Bits | Meaning |
|---|---|
| 7 | Set |
| 6 | Explicit fine zero (1.1.2) |
| 5 | Sync this voice if enabled (1.12.1), otherwise 0 |
| 4 | Length 2 in version 14 (1.12.2), otherwise unassigned, 0 |
| 3 to 0 | Period bits 11 to 8 for R1, R3 or R5 |

**1.2.3** A row can set one of the two or both (YMXS, SPEC.md 2.2). The
flags are read in every row (1.1.4).

### 1.3 Volume

**1.3.1** Columns 8, 9 and 10 are R8, R9 and R10 (YMXS, SPEC.md 2.3).
Bit 7 is the set bit, bits 6 and 5 are 0, and bits 4 to 0 are the
volume.

**1.3.2** While an effect plays on a volume register, the rows leave its
column unset. A row that stops the effect can set it (rule 1). Copy from
frame is different: a row sets the volume to change the frame value, and
only the ticks write the register (4.4).

### 1.4 Mixing

**1.4.1** In column 7, bit 7 is the set bit, bit 6 is 0, and bits 5 to 0
are those of R7 (YMXS, SPEC.md 2.4).

**1.4.2** Bits 7 and 6 of R7 are the direction of the two ports, and on
the ST both must be 1. In a frame the player sets them itself (4.4 step
5). A tick writes the byte of the source, so every row of a source for
`setR7` must have them (rule 2(f), 2.1.5, 5.1). A reader reports only
bits 5 to 0 (7.3, YMXS, SPEC.md 2.4, 8.7).

### 1.5 Noise period

**1.5.1** In column 6, bit 7 is the set bit, bits 6 and 5 are 0, and
bits 4 to 0 are R6.

### 1.6 Envelope shape

**1.6.1** In column 13, bit 7 is the set bit. Bits 6 and 5 mark a zero
in the envelope period (1.7), bit 4 is 0, and bits 3 to 0 are the shape
for R13.

**1.6.2** Bits 6 and 5 are read in every row (1.1.4). R13 is written in
every row that sets it, also while an effect plays on it (rule 1). Each
write starts the envelope again, even with the same shape (YMXS, SPEC.md
2.5). A row that also starts the timer of such an effect writes R11, R12
and R13 with that start, before its other registers (4.3 step 8). With
copy from frame the row changes only the frame value, and the ticks
write it and start the envelope (4.4).

### 1.7 Envelope period

**1.7.1** Column 11 is bits 7 to 0 of the envelope period, for R11, and
column 12 bits 15 to 8, for R12. A row can set one or both. If the value
of column 11 is 0, bit 6 of column 13 marks it, and for column 12 bit 5
does (1.1.2, 1.1.3).

### 1.8 Effect

**1.8.1** The columns of effect i are the target, the source, the
control and the count, and then the mapping, the cut and the three pitch
columns, if the file has them (1.9 to 1.11, 1.14). Its timer is in 2.3.

**1.8.2** In the target column, bit 7 is the set bit, and bits 6 to 0
are the new kept target, 0 to 127 (2.1). At first the kept target is 0.
An effect that already runs keeps its target until the next start (4.3
step 3).

**1.8.3** In the source column, bit 7 is the set bit, and bits 6 to 0
are the source:

- **1 to 127.** The row starts the source with this number in the source
  index (3.1, 4.3 step 3), or saves a pending start (4.8). The target,
  the mapping and the cut are the kept ones, with the changes of this
  row (1.10.2, 1.11.2). From then on the ticks write the registers of
  the target (5.1).
- **0 (`$80`).** The row stops the effect. The place, the kept mapping
  and the kept cut stay as they are.

**1.8.4** At which row does a source begin? If the control is set with
bit 5, at the first row F of the cut, which is 0 for cut 0. Otherwise it
goes on from the place where the timer is, modulo the length R of the
new source. If that row is outside the cut it begins at F (1.11, YMXS,
SPEC.md 3.4.3). Before the first start the place is 0 (4.1 step 4). At
the switch of a deferred start it is L + 1 (4.8).

The control and the count of the row apply as well, if they are set
(1.9). If a timer runs and the row sets only the source, the rate stays
the same.

**1.8.5** A stopped timer starts when a select other than 0 is written,
also if bit 6 of the control is 0 (1.9.4, rule 3).

**1.8.6** A row that selects the source that already plays starts it
again (1.8.4). Two effects can play the same source, each with a
separate place (YMXS, SPEC.md 3.2.3).

### 1.9 Effect rate

**1.9.1** The count column is the byte for the data register of the
timer, 0 to 255. A 0 means unset, unless the control is set and its bit
4 is 1. Then the byte 0 is written, for a count of 256 (1.1.2, YMXS,
SPEC.md 3.3.3).

**1.9.2** The control column has these bits. Bits 6 to 0 are read only
if the column is set (1.1.1).

| Bit | Meaning |
|---|---|
| 7 | Set |
| 6 | `timerReset`. Stop, write count, then select (4.3). |
| 5 | `placeReset`. Use the cut's first row, 0 for cut 0 (1.11). |
| 4 | Count byte 0 sets the count (1.9.1). |
| 3 | `deferred`. On a running timer switch at the last tick of the running cut (4.8). |
| 2 to 0 | Select 1 to 7 for divisors 4, 10, 16, 50, 64, 100, 200 respectively. Reserve 0 (8). |

See YMXS, SPEC.md 3.3.2, 3.4.1, 3.4.3 and 3.5.

**1.9.3** A control that is set always has all of these values: the
select, the two resets, and bits 4 and 3. If it is unset the timer goes
on. The row can then still change the count, to 1 to 255 (rule 4).

**1.9.4** The select is written to the control register of the timer
(2.3).

- For Timers A and B, write the select in bits 2 to 0, and 0 in bits 7
  to 3.
- Timers C and D share a register, with C in the high nibble and D in
  the low one. At level 7, read it, replace the nibble of the timer by
  the select, with a 0 before its three bits, and write it back. The
  other nibble stays as it is.

If the timer is running, read its data register directly before this
write. Some emulators load the last count that was read when the control
of a running timer changes, and with this read that is the current one.

If the row also writes the count of a running timer (4.3 step 4), a tick
of this timer must not come between the two writes (4.2.1). At the end
of a period the timer loads its count. If that is between the two, the
next period is the new count at the old prescaler. If this period is
shorter than a tick, the next tick follows at once, and the frame does
not get to the write of the select.

A select of 0 would stop the timer, but a file does not use it: a stop
is source 0 (1.8.3). For the order of the writes see 4.3, and for what a
timer does with them YMXS, SPEC.md 3.3.5 and 3.4.1.

### 1.10 Mapping

**1.10.1** A mapping replaces the values of a source by those of a
table, a transformation. If bit 5 of the effects byte is set, effect i
has a mapping column, 30 + i (3.3). Bit 7 is the set bit. Bits 6 to 0
are a transformation of the file, 1 to T (3.4), or 0 for the identity,
which leaves the values as they are. So `$80` selects the identity, and
`$00` is unset. Without the columns every effect has the identity.

Only the last value of a row can be transformed, in the order of the
source columns (2.1). The values before it are written as they are. A
YMXS tune with a transformation on an earlier value, at a start or a
remap on any timer of the tune, cannot be converted, and is an error
(6.5).

A pitch source has the identity. A row that sets the mapping while one
runs, or that starts one, changes only the kept mapping (1.10.3). In a
YMXS tune a mapping can change the levels and the shapes of a pitch
source (YMXS, SPEC.md 3.10.4). In this file that is in the detunes and
in the rows of its source (6.2).

**1.10.2** What a mapping column does depends on the source column of
the same row. The same table is for the cut column (1.11.2). Each effect
has a kept mapping and a kept cut, both 0 at first.

| Source | Mapping or cut set | Mapping or cut unset |
|---|---|---|
| 1 to 127 | Replace kept value and start with it | Start with kept value |
| Unset | Replace kept value. If running, remap or recut. | Preserve value |
| Stop (0) | Ignore. Writers must leave unset (rule 3(c)). | Preserve value |

If a row leaves the source unset, the recut comes first, then the remap,
and then the count and the select (4.3). A remap does not change the
source, the target, the place or the rate. If the timer was stopped
before the row, only the kept value changes.

**1.10.3** A stop and a wrap leave the *kept mapping* as it is. A
deferred start saves a copy of it, with the change of its row. Until the
switch, the ticks go on with the running mapping. A remap in that time
changes the kept and the running mapping, but not the saved copy. At the
switch, the saved copy becomes the mapping of the ticks, and the kept
mapping does not change. A later start with an unset mapping uses the
kept one (4.8).

### 1.11 Cuts

**1.11.1** A cut is a part of a source, from row F to row L, both
included (YMXS, SPEC.md 3.7.1). Cut 0 is the whole table, 0 to R - 1.
Cuts 1 to U are in the file (3.5). They are not tied to a source: each
source that uses cut n plays the same rows F to L.

If bit 6 of the effects byte is set, effect i has a cut column. It is
30 + i in a file without mappings, and 34 + i in one with mappings
(3.3.5). Bit 7 is the set bit, and bits 6 to 0 are the cut. So `$80`
selects the whole table, and `$00` is unset. Without the columns every
effect has cut 0.

From version 18 on a pitch source uses its cut as every other source
does. A row that changes the rows of its running cut also sets its note
(1.14.3). In version 17 the running cut of a pitch source is cut 0. A row
that sets the cut while one runs, or that starts one, then changes only
the kept cut (1.11.3).

**1.11.2** What a cut column does is in the table of 1.10.2. A recut
does not change the source, the target, the mapping or the rate. If the
timer runs, its ticks use the new cut, and the place moves to F only if
it is outside that cut (4.3.2). If the timer was stopped before the row,
only the kept cut changes.

**1.11.3** An effect has a *kept cut*, the last one that a row set, and
a *running cut*, the one that its ticks use. Both are 0 at first, and a
stop and a wrap leave them as they are. At an immediate start the kept
cut becomes the running one (4.3 step 3).

A deferred start saves a copy of the kept cut, with the change of its
row. A recut before the switch changes the kept and the running cut. The
switch then comes at the last row of that new running cut. There the
saved copy becomes the running cut, and the kept cut does not change
(4.8).

**1.11.4** Under a cut the ticks go from row to row, up to L. A source
that plays once ends there (5.1). One that repeats goes to its *loop
row*, which is RR if that is in the cut, and otherwise F. Under cut 0, L
is R - 1, and RR is always in the cut (3.1.4).

### 1.12 Sync

**1.12.1** A sync starts the square wave of a voice again at a known
point. Versions 13 to 15 have syncs, and versions 16 to 18 if bit 15 of
the word at 10 is set (3.3). Then bit 5 of a coarse column, 1, 3 or 5,
is a sync of voice A, B or C. It is read in every row, also if the two
period columns are unset (1.1.4). A writer sets it for the voices in
`syncs` (YMXS, SPEC.md 1.1, 3.9). It sets a period column only if the
row writes that register.

**1.12.2** The *sync length* of a voice is 1 to 16. It is 1 at first,
and a wrap leaves it as it is. In YMXS a row has only the changes of a
length, but in a file every row has the current length. A writer
therefore applies the changes row by row, also in rows without a sync
(YMXS, SPEC.md 1.6, 3.9). If the length of a row differs between the
first pass and the loop, and that is not an error (6.5), the column has
the length of the first pass.

| Version | Length |
|---|---|
| 13 | 1 |
| 14 | 1 plus bit 4 of the voice's coarse column (1.1.4) |
| 15 | 1 plus bits 3 to 0 of the voice's *sync length column* |
| 16 and 17 | As in 15 if bits 15 and 14 of the word at 10 are set, otherwise 1 |

The length columns are K, K + 1 and K + 2, for voices A, B and C. K is
30, plus 4 for the mappings, 4 for the cuts and 12 for the pitch
columns, if the file has them (3.3.5). The value is the length minus 1,
0 to 15. Bits 7 to 4 are unassigned, so these columns do not have a set
bit.

**1.12.3** A *sync* of length n is five writes to the fine and the
coarse register of the voice: R0 and R1 for A, R2 and R3 for B, R4 and
R5 for C. All five are always made.

| Write | Time | Register | Value |
|---|---|---|---|
| 1 | Start of sync | Fine | 2 |
| 2 | Less than one step after write 1 | Coarse | 0 |
| 3 | Exactly 2n steps after write 1 | Coarse | 15 |
| 4 | Less than one step after write 3 | Fine | New fine value |
| 5 | Less than one step after write 4 | Coarse | New coarse value |

A *step* is one step of a tone generator. It is 8 cycles of the 2 MHz
clock, or 32 cycles of a 68000 at 8 MHz (YMXS, SPEC.md 3.9).

In a frame, the voices with a sync have it one after another, with the
lengths of the row (4.4.1). An effect with target 25 to 27 (2.1) also
makes a sync when its timer starts, with the length of the row (4.3 step
7), and at each tick, with the length of 5.1.

Note: on an ST the wave flips exactly n times between writes 1 and 3,
from any count and any point of the wave (YMXS, SPEC.md 3.9.2).

Write 3 makes the period 3,842, and write 4 makes it 3,840 plus the new
fine value. The count is still far below both, so the wave does not flip
before write 5. The next flip comes with the new period. For the level
at that point see YMXS, SPEC.md 3.9.

Note: on an STE the two chips have separate clocks, and a step is
32.0425 cycles of the CPU. If write 2 comes within 30 cycles of write 1,
there are n flips too, with one exception. From a count of 0, in 0.265n%
of the cases, there are n - 1.

### 1.13 The bar

**1.13.1** A file of version 16 or 17 can have a *bar column*, with the
estimated time that the ticks of a frame need. A host can show it on the
screen (BINARIES.md 4.12). It is not needed for playback, and is not in
the record (7.1). Bit 13 of the word at 10 marks it. It is the last
column, C - 1, and uses all eight bits.

**1.13.2** Rows 0 to 3 are a group, and so on. The last group can have 1
to 4 rows. All rows of a group have the same byte V. M is the cost of
the ticks in the most expensive frame of the group, in cycles of a 68000
at 8,021,247 Hz. V is 0 for a group without ticks, and otherwise
`min(255, 1 + floor(M / 1024))`. So for V from 1 to 254, (V - 1) × 1,024
≤ M < V × 1,024. A bar of 2V screen lines, of 512 cycles each, shows it.

**1.13.3** To find M, a writer plays the tune for 3,000 frames, or for
the first pass and one loop if that is longer (4.5). A frame at 50 Hz is
the time between two VBLs on a PAL display, 49,100 + 15,729 / 65,536 MFP
cycles. At another rate it is 2,457,600 divided by the rate. The cost of
a tick is the entry, the handler for the target and the source with
PC-relative reads (BINARIES.md 5.5), and the return. The figures are in
[performance.md](performance.md#the-cycles-of-a-tick-on-the-st): the
column `highest effect` for the timer with the highest priority, the
first of A, B, C and D that the tune uses, and `other effects` for the
other timers. A longer sync and a transformation add the cycles of the
second table there. If any row selects a source or a cut that is not in
the file, or a reserved target (2.1), the whole column is 0.

### 1.14 Note and detune

**1.14.1** A row of a pitch source has a level, whose period is entry
note + detune[level] of a scale (YMXS, SPEC.md 3.10). The rows of the
tune set the note and the detune. For these a file has twelve *pitch
columns* from version 17 on, three for each effect. B is the first of
the twelve: 30, plus 4 for the mappings and 4 for the cuts, if the file
has them (3.3.5).

| Column | Bits | Meaning |
|---|---|---|
| B + i | 7 to 0 | Number of the detune, from 0, in the list of the source (3.7.4) |
| B + 4 + i | 7 | Set, for the three columns together |
| B + 4 + i | 6 | Coarse bit (1.14.3) |
| B + 4 + i | 5 to 0 | Note, bits 13 to 8 |
| B + 8 + i | 7 to 0 | Note, bits 7 to 0 |

A row *sets the note* if bit 7 of column B + 4 + i is 1. If it is 0, a
writer writes 0 to all three columns.

**1.14.2** A row that sets the note also sets the detune. Both are then
the *kept* ones of the effect. They are 0 at first, and a stop, a start
on another target and a wrap leave them as they are.

| Row that sets the note | Note and detune |
|---|---|
| Starts a pitch source | The source begins at the new ones (rule 7(c)) |
| Leaves the source unset, while a pitch source runs | A note change. The source goes on at the new ones, from this frame on (4.3.3). |
| Any other | Only the kept ones change |

If the start of the first row of the table is deferred, the source that
runs goes on at its note and detune until the switch (4.8).

**1.14.3** With the *coarse bit* at 1 the frame writes a period, and the
high byte of any period of the source can change. With the bit at 0 only
the low bytes change, and the frame needs fewer cycles (4.3.3). In a row
that sets the note the bit is 1 in these cases, and 0 or 1 in all
others:

- The row starts a pitch source, or resets its place.
- The row changes the rows of its running cut.
- The high byte of the period changes, for a level that the source has
  in a row.
- The note or the detune changes, and all rows of its running cut have
  the same level.

These changes are from the note and the detune that the effect has
before the row. For the repeat row that is after row RR - 1 in the first
pass, and after row R - 1 in the loop.

---

## 2. The maps

These are the numbers for targets, sources and timers. Those of the
targets and the timers are the same in every tune. The sources are
numbered in each file (3.1.5).

### 2.1 The targets

A target is the procedure that a tick runs. The first column has the
numbers for voices A, B and C in that order, where there are three.
Columns of a source are counted from 0. Only the last value can be
transformed, also where it is written before the marker.

| target | procedure | columns | the marker's column | the column of the last value |
|---|---|---|---|---|
| 0 to 13 | `setR0` to `setR13` (`setRn` writes Rn, YMXS, SPEC.md 3.1.2) | 1 | 0 | 0 |
| 14, 15, 16 | `setToneA`, `setToneB`, `setToneC` → R0 R1, R2 R3, R4 R5 | 2 | 1 | 1 (coarse nibble) |
| 17, 18, 19 | `setVoiceA`, `setVoiceB`, `setVoiceC` → R0 R1 R8, R2 R3 R9, R4 R5 R10 | 3 | 1 (coarse) | 2 (volume) |
| 20 | `setEnvelope` → R11 R12 | 2 | 1 | 1 (high byte) |
| 21 | `setBuzzer` → R11 R12 R13 | 3 | 2 | 2 (shape) |
| 22, 23, 24 | `setNoiseA`, `setNoiseB`, `setNoiseC` → R6 R8, R6 R9, R6 R10 | 2 | 0 (noise) | 1 (volume) |
| 25, 26, 27 | `syncToneA`, `syncToneB`, `syncToneC` → R0 R1, R2 R3, R4 R5 (sync writes 4 and 5, 1.12.3, 5.1) | 2 | 1 | 1 (coarse) |
| 28, 29, 30 | Reserved (section 8) |  |  |  |
| 31, 32, 33 | `pitchToneA`, `pitchToneB`, `pitchToneC` → R0 R1, R2 R3, R4 R5 (2.1.6) | 1 | 0 | - |
| 34 | `pitchBuzzer` → R11 R12 R13 (2.1.6) | 1 | 0 | - |
| 35 to 127 | Reserved (section 8) |  |  |  |

**2.1.1** A tick writes the columns to their registers in order, except
that the column with the marker comes last. The byte that was written
last is then tested for the end (5.1). For a tone, a voice or a sync,
fine therefore comes before coarse, and for a buzzer the period before
the shape (YMXS, SPEC.md 3.1.1). A tone and a voice can have one write
more, before these (5.1 step 1).

For example, `setVoiceA` writes columns 0, 2 and 1, and a transformation
can only change column 2 (2.1.5). A tick writes whole bytes, and a
register ignores the bits that it does not have (4.4). The marker is bit
7 of the column in the table (3.2). For `setToneA` that is the coarse
column, where the bit is free, and R0 has all eight bits. A source for
`setR0` has only that column and needs all eight bits, so its rows are
counted (2.1.2).

**2.1.2** A source has one column for each register of the target
(3.1.3, YMXS, SPEC.md 3.2.1), and one for a pitch target (2.1.6). For a
target of one register, the register determines whether the end is
marked or counted:

| Register in `setRn` | Encoding |
|---|---|
| R1, R3, R5, R6, R8, R9, R10, R13 | Mark bit 7 (3.2.1). Count instead if every start transforms the source and any key is at least 128 (3.1.6). |
| R0, R2, R4, R7, R11, R12 | Count rows. All eight bits are significant (3.1.6). |

In the table of the tune, R7 has only six bits (1.4.1). In a source for
`setR7` every row must also have bits 7 and 6 at 1, for the direction of
the ports (1.4.2, rule 2(f)).

**2.1.3** A source for `setEnvelope` is always counted (3.1.6), with the
low byte for R11 and the high byte for R12, each 0 to 255. A tick can
therefore write every period from 0 to 65,535, as a frame can (1.1,
YMXS, SPEC.md 2.2). One cycle of the envelope is 256 × period /
2,000,000 seconds (terminology.md 1.4).

| Envelope period | Seconds per cycle |
|---|---|
| 32,767 | 4.19 |
| 65,535 | 8.39 |

**2.1.4** In versions 4 and 5 (3.3.5) such a source was marked in R12.
The high byte could then only be 0 to 127, and the last tick wrote the
marker too, which added 32,768 to the period.

**2.1.5** This is how a tick transforms the last value. b is the byte of
the last column in the row at the place. With mapping 0 it is written as
it is. With mapping n, a part of b is the key k, and v is entry k of
transformation n. The byte that is written is v, with the marker bit or
the port bits of b. The earlier columns are written as they are.

| Last column | Key k | Output |
|---|---|---|
| Marker in a marked source (3.2.1) | `b & $7F` | `(b & $80) OR (v & $7F)` |
| `setR7` (rule 2(f)) | `b & $3F` | `(b & $C0) OR (v & $3F)` |
| Other | b | v |

E is the number of entries, so a key above E - 1 is reserved (8). For
copy from frame (3.1.7), b is the frame value. It does not have a
marker, and for `setR7` its bits 7 and 6 are 1 (1.4.2).

**2.1.6** Targets 31 to 34 are the *pitch targets*, from version 17 on.
Before it these numbers are reserved (8). The source has one column with
a marker. A tick writes the period of the level, and for `pitchBuzzer`
then the shape (5.1.4).

| Target | Bits 6 to 4 | Bits 3 to 0 | Registers of the period |
|---|---|---|---|
| 31, 32, 33 | 0 | Level, 0 to 15 | R0 R1, R2 R3, R4 R5 |
| 34 | Level, 0 to 7 | Shape for R13 | R11 R12 |

In YMXS the shape for `pitchBuzzer` is in a second column of the source
(YMXS, SPEC.md 3.10.1).

### 2.2 The sources

**2.2.1** A source is a table in DTX1, with R rows and one to three
columns of one byte. The number of columns is that of every target it
plays on (2.1.2, YMXS, SPEC.md 3.2.1). It repeats from row RR, or plays
once (3.1).

**2.2.2** A row selects a source by its number in the index, 1 to 127
(1.8.3, 3.1). The source goes one row further at each tick (5.1), and
the tune one row at each frame (4.2).

**2.2.3** Copy from frame is a source without a table. Its index entry
is 0 (3.1.7). It is as a source of one row that repeats, whose values
are the frame values of the registers of the target at the moment of the
tick (2.1).

### 2.3 The timers

| effect | timer | control register | select bits | data register | vector | bit | enable, pending, in-service, mask |
|---|---|---|---|---|---|---|---|
| 0 | A | `$FFFA19` | 2 to 0 | `$FFFA1F` | `$134` | 5 | `$FFFA07`, `$FFFA0B`, `$FFFA0F`, `$FFFA13` |
| 1 | D | `$FFFA1D` | 2 to 0 | `$FFFA25` | `$110` | 4 | `$FFFA09`, `$FFFA0D`, `$FFFA11`, `$FFFA15` |
| 2 | B | `$FFFA1B` | 2 to 0 | `$FFFA21` | `$120` | 0 | `$FFFA07`, `$FFFA0B`, `$FFFA0F`, `$FFFA13` |
| 3 | C | `$FFFA1D` | 6 to 4 | `$FFFA23` | `$114` | 5 | `$FFFA09`, `$FFFA0D`, `$FFFA11`, `$FFFA15` |

**2.3.1** The player claims timers in the order of the effects (4.1).
The bit in the table is the same in all four interrupt registers of the
row. The addresses of the vectors are for a vector table at 0. Timer C
is the 200 Hz clock of the operating system, and effect 3 stops it.
Timer D is the clock of the serial port, and effect 1 changes its speed.
A tune leaves the timers of the effects that it does not use to the
host.

**2.3.2** To clear a pending or in-service bit, write a byte with 0 in
that bit and 1 in all others. A 1 leaves a bit as it is. An enable or
mask bit is changed by reading the register, changing the bit and
writing it back.

Note: do not read a pending register and write it back. If another timer
sets its bit in between, that tick is lost.

**2.3.3** These operations are sequences of writes, in this order. The
nibble of a timer in its control register is the select and the bit
above it. The other nibble stays as it is.

| Operation | Sequence |
|---|---|
| *Stopping* | Clear the control nibble, then the pending bit. |
| *Claiming* (4.1) | Clear the nibble. Install the tick address (5.1) in the vector. Clear pending, set enable, then set mask. |
| *Releasing* (4.7) | Clear the nibble, enable, mask and pending, in order. |
| *Keeping* (3.6, 4.1.1) | Save the vector, control register, enable register and mask register. |
| *Restoring* (3.6, 4.7) | Stop the timer. Restore the host count as below, then the saved vector, enable bit, mask bit and control nibble. |

The player cannot read the count that the host set, but the host can
supply it, as 1 to 256 (BINARIES.md 5.2). A restore then writes it to
the data register, with 256 as 0. Since the timer is stopped, it begins
with that count and also repeats with it.

**2.3.4** If a pending, enable or mask bit is cleared after the MFP has
requested an interrupt, and before the 68000 has acknowledged it, there
is a spurious interrupt, at vector `$60`. During playback that vector
must therefore be the address of an `rte`. Save the handler of the host
first, and restore it afterwards.

---

## 3. Outside the table

What is the same for the whole tune is in the file once, outside the
table: the version, the frame rate, the effects byte, the name, and the
sources with their index (R5.6, 3.3). A file can also have
transformations, from version 10 on (3.4), cuts, from version 11 on
(3.5), claims, from version 16 on (3.6), and a pitch block, in version
17 (3.7). When it needs them is in 3.3.5.

### 3.1 The source index

**3.1.1** A file has S sources, 0 to 127. The source index has a long
for each. That of source n, 1 to S, is at I + 4(n - 1) (3.3). Bits 30 to
0 are the offset of the DTX1 table, and bit 31 marks a counted source
(3.1.6). If the tune uses copy from frame, the last entry, S, is 0
(3.1.7). Source number 0 in a row is a stop and does not have an entry
(1.8.3).

**3.1.2** This is the DTX1 table of a source. The offsets are from its
start (DTX, SPEC.md 1 and 2.2).

| offset | bytes | meaning |
|---|---|---|
| 0 | 3 | `DTX` |
| 3 | 1 | Variant 1 |
| 4 | 4 | Rows R ≥ 1 |
| 8 | 2 | Columns C = 1, 2 or 3 |
| 10 | 4 | Repeat row RR (0 to R - 1), or R for play once |
| 14 | 1 | Bytes per value W = 1 |
| 15 | 1 | 0 |
| 16 | (C - 1) × stride + R | C columns of R bytes in order |

**3.1.3** C and W must be in the ranges of the table (3.3.4), and C
must be the number of columns of the target (2.1, rule 2(b)). The
*stride* is the distance between two columns, R rounded up to an even
number (DTX, SPEC.md 2.2). If R is odd there is therefore a zero byte
between two columns, but not after the last. Row n of column i is at
16 + i × stride + n, both counted from 0. The next table begins on a
long (3.3.1).

**3.1.4** After the last row of the cut, which is R - 1 for cut 0, a
pending start is performed, if there is one (4.8). Otherwise the source
stops if RR = R, and goes on at the loop row if not (1.11.4, 5.1).

**3.1.5** A writer numbers the sources in the order of their first use,
from 1. It goes through the rows, and in each row through Timers A to D.
A source that is never started is left out. Two sources of the YMXS tune
with the same content stay two (YMXS, SPEC.md 1.9), except long samples
on the volume registers: a tool can replace one by another that differs
only in its volume, or has the same rows (tools.md 7.8). YMXS source 0 is
copy from frame. If a row starts it, one entry of 0 is added at the end
of the index and counted in S, and every such start is written as S.

A source on a pitch target has other numbers for its levels in the file
(6.2). It is therefore a separate source there from the same one on
another target, and one that a timer starts on two pitch targets is
there twice (3.7.3). A source for `pitchBuzzer` is there once for each
list of shapes that the mappings make of its rows (6.2).

**3.1.6** The end of a source is either marked in its last row (3.2.1),
or found by counting the rows up to L, which is R - 1 for cut 0 (5.1). A
counted source has bit 31 in the index, and all eight bits of every byte
are for the value. The choice is the same for all starts of a source.
These sources are counted, and all others are marked:

- A source of one column, if any of its targets needs eight bits
  (2.1.2).
- A source for `setEnvelope`, in both columns (2.1.3).
- A source of one column with a key of 128 or more, if every start
  transforms it (YMXS, SPEC.md 3.6.5). If a start with the identity
  plays such a key, its register has eight bits anyway (YMXS, SPEC.md
  3.2.2).

In versions 5 and 6 the version determined which of the first two cases
a file could have. From version 7 on it can have both (3.3.5).

**3.1.7 Copy from frame.** With this source, a tick writes the values
that the rows of the tune last set, the *frame values* (YMXS, SPEC.md
3.8). If bit 7 of the effects byte is set, source S is copy from frame.
The bit is always set in version 12, and can be set in later versions.
Only entries 1 to S - 1 are then tables, 126 at most.

The frame values are 0 at first (4.1 step 4). In step 4 of a frame (4.4)
each column that is set replaces its frame value. In a column with a set
bit, only the bits of the register are used (7.3), and in the others the
whole byte (1.1.3). Copy from frame counts as a source of one row, and
always starts with cut 0 (rule 2(j)). A transformation uses the frame
value of the last register of the target (2.1.5).

### 3.2 The rows

**3.2.1** A row of a source has one byte for each column. It is a value
that fits the register (R5.3, YMXS, SPEC.md 3.2.2). If the last value is
transformed, it is a key in place of the value, from 0 to the last key
(2.1.5, rule 2(h)). In a pitch source it is a level, and for
`pitchBuzzer` also the shape (2.1.6).

- **Marked.** In the marker column (2.1), store the value or key in bits
  6 to 0. Set bit 7 only on the last row, including a single-row source.
  Other columns use full bytes.
- **Counted.** Use full bytes throughout (3.1.6). For key k on `setR7`,
  store k + 192 (rule 2(f)).

**3.2.2** A tick writes whole bytes, with the last value transformed if
there is a mapping (2.1.5), and the register ignores the bits that it
does not have (2.1.1). After the writes comes the test for the end
(5.1):

| Case | End of pass |
|---|---|
| Cut 0, marked | Bit 7 in the marker column. Test every row. An early marker ends playback of that pass, and is an error in the check against a recording (6.4). |
| Cut 0, counted | Row count (3.1.6). |
| Cuts 1 to 127 | Last row of the cut. Write marker bit 7 as stored (5.1 step 3). |

### 3.3 The tune file

| offset | bytes | meaning |
|---|---|---|
| 0 | 4 | `YMXR` |
| 4 | 2 | Version (3.3.5) |
| 6 | 2 | Frame rate, 1 to 65,535 frames per second |
| 8 | 1 | Effects used (below) |
| 9 | 1 | Source count S, 0 to 127 |
| 10 | 2 | Name offset (0 if empty). From version 16 on bits 12 to 0 encode the offset, bit 15 enables sync, bit 14 enables length columns (1.12) and bit 13 enables the bar (1.13). |
| 12 | 4 | Table offset, DTX3 to DTX7 (3.3.3) |
| 16 | 4 | Version ≥ 10. Transformation index O for bit 5, else 0 (3.4) |
| 20 | 4 | Version ≥ 11. Cut index Q for bit 6, else 0 (3.5) |
| 24 | 4 | Version ≥ 16, claim list offset P (3.6) |
| 28 | 4 | Version ≥ 17, pitch block offset (3.7) |
| I | 4S | Source index 1 to S. Bit 31 marks counted sources (3.1.1). Copy uses entry S = 0 (3.1.7). |
| I + 4S | 2 to 256 | If named, 1 to 255 UTF-8 bytes then 0 |
| on a long | | Transformation index and transformations if bit 5 is set (3.4) |
| on a long | | Cut index if bit 6 is set (3.5) |
| on a long | | Claim list from version 16 on (3.6) |
| on a long | | Pitch block from version 17 on (3.7) |
| on a long | | Table, DTX3 to DTX7 (3.3.3) |
| on a long each | | DTX1 tables 1 to S, ending at S - 1 for bit 7 (3.1.2, 3.1.7) |

**Version and source index offset I**

| Version | Code | I | Feature |
|---|---|---|---|
| 7 to 9 | `$0007` to `$0009` | 16 | Base layout |
| 10 | `$000A` | 20 | Mapping |
| 11 | `$000B` | 24 | Cuts |
| 12 | `$000C` | 24 | Copy from frame |
| 13 | `$000D` | 24 | Sync |
| 14 | `$000E` | 24 | Even sync, read only |
| 15 | `$000F` | 24 | Sync length above 1 |
| 16 | `$0010` | 28 | Claim list (3.6), optional bar (1.13) |
| 17 | `$0011` | 32 | Pitch targets (1.14, 3.7) |
| 18 | `$0012` | 32 | Cuts and deferred starts of pitch sources (1.11.1, 4.8) |

**Effects used.** A bit of this byte is 1 if its condition is true, and
otherwise 0.

| Bit | Condition |
|---|---|
| i, 0 to 3 | A row starts effect i, or the claim list has it (3.6) |
| 4 | A row defers a start (4.8) |
| 5 | Version 10, or a mapping in versions 11 to 18 (1.10) |
| 6 | Version 11, or a cut in versions 12 to 18 (1.11) |
| 7 | Version 12, or copy from frame in versions 13 to 18 (3.1.7) |

**3.3.1** The blocks are in the order of the table, without those that
the tune does not have. A block that is *on a long*, as each DTX1 table
is, has zero bytes before it where needed. The table of the tune ends
where the first source table begins. Without a source table, because S =
0 or the only source is copy from frame, it ends at the end of the file
(3.1.7).

A tune file has only data. To play it, a tool binds it with the DTX
reader for its table (BINARIES.md 1).

**3.3.2** To write the name, remove the characters below a space, then
the spaces before and after it, and then cut it at 255 bytes of UTF-8,
between two characters. For an empty name the offset is 0. From version
16 on the offset is bits 12 to 0 of the word at 10.

In this clause the spaces are U+0020, U+1680, U+2000 to U+2006, U+2008 to
U+200A, U+2028, U+2029, U+205F and U+3000. A no-break space, such as
U+00A0, is part of the name.

A reader uses the offset in the file, also if it is not I + 4S. The name
ends before the first zero byte, or at the end of the file. If the
offset is 0, or not inside the file, the name is empty.

**3.3.3** The table of the tune is a complete DTX table, header and
payload (DTX, SPEC.md 1, 2.4 to 2.8). R is 1 to 1,048,768. That is the
1,048,576 rows of the longest tune structure (YMXS, SPEC.md 1.11), and
up to 192 rows of padding (6.3). RR is the repeat row, or R for a tune
that plays once. Both are divisible by the unit k (rule 6). In DTX7 k is
1 or 2, and in the other variants 1, 2 or 4. W is 1. The number of
columns C must be K: 30, plus 4 for mappings and 4 for cuts (bits 5 and
6 of the effects byte), plus 12 for the pitch columns from version 17 on
(1.14), plus 3 for sync lengths (1.12.2), and plus 1 for the bar (1.13).

A *constant column* has the same value in every row, and is in the
payload once. The other columns are *live*, and are packed. The variant
determines how, and a decoder unpacks them in units of k bytes.

| Variant | Live columns |
|---|---|
| DTX3 | ST4 with copies if payload flags bit 0 is set (DTX, SPEC.md 2.4) |
| DTX4 | MAAT format version 1, with a token limit per refill for a positive payload cap (DTX, SPEC.md 2.5) |
| DTX5 | MAAT format version 3, with the token limit of DTX4, at most D MAAT frames open at once (DTX, SPEC.md 2.6; MAAT, SPEC.md 3.5) |
| DTX6 | MAAT format version 4, at most D MAAT frames open at once, through a ring N of 256 without a token limit (DTX, SPEC.md 2.7; MAAT, SPEC.md 3.5) |
| DTX7 | MAAT format version 5, all live columns in one MAAT file, at most D MAAT frames open at once, without a token limit (DTX, SPEC.md 2.8; MAAT, SPEC.md 3.5) |

For the sizes of the ring that a tool tries, the copies from literals
and a shared workspace, see tools.md 4.2 to 4.7.

**The ring and the period in DTX3 to DTX6.** The size N of the ring must
be one that DTX can bind (DTX, abi.md 4). Each of the L live columns has
a ring, and the player reaches them all with 16-bit displacements. With
two or more, N is therefore at most 32,767 / (L - 1). The smallest
period P is C, rounded up to a multiple of k. In DTX6 it must also
divide 256 and be at most 128, so it is 32 for 30 to 32 columns, and 64
for 33 to 64.

| Columns C | P at k = 2 |
|---|---|
| 30 | 30 |
| 31 | 32 |
| 33 | 34 |
| 34 | 34 |
| 35 | 36 |
| 37 | 38 |
| 38 | 38 |
| 39 | 40 |
| 41 | 42 |
| 42 | 42 |
| 43 | 44 |
| 45 | 46 |
| 46 | 46 |
| 47 | 48 |
| 49 | 50 |
| 50 | 50 |
| 51 | 52 |
| 53 | 54 |
| 54 | 54 |

**DTX7 in a tune.** The fields of a DTX7 table (DTX, SPEC.md 2.8) must
have these values:

| DTX7 field | Value in a tune |
|---|---|
| L, the slots | The number of live columns, so that each has a slot |
| G, the groups | 0 |
| k, the unit | 1 or 2 |
| F, the refill | 32 bytes |
| N, the ring | A multiple of 32, from 64 to 256 |
| D, the depth | 0 to 255 |

If every column is constant, column 0 is packed as a live column, so L
is at least 1. The period P is F / W, so it is 32 rows for every number
of columns. Each slot is refilled once in a period. If L is 32 or less,
at most one slot is refilled in a row, and if L is more, one or two
(DTX, abi.md 4). The slots can be in another order than their columns
(DTX, SPEC.md 2.8), so a tool can choose the rows of a refill.

The *stride* is the distance from the ring of a slot of a column to that
of the next. It depends on the reader and not on N, and it is in the
format block of the image (DTX, abi.md 1). It is 256 for a reader with
one ring in a page of 256 bytes, which reads every N. It is 128 for a
reader with two rings in a page, which reads an N of at most 128.

<a id="file-errors"></a>

**3.3.4** A reader checks the file in the order of the table below.
Where a row is about several transformations, cuts, entries, scales,
pairs or sources, it checks everything about one before the next. At the
first error it stops, and reports the line of that error. The record is
then empty (7.4), and the line is not part of it.

The offsets are those of 3.3. The transformation index is read only if
bit 5 of the effects byte is set, and the cut index only if bit 6 is.
In place of `<X>` write the variant.
The offset of the table at 12, the offsets of transformations, Q, G, L,
P and the rows of claims are unsigned longs, 0 to 4,294,967,295.

| Symbols | Meaning |
|---|---|
| V, X, F | File version, DTX variant and file length in bytes |
| I, S | Source index offset and source count |
| N | Transformation, cut or source number |
| O, T, E | Transformation index offset, count at O and entry count for transformation N |
| Q, U, G, L | Cut index offset, count at Q and first and last rows of cut N |
| P, J | Claim list offset and entry number from 1 |
| Z | Refill of a DTX7 table in bytes |
| N, L, H in the row about the ring | Ring in bytes, live columns and the largest ring (3.3.3) |
| A, B | Table offsets |
| R, C, K, W | Rows, actual columns, required columns (3.3.3) and width |
| N, E, P in the rows about a scale | Scale, 1 for the tones and 2 for the buzzer, its number of entries and the period of entry 0 (3.7.2) |
| N, D, G, T, L in the rows about a pair | Pair in the order of the block, from 1, its effect, source, target and number of levels (3.7.3) |

For the claim list, the reader follows which timers the tune has,
beginning with the claims at init. An entry must claim a timer that the
host has, or restore one that the tune has. Y is the row of the entry.
In a tune that repeats, each timer must also have the same owner after
the last row as before row RR. This is checked for effects D = 0 to 3 in
turn.

For transformation N, A is O plus its offset in the index (3.4.2). For a
table, A is its start: the long at 12, or bits 30 to 0 of its index
entry. B is the start of the next table, or F. Copy from frame does not
have a table. For the pitch block A is the long at 28, and B the start
of the table of the tune, so the block ends before that table.

**File errors**

| condition | reported as |
|---|---|
| Bytes 0 to 3 = `YMXM` (multi file, BINARIES.md 0) | `this is a multi file of several tunes, and a record is of one tune` |
| F < 16 or bytes 0 to 3 differ from `YMXR` | `not a YMXR file` |
| V = 3 to 6 (DTX2 table, 3.3.5) | `version V has a DTX2 table, and this reads 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17 or 18: write the tune again with ym-to-ymxr or ymxs-to-ymxr` |
| V outside 3 to 18 (3.3.5) | `version V is not 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17 or 18` |
| V = 10, effects bit 5 clear (3.3) | `version V with bit 5 of the effects used clear` |
| V = 7 to 9, effects bit 5 set (3.3) | `version V with bit 5 of the effects used set` |
| V = 11, effects bit 6 clear (3.3) | `version V with bit 6 of the effects used clear` |
| V = 7 to 10, effects bit 6 set (3.3) | `version V with bit 6 of the effects used set` |
| V = 12, effects bit 7 clear (3.3) | `version V with bit 7 of the effects used clear` |
| V = 7 to 11, effects bit 7 set (3.3) | `version V with bit 7 of the effects used set` |
| V = 10, F < 20 | `not a YMXR file` |
| V = 11 to 18, F < 24 | `not a YMXR file` |
| V = 16, F < 28 | `not a YMXR file` |
| V = 17 or 18, F < 32 | `not a YMXR file` |
| O + 2 > F (word T, 3.4.2) | `the transformation index at O is outside the file` |
| T outside 1 to 127 (3.4.1) | `the file has T transformations, and a version 10 file has 1 to 127` |
| O + 2 + 4T > F (offsets, 3.4.2) | `the transformation index at O is outside the file` |
| A + 2 > F (word E of transformation N, 3.4.2) | `transformation N at A is outside the file` |
| E outside 1 to 256 (3.4.1) | `transformation N has E entries, and a transformation has 1 to 256` |
| A + 2 + E > F (entries of transformation N, 3.4.2) | `transformation N at A is outside the file` |
| Q + 2 > F (word U, 3.5.2) | `the cut index at Q is outside the file` |
| U outside 1 to 127 (3.5.1) | `the file has U cuts, and a version 11 file has 1 to 127` |
| Q + 2 + 8U > F (3.5.2) | `the cut index at Q is outside the file` |
| Cut N ends at L < G (3.5.1) | `cut N is rows G to L, and a cut ends at or after the row it begins at` |
| P + 4 > F (claim list, 3.6) | `the claim list at P is outside the file` |
| P + 4 + 6 × (word at P) > F (3.6) | `the claim list at P is outside the file` |
| Byte D at P + 2 > 15 or byte M at P + 3 ≠ 0 (3.6) | `the claim list begins with D and M, and a claim at init is of effects 0 to 3 and the byte after it 0` |
| Entry J has effect D > 3 or change byte M > 1 (3.6) | `entry J of the claim list is effect D and change M, and an entry is of effect 0 to 3, a claim 0 or a restore 1` |
| Entry J ≤ entry H = J - 1 in list order (3.6) | `entry J of the claim list comes before entry H: the entries are in row order, and within a row the restores before the claims, effects 0 to 3` |
| I + 4S > F (source index, 3.3) | `the source index at I is outside the file` |
| Bit 7 set and (S = 0 or entry S ≠ 0) (3.1.7) | `version V with source S other than copy from frame` |
| Effects bit 7 set, entry N = 0 for N < S (3.1.7) | `source N is copy from frame, and copy from frame is source S` |
| Tune table offsets fail 0 ≤ A ≤ B ≤ F | `the table is at A to B, and the file has F bytes` |
| A + 24 > B (pitch block, 3.7.1) | `the pitch block at A is outside the file` |
| Scale N has E > 16,384 entries, or E > 0 and a number of entries S in an octave that is not in 3.7.2 | `scale N of the pitch block has E entries, S in an octave: a scale has at most 16384, and an octave 128 times a power of two` |
| Scale N has E > 0 entries and a period P of 0 or above M, the highest of 3.7.2 | `scale N of the pitch block has a period of P for entry 0: it has 1 to M, which is 65536 times the period` |
| A + 24 + 8 × (word at A + 16) > B (3.7.1) | `the pitch block at A is outside the file` |
| The word at A + 16 is 0 (3.7.1) | `the pitch block has 0 pairs, and it has 1 at least` |
| Pair N has effect D > 3, or source G outside 1 to S, copy from frame excluded | `pair N of the pitch block is effect D and source G, and it is an effect of 0 to 3 and a source of 1 to S` |
| Pair N has target T outside 31 to 34, or L levels outside 2 to 16, for target 34 outside 2 to 8 | `pair N of the pitch block is target T with L levels, and it is 31 to 33 with 2 to 16, or 34 with 2 to 8` |
| Pair N has a target whose scale has 0 entries | `pair N of the pitch block is target T, whose scale has 0 entries` |
| Pair N has the effect and the source of an earlier pair M | `pairs M and N of the pitch block are both effect D and source G` |
| Pair N has the source of an earlier pair M, and another number of levels, another scale, or a pair of another source directly before it | `pairs M and N of the pitch block are both source G: the pairs of a source are next to each other, with one number of levels and one scale` |
| The list of pair N, at offset O of the block, has J detunes, outside 1 to 256, or ends after the block | `the list of pair N is J detunes at O of the pitch block, and it is 1 to 256 inside the block` |
| Detune K of pair N, from 0, is Z > 32,767 bytes after its list (3.7.4) | `detune K of pair N is Z bytes after the start of its list, and a list reaches 32767 bytes` |
| Detune K of pair N ends after the block | `detune K of pair N is outside the pitch block` |
| Detune K of pair N has a sum of words that is odd (3.7.4) | `detune K of pair N has an odd distance` |
| DTX header variant X outside 3 to 7 (3.3.3, DTX, SPEC.md 2.4) | `the table is DTX<X>, and a tune's table is DTX3 to DTX7 (SPEC.md 3.3.3)` |
| Header of the tune table not valid, for example RR > R (DTX, SPEC.md 1) | The message of the DTX reader |
| Tune table differs from K one-byte columns (3.3.3) | `the table is C columns of W bytes, and a tune's table is K of one (SPEC.md 3.3.3)` |
| R > 1,048,768 (3.3.3) | `the table is R rows, and a tune's table is 1048768 at most (SPEC.md 3.3.3)` |
| Map, fields or MAAT header of a DTX7 table not valid (DTX, SPEC.md 2.8) | The message of the DTX reader |
| DTX7 table with columns in groups (3.3.3) | `the table has columns in groups, and in a tune's DTX7 table each live column has a slot (SPEC.md 3.3.3)` |
| DTX7 table with Z other than 32 (3.3.3) | `the table has refills of Z bytes, and a tune's DTX7 table has refills of 32 (SPEC.md 3.3.3)` |
| Payload of the tune table not valid (DTX, SPEC.md 2.4 to 2.8) | The message of the DTX reader |
| DTX3 to DTX6 table with a ring N above H = 32,767 / (L - 1), rounded down, for L ≥ 2 live columns (3.3.3) | `the table has a ring of N bytes for each of L live columns, and in a tune's table it is H at most (SPEC.md 3.3.3)` |
| Entry J at row Y ≥ R (3.6) | `entry J of the claim list is at row Y, and the table has R rows` |
| Entry J at row Y claims effect D while the tune owns its timer (3.6) | `entry J of the claim list claims the timer of effect D at row Y, which the tune has already` |
| Entry J at row Y restores effect D while the host owns its timer (3.6) | `entry J of the claim list restores the timer of effect D at row Y, which the host has already` |
| RR < R. Owner of D changes from host before RR to tune at end (3.6) | `the tune has the timer of effect D after the last row, and the host at the repeat row` |
| RR < R. Owner of D changes from tune before RR to host at end (3.6) | `the host has the timer of effect D after the last row, and the tune at the repeat row` |
| Source N offsets fail 0 ≤ A ≤ B ≤ F | `source N is at A to B, and the file has F bytes` |
| Table of source N not valid (DTX, SPEC.md 1, 2.2) | The message of the DTX reader |
| Source N has C outside 1 to 3 or W ≠ 1 (3.1.3) | `source N is C columns of W bytes, and a source is one, two or three columns of one (SPEC.md 3.1)` |

<a id="tune-versions"></a>

**3.3.5** The version. A writer uses the lowest version that can encode
the tune. It is the first row of this table that applies:

| Condition | Version |
|---|---|
| A pitch source plays under a cut with fewer rows than the source (1.11.1), or a start from or to one is deferred (4.8) | 18 |
| A row starts a source on a pitch target (1.14, 2.1.6) | 17 |
| Claim list entry, claim at init (3.6) or bar (1.13) | 16 |
| Sync length above 1 (1.12.2) | 15 |
| A row syncs a voice or starts a sync target (1.12, 2.1) | 13 |
| A row starts copy from frame (3.1.7) | 12 |
| A row selects a cut from 1 to 127 (1.11) | 11 |
| A row selects a transformation from 1 to 127 and every cut is 0 (1.10) | 10 |
| Otherwise | 9 |

**Reader and player support.** Files up to version 6 have a DTX2 table,
which this version does not read. Convert those tunes again from the
dump or the tune structure. Later files have a table in DTX3 to DTX7
(3.3.3). For the errors see 3.3.4.

| Tune table | Reader versions | Result |
|---|---|---|
| DTX2 | 3 to 6 | Reject |
| Current | 7 to 18 | Read |

A player needs these features for each version:

| Version | Player (4.1) |
|---|---|
| 7 to 9 | Base player |
| 10 and 11 | Transformations and cuts |
| 12 | Copy from frame |
| 13 to 15 | Sync |
| 16 | Sync and claim list |
| 17 | Sync, claim list and pitch targets |
| 18 | Sync, claim list, and pitch targets with cuts and deferred starts |

**Versions 7 to 9.** Each of the versions 3 to 6 added a kind of source,
up to counted sources with several columns. Versions 7 and 8 have all of
these. They have a DTX3 table, which a player for version 6 or lower
would read wrongly.

- In version 7, bit 3 of the control is 0. If bit 5 is 0 too, a source
  of the same length goes on from the same place, by the modulo of
  1.8.4.
- In version 9, bit 3 is a deferred start, which a player for version 7
  ignores. If bit 5 is 0, the new source begins at the old length R,
  modulo the new length (4.8). Version 8 had R - 1 in that rule, but is
  read as version 9.

**Versions 10 to 12.** Each of these added a feature, with a bit in the
effects byte. In the first version that has it the bit is always 1, and
in later versions only if the tune uses the feature. The offset of an
index that is not in the file is 0. Version 10 does not have the offset
at 20, and the source index begins there.

| First version | Bit | Trigger | Data added to version 9 |
|---|---|---|---|
| 10 | 5 | Transformation 1 to 127 | Four mapping columns, index offset at 16 and transformations (3.4) |
| 11 | 6 | Cut 1 to 127 | Four cut columns after any mappings, index offset at 20 and cuts (3.5) |
| 12 | 7 | Copy start | Zero entry S after sources 1 to S - 1 (3.1.7) |

**Versions 13 to 16.** Versions 13 to 15 have syncs, and bit 5 of the
coarse columns is read in every row (1.12). In version 13 every sync
has length 1. In version 14 bit 4 of the coarse column selects length 1
or 2. That version is only read. A writer uses version 15, which has
length columns. In all of these versions a tune can have copy from
frame, but need not.

In version 16, bits of the word at offset 10 show what the tune has. Bit
15 is set if a row has a sync, if a row starts an effect on targets 25
to 27, or if a sync length is above 1. Bit 5 of the coarse columns is
then read in every row, and is otherwise reserved (8). Bit 14 is set if
a sync length is above 1. The columns are then those of version 15, and
otherwise those of version 13. Bit 13 is set if there is a bar, after
all other columns. The long at 24 is the offset of the claim list, also
of an empty one, and the source index begins at 28 (3.6).

**Version 17.** This is version 16 with a pitch block, whose offset is
the long at 28, and with twelve pitch columns after the mappings and the
cuts (1.14, 3.7). The source index begins at 32. The bits of the word at
offset 10 are as in version 16.

**Version 18.** In this version a pitch source can play under a cut from
1 to 127, and a start from or to one can be deferred (1.11.1, 4.8). The
columns and the offsets are those of version 17, and each pair of the
pitch block has three flags (3.7.3). A writer uses it for a tune in which
a pitch source has a cut with fewer rows than the source, or such a
start. A player for version 17 would play the whole source and make the
start at its frame.

**Columns by feature.** The version in this table is that of a tune with
the mappings and cuts shown, but without copy from frame, syncs, claims
and pitch targets. A tune with those has a higher version. It has the
same columns, and from version 17 on the twelve pitch columns in
addition, before the length columns. The length columns are added in
version 15, and from version 16 on with bit 14 set. A bar is one more
column at the end.

| Version | Mappings | Cuts | Columns before lengths | Length columns | Total with lengths |
|---|---|---|---:|---|---:|
| 9 | Absent | Absent | 30 | 30 to 32 | 33 |
| 10 | 30 to 33 | Absent | 34 | 34 to 36 | 37 |
| 11 | Absent | 30 to 33 | 34 | 34 to 36 | 37 |
| 11 | 30 to 33 | 34 to 37 | 38 | 38 to 40 | 41 |

| Mappings and cuts from version 17 on | Pitch columns | Columns before lengths | Length columns | Total with lengths |
|---|---|---:|---|---:|
| Neither | 30 to 41 | 42 | 42 to 44 | 45 |
| One of the two | 34 to 45 | 46 | 46 to 48 | 49 |
| Both | 38 to 49 | 50 | 50 to 52 | 53 |

This is the header of a tune at 50 Hz without effects and sources. The
zero byte that ends the name is counted.

| Name | Header (hex) | Name bytes | Name offset | DTX3 offset |
|---|---|---|---|---|
| `Circus Attractions #2` | `594D5852 0009 0032 00 00 0010 00000028` | 22 | 16 | 40 |

### 3.4 The transformations

**3.4.1** A file has transformations if bit 5 of the effects byte is
set. They are those that a start, or a change on a timer of the tune,
selects for a register, numbered from 1, in the order of the list in the
tune (YMXS, SPEC.md 1.9). Two with the same content stay two. Their names
are not in the file. A mapping column has these numbers, or 0 for the
identity. Entry k is the value for key k (2.1.5).

**3.4.2** The long at 16 is O, the offset of the transformation index.
The offsets in the index are relative to O. The offset P of a
transformation in the file is their sum, 0 to 8,589,934,590, which does
not fit a long.

| Offset | Bytes | Value |
|---|---|---|
| O | 2 | Transformation count T (1 to 127) |
| O + 2 | 4T | P - O for transformations 1 to T in order |
| P | 2 | Entry count E (1 to 256) |
| P + 2 | E | Entry k at P + 2 + k |

**3.4.3** The transformation index comes after the name, or after the
source index in a file without a name. The transformations follow in the
order of their numbers. The index and each transformation begin on a
long (3.3.1).

Note: since the offsets are relative, the block can be moved, and only
the long at 16 changes. In a bound tune it is after the image, and its
offset is at 24 (BINARIES.md 1.3). In an SNDH file it is after the
images, and subtunes can share a transformation (BINARIES.md 3.1).

**3.4.4** A player prepares each transformation as a *page* of 256
bytes, one for every byte that a source can have. Where the entries are
in the page depends on the marker and the port bits. That is the *form*
of the page (2.1.5). The list of the pages that a tune needs is made
when the tune is bound, and comes after the block, with `YP` before it
(BINARIES.md 1.1). A reader that uses only the index skips it.

| Form | Entry k |
|---|---|
| 0 | At k |
| 1 | At k and, with bit 7 set, at k + 128, for k up to 127 |
| 2 | At k + 192 with bits 7 and 6 set, for k up to 63 |

| Source | Form |
|---|---|
| Counted or copy from frame | 2 on `setR7`, otherwise 0 |
| Marked, one column | 1, except as below |
| Marked, two columns | 0 on noise targets, otherwise 1 |
| Marked, three columns | 1 on `setBuzzer`, otherwise 0 |

A marked source of one column, with one or two rows that repeat from row
0, needs a page of form 1 only if the tune has cut columns (5.1).
Otherwise it does not need a page. A pitch source never needs one,
because it has the identity (1.10.1).

To make the list, go through rows 0 to R - 1. In a tune that repeats, go
on with the loop, rows RR to R - 1, until the values below at the start
of the loop are the same as at an earlier start of it, for all effects.

For each effect that the tune uses, there is the kept target and the
kept mapping, both 0 at first, a flag for running, 0 at first, and a set
of possible forms, empty at first. The kept values change as in 4.3. A
pair of a mapping and a form goes in the list if the mapping is 1 to 127
and there is a form.

- **Stop.** Clear the flag and the set of forms. The mapping column is
  ignored.
- **Start.** Put the kept mapping with the form of this start in the
  list. Empty the set of forms, except for a deferred start while the
  effect runs. Then add the new form, if there is one, and set the flag.
- **Remap.** If the effect runs, put the new mapping in the list with
  each form of the set, in ascending order.
- **Recut alone.** All four values stay as they are.

The list has the pairs of effect 0 first, then those of 1, 2 and 3.
Within an effect they are in the order in which they were found, each
once. The list has at most 255 pages. A page of an effect is added while
the list has fewer than 255 - m pages, where m is the number of later
effects that need a page (BINARIES.md 1.1).

<a id="cut-index"></a>

### 3.5 The cuts

**3.5.1** A file has a cut index if bit 6 of the effects byte is set,
with U cuts, 1 to 127. A cut is a pair of rows (F, L), with F ≤ L. Each
different pair is there once, numbered in the order of first use, row by
row, and in a row Timers A to D in turn. A start on the whole table has
cut 0, which is not in the index (1.11.1). All other starts and recuts
have the number of their pair.

**3.5.2** The long at 20 is Q, the offset of the index. A cut is 8
bytes.

| offset | bytes | meaning |
|---|---|---|
| Q | 2 | U, the cut count, 1 to 127 |
| Q + 2 + 8(n - 1) | 4 | F, the first row of cut n |
| Q + 6 + 8(n - 1) | 4 | L, the last row of cut n |

**3.5.3** The cut index begins on a long, after the last transformation.
In a file without transformations it comes after the name, or after the
source index without a name. The claim list and the table of the tune
come after it (3.3.1).

### 3.6 The claim list

**3.6.1** The *claim list* has the moments at which the player claims a
timer and restores it to the host. A timer in the list, at init or in an
entry, is *explicit*. All others are *implicit* (YMXS, SPEC.md 1.10):
the player claims those that the tune uses at init, and releases them at
the stop (4.1, 4.7). Versions 16 to 18 have a claim list. The long at 24
is P, its offset.

It begins on a long, after the source index, the name, the
transformations and the cut index, as far as the file has them, and
before the pitch block and the table of the tune (3.3.1).

| Offset | Bytes | Value |
|---|---|---|
| P | 2 | Entry count N (0 to 65,535) |
| P + 2 | 1 | Bit i keeps and claims effect i at init (0 to 3). Clear bits 7 to 4. |
| P + 3 | 1 | 0 |
| P + 4 + 6(n - 1) | 4 | Entry n row (0 to R - 1) |
| P + 8 + 6(n - 1) | 1 | Effect (0 to 3) |
| P + 9 + 6(n - 1) | 1 | Claim (0) or restore (1) |

The entries are in the order of their rows. For one row the restores
come before the claims, and in each of these groups effects 0 to 3 in
turn. The same entry twice is an error (3.3.4).

**3.6.2** At first the host has all explicit timers, except those
claimed at init. The entries of a row are applied in order, after the
last write of that row (2.3.3, 4.1.1, 4.2 step 5). After a claim the
tune has the timer, and after a restore the host. A claim of a timer
that the tune already has is an error, and so are a restore of one that
the host has, and a row that is not in the table (3.3.4).

In a tune that repeats, the entries of rows RR to R - 1 are applied in
every pass (4.5). The same timers must therefore be with the tune after
row R - 1 as before row RR.

**3.6.3** In YMXS a claim is made before its row, and here after a row.
To convert a claim or restore of Timer T, where i is the effect on that
timer (2.3), apply every row of this table that matches (YMXS, SPEC.md
4.2).

| YMXS operation | Claim list |
|---|---|
| Claim at row 0 | Set bit i at init. |
| Claim at row N > 0 | Claim after row N - 1. |
| Claim at the repeat row RR, including RR = 0 | Also claim after row R - 1. |
| Restore at row N | Restore after row N. |

Note: why after a row? The claims then do not change the moments at
which a call writes to the chip. For example, a tune can have one row
that repeats, with both a claim and a restore of T. T is then claimed at
init. After the last write of each call it is restored, and claimed
again. The record has the restore in that frame, and the claim in the
next (7.3). A tool can make implicit timers explicit (tools.md 4.8).

<a id="pitch-block"></a>

### 3.7 The pitch block

**3.7.1** From version 17 on a file has a *pitch block*, with the scales,
the pitch sources on each effect, and the detunes. The long at 28 is its
offset. The block begins on a long, after the claim list, and is before
the table of the tune (3.3.1). It is 65,535 bytes at most. The offsets
in it are unsigned words, in bytes.

| Offset | Bytes | Value |
|---|---|---|
| 0 | 8 | Tone scale, for targets 31 to 33 (3.7.2) |
| 8 | 8 | Buzzer scale, for target 34 (3.7.2) |
| 16 | 2 | Number of pairs, 1 or more |
| 18 | 6 | 0. In a bound tune, two sizes (BINARIES.md 1.1). |
| 24 | 8 for each | Pairs (3.7.3) |
| After the pairs | 2 for each detune of a list | Lists (3.7.4) |
| After the lists | 2 for each level of a detune | Detunes (3.7.4) |

**3.7.2** A *scale* is a table of periods in equal steps of pitch. The
file has only these fields, and the player calculates the periods of
entries 0 to K - 1 before the first frame. The calculation is in YMXS,
SPEC.md 3.10.2, with whole numbers, so that every player has the same
periods.

| Offset | Bytes | Value |
|---|---|---|
| 0 | 4 | Period of entry 0, times 65,536: 1 to 268,402,687 in the tone scale, and 1 to 2,147,483,647 in the buzzer scale |
| 4 | 2 | K, the number of entries, 1 to 16,384, or 0 for a scale that no pair uses |
| 6 | 2 | Entries in an octave: 128, 256, 512, 1,024, 2,048, 4,096, 8,192 or 16,384 |

**3.7.3** A *pair* is an effect and a pitch source that rows start on
it. Each pair is in the block once, so a source has one target on each
effect. The pairs of a source follow each other, with the same N and the
same scale.

| Offset | Bytes | Value |
|---|---|---|
| 0 | 1 | Effect, 0 to 3 |
| 1 | 1 | Source, 1 to S |
| 2 | 1 | Target less 31, 0 to 3 |
| 3 | 1 | N, the number of levels: 2 to 16, and 2 to 8 for target 34 |
| 4 | 2 | Offset of its list, from the first byte of the block |
| 6 | 2 | Bits 8 to 0: number of detunes in that list, 1 to 256. Bits 15 to 13: the flags below, 0 in version 17. Bits 12 to 9: 0. |

A player can need more memory for a source with a cut or a deferred start
(BINARIES.md 1.6). In version 18 the flags mark the pairs for which it
does. A flag is 1 if its condition is true for a row, in the first pass
or in the loop, and otherwise 0:

| Bit | Condition |
|---|---|
| 15 | The source plays under a cut with fewer rows than the source, or a start from or to it is deferred |
| 14 | A start is deferred while the source can run (6.2, rule 7(d)) |
| 13 | That start is another start of the same source |

**3.7.4** The *list* of a pair has a word for each detune that rows can
select for it (1.14.1). That is the offset of the detune from the first
byte of the list, at most 32,767. Pairs can share a list, and lists can
share a detune.

A *detune* has N signed words, for levels N - 1 down to 0. The first
word is the distance of level N - 1 from the note, and each later one
the distance of its level from the level before it in this order. All
are in bytes, two for each entry of the scale. The entry of a level is
therefore the note plus half of the sum of the words up to that of the
level.

This is a detune of four levels, in the order of its words.

| Level | 3 | 2 | 1 | 0 |
|---|---:|---:|---:|---:|
| Entries from the note | 12 | 4 | -4 | -12 |
| Word | 24 | -16 | -16 | -16 |

---

## 4. The frame

The host calls init once (4.1), then play in every frame, which plays
one row (4.2), and at the end stop (4.7). Values that a later row needs
are kept (R4.6).

### 4.1 Before the first frame

The host passes a bound tune at init, and then calls play at the frame
rate of the tune (3.3). The versions in this section are those of the
tune file. A bound tune can have another version, and so has flags for
these features, which are valid in every bound version (BINARIES.md 1.1
to 1.5):

- Byte 8 bits 5, 6, 7 enable mappings, cuts, copy from frame.
- Byte 10 bits 7, 6, 5, 4 enable sync, lengths, claim list and bar.
- In bound versions 12 and 13, a long at 32 other than 0 enables pitch
  targets. In version 13 pitch sources also have cuts and deferred starts.

1. Check that the tune begins with `YMXB`, that the player supports its
   version and features (3.3.5), and that the variant of the image is 3
   or more. If not, return -1, and leave the registers and the timers as
   they are. A tool only binds DTX3 to DTX7 (3.3.3).
2. Read R, RR, the effects byte, and the claim list if there is one
   (3.6).
3. For each source, find its first row and its loop row, which is RR, or
   the end for a source that plays once (3.1.4). If bit 7 of the effects
   byte is set, the last source is copy from frame (3.1.7). In a tune
   with a pitch block, calculate the periods of its scales (3.7.2).
4. For each effect set the kept target, source, select, count, mapping,
   cut, note and detune, the running cut and the place to 0. Set the
   frame values to 0. Clear all pending starts (4.8). A first start that
   goes on from the place therefore begins at row 0 (1.8.4). For a tick
   before the first start see 5.2.1.
5. Read row 0, which is then the current row.
6. With automatic end of interrupt (5.1.1), keep the vector register
   `$FFFA17` and clear its bit 3. Then, at level 7, claim the implicit
   timers that the tune uses, for effects 0 to 3 in turn. Then keep and
   claim the timers that the claim list has for init, in the same order
   (2.3.3).

All other timers stay as they are, and a register of the YM2149 keeps
its value until a row sets it. The host saves the vector, the control,
the enable bit and the mask bit of the implicit timers before init, and
restores them after the stop (4.7). For explicit timers the player does
this (3.6).

A reader of tune files accepts versions 7 to 18. For any other it
reports the error (3.3.4), with an empty record (7.4).

**4.1.1 The claim list.** The entries of a row are applied after its
last write, in the order of the list, each at level 7 (2.3.3, 3.6). The
writes of the frame therefore come at the same cycle of the call as in a
tune with an empty list.

- Before a claim, keep the settings of the host.
- At a restore, stop the effect, drop its pending start (4.8), and then
  restore the timer. In 4.4.1, an explicit timer that the host has
  counts as stopped.

A row *runs* effect i if it sets the source, the control, the mapping or
the cut, or has a count byte other than 0 (4.3). A tool that adds claims
for implicit timers adds them before such rows (tools.md 4.8).

### 4.2 A frame

1. If the tune has ended (4.6), return -1, and leave the registers and
   the timers as they are.
2. Read the columns of the current row, in the order of the layout (1,
   3.3.5).
3. First apply the pitch columns of effects 0 to 3 in turn (4.3.3). Then
   apply the other columns of effects 0 to 3 in turn, with their
   mappings, cuts and syncs at a start (4.3). A player does this only
   for the effects that the effects byte marks. A reader does it for all
   four (7.3).
4. Write the register columns (4.4).
5. Apply the entries of the claim list for this row (4.1.1), also those
   that a tool added when it bound the tune (BINARIES.md 1.1).
6. Go to the next row. After R - 1 that is RR if RR < R (4.5). Otherwise
   the tune has ended (4.6).
7. Return 0.

**4.2.1** A tick can come between any two steps of a frame, and between
two register writes. It then uses the new values of what is already
done, and the old values of the rest. But a tick must not come inside
one of these operations:

1. Both bytes of a register write (4.4).
2. Making the row current at sync targets (4.4.1).
3. Installing target, place, loop row, mapping and cut at start (4.3
   step 3).
4. Replacing mapping at remap (4.3.1).
5. Replacing cut and place at recut (4.3.2).
6. Writing select including shared register read-modify-write (4.3 step
   5). On a running timer also the count that the row writes before it
   (4.3 step 4).
7. Steps 5 to 7 together, for an effect with a sync at its start.
8. The five writes of the sync of one voice (1.12.3).
9. The test and the save of a deferred start (4.8).
10. An entry of the claim list (4.1.1).
11. The three writes of a period for a pitch target (4.3.3).

For operations 3 to 5, and for the count in 6, this is a rule for the
ticks of the same effect only.

A stop is two writes (2.3.3). A tick that was already pending can come
between them. An immediate start on an effect with a pending start is
two operations: discard the pending start (4.8), then connect the
source. A tick between them reads a row of the old source, and at the
last row it ends the pass without the switch.

Note: the time to read a row is different from row to row. A player that
reads row 0 at init (4.1 step 5), and each next row at the end of a
call, after step 5, makes its writes at the same time after each call
begins.

### 4.3 An effect's columns

In this clause the columns of effect i (2.3) are the target T, the
source S, the control K, the count N, the mapping M and the cut X. The
pitch columns come before all of these steps (4.3.3). A column that the
file does not have is unset. T, S, M and X are bits 6 to 0 of their
columns, and only count if the column is set. If K is unset, its flags
count as 0 and the select does not change.

1. If bit 6 of K is 1 and bit 3 is 0, stop the timer (2.3.3).
2. If T is set it becomes the kept target. If M or X is set it becomes
   the kept mapping or cut, except in a row where S is a stop (1.10.3,
   1.11.3).
3. Do what S selects, in the table below.
4. If N is not 0, or bit 4 of K is 1, write N to the data register of
   the timer, and keep it. Otherwise the count does not change. The kept
   count is then written again if bit 6 of K is 1, or if K is set and the
   timer is stopped.
5. If K is set, write the select, bits 2 to 0, and keep it (1.9.4). If
   the timer was stopped it starts here, with a complete period of the
   count in its data register.
6. If bit 5 of K is 1 and S is unset or 0, the place goes to the first
   row of the running cut of the source that was started last, which is
   0 for cut 0.
7. If the tune has syncs (1.12.1), and step 5 started a stopped timer on
   a sync target, make a sync (1.12.3), as below.
8. If the row sets R13, and step 5 started a stopped timer of an effect
   on R13, restart the envelope, as below.

**Step 3.** The first row that applies:

| S | Operation |
|---|---|
| Set to 0 | Discard any pending start and stop the timer (2.3.3). For an effect on R13 with K unset, the timer stops later, as below. |
| 1 to 127, K set with bit 3 set, running timer with a connected source | Save a pending start (4.8). In steps 4 and 5 update the kept count and select only. Skip steps 6 and 7. Preserve the running effect and place. |
| Other start (1 to 127) | Discard any pending start and connect this source immediately. |
| Unset | Apply any recut (4.3.2), then any remap (4.3.1). |

An immediate start installs, without a tick of the same effect in
between, the registers of the kept target, the kept mapping, the kept
cut, and the last row and the loop row of that cut (1.11.4). The source
begins at F if bit 5 of K is 1. Otherwise it goes on at the place modulo
the new R, or at F if that is outside the cut (1.8.4). From then on the
ticks read the new source, or for copy from frame the frame values of
the registers of the target (3.1.7).

A start on a pitch target has the identity, and in version 17 cut 0
(1.10.1, 1.11.1). It installs the periods of the kept note and detune,
and then writes one of them (4.3.3).

**Step 7.** The sync has the length of this row, and the period that the
next tick will write. The place does not change (1.12.2, 1.12.3, YMXS,
SPEC.md 3.9.5). For copy from frame, the period is that of the row, with
the frame value where a column is unset. Between the write of the select
and write 1 of the sync there are as many cycles as between the end of a
timer period and write 1 at a tick (5.1). The next sync then comes
exactly one period later.

**Step 8.** The targets with R13 are `setR13`, `setBuzzer` and
`pitchBuzzer`. The envelope generator runs on between two writes of R13,
so the time between them is the length of a ramp. If a row sets R13 and
changes the timer that writes it, R13 is therefore written at that
change, after R11 and R12 if the row sets them. In 4.4 the player leaves
the three out, and under copy from frame it changes their frame values
there.

At a start the player writes R11 and R12 before the write of the select,
and R13 directly after it.

A voice that leaves the envelope in the same row leaves it before the
new ramp, and one that joins the envelope joins it after the end of the
old ramp. The player therefore writes R8, R9 and R10 before R11, each if
the row sets it without the envelope (bit 4 is 0), and directly after
R13, each if the row sets it with the envelope (bit 4 is 1). It leaves
out a register that the row before left to the ticks of copy from frame.
In 4.4 the volumes are written as in every row.

An effect is on R13 if its last start was on such a target, also if that
start is pending (4.8). A row that sets only the target does not change
this (5.2.1).

**The end of an effect on R13.** The effect ends at a stop, or at an
immediate start on a target without R13. If the row sets R13, the player
writes the three registers with these volumes after the last tick:

- For a start with bit 6 of K set, directly after step 1 has stopped the
  timer.
- For a start without it, after the steps of the four effects, because
  the running source can have a tick until step 3.
- For a stop with K unset, after the steps of the four effects. The
  timer also stops there, in every row. A stop waits because a later
  effect of the row can start on R13, or the row can set a volume
  without the envelope.

If step 8 applies to a later effect of the row, or if that effect ends
with bit 6 of K set, a stop that waits comes directly before the writes
of that effect, and these are the only writes of the three.

The first effect of a row that writes R13 in this way writes it for the
effects that end after it. A stop after that comes in step 3. At a
deferred start the running source goes on, so 4.4 writes the three.

For ticks during these steps see 4.2.1. If N is 0 and all other columns
are unset, the effect goes on without a change.

Note: the count is written before the select, so that a stopped timer
starts with the new count (YMXS, SPEC.md 3.4.1, 8.4). Without step 7 the
voice would keep the old period until the first tick.

**4.3.1** If S is unset, step 3 applies X and then M, if they are set
(1.10.2). If the timer was stopped before this row, only the kept values
change. The mapping and the cut of a timer that step 1 of this row stops
are replaced as on a running timer. A row with a stop ignores both
columns (rule 3(c)). The kept values stay as they are at a stop and at a
wrap. A remap or a recut does not change the values that a pending start
has saved. At the switch those are installed for the ticks, and the kept
values do not change (1.10.3, 1.11.3).

**4.3.2** A recut of an effect that runs replaces the cut, with its last
row and its loop row (1.11.4). If the place is outside the new cut, it
goes to F before the next tick. If the timer was stopped before this row,
a recut leaves the timer and the place as they are. For a pitch source
that runs, a recut is a part of the note change (4.3.3).

**4.3.3** The note and the detune come first in a frame, before the
steps above for any effect. For effects 0 to 3 in turn, if the row sets
the note, it and the detune become the kept ones (1.14.2). If the row
leaves the source unset and a pitch source runs, this is a note change:
each level now has the period of the new note and detune. The place, the
rate and the count of the timer stay as they are, so the next tick plays
the row at the place, at its new period. A tick during the change plays
its level at the old note and detune or at the new ones.

From version 18 on a note change with a coarse bit of 1 also applies the
cut column of its row, in place of step 3 (4.3.2). A tick during the
change then plays a row of the old cut at the old note and detune, or a
row of the new cut at the new ones.

In three cases the frame also writes a period, so that the note sounds
from its frame on (YMXS, SPEC.md 3.10.5):

| Case | Time |
|---|---|
| A note change with a coarse bit of 1, and the running cut has the rows it had | At the change |
| A start of a pitch source at its frame | In step 3 |
| A place reset of a pitch source whose timer counts | In step 6 |

It is the period of the row before the place, which is row L of the
running cut for place F. The shape of `pitchBuzzer` is left to the ticks.
These are the writes, for the two registers of the period (2.1.6):

| Write | Register | Value |
|---|---|---|
| 1 | Fine, the first one | 255 |
| 2 | Coarse, the second one | Bits 15 to 8 of the period |
| 3 | Fine | Bits 7 to 0 of the period |

With this order each period between two writes is at least the smaller
of the old and the new one. A row with a note change and a place reset
writes both periods.

After a note change with a coarse bit of 0, the registers have the old
period until the first tick whose row has another level than the row
before it (5.1.4). That is less than one pass of the source.

A note change to a cut with other rows leaves the period to the next
tick, which writes all of it (5.1.4). A second note change before that
tick does the same. A place reset before it writes the period in the
frame, as in the table.

### 4.4 The register columns

For each column that is set, the player writes the number of the
register to `$FFFF8800` and the byte to `$FFFF8802`. A tick must not
come between the two (4.2.1). The value of the register is only the bits
in this table. For example, `$AE` in column 13 is shape `$E`. For R7 the
player sets bits 7 and 6 (1.4.2).

| Value bits | Registers |
|---|---|
| 4 | R1, R3, R5, R13 |
| 5 | R6, R8, R9, R10 |
| 6 | R7 |
| 8 | R0, R2, R4, R11, R12 |

The syncs of the frame come first (4.4.1). Then the registers are
written in this order:

1. R0 through R5 (1.2).
2. R6 (1.5).
3. R11 then R12 (1.7).
4. R8, R9, R10 (1.3).
5. R7 (1.4).
6. R13, restarting the envelope (1.6).

If 4.3 wrote R11 to R13, the player leaves them out here.
A column that is set is written also while an effect runs on its
register. That a tune does not do this is a rule for writers (rule 1).
Under copy from frame only the frame value changes, and the next tick
writes it, through the mapping (3.1.7, 5.1, YMXS, SPEC.md 3.8.3).

The frame values change after 4.3, each before the first write or with
the write of its register. A tick in between can therefore read the old
or the new value of a register that comes later (4.2.1). In 4.4.1 the
rule is stricter.

A tick in these steps can also make a deferred start (4.8), and with it
start or end copy from frame on a register that the row sets. The player
therefore changes the frame value of the register first, and then tests
whether copy from frame runs on it. If it does, the next tick writes the
value. If it does not, the player writes it.

Note: one 68000 `movep.w` writes both bytes.

**4.4.1 Sync.** In a tune with syncs (1.12.1), these steps come before
step 1 of 4.4.

1. The lengths of this row become the *current* ones (1.12.2, 5.1), and
   the periods that the row sets become the frame values of the sync
   targets (3.1.7). A tick must not come in between. Whether a timer is
   on a sync target is decided by its last start, in a frame or at a
   tick (4.3 step 3, 4.8).
2. Go through voices A, B and C, those with bit 5 of the coarse column
   at 1. Skip a voice if a timer that counts writes one of its period
   registers, also with copy from frame. On a sync target the ticks make
   the syncs (5.1, YMXS, SPEC.md 3.9.3).
3. Make a sync for the other voices, in order, with the current lengths
   (1.12.3). The new period is that of the row, with the frame value
   where a column is unset. Step 1 of 4.4 then skips both registers of
   these voices.

A tick that is due during a sync comes after its writes (4.2.1). It can
come between the syncs of two voices. On a 68000, prepare the row and
the values of a voice before going to level 7, so that ticks wait only
for the writes.

### 4.5 The wrap

If RR < R, row RR follows row R - 1 as any other row. A wrap does not
reset anything: the timers, the places, the running cuts, the pending
starts and all kept values of the effects stay as they are (4.1 step 4,
YMXS, SPEC.md 4.5). For what row RR must therefore set, see YMXS,
SPEC.md 6, rules 1(d) and 3(a). From version 16 on the entries of row
R - 1 come first, and then those of RR to R - 1 again (3.6.2).

### 4.6 The end

If RR = R the tune plays once. Frames 0 to R - 1 play their rows and
return 0. From frame R on, a call returns -1 and does not change the
registers or the timers (YMXS, SPEC.md 4.6). Timers that run go on until
the stop (4.7).

### 4.7 The stop

The host calls stop once, after the last frame that it needs.

1. At interrupt level 7, go through effects 0 to 3 in turn. If the timer
   is implicit and the tune uses it, release it. If it is explicit and
   the tune still has it, restore it (2.3.3) and drop its pending start
   (4.8). All other timers stay as they are.
2. Write 0 to R8, R9 and R10, then `$FF` to R7, then 0 to R13 down to R0
   except R7. The `$FF` disables all channels, and both port directions
   stay 1.
3. If 4.1 cleared vector register bit 3 (5.1.1), restore the register
   read at init.

### 4.8 A deferred start

A deferred start waits until the source that plays has finished its
pass. In step 3 of 4.3 a start is deferred if K is set, with bit 3 at 1,
and the timer runs with a source. The player then saves it as a
*pending* start. The test and the save are one operation, without a tick
in between (4.2.1, YMXS, SPEC.md 3.5). If the timer does not run, the
start is immediate.

A pending start has the source, the target, the mapping and the cut
after step 2, the count and the select after steps 4 and 5, and bits 6
and 5 of K. The switch comes at the last row L of the running cut, also
if the source repeats (5.1 step 5).

- If bit 5 is 1, the new source begins at the first row of its cut, 0
  for cut 0.
- If bit 5 is 0, it begins at row (L + 1) modulo its length, or at the
  first row of its cut if that is outside the cut (1.8.4, YMXS, SPEC.md
  3.5.3).

A timer has at most one pending start. Another deferred start replaces
it. An immediate start, also one with K unset, drops it, and so does a
stop. A row with S unset can change the rate, the mapping and the cut as
usual, without changing the pending start (1.10.3, 1.11.3, YMXS, SPEC.md
3.5.5). It also survives a wrap and the end of the tune (4.5, 4.6),
until the host calls stop (4.7).

**A start from or to a pitch source** (version 18). The pending start
also has the note and the detune of its row, for a source on a pitch
target. A pitch source that runs goes on at the note, the detune and the
cut from before that row, up to the switch. Until then a row can change
its rate, and reset its place or its timer. The rows leave the note and
the cut of the effect unset (rule 7(d)). The first tick of a new pitch
source writes the complete period of its row (5.1.4).

Note: with cut 0, L + 1 is the length R of the old source. The table
compares the row at which the new source begins, for an immediate and
for a deferred start. R' is the length of the new source, and P the
place when the frame comes (1.8.4).

| R | R' | a start at its frame, bit 5 at 0 | a deferred start, bit 5 at 0 | either, bit 5 at 1 |
|---|---|---|---|---|
| 2 | 2 | P | 0 | 0 |
| 4 | 4 | P | 0 | 0 |
| 16 | 4 | P modulo 4 | 0 | 0 |
| 4 | 3 | P modulo 3 | 1 | 0 |
| 2 | 4 | P | 2 | 0 |
| 4 | 16 | P | 4 | 0 |

A deferred start on a sync target, and with it step 7 of 4.3 at a
switch, is reserved (rule 2(k), 8.10, YMXS, SPEC.md 3.9.5).

---

## 5. The tick

### 5.1 A tick

A tick writes the row of the source at the place, through the target,
the running mapping and the running cut that a frame installed (4.3,
4.3.1, 4.3.2). Only the last value is transformed (2.1.5, 3.2.2). A
write is the number of the register to `$FFFF8800`, and the value to
`$FFFF8802`. For a pitch target see 5.1.4.

1. For targets 14 to 19, `setTone` and `setVoice`, first write 15 to the
   coarse register if the coarse column of the source has more than one
   value (5.1.3). Then write the columns in order, except the one with
   the marker (2.1).
2. Write the column with the marker. It is not always the last column.
   In a source of one column this is the only write.
3. Test for the end. Under a cut 1 to 127, the end is where the place is
   L, and bit 7 is ignored. Under cut 0 it is R - 1 in a counted source
   (3.1.6), and in a marked one the row where bit 7 of the byte of step
   2 is 1.
4. If it is not the end, the place goes to the next row, for all
   columns.
5. If it is the end, the first of these applies.
   - **Pending start** (4.8). If its bit 6 is 1, stop the timer (2.3.3).
     Write its count and then its select (1.9.4). Its source, target,
     mapping, cut and place are now those of the ticks. The kept mapping
     and cut do not change (1.10.3, 1.11.3). Clear the pending start.
   - **Repeat.** The place goes to the loop row, which is RR for cut 0
     (1.11.4).
   - **Play once.** Stop the timer (2.3.3). The place and the registers
     keep their last values until something sets them.
6. With software end of interrupt (`$FFFA17` bit 3 set), clear the
   timer's in-service bit (2.3.2).

**Copy from frame (3.1.7).** At steps 1 and 2, use the frame values. Set
bits 7 and 6 on R7 (1.4.2) and map the last value (2.1.5). Step 3 always
finds the last row of cut 0. The place remains 0. Perform any pending
start at step 5.

**Sync targets 25 to 27 (2.1).** Perform sync writes 1 to 3 before step
1 (1.12.3). Step 1 writes fine (write 4) and step 2 writes coarse with
the marker (write 5). Keep the timer's interrupt level through writes 1
to 5. Serve other timers afterwards (5.1.2).

The length of the sync is the current one (4.4.1). There is one
exception: the first tick after a row became current still has the
length before it. That does not apply if the row starts the effect,
makes a sync of the voice at a start (4.3 step 7), or finds a pending
start (4.8). With copy from frame, a tick uses the old frame values
before they change, and the new ones after that (3.1.7).

**5.1.1** A player can end an interrupt in one of two ways. With
*software end of interrupt*, bit 3 of `$FFFA17` is 1, as the host has
set it, and step 6 is needed. With *automatic end of interrupt*, the
player clears that bit at init. It then leaves out step 6, must not
lower the interrupt level during a tick, and restores the register at
the stop (4.7, BINARIES.md 2).

**5.1.2** With software end of interrupt, the player may lower the
interrupt level to 5 after step 5. Then a timer with a higher priority
can interrupt the tick, also one that calls the frame. Timers with the
same or a lower priority wait, and so does a frame from the VBL, which
has level 4. Before step 4 the level must not be lowered. A
frame could then start another source, and step 4 would move the place
of that source in place of the one that was read.

**5.1.3** The write of 15 in step 1 prevents an early flip of the wave.
An example is a tick from the period $0F8 to $104. The fine write alone
makes the period $004. The count of the tone generator is usually past 4
already, so the wave flips at once, and the note is too high. After a
write of 15 the period is at least $F00 until the coarse write, and the
wave flips when the count reaches the new period.

A source has more than one coarse value if two of its rows differ in the
coarse column. In a marked source bit 7 is left out of the comparison.
The mapping, the cut and the rows that are played do not matter.

Two cases do not have the write of 15. In a source with one coarse value,
a tick changes the coarse register only after a start or after a frame
that set it. The values of copy from frame change at most once in a
frame.

**5.1.4 Pitch targets 31 to 34.** A tick writes the period of the level
of its row, at the note and the detune of the source (1.14.1, 3.7). For
`pitchBuzzer` it then writes the shape. The place goes to the next row,
and after row L of the running cut to row F, or a pending start is
performed there. Step 6 is the same as for every other target.

In a row with the level of the row before, the tick leaves out the
period (YMXS, SPEC.md 3.10.6). With rules 7(h) and 7(i) the registers
still have it. The row before row F is row L.

| Level | Writes for targets 31 to 33 | Writes for target 34 |
|---|---|---|
| Higher than in the row before | Fine, coarse | R12, R11, R13 |
| Lower than in the row before | Coarse, fine | R12, R11, R13 |
| The same | None | R13 |

The coarse write, for target 34 that of R12, is also left out if bits 15
to 8 of the two periods are the same. If all rows of a source for
targets 31 to 33 have the same level, row 0 writes coarse and then fine
in every pass, unless the running cut has fewer rows than the source.

Two ticks write the *complete* period of their row, for every level: the
first one after a change to a cut with other rows (4.3.3), and the first
one after the switch to a pitch source (4.8). The registers can then have
another period than that of the row before.

| Target | Writes of a complete period |
|---|---|
| 31 to 33 | Fine with 255, coarse, fine |
| 34 | R12, R11, R13 |

A higher level has the same or a shorter period (rule 7(b)). With this
order the period between the two writes is therefore at least the
smaller of the old and the new one, for the reason of 5.1.3.

### 5.2 The timer at a tick

A tick does not write the data register, and writes the control register
only to stop. The switch to a pending start is the exception (5.1 step
5). The next period therefore has the count that is in the data register
(YMXS, SPEC.md 3.3.5).

**5.2.1** If a row writes a select before the first start of an effect,
it breaks rule 4(c), and the timer runs without a source (1.8.3). Each
such tick does this:

1. Write 0 to `$FFFF8800` (initial target, 4.1 step 4).
2. Write `$80` to `$FFFF8802`.
3. Stop the timer (2.3.3).

A row that sets only the target changes only the kept target. The ticks
write to the same registers until the next start (4.3 step 3).

---

## 6. The rules a writer satisfies

### 6.1 The rules and the player

The rules of this section are for writers. A player does not check them,
and plays the columns as they are. If a writer cannot encode a tune in
this version, it reports an error (6.5). The check of a file covers a
part of the rules (6.4):

| Check (6.4) | Rules |
|---|---|
| Tune with recording | 1 and 6 |
| Tune alone | 2(b) for sources, mappings and cuts, 3(c) for mapping and cut at stop, 2(i) for cut bounds, 7(a) to 7(h) except for syncs, and 7(j) |
| Writer only | Remaining conditions of 2 to 5, 7(h) for syncs, and 7(i) |

YMXS also has rules for writers, and they are about the tune structure
(YMXS, SPEC.md 6). A tune that breaks one of those gets a warning. The
rules here are about the columns. Rule 1 is about a register that both a
row and an effect write. Rules 2 to 6 are about effects, resets, rates,
counts and padding, and rule 7 is about pitch targets.

An effect *runs* on the registers of its target from its start (4.3 step
3), or from the switch of a deferred start (5.1 step 5). It runs until
another start replaces it, a row stops it or restores its timer, or a
source that plays once has its last tick (YMXS, SPEC.md 6.2). Its timer
is then *stopped* until the next start, unless another effect replaced
it.

### 6.2 The rules

**Rule 1.** While an effect runs on one of the registers R0 to R12, the
rows leave that register unset (YMXS rule 1).

- 1(a) The row that starts the effect leaves it unset too. The row that
  stops the effect can set it.
- 1(b) If the row with the stop also starts another effect on the
  register, it leaves the register unset.
- 1(c) The rule does not apply to R13 (1.6.2).
- 1(d) An effect goes on across a wrap (4.5), so 1(a) applies in every
  pass.
- 1(e) Under copy from frame the rows set the register, to change the
  frame value for the ticks (3.1.7, YMXS rule 1(e)).
- 1(f) The rule does not apply to bit 5 of a coarse column and to the
  lengths. A row can have a sync of a voice while an effect runs on its
  period. The effect then makes the sync, with the length of the row
  (4.4.1, 5.1, YMXS rule 1(f)). A pitch source is different (rule 7(h)).

**Rule 2. The columns of an effect have the numbers of this file.**

- 2(a) If the bit of an effect in the effects byte is 0 (3.3), its
  columns are unset in every row. A `Change` of the tune structure on
  that timer is left out. Only a stop (source 0) can be there. A player
  skips the effect, and a reader records the stop (4.2, 7.3, YMXS rule
  3(a), YMXS, SPEC.md 1.10, 4.3).
- 2(b) A source is 0 to S (3.3), a mapping 0 to T (3.4) and a cut 0 to U
  (3.5). A target is 0 to 24, also 25 to 27 in a tune with syncs
  (1.12.1), and also 31 to 34 from version 17 on (2.1.6). The source has
  as many columns as the target has registers, and one for a pitch target
  (2.1.2).
- 2(c) A start with an unset target column uses the kept target, also
  from before a wrap (4.5). A writer therefore follows the kept target
  of each effect, row by row, and writes a target only if it differs. At
  row 0 and at the repeat row that target is *open*, which means that it
  differs from every number. If a start of the tune structure does not
  have a target, the column is unset (2(l)).
- 2(d) All targets of a source must have the marker in the same column
  (2.1). The targets of one column all have it in column 0, and if one of
  them needs eight bits, the source is counted for all of them (3.1.6).
  For two columns there are three groups: the tones with the syncs, the
  noises, and `setEnvelope`. A source can be used only in one of them. A
  source of three columns can be for `setBuzzer`, or for `setVoiceA`,
  `setVoiceB` and `setVoiceC`, but not for both (6.5).
- 2(e) A value in the column with the marker has at most seven bits. In
  every other column, and in all columns of a counted source, it can
  have eight (3.1.6). A source for `setEnvelope` is counted, except in
  versions 4 and 5, where it was marked (2.1.3, 2.1.4).
- 2(f) A source for `setR7` is counted, and its value or key k, 0 to 63,
  is written as k + 192. Bits 7 and 6 are then 1, for the direction of
  the ports, and a tick writes them as they are (1.4.2, 2.1.5, YMXS,
  SPEC.md 2.4, 3.6.5). A key of 64 or more is an error. So is a source
  that is also used for another register (6.5).
- 2(g) In YMXS a mapping has a part for each register, and here only the
  part for the last register of the target is written. For a start it is
  the part that applies after the row (3.4.1, YMXS, SPEC.md 1.7). For a
  change it is the part that the change has for the last register of the
  running target, if it has one. In the loop the running target can be
  another one than in the first pass. If the two need different numbers,
  the column is unset where the change leaves the part of each as it was,
  and otherwise the tune is an error (6.5). From a deferred start to the
  next stop, restore or immediate start, a change with a part for the
  last register of one possible target needs the same part for that of
  every other.

**When is a mapping or a cut written (2(g), 2(i))?** Only if the player
does not have it already. For each of the two columns of an effect, a
writer follows these three values, row by row. An unset column uses the
kept value, also from before a wrap. The tick at which a deferred start
switches is not in the rows, so a value is sometimes uncertain.

| Value | Use | Initial |
|---|---|---|
| *Kept* | Later starts | 0 |
| *Running* | Current ticks | 0 |
| *Pending* | Deferred start | None |

An uncertain value is *open*, and differs from every number. The pending
value can also be absent. Below, v is the number that the tune needs. If
it is written, the set bit is 1.

- **Start.** Write v if it differs from the kept value. The kept value
  is then v. After an immediate start the running value is v too, and
  the pending one is absent. After a deferred start the pending value is
  v, and the running value is open, unless it was v already.
- **Change, on a timer that runs or is idle.** If v is the running
  value, leave the column unset. Otherwise write v, with the source
  unset, and the kept value is v. The running value is v too if the
  pending one is absent or v, and otherwise open.
- **Stop.** Leave the column unset (3(c)). The pending value is absent,
  and the running value is the kept one.
- **Restore.** After the operation of its row, the pending value is
  absent, and the running value is the kept one (4.1.1).
- **Repeat row.** Before this row all three values become open, so that
  the next start or change writes its number. For the mapping this is
  done only if the effect uses a transformation somewhere in the tune,
  and for the cut only if it uses a numbered cut. If not, the value is 0
  in the whole tune, and the column is 0 in every row.

- 2(h) If the last value is transformed (1.10.1), it is a key k. It must
  not be above the last key of any transformation that is selected for
  it (YMXS, SPEC.md 3.6.5). A key above 127 needs bit 7, where the
  marker is. A source of one column that is transformed at every start
  is then counted (3.1.6). In any other marked source such a key is an
  error (6.5). The byte is as in 2.1.5:

  | Key column | Range | Stored value |
  |---|---|---|
  | Marked, with marker | 0 to 127 | k in bits 6 to 0 |
  | `setR7` | 0 to 63 | k + 192 |
  | Other | 0 to 255 | k |

- 2(i) Both rows of a cut must be in the source. For a start that is the
  source it starts, and for a recut every source that is started on that
  timer (YMXS, SPEC.md 1.11). A start without a cut, or with the whole
  source as its cut, has cut 0. All other starts, and all recuts, have
  the number of the cut (3.5.1). When the column is written is as in
  2(g).
- 2(j) Copy from frame starts with cut 0 (3.1.7). If it is transformed,
  each frame value of the last register of the target is a key. So 0,
  the first frame value, and every value that a row sets in that
  register must be at most E - 1. This applies to the transformation of
  the start, and to that of each remap before the next start (2.1.5).
- 2(k) A start on a sync target, 25 to 27, is immediate, and its mapping
  and cut are always 0 (8). The YMXS targets 28 to 30, `syncVoiceA` to
  `syncVoiceC`, are an error (6.5).
- 2(l) A start of the tune structure can leave out its target,
  prescaler, count or parts. It then uses the values that the timer
  keeps, after the changes of the row (YMXS, SPEC.md 1.7). Such a value
  can be one number in the first pass and another in the loop. Its
  column is then left unset, so that the player uses the value that it
  keeps. If that differs from the value of YMXS in one of the passes,
  the tune cannot be encoded. The same applies if the row must write the
  control, and the prescaler differs between the passes (6.5).

**Rule 3.** In a start, `placeReset` is bit 5 of the control and
`timerReset` bit 6 (YMXS, SPEC.md 3.4).

- 3(a) If bit 5 is 0, the source goes on from the place, with the modulo
  and the cut of 1.8.4. This does not depend on the target. A stop does
  not change the place (YMXS, SPEC.md 3.4.2).
- 3(b) A timer is stopped before its first start, after a stop or a
  restore (4.1.1), and when its source has ended (5.1 step 5). A start on
  a stopped timer writes both rate columns (4(e)). A count that differs
  between the passes stays unset (2(l)), and the player then writes the
  kept one (4.3 step 4). The select starts the timer, also if bit 6 is 0
  (4.3 step 5).
- 3(c) A row with a stop leaves the control, the count, the mapping and
  the cut unset.

**Rule 4.** The *rate columns* are the control and the count. A row sets
them only at a start, or while the effect runs (YMXS, SPEC.md 4.3).

- 4(a) The first start writes both. Before it the kept values are 0. In
  a later row that sets the control and not the count, the player writes
  the kept count again if bit 6 is set or the timer is stopped (4.3
  step 4).
- 4(b) A start on a stopped timer always writes the control (rule 3). If
  the timer counts, and at the rate that the start needs, both columns
  can be left unset, as in 4(e).
- 4(c) Before the first start both are unset. A select would start a
  timer that does not have a source (5.2).
- 4(d) A deferred start writes the control, with bit 3 set. Until the
  switch the timer has the old rate, and then that of the deferred start
  (4.8). From the rows alone it is uncertain which of the two it has at
  a later row. The next start therefore writes both columns, and the
  next change writes every value that it sets. After a change, a value
  is certain only if it is the same as in the deferred start (4(e)).
- 4(e) To find the rows in which a column must be written, a writer
  follows five values for each effect, row by row.
  - The kept select and the kept count, both 0 at first.
  - The pending select and the pending count, which a deferred start can
    still install. They are absent at first. Each of these four can also
    be *open*, which means that it differs from every number (1.9).
  - *Counting*, false at first. Only if it is true can a start leave the
    rate columns unset. It can also be false while a source that plays
    once still runs.

A control that is written has the bits of 1.9.2, with bit 7 set, and
with bit 4 set for a count of 0 (rule 5). The count column has the count
of the start or the change.

**Start.** Compare the select and the count that YMXS has after the row
(2(l)) with the kept ones from before the row. Write both columns if one
of the two differs, if the start has a reset or is deferred, or if
counting is false. Otherwise leave both unset. Then change the five
values as in this table. A value that differs between the passes becomes
open.

| Start | Kept pair | Pending pair | Counting |
|---|---|---|---|
| Immediate | Start rate | Absent | True for repeating sources only |
| Deferred | Both open | Start rate unless previously idle, then absent | False (4(d)) |

**Change.** On an idle timer, leave both columns unset. A timer is also
idle after the last tick of a source that plays once (YMXS, SPEC.md 5.2).
The five values do not change, and the timer stays idle. The next start
then writes the values that YMXS has kept (YMXS, SPEC.md 4.3). On a timer
that runs:

- If the change has a count that differs from the kept one, write it.
- Write the control if the change has a reset, if its select differs
  from the kept one, or if a count of 0 is written. If the change does
  not have a prescaler, use the kept select.
- A select or a count that the change has becomes the kept one. But if
  the pending one is open, or is another number, the kept one becomes
  open. Counting does not change.

It is an error if the control must be written in one of these cases
(6.5): the timer runs in only one of the passes, the kept select is
needed and is open, or there is a `timerReset` without a count and the
kept count is open.

**Stop.** Leave both columns unset (3(c)). Counting becomes false.

**Restore.** After the operation of its row, counting becomes false
(4.1.1). The timer is idle until the next start.

**Repeat row.** Row RR comes after row RR - 1, and in the loop after row
R - 1. Compare the five values at those two points. A value that is the
same stays. For one that differs, use this table:

| Field | Final value comes from | If different |
|---|---|---|
| Kept select or count | Last start or change on a running timer | Mark open |
| Counting | Last start, stop or restore | Set false |
| Pending select or count | Last start | If one is absent use the other, else mark open |

A value that was never set has its first value. The pending pair at the
end includes the rate of a deferred start on an idle timer, because in
the loop that timer can be running.

**Rule 5.** To write a count of 0, set the control, with bit 4 at 1. If
the control is unset, the count is 1 to 255, or unset (1.9.1).

**Rule 6.** R must be a multiple of the packing unit k, and so must RR
if the tune repeats (DTX R5.6 and R5.11). If they are not, the writer
adds rows first, the padding (6.3). Rules 1 to 5 then apply to all rows
in order, also to those that were added. The rows of claims and restores
(3.6.3), and RR and R - 1 in 2(c), 2(g) and 4(e), are those after the
padding.

**Rule 7. A pitch source runs on a pitch target, 31 to 34, with a pair
of the pitch block** (1.14, 2.1.6, 3.7).

- 7(a) The source has one column and 2 to 64 rows, and repeats from row
  0. Its last row has the marker. Each level is one of the N levels of
  its pair, 0 to N - 1.
- 7(b) For targets 31 to 33, each detune of the list has for every level
  the entry of the level below it or a higher one. The order of the two
  writes of a tick depends on this (5.1.4).
- 7(c) A start on a pitch target sets the note. Its effect and its source
  are a pair with this target. A source with a pair is started on pitch
  targets only. In version 17 such a start is immediate, and so is every
  other start while a pitch source runs.
- 7(d) Any other row sets the note only while a pitch source runs. While
  a deferred start from or to a pitch source can wait (below), the rows
  leave the note and the cut of the effect unset.
- 7(e) The number of the detune is in the list of the pair, and the
  entry note + detune[level] of each level is 0 to K - 1 (3.7.2).
- 7(f) The coarse bit is 1 in the rows of 1.14.3.
- 7(g) A start resets the place if the source that the effect started
  last is on a pitch target and the new one is not, or the other way
  round. A player can have the two places in different forms. A deferred
  start that waits for its switch need not do this, because its place
  comes from the number of row L (4.8).
- 7(h) While a pitch source runs, the rows leave the two registers of
  its period unset (rule 1). A tick leaves out a byte that stays the
  same, so the value of a row would remain (5.1.4). A row that restores
  the timer can set them, because no tick comes after it (3.6.3). The
  rows also leave out the syncs of its voice, bit 5 of the coarse column
  (1.12.1). The frame skips such a sync, and the ticks of a pitch source
  do not make it (4.4.1).
- 7(i) A pitch source is the only effect on the two registers of its
  period while it runs. The value of a second effect would remain, for
  the reason of 7(h). A second effect can write R13, because every tick
  for `pitchBuzzer` writes it.
- 7(j) A row that changes the rows of the running cut of a pitch source
  sets its note (1.11.1). In version 18 the flags of a pair are those of
  3.7.3.

**How long can a deferred start wait (rule 7(d))?** The tick of the switch
is not in the rows. A writer and a check use the longest time that is
possible:

1. A start waits for the ticks of all rows of the running cut, and one
   tick more, at the rate of the source that runs. The tick more is at
   least a sixteenth of a frame. For each 512 rows of the cut there is
   another one, because a frame of the VBL is about a thousandth shorter
   than one of 50 Hz.
2. After a frame its time is subtracted. The wait is over before the
   first row for which 0 or less is left.
3. A row that changes the rate scales the time that is left to the new
   period. If it does not reset the timer, the period that runs can still
   have the old count (YMXS, SPEC.md 3.3.5), and the difference is added.
   A `timerReset` adds one tick. A start at its frame without a rate goes
   on at that of the source before it, the slowest one if there can be
   several.
4. After a row that changes the cut or resets the place, the start waits
   for the whole cut again.
5. A source that plays once can have ended before the start. The start is
   then performed at its row, and the rows must be right in both cases.
6. If another deferred start replaces one that waits, both the source
   that ran and the one that was to come can run until the new switch.
7. A wait goes on across a wrap (4.5). A row of the loop is compared with
   the waits of every pass.

**How does a writer number the levels of a pitch source (rule 7)?** In the
file a higher level of a tone has the same or a higher entry in each detune
of its source. The levels of the tune structure can be in another order.
There a mapping can also have a level part, which replaces each level by
another one (YMXS, SPEC.md 3.10.4). A detune under a level part is one
detune of the file: the entry of a level is that of the level which
replaces it.

1. Use every detune that a row selects while the source runs on the effect,
   in the first pass and in the loop, with the level part that applies.
2. Sort the levels by their entries in these detunes, the lowest first. If
   two of the detunes have two levels in another order, the tune is an
   error (6.5). For target 34 the order of the tune structure stays.
3. Write one level for all those with the same entry in each of these
   detunes. Leave out a level that is in no row of the source.
4. If one level is left, add a second one with the same entry. Write a
   source of one row as two equal rows, always with cut 0.
5. The list of the source has the detunes in the order of their first use.
   From the repeat row on, another source can run in the loop than in the
   first pass. The number in a row must then be right in both lists.

A shape part replaces the shapes of a source for `pitchBuzzer`. Write the
source once for each list of shapes that its rows then have. A change from
one of these lists to another is a start of the other source at its frame,
at the place and the rate of the one before it. It has the rate and the
resets of the change, and leaves the target and the mapping unset.

**When does a writer set the note and the detune (rule 7)?** In each start
of a pitch source, and in each change after which the note, the detune,
the level part or the rows of the running cut differ from before, if a
pitch source runs. The columns have the values that the timer keeps after
the row (YMXS, SPEC.md 1.7). If they differ between the first pass and the
loop, the tune is an error (6.5). The mapping of such a start is 0. Its
cut is as in 2(i).

The coarse bit is also 1 in these two cases, because a tick can then leave
out a period that YMXS requires (YMXS, SPEC.md 3.10.6):

- All rows of the cut have the same level, after the level part.
- Two levels of the source, different after the level part, are one level
  in the file.

**What if a row of the tune sets a register of the target?** Leave the
register unset while the source runs (rule 7). If copy from frame (3.1.7)
or the sync of a voice (1.12) later reads it, set it in that row, to the
last value that the tune structure has for it. After a deferred start that
waits, this is about the new source, from the next row on. A register of
the source before it stays in the file.

### 6.3 The padding

An *unset row* is one more frame, in which all register and effect
columns are unset. The effects go on. If the file has sync lengths, they
are those of the row before it (1.12.2, 5.1).

With k = 1 every table fits. With k = 2 or 4 there are two steps:

1. If the tune repeats and RR mod k ≠ 0, insert N = k - (RR mod k) unset
   rows before row RR. R and RR both increase by N.
2. If R mod k ≠ 0, add rows at the end. L is the length of the loop, R -
   RR, or 0 for a tune that plays once.
   - If L is 1 to 63, write the L rows of the loop again after the last
     row, until k divides the new R. T is the number of times that they
     are then in the table, the first one included, 2 or 4.
   - Otherwise add N = k - (R mod k) unset rows after the last row. R
     increases by N.

The writer reports each addition, with the R and RR from directly before
it. For N = 1 the message has `1 unset row`, for L = 1
`the loop's 1 row`, and for T = 2 `written twice`.

| Addition | Message |
|---|---|
| Before RR | `padded: N unset rows at row RR, before the repeat row, so the table packs at unit k` |
| Copies | `padded: the loop's L rows written T times, so the table packs at unit k` |
| At end | `padded: N unset rows at row R, so the table packs at unit k` |

Note: why is a short loop written again? One more frame would make a
loop of fewer than 64 rows more than a sixty-fourth longer, and that at
every pass. With the loop written again, its period stays the same.

### 6.4 The check

A tool can check a tune file that was made from a recording. It reads
the file, plays it by section 4, and compares the result with the
recording, after the padding (6.3).

1. Compare the frame rate, the number of rows, the repeat row and the
   number of sources. For each source that both sides have, compare the
   number of columns and rows, and if those are the same, the markers.
   These are the first seven rows of the table below. Report every
   difference, and stop here if there is one.
2. Play the default number of frames (7.4) by section 4. Stop after the
   frame in which the report reaches 20 lines. That frame is still
   reported completely.
3. An unset row of the padding must not write a register. Compare every
   other row with its frame in the recording, also in a loop that was
   written again. Compare effect 0, effect 1, R0 to R12 and then R13.

In what follows r is the row of the table and F the number of the frame
in the recording. All numbers are decimal.

A flag of the recording for effect 0 or 1 has a kind, a value, a target
register, a select and a count. The kinds are 1 (SID voice), 2
(digidrum), 3 (sinus SID) and 4 (sync buzzer). A flag of kind 3 does not
have a source, and neither does a digidrum that is not in the recording.
For any other flag, N is the number of a source of the file with the
rows and the repeat row of that kind and value. If source S is such a
source, N is S, and otherwise the first one. If the file does not have
one, N is 0.

A digidrum plays once, and the check needs the row at which it ends. It
starts at row r. J is the length of the source in rows, D the divisor of
the select in the flag, C the count and H the frame rate. counted(C) is
C, or 256 if C is 0 (1.9.1). The end is this row, in exact integer
arithmetic (YMXS, SPEC.md 6.4):

    r + (J × D × counted(C) × H + 153,600 + 2,457,599) / 2,457,600

The active interval of the drum is from row r to the row before this
end. It ends earlier at a row with the frame of the repeat row, where
every drum is cut (YMXS, doc/ym.md 7.4). It also ends at a flag with a
source of another kind, except a SID under a drum of the other effect
(below).

A recording marks only the start of a digidrum. If the flag is absent,
does not have a source, or is a SID under a drum of the other effect, an
active drum goes on, and S must not be 0. The exception is a row in which
the other effect runs on the register of the drum. The interval ends at
an S of 0, so a drum that stops too early is reported only at the first
row without it. While the drum goes on, a row must not start a source,
set bit 5 or 6 of the control, or change S, Rt, P or C.

For effect i, the played tune has source S on register Rt, with select P
and count C. The flag has N, Rt2, P2 and C2. K and V are the kind and
the value of S, and K2 and V2 those of the flag. In the message for a
missing source, K is the kind of the flag. If the flag is a SID, and the
other effect plays a drum on the same voice, effect i counts as off
(YMXS, doc/ym.md 7.3). S is then the active drum of effect i, or 0
without one. The rest of the flag is not compared.

The kind of a source of the file follows from its form: 2 if it plays
once, 4 if it repeats one row, and otherwise 1. Its value is row 0
without bit 7. For kind 2 it is the number of the first digidrum with
the same rows, or -1 if the recording does not have one.

For R0 to R12, V is the value of the played tune and W that of the
recording. V is -1 if a row has not set the register yet, or not since
the last effect on it. V and W are compared for the registers without an
effect. In R7, a voice v, 0 to 2, with a drum on its volume register
must have bits v and v + 3 set. So for each such voice, W is first ORed
with `$09` shifted left by v. For R13, both the value and whether it is
written are compared.

A writer can leave out registers through which the tune is not heard.
The comparison therefore has these exceptions.

- The tone of voice v is silent in a frame if bit v of W for R7 is 1, or
  if the recording has volume 0 for the voice and its volume register is
  without an effect. The two registers of its period are then compared
  only if the row sets them (YMXS, SPEC.md 6, rule 5).
- The noise is silent in a frame if, for each voice, bit v + 3 of W for
  R7 is 1 or the volume is 0 in the same way. R6 is then compared only if
  the row sets it.
- R11, R12 and R13 are heard only through a volume with the envelope.
  They are left out if columns 11 to 13, and bit 4 of columns 8 to 10,
  are 0 in every row.

| condition | reported as |
|---|---|
| File rate H ≠ recording rate P | `the frame rate is H, not P` |
| Table rows R ≠ padded frame count N (6.3) | `the table has R rows, not N` |
| Repeat RR ≠ padded repeat X | `the table repeats at RR, not X` |
| Source count N ≠ writer count M | `the file has N sources, not M` |
| Source N has C ≠ 1 columns or R ≠ W expected rows | `source N is C columns of R rows, not one of W` |
| Source N row R has bit 7 set before the last row | `source N row R is a marker` |
| Source N last row R has bit 7 clear | `source N row R is not the marker` |
| Unset padding row N writes Rn (0 to 12) | `N: a row that sets no column wrote Rn` |
| Unset padding row N writes R13 | `N: a row that sets no column wrote R13` |
| A SID flag on Rt, effect 1 - i playing a drum on Rt, and S ≠ 0 outside an active drum interval of effect i | `F: effect i runs source S under a drum on its voice` |
| Otherwise a flag with a source and S = 0 | `F: effect i runs no source where the dump flags kind K` |
| Otherwise a flag with a source, S nonzero and a different source, target, select or count | `F: effect i runs source S (kind K value V) on Rt at P/C, not source N (kind K2 value V2) on Rt2 at P2/C2` |
| Drum flag with a source, S nonzero, and no start on i or a start with bit 5 of the control clear | `F: the drum is not started` |
| Absent flag, a flag without a source, or a SID flag on Rt with effect 1 - i playing a drum on Rt, with S = 0 in an active drum interval of effect i, and effect 1 - i not on the register of that drum | `F: effect i runs no source, and its drum has not ended` |
| Absent flag, a flag without a source, or a SID flag on Rt2 with effect 1 - i playing a drum on Rt2, with S a drum in an active drum interval of effect i, and a row that starts a source on i, sets bit 5 or 6 of its control, or changes S, Rt, P or C | `F: effect i changes a drum that has not ended` |
| Absent flag or a flag without a source, with S ≠ 0 outside an active drum interval | `F: effect i runs source S where the dump flags no effect` |
| A row writes V to R8, R9 or R10 under an effect (rule 1) | `F: Rn's column is set to V while an effect runs on it` |
| Uncontrolled Rn (0 to 12), model V ≠ expected W | `F: Rn is V, not W` |
| R13 write differs in presence or value | `F: R13 written V, the dump writes W`, with `not written` for a row that leaves R13 and `does not write` for a frame that leaves it |

<a id="tune-check"></a>

**Tune file alone.** Without a recording, a tool can still check the
numbers in the columns. It goes through the rows, and in each row
through effects 0 to 3. For an effect it reports every condition of the
table that is true, in the order of the table. Mappings and cuts are
checked only if the file has those columns. For the last condition the
check follows, for each effect, the last source that was started with a
valid number, 1 to S, and the kept cut. A cut in a row with a stop, or
with a number that is not valid, does not change the kept cut. Copy from
frame has R = 1. In version 17 a pitch source is left out of that
condition, because it has cut 0 (1.11.1).

- r is the row, i the effect and N the value of the column. S, T and U
  are the numbers of sources, transformations and cuts in the file.
  Without an index the number is 0.
- Source s has R rows. Cut N is rows G to L.
- For the number 1 the message has `1 source`, `1 transformation`,
  `1 cut` or `1 row`.

| condition | reported as |
|---|---|
| Source N above S (rule 2(b)) | `r: effect i starts source N, and the file has S sources` |
| Stop with mapping set (rule 3(c)) | `r: effect i stops and sets its mapping column, and a stop leaves the mapping as it is` |
| Otherwise mapping N above T (rule 2(b)) | `r: effect i maps through transformation N, and the file has T transformations` |
| Stop with cut set (rule 3(c)) | `r: effect i stops and sets its cut column, and a stop leaves the cut as it is` |
| Otherwise cut N above U (rule 2(b)) | `r: effect i runs under cut N, and the file has U cuts` |
| Otherwise start source s or recut the last started source s, with kept cut N in 1 to U after the row and L ≥ R (rule 2(i)) | `r: effect i runs source s of R rows under cut N, rows G to L` |

**A tune with pitch targets.** From version 17 on the check also reports
the conditions of rule 7 (6.2). It begins with the pitch block, pair by
pair from pair 1, and with a source at the first pair that has it:

| condition | reported as |
|---|---|
| Source N has C ≠ 1 columns. The next six conditions are then left out. | `source N has C columns, and a pitch source has 1` |
| It has R rows, outside 2 to 64 | `source N has R rows, and a pitch source has 2 to 64` |
| It plays once | `source N plays once, and a pitch source repeats from row 0` |
| It repeats from row Q > 0 | `source N repeats from row Q, and a pitch source repeats from row 0` |
| Row R has bit 7 set, before the last row | `source N row R is a marker` |
| The last row R has bit 7 clear | `source N row R is not the marker` |
| Row R has a level V above the last one of the pair, which has L levels | `source N row R has level V, and its pair has L levels` |
| Pair P has bit 14 set and bit 15 clear (3.7.3) | `pair P has bit 14 set, and its bit 15 is 0` |
| Pair P has bit 13 set and bit 14 clear | `pair P has bit 13 set, and its bit 14 is 0` |
| For targets 31 to 33, detune D of pair P has a lower entry for level V than for level W = V - 1. Only the first such level of a detune is reported. | `detune D of pair P has a lower entry for level V than for level W, and the levels of a tone are in the order of their entries` |

Then come the rows. For each effect of a row these conditions come after
those of the first table, in this order:

| condition | reported as |
|---|---|
| Start of source N on target T, 31 to 34, without a pair for the effect and the source | `r: effect i starts source N on target T, and the pitch block does not have this pair` |
| Start of source N on target T, and the pair has target U | `r: effect i starts source N on target T, and its pair is for target U` |
| Version 17, and a deferred start of source N, on a pitch target or while a pitch source runs | `r: effect i defers the start of source N, and a start from or to a pitch source is immediate` |
| Start of source N at its frame without a place reset, after a start of source M, where only one of the two is on a pitch target | `r: effect i starts source N at the place of source M, and only one of the two is a pitch source` |
| The same, if a deferred start makes it uncertain which source ran last | `r: effect i can start source N at the place of source M, and only one of the two is a pitch source` |
| Start of pitch source N with the note unset | `r: effect i starts source N, and its note is unset` |
| Note set while pitch source N runs, and the list of its pair has L detunes, D or fewer | `r: effect i selects detune D, and the list of source N has L detunes` |
| Otherwise level V has an entry E outside 0 to K - 1. Only the first such level is reported. | `r: effect i selects entry E for level V, and the scale has K entries` |
| Otherwise the coarse bit is 0, and 1.14.3 requires 1 | `r: effect i sets its note with a coarse bit of 0, and REASON` |
| Note set on an effect that does not run a pitch source | `r: effect i sets its note, and it does not run a pitch source` |
| Note set while the start of row M from or to a pitch source can wait (6.2) | `r: effect i sets its note while the start of row M can still wait, and that start is from or to a pitch source` |
| Cut set in that time | `r: effect i sets its cut while the start of row M can still wait, and that start is from or to a pitch source` |
| Otherwise a cut that changes the rows of the running cut of source N, and the note is unset | `r: effect i changes the cut of source N, and its note is unset` |
| Start or recut of source N under a cut with fewer rows, and bit 15 of its pair is 0 | `r: effect i runs source N under a cut, and bit 15 of its pair is 0` |
| Deferred start from or to source N, and bit 15 of its pair is 0 | `r: effect i defers a start from or to source N, and bit 15 of its pair is 0` |
| Deferred start while source N can run, and bit 14 of its pair is 0 | `r: effect i defers a start while source N runs, and bit 14 of its pair is 0` |
| Deferred start of source N while it can run, and bit 13 of its pair is 0 | `r: effect i defers another start of source N, which runs, and bit 13 of its pair is 0` |
| Row that sets Rn, a register of the period of the pitch source that runs after the row | `r: Rn's column is set while effect i runs on it` |

- REASON is the first of these that applies: `it starts source N`, `it
  resets the place`, `it changes the cut`, `the coarse half of level V
  changes`, for the first row of the source with such a level, `source N
  has one level under cut K`, or `source N has one level`.
- The seven conditions from the note in a wait on are for version 18. The
  last four are about the flags of a pair, and each line of these comes
  once for an effect and a source.
- After a start with a wrong number or without the right pair, the lines
  about the note are left out until the next start or stop.
- If the claim list restores the timer in this row, the last condition
  is left out, and the effect has ended in the next row.
- In the row of a deferred start that waits, the registers of a period are
  those of the source before it. From the next row on they are those of
  the new one.
- The number 1 is in the message as `1 row`, `1 detune` or `1 entry`.

If the tune repeats, the check then goes through rows RR to R - 1 again
for the conditions of this table, with the values after row R - 1. It
reports each line that it has not reported before.

### 6.5 Errors of a writer

A tune that cannot be encoded is an error. The writer then reports one
line in place of the tune file. All numbers are decimal, and row N is a
row of the tune before the padding (6.3). A change counts only if its
timer is one of the tune. The number of cuts is the number of different
pairs (first, last), in starts on a part of a source and in all recuts,
also those to the whole table (3.5.1). On a timer whose last source is on
a pitch target, only a recut that changes its running cut counts.

- NAME is the name of the source, and TARGET the target of the start. A
  remap can apply to several possible targets, and each is checked in
  turn. TARGETS is their names, with `or` between them.
- Where a message is about the first pass and the loop, the values are
  those after row N in each. FIELD is `the target the timer keeps`,
  `the prescaler the timer keeps`, `the count the timer keeps` or
  `the transformation the timer keeps for Rn`, with the last register of
  the target.
- A and B in that message are the values that the tune needs, in the
  first pass and in the loop. Each is the name of a target, `divisor D`
  or a number.

| condition | reported as |
|---|---|
| N > 127 sources in the file (2.2.2, 3.1.5) | `the tune runs N sources, and a source column numbers 127` |
| N > 127 transformations selected for registers, and at least one mapped start or mapping change (3.4.1, 1.10.1, 3.3.5) | `the tune maps through N transformations, and a mapping column numbers 127` |
| N > 127 distinct numbered cuts among partial starts and cut changes (1.11.1, 3.5.1) | `the tune cuts through N cuts, and a cut column numbers 127` |
| Sync start under a partial cut, or a cut change where the effect can run on a sync target, also in the loop (rule 2(k)) | `row N: TARGET runs under a cut, which this version leaves to a later one (SPEC.md section 8)` |
| Deferred sync start (rule 2(k)) | `row N: TARGET starts deferred, which this version leaves to a later one (SPEC.md section 8)` |
| Count C outside 0 to 255 (1.9.1) | `row N: a count of C, and the count column reaches 0 to 255` |
| Start or remap transforms value I before last value J. Report the first such I per possible target (1.10.1). | `row N: the mapping maps value I of TARGET, and a mapping column maps its value J alone` |
| Start or remap transforms a sync target (rule 2(k)) | `row N: the mapping maps TARGET through a transformation, which this version leaves to a later one (SPEC.md section 8)` |
| Timer X starts `syncVoiceA`, `syncVoiceB` or `syncVoiceC` (28 to 30, rule 2(k)) | `row N: Timer X starts on TARGET, and the player has no routine for targets 28 to 30` |
| Start writes control with retained divisors D ≠ E across passes (rule 2(l)) | `row N: Timer X starts at the prescaler the timer keeps, divisor D in the first pass and E in the loop, and the control column of a row has one select` |
| Start omits FIELD and playback differs from required A or B on either pass (rule 2(l)) | `row N: Timer X starts with FIELD, A in the first pass and B in the loop, and the player keeps another where the row leaves its column unset` |
| Row N syncs voice V, or the tune has an effect on its sync target, with lengths A ≠ B across passes (1.12.2) | `row N: voice V has a sync length of A in the first pass and of B in the loop, and a row has one sync length column a voice` |
| Remap while a deferred start can be pending, with unequal parts for the last registers of the possible targets, or a part for only one of them (rule 2(g)) | `row N: Timer X changes the parts of an effect on TARGETS to other parts for their last values, and a mapping column is one number a row` |
| Remap that changes the part of at least one target, where the targets of the two passes need unequal numbers (rule 2(g)) | The same message |
| Rate change writes control on a timer idle on only one pass (rule 4(e)) | `row N: Timer X changes the rate of an effect that runs in one pass and is idle in the other, and a select written to an idle timer starts it` |
| Otherwise rate change writes control with prescaler omitted and select open (rule 4(e)) | `row N: Timer X changes the effect at the prescaler it counts at, which the rows leave open, and the control column of a row has one select` |
| Otherwise rate change sets `timerReset` with count omitted and kept count open (rule 4(e)) | `row N: Timer X changes the effect with timerReset at the count it counts at, which the rows leave open, and bit 6 of the control column writes the kept count` |
| Targets of a source of two or three columns require different marker columns A and B (rule 2(d)) | `the source NAME runs on targets that mark column A and column B, and a source has one marker column (SPEC.md rule 2(d))` |
| Shared `setR7` source with another TARGET (2.1.2, rule 2(f)) | `the source NAME runs on setR7 and on TARGET, and every row of a source on setR7 has bits 7 and 6 set (SPEC.md rule 2(f))` |
| Marker column C, row R, value V > 127 (3.2.1) | `the source NAME has the value V in row R of column C, and bit 7 of the marker's column is the marker` |
| Transformed `setR7` key K > 63 at row R (rule 2(f)) | `the source NAME has the key K in row R on setR7, and a key on setR7 is 0 to 63` |
| Column C, row R, value V > 255 (3.2.1) | `the source NAME has the value V in row R of column C, and a column is one byte` |
| A numbered cut F to L of N > 65,535 rows (8) | `the tune cuts rows F to L, N rows, and a cut is 65535 rows at most` |
| A source of C = 2 or 3 columns and N > 65,534 rows (3.1.3, 8) | `the source NAME has C columns and N rows, and such a source is 65534 rows at most` |
| A counted source of N > 65,535 rows (3.1.6, 8) | `the source NAME fills its byte and has N rows, and such a source is 65535 rows at most` |
| N > 65,535 entries of the claim list (3.6) | `the tune claims and restores a timer N times, and a claim list has 65535 entries` |
| Rate H outside 1 to 65,535 at offset 6 (3.3) | `a frame rate of H, and the frame rate is a word, 1 to 65535` |
| R > 1,048,768, padding included (3.3.3) | `the table is R rows, and a tune's table is 1048768 at most (SPEC.md 3.3.3)` |

A tune with a start on a pitch target, 31 to 34, can have the errors of
the table below. A *pitch source* is the source of such a start. A row of
the file has one value for the first pass and for the loop, so a row that
needs another one in each pass is an error. After a deferred start the
source before it can still run, for as long as the start can wait (6.2,
rule 7(d)).

- TARGET is the target that the message is about, and OTHER the second
  one in it. In the message about two sources OTHER is the name of the
  second source.
- A and B are the values of the timer in the first pass and in the loop.
  A part is 0 for the identity, or the number of a transformation.
- In the message about two levels, L and M, A and B are the names of the
  detunes D and E. After the name of a detune with a level part P comes
  `, through transformation P, NAME`, with the name of P. These numbers
  are those of the tune structure.
- VALUE is `note`, `detune`, `level part`, `shape part` or `cut`.

| condition | reported as |
|---|---|
| Start without a target, on a timer that keeps a pitch target in one pass and another target in the other | `row N: Timer X starts on the target the timer keeps, TARGET in the first pass and OTHER in the loop, and a start on a pitch target has one target` |
| Pitch source that runs while Timer Y writes a register Rn of its period (rule 7(i)), with a source that repeats, with copy from frame, or with a start in row N. A deferred start counts only on a pitch target, from the end of its wait on. In its row the source before it counts otherwise. | `row N: Timer X plays on TARGET while Timer Y runs on OTHER, and both write Rn, which this version leaves to a later one (SPEC.md section 8)` |
| Pitch source that plays once (3.7) | `the source NAME runs on TARGET and plays once, and a source there repeats from row 0` |
| Pitch source that repeats from row R > 0 (3.7) | `the source NAME runs on TARGET and repeats from row R, and a source there repeats from row 0` |
| Pitch source of N > 64 rows (3.7) | `the source NAME runs on TARGET and has N rows, and a source there is 64 rows at most` |
| Source on `pitchBuzzer` with N > 8 levels in the file (3.7) | `the source NAME runs on TARGET with N levels, and a source there has 8 levels at most` |
| Start without `placeReset`, where either this source or one that can have run last on the timer is a pitch source, and the other one is not. It is correct for a deferred start after a source that repeats (4.8). | `row N: Timer X starts on TARGET without placeReset after a source on OTHER, and a start between a pitch target and another one needs placeReset` |
| Start of a pitch source of two rows or more without `placeReset`, where the last source of the timer has one row in one pass, and more in the other | `row N: Timer X starts on TARGET without placeReset, in one pass after the source NAME of one row and in the other after a longer one, and a source of one row has two in the file` |
| Start without `placeReset` after the pitch source NAME of one row, where a longer source can also have run last in that pass, or where the start waits for its switch and can begin at another row than the first one of its cut (4.8) | `row N: Timer X starts on TARGET without placeReset after the source NAME of one row, and a source of one row has two in the file` |
| Change of the note or the detune, where a pitch source runs in one pass alone (1.14) | `row N: Timer X changes the note or the detune of a source on TARGET that runs in one pass alone, and a row of the file does so in both or in neither` |
| The same for the level part, if it maps a level of the source to another one than before | `row N: Timer X changes the level part of a source on TARGET that runs in one pass alone, and a row of the file does so in both or in neither` |
| Row that sets the note and the detune of a pitch source (6.2), after which the kept note is A in the first pass and B in the loop (1.14) | `row N: Timer X plays at the note the timer keeps, A in the first pass and B in the loop, and a row has one for both: set the note and the detune in this row` |
| The same for the kept detune | `row N: Timer X plays at the detune the timer keeps, A in the first pass and B in the loop, and a row has one for both: set the note and the detune in this row` |
| The same for the kept level part, if one source runs in both passes and the two parts select other entries for one of its levels | `row N: Timer X plays through the level part the timer keeps, A in the first pass and B in the loop, and a row has one for both: set the level part in this row` |
| Start on `pitchBuzzer`, after which the timer keeps shape part A in the first pass and B in the loop, and the two make other shapes for a row of the source | `row N: Timer X plays through the shape part the timer keeps, A in the first pass and B in the loop, and a row has one for both: set the shape part in this row` |
| Change of the shape part that makes other shapes for a source on `pitchBuzzer` in one pass, where the other pass does not run this source | `row N: Timer X changes the shape part of an effect that is on a pitch target in one pass alone, and a row of the file does so in both or in neither` |
| The same in both passes, where each runs another source | `row N: Timer X changes the shape part of the source NAME in the first pass and of OTHER in the loop, and a row of the file starts one source` |
| Change that sets another VALUE for a source that can run, while the deferred start of row M can wait (6.2, rule 7(d)), and one of the sources before and after the switch is a pitch source. A part counts only if it changes a level or a shape of the source. | `row N: Timer X changes the VALUE while the start of row M can still wait, and a row changes the note, the detune, a part or the cut of a source on a pitch target before such a start or after its switch` |
| Change of the mapping of an effect on another target, where the last source of the timer is a pitch source in the other pass | `row N: Timer X changes the mapping of an effect that is on a pitch target in one pass alone, and a row of the file does so in both or in neither` |
| The same for a change of the cut, or a change to another cut for a pitch source that runs in one pass alone | `row N: Timer X changes the cut of an effect that is on a pitch target in one pass alone, and a row of the file does so in both or in neither` |
| Row that sets a register of TARGET, where the pitch source runs in one pass alone. A deferred start that waits counts from the next row on. | `row N: the row sets Rn while Timer X plays on TARGET in one pass alone, and a row of the file does so in both or in neither` |
| Row that syncs voice V, where a pitch source runs on its period in one pass alone | `row N: the row syncs voice V while Timer X plays on TARGET in one pass alone, and a row of the file does so in both or in neither` |
| Deferred start of copy from frame on a register Rn of the pitch source before it, if the file has left out the last row that sets Rn (rule 7) | `row N: copy from frame starts deferred and reads Rn, whose value the file leaves out because a source on a pitch target runs on it until the switch` |
| Otherwise copy from frame or a frame sync reads Rn, and the file has left out the last row that sets it. The writer then sets Rn in row N. That is an error if the value differs between the passes, if only one pass reads it in this row, if another effect runs on Rn, if a pitch source can run on Rn until a switch, or if the copy is deferred. | `row N: copy from frame or a sync reads Rn, whose value the file leaves out because a source on a pitch target ran on it: set Rn in this row` |
| Source on `pitchToneA`, `pitchToneB` or `pitchToneC`, with two levels in another order in two of its detunes, each through its level part (3.7) | `the source NAME runs on TARGET with detune D, A, where level L is below level M, and with detune E, B, where it is above it, and the player has one order for the levels of a source` |
| Pitch source with more than 256 different detunes in the file (3.7) | `the source NAME runs on TARGET with more than 256 detunes, and the number of a detune is one byte` |
| Pitch block of N > 65,535 bytes (3.7) | `the pitch block of the tune is N bytes, and a pitch block is 65535 bytes at most` |
| Detune that begins N > 32,767 bytes after the first byte of its list (3.7) | `the pitch block of the tune has a detune N bytes after the start of its list, and a list reaches 32767 bytes` |

---

## 7. What a reader reports

### 7.1 The record

A reader plays the tune file (3.3) by section 4 and writes a *record* of
it: the registers that each frame writes, and the columns of the effects
(R2.4). Ticks are not in the record. Neither are the writes of a sync at
a start (4.3 step 7, YMXS, SPEC.md 7.1) and the period that a frame
writes for a pitch source (4.3.3). The values of R11 to R13 that 4.3
writes are in the record with the other registers of the row. To compare
two readers, compare their records.

The first line is about the tune, and each line after it about one
frame. A line is one JSON object in US-ASCII, with an LF (byte 10) at
the end, also after the last. The keys are in the order of this section.
Numbers are decimal integers, flags are `true` or `false`, and a line
does not have spaces (YMXS, SPEC.md 7.2).

### 7.2 The first line

The first line begins with `{"rate":H,"effects":E,"sources":[...]}`. H
is the frame rate, and E the effects byte, at offset 8, as an unsigned
number (3.3).

| Version | E |
|---|---|
| 7 to 9 | 0 to 31 |
| 10 | 32 to 63 (bits 7 and 6 clear) |
| 11 | 64 to 127 (bit 7 clear) |
| 12 | 128 to 255 |
| 13 to 18 | 0 to 255 |

`sources` has the sources from number 1 on, without copy from frame
(3.1.7), and is `[]` if there are none. A source is
`{"rows":[...],"repeat":RR}`.

- `rows` has C × R bytes, 0 to 255: the columns of row 0, then those of
  row 1, and so on. The columns are in the order of the table (3.1.2),
  which is not always the order in which a tick writes them (2.1.1). A
  byte with a marker is there as it is in the file, also if bit 7 comes
  too early (3.2.1, 6.4). Whether a source is marked or counted, bit 31
  of the index, is not in the record (3.1.1).
- `repeat` is the RR of the DTX1 table (3.1.4). For a source that plays
  once it is therefore R, where a YMXS record has `null` (YMXS, SPEC.md
  7.3).

After `sources` come these fields, in this order. The bits are those of
E (3.3). `scales` has the tone scale and then the buzzer scale, and the
other arrays have the order of the file.

| When | Key | Array |
|---|---|---|
| Bit 5 set | `transformations` | Each transformation is an array of all entries, 0 to 255, starting at key 0 (3.4). |
| Bit 6 set | `cuts` | Each cut is `{"first":F,"last":L}` (3.5). |
| From version 17 on | `scales` | Each scale is `{"period":P,"entries":K,"octave":S}`, with the three fields of the file (3.7.2). |
| From version 17 on | `pairs` | Each pair is `{"effect":i,"source":s,"target":t,"detunes":[...]}` (3.7.3). A detune of its list is an array of the entries from the note for levels 0 to N - 1 (3.7.4). The flags of a pair are not in the record. |

### 7.3 A frame's entry

The line of a frame is `{"result":0,"w":{...},"e":{...}}`. Between `w`
and `e` come the optional fields below, in the order of their table, if
they are not empty. For example, a row with a sync, but without the
other fields, has `{"result":0,"w":{...},"s":[...],"e":{...}}`.

**Registers.** `w` has every register whose column is set. That includes
a register on which an effect runs (6.1, rule 1(a)), and one that the
ticks write because of copy from frame (4.4). A register whose column is
unset is left out (1.1.1), and if that is all of them, `w` is `{}`. The
keys `"0"` to `"13"` are in the order of the numbers, so `"2"` comes
before `"10"`.

For the columns of 1.1.2 the value is the whole byte. For the others it
is only the bits of the register, as in 4.4. R7 is 0 to 63, without the
bits for the ports (1.4.2).

**Optional fields.** Voices are `"A"`, `"B"` and `"C"`, in that order.
Effects are the numbers 0 to 3, in ascending order. The bits from
version 16 on are those of the word at offset 10.

| Field | When available | Contents |
|---|---|---|
| `s` | Versions 13 to 15, or from 16 on with bit 15 set | Array of voices with coarse bit 5 set (1.12.1), including syncs left to effects (4.4.1) |
| `even` | Version 14 | Array of voices with coarse bit 4 set (1.12.2) |
| `lengths` | Version 15, or from 16 on with bits 15 and 14 set | Object keyed by voice for lengths above 1, with values 2 to 16 (1.12.2) |
| `claims` | From version 16 on | Array of effects claimed before the frame, at init for frame 0 or at the end of the preceding call (3.6) |
| `restores` | From version 16 on | Array of effects restored at the end of this call (3.6) |

**Effects.** `e` has every effect of which the row sets a column: the
target, the source, the control, the count, the mapping, the cut or the
note. This does not depend on the effects byte (1.1.3, 4.2). The keys
`"0"` to `"3"` are in ascending order. If there are none, `e` is `{}`.

Each effect is one object with these keys, in this order. From version
10 on it has `mapping`, and from version 11 on `cut`, also if the file
does not have those columns. From version 17 on it has the last three
too.

    {"target":t,"source":s,"select":p,"count":c,"timer":b,"place":b,"deferred":b,"mapping":m,"cut":u,"note":n,"detune":d,"coarse":b}

The numbers are the kept values after the row, and are 0 at first. An
unset column leaves its value as it was. A deferred start changes these
values in the row it is in, although the timer changes only at the
switch.

| Key | Value |
|---|---|
| `target` | 0 to 127 (4.3 step 2) |
| `source` | Last set number, 0 to 127. Source stop sets 0 (1.8.3). Control stop (4.3 step 1) and final play-once tick preserve it. |
| `select` | 0 to 7 (4.3 step 5), retained on stop |
| `count` | 0 to 255 (4.3 step 4), retained on stop |
| `timer` | Control bit 6 (1.9.2) |
| `place` | Control bit 5 |
| `deferred` | Control bit 3 |
| `mapping` | 0 to 127 (1.10.3), 0 with E bit 5 clear |
| `cut` | 0 to 127 (1.11.3), 0 with E bit 6 clear |
| `note` | 0 to 16,383 (1.14.2) |
| `detune` | Number in the list of the source, 0 to 255 (1.14.2) |
| `coarse` | Coarse bit (1.14.3) |

The four flags are those of this row alone. If the control is unset the
first three are `false`, and if the note is unset `coarse` is. The first
frame after the end of the tune is `{"result":-1}` (4.6).

### 7.4 The length

If the file has an error (3.3.4), the record is empty, 0 bytes, and the
line of the error goes to a separate stream. Otherwise the record is the
first line and then at most F frames, from frame 0. It ends after
`{"result":-1}`.

If F is not supplied, it is R + (R - RR) for a tune that repeats, which
is one pass and one loop, and R + 1 for one that plays once (3.3). For
the same file and the same F, the records of all readers are the same,
byte for byte.

### 7.5 The example

`doc/conformance/tunes/plays-once.ymxr` has four rows at 50 Hz, plays
once (RR = R) and does not have sources. The default F is 5, so that the
record includes the call after the end (7.4).

    {"rate":50,"effects":0,"sources":[]}
    {"result":0,"w":{"0":163,"1":2,"7":56,"8":15,"9":0,"10":0},"e":{}}
    {"result":0,"w":{"6":28,"7":49,"8":12},"e":{}}
    {"result":0,"w":{"6":12,"8":13},"e":{}}
    {"result":0,"w":{"0":89,"7":56,"8":15},"e":{}}
    {"result":-1}

The tune never uses the envelope, so R11, R12 and R13 are unset in every
row. A row also leaves the period of a silent tone or noise unset (YMXS,
SPEC.md 6, rule 5). Voices B and C have volume 0, so R2 to R5 are never
set. In rows 1 and 2 voice A has only noise, so they set R6 and leave R0
and R1 unset.

Row 0 of `doc/conformance/tunes/retune.ymxr` sets R11 and R12 to 0.
Their bytes are 0, and bits 6 and 5 of column 13 mark both zeros. The
set bit of that column is 0 (1.6). The line of the frame therefore has
`"11":0,"12":0`, but not R13. Column 15 is `$80`, which stops effect 0.

    {"result":0,"w":{"0":64,"1":1,"2":48,"3":2,"4":32,"5":3,"7":56,"8":12,"9":12,"10":11,"11":0,"12":0},"e":{"0":{"target":0,"source":0,"select":0,"count":0,"timer":false,"place":false,"deferred":false}}}

An effect starts in frame 8 of the same file. Columns 14 to 17 are
`$8D`, `$81`, `$E5` and `$3C`: source 1 on `setR13`, with select 5,
count 60 and both resets. The row also sets columns 0, 2, 4, 10 and 11.

    {"result":0,"w":{"0":72,"2":56,"4":40,"10":10,"11":24},"e":{"0":{"target":13,"source":1,"select":5,"count":60,"timer":true,"place":true,"deferred":false}}}

<a id="square-example"></a>

Note: this is the example of [YMXS 7.6][square] as a tune file, with all
unused bits at 0. Timer A is effect 0. The effect has the identity and
the whole table, so the file does not need columns for mappings and
cuts, and is version 9. The source is the bytes 13 and 128. The second
is the value 0 with the marker of the end (3.2.1), which is also in the
record (7.2). The register writes are the same as in the YMXS example.

[square]: https://github.com/odipar/YMXS/blob/main/doc/SPEC.md#square-example

| Row | Columns 14 to 17 (hex) | Effect 0 in the record (7.3) |
|---|---|---|
| 0 | `88 81 E4 3C` | Target 8, source 1, select 4 (divisor 50), count 60, both resets set. |
| 1 | `00 00 00 3D` | Only count changes, to 61. Retain select 4. Both resets clear. |
| 2 | `00 00 00 00` | Omit the effect. Playback continues. |
| 3 | `00 80 00 00` | Stop. Report source 0, target 8, select 4 and count 61. |

### 7.6 The conformance kit

The [conformance kit](conformance/TASK.md) has tune files to test a
reader with. Make the record of each with the default F of 7.4. Its
length in bytes and its SHA256 must be those in `MANIFEST.txt`. The
record of `wrong-version.ymxr` is empty.

---

## 8. What a later version defines

These cases are reserved: this version does not define what a player
does with them, and a later one can. The missing numbers were cases that
are now defined, 8.1 and 8.3 in 3.3.4, 8.4 in 1.8.4, 8.6 in 4.2.1 and
5.2.1, and 8.9 in 2.1.5 and 3.1.7.

**8.2** Targets 28 to 30 and 35 to 127, and before version 17 also 31 to
34 (2.1).

**8.5** Unassigned bits and values

| Field | Unassigned |
|---|---|
| Control (1.9.2) | Select 0 |
| Coarse (1.2.2) | Bit 4 except in version 14 |
| Coarse (1.2.2) | Bit 5 before version 13, and from version 16 on with bit 15 clear in the word at 10 |
| Sync length (1.12.2) | Bits 7 to 4 |
| Columns 6, 8, 9 and 10 | Bits 6 and 5 |
| Column 7 | Bit 6 |
| Column 13 | Bit 4 |
| Source (3.3) | Number above S |
| Mapping (3.4) | Number above T |
| Cut (3.5) | Number above U |
| Transformation key (2.1.5) | Key above the last key |
| Level (2.1.6) | Level above the last level of the pair |
| Note (1.14) | Entry of a level that is not in the scale |
| Note at a start on a pitch target (1.14) | Unset |
| Detune (1.14) | Number that is not in the list of the source |
| Note in a row that changes the rows of the running cut of a pitch source (1.11.1) | Unset, or with a coarse bit of 0 |
| Note and cut while a deferred start from or to a pitch source waits (4.8) | Set |

**8.7** Transforming any value before the last (1.10.1).

**8.8** More than 65,535 rows per cut (1.11) or counted source
(3.1), or more than 65,534 per two- or three-column source (3.1.3).

**8.10** Transformed, cut (1 to 127) or deferred sync targets
25 to 27. Step 7 of 4.3 at a pending switch (2.1, 4.8, rule 2(k)).

**8.11** These uses of a pitch source (rule 7):

- A repeat from another row than row 0, or a source that plays once.
- More than 64 rows.
- In version 17 a cut from 1 to 127, and a deferred start on a pitch
  target or while a pitch source runs.
- A start without a place reset between a pitch target and another
  target, unless it waits for its switch (rule 7(g)).
- A second effect on the registers of its period.
