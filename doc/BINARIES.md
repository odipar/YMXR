# The YMXR binaries

Binary layouts and host calls: multi files (0), bound tunes (1), SNDH
cores (2), SNDH files (3), program stubs and programs (4), and host
procedures (5).

**Conventions.** A clause is cited by number, 2.7. `Note:` begins an
informative sentence. A range includes both ends. A field of more than
one byte is most significant byte first. An offset counts in bytes from
the first byte of the file or block whose layout the table defines; `$`
prefixes a hexadecimal figure. An offset is *even* where it divides by 2
and *on a long* where it divides by 4; even(A) is the least even number
at or above A, and align(A) the least multiple of 4 at or above A. In a
reported text, each capital letter is a decimal figure defined beside the
text, and i an ordinal.

**Roles.** The player is the program of SPEC.md 4 and 5, called as 5.1
of this document defines. A tool writes a multi file, a bound tune, an
SNDH file or a program from tune files and the assembled binaries of 2.1
and 4.1, and reports an error of this document as its line and exits 1.
An SNDH host loads an SNDH file on an even address and calls its three
entries (5.4). The core (2) is a host of the player and provides what 5.2
lists; the stub (4) is an SNDH host of the core (5.4).

**Terms.** A *subtune* is one tune of an SNDH file, numbered from 1 in the
order of the subtune table (2.5); a *set* is the tunes of one SNDH file.
An *image* is the output of DTX's packager for one DTX3, DTX4 or DTX5
table or several: the reader's code, then the table for each (DTX, abi.md
1); its *format block* is the 28 bytes at its offset 16, and a *state
block* is the bytes DTX's reader requires of a host for one table, counted
in the format block's field at +4, under DTX5 with a stack of open calls a
live column (DTX, abi.md 3). The *claims* of a tune are the timers its
effects run: effects 0 to 3 run Timers A, D, B and C (SPEC.md 2.3), and
the *claims byte* has bit 0 for A, 1 for B, 2 for C and 3 for D. The four
timers on the MC68901:

| timer | vector | control register, its nibble | data register | enable, pending, in-service, mask registers | bit |
|---|---|---|---|---|---|
| A | $134 | TACR $FFFA19, bits 3 to 0 | $FFFA1F | IERA $FFFA07, IPRA $FFFA0B, ISRA $FFFA0F, IMRA $FFFA13 | 5 |
| B | $120 | TBCR $FFFA1B, bits 3 to 0 | $FFFA21 | IERA, IPRA, ISRA, IMRA | 0 |
| C | $114 | TCDCR $FFFA1D, bits 7 to 4 | $FFFA23 | IERB $FFFA09, IPRB $FFFA0D, ISRB $FFFA11, IMRB $FFFA15 | 5 |
| D | $110 | TCDCR $FFFA1D, bits 3 to 0 | $FFFA25 | IERB, IPRB, ISRB, IMRB | 4 |

---

## 0. The multi file

**0.1** A multi file is `N` tune files (SPEC.md 3.3) and a name each:
the input of the SNDH tool (3.3), whose subtunes are its tunes in order.
The player reads a bound tune (1) and a reader a tune file (SPEC.md 7); a
tool reads a multi file (0.4, 3.3).

**0.2 Layout.**

| offset | bytes | what it is |
|---|---|---|
| 0 | 4 | `YMXM` |
| 4 | 2 | the version, $0009 to $000B: $000B where a tune file in it is version 11, $000A where one is version 10 and none is 11, and $0009 otherwise, a tune file of version 12 counted at the version of its layout (1.1; SPEC.md 3.3.5) |
| 6 | 2 | `N`, the tune count, 1 to 99 |
| 8 | 8`N` | the entries, tune 1 to `N`: a long where its tune file begins, signed, then a long its bytes, signed |
| 8 + 8`N` | | the names, tune 1 to `N`, each UTF-8 text ended by a zero byte |
| | | the tune files, tune 1 to `N`, each on a long, each byte for byte the tune file |

**0.3** A name is the text a subtune is called by (3.2); the empty text
is a name. A name is UTF-8 text free of zero bytes; a tool writes name i
as its bytes then a zero byte, and a reader reads a name to its first
zero byte (0.4). Tune file 1 begins at align(8 + 8`N` + the bytes of the
names with their zero bytes), and each next one at align(the end of the
one before); an entry is that offset and the tune file's bytes.

**0.4 Reading.** A reader reads the fields in the order of the table
below and reports the first condition met. Tune file i is bytes A to
A + B - 1 of the multi file, A and B of entry i; name 1 begins at
8 + 8`N`, name i + 1 at the byte after the zero byte of name i, and a
name runs to its zero byte or the file's end.

| condition | reported as |
|---|---|
| the file is under 8 bytes, or bytes 0 to 3 are other than `YMXM` | `not a YMXM file` |
| the version is V, 3, 4, 5 or 6, tune files whose tables are DTX2 (SPEC.md 3.3.5) | `version V has DTX2 tables, and this reads 7, 8, 9, 10 or 11: write the tunes again with ym-to-ymxr or ymxs-to-ymxr` |
| the version is V, other than 3 to 11 | `version V is not 7, 8, 9, 10 or 11` |
| `N` is outside 1 to 99 | `N tunes, and a multi file has 1 to 99` |
| 8 + 8`N` is above F, the file's bytes | `the entries of N tunes end past the file's F bytes` |
| entry i has A or B below 0, or A + B above F | `tune i is at A for B bytes, and the file has F` |

**0.5 Writing.** A tool with tune files and names reports the first
condition met of the table below; then reads each tune file as SPEC.md
3.3 defines and reports that reader's line; then writes the layout of
0.2.

| condition | reported as |
|---|---|
| M names for N tune files, M other than N | `M names for N tunes` |
| zero tune files | `no tunes: a multi file has one at least` |
| N tune files, N above 99 | `N tunes, and a multi file has 99 at most` |

---

## 1. The bound tune

**1.1** A bound tune combines tune metadata, a source index and DTX1
tables with an image in place of the tune file's table. The packager
builds that image using the table's unit and, under DTX3, its copies flag
(DTX, SPEC.md 2.4 to 2.6; abi.md 1). Every unpacked row matches the tune
file byte for byte. A bound tune of version 10, and of version 11 where
bit 5 of the effects used is 1, also copies the *transformation block*
unchanged: the index and entries, bytes O to M - 1 of the tune file. O is
the header's long at 16; M is the highest of O + 2 + 4T and each P + 2 + E
(SPEC.md 3.4.2). Index offsets are relative to the block, so moving it
requires only the bound header's pointer to change. The *list* follows the
block's byte M - O: the tag `YP`, a byte N, the pages, 0 to 255, then for
each page its effect, 0 to 3, its form, 0 to 2, and its transformation, 1
to T, a byte each, the pages of SPEC.md 3.4.4 in that order, the first 255
where the rules list more. A reader that reads the block through its index
reads past the list, and a block without the tag after byte M - O has no
list. A bound tune of version 11 also copies the *cut index* unchanged:
bytes Q to Q + 8U + 1 of the tune file, Q the header's long at 20 and U
the word at Q (SPEC.md 3.5.2). A tune file of version 12, 13, 14, 15 or 16
binds at the layout of version 11 where bit 6 of its effects used is 1, of
version 10 where bit 5 is 1 and bit 6 is 0, and of version 9 otherwise,
its effects byte as the tune file has it. Where bit 7 is 1 its source
index lists the tables, entries 1 to S - 1 of the tune file, and copy from
frame is source `S` + 1 (SPEC.md 3.1.7). Bit 7 of byte 10 marks a tune
that syncs a voice, a tune file of version 13, 14 or 15, or of version 16
with bit 15 of its word at 10 set (SPEC.md 1.12, 3.3), and bit 6 a table
with the sync length columns, a tune file of version 15, or of version 16
with bit 14 of that word set (SPEC.md 1.12.2). Bit 5 of byte 10 marks a
bound tune with a claim list (SPEC.md 3.6), which follows the source index
byte for byte: the list of a tune file of version 16, or the list a tool
fills in for the implicit timers of a tune file of any version (tools.md
4.8). A tool leaves bit 5 clear for an empty list, whose claims at init
and count of entries are 0.

**1.2 Layout.**

| offset | bytes | what it is |
|---|---|---|
| 0 | 4 | `YMXB` |
| 4 | 2 | the version of the tune file bound (SPEC.md 3.3.5): $0009, $000A for a tune that maps a value, $000B for a tune that cuts a source, and $0007 or $0008 for a tune file of that version; for a tune file of version 12, 13, 14, 15 or 16, the version of its layout (1.1) |
| 6 | 2 | the frame rate, in Hz, from the tune file |
| 8 | 1 | effects used, from the tune file |
| 9 | 1 | `S`, the source count, from the tune file; where bit 7 of the effects used is 1, its count less 1, the tables (1.1) |
| 10 | 2 | bytes 10 and 11 of the tune file, copied, with bit 7 of byte 10 set for a tune that syncs a voice, bit 6 for a table with the sync length columns, and bit 5 for a bound tune with a claim list (1.1); the player reads those three bits alone. In a tune file bit 5 of byte 10 is 0, and so are bits 7 and 6 in versions 7 to 15: the name is within 8,192 bytes of the start (SPEC.md 3.3) |
| 12 | 4 | the state block's bytes, unsigned: the format block's field at +4 of the image the table is in |
| 16 | 4 | where the image begins, signed: past the DTX1 tables in a bound tune written alone (1.3), and past the subtunes in an SNDH file (3.1) |
| 20 | 4 | where this tune's table is, from the image's first byte, unsigned: the format block's field at +8 for an image of one table, and the offset the packager reports for the table in an image of several (1.4) |
| 24 | 4`S` | the source index, in versions 7 to 9: for source 1 to `S`, a long, bits 30 to 0 where its DTX1 table begins, unsigned, and bit 31 the mark of a counted source (SPEC.md 3.1.6) |
| 24 | 4 | in version 10, where the transformation block begins, signed: past the image in a bound tune written alone (1.3), and past the images in an SNDH file (3.1) |
| 24 | 4 | in version 11, where bit 5 of the effects used is 1, where the transformation block begins, as in version 10; 0 where bit 5 is 0 |
| 28 | 4`S` | in version 10, the source index, as at 24 in versions 7 to 9 |
| 28 | 4 | in version 11, where the cut index begins, signed: past the source index (1.3) |
| 32 | 4`S` | in version 11, the source index, as at 24 in versions 7 to 9 |
| | | where bit 5 of byte 10 is set, the claim list (1.1), on a long |
| | | in version 11, the cut index (1.1), on a long |
| | | the DTX1 tables, source 1 to `S`, each on a long, byte for byte the tune file's |
| | | the image, on a long, in a bound tune written alone |
| | | in version 10, and in version 11 where bit 5 is 1, the transformation block and its list (1.1), on a long, in a bound tune written alone |

The tables come before the image so that a source's rows are within reach
of the header at any length of image: a player whose ticks read a row
through a displacement reaches 32,767 bytes (5.5). Transformation blocks
follow the image: frames read them to prepare lookup pages, while ticks
read sources and those pages. Their size therefore leaves source reach
unchanged. The claim list and the cut index follow the source index, so a
subtune whose source tables an SNDH file shares keeps them (3.1); frames
read the cut index at a start and a recut, and the claim list at the end
of a call.

**1.3 A bound tune written alone.** A tool writes it from one tune file:
bytes 6 to 11 are the tune file's; the field at 12 is the field at +4 of
the format block of the image the packager makes of the tune's table
alone; the field at 20 is that format block's field at +8; the claim list,
where the bound tune has one, is at I + 4`S`, I 24 in versions 7 to 9, 28
in version 10 and 32 in version 11; in version 11 the cut index is at
align(the list's end), or at align(I + 4`S`) without a list, and the field
at 28 is that offset; DTX1 table 1 is at align(the cut index's end) in
version 11, and otherwise at align(the list's end), or at align(I + 4`S`)
without a list, and each next at align(the end of the one before); the
index is those offsets, each with bit 31 of the tune file's index entry;
the field at 16 is align(the last table's end), where the image is. In
version 10, and in version 11 where bit 5 is 1, the field at 24 is
align(the image's end), where the transformation block is, and the bound
tune ends at align(the block's end).

**1.4 A set.** A set shares images. The *shape* of a tune's table is its
variant, its unit `k`, its width `W`, its column count `C` and its period
multiple (DTX, SPEC.md 1, 2.4), which fix the period an image shares
(DTX, abi.md 4): each table of an image defines its ring, and an image has
the copy code where a table of it has copies (DTX, abi.md 5). A tool
groups the tunes by shape in tune order, the first tune of a shape opening
its group, and packages the tables of each group, in tune order, into one
image; the field at 20 of each tune is the offset the packager reports for
its table's header in that image. A bound tune of a set has the layout of
1.2 with the image and the transformation block absent and the field at
16, and in version 10, and in version 11 where bit 5 is 1, the field at
24, written 0; 3.1 places the images and the blocks and patches the
fields.

**1.5 What the player reads.** At init (5.1), in order:

1. Bytes 0 to 5; where they are other than `YMXB` and a version $0007 to
   $0009 (SPEC.md 3.3.5), or $0007 to $000B in a player assembled with
   the lookup (2.1), report -1 and stop.
2. The field at 16 and the field at 8; where bit 4 of the field at 8 is
   set and the player is assembled without the deferred start (2.1),
   report -1 and stop. In a player assembled with the lookup, report -1
   and stop where bit 5 is set and the version is $0007 to $0009, or $000B
   with the field at 24 at 0; and where bit 6 is set and the version is
   other than $000B, or clear and the version is $000B. In a player
   assembled without the lookup, report -1 and stop where bit 7 is set
   (SPEC.md 3.1.7). Then the field at 10: where its bit 7 is set, a tune
   that syncs a voice, aim the frame's register steps of R0 to R5 at the
   sync's (SPEC.md 4.4.1), and where bit 6 is set too, read the sync
   lengths from the sync length columns, and otherwise from bit 4 of each
   coarse column (SPEC.md 1.12.2).
3. Byte 19 of the image, the variant; where it is other than 3, report
   -1 and stop.
4. The field at 20, then bytes 4 to 7 and 10 to 13 of the table's
   header, `R` and `RR` (DTX, SPEC.md 1).
5. The field at 9 and the index, then of each source's table its `R`,
   its `RR` and its rows from byte 16. A player of 5.5 measures each
   source against its handlers here and reports -1 for one past their
   reach. Where bit 7 is set, source `S` + 1 is copy from frame, whose row
   is the frame value of each register, 0 before the first frame (SPEC.md
   3.1.7).
6. In a player assembled with the lookup, the list of a tune of version
   10, and of version 11 where bit 5 is set:
   where the tag is absent, an entry is out of range, or the list counts
   a page and the area of `a2` (5.1) is odd, below the player's last
   byte, or too near the reach for the fallback of 5.6, report -1 and
   stop, every byte of the area as it was; otherwise fill the pages of
   5.6 in their form.
7. Where bit 5 of the field at 10 is set, the claim list after the source
   index: its claims at init, its end, and its first entry whose row is
   `RR` or later, where the wrap returns (SPEC.md 3.6, 4.5); then claim
   the timers as SPEC.md 4.1 step 6 claims them.
8. Report 0.

The player skips field 6, field 10 other than bits 7, 6 and 5 of its first
byte, and field 12. The host supplies the frame clock (5.4) and allocates
the workspace sized by field 12 (5.2).

---

## 2. The SNDH core

**2.1** The core is position-independent code: the player under three
entries, with the procedures of 2.7 to 2.9. Ninety-six cores are
assembled from one source: sixty-four, one for each setting of the
player's six switches, and thirty-two with the ring of frame commands; a
tool selects one by name and checks its flags word (2.3, 2.10).

| core | switches | flags word |
|---|---|---|
| `YMXR_sndh.bin` | the row read through the program counter, which the player reads by default | 4 |
| `YMXR_sndh-perf.bin` | that row and the raster monitor, `YMXR_PERF=1` | 5 |
| `YMXR_sndh-lean.bin` | that row and the lean tick, `YMXR_NEST=0` and `YMXR_AEOI=1` | 6 |
| `YMXR_sndh-perf-lean.bin` | all three | 7 |
| `YMXR_sndh-abs.bin` | the row read through an absolute address, `YMXR_PCREL=0` | 0 |
| `YMXR_sndh-perf-abs.bin` | that row and the raster monitor | 1 |
| `YMXR_sndh-lean-abs.bin` | that row and the lean tick | 2 |
| `YMXR_sndh-perf-lean-abs.bin` | that row and the two above | 3 |

Each of the eight has a twin with `-defer` before `.bin`, assembled with
the deferred start in, `YMXR_DEFER=1`, whose flags word is the eight's
plus 8: `YMXR_sndh-defer.bin` reads 12. Init of a core without it
reports -1 for a tune whose effects byte sets bit 4 (SPEC.md 3.3), and a
core with it is 4,946 bytes larger.

Each of the sixteen has a twin with `-map` before `.bin`, assembled with
optional lookup support, `YMXR_MAP=1` (SPEC.md 1.10, 1.11). Its flags word
is the original plus 16: `YMXR_sndh-map.bin` reads 20, and
`YMXR_sndh-defer-map.bin` 28. A core with it reads bound tunes to version
11 and every other core to version 9 (2.2), so init of a core without it
reports -1 for a tune of version 10, whose effects byte sets bit 5, of
version 11, whose effects byte sets bit 6, and of a tune whose effects
byte sets bit 7, which copies from frame (SPEC.md 3.3);
`YMXR_sndh-map.bin` is 19,184 bytes larger than `YMXR_sndh.bin`. The field
at 26 of a core with the lookup in is the offset of the first byte of its
handlers, the head of a handler of a target of a sync where the core has
one: every byte from there to the core's end is a handler, an installer or
padding. The padding puts every lookup handler's page displacement on its
effect's offset modulo 256. With deferred starts, a second bank copies
every handler but those of a target of a sync, and begins a multiple of
256 bytes past the first handler it copies. The frame's routines come
before the first handler. The page area and the fallbacks of 5.6 follow
the core's last byte (3.1).

Each of the thirty-two has a twin with `-cb` before `.bin`, assembled with
callbacks, `YMXR_CALLBACKS=1` (2.11). Its flags word is the original plus
64: `YMXR_sndh-cb.bin` reads 68, and `YMXR_sndh-map-cb.bin` 84. Init of a
core without them leaves every handler ending in `rte` and does not read
`d1.l` or `d2.l`. `YMXR_sndh-cb.bin` is 638 bytes larger than
`YMXR_sndh.bin`, and `YMXR_sndh-map-cb.bin` 924 bytes larger than
`YMXR_sndh-map.bin`. The four bytes after each end are among the handlers
of a core with the lookup in, so its twin leaves less reach past its last
byte to the sources and the page area: 512 bytes less in
`YMXR_sndh-map-cb.bin`.

Thirty-two of the sixty-four, those without the lean tick, have a twin
with `-buf` before `.bin`, assembled with the ring of frame commands,
`YMXR_BUFFERED=1` (2.12). Its flags word is the original plus 128:
`YMXR_sndh-buf.bin` reads 132, and
`YMXR_sndh-perf-abs-defer-map-cb-buf.bin` 217. `YMXR_sndh-buf.bin` is
8,554 bytes larger than `YMXR_sndh.bin`, and `YMXR_sndh-defer-map-buf.bin`
6,422 bytes larger than `YMXR_sndh-defer-map.bin`. A tool writes a
buffered core linked for the set alone (LINKER.md).

Every core reads the claim list of a bound tune (1.5 step 7) and performs
its entries (SPEC.md 4.1.1): it claims each implicit timer at init and
releases it at stop, and keeps each explicit timer at a claim and restores
it at a restore and at stop (2.7, 2.8, 5.3). Release 0.26.0 had thirty-two
more cores, each with `-lazy` before `.bin`, assembled with lazy claims,
whose flags word sets bit 5 (2.3); a tool writes the claims of `-lazy`
into the claim list in their place (tools.md 4.8), and an SNDH file of
that release plays on the core it has in it.

A tool asked for a switch selects a core that has it. Where the caller
names none of the third, the tool selects the core that reads a row
through the program counter when the bound tunes and sources end within
32,767 bytes of the core's first byte plus its field at 26, 0 in a core
without the lookup, and the core that reads an absolute address for a file
whose tunes end further off (5.5). A caller that names the third reads
back that core, or the line of 2.10 where the file's tunes end past the
reach. The tool enables deferred-start support if any subtune sets effects
bit 4, and lookup support if any subtune sets bit 5, 6 or 7.

**2.2 Layout**, from the core's first byte:

| offset | bytes | what it is |
|---|---|---|
| 0 | 4 | `bra.w` to init (2.7): the entry an SNDH file's triple reaches |
| 4 | 4 | `bra.w` to exit (2.8) |
| 8 | 4 | `bra.w` to play (2.9) |
| 12 | 4 | `YMXS` |
| 16 | 2 | the descriptor's version, 1 |
| 18 | 2 | the highest bound tune version this core reads: 9, and 11 with the lookup in (2.1) |
| 20 | 2 | `YMXR_FIXED`, the workspace's bytes before the state block: 2,196, 2,372 with the deferred start in, 2,344 with the lookup in, and 2,520 with both; the last 60 bytes of each are the claims block (5.2); in a buffered core the block of the ring, its ring of one frame among it, comes after the claims block (2.12) |
| 22 | 2 | flags, the word of 2.3 |
| 24 | 2 | where the core's state byte is (2.4) |
| 26 | 2 | where the handlers begin, from which a tool measures the reach of a source and of the page area (2.1, 5.6): the offset of the first byte of the handlers in a core with the lookup in, and 0 in every other core |
| 28 | 4 | the subtune table's offset (2.5): assembled 0, patched by the tool |
| 32 | 4 | the workspace's offset (2.6): assembled 0, patched by the tool |
| 36 | 4 | in a core with the lookup in, the page area's offset (3.1): assembled 0, patched by the tool, and 0 in a file whose subtunes list no page |
| 36 | 2 | in a buffered core without the lookup, `FRAME_MAX`: the most bytes of a frame and the long after it (2.12), 768 |
| 40 | 2 | in a buffered core with the lookup in, `FRAME_MAX`: 2,048, and 768 with the deferred start in |

The descriptor is bytes 12 to 35, 12 to 39 in a core with the lookup in,
12 to 37 in a buffered core, and 12 to 41 in a buffered core with the
lookup in. The patched offsets count from the core's first byte and are
even.

**2.3 The flags word:**

| bit | set where the core was assembled with | which the host then provides |
|---|---|---|
| 0 | the player's raster monitor (`YMXR_PERF=1`): play and each tick handler write the background colour register as performance.md defines | a screen on which those writes are read |
| 1 | the lean tick (`YMXR_AEOI=1`, which the player's source requires with `YMXR_NEST=0`; performance.md): a tick keeps the interrupt level it entered at, and the MFP runs in automatic end-of-interrupt mode from init to stop, bit 3 of its vector register cleared at init and restored at stop | handlers of the host's MFP interrupts that run whole at the level they enter at, with the in-service bit clear; and the vector register left as the player set it between init and stop (5.2) |
| 2 | the row read through the program counter (performance.md), which the player reads where `YMXR_PCREL` is 1, its default: a tick reads its row through a signed word displacement from the instruction that reads it, 12 cycles less a tick that writes a row | a file whose bound tunes and sources end within 32,767 bytes of the core's first byte plus its field at 26 (2.1), which the tool that writes it reads (2.10, 5.5) |
| 3 | the deferred start (`YMXR_DEFER=1`, performance.md): the frame arms the start of SPEC.md 4.8, and the tick that reads the running source's last row performs it | this core under a tune whose effects byte sets bit 4, which init of a core with bit 3 clear reports -1 for (1.5) |
| 4 | the lookup (`YMXR_MAP=1`, SPEC.md 1.10, 1.11, 3.1.7): the player reads bound tunes to version 11, a tick of a source through a transformation writes the transformation's entry for the source's key, a start and a recut run a source under a cut, and a start runs copy from frame | this core under a tune whose effects byte sets bit 5, 6 or 7, a tune of version 10, 11 or 12, which init of a core with bit 4 clear reports -1 for (1.5) |
| 5 | 0 in every core of this release; set in a core of release 0.26.0 assembled with lazy claims (`YMXR_LAZY=1`, lazy.md), which claims the timer of each effect at the end of the call before the first row that runs the effect, keeps the timer's vector, control register, enable register and mask register at the claim, and restores them at stop | under a core of release 0.26.0, each timer of the claims byte left as the player sets it from its claim to exit |
| 6 | callbacks (`YMXR_CALLBACKS=1`, 2.11): each path of a timer handler ends in an `rte` and four bytes after it, and init reads the callbacks of 2.7 | a callback that ends in `rte` and keeps every register it writes, where init is called with the callbacks |
| 7 | the ring of frame commands (`YMXR_BUFFERED=1`, 2.12): an advance runs the frame procedure ahead of play into a ring, and play executes one frame of it; init returns the advance's address in `a0` | the ring's header and bytes from init to exit, where init is called with a ring, and calls of the advance outside play |

**2.4 The state byte**, at the offset in the field at 24: bit 0 is
set from init's step 8 to exit's step 1, while a tune plays; bit 1 is set
by play (2.9) once the player has reported -1 (SPEC.md 4); bits 7 to 2
are 0. Note: play keeps every register, so the state byte is where an
SNDH host reads the end of a tune that plays once.

**2.5 The subtune table**, at the offset in the field at 28: a word
`N`, then `N` longs, unsigned, subtune 1 to `N`, each the offset of its
bound tune from the core's first byte (3.1).

**2.6 The workspace**, at the offset in the field at 32: the core's
address plus that offset, rounded up to a long (2.7 step 4), then
`YMXR_FIXED` bytes for the player and the state block of the subtune's
image. A tool writes align(the core's field at 20 + the largest state
block of the set) + 2 zero bytes, last in the file (3.1). Note: the file
loads on an even address, and the two bytes cover the rounding of 2.7
step 4.

**2.7 Init**, entered with `d0.w` the subtune `s`, 1 to `N`; every
register is kept, and in a buffered core every register but `a0`. In a
core with callbacks, where `d1.l` and `d2.l` are both `YMXR`, $594D5852,
`a0`, `a1`, `a2` and `a3` are the addresses of the callbacks of Timers A,
B, C and D (2.11). In a buffered core, where `d1.l` and `d2.l` are both
`YMXR`, `a4` is the address of a ring header (2.12).

1. Where the state byte has bit 0 set, perform steps 1 to 4 of exit
   (2.8).
2. At interrupt level 7, keep the four vectors, TACR, TBCR, TCDCR, IERA,
   IERB, IMRA and IMRB (Terms), keep the vector at $60 and write the
   address of an `rte` there.
3. Where `s` is outside 1 to `N`, `s` is 1. The bound tune is the core's
   address plus entry `s` of the subtune table.
4. The workspace is at align(the core's address + the field at 32).
5. In a core with callbacks, write the callback of each effect: where
   `d1.l` and `d2.l` are both `YMXR` and the field at 8 of the bound tune
   sets the effect's bit, 0 to 3, the address of its timer's callback,
   effects 0 to 3 on Timers A, D, B and C; -1 otherwise.
6. Call the player's init with `a0` the bound tune and `a1` the workspace
   (5.1). In a core with callbacks, it ends each path of every handler of
   an effect in a `jmp (xxx).l` to the effect's callback where the
   callback is 0 or above, and in an `rte` where it is negative (2.11).
   Where it reports
   -1, restore the vector at $60 kept at step 2 and return: the state
   byte is 0.
7. Compute the claims byte (Terms) from the field at 8 of the bound tune,
   clear the bit of each explicit timer, a timer the claim list names
   (1.1; SPEC.md 3.6), and keep it.
8. Write 1 to the state byte. In a buffered core, `a0` at the return is
   the address of the advance (2.12).

The player keeps each explicit timer at its claim (5.3).

Note: a write of the player's that clears a pending or an enable bit
after the MFP raises an interrupt and before the 68000 acknowledges it
leaves the 68000 an empty vector at the acknowledge, so the 68000 runs
exception 24, vector $60, in place of the timer's handler; the write
cancelled that tick, so its handler is an `rte`. The write is made at
level 7 and the exception runs the same: an acknowledge the 68000 has
begun runs to its end at any level.

**2.8 Exit**; every register is kept. Where the state byte has bit 0
clear, return; otherwise:

1. Write 0 to the state byte.
2. Call the player's stop with `a0` the workspace of 2.7 step 4 (5.1).
3. At level 7, restore the vector at $60 kept in 2.7 step 2.
4. At level 7, for each timer of the claims byte in the order A, B, C,
   D: restore its vector; write its nibble of its control register from
   the kept byte, the other nibble as the register has it; clear its
   pending bit; set its enable bit where the kept IER has it set, and its
   mask bit where the kept IMR has it set.

A timer outside the claims byte is left as it is throughout. Exit leaves
each data register as it is. Note: the player's stop clears the enable
and the mask bit of each timer of the claims byte (5.3), and step 4 sets
them back. Note: a data register reads as the running count and a write
to it is the reload value, so a count kept at init and written at exit
sets a rate other than the host's; a host that requires a timer's rate
back writes the count it knows.

The player's stop restores each explicit timer the tune has, and leaves
each explicit timer the host has as it is (5.3). A host that requires the
rate of an explicit timer back writes the timer's count to the workspace
before exit (5.2).

**2.9 Play**; every register is kept. Where the state byte has bit 0
clear, return; otherwise:

1. Write $DF to ISRB: Timer C's in-service bit, bit 5, cleared, and
   every other bit as it is (SPEC.md 2.3.2).
2. Call the player's play with `a0` the workspace (5.1), and where it
   reports -1, set bit 1 of the state byte. In a buffered core the
   player's play executes one frame of the ring (2.12).

Note: a host that calls play from its Timer C handler, with the MFP in
software end-of-interrupt mode, leaves bit 5 set until that handler
ends, and the MFP serves Timer D, which ranks below Timer C, once the
bit is clear. Step 1 ends the host's interrupt, so a tick of Timer D
runs during the row, as does any other MFP interrupt of the host that
ranks below Timer C. A host whose handler clears the bit after play
writes a bit already clear, and under a host that calls play from the
VBL the bit is already clear.

**2.10 Errors of a core.** A tool reads a core before it writes an SNDH
file (3) and reports the first condition met:

| condition | reported as |
|---|---|
| the core is under 36 bytes, or under 40 with bit 4 of its flags set, or bytes 12 to 15 are other than `YMXS` | `not an SNDH core: no YMXS at 12` |
| the field at 16 is V, other than 1 | `the core's descriptor is version V, and this writes 1` |
| the field at 18 is V, below the version W the tune binds at | `the core reads bound tunes to version V, and this binds at W` |
| the raster monitor is selected and bit 0 of the flags word F is clear | `the core's flags at 22 read F, and the raster monitor asked for needs bit 0 set` |
| the lean tick is selected and bit 1 of the flags word F is clear | `the core's flags at 22 read F, and the lean tick asked for needs bit 1 set` |
| the row read through the program counter is selected and bit 2 of the flags word F is clear | `the core's flags at 22 read F, and the row read through the program counter asked for needs bit 2 set` |
| the effects byte of a subtune sets bit 4 and bit 3 of the flags word F is clear | `the core's flags at 22 read F, and a subtune that defers a start needs bit 3 set` |
| the effects byte of a subtune sets bit 5, 6 or 7 and bit 4 of the flags word F is clear | `the core's flags at 22 read F, and a subtune that maps a value, cuts a source or copies from frame needs bit 4 set` |
| callbacks are selected and bit 6 of the flags word F is clear | `the core's flags at 22 read F, and the callbacks asked for need bit 6 set` |
| the ring is selected and bit 7 of the flags word F is clear | `the core's flags at 22 read F, and the ring asked for needs bit 7 set` |
| the row read through the program counter is selected, the core's field at 26 is 0, and the file's bound tunes and sources end B bytes past the core's first byte, B above 32,767 (5.5) | `the tunes end B bytes past the core's first byte, and a tick that reads a row through the program counter reaches 32767` |
| the row read through the program counter is selected, the core's field at 26 is F, above 0, and the file's bound tunes and sources end B bytes past the core's first byte plus F, B above 32,767 (2.1) | `the tunes end B bytes past the core's first handler, at F, and a tick that reads a row through the program counter reaches 32767` |
| the core has the lookup in, its field at 26 is F, and a subtune's list needs an area of 5.6 that ends past the reach with its tables and the fallback of each effect of the list alone, B bytes past the core's first byte plus F | `the page area ends B bytes past the core's first handler, at F, and a tick's page read reaches 32767` |

**2.11 Callbacks.** In a core with callbacks, whose flags word sets bit 6
(2.3), each path of a timer handler ends in an `rte` and four bytes after
it, the room a `jmp (xxx).l` needs. An init with callbacks (2.7) writes
the `jmp` over the `rte` at every end of the handlers of a timer the bound
tune runs an effect on, where the timer's address is 0 or above. A
negative address leaves that timer's handlers ending in `rte`; a host
passes -1. A timer the tune does not run is the host's (2.8), and its
handlers keep the `rte`. An init without `YMXR` in both `d1.l` and `d2.l`
writes the `rte` back at every end.

A callback runs as the end of a tick: after the handler's end of
interrupt, at the interrupt level the handler leaves, with every data and
address register as the tick entered it. It ends in `rte` and keeps every
register it writes. The `jmp` is 12 cycles, so a tick with a callback
costs 12 cycles more than one without, and the callback's cycles. Note:
a handler with the level drop (performance.md) ends at level 5, where a
tick of any timer can nest inside the callback.

**2.12 Buffered cores.** In a buffered core, whose flags word sets bit 7
(2.3), an *advance* runs the frame procedure of SPEC.md 4 ahead of play,
and appends each frame's writes to a ring as *commands*; play executes
one frame of commands. The writes of a frame to the chip, the MFP, the
vectors and the handlers' operands are commands, and the advance leaves
every register of the chip and the MFP as it is. Init executes the claims
of init (5.3) itself, and leaves the ring empty.

A frame that reads the timers or the vectors as it runs is *left to
play*: the play call runs it, and the advance runs none past it. In a
core with the deferred start, such a frame is:

- each frame of a tune whose effects byte sets bit 7, which copies from
  frame, or which syncs a voice (SPEC.md 3.3), whose frame reads which
  timers count;
- a frame with a start pending (SPEC.md 4.8), or whose row sets the
  target, source, control, mapping or cut column of an effect the tune
  runs: the frame reads the vector of the effect's timer to find the
  handler it writes, and a deferred start, a remap and a recut read the
  timer's control register.

In a core without the deferred start the advance runs every frame. Of a
tune that copies from frame, the advance keeps the select bits each
frame writes to a timer, and finds from them the registers the ticks of
copy from frame write. Of a tune that syncs a voice, it keeps the handler
each start aims a vector at, and the commands 116 to 132 read at play
whether a timer counts and whether a start has synced a voice since the
frame before.

A recut or a remap of a source that plays once tests the timer (SPEC.md
1.10.2, 4.3.2), which the tick that reads the source's last row stops
(5.1) at a time between the advance and play. The advance appends the
commands of such a recut or remap after a command 92, which runs them
where the timer counts. The frames after it depend on whether the timer
counted, and the advance runs the next frame once the play call has run
the frame of the command 92.

Init records whether the first frame is left to play, and each frame
the advance runs whether the next one is; after a frame play runs, the
advance tests the next frame before it runs one.

A *ring*, the ring of frame commands, is a header of 16 bytes on an even
address and the ring's bytes, which the host provides and keeps from init
to exit:

| offset | bytes | what it is |
|---|---|---|
| 0 | 4 | the address of the ring's first byte, even |
| 4 | 4 | the ring's bytes, `FRAME_MAX` + 2 to 65,536 |
| 8 | 2 | the read index: the offset of the next frame play executes |
| 10 | 2 | the write index: the offset past the last frame the advance appended |
| 12 | 1 | busy: -1 while an advance runs frames, 1 while it tests the next frame, 2 where play runs a frame during that test, 0 otherwise |
| 13 | 3 | 0 |

The host writes the address, the bytes and 0 to the rest before init.
Play writes the read index, the advance writes the write index, and the
ring is empty where the two are equal; an advance that reads the ring
empty writes 0 to both in one long write. Init with a ring of other bytes
reports -1 (2.7 step 6). Init without a ring uses one of `FRAME_MAX` + 4
bytes in the workspace, of one frame.

Between calls the advance keeps the write index and a *limit*, the last
offset a frame goes at with room for it; init, exit and a full ring set
the limit to -1. Play moves the read index on, which leaves at least the
room the limit records, so the advance reads the read index only where
the write index is past the limit.

The advance is entered with `d0.w` the most frames, 0 for as many as the
ring has room for, and returns `d0.l`, the frames it appended; every
other register is kept. Where the state byte has bit 0 clear it returns
0. After a frame play runs, it writes 1 to busy, tests whether the next
frame is left to play and writes 0 to busy; where busy is 2 at the end
of the test, play has run that frame, and the advance tests again.
Where the next frame is left to play, it returns 0. It writes -1 to
busy, then for each frame:

0. Where the frame is left to play: stop. A play call between the test
   above and the write of busy runs the frame, so the advance tests
   again.
1. Where the write index is at or below the limit, the frame goes at the
   write index. Otherwise read the read index, and where the ring is empty
   write 0 to both indices. Where the write index is then at or past the
   read index: where `FRAME_MAX` + 2 bytes or more are left from the write
   index to the ring's end, the frame goes at the write index, and the
   limit is the ring's bytes less `FRAME_MAX` + 2; otherwise, where the
   read index is above `FRAME_MAX`, the frame's long goes at the write
   index and the command of the wrap after it, the frame's commands go at
   the ring's first byte, and the limit is the read index less
   `FRAME_MAX` + 1. Where the write index is below the read index and the
   read index less the write index is above `FRAME_MAX`, the frame goes at
   the write index, and the limit is the read index less `FRAME_MAX` + 1.
   Otherwise the ring is full: stop.
2. Run the frame procedure for the next row, its writes appended as
   commands after the frame's long, with the address of its command 56
   written to the long, then the command of the end of a frame.
3. Write the write index past the frame.

The advance stops after a frame of the last row of a tune that plays
once, whose last command is the command of the end of the tune, and
clears busy at its return; each advance after it returns 0. The long of
a frame of the end of the tune alone is 0.

Play executes one frame: where the ring is empty and busy is -1, it
returns with the chip and the timers as they are, and where the ring is
empty otherwise, it runs the next frame. A frame play runs appends no
command: each write is made as the frame procedure reaches it, except
the register writes of steps 4 to 8, which go to the ring's bytes past
its first long and to the chip at the end of step 8. Play then writes 2
to a busy of 1, and the ring is left empty; after the last row of a tune
that plays once, the ring has a long of 0 at its first byte and the
command of the end of the tune after it, the read index 0 and the write
index 6, written in one long write. Otherwise play executes the frame's
commands from past its long to the end of the frame and writes the read
index past it; at the end of the tune it reports -1 (2.9). Exit empties
the ring and restores the timers play has claimed (5.3).

A command is a word, its code, then its operands:

| code | operands | executed at play |
|---|---|---|
| 0 | | the end of a frame |
| 4 | | the wrap: the next frame is at the ring's first byte |
| 8 | address, a long; value, a word | the high byte of the value written to the address |
| 12 | address, a long; value, a word | the value written to the address |
| 16 | address, a long; value, a long | the value written to the address |
| 20 | address, a long; or, a byte; and, a byte | at level 7, the byte at the address, its bits and the and, or the or |
| 24 | | level 7 to the next command 28, at which the level is back as it was |
| 28 | | the end of the window of a command 24 |
| 32 | where, a long; shape, a word; first, a long; R, a long | the row of a running handler, read from the handler at where, or through the vector at where where it is below $400: with shape negative, 0 or 1 as bit 7 of the square's value byte is clear or set; otherwise the handler's place less first, modulo R where R is not 0 |
| 36 | address, a long; value, a word | the value plus the row of the last command 32 after the last command 28, or plus 0, written to the address |
| 40 | address, a long; value, a long | as 36, of a long |
| 44 | address, a long; even, a word; odd, a word | the high byte of even where the row of the last command 32 is even, of odd otherwise, written to the address |
| 48 | effect, a word | the effect's timer claimed (5.3) |
| 52 | effect, a word | the effect's timer restored (5.3) |
| 56 | -6 times n, a word, n the words after it, 14 at most; then n words | each word written to the chip: its high byte the register, its low byte the value |
| 60 | | the end of the tune: play reports -1 |
| 64 | square, a long; vector, a word; target, a byte; mask, a byte; first, a byte; second, a byte; where, a long; shape, a word; place, a long | a square's start, at level 7: the target and the mask written to the square handler at the address; then the first row where the row is even and the second where it is odd, to the square's row, the row read as command 32 reads it with R 0 from where, shape and place, or 0 where where is 0; then the square's address to the vector |
| 68 | handler, a long; vector, a word; target, a word, its high byte; where, a long; shape, a word; first, a long; R, a long; place and loop cell, each a word with `YMXR_PCREL`, a long without; loop word, a word | a general handler's start, at level 7: the target written to the handler at the address; the place plus the row command 32 reads from where, shape, first and R, or plus 0 where where is 0; the loop cell, and the loop word before it; then the handler's address to the vector |
| 72 | handler, a long; vector, a word; target, a byte; row, a byte | a start of a source of one row, at level 7: the target and the row written to the handler at the address, then the handler's address to the vector |
| 76 | page, a long; transformation, a byte; fill kind, a byte | with interrupts on, the page of 256 bytes at the address filled from the transformation for the fill kind (SPEC.md 2.1.5); the row of commands 36 to 44 is then 0 |
| 80 | where, a long; shape, a word; first, a long; R, a long; F, a long; L, a long | the row command 32 reads from where, shape, first and R, or F where that row is below F or above L, which commands 36 to 44 read as the row of a command 32 |
| 84 | vector, a word; offset, a word; address, a long | the byte at the offset into the handler whose address the long at the vector has, written to the address |
| 88 | vector, a word; handler, a long; running kind, a long; kind, a long | each kind the address of the core's table of the operand offsets of a kind of handler: a running source moved from the handler whose address the long at the vector has, of the running kind, to the handler at the address, of the kind: each column's target and loop cell; then at level 7 each column's place, the last row's place, and the handler's address to the vector, so the next tick reads the row the last one left. With `YMXR_PCREL` a place and a loop cell are displacements from the column's read, moved by the distance between the two reads |
| 92 | control, a word; mask, a byte; before, a byte; span, a word | where the byte of the control register at $FFFF0000 plus control, or where before is other than 0 the byte the last command 96 read, has a bit of the mask set, the commands of the span bytes after it run; otherwise play goes on past them |
| 96 | control, a word | the byte of the control register at $FFFF0000 plus control read, for the commands 92 of the row's recut or remap, before the row's reset writes the register |
| 100 | n less 1, a word; then n pairs: offset, a byte; value, a byte | each value written to the frame values of copy from frame (SPEC.md 3.1.7), at the offset from the first |
| 104 | from, a long; to, a long | the byte at from written to the address to |
| 108 | from, a long; to, a long | the long at from written to the address to |
| 112 | from, a long; to, a long; add, a word | the word at from plus add written to the address to |
| 116 | n less 1, a word; then n entries: first, a long; effect, a word; current, a word; row, a word | at level 7, for each entry: where the effect's mark of a start is set, the mark cleared and row written to the word at first, the first word of the effect's handler of a target of a sync, and current written there otherwise; then row to the handler's word of the row's sync length. A command 132 and a store of a sync's start set the mark, a byte an effect |
| 120 | as 116, each entry with value, a long; fine, a byte; coarse, a byte after row | as 116, and for each entry the fine written to the byte at value and the coarse to the byte 14 bytes on, the voice's frame values, and both to the handler's writes of the fine and the coarse register |
| 124 | voices, a byte; writes, a byte; then four pairs, one an effect: mask, a byte; voices, a byte; then three groups, one a voice from A to C: skip, a word; fine, a long; coarse, a long; fine write, a word; coarse write, a word | voices, the voices the row syncs, less the voices of each pair whose effect's timer counts: a bit of its mask set in the effect's control register; then at level 7 each voice left synced (SPEC.md 2.1), one after another, skip the bytes of the waits its sync length leaves out, and fine and coarse each the register in its first byte and the frame value in its third; then of each other voice v, the fine write where bit 2v of writes is set and the coarse write where bit 2v + 1 is, to the chip as in command 56 |
| 128 | effect, a byte; mask, a byte; select, a byte; keep, a byte; control, a word | where the control register at $FFFF0000 plus control has each bit of the mask clear, the effect's start byte set; otherwise its start byte cleared and the select written to the register, with the register's bits of keep kept at level 7 where keep is not 0 |
| 132 | handler, a long; skip, a word; control, a word; effect, a byte; voice, a byte; fine, a byte; coarse, a byte; select, a byte; keep, a byte; copy, a byte; 0, a byte | where the effect's start byte is set, the byte cleared and the mark of a start set; then at level 7 the select written as command 128 writes it, and the voice synced as SPEC.md 4.3 step 7 defines, skip as in command 124, with fine and coarse where copy is not 0, and otherwise with the bytes at the first and the second place of the handler at the address |

A frame is a long, then its commands. The long is the address of the
frame's command 56, the register block, or 0 in a frame of the end of
the tune alone; the advance writes it before it writes the write index
past the frame. Where the read index and the write index differ, the
long at the ring's first byte plus the read index is the address of the
register block of the next frame play executes. A host that writes a
value byte of that block before the play call makes play write that
value to the chip.

`FRAME_MAX` is the most bytes of a frame and the long after it, the end
of the frame among them, at 36 of the descriptor, at 40 with the lookup
in (2.2).

Note: play writes the operands and timers of a frame the advance ran
earlier in the frame than the core without the ring. A tick that comes
between the two points reads the row after a start under one core and the
row before it under the other, so a frame's chip writes are the same and a
tick's can land in the frame before or after.

---

## 3. The SNDH file

**3.1 Layout.** T is the tag block's bytes, from `SNDH` at 12 through
the last byte of `HDNS`. E = even(12 + T), L is the core's size, and
`N` is the number of subtunes. H = E for one rate. For mixed rates H
follows the clock code of 3.4. Offsets under *from the core* count
from H.

| part | at | bytes |
|---|---|---|
| the entry triple | 0, 4, 8 | three `bra.w`: the word $6000, then the displacement E - 2, to the same entry of the core (2.2) or clock (3.4) |
| the tag block | 12 | 3.2 |
| a pad | 12 + T | a zero byte where 12 + T is odd |
| the mixed-rate clock | E | present where the subtunes have different rates (3.4) |
| the core | H | the core (2), its field at 28 patched with U below, its field at 32 with W below, and with the lookup in its field at 36 with even(L) where A is above 0 |
| the page area | even(L) from the core | A zero bytes: the largest area of 5.6 a subtune's list needs (1.1), its reach 32,767 less even(L) plus the core's field at 26, and 0 where no list counts a page or the core is without the lookup |
| the subtune table | U = even(even(L) + A) from the core | the word `N`, then `N` longs, each a bound tune's offset from the core (2.5) |
| the bound tunes | subtune 1 at U + 2 + 4`N`, subtune i + 1 at even(the end of subtune i), from the core | subtune 1 to `N`, each of 1.4, its field at 16 patched with its image's offset less its offset |
| the shared source tables | after the bound tune headers, each on a long, from the core | present when at least two subtunes share a DTX1 table |
| the images | after the bound tunes and sources, each on a long, from the core | the images of the set (1.4), in group order |
| the transformation blocks | from the end of the last image, on a long, from the core | the index of each distinct block (1.1), each on a long, in first-use order; then each distinct transformation once, each on a long, in the order the blocks first index it; and each block's list right after the last transformation the block indexes first, or, where an earlier block indexes each of its transformations, after a copy of its shortest, the first of equal length. Each index entry is its transformation's offset from the index, and each subtune's field at 24 its block's index offset less its offset |
| the workspace | W = even(the end of the last list, or of the last image where no subtune has a transformation block), from the core | align(the core's field at 20 + the largest state block of the set) + 2 zero bytes (2.6), last |

The page area is right after the core, whose last bytes are its lookup
handlers, so that a page is within reach of the handlers that read it:
the area of a subtune is a table of T bytes for each effect and form its
list names, then the pages of each effect, and its fallback where a page
of it is left out, the effects at the offsets their handlers fix modulo
256 (5.6). A set of several subtunes reserves the largest area of any of
them, and each subtune's init fills it from its first byte. The area and
the subtunes' sources share the reach (5.5), so a set whose area and
subtunes end past it is on the core that reads an absolute address. The
subtunes come before the images so that a subtune's sources are within
reach of the core: a player whose ticks read a row through a
displacement reaches 32,767 bytes (5.5).

Where at least two subtunes have byte-identical DTX1 tables, the bound
tunes end at their source indices, at their claim lists where bit 5 of
byte 10 is set, or at their cut indices in version 11. The shared source
tables follow in first-use order, one copy of each distinct table. Each
source index entry keeps bit 31 and records its table's offset from the
start of that bound tune in bits 30 to 0. Otherwise the DTX1 tables follow
each tune's source index as in 1.2.

Byte-identical blocks share one index. A transformation that two blocks
index is stored once, and each block's list is past the furthest end of
its index and of each transformation it indexes, the byte M - O of 1.1
where init reads it (1.5 step 6). A frame reads a transformation through
its index entry, so its place leaves the cycles of a frame and of a tick
as they are. Where a set has one distinct block, its transformation
blocks are that block byte for byte.

A pad byte is zero. Every bound tune begins on an even address, as 5.1
requires.

**3.2 The tag block**, in this order; each text is cleaned to the bytes
$20 to $7E, the others dropped. `TIME` is in the block from release
0.4.15; an SNDH file of an earlier release ends its tags at `FRMS` or
`!#SN` and then `HDNS`, and a reader reads either (6.3).

| bytes | what they are |
|---|---|
| `SNDH` | |
| `TITL`, the title, a zero byte | the title |
| `COMM`, the composer, a zero byte | where the composer is other than the empty text |
| `CONV`, the converter, a zero byte | the converter, `YMXR (ym-to-ymxr)` where the tool's is absent or blank |
| `##`, two decimal digits, a zero byte | `N`, 01 to 99 |
| `TC`, the rate in decimal, a zero byte | the callback rate in Hz, where the block names Timer C |
| `!V`, the rate in decimal, a zero byte | the rate of the set, in Hz, where the block names the VBL |
| `FLAG`, `~`, letters, `y`, a zero byte | the letters `a` to `d` of the timers in the claims byte of the set, in that order |
| a zero byte | where the bytes so far are odd |
| `FRMS`, `N` longs | one count a subtune. `R` for a tune that plays once at the callback rate. For other rates, round up `R` times the callback rate divided by the tune rate. A tune that repeats has 0 |
| `!#SN`, `N` words, `N` names each with a zero byte | where `N` is above 1: word i is the offset of name i from the tag's first byte, word 1 being 4 + 2`N`; the names of the set: the multi file's (0.3), or of a YMXS multi its tunes' titles, `(untitled)` for a blank one |
| a zero byte | where the bytes so far are odd |
| `TIME`, `N` words | subtune 1 to `N`: for a tune that plays once, `R` divided by the subtune rate and rounded up, or 65,535 where that is more; 0 for one that repeats |
| `HDNS` | |

The claims byte of the set is the claims bytes of its tunes ORed. One of
`TC` and `!V` is in the block, the clock tag: it names the clock a
host calls play from (5.4). The title, the composer and the converter
are the tool's (tools.md); where the tool leaves the title to the file,
of a multi file it is name 1, and `(untitled)` where name 1 is the empty
text, and of a YMXS multi it is the first tune's title, the composer the
first tune's composer where that is other than blank, and the converter
the first tune's writer where that is other than blank. A tune file read
alone has the empty name; the tool leaves its recorded name (SPEC.md
3.3) unread.

**3.3 Writing.** A tool with a core and `N` tune files, in order:

1. Check the core (2.10).
2. Report the first condition met of the table's first three rows.
3. For subtune i from 1 to `N`: read tune file i as SPEC.md 3.3 defines,
   an error reported as `subtune i: ` and that reader's line. Report a
   zero rate as listed below.
4. Bind the set (1.4).
5. Write the tag block (3.2). A mixed-rate set uses `TC` (3.4).
   For one rate, use the clock passed or `TC` by default. The raster
   monitor defaults to `!V`. A set of several subtunes with a rate
   other than 50 Hz requires Timer C and omits the raster monitor.
   In the other cases, a set that claims Timer C uses `!V`, or reports
   the clock conflict if Timer C was selected explicitly.
6. Lay the file out as 3.1, reporting the table's last condition where
   it is met.

| condition | reported as |
|---|---|
| zero tune files | `no tune files: an SNDH file has one subtune at least` |
| N tune files, N above 99 | an error naming N and the 99 subtunes the two digits of `##` number |
| N names for M tune files, N other than M | `N names for M subtunes` |
| subtune i is at 0 Hz | `subtune i plays at 0 Hz: an SNDH file records a rate of 1 Hz or more` |
| a set with several subtunes has a non-50 Hz subtune and uses `-perf` | `-perf requires every subtune in a set to play at 50 Hz` |
| a set with several subtunes has a non-50 Hz subtune and claims Timer C | `a set with a non-50 Hz subtune needs Timer C for playback and a subtune claims it for an effect` |
| `-vbl` was passed and at least one subtune in the set plays at a rate other than 50 Hz | `-vbl requires every subtune in a set to play at 50 Hz` |
| a mixed-rate set has a rate above 400 Hz | `mixed-rate subtunes need rates at or below 400 Hz` |
| a subtune's callback count exceeds an unsigned long | `subtune i exceeds the FRMS callback count` |
| E - 2 is above 32,767, the tag block being B bytes | `the tag block is B bytes, and a bra.w reaches 32767` |

**3.4 Mixed rates.** The Timer C callback rate is the lowest common
multiple of the subtune rates at or below 400 Hz that Timer C generates
exactly (4.10). If no such multiple exists, use 200 Hz when every subtune
is at or below 200 Hz and 400 Hz otherwise. The bound tunes retain their
rates. A set with rates 50 and 60 Hz uses `TC300`.

The clock code starts at E. Its first three `bra.w` are init, exit and
play. The bytes at 12 are `YMXC`. The word at 16 is the offset to the
core from E. The word at 18 is the callback rate. The byte two bytes
before the core marks whether the most recent callback called the
core's play entry.

Init clears the phase, reads the selected bound tune's rate and calls
the core's init. Exit calls the core's exit. Play adds the subtune
rate to the phase. When the phase reaches the callback rate, play
subtracts that rate, sets the mark and calls the core's play once.
On other calls it clears the mark. A host calls the same three entries
as for a file of one rate (5.4).

---

## 4. The program stub

**4.1** The stub is position-independent code of an even length; a tool
puts it in front of an SNDH file and patches its descriptor (4.4), and
the SNDH file begins at the byte after the stub's last.

**4.2 Layout**, from the stub's first byte:

| offset | bytes | what it is |
|---|---|---|
| 0 | 4 | `bra.w` to the program (4.6) |
| 4 | 4 | `YMXT` |
| 8 | 2 | the descriptor's version, 2 for one rate or 3 for a mixed-rate file |
| 10 | 2 | the subtunes: patched from the `##` tag |
| 12 | 2 | flags: patched; the word of 4.3 |
| 14 | 2 | the callback rate in Hz, patched from the clock tag |
| 16 | 4 | the rows to play: patched; 0 plays until a key stops it |
| 20 | 4 | the core's offset from the SNDH file's first byte: patched |
| 24 | 2 | the prescaler: patched; TCDCR's nibble, 1 to 7, the divisors 4, 10, 16, 50, 64, 100 and 200 (SPEC.md 1.9.2) |
| 26 | 2 | the timer's count: patched; 1 to 255, or 0 for the 256 the MFP counts |
| 28 | 2 | the timer's rate, `ticks`: patched; the ticks a second the prescaler and the count make, which a row is counted against (4.8) |
| 30 | 4 | the ring's bytes: patched where bit 3 of the flags is set (4.11), 0 otherwise |

**4.3 The flags word:**

| bit | set by the tool where | the stub then |
|---|---|---|
| 0 | this version writes 0 | reads it as 0: the screen is cleared on every run (4.6 step 1) |
| 1 | the clock tag is `!V`, the `FLAG` letters contain `c`, or the VBL is asked for | plays from the VBL; with bits 1 and 2 clear, from Timer C (4.7) |
| 2 | `-pal` is passed and bit 1 is clear | reads the display at each start: plays from the VBL on a colour display at 50 Hz, and from Timer C on another (4.7 step 4) |
| 3 | `-fill` is passed, on a file of a buffered core (2.12) | fills a ring of the bytes at 30 through the core's advance (4.11) |

**4.4 The program.** A tool with the stub, an SNDH file of F bytes and
a row count `rows` writes, in order:

1. The PRG header, 28 bytes: the word $601A; a long, the stub's bytes
   plus F; a zero long; a long, the BSS's bytes: 0, or with bit 3 of the
   flags set the ring's bytes plus 2; three zero longs; a zero word.
2. The stub, its fields at 10, 12, 14, 16, 20, 24, 26, 28 and 30
   patched: `N` of the `##` tag; the flags of 4.3; the rate of the clock
   tag; `rows`; the core's offset, H of 3.1; the prescaler, the count and
   the ticks of the timer 4.10 picks for the rate; and the ring's bytes.
3. The SNDH file, byte for byte.
4. One zero long, the relocation table.

Note: a program is 28 + the stub's bytes + F + 4 bytes; the relocation
table is empty since every address in the stub and the file is relative.

**4.5 Reading the SNDH file.** In order:

1. Check the supplied stub if any, then check `rows` against the table.
2. Read `SNDH` at 12, then the tags from 16 to `HDNS`: a zero byte where
   a tag name would begin is a pad of one byte; `##` is 4 bytes and a
   zero byte, its two digits `N`; the clock tag, `TC` or `!V`, runs to
   its zero byte, its leading decimal digits the rate; `TITL`, `COMM`,
   `CONV` and `FLAG` run to their zero byte, of `FLAG` the letters after
   `~` kept, or the whole text where `~` is absent; `FRMS` is 4 + 4`N`
   bytes; `TIME` is 4 + 2`N` bytes; `!#SN` is 4 + 2`N` bytes then `N`
   texts each to its zero byte.
3. Check the stub. A mixed-rate file uses stub version 3, the `TC`
   clock and the rate in the clock code. For other files, check the
   rate where the clock tag is `!V` or the `FLAG` letters contain `c`.
4. C is where `YMXS` first is from the byte after `HDNS`, less 12;
   R is 2 + the word at 2 where the word at 0 is $6000, else -1.

The tool reports the first condition met, those of a tag in the order the
tags are:

| condition | reported as |
|---|---|
| the stub is under 34 bytes, or its bytes 4 to 7 are other than `YMXT` | `not a program stub: no YMXT at 4` |
| the stub's field at 8 is V, other than 2 or 3 | `the stub's descriptor is version V, and this writes 2 or 3` |
| the stub's length B is odd | `the stub is B bytes, odd: the SNDH file after it would load on an odd address` |
| `rows` N is outside 0 to 4,294,967,295 | `rows N does not fit a long` |
| bytes 12 to 15 of the file are other than `SNDH` | `not an SNDH file: no SNDH at 12` |
| either of the two bytes after `##` is other than a digit | `the SNDH file's tags have no '##' subtune count` |
| the clock tag's text reads as 0 | `the SNDH file's tags have no TC or !V rate` |
| `FRMS`, `TIME` or `!#SN` at A precedes `##` | `the SNDH file's FRMS tag at A comes before the '##' count that sizes it`, or `TIME` or `!#SN` in place of `FRMS` |
| tag X at A is other than the tags of 3.2 | `the SNDH file's tag X at A is not one this reads` |
| a tag name or a zero byte is read past the file's end | `not an SNDH file: no HDNS ends its tags` |
| the tags end and `##` is absent | `the SNDH file's tags have no '##' subtune count` |
| the tags end and the clock tag is absent | `the SNDH file's tags have no TC or !V rate` |
| `-vbl` was passed and at least one subtune in the set plays at a rate other than 50 Hz | `-vbl requires every subtune in a set to play at 50 Hz` |
| `-pal` was passed and at least one subtune plays at a rate other than 50 Hz | `-pal requires every subtune to play at 50 Hz` |
| the clock tag is `!V` or the `FLAG` letters contain `c`, the rate H is other than 50, and the caller leaves the clock to the file | `the file plays from the VBL at H Hz: the stub's VBL is a 50 Hz clock, so this set needs a separate host`, with ` or the VBL asked for` appended for a single tune |
| `YMXS` is absent past `HDNS` | `the SNDH file has no core: no YMXS past its tags` |
| R is before the byte after `HDNS`, or its entry triple does not reach C as defined by 3.1 and 3.4 | `the core begins at C, and the entry triple reaches R` |
| C plus 36 is past the file, B bytes remaining from C | `the core begins at C and the file ends B bytes on, short of the core's descriptor, 36 bytes` |

A reader of 6.1 reports a condition of this table that reads the SNDH
file. The four that read the stub a tool is handed and its `rows`
argument are the tool's, and so are the two that read the caller's
clock: a reader of a program whose stub is of an earlier version reports
the record of 6.5, and one of a file whose clock tag is `!V` at a rate
other than 50 the record of 6.4.

**4.6 The program**, as the stub runs it under TOS. Scan codes are the
IKBD's; `N` is the field at 10, `rate` the field at 14, `rows` the field
at 16.

1. Read the resolution (Getrez): the screen is 40 columns in low
   resolution and 80 in the others. Clear the screen (`ESC E`) and print
   `YMXR at $` and the SNDH file's address in eight hexadecimal digits,
   then `SPACE or ESC ends the program`.
2. Where `N` is above 1: print `LEFT and RIGHT pick a subtune`, `or type
   its number` and an empty line, then the list: subtune 1 to `N` in
   columns of at most 18 rows, the columns (`N` - 1) / 18 + 1, the rows
   (`N` - 1) / the columns + 1, the entries running down a column before
   the next, the column's width the screen's divided by the columns,
   each cell two spaces, the number in two digits, two spaces, the name
   cut to the column's width less 7, then spaces to the column's width;
   a row's trailing spaces are dropped, and a carriage return and a line
   feed end it. The name of subtune i is name i of the `!#SN` tag, found
   by scanning the file from byte 12 in steps of 2 to `HDNS`, over at
   most 2,049 positions; else the `TITL` text where `TITL` is the first
   tag; else `subtune`.
3. Under Supexec, at interrupt level 7: keep the VBL vector at $70, the
   four timer vectors, IERA, IERB, IMRA, IMRB, TACR, TBCR and TCDCR, then
   write 0 to those seven registers; send $12 to the IKBD, the mouse off;
   start subtune 1 (4.7); set level 3; print the playing line (4.9).
4. Where bit 3 of the flags is set, call the advance (4.11). Read the
   keyboard at its ACIA ($FFFFFC00, $FFFFFC02). A byte $F6 to
   $FF opens a report of 7, 5, 2, 2, 2, 2, 6, 2, 1 or 1 bytes more, which
   are skipped. A byte with bit 7 set is a key released and is skipped.
   SPACE ($39) or ESC ($01): step 6. LEFT ($4B) or UP ($48): start the
   subtune before the one playing, `N` after 1. RIGHT ($4D) or DOWN
   ($50): start the one after, 1 after `N`. A digit key ($02 to $0B, the
   figures 1 to 9 and 0): the number typed becomes ten times itself plus
   the figure where that is at most `N`, else the figure; the pause is 25
   ticks (4.8), or 0 where ten times the number is above `N`. Once the
   pause has run out with a number typed, start that subtune where it is
   1 to `N`, and forget the number otherwise.
5. Where a tick (4.8) has set *over*, start the subtune after the one
   playing, 1 after `N`. Where a tick has set *done*, step 6; otherwise
   step 4.
6. At level 7: call the core's exit; read the ACIA until it is empty;
   send $08 to the IKBD, the mouse reporting; restore the vectors and
   registers kept in step 3, writing 192 to Timer C's data register
   before TCDCR; leave Supexec and end the program (Pterm0).

**4.7 Start**, with the subtune `s`, at level 7, in order:

1. The subtune playing is `s`; the number typed, its pause and *over*
   (4.8) are 0.
2. Call the core's exit, then its init with `d0.w` = `s`; the program
   leaves init's result unread. With bit 3 of the flags set, init is
   called with the ring of 4.11.
3. *Done* (4.8) is 0, and the rows left are `rows`.
4. Where bit 1 of the flags is set, or bit 2 is set with bit 1 of the
   shifter's resolution at $FF8260 clear and bit 1 of the sync mode at
   $FF820A set: write the VBL vector with a handler that writes the VBL
   vector with the handler of 4.8 and returns, and stop.
5. Otherwise: write the Timer C vector with the handler of 4.8; write 0
   to the accumulator (4.8); write the field at 26 to Timer C's data
   register; write bits 7 to 4 of TCDCR as the field at 24, bits 3 to 0
   as they are; clear bit 5 of IPRB; set bit 5 of IERB and of IMRB.

Where init reports -1 (2.7 step 6), the clock is armed as above, each
tick's play returns at once (2.9), and the program runs until a key or
`rows`.

Note: the 68000 acknowledges a VBL that comes while a start runs at
level 7 as the level drops, part way through a frame. The handler of step
4 runs at the first VBL after a start, and the first tick at the next, at
the start of a frame.

Note: bits 1 and 0 of $FF8260 read 0 in low resolution, 1 in medium and
2 in high, the monochrome display; bit 1 of $FF820A reads 1 at 50 Hz and
0 at 60 Hz. The VBL of a display at 60 Hz or in high resolution comes at
a rate other than 50 Hz, so a program with bit 2 set plays from Timer C
on it.

Note: the two fields make the ticks the field at 28 reads, 2,457,600
divided by the prescaler's divisor and by the count; the operating
system's clock, which 4.10 falls back to, is $5 and 192, the divisor 64
and 200 ticks a second.

**4.8 A tick.** Terms: the *accumulator* is a word; the *busy flag* is a
byte, 0 at load; *over* and *done* are two marks, 0 at start (4.7);
`ticks` is the field at 28. From the VBL, one tick a frame from the
second VBL after a start (4.7 step 4). From Timer C, in order:

1. Clear bit 5 of ISRB.
2. Add `rate` to the accumulator.
3. Where the accumulator is below `ticks`, or the busy flag is set,
   return.
4. Set the busy flag; set level 5.
5. While the accumulator is at least `ticks`: subtract `ticks` and
   perform the tick.
6. Clear the busy flag and return.

The tick, in order:

1. Where the pause of 4.6 step 4 is above 0, subtract 1.
2. Where *done* is set, return.
3. Call the core's play.
4. Where the rows left are above 0, subtract 1; where they reach 0, set
   *done* and return.
5. Where `N` is above 1, read the core's state byte through its field at
   24; where bit 1 is set, set *over*.

Version 3 calls the mixed-rate play entry first. It checks the
clock mark before updating the pause and row count. A call that
marks the tune ended sets *over* without counting a row. Every
register is kept.

**4.9 The playing line**: a carriage return, `playing `, the subtune in
two digits, `/`, `N` in two digits, two spaces, and the name of 4.6 step
2 cut or padded with spaces to the screen's width less 16. Note: the
padding covers the line before it.

**4.10 The timer for a rate.** A tool writes the fields at 24, 26 and 28
from the rate R: for `ticks` = R, 2R, 3R and up to 400, the first for
which 2,457,600 / `ticks` is a whole number and equals a prescaler's
divisor times a count of 1 to 256, the prescalers read in the order
SPEC.md 1.9.2 numbers them; the prescaler's nibble goes in the field at
24, the count in the field at 26 as the MFP reads it, 0 for 256, and
`ticks` in the field at 28. Where no `ticks` up to 400 meets that, the
fields are $5, 192 and 200, the operating system's clock, and the
accumulator of 4.8 spreads the rows over the second.

A row then lands every `ticks` / R ticks, and the count returns to zero:
R = 50 is 150 ticks a second and a row every third, R = 60 is 240 and a
row every fourth, and R = 200 is 200 and a row a tick.

**4.11 The ring.** With bit 3 of the flags set, the ring of 2.12 is the
program's BSS: the stub's header of the ring has the BSS's address,
rounded up to even, and the field at 30. Init of 4.7 step 2 is called
with `d1.l` and `d2.l` both `YMXR`, `a0` to `a3` -1, no callbacks, and
`a4` the header; the stub keeps the `a0` init returns, the advance, or -1
where init reports -1. Step 4 of 4.6 calls the advance with `d0.w` 0,
which fills the ring, where the kept address is 0 or above. A tool
reports the first condition met:

| condition | reported as |
|---|---|
| the flags word F of the core under the file has bit 7 clear | `-fill needs an SNDH file on a buffered core, and the core's flags read F: -buffered writes one` |
| the ring's bytes B are under L, the core's `FRAME_MAX` plus 2, or above 65,536 | `-fillB: the ring is L to 65536 bytes, a frame and a wrap at least` |

---

## 5. Driving play, the host's side

**5.1 The player's calls**, three `bra.w` at the player's first bytes,
called in supervisor mode:

| call | in | out |
|---|---|---|
| init, at 0 | `a0` the bound tune (1), even; `a1` the workspace, on a long; in a player assembled with the lookup, `a2` the page area of 5.6, even and at or past the player's last byte, or 0 for a tune whose list counts no page | `d0` 0, or -1 for a bound tune of a condition of 1.5 |
| play, at 4 | `a0` the workspace | `d0` 0, or -1 where the tune has ended (SPEC.md 4): every register of the chip and the MFP is left as it is |
| stop, at 8 | `a0` the workspace | the implicit timers of the claims byte released, each explicit timer the tune has restored, and the registers written as 5.3 lists |

A call clobbers `d0` to `d5` and `a0` to `a5` and keeps `d6`, `d7` and
`a6`. Init reads row 0; each play writes the row the call before it read
and then reads the next.

**5.2 What a host provides.** The workspace: `YMXR_FIXED` bytes, 2,196 to
2,520 by the player's switches (2.2), then the bound tune's field at 12
bytes, on a long. Before init the host keeps, and after stop restores,
what the player writes (5.3): of each implicit timer in the claims byte,
the vector, the nibble of the control register, the enable bit and the
mask bit (Terms). The player keeps and restores each explicit timer
itself, and the host leaves each explicit timer as the player sets it from
a claim to the restore after it. While a tune plays the host has the
address of an `rte` in the vector at $60 (2.7 Note). With the lean tick
the player keeps the MFP's vector register at init and restores it at
stop, and the host leaves it alone between. The host calls init with bit 3
of the MFP's vector register set, software end-of-interrupt mode. Note:
TOS leaves it so. A host calls play once a frame at the tune's rate, the
field at 6 of the bound tune, and calls stop before a second init on one
workspace.

The last 60 bytes of `YMXR_FIXED` are the claims block, which init writes
0 before it reads the claim list:

| offset in the block | bytes | what it is |
|---|---|---|
| 10i, i the effect, 0 to 3 | 4 | the timer's vector: the host's, as a claim read it, while the tune has the timer, and the player's handler a restore replaced while the host has it after a restore |
| 10i + 4 | 1 | the timer's control register as the claim read it |
| 10i + 5 | 1 | the timer's enable register as the claim read it |
| 10i + 6 | 1 | the timer's mask register as the claim read it |
| 10i + 7 | 1 | 0 |
| 10i + 8 | 2 | the host's count of the timer: 0, or 1 to 256, which the host writes between init and stop |
| 40 | 1 | the claimed effects: bit i set from a claim of effect i's timer to the restore after it |
| 41 | 1 | the explicit effects: bit i set where the claim list names effect i |
| 42 | 1 | the claims at init of the claim list |
| 43 | 1 | 0 |
| 44 | 4 | the address of the next entry of the claim list the player performs |
| 48 | 4 | `R` less the row of that entry |
| 52 | 4 | the address of the claim list's end |
| 56 | 4 | the address of the first entry whose row is `RR` or later, where the wrap returns, or of the list's end where every entry is of a row before `RR` |

A host that requires the rate of an explicit timer back at a restore
writes the timer's count to the word at 10i + 8, 256 for a count of 0; a
restore writes it to the data register where it is 1 to 256 (5.3), and
leaves the data register as it is for 0.

**5.3 What the player writes outside the tune.** At init, at level 7, for
each implicit timer in the claims byte: the nibble of its control register
written 0; its vector written with the player's handler; its pending bit
cleared; its enable bit and its mask bit set. At stop, at level 7, for
each: the nibble written 0, the enable bit and the mask bit cleared, the
pending bit cleared; then R8, R9 and R10 written 0, R13 down to R0 written
0, and R7 written $FF. A timer outside the claims byte is left as it is by
both.

For an explicit timer the player makes the writes of init at each claim,
at init for the claims at init and at the end of a play call for an entry
(SPEC.md 3.6, 4.1.1), after it reads the timer's vector, control register,
enable register and mask register into the claims block (5.2), at level 7
with the writes; the vector written is the handler the timer's last
restore replaced, or the player's handler before the timer's first
restore. At each restore, and at stop for each explicit timer the tune
has, at level 7, in place of the writes of stop above: the nibble written
0 and the pending bit cleared; the host's count written to the data
register where the claims block has one, 256 as 0; the vector written as
the claim read it, and the handler it replaces kept in the claims block;
the enable bit and the mask bit set or cleared as the claim read them; and
last the nibble written as the claim read it, the other nibble as it is.
Stop leaves each explicit timer the host has as it is.

**5.4 An SNDH host.** It loads the file on an even address, calls init
with `d0.w` the subtune, 1 to `N`, calls play at the rate of the clock
tag, and calls exit at the end; it reads the end of a tune that plays once
in the state byte (2.4). The clock tag names the clock an SNDH host under
TOS calls play from: `TC` Timer C, and `!V` the VBL, written where the set
claims Timer C or the VBL is selected (3.2, 3.3 step 5). The `FLAG`
letters list the timers the set claims. A host that ticks from a timer
selects one outside those claims. Under `TC` the program of 4 installs a
Timer C handler where its flags and the display select Timer C (4.3, 4.7),
and arms the timer at the `ticks` of 4.10. It adds the rate to an
accumulator on each tick and calls play for each `ticks` the accumulator
reaches (4.7, 4.8). It restores the vector at exit (4.6 step 6). Under
`!V` it calls play from the VBL (4.3). A host of a buffered core (2.12)
also passes a ring's header to init in `a4`, and calls the advance init
returns in `a0` from its main loop; buffered.md describes the host's side.

**5.5 A player that reads a row through a displacement.** A tick reads
its row through a signed word displacement from the instruction that
reads it, 12 cycles less a tick that writes a row than an absolute
address costs ([performance.md](performance.md)). Every row of every
source is within 32,767 bytes of the player's handlers: init measures
each source against them and reports -1 for one further off (1.5 step 5).
The layouts of 1.3 and 3.1 put a tune's DTX1 tables beside its header and
a set's subtunes beside the core, so a host that loads one file and
passes the player a tune inside it meets the requirement. A host that
loads the player and the tune separately places them within that reach,
or assembles the player with `YMXR_PCREL=0`, whose ticks read an absolute
address and reach any offset.

**5.6 The page area.** A tick through a transformation reads its entry
through a signed word displacement whose low byte is the source's key
and whose high byte selects a page of 256 bytes, so the page is within
32,767 bytes of the handler and on an offset modulo 256 the handler
fixes, one for each effect. Init (1.5 step 6) reads the list of 1.1, P
pages, the transformation count T, Q the pairs of an effect and a form
the list names, and the area at `a2`, whose reach R is 32,767 bytes past
the player's first handler less `a2`. F is the pages of an effect's
fallback, 2 for each bank of handlers: 2, and 4 with the deferred start
in. X is the most pages with QT + 255 + 256 X at most R; k is P where P
is at most X, and otherwise the most k below P with k + F d at most X, d
the effects of an entry k or later of the list; where none is, the area
does not fit. The first k entries are the pages filled, and each effect
of an entry k or later has a fallback. The area begins with a table of T
bytes for each effect and form the list names, effect 0's first and each
effect's in the order of the forms: byte n - 1 is the page of
transformation n, in 256 bytes from the effect's reference, and 0 for a
transformation outside the pages filled. Past the Q tables, each
effect's pages filled follow one after another, in the list's order,
then its F fallback pages, from the least offset at or past QT on the
effect's offset modulo 256, plus 256 bytes for each page of every effect
whose offset past QT modulo 256 is lower. The area ends within QT + 255
+ 256 (k + F d) bytes. A start and a remap read the page byte of their
transformation in the table of their form and copy no entry; one whose
table has 0 copies the transformation at the frame into its effect's
fallback page that no handler reads, two pages a bank, at the costs
[performance.md](performance.md) lists. Note: the area and a tune's
sources share the reach (5.5), so a fallback of a tool's file is on the
core that reads an absolute address.

Note: the tools that write the files of this document are
`bin/ymxr-multi`, `bin/ymxr-bind`, `bin/ymxr-sndh` and `bin/ymxr-prg`,
and `bin/ymxr-layout` writes the record of 6 ([tools.md](tools.md)).

---

## 6. What a reader reports

**6.1 The record.** A reader reads a file this document defines and
reports its parts, one a line: lines of JSON in US-ASCII, one part a
line, each line free of spaces but for those inside a text, integers in
decimal, the keys of each object in the order this section lists them,
and a line feed, byte 10, ending every line. An `at` is an offset from
the file's first byte, and so is every other offset the record reports
but for `table`, which 6.3 defines. A text of the record is UTF-8 read
out, each character above $7E escaped `\uXXXX`, its code point in four
hexadecimal digits, lower case; a byte sequence outside UTF-8 reads as
U+FFFD, the replacement character, and escapes as `\ufffd`.

The first line is `{"kind":"K","bytes":F}`, F the file's bytes and K the
first kind of the four the file meets, read in this order: `multi` where
bytes 0 to 3 are `YMXM` (0.2), `bound` where they are `YMXB` (1.2),
`program` where the word at 0 is $601A (4.4), and `sndh` where bytes 12 to
15 are `SNDH` (3.1). The lines after it are those of the section of 6.2 to
6.5 for its kind, in the order that section lists them. Where the file
meets none of the four, report `not a file BINARIES.md defines: no YMXM,
YMXB, $601A or SNDH` and stop; where it breaks a rule of 0.4 or 4.5,
report that line alone and stop.

**6.2 A multi file** (0.2), after the first line:

- `{"part":"header","version":V,"tunes":N}`, the fields at 4 and 6.
- a line a tune, 1 to `N`, in order: `{"part":"tune","number":i,"at":A,
  "bytes":B,"name":"T"}`, A and B of entry i and T its name (0.3, 0.4).
  A name is JSON text, its UTF-8 read out.

**6.3 A bound tune** (1.2), after the first line:

- `{"part":"header","version":V,"rate":H,"effects":E,"sources":S,
  "stateblock":B,"image":I,"table":C}`, the fields at 4, 6, 8, 9, 12, 16
  and 20, I the field at 16 plus the tune's first byte, which 3.1 patches
  for a subtune of an SNDH file, so that I is the image's offset there,
  and C the field at 20 as the file has it, an offset from the image's
  first byte. Where V is 10, or 11 with bit 5 of E set,
  `,"transformations":X` follows, X the field at 24 plus the tune's first
  byte, which 3.1 patches as it patches the field at 16; where V is 11,
  `,"cuts":Q` ends the line, Q the field at 28 plus the tune's first byte.
- `{"part":"claims","at":P,"count":N,"bytes":B}` where bit 5 of byte 10 is
  set, P the end of the source index, N the word at P and B 4 + 6N: the
  claim list (1.2).
- `{"part":"cuts","at":Q,"count":U,"bytes":B}` where V is 11, U the word
  at Q and B 2 + 8U: the cut index (1.3).
- a line a source, 1 to `S`, in index order: `{"part":"source",
  "number":i,"at":A}`, A bits 30 to 0 of the index entry, at 24, at 28
  where V is 10 and at 32 where V is 11, plus the tune's first byte.
- `{"part":"image","at":I,"bytes":B}` where the field at 16 is above 0, B
  the file's bytes less I, or X less I where V is 10 or 11 and the field
  at 24 is above 0: the image of a bound tune written alone (1.3). A bound
  tune of a set has that field written 0 (1.4), and the line is in the
  record of the SNDH file instead (6.4).
- `{"part":"transformations","at":X,"count":T,"bytes":B}` where V is 10 or
  11 and the field at 24 is above 0, T the word at X and B the file's
  bytes less X, the block, its list and its pad: the transformation block
  of a bound tune written alone (1.3).

**6.4 An SNDH file** (3.1), after the first line:

- `{"part":"entry","to":[a,b,c]}`, the three `bra.w` of 3.1 at 0, 4
  and 8 from the SNDH file's first byte, and a, b and c their targets:
  for the one at E, E + 2 + the word at E + 2, read signed, an offset
  like every other the record reports and counted from the file's first
  byte.
- a line a tag, in the order they are, from 16 to `HDNS` (3.2), each
  tag as long as 4.5 step 2 reads it, a zero byte where a tag name would
  begin skipped, A its first byte:
  `{"part":"tag","name":"TITL","at":A,"text":"T"}` for `TITL`, `COMM`,
  `CONV` and `FLAG`, T the bytes after the four of the name to its zero
  byte; of `FLAG` that is the whole text 3.2 writes, its `~` and its `y`
  among it, and the letters 4.5 step 2 keeps are the tool's reading,
  outside the record; `{"part":"tag","name":"##","at":A,"count":N}`, N
  the number its two digits spell;
  `{"part":"tag","name":"TC","at":A,"rate":H}`, or `!V` in place of
  `TC`, H the number the leading decimal digits after the two of the
  name spell; `{"part":"tag","name":"FRMS","at":A,"frames":[...]}`, the
  `N` longs, unsigned;
  `{"part":"tag","name":"!#SN","at":A,"names":[...]}`, the `N` names in
  subtune order, each read to its zero byte from the byte after the
  offset words (4.5 step 2);
  `{"part":"tag","name":"TIME","at":A,"seconds":[...]}`, the `N` words,
  unsigned; and `{"part":"tag","name":"HDNS","at":A}`, last.
- `{"part":"core","at":H,"version":V,"binds":R,"fixed":F,"flags":G,
  "state":S,"subtunetable":U,"work":W}`, H the core's first byte,
  as 3.1 defines, the fields at 16,
  18, 20, 22, 24, 28 and 32 (2.2), S, U and W each plus H. Where bit 4
  of the flags is set, `,"pages":P` ends the line before the brace, P
  the field at 36 plus H, or 0 where the field is 0.
- `{"part":"pages","at":P,"bytes":B}` where the field at 36 is above 0,
  P as the core line reports it and B the bytes from P to U: the page
  area (3.1).
- `{"part":"subtunes","at":U,"tunes":[...]}`, U as the core line
  reports it, H among it; the word `N` at U and the `N` longs after it,
  each plus H (2.5).
- a line a subtune, 1 to `N`, in order: `{"part":"tune","number":i,
  "at":A,"bytes":B,"version":V,"rate":R,"effects":E,"sources":S,
  "stateblock":D,"image":I,"table":C}`, A the offset subtune i has in the
  subtune table, plus H, the fields of 1.2 read at A as 6.3 reads them,
  `transformations` and `cuts` among them as 6.3 has them, its image and
  transformations lines left out, and B the bytes to the next subtune, or,
  for the last, to the first shared source table where present and to the
  first image otherwise; then the claim list line, the cut index line and
  a line a source of that subtune, as 6.3 defines them, each `at` bits 30
  to 0 of the index entry plus A.
- `{"part":"sourcepool","at":P,"bytes":B}` where a source index entry
  of a subtune before the last points at or past the next subtune. P is
  the lowest such offset and B counts to the first image.
- a line an image: `{"part":"image","number":i,"at":I}`, one line for
  each distinct offset the subtunes name, in increasing order of offset,
  i counting from 1.
- `{"part":"workspace","at":W,"bytes":B}`, W as the core line reports
  it, H among it, and B the bytes from W to the end of the SNDH file,
  the workspace being last in it (3.1).

**6.5 A program** (4.4), after the first line:

- `{"part":"prg","text":B}`, the long at 2.
- `{"part":"stub","at":28,"bytes":S,"version":V,"subtunes":N,
  "flags":G,"rate":H,"rows":R,"core":C}`, the fields at 8, 10, 12, 14,
  16 and 20 counted from 28 (4.2), S the stub's bytes, the SNDH file's
  first byte less 28, and C the core's offset plus the SNDH file's first
  byte. V is the field as the file has it, and
  `"prescaler":P,"count":K,"ticks":T`, the fields at 24, 26 and 28, end
  the line where V is 2 or above; a program of a release before those
  fields reads 1 and ends its line at `core`.
- `{"part":"sndh","at":A}`, A the SNDH file's first byte: the lowest
  even offset, 28 or above, where bytes A + 12 to A + 15 are `SNDH`.
- the lines 6.4 defines for the SNDH file at A, the first line of 6.1
  left out, and these counted from the program's first byte: the entry
  line's `to`, every `at`, the core line's `state`, `subtunetable` and
  `work`, the subtunes line's `tunes` and a tune line's `image`. Every
  other value of those lines is as the SNDH file has it, and the offsets
  of 4.5 count from that file's first byte. The SNDH file ends at 28 plus
  the long at 2, the relocation table after it (4.4), and the
  workspace's `bytes` counts to that end.
