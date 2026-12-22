# The YMXR binaries

Use [section 5](#5-driving-play-the-hosts-side) to call the player.
Use [section 6](#6-what-a-reader-reports) to inspect a file.

| Object | Contents |
|---|---|
| [Multi file](#0-the-multi-file) | Named tune files in subtune order |
| [Bound tune](#1-the-bound-tune) | Tune data prepared for the player |
| [SNDH core](#2-the-sndh-core) | Player and host interface |
| [SNDH file](#3-the-sndh-file) | Tags, core and subtune data |
| [TOS program](#4-the-program-stub) | Program stub followed by SNDH |
| [Host player](#7-the-host-player-and-the-host-tune) | One player for tunes a host loads, as in a game |
| [Host tune](#7-the-host-player-and-the-host-tune) | One tune for a host player |

**Conventions.** Ranges are inclusive. Use big-endian words (two
bytes) and longs (four). `$` marks hex. Offsets count bytes from
file or block start as indicated. even(A) and align(A) round up to
multiples of 2 (even) and 4 (on a long), preserving aligned inputs.

In messages i is an ordinal and capitals denote decimal numbers.
Clause numbers refer here unless qualified. `Note:` marks commentary.

**Roles.** Tools combine tunes and assembled binaries (2.1, 4.1).
On error report the specified line and exit 1. SNDH hosts, including
the stub, load at an even address and call three entries (5.4).
The core supplies player resources (5.2) and calls the player (5.1,
SPEC.md 4 and 5).

**Terms.** A *set* comprises one SNDH file's *subtunes*, numbered
from 1 in table order (2.5).

An *image* contains DTX reader code then one or more DTX3 to DTX6
tables (DTX, abi.md 1). The 28-byte *format block* at 16 specifies
*state block* bytes per table at +4. DTX5 and DTX6 include a stack of
open calls per live column (DTX, abi.md 3).

A tune *claims* the timers its effects run. Effects used and initial
claims use effect order (SPEC.md 2.3, 3.6). The core's *claims byte*
uses timer order.

| Timer | Effect number and initial claim bit | Claims byte bit |
|---|---|---|
| A | 0 | 0 |
| B | 2 | 1 |
| C | 3 | 2 |
| D | 1 | 3 |

The MC68901 registers are as follows.

| timer | vector | control register, its nibble | data register | enable, pending, in-service, mask registers | bit |
|---|---|---|---|---|---|
| A | $134 | TACR $FFFA19, bits 3 to 0 | $FFFA1F | IERA $FFFA07, IPRA $FFFA0B, ISRA $FFFA0F, IMRA $FFFA13 | 5 |
| B | $120 | TBCR $FFFA1B, bits 3 to 0 | $FFFA21 | IERA, IPRA, ISRA, IMRA | 0 |
| C | $114 | TCDCR $FFFA1D, bits 7 to 4 | $FFFA23 | IERB $FFFA09, IPRB $FFFA0D, ISRB $FFFA11, IMRB $FFFA15 | 5 |
| D | $110 | TCDCR $FFFA1D, bits 3 to 0 | $FFFA25 | IERB, IPRB, ISRB, IMRB | 4 |

<a id="the-parts-in-memory"></a>

## The parts in memory

[![At each frame the player writes a row of the tune from the workspace to the chips, and at each timer tick a handler writes a row of an uncompressed source to the YM2149](memory.svg)](memory.svg)

The figure is the program of one tune (4.4). The other outputs have the
same parts in another order, and add those with a thick border.

[![A set adds a front and a room, buffered playback a ring of frames, and a game has one player for tunes it loads](memory-outputs.svg)](memory-outputs.svg)

A tune that maps values also has a page area after the player and a
transformation block after the packed table (3.1).

---

## 0. The multi file

**0.1** A multi pairs N named tune files (SPEC.md 3.3) in SNDH
subtune order (0.4, 3.3). Readers use tune files (SPEC.md 7),
players bound tunes (1).

**0.2 Layout.**

| offset | bytes | what it is |
|---|---|---|
| 0 | 4 | `YMXM` |
| 4 | 2 | Highest bound version (1.1), minimum `$0009`, maximum `$000B` |
| 6 | 2 | N tunes (1 to 99) |
| 8 | 8N | Entries 1 to N, each two signed longs (file offset A, byte count B) |
| 8 + 8N | M | Names 1 to N (0.3) |
| align(8 + 8N + M) | Variable | Unchanged tune files in order |

**0.3** Use UTF-8 names, possibly empty (3.2), with one terminating
zero each and none embedded. M includes terminators. Zero-pad to a
long after all names and after every tune including the last.
Exclude padding from B.

<a id="multi-errors"></a>

**0.4 Reading.** Readers accept versions 7 to 16. Writers emit 9 to 11
(0.2). Entry i selects bytes A through A + B - 1. Read names from
`8 + 8N` to successive zero bytes or file end.

Report the first error in table order. F is file size. Replace
`<versions>` with `7, 8, 9, 10, 11, 12, 13, 14, 15 or 16`.

| condition | reported as |
|---|---|
| F < 8 or bytes 0 to 3 differ from `YMXM` | `not a YMXM file` |
| Version V from 3 to 6 (SPEC.md 3.3.5) | `version V has DTX2 tables, and this reads <versions>: write the tunes again with ym-to-ymxr or ymxs-to-ymxr` |
| Version V outside 3 to 16 | `version V is not <versions>` |
| `N` is outside 1 to 99 | `N tunes, and a multi file has 1 to 99` |
| 8 + 8N > F | `the entries of N tunes end past the file's F bytes` |
| Entry i has A < 0, B < 0 or A + B > F | `tune i is at A for B bytes, and the file has F` |

**0.5 Writing.** Check counts in table order, then read each file
(SPEC.md 3.3). Report the first error. On success write layout 0.2.

| condition | reported as |
|---|---|
| M names for N tune files, M other than N | `M names for N tunes` |
| zero tune files | `no tunes: a multi file has one at least` |
| N tune files, N above 99 | `N tunes, and a multi file has 99 at most` |

---

## 1. The bound tune

**1.1** Replace the tune table with a DTX image using the same unit
and DTX3 copies flag (DTX, SPEC.md 2.4 to 2.7, abi.md 1). Match
unpacked rows byte for byte. Preserve effects byte and versions
7 to 11. For versions 12 to 16 use the first matching layout.

| Effects byte | Bound version |
|---|---|
| Bit 6 set | 11 |
| Bit 5 set and bit 6 clear | 10 |
| Otherwise | 9 |

**Sources.** Bound S counts DTX1 tables. For effects bit 7 subtract
one from file S and omit the final zero index entry. Preserve source
numbers. Copy uses bound S + 1 even for S = 0 (SPEC.md 3.1.7).

**Byte 10.** Clear bits 7 to 4, which are bits of the name offset in a
tune file through version 15. Then set the flags below in every bound
version.

| Bit | Set when |
|---|---|
| 7 | Sync enabled, tune file versions 13 to 15 or version 16 with bit 15 of the word at 10 set (SPEC.md 1.12) |
| 6 | Sync length columns present, version 15 or version 16 with bit 14 of that word set |
| 5 | Nonempty claim list (SPEC.md 3.6) |
| 4 | Bar present, version 16 with bit 13 of the word at 10 set (SPEC.md 1.13) |

**Claims.** After the source index copy the version 16 list or one
generated for implicit timers in any version (tools.md 4.8). Omit
if initial claims and entry count are both zero.

**Transformations.** For effects bit 5 copy the *transformation block*
unchanged from O through M - 1. Read O at tune offset 16. M is
the maximum of O + 2 + 4T and all P + 2 + E (SPEC.md 3.4.2).
Only the header pointer changes on relocation.

At block offset M - O append the *list*. Write `YP`, byte N (0 to
255), then N three-byte entries in SPEC.md 3.4.4 order. Use at most
the first 255 pages. Each entry is effect (0 to 3), form (0 to 2),
transformation (1 to T). Missing tag means absent list. Index-only
readers skip it.

**Cuts.** For bound version 11 copy bytes Q through Q + 8U + 1
unchanged. This *cut index* starts at Q (tune long at 20) with
word U (SPEC.md 3.5.2).

**1.2 Layout.** Numbers after field names identify bound versions.

| Bound field | offset | bytes | what it is |
|---|---|---|---|
| Magic | 0 | 4 | `YMXB` |
| Version | 4 | 2 | `$0007`, `$0008`, `$0009`, `$000A`, `$000B` (1.1) |
| Rate | 6 | 2 | Original rate in Hz |
| Effects | 8 | 1 | Original effects byte |
| Sources | 9 | 1 | `S`, the number of source tables (1.1) |
| Flags | 10 | 2 | Copy bytes 10 and 11, then write the flags to bits 7 to 4 (1.1). Read only those four bits. |
| State | 12 | 4 | Unsigned state size in bytes, from image format block +4 |
| Image | 16 | 4 | Signed image offset after DTX1 tables (1.3) or SNDH subtunes (3.1) |
| Table | 20 | 4 | Unsigned image-relative offset. Use format block +8 for one table, packager offset otherwise (1.4). |
| Index 7 to 9 | 24 | 4`S` | Sources 1 to `S`, one long each. Bits 30 to 0 encode unsigned DTX1 offset, bit 31 marks counted (SPEC.md 3.1.6). |
| Map 10 | 24 | 4 | Signed transformation block offset after the image (1.3) or SNDH images (3.1) |
| Map 11 | 24 | 4 | As in 10 for effects bit 5, else 0 |
| Index 10 | 28 | 4`S` | As in 7 to 9 |
| Cuts 11 | 28 | 4 | Signed cut index offset after the source index (1.3) |
| Index 11 | 32 | 4`S` | As in 7 to 9 |
| Claims | | | Claim list if byte 10 bit 5 is set (1.1) |
| Cut index | | | Version 11 only (1.1) |
| Source tables | | | Unchanged DTX1 tables 1 to `S` |
| Table image | | | Standalone only |
| Transformations | | | Standalone block and list in version 10 or in version 11 with effects bit 5 set (1.1) |

Align each part after the source index to a long, including each
DTX1 table. Keep claims and cuts per subtune even with shared tables
(3.1). Read cuts on starts and recuts, claims at call end.

Place sources before the image for 32,767-byte reach (5.5).
Transformation blocks follow the image. Frames use them to prepare
pages. Ticks read only pages and sources.

**1.3 Standalone.** Package one table per image. Follow 1.2,
copying tune bytes 6 to 11 with the indicated adjustments.

1. Copy format fields +4 and +8 to 12 and 20.
2. Start the index at I = 24 (7 to 9), 28 (10) or 32 (11).
   Append any claims at I + 4S.
3. For version 11 append the cut index and store its offset at 28.
4. Append DTX1 tables in order. Update offsets preserving bit 31.
5. Append the image and store its offset at 16.
6. If mapped, append the transformation block with list, store its
   offset at 24 and align the end to a long.

**1.4 A set.** Group tables by *shape* in first-use order. Variant,
unit `k`, width `W`, columns `C` and period multiple fix the shared
period (DTX, SPEC.md 1, 2.4, abi.md 4). Each table defines its ring.
Include copy code if any table uses copies (DTX, abi.md 5). Behind a
front, tables of one variant, unit and width are one group (3.5).

Package one image per group in tune order. Set field 20 to the
table header offset within the image. Omit images and transformation
blocks from 1.2. Zero their offsets (16 and, if applicable, 24)
until placement in 3.1.

**1.5 Init checks.** Follow this order (5.1). Return -1 on first
failure.

1. Require `YMXB` and version `$0007` through `$0009`, or through
   `$000B` with lookup (2.1, SPEC.md 3.3.5).
2. Read image offset at 16 and effects at 8. Apply step 2 checks
   below. For byte 10 bit 7 use sync for R0 to R5 (SPEC.md 4.4.1).
   Read lengths from columns if bit 6 set, otherwise coarse bit 4
   (SPEC.md 1.12.2). Skip the last column for bit 4 (SPEC.md 1.13).
3. Reject image byte 19 below 3. Supported variants are DTX3 to DTX6
   (SPEC.md 3.3.3).
4. Read table offset at 20, then `R` at header bytes 4 to 7 and
   `RR` at 10 to 13 (DTX, SPEC.md 1).
5. Read S at 9 and the index. Read R and RR per source, rows from
   byte 16. Reject unreachable displacement reads (5.5). Effects
   bit 7 assigns S + 1 to frame values, initially 0 (SPEC.md 3.1.7).
6. With lookup in version 10 or mapped 11, require a tagged list
   with valid entries. If nonempty require even `a2` at or
   beyond the player's last byte with space for fallback (5.1, 5.6).
   Leave the area unchanged on failure. Otherwise fill pages.
7. For byte 10 bit 5 read the list after the index. Record initial
   claims, list end and first entry at or after RR for wrap (SPEC.md
   3.6, 4.5). Claim in SPEC.md 4.1 step 6 order.
8. Return 0.

**Step 2 checks.** Reject the following combinations.

| Build | Condition |
|---|---|
| Without deferred starts | Bit 4 set |
| Without lookup | Bit 7 set (SPEC.md 3.1.7) |
| With lookup | Bit 5 set in versions 7 to 9 |
| With lookup | Bit 5 set in version 11 and offset 24 contains 0 |
| With lookup | Bit 6 differs from the version 11 indicator (1 for 11, 0 otherwise) |

The host uses field 6 for the clock (5.4) and field 12 for workspace
size (5.2). The player skips both fields and all of field 10 except bits
7 to 5 of its first byte.

---

## 2. The SNDH core

**2.1** A core contains position-independent player code and three
entry points (2.7 to 2.9). One source builds 96 cores, 64 combinations
of six switches plus 32 buffered variants. Select by name and check
the flags word (2.3, 2.10). A set can have a front before its core
(3.5).

- PC-relative reads are the default. `-abs` sets `YMXR_PCREL=0`.
- `-raster` enables the raster monitor (`YMXR_PERF=1`).
- `-lean` selects lean ticks (`YMXR_NEST=0`, `YMXR_AEOI=1`).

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

Append suffixes in this order before `.bin`. Add the flag for each
suffix (2.3). The eight base cores yield 16 with the deferred variants,
32 with lookup variants and 64 with callbacks. Only the 32 without
lean ticks also have buffered variants.

| Suffix | Flag | Feature |
|---|---:|---|
| `-defer` | 8 | Deferred start |
| `-map` | 16 | Lookup, cuts and copy from frame |
| `-cb` | 64 | Callbacks (2.11) |
| `-buf` | 128 | Ring (2.12) |

Each byte increase is relative to the file with the final suffix
removed. The reach loss counts the four bytes after each handler end
in the lookup core. A dash marks an unlisted figure.

| Core file | Flags | Extra bytes | Reach lost in bytes |
|---|---:|---:|---:|
| `YMXR_sndh-defer.bin` | 12 | 4,962 | - |
| `YMXR_sndh-map.bin` | 20 | 19,194 | - |
| `YMXR_sndh-defer-map.bin` | 28 | - | - |
| `YMXR_sndh-cb.bin` | 68 | 638 | - |
| `YMXR_sndh-map-cb.bin` | 84 | 924 | 512 |
| `YMXR_sndh-buf.bin` | 132 | 6,068 | - |
| `YMXR_sndh-defer-map-buf.bin` | - | 19,622 | - |
| `YMXR_sndh-perf-abs-defer-map-cb-buf.bin` | 217 | - | - |

Without callbacks handlers end in `rte`. Init ignores `d1.l` and
`d2.l` for callbacks (see 2.7 for buffered input). Link buffered
cores for the set unless `-carried` selects the full core (LINKER.md).

**Lookup layout.** Field 26 locates the first handler. Frame code
and buffered installers precede it. From there allow only handlers
(sync first), installers and padding. Align each lookup handler's
page displacement to its effect's offset modulo 256. For deferral
duplicate non-sync handlers in a second bank a multiple of 256 bytes
after the first copied handler. Pages and fallbacks follow the core
(3.1, 5.6).

All cores support claim lists (1.5 step 7, SPEC.md 4.1.1). Claim implicit
timers at init and release at stop. Save explicit timers on claim
and restore on request or stop (2.7, 2.8, 5.3).

Release 0.26.0 added 32 embedded cores with `-lazy` before `.bin`
and flags bit 5 set. Since 0.27.0, `-lazy` adds claim list entries
(tools.md 4.8) and leaves bit 5 clear.

**Core selection.** Include requested features plus deferral for
effects bit 4 and lookup for bit 5, 6 or 7 across all subtunes.
Measure from core start plus field 26 (0 without lookup or ring)
to the end of bound tunes and sources. Default to PC-relative reads
within 32,767 bytes. Beyond that write a room for a set (3.5), or
select absolute reads where the room is past the reach too (5.5).
Honour explicit modes and report reach errors (2.10).

**2.2 Layout.** Count offsets from core start.

| Core field | offset | bytes | what it is |
|---|---|---|---|
| Init | 0 | 4 | `bra.w` to init (2.7) from SNDH entry triple |
| Exit | 4 | 4 | `bra.w` to exit (2.8) |
| Play | 8 | 4 | `bra.w` to play (2.9) |
| Magic | 12 | 4 | `YMXS` |
| Version | 16 | 2 | 1 |
| Maximum version | 18 | 2 | 9 by default, 11 with lookup (2.1) |
| `YMXR_FIXED` | 20 | 2 | Bytes before the state block (table below) |
| Flags | 22 | 2 | See 2.3 |
| State | 24 | 2 | State byte offset (2.4) |
| Handlers | 26 | 2 | Unsigned reach origin for sources and pages (2.1, 5.6). First handler offset with lookup or buffering, else 0. |
| Subtunes | 28 | 4 | Subtune table offset (2.5) |
| Workspace | 32 | 4 | Workspace offset (2.6) |
| Pages | 36 | 4 | Lookup page offset (3.1), 0 for all lists empty. Lookup only. |
| Frame | 36 | 2 | Buffered `FRAME_MAX` without lookup (2.12) |
| Frame with lookup | 40 | 2 | Buffered `FRAME_MAX` with lookup (2.12) |

The tool patches the subtune, workspace and page offsets from zero.
Workspace sizes in bytes. Use the same row for either addressing mode
unless an absolute row follows. The monitor leaves all sizes unchanged.

| Switches | Fixed | Buffered fixed | Buffered `FRAME_MAX` |
|---|---:|---:|---:|
| Base | 2,196 | 3,616 | 602 |
| Defer | 2,372 | 3,944 | 634 |
| Map | 2,344 | 4,892 | 1,126 |
| Map, absolute | 2,344 | 5,036 | 1,198 |
| Defer and map | 2,520 | 5,788 | 1,422 |
| Defer and map, absolute | 2,520 | 5,980 | 1,518 |
| Monitor increment | 0 | 0 | 0 |

Descriptor bytes run from 12 to 35, through 39 with lookup.
Buffering extends the end to 37 or 41 respectively. Patched offsets
are even and relative to core start.

**2.3 Core flags.** See [cycle counts](performance.md) and 5.2 for
host requirements. If a tune requires Defer or Map and the core
lacks it, init reports -1 (1.5).

| Core flag | Bit | Build and behaviour | Host requirement |
|---|---|---|---|
| Monitor | 0 | `YMXR_PERF=1`. Tick handlers change the background colour. | Mark individual ticks. |
| Lean | 1 | `YMXR_AEOI=1` requires `YMXR_NEST=0`. Ticks retain entry level. Init clears MFP vector bit 3 for automatic end of interrupt. Stop restores it. | Preserve the vector register. Run MFP handlers at entry level throughout with in-service bit clear. |
| PC-relative | 2 | `YMXR_PCREL=1` (default). Signed word displacement from the read instruction saves 12 cycles per tick writing a row. | Bound tunes and sources end within 32,767 bytes of core start plus field 26 (2.1, 2.10, 5.5). |
| Defer | 3 | `YMXR_DEFER=1`. Frame arms the start. The tick reading the last row of the current cut performs it (SPEC.md 4.8). | Required for effects bit 4. |
| Map | 4 | `YMXR_MAP=1`. Reads bound versions through 11. Lookup ticks write transformed entries. Supports starts under cuts, recuts and copy from frame (SPEC.md 1.10, 1.11, 3.1.7). | Required for effects bits 5, 6 or 7 (tune versions 10, 11 and 12 onward). |
| Lazy | 5 | Clear since 0.27.0. In [0.26.0](lazy.md) `YMXR_LAZY=1` saved vector, control, enable and mask one call before first use and restored them at stop. | Leave each timer unchanged from claim to exit. |
| Callbacks | 6 | `YMXR_CALLBACKS=1`. Init reads callbacks (2.7). Handler paths reserve four bytes after `rte` (2.11). | Callbacks preserve modified registers and end in `rte`. |
| Ring | 7 | `YMXR_BUFFERED=1`. Init returns advance in `a0`. Advance prepares slots. Play executes one slot (2.12). | If supplied, reserve header and ring from init to exit. Call advance outside play. |
| Front | 8 | Set in the descriptor of a front, clear in the core after it (3.5). | None. |

**2.4 State byte.** Field 24 locates state. Bit 0 marks playback
from init step 8 to exit step 1. Play sets bit 1 on player result
-1 (SPEC.md 4). Check this bit for end since play preserves all
registers. Bits 7 to 2 are zero.

**2.5 Subtune table.** At the offset in field 28 read word N then N
unsigned long offsets to bound tunes from core start, in subtune
order 1 to N (3.1).

**2.6 Workspace.** Start at align(core address + field 32). Reserve
`YMXR_FIXED` bytes then image state. End the file with
align(field 20 + largest state block) + 2 zero bytes for alignment
at any even load address (3.1).

**2.7 Init.** Pass subtune s in `d0.w`. Preserve all registers
except buffered `a0`. With `YMXR` ($594D5852) in both `d1.l` and
`d2.l`, callback cores read A to D addresses from `a0` to `a3` (2.11)
and buffered cores read the ring header pointer from `a4` (2.12).

1. If state bit 0 is set, perform exit steps 1 to 4 (2.8).
2. At level 7 save four timer vectors, TACR, TBCR, TCDCR, IERA,
   IERB, IMRA and IMRB. Save vector $60 and install `rte` there.
3. Replace s outside 1 to N with 1. Add entry s to core address
   for the bound tune.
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
8. Set state byte to 1. Buffered cores return advance in `a0` (2.12).

Note: clearing pending or enable between MFP request and 68000
acknowledgement cancels the tick. Acknowledgement in progress
completes even at level 7, causing exception 24 at $60.

**2.8 Exit.** Preserve all registers. Return if state bit 0 is clear.

1. Clear state byte.
2. Call player stop with workspace in `a0` (2.7 step 4, 5.1).
3. At level 7 restore vector $60 from init step 2.
4. At level 7 restore timers in the claims byte in A, B, C, D
   order. Restore vector and control nibble, preserving the other
   nibble. Clear pending. Reinstate saved IER and IMR bits that
   were set. Player stop cleared both (5.3).

Step 4 preserves unlisted timers and data registers. Reads return
the live count, writes set reload. Hosts must write the known count
to restore the rate. For explicit timers supply it in workspace
before exit (5.2). Stop restores only those still owned by the tune.

**2.9 Play.** Preserve all registers. Return if state bit 0 is clear.

1. Write $DF to ISRB to clear only Timer C's in-service bit 5
   (SPEC.md 2.3.2).
2. Call player play with workspace in `a0` (5.1). On -1 set state
   bit 1. Buffered cores execute one slot (2.12).

Note: in software end-of-interrupt mode, step 1 permits Timer D
and lower priorities during play from Timer C. The host can clear
bit 5 again afterwards. For VBL calls it is already clear.

<a id="core-errors"></a>

**2.10 Core errors.** Before writing SNDH, report the first matching
condition below. F is the flags word at 22.

| Condition | Message |
|---|---|
| Under 36 bytes, under 40 with F bit 4 set, or bytes 12 to 15 differ from `YMXS` | `not an SNDH core: no YMXS at 12` |
| Descriptor V at 16 differs from 1 | `the core's descriptor is version V, and this writes 1` |
| Version V at 18 below required bound version W | `the core reads bound tunes to version V, and this binds at W` |

For the first missing flag, prefix the message with
`the core's flags at 22 read F, and `.

| Required by | Missing bit | Message suffix |
|---|---|---|
| Raster monitor | 0 | `the raster monitor asked for needs bit 0 set` |
| Lean tick | 1 | `the lean tick asked for needs bit 1 set` |
| PC-relative reads | 2 | `the row read through the program counter asked for needs bit 2 set` |
| Any subtune with effects bit 4 | 3 | `a subtune that defers a start needs bit 3 set` |
| Any subtune with effects bit 5, 6 or 7 | 4 | `a subtune that maps a value, cuts a source or copies from frame needs bit 4 set` |
| Callbacks | 6 | `the callbacks asked for need bit 6 set` |
| Buffered play | 7 | `the ring asked for needs bit 7 set` |

Finally, use F for field 26. Measure B from core start + F to the
end of bound tunes and sources for PC-relative reads (5.5). Report
the first two messages only where a room is past the reach too (3.5). For
lookup, measure to the end of the minimum page area for each subtune,
including tables and each effect's fallback (5.6).

| B exceeds 32,767 | Message |
|---|---|
| PC-relative, F = 0 | `the tunes end B bytes past the core's first byte, and a tick that reads a row through the program counter reaches 32767` |
| PC-relative, F > 0 | `the tunes end B bytes past the core's first handler, at F, and a tick that reads a row through the program counter reaches 32767` |
| Lookup | `the page area ends B bytes past the core's first handler, at F, and a tick's page read reaches 32767` |

**2.11 Callbacks.** With flags bit 6 (2.3) reserve four bytes after
each handler's final `rte`. Init (2.7) replaces each exit with
`jmp (xxx).l` for a used timer with nonnegative callback address.
Use `rte` for negative addresses (pass -1), unused timers or missing
`YMXR` signatures in `d1.l` or `d2.l`.

After end of interrupt, enter at the handler's final level with
tick-entry data and address registers. Preserve all registers and
return with `rte`. Add 12 cycles for the jump plus callback cost.

Note: after a level drop any timer can interrupt the callback at
level 5, including on all counted pass endings with buffering and
deferral (performance.md).

**2.12 Buffered cores.** Flags bit 7 (2.3) selects buffering.
Init applies initial claims (5.3) and empties the ring. Each
*advance* runs the frame procedure (SPEC.md 4), advances DTX and
models ticks ahead of play. A *slot* contains register values and
68000 code for other writes. Play executes one slot per frame.

Advance writes only workspace and memory accessible to ticks after
frame redirection. Preserve chip, MFP, vectors and handlers.

For an external *ring of slots* supply an even-aligned ring and
24-byte even-aligned header from init to exit.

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

Before init set address, B, both parts of L and G. Zero L selects
L0 = 2,457,600 MFP cycles / tune rate. Zero G disables near-event
tests. Init clears bytes 8 to 15.

Compute maximum slot size S per subtune from bound bytes 8 and 10
(1.1) and G. Slot i begins at i × S. Use floor(min(B, 32,766) / S)
slots. Return -1 for fewer than two (2.7 step 6). Without a host
ring use two S-byte workspace slots within 2 × `FRAME_MAX`, L0
and G = 0.

Start with the frame. For each set bit 0 to 3 of byte 8, add the
longest path from row i of the second table. Read i from bits 6 to 4
of byte 8 and add 8 to i if bit 7 of byte 10 is set. Apply the other
rows in order.

| Slot component | Bytes | Operation |
|---|---:|---|
| Frame | 40 | Start |
| Sync | 78 | Add for byte 10 bit 7 |
| Claims | 52 | Add for byte 10 bit 5 |
| Copy from frame | 244 | Add for byte 8 bit 7 with lookup |
| Near event | 48 | Add if G is nonzero |
| End | 42 | Raise S to at least this size |

Without lookup either tick mode uses the same path lengths. With
lookup use the absolute column for absolute addressing and the other
column for PC-relative ticks. Callbacks and the monitor leave these
lengths unchanged.

| i | without the lookup | the deferred start | the lookup | the lookup, absolute | both | both, absolute |
|---|---|---|---|---|---|---|
| 0 | 86 | 86 | 98 | 104 | 98 | 104 |
| 1 | 86 | 98 | 98 | 104 | 106 | 112 |
| 2 | 86 | 86 | 98 | 104 | 98 | 104 |
| 3 | 86 | 98 | 98 | 104 | 188 | 206 |
| 4 | 86 | 86 | 156 | 174 | 156 | 174 |
| 5 | 86 | 98 | 156 | 174 | 206 | 230 |
| 6 | 86 | 86 | 156 | 174 | 156 | 174 |
| 7 | 86 | 98 | 156 | 174 | 230 | 254 |
| 8 | 96 | 96 | 108 | 114 | 108 | 114 |
| 9 | 96 | 104 | 108 | 114 | 116 | 122 |
| 10 | 96 | 96 | 108 | 114 | 108 | 114 |
| 11 | 96 | 104 | 108 | 114 | 188 | 206 |
| 12 | 96 | 96 | 166 | 184 | 166 | 184 |
| 13 | 96 | 104 | 166 | 184 | 216 | 240 |
| 14 | 96 | 96 | 166 | 184 | 166 | 184 |
| 15 | 96 | 104 | 166 | 184 | 240 | 264 |

`FRAME_MAX` (descriptor offset 36 or 40 with lookup, 2.2) is the
largest S. Use four effects at row 15, sync, claims, copy from frame
with lookup and nonzero G.

| offset | bytes | field of the slot |
|---|---|---|
| 0 | 4 | Register block address (slot + 4), 0 for the end slot |
| 4 | 2 | 56 |
| 6 | 2 | -6 × n for n register words, at most 14 |
| 8 | 28 | n words (high byte register, low byte value), space for 14 |
| 36 | 2 | Next slot index, 0 in last slot |
| 38 | | Frame code ending in `jmp (a5)` |

Init writes bytes 0 to 7 and the word at 36. Play supplies workspace
in `a0`, slot in `a3`, player routine base in `a4` and return address
in `a5`.

Equal indexes mean empty. A ring of k slots is full at k - 1
frames. Advancing the write index would then make it equal the
read index. Update each index with one atomic word write.

**Advance.** Call once per host loop with limit in `d0.w` (0 fills).
Return frames written in `d0.l`, preserving other registers. Return
0 if state bit 0 is clear. A full ring requires saving two registers
and delays ticks by at most 16 cycles per instruction. Keep busy
at -1 during advance. Repeat per frame.

1. Stop if full.
2. After the last nonrepeating row append one end slot (block
   address 0, code returning -1 from play). Advance write index
   and stop.
3. Prepare the next row. Store chip writes in the register block
   and encode MFP, vector, handler and page writes as slot code.
   For claim entries append a block write call then entry calls
   in order (5.3, SPEC.md 4.2).
4. Advance write index.

**Play.** If empty and busy = -1, return preserving chip and timers.
If empty and idle, advance one frame first.

Execute slot code. Copy from frame sets frame values before the
first register write (SPEC.md 4.4). Write the block unless slot code
already did. Advance read index. At the end slot return -1 without
moving it (2.9). Exit empties the ring and restores claimed timers
(5.3).

**Live timer reads.** At play read values affecting this frame only.
These are place at start, square half, the other timer's shared
select bits and counting status at recut.

**Predicted ticks.** For later frames model each timer's select and
running handler. Track next tick for play-once sources, sources with
cuts and running sources with armed starts. Count L per frame from
start or last timer change.

For events within G MFP cycles of predicted frame start, emit a test
in that frame. Play performs outstanding events up to G cycles early.
For early switches redirect the timer vector to a core routine until
the next tick, which performs the installer's writes.

For calls L apart, play runs floor(G / T) + 1 ticks up to the
event. T is the prescaler times the count in MFP cycles. On the first
excess tick skip the timer writes. Beyond it defer the event to a
later timer tick.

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

Below that limit even an unbuffered core loses ticks.

To override a chip value, edit its block byte in the next slot
before play ([example](buffered.md#the-register-block-of-the-next-frame)).

Note: Buffered play updates operands and timers earlier in the frame.
A tick between the two update times can read opposite sides of a
start. Frame writes match. Tick writes can shift by a frame.

---

## 3. The SNDH file

**3.1 Layout.** T counts tag bytes from `SNDH` at 12 through `HDNS`.
E = even(12 + T). Start the core at H = E for one rate, immediately
after the clock code for mixed rates (3.4). L counts core bytes and
N subtunes. Zero all padding.

| File offset | Part |
|---|---|
| 0, 4, 8 | Three `bra.w` instructions ($6000, displacement E - 2) to matching core or clock entries |
| 12 | Tag block (3.2) |
| 12 + T | One pad byte if odd |
| E | Mixed-rate clock only (3.4) |

Count remaining offsets from H. Align each shared table, image and
transformation block to a long. Each bound tune begins even (5.1).
This is the layout without a front. Clause 3.5 defines the front and
the parts it adds.

| Core offset | Part |
|---|---|
| 0 | Core (2). Patch fields 28 and 32 with U and W. For lookup with A > 0 set field 36 to even(L). |
| even(L) | Page area, A zero bytes |
| U = even(even(L) + A) | Subtune table, word `N` then `N` long offsets (2.5) |
| U + 2 + 4`N` | First bound tune (1.4). Start each subsequent tune at even(previous end). Patch field 16 with image offset minus tune offset. |
| After bound tunes | Shared source tables, if any |
| After sources | Images in group order (1.4) |
| After images | Transformation blocks, if any |
| W = even(end of last list or, without blocks, last image) | Workspace, align(field 20 + largest state block) + 2 zero bytes (2.6) |

**Source sharing.** If any two subtunes share a byte-identical DTX1
table, end bound tunes after their indexes and optional claims and
cuts. Pool distinct tables in first-use order. Preserve index bit 31
and store tune-relative offsets in bits 30 to 0. Otherwise keep
tables with each tune (1.2).

**Transformations.** Store a single distinct block unchanged. For
multiple blocks long-align each index and transformation.

1. Write distinct indexes in first-use order.
2. Visit indexes in order. Write transformations on first reference.
   Immediately follow each index's last new transformation with its
   list. If all are shared, duplicate the shortest before the list
   (ties in index order).
3. Store index-relative transformation offsets. At subtune field 24
   write the subtune-relative index offset.

Init locates the list at offset M - O from the index start,
immediately after the referenced data (1.1, 1.5 step 6). Frames
use the index. Sharing preserves frame and tick costs.

**Page area and reach.** A is the maximum per-subtune area (5.6),
0 without lookup or listed pages. At init fill from the start with
one T-byte table per listed effect and form (T transformations),
then pages and fallbacks per effect. Match handler offsets modulo 256.

Pages and sources share 32,767 bytes from the first handler (5.5).
After the core, 32,767 - even(L) + field 26 bytes remain in reach.
Use absolute reads if pages and subtunes exceed it.

**3.2 Tags.** Write in table order. Keep bytes $20 to $7E in text
and append zero. Use one clock tag (`TC` or `!V`, 5.4). OR subtune
claims bytes for the set. Accept files before 0.4.15 without `TIME`,
where `HDNS` follows `FRMS` or `!#SN` (6.4).

| Tag or padding | Payload |
|---|---|
| `SNDH` | None |
| `TITL` | Title text |
| `COMM` | Composer text. Omit tag for absent or empty composer. |
| `CONV` | Converter text. Default to `YMXR (ym-to-ymxr)` for absent or blank text. |
| `##` | N as two decimal digits (01 to 99), then zero |
| `TC` | Timer C callback rate in decimal Hz, then zero |
| `!V` | VBL set rate in decimal Hz, then zero |
| `FLAG` | Text with a tilde ($7E), claimed timer letters `a` to `d` in order, then `y` |
| Padding | One zero byte if offset odd |
| `FRMS` | N longs. For a single pass use R when rates match, else round up R × callback rate / subtune rate. Use 0 for repeats. |
| `!#SN` (N > 1) | N word offsets from tag start, then N names as text. First offset = 4 + 2N. |
| Padding | One zero byte if offset odd |
| `TIME` | N words. For a single pass round up R / subtune rate and cap at 65,535. Use 0 for repeats. |
| `HDNS` | None |

Use command overrides first (tools.md 7.5, 12.1). Otherwise use
the first name as title, `(untitled)` if blank.

- Read multi file names as in 0.3.
- For a named tune file use the recorded name (SPEC.md 3.3) or,
  if empty, the file stem. On standard input ignore a standalone
  tune's recorded name and use an empty name.
- For a YMXS multi trim titles and use `(untitled)` for blank titles.
  Use the first tune's nonblank composer and writer for `COMM` and
  `CONV` after trimming.

**3.3 Writing.** Process a core and N tune files in order.

1. Check the core (2.10).
2. Check the first three conditions below in order.
3. Read subtunes 1 to N (SPEC.md 3.3). Prefix errors with `subtune i: `.
   Reject rate 0.
4. Bind the set (1.4).
5. Write tags (3.2). Default to `TC` regardless of the raster monitor.
   Multiple subtunes with any rate other than 50 Hz require Timer C.
   Otherwise a Timer C claim selects `!V` unless the caller explicitly
   selected Timer C (conflict).
6. Lay out the file (3.1). Check branch reach last.

| Condition | Report |
|---|---|
| N = 0 | `no tune files: an SNDH file has one subtune at least` |
| N > 99 | Report N and the two-digit `##` limit of 99. |
| Name count differs | `N names for M subtunes` |
| Rate 0 | `subtune i plays at 0 Hz: an SNDH file records a rate of 1 Hz or more` |
| Multiple subtunes, any non-50 Hz, C claimed | `a set with a non-50 Hz subtune needs Timer C for playback and a subtune claims it for an effect` |
| `-vbl`, any non-50 Hz | `-vbl requires every subtune in a set to play at 50 Hz` |
| Mixed rates, any above 400 Hz | `mixed-rate subtunes need rates at or below 400 Hz` |
| Callbacks exceed unsigned long | `subtune i exceeds the FRMS callback count` |
| E - 2 > 32,767 | `the tag block is B bytes, and a bra.w reaches 32767` |

**3.4 Mixed rates.** Keep bound rates. Select the lowest common
multiple ≤ 400 Hz that Timer C generates exactly (4.10). If none
exists use 200 Hz for rates all ≤ 200 Hz, otherwise 400 Hz.
For 50 and 60 Hz use `TC300`.

Clock code at E exposes the same init, exit and play `bra.w` entries
as a single-rate file (5.4). Store `YMXC` at E + 12, core offset
relative to E at E + 16 and callback rate at E + 18 (both words).
The byte at H - 2 marks whether the last callback ran core play.

- Init clears phase, reads selected subtune rate and calls core init.
- Exit calls core exit.
- Play adds subtune rate to phase. At or above callback rate,
  subtract that rate, set the mark and call core play once.
  Otherwise clear the mark.

**3.5 The front of a set.** The *front* is 250 bytes of code before the
core (`YMXR_set.bin`). Its init prepares the subtune, and play runs at
the cost of a core without a front. Write a front in two cases, for a
set of two subtunes or more.

| Case | Contents | Init |
|---|---|---|
| Two images or more differ in their period alone (1.4) | One image for them | Writes the period of the subtune into the format block of its image |
| PC-relative reads, and the bound tunes end past the reach (5.5) | A *room* within the reach | Copies a subtune past the reach into the room |

Every other set has the layout of 3.1.

**Descriptor.** The front begins at H with the entries and the
descriptor of a core (2.2). A program that reads a core reads a front
the same way.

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

In the core field 28 is 48 minus the bytes of the front, a negative
offset. Its fields 32 and 36 count from the core. The play entry of the
file, or of the clock (3.4), branches to the core's play directly.

**Layout.** Count offsets from the front.

1. The front, the core and the page area (3.1).
2. The room on a long, if any. It has the bytes of the largest subtune
   copied, shared tables included.
3. The subtune table, on an even offset.
4. The bound tunes. Before each write two words: the period of its
   reader, and the longs init copies of the tune, 0 for a subtune that
   plays in place. With a room, the subtunes that play in place come
   first, in subtune order, then the others.
5. The shared source tables, those of the subtunes in place first. The
   tables of a subtune in place end within the reach.
6. The images, the transformation blocks and the workspace (3.1).

**Which subtunes play in place?** Order the subtunes by their bytes,
shared tables included, largest first. Keep as many at the start of that
order as fit in the reach beside a room for the next one. This order
has the smallest room. If the reach is too short for a room, use
absolute reads and omit it.

**Init.** Pass the registers of 2.7. The front preserves them and
returns the core's result.

1. Call the core's exit.
2. Read entry s of the subtune table, entry 1 for s outside 1 to N.
3. Write the word 4 bytes before the tune to the image at offset 30,
   the period (DTX, abi.md 1).
4. If the word 2 bytes before the tune is nonzero, copy that number of
   longs to the room. Add the distance of the move to field 16, and to
   field 24 if nonzero in versions 10 and 11.
5. For each source of the copy whose table is shared, copy the table
   after the bytes copied so far and write its offset in the index.
   Bit 31 keeps its value.
6. Write the tune's offset from the core in the long at 50, and call
   the core's init with subtune 1.

A frame and a tick read the tune where init placed it, as in a file
without a front. [performance.md](performance.md#a-set-with-a-front) has
the bytes and cycles.

---

## 4. The program stub

**4.1** Place the even-length, position-independent stub immediately
before SNDH (4.4).

**4.2 Layout.** Count from stub start. Patch from offset 10.

| Stub field | offset | bytes | what it is |
|---|---|---|---|
| Entry | 0 | 4 | `bra.w` to the program (4.6) |
| Magic | 4 | 4 | `YMXT` |
| Version | 8 | 2 | 6 single rate, 5 mixed |
| Subtunes | 10 | 2 | Count from `##` |
| Flags | 12 | 2 | See 4.3 |
| Rate | 14 | 2 | Clock tag callback rate (Hz) |
| Rows | 16 | 4 | Rows left (4.8), 0 until key press |
| Core | 20 | 4 | SNDH-relative offset |
| Prescaler | 24 | 2 | Frame timer codes 1 to 7 select divisors 4, 10, 16, 50, 64, 100 and 200 (SPEC.md 1.9.2) |
| Count | 26 | 2 | Timer count 1 to 255, or 0 for 256 |
| Ticks | 28 | 2 | `ticks` = k × callback rate (4.8, 4.10) |
| Ring | 30 | 4 | Ring bytes for bit 3 (4.11), else 0 |
| Frame length | 34 | 4 | Timer frame in MFP cycles for bit 3 in version 6 (4.10), else 0 |

**4.3 Stub flags.** For the frame timer use C unless bit 4 selects D.
Set bits 1 and 2 only at 50 Hz. Bit 5 requires bit 1.

| Stub flag | Bit | Set when | Action |
|---|---|---|---|
| Reserved | 0 | Always 0 | Clear the screen (4.6 step 1) |
| VBL | 1 | `-vbl`, both `c` and `d` in `FLAG`, default clock with `!V` and C free, or bit 5 set | Require 50 Hz colour, otherwise display an error and exit |
| PAL | 2 | Bit 1 clear and either `-pal` or default clock with `c` in `FLAG` | At each start use VBL on 50 Hz colour, frame timer otherwise (4.7 step 4) |
| Fill | 3 | Buffered core (2.12) | Call advance to fill the ring sized at 30 (4.11) |
| Timer D | 4 | Bit 1 clear and `c` in `FLAG` | Use D whenever playback uses the frame timer |
| Bands | 5 | `-perf` with all subtunes at 50 Hz and default clock or `-vbl` | Display the bands (4.12) |
| Details | 6 | Always | Print the details of each subtune (4.13) |

With bits 1 and 2 clear use the frame timer on every display.

Note: playback stops C's system clock. D has lower priority than
effect timers. Calling play from A or B during a C effect could
clear C's in-service bit (2.9 step 1), allowing nested C ticks to
read rows out of order.

**4.4 Program layout.** For F SNDH bytes and N subtunes write in order.

1. PRG header (28 bytes). Write word $601A, longs for text, data and
   BSS sizes, three zero longs and a zero word. Text = stub size + F.
   Data is the size D of items 4 and 5. BSS is 0 unless bit 3 is set.
   Then BSS is B + 2 for ring size B. For bits 3 and 5 together add
   floor(B / 32) + 1 bytes to BSS (4.12).
2. Patch stub fields at offsets 10 to 34 (4.2, 4.3, 4.10, 4.11).
   Use core offset H from 3.1.
3. Unchanged SNDH.
4. If bit 3 is set append G words in subtune order 1 to N (4.11).
5. For bit 6 append the details (4.13).
6. Empty relocation (one zero long). All addresses are relative.

File bytes = 28 + stub size + F + D + 4.

<a id="program-errors"></a>

**4.5 Reading SNDH.** Stop at the first error below, checking tags
in file order.

1. Check any supplied stub, then `rows`.
2. Require `SNDH` at 12. Scan tags from 16 to `HDNS`. Skip zero padding
   between tags. Read two decimal digits N and a zero after `##`.
   Read `TC`, `!V`, `TITL`, `COMM`, `CONV` and `FLAG` through their
   terminating zero. Use leading clock digits for rate and `FLAG`
   letters after the tilde, or all letters if absent. `FRMS` occupies
   4 + 4N bytes, `TIME` 4 + 2N. After the first 4 + 2N bytes of `!#SN`
   read N zero-terminated names.
3. Check stub compatibility and clock. Mixed rates require stub 5,
   Timer C and matching clock code and tag rates. For a single rate
   check simultaneous `c` and `d` claims.
4. C is the first `YMXS` offset after `HDNS` minus 12. R = 2 + the
   word at 2 if the word at 0 is $6000, otherwise -1.

| condition | reported as |
|---|---|
| Stub < 38 bytes or bytes 4 to 7 ≠ `YMXT` | `not a program stub: no YMXT at 4` |
| Stub version V at 8 outside 5 to 6 | `the stub's descriptor is version V, and this writes 6 or 5` |
| Odd stub length B | `the stub is B bytes, odd: the SNDH file after it would load on an odd address` |
| `rows` N outside 0 to 4,294,967,295 | `rows N does not fit a long` |
| Bytes 12 to 15 ≠ `SNDH` | `not an SNDH file: no SNDH at 12` |
| Invalid digit in two-byte `##` count | `the SNDH file's tags have no '##' subtune count` |
| Clock tag rate 0 | `the SNDH file's tags have no TC or !V rate` |
| `FRMS`, `TIME` or `!#SN` at A precedes `##` | `the SNDH file's FRMS tag at A comes before the '##' count that sizes it`, or `TIME` or `!#SN` in place of `FRMS` |
| Unknown tag X at A (3.2) | `the SNDH file's tag X at A is not one this reads` |
| Tag name or terminator past file end | `not an SNDH file: no HDNS ends its tags` |
| Tags end without `##` | `the SNDH file's tags have no '##' subtune count` |
| Tags end without clock | `the SNDH file's tags have no TC or !V rate` |
| Mixed rates without stub version 5, or single rate with stub 5 | `the program stub and SNDH file use different clocks` |
| `-vbl` with any non-50 Hz subtune | `-vbl requires every subtune to play at 50 Hz` |
| `-pal` with any non-50 Hz subtune | `-pal requires every subtune to play at 50 Hz` |
| Mixed rates with a clock other than `TC` or `c` in `FLAG` | `mixed-rate subtunes need Timer C for playback` |
| Mixed rates with different callback and tag rates | `the SNDH callback rate differs from the clock tag` |
| `-tc` with `c` in `FLAG` | `the set claims Timer C and the clock asked for is Timer C: the player's handler has that timer` |
| `c` and `d` in `FLAG`, H ≠ 50 | `the set claims Timers C and D at H Hz: the program's VBL is a 50 Hz clock, so this set needs a separate host` |
| Missing `YMXS` after `HDNS` | `the SNDH file has no core: no YMXS past its tags` |
| R before tag end or entry triple fails to reach C (3.1, 3.4) | `the core begins at C, and the entry triple reaches R` |
| B bytes from C to file end, B < 36 | `the core begins at C and the file ends B bytes on, short of the core's descriptor, 36 bytes` |
| An offset in the core, a bound tune or an image past the file's B bytes | `the SNDH file's offsets run past its B bytes` |
| `-perf` with any non-50 Hz subtune | `-perf paints the play call from the VBL, and every subtune plays at 50 Hz there` |
| `-perf` with X = `-pal` or `-tc` | `-perf paints the play call from the VBL, and X names another clock` |

Only writers check stub fields and compatibility, `rows`, clock
selection, combined C/D claims and band requirements. Readers
(6.1) accept earlier stubs (6.5) and non-50 Hz SNDH with both
timers claimed (6.4).

**4.6 TOS program.** Use IKBD scan codes. Read `N`, `rate` and
`rows` at 10, 14 and 16.

1. Read keyboard vectors (`Kbdvbase`) and resolution (`Getrez`). Use
   40 columns at low resolution, 80 otherwise. Clear (`ESC E`). Under
   Supexec save the palette and set the colours below. Print
   `YMXR 0.42.0 at $`, eight-digit hex SNDH address and `, SPACE
   ends`. The number is the version of the release (tools.md 20.3).
   For bit 1 without 50 Hz colour (4.7 step 4), print a blank line,
   `This tune needs a 50 Hz colour display` and `Any key ends the
   program`. Wait (`Crawcin`), restore the palette and exit (`Pterm0`).
2. For N > 1 print `LEFT, RIGHT or a number picks a tune`, a blank
   line and the list below. For bit 6 place the details (4.13).
3. Under Supexec at level 7 save VBL vector $70, four timer vectors,
   IERA, IERB, IMRA, IMRB, TACR, TBCR and TCDCR. Clear those seven
   registers. Save conterm at $484 and clear bit 0 (YM2149 key click).
   Save the video base bytes at $FFFF8201 and $FFFF8203. Disable mouse
   (IKBD $12). Drain BIOS keyboard buffer (Bconstat and Bconin, device
   2). Start subtune 1 (4.7) and set level 3.
4. For bit 3 call advance (4.11). If ACIA bit 0 at $FFFFFC00 is
   set, call ikbdsys (vector offset 32) outside interrupts with
   `a5` = 0. TOS processes all bytes including repeat and Shift
   releases, mouse and joystick reports. While the BIOS buffer has
   a key, read one scan code a pass and apply controls below.
5. If *over* (4.8), advance subtune, wrapping after N to 1.
   Repeat step 4 unless *done*.
6. At level 7 call core exit. Drain ACIA via ikbdsys as in step 4.
   Resume mouse reports (IKBD $08). Restore saved vectors, registers,
   conterm and video base. Before TCDCR write 192 to C data and, if D supplied
   playback, 2 to D data for 9,600 baud. Leave Supexec, restore the
   palette and exit (`Pterm0`).

**Colours (step 1).** The palette is 16 words from $FFFF8240, one for
each colour from 0. Leave the words outside this table as they are.

| Colour | Word | Use |
|---|---|---|
| 0 | $000 | Background |
| 1 | $733 | Labels and the keys of the pages (4.13) |
| 2 | $070 | Playing line (4.9) |
| 3 | $777 | Text in medium resolution |
| 15 | $777 | Text in low resolution |

In high resolution bit 0 of colour 0 is the background, and all text is
white on black.

**Subtune list (step 2).** With integer division use columns =
(N - 1) / 18 + 1, rows = (N - 1) / columns + 1 and width = screen
columns / columns. Fill down columns (≤ 18 rows). Print two spaces,
two digits, two spaces and name truncated to width minus 7. Pad to
width, trim trailing spaces per line and terminate with CR LF.

Scan from byte 16 to `HDNS` or core (4.5 step 2). For name i use
`!#SN` entry i, else `TITL` for the first, else `subtune`. Align
`FRMS`, `!#SN`, `TIME` and `HDNS` to even addresses (3.2).

**Controls (step 4).** Clear the typed number and pause before an
arrow starts a subtune.

| Key | Action |
|---|---|
| SPACE ($39), ESC ($01) | Go to step 6. |
| LEFT ($4B) | Start previous, wrapping from 1 to N. |
| RIGHT ($4D) | Start next, wrapping from N to 1. |
| UP ($48), DOWN ($50) | With details on pages show the previous or next page (4.13), otherwise as LEFT and RIGHT. |
| Digits 1 to 9 and 0 ($02 to $0B) | Append the digit if the result is at most N. Otherwise use the digit alone. |

After each digit pause half a second (round `rate` / 2 ticks up,
4.8), or zero if 10 times the number exceeds N. At expiry start
valid selections (1 to N) and clear the number.

**4.7 Start** subtune s at level 7.

1. Select s and call core exit. Write the playing line (4.9) and the
   details (4.13). Clear *over* (4.8).
2. Call core init with `d0.w` = s. If bit 3 is set, write frame length
   and G before passing the ring to init. For a nonnegative advance
   address, call advance with `d0.w` = 0 before the first tick (4.11),
   or fill by frame for bit 5 (4.12).
3. Preserve rows left, *done* (4.8), typed number and pause.
4. For bit 1 or 2 on 50 Hz colour ($FF8260 bit 1 clear, $FF820A
   bit 1 set), install a VBL handler that replaces itself with the
   4.8 handler and returns. Finish here.
5. Otherwise install a VBL handler that returns immediately.
   Clear the accumulator, install the 4.8 frame timer
   handler (4.3, SPEC.md 2.3) and write field 26 to data, 24 to
   select. Preserve the other timer's bits. Clear pending, then
   set enable and mask.

On TOS 2.06 the system VBL floppy delay polls Timer C data.
If an effect stops C, the level 4 delay can block the level 3
key loop. Replace that handler before arming the timer.

Arm even after init returns -1 (2.7 step 6). Play returns immediately
(2.9) until a key or `rows` ends playback.

On a 68000, level 7 can delay VBL acknowledgement until mid-frame.
Installing the handler at the first VBL aligns the first tick to
a frame boundary.
$FF8260 bits 1 and 0 encode low (0), medium (1) or high monochrome
(2). $FF820A bit 1 selects 50 Hz (1) or 60 Hz (0). High resolution
and 60 Hz lack a 50 Hz VBL.

Note: ticks/s = 2,457,600 / (prescaler divisor × count). This equals
field 28 for exact multiples and approximates it otherwise (4.10).

**4.8 A tick.** Use a word accumulator. Initially clear busy byte,
*over* and *done*. Field 16 counts rows left from `rows`. Field 28
sets `ticks`.

On VBL tick once per frame from the second VBL (4.7 step 4).
On timer interrupt follow these steps.

1. Clear the timer's in-service bit.
2. Add `rate` to accumulator.
3. Return if busy or accumulator < `ticks`.
4. Set busy and level 5.
5. While accumulator ≥ `ticks`, subtract `ticks` and perform one tick.
6. Clear busy and return.

Preserve all registers on each tick.

1. Decrement positive keyboard pause (4.6 step 4).
2. Return if *done*.
3. Call play. For version 5 use the mixed-rate callback (3.4).
   Return if it clears the clock mark.
4. For N > 1 with core state bit 1 set (core field 24), set
   *over* and return.
5. Decrement positive rows left. Set *done* on reaching 0.

The limit spans subtunes. With N = 1 even calls after the tune
ends count towards `rows`. With N > 1 step 4 excludes end calls.

**4.9 Playing line.** Count screen rows from 0. For a list of L rows
(4.6 step 2) let P = 3 + L, or 1 for N = 1. At row P write `playing `,
two-digit subtune, `/` and two-digit `N`. At row P + 1 write two spaces
and the name (4.6 step 2). Truncate or pad the name with spaces to
screen width minus 3 to erase the old line. Use colour 2 in low and
medium resolution and 15 in high.

From step 3 of 4.6 write to the screen with Bconout (device 2). GEMDOS
output moves typed keys out of the BIOS buffer read in step 4.
Place each row with `ESC Y`. Leave the last column of every row empty,
as an automatic wrap there would scroll the screen.

**4.10 Timer selection.** For rate R, minimise the distance between
frame length k × d × n and 2,457,600 / R in MFP cycles. Search in this
order and keep the first tie.

1. Ticks per row k = 1, 2, 3, … while kR ≤ 400. If R > 400 use 1 only.
2. Prescaler divisor d in SPEC.md 1.9.2 order.
3. Count n from 1 to 256.

Write the prescaler code at 24, count at 26 (0 for 256) and `ticks` =
kR at 28. Write k × d × n at 34 only for version 6 with flags bit 3
set (4.2).

Each row spans k ticks and returns the accumulator to zero (4.8).
At 50 Hz the frame lasts 49,152 MFP cycles. The first table lists
exact rates. At 88 Hz the MFP cannot count an exact multiple up to 400.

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

**4.11 The ring.** For buffered cores set flag bit 3 even without
`-fill`. Use the even-rounded BSS address and field 30 size in the
ring header (2.12). Default to 5 slots of the largest subtune S,
each computed with its G (tools.md 13.1).

Store one G word per subtune in data. Use the first matching row.

| Bound tune | G (MFP cycles) |
|---|---:|
| Starts no effect (bits 0 to 3 of byte 8 clear) | 0 |
| Syncs a voice (bit 7 of byte 10 set) | 506 |
| Otherwise | 102 |

Before init (4.7 step 2), write the frame length to the ring header.

| Clock | Whole MFP cycles | Fraction of a cycle |
|---|---:|---:|
| PAL VBL | 49,100 | 15,729 / 65,536 |
| Frame timer | Field at 34 | 0 |
| Mixed rates | 0 | 0 |

Mixed rates use 2,457,600 / subtune rate (2.12). For subtune s
copy G from data word s - 1 to header word at 22.

Pass `YMXR` in `d1.l` and `d2.l`, -1 in `a0` to `a3` (callbacks off)
and header address in `a4`. Save returned advance address (`a0`),
or -1 on init failure. For nonnegative addresses call advance with
`d0.w` = 0 before first tick (4.7 step 2) and each key loop pass
(4.6 step 4). With bit 5 set use the one-frame calls in 4.12.

<a id="ring-errors"></a>

Report the first matching error. M is the largest subtune slot size S,
L = 2M and K = floor(32,766 / M) - 1.

| Condition | Message |
|---|---|
| `-fill` with core flags F bit 7 clear | `-fill needs an SNDH file on a buffered core, and the core's flags read F: -buffered writes one` |
| `-fillNf` with B = (N + 1) × M above 32,766 | `-fillNf: N frames ahead are N + 1 slots of M bytes, B bytes, and a ring is 32766 at most: K frames` |
| Ring B outside L to 32,766 bytes | `-fillB: the ring is L to 32766 bytes, two slots at least` |
| Odd SNDH size B | `the SNDH file is B bytes, odd: the program's data, G a subtune, would begin on an odd address` |

**4.12 The bands.** With bit 5 set use the 50 Hz colour VBL.
At each start locate the subtune's bar column (SPEC.md 1.13).
Use its column map slot times N as the offset from the state
block's row pointer, or read the constant value (DTX, SPEC.md
2.4 to 2.7, abi.md 3). Use 0 if bound byte 10 bit 4 is clear.

1. At VBL restore background $FFFF8240 if the previous band is
   still active. Read V for the next row. Use 0 for state bit 0
   clear or bit 1 set (2.4). For a nonempty ring use the saved
   byte for the read slot. Otherwise read the bar column.
2. Save video counter byte $FFFF8209, install the HBL handler at
   $68 and set the return mask to 1 outside the handler. Return
   from each HBL until the counter byte changes.
3. At that first display HBL run the 4.8 tick at level 4. Write
   $700 (red) to the background before play and $330 (dark
   yellow) after play.
4. After 2V further HBLs, immediately for V = 0, restore the
   original background and HBL vector. Set the return mask to 3.

For buffered playback fill the ring one frame per advance
(`d0.w` = 1) at start (4.7 step 2) and in the key loop. Before
each advance save that frame's V in the byte array after the
ring at index floor(write slot byte offset / 32).

**4.13 The details.** With bit 6 set the program data ends with a text
for each subtune. A single input's credits come from its tags.

| Details field | Bytes | Content |
|---|---|---|
| Pad | 0 or 1 | Zero byte if the data so far, or the text for empty data, ends at an odd address |
| Offsets | 4N | For subtunes 1 to N the text's offset from the first of these longs |
| Texts | rest | N texts, a zero byte after each, padded to an even size |

**Text.** Separate paragraphs with LF ($0A). A paragraph can begin with
a label between two bytes of 1. Write a paragraph for each value
present, then an empty one and the note.

| Label, padded to 10 columns | Value |
|---|---|
| `Author:` | Author of the subtune, where it differs from the composer after trimming |
| `Composer:` | Composer of the subtune |
| `Writer:` | Writer of the subtune, except the default CONV text (3.2) |
| `Length:` | `M:SS at H Hz, ` and `once`, `loops` or `loops to M:SS` |

H is the subtune's rate, R and Q the table's rows and repeat row. The
first `M:SS` is R / H rounded up to whole seconds, and the one after
`loops to` is Q / H rounded down. Write `once` for Q = R and `loops`
for Q = 0. Omit the length for an image other than DTX.

Write characters $20 to $7E and the 64 letters and signs from $80 of the
ST's font, starting `ÇüéâäàåçêëèïîìÄÅ`. Write typographic quotes and
dashes as `'`, `"` and `-`, a tab as a space. Omit every other
character, spaces at line ends and empty lines around the text.

**Rows.** Wrap each paragraph at screen width W minus 1. End a row at
the last space that fits and skip the spaces after it. Cut a word
longer than the row at its end. Write a label in colour 1 and the text
in 15. Indent the later rows of a paragraph by its label's columns.

**Place (4.6 step 2).** Let U = P + 2 (4.9), plus 1 for U ≤ 21. If the
wrapped text of every subtune fits rows U to 24, write the selected
text there and clear the rest of those rows. Otherwise put all texts on
pages. Let A be the first multiple of 256 at or after the end of BSS.
For the user stack pointer S at that step, the memory has room for
floor((S - 4,096 - A) / 32,000) pages from A.

| Room for pages | Action |
|---|---|
| One or more, resolution 0 to 2 | Write `, DOWN for notes` over ` picks a tune` on row 1, or `DOWN for notes` on row 4 for N = 1, in colour 1. Begin on the list, or on page 1 for N = 1. |
| Otherwise | Write rows U to 24 and end the last with `...` if text remains. |

**Pages.** At each start (4.7 step 1) write every page of the subtune
before core init, replacing the pages of the previous one. Aim the
screen address at $44E at the page while writing. Skip empty rows at
the top of a page.

| Row | Content |
|---|---|
| 0, 1 | Playing line and name (4.9) |
| 3 to 22 | Text |
| 24 | In colour 1, `UP list, ` (`UP back, ` from page 2 and for N = 1), `DOWN more, ` if a page follows, and `SPACE or ESC ends` |

If text remains after the last page with room, end its row 22 with
`...`. To show a page write bits 16 to 23 of its address to $FFFF8201
and bits 8 to 15 to $FFFF8203. UP before page 1 shows the list. DOWN
stays on the last page. A start with a page on screen shows page 1 of
the new subtune, and a start with the list on screen shows the list.

---

## 5. Driving play, the host's side

**5.1 Player calls.** In supervisor mode call the three `bra.w`
entries at these byte offsets from the player start.

| Entry | Input | Result |
|---|---|---|
| Init, 0 | `a0` even bound tune address (1), `a1` long-aligned workspace | `d0` = 0 on success, -1 on error (1.5) |
| Play, 4 | `a0` workspace | `d0` = 0, or -1 at tune end with chip and MFP registers unchanged (SPEC.md 4) |
| Stop, 8 | `a0` workspace | Release implicit timers in the claims byte, restore explicit timers still owned and write registers (5.3) |

Lookup init also requires `a2` (5.6), an even page area address
at or beyond the player's last byte, or 0 for an empty list.

Calls clobber `d0` to `d5` and `a0` to `a5`, preserving `d6`, `d7`
and `a6`. Init reads row 0. Play writes the prepared row then
reads the next.

**5.2 Host duties.** Long-align workspace. Reserve `YMXR_FIXED`
bytes (2.2) plus bound field 12 bytes.

- Save vector, control nibble, enable and mask bits for implicit
  timers in the claims byte before init. Restore after stop (5.3).
- Leave explicit timers to the player from claim through restore.
- Install `rte` at vector $60 during playback (2.7). Enter init
  with MFP vector bit 3 set (software end of interrupt as in TOS).
  For lean ticks leave this register to the player through stop.
- Call play once per frame at bound field 6 rate. Stop before
  reusing workspace for init.

Init clears the claims block before reading the list. These blocks
end at `YMXR_FIXED` in the order shown.

| Workspace block | Bytes | Condition |
|---|---:|---|
| Claims | 60 | Always |
| Ring block before slots | 56 | Buffered |
| Ring slots | 2 × `FRAME_MAX` | Buffered |

**Claims block.** For effect i (0 to 3), use byte offset 10i.
Save the host vector and registers on claim (5.3).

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

Between init and stop the host may set 10i + 8 for an explicit timer.
Values 1 to 256 restore the count, with 256 for hardware count 0.
A zero word preserves the data register (5.3).

**5.3 Timer and register writes.** Apply timer changes in order
at level 7.

| Implicit timer in claims byte | Writes |
|---|---|
| Init | Clear control nibble, install handler vector, clear pending, set enable, set mask. |
| Stop | Clear control nibble, enable, mask and pending. |

At stop zero R8, R9, R10, then R13 down to R0. Write $FF to R7.
Preserve unused timers.

Apply explicit claims at init and list entries at play end
(SPEC.md 3.6, 4.1.1).

- **Claim.** Save vector, control, enable and mask (5.2). Follow
  the init sequence above with the player handler initially, then
  the handler saved by the last restore.
- **Restore.** Clear control nibble and pending bit. Write supplied
  host count if present (256 as 0). Restore vector, saving displaced
  handler in the claims block. Restore enable, mask then control
  nibble. Preserve the other nibble.
- **Stop.** Restore only explicit timers still owned by the tune.

**5.4 SNDH host.** Load at an even address. Init with subtune 1 to N
in `d0.w`, play at clock tag rate, then exit. Detect play-once end
via state bit 1 (2.4).

Install the clock. Under TOS `TC` selects Timer C. `!V` indicates
claimed C or requested VBL (3.2, 3.3 step 5). Retain the VBL vector
and timers outside `FLAG`.

Preserve either tag's rate across displays (colour 50 or 60 Hz,
monochrome faster). Use matching VBL or a free timer, D if C is
claimed (4.3). Approximate with one call per k ticks (4.10).

- With mismatched refresh and both C and D claimed choose a host
  fallback. The stub displays the requirement and exits (4.6 step 1).
- On timer ticks the stub accumulates rate, calling play whenever
  it reaches `ticks` (4.7, 4.8). Exit restores vectors (4.6 step 6).

For [buffered playback](buffered.md) pass the ring header in `a4`
at init (2.7, 2.12). Call advance (returned in `a0`) from the main
loop.

**5.5 PC-relative reads.** Signed word displacements from read
instructions save [12 cycles](performance.md) per tick writing a
row. Keep sources within 32,767 bytes of handlers (1.3, 3.1) or
init returns -1 (1.5 step 5). When loading separately, respect this
reach or select absolute addressing (`YMXR_PCREL=0`). In an SNDH
file a room has the subtunes past the reach (3.5).

**5.6 Page area.** For transformed tick reads the signed word
displacement's low byte is the key. Its high byte selects a 256-byte
page. Each effect's handler fixes page offset modulo 256. Keep
pages within 32,767 bytes of the handler.

**Capacity at init (1.5 step 6)**

| Symbol | Value |
|---|---|
| P | Number of pages in the list (1.1) |
| Q | Number of distinct (effect, form) pairs in the list |
| T | Transformation count |
| R | First handler address + 32,767 - `a2` |
| F | Fallback pages per effect, two per handler bank. Use 2 normally or 4 with deferred starts. |

Reserve zero for an empty list. Otherwise X is the largest integer
with `Q × T + 255 + 256 × X ≤ R` (tables, alignment and pages).

1. Number entries from 0. Try k from P down to 0.
2. Count distinct effects d in entries k through P - 1 (0 for k = P).
3. Accept the first k with `k + F × d ≤ X`. If none fits return -1.
4. Fill the first k pages. Allocate F fallback pages for each of the
   d effects. Use at most `Q × T + 255 + 256 × (k + F × d)` bytes.

**Placement from `a2`**

1. Write T bytes per pair in effect order from 0 then form order.
   Byte n - 1 locates transformation n's page in 256-byte units
   from the effect reference. Use 0 for unfilled pages.
2. For each effect find the first offset ≥ Q × T with the required
   remainder modulo 256. Sort by this offset. Add 256 per page
   (including fallbacks) of effects with strictly smaller offsets.
3. At each adjusted offset place filled pages consecutively in
   list order, then fallbacks.

At start or remap read the selected form and transformation's
page byte. For 0 copy entries during the frame into a fallback
unused by any handler. Otherwise use the page directly.

Note: pages and sources share displacement reach (5.5). Writers
use absolute addressing for files requiring fallback. See
[performance.md](performance.md) for costs.

Note: the tools that write the files of this document are
`bin/ymxr-multi`, `bin/ymxr-bind`, `bin/ymxr-sndh` and `bin/ymxr-prg`,
and `bin/ymxr-layout` writes the record of 6 ([tools.md](tools.md)).

---

## 6. What a reader reports

**6.1 Record.** Emit one US-ASCII JSON object per line, keys in
specified order, decimal integers, no spaces outside strings.
Terminate each line with LF (byte 10).

- Count all offsets including `at` from file start except `table`
  (image-relative, 6.3).
- Decode UTF-8, replacing invalid sequences with U+FFFD (`\ufffd`).
  Escape characters above $7E as `\uXXXX` with four lowercase
  hexadecimal digits.

Emit `{"kind":"K","bytes":F}` for file size F and first matching K.
Then follow the indicated report in order.

| Test | K | Layout | Report |
|---|---|---|---|
| Bytes 0 to 3 equal `YMXM` | `multi` | 0.2 | 6.2 |
| Bytes 0 to 3 equal `YMXB` | `bound` | 1.2 | 6.3 |
| Word at 0 equals $601A | `program` | 4.4 | 6.5 |
| Bytes 12 to 15 equal `SNDH` | `sndh` | 3.1 | 6.4 |

If all four tests fail, report `not a file BINARIES.md defines: no YMXM,
YMXB, $601A or SNDH` and stop. For a violation of 0.4 or 4.5, report only
the error line and stop.

**6.2 Multi (0.2).** After the first line emit two kinds of records.

1. `{"part":"header","version":V,"tunes":N}` from offsets 4 and 6.
2. `{"part":"tune","number":i,"at":A,"bytes":B,"name":"T"}` per
   entry i = 1 to N. Read A, B and UTF-8 name T per 0.3 and 0.4.

**6.3 Bound tune (1.2).** Read relative to tune offset Z (0 for
standalone). Emit the header next.

    {"part":"header","version":V,"rate":H,"effects":E,"sources":S,"stateblock":B,"image":I,"table":C}

Read fields at 4, 6, 8, 9, 12, 16, 20 respectively. Add Z to signed
field 16 for I. Keep C image-relative. Append before the brace
in this order (3.1).

- Append `,"transformations":X` for all V = 10 files and for V = 11
  files with E bit 5 set. X = Z + signed long at 24.
- For V = 11 append `,"cuts":Q`. Q = Z + signed long at 28.

Continue in order.

1. If bit 5 of byte 10 is set emit
   `{"part":"claims","at":P,"count":N,"bytes":B}`.
   P follows the source index. N = word at P, B = 4 + 6N.
2. For V = 11 emit `{"part":"cuts","at":Q,"count":U,"bytes":B}`.
   U = word at Q, B = 2 + 8U.
3. Emit `{"part":"source","number":i,"at":A}` for i = 1 to S.
   Index starts at 24, 28 for V = 10 or 32 for V = 11.
   A = Z + bits 30 to 0 of entry i.

For standalone files only (1.3, 1.4) continue with file size F.

4. For positive field 16 emit `{"part":"image","at":I,"bytes":B}`.
   B = X - I if step 5 applies, else F - I.
5. For V = 10 or 11 with positive field 24 emit
   `{"part":"transformations","at":X,"count":T,"bytes":B}`.
   T = word at X. B = F - X includes list and padding.

**6.4 SNDH (3.1).** After the first line emit these parts in order.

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
  6.3 at A, including optional fields and the claims,
  cuts and source lines. Omit standalone image and transformation lines.
- `{"part":"sourcepool","at":P,"bytes":B}`. For each subtune except the
  last in the file, find source offsets at or beyond the next subtune
  but below the first image. P is the minimum across all such offsets. Omit
  this line if none qualify. B extends to the first image.
- `{"part":"image","number":i,"at":I}` for each distinct I, in ascending
  order, numbered from 1.
- `{"part":"workspace","at":W,"bytes":B}`. Count from W to SNDH end.

**6.5 Program (4.4).** Let A be the first even offset ≥ 28 with
`SNDH` at A + 12 through A + 15. After the first line emit

1. `{"part":"prg","text":B}`. B is the long at 2.
2. Emit the stub.

       {"part":"stub","at":28,"bytes":S,"version":V,"subtunes":N,"flags":G,"rate":H,"rows":R,"core":C}

   S = A - 28. Read V, N, G, H, R, C at 8, 10, 12, 14, 16, 20
   relative to 28 (4.2). Add A to C. Version 1 ends here. For V ≥ 2
   append `,"prescaler":P,"count":K,"ticks":T` from 24, 26, 28 before
   the brace.
3. `{"part":"sndh","at":A}`.
4. Emit 6.4 at A without a second kind line. The SNDH ends at 28 + B,
   before any data and the relocation table. Count workspace bytes
   to that end.

Report offsets from the program start (6.1), including `to`, `at`,
`state`, `subtunetable`, `work`, `pages` when nonzero, `tunes`, `image`,
`transformations` and `cuts`. Keep `table` image-relative. Use SNDH
offsets when reading tags under 4.5.

---

## 7. The host player and the host tune

Use these two files where a program loads its tunes itself, as a game
does. The program has one player, and passes the address of a tune to
init.

    ymxr-sndh -host a.ymxr b.ymxr > PLAYER.BIN
    ymxr-bind -host < a.ymxr > A.YMT
    ymxr-bind -host < b.ymxr > B.YMT

[`68k/examples/game.S`](../68k/examples/game.S) is the host's side: a
start, a frame and a stop. Tunes that share source tables can have them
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
| 24 | 4 | Room offset, on a long |
| 28 | 4 | Room bytes, 0 where ticks read rows at absolute addresses |
| 32 | 4 | DTX reader offset |
| 36 | 4 | The player's bytes of the workspace |
| 40 | 6 | Subtune table of the core (2.5), one tune |
| Core offset | Variable | SNDH core (2), page area (5.6), room, DTX reader |

The *room* is the memory init copies a tune's near part to (7.2). The
reader is a DTX image without a table. It reads the table of every tune.

**7.2 The host tune.** Load it at an even address. Offsets count from
its first byte.

| offset | bytes | what it is |
|---|---|---|
| 0 | 4 | `YMXT` |
| 4 | 2 | 1, the version |
| 6 | 1 | DTX variant of the table, 3 to 6 |
| 7 | 1 | Unit of the table |
| 8 | 2 | Period of the table's reader (DTX, abi.md 1) |
| 10 | 2 | 0 |
| 12 | 4 | N, the near part's bytes, a multiple of 4 |
| 16 | 4 | Packed table offset, on a long |
| 20 | 4 | Transformation block offset, on a long, or 0 |
| 24 | 4 | The tune's bytes of the workspace |
| 28 | N | Near part |
| 28 + N | Variable | Packed table, then the transformation block |

The *near part* is a bound tune (1.1) as far as its image: header,
source index, claims, cuts and sources. Init writes its offsets at 16,
20 and 24. The tune's frame rate is therefore the word at 34. Call play
at that rate.

A tune with source tables in a resident bank (7.7) is version 2. Bytes 6
to 27 are those of version 1, and the rest is as follows.

| offset | bytes | what it is |
|---|---|---|
| 28 | 4 | Id of the bank |
| 32 | 4 | Bytes of the near part and of the tune's bank tables |
| 36 | 4 | K, the tune's bank tables, 1 or more |
| 40 | N | Near part, without the bank tables |
| 40 + N | 8K | List of the bank tables |
| 40 + N + 8K | Variable | Packed table, then the transformation block |

An entry of the list is two longs: the offset of a source index entry
from the near part, and the offset of its table from the bank. That
index entry has bit 31 as in version 1 and 0 in the other bits. The frame
rate is the word at 46.

**7.3 Init.** Pass the tune in `a5`, a workspace on a long in `a6`, and
`YMXR` ($594D5852) in both `d1.l` and `d2.l`. For a tune of version 2
pass the bank in `d3.l`. Callback cores read `a0`
to `a3` and buffered cores `a4` (2.7). Return 0 in `d0.l` where the tune
plays and -1 otherwise, with the advance in `a0` on a buffered core.
Preserve every other register. Leave play calls out until init returns.

1. Without the two signatures return -1.
2. Exit the tune that plays (2.8).
3. Return -1 unless bytes 0 to 5 are those of 7.2, and bytes 6 and 7 are
   the variant and the unit of the reader. Version 2 requires a player
   made with a bank (7.7).
4. Return -1 where the player's bytes plus the tune's exceed the long at
   20 of the player.
5. Write the period to the reader's format block.
6. In version 2 return -1 unless bytes 0 to 5 at `d3.l` are those of a
   bank and its id is the long at 28 of the tune.
7. If N, or in version 2 the long at 32, is at most the room's bytes,
   copy the near part to the room and each table of the list after it.
   Otherwise use both where they are.
8. In version 2 write to each index entry of the list the offset of its
   table from the near part, in bits 30 to 0. Bit 31 keeps its value.
9. Write the offsets of the reader, the table and the transformation
   block to the near part, and those of the near part and the workspace
   to the core.
10. Call the core's init with subtune 1 (2.7). Return -1 where it does.

**7.4 Tunes for one player.** Name each tune of the game when making the
player. The tool selects from them the core's switches (2.1), the blocks
a link keeps, the page area, the room and the workspace.

| Requirement | A tune that fails it |
|---|---|
| The `-dtx` option and the unit of the player's reader | The tool reports an error, and init returns -1 (step 3). |
| The player's bytes plus the tune's are at most the workspace's | Init returns -1 (step 4). |
| N, or in version 2 the long at 32, is at most the room's bytes | Ticks read the host tune and the bank. Beyond their reach (5.5) init returns -1. |
| Player and tune are made with the bank the host passes | Init returns -1 (steps 3 and 6). |
| Each feature is in a tune named, or the player is made with `-carried` | The result is undefined: a link leaves out unused blocks. |

A tune the player was made for meets all five. Init tests the first
four.

**7.5 Memory.** Allocate one workspace, of the long at 20 of the player,
and pass it for each tune. The column buffers are in the workspace, and
every tune uses the same ones: a host tune has their size, at 24, and no
buffer. With DTX6 the size includes the 252 bytes that put the buffers
on a boundary of 256 bytes (DTX, abi.md 3). A buffered core's ring
(2.12) is separate.

For a tune made later, add the long at 36 of the player and the long at
24 of the tune. Where the sum exceeds the workspace, allocate the sum and
write it to 20 of the player before init.

The player reads the packed table and the transformation block in the
host tune while it plays. Keep them unchanged until exit or the next
init. To load without a pause, use two buffers: load into one while the
other plays.

**7.6 Tick cost.** Ticks read each row relative to the program counter
and save 12 cycles (5.5), at any distance between player and tune: the
sources are in the room. Where the room would end beyond 32,767 bytes
from the first handler, the tool selects absolute reads and leaves the
room out.

**7.7 The resident bank.** A bank has the source tables that several
tunes of a game share. The host loads it once. A bank is optional:
without one, the player and every tune are the files of 7.1 and of
version 1.

    ymxr-sndh -bank a.ymxr b.ymxr > GAME.YMI
    ymxr-sndh -host -useGAME.YMI a.ymxr b.ymxr > PLAYER.BIN
    ymxr-bind -host -useGAME.YMI < a.ymxr > A.YMT

`-bankN` selects the tables that N tunes or more use, 2 where N is
absent. A tune counts once for a table it has twice. Every other table
remains in its tune. Load the bank on a long. Offsets count from its
first byte.

| offset | bytes | what it is |
|---|---|---|
| 0 | 4 | `YMXI` |
| 4 | 2 | 1, the version |
| 6 | 2 | Tables |
| 8 | 4 | Id, the CRC-32 (IEEE 802.3) of the bytes from 12 on |
| 12 | Variable | DTX1 tables, each padded with zeros to a long |

| Ticks | Where they read a bank table | Memory |
|---|---|---|
| PC-relative, 7.6 | The copy in the room | The room has the size it has without a bank. |
| Absolute | The bank, at any distance below or above the tune | A shared table is in memory once. |

Keep the bank unchanged while a tune plays. Init writes the index
entries in the host tune where the near part is used there, so a tune
can be started again, also with the bank at another address.

A bank adds 150 bytes to the player and, to each tune with K tables in
it, 12 + 8K bytes. A player whose tunes have no table in the bank is the
player without one, and so is a tune.

Make the bank, the player and the tunes again after a change to the
tunes that share a table: the id differs, and init returns -1 for a tune
of the earlier bank. A bank saves memory where the tunes that share its
tables are loaded together. Where the game loads one tune at a time, it
saves space on disk, and the memory has every table of the bank.
