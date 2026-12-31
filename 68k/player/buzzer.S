; buzzer.S - an effect whose ticks write the shape register R13, at its start
; and at its stop (SPEC.md 4.3 steps 2, 3 and 8). These are the targets 13, 21
; and 34.
;
; The envelope generator runs on between two writes of R13. The time between
; two of them is therefore the length of a ramp. If a row sets R13 and changes
; the timer that writes it, R11 to R13 of the row are written at that change,
; and the register steps of the frame leave the three out (ymxr_eleave). There
; are two changes:
;
; - The timer starts: the three are written with the select (ymxr_estart).
; - The effect ends, by a stop or by a start on a target without R13: the
;   three are written after the last tick (ymxr_eend).
;
; In both cases R8 to R10 come first, where the row sets a volume without the
; envelope (ymxr_ewords3). A volume with the envelope comes directly after R13
; (ymxr_ejoin, ymxr_pejoin).
;
; A row can end such an effect on one timer and start one on another. A stop
; therefore waits for the start, or for the end of the four effects
; (ymxr_estops).
;
; A link includes these blocks only if a tune starts such an effect
; (doc/LINKER.md):
;
; - buzzer: the routines, their init, and the call before the register steps
; - buzzer0 to buzzer3: the calls in the code of an effect (effect.S)
; - buzzercopy: the same for copy from frame (buzzer_copy.S)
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
; the buffered player. The effect code only calls it if the ticks write R13
; (ymxr_eon). Returns Z if the select is written as usual. That is so if the
; row leaves R13, or if the timer runs.
;
; Otherwise it writes the volumes without the envelope, R11 and R12 if the row
; sets them, the select, and R13. It stores the select, and returns NZ. d0, d1, d3 to d5 and a3 to a5 are
; clobbered.
; ERECORD: d3 is effect \e, a3 its record and a5 its timer.
                .macro  ERECORD e
                moveq   #\e,d3
                lea     WS_FX+(\e*FX_SIZE)(a0),a3
                lea     ymxr_timers+(\e*8)(pc),a5
                .endm
ESTART_SIZE     equ     12                      ; from one entry to the next (EBUZZ)
ymxr_estart0:   ERECORD 0
                bra.s   ymxr_estart
ymxr_estart1:   ERECORD 1
                bra.s   ymxr_estart
ymxr_estart2:   ERECORD 2
                bra.s   ymxr_estart
ymxr_estart3:   ERECORD 3
ymxr_estart:
                .if     (ymxr_estart1-ymxr_estart0)<>ESTART_SIZE
                .error  "ESTART_SIZE is the distance of the entries"
                .endif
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
                bsr.w   ymxr_eshape
                bpl.w   ymxr_eplain
                move.b  d5,FX_SELECT(a3)
                moveq   #$1F,d0
                and.b   ymxr_ebits(pc),d0
                beq.s   .alone
                bsr.w   ymxr_estops             ; a stop of another effect
.alone:
                bsr.w   ymxr_ewords3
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
                move.b  d3,(a4)                 ; the timer starts its period,
                movep.w d0,(a2)                 ; and the envelope its ramp
                move.w  d4,sr
                .endif
; The register steps leave the three out once: a branch to ymxr_eskip replaces
; the read of R13 there (play.S, ymxr_noise). The player with a ring of rows
; has the three in its register block, and the branch replaces the jump to the
; writes of the block.
;
; A voice of the row that has joined the envelope is written before that, where
; no ring has the row (ymxr_ejoin).
ymxr_eleave:    lea     ymxr_ebits(pc),a4
                .if     YMXR_CODED=0
                bclr    #6,(a4)
                bne.w   ymxr_ejoin
ymxr_ejoined:
                .endif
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
ymxr_ejoins:    dc.b    0,0,0,0                 ; R8 to R10, as set by EVOL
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
; For each effect: the place of the displacement of its branch after a reset
; (_ebra) and that of its and.w (_sget), from ymxr_frame, and that displacement
; to the block and past it. ymxr_z_buzzer is minus the size of the call before
; the stop of the effect. The linker writes 0 there for an effect without its
; block buzzer<e> (doc/LINKER.md).
                .macro  ESITES  t
                dc.w    \{t}_ebra+2-ymxr_frame,\{t}_sget-ymxr_frame
                dc.w    \{t}_esel-\{t}_ebra-2,\{t}_eother-\{t}_ebra-2
                .endm
ymxr_esites:    ESITES  ymxr_tick0
                ESITES  ymxr_tick1
                ESITES  ymxr_tick2
                ESITES  ymxr_tick3
ymxr_z_buzzer:  dc.w    ymxr_p_buzzer0_1-ymxr_e_buzzer0_1,ymxr_p_buzzer1_1-ymxr_e_buzzer1_1
                dc.w    ymxr_p_buzzer2_1-ymxr_e_buzzer2_1,ymxr_p_buzzer3_1-ymxr_e_buzzer3_1
ymxr_ebits:     dc.b    0
; Bit e is set if the last start of effect e was on a target with R13
; (ymxr_ebegin).
ymxr_eon:       dc.b    0
ymxr_evmask:    dc.b    0,0

; ymxr_erecord: a3 is the record of effect d3, and a5 its timer. d0 is
; clobbered.
ymxr_erecord:   move.w  d3,d0
                lsl.w   #3,d0
                lea     ymxr_timers(pc),a5
                adda.w  d0,a5
                move.w  d3,d0
                mulu    #FX_SIZE,d0
                lea     WS_FX(a0),a3
                adda.w  d0,a3
                rts

; ymxr_eshape: d1 is the column of R13. Returns PL if the row leaves it.
ymxr_eshape:
e_13            equ     *
                move.b  $7FFF(a1),d1
                rts

; ymxr_ewords3: d1 is the column of R13. Writes R8 to R10 where the row sets a
; volume without the envelope, and then R11 and R12 of the row. Returns the word
; for R13 in d0. d1, d4 and a4 are clobbered.
;
; The volumes come before R13, because a voice that leaves the envelope must
; not play the start of the new ramp. The register steps write them again. A
; register that the row before left to the ticks of copy from frame is not
; written (ymxr_evmask).
;
; The words of R11 to R13 are also stored, each 0 if the row leaves the
; register. The buffered player does not write to the chip here. It has the
; three in the last places of the register block, and play writes them
; (ymxr_pewords). The other registers are eleven, so the block does not reach
; these. The high byte of the word of R11+k has the volume R8+k, with bit 7 set,
; or 0. Bit 6 is set if the row sets R11 or R12, and in the word of R13 if one
; of the volumes has the envelope.
;
; A volume with the envelope comes after R13, because the voice would play the
; end of the old ramp until then. The player without a ring keeps it in
; ymxr_ejoins and sets bit 6 of ymxr_ebits (ymxr_ejoin).
                .if     YMXR_BUFFERED
; Read R8 to R10 from the block at play, after the host edits it.
; In a slot of code, replace the volume in the high byte beside each
; period or shape. Bit 5 marks a voice left to ticks in the previous
; row. Keep bit 6 for the period and set it for any new join.
; In a slot of a row, keep the volumes here until EVOL reads them.
; With copy from frame, ymxr_bmerge already put the edits in the row.
                .if     YMXR_ROWS
ymxr_evols:     dc.l    0
                .endif
ymxr_ehost:
                .if     YMXR_CODED
                lea     BS_COUNT(a3),a4
                lea     BS_WORDS+22(a3),a2
                .else
                lea     BS_COUNT-BS_CODE(a1),a4
                lea     ymxr_evols(pc),a2
                clr.l   (a2)
                .endif
                move.w  (a4)+,d0
                beq.s   .done
.word:          moveq   #0,d1
                move.b  (a4)+,d1
                subq.w  #8,d1
                cmp.w   #3,d1
                bcc.s   .next
                .if     YMXR_CODED
                add.w   d1,d1
                btst    #5,(a2,d1.w)
                bne.s   .next
                move.b  (a4),d2
                and.b   #$1F,d2
                or.b    #$80,d2
                and.b   #$40,(a2,d1.w)
                or.b    d2,(a2,d1.w)
                btst    #4,d2
                beq.s   .next
                bset    #6,4(a2)
                .else
                move.b  (a4),(a2,d1.w)
                bset    #7,(a2,d1.w)
                .endif
.next:          addq.l  #1,a4
                addq.w  #6,d0
                bne.s   .word
.done:          rts
                .endif

; EVOL: goes to .no\~ if the row does not write register \rn here.
                .macro  EVOL    rn,col
                .if     YMXR_CODED
                btst    #\rn-8,ymxr_evmask(pc)
                beq.s   .read\~
                move.w  #$2000,d0               ; the previous row left it to ticks
                bra.s   .no\~
.read\~:
                .endif
                .if     YMXR_ROWS
                move.b  ymxr_evols+\rn-8(pc),d1
                bmi.s   .found\~
                .endif
e\{col}          equ     *
                move.b  $7FFF(a1),d1
                bpl.s   .no\~
                .if     YMXR_CODED=0
.found\~:       btst    #\rn-8,ymxr_evmask(pc)
                bne.s   .no\~
                .endif
                btst    #4,d1
                beq.s   .off\~
                .if     YMXR_CODED
                bset    #8,d4
.off\~:         move.b  d1,d0
                lsl.w   #8,d0
                .else
                lea     ymxr_ejoins(pc),a4
                move.b  d1,\rn-8(a4)
                lea     ymxr_ebits(pc),a4
                bset    #6,(a4)
                bra.s   .no\~
.off\~:         move.w  #\rn*256,d0
                move.b  d1,d0
                movep.w d0,(a2)
                .endif
.no\~:
                .endm
; EPERIOD: R11 or R12, whose value 0 has bit \bit in the column of R13.
                .macro  EPERIOD rn,col,bit
e\{col}          equ     *
                move.b  $7FFF(a1),d1
                bne.s   .set\~
                btst    #\bit,d4
                beq.s   .store\~
.set\~:
                .if     YMXR_CODED
                or.w    #$4000,d0
                move.b  d1,d0
.store\~:       move.w  d0,(a4)+
                .else
                move.w  #\rn*256,d0
                move.b  d1,d0
                movep.w d0,(a2)
.store\~:       move.w  d0,(a4)+
                .endif
                .endm
ymxr_ewords3:
                .if     YMXR_CODED
                moveq   #0,d4
                .endif
                move.b  d1,d4
                ENDPIECE buzzer_2
                .if     YMXR_MAP
                PIECE   buzzercopy_2
                bsr.w   ymxr_ekmask
                ENDPIECE buzzercopy_2
                .endif
                PIECE   buzzer_3
                .if     YMXR_CODED
                lea     BS_WORDS+22(a2),a4
                moveq   #0,d0
                EVOL    8,_8
                EPERIOD 11,_11,6
                moveq   #0,d0
                EVOL    9,_9
                EPERIOD 12,_12,5
                moveq   #0,d0
                EVOL    10,_10
                btst    #8,d4
                beq.s   .fixed
                or.w    #$4000,d0
.fixed:
                .else
                .if     YMXR_ROWS
                bsr.w   ymxr_ehost
                lea     YM_SELECT.w,a2
                .endif
                EVOL    8,_8
                EVOL    9,_9
                EVOL    10,_10
                lea     ymxr_ewords(pc),a4
                moveq   #0,d0
                EPERIOD 11,_11,6
                moveq   #0,d0
                EPERIOD 12,_12,5
                move.w  #$0D00,d0
                .endif
                move.b  d4,d0
                move.w  d0,(a4)
                rts

                .if     YMXR_CODED=0
; ymxr_ejoin: writes the volumes with the envelope, after R13 (EVOL). a2 is the
; select register of the chip and a4 ymxr_ebits. d0 and a5 are clobbered.
ymxr_ejoin:     lea     ymxr_ejoins(pc),a5
                move.w  #$0800,d0
.each:          move.b  (a5),d0
                beq.s   .next
                clr.b   (a5)
                movep.w d0,(a2)
.next:          addq.l  #1,a5
                add.w   #$0100,d0
                cmp.w   #$0B00,d0
                bcs.s   .each
                bra.w   ymxr_ejoined
                .endif

; ymxr_ebegin0 to ymxr_ebegin3: the source column of an effect, d1, is set. This
; masks it, in place of the and.w in effect.S (_sget), and returns its Z. For a
; start it also sets the bit of the effect in ymxr_eon from the kept target. If
; the ticks wrote R13 until now, the effect on R13 ends, unless an effect before
; it has written R13 in the row:
;
; - With a reset the timer is stopped, so the three are written here.
; - Without one the old handler can still have a tick, so they are written
;   after the four effects (bit 4 of ymxr_ebits).
; - At a deferred start the old handler goes on, so the row writes R13 in the
;   register steps.
;
; d0 and a5 are clobbered.
                .macro  EBEGIN  e
                moveq   #\e,d0
                swap    d0
                move.b  WS_FX+(\e*FX_SIZE)+FX_TARGET(a0),d0
                .endm
ymxr_ebegin0:   EBEGIN  0
                bra.s   ymxr_ebegin
ymxr_ebegin1:   EBEGIN  1
                bra.s   ymxr_ebegin
ymxr_ebegin2:   EBEGIN  2
                bra.s   ymxr_ebegin
ymxr_ebegin3:   EBEGIN  3
ymxr_ebegin:    and.w   #$7F,d1
                beq.s   ymxr_ebout              ; a stop
                cmp.b   #13,d0
                beq.s   ymxr_eon13
                cmp.b   #21,d0                  ; setBuzzer
                beq.s   ymxr_eon13
                .if     YMXR_MAP
                cmp.b   #34,d0                  ; pitchBuzzer
                beq.s   ymxr_eon13
                .endif
                swap    d0
                btst    d0,ymxr_eon(pc)
                bne.s   ymxr_eends
ymxr_ebegun:    tst.b   d1                      ; NZ
ymxr_ebout:     rts
ymxr_eon13:     swap    d0
                lea     ymxr_eon(pc),a5
                bset    d0,(a5)
                bra.s   ymxr_ebegun
ymxr_eends:     lea     ymxr_eon(pc),a5
                bclr    d0,(a5)
                lea     ymxr_ebits(pc),a5
                tst.b   (a5)
                bmi.s   ymxr_ebegun
                .if     YMXR_DEFER
                btst    #3,d2
                beq.s   .now
                tst.b   d2
                bmi.s   ymxr_ebegun
.now:
                .endif
                move.w  d1,-(sp)
                bsr.w   ymxr_eshape
                movem.w (sp)+,d1                ; keeps the flags
                bpl.s   ymxr_ebegun
                btst    #6,d2
                bne.s   .reset
                movem.l d3/a4,-(sp)
                moveq   #4,d3
                bsr.w   ymxr_ewaits
                movem.l (sp)+,d3/a4
                bra.s   ymxr_ebegun
.reset:         movem.l d1/d3-d4/a3-a4,-(sp)
                .if     YMXR_CODED
; The reset of the timer has just written its stop, of 12 bytes. The call that
; makes both comes in its place, so the slot stays as long as it was.
                move.w  d0,d3
                bsr.w   ymxr_eshape
                bsr.w   ymxr_erecord
                lea     -12(a6),a6
                bsr.w   ymxr_estops
                bsr.w   ymxr_ewords3
                ECALL   ymxr_peswap
                lea     ymxr_ekeep(pc),a4
                add.w   d3,d3
                add.w   d3,d3
                adda.w  d3,a4
                move.w  2(a5),(a6)+             ; the control register
                move.w  2(a4),(a6)+             ; the pending register
                move.w  (a4),(a6)+              ; and the byte for each
                bsr.w   ymxr_eleave
                .else
                bsr.w   ymxr_eend
                .endif
                movem.l (sp)+,d1/d3-d4/a3-a4
                bra.s   ymxr_ebegun

; ymxr_estop0 to ymxr_estop3: the stop of an effect (effect.S, _stop). Returns
; NZ if the stop waits for ymxr_estops. Returns Z if the stop is made at once.
; That is so if the row also sets the control column, or if another effect has
; restarted the envelope in this row. The effect code only calls it if the
; ticks write R13 (ymxr_eon). d0, d3 and a4 are clobbered.
ymxr_estop0:    moveq   #0,d3
                bra.s   ymxr_estop
ymxr_estop1:    moveq   #1,d3
                bra.s   ymxr_estop
ymxr_estop2:    moveq   #2,d3
                bra.s   ymxr_estop
ymxr_estop3:    moveq   #3,d3
ymxr_estop:     tst.b   d2
                bmi.s   .now
                lea     ymxr_ebits(pc),a4
                tst.b   (a4)
                bmi.s   .now
                move.l  a5,-(sp)
                bsr.s   ymxr_ewaits
                movea.l (sp)+,a5
                moveq   #1,d0                   ; NZ
                rts
.now:           cmp.b   d0,d0                   ; Z
                rts

; ymxr_ewaits: sets bit d3 in ymxr_ebits. ymxr_ewait then runs after the four
; effects: a branch to it replaces the first instruction of the register steps
; (play.S, ymxr_regs) in this row only. a4 and a5 are clobbered.
ymxr_ewaits:    lea     ymxr_ebits(pc),a4
                bset    d3,(a4)
                bset    #5,(a4)                 ; the branch is there
                bne.s   .there
                lea     ymxr_regs(pc),a4
                lea     ymxr_eregs(pc),a5
                move.l  (a4),(a5)
                move.l  ymxr_ewbra(pc),(a4)
.there:         rts
ymxr_ewbra:     dc.w    $6000,ymxr_ewait-ymxr_regs-2
ymxr_eregs:     dc.l    0
; The stops and the writes that wait. If a later effect has made them, only
; the instruction is written back.
ymxr_ewait:     lea     ymxr_regs(pc),a5
                move.l  ymxr_eregs(pc),(a5)
                lea     ymxr_ebits(pc),a5
                bclr    #5,(a5)
                moveq   #$1F,d0
                and.b   (a5),d0
                beq.w   ymxr_regs
                bsr.s   ymxr_eend
                bra.w   ymxr_regs

; ymxr_eend: an effect on R13 ends. Makes the stops that wait, and writes R11 to
; R13 if the row sets R13. d0, d1, d4, a4 and a5 are clobbered.
ymxr_eend:      bsr.s   ymxr_estops
                bsr.w   ymxr_eshape
                bpl.s   ymxr_eout
                bsr.w   ymxr_ewords3
                .if     YMXR_CODED
                ECALL   ymxr_peshape
                .else
                movep.w d0,(a2)
                .endif
                bra.w   ymxr_eleave
ymxr_eout:      rts

; ymxr_estops: makes the stops that wait. d0 is clobbered.
ymxr_estops:    moveq   #$1F,d0
                and.b   ymxr_ebits(pc),d0
                bne.s   .some
                rts
.some:          movem.l d3/a3-a5,-(sp)
                lea     ymxr_ebits(pc),a3
                eor.b   d0,(a3)
                and.b   #$0F,d0                 ; bit 4 is not a stop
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

; ymxr_peswap: stops a timer at play, and then writes the three words. The
; two registers and their bytes are after the call. ymxr_peshape writes the
; words. d0 to d2, a1 and a2 are clobbered.
ymxr_peswap:    movea.l (sp)+,a1
                movea.w (a1)+,a2
                movea.w (a1)+,a4
                move.b  (a1)+,d0
                and.b   d0,(a2)                 ; select 0: the timer stops
                move.b  (a1)+,(a4)              ; and drops its latched tick
                move.l  a1,-(sp)
ymxr_peshape:   bsr.s   ymxr_pewords
                movep.w d2,(a2)
                btst    #6,BS_WORDS+26(a3)
                beq.s   .out
                bsr.s   ymxr_pejoin
.out:           lea     ymxr_bbase(pc),a4
                rts

; ymxr_pejoin: writes the volumes with the envelope, after R13 (ymxr_ewords3).
; d0 and d1 are clobbered.
                .macro  EPJOIN  rn,at
                move.b  BS_WORDS+22+\at(a3),d1
                and.b   #$9F,d1
                cmp.b   #$90,d1
                bcs.s   .no\~
                move.w  #\rn*256,d0
                move.b  d1,d0
                movep.w d0,(a2)
.no\~:
                .endm
ymxr_pejoin:    EPJOIN  8,0
                EPJOIN  9,2
                EPJOIN  10,4
                rts

; ymxr_pewords: writes the volumes without the envelope, R11 and R12 from the
; three words of the slot at a3 (ymxr_ewords3). Returns the word for R13 in d2,
; and the select register in a2. d0, d1 and a4 are clobbered.
                .macro  EPVOL   rn,at
                move.b  BS_WORDS+22+\at(a3),d1
                bpl.s   .no\~
                btst    #4,d1
                bne.s   .no\~
                and.b   #$BF,d1
                move.w  #\rn*256,d0
                move.b  d1,d0
                movep.w d0,(a2)
.no\~:
                .endm
                .macro  EPWORD  rn,at
                btst    #6,BS_WORDS+22+\at(a3)
                beq.s   .no\~
                move.w  #\rn*256,d0
                move.b  BS_WORDS+23+\at(a3),d0
                movep.w d0,(a2)
.no\~:
                .endm
ymxr_pewords:   bsr.w   ymxr_ehost
                lea     YM_SELECT.w,a2
                EPVOL   8,0
                EPVOL   9,2
                EPVOL   10,4
                EPWORD  11,0
                EPWORD  12,2
                move.w  #$0D00,d2
                move.b  BS_WORDS+27(a3),d2
                rts

; ymxr_pestart: the start at play. The code of the frame calls it, with the low
; byte of the control register and the select after the call. a3 is the slot.
; d0 to d2, a1 and a2 are clobbered.
ymxr_pestart:   movea.l (sp)+,a1
                bsr.w   ymxr_pewords
                move.w  (a1)+,d1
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
                move.b  d0,(a4)                 ; the timer starts its period,
                movep.w d2,(a2)                 ; and the envelope its ramp
                move.w  (sp)+,sr
                btst    #6,BS_WORDS+26(a3)
                beq.s   .out
                bsr.w   ymxr_pejoin
.out:           lea     ymxr_bbase(pc),a4
                jmp     (a1)
                .endif

; ymxr_einit: writes the three reads of the row, and the calls of ymxr_etset.
; a0 is the payload of the table, d3 the stride, a4 ymxr_frame and a6 the
; workspace. d0, d4, a1, a3 and a5 are clobbered.
ymxr_einit:     lea     ymxr_ebits(pc),a3
                clr.b   (a3)+
                clr.b   (a3)+                   ; ymxr_eon
                clr.b   (a3)                    ; ymxr_evmask
                move.w  #e_11+2-ymxr_frame,d4
                moveq   #11,d0
                bsr.w   ymxr_col
                move.w  #e_12+2-ymxr_frame,d4
                moveq   #12,d0
                bsr.w   ymxr_col
                move.w  #e_13+2-ymxr_frame,d4
                moveq   #13,d0
                bsr.w   ymxr_col
                move.w  #e_8+2-ymxr_frame,d4
                moveq   #8,d0
                bsr.w   ymxr_col
                move.w  #e_9+2-ymxr_frame,d4
                moveq   #9,d0
                bsr.w   ymxr_col
                move.w  #e_10+2-ymxr_frame,d4
                moveq   #10,d0
                bsr.w   ymxr_col
                ENDPIECE buzzer_3
                .if     YMXR_MAP
                PIECE   buzzercopy_4
                bsr.w   ymxr_ekinit
                ENDPIECE buzzercopy_4
                .endif
                PIECE   buzzer_4
                movem.l d1-d2,-(sp)
                movea.l WS_TUNE(a6),a1
                move.b  TF_RAMPS(a1),d1
                lea     ymxr_ebegin0(pc),a1
                lea     ymxr_esites(pc),a3
                moveq   #0,d2
.site:          move.w  d2,d0
                add.w   d0,d0
                lea     ymxr_z_buzzer(pc),a5
                move.w  (a5,d0.w),d0            ; 0 without the block
                movem.w (a3)+,d4/a5             ; the branch and the mask
                beq.s   .none
                adda.l  a4,a5
                btst    d2,d1
                beq.s   .plain
                move.w  #$6100,(a5)+            ; bsr.w
                move.l  a1,d0
                sub.l   a5,d0
                move.w  d0,(a5)
                move.w  (a3),(a4,d4.w)          ; _ebra to _esel
                bra.s   .none
.plain:         move.l  #$C27C007F,(a5)         ; and.w #$7F,d1
                move.w  2(a3),(a4,d4.w)         ; _ebra to _eother
.none:          addq.l  #4,a3
                lea     ymxr_ebegin1-ymxr_ebegin0(a1),a1
                addq.w  #1,d2
                cmp.w   #4,d2
                bne.s   .site
                movem.l (sp)+,d1-d2
                rts
                ENDPIECE buzzer_4
