# glossary

One row a term of this repository: the term, its definition, and the
document that defines it in full. A term has one definition and one
meaning in every document, comment and name (requirements.md R0.6 to
R0.8), and a change to a term here changes it there in the same change.

A term whose document is YMXS or DTX is defined in that repository: this
repository encodes YMXS's structure and reads DTX's table.

| term | what it is | defined in |
|---|---|---|
| advance | In a buffered core, the routine that runs the frame procedure ahead of play and writes each frame into a slot of the ring; init returns its address in `a0`, and a host calls it from its main loop with `d0.w` the most frames. A clock's advance of a table one row is the yielding of terminology.md 3.3. | BINARIES.md 2.12; buffered.md |
| bar column | The last column of a table whose tune file marks it, written under `-perf`: for each group of 4 rows, the most cycles the ticks of a frame of those rows need, which a program of `-perf` draws as a yellow bar. | SPEC.md 1.13 |
| bound tune | A tune file's tables bound with DTX's reader into the layout the player reads: a header, the source index, the DTX1 tables, the image, in version 10 the transformation block, and in version 11 the cut index and, where the tune maps a value, the transformation block. | BINARIES.md 1 |
| buffered core | An SNDH core assembled with `YMXR_BUFFERED=1`, bit 7 of its flags word, `-buf` in its name: play runs one slot of the ring the advance wrote. `-buffered` selects one; each of the thirty-two cores without the lean tick has a buffered twin. | BINARIES.md 2.1, 2.12; buffered.md |
| `C` | The column count of a table, 1 to 256 (DTX, SPEC.md 1); at most 128 in a tune's table (R3.4), 30 here, 34 in version 10 and 34 or 38 in version 11, and 1 to 3 in a source's, one a register of its target. | requirements.md R1.1, R3.4 |
| claim | The operation a player performs on a timer: it stops the timer, writes its vector, clears its pending bit, and sets its enable bit and its mask bit. A player claims each implicit timer of the effects used at init, and an explicit timer at the claims at init and at each claim of the claim list. | SPEC.md 2.3.3; terminology.md, 2. The timers |
| claim list | The part of a tune file of version 16 that sets the explicit timers: the claims at init, and entries, each a claim or a restore of the timer of an effect at the end of the call that reads the entry's row. | SPEC.md 3.6 |
| column | One field of a row, `W` bytes wide: one byte in a tune's table. | requirements.md R1.1 |
| conformance kit | The tune files under `doc/conformance/tunes`, each with its table unpacked beside it and, in `MANIFEST.txt`, the size and the digest of the tune file, of the unpacked table and of the record a reader produces; a reader is tested against it. | README.md |
| constant column | A column of a tune's table whose value is the same in every row, which a DTX3, DTX4 or DTX5 table has as its value, with neither ring nor decoder (DTX, SPEC.md 2.4 to 2.6). | SPEC.md 3.3.3 |
| control column | Column 14 + 4i + 2 of effect i: bit 7 the set bit, bit 6 the timer's reset, bit 5 the place's reset, bit 4 the count column's 0 as a value, bit 3 a deferred start, bits 2 to 0 the select. | SPEC.md 1.9 |
| corpus | The 544 YM files YMX 0.8.3 was tested against, all of which read from 0.4.13 on; the figures of experiments.md and performance.md are measured over it. | experiments.md |
| count column | Column 14 + 4i + 3 of effect i: the timer count, the byte written to the timer's data register; 0 where the row leaves it unset, and bit 4 of the control column marks 0 as a value. | SPEC.md 1.9 |
| cut | The rows of its source an effect reads, a first row and a last row. Cut 0 is the whole table of the source an effect runs, and cut 1 to 127 a cut of the tune's cut index, the same rows of each source an effect runs under it. | YMXS, SPEC.md 3.7.1; SPEC.md 1.11 |
| cut column | Column 30 + i for effect i in version 11 where the tune maps no value, and 34 + i where it maps one. Bit 7 marks a set value; bits 6 to 0 select the whole table (0) or cut 1 to U. Unset preserves the kept cut. | SPEC.md 1.11 |
| cut index | A word U followed by U cuts of 8 bytes, each a long first row and a long last row. The version 11 header's long at 20 points to it. | SPEC.md 3.5 |
| `D` | The word at +8 of a DTX5 payload: the deepest of the live columns' depths, or 1 where it is 0, 1 to 255 (DTX, SPEC.md 2.6). The tools here pack with at most 6. | tools.md |
| DAC | The YM2149's ladder of output levels, close to logarithmic: 16 for a volume register, 32 for the envelope. | terminology.md, 1. The sound chip |
| depth | The most frames open at once in a live column's MAAT stream under DTX5, 0 to `D`, a byte of the payload for each live column. A call that is the last token of a span goes on in the frame of the call around it. The state block has 4 bytes for each frame of a live column's depth, the column's stack of frames (DTX, SPEC.md 2.6, abi.md 3). | dtx5.md |
| digidrum | A sample run on a voice's volume register: a source of many rows that plays once, at the rate of the recording. | terminology.md, 5. Effects |
| DTX | The table format, a separate repository: `R` rows and `C` columns, every value `W` bytes, in one of three variants. The format built on it defines what each column means. | README.md |
| effect | A source connected to a target on one timer, at the rate of its prescaler and count (YMXS, SPEC.md 1.7). Four columns encode it: the target column, the source column, the control column and the count column; in version 10 a fifth, the mapping column; in version 11 a cut column, and the mapping column where the tune maps a value. | YMXS, SPEC.md 1.7; SPEC.md 1.8, 1.9, 1.10, 1.11 |
| effect rate | The ticks a second of an effect's timer: 2,457,600 divided by the prescaler and by the count, 0 counting 256. The control column and the count column encode it. | SPEC.md 1.9 |
| effects used | A byte of the tune file: bit i of bits 3 to 0 is 1 where a row starts effect i, bit 4 is 1 where a row defers a start, and bits 5, 6 and 7 mark the transformations, the cuts and copy from frame by version. A player claims the implicit timers of the effects bits 3 to 0 mark at init, before the first row is written. | SPEC.md 3.3 |
| entry | One lookup result, entry k for key k. Version 10 stores each entry as a byte; marker and port bits are preserved from the source. | YMXS, SPEC.md 3.6.1; SPEC.md 3.4 |
| envelope generator | The YM2149's counter walking one of sixteen shapes at the envelope period. | terminology.md, 1. The sound chip |
| envelope period | R11 and R12, the 16-bit divider of the envelope generator. | terminology.md, 1. The sound chip |
| envelope shape | R13, four bits. Four of the sixteen shapes repeat; the other twelve run once and stop. | terminology.md, 1. The sound chip |
| explicit timer | The timer of an effect in the claim list, among the claims at init or in an entry: the player keeps it before each claim and restores it at each restore of the list and at stop where the tune has it. | SPEC.md 3.6.1; terminology.md, 2. The timers |
| fade | Sample volume changed through successive transformation selections while the source continues. On a voice target, only the volume part changes. | terminology.md, 5. Effects |
| fill | The entries a tool writes into the claim list for the implicit timers of a tune, which makes them explicit: with `-lazy` a claim before the first row that runs the effect, and with `-restoreG` a restore at a Stop followed by G frames or more before the effect runs again. `-fill[N]` of `ymxr-prg` is a separate flag, the ring of slots of a program. | tools.md 4.8 |
| frame | One call of the player: one row of the tune's table read, and the columns it sets written to the two chips. After the end of a tune that plays once, a call leaves every register as it is and reports -1 (SPEC.md 4). | terminology.md, 4. Frames and ticks |
| frame rate | The frames a second at which the host calls the player, recorded once in the tune file. | SPEC.md 3.3 |
| `FRAME_MAX` | The bytes of the largest slot of the ring in a buffered core, the largest S of the core: the word at 36 of the descriptor, at 40 with the lookup in. | BINARIES.md 2.2, 2.12 |
| G | In a buffered core, the most the play call's start moves over the frames in the ring, in MFP cycles, the word at 22 of the ring's header: an event the model of the ticks puts within G of a frame's start gets a test at play. The tools write G of each subtune into a program. | BINARIES.md 2.12, 4.11; buffered.md |
| generator | One of the YM2149's five: three tone, one noise, one envelope. | terminology.md, 1. The sound chip |
| host | The program that calls the player once a frame, provides the workspace, and runs every timer outside the tune's. | BINARIES.md 5 |
| identity | A mapping part that writes its source value unchanged, without a lookup. Mapping number 0 uses identity for every value; an identity-valued transformation remains a separate bounded lookup. | YMXS, SPEC.md 3.6.2; SPEC.md 1.10 |
| image | DTX's reader packaged with a table: its code and the table, entered through calls at its first bytes. A bound tune has one; a tune file has the table alone. | BINARIES.md 1 |
| implicit timer | The timer of an effect of the effects used outside the claim list, and every timer of a tune file below version 16: the player claims it at init and releases it at stop, and the host keeps and restores it. | SPEC.md 3.6.1; terminology.md, 2. The timers |
| index entry | 4 bytes of the tune file for a source: bits 30 to 0 the offset of its DTX1 table, and bit 31 the mark of a counted source. | SPEC.md 3.1, 3.3 |
| keep | The operation a player performs on an explicit timer before each claim: it reads the timer's vector, control register, enable register and mask register, and keeps the four values for the restore. | SPEC.md 2.3.3; terminology.md, 2. The timers |
| kept cut | The cut selected by the last start or recut that set the cut column, initially 0, the whole table. An unset cut column reuses it, and a deferred start captures it. | SPEC.md 1.11.3 |
| kept mapping | The mapping selected by the last start or remap, initially 0. An unset mapping column reuses it. Deferred starts capture it; later remaps can change the kept value independently of that snapshot. | SPEC.md 1.10.3 |
| kept value | The target, the select and the count of an effect, in versions 10 and 11 its mapping and in version 11 its cut, as the player keeps them from the last row that set each, a start or a remap for the mapping and a start or a recut for the cut: a row that leaves the column unset leaves the kept value, and bit 6 of the control column writes the kept count (SPEC.md 1.8, 1.9, 1.10). | requirements.md R4.6 |
| key | A source value used to select a transformation entry, from 0 to its last key. YMXR permits keys only in the target's last-value column; marker and port bits are excluded. | YMXS, SPEC.md 3.6.1 |
| last key | E - 1 for a transformation with E entries. Every source key must be within this range. | YMXS, SPEC.md 3.6.1 |
| lazy claim | A claim the fill `-lazy` writes into the claim list for an implicit timer: at the end of a call before the first row that runs the effect. Release 0.26.0 had thirty-two cores that made the lazy claim of every timer in the player, after keeping the timer (lazy.md). | terminology.md, 2. The timers |
| live column | A column of a tune's table whose values change, which a DTX3 table packs with ST4, a DTX4 or DTX5 table with MAAT, and a reader unpacks through a ring (DTX, SPEC.md 2.4 to 2.6). | SPEC.md 3.3.3 |
| loop | The frames from the one that reads the repeat row to the one that reads the last row. | YMXS, SPEC.md 4.5 |
| loop row | The row a tick places the next at after the last row L of the running cut: the repeat row where the cut includes it, and the cut's first row where it excludes it; a source that plays once ends at L. | SPEC.md 1.11.4 |
| mapping | A part for each register, 0 for the identity or the number of a transformation; a timer keeps a part for each register, the identity until a start or a change sets another. YMXR permits a transformation on the last register of the target alone. | YMXS, SPEC.md 3.6.3; SPEC.md 1.10 |
| mapping column | Column 30 + i for effect i in version 10, and in version 11 where the tune maps a value. Bit 7 marks a set value; bits 6 to 0 select identity (0) or transformation 1 to T. Unset preserves the kept mapping. | SPEC.md 1.10 |
| marker | Bit 7 of the column SPEC.md 2.1 names for a source's target, set in the last row alone: a tick tests it after the write; where the source repeats, the next tick reads row `RR`, and otherwise the timer stops. A counted source ends on its row count instead. | SPEC.md 3.2, 5 |
| metadata | `R`, `C`, `RR` and `W`: the four values that describe a table. | terminology.md, 3. Tables, rows and procedures |
| MFP | The MC68901: four timers, A to D, on a clock of 2,457,600 a second. | terminology.md, 2. The timers |
| mixing | R7, bits 5 to 0: which generators reach each voice. | terminology.md, 1. The sound chip |
| multi file | Several tune files in one file, each under a name. | BINARIES.md 0 |
| noise generator | The YM2149's shift register, one for the three voices, clocked at the noise period. | terminology.md, 1. The sound chip |
| noise period | R6, five bits: the divider of the noise generator. | terminology.md, 1. The sound chip |
| pass | The frames from the one that reads row 0 to the one that reads the last row. | YMXS, SPEC.md 4.5 |
| period | The length of one cycle of a generator, in steps of its clock. | terminology.md, 1. The sound chip |
| period multiple | `Q`, 1, 2 or 4, of a DTX3, DTX4 or DTX5 payload: the period P, the rows between one column's refills, is the least of Q times the column count or more that meets DTX's rules (DTX, SPEC.md 2.4 to 2.6). `-periodQ` sets it, 1 by default; an image shares one period. | tools.md 4.10 |
| place | The row number of a source that the next tick of a timer reads (YMXS, SPEC.md 3.4.2). A tick moves it (YMXS, SPEC.md 5.2), and bit 5 of the control column sets it to the first row of the cut, 0 under the whole table (YMXS, SPEC.md 3.4.3). | YMXS, SPEC.md 3.4; SPEC.md 1.9 |
| player | The program that reads the tune's table one row a frame, writes the columns that row sets to the YM2149 and the MFP, and at each tick of a timer writes one row of its source. | requirements.md R4 |
| prescaler | The first divisor of a timer: 4, 10, 16, 50, 64, 100 or 200, its select in the timer control register 1 to 7. | terminology.md, 2. The timers |
| procedure | What a clock calls with a row: it writes the row to the chips. The frame's procedure writes the columns a row of the tune's table sets, a target a row of a source. | terminology.md, 3. Tables, rows and procedures |
| program stub | A block prepended to an SNDH file, making a TOS program: it keeps the vectors and the timer registers it uses, plays the file from the VBL or Timer C, as its flags word and the display select, and restores them when a key or the row count ends the program. | BINARIES.md 4 |
| `R` | The row count of a table, 1 upward. | requirements.md R1.1 |
| raster monitor | A build of the player, `YMXR_PERF`, off by default, whose tick handlers each combine a colour with the background; a program of `-perf` paints each play call red and the cycles of the ticks of its frame yellow, from the bar column, and the cycles are measured off the screen of a cycle-exact machine. | performance.md |
| rate | The ticks a second of a timer (terminology.md 2.2); the frames a second of a tune is its frame rate. | terminology.md, 2. The timers |
| reader | The program that reads a tune file and reports the record of SPEC.md 7, every register write and every timer operation recorded in place of the chips; YMXS, SPEC.md 7.1 names this role a recorder. The conformance kit is written against one. | requirements.md R2.4 |
| record | The lines a reader produces of a tune file: the fixed values on the first line, then each frame's entry. | SPEC.md 7 |
| recut | A cut-column write with the source column unset. It changes current ticks and the kept cut, preserving source, target, mapping and rate, and moves a place outside the new cut to its first row. A pending start retains its captured cut; a stopped timer remains stopped. | SPEC.md 1.11.2 |
| register | One byte of the YM2149's settings. Sixteen: fourteen are the sound, two are I/O ports. | terminology.md, 1. The sound chip |
| release | The operation a player performs on an implicit timer at stop: it stops the timer, clears its enable bit and its mask bit, and clears its pending bit. | terminology.md, 2. The timers |
| remap | A mapping-column write with the source column unset. It changes current ticks and the kept mapping, preserving source, target, place and rate. A pending start retains its captured mapping; a stopped timer remains stopped. | SPEC.md 1.10.2 |
| restore | The operation a player performs on an explicit timer at each restore of the claim list, and at stop where the tune has the timer: it stops the timer, writes the host's count where the host wrote one, and writes the vector, the enable bit, the mask bit and the control bits it kept at the claim. | SPEC.md 2.3.3; terminology.md, 2. The timers |
| ring | The bytes a live column of a DTX3, DTX4 or DTX5 table unpacks through, one size for the payload (DTX, SPEC.md 2.4 to 2.6): a multiple of 30, a row's bytes, at least 60, and in version 10 a multiple of 34, at least 68; at most the largest a 16-bit displacement reaches at the table's live columns, which the tools of this repository choose by default. A buffered core's ring is the ring of slots. | tools.md |
| ring of slots | In a buffered core, a header of 24 bytes and the slots the advance writes frames into and play runs, which the host provides with `a4` at init; without one, init uses a ring of two slots in the workspace. A program of `ymxr-prg` on a buffered core has one in its BSS. BINARIES.md 2.12 calls it the ring. | BINARIES.md 2.12, 4.11; buffered.md |
| row | One step of a table: `C` values, one a column. | terminology.md, 3. Tables, rows and procedures |
| `RR` | The row a table repeats to after its last row; `R` where the table plays once. | requirements.md R1.1 |
| running cut | The cut the ticks of a timer read under: the kept cut a start installs, or a recut sets on a running timer, and a deferred start's captured cut from the tick that performs it. | SPEC.md 1.11.3 |
| sample | A recording, one value a tick, played as a source through a voice's volume register at the rate of the recording. | terminology.md, 5. Effects |
| schema | The meaning of each of the 30 columns, and of the 34 of version 10: an abstraction over the effects of an ST tune rather than one tracker's arrangement of them. | requirements.md R3 |
| select | Bits 2 to 0 of the control column, 1 to 7: the prescaler select the player writes to the timer control register. | SPEC.md 1.9 |
| set bit | Bit 7 of a column: at 1 the row sets the column's value, at 0 the value's bits are arbitrary and left unread. A column whose value fills its byte reserves 0 instead, and a bit of the column beside it marks 0 as a value. | requirements.md R3.6, R3.7 |
| SID voice | A square wave run on a voice's volume register, at a rate in ratio to the note the voice plays. | terminology.md, 5. Effects |
| signal | A series of values at a rate: a square wave, noise, a sample. | terminology.md, 1. The sound chip |
| slot | In a buffered core, S bytes of the ring, S the bytes of the subtune's largest frame, which init computes from its effects and G: a frame's register block and the 68000 code of its other writes, which the advance writes and play runs. | BINARIES.md 2.12; buffered.md |
| SNDH core | The player under SNDH's three entries: init keeps the vectors, the control bits and the interrupt bits of the four timers, and exit restores those of the implicit timers the player claimed; the player keeps and restores each explicit timer. Assembled once and kept in the Java tree and the Go tree; a tool combines it with bound tunes into an SNDH file. | BINARIES.md 2 |
| SNDH file | Three branch entries, SNDH's tags, then the SNDH core, a table of subtunes, the images, the bound tunes and the workspace of a set. | BINARIES.md 3 |
| source | A table a timer advances one row a tick, its target writing each row (YMXS, SPEC.md 3.2). Here a DTX1 table of one to three columns of one byte, a column a register of its target, repeating at `RR` and ending on its marker or its row count; the source column of an effect selects one by number, 1 to 127. | YMXS, SPEC.md 3.2; SPEC.md 2.2, 3.1 |
| source column | Column 14 + 4i + 1 of effect i: bit 7 the set bit, bits 6 to 0 the source number, 1 to 127, or 0, the stop. | SPEC.md 1.8 |
| source index | One index entry a source, in source-number order, from byte 16 of the tune file, and from byte 20 in version 10. | SPEC.md 3.1 |
| square wave | A source of two rows, a level and 0, repeating to row 0. | terminology.md, 5. Effects |
| state block | The bytes DTX's reader keeps for a table while it reads it, sized by the image's format block; the host allocates them at the end of the workspace. | BINARIES.md 1 |
| stop | A source column set to 0: the player writes select 0 to the timer's control register and clears its pending bit. | SPEC.md 1.8 |
| sync | Of a voice: 2 written to the fine register of its period and 0 to the coarse one less than a step of the tone generator later, a period of 2; 15 written to the coarse one 2n steps after the first write, n the voice's sync length, 1 to 16; then the fine value of the period and its coarse value. A row syncs the voices bit 5 of their coarse columns marks, in versions 13 to 15, and a tick of `syncToneA` to `syncToneC` syncs its voice. | YMXS, SPEC.md 3.9; SPEC.md 1.12 |
| sync buzzer | A source of one row run on `setR13`: each tick restarts the envelope, so the rate of the timer is the pitch. | terminology.md, 5. Effects |
| sync length | Of a voice in a row: n, 1 to 16, where a sync sets the voice's period to 2 for 2n steps of the tone generator, which turn the square over n times; in version 15 a column a voice, the length less 1. | YMXS, SPEC.md 3.9; SPEC.md 1.12.2 |
| table | `R` rows of `C` columns, every value `W` bytes, repeating at `RR`. A tune's table and a source's are one kind: the player reads one a row a frame and the other a row a tick. | terminology.md, 3. Tables, rows and procedures |
| target | The procedure a tick calls with a source's row (YMXS, SPEC.md 3.1). `setR0` to `setR13`, 0 to 13, write the row to that register, and `setToneA` to `setNoiseC`, 14 to 24, write two or three, and `syncToneA` to `syncToneC`, 25 to 27, sync a voice and write its period (SPEC.md 2.1, 5.1); an effect's target column numbers one, and 28 to 127 are unassigned. | YMXS, SPEC.md 3.1; SPEC.md 2.1 |
| target column | Column 14 + 4i of effect i: bit 7 the set bit, bits 6 to 0 the target number, 0 to 127. | SPEC.md 1.8 |
| tick | One interrupt of a timer: one row of its source read and written by its target. | terminology.md, 4. Frames and ticks |
| timer | One of the MFP's four. It counts the divided clock down from its count and raises an interrupt at zero. | terminology.md, 2. The timers |
| timer control register | The MFP register with a timer's prescaler select in three bits: 1 to 7 for 4 to 200, 0 for stopped. Timers C and D share one. | terminology.md, 2. The timers |
| timer count | The second divisor of a timer: 1 to 255, and 0, which counts 256. | terminology.md, 2. The timers |
| timer data register | The MFP register with a timer's count. | terminology.md, 2. The timers |
| tone generator | One of the YM2149's three counters that flip their output at the end of each period, producing a square wave. | terminology.md, 1. The sound chip |
| tone period | A voice's 12-bit divider: R0 and R1, R2 and R3, R4 and R5. | terminology.md, 1. The sound chip |
| tracker | A program that produces tunes; its terms map onto the schema (R3.2). | requirements.md R3.2 |
| transformation | An optional lookup table of 1 to 256 byte entries: source key k selects entry k. Version 10 numbers those a part selects from 1 to 127 in the order of the tune's list; names are absent from the binary. | YMXS, SPEC.md 3.6.1; SPEC.md 3.4 |
| transformation index | A word T followed by T long offsets relative to the index. The header's long at 16 points to it in version 10, and in version 11 where the tune maps a value. | SPEC.md 3.4.2 |
| tune | A rate and a table of rows, with a title, a composer and a writer for display (YMXS, SPEC.md 1.3); a tune file encodes the rate, the table and the title, as its name (SPEC.md 3.3). | YMXS, SPEC.md 1.3; SPEC.md 3 |
| tune file | The values fixed for a tune, its name, its DTX3, DTX4 or DTX5 table, one DTX1 table a source, in version 10 its transformations, and in version 11 its cuts and, where it maps a value, its transformations, in one file (SPEC.md 3.3, 3.4, 3.5). A bound tune adds DTX's reader to it. | SPEC.md 3.3 |
| ubiquitous language | The terms of this glossary, used with one meaning in every document, comment and name. | requirements.md R0.6 |
| unit | `k`, the bytes ST4 or MAAT packs at once, 1, 2 or 4, one for every live column of a DTX3, DTX4 or DTX5 table (DTX, SPEC.md 2.4 to 2.6): 2 by default. `R` and `RR` divide by it (SPEC.md 6, rule 6). | tools.md |
| unset row | A row of the tune's table that leaves every column unset: a frame that reads it leaves every register as it is and every timer running (SPEC.md 6, rule 6). | terminology.md, 3. Tables, rows and procedures |
| version | The word at offset 4 of a tune file, a multi file and a bound tune: $0009, a tune whose table is DTX3 and whose control columns may defer a start, $000A, a tune that maps a value, and $000B, a tune that cuts a source (SPEC.md 3.3.5; BINARIES.md 1.2). A reader reads those three, $0008 and $0007, and reports $0003 to $0006, whose table is DTX2. | SPEC.md 3.3 |
| voice | One of the YM2149's three outputs, A, B and C, each with a volume and a mixing setting. | terminology.md, 1. The sound chip |
| volume | R8, R9 or R10: bits 3 to 0 the level of a voice, and bit 4 set selects the level of the envelope instead. | terminology.md, 1. The sound chip |
| `W` | The bytes of every value of a table: 1, 2 or 4; one in a tune's table and in a source's. | requirements.md R1.1 |
| whole table | The cut of rows 0 to R - 1 of a source of R rows, cut 0, which every start of a tune file of version 10 or before runs under. | YMXS, SPEC.md 3.7.1; SPEC.md 1.11.1 |
| workspace | The bytes the host allocates for the player: `YMXR_FIXED`, the 2,120 bytes of the player's fields, then the state block of the bound tune's image, on a long. | BINARIES.md 1 |
| writer | The program that produces a tune file, a converter or a tracker; it satisfies the rules of SPEC.md 6 and of YMXS, SPEC.md 6. | SPEC.md 6 |
| yielding | Reading the rows of a table one at a time, in order: row 0 first, and after row `R` - 1 row `RR`, or the end where the table plays once. | terminology.md, 3. Tables, rows and procedures |
| YM2149 | The sound chip, Yamaha's AY-3-8910, clocked at 2 MHz on an Atari ST. | terminology.md, 1. The sound chip |
| YMX | The family this repository belongs to: a design document defining how YMXS, YMXR, DTX and ST4 fit together. It was a format and a player until 0.10.1, which YMXR replaces. | README.md |
| YMXR | This format: one use of DTX, its columns the settings of the YM2149 and the MFP, and one encoding of YMXS. | README.md |
| YMXS | The tune data structure, a separate repository: rows of registers and effects, the sources those effects run, and one rate a tune. Its SPEC.md defines the structure; SPEC.md here defines one encoding of it. | ymxs.md |
