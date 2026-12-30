; restart.S - the start of the envelope before a timer whose ticks write R13
; (SPEC.md 4.3.4), in the blocks `restart` and `restart0` to `restart3`.
;
; ymxr_restart: starts the envelope before the timer whose ticks write R13
; (SPEC.md 4.3.4). A row that resets the timer calls it between the stop and
; the select (effect.S). If the row sets R13 and the target of the effect
; includes that register, this writes the envelope period of the row and R13.
;
; The register steps come after the steps of all four effects. With the write
; of R13 there, the envelope would restart up to a frame's work after the
; timer. The first tick would then come at another place of its cycle, and
; until the restart no tick would cut the cycle that runs.
;
; Byte 11 of the bound tune has the effects with such a row (BINARIES.md 1.1),
; and init aims only their branches at this code. A tune with copy from frame
; on R11, R12 or R13 has none. Its rows write the three in the register steps,
; where such a value goes to the ticks (4.4).
;
; The step of R13 is then left out in this frame. In the player without the
; ring, this routine writes a branch over that step, and ymxr_shaped (play.S)
; writes the test back. With the ring, the words are in the register block, of
; which R13 is the last. The block then has one word less. With slots of code,
; ymxr_benv (buffer.S) does this at play.
;
; a0 is the workspace, a1 the row, a2 the chip or the slot, and a3 the record
; of the effect. d2 is kept; d0, d1, d3, d4, a3 and a4 are clobbered.
;
; The entry of effect e is ymxr_restart<e>. It returns to _sel of the effect.
                .macro  RESTARTS fx,tick,env
                EPIECE  restart,_1,\fx
\{env}:         lea     \fx(a0),a3
                bsr.w   ymxr_restart
                bra.w   \{tick}_sel
                EENDPIECE restart,_1,\fx
                .endm
                RESTARTS WS_FX,ymxr_tick0,ymxr_restart0
                RESTARTS WS_FX+FX_SIZE,ymxr_tick1,ymxr_restart1
                RESTARTS WS_FX+FX_SIZE+FX_SIZE,ymxr_tick2,ymxr_restart2
                RESTARTS WS_FX+FX_SIZE+FX_SIZE+FX_SIZE,ymxr_tick3,ymxr_restart3
                PIECE   restart_2
ymxr_restart:
e_13            equ     *
                move.b  $7FFF(a1),d1
                bpl.s   .out
                move.b  FX_TARGET(a3),d0
                cmp.b   #13,d0                  ; setR13
                beq.s   .ticks
                cmp.b   #21,d0                  ; setBuzzer
                beq.s   .ticks
                cmp.b   #34,d0                  ; pitchBuzzer
                bne.s   .out
.ticks:
                .if     YMXR_CODED
                ECALL   ymxr_benv
                .else
                .if     YMXR_ROWS
                lea     BS_COUNT-BS_CODE(a1),a4 ; the block, as ymxr_benv
                move.w  (a4)+,d1
.word:          addq.w  #6,d1
                bgt.s   .out
                move.w  (a4)+,d0
                cmp.w   #$0B00,d0
                bcs.s   .word
                movep.w d0,(a2)
                cmp.w   #$0D00,d0
                bcs.s   .word
                tst.w   d1
                bne.s   .out
                .if     YMXR_MAP
                tst.b   WS_EFFECTS(a0)
                bmi.s   .copies
                .endif
                addq.w  #6,BS_COUNT-BS_CODE(a1)
                .else
                move.b  d1,d3                   ; the shape, with the bits for
e_11            equ     *
                move.b  $7FFF(a1),d1            ; a 0 in R11 and in R12
                bne.s   .fine
                btst    #6,d3
                beq.s   .nofine
.fine:          move.w  #$0B00,d0
                move.b  d1,d0
                movep.w d0,(a2)
.nofine:
e_12            equ     *
                move.b  $7FFF(a1),d1
                bne.s   .coarse
                btst    #5,d3
                beq.s   .nocoarse
.coarse:        move.w  #$0C00,d0
                move.b  d1,d0
                movep.w d0,(a2)
.nocoarse:      move.w  #$0D00,d0
                move.b  d3,d0
                movep.w d0,(a2)
                .if     YMXR_MAP
                tst.b   WS_EFFECTS(a0)
                bmi.s   .copies
                .endif
                lea     ymxr_shape(pc),a3
                move.w  #$6000+ymxr_shaped-ymxr_shape-2,(a3)    ; bra.s
                .endif
                .endif
.out:           rts
                .if     YMXR_MAP&(YMXR_CODED=0)
; A tune that copies from frame has other register steps (play.S, ymxr_cregs).
.copies:        lea     ymxr_cshape(pc),a3
                move.w  #$6000+ymxr_cshaped-ymxr_cshape-2,(a3)  ; bra.s
                rts
                .endif
; For each effect, from effect 3 down: the branch before the select, from
; ymxr_frame, and its displacement with and without the restart.
                .macro  RESTARTAT tick,env
                dc.w    \{tick}_env-ymxr_frame+2
                dc.w    \env-\{tick}_env-2
                dc.w    \{tick}_sel-\{tick}_env-2
                .endm
ymxr_restarts:  RESTARTAT ymxr_tick3,ymxr_restart3
                RESTARTAT ymxr_tick2,ymxr_restart2
                RESTARTAT ymxr_tick1,ymxr_restart1
                RESTARTAT ymxr_tick0,ymxr_restart0
                ENDPIECE restart_2
