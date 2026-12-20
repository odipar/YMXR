# YMXR glossary

The last column identifies the rule. [Terminology](terminology.md) groups
them by chip and operation. YMXS defines tunes and DTX defines storage
(requirements.md R0.6 to R0.8).

| term | what it is | defined in |
|---|---|---|
| advance | Prepares buffered frames. Init returns its address in `a0`. `d0.w` limits frames. For table advance see terminology.md 3.3. | BINARIES.md 2.12; buffered.md |
| bound tune | Tune data with a DTX reader, source index, tables, image and optional blocks. | BINARIES.md 1 |
| buffered core | SNDH build with `YMXR_BUFFERED=1` (flag bit 7, `-buf`, `-buffered`). Advance fills slots for play. Each of 32 non-lean cores has a buffered twin. | BINARIES.md 2.1, 2.12; buffered.md |
| `C` | Columns per table. DTX allows 1 to 256, tunes at most 128 (R3.4), sources 1 to 3 (one per target register). | requirements.md R1.1, R3.4 |
| claim | Reserve a timer. Stop, install vector, clear pending, set enable and mask. Claim implicit timers at init and explicit timers as listed. | SPEC.md 2.3.3; terminology.md, 2. The timers |
| claim list | Version 16 schedule of explicit claims at init and claims or restores at call end. | SPEC.md 3.6 |
| column | One `W`-byte field per row (one byte in tune tables). | requirements.md R1.1 |
| conformance kit | Reader fixtures in `doc/conformance/tunes`. `MANIFEST.txt` lists sizes and digests for files, unpacked tables and expected records. | README.md |
| constant column | Same value in every row. DTX3, DTX4 and DTX5 store it once without a ring. | SPEC.md 3.3.3 |
| control column | Effect i, column 14 + 4i + 2. Bits 7 to 3 mark set, timer reset, place reset, zero count and deferred start. Bits 2 to 0 select prescaler. | SPEC.md 1.9 |
| corpus | 544 YM files from YMX 0.8.3 tests, all readable since 0.4.13. Used in experiments.md and performance.md. | experiments.md |
| count column | Effect i, column 14 + 4i + 3. Timer data byte. Zero means unset unless control bit 4 is set. | SPEC.md 1.9 |
| cut | Inclusive source bounds. Cut 0 selects the whole table. Cuts 1 to 127 use indexed bounds across sources. | YMXS, SPEC.md 3.7.1; SPEC.md 1.11 |
| cut column | Optional column 30 + i without mappings, 34 + i with them. Bit 7 set selects whole table (0) or cut 1 to U in bits 6 to 0. Clear retains cut. | SPEC.md 1.11 |
| cut index | Word U and U pairs of longs (first and last row). Version 11 points here from offset 20. | SPEC.md 3.5 |
| `D` | Maximum DTX5 depth, at least 1. Payload word +8 allows 1 to 255. Tools limit depth to 6 (DTX, SPEC.md 2.6). | tools.md |
| DAC | Nearly logarithmic YM2149 output levels, 16 for register volume and 32 for envelope. | terminology.md, 1. The sound chip |
| depth | Maximum concurrent MAAT frames per DTX5 live column. One payload byte records 0 to `D`. Final calls reuse a frame. Stack costs 4 bytes per frame (DTX, SPEC.md 2.6, abi.md 3). | dtx5.md |
| digidrum | One-shot sample on a voice's volume register at the recorded rate. | terminology.md, 5. Effects |
| DTX | Table format with `R` rows, `C` columns and `W`-byte values. The enclosing format defines the columns. | README.md |
| effect | Source connected to a target on one timer. Four columns encode target, source, control and count. Optional columns select mapping and cut. | YMXS, SPEC.md 1.7; SPEC.md 1.8, 1.9, 1.10, 1.11 |
| effect rate | Ticks per second = 2,457,600 / prescaler / count. Count 0 means 256. See control and count columns. | SPEC.md 1.9 |
| effects used | Bits 0 to 3 mark effects started by the tune, 4 deferred starts, 5 transformations, 6 cuts and 7 copy from frame, subject to version. Claim implicit timers at init. | SPEC.md 3.3 |
| entry | Lookup result at key k. Version 10 uses one byte per entry, preserving source marker and port bits. | YMXS, SPEC.md 3.6.1; SPEC.md 3.4 |
| envelope generator | YM2149 counter advancing through one of sixteen shapes at the envelope period. | terminology.md, 1. The sound chip |
| envelope period | R11 and R12, the 16-bit envelope divider. | terminology.md, 1. The sound chip |
| envelope shape | R13, four bits. Four of sixteen shapes repeat. Twelve play once. | terminology.md, 1. The sound chip |
| explicit timer | Listed timer. Save settings before each claim and restore them as listed or at stop if still claimed. | SPEC.md 3.6.1; terminology.md, 2. The timers |
| fade | Successive transformations change sample volume during playback. On voice targets only volume changes. | terminology.md, 5. Effects |
| fill | Add implicit timers to the claim list. `-lazy` claims before first use. `-restoreG` restores at a Stop before G or more idle frames. Separately, `ymxr-prg -fill[N]` sizes the ring. | tools.md 4.8 |
| frame | One player call at tune rate. After play-once end, calls return -1 and preserve registers. | terminology.md, 4. Frames and ticks |
| frame rate | Host calls per second, fixed for a tune. | SPEC.md 3.3 |
| `FRAME_MAX` | Largest slot size S in bytes. Descriptor word at 36, or 40 with lookup. | BINARIES.md 2.2, 2.12 |
| G | Maximum play start variation across buffered frames, in MFP cycles. Header word at 22. Play tests events within G of frame start. Programs store G per subtune. | BINARIES.md 2.12, 4.11; buffered.md |
| generator | One of five YM2149 units (three tone, one noise, one envelope). | terminology.md, 1. The sound chip |
| host | Calls the player once per frame, supplies workspace and controls timers outside the tune. | BINARIES.md 5 |
| identity | Mapping part that writes the source value unchanged without lookup. Mapping 0 uses identity throughout. An identity-valued transformation still requires bounded lookup. | YMXS, SPEC.md 3.6.2; SPEC.md 1.10 |
| image | DTX reader with table and leading entry points. Bound tunes include the reader, tune files only the table. | BINARIES.md 1 |
| implicit timer | Used but unlisted timer (all before version 16). Player claims at init and releases at stop. Host saves and restores settings. | SPEC.md 3.6.1; terminology.md, 2. The timers |
| index entry | 4 bytes per source. Bits 30 to 0 locate its DTX1 table. Bit 31 marks a counted source. Copy from frame uses zero. | SPEC.md 3.1, 3.3 |
| keep | Save an explicit timer's vector, control, enable and mask registers before claiming it. | SPEC.md 2.3.3; terminology.md, 2. The timers |
| kept cut | Last cut set by start or recut. Initially 0 (whole table). Unset reuses it. Deferred starts capture it. | SPEC.md 1.11.3 |
| kept mapping | Last mapping from start or remap, initially 0. Unset reuses it. Deferred starts capture it independently of later remaps. | SPEC.md 1.10.3 |
| kept value | Last target, select, count, mapping or cut set per effect. Unset preserves it. Control bit 6 writes the kept count. | requirements.md R4.6 |
| key | Source value indexing a transformation, 0 to last key. Only the target's last value column supplies keys. Exclude marker and port bits. | YMXS, SPEC.md 3.6.1 |
| last key | E - 1 for E entries. Source keys must fit. | YMXS, SPEC.md 3.6.1 |
| lazy claim | `-lazy` schedules a claim at call end before first use. In 0.26.0, 32 separate cores saved and claimed timers (lazy.md). | terminology.md, 2. The timers |
| live column | Changing values decoded through a ring using ST4 (DTX3) or MAAT (DTX4 and DTX5). | SPEC.md 3.3.3 |
| loop | Frames from the repeat row through the last row. | YMXS, SPEC.md 4.5 |
| loop row | After cut end L repeat from `RR` if it lies inside the cut, otherwise from cut start. Play-once sources stop at L. | SPEC.md 1.11.4 |
| mapping | Per-register selection from the last start or change. Initially identity (0). Only the last target register permits transformation in YMXR. | YMXS, SPEC.md 3.6.3; SPEC.md 1.10 |
| mapping column | Optional column 30 + i. Bit 7 set selects identity (0) or transformation 1 to T in bits 6 to 0. Clear retains mapping. | SPEC.md 1.10 |
| marker | Bit 7 in the designated column on the last row only. Test after the write, then repeat at `RR` or stop. Counted sources use row counts. | SPEC.md 3.2, 5 |
| metadata | Four table parameters `R`, `C`, `RR` and `W`. | terminology.md, 3. Tables, rows and procedures |
| MFP | MC68901 with four timers A to D clocked at 2,457,600 Hz. | terminology.md, 2. The timers |
| mixing | R7 bits 5 to 0 select generators per voice. | terminology.md, 1. The sound chip |
| multi file | One file containing several named tune files. | BINARIES.md 0 |
| noise generator | YM2149 shift register shared by three voices, clocked at the noise period. | terminology.md, 1. The sound chip |
| noise period | R6, five-bit noise divider. | terminology.md, 1. The sound chip |
| pass | Frames from row 0 through the last row. | YMXS, SPEC.md 4.5 |
| period | Generator clock steps per cycle. | terminology.md, 1. The sound chip |
| period multiple | `-periodQ` sets Q to 1 (default), 2 or 4. DTX3 to DTX5 use the smallest legal period P ≥ Q × column count (DTX, SPEC.md 2.4 to 2.6). | tools.md 4.10 |
| place | Next tick's source row. Ticks advance it. Control bit 5 resets to cut start (0 for whole table). See YMXS, SPEC.md 3.4.2, 3.4.3 and 5.2. | YMXS, SPEC.md 3.4; SPEC.md 1.9 |
| player | Writes set tune columns to YM2149 and MFP each frame and one source row per timer tick. | requirements.md R4 |
| prescaler | First timer divisor. Control selects 1 to 7 correspond to 4, 10, 16, 50, 64, 100 and 200. | terminology.md, 2. The timers |
| procedure | Writes a row to the chips. Frames use set tune columns, targets a source row. | terminology.md, 3. Tables, rows and procedures |
| program stub | TOS prefix to SNDH. Flags and display select VBL, Timer C or Timer D. Restore saved vectors and timer registers on keypress or row limit. | BINARIES.md 4 |
| `R` | Table row count, 1 or more. | requirements.md R1.1 |
| raster monitor | Optional `YMXR_PERF` build. Red marks play, yellow shows tick cost and handlers mix colours into the background. Measure screen widths on a cycle-exact machine. | performance.md |
| rate | Timer ticks per second (terminology.md 2.2). Frame rate counts tune frames per second. | terminology.md, 2. The timers |
| reader | Produces section 7 conformance records of writes and timer operations. Called a recorder in YMXS, SPEC.md 7.1. | requirements.md R2.4 |
| record | Reader output for a tune file. Fixed values first, then one entry per frame. | SPEC.md 7 |
| recut | Cut update without a source write. Changes the running and kept cut. Move an excluded place to the cut start. Preserve other settings, pending starts and stopped timers. | SPEC.md 1.11.2 |
| register | One YM2149 byte. Fourteen of sixteen control sound, two are I/O ports. | terminology.md, 1. The sound chip |
| release | At player stop, stop an implicit timer and clear enable, mask and pending bits. | terminology.md, 2. The timers |
| remap | Change running and kept mappings without writing source. Preserve source, target, place, rate, pending starts and stopped timers. | SPEC.md 1.10.2 |
| restore | Return an explicit timer as listed or at stop. Stop it, restore any host count, then saved vector, enable, mask and control bits. | SPEC.md 2.3.3; terminology.md, 2. The timers |
| ring | Decoder buffer per live column, equal size throughout a DTX3 to DTX5 payload. Default period for 30 columns is 30 bytes (minimum ring 60), for version 10 it is 34 (minimum 68). Choose a period multiple minimising table plus state within 16-bit reach (tools.md 4.2). See also ring of slots. | tools.md |
| ring of slots | 24-byte header and buffered frames. Pass the header in `a4` at init or use two workspace slots. `ymxr-prg` allocates the ring in BSS. | BINARIES.md 2.12, 4.11; buffered.md |
| row | One table step of `C` values, one per column. | terminology.md, 3. Tables, rows and procedures |
| `RR` | Repeat row after the last row, or `R` for play once. | requirements.md R1.1 |
| running cut | Bounds installed at start or recut. Deferred starts install saved bounds on the switching tick. | SPEC.md 1.11.3 |
| sample | Recording played through a voice's volume register at the recorded rate, one value per tick. | terminology.md, 5. Effects |
| schema | ST column meanings across trackers. 30 base columns, 34 in version 10, up to 41 with optional groups. | requirements.md R3 |
| select | Control column bits 2 to 0. Values 1 to 7 select the prescaler in the timer control register. | SPEC.md 1.9 |
| set bit | Bit 7 marks a write. Ignore the value when clear. Full-byte columns reserve 0 and use a neighbouring bit to mark an explicit zero. | requirements.md R3.6, R3.7 |
| SID voice | Square wave driving a voice's volume register at a rate proportional to note frequency. | terminology.md, 5. Effects |
| signal | Values at a rate, such as a square wave, noise or a sample. | terminology.md, 1. The sound chip |
| slot | Buffered frame with register block and 68000 code for other writes. Init sizes S for the subtune's largest frame using effects and G. | BINARIES.md 2.12; buffered.md |
| SNDH core | Three-entry player assembled once for Java and Go, packaged with bound tunes. Init saves vector, control and interrupt settings for four timers. Exit restores claimed implicit timers. Save and restore explicit timers individually. | BINARIES.md 2 |
| SNDH file | Three branches, tags, optional mixed-rate clock, core, optional pages, subtune table, bound tunes, any shared sources, images, optional transformation blocks and workspace. | BINARIES.md 3 |
| source | DTX1 table 1 to 127 with one byte per target register (one to three columns). Read one row per tick. At the marker or row count, repeat at `RR` or stop. | YMXS, SPEC.md 3.2; SPEC.md 2.2, 3.1 |
| source column | Effect i, column 14 + 4i + 1. Bit 7 marks a write. Bits 6 to 0 select source 1 to 127 or stop (0). | SPEC.md 1.8 |
| source index | Entries in source-number order. Starts at byte 16 in versions 7 to 9, 20 in 10, 24 in 11 to 15 and 28 in 16. | SPEC.md 3.1 |
| square wave | Two rows (a level and 0) repeating to row 0. | terminology.md, 5. Effects |
| state block | Per-table DTX reader storage at the workspace end, sized by the image's format block. | BINARIES.md 1 |
| stop | Source column set to 0. Write timer select 0 and clear pending. | SPEC.md 1.8 |
| sync | Five writes restart a voice. Write fine 2, then coarse 0 within one step. At 2n steps from the first write, set coarse 15, then restore fine and coarse. Frame flag bit 5 applies in versions 13 to 15 and in version 16 with bit 15 at offset 10 set. Tick targets include `syncToneA` to `syncToneC`. | YMXS, SPEC.md 3.9; SPEC.md 1.12 |
| sync buzzer | One `setR13` row restarting the envelope each tick. Timer rate sets pitch. | terminology.md, 5. Effects |
| sync length | n = 1 to 16. Period 2 produces n reversals in 2n generator steps. Version 15 stores n minus 1 per voice. | YMXS, SPEC.md 3.9; SPEC.md 1.12.2 |
| table | `R` rows, `C` columns, `W` bytes per value, repeat row `RR`. Read a tune row per frame or a source row per tick. | terminology.md, 3. Tables, rows and procedures |
| target | Tick procedure. `setR0` to `setR13` (0 to 13) write one register. `setToneA` to `setNoiseC` (14 to 24) write two or three. `syncToneA` to `syncToneC` (25 to 27) sync a voice and write its period. Values 28 to 127 are unassigned. | YMXS, SPEC.md 3.1; SPEC.md 2.1 |
| target column | Effect i, column 14 + 4i. Bit 7 marks set, bits 6 to 0 encode target 0 to 127. | SPEC.md 1.8 |
| tick | Timer interrupt reading one source row and writing target registers. | terminology.md, 4. Frames and ticks |
| timer | One of four MFP counters. Counts down on the divided clock and interrupts at zero. | terminology.md, 2. The timers |
| timer control register | Three select bits per timer. Values 1 to 7 select divisors 4 to 200. Zero stops. C and D share a register. | terminology.md, 2. The timers |
| timer count | Second timer divisor, 1 to 255 with 0 encoding 256. | terminology.md, 2. The timers |
| timer data register | The MFP register with a timer's count. | terminology.md, 2. The timers |
| tone generator | One of three YM2149 counters producing square waves by switching output at each period end. | terminology.md, 1. The sound chip |
| tone period | A voice's 12-bit divider: R0 and R1, R2 and R3, R4 and R5. | terminology.md, 1. The sound chip |
| tracker | Tune authoring program whose terms map to the schema (R3.2). | requirements.md R3.2 |
| transformation | Lookup table of 1 to 256 bytes indexed by source key. Version 10 uses list positions 1 to 127 and omits names. | YMXS, SPEC.md 3.6.1; SPEC.md 3.4 |
| transformation index | Word T and T relative long offsets. Header offset 16 points here from version 10 when mappings are present (including version 11). | SPEC.md 3.4.2 |
| tune | Rate and rows with title, composer and writer (YMXS, SPEC.md 1.3). Tune files store the rate, table and title as name. | YMXS, SPEC.md 1.3; SPEC.md 3 |
| tune file | A header, tune name, DTX3, DTX4 or DTX5 table, source index and stored DTX1 sources. Optional data includes transformations, cuts and a claim list. | SPEC.md 3.3 |
| ubiquitous language | Glossary terms with one meaning across documents, comments and names. | requirements.md R0.6 |
| unit | Packing width `k` for all live columns (DTX3 to DTX5, ST4 or MAAT). Use 1, 2 (default) or 4 bytes. Both `R` and `RR` must be divisible by `k`. | tools.md |
| unset row | All columns unset. Registers and running timers continue unchanged. | terminology.md, 3. Tables, rows and procedures |
| version | The word at offset 4 selects the file layout. Tune readers accept versions 7 to 16. For multi files and bound tunes see BINARIES.md 0 and 1. | SPEC.md 3.3 |
| voice | YM2149 output A, B or C, each with volume and mixing. | terminology.md, 1. The sound chip |
| volume | R8, R9 or R10. Bit 4 selects envelope level over the level in bits 3 to 0. | terminology.md, 1. The sound chip |
| `W` | Bytes per table value (1, 2 or 4). Tunes and sources use 1. | requirements.md R1.1 |
| whole table | Cut 0 spans rows 0 to R - 1. All starts through version 10 use it. | YMXS, SPEC.md 3.7.1; SPEC.md 1.11.1 |
| workspace | Long-aligned host memory for `YMXR_FIXED` player fields followed by image state. Release 0.4.0 used 2,120 fixed bytes. See BINARIES.md 2.2 for current sizes. | BINARIES.md 1 |
| writer | Converter or tracker producing tune files under SPEC.md 6 and YMXS, SPEC.md 6. | SPEC.md 6 |
| yielding | Read one row at a time from 0. After `R` - 1, resume at `RR` or stop. | terminology.md, 3. Tables, rows and procedures |
| YM2149 | Yamaha's AY-3-8910 variant, clocked at 2 MHz on an Atari ST. | terminology.md, 1. The sound chip |
| YMX | Guide to YMXS, YMXR, DTX, ST4 and MAAT. YMXR succeeded the YMX format and player after 0.10.1. | README.md |
| YMXR | Binary YMXS encoding in DTX tables and Atari ST player. | README.md |
| YMXS | Tune data structure and playback rules for frames and ticks. | ymxs.md |
