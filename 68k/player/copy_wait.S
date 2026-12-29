; copy_wait.S - a deferred start that waits on an effect with copy from frame
; (SPEC.md 3.1.7, 4.4, 4.8). YMXR.S includes this file in the player without
; the ring, in a core with the lookup and the deferred start.
;
; This is the block `copydefer`, which a link keeps if an effect of a tune has
; both, and the block `copysyncdefer` if that tune also syncs a voice
; (doc/LINKER.md).
;
; A tick can make such a start while the frame writes the registers. From then
; on the ticks do not write the registers that they have copied, and the frame
; writes them. For an effect with such a start, ymxr_cread (play.S) therefore
; first changes the frame values of its registers to those of the row, and
; then tests the hook:
;
; - If the start still waits, its tick comes later and writes the new values.
; - If a tick has made it, that tick may have written the old values. The
;   record in the mirror then applies, and the frame writes the registers.

; Writes a bra.w to \to over the four bytes at \site. a3 is clobbered.
                .macro  CAIM    site,to
                lea     \site(pc),a3
                move.l  #$60000000|((\to-\site-2)&$FFFF),(a3)
                .endm

                PIECE   copydefer_1
; Init calls this for every tune, so that each finds the same code, even after
; another one. It writes a branch to ymxr_cwait over the read of FX_HOOK in
; ymxr_cread, and the place of each register column in the row to ymxr_cwplace.
; A column with the same value in every row has that value there, with bit 15
; set. a4 is ymxr_frame. Every register is kept.
ymxr_cwinit:    movem.l d0-d2/a1/a3/a5,-(sp)
                CAIM    ymxr_cpend,ymxr_cwait
                lea     ymxr_kreads(pc),a3
                lea     ymxr_cwplace(pc),a5
                moveq   #14-1,d2
.column:        move.w  (a3)+,d0
                lea     (a4,d0.w),a1            ; the operand of the read
                move.w  (a1),d1
                btst    #4,-1(a1)               ; move.b #v,d1 or d2
                beq.s   .place
                bset    #15,d1
.place:         move.w  d1,(a5)+
                dbra    d2,.column
                movem.l (sp)+,d0-d2/a1/a3/a5
                rts

; The columns of a handler less 1, by FX_SHAPE.
ymxr_cwcols:    dc.b    0,0,1,2,0,1,2,0,1,2
; a4 is the record of an effect with a pending start, a6 is ymxr_fv and a1 the
; row. This goes on in ymxr_cread, with the record that applies in a3. d0 to
; d2 and d5 are clobbered.
ymxr_cwait:     movea.l FX_HOOK(a4),a3          ; the word that the hook
                move.w  FX_HOOKW(a4),d5         ; replaced, back in its place
                cmp.w   (a3),d5                 ; after the switch
                beq.w   .switched
                move.l  FX_FIRST(a4),d5
                sub.l   a6,d5                   ; among the frame values: copy
                cmp.l   #13*FV_STRIDE,d5        ; from frame
                bhi.w   .waits
                moveq   #0,d2
                move.b  FX_SHAPE(a4),d2
                move.b  ymxr_cwcols(pc,d2.w),d2
                lea     FX_FIRST(a4),a2
.column:        movea.l (a2)+,a3                ; a frame value
                moveq   #0,d0
                move.b  1(a3),d0                ; its register
                ENDPIECE copydefer_1
                PIECE   copysyncdefer_1
                cmp.w   #6,d0                   ; R0 to R5
                bcs.w   ymxr_cvoice
                ENDPIECE copysyncdefer_1
                PIECE   copydefer_2
ymxr_cwread     equ     *
                add.w   d0,d0
                move.w  ymxr_cwplace(pc,d0.w),d5
                bmi.s   .rule
                move.b  (a1,d5.w),d5            ; its column
.rule:          move.b  ymxr_cwrules(pc,d0.w),d1
                beq.s   .value
                tst.b   d5                      ; bit 7: the row sets it
                bpl.s   .next
                and.b   d1,d5
                or.b    ymxr_cwrules+1(pc,d0.w),d5
.store:         move.b  d5,(a3)
.next:
ymxr_cwnext     equ     *
                dbra    d2,.column
                lea     YM_SELECT.w,a2
                movea.l FX_HOOK(a4),a3          ; the test after the values
                move.w  FX_HOOKW(a4),d5
                cmp.w   (a3),d5
                beq.s   .switched
.waits:         movea.l a4,a3
                bra.w   ymxr_crec
.switched:      lea     ARMOFF(a4),a3           ; the start a tick performed
                bra.w   ymxr_crec
; A column that uses all bits of its byte is set if it is not 0, or if its flag
; is 1: bit 6 of the next column for R0, R2 and R4, and bit 6 or 5 of column 13
; for R11 and R12.
.value:         tst.b   d5
                bne.s   .store
                moveq   #6,d1
                addq.w  #2,d0
                cmp.w   #6*2,d0
                bcs.s   .flags
                cmp.w   #12*2,d0
                beq.s   .shape
                moveq   #5,d1
.shape:         moveq   #13*2,d0
.flags:         move.w  ymxr_cwplace(pc,d0.w),d0
                bmi.s   .flag
                move.b  (a1,d0.w),d0
.flag:          btst    d1,d0
                beq.s   .next
                bra.s   .store
; For each register column its place in the row (ymxr_cwinit).
ymxr_cwplace    equ     *
                dc.w    0,0,0,0,0,0,0,0,0,0,0,0,0,0
; For each register the bits of its value, and those that are always 1. The
; first byte is 0 for a column that uses all bits of its byte.
ymxr_cwrules    equ     *
                dc.b    0,0,$0F,0,0,0,$0F,0,0,0,$0F,0   ; R0 to R5
                dc.b    $1F,0,$FF,YM_PORTS              ; R6, R7
                dc.b    $1F,0,$1F,0,$1F,0               ; R8 to R10
                dc.b    0,0,0,0,$0F,0                   ; R11 to R13
                ENDPIECE copydefer_2

; In a tune that syncs a voice, the frame values of R0 to R5 change later,
; some of them together with the sync lengths (sync.S, ymxr_sfirst, SFV). If
; the start of an effect on one of these registers waits, the test comes after
; that, before the first write of a register. For this the instruction at
; ymxr_cstone0 is replaced by a branch.
                PIECE   copysyncdefer_2
; d0 is the register, from 0 to 5, and d4 the effect. The address of its frame
; value comes before a2.
ymxr_cvoice:    movea.l WS_TUNE(a0),a3          ; a tune that syncs a voice
                tst.b   TF_SYNC(a3)
                bmi.s   .late
                movea.l -4(a2),a3
                bra.w   ymxr_cwread
.late:          lea     ymxr_cvwaits(pc),a3
                bset    d4,(a3)
                CAIM    ymxr_cstone0,ymxr_cvtest
                bra.w   ymxr_cwnext

; Tests the hook of each effect with a bit in ymxr_cvwaits. If a tick has made
; one of these starts, ymxr_cread reads the records again. d3 and d4 are those
; of the register steps in sync.S.
ymxr_cvtest:    lea     ymxr_cstone0(pc),a3     ; btst #0,d4
                move.l  #$08040000,(a3)
                lea     ymxr_cvwaits(pc),a3
                lea     WS_FX+FX_SIZE+FX_SIZE+FX_SIZE(a0),a5
                moveq   #3,d5
.each:          bclr    d5,(a3)
                beq.s   .next
                movea.l FX_HOOK(a5),a2
                move.w  FX_HOOKW(a5),d0
                cmp.w   (a2),d0
                beq.s   .switched
.next:          lea     -FX_SIZE(a5),a5
                dbra    d5,.each
                lea     YM_SELECT.w,a2
                bra.w   ymxr_cstone0
.switched:      clr.b   (a3)
                lea     YM_SELECT.w,a2
                lea     ymxr_cvsyncs(pc),a3
                move.w  d4,(a3)
                CAIM    ymxr_cfin,ymxr_cvread
                move.l  a6,-(sp)                ; as in ymxr_cregs
                lea     ymxr_fv(pc),a6
                bra.w   ymxr_cread
; The end of ymxr_cread, and then the writes.
ymxr_cvread:    lea     ymxr_cfin(pc),a3        ; move.w d3,ymxr_cmask-ymxr_fv(a6)
                move.l  #$3D430000|((ymxr_cmask-ymxr_fv)&$FFFF),(a3)
                move.w  d3,ymxr_cmask-ymxr_fv(a6)
                move.b  #$8F,ymxr_xnew-ymxr_fv(a6)
                movea.l (sp)+,a6
                move.w  ymxr_cvsyncs(pc),d4
                .if     YMXR_ROWS
                movea.l WS_ROWAT(a0),a4
                lea     SR_BASE+SR_SROW(a4),a4
                .else
                lea     ymxr_srow(pc),a4
                .endif
                bra.w   ymxr_cstone0
ymxr_cvsyncs:   dc.w    0                       ; d4 during ymxr_cread
ymxr_cvwaits:   dc.b    0                       ; a bit for each such effect
                .even
                ENDPIECE copysyncdefer_2
