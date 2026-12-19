# YMXR glossary

The last column identifies the rule. [Terminology](terminology.md) groups
them by chip and operation. YMXS defines tunes and DTX defines storage
(requirements.md R0.6 to R0.8).

| term | what it is | defined in |
|---|---|---|
| advance | Prepares buffered frames. Init returns its address in `a0`, `d0.w` sets the frame limit. For tables see terminology.md 3.3. | BINARIES.md 2.12; buffered.md |
| bound tune | Tune data with a DTX reader, source index, tables, image and optional blocks. | BINARIES.md 1 |
| buffered core | SNDH build with `YMXR_BUFFERED=1` (flag bit 7, `-buf`, `-buffered`). Advance fills slots for play. Each of 32 non-lean cores has a buffered twin. | BINARIES.md 2.1, 2.12; buffered.md |
| `C` | Columns per table, 1 to 256 in DTX. A tune permits at most 128 (R3.4). A source has 1 to 3, one per target register. | requirements.md R1.1, R3.4 |
| claim | Reserve a timer. Stop it, install the vector, clear pending and set enable and mask. Claim implicit timers at init and explicit timers as listed. | SPEC.md 2.3.3; terminology.md, 2. The timers |
| claim list | Version 16 schedule of explicit timer claims at init and claims or restores at call end. | SPEC.md 3.6 |
| column | One field of a row, `W` bytes wide: one byte in a tune's table. | requirements.md R1.1 |
| conformance kit | Reader fixtures in `doc/conformance/tunes`. `MANIFEST.txt` lists sizes and digests for files, unpacked tables and expected records. | README.md |
| constant column | Column with the same value in every row. DTX3, DTX4 and DTX5 store it once without a ring. | SPEC.md 3.3.3 |
| control column | Effect i, column 14 + 4i + 2. Bits 7 to 3 mark set, timer reset, place reset, zero count and deferred start. Bits 2 to 0 select the prescaler. | SPEC.md 1.9 |
| corpus | 544 YM files from YMX 0.8.3 tests, all readable since 0.4.13. Used in experiments.md and performance.md. | experiments.md |
| count column | Effect i, column 14 + 4i + 3. Timer data byte. Zero means unset unless control bit 4 is set. | SPEC.md 1.9 |
| cut | Inclusive source bounds. Cut 0 selects the whole table. Cuts 1 to 127 use indexed bounds across sources. | YMXS, SPEC.md 3.7.1; SPEC.md 1.11 |
| cut column | When present, column 30 + i without mappings or 34 + i with them. Bit 7 marks a set value. Bits 6 to 0 select the whole table (0) or cut 1 to U. Unset preserves the kept cut. | SPEC.md 1.11 |
| cut index | Word U and U pairs of longs (first and last row). Version 11 points here from offset 20. | SPEC.md 3.5 |
| `D` | Maximum DTX5 depth, at least 1. Payload word +8 allows 1 to 255. Tools limit depth to 6 (DTX, SPEC.md 2.6). | tools.md |
| DAC | The YM2149's ladder of output levels, close to logarithmic: 16 for a volume register, 32 for the envelope. | terminology.md, 1. The sound chip |
| depth | Maximum concurrent MAAT frames per DTX5 live column. One payload byte records 0 to `D`. Final calls reuse a frame. Stack costs 4 bytes per frame (DTX, SPEC.md 2.6, abi.md 3). | dtx5.md |
| digidrum | One-shot sample on a voice's volume register at the recorded rate. | terminology.md, 5. Effects |
| DTX | Table format with `R` rows, `C` columns and `W`-byte values. The enclosing format defines the columns. | README.md |
| effect | A source connected to a target on one timer. The four base columns encode target, source, control and count. Optional columns select the mapping and cut. | YMXS, SPEC.md 1.7; SPEC.md 1.8, 1.9, 1.10, 1.11 |
| effect rate | Ticks per second = 2,457,600 / prescaler / count. Count 0 means 256. See control and count columns. | SPEC.md 1.9 |
| effects used | Bits 0 to 3 mark effects started by the tune, 4 deferred starts, 5 transformations, 6 cuts and 7 copy from frame, subject to version. Claim implicit timers at init. | SPEC.md 3.3 |
| entry | One lookup result, entry k for key k. Version 10 stores each entry as a byte; marker and port bits are preserved from the source. | YMXS, SPEC.md 3.6.1; SPEC.md 3.4 |
| envelope generator | The YM2149's counter walking one of sixteen shapes at the envelope period. | terminology.md, 1. The sound chip |
| envelope period | R11 and R12, the 16-bit divider of the envelope generator. | terminology.md, 1. The sound chip |
| envelope shape | R13, four bits. Four of the sixteen shapes repeat; the other twelve run once and stop. | terminology.md, 1. The sound chip |
| explicit timer | Listed timer. Save settings before each claim and restore them as listed or at stop if still claimed. | SPEC.md 3.6.1; terminology.md, 2. The timers |
| fade | Sample volume changed through successive transformation selections while the source continues. On a voice target, only the volume part changes. | terminology.md, 5. Effects |
| fill | Add implicit timers to the claim list. `-lazy` claims before first use. `-restoreG` restores at a Stop before G or more idle frames. Separately, `ymxr-prg -fill[N]` sizes the ring. | tools.md 4.8 |
| frame | One player call at the tune rate. After a tune that plays once ends, a call preserves all registers and reports -1. | terminology.md, 4. Frames and ticks |
| frame rate | Host calls per second, fixed for a tune. | SPEC.md 3.3 |
| `FRAME_MAX` | Largest slot size S in bytes. Descriptor word at 36, or 40 with lookup. | BINARIES.md 2.2, 2.12 |
| G | Maximum play start variation across buffered frames, in MFP cycles. Header word at 22. Play tests events within G of frame start. Programs store G per subtune. | BINARIES.md 2.12, 4.11; buffered.md |
| generator | One of the YM2149's five: three tone, one noise, one envelope. | terminology.md, 1. The sound chip |
| host | Calls the player once per frame, supplies workspace and controls timers outside the tune. | BINARIES.md 5 |
| identity | A mapping part that writes its source value unchanged, without a lookup. Mapping number 0 uses identity for every value; an identity-valued transformation remains a separate bounded lookup. | YMXS, SPEC.md 3.6.2; SPEC.md 1.10 |
| image | DTX reader with a table and entry points at the start. Bound tunes include the reader. Tune files store the table alone. | BINARIES.md 1 |
| implicit timer | Used timer absent from the list, including all before version 16. The player claims at init and releases at stop. The host saves and restores settings. | SPEC.md 3.6.1; terminology.md, 2. The timers |
| index entry | 4 bytes of the tune file for a source: bits 30 to 0 the offset of its DTX1 table, and bit 31 the mark of a counted source. | SPEC.md 3.1, 3.3 |
| keep | Save an explicit timer's vector, control, enable and mask registers before claiming it. | SPEC.md 2.3.3; terminology.md, 2. The timers |
| kept cut | The cut selected by the last start or recut that set the cut column, initially 0, the whole table. An unset cut column reuses it, and a deferred start captures it. | SPEC.md 1.11.3 |
| kept mapping | The mapping selected by the last start or remap, initially 0. An unset mapping column reuses it. Deferred starts capture it; later remaps can change the kept value independently of that snapshot. | SPEC.md 1.10.3 |
| kept value | The last target, select, count, mapping or cut set for an effect. An unset column preserves it. Control bit 6 writes the kept count. | requirements.md R4.6 |
| key | A source value used to select a transformation entry, from 0 to its last key. YMXR permits keys only in the target's last-value column; marker and port bits are excluded. | YMXS, SPEC.md 3.6.1 |
| last key | E - 1 for a transformation with E entries. Every source key must be within this range. | YMXS, SPEC.md 3.6.1 |
| lazy claim | `-lazy` schedules the claim at the end of the call before first use. In 0.26.0, 32 separate cores saved and claimed timers (lazy.md). | terminology.md, 2. The timers |
| live column | A column whose values change. DTX3 uses ST4. DTX4 and DTX5 use MAAT. The reader unpacks through a ring. | SPEC.md 3.3.3 |
| loop | Frames from the repeat row through the last row. | YMXS, SPEC.md 4.5 |
| loop row | After cut end L, repeat at `RR` if inside the cut, otherwise at its first row. A source that plays once stops at L. | SPEC.md 1.11.4 |
| mapping | Per-register selection retained from the last start or change. Initially identity (0). Only the last target register can use a transformation in YMXR. | YMXS, SPEC.md 3.6.3; SPEC.md 1.10 |
| mapping column | Column 30 + i when present. Bit 7 marks a set value. Bits 6 to 0 select identity (0) or transformation 1 to T. Unset preserves the kept mapping. | SPEC.md 1.10 |
| marker | Bit 7 in the designated column on the last row only. Test after the write, then repeat at `RR` or stop. Counted sources use row counts. | SPEC.md 3.2, 5 |
| metadata | `R`, `C`, `RR` and `W`: the four values that describe a table. | terminology.md, 3. Tables, rows and procedures |
| MFP | The MC68901: four timers, A to D, on a clock of 2,457,600 a second. | terminology.md, 2. The timers |
| mixing | R7, bits 5 to 0: which generators reach each voice. | terminology.md, 1. The sound chip |
| multi file | Several tune files in one file, each under a name. | BINARIES.md 0 |
| noise generator | The YM2149's shift register, one for the three voices, clocked at the noise period. | terminology.md, 1. The sound chip |
| noise period | R6, five bits: the divider of the noise generator. | terminology.md, 1. The sound chip |
| pass | Frames from row 0 through the last row. | YMXS, SPEC.md 4.5 |
| period | The length of one cycle of a generator, in steps of its clock. | terminology.md, 1. The sound chip |
| period multiple | `-periodQ` sets Q to 1 (default), 2 or 4. Each DTX3 to DTX5 image uses the smallest legal refill period P of at least Q times the column count (DTX, SPEC.md 2.4 to 2.6). | tools.md 4.10 |
| place | Source row for the next tick. Ticks advance it. Control bit 5 resets it to the cut start (0 for the whole table). See YMXS, SPEC.md 3.4.2, 3.4.3 and 5.2. | YMXS, SPEC.md 3.4; SPEC.md 1.9 |
| player | Writes set tune columns to YM2149 and MFP each frame and one source row per timer tick. | requirements.md R4 |
| prescaler | The first divisor of a timer: 4, 10, 16, 50, 64, 100 or 200, its select in the timer control register 1 to 7. | terminology.md, 2. The timers |
| procedure | Writes a row to the chips. A frame procedure uses set tune columns. A target uses a source row. | terminology.md, 3. Tables, rows and procedures |
| program stub | TOS prefix to SNDH. Flags and display select VBL or Timer C. On keypress or row limit, restore saved vectors and timer registers. | BINARIES.md 4 |
| `R` | The row count of a table, 1 upward. | requirements.md R1.1 |
| raster monitor | Optional `YMXR_PERF` build. Red marks play, yellow shows tick cost and handlers mix colours into the background. Measure screen widths on a cycle-exact machine. | performance.md |
| rate | The ticks a second of a timer (terminology.md 2.2); the frames a second of a tune is its frame rate. | terminology.md, 2. The timers |
| reader | Produces the section 7 record of writes and timer operations used by the conformance kit. YMXS, SPEC.md 7.1 calls this a recorder. | requirements.md R2.4 |
| record | The lines a reader produces of a tune file: the fixed values on the first line, then each frame's entry. | SPEC.md 7 |
| recut | Cut update without a source write. Changes the running and kept cut. Move an excluded place to the cut start. Preserve other settings, pending starts and stopped timers. | SPEC.md 1.11.2 |
| register | One byte of the YM2149's settings. Sixteen: fourteen are the sound, two are I/O ports. | terminology.md, 1. The sound chip |
| release | Stop an implicit timer and clear its enable, mask and pending bits at player stop. | terminology.md, 2. The timers |
| remap | Mapping update without a source write. Changes the running and kept mapping. Preserve source, target, place, rate, pending starts and stopped timers. | SPEC.md 1.10.2 |
| restore | Return an explicit timer to the host as listed or at stop. Stop it, restore any host count, then restore the saved vector, enable, mask and control bits. | SPEC.md 2.3.3; terminology.md, 2. The timers |
| ring | Decoding buffer per live column, same size across a DTX3 to DTX5 payload. Use multiples of 30 bytes (minimum 60), or 34 in version 10 (minimum 68). Default to the largest size reachable with 16-bit displacements across live columns. See also ring of slots. | tools.md |
| ring of slots | 24-byte header and buffered frames. Pass the header in `a4` at init or use two workspace slots. `ymxr-prg` allocates the ring in BSS. | BINARIES.md 2.12, 4.11; buffered.md |
| row | One step of a table: `C` values, one a column. | terminology.md, 3. Tables, rows and procedures |
| `RR` | The row a table repeats to after its last row; `R` where the table plays once. | requirements.md R1.1 |
| running cut | Bounds installed by a start or recut. A deferred start installs its saved bounds at the switching tick. | SPEC.md 1.11.3 |
| sample | A recording, one value a tick, played as a source through a voice's volume register at the rate of the recording. | terminology.md, 5. Effects |
| schema | Meaning of the ST tune columns across trackers (30 columns, 34 in version 10). | requirements.md R3 |
| select | Bits 2 to 0 of the control column, 1 to 7: the prescaler select the player writes to the timer control register. | SPEC.md 1.9 |
| set bit | Bit 7 marks a write. Ignore the value when clear. Full-byte columns reserve 0 and use a neighbouring bit to mark an explicit zero. | requirements.md R3.6, R3.7 |
| SID voice | A square wave run on a voice's volume register, at a rate in ratio to the note the voice plays. | terminology.md, 5. Effects |
| signal | A series of values at a rate: a square wave, noise, a sample. | terminology.md, 1. The sound chip |
| slot | Buffered frame with register block and 68000 code for other writes. Init sizes S for the subtune's largest frame using effects and G. | BINARIES.md 2.12; buffered.md |
| SNDH core | Player with three entries, assembled once for Java and Go and packaged with bound tunes. Init saves vector, control and interrupt settings for four timers. Exit restores claimed implicit timers. The player saves and restores explicit timers individually. | BINARIES.md 2 |
| SNDH file | Three branch entries, SNDH's tags, then the SNDH core, a table of subtunes, the images, the bound tunes and the workspace of a set. | BINARIES.md 3 |
| source | DTX1 table 1 to 127 with one byte per target register (one to three columns). Read one row per tick. At the marker or row count, repeat at `RR` or stop. | YMXS, SPEC.md 3.2; SPEC.md 2.2, 3.1 |
| source column | Effect i, column 14 + 4i + 1. Bit 7 marks a write. Bits 6 to 0 select source 1 to 127 or stop (0). | SPEC.md 1.8 |
| source index | One index entry a source, in source-number order, from byte 16 of the tune file, and from byte 20 in version 10. | SPEC.md 3.1 |
| square wave | A source of two rows, a level and 0, repeating to row 0. | terminology.md, 5. Effects |
| state block | Per-table DTX reader storage at the workspace end, sized by the image's format block. | BINARIES.md 1 |
| stop | A source column set to 0: the player writes select 0 to the timer's control register and clears its pending bit. | SPEC.md 1.8 |
| sync | Five writes restart a voice. Write fine 2, then coarse 0 within one step. At 2n steps from the first write, set coarse 15, then restore fine and coarse. Frame flag bit 5 applies in versions 13 to 15 and in version 16 with bit 15 at offset 10 set. Tick targets include `syncToneA` to `syncToneC`. | YMXS, SPEC.md 3.9; SPEC.md 1.12 |
| sync buzzer | A source of one row run on `setR13`: each tick restarts the envelope, so the rate of the timer is the pitch. | terminology.md, 5. Effects |
| sync length | n = 1 to 16. Period 2 produces n reversals in 2n generator steps. Version 15 stores n minus 1 per voice. | YMXS, SPEC.md 3.9; SPEC.md 1.12.2 |
| table | `R` rows, `C` columns, `W` bytes per value, repeat row `RR`. Read a tune row per frame or a source row per tick. | terminology.md, 3. Tables, rows and procedures |
| target | Tick procedure. `setR0` to `setR13` (0 to 13) write one register. `setToneA` to `setNoiseC` (14 to 24) write two or three. `syncToneA` to `syncToneC` (25 to 27) sync a voice and write its period. Values 28 to 127 are unassigned. | YMXS, SPEC.md 3.1; SPEC.md 2.1 |
| target column | Column 14 + 4i of effect i: bit 7 the set bit, bits 6 to 0 the target number, 0 to 127. | SPEC.md 1.8 |
| tick | One timer interrupt. The player reads a source row and writes the target registers. | terminology.md, 4. Frames and ticks |
| timer | One of the MFP's four. It counts the divided clock down from its count and raises an interrupt at zero. | terminology.md, 2. The timers |
| timer control register | Three select bits per timer. Values 1 to 7 select divisors 4 to 200. Zero stops. C and D share a register. | terminology.md, 2. The timers |
| timer count | The second divisor of a timer: 1 to 255, and 0, which counts 256. | terminology.md, 2. The timers |
| timer data register | The MFP register with a timer's count. | terminology.md, 2. The timers |
| tone generator | One of the YM2149's three counters that flip their output at the end of each period, producing a square wave. | terminology.md, 1. The sound chip |
| tone period | A voice's 12-bit divider: R0 and R1, R2 and R3, R4 and R5. | terminology.md, 1. The sound chip |
| tracker | A program that produces tunes; its terms map onto the schema (R3.2). | requirements.md R3.2 |
| transformation | Lookup table of 1 to 256 bytes indexed by source key. Version 10 uses list positions 1 to 127 and omits names. | YMXS, SPEC.md 3.6.1; SPEC.md 3.4 |
| transformation index | Word T and T relative long offsets. Header offset 16 points here in version 10 and in version 11 with mappings. | SPEC.md 3.4.2 |
| tune | Rate and rows with title, composer and writer (YMXS, SPEC.md 1.3). Tune files store the rate, table and title as name. | YMXS, SPEC.md 1.3; SPEC.md 3 |
| tune file | A header, tune name, DTX3, DTX4 or DTX5 table, source index and stored DTX1 sources. Optional data includes transformations, cuts and a claim list. | SPEC.md 3.3 |
| ubiquitous language | The terms of this glossary, used with one meaning in every document, comment and name. | requirements.md R0.6 |
| unit | Packing width `k` for all live columns (DTX3 to DTX5, ST4 or MAAT). Use 1, 2 (default) or 4 bytes. Both `R` and `RR` must be divisible by `k`. | tools.md |
| unset row | All columns unset. Registers and running timers continue unchanged. | terminology.md, 3. Tables, rows and procedures |
| version | The word at offset 4 selects the file layout. Tune readers accept versions 7 to 16. For multi files and bound tunes see BINARIES.md 0 and 1. | SPEC.md 3.3 |
| voice | One of the YM2149's three outputs, A, B and C, each with a volume and a mixing setting. | terminology.md, 1. The sound chip |
| volume | R8, R9 or R10: bits 3 to 0 the level of a voice, and bit 4 set selects the level of the envelope instead. | terminology.md, 1. The sound chip |
| `W` | The bytes of every value of a table: 1, 2 or 4; one in a tune's table and in a source's. | requirements.md R1.1 |
| whole table | Cut 0 spans rows 0 to R - 1. All starts through version 10 use it. | YMXS, SPEC.md 3.7.1; SPEC.md 1.11.1 |
| workspace | Host memory for `YMXR_FIXED` (2,120 bytes of player fields) followed by the image state block aligned to a long. | BINARIES.md 1 |
| writer | The program that produces a tune file, a converter or a tracker; it satisfies the rules of SPEC.md 6 and of YMXS, SPEC.md 6. | SPEC.md 6 |
| yielding | Read one row at a time from 0. After `R` - 1, resume at `RR` or stop. | terminology.md, 3. Tables, rows and procedures |
| YM2149 | The sound chip, Yamaha's AY-3-8910, clocked at 2 MHz on an Atari ST. | terminology.md, 1. The sound chip |
| YMX | Guide to YMXS, YMXR, DTX, ST4 and MAAT. YMXR succeeded the YMX format and player after 0.10.1. | README.md |
| YMXR | A binary encoding of YMXS tunes in DTX tables and a player for the Atari ST. | README.md |
| YMXS | The tune data structure and the rules for frames and ticks. | ymxs.md |
