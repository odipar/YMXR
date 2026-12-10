# Stage 2d: copy from frame in the buffered core, second version

Scope: buffered map cores without the deferred start, tunes with effects
bit 7. Base: 2a52f67 (pass 3f). Figures: the plain map core, ticks fired
between play calls as `-ticked` fires them, 600 frames (square-sync
1,538), PCREL unless marked; `-split` on 3f.

## 1. Reads at frame time

| Read | Routines | Buffered answer | Against the plain player |
|---|---|---|---|
| whether a timer counts | ymxr_cread, ymxr_cxon, SBUSY, ymxr_ssel | FX_SELECT with the claims' masks, as SBUSY in 2a | 0 differ in square-sync (20 reads), the kit and the fixtures |
| the vector | cxon's xback, ymxr_sfirst, ssel `.copy` | FX_SHAPE through ymxr_bshapes, or ymxr_brun; SHAPE_SYNCED for a target of a sync | 0 differ (square-sync: 1,545 reads) |
| a place | ymxr_copystart, ymxr_copy_twoat, ymxr_scopy, ymxr_waimed, ssel | the value the advance emitted | each read is of a byte the same play call wrote (6 tunes) |

- Counts: following clears FX_SELECT in the head pass of frame FX_FHALT.
  A copy source is one row and repeats, so it never halts. Following
  answers count reads otherwise only in the no-defer twins of sync,
  sync-copies and sync-start-copies: 185, 30 and 100 reads. With
  following's answer forced at them, the plain core writes the chip and
  the MFP as before in all 600 frames; their builds print decision 17's
  warning.
- Places: pass 3a's checker, which counts ticks, reports up to 296 of
  these reads as differing; the advance computes each one.
- Vector: ymxr_scopy writes FX_SHAPE 10 where plain writes 5, so sfirst
  and ssel find the handler by shape, and cread reads shape 10 as two
  columns.

The play call reads no value for copy from frame: the advance emits
fine and coarse out of ymxr_sfv after the row as values of ymxr_pss's
copy entry, in place of 2a's read of the row at the handler's places.

## 2. What the advance emits

ymxr_afv, 14 bytes, is the advance's copy of the values of ymxr_fv, which
init writes from ymxr_fv0. cmask moves to the high word of d3 (`btst
#rn+16,d3`), as a3 and d3 are the block and its count.

| Plain write at frame time | Emitted | Bytes | At play |
|---|---|---|---|
| a frame value (csteps, R7, R13, SFV) | `move.b #v,d16(a4)` | 6 | 16 cycles |
| CPUT, where the owner's xon bit is set | `move.b #v,d16(a4)` | 6 | 16 |
| cxon's aim | `move.l #$RR00VV00,d16(a4)` a column, then `move.l #entry,vector.w` | 8 each | 24 each |
| csome's restore | `move.l #xback,vector.w` | 8 | 24 |
| ymxr_copystart | ECALL ymxr_pw0: 2a's counted values at the frame values, LOOPW, LASTP | 30 to 50 | as 2a |
| ymxr_copylook | 2b's ymxr_pl0 at the frame values | 2b's | as 2b |
| ymxr_scopy | ymxr_pwsc: pws's values, entry, end, TWS_COPYW, W4 and W5 out of afv, TWS_P2 | about 48 | one window |
| ssel `.copy` | ymxr_pss's copy entry | 2a's + 2 | as 2a |
| sfirst's copy slots | pfirst's slot + the fine value's offset, fine, coarse | +4 a slot | about 76 cycles more |

The code follows the plain frame's order, and the block comes after it.
A register of cmask reaches the chip through CPUT alone, so each chip
register has the plain sequence of values. The buffered forms go before
ymxr_ref with buffer.S: code in copy.S, after ymxr_ref, moves the padding
of the lookup instances (buffered_builds' tail check).

The frame values emitted: A, every value a row sets, so ymxr_fv equals
the plain core's after each play call; or B, those of registers among
the columns of any copy record, counting or not, with a copy start
writing its registers' values. Outside pfirst's slots, A emits 0.02 to
2.50 values a frame, at most 10; B 0 to 1.74, at most 8. A costs at most
37 cycles a frame more on average (estimate); A is recommended.

## 3. Passes and spot checks

- 2d-0, the rig: BUFFERED_LATER lets bit 7 through with `-map`;
  buffered_names adds the tunes below; after each play call the rig
  compares ymxr_fv and each aimed CX handler with the plain core.
- 2d-1, copy without a sync: afv, the emits, cread on FX_SELECT,
  copystart, copylook. Spot checks: copy-from-frame and two fixtures,
  `-map -advance` and `-ticked` at 60 frames, PCREL and -abs; `-split`.
- 2d-2, copysync. First goal: square-sync `-map -ticked` over 1,538
  frames against the plain core, PCREL and -abs, with equal sync gaps.
  Then sync-heads and sync-targets; `-split` on square-sync.
- 2d-3: the three twins, the copylook fixtures, the private set by its
  holder; the full rig, cores473 byte for byte and the tail check.
  Replaced-and-replacing follows 2c.

## 4. Cost against decision 2

F is 398 cycles. On 3f, sync-even costs +15.8% on average and +18.1% at
most, sync-starts +11.0% and +25.8%. Stage 1's fit (F + 20 a register + 8
a byte) is within 13% of both on average, but 562 at most against 1,111
and 2,165 measured. Square-sync's estimate at most is sync-starts'
measured excess (-abs, 2,200) plus the copy parts of its frame 0: 12
more registers (240), pwsc (128), 10 frame values under A (480), a copy
slot (76) and pss's entry (16). The other estimates use the fit, under A.

| Tune | Core | Plain, average/most | Bound over the plain call | Estimate over |
|---|---|---|---|---|
| square-sync | -abs | 2,926/9,090 | 1,130/4,034 | 560/3,140 (B: 2,660) |
| copy-from-frame | PCREL | 3,272/4,762 | 1,216/2,303 | 700/1,130 |
| on a register of each kind | PCREL | 2,968/9,182 | 1,140/4,071 | 690/2,090 |
| on targets of two and three | PCREL | 3,314/9,660 | 1,227/4,262 | 740/2,000 |
| beside a mapped source | PCREL | 2,006/4,858 | 900/2,341 | 520/1,230 |
| sync-heads | PCREL | 5,297/8,688 | 1,722/3,873 | 860 on average |
| sync-targets | PCREL | 6,435/8,688 | 2,007/3,873 | 1,000 on average |

The private set: 2 songs, each with a sync and copy. Each bound is above
square-sync's, on average and at most; their holder measures them in
2d-3. One song has 1 halt, and following answers 0 reads otherwise at
the nominal length; one plays at a rate of decision 16.

FRAME_MAX is 596 (PCREL) and 620 (-abs). The worst frame adds 4 restores
(32), 14 values (84), 12 CX writes (72), an aim (32) and 4 bytes in each
of 4 slots (16): 832 and 856, 236 bytes more a slot. A list writer, 2
bytes and about 36 cycles a write, makes the growth 138.

## 5. Changes since stage2d-design.md

- Decision 17 replaces 14: after a followed halt FX_SELECT is 0 from
  frame FX_FHALT, where the first design found the select kept, so the
  sync twins run in 2d-3. Decision 15 removes tracking, and the conflict
  between csome's `bsr` over `_some` and tracking's call there.
- Pass 3f renamed the rig's `-length` global: tune_file reads version
  15's source index at 24, and edited() works on the sync twins.
- A map core of 3f is 2,962 bytes smaller: the CX handlers end 25,116
  bytes from the core's first byte, within the 32,767 of `d16(a4)`. A
  defer core moves them about 3,400 further, before stage 4's code.

## 6. Questions

1. Frame values as instructions or by a list writer; 2. A or B; 3. one
FRAME_MAX for map cores, or a slot size from the effects byte and TF_SYNC.
