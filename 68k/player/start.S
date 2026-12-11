; start.S - a start of a source: the offsets of the branches init aims in
; each effect, the reset of a place, the start of a source of several
; columns or of a counted one, and a row number modulo R.

; The start's dispatch: where the branch that leaves the general
; handler's path has its displacement, and where the two shapes with
; a separate handler lie relative to it. One macro lays out every effect and no
; timer's field is between the three, so one effect's distances are
; all four's, but for the starts of the two shapes, which a link leaves
; out of an effect that starts no source of their kind (doc/LINKER.md).
; Each distance here is measured within one piece of effect 0's frame
; code: a site or a target past the head is measured from the head's end
; and from the first byte of the piece it is in, and init adds the bytes
; from the head's end to that piece in the effect, which ymxr_resets
; lists an effect at the offsets RES_ below.
; An effect's record in ymxr_resets: the site of its place's reset, and
; the bytes from its head's end to the start of a source of one row, to
; the cut's piece, to the remap's, to the deferred start's and to the
; rest.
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

; The three branches a tune with a source of several columns aims
; elsewhere: the one that tells the shapes apart, the one that places a
; start whose running source has several columns, and the one that resets
; such a place. The first is a word displacement and the other two a
; byte's, and init writes the value the tune's sources need on every
; init.
;
; The first two are at one offset from an effect's head under every
; effect. The third does not: the rate's path to it runs through the
; blocks the shared control register and the select's shift add, so the
; table below names that site an effect.
WIDE_AT         equ     ymxr_tick0_wide-ymxr_tick0_over+2
; The displacement of the call of ymxr_widestart in the start of several
; columns, which init aims at ymxr_copywide in a tune that copies from
; frame (copy.S).
WIDEN_CALL      equ     ymxr_tick0_widen-ymxr_tick0_over+4
                .if     (ymxr_tick3_widen-ymxr_tick3_over+4)<>WIDEN_CALL
                .error  "effect 3 lays its start of several columns out apart from effect 0"
                .endif
; The distance of the read at the head of the paths of a row that sets a
; column of the effect, which init writes a bsr.w over in a tune that
; copies from frame (copy.S, ymxr_csome).
SOME_AT         equ     ymxr_tick0_some-ymxr_tick0_over
                .if     (ymxr_tick3_some-ymxr_tick3_over)<>SOME_AT
                .error  "effect 3 lays its head out apart from effect 0"
                .endif
WIDE_ONE        equ     ymxr_e_effect0_1-ymxr_tick0_wide-2      ; and the square's
WIDE_WIDEN      equ     ymxr_tick0_widen-ymxr_tick0_wide-2
RESET_DONE      equ     ymxr_tick0_done-ymxr_tick0_reset-2
; The three branches a tune that defers a start aims at the paths that
; read a pending one (4.8), each at one offset from an effect's head, and
; the displacements of both aims. A tune that maps a value aims the first
; and the second of them too, and a branch at the start (1.10).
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
; A tune of version 11 aims the start and the unset source at the paths
; that read the cut column first, and, where the tune maps a value, the
; head's branch on the set bits past the count at the or of the cut column
; (init.S).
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
; Remap exit for an unset mapping column: displacements to ordinary rate
; processing and _retune. The site is in the remap's piece, RES_MAP past
; the head's end; the rate is past the deferred start's piece, whose bytes
; init adds, and _retune is in that piece, which follows the remap's.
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
; For a tune of version 11 that defers a start, init aims the start and
; the stop at the path that reads the cut column before the arming.
SET_X           equ     ymxr_e_effect0_1-ymxr_tick0_set-2+ymxr_tick0_xcheck-ymxr_p_cut0_1       ; RES_CUT
                .if     (ymxr_e_effect3_1-ymxr_tick3_set-2+ymxr_tick3_xcheck-ymxr_p_cut3_1)<>SET_X
                .error  "effect 3 lays its deferred start of version 11 out apart from effect 0"
                .endif
                .endif
                .endif
RESET_WIDE      equ     ymxr_tick0_wrow-ymxr_tick0_reset-2
                .if     YMXR_MAP
RESET_X         equ     ymxr_tick0_xrow-ymxr_tick0_reset-2
; Init branch bytes for the larger effect record used with lookup
; support.
                .if     (((RESET_DONE+128)|(RESET_WIDE+128)|(RESET_X+128))&$FFFFFF00)<>0
                .error  "a branch init writes is past a byte's displacement"
                .endif
                .if     (ymxr_tick3_xrow-ymxr_tick3_reset-2)<>RESET_X
                .error  "effect 3 lays its reset of a cut out apart from effect 0"
                .endif
                .endif

; One column of a start of a source of several columns: the register the
; map names for the slot, the column's loop cell, its place at row 0, and
; the row that place is at.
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

; The place's reset on a handler of several columns (SPEC.md 1.9): a
; place a column, out of the places at row 0 the start wrote into the
; effect's record. d3 the effect.
;
; The places are behind level 7: a tick between two of them reads one
; column at the row the reset names and another at the row it left.
; A place into the instruction that reads a column: the row's address, or
; its displacement from that instruction under YMXR_PCREL. a3 the
; effect's record, a5 the handler, d0 scratch.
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

; The last row's place of a counted handler at row 0, row R - 1 past its
; first place, at TICK_PTR in every kind: the place's word and R - 1, in
; d0. a3 the effect's record, a5 the handler.
                .macro  WLAST
                move.w  TICK_PTR+PLACE_LO(a5),d0
                add.w   FX_ROWS+2(a3),d0
                subq.w  #1,d0
                .endm

                PIECE   several_1
                .if     YMXR_BUFFERED
                .if     YMXR_MAP=0
; The buffered player's place's reset on a handler of several columns:
; the same writes as below, appended to the frame's code (emits.S), and
; the running handler out of the shape the last start left (buffer.S,
; ymxr_bshapes); with the lookup, buffer.S has the reset. d3 the effect;
; d0 to d5, a3 and a5 clobbered.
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

; The buffered player's start of a source of several columns: the call
; of the writer of these handlers (buffer.S, ymxr_pw) and the values of
; ymxr_widestart below after it, appended to the frame's code, which
; reads the row the place is at at play. The registers on entry and
; return are those of ymxr_widestart, and a2 is kept.
ymxr_widestart:
                addq.l  #1,d0                   ; -1: a source of one row, at
                beq.w   .one                    ; any columns
                movem.l d6/a2,-(sp)             ; the effect, and the slot
                move.w  d4,d6
                mulu    #FX_SIZE,d4
                lea     WS_FX(a0),a3
                adda.w  d4,a3                   ; the effect's record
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
                movem.l d1/d4,-(sp)
                move.w  d6,d4
                move.l  FX_ROWS(a3),d1
                bsr.w   ymxr_eat                ; the row, d3 at play
                movem.l (sp)+,d1/d4
                .if     YMXR_MAP
                sf      FX_BLOOK(a3)            ; the model: the identity's
                move.b  FX_TARGET(a3),FX_BSEL(a3)   ; handler, its first
                cmp.w   #1,d4                   ; register the target, or the
                beq.s   .bsel                   ; first of the target's row of
                moveq   #0,d5                   ; the map (SPEC.md 2.1)
                move.b  FX_TARGET(a3),d5
                lsl.w   #3,d5
                lea     ymxr_wide-(14*8)(pc),a2
                move.b  (a2,d5.w),FX_BSEL(a3)
.bsel:
                .endif
                move.l  a5,(a6)+                ; the handler
                cmp.w   #1,d4                   ; a source whose column fills
                beq.w   .countedaim             ; its byte
                cmp.w   #4,d4                   ; a counted source of two
                beq.w   .envaim                 ; columns
                cmp.w   #5,d4
                beq.w   .cwideaim
                moveq   #0,d5
                move.b  FX_TARGET(a3),d5
                sub.w   #14,d5                  ; the targets of several
                lsl.w   #3,d5                   ; registers begin at 14
                lea     ymxr_wide(pc),a2
                adda.w  d5,a2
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
; The last row's place does not depend on the row the place is at: R - 1
; past the place at row 0.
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
.envaim:        moveq   #0,d5
                move.b  FX_TARGET(a3),d5
                sub.w   #14,d5                  ; the targets of several
                lsl.w   #3,d5                   ; registers begin at 14
                lea     ymxr_wide(pc),a2
                adda.w  d5,a2
                move.l  #(TWC_CELLS<<16)|((-2*BW_BLOCK)&$FFFF),(a6)+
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
.cwideaim:      moveq   #0,d5
                move.b  FX_TARGET(a3),d5
                sub.w   #14,d5                  ; the targets of several
                lsl.w   #3,d5                   ; registers begin at 14
                lea     ymxr_wide(pc),a2
                adda.w  d5,a2
                move.l  #(TWCT_CELLS<<16)|((-3*BW_BLOCK)&$FFFF),(a6)+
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

; Every handler of several columns has a column's register and place
; BW_COL bytes after the column before it (buffer.S, ymxr_pw). The
; equate follows the handlers' offsets: here, and with the lookup in
; lookup_checks.S.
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
; Place reset for counted or multi-column handlers. Use the running
; kind's offsets for identity or lookup instances (SPEC.md 1.9). d3 is
; the effect; clobbers d0 to d5, a3 and a5.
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

; The start of a source of several columns, which every effect reaches:
; the handler its columns pick, and a register, a place and a loop cell a
; column written into it. d4 the effect, d0 the source's cell as init
; tagged it, d1 the source's number times eight, d2 the row's control
; byte, a4 the source's first row. a5 the new handler, and Z where the
; source is one row, which the general handler's shape runs.
;
; The writes are behind level 7, as the general handler's three do: a
; tick between a select and a place writes one column's row to another
; column's register, and one between two places reads two rows. The
; window opens before the read of the place the row does not reset, since
; a tick between the read and the writes steps it (SPEC.md 1.8.4), and
; closes once the vector is aimed at the new handler: a tick due inside
; the window fires where it closes and runs the new handler from the
; place read. The installer aims an armed start's vector (4.8).
ymxr_widestart:
                addq.l  #1,d0                   ; -1: a source of one row, at
                beq.w   .one                    ; any columns
                move.l  d6,-(sp)                ; the effect, kept while the
                move.w  d4,d6                   ; handlers are resolved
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
; The handler of the kind a5's table names, which the start of a target
; of a sync enters with its registers set as here (sync.S).
ymxr_wstart_handler equ *
.handler:       move.w  d6,d0                   ; this effect's handler, out
                add.w   d0,d0                   ; of the kind's table
                adda.w  (a5,d0.w),a5
                move.l  d5,d0                   ; the loop cell
; R, which a pending start and a place's reset read; then level 7 from the
; place's read to the vector's write.
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)           ; a deferred start: the bank and
                beq.s   .running                ; the row the arming chose (4.8)
                adda.w  FX_ABANK-ARMOFF(a3),a5
                move.l  FX_APLACE-ARMOFF(a3),d3
                bra.w   .at
                .endif
; The row the place is at, off the running handler through the vector
; where the row does not reset the place, modulo R of this source (SPEC.md
; 1.8.4): every handler that steps a place keeps it at one offset, a
; square in bit 7 of its immediate, and a source of one row is at row 0.
.running:       moveq   #0,d3
                btst    #5,d2
                bne.w   .at
                lea     ymxr_timers(pc),a2
                move.w  d6,d5
                lsl.w   #3,d5
                movea.w (a2,d5.w),a2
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
.square:        tst.b   SQ_VAL(a2)
                bpl.w   .at
                moveq   #1,d3
.mod:           move.l  d4,-(sp)
                move.l  DT_ROWS-DT_PAYLOAD(a4),d4
                bsr.w   ymxr_rem
                move.l  (sp)+,d4
; A register, a place and a loop cell a column, out of the target's row
; of the map.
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
; The vector, at level 7: a tick due in the window fires once it points
; at the new handler.
ymxr_waimed     equ     *
.aimed:
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)           ; an armed start (4.8)
                bne.s   .level
                .endif
                lea     ymxr_timers(pc),a2
                lsl.w   #3,d6                   ; the effect's, eight bytes a
                movea.w (a2,d6.w),a2            ; timer
                move.l  a5,(a2)
.level:         move.w  (sp)+,sr
                lea     YM_SELECT.w,a2          ; the chip's select register,
                move.l  (sp)+,d6                ; which the frame reads it in
                moveq   #1,d0                   ; a source of several columns:
.one:           rts                             ; Z where it is one row

; A start of a source whose one column fills its byte: the counted
; handler aimed at its rows, and its last row's place R less 1 less the
; place's row past the place, R the rows init resolved beside the
; source's loop cell.
.counted:       addq.l  #1,d0                   ; the tag of a counted source
                bne.s   .env                    ; of several columns
                moveq   #1,d4                   ; the shape this start leaves
                lea     ymxr_at_counted(pc),a5
                bra.w   .handler

; A counted source of two columns, which `setEnvelope` runs (SPEC.md
; 2.1.3): R waits on the stack until the slots are written, since the
; stride is read into the register that indexes the source's place in the
; workspace.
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

; A start of a counted source of two columns: the two slots of the target
; as the marked shape writes them, and the counter and its reload as the
; counted handler of one column reads them. The rows of a pass through
; the loop are R less the row the cell is at, which the first row and
; the cell give.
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
                move.w  2(sp),d4                ; R, under the level pushed
                sub.w   d3,d4                   ; the rows from the place on,
                subq.w  #1,d4                   ; past the place: the last
                add.w   TWC_PTR1+PLACE_LO(a5),d4 ; row's place
                move.w  d4,TWC_LASTP(a5)
                move.b  #5,FX_SHAPE(a3)
                move.w  (sp)+,(sp)              ; the level pushed, over R
; The branch to the vector's write, which init aims at ymxr_syncenv for a
; tune that syncs a voice (sync.S, ymxr_syncaim).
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
                move.w  2(sp),d4                ; R, under the level pushed
                sub.w   d3,d4                   ; the rows from the place on,
                subq.w  #1,d4                   ; past the place: the last
                add.w   TWCT_PTR1+PLACE_LO(a5),d4 ; row's place
                move.w  d4,TWCT_LASTP(a5)
                move.b  #6,FX_SHAPE(a3)
                move.w  (sp)+,(sp)              ; the level pushed, over R
                bra.w   .aimed
                .endif

                ENDPIECE several_1
; A row number modulo R (SPEC.md 1.8.4): d3 the number, d4 R; d5
; scratch. A number below R is one compare. At R or above, one divu: its
; quotient fits a word where the number is below R times 65,536, which
; every place of a core reading a row through the program counter is,
; and where divu overflows, a source of 65,536 rows or more, two divu, the
; high word over R and then its remainder above the low word; where R
; itself is past a word, subtractions of R shifted. The shifts stop at
; bit 31: a number of 2^31 or more would otherwise double R past 32 bits
; and back below the number. A piece of the block of the effects, since an
; effect's start calls it.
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
