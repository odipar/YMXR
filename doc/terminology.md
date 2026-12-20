# Chip and format terminology

Use the [glossary](glossary.md) to find a definition. Each clause
defines the terms in bold (requirements.md R0.6 to R0.9). Ranges
include both ends. `Note:` introduces informative text. YMXS, SPEC.md 2
defines register ranges, volume bits and writes to R13.

---

## 1. The sound chip

**1.1 The chip.** The **YM2149** is Yamaha's AY-3-8910 variant. It
runs at 2 MHz on an Atari ST. Each **register** keeps one byte until
the next write. Of the sixteen registers, fourteen control sound.
The host owns the I/O ports R14 and R15.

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

**1.2 Bits 7 and 6 of R7.** Set both port directions to 1 on the ST. Write
bits 5 to 0 from the tune and report only those bits (SPEC.md 7). Note:
YMXS, SPEC.md 8.7 leaves the method open.

**1.3 Generators.** A **signal** is a sequence of values at a rate, such
as a square wave, noise or a sample. The chip has five **generators**.

- Three **tone generators** count periods, switching level at each period
  end to produce square waves.
- One **noise generator** uses a shift register to produce a pseudo-random
  bit pattern shared by three voices.
- One **envelope generator** counts through one of sixteen shapes.

**1.4 Period.** A generator's **period** counts clock steps per cycle. A
longer period lowers pitch.

    tone frequency     = 2,000,000 / (16 x tone period)
    noise clock        = 2,000,000 / (16 x noise period)
    envelope frequency = 2,000,000 / (256 x envelope period)

**1.5 Noise period.** R6 sets the shared noise divider (five bits,
0 to 31). Only mixing and volume vary by voice.

**1.6 The envelope.** Of sixteen four-bit shapes, two sawtooths and
two triangles repeat. The other twelve run once. Every R13 write
restarts the envelope, even at the same value (YMXS, SPEC.md 2.5).
Leave column 13 unset to continue the envelope (SPEC.md 1.6).

Note: with divisor 256, periods 18 and 17 produce 434 and 460 Hz,
about a semitone apart. A sync buzzer (5.4) uses timer pitch instead.

**1.7 Voices.** Each of the three **voices** A, B and C has a
**volume** register (R8, R9 or R10) and **mixing** bits in R7.

- Volume bit 4 selects the envelope level, overriding bits 3 to 0
  (YMXS, SPEC.md 2.3).
- Each set bit in R7 bits 5 to 0 mutes tone or noise for one voice
  (YMXS, SPEC.md 2.4).

**1.8 The DAC.** The **DAC** has nearly logarithmic output levels,
16 for volume registers and 32 for the envelope. Convert each sample
amplitude to a volume index (R5.3).

---

## 2. The timers

**2.1 The MFP.** The MC68901 **MFP** clocks four **timers** A to D
at 2,457,600 Hz independently of the YM2149. Effects 0, 1, 2 and 3
use A, D, B and C respectively (SPEC.md 2.3). Claim used timers at
init before the first row, except as scheduled in version 16 (2.5).
Claiming C stops the operating system's 200 Hz clock. Call the player
from another interrupt (BINARIES.md 5).

**2.2 The rate.** Each timer counts down on the clock divided by its
**prescaler**. At zero it interrupts (one tick, 4.2). The **timer count**
is 1 to 255, with 0 encoding 256. The **rate** in ticks per second is

    rate = 2,457,600 / (prescaler x timer count)

Hardware ranges from 48 (count 0, prescaler 200) to 614,400 (count 1,
prescaler 4). YMXS rejects rates above 125,000 (SPEC.md 3.3.4).

**2.3 The two registers.** The **timer data register** sets the
count. In the **timer control register**, select 0 stops the timer.

| Select | Prescaler |
|---:|---:|
| 1 | 4 |
| 2 | 10 |
| 3 | 16 |
| 4 | 50 |
| 5 | 64 |
| 6 | 100 |
| 7 | 200 |

A and B use separate registers. Set bits 2 to 0 to the select value.
Clear mode bit 3 and bits 7 to 4. C and D share a register. Write C in
bits 6 to 4 or D in bits 2 to 0, preserving the other timer's bits.

| timer | control register | data register | vector | enable and mask bit |
|---|---|---|---|---|
| A | $FFFA19, bits 3 to 0 | $FFFA1F | $134 | bit 5 of IERA and IMRA |
| B | $FFFA1B, bits 3 to 0 | $FFFA21 | $120 | bit 0 of IERA and IMRA |
| C | $FFFA1D, bits 7 to 4 | $FFFA23 | $114 | bit 5 of IERB and IMRB |
| D | $FFFA1D, bits 3 to 0 | $FFFA25 | $110 | bit 4 of IERB and IMRB |

From IERA ($FFFA07) or IERB ($FFFA09), add 4 bytes for pending,
8 for in-service and 12 for mask.

**2.4 A write to a running timer.** A new count loads at zero on a
running timer and immediately on a stopped timer. Writing the select
then starts a stopped timer at that count (YMXS, SPEC.md 3.3.5, 3.4.1).
To stop, write select 0 and clear pending, discarding any tick latched
during the stop. Control bit 6 requests this reset before count and
select writes (SPEC.md 1.9).

**2.5 Claim and release.** A player leaves timers outside the tune
unchanged. For a timer in use, apply the steps in SPEC.md 2.3.3 in
order.

| The player | Action |
|---|---|
| **claims** | Stop, install the vector, clear pending, set enable and mask. |
| **releases** | Stop, clear enable, mask and pending. |
| **keeps** | Save the vector, control, enable and mask registers. |
| **restores** | Stop, write any host count, restore vector, enable, mask and control bits. |

The version 16 **claim list** schedules initial claims and changes
at call end (SPEC.md 3.6).

- **Explicit timer.** Listed. Save before each claim and restore
  as listed or at stop if still claimed.
- **Implicit timer.** Used but unlisted. Claim at init, release at
  stop. The host saves and restores settings.

A **fill** makes implicit timers explicit (tools.md 4.8). With
`-lazy`, a **lazy claim** occurs at call end before first use.
`-restoreG` permits restore after a stop with at least G frames
before reuse. Release 0.26.0 used [separate cores](lazy.md).

Note: YMXS, SPEC.md 8.4 leaves this procedure to the implementation.

---

## 3. Tables, rows and procedures

**3.1 A table.** A **table** has four **metadata** fields (DTX,
SPEC.md 1). `R` counts rows, `C` columns and `W` bytes per value
(1, 2 or 4). `RR` selects the repeat row or equals `R` for play
once. The DTX variant defines row layout (R1.2).

**3.2 A row.** A **row** contains `C` values, one per **column**.
The enclosing format assigns meaning to each column (R2.1). An
**unset row** sets no tune column. Registers retain their values
and running timers continue (SPEC.md 6, rule 6).

**3.3 Yielding.** **Yielding** reads one row per clock advance.
Each clock tracks its row independently, even on a shared table.
Start at row 0. After row `R` - 1, end if `RR` equals `R`, otherwise
continue from `RR` on every wrap. A timer's source row is its place,
initially row 0 (YMXS, SPEC.md 3.4.2 and SPEC.md 4.1 step 4).

**3.4 A procedure.** On each advance the clock calls a **procedure**
to write the row to the chips. Frames (4.1) and ticks (4.2) use
different tables, clocks and procedures.

---

## 4. Frames and ticks

**4.1 A frame.** The host calls the player at the tune's fixed frame
rate (SPEC.md 3.3). One **frame** advances the tune table and applies
the set columns (SPEC.md 4). After a tune that plays once ends, each
call reports -1 and preserves the registers.

**4.2 A tick.** Each timer interrupt (2.2) produces a **tick**.
The player reads a source row and writes one, two or three registers
through the target (SPEC.md 2.1, 5). Note: YMXS, SPEC.md 8.5 leaves
the position of a tick within a frame open. SPEC.md 4.2.1 defines it
for YMXR.

**4.3 Row and frame.** Use *row* for stored data and *frame* for
playback.

**4.4 What each writes.** A frame writes registers set in its row.
A tick writes the target registers. While an effect runs, rule 1 of
SPEC.md 6 reserves those registers for the effect, except R13.

---

## 5. Effects

**5.1 An effect.** An **effect** connects a source to a target on
one timer (YMXS, SPEC.md 1.7). Its base columns select the target,
source, control and count (SPEC.md 1.8, 1.9). Additional columns can
select a mapping or cut (SPEC.md 1.10, 1.11).

The **effect rate** is the timer rate (2.2). Control and count set
it at a start or retune. Leaving both unset preserves the rate.

**5.2 Square wave and SID voice.** A **square wave** repeats two
rows (a level, then 0) from row 0. A **SID voice** drives a volume
register with this wave at a rate proportional to note
frequency. Set the rate on each note change.

**5.3 Sample and digidrum.** A **sample** is a recording converted to
DAC levels, one per tick (1.8). A **digidrum** plays a multi-row
sample once on a voice's volume register at the recorded rate.
Note: the converter ends with a marked row at level 13. The voice
retains that level when the timer stops.

**5.4 Sync buzzer.** A **sync buzzer** repeats one `setR13` row.
Each tick restarts the envelope (1.6). Timer rate sets pitch and
the row selects shape.

**Does Timer A always drive voice A?** No. Compare two rows of
Steen's [*Hydrophobic Sealant*][song]. On row 768 Timer A switches
from R8 to R13. Each tick restarts the envelope with shape 14.
On row 769 Timer B starts `square 15` on R8 while Timer A continues
to drive the buzzer. The target selects the register.

[song]: https://github.com/odipar/YMXS/blob/169ecf25bd47723e8a71c43fca53dba1dbe9f81b/doc/tunes/hydrophobic.ymxs

**5.5 Source kinds.** Tools report squares, drums and buzzers
(5.2 to 5.4). The converter reports and drops sinus SID, a fourth
dump kind (tools.md). Only the source table is encoded and read by
the player (SPEC.md 2.2).

**5.6 Fade.** A fade changes sample volume through successive lookup
selections, without restarting the source. For keys 0 to 15, define
`Vn[k] = floor(k * n / 15)`. On `setVoiceA`, start through
`[identity, identity, V15]`, then remap through lower levels down to
`V0`. Tone values remain unchanged. On `setR8`, the mapping has one part.
Transformations are optional; identity writes source values unchanged
([writing.md](writing.md) 5.7; SPEC.md 1.10, 2.1.5).
