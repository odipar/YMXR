; copy.S - copy from frame (SPEC.md 3.1.7): the frame values, the start of
; copy from frame on a target, and the work of init for a tune that uses it.
; play.S has the register steps of a frame for such a tune.
;
; YMXR.S includes this file in a core with the lookup, which reads tunes of
; version 12. All of it is in the block `copy`, which is linked if a tune
; copies from frame (doc/LINKER.md). Init writes the branches to this code
; only for such a tune, so for every other tune the frame and the starts stay
; the same.

                PIECE   copy_4
; The frame value of each register, R0 to R13, FV_STRIDE bytes apart. It is
; the last value that the frame wrote to the register, masked to its width.
; That of R7 includes the port bits (1.4.2). The byte after it is the number
; of the register.
;
; Copy from frame is played as a source of one row that repeats, with the
; frame value as the column of a register. A counted handler plays it. Its
; place, the row to which it repeats and its last row are all that value. The
; value therefore does not need a marker, and a mapping can use it as the key
; without a change (2.1.5).
;
; Before each frame value is a header, as for the source of one column (DTX,
; SPEC.md 1): R 1, C 1 and RR 0. A start, a cut change and a deferred start
; read it in the same way as that of a table. Init sets the values from
; ymxr_fv0 before the first frame.
                .macro  FVROW   rn
                dc.b    0,\rn                   ; the frame value, its register
                dc.l    1                       ; R, C and RR of the next
                dc.w    1
                dc.l    0
                dc.w    0
                .endm
                .even
                dc.w    0
                dc.l    1                       ; R, C and RR of R0's
                dc.w    1
                dc.l    0
                dc.w    0
ymxr_fv:        FVROW   0
                FVROW   1
                FVROW   2
                FVROW   3
                FVROW   4
                FVROW   5
                FVROW   6
                FVROW   7
                FVROW   8
                FVROW   9
                FVROW   10
                FVROW   11
                FVROW   12
                FVROW   13
ymxr_fvend:
                .if     (ymxr_fvend-ymxr_fv)<>(14*FV_STRIDE)
                .error  "ymxr_fv: a frame value is FV_STRIDE bytes from the next"
                .endif
ymxr_fv0:       dc.b    $00,$00,$00,$00,$00,$00,$00,$C0,$00,$00,$00,$00,$00,$00
                .even
; The registers that the ticks of copy from frame write, one bit each, as they
; were found when the frame last read the records of the effects (play.S,
; ymxr_cregs).
ymxr_cmask:     dc.w    0

; In a tune that copies from frame, a row that sets a column of an effect
; calls the stub of that effect here. Init writes the call, a bsr.w, over the
; read of the control column with which that code begins (EFFECT, _some). It
; has first copied that read to the end of the stub.
;
; Such a row can start, stop or change the handler of the effect. The stub
; therefore marks the frame, so that it reads the records of the effects again
; (play.S, ymxr_cregs). If the vector is aimed at the handler of copy from
; frame of this effect (ymxr_cxon), the stub first aims it back at the handler
; in the record. A start, a stop, a deferred start and a reset of the place
; all reach that handler through the vector.
;
; Effect 3 is first, as in ymxr_overs, and each stub has its vector.
; CSOME_READ is the offset of the read.
                .macro  CSOME   i,vector
                st      WS_CDIRTY(a0)
                btst    #\i,ymxr_xon(pc)
                beq.s   .k\~
                move.l  4*\i+ymxr_xback(pc),\vector.w
                move.l  a2,-(sp)
                lea     ymxr_xon(pc),a2
                bclr    #\i,(a2)
                movea.l (sp)+,a2
.k\~:           move.b  $7FFF(a1),d2
                rts
                .endm
ymxr_csome:     CSOME   3,$114
ymxr_csome2:    CSOME   2,$120
                CSOME   1,$110
                CSOME   0,$134
ymxr_csomeend:
CSOME_SIZE      equ     ymxr_csome2-ymxr_csome
CSOME_READ      equ     ymxr_csome2-ymxr_csome-6
; The variables of ymxr_cxon:
;
; - ymxr_xback: for each effect, the handler from its record, while the vector
;   is aimed at the handler of copy from frame
; - ymxr_cptr: for each register, where the frame also writes its value
;   (columns.S, CPUT). This is the immediate in the handler of copy from frame
;   that was last used for the register, or ymxr_cspare
; - ymxr_cown: for each register, the owner: the effect of that handler plus
;   1, or 0
; - ymxr_xon: a bit for each effect whose vector is aimed at the handler of
;   copy from frame
; - ymxr_xnew: a bit for each effect that a later frame still has to test. Bit
;   7 is set in the frame that read the records
ymxr_xback:     dc.l    0,0,0,0
ymxr_cptr:
                .rept   14
                dc.l    0
                .endr
ymxr_cown:      dc.b    0,0,0,0,0,0,0,0,0,0,0,0,0,0
ymxr_xon:       dc.b    0
ymxr_xnew:      dc.b    0
ymxr_cspare:    dc.w    0

; For each target of several registers, from target 14, which column of copy
; from frame goes to which register, in the order of ymxr_wide. The two are
; the same number, since the columns are the registers, FV_STRIDE bytes apart.
; Each target has eight bytes, with two for each column.
ymxr_wcopy:     dc.b    0,0,  1,1,  0,0,  0,0   ; 14 setToneA:     R0 R1
                dc.b    2,2,  3,3,  0,0,  0,0   ; 15 setToneB:     R2 R3
                dc.b    4,4,  5,5,  0,0,  0,0   ; 16 setToneC:     R4 R5
                dc.b    0,0,  8,8,  1,1,  0,0   ; 17 setVoiceA:    R0 R1 R8
                dc.b    2,2,  9,9,  3,3,  0,0   ; 18 setVoiceB:    R2 R3 R9
                dc.b    4,4, 10,10, 5,5,  0,0   ; 19 setVoiceC:    R4 R5 R10
                dc.b   11,11, 12,12, 0,0, 0,0   ; 20 setEnvelope:  R11 R12
                dc.b   11,11, 12,12, 13,13, 0,0 ; 21 setBuzzer:    R11 R12 R13
                dc.b    8,8,  6,6,  0,0,  0,0   ; 22 setNoiseA:    R6 R8
                dc.b    9,9,  6,6,  0,0,  0,0   ; 23 setNoiseB:    R6 R9
                dc.b   10,10, 6,6,  0,0,  0,0   ; 24 setNoiseC:    R6 R10

; A start that is not for a source of one column, in a tune that copies from
; frame. If the tag is that of copy from frame, -8, which the start passes as
; -7, this starts copy from frame. For every other tag it continues with the
; start for several columns.
;
; Init aims each call of ymxr_widestart at this routine in such a tune, both
; those of the effects and that of a deferred start. The buffered player has
; its versions of this routine, ymxr_csome, ymxr_copystart and ymxr_cxon in
; buffer.S.
                .if     YMXR_CODED=0
ymxr_copywide:  cmp.l   #-7,d0
                beq.s   ymxr_copystart
                bra.w   ymxr_widestart

; ymxr_copystart: starts copy from frame on effect d4 (SPEC.md 3.1.7, 5.1). It
; sets the counted handler for the number of columns of the current target,
; with each column at its frame value. The source has one row, which repeats.
;
; It gets and returns the same as ymxr_widestart: a3 is the record, or its
; mirror for a deferred start (4.8), a5 is the handler, and NZ is set, as for a
; source of several columns. d0, d1, d3 to d5, a2 and a4 are clobbered.
ymxr_copystart:
                move.l  d6,-(sp)                ; the effect, kept while the
                move.l  d4,d6                   ; handler is resolved
                mulu    #FX_SIZE,d4
                lea     WS_FX(a0),a3
                adda.w  d4,a3                   ; the effect's record
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)           ; a deferred start is armed in
                beq.s   .rec                    ; the record's mirror (4.8)
                lea     ARMOFF(a3),a3
                .endif
.rec:           moveq   #1,d0
                move.l  d0,FX_ROWS(a3)          ; R, one row
                lea     ymxr_fv(pc),a4          ; row 0 of the column of each
                move.l  a4,d0                   ; register, the loop cell
                moveq   #FV_STRIDE,d1           ; a column a frame value apart
                moveq   #0,d5
                move.b  FX_TARGET(a3),d5
                cmp.w   #14,d5
                bcc.w   .wide
; A target of one register. The place, the row to which it repeats and the
; last row are all the frame value of that register.
                move.w  d5,d4
                mulu    #FV_STRIDE,d4
                adda.w  d4,a4
                move.l  a4,d0
                lea     ymxr_at_counted(pc),a5
                bsr.w   .instance
                move.l  d3,-(sp)                ; for UNMASKP
                move.b  d5,TICKC_SEL(a5)
                .if     YMXR_PCREL
                move.l  a4,d1
                sub.l   a5,d1
                sub.l   #TICKC_PTR,d1
                move.w  d1,TICKC_PTR(a5)
                move.w  d1,TICKC_CELL(a5)
                move.w  d1,TICKC_LASTP(a5)
                .else
                move.l  a4,TICKC_PTR(a5)
                move.l  a4,TICKC_CELL(a5)
                move.w  a4,TICKC_LASTP(a5)
                .endif
                move.w  #LOOPW,TICKC_LAST(a5)   ; the one row repeats
                move.b  #4,FX_SHAPE(a3)
                move.l  a4,FX_FIRST(a3)
                bra.w   .aimed
; A target of several registers. Each column is at the frame value of its
; register, in the order of the table above.
.wide:          move.w  d5,d4
                sub.w   #14,d4
                lsl.w   #3,d4
                lea     ymxr_wcopy(pc),a2
                adda.w  d4,a2
                cmp.b   #20,d5                  ; setEnvelope: two registers
                beq.w   .two
                cmp.b   #17,d5
                bcs.w   .two
                cmp.b   #21,d5
                bhi.w   .two
                lea     ymxr_at_countedthree(pc),a5 ; setVoice and setBuzzer
                bsr.w   .instance
                move.l  d3,-(sp)                ; for UNMASKP
                moveq   #0,d3                   ; the place, row 0
                WSLOT   TWCT_SEL1,TWCT_PTR1,TWCT_CELLS,FX_FIRST,0
                WSLOT   TWCT_SEL2,TWCT_PTR2,TWCT_CELLS+CELL_STRIDE,FX_FIRST2,2
                WSLOT   TWCT_SEL3,TWCT_PTR3,2*CELL_STRIDE+TWCT_CELLS,FX_FIRST3,4
                move.w  TWCT_PTR1+PLACE_LO(a5),TWCT_LASTP(a5) ; one row,
                move.w  #LOOPW,TWCT_LAST(a5)    ; repeating
                move.b  #6,FX_SHAPE(a3)
                bra.w   .aimed
.two:           lea     ymxr_at_envelope(pc),a5 ; setTone, setNoise and
; The counted handler of two columns, for the kind that is in the table at a5.
; Copy from frame on a sync target enters here with the same registers
; (sync.S).
ymxr_copy_twoat equ *
                bsr.w   .instance               ; setEnvelope
                move.l  d3,-(sp)
                moveq   #0,d3                   ; the place, row 0
                WSLOT   TWC_SEL1,TWC_PTR1,TWC_CELLS,FX_FIRST,0
                WSLOT   TWC_SEL2,TWC_PTR2,TWC_CELLS+CELL_STRIDE,FX_FIRST2,2
                move.w  TWC_PTR1+PLACE_LO(a5),TWC_LASTP(a5) ; one row,
                move.w  #LOOPW,TWC_LAST(a5)     ; repeating
                move.b  #5,FX_SHAPE(a3)
; The vector is written with the timer masked, as in ymxr_widestart.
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
                moveq   #1,d0                   ; NZ: several columns' return
                rts
                .if     YMXR_DEFER
.armed:         addq.l  #4,sp
                bra.s   .out
                .endif
; .instance: returns in a5 the handler of this effect for the kind of the
; table at a5, and masks its timer (effect.S, MASK). d3 is then the two words
; for UNMASKP. For a deferred start it is the handler in the other bank, and
; the timer is not masked. d4 is clobbered.
.instance:      move.w  d6,d4
                add.w   d4,d4
                adda.w  (a5,d4.w),a5
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)
                beq.s   .bank
                adda.w  FX_ABANK-ARMOFF(a3),a5
                rts
.bank:
                .endif
                move.l  a2,d4                   ; the map's row, kept
                swap    d3
                movea.w d3,a2                   ; the mask register
                swap    d3
                swap    d5                      ; the target, kept
                MASK    d3,(a2),d5
                swap    d5
                movea.l d4,a2
                rts
                .endif

; A start with a mapping, in a tune that copies from frame (3.1.7, 2.1.5).
; Init aims each call of ymxr_lstart here, both those of the effects and those
; of a deferred start. Any other source continues with ymxr_lstart.
;
; Copy from frame starts on the counted lookup handler for the columns of its
; target, through ymxr_lkind like other sources. For one register, the frame
; value is both the first row and the row to which it repeats. For several
; registers there is a column for each, FV_STRIDE bytes apart. While
; ymxr_lkind runs, ymxr_wcopy is then used instead of ymxr_wide to find the
; register of each column.
;
; The registers and the result are those of ymxr_lstart. a1 and a2 are kept
; while the table is replaced.
ymxr_copylook:  move.w  d3,d0
                lsl.w   #3,d0
                cmp.l   #-8,WS_SOURCES-4(a0,d0.w)   ; copy from frame's tag
                bne.w   ymxr_lstart
                moveq   #0,d3
                move.b  FX_TARGET(a3),d3        ; the target
                lea     ymxr_copykinds(pc),a4
                moveq   #0,d0
                move.b  (a4,d3.w),d0            ; the kind of its handler
                lea     ymxr_fv(pc),a4          ; row 0 of each register
                cmp.w   #14,d3
                bcc.s   .wide
                mulu    #FV_STRIDE,d3
                adda.w  d3,a4                   ; the register's frame value
                move.w  d0,d5
                move.l  a4,d0                   ; its loop cell
                bra.w   ymxr_lkind
.wide:          move.w  d0,d5
                move.l  a4,d0                   ; column 0's loop cell
                swap    d1
                move.w  #FV_STRIDE,d1           ; the stride, the high word
                swap    d1
                movem.l a1-a2,-(sp)
                .if     YMXR_CODED           ; the registers, then the
                lea     ymxr_wcopy-(14*8)(pc),a2        ; map past the reach
                lea     ymxr_lwmap+2-ymxr_wcopy+(14*8)(a2),a1   ; of pc
                .else
                lea     ymxr_lwmap+2(pc),a1     ; the map, the registers
                lea     ymxr_wcopy-(14*8)(pc),a2
                .endif
                move.l  a2,d3
                sub.l   a1,d3
                move.w  d3,(a1)
                movem.l (sp)+,a1-a2
                bsr.w   ymxr_lkind
                movem.l a1-a2,-(sp)
                .if     YMXR_CODED           ; and ymxr_wide again
                lea     ymxr_wide-(14*8)(pc),a2
                lea     ymxr_lwmap+2-ymxr_wide+(14*8)(a2),a1
                .else
                lea     ymxr_lwmap+2(pc),a1     ; and ymxr_wide again
                lea     ymxr_wide-(14*8)(pc),a2
                .endif
                move.l  a2,d3
                sub.l   a1,d3
                move.w  d3,(a1)
                movem.l (sp)+,a1-a2
                rts

; The kind of the counted lookup handler for copy from frame on each target, 0
; to 24, with the numbers of ymxr_lstart: 1 for one register, 6 for the tones
; and setEnvelope, 7 for the noises, 8 for setBuzzer, and 9 for the voices.
ymxr_copykinds: dc.b    1,1,1,1,1,1,1,1,1,1,1,1,1,1
                dc.b    6,6,6,9,9,9,6,8,7,7,7
                .even

; Where the call of ymxr_lstart is for each effect, beginning with effect 3,
; as in ymxr_overs. These are offsets from ymxr_frame.
ymxr_lcalls:    dc.w    ymxr_tick3_lcall-ymxr_frame+2,ymxr_tick2_lcall-ymxr_frame+2
                dc.w    ymxr_tick1_lcall-ymxr_frame+2,ymxr_tick0_lcall-ymxr_frame+2

; ymxr_copyinit: the work of init in a core with the block `copy`, after the
; sources are resolved (4.1). It runs for every tune. A set uses one loaded
; copy of the player for all of its subtunes, so what an earlier tune has
; changed must be set again.
;
; For every tune:
;
; - The first read of each effect for a row that sets its columns is written
;   back, because ymxr_copysites may have put a branch there. Init then patches
;   these reads as usual. It needs the original opcode for that (ymxr_col). In
;   the buffered player the first instruction of ymxr_regs is written back as
;   well. In the plain one it is a read into d1, which ymxr_col writes over a
;   branch without that.
; - The frame values are set to those of ymxr_fv0.
; - The calls of ymxr_widestart are aimed at that routine again: that of each
;   linked effect, and that of a deferred start.
; - With the deferred start, in the buffered player, each handler of copy from
;   frame gets the address of the pass count of its effect (ticks.S, PASSEND).
;   If the effect counts its passes (init.S, ymxr_counts), it also gets the
;   add. Otherwise it gets a bra.s past it.
;
; For a tune that copies from frame:
;
; - Copy from frame becomes source S, after the tables. Its first row is that
;   of the frame values, and its tag is -8.
; - Bit 2 of d5 is set, for a source with a tag, so that each effect keeps the
;   test of the shapes at a start.
; - The calls above are aimed at the routines in this file.
;
; a6 is the workspace, and d5 has the bits of the shapes. Every other register
; is kept.
ymxr_copyinit:  movem.l d0-d4/a1-a4,-(sp)
                lea     ymxr_xback(pc),a1
                moveq   #4-1,d0
.xb:            clr.l   (a1)+
                dbra    d0,.xb
                lea     ymxr_cspare(pc),a2      ; ymxr_cptr follows
                moveq   #14-1,d0
.cp:            move.l  a2,(a1)+
                dbra    d0,.cp
                moveq   #4-1,d0                 ; the owners, the aimed and
.cl:            clr.l   (a1)+                   ; those to test
                dbra    d0,.cl
                .if     YMXR_CODED&YMXR_DEFER
                lea     ymxr_cx0_pass+2(pc),a1  ; in each handler, the
                moveq   #0,d1                   ; address of its effect's
.np:            move.w  d1,d0                   ; pass count
                bsr.w   ymxr_npass
                move.l  a3,(a1)
                move.w  #CX_PADDW,-2(a1)        ; and the add where the
                move.w  d1,d0                   ; effect counts its passes,
                bsr.w   ymxr_counts             ; or a bra.s past it
                bne.s   .npcount
                move.w  #CX_PSKIP,-2(a1)
.npcount:       lea     CX_SIZE(a1),a1
                addq.w  #1,d1
                cmp.w   #4,d1
                bne.s   .np
                .endif
                .if     YMXR_CODED
                lea     ymxr_regs(pc),a1
                move.l  #$47EA0000|BS_WORDS,(a1) ; lea BS_WORDS(a2),a3
                .endif
                .if     YMXR_ROWS
                lea     ymxr_regs(pc),a1
                move.l  #$22680000|WS_ROWAT,(a1) ; movea.l WS_ROWAT(a0),a1
                .endif
                lea     ymxr_fv(pc),a3
                lea     ymxr_fv0(pc),a4
                moveq   #14-1,d0
.fv:            move.b  (a4)+,(a3)
                lea     FV_STRIDE(a3),a3
                dbra    d0,.fv
                lea     ymxr_widestart(pc),a3
                btst    #7,WS_EFFECTS(a6)       ; copy from frame (3.1.7)
                beq.s   .aim
                .if     YMXR_CODED           ; the buffered player's
                lea     ymxr_bcopywide-ymxr_widestart(a3),a3    ; (buffer.S),
                .else                           ; past the reach of pc
                lea     ymxr_copywide(pc),a3
                .endif
                movea.l WS_TUNE(a6),a1          ; source S: the bound tune
                moveq   #0,d0                   ; counts the tables
                move.b  TF_SOURCES(a1),d0
                lsl.w   #3,d0
                lea     WS_SOURCES(a6),a4
                lea     ymxr_fv(pc),a2
                move.l  a2,(a4,d0.w)
                moveq   #-8,d1
                move.l  d1,4(a4,d0.w)
                bset    #2,d5
; The call of each linked effect, at a fixed distance from its head.
.aim:           lea     ymxr_frame(pc),a4
                lea     ymxr_overs(pc),a2
                moveq   #3,d2
.each:          move.w  (a2)+,d4
                btst    d2,ymxr_k_effect+1(pc)
                beq.s   .next
                lea     (a4,d4.w),a1            ; the effect's head
                move.w  #$1429,SOME_AT(a1)      ; move.b d16(a1),d2
                lea     WIDEN_CALL(a1),a1
                move.l  a3,d1
                sub.l   a1,d1
                move.w  d1,(a1)
.next:          dbra    d2,.each
                .if     YMXR_DEFER
                lea     ymxr_arm_wide+2(pc),a1  ; the arming's (deferred.S)
                move.l  a3,d1
                sub.l   a1,d1
                move.w  d1,(a1)
                .endif
; The calls of ymxr_lstart, aimed at ymxr_copylook or back: that of each
; effect with a remap that is linked, and the two of a deferred start.
                lea     ymxr_lstart(pc),a3
                btst    #7,WS_EFFECTS(a6)
                beq.s   .look
                lea     ymxr_copylook(pc),a3
.look:          lea     ymxr_lcalls(pc),a2
                moveq   #3,d2
.leach:         move.w  (a2)+,d4
                btst    d2,ymxr_k_map+1(pc)
                beq.s   .lnext
                lea     (a4,d4.w),a1
                move.l  a3,d1
                sub.l   a1,d1
                move.w  d1,(a1)
.lnext:         dbra    d2,.leach
                .if     YMXR_DEFER
                lea     ymxr_arm_look1+2(pc),a1
                move.l  a3,d1
                sub.l   a1,d1
                move.w  d1,(a1)
                lea     ymxr_arm_look2+2(pc),a1
                move.l  a3,d1
                sub.l   a1,d1
                move.w  d1,(a1)
                .endif
                movem.l (sp)+,d0-d4/a1-a4
                rts

; The handler of copy from frame without a mapping, \name. ymxr_cxon aims the
; vector at it. It has three writes of a register and its frame value. Each is
; a move.l in which the frame writes the immediate. A tick enters at the first
; write for three columns, at the second for two, and at the third for one. It
; therefore does not read a place or a row to return to.
;
; With the raster monitor, each entry first changes the colour, and the cycles
; of that come before it.
                .macro  CXH     name,eoi,eoir,colour
                .if     YMXR_PERF
\{name}_e3:     MARK    \colour
                bra.s   \{name}_w3
\{name}_e2:     MARK    \colour
                bra.s   \{name}_w2
\{name}_e1:     MARK    \colour
                bra.s   \{name}_w1
                .endif
\{name}_w3:     move.l  #$08000000,YM_SELECT.w  ; +2: the register, +4: the value
\{name}_w2:     move.l  #$08000000,YM_SELECT.w
\{name}_w1:     move.l  #$08000000,YM_SELECT.w
                .if     YMXR_CODED&YMXR_DEFER
; Each tick ends a pass, as in the counted handler, and adds 1 to the pass
; count of the effect (ticks.S, PASSEND). This is before the interrupt level
; is lowered. Init writes the address of the count. It also writes the first
; word: that of the add if the effect counts its passes (CX_PADDW; init.S,
; ymxr_counts), and otherwise a bra.s past it (CX_PSKIP).
\{name}_pass:   addq.b  #1,($12345678).l        ; +2 the pass count's address
\{name}_peoi:
                .endif
                DROP    \{name}_sr
                UNMARK  \colour
                .if     YMXR_AEOI=0
                move.b  #\eoi,\eoir.w
                .endif
                RETURN  \{name}_x1
                .endm
ymxr_cx0:       CXH     ymxr_cx0,$DF,$FFFFFA0F,PERF_FX0
ymxr_cx1:       CXH     ymxr_cx1,$EF,$FFFFFA11,PERF_FX1
ymxr_cx2:       CXH     ymxr_cx2,$FE,$FFFFFA0F,PERF_FX2
ymxr_cx3:       CXH     ymxr_cx3,$DF,$FFFFFA11,PERF_FX3
CX_SIZE         equ     ymxr_cx1-ymxr_cx0
CX_W3           equ     ymxr_cx0_w3-ymxr_cx0
CX_SR           equ     ymxr_cx0_sr-ymxr_cx0          ; the end
                .if     YMXR_CODED&YMXR_DEFER
; The two words that init can write at the start of that add: the first word
; of addq.b #1,(xxx).l, for an effect that counts its passes, and a bra.s past
; the add for another.
CX_PADDW        equ     $5239
CX_PSKIP        equ     $6000|(ymxr_cx0_peoi-ymxr_cx0_pass-2)
                .endif
                .if     YMXR_PERF
CX_E3           equ     ymxr_cx0_e3-ymxr_cx0
CX_ESTEP        equ     ymxr_cx0_e2-ymxr_cx0_e3
                .endif

; ymxr_cxon: aims the vector of an effect at its handler of copy from frame,
; if that is possible. A frame that reads the records of the effects marks all
; four for this test (play.S, ymxr_cread). Each later frame that does not read
; the records tests one effect, beginning with effect 3. A start therefore
; does not cost more.
;
; The handler is used if all of these are true:
;
; - The effect runs copy from frame without a mapping, on a counted handler of
;   one to three columns.
; - Its timer is running, and no start is deferred.
; - In a tune that syncs a voice or has a sync target, the handler does not
;   write R0 to R5. There the sync replaces the frame values of R0 to R5 by
;   those of the row, from ymxr_sfv (sync.S). It does not write them into a
;   handler.
; - None of its registers is written by such a handler of another effect.
;
; For each column, the register and the frame value are written into the
; handler. The address of that value goes in ymxr_cptr, and the effect becomes
; the owner of the register in ymxr_cown. If that place in the handler was the
; one of another register, that register gets ymxr_cspare and no owner, so the
; frame does not write its value there. The handler from the record is saved
; in ymxr_xback, and the vector is written last. The register of a frame value
; is the byte after it (FVROW).
;
; a0 is the workspace; d0 to d5 and a1 to a5 are clobbered.
ymxr_cxon:      move.b  ymxr_xnew(pc),d0        ; the effects to test
                bne.s   .some
                rts
.some:          lea     ymxr_xnew(pc),a5
                bclr    #7,(a5)                 ; set where the frame read
                beq.s   .test                   ; the records
                rts
.test:          moveq   #3,d4
.find:          btst    d4,d0
                dbne    d4,.find
                bclr    d4,(a5)
                move.b  ymxr_xon-ymxr_xnew(a5),d5   ; the effects aimed
                btst    d4,d5
                bne.w   .out
                btst    d4,WS_EFFECTS(a0)
                beq.w   .out
                lea     ymxr_timers(pc),a3
                move.w  d4,d1
                lsl.w   #3,d1
                adda.w  d1,a3                   ; the effect's timer
                movea.w 2(a3),a2                ; its control register
                move.b  (a2),d1
                and.b   6(a3),d1                ; its select, 0 where stopped
                beq.w   .out
                move.w  d4,d1
                mulu    #FX_SIZE,d1
                lea     WS_FX(a0),a1
                adda.w  d1,a1                   ; the effect's record
                .if     YMXR_DEFER
                tst.b   FX_PENDING(a1)          ; a start armed, whose hook the
                bne.w   .out                    ; counted handler's path reaches
                .endif
                tst.b   FX_RUN(a1)              ; the identity
                bne.w   .out
                moveq   #0,d1
                move.b  FX_SHAPE(a1),d1
                subq.w  #4,d1                   ; the counted shapes of one to
                bcs.w   .out                    ; three columns, columns less 1
                cmp.w   #3,d1
                bcc.w   .out
                lea     ymxr_fv(pc),a4
                lea     ymxr_cown(pc),a3
                lea     FX_FIRST(a1),a2         ; a column's place, a long each
                move.w  d1,d2
.chk:           move.l  (a2)+,d0
                sub.l   a4,d0                   ; among the frame values: copy
                cmp.l   #13*FV_STRIDE,d0        ; from frame
                bhi.w   .out
                move.b  1(a4,d0.w),d0           ; the register
                cmp.b   #6,d0
                bcc.s   .other
                move.l  a3,-(sp)                ; R0 to R5 in a tune that
                movea.l WS_TUNE(a0),a3          ; syncs a voice
                tst.b   TF_SYNC(a3)
                movea.l (sp)+,a3
                bmi.w   .out
.other:         moveq   #0,d3
                move.b  (a3,d0.w),d3            ; its owner
                beq.s   .free
                subq.w  #1,d3
                cmp.w   d4,d3
                beq.s   .free
                btst    d3,d5                   ; aimed: the register's
                bne.w   .out                    ; immediate is that handler's
.free:          dbra    d2,.chk
                bset    d4,ymxr_xon-ymxr_xnew(a5)
                move.w  d4,d2
                mulu    #CX_SIZE,d2
                lea     ymxr_cx0(pc),a4
                adda.w  d2,a4                   ; the effect's handler
                moveq   #2,d3
                sub.w   d1,d3                   ; the slots before the first
                move.w  d3,d2                   ; column's
                lsl.w   #3,d2
                lea     CX_W3(a4,d2.w),a5       ; the first column's slot
                lea     FX_FIRST(a1),a2
                moveq   #1,d5
                add.w   d4,d5                   ; the owner, the effect plus 1
.col:           movea.l (a2)+,a1                ; the column's frame value
                move.l  a5,d0
                addq.l  #4,d0                   ; the immediate of this slot
                moveq   #0,d2
                move.b  2(a5),d2                ; the register it was last for
                cmp.b   1(a1),d2
                beq.s   .same
                lea     ymxr_cptr(pc),a1
                add.w   d2,d2
                add.w   d2,d2
                adda.w  d2,a1
                cmp.l   (a1),d0
                bne.s   .moved
                pea     ymxr_cspare(pc)         ; that register loses it
                move.l  (sp)+,(a1)
                lsr.w   #2,d2
                clr.b   (a3,d2.w)
.moved:         movea.l -4(a2),a1
                moveq   #0,d2
                move.b  1(a1),d2                ; the register
                move.b  d2,2(a5)
.same:          move.b  (a1),4(a5)              ; the value
                move.b  d5,(a3,d2.w)
                add.w   d2,d2
                add.w   d2,d2
                lea     ymxr_cptr(pc),a1
                move.l  d0,(a1,d2.w)            ; the register's immediate
                addq.l  #8,a5
                dbra    d1,.col
                .if     YMXR_PERF
                mulu    #CX_ESTEP,d3
                lea     CX_E3(a4,d3.w),a5
                .else
                lsl.w   #3,d3
                lea     CX_W3(a4,d3.w),a5
                .endif
                lea     ymxr_timers(pc),a3
                lsl.w   #3,d4
                movea.w (a3,d4.w),a3            ; the timer's vector
                lsr.w   #1,d4
                lea     ymxr_xback(pc),a2
                move.l  (a3),(a2,d4.w)          ; the record's handler, kept
                move.l  a5,(a3)
.out:           rts
                .if     YMXR_CODED

; The immediate at d0 goes to the register whose number is d2 / 4, for the aim
; of the buffered player (buffer.S, ymxr_bcxon). If the immediate was that of
; another register, a row that sets the other one has to leave it as it is
; from then on. The pointer of that register becomes ymxr_cspare, and its
; owner 0 if that is this effect. a3 is ymxr_cown, and d5 the effect plus 1.
; On return a1 is ymxr_cptr. Every other register is kept.
ymxr_bcimm:     lea     ymxr_cptr(pc),a1
                cmp.l   (a1,d2.w),d0
                bne.s   .new
                rts                             ; the immediate it had
.new:           movem.l d1/a1-a2,-(sp)
                moveq   #-1,d1
.each:          addq.w  #1,d1
                cmp.w   #14,d1
                beq.s   .put
                cmp.l   (a1)+,d0
                bne.s   .each
                lea     ymxr_cspare(pc),a2
                move.l  a2,-(a1)
                cmp.b   (a3,d1.w),d5
                bne.s   .put
                clr.b   (a3,d1.w)
.put:           movem.l (sp)+,d1/a1-a2
                move.l  d0,(a1,d2.w)
                rts
                .endif
                ENDPIECE copy_4
