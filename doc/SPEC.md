# The YMXR format

YMXR encodes YMXS tune data (YMXS, SPEC.md 1) as DTX tables for playback
on the Atari ST's YM2149 and MC68901, in a tune file of version 9, 10 for
a tune that maps a value, 11 for a tune that cuts a source, 12 for a tune
that copies from frame, 13 for a tune that syncs a voice, 15 for a tune
with a sync length above 1, or 16 for a tune with a claim list (3.3.5,
3.6). This document defines columns (1), target, source and timer maps
(2), file layout and the claim list (3), frames (4), ticks (5), writer
rules and checks (6), reader output (7), and later versions (8).

A tune's table is a DTX table (DTX, SPEC.md 1) of one width (R1.1), a
byte, the width of a register: 41 columns of the 128 R3.4 allows, each one
byte, so a row is 41 bytes, in version 15 for a tune that maps a value and
cuts a source; 38 in version 11 for a tune that maps a value; 34 in
version 10 and in version 11 for a tune that maps none; and columns 0 to
29, a row of 30 bytes, in versions 7 to 9. In versions 12 to 15 a row is
30 bytes and 4 more for each of the mapping and the cut columns the tune
uses, and in version 15 3 more, the sync length columns (3.3.5); a row of
version 16 is one of version 13, or of version 15 where the header marks
the sync length columns, and 1 byte more where the header marks the bar
column (1.13, 3.3.5). YMXS, SPEC.md 2 to 6 define what each register
reaches, what a target, a source and a rate are, what a frame and a tick
do with them, and the rules of the structure; this document defines the
encoding of each and cites the rest.

**Conventions.** A clause is cited by number, 4.3 or 1.1.2, and a step
within one as 4.3 step 2; a rule of section 6 as rule 1 and a condition
of one as rule 1(a); a clause of YMXS's SPEC.md as (YMXS, SPEC.md 3.4)
and a section of DTX's as (DTX, SPEC.md 1). `Note:` begins an
informative sentence. A range includes both ends. `$` prefixes a
hexadecimal figure. The bits of a byte are numbered 7 to 0, bit 7 the
most significant, and a bit is 1 or 0. A field of more than one byte is
most significant byte first. An offset counts bytes from the first byte
of the file, and an offset *on a long* is a multiple of 4. A row *sets*
a column where the column is set as 1.1 defines, and otherwise leaves it
*unset*. In a reported text, `Rn` is a register and each other capital
letter a decimal figure defined beside the text.

**Roles.** A player performs sections 4 and 5 on the two chips. A reader
reads a tune file (3.3) and performs section 4 with every register write
and every effect column recorded in a frame's entry (7.3) in place of the
chips (R2.4). A writer produces a tune file, satisfying the rules of
section 6, from a structure free of the errors of YMXS, SPEC.md 1.11. A
check reads a tune file, alone or beside the recording it encodes, and
reports the lines of 6.4. The host calls the player once a frame at the
frame rate (3.3), and owns every timer outside the tune's and every
register outside R0 to R13. [BINARIES.md](BINARIES.md) 1 defines the bound
tune a player reads, and [tools.md](tools.md) 15 the player's three calls.

**Terms.** A *frame* is one call of the player (4.2); a *tick* one
interrupt of a timer (5.1); a *row* one step of a table. The *MFP* is the
MC68901. An *effect* is one of the four groups of columns 14 to 29 (1.8),
with column 30 + i, its *mapping column*, in version 10 (1.10), and in
version 11 its *cut column* and, where the tune maps a value, its mapping
column (1.11), and *effect i* runs on the timer 2.3 assigns it. A *start*
is a row setting an effect's source column to 1 to 127, a *stop* a row
setting it to 0 (1.8.3), a *remap* a row setting its mapping column and
leaving its source column unset (1.10.2), and a *recut* a row setting its
cut column and leaving its source column unset (1.11.2). The *kept*
target, select and count of an effect are the values the player keeps of
the last row that set each (R4.6), 1.10.3 defines the *kept mapping*, and
1.11.3 the *kept cut* and the *running cut*. A *transformation*, an
*entry*, a *key* and the *last key* of one, the *identity* and a *mapping*
are as YMXS defines them (YMXS, SPEC.md 3.6), and so are a *cut* and the
*whole table* (YMXS, SPEC.md 3.7.1), and *copy from frame* and the *frame
value* of a register (YMXS, SPEC.md 3.8), whose encoding is 3.1.7. The
*place* of a timer is the row of its source the next tick reads (YMXS,
SPEC.md 3.4.2). A *recording* is the frames a writer produces a tune from:
each frame the values of R0 to R12, R13 present or absent, and a flag on
effect 0 and on effect 1, present or absent (6.4). Section 3.2 defines the
*marker*, 3.1 the *source index* and an *index entry*, 3.5 the *cut
index*, 6.3 an *unset row*, 2.3 *stopping*, *claiming*, *releasing*,
*keeping* and *restoring* a timer, 3.6 the *claim list* and an *explicit*
and an *implicit* timer, and 4.1.1 a row that *runs* an effect.

---

## 1. The columns

Columns 0 to 13 reach R0 to R13, one a register, in the chip's numbering;
columns 14 to 29 are the four effects, four columns each, effect i at
columns 14 + 4i to 17 + 4i; in version 10, columns 30 to 33 are the
mappings of the four effects, effect i's at column 30 + i (1.10); in
version 11, the mapping columns at 30 to 33 where the tune maps a value,
and after them the cuts of the four effects, effect i's at column 30 + i,
or 34 + i after the mapping columns (1.11); in versions 12 to 15 the same
groups where the tune uses them; in version 15 the sync length columns of
the three voices after them (1.12.2, 3.3.5); and in version 16 the bar
column after every other column, where the header marks it (1.13). A
writer writes 0 to a bit this section leaves unassigned, a player leaves
it unread, and a later version assigns it (R6.2, section 8).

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
| 30 | effect 0 mapping, in version 10, and in version 11 where the tune maps a value (1.10) |
| 31 | effect 1 mapping |
| 32 | effect 2 mapping |
| 33 | effect 3 mapping |
| 34 to 37 | effect 0 to 3 cut, in version 11 where the tune maps a value, and at 30 to 33 where it maps none (1.11) |
| 38 | voice A sync length, in version 15 where the tune maps a value and cuts a source, and at 30 or 34 where it uses fewer of those groups (1.12.2) |
| 39 | voice B sync length |
| 40 | voice C sync length |
| C - 1 | the bar, in version 16 where bit 13 of the word at 10 is 1, C the table's column count (1.13) |

### 1.1 The set bit

**1.1.1** Every column other than the nine of 1.1.2, the sync length
columns of 1.12.2 and the bar column of 1.13 has a set bit, bit 7 (R3.6).
Where it is 1 the row sets the column, and a player reads bits 6 to 0 as
the column's clause defines. Where it is 0 the row leaves the column unset,
and a player leaves bits 6 to 0 unread, other than a bit 1.1.2 or 1.12 has
a player read on every row, which 1.1.4 reads; a writer may write any value
to those bits, other than a bit 1.1.2 assigns and a bit this section leaves
unassigned. A row may set a column to the value the register already has.

**1.1.2** Nine columns fill their byte with their value: 0, 2, 4, 11, 12,
17, 21, 25 and 29. Each reserves the value 0 for a row that leaves it
unset (R3.7), and a bit of a column beside it marks its 0 as a value:

| column | its 0 is a value where | a player reads that bit |
|---|---|---|
| 0 | bit 6 of column 1 is 1 | on every row |
| 2 | bit 6 of column 3 is 1 | on every row |
| 4 | bit 6 of column 5 is 1 | on every row |
| 11 | bit 6 of column 13 is 1 | on every row |
| 12 | bit 5 of column 13 is 1 | on every row |
| 17 | bit 4 of column 16 is 1 | where the row sets column 16 |
| 21 | bit 4 of column 20 is 1 | where the row sets column 20 |
| 25 | bit 4 of column 24 is 1 | where the row sets column 24 |
| 29 | bit 4 of column 28 is 1 | where the row sets column 28 |

The bit marks a 0 alone: a byte other than 0 is the column's value with
that bit at 1 and at 0 (1.1.3).

**1.1.3** A player reads such a column and the bit beside it together,
and writes the column's register where the row sets the column (4.3,
4.4):

| the column | the bit | the row |
|---|---|---|
| other than 0 | 0 or 1 | sets the column, whose value is the byte |
| 0 | 0 | leaves the column unset |
| 0 | 1 | sets the column to 0 |

**1.1.4** A player reads a marking bit where 1.1.2's table has it and as
its third column has: bit 6 of a coarse column and bits 6 and 5 of column
13 on every row, the set bit of the column 1 or 0, so a row may set a fine
column to 0 and leave the coarse column unset (1.2), or mark a period byte
0 and leave R13 as it is (1.6); bit 4 of a control column where the row
sets that column; in versions 13 to 15 bit 5 of a coarse column on every
row, the sync of 1.12; and in version 14 bit 4 of a coarse column on every
row, the sync length of 1.12.2. Where a row leaves a control column unset,
a count column of 0 is unset (1.9). Every other bit of a column is part of
its value, read where the row sets the column.

### 1.2 Tone period

**1.2.1** Two columns a voice: a fine column, 0, 2 or 4, and a coarse
column, 1, 3 or 5. The fine column is bits 7 to 0 of the twelve-bit
period, the byte written to R0, R2 or R4; it fills its byte, and bit 6
of the coarse column marks its 0 as a value (1.1.2).

**1.2.2** The coarse column:

| bit | meaning |
|---|---|
| 7 | the set bit |
| 6 | the fine column's 0 is a value (1.1.2) |
| 5 | in versions 13 to 15, the row syncs the voice (1.12); unassigned, 0, in every other version |
| 4 | in version 14, the voice's sync length is 2 (1.12.2); unassigned, 0, in every other version |
| 3 to 0 | bits 11 to 8 of the period, which reach R1, R3 or R5 |

**1.2.3** A row sets either column of a pair alone, or both (YMXS, SPEC.md
2.2). A player reads bit 6 on every row, in versions 13 to 15 bit 5, and
in version 14 bit 4 (1.1.4).

### 1.3 Volume

**1.3.1** Columns 8, 9 and 10, one a voice:

| bit | meaning |
|---|---|
| 7 | the set bit |
| 6, 5 | unassigned, 0 |
| 4 to 0 | the value, which reaches R8, R9 or R10 (YMXS, SPEC.md 2.3) |

**1.3.2** While an effect runs on the register, every row leaves the
column unset, and the row that stops the effect may set it (rule 1). The
rows set the column while copy from frame runs on the register (rule
1(e)), and the ticks write it (4.4).

### 1.4 Mixing

**1.4.1** Column 7:

| bit | meaning |
|---|---|
| 7 | the set bit |
| 6 | unassigned, 0 |
| 5 to 0 | the value, bits 5 to 0 of R7 (YMXS, SPEC.md 2.4) |

**1.4.2** Bits 7 and 6 of R7 are the directions of the two I/O ports
(YMXS, SPEC.md 2.4, 8.7). A player writes both as 1 on every write of R7 a
row makes (4.4 step 5), the directions of an Atari ST; a reader reports
bits 5 to 0 (7.3). A tick of a counted source on `setR7` writes bits 7 and
6 of each row as the row has them (2.1.5, 5.1), so the two bits are in the
source, where a writer sets them (rule 2(f)).

### 1.5 Noise period

**1.5.1** Column 6:

| bit | meaning |
|---|---|
| 7 | the set bit |
| 6, 5 | unassigned, 0 |
| 4 to 0 | the value, which reaches R6 |

### 1.6 Envelope shape

**1.6.1** Column 13:

| bit | meaning |
|---|---|
| 7 | the set bit |
| 6 | column 11's 0 is a value (1.7) |
| 5 | column 12's 0 is a value (1.7) |
| 4 | unassigned, 0 |
| 3 to 0 | the shape, which reaches R13 |

**1.6.2** A row that sets this column writes R13, and every write of R13
restarts the envelope, the value changed or the same (YMXS, SPEC.md 2.5);
a row that leaves it unset leaves R13 and the envelope as they are. A
player reads bits 6 and 5 on every row (1.1.4). A row may set this column
while an effect runs on R13 (rule 1). While copy from frame runs on R13,
a row that sets this column sets the frame value of R13, and the ticks
write R13 and restart the envelope (4.4).

### 1.7 Envelope period

**1.7.1** Column 11 is bits 7 to 0 of the sixteen-bit period, the byte
written to R11; column 12 is bits 15 to 8, the byte written to R12. Each
fills its byte (1.1.2): bit 6 of column 13 marks column 11's 0 as a value
and bit 5 marks column 12's, and a player reads each pair by 1.1.3. A row
sets either column alone, or both.

### 1.8 Effect

**1.8.1** Four columns an effect, effect i at column 14 + 4i: the target
column, the source column, the control column and the count column (1.9).
In version 10 column 30 + i is a fifth, the effect's mapping column
(1.10). In version 11 the effect has a cut column, column 30 + i where the
tune maps no value, and 34 + i, after its mapping column, where it maps
one (1.11). Version 12 lays them out as version 11, the cut column present
where the tune cuts a source (3.3.5). Effect i runs on the timer of 2.3.

**1.8.2** The target column: bit 7 the set bit, bits 6 to 0 the target
number, 0 to 127 (2.1). A row that sets it makes its value the kept
target; the kept target is 0 until a row sets it. A row that sets the
target column alone changes the kept target and leaves the effect
running as it is: a running effect writes the registers of the kept target
at its start (4.3 step 3).

**1.8.3** The source column: bit 7 the set bit, bits 6 to 0 the source
number, 0 to 127. A row that sets it to 1 to 127 is a start: from 4.3 step
3 the timer runs that source of the source index (3.1) on the kept target,
through the kept mapping after the row (1.10.2), under the kept cut after
the row (1.11.2), and each tick writes the registers of that target (5.1).
A row that sets it to 0, the byte `$80`, is a stop: the timer stops and is
idle, and the place, the kept mapping and the kept cut are left as they
are (1.10.3, 1.11.3).

**1.8.4** A start places the source under its cut (1.11): where the row
sets the control column with bit 5 at 1, the place is the first row of the
cut, row 0 under cut 0; otherwise the place keeps its row number modulo R
of the source started, R its row count, so that number is a row of it, and
is the first row of the cut where that row is outside the cut (YMXS,
SPEC.md 3.4.3); before the first start on the timer that number is 0 (4.1
step 4). A start sets the rate where the row sets the control column or
the count column (1.9), and leaves the timer counting at the kept select
and count where it leaves both unset: a row that connects a second source
to a running timer at the rate it counts sets the source column alone.

**1.8.5** A stopped timer starts at the write of a select (1.9.4), bit 6
of the control column 1 or 0; rule 3 fixes the value a writer sets.

**1.8.6** A row may set the source column to the number the timer runs:
the source starts again, placed by 1.8.4. Two effects may run one source,
each with a separate place (YMXS, SPEC.md 3.2.3).

### 1.9 Effect rate

**1.9.1** The count column is the count, 0 to 255, the byte written to
the timer's data register (YMXS, SPEC.md 3.3.3). It fills its byte
(1.1.2): 0 marks a row that leaves it unset, and bit 4 of the control
column marks 0 as the value, which the timer counts as 256. A player
reads bit 4 where the row sets the control column (1.1.4).

| the count column | bit 4 of the control column | the row |
|---|---|---|
| other than 0 | 0 or 1, or the control column unset | sets the count to its byte |
| 0 | 0, or the control column unset | leaves the count unset |
| 0 | 1 | sets the count to 0, which counts 256 |

**1.9.2** The control column, whose bits 6 to 0 a player reads where the
row sets it (1.1.1):

| bit | meaning |
|---|---|
| 7 | the set bit |
| 6 | `timerReset` (YMXS, SPEC.md 3.4.1): the player stops the timer, writes the count, then writes the select (4.3) |
| 5 | `placeReset` (YMXS, SPEC.md 3.4.3): the place is the first row of the cut, row 0 under cut 0 (1.11) |
| 4 | the count column's 0 is a value (1.9.1) |
| 3 | `deferred` (YMXS, SPEC.md 3.5): on a running timer the start is pending until the tick that reads the last row of the running cut (4.8) |
| 2 to 0 | the select: 1 to 7 for the divisors 4, 10, 16, 50, 64, 100 and 200 (YMXS, SPEC.md 3.3.2); 0 unassigned (section 8) |

**1.9.3** A row that sets the control column sets the select, the two
resets, bit 4 and bit 3 at once. A row that leaves it unset sets a count of
1 to 255 or leaves the count unset, and leaves the timer running as it is.
Rule 4 fixes on which rows a writer sets the two columns.

**1.9.4** The select reaches the timer's control register (2.3). Timers A
and B each have a register: the player writes one byte, the select in
bits 2 to 0 and 0 in bits 7 to 3. Timers C and D share one, C's select in
bits 6 to 4 and D's in bits 2 to 0: at interrupt level 7 the player reads
the register, keeps the four bits of the other timer, writes the select
to its three bits and 0 to the fourth bit of its four, and writes the
byte back. Just before the write of the byte the player reads the timer's
data register. The read leaves the timer as it is; an emulation that
restarts a running timer under a select of another mode from the count
of the timer's last read restarts it from the running count, as the chip
does. A select of 0 stops a timer; a row stops one through the source
column (1.8.3). YMXS, SPEC.md 3.3.5 and 3.4.1 define what a select or a
count written to a running or a stopped timer does; 4.3 fixes the order
of the two writes.

### 1.10 Mapping

**1.10.1** Transformation lookups are optional. Mapping 0 is identity:
each source value is written unchanged. Mapping n selects transformation n
for the target's last value; earlier values use identity. In versions 7 to
9, and in version 11 where the tune maps no value, every effect uses
mapping 0. Version 10, and version 11 where the tune maps a value, have
column 30 + i, the mapping column of effect i:

| bit | meaning |
|---|---|
| 7 | the set bit |
| 6 to 0 | 0 for identity, or transformation number 1 to T (3.4) |

T is the file's transformation count. An unset column preserves the kept
mapping. Setting it to 0 selects identity: the byte `$80` differs from
the unset byte `$00`.

The last value is the sole value of `setR0` to `setR13`, volume for
`setVoiceX` and `setNoiseX`, shape for `setBuzzer`, the coarse nibble for
`setToneX`, and the envelope period's high byte for `setEnvelope` (2.1).
Last refers to source-column order. A start, or a remap on a timer of
the tune, with a transformation on an earlier value is an error of the
writer (6.5).

**1.10.2** Read the mapping column with the source column:

| source column | mapping column | operation |
|---|---|---|
| set to 1 to 127 | set | keep the selected mapping and start through it |
| set to 1 to 127 | unset | start through the kept mapping |
| unset | set | remap: keep the selected mapping and apply it to current ticks |
| unset | unset | preserve the mapping |
| set to 0, a stop | either | ignore the mapping column |

A remap preserves the source, target, place and rate. On a stopped timer
it changes the kept mapping for a later start. If the same row sets rate
columns, apply the remap before writing the count and select (4.3).

**1.10.3** Each effect has a *kept mapping*, initially 0. A start or remap
that sets the mapping column replaces it. A stop and the tune's wrap
preserve it; a writer leaves a stop's mapping column unset (rule 3(c)).

A deferred start captures the kept mapping after its row. Until the
source boundary, ticks use the running effect's mapping. A remap during
that interval changes the kept and running mappings, while the pending
start retains its captured mapping. At the boundary the pending start
installs its captured mapping without changing the kept mapping (4.8).
The next start with an unset mapping column uses the kept mapping.

### 1.11 Cuts

**1.11.1** A cut is the rows of its source an effect reads, a first row F
and a last row L (YMXS, SPEC.md 3.7.1). Cut 0 is the whole table of the
source an effect runs, rows 0 to R - 1 of its R rows, and cut n, 1 to U,
is cut n of the cut index (3.5), the same rows of each source an effect
runs under it. In versions 7 to 10 every effect runs under cut 0. Version
11 has a cut column for effect i, column 30 + i where the tune maps no
value and 34 + i where it maps one (3.3.5):

| bit | meaning |
|---|---|
| 7 | the set bit |
| 6 to 0 | 0 for the whole table, or cut number 1 to U (3.5) |

U is the file's cut count. An unset column preserves the kept cut. Setting
it to 0 selects the whole table: the byte `$80` differs from the unset
byte `$00`.

**1.11.2** Read the cut column with the source column:

| source column | cut column | operation |
|---|---|---|
| set to 1 to 127 | set | keep the selected cut and start under it |
| set to 1 to 127 | unset | start under the kept cut |
| unset | set | recut: keep the selected cut and apply it to current ticks |
| unset | unset | preserve the cut |
| set to 0, a stop | either | ignore the cut column |

A recut preserves the source, target, mapping and rate, and where the
place is outside the new cut, the place is its first row (4.3.2). On a
stopped timer it changes the kept cut for a later start and leaves the
place as it is. A row that sets the mapping column and the cut column, the
source column unset, performs the remap and then the recut.

**1.11.3** Each effect has a *kept cut*, initially 0, and its timer a
*running cut*, the cut its ticks read under, initially 0. A start or a
recut that sets the cut column replaces the kept cut. A start installs the
kept cut as the running cut at 4.3 step 3, and a recut on a running timer
makes the kept cut the running cut. A stop and the tune's wrap preserve
both; a writer leaves a stop's cut column unset (rule 3(c)).

A deferred start captures the kept cut after its row. A recut while it is
pending changes the kept and the running cut, and the running source ends
at the last row of the new running cut, while the pending start retains
its captured cut. At that row the pending start installs its captured cut
as the running cut and leaves the kept cut as it is (4.8).

**1.11.4** Under the running cut F to L of a source of R rows and repeat
row RR, the row after row n is n + 1 for n below L. For n = L, where the
source repeats, it is row RR where F to L includes RR and row F where F to
L excludes it, the *loop row* of the cut; where the source plays once, the
source ends at row L (5.1). Under cut 0, L is R - 1 and F to L includes
RR, so this is 3.1.4.

### 1.12 Sync

**1.12.1** In versions 13 to 15, bit 5 of coarse column 1, 3 or 5 is 1
where the row syncs voice A, B or C (YMXS, SPEC.md 3.9), and a player
reads it on every row, the set bit of the column 1 or 0 (1.1.4): a row may
sync a voice and leave both columns of its period unset. A writer sets the
bit of each voice the row's `syncs` lists (YMXS, SPEC.md 1.1), and sets
the two columns where the row sets the registers.

**1.12.2** A row has a *sync length* for each voice, 1 to 16 steps
(1.12.3; YMXS, SPEC.md 1.6, 3.9). In version 15 a *sync length column* for
each voice follows the mapping and the cut columns the tune uses (3.3.5):
voice A's at column K, voice B's at K + 1 and voice C's at K + 2, K 30 and
4 more for each of those two groups. Bits 3 to 0 of the column are the
sync length less 1, 0 to 15, and bits 7 to 4 are unassigned; the column
has no set bit, and a player reads it on every row. In version 14 the sync
length is 2 where bit 4 of the voice's coarse column is 1 and 1 where it
is 0, a bit a player reads on every row (1.1.4); in version 13 every sync
length is 1. In each row a writer writes the sync length each voice has
after the row (YMXS, SPEC.md 1.6).

**1.12.3** A *sync* of a voice with sync length n writes the two registers
of its period, R0 and R1 for voice A, R2 and R3 for voice B, R4 and R5 for
voice C, in this order and at these times:

1. 2 to the fine register, R0, R2 or R4.
2. Less than a step after write 1, 0 to the coarse register, R1, R3 or R5.
3. Exactly 2n steps after write 1, 15 to the coarse register.
4. Less than a step after write 3, the fine value of the period.
5. Less than a step after write 4, the coarse value of the period.

A *step* is a step of the tone generator: 8 cycles of the chip's 2 MHz
clock, 32 cycles of an 8 MHz 68000 (YMXS, SPEC.md 3.9). The order and the
times are the same at every value of the two registers. A frame syncs the
voices its row marks, one after another, each with the row's sync length
of the voice (4.4.1); a tick of a target of a sync, 25 to 27, syncs its
voice with the sync length of 5.1 (2.1); and a select that starts the
timer of such a target syncs its voice with the row's sync length (4.3
step 7).

Note: the tone generator adds 1 to its count at each step, and where the
count is at or above the period, a period of 0 counting as 1, the square
flips and the count is 0 (YMXS, SPEC.md 3.9). From write 2 to write 3 the
period is 2, and the square flips at every second step. From write 1 to
write 2 the period is the chip's coarse value with a fine value of 2: a
step there flips the square where the count reaches that period, and the
2n - 1 steps from write 2 then flip it n - 1 times; where that step leaves
the square, the count is 1 or more and those steps flip it n times; and
where no step comes between writes 1 and 2, the 2n steps from write 2 flip
it n times. A sync therefore flips the square n times at every count and
phase. From write 3 to write 4 the period is 3,842, and from write 4 to
write 5 3,840 and the fine value, above every count a step reaches before
write 5; the square's next flip comes where the count, counted on from
write 3, reaches the period. YMXS, SPEC.md 3.9 defines the sync length at
which a sync restarts the square at one level.

Note: an STE clocks the chip apart from its 68000, and a step there is
32.0425 cycles of the 68000. A sync whose write 2 comes 30 cycles or less
after write 1 flips the square n times there too, other than at a count
of 0 at write 1, where it flips the square n - 1 times at 0.266n% of the
phases.

### 1.13 The bar

**1.13.1** In version 16 where bit 13 of the word at 10 is 1 (3.3), the
last column of the table, C - 1, is the *bar column*. A player skips it,
and a record leaves it out (7.1); a host reads it to draw the cycles of the
ticks of each frame (BINARIES.md 4.12).

**1.13.2** The rows of the table are in groups of 4 from the first row,
the last group the 1 to 4 rows that remain, and each row of a group has
the group's value V. V is 0 where the frames of the group's rows run no
tick, and otherwise 1 + M / 1,024, rounded down and at most 255, M the
most cycles of a 68000 at 8,021,247 Hz that the ticks of one of those
frames run. A V of 1 to 254 is at least (V - 1) x 1,024 cycles and less
than V x 1,024, and a host draws V as 2V scanlines of 512 cycles.

**1.13.3** A writer counts M over 3,000 frames, or over the first pass
and one pass of the loop where those are more (4.5): a frame of a 50 Hz
tune 49,100 and 15,729 / 65,536 MFP cycles, a frame of the PAL VBL
(BINARIES.md 4.11), and a frame of another rate 2,457,600 MFP cycles over
the rate. It counts each tick at the cycles of the handler of its target
and source in a player that reads a row through a displacement
(BINARIES.md 5.5). Where a row starts a source or selects a cut outside
the file, V is 0 in every row.

---

## 2. The maps

The format fixes these three maps once, and a tune's columns are numbers
under them (R3.2).

### 2.1 The targets

| target | procedure | columns | the marker's column | the column of the last value |
|---|---|---|---|---|
| 0 to 13 | `setR0` to `setR13` (YMXS, SPEC.md 3.1.2): `setRn` writes the row to Rn | 1 | 0 | 0 |
| 14, 15, 16 | `setToneA`, `setToneB`, `setToneC`: R0 R1, R2 R3, R4 R5 | 2 | 1, the coarse nibble | 1, the coarse nibble |
| 17, 18, 19 | `setVoiceA`, `setVoiceB`, `setVoiceC`: R0 R1 R8, R2 R3 R9, R4 R5 R10 | 3 | 1, the coarse nibble | 2, the volume |
| 20 | `setEnvelope`: R11 R12 | 2 | 1, the period's high byte | 1, the period's high byte |
| 21 | `setBuzzer`: R11 R12 R13 | 3 | 2, the shape | 2, the shape |
| 22, 23, 24 | `setNoiseA`, `setNoiseB`, `setNoiseC`: R6 R8, R6 R9, R6 R10 | 2 | 0, the noise period | 1, the volume |
| 25, 26, 27 | `syncToneA`, `syncToneB`, `syncToneC`: R0 R1, R2 R3, R4 R5, as writes 4 and 5 of a sync of the voice (1.12.3, 5.1) | 2 | 1, the coarse nibble | 1, the coarse nibble |
| 28 to 127 | unassigned; a later version assigns them (section 8) |  |  |  |

**2.1.1** A tick writes a source's row to the registers of its target,
column i of the row to register i, each byte whole other than the column
of the last value through a transformation (2.1.5), and the register reads
the bits it has (4.4). The marker of 3.2 is in bit 7 of the column above,
whose register reads seven bits or fewer, and the other columns are whole
bytes: a source on `setToneA` writes R0 the eight bits it reads, where a
source on `setR0` has no bit to spare for the marker.

A tick writes the columns in column order and the marker's column last
(5.1), so a player reads the marker off the last byte it wrote. The order
of the writes is the player's (YMXS, SPEC.md 3.1.1), with two of them
fixed there: a tone, a voice and a sync use their coarse nibble for the
marker, so the fine byte comes before it, and a buzzer uses its shape, so
the envelope period comes before it.

**2.1.2** A target of one register runs a source of one column, and one of
several a source of that many columns (3.1.3; YMXS, SPEC.md 3.2.1). The
targets of one register whose register reads seven bits or fewer are
`setR1`, `setR3`, `setR5`, `setR6`, `setR8`, `setR9`, `setR10` and
`setR13`, and a source on one of these writes its rows with the marker in
bit 7 (3.2.1), other than a source that every start maps through a
transformation and that has a key of 128 or more, which is counted
(3.1.6). `setR0`, `setR2`, `setR4`, `setR7`, `setR11` and `setR12` write a
register that reads every bit of its byte, so a source on one of these
spends every bit of a row on the value and a player counts its rows
(3.1.6). R7 reads every bit of its byte with bits 7 and 6 the directions
of the two ports, which a player writes as 1 (1.4.2) and a writer sets in
the rows of a counted source on `setR7` (rule 2(f)); a register column of
R7 is the six bits below them (1.4.1).

**2.1.3** `setEnvelope` writes R11 and R12, the low and the high byte of
the envelope period (YMXS, SPEC.md 2.5), and both registers read eight
bits. A writer writes a source on this target counted (3.1.6): its rows
are whole bytes, so it writes R12 a value of 0 to 255 and reaches an
envelope period of 0 to 65,535, the whole range a frame's R11 and R12
columns reach (1.1). Versions 4 and 5 wrote the marked form of 2.1.4 in
its place, whose rows before the last write R12 0 to 127. The envelope
frequency is 2,000,000 / (256 x envelope period) (terminology.md 1.4):
period 32,767 is one cycle in 4.19 seconds and period 65,535 one in 8.39
seconds.

**2.1.4** A marked source on that target, which versions 4 and 5 wrote
(3.3.5): bits 6 to 0 of R12's column are the value, the marker is in
bit 7, and the tick that reads the last row writes that bit into R12 with
the value, a period 32,768 above the one the rows before it write. A
player reads such a source as this clause defines it, and a writer writes
a counted source in its place.

**2.1.5** For the target's last value, read byte b at the source place.
Mapping 0 writes b unchanged. For mapping n, extract key k, read entry k
of transformation n, and construct the output below. Every earlier
source column is written unchanged.

| the column of the last value | the key k | the byte written |
|---|---|---|
| the marker's column of a marked source (3.2.1) | bits 6 to 0 of b | bits 6 to 0 of entry k, with bit 7 of b, the marker |
| the one column of a source on `setR7` (rule 2(f)) | bits 5 to 0 of b | bits 5 to 0 of entry k, with bits 7 and 6 of b, the port directions |
| any other column | b | entry k |

The marker and port directions remain source bits, independent of the
lookup entry. A key above the last key of transformation n, E - 1, is left
to a later version (section 8). On copy from frame (3.1.7) b is the frame
value of the register, which has no marker: the row of any other column,
and on `setR7` the row of setR7's column, b with bits 7 and 6 at 1
(1.4.2).

### 2.2 The sources

**2.2.1** A source is a table of one, two or three values a row (YMXS,
SPEC.md 3.2.1), written as a DTX1 table of R rows, a column a value and
one byte a value, repeating to RR or playing once (3.1). A source has as
many columns as the target of every effect that starts it reads (2.1.2).

**2.2.2** A source is numbered by its index entry, 1 to 127 (3.1), and a
source column selects one by that number (1.8.3). A tick advances a source
one row (5.1); a frame advances the tune's table one row (4.2).

**2.2.3** Copy from frame is a source of one row that repeats to row 0,
whose row at a tick is the frame value of each register its target
writes, value i the frame value of register i of the target (2.1). It has
the columns of its target, and an index entry of 0 (3.1.7).

### 2.3 The timers

| effect | timer | control register | select bits | data register | vector | bit | enable, pending, in-service, mask |
|---|---|---|---|---|---|---|---|
| 0 | A | `$FFFA19` | 2 to 0 | `$FFFA1F` | `$134` | 5 | `$FFFA07`, `$FFFA0B`, `$FFFA0F`, `$FFFA13` |
| 1 | D | `$FFFA1D` | 2 to 0 | `$FFFA25` | `$110` | 4 | `$FFFA09`, `$FFFA0D`, `$FFFA11`, `$FFFA15` |
| 2 | B | `$FFFA1B` | 2 to 0 | `$FFFA21` | `$120` | 0 | `$FFFA07`, `$FFFA0B`, `$FFFA0F`, `$FFFA13` |
| 3 | C | `$FFFA1D` | 6 to 4 | `$FFFA23` | `$114` | 5 | `$FFFA09`, `$FFFA0D`, `$FFFA11`, `$FFFA15` |

**2.3.1** Effect i runs on the timer of its row; the bit column is the
timer's bit in each of the four interrupt registers of its row, and the
vector is the address of its exception vector, the vector table at
address 0. A tune claims timers in effect order (4.1). Timer C is the 200
Hz clock of the operating system: a tune running effect 3 stops that
clock, and one running effects 0 to 2 alone leaves Timer C to the host.

**2.3.2** A pending bit and an in-service bit clear on a written 0 and
keep their value on a written 1: a player clears one by one write of the
byte with that bit 0 and every other bit 1. A player sets or clears an
enable bit or a mask bit by a read, a change and a write back.

Note: a read and a write back of the pending register drops a tick of
another timer latched between the two bus cycles.

**2.3.3** Five operations on a timer:

- *Stopping* it: write 0 to its four bits of its control register, the
  select and the bit above it, the other four bits as they are; then
  clear its pending bit.
- *Claiming* it (4.1): write 0 to its four bits of the control register;
  write the address of its tick (5.1) to its vector; clear its pending
  bit; set its enable bit; set its mask bit.
- *Releasing* it (4.7): write 0 to its four bits of the control register;
  clear its enable bit; clear its mask bit; clear its pending bit.
- *Keeping* it (3.6, 4.1.1): read its vector, its control register, its
  enable register and its mask register, and keep the four values.
- *Restoring* it (3.6, 4.7): write 0 to its four bits of the control
  register and clear its pending bit; where the host's count of the timer
  is 1 to 256 (BINARIES.md 5.2), write it to the data register, 256 as 0,
  which on a stopped timer sets the count and the reload value; write the
  kept vector; set its enable bit and its mask bit where the kept enable
  and mask registers have them set, and clear each otherwise; then write
  its four bits of the control register as kept, the other four as they
  are.

**2.3.4** A write that clears a pending bit or an enable bit between the
MFP raising an interrupt and the 68000 acknowledging it leaves the 68000
at the spurious interrupt exception, vector `$60`; a host provides an
`rte` there while a tune plays, and keeps and restores its handler.

---

## 3. Outside the table

A tune records these once (R5.6): the version, the frame rate, the effects
used, the name, the source index and the sources, in version 10 the
transformations, and in version 11 the cuts and, where the tune maps a
value, the transformations. Section 3.3 defines the bytes of each, 3.4
those of the transformations, and 3.5 those of the cuts.

### 3.1 The source index

**3.1.1** The source index is S index entries, S the source count, 0 to
127: index entry n, 1 to S, is 4 bytes at I + 4(n - 1), I 16, 20 in
version 10 and 24 in versions 11 to 13 (3.3), bits 30 to 0 the offset of
the DTX1 table of source n, whichever the version, and bit 31 the mark of
a counted source (3.1.6). The index begins at source 1: source 0 is the
stop (1.8.3). In version 12, and in versions 13 to 15 where bit 7 of the
effects used is 1, index entry S is 0, copy from frame (3.1.7).

**3.1.2** A source's table is a DTX1 file (DTX, SPEC.md 1 and 2.2):

| offset | bytes | meaning |
|---|---|---|
| 0 | 3 | `DTX` |
| 3 | 1 | the variant, 1 |
| 4 | 4 | R, the row count, 1 upward |
| 8 | 2 | C, the column count, 1, 2 or 3 (3.1.3) |
| 10 | 4 | RR, the row the source repeats to, 0 to R - 1, or R for a source that plays once |
| 14 | 1 | W, the bytes a value, 1 |
| 15 | 1 | 0 |
| 16 | (C - 1) times align(R) + R | the rows, a column at a time (3.1.3): row n of column i at 16 + i times align(R) + n, align(R) the row count rounded up to a multiple of 2; the last column is R bytes and the table ends; for C = 1 that is R bytes, row n at 16 + n |

**3.1.3** A reader reads a source whose C is 1, 2 or 3 (2.1) and whose W
is 1; another C or W is an error of the file (3.3.4). A source runs on a
target of its C registers, a rule of the writer (rule 2(b)). DTX1 lays a
table out column by column, so column i of a source of C columns is at
16 + i times align(R) (3.1.2), which is the stride DTX1 lays its columns
at (DTX, SPEC.md 2.2), and a tick reads its columns at that stride.
Where R is odd, the byte between one column and the next is 0. A source
of values wider than a byte is left to a later version (section 8).

**3.1.4** RR below R marks a source that repeats: the tick that reads row
R - 1 places the next at row RR (5.1). RR equal to R marks a source that
plays once: the tick that reads row R - 1 stops the timer (5.1). Where a
start is pending on the timer, that tick performs it instead (4.8). Under
a cut 1 to 127 the tick that reads the last row of the cut does these in
place of the tick that reads row R - 1, and places the next at the loop
row of the cut (1.11.4).

**3.1.5** A writer numbers the sources a row starts from 1, in the order
a row first starts each, row order then timer order A to D; a source no
row starts is left out (YMXS, SPEC.md 1.9).

**3.1.6** A counted source is one whose rows have no marker: each of the
eight bits of a row is a value, where the marker of 3.2.1 requires bit 7.
Bit 31 of its index entry is 1, and a tick reads R rows from the row it
starts at (5.1). Bit 31 of the index entry of every other source is 0.

A writer writes a source counted where the marker's column would write
a register that reads every bit of its byte: a source of one
column on a target of 2.1.2, and a source of two columns on `setEnvelope`
(2.1.3). Versions 5 and 6 marked these two in the version word, and
version 7 encodes both (3.3.5).

A writer also writes a source of one column counted where every start of
it maps it through a transformation (1.10.1) and a row of it is a key of
128 or more (YMXS, SPEC.md 3.6.5), so each key is a whole byte; through
the identity such a row is an error of the structure (YMXS, SPEC.md
3.2.2).

**3.1.7 Copy from frame.** In a tune file of version 12, and of versions
13 to 15 where bit 7 of the effects used is 1, index entry S is 0, and the
source column selects copy from frame by the number S (YMXS, SPEC.md 3.8).
Every other index entry is the offset of a table, so such a tune has S - 1
tables, 126 at most. The frame value of a register is the value of its
column as the last row that set the column set it, from step 4 of that
row's frame (4.4): for a column with a set bit, the byte masked to the
register's width, as 7.3 reports it; for a column that fills its byte, the
byte (1.1.3). Before a row sets the column, the frame value is 0 (4.1 step
4). A start of copy from frame runs under cut 0, the whole table of a
source of one row (rule 2(j)), and through its mapping a tick reads the
frame value of the register of the target's last value as the key of
2.1.5.

### 3.2 The rows

**3.2.1** A row of a source is one byte a column, each fitting the
register its column writes (R5.3; YMXS, SPEC.md 3.2.2), or, in the column
of the last value where an effect maps the source through a
transformation, a key, 0 to the last key, in the bits 2.1.5 defines (rule
2(h)). The marker is in bit 7 of the column 2.1 names for the target, bits
6 to 0 of that byte the value or the key; every other column is a whole
byte. A writer writes the marker as 1 in the last row of the source and as
0 in every other row. Every byte of every row of a counted source is a
whole value or key, other than key k on `setR7`, the byte k + 192 (rule
2(f)), and R ends the source (3.1.6).

**3.2.2** A tick writes each byte whole, other than the column of the last
value through a transformation (2.1.5), and, for a source the marker ends,
tests the marker after the writes (5.1); each register reads the bits it
has (2.1.1). A source of one row is the marker and its values in one row.
Under cut 0 a player tests bit 7 of the marker's column in every row it
writes, so a row other than the last with bit 7 at 1 there ends the pass
through the source at that row; a check reports such a row (6.4). A
counted source ends on the count of 3.1.6, and every byte of its rows is a
value or a key, the byte k + 192 for key k on `setR7` (rule 2(f)). Under a
cut 1 to 127 the last row of the cut ends a pass, and a tick writes bit 7
of the marker's column as the row has it (5.1 step 3).

### 3.3 The tune file

| offset | bytes | meaning |
|---|---|---|
| 0 | 4 | `YMXR` |
| 4 | 2 | the version, `$0009`, `$000A` for a tune that maps a value, `$000B` for a tune that cuts a source, `$000C` for a tune that copies from frame, `$000D` for a tune that syncs a voice, `$000F` for a tune with a sync length above 1, or `$0010` for a tune with a claim list (3.6); a reader reads `$000E`, version 14, too (3.3.5) |
| 6 | 2 | the frame rate, frames a second, 1 to 65,535 |
| 8 | 1 | the effects used: bit i, 0 to 3, is 1 where a row starts effect i; bit 4 is 1 where a row defers a start (4.8); bit 5 is 1 in version 10, 1 in versions 11 to 13 where a row maps a value, and 0 otherwise (1.10); bit 6 is 1 in version 11, 1 in versions 12 and 13 where a row cuts a source, and 0 otherwise (1.11); bit 7 is 1 in version 12, 1 in version 13 where a row starts copy from frame, and 0 otherwise (3.1.7) |
| 9 | 1 | S, the source count, 0 to 127 |
| 10 | 2 | the offset of the name, or 0 for a tune with an empty name; in version 16 the offset is bits 12 to 0, bit 15 is 1 where the tune syncs a voice (1.12), bit 14 is 1 where the table has the sync length columns (1.12.2) and bit 13 is 1 where it has the bar column (1.13), each 0 otherwise |
| 12 | 4 | the offset of the table, DTX3, DTX4 or DTX5 (3.3.3) |
| 16 | 4 | in version 10, and in versions 11 to 13 where bit 5 of the effects used is 1, O, the offset of the transformation index (3.4); 0 in versions 11 to 13 where bit 5 is 0 |
| 20 | 4 | in version 11, and in versions 12 and 13 where bit 6 of the effects used is 1, Q, the offset of the cut index (3.5); 0 in versions 12 and 13 where bit 6 is 0 |
| 24 | 4 | in version 16, P, the offset of the claim list (3.6) |
| I | 4S | the source index, I 16, 20 in version 10, 24 in versions 11 to 15 and 28 in version 16: index entry 1 to S, bit 31 of each the mark of a counted source (3.1.1), and where bit 7 of the effects used is 1 entry S 0, copy from frame (3.1.7) |
| I + 4S | 2 to 256 | the name, where the word at 10 is other than 0: its UTF-8 bytes, 1 to 255, and a zero byte |
| on a long | | in version 10, and in versions 11 to 13 where bit 5 is 1, the transformation index and the transformations (3.4) |
| on a long | | in version 11, and in versions 12 and 13 where bit 6 is 1, the cut index (3.5) |
| on a long | | in version 16, the claim list (3.6) |
| on a long | | the table, DTX3, DTX4 or DTX5 (3.3.3) |
| on a long each | | the DTX1 tables of sources 1 to S, in that order, and where bit 7 is 1 of sources 1 to S - 1 (3.1.2, 3.1.7) |

**3.3.1** Each table begins on a long: the tune's table at the first
offset on a long at or after the end of the claim list in version 16
(3.6), of the cut index where the file has one and no claim list (3.5), of
transformation T where it has transformations and neither (3.4), and
otherwise of the name, or of the index where the name is empty, and each
DTX1 table at the first on a long at or after the end of the table before
it. Each byte between the end of one of those and the start of the next is
0. The tune's table ends where the table of source 1 begins, or at the
file's end where the file has no source table: S is 0, or 1 where bit 7 of
the effects used is 1 (3.1.7). A tune file is data alone; a tool binds it
with a reader of its variant into the bound tune a player reads
(BINARIES.md 1).

**3.3.2** The name is for display. A writer drops each character below
space, drops leading and trailing spaces, cuts the UTF-8 at a character
boundary to at most 255 bytes, and writes the word at 10 as 0 for a name
left empty. A reader reads an empty name where the word at 10, bits 12 to
0 of it in version 16, is 0 or at or past the file's end, and otherwise
the bytes from the word's offset to the first zero byte or the file's end.

**3.3.3** The tune's table is a complete DTX file of DTX3, DTX4 or DTX5
(DTX, SPEC.md 1, 2.4 to 2.6), header and payload: R rows, 1 upward, C =
30, 34 in version 10, 34 or 38 in version 11, 30, 34 or 38 in versions 12
to 14, 33, 37 or 41 in version 15, and in version 16 the C of version 13,
or of version 15 where bit 14 of the word at 10 is 1, and 1 more where
bit 13 is 1 (1.13, 3.3.5), W = 1, RR
the repeat row or R for a tune that plays once. A constant column is its
value in the payload, and a reader unpacks each live column at the
payload's unit k, 1, 2 or 4: under DTX3 an ST4 stream, with copies where
bit 0 of the payload's flags byte is 1 (DTX, SPEC.md 2.4), under DTX4 a
MAAT stream, its refills bound by the payload's cap of tokens where the
cap is above 0 (DTX, SPEC.md 2.5), and under DTX5 a MAAT stream of format
version 3 as under DTX4, at most the payload's D frames open at once (DTX,
SPEC.md 2.6); R and RR divide by k (rule 6). The ring N is at most 32,767
divided by L less 1, where L is the table's live columns and is 2 or more,
and one DTX's packager binds (DTX, abi.md 4).

Note: a player reaches slot L less 1's ring through a 16-bit displacement
from slot 0's, L less 1 rings on. The reference writer packs through a
ring that is a multiple of P bytes, 2P upward, P the period: C rounded up
to a multiple of k, the least period DTX's packager writes at that k (DTX,
abi.md 4). At k of 2 it packs through each of 60, 120, 240, 480, 960 and
1,920 bytes the player reaches, and of 68, 136, 272, 544, 1,088 and 2,176
for a table of 34 columns, and of 76, 152, 304, 608, 1,216 and 2,432 for
one of 38, and of 2P to 64P the same way for one of version 15, P 34, 38
or 42 for its 33, 37 or 41 columns, keeping the one whose table and state
block come to the least. With copies asked for, it packs with them where
they pack a live column smaller through the two of those that came to the
least, and keeps the one of the two that comes to the less (tools.md 4.2,
4.3). The tunes of a set share one workspace, sized for the largest state
block among them, and the reference writer chooses their rings for the set
(tools.md 4.7).

**3.3.4** Errors of the file. A reader reads a file free of the conditions
below and reports the first one present as its line, in the order of the
table and, for the conditions that read a transformation, a cut or a
source number N, those of each N in ascending N, and for those that read
an entry J of the claim list, those of each J in ascending J: V the
version, X a DTX variant, N a transformation, a cut or a source number, O
where the transformation index is, T the word at O, E the word at the
offset of transformation N, Q where the cut index is, U the word at Q, G
and L the first and the last row of cut N, P where the claim list is, J
the number of an entry of it, 1 upward, R the table's rows, I where the
source index is, 16, 20 in version 10, 24 in versions 11 to 15 and 28 in
version 16, S the source count, A and B where a table is, F the file's
bytes, C a column count, K the column count of the version, 30, 34 in
version 10, in version 11 34 where bit 5 of the effects used is 0 and 38
where it is 1, in versions 12 to 14 30 and 4 more for each of bits 5 and 6
that is 1, in version 15 33 and 4 more for each, and in version 16 that of
version 13, or of version 15 where bit 14 of the word at 10 is 1, and 1
more where bit 13 is 1, and W a width. A reader reads the transformation
index in version 10 and in versions 11 to 13 where bit 5 is 1, and the cut
index in version 11 and in versions 12 to 15 where bit 6 is 1. The offset
at 12, each offset of 3.4, the offset at 20 in versions 11 to 13, G and L,
and in version 16 P and the row of each entry are read as a number 0 to
4,294,967,295. The record of such a file is empty (7.4), and a reader that
reports a condition reads no further field. A name offset other than I +
4S is a field a reader follows (3.3.2).

| condition | reported as |
|---|---|
| the file's bytes 0 to 3 are `YMXM`, a multi file (BINARIES.md 0) | `this is a multi file of several tunes, and a record is of one tune` |
| the file is shorter than 16 bytes, or its bytes 0 to 3 are other than `YMXR` | `not a YMXR file` |
| the version is 3, 4, 5 or 6, a tune file whose table is DTX2 (3.3.5) | `version V has a DTX2 table, and this reads 7, 8, 9, 10, 11, 12, 13, 14, 15 or 16: write the tune again with ym-to-ymxr or ymxs-to-ymxr` |
| the version is other than 3 to 16 (3.3.5) | `version V is not 7, 8, 9, 10, 11, 12, 13, 14, 15 or 16` |
| the version is 10 and bit 5 of the effects used is 0 (3.3) | `version V with bit 5 of the effects used clear` |
| the version is 7, 8 or 9 and bit 5 of the effects used is 1 (3.3) | `version V with bit 5 of the effects used set` |
| the version is 11 and bit 6 of the effects used is 0 (3.3) | `version V with bit 6 of the effects used clear` |
| the version is 7 to 10 and bit 6 of the effects used is 1 (3.3) | `version V with bit 6 of the effects used set` |
| the version is 12 and bit 7 of the effects used is 0 (3.3) | `version V with bit 7 of the effects used clear` |
| the version is 7 to 11 and bit 7 of the effects used is 1 (3.3) | `version V with bit 7 of the effects used set` |
| the version is 10 and the file is shorter than 20 bytes | `not a YMXR file` |
| the version is 11 to 16 and the file is shorter than 24 bytes | `not a YMXR file` |
| the version is 16 and the file is shorter than 28 bytes | `not a YMXR file` |
| the word T at O ends outside the file (3.4.2) | `the transformation index at O is outside the file` |
| T is 0 or above 127 (3.4.1) | `the file has T transformations, and a version 10 file has 1 to 127` |
| the T offsets after T end outside the file (3.4.2) | `the transformation index at O is outside the file` |
| the word E of transformation N, at A, ends outside the file (3.4.2) | `transformation N at A is outside the file` |
| E is 0 or above 256 (3.4.1) | `transformation N has E entries, and a transformation has 1 to 256` |
| the E entries of transformation N, at A, end outside the file (3.4.2) | `transformation N at A is outside the file` |
| the word U at Q ends outside the file (3.5.2) | `the cut index at Q is outside the file` |
| U is 0 or above 127 (3.5.1) | `the file has U cuts, and a version 11 file has 1 to 127` |
| the 8U bytes after U end outside the file (3.5.2) | `the cut index at Q is outside the file` |
| the last row L of cut N is below its first row G (3.5.1) | `cut N is rows G to L, and a cut ends at or after the row it begins at` |
| the first 4 bytes of the claim list, at P, end outside the file (3.6) | `the claim list at P is outside the file` |
| the entries, 6 bytes for each the word at P counts, end outside the file (3.6) | `the claim list at P is outside the file` |
| the claims at init, D, the byte at P + 2, are above 15, or the byte M at P + 3 is other than 0 (3.6) | `the claim list begins with D and M, and a claim at init is of effects 0 to 3 and the byte after it 0` |
| the effect D of entry J is above 3, or its byte M after the effect is above 1 (3.6) | `entry J of the claim list is effect D and change M, and an entry is of effect 0 to 3, a claim 0 or a restore 1` |
| entry J comes before entry H, H = J - 1, in the order of the list, or is equal to it (3.6) | `entry J of the claim list comes before entry H: the entries are in row order, and within a row the restores before the claims, effects 0 to 3` |
| the source index, 4S bytes at I, ends outside the file (3.3) | `the source index at I is outside the file` |
| bit 7 of the effects used is 1 and S is 0, or index entry S is other than 0 (3.1.7) | `version V with source S other than copy from frame` |
| bit 7 of the effects used is 1 and index entry N, below S, is 0 (3.1.7) | `source N is copy from frame, and copy from frame is source S` |
| the table begins or ends outside the file | `the table is at A to B, and the file has F bytes` |
| the table is a DTX variant other than 3, 4 and 5 (3.3.3), its header read as DTX defines it (DTX, SPEC.md 2.4) | `the table is DTX X, and a tune's table is DTX3, DTX4 or DTX5 (SPEC.md 3.3.3)` |
| the table is other than K columns of one byte (3.3.3) | `the table is C columns of W bytes, and a tune's table is K of one (SPEC.md 3.3.3)` |
| the row Y of entry J is R or above (3.6) | `entry J of the claim list is at row Y, and the table has R rows` |
| entry J at row Y claims the timer of effect D, and the tune has the timer after the claims at init and entries 1 to J - 1 (3.6) | `entry J of the claim list claims the timer of effect D at row Y, which the tune has already` |
| entry J at row Y restores the timer of effect D, and the host has the timer after the claims at init and entries 1 to J - 1 (3.6) | `entry J of the claim list restores the timer of effect D at row Y, which the host has already` |
| RR is below R, and the tune has the timer of effect D after every entry and the host after the claims at init and the entries whose row is below RR, effects 0 to 3 in order (3.6) | `the tune has the timer of effect D after the last row, and the host at the repeat row` |
| RR is below R, and the host has the timer of effect D after every entry and the tune after the claims at init and the entries whose row is below RR, effects 0 to 3 in order (3.6) | `the host has the timer of effect D after the last row, and the tune at the repeat row` |
| source N begins or ends outside the file | `source N is at A to B, and the file has F bytes` |
| source N has C other than 1, 2 or 3, or W other than 1 (3.1.3) | `source N is C columns of W bytes, and a source is one, two or three columns of one (SPEC.md 3.1)` |

**3.3.5** The version. A writer writes version 16 where the tune's claim
list has an entry or a claim at init (3.6), or where it writes the bar
column (1.13); otherwise version 15 where a row has a sync length above 1
(1.12.2); otherwise version 13 where a row syncs a voice (1.12); otherwise
version 12 where a row starts copy from frame (3.1.7); otherwise version
11 where a row sets a cut column to a cut, 1 to 127 (1.11); version 10
where a row sets a mapping column to a transformation, 1 to 127 (1.10),
and every cut a row selects is cut 0; and version 9 otherwise. Version 10
is version 9 with the four mapping columns, bit 5 of the effects used, the
long at 16, the source index at 20 and the transformations (3.4), and a
reader of an earlier version reports it (3.3.4). Version 11 is version 9
with the four cut columns, bit 6 of the effects used, the longs at 16 and
20, the source index at 24 and the cut index (3.5), and where a row maps a
value, the mapping columns before the cut columns, bit 5 and the
transformations of version 10. Version 12 is version 9 with bit 7 of the
effects used, the longs at 16 and 20, the source index at 24 and index
entry S of 0 (3.1.7); where a row maps a value, the mapping columns, bit 5
and the transformations of version 10, and the long at 16 0 otherwise; and
where a row cuts a source, the cut columns after them, bit 6 and the cut
index of version 11, and the long at 20 0 otherwise. A clause on the
mapping columns, the transformations, the cut columns or the cuts of
version 11 applies to version 12 where the tune uses them. Version 13 is
version 12 with bit 7 of the effects used 1 where a row starts copy from
frame and 0 otherwise, index entry S of 0 and the tables of sources 1 to S
- 1 where bit 7 is 1 and the tables of sources 1 to S otherwise, and bit 5
of each coarse column read on every row (1.12); a clause on version 12
applies to version 13, and its clauses on copy from frame where bit 7 is
1. Version 14 is version 13 with bit 4 of each coarse column read on every
row, the sync length 2 or 1 (1.12.2); a clause on version 13 applies to
version 14, and a writer of this version writes version 15 in its place.
Version 15 is version 13 with the three sync length columns after the
mapping and the cut columns the tune uses (1.12.2); a clause on version 13
applies to version 15. Version 16 is version 13, or version 15 where bit
14 of the word at 10 is 1, with the claim list (3.6) on a long after the
cut index, the transformations, the name or the index, the last of them
the file has, the long at 24 its offset and the source index at 28, bit 5
of each coarse column read on every row where bit 15 of the word at 10 is
1 and left to a later version otherwise (8), and the bar column after
every other column where bit 13 is 1 (1.13); a clause on version 13 or 15
applies to version 16 as bits 15 and 14 mark it. Version 9: its table is
DTX3, which a player of version 6 or before reads wrongly, and bit 3 of a
control column is a deferred start (1.9.2), which a player of version 7
reads as 0, whose place with bit 5 at 0 continues the count of the rows
the running source played (4.8). A reader reads versions 7 to 16. A player
reads 7 to 9, a player with transformation support, which reads cuts too,
reads 10 and 11, a player with copy from frame reads 12, a player with the
sync reads 13 to 15, and a player with the sync and the claim list reads
16 (4.1). A tune file of version 8 reads as version 9: version 8 placed a
deferred start with bit 5 at 0 at R - 1 of the running source, its last
row, modulo R of the source started. A tune file of version 7 has bit 3 at
0 in every control column, and a start with bit 5 at 0 in it names a
source of the row count of the one last started, where the modulo of 1.8.4
leaves the place as it is. Versions 3 to 6 are tune files whose table is
DTX2, and a reader of this version reports them (3.3.4); the tools write
such a tune again from the dump or the structure it was converted from.

A tune *maps a value* where a row sets a mapping column to 1 to 127, *cuts
a source* where a row sets a cut column to 1 to 127, and *copies from
frame* where a row starts copy from frame (3.1.7), and *syncs a voice*
where a row syncs a voice at its frame or starts an effect on a target of
a sync, 25 to 27 (1.12, 2.1). A table has a group of four columns where
the tune uses it, the mapping columns before the cut columns:

| the tune | version | columns | the mapping columns | the cut columns |
|---|---|---|---|---|
| maps no value and cuts no source | 9 | 30 | absent | absent |
| maps a value and cuts no source | 10 | 34 | 30 to 33 | absent |
| cuts a source and maps no value | 11 | 34 | absent | 30 to 33 |
| maps a value and cuts a source | 11 | 38 | 30 to 33 | 34 to 37 |
| copies from frame, maps no value and cuts no source | 12 | 30 | absent | absent |
| copies from frame, maps a value and cuts no source | 12 | 34 | 30 to 33 | absent |
| copies from frame, cuts a source and maps no value | 12 | 34 | absent | 30 to 33 |
| copies from frame, maps a value and cuts a source | 12 | 38 | 30 to 33 | 34 to 37 |
| syncs a voice, and copies from frame or not | 13 | 30, 34 or 38, as version 12 | as version 12 | as version 12 |
| has a sync length above 1, and copies from frame or not | 15 | 33, 37 or 41, 3 more than version 12 | as version 12 | as version 12 |
| has a claim list or the bar column | 16 | as version 15 where bit 14 of the word at 10 is 1, and as version 12 otherwise; 1 more where bit 13 is 1, the bar column the last (1.13) | as version 12 | as version 12 |

In version 15, and in version 16 where bit 14 of the word at 10 is 1, the
sync length columns are 30 to 32, 34 to 36 or 38 to 40, after the groups
the table has (1.12.2).

Note: versions 3 to 6 told apart a tune's sources, from one column each to
a counted source of several columns, so that a player of an older version
read every tune that version encoded. A DTX3 table needs a player of 7 or
8 at every shape of source, and both encode each of them.

Note: a tune at 50 Hz with the effects used 0, S 0 and the name `Circus
Attractions #2` begins `594D5852 0009 0032 00 00 0010 00000028`: the 22
bytes of the name at 16, and the DTX3 table at 40.

### 3.4 The transformations

**3.4.1** A version 10 tune file, and a version 11 tune file where bit 5
of the effects used is 1, has T transformations, 1 to 127. Transformation
n has E byte entries, 1 to 256; source key k selects entry k, with the
output bits defined in 2.1.5. A writer numbers the transformations a part
of a start or a change selects from 1, in the order of the tune's list
(YMXS, SPEC.md 1.9); a transformation no part selects is left out, and
two transformations of equal names and entries are two. Names are absent
from the binary file. Versions 7 to 9, and version 11 where bit 5 is 0,
have no transformation index or entries.

**3.4.2** The long at 16 is O, the offset of the transformation index: a
word T at O, then T longs, the offset of each transformation counted
from O. Transformation n is a word E at P, O plus its offset, 0 to
8,589,934,590, then its E entries:

| offset | bytes | meaning |
|---|---|---|
| O | 2 | T, the transformation count, 1 to 127 |
| O + 2 | 4T | P - O of transformation 1 to T, in that order |
| P | 2 | E, the entries of the transformation, 1 to 256 |
| P + 2 | E | its entries, entry k at P + 2 + k |

**3.4.3** Start the index and each transformation at the first four-byte
boundary at or after the preceding block's end. The index follows the
name, or the source index if the name is empty; transformations follow the
index in number order. Fill alignment bytes with 0. The tune's table
follows transformation T in version 10, and the cut index follows it in
version 11 (3.3.1, 3.5.3).

Note: all transformation offsets are relative to O, so the index and
entries form one movable block. Moving it changes only the header's long
at 16. A bound tune places this block after its image, with its offset at
24 (BINARIES.md 1.3); an SNDH file places the index after the shared
images and stores a transformation that two subtunes index once
(BINARIES.md 3.1).

**3.4.4** The *pages* of a tune are the pairs of a transformation and a
form that each effect's starts and remaps map through, which a bound tune
lists after the block behind the tag `YP`, so that a reader of the index
reads past them (BINARIES.md 1.1). The form is the layout of the 256
entries a tick reads its key through (2.1.5): 0 entry k at k; 1, a marked
column's, entry k at k and at k + 128 with bit 7 set; and 2, setR7's,
entry k at k + 192 with bits 7 and 6 set. A start of source s on target t
has form 0 where s is counted, 2 where it is counted and t is `setR7`; and
where s is marked, form 1 for one column, for two columns 0 on the noise
targets and 1 on the others, and for three columns 1 on `setBuzzer` and 0
on the voices. A square and a source of one row (4.3) have no form in
version 10, and form 1 in version 11 and in versions 12 to 15 where a row
cuts a source, where a tick under a cut 1 to 127 reads them as a marked
source of one column (5.1). Copy from frame has the form of a counted
source (3.1.7): 0, and 2 on `setR7`. A writer reads the rows in order, row
0 to R - 1 and then rows RR to R - 1 again until each effect is at row RR
as a pass before left it, with four values an effect the tune runs: the
kept target and the kept mapping (4.3, 1.10.3), whether a start runs it,
false at row 0, and the forms its timer may run, none at row 0. In a row
of the effect:

- a stop makes the third false and the fourth none, its mapping column
  unread;
- a start lists transformation m in the start's form, m the kept mapping
  after the row where it is 1 to 127 and the source has a form; its
  forms become its form, or with `deferred` set on an effect a start
  runs, those forms and its form; and a start runs the effect;
- a remap lists the transformation of its mapping in each of the forms,
  where a start runs the effect and the mapping is 1 to 127;
- a recut leaves the four values as they are.

The pages are listed in effect order, each effect's in the order the
rows first list them, and each pair once.

### 3.5 The cuts

**3.5.1** A version 11 tune file has U cuts, 1 to 127. Cut n is a first
row F and a last row L, F at or below L (3.3.4). Number the cuts in
first-use order: row order, then timer order A to D. A start under the
whole table of its source selects cut 0, which has no entry (1.11.1); a
start under another cut, and a recut, select the number of their cut. Two
cuts of the same F and L are one cut. Versions 7 to 10 have no cut index.

**3.5.2** The long at 20 is Q, the offset of the cut index: a word U at Q,
then U entries of 8 bytes, entry n the rows of cut n:

| offset | bytes | meaning |
|---|---|---|
| Q | 2 | U, the cut count, 1 to 127 |
| Q + 2 + 8(n - 1) | 4 | F, the first row of cut n |
| Q + 6 + 8(n - 1) | 4 | L, the last row of cut n |

**3.5.3** Start the index at the first four-byte boundary at or after the
end of transformation T where bit 5 of the effects used is 1, and
otherwise of the name, or of the source index where the name is empty.
Fill alignment bytes with 0. The tune's table follows the index (3.3.1).

### 3.6 The claim list

**3.6.1** A tune file of version 16 has the *claim list*: the claims at
init, and N entries, each a claim or a restore of the timer of an effect
(2.3.3) at the end of the call that reads the entry's row, after the
call's last write (4.1.1, 4.2 step 5). The timer of an effect the list
names, among the claims at init or in an entry, is *explicit*, and the
timer of each other effect *implicit*, as YMXS defines the two for the
timers of a structure (YMXS, SPEC.md 1.10). The player claims each
implicit timer among the effects used at init and releases it at the stop
(4.1, 4.7). The long at 24 is P, the offset of the list:

| offset | bytes | meaning |
|---|---|---|
| P | 2 | N, the count of entries, 0 to 65,535 |
| P + 2 | 1 | the claims at init: bit i, 0 to 3, 1 where init keeps and claims the timer of effect i, and bits 7 to 4 0 |
| P + 3 | 1 | 0 |
| P + 4 + 6(n - 1) | 4 | the row of entry n, 0 to R - 1 |
| P + 8 + 6(n - 1) | 1 | the effect of entry n, 0 to 3 |
| P + 9 + 6(n - 1) | 1 | 0 where entry n is a claim, and 1 where it is a restore |

The entries are in ascending row order, within a row the restores before
the claims, and within each effects 0 to 3; two entries of one row, one
effect and one change are an error (3.3.4). Start the list at the first
four-byte boundary at or after the end of the cut index where bit 6 of the
effects used is 1, of transformation T where bit 5 is 1 and bit 6 is 0,
and otherwise of the name, or of the source index where the name is empty.
Fill alignment bytes with 0. The tune's table follows the list (3.3.1).

**3.6.2** The owner of each explicit timer is the host or the tune, read
in the list's order: after init the tune has the timer of each effect of
the claims at init, a claim makes the tune the timer's owner, and a
restore makes the host its owner. A claim of a timer the tune has, a
restore of a timer the host has, and an entry of row R or above are errors
(3.3.4). In a tune that repeats, the owner of each timer after the call
that reads row R - 1 is its owner at the frame of row RR in the first
pass, after the entries of the rows below RR, so each loop performs the
entries of rows RR to R - 1 from the same owners (4.5).

**3.6.3** A writer computes the list from the claims and the restores of
the structure (YMXS, SPEC.md 4.2 steps 3 and 5):

| the structure | the claim list |
|---|---|
| a claim at row 0 | bit i of the claims at init, effect i on the timer |
| a claim at row N, N 1 or more | a claim at the end of the call that reads row N - 1 |
| a claim at row RR of a tune that repeats to RR | as above, and a claim at the end of the call that reads row R - 1, the call before each loop |
| a restore at row N | a restore at the end of the call that reads row N |

Note: a claim comes at the end of the call before the frame of the claim
in the structure, after that call's last write, so every write of every
frame comes at the cycle from the start of the call at which a player
makes it where the list is empty. A tool can fill in claims and restores
of implicit timers, which makes them explicit (tools.md 4.8).

---

## 4. The frame

The player initializes once (4.1), processes a row on each host call
(4.2), and stops once (4.7). Each frame applies the current tune row,
reading only set columns and keeping values needed by later rows (R4.6).

### 4.1 Before the first frame

The host calls the player once with the tune, then once a frame at the
frame rate (3.3). The player, in order:

1. Read the version. Accept 7 to 9, 10 and 11 with transformation support,
   which reads cuts too, 12 with copy from frame, 13 to 15 with the sync,
   and 16 with the sync and the claim list (3.3.5; BINARIES.md 1.5).
   Otherwise report -1, leaving every register and timer unchanged. A
   reader accepts 7 to 16; for another version it reports the line of
   3.3.4 and produces an empty record (7.4).
2. Read R and RR of the tune's table and the effects used, and in version
   16 the claim list (3.6).
3. Resolve each source of the source index: its first row, and its loop
   row, row RR where it repeats and the end where it plays once (3.1.4);
   where bit 7 of the effects used is 1, index entry S as copy from frame
   (3.1.7).
4. Set the kept target, source, select, count, mapping and cut of each
   effect to 0, the running cut of each timer to 0, and its place to 0,
   the row number a start that moves no place keeps (1.8.4), with no start
   pending (4.8), and the frame value of each register to 0 (3.1.7); a
   tick before the first start on a timer writes the register of the
   target this leaves (5.2.1).
5. Read row 0, the current row.
6. At interrupt level 7, for each effect i the effects used names whose
   timer is implicit (3.6), 0 to 3 in order, claim its timer (2.3.3). Then
   for each effect of the claims at init, 0 to 3 in order, keep its timer
   and then claim it, at interrupt level 7 (2.3.3).

Every other timer, and every register of the YM2149, is left as it is
until a row sets it (YMXS, SPEC.md 4.1). The host keeps, before 4.1, and
restores, after 4.7, the vector, the control register and the enable and
mask bits of each implicit timer. The player keeps and restores each
explicit timer itself (3.6, 4.1.1, 4.7).

Note: a player reads the bound tune (BINARIES.md 1), whose first four
bytes are `YMXB`; it reports -1 at step 1 for other first four bytes, and
for an image of a variant other than 2.

**4.1.1 The claim list.** At the end of each call that reads a row, after
the call's last write, the player performs each entry of the claim list
whose row is that row, in the list's order (3.6), each at interrupt level
7: a claim keeps the timer of its effect and then claims it, and a restore
stops the timer, drops a start pending on it (4.8) and restores it
(2.3.3). While the host has an explicit timer, from init or a restore to
the next claim, the timer is a stopped timer where 4.4.1 tests whether it
counts. Every write of a frame comes at the cycle from the start of the
call at which a player makes it where the list is empty. A row *runs*
effect i where it sets the effect's source, control, mapping or cut
column, or its count column is other than 0 (4.3); a tool that fills in
the claims of implicit timers claims each before a row that runs its
effect (tools.md 4.8).

### 4.2 A frame

One call of the player, in order:

1. Where the tune has ended (4.6): report -1 and end, every register and
   timer left as it is.
2. Read the current row, columns 0 to 29, and 30 to 33 in version 10. In
   version 11 read 30 to 33, and 34 to 37 where the tune maps a value
   (3.3.5). In versions 12 to 15 read the groups the tune uses, and in
   version 15 the sync length columns (3.3.5).
3. For each effect 0 to 3 in order, perform 4.3 on its four columns, and
   five in version 10 (4.3.1), and in version 11 five or six (4.3.1,
   4.3.2).
4. Write the register columns (4.4).
5. In version 16, perform the entries of the claim list whose row is the
   row read (4.1.1).
6. Where the row is row R - 1 of a tune whose RR is R, the tune has
   ended (4.6); otherwise the current row is the row after it: n + 1 for
   row n below R - 1, and row RR after row R - 1 (4.5).
7. Report 0.

At step 3, a player processes only the effects marked in effects used;
a reader processes all four (7.3). Register writes follow effect
operations, other than the writes of a sync at a start, which are its
effect's (4.3 step 7).

**4.2.1** A tick falls between any two operations of a frame: between two
steps of 4.2, between two steps of 4.3, between 4.3 and 4.4, and between
two register writes of 4.4. A tick between two operations uses the updated
effects before it and the previous values of those after it. Seven
operations run whole against a tick: the two bytes of a register write
(4.4), a row becoming current at the targets of a sync (4.4.1), the write
of the target, the place, the loop row, in versions 10 and 11 the mapping
and in version 11 the cut at a start (4.3 step 3), the write of the
mapping at a remap (4.3.1), the write of the cut and the place at a recut
(4.3.2), the write of a select (4.3 step 5), which on a control register
two timers share is a read, a change and a write back, and steps 5 to 7
of an effect whose step 7 syncs a voice. A stop is two writes (2.3.3), and
a tick latched before the stop falls between them.

Note: a player that reads the row of the next frame at the end of a
call, after step 4, leaves the writes of every frame at one offset from
the host's clock; row 0 is then read at 4.1 step 5.

### 4.3 An effect's columns

For effect i, its target column T, source column S, control column K and
count column N, columns 14 + 4i to 17 + 4i, its mapping column M, column
30 + i in version 10 and unset in every row of versions 7 to 9, and in
version 11 column 30 + i where the tune maps a value and unset where it
maps none, its cut column X, column 30 + i or 34 + i in version 11
(1.11.1) and unset in every row of versions 7 to 10, and its timer (2.3),
in order:

1. Where K is set with bit 6 at 1 and bit 3 at 0: stop the timer
   (2.3.3).
2. Where T is set: the kept target is bits 6 to 0 of T. Where M is set and
   S is unset or set to 1 to 127: the kept mapping is bits 6 to 0 of M
   (1.10.3). Where X is set and S is unset or set to 1 to 127: the kept
   cut is bits 6 to 0 of X (1.11.3).
3. Where S is set and bits 6 to 0 are 0: drop the start pending on the
   timer (4.8), and stop the timer (2.3.3). Where S is set and bits 6 to 0
   are s, 1 to 127, with K set and bit 3 at 1, on a timer running with a
   source connected: the start is pending (4.8), the tick's mapping and
   the running cut are left as they are, and steps 4 to 6 keep the count
   and the select and write neither, and leave the place as it is. Where S
   is set and bits 6 to 0 are s, 1 to 127, otherwise: drop the start
   pending on the timer, and start source s. At interrupt level 7: the
   registers the timer's tick writes are the registers of the kept target;
   the tick's mapping is the kept mapping; the running cut is the kept
   cut; the place is the first row of that cut of source s where K is set
   with bit 5 at 1, and otherwise the row number the place has modulo R of
   source s, and the first row of the cut where that row is outside it
   (1.8.4); the last row and the loop row of the tick are those of the cut
   (1.11.4). From this step a tick of the timer reads source s, and where
   s is copy from frame, the frame values of the registers of the target
   (3.1.7). Where S is unset and M is set, a remap (1.10.2): the tick's
   mapping is the kept mapping, and from this step a tick of the timer
   writes through it; a start pending on the timer keeps the mapping of
   its row (4.8). Where S is unset and X is set, a recut (4.3.2), after
   the remap where M is set.
4. Where N is other than 0, or K is set with bit 4 at 1: the count is N,
   and the step writes it to the timer's data register and keeps it.
   Otherwise the count keeps the value it has, and where K is set with
   bit 6 at 1 the step writes that kept count to the data register.
5. Where K is set: write bits 2 to 0 of K, the select, to the timer's
   control register (1.9.4) and keep it. A stopped timer starts at this
   write on a whole period at the count its data register has.
6. Where K is set with bit 5 at 1, and S is unset or set to 0: the place
   is the first row of the running cut, row 0 under cut 0, in the source
   last started on the timer.
7. In versions 13 to 15, where step 5 started a stopped timer and the
   last start on the timer is on a target of a sync (4.4.1): sync the
   target's voice (1.12.3; YMXS, SPEC.md 3.9.5) at the voice's sync length
   in this row (1.12.2), to the values the next tick writes: the row of
   the source at the place, and of copy from frame the voice's frame
   values after this row, the row's value where the row sets the column
   and the frame value before it otherwise (3.1.7). Write 1 follows the
   select's write by the cycles from a timeout of the timer to write 1 of
   its tick (5.1), so the first tick syncs the voice a period after this
   sync. The place is left as it is.

A start writes the tick's target, place, loop row and, in versions 10 and
11, mapping, and in version 11 cut, as one operation against a tick, a
remap the tick's mapping, and a recut the running cut and the place
(4.2.1); where step 7 syncs a voice, steps 5 to 7 are one such operation.
With T, S and K unset, N at 0, and M and X unset, the effect continues
unchanged.

Note: step 4 before step 5 loads the count before the select starts a
stopped timer (YMXS, SPEC.md 3.4.1 and 8.4).

Note: without step 7 the voice keeps the period it had before the start
until the first tick, one period later (YMXS, SPEC.md 3.9.5).

**4.3.1** In versions 10 and 11, process mapping column M with source
column S:

- Stop, S set to 0: ignore M and preserve the kept mapping.
- Start, S set to 1 to 127: if M is set, replace the kept mapping with
  bits 6 to 0 of M. Use the resulting kept mapping for this start. An
  immediate start installs it at step 3; a deferred start captures it for
  installation at the source boundary.
- Remap, S unset and M set: after step 3 and before step 4, replace the
  kept and running mappings with bits 6 to 0 of M. Preserve any pending
  start's captured mapping.

An unset M preserves the kept mapping. Installing a deferred start uses
its captured mapping and preserves the kept mapping (1.10.3).

**4.3.2** In version 11, process cut column X with source column S:

- Stop, S set to 0: ignore X and preserve the kept cut.
- Start, S set to 1 to 127: if X is set, replace the kept cut with bits 6
  to 0 of X. Use the resulting kept cut for this start. An immediate start
  installs it as the running cut at step 3; a deferred start captures it
  for installation at the tick that performs it (4.8).
- Recut, S unset and X set: after step 3 and the remap of 4.3.1, and
  before step 4, replace the kept cut with bits 6 to 0 of X. On a running
  timer, the running cut is the kept cut, and where the place is outside
  it, the place is its first row; the next tick reads the row at the
  place, and its last row and loop row are those of the new cut (1.11.4).
  On a stopped timer the timer and the place are left as they are.
  Preserve any pending start's captured cut.

An unset X preserves the kept cut. Installing a deferred start uses its
captured cut and preserves the kept cut (1.11.3).

### 4.4 The register columns

The player writes the registers below in this order, each where the row
sets its column (1.1), one write a register: the register's number to
`$FFFF8800`, then the column's byte whole to `$FFFF8802`; the two bytes
are one operation against a tick (4.2.1). The register reads the bits it
has: eight for R0, R2, R4, R11 and R12, four for R1, R3, R5 and R13, five
for R6, R8, R9 and R10, and six for R7, whose bits 7 and 6 the player
writes as 1 (1.4.2). A row whose column 13 is `$AE` writes shape `$E`.

1. R0, then R1; R2, then R3; R4, then R5 (1.2).
2. R6 (1.5).
3. R11, then R12 (1.7).
4. R8, R9, R10 (1.3).
5. R7 (1.4).
6. R13 (1.6), which restarts the envelope.

A register the row leaves alone keeps its value (YMXS, SPEC.md 4.4). A
register an effect runs on is written as any other where the row sets its
column; rule 1 leaves such a column unset. A register copy from frame runs
on at this step is left to the ticks: the row sets its frame value
(3.1.7), the register keeps its value, and the next tick writes the frame
value (5.1).

Each register whose column the row sets has the row's value as its frame
value after the operations of 4.3 and no later than its place in the
order above, or from the operation of 4.4.1 where that operation sets it
(YMXS, SPEC.md 3.8.3). A player sets the frame values of a row one after
another, each as it writes the register or before the first register
write, and a tick falls between any two of these operations (4.2.1). So
a tick between two register writes reads, for a register later in the
order, the row's value or the one before it.

Note: on a 68000 the two bytes of a write are one `movep.w`.

**4.4.1 The sync.** In versions 13 to 15, before step 1, the row becomes
current at the targets of a sync, in one operation against a tick (4.2.1):
the row's sync lengths become the *current* sync lengths of the voices
(1.12.2, 5.1), and each register of the period of a voice that a target of
a sync runs on has the row's value as its frame value where the row sets
its column (3.1.7). A target of a sync runs on its voice where the last
start a frame or a tick performed on an effect's timer is on that target
(4.3 step 3, 4.8). Then the player syncs each voice whose bit 5 the row
sets (1.12.1) and on a register of whose period no effect runs at this
step, one after another in the order A, B, C, each with its current sync
length to its frame values after this row (3.1.7): the row's value where
the row sets the column, and the frame value before it otherwise (1.12.3).
Step 1 then leaves those registers as they are. An effect runs on a
register at this step where its timer counts and a tick of it writes the
register (5.1), copy from frame among them; its ticks sync the voice where
its target is a target of a sync (YMXS, SPEC.md 3.9.3). A tick due during
the syncs occurs after them (4.2.1).

Note: on a 68000 the operation is its writes alone at interrupt level 7: a
player reads the row and finds each value before it raises the level, so
a tick due during the operation waits for those writes and no longer.

### 4.5 The wrap

When RR is below R, the frame after row R - 1 reads row RR and performs it
as any row. The wrap preserves timers, places, running cuts, pending
starts and the kept target, source, select, count, mapping and cut of each
effect (4.1 step 4; YMXS, SPEC.md 4.5). YMXS, SPEC.md 6 rules 1(d) and
3(a) define the repeat row's operations on a running timer. In version 16
the call that reads row R - 1 performs its entries, and the next entry of
the list is then the first whose row is RR or above; the loop performs the
entries of rows RR to R - 1 again (3.6.2).

### 4.6 The end

A tune whose RR is R ends with row R - 1: the frame that reads it
reports 0, and every frame after it leaves the current row, every
register and every timer as it is and reports -1 (YMXS, SPEC.md 4.6).
Frames 0 to R - 1 read the R rows, and frame R on reports -1. A timer
running at the end runs on until the stop (4.7).

### 4.7 The stop

The host calls the stop once, after the last frame it requires. The
player, in order:

1. At interrupt level 7, for each effect the effects used names whose
   timer is implicit, 0 to 3 in order, release its timer (2.3.3); for each
   explicit timer the tune has, effects 0 to 3 in order, restore it and
   drop a start pending on it (2.3.3, 4.8), and leave each explicit timer
   the host has as it is.
2. Write R8, R9 and R10 as 0; then R13, R12 and so on down to R0 as 0;
   then R7 as `$FF`, every channel off and both port directions 1.
3. Where the player cleared bit 3 of the vector register at 4.1 (5.1.1),
   write the register back as 4.1 read it.

Every other timer is left as it is.

### 4.8 A deferred start

A start whose control column has bit 3 at 1, on a timer running with a
source connected, is *pending* on that timer from 4.3 step 3 (YMXS,
SPEC.md 3.5). Capture source s, the kept target after 4.3 step 2, the
start's mapping after 4.3.1, its cut after 4.3.2, the count and select
from steps 4 and 5, bit 6 of K, and the rule of its place: the first row
of its cut, row 0 under cut 0, where bit 5 of K is 1; and otherwise L + 1,
L the last row of the running cut at the tick that performs the start,
modulo R of source s, and the first row of its cut where that row is
outside the cut (1.8.4; YMXS, SPEC.md 3.5.3). Under cut 0, L + 1 is R of
the source running, the count of the rows it played. One start at most is
pending on a timer:

- a row that starts a source with bit 3 at 0, or with K unset, or that
  stops the timer through the source column, drops it (4.3 step 3);
- a second deferred start on the timer replaces it;
- a row that leaves the source column unset leaves it pending: the count
  and the select it writes are the running effect's, and so are the
  mapping of a remap and the cut of a recut, while the pending start keeps
  the mapping and the cut of its row (1.10.3, 1.11.3; YMXS, SPEC.md
  3.5.5).

While a start is pending, the last row of the running cut, row R - 1 under
cut 0, ends the source, a source that repeats included: the tick that
reads it performs the pending start (5.1 step 5). The wrap (4.5) and the
end (4.6) leave a pending start pending, and the stop (4.7) releases its
timer with it.

Note: under cut 0, the row source s begins at, with R the row count of the
source running, R' that of source s, and P the place a start at its frame
finds (1.8.4):

| R | R' | a start at its frame, bit 5 at 0 | a deferred start, bit 5 at 0 | either, bit 5 at 1 |
|---|---|---|---|---|
| 2 | 2 | P | 0 | 0 |
| 4 | 4 | P | 0 | 0 |
| 16 | 4 | P modulo 4 | 0 | 0 |
| 4 | 3 | P modulo 3 | 1 | 0 |
| 2 | 4 | P | 2 | 0 |
| 4 | 16 | P | 4 | 0 |

A deferred start on a stopped timer, or before the first start on it, is
a start with bit 3 at 0 (4.3 step 3). Whether the timer runs is read
against a tick together with the start becoming pending (4.2.1).

Step 7 at a tick that performs a pending start is left to a later
version, as a target of a sync started deferred is (rule 2(k), 8.10; YMXS,
SPEC.md 3.9.5).

---

## 5. The tick

### 5.1 A tick

A tick of a timer running an effect, in order (YMXS, SPEC.md 5.2). The
target is the effect's kept target at its start (4.3 step 3), and 2.1
names its registers and the column of the source each is written from
(2.1.1). The tick's mapping is the one a start or a remap sets, and its
cut the running cut a start or a recut sets (4.3 step 3, 4.3.2), or a
pending start at step 5, and 2.1.5 defines the byte written through the
mapping:

1. For each column of the source other than the column 2.1 names for the
   marker, in column order: write that column's register number to
   `$FFFF8800`, then the byte at the place in that column to
   `$FFFF8802`, whole, or the byte 2.1.5 defines for the column of the
   last value (3.2.2). A source of one column has that column alone, and
   step 2 writes it.
2. Write the register number of the marker's column to `$FFFF8800`, then
   the byte at the place in that column to `$FFFF8802`, whole, or the byte
   2.1.5 defines for the column of the last value.
3. Test whether the row is the last of the running cut: under a cut 1 to
   127, row L of the cut is the last, and the tick leaves bit 7 of the
   byte written at step 2 untested; under cut 0, where the source is
   counted (3.1.6), row R - 1 is the last, and where it is any other, a
   row whose byte written at step 2 has bit 7 set, the marker, is the
   last.
4. Where the row is before the last: the place is the row after it, in
   every column.
5. Where the row is the last and a start is pending on the timer (4.8):
   where its bit 6 is 1, stop the timer (2.3.3); write its count to the
   timer's data register and its select to its control register (1.9.4);
   from this tick the timer reads its source, on its target, through its
   mapping, under its cut, at its place, the kept mapping and the kept cut
   left as they are (1.10.3, 1.11.3), and no start is pending. Where the
   row is the last and none is pending: for a source that repeats, the
   place is the loop row of the cut, row RR under cut 0 (1.11.4); for a
   source that plays once, stop the timer (2.3.3). The timer is idle, the
   place stays at the last row of the cut, and each register keeps the
   value written until a row sets it.
6. Where bit 3 of the vector register `$FFFA17` is 1, software end of
   interrupt: clear the timer's in-service bit (2.3.2).

A tick of copy from frame (3.1.7) writes at steps 1 and 2 the frame value
of the register of each column in place of the byte at the place, R7's
with bits 7 and 6 at 1 (1.4.2), the target's last value through the tick's
mapping (2.1.5); at step 3 its row is the last of cut 0, the one row of
the source, so the place stays at row 0, and step 5 performs a start
pending on the timer.

A tick of a target of a sync, 25 to 27 (2.1), syncs its voice (1.12.3):
writes 1 to 3 come before step 1, step 1 writes the fine column as write
4, and step 2 the coarse nibble, the marker's column, as write 5. Its sync
length is the voice's current one (4.4.1), other than at the first tick
after the row becomes current at the targets of a sync (4.4.1), whose
sync length is the one current before that, unless the frame's row starts
the effect, syncs its voice at a start (4.3 step 7), or a start is pending
on the timer then (4.8). A tick of copy from frame before that operation
syncs to the frame values before the row, and one after it to the frame
values after the row (3.1.7). From write 1 to write 5 the tick runs at
its timer's interrupt level, which masks every other timer, so a tick of
another timer due then is served after it (5.1.2).

**5.1.1** A player runs the MFP in the mode the host leaves it, bit 3 of
`$FFFA17` at 1, and performs step 6. A player that clears bit 3 at 4.1,
automatic end of interrupt, omits step 6, keeps the interrupt level
through every tick, and writes the register back at 4.7 (BINARIES.md 2,
the flags word).

**5.1.2** A player performing step 6 may lower the interrupt level to 5
after step 5, so that a tick of a timer of higher priority nests in this
one; a tick of the same timer or of a lower one is served after it. Note:
a frame whose clock is a timer of higher priority nests there as well. A
drop before step 4 lets such a frame write the place of the tick's source
(4.3 steps 3 and 6), and step 4 then moves that place one row on.

### 5.2 The timer at a tick

A tick leaves its timer's data register unchanged and writes the control
register only to stop the timer (5.1 step 5). The next period uses the
current count; a count written by a row loads as YMXS, SPEC.md 3.3.5
defines. Ticks read source rows; frames read tune rows (4.2). A select
written before the first start breaks rule 4 and starts a timer with no
source connected, whose ticks 5.2.1 defines.

**5.2.1** Until the first start on it, a timer has no source connected
(1.8.3). A tick of such a timer, in order:

1. Write 0 to `$FFFF8800`, the register of the target 4.1 step 4 keeps
   (2.1).
2. Write `$80` to `$FFFF8802`.
3. Stop the timer (2.3.3).

A row that sets the target column moves the kept target and leaves the
register a tick writes as it is: a start writes that register (4.3 step
3). Rule 4(c) keeps a tune clear of such a tick.

---

## 6. The rules a writer satisfies

### 6.1 The rules and the player

A player assumes the six rules below and writes each column as the row has
it, so a tune that breaks a rule plays as its columns read. A check reads
rules 1 and 6 beside a recording, and in a tune file read alone the
source, mapping and cut columns against rule 2(b), the mapping and the cut
column of a stop against rule 3(c), and the cuts against rule 2(i) (6.4);
the rest of rules 2 to 5 bind the writer alone. Rule 1 encodes rule 1 of
the structure, rule 3 its rules 3 and 4, and rule 4 its rule 5 (YMXS,
SPEC.md 6); its rules 2 and 6 are satisfied in the structure a writer
encodes; rules 2, 5 and 6 here are this format's. A structure outside what
this version encodes is an error of the writer (6.5).

Terms: an effect *runs* from 4.3 step 3 of its start row until the first
of a stop on the effect, a later start on it, and, for a source that
plays once, the tick that reads its last row (YMXS, SPEC.md 6.2); its
timer is *stopped* from then until the next start. An effect runs on the
register of the kept target at its start.

### 6.2 The rules

**Rule 1: while an effect runs on a register R0 to R12, every row leaves
that register's column unset** (YMXS rule 1).

- 1(a) The start row leaves the column unset; the row that stops the
  effect may set it, and the register then reads the row's value.
- 1(b) Where one row stops an effect on a register and starts another
  on it, the row leaves the column unset.
- 1(c) R13 is outside the rule: a row may set column 13 while an effect
  runs on R13 (1.6.2).
- 1(d) An effect running when row R - 1 is read runs through the wrap
  (4.5), and the rows of the next pass are bound by 1(a).
- 1(e) A register copy from frame runs on is outside the rule: the rows
  set its column, and copy from frame reads its frame value (3.1.7; YMXS
  rule 1(e)).
- 1(f) Bit 5 of a coarse column is outside the rule: a row may sync a
  voice while an effect runs on its period, and the frame leaves that sync
  to the effect (4.4.1; YMXS rule 1(f)). The sync length columns are
  outside it too: a row sets the sync length of a voice an effect runs on,
  which the effect's ticks read (5.1).

**Rule 2: a row sets columns of the effects the tune records, with
numbers the maps assign.**

- 2(a) A row leaves the target, control, count, mapping and cut columns of
  an effect whose bit of the effects used (3.3) is 0 unset, and its source
  column unset or set to 0, a stop (YMXS rule 3(a)); a player leaves the
  columns of such an effect unread (4.2), and a reader records the stop
  (7.3). A writer leaves out a `Change` on the timer of such an effect, a
  timer outside the tune (YMXS, SPEC.md 1.10, 4.3).
- 2(b) A source column is 0 or 1 to S, S the source count (3.3); a target
  column is a target this version encodes, 0 to 24, and 25 to 27 in
  versions 13 to 15 (2.1); a mapping column is 0 to T, T the
  transformation count (3.4); a cut column is 0 to U, U the cut count
  (3.5). A source of C columns runs on a target of C registers (2.1.2).
- 2(c) A start whose target column is unset runs on the kept target, the
  last target column set on the effect in frame order, through the wrap
  (4.5). A writer reads the rows in order with the kept target of each
  effect, a target number or *open*, which differs from every number,
  open at row 0 and at the repeat row. It sets the target column on a
  start with a target that differs from the kept target, which is then
  the start's target; a start without a target leaves the column unset
  (2(l)).
- 2(d) A target of two registers names one column for the marker (2.1),
  so a source of two columns runs on the tone targets, on the noise
  targets or on `setEnvelope`, and on one of the three alone.
- 2(e) The marker's column of a target other than `setEnvelope` writes a
  register that reads seven bits or fewer, and every column beside it is
  a whole byte, as is every column of a counted source (3.1.6). A source
  on `setEnvelope` is counted, so both its columns are whole bytes
  (2.1.3), except a source of the marked form of 2.1.4, which versions 4
  and 5 wrote.
- 2(f) A counted source on `setR7` has bits 7 and 6 of every row set, the
  directions of the two I/O ports (1.4.2): a tick writes bits 7 and 6 of
  each row as the row has them (2.1.5), so a writer sets the two bits
  where a row's write reads them from the player. The structure's value
  for such a row is the mixer's six bits, 0 to 63 (YMXS, SPEC.md 5.1). A
  source a start on `setR7` maps through a transformation has its keys
  (YMXS, SPEC.md 3.6.5) in bits 5 to 0 of its rows: the row of key k is
  k + 192, the key with the two bits, and a key of 64 or more is an error
  of the writer (6.5). A source on `setR7` and on `setR0`, `setR2`,
  `setR4`, `setR11` or `setR12` is an error of the writer (6.5): a tick on
  that target writes the two bits of each row to its register.
- 2(g) An unset mapping column reuses the kept mapping, including after
  the wrap. To omit redundant column writes, track three values per
  effect in row order: *kept* for later starts, *running* for current
  ticks, and *pending* for a deferred start. Initially kept and running
  are 0 and pending is *none*. A value may also be *open*, unequal to
  every mapping number; pending may be a number, open or none. The rows
  alone cannot determine when a deferred start reaches its boundary.
  The mapping of a start is the number (3.4.1) of the part the timer
  keeps after its row for the last register of its target (YMXS, SPEC.md
  1.7), and the mapping of a change on a timer of the tune is the number
  of its part for the last register of the target the effect runs on,
  where it lists one. Apply these rules, writing the set bit and mapping
  number together:
  - a start writes it where its mapping differs from the kept mapping,
    which is then the start's mapping. A start with `deferred` clear
    makes the running mapping the start's and the pending mapping none; a
    deferred start makes the pending mapping the start's, and leaves the
    running mapping as it is where that is the start's mapping and opens
    it otherwise.
  - a change of the mapping on a timer of the tune, idle or running,
    writes it with the source column unset where its mapping differs from
    the running mapping, and is left out otherwise. A change written makes
    the kept mapping its mapping, and the running mapping its mapping
    where the pending mapping is none or its mapping, and open otherwise.
  - a stop leaves it unset (rule 3(c)), makes the pending mapping none
    and the running mapping the kept mapping.
  - the repeat row opens the three values of each effect a start or a
    change on a timer of the tune maps through a transformation, so the
    first start or change of the mapping at or after the repeat row
    writes the column. Every other effect keeps 0, and its mapping column
    is 0 in every row.
- 2(h) A start, and a change of the mapping on a timer of the tune, map
  the last value of the target alone (1.10.1); a part with a
  transformation for another value is an error of the writer (6.5). In
  the column of the last value, a source an effect maps through
  transformation n has keys of it, 0 to its last key (YMXS, SPEC.md
  3.6.5), each written as 2.1.5 reads it: the key in bits 6 to 0 of the
  marker's column of a marked source, 0 to 127; k + 192 for key k on
  `setR7` (rule 2(f)); the key, 0 to 255, in every other column. A key of
  128 or more in the marker's column is an error of the writer (6.5),
  except in a source of one column that every start maps through a
  transformation, which a writer writes counted (3.1.6).
- 2(i) Every cut 1 to 127 a start selects has its first and last rows in
  the rows of the source started, and every cut a change of the cut
  selects in the rows of each source a start on its timer starts (YMXS,
  SPEC.md 1.11). An unset cut column reuses the kept cut, including after
  the wrap. A writer reads the rows in order with three values an effect:
  the *kept* cut for later starts, the *running* cut for current ticks,
  and the *pending* cut for a deferred start, kept and running 0 and
  pending *none* at row 0; each value is a cut number or *open*, which
  differs from every number, and pending may also be none. The value of a
  start is 0 where it has no cut or its cut is the whole table of its
  source and the number of its cut otherwise, and the value of a change of
  the cut the number of its cut (3.5.1). It writes the set bit and the
  value together:
  - a start writes the column where its value differs from the kept cut,
    which is then the start's value. A start with `deferred` clear makes
    the running cut the start's and the pending cut none; a deferred start
    makes the pending cut the start's, and leaves the running cut as it is
    where that is the start's value and opens it otherwise.
  - a change of the cut on a timer of the tune, idle or running, writes
    the column with the source column unset where its value differs from
    the running cut, and is left out otherwise. A change written makes the
    kept cut its value, and the running cut its value where the pending
    cut is none or its value, and open otherwise.
  - a stop leaves the column unset (rule 3(c)), makes the pending cut none
    and the running cut the kept cut.
  - the repeat row opens the three values of each effect a start or a
    change on a timer of the tune runs under a cut 1 to 127, so the first
    start or change of the cut at or after the repeat row writes the
    column. Every other effect keeps 0, and its cut column is 0 in every
    row.
- 2(j) A start of copy from frame runs under cut 0 (3.1.7). Through
  transformation n, on a start or a change of the mapping on its timer
  while copy from frame is the last start on the timer in row order, the
  key of 2.1.5 of each value a row sets on the register of the target's
  last value, and of its frame value 0, is at most E - 1 of
  transformation n.
- 2(k) A start on a target of a sync, 25 to 27, runs through mapping 0
  under cut 0 and is not deferred, and while it runs no row changes the
  mapping of its timer to a transformation or changes its cut (section
  8). A start on `syncVoiceA` to `syncVoiceC`, YMXS targets 28 to 30, is
  an error of the writer (6.5).
- 2(l) A start runs with the target, the prescaler, the count and the
  parts the timer keeps after its row (YMXS, SPEC.md 1.7), and a column is
  one value a row. Where one of them differs between the first pass and
  the loop, the start leaves its column unset and the player reads the
  value it keeps there; a start where that value differs from the
  structure's in a pass is an error of the writer (6.5), and so is a start
  that writes the control column where the prescaler differs between the
  passes.

**Rule 3: a start sets bit 5 of the control column where the structure
sets `placeReset`, and bit 6 where it sets `timerReset`** (YMXS, SPEC.md
3.4).

- 3(a) A start with bit 5 at 0 leaves the place at its row number modulo
  R of the source it starts (1.8.4), on any kept target; a stop between
  two starts leaves the place as it is (YMXS, SPEC.md 3.4.3).
- 3(b) A timer is stopped before its first start, after a stop, and
  after its source that plays once has run out (5.1 step 5). A start on
  a stopped timer writes both rate columns (rule 4(e)), so it starts the
  timer on the select and the count with bit 6 at either value (4.3 step
  5; YMXS, SPEC.md 3.4.1).
- 3(c) A stop leaves the control column, the count column, the mapping
  column and the cut column unset.

**Rule 4: a row sets a rate column on the start row of its effect or
while the effect runs** (YMXS, SPEC.md 4.3).

- 4(a) The first start on an effect sets the control column and the
  count column: the kept select and count are 0 until a row sets them,
  and a start with bit 6 at 1 and the count column unset writes the kept
  count (4.3 step 4).
- 4(b) A start on a stopped timer sets the control column, with bit 6 as
  rule 3 fixes; a start on a timer counting at the kept select and count
  may leave both columns unset (1.8.4).
- 4(c) A row before the first start of an effect leaves both columns
  unset: a select written to a timer with its source disconnected starts
  it (5.2).
- 4(d) A deferred start sets the control column, bit 3 at 1 (4.8). Until
  the tick that performs it the timer counts at the rate of the effect
  before it, so the next row that sets a rate column of the effect sets
  both. That row can come before the tick or after it, so a rate it sets
  is known to a later row only where it equals the start's (4(e)).
- 4(e) A writer reads the rows in order with five values an effect: the
  kept select and the kept count, each a value of 1.9 or *open*, which
  differs from every value, 0 at row 0; the *pending* select and the
  pending count, the rate the tick of a deferred start can still set,
  each a value of 1.9, open or *none*, none at row 0; and whether the
  timer is *counting*, false at row 0. A control column it writes has
  the set bit, bit 6 the operation's `timerReset`, bit 5 its
  `placeReset`, bit 3 a start's `deferred`, bit 4 where the row writes a
  count of 0 (rule 5), and bits 2 to 0 the operation's select; a count
  column it writes is the operation's count.
  - the select and the count of a start are those of the prescaler and
    the count the timer keeps after its row, each open where it differs
    between the passes (2(l)). A start writes both columns where it sets
    `timerReset` or `placeReset`, where it is deferred, where the timer
    is not counting, or where its select differs from the kept select or
    its count from the kept count, and leaves both unset otherwise. A
    start with `deferred` clear then makes the kept select and count the
    start's, the pending two none, and counting true where its source
    repeats and false where it plays once; a deferred start opens the kept
    select and count, makes the pending two the start's, or none where the
    timer is idle before its row, and makes counting false (4(d)).
  - a change on a running timer of the tune writes the count column
    where it has a count that differs from the kept count, and the
    control column where it sets `timerReset` or `placeReset`, where it
    has a prescaler whose select differs from the kept select, or where it
    writes a count of 0, with the kept select where it has no prescaler.
    It then makes the kept select the one it has, or opens it where the
    pending select is open or another select, makes the kept count the
    one it has by the same rule, and leaves counting as it is. A change on
    an idle timer leaves both columns unset and the five values as they
    are: the timer stays idle, and the next start writes the values it
    keeps (YMXS, SPEC.md 4.3). A change that writes the control column at
    a row where the timer runs in one pass and is idle in the other, where
    the kept select is open, or, with `timerReset` and no count, where the
    kept count is open, is an error of the writer (6.5).
  - a stop leaves both columns unset (rule 3(c)) and makes counting
    false.
  - the repeat row opens the kept select where its value before the
    repeat row differs from its value after row R - 1, opens the kept
    count on the same condition, and makes counting false where its value
    before the repeat row differs from its value after row R - 1. A value
    equal to its value after row R - 1 is left as it is: the second pass
    starts from that value, as the first does. The value after row R - 1
    is the one the last operation of rows 0 to R - 1 that sets it leaves:
    for the kept select and count the last start or change on a running
    timer, for counting the last start or stop; where no row sets it, it
    is its value at row 0.
  - at the repeat row a pending select remains where its value after row
    R - 1 is equal to it or none, becomes that value where it is none, and
    is opened otherwise; the pending count follows the same rule. Their
    values after row R - 1 are those the last start of rows 0 to R - 1
    leaves, where a deferred start on an idle timer makes them its rate:
    the timer can run at that row in the loop.

**Rule 5: a row that sets a count of 0 sets bit 4 of the control column
with it.** A row that leaves the control column unset sets a count of 1
to 255, or leaves the count unset (1.9.1).

**Rule 6: the row count and the repeat row divide by the unit the table
packs at.** R divides by k, and RR where below R divides by k (DTX's
R5.6 and R5.11). A writer whose table divides by k packs it as it is;
otherwise it lengthens the table by 6.3. A writer adds the rows of 6.3 to
the structure, an unset row as an empty row, and encodes the padded rows
in order by rules 1 to 5, so a loop written again is encoded again; the
repeat row and row R - 1 of rules 2(c), 2(g) and 4(e) are those of the
padded rows.

### 6.3 The padding

An *unset row* leaves every column unset: the frame that reads it leaves
every register and every timer as it is, one frame long. In version 15 its
sync lengths are those of the row before it, so the ticks of its frame
have the lengths they had (1.12.2, 5.1).

Initial condition: the table has R rows and a repeat row RR, present, or
absent for a tune that plays once; the unit k is 2 or 4 (k = 1 divides
every table).

1. Where RR is present and RR mod k is other than 0: insert k - (RR mod
   k) unset rows before row RR, and RR increases by that count. Reported
   as `padded: N unset rows at row RR, before the repeat row, so the
   table packs at unit k`, N the rows inserted and RR the repeat row
   before the insert; `N unset row` for N = 1.
2. Where R, after step 1, mod k is other than 0: L is R - RR where RR is
   present, and 0 where absent.
   - Where L is 1 to 63: append the L rows of the loop, rows RR to
     R - 1 in order, again until R divides by k; the loop is then
     written T times in all, 2 or 4. Reported as `padded: the loop's L
     rows written T times, so the table packs at unit k`, `the loop's 1
     row` for L = 1 and `written twice` for T = 2.
   - Otherwise: append k - (R mod k) unset rows. Reported as `padded: N
     unset rows at row R, so the table packs at unit k`, R the row count
     before the append; `N unset row` for N = 1.

End: R and RR divide by k. The rows of the tune keep their order, with
the additions between and after them; a loop written again repeats its
rows, and an unset row adds one frame at its place with every effect
running through it.

Note: a frame added to a loop of fewer than 64 rows lengthens every pass
of the loop by a sixty-fourth or more, where the loop written again keeps
its period.

### 6.4 The check

A check reads a tune file beside the recording it encodes, one frame of
the recording a row, each row 6.3 added beside the frame it encodes. It
reports each condition below as its line: the first seven in table order
and, where one of them is reported, the rows left unread; the rest in row
order over the rows of the frames 7.4 names for an unnamed F, a row read
while fewer than 20 lines have been reported. Decimal figures are H, P,
R, N, X, M, C, W, V, F and J; Rn is a register; the model is the
registers and effects of section 4 after the row; F is the frame of the
recording the row encodes, and r the row's number.

A flag on effect i, 0 or 1, is a kind, 1 a SID voice, 2 a digidrum, 3 a
sinus SID and 4 a sync buzzer, a value, a target register, a select and a
count; it names source N, the source the writer produced from that kind and
value, or 0 for a kind 3, a digidrum outside the recording, or a source
past 127. A source produced from a digidrum plays once; its end row, for a
start at row r of a source of J rows at the flag's select, divisor D, and
count C, at H frames a second, is r + (J × D × counted(C) × H + 153,600 +
2,457,599) divided by 2,457,600, counted(C) the count the timer counts
down, 256 where C is 0 (1.9.1), the arithmetic exact (YMXS, SPEC.md
6.4).

| condition | reported as |
|---|---|
| the frame rate of the file is H and the recording's is P, H other than P | `the frame rate is H, not P` |
| the table has R rows, and the recording's frames with the rows 6.3 added are N, R other than N | `the table has R rows, not N` |
| the table repeats at RR and the recording at X, RR other than X | `the table repeats at RR, not X` |
| the file has N sources and the writer produced M from the recording, N other than M | `the file has N sources, not M` |
| source N's table has C columns of R rows, and the writer's source N has W rows, C other than 1 or R other than W | `source N is C columns of R rows, not one of W` |
| bit 7 of row R of source N is 1, R other than the last row | `source N row R is a marker` |
| bit 7 of the last row, R, of source N is 0 | `source N row R is not the marker` |
| row N is an unset row 6.3 added, and its frame writes Rn, n 0 to 12 (rule 6) | `N: a row that sets no column wrote Rn` |
| row N is an unset row 6.3 added, and its frame writes R13 (rule 6) | `N: a row that sets no column wrote R13` |
| for i 0 and 1 in order: the flag on effect i is a SID voice on Rt, the model's effect 1 - i runs on Rt a source produced from a digidrum, and the model's effect i runs source S, S other than 0 | `F: effect i runs source S under a drum on its voice` |
| otherwise, the flag on effect i names source N, N other than 0, and the model's effect i runs source 0; K the flag's kind | `F: effect i runs no source where the dump flags kind K` |
| otherwise, the flag on effect i names source N and the model's effect i runs source S on Rt at select P and count C, one of S, t, P and C other than the flag's N, t2, P2 and C2; K and V are the kind and value S was produced from, K2 and V2 those of N | `F: effect i runs source S (kind K value V) on Rt at P/C, not source N (kind K2 value V2) on Rt2 at P2/C2` |
| the flag on effect i is a digidrum naming source N, N other than 0, the model's effect i runs a source, and the row is other than a start on effect i | `F: the drum is not started` |
| the flag on effect i is absent or names source 0, and the model's effect i runs source S, S other than 0: a source produced from other than a digidrum, or from a digidrum with r at or past its end row | `F: effect i runs source S where the dump flags no effect` |
| the row sets the column of R8, R9 or R10, Rn, to V while the model's effect runs on Rn (rule 1) | `F: Rn's column is set to V while an effect runs on it` |
| after the row, Rn is V in the model and W in the recording's frame, n 0 to 12, V other than W, Rn outside the registers the model's effects run on; for R7, W has bits v and v + 3 set for each voice v, 0 to 2, whose volume register the model's effects run a source produced from a digidrum on | `F: Rn is V, not W` |
| the row writes R13 as V and the recording's frame has R13 as W, V other than W; or one of the two has R13 written and the other leaves it | `F: R13 written V, the dump writes W`, with `not written` for a row that leaves R13 and `does not write` for a frame that leaves it |

A check of a tune file read alone reads the source, mapping and cut
columns of every row against rule 2(b), the mapping and the cut column of
a stop against rule 3(c), and the cut of each start and recut against rule
2(i), and reports each condition below as its line, the rows in order and,
within a row, the effects in ascending order and the conditions of an
effect in table order: r the row, i the effect, N the number the column
has, S the source count, T the transformation count, 0 below version 10
and in version 11 where bit 5 of the effects used is 0 (3.4), U the cut
count, 0 below version 11 (3.5), s a source and R its rows, and G and L
the first and the last row of cut N; `1 source` for S of 1, `1
transformation` for T of 1, `1 cut` for U of 1 and `1 row` for R of 1.

| condition | reported as |
|---|---|
| row r sets the source column of effect i to N, above S (rule 2(b)) | `r: effect i starts source N, and the file has S sources` |
| in a file with mapping columns, row r sets the source column of effect i to 0, a stop, and sets its mapping column (rule 3(c)) | `r: effect i stops and sets its mapping column, and a stop leaves the mapping as it is` |
| otherwise, in a file with mapping columns, row r sets the mapping column of effect i to N, above T (rule 2(b)) | `r: effect i maps through transformation N, and the file has T transformations` |
| in version 11, row r sets the source column of effect i to 0, a stop, and sets its cut column (rule 3(c)) | `r: effect i stops and sets its cut column, and a stop leaves the cut as it is` |
| otherwise, in version 11, row r sets the cut column of effect i to N, above U (rule 2(b)) | `r: effect i runs under cut N, and the file has U cuts` |
| otherwise, in version 11, row r starts source s on effect i, or recuts effect i with s the source last started on it, and the kept cut after the row, N, 1 to U, has a last row L of R or above (rule 2(i)) | `r: effect i runs source s of R rows under cut N, rows G to L` |

### 6.5 Errors of a writer

A writer reports a structure outside what this version encodes as one
line, in place of a tune file: NAME a source's name, TARGET a target's
name, and each capital letter a decimal figure defined in its row. A row
N is a row of the structure, numbered before the padding of 6.3.

| condition | reported as |
|---|---|
| the structure has N sources, above 127 (2.2.2) | `the tune runs N sources, and a source column numbers 127` |
| a part of a start or a change selects N transformations, above 127 (3.4.1), and a start, or a change of the mapping on a timer of the tune, maps through a transformation (1.10.1, 3.3.5) | `the tune maps through N transformations, and a mapping column numbers 127` |
| the structure has N cuts that need a number, above 127: the distinct first and last rows of the starts under a cut other than the whole table of their source and of the changes of the cut on a timer of the tune (1.11.1, 3.5.1) | `the tune cuts through N cuts, and a cut column numbers 127` |
| row N starts TARGET, a target of a sync, under a cut other than the whole table of its source, or changes the cut of a timer whose last start before row N is on one (rule 2(k)) | `row N: TARGET runs under a cut, which this version leaves to a later one (SPEC.md section 8)` |
| row N starts TARGET, a target of a sync, deferred (rule 2(k)) | `row N: TARGET starts deferred, which this version leaves to a later one (SPEC.md section 8)` |
| row N sets a count C outside 0 to 255 (1.9.1) | `row N: a count of C, and the count column reaches 0 to 255` |
| row N performs a start, or a change of the mapping on a timer of the tune, with a part other than the identity for the register of value I of TARGET, I before the last value J (1.10.1); I the first such value; TARGET the target the start runs on, and for a change each target the effect may run on at row N in turn | `row N: the mapping maps value I of TARGET, and a mapping column maps its value J alone` |
| row N performs a start on TARGET, a target of a sync, or a change of the mapping on a timer of the tune whose target is one, through a transformation (rule 2(k)) | `row N: the mapping maps TARGET through a transformation, which this version leaves to a later one (SPEC.md section 8)` |
| row N starts Timer X on TARGET, `syncVoiceA` to `syncVoiceC`, YMXS targets 28 to 30 (rule 2(k)) | `row N: Timer X starts on TARGET, and the player has no routine for targets 28 to 30` |
| row N starts Timer X and writes its control column, and the prescaler the timer keeps after the row has the divisor D in the first pass and E in the loop, D other than E (rule 2(l)) | `row N: Timer X starts at the prescaler the timer keeps, divisor D in the first pass and E in the loop, and the control column of a row has one select` |
| row N starts Timer X and leaves the column of FIELD unset, FIELD `the target the timer keeps`, `the prescaler the timer keeps`, `the count the timer keeps` or `the transformation the timer keeps for Rn`, Rn the last register of the target; FIELD is A after the row in the first pass and B in the loop, each a target's name, `divisor D` or a number, and the value the player keeps there differs from it in a pass (rule 2(l)) | `row N: Timer X starts with FIELD, A in the first pass and B in the loop, and the player keeps another where the row leaves its column unset` |
| voice V, which a frame or a tick syncs, has the sync length A after row N in the first pass and B in the loop, A other than B (1.12.2) | `row N: voice V has a sync length of A in the first pass and of B in the loop, and a row has one sync length column a voice` |
| row N changes the mapping on Timer X, whose effect may run on TARGETS, the names joined by `or`, and the change lists parts of two numbers for their last registers, or a part for the last register of one and none for that of another (rule 2(g)) | `row N: Timer X changes the parts of an effect on TARGETS to other parts for their last values, and a mapping column is one number a row` |
| row N changes the rate on Timer X and writes its control column, and the timer runs in one pass and is idle in the other (rule 4(e)) | `row N: Timer X changes the rate of an effect that runs in one pass and is idle in the other, and a select written to an idle timer starts it` |
| otherwise, row N changes the rate on Timer X without a prescaler and writes its control column, and the kept select is open (rule 4(e)) | `row N: Timer X changes the effect at the prescaler it counts at, which the rows leave open, and the control column of a row has one select` |
| otherwise, row N changes the rate on Timer X with `timerReset` and without a count, and the kept count is open (rule 4(e)) | `row N: Timer X changes the effect with timerReset at the count it counts at, which the rows leave open, and bit 6 of the control column writes the kept count` |
| source NAME runs on two targets whose markers are columns A and B, A other than B (rule 2(d)) | `the source NAME runs on targets that mark column A and column B, and a source has one marker column (SPEC.md rule 2(d))` |
| source NAME runs on `setR7` and on TARGET, `setR0`, `setR2`, `setR4`, `setR11` or `setR12` (2.1.2, rule 2(f)) | `the source NAME runs on setR7 and on TARGET, and every row of a source on setR7 has bits 7 and 6 set (SPEC.md rule 2(f))` |
| a marked source NAME has the value V, above 127, in row R of column C, its marker's column (3.2.1) | `the source NAME has the value V in row R of column C, and bit 7 of the marker's column is the marker` |
| source NAME, which a start on `setR7` maps through a transformation, has the key K, above 63, in row R (rule 2(f)) | `the source NAME has the key K in row R on setR7, and a key on setR7 is 0 to 63` |
| source NAME has the value V, above 255, in row R of column C (3.2.1) | `the source NAME has the value V in row R of column C, and a column is one byte` |
| the rate is H, outside 1 to 65,535, the word at 6 (3.3) | `a frame rate of H, and the frame rate is a word, 1 to 65535` |

---

## 7. What a reader reports

### 7.1 The record

A reader reads a tune file (3.3) and performs the frames of section 4 with
every register write and each row's effect columns recorded in place of
the chips (R2.4): the figures of the tune once, then each frame's entry in
order; the ticks and the writes of a sync at a start (4.3 step 7) are
outside the record (YMXS, SPEC.md 7.1). The record is lines of JSON in
US-ASCII, one object a line, each line free of spaces, integers in
decimal, the keys of each object in the order this section lists them,
`true` and `false` as JSON defines them, and a line feed, byte 10, ending
every line (YMXS, SPEC.md 7.2).

### 7.2 The first line

`{"rate":H,"effects":E,"sources":[...]}`: `rate` the frame rate H (3.3);
`effects` the effects used E, the byte at 8 as a decimal integer, 0 to 31,
and 32 to 63 in version 10, where bits 7 and 6 are 0, 64 to 127 in version
11, where bit 7 is 0, 128 to 255 in version 12, and 0 to 255 in versions
13 to 16 (3.3); `sources` the sources in index order, source 1 first, copy
from frame left out (3.1.7), each `{"rows":[...],"repeat":RR}` with `rows`
one list of C times R integers, 0 to 255: the C columns of row 0, then
those of row 1, and so on, column 0 of a row first, each column read at
the stride 3.1.2 lays the table at; and `repeat` its RR as its DTX1 header
has it, an integer, RR equal to R included (3.1.4); `[]` where S is 0.
Note: the record of the structure writes `null` there for a source that
plays once (YMXS, SPEC.md 7.3). `rows` is every row of the table as the
table has it: the marker of a source that has one, a row with bit 7 set
before the last (3.2.1, 6.4), and the bytes of a counted source and of a
marked one alike, bit 31 of an index entry absent from the record (3.1.1).
A row reads in the order of its columns rather than the order a tick
writes them, which puts the marker's column last (2.1.1).

In version 10, and in versions 12 to 16 where bits 5 and 6 of E are 1 and
0, the line is
`{"rate":H,"effects":E,"sources":[...],"transformations":[...]}`, with
`transformations` the transformations in index order, transformation 1
first, each a list of its E entries, 0 to 255, entry 0 first (3.4). In
version 11, and in versions 12 to 16 where bit 6 of E is 1, the line is
`{"rate":H,"effects":E,"sources":[...],"cuts":[...]}`, with
`"transformations":[...]` before `cuts` where bit 5 of E is 1, and `cuts`
the cuts in index order, cut 1 first, each `{"first":F,"last":L}` (3.5).

### 7.3 A frame's entry

For a frame that reads a row, `{"result":0,"w":{...},"e":{...}}`, and
`{"result":0,"w":{...},"s":[...],"e":{...}}` where the row syncs a voice,
`even` or `lengths` after `w` and `s` where the version has one, and
`claims` and `restores` after them in version 16 where the frame has one:

- `w` is the registers whose column the row sets, those 4.4 writes and
  those it leaves to the ticks of copy from frame, keyed by number as
  text, `"0"` to `"13"`, in ascending numeric order, `"2"` before `"10"`,
  each with the value the register reads: for a column with a set bit, the
  byte masked to the register's width, four for R1, R3, R5 and R13, five
  for R6, R8, R9 and R10, and six for R7; for a column that fills its
  byte, the byte (1.1.3). Note: the width drops the marking bits of 1.1.2
  with the bits 1.1 leaves unassigned. A record reports the six bits of R7
  alone: a player writes bits 7 and 6 of that register as 1 (1.4.2), and a
  record leaves the two out, so R7's value here is 0 to 63. A register
  whose column the row leaves unset is absent, its bits 6 to 0 unread
  (1.1.1), and `{}` is a row that leaves every register column unset. A
  register an effect runs on is included where the row sets its column
  (6.1). Note: rule 1(a) keeps a writer clear of such a row, and a reader
  reports the one it reads.
- `s`, in versions 13 to 15, and in version 16 where bit 15 of the word at
  10 is 1, is the voices whose bit 5 the row sets (1.12.1), in the order
  A, B, C, each `"A"`, `"B"` or `"C"`, and is absent where the row syncs
  no voice. A voice whose sync the frame leaves to an effect (4.4.1) is
  among them: the record leaves the ticks out (7.1).
- `even`, in version 14, after `s`, is the voices whose bit 4 the row sets
  (1.12.2), in the order A, B, C, each as in `s`, and is absent where the
  row sets none.
- `lengths`, in version 15, and in version 16 where bit 14 of the word at
  10 is 1, after `s`, is the voices whose sync length in the row is above
  1 (1.12.2), in the order A, B, C, each keyed by its letter as in `s`
  with the sync length, 2 to 16, and is absent where the row has none.
- `claims`, in version 16, is the effects whose timers the claim list
  claims before the frame, at init for frame 0 and at the end of the call
  before it for every other frame (3.6), each its number, 0 to 3, in
  ascending order, and is absent where it is empty.
- `restores`, in version 16, is the effects whose timers the claim list
  restores at the end of the frame's call, each as in `claims`, and is
  absent where it is empty.
- `e` is the effects whose target, source, control or count column, or in
  versions 10 to 13 mapping column, or in versions 11 to 13 cut column,
  the row sets (1.1.3), regardless of the effects used byte (4.2); keyed
  by number as text, `"0"` to `"3"`, in ascending order; `{}` for a row
  that leaves every effect column unset. Each is

      {"target":t,"source":s,"select":p,"count":c,"timer":b,"place":b,"deferred":b}

  and in version 10

      {"target":t,"source":s,"select":p,"count":c,"timer":b,"place":b,"deferred":b,"mapping":m}

  and in versions 11 to 13

      {"target":t,"source":s,"select":p,"count":c,"timer":b,"place":b,"deferred":b,"mapping":m,"cut":u}

where each of `target`, `source`, `select` and `count` is the value kept
for the effect (4.3), which a row that leaves its column unset leaves as
it is: `target` the kept target after 4.3 step 2, 0 to 127; `source` the
number the last row that set the effect's source column set it to, 0 to
127, a row that sets a stop setting it to 0 (1.8.3), and 0 until a row
sets it; a row that stops the timer through its control column (4.3 step
1) leaves it as it is, and so does the tick that ends a source that plays
once; `select`, 0 to 7, and `count`, 0 to 255, the kept select and count
after 4.3 steps 4 and 5, 0 until a row sets them and kept through a stop;
`timer`, `place` and `deferred`, each `true` or `false`: where the row
sets the control column, `timer` is its bit 6, `place` its bit 5 and
`deferred` its bit 3 (1.9.2), and where the row leaves that column unset,
all three are `false`; `mapping`, 0 to 127, the kept mapping after the row
(1.10.3), 0 in every row of a version 11 to 15 tune where bit 5 of the
effects used is 0; and `cut`, 0 to 127, the kept cut after the row
(1.11.3), 0 in every row of a version 12 to 15 tune where bit 6 is 0.

For the first frame after the end (4.6), `{"result":-1}`, where the
record ends.

### 7.4 The length

The record is the first line and the frame's entry of each of frames 0 to
F - 1, F the frames the host requires, except that the record of a tune
that plays once ends with the frame's entry `{"result":-1}`. Where the
host leaves F unnamed, F is R + (R - RR) for a tune that repeats, one pass
and one loop, and R + 1 for one that plays once, R and RR the file's
(3.3). The record of a file with an error of 3.3.4 is empty, 0 bytes, and
the line a reader reports of that error is outside the record: a reader
writes the record to one stream, which has the record alone on it, and
reports that line on another. Two readers of one tune file over one F
produce one record, byte for byte.

### 7.5 The example

The record of `doc/conformance/tunes/plays-once.ymxr`: four rows at 50
Hz, RR equal to R, S 0, over the unnamed F of 7.4, five frames:

    {"rate":50,"effects":0,"sources":[]}
    {"result":0,"w":{"0":163,"1":2,"2":238,"3":14,"4":238,"5":14,"6":12,"7":56,"8":15,"9":0,"10":0,"11":0,"12":0},"e":{}}
    {"result":0,"w":{"0":142,"1":12,"6":28,"7":49,"8":12},"e":{}}
    {"result":0,"w":{"0":251,"1":4,"6":12,"8":13},"e":{}}
    {"result":0,"w":{"0":89,"1":2,"7":56,"8":15},"e":{}}
    {"result":-1}

Row 0 sets R11 and R12 to 0 with bits 6 and 5 of column 13 at 1 and its
set bit at 0 (1.6), so the frame's entry has `"11":0,"12":0` and R13 is
absent.

Frame 8's entry of `doc/conformance/tunes/retune.ymxr`, whose row sets
columns 14 to 17 to `$8D`, `$81`, `$E5` and `$3C`, a start of source 1 on
`setR13` at select 5 and count 60 with both resets, beside columns 0, 2,
4, 6, 10 and 11:

    {"result":0,"w":{"0":72,"2":56,"4":40,"6":8,"10":10,"11":24},"e":{"0":{"target":13,"source":1,"select":5,"count":60,"timer":true,"place":true,"deferred":false}}}

### 7.6 The conformance kit

[conformance/README.md](conformance/README.md) defines the test of a
reader: the record of each tune of the kit over the unnamed F of 7.4, that
of `mapped.ymxr`, a tune of version 10, of `cut.ymxr`, a tune of version
11, of `cuts.ymxr`, a tune of version 11, and of `copy-from-frame.ymxr`, a
tune of version 12, of `sync.ymxr`, a tune of version 13, of
`sync-targets.ymxr`, a tune of version 13, of `sync-volume.ymxr`, a tune
of version 13, of `sync-even.ymxr`, a tune of version 15, of
`sync-heads.ymxr`, a tune of version 15, of `sync-copies.ymxr`, a tune of
version 15, of `sync-starts.ymxr`, a tune of version 15, of
`sync-start-copies.ymxr`, a tune of version 15, of `claims.ymxr`, a tune
of version 16, and the empty record of `wrong-version.ymxr` included, each
with the sha256 and the length `MANIFEST.txt` lists.

---

## 8. What a later version defines

A player of this version is unconstrained in each item below. A number
missing from the list is a clause a version has defined, and the rest keep
their numbers: 8.1 is defined at 3.3.4, 8.4 at 1.8.4, 8.6 at 4.2.1 and
5.2.1, and 8.9 at 2.1.5 and 3.1.7.

**8.2** Targets 28 to 127 (2.1).

**8.3** A source of more than three columns or of values wider than a byte
(3.1.3), and a source (3.1.4) or a tune's table (3.3.3) whose RR is above
R.

**8.5** The unassigned bits and values: select 0 of a control column
(1.9.2), bit 4 of a coarse column in a version other than 14, and bit 5 in
a version before 13 and in version 16 where bit 15 of the word at 10 is 0
(1.2.2), bits 7 to 4 of a sync length column (1.12.2), bits 6 and 5 of
columns 6, 8, 9 and 10, bit 6 of column 7, bit 4 of column 13, bit 7 of
the effects used in a version before 12 and a source column above S (3.3),
a mapping column above T (3.4), a cut column above U (3.5), and a key
above the last key of its transformation (2.1.5).

**8.7** A mapping with a transformation for a value before the last of its
target (1.10.1).

**8.8** A cut of more than 65,535 rows (1.11), a counted source of more
than 65,535 rows (3.1), and a source of two or three columns of more than
65,534 rows (3.1.3).

**8.10** A target of a sync, 25 to 27, through a transformation, under a
cut 1 to 127, or started deferred, and step 7 of 4.3 at a tick that
performs a pending start (2.1, 4.8, rule 2(k)).
