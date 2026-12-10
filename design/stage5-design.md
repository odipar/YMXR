# Stage 5 of #473: the tools, the binaries and the docs

Against snapshot 2e6d32a and main at 31e8e37 (0.37.0). Figures: rmac's
32 SNDH cores of perf, abs, map and cb, plain and buffered, in a copy of
the snapshot with section 1's descriptor, and a probe of go/sndh there.

## The base

main has 13 commits past 2628548: the first implementation (68k, rig,
tools: `-buffered`, `-fill[N]`, `-fillNf`, `FrameAt`, 32 `-buf` cores,
BufferedDocTest, ReachTest, buffered.md), `-periodQ` and #468. The 64
plain cores of both are one set, byte for byte; the stub is 1,946 bytes on
main, 1,808 on the snapshot. 16 buffered pieces tables add about 4.1 MB to
go/binaries/data and each executable in 0.32.0's form, 0.8 MB in #468's.

## 1. The cores

Sixteen now, the twins of perf, abs, map and cb without the lean tick and
the deferred start; stage 4 adds the 16 with `-defer`. A name is the
twin's with `-buf` before `.bin`, after the 64 in Binaries.all() and
binaries.go, nested as main does; release/publish.sh reads binaries.go.

| core | bytes | over the twin | `FRAME_MAX` | field 20 | field 26 |
|---|---|---|---|---|---|
| `YMXR_sndh-buf.bin` | 18,432 | 3,404 | 548 | 3,456 | 9,952 |
| `YMXR_sndh-perf-cb-buf.bin` | 20,954 | 3,408 | 548 | 3,456 | 10,260 |
| `YMXR_sndh-map-buf.bin` | 37,988 | 3,776 | 596 | 3,716 | 27,878 |
| `YMXR_sndh-abs-map-buf.bin` | 37,530 | 3,870 | 620 | 3,764 | 27,256 |
| `YMXR_sndh-perf-abs-map-cb-buf.bin` | 43,120 | 3,874 | 620 | 3,764 | 27,960 |

The 16 are 481,684 bytes, a `.pieces` table each. A buffered core adds
`FRAME_MAX`, a slot's bytes, a word at 36, or 40 with the lookup (main's
`FrameAt`); the plain cores keep their bytes (32 of 32), and the 8 map
cores their lookup pads and page reach. The ring's size and the advance
get no field: the host sizes the ring from `FRAME_MAX`, the workspace's
two slots are in field 20, SNDH init returns the advance, the jump table
has it at +12. The ring's block (36 + 2 `FRAME_MAX`) follows the claims
block, so the claims block is past the last 60 bytes of `YMXR_FIXED`.

## 2. The option and the host interface

- `-buffered` in ymxr-sndh, ymxs-to-sndh, ymxr-prg and ymxs-to-prg, as on
  main (`Options.Buffered`, `Named(..., buffered)`, TAGS, `Tags`, four help
  texts: `the core with the ring, which an advance fills ahead of the play
  call`). Bit 7, 128: `the core's flags at 22 read F, and the ring asked
  for needs bit 7 set`; with `-lean`, main's `-buffered is built without
  the lean ticks: -lean names another core`.
- SNDH init with `YMXR` in `d1` and `d2`: `a4` the header, `a0` out the
  advance; a `-cb-buf` core reads `a0` to `a3` as callbacks in that call.
  Without the magic init keeps `a0`, and each play call runs the advance
  into the workspace's two slots, at both calls' cost (tools.md 12.1).
- The SNDH advance: `d0.l` frames in, the frames appended out, every other
  register kept (choice 3). The library (`YMXR.S`, `-dYMXR_BUFFERED=1`):
  `bra.w YMXR_advance` at +12, `a0` the workspace, `d0.l` 1 where it wrote
  a frame, else 0; init reads `a3`, the header or 0.
- The header, 16 bytes, from init to exit: 0 the ring's first byte, even;
  4 its bytes; 8 the read index; 10 the write index; 12 busy; 13 to 15 0.
  The host writes 0 and 4, init the rest. The core uses (the bytes, 32,766
  at most) / `FRAME_MAX` slots; under two init reports -1. N frames ahead
  are N + 1 slots: 2,740, 2,980 or 3,100 bytes for the rig's 4; 32,766
  bytes are 58, 53 or 51 frames ahead.
- The program writers (BINARIES.md 4.11) size it in slots: `-fillNf` N
  frames ahead, (N + 1) `FRAME_MAX` at the stub's field 30, 2 more in the
  BSS; `-fillN` 2 slots to 32,766 bytes; `-fill` 4 frames (choice 4). The
  stub passes the header with the magic; its key loop calls the advance.
- Reports: ymxr-sndh `-buffered, slots of B bytes`, a workspace 1,260 to
  1,420 bytes over the twin's; ymxr-prg `fills a ring of N frames, B bytes`.

## 3. What the tools reject until stages 2c, 2d and 4

The buffered init accepts every bound tune; the rig leaves out bits 4, 6
and 7 of the effects byte (`BUFFERED_LATER`). With `-buffered` the four
writers exit 1 at the first such subtune, before a core is read:

| bit | line | off in |
|---|---|---|
| 4 | `subtune N defers a start, and the buffered cores of this release do not play a deferred start` | stage 4 |
| 6 | `subtune N cuts a source, and the buffered cores of this release do not play a cut` | stage 2c |
| 7 | `subtune N copies from frame, and the buffered cores of this release do not play copy from frame` | stage 2d |

Without the first, bit 4 reaches `binaries.Read` of an absent core. Each
line is a row of tools.md 12.2 and a case in ParityTest and sndh_test.go.
Its stage deletes the line in both trees, the row and the `BUFFERED_LATER`
entry in one change, and the case builds the kit's tune with `-buffered`.

## 4. The field at 26

Every buffered core records `ymxr_handlers` less its first byte:
`(ymxr_handlers-sndh_core)*(YMXR_MAP|YMXR_BUFFERED)`. Init counts a
source's reach from there (ymxr_inreach); TunesEnd, the `-pcrel` lines and
Area count from the field, so the tool code stays: the probe builds the
kit's `counted` and `voices` on the patched `YMXR_sndh-buf.bin` with
TunesEnd from 9,952. A buffered case in the tools needs that offset from
another place, and the field is the format's place for it.

| reach past the core's last byte | plain twin, 0 | buffered, 0 | buffered, recorded |
|---|---|---|---|
| `YMXR_sndh-buf.bin` | 17,739 | 14,335 | 24,287 |
| `YMXR_sndh-perf-cb-buf.bin` | 15,221 | 11,813 | 22,073 |

The plain cores keep 0, 6,820 to 7,124 bytes short of init's reach. 2.1,
2.2's row 26, 2.3's bit 2 and the comment at +26 read "with the lookup or
the ring". A link moves the field; on stage 4's `-defer-map-buf` cores it
passes 32,767, unsigned in main's link.go and signed in 0.32.0's.

## 5. Tests

- BinariesTest: all() 67 to 83, 99 after stage 4; bit 7; `FRAME_MAX` at
  `FrameAt` equal to the core's equate (main asserts one for all 32);
  field 26 equal to `ymxr_handlers`; field 20 and sizes against 2.1, 2.2.
- LinkTest: the 16 tables, a link of every block equal to the core, the
  field at 26 with and without the lookup, a set linked on `-buf`.
- PlayerTest: 2.2's 36 and 40, 2.3's bit 7, 4.2's 30, 4.3's bit 3.
  ParityTest: `-buffered`, section 3, `-lean`, main's ring test in slots.
  ReachTest over `-map-buf`, and the word offsets from `ymxr_base` (ECALL,
  `ymxr_bsites`) rmac writes past 32,767 without an error. BufferedDocTest
  against 2.12, the `BS_` equates and performance.md.
- RigCallsTest: `-buf`, `-buf -map`, `-buf -abs -map`, `-buf -cb` play the
  built tunes under `-advance -linked` and `-ticked -linked`. Go: sndh_test
  (names, section 3, `-lean`, reach), prg_test, link_test, help_test.
- The rig on tool-built files: `linked_player` with `-buffered` (`asked`,
  `flagged`, `core_name` gain bit 7) under `-advance` and `-ticked`; the
  SNDH entries (the magic, `d0` frames, `a0` kept without it, exit
  empties the ring, `-cb-buf` reads both); `-ring` under Hatari (main's
  ring_runs): `ymxr-prg -vbl` plain against `-buffered`, `-fill` and two
  slots, frame writes equal, tick writes counted, 0 calls at `ymxr_bempty`.

## 6. Docs

- BINARIES.md: 2.1 (twins, flags 132, sizes, reach), 2.2 (rows 20, 26,
  36, 40), 2.3 (bit 7), 2.7 to 2.9 (the magic, `a4`, `a0`, exit, a slot),
  2.10 (bit 7, section 3), new 2.12 Buffered cores (header, slot, advance,
  play call on an empty ring, end of the tune, the block a host writes,
  the frames ahead G covers); 4.2 to 4.7, 4.11 The ring; 5.1, 5.2, 5.4.
- tools.md: 2, 7.5, 7.6, 12.1 to 12.4, 13.1 to 13.3, 15 (+12, `a3`; 15.3
  reads 2,120, 2.2 and the equates 2,196), 16.5, 17.1 (rows `-advance`,
  `-ticked`, `-split`, `-ring`; the rig's usage lists three, the table 0).
- glossary.md (advance, buffered core, `FRAME_MAX`, ring, slot; main's
  command and left to play go), LINKER.md (32 cores, 64 today), the data's
  README (35 binaries, 67 today), performance.md, buffered.md, RELEASES.md.

## 7. Passes

Each ends with `mvn -q test`, `go test ./...` and its rig runs.

1. The base (choice 1). Check: plain cores against 2628548; `-advance`,
   `-ticked`, `-split` on the 16; main's other tests.
2. The descriptor (YMXR_sndh.S). Check: plain cores, map pads as before.
3. The binaries and tables. Check: BinariesTest, LinkTest.
4. The tools in both trees. Check: ParityTest, the Go tests.
5. The rig on tool-built files. Check: RigCallsTest, `-ring`.
6. Docs and figures. Check: the doc tests.
7. The release, after 2c, 2d, 3 and 4. 2c and 2d: the bit 6 and 7 lines
   off with their `BUFFERED_LATER` entries; cut.S and copy.S under the
   placement rule, or 2.1 reports the page reach lost. 3: 3c's report and
   frame length (a Hatari VBL is 49,100 MFP cycles, so a followed source's
   events drift 52 cycles a frame and `-ring` differs on a tune with one);
   G and its frames ahead, for `-fill`; the final `FRAME_MAX` and
   `YMXR_FIXED`; 3d before performance.md's figures. 4: the 16
   `-defer-buf` cores, the bit 4 line off; field 26 past 32,767 (plain
   `-defer-map` at 27,558 to 28,310, plus about 3,800); ECALL and
   `ymxr_bsites` offsets checked within 32,767.

## Choices for the user

1. Base: 473 onto main (main's buffered 68k and rig replaced, `-periodQ`,
   #468 and the tools kept), or main merged into 473. Onto main is
   shorter: #468 and the buffered tool code come with it.
2. `-buffered -carried`: 0.33.0 rejects it (your call, 2026-12-07); the
   rig's SNDH checks use `-carried`. Allowing it is a line less.
3. `d0` 0 at the SNDH advance: until the ring is full (0.33.0; main's stub
   passes 0) or 0 frames (the snapshot).
4. `-fill`: 4 frames ahead or main's 8,192 bytes; a cap at G's frames.
5. The claims block: placed from `FRAME_MAX` in 5.2, or a descriptor word.
6. A release before 2c, 2d and 4 with section 3's lines, or after.
7. buffered.md: rewritten for the slot ring, or deleted.
