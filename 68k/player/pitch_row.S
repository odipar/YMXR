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
