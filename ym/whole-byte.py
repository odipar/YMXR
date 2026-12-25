#!/usr/bin/env python3
"""Makes a tune in which a timer writes whole bytes to a register, to hear
what versions 5 and 6 made possible (SPEC.md 3.1.6).

  python3 ym/whole-byte.py | bin/ymxs-to-prg -r4800 > dist/whole/TUNE.PRG
  ym/hatari.sh dist/whole

Bit 7 of a row is the marker. Before version 5, a source could therefore
only write to registers with seven bits or fewer: a volume, a coarse tone,
or the envelope shape. A counted source does not have a marker, and its
rows are whole bytes. It can write to the six registers that use all eight
bits: the three fine tones, the mixer, and the two bytes of the envelope
period (SPEC.md 2.1.2). Version 6 also has counted sources of several
columns, so that one timer can write both bytes of the envelope period
(SPEC.md 2.1.3).

No dump results in such a tune, because a YM file has the registers of each
frame and no effects of this kind. It has to be written as a structure, as
this program does.

The tune has six sections of 800 rows at 50 Hz, 16 seconds each, with the
same melody on voice B:

  1. voice A at 440 Hz, only written by rows, for comparison
  2. setR0: the fine tone swept 24 times a second, then 96
  3. setR4: voice C as well, swept 96 times a second, then 384
  4. setR11: voice A on the envelope, with the low byte of its period
     swept 5 times a second, from 1,953 Hz down to 30
  5. setR7: the mixer turns the tone of voice A on and off 192 times
     a second
  6. setEnvelope: both bytes of the period from one timer, from 122 Hz
     down to one cycle in 8.39 seconds

The note under a sweep has a period of 256 to 511, for a coarse tone of 1.
The fine tone then changes the pitch by an octave. For a lower note, with a
higher coarse tone, the sweep would be much smaller.

experiments.md has the results for the six sections.
"""
import json

ROWS_A_SECTION = 800
SECTIONS = 6
ROWS = ROWS_A_SECTION * SECTIONS
RATE = 50


def period(hz):
    """The period of the chip for a frequency: 2,000,000 divided by sixteen
    times the frequency (terminology.md 1.4)."""
    return int(round(2000000.0 / (16.0 * hz)))


# A minor pentatonic over two octaves, for the melody on voice B.
NOTES = [220.0 * r for r in (1, 1.2, 1.335, 1.5, 1.78, 2, 2.4, 2.67, 3, 3.56)]
MELODY = [0, 2, 4, 3, 5, 4, 2, 1, 0, 2, 4, 6, 5, 4, 3, 2]

# The mixer: the tones of voices A and B, without noise and without voice C.
# The third section adds voice C, and the fifth turns voice A on and off.
MIXER = 0b111100
MIXER_C = 0b111000

DRONE = period(440.0)
VOICE_C = period(440.0)

r = {n: [-1] * ROWS for n in range(14)}
timer = {k: [-1] * ROWS for k in
         ("shape", "target", "source", "prescaler", "count", "timerReset", "placeReset")}


def at(row, **registers):
    for name, value in registers.items():
        r[int(name[1:])][row] = value


def start(row, target, source, prescaler, count):
    """A row that starts a source on Timer A (json.md 6.2)."""
    timer["shape"][row] = 0
    timer["target"][row] = target
    timer["source"][row] = source
    timer["prescaler"][row] = prescaler
    timer["count"][row] = count
    timer["timerReset"][row] = 1
    timer["placeReset"][row] = 1


def retune(row, prescaler, count):
    timer["shape"][row] = 1
    timer["prescaler"][row] = prescaler
    timer["count"][row] = count
    timer["timerReset"][row] = 1
    timer["placeReset"][row] = 0


def stop(row):
    timer["shape"][row] = 2


# The melody, with a note in every twelfth row of the whole tune.
for row in range(0, ROWS, 12):
    p = period(NOTES[MELODY[(row // 12) % len(MELODY)]])
    at(row, r2=p & 255, r3=p >> 8)

# 1. The mixer, the two volumes and the note of voice A, only written by rows.
at(0, r7=MIXER, r8=13, r9=11, r0=DRONE & 255, r1=DRONE >> 8, r12=0)

# 2. The sweep of the fine tone: a ramp of 32 rows at 768 ticks a second, so
#    the pitch goes through the octave 24 times a second. A retune halfway
#    makes it four times as fast.
sweep = [(i * 8) & 255 for i in range(32)]
start(ROWS_A_SECTION, 0, 1, 64, 50)
retune(ROWS_A_SECTION + 400, 16, 50)
stop(2 * ROWS_A_SECTION - 1)

# 3. The sweep of the fine tone of voice C, four times as fast as in the
#    section above, together with the note of voice A.
lead = [(i * 16) & 255 for i in range(16)]
at(2 * ROWS_A_SECTION, r0=DRONE & 255, r1=DRONE >> 8, r8=13,
   r7=MIXER_C, r10=12, r5=VOICE_C >> 8)
start(2 * ROWS_A_SECTION + 2, 4, 2, 16, 100)
retune(2 * ROWS_A_SECTION + 400, 16, 25)
stop(3 * ROWS_A_SECTION - 1)

# 4. The sweep of the envelope period. The tone of voice A is off, and its
#    volume follows the envelope. The low byte of the period is a ramp, and
#    the shape is written again every 50 rows. The frequency of the envelope
#    is 2,000,000 divided by 256 times the period, so a low byte from 4 to 255
#    goes from 1,953 Hz to 30.
at(3 * ROWS_A_SECTION, r7=0b111101, r8=16, r10=0, r12=0, r13=10)
start(3 * ROWS_A_SECTION + 2, 11, 3, 64, 120)
for row in range(3 * ROWS_A_SECTION + 50, 4 * ROWS_A_SECTION, 50):
    at(row, r13=10)
stop(4 * ROWS_A_SECTION - 1)

# 5. The mixer: two rows, with the tone of voice A on and off, at 384 ticks a
#    second. The rows of the structure have the six bits of the mixer, and the
#    writer adds the directions of the two ports (SPEC.md rule 2(f)).
gate = [MIXER, MIXER | 1]
at(4 * ROWS_A_SECTION, r7=MIXER, r8=13, r0=DRONE & 255, r1=DRONE >> 8, r11=0)
start(4 * ROWS_A_SECTION + 2, 7, 4, 64, 100)
stop(5 * ROWS_A_SECTION - 1)

# 6. The complete range of the envelope period, with both bytes from one
#    timer. This is a counted source of two columns on setEnvelope. Its 512
#    rows change the period from 64 to 65,535 at 64 ticks a second, which is
#    ten octaves in eight seconds, together with the tone of voice A. The
#    source plays once, so the last period, one cycle in 8.39 seconds, stays
#    for the other eight seconds. A source with a marker cannot have the
#    periods above 32,767 (SPEC.md 2.1.3, 2.1.4).
DESCENT_ROWS = 512
descent = []
for i in range(DESCENT_ROWS):
    p = int(round(64 * (65535.0 / 64) ** (i / float(DESCENT_ROWS - 1))))
    descent.append([p & 255, p >> 8])
at(5 * ROWS_A_SECTION, r7=MIXER, r8=16, r0=DRONE & 255, r1=DRONE >> 8, r13=10)
start(5 * ROWS_A_SECTION + 2, 20, 5, 200, 192)

print(json.dumps({"format": "ymxs", "version": 4, "tunes": [{
    "title": "A timer on a whole byte", "composer": "",
    "writer": "ym/whole-byte.py", "rate": RATE, "rows": ROWS, "repeat": 0,
    "sources": [
        {"name": "the fine byte swept", "repeat": 0, "values": sweep},
        {"name": "voice C's fine byte swept", "repeat": 0, "values": lead},
        {"name": "the envelope period swept", "repeat": 0,
         "values": [min(i * 4 + 4, 255) for i in range(64)]},
        {"name": "the mixer gating voice A", "repeat": 0, "values": gate},
        {"name": "the envelope period over its whole range", "repeat": None,
         "values": descent}],
    "registers": {"r%d" % n: r[n] for n in range(14)},
    "timerA": timer}]}))
