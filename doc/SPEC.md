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

**Conventions.** Cite clauses by number, steps as 4.3 step 2, and
section 6 rules as rule 1 or rule 1(a). Qualify other specifications
by project (YMXS, SPEC.md 3.4 or DTX, SPEC.md 1). `Note:` marks
informative text. For DTX 0.17.0, use the [table format][dtx] and
[calling convention][abi].

[dtx]: https://github.com/odipar/DTX/blob/v0.17.0/doc/SPEC.md
[abi]: https://github.com/odipar/DTX/blob/v0.17.0/doc/abi.md

- Ranges include both ends. `$` prefixes hexadecimal numbers.
- Bits run from 7 (most significant) to 0. Use big-endian fields.
  A word is two bytes and a long is four.
- Offsets count bytes from the file start. An offset *on a long* is
  divisible by 4.
- Section 1.1 defines *set* and *unset* columns.
- In reports `Rn` is a register. Other capital letters represent
  decimal numbers defined with each report.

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

Read the base columns first, then the optional groups in table order.
Use the version and header flags in 3.3.5. Number effects i from 0 to 3.

| Group | Columns | Effect i | First version |
|---|---|---|---|
| Registers | 0 to 13 | - | 7 |
| Effects | 14 to 29 | 14 + 4i to 17 + 4i | 7 |
| Mapping | 30 to 33 | 30 + i | 10 |
| Cut without mapping | 30 to 33 | 30 + i | 11 |
| Cut with mapping | 34 to 37 | 34 + i | 11 |
| Sync length | Next three, one per voice (1.12.2) | - | 15 |

| Layout | Bytes per row | Limit |
|---|---:|---|
| Full version 15 | 41 | R3.4 |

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
| 30 | effect 0 mapping, if present (1.10) |
| 31 | effect 1 mapping |
| 32 | effect 2 mapping |
| 33 | effect 3 mapping |
| 34 to 37 | effect 0 to 3 cut, at 30 to 33 without mappings (1.11) |
| 38 | voice A sync length, at 34 or 30 with one or both preceding groups absent (1.12.2) |
| 39 | voice B sync length, immediately after A |
| 40 | voice C sync length, immediately after B |

### 1.1 The set bit

**1.1.1** Except in 1.1.2 and 1.12.2, bit 7 is the set bit (R3.6). If
set, read bits 6 to 0 as specified for the column, even for a repeated
value. If clear, read only the flags required on every row (1.1.4,
1.12). Writers must encode the flags of 1.1.2 and 1.12 and clear
unassigned bits. Other unread bits may have either value.

**1.1.2** Nine columns use the full byte. A companion bit distinguishes
zero from unset (R3.7).

| Column | Companion column | Zero bit | Read bit |
|---|---|---|---|
| 0, 2, 4 | 1, 3, 5 respectively | 6 | Every row |
| 11 | 13 | 6 | Every row |
| 12 | 13 | 5 | Every row |
| 17, 21, 25, 29 | 16, 20, 24, 28 respectively | 4 | Only when control is set |

**1.1.3** A nonzero byte always sets its value. A zero byte sets 0
only with the companion bit read as 1. Otherwise skip the write
(4.3, 4.4).

**1.1.4** Read coarse bit 6 and column 13 bits 6 and 5 even when
their columns are unset. Thus a row can set a fine or envelope
period byte to zero independently of coarse or R13 (1.2, 1.6).
Also read coarse bit 5 for enabled syncs and bit 4 for version 14
on every row (1.12). Read remaining value bits only when set.

### 1.2 Tone period

**1.2.1** Each voice has a fine and coarse pair, columns 0 and 1, 2 and
3, or 4 and 5. The fine byte supplies bits 7 to 0 of the twelve-bit
period to R0, R2 or R4. Coarse bit 6 marks an explicit zero (1.1.2).

**1.2.2** The coarse column:

| bit | meaning |
|---|---|
| 7 | the set bit |
| 6 | the fine column's 0 is a value (1.1.2) |
| 5 | Sync this voice when enabled (1.12.1). Otherwise write 0. |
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

**1.3.2** Leave the column unset while an effect runs on the register.
The stop row may set it (rule 1). For copy from frame, set the column
on each frame value update. Ticks write the register (4.4).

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

**1.8.1** For effect i use the timer in 2.3. Read target, source,
control and count in order (1.9). Read mapping (1.10) and cut (1.11)
when present. Section 1 lists their positions.

**1.8.2** Target bit 7 marks a new kept target in bits 6 to 0 (0 to 127,
2.1). Initially 0. Changing only this column leaves the running effect
on the target selected at its start (4.3 step 3).

**1.8.3** If source bit 7 is set, read bits 6 to 0.

- **1 to 127.** At 4.3 step 3, start the indexed source (3.1) or save
  a pending start (4.8). Use the target, mapping and cut kept after
  this row (1.10.2, 1.11.2). Each tick writes the target registers (5.1).
- **0 (byte `$80`).** Stop the timer. Preserve place, kept mapping and
  kept cut (1.10.3, 1.11.3).

**1.8.4** The place starts at 0 (4.1 step 4). At a deferred
switch use L + 1 as the incoming place (4.8). At any start with the
control column and bit 5 set, use the new cut's first row (0 for cut 0).
Otherwise reduce the place modulo the new source's row count R. If
outside the cut, use its first row (1.11, YMXS, SPEC.md 3.4.3).

Update the rate from any set control or count column (1.9). To switch
sources at the current select and count on a running timer, set only the
source column.

**1.8.5** Writing a select starts a stopped timer regardless of control
bit 6 (1.9.4). Rule 3 specifies the bit value.

**1.8.6** Selecting the current source restarts it under 1.8.4. Effects
sharing a source have independent places (YMXS, SPEC.md 3.2.3).

### 1.9 Effect rate

**1.9.1** Count is the timer data byte (0 to 255). A nonzero count
always sets it. Zero means unset unless control is set with bit 4
set, in which case write 0 for 256 steps (1.1.2, YMXS, SPEC.md 3.3.3).

**1.9.2** Read bits 6 to 0 only for set control (1.1.1).

| Bit | Meaning |
|---|---|
| 7 | Set |
| 6 | `timerReset`. Stop, write count, then select (4.3). |
| 5 | `placeReset`. Use the cut's first row, 0 for cut 0 (1.11). |
| 4 | Count byte 0 sets the count (1.9.1). |
| 3 | `deferred`. On a running timer switch at the last tick of the running cut (4.8). |
| 2 to 0 | Select 1 to 7 for divisors 4, 10, 16, 50, 64, 100, 200 respectively. Reserve 0 (8). |

See YMXS, SPEC.md 3.3.2, 3.4.1, 3.4.3 and 3.5.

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

**1.10.1** With effects bit 5 clear, use mapping 0 throughout. If set,
read column 30 + i for effect i (3.3). Mapping 0 is identity. Mapping
n transforms only the target's last value through transformation n.
Write earlier values unchanged.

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
With effects bit 6 clear, use cut 0 throughout. If set, read column
30 + i without mappings or 34 + i with mappings for effect i (3.3.5).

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

**1.12.1** Sync is enabled in versions 13 to 15 and in version 16 with
bit 15 of the word at 10 set (3.3). Read bit 5 of columns 1, 3 and 5
on every such row, even with both period columns unset (1.1.4). Set it
for voices A, B and C respectively when listed in `syncs` (YMXS,
SPEC.md 1.1, 3.9). Set each period column only for a register write.

**1.12.2** Encode the *sync length* of each voice after every row,
including rows without a sync. Start at 1 step. Apply each YMXS
length change before encoding that row and retain the length across
wrap (YMXS, SPEC.md 1.6, 3.9). Read 1 to 16 steps as follows.

| Version | Length |
|---|---|
| 13 | 1 |
| 14 | 1 plus bit 4 of the voice's coarse column (1.1.4) |
| 15 | 1 plus bits 3 to 0 of the voice's *sync length column* |
| 16 | As in 15 if bit 14 of the word at 10 is set, otherwise 1 |

For length columns, start K at 30. Add 4 per mapping or cut group
present (3.3.5). Write length minus 1 (0 to 15) at K, K + 1 and K + 2
for A, B and C. Bits 7 to 4 are unassigned, including the usual set bit.

**1.12.3** For a *sync* of length n, use the voice's fine and coarse
registers. Use R0 and R1 for A, R2 and R3 for B or R4 and R5 for C.

| Write | Time | Register | Value |
|---|---|---|---|
| 1 | Start of sync | Fine | 2 |
| 2 | Less than one step after write 1 | Coarse | 0 |
| 3 | Exactly 2n steps after write 1 | Coarse | 15 |
| 4 | Less than one step after write 3 | Fine | New fine value |
| 5 | Less than one step after write 4 | Coarse | New coarse value |

One tone generator *step* lasts 8 cycles of the 2 MHz chip clock, or 32
cycles of an 8 MHz 68000 (YMXS, SPEC.md 3.9). Register values do not
change the order or timing.

- At a frame, sync the marked voices in turn. Use each voice's length from
  the row (4.4.1).
- At a tick on targets 25 to 27, use the length in 5.1 (2.1).
- When a select starts a timer on one of those targets, use the row's
  length (4.3 step 7).

Note: each step increments the tone counter. At or above the period, the
square wave flips and the count returns to 0. Treat period 0 as 1 (YMXS,
SPEC.md 3.9).

Write 1 preserves the coarse value and sets the fine value to 2. Write 2
sets the period to 2. On the ST the square wave flips n times before write
3, regardless of the initial count or phase.

| Before write 2 | Steps at period 2 | Flips at period 2 |
|---|---:|---:|
| One step flips the wave and clears the count | 2n - 1 | n - 1 |
| One step leaves the wave unchanged and the count at 1 or more | 2n - 1 | n |
| No step | 2n | n |

Write 3 sets the period to 3,842. Write 4 sets it to 3,840 plus the new
fine value. Both exceed the count through write 5. The counter continues
from write 3 and the next flip occurs at the new period. For the length
that preserves the restart level, see YMXS, SPEC.md 3.9.

Note: on an STE the sound chip and CPU use separate clocks. A step lasts
32.0425 CPU cycles. If write 2 follows write 1 within 30 cycles, the wave
flips n times with one exception. At count 0 on write 1, the wave flips n
- 1 times for 0.266n% of initial phases.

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

One envelope cycle lasts 256 × period / 2,000,000 seconds
(terminology.md 1.4).

| Envelope period | Seconds per cycle |
|---|---|
| 32,767 | 4.19 |
| 65,535 | 8.39 |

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

**3.1.1** For S sources (0 to 127), read entry n (1 to S) as a long
at I + 4(n - 1). Use the source index offset I for the file version
(3.3). Bits 30 to 0 encode the DTX1 offset. Bit 31 marks a counted
source (3.1.6). For copy from frame, entry S is zero (3.1.7). Source
number 0 means stop (1.8.3).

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
| 16 | (C - 1) × stride + R | C columns in order, R bytes each, with padding only between columns (3.1.3) |

**3.1.3** Require C = 1, 2 or 3 and W = 1 (2.1, 3.3.4). Match C to the
target width (rule 2(b)). Wider values are reserved (8). Round R up
to an even number for the stride (DTX, SPEC.md 2.2). For odd R write
one zero byte between columns. Row n of column i is at byte
16 + i × stride + n from the DTX1 header, with both indices from 0.
Align the next table separately (3.3.1).

**3.1.4** After writing the last row of the cut (R - 1 for cut 0),
perform any pending start (4.8). Otherwise stop if RR = R or continue
at the loop row (1.11.4, 5.1).

**3.1.5** Visit starts by row, then timer A to D. Number nonzero
YMXS sources from 1 on first use. Omit unused sources and keep
duplicates distinct (YMXS, SPEC.md 1.9). For YMXS source 0 append
one final zero index entry, included in S. Encode every such start
with source S (3.1.7). YMXR source 0 stops the timer.

**3.1.6** Choose the encoding once per source across all its starts.
Set index bit 31 for a counted source. Use full bytes without
markers. For cut 0, count from the starting row through R - 1. For
other cuts end at L (5.1). Clear bit 31 for marked sources (3.2.1).
Count these sources.

- Single columns requiring all eight bits at any start (2.1.2).
- Both columns of `setEnvelope` (2.1.3).
- A single column with a key of 128 or more if every start uses a
  transformation (YMXS, SPEC.md 3.6.5). For a register with fewer than
  eight bits, identity on such a key is an error (YMXS, SPEC.md 3.2.2).

Versions 5 and 6 distinguished the first two cases in the version word.
Version 7 supports both (3.3.5).

**3.1.7 Copy from frame.** With effects bit 7 set (version 12 and
optionally later versions), source S copies frame values (YMXS,
SPEC.md 3.8). Entry S is 0. Entries 1 through S - 1 point to DTX1
tables, at most 126.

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

**3.3.1** Write the blocks in 3.3 order. Start the tune table and
each DTX1 table at the next four-byte boundary, inserting zero bytes as
needed. The tune table follows the last present block among the source
index, name, transformations, cut index and claim list. It ends at the
start of source table 1 or at end of file if S = 0 or the sole source
is copy from frame (3.1.7).

The tune file contains data only. Bind it with the reader for its DTX
variant to produce the player's input (BINARIES.md 1).

**3.3.2** For the display name, discard characters below space, trim
spaces at both ends, then truncate UTF-8 at a character boundary to
255 bytes. Set the name offset to 0 for an empty name. In version 16
use only bits 13 to 0 of the word at 10 for this offset.

Read from the supplied offset, even if different from I + 4S, up to the
first zero byte or end of file. Offset 0 or an offset at or beyond the
file end means an empty name.

**3.3.3** The tune table is a complete DTX file with header and payload
(DTX, SPEC.md 1, 2.4 to 2.6). Require R ≥ 1 and W = 1. RR is the repeat
row or R for play once. Both R and RR must be divisible by the payload
unit k, 1, 2 or 4 (rule 6).

Compute the required column count K from the header. Start at 30. Add
4 for effects bit 5, 4 for effects bit 6 and 3 for sync length columns
(1.12.2). Require C = K. Section 3.3.5 lists the layouts by version.

Read constant columns directly from the payload. Decode live columns
in units of k.

| Variant | Live columns |
|---|---|
| DTX3 | ST4 with copies if payload flags bit 0 is set (DTX, SPEC.md 2.4) |
| DTX4 | MAAT with a token limit per refill for a positive payload cap (DTX, SPEC.md 2.5) |
| DTX5 | MAAT format version 3 as in DTX4, at most D frames open at once (DTX, SPEC.md 2.6) |

Use a ring N the DTX packager can bind (DTX, abi.md 4). For L ≥ 2 live
columns require N ≤ 32,767 / (L - 1).

A 16-bit displacement from slot 0 must reach slot L - 1. Round C up
to a multiple of k for the minimum period P. See tools.md 4.2 to 4.7
for candidate sizes, literal copies and shared workspace.

| Columns C | P at k = 2 |
|---|---|
| 30 | 30 |
| 33 | 34 |
| 34 | 34 |
| 37 | 38 |
| 38 | 38 |
| 41 | 42 |

<a id="file-errors"></a>

**3.3.4** Stop at the first file error. Skip later fields. Report
the indicated line separately from the empty record (7.4). Check in
table order. Within each indexed group apply all checks for one item
before the next, in ascending index order.

Use the offsets in 3.3. Read the transformation index only with effects
bit 5 set and the cut index only with bit 6 set. Read the table offset
at 12, transformation offsets, cut index offset, G, L, claim list offset
and claim rows as unsigned longs (0 to 4,294,967,295).

| Symbols | Meaning |
|---|---|
| V, X, F | File version, DTX variant and file length in bytes |
| I, S | Source index offset and source count |
| N | Transformation, cut or source number |
| O, T, E | Transformation index offset, count at O and entry count for transformation N |
| Q, U, G, L | Cut index offset, count at Q and first and last rows of cut N |
| P, J | Claim list offset and entry number from 1 |
| A, B | Table offsets |
| R, C, K, W | Rows, actual columns, required columns (3.3.3) and width |

Apply initial claims, then entries in order. Check ownership before
applying each entry. For a loop compare owners after the last row with
those after init and all entries below RR, in effect order 0 to 3.
D is the effect number and Y the entry row.

For transformation N, A is O plus its relative offset (3.4.2).

Read table starts in order, first the long at 12, then bits 30 to 0
of each DTX1 index entry. Exclude the copy entry. For each table A is
its start and B its exclusive end (next start or F for the last table).

**File errors**

| condition | reported as |
|---|---|
| Bytes 0 to 3 = `YMXM` (multi file, BINARIES.md 0) | `this is a multi file of several tunes, and a record is of one tune` |
| F < 16 or bytes 0 to 3 differ from `YMXR` | `not a YMXR file` |
| V = 3 to 6 (DTX2 table, 3.3.5) | `version V has a DTX2 table, and this reads 7, 8, 9, 10, 11, 12, 13, 14, 15 or 16: write the tune again with ym-to-ymxr or ymxs-to-ymxr` |
| V outside 3 to 16 (3.3.5) | `version V is not 7, 8, 9, 10, 11, 12, 13, 14, 15 or 16` |
| V = 10, effects bit 5 clear (3.3) | `version V with bit 5 of the effects used clear` |
| V = 7 to 9, effects bit 5 set (3.3) | `version V with bit 5 of the effects used set` |
| V = 11, effects bit 6 clear (3.3) | `version V with bit 6 of the effects used clear` |
| V = 7 to 10, effects bit 6 set (3.3) | `version V with bit 6 of the effects used set` |
| V = 12, effects bit 7 clear (3.3) | `version V with bit 7 of the effects used clear` |
| V = 7 to 11, effects bit 7 set (3.3) | `version V with bit 7 of the effects used set` |
| V = 10, F < 20 | `not a YMXR file` |
| V = 11 to 16, F < 24 | `not a YMXR file` |
| V = 16, F < 28 | `not a YMXR file` |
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
| Fewer than 6 bytes per entry after the 4-byte header, using the count at P (3.6) | `the claim list at P is outside the file` |
| Initial claim byte D at P + 2 exceeds 15 or byte M at P + 3 is nonzero (3.6) | `the claim list begins with D and M, and a claim at init is of effects 0 to 3 and the byte after it 0` |
| Entry J has effect D > 3 or change byte M > 1 (3.6) | `entry J of the claim list is effect D and change M, and an entry is of effect 0 to 3, a claim 0 or a restore 1` |
| Entry J precedes or duplicates entry H = J - 1 in list order (3.6) | `entry J of the claim list comes before entry H: the entries are in row order, and within a row the restores before the claims, effects 0 to 3` |
| I + 4S > F (source index, 3.3) | `the source index at I is outside the file` |
| Effects bit 7 set and either S = 0 or entry S is nonzero (3.1.7) | `version V with source S other than copy from frame` |
| Effects bit 7 set, entry N = 0 for N < S (3.1.7) | `source N is copy from frame, and copy from frame is source S` |
| Tune table offsets fail 0 ≤ A ≤ B ≤ F | `the table is at A to B, and the file has F bytes` |
| Table variant X outside 3 to 5 (3.3.3). Read the DTX header per DTX, SPEC.md 2.4 | `the table is DTX X, and a tune's table is DTX3, DTX4 or DTX5 (SPEC.md 3.3.3)` |
| Tune table differs from K one-byte columns (3.3.3) | `the table is C columns of W bytes, and a tune's table is K of one (SPEC.md 3.3.3)` |
| Entry J at row Y ≥ R (3.6) | `entry J of the claim list is at row Y, and the table has R rows` |
| Entry J at row Y claims effect D while the tune owns its timer (3.6) | `entry J of the claim list claims the timer of effect D at row Y, which the tune has already` |
| Entry J at row Y restores effect D while the host owns its timer (3.6) | `entry J of the claim list restores the timer of effect D at row Y, which the host has already` |
| RR < R. Tune owns the timer of effect D after the last row, host before RR (3.6) | `the tune has the timer of effect D after the last row, and the host at the repeat row` |
| RR < R. Host owns the timer of effect D after the last row, tune before RR (3.6) | `the host has the timer of effect D after the last row, and the tune at the repeat row` |
| Source N offsets fail 0 ≤ A ≤ B ≤ F | `source N is at A to B, and the file has F bytes` |
| Source N has C outside 1 to 3 or W ≠ 1 (3.1.3) | `source N is C columns of W bytes, and a source is one, two or three columns of one (SPEC.md 3.1)` |

**3.3.5** The version. A writer uses the first matching row.

| Condition | Version |
|---|---|
| Claim list entry or claim at init (3.6) | 16 |
| Sync length above 1 (1.12.2) | 15 |
| A row syncs a voice or starts a sync target (1.12, 2.1) | 13 |
| A row starts copy from frame (3.1.7) | 12 |
| A row selects a cut from 1 to 127 (1.11) | 11 |
| A row selects a transformation from 1 to 127 and every cut is 0 (1.10) | 10 |
| Otherwise | 9 |

**Reader and player support.** Reconvert DTX2 files from the original
dump or tune structure. Report the first file error (3.3.4).

| Tune table | Reader versions | Result |
|---|---|---|
| DTX2 | 3 to 6 | Reject |
| Current | 7 to 16 | Read |

Required player support follows.

| Version | Player (4.1) |
|---|---|
| 7 to 9 | Base player |
| 10 and 11 | Transformations and cuts |
| 12 | Copy from frame |
| 13 to 15 | Sync |
| 16 | Sync and claim list |

**Versions 7 to 9.** Versions 3 to 6 distinguished source shapes,
from single columns to counted multi-column sources. Versions 7 and 8
each support all those shapes. Players through version 6 misread DTX3.

- Version 7 clears control bit 3. With bit 5 clear, source lengths
  match and modulo leaves the place unchanged (1.8.4).
- Version 9 uses bit 3 for deferral. A version 7 player ignores it.
  With bit 5 clear a deferred switch uses the previous length R
  modulo the new length (4.8).
- Read version 8 as 9. Its original rule used R - 1 instead of R.

**Versions 10 to 12.** Extend version 9 as follows. Offsets are bytes.
A missing optional index has offset 0.

| Version | Long at 16 | Long at 20 | Source index starts at |
|---|---|---|---|
| 10 | Transformation index offset | First source entry if present | 20 |
| 11 | Optional transformation index offset | Cut index offset | 24 |
| 12 | Optional transformation index offset | Optional cut index offset | 24 |

Set these effects bits when used. Each feature is required in its
first version and optional in later versions.

- **Bit 5, mappings (10).** A row selects transformation 1 to 127.
  Include four mapping columns and the transformations (3.4).
- **Bit 6, cuts (11).** A row selects cut 1 to 127. Include four cut
  columns after any mappings and the cut index (3.5).
- **Bit 7, copy from frame (12).** A row starts copy from frame.
  Set index entry S to 0 and store tables 1 to S - 1. Otherwise
  store tables 1 to S (3.1.7).

**Versions 13 to 15.** Extend the version 12 layout for frame syncs
or starts on targets 25 to 27 (1.12, 2.1). Read coarse bit 5 on each
row. Bit 7 of effects still indicates copy from frame.

- Version 13 uses length 1.
- Version 14 reads coarse bit 4 on each row for length 1 or 2.
- Version 15 adds three length columns (1.12.2). Write 15 instead
  of 14.

**Version 16.** In the word at 10 set bit 15 for frame syncs or
starts on sync targets and bit 14 for lengths above 1. Read coarse
bit 5 on every row if bit 15 is set, otherwise reserve it (8).
Use the version 15 layout with bit 14 set, version 13 otherwise.

Write the claim list offset at 24 and start the source index at 28.
Align the list on a long after the source index, name and any
transformation and cut data (3.6).

**Columns by feature.** Read the base and optional groups left to
right. The version shown assumes no copy, sync or claims.
Version 12 adds copy without changing widths. Versions 13 to 15 and
16 support either copy setting.

| Version | Mappings | Cuts | Columns before lengths | Length columns | Total with lengths |
|---|---|---|---:|---|---:|
| 9 | Absent | Absent | 30 | 30 to 32 | 33 |
| 10 | 30 to 33 | Absent | 34 | 34 to 36 | 37 |
| 11 | Absent | 30 to 33 | 34 | 34 to 36 | 37 |
| 11 | 30 to 33 | 34 to 37 | 38 | 38 to 40 | 41 |

Append the three length columns in version 15. In version 16 append
them only with bit 14 set. Omit them in earlier versions.

Example at 50 Hz with effects used and S both 0. The name includes
its terminating zero.

| Name | Header (hex) | Name bytes | Name offset | DTX3 offset |
|---|---|---|---|---|
| `Circus Attractions #2` | `594D5852 0009 0032 00 00 0010 00000028` | 22 | 16 | 40 |

### 3.4 The transformations

**3.4.1** With effects bit 5 set, include T transformations, 1 to 127.
Otherwise omit the index and entries. Number only transformations
selected by a start or change, from 1 in tune list order (YMXS, SPEC.md
1.9). Keep duplicates and omit names. Use these new numbers in mapping
columns. Identity remains 0. Key k selects byte k of E entries, 1 to
256 (2.1.5).

**3.4.2** Read O from the long at 16. Add each relative offset to O
without overflow to obtain P (0 to 8,589,934,590).

| offset | bytes | meaning |
|---|---|---|
| O | 2 | T, the transformation count, 1 to 127 |
| O + 2 | 4T | P - O of transformation 1 to T, in that order |
| P | 2 | E, the entries of the transformation, 1 to 256 |
| P + 2 | E | its entries, entry k at P + 2 + k |

**3.4.3** Start the index and each transformation at the first four-byte
boundary at or after the preceding block's end. The index follows the
name, or the source index if the name is empty; transformations follow the
index in number order. Pad with 0. After transformation T, continue in
file order (3.3.1).

Note: all transformation offsets are relative to O, so the index and
entries form one movable block. Moving it changes only the header's long
at 16. A bound tune places this block after its image, with its offset at
24 (BINARIES.md 1.3); an SNDH file places the index after the shared
images and stores a transformation that two subtunes index once
(BINARIES.md 3.1).

**3.4.4** Each page pairs a transformation with a *form*, the layout
of 256 entries (2.1.5). A bound tune lists *pages* after the
transformation block under `YP` (BINARIES.md 1.1). Readers using only
the index skip this list.

| Form | Entry k |
|---|---|
| 0 | At k |
| 1 | At k and, with bit 7 set, at k + 128 |
| 2 | At k + 192 with bits 7 and 6 set |

| Source | Form |
|---|---|
| Counted or copy from frame | 2 on `setR7`, otherwise 0 |
| Marked, one column | 1, except as below |
| Marked, two columns | 0 on noise targets, otherwise 1 |
| Marked, three columns | 1 on `setBuzzer`, otherwise 0 |

For a marked one-column source of one or two rows repeating to 0, use
form 1 only if the tune has cut columns (5.1). Otherwise omit the page.

Scan rows 0 to R - 1. For a loop, scan RR to R - 1 until the values
below at loop entry match a previous loop entry for all effects.

For each used effect track kept target and mapping (initially 0), a
running flag (initially clear) and a set of possible forms (initially
empty). Update kept values as in 4.3. List only pairs with a form and
a nonzero mapping (1 to 127).

- **Stop.** Clear the flag and forms. Ignore the mapping column.
- **Start.** List the kept mapping with this start's form. Clear
  previous forms unless deferred while running. Add the new form if
  present and set the flag.
- **Remap.** If running, list the new mapping with each possible form
  in ascending order.
- **Recut alone.** Preserve all four values.

Output pairs in effect order, then first encounter order within each
effect. Omit repeated pairs within that effect.

### 3.5 The cuts

**3.5.1** With effects bit 6 set, include U cuts, 1 to 127. Otherwise
omit the index. Number distinct pairs (F, L), F ≤ L, in first-use order
by row, then timer A to D. A whole-table start uses cut 0 without an
entry (1.11.1). Other starts and recuts use the pair's number.

**3.5.2** Read Q from the long at 20. Each cut occupies 8 bytes.

| offset | bytes | meaning |
|---|---|---|
| Q | 2 | U, the cut count, 1 to 127 |
| Q + 2 + 8(n - 1) | 4 | F, the first row of cut n |
| Q + 6 + 8(n - 1) | 4 | L, the last row of cut n |

**3.5.3** Start the index at the first four-byte boundary at or after the
end of transformation T where bit 5 of the effects used is 1, and
otherwise of the name, or of the source index where the name is empty.
Pad with 0. The claim list, if present, precedes the tune table (3.3.1).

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
the first pass, after all entries below RR. Repeat entries from RR
through R - 1 on every pass (4.5).

**3.6.3** Convert each YMXS claim or restore for timer T to effect i
(2.3). Apply every matching row below (YMXS, SPEC.md 4.2).

| YMXS operation | Claim list |
|---|---|
| Claim at row 0 | Set bit i at init. |
| Claim at row N > 0 | Claim after row N - 1. |
| Claim at the repeat row RR, including RR = 0 | Also claim after row R - 1. |
| Restore at row N | Restore after row N. |

Note: for one row repeating to 0 with a claim and restore on T,
claim at init. After each call's last write, restore T and claim it
again. Report the restore on that frame and the new claim on the
next (7.3). Processing claims after the writes preserves the write
times of a call with an empty list. A tool can make implicit timers
explicit (tools.md 4.8).

---

## 4. The frame

The player initializes once (4.1), processes a row on each host call
(4.2), and stops once (4.7). Each frame applies the current tune row,
reading only set columns and keeping values needed by later rows (R4.6).

### 4.1 Before the first frame

The host passes the bound tune at init, then calls the player at the
frame rate (3.3). Version numbers below refer to the tune file. At
playback use the bound layout (BINARIES.md 1.1 to 1.5). Test byte 8
bits 5 to 7 for mappings, cuts and copy from frame respectively.
Test byte 10 bits 7 to 5 for sync, length columns and a claim list
respectively. The bound version alone cannot distinguish these.

1. Check version and feature support (3.3.5). Require `YMXB` and
   image variant ≥ 3 (DTX3, DTX4 or DTX5). On failure report -1
   without changing registers or timers.
2. Read R, RR, effects used and any claim list (3.6).
3. Resolve each source's first row and loop row (RR or the end for play
   once, 3.1.4). With effects bit 7 set, the last source is copy from
   frame (3.1.7).
4. Initialise each effect's kept target, source, select, count, mapping
   and cut to 0. Set each running cut, place and frame value to 0.
   Clear pending starts (4.8). A start that preserves place uses row 0
   initially (1.8.4). See 5.2.1 for a tick before the first start.
5. Read row 0 as the current row.
6. At interrupt level 7, claim the implicit timers in effects used.
   Then keep and claim each timer listed for init (2.3.3). Use effect
   order 0 to 3 in each pass.

Leave other timers and all YM2149 registers unchanged until set. For
each implicit timer the host saves the vector, control register, enable
and mask bits before init and restores them after stop (4.7). The
player saves and restores explicit timers (3.6).

A file reader accepts versions 7 to 16. Otherwise report the error
in 3.3.4 and produce an empty record (7.4).

**4.1.1 The claim list.** After the last write of a row, apply matching
entries in list order (3.6), each at interrupt level 7. Each frame
write occurs at the same cycle from call entry as with an empty list.

- **Claim.** Keep the timer, then claim it (2.3.3).
- **Restore.** Stop the timer, discard any pending start (4.8) and
  restore the timer. Treat host-owned explicit timers as stopped in
  4.4.1 until claimed.

A row *runs* effect i if it sets source, control, mapping or cut, or
has a nonzero count byte (4.3). When adding claims for implicit timers,
claim each before a row that runs its effect (tools.md 4.8).

### 4.2 A frame

Process one host call in this order.

1. If the tune has ended (4.6), report -1 and return without changing
   registers or timers.
2. Read all columns of the current row in layout order (1, 3.3.5).
3. Apply the effect columns in order from effect 0 to 3 (4.3).
   Include mapping and cut columns when present (4.3.1, 4.3.2).
   A player processes the effects marked in effects used. A reader
   processes all four (7.3). A sync at a start occurs here (4.3 step 7).
4. Write the register columns (4.4).
5. Apply this row's claim list entries, if present (4.1.1). Include
   entries added at binding (BINARIES.md 1.1).
6. After row n below R - 1, select n + 1. After row R - 1, mark the
   tune ended if RR equals R (4.6). Otherwise select RR (4.5).
7. Report 0.

**4.2.1** A tick may occur between frame steps, between effect steps,
between 4.3 and 4.4 or between register writes. It reads completed
updates and the previous values of fields still to change. Each of
these operations is atomic with respect to ticks.

1. Both bytes of a register write (4.4).
2. The row becoming current at sync targets (4.4.1).
3. Installing target, place, loop row and any mapping and cut at a
   start (4.3 step 3).
4. Replacing the mapping at a remap (4.3.1).
5. Replacing the cut and place at a recut (4.3.2).
6. Writing a select (4.3 step 5), including read-modify-write for a
   shared control register.
7. Steps 5 to 7 of one effect when step 7 syncs a voice.

A stop consists of two writes (2.3.3). A tick latched before the stop
falls between them.

Note: reading the next row after step 4 at the end of each call keeps
frame writes at a fixed offset from the host clock. Read row 0 during
init (4.1 step 5).

### 4.3 An effect's columns

For effect i read target T, source S, control K, count N, mapping M
and cut X (section 1). Treat absent columns as unset (3.3.5).

Apply these steps to the timer in 2.3. For T, S, M and X, use bits 6 to
0 only when set.

1. If K is set with bit 6 set and bit 3 clear, stop the timer (2.3.3).
2. Keep any supplied T. Unless S specifies stop, keep any supplied M and
   X (1.10.3, 1.11.3).
3. Apply the source operation below.
4. If N differs from 0 or K is set with bit 4 set, write N to the data
   register and keep it. Otherwise retain the count. Rewrite it only
   if K is set with bit 6 set.
5. For set K, write and keep the select in bits 2 to 0 (1.9.4). A
   stopped timer starts a full period at the data register's count.
6. If K and its bit 5 are set, and S is either unset or 0, move to
   the first row of the last started source's running cut (0 for cut 0).
7. With sync enabled (1.12.1), if step 5 started a stopped timer on a
   sync target, perform the start sync below (4.4.1).

**Step 3.** Apply the first matching case.

| S | Operation |
|---|---|
| Set to 0 | Discard any pending start and stop the timer (2.3.3). |
| 1 to 127, K set with bit 3 set, running timer with a connected source | Save a pending start (4.8). In steps 4 and 5 update the kept count and select only. Skip steps 6 and 7. Preserve the running effect and place. |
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

Apply the atomicity rules in 4.2.1. With N zero and T, S, K, M and X
unset, continue unchanged.

Note: step 4 loads the count before step 5 starts a stopped timer (YMXS,
SPEC.md 3.4.1 and 8.4). Without step 7 the previous period would persist
until the first tick (YMXS, SPEC.md 3.9.5).

**4.3.1** Apply the table to each present column, M before X. Stop and
wrap preserve kept values. A stop ignores both columns (rule 3(c)).

| Operation | Kept value | Running value |
|---|---|---|
| Immediate start | Replace if set | Install kept value at step 3 |
| Pending start | Replace if set | Preserve. Save the kept value for the switch (4.8). |
| S unset, column unset | Preserve | Preserve |
| S unset, column set | Replace | On a running timer, remap or recut before step 4 |

For a remap, ticks use the new mapping from step 3. Remaps and recuts
preserve the pending values. At the switch, install the saved mapping
and cut without changing the kept values (1.10.3, 1.11.3).

**4.3.2** On a running timer, a recut replaces the running cut and its
last and loop rows (1.11.4). If the place falls outside the cut, move
it to the first row. The next tick reads that place. On a stopped
timer a recut preserves the timer and place.

### 4.4 The register columns

For each set column, write the register number to `$FFFF8800` and the
whole byte to `$FFFF8802` as one operation against ticks (4.2.1).
Mask register values to the widths below. Set R7 bits 7 and 6 on
write (1.4.2). Column 13 value `$AE` selects shape `$E`.

| Value bits | Registers |
|---|---|
| 4 | R1, R3, R5, R13 |
| 5 | R6, R8, R9, R10 |
| 6 | R7 |
| 8 | R0, R2, R4, R11, R12 |

Perform frame syncs first (4.4.1), then write in order.

1. R0, then R1; R2, then R3; R4, then R5 (1.2).
2. R6 (1.5).
3. R11, then R12 (1.7).
4. R8, R9, R10 (1.3).
5. R7 (1.4).
6. R13 (1.6), which restarts the envelope.

Skip unset columns. Write set registers even under running effects
(rule 1 restricts writers). For copy from frame, update the
frame value only. The next tick writes it through the mapping (3.1.7,
5.1, YMXS, SPEC.md 3.8.3).

After 4.3, update frame values for set registers one by one before the
first write or as each register is written, except for the atomic
update in 4.4.1. A tick between writes can read either the old or the
new value of a later register (4.2.1).

Note: a 68000 writes both bytes with one `movep.w`.

**4.4.1 The sync.** With sync enabled (1.12.1), before step 1 of 4.4
perform the following operations.

1. In one atomic update, make this row's lengths the *current* sync
   lengths (1.12.2, 5.1). For each sync target, update frame values for
   the period columns this row sets (3.1.7). Use the target of the
   last start performed by a frame or tick (4.3 step 3, 4.8).
2. Visit voices A, B and C with coarse bit 5 set. Skip a voice if any
   counting timer writes either period register at a tick, including
   copy from frame. A sync target syncs its voice at ticks (5.1,
   YMXS, SPEC.md 3.9.3).
3. For each remaining marked voice in order, sync at the current length
   (1.12.3). Use this row's period bytes where set, previous frame
   values elsewhere. Skip both registers in step 1 of 4.4.

Serve ticks due during the syncs after the writes (4.2.1).

Note: on a 68000, read the row and prepare the values before raising
the interrupt level to 7. Only the writes delay a tick.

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

**5.1.1** Use software end of interrupt (host bit 3 of `$FFFA17` set)
and perform step 6. Alternatively clear bit 3 at init for automatic
end of interrupt. Then omit step 6, preserve the interrupt level
throughout each tick and restore the register at stop (4.7,
BINARIES.md 2).

**5.1.2** In software mode the player may lower the interrupt level
to 5 after step 2. Only higher-priority ticks may nest. Serve equal
or lower priorities afterwards.

### 5.2 The timer at a tick

Except for a pending switch (5.1 step 5), preserve the data register
and write control only to stop. The next period uses the current count
(YMXS, SPEC.md 3.3.5). Ticks read source rows, frames read tune rows.

**5.2.1** A select before the first start violates rule 4(c) and runs
a timer without a source (1.8.3). On each such tick

1. Write 0 to `$FFFF8800` (initial target, 4.1 step 4).
2. Write `$80` to `$FFFF8802`.
3. Stop the timer (2.3.3).

A target column alone updates the kept target. Only a start changes
the register written by a tick (4.3 step 3).

---

## 6. The rules a writer satisfies

### 6.1 The rules and the player

The player processes columns even when a writer breaks these rules.
Reject structures this version cannot encode (6.5).

| Check (6.4) | Rules |
|---|---|
| Tune with recording | 1 and 6 |
| Tune alone | 2(b) for sources, mappings and cuts, 3(c) for mapping and cut at stop, 2(i) for cut bounds |
| Writer only | Remaining conditions of 2 to 5 |

The four YMXS writer rules concern the input structure (YMXS, SPEC.md
6). Breaches there are warnings. Rule 1 below covers register conflicts.
Rules 2 to 6 cover effects, resets, rates, counts and padding.

An effect *runs* on its target registers from connection at 4.3 step 3
or a deferred switch at 5.1 step 5. It ends on replacement, stop,
restore or the last tick of a nonrepeating source (YMXS, SPEC.md 6.2).
Its timer is then *stopped* until the next start unless another effect
replaces it immediately.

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
- 2(b) Use source 0 to S (3.3), target 0 to 24, mapping 0 to T (3.4)
  and cut 0 to U (3.5). Allow targets 25 to 27 with sync enabled
  (1.12.1, 2.1). Match source columns to target registers (2.1.2).
- 2(c) An unset target reuses the last target set, even across wrap
  (4.5). Track the kept target per effect in frame order. Mark it *open*
  at row 0 and the repeat row. Open differs from every number. Write and
  keep a supplied target when it differs. Omit the column for starts
  without a target (2(l)).
- 2(d) A two-column source can serve only one target group because the
  marker column is fixed (2.1). The groups are tone (including sync),
  noise and `setEnvelope`. A three-column source on `setBuzzer` cannot
  also serve `setVoiceA`, `setVoiceB` or `setVoiceC` (6.5).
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

- 2(h) Map only the target's last value (1.10.1). Check k against the
  last key of each selected transformation (YMXS, SPEC.md 3.6.5).
  If k needs bit 7 of a marker column, use a counted source only for
  a single column mapped at every start (3.1.6). Otherwise report a
  writer error (6.5). Encode keys as in 2.1.5.

  | Key column | Range | Stored value |
  |---|---|---|
  | Marked, with marker | 0 to 127 | k in bits 6 to 0 |
  | `setR7` | 0 to 63 | k + 192 |
  | Other | 0 to 255 | k |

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

**Rule 3.** At start, encode `placeReset` in control bit 5 and
`timerReset` in bit 6 (YMXS, SPEC.md 3.4).

- 3(a) With bit 5 clear, apply the modulo and cut rules of 1.8.4
  to any kept target. A stop preserves the place (YMXS, SPEC.md 3.4.3).
- 3(b) A timer is stopped before its first start, after a stop or when
  its source runs out (5.1 step 5). Write both rate columns to start
  a stopped timer (4(e)). The select starts it regardless of bit 6
  (4.3 step 5).
- 3(c) On stop leave control, count, mapping and cut unset.

**Rule 4.** Write rate columns only at start or while the effect runs
(YMXS, SPEC.md 4.3).

- 4(a) Write control and count at first start. Both kept values begin
  at 0. Bit 6 set with count omitted reloads the kept count (4.3 step 4).
- 4(b) Always write control to start a stopped timer (rule 3). A timer
  counting at the kept rate may omit both columns under 4(e).
- 4(c) Omit both before first start. A select would start a timer
  without a source (5.2).
- 4(d) For deferral write control with bit 3 set. The old rate applies
  until the switch (4.8). The next rate write can precede or follow
  that tick. Write both columns then. Only values matching the deferred
  rate are certain afterwards (4(e)).
- 4(e) Track five values per effect in row order. Kept select and count
  start at 0. Pending select and count start absent and represent a rate
  a deferred start may still install. All four can also be *open*,
  unequal to any number (1.9). The *counting* flag starts false.
  It indicates when a start can omit rate columns. A play-once source
  can still be running with counting false.

Write control with bit 7 set, bit 6 for `timerReset`, bit 5 for
`placeReset`, bit 4 for a zero count (rule 5), bit 3 for a deferred
start and bits 2 to 0 for the select. Write the operation's count in the
count column.

**Start.** Resolve the YMXS select and count after this row (2(l)).
Compare them with the writer's kept pair before this row. Write both
columns for either reset, deferral, counting false or a difference in
either field. Otherwise omit both. Update the tracked values below,
marking each rate field open if it differs between passes.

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
loop. Use padded row numbers for claims and restores (3.6.3) and
the padded RR and R - 1 in 2(c), 2(g) and 4(e).

### 6.3 The padding

An *unset row* adds one frame without register writes or timer changes.
Leave all columns unset. Where sync length columns are present, copy
the preceding lengths for the ticks in this frame (1.12.2, 5.1).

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

Note: adding one frame to a loop shorter than 64 rows lengthens each pass
by at least a sixty-fourth. Duplicating the loop preserves the period.

### 6.4 The check

Read the tune file back. Compare it with the original recording
after padding (6.3).

1. Compare rate, row count, repeat and source count. For each source
   present on both sides, check shape, then markers only if the
   shape matches. Report every mismatch in the first seven table
   rows. Stop here on error.
2. Model section 4 for the default call count (7.4). Finish each
   frame before testing the 20-line limit.
3. For an unset padding row, check only for register writes. For
   other rows compare with the original frame, including on repeated
   loop copies. Check effects 0 then 1, registers 0 to 12, then R13.

Here r is the table row, F the recorded frame number. Use decimal
values.

A recording flag for effect i (0 or 1) specifies a kind, value, target
register, select and count. The kinds are 1 (SID voice), 2 (digidrum), 3
(sinus SID) and 4 (sync buzzer). N is the source number for that kind and
value. Use 0 for kind 3, a digidrum outside the recording or a source
number above 127.

A digidrum plays once. For a start at row r, let J be the source length in
rows, D the divisor for the flag's select, C the count and H the frame
rate. Use 256 for counted(C) when C is 0, otherwise C (1.9.1). Compute the
end row with exact integer arithmetic (YMXS, SPEC.md 6.4).

    r + (J × D × counted(C) × H + 153,600 + 2,457,599) / 2,457,600

For effect i compare model source S, register Rt, select P and
count C with flag values N, Rt2, P2 and C2. K and V describe S's
kind and value, K2 and V2 describe N's. For an idle model, K in
the missing-source message is the flag kind. If the other effect
plays a drum on a flagged SID's voice, require S = 0 and skip
the remaining flag comparisons for i.

For R0 to R12 outside active effects, compare model V with recorded
W. For R7 first OR W with `$09` shifted left by v for each voice v
(0 to 2) with a drum on its volume register. This sets bits v and
v + 3. For R13 compare write presence and value.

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
| A SID flag on Rt, effect 1 - i playing a drum on Rt and S ≠ 0 | `F: effect i runs source S under a drum on its voice` |
| Otherwise N ≠ 0 and S = 0 | `F: effect i runs no source where the dump flags kind K` |
| Otherwise N and S nonzero with different source, target, select or count | `F: effect i runs source S (kind K value V) on Rt at P/C, not source N (kind K2 value V2) on Rt2 at P2/C2` |
| Drum flag with N and S nonzero but no start on i | `F: the drum is not started` |
| Absent flag or N = 0, with S ≠ 0 outside an active drum interval | `F: effect i runs source S where the dump flags no effect` |
| A row writes V to R8, R9 or R10 under an effect (rule 1) | `F: Rn's column is set to V while an effect runs on it` |
| Uncontrolled Rn (0 to 12), model V ≠ expected W | `F: Rn is V, not W` |
| R13 write differs in presence or value | `F: R13 written V, the dump writes W`, with `not written` for a row that leaves R13 and `does not write` for a frame that leaves it |

<a id="tune-check"></a>

**Tune file alone.** Check each row in ascending effect order.
Report all matching conditions below in table order per effect.
Check mapping and cut columns only when present. Track the last
valid start (1 to S) and kept cut per effect. Ignore cuts on stops
and invalid cut numbers when updating the kept cut. For copy from
frame use R = 1.

- r is the row, i the effect, N the column value. S, T and U count
  sources, transformations and cuts. An absent index has count 0.
- Source s has R rows. Cut N spans G to L.
- Use `1 source`, `1 transformation`, `1 cut` and `1 row` for a count
  of 1.

| condition | reported as |
|---|---|
| Source N above S (rule 2(b)) | `r: effect i starts source N, and the file has S sources` |
| Stop with mapping set (rule 3(c)) | `r: effect i stops and sets its mapping column, and a stop leaves the mapping as it is` |
| Otherwise mapping N above T (rule 2(b)) | `r: effect i maps through transformation N, and the file has T transformations` |
| Stop with cut set (rule 3(c)) | `r: effect i stops and sets its cut column, and a stop leaves the cut as it is` |
| Otherwise cut N above U (rule 2(b)) | `r: effect i runs under cut N, and the file has U cuts` |
| Otherwise start source s or recut the last started source s, with kept cut N in 1 to U after the row and L ≥ R (rule 2(i)) | `r: effect i runs source s of R rows under cut N, rows G to L` |

### 6.5 Errors of a writer

Write one error line in place of the tune file. Use decimal numbers.
N in a row message is the row before padding (6.3). Count a change
only for a timer of the tune. Count each distinct (first, last) pair
from partial starts and cut changes once, including whole-table
changes (3.5.1).

- NAME is the source name. TARGET is the start target. For a remap,
  consider each possible target in turn. Join TARGETS with `or`.
- Compare values after row N in the first pass and loop. FIELD is
  `the target the timer keeps`, `the prescaler the timer keeps`,
  `the count the timer keeps` or `the transformation the timer keeps
  for Rn` for the target's last register.
- A and B in the FIELD message are the required values in pass order.
  Print a target name, `divisor D` or a number.

| condition | reported as |
|---|---|
| N > 127 started sources (2.2.2) | `the tune runs N sources, and a source column numbers 127` |
| N > 127 selected transformations and at least one mapped start or mapping change (3.4.1, 1.10.1, 3.3.5) | `the tune maps through N transformations, and a mapping column numbers 127` |
| N > 127 distinct numbered cuts among partial starts and cut changes (1.11.1, 3.5.1) | `the tune cuts through N cuts, and a cut column numbers 127` |
| Sync start under a partial cut or cut change after a sync start (rule 2(k)) | `row N: TARGET runs under a cut, which this version leaves to a later one (SPEC.md section 8)` |
| Deferred sync start (rule 2(k)) | `row N: TARGET starts deferred, which this version leaves to a later one (SPEC.md section 8)` |
| Count C outside 0 to 255 (1.9.1) | `row N: a count of C, and the count column reaches 0 to 255` |
| Start or remap transforms value I before last value J. Report the first such I per possible target (1.10.1). | `row N: the mapping maps value I of TARGET, and a mapping column maps its value J alone` |
| Start or remap transforms a sync target (rule 2(k)) | `row N: the mapping maps TARGET through a transformation, which this version leaves to a later one (SPEC.md section 8)` |
| Timer X starts `syncVoiceA`, `syncVoiceB` or `syncVoiceC` (28 to 30, rule 2(k)) | `row N: Timer X starts on TARGET, and the player has no routine for targets 28 to 30` |
| Start writes control with retained divisors D ≠ E across passes (rule 2(l)) | `row N: Timer X starts at the prescaler the timer keeps, divisor D in the first pass and E in the loop, and the control column of a row has one select` |
| Start omits FIELD and playback differs from required A or B on either pass (rule 2(l)) | `row N: Timer X starts with FIELD, A in the first pass and B in the loop, and the player keeps another where the row leaves its column unset` |
| Frame or tick syncs voice V with lengths A ≠ B across passes (1.12.2) | `row N: voice V has a sync length of A in the first pass and of B in the loop, and a row has one sync length column a voice` |
| Remap sets unequal parts for possible last registers or updates only one (rule 2(g)) | `row N: Timer X changes the parts of an effect on TARGETS to other parts for their last values, and a mapping column is one number a row` |
| Rate change writes control on a timer idle on only one pass (rule 4(e)) | `row N: Timer X changes the rate of an effect that runs in one pass and is idle in the other, and a select written to an idle timer starts it` |
| Otherwise rate change writes control with prescaler omitted and select open (rule 4(e)) | `row N: Timer X changes the effect at the prescaler it counts at, which the rows leave open, and the control column of a row has one select` |
| Otherwise rate change sets `timerReset` with count omitted and kept count open (rule 4(e)) | `row N: Timer X changes the effect with timerReset at the count it counts at, which the rows leave open, and bit 6 of the control column writes the kept count` |
| Targets require different marker columns A and B (rule 2(d)) | `the source NAME runs on targets that mark column A and column B, and a source has one marker column (SPEC.md rule 2(d))` |
| Shared `setR7` source with TARGET = `setR0`, `setR2`, `setR4`, `setR11` or `setR12` (2.1.2, rule 2(f)) | `the source NAME runs on setR7 and on TARGET, and every row of a source on setR7 has bits 7 and 6 set (SPEC.md rule 2(f))` |
| Marker column C, row R, value V > 127 (3.2.1) | `the source NAME has the value V in row R of column C, and bit 7 of the marker's column is the marker` |
| Transformed `setR7` key K > 63 at row R (rule 2(f)) | `the source NAME has the key K in row R on setR7, and a key on setR7 is 0 to 63` |
| Column C, row R, value V > 255 (3.2.1) | `the source NAME has the value V in row R of column C, and a column is one byte` |
| Rate H outside 1 to 65,535 at offset 6 (3.3) | `a frame rate of H, and the frame rate is a word, 1 to 65535` |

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
rate. Report byte 8 as an unsigned decimal integer E (3.3).

| Version | E |
|---|---|
| 7 to 9 | 0 to 31 |
| 10 | 32 to 63 (bits 7 and 6 clear) |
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

Use full bytes for the columns in 1.1.3. For the others report only
the value bits in 4.4. Report R7 as 0 to 63 before setting the port
bits (1.4.2).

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

On a file error (3.3.4), write an empty record (0 bytes). Use a
separate stream for diagnostics. Otherwise write the header and up to
F frame entries from frame 0, stopping after `{"result":-1}`.

If the host omits F, use R + (R - RR) for a repeating tune (one pass
and one loop) or R + 1 for play once (3.3). Records for the same file
and F must match byte for byte.

### 7.5 The example

`doc/conformance/tunes/plays-once.ymxr` has four rows at 50 Hz,
RR = R and S = 0. The default F = 5 includes the end call (7.4).

    {"rate":50,"effects":0,"sources":[]}
    {"result":0,"w":{"0":163,"1":2,"2":238,"3":14,"4":238,"5":14,"6":12,"7":56,"8":15,"9":0,"10":0,"11":0,"12":0},"e":{}}
    {"result":0,"w":{"0":142,"1":12,"6":28,"7":49,"8":12},"e":{}}
    {"result":0,"w":{"0":251,"1":4,"6":12,"8":13},"e":{}}
    {"result":0,"w":{"0":89,"1":2,"7":56,"8":15},"e":{}}
    {"result":-1}

Row 0 sets R11 and R12 to 0 with bits 6 and 5 of column 13 at 1 and its
set bit at 0 (1.6), so the frame's entry has `"11":0,"12":0` and R13 is
absent.

In frame 8 of `doc/conformance/tunes/retune.ymxr`, columns 14 to 17
contain `$8D`, `$81`, `$E5` and `$3C`. Start source 1 on `setR13` with
select 5, count 60 and both resets. The row also sets columns 0, 2,
4, 6, 10 and 11.

    {"result":0,"w":{"0":72,"2":56,"4":40,"6":8,"10":10,"11":24},"e":{"0":{"target":13,"source":1,"select":5,"count":60,"timer":true,"place":true,"deferred":false}}}

Note: one encoding of [YMXS 7.6][square] uses zeros for unused bits.
Timer A is effect 0. Identity and a whole-table cut need no extra
columns, so use version 9. The source bytes are 13 and 128. The
second byte encodes 0 with the end marker (3.2.1). The record includes
that marker (7.2). Register writes match the YMXS example.

[square]: https://github.com/odipar/YMXS/blob/main/doc/SPEC.md

| Row | Columns 14 to 17 (hex) | Effect 0 in the record (7.3) |
|---|---|---|
| 0 | `88 81 E4 3C` | Target 8, source 1, select 4 (divisor 50), count 60, both resets set. |
| 1 | `00 00 00 3D` | Only count changes, to 61. Retain select 4. Both resets clear. |
| 2 | `00 00 00 00` | Omit the effect. Playback continues. |
| 3 | `00 80 00 00` | Stop. Report source 0, target 8, select 4 and count 61. |

### 7.6 The conformance kit

For each [kit file](conformance/TASK.md) use the default F in 7.4.
Match the byte count and SHA256 in `MANIFEST.txt`. The record for
`wrong-version.ymxr` is empty.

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

**8.5** Unassigned bits and values

| Field | Unassigned |
|---|---|
| Control (1.9.2) | Select 0 |
| Coarse (1.2.2) | Bit 4 except in version 14 |
| Coarse (1.2.2) | Bit 5 before version 13 and in version 16 with bit 15 clear in the word at 10 |
| Sync length (1.12.2) | Bits 7 to 4 |
| Columns 6, 8, 9 and 10 | Bits 6 and 5 |
| Column 7 | Bit 6 |
| Column 13 | Bit 4 |
| Effects used (3.3) | Bit 7 before version 12 |
| Source (3.3) | Number above S |
| Mapping (3.4) | Number above T |
| Cut (3.5) | Number above U |
| Transformation key (2.1.5) | Key above the last key |

**8.7** A mapping with a transformation for a value before the last of its
target (1.10.1).

**8.8** A cut of more than 65,535 rows (1.11), a counted source of more
than 65,535 rows (3.1), and a source of two or three columns of more than
65,534 rows (3.1.3).

**8.10** A target of a sync, 25 to 27, through a transformation, under a
cut 1 to 127, or started deferred, and step 7 of 4.3 at a tick that
performs a pending start (2.1, 4.8, rule 2(k)).
