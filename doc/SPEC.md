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
informative text. For DTX 0.18.0, use the [table format][dtx] and
[calling convention][abi].

[dtx]: https://github.com/odipar/DTX/blob/v0.18.0/doc/SPEC.md
[abi]: https://github.com/odipar/DTX/blob/v0.18.0/doc/abi.md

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

Read groups in order by version and flags (3.3.5). Effects i run
from 0 to 3.

| Group | Columns | Effect i | First version |
|---|---|---|---|
| Registers | 0 to 13 | - | 7 |
| Effects | 14 to 29 | 14 + 4i to 17 + 4i | 7 |
| Mapping | 30 to 33 | 30 + i | 10 |
| Cut without mapping | 30 to 33 | 30 + i | 11 |
| Cut with mapping | 34 to 37 | 34 + i | 11 |
| Sync length | Next three, one per voice (1.12.2) | - | 15 |
| Bar | Last (1.13) | - | 16 |

| Layout | Bytes per row | Limit |
|---|---:|---|
| Full version 15 | 41 | R3.4 |
| Full version 16 with bar | 42 | 1.13 |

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
| C - 1 | bar, if present (1.13) |

### 1.1 The set bit

**1.1.1** Except in 1.1.2, 1.12.2 and 1.13, bit 7 marks a set column
(R3.6). Apply bits 6 to 0 even for repeated values. If unset, read
only the flags in 1.1.4. Writers must encode the flags in 1.1.2
and 1.12 and clear unassigned bits. Other unread bits are arbitrary.

**1.1.2** Nine columns use the full byte. A companion bit distinguishes
zero from unset (R3.7).

| Column | Companion column | Zero bit | Read bit |
|---|---|---|---|
| 0, 2, 4 | 1, 3, 5 respectively | 6 | Every row |
| 11 | 13 | 6 | Every row |
| 12 | 13 | 5 | Every row |
| 17, 21, 25, 29 | 16, 20, 24, 28 respectively | 4 | Only when control is set |

**1.1.3** Write any nonzero byte. Write 0 only if the companion bit
reads as 1 (4.3, 4.4).

**1.1.4** Even in unset columns, read coarse bit 6 and column 13
bits 6 and 5 for explicit zeros. Also read coarse bit 5 with sync
enabled and bit 4 in version 14 (1.12).

### 1.2 Tone period

**1.2.1** Voices A, B and C use column pairs 0/1, 2/3 and 4/5.
The fine byte supplies period bits 7 to 0 to R0, R2 or R4.

**1.2.2** The coarse byte encodes the remaining four period bits
and flags.

| Bits | Meaning |
|---|---|
| 7 | Set |
| 6 | Explicit fine zero (1.1.2) |
| 5 | Sync this voice if enabled (1.12.1), otherwise 0 |
| 4 | Length 2 in version 14 (1.12.2), otherwise unassigned, 0 |
| 3 to 0 | Period bits 11 to 8 for R1, R3 or R5 |

**1.2.3** Set either byte or both (YMXS, SPEC.md 2.2). Read flags
on every row (1.1.4).

### 1.3 Volume

**1.3.1** Columns 8 to 10 encode R8 to R10 respectively (YMXS,
SPEC.md 2.3). Bit 7 marks a set column. Clear bits 6 and 5.
Bits 4 to 0 encode volume.

**1.3.2** Leave volume unset during an effect on that register,
except on stop (rule 1). For copy from frame, set each updated
frame value. Only ticks write the register (4.4).

### 1.4 Mixing

**1.4.1** In column 7, bit 7 marks a set column. Clear bit 6.
Bits 5 to 0 encode R7 bits 5 to 0 (YMXS, SPEC.md 2.4).

**1.4.2** Set R7 direction bits 7 and 6 to 1 in ST frame writes
(4.4 step 5) and every `setR7` source row (rule 2(f)). Counted ticks
write both stored bits (2.1.5, 5.1). Readers report only bits 5 to 0
(7.3, YMXS, SPEC.md 2.4, 8.7).

### 1.5 Noise period

**1.5.1** In column 6, bit 7 marks a set column. Clear bits 6
and 5. Bits 4 to 0 encode R6.

### 1.6 Envelope shape

**1.6.1** In column 13, bit 7 marks a set column. Bits 6 and 5
mark explicit period zeros (1.7). Clear bit 4. Bits 3 to 0
encode the shape for R13.

**1.6.2** Read bits 6 and 5 on every row (1.1.4). Write R13 when
set, even during effects (rule 1). Each write restarts the envelope
even at unchanged shape (YMXS, SPEC.md 2.5). For copy from frame
update only the frame value. Ticks write and restart (4.4).

### 1.7 Envelope period

**1.7.1** Columns 11 and 12 supply period bits 7 to 0 (R11) and
15 to 8 (R12). Set either or both. Column 13 bits 6 and 5 mark
explicit zeros respectively (1.1.2, 1.1.3).

### 1.8 Effect

**1.8.1** For effect i (timer in 2.3) read target, source,
control and count, then mapping and cut if present (1.9 to 1.11).

**1.8.2** When target bit 7 is set, replace the kept target
(initially 0) with bits 6 to 0 (0 to 127, 2.1). Only a start
changes the running target (4.3 step 3).

**1.8.3** With source bit 7 set, use bits 6 to 0.

- **1 to 127.** Start indexed source (3.1, 4.3 step 3) or save a
  pending start (4.8). Use target, mapping and cut kept after this
  row (1.10.2, 1.11.2). Ticks write the target registers (5.1).
- **0 (`$80`).** Stop. Preserve place, kept mapping and kept cut.

**1.8.4** Place starts at 0 (4.1 step 4). At a deferred switch
use L + 1 as incoming place (4.8). With control and bit 5 set,
start at the new cut's first row F (0 for cut 0). Otherwise use
incoming place modulo new source length R, or F if the result lies
outside the cut (1.11, YMXS, SPEC.md 3.4.3).

Apply set rate columns (1.9). Setting source alone on a running
timer preserves select and count.

**1.8.5** Any nonzero select starts a stopped timer regardless of
control bit 6 (1.9.4, rule 3).

**1.8.6** Reselecting a source restarts it (1.8.4). Shared sources
have separate places per effect (YMXS, SPEC.md 3.2.3).

### 1.9 Effect rate

**1.9.1** Count is the timer data byte (0 to 255). Write nonzero
counts directly. Write 0 for 256 steps only with control set and
bit 4 set (1.1.2, YMXS, SPEC.md 3.3.3).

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

**1.9.3** Set control supplies select, both resets and bits 4 and 3
together. With control unset, the timer continues. Count can change
to 1 through 255 (rule 4).

**1.9.4** Write select to the timer control register (2.3).

- For A or B write bits 2 to 0, clearing bits 7 to 3.
- For C or D at level 7 read the shared register. Replace only the
  selected nibble (high for C, low for D) with the three-bit select,
  clearing bit 7 or 3 respectively.

Immediately before either byte write, read timer data to preserve
the running count. Some emulators reload the last count read on
mode changes.

Select 0 stops the timer. Encode stops in source (1.8.3). See 4.3
for order and YMXS, SPEC.md 3.3.5 and 3.4.1 for timer behaviour.

### 1.10 Mapping

**1.10.1** Effects bit 5 enables column 30 + i (3.3). Otherwise
use identity. With bit 7 set, bits 6 to 0 select identity (0) or
transformation 1 to T (file count, 3.4). Thus `$80` selects identity
and `$00` leaves the mapping unset.

Transform only the last value in source-column order (2.1). Write
earlier values unchanged. Reject earlier transformations at start
or remap on any timer of the tune (6.5).

**1.10.2** Apply this table separately to mapping and cut (1.11.2).
Each has a kept value per effect, initially 0.

| Source | Mapping or cut set | Mapping or cut unset |
|---|---|---|
| 1 to 127 | Replace kept value and start with it | Start with kept value |
| Unset | Replace kept value. If running, remap or recut. | Preserve value |
| Stop (0) | Ignore. Writers must leave unset (rule 3(c)). | Preserve value |

On a row without a source write, remap before recut and both before
count and select (4.3). Remapping preserves source, target, place
and rate. On stopped timers only the kept value changes.

**1.10.3** Stop and wrap preserve the *kept mapping*. A deferred
start saves the mapping kept after its row. Until the switch, ticks use the
running mapping. Remaps change kept and running mappings, leaving
the saved mapping intact. At the boundary install the saved mapping
for ticks only. A later start with mapping unset uses the kept
mapping (4.8).

### 1.11 Cuts

**1.11.1** A cut spans inclusive source rows F to L (YMXS, SPEC.md
3.7.1). Cut 0 spans 0 to R - 1. Cuts 1 to U (file count, 3.5)
use identical bounds across sources sharing the entry.

Effects bit 6 enables column 30 + i without mappings or 34 + i with
mappings (3.3.5). Otherwise use cut 0. Bit 7 marks a set cut number
in bits 6 to 0. `$80` selects the whole table, `$00` leaves cut unset.

**1.11.2** Apply the source table in 1.10.2. Recut preserves source,
target, mapping and rate. If running, apply the new cut to ticks.
Move to F only if outside the new cut (4.3.2). If stopped, change
only the kept cut.

**1.11.3** The *kept cut* and *running cut* start at 0. Stop and wrap
preserve both. An immediate start installs the kept cut (4.3 step 3).

A deferred start saves the cut kept after its row. Intervening recuts change
both current cuts and move the switch to the new last row. There
install the saved cut as running cut only (4.8).

**1.11.4** Advance from n to n + 1 until L. A nonrepeating source ends
there (5.1). Otherwise the *loop row* is RR if F ≤ RR ≤ L, else F. Cut 0
ends at R - 1 and includes every valid repeat row (3.1.4).

### 1.12 Sync

**1.12.1** Versions 13 to 15 enable sync. Version 16 requires
bit 15 of the word at 10 (3.3). When enabled, read coarse bit 5
in columns 1, 3 and 5 every row, even with both period columns
unset (1.1.4). Set for A, B and C respectively in `syncs` (YMXS,
SPEC.md 1.1, 3.9). Set period columns only for register writes.

**1.12.2** Each voice's *sync length* starts at 1 step and survives
wrap. Apply YMXS changes before encoding each row, even without
sync (YMXS, SPEC.md 1.6, 3.9). Lengths span 1 to 16 steps.

| Version | Length |
|---|---|
| 13 | 1 |
| 14 | 1 plus bit 4 of the voice's coarse column (1.1.4) |
| 15 | 1 plus bits 3 to 0 of the voice's *sync length column* |
| 16 | As in 15 if bit 14 of the word at 10 is set, otherwise 1 |

For length columns K to K + 2 (A, B, C), K = 30 plus 4 per mapping
or cut group present (3.3.5). Store length minus 1 (0 to 15).
Bits 7 to 4 are unassigned, including bit 7.

**1.12.3** For a *sync* of length n, always make these five writes
to the voice's fine/coarse pair (A R0/R1, B R2/R3, C R4/R5).

| Write | Time | Register | Value |
|---|---|---|---|
| 1 | Start of sync | Fine | 2 |
| 2 | Less than one step after write 1 | Coarse | 0 |
| 3 | Exactly 2n steps after write 1 | Coarse | 15 |
| 4 | Less than one step after write 3 | Fine | New fine value |
| 5 | Less than one step after write 4 | Coarse | New coarse value |

One tone generator *step* lasts 8 cycles at 2 MHz or 32 cycles
on an 8 MHz 68000 (YMXS, SPEC.md 3.9).

Sync marked voices in turn with the row's lengths (4.4.1).
On targets 25 to 27 (2.1), use the row's length at timer start
(4.3 step 7) and the length in 5.1 at ticks.

Note: each step increments the tone counter. At or above period
(0 counts as 1), flip the wave and clear the counter. Write 1 keeps
coarse and sets fine to 2. Write 2 sets period 2. On ST, n flips
precede write 3 at any initial count or phase.

| Before write 2 | Steps at period 2 | Flips at period 2 |
|---|---:|---:|
| One step flips the wave and clears the count | 2n - 1 | n - 1 |
| One step leaves the wave unchanged and the count at 1 or more | 2n - 1 | n |
| No step | 2n | n |

Write 3 sets period 3,842. Write 4 sets 3,840 plus new fine.
Both exceed the continuing count through write 5. The next flip
uses the new period (restart level in YMXS, SPEC.md 3.9).

Note: separate STE clocks yield 32.0425 CPU cycles per step. With
write 2 within 30 cycles of write 1, expect n flips except at
initial count 0, where 0.266n% of phases yield n - 1.

### 1.13 The bar

**1.13.1** In version 16, bit 13 of the word at 10 marks a *bar
column* at C - 1. It uses all eight bits. Skip it for playback and
omit it from the record (7.1). A host can display the estimated
cost of timer ticks per frame (BINARIES.md 4.12).

**1.13.2** Group rows by fours from row 0. The final group has
1 to 4 rows. Let M be the highest total tick cost of any frame in
the group, in 68000 cycles at 8,021,247 Hz. Write the same byte V
to every row in the group. Use 0 for a group without ticks and
`min(255, 1 + floor(M / 1024))` otherwise. For V from 1 to 254,
(V - 1) × 1,024 ≤ M < V × 1,024. Draw 2V lines at 512 cycles each.

**1.13.3** Count 3,000 frames or the first pass plus one loop
(4.5), whichever is longer. At 50 Hz use the PAL VBL interval of
49,100 + 15,729 / 65,536 MFP cycles per frame. At other rates use
2,457,600 divided by the rate in Hz. Count entry, PC-relative
handler for the target and source (BINARIES.md 5.5) and return.
If a row starts a source or selects a cut outside the file, zero
the entire column.

---

## 2. The maps

All tunes use these target, source and timer maps (R3.2).

### 2.1 The targets

For `setToneX`, `setVoiceX`, `setNoiseX` and `syncToneX`, match X
to A, B and C respectively. Number columns from 0. Only the last
value can be mapped, even when written before the marker.

| target | procedure | columns | the marker's column | the column of the last value |
|---|---|---|---|---|
| 0 to 13 | `setR0` to `setR13` (`setRn` writes Rn, YMXS, SPEC.md 3.1.2) | 1 | 0 | 0 |
| 14, 15, 16 | `setToneA`, `setToneB`, `setToneC` → R0 R1, R2 R3, R4 R5 | 2 | 1 | 1 (coarse nibble) |
| 17, 18, 19 | `setVoiceA`, `setVoiceB`, `setVoiceC` → R0 R1 R8, R2 R3 R9, R4 R5 R10 | 3 | 1 (coarse) | 2 (volume) |
| 20 | `setEnvelope` → R11 R12 | 2 | 1 | 1 (high byte) |
| 21 | `setBuzzer` → R11 R12 R13 | 3 | 2 | 2 (shape) |
| 22, 23, 24 | `setNoiseA`, `setNoiseB`, `setNoiseC` → R6 R8, R6 R9, R6 R10 | 2 | 0 (noise) | 1 (volume) |
| 25, 26, 27 | `syncToneA`, `syncToneB`, `syncToneC` → R0 R1, R2 R3, R4 R5 (sync writes 4 and 5, 1.12.3, 5.1) | 2 | 1 | 1 (coarse) |
| 28 to 127 | Reserved (section 8) |  |  |  |

**2.1.1** At a tick write each column to its register in column
order, moving the marker column last. Test the last byte written
(5.1). Fine precedes coarse for tone, voice and sync.
Buzzer period precedes shape (YMXS, SPEC.md 3.1.1).

Write full bytes. Only the last value in column order can change
under a transformation (2.1.5). For example, `setVoiceA` writes
columns 0, 2, 1 and transforms only column 2. Registers use only
implemented bits (4.4). Marked sources use bit 7 of the indicated
column (3.2). Marking coarse in `setToneA` leaves all eight R0 bits
free. `setR0` lacks a spare bit.

**2.1.2** Use one column per target register (3.1.3, YMXS,
SPEC.md 3.2.1). For single-register targets use these encodings.

| Register in `setRn` | Encoding |
|---|---|
| R1, R3, R5, R6, R8, R9, R10, R13 | Mark bit 7 (3.2.1). Count instead if every start transforms the source and any key is at least 128 (3.1.6). |
| R0, R2, R4, R7, R11, R12 | Count rows. All eight bits are significant (3.1.6). |

R7's tune column contains six bits (1.4.1). Set port direction bits 7
and 6 to 1 in every `setR7` source row (1.4.2, rule 2(f)).

**2.1.3** Encode `setEnvelope` as counted (3.1.6), low byte R11,
high byte R12 (0 to 255). Tick and frame periods span 0 to 65,535
(1.1, YMXS, SPEC.md 2.5). Cycle duration is 256 × period / 2,000,000
seconds (terminology.md 1.4).

| Envelope period | Seconds per cycle |
|---|---|
| 32,767 | 4.19 |
| 65,535 | 8.39 |

**2.1.4** Versions 4 and 5 (3.3.5) used marked R12. Bits 6 to 0
encode 0 to 127. The last tick also writes marker bit 7, adding
32,768 to the period.

**2.1.5** Read byte b from the last column at the source place.
Mapping 0 writes b unchanged. For mapping n, extract key k from b
and read value v at entry k of transformation n. Preserve marker
and port bits as shown. Write earlier columns unchanged.

| Last column | Key k | Output |
|---|---|---|
| Marker in a marked source (3.2.1) | `b & $7F` | `(b & $80) OR (v & $7F)` |
| `setR7` (rule 2(f)) | `b & $3F` | `(b & $C0) OR (v & $3F)` |
| Other | b | v |

Keys above E - 1 are reserved (8). For copy from frame (3.1.7)
use the unmarked frame value as b, setting bits 7 and 6 for `setR7`
(1.4.2).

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

**3.1.1** For S sources (0 to 127), entry n (1 to S) is a long at
I + 4(n - 1) (3.3). Bits 30 to 0 encode the DTX1 offset. Bit 31
marks counted sources (3.1.6). Copy from frame uses entry S = 0
(3.1.7). Source number 0 stops playback of that effect (1.8.3).

**3.1.2** Source offsets below count from the DTX1 header
(DTX, SPEC.md 1 and 2.2).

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

**3.1.3** Require the C and W ranges above (3.3.4, 8). Match C to
target width (2.1, rule 2(b)). Round R up to even for stride
(DTX, SPEC.md 2.2). For odd R pad with one zero between columns
only. Row n of column i is at 16 + i × stride + n (both zero-based).
Align the next table separately (3.3.1).

**3.1.4** After writing the last row of the cut (R - 1 for cut 0),
perform any pending start (4.8). Otherwise stop if RR = R or continue
at the loop row (1.11.4, 5.1).

**3.1.5** Visit starts by row, then timer A to D. Number nonzero
YMXS sources from 1 at first use. Omit unused sources, preserving
distinct duplicates (YMXS, SPEC.md 1.9). For YMXS source 0 append
one zero entry, include it in S and encode all such starts as S.

**3.1.6** Choose once across all starts. For counted sources set
index bit 31 and count full-byte rows from start through L (R - 1
for cut 0, 5.1). Otherwise clear bit 31 and mark (3.2.1).
Count the following.

- Single columns needing eight bits at any start (2.1.2).
- Both `setEnvelope` columns (2.1.3).
- Single columns with any key ≥ 128 if all starts transform (YMXS,
  SPEC.md 3.6.5). Identity on that key requires an eight-bit
  register (YMXS, SPEC.md 3.2.2).

Versions 5 and 6 distinguished the first two cases by version.
Version 7 supports both (3.3.5).

**3.1.7 Copy from frame.** Effects bit 7 (required in version 12,
optional later) assigns S to frame values (YMXS, SPEC.md 3.8).
Only entries 1 to S - 1 point to DTX1 tables (at most 126).

Initialise frame values to 0 (4.1 step 4). At frame step 4 (4.4)
update set columns only. Mask set-bit columns to register width
(7.3), keeping full bytes elsewhere (1.1.3). Start on the whole
one-row table (cut 0, rule 2(j)). For lookup use the last target
register's frame value (2.1.5).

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
| 10 | 2 | Name offset (0 if empty). In version 16 bits 12 to 0 encode the offset, bit 15 enables sync, bit 14 enables length columns (1.12) and bit 13 enables the bar (1.13). |
| 12 | 4 | Table offset, DTX3 to DTX6 (3.3.3) |
| 16 | 4 | Version ≥ 10. Transformation index O for bit 5, else 0 (3.4) |
| 20 | 4 | Version ≥ 11. Cut index Q for bit 6, else 0 (3.5) |
| 24 | 4 | Version 16 only, claim list offset P (3.6) |
| I | 4S | Source index 1 to S. Bit 31 marks counted sources (3.1.1). Copy uses entry S = 0 (3.1.7). |
| I + 4S | 2 to 256 | If named, 1 to 255 UTF-8 bytes then 0 |
| on a long | | Transformation index and transformations if bit 5 is set (3.4) |
| on a long | | Cut index if bit 6 is set (3.5) |
| on a long | | Claim list in version 16 (3.6) |
| on a long | | Table, DTX3 to DTX6 (3.3.3) |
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

**Effects used.** Set a bit when its condition applies. Clear it otherwise.

| Bit | Condition |
|---|---|
| i, 0 to 3 | A row starts effect i |
| 4 | A row defers a start (4.8) |
| 5 | Version 10, or a mapping in versions 11 to 16 (1.10) |
| 6 | Version 11, or a cut in versions 12 to 16 (1.11) |
| 7 | Version 12, or copy from frame in versions 13 to 16 (3.1.7) |

**3.3.1** Write blocks in table order, skipping absent blocks.
For each aligned block, including each DTX1 table, pad with zeros
to the next four-byte boundary. The tune table ends at the first
source table or EOF if S = 0 or only copy from frame (3.1.7).

Bind this data-only file with its variant's DTX reader for playback
(BINARIES.md 1).

**3.3.2** Remove characters below space, trim outer spaces, then
truncate UTF-8 at a character boundary within 255 bytes. Write
offset 0 for an empty name (version 16 uses bits 12 to 0 at 10).

Read from the supplied offset even if different from I + 4S.
Stop before the first zero or at EOF. Treat offset 0 or ≥ file
length as empty.

**3.3.3** Include the complete DTX header and payload (DTX,
SPEC.md 1, 2.4 to 2.7). Require R from 1 to 1,048,768, W = 1 and
both R and RR divisible by unit k (1, 2 or 4, rule 6). The most
rows are the 1,048,576 of a tune structure (YMXS, SPEC.md 1.11)
and 192 of padding (6.3). RR is the repeat row or R for one pass.
Require C = K, where K is 30 plus 4 per set effects bit among 5
and 6, plus 3 for lengths (1.12.2) and 1 for the bar (1.13) when
present.

Read constant columns directly from the payload. Decode live
columns in units of k.

| Variant | Live columns |
|---|---|
| DTX3 | ST4 with copies if payload flags bit 0 is set (DTX, SPEC.md 2.4) |
| DTX4 | MAAT with a token limit per refill for a positive payload cap (DTX, SPEC.md 2.5) |
| DTX5 | MAAT format version 3 as in DTX4, at most D frames open at once (DTX, SPEC.md 2.6) |
| DTX6 | MAAT format version 4, at most D frames open at once, through a ring N of 256 without a token limit (DTX, SPEC.md 2.7) |

Use a bindable ring N (DTX, abi.md 4). For L ≥ 2 live columns
require N ≤ 32,767 / (L - 1) for 16-bit reach from slot 0 to L - 1.
Minimum period P is C rounded up to a multiple of k (candidate sizes,
literal copies and shared workspace in tools.md 4.2 to 4.7). Under DTX6
P also divides 256 and is at most 128, so P is 32 for 30 to 32 columns
and 64 for 33 to 64.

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

<a id="file-errors"></a>

**3.3.4** Check in table order, completing each item before the next
in ascending index order. Stop at first error. Report its line
separately from the empty record (7.4).

Use 3.3 offsets. Read transformation and cut indexes only with
effects bits 5 and 6 respectively. Treat table offset at 12,
transformation offsets, Q, G, L, P and claim rows as unsigned longs
(0 to 4,294,967,295).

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

Check owners before each transfer, starting from initial claims.
For loops compare final owners with owners after init and entries
below RR, in effect order D = 0 to 3. Y is the entry row.

For transformation N, A = O + relative offset (3.4.2). For tables,
read starts from offset 12 then bits 30 to 0 of each DTX1 entry,
excluding copy. A is the start, B the next start or F (exclusive).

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
| P + 4 + 6 × (word at P) > F (3.6) | `the claim list at P is outside the file` |
| Byte D at P + 2 > 15 or byte M at P + 3 ≠ 0 (3.6) | `the claim list begins with D and M, and a claim at init is of effects 0 to 3 and the byte after it 0` |
| Entry J has effect D > 3 or change byte M > 1 (3.6) | `entry J of the claim list is effect D and change M, and an entry is of effect 0 to 3, a claim 0 or a restore 1` |
| Entry J ≤ entry H = J - 1 in list order (3.6) | `entry J of the claim list comes before entry H: the entries are in row order, and within a row the restores before the claims, effects 0 to 3` |
| I + 4S > F (source index, 3.3) | `the source index at I is outside the file` |
| Bit 7 set and (S = 0 or entry S ≠ 0) (3.1.7) | `version V with source S other than copy from frame` |
| Effects bit 7 set, entry N = 0 for N < S (3.1.7) | `source N is copy from frame, and copy from frame is source S` |
| Tune table offsets fail 0 ≤ A ≤ B ≤ F | `the table is at A to B, and the file has F bytes` |
| DTX header variant X outside 3 to 6 (3.3.3, DTX, SPEC.md 2.4) | `the table is DTX X, and a tune's table is DTX3 to DTX6 (SPEC.md 3.3.3)` |
| Tune table differs from K one-byte columns (3.3.3) | `the table is C columns of W bytes, and a tune's table is K of one (SPEC.md 3.3.3)` |
| R > 1,048,768 (3.3.3) | `the table is R rows, and a tune's table is 1048768 at most (SPEC.md 3.3.3)` |
| Entry J at row Y ≥ R (3.6) | `entry J of the claim list is at row Y, and the table has R rows` |
| Entry J at row Y claims effect D while the tune owns its timer (3.6) | `entry J of the claim list claims the timer of effect D at row Y, which the tune has already` |
| Entry J at row Y restores effect D while the host owns its timer (3.6) | `entry J of the claim list restores the timer of effect D at row Y, which the host has already` |
| RR < R. Owner of D changes from host before RR to tune at end (3.6) | `the tune has the timer of effect D after the last row, and the host at the repeat row` |
| RR < R. Owner of D changes from tune before RR to host at end (3.6) | `the host has the timer of effect D after the last row, and the tune at the repeat row` |
| Source N offsets fail 0 ≤ A ≤ B ≤ F | `source N is at A to B, and the file has F bytes` |
| Source N has C outside 1 to 3 or W ≠ 1 (3.1.3) | `source N is C columns of W bytes, and a source is one, two or three columns of one (SPEC.md 3.1)` |

<a id="tune-versions"></a>

**3.3.5** The version. A writer uses the first matching row.

| Condition | Version |
|---|---|
| Claim list entry, claim at init (3.6) or bar (1.13) | 16 |
| Sync length above 1 (1.12.2) | 15 |
| A row syncs a voice or starts a sync target (1.12, 2.1) | 13 |
| A row starts copy from frame (3.1.7) | 12 |
| A row selects a cut from 1 to 127 (1.11) | 11 |
| A row selects a transformation from 1 to 127 and every cut is 0 (1.10) | 10 |
| Otherwise | 9 |

**Reader and player support.** Current tables use DTX3 to DTX6
(3.3.3). Reconvert DTX2 files from the original dump or tune
structure. Report the first file error (3.3.4).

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

**Versions 7 to 9.** Versions 7 and 8 support all source shapes
distinguished by versions 3 to 6, from single columns to counted
multi-column sources. Players through 6 misread DTX3.

- Version 7 clears control bit 3. With bit 5 clear, equal lengths
  preserve place under modulo (1.8.4).
- Version 9 uses bit 3 for deferral. Version 7 players ignore it.
  With bit 5 clear, a deferred switch uses old length R modulo new
  length (4.8). Read version 8 as 9 despite its original R - 1 rule.

**Versions 10 to 12.** Each new feature requires its effects bit
in its first version and sets it only when used thereafter. Use
offset 0 for absent optional indexes. In version 10 the long at 20
is the first source entry if present.

| First version | Bit | Trigger | Data added to version 9 |
|---|---|---|---|
| 10 | 5 | Transformation 1 to 127 | Four mapping columns, index offset at 16 and transformations (3.4) |
| 11 | 6 | Cut 1 to 127 | Four cut columns after any mappings, index offset at 20 and cuts (3.5) |
| 12 | 7 | Copy start | Zero entry S after sources 1 to S - 1 (3.1.7) |

**Versions 13 to 16.** Copy remains optional. In versions 13 to 15
read coarse bit 5 every row (1.12). Use length 1 in version 13.
Version 14 reads coarse bit 4 for length 1 or 2. Write version 15
with length columns instead.

In version 16 set bit 15 of the word at offset 10 for frame syncs
or starts on targets 25 to 27. If set, read coarse bit 5 every row.
Otherwise that bit is reserved (8). Set bit 14 of the same word for
lengths above 1. Use version 15 columns when set, version 13
otherwise. Set bit 13 for a bar after all other columns. Store the
claim list offset at 24 even for an empty list. Start the source
index at 28 (3.6).

**Columns by feature.** Versions shown exclude copy, sync,
claims and the optional final bar column.
Copy does not change width. Append length columns only in version 15
and in version 16 with bit 14 set.

| Version | Mappings | Cuts | Columns before lengths | Length columns | Total with lengths |
|---|---|---|---:|---|---:|
| 9 | Absent | Absent | 30 | 30 to 32 | 33 |
| 10 | 30 to 33 | Absent | 34 | 34 to 36 | 37 |
| 11 | Absent | 30 to 33 | 34 | 34 to 36 | 37 |
| 11 | 30 to 33 | 34 to 37 | 38 | 38 to 40 | 41 |

Example at 50 Hz with effects used = S = 0. Name bytes include
the terminating zero.

| Name | Header (hex) | Name bytes | Name offset | DTX3 offset |
|---|---|---|---|---|
| `Circus Attractions #2` | `594D5852 0009 0032 00 00 0010 00000028` | 22 | 16 | 40 |

### 3.4 The transformations

**3.4.1** Include transformations and index only with effects bit 5.
Number selected transformations from 1 in tune list order (YMXS,
SPEC.md 1.9). Include starts and changes. Preserve duplicates, omit
names. Use these numbers in mapping columns and 0 for identity.
Key k selects entry k (2.1.5).

**3.4.2** Read O from the long at 16. Add relative offsets without
overflow to obtain P (0 to 8,589,934,590).

| Offset | Bytes | Value |
|---|---|---|
| O | 2 | Transformation count T (1 to 127) |
| O + 2 | 4T | P - O for transformations 1 to T in order |
| P | 2 | Entry count E (1 to 256) |
| P + 2 | E | Entry k at P + 2 + k |

**3.4.3** Write the transformation index after the name, or after
the source index if unnamed. Write transformations in number order.
Zero-pad before each part to a four-byte boundary (3.3.1).

Note: moving this block changes only the long at 16. Bound tunes
place it after the image with offset at 24 (BINARIES.md 1.3).
SNDH indexes follow shared images and can reference a single
stored transformation across subtunes (BINARIES.md 3.1).

**3.4.4** A *page* pairs a transformation with a *form* specifying
256 entries (2.1.5). In bound tunes the `YP` list follows the block
(BINARIES.md 1.1). Index-only readers skip it.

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

<a id="cut-index"></a>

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

**3.5.3** Zero-pad to the next four-byte boundary after transformation
T, otherwise after the name or, if absent, the source index. The cut
index precedes any claim list and the tune table (3.3.1).

### 3.6 The claim list

**3.6.1** In version 16 read P from the long at 24. A timer listed
at init or in any entry is *explicit*. All others are *implicit*
(YMXS, SPEC.md 1.10). Claim the implicit timers in effects used
at init and release them at stop (4.1, 4.7).

Zero-pad to a four-byte boundary after the last present block
(source index, name, transformations, cut index). Write the *claim
list* before the tune table (3.3.1).

| Offset | Bytes | Value |
|---|---|---|
| P | 2 | Entry count N (0 to 65,535) |
| P + 2 | 1 | Bit i keeps and claims effect i at init (0 to 3). Clear bits 7 to 4. |
| P + 3 | 1 | 0 |
| P + 4 + 6(n - 1) | 4 | Entry n row (0 to R - 1) |
| P + 8 + 6(n - 1) | 1 | Effect (0 to 3) |
| P + 9 + 6(n - 1) | 1 | Claim (0) or restore (1) |

Sort by row, restores before claims, then effect 0 to 3. Reject
duplicate triples (3.3.4).

**3.6.2** The host initially owns explicit timers except those
claimed at init. After each row's last write apply entries in order
(2.3.3, 4.1.1, 4.2 step 5). Claim transfers to tune, restore to host.
Reject transfers to the current owner and rows ≥ R (3.3.4).

For loops require identical owners before first RR and after R - 1.
Repeat entries RR through R - 1 on each pass (4.5).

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

Initialise once (4.1), play one row per host call (4.2) and stop
once (4.7). Keep values needed later (R4.6).

### 4.1 Before the first frame

The host passes a bound tune at init and calls at the frame rate
(3.3). Versions below refer to tune files. For playback read these
bound flags independently of bound version (BINARIES.md 1.1 to 1.5).

- Byte 8 bits 5, 6, 7 enable mappings, cuts, copy from frame.
- Byte 10 bits 7, 6, 5, 4 enable sync, lengths, claim list and bar.

1. Require supported version and features (3.3.5), `YMXB` and image
   variant ≥ 3 (DTX3 to DTX6). On failure report -1 and
   preserve registers and timers.
2. Read R, RR, effects used and any claim list (3.6).
3. Resolve first and loop rows per source (RR or end for play once,
   3.1.4). Effects bit 7 assigns the last source to copy (3.1.7).
4. Zero kept target, source, select, count, mapping and cut per
   effect, running cuts, places and frame values. Clear pending
   starts (4.8). Preserved place starts at 0 (1.8.4). For ticks
   before first start see 5.2.1.
5. Read row 0 as current.
6. At level 7 claim used implicit timers, then keep and claim
   init-listed timers (2.3.3), each pass in effect order 0 to 3.

Preserve other timers and all YM2149 registers until set. For
implicit timers the host saves vector, control, enable and mask bits
before init and restores after stop (4.7). The player handles
explicit timers (3.6).

File readers accept versions 7 to 16. Otherwise report the error
(3.3.4) with empty record (7.4).

**4.1.1 The claim list.** Keep frame writes at the same cycles from
call entry as with an empty list. After the last write apply matching
entries in list order, each at level 7 (2.3.3, 3.6).

- Keep before claiming.
- On restore stop, discard pending start (4.8), then restore.
  Treat host-owned explicit timers as stopped in 4.4.1.

A row *runs* effect i if it sets source, control, mapping or cut,
or has a nonzero count byte (4.3). When adding claims for implicit
timers, claim before such rows (tools.md 4.8).

### 4.2 A frame

1. If ended (4.6), return -1 preserving registers and timers.
2. Read current columns in layout order (1, 3.3.5).
3. Apply effects 0 to 3 including mappings, cuts and start syncs
   (4.3). Players process marked effects only, readers all four
   (7.3).
4. Write register columns (4.4).
5. Apply this row's claim entries (4.1.1), including those added
   at binding (BINARIES.md 1.1).
6. Select the next row. After R - 1 select RR if RR < R (4.5),
   otherwise mark ended (4.6).
7. Return 0.

**4.2.1** Ticks can occur between frame or effect steps and between
register writes. They read completed updates and old values elsewhere.
Each operation below is atomic against ticks.

1. Both bytes of a register write (4.4).
2. Making the row current at sync targets (4.4.1).
3. Installing target, place, loop row, mapping and cut at start
   (4.3 step 3).
4. Replacing mapping at remap (4.3.1).
5. Replacing cut and place at recut (4.3.2).
6. Writing select including shared register read-modify-write
   (4.3 step 5).
7. Steps 5 through 7 together for one effect with start sync.

A tick latched before stop falls between its two writes (2.3.3).

Note: for fixed write offsets from the host clock read row 0 at init
(4.1 step 5) and the next row after step 4 at each call's end.

### 4.3 An effect's columns

For effect i (2.3) use target T, source S, control K, count N,
mapping M and cut X. Absent columns are unset. For T, S, M and X
use bits 6 to 0 only when set. If K is unset,
treat its flags as clear and preserve select.

1. If K bit 6 is set and bit 3 clear, stop (2.3.3).
2. Keep supplied T. Unless S stops the timer, keep supplied M and X
   (1.10.3, 1.11.3).
3. Apply the source operation below.
4. For N nonzero or K bit 4 set, write N to timer data and keep N.
   Otherwise preserve count, rewriting it only with K bit 6 set.
5. For set K write and keep select (bits 2 to 0, 1.9.4). A stopped
   timer starts a full period at the data register's count.
6. With K bit 5 set and S unset or 0, move to the first row of the
   last started source's running cut (0 for cut 0).
7. With sync enabled (1.12.1), sync if step 5 started a stopped
   timer on a sync target (4.4.1).

**Step 3.** Apply the first matching case.

| S | Operation |
|---|---|
| Set to 0 | Discard any pending start and stop the timer (2.3.3). |
| 1 to 127, K set with bit 3 set, running timer with a connected source | Save a pending start (4.8). In steps 4 and 5 update the kept count and select only. Skip steps 6 and 7. Preserve the running effect and place. |
| Other start (1 to 127) | Discard any pending start and connect this source immediately. |
| Unset | Apply any remap (4.3.1), then any recut (4.3.2). |

At immediate start install kept target registers, mapping, cut,
last and loop rows at level 7 (1.11.4). Start at F with K bit 5
set. Otherwise use place modulo new R, falling back to F if outside
the cut (1.8.4). Ticks read the new source or the target registers'
frame values for copy (3.1.7).

**Step 7.** Use this row's length and the next tick's period without
advancing place (1.12.2, 1.12.3, YMXS, SPEC.md 3.9.5). For copy,
combine supplied period values with previous values for omissions.
From select to write 1 use the same cycle count as from timeout
to write 1 at a tick (5.1). The next sync follows one period later.

Apply 4.2.1. With zero N and all other columns unset, continue
unchanged.

Note: loading count before select starts a stopped timer at the
new count (YMXS, SPEC.md 3.4.1, 8.4). Without step 7 the old period
would persist until the first tick.

**4.3.1** With S unset, apply each set column at step 3, M before X
(1.10.2). On a stopped timer update only kept values. A source
stop ignores both columns (rule 3(c)). Stop and wrap preserve
kept values. Remaps and recuts preserve pending values. At the
switch install saved mapping and cut for ticks only (1.10.3,
1.11.3).

**4.3.2** A running recut replaces the cut, last and loop rows
(1.11.4). If outside the cut move place to F before the next tick.
On a stopped timer preserve timer and place.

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

After frame syncs (4.4.1) write set registers in this order.

1. R0 through R5 (1.2).
2. R6 (1.5).
3. R11 then R12 (1.7).
4. R8, R9, R10 (1.3).
5. R7 (1.4).
6. R13, restarting the envelope (1.6).

Write even under running effects (writer restrictions in rule 1).
For copy update only the frame value. The next tick writes through
the mapping (3.1.7, 5.1, YMXS, SPEC.md 3.8.3).

After 4.3 update set frame values individually before the first
write or with each write, except in 4.4.1. An intervening tick can
read either value of a later register (4.2.1).

Note: one 68000 `movep.w` writes both bytes.

**4.4.1 Sync.** With sync enabled (1.12.1), proceed as follows
before 4.4 step 1.

1. Atomically make this row's lengths *current* (1.12.2, 5.1) and
   update set period frame values for each sync target (3.1.7).
   Use the last start executed by frame or tick (4.3 step 3, 4.8).
2. Visit A, B, C with coarse bit 5 set. Skip voices where a counting
   timer writes either period register, including copy. Sync targets
   sync at ticks (5.1, YMXS, SPEC.md 3.9.3).
3. Sync remaining marked voices in order at current lengths (1.12.3).
   Use set period bytes and previous frame values for omissions.
   Skip both registers in step 1 of 4.4.

Serve ticks due during syncs after the writes (4.2.1). On a 68000
prepare the row and values before raising to level 7 so only writes
delay ticks.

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

At 4.3 step 3 defer a start only with K and bit 3 set. Test
whether the timer runs with a connected source and, if so, save
a *pending* start in the same atomic operation (4.2.1, YMXS,
SPEC.md 3.5). Otherwise start immediately.

Save source, target from step 2, mapping, cut, count and select
from steps 4 and 5, and K bits 6 and 5. Switch at the running cut's
last row L even on repeat (5.1 step 5).

- Bit 5 set starts at the new cut's first row (0 under cut 0).
- Bit 5 clear uses (L + 1) modulo new length. If outside the new
  cut use its first row (1.8.4, YMXS, SPEC.md 3.5.3).

Each timer has one pending slot. Deferral replaces it. Immediate
start (including unset K) and source stop clear it. With S unset,
rate changes, remaps and recuts apply as usual but preserve pending
values (1.10.3, 1.11.3, YMXS, SPEC.md 3.5.5). Wrap and end preserve
pending starts (4.5, 4.6). The stop call releases timers (4.7).

Note: under cut 0, L + 1 is old length R. Initial rows below use
new length R' and place P at the frame (1.8.4).

| R | R' | a start at its frame, bit 5 at 0 | a deferred start, bit 5 at 0 | either, bit 5 at 1 |
|---|---|---|---|---|
| 2 | 2 | P | 0 | 0 |
| 4 | 4 | P | 0 | 0 |
| 16 | 4 | P modulo 4 | 0 | 0 |
| 4 | 3 | P modulo 3 | 1 | 0 |
| 2 | 4 | P | 2 | 0 |
| 4 | 16 | P | 4 | 0 |

Deferred sync targets and 4.3 step 7 at a pending switch are
reserved (rule 2(k), 8.10, YMXS, SPEC.md 3.9.5).

---

## 5. The tick

### 5.1 A tick

Use the installed target, running mapping and cut (4.3, 4.3.1,
4.3.2).
At the current place map only the last value (2.1.5, 3.2.2).
For each write select at `$FFFF8800` and write data at `$FFFF8802`.

1. Write columns in order except the marker column (2.1).
2. Write the marker column (the only write for one column).
   It may differ from the last value column.
3. Test for end. For cuts 1 to 127 compare place to L, ignoring
   bit 7. For counted cut 0 test R - 1 (3.1.6). For marked cut 0
   test bit 7 of the byte written in step 2.
4. Before end, advance place in every column.
5. At end apply the first matching case.
   - **Pending start** (4.8). Stop if saved bit 6 is set (2.3.3).
     Write saved count then select (1.9.4). Activate pending source,
     target, mapping, cut and place. Preserve kept mapping and cut
     (1.10.3, 1.11.3). Clear pending.
   - **Repeat.** Move to loop row (RR for cut 0, 1.11.4).
   - **Play once.** Stop (2.3.3). Preserve final place and register
     values until set.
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
to 5 after step 5. Only a higher-priority timer tick or frame may
nest then. Serve equal or lower priorities afterwards. Lowering
the level before step 4 could advance a new source installed by
a nested frame instead of the source just read.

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

**Rule 1.** Leave R0 to R12 unset while an effect runs on the
register (YMXS rule 1).

- 1(a) Omit on start. A stop may set the register.
- 1(b) Omit if the stop row also starts another effect on it.
- 1(c) R13 is exempt (1.6.2).
- 1(d) Continue effects across wrap (4.5). Apply 1(a) every pass.
- 1(e) Copy from frame updates frame values for ticks (3.1.7,
  YMXS rule 1(e)).
- 1(f) Coarse bit 5 and lengths are exempt. A row can mark sync
  under a period effect. The effect performs it using the supplied
  length (4.4.1, 5.1, YMXS rule 1(f)).

**Rule 2. Encode effects with their assigned numbers.**

- 2(a) For a clear effects used bit (3.3) omit `Change` and leave
  all columns unset except optional stop (source 0). Players skip
  these effects, readers record stops (4.2, 7.3, YMXS rule 3(a),
  YMXS, SPEC.md 1.10, 4.3).
- 2(b) Use source 0 to S (3.3), target 0 to 24 (also 25 to 27
  with sync enabled, 1.12.1), mapping 0 to T (3.4) and cut 0 to U
  (3.5). Match source and target widths (2.1.2).
- 2(c) An unset target reuses the kept target across rows and wrap
  (4.5). Track per effect in frame order. At row 0 and repeat mark
  it *open*, unequal to any number. Write and keep differing supplied
  targets. Omit for starts without a target (2(l)).
- 2(d) Keep marker position fixed (2.1). Two-column sources cannot
  cross groups (tone including sync, noise, `setEnvelope`).
  Three-column sources cannot serve both `setBuzzer` and
  `setVoiceA`, `setVoiceB` or `setVoiceC` (6.5).
- 2(e) Marker registers use at most seven bits. Other and counted
  columns use full bytes (3.1.6). Count both `setEnvelope` columns
  except in marked versions 4 and 5 (2.1.3, 2.1.4).
- 2(f) For counted `setR7` store mixer value or key k (0 to 63)
  as k + 192. Ticks write direction bits 7 and 6 directly (1.4.2,
  2.1.5, YMXS, SPEC.md 5.1, 3.6.5). Reject keys ≥ 64 and sharing
  with `setR0`, `setR2`, `setR4`, `setR11` or `setR12` (6.5).
- 2(g) Map only the last target register. At start use its part
  after applying the row (3.4.1, YMXS, SPEC.md 1.7). On change use
  the supplied part for the running target, if present.

**Tracking mappings and cuts (2(g), 2(i)).** Track each column per
effect in row order. An unset column reuses the kept value across
wrap. The switch tick cannot be inferred from rows alone.

| Value | Use | Initial |
|---|---|---|
| *Kept* | Later starts | 0 |
| *Running* | Current ticks | 0 |
| *Pending* | Deferred start | None |

Each value is open or numeric. Pending can also be absent. Write
requested number v with the set bit.

- **Start.** Write v if different from kept. Keep v. For immediate
  starts set running to v and clear pending. For deferred starts set
  pending to v and mark running open unless already v.
- **Change, idle or running.** Omit if v equals running. Otherwise
  write v with source unset and keep v. Set running to v if pending
  is absent or v, else open.
- **Stop.** Omit the column (3(c)), clear pending and set running
  to kept.
- **Repeat row.** Before processing it, mark all three open to force
  the next start or change to write. Do this for mappings only if
  the effect ever selects a transformation, for cuts only if it ever
  selects a numbered cut. Otherwise keep 0 and write byte 0 throughout.

- 2(h) For the last value (1.10.1), require k ≤ each selected
  transformation's last key (YMXS, SPEC.md 3.6.5). If k needs marker
  bit 7, count a single column mapped at every start (3.1.6).
  Otherwise reject such keys (6.5). Encode per 2.1.5.

  | Key column | Range | Stored value |
  |---|---|---|
  | Marked, with marker | 0 to 127 | k in bits 6 to 0 |
  | `setR7` | 0 to 63 | k + 192 |
  | Other | 0 to 255 | k |

- 2(i) Check both bounds of cuts 1 to 127 against the started source,
  or every source started on that timer for recuts (YMXS, SPEC.md
  1.11). Track as in 2(g). Use 0 for starts with omitted or whole
  cut. Otherwise use the cut number, including recuts (3.5.1).
- 2(j) Start copy under cut 0 (3.1.7). At start and on remaps until
  another start, require k ≤ E - 1 for transformation n, testing
  initial 0 and every row value of the last target register (2.1.5).
- 2(k) Start sync targets 25 to 27 immediately. Keep mapping and
  cut 0 throughout (8). Reject `syncVoiceA` to `syncVoiceC`,
  YMXS targets 28 to 30 (6.5).
- 2(l) Use target, prescaler, count and parts kept after the start
  row (YMXS, SPEC.md 1.7). Omit columns that differ between first
  pass and loop. Reject kept values differing from YMXS on either
  pass and control writes with differing prescalers (6.5).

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
- 4(e) Track five values per effect in row order.
  - Kept select and count start at 0.
  - Pending select and count start absent. A deferred start can
    still install them. Any kept or pending field may be *open*,
    unequal to every number (1.9).
  - *Counting* starts false. Only true permits omitting rate columns
    at start. False can include a running play-once source.

Encode control per 1.9.2 with bit 7 set, including bit 4 for zero
count (rule 5). Write the operation's count in the count column.

**Start.** Compare post-row YMXS select and count (2(l)) with the
pair kept before the row. Write both for either reset, deferral, counting
false or either difference. Otherwise omit both. Update as below,
marking fields differing between passes open.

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

**Rule 6.** Align R and any RR below R to multiples of packing unit
k (DTX R5.6 and R5.11). Pack aligned tables unchanged. Otherwise
pad first (6.3). Encode every row including repeated copies in order
under rules 1 to 5. Use padded indices for claims and restores
(3.6.3), RR and R - 1 in 2(c), 2(g) and 4(e).

### 6.3 The padding

An *unset row* adds one empty frame. Leave register and effect
columns unset. Running effects continue. Copy preceding sync lengths
if present (1.12.2, 5.1).

For k = 2 or 4 apply these steps in order. Unit 1 always fits.

1. For a loop with RR mod k ≠ 0, insert N = k - (RR mod k) unset
   rows before RR. Increase R and RR by N.
2. If R mod k ≠ 0, let L = R - RR for loops, 0 for play once.
   - For L = 1 to 63 repeat the original L rows starting at RR
     until k divides the new R. T counts all copies including the
     original (2 or 4).
   - Otherwise append N = k - (R mod k) unset rows and increase R by N.

Report each addition using R and RR immediately before it. For
N = 1 use `1 unset row`, for L = 1 use `the loop's 1 row` and for
T = 2 use `written twice`.

| Addition | Message |
|---|---|
| Before RR | `padded: N unset rows at row RR, before the repeat row, so the table packs at unit k` |
| Copies | `padded: the loop's L rows written T times, so the table packs at unit k` |
| At end | `padded: N unset rows at row R, so the table packs at unit k` |

Note: one extra frame lengthens loops shorter than 64 rows by at
least a sixty-fourth. Repeating the loop preserves its period.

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
(sinus SID) and 4 (sync buzzer). Kind 3 and a digidrum outside the
recording have no source. For another flag, N is the number of a source
of the file with the rows and the repeat row of that kind and value: S
where S is one, else the first, and 0 where the file has none.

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
| Otherwise a flag with a source and S = 0 | `F: effect i runs no source where the dump flags kind K` |
| Otherwise a flag with a source, S nonzero and a different source, target, select or count | `F: effect i runs source S (kind K value V) on Rt at P/C, not source N (kind K2 value V2) on Rt2 at P2/C2` |
| Drum flag with a source, S nonzero but no start on i | `F: the drum is not started` |
| Absent flag or a flag without a source, with S ≠ 0 outside an active drum interval | `F: effect i runs source S where the dump flags no effect` |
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
| R > 1,048,768, padding included (3.3.3) | `the table is R rows, and a tune's table is 1048768 at most (SPEC.md 3.3.3)` |

---

## 7. What a reader reports

### 7.1 The record

Model section 4 from the tune file (3.3). Record register writes
and effect columns (R2.4), excluding ticks and start sync writes
(4.3 step 7, YMXS, SPEC.md 7.1).

Emit the header then frames in order, one US-ASCII JSON object per
line. Use the specified key order, decimal integers, `true` and
`false`, no spaces and a final LF (byte 10) per line (YMXS, SPEC.md
7.2).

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

List sources from index 1, omitting copy (3.1.7). Use `[]` if
empty. Emit each as `{"rows":[...],"repeat":RR}`.

- In `rows` list C × R bytes (0 to 255) by row then column,
  both from 0. Use stride (3.1.2), not tick order (2.1.1). Include
  every marker, even early bit 7 (3.2.1, 6.4). Omit index bit 31
  for both encodings (3.1.1).
- For `repeat` use DTX1 RR (3.1.4). Play once uses R, where YMXS
  uses `null` (YMXS, SPEC.md 7.3).

After `sources` append fields in table order using E (3.3).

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

**Effects.** In `e` include effects with any set target, source,
control, count, mapping or cut, regardless of effects used (1.1.3,
4.2). Order keys `"0"` to `"3"` numerically. Use `{}` if empty.

For each effect emit one object with these keys in order. Include
`mapping` from version 10 and `cut` from 11, even for absent columns.

    {"target":t,"source":s,"select":p,"count":c,"timer":b,"place":b,"deferred":b,"mapping":m,"cut":u}

Numeric fields start at 0. Report kept values after the row, including
updates saved without hardware writes for a pending start. Unset
columns preserve them.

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

Report the three flags as booleans for this row only, all `false`
for unset control. On the first frame after playback emit
`{"result":-1}` (4.6).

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

<a id="square-example"></a>

Note: one encoding of [YMXS 7.6][square] uses zeros for unused bits.
Timer A is effect 0. Identity and a whole-table cut need no extra
columns, so use version 9. The source bytes are 13 and 128. The
second byte encodes 0 with the end marker (3.2.1). The record includes
that marker (7.2). Register writes match the YMXS example.

[square]: https://github.com/odipar/YMXS/blob/main/doc/SPEC.md#square-example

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

Player behaviour is unconstrained below. Resolved clauses retain
their numbers elsewhere (8.1 in 3.3.4, 8.4 in 1.8.4, 8.6 in 4.2.1
and 5.2.1, 8.9 in 2.1.5 and 3.1.7).

**8.2** Targets 28 to 127 (2.1).

**8.3** Sources with more than three columns or values wider than
one byte (3.1.3). RR > R for sources or tunes (3.1.4, 3.3.3).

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

**8.7** Transforming any value before the last (1.10.1).

**8.8** More than 65,535 rows per cut (1.11) or counted source
(3.1), or more than 65,534 per two- or three-column source (3.1.3).

**8.10** Transformed, cut (1 to 127) or deferred sync targets
25 to 27. Step 7 of 4.3 at a pending switch (2.1, 4.8, rule 2(k)).
