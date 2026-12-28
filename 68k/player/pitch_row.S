; pitch_row.S - the routines that the frame code of an effect with a pitch
; source calls in place of those for its other sources (pitch.S,
; ymxr_pitchaim). Init writes the branch to the other routine in each. a3 is
; the record of the effect.
;
; This file comes directly after the frame code. In the largest core of the
; buffered player a branch from pitch.S would not reach these other routines.

                PIECE   pitch_7
; ymxr_pwreset and ymxr_pxreset: a row that resets the place and leaves the
; source as it is. d3 is the effect. In the first one a3 is not the record yet,
; and a source of one row stays at row 0.
ymxr_pwreset:   move.w  d3,d4
                mulu    #FX_SIZE,d4
                lea     WS_FX(a0),a3
                adda.w  d4,a3
                cmp.b   #1,FX_SHAPE(a3)
                beq.w   ymxr_pnone
                cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                beq.w   ymxr_preset
ymxr_pwother:   bra.w   ymxr_widereset
ymxr_pxreset:   cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                beq.w   ymxr_preset
                .if     YMXR_BUFFERED
ymxr_pxother:   bra.w   ymxr_bxreset
                .else
ymxr_pxother:   bra.w   ymxr_xreset
                .endif
; ymxr_premap: another mapping, d1. ymxr_precut: another cut, which the row has
; stored already. For a pitch source each only changes the kept one.
ymxr_premap:    cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
ymxr_prother:   bne.w   ymxr_remap
                move.b  d1,FX_MAP(a3)
                rts
ymxr_precut:    cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                .if     YMXR_BUFFERED
ymxr_pcother:   bne.w   ymxr_brecut
                .else
ymxr_pcother:   bne.w   ymxr_recut
                .endif
                rts
                ENDPIECE pitch_7

                .if     YMXR_DEFER&YMXR_BUFFERED
; ymxr_wperf: the switch of the model to the armed start of the record a2
; (buffer.S, ymxr_mperf), for a pitch source also in its chains. In a tune of
; version 13 init writes a branch to this over the first instruction there
; (pitch_wait.S). Every register is kept.
                PIECE   pitchwait_9
ymxr_wperf:     move.b  FX_SHAPE+ARMOFF(a2),FX_SHAPE(a2)
                cmp.b   #SHAPE_PITCH,FX_SHAPE(a2)
                bne.s   .done
                move.l  a6,-(sp)
                movea.l FX_PAIR+ARMOFF(a2),a6
                bsr.w   ymxr_wturn
                movea.l (sp)+,a6
.done:          bra.w   ymxr_mperf_copy+6

; ymxr_wreset: a row without a start while a start waits, in place of two
; instructions of ymxr_mprow (buffer.S). If the row resets the place, a pitch
; source waits, and another kind of source runs, a tick can already have made
; that start. The reset is then for the pitch source. ymxr_qzero has the reset
; of a pitch source that runs (pitch_cut.S). These 8 bytes are in the part of
; the slot for the drop of a start, which such a row does not have.
ymxr_wreset:    btst    #5,d2
                beq.s   .done
                cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                beq.s   .done
                move.l  a5,-(sp)
                bsr.w   ymxr_qwaits
                move.l  a5,d0
                beq.s   .none
                ECALL   ymxr_qother
                move.l  a5,(a6)+
.none:          movea.l (sp)+,a5
.done:          moveq   #-32,d0
                and.b   d2,d0
                rts
; ymxr_wnear and ymxr_wtail: an arming whose tick can come near the play call
; (buffer.S, ymxr_bnarm), in place of two instructions there. The handlers of a
; pitch source do not count its passes. If one runs, the arming ends with
; ymxr_ptailp (pitch_wait.S), which has more values.
;
; ymxr_wnear: d0 becomes the time from the play call to that tick. If the tick
; is not near the call, the values that this writes after a6 are not used.
; Every other register is kept.
ymxr_wnear:     sub.l   d7,d0
                bcc.w   ymxr_wvalue
                bsr.w   ymxr_wvalue
                addq.l  #4,sp
                bra.w   ymxr_bnarm_before
; ymxr_wtail: the target of the end of the arming, 22 bytes before a6, the pass
; count d4 at 19 bytes before it, and the values after those of ymxr_ptail. d0 is
; 0 if the near tick is at the play call or after it. If not, it is the time from
; that tick to G before the call.
ymxr_wtail:     cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                beq.s   .pitch
                move.w  #(ymxr_ptailn-ymxr_bbase)&$FFFF,-22(a6)
                bra.w   ymxr_bnarm_tail+6
.pitch:         move.w  #(ymxr_ptailp-ymxr_bbase)&$FFFF,-22(a6)
                tst.l   d0
                beq.s   .near
                add.l   d7,d0
                neg.l   d0                      ; the tick before the play call
                bsr.w   ymxr_wvalue
                move.w  #(ymxr_ptailq-ymxr_bbase)&$FFFF,-22(a6)
.near:          move.b  d4,-19(a6)
                move.w  #$6008,(a6)+            ; bra.s, over the three values
                addq.l  #8,a6                   ; of ymxr_wnear
                bra.w   ymxr_armdone
                ENDPIECE pitchwait_9
; ymxr_qfollow: the model of the timer for a row that changes the note, and
; perhaps the cut, of the pitch source that runs on the record a3, on an effect
; that defers a start (pitch_cut.S, ymxr_qmove). It follows another cut as that
; of any other source (buffer.S, ymxr_brecut), and the cut becomes the running
; one. d0, d4, d5 and a5 are clobbered.
                PIECE   pitchcut_9
ymxr_qfollow:   move.b  FX_CUT(a3),d0
                cmp.b   FX_CRUN(a3),d0
                beq.s   .done
                tst.b   FX_MARK(a3)
                beq.s   .done
                movem.l d1/a4,-(sp)
                cmp.b   #MARK_LOOP,FX_MARK(a3)
                beq.s   .loop
                cmp.b   #MARK_LROW,FX_MARK(a3)
                beq.s   .loop
                bsr.w   ymxr_bfol
                bra.s   .followed
.loop:          move.b  FX_CRUN(a3),-(sp)
                move.b  d0,FX_CRUN(a3)
                bsr.w   ymxr_mrecut
                addq.l  #2,sp
.followed:      movem.l (sp)+,d1/a4
.done:          rts
                ENDPIECE pitchcut_9
                .endif
