# Stage 2d: copy from frame in the buffered core

Scope: cores with YMXR_BUFFERED=1, YMXR_MAP=1, YMXR_DEFER=0, and tunes
with copy from frame (effects bit 7), with or without a sync (TF_SYNC
bit 7), without the deferred start (bit 4, stage 4). Figures are
measured on the plain map core of 2628548 (YMXR_PCREL=1), 300 frames,
ticks fired between play calls as `-ticked` fires them
(s2cd-design/tools/cost.py, hits.py), unless marked as an estimate.
Line numbers are of 2628548.

## 1. Frame-time paths

| Path | Read | Written | Level 7 | Buffered form |
|---|---|---|---|---|
| ymxr_cregs, ymxr_cread (play.S 291, 312) | each timer's control register; FX_SHAPE, FX_FIRST to FX_FIRST3 | ymxr_cmask, ymxr_xnew | - | FX_SELECT; shape 10 as two columns |
| ymxr_csteps: KTONE, KWRITE, KRESERVED, R7, R13 (play.S 363-397) | the row | ymxr_fv; the chip where the cmask bit is 0; CPUT where it is 1 | - | ymxr_afv at the advance; ymxr_pfv at play; the chip in the block |
| CPUT (columns.S) | ymxr_cptr | a CX handler's immediate | - | in ymxr_pfv, where the owner's CX handler is aimed |
| ymxr_cxon (copy.S 465) | xnew, xon, control register, record, TF_SYNC, frame values, the vector (for xback) | CX immediates, cptr, cown, xon, xback, the vector | one `move.l` | FX_SELECT, ymxr_afv, ymxr_brun; emitted moves |
| ymxr_csome (copy.S 72) | xon | WS_CDIRTY, xon; the vector out of xback | - | emitted `move.l #handler,vector.w` |
| ymxr_copywide, ymxr_copystart (130, 140) | - | counted handler at the frame values: SEL, places, cells, LASTP, loop word; the vector; FX_SHAPE 4 to 6 | 170-235; `lea` 236 | ymxr_pw0 |
| ymxr_copylook (263) | - | ymxr_lstart's start through ymxr_wcopy | 2b's | 2b's ymxr_pl0 at the frame values |
| ymxr_skregs, SVOICE (sync.S 299) | the row | ymxr_sfv, ymxr_srow, ymxr_snew, d4 | - | unchanged |
| ymxr_sfirst (938) | the vector; ymxr_sfv | slots; TWS_FIRST, TWS_ROWL, fv of 2v and 2v+1, TWS_W4, TWS_W5 | 1027-1066 | shape 10; ymxr_pfirst with copy slots |
| SSYNC 1,ymxr_tbusy | control register (SBUSY), FX_TARGET | the frame's sync | 141-148 | 2a: FX_SELECT, ymxr_psync |
| SFV | ymxr_sfv | fv of R0 to R5 | - | ymxr_afv; ymxr_pfv |
| STONE, copy 1 | ymxr_srow, cmask | the chip, R0 to R5, where the bit is 0 | - | the block |
| ymxr_syncwide `.copy`, ymxr_scopy (sync.S 550, 598) | FX_FIRST, FX_FIRST2 values (before the row) | TWS_FIRST, TWS_ROWL, TWS_F1 to TWS_C2; TWC_SEL1, TWC_PTR1, TWC_SEL2, TWS_P2, cells, TWC_LASTP, TWC_LAST, TWS_ENTRY, TWS_END, TWS_W4, TWS_W5, vector; FX_SHAPE 5 | 514-535, 602-622; `lea` 623 | ymxr_pwsc; FX_SHAPE 10 |
| ymxr_ssel `.copy` (731, 796) | vector, control register, TWS_ENTRY; ymxr_sfv after the row | FX_SELECT; select, the sync at a start | 819-834 | the model; ymxr_pss, copy entry |
| ymxr_syncreset, copy | vector | places at row 0, TWS_P2 | 637-662 | 2a's buffered syncreset |

## 2. The model

- Whether a timer counts: FX_SELECT, in cread, cxon, SBUSY and ssel.
- The running handler: ymxr_brun, for cxon's xback; FX_SHAPE 10 for the
  handler of a target of a sync (ymxr_sfirst, ymxr_ssel).
- Copy from frame on a target of a sync: FX_SHAPE 10 with FX_FIRST
  among the frame values, ymxr_cbit's test, in place of the read of
  TWS_ENTRY. ymxr_scopy writes shape 10 where the plain core writes 5,
  since ymxr_sfirst and ymxr_ssel find the handler by shape 10. cread
  then reads shape 10 as two columns. Without this the block writes the
  voice's fine and coarse registers on each row that sets them, which the
  plain frame leaves to the tick (square-sync: R0 every 4 rows).
- The frame values: ymxr_afv, 14 bytes, the advance's copy of
  ymxr_fv, written where the plain frame writes ymxr_fv (csteps, R7,
  R13, SFV, the stretch) and read where it reads a frame value (cxon's
  immediates, scopy's TWS_W4 and TWS_W5). Init writes ymxr_fv0 to both.
- ymxr_cmask, xnew, xon, cown, cptr, xback, WS_CDIRTY, ymxr_sfv and the
  sync lengths stay at the advance: only the frame reads them.

## 3. The writes at play and their order

| Plain frame | Buffered, at play, in this order |
|---|---|
| effects' rows: csome's vector, copystart, scopy, the sync at a start | the effects' code, the same writes by writers |
| the stretch of ymxr_sfirst | ymxr_pfirst |
| the frame's sync | ymxr_psync |
| frame values in register order, each before the register's chip write or CPUT | ymxr_pfv: the frame values, then the CX immediates |
| cxon: the immediates, then the vector | emitted moves, the vector last |
| claims | ymxr_bclaim calls |
| | the block |

At play the block follows every frame value; in the plain frame a
register's chip write follows its value. For the chip the order is the
same: the frame writes a register of cmask through CPUT alone, and a
tick of copy from frame writes registers of cmask alone, so each chip
register has the plain sequence of values. A tick inside the play call
reads a new frame value up to the play call's length earlier than at the
plain frame, as with every write of the frame; in the rig the ticks fall
between play calls.

## 4. Writers

| Writer | Values | Bytes | At play |
|---|---|---|---|
| ymxr_pfv | count less 1, then each frame value's offset (r x FV_STRIDE) and value, a byte each; count less 1 or -1, then each CX immediate's offset from ymxr_cx0 and value | 6 + 2 a frame value + 2 a CX write | 36 cycles a pair (estimate) |
| cxon's aim | `move.l #$RR00VV00,d16(a4)` a column; `move.l #entry,vector.w` | 8 a column + 8 | the moves, as plain |
| csome's restore | `move.l #handler,vector.w` | 8 | the move |
| copy start | ymxr_pw0's values, places and cells at the frame values, LOOPW, LASTP | 30 one column to 50 three, PCREL=0 | as 2a |
| ymxr_pwsc, copy start on a target of a sync | syncwide's: handler, registers 2v and 2v+1, first word; scopy's: registers, places and cells at the frame values, TWC_LASTP, entry byte, end word, W4 and W5 out of ymxr_afv; vector | about 48, PCREL=0 (estimate) | one window from the first write to the vector |
| ymxr_pss, copy entry | 2a's values, the fine and coarse out of ymxr_sfv after the row in place of the reads at the places | 2a's + 2 | as 2a: SWAIT, ymxr_ssync |
| ymxr_pfirst, copy slots | a slot: the first word's address, the word, the ROWL immediate, the fine's offset in ymxr_fv, fine and coarse | 12 a slot, 8 without copy | in its window: fv of 2v and 2v+1, TWS_W4, TWS_W5 |

cxon writes the CX immediates while the vector points at another
handler, and the vector with one `move.l`, so the aim runs outside a
window, as in the plain frame. A CX write goes out where the owner's
xon bit is set: a CPUT to a handler not aimed is a dead write, since
cxon writes every immediate again at its next aim. ymxr_pfirst writes
the frame values, TWS_W4 and TWS_W5 for every handler of a target of a
sync in a tune that copies, as the plain stretch does.

## 5. Square-sync

ym/square-sync: 768 rows, effect 0 (Timer A) alone, target 25
(setSyncA) with copy from frame from row 0; rows 192 and 384 reset the
control column (C6, C4), row 576 sets the data (5E); R0 changes every 4
rows, R1 every 8 to 12, voice A's sync length (column 30) between 1 and
2.
535 ticks in 300 frames. Plain 2923 cycles a frame on average, 9170 at
row 0 (14 registers and the start). Hits: ymxr_sfirst, skregs, cregs,
csteps and cxon 300 each (cxon tests; target 25 is outside its targets),
scopy 1, ssel `.copy` 2, ssync 2, cread 2. Its source repeats: every
tick returns with the timer counting.

| Write | Plain | Buffered |
|---|---|---|
| each tick: 2 to R0, 0 to R1, n - 1 pads, 15 to R1, TWS_W4 to R0, TWS_W5 to R1, at the gaps of SYNC_STEP1 to SYNC_STEP3 | handler ymxr_syn0 in copy from frame | the same handler, byte for byte (handlers.S and ticks.S are shared); the gaps are its instructions |
| a tick's sync length: TWS_FIRST, and TWS_ROWL, which the tick copies there after its sync | the stretch, level 7, each frame | ymxr_pfirst, one window, the plain values |
| the values of writes 4 and 5: TWS_W4, TWS_W5, fv of R0 and R1 | the stretch, out of ymxr_sfv | ymxr_pfirst's copy slot, the same window |
| the sync at a start, rows 0 and 192: the select, SSTART_CYCLES later write 1, then ymxr_ssync | ymxr_ssel `.start`, level 7 | ymxr_pss's copy entry: SWAIT and ymxr_ssync at level 7, ymxr_sfv after the row |
| the start at row 0: registers, first word, places at the frame values, entry, end, TWS_W4, TWS_W5, vector | two windows (syncwide, scopy) | ymxr_pwsc, one window |
| the frame's sync of voice A: absent, voice A busy | SBUSY on the control register | SBUSY on FX_SELECT (2a), equal here |
| the frame's chip writes of R0 and R1: absent | STONE, cmask bits 0 and 1 | cread reads shape 10 as two columns |
| the frame's other registers | STONE, ymxr_cnoise | the block, after the code |

So each tick runs the plain instructions on operands of one frame: a
frame changes them in one level-7 window at play, in the plain frame's
order. The rig compares the psg writes of each tick and the sync gaps
(`-ticked`, sync_gaps). On an ST the stretch comes at its place in the
play call, after the effects' writers, within decision 1's G.

## 6. Test tunes

| Tune | Paths (300 frames) | Build |
|---|---|---|
| copy-from-frame (kit) | copystart 150, cread 225, cxon 300 | as is |
| on a register of each kind | copystart 120, cxon `.col` 210, CX ticks 5742 cycles a frame | as is |
| on targets of two and three | copystart 152, cxon `.col` 302, CX ticks 7188 | as is |
| beside a mapped source | copylook 19, cxon aims 38; ymxr_remap, ymxr_rmove | after 2b-2 |
| through transformations | copylook 95, runrow 38 | no-defer twin |
| replaced and replacing (a cut) | recut `.fone` 25, `.within` 12, xput 12 | no-defer twin, after 2c |
| sync-heads, sync-targets (kit) | scopy 38 and 75, ssel `.copy` 38 and 75 | as is |
| square-sync | section 5 | as is |
| sync-copies (kit): 15 halts | scopy 45, ssel `.copy` 30, syncreset 15 | no-defer twin; stage 3 |
| sync (kit): 19 halts | copystart 19, ssync 225 | no-defer twin; stage 3 |
| sync-start-copies (kit): 13 halts | copylook 13, scopy 38, ssel `.copy` 77 | no-defer twin; stage 3 |

After a halt FX_SELECT keeps the select: SBUSY leaves out a voice the
plain frame syncs, cread keeps registers the plain frame writes, and
cxon can aim. These three run after stage 3, as cuts.ymxr in 2c.

## 7. Rig changes

- BUFFERED_LATER leaves out bit 7 on builds with MAP.
- buffered_names under -map adds copy-from-frame, sync-heads,
  sync-targets, the 5 copy_cases fixtures, ym/square-sync, and the
  no-defer twins of the two deferred fixtures and of sync, sync-copies
  and sync-start-copies.
- tune_file returns the source index at 16 for versions 14 and 15;
  SPEC.md 3.3 places it at 24. sync, sync-copies and sync-start-copies
  are version 15, and edited() fails on sync-start-copies ("the text does
  not contain a row"). The table becomes 20 for 10, 24 for 11 to 15.

## 8. Frame size

A row of an effect adds csome's restore, 8 bytes. A frame adds ymxr_pfv
(at most 6 + 28 + 24 = 58 bytes), cxon's aim (one effect a frame, at
most 32) and 4 bytes a slot of ymxr_pfirst (40 become 56). The copy
start on a target of a sync fits the start's 62 (estimate). FRAME_MAX
grows by about 4*8 + 58 + 32 + 16 = 138 bytes (estimate): 686 from 548,
about 960 with 2c's 820. Frame values as instructions would add 156
in place of 58 (question 1).

## 9. Cost

Measured, plain, cycles a frame (average/most) and a call:

| Tune | Frame | Routines, calls x cycles |
|---|---|---|
| copy-from-frame | 3272/4762 | copystart 150 x 701, cread 225 x 614, csteps 530 a frame |
| on a register of each kind | 2968/9182 | copystart 120 x 509, cxon 300 x 499 |
| on targets of two and three | 3314/9660 | copystart 152 x 476, cxon 300 x 650 |
| square-sync | 2923/9170 | sfirst 300 x 962, copysync steps 744 a frame, scopy 1 x 718 |
| sync-targets | 6435/8688 | sfirst 300 x 1966, ssel 113 x 987, scopy 75 x 718 |
| sync-start-copies-nodefer | 6612/10726 | sfirst 300 x 2041, cread 178 x 809, ssel 142 x 836 |

Estimates with stage 1's fit (370 + 20 a register + 8 a byte):
copy-from-frame about 770 against 370 + 25% x 3272 = 1188; on a register
of each kind about 740 against 1112; square-sync about 480 against 1101,
and at row 0 about 2000 against 370 + 40% x 9170 = 4038; sync-targets
about 700 against 1979.

Code, estimate: ymxr_pfv 40 bytes, pfirst's copy part 24, ymxr_pwsc
60, the pss copy entry 12, the emits in cxon, csome and csteps 150.

## 10. Dependencies and passes

- 2b-1: FX_SELECT, ymxr_brun, shape 10. 2b-2: beside a mapped source.
  2c: replaced and replacing. Stage 3: the three sync tunes that halt.
- 2d-1, copy from frame without a sync: ymxr_afv, ymxr_pfv, cread on
  FX_SELECT, csome and cxon by emits, copy start by ymxr_pw0, copylook;
  6 tunes.
- 2d-2, copysync: shape 10 at scopy and in cread, ymxr_pfirst's copy
  slots, ymxr_pwsc, ymxr_pss's copy entry, ssel on the model;
  sync-heads, sync-targets, square-sync.

## 11. Risks

- Shape 10 where the plain core has 5: cread, recut `.within`, xreset
  `.kinds` and ymxr_kindof read it (2b covers the last).
- FRAME_MAX near 960 on map cores with 2c: a ring of 5 slots grows by
  about 2060 bytes.
- `d16(a4)` in cxon's aim needs ymxr_cx0 within 32K of the core's first
  byte (23K on the plain map core); past it, absolute moves of 10 bytes.
- A tick inside the play call on an ST sees the stretch and the frame
  values at a different time than at the plain frame (within G).

## 12. Questions for the user

1. Frame values at play as ymxr_pfv's list (2 bytes a write, about the
   same cycles) or as `move.b #v,d16(a4)` (6 bytes, 16 cycles at play).
2. The frame values of every register a row sets (recommended, as
   plain), or those of cmask alone, with a copy start writing its
   registers' values.
3. One window for syncwide's and scopy's writes.
4. Slot size: FRAME_MAX by build (map cores about 960), or a size init
   computes from the effects byte and TF_SYNC.
5. The three sync tunes that halt after stage 3.
6. The tune_file fix in 2d, or before it.
7. 2d in two passes, 2d-1 and 2d-2.
