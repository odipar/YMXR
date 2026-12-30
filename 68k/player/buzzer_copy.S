; buzzer_copy.S - an effect on R13 (buzzer.S) in a tune with copy from frame.

                PIECE   buzzercopy_3
ymxr_ekaim:     lea     ymxr_ekbra(pc),a5
                lea     k_13(pc),a4
                bra.w   ymxr_eaim
ymxr_ekbra:     dc.w    $6000,ymxr_ekskip-k_13-2
; The register steps of copy from frame, after such a start. The three go into
; the frame values, and those that belong to the ticks into their handler.
                .macro  EKEPT   rn,at
                .if     YMXR_CODED
                move.w  BS_WORDS+22+\at(a2),d1
                .if     \rn<>13
                btst    #14,d1                  ; the row sets it
                beq.s   .no\~
                .endif
                .else
                move.w  \at+ymxr_ewords(pc),d1
                beq.s   .no\~
                .endif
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
; ymxr_ekmask: writes the registers that the row before left to the ticks of
; copy from frame in ymxr_evmask, R8 to R10 in bits 0 to 2. a4 is clobbered.
ymxr_ekmask:    tst.b   WS_EFFECTS(a0)
                bpl.s   .none
                lea     ymxr_evmask(pc),a4
                move.b  ymxr_cmask(pc),(a4)
.none:          rts

; ymxr_ekinit: no row has left a register to the ticks. a1 is clobbered.
ymxr_ekinit:    lea     ymxr_cmask(pc),a1
                clr.w   (a1)
                rts
                ENDPIECE buzzercopy_3
