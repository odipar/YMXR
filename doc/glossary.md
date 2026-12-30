# YMXR glossary

These are the terms of YMXR, in alphabetical order. The last column is
the place that defines or explains each one.
[Terminology](terminology.md) explains the same subjects in reading
order, beginning with the chips. The terms for a tune come from YMXS,
and those for a table from DTX (requirements.md R0.6 to R0.8).

| term | what it is | defined in |
|---|---|---|
| advance | The routine of a buffered core that prepares frames in slots. Init returns its address in `a0`, and `d0.w` limits the number of frames. To go through the rows of a table is yielding (terminology.md 3.3). | BINARIES.md 2.12; buffered.md |
| bar column | A column with the estimated cost of the timer ticks, one value for each group of four rows. A program built with `-perf` draws it in yellow, after the red bar of the play call. | SPEC.md 1.13 |
| bound tune | A tune prepared for the player: its table as an image with the DTX reader, its sources with their index, and optional blocks. | BINARIES.md 1 |
| buffered core | An SNDH core that prepares frames ahead, made with `-buffered` (`-buf` in the name, `YMXR_BUFFERED=1`, flags bit 7). Each of the 32 cores without lean ticks has one. | BINARIES.md 2.1, 2.12; buffered.md |
| `C` | The number of columns of a table. DTX allows 1 to 256, a tune has at most 128 (R3.4), and a source has 1 to 3. | requirements.md R1.1, R3.4 |
| callback | A routine of the host that the player enters at each tick of a timer, after the end of interrupt. A core with bit 6 of the flags has room for the jump to it. | BINARIES.md 2.11 |
| chain | The tick handlers of a pitch source on one effect, one for each row. The player has two for each pair, or three if a deferred start of the source can come while it runs. It writes the periods of a new note into them. | BINARIES.md 1.6 |
| claim | The start of the use of a timer by a tune: stop it, install a vector, clear the pending bit, and set the enable and mask bits. | SPEC.md 2.3.3; terminology.md, 2. The timers |
| claim list | The list, from version 16 on, of the timers claimed at init and of the claims and restores at the end of later calls. | SPEC.md 3.6 |
| coarse bit | Bit 6 of the pitch column with the high bits of the note. If it is 1 the frame writes a period, or after another cut the next tick. If it is 0 only the low bytes of the periods change. | SPEC.md 1.14.3 |
| column | One value of `W` bytes in every row. | requirements.md R1.1 |
| conformance kit | Test files for a reader, in `doc/conformance/tunes`. `MANIFEST.txt` has the size and hash of each tune, its rows and its record. | README.md |
| constant column | A column whose value is the same in every row. DTX3 to DTX7 store it once, without a ring. | SPEC.md 3.3.3 |
| control column | Column 14 + 4i + 2 of effect i. Bits 7 to 3 are the set bit, the timer reset, the place reset, the zero count and the deferral. Bits 2 to 0 are the select. | SPEC.md 1.9 |
| copy from frame | Source 0, with which each tick writes the values that the rows set last for the registers of the target. | YMXS, SPEC.md 3.8; SPEC.md 3.1.7 |
| corpus | The 544 YM dumps of YMX 0.8.3 on which YMXR is measured. All can be read since 0.4.13. | experiments.md |
| count column | Column 14 + 4i + 3 of effect i. A 0 means unset, unless bit 4 of the control marks it as a value. | SPEC.md 1.9 |
| cut | A part of a source, from a first to a last row, both included. Cut 0 is the whole table, and 1 to 127 are in the cut index. | YMXS, SPEC.md 3.7.1; SPEC.md 1.11 |
| cut column | Column 30 + i of effect i, or 34 + i in a tune with mappings. Bit 7 is the set bit, and bits 6 to 0 are the cut, 0 to U. | SPEC.md 1.11 |
| cut index | The list of the cuts of a tune: a word U, and for each cut its first and last row as longs. From version 11 on, the long at 20 is its offset. | SPEC.md 3.5 |
| `D` | The largest depth of a table in DTX5 to DTX7. In DTX5 and DTX6 it is the word at +8, 1 to 255. In DTX7 it is a field of the MAAT header, 0 to 255. The tools write at most 6, or the D of `-dD` (DTX, SPEC.md 2.6 to 2.8). | tools.md |
| DAC | The part of the YM2149 that turns a level into a voltage, in nearly logarithmic steps: 16 for the volume registers and 32 for the envelope. | terminology.md, 1. The sound chip |
| deferred start | A start that waits until the running source has played the last row of its cut. The tick that plays that row makes the switch. | YMXS, SPEC.md 3.5; SPEC.md 4.8 |
| depth | The most MAAT calls that are open at the same time in one live column of DTX5 to DTX7, 0 to `D`. DTX5 and DTX6 have a byte with it for each live column. A call at the end of another uses the same place on the stack. Each open call needs 4 bytes there, or 8 in DTX7 (DTX, SPEC.md 2.6 to 2.8, abi.md 3). | dtx5.md |
| descriptor | Bytes 12 to 35 of a core, or to 39 with the lookup: its version, its flags, and the fields that a host or a tool reads. | BINARIES.md 2.2 |
| detune | The distance of each level of a pitch source from the note, in entries of the scale. A row selects one by its number. In a tune file it includes the level part. | YMXS, SPEC.md 3.10.3; SPEC.md 3.7.4 |
| digidrum | A sample that plays once on a volume register, at the rate of its recording. | terminology.md, 5. Effects |
| DTX | The format of the tables, with `R` rows of `C` values. What a value means is defined by the format that uses the table. | README.md |
| DTX reader | The 68000 code in an image that unpacks the rows of the table. | BINARIES.md 1 |
| effect | A source that plays on a target, at the rate of a timer. Its columns are the target, the source, the control and the count, and optionally a mapping, a cut, and a note with its detune. | YMXS, SPEC.md 1.7; SPEC.md 1.8, 1.9, 1.10, 1.11, 1.14 |
| effect rate | The ticks of an effect in each second: 2,457,600 / prescaler / count, where a count of 0 is 256. | SPEC.md 1.9 |
| effects byte | A byte of the tune file. Bits 0 to 3 are the effects that start, bit 4 deferral, bit 5 transformations, bit 6 cuts, and bit 7 copy from frame, each in the versions that have it. | SPEC.md 3.3 |
| entry | One value of a transformation, found by its key. It is one byte. The marker and the port bits are not replaced. An entry of a scale is a period (SPEC.md 3.7.2). | YMXS, SPEC.md 3.6.1; SPEC.md 3.4 |
| envelope generator | The part of the YM2149 that moves the volume through one of sixteen shapes. | terminology.md, 1. The sound chip |
| envelope period | R11 and R12, the 16-bit divider of the envelope. | terminology.md, 1. The sound chip |
| envelope shape | R13, four bits. Four shapes repeat, and the other twelve run once. | terminology.md, 1. The sound chip |
| explicit timer | A timer that is in the claim list. The player saves its settings at the claim, and restores them where the list has a restore, or at the stop. | SPEC.md 3.6.1; terminology.md, 2. The timers |
| fade | A sample that becomes softer through a series of transformations. On a voice target only the volume changes. | terminology.md, 5. Effects |
| fill | Claim list entries that a tool adds for implicit timers, with `-lazy` or `-restoreG` (a restore after a stop, if the timer is then idle for G frames or more). The option `-fill[N]` of `ymxr-prg` is something else, and sets the size of a ring. | tools.md 4.8 |
| frame | One call of the player. After the end of a tune that plays once, a call returns -1 and leaves the registers as they are. | terminology.md, 4. Frames and ticks |
| frame rate | The number of calls in each second, the same for the whole tune. | SPEC.md 3.3 |
| frame value | The value that a row set last for a register, which copy from frame writes at each tick. | YMXS, SPEC.md 3.8; SPEC.md 3.1.7 |
| `FRAME_MAX` | The size in bytes of the largest slot that a core can need. It is in the descriptor, at offset 36, or at 40 with lookup. | BINARIES.md 2.2, 2.12 |
| front | Code before an SNDH core that prepares the subtune at init: it sets the period of a shared reader, or copies a subtune into the room. Bit 8 of the descriptor flags marks it. | BINARIES.md 3.5 |
| G | The number of MFP cycles by which a play call can start too early or too late. A host writes it to word 22 of the ring header. The size of a slot depends on it. | BINARIES.md 2.12, 4.11; buffered.md |
| generator | One of the five parts of the YM2149 that make a signal: three for tones, one for noise and one for the envelope. | terminology.md, 1. The sound chip |
| highest effect | The effect of a tune whose timer has the highest priority. Its ticks leave the interrupt level as it is, unless it has a callback. The order of the effects is 0, 2, 3 and 1, for Timers A, B, C and D. | performance.md, A tick |
| host | The program that calls the player in each frame. It provides the workspace, and manages the timers that the tune does not use. | BINARIES.md 5 |
| host player | One player for tunes a host loads at any even address, written by `ymxr-sndh -host`. | BINARIES.md 7.1 |
| host tune | One tune for a host player, written by `ymxr-bind -host`. | BINARIES.md 7.2 |
| identity | Mapping 0, which leaves every value as it is, without a table. A transformation whose entries equal their keys is not the identity: its keys must still fit the table. | YMXS, SPEC.md 3.6.2; SPEC.md 1.10 |
| image | A DTX reader with its entry points and one or more tables. A tune file has the table without the reader. | BINARIES.md 1 |
| implicit timer | A timer that a tune uses and that is not in a claim list, as all are before version 16. The tune has it from init to the stop, and the host saves and restores its settings. | SPEC.md 3.6.1; terminology.md, 2. The timers |
| index entry | Four bytes for one source. Bits 30 to 0 are the offset of its DTX1 table, and bit 31 marks it as counted. An entry of 0 is copy from frame. | SPEC.md 3.1, 3.3 |
| keep | To save the vector, the control, the enable bit and the mask bit of an explicit timer before the claim. | SPEC.md 2.3.3; terminology.md, 2. The timers |
| kept cut | The last cut that a row set for an effect, at first the whole table (0). A deferred start saves a copy of it. | SPEC.md 1.11.3 |
| kept mapping | The last mapping that a row set for an effect, at first 0. A deferred start saves a copy of it. | SPEC.md 1.10.3 |
| kept value | The last target, select, count, mapping, cut, note or detune that a row set for an effect. A later row that leaves the column unset uses it. | requirements.md R4.6 |
| key | A value of a source, without the marker and the port bits, that selects an entry of a transformation. Keys are 0 to the last key. | YMXS, SPEC.md 3.6.1 |
| last key | The highest key of a transformation, E - 1 for E entries. The keys of a source must not be higher. | YMXS, SPEC.md 3.6.1 |
| lazy claim | A claim at the end of the call before the first use of a timer, which `-lazy` adds. Release 0.26.0 had 32 separate cores for it (history/lazy.md). | terminology.md, 2. The timers |
| lean ticks | The ticks of a core made with `-lean`. They leave the interrupt level as it is and do not write the end of interrupt, because init sets the MFP to the automatic one. | BINARIES.md 2.1 |
| level | In a row of a pitch source, the number for which a tick writes a period. It is 0 to 15, and in a tune file 0 to 7 for `pitchBuzzer`. In a volume register, bits 3 to 0. | YMXS, SPEC.md 3.10.1; SPEC.md 2.1.6 |
| level part | The part of a mapping that replaces the levels of a pitch source by others. A tune file has the result as a detune. | YMXS, SPEC.md 3.10.4; ymxs.md |
| linked player | A player with only the parts that the subtunes of a file need. | LINKER.md |
| live column | A column whose values change. A decoder writes it to a ring: ST4 in DTX3, MAAT in DTX4 to DTX7. | SPEC.md 3.3.3 |
| lookup | The part of a player for mappings, cuts, copy from frame and pitch targets, built with `YMXR_MAP=1`. | performance.md |
| loop | The rows from the repeat row to the last row. | YMXS, SPEC.md 4.5 |
| loop row | The row that follows the last row L of a cut in a source that repeats. It is `RR` if that is inside the cut, and otherwise the first row of the cut. A source that plays once ends at L. | SPEC.md 1.11.4 |
| mapping | The choice of a transformation for each register of a target, and for the levels and the shapes of a pitch source, at first the identity (0). In a mapping column only the last value of a target can have another one. | YMXS, SPEC.md 3.6.3; SPEC.md 1.10 |
| mapping column | Column 30 + i of effect i. Bit 7 is the set bit, and bits 6 to 0 are the identity (0) or a transformation, 1 to T. | SPEC.md 1.10 |
| marker | Bit 7 of the last row, which marks the end of a source. The player tests it after the write, and then goes to `RR` or stops. A counted source does not have one. | SPEC.md 3.2, 5 |
| metadata | The fields `R`, `C`, `RR` and `W` of a table. | terminology.md, 3. Tables, rows and procedures |
| MFP | The MC68901, a chip with four timers, A to D, and a clock of 2,457,600 Hz. | terminology.md, 2. The timers |
| mixing | Bits 5 to 0 of R7, which select the tone and the noise for each voice. | terminology.md, 1. The sound chip |
| multi file | A file with several tunes and their names. | BINARIES.md 0 |
| noise generator | The shift register of the YM2149 that makes the noise, at the rate of the noise period. All voices share it. | terminology.md, 1. The sound chip |
| noise period | R6, the five-bit divider of the noise. | terminology.md, 1. The sound chip |
| note | The entry of a scale from which a pitch source plays, 0 to 16,383. A row sets it together with the detune. | YMXS, SPEC.md 3.10.3; SPEC.md 1.14 |
| note change | To set the note and the detune of a pitch source that runs, without a start. The place and the timer go on. A change of its level part or its cut is one too. | SPEC.md 1.14.2, 4.3.3 |
| pair | An effect and a pitch source that rows start on it. | SPEC.md 3.7.3 |
| pass | All rows once, from row 0 to the last. | YMXS, SPEC.md 4.5 |
| pending start | A deferred start whose switch has not happened yet. | YMXS, SPEC.md 3.5; SPEC.md 4.8 |
| period | The number to which a generator counts before its next step. | terminology.md, 1. The sound chip |
| period multiple | The option `-periodQ`, with 1 (the default), 2 or 4. The period P of DTX3 to DTX6 is then the smallest valid one that is at least Q times the number of columns (DTX, SPEC.md 2.4 to 2.7). In DTX7 P is always 32 rows. | tools.md 4.10 |
| period `P` | The number of rows that one refill of a live column unpacks. | SPEC.md 3.3.3 |
| pitch block | The part of a tune file, from version 17 on, with the scales, the pairs and the detunes. | SPEC.md 3.7 |
| pitch column | One of twelve columns, from version 17 on, with the note, the detune and the coarse bit, three for each effect. | SPEC.md 1.14 |
| pitch source | A source for a pitch target, with a level in each row. It repeats from row 0, and has 2 to 64 rows. | YMXS, SPEC.md 3.10; SPEC.md 2.1.6 |
| pitch target | One of the targets 31 to 34, `pitchToneA` to `pitchBuzzer`. A tick writes the period of the level in its row. | YMXS, SPEC.md 3.10.1; SPEC.md 2.1.6 |
| place | The row that a source plays at the next tick. Bit 5 of the control resets it to the start of the cut, which is row 0 for the whole table (YMXS, SPEC.md 3.4.2, 3.4.3, 5.2). | YMXS, SPEC.md 3.4; SPEC.md 1.9 |
| player | The code that writes the rows of a tune to the YM2149 and the MFP in each frame, and the rows of a source at each tick. | requirements.md R4 |
| prescaler | The first divider of a timer. The selects 1 to 7 are 4, 10, 16, 50, 64, 100 and 200. | terminology.md, 2. The timers |
| procedure | The code that writes a row of a tune or of a source to the chips. | terminology.md, 3. Tables, rows and procedures |
| program stub | The code before the SNDH file in a TOS program. It calls the player from the VBL, Timer C or Timer D, which depends on its flags and the display. At a key press or the row limit it restores the machine and ends. | BINARIES.md 4 |
| `R` | The number of rows of a table, 1 or more. | requirements.md R1.1 |
| raster monitor | The option `-raster` (`YMXR_PERF`), which shows each tick on the screen in the colour of its timer. To measure a width, use an emulator with exact cycles. | performance.md |
| rate | The ticks of a timer in each second (terminology.md 2.2), or the frames of a tune in each second. | terminology.md, 2. The timers |
| reader | A program that reports the writes of a tune and does not make them. YMXS calls it a recorder (YMXS, SPEC.md 7.1). | requirements.md R2.4 |
| record | What a reader reports: a first line about the tune, and then a line for each frame. | SPEC.md 7 |
| recut | To change the cut of an effect that runs, without a start. If the place is outside the new cut it goes to its first row. A pending start does not change, and if the timer was stopped before the row, only the kept cut does. For a pitch source the row also sets the note. | SPEC.md 1.11.1, 1.11.2 |
| refill | One run of the decoder of a live column, which writes the values of the next rows to the ring. Each live column has one in every period. In the DTX7 table of a tune it is 32 bytes. | SPEC.md 3.3.3 |
| register | One byte of the YM2149. Fourteen are for sound and two are ports. | terminology.md, 1. The sound chip |
| release | To give up an implicit timer at the stop: stop it, and clear its enable, mask and pending bits. | terminology.md, 2. The timers |
| remap | To change the mapping of an effect that runs, without a start. A pending start does not change, and if the timer was stopped before the row, only the kept mapping does. | SPEC.md 1.10.2 |
| resident bank | A file with the source tables that several tunes of a host player share. `ymxr-sndh -bank` writes it, and the host loads it once. | BINARIES.md 7.7 |
| restore | To give an explicit timer back to the host: stop it, write the count that the host supplied, if any, and then the saved vector, enable, mask and control bits. | SPEC.md 2.3.3; terminology.md, 2. The timers |
| ring | The buffer of a decoder, one for each live column of DTX3 to DTX7, all of the same size. In DTX6 it is 256 bytes, and in DTX7 a multiple of 32 from 64 to 256. In the others the default is the size for which the table and the state block together are the smallest, within the reach of 16 bits (tools.md 4.2). With 30 columns the period there is 30 rows and the smallest ring 60 bytes, and in version 10 with 34 columns 34 and 68. In DTX7 a player for one tune can have two rings of 128 bytes or less in a page of 256 bytes (tools.md 4.9). Compare ring of slots. | tools.md |
| ring of slots | The prepared frames of a buffered core. A host passes a header of 24 bytes in `a4`, or the core uses two slots in the workspace. A program of `ymxr-prg` has the ring in its BSS. | BINARIES.md 2.12, 4.11; buffered.md |
| room | Bytes in an SNDH file or a host player that PC-relative reads can reach. Init copies a subtune there that is too far away, or the near part of a host tune. | BINARIES.md 3.5, 7.1 |
| row | One value for each column. | terminology.md, 3. Tables, rows and procedures |
| `RR` | The row from which a table repeats, or `R` if it plays once. | requirements.md R1.1 |
| running cut | The cut that the ticks use now. A deferred start replaces it by the saved cut at the switch. | SPEC.md 1.11.3 |
| sample | A recording as a series of volumes, one for each tick, at the rate of the recording. | terminology.md, 5. Effects |
| scale | A table of periods in equal steps of pitch. A tune can have one for the tones and one for the buzzer. | YMXS, SPEC.md 3.10.2; SPEC.md 3.7.2 |
| schema | The columns that a tune on the ST can have: 30 in the base, 4 more with mappings, 4 with cuts, 12 with pitch targets, 3 with sync lengths and 1 with the bar, so at most 54. | requirements.md R3 |
| select | Bits 2 to 0 of the control. The numbers 1 to 7 select a prescaler. | SPEC.md 1.9 |
| set bit | Bit 7 of a column. If it is 1 the row writes the value, and if it is 0 the value is ignored. A column that needs all eight bits has 0 for unset, and a bit in a related column marks a 0 that is a value. | requirements.md R3.6, R3.7 |
| shape part | The part of a mapping that replaces the shapes of a source on `pitchBuzzer` by others. A tune file has the source once for each list of shapes. | YMXS, SPEC.md 3.10.4; ymxs.md |
| short loop | A source of 3 to 16 rows, with one column and a marker, that repeats from row 0. A linked player can have a handler for each of its rows. | LINKER.md |
| SID voice | A square wave on a volume register, at a rate that follows the pitch of the note. | terminology.md, 5. Effects |
| signal | A series of values at some rate, such as a square wave, noise or a sample. | terminology.md, 1. The sound chip |
| slot | One prepared frame of a buffered core: a block of register values, and 68000 code for the other writes. Init calculates the size S from the effects of the tune and from G. | BINARIES.md 2.12; buffered.md |
| slot of a column | The place of a live column among the live columns of a DTX7 table. | SPEC.md 3.3.3 |
| SNDH core | The player with the three entries of an SNDH file, the same for the Java and the Go tools. Init saves the four timers, and exit restores the implicit ones. Explicit timers are saved and restored one by one. | BINARIES.md 2 |
| SNDH file | Three branches, the tags, a core, the bound tunes with their table, the images and the workspace. It can also have a clock, a front, pages, a room, shared sources and transformations. | BINARIES.md 3 |
| source | A DTX1 table with one to three columns, one for each register that it writes. A tune has up to 127. At the marker, or after the counted rows, it repeats from `RR` or stops. | YMXS, SPEC.md 3.2; SPEC.md 2.2, 3.1 |
| source column | Column 14 + 4i + 1 of effect i. Bit 7 is the set bit, and bits 6 to 0 are a source, 1 to 127, or 0 for a stop. | SPEC.md 1.8 |
| source index | The list of index entries, by source number. It begins at offset 16 in versions 7 to 9, 20 in version 10, 24 in 11 to 15, 28 in 16, and 32 in 17 and 18. | SPEC.md 3.1 |
| square wave | A source of two rows, a level and 0, that repeats from row 0. | terminology.md, 5. Effects |
| state block | The memory that a DTX reader needs, in the workspace after `YMXR_FIXED` bytes. The format block of the image has its size. | BINARIES.md 1 |
| stop | A source column with source 0. The player writes a select of 0 and clears the pending bit. | SPEC.md 1.8 |
| stride | The distance between two columns of a DTX1 table, R rounded up to an even number. In DTX7 also the distance from the ring of a slot of a column to that of the next: 256 bytes, or 128 for a reader with two rings in a page of 256 bytes. The format block of the image has the second one. | SPEC.md 3.1.3, 3.3.3; BINARIES.md 1 |
| subtune | A tune in an SNDH file, numbered from 1. | BINARIES.md |
| sync | Five writes that begin the wave of a tone again at a known point: fine 2, coarse 0 within one step, coarse 15 after 2n steps, and then the fine and coarse period. In a frame, bit 5 of a coarse tone column starts one, in versions 13 to 15, and from version 16 on if bit 15 of the word at 10 is set. Ticks sync with the targets `syncToneA` to `syncToneC`. | YMXS, SPEC.md 3.9; SPEC.md 1.12 |
| sync buzzer | A source of one row on `setR13`, which starts the envelope again at each tick. The rate of the timer is the pitch. | terminology.md, 5. Effects |
| sync length | The number n of level changes in a sync, 1 to 16, which need 2n steps at period 2. Version 15 has a column with n minus 1 for each voice, and so do versions 16 to 18 if bit 14 of the word at 10 is set. | YMXS, SPEC.md 3.9; SPEC.md 1.12.2 |
| table | `R` rows of `C` values of `W` bytes, with a repeat row `RR`. | terminology.md, 3. Tables, rows and procedures |
| target | The registers that an effect writes. `setR0` to `setR13` (0 to 13) are one register, `setToneA` to `setNoiseC` (14 to 24) are several, and `syncToneA` to `syncToneC` (25 to 27) also sync. `pitchToneA` to `pitchBuzzer` (31 to 34) write the period of a level, from version 17 on. The other numbers up to 127 are unassigned. | YMXS, SPEC.md 3.1; SPEC.md 2.1 |
| target column | Column 14 + 4i of effect i. Bit 7 is the set bit, and bits 6 to 0 are the target. | SPEC.md 1.8 |
| tick | One interrupt of a timer, which writes one row of a source. | terminology.md, 4. Frames and ticks |
| timer | A counter of the MFP that interrupts when it reaches zero. | terminology.md, 2. The timers |
| timer control register | The register with the select of a timer in three bits. The selects 1 to 7 divide by 4 to 200, and 0 stops. Timers C and D share one. | terminology.md, 2. The timers |
| timer count | The second divider of a timer, 1 to 255, or 0 for 256. | terminology.md, 2. The timers |
| timer data register | The register with the count of a timer. | terminology.md, 2. The timers |
| tone generator | One of three counters of the YM2149 that change level after each period. | terminology.md, 1. The sound chip |
| tone period | A voice's 12-bit divider: R0 and R1, R2 and R3, R4 and R5. | terminology.md, 1. The sound chip |
| tracker | A program to write music with. Its terms are translated to those of the schema (R3.2). | requirements.md R3.2 |
| transformation | A table of 1 to 256 bytes that replaces the values of a source. A tune file has those for registers by number, 1 to 127, without their names. | YMXS, SPEC.md 3.6.1; SPEC.md 3.4 |
| transformation index | The list of the transformations of a tune: a word T, and the offset of each as a long. In a tune with mappings, from version 10 on, the long at 16 is its offset. | SPEC.md 3.4.2 |
| tune | A rate and rows, with a title, a composer and a writer. A tune file has the rate, the table, and the title as its name. | YMXS, SPEC.md 1.3; SPEC.md 3 |
| tune file | A header, a name, a table in DTX3 to DTX7, and the sources in DTX1 with their index. It can also have transformations, cuts, claims and a pitch block. | SPEC.md 3.3 |
| ubiquitous language | The terms of this glossary, with one meaning in all documents, comments and names. | requirements.md R0.6 |
| unit | The number of bytes `k` that a decoder writes at a time: 1, 2 or 4, and 1 or 2 in DTX7. The default is 2, and 1 in DTX7. It is the same for the whole table, and `R` and `RR` must be divisible by it. | tools.md |
| unset row | A row that leaves all columns unset. The registers keep their values, and running timers go on. | terminology.md, 3. Tables, rows and procedures |
| version | The word at offset 4 of a file, the version of its layout. [Tune files](SPEC.md#tune-versions) have 7 to 18. Multi files and bound tunes have separate versions (BINARIES.md 0 and 1). | SPEC.md 3.3 |
| voice | One of the outputs A, B and C of the YM2149, each with a volume and mixing bits. | terminology.md, 1. The sound chip |
| volume | R8, R9 or R10. Bits 3 to 0 are the level. If bit 4 is 1 the level of the envelope is used in its place. | terminology.md, 1. The sound chip |
| `W` | The number of bytes in each value of a table, 1, 2 or 4. In tunes and sources it is 1. | requirements.md R1.1 |
| whole table | Cut 0, rows 0 to R - 1. Up to version 10 every start plays it. | YMXS, SPEC.md 3.7.1; SPEC.md 1.11.1 |
| workspace | The memory of the player, on a long: `YMXR_FIXED` bytes, the state block of the image, and for a tune with pitch targets the scales and the chains. For the sizes see [the layout](BINARIES.md#2-the-sndh-core), 2.2. | BINARIES.md 1 |
| writer | A converter or a tracker that writes tune files, by the rules of SPEC.md 6 and YMXS, SPEC.md 6. | SPEC.md 6 |
| yielding | To read a table one row at a time, from row 0. After row `R` - 1 it goes on from `RR` or ends. | terminology.md, 3. Tables, rows and procedures |
| YM2149 | The sound chip of the Atari ST, Yamaha's variant of the AY-3-8910, at 2 MHz. | terminology.md, 1. The sound chip |
| YMX | The guide to YMXS, YMXR, DTX, ST4 and MAAT. It was also the name of the format and player that YMXR replaced, after release 0.10.1. | README.md |
| YMXR | A binary encoding of YMXS in DTX tables, with a player for the Atari ST. | README.md |
| YMXS | The tune data structure, with the rules for playback at frames and ticks. | ymxs.md |
