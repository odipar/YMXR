; stop.S - YMXR_stop: the implicit timers released, the explicit timers
; the player has restored, and the chip silenced.

YMXR_stop:
                move.l  a6,-(sp)
                movea.l a0,a6
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                .if     YMXR_BUFFERED
                bsr.w   ymxr_unring             ; the frames not yet played
                .endif
; Each release of an implicit timer, with the write-back of its hook, is
; a piece of its effect's block; each restore of an explicit timer, a
; piece of the effect's claims block, where the player has the timer, and
; it leaves an explicit timer the host has as it is (play.S,
; ymxr_restore0; SPEC.md 4.7).
                PIECE   claim0_3
                btst    #0,WS_CLAIM+CL_EXPLICIT(a6)
                beq.w   .release0
                .if     YMXR_BUFFERED
                bsr.w   ymxr_xrest0            ; as the play call claimed it
                .else
                bsr.w   ymxr_restore0
                .endif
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
                .if     YMXR_BUFFERED
                bsr.w   ymxr_xrest1            ; as the play call claimed it
                .else
                bsr.w   ymxr_restore1
                .endif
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
                .if     YMXR_BUFFERED
                bsr.w   ymxr_xrest2            ; as the play call claimed it
                .else
                bsr.w   ymxr_restore2
                .endif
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
                .if     YMXR_BUFFERED
                bsr.w   ymxr_xrest3            ; as the play call claimed it
                .else
                bsr.w   ymxr_restore3
                .endif
                bra.w   .done3
                ENDPIECE claim3_3
                PIECE   effect3_9
.release3:      RELEASE 3,$FFFFFA1D,$0F,$FFFFFA09,5
                UNHOOK  3
.done3:
                ENDPIECE effect3_9
                move.w  (sp)+,sr
; The chip left as the next tune finds it. A row sets the registers it
; names alone (SPEC.md 4), so a tune whose first row leaves one
; unset would read the register the tune before it wrote: the envelope
; shape reaches furthest, since writing it retriggers the generator and
; a tune that sets it late runs on the shape the tune before it left.
; The three
; voices go first, so the rest is written into silence, then every
; register is zero and the mixer has each channel off. A long write
; selects and writes in one bus operation, so these are outside the
; mask a host's interrupts reach the chip through.
                move.l  #$08000000,YM_SELECT.w
                move.l  #$09000000,YM_SELECT.w
                move.l  #$0A000000,YM_SELECT.w
                moveq   #13,d0
.hush:          move.l  d0,d1
                swap    d1
                lsl.l   #8,d1                   ; the register in the select
                move.l  d1,YM_SELECT.w          ; byte, the value zero
                dbra    d0,.hush
                move.l  #$0700FF00,YM_SELECT.w  ; $3F, each channel off,
                                                ; beside the port directions
                .if     YMXR_AEOI
                move.b  WS_VECTOR(a6),MFP_VECTOR.w
                .endif
                movea.l (sp)+,a6
                rts
