; start.S - a start of a source: the offsets of the branches that init aims in
; each effect, the reset of a place, the start of a source of several columns
; or of a counted one, and a row number modulo R.

; The offsets of the branches with which a start chooses its path. One is the
; branch out of the path for the general handler. The others are for the two
; shapes with a separate handler. One macro makes the code of every effect,
; and no field that differs between timers is among these three, so the
; distances of one effect are right for all four. Only the starts of the two
; shapes can differ, because a link leaves them out of an effect that does not
; start such a source (doc/LINKER.md).
;
; Each distance here is measured within one block of effect 0. If a branch or
; its target is after the head, the distance is from the end of the head, and
; from the first byte of its block. Init adds the bytes from the end of the
; head to that block of the effect. They are in the record of the effect in
; ymxr_resets, at the offsets RES_ below. That record has the place of the
; branch that resets a place, and then the distances from the end of the head
; to the start of a source of one row, to the code for the cut, to that for
; the remap, to that for a deferred start, and to the rest.
RES_ONE         equ     2
RES_CUT         equ     4
RES_MAP         equ     4+(2*YMXR_MAP)
RES_DEFER       equ     4+(4*YMXR_MAP)
RES_TAIL        equ     4+(4*YMXR_MAP)+(2*YMXR_DEFER)
RES_SIZE        equ     6+(4*YMXR_MAP)+(2*YMXR_DEFER)
PICK_AT         equ     ymxr_tick0_pick-ymxr_tick0_over+2
PICK_SQ         equ     ymxr_e_effect0_1-ymxr_tick0_pick-2
PICK_ONE        equ     ymxr_e_effect0_1-ymxr_tick0_pick-2      ; and the square's
PICK_BOTH       equ     ymxr_tick0_shaped-ymxr_tick0_pick-2

; The two branches that go elsewhere in a tune with a source of several
; columns: the one that separates the two shapes, and the one that resets the
; place of such a source. The first has a word as its displacement, and the
; second a byte. Every init writes the values that this tune needs.
;
; The first has the same offset from the head in every effect. The second does
; not, because the code before it differs for a shared control register and
; for the shift of the select. Its place is therefore in the table, for each
; effect.
WIDE_AT         equ     ymxr_tick0_wide-ymxr_tick0_over+2
; The displacement of the call of ymxr_widestart, in the start of a source of
; several columns. In a tune that copies from frame, init aims it at
; ymxr_copywide (copy.S).
WIDEN_CALL      equ     ymxr_tick0_wstart-ymxr_tick0_over+2
                .if     (ymxr_tick3_wstart-ymxr_tick3_over+2)<>WIDEN_CALL
                .error  "effect 3 lays its start of several columns out apart from effect 0"
                .endif
; The first read of the code for a row that sets a column of the effect. In a
; tune that copies from frame, init replaces it by a bsr.w (copy.S,
; ymxr_csome).
SOME_AT         equ     ymxr_tick0_some-ymxr_tick0_over
; The part of the head that a shorter one replaces, up to the write of a count,
; and the displacement of the branch to _done after that write.
HEAD_SIZE       equ     ymxr_tick0_alone-ymxr_tick0_over
LEFT_AT         equ     ymxr_tick0_left-ymxr_tick0_over+2
HEAD_MORE       equ     YMXR_MAP*4              ; its read of the mapping
                .if     ((ymxr_tick3_alone-ymxr_tick3_over)<>HEAD_SIZE)|((ymxr_tick3_left-ymxr_tick3_over+2)<>LEFT_AT)
                .error  "the head of effect 3 has another size than that of effect 0"
                .endif
                .if     HEADS
                .if     ((ymxr_head1-ymxr_head2)<>(HEAD_SIZE+8))|((ymxr_head0-ymxr_head1)<>(HEAD_SIZE+4))
                .error  "a shorter head has another size than the part it replaces"
                .endif
                .endif
                .if     (ymxr_tick3_some-ymxr_tick3_over)<>SOME_AT
                .error  "effect 3 lays its head out apart from effect 0"
                .endif
                .if     YMXR_LOOPS
; The code that reads the row of a running square, and the displacement of a
; branch to _put in its last two bytes (init.S, loop_3).
ROW_AT          equ     ymxr_tick0_sqat-ymxr_tick0_over
ROW_PUT         equ     ymxr_tick0_put-ymxr_tick0_sqat-8
                .if     ((ymxr_tick3_sqat-ymxr_tick3_over)<>ROW_AT)|((ymxr_tick3_put-ymxr_tick3_sqat-8)<>ROW_PUT)
                .error  "effect 3 lays its start over a square out apart from effect 0"
                .endif
                .endif
WIDE_ONE        equ     ymxr_e_effect0_1-ymxr_tick0_wide-2      ; and the square's
WIDE_WIDEN      equ     ymxr_tick0_widen-ymxr_tick0_wide-2
RESET_DONE      equ     ymxr_tick0_rend-ymxr_tick0_reset-2
; The three branches that a tune with deferred starts aims at the code for
; such a start (4.8). Each has the same offset from the head in every effect.
; The displacements for both cases follow. A tune with mappings also aims the
; first and the second of them, and a branch at the start (1.10).
                .if     YMXR_DEFER|YMXR_MAP
RS_AT           equ     ymxr_tick0_rs-ymxr_tick0_over
UNSET_AT        equ     ymxr_tick0_unset-ymxr_tick0_over+2
UNSET_RATE      equ     ymxr_e_effect0_1-ymxr_tick0_unset-2+ymxr_tick0_rate-ymxr_p_effect0_5    ; RES_TAIL
                .if     (ymxr_tick3_rs-ymxr_tick3_over)<>RS_AT
                .error  "effect 3 lays the timer's reset out apart from effect 0"
                .endif
                .if     (ymxr_e_effect3_1-ymxr_tick3_unset-2+ymxr_tick3_rate-ymxr_p_effect3_5)<>UNSET_RATE
                .error  "effect 3 lays its rate out apart from effect 0"
                .endif
                .endif
                .if     YMXR_MAP
NOW_AT          equ     ymxr_tick0_nowb-ymxr_tick0_over+2
NOW_START       equ     ymxr_tick0_start-ymxr_tick0_nowb-2
NOW_MAP         equ     ymxr_e_effect0_1-ymxr_tick0_nowb-2+ymxr_tick0_mapped-ymxr_p_map0_1       ; RES_MAP
UNSET_MAP       equ     ymxr_e_effect0_1-ymxr_tick0_unset-2+ymxr_tick0_remapck-ymxr_p_map0_1    ; RES_MAP
RS_MAP          equ     ymxr_e_effect0_1-ymxr_tick0_rs-2+ymxr_tick0_rmk-ymxr_p_map0_1           ; RES_MAP
                .if     (ymxr_tick3_nowb-ymxr_tick3_over+2)<>NOW_AT
                .error  "effect 3 lays its start out apart from effect 0"
                .endif
                .if     (ymxr_e_effect3_1-ymxr_tick3_nowb-2+ymxr_tick3_mapped-ymxr_p_map3_1)<>NOW_MAP
                .error  "effect 3 lays its mapped start out apart from effect 0"
                .endif
                .if     (ymxr_e_effect3_1-ymxr_tick3_unset-2+ymxr_tick3_remapck-ymxr_p_map3_1)<>UNSET_MAP
                .error  "effect 3 lays its remap out apart from effect 0"
                .endif
                .if     (ymxr_e_effect3_1-ymxr_tick3_rs-2+ymxr_tick3_rmk-ymxr_p_map3_1)<>RS_MAP
                .error  "effect 3 lays its remap's reset out apart from effect 0"
                .endif
; In a tune of version 11, a start and a row without a source go to the code
; that reads the cut column first. If the tune also has mappings, the branch
; in the head goes to code that also includes the cut column (init.S).
NOW_X           equ     ymxr_e_effect0_1-ymxr_tick0_nowb-2+ymxr_tick0_xnow-ymxr_p_cut0_1         ; RES_CUT
UNSET_X         equ     ymxr_e_effect0_1-ymxr_tick0_unset-2+ymxr_tick0_xunset-ymxr_p_cut0_1     ; RES_CUT
HEAD_AT         equ     ymxr_tick0_head-ymxr_tick0_over
HEAD_SOME       equ     $6B00|((ymxr_tick0_some-ymxr_tick0_head-2)&$FF)     ; bmi.s _some
HEAD_X          equ     $6000|((ymxr_tick0_xhead-ymxr_tick0_head-2)&$FF)    ; bra.s _xhead
                .if     (ymxr_e_effect3_1-ymxr_tick3_nowb-2+ymxr_tick3_xnow-ymxr_p_cut3_1)<>NOW_X
                .error  "effect 3 lays its start of version 11 out apart from effect 0"
                .endif
                .if     (ymxr_e_effect3_1-ymxr_tick3_unset-2+ymxr_tick3_xunset-ymxr_p_cut3_1)<>UNSET_X
                .error  "effect 3 lays its recut out apart from effect 0"
                .endif
                .if     ((ymxr_tick3_head-ymxr_tick3_over)<>HEAD_AT)|((ymxr_tick3_xhead-ymxr_tick3_head)<>(ymxr_tick0_xhead-ymxr_tick0_head))|((ymxr_tick3_some-ymxr_tick3_head)<>(ymxr_tick0_some-ymxr_tick0_head))
                .error  "effect 3 lays its head out apart from effect 0"
                .endif
                .if     (((ymxr_tick0_some-ymxr_tick0_head-2+128)|(ymxr_tick0_xhead-ymxr_tick0_head-2+128))&$FFFFFF00)<>0
                .error  "the head's branch is past a byte's displacement"
                .endif
                .endif
                .if     YMXR_MAP&YMXR_DEFER
; After a remap for a row without a mapping, the code continues at the rate or
; at _retune. These are the two displacements. The branch is in the block of
; the remap, RES_MAP after the end of the head. The rate comes after the block
; of the deferred start, whose size init adds. _retune is in that block, which
; follows the one of the remap.
REMAP_AT        equ     ymxr_e_effect0_1-ymxr_tick0_over+ymxr_tick0_mexit-ymxr_p_map0_1+2
REMAP_RATE      equ     ymxr_e_map0_1-ymxr_tick0_mexit-2+ymxr_tick0_rate-ymxr_p_effect0_5
REMAP_RETUNE    equ     ymxr_e_map0_1-ymxr_tick0_mexit-2+ymxr_tick0_retune-ymxr_p_defer0_1
                .if     (ymxr_e_effect3_1-ymxr_tick3_over+ymxr_tick3_mexit-ymxr_p_map3_1+2)<>REMAP_AT
                .error  "effect 3 lays its remap's exit out apart from effect 0"
                .endif
                .if     (ymxr_e_map3_1-ymxr_tick3_mexit-2+ymxr_tick3_rate-ymxr_p_effect3_5)<>REMAP_RATE
                .error  "effect 3 lays the rate after its remap out apart from effect 0"
                .endif
                .if     (ymxr_e_map3_1-ymxr_tick3_mexit-2+ymxr_tick3_retune-ymxr_p_defer3_1)<>REMAP_RETUNE
                .error  "effect 3 lays _retune out apart from effect 0"
                .endif
                .endif
                .if     YMXR_DEFER
RS_DEFER        equ     ymxr_e_effect0_1-ymxr_tick0_rs-2+ymxr_tick0_rck-ymxr_p_defer0_1         ; RES_DEFER
UNSET_DEFER     equ     ymxr_e_effect0_1-ymxr_tick0_unset-2+ymxr_tick0_retune-ymxr_p_defer0_1   ; RES_DEFER
SET_AT          equ     ymxr_tick0_set-ymxr_tick0_over
SET_STOP        equ     ymxr_e_effect0_1-ymxr_tick0_set-2+ymxr_tick0_stop-ymxr_p_effect0_5      ; RES_TAIL
SET_DEFER       equ     ymxr_e_effect0_1-ymxr_tick0_set-2+ymxr_tick0_check-ymxr_p_defer0_1      ; RES_DEFER
                .if     (ymxr_e_effect3_1-ymxr_tick3_set-2+ymxr_tick3_check-ymxr_p_defer3_1)<>SET_DEFER
                .error  "effect 3 lays its pending paths out apart from effect 0"
                .endif
                .if     YMXR_MAP
; In a tune of version 11 with deferred starts, the branch for a start and a
; stop goes to the code that reads the cut column before the start is
; deferred.
SET_X           equ     ymxr_e_effect0_1-ymxr_tick0_set-2+ymxr_tick0_xcheck-ymxr_p_cut0_1       ; RES_CUT
                .if     (ymxr_e_effect3_1-ymxr_tick3_set-2+ymxr_tick3_xcheck-ymxr_p_cut3_1)<>SET_X
                .error  "effect 3 lays its deferred start of version 11 out apart from effect 0"
                .endif
                .endif
                .endif
RESET_WIDE      equ     ymxr_tick0_wrow-ymxr_tick0_reset-2
                .if     YMXR_MAP
RESET_X         equ     ymxr_tick0_xrow-ymxr_tick0_reset-2
; Init writes these three displacements as bytes, so they have to fit in one.
; The record of an effect is larger with the lookup.
                .if     (((RESET_DONE+128)|(RESET_WIDE+128)|(RESET_X+128))&$FFFFFF00)<>0
                .error  "a branch init writes is past a byte's displacement"
                .endif
                .if     (ymxr_tick3_xrow-ymxr_tick3_reset-2)<>RESET_X
                .error  "effect 3 lays its reset of a cut out apart from effect 0"
                .endif
                .endif

; RUNROW: ymxr_runrow, for the lookup (lookup_pages.S) and for the short loops
; (loops.S). It returns in d3 the current row of the running handler. a2 is the
; address of the vector, and a3 the record of the effect. A square has its row
; in bit 7 of its immediate, and a source of one row is at row 0. For any
; other it is the place less the place for row 0. Every handler that steps a
; place has it at TICK_PTR. With SQ_NUMBERS, each handler of a square or of a
; short loop has the number of its row. That read has as many cycles as the
; test of bit 7. a2 and d5 are clobbered.
                .macro  RUNROW
ymxr_runrow:    moveq   #0,d3
                movea.l (a2),a2                 ; the running handler
                move.b  FX_SHAPE(a3),d5
                beq.s   .steps
                bmi.s   .square
                cmp.b   #1,d5
                beq.s   .row
.steps:
                .if     YMXR_PCREL
                move.w  TICK_PTR(a2),d3
                lea     TICK_PTR(a2,d3.w),a2
                move.l  a2,d3
                .else
                move.l  TICK_PTR(a2),d3
                .endif
                sub.l   FX_FIRST(a3),d3
                rts
.square:
                .if     SQ_NUMBERS
                move.b  SQ_ROW(a2),d3
                beq.s   .row
                ext.w   d3
                .else
                tst.b   SQ_VAL(a2)
                bpl.s   .row
                moveq   #1,d3
                .endif
.row:           rts
                .endm

; WSLOT: one column in a start of a source of several columns. It writes the
; register for this slot, from the map of the target, the loop cell of the
; column, its place for row 0, and the current row of the place.
                .macro  WSLOT   sel,ptr,cell,first,at
                moveq   #0,d5
                move.b  \at+1(a2),d5            ; the column this slot writes
                mulu    d1,d5                   ; where it is from column 0
                move.b  \at(a2),\sel(a5)        ; the register it selects
                move.l  d0,d4                   ; the column's loop cell, or
                beq.s   .none\~                 ; none where the source plays
                add.l   d5,d4                   ; once
                .if     YMXR_PCREL
                sub.l   a5,d4                   ; the displacement from the
                sub.l   #\ptr,d4                ; instruction that reads the
                .endif                          ; column
.none\~:
                .if     YMXR_PCREL
                move.w  d4,\cell(a5)
                .else
                move.l  d4,\cell(a5)
                .endif
                add.l   a4,d5                   ; the place at row 0, kept for
                move.l  d5,\first(a3)           ; the place's reset
                add.l   d3,d5                   ; and the row it is at
                .if     YMXR_PCREL
                sub.l   a5,d5
                sub.l   #\ptr,d5
                move.w  d5,\ptr(a5)
                .else
                move.l  d5,\ptr(a5)
                .endif
                .endm

; WPLACE: writes a place into the instruction that reads a column, for the
; reset of a place in a handler of several columns (SPEC.md 1.9). That is the
; address of the row, or with YMXR_PCREL its displacement from the
; instruction. The start has stored the place of each column for row 0 in the
; record of the effect. a3 is that record, a5 the handler, and d0 a scratch
; register.
;
; The caller writes all places at level 7. Otherwise a tick between two of
; them would read one column at the new row and another at the old one.
                .macro  WPLACE  first,ptr
                .if     YMXR_PCREL
                move.l  \first(a3),d0
                sub.l   a5,d0
                sub.l   #\ptr,d0
                move.w  d0,\ptr(a5)
                .else
                move.l  \first(a3),\ptr(a5)
                .endif
                .endm

; WLAST: returns the place of the last row in d0, for a counted handler at row
; 0. That is row R - 1, counted from the first place, which is at TICK_PTR in
; every kind. Only the low word is used. a3 is the record of the effect, and
; a5 the handler.
                .macro  WLAST
                move.w  TICK_PTR+PLACE_LO(a5),d0
                add.w   FX_ROWS+2(a3),d0
                subq.w  #1,d0
                .endm

                PIECE   several_1
                .if     YMXR_BUFFERED
                .if     YMXR_MAP=0
; ymxr_widereset, in the buffered player without the lookup: the reset of the
; place in a handler of several columns. It appends the same writes as below
; to the code of the frame (emits.S). It finds the running handler by the
; shape that the last start stored (buffer.S, ymxr_bshapes). With the lookup,
; the reset is in buffer.S. d3 is the effect. d0 to d5, a3 and a5 are
; clobbered.
ymxr_widereset:
                move.w  d3,d4
                mulu    #FX_SIZE,d4
                lea     WS_FX(a0),a3
                adda.w  d4,a3                   ; the effect's record
                move.b  FX_SHAPE(a3),d5
                cmp.b   #1,d5                   ; a source of one row is at
                beq.w   .moves                  ; row 0 and moves no place
                ext.w   d5
                add.w   d5,d5
                lea     ymxr_bshapes(pc),a5
                adda.w  2(a5,d5.w),a5
                add.w   d3,d3
                adda.w  (a5,d3.w),a5            ; the running handler
                .if     YMXR_DEFER
                adda.w  FX_BBANK(a3),a5         ; in the bank of the model
                .endif
                ELOCK
                EHANDLER a5
                cmp.b   #2,FX_SHAPE(a3)
                beq.w   .two
                cmp.b   #3,FX_SHAPE(a3)
                beq.w   .three
                cmp.b   #4,FX_SHAPE(a3)
                beq.w   .counted
                cmp.b   #6,FX_SHAPE(a3)
                beq.w   .countedthree
                EWPLACE FX_FIRST2,TWC_PTR2      ; a counted source of two
                EWPLACE FX_FIRST,TWC_PTR1       ; columns: both places, and
                EWLAST  TWC_LASTP               ; the last row's, R - 1
                bra.w   .reset
.countedthree:  EWPLACE FX_FIRST3,TWCT_PTR3
                EWPLACE FX_FIRST2,TWCT_PTR2
                EWPLACE FX_FIRST,TWCT_PTR1
                EWLAST  TWCT_LASTP
                bra.w   .reset
.counted:       EWPLACE FX_FIRST,TICKC_PTR      ; the counted handler: the
                EWLAST  TICKC_LASTP             ; place and the last row's
                bra.w   .reset
.three:         EWPLACE FX_FIRST3,TW3_PTR3
                EWPLACE FX_FIRST2,TW3_PTR2
                EWPLACE FX_FIRST,TW3_PTR1
                bra.w   .reset
.two:           EWPLACE FX_FIRST2,TW2_PTR2
                EWPLACE FX_FIRST,TW2_PTR1
.reset:         EUNLOCK
.moves:         rts
                .endif

; ymxr_widestart, in the buffered player: the start of a source of several
; columns. It appends a call of the routine that writes these handlers
; (buffer.S, ymxr_pw), followed by the values that the routine below would
; write. That code reads the current row of the place when the frame is
; played. The registers are those of the routine below, and a2 is also kept.
ymxr_wfx:       dc.w    0,FX_SIZE,FX_SIZE*2,FX_SIZE*3   ; each record past
ymxr_widestart:                                         ; WS_FX
                addq.l  #1,d0                   ; -1: a source of one row, at
                beq.w   .one                    ; any columns
                movem.l d6/a2,-(sp)             ; the effect, and the slot
                move.w  d4,d6
                add.w   d4,d4
                lea     WS_FX(a0),a3
                adda.w  ymxr_wfx(pc,d4.w),a3    ; the effect's record
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)           ; an arming writes the mirror
                beq.s   .rec                    ; (deferred.S, ymxr_arm)
                lea     ARMOFF(a3),a3
.rec:
                .endif
                lea     WS_WIDE(a0),a2
                move.l  -8(a2,d1.w),d5          ; the source's loop cell
                addq.l  #1,d0
                beq.s   .two                    ; two columns
                addq.l  #1,d0
                bne.w   .counted                ; three columns, or the tag of
                moveq   #3,d4                   ; a source whose column fills
                move.w  -4(a2,d1.w),d1          ; its byte; the stride from one
                lea     ymxr_at_three(pc),a5    ; column to the next
                bra.s   .handler
.two:           moveq   #2,d4
                move.w  -4(a2,d1.w),d1
                lea     ymxr_at_two(pc),a5
ymxr_wstart_handler equ *
.handler:       move.w  d6,d0                   ; this effect's handler, out
                add.w   d0,d0                   ; of the kind's table
                adda.w  (a5,d0.w),a5
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)           ; an arming's, in the bank
                beq.s   .bank                   ; FX_ABANK
                adda.w  FX_ABANK-ARMOFF(a3),a5
.bank:
                .endif
                move.l  d5,d0                   ; the loop cell
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                bsr.w   ymxr_eat                ; the row, d3 at play
                move.l  a5,(a6)+                ; the handler
                .if     YMXR_MAP
                sf      FX_BLOOK(a3)            ; the model: the identity's
                .endif                          ; handler
                cmp.w   #1,d4                   ; a source whose column fills
                bne.s   .several                ; its byte, whose first
                .if     YMXR_MAP                ; register is the target
                move.b  FX_TARGET(a3),FX_BSEL(a3)
                .endif
                bra.w   .countedaim
.several:       moveq   #0,d5
                move.b  FX_TARGET(a3),d5
                sub.w   #14,d5                  ; the targets of several
                lsl.w   #3,d5                   ; registers begin at 14
                lea     ymxr_wide(pc),a2
                adda.w  d5,a2
                .if     YMXR_MAP
                move.b  (a2),FX_BSEL(a3)        ; the first register of the
                .endif                          ; target's row (SPEC.md 2.1)
                cmp.w   #4,d4                   ; a counted source of two
                beq.w   .envaim                 ; columns
                cmp.w   #5,d4
                beq.w   .cwideaim
                cmp.w   #3,d4
                beq.w   .slots
                move.l  #(TW2_CELLS<<16)|((-2*BW_BLOCK)&$FFFF),(a6)+
                EWDATA  TW2_PTR2,FX_FIRST2,2
                EWDATA  TW2_PTR1,FX_FIRST,0
                EWLOOP  TW2_ONCEW,FX_FIRST(a3)
                clr.w   (a6)+                   ; the last row's place's offset,
                                                ; 0 in this handler
                move.b  #2,FX_SHAPE(a3)
                bra.w   .aimed
.slots:         move.l  #(TW3_CELLS<<16)|((-3*BW_BLOCK)&$FFFF),(a6)+
                EWDATA  TW3_PTR3,FX_FIRST3,4
                EWDATA  TW3_PTR2,FX_FIRST2,2
                EWDATA  TW3_PTR1,FX_FIRST,0
                EWLOOP  TW3_ONCEW,FX_FIRST(a3)
                clr.w   (a6)+
                move.b  #3,FX_SHAPE(a3)
; The vector.
ymxr_waimed     equ     *
.aimed:         lea     ymxr_timers(pc),a2
                lsl.w   #3,d6                   ; the effect's, eight bytes a
                move.w  (a2,d6.w),(a6)+         ; timer
                movem.l (sp)+,d6/a2
                moveq   #1,d0                   ; a source of several columns:
.one:           rts                             ; Z where it is one row

.counted:       addq.l  #1,d0                   ; the tag of a counted source
                bne.s   .env                    ; of several columns
                moveq   #1,d4                   ; the shape this start leaves
                lea     ymxr_at_counted(pc),a5
                bra.w   .handler
.env:           moveq   #4,d4
                lea     ymxr_at_envelope(pc),a5
                addq.l  #1,d0
                beq.s   .countrows
                moveq   #5,d4
                lea     ymxr_at_countedthree(pc),a5
.countrows:     move.w  -2(a2,d1.w),-(sp)       ; R, a pass through the source
                move.w  -4(a2,d1.w),d1          ; the stride
                bra.w   .handler
; The place of the last row does not depend on the current row. It is R - 1
; after the place for row 0.
.countedaim:    lea     WS_WIDE(a0),a2
                move.w  -4(a2,d1.w),d4          ; R, a pass through the source
                move.l  #(TICKC_CELL<<16)|((-BW_BLOCK)&$FFFF),(a6)+
                move.b  FX_TARGET(a3),d5
                move.w  d5,(a6)+                ; the register
                move.l  a4,d5
                .if     YMXR_PCREL
                sub.w   a5,d5
                sub.w   #TICKC_PTR,d5
                move.w  d5,(a6)+
                .else
                move.l  d5,(a6)+
                .endif
                add.w   d5,d4
                subq.w  #1,d4                   ; the last row's place
                move.l  d0,d5                   ; the loop cell
                .if     YMXR_PCREL
                beq.s   .cell
                sub.w   a5,d5
                sub.w   #TICKC_PTR,d5
.cell:          move.w  d5,(a6)+
                .else
                move.l  d5,(a6)+
                .endif
                EWLOOP  TICKC_ONCEW,a4
                move.w  #TICKC_LASTP,(a6)+
                move.w  d4,(a6)+
                move.b  #4,FX_SHAPE(a3)
                move.l  a4,FX_FIRST(a3)
                bra.w   .aimed
.envaim:        move.l  #(TWC_CELLS<<16)|((-2*BW_BLOCK)&$FFFF),(a6)+
                EWDATA  TWC_PTR2,FX_FIRST2,2
                EWDATA  TWC_PTR1,FX_FIRST,0
                EWLOOP  TWC_ONCEW,FX_FIRST(a3)
                move.w  (sp)+,d4                ; R
                move.l  FX_FIRST(a3),d5         ; R - 1 past the first place
                .if     YMXR_PCREL              ; at row 0
                sub.l   a5,d5
                sub.l   #TWC_PTR1,d5
                .endif
                add.w   d5,d4
                subq.w  #1,d4
                move.w  #TWC_LASTP,(a6)+
                move.w  d4,(a6)+
                move.b  #5,FX_SHAPE(a3)
ymxr_wenv       equ     *
                bra.w   .aimed
.cwideaim:      move.l  #(TWCT_CELLS<<16)|((-3*BW_BLOCK)&$FFFF),(a6)+
                EWDATA  TWCT_PTR3,FX_FIRST3,4
                EWDATA  TWCT_PTR2,FX_FIRST2,2
                EWDATA  TWCT_PTR1,FX_FIRST,0
                EWLOOP  TWCT_ONCEW,FX_FIRST(a3)
                move.w  (sp)+,d4                ; R
                move.l  FX_FIRST(a3),d5         ; R - 1 past the first place
                .if     YMXR_PCREL              ; at row 0
                sub.l   a5,d5
                sub.l   #TWCT_PTR1,d5
                .endif
                add.w   d5,d4
                subq.w  #1,d4
                move.w  #TWCT_LASTP,(a6)+
                move.w  d4,(a6)+
                move.b  #6,FX_SHAPE(a3)
                bra.w   .aimed

; In every handler of several columns, the register and the place of a column
; are BW_COL bytes after those of the column before it (buffer.S, ymxr_pw).
; This equate needs the offsets of the handlers, so it comes after them: here,
; or with the lookup in lookup_checks.S.
                .macro  BWCOL
BW_COL          equ     TW2_SEL2-TW2_SEL1
                .if     (TW2_PTR2-TW2_PTR1)<>BW_COL|(TWC_SEL2-TWC_SEL1)<>BW_COL|(TWC_PTR2-TWC_PTR1)<>BW_COL
                .error  "a handler of two columns is laid out apart from BW_COL"
                .endif
                .if     (TW3_SEL3-TW3_SEL2)<>BW_COL|(TW3_PTR3-TW3_PTR2)<>BW_COL|(TWCT_SEL3-TWCT_SEL2)<>BW_COL|(TWCT_PTR3-TWCT_PTR2)<>BW_COL
                .error  "a handler of three columns is laid out apart from BW_COL"
                .endif
                .if     (TW3_SEL2-TW3_SEL1)<>BW_COL|(TWCT_SEL2-TWCT_SEL1)<>BW_COL|(TWCT_PTR2-TWCT_PTR1)<>BW_COL
                .error  "a handler of three columns is laid out apart from BW_COL"
                .endif
                .endm
                .if     YMXR_MAP=0
                BWCOL
                .endif
                .else
                .if     YMXR_MAP
; ymxr_widereset, in the player without the ring and with the lookup: the
; reset of the place in a counted handler or one of several columns (SPEC.md
; 1.9). The offsets come from the kind of the running handler, which can be a
; lookup handler. d3 is the effect. d0 to d5, a3 and a5 are clobbered.
ymxr_widereset:
                move.w  d3,d4
                mulu    #FX_SIZE,d4
                lea     WS_FX(a0),a3
                adda.w  d4,a3                   ; the effect's record
                cmp.b   #1,FX_SHAPE(a3)         ; a source of one row is at
                beq.s   .moves                  ; row 0 and moves no place
                movem.l a1-a2,-(sp)
                lea     ymxr_timers(pc),a5
                lsl.w   #3,d3
                movea.w (a5,d3.w),a5
                movea.l (a5),a5                 ; the running handler
                bsr     ymxr_kindof             ; d0 the lookup kind, d1 the
                tst.b   FX_RUN(a3)              ; identity's
                bne.s   .kind
                move.w  d1,d0
.kind:          mulu    #KD_SIZE,d0
                lea     ymxr_kinds(pc),a2
                adda.w  d0,a2
                move.w  KD_LASTP(a2),d5
                move.w  KD_COLS(a2),d4
                lea     FX_FIRST(a3),a1         ; a column's place at row 0
                move.w  sr,-(sp)
                ori.w   #$0700,sr
.col:           moveq   #0,d1
                move.w  KD_PTR(a2),d1
                move.l  (a1)+,d0
                .if     YMXR_PCREL
                sub.l   a5,d0
                sub.l   d1,d0
                move.w  d0,(a5,d1.w)
                .else
                move.l  d0,(a5,d1.w)
                .endif
                addq.l  #4,a2
                dbra    d4,.col
                tst.w   d5                      ; counted: the last row's
                beq.s   .reset                  ; place, row R - 1
                WLAST
                move.w  d0,(a5,d5.w)
.reset:         move.w  (sp)+,sr
                movem.l (sp)+,a1-a2
.moves:         rts
                .else
ymxr_widereset:
                move.w  d3,d4
                mulu    #FX_SIZE,d4
                lea     WS_FX(a0),a3
                adda.w  d4,a3                   ; the effect's record
                cmp.b   #1,FX_SHAPE(a3)         ; a source of one row is at
                beq.w   .moves                  ; row 0 and moves no place
                lea     ymxr_timers(pc),a5
                lsl.w   #3,d3
                movea.w (a5,d3.w),a5
                movea.l (a5),a5                 ; the running handler
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                .if     YMXR_ARRAYS
                cmp.b   #SHAPE_MOVED,FX_SHAPE(a3)
                blt.s   .single
                btst    #1,FX_SHAPE(a3)
                beq.s   .columned               ; a list of runs: run 0 begins
                move.w  RN_ROW1(a5),d4          ; at the next tick
                subq.w  #1,d4
                move.w  d4,RN_PTR(a5)
                move.w  RN_RUN1(a5),d4
                subq.w  #2,d4
                move.w  d4,RN_LIST(a5)
                move.b  #1,RN_LEFT(a5)
                bra.w   .reset
.columned:      btst    #0,FX_SHAPE(a3)         ; a member of an array: row 0
                bne.s   .member3                ; is in the loop cells
                move.w  TW2_CELLS(a5),TW2_PTR1(a5)
                move.w  TW2_CELLS+CELL_STRIDE(a5),TW2_PTR2(a5)
                bra.w   .reset
.member3:       move.w  TW3_CELLS(a5),TW3_PTR1(a5)
                move.w  TW3_CELLS+CELL_STRIDE(a5),TW3_PTR2(a5)
                move.w  2*CELL_STRIDE+TW3_CELLS(a5),TW3_PTR3(a5)
                bra.w   .reset
.single:
                .endif
                cmp.b   #2,FX_SHAPE(a3)
                beq.w   .two
                cmp.b   #3,FX_SHAPE(a3)
                beq.w   .three
                cmp.b   #4,FX_SHAPE(a3)
                beq.s   .counted
                cmp.b   #6,FX_SHAPE(a3)
                beq.s   .countedthree
                WPLACE  FX_FIRST2,TWC_PTR2      ; a counted source of two
                WPLACE  FX_FIRST,TWC_PTR1       ; columns: both places, and
                WLAST                           ; the last row's, R - 1
                move.w  d0,TWC_LASTP(a5)
                bra.w   .reset
.countedthree:  WPLACE  FX_FIRST3,TWCT_PTR3
                WPLACE  FX_FIRST2,TWCT_PTR2
                WPLACE  FX_FIRST,TWCT_PTR1
                WLAST
                move.w  d0,TWCT_LASTP(a5)
                bra.s   .reset
.counted:       WPLACE  FX_FIRST,TICKC_PTR      ; the counted handler: the
                WLAST                           ; place and the last row's
                move.w  d0,TICKC_LASTP(a5)
                bra.s   .reset
.three:         WPLACE  FX_FIRST3,TW3_PTR3
                WPLACE  FX_FIRST2,TW3_PTR2
                WPLACE  FX_FIRST,TW3_PTR1
                bra.s   .reset
.two:           WPLACE  FX_FIRST2,TW2_PTR2
                WPLACE  FX_FIRST,TW2_PTR1
.reset:         move.w  (sp)+,sr
.moves:         rts
                .endif

                .if     YMXR_ARRAYS
                .if     (TW3_PTR1<>TW2_PTR1)|(TW3_PTR2<>TW2_PTR2)
                .error  "the handlers for two and three columns differ in their first two writes"
                .endif
; ymxr_arraystart: every start of a member of an array that is not in the class
; of the running source (effect.S), and every start of a member of three
; columns. The distance between two columns is a word, modulo 65,536, and so is
; every place.
;
; - d0 is the tag of the array, d1 the member, d5 the number of the array times
;   8, a4 its first column less TW2_PTR1, and d2, d3 and d4 are as for
;   ymxr_widestart.
; - On return a3 is the record of the effect.
;
; If the timer has a member with as many columns on the same target, the start
; only writes the places and the loop cells, at level 7. The place is the
; current row, modulo the rows of the new member (SPEC.md 1.8.4). The new
; handler can be in another room, and the vector is then aimed at it. For any
; other start, the timer is masked as for a source of several columns, and the
; registers are written as well (.first, below).
ymxr_arraystart:
                btst    #9,d0
                bne.w   ymxr_runstart
                move.w  d0,-(sp)                ; the shape and the class
                bsr.s   .member
                move.w  (sp)+,d0
                btst    #8,d0                   ; three columns: another class
                beq.s   .shape                  ; than that of the tag, so that
                not.b   d0                      ; every start comes here
.shape:         move.w  d0,FX_SHAPE(a3)
                rts
.member:        move.l  d6,-(sp)
                move.l  d4,d6
                mulu    #FX_SIZE,d4
                lea     WS_FX(a0),a3
                adda.w  d4,a3                   ; the effect's record
                move.w  d1,d4
                add.w   d4,d4
                neg.w   d4
                move.w  TW2_PTR1-2(a4,d4.w),d4  ; the second column
                swap    d0
                lsl.w   d0,d1                   ; the first column
                lea     WS_WIDE-8(a0),a2
                adda.w  d5,a2                   ; its room and its rows
                lea     ymxr_at_two(pc),a5
                move.w  6(a2),d5                ; the bytes of a column, if
                beq.s   .pair                   ; there are three
                add.w   d4,d5                   ; the third column
                lea     ymxr_at_three(pc),a5
.pair:          move.w  d6,d0
                add.w   d0,d0
                adda.w  (a5,d0.w),a5            ; the handler of the player, or
                adda.l  (a2),a5                 ; its copy in the room
                moveq   #0,d0
                move.w  4(a2),d0
                move.l  d0,FX_ROWS(a3)
                suba.l  a5,a4                   ; the displacements for row 0
                add.w   a4,d1
                add.w   a4,d4
                add.w   a4,d5
                subi.w  #TW2_PTR2-TW2_PTR1,d4
                subi.w  #TW3_PTR3-TW3_PTR1,d5
                move.b  8(sp),d0                ; the shape in the tag
                cmp.b   FX_SHAPE(a3),d0
                bne.w   .whole
                swap    d6
                movea.w d6,a2                   ; the vector
                movea.l (a2),a4                 ; the running handler
                btst    #0,d0
                bne.s   .three
                move.b  TW2_SEL1(a4),TW2_SEL1(a5)       ; the loop word is
                move.b  TW2_SEL2(a4),TW2_SEL2(a5)       ; that of a repeat
                moveq   #0,d0
                move.w  sr,d5
                move.w  #$2700,sr
                btst    #5,d2                   ; a reset of the place
                bne.s   .row
                move.w  TW2_PTR1(a4),d0
                sub.w   TW2_CELLS(a4),d0
                cmp.w   FX_ROWS+2(a3),d0
                bcs.s   .row
                divu    FX_ROWS+2(a3),d0        ; modulo R
                swap    d0
.row:           move.w  d1,TW2_CELLS(a5)
                move.w  d4,TW2_CELLS+CELL_STRIDE(a5)
                add.w   d0,d1
                add.w   d0,d4
                move.w  d1,TW2_PTR1(a5)
                move.w  d4,TW2_PTR2(a5)
                move.l  a5,(a2)
                move.w  d5,sr
.written:       lea     YM_SELECT.w,a2
                move.l  (sp)+,d6
                rts
.three:         moveq   #0,d0
                move.w  sr,d3
                move.w  #$2700,sr
                btst    #5,d2
                bne.s   .row3
                move.w  TW3_PTR1(a5),d0
                sub.w   TW3_CELLS(a5),d0
                cmp.w   FX_ROWS+2(a3),d0
                bcs.s   .row3
                divu    FX_ROWS+2(a3),d0
                swap    d0
.row3:          move.w  d1,TW3_CELLS(a5)
                move.w  d4,TW3_CELLS+CELL_STRIDE(a5)
                move.w  d5,2*CELL_STRIDE+TW3_CELLS(a5)
                add.w   d0,d1
                add.w   d0,d4
                add.w   d0,d5
                move.w  d1,TW3_PTR1(a5)
                move.w  d4,TW3_PTR2(a5)
                move.w  d5,TW3_PTR3(a5)
                move.w  d3,sr
                bra.s   .written
.whole:         swap    d1                      ; the second displacement in
                move.w  d4,d1                   ; the high word
                swap    d1
                moveq   #6,d4                   ; for .at: a member of two
                btst    #0,d0                   ; columns, or 7 for one of
                beq.s   .kind                   ; three
                moveq   #7,d4
.kind:          move.w  d5,d0
                cmp.b   #SHAPE_MOVED,FX_SHAPE(a3)
                blt.s   .settled
                swap    d6
                movea.w d6,a2
                swap    d6
                movea.l (a2),a2                 ; the running handler
                bsr.w   ymxr_settle
.settled:       bra.w   ymxr_wrunning

; ymxr_perlink: writes the addresses that the four handlers at a5 use. a3, a5
; and d2 are clobbered.
ymxr_perlink:   moveq   #3,d2
.one:           lea     RN_LEFT(a5),a3
                move.l  a3,RN_COUNTA(a5)
                move.l  a3,RN_RESTA(a5)
                lea     RN_PTR(a5),a3
                move.l  a3,RN_STEPA(a5)
                move.l  a3,RN_RSTEPA(a5)
                move.l  a3,RN_ROW1A(a5)
                lea     RN_LIST(a5),a3
                move.l  a3,RN_LSTEPA(a5)
                move.l  a3,RN_RUN1A(a5)
                lea     RN_SIZE(a5),a5
                dbra    d2,.one
                rts

; ymxr_runs: the start of a member with a list of runs over one of the same
; class on the same target. a5 is the running handler, a3 the list, a4 the
; first column, a2 the chip and d2 the control byte.
;
; The row that sounds is the one before the place. The routine finds its run in
; the list, and writes the places and the rows that are left of that run. If the
; coarse value of the row is another than that on the chip, it writes the row
; to the chip, because the next tick can be one that only writes the fine value.
; The writes are at level 7. d0, d1, d3 to d5 and a3 are clobbered.
ymxr_runs:      move.w  a4,d3
                sub.w   a5,d3
                subi.w  #RN_PTR-1,d3            ; the place of row 1
                move.w  a3,d5
                sub.w   a5,d5
                subi.w  #RN_LIST-2,d5           ; that of run 1
                btst    #5,d2
                bne.s   .reset
                cmp.w   RN_RUN1(a5),d5          ; the same list: only the first
                bne.s   .new                    ; column is another
                sub.w   RN_ROW1(a5),d3
                move.w  sr,d5
                move.w  #$2700,sr
                add.w   d3,RN_PTR(a5)
                add.w   d3,RN_ROW1(a5)
                move.w  d5,sr
                rts
.reset:         swap    d5
                move.w  sr,d5
                move.w  #$2700,sr
                bra.w   ymxr_listzero
; Another list. The search is before the interrupts are masked. The ticks that
; come in the meantime are added after it, at level 7.
.new:           movea.l a3,a2                   ; the first word of the list
                swap    d5
                move.w  RN_PTR(a5),d0
                sub.w   RN_ROW1(a5),d0          ; the row that sounds, or -1
                move.w  d0,d1                   ; before the first tick
                bmi.s   .level
.search:        sub.b   (a3),d1
                addq.l  #2,a3
                bcc.s   .search
.level:         move.w  sr,d5
                move.w  #$2700,sr
                move.w  RN_PTR(a5),d4
                sub.w   RN_ROW1(a5),d4          ; the row that sounds now
                bmi.w   ymxr_listzero
                exg     d0,d4
                sub.w   d0,d4                   ; the ticks, negative
                beq.s   ymxr_listfound
                bpl.s   .again                  ; the cycle began again
                sub.b   d4,d1
                bcs.s   ymxr_listfound          ; the same run
                bra.s   .more
.again:         movea.l a2,a3                   ; the row is one of the first
                move.w  d0,d1
.more:          sub.b   (a3),d1
                addq.l  #2,a3
                bcc.s   .more
ymxr_listfound: neg.b   d1                      ; the rows left in the run, and 1
                move.b  -1(a3),d4               ; its coarse value
                cmp.b   RN_LEFT+1(a5),d4
                beq.s   .same
                ori.b   #$80,d4                 ; the one with the mark
                cmp.b   RN_LEFT+1(a5),d4
                beq.s   .same
                lea     YM_SELECT.w,a2
                move.l  RN_HIGH(a5),(a2)        ; 15 to the coarse register
                move.b  RN_SEL1(a5),(a2)
                move.b  (a4,d0.w),2(a2)
                move.b  RN_SEL3(a5),(a2)
                move.b  d4,2(a2)
.same:          move.b  d1,RN_LEFT(a5)
                move.b  d4,RN_LEFT+1(a5)
                move.w  d3,RN_ROW1(a5)
                add.w   d0,d3
                move.w  d3,RN_PTR(a5)
                move.w  a3,d4
                sub.w   a5,d4
                subi.w  #RN_LIST,d4
                move.w  d4,RN_LIST(a5)
                swap    d5
                move.w  d5,RN_RUN1(a5)
                swap    d5
                move.w  d5,sr
                lea     YM_SELECT.w,a2
                rts
ymxr_listzero:  move.w  d3,RN_ROW1(a5)          ; row 0 and run 0 are next
                subq.w  #1,d3
                move.w  d3,RN_PTR(a5)
                swap    d5
                move.w  d5,RN_RUN1(a5)
                subq.w  #2,d5
                move.w  d5,RN_LIST(a5)
                swap    d5
                move.b  #1,RN_LEFT(a5)
                move.w  d5,sr
                lea     YM_SELECT.w,a2
                rts
; The places of row 1 (d3) and of run 1 (the high word of d5).
ymxr_listcells: move.w  a4,d3
                sub.w   a5,d3
                subi.w  #RN_PTR-1,d3
                move.w  a3,d5
                sub.w   a5,d5
                subi.w  #RN_LIST-2,d5
                swap    d5
                rts

; ymxr_runstart: every other start of a member with a list of runs, with the
; registers of ymxr_arraystart. It also writes the registers of the target and
; the vector. Over another kind of source it begins at row 0: the binder only
; makes lists of runs for a tune where such a start resets the place.
ymxr_runstart:  move.l  d6,-(sp)
                move.l  d4,d6
                mulu    #FX_SIZE,d4
                lea     WS_FX(a0),a3
                adda.w  d4,a3                   ; the effect's record
                lea     WS_WIDE-8(a0),a2
                adda.w  d5,a2                   ; its room and its rows
                lea     ymxr_at_per(pc),a5
                move.w  d6,d4
                add.w   d4,d4
                adda.w  (a5,d4.w),a5
                adda.l  (a2),a5                 ; the handler, or its copy
                moveq   #0,d4
                move.w  4(a2),d4
                move.w  FX_ROWS+2(a3),-(sp)     ; R of the running source
                move.w  d4,-(sp)                ; and of the new one
                move.l  d4,FX_ROWS(a3)
                move.w  d1,d5
                add.w   d5,d5
                neg.w   d5
                move.w  TW2_PTR1-2(a4,d5.w),d5
                add.w   a4,d5
                sub.w   a5,d5
                lea     TW2_PTR1(a5,d5.w),a2    ; its list
                move.w  d1,d5
                move.b  FX_SHAPE(a3),-(sp)      ; the running shape
                move.w  d0,FX_SHAPE(a3)
                swap    d0
                lsl.w   d0,d1
                add.w   d5,d1
                lea     TW2_PTR1(a4,d1.w),a4    ; its first column
                moveq   #0,d1
                move.b  FX_TARGET(a3),d1
                subi.b  #14,d1
                add.b   d1,d1                   ; the fine register
                exg     a2,a3                   ; a3 the list, a2 the record
                bsr.w   ymxr_listcells
                swap    d6
                movea.w d6,a2                   ; the vector
                move.b  (sp)+,d6                ; the running shape
                btst    #5,d2
                bne.w   .zero
                eori.b  #SHAPE_RUNS,d6
                andi.b  #$BF,d6
                bne.w   .zero                   ; another kind of source
; The row that sounds, and its run in the new list. The search is before the
; interrupts are masked. The ticks that come in the meantime are added after
; it, at level 7.
                move.l  a3,-(sp)
                move.w  d1,-(sp)
                bsr.w   .row
                move.w  sr,d5
                move.w  #$2700,sr
                move.l  a4,-(sp)
                movea.l (a2),a4                 ; the running handler
                move.w  RN_PTR(a4),d4
                sub.w   RN_ROW1(a4),d4          ; the row that sounds now
                movea.l (sp)+,a4
                sub.w   d4,d6                   ; the ticks, negative
                beq.s   .found
                bpl.s   .again                  ; the cycle began again
                addq.w  #1,d4
                cmp.w   8(sp),d4
                beq.s   .again                  ; the last row, before row 0
                sub.w   d6,d0
                cmp.w   6(sp),d0
                bge.s   .again                  ; past the R of the new source
                sub.b   d6,d1
                bcs.s   .found                  ; the same run
.more:          sub.b   (a3),d1
                addq.l  #2,a3
                bcc.s   .more
                bra.s   .found
.again:         movea.l 2(sp),a3                ; the row is one of the first
                bsr.s   .row
.found:         move.w  d1,d6
                move.w  (sp)+,d1
                addq.l  #4,sp
                move.l  a4,-(sp)
                movea.l (a2),a4
                move.b  RN_LEFT+1(a4),d4        ; the coarse value on the chip
                cmp.b   RN_SEL1(a4),d1
                beq.s   .voice
                moveq   #-1,d4                  ; another voice
.voice:         movea.l (sp)+,a4
                move.b  d4,RN_LEFT+1(a5)
                bsr.s   .aim
                move.w  d6,d1
                tst.w   d0
                bmi.s   .begin
                bsr.w   ymxr_listfound
                bra.s   .started
.zero:          move.w  sr,d5
                move.w  #$2700,sr
                bsr.s   .aim
.begin:         bsr.w   ymxr_listzero
.started:       addq.l  #4,sp
                move.l  (sp)+,d6
                rts
; The registers of the target in the handler, and the vector.
.aim:           move.b  d1,RN_SEL1(a5)
                move.b  d1,RN_SEL2(a5)
                addq.b  #1,d1
                move.b  d1,RN_SEL3(a5)
                move.b  d1,RN_HIGH(a5)
                move.l  a5,(a2)
                lea     YM_SELECT.w,a2
                rts
; The row that sounds, modulo the R of the new source, in d0, and the place of
; the running source in d6. a3 is then the word after that of its run, and d1
; the rows left of the run, negative. If the next tick begins at row 0, d0 and
; d1 are -1, and a3 stays at the first word of the list.
.row:           move.l  a4,-(sp)
                movea.l (a2),a4
                move.w  RN_PTR(a4),d0
                sub.w   RN_ROW1(a4),d0
                movea.l (sp)+,a4
                move.w  d0,d6
                move.w  10(sp),d4               ; R of the new source
                addq.w  #1,d0                   ; the row that is next, 0 after
                cmp.w   12(sp),d0               ; the last one
                bne.s   .modulo
                moveq   #0,d0
.modulo:        sub.w   d4,d0
                bcc.s   .modulo
                add.w   d4,d0
                subq.w  #1,d0
                move.w  d0,d1
                bmi.s   .rowed
.run:           sub.b   (a3),d1
                addq.l  #2,a3
                bcc.s   .run
.rowed:         rts

; ymxr_retone: runs after a row has written the coarse register of a voice. d1
; is the fine register of the voice, a0 the workspace and a2 the chip. d0 to d2
; and a3 to a5 are clobbered.
;
; If a member with a list of runs plays the voice, the next tick can be one that
; only writes the fine value. The routine then writes the row that sounds once
; more. Before the first tick of the source the values of the row stay, because
; that tick writes both registers.
ymxr_retone:    lea     WS_FX(a0),a3
                lea     .timers(pc),a4
                moveq   #3,d0
.effect:        cmp.b   #SHAPE_MOVED,FX_SHAPE(a3)
                blt.s   .other                  ; not a member of an array
                btst    #1,FX_SHAPE(a3)
                beq.s   .other                  ; no list of runs
                movea.w (a4),a5
                movea.l (a5),a5                 ; its handler
                cmp.b   RN_SEL1(a5),d1
                bne.s   .other                  ; another voice
                movea.w 2(a4),a5
                move.b  (a5),d2
                and.b   5(a4),d2
                bne.s   .voice                  ; the timer runs
.other:         lea     FX_SIZE(a3),a3
                addq.l  #6,a4
                dbra    d0,.effect
                rts
.voice:         movea.w (a4),a5
                movea.l (a5),a5
                move.w  sr,-(sp)
                move.w  #$2700,sr
                move.w  RN_PTR(a5),d0
                cmp.w   RN_ROW1(a5),d0
                blt.s   .first
                move.l  RN_HIGH(a5),(a2)        ; 15 to the coarse register
                move.b  d1,(a2)
                move.b  RN_PTR-1(a5,d0.w),2(a2)
                move.b  RN_SEL3(a5),(a2)
                move.b  RN_LEFT+1(a5),2(a2)
.first:         move.w  (sp)+,sr
                rts
; The vector of effects 0 to 3, the control register of the timer, and the bits
; of the select in it.
.timers:        dc.w    $134,$FA19,$0F
                dc.w    $110,$FA1D,$0F
                dc.w    $120,$FA1B,$0F
                dc.w    $114,$FA1D,$F0

; ymxr_settle: stores the first row of the running member of an array in
; FX_FIRST. a3 is the record and a2 the handler. a2 is clobbered.
ymxr_settle:    lea     TW2_PTR1(a2),a2
                btst    #0,FX_SHAPE(a3)
                bne.s   .three
                adda.w  TW2_CELLS-TW2_PTR1(a2),a2
                bra.s   .first
.three:         adda.w  TW3_CELLS-TW3_PTR1(a2),a2
.first:         move.l  a2,FX_FIRST(a3)
                rts
                .endif

; ymxr_widestart: the start of a source of several columns or of a counted
; one, for every effect. It finds the handler for the number of columns, and
; writes the register, the place and the loop cell of each column into it.
;
; - d4 is the effect, d0 the loop cell or tag from init, plus 1, d1 the number
;   of the source times eight, d2 the control byte of the row, and a4 the
;   first row of the source. For a start in the frame, the high word of d4 has
;   the address of the vector, and d3 the mask register and the bit of the
;   timer as two words, for UNMASKP.
; - On return a5 is the new handler. Z is set if the source has one row, and
;   the caller then uses the handler for that shape.
;
; The timer of the effect is masked during the writes (effect.S, MASK). A
; tick between the write of a register and that of a place would write the
; value of one column to the register of another, and a tick between two
; places would read two different rows. A tick of another timer does not read
; what is written here.
;
; The mask begins before the current place is read, for a row that does not
; reset it, because a tick between that read and the writes would step it
; (SPEC.md 1.8.4). It ends after the vector is aimed at the new handler. A
; tick that is due in the meantime then happens at the end, and runs the new
; handler from the place that was read. For a deferred start, the installer
; aims the vector (4.8). Its writes go to the bank that does not run, so the
; timer is not masked.
ymxr_widestart:
                addq.l  #1,d0                   ; -1: a source of one row, at
                beq.w   .one                    ; any columns
                move.l  d6,-(sp)                ; the effect, kept while the
                move.l  d4,d6                   ; handlers are resolved
                mulu    #FX_SIZE,d4
                lea     WS_FX(a0),a3
                adda.w  d4,a3                   ; the effect's record
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)           ; a deferred start is armed in
                beq.s   .rec                    ; the record's mirror (4.8)
                lea     ARMOFF(a3),a3
                .endif
.rec:           lea     WS_WIDE(a0),a2
                move.l  -8(a2,d1.w),d5          ; the source's loop cell
                addq.l  #1,d0
                beq.s   .two                    ; two columns
                addq.l  #1,d0
                bne.w   .counted                ; three columns, or the tag of
                moveq   #3,d4                   ; a source whose column fills
                move.w  -4(a2,d1.w),d1          ; its byte; the stride from one
                lea     ymxr_at_three(pc),a5    ; column to the next
                bra.s   .handler
.two:           moveq   #2,d4
                move.w  -4(a2,d1.w),d1
                lea     ymxr_at_two(pc),a5
; The handler of this effect from the table of the kind at a5. The start for a
; sync target also enters here, with the same registers (sync.S).
ymxr_wstart_handler equ *
.handler:       move.w  d6,d0                   ; this effect's handler, out
                add.w   d0,d0                   ; of the kind's table
                adda.w  (a5,d0.w),a5
                move.l  d5,d0                   ; the loop cell
; Stores R, which a deferred start and a reset of the place read. Then the
; timer is masked, from the read of the place to the write of the vector.
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)           ; a deferred start: the bank and
                beq.s   .running                ; the row the arming chose (4.8)
                adda.w  FX_ABANK-ARMOFF(a3),a5
                move.l  FX_APLACE-ARMOFF(a3),d3
                subq.l  #4,sp                   ; no timer masked
                bra.w   .at
                .endif
; If the row does not reset the place, the start begins at the current row of
; the running handler, modulo R of the new source (SPEC.md 1.8.4). The vector
; points at that handler. Every handler that steps a place has it at the same
; offset, a square has its row in bit 7 of its immediate, and a source of one
; row is always at row 0.
ymxr_wrunning   equ     *
.running:       move.l  d3,d5
                swap    d5
                movea.w d5,a2                   ; its mask register
                MASK    d3,(a2),d5
                move.l  d3,-(sp)                ; for UNMASKP
                moveq   #0,d3
                btst    #5,d2
                bne.w   .at
                swap    d6
                movea.w d6,a2
                swap    d6
                movea.l (a2),a2                 ; the running handler
                move.b  FX_SHAPE(a3),d5
                beq.s   .steps
                bmi.s   .square
                cmp.b   #1,d5
                beq.w   .at
.steps:
                .if     YMXR_PCREL
                move.w  TICK_PTR(a2),d3
                ext.l   d3
                add.l   a2,d3
                add.l   #TICK_PTR,d3
                .else
                move.l  TICK_PTR(a2),d3
                .endif
                sub.l   FX_FIRST(a3),d3         ; the place against the place at
                bra.s   .mod                    ; row 0
.square:
                .if     SQ_NUMBERS              ; the number of its row, in as
                move.b  SQ_ROW(a2),d3           ; many cycles as below
                beq.w   .at
                ext.w   d3
                .else
                tst.b   SQ_VAL(a2)
                bpl.w   .at
                moveq   #1,d3
                .endif
.mod:           move.l  d4,-(sp)
                .if     YMXR_ARRAYS
                move.l  FX_ROWS(a3),d4          ; a member has no header
                .else
                move.l  DT_ROWS-DT_PAYLOAD(a4),d4
                .endif
                bsr.w   ymxr_rem
                move.l  (sp)+,d4
; Writes a register, a place and a loop cell for each column. The registers
; come from the entry of the target in the map.
.at:            cmp.w   #1,d4                   ; a source whose column fills
                beq.w   .countedaim             ; its byte
                cmp.w   #4,d4                   ; a counted source of two
                beq.w   .envaim                 ; columns
                cmp.w   #5,d4
                beq.w   .cwideaim
                moveq   #0,d5
                move.b  FX_TARGET(a3),d5
                sub.w   #14,d5                  ; the targets of several
                lsl.w   #3,d5                   ; registers begin at 14 (SPEC.md
                lea     ymxr_wide(pc),a2        ; 2.1): eight bytes a target in
                adda.w  d5,a2                   ; the map, two a column
                .if     YMXR_ARRAYS
                cmp.w   #6,d4
                bcc.w   .member
                .endif
                cmp.w   #3,d4
                beq.w   .slots
                WSLOT   TW2_SEL1,TW2_PTR1,TW2_CELLS,FX_FIRST,0
                WSLOT   TW2_SEL2,TW2_PTR2,TW2_CELLS+CELL_STRIDE,FX_FIRST2,2
                tst.l   d0
                LOOPHD  TW2_CELLS,TW2_ONCEW
                move.b  #2,FX_SHAPE(a3)
                bra.w   .aimed
.slots:         WSLOT   TW3_SEL1,TW3_PTR1,TW3_CELLS,FX_FIRST,0
                WSLOT   TW3_SEL2,TW3_PTR2,TW3_CELLS+CELL_STRIDE,FX_FIRST2,2
                WSLOT   TW3_SEL3,TW3_PTR3,2*CELL_STRIDE+TW3_CELLS,FX_FIRST3,4
                tst.l   d0
                LOOPHD  TW3_CELLS,TW3_ONCEW
                move.b  #3,FX_SHAPE(a3)
                .if     YMXR_ARRAYS
                bra.s   .aimed
; A member of an array. Its columns are in the order of the writes, so the map
; is only read for the registers. The low word of d1 is the displacement of the
; first column at row 0, the high word that of the second, and d0 that of the
; third. d3 is the row. A member always repeats from row 0.
.member:        move.b  (a2),TW2_SEL1(a5)       ; at the same offset in both
                move.b  2(a2),TW2_SEL2(a5)      ; handlers
                cmp.w   #7,d4
                beq.s   .member3
                move.w  d1,TW2_CELLS(a5)
                add.w   d3,d1
                move.w  d1,TW2_PTR1(a5)
                swap    d1
                move.w  d1,TW2_CELLS+CELL_STRIDE(a5)
                add.w   d3,d1
                move.w  d1,TW2_PTR2(a5)
                move.w  #LOOPW,TW2_CELLS-2(a5)
                bra.s   .aimed
.member3:       move.b  4(a2),TW3_SEL3(a5)
                move.w  d1,TW3_CELLS(a5)
                add.w   d3,d1
                move.w  d1,TW3_PTR1(a5)
                swap    d1
                move.w  d1,TW3_CELLS+CELL_STRIDE(a5)
                add.w   d3,d1
                move.w  d1,TW3_PTR2(a5)
                move.w  d0,2*CELL_STRIDE+TW3_CELLS(a5)
                add.w   d3,d0
                move.w  d0,TW3_PTR3(a5)
                move.w  #LOOPW,TW3_CELLS-2(a5)
                .endif
; Writes the vector, with the timer masked. A tick that was due in the meantime
; then runs the new handler.
ymxr_waimed     equ     *
.aimed:
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)           ; an armed start (4.8)
                bne.s   .armed
                .endif
                swap    d6
                movea.w d6,a2
                move.l  a5,(a2)
                UNMASKP d3,a2
.out:           lea     YM_SELECT.w,a2          ; the chip's select register,
                move.l  (sp)+,d6                ; which the frame reads it in
                moveq   #1,d0                   ; a source of several columns:
.one:           rts                             ; Z where it is one row
                .if     YMXR_DEFER
.armed:         addq.l  #4,sp
                bra.s   .out
                .endif

; A counted source of one column. The place of its last row is the current
; place, plus R, less 1, less the current row. Init has stored R beside the
; loop cell of the source.
.counted:       addq.l  #1,d0                   ; the tag of a counted source
                bne.s   .env                    ; of several columns
                moveq   #1,d4                   ; the shape this start leaves
                lea     ymxr_at_counted(pc),a5
                bra.w   .handler

; A counted source of several columns, for example for `setEnvelope` (SPEC.md
; 2.1.3). R stays on the stack until the columns are written, because the
; distance between two columns is read into d1, which is also the index of the
; source in the workspace.
.env:           moveq   #4,d4
                lea     ymxr_at_envelope(pc),a5
                addq.l  #1,d0
                beq.s   .countrows
                moveq   #5,d4
                lea     ymxr_at_countedthree(pc),a5
.countrows:     move.w  -2(a2,d1.w),-(sp)       ; R, a pass through the source
                move.w  -4(a2,d1.w),d1          ; the stride
                bra.w   .handler
.countedaim:    lea     WS_WIDE(a0),a2
                move.w  -4(a2,d1.w),d4          ; R, a pass through the source
                sub.w   d3,d4                   ; the rows from the place on
                move.l  a4,d1
                add.l   d3,d1                   ; the row the place is at
                move.b  FX_TARGET(a3),TICKC_SEL(a5)
                .if     YMXR_PCREL
                sub.l   a5,d1                   ; the displacement from the
                sub.l   #TICKC_PTR,d1           ; instruction that reads the row
                move.w  d1,TICKC_PTR(a5)
                .else
                move.l  d1,TICKC_PTR(a5)
                .endif
                add.w   d1,d4                   ; the last row's place
                subq.w  #1,d4
                move.w  d4,TICKC_LASTP(a5)
                .if     YMXR_PCREL
                tst.l   d0                      ; 0: the source plays once
                beq.s   .celled
                sub.l   a5,d0
                sub.l   #TICKC_PTR,d0
.celled:        move.w  d0,TICKC_CELL(a5)
                .else
                move.l  d0,TICKC_CELL(a5)
                .endif
                LOOPHD  TICKC_CELL,TICKC_ONCEW
                move.b  #4,FX_SHAPE(a3)
                move.l  a4,FX_FIRST(a3)
                bra.w   .aimed

; The start of a counted source of two columns. The two columns are written as
; for a source with a marker. The place of the last row is then calculated
; from R, the current row and the first place, as for a counted source of one
; column.
.envaim:        moveq   #0,d5
                move.b  FX_TARGET(a3),d5
                sub.w   #14,d5                  ; the targets of several
                lsl.w   #3,d5                   ; registers begin at 14
                lea     ymxr_wide(pc),a2
                adda.w  d5,a2
                WSLOT   TWC_SEL1,TWC_PTR1,TWC_CELLS,FX_FIRST,0
                WSLOT   TWC_SEL2,TWC_PTR2,TWC_CELLS+CELL_STRIDE,FX_FIRST2,2
                tst.l   d0
                LOOPHD  TWC_CELLS,TWC_ONCEW
                move.w  4(sp),d4                ; R, under the two words
                sub.w   d3,d4                   ; the rows from the place on,
                subq.w  #1,d4                   ; past the place: the last
                add.w   TWC_PTR1+PLACE_LO(a5),d4 ; row's place
                move.w  d4,TWC_LASTP(a5)
                move.b  #5,FX_SHAPE(a3)
                move.l  (sp),2(sp)              ; the two words, over R
                addq.l  #2,sp
; The branch to the write of the vector. In a tune that syncs a voice, init
; aims it at ymxr_syncenv (sync.S, ymxr_syncaim).
ymxr_wenv       equ     *
                bra.w   .aimed
.cwideaim:      moveq   #0,d5
                move.b  FX_TARGET(a3),d5
                sub.w   #14,d5                  ; the targets of several
                lsl.w   #3,d5                   ; registers begin at 14
                lea     ymxr_wide(pc),a2
                adda.w  d5,a2
                WSLOT   TWCT_SEL1,TWCT_PTR1,TWCT_CELLS,FX_FIRST,0
                WSLOT   TWCT_SEL2,TWCT_PTR2,TWCT_CELLS+CELL_STRIDE,FX_FIRST2,2
                WSLOT   TWCT_SEL3,TWCT_PTR3,2*CELL_STRIDE+TWCT_CELLS,FX_FIRST3,4
                tst.l   d0
                LOOPHD  TWCT_CELLS,TWCT_ONCEW
                move.w  4(sp),d4                ; R, under the two words
                sub.w   d3,d4                   ; the rows from the place on,
                subq.w  #1,d4                   ; past the place: the last
                add.w   TWCT_PTR1+PLACE_LO(a5),d4 ; row's place
                move.w  d4,TWCT_LASTP(a5)
                move.b  #6,FX_SHAPE(a3)
                move.l  (sp),2(sp)              ; the two words, over R
                addq.l  #2,sp
                bra.w   .aimed
                .endif

                ENDPIECE several_1
; ymxr_rem: a row number modulo R (SPEC.md 1.8.4). d3 is the number and the
; result, d4 is R, and d5 a scratch register. It is in the block of the
; effects, because the start of an effect calls it.
;
; - A number below R needs one compare.
; - Otherwise one divu, if the quotient fits in a word. That is so if the
;   number is below R times 65,536, as it is for every place in a core that
;   reads its rows relative to the program counter.
; - If divu overflows, for a source of 65,536 rows or more, two divu: the high
;   word by R, and then the remainder with the low word.
; - If R does not fit in a word, R is doubled and then subtracted while it is
;   halved again. The doubling stops at bit 31, because for a number of 2^31
;   or more R would otherwise go past 32 bits, and become smaller than the
;   number again.
                PIECE   effects_8
ymxr_rem:       cmp.l   d4,d3
                bcs.s   .in
                cmp.l   #$FFFF,d4
                bhi.s   .long
                move.l  d3,d5
                divu    d4,d5
                bvc.s   .one
                move.l  d3,d5                   ; the quotient past a word
                clr.w   d5
                swap    d5
                divu    d4,d5
                move.w  d3,d5
                divu    d4,d5
.one:           clr.w   d5
                swap    d5                      ; the remainder
                move.l  d5,d3
.in:            rts
.long:          move.l  d4,d5                   ; R doubled while at or below
.up:            cmp.l   d3,d5                   ; the number
                bhi.s   .down
                add.l   d5,d5
                bcc.s   .up
                roxr.l  #1,d5                   ; the carry back as bit 31
.down:          cmp.l   d4,d5                   ; then halved back to R, and
                bcs.s   .in                     ; subtracted where it fits
                cmp.l   d5,d3
                bcs.s   .half
                sub.l   d5,d3
.half:          lsr.l   #1,d5
                bra.s   .down
                ENDPIECE effects_8
