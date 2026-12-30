# The YMXR binaries

This document defines the files that the YMXR tools make for an Atari
ST, byte by byte. To call the player from your program, read [section
5](#5-driving-play-the-hosts-side). To write a program that inspects
these files, read [section 6](#6-what-a-reader-reports).

| Object | Contents |
|---|---|
| [Multi file](#0-the-multi-file) | Named tune files in subtune order |
| [Bound tune](#1-the-bound-tune) | Tune data prepared for the player |
| [SNDH core](#2-the-sndh-core) | Player and host interface |
| [SNDH file](#3-the-sndh-file) | Tags, core and subtune data |
| [TOS program](#4-the-program-stub) | Program stub followed by SNDH |
| [Host player](#7-the-host-player-and-the-host-tune) | One player for tunes a host loads, as in a game |
| [Host tune](#7-the-host-player-and-the-host-tune) | One tune for a host player |
| [Resident bank](#7-the-host-player-and-the-host-tune) | Source tables that several host tunes share |

**Conventions.** Ranges include both ends. A word is two bytes and a
long four, with the most significant byte first. `$` marks a hexadecimal
number. An offset is a number of bytes, from the start of the file or of
the block, as each table says. even(A) is A rounded up to a multiple of
2, and align(A) to a multiple of 4. *On a long* means at a multiple of
4.

In a message, i is the number of an item, counted from 1, and a capital
letter is a value, which is explained with the message. A number is
decimal. A clause number without a document is one of this document.
`Note:` marks text that explains and does not define.

**Roles.** A tool puts tunes and assembled binaries together (2.1, 4.1).
At an error it reports the line that this document has for it, and exits
with 1. An SNDH host loads a file at an even address and calls its three
entries (5.4). The program stub is such a host. The core inside the file
provides what the player needs (5.2), and calls it (5.1, SPEC.md 4 and
5).

**Terms.** The tunes in an SNDH file are its *subtunes*, numbered from 1
in the order of the table (2.5). Together they are a *set*.

An *image* is the code of a DTX reader, followed by one or more tables
in DTX3 to DTX7 (DTX, abi.md 1). At offset 16 it has a *format block* of
28 bytes. The long at +4 in that block is the size of the *state block*,
the memory that the reader needs for a table. In DTX5 to DTX7 this
includes a stack for the open calls of each live column (DTX, abi.md 3).
For DTX7 the long at +24 is the *stride*, the distance from the ring of
a slot to that of the next (SPEC.md 3.3.3).

A tune *claims* the timers on which its effects run. Two orders of the
timers are in use. The effects byte and the initial claims have a bit
for each effect (SPEC.md 2.3, 3.6), and the *claims byte* of the core
has one for each timer:

| Timer | Effect number and initial claim bit | Claims byte bit |
|---|---|---|
| A | 0 | 0 |
| B | 2 | 1 |
| C | 3 | 2 |
| D | 1 | 3 |

These are the registers of the MC68901 for each timer:

| timer | vector | control register, its nibble | data register | enable, pending, in-service, mask registers | bit |
|---|---|---|---|---|---|
| A | $134 | TACR $FFFA19, bits 3 to 0 | $FFFA1F | IERA $FFFA07, IPRA $FFFA0B, ISRA $FFFA0F, IMRA $FFFA13 | 5 |
| B | $120 | TBCR $FFFA1B, bits 3 to 0 | $FFFA21 | IERA, IPRA, ISRA, IMRA | 0 |
| C | $114 | TCDCR $FFFA1D, bits 7 to 4 | $FFFA23 | IERB $FFFA09, IPRB $FFFA0D, ISRB $FFFA11, IMRB $FFFA15 | 5 |
| D | $110 | TCDCR $FFFA1D, bits 3 to 0 | $FFFA25 | IERB, IPRB, ISRB, IMRB | 4 |

<a id="the-parts-in-memory"></a>

## The parts in memory

[![At each frame the player writes a row of the tune from the workspace to the chips, and at each timer tick a handler writes a row of an uncompressed source to the YM2149](memory.svg)](memory.svg)

The figure is the program of one tune (4.4). A set and buffered playback
have the same parts in the same order, and add those with a thick border.
For a game they are in three blocks.

[![A set adds a front and a room, buffered playback a ring of frames, and a game has one player for tunes it loads](memory-outputs.svg)](memory-outputs.svg)

A tune that maps values also has a page area after the player and a
transformation block after the packed table (3.1). A tune with pitch
targets has the tick handlers of its pitch sources in the workspace
(1.6).

---

## 0. The multi file

**0.1** A multi file has N tune files (SPEC.md 3.3), each with a name,
in the order that they will have as subtunes of an SNDH file (0.4, 3.3).
A reader works with these tune files (SPEC.md 7). A player needs bound
tunes (1).

**0.2 Layout.**

| offset | bytes | what it is |
|---|---|---|
| 0 | 4 | `YMXM` |
| 4 | 2 | Highest bound version (1.1), minimum `$0009`, maximum `$000D` |
| 6 | 2 | N tunes (1 to 99) |
| 8 | 8N | Entries 1 to N, each two unsigned longs (file offset A, byte count B) |
| 8 + 8N | M | Names 1 to N (0.3) |
| align(8 + 8N + M) | Variable | Unchanged tune files in order |

**0.3** A name is UTF-8 and can be empty (3.2). A zero byte ends it, and
it must not have another one inside. M includes these zero bytes. After
the names, and after every tune including the last, zero bytes fill the
file up to a long. B does not include them.

<a id="multi-errors"></a>

**0.4 Reading.** A writer uses versions 9 to 13 (0.2), but a reader
accepts 7 to 18. Tune i is bytes A to A + B - 1, from entry i. The names
begin at `8 + 8N`, and each ends at the next zero byte or at the end of
the file.

Report the first error, in the order of the table. F is the size of the
file. In place of `<versions>` write
`7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17 or 18`.

| condition | reported as |
|---|---|
| F < 8 or bytes 0 to 3 differ from `YMXM` | `not a YMXM file` |
| Version V from 3 to 6 (SPEC.md 3.3.5) | `version V has DTX2 tables, and this reads <versions>: write the tunes again with ym-to-ymxr or ymxs-to-ymxr` |
| Version V outside 3 to 18 | `version V is not <versions>` |
| `N` is outside 1 to 99 | `N tunes, and a multi file has 1 to 99` |
| 8 + 8N > F | `the entries of N tunes end past the file's F bytes` |
| Entry i has A + B > F | `tune i is at A for B bytes, and the file has F` |

**0.5 Writing.** First check the numbers, in the order of the table.
Then read each tune file (SPEC.md 3.3). Report the first error. Without
one, write the layout of 0.2.

| condition | reported as |
|---|---|
| M names for N tune files, M other than N | `M names for N tunes` |
| zero tune files | `no tunes: a multi file has one at least` |
| N tune files, N above 99 | `N tunes, and a multi file has 99 at most` |

---

## 1. The bound tune

**1.1** A *bound tune* is a tune file prepared for the player. In place
of the table it has a DTX image, with the same unit and, in DTX3, the
same copies flag (DTX, SPEC.md 2.4 to 2.8, abi.md 1). The rows that the
image unpacks to are equal to those of the tune file, byte for byte. The
effects byte stays the same, and so do versions 7 to 11. For a tune file
of version 12 to 18, the first row that applies is the bound version:

| Tune file | Bound version |
|---|---|
| Version 18 | 13 |
| Version 17 | 12 |
| Bit 6 of the effects byte set | 11 |
| Bit 5 set and bit 6 clear | 10 |
| Otherwise | 9 |

**Sources.** S of a bound tune is the number of DTX1 tables. If bit 7 of
the effects byte is set, the tune file counts copy from frame as its
last source, with an index entry of 0. The bound tune leaves out that
entry, so its S is one less. The numbers of the sources stay the same,
and copy from frame is S + 1, also for S = 0 (SPEC.md 3.1.7).

**Bytes 10 and 11.** In a tune file these bytes have the offset of the
name, or the word with flags. Clear them. Then set these flags of byte
10, in every bound version:

| Bit | Set when |
|---|---|
| 7 | Sync enabled, tune file versions 13 to 15, or 16 to 18 with bit 15 of the word at 10 set (SPEC.md 1.12) |
| 6 | Sync length columns present, version 15, or 16 to 18 with bit 14 of that word set |
| 5 | Nonempty claim list (SPEC.md 3.6) |
| 4 | Bar present, versions 16 to 18 with bit 13 of the word at 10 set (SPEC.md 1.13) |

Bit i of byte 11, for i from 0 to 3, is 1 if effect i needs the block
`buzzer0` to `buzzer3` of [LINKER.md](LINKER.md#effects-on-r13). The
other bits are 0. In a player with the block, init changes the code of
such an effect only.

**Claims.** After the source index comes the claim list. It is the one
of the tune file in versions 16 to 18, or one that a tool made for the
implicit timers, in any version (tools.md 4.8). A list without initial
claims and without entries is left out.

**Transformations.** If bit 5 of the effects byte is set, the
*transformation block* is copied without a change, bytes O to M - 1 of
the tune file. O is the long at offset 16 of that file. M is the largest
of O + 2 + 4T and every P + 2 + E (SPEC.md 3.4.2). The offsets inside
the block are relative to it, so only the offset in the header changes.

After the block, at its offset M - O, comes the *list* of the pages that
the tune needs. It is `YP`, a byte N (0 to 255), and then N entries of
three bytes, in the order of SPEC.md 3.4.4: the effect (0 to 3), the
form (0 to 2) and the transformation (1 to T). If a tune needs more than
255 pages, the list has 255 of them: the first ones, and at least one
page for each effect that needs one, since an effect without a page in
the list has no fallback pages (5.6). Without `YP` there is no list. A
reader that only uses the index skips it. In an SNDH file whose player
has a handler for each row of a [short loop](LINKER.md#short-loops), the
list does not have the pages for these loops.

**Cuts.** If bit 6 of the effects byte is set, the bound tune has the
*cut index* of the tune file, bytes Q to Q + 8U + 1 without a change. Q
is the long at offset 20 of that file, and U is the word at Q (SPEC.md
3.5.2).

**Pitch block.** Bound versions 12 and 13 have the pitch block of the
tune file (SPEC.md 3.7) with two changes. The word at offset 18 of the
block is the size of the block in bytes. The long at offset 20 is the
size of the state block for the table of this tune, rounded up to a
multiple of 4. The memory of the pitch sources comes after that state
block (1.6). The size in the format block of the image can be that of
another tune, because the tunes of a set or of a host player can share
one reader (3.5, 7).

**1.2 Layout.** Numbers after field names identify bound versions.

| Bound field | offset | bytes | what it is |
|---|---|---|---|
| Magic | 0 | 4 | `YMXB` |
| Version | 4 | 2 | `$0007`, `$0008`, `$0009`, `$000A`, `$000B`, `$000C`, `$000D` (1.1) |
| Rate | 6 | 2 | Original rate in Hz |
| Effects | 8 | 1 | Original effects byte |
| Sources | 9 | 1 | `S`, the number of source tables (1.1) |
| Flags | 10 | 1 | Bits 7 to 4 are the flags of the tune (1.1), and bits 3 to 0 are 0 |
| Effects on R13 | 11 | 1 | Bits 3 to 0 are the effects with the block `buzzer` (1.1), and bits 7 to 4 are 0 |
| State | 12 | 4 | Unsigned state size in bytes, from image format block +4. In versions 12 and 13 also the memory of the pitch sources (1.6). |
| Image | 16 | 4 | Signed image offset after DTX1 tables (1.3) or SNDH subtunes (3.1) |
| Table | 20 | 4 | Unsigned image-relative offset. Use format block +8 for one table, packager offset otherwise (1.4). |
| Index 7 to 9 | 24 | 4`S` | Sources 1 to `S`, one long each. Bits 30 to 0 are the offset of the DTX1 table from the start of the tune, and bit 31 marks a counted source (SPEC.md 3.1.6). Init reads the offset as a signed number, because a table in a resident bank (7.7) can be before the tune. |
| Map 10 | 24 | 4 | Signed transformation block offset after the image (1.3) or SNDH images (3.1) |
| Map 11 | 24 | 4 | As in 10 for effects bit 5, else 0 |
| Map 12 and 13 | 24 | 4 | As in 11 |
| Index 10 | 28 | 4`S` | As in 7 to 9 |
| Cuts 11 | 28 | 4 | Signed cut index offset after the source index (1.3) |
| Cuts 12 and 13 | 28 | 4 | As in 11 for effects bit 6, else 0 |
| Index 11 | 32 | 4`S` | As in 7 to 9 |
| Pitch 12 and 13 | 32 | 4 | Signed pitch block offset after the source index (1.3) |
| Index 12 | 36 | 4`S` | As in 7 to 9 |
| Reserved 13 | 36 | 4 | 0 |
| Index 13 | 40 | 4`S` | As in 7 to 9 |
| Claims | | | Claim list if byte 10 bit 5 is set (1.1) |
| Cut index | | | With effects bit 6 set (1.1) |
| Pitch block | | | Versions 12 and 13 only (1.1) |
| Source tables | | | Unchanged DTX1 tables 1 to `S` |
| Table image | | | Standalone only |
| Transformations | | | Standalone block and list in version 10, or in versions 11 to 13 with effects bit 5 set (1.1) |

Each part after the source index begins on a long, and so does each DTX1
table. The claims, the cuts and the pitch block stay with their subtune,
also where the source tables are shared (3.1). The player reads the cuts
at a start and a recut, and the claims at the end of a call. It reads
the scales and the pairs of the pitch block at init, and the detunes in
a row that sets the note.

The order of the parts follows from the reach of a tick, 32,767 bytes
(5.5). Ticks read sources, so these come before the image. A
transformation block comes after it, because a tick does not read the
block: frames copy what it needs into pages.

**1.3 Standalone.** A bound tune in a separate file has an image with
one table. Write the layout of 1.2 as follows. Bytes 6 to 11 are those
of the tune file, with the changes of 1.1.

1. Copy format fields +4 and +8 to 12 and 20. In versions 12 and 13
   round field 12 up to a multiple of 4 and add X of 1.6.
2. Start the index at I = 24 (7 to 9), 28 (10), 32 (11), 36 (12) or
   40 (13). Append any claims at I + 4S.
3. For effects bit 6 append the cut index and store its offset at 28.
4. For versions 12 and 13 append the pitch block and store its offset
   at 32.
5. Append DTX1 tables in order. Update offsets preserving bit 31.
6. Append the image and store its offset at 16.
7. If mapped, append the transformation block with list, store its
   offset at 24 and align the end to a long.

**The reader of one tune.** A DTX7 table with an N of 128 or less can
have a reader with a stride of 256 or one with a stride of 128 (SPEC.md
3.3.3), and their state blocks differ in size. A file that plays only
this tune has the reader with the smaller state block. If both are the
same size, the stride is 256. This applies to a standalone bound tune,
and to an SNDH file with one subtune (3.1). In a set, a host player and
a host tune (7) the stride is 256 for every N, because the tunes share a
reader or the workspace.

**1.4 A set.** Subtunes can share the code of an image if their tables
have the same *shape*: the variant, the unit `k`, the width `W`, the
number of columns `C` and the period multiple. These determine the
period, which is part of the code (DTX, SPEC.md 1, 2.4, abi.md 4). In
DTX7 the shape is only the variant, the unit and the width, because the
period is 32 rows for every number of columns (SPEC.md 3.3.3).

The size of the ring can differ, because each table has that number. In
DTX7 the stride is 256 for all of them (1.3). If any table of the group
uses copies, the reader is the one with copies (DTX, abi.md 5). Behind a
front, one group has all tables of the same variant, unit and width
(3.5). The groups are in the order of their first subtunes.

Make one image for each group, with its tables in the order of the
tunes. Field 20 of a tune is the offset of its table in the image. The
bound tunes are then written without the image and the transformation
block of 1.2. Their offsets, at 16 and 24, are 0 until 3.1 places these
parts.

**1.5 Init checks.** The init of the player (5.1) makes these checks in
this order. At the first that fails it returns -1. A buffered core also
checks the size of the ring (2.12). All checks come before the first
write to the MFP or to a vector, so after a -1 the timers of the host
are as they were.

1. Require `YMXB` and version `$0007` through `$0009`, or through
   `$000D` with lookup (2.1, SPEC.md 3.3.5).
2. Read image offset at 16 and effects at 8. Apply step 2 checks
   below. For byte 10 bit 7 use sync for R0 to R5 (SPEC.md 4.4.1).
   Read lengths from columns if bit 6 set, otherwise coarse bit 4
   (SPEC.md 1.12.2). Skip the last column for bit 4 (SPEC.md 1.13).
3. Reject image byte 19 below 3. Supported variants are DTX3 to DTX7
   (SPEC.md 3.3.3).
4. Read table offset at 20, then `R` at header bytes 4 to 7 and
   `RR` at 10 to 13 (DTX, SPEC.md 1).
5. Read S at 9 and the index. Read R and RR per source, rows from
   byte 16. Reject unreachable displacement reads (5.5). Effects
   bit 7 assigns S + 1 to frame values, initially 0 (SPEC.md 3.1.7).
   In versions 12 and 13 make the scales and the chains of 1.6.
6. With lookup in version 10 or mapped 11 to 13, require a tagged
   list with valid entries. If nonempty require even `a2` at or
   beyond the player's last byte with space for fallback (5.1, 5.6).
   Leave the area unchanged on failure. Otherwise fill pages.
7. For byte 10 bit 5 read the list after the index. Record initial
   claims, list end and first entry at or after RR for wrap (SPEC.md
   3.6, 4.5). Claim in SPEC.md 4.1 step 6 order.
8. Return 0.

**Step 2 checks.** These combinations are errors:

| Build | Condition |
|---|---|
| Without deferred starts | Bit 4 set |
| Without lookup, with `-carried` only | Bit 7 set (SPEC.md 3.1.7). A linked core does not have this check. |
| With lookup | Bit 5 set in versions 7 to 9 |
| With lookup | Bit 5 set in versions 11 to 13 and offset 24 contains 0 |
| With lookup | Bit 6 set in versions 7 to 10, or clear in version 11 |

The player does not read fields 6 and 12. They are for the host: field 6
is the rate of the clock (5.4), and field 12 is needed for the size of
the workspace (5.2). The player reads only bits 7 to 4 of field 10, and
only bits 3 to 0 of field 11.

**1.6 The workspace of the pitch sources.** In versions 12 and 13 the
host provides more memory than the state block of the image. Field 12 is
the size of that block, rounded up to a multiple of 4, plus X. X is the
sum of these parts, also rounded up to a multiple of 4. R is the number
of rows of a source, and w is 32, or 64 for target 34.

| Part | Bytes |
|---|---|
| The two scales (SPEC.md 3.7.2) | 2K for each, together rounded up to a multiple of 4 |
| Each source of a pair | The sum of the next table |
| Each pair in version 12 | 2wR + w + 42 |
| Each pair in version 13 | n(h + wR) + w + 66 |
| At the end | L, the bytes of the longest chain, once and again for each full 65,536 - L bytes of the parts above |

A pair has n chains (below). A chain has wR bytes, and in version 13
another h before them. These depend on the flags of the pair (SPEC.md
3.7.3). The last column has the bytes for a pair with a source of 32 rows
on targets 31 to 33, which are 2,122 in version 12.

| Bits set | n | h | Bytes for the pair |
|---|---:|---:|---:|
| None | 2 | w | 2,210 |
| 15 | 2 | 128 | 2,402 |
| 15 and 14 | 2 | 192 | 2,530 |
| 15, 14 and 13 | 3 | 192 | 3,746 |

In the next table the row before row 0 is row R - 1. A row *writes its
period* if it has another level than the row before. For target 34 each
row does, and in a source with one level row 0 does.

| Part of a source | Bytes |
|---|---|
| Fixed | 28 |
| Levels of the rows | R + 3, rounded up to even |
| Each row | 4, or 8 for target 34 |
| Each row that writes its period | 12 |
| Each row with another level than the row before | 4 |
| Each of the N levels (SPEC.md 3.7.3) | 8, or 6 if exactly one row writes its period |
| Each two levels in two rows that follow each other | 10, with 2 more for target 34, and 4 more if their numbers differ by 2 or more |
| Each 16 of these, and those left over | 22, with 2 more if their number is not 8 or 16 |

These are examples, with the pair in version 12:

| Source | Rows | Levels | Bytes for the source | Bytes for each pair |
|---|---|---|---|---|
| Four steps | 8 | 4 | 228 | 586 |
| A falling line | 16 | 16 | 650 | 1,098 |
| A sine | 32 | 13 | 820 | 2,122 |
| A sine | 64 | 15 | 1,080 | 4,170 |
| Target 34 | 4 | 4 | 240 | 618 |

Init makes these parts. A *chain* has a handler of w bytes for each row.
The handler writes the period of its row, aims the vector at the handler
of the next row and ends the interrupt (SPEC.md 5.1.4). A pair has two
chains, each at a multiple of w. A frame changes the periods in them
(SPEC.md 4.3.3):

- With a coarse bit of 1 it fills the chain that does not run, and then
  moves the vector to it.
- With a coarse bit of 0 it writes the low bytes of the periods into the
  chain that runs.

A handler writes only the low word of the vector, so a chain does not
cross a multiple of 65,536. The last part of X is needed for this.

With bit 15 of its flags set, the chains of a pair have more handlers
before those of the rows:

| Handler | Tick |
|---|---|
| Entry | Row F of the cut, after row L |
| Whole | The first row after a change of the cut or after a switch, with its complete period (SPEC.md 5.1.4) |
| End, only with bit 14 | Row L, where a deferred start makes its switch |

In a row with another cut the frame fills the chain that does not run,
as for a coarse bit of 1. In that chain row L aims the vector at the
entry handler. The frame then moves the vector to the whole handler.

A deferred start also fills a chain that does not run, and the switch
moves the vector there. Another deferred start can replace this one, and
then fills the next chain. So a pair needs a third chain if such a start
can be one of the pair that runs (bit 13).

---

## 2. The SNDH core

**2.1** An *SNDH core* is the player with the three entries of an SNDH
file (2.7 to 2.9). It runs at any even address. One source makes 96
cores: 64 combinations of six switches, and 32 of these also with
buffering. A tool finds a core by its name, and then checks its flags
word (2.3, 2.10). In a set there can be a front before the core (3.5).

- PC-relative reads are the default. `-abs` sets `YMXR_PCREL=0`.
- `-raster` enables the raster monitor (`YMXR_PERF=1`).
- `-lean` selects lean ticks (`YMXR_NEST=0`, `YMXR_AEOI=1`). A program
  can also have them without the flag (tools.md 13.1).

| Base core file | Flags word |
|---|---:|
| `YMXR_sndh.bin` | 4 |
| `YMXR_sndh-perf.bin` | 5 |
| `YMXR_sndh-lean.bin` | 6 |
| `YMXR_sndh-perf-lean.bin` | 7 |
| `YMXR_sndh-abs.bin` | 0 |
| `YMXR_sndh-perf-abs.bin` | 1 |
| `YMXR_sndh-lean-abs.bin` | 2 |
| `YMXR_sndh-perf-lean-abs.bin` | 3 |

The other cores have suffixes before `.bin`, in this order, and the flag
of each suffix is added to the word (2.3). The eight base cores become
16 with deferral, 32 with lookup and 64 with callbacks. The 32 without
lean ticks also have a buffered variant.

| Suffix | Flag | Feature |
|---|---:|---|
| `-defer` | 8 | Deferred start |
| `-map` | 16 | Lookup, cuts, copy from frame and pitch targets |
| `-cb` | 64 | Callbacks (2.11) |
| `-buf` | 128 | Ring (2.12) |

The next table has how many bytes a core is larger than the one without
its last suffix. The last column is how much of the reach is lost to the
four bytes after each handler of a lookup core. A dash is a figure that
is not listed.

| Core file | Flags | Extra bytes | Reach lost in bytes |
|---|---:|---:|---:|
| `YMXR_sndh-defer.bin` | 12 | 3,076 | - |
| `YMXR_sndh-map.bin` | 20 | 24,630 | - |
| `YMXR_sndh-defer-map.bin` | 28 | - | - |
| `YMXR_sndh-cb.bin` | 68 | 900 | - |
| `YMXR_sndh-map-cb.bin` | 84 | 1,416 | 1,046 |
| `YMXR_sndh-buf.bin` | 132 | 3,804 | - |
| `YMXR_sndh-defer-map-buf.bin` | - | 2,746 | - |
| `YMXR_sndh-perf-abs-defer-map-cb-buf.bin` | 217 | - | - |

In a core without callbacks every handler ends in `rte`, and init does
not look for callbacks in `d1.l` and `d2.l`. A buffered core still reads
them for its ring (2.7). A buffered core is linked for the set, unless
`-carried` selects the complete one (LINKER.md).

**Lookup layout.** Field 26 is the offset of the first handler. The code
for frames comes before it, and in a buffered core also the installers
for slots. After it come only handlers, those of a sync first, with
installers and padding. A lookup handler reads a page through a
displacement of which it changes one byte. That displacement must
therefore be at the offset of its effect, modulo 256. With deferral
there is a second copy of all handlers other than those of a sync, a
multiple of 256 bytes after the first. The pages and the fallbacks come
after the core (3.1, 5.6).

Every core can use a claim list (1.5 step 7, SPEC.md 4.1.1). It claims
implicit timers at init and releases them at the stop. It saves an
explicit timer at its claim, and restores it where the list has a
restore, or at the stop (2.7, 2.8, 5.3).

Release 0.26.0 had 32 more cores, with `-lazy` before `.bin` and bit 5
of the flags set. Since 0.27.0 the option `-lazy` adds entries to the
claim list (tools.md 4.8), and bit 5 is 0.

**Core selection.** The core has the features that the caller selected.
It also has deferral if any subtune has bit 4 of the effects byte, and
lookup if any has bit 5, 6 or 7 or is of version 12 or 13. To choose how
ticks read, measure from the first handler, the core start plus field 26
(0 without lookup or ring), to the end of the bound tunes and sources. Up
to 32,767 bytes use PC-relative reads. If a set of two subtunes or more
is longer, write a room (3.5). For one subtune, or if the room would be
out of reach too, use absolute reads (5.5). If the caller selected one
of the two, use that one, and report an error if the reach is too short
(2.10).

**2.2 Layout.** The offsets are from the start of the core.

| Core field | offset | bytes | what it is |
|---|---|---|---|
| Init | 0 | 4 | `bra.w` to init (2.7) from SNDH entry triple |
| Exit | 4 | 4 | `bra.w` to exit (2.8) |
| Play | 8 | 4 | `bra.w` to play (2.9) |
| Magic | 12 | 4 | `YMXS` |
| Version | 16 | 2 | 1 |
| Maximum version | 18 | 2 | 9 by default, 13 with lookup (2.1) |
| `YMXR_FIXED` | 20 | 2 | Bytes before the state block (table below) |
| Flags | 22 | 2 | See 2.3 |
| State | 24 | 2 | State byte offset (2.4) |
| Handlers | 26 | 2 | Unsigned reach origin for sources and pages (2.1, 5.6). First handler offset with lookup or buffering, else 0. |
| Subtunes | 28 | 4 | Subtune table offset (2.5) |
| Workspace | 32 | 4 | Workspace offset (2.6) |
| Pages | 36 | 4 | Lookup page offset (3.1), 0 for all lists empty. Lookup only. |
| Frame | 36 | 2 | Buffered `FRAME_MAX` without lookup (2.12) |
| Frame with lookup | 40 | 2 | Buffered `FRAME_MAX` with lookup (2.12) |

In an assembled core the offsets of the subtunes, the workspace and the
pages are 0, and the tool that writes the file fills them in. The next
table has the sizes of the workspace in bytes. A row is for both ways to
read, unless the next row is for absolute reads. The raster monitor does
not change these sizes. In a linked core field 20 is lower, because its
workspace only has room for the subtunes ([the
workspace](LINKER.md#the-workspace)).

| Switches | Fixed | Buffered fixed | Buffered `FRAME_MAX` |
|---|---:|---:|---:|
| Base | 2,196 | 3,616 | 602 |
| Defer | 2,372 | 2,972 | 272 |
| Map | 2,344 | 4,892 | 1,126 |
| Map, absolute | 2,344 | 5,036 | 1,198 |
| Defer and map | 2,520 | 3,120 | 272 |
| Defer and map, absolute | 2,520 | 3,120 | 272 |
| Monitor increment | 0 | 0 | 0 |

The *descriptor* is bytes 12 to 35, or to 39 with lookup. In a buffered
core it ends at 37, or at 41 with lookup. The offsets that the tool
fills in are even, and are from the start of the core.

**2.3 Core flags.** Each flag is a switch of the build. For the cost of
each see [the cycle counts](performance.md), and for the duties of a
host 5.2. If a tune needs Defer or Map and the core does not have it,
init returns -1 (1.5).

| Core flag | Bit | Build and behaviour | Host requirement |
|---|---|---|---|
| Monitor | 0 | `YMXR_PERF=1`. Tick handlers change the background colour. | Mark individual ticks. |
| Lean | 1 | `YMXR_AEOI=1` requires `YMXR_NEST=0`. Ticks retain entry level. Init clears MFP vector bit 3 for automatic end of interrupt. Stop restores it. | Leave the vector register to the player. If an MFP handler lowers the level, every timer can interrupt it, also the one that it handles (5.2). |
| PC-relative | 2 | `YMXR_PCREL=1` (default). Signed word displacement from the read instruction saves 12 cycles for each column on a step or a loop. | Bound tunes and sources end within 32,767 bytes of core start plus field 26 (2.1, 2.10, 5.5). |
| Defer | 3 | `YMXR_DEFER=1`. Frame arms the start. The tick reading the last row of the current cut performs it (SPEC.md 4.8). | Required for effects bit 4. |
| Map | 4 | `YMXR_MAP=1`. Reads bound versions through 13. Lookup ticks write transformed entries. Supports starts under cuts, recuts, copy from frame and pitch targets (SPEC.md 1.10, 1.11, 3.1.7, 1.14). | Required for effects bits 5, 6 or 7 (tune versions 10, 11 and 12 onward), and for pitch targets (tune versions 17 and 18). |
| Lazy | 5 | Clear since 0.27.0. In [0.26.0](history/lazy.md) `YMXR_LAZY=1` saved vector, control, enable and mask one call before first use and restored them at stop. | Leave each timer unchanged from claim to exit. |
| Callbacks | 6 | `YMXR_CALLBACKS=1`. Init reads callbacks (2.7). Handler paths reserve four bytes after `rte` (2.11). | Callbacks preserve modified registers and end in `rte`. |
| Ring | 7 | `YMXR_BUFFERED=1`. Init returns the address of advance in `a0` if the host passes the signatures (2.7). Advance prepares slots. Play executes one slot (2.12). | If supplied, reserve header and ring from init to exit. Call advance outside play, and init and exit outside advance (2.12). |
| Front | 8 | Set in the descriptor of a front, clear in the core after it (3.5). | None. |

**2.4 State byte.** Field 24 is the offset of this byte. Bit 0 is 1
while a subtune plays, from step 8 of init to step 1 of exit. Play sets
bit 1 when the player returns -1, at the end of a tune (SPEC.md 4).
Since play preserves all registers, a host tests this bit to find the
end of a tune. Bits 7 to 2 are 0.

**2.5 Subtune table.** Field 28 is its offset. It is a word N, and then
N unsigned longs, the offsets of bound tunes 1 to N from the start of
the core (3.1).

**2.6 Workspace.** It begins at align(core address + field 32), with
the bytes of field 20. Then comes the memory of field 12 of the bound tune:
the state block of the image, and in versions 12 and 13 the parts of 1.6.
The file ends with align(field 20 + the largest field 12) + 2 zero bytes
for it. The 2 extra bytes are needed because the file can be loaded at
any even address, and the workspace must be on a long (3.1).

**2.7 Init.** `d0.w` is the subtune s. Init preserves all registers,
except `a0` in a buffered core (step 8). A host that has more to pass
puts `YMXR` ($594D5852) in both `d1.l` and `d2.l`. A core with callbacks
then reads the addresses for Timers A to D from `a0` to `a3` (2.11), and
a buffered core the address of a ring header from `a4` (2.12). Init does
the following:

1. If state bit 0 is set, perform exit steps 1 to 4 (2.8).
2. At level 7 save four timer vectors, TACR, TBCR, TCDCR, IERA,
   IERB, IMRA and IMRB. Save vector $60 and install `rte` there.
3. Replace s outside 1 to N with 1. Add entry s to core address for the
   bound tune. If the tune has effect 1, find the count of Timer D
   (below).
4. Locate workspace (2.6).
5. For callbacks use the timer's address if both signatures match
   and byte 8 marks the effect. Otherwise use -1. Effects 0 to 3
   correspond to A, D, B, C.
6. Call player init with tune in `a0` and workspace in `a1` (5.1).
   Patch callback exits (2.11). On -1 restore vector $60 and
   return with state byte 0.
7. Convert bound byte 8 bits 0 to 3 to timer order. Clear explicit
   timers to form the claims byte (1.1, SPEC.md 3.6). The player
   saves explicit timers at claim (5.3).
8. Set state byte to 1. If both signatures match, a buffered core
   returns the address of advance in `a0` (2.12).

Note: vector $60 is needed because a timer can interrupt while init or
exit switches it off. If the pending, enable or mask bit is cleared
after the MFP has made its request, the 68000 can already be
acknowledging it, also at level 7. The MFP then has no vector to supply,
and the 68000 processes exception 24, the spurious interrupt, at $60.

**The count of Timer D (step 3).** Under TOS this timer is the clock of
the serial port. A read of the data register of a timer returns the
current count, and not the value that was written. Init therefore reads
$FFFFFA25 until 32 × n reads in a row return at most n. Here n is the
largest value so far, with 256 for a 0. Then n is the count. At 9,600
baud, where the count is 2, this is about 2,200 cycles, and at 110 baud,
where it is 175, about 184,000 ([playback
costs](performance.md#the-count-of-timer-d-at-init)). If the timer is
stopped, init reads the count once.

**2.8 Exit.** Exit preserves all registers. If bit 0 of the state byte
is 0 it returns at once.

1. Clear state byte.
2. Call player stop with workspace in `a0` (2.7 step 4, 5.1).
3. At level 7 restore vector $60 from init step 2.
4. At level 7 restore timers in the claims byte in A, B, C, D order.
   Write the count that init found to the data register of Timer D, and
   192 to that of Timer C if its saved prescaler is 64. Restore vector
   and control nibble, preserving the other nibble. Clear pending.
   Reinstate saved IER and IMR bits that were set. Player stop cleared
   both (5.3).

Step 4 leaves the other timers as they are. A prescaler of 64 and a
count of 192 are the 200 Hz clock of TOS. The core does not restore the
count of Timer A or B, nor another count of Timer C. To have the same
rate again, the host must write that count. For an explicit timer it can
put the count in the workspace after init (5.2). The stop restores only
the explicit timers that the tune still has.

**2.9 Play.** Play preserves all registers. If bit 0 of the state byte
is 0 it returns at once.

1. Write $DF to ISRB to clear only Timer C's in-service bit 5
   (SPEC.md 2.3.2). If the tune uses effect 3, write $FF, which leaves
   every bit. A lean core always writes $DF.
2. Call player play with workspace in `a0` (5.1). On -1 set state
   bit 1. Buffered cores execute one slot (2.12).

Note: if the host calls play from a handler of Timer C, that timer is
still in service, and the MFP delays Timer D and everything below it.
Step 1 ends that, so that their ticks can interrupt play if the handler
has lowered the interrupt level to 5 (5.2). The host can clear bit 5
again afterwards, without harm. In a call from the VBL the bit is
already 0.

Effect 3 uses Timer C, so with such a tune the host calls play from
another handler. A handler of Timer A or B can have interrupted a tick
of Timer C, and that tick still needs its bit.

<a id="core-errors"></a>

**2.10 Core errors.** A tool that writes an SNDH file checks the core
first, and reports the first condition that is true. F is the flags word
at 22.

| Condition | Message |
|---|---|
| Under 36 bytes, or bytes 12 to 15 differ from `YMXS` | `not an SNDH core: no YMXS at 12` |
| Descriptor V at 16 differs from 1 | `the core's descriptor is version V, and this writes 1` |
| Version V at 18 below required bound version W | `the core reads bound tunes to version V, and this binds at W` |

For the first flag that is missing, the message begins with
`the core's flags at 22 read F, and `.

| Required by | Missing bit | Message suffix |
|---|---|---|
| Raster monitor | 0 | `the raster monitor asked for needs bit 0 set` |
| Lean tick | 1 | `the lean tick asked for needs bit 1 set` |
| PC-relative reads | 2 | `the row read through the program counter asked for needs bit 2 set` |
| Any subtune with effects bit 4 | 3 | `a subtune that defers a start needs bit 3 set` |
| Any subtune with effects bit 5, 6 or 7, or of version 12 or 13 | 4 | `a subtune that maps a value, cuts a source, copies from frame or uses a pitch target needs bit 4 set` |
| Callbacks | 6 | `the callbacks asked for need bit 6 set` |
| Buffered play | 7 | `the ring asked for needs bit 7 set` |

Then the reach is checked. Here F is field 26. For PC-relative reads, B
is the number of bytes from the core start + F to the end of the bound
tunes and sources (5.5). The first two messages are only for a file
where a room is out of reach too (3.5). For lookup, B is measured to the
end of the smallest page area of each subtune, with its tables and the
fallback of each effect (5.6).

| B exceeds 32,767 | Message |
|---|---|
| PC-relative, F = 0 | `the tunes end B bytes past the core's first byte, and a tick that reads a row through the program counter reaches 32767` |
| PC-relative, F > 0 | `the tunes end B bytes past the core's first handler, at F, and a tick that reads a row through the program counter reaches 32767` |
| Lookup | `the page area ends B bytes past the core's first handler, at F, and a tick's page read reaches 32767` |

**2.11 Callbacks.** A host can have a routine of its program called at
every tick of a timer. A core with bit 6 of the flags (2.3) has four
free bytes after the `rte` of each path of a handler. For a timer that
the tune uses, and for which the host passed an address, init (2.7) puts
a `jmp (xxx).l` to that address in place of each `rte`. The handler
keeps its `rte` if the address is negative (pass -1), if the tune does
not use the timer, or if `YMXR` is not in both `d1.l` and `d2.l`.

The routine is entered after the end of interrupt, at the interrupt
level that the handler ends with. The data and address registers are
those from before the tick. The routine must preserve all registers and
end with `rte`. A tick costs 12 cycles more for the jump, plus the time
of the routine.

Note: a handler that lowered the interrupt level enters the routine at
level 5, where any timer can interrupt it.

**2.12 Buffered cores.** A core with bit 7 of the flags (2.3) prepares
frames before they are played. The routine *advance* does this, and the
result goes in a *slot*. In each frame play uses one slot. Init makes
the initial claims (5.3), and begins with an empty ring. There are two
kinds of slot:

- **Without bit 3, Defer**, the slot is a *slot of code*. Advance reads
  the next row, does the work of the frame procedure (SPEC.md 4), and
  calculates what the ticks will have done by then. The slot has values
  for the registers, and 68000 code for all other writes.
- **With bit 3**, it is a *slot of a row*. Advance reads the next row
  and copies it into the slot, together with the values for the
  registers. For each effect that defers a start in this row, it also
  writes an *event*: the address of the routine for this start, and the
  values that depend only on the row. Play does the rest of the frame
  procedure, and reads the timers itself.

Advance does not write to the chip, the MFP, the vectors or the
handlers. It writes only to the workspace, and to memory that a tick
will not read before the frame that switches to it.

The slots form a *ring of slots*. For more than two slots a host
provides the memory for it, with a header of 24 bytes. Both must be at
even addresses, and are reserved from init to exit.

| offset | bytes | field of the header |
|---|---|---|
| 0 | 4 | Ring start address |
| 4 | 4 | Ring size B in bytes, at least 2 × S |
| 8 | 2 | Read index, offset of next slot to play |
| 10 | 2 | Write index, offset of next slot to fill |
| 12 | 1 | Busy, -1 during advance, 0 otherwise |
| 13 | 3 | 0 |
| 16 | 4 | L, whole MFP cycles between play calls |
| 20 | 2 | Fraction of L in units of 1/65,536 MFP cycle |
| 22 | 2 | G in MFP cycles (limits below) |

Before init the host writes the address, B, both parts of L, and G. An L
of 0 means L0 = 2,457,600 MFP cycles / rate of the tune. With a G of 0
there are no tests for events near the start of a frame (see below).
Init clears bytes 8 to 15. A core with slots of a row does not read L
and G.

For each subtune, init calculates the size S of the largest slot from
bytes 8 and 10 of the bound tune (1.1) and from G. Slot i begins at i ×
S, and the ring has floor(min(B, 32,766) / S) slots. With fewer than
two, init returns -1 (2.7 step 6). If the host does not supply a ring,
the core uses two slots of S bytes in its workspace, with L0 and a G of
0. A whole core has 2 × `FRAME_MAX` bytes for them, and a linked one two
slots of the largest S of its subtunes.

A slot of a row is 272 bytes for every subtune. For a slot of code S is
calculated like this. Begin with the 40 bytes of the frame. For each
effect that the tune uses, bits 0 to 3 of byte 8, add its longest
path, from row i of the second table. i is bits 6 to 4 of byte 8, plus 8
if bit 7 of byte 10 is set. Then apply the other rows of the first table
in order.

| Slot component | Bytes | Operation |
|---|---:|---|
| Frame | 40 | Start |
| Sync | 78 | Add for byte 10 bit 7 |
| Claims | 52 | Add for byte 10 bit 5 |
| Copy from frame | 244 | Add for byte 8 bit 7 with lookup |
| Near event | 48 | Add if G is nonzero |
| End | 42 | Raise S to at least this size |

The lengths depend on how ticks read only with lookup, where absolute
reads have a separate column. Callbacks and the raster monitor do not
change them.

| i | without the lookup | the lookup | the lookup, absolute |
|---|---|---|---|
| 0 | 86 | 98 | 104 |
| 1 | 86 | 98 | 104 |
| 2 | 86 | 98 | 104 |
| 3 | 86 | 98 | 104 |
| 4 | 86 | 156 | 174 |
| 5 | 86 | 156 | 174 |
| 6 | 86 | 156 | 174 |
| 7 | 86 | 156 | 174 |
| 8 | 96 | 108 | 114 |
| 9 | 96 | 108 | 114 |
| 10 | 96 | 108 | 114 |
| 11 | 96 | 108 | 114 |
| 12 | 96 | 166 | 184 |
| 13 | 96 | 166 | 184 |
| 14 | 96 | 166 | 184 |
| 15 | 96 | 166 | 184 |

`FRAME_MAX` is the largest S that a core can need, at offset 36 of the
descriptor, or 40 with lookup (2.2). It is 272 for slots of a row. For
slots of code it is the S for four effects with row 15, a sync, claims,
a G other than 0 and, with lookup, copy from frame.

| offset | bytes | field of the slot |
|---|---|---|
| 0 | 4 | Register block address (slot + 4), 0 for the end slot |
| 4 | 2 | 56 |
| 6 | 2 | -6 × n for n register words, at most 14 |
| 8 | 28 | n words (high byte register, low byte value), space for 14 |
| 36 | 2 | Next slot index, 0 in last slot |
| 38 | | Slot of code: frame code ending in `jmp (a5)` |
| 38 | 54 | Slot of a row: the row, in the order of the packed table |
| 92 | 112 | Slot of a row: an event of 28 bytes for each effect |
| 204 | 40 | Slot of a row: the data of the syncs, if the tune syncs a voice |
| 244 | 28 | Slot of a row: a copy of the n words, if the tune syncs a voice or copies from frame |

Init writes bytes 0 to 7 and the word at 36. When play enters the code
of a slot, `a0` is the workspace, `a3` the slot, `a4` the base of the
player routines, and `a5` the return address.

If the two indexes are equal the ring is empty. A ring of k slots is
therefore full with k - 1 frames, since with one more the indexes would
be equal again. Each index is changed by a single write of a word, so
that an interrupt never sees a half-written one.

**Advance.** Call it once in each pass of the main loop. `d0.w` is the
largest number of frames to prepare, or 0 to fill the ring. `d0.l`
returns how many it prepared, and all other registers are preserved. If
bit 0 of the state byte is 0 it returns 0. If the ring is full, as it is
in most calls, it saves only two registers and returns. No instruction
on that path is longer than 16 cycles, so a tick waits for 16 cycles at
most. The busy byte is -1 while it runs. For each frame it does the
following:

1. Stop if full. With slots of code, stop also if the row sets the note
   with a coarse bit of 1, while a frame in the ring moves the same
   effect to another chain (1.6).
2. After the last nonrepeating row append one end slot (block
   address 0, code returning -1 from play). Advance write index
   and stop.
3. Prepare the next row. Store chip writes in the register block. In a
   slot of code, encode MFP, vector, handler and page writes as code.
   For claim entries append a block write call then entry calls in
   order (5.3, SPEC.md 4.2). In a slot of a row, copy the row. In a tune
   that syncs a voice, also store the frame values of the three voices
   after this row, their sync lengths, and the voices to sync. In such a
   tune, and in one that copies from frame, store a copy of the register
   block. If the block differs from that copy, play writes its words back
   into the row, and reads the voices from the row again. A change by a
   host then applies to the frame of that slot.
4. Advance write index.

**Init and exit during advance.** An interrupt must not call init or
exit while the busy byte is -1, because advance then goes on with the
old tune in the workspace and the ring of the new one. Call both from
the main loop, or from an interrupt that has read 0 in the busy byte.
After a call from an interrupt, the old file, header and ring are
reserved until advance has returned.

**Play.** If the ring is empty, there are two cases. If advance is
running, play interrupted it, and returns without a change to the chip
or the timers. Otherwise it first prepares one frame.

With a slot of a row, play does the steps of the effects for the row, as
a core without buffering does, and then writes the register block. With
a slot of code, it executes the code, and writes the register block,
unless that code already did. Copy from frame sets the frame values
before the first register is written (SPEC.md 4.4). After that the read
index goes to the next slot. At the end slot it stays, and play returns
-1 (2.9). Exit empties the ring and restores the claimed timers (5.3).

**Live timer reads.** The rest of this section, up to the note at its
end, is about slots of code. Some values are only known when the frame
plays, and the code of the slot then reads them: the place at a start,
the half of a square, the select of the other timer in a shared
register, and at a recut whether the timer is counting. Only values that
this frame needs are read.

**Predicted ticks.** What later frames need is calculated ahead: the
select of each timer, and the handler that runs. For a source that plays
once and a source under a cut, advance also calculates when the next tick
comes. It counts L for each frame, from the start or the last change of
the timer.

A play call can come up to G MFP cycles early or late. If the end of a
source that plays once is that close to the predicted start of a frame,
it is not certain which comes first. The slot of that frame then has a
test. If the source has not ended yet, play ends it, up to G cycles
early.

To do this, play runs the ticks up to the end, floor(G / T) + 1 of
them if the calls are exactly L apart. T is the prescaler times the
count, in MFP cycles. There is a limit to their number. One tick above
it, the writes to the timer are left out. Above that, the end is left to
a later tick of the timer.

| Event limit | Value |
|---|---:|
| Maximum ticks | 31 |
| First excess tick | 32 |
| G range (MFP cycles) | 0 to 32,767 |
| G upper bound, exclusive (multiples of shortest T) | 31 |
| G for effects (4.11), any T | 102 |
| G for sync (4.11) | 506 |
| Minimum T for sync G | 17 |
| T below that limit | 16 |
| 68000 cycles at that T | 52 |
| Interrupt entry and `rte` (68000 cycles) | 64 |

With a shorter T, a core without buffering loses ticks too.

To replace the value of a register, change its byte in the block of the
next slot before play
([example](buffered.md#the-register-block-of-the-next-frame)). In a
frame whose row restarts the envelope with a timer (SPEC.md 4.3 step 8),
play writes R11 to R13 before the block, and leaves out words for them
in it. A slot of code has the three values in the last three of the 14
places of the block, so a host adds words there only for R0 to R10.

Note: a buffered core changes the timers earlier in the frame than a
core without buffering. A tick that comes between these two moments is
therefore before the start in one core and after it in the other. The
writes of the frames are the same in both. A write of a tick can come
one frame earlier or later.

**2.13 The hardware of the host.** The player and the core write only
these registers:

| Chip | Registers |
|---|---|
| YM2149 | 0 to 13. Bits 6 and 7 of register 7 are always 1, for two output ports. |
| MFP | The data and control registers of the timers of the tune, and the bits of these timers in the enable, pending, in-service and mask registers. |
| MFP | The in-service bit of Timer C, at each call of play (2.9). |
| MFP | The vector register, with lean ticks (5.2). |
| Shifter | The background colour, with the core flag Monitor (2.3). |

The ports of the YM2149 are its registers 14 and 15. They have the lines
of the floppy drives, the serial port and the printer, and keep their
values. The player leaves the DMA chip, the floppy controller, the
serial port of the MFP and the ACIAs to the host. Two timers also have a
task under TOS:

- **Timer D is the clock of the serial port.** While a tune has this
  timer, the port has another speed. A host that receives or sends bytes
  during a tune therefore needs a tune without effect 1. That is the
  effect of the second digidrum or square of a YM dump. After exit, and
  after each restore of the timer, the port has its speed again.
- **Timer C is the 200 Hz clock.** TOS 2.05 and 2.06 also read its count
  at each access to the floppy controller, and wait until it changes. A
  host that loads files through TOS during a tune therefore needs a tune
  without effect 3.

A tick can come between two instructions of the host, and it selects
another register of the YM2149. A host that selects a drive therefore
does that at level 7, as TOS does: it selects register 14, reads it and
writes it.

---

## 3. The SNDH file

**3.1 Layout.** T is the number of bytes of the tags, from `SNDH` at 12
to the end of `HDNS`, and E = even(12 + T). If all subtunes have the
same rate, the core begins at H = E. With mixed rates it comes after the
clock code, which begins at E (3.4). L is the number of bytes of the
core, and N the number of subtunes. All padding is zero bytes.

| File offset | Part |
|---|---|
| 0, 4, 8 | Three `bra.w` instructions ($6000, displacement E - 2) to matching core or clock entries |
| 12 | Tag block (3.2) |
| 12 + T | One pad byte if odd |
| E | Mixed-rate clock only (3.4) |

The other offsets are from H. Each shared table, image and
transformation block begins on a long, and each bound tune at an even
offset (5.1). This is the layout without a front. For a set with one,
see 3.5.

| Core offset | Part |
|---|---|
| 0 | Core (2). Patch fields 28 and 32 with U and W. For lookup with A > 0 set field 36 to even(L). |
| even(L) | Page area, A zero bytes |
| U = even(even(L) + A) | Subtune table, word `N` then `N` long offsets (2.5) |
| U + 2 + 4`N` | First bound tune (1.4). Start each subsequent tune at even(previous end). Patch field 16 with image offset minus tune offset. |
| After bound tunes | Shared source tables, if any |
| After sources | Images in group order (1.4) |
| After images | Transformation blocks, if any |
| W = even(end of last list or, without blocks, last image) | Workspace, align(field 20 + the largest field 12 of a bound tune) + 2 zero bytes (2.6) |

**Source sharing.** If two subtunes have a DTX1 table with the same
bytes, all source tables of the set go in a pool after the bound tunes.
The pool has each different table once, in the order of first use. A
bound tune then ends after its index, claims, cuts and pitch block. In
the index, bits 30 to 0 are the offset of the table from the start of
the tune, and bit 31 stays as it was. If no table is shared, each tune
has its tables inside (1.2).

**Transformations.** If all subtunes with transformations have the same
block, it is written once, without a change. Otherwise the blocks are
combined, so that a transformation that several of them have is written
once. Every index and every transformation is on a long.

1. Write distinct indexes in first-use order.
2. Visit indexes in order. Write transformations on first reference.
   Immediately follow each index's last new transformation with its
   list. If all are shared, duplicate the shortest before the list
   (ties in index order).
3. Store index-relative transformation offsets. At subtune field 24
   write the subtune-relative index offset.

Step 2 is needed because init finds the list at offset M - O from the
index, directly after the last transformation of that index (1.1, 1.5
step 6). Frames use the index as before, so sharing does not change the
cost of a frame or a tick.

**Page area and reach.** A is the size of the page area, the largest
that a subtune of the set needs (5.6). It is 0 without lookup, or if no
subtune has pages in its list. Init fills it from the start: first a
table of T bytes for each effect and form in the list, where T is the
number of transformations, and then the pages and the fallbacks of each
effect. The offset of a page must match that of the handler, modulo 256.

The pages and the sources must both be within 32,767 bytes of the first
handler (5.5). After the core that leaves 32,767 - even(L) + field 26
bytes. If the pages and the subtunes need more, use absolute reads.

**3.2 Tags.** They are written in the order of the table. A text has
only the bytes $20 to $7E, and a zero byte ends it. Letters with an
accent are written without it, and other characters are left out
(tools.md 12.1). The test for a blank or empty text is made after that.
There is one tag for the clock, `TC` or `!V` (5.4). `FLAG` has the
timers that any subtune claims. A reader must also accept files from
before 0.4.15, which do not have `TIME`. There `HDNS` follows `FRMS` or
`!#SN` (6.4).

| Tag or padding | Payload |
|---|---|
| `SNDH` | None |
| `TITL` | Title text. Default to `(untitled)` for blank text. |
| `COMM` | Composer text. Omit tag for absent or blank composer. |
| `CONV` | Converter text. Default to `YMXR (ym-to-ymxr)` for absent or blank text. |
| `##` | N as two decimal digits (01 to 99), then zero |
| `TC` | Timer C callback rate in decimal Hz, then zero |
| `!V` | VBL set rate in decimal Hz, then zero |
| `FLAG` | Text with a tilde ($7E), claimed timer letters `a` to `d` in order, then `y` |
| Padding | One zero byte if offset odd |
| `FRMS` | N longs. For a single pass use R when rates match, else round up R × callback rate / subtune rate. Use 0 for repeats. |
| `!#SN` (N > 1) | N word offsets from tag start, then N names as text. First offset = 4 + 2N. Default to `(untitled)` for a blank name. |
| Padding | One zero byte if offset odd |
| `TIME` | N words. For a single pass round up R / subtune rate and cap at 65,535. Use 0 for repeats. |
| `HDNS` | None |

A title, composer or writer on the command line comes first (tools.md
7.5, 12.1). Without one, the title is the first name, or `(untitled)` if
that is blank. Where the names come from depends on the input:

- For a multi file, use its names (0.3).
- For a tune file that is named on the command line, use the name in the
  file (SPEC.md 3.3). If that is empty, use the name of the file without
  its extension. A single tune from standard input has an empty name,
  also if the file has one.
- For a YMXS file, remove the characters below a space from each title,
  and then the spaces around it. Use `(untitled)` for an empty result.
  `COMM` is the author of the first tune, or its composer for a blank
  author, and `CONV` is its writer, each without the spaces around it and
  only if it is not blank.

**3.3 Writing.** The input is a core and N tune files. Follow these
steps:

1. Check the core (2.10).
2. Check the first three conditions below in order.
3. Read subtunes 1 to N (SPEC.md 3.3). Prefix errors with `subtune i: `.
   Reject rate 0.
4. Bind the set (1.4).
5. Write tags (3.2). Default to `TC` regardless of the raster monitor.
   Multiple subtunes with any rate other than 50 Hz require Timer C,
   except in a file for a program (4.15). Otherwise a Timer C claim
   selects `!V` unless the caller explicitly selected Timer C (an error,
   below).
6. Lay out the file (3.1). Check branch reach last.

| Condition | Report |
|---|---|
| N = 0 | `no tune files: an SNDH file has one subtune at least` |
| N > 99 | Report N and the two-digit `##` limit of 99. |
| Name count differs | `N names for M subtunes` |
| Rate 0 | `subtune i plays at 0 Hz: an SNDH file records a rate of 1 Hz or more` |
| Multiple subtunes, any non-50 Hz, C claimed, and the file is not for a program (4.15) | `a set with a non-50 Hz subtune needs Timer C for playback and a subtune claims it for an effect` |
| Multiple subtunes, any non-50 Hz, and `-vbl` | `-vbl requires every subtune in a set to play at 50 Hz` |
| `-tc`, and a subtune claims Timer C | `the set claims Timer C and the clock asked for is Timer C: the player's handler has that timer` |
| Mixed rates, any above 400 Hz | `mixed-rate subtunes need rates at or below 400 Hz` |
| Callbacks exceed unsigned long | `subtune i exceeds the FRMS callback count` |
| E - 2 > 32,767 | `the tag block is B bytes, and a bra.w reaches 32767` |
| Otherwise E - 2 + F > 32,767 without clock code (3.4), with F the bytes of the front (3.5) | `the play entry branches B bytes, over the tag block and the front, and a bra.w reaches 32767` |

**3.4 Mixed rates.** The subtunes of a set can have different rates. The
file then has one *callback rate*, at which a host calls it, and *clock
code* that calls the core at the rate of the subtune. The callback rate
is the lowest common multiple of the rates, up to 400 Hz, that Timer C
can count exactly (4.10). If there is none it is 200 Hz where every rate
is 200 Hz or less, and otherwise 400 Hz. For 50 and 60 Hz it is 300 Hz,
so the tag is `TC300`. The bound tunes keep their rates.

The clock code is for a host with one clock for all subtunes. A program
(4) calls the core itself, and has a clock for each subtune (4.15).

The clock code begins at E, with the same three `bra.w` entries as a
core, so a host calls it in the same way (5.4). At E + 12 it has `YMXC`,
at E + 16 the offset of the core from E, and at E + 18 the callback
rate, both words. The byte at H - 2 is a mark: it is set if the last
callback called play of the core.

- Init sets the phase to 0, reads the rate of the subtune, and calls
  init of the core.
- Exit calls exit of the core.
- Play adds the rate of the subtune to the phase. If the phase is then
  at least the callback rate, it subtracts that rate, sets the mark, and
  calls play of the core once. Otherwise it clears the mark.

**3.5 The front of a set.** The *front* is 250 bytes of code before the
core (`YMXR_set.bin`). Its init prepares the subtune that will play.
Play goes directly to the core, and so costs the same as without a
front. A set of two subtunes or more has a front in these two cases:

| Case | Contents | Init |
|---|---|---|
| Two images or more differ in their period alone (1.4) | One image for them | Writes the period of the subtune into the format block of its image |
| PC-relative reads, and the bound tunes end past the reach (5.5) | A *room* within the reach | Copies a subtune past the reach into the room |

Every other set has the layout of 3.1.

**Descriptor.** The front begins at H, with the same entries and the
same descriptor as a core (2.2). A program that reads the descriptor of
a core can therefore read that of a front too.

| Offset | Bytes | Field |
|---|---|---|
| 0, 4 | 8 | `bra.w` to the front's init and to the core's exit |
| 8 | 4 | `bra.w` to the core's play |
| 12 | 6 | `YMXS`, 1 |
| 18 to 27 | 10 | As in the core. Flags bit 8 is set, and fields 24 and 26 count from the front. |
| 28, 32, 36 | 12 | Subtune table, workspace and pages from the front. A buffered core without lookup has its `FRAME_MAX` at 36. |
| 40 | 2 | Buffered `FRAME_MAX` with lookup |
| 42 | 2 | Bytes of the front, after which the core begins |
| 44 | 4 | Offset of the room, 0 without one |
| 48 | 6 | The core's subtune table: word 1, then a long that init writes |

The core after the front uses the table at 48, with one subtune. Its
field 28 is therefore negative, 48 minus the bytes of the front. Its
fields 32 and 36 are offsets from the core. The play entry of the file,
or that of the clock code (3.4), branches directly to play of the core.

**Layout.** The offsets are from the start of the front.

1. The front, the core and the page area (3.1).
2. The room on a long, if any. It has the bytes of the largest subtune
   copied, shared tables included.
3. The subtune table, on an even offset.
4. The bound tunes. Before each write two words: the period of its
   reader, and the longs init copies of the tune, 0 for a subtune that
   plays in place. With a room, the tunes come in the order of their
   size with the shared tables, the largest first, and tunes of the same
   size in subtune order. Those that play in place are therefore the
   first ones.
5. The shared source tables, those of the subtunes in place first. The
   tables of a subtune in place end within the reach.
6. The images, the transformation blocks and the workspace (3.1).

**Which subtunes play in place?** The largest ones, because the room
must be as large as the largest subtune that is copied. Order the
subtunes by their size, with the shared tables included. From the
largest on, keep as many in place as fit in the reach together with a
room for the next one. If there is no such arrangement, leave out the
room and use absolute reads.

**Init.** The registers are those of 2.7. The front preserves them, and
returns the result of the core.

1. Call the core's exit.
2. Read entry s of the subtune table, entry 1 for s outside 1 to N.
3. Write the word 4 bytes before the tune to the image at offset 30,
   the period (DTX, abi.md 1).
4. If the word 2 bytes before the tune is nonzero, copy that number of
   longs to the room. Add the distance of the move to field 16, and to
   field 24 if nonzero in versions 10 to 12.
5. For each source of the copy whose table is shared, copy the table
   after the bytes copied so far and write its offset in the index.
   Bit 31 keeps its value.
6. Write the tune's offset from the core in the long at 50, and call
   the core's init with subtune 1.

Frames and ticks then read the tune where init has put it, as in a file
without a front. [performance.md](performance.md#a-set-with-a-front) has
the bytes and cycles.

---

## 4. The program stub

**4.1** A TOS program is the *program stub* with an SNDH file directly
after it (4.4). The stub is a host: it shows the list of subtunes, reads
the keyboard, and calls play from a clock. It calls the entries of the
core (2.2), or of the front of a set (3.5), and not those of the SNDH
file. It has an even length and runs at any address.

**4.2 Layout.** The offsets are from the start of the stub. The tool
that writes the program fills in the fields from offset 10 on.

| Stub field | offset | bytes | what it is |
|---|---|---|---|
| Entry | 0 | 4 | `bra.w` to the program (4.6) |
| Magic | 4 | 4 | `YMXT` |
| Version | 8 | 2 | 8 |
| Subtunes | 10 | 2 | Count from `##` |
| Flags | 12 | 2 | See 4.3 |
| Rate | 14 | 2 | Rows a second, from the clock tag (Hz) |
| Rows | 16 | 4 | Rows left (4.8), 0 until key press |
| Core | 20 | 4 | SNDH-relative offset |
| Prescaler | 24 | 2 | Frame timer codes 1 to 7 select divisors 4, 10, 16, 50, 64, 100 and 200 (SPEC.md 1.9.2) |
| Count | 26 | 2 | Timer count 1 to 255, or 0 for 256 |
| Ticks | 28 | 2 | `ticks` = k × rate (4.8, 4.10) |
| Ring | 30 | 4 | Ring bytes for bit 3 (4.11), else 0 |
| Frame length | 34 | 4 | Timer frame in MFP cycles for bit 3 (4.10), else 0 |
| Zeros | 38 | 4 | Zero bytes of the SNDH file in the BSS (4.4) |

If the subtunes have different rates, the fields at 14, 24, 26, 28 and
34 and bit 4 of the flags are those of subtune 1. Each start of a
subtune writes its values there (4.15).

**4.3 Stub flags.** The stub calls play from the VBL, or from the *frame
timer*. That is Timer C, or Timer D if bit 4 is set. Bits 1 and 2 are
only for a set in which every subtune has 50 Hz. Bit 5 needs bit 1.

| Stub flag | Bit | Set when | Action |
|---|---|---|---|
| Reserved | 0 | Always 0 | None |
| VBL | 1 | `-vbl`, both `c` and `d` in `FLAG`, default clock with `!V` and C free, or bit 5 set | Require 50 Hz colour, otherwise display an error and exit |
| PAL | 2 | Bit 1 clear and either `-pal` or default clock with `c` in `FLAG` | At each start use VBL on 50 Hz colour, frame timer otherwise (4.7 step 4) |
| Fill | 3 | Buffered core (2.12) | Call advance to fill the ring sized at 30 (4.11) |
| Timer D | 4 | Bit 1 clear and `c` in `FLAG`, or with bit 7 an effect of subtune 1 on Timer C | Use D whenever playback uses the frame timer |
| Bands | 5 | `-perf` with all subtunes at 50 Hz and default clock or `-vbl` | Display the bands (4.12) |
| Details | 6 | Always | Print the details of each subtune (4.13) |
| Clocks | 7 | The subtunes have different rates | Read the clock of a subtune at its start (4.15) |

If bits 1 and 2 are both 0, the frame timer is used on every display.

Note: why only C and D? Timer C is the first choice. The system clock on
it stops while a tune plays. Timer D has a lower priority than the other
three, so it does not delay the ticks of the effects. From Timer A or B,
play would delay the ticks of the timers below it.

**4.4 Program layout.** For an SNDH file of F bytes with N subtunes,
write these parts in order.

1. PRG header (28 bytes). Write word $601A, longs for text, data and
   BSS sizes, three zero longs and a zero word. Z is the number of zero
   bytes at the end of the SNDH file, rounded down to a multiple of 4,
   and 0 if F is odd. Text = stub size + F - Z. Data is the size D of
   items 4 to 6. BSS is Z. If bit 3 is set add B + 2 for ring size B,
   and for bits 3 and 5 together floor(B / 32) + 1 bytes more (4.12).
2. Patch stub fields at offsets 10 to 38 (4.2, 4.3, 4.10, 4.11), with
   Z at 38. Use core offset H from 3.1.
3. The first F - Z bytes of the SNDH file.
4. If bit 7 is set append the clocks in subtune order 1 to N (4.15).
5. If bit 3 is set append G words in subtune order 1 to N (4.11).
6. For bit 6 append the details (4.13).
7. Empty relocation (one zero long). All addresses are relative.

File bytes = 28 + stub size + F - Z + D + 4.

The first step of the program moves the D bytes of the data up by Z, and
writes 0 to each byte below them, up to the end of the text. TOS has
cleared the BSS, so the whole SNDH file is then in memory after the
stub, the data after it, and the ring from byte Z of the BSS (4.11).

Note: most of the Z bytes are the workspace of the core (2.6).

<a id="program-errors"></a>

**4.5 Reading SNDH.** A tool that makes a program reads the SNDH file as
follows. It reads the tags in the order of the file, and stops at the
first error in the table below.

1. Check any supplied stub, then `rows`.
2. Require `SNDH` at 12. Scan tags from 16 to `HDNS`. Skip zero padding
   between tags. Read two decimal digits N and a zero after `##`.
   Read `TC`, `!V`, `TITL`, `COMM`, `CONV` and `FLAG` through their
   terminating zero. Use leading clock digits for rate and `FLAG`
   letters after the tilde, or all letters if absent. `FRMS` occupies
   4 + 4N bytes, `TIME` 4 + 2N. After the first 4 + 2N bytes of `!#SN`
   read N zero-terminated names.
3. Check the clock. With different rates, the callback rates of the
   clock code and the tag must be equal, and each subtune must leave
   Timer C or D free (4.15). For a single rate check simultaneous `c`
   and `d` claims.
4. C is the first `YMXS` offset after `HDNS` minus 12. R = 2 + the
   word at 2 if the word at 0 is $6000, otherwise -1.
5. Require that these parts end within the file: the subtune table
   (2.5), the first 24 bytes of each bound tune (1.2), its image with
   the 16 bytes of the DTX header of its table, and the workspace (2.6).
   The offsets are unsigned, except that of an image. Then require a
   rate of 1 or more in each bound tune.

| condition | reported as |
|---|---|
| Stub < 42 bytes or bytes 4 to 7 ≠ `YMXT` | `not a program stub: no YMXT at 4` |
| Stub version V at 8 ≠ 8 | `the stub's descriptor is version V, and this writes 8` |
| Odd stub length B | `the stub is B bytes, odd: the SNDH file after it would load on an odd address` |
| `rows` N outside 0 to 4,294,967,295 | `rows N does not fit a long` |
| Bytes 12 to 15 ≠ `SNDH` | `not an SNDH file: no SNDH at 12` |
| Invalid digit in two-byte `##` count, or a count of 00 | `the SNDH file's tags have no '##' subtune count` |
| Clock tag rate 0 | `the SNDH file's tags have no TC or !V rate` |
| Clock tag rate above 65,535 | `the SNDH file's clock tag has a rate above 65535 Hz` |
| `FRMS`, `TIME` or `!#SN` at A precedes `##` | `the SNDH file's FRMS tag at A comes before the '##' count that sizes it`, or `TIME` or `!#SN` in place of `FRMS` |
| Unknown tag X at A (3.2) | `the SNDH file's tag X at A is not one this reads` |
| Tag name or terminator past file end | `not an SNDH file: no HDNS ends its tags` |
| Tags end without `##` | `the SNDH file's tags have no '##' subtune count` |
| Tags end without clock | `the SNDH file's tags have no TC or !V rate` |
| `-vbl` with any non-50 Hz subtune | `-vbl requires every subtune to play at 50 Hz` |
| `-pal` with any non-50 Hz subtune | `-pal requires every subtune to play at 50 Hz` |
| Different rates, and the callback rate is not that of the tag | `the SNDH callback rate differs from the clock tag` |
| `-tc` with `c` in `FLAG` | `the set claims Timer C and the clock asked for is Timer C: the player's handler has that timer` |
| `c` and `d` in `FLAG`, one rate H ≠ 50 | `the set claims Timers C and D at H Hz: the program's VBL is a 50 Hz clock, so this set needs a separate host` |
| Missing `YMXS` after `HDNS` | `the SNDH file has no core: no YMXS past its tags` |
| R before tag end or entry triple fails to reach C (3.1, 3.4) | `the core begins at C, and the entry triple reaches R` |
| B bytes from C to file end, B < 36 | `the core begins at C and the file ends B bytes on, short of the core's descriptor, 36 bytes` |
| `-perf` with any non-50 Hz subtune | `-perf paints the play call from the VBL, and every subtune plays at 50 Hz there` |
| `-perf` with X = `-pal` or `-tc` | `-perf paints the play call from the VBL, and X names another clock` |
| The subtune table, a bound tune, an image or the workspace past the file's B bytes | `the SNDH file's offsets run past its B bytes` |
| Subtune S at 0 Hz | `subtune S plays at 0 Hz: an SNDH file records a rate of 1 Hz or more` |
| Different rates, effects of subtune S on Timers C and D | `subtune S claims Timers C and D, and a set with different rates plays each subtune from one of these` |
| Different rates, odd SNDH size B | `the SNDH file is B bytes, odd: the program's data, a clock a subtune, would begin on an odd address` |

A writer makes all of these checks. A reader (6.1) leaves out those of
the stub, `rows`, the clock (step 3), `-perf`, a subtune at 0 Hz and an
odd size. It therefore also accepts earlier stubs (6.5), and an SNDH
file that is not 50 Hz and claims both timers (6.4).

**4.6 TOS program.** The program does the following. `N`, `rate` and
`rows` are the fields at 10, 14 and 16. Keys are scan codes of the IKBD,
the keyboard processor.

1. Read keyboard vectors (`Kbdvbase`) and resolution (`Getrez`). Use
   40 columns at low resolution, 80 otherwise. Clear (`ESC E`). Under
   Supexec save the palette and set the colours below. Print
   `YMXR 0.48.3 at $`, eight-digit hex SNDH address and `, SPACE
   ends`. The number is the version of the release (tools.md 20.3).
   For bit 1 without 50 Hz colour (4.7 step 4), print a blank line,
   `This tune needs a 50 Hz colour display` and `Any key ends the
   program`. Wait (`Crawcin`), restore the palette and exit (`Pterm0`).
2. For N > 1 print `LEFT, RIGHT or a number picks a tune`, a blank
   line and the list below. For bit 6 place the details (4.13).
3. Under Supexec at level 7 save VBL vector $70, HBL vector $68, the
   background colour, four timer vectors, IERA, IERB, IMRA, IMRB, TACR,
   TBCR and TCDCR, and the count of Timer D (2.7). Clear those seven
   registers except for the serial port (4.14). Save conterm at $484 and
   clear bit 0 (YM2149 key click). Save the video base bytes at
   $FFFF8201 and $FFFF8203. Disable mouse (IKBD $12). Drain BIOS
   keyboard buffer (Bconstat and Bconin, device 2). Start subtune 1
   (4.7) and set level 3.
4. For bit 3 call advance (4.11). Until the drives are deselected,
   write $80 to $FFFF8606 and read the status of the floppy controller
   at $FFFF8604. If its bit 7 is 0, the motor has stopped: set bits 0
   to 2 of register 14 of the YM2149 at level 7, which deselects both
   drives. If ACIA bit 0 at $FFFFFC00 is set, call ikbdsys (vector
   offset 32) outside interrupts with `a5` = 0. TOS processes all bytes
   including repeat and Shift releases, mouse and joystick reports.
   While the BIOS buffer has a key, read one scan code a pass and apply
   controls below.
5. If *over* (4.8), advance subtune, wrapping after N to 1.
   Repeat step 4 unless *done*.
6. At level 7 call core exit. Call midisys (vector offset 28) and
   ikbdsys with `a5` = 0 until bit 4 of $FFFFFA01 is 1. Resume mouse
   reports (IKBD $08). Restore saved vectors, registers, conterm and
   video base. Before TCDCR write 192 to C data, and the saved count to
   D data, which is the clock of the serial port. Then call midisys and
   ikbdsys again until that bit is 1, because the input only interrupts
   when it goes low. Leave Supexec, restore the palette and exit
   (`Pterm0`).

**Colours (step 1).** The palette is 16 words from $FFFF8240, one for
each colour, from 0. The program changes only these:

| Colour | Word | Use |
|---|---|---|
| 0 | $000 | Background |
| 1 | $733 | Labels and the keys of the pages (4.13) |
| 2 | $070 | Playing line (4.9) |
| 3 | $777 | Text in medium resolution |
| 15 | $777 | Text in low resolution |

In high resolution there are two colours, and bit 0 of colour 0 is the
background. All text is then white on black.

**Subtune list (step 2).** The list has up to 18 rows, and more columns
for more subtunes. With divisions rounded down: columns = (N - 1) / 18 +
1, rows = (N - 1) / columns + 1, and width = screen columns / columns.
The subtunes go down each column in turn. An entry is two spaces, two
digits, two spaces, and the name, cut to width minus 7 and filled with
spaces to the width. A line is printed without the spaces at its end,
and ends with CR LF.

To find the names, read the tags from byte 16 to `HDNS` or the core (4.5
step 2). The name of subtune i is entry i of `!#SN`. Without that tag it
is `TITL` for every subtune if `TITL` is the first tag, at byte 16, and
`subtune` if it is not. `FRMS`, `!#SN`, `TIME` and `HDNS` are at even
addresses (3.2).

**Controls (step 4).** If an arrow starts a subtune, a number that was
typed before is dropped, with its pause.

| Key | Action |
|---|---|
| SPACE ($39), ESC ($01) | Go to step 6. |
| LEFT ($4B) | Start previous, wrapping from 1 to N. |
| RIGHT ($4D) | Start next, wrapping from N to 1. |
| UP ($48), DOWN ($50) | With details on pages show the previous or next page (4.13), otherwise as LEFT and RIGHT. |
| Digits 1 to 9 and 0 ($02 to $0B) | Append the digit if the result is at most N. Otherwise use the digit alone. |

After a digit the program waits half a second for another one, `rate` /
2 ticks, rounded up (4.8). If 10 times the number is more than N,
another digit cannot follow, so it does not wait. Then it starts the
subtune, if the number is 1 to N, and clears the number.

**4.7 Start.** Subtune s starts with these steps, at level 7.

1. Select s and call core exit. Write the playing line (4.9) and the
   details (4.13). Clear *over* (4.8). Stop the frame timer of the
   previous subtune, and restore the serial port (4.14). For bit 7 copy
   the clock of s to the stub (4.15).
2. Call core init with `d0.w` = s. If bit 3 is set, write frame length
   and G before passing the ring to init. For a nonnegative advance
   address, call advance with `d0.w` = 0 before the first tick (4.11),
   or fill by frame for bit 5 (4.12).
3. Preserve rows left, *done* (4.8), typed number and pause.
4. For bit 1 or 2 on 50 Hz colour ($FF8260 bit 1 clear, $FF820A
   bit 1 set), install a VBL handler that replaces itself with the
   4.8 handler and returns. Finish here.
5. Otherwise install a VBL handler that only waits for one
   scanline, reads the background $FFFF8240 and writes it back.
   Clear the accumulator, install the 4.8 frame timer
   handler (4.3, SPEC.md 2.3) and write field 26 to data, 24 to
   select. Preserve the other timer's bits. Clear pending, then
   set enable and mask.

If the subtune or the frame timer uses Timer D, the program then masks
the interrupts of the serial port (4.14).

Why does step 5 replace the VBL handler? In TOS 2.06 the VBL handler of
the system can wait for the floppy, by reading the counter of Timer C.
If an effect stops that timer, this wait can go on at level 4, and the
key loop at level 3 does not run. The handler must therefore be replaced
before the timer starts. The handler of the system also deselects the
floppy drives, so the key loop does that in its place (4.6 step 4). It
has a third task, which the program leaves out: it reads the
write-protect line of each drive, by which TOS sees that a disk was
changed.

Why does the VBL handler write the background? In a core with the raster
monitor a tick changes it, and changes it back at its end. If a tick
begins in the first 64 cycles of a frame, Hatari uses that change for
line 0 of the frame before, which it then draws. In that picture the
lines above the next change have the colour of the tick, and on an ST
they are black. With this write they are black in Hatari too. It is
above the first visible line, and too late for line 0.

The clock also starts if init returned -1 (2.7 step 6). Play then
returns at once (2.9), until a key or `rows` ends the subtune.

Why does step 4 wait for a VBL? A VBL that came during level 7 is only
acknowledged when the level drops, which can be in the middle of a
frame. From the next VBL on, every tick is at the start of a frame.
$FF8260 bits 1 and 0 are the resolution: low (0), medium (1) or high,
monochrome (2). $FF820A bit 1 is 1 at 50 Hz and 0 at 60 Hz. In high
resolution and at 60 Hz the VBL does not come 50 times a second.

Note: the timer ticks 2,457,600 / (prescaler divisor × count) times a
second. This is field 28, exactly or approximately (4.10).

**4.8 A tick.** A tick is one call of play by the program. The program
has a word, the accumulator, a busy byte, and two marks: *over*, when a
subtune has ended, and *done*, when the limit of rows is reached. All
begin at 0. Field 16 is the number of rows left, at first `rows`.
`ticks` is field 28.

On the VBL there is one tick in each frame, from the second VBL on (4.7
step 4). After it the handler writes the background, as in 4.7 step 5.
On the frame timer, each interrupt does the following. It can come more
often than play is needed, and the accumulator counts for that.

1. Set level 5.
2. Add `rate` to accumulator.
3. If busy or accumulator < `ticks`, clear the timer's in-service bit
   and return.
4. Set busy and clear the timer's in-service bit.
5. While accumulator ≥ `ticks`, subtract `ticks` and perform one tick.
6. Clear busy. If the timer ticked after the last test of step 5, and
   accumulator ≥ `ticks`, continue with step 4. Otherwise return.

From step 1 on, a timer of higher priority can interrupt the handler,
and after step 4 every timer can, also this one.

A tick preserves all registers, and does the following:

1. Decrement positive keyboard pause (4.6 step 4).
2. Return if *done*.
3. Call play of the core.
4. For N > 1 with core state bit 1 set (core field 24), set
   *over* and return.
5. Decrement positive rows left. Set *done* on reaching 0.

The limit is for all subtunes together. With more than one, step 4
leaves out the call that reports an end. With one subtune the calls
after its end count too.

**4.9 Playing line.** Rows of the screen are counted from 0. The line is
at row P, which is 3 + L below a list of L rows (4.6 step 2), and 1 if
there is one subtune. It is `playing `, the subtune in two digits, `/`,
and `N` in two digits. Row P + 1 has two spaces and the name (4.6 step
2). The name is cut or filled with spaces to the width of the screen
minus 3, so that it covers the previous one. The colour is 2, and in
high resolution 15.

From step 3 of 4.6 on, write to the screen with Bconout (device 2).
GEMDOS output would remove keys from the BIOS buffer, which step 4
reads. Each row is placed with `ESC Y`. The last column stays empty,
because text there would wrap and scroll the screen.

**4.10 Timer selection.** For a rate R, the frame timer needs a
prescaler divisor d and a count n. It can also tick k times for each
row, which makes more rates possible. Choose the k, d and n for which k
× d × n is closest to 2,457,600 / R, the length of a frame in MFP
cycles. Search in this order. Where two are equally close, use the
first.

1. Ticks per row k = 1, 2, 3, … while kR ≤ 400. If R > 400 use 1 only.
2. Prescaler divisor d in SPEC.md 1.9.2 order.
3. Count n from 1 to 256.

Field 24 is the code of the prescaler, field 26 the count (0 for 256),
and field 28 `ticks` = kR. Field 34 is k × d × n with bit 3 of the
flags, and otherwise 0 (4.2).

A row is k ticks, after which the accumulator is 0 again (4.8). At 50 Hz
a frame is 49,152 MFP cycles. The rates in the first table are exact.
For 88 Hz the MFP cannot count any multiple up to 400 exactly, so it is
approximated.

| R (Hz) | Timer Hz | k |
|---|---:|---:|
| 50 | 150 | 3 |
| 60 | 240 | 4 |
| 200 | 200 | 1 |

| Approximate R (Hz) | Divisor | Count | k | MFP cycles | Rows per second |
|---|---:|---:|---:|---:|---:|
| 88 | 64 | 218 | 2 | 27,904 | 88.07 |

| Rate range (Hz) | Maximum deviation from 2,457,600 / R |
|---|---:|
| 1 to 400 | 0.41% |

**4.11 The ring.** Bit 3 of the flags is set for every buffered core,
also without `-fill`. The ring is in the BSS, from the first even
address after its first Z bytes (4.4), and field 30 is its size. Both go
in the header of the ring
(2.12). The default size is 5 slots of the largest S of any subtune,
each calculated with the G of that subtune (tools.md 13.1).

The data of the program has a word G for each subtune, after the clocks
if there are any (4.4). It is the first row that applies:

| Bound tune | G (MFP cycles) |
|---|---:|
| Starts no effect (bits 0 to 3 of byte 8 clear) | 0 |
| Syncs a voice (bit 7 of byte 10 set) | 506 |
| Otherwise | 102 |

Before init (4.7 step 2) the program writes the length of a frame to the
header:

| Clock | Whole MFP cycles | Fraction of a cycle |
|---|---:|---:|
| PAL VBL | 49,100 | 15,729 / 65,536 |
| Frame timer | Field at 34 | 0 |

The G of subtune s goes to the word at 22 of the header.

Init is called with `YMXR` in `d1.l` and `d2.l`, -1 in `a0` to `a3`,
which leaves the callbacks off, and the address of the header in `a4`.
It returns the address of advance in `a0`, or -1 if it failed. If that
is not negative, the program calls advance with `d0.w` = 0, before the
first tick (4.7 step 2) and in each pass of the key loop (4.6 step 4).
With bit 5 of the flags it prepares one frame at a time (4.12).

<a id="ring-errors"></a>

Report the first error that applies. M is the largest S of any subtune,
L = 2M, and K = floor(32,766 / M) - 1.

| Condition | Message |
|---|---|
| `-fill` with core flags F bit 7 clear | `-fill needs an SNDH file on a buffered core, and the core's flags read F: -buffered writes one` |
| `-fillNf` with B = (N + 1) × M above 32,766 | `-fillNf: N frames ahead are N + 1 slots of M bytes, B bytes, and a ring is 32766 at most: K frames` |
| Ring B outside L to 32,766 bytes | `-fillB: the ring is L to 32766 bytes, two slots at least` |
| Odd SNDH size B | `the SNDH file is B bytes, odd: the program's data, G a subtune, would begin on an odd address` |

**4.12 The bands.** With bit 5 of the flags the program shows the time
of the music in colours: red during the play call, and then yellow for
the ticks. It plays from the VBL of a 50 Hz colour display. The length V
of the yellow band is the bar column of the subtune (SPEC.md 1.13),
which the program finds at each start. The column map is at +8 of the
payload of the table, and at +10 in DTX5 and DTX6. If the column is
live, its value is at an offset from the row pointer in the state block:
its slot in the map times N, or in DTX7 times the stride of the image.
If it is constant, the value is in the image (DTX, SPEC.md 2.4 to 2.8,
abi.md 3). V is 0 if bit 4 of byte 10 of the bound tune is 0.

1. At VBL restore background $FFFF8240 if the previous band is
   still active. Read V for the next row. Use 0 for state bit 0
   clear or bit 1 set (2.4). For a nonempty ring use the saved
   byte for the read slot. Otherwise read the bar column.
2. Save video counter byte $FFFF8209, install the HBL handler at
   $68 and set the return mask to 1 outside the handler. Write
   the background as in 4.7 step 5. Run the HBL handler at level
   4, so that a VBL waits for its end. Return from each HBL
   until the counter byte changes.
3. At that first display HBL run the 4.8 tick. Write
   $700 (red) to the background before play and $330 (dark
   yellow) after play.
4. After 2V further HBLs, immediately for V = 0, restore the
   original background and HBL vector. Set the return mask to 3.

In a buffered program advance is ahead of play, so the V of a frame must
be saved until that frame plays. The ring is therefore filled one frame
at a time (`d0.w` = 1), at the start (4.7 step 2) and in the key loop.
Before each call the program saves V in an array of bytes after the
ring, at index floor(offset of the write slot / 32).

**4.13 The details.** With bit 6 of the flags the data of the program
ends with a text for each subtune: its author, composer, writer and
length, and its notes. For a single SNDH file these come from its tags.

| Details field | Bytes | Content |
|---|---|---|
| Pad | 0 or 1 | Zero byte if the data so far, or the text for empty data, ends at an odd address |
| Offsets | 4N | For subtunes 1 to N the text's offset from the first of these longs |
| Texts | rest | N texts, a zero byte after each, padded to an even size |

**Text.** An LF ($0A) separates two paragraphs. A paragraph can begin
with a label, between two bytes of 1. There is one for each value that
the subtune has, then an empty one, and then the note.

| Label, padded to 10 columns | Value |
|---|---|
| `Author:` | Author of the subtune, where it differs from the composer after trimming |
| `Composer:` | Composer of the subtune |
| `Writer:` | Writer of the subtune, except the default CONV text (3.2) |
| `Length:` | `M:SS at H Hz, ` and `once`, `loops` or `loops to M:SS` |

H is the rate of the subtune, R the number of rows and Q the repeat row.
The first `M:SS` is R / H, rounded up to a second, and the one after
`loops to` is Q / H, rounded down. If Q = R write `once`, and if Q = 0
write `loops`. The length is left out if the image is not a DTX image.

The text can have the characters $20 to $7E, and the 64 letters and
signs from $80 on in the font of the ST, which begin with
`ÇüéâäàåçêëèïîìÄÅ`. The quotes U+2018 and U+2019 become `'`, U+201C and
U+201D become `"`, the dashes U+2013 and U+2014 become `-`, and a tab
and U+00A0 become a space. All other characters are left out, and also
spaces at the end of a line, and empty lines before and after the text.

**Rows.** A row has at most W - 1 characters, where W is the width of
the screen. It ends at the last space that fits, and the next row begins
after the spaces. A word that is longer than a row is cut. Labels have
colour 1 and text colour 15. If a paragraph with a label needs more
rows, these are indented by the width of the label.

**Place (4.6 step 2).** The text begins at row U = P + 2 (4.9), or one
lower if U ≤ 21. If the texts of all subtunes fit in rows U to 24, the
text of the current one is written there, and the rest of those rows is
cleared. Otherwise all texts go on pages, each a separate screen of
32,000 bytes. The pages begin at A, the first multiple of 256 at or
after the end of the BSS. With S the user stack pointer at that step,
there is room for floor((S - 4,096 - A) / 32,000) pages.

| Room for pages | Action |
|---|---|
| One or more, resolution 0 to 2 | Write `, DOWN for notes` over ` picks a tune` on row 1, or `DOWN for notes` on row 4 for N = 1, in colour 1. Begin on the list, or on page 1 for N = 1. |
| Otherwise | Write rows U to 24 and end the last with `...` if text remains. |

**Pages.** At each start (4.7 step 1), before init of the core, the
program writes all pages of the subtune over those of the previous one.
While it writes a page, the address of the screen at $44E is that page.
After the last page the program restores $44E and moves the cursor to row
24 with ESC Y. TOS computes the address of the cursor only at a move, so
without this step the cursor stays in the page. Empty rows at the top of
a page are left out.

| Row | Content |
|---|---|
| 0, 1 | Playing line and name (4.9) |
| 3 to 22 | Text |
| 24 | In colour 1, `UP list, ` (`UP back, ` from page 2 and for N = 1), `DOWN more, ` if a page follows, and `SPACE or ESC ends` |

If there is more text than room for pages, row 22 of the last page ends
with `...`. To show a page, write bits 16 to 23 of its address to
$FFFF8201 and bits 8 to 15 to $FFFF8203. UP on page 1 goes to the list,
and DOWN on the last page stays there. If a page is shown when another
subtune starts, page 1 of that subtune is shown. If the list is shown it
stays.

**4.14 Interrupts during playback.** Step 3 of 4.6 switches off the
interrupts of the MFP, such as those of the system timer and the
keyboard, except those of the serial port. Step 6 switches them on
again, after exit of the core. Between these two steps there are only
these interrupts:

| Interrupt | Level of its handler | End of the interrupt |
|---|---|---|
| Timers of the effects | 6, or 6 and then 5 (SPEC.md 5.1.2) | In the tick, or by the MFP with lean ticks (SPEC.md 5.1.1) |
| Frame timer | 6 and then 5 (4.8 step 1) | In its handler, before play or at its return (4.8 steps 3 and 4) |
| VBL | 4 | Not a source of the MFP |
| HBL, with bit 5 | 2 and then 4 (4.12 step 2) | Not a source of the MFP |
| Serial port, if it was on | 6 | In the handler of TOS |

**The serial port.** TOS receives and sends each byte in an interrupt.
These are bits 1 to 4 and 6 of IERA and IMRA, and bits 1 and 2 of IERB
and IMRB. They keep the values from before the program, and Timer D
keeps its prescaler and its count, so the port works while a tune plays.
If the subtune or the frame timer uses Timer D, the port has another
speed, and each byte would be wrong. The program then clears these bits
in IMRA and IMRB until the next subtune, or until its end. It leaves
those in IERA and IERB, so an interrupt that is due comes after the
subtune.

**With lean ticks** (2.3) these handlers do the same. The ticks stay at
level 6. The frame timer clears a bit that is already 0. At level 5
every timer can interrupt it, as without lean ticks, and an interrupt of
the frame timer itself then only counts (4.8 steps 2 and 3).

The program leaves the vector register of the MFP, $FFFFFA17, as it is.
Init changes that register after its last check, and exit restores it.
At the end of the program it therefore has the value from before, also
if init returned -1.

**4.15 The clock of each subtune.** With bit 7 of the flags, the data of
the program begins with 14 bytes for each subtune:

| Clock field | offset | bytes | what it is | Copied to |
|---|---|---|---|---|
| Rate | 0 | 2 | Rate R of the bound tune (Hz) | 14 |
| Timer | 2 | 2 | 16 for Timer D, 0 for Timer C | Bit 4 of the flags |
| Prescaler | 4 | 2 | As at 24 in the stub | 24 |
| Count | 6 | 2 | As at 26 | 26 |
| Ticks | 8 | 2 | `ticks` = kR | 28 |
| Frame length | 10 | 4 | k × d × n in MFP cycles | 34 |

Calculate k, d and n for each rate R as in 4.10. The timer is Timer D if
an effect of the subtune uses Timer C, and otherwise Timer C. It is an
error if the effects of one subtune use both (4.5). The start of a
subtune copies its fields to the stub (4.7 step 1). The subtune then
plays with the timer setting of a program with that subtune alone.

For example, a set with subtunes of 50, 88 and 124 Hz has these clocks,
of which the second subtune uses Timer C for an effect:

| Clock of subtune | R (Hz) | Timer | Prescaler | Count | Ticks | Frame length | Rows per second |
|---|---:|---|---:|---:|---:|---:|---:|
| 1 | 50 | C | 5 | 0 | 150 | 49,152 | 50.00 |
| 2 | 88 | D | 5 | 218 | 176 | 27,904 | 88.07 |
| 3 | 124 | C | 6 | 198 | 124 | 19,800 | 124.12 |

The SNDH file in the program has clock code for other hosts (3.4). They
call it at one rate from Timer C, which must then be free in every
subtune (3.3). The writer of a file for a program leaves out that check,
because the program does not use the clock code.

---

## 5. Driving play, the host's side

**5.1 Player calls.** This section is for a program that has the
[player](../68k/YMXR.S) in it without an SNDH core around it. The player
has three `bra.w` entries at its start, and a buffered player (2.12) has
a fourth. Call them in supervisor mode.

| Entry | Input | Result |
|---|---|---|
| Init, 0 | `a0` even bound tune address (1), `a1` long-aligned workspace | `d0` = 0 on success, -1 on error (1.5) |
| Play, 4 | `a0` workspace | `d0` = 0, or -1 at tune end with chip and MFP registers unchanged (SPEC.md 4) |
| Stop, 8 | `a0` workspace | Release implicit timers in the claims byte, restore explicit timers still owned and write registers (5.3) |
| Advance, 12, buffered only | `a0` workspace | `d0` = 1 if it wrote a frame, 0 if step 1 of 2.12 stopped it or the ring already has the slot of the end |

With lookup, init also needs `a2`, the address of the page area (5.6).
It is even, and at or after the last byte of the player. If the list of
pages is empty it can be 0. A buffered player also reads `a3`: the
address of the ring's header (2.12), or 0 for the ring in the workspace.

A call changes `d0` to `d5` and `a0` to `a5`, and preserves `d6`, `d7`
and `a6`. Init reads row 0. Each play call first writes the row that is
ready, and then reads the next one, so that the writes come at the same
moment in every frame.

**5.2 Host duties.** The host provides the workspace, on a long. It
needs `YMXR_FIXED` bytes (2.2) plus the number of bytes in field 12 of
the bound tune. The host also does this:

- Before init, save the vector, the control nibble, and the enable and
  mask bits of every implicit timer in the claims byte. Restore them
  after the stop (5.3), and before the control nibble also the count
  (2.8).
- Do not use an explicit timer between its claim and its restore. The
  player saves and restores it.
- Have an `rte` at vector $60 during playback (2.7). When init is
  called, bit 3 of the MFP vector register must be set, as TOS has it
  (software end of interrupt). With lean ticks, leave that register to
  the player until after the stop. The MFP then ends each interrupt
  itself, also those of the host. If a handler of the host lowers the
  level, every timer can interrupt it, also the one that it handles.
- Call play once in each frame, at the rate in field 6 of the bound
  tune. With faster calls a deferred start from or to a pitch source can
  still wait in a row that sets a note or a cut for the source after it
  (SPEC.md 6.2, rule 7(d)). That note or cut can then be left out. Call
  stop before another init with the same workspace.
- Call play at interrupt level 5 or lower. A handler of an MFP timer
  begins at level 6, so it first lowers the level (`move.w #$2500,sr`).
  At level 6 or 7 every tick waits until play returns, and a timer with
  a shorter period than that loses ticks. With software end of
  interrupt, timers of lower priority also wait until the handler has
  ended its interrupt. The handler therefore ends it before the call,
  and marks that play runs, because its timer can then interrupt it
  (4.8). With lean ticks the timer can do that as soon as the level is
  5.

These blocks are at the end of the bytes of field 20, in this order. In a
linked core the ring slots can be smaller (2.12).
Init clears the claims block before it reads the claim list.

| Workspace block | Bytes | Condition |
|---|---:|---|
| Claims | 60 | Always |
| Ring block before slots | 56 | Buffered |
| Ring slots | 2 × `FRAME_MAX` | Buffered |

**Claims block.** Each effect i (0 to 3) has 10 bytes, from offset 10i.
At a claim the player saves the vector and the registers of the host
there (5.3).

| Offset | Bytes | Field |
|---|---:|---|
| 10i | 4 | Host vector while claimed, displaced player handler after restore |
| 10i + 4 | 1 | Control register |
| 10i + 5 | 1 | Enable register |
| 10i + 6 | 1 | Mask register |
| 10i + 7 | 1 | 0 |
| 10i + 8 | 2 | Optional host count (below) |
| 40 | 1 | Bit i set from claim to restore |
| 41 | 1 | Bit i set for each effect in the claim list |
| 42 | 1 | Initial claims from the list |
| 43 | 1 | 0 |
| 44 | 4 | Address of next claim list entry |
| 48 | 4 | `R` minus that entry's row |
| 52 | 4 | End address of claim list |
| 56 | 4 | Wrap address, first entry at or after `RR`, or list end if absent |

The player cannot read the count that the host set, because a read of
the data register returns the current count. Between init and stop, the
host may therefore write its count for an explicit timer to the word at
10i + 8, as 1 to 256, where 256 is the hardware count 0. A restore then
writes it. If the word is 0, the restore leaves the data register as it
is (5.3). Init of the SNDH core writes two of these words: the count
that it found for Timer D (2.7), and 192 for Timer C if its prescaler is
64.

**5.3 Timer and register writes.** The player changes a timer at level
7, with these writes in this order:

| Implicit timer in claims byte | Writes |
|---|---|
| Init | Clear control nibble, install handler vector, clear pending, set enable, set mask. |
| Stop | Clear control nibble, enable, mask and pending. |

The stop also makes the chip silent. It writes 0 to R8, R9 and R10, then
$FF to R7, and then 0 to R13 down to R0 except R7. Timers that the tune
does not use stay as they are.

The claims and restores of the claim list are made at init and at the
end of a play call (SPEC.md 3.6, 4.1.1).

- **Claim.** Save the vector, the control, the enable bit and the mask
  bit (5.2). Then make the writes of init above. The vector is the
  handler of the player the first time, and later the one that the last
  restore saved.
- **Restore.** Clear the control nibble and the pending bit. If the host
  supplied a count, write it (256 as 0). Put the vector of the host
  back, and save the handler that was there in the claims block. Then
  restore the enable bit, the mask bit, and last the control nibble. The
  other nibble of a shared control register stays as it is.
- **Stop.** Restore the explicit timers that the tune still has.

During a play call, a core without buffering can clear the mask bit of a
claimed timer while it changes the handler of the effect, and then sets
it again. An interrupt of the host can make this time longer. A mask bit
that is 0 stays 0. A host that masks this timer does that outside a play
call.

**5.4 SNDH host.** To play an SNDH file, load it at an even address.
Call init with the subtune, 1 to N, in `d0.w`. Call play at the rate of
the clock tag, and exit at the end. If a subtune plays once, bit 1 of
the state byte is set when it has ended (2.4).

The host installs the clock. Under TOS, `TC` is Timer C. `!V` is the
VBL, either because the tune claims Timer C or because the author chose
it (3.2, 3.3 step 5). The host keeps the VBL vector and all timers that
are not in `FLAG`, since the file does not use them.

The rate in the tag is for every display. A colour display has a VBL at
50 or 60 Hz, and a monochrome one at a higher rate. If that is not the
rate of the tag, use a free timer, Timer D where the tune claims C
(4.3). If the timer cannot count the rate, tick k times for each call to
come closer (4.10).

- If the VBL has another rate and the tune claims both C and D, each
  clock is in use. What happens then is left to the host. The program
  stub shows which display is needed, and ends (4.6 step 1).
- On a timer, the stub adds the rate at each tick, and calls play when
  the sum reaches `ticks` (4.7, 4.8). At the end it restores the vectors
  (4.6 step 6).

For [buffered playback](buffered.md), pass the header of a ring in `a4`
at init (2.7, 2.12). Init returns the address of advance in `a0`. Call
it from the main loop. Call init and exit from the main loop too, or
from an interrupt that has read 0 in the busy byte (2.12).

**5.5 PC-relative reads.** A tick can read its row through a
displacement from the instruction, which saves [12
cycles](performance.md) for each column on a step or a loop, against an
absolute address. The displacement is a signed word. The sources must
therefore be within 32,767 bytes of the handlers (1.3, 3.1), or init
returns -1 (1.5 step 5). If your program loads tunes separately, load
them within that reach, or use a player with absolute addresses
(`YMXR_PCREL=0`). In an SNDH file, subtunes that are too far away are
copied into a room (3.5).

**5.6 Page area.** A tick with a transformation finds the entry for a
key without a calculation. The transformation is copied into a *page* of
256 bytes, and the handler reads the page through a displacement. The
low byte of that displacement is the key, and the high byte selects the
page. For this the page must have a certain offset modulo 256, which
depends on the handler of the effect. The pages must also be within
32,767 bytes of the handler.

**Capacity at init (1.5 step 6)**

| Symbol | Value |
|---|---|
| P | Number of pages in the list (1.1) |
| Q | Number of distinct (effect, form) pairs in the list |
| T | Transformation count |
| R | First handler address + 32,767 - `a2` |
| F | Fallback pages per effect, two per handler bank. Use 2 normally or 4 with deferred starts. |

An empty list needs no page area. Otherwise there is room for X pages,
the largest integer with `Q × T + 255 + 256 × X ≤ R`. The three terms
are the tables, the alignment and the pages. If not all pages of the
list fit, as many as possible from its start are filled, and the effects
of the others have fallback pages. This is how k, the number of filled
pages, is found:

1. Number entries from 0. Try k from P down to 0.
2. Count distinct effects d in entries k through P - 1 (0 for k = P).
3. Accept the first k with `k + F × d ≤ X`. If none fits return -1.
4. Fill the first k pages. Allocate F fallback pages for each of the
   d effects. Use at most `Q × T + 255 + 256 × (k + F × d)` bytes.

**Placement from `a2`**

The *reference* of an effect is an address in the player. Its remainder
modulo 256 is that of the instructions with which the lookup handlers of
the effect read a page. Each page of the effect is a multiple of 256
bytes after the reference.

1. Write T bytes per pair in effect order from 0 then form order.
   Byte n - 1 locates transformation n's page in 256-byte units
   from the effect reference. Use 0 for unfilled pages.
2. For each effect find the first offset ≥ Q × T from `a2` whose address
   has the remainder of its reference modulo 256. Sort by this offset.
   Add 256 per page (including fallbacks) of effects with strictly
   smaller offsets.
3. At each adjusted offset place filled pages consecutively in
   list order, then fallbacks.

At a start or a remap, the frame reads the byte in the table for the
form and the transformation. If it is not 0, that page is used. If it is
0 the page was not filled, and the frame copies the entries into a
fallback page that is not in use by a handler.

Note: a fallback costs time in a frame. If a file would need one with
PC-relative reads, because the pages and the sources share the reach
(5.5), the tools write it with absolute addresses. See
[performance.md](performance.md) for costs.

Note: the tools that write the files of this document are
`bin/ymxr-multi`, `bin/ymxr-bind`, `bin/ymxr-sndh` and `bin/ymxr-prg`,
and `bin/ymxr-layout` writes the record of 6 ([tools.md](tools.md)).
`bin/ymxs-to-sndh` and `bin/ymxs-to-prg` write the same SNDH files and
programs from YMXS structures.

---

## 6. What a reader reports

**6.1 Record.** The record of a file is a line of JSON for each part, in
US-ASCII. The keys are in the order of this section, integers are
decimal, and there are spaces only inside strings. Each line ends with
LF (byte 10).

- All offsets, also `at`, are from the start of the file, with two
  exceptions. `table` is from the start of the image (6.3), and `bank`
  in a `source` line from the start of the bank (6.7).
- Texts are decoded as UTF-8. The longest invalid part of a character
  becomes one U+FFFD (`\ufffd`), and so does an encoded surrogate. A
  character below a space or above $7E is written as `\uXXXX`, with four
  hexadecimal digits in lower case. One above U+FFFF is written as the
  two halves of its surrogate pair. A quote and a backslash have a
  backslash before them.

The first line is `{"kind":"K","bytes":F}`, where F is the size of the
file and K the first row of this table that applies. The rest is as in
the clause of the last column.

| Test | K | Layout | Report |
|---|---|---|---|
| Bytes 0 to 3 equal `YMXM` | `multi` | 0.2 | 6.2 |
| Bytes 0 to 3 equal `YMXB` | `bound` | 1.2 | 6.3 |
| Bytes 0 to 3 equal `YMXT` | `hosttune` | 7.2 | 6.7 |
| Bytes 0 to 3 equal `YMXI` | `bank` | 7.7 | 6.8 |
| Word at 0 equals $601A | `program` | 4.4 | 6.5 |
| Bytes 12 to 15 equal `YMXH` | `hostplayer` | 7.1 | 6.6 |
| Bytes 12 to 15 equal `SNDH` | `sndh` | 3.1 | 6.4 |

If every test fails, report `not a file BINARIES.md defines: no YMXM,
YMXB, YMXT, YMXI, $601A, YMXH or SNDH` and stop. For a violation of 0.4
or 4.5, report only the error line and stop.

**6.2 Multi (0.2).** After the first line come these lines.

1. `{"part":"header","version":V,"tunes":N}` from offsets 4 and 6.
2. `{"part":"tune","number":i,"at":A,"bytes":B,"name":"T"}` per
   entry i = 1 to N. Read A, B and UTF-8 name T per 0.3 and 0.4.

**6.3 Bound tune (1.2).** Z is the offset of the tune in the file, 0 for
a bound tune in a separate file. The fields below are read relative to
it. The next line is the header:

    {"part":"header","version":V,"rate":H,"effects":E,"sources":S,"stateblock":B,"image":I,"table":C}

These are the fields at 4, 6, 8, 9, 12, 16 and 20. I is Z plus the
signed field 16. C stays relative to the image. Before the closing
brace, add these where they apply (3.1), in this order:

- Append `,"transformations":X` for all V = 10 files and for V = 11 to
  13 files with E bit 5 set. X = Z + signed long at 24.
- Append `,"cuts":Q` for V = 11 files and for V = 12 or 13 files with E
  bit 6 set. Q = Z + signed long at 28.
- For V = 12 or 13 append `,"pitch":D`. D = Z + signed long at 32.

Then come these lines, in order.

1. If bit 5 of byte 10 is set emit
   `{"part":"claims","at":P,"count":N,"bytes":B}`.
   P follows the source index. N = word at P, B = 4 + 6N.
2. If the header has `cuts` emit
   `{"part":"cuts","at":Q,"count":U,"bytes":B}`.
   U = word at Q, B = 2 + 8U.
3. For V = 12 or 13 emit
   `{"part":"pitch","at":D,"count":N,"bytes":B}`.
   N = word at D + 16, the number of pairs, B = word at D + 18.
4. Emit `{"part":"source","number":i,"at":A}` for i = 1 to S. The index
   starts at 24, 28 for V = 10, 32 for V = 11, 36 for V = 12 or 40 for
   V = 13. A = Z + bits 30 to 0 of entry i.

Only for a bound tune in a separate file (1.3, 1.4) these follow. F is
the size of the file.

5. For positive field 16 emit `{"part":"image","at":I,"bytes":B}`.
   B = X - I if step 6 applies, else F - I.
6. For V = 10 to 13 with positive field 24 emit
   `{"part":"transformations","at":X,"count":T,"bytes":B}`.
   T = word at X. B = F - X includes list and padding.

**6.4 SNDH (3.1).** After the first line come these parts, in order.

- `{"part":"entry","to":[a,b,c]}`. For `bra.w` at 0, 4 and 8 add
  each signed displacement word to its address (instruction + 2).
- Emit tags from 16 through `HDNS` in file order (3.2, 4.5 step 2).
  Skip zero padding. Use actual tag names. A is the tag start.
  - `{"part":"tag","name":"TITL","at":A,"text":"T"}` for `TITL`,
    `COMM`, `CONV` or `FLAG`. Read after the four name bytes up to
    but excluding zero. Include `~` and `y` in `FLAG`. Only the tool
    filters letters.
  - `{"part":"tag","name":"##","at":A,"count":N}` from two digits.
  - `{"part":"tag","name":"TC","at":A,"rate":H}` for `TC` or `!V`.
    Parse leading decimal digits after the two name bytes.
  - `{"part":"tag","name":"FRMS","at":A,"frames":[...]}` from N
    unsigned longs.
  - `{"part":"tag","name":"!#SN","at":A,"names":[...]}` from N
    zero-terminated names in subtune order after offset words.
  - `{"part":"tag","name":"TIME","at":A,"seconds":[...]}` from N
    unsigned words.
  - `{"part":"tag","name":"HDNS","at":A}` ends the tags.
- Emit the core.

      {"part":"core","at":H,"version":V,"binds":R,"fixed":F,"flags":G,"state":S,"subtunetable":U,"work":W}

  H is the core offset. Read V, R, F, G, S, U, W at core offsets
  16, 18, 20, 22, 24, 28, 32 (2.2). Add H to S, U and W. With G bit
  4 set append `,"pages":P` before the brace. If field 36 is zero, P = 0.
  Otherwise P = H plus field 36.
- With G bit 8 set emit `{"part":"front","at":H,"bytes":B}`. B is the
  word at H + 42 (3.5).
- For a nonzero `pages` field emit
  `{"part":"pages","at":P,"bytes":B}`, B = U - P, or up to the room.
- For a nonzero long at H + 44 behind a front emit
  `{"part":"room","at":M,"bytes":B}`. M = H plus that long, B = U - M.
- `{"part":"subtunes","at":U,"tunes":[...]}`. Read word N at U.
  List the next N longs, adding H to each (2.5).
- For i = 1 to N emit

      {"part":"tune","number":i,"at":A,"bytes":B,"version":V,"rate":R,"effects":E,"sources":S,"stateblock":D,"image":I,"table":C}

  A is entry i from `tunes`. B extends to the next subtune in the
  file, less its two words behind a front (3.5), or for the last, to
  the shared source pool or first image if the pool is absent. Apply
  6.3 at A, including optional fields and the claims, cuts, pitch
  and source lines. Omit standalone image and transformation lines.
- `{"part":"sourcepool","at":P,"bytes":B}`. For each subtune except the
  last in the file, find source offsets at or beyond the next subtune
  but below the first image. P is the minimum across all such offsets. Omit
  this line if none qualify. B extends to the first image.
- `{"part":"image","number":i,"at":I}` for each distinct I, in ascending
  order, numbered from 1.
- `{"part":"workspace","at":W,"bytes":B}`. Count from W to SNDH end.

**6.5 Program (4.4).** The SNDH file begins at A, the first even offset
from 28 on with `SNDH` at A + 12. After the first line come these lines.

1. `{"part":"prg","text":B}`. B is the long at 2.
2. Emit the stub.

       {"part":"stub","at":28,"bytes":S,"version":V,"subtunes":N,"flags":G,"rate":H,"rows":R,"core":C}

   S = A - 28. Read V, N, G, H, R, C at 8, 10, 12, 14, 16, 20
   relative to 28 (4.2). Add A to C. Version 1 ends here. For V ≥ 2
   append `,"prescaler":P,"count":K,"ticks":T` from 24, 26, 28 before
   the brace. For V ≥ 7 with bit 7 of G append `,"clocks":[X1,...,XN]`
   after that, with this X for each subtune, from its clock (4.15):

       {"rate":R,"flags":F,"prescaler":P,"count":K,"ticks":T,"frame":L}

   F is the field Timer.
3. `{"part":"sndh","at":A}`.
4. Emit 6.4 at A without a second kind line. The SNDH ends at 28 + B,
   before any data and the relocation table. For V ≥ 8 it has Z more
   zero bytes after that place, with Z at 38 relative to 28 (4.4). Count
   workspace bytes to its end with these. If Z is above 4,194,304 or
   28 + B is past the end of the file, use Z = 0.

In the record of a program all offsets are from the start of the program
(6.1): `to`, `at`, `state`, `subtunetable`, `work`, `pages` if it is not
0, `tunes`, `image`, `transformations`, `cuts` and `pitch`. Only `table`
is from the start of the image. To read the tags by the rules of 4.5,
count from the start of the SNDH file.

**6.6 Host player (7.1).** After the first line come these lines. F is
the size of the file.

1. The `entry` line of 6.4, for the branches at 0, 4 and 8.
2. `{"part":"header","version":V,"workspace":B,"player":P}` from offsets
   16, 20 and 36.
3. The `core` line of 6.4 without `work`, because init writes that
   offset. H is the word at 18. The long at H + 28 is signed, since the
   subtune table is before the core.
4. For a nonzero `pages` field `{"part":"pages","at":P,"bytes":B}`.
   B extends to the room offset at 24.
5. For a nonzero long at 28 `{"part":"room","at":M,"bytes":B}`. M is the
   long at 24 and B the one at 28.
6. `{"part":"reader","at":D,"bytes":B,"variant":T,"unit":K}`. D is the
   long at 32 and B = F - D. T is the byte at D + 19, the DTX variant
   that the reader reads, and K the byte at D + 34, its unit.

**6.7 Host tune (7.2).** Z, where the near part begins, is 28 in version
1 and 40 in version 2. F is the size of the file. After the first line
come these lines.

1. The header, from offsets 4, 6, 7, 8 and 24:

       {"part":"header","version":V,"variant":T,"unit":K,"period":P,"workspace":B}

   For V = 2 append `,"bank":I,"room":R` before the brace, from the
   longs at 28 and 32. I is unsigned.
2. The near part. N is the long at 12, and the other fields are at 4, 6,
   8, 9 and 12 relative to Z (1.2):

       {"part":"near","at":Z,"bytes":N,"version":V,"rate":H,"effects":E,"sources":S,"stateblock":B}

   Append `cuts` and `pitch` as in 6.3. Leave out the image, the table
   and the transformation block, because init writes their offsets.
3. The `claims`, `cuts`, `pitch` and `source` lines of 6.3 at Z. A
   source with an entry in the list (7.2) has the line
   `{"part":"source","number":i,"bank":A}` instead, with A the offset of
   its table in the bank. The first long of that entry is I + 4 (i - 1),
   with I the start of the source index (6.3).
4. In version 2 the list, `{"part":"list","at":L,"count":K,"bytes":B}`.
   L = Z + N, K is the long at 36 and B = 8K.
5. `{"part":"packed","at":T,"bytes":B}`. T is the long at 16. B extends
   to the transformation block, or to F without one.
6. For a nonzero long X at 20
   `{"part":"transformations","at":X,"count":C,"bytes":B}`. C = word at
   X, B = F - X.

**6.8 Resident bank (7.7).** After the first line come these lines.

1. `{"part":"header","version":V,"tables":N,"id":I}` from offsets 4, 6
   and 8. I is unsigned.
2. `{"part":"table","number":i,"at":A,"bytes":B,"rows":R,"columns":C}`
   for i = 1 to N. The first A is 12, and each next one is A + B. R is
   the long at A + 4 and C the word at A + 8. B is 16 plus C times R,
   with an odd R rounded up to even, and the result rounded up to a
   multiple of 4.

---

## 7. The host player and the host tune

A game often loads its music from disk, a tune for each level. It then
needs the player only once. These two files are for that. The *host
player* stays in memory, and a *host tune* can be loaded at any even
address. The program passes that address to init.

    ymxr-sndh -host a.ymxr b.ymxr > PLAYER.BIN
    ymxr-bind -host < a.ymxr > A.YMT
    ymxr-bind -host < b.ymxr > B.YMT

[`68k/examples/game.S`](../68k/examples/game.S) is the host's side: a
start, a frame and a stop. Source tables that several tunes share can be
in one file, the resident bank (7.7).

**7.1 The host player.** Load it at an even address and call it in
supervisor mode. Offsets count from its first byte.

| offset | bytes | what it is |
|---|---|---|
| 0 | 4 | `bra.w` to init (7.3) |
| 4 | 4 | `bra.w` to exit (2.8) |
| 8 | 4 | `bra.w` to play (2.9) |
| 12 | 4 | `YMXH` |
| 16 | 2 | 1, the version |
| 18 | 2 | Core offset |
| 20 | 4 | Workspace bytes: the player's and those of the largest tune named |
| 24 | 4 | Room offset. The room is at a multiple of 4 from the start of the core |
| 28 | 4 | Room bytes, 0 where ticks read rows at absolute addresses |
| 32 | 4 | DTX reader offset |
| 36 | 4 | The player's bytes of the workspace |
| 40 | 6 | Subtune table of the core (2.5), one tune |
| 46 | 2 | Release that wrote the player: for release a.b.c the number 4096a + 64b + c |
| Core offset | Variable | SNDH core (2), page area (5.6), room, DTX reader |

The *room* is the memory init copies a tune's near part to (7.2). The
reader is a DTX image without a table. It reads the table of every tune.
In DTX7 its stride is 256, also if the player is made for one tune
(1.3).

**7.2 The host tune.** Load it at an even address. Offsets count from
its first byte.

| offset | bytes | what it is |
|---|---|---|
| 0 | 4 | `YMXT` |
| 4 | 2 | 1, the version |
| 6 | 1 | DTX variant of the table, 3 to 7 |
| 7 | 1 | Unit of the table |
| 8 | 2 | Period of the table's reader (DTX, abi.md 1) |
| 10 | 2 | Release that wrote the tune, as at 46 of the player (7.1). Up to 0.48.3 it is 0. |
| 12 | 4 | N, the near part's bytes, a multiple of 4 |
| 16 | 4 | Packed table offset, on a long |
| 20 | 4 | Transformation block offset, on a long, or 0 |
| 24 | 4 | The tune's bytes of the workspace |
| 28 | N | Near part |
| 28 + N | Variable | Packed table, then the transformation block |

The *near part* is a bound tune (1.1) as far as its image: header,
source index, claims, cuts, pitch block and sources. Init writes its
offsets at 16 and 20, and that at 24 if the tune has a transformation
block. The tune's frame rate is the word at 34. Call play at that rate.

A tune that has source tables in a resident bank (7.7) is of version 2.
Its bytes 6 to 27 are as in version 1, and then come:

| offset | bytes | what it is |
|---|---|---|
| 28 | 4 | Id of the bank |
| 32 | 4 | Bytes of the near part together with the tune's tables in the bank |
| 36 | 4 | K, the number of entries in the list, 1 or more |
| 40 | N | Near part, without the tables in the bank |
| 40 + N | 8K | List of the tables in the bank |
| 40 + N + 8K | Variable | Packed table, then the transformation block |

The list has an entry for each source whose table is in the bank. An
entry has two longs. The first is the offset of the entry for that
source in the source index, from the start of the near part. The second
is the offset of its table from the start of the bank. In the file that
index entry has bit 31 as in version 1, and 0 in the other bits, which
init fills in. The frame rate is the word at 46.

**7.3 Init.** `a5` is the address of the tune, `a6` that of a workspace,
on a long, and both `d1.l` and `d2.l` are `YMXR` ($594D5852). For a tune
of version 2, `d3.l` is the address of its bank. A core with callbacks
also reads `a0` to `a3`, and a buffered core `a4` (2.7). Init returns 0
in `d0.l` if the tune plays, and otherwise -1. A buffered core returns
the address of advance in `a0`. All other registers are preserved. Do
not call play before init has returned, and do not call init or exit of a
buffered core while its advance runs (2.12). Init does the following:

1. Without the two signatures return -1.
2. Exit the tune that plays (2.8).
3. Return -1 unless bytes 0 to 5 are those of 7.2, bytes 6 and 7 are the
   variant and the unit of the reader, and the word at 10 is the one at
   46 of the player. Only a player that can use a bank (7.7) plays a tune
   of version 2.
4. Return -1 if the player's bytes and the tune's are together more than
   the long at 20 of the player.
5. Write the period to the reader's format block.
6. In version 2, return -1 unless bytes 0 to 5 at `d3.l` are those of a
   bank (7.7), and its id is the long at 28 of the tune.
7. If N, or in version 2 the long at 32, is at most the room's bytes,
   copy the near part to the room, and after it each table of the list.
   Otherwise use them where they are.
8. In version 2, write the offset of each table of the list, from the
   start of the near part, to bits 30 to 0 of its index entry. It is a
   signed number, since the bank can be below the tune. Bit 31 keeps its
   value.
9. Write the offsets of the reader, the table and the transformation
   block to the near part, and those of the near part and the workspace
   to the core.
10. Call the core's init with subtune 1 (2.7). If bit 0 of the state byte
    (2.4) is then 0, no tune plays, and init returns -1.

**7.4 Tunes for one player.** Name each tune of the game when making the
player. The tool selects from them the core's switches (2.1), the blocks
a link keeps, the page area, the room and the workspace.

| Requirement | A tune that fails it |
|---|---|
| The `-dtx` option and the unit of the player's reader | The tool reports an error, and init returns -1 (step 3). |
| Copies from the literal stream (`-copies`) only if a tune named has them | The result is undefined: init does not test this. |
| The player's bytes plus the tune's are at most the workspace's | Init returns -1 (step 4). |
| The player and the tune are made with the same release of YMXR | Init returns -1 (step 3). A player up to 0.48.3 does not test this (7.5). |
| With PC-relative reads, N, or in version 2 the long at 32, is at most the room's bytes | Ticks read the sources in the host tune and the bank. Beyond their reach (5.5) init returns -1. |
| For a tune of version 2, the player can use a bank (7.7), and the host passes the bank of the tune | Init returns -1 (steps 3 and 6). |
| Each feature of the tune is in a tune named, or the player is made with `-carried` | The result is undefined: a link leaves out unused blocks. |
| Also with `-carried`: mappings, cuts, copy from frame and pitch targets only if a tune named has one of the four, and deferred starts only if a tune named has them | Init returns -1 (1.5). A linked player without lookup does not check copy from frame, and the result is then undefined. |
| The tune is bound with the same `-lazy` and `-restore[G]` as the player | The result is undefined: the claims that these flags add are a feature too, and make N larger. |
| The page area that the tune needs (5.6) is at most as large as the largest that a tune named needs | The result is undefined: the pages overwrite what follows the page area. If the player has no page area, init returns -1. |

A tune that was named when the player was made meets all of these, if it
was bound by the same release, with the same `-lazy`, `-restore[G]` and
`-useFILE` as the player, and the host passes the right bank.

**7.5 Memory.** Allocate one workspace, of the long at 20 of the player,
and pass it for each tune. The column buffers are in the workspace, and
every tune uses the same ones: a host tune has their size, at 24, and no
buffer. The size includes the bytes that put the buffers on a boundary
of 256 bytes, at most 252 with DTX6 and 254 with DTX7 (DTX, abi.md 3).
For a tune with pitch targets it also includes X of 1.6. A buffered
core's ring (2.12) is separate.

For a tune made later, add the long at 36 of the player and the long at
24 of the tune. Where the sum exceeds the workspace, allocate the sum and
write it to 20 of the player before init.

**Make the player and all its tunes with the same release of YMXR.** The
long at 24 is the size that the reader of that release needs. The reader
in the player of another release can need more, and would then write past
the workspace. Init compares the two releases, and returns -1 if they
differ (7.3). A player up to release 0.48.3 does not test this.

While a tune plays, the player reads the packed table and the
transformation block in the host tune. If the near part is not in the
room, it reads that there too. Keep the whole host tune unchanged until
exit or the next init. To load without a pause, use two buffers: load
into one while the other plays.

**7.6 Tick cost.** Ticks read each row relative to the program counter
and save 12 cycles for each column on a step or a loop (5.5), at any
distance between player and tune: the sources are in the room. Where the
room would end beyond 32,767 bytes from the first handler, the tool
selects absolute reads and leaves the room out. With `-pcrel` this is an
error.

**7.7 The resident bank.** Several tunes of a game often have the same
source tables. A resident bank is one file with those tables, which the
host loads once. A bank is optional: without one, the player is that of
7.1 and every tune is of version 1.

    ymxr-sndh -bank a.ymxr b.ymxr > GAME.YMI
    ymxr-sndh -host -useGAME.YMI a.ymxr b.ymxr > PLAYER.BIN
    ymxr-bind -host -useGAME.YMI < a.ymxr > A.YMT

With `-bankN` the bank has the tables that N tunes or more use. The
default of N is 2. A tune that has a table twice counts once for it. All
other tables remain in the tunes. Load the bank on a long. Offsets count
from its first byte.

| offset | bytes | what it is |
|---|---|---|
| 0 | 4 | `YMXI` |
| 4 | 2 | 1, the version |
| 6 | 2 | Number of tables |
| 8 | 4 | Id, the CRC-32 (IEEE 802.3) of the bytes from 12 on |
| 12 | Variable | DTX1 tables, each padded with zeros to a long |

**Does it save memory?** Only against host tunes without a bank, if the
tunes that share its tables are in memory together and the second copies
of these tables are larger than what the bank adds (below). An SNDH file
of the same tunes (3.1) needs less memory than both. If the game loads
one tune at a time, a bank saves space on disk, but the memory then has
every table of the bank. It also depends on how the ticks read the rows:

| Ticks | Where they read a table of the bank | Memory |
|---|---|---|
| PC-relative (7.6) | In the room, where init copies it | The room is as large as without a bank. |
| Absolute | In the bank, at any distance below or above the tune | Each shared table is in memory once. |

A bank adds 150 bytes to the player and, to each tune with K tables in
it, 12 + 8K bytes. If none of the tunes named has a table in the bank,
the player is the one without a bank, and cannot use one. A tune without
a table in the bank is of version 1.

Keep the bank unchanged while a tune plays. With absolute reads, or if
the sources do not fit in the room, init writes the index entries in the
host tune itself. It writes them again at every init, so a tune can be
started again, also after the bank has moved.

If the tunes change, make the bank, the player and the tunes again. A
bank with other tables has another id, and init returns -1 for a tune
that was written with the earlier bank.
