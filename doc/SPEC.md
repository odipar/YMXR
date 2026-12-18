# The YMXR format

YMXR encodes YMXS tunes as DTX tables for the Atari ST. The YM2149
produces sound. The MC68901 (MFP) supplies the effect timers.

| Task | Sections |
|---|---|
| Decode a file | [Layout](#33-the-tune-file), [columns](#1-the-columns), [maps](#2-the-maps) |
| Play a tune | [Frame](#4-the-frame), [tick](#5-the-tick) |
| Encode and check a tune | [Writer rules](#6-the-rules-a-writer-satisfies) |
| Compare reader output | [Frame record](#7-what-a-reader-reports) |

[YMXS](https://github.com/odipar/YMXS/blob/main/doc/SPEC.md) defines
the tune, register values and playback rules. Here the file version
selects a row layout (3.3.5). Every column is one byte (R1.1).
With mapping, cut and sync length columns, version 15 uses
41 columns of the 128 R3.4 allows, each one byte, so a row is 41 bytes.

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

**Terms.** A *frame* is one player call (4.2). A *tick* is a timer
interrupt (5.1). A *row* is one table entry. Each *effect i* has a
group of columns (1.8) and a timer (2.3). The layout can also include
a *mapping column* (1.10) and a *cut column* (1.11) per effect.

| Operation | Columns set by the row |
|---|---|
| *Start* | Source 1 to 127 (1.8.3) |
| *Stop* | Source 0 (1.8.3) |
| *Remap* | Mapping set, source unset (1.10.2) |
| *Recut* | Cut set, source unset (1.11.2) |

The *kept* target, select and count are the last values set for each
effect (R4.6). See 1.10.3 for the *kept mapping* and 1.11.3 for the
*kept cut* and *running cut*. A timer's *place* is the source row to
read on the next tick (YMXS, SPEC.md 3.4.2).

A *recording* supplies the writer with frames. Each frame has R0 to R12,
optional R13 and an optional flag for each of effects 0 and 1 (6.4).

| Terms | Definition |
|---|---|
| *Transformation*, *entry*, *key*, *last key*, *identity*, *mapping* | YMXS, SPEC.md 3.6 |
| *Cut*, *whole table* | YMXS, SPEC.md 3.7.1 |
| *Copy from frame*, *frame value* | YMXS, SPEC.md 3.8, encoded in 3.1.7 |
| *Stopping*, *claiming*, *releasing*, *keeping* and *restoring* a timer | 2.3 |
| *Source index*, *index entry* | 3.1 |
| *Marker* | 3.2 |
| *Cut index* | 3.5 |
| *Claim list*, *explicit* and *implicit* timers | 3.6 |
| Row that *runs* an effect | 4.1.1 |
| *Unset row* | 6.3 |

---

## 1. The columns

Each row begins with registers R0 to R13, then effects 0 to 3.
Effect i occupies columns 14 + 4i to 17 + 4i. Append the groups
present in the selected layout (3.3.5) in this order.

1. Mapping. Column 30 + i selects the mapping for effect i (1.10).
2. Cut. Use column 34 + i with mappings or 30 + i without them (1.11).
3. Sync length. Append one column per voice (1.12.2).

Write 0 to unassigned bits. Skip them during playback (R6.2, section 8).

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

### 1.1 The set bit

**1.1.1** Except in 1.1.2 and 1.12.2, bit 7 is the set bit (R3.6). If
set, read bits 6 to 0 as specified for the column, even for a repeated
value. If clear, read only the flags required on every row (1.1.4,
1.12). Writers must encode the flags of 1.1.2 and 1.12 and clear
unassigned bits. Other unread bits may have either value.

**1.1.2** Nine columns use the full byte. A zero byte means unset unless
the companion bit marks an explicit zero (R3.7).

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

**1.1.3** Decode the byte and companion bit together. Write the register
only for a set column (4.3, 4.4).

| the column | the bit | the row |
|---|---|---|
| other than 0 | 0 or 1 | sets the column, whose value is the byte |
| 0 | 0 | leaves the column unset |
| 0 | 1 | sets the column to 0 |

**1.1.4** Read these bits independently of the column's set bit.

| Every row | Meaning |
|---|---|
| Coarse bit 6 | Fine byte zero |
| Column 13 bits 6 and 5 | Envelope period bytes zero |
| Coarse bit 5, versions 13 to 15 | Sync (1.12) |
| Coarse bit 4, version 14 | Sync length (1.12.2) |

A row can write a zero fine byte without writing the coarse byte (1.2),
or a zero envelope period byte without writing R13 (1.6). Read control
bit 4 only for a set control column. Otherwise count byte 0 means unset
(1.9). Read other value bits only for set columns.

### 1.2 Tone period

**1.2.1** Each voice has a fine and coarse pair, columns 0 and 1, 2 and
3, or 4 and 5. The fine byte supplies bits 7 to 0 of the twelve-bit
period to R0, R2 or R4. Coarse bit 6 marks an explicit zero (1.1.2).

**1.2.2** The coarse column:

| bit | meaning |
|---|---|
| 7 | the set bit |
| 6 | the fine column's 0 is a value (1.1.2) |
| 5 | in versions 13 to 15, the row syncs the voice (1.12); unassigned, 0, in every other version |
| 4 | in version 14, the voice's sync length is 2 (1.12.2); unassigned, 0, in every other version |
| 3 to 0 | bits 11 to 8 of the period, which reach R1, R3 or R5 |

**1.2.3** Set either byte independently or both together (YMXS, SPEC.md
2.2). Read the flags in 1.1.4 on every row.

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

**1.4.2** R7 bits 7 and 6 control I/O direction (YMXS, SPEC.md 2.4,
8.7). Frame writes set both to 1 on the ST (4.4 step 5). Readers report
bits 5 to 0 (7.3). A counted `setR7` tick writes the stored direction
bits (2.1.5, 5.1). Set both in the source (rule 2(f)).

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

**1.6.2** Read bits 6 and 5 on every row (1.1.4). A set column writes
R13 even during an effect (rule 1). Each write restarts the envelope
even at the same value (YMXS, SPEC.md 2.5). An unset column skips the
write. For copy from frame, update the frame value and leave writes and
restarts to ticks (4.4).

### 1.7 Envelope period

**1.7.1** Columns 11 and 12 supply bits 7 to 0 and 15 to 8 of the period
to R11 and R12 respectively. Set either or both. Column 13 bits 6 and 5
mark explicit zeros for 11 and 12 respectively (1.1.2, 1.1.3).

### 1.8 Effect

**1.8.1** Effect i uses the timer in 2.3. Starting at 14 + 4i, read
target, source, control and count (1.9). In version 10 column 30 + i is
a fifth, the effect's mapping column (1.10). Version 11 adds a cut
column at 30 + i without mappings or 34 + i with mappings (1.11).
Version 12 uses the same layout but omits cut columns for tunes without
cuts (3.3.5).

**1.8.2** Target bit 7 marks a new kept target in bits 6 to 0 (0 to 127,
2.1). Initially 0. Changing only this column leaves the running effect
on the target selected at its start (4.3 step 3).

**1.8.3** If source bit 7 is set, read bits 6 to 0.

- **1 to 127.** Start the indexed source (3.1) on the kept target at 4.3
  step 3. Use the mapping and cut kept after this row (1.10.2, 1.11.2).
  Each tick writes the target registers (5.1).
- **0 (byte `$80`).** Stop the timer. Preserve place, kept mapping and
  kept cut (1.10.3, 1.11.3).

**1.8.4** The place starts at 0 (4.1 step 4). At a start, if the control
column is set with bit 5 set, use the cut's first row (0 for cut 0).
Otherwise reduce the place modulo the new source's row count R. If
outside the cut, use its first row (1.11, YMXS, SPEC.md 3.4.3).

Update the rate from any set control or count column (1.9). To switch
sources at the current select and count on a running timer, set only the
source column.

**1.8.5** A stopped timer starts at the write of a select (1.9.4), bit 6
of the control column 1 or 0; rule 3 fixes the value a writer sets.

**1.8.6** Selecting the current source restarts it under 1.8.4. Effects
sharing a source have independent places (YMXS, SPEC.md 3.2.3).

### 1.9 Effect rate

**1.9.1** The count column supplies the timer data byte, 0 to 255 (YMXS,
SPEC.md 3.3.3). Read bit 4 only when the control column is set (1.1.2,
1.1.4).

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

**1.9.3** Setting control writes the select, both resets and bits 4 and
3 together. With control unset, write a count of 1 to 255 or leave it
unchanged. The timer continues as before. Rule 4 specifies when to set
each column.

**1.9.4** Write the select to the timer control register (2.3).

- A and B have separate registers. Put the select in bits 2 to 0 and
  clear bits 7 to 3.
- C and D share a register. At interrupt level 7, read it and preserve
  the other timer's nibble. For C set bits 6 to 4 and clear bit 7. For D
  set bits 2 to 0 and clear bit 3. Write the byte back.

Immediately before either byte write, read the timer data register. This
preserves the running count on hardware and supplies it to emulators
that reload the last count read on a mode change.

Select 0 stops the timer. Rows stop it through the source column
(1.8.3). For write order see 4.3. For effects on running and stopped
timers see YMXS, SPEC.md 3.3.5 and 3.4.1.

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

**1.11.1** A cut specifies inclusive source rows F to L (YMXS, SPEC.md
3.7.1). Cut 0 covers the whole table, 0 to R - 1. Cuts 1 to U use the
same bounds on every source that uses that cut index entry (3.5).
Versions 7 to 10 always use cut 0. In version 11, effect i uses column
30 + i without mappings or 34 + i with mappings (3.3.5).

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

A recut preserves source, target, mapping and rate. On a running timer,
move to the new first row only if outside the new cut (4.3.2). On a
stopped timer, change only the kept cut. With source unset and both
mapping and cut set, remap before recutting.

**1.11.3** Initially the *kept cut* and *running cut* are 0. Ticks use
the running cut. A start or recut updates the kept cut if the column is
set. Install it as the running cut at start (4.3 step 3) or on a running
recut. Stop and wrap preserve both. Leave the cut column unset on stop
(rule 3(c)).

A deferred start saves the kept cut after its row. A subsequent recut
changes both current cuts and moves the switch to the new last row. At
that row, install the saved cut as the running cut only (4.8).

**1.11.4** Advance from n to n + 1 until L. A nonrepeating source ends
there (5.1). Otherwise the *loop row* is RR if F ≤ RR ≤ L, else F. Cut 0
ends at R - 1 and includes every valid repeat row (3.1.4).

### 1.12 Sync

**1.12.1** In versions 13 to 15, read coarse bit 5 on every row, even
with both period columns unset (1.1.4). Set this bit in columns 1, 3 and
5 for voices A, B and C respectively when listed in `syncs` (YMXS,
SPEC.md 1.1, 3.9). Set each period column only if the row writes its
register.

**1.12.2** Encode each voice's *sync length* after the row, 1 to 16
steps (1.12.3, YMXS, SPEC.md 1.6, 3.9). Read it every row.

| Version | Length |
|---|---|
| 13 | 1 |
| 14 | 1 plus bit 4 of the voice's coarse column (1.1.4) |
| 15 | 1 plus bits 3 to 0 of the voice's *sync length column* |

In version 15, K starts at 30. Add 4 for each mapping or cut group
present (3.3.5). Use K, K + 1 and K + 2 for A, B and C. Encode length
minus 1 (0 to 15). Bits 7 to 4 are unassigned, including the usual set
bit.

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

**2.1.1** At a tick, write column i to target register i. Write full
bytes except for a transformed last value (2.1.5). Registers read only
their implemented bits (4.4). A marked source uses bit 7 of the
indicated column (3.2). For example, `setToneA` leaves all eight bits of
R0 available by marking the coarse byte. `setR0` alone lacks a spare
bit.

Write in column order with the marker column last, then test the last
byte written (5.1). For tone, voice and sync, this places fine before
coarse. For buzzer it places the period before the shape (YMXS, SPEC.md
3.1.1).

**2.1.2** Use one source column per target register (3.1.3, YMXS,
SPEC.md 3.2.1). For single-register targets use the following encodings.

| Register in `setRn` | Encoding |
|---|---|
| R1, R3, R5, R6, R8, R9, R10, R13 | Mark bit 7 (3.2.1). Count instead if every start transforms the source and any key is at least 128 (3.1.6). |
| R0, R2, R4, R7, R11, R12 | Count rows. All eight bits are significant (3.1.6). |

R7's tune column contains six bits (1.4.1). Set port direction bits 7
and 6 to 1 in every `setR7` source row (1.4.2, rule 2(f)).

**2.1.3** `setEnvelope` writes the low byte to R11 and the high byte to
R12 (YMXS, SPEC.md 2.5). Write a counted source (3.1.6). R12 accepts 0
to 255, so ticks cover the same period range as frames, 0 to 65,535
(1.1). Versions 4 and 5 used 0 to 127 before the last row (2.1.4).

The envelope
frequency is 2,000,000 / (256 x envelope period) (terminology.md 1.4):
period 32,767 is one cycle in 4.19 seconds and period 65,535 one in 8.39
seconds.

**2.1.4** Read legacy marked sources for this target (versions 4 and 5,
3.3.5) with the R12 value in bits 6 to 0 and the marker in bit 7. The
last tick writes the marker too, adding 32,768 to the encoded period.
Writers use counted sources.

**2.1.5** For the target's last value, read byte b at the source place.
Mapping 0 writes b unchanged. For mapping n, extract key k, read entry k
of transformation n, and construct the output below. Every earlier
source column is written unchanged.

| the column of the last value | the key k | the byte written |
|---|---|---|
| the marker's column of a marked source (3.2.1) | bits 6 to 0 of b | bits 6 to 0 of entry k, with bit 7 of b, the marker |
| the one column of a source on `setR7` (rule 2(f)) | bits 5 to 0 of b | bits 5 to 0 of entry k, with bits 7 and 6 of b, the port directions |
| any other column | b | entry k |

Preserve the source marker and port directions through lookup. Reserve
keys above E - 1 for a later version (8). For copy from frame (3.1.7), b
is the unmarked frame value. Use the ordinary column rule except on
`setR7`, where bits 7 and 6 are 1 (1.4.2).

### 2.2 The sources

**2.2.1** Store R rows in DTX1, one byte per column and one to three
columns matching every target (2.1.2, YMXS, SPEC.md 3.2.1). Repeat at RR
or play once (3.1).

**2.2.2** Select sources by index number 1 to 127 (1.8.3, 3.1). Advance
one source row per tick (5.1) and one tune row per frame (4.2).

**2.2.3** Copy from frame repeats one row at row 0. Read each target
register's frame value at the tick in target order (2.1). Its index
entry is 0 (3.1.7).

### 2.3 The timers

| effect | timer | control register | select bits | data register | vector | bit | enable, pending, in-service, mask |
|---|---|---|---|---|---|---|---|
| 0 | A | `$FFFA19` | 2 to 0 | `$FFFA1F` | `$134` | 5 | `$FFFA07`, `$FFFA0B`, `$FFFA0F`, `$FFFA13` |
| 1 | D | `$FFFA1D` | 2 to 0 | `$FFFA25` | `$110` | 4 | `$FFFA09`, `$FFFA0D`, `$FFFA11`, `$FFFA15` |
| 2 | B | `$FFFA1B` | 2 to 0 | `$FFFA21` | `$120` | 0 | `$FFFA07`, `$FFFA0B`, `$FFFA0F`, `$FFFA13` |
| 3 | C | `$FFFA1D` | 6 to 4 | `$FFFA23` | `$114` | 5 | `$FFFA09`, `$FFFA0D`, `$FFFA11`, `$FFFA15` |

**2.3.1** Claim timers in effect order (4.1). The bit applies to all
four interrupt registers in that row. Vector addresses assume a vector
table at 0. Effect 3 stops the operating system's 200 Hz clock on Timer
C. Effects 0 to 2 leave Timer C to the host.

**2.3.2** Clear a pending or in-service bit with one byte write, 0 for
that bit and 1 elsewhere. A written 1 preserves the bit. Use
read-modify-write for enable and mask bits.

Note: reading and writing back the pending register can lose another
timer's tick between bus cycles.

**2.3.3** Perform each sequence in order. Change only the selected
control nibble (select and bit above it).

| Operation | Sequence |
|---|---|
| *Stopping* | Clear the control nibble, then the pending bit. |
| *Claiming* (4.1) | Clear the nibble. Install the tick address (5.1) in the vector. Clear pending, set enable, then set mask. |
| *Releasing* (4.7) | Clear the nibble, enable, mask and pending, in order. |
| *Keeping* (3.6, 4.1.1) | Save the vector, control register, enable register and mask register. |
| *Restoring* (3.6, 4.7) | Stop the timer. Restore the host count as below, then the saved vector, enable bit, mask bit and control nibble. |

On restore, if the host specifies a count from 1 to 256 (BINARIES.md
5.2), write it to the stopped timer's data register, encoding 256 as 0.
This sets both current count and reload value.

**2.3.4** Clearing pending or enable between the MFP interrupt request
and the 68000 acknowledgement causes a spurious interrupt at vector
`$60`. Save the host handler, install `rte` during playback and restore
the handler afterwards.

---

## 3. Outside the table

Store the version, frame rate, effects used, name, source index and
sources once per tune (R5.6, 3.3). Include transformations from version
10 (3.4), cuts from 11 (3.5) and claims in 16 (3.6) as required by
3.3.5.

### 3.1 The source index

**3.1.1** For S sources (0 to 127), read entry n (1 to S) as four bytes
at I + 4(n - 1). Source number 0 means stop (1.8.3).

| Version (3.3) | I |
|---|---|
| 7 to 9 | 16 |
| 10 | 20 |
| 11 to 15 | 24 |
| 16 | 28 |

Bits 30 to 0 encode the DTX1 table offset. Bit 31 marks a counted source
(3.1.6). For copy from frame, entry S is zero (3.1.7).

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

**3.1.3** Require C = 1, 2 or 3 and W = 1 (2.1, 3.3.4). Match C to the
target width (rule 2(b)). Wider values are reserved (8). Column i starts
at 16 + i × align(R) in the DTX1 table (3.1.2, DTX, SPEC.md 2.2). Read
across columns at stride align(R). For odd R, write a zero padding byte
between columns.

**3.1.4** At row R - 1, perform any pending start first (4.8). Otherwise
repeat at RR if RR < R, or stop the timer if RR = R (5.1). For cuts 1 to
127, apply the same rule at the cut's last row and repeat at its loop
row (1.11.4).

**3.1.5** Number used sources from 1 by first start, in row order then
timer order A to D. Omit unused sources (YMXS, SPEC.md 1.9).

**3.1.6** Set index bit 31 for a counted source. Use full bytes without
markers and count R rows from the starting row (5.1). Clear bit 31 for
marked sources (3.2.1). Count these sources.

- Single columns requiring all eight bits (2.1.2).
- Both columns of `setEnvelope` (2.1.3).
- A single column with a key of 128 or more if every start uses a
  transformation (YMXS, SPEC.md 3.6.5). For a register with fewer than
  eight bits, identity on such a key is an error (YMXS, SPEC.md 3.2.2).

Versions 5 and 6 distinguished the first two cases in the version word.
Version 7 supports both (3.3.5).

**3.1.7 Copy from frame.** In version 12, and later versions with
effects used bit 7 set, select copy from frame by source number S (YMXS,
SPEC.md 3.8). Entry S is 0. The remaining entries point to S - 1 tables,
at most 126.

Each frame value starts at 0 (4.1 step 4). At frame step 4 (4.4), update
only set columns. For columns with a set bit, mask to register width
(7.3). For full-byte columns use the byte (1.1.3). Start under cut 0,
the whole one-row table (rule 2(j)). For a lookup, use the last target
register's frame value as the key (2.1.5).

### 3.2 The rows

**3.2.1** Each column stores one byte per row. Values must fit the
register (R5.3, YMXS, SPEC.md 3.2.2). A transformed last value stores a
key from 0 to the last key (2.1.5, rule 2(h)).

- **Marked.** In the marker column (2.1), store the value or key in bits
  6 to 0. Set bit 7 only on the last row, including a single-row source.
  Other columns use full bytes.
- **Counted.** Use full bytes throughout (3.1.6). For key k on `setR7`,
  store k + 192 (rule 2(f)).

**3.2.2** Write whole bytes, applying any transformation to the last
value (2.1.5). Each register reads its implemented bits (2.1.1). Test
for end after the writes (5.1).

| Case | End of pass |
|---|---|
| Cut 0, marked | Bit 7 in the marker column. Test every row. An early marker ends playback of that pass and fails the check (6.4). |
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
| 10 | 2 | Name offset, 0 for an empty name. In version 16 use bits 13 to 0 for the offset, bit 15 for sync (1.12) and bit 14 for sync length columns (1.12.2). |
| 12 | 4 | Table offset, DTX3, DTX4 or DTX5 (3.3.3) |
| 16 | 4 | From version 10, transformation index offset O if bit 5 is set, otherwise 0 (3.4) |
| 20 | 4 | From version 11, cut index offset Q if bit 6 is set, otherwise 0 (3.5) |
| 24 | 4 | Version 16 only, claim list offset P (3.6) |
| I | 4S | Source index entries 1 to S. Bit 31 marks a counted source (3.1.1). For copy from frame write 0 at entry S (3.1.7). |
| I + 4S | 2 to 256 | For a nonzero name offset, 1 to 255 UTF-8 bytes followed by a zero byte |
| on a long | | Transformation index and transformations if bit 5 is set (3.4) |
| on a long | | Cut index if bit 6 is set (3.5) |
| on a long | | Claim list in version 16 (3.6) |
| on a long | | Table, DTX3, DTX4 or DTX5 (3.3.3) |
| on a long each | | DTX1 source tables in order, 1 to S, or 1 to S - 1 if bit 7 is set (3.1.2, 3.1.7) |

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
| 16 | `$0010` | 28 | Claim list (3.6) |

**Effects used.** Set a bit when its condition applies. Clear it otherwise.

| Bit | Condition |
|---|---|
| i, 0 to 3 | A row starts effect i |
| 4 | A row defers a start (4.8) |
| 5 | Version 10, or a mapping in versions 11 to 16 (1.10) |
| 6 | Version 11, or a cut in versions 12 to 16 (1.11) |
| 7 | Version 12, or copy from frame in versions 13 to 16 (3.1.7) |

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
left empty. A reader reads an empty name where the word at 10, bits 13 to
0 of it in version 16, is 0 or at or past the file's end, and otherwise
the bytes from the word's offset to the first zero byte or the file's end.

**3.3.3** The tune's table is a complete DTX file of DTX3, DTX4 or DTX5
(DTX, SPEC.md 1, 2.4 to 2.6), header and payload: R rows, 1 upward, C =
30, 34 in version 10, 34 or 38 in version 11, 30, 34 or 38 in versions 12
to 14, 33, 37 or 41 in version 15, and in version 16 the C of version 13,
or of version 15 where bit 14 of the word at 10 is 1 (3.3.5), W = 1, RR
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
version 13, or of version 15 where bit 14 of the word at 10 is 1, and W a
width. A reader reads the transformation index in version 10 and in
versions 11 to 13 where bit 5 is 1, and the cut index in version 11 and in
versions 12 to 15 where bit 6 is 1. The offset at 12, each offset of 3.4,
the offset at 20 in versions 11 to 13, G and L, and in version 16 P and
the row of each entry are read as a number 0 to 4,294,967,295. The record
of such a file is empty (7.4), and a reader that reports a condition reads
no further field. A name offset other than I + 4S is a field a reader
follows (3.3.2).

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

**3.3.5** The version. A writer uses the first matching row.

| Condition | Version |
|---|---|
| Claim list entry or claim at init (3.6) | 16 |
| Sync length above 1 (1.12.2) | 15 |
| A row syncs a voice (1.12) | 13 |
| A row starts copy from frame (3.1.7) | 12 |
| A row selects a cut from 1 to 127 (1.11) | 11 |
| A row selects a transformation from 1 to 127 and every cut is 0 (1.10) | 10 |
| Otherwise | 9 |

**Reader and player support.** Readers accept versions 7 to 16. For
versions 3 to 6 (DTX2), report the error in 3.3.4. Convert the original
dump or tune structure again. A player needs the following support.

| Version | Player (4.1) |
|---|---|
| 7 to 9 | Base player |
| 10 and 11 | Transformations and cuts |
| 12 | Copy from frame |
| 13 to 15 | Sync |
| 16 | Sync and claim list |

**Versions 7 to 9.** A player for version 6 or earlier misreads a DTX3
table. In version 7, bit 3 of every control column is 0. A start with
bit 5 clear selects a source with the same row count as the previous
source, so the modulo operation in 1.8.4 leaves the place unchanged.

In version 9, bit 3 marks a deferred start (1.9.2). A version 7 player
reads it as 0. With bit 5 clear, the place continues the running
source's row count (4.8). Read version 8 as version 9. The original
version 8 rule used the running source's last row, R - 1, modulo the
new source's row count for a deferred start with bit 5 clear.

**Versions 10 to 12.** Each extends version 9. The offsets below are
in bytes. Report an unsupported version as in 3.3.4.

| Version | Long at 16 | Long at 20 | Source index begins at |
|---|---|---|---|
| 10 | Transformation index offset | First source index entry if present | 20 |
| 11 | Transformation index offset or 0 | Cut index offset | 24 |
| 12 | Transformation index offset or 0 | Cut index offset or 0 | 24 |

- **Mapping (3.4).** A row maps a value when it sets a mapping column
  to 1 to 127. Include four mapping columns, set bit 5 of the effects
  used and include the transformations. Version 10 requires mapping.
- **Cuts (3.5).** A row cuts a source when it sets a cut column to
  1 to 127. Include four cut columns after any mapping columns, set
  bit 6 and include the cut index. Version 11 requires cuts.
- **Copy from frame (3.1.7).** Version 12 requires a row that starts
  copy from frame. Set bit 7 and write 0 in source index entry S.
  Apply the version 11 rules for mappings and cuts when used.

**Versions 13 to 15.** A tune syncs a voice when a row syncs it at the
frame or starts an effect on target 25 to 27 (1.12, 2.1). Version 13
extends version 12. Read bit 5 of each coarse column on every row.
Set bit 7 of the effects used only for copy from frame. With bit 7
set, apply the version 12 copy rules, write 0 in index entry S and
include source tables 1 to S - 1. Otherwise include tables 1 to S.

Versions 14 and 15 each extend version 13 (1.12.2).

- In version 14, read bit 4 of each coarse column on every row for a
  sync length of 2 or 1. Writers use version 15 in place of 14.
- Version 15 adds three sync length columns after any mapping and cut
  columns.

**Version 16.** Use the version 13 layout, or version 15 if bit 14
of the word at 10 is set. Read bit 5 of each coarse column on every
row if bit 15 of that word is set. Otherwise reserve it (8). Apply
the corresponding sync rules.

Place the claim list (3.6) on a long after the last of the source
index, name, transformations and cut index present in the file.
Write its offset at 24. The source index begins at 28.

**Columns by feature.** Each optional group of four columns appears
only when used. Mapping columns precede cut columns.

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
| has a claim list | 16 | as version 15 where bit 14 of the word at 10 is 1, and as version 12 otherwise | as version 12 | as version 12 |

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

**3.6.1** In version 16, the long at 24 points to the *claim list* at P.
It contains initial claims and N entries. Each entry claims or restores
an effect's timer after the last write of the specified row's call
(2.3.3, 4.1.1, 4.2 step 5).

A timer listed at init or in any entry is *explicit*. All others are
*implicit* (YMXS, SPEC.md 1.10). Claim implicit timers in effects used
at init and release them at stop (4.1, 4.7).

| offset | bytes | meaning |
|---|---|---|
| P | 2 | N, the count of entries, 0 to 65,535 |
| P + 2 | 1 | the claims at init: bit i, 0 to 3, 1 where init keeps and claims the timer of effect i, and bits 7 to 4 0 |
| P + 3 | 1 | 0 |
| P + 4 + 6(n - 1) | 4 | the row of entry n, 0 to R - 1 |
| P + 8 + 6(n - 1) | 1 | the effect of entry n, 0 to 3 |
| P + 9 + 6(n - 1) | 1 | 0 where entry n is a claim, and 1 where it is a restore |

Sort by row, then restores before claims, then effect 0 to 3. Reject
duplicate triples (3.3.4). Align the list to the next four-byte
boundary, padding with 0. Use the first applicable end below.

| Condition | End of |
|---|---|
| Effects used bit 6 set | Cut index |
| Otherwise bit 5 set | Transformation T |
| Otherwise nonempty name | Name |
| Otherwise | Source index |

The tune table follows the list (3.3.1).

**3.6.2** After init, the tune owns the explicitly claimed timers and
the host owns the remaining explicit timers. Process entries in order.

- A claim transfers ownership from host to tune.
- A restore transfers ownership from tune to host.
- Reject a transfer to the current owner or an entry at row R or above
  (3.3.4).

For a loop, ownership after row R - 1 must match ownership before RR on
the first pass, after all entries below RR. Repeat entries RR through R
- 1 on every pass (4.5).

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

Note: at step 1 a player reports -1 if the bound tune's first four
bytes differ from `YMXB` or the image variant is below 3 (BINARIES.md
1.5). The supported variants are DTX3, DTX4 and DTX5 (3.3.3).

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

Process one host call in this order.

1. If the tune has ended (4.6), report -1 and return without changing
   registers or timers.
2. Read the current row, columns 0 to 29, and 30 to 33 in version 10.
   For later versions read all additional groups in the layout (3.3.5).
3. Apply the effect columns in order from effect 0 to 3 (4.3).
   Include mapping and cut columns when present (4.3.1, 4.3.2).
   A player processes the effects marked in effects used. A reader
   processes all four (7.3). A sync at a start occurs here (4.3 step 7).
4. Write the register columns (4.4).
5. In version 16, perform the claim list entries for this row (4.1.1).
6. After row n below R - 1, select n + 1. After row R - 1, mark the
   tune ended if RR equals R (4.6). Otherwise select RR (4.5).
7. Report 0.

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

For effect i, read target T, source S, control K and count N at 14 + 4i
to 17 + 4i. Read its mapping column M, column 30 + i in version 10 and
unset in every row of versions 7 to 9, and cut column X, unset through
version 10. From version 11, M is 30 + i when present and X is 30 + i
without M or 34 + i with M. Treat absent columns as unset (3.3.5).

Apply these steps to the timer in 2.3. For T, S, M and X, use bits 6 to
0 only when set.

1. If K is set with bit 6 set and bit 3 clear, stop the timer (2.3.3).
2. Keep any supplied T. Unless S specifies stop, keep any supplied M and
   X (1.10.3, 1.11.3).
3. Apply the source operation below.
4. If N differs from 0 or K is set with bit 4 set, write N to the data
   register and keep it. Otherwise retain the count and rewrite it if K
   is set with bit 6 set.
5. For set K, write and keep the select in bits 2 to 0 (1.9.4). A
   stopped timer starts a full period at the data register's count.
6. If K is set with bit 5 set and S is unset or 0, move to the first row
   of the last started source's running cut (row 0 for cut 0).
7. In versions 13 to 15, if step 5 started a stopped timer on a sync
   target, perform the start sync below (4.4.1).

**Step 3.** Apply the first matching case.

| S | Operation |
|---|---|
| Set to 0 | Discard any pending start and stop the timer (2.3.3). |
| 1 to 127, K set with bit 3 set, running timer with a connected source | Save a pending start (4.8). Preserve the running mapping and cut. In steps 4 to 6 keep count and select without writing either or moving the place. |
| Other start (1 to 127) | Discard any pending start and connect this source immediately. |
| Unset | Apply any remap (4.3.1), then any recut (4.3.2). |

For an immediate start, at interrupt level 7 install the kept target
registers, mapping and cut. Set the last and loop rows from the cut
(1.11.4). If K is set with bit 5 set, use the cut's first row. Otherwise
reduce the place modulo the new row count R and use the cut's first row
if outside it (1.8.4). Ticks now read that source, using the target
registers' frame values for copy from frame (3.1.7).

**Step 7.** Sync at this row's length (1.12.2, 1.12.3, YMXS, SPEC.md
3.9.5). Use the period the next tick will write without advancing the
place. For copy from frame use this row's supplied values and the
previous frame values for omitted columns (3.1.7). Delay write 1 after
the select by the same cycles as between timeout and write 1 of a tick
(5.1). The next sync follows one period later.

Each start, remap or recut updates its tick data atomically (4.2.1).
This includes target, place, loop row and any mapping or cut at start,
mapping on remap, and cut and place on recut. If step 7 applies, steps 5
to 7 are atomic too. With N zero and T, S, K, M and X unset, continue
unchanged.

Note: step 4 loads the count before step 5 starts a stopped timer (YMXS,
SPEC.md 3.4.1 and 8.4). Without step 7 the previous period would persist
until the first tick (YMXS, SPEC.md 3.9.5).

**4.3.1** For M in versions 10 and 11, and X in version 11 (4.3.2), use
these rules independently.

| Operation | Kept value | Running value |
|---|---|---|
| Stop | Ignore the column | Preserve |
| Immediate start | Replace if set | Install kept value at step 3 |
| Deferred start | Replace if set | Preserve until the switch. Save the kept value for that tick (4.8). |
| S unset, column unset | Preserve | Preserve |
| S unset, column set | Replace | Remap or recut before step 4 |

For a remap, ticks use the updated mapping from step 3. Preserve any
pending mapping. At the switch install the saved mapping and preserve
the kept mapping (1.10.3).

**4.3.2** Apply the same table to X. Recut after any remap. On a running
timer, replace the running cut and its last and loop rows (1.11.4). Move
the place to the first row only if outside the new cut. The next tick
reads that place. On a stopped timer, preserve timer and place. Preserve
any pending cut. At the switch install the saved cut and preserve the
kept cut (1.11.3).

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

For RR < R, read RR normally after R - 1. Preserve timers, places,
running cuts, pending starts and each effect's kept target, source,
select, count, mapping and cut (4.1 step 4, YMXS, SPEC.md 4.5). Apply
YMXS, SPEC.md 6 rules 1(d) and 3(a) at RR. In version 16, finish the
entries for R - 1, then replay entries for RR through R - 1 (3.6.2).

### 4.6 The end

If RR = R, frames 0 to R - 1 read their rows and report 0. From frame R,
report -1 and preserve the current row, registers and timers (YMXS,
SPEC.md 4.6). Running timers continue until stop (4.7).

### 4.7 The stop

The host calls stop once after its last required frame.

1. At interrupt level 7, release each used implicit timer in effect
   order 0 to 3 (2.3.3). In the same order, restore explicit timers
   owned by the tune and discard their pending starts (4.8). Leave other
   timers unchanged.
2. Write 0 to R8, R9 and R10, then 0 to R13 down to R0, then `$FF` to
   R7. This disables all channels and sets both port directions to 1.
3. If 4.1 cleared vector register bit 3 (5.1.1), restore the register
   read at init.

### 4.8 A deferred start

At 4.3 step 3, a start with control bit 3 set becomes *pending* if the
timer is running with a source connected (YMXS, SPEC.md 3.5). Save
source s, the target from step 2, mapping (4.3.1), cut (4.3.2), count
and select from steps 4 and 5, K bit 6 and the placement rule from K bit
5.

- **Bit 5 set.** Start at the new cut's first row, 0 under cut 0.
- **Bit 5 clear.** At the switch, use (L + 1) modulo the new source
  length. L is the running cut's last row at that tick. If outside the
  new cut, use its first row (1.8.4, YMXS, SPEC.md 3.5.3).

Each timer has at most one pending start. Another deferred start
replaces it. An immediate start (bit 3 clear or K unset) or a
source-column stop discards it. With S unset, changes to count, select,
mapping or cut affect playback but preserve the pending values (1.10.3,
1.11.3, YMXS, SPEC.md 3.5.5).

At L, perform the pending start even if the source repeats (5.1 step 5).
Wrap (4.5) and end (4.6) preserve pending starts. Stop (4.7) releases
the timer.

Note: under cut 0, L + 1 equals the running source length R. The table
shows the initial row for new length R' and place P at the frame
(1.8.4).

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

Use the target selected at the start (4.3 step 3), the active
mapping and the running cut. Starts, remaps and recuts update these
values (4.3, 4.3.1, 4.3.2). A pending start can replace the effect
at step 5. For each write, select the register at `$FFFF8800` and
write the byte at `$FFFF8802`. Use the byte at the place, applying
2.1.5 to the last value (3.2.2).

1. Write the source columns in order except the marker column (2.1).
   For a single column, proceed directly to step 2.
2. Write the marker column. It can differ from the last value column.
3. Test for the end of the cut. For cuts 1 to 127, compare the place
   with L and ignore bit 7. For cut 0 with a counted source (3.1.6),
   test for row R - 1. Otherwise test bit 7 of the byte written in
   step 2. A set bit marks the last row.
4. Before the last row, advance the place in every column.
5. On the last row, apply the first matching case.
   - **Pending start** (4.8). If bit 6 is 1, stop the timer (2.3.3).
     Write the count to its data register, then the select to its
     control register (1.9.4). Activate the pending source, target,
     mapping, cut and place. Preserve the kept mapping and kept cut
     (1.10.3, 1.11.3). Clear the pending start.
   - **Repeating source.** Move to the cut's loop row, RR for cut 0
     (1.11.4).
   - **Source that plays once.** Stop the timer (2.3.3). Leave the
     place at the last row and each register at its last value until
     a row sets it.
6. For software end of interrupt (bit 3 of `$FFFA17` set), clear the
   timer's in-service bit (2.3.2).

**Copy from frame (3.1.7).** At steps 1 and 2, use the frame values. Set
bits 7 and 6 on R7 (1.4.2) and map the last value (2.1.5). Step 3 always
finds the last row of cut 0. The place remains 0. Perform any pending
start at step 5.

**Sync targets 25 to 27 (2.1).** Perform sync writes 1 to 3 before step
1 (1.12.3). Step 1 writes fine (write 4) and step 2 writes coarse with
the marker (write 5). Keep the timer's interrupt level through writes 1
to 5. Serve other timers afterwards (5.1.2).

Use the current sync length (4.4.1), except on the first tick after a
row becomes current. That tick uses the previous length unless the row
starts the effect, syncs the voice at a start (4.3 step 7) or finds a
pending start (4.8). For copy from frame, use the old frame values
before the update and the new values afterwards (3.1.7).

**5.1.1** A player runs the MFP in the mode the host leaves it, bit 3 of
`$FFFA17` at 1, and performs step 6. A player that clears bit 3 at 4.1,
automatic end of interrupt, omits step 6, keeps the interrupt level
through every tick, and writes the register back at 4.7 (BINARIES.md 2,
the flags word).

**5.1.2** A player performing step 6 may lower the interrupt level to 5
after step 2, so that a tick of a timer of higher priority nests in this
one; a tick of the same timer or of a lower one is served after it.

### 5.2 The timer at a tick

Except when installing a pending start (5.1 step 5), a tick preserves
the data register and writes control only to stop the timer. The next
period uses the current count. A count written by a row loads as in
YMXS, SPEC.md 3.3.5. Ticks read source rows and frames read tune rows
(4.2). A select before the first start breaks rule 4 and starts a
timer without a connected source (5.2.1).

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

- 1(a) Leave the column unset on start. On stop, a row may write its
  value to the register.
- 1(b) If the stop row starts another effect on that register, leave the
  column unset.
- 1(c) R13 is exempt (1.6.2).
- 1(d) Continue running effects through wrap (4.5). Apply 1(a) on every
  pass.
- 1(e) Copy from frame is exempt. Rows set the frame value for ticks
  (3.1.7, YMXS rule 1(e)).
- 1(f) Coarse bit 5 and sync lengths are exempt. If an effect runs on
  the period, a row can mark a sync but the effect performs it (4.4.1,
  YMXS rule 1(f)). Ticks read the supplied length (5.1).

**Rule 2. Encode effects with their assigned numbers.**

- 2(a) If the effect's bit in effects used (3.3) is clear, leave all
  columns unset except an optional source 0 for stop (YMXS rule 3(a)).
  Omit `Change` on such timers (YMXS, SPEC.md 1.10, 4.3). Players skip
  the columns (4.2). Readers record the stop (7.3).
- 2(b) Use source 0 to S (3.3), target 0 to 24 plus 25 to 27 in versions
  13 to 15 (2.1), mapping 0 to T (3.4) and cut 0 to U (3.5). Match
  source columns to target registers (2.1.2).
- 2(c) An unset target reuses the last target set, even across wrap
  (4.5). Track the kept target per effect in frame order. Mark it *open*
  at row 0 and the repeat row. Open differs from every number. Write and
  keep a supplied target when it differs. Omit the column for starts
  without a target (2(l)).
- 2(d) A two-column source can serve only one target group because the
  marker column is fixed (2.1). The groups are tone, noise and
  `setEnvelope`.
- 2(e) The marker register reads at most seven bits. Other columns and
  all counted columns use full bytes (3.1.6). Count both `setEnvelope`
  columns (2.1.3), except in the marked layout of versions 4 and 5
  (2.1.4).
- 2(f) Set bits 7 and 6 in every counted `setR7` row. Ticks write these
  port directions directly (1.4.2, 2.1.5). Store the six mixer bits or
  key k (0 to 63) as k + 192 (YMXS, SPEC.md 5.1, 3.6.5). Reject keys ≥
  64. Reject sharing this source with `setR0`, `setR2`, `setR4`,
  `setR11` or `setR12`, which write those two bits too (6.5).
- 2(g) Track mappings per effect in row order. For a start use the part
  kept after its row for the target's last register (3.4.1, YMXS,
  SPEC.md 1.7). For a mapping change use the supplied part for the
  running target's last register, if present.

**Tracking mappings and cuts (2(g), 2(i)).** Apply this procedure
independently to each column. An unset column reuses the kept value
across frames and wrap. Track three values because a row alone cannot
establish the switch tick.

| Value | Use | Initial |
|---|---|---|
| *Kept* | Later starts | 0 |
| *Running* | Current ticks | 0 |
| *Pending* | Deferred start | None |

Each value can be open or a number. Only pending can also be absent.
Write the set bit and number together. For requested number v, process
the following cases.

- **Start.** Write v if different from kept. Keep v. For immediate
  starts set running to v and clear pending. For deferred starts set
  pending to v and mark running open unless it already equals v.
- **Change, idle or running.** Omit if v equals running. Otherwise write
  v with source unset and keep v. Set running to v if pending is absent
  or v, else open.
- **Stop.** Omit the column (3(c)), clear pending and set running to
  kept.
- **Repeat row.** Before processing the row, mark all three open for
  each effect that ever selects a transformation (for mappings) or a
  numbered cut (for cuts). This forces the next start or change to
  write. For effects that never select one, keep 0 and write byte 0
  throughout.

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
- 2(i) Check both bounds of each numbered cut (1 to 127) against the
  started source. For a recut, check every source started on that timer
  (YMXS, SPEC.md 1.11). Apply the tracking procedure in 2(g) to cuts. At
  a start, use 0 for an omitted or whole-table cut. Otherwise use its
  number. A recut always uses its number (3.5.1).
- 2(j) Start copy from frame under cut 0 (3.1.7). At start and on remaps
  while this remains the most recent start, check the last target
  register's initial 0 and every value set by a row. Each key (2.1.5)
  must be at most E - 1 for transformation n.
- 2(k) Start sync targets 25 to 27 immediately with mapping and cut 0.
  While running, preserve the cut and use only identity (8). Reject
  `syncVoiceA` to `syncVoiceC`, YMXS targets 28 to 30 (6.5).
- 2(l) Use the target, prescaler, count and parts kept after the start
  row (YMXS, SPEC.md 1.7). If a value differs between first pass and
  loop, omit its column. Reject any mismatch between the player's kept
  value and the structure on either pass. Also reject writing control
  when prescalers differ (6.5).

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
- 4(e) Track five values per effect in row order. Kept select and count
  start at 0. Pending select and count start absent and represent a rate
  a deferred start may still install. All four can also be *open*,
  unequal to any number (1.9). The *counting* flag starts false.

Write control with bit 7 set, bit 6 for `timerReset`, bit 5 for
`placeReset`, bit 4 for a zero count (rule 5), bit 3 for a deferred
start and bits 2 to 0 for the select. Write the operation's count in the
count column.

**Start.** Use select and count kept after the row, marking each open if
it differs between passes (2(l)). Write both columns for either reset,
deferral, counting false or a difference from either kept value.
Otherwise omit both.

| Start | Kept pair | Pending pair | Counting |
|---|---|---|---|
| Immediate | Start rate | Absent | True for repeating sources only |
| Deferred | Both open | Start rate unless previously idle, then absent | False (4(d)) |

**Change.** On an idle timer omit both columns and preserve all five
values. The timer stays idle. The next start writes the values retained
by YMXS (YMXS, SPEC.md 4.3). On a running timer:

- Write a supplied count if different from kept.
- Write control for either reset, a changed select or a zero count
  write. With the prescaler omitted, use the kept select.
- For each supplied field, keep the value unless the corresponding
  pending field is open or differs from it, in which case mark it open.
  Preserve counting.

Reject a control write if the timer runs on only one pass, the required
kept select is open, or `timerReset` needs an omitted count and the kept
count is open (6.5).

**Stop.** Omit both columns (3(c)). Set counting false.

**Repeat row.** Compare values before RR with those after R - 1. Keep
equal values. For differences, merge each field separately.

| Field | Final value comes from | If different |
|---|---|---|
| Kept select or count | Last start or change on a running timer | Mark open |
| Counting | Last start or stop | Set false |
| Pending select or count | Last start | If one is absent use the other, else mark open |

Use the initial value for a field never set. For the final pending pair,
include the rate of a deferred start even on an idle timer. It may be
running on the loop.

**Rule 5.** To write count 0, set control bit 4. With control unset,
write 1 to 255 or omit count (1.9.1).

**Rule 6.** Require R and any RR below R to be multiples of packing unit
k (DTX R5.6 and R5.11). Pack aligned tables unchanged. Otherwise pad the
structure first (6.3), using empty rows for unset rows. Encode every
padded row in order by rules 1 to 5, including each repeated copy of the
loop. Use the padded RR and R - 1 in 2(c), 2(g) and 4(e).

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

Read the tune file (3.3). Perform section 4, recording register writes
and effect columns in place of chip output (R2.4). Exclude ticks and
sync writes at a start (4.3 step 7, YMXS, SPEC.md 7.1).

Write the header once, then one entry per frame in order. Use US-ASCII
JSON, one object per line without spaces, decimal integers, JSON `true`
and `false`, and keys in the order below. End every line with a line
feed, byte 10 (YMXS, SPEC.md 7.2).

### 7.2 The first line

Begin with `{"rate":H,"effects":E,"sources":[...]}`. H is the frame
rate. In versions 7 to 9, E is the byte at 8 as a decimal integer,
0 to 31, and 32 to 63 in version 10, where bits 7 and 6 are 0.
For later versions use the same unsigned byte (3.3) with these ranges.

| Version | E |
|---|---|
| 11 | 64 to 127 (bit 7 clear) |
| 12 | 128 to 255 |
| 13 to 16 | 0 to 255 |

List sources in index order from 1, omitting copy from frame (3.1.7).
Use `[]` for an empty list. Each source is `{"rows":[...],"repeat":RR}`.

- `rows` contains C times R integers in 0 to 255. Read rows from 0 and
  columns from 0 within each row, using the stride in 3.1.2. Column
  order can differ from tick write order (2.1.1). Include every stored
  byte, including markers and any early bit 7 (3.2.1, 6.4). Omit index
  bit 31 for both marked and counted sources (3.1.1).
- `repeat` is the DTX1 integer RR (3.1.4). For play once, write R.
  The YMXS record uses `null` for this case (YMXS, SPEC.md 7.3).

Append fields after `sources` in this order, testing E (3.3).

| When | Key | Array in index order from 1 |
|---|---|---|
| Bit 5 set | `transformations` | Each transformation is an array of all entries, 0 to 255, starting at key 0 (3.4). |
| Bit 6 set | `cuts` | Each cut is `{"first":F,"last":L}` (3.5). |

### 7.3 A frame's entry

For each row write `{"result":0,"w":{...},"e":{...}}`. Between `w` and
`e`, insert the fields below in table order, omitting empty fields.
For example, a row with only syncs between those fields uses
`{"result":0,"w":{...},"s":[...],"e":{...}}`.

**Registers.** In `w`, include every set register column, even for an
active effect (6.1, rule 1(a)) or a write left to copy from frame ticks
(4.4). Omit unset registers (1.1.1). Use `{}` if all are unset. Sort
keys `"0"` to `"13"` numerically, `"2"` before `"10"`.

Use full bytes for the columns in 1.1.3. Mask other values to register
width, four for R1, R3, R5 and R13, five for R6, R8, R9 and R10, and
six for R7. This removes flags and unassigned bits. Report R7 as 0 to
63 even though the player sets bits 7 and 6 (1.4.2).

**Optional fields.** List voices as `"A"`, `"B"`, `"C"` in that order.
List effects as numbers 0 to 3 in ascending order. Version 16 flags
refer to the word at offset 10.

| Field | When available | Contents |
|---|---|---|
| `s` | Versions 13 to 15, or 16 with bit 15 set | Array of voices with coarse bit 5 set (1.12.1), including syncs left to effects (4.4.1) |
| `even` | Version 14 | Array of voices with coarse bit 4 set (1.12.2) |
| `lengths` | Version 15, or 16 with bit 14 set | Object keyed by voice for lengths above 1, with values 2 to 16 (1.12.2) |
| `claims` | Version 16 | Array of effects claimed before the frame, at init for frame 0 or at the end of the preceding call (3.6) |
| `restores` | Version 16 | Array of effects restored at the end of this call (3.6) |

**Effects.** In `e`, include each effect with a set target, source,
control, count, mapping or cut column (1.1.3), regardless of the effects
used mask (4.2). Use keys `"0"` to `"3"` in ascending order, or `{}` if
all effect columns are unset. The entry depends on the file version.

Versions 7 to 9

    {"target":t,"source":s,"select":p,"count":c,"timer":b,"place":b,"deferred":b}

Version 10

    {"target":t,"source":s,"select":p,"count":c,"timer":b,"place":b,"deferred":b,"mapping":m}

Versions 11 to 16

    {"target":t,"source":s,"select":p,"count":c,"timer":b,"place":b,"deferred":b,"mapping":m,"cut":u}

Unset columns preserve kept values. Report the three control flags as
booleans for this row only. All three are `false` if control is unset.

| Key | Value |
|---|---|
| `target` | Kept target after 4.3 step 2, 0 to 127 |
| `source` | Last set source, 0 to 127, initially 0. A source stop sets 0 (1.8.3). A control stop (4.3 step 1) or final tick of a play-once source preserves the number. |
| `select` | Kept select after 4.3 step 4, 0 to 7, initially 0 and retained through a stop |
| `count` | Kept count after 4.3 step 5, 0 to 255, initially 0 and retained through a stop |
| `timer` | Control bit 6 (1.9.2) |
| `place` | Control bit 5 |
| `deferred` | Control bit 3 |
| `mapping` | Kept mapping after this row, 0 to 127 (1.10.3), always 0 with E bit 5 clear |
| `cut` | Kept cut after this row, 0 to 127 (1.11.3), always 0 with E bit 6 clear |

For the first frame after the end (4.6), write `{"result":-1}` and end
the record.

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
