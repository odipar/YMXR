; buzzer.S - an effect whose ticks write the shape register R13, at its start
; and at its stop (SPEC.md 4.3 steps 3 and 8). These are the targets 13, 21
; and 34.
;
; The envelope generator runs on between two writes of R13. The time between
; two restarts is therefore the length of a ramp, and a row that starts the
; timer has to restart the envelope at the same moment. The code of a start
; writes R11, R12 and R13 of the row beside the select, and the register steps
; of that frame leave the three out. The stop of such an effect comes after
; the other effects, directly before the register steps.
;
; A link includes these blocks only if a tune starts such an effect
; (doc/LINKER.md):
;
; - buzzer: the routines, their init, and the call before the register steps
; - buzzer0 to buzzer3: the calls in the code of an effect (effect.S)
; - buzzercopy: the same in the register steps of copy from frame
; After the select, the start waits as long as a tick needs from the end of
; the period to its write of R13. The first ramp then has the length of the
; others. A turn of the loop is 12 cycles.
EWAIT_K         equ     8
; Where the branch to ymxr_eskip goes.
                .macro  ESITE   an
                .if     YMXR_ROWS
                lea     ymxr_bjump(pc),\an
                .else
                lea     c_13(pc),\an
                .endif
                .endm

                PIECE   buzzer_1
; ymxr_estart0 to ymxr_estart3: the start of the timer of an effect, before the
; write of its select (effect.S, _esel). d2 is the control column, a0 the
; workspace, a1 the row and a2 the select register of the chip, or the slot in
; the buffered player. Returns Z if the select is written as usual. That is so
; if the ticks do not write R13, if the row leaves R13, or if the timer runs.
;
; Otherwise it writes R11 and R12 if the row sets them, the select, and R13. It
; stores the select, and returns NZ. d0, d1, d3 to d5 and a3 to a5 are
; clobbered.
ymxr_estart0:   moveq   #0,d3                   ; the effect
                bra.s   ymxr_estart
ymxr_estart1:   moveq   #1,d3
                bra.s   ymxr_estart
ymxr_estart2:   moveq   #2,d3
                bra.s   ymxr_estart
ymxr_estart3:   moveq   #3,d3
ymxr_estart:    bsr.w   ymxr_etarget
                bne.w   ymxr_eplain
                .if     YMXR_CODED
                btst    #6,d2                   ; a reset has stopped the timer
                bne.s   .stopped                ; (effect.S, _rstop)
                tst.b   6(a5)                   ; the select mask, 0 where the
                beq.s   .stopped                ; timer is unclaimed
                tst.b   FX_SELECT(a3)           ; the select, 0 where stopped
                bne.w   ymxr_eplain
.stopped:
                .else
                movea.w 2(a5),a4                ; the control register
                move.b  (a4),d0
                and.b   6(a5),d0                ; its select, 0 where stopped
                bne.w   ymxr_eplain
                .endif
                moveq   #7,d5
                and.b   d2,d5                   ; the select of the row
                beq.w   ymxr_eplain
e_13            equ     *
                move.b  $7FFF(a1),d1
                bpl.w   ymxr_eplain
                move.b  d1,d4
                bsr.w   ymxr_estops             ; a stop of another effect
                move.b  d5,FX_SELECT(a3)
; The three words for the chip, each 0 if the row leaves the register. The
; buffered player has them in the last three places of the register block. The
; other registers are eleven, so the block does not reach these.
                .if     YMXR_CODED
                lea     BS_WORDS+22(a2),a4
                .else
                lea     ymxr_ewords(pc),a4
                .endif
                moveq   #0,d0
e_11            equ     *
                move.b  $7FFF(a1),d1
                bne.s   .fine
                btst    #6,d4
                beq.s   .nofine
.fine:          move.w  #$0B00,d0
                move.b  d1,d0
.nofine:        move.w  d0,(a4)+
                .if     YMXR_CODED=0
                beq.s   .period
                movep.w d0,(a2)
.period:
                .endif
                moveq   #0,d0
e_12            equ     *
                move.b  $7FFF(a1),d1
                bne.s   .coarse
                btst    #5,d4
                beq.s   .nocoarse
.coarse:        move.w  #$0C00,d0
                move.b  d1,d0
.nocoarse:      move.w  d0,(a4)+
                .if     YMXR_CODED=0
                beq.s   .shape
                movep.w d0,(a2)
.shape:
                .endif
                move.w  #$0D00,d0
                move.b  d4,d0
                move.w  d0,(a4)
                move.w  d5,d1
                cmp.b   #3,d3
                bne.s   .placed
                lsl.b   #4,d1                   ; Timer C's bits 6 to 4
.placed:
                .if     YMXR_CODED
                .if     YMXR_MAP
                cmp.b   #MARK_RECUTS,FX_MARK(a3)    ; as ELISTED (emits.S)
                bne.s   .listed
                tst.b   FX_XN(a3)
                bmi.s   .listed
                bsr.w   ymxr_bxrun
.listed:
                .endif
                ECALL   ymxr_pestart
                move.b  3(a5),(a6)+             ; the control register
                move.b  d1,(a6)+                ; the select
                .else
                movea.w 2(a5),a4
                lea     ymxr_ekeep(pc),a5
                add.w   d3,d3
                add.w   d3,d3
                move.b  (a5,d3.w),d3            ; the bits of the other timer
                move.w  sr,d4
                move.w  #$2700,sr
                and.b   (a4),d3
                or.b    d1,d3
                move.b  d3,(a4)                 ; the timer starts its period
                move.w  d4,sr
                moveq   #EWAIT_K-1,d1
.wait:          dbra    d1,.wait
                movep.w d0,(a2)                 ; the envelope starts its ramp
                .endif
; The register steps leave the three out once: a branch to ymxr_eskip replaces
; the read of R13 there (play.S, ymxr_noise). The player with a ring of rows
; has the three in its register block, and the branch replaces the jump to the
; writes of the block.
                lea     ymxr_ebits(pc),a4
                bset    #7,(a4)
                bne.w   ymxr_eaimed
                ENDPIECE buzzer_1
                .if     YMXR_MAP
                PIECE   buzzercopy_1
                tst.b   WS_EFFECTS(a0)          ; copy from frame
                bmi.w   ymxr_ekaim
                ENDPIECE buzzercopy_1
                .endif
                PIECE   buzzer_2
                lea     ymxr_ebra(pc),a5
                ESITE   a4
ymxr_eaim:      move.l  (a5),d0
                lea     ymxr_esaved(pc),a5
                move.l  (a4),(a5)
                move.l  d0,(a4)
ymxr_eaimed:    moveq   #1,d0                   ; NZ
                rts
ymxr_eplain:    cmp.b   d0,d0                   ; Z
                rts
                ENDPIECE buzzer_2
                .if     YMXR_MAP
                PIECE   buzzercopy_2
ymxr_ekaim:     lea     ymxr_ekbra(pc),a5
                lea     k_13(pc),a4
                bra.w   ymxr_eaim
ymxr_ekbra:     dc.w    $6000,ymxr_ekskip-k_13-2
; The register steps of copy from frame, after such a start. The three go into
; the frame values, and those that belong to the ticks into their handler.
                .macro  EKEPT   rn,at
                .if     YMXR_CODED
                move.w  BS_WORDS+22+\at(a2),d1
                .else
                move.w  \at+ymxr_ewords(pc),d1
                .endif
                beq.s   .no\~
                .if     \rn=13
                and.b   #$0F,d1
                .endif
                KFV     \rn,d1
                KBIT    \rn
                beq.s   .no\~
                CPUT    \rn,d1
.no\~:
                .endm
ymxr_ekskip:    lea     k_13(pc),a5
                move.l  ymxr_esaved(pc),(a5)
                lea     ymxr_ebits(pc),a5
                clr.b   (a5)
                EKEPT   11,0
                EKEPT   12,2
                EKEPT   13,4
                moveq   #0,d2                   ; the row leaves the shape
                bra.w   ymxr_kvolumes
                ENDPIECE buzzercopy_2
                .endif
                PIECE   buzzer_3
                .if     YMXR_ROWS
; Writes the register block without R11 to R13. a1 is the first word, and d0
; is -6 times the number of words.
ymxr_eskip:     lea     ymxr_bjump(pc),a3
                move.l  ymxr_esaved(pc),(a3)
                lea     ymxr_ebits(pc),a3
                clr.b   (a3)
                bra.s   .count
.word:          move.w  (a1)+,d1
                cmp.w   #$0B00,d1               ; R11 to R13 are the highest
                bcc.s   .next
                movep.w d1,(a2)
.next:          addq.w  #6,d0
.count:         tst.w   d0
                bne.s   .word
                bra.w   ymxr_played
                .else
ymxr_eskip:     lea     c_13(pc),a5
                move.l  ymxr_esaved(pc),(a5)
                lea     ymxr_ebits(pc),a5
                clr.b   (a5)
                moveq   #0,d2                   ; the row leaves the shape
                bra.w   ymxr_volumes
                .endif
                .if     YMXR_ROWS
ymxr_ebra:      dc.w    $6000,ymxr_eskip-ymxr_bjump-2
                .else
ymxr_ebra:      dc.w    $6000,ymxr_eskip-c_13-2
                .endif
ymxr_esaved:    dc.l    0
                .if     YMXR_CODED=0
ymxr_ewords:    dc.w    0,0,0
                .endif
; For each effect: the bits of its control register that belong to another
; timer, the mask that drops its latched tick, and the pending register.
ymxr_ekeep:     dc.b    $F0,$DF
                dc.w    $FA0B
                dc.b    $F0,$EF
                dc.w    $FA0D
                dc.b    $F0,$FE
                dc.w    $FA0B
                dc.b    $0F,$DF
                dc.w    $FA0D
                .if     YMXR_DEFER
; Minus the size of the call before the stop of each effect, 0 if a link has
; left it out.
ymxr_esizes:    dc.w    ymxr_p_buzzer0_1-ymxr_e_buzzer0_1,ymxr_p_buzzer1_1-ymxr_e_buzzer1_1
                dc.w    ymxr_p_buzzer2_1-ymxr_e_buzzer2_1,ymxr_p_buzzer3_1-ymxr_e_buzzer3_1
                .endif
ymxr_ebits:     dc.b    0
                .even

; ymxr_etarget: Z if the ticks of effect d3 write R13. a3 is then its record,
; and a5 its timer. d0 is clobbered.
ymxr_etarget:   move.w  d3,d0
                lsl.w   #3,d0
                lea     ymxr_timers(pc),a5
                adda.w  d0,a5
                move.w  d3,d0
                mulu    #FX_SIZE,d0
                lea     WS_FX(a0),a3
                adda.w  d0,a3
                move.b  FX_TARGET(a3),d0
                cmp.b   #13,d0
                beq.s   .out
                cmp.b   #21,d0                  ; setBuzzer
                .if     YMXR_MAP
                beq.s   .out
                cmp.b   #34,d0                  ; pitchBuzzer
                .endif
.out:           rts

; ymxr_estop0 to ymxr_estop3: the stop of an effect (effect.S, _stop). Returns
; NZ if the stop waits for ymxr_estops. Returns Z if the stop is made at once.
; That is so if the ticks do not write R13, if the row also sets the control
; column, or if another effect has restarted the envelope in this row. d0, d3
; and a3 to a5 are clobbered.
ymxr_estop0:    moveq   #0,d3
                bra.s   ymxr_estop
ymxr_estop1:    moveq   #1,d3
                bra.s   ymxr_estop
ymxr_estop2:    moveq   #2,d3
                bra.s   ymxr_estop
ymxr_estop3:    moveq   #3,d3
ymxr_estop:     tst.b   d2
                bmi.s   .now
                bsr.s   ymxr_etarget
                bne.s   .now
                lea     ymxr_ebits(pc),a4
                tst.b   (a4)
                bmi.s   .now
                bset    d3,(a4)
                moveq   #1,d0                   ; NZ
                rts
.now:           cmp.b   d0,d0                   ; Z
                rts

; ymxr_estops: makes the stops that wait. The frame calls it after the effects
; (play.S), and so does a start on R13. d0 is clobbered.
ymxr_estops:    moveq   #$0F,d0
                and.b   ymxr_ebits(pc),d0
                bne.s   .some
                rts
.some:          movem.l d3/a3-a5,-(sp)
                lea     ymxr_ebits(pc),a3
                eor.b   d0,(a3)
                lea     ymxr_timers(pc),a5
                lea     ymxr_ekeep(pc),a4
.each:          lsr.b   #1,d0
                bcc.s   .next
                .if     YMXR_CODED
                moveq   #0,d3                   ; as ESTOP (emits.S)
                move.w  #$0238,(a6)+
                move.b  (a4),d3
                move.w  d3,(a6)+
                move.w  2(a5),(a6)+
                move.w  #$11FC,(a6)+
                move.b  1(a4),d3
                move.w  d3,(a6)+
                move.w  2(a4),(a6)+
                .else
                move.b  (a4),d3
                movea.w 2(a5),a3
                and.b   d3,(a3)                 ; select 0: the timer stops
                move.b  1(a4),d3
                movea.w 2(a4),a3
                move.b  d3,(a3)                 ; and drops its latched tick
                .endif
.next:          addq.l  #8,a5
                addq.l  #4,a4
                tst.b   d0
                bne.s   .each
                movem.l (sp)+,d3/a3-a5
                rts
                .if     YMXR_CODED

; ymxr_pestart: the start at play. The code of the frame calls it, with the low
; byte of the control register and the select after the call. a3 is the slot.
; d0 to d2, a1 and a2 are clobbered.
ymxr_pestart:   movea.l (sp)+,a1
                lea     YM_SELECT.w,a2
                movem.w BS_WORDS+22(a3),d0-d2
                tst.w   d0
                beq.s   .fine
                movep.w d0,(a2)
.fine:          tst.w   d1
                beq.s   .coarse
                movep.w d1,(a2)
.coarse:        move.w  (a1)+,d1
                move.w  d1,d0
                lsr.w   #8,d0
                or.w    #$FA00,d0
                movea.w d0,a4                   ; the control register
                moveq   #$F0-$100,d0            ; the bits of the other timer
                cmp.b   #7,d1
                bls.s   .low
                moveq   #$0F,d0
.low:           move.w  sr,-(sp)
                move.w  #$2700,sr
                and.b   (a4),d0
                or.b    d1,d0
                move.b  d0,(a4)                 ; the timer starts its period
                move.w  (sp)+,sr
                moveq   #EWAIT_K-1,d1
.wait:          dbra    d1,.wait
                movep.w d2,(a2)                 ; the envelope starts its ramp
                lea     ymxr_bbase(pc),a4
                jmp     (a1)
                .endif

; ymxr_einit: writes the three reads of ymxr_estart. a0 is the payload of the
; table, d3 the stride, a4 ymxr_frame and a6 the workspace. d0, d4, a1, a3 and
; a5 are clobbered.
ymxr_einit:     lea     ymxr_ebits(pc),a3
                clr.b   (a3)
                move.w  #e_11+2-ymxr_frame,d4
                moveq   #11,d0
                bsr.w   ymxr_col
                move.w  #e_12+2-ymxr_frame,d4
                moveq   #12,d0
                bsr.w   ymxr_col
                move.w  #e_13+2-ymxr_frame,d4
                moveq   #13,d0
                bra.w   ymxr_col
                ENDPIECE buzzer_3
