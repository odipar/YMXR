; stop.S - YMXR_stop: releases the implicit timers, restores the explicit
; timers that the player still has, and silences the chip.

YMXR_stop:
                move.l  a6,-(sp)
                movea.l a0,a6
                .if     YMXR_BUFFERED
                movea.l ymxr_bri3+2(pc),a3      ; the ring emptied: both
                clr.l   (a3)                    ; indices 0
                .endif
                move.w  sr,-(sp)
                ori.w   #$0700,sr
; Each implicit timer is released, and the original word is written back over
; its hook. This is in the block of the effect. Each explicit timer is
; restored if the player has it, and stays as it is if the host has it
; (play.S, ymxr_restore0; SPEC.md 4.7). That is in the block for the claims of
; the effect.
                PIECE   claim0_3
                btst    #0,WS_CLAIM+CL_EXPLICIT(a6)
                beq.w   .release0
                bsr.w   ymxr_restore0
                bra.w   .done0
                ENDPIECE claim0_3
                PIECE   effect0_9
.release0:      RELEASE 0,$FFFFFA19,$F0,$FFFFFA07,5
                UNHOOK  0
.done0:
                ENDPIECE effect0_9
                PIECE   claim1_3
                btst    #1,WS_CLAIM+CL_EXPLICIT(a6)
                beq.w   .release1
                bsr.w   ymxr_restore1
                bra.w   .done1
                ENDPIECE claim1_3
                PIECE   effect1_9
.release1:      RELEASE 1,$FFFFFA1D,$F0,$FFFFFA09,4
                UNHOOK  1
.done1:
                ENDPIECE effect1_9
                PIECE   claim2_3
                btst    #2,WS_CLAIM+CL_EXPLICIT(a6)
                beq.w   .release2
                bsr.w   ymxr_restore2
                bra.w   .done2
                ENDPIECE claim2_3
                PIECE   effect2_9
.release2:      RELEASE 2,$FFFFFA1B,$F0,$FFFFFA07,0
                UNHOOK  2
.done2:
                ENDPIECE effect2_9
                PIECE   claim3_3
                btst    #3,WS_CLAIM+CL_EXPLICIT(a6)
                beq.w   .release3
                bsr.w   ymxr_restore3
                bra.w   .done3
                ENDPIECE claim3_3
                PIECE   effect3_9
.release3:      RELEASE 3,$FFFFFA1D,$0F,$FFFFFA09,5
                UNHOOK  3
.done3:
                ENDPIECE effect3_9
                move.w  (sp)+,sr
; The chip is reset for the next tune. A row only writes the registers that it
; sets (SPEC.md 4), so a tune whose first row leaves out a register would play
; with the value of the tune before it. This matters most for the envelope
; shape. A write to it starts the envelope again, so a tune that sets it late
; would play with the old shape until then.
;
; The three volumes are cleared first, so that the other writes cannot be
; heard. Then the mixer turns each channel off, and every other register
; becomes 0. Bits 7 and 6 of the mixer are the directions of the two ports,
; and on the ST both must be 1 (SPEC.md 1.4.2), so the loop leaves it out.
;
; A long write selects the register and writes it in one instruction, so an
; interrupt of the host cannot come between the two.
                move.l  #$08000000,YM_SELECT.w
                move.l  #$09000000,YM_SELECT.w
                move.l  #$0A000000,YM_SELECT.w
                move.l  #$0700FF00,YM_SELECT.w  ; $3F, each channel off,
                                                ; together with the port
                                                ; directions
                moveq   #13,d0
.hush:          cmp.w   #7,d0                   ; the mixer is written
                beq.s   .mixer                  ; already
                move.l  d0,d1
                swap    d1
                lsl.l   #8,d1                   ; the register in the select
                move.l  d1,YM_SELECT.w          ; byte, the value zero
.mixer:         dbra    d0,.hush
                .if     YMXR_AEOI
                move.b  WS_VECTOR(a6),MFP_VECTOR.w
                .endif
                movea.l (sp)+,a6
                rts
