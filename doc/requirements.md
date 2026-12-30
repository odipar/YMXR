# YMXR requirements

These are the requirements that the format and the player were designed
for. R0 is about this repository, and R1 lists what DTX defines. R2 to
R6 are for writers, players and readers (R2.4). Other documents cite a
requirement by its number, such as R3.6.

## R0. The house style and the terms

- **R0.1** `AGENTS.md` is the style of documents, code comments and
  commit messages.
- **R0.2** A check compares all prose with the phrases that were struck
  in review, and reports each match with its file and line.
- **R0.3** The check reads every document, the help texts of the tools
  and every source file. In a source file it reads the comments and the
  strings. It does not read the text of the figures.
- **R0.4** A phrase that is struck is added to the list in the same
  change.
- **R0.5** A phrase that is allowed again is removed from the list in
  the same change.
- **R0.6** The [glossary](glossary.md) lists each term, with the
  document that defines it.
- **R0.7** A concept has one term, in documents, in comments and in
  names.
- **R0.8** A change of a term in the glossary changes every use of it
  too.
- **R0.9** A test checks that every term defined in terminology.md is in
  the glossary.
- **R0.10** Tests check the figures that can be measured again, the
  references, the links, the order of the glossary and the width of the
  lines.
- **R0.11** DTX defines tables, reader compilation and calling
  conventions (DTX, abi.md).
- **R0.12** YMXS defines rates, register and effect rows, sources, chip
  values and playback at frames and ticks.
- **R0.13** YMXR encodes YMXS in DTX tables and defines column meanings
  and hardware writes.

## R1. What DTX defines

See DTX, SPEC.md and tools.md 19.2 for versions.

- **R1.1** A table has a number of rows `R`, a number of columns `C`, a
  number of bytes for each value `W` (1, 2 or 4), and a row `RR` that
  comes after the last row.
- **R1.2** DTX defines the layouts by row and by column, how a table is
  packed and unpacked, and how a row is read.
- **R1.3** What a column means is defined by the format that uses DTX.

## R2. What YMXR defines

- **R2.1** What each column means (R3).
- **R2.2** What is written to the YM2149 and the MFP (R4).
- **R2.3** The sources, their index and the constants of a tune, which
  are outside the DTX table (R5). From version 10 on also the
  transformations (SPEC.md 3.4), from version 11 on the cuts (SPEC.md
  3.5), from version 16 on the claim list (SPEC.md 3.6), and from version
  17 on the pitch block (SPEC.md 3.7).
- **R2.4** A player writes to the two chips. A reader does not, and
  reports the writes in a record (SPEC.md 7).
- **R2.5** The layout and the packing are those of DTX (R1.2).

## R3. The schema

- **R3.1** The columns cover the registers of the YM2149 and the MFP,
  and the effects of the corpus (glossary.md): SID voices, sync buzzers,
  samples and waveforms. The transformations of YMXS add the volume of a
  sample and fades (YMXS, SPEC.md 3.6), and its pitch targets a series
  of periods around each note (YMXS, SPEC.md 3.10). Only a YMXS tune can
  have these, and a dump always uses the identity. An effect that
  neither the corpus nor YMXS has is left out, and so are the YMXS
  targets 28 to 30, `syncVoiceA` to `syncVoiceC` (SPEC.md 6.5).
- **R3.2** Each tracker has its terms. They are translated to one
  ubiquitous language, that of the glossary.
- **R3.3** Every choice about playback is made by the writer and is in
  the columns, so that the player only writes what a row has.

- **R3.4** The number of columns is limited. The player reaches each
  ring with a 16-bit displacement, and the last one must be in reach in
  the smallest layout, where the rings of 128 columns are at most 256
  bytes apart (DTX, abi.md 4).

  | Schema limit | Columns | Last slot offset | Maximum offset |
  |---|---|---|---|
  | R3.4 | 128 | 32,512 | 32,767 |

- **R3.5** Every value is one byte (R1.1). A register has one column,
  and a period of two bytes has two.
- **R3.6** Where a column that a row can leave unset has a spare top
  bit, that is its set bit. If it is 1 the player writes the value, even
  if it is the same as before. If it is 0 the value can be anything, and
  is ignored. Some columns also have flags for other columns. In a
  register column the player reads them in every row, and in the control
  column of an effect only where the set bit is 1 (SPEC.md 1.1).
- **R3.7** A column that needs all eight bits, and that a row can leave
  unset, reserves one value for unset. If that value can also be data, a
  flag in a related column marks it as such (R3.6). Bits that change
  together are then close together, which packs well. One column with
  the flags of all others would change whenever any of them does. The
  sync length columns and the bar column have a value in every row
  (SPEC.md 1.12.2, 1.13).

## R4. The player

- **R4.1** The player moves one row of the tune in each frame, and one
  row of the source at each tick of a timer. A tick of copy from frame
  writes the frame values instead (SPEC.md 3.1.7).
- **R4.2** A column that a row leaves unset costs one test.
- **R4.3** The frame procedure writes the row of the tune to the chips,
  and the procedure of a target writes the row of its source (R2.2).
- **R4.4** The cost of a frame depends on its row, and so on what the
  writer sets (R3.6). In DTX3 to DTX6 more columns make the most
  expensive refill longer, because the DTX period is at least the number
  of columns (DTX, abi.md 4). They do not change the mean cost. In DTX7
  a refill always has 32 rows. With more than 32 live columns, two of
  them are refilled in some rows (SPEC.md 3.3.3).

- **R4.5** The limit is for the most expensive frame. It does not
  include ticks, and neither the extra cost of a start with a mapping,
  under a cut, of copy from frame, on a sync target, on a pitch target
  or of a source with two or three columns, nor that of a sync at a
  start, the restart of the envelope at the start of an effect on R13, a
  remap, a recut, a new note or detune of a pitch source, the sync
  lengths that the frame writes for the next ticks, or the tests of a
  frame in which a deferred start waits beside copy from frame. Those
  are measured separately, in [playback costs](performance.md). For the
  mean see R4.4.

  | Call limit | Cycles | Scanlines | Cycles per line |
  |---|---|---|---|
  | R4.5 | 6,656 | 13 | 512 |

- **R4.6** The player reads each row once. For later rows it remembers
  the kept value of each field of an effect: the target, the select and
  the count, from version 10 on the mapping, from version 11 on the cut,
  and from version 17 on the note and the detune (R3.6, SPEC.md 1.10.3,
  1.11.3, 1.14.2).
- **R4.7** The floppy drives and the serial port are for the host. The
  player leaves the ports of the YM2149, the floppy controller and the
  serial port as they are. A tune with effect 1 uses Timer D, the clock
  of the serial port, and restores it at its end (BINARIES.md 2.13).

## R5. Outside the DTX table

- **R5.1** Sources are not in the table of the tune. The timers read
  them between the frames, at their rates (R5.2). A row that leaves an
  effect unset leaves its timer running.
- **R5.2** Four columns of an effect select its source, its target and
  its rate (SPEC.md 1.8, 1.9). Version 10 added a fifth, for the mapping
  (SPEC.md 1.10), version 11 one for the cut (SPEC.md 1.11), and version
  17 three for the note and the detune (SPEC.md 1.14).
- **R5.3** A source has the values of the registers, keys for a
  transformation, or levels for a scale. The values that are written in
  the end must fit the registers of the target (R3.3, YMXS, SPEC.md
  3.2.2, 3.6.5, 3.10.2).
- **R5.4** A tune file has every source that the tune uses (SPEC.md
  3.1), from version 10 on every transformation that a row selects for a
  register (SPEC.md 3.4), from version 11 on every cut that a row selects
  (SPEC.md 3.5), and from version 17 on every detune (SPEC.md 3.7). The
  transformations of the levels and the shapes of a pitch source are in
  its detunes and its rows.
- **R5.5** SPEC.md 3 has the numbers, sizes and indexes for these, and
  3.4 to 3.7 those for transformations, cuts, claims, scales and
  detunes.
- **R5.6** A value that is the same for the whole tune is in the file
  once, and not in every row.
- **R5.7** The frame rate and the effects byte are known before row 0 is
  read (R5.6, SPEC.md 3.3).

## R6. Version and extension

- **R6.1** A tune has a version, which readers check as SPEC.md
  requires.
- **R6.2** A new version uses only columns, bits and values that were
  unused. Everything else means the same as before. Exceptions include
  version 9, which changed the first row after a deferred switch, and
  version 15, which has length columns in place of the length bit of
  version 14.
- **R6.3** The limit of R3.4 can only be raised if the frame procedure
  can reach the extra columns.
