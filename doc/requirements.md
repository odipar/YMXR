# YMXR requirements

R0 covers the repository. R1 lists the DTX definitions. R2 to R6
apply to writers, players and readers (R2.4). References such as
R3.6 identify individual requirements.

## R0. The house style and the terms

- **R0.1** Apply `AGENTS.md` to documents, code comments and commits.
- **R0.2** Check prose against the phrases struck in review. Report
  each match with its file and line.
- **R0.3** Scan every document and source file. In sources check
  comments only, using the comment syntax of Java, Go, 68000 assembly,
  Python and shell.
- **R0.4** Add newly struck phrases to the list in the same change.
- **R0.5** Remove a phrase from the list in the change that restores it.
- **R0.6** List each term and its defining document in the
  [glossary](glossary.md).
- **R0.7** Use one term for each concept in documents, comments and names.
- **R0.8** Change a glossary term and all uses together.
- **R0.9** Check that every term defined in terminology.md appears in
  the glossary.
- **R0.10** Check reproducible figures, citations, links, glossary
  order and wrap width in tests.
- **R0.11** DTX defines tables, reader compilation and calling
  conventions (DTX, abi.md).
- **R0.12** YMXS defines rates, register and effect rows, sources,
  chip values and playback at frames and ticks.
- **R0.13** YMXR encodes YMXS in DTX tables and defines column
  meanings and hardware writes.

## R1. What DTX defines

See DTX, SPEC.md and tools.md 19.2 for versions.

- **R1.1** Table metadata comprises row count `R`, column count `C`,
  bytes per value `W` (1, 2 or 4) and repeat row `RR` after the last row.
- **R1.2** DTX defines row and column layouts, packing, unpacking
  and row access.
- **R1.3** The format using DTX defines each column.

## R2. What YMXR defines

- **R2.1** Column meanings (R3).
- **R2.2** YM2149 and MFP writes (R4).
- **R2.3** Sources, indexes and tune constants outside DTX (R5).
  Transformations and their index begin in version 10 (SPEC.md 3.4).
- **R2.4** A player writes to both chips. A reader reports writes
  in a record (SPEC.md 7).
- **R2.5** Use DTX layout and packing (R1.2).

## R3. The schema

- **R3.1** Cover YM2149 and MFP registers and corpus effects
  (glossary.md). Include SID voices, sync buzzers, samples and
  waveforms. YMXS transformations add sample volume and fades
  (YMXS, SPEC.md 3.6). Dumps use identity. Only YMXS structures
  supply lookups. Exclude effects absent from both.
- **R3.2** Map each tracker's terms to the schema's ubiquitous language.
- **R3.3** Encode playback choices in columns so the player can
  write each row directly.

- **R3.4** Limit columns so the last ring fits a 16-bit displacement
  at the minimum ring size of 2C bytes (DTX, abi.md 4).

  | Schema limit | Columns | Last slot offset | Maximum offset |
  |---|---|---|---|
  | R3.4 | 128 | 32,512 | 32,767 |

- **R3.5** Use one byte per value throughout (R1.1). Assign one
  column per register, two for a two-byte period.
- **R3.6** Where available, use the top bit as the set bit. Write
  when set, even for an unchanged value. Otherwise ignore the
  arbitrary value bits. Read flags for other columns on every row
  in register columns, but only on set rows in effect control
  columns (SPEC.md 1.1).
- **R3.7** Reserve an unset value in full-byte columns. If valid
  as data, distinguish writes with a nearby flag (R3.6). This keeps
  related bits together for compression. A shared flag column would
  change with any column.

## R4. The player

- **R4.1** Advance one tune row per frame and one source row per
  timer tick.
- **R4.2** Budget one test per unset column.
- **R4.3** The frame procedure writes the tune row to the chips.
  Each target writes its source row (R2.2).
- **R4.4** Frame cost depends on the row read and the writes the
  writer selects (R3.6). More columns increase peak refill cost
  because the DTX period is at least the column count (DTX, abi.md
  4). Average frame cost remains unchanged.

- **R4.5** Budget for the worst frame. Count ticks, mapped starts,
  remaps, starts under a cut, recuts and copy from frame starts
  separately. See [playback costs](performance.md) and R4.4 for
  the average limit.

  | Call limit | Cycles | Scanlines | Cycles per line |
  |---|---|---|---|
  | R4.5 | 6,656 | 13 | 512 |

- **R4.6** Read each row once. Preserve the kept value of each
  effect field for later rows. These include target, select, count,
  mapping from version 10 and cut from version 11. Ignore unset
  data (R3.6, SPEC.md 1.10.3, 1.11.3).

## R5. Outside the DTX table

- **R5.1** Store sources separately from the tune table. Timers
  read them between frames at the rates in R5.2. An unset row
  leaves running timers active.
- **R5.2** Four effect columns select source, target and rate
  (SPEC.md 1.8, 1.9). Version 10 adds a fifth for mapping
  (SPEC.md 1.10).
- **R5.3** Encode recordings as register values for identity or
  keys for transformations. The selected values must fit the
  target registers (R3.3, YMXS, SPEC.md 3.2.2, 3.6.5).
- **R5.4** Include all sources (SPEC.md 3.1) and, from version 10,
  all selected transformations (SPEC.md 3.4) in the tune file.
- **R5.5** Use the counts, sizes and indexes in SPEC.md 3 and,
  for transformations, 3.4.
- **R5.6** Store tune constants once outside the table to avoid
  repeating values on every row.
- **R5.7** Read frame rate and effects used before row 0 (R5.6,
  SPEC.md 3.3).

## R6. Version and extension

- **R6.1** Record and check the tune version as SPEC.md requires.
- **R6.2** Assign only unused columns, bits and values. Preserve
  every existing meaning.
- **R6.3** Raise R3.4's limit only if the frame procedure can
  reach the extra columns.
