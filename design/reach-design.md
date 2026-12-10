# The reach of the buffered cores with the lookup (#473, stage 2b)

Snapshot 201a503 against 2628548, with stage 3a (f60d968) beside it. Each
figure comes from a listing or a run of a script under scripts/.

## Findings

1. The bytes before `ymxr_handlers` leave the reach of a page and of a
   source as it was. Both reaches end 32,767 bytes past `ymxr_handlers`,
   and the page area and the tune begin at or past `ymxr_end`: the reach
   past the core is 32,767 less the bytes from `ymxr_handlers` to
   `ymxr_end`, 4 fewer on each of the 16 buffered cores with the lookup
   than on the plain twin.
2. A move of buffered code past the handlers restores the offset of
   `ymxr_handlers` and costs the reach one byte for one byte.
3. The bytes from `ymxr_ref` to the handlers (lookup_ref.S, cut.S,
   copy.S) set the pad before the first lookup instance, modulo 256. On
   `map-abs` that pad is 0 on the buffered core: 2 more buffered bytes in
   cut.S or copy.S add 254 bytes from `ymxr_handlers` to the end.
4. The rig's `fallback_tune` needs AREA_AFTER on the buffered core because
   `placed` puts the tune on the next 256-byte boundary past the area: 107
   bytes past it on the buffered core, 57 on the plain one.

## The reach rule

- A page read is `move.b d16(pc),YM_SELECT+2.w` in a lookup instance
  (lookup_ticks.S, LKEY), on PCREL and absolute builds alike. Init
  (lookup_prefill.S) requires the area even and at or past `ymxr_end`, and
  fills X pages with QT + 255 + 256X at most `ymxr_handlers` + 32,767 less
  the area's address.
- On PCREL builds, init (init.S, ymxr_inreach) requires a source's last
  byte within 32,767 bytes past `ymxr_handlers`.
- The tools count both from the core's field at 26, `ymxr_handlers` less
  the core's first byte with the lookup in (sndh.go, TunesEnd, Area).
- Word offsets from `ymxr_base`, in buffered cores: the jump table's
  `bra.w`, `jsr d16(a4)` to a writer (ECALL), `ymxr_bsites`, a lookup
  kind's descriptor. The farthest is ymxr_kinds, 19,676 bytes in.

## The cores, plain against buffered

`ymxr_handlers`, the bytes from it to `ymxr_end`, and the pad before the
first lookup instance (`ymxr_lt0` less `ymxr_look`). The patch changes no
byte of a core, so the 2b columns are the figures before and after it.

| core | handlers, plain | 2b | 3a | to the end, plain | 2b and 3a | pad, plain | 2b |
|---|---|---|---|---|---|---|---|
| map | 23376 | 24610 | 25434 | 10114 | 10110 | 94 | 90 |
| map-cb | 23700 | 24934 | 25758 | 10626 | 10622 | 222 | 218 |
| map-abs | 22660 | 23992 | 24812 | 10278 | 10274 | 4 | 0 |
| map-abs-cb | 22984 | 24316 | 25136 | 11302 | 11298 | 132 | 128 |
| map-lean | 23286 | 24520 | 25344 | 9354 | 9350 | 62 | 58 |
| map-lean-cb | 23634 | 24868 | 25692 | 9866 | 9862 | 190 | 186 |
| map-lean-abs | 22570 | 23902 | 24722 | 9774 | 9770 | 228 | 224 |
| map-lean-abs-cb | 22918 | 24250 | 25070 | 10030 | 10026 | 100 | 96 |
| map-perf | 23634 | 24872 | 25696 | 14472 | 14468 | 88 | 84 |
| map-perf-cb | 23988 | 25226 | 26050 | 15000 | 14996 | 216 | 212 |
| map-perf-abs | 22918 | 24254 | 25074 | 14892 | 14888 | 254 | 250 |
| map-perf-abs-cb | 23272 | 24608 | 25428 | 15164 | 15160 | 126 | 122 |
| map-perf-lean | 23544 | 24782 | 25606 | 13688 | 13684 | 56 | 52 |
| map-perf-lean-cb | 23922 | 25160 | 25984 | 14216 | 14212 | 184 | 180 |
| map-perf-lean-abs | 22828 | 24164 | 24984 | 14108 | 14104 | 222 | 218 |
| map-perf-lean-abs-cb | 23206 | 24542 | 25362 | 14380 | 14376 | 94 | 90 |

## The 1,234 bytes of the default build ($6022 against $5B50)

buffer.S adds 2,176: the play call and the empty ring 182 (ymxr_bempty
to ymxr_bended), ymxr_bclaim and ymxr_prow 68, the writers 714 (ymxr_pt to
ymxr_pcd), the advance's emitters 974 (ymxr_erow to ymxr_widereset) and
init's ring 238 (ymxr_bring, ymxr_bsites). The jump table adds 4; init.S
26, sync.S 26, lookup_remap.S 20, stop.S 6, lookup_kinds.S 2, cut.S 2 and
copy.S 2 add 84; play.S, start.S, lookup_start.S and lookup_pages.S are
1,030 bytes shorter, with the emitters called in place of the writes.
Each reference into buffer.S from another file is a word displacement
(`.w` branches, `(pc)`, `d16(a4)`); the tick handlers reach no buffered
code.

## A move past the handlers

- The play call and the writers stay before the handlers. Code moved
  past them begins at `ymxr_end` less 1,234, 32,438 to 38,988 bytes from
  the core's first byte, past 32,767 on 14 of the 16 cores: there the
  jump table's `bra.w` fails to assemble, and an ECALL, a long immediate,
  assembles into a jsr with a negative displacement.
- The emitters and init's ring (1,212 bytes) can move with their `.w`
  branches at no cycle cost. With 1,234 bytes past the handlers on the
  default build (scripts/moveprobe.py) the reach past the core is 21,423
  bytes against 22,657, and init of `fallback_tune` fills 56 of 124 pages
  against 61, the area past the tune.

No move is proposed.

## The patch, as steps

`reach.diff` is against 201a503 and applies to f60d968 (`patch
--dry-run`).

1. YMXR.S, in the `.if YMXR_MAP` block before `.include
   "player/lookup_ref.S"`: a comment with the reach and the rule below.
2. test_ymxr.py, `buffered_builds`: with MAP, assert the buffered core's
   `len(code)` less `ymxr_handlers` at most the plain core's, for
   `-advance`, `-ticked` and `-split`.
3. test_ymxr.py, `buffered_pair`: the docstring's last sentence names the
   256-byte boundary of `placed` as the cause.

## The placement rule

- Buffered code goes before `ymxr_ref`: buffer.S, or a file included
  before lookup_ref.S. Stage 3's model (buffer.S, emits.S, play.S,
  effect.S) is there: 3a moved the handlers by 824 bytes and left each
  pad and each byte count to the end as at 2b.
- cut.S and copy.S keep the 4 buffered bytes of 2b; for stages 2c and 2d
  a path that differs goes in buffer.S. Where cut.S or copy.S assembles B
  more bytes in the buffered core, a pad of (-B) & 255 bytes after copy.S
  in the buffered core returns each pad of the table, before the
  handlers and out of the reach.
- From `ymxr_handlers` to `ymxr_end` the buffered core assembles the
  plain core's bytes; lookup_checks.S stays equates and checks.
- A writer and an immediate of `ymxr_bsites` stay within 32,767 bytes of
  `ymxr_base`.

## Checks

- Against 2628548, every switch set, library and SNDH: `plain cores: 128
  identical, 0 differ`. Against 201a503, the switch sets of bvar2b.sh:
  `buffered cores: 64 identical, 0 differ`.
- A pad of 0 to 254 bytes at the end of buffer.S: 10,110 bytes from
  `ymxr_handlers` to the end for each of the 128 pads. At the end of
  copy.S: 10,110 less the pad up to 90, then 10,274.
- `-map -ticked -frames120`, two mapped fixtures and `fallbacks`: `3
  tunes, 0 left out, 11670 ticks, ... play as the plain player, ... no
  play call finds the ring empty`.
- `-map -split -frames120`, the fixture
  `a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start`:
  plain 979 (most 2472), advance 1168 (2718), play 213 (482), 41.1%
  (29.4%); `F 366 cycles: 1 within F + 25% of the plain call on average
  and F + 40% at most`.
- `fallbacks` with the area right after the core, on a copy of the rig:
  on the 256-byte boundary, `AssertionError: fallbacks.ymxr: the buffered
  core's init reports -1`; on the next even address + 2, `1 tunes, 0 left
  out, 4710 ticks, ... play as the plain player`. The sources end 62 or
  63 bytes past the tune's address, which is 32,736 bytes past the
  handlers on the boundary and 32,632 on the even address (plain: 32,690
  and 32,636).
- Step 2: passes on the 8 switch sets of a buffered `-map` run; with 2
  more bytes in copy.S under `-abs`, `the buffered core is 10528 bytes
  from ymxr_handlers to its end, and the plain core 10278`.

## Risks

- The pad on `map-abs` is 0: the first buffered bytes added to cut.S or
  copy.S cost 250 bytes of reach against the plain core there. Step 2
  covers the switch set of a run; scripts/mapvars.sh and scripts/pad0.py
  list all 16.
- ECALL and `ymxr_bsites` assemble a word offset past 32,767 without an
  error. A check of each target at the end of YMXR.S would make it one;
  an `.if` in ECALL fails on sync.S's writers, which follow their calls.
- A buffered core without the lookup records 0 at 26, so a tool counts a
  file's reach from the core's first byte, and each byte of that core
  comes off it: 874 bytes more than the plain core at 2b, 1,682 at 3a.
  Init counts from `ymxr_handlers`. A field at 26 in every buffered core
  is a change of BINARIES.md 2.2.
- More than 10,104 bytes added at the end of buffer.S put copy.S's `lea
  ymxr_lwmap+2(pc)` out of range on `map-perf-cb` (10,440 on `map`).
