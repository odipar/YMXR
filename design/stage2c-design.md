# Stage 2c: cuts in the buffered core

Scope: cores with YMXR_BUFFERED=1, YMXR_MAP=1, YMXR_DEFER=0, and tunes
with a cut (effects bit 6) without the deferred start (bit 4, stage 4) or
copy from frame (bit 7, stage 2d). Figures are measured on the plain map
core of 2628548 (YMXR_PCREL=1), 300 frames, ticks fired between play
calls as `-ticked` fires them (s2cd-design/tools/cost.py, hits.py),
unless marked as an estimate. Line numbers are of 2628548.

## 1. Frame-time paths

"Read" lists what a tick changes or what only an emitted frame writes.

| Path | Read | Written | Level 7, a2 | Buffered form |
|---|---|---|---|---|
| `_xunset` (effect.S 315) | `\ctrl.w`, whether the timer counts | FX_CUT | - | FX_SELECT, `and.b #7`; d3 from `_rmk` is the model's (2b) |
| `_xnow`, `_xcut`, `_xhead` | - | FX_CUT, FX_CRUN, FX_MAP, FX_RUN | - | unchanged |
| ymxr_xcut, xrows, xhead, xpass, XROWS, XLOOP | cut index, source header | registers | - | unchanged |
| ymxr_kone, one column (cut.S 261) | vector; running row by ymxr_runrow where bit 5 is 0 | TICKC_SEL, TICKC_PTR, TICKC_LASTP, TICKC_CELL, loop word, vector; FX_FIRST, FX_ROWS, FX_SHAPE 4 or 7 | 280-299; `lea` 304 | ymxr_pwk, or ymxr_pw0 at row F |
| kone `.wide`, `.columns` | as above | env or cwide: KD_SEL out of ymxr_wide, KD_PTR, cells, loop word, KD_LASTP, vector | to 401; `lea` 405 | ymxr_pwk of two or three columns |
| ymxr_kstartr (431) | vector; runrow; ymxr_page and ymxr_lfill (xfill, xpage) | registers, xput, page byte, vector; FX_LOK, FX_LMAP to FX_LBYTE | 553-620; `lea` 631 | ymxr_plk; the fill by 2b-2's writer |
| ymxr_recut `.none`, `.fkeep`, `.fwhole` | FX_SHAPE, cut index | FX_CRUN | - | unchanged |
| recut `.fone` (707) | vector; at level 7 SQ_SEL and SQ_VAL bit 7, or TICK_SEL and TICK_PTR | TICKC_SEL, KPUT1, vector; FX_SHAPE 4 or 7 | 720-749; `lea` 757 | ymxr_pwk, register FX_BSEL |
| recut `.fwide` (765) | vector; KD_SEL a column of the running handler; runrow | env or cwide in full, vector; FX_SHAPE 8 or 9 | 793-857; `lea` 860 | ymxr_pwk, registers from the model |
| recut `.within` (866) | vector, ymxr_kindof (TICK_SEL), TICK_PTR | ymxr_xput: places, cells, last row's place, loop word | 892-907; `lea` 909 | ymxr_pwk or ymxr_plk |
| recut `.general` (911) | vector, kindof of both kinds, TICK_SEL, SQ_SEL or ONE_SEL; page, fill; runrow | registers out of the running kind, xput, page byte, vector; FX_SHAPE, FX_LOK | 921 on | ymxr_plk; fill as kstartr |
| ymxr_xput (85) | TICK_PTR+PLACE_LO it wrote | places, cells, last row's place, loop word | callers' | the writers' body |
| ymxr_xreset `.one` (1177) | vector | TICKC_PTR at row F, TICKC_LASTP | 1188-1197; `lea` 1198 | emitted writes, as 2b's ymxr_widereset |
| xreset `.kinds` (1200) | vector, kindof, TICK_PTR+PLACE_LO it wrote | KD_PTR a column at row F, KD_LASTP | 1219-1236 | emitted writes through the descriptor |
| xreset, cut 0 | as ymxr_widereset | | | 2b's buffered widereset |
| ymxr_syncxreset (sync.S 643) | vector (SECOND) | as xreset, TWS_P2 | 644-662 | ymxr_syncreset's buffered form |
| `_rstop` (effect.S 99) | - | MFP | - | 2a: EANDI, EMBI |

Every routine with a `lea YM_SELECT.w,a2` uses a2 as scratch before it;
in the advance a2 is the slot pointer, so the three call sites in
effect.S (`_xunset`, `_xcut`, `_xrow`) save and restore it. kone `.wide`
and recut `.fwide` use a6 for a descriptor, and kstartr and recut
`.general` `link a6`; in the advance a6 is the code pointer, so these four
use another register.

## 2. The model

- Whether the timer counts: FX_SELECT, as 2b's `_rmk`.
- The running handler: ymxr_brun (2b), in place of the vector.
- The running register of one column: FX_BSEL. 2b writes it at a start
  of the general handler, of a lookup kind and of several columns; 2c
  writes it at a start of a square too (ymxr_esquare, ymxr_elsquare),
  since `.fone` reads SQ_SEL of a running square. A one-row source
  runs `.fkeep`, which leaves the handler as it is.
- The registers of several columns: out of FX_BSEL and the shape's
  columns. For targets 14 to 24 the first register and the column count
  select one target (two columns: R0, R2, R4, R11, R8, R9, R10; three:
  R0, R2, R4, R11), and ymxr_kindof reads them the same way. The register
  of each column is then ymxr_wide's row, or the lookup kind's column
  order as 2b's start writes it. The record keeps FX_SIZE 60; FX_BTGT at
  byte 58 (the target at the last start) is the alternative (question 2).
- The place: read at play (section 4), as the issue's table places it.
- FX_CUT, FX_CRUN, FX_FIRST, FX_ROWS, FX_SHAPE, FX_LOK, FX_RUN, FX_MAP
  and the page fields stay at the advance, written as the plain frame
  writes them. FX_BLOOK is set after kstartr and a `.general` recut
  through the mapping, and cleared after the identity's kinds.

A source that plays once halts its timer at a tick (`_halt`:
`andi.b #keep,ctrl`). The plain frame then reads the timer as stopped and
skips the recut; FX_SELECT keeps the select, and the advance recuts. A
guard at play does not repair this: the advance has already moved
FX_CRUN, FX_SHAPE and FX_FIRST for the frames after it. Stage 3 writes
FX_SELECT 0 at the halt's tick (section 6).

## 3. Writers

In KPUT1 and ymxr_xput only the place depends on the running row. The
loop cell (row RR inside the cut, else row F, 0 where the source plays
once), the last row's place (row L, the low word) and the registers are
constants the advance computes. The cut's writers are 2a's ymxr_pw and
2b's ymxr_pl with one more step after ymxr_prow, the clamp: the row where
F <= row <= L, otherwise F. TICKC, TWC and TWCT share TICK_SEL (+3),
TICK_PTR (+8) and the column stride BW_COL (12, or 14 under PCREL=0),
checked against both cores' symbols, so ymxr_pw writes each of them.

| Writer | Values | Bytes | At play |
|---|---|---|---|
| ymxr_pwk: counted kind through the identity, row kept | F and L, longs; ymxr_erow's values; ymxr_pw's values (cells offset TICKC_CELL, TWC_CELLS or TWCT_CELLS, LASTP offset and place) | 46 one column, PCREL; 70 three columns, PCREL=0 | prow, the clamp, then ymxr_pw1 |
| ymxr_pw0 (2a), bit 5 set | places at row F | 34 to 50 | as 2a |
| ymxr_plk: lookup kind, row kept | F and L; erow's values; ymxr_pl's values with the page byte | about 70 | prow, the clamp, then the body of 2b-2's ymxr_pl |
| ymxr_pl0 (2b), bit 5 set | places at row F | as 2b | as 2b |
| xreset | ELOCK, EHANDLER, a place a column and KD_LASTP by EW1 (a long under PCREL=0), EUNLOCK | 28 one column to 50 three | the writes |

`.fone`, `.fwide` and `.within` through the identity call ymxr_pwk, and
`.within` through the mapping and `.general` call ymxr_plk. The plain
`.within` leaves the registers and the vector as they are; the writer
writes them with the model's values, which equal them at play, so one
writer serves both (question 3). The row of `.fone` and `.within` is the
place less row 0, below R, so ymxr_prow's modulo leaves it as it is; a
start reduces it modulo the new source's R, as ymxr_runrow and ymxr_rem.
The values of F and L are longs, the place's width (question 4).

## 4. Reads at play

The running row: TICK_PTR of the running handler at +8, for every kind
that steps a place, or bit 7 of SQ_VAL for a square, read by ymxr_prow
inside the writer's window. The handler is the model's, which equals
the vector at play: a CX handler of 2d replaces the vector only until
the head of the effect's next row writes it back. The place is the only
handler operand a writer reads.

## 5. Test tunes

Path hits, plain map core, 300 frames. The tunes marked "halts" end a
source that plays once at a tick (counted at `*_halt`).

| Tune | Paths | Build |
|---|---|---|
| cut.ymxr (kit) | recut `.fone` 250, kone 25, `_rstop` 25 | as is |
| a cut past row 0 that excludes the repeat | xreset 67, kone 34, recut 33 | as is |
| a recut on a stopped timer read by the select | kone 51, runrow 17 | as is |
| a square, one row and a counted source | recut 102 (`.fkeep` 17, `.fone` 85), xreset 17 | as is |
| starts at the running row inside a cut | kone 51, runrow 51 | as is |
| starts under the whole table after a cut | recut `.fwhole` 34, xreset 34, widereset 17 | as is |
| sources of two and three columns | kone `.wide` 85, recut `.fwide` 32, `.within` 119, xput 119, xreset `.kinds` 17, runrow 49 | as is |
| recuts on the timers that share a control | recut `.fone` 51 | as is |
| starts through a transformation | kstartr 34, xpage 51, recut `.general` 17, `.within` 50; ymxr_remap 17, ymxr_rmove 34 (2b-2) | as is, after 2b-2 |
| deferred starts under a cut at 1, through a transformation, recuts while pending | kone, kstartr 34, `.within` 34 | no-defer twin |
| cuts.ymxr (kit): 120 `_xunset`, 60 recuts, 60 halts | kone 120, recut 60 | no-defer twin; halts |
| a source that plays once under a cut: 49 `_xunset`, no recut, 50 halts | kone 17 | halts |
| deferred starts between a cut and the whole table: 17 halts | kone 68, runrow 34 | no-defer twin |

No tune reaches ymxr_syncxreset: no tune of the kit or the fixtures
syncs and cuts (question 6). Kinds lg and lh under a cut are not
reached either (2b's gap).

## 6. Rig changes

- BUFFERED_LATER leaves out bit 6 on builds with MAP.
- buffered_names under -map adds cut.ymxr, the 13 cut_cases fixtures,
  the no-defer twins of cuts.ymxr and the four deferred fixtures (the
  defer-bit edit at run time, as 2b's undeferred).
- The two tunes whose halts precede a recut (cuts.ymxr, the plays-once
  fixture) run after stage 3, or the rig marks them stage 3's
  (question 1).

## 7. Frame size

A start under a cut adds F and L (8 bytes) to the start's 62: 70 for
three columns under PCREL=0. A row can recut, remap and reset its
place: recut 70, a move remap 20 (2b-2) and a reset of three columns 50,
about 140 bytes (estimate). FX_LONGEST becomes about 12+140+6 = 158,
and FRAME_MAX about 38+4*158+126 = 796 against 548; the rig's
`-advance` measures every frame against it. With FX_LONGEST under
`.if YMXR_MAP`, cores without MAP keep 548 (question 5).

## 8. Cost

Measured, plain, cycles a frame (average/most) and a call:

| Tune | Frame | Routines, calls x cycles |
|---|---|---|
| cut.ymxr | 1967/2750 | recut 250 x 914, kone 25 x 672 |
| cuts-nodefer | 2037/3570 | kone 120 x 651, recut 60 x 916 |
| two and three columns | 3204/9676 | kone 85 x 1442, recut 151 x 986, xput 119 x 369, xreset 17 x 650 |
| through a transformation | 2650/9886 | kstartr 34 x 1160, recut 67 x 998, xpage 51 x 288 |
| whole table after a cut | 2051/5940 | kone 34 x 686, recut 50 x 704, widereset 17 x 524 |
| a cut past row 0 | 1501/4086 | kone 34 x 672, recut 33 x 916, xreset 67 x 300 |

Estimates, with stage 1's fit (370 + 20 a register + 8 a byte of code):
the advance runs the plain path less its window, and the window's work
runs at play, so a writer costs its bytes, about 46 x 8 + 50 = 420
cycles for a one-column recut. cut.ymxr: 370 + 250/300 x 420 + 0.17
registers x 20 = 723 against 370 + 25% x 1967 = 862, the smallest
margin of the stage. cuts-nodefer about 634 against 879; two and three
columns about 765 against 1171. At most: four cut starts of 70 bytes,
370 + 2240 = 2610 against 370 + 40% x 9676 = 4240.

Code, estimate: ymxr_pclamp 20 bytes, two entries 12, FX_BSEL at square
starts 12; the advance side of kone, kstartr, recut and xreset replaces
its windows with emits, about 400 bytes on buffered map cores.

## 9. Dependencies and passes

- 2b-1: FX_SELECT, FX_BSEL, FX_BLOOK, ymxr_brun, shape 10 in kindof and
  `.cols`.
- 2b-2: ymxr_pl with ymxr_prow (place kept), the fill at play, ymxr_remap
  and ymxr_rmove at play (the transformation fixture reaches both).
- Stage 3: FX_SELECT 0 at a halt, for cuts.ymxr and the plays-once
  fixture.

2c exceeds one pass. 2c-1: the model reads, FX_BSEL at square starts,
ymxr_pwk, kone, recut `.fkeep` to `.within` through the identity, xreset,
the a2 and a6 changes (11 tunes above). 2c-2, after 2b-2: kstartr, recut
`.general`, `.within` through the mapping, ymxr_plk (2 tunes).

## 10. Risks

- cut.ymxr's average margin of about 140 cycles (estimate).
- FRAME_MAX near 800 on map cores: a ring of 5 slots grows by about
  1250 bytes.
- The registers of several columns out of FX_BSEL rest on the first
  register and column count of targets 14 to 24 selecting one target.
- Untested: ymxr_syncxreset, kinds lg and lh under a cut.
- Check 1 does not detect a read of a handler's place at the advance;
  only `-ticked` shows it.

## 11. Verification

While developing: one tune, one mode, `test_ymxr.py -map -advance
-frames60 <tune>`, then `-ticked`, then `-split` on cut.ymxr for cost.
Order: cut.ymxr, a cut past row 0, the square fixture, starts at the
running row, two and three columns, recuts sharing a control; 2c-2 the
transformation fixtures. Full `-advance`, `-ticked` and `-split` with
-map at the end of the stage only.

## 12. Questions for the user

1. cuts.ymxr and the plays-once fixture: run them after stage 3, or
   bring stage 3's halt into the model now.
2. The registers of several columns out of FX_BSEL and the shape (no
   new byte), or FX_BTGT at byte 58.
3. `.within` through the start's writer (registers and vector written
   with equal values), or a separate entry that leaves them (6 bytes less
   a recut).
4. F and L as longs (8 bytes a cut writer), or words where SPEC.md
   bounds R below 65536.
5. FRAME_MAX by build (map cores about 796) or one value.
6. A fixture that syncs and cuts, for ymxr_syncxreset.
7. 2c in two passes, 2c-2 after 2b-2.
