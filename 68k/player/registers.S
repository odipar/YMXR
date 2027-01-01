                .if     YMXR_CODED|YMXR_ROWS
; The register block of the slot at a2: a3 is the next word, and d3 is -6
; times the number of words. In a tune that syncs a voice, init writes a
; branch over the lea, to the register steps of the sync (sync.S,
; ymxr_syncinit).
                lea     BS_WORDS(a2),a3
                moveq   #0,d3
                .endif
                TONE    _0,_1,$0000,$0100
                TONE    _2,_3,$0200,$0300
                TONE    _4,_5,$0400,$0500
                .if     YMXR_ROWS
ymxr_bskip:     nop                             ; sync init writes the offset
                nop
                .endif
; Steps 2 and 3: the noise period and the envelope period. After R0 to R5,
; the register steps of the sync continue here (sync.S).
;
; The bytes of the envelope period do not have a set bit. One is written if it
; is not 0, or if its bit in the shape column is set, which means that 0 is
; the value. In most rows R11, R12 and the shape are all 0, and one test covers
; the three. The test of R11 comes first, because more rows set R11 than the
; other two. d2 is the shape from here to step 6.
;
; In a tune that never sets the three, init writes branches past steps 3 and 6
; (ymxr_envinit).
ymxr_noise:     WRITE   _6,$0600
                READ2   _13
                READ    _11
                bne.s   ymxr_envfine
                QREAD   _12
                or.b    d2,d1
                beq.s   ymxr_volumes            ; the row leaves all three
                moveq   #0,d1                   ; the value, if bit 6 is set
                btst    #6,d2
                beq.s   ymxr_envcoarse
ymxr_envfine:   move.w  #$0B00,d0
                move.b  d1,d0
                YMB     d0
ymxr_envcoarse: RESERVED _12,5,$0C00
; Step 4: the volumes.
ymxr_volumes:   WRITE   _8,$0800
                WRITE   _9,$0900
                WRITE   _10,$0A00
; Step 5: the mixer, with the port directions of the host.
                READ    _7
                bpl.s   ymxr_shape
ymxr_mixer:     move.w  #$0700|YM_PORTS,d0
                or.b    d1,d0
                YMB     d0
; Step 6: the shape, which was read into d2 above. If the row leaves this
; column 0, the set bit is 0 and the register keeps its value.
ymxr_shape:     tst.b   d2
                bpl.s   ymxr_stepped
                move.w  #$0D00,d1
                move.b  d2,d1
                YMB     d1
ymxr_stepped    equ     *
                .if     YMXR_ROWS
                move.w  d3,BS_COUNT(a2)
ymxr_bkeep:     bra.s   ymxr_bkept              ; nop for a block without a copy
                .endif
