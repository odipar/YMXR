# YMXR glossary

The last column identifies the rule. [Terminology](terminology.md) groups
them by chip and operation. YMXS defines tunes and DTX defines storage
(requirements.md R0.6 to R0.8).

| term | what it is | defined in |
|---|---|---|
| advance | Prepares slots. Init returns `a0`, `d0.w` limits frames. Table advance is yielding (terminology.md 3.3). | BINARIES.md 2.12; buffered.md |
| bar column | Estimated timer tick cost for groups of four rows. A program built with `-perf` displays the estimate in yellow after the red play call. | SPEC.md 1.13 |
| bound tune | Tune with DTX reader image, indexed sources and optional blocks. | BINARIES.md 1 |
| buffered core | `-buffered` SNDH variant (`-buf`, `YMXR_BUFFERED=1`, bit 7) for each of 32 non-lean cores. | BINARIES.md 2.1, 2.12; buffered.md |
| `C` | Columns. DTX 1 to 256, tune limit 128 (R3.4), source 1 to 3. | requirements.md R1.1, R3.4 |
| claim | Reserve a stopped timer. Install vector, clear pending, enable and unmask. | SPEC.md 2.3.3; terminology.md, 2. The timers |
| claim list | Version 16 schedule for initial claims and end-of-call transfers. | SPEC.md 3.6 |
| column | One `W`-byte field per row. | requirements.md R1.1 |
| conformance kit | Reader fixtures (`doc/conformance/tunes`). `MANIFEST.txt` lists sizes and hashes for tunes, rows and records. | README.md |
| constant column | Single stored value without ring (DTX3 to DTX6). | SPEC.md 3.3.3 |
| control column | 14 + 4i + 2. Bits 7 to 3 indicate set, timer reset, place reset, zero count and deferral. Bits 2 to 0 select prescaler. | SPEC.md 1.9 |
| corpus | 544 YM fixtures from YMX 0.8.3, readable since 0.4.13 (experiments.md, performance.md). | experiments.md |
| count column | 14 + 4i + 3. Zero means unset unless control bit 4 marks zero. | SPEC.md 1.9 |
| cut | Inclusive source bounds. Whole table (0) or indexed (1 to 127). | YMXS, SPEC.md 3.7.1; SPEC.md 1.11 |
| cut column | 30 + i, or 34 + i with mappings. Set bit 7 to select cut 0 to U (bits 6 to 0). | SPEC.md 1.11 |
| cut index | Word U then U endpoint pairs (longs). Version 11 pointer at 20. | SPEC.md 3.5 |
| `D` | DTX5 and DTX6 maximum depth. Word +8 permits 1 to 255. Tool limit 6 (DTX, SPEC.md 2.6, 2.7). | tools.md |
| DAC | Nearly logarithmic YM2149 levels, 16 volume and 32 envelope. | terminology.md, 1. The sound chip |
| depth | Peak open MAAT frames per live DTX5 or DTX6 column. One byte (0 to `D`). Final calls reuse frames. Stack 4 bytes/frame (DTX, SPEC.md 2.6, abi.md 3). | dtx5.md |
| digidrum | One-shot volume sample at recorded rate. | terminology.md, 5. Effects |
| DTX | Table layout for `R` rows of `C` application-defined `W`-byte values. | README.md |
| effect | Timer connecting source to target. Columns encode target, source, control, count and optional mapping and cut. | YMXS, SPEC.md 1.7; SPEC.md 1.8, 1.9, 1.10, 1.11 |
| effect rate | Ticks/s = 2,457,600 / prescaler / count (0 means 256). | SPEC.md 1.9 |
| effects used | Bits 0 to 3 mark started effects, 4 deferral, 5 transformations, 6 cuts, 7 copy (version permitting). | SPEC.md 3.3 |
| entry | Lookup result. Version 10 uses one byte, preserving marker and port bits. | YMXS, SPEC.md 3.6.1; SPEC.md 3.4 |
| envelope generator | YM2149 counter stepping through one of sixteen shapes. | terminology.md, 1. The sound chip |
| envelope period | R11 and R12, the 16-bit envelope divider. | terminology.md, 1. The sound chip |
| envelope shape | R13, four bits. Four repeating shapes and twelve one-shot shapes. | terminology.md, 1. The sound chip |
| explicit timer | Listed timer. Save settings at claim. Restore as listed or at stop. | SPEC.md 3.6.1; terminology.md, 2. The timers |
| fade | Successive volume transformations. On voice targets only volume changes. | terminology.md, 5. Effects |
| fill | Schedule implicit timers via `-lazy` or `-restoreG` (at least G idle frames after stop). Separately, `ymxr-prg -fill[N]` sizes a ring. | tools.md 4.8 |
| frame | Player call. After play-once end, returns -1 preserving registers. | terminology.md, 4. Frames and ticks |
| frame rate | Fixed calls per second. | SPEC.md 3.3 |
| `FRAME_MAX` | Maximum slot bytes. Descriptor offset 36 or 40 with lookup. | BINARIES.md 2.2, 2.12 |
| front | Code before an SNDH core that prepares the subtune at init: the period of a shared reader, a copy into the room. Descriptor flags bit 8. | BINARIES.md 3.5 |
| G | Play start variation limit in MFP cycles. Header word 22. Event window per subtune. | BINARIES.md 2.12, 4.11; buffered.md |
| generator | One of five YM2149 units (three tone, one noise, one envelope). | terminology.md, 1. The sound chip |
| host | Calls player per frame, supplies workspace and manages other timers. | BINARIES.md 5 |
| host player | One player for tunes a host loads at any even address, written by `ymxr-sndh -host`. | BINARIES.md 7.1 |
| host tune | One tune for a host player, written by `ymxr-bind -host`. | BINARIES.md 7.2 |
| identity | Unchanged value without lookup. Mapping 0 applies throughout. Identity-valued tables still require bounds checks. | YMXS, SPEC.md 3.6.2; SPEC.md 1.10 |
| image | DTX reader, entry points and table. Unbound tunes omit the reader. | BINARIES.md 1 |
| implicit timer | Unlisted timer (all before version 16). Host saves and restores settings. Player reserves from init to stop. | SPEC.md 3.6.1; terminology.md, 2. The timers |
| index entry | 4 bytes. DTX1 offset bits 30 to 0, counted flag bit 31. Zero for copy. | SPEC.md 3.1, 3.3 |
| keep | Save explicit timer vector, control, enable and mask before claim. | SPEC.md 2.3.3; terminology.md, 2. The timers |
| kept cut | Most recent cut, initially whole table (0). Deferred starts save a copy. | SPEC.md 1.11.3 |
| kept mapping | Most recent mapping, initially 0. Pending starts preserve earlier mappings. | SPEC.md 1.10.3 |
| kept value | Latest target, select, count, mapping or cut per effect. Control bit 6 rewrites retained count. | requirements.md R4.6 |
| key | Last source value without marker or port bits. Index from 0 to last key. | YMXS, SPEC.md 3.6.1 |
| last key | E - 1 for E entries. Source keys must fit. | YMXS, SPEC.md 3.6.1 |
| lazy claim | `-lazy` reserves just before first use (32 separate cores in 0.26.0, lazy.md). | terminology.md, 2. The timers |
| live column | Ring-decoded by ST4 (DTX3) or MAAT (DTX4 to DTX6). | SPEC.md 3.3.3 |
| loop | Repeat row through last row. | YMXS, SPEC.md 4.5 |
| loop row | After L, repeat at `RR` inside the cut, otherwise at cut start. Play once stops at L. | SPEC.md 1.11.4 |
| mapping | Per-register choice, initially identity (0). Only the final target register permits transformation. | YMXS, SPEC.md 3.6.3; SPEC.md 1.10 |
| mapping column | 30 + i. Set bit 7 to select identity (0) or transformation 1 to T in bits 6 to 0. | SPEC.md 1.10 |
| marker | End flag (bit 7) on final row. Test after write, then repeat at `RR` or stop. Counted sources omit it. | SPEC.md 3.2, 5 |
| metadata | `R`, `C`, `RR` and `W`. | terminology.md, 3. Tables, rows and procedures |
| MFP | MC68901 with four timers A to D clocked at 2,457,600 Hz. | terminology.md, 2. The timers |
| mixing | R7 bits 5 to 0 select generators per voice. | terminology.md, 1. The sound chip |
| multi file | Collection of named tunes. | BINARIES.md 0 |
| noise generator | Shared shift register clocked at the noise period. | terminology.md, 1. The sound chip |
| noise period | R6, five-bit noise divider. | terminology.md, 1. The sound chip |
| pass | Row 0 through last row. | YMXS, SPEC.md 4.5 |
| period | Generator clock steps per cycle. | terminology.md, 1. The sound chip |
| period multiple | `-periodQ` selects 1 (default), 2 or 4. Smallest legal P ≥ Q × column count (DTX3 to DTX6, DTX, SPEC.md 2.4 to 2.7). | tools.md 4.10 |
| place | Next source row. Control bit 5 resets to cut start (0 for whole table). YMXS, SPEC.md 3.4.2, 3.4.3, 5.2. | YMXS, SPEC.md 3.4; SPEC.md 1.9 |
| player | Writes tune rows per frame and source rows per tick to YM2149 and MFP. | requirements.md R4 |
| prescaler | First timer divisor. Selects 1 to 7 yield 4, 10, 16, 50, 64, 100 and 200. | terminology.md, 2. The timers |
| procedure | Writes a tune or source row to the chips. | terminology.md, 3. Tables, rows and procedures |
| program stub | TOS prefix. Selects VBL, Timer C or D by flags and display. Restores settings at keypress or row limit. | BINARIES.md 4 |
| `R` | Table row count, 1 or more. | requirements.md R1.1 |
| raster monitor | `-raster` (`YMXR_PERF`) marks each tick in its timer's colour. Use cycle-exact timing to measure widths. | performance.md |
| rate | Timer ticks/s (terminology.md 2.2) or tune frames/s. | terminology.md, 2. The timers |
| reader | Reports writes and operations (recorder in YMXS, SPEC.md 7.1). | requirements.md R2.4 |
| record | Fixed tune data then one entry per frame. | SPEC.md 7 |
| recut | Change running and kept cuts without a source write. Clamp excluded place to cut start. Preserve pending starts and idle timers. | SPEC.md 1.11.2 |
| register | YM2149 byte. Fourteen sound registers and two ports. | terminology.md, 1. The sound chip |
| release | Stop implicit timer and clear enable, mask and pending bits at exit. | terminology.md, 2. The timers |
| remap | Change running and kept mappings only. Preserve pending starts and idle timers. | SPEC.md 1.10.2 |
| resident bank | Source tables that several tunes of a host player share, one file written by `ymxr-sndh -bank`. | BINARIES.md 7.7 |
| restore | Return stopped explicit timer with host count if supplied, then saved vector, enable, mask and control. | SPEC.md 2.3.3; terminology.md, 2. The timers |
| ring | Equal-size decoder buffer per live column (DTX3 to DTX6). 256 bytes in DTX6. For the others, default period/minimum ring in bytes, 30/60 for 30 columns and 34/68 in version 10. Minimise table plus state within 16-bit reach (tools.md 4.2). See ring of slots. | tools.md |
| ring of slots | Prepared frames. Pass 24-byte header in `a4` or use two workspace slots. `ymxr-prg` uses BSS. | BINARIES.md 2.12, 4.11; buffered.md |
| room | Bytes of an SNDH file or a host player within the PC-relative reach, into which init copies a subtune past it or the near part of a host tune. | BINARIES.md 3.5, 7.1 |
| row | One value per column. | terminology.md, 3. Tables, rows and procedures |
| `RR` | Repeat row or `R` for play once. | requirements.md R1.1 |
| running cut | Active bounds. A deferred start installs saved bounds at switch. | SPEC.md 1.11.3 |
| sample | Recorded volume sequence, one value per tick at recorded rate. | terminology.md, 5. Effects |
| schema | Common ST columns, 30 base, 34 in version 10, up to 41 in version 15 and 42 with the bar in version 16. | requirements.md R3 |
| select | Control bits 2 to 0. Codes 1 to 7 select prescaler. | SPEC.md 1.9 |
| set bit | Bit 7 marks a write. Ignore unset values. Full-byte columns distinguish 0 from unset by a neighbouring bit. | requirements.md R3.6, R3.7 |
| SID voice | Volume square wave at a rate proportional to note frequency. | terminology.md, 5. Effects |
| signal | Values at a rate (square, noise or sample). | terminology.md, 1. The sound chip |
| slot | Register block and 68000 code per buffered frame. Init sizes S by effects and G. | BINARIES.md 2.12; buffered.md |
| SNDH core | Three-entry player shared by Java and Go. Init saves four timers. Exit restores implicit claims. Explicit timers transfer individually. | BINARIES.md 2 |
| SNDH file | Branches, tags, core, indexed bound tunes, images and workspace. Optional clock, front, pages, room, shared sources and transformations. | BINARIES.md 3 |
| source | DTX1 table 1 to 127, one byte per register (one to three columns). At marker or count repeat at `RR` or stop. | YMXS, SPEC.md 3.2; SPEC.md 2.2, 3.1 |
| source column | 14 + 4i + 1. Bit 7 set selects source 1 to 127 or stop (0) in bits 6 to 0. | SPEC.md 1.8 |
| source index | Entries by number. Offset 16 in versions 7 to 9, 20 in 10, 24 in 11 to 15, 28 in 16. | SPEC.md 3.1 |
| square wave | Level and 0 repeating to row 0. | terminology.md, 5. Effects |
| state block | DTX reader storage at workspace end. Image format block specifies size. | BINARIES.md 1 |
| stop | Source column set to 0. Write timer select 0 and clear pending. | SPEC.md 1.8 |
| sync | Five writes restart tone. Fine 2, coarse 0 within one step, coarse 15 at 2n steps, then fine and coarse. Frame bit 5 in versions 13 to 15 or version 16 with bit 15 at 10. Tick targets `syncToneA` to `syncToneC`. | YMXS, SPEC.md 3.9; SPEC.md 1.12 |
| sync buzzer | One `setR13` row restarting the envelope each tick. Timer rate sets pitch. | terminology.md, 5. Effects |
| sync length | n = 1 to 16 reversals in 2n steps at period 2. Version 15 stores n minus 1 per voice. | YMXS, SPEC.md 3.9; SPEC.md 1.12.2 |
| table | `R` rows, `C` columns, `W` bytes per value, repeat `RR`. | terminology.md, 3. Tables, rows and procedures |
| target | Tick procedure. `setR0` to `setR13` (0 to 13), multi-register `setToneA` to `setNoiseC` (14 to 24), `syncToneA` to `syncToneC` (25 to 27). Unassigned 28 to 127. | YMXS, SPEC.md 3.1; SPEC.md 2.1 |
| target column | 14 + 4i. Set bit 7 to write bits 6 to 0 (0 to 127). | SPEC.md 1.8 |
| tick | Timer interrupt writing one source row. | terminology.md, 4. Frames and ticks |
| timer | MFP counter interrupting at zero. | terminology.md, 2. The timers |
| timer control register | Three bits per timer. Selects 1 to 7 divide by 4 to 200. Zero stops. C and D share. | terminology.md, 2. The timers |
| timer count | Second timer divisor, 1 to 255 with 0 encoding 256. | terminology.md, 2. The timers |
| timer data register | The MFP register with a timer's count. | terminology.md, 2. The timers |
| tone generator | One of three YM2149 counters reversing square level each period. | terminology.md, 1. The sound chip |
| tone period | A voice's 12-bit divider: R0 and R1, R2 and R3, R4 and R5. | terminology.md, 1. The sound chip |
| tracker | Tune authoring program whose terms map to the schema (R3.2). | requirements.md R3.2 |
| transformation | Lookup table of 1 to 256 bytes. Version 10 stores numbers 1 to 127 without names. | YMXS, SPEC.md 3.6.1; SPEC.md 3.4 |
| transformation index | Word T then T relative longs. Header pointer at 16 from version 10 (including 11) with mappings. | SPEC.md 3.4.2 |
| tune | Rate, rows, title, composer and writer. Files store rate, table and title as name. | YMXS, SPEC.md 1.3; SPEC.md 3 |
| tune file | Header, name, DTX3 to DTX6 table and indexed DTX1 sources. Optional transformations, cuts and claims. | SPEC.md 3.3 |
| ubiquitous language | Glossary terms with one meaning across documents, comments and names. | requirements.md R0.6 |
| unit | Packing width `k` divides `R` and `RR`. ST4 and MAAT use 1, 2 (default) or 4 bytes throughout (DTX3 to DTX6). | tools.md |
| unset row | All columns unset. Registers and running timers continue unchanged. | terminology.md, 3. Tables, rows and procedures |
| version | Layout word at 4. [Tune versions](SPEC.md#tune-versions) 7 to 16. Multis and bound tunes use separate versions (BINARIES.md 0 and 1). | SPEC.md 3.3 |
| voice | YM2149 output A, B or C, each with volume and mixing. | terminology.md, 1. The sound chip |
| volume | R8, R9 or R10. Bit 4 selects envelope level over the level in bits 3 to 0. | terminology.md, 1. The sound chip |
| `W` | Bytes per table value (1, 2 or 4). Tunes and sources use 1. | requirements.md R1.1 |
| whole table | Cut 0, rows 0 to R - 1. All starts through version 10. | YMXS, SPEC.md 3.7.1; SPEC.md 1.11.1 |
| workspace | Long-aligned `YMXR_FIXED` bytes then image state. Release 0.4.0 used 2,120 fixed bytes. See [layout and sizes](BINARIES.md#2-the-sndh-core), 2.2. | BINARIES.md 1 |
| writer | Converter or tracker producing tune files under SPEC.md 6 and YMXS, SPEC.md 6. | SPEC.md 6 |
| yielding | Read one row at a time from 0. After `R` - 1, resume at `RR` or stop. | terminology.md, 3. Tables, rows and procedures |
| YM2149 | Yamaha's AY-3-8910 variant, clocked at 2 MHz on an Atari ST. | terminology.md, 1. The sound chip |
| YMX | Guide to YMXS, YMXR, DTX, ST4 and MAAT. YMXR succeeded the YMX format and player after 0.10.1. | README.md |
| YMXR | Binary YMXS encoding in DTX tables and Atari ST player. | README.md |
| YMXS | Tune data structure and playback rules for frames and ticks. | ymxs.md |
