# Chip and format terminology

This document explains the chips of the Atari ST and the terms that the
other documents use. A term is in bold where it is defined, and the
[glossary](glossary.md) lists where that is (requirements.md R0.6 to
R0.9). Ranges include both ends. `Note:` marks text that explains and
does not define. The ranges of the registers, the bits of a volume and
the effect of a write to R13 are defined in YMXS, SPEC.md 2.

---

## 1. The sound chip

**1.1 The chip.** The **YM2149** is Yamaha's variant of the AY-3-8910.
In an Atari ST it runs at 2 MHz. It has sixteen registers of one byte. A
**register** keeps its value until the next write. Fourteen of them are
for sound. The other two, R14 and R15, are I/O ports, which belong to
the host.

| register | bits | what it is |
|---|---|---|
| R0, R1 | 8 + 4 | voice A **tone period**, fine and coarse: one 12-bit number |
| R2, R3 | 8 + 4 | voice B tone period |
| R4, R5 | 8 + 4 | voice C tone period |
| R6 | 5 | **noise period** |
| R7 | 8 | **mixing** in bits 5 to 0; the I/O port directions in bits 7 and 6 |
| R8, R9, R10 | 5 each | voice A, B, C **volume**: bits 3 to 0 the level, bit 4 the envelope's level instead |
| R11, R12 | 8 + 8 | **envelope period**, fine and coarse: a 16-bit divider |
| R13 | 4 | **envelope shape** |
| R14, R15 | 8 each | the two I/O ports |

**1.2 Bits 7 and 6 of R7.** These set the direction of the two ports. On
the ST both must be 1, for output. A tune has only bits 5 to 0, and only
those are reported (SPEC.md 7). Note: YMXS, SPEC.md 8.7 leaves it to a
player how it sets the other two.

**1.3 Generators.** A **signal** is a sequence of values at some rate,
such as a square wave, noise or a sample. The chip has five
**generators** of signals:

- Three **tone generators**. Each counts to its period, changes level,
  and counts again, which makes a square wave.
- One **noise generator**. It makes a pseudo-random pattern of bits with
  a shift register. The three voices share it.
- One **envelope generator**. It goes through one of sixteen shapes.

**1.4 Period.** The **period** of a generator is the number to which it
counts before its next step: a change of level of a tone, a new bit of
the noise or a new level of the envelope. A longer period is a lower
pitch.

    tone frequency     = 2,000,000 / (16 x tone period)
    noise clock        = 2,000,000 / (16 x noise period)
    envelope frequency = 2,000,000 / (256 x envelope period)

**1.5 Noise period.** R6 is the period of the noise, in five bits, from
0 to 31. All voices have the same noise. For each voice you can only
choose whether it is heard, and at which volume.

**1.6 The envelope.** The envelope is a movement of the volume that the
chip makes by itself. Of the sixteen shapes, two sawtooths and two
triangles repeat. The other twelve run once. Every write to R13 starts
the envelope again, even with the same value (YMXS, SPEC.md 2.5). To let
it go on, leave column 13 unset (SPEC.md 1.6).

Note: the envelope is a poor choice for a melody. Its divisor is 256, so
neighbouring periods are far apart. Periods 18 and 17 are 434 and 460
Hz, about a semitone. A sync buzzer (5.4) therefore uses a timer for the
pitch.

**1.7 Voices.** The chip has three **voices**, A, B and C. Each has a
**volume** register, R8, R9 or R10, and two **mixing** bits in R7.

- Bit 4 of a volume selects the envelope. The level in bits 3 to 0 is
  then not used (YMXS, SPEC.md 2.3).
- Bits 5 to 0 of R7 mute. A bit at 1 mutes the tone or the noise of one
  voice (YMXS, SPEC.md 2.4).

**1.8 The DAC.** The **DAC** turns a level into a voltage. Its steps are
nearly logarithmic. It has 16 levels for the volume registers and 32 for
the envelope. A sample must therefore be converted: each amplitude
becomes the number of the nearest level (R5.3).

---

## 2. The timers

**2.1 The MFP.** The **MFP** is the MC68901, a separate chip with four
**timers**, A to D. Its clock is 2,457,600 Hz, and is independent of
that of the YM2149. Effects 0, 1, 2 and 3 use Timers A, D, B and C
(SPEC.md 2.3). The player claims the timers of a tune at init, before
the first row, unless the tune has another moment for it, from version
16 on (2.5).

Timer C is also the 200 Hz clock of the operating system, which stops
when a tune claims it. The player must then be called from another
interrupt (BINARIES.md 5). Timer D is also the clock of the serial port,
which has another speed while a tune has that timer.

**2.2 The rate.** The clock is first divided by the **prescaler** of a
timer. The timer counts down from its **timer count** at that speed. At
zero it interrupts, which is one tick (4.2), and starts again. The count
is 1 to 255, or 0 for 256. The **rate** in ticks for each second is

    rate = 2,457,600 / (prescaler x timer count)

The hardware can do 48 (count 0, prescaler 200) to 614,400 (count 1,
prescaler 4). YMXS allows at most 125,000 (YMXS, SPEC.md 3.3.4).

**2.3 The two registers.** The **timer data register** has the count.
The **timer control register** has a number for the prescaler, the
select. A select of 0 stops the timer.

| Select | Prescaler |
|---:|---:|
| 1 | 4 |
| 2 | 10 |
| 3 | 16 |
| 4 | 50 |
| 5 | 64 |
| 6 | 100 |
| 7 | 200 |

Timers A and B each have a control register, with the select in the
lowest three bits. The other bits are written as 0. One of them, bit 3,
selects another mode. Timers C and D share one register, with C in bits
6 to 4 and D in bits 2 to 0. A write for one of them must leave the bits
of the other as they are.

| timer | control register | data register | vector | enable and mask bit |
|---|---|---|---|---|
| A | $FFFA19, bits 3 to 0 | $FFFA1F | $134 | bit 5 of IERA and IMRA |
| B | $FFFA1B, bits 3 to 0 | $FFFA21 | $120 | bit 0 of IERA and IMRA |
| C | $FFFA1D, bits 7 to 4 | $FFFA23 | $114 | bit 5 of IERB and IMRB |
| D | $FFFA1D, bits 3 to 0 | $FFFA25 | $110 | bit 4 of IERB and IMRB |

The enable registers are IERA (`$FFFA07`) and IERB (`$FFFA09`). The
pending, in-service and mask registers are 4, 8 and 12 bytes further.

**2.4 A write to a running timer.** A new count is used when a running
timer reaches zero. A stopped timer uses it at once, and begins to count
when the select is written (YMXS, SPEC.md 3.3.5, 3.4.1).

To stop a timer, write a select of 0, and then clear its pending bit.
That drops a tick which came at the last moment. Bit 6 of the control
column means that a row does this before it writes the count and the
select (SPEC.md 1.9).

**2.5 Claim and release.** A player changes only the timers of its tune.
For those it follows the steps of SPEC.md 2.3.3, in that order:

| The player | Action |
|---|---|
| **claims** | Stop, install the vector, clear pending, set enable and mask. |
| **releases** | Stop, clear enable, mask and pending. |
| **keeps** | Save the vector, control, enable and mask registers. |
| **restores** | Stop, write any host count, restore vector, enable, mask and control bits. |

From version 16 on a tune can have a **claim list**, with the timers
that are claimed at init and the changes at the end of later calls
(SPEC.md 3.6).

- **Explicit timer.** It is in the list. The player saves the settings
  of the host before each claim. It restores them where the list has a
  restore, or at the stop if the tune still has the timer.
- **Implicit timer.** The tune uses it, but it is not in the list. The
  player claims it at init and releases it at the stop. Saving and
  restoring the settings is the work of the host.

A **fill** is an addition by a tool, which makes implicit timers
explicit (tools.md 4.8). With `-lazy` it adds a **lazy claim**, at the
end of the call before the first use. With `-restoreG` it adds a restore
after a stop, provided that the timer is idle for at least G frames.
Release 0.26.0 had [separate cores](history/lazy.md) for this.

Note: YMXS, SPEC.md 8.4 leaves this procedure to the player.

---

## 3. Tables, rows and procedures

**3.1 A table.** A **table** has four fields of **metadata** (DTX,
SPEC.md 1). `R` is the number of rows, `C` the number of columns, and
`W` the number of bytes in each value, 1, 2 or 4. `RR` is the row from
which the table repeats, or `R` if it plays once. The variant of DTX
determines how the rows are stored (R1.2).

**3.2 A row.** A **row** has `C` values, one for each **column**. What a
column means is defined by the format that uses the table (R2.1). An
**unset row** leaves all columns of a tune unset. The registers then
keep their values, and running timers go on (SPEC.md 6, rule 6).

**3.3 Yielding.** To read a table one row at a time, on a clock, is
**yielding**. It begins at row 0. After the last row it ends if `RR`
equals `R`, and otherwise goes on from `RR`, each time again. Two clocks
can read the same table, and each is then at a row that does not depend
on the other. For a timer, that row is its place, which begins at 0
(YMXS, SPEC.md 3.4.2 and SPEC.md 4.1 step 4).

**3.4 A procedure.** At each step of the clock a **procedure** writes
the row to the chips. Frames (4.1) and ticks (4.2) have different
clocks, different tables and different procedures.

---

## 4. Frames and ticks

**4.1 A frame.** The host calls the player at the frame rate of the tune
(SPEC.md 3.3). One **frame** is one such call. The player goes to the
next row of the tune, and writes the columns that it sets (SPEC.md 4).
After the end of a tune that plays once, a call returns -1 and leaves
the registers as they are.

**4.2 A tick.** A **tick** is one interrupt of a timer (2.2). The player
reads a row of the source, and writes one, two or three registers, which
the target selects (SPEC.md 2.1, 5). Note: YMXS, SPEC.md 8.5 does not
say where in a frame a tick comes. SPEC.md 4.2.1 defines that for YMXR.

**4.3 Row and frame.** A *row* is data in a table. A *frame* is a moment
of playback. In a tune that repeats, one row can be many frames.

**4.4 What each writes.** A frame writes the registers that its row
sets, and a tick those of its target. While an effect runs on a
register, the rows leave it alone, by rule 1 of SPEC.md 6. The
exceptions are R13, copy from frame, and the sync of a voice (rules
1(c), 1(e) and 1(f)).

---

## 5. Effects

**5.1 An effect.** An **effect** is a source that plays on a target, at
the rate of one timer (YMXS, SPEC.md 1.7). It has columns for the
target, the source, the control and the count (SPEC.md 1.8, 1.9), and
can also have one for a mapping, one for a cut, and three for a note
with its detune (SPEC.md 1.10, 1.11, 1.14).

The **effect rate** is the rate of the timer (2.2). The control and the
count set it, at a start or in a later row. A row that leaves both unset
does not change it.

**5.2 Square wave and SID voice.** A **square wave** is a source of two
rows that repeats, with a level and then 0. A **SID voice** plays this
wave on a volume register, at a rate that follows the pitch of the note.
Every change of the note therefore needs a new rate.

**5.3 Sample and digidrum.** A **sample** is a recording, converted to
levels of the DAC, with one level for each tick (1.8). A **digidrum**
plays a sample once, on a volume register, at the rate of the recording.
Note: the converter ends each drum with a row at level 13. The voice
stays at that level when the timer stops.

**5.4 Sync buzzer.** A **sync buzzer** is a source of one row on
`setR13`, which repeats. Every tick starts the envelope again (1.6). The
rate of the timer is the pitch, and the row is the shape.

Does Timer A always drive voice A? No, the target selects the register.
In Steen's [*Hydrophobic Sealant*][song], Timer A goes from R8 to R13 in
row 768, and every tick starts the envelope with shape 14. In row 769
Timer B starts `square 15` on R8, while the buzzer on Timer A goes on.

[song]: https://github.com/odipar/YMXS/blob/main/doc/tunes/hydrophobic.ymxs

**5.5 Source kinds.** The tools report three kinds of source: squares,
drums and buzzers (5.2 to 5.4). Dumps can also have a fourth, the sinus
SID, which the converter reports and drops (tools.md). These kinds are
not in a tune file, and a player reads only the table of a source
(SPEC.md 2.2).

**5.6 Fade.** A fade makes a sample softer in steps, without starting it
again. It uses transformations. For keys 0 to 15,
`Vn[k] = floor(k * n / 15)` scales the sample to volume n. On
`setVoiceA`, start with `[identity, identity, V15]`, and then change the
last part to lower and lower tables, down to `V0`. The pitch does not
change. On `setR8` the mapping has only that one part. Without a
transformation a source plays as it is, with the identity
([writing.md](writing.md) 5.7; SPEC.md 1.10, 2.1.5).

**5.7 Pitch source.** A row of most sources is a value for a register. A
row of a **pitch source** is a **level**, a number from 0 to 15, and a
**pitch target** writes the period of that level (SPEC.md 2.1.6). The
rows of the tune set a **note** and a **detune** for the effect. The
period is an entry of a **scale**, a table of periods in equal steps of
pitch:

    period = scale[note + detune[level]]

The same detune therefore has the same intervals on every note. One
source can play a vibrato or a chord (YMXS, SPEC.md 3.10.9), and a new
note needs one row of the tune and no new start. The scales and the
detunes are in the **pitch block** of the tune file (SPEC.md 3.7).
