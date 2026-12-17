; buffer.S - the buffered player's play call (BINARIES.md 2.12), which
; executes one slot of the ring the advance (play.S, YMXR_advance) wrote,
; the routines a slot's code calls, and init's set-up of the ring.
;
; A slot is the address of its register block, the index of the slot
; after it, the block, and the 68000 code of the frame's other writes.
; The play call runs the code with a0 the workspace, a3 the slot, a4
; ymxr_bbase, 32,768 bytes past the core's first byte, which the code
; addresses the core's routines and data from, so a displacement reaches
; 65,536 bytes of the core, and a5 the address the code's last
; instruction, jmp (a5), returns to; a routine the code calls keeps a0
; and a3 to a5. Then it writes the block to the chip, as the player
; without the ring writes the register steps, and moves the read index to
; the slot after it.
ymxr_bbase      equ     ymxr_base+32768

; The ring is empty: where an advance runs, the play call returns with
; the chip and the timers as they are; otherwise it runs the advance for
; a frame and executes that frame.
ymxr_bempty:
ymxr_bsy5:      tst.b   ($12345678).l           ; busy
                bne.w   ymxr_breturn
                move.l  a0,-(sp)
                bsr.w   YMXR_advance
                movea.l (sp)+,a0
                tst.l   d0
                beq.w   ymxr_breturn
ymxr_bri5:      move.w  ($12345678).l,d0
                bra.w   ymxr_bframe

YMXR_play:
                .if     YMXR_PERF
                move.w  PERF_COLOUR.w,-(sp)     ; the background, kept
                BEAM                            ; before a tick can paint
                move.w  #PERF_FRAME,PERF_COLOUR.w
                .endif
ymxr_bri3:      move.w  ($12345678).l,d0        ; the read index
ymxr_bwi4:      cmp.w   ($12345678).l,d0        ; the write index
                beq.s   ymxr_bempty
ymxr_bframe:
ymxr_bfr2:      lea     ($12345678).l,a3        ; the ring's first byte
                adda.w  d0,a3                   ; the slot
                lea     ymxr_bbase(pc),a4
                lea     .back(pc),a5
                jmp     BS_CODE(a3)
.back:          lea     BS_COUNT(a3),a1
                lea     YM_SELECT.w,a2
                move.w  (a1)+,d0                ; -6 times the words
                jmp     .end(pc,d0.w)
                .rept   14
                move.w  (a1)+,d1
                movep.w d1,(a2)
                .endr
.end:
ymxr_bri4:      move.w  BS_NEXT(a3),($12345678).l   ; the read index past it
                .if     YMXR_PERF
                move.w  (sp),PERF_COLOUR.w      ; the load of the frame
                bsr.w   ymxr_loadb              ; (load.S), outside the two
                bra.s   ymxr_bar                ; bands
                .endif
ymxr_breturn:
                .if     YMXR_PERF
                moveq   #0,d0                   ; no frame: no turn
ymxr_bar:       move.w  #PERF_BAR,PERF_COLOUR.w ; the bar, burnt after the
                BURN                            ; call's writes
                move.w  (sp)+,PERF_COLOUR.w
                .endif
                moveq   #0,d0
                rts

; The code of the frame of the end of the tune: -1, the read index left
; at that frame, and no register written.
ymxr_bended:
                .if     YMXR_PERF
                move.w  (sp)+,PERF_COLOUR.w
                .endif
                moveq   #-1,d0
                rts

; The register block of a frame with claims, which the frame's code calls
; before its first claim (play.S, ymxr_clrun): the registers come before
; the claims (SPEC.md 4.2, steps 4 and 5). a5 then ends the frame's code
; past the block's write at .back. d0, d1, a1 and a2 clobbered.
ymxr_bregs:     lea     BS_COUNT(a3),a1
                lea     YM_SELECT.w,a2
                move.w  (a1)+,d0                ; -6 times the words
                jmp     .end(pc,d0.w)
                .rept   14
                move.w  (a1)+,d1
                movep.w d1,(a2)
                .endr
.end:           lea     ymxr_bri4(pc),a5
                rts

; A claim or a restore of the claim list at play, which a frame's code
; calls (play.S, ymxr_clrun): d1 0 to 3 the claim of that effect, 4 to 7
; the restore of effect d1 less 4 (play.S, ymxr_clto), a0 the workspace.
; d0 to d3 clobbered.
ymxr_bclaim:    movem.l a3/a6,-(sp)
                movea.l a0,a6
                add.w   d1,d1
                lea     ymxr_clto(pc),a3
                move.w  (a3,d1.w),d1
                jsr     (a3,d1.w)
                movem.l (sp)+,a3/a6
                rts


; The end of a writer: the vector, at the word address after the values,
; aimed at the handler a1, the level back, and the return past the
; values; with the deferred start, ymxr_paim's, a4 ymxr_bbase.
                .macro  PAIM
                .if     YMXR_DEFER
                jmp     ymxr_paim-ymxr_bbase(a4)
                .else
                move.l  a1,d0
                movea.w (a2)+,a1
                move.l  d0,(a1)
                move.w  (sp)+,sr
                jmp     (a2)
                .endif
                .endm
; PAIM of a writer whose window keeps the level in d1, a square's; with
; the deferred start, the effect's pass count at d5 (ymxr_sqpass) set to
; 0 in the window.
                .macro  PAIMD
                move.l  a1,d0
                movea.w (a2)+,a1
                move.l  d0,(a1)
                .if     YMXR_DEFER
                clr.b   0(a0,d5.w)              ; the pass count
                .endif
                move.w  d1,sr
                jmp     (a2)
                .endm

                .if     YMXR_DEFER
; The end of a writer with the deferred start (PAIM): the vector, at the
; word address after the values, aimed at the handler a1; the level
; back; and the return past the values. At a start the effect's pass
; count (ticks.S, PASSEND), at the vector's bits (equates.S, WS_NPASS),
; is set to 0 in the window, as the installer sets it at a deferred
; start. A move of a running source to another handler (ymxr_brecut)
; keeps the count: its word address is 2 past the vector's, bit 1 set
; (ymxr_bkmv, .fwide, .general). d0 and d1 clobbered.
ymxr_paim:      move.l  a1,d0
                movea.w (a2)+,a1
                move.w  a1,d1
                lsr.w   #2,d1                   ; bit 1 into C: a move
                bcs.s   .moved
                move.l  d0,(a1)
                and.w   #9,d1
                lea     WS_NPASS(a0),a1
                clr.b   (a1,d1.w)
                move.w  (sp)+,sr
                jmp     (a2)
.moved:         move.l  d0,-2(a1)
                move.w  (sp)+,sr
                jmp     (a2)
                .endif

; The writers of a start (effect.S), which a frame's code calls with the
; start's values after the call. A writer pops the address of the
; values, opens the start's window, writes the values into the handler,
; aims the vector at it and puts the level back. The general handler's,
; a square's and the several columns' writers have two entries: the
; first reads the row the place is at (ymxr_prow), and the second, with
; a 0 after its name, writes the source from row 0. A square's writer has
; a third entry, ymxr_psh, for a start after a square of the effect. d0,
; d1, d3 to d5, a1 and a2 clobbered.

; The general handler of each effect, \tick, whose vector is at
; \vector: its register in a word's low byte, its place at row 0, its
; loop word and its loop cell. \row is 1 where the row d3 is added to
; the place.
                .macro  PTICK   row,tick,vector
                lea     \tick-ymxr_bbase(a4),a1    ; past the reach of pc
                move.w  (a2)+,d0
                move.b  d0,TICK_SEL(a1)
                .if     YMXR_PCREL
                .if     \row
                move.w  (a2)+,d0
                add.w   d3,d0
                move.w  d0,TICK_PTR(a1)
                .else
                move.w  (a2)+,TICK_PTR(a1)
                .endif
                move.l  (a2)+,TICK_CELL-2(a1)   ; the loop word and the cell
                .else
                .if     \row
                move.l  (a2)+,d0
                add.l   d3,d0
                move.l  d0,TICK_PTR(a1)
                .else
                move.l  (a2)+,TICK_PTR(a1)
                .endif
                move.w  (a2)+,TICK_CELL-2(a1)
                move.l  (a2)+,TICK_CELL(a1)
                .endif
                move.l  a1,\vector.w
                .if     YMXR_DEFER
                clr.b   WS_NPASS+((\vector>>2)&9)(a0) ; the pass count
                .endif
                move.w  d1,sr
                jmp     (a2)
                .endm
; The two entries of an effect's general handler (effect.S): \{tick}_pt
; reads the row at play, and \{tick}_pz writes the source from row 0,
; PT_ZERO bytes past it.
                .macro  PTFX    tick,vector
\{tick}_pt:     movea.l (sp)+,a2
                move.w  sr,d1
                ori.w   #$0700,sr
                bsr.w   ymxr_prow
                PTICK   1,\tick,\vector
\{tick}_pz:     movea.l (sp)+,a2
                move.w  sr,d1
                ori.w   #$0700,sr
                PTICK   0,\tick,\vector
                .endm
                PTFX    ymxr_tick0,$134
                PTFX    ymxr_tick1,$110
                PTFX    ymxr_tick2,$120
                PTFX    ymxr_tick3,$114
PT_ZERO         equ     ymxr_tick0_pz-ymxr_tick0_pt
                .if     ((ymxr_tick1_pz-ymxr_tick1_pt)<>PT_ZERO)|((ymxr_tick2_pz-ymxr_tick2_pt)<>PT_ZERO)|((ymxr_tick3_pz-ymxr_tick3_pt)<>PT_ZERO)
                .error  "an effect's general handler's entries are apart by another length"
                .endif

; A square: the handler's address, its register and the two rows'
; difference, a byte each, the marker and the first row, a byte each,
; of which an odd row selects the marker, and the vector's word address.
; The row is read before the window (ymxr_prowo), and the window reads
; the place again: where a tick moved it, the row is read in the window.
; With the deferred start, the square's entries set d5 before the window
; (ymxr_sqpass).
ymxr_ps:        movea.l (sp)+,a2
                move.l  a2,d2                   ; the values, for a second read
                bsr.w   ymxr_prowo
                .if     YMXR_DEFER
                bsr.s   ymxr_sqpass
                .endif
                move.w  sr,d1
                ori.w   #$0700,sr
                tst.l   d4
                bpl.s   .place
                cmp.b   (a1),d0                 ; a square's immediate
                beq.s   .row
                bra.s   .moved
.place:
                .if     YMXR_PCREL
                cmp.w   (a1),d0
                .else
                cmp.l   (a1),d0
                .endif
                beq.s   .row
.moved:         movea.l d2,a2
                .if     YMXR_DEFER
                move.w  d5,d2                   ; d5 past ymxr_prow
                bsr.w   ymxr_prow
                move.w  d2,d5
                .else
                bsr.w   ymxr_prow
                .endif
.row:           movea.l (a2)+,a1
                move.b  (a2)+,SQ_SEL(a1)
                move.b  (a2)+,SQ_MASK(a1)
                btst    #0,d3
                beq.s   .first
                move.b  (a2),SQ_VAL(a1)
                addq.l  #2,a2
                PAIMD
.first:         move.b  1(a2),SQ_VAL(a1)
                addq.l  #2,a2
                PAIMD
                .if     YMXR_DEFER
; The offset in the workspace of the pass count of a square's effect
; (equates.S, WS_NPASS) in d5, out of the vector's word address 8 bytes
; into the square's values at a2. A move of a running source (ymxr_paim)
; ends in a handler other than a square, so a square's word address has
; bit 1 at 0.
ymxr_sqpass:    move.w  8(a2),d5
                lsr.w   #2,d5
                and.w   #9,d5
                add.w   #WS_NPASS,d5
                rts
                .endif
; A start after a square of the effect, in a row with bit 5 of the
; control byte at 0: ymxr_ps0's values, and the row out of the square the
; start writes, which is the running handler: the marker where bit 7 of
; its immediate is set, as ymxr_prow reads a running square.
ymxr_psh:       movea.l (sp)+,a2
                .if     YMXR_DEFER
                bsr.s   ymxr_sqpass
                .endif
                move.w  sr,d1
                ori.w   #$0700,sr
                movea.l (a2)+,a1
                tst.b   SQ_VAL(a1)
                bpl.s   ymxr_psrow0
                move.b  (a2)+,SQ_SEL(a1)
                move.b  (a2)+,SQ_MASK(a1)
                move.b  (a2),SQ_VAL(a1)
                addq.l  #2,a2
                PAIMD
ymxr_ps0:       movea.l (sp)+,a2
                .if     YMXR_DEFER
                bsr.s   ymxr_sqpass
                .endif
                move.w  sr,d1
                ori.w   #$0700,sr
                movea.l (a2)+,a1
ymxr_psrow0:    move.b  (a2)+,SQ_SEL(a1)
                move.b  (a2)+,SQ_MASK(a1)
                move.b  1(a2),SQ_VAL(a1)
                addq.l  #2,a2
                PAIMD

; One column of a handler of several columns, \k from 0: its register in
; a word's low byte, its place at row 0, to which the row d3 is added,
; and its loop cell, d1 bytes and \k columns of cells into the handler.
                .macro  PWCOL   k
                move.w  (a2)+,d0
                move.b  d0,(\k*BW_COL)+TICK_SEL(a1)
                .if     YMXR_PCREL
                move.w  (a2)+,d0
                add.w   d3,d0
                move.w  d0,(\k*BW_COL)+TICK_PTR(a1)
                move.w  (a2)+,(\k*CELL_STRIDE)(a1,d1.w)
                .else
                move.l  (a2)+,d0
                add.l   d3,d0
                move.l  d0,(\k*BW_COL)+TICK_PTR(a1)
                move.l  (a2)+,(\k*CELL_STRIDE)(a1,d1.w)
                .endif
                .endm

; A handler of several columns, or the counted handler: the handler's
; address; the offset of its cells; -BW_BLOCK times the columns; each
; column's values from the last to the first; the loop word; the offset
; of the last row's place, 0 where the handler has none, and that place;
; and the vector's word address.
ymxr_pw:        movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                bsr.w   ymxr_prow
                bra.s   ymxr_pw1
ymxr_pw0:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                moveq   #0,d3
ymxr_pw1:       movea.l (a2)+,a1
                move.w  (a2)+,d1
                move.w  (a2)+,d0
                jmp     ymxr_pwend(pc,d0.w)
                PWCOL   2
                PWCOL   1
ymxr_pwc0:      PWCOL   0
ymxr_pwend:     move.w  (a2)+,-2(a1,d1.w)       ; the loop word
                move.w  (a2)+,d0
                beq.s   .aim
                move.w  (a2)+,0(a1,d0.w)        ; the last row's place
.aim:           PAIM
BW_BLOCK        equ     ymxr_pwend-ymxr_pwc0

                .if     YMXR_MAP
; A start or a recut under a cut 1 to 127 (cut.S) on the counted kind of
; the identity: after the call the values ymxr_prow reads, then F and L
; as longs (ymxr_pcut), then ymxr_pw's values with each place at row F.
ymxr_pwk:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                bsr.w   ymxr_prow
                bsr.s   ymxr_pcut
                bra.s   ymxr_pw1

; The place under the cut F to L, the two longs at a2 (SPEC.md 1.11.2):
; the row d3 where F <= d3 <= L, and row F otherwise, as rows past F in
; d3. d4 and d5 clobbered; a2 past the longs.
ymxr_pcut:      move.l  (a2)+,d4                ; F
                move.l  (a2)+,d5                ; L
                cmp.l   d5,d3
                bhi.s   .first
                sub.l   d4,d3
                bcc.s   .in
.first:         moveq   #0,d3
.in:            rts

; A start under a cut 1 to 127 on cnt, the counted kind of one column of
; the identity: ymxr_pn at the running row, after the values ymxr_prow
; reads and F and L (ymxr_pcut), and ymxr_pn0 at row F. Then the
; handler's address, its register in a word's low byte, its place at row
; F, its loop word, its loop cell, the last row's place and the vector's
; word address.
; ymxr_pn reads the row before the window (ymxr_prowo), and the window
; reads the place again: where a tick moved it, the row is read in the
; window.
ymxr_pn:        movea.l (sp)+,a2
                move.l  a2,d2                   ; the values, for a second read
                bsr.w   ymxr_prowo
                move.l  d4,d1                   ; below 0 for a square
                bsr.s   ymxr_pcut
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                tst.l   d1
                bpl.s   .place
                cmp.b   (a1),d0                 ; a square's immediate
                beq.s   ymxr_pn1
                bra.s   .moved
.place:
                .if     YMXR_PCREL
                cmp.w   (a1),d0
                .else
                cmp.l   (a1),d0
                .endif
                beq.s   ymxr_pn1
.moved:         movea.l d2,a2
                bsr.w   ymxr_prow
                bsr.s   ymxr_pcut
                bra.s   ymxr_pn1
ymxr_pn0:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                moveq   #0,d3
ymxr_pn1:       movea.l (a2)+,a1
                move.w  (a2)+,d0
                move.b  d0,TICKC_SEL(a1)
                .if     YMXR_PCREL
                move.w  (a2)+,d0
                add.w   d3,d0
                move.w  d0,TICKC_PTR(a1)
                move.l  (a2)+,TICKC_CELL-2(a1)  ; the loop word and the cell
                .else
                move.l  (a2)+,d0
                add.l   d3,d0
                move.l  d0,TICKC_PTR(a1)
                move.w  (a2)+,TICKC_CELL-2(a1)
                move.l  (a2)+,TICKC_CELL(a1)
                .endif
                move.w  (a2)+,TICKC_LASTP(a1)
                PAIM

; The test of a recut's testing entry (#473, decision 18), inside the
; recut's window, before the writer's values: the control register's word
; address, the length of the values, and the timer's bits, a word and two
; bytes. Where the timer's bits are 0 the stopped timer keeps its handler
; and its cut, as the plain frame leaves them, and the entry returns past
; the values. d0, d1 and a1 clobbered.
                .macro  PTEST
                movea.w (a2)+,a1                ; the control register
                move.b  (a2)+,d1                ; the length of the values
                move.b  (a1),d0
                and.b   (a2)+,d0                ; the timer's bits
                bne.s   .on\~
                ext.w   d1
                adda.w  d1,a2
                move.w  (sp)+,sr
                jmp     (a2)
.on\~:
                .endm

; PTEST before the window, at the level of the call: where the timer's
; bits are 0 the entry returns past the values and leaves every field as
; it is, as PTEST in a window before every tick of the frame. The test
; is one byte read, so a tick comes before it or after it. Where the bits
; are not 0, PTEST tests them again in the window.
                .macro  PTESTO
                movea.w (a2),a1                 ; the control register
                move.b  (a1),d0
                and.b   3(a2),d0                ; the timer's bits
                bne.s   .run\~
                move.b  2(a2),d1                ; the length of the values
                ext.w   d1
                lea     4(a2,d1.w),a2
                jmp     (a2)
.run\~:
                .endm

; A recut on cnt where cnt runs (ymxr_brecut): the handler's address, its
; place at row F and L - F, its loop word, its loop cell and the last
; row's place. The place stays at the running row where F to L includes
; it and moves to row F otherwise; the register and the vector keep
; their values. ymxr_pnct, the testing entry, has the test's values
; (PTEST) before them.
ymxr_pnct:      movea.l (sp)+,a2
                PTESTO
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                PTEST
                bra.s   ymxr_pnc1
ymxr_pnc:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
ymxr_pnc1:      movea.l (a2)+,a1
                .if     YMXR_PCREL
                move.w  TICKC_PTR(a1),d0
                sub.w   (a2)+,d0                ; the rows past row F
                cmp.w   (a2)+,d0
                bls.s   .in
                move.w  -4(a2),TICKC_PTR(a1)    ; row F
.in:            move.l  (a2)+,TICKC_CELL-2(a1)  ; the loop word and the cell
                .else
                move.l  TICKC_PTR(a1),d0
                sub.l   (a2)+,d0
                cmp.l   (a2)+,d0
                bls.s   .in
                move.l  -8(a2),TICKC_PTR(a1)
.in:            move.w  (a2)+,TICKC_CELL-2(a1)
                move.l  (a2)+,TICKC_CELL(a1)
                .endif
                move.w  (a2)+,TICKC_LASTP(a1)
                move.w  (sp)+,sr
                jmp     (a2)
                .endif

; The handler of one row: the handler's address, its register and the
; row, a byte each, and the vector's word address.
ymxr_pone:      movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                movea.l (a2)+,a1
                move.b  (a2)+,ONE_SEL(a1)
                move.b  (a2)+,ONE_VAL(a1)
                PAIM
; The handler of one row of each effect (effect.S, _one): the register
; and the row, a byte each, into the handler \one in bank 0, and the
; vector at \vector aimed at it.
                .macro  PONE    one,vector
                movea.l (sp)+,a2
                move.w  sr,d0
                ori.w   #$0700,sr
                lea     \one-ymxr_bbase(a4),a1  ; past the reach of pc
                move.b  (a2)+,ONE_SEL(a1)
                move.b  (a2)+,ONE_VAL(a1)
                move.l  a1,\vector.w
                .if     YMXR_DEFER
                clr.b   WS_NPASS+((\vector>>2)&9)(a0) ; the pass count
                .endif
                move.w  d0,sr
                jmp     (a2)
                .endm
ymxr_pone_effect0:
                PONE    ymxr_one0,$134
ymxr_pone_effect1:
                PONE    ymxr_one1,$110
ymxr_pone_effect2:
                PONE    ymxr_one2,$120
ymxr_pone_effect3:
                PONE    ymxr_one3,$114

                .if     YMXR_DEFER
; An arming (deferred.S, ymxr_arm): ymxr_parm, a writer of an armed
; start, which writes the armed handler, and ymxr_ptail, which writes the
; installer and the hook. ymxr_parm tests what the arming of the player
; without the ring tests before its writes: whether the effect's last
; hook is in place, and whether the vector names a handler of the bank
; the writer writes. Where either is true, or where G is other than 0,
; the arming runs at level 7 to the end of ymxr_ptail; otherwise at the
; level of the call, and ymxr_ptail masks interrupts for the hook's write
; alone.
;
; The test stays true to the end: only the play call writes a hook, so a
; hook out of place stays out of it; with the hook out of place the
; installer does not run, and it alone aims the vector at a handler of
; the bank (a late routine aims it at the handler the model runs, in the
; other bank); a tick of another effect writes the vector of that effect.
; So no tick reaches the handler the writer writes or the installer.
;
; ymxr_parm: after the call, the effect's offset in ymxr_timers, bit 0
; set for bank 1 and bit 1 where G is other than 0 (deferred.S,
; ymxr_eparm). The level of the call kept on the stack for ymxr_ptail.
; d0, d1, a1 and a2 clobbered.
ymxr_parm:      movea.l (sp)+,a2
                move.w  sr,-(sp)
                move.w  (a2)+,d1
                btst    #1,d1
                bne.s   .mask                   ; G
                movem.l d2/a3,-(sp)
                moveq   #-8,d2
                and.w   d1,d2                   ; the effect's offset
                lea     ymxr_timers-ymxr_bbase(a4),a3
                movea.w (a3,d2.w),a1            ; the vector
                move.l  (a1),d0                 ; the handler it names
                adda.w  4(a3,d2.w),a3           ; the installer
                lsr.w   #3,d2
                mulu    #FX_SIZE,d2
                lea     WS_FX+FX_HOOKW(a0),a1
                move.w  (a1,d2.w),d2            ; the branch of its last hook
                beq.s   .bank                   ; none written
                movea.l INST_BACKA(a3),a1
                cmp.w   (a1),d2
                beq.s   .live                   ; in place
.bank:          movem.l (sp)+,d2/a3
                lea     ymxr_tick0-ymxr_bbase(a4),a1
                sub.l   a1,d0                   ; past bank 0's head
                btst    #0,d1
                beq.s   .b0
                sub.l   #BANK,d0                ; past bank 1's
.b0:            cmp.l   #BANK,d0
                bcs.s   .mask
ymxr_parmo      equ     *                       ; the open arming's return
                jmp     (a2)
.live:          movem.l (sp)+,d2/a3
.mask:          ori.w   #$0700,sr
                jmp     (a2)

; The armed handler, which the writer writes (ymxr_parmt) and
; ymxr_ptail reads.
ymxr_parmh:     dc.l    0
; ymxr_ptail: the vector's word address; the installer's address; its
; count and its select at the timer's bits, a byte each; the select's
; offset in the installer; its skip word; then the hook's address, or 0
; for a replacement, where the hook stays; the branch the hook writes; a
; word other than 0 where the running handler is a square, whose other
; row the hook's eori reads (SQ_HMASK); and the offset in the workspace
; of the record's FX_HOOKW, which keeps the branch for the stop (ticks.S,
; UNHOOK). The installer and the word the hook replaces written, then the
; hook at level 7, and the level of ymxr_parm's call back. d0, d1, d3,
; d4, a1 and a2 clobbered.
ymxr_ptail:     movea.l (sp)+,a2
                addq.l  #2,a2                   ; the vector
                movea.l (a2)+,a1                ; the installer
                move.l  ymxr_parmh-ymxr_bbase(a4),INST_VEC(a1)
                move.b  (a2)+,INST_CNT(a1)
                move.b  (a2)+,d0
                move.w  (a2)+,d1
                move.b  d0,0(a1,d1.w)           ; the select
                move.w  (a2)+,INST_SKIP(a1)
                move.l  (a2)+,d1                ; the hook's address
                beq.s   .kept
                move.l  d1,INST_BACKA(a1)
                move.l  a1,d4
                movea.l d1,a1
                move.w  (a2)+,d3                ; the branch
                tst.w   (a2)+
                beq.s   .word
                move.b  SQ_MASK-SQ_LAST(a1),SQ_HMASK-SQ_LAST(a1)
.word:          move.w  (a1),d0                 ; the word the hook replaces
                exg     d4,a1
                move.w  d0,INST_BACKW(a1)
                movea.l d4,a1
                move.w  (a2)+,d1
                move.w  d3,0(a0,d1.w)           ; FX_HOOKW
                ori.w   #$0700,sr
                move.w  d3,(a1)                 ; the hook
                move.w  (sp)+,sr
                jmp     (a2)
.kept:          move.w  (sp)+,sr
                jmp     (a2)
; A drop (deferred.S, ymxr_pend): the hooked word written back, out of
; the installer whose address is after the call.
ymxr_pdrop:     movea.l (sp)+,a2
                movea.l (a2)+,a1
                move.w  INST_BACKW(a1),d0
                movea.l INST_BACKA(a1),a1
                move.w  d0,(a1)
                jmp     (a2)

; The arming's tail where the model puts the last-row tick of the running
; source within G of the play call (#473, decision 1; ymxr_bnarm): the
; values of ymxr_ptail with the hook's always, then the offset of the
; effect in ymxr_timers in a byte and m_s in a byte, the effect's pass
; count once that tick has run (ticks.S, PASSEND), modulo 256. At level 7
; the count less m_s, modulo 256: below 128, the tick has run, and the
; installer's writes are made here (ymxr_pstart) in place of the hook; 128
; or more, the tick is to come, and the hook is written. A tick the
; window latches has yet to run its handler, so the hook comes before it.
; The near rule arms here where a tick of the running timer is longer than
; G, and the tick is within G of the play call, so the count is a pass or
; two from m_s.
ymxr_ptailn:    movea.l (sp)+,a2
                addq.l  #2,a2                   ; the vector
                movea.l (a2)+,a1                ; the installer
                move.l  ymxr_parmh-ymxr_bbase(a4),INST_VEC(a1)
                move.b  (a2)+,INST_CNT(a1)
                move.b  (a2)+,d0
                move.w  (a2)+,d1
                move.b  d0,0(a1,d1.w)           ; the select
                move.w  (a2)+,INST_SKIP(a1)
                move.l  (a2)+,d1                ; the hook's address
                move.l  d1,INST_BACKA(a1)
                move.l  a1,d4
                movea.l d1,a1
                move.w  (a2)+,d3                ; the branch
                tst.w   (a2)+
                beq.s   .word
                move.b  SQ_MASK-SQ_LAST(a1),SQ_HMASK-SQ_LAST(a1)
.word:          move.w  (a1),d0                 ; the word the hook replaces
                moveq   #0,d1
                move.b  2(a2),d1                ; the effect's offset
                move.l  a1,-(sp)
                lea     ymxr_timers-ymxr_bbase(a4),a1
                move.w  (a1,d1.w),d5            ; its vector
                lsr.w   #2,d5
                and.w   #9,d5
                lea     WS_NPASS(a0),a1
                move.b  (a1,d5.w),d5            ; its pass count
                movea.l (sp)+,a1
                sub.b   3(a2),d5                ; less m_s
                bpl.s   .came
                move.w  d3,(a1)                 ; the hook
                bra.s   .back
.came:          addq.b  #1,WS_NARM(a0)          ; the tick came: the start
                move.w  d0,-(sp)                ; at play, the hook left out
                movea.l d4,a1
                bsr.s   ymxr_pstart
                move.w  (sp)+,d0
.back:          movea.l d4,a1
                move.w  d0,INST_BACKW(a1)
                move.w  (a2)+,d1
                move.w  d3,0(a0,d1.w)           ; FX_HOOKW
                addq.l  #2,a2
                move.w  (sp)+,sr
                jmp     (a2)

; The writes of an effect's installer at play, at level 7, in place of
; the tick that performs the start (#473, decision 1): the stop and the
; drop of the timer's latched tick where the start sets timerReset
; (INST_SKIP a nop), the count, the vector and the select, as the
; installer writes them (ticks.S, INSTALL), and the effect's pass count
; at 0, as the installer sets it. a1 the installer, d1 the effect's
; offset in ymxr_timers and in ymxr_pntab; d0 clobbered.
ymxr_pstart:    movem.l a2-a3/a5,-(sp)
                lea     ymxr_timers-ymxr_bbase(a4),a2
                adda.w  d1,a2                   ; the timer
                lea     ymxr_pntab(pc),a3
                adda.w  d1,a3                   ; its other registers
                movea.w 2(a2),a5                ; the control register
                cmp.w   #$4E71,INST_SKIP(a1)
                bne.s   .run
                move.b  3(a3),d0
                and.b   d0,(a5)                 ; the timer stopped
                movea.w (a3),a5
                move.b  2(a3),(a5)              ; its latched tick dropped
.run:           movea.w 4(a3),a5
                move.b  INST_CNT(a1),(a5)       ; the count
                movea.w (a2),a5
                move.l  INST_VEC(a1),(a5)       ; the vector
                move.w  a5,d0                   ; the pass count, at the
                lsr.w   #2,d0                   ; vector's bits (equates.S,
                and.w   #9,d0                   ; WS_NPASS)
                lea     WS_NPASS(a0),a5
                clr.b   (a5,d0.w)
                movea.w 2(a2),a5
                tst.b   7(a2)
                bpl.s   .alone
                move.b  (a5),d0                 ; the other timer's bits kept
                and.b   3(a3),d0
                or.b    INSTS_SEL(a1),d0
                move.b  d0,(a5)
                bra.s   .out
.alone:         move.b  INST_SEL(a1),(a5)       ; the select
.out:           movem.l (sp)+,a2-a3/a5
                rts

; The tests of an event near the start of the frame (#473, decision 1),
; at the head of its code (ymxr_bnmove), each with a word after the call:
; a value of the test in its high byte, and the effect's offset in
; ymxr_timers in its low byte. A switch's test: the vector against the
; armed handler, the installer's INST_VEC, as the player without the ring
; reads it (deferred.S, ymxr_pend); ymxr_pnatonce where the frame writes
; the effect's timer or vector, its value the count the running timer
; reloads, and otherwise ymxr_pnswitch, its value 0. A halt's test: the
; timer's select bits against 0; its value the count. Where the tick has
; not yet performed the event, the call performs it at once (ymxr_pnact),
; and the play call does not wait for the tick (#473, decision 28). d0 to
; d5, a1 and a2 clobbered.
ymxr_pnatonce:  moveq   #-1,d5                  ; a switch at once
                bra.s   ymxr_pnsw
ymxr_pnswitch:  moveq   #1,d5                   ; a switch
ymxr_pnsw:      movea.l (sp),a1
                move.b  (a1)+,d3                ; the count, or 0
                moveq   #0,d4
                move.b  (a1)+,d4                ; the effect's offset
                move.l  a1,(sp)
                lea     ymxr_timers-ymxr_bbase(a4),a1
                move.w  4(a1,d4.w),d0
                lea     0(a1,d0.w),a2           ; the installer
                move.l  INST_VEC(a2),d1         ; the armed handler
                adda.w  d4,a1                   ; the timer
                movea.w (a1),a2                 ; the vector
                cmp.l   (a2),d1
                bne.s   ymxr_pnact
                rts
                .endif
ymxr_pnhalt:    movea.l (sp),a1
                move.b  (a1)+,d3                ; the count
                moveq   #0,d4
                move.b  (a1)+,d4                ; the effect's offset
                move.l  a1,(sp)
                moveq   #0,d5                   ; a halt
                lea     ymxr_timers-ymxr_bbase(a4),a1
                adda.w  d4,a1                   ; the timer
                movea.w 2(a1),a2                ; the control register
                move.b  6(a1),d1                ; the select's bits
                move.b  (a2),d2
                and.b   d1,d2
                bne.s   ymxr_pnact
                rts

; Z where the event is performed: d5 0, a halt, the select bits d1 of the
; control register at a2 all 0; d5 1 or -1, a switch, the vector at a2
; the armed handler d1. d2 clobbered.
ymxr_pntest:    tst.b   d5
                bne.s   .switch
                move.b  (a2),d2
                and.b   d1,d2
                rts
.switch:        cmp.l   (a2),d1
                rts

; A (#473, decisions 1 and 28): the event performed at play, at level 7
; and with the timer's mask bit clear, so a timeout of the timer latches
; its tick and does not interrupt. The test again, then a pass: where the
; timer's tick is latched, the tick dropped, and either one timeout of a
; run before it counted off, or the tick that came run as the timer runs
; it; where it is not, a run of the tick before the timer's tick comes.
; A run pushes the return address and the status register as an
; interrupt pushes them, and jumps to the handler the vector selects. At
; most 32 runs, until the test is met.
;
; A halt ends with the timer stopped and its count reloaded from the
; test's value, as a halt at the tick leaves it (#473, decision 9). A
; switch's run leaves the installer's stop, count and select to the
; timer's tick (ticks.S, INSTALL, _play). Where runs before the tick have
; their timeouts to come, the vector is aimed at the effect's late
; routine (ymxr_late0 to ymxr_late3): it returns from the timeouts of the
; runs before the switch's, and at the switch's timeout makes the
; installer's writes and aims the vector at the armed handler, so the
; timer's ticks come where the model puts them. Where the switch's tick
; came, the installer's writes are made at play. A switch at once has its
; writes made at play, before the frame's, with the run, and each run
; before the timer's tick first starts the timer on the count it reloads
; (.now), as a timeout at the call leaves it: a start without the timer's
; reset leaves the timer running, and the timeout to come is then a
; period past the call and not a second tick (#479). Where the timer's
; tick performs the event before a run, the call leaves the event to it.
; Each act adds 1 to WS_NACT. d5 the kind, 0 a halt, 1 a switch and -1 a
; switch at once, d3 the test's value; a1 the timer's entry of
; ymxr_timers, d4 its offset; a2 and d1 the test's (ymxr_pntest). d0 to
; d3 and a1 clobbered.
ymxr_pnact:     move.w  sr,-(sp)
                ori.w   #$0700,sr
                addq.b  #1,WS_NACT(a0)
                movem.l d6-d7/a3/a5-a6,-(sp)
                move.b  d3,d7                   ; the test's value
                lea     ymxr_pntab(pc),a3
                adda.w  d4,a3                   ; the effect's registers
                movea.w (a3),a5                 ; the pending register
                move.b  8(a5),-(sp)             ; the mask register, kept
                move.b  2(a3),d0
ymxr_pnmask     equ     *                       ; (the rig: the writes of A)
                and.b   d0,8(a5)                ; the timer's bit clear
                .if     YMXR_DEFER
                tst.b   d5
                beq.s   .runs
                lea     ymxr_timers-ymxr_bbase(a4),a6
                adda.w  4(a1),a6                ; the installer
                swap    d7
                move.w  INST_SKIP(a6),d7        ; its skip, kept
                swap    d7
                tst.b   d5
                bmi.s   .runs                   ; at once
                move.w  #INST_PLAYW,d0
                tst.b   7(a1)
                bpl.s   .skip
                move.w  #INSTS_PLAYW,d0         ; a shared control register
.skip:          move.w  d0,INST_SKIP(a6)
.runs:
                .endif
                moveq   #0,d6                   ; the runs whose timeout is to come
                moveq   #31,d3
.again:         bsr.s   ymxr_pntest
                beq.s   .met
                move.b  2(a3),d0
                not.b   d0
                and.b   (a5),d0                 ; the timer's tick latched
                beq.s   .ahead
ymxr_pndrop     equ     *                       ; (the rig: the acknowledge)
                move.b  2(a3),(a5)              ; and dropped
                tst.b   d6
                beq.s   .run                    ; the tick that came
                subq.b  #1,d6                   ; a run's timeout
                bra.s   .again
.ahead:
                .if     YMXR_DEFER
                tst.b   d5
                bmi.w   .now
                .endif
                addq.b  #1,d6
.run:           bset    #8,d6                   ; a run made
                pea     .ticked(pc)
                move.w  sr,-(sp)
                movea.w (a1),a5                 ; the vector
                move.l  (a5),-(sp)              ; the running handler
                movea.w (a3),a5
                rts
.ticked:        dbra    d3,.again
                bra.s   .out                    ; the bound
.met:           btst    #8,d6
                beq.s   .out                    ; the timer's tick made it
                tst.b   d5
                bne.s   .switch
                movea.w 4(a3),a6
ymxr_pnload     equ     *
                move.b  d7,(a6)                 ; a halt: the count reloaded
                bra.s   .done
.switch:
                .if     YMXR_DEFER
                swap    d7
                move.w  d7,INST_SKIP(a6)        ; the skip back
                swap    d7
                tst.b   d5
                bmi.s   .done                   ; at once: the writes made
                tst.b   d6
                beq.s   .came
                lea     ymxr_pntab(pc),a5
                adda.w  6(a3),a5                ; the late routine
                move.b  d6,-8(a5)               ; the timeouts to its writes
                moveq   #-128,d0                ; the installer's writes
                cmp.w   #$4E71,INST_SKIP(a6)
                bne.s   .flags
                moveq   #-127,d0                ; and the reset
.flags:         move.b  d0,-7(a5)
                move.b  INST_CNT(a6),-6(a5)
                move.b  INST_SEL(a6),d0
                tst.b   7(a1)
                bpl.s   .sel
                move.b  INSTS_SEL(a6),d0
.sel:           move.b  d0,-5(a5)
                move.l  (a2),-4(a5)             ; the armed handler
                move.l  a5,(a2)                 ; the vector at the routine
                movea.w (a3),a5
                bra.s   .done
.came:          movea.l a6,a1                   ; the tick came: the writes
                move.w  d4,d1                   ; made here
                bsr.w   ymxr_pstart
                .endif
                bra.s   .done
.out:
                .if     YMXR_DEFER
                tst.b   d5
                beq.s   .done
                swap    d7
                move.w  d7,INST_SKIP(a6)        ; the skip back
                .endif
.done:          move.b  2(a3),d0
                not.b   d0
                and.b   (sp)+,d0
ymxr_pnback     equ     *
                or.b    d0,8(a5)                ; the timer's bit as it was
                movem.l (sp)+,d6-d7/a3/a5-a6
                move.w  (sp)+,sr
                rts
                .if     YMXR_DEFER
.now:           movea.w 2(a1),a5                ; at once: the timer as a
                move.b  (a5),d0                 ; timeout at the call leaves
                move.b  3(a3),d2                ; it, stopped,
ymxr_pnstop     equ     *
                and.b   d2,(a5)
                movea.w (a3),a5
ymxr_pnfall     equ     *
                move.b  2(a3),(a5)              ; its latched tick dropped,
                movea.w 4(a3),a5
ymxr_pncount    equ     *
                move.b  d7,(a5)                 ; the running count loaded
                movea.w 2(a1),a5
ymxr_pnstart    equ     *
                move.b  d0,(a5)                 ; and the select
                bra.w   .run
                .endif

; Each effect's registers beside ymxr_timers, 8 bytes an effect: the
; pending register and the byte that drops the timer's latched tick, the
; bits of the control register a stop keeps, the data register, and,
; with the deferred start, the offset of the effect's late routine from
; ymxr_pntab (ymxr_pnact).
                .macro  PNTAB   pend,drop,keep,data,late
                dc.w    \pend
                dc.b    \drop,\keep
                dc.w    \data
                .if     YMXR_DEFER
                dc.w    \late-ymxr_pntab
                .else
                dc.w    0
                .endif
                .endm
ymxr_pntab:     PNTAB   $FA0B,$DF,$F0,$FA1F,ymxr_late0     ; Timer A
                PNTAB   $FA0D,$EF,$F0,$FA25,ymxr_late1     ; Timer D
                PNTAB   $FA0B,$FE,$F0,$FA21,ymxr_late2     ; Timer B
                PNTAB   $FA0D,$DF,$0F,$FA23,ymxr_late3     ; Timer C

; The late routine of each effect, which ymxr_pnact aims the vector at
; where it runs a switch's tick before the timer's tick comes, and the
; values ymxr_pnact writes before it: the timeouts left, the routine's
; writes are made at the last; bit 7 set where the routine makes the
; installer's writes and bit 0 where it stops the timer first, as a
; start that sets timerReset does; the count; the select, shifted; and
; the handler the vector is aimed at with the writes. A timeout before
; the last returns at once. The routine runs at the timer's level, so a
; tick of the other timer of a shared control register does not come
; between its read and its write.
                .macro  LATE    name,ctrl,data,keep,ipr,bit,shared,vector
\{name}_v:      dc.b    0,0,0,0
                dc.l    0
\name:          move.l  a0,-(sp)
                lea     \{name}_v(pc),a0
                subq.b  #1,(a0)
                bne.s   \{name}_eoi             ; a run's timeout
                tst.b   1(a0)
                bpl.s   \{name}_vec
                btst    #0,1(a0)
                beq.s   \{name}_cnt
                andi.b  #\keep,\ctrl.w          ; the timer stopped
                move.b  #255-(1<<\bit),\ipr.w   ; and its latched tick dropped
\{name}_cnt:    move.b  2(a0),\data.w           ; the count
                .if     \shared
                move.w  d0,-(sp)
                move.b  \ctrl.w,d0              ; the other timer's bits kept
                and.b   #\keep,d0
                or.b    3(a0),d0
                move.b  d0,\ctrl.w
                move.w  (sp)+,d0
                .else
                move.b  3(a0),\ctrl.w           ; the select
                .endif
\{name}_vec:    move.l  4(a0),\vector.w         ; the armed handler
\{name}_eoi:
                .if     YMXR_AEOI=0
                move.b  #255-(1<<\bit),(\ipr+4).w
                .endif
                movea.l (sp)+,a0
                rte
                .endm
                .if     YMXR_DEFER
                LATE    ymxr_late0,$FFFFFA19,$FFFFFA1F,$F0,$FFFFFA0B,5,0,$134
                LATE    ymxr_late1,$FFFFFA1D,$FFFFFA25,$F0,$FFFFFA0D,4,1,$110
                LATE    ymxr_late2,$FFFFFA1B,$FFFFFA21,$F0,$FFFFFA0B,0,0,$120
                LATE    ymxr_late3,$FFFFFA1D,$FFFFFA23,$0F,$FFFFFA0D,5,1,$114
                .endif
                .if     YMXR_DEFER
                .if     YMXR_MAP
; The hook moved with a pending start's running source to another
; handler by a remap or a recut (deferred.S, ymxr_brehook), inside the
; window of the move: the word the hook replaced written back at the old
; site, and the hook written at the new one, whose word the installer
; keeps; where the two sites are one, a hook still there stays, and a
; loop word a recut wrote over it is kept and hooked again. The values:
; the installer's address, the new site's address, the branch the hook
; writes, and the offset in the workspace of the record's FX_HOOKW
; (ymxr_ptail). d0, d1, d3 to d5, a1 and a2 clobbered.
ymxr_prehook:   movea.l (sp)+,a2
                move.l  (a2)+,d4                ; the installer
                move.l  (a2)+,d1                ; the new site
                move.w  (a2)+,d3                ; the branch
                movea.l d4,a1
                move.w  INST_BACKW(a1),d5       ; the word at the old site
                movea.l INST_BACKA(a1),a1
                cmpa.l  d1,a1
                bne.s   .leave
                cmp.w   (a1),d3
                bne.s   .save
                addq.l  #2,a2                   ; hooked still
                jmp     (a2)
.leave:         move.w  d5,(a1)
                movea.l d1,a1
.save:          move.w  (a1),d5
                move.w  d3,(a1)                 ; the hook
                movea.l d4,a1
                move.l  d1,INST_BACKA(a1)
                move.w  d5,INST_BACKW(a1)
                move.w  (a2)+,d1
                move.w  d3,0(a0,d1.w)           ; FX_HOOKW
                jmp     (a2)
                .endif
; The writers of an armed start (deferred.S, ymxr_arm), with the values
; of the writers of a start, between ymxr_parm and ymxr_ptail: the writes
; at the level ymxr_parm leaves, and the handler into ymxr_parmh, where
; ymxr_ptail reads it, in place of the vector's aim; the vector keeps its
; value. ymxr_pga writes the general handler, out of the handler's
; address and ymxr_tick0_pz's values; ymxr_ps0a writes as ymxr_ps0,
; ymxr_ponea as ymxr_pone and ymxr_pw0a as ymxr_pw0; ymxr_pwa writes a
; handler of several columns, or counted, at the place, a long before
; ymxr_pw's values.
ymxr_pga:       movea.l (sp)+,a2
                movea.l (a2)+,a1
                move.w  (a2)+,d0
                move.b  d0,TICK_SEL(a1)
                .if     YMXR_PCREL
                move.w  (a2)+,TICK_PTR(a1)
                move.l  (a2)+,TICK_CELL-2(a1)   ; the loop word and the cell
                .else
                move.l  (a2)+,TICK_PTR(a1)
                move.w  (a2)+,TICK_CELL-2(a1)
                move.l  (a2)+,TICK_CELL(a1)
                .endif
                bra.s   ymxr_parmt
ymxr_ps0a:      movea.l (sp)+,a2
                movea.l (a2)+,a1
                move.b  (a2)+,SQ_SEL(a1)
                move.b  (a2)+,SQ_MASK(a1)
                move.b  1(a2),SQ_VAL(a1)
                addq.l  #2,a2
                bra.s   ymxr_parmt
ymxr_ponea:     movea.l (sp)+,a2
                movea.l (a2)+,a1
                move.b  (a2)+,ONE_SEL(a1)
                move.b  (a2)+,ONE_VAL(a1)
; The handler a1 into ymxr_parmh, and the return past the vector's word
; address.
ymxr_parmt:     move.l  a1,ymxr_parmh-ymxr_bbase(a4)
                addq.l  #2,a2
                jmp     (a2)
ymxr_pwa:       movea.l (sp)+,a2
                move.l  (a2)+,d3
                bra.s   ymxr_pw1a
ymxr_pw0a:      movea.l (sp)+,a2
                moveq   #0,d3
ymxr_pw1a:      movea.l (a2)+,a1
                move.w  (a2)+,d1
                move.w  (a2)+,d0
                jmp     ymxr_pwenda(pc,d0.w)
                PWCOL   2
                PWCOL   1
                PWCOL   0
ymxr_pwenda:    move.w  (a2)+,-2(a1,d1.w)       ; the loop word
                move.w  (a2)+,d0
                beq.s   ymxr_parmt
                move.w  (a2)+,0(a1,d0.w)        ; the last row's place
                bra.s   ymxr_parmt
                .endif

; The model's routines of a start that plays once, ymxr_mone to
; ymxr_mtimes, ahead of the play's routines of the lookup, whose calls
; of copy.S cross the pad the build writes past each piece.
;
; The model at a row of pass 3b (#473): a row that writes the timer of a
; followed source, or of source 0 after one, a control byte, a count or
; a stop (effect.S, ETAKE). At the row, frame r, before its writes, the
; model reads the timer at frame r's play call (ymxr_mat), the record
; keeps it, FX_MARK is MARK_ROW and FX_ROWF the row's flags, and 4 added
; to the high byte of WS_LEFT makes the pass of frame r + 1, which
; follows the timer from there (ymxr_mnew). ymxr_mtakek reads the flags
; off the control byte d2, set: its bits 7 to 5, the select, the
; timer's reset and the place's reset; ymxr_mtake has them in d0.b, and
; adds them to a row the model has read. With the lookup ymxr_mtakek
; reads every row without a start that reaches the control column
; (emits.S, ETAKEK), and where the row leaves the control column unset
; resolves a start the model has not read, FX_XN XN_START, at the rate
; it started with (#473, decision 19; ymxr_bres). A row that resets the
; timer and the place and sets a select other than 0, on a source that
; loops and an effect that defers a start, makes the following that of a
; start (ymxr_mlstart) without a read of the timer; under the near rule,
; G other than 0, it is a row as the others are. a3 the record; every
; register kept.
ymxr_mtakek:
                .if     YMXR_MAP
                tst.b   d2
                bmi.s   .set
                cmp.b   #MARK_RECUTS,FX_MARK(a3)
                bne.s   .back
                tst.b   FX_XN(a3)
                bmi.w   ymxr_bres
.back:          rts
.set:
                .endif
                move.l  d0,-(sp)
                .if     YMXR_DEFER
                cmp.b   #$E0,d2                 ; the timer and the place
                bcs.s   .flags                  ; reset
                btst    #3,FX_MARK(a3)          ; a source that loops, on an
                beq.s   .flags                  ; effect that defers a start
                tst.b   FX_DEFERS(a3)
                beq.s   .flags
                tst.w   WS_G(a0)                ; the pass count, which the
                bne.s   .flags                  ; near rule reads, runs on
                moveq   #7,d0                   ; a select of 0 stops it
                and.b   d2,d0
                beq.s   .flags
                sf      FX_AOK(a3)
                bsr.w   ymxr_mlfrom             ; followed as from a start
                bra.s   .kept
.flags:
                .endif
                moveq   #-32,d0                 ; bits 7 to 5
                and.b   d2,d0
                bsr.s   ymxr_mtake
.kept:          move.l  (sp)+,d0
                rts
; A count alone (emits.S, ECOUNT), before the row writes it. On a source
; that loops it makes FX_MARK 0 on an effect that defers no start, as
; ymxr_mat does. On one that does, with the timer counting, the pass of
; frame r + 1 reads the timer (ymxr_mtread): the record keeps the
; following, its mark and its count in FX_FHALT, unused under such a
; mark, and FX_ROWF has ROW_UNREAD. With a start pending it is a row of
; ymxr_mprow. Otherwise the count is a row as the others are. d0
; clobbered.
ymxr_mtcount:
                .if     YMXR_DEFER
                tst.b   FX_PENDING(a3)
                bne.w   ymxr_mprowc
                sf      FX_AOK(a3)
                .endif
                btst    #3,FX_MARK(a3)
                beq.s   .row
                .if     YMXR_DEFER
                tst.b   FX_DEFERS(a3)
                bne.s   .defers
                .endif
                clr.b   FX_MARK(a3)
                rts
                .if     YMXR_DEFER
.defers:        tst.b   FX_SELECT(a3)           ; stopped
                beq.s   .row
                move.b  FX_MARK(a3),FX_FHALT(a3)
                move.b  FX_COUNT(a3),FX_FHALT+1(a3)
                move.b  #ROW_COUNT+ROW_UNREAD,FX_ROWF(a3)
                move.b  #MARK_ROW,FX_MARK(a3)
                addq.b  #4,WS_LEFT(a0)
                rts
                .endif
.row:           moveq   #ROW_COUNT,d0
ymxr_mtake:     cmp.b   #MARK_ROW,FX_MARK(a3)
                beq.s   .or
                btst    #5,FX_MARK(a3)          ; MARK_LATE
                beq.s   .read
                bsr.w   ymxr_mlate
.read:          movem.l d0-d7/a1-a2/a4-a5,-(sp)
                bsr.w   ymxr_mat
                movem.l (sp)+,d0-d7/a1-a2/a4-a5
                cmp.b   #MARK_ROW,FX_MARK(a3)
                bne.s   .out
.or:            or.b    d0,FX_ROWF(a3)
.out:           rts

; A stop, a row of pass 3b with the flag ROW_STOP (effect.S, ETSTOP), on
; the record a3 whose FX_MARK is not 0. The record of a counting timer
; keeps its following: MARK_LATE is added to FX_MARK, FX_FHALT is r, the
; frame of the stop, FX_ROWF the select before it, and the anchor is
; clear. A stopped timer has no event to come, so the first later row
; that reads the place or the count resolves the stop (ymxr_mlate), and a
; start that resets the timer and the place replaces the record. A stop
; of a stopped timer leaves the record as it is; a list of recuts and a
; row of the same frame go on at ymxr_mtake. d0 clobbered.
ymxr_mtstop:    cmp.b   #MARK_LSWITCH,d0        ; halted, or stopped before
                bhi.s   .back                   ; this row
                cmp.b   #MARK_ROW,d0
                beq.s   .row
                .if     YMXR_MAP
                cmp.b   #MARK_RECUTS,d0
                beq.s   .row
                .endif
                or.b    #MARK_LATE,d0
                move.b  d0,FX_MARK(a3)
                move.b  FX_SELECT(a3),FX_ROWF(a3)
ymxr_mtlate     equ     *                       ; ymxr_pstop enters here
                move.l  WS_LEFT(a0),d0          ; r: minus the frames to the
                swap    d0                      ; next event, the low 24 bits
                ext.w   d0                      ; with the sign of bit 23
                swap    d0
                add.l   WS_NEXT(a0),d0
                move.l  d0,FX_FHALT(a3)
                .if     YMXR_DEFER
                sf      FX_AOK(a3)
                .endif
.back:          rts
.row:           moveq   #ROW_STOP,d0
                bra.s   ymxr_mtake

; The stop ymxr_mtstop kept, resolved for a later row of the record a3:
; the timer at frame r with the select before the stop, FX_ROWF
; (ymxr_mat), and then the stop (ymxr_mnew), FX_MARK MARK_STOP. WS_NEXT
; is r and WS_LEFT 0 frames meanwhile, from which ymxr_mat reads the
; frame. Every register kept.
ymxr_mlate:     movem.l d0-d7/a1-a2/a4-a5,-(sp)
                move.l  WS_NEXT(a0),-(sp)
                move.l  WS_LEFT(a0),-(sp)
                move.b  FX_SELECT(a3),-(sp)
                bclr    #5,FX_MARK(a3)
                move.b  FX_ROWF(a3),FX_SELECT(a3)
                move.l  FX_FHALT(a3),WS_NEXT(a0)
                move.l  #$FF000000,WS_LEFT(a0)
                moveq   #ROW_STOP,d0
                bsr.w   ymxr_mat
                move.b  (sp)+,FX_SELECT(a3)
                cmp.b   #MARK_ROW,FX_MARK(a3)
                bne.s   .back                   ; not followed
                or.b    #ROW_STOP,FX_ROWF(a3)
                move.l  WS_NEXT(a0),d2
                addq.l  #1,d2
                movea.l a3,a2
                bsr.w   ymxr_mnew
.back:          move.l  (sp)+,WS_LEFT(a0)
                move.l  (sp)+,WS_NEXT(a0)
                movem.l (sp)+,d0-d7/a1-a2/a4-a5
                rts

; A start of source d1, the control byte d2 below $E0, on the record a3
; whose FX_MARK is not 0 (emits.S, ETAKES; ymxr_banchor): the gap, a row
; of pass 3b with the flags ROW_START and, where the row sets the control
; column, its bits 7 to 5 (ymxr_mtake). The model follows the gap to a
; source that plays once, its loop cell 0; to a square or a source of one
; row, tag -1 or -2, where the running source plays once or the timer is
; stopped; and on an effect that defers a start, FX_DEFERS, to every
; source, since the switch of a deferred start comes at the end of a pass
; of a source that loops as well. A source of two or three columns, or a
; counted one, has a tag of -3 to -7 in the loop cell's place and its loop
; cell in WS_WIDE (init.S); copy from frame's tag is -8, in the core with
; the lookup (copy.S). Another start after a source that loops, bit 3 of
; FX_MARK, makes FX_MARK 0. With the lookup another start whose row leaves
; the select as it is ends the list of recuts with the select the list
; resolves (ymxr_bres). d0 clobbered.
ymxr_mtakes:    btst    #5,FX_MARK(a3)          ; MARK_LATE
                beq.s   .read
                bsr.s   ymxr_mlate
.read:          move.w  d1,d0
                lsl.w   #3,d0
                tst.l   WS_SOURCES-4(a0,d0.w)   ; the loop cell, or a tag
                beq.s   .once
                .if     YMXR_DEFER
                tst.b   FX_DEFERS(a3)           ; an effect that defers a
                bne.s   .once                   ; start
                .endif
                cmp.l   #-3,WS_SOURCES-4(a0,d0.w)
                bgt.s   .small                  ; a cell, a square, one row
                .if     YMXR_MAP
                cmp.l   #-7,WS_SOURCES-4(a0,d0.w)
                blt.s   .other                  ; copy from frame (3.1.7)
                .endif
                add.w   #WS_WIDE-8,d0           ; the loop cell beside the
                tst.l   0(a0,d0.w)              ; tag
                bne.s   .other
.once:          moveq   #ROW_START,d0
                tst.b   d2
                bpl.w   ymxr_mtake
                moveq   #-32,d0                 ; bits 7 to 5
                and.b   d2,d0
                or.b    #ROW_START,d0
                bra.w   ymxr_mtake
.small:         tst.l   WS_SOURCES-4(a0,d0.w)
                bpl.s   .other                  ; a loop cell
                btst    #3,FX_MARK(a3)          ; a square or one row, after
                beq.s   .once                   ; a source that plays once
.other:         btst    #3,FX_MARK(a3)          ; a source that loops
                bne.s   .end
                .if     YMXR_MAP
                tst.b   d2
                bmi.s   .back
                cmp.b   #MARK_RECUTS,FX_MARK(a3)
                beq.w   ymxr_bres
                .endif
.back:          rts
.end:           clr.b   FX_MARK(a3)
                rts

; The timer of the record a3 at the play call of frame r, the frame being
; prepared, d0.b the row's flags. With the lookup a list resolves first
; (ymxr_bres). A following of FX_MARK 1 counts from frame s, FX_FSTART s
; + 1: tick i, from 1 on, is i T past its play call, tick 1 reads row P,
; row F of the running cut on shapes 4 to 10 and row 0 otherwise, and
; tick J reads the row that stops the timer, the cut's row L, or where
; WS_EARLY is set FX_FSTOP, and R - 1 otherwise. A following of FX_MARK 3
; counts from frame a, FX_FSTART a + 1, tick i O + i T past its play
; call, O FX_FPH and FX_FPHF, and J and P as ymxr_mrow1 reads them. A
; switch's, MARK_SWITCH or MARK_LSWITCH, counts from the anchor: frame
; FX_AS, O FX_AO, P FX_AR and J the ticks to row E (ymxr_mend). A source
; that loops, bit 3 of FX_MARK, has J the ticks to E, the row whose tick
; ends a pass: MARK_LOOP counts as FX_MARK 1, with T of the record's
; select and count (.rate), and MARK_LROW as FX_MARK 3. The model follows
; it through a start of another source (ROW_START), and on an effect that
; defers a start through every row; another row makes FX_MARK 0. k is the
; ticks before frame r's play call, Y over T rounded up less 1, Y = (r -
; a) L - O, or 0 where Y is 0 or less. Where k is below J the timer
; counts: the next tick is phi past the play call, T - (Y mod T) or T - Y
; where k is 0, and reads row P + k, in FX_FPH and FX_FPHF and in
; FX_FHALT; FX_ROWF bit 0 set. On a source that loops a k of J or more is
; a later pass: the row is P + k past RR modulo the loop's rows, E + 1 -
; RR, plus RR (ymxr_rem), and with the deferred start the passes that end
; go into FX_APASS (ymxr_mpass). Where the following has halted
; (MARK_DONE) or k is J or more, the timer is stopped at row P + J - 1
; with the count, FX_FPH, of FX_KEY; under MARK_STOP at the place and the
; count a row left. A stop of a stopped timer leaves the record as it is.
; Another source's start and a following of 65,536 frames or more leave
; FX_MARK 0: the model does not follow the timer. With the deferred start
; the row clears the anchor (FX_AOK), and an arming after the row derives
; another from the following (ymxr_manch). d0 to d7, a1, a2, a4 and a5
; clobbered.
ymxr_mat:       move.b  d0,d7                   ; the flags
                move.b  FX_MARK(a3),d0
                beq.w   .back
                .if     YMXR_MAP
                cmp.b   #MARK_RECUTS,d0
                bne.s   .m
                bsr.w   ymxr_bres
                move.b  FX_MARK(a3),d0
                beq.w   .back
.m:
                .endif
                move.l  FX_FIRST(a3),d1
                cmp.l   FX_FROM(a3),d1
                bne.w   .off                    ; another source's start
                cmp.b   #MARK_STOP,d0
                beq.w   .stopped
                bclr    #4,d0                   ; MARK_DONE: halted
                beq.s   .live
                cmp.b   #ROW_STOP,d7            ; a stop of a halted timer
                beq.w   .back
.live:          cmp.b   #1,d0
                beq.s   .one
                cmp.b   #3,d0
                bne.w   .loop
.three:         bsr.w   ymxr_mrow1              ; J and P
                movea.l FX_FPH(a3),a4           ; O
                movea.w FX_FPHF(a3),a5
                bra.s   .at
.one:           moveq   #0,d5                   ; P
                cmp.b   #4,FX_SHAPE(a3)
                blt.s   .whole
                bsr.w   ymxr_mlast
                move.l  d0,d5
                bra.s   .j
.whole:         bsr.w   ymxr_mlastw
                tst.b   WS_EARLY(a0)
                beq.s   .j
                move.l  FX_FSTOP(a3),d0
                bmi.s   .j
                move.l  d0,d1
.j:             move.l  d1,d6                   ; J
                sub.l   d5,d6
                addq.l  #1,d6
                suba.l  a4,a4                   ; O 0
                suba.l  a5,a5
.at:            btst    #4,FX_MARK(a3)
                bne.s   .halted
                move.l  WS_LEFT(a0),d0          ; r: minus the frames to the
                swap    d0                      ; next event, the low 24 bits
                ext.w   d0                      ; with the sign of bit 23
                swap    d0
                add.l   WS_NEXT(a0),d0
                sub.l   FX_FSTART(a3),d0
                addq.l  #1,d0                   ; r - a
                cmp.l   #65535,d0
                bhi.w   .off
                bsr.w   ymxr_mtimes             ; (r - a) L: d1.d2
                move.l  a4,d3
                sub.w   a5,d2
                subx.l  d3,d1                   ; Y
                bmi.s   .early
                bne.s   .pos
                tst.w   d2
                beq.s   .early                  ; Y 0
.pos:           tst.w   d2
                bne.s   .yf
                subq.l  #1,d1                   ; Y less 1 where Y is whole
.yf:            moveq   #0,d4
                move.w  FX_T(a3),d4
                move.l  d1,d0                   ; k and the remainder: the
                clr.w   d0                      ; high word, then the low
                swap    d0
                divu    d4,d0
                move.w  d0,d3
                swap    d3
                move.w  d1,d0
                divu    d4,d0
                move.w  d0,d3                   ; k
                clr.w   d0
                swap    d0
                cmp.l   d6,d3
                bcc.w   .past
                add.l   d3,d5                   ; p = P + k
.phi:           sub.l   d0,d4
                subq.l  #1,d4                   ; phi
                neg.w   d2
                bra.s   .run
.early:         moveq   #0,d4                   ; k 0: phi = T - Y
                move.w  FX_T(a3),d4
                neg.w   d2
                negx.l  d1
                add.l   d1,d4
.run:           move.l  d4,FX_FPH(a3)
                move.w  d2,FX_FPHF(a3)
                move.l  d5,FX_FHALT(a3)
                moveq   #1,d0
                bra.s   .row
.halted:        add.l   d6,d5                   ; p = P + J - 1, and the count
                subq.l  #1,d5
                .if     YMXR_DEFER
                addq.b  #1,FX_APASS(a3)         ; the halt ends a pass
                .endif
                move.l  d5,FX_FHALT(a3)
                moveq   #0,d0
                move.b  FX_KEY+2(a3),d0
                bne.s   .c
                move.w  #256,d0
.c:             move.l  d0,FX_FPH(a3)
                moveq   #0,d0
                bra.s   .row
.stopped:       cmp.b   #ROW_STOP,d7
                beq.w   .back
                moveq   #0,d0
.row:           move.b  d0,FX_ROWF(a3)
                move.b  #MARK_ROW,FX_MARK(a3)
                addq.b  #4,WS_LEFT(a0)
                .if     YMXR_DEFER
                sf      FX_AOK(a3)              ; the anchor of the start
                .endif                          ; before the row
.back:          rts
.off:           clr.b   FX_MARK(a3)
                rts
.loop:
                .if     YMXR_DEFER
                cmp.b   #MARK_SWITCH,d0
                beq.s   .switch
                cmp.b   #MARK_LSWITCH,d0
                beq.s   .switch
                .endif
                btst    #3,d0                   ; a source that loops
                beq.s   .off
                btst    #3,d7                   ; ROW_START
                .if     YMXR_DEFER
                bne.s   .loops
                tst.b   FX_DEFERS(a3)           ; or any row of an effect
                .endif                          ; that defers a start
                beq.s   .off
.loops:         cmp.b   #MARK_LROW,d0
                beq.s   .lrow
                bsr.s   .rate
                beq.s   .off                    ; the timer stopped
                moveq   #0,d5                   ; P, as under FX_MARK 1
                cmp.b   #4,FX_SHAPE(a3)
                blt.s   .le
                bsr.w   ymxr_mlast
                move.l  d0,d5
.le:            movea.l a3,a2
                bsr.w   ymxr_mend               ; E, and RR into a2
                movea.l d1,a2
                move.l  d0,d1
                bra.w   .j
.lrow:          movea.l a3,a2                   ; a counting timer
                bsr.w   ymxr_mend               ; RR
                movea.l d1,a2
                bra.w   .three
                .if     YMXR_DEFER
.switch:        move.l  FX_AS(a3),d1            ; from the anchor: a + 1
                addq.l  #1,d1
                move.l  d1,FX_FSTART(a3)
                move.b  FX_ARATE(a3),d1
                bne.s   .skept
                btst    #4,FX_MARK(a3)
                bne.s   .shalt
                bsr.s   .rate
                beq.s   .off
                bra.s   .sanch
.shalt:         moveq   #-1,d1                  ; halted: the count
                move.l  d1,FX_KEY(a3)
                move.b  FX_COUNT(a3),FX_KEY+2(a3)
.sanch:         movea.l a3,a2
                bsr.w   ymxr_mend
                movea.l d1,a2                   ; RR
                move.l  d0,d1                   ; E
                move.l  FX_AR(a3),d5            ; P
                move.l  d1,d6                   ; J
                sub.l   d5,d6
                addq.l  #1,d6
                movea.l FX_AO(a3),a4            ; O
                suba.l  a5,a5
                bra.w   .at
                .endif
; T of the record's select and count into FX_T, and FX_KEY, as at
; ymxr_mone; Z where the select is 0. d0, d1 and a1 clobbered.
ymxr_mrate      equ     *
.rate:          move.l  (a3),d1
                and.l   #$FFFF00,d1
                cmp.l   FX_KEY(a3),d1
                beq.s   .lp
                move.l  d1,d0                   ; the select
                swap    d0
                and.w   #7,d0
                beq.s   .lr
                move.l  d1,FX_KEY(a3)
                moveq   #-1,d1                  ; none yet
                move.l  d1,FX_RLIM(a3)
                move.l  d1,FX_RQ(a3)
                add.w   d0,d0
                lea     ymxr_mpre-2(pc),a1
                move.w  (a1,d0.w),d0            ; the prescaler
                moveq   #0,d1
                move.b  FX_COUNT(a3),d1         ; the count, 0 for 256
                bne.s   .lc
                move.w  #256,d1
.lc:            mulu    d1,d0
                move.w  d0,FX_T(a3)
.lp:            moveq   #1,d0
.lr:            rts
                .if     YMXR_DEFER
.skept:         addq.b  #1,d1                   ; FX_KEY has the running
                beq.s   .sanch                  ; rate (ymxr_mperfr), or the
                bsr.w   ymxr_mdrop              ; row that dropped a start
                bne.s   .sanch                  ; left the set-up to here
                bra.w   .off
                .endif
.past:          btst    #3,FX_MARK(a3)
                beq.w   .halted
                movem.l d0/d4,-(sp)             ; a later pass: P + k past
                add.l   d5,d3                   ; RR modulo E + 1 - RR, E
                add.l   d6,d5                   ; P + J - 1
                move.l  a2,d4
                sub.l   d4,d3
                sub.l   d4,d5
                move.l  d5,d4
                .if     YMXR_DEFER
                move.l  a2,-(sp)                ; and the passes that end
                movea.l a3,a2
                bsr.w   ymxr_mpass
                movea.l (sp)+,a2
                .else
                bsr.w   ymxr_rem
                .endif
                add.l   a2,d3
                move.l  d3,d5                   ; p
                movem.l (sp)+,d0/d4
                bra.w   .phi

; Row F of the running cut in d0 and the row that stops the timer in d1:
; under a cut 1 to 127 on shapes 4 to 10 the cut's F and L; otherwise 0
; and R - 1 (ymxr_mlastw), R the source's rows. a3 the record; a1
; clobbered.
ymxr_mlast:
                .if     YMXR_MAP
                moveq   #0,d1
                move.b  FX_CRUN(a3),d1
                beq.s   ymxr_mlastw
                cmp.b   #4,FX_SHAPE(a3)
                blt.s   ymxr_mlastw
                movea.l WS_TUNE(a0),a1
                adda.l  TF_CUTS(a1),a1
                lsl.w   #3,d1
                move.l  -6(a1,d1.w),d0          ; F
                move.l  -2(a1,d1.w),d1          ; L
                rts
                .endif
ymxr_mlastw:    moveq   #0,d0
                move.l  FX_ROWS(a3),d1
                cmp.b   #1,FX_SHAPE(a3)         ; the general handler, a
                bgt.s   .r                      ; square or one row: the
                movea.l FX_FIRST(a3),a1         ; header
                move.l  DT_ROWS-DT_PAYLOAD(a1),d1
.r:             subq.l  #1,d1
                rts

; The first row of the running source of the record a3 in a1, with its
; header before it: FX_FIRST, or on shapes 2, 5 and 8, two columns, the
; lower of FX_FIRST and FX_FIRST2, since the map of setNoiseA to
; setNoiseC lists the second column first (cut.S, ymxr_xhead). Every
; other register kept.
ymxr_mhead:     move.w  d0,-(sp)
                movea.l FX_FIRST(a3),a1
                move.b  FX_SHAPE(a3),d0
                subq.b  #2,d0
                beq.s   .two
                subq.b  #3,d0
                beq.s   .two
                subq.b  #3,d0
                beq.s   .two
.back:          move.w  (sp)+,d0
                rts
.two:           cmpa.l  FX_FIRST2(a3),a1
                bls.s   .back
                movea.l FX_FIRST2(a3),a1
                bra.s   .back

; J in d6 and P in d5 of a following from a row or a resolve, FX_MARK 3 or
; MARK_LROW, of the record a3: J -FX_FSTOP, and P the row the cut or the
; source ends at less J, plus 1, on shapes 4 to 10, and otherwise the
; row's, complemented in FX_RLIM (ymxr_mnew), since a marker before the
; last row can stop the timer there. d0, d1 and a1 clobbered.
ymxr_mrow1:     move.l  FX_FSTOP(a3),d6
                neg.l   d6
                cmp.b   #4,FX_SHAPE(a3)
                blt.s   .kept
                bsr.s   ymxr_mlast
                move.l  d1,d5
                sub.l   d6,d5
                addq.l  #1,d5
                rts
.kept:          move.l  FX_RLIM(a3),d5
                not.l   d5
                rts
                .if     YMXR_DEFER

; The anchor of a deferred start the record a3 arms (deferred.S,
; ymxr_arm), out of the following of its timer: from a row or a resolve,
; FX_MARK 3 or MARK_LROW, frame a, tick 0 at O, whole cycles, and tick 1
; at row P; from a start, FX_MARK 1 or MARK_LOOP, frame s, tick 0 at its
; play call, and tick 1 at row 0, or at row F of a cut 1 to 127 on shapes
; 4 up. After a switch and after a recut alone the record has the anchor,
; FX_AOK set (ymxr_mperf, ymxr_mrecut). Every register kept.
ymxr_manch:     cmp.b   #3,FX_MARK(a3)
                beq.s   .derive
                tst.b   FX_AOK(a3)              ; the record has it
                bne.s   .back
                cmp.b   #MARK_LROW,FX_MARK(a3)
                beq.s   .derive
                cmp.b   #MARK_LOOP,FX_MARK(a3)
                beq.s   .derive
                cmp.b   #1,FX_MARK(a3)
                bne.s   .back
.derive:        movem.l d0-d1/d5-d6/a1,-(sp)
                move.l  FX_FROM(a3),d0
                cmp.l   FX_FIRST(a3),d0
                bne.s   .out                    ; another source's start
                move.l  FX_FSTART(a3),d0
                subq.l  #1,d0
                move.l  d0,FX_AS(a3)
                cmp.b   #MARK_LOOP,FX_MARK(a3)
                beq.s   .start
                cmp.b   #1,FX_MARK(a3)
                beq.s   .start
                move.l  FX_FPH(a3),FX_AO(a3)
                bsr.s   ymxr_mrow1
                bra.s   .set
.start:         bsr.w   ymxr_mrate              ; FX_T
                clr.l   FX_AO(a3)
                moveq   #0,d0
                cmp.b   #4,FX_SHAPE(a3)
                blt.s   .row
                bsr.w   ymxr_mlast              ; row F of the running cut
.row:           move.l  d0,d5
.set:           move.l  d5,FX_AR(a3)
                st      FX_AOK(a3)
.out:           movem.l (sp)+,d0-d1/d5-d6/a1
.back:          rts
                .endif

                .if     YMXR_DEFER&YMXR_MAP

; The following of a source that loops, FX_MARK MARK_LOOP or MARK_LROW,
; from a recut alone on an effect that defers a start (ymxr_brecut),
; after the recut, frame r the frame being prepared and the cut that ran
; before it a byte on the stack below the return address: the timer at
; frame r's play call as ymxr_mat reads it and the following from there as
; ymxr_mnew makes it, MARK_LROW, in one step, with no pass after it. The
; recut leaves the timer's phase as it is, so O is kT - Y, at most 0, and
; the place is row P + k of the source, folded into the loop of the cut
; before, and row F of the new cut where that cut excludes it. The anchor
; of a deferred start is the same following (ymxr_manch). Another source's
; start, a stopped timer and a following of 65,536 frames or more leave
; FX_MARK 0. Every register but d0, d1, d4, d5, a4 and a5 kept.
ymxr_mrecut:    movem.l d2-d3/d6/a1,-(sp)
                move.l  FX_FIRST(a3),d0
                cmp.l   FX_FROM(a3),d0
                bne.w   .off                    ; another source's start
                movea.l WS_TUNE(a0),a4
                adda.l  TF_CUTS(a4),a4
                move.l  FX_ROWS(a3),d6          ; R - 1, the last row under
                subq.l  #1,d6                   ; cut 0
                suba.l  a5,a5                   ; F and E of the cut before
                moveq   #0,d0                   ; the recut
                move.b  20(sp),d0
                beq.s   .whole
                lsl.w   #3,d0
                movea.l -6(a4,d0.w),a5
                move.l  -2(a4,d0.w),d6
.whole:
                move.l  WS_LEFT(a0),d0          ; r: minus the frames to the
                swap    d0                      ; next event, the low 24 bits
                ext.w   d0                      ; with the sign of bit 23
                swap    d0
                add.l   WS_NEXT(a0),d0
                move.l  d0,FX_AS(a3)
                addq.l  #1,d0
                move.l  FX_FSTART(a3),d1
                move.l  d0,FX_FSTART(a3)
                sub.l   d1,d0                   ; r - a
                cmp.l   #65535,d0
                bhi.w   .off
                cmp.b   #MARK_LOOP,FX_MARK(a3)
                beq.s   .start
                bsr.w   ymxr_mtimes             ; (r - a) L: d1.d2
                move.l  FX_RLIM(a3),d4          ; P, the place after a row
                not.l   d4
                move.l  FX_FPH(a3),d0           ; less O: Y
                sub.w   FX_FPHF(a3),d2
                subx.l  d0,d1
                bra.s   .y
.start:         move.l  d0,d4
                bsr.w   ymxr_mrate              ; FX_T
                move.l  d4,d0
                bsr.w   ymxr_mtimes
                move.l  a5,d4                   ; P, row F after a start
.y:             moveq   #0,d3                   ; k 0 where Y is 0 or less
                tst.l   d1
                bmi.s   .early
                tst.w   d2
                bne.s   .div
                subq.l  #1,d1                   ; Y less 1 where Y is whole
                bcc.s   .div
                moveq   #0,d1
.early:         neg.w   d2                      ; O, -Y
                negx.l  d1
                bra.s   .phase
.div:           divu    FX_T(a3),d1             ; k and the remainder
                bvs.s   .long
                move.w  d1,d3
                bra.s   .rest
.long:          move.l  d1,d0                   ; the high word, then the low
                clr.w   d0
                swap    d0
                divu    FX_T(a3),d0
                move.w  d0,d3
                swap    d3
                move.w  d1,d0
                divu    FX_T(a3),d0
                move.w  d0,d3
                move.l  d0,d1
.rest:          clr.w   d1
                swap    d1
                not.l   d1                      ; O, the remainder less Y
                neg.w   d2
.phase:         move.l  d1,FX_FPH(a3)
                move.w  d2,FX_FPHF(a3)
                move.l  d1,FX_AO(a3)
                add.l   d4,d3                   ; p = P + k
                cmp.l   d6,d3
                bls.s   .in                     ; in the first pass
                bsr.w   ymxr_mhead
                move.l  DT_REPEAT-DT_PAYLOAD(a1),d0     ; RR
                cmp.l   a5,d0
                bcs.s   .first
                cmp.l   d6,d0
                bls.s   .loop
.first:         move.l  a5,d0                   ; outside the cut: its F
.loop:          movea.l d0,a5
                sub.l   d0,d3                   ; p past RR modulo the
                move.l  d6,d4                   ; loop's rows, E + 1 - RR
                sub.l   d0,d4
                addq.l  #1,d4
                exg     a2,a3
                bsr.w   ymxr_mpass
                exg     a2,a3
                add.l   a5,d3
.in:            moveq   #0,d5                   ; F and the last row of the
                move.l  FX_ROWS(a3),d6          ; new cut
                subq.l  #1,d6
                moveq   #0,d0
                move.b  FX_CRUN(a3),d0
                beq.s   .all
                lsl.w   #3,d0
                move.l  -6(a4,d0.w),d5
                move.l  -2(a4,d0.w),d6
.all:           cmp.l   d5,d3
                bcs.s   .out
                cmp.l   d6,d3
                bls.s   .at
.out:           move.l  d5,d3
.at:            move.l  d3,FX_AR(a3)            ; the place
                sub.l   d3,d6                   ; J less 1
                not.l   d6
                move.l  d6,FX_FSTOP(a3)         ; -J
                not.l   d3
                move.l  d3,FX_RLIM(a3)
                st      FX_AOK(a3)
                move.b  #MARK_LROW,FX_MARK(a3)
.back:          movem.l (sp)+,d2-d3/d6/a1
                rts
.off:           clr.b   FX_MARK(a3)
                sf      FX_AOK(a3)
                bra.s   .back
                .endif

; The row that stops the timer of the record a3 from the place d5, where
; WS_EARLY is set (ymxr_mnew), d1 R - 1 on entry (ymxr_mlast): the first
; row from d5 to R - 2 whose marker, bit 7 in the column the handler
; writes last, is set (SPEC.md 3.2.2), and otherwise R - 1, which is also
; the row of a counted source, a square and a source of one row, as
; ymxr_mrows has them. d0 and a1 clobbered.
ymxr_mstop:     moveq   #0,d0
                move.b  FX_SHAPE(a3),d0
                cmp.b   #3,d0
                bhi.s   .last                   ; counted, or a square
                movea.l FX_FIRST(a3),a1
                tst.b   d0
                beq.s   .col                    ; the general handler
                lsl.w   #2,d0                   ; the last column of two
                movea.l FX_FIRST-4(a3,d0.w),a1  ; or three
.col:           move.l  d1,d0
                sub.l   d5,d0                   ; the rows d5 to R - 2
                ble.s   .last
                adda.l  d5,a1
                subq.l  #1,d0
.row:           tst.b   (a1)+
                dbmi    d0,.row
                bmi.s   .found
                sub.l   #$10000,d0              ; the next 65,536 rows
                bpl.s   .row
.last:          rts
.found:         subq.l  #1,d1                   ; R - 2 less the rows after
                sub.l   d0,d1                   ; the marked one
                rts

                .if     YMXR_DEFER
; The timer of the record a3 at frame r, a4 less 1, under the following
; and the count ymxr_mtcount kept (ymxr_mat), and the row's flags d7 with
; bit 0 set where the timer counts; Z where the model does not follow it.
; WS_NEXT is r and WS_LEFT 0 frames meanwhile. a3 and a4 kept.
ymxr_mtread:    move.l  a4,-(sp)
                move.w  d7,-(sp)
                move.l  WS_NEXT(a0),-(sp)
                move.l  WS_LEFT(a0),-(sp)
                move.b  FX_COUNT(a3),-(sp)
                subq.l  #1,a4
                move.l  a4,WS_NEXT(a0)
                move.l  #$FF000000,WS_LEFT(a0)
                move.b  FX_FHALT(a3),FX_MARK(a3)
                move.b  FX_FHALT+1(a3),FX_COUNT(a3)
                moveq   #ROW_COUNT,d0
                bsr.w   ymxr_mat
                move.b  (sp)+,FX_COUNT(a3)
                move.l  (sp)+,WS_LEFT(a0)
                move.l  (sp)+,WS_NEXT(a0)
                move.w  (sp)+,d7
                movea.l (sp)+,a4
                or.b    FX_ROWF(a3),d7
                tst.b   FX_MARK(a3)
                rts
                .endif

                .if     YMXR_DEFER
; A row that writes the timer of the record a3 with a start pending on it
; (SPEC.md 4.8), before its writes: the count and the select are the
; running timer's, so the switch comes at another tick. ymxr_mprow reads
; the flags off the control byte d2 (effect.S, _retune), and leaves a row
; that has it unset to ymxr_mprowc, a count alone (ymxr_mtcount). FX_ACN
; has the count of the start from the first such row on, FX_ROWF the
; row's flags, as at ymxr_mtake, and FX_PENDING $83 the next pass, which
; moves the anchor to the row and predicts the switch (ymxr_mprate). A
; recut of the same row comes first (ymxr_mleft). A switch the model does
; not predict, $FE, stays so. d0 clobbered.
ymxr_mprow:     moveq   #-32,d0                 ; bits 7 to 5
                and.b   d2,d0
                bmi.s   ymxr_mpflag
                rts
ymxr_mprowc:    moveq   #ROW_COUNT,d0
ymxr_mpflag:    tst.b   FX_ARATE(a3)
                bmi.s   .kept                   ; a row before has kept it
                move.b  FX_COUNT(a3),FX_ACN(a3)
                st      FX_ARATE(a3)
.kept:          cmp.b   #$FE,FX_PENDING(a3)
                beq.s   .back
                .if     YMXR_MAP
                cmp.b   #$82,FX_PENDING(a3)     ; a recut of this row
                bne.s   .row
                movem.l d0-d3/a1-a2/a4-a5,-(sp)
                bsr.w   ymxr_bxn                ; a2 and d2, n + 1
                bsr.w   ymxr_mleft
                movem.l (sp)+,d0-d3/a1-a2/a4-a5
                cmp.b   #$FF,FX_PENDING(a3)
                bne.s   .back
.row:
                .endif
                move.b  d0,FX_ROWF(a3)
                move.b  #$83,FX_PENDING(a3)
                addq.b  #4,WS_LEFT(a0)
.back:          rts

; ymxr_mnew where FX_COUNT is another count than the running timer's: a
; row that writes the count, alone or with the timer's reset, makes
; FX_COUNT the timer's, and any other is read with FX_KEY's in its place.
ymxr_mnewr:     move.l  d0,-(sp)
                moveq   #$40+ROW_COUNT,d0
                and.b   FX_ROWF(a2),d0
                bne.s   .wrote
                move.b  FX_COUNT(a2),d0
                move.b  FX_KEY+2(a2),FX_COUNT(a2)
                bsr.s   ymxr_mnew0
                move.b  d0,FX_COUNT(a2)
                move.l  (sp)+,d0
                rts
.wrote:         move.l  (sp)+,d0
                bsr.s   ymxr_mnew0              ; ymxr_mat reads FX_ARATE
                sf      FX_ARATE(a2)
                rts
                .endif

; The pass after a row of pass 3b (ymxr_mscan), the record a2 and n, the
; frame after the row's, in d2. The row's flags, FX_ROWF: bit 7 a select,
; bit 6 the timer's reset, bit 5 the place's reset, bit 4 a count written
; to the timer, bit 3 a start of the gap (ymxr_mtakes), bit 1 a stop, and
; bit 0 the timer counting at the row (ymxr_mat). The old prescaler is
; FX_KEY's, and the select and the count after the row the record's. In
; the order of SPEC.md 4.3: a stop of a counting timer leaves c, phi over
; the old prescaler rounded up, at least 1. A reset with a select other
; than 0 counts from the row, the next tick T past its play call; with
; select 0 the timer is stopped with c the count. A select without the
; reset: on a counting timer 0 stops it as a stop does, the same select
; leaves phi, and another scales phi by the new prescaler over the old;
; on a stopped timer c is the count where the row writes one, and a
; select other than 0 counts from the row, the next tick the prescaler
; times c past its play call. A count alone on a stopped timer is c. The
; place is then row F of the running cut where the row resets the place
; or the place is outside the cut (ymxr_mlast); at a start of the gap,
; bit 3, the place is first modulo R of the new source, and FX_FROM its
; first row. A counting timer has its following from frame r: FX_FSTART
; n, O = phi - T, T the period of the select and the count, J the row
; that stops the timer (ymxr_mlast, and ymxr_mstop where WS_EARLY is set)
; less the place, plus 1, FX_FSTOP -J, FX_RLIM the place complemented,
; below 0, which ymxr_mone reads as none, FX_KEY the select and the
; count, and the halt in frame n + q, q (phi + (J - 1) T) over L rounded
; down by the near rule (ymxr_mqn), or $7FFF0000 frames past 2^32 cycles;
; FX_MARK 3. On a source that loops, bit 2 of d7, J is the rows from the
; place to the last of the pass, and FX_MARK is MARK_LROW, a following
; without a halt. A stopped timer has MARK_STOP, c in FX_FPH and the
; place in FX_FHALT. Another source's start leaves FX_MARK 0. Before the
; first start, the source parked (init.S), the timer stays stopped at its
; place, and a row that starts it leaves FX_MARK 0; so does a select that
; starts a stopped timer at a count no row has written, c 0 (ymxr_minit).
; With the deferred start the gap clears FX_APASS, as the start's writer
; clears the pass count (ymxr_paim). Where a row wrote the rate while a
; start was pending, FX_ARATE other than 0, the count of the timer is
; FX_KEY's until a row writes one (ymxr_mnewr). Every register kept.
ymxr_mnew:
                .if     YMXR_DEFER
                tst.b   FX_ARATE(a2)
                bne.s   ymxr_mnewr
ymxr_mnew0:
                .endif
                movem.l d0-d7/a1-a5,-(sp)
                movea.l a2,a3
                movea.l d2,a4                   ; n
                move.b  FX_ROWF(a3),d7
                .if     YMXR_DEFER
                bclr    #2,d7                   ; ROW_UNREAD
                beq.s   .read
                bsr.w   ymxr_mtread
                beq.w   .out                    ; not followed
.read:
                .endif
                clr.b   FX_MARK(a3)
                move.l  FX_FIRST(a3),d0
                cmp.l   FX_FROM(a3),d0
                beq.s   .same
                btst    #3,d7
                beq.w   .out                    ; another source's start
.same:          moveq   #7,d0                   ; the old prescaler
                and.b   FX_KEY+1(a3),d0
                bsr.w   .pre
                move.l  d0,d6
                move.l  FX_FPH(a3),d4           ; phi or c
                move.w  FX_FPHF(a3),d3
                move.l  FX_FHALT(a3),d5         ; the place
                btst    #1,d7
                beq.s   .k
                bsr.w   .stop                   ; a stop
.k:             tst.b   d7
                bpl.w   .n
                moveq   #7,d0                   ; the select
                and.b   FX_SELECT(a3),d0
                btst    #6,d7
                beq.s   .sel
                bsr.w   .count                  ; the reset
                tst.b   d0
                beq.s   .load
                bsr.w   .pre
                mulu    d1,d0
                move.l  d0,d4
                moveq   #0,d3
                bset    #0,d7
                bra.w   .place
.load:          move.l  d1,d4
                bclr    #0,d7
                bra.w   .place
.sel:           btst    #0,d7
                beq.s   .rs
                tst.b   d0
                bne.s   .scale
                bsr.w   .stop                   ; select 0
                bra.w   .place
.scale:         moveq   #7,d1
                and.b   FX_KEY+1(a3),d1
                cmp.b   d1,d0
                beq.s   .place                  ; the same select
                bsr.w   .pre                    ; phi times the new
                move.w  d3,d2                   ; prescaler over the old
                mulu    d0,d2
                move.l  d4,d3
                move.w  d0,d1
                bsr.w   ymxr_mmul
                move.l  d2,d0
                clr.w   d0
                swap    d0
                add.l   d0,d3
                move.l  d3,d0
                clr.w   d0
                swap    d0
                divu    d6,d0
                move.w  d0,d4
                swap    d4
                move.w  d3,d0
                divu    d6,d0
                move.w  d0,d4
                move.w  d2,d0
                divu    d6,d0
                move.w  d0,d3
                bra.w   .place
.rs:            btst    #4,d7                   ; a stopped timer
                beq.s   .rs1
                bsr.w   .count
                move.l  d1,d4
.rs1:           tst.b   d0
                beq.s   .place
                tst.l   d4                      ; a count no row has written
                beq.w   .out
                bsr.w   .pre
                mulu    d4,d0
                move.l  d0,d4
                moveq   #0,d3
                bset    #0,d7
                bra.w   .place
.n:             btst    #4,d7                   ; a count alone
                beq.s   .place
                btst    #0,d7
                bne.s   .place
                bsr.w   .count
                move.l  d1,d4
.place:         btst    #3,d7                   ; a start of the gap: the
                beq.s   .cut                    ; place modulo R of the new
                .if     YMXR_DEFER
                sf      FX_APASS(a3)            ; the start's writer clears it
                .endif
                bsr.w   ymxr_mlastw             ; source
                addq.l  #1,d1                   ; R
                cmp.l   d1,d5
                bcs.s   .cut
                cmp.l   #$FFFF,d1
                bhi.w   .out                    ; R past a word
                move.l  d5,d0
                clr.w   d0
                swap    d0
                divu    d1,d0                   ; the high word, then the low
                move.w  d5,d0
                divu    d1,d0
                clr.w   d0
                swap    d0
                move.l  d0,d5
.cut:           lea     ymxr_park(pc),a1        ; before the first start
                cmpa.l  FX_FIRST(a3),a1
                bne.s   .cuts
                btst    #0,d7
                beq.w   .stopped
                bra.w   .out
.cuts:          bsr.w   ymxr_mlast              ; F and the last row
                btst    #5,d7
                bne.s   .first
                cmp.l   d0,d5
                blt.s   .first
                cmp.l   d1,d5
                ble.s   .in
.first:         move.l  d0,d5
.in:            btst    #0,d7
                beq.w   .stopped
                bsr.w   ymxr_mhead
                move.l  DT_REPEAT-DT_PAYLOAD(a1),d0
                cmp.l   DT_ROWS-DT_PAYLOAD(a1),d0
                beq.s   .ends
                bset    #2,d7                   ; a source that loops
                bra.s   .j
.ends:          tst.b   WS_EARLY(a0)
                beq.s   .j
                bsr.w   ymxr_mstop
.j:             sub.l   d5,d1                   ; J
                addq.l  #1,d1
                movea.l d1,a5
                moveq   #7,d0                   ; T
                and.b   FX_SELECT(a3),d0
                bsr.w   .pre
                bsr.w   .count
                mulu    d1,d0
                move.w  d0,FX_T(a3)
                move.l  d4,d1                   ; O
                sub.l   d0,d1
                move.l  d1,FX_FPH(a3)
                move.w  d3,FX_FPHF(a3)
                move.l  a4,FX_FSTART(a3)
                move.l  (a3),d1                 ; the key
                and.l   #$FFFF00,d1
                move.l  d1,FX_KEY(a3)
                moveq   #-1,d1
                move.l  d1,FX_RQ(a3)
                not.l   d5                      ; the place, below 0: no R
                move.l  d5,FX_RLIM(a3)          ; of ymxr_mone
                move.l  a5,d1
                neg.l   d1
                move.l  d1,FX_FSTOP(a3)         ; -J
                move.l  FX_FIRST(a3),FX_FROM(a3)
                btst    #2,d7
                bne.s   .loops                  ; without a halt
                move.l  a5,d3                   ; phi + (J - 1) T
                subq.l  #1,d3
                move.w  d0,d1
                bsr.w   ymxr_mmul
                bcs.s   .far
                add.l   d4,d3
                bcs.s   .far
                move.l  d3,d5                   ; D and its fraction
                move.w  FX_FPHF(a3),d6
                bsr.w   ymxr_mqn
                tst.l   d0
                bne.s   .hs
                bsr.w   ymxr_mqf
.hs:            move.l  a3,d1
                bsr.w   ymxr_mhset
                bra.s   .h
.far:           move.l  #$7FFF0000,d3
.h:             add.l   a4,d3                   ; the halt
                move.l  d3,FX_FHALT(a3)
                move.b  #3,FX_MARK(a3)
                bra.s   .out
.loops:         move.b  #MARK_LROW,FX_MARK(a3)
                bra.s   .out
.stopped:       move.b  #MARK_STOP,FX_MARK(a3)
                move.l  d4,FX_FPH(a3)
                move.l  d5,FX_FHALT(a3)
                move.l  FX_FIRST(a3),FX_FROM(a3)
.out:           movem.l (sp)+,d0-d7/a1-a5
                rts
.pre:           add.w   d0,d0                   ; the select's prescaler
                lea     ymxr_mpre-2(pc),a1
                move.w  (a1,d0.w),d0
                rts
.count:         moveq   #0,d1                   ; the count
                move.b  FX_COUNT(a3),d1
                bne.s   .cr
                move.w  #256,d1
.cr:            rts
.stop:          btst    #0,d7                   ; c: phi over the old
                beq.s   .sr                     ; prescaler rounded up, at
                tst.w   d3                      ; least 1
                beq.s   .s0
                addq.l  #1,d4
.s0:            add.l   d6,d4
                subq.l  #1,d4
                divu    d6,d4
                swap    d4
                clr.w   d4
                swap    d4
                bne.s   .s1
                moveq   #1,d4
.s1:            moveq   #0,d3
                bclr    #0,d7
.sr:            rts

; d3.l times d1.w into d3.l, in one multiplication where d3 is a word;
; CS where the product is 2^32 or more. d0 clobbered.
ymxr_mmul:      move.l  d3,d0
                swap    d0
                tst.w   d0
                bne.s   .high
                mulu    d1,d3
                rts
.high:          mulu    d1,d0
                swap    d0
                tst.w   d0
                bne.s   .far
                mulu    d1,d3
                add.l   d0,d3
                rts
.far:           ori.b   #1,ccr
                rts

; A start in frame n - 1 of a source that plays once, whose row resets
; the timer and the place, followed from it: the record a2 (ymxr_mfol),
; and with the lookup at the first read, n then s + 1 in FX_FSTART
; (ymxr_bres).
; FX_T is T, the prescaler times the count. The row that stops the timer
; is R - 1, or where WS_EARLY is set a marker before it (ymxr_mrows,
; which reads FX_FSTOP where FX_FROM is the source's first row, and R is
; that row + 1), and under a cut 1 to 127 the counted kind's row L,
; where R is L - F + 1 and FX_FSTOP is then below 0; its tick is D = R T
; past the start's play call, and the halt is in the first frame whose
; play call comes after it, n + q with q D over L rounded down
; (ymxr_mfq). FX_T, FX_RLIM, FX_RQ and FX_Q keep their values while the
; select and the count are those of FX_KEY: an R of at most FX_RLIM
; halts in frame n, and an R of FX_RQ in frame n + FX_Q, without D.
; Where WS_EARLY is clear, init writes a nop in place of the branch to
; the marker's test (ymxr_minit). The routine jumps to a5 with q in d3.l
; and FX_FROM the source's first row; or to a4 where the start ends the
; following: the timer stopped after the row, or the halt in frame n,
; which sets the select to 0. FX_MARK is then 0. A D of 2^32 cycles or
; more, a halt 1,747 seconds past the start at the least, is $7FFF0000
; frames, as in ymxr_mfq, and the select keeps its value; only a source
; of one column past 83,886 rows at the longest period has such a D
; (SPEC.md 8.8). Where G is not 0, q comes by the near rule
; (ymxr_mnear), the record's bit of WS_NEARH is set where the halt is near
; the start of its frame and clear otherwise, and FX_RLIM and FX_RQ keep
; an R whose halt is not near (#473, decision 1). d0, d1, d3 and a1
; clobbered.
ymxr_mone:      tst.b   WS_NEARH(a0)
                beq.s   .key0
                move.l  a2,d1
                bsr.w   ymxr_meff
                bclr    d1,WS_NEARH(a0)
.key0:          move.l  (a2),d0                 ; the select and the count
                and.l   #$FFFF00,d0             ; against FX_KEY
                cmp.l   FX_KEY(a2),d0
                bne.s   .key
.rows:          movea.l FX_FIRST(a2),a1         ; R in the header of the
                tst.b   FX_SHAPE(a2)            ; general handler's source
                bne.s   .shaped
                move.l  DT_ROWS-DT_PAYLOAD(a1),d3
ymxr_mrow       equ     *                       ; bra.s .marker where
.last:          nop                             ; WS_EARLY is set (ymxr_minit)
.lim:           cmp.l   FX_RLIM(a2),d3
                ble.s   .now                    ; at most FX_RLIM
                cmp.l   FX_RQ(a2),d3
                bne.s   .full
                move.l  a1,FX_FROM(a2)          ; FX_RQ
                moveq   #0,d3
                move.b  FX_Q(a2),d3
                jmp     (a5)
.now:           clr.b   FX_SELECT(a2)           ; the halt in frame n, which
                move.l  FX_FIRST(a2),FX_FROM(a2)    ; the record keeps
                move.b  #MARK_DONE+1,FX_MARK(a2)    ; (ymxr_mat)
                jmp     (a4)
.off:           clr.b   FX_MARK(a2)
                jmp     (a4)
.key:           moveq   #7,d1                   ; T for the new key: the
                and.b   FX_SELECT(a2),d1        ; prescaler times the count
                beq.s   .off                    ; the timer stopped
                move.l  d0,FX_KEY(a2)
                moveq   #-1,d0                  ; none yet
                move.l  d0,FX_RLIM(a2)
                move.l  d0,FX_RQ(a2)
                moveq   #0,d0
                add.w   d1,d1
                lea     ymxr_mpre-2(pc),a1
                move.w  (a1,d1.w),d1            ; the prescaler
                move.b  FX_COUNT(a2),d0         ; the count, 0 for 256
                bne.s   .count
                move.w  #256,d0
.count:         mulu    d0,d1
                move.w  d1,FX_T(a2)
                bra.s   .rows
.shaped:        move.l  FX_ROWS(a2),d3
                .if     YMXR_MAP
                tst.b   FX_CRUN(a2)
                bne.w   .cut
                .endif
                bra.s   .last
ymxr_mmarker    equ     *
.marker:        subq.l  #1,d3                   ; R - 1, or a marker before
                bsr.w   ymxr_mrows              ; it
                movea.l FX_FIRST(a2),a1
                move.l  d3,FX_FSTOP(a2)
                move.l  a1,FX_FROM(a2)
                addq.l  #1,d3
                bra.w   .lim
.full:          move.l  a1,FX_FROM(a2)
                movea.l d3,a1                   ; R
                moveq   #0,d1
                move.w  FX_T(a2),d1
                move.l  d3,d0                   ; D = R T
                swap    d0
                tst.w   d0
                beq.s   .word
                mulu    d1,d0
                swap    d0
                tst.w   d0
                bne.s   .far                    ; 2^32 cycles or more
                mulu    d1,d3
                add.l   d0,d3
                bcc.s   .tq
.far:           move.l  #$7FFF0000,d3
                jmp     (a5)
.word:          mulu    d1,d3
.tq:            tst.w   WS_G(a0)
                bne.w   .near
                moveq   #0,d0                   ; q, D over L rounded down: a
                move.w  WS_LW(a0),d0            ; whole L below 65,536
                beq.s   .slow                   ; divides D
                cmp.l   d0,d3
                bcs.s   .rlim                   ; D below L
                move.l  d3,d1
                divu    d0,d1
                bvs.s   .mfq
                moveq   #0,d3
                move.w  d1,d3
                bra.s   .rq
.slow:          cmp.l   WS_L(a0),d3
                bcs.s   .rlim                   ; D below L
.mfq:           move.l  a1,-(sp)                ; and otherwise ymxr_mfq
                bsr.w   ymxr_mfq
                movea.l (sp)+,a1
                tst.l   d3
                beq.s   .rlim
.rq:            cmp.l   #255,d3                 ; R and q, the last so far,
                bhi.s   .later                  ; where q is a byte
                move.l  a1,FX_RQ(a2)
                move.b  d3,FX_Q(a2)
.later:         jmp     (a5)
.rlim:          move.l  a1,FX_RLIM(a2)          ; the largest R so far
                bra.w   .now
.near:          move.l  a1,-(sp)                ; R
                bsr.w   ymxr_mqn
                movea.l (sp)+,a1
                tst.l   d0
                beq.s   .nf
                move.l  a2,d1                   ; near the start of its frame
                bsr.w   ymxr_mhset
                tst.l   d3
                bne.s   .later
                bra.w   .now
.nf:            tst.l   d3
                beq.s   .rlim
                bra.w   .rq
                .if     YMXR_MAP
.cut:           cmp.b   #4,FX_SHAPE(a2)         ; under a cut 1 to 127 the
                blt.w   .last                   ; counted kind, from row F to
                moveq   #0,d1                   ; the tick that reads row L:
                move.b  FX_CRUN(a2),d1          ; R is L - F + 1 (cut.S)
                movea.l WS_TUNE(a0),a1
                adda.l  TF_CUTS(a1),a1
                lsl.w   #3,d1
                move.l  -2(a1,d1.w),d3          ; L
                sub.l   -6(a1,d1.w),d3          ; less F
                addq.l  #1,d3
                movea.l FX_FIRST(a2),a1
                st      FX_FSTOP(a2)            ; below 0: ymxr_mrows scans
                bra.w   .lim
                .endif

; The prescaler of each select, 1 to 7.
ymxr_mpre:      dc.w    4,10,16,50,64,100,200

; The row whose tick stops the timer of the source the record a2 starts
; at row 0, where WS_EARLY is set (ymxr_mone), d3.l R - 1 on entry, a1
; FX_FIRST, and on return the row: R - 1 for a counted source; and
; otherwise the first row whose marker is set, in the column the handler
; writes last, FX_FSTOP where the following before is of this source and
; FX_FSTOP is 0 or more: a start under a cut, the list of recuts and its
; resolve write it below 0 (ymxr_mone, ymxr_bfol, ymxr_bres), and init
; writes 0 into FX_FROM (SPEC.md 3.2.2). d0.w kept; d1 and a1 clobbered.
ymxr_mrows:     moveq   #0,d1
                move.b  FX_SHAPE(a2),d1
                cmp.b   #3,d1
                bhi.s   .done                   ; counted
                tst.b   d1
                beq.s   .marked                 ; the general handler
                lsl.w   #2,d1                   ; two or three columns: the
                movea.l FX_FIRST-4(a2,d1.w),a1  ; place of the last
.marked:        move.l  FX_FIRST(a2),d1
                cmp.l   FX_FROM(a2),d1
                bne.s   .scan
                move.l  FX_FSTOP(a2),d3
                bmi.s   .scan
.done:          rts
.scan:          move.l  a1,-(sp)                ; row 0
                move.l  a1,d1
                btst    #0,d1
                beq.s   .even
                tst.b   (a1)+                   ; at an odd address, alone
                bmi.s   .found
.even:          move.l  #$80808080,d3           ; the marker of four rows a
.long:          move.l  (a1)+,d1                ; read
                and.l   d3,d1
                beq.s   .long
                subq.l  #4,a1
.byte:          tst.b   (a1)+
                bpl.s   .byte
.found:         move.l  a1,d3
                sub.l   (sp)+,d3
                subq.l  #1,d3
                rts

; q, d3.l in D and out q, for D of L or more (ymxr_mone): D over L rounded
; down, the frames from frame n's play call to the first play call after a
; tick D cycles past frame n - 1's. A whole L below 65,536, d0.l, divides
; in one step where D's high word is below L, and otherwise in two, D's
; high word and then the remainder and D's low word. Otherwise, d0.l 0,
; q0, D over L + 1 rounded down, D and the divisor halved until the
; divisor is a word and the divisor rounded up, is at most q, and q is the
; last m from q0 up whose m L, in 1/65,536 of a cycle, is at most D. There
; a D within L + 1 of 2^32, or a q0 of 65,535 or more, is $7FFF0000
; frames, and the select keeps its value. d0, d1 and a1 clobbered.
ymxr_mfq:       tst.w   d0
                beq.s   .slow
                move.l  d3,d1                   ; D's high word over L, then
                clr.w   d1                      ; the remainder and D's low
                swap    d1                      ; word
                cmp.w   d0,d1
                bcs.s   .one
                divu    d0,d1
                movea.w d1,a1
                move.w  d3,d1
                divu    d0,d1
                move.w  a1,d3
                swap    d3
                move.w  d1,d3
                rts
.one:           move.l  d3,d1                   ; a quotient below 65,536
                divu    d0,d1
                moveq   #0,d3
                move.w  d1,d3
                rts
.slow:          movea.l d3,a1                   ; D
                move.l  WS_L(a0),d0
                addq.l  #1,d0                   ; L + 1, and D + L + 1 below
                move.l  d3,d1                   ; 2^32, above each m L the
                add.l   d0,d1                   ; steps reach
                bcs.s   .far
                move.l  d3,d1
.half:          cmp.l   #$FFFF,d0
                bls.s   .div
                lsr.l   #1,d1
                addq.l  #1,d0
                lsr.l   #1,d0
                bra.s   .half
.div:           divu    d0,d1                   ; q0
                bvs.s   .far
                addq.w  #1,d1                   ; m, q0 + 1
                bcs.s   .far
                moveq   #0,d0
                move.w  d1,d0
                move.l  d2,-(sp)                ; m L: d1 its cycles and d3.w
                bsr.s   ymxr_mtimes             ; its fraction
                move.w  d2,d3
                move.l  (sp)+,d2
.up:            cmp.l   a1,d1                   ; m L at most D: m one more
                bhi.s   .last
                bcs.s   .next
                tst.w   d3
                bne.s   .last
.next:          addq.l  #1,d0
                add.w   WS_LF(a0),d3
                bcc.s   .whole
                addq.l  #1,d1
.whole:         add.l   WS_L(a0),d1
                bra.s   .up
.last:          subq.l  #1,d0
                move.l  d0,d3
                rts
.far:           move.l  #$7FFF0000,d3
                rts

; r frames, d0.l r below 65,536: d1.l the cycles and d2.w the fraction,
; 0 where WS_LW is L, a whole word. d3 clobbered.
ymxr_mtimes:    moveq   #0,d2
                move.w  WS_LW(a0),d1            ; L where it is a whole word
                beq.s   .part
                mulu    d0,d1
                rts
.part:          move.w  WS_LF(a0),d2
                move.l  WS_L(a0),d1
                swap    d1
                tst.w   d1
                bne.s   .long
                swap    d1
                mulu    d0,d1                   ; r times L, a word
                bra.s   .fraction
.long:          mulu    d0,d1                   ; r times L's high word
                swap    d1
                clr.w   d1
                move.w  WS_L+2(a0),d3
                mulu    d0,d3                   ; and its low word
                add.l   d3,d1
.fraction:      mulu    d0,d2                   ; and the fraction
                move.l  d2,d3
                clr.w   d3
                swap    d3
                add.l   d3,d1
                rts

                .if     YMXR_MAP
; An instance of the general lookup kind (lookup_start.S, ymxr_lstart):
; the instance's address, its page byte, its register, a word's low byte
; each, its place at row 0, its loop word, its loop cell and the vector's
; word address. \row is 1 where the row d3 is added to the place.
                .macro  PLK     row
                movea.l (a2)+,a1
                move.w  (a2)+,d0
                move.b  d0,LK_PAGE(a1)          ; the page byte
                move.w  (a2)+,d0
                move.b  d0,LK_SEL(a1)
                .if     YMXR_PCREL
                .if     \row
                move.w  (a2)+,d0
                add.w   d3,d0
                move.w  d0,LK_PTR(a1)
                .else
                move.w  (a2)+,LK_PTR(a1)
                .endif
                move.l  (a2)+,LK_CELL-2(a1)     ; the loop word and the cell
                .else
                .if     \row
                move.l  (a2)+,d0
                add.l   d3,d0
                move.l  d0,LK_PTR(a1)
                .else
                move.l  (a2)+,LK_PTR(a1)
                .endif
                move.w  (a2)+,LK_CELL-2(a1)
                move.l  (a2)+,LK_CELL(a1)
                .endif
                PAIM
                .endm
ymxr_pk:        movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                bsr.w   ymxr_prow
                PLK     1
ymxr_pk0:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                PLK     0

; A lookup instance (lookup_start.S, ymxr_lstart): the offset of its
; kind's descriptor (lookup_kinds.S, ymxr_kinds) from ymxr_bbase, which
; a4 has; the instance's address; its page byte in a word's low byte;
; the loop word; the last row's place where the kind counts; each
; column's register in a word's low byte, its place at row 0 and its
; loop cell, in the descriptor's order of the columns; and the vector's
; word address. The descriptor's offsets place each value in the
; instance, so one writer covers the ten kinds, whose columns are
; irregular distances apart. \row is 1 where the row d2 is added to each
; place. The last row's place is R - 1 past the first place at row 0 at
; any row. \arm is 1 in a writer of an armed start, which ends at
; ymxr_parmt in place of the vector's aim.
                .macro  PLOOK   row,arm
                move.w  (a2)+,d3                ; the descriptor
                movea.l (a2)+,a1                ; the instance
                move.w  KD_PAGE(a4,d3.w),d0
                move.w  (a2)+,d1
                move.b  d1,(a1,d0.w)            ; the page byte
                move.w  KD_CELLS(a4,d3.w),d1    ; the first loop cell
                move.w  (a2)+,-2(a1,d1.w)       ; the loop word
                move.w  KD_LASTP(a4,d3.w),d0
                beq.s   .cols\~
                move.w  (a2)+,(a1,d0.w)         ; the last row's place
.cols\~:        move.w  KD_COLS(a4,d3.w),d4     ; the columns less 1
.col\~:         move.w  KD_SEL(a4,d3.w),d0
                move.w  (a2)+,d5
                move.b  d5,(a1,d0.w)            ; the register
                move.w  KD_PTR(a4,d3.w),d0
                .if     YMXR_PCREL
                .if     \row
                move.w  (a2)+,d5
                add.w   d2,d5
                move.w  d5,(a1,d0.w)            ; the place
                .else
                move.w  (a2)+,(a1,d0.w)
                .endif
                move.w  (a2)+,(a1,d1.w)         ; the loop cell
                .else
                .if     \row
                move.l  (a2)+,d5
                add.l   d2,d5
                move.l  d5,(a1,d0.w)
                .else
                move.l  (a2)+,(a1,d0.w)
                .endif
                move.l  (a2)+,(a1,d1.w)
                .endif
                add.w   #CELL_STRIDE,d1
                addq.w  #4,d3                   ; the next column's offsets
                dbra    d4,.col\~
                .if     \arm
                bra.w   ymxr_parmt
                .else
                PAIM
                .endif
                .endm
; ymxr_plk, a start or a recut under a cut 1 to 127 (cut.S) on a counted
; lookup kind: after the call the values ymxr_prow reads, then F and L as
; longs (ymxr_pcut), then ymxr_pl's values with each place at row F.
ymxr_plk:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                bsr.w   ymxr_prow
                bsr.w   ymxr_pcut
                bra.s   ymxr_pl1
ymxr_pl:        movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                bsr.w   ymxr_prow
ymxr_pl1:       move.l  d3,d2                   ; the row
                PLOOK   1,0
ymxr_pl0:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                PLOOK   0,0
                .if     YMXR_DEFER
; ymxr_pla, a lookup instance of an armed start (deferred.S, ymxr_arm):
; the place, a long, then ymxr_pl's values; ymxr_pl0a, ymxr_pl0's
; values. Each writes at the level ymxr_parm leaves, and the instance
; into ymxr_parmh in place of the vector's aim (ymxr_parmt).
ymxr_pla:       movea.l (sp)+,a2
                move.l  (a2)+,d2
                bra.s   ymxr_pl1a
ymxr_pl0a:      movea.l (sp)+,a2
                moveq   #0,d2
ymxr_pl1a:      PLOOK   1,1
                .endif

; A recut of the counted kind that runs, which keeps its registers, its
; page byte and the vector (cut.S, ymxr_recut): after the call the offset
; of the kind's descriptor from ymxr_bbase, the handler's
; address, the loop word, the last row's place, L - F, a word under
; YMXR_PCREL and a long otherwise, and each column's place at row F and
; its loop cell in the descriptor's order of the columns. The places
; move by the rows past F of the first column's place, at TICK_PTR,
; where F to L includes its row, and to row F otherwise. ymxr_pxkt, the
; testing entry, has the test's values (PTEST) before them.
ymxr_pxkt:      movea.l (sp)+,a2
                PTESTO
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                PTEST
                bra.s   ymxr_pxk1
ymxr_pxk:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
ymxr_pxk1:      move.w  (a2)+,d3                ; the descriptor
                movea.l (a2)+,a1                ; the handler
                move.w  KD_CELLS(a4,d3.w),d1    ; the first loop cell
                move.w  (a2)+,-2(a1,d1.w)       ; the loop word
                move.w  KD_LASTP(a4,d3.w),d0
                move.w  (a2)+,(a1,d0.w)         ; the last row's place
                .if     YMXR_PCREL
                move.w  (a2)+,d4                ; L - F
                move.w  TICK_PTR(a1),d2
                sub.w   (a2),d2                 ; less the place at row F
                cmp.w   d4,d2
                .else
                move.l  (a2)+,d4
                move.l  TICK_PTR(a1),d2
                sub.l   (a2),d2
                cmp.l   d4,d2
                .endif
                bls.s   .cols
                moveq   #0,d2
.cols:          move.w  KD_COLS(a4,d3.w),d4     ; the columns less 1
.col:           move.w  KD_PTR(a4,d3.w),d0
                .if     YMXR_PCREL
                move.w  (a2)+,d5
                add.w   d2,d5
                move.w  d5,(a1,d0.w)            ; the place
                move.w  (a2)+,(a1,d1.w)         ; the loop cell
                .else
                move.l  (a2)+,d5
                add.l   d2,d5
                move.l  d5,(a1,d0.w)
                move.l  (a2)+,(a1,d1.w)
                .endif
                add.w   #CELL_STRIDE,d1
                addq.w  #4,d3                   ; the next column's offsets
                dbra    d4,.col
                move.w  (sp)+,sr
                jmp     (a2)
                .if     YMXR_DEFER
; The armed handler placed again by a recut while its start is pending
; (ymxr_bxplace), as ymxr_xplace (cut.S) places it: after the call the
; offset of the kind's descriptor from ymxr_bbase, the handler's address,
; each column's place in the descriptor's order of the columns, a word
; under YMXR_PCREL and a long otherwise, and the word of the last row's
; place, which the handler has where KD_LASTP is other than 0.
ymxr_pxp:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                move.w  (a2)+,d3                ; the descriptor
                movea.l (a2)+,a1                ; the handler
                move.w  KD_COLS(a4,d3.w),d4     ; the columns less 1
                move.w  d3,d1
.col:           move.w  KD_PTR(a4,d1.w),d0
                .if     YMXR_PCREL
                move.w  (a2)+,(a1,d0.w)         ; the place
                .else
                move.l  (a2)+,(a1,d0.w)
                .endif
                addq.w  #4,d1
                dbra    d4,.col
                move.w  KD_LASTP(a4,d3.w),d0
                beq.s   .end
                move.w  (a2),(a1,d0.w)          ; the last row's place
.end:           addq.l  #2,a2
                move.w  (sp)+,sr
                jmp     (a2)
                .endif

; The remap of a square (lookup_remap.S, ymxr_remap): the mask and the
; level of the row the square is at, which bit 7 of its immediate marks,
; at level 7, and with the deferred start the hook's copy of the mask
; (SQ_HMASK). The values: the square's address, the mask and row 1's
; level, a byte each, and row 0's level in a word's low byte. d0, a1 and
; a2 clobbered.
ymxr_psq:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                movea.l (a2)+,a1
                .if     YMXR_DEFER
                move.b  (a2),SQ_HMASK(a1)
                .endif
                move.b  (a2)+,SQ_MASK(a1)
                tst.b   SQ_VAL(a1)
                bpl.s   .row0
                move.b  (a2),SQ_VAL(a1)         ; row 1's level
                addq.l  #3,a2
                move.w  (sp)+,sr
                jmp     (a2)
.row0:          move.b  2(a2),SQ_VAL(a1)
                addq.l  #3,a2
                move.w  (sp)+,sr
                jmp     (a2)

                .endif

; The control register Timers C and D share, at level 7: the bits of
; the other timer kept by the mask of PCD, and the select or'ed in, the
; low byte of the word after the call. ymxr_pcdd writes Timer D's select
; and ymxr_pcdc Timer C's. d0 keeps the status register.
                .macro  PCD     keep
                movea.l (sp)+,a2
                move.w  sr,d0
                ori.w   #$0700,sr
                move.b  $FFFFFA1D.w,d1
                and.b   #\keep,d1
                or.b    1(a2),d1
                move.b  d1,$FFFFFA1D.w
                move.w  d0,sr
                jmp     2(a2)
                .endm
ymxr_pcdd:      PCD     $F0
ymxr_pcdc:      PCD     $0F

; ---------------------------------------------------------------- the model


; The model of the timers' ticks (#473), following, a pass at the head of
; the advance where its count in WS_LEFT reaches 0 or more (play.S): in
; the frame of the next event, in the frame after a start the model reads
; (emits.S, EMARK), which adds 2 to the high byte of WS_LEFT without the
; lookup and in an arming, and with the deferred start in the frame after
; an arming (deferred.S), which adds 4.
; The low 24 bits of WS_LEFT are minus the frames from the frame being
; prepared to the frame of the next event; the high byte is $FF before a
; start, 1 in the frame after one start where no event is due, and 3 in
; the frame after one arming or two starts where no event is due. a0 the
; workspace; d0 to d5, a1, a2, a4 and a5 clobbered, registers the advance
; sets after the pass.
;
; Following counts frames: frame 0 is the subtune's first, n the frame
; being prepared, and WS_NEXT the frame of the next event, n where the
; count is 0. A start in frame n - 1 whose row resets the timer and the
; place (bits 7, 6 and 5) is followed from it (ymxr_mone); with the lookup
; the start writes the head of a list (emits.S, EMARK), and the first read
; that sets later frames follows it (ymxr_bres; #473, decision 19). A
; start with bit 7, 6 or 5 clear is not followed: where a read of the
; select then differs from the timer, the tools print a warning (#473,
; decision 17). A read of the select in the record returns 0 from frame
; FX_FHALT on. With the lookup a
; recut of the followed source moves the halt: the record lists the recut
; (ymxr_bfol), the pass leaves the record as it is, and the first read
; that sets later frames resolves the list (ymxr_bres), which writes the
; halt and makes it the next event where it comes first. A start of
; another source, which writes FX_FIRST, ends the following. Without the
; lookup, after one start and no event, the record whose FX_MARK is
; negative, the halt of the start is the next event where it comes before
; it (ymxr_mlater); an
; event whose halt a start ended is a pass that halts no timer. Otherwise
; the pass reads each record, and the next event is the earliest FX_FHALT,
; 65,535 frames on at most (ymxr_mscan). The pass returns to the advance.
ymxr_mfol:      move.b  WS_LEFT(a0),d0          ; the high byte, then $FF
                st      WS_LEFT(a0)             ; again
                subq.b  #1,d0                   ; 1: one start, no event
                .if     YMXR_MAP=0
                bne.w   ymxr_mscan
                lea     WS_FX(a0),a2            ; the start's record
                tst.b   FX_MARK(a2)
                bmi.s   .one
                lea     FX_SIZE(a2),a2
                tst.b   FX_MARK(a2)
                bmi.s   .one
                lea     FX_SIZE(a2),a2
                tst.b   FX_MARK(a2)
                bmi.s   .one
                lea     FX_SIZE(a2),a2
                tst.b   FX_MARK(a2)
                bpl.w   ymxr_bmodeled           ; a later start ended it
.one:           move.l  WS_LEFT(a0),d0          ; n, s + 1, into FX_FSTART
                add.l   WS_NEXT(a0),d0
                move.l  d0,FX_FSTART(a2)
                lea     ymxr_mnow(pc),a4
                lea     ymxr_mlater(pc),a5
                bra.w   ymxr_mone

; After one start and no event, q of the start, d3, in the record a2
; (ymxr_mfol): its halt n + q, and the next event where it comes before
; it. Without the lookup alone.
ymxr_mlater:    move.l  WS_LEFT(a0),d0          ; minus the frames to the
                move.l  WS_NEXT(a0),d2          ; next event
                add.l   d0,d2                   ; n
                move.l  d3,d1
                add.l   d2,d3
                move.l  d3,FX_FHALT(a2)         ; n + q
                move.b  #1,FX_MARK(a2)
                add.l   d1,d0                   ; q less the frames to the
                bpl.s   .back                   ; next event
                move.l  d3,WS_NEXT(a0)          ; the halt comes before it
                neg.l   d1
                move.l  d1,WS_LEFT(a0)
.back:          bra.w   ymxr_bmodeled
                .endif

; Each record (ymxr_mfol), with d0.b the high byte of WS_LEFT less 1,
; odd where an event is due: a start in frame n - 1 without the lookup
; (ymxr_mone), a halt in
; frame n, the end of a following another source's start makes, and the
; next event; a record that lists recuts is left to its readers.
ymxr_mscan:     move.l  WS_NEXT(a0),d2          ; n, the frame of the event
                lsr.b   #1,d0                   ; where it is due, and
                bcs.s   .records                ; otherwise r frames before
                add.l   WS_LEFT(a0),d2          ; it
.records:       moveq   #-1,d4                  ; the earliest halt: none yet
                lea     WS_FX(a0),a2
                moveq   #3,d5
.fx:
                .if     YMXR_DEFER
                move.w  FX_PENDING(a2),d0       ; and FX_MARK, the low byte
                cmp.w   #MARK_STOP,d0           ; a stopped timer, as each
                beq.s   .next                   ; timer no row starts is
                bgt.s   .rest
                tst.w   d0
                beq.s   .next                   ; not followed
                bmi.w   .pend                   ; a deferred start (stage 4)
                .else
.mark:          move.b  FX_MARK(a2),d0
                beq.s   .next                   ; not followed
                .if     YMXR_MAP=0
                bmi.s   .start
                .endif
                cmp.b   #MARK_STOP,d0
                bcc.s   .rest
                .endif
.read:
                .if     YMXR_MAP
                cmp.b   #MARK_RECUTS,d0         ; a list of recuts, or a
                beq.s   .next                   ; start: its readers resolve
                .endif                          ; it
.on:            move.l  FX_FIRST(a2),d0
                cmp.l   FX_FROM(a2),d0
                bne.s   .off                    ; another source's start
                move.l  FX_FHALT(a2),d0         ; the frames to the halt
                sub.l   d2,d0
                ble.s   .halt
.least:         cmp.l   d4,d0                   ; the earliest
                bcc.s   .next
                move.l  d0,d4
                bra.s   .next
.halt:          move.l  a2,d1                   ; its test where it is near
                bsr.w   ymxr_mhnow              ; frame n (#473, decision 1)
                clr.b   FX_SELECT(a2)
                bset    #4,FX_MARK(a2)          ; MARK_DONE (ymxr_mat)
                bra.s   .next
.rest:
                .if     YMXR_DEFER&(YMXR_MAP=0)
                tst.b   d0
                bmi.s   .start
                .endif
                cmp.b   #MARK_ROW,d0            ; stopped or halted, or a
                bne.s   .next                   ; row of pass 3b
                bsr.w   ymxr_mnew
                .if     YMXR_DEFER
.marked:        move.b  FX_MARK(a2),d0          ; a switch or a row read
                beq.s   .next
                cmp.b   #MARK_STOP,d0
                bcs.s   .read
                bra.s   .rest
                .else
                bra.s   .mark
                .endif
.off:           clr.b   FX_MARK(a2)
.next:          lea     FX_SIZE(a2),a2
                dbra    d5,.fx
                cmp.l   #65535,d4               ; the next event, 65,535
                bls.s   .arm                    ; frames on at most
                move.l  #65535,d4
.arm:           add.l   d4,d2
                move.l  d2,WS_NEXT(a0)
                neg.l   d4
                move.l  d4,WS_LEFT(a0)
                bra.w   ymxr_bmodeled
                .if     YMXR_MAP=0
.follow:        move.l  d3,d0
                add.l   d2,d3
                move.l  d3,FX_FHALT(a2)         ; n + q
                move.b  #1,FX_MARK(a2)
                bra.w   .least
.start:         move.l  d2,FX_FSTART(a2)        ; a start in frame n - 1
                lea     .now(pc),a4
                lea     .follow(pc),a5
                bra.w   ymxr_mone
.now:           moveq   #0,d0                   ; the halt in frame n
                move.l  a2,d1
                bsr.w   ymxr_mhnow
                bra.w   .next
                .endif
                .if     YMXR_DEFER
; A start armed in frame n - 1 (FX_PENDING $80): its switch predicted,
; or where it comes after frame n, left to the next pass, $81 (ymxr_mpf).
; A start the pass of frame n - 1 left ($81), or with the lookup whose
; running source a recut in frame n - 1 moved ($82), or whose running
; timer a row of frame n - 1 wrote ($83): its switch predicted
; (ymxr_mleft). A start pending whose switch the model predicts ($FF):
; the switch in frame FX_PF, an event, and from that frame on the record
; the armed start's (ymxr_mperf). Otherwise ($FE) the start stays pending
; in the model.
.pend:          cmp.w   #$FE00,d0               ; FX_PENDING the high byte
                bcc.s   .due                    ; predicted, or unpredictable
                cmp.w   #$8100,d0
                bcc.s   .left
                bsr.s   ymxr_mpf                ; $81: d4 1, the next pass
                bra.s   .due
.left:          bsr.w   ymxr_mleft
.due:           cmp.b   #$FF,FX_PENDING(a2)
                bne.w   .marked
                move.l  FX_PF(a2),d0
                sub.l   d2,d0
                bgt.s   .ahead
                bsr.w   ymxr_mperf
                bra.w   .marked
.ahead:         cmp.l   d4,d0
                bcc.w   .marked
                move.l  d0,d4
                bra.w   .marked
                .endif

                .if     YMXR_DEFER
; Rule 4 of stage 4 (#473): a deferred start continues the phase of the
; running source. Tick j of the anchor (equates.S, FX_ANCHOR) is AO + j T
; past the play call of frame AS, T the running rate, and tick 1 reads row
; AR.
;
; The switch of the start armed in frame a = n - 1 (deferred.S, ymxr_arm),
; the record a2 and n in d2. A tick comes before frame a's play call where
; it is less than C cycles past tick 0, C the cycles from tick 0 to that
; play call rounded up: r L - AO, r = a - AS. Tick m = E - AR + 1 reads E,
; the last row of the running source (ymxr_mend), and PD, the first tick
; after that play call that reads E, past it, is m T - C where m T is C or
; more, and otherwise, where the source repeats, a later pass of its loop
; (ymxr_mloop). The anchor moves to frame a, tick 0 at -C and tick 1 at
; row AR, and the switch comes before frame FX_PF = a + 1 + q, q PD over L
; rounded down; FX_PENDING is then $FF, and where q is 0 ymxr_mperf
; performs the switch in the pass (ymxr_mscan). Where L is a whole word
; and PD is past L + G, q is 1 or more under the near rule as well: FX_PD
; is then PD, the anchor stays, FX_PENDING is $81, d4 is 1, and the next
; pass predicts the switch (ymxr_mpfl, from ymxr_mleft). With the lookup
; E and RR are words in FX_PF, which a recut in the frame reads
; (ymxr_bxrecut), and where either is past a word ymxr_mpfs computes the
; switch. Where
; AR is past E, m or the loop's rows are past a word, a quotient is past
; a word, m T is below C in a source that plays once, or m T less C is
; past 32 bits, ymxr_mpfs computes the switch. Without the anchor, or
; 65,536 frames or more past it, FX_PENDING is $FE, and the model leaves
; the start pending. d0, d1, d3, a1, a4 and a5 clobbered.
ymxr_mpf:       tst.b   FX_AOK(a2)
                bne.s   .on
.none:          move.b  #$FE,FX_PENDING(a2)
                rts
.on:            movea.l d4,a4                   ; d4 and d5 kept
                movea.l d5,a5
                move.w  FX_T(a2),d5             ; T of the running source
                move.l  d2,d4
                subq.l  #1,d4                   ; a
                sub.l   FX_AS(a2),d4            ; r
                cmp.l   #65535,d4
                bhi.w   .far
                moveq   #0,d0                   ; r L, rounded up
                move.w  WS_LW(a0),d0
                beq.s   .part
                mulu    d4,d0
                bra.s   .c
.part:          move.l  d4,d0                   ; L with a fraction
                movea.l d2,a1
                bsr.w   ymxr_mtimes             ; d1 its cycles, d2.w the
                move.l  d1,d0                   ; fraction
                tst.w   d2
                beq.s   .whole
                addq.l  #1,d0
.whole:         move.l  a1,d2
.c:             sub.l   FX_AO(a2),d0
                move.l  d0,d4                   ; C
                bsr.w   ymxr_mend               ; E in d0, RR in d1
                .if     YMXR_MAP
                move.l  d0,d3                   ; E and RR as words, which a
                or.l    d1,d3                   ; recut in the frame reads
                swap    d3                      ; where the pass leaves the
                tst.w   d3                      ; switch; past a word
                bne.w   .slow                   ; ymxr_mpfs
                move.w  d0,FX_PF(a2)
                move.w  d1,FX_PF+2(a2)
                .endif
                move.l  FX_AR(a2),d3
                sub.l   d3,d0
                bcs.w   .slow                   ; AR past E
                addq.l  #1,d0                   ; m
                cmp.l   #$FFFF,d0
                bhi.w   .slow
                movea.l d0,a1
                mulu    d5,d0                   ; m T
                tst.l   d4
                ble.s   .early
                sub.l   d4,d0                   ; PD, m T - C
                bcc.s   .pd
                add.l   a1,d3                   ; E + 1
                sub.l   d1,d3                   ; less RR, the loop's rows
                neg.l   d0                      ; D, C less m T
                bsr.w   ymxr_mloop
                bcc.s   .pd
                bra.w   .slow
.early:         move.l  d4,d1                   ; C at most 0: m T less C
                neg.l   d1
                add.l   d1,d0
                bcs.w   .slow
.pd:            tst.w   WS_G(a0)
                bne.w   .g
                moveq   #0,d1                   ; where L is a whole word
                move.w  WS_LW(a0),d1            ; and PD past it, the
                beq.s   .known                  ; switch after frame n, PD
                cmp.l   d1,d0                   ; for the next pass
                bhi.s   .leave
.known:         move.l  d0,FX_PD(a2)            ; d1 L, 0 where L has a
                move.l  d2,d3                   ; fraction
                subq.l  #1,d3
                move.l  d3,FX_AS(a2)
                neg.l   d4
                move.l  d4,FX_AO(a2)
                tst.l   d1                      ; q, by subtraction where it
                beq.s   .div                    ; is below 2 and L a whole
                cmp.l   d1,d0
                bcs.s   .now                    ; q 0
                sub.l   d1,d0
                cmp.l   d1,d0
                bcs.s   .next                   ; q 1
                add.l   d1,d0
.div:           move.l  d0,d3
                bsr.w   ymxr_mq
                add.l   d2,d3
                move.l  d3,FX_PF(a2)
                bra.s   .set
.next:          move.l  d2,d3
                addq.l  #1,d3
                move.l  d3,FX_PF(a2)
                bra.s   .set
.far:           move.b  #$FE,FX_PENDING(a2)
                bra.s   .back
.leave:         move.l  d0,FX_PD(a2)
                move.b  #$81,FX_PENDING(a2)
                moveq   #1,d4                   ; the next frame's pass
                move.l  a5,d5
                rts
.set:           st      FX_PENDING(a2)
.back:          move.l  a4,d4
                move.l  a5,d5
                rts
.now:           move.l  d2,FX_PF(a2)            ; the switch in frame n, in
                move.l  a4,d4                   ; this pass: ymxr_mperf
                move.l  a5,d5                   ; returns to the pass with
                bra.w   ymxr_mperf              ; FX_PENDING 0
; ymxr_mpfl, the pass after one that left the switch ($81; ymxr_mleft),
; with n less 1 in d2 as at that pass: C as that pass computed it, r L
; with L a whole word less AO, and PD of FX_PD, then the anchor, q and
; the switch as above.
ymxr_mpfl       equ     *
                movea.l d4,a4                   ; d4 and d5 kept
                movea.l d5,a5
                move.l  d2,d4
                subq.l  #1,d4                   ; a
                sub.l   FX_AS(a2),d4            ; r, a word at that pass
                moveq   #0,d1
                move.w  WS_LW(a0),d1            ; L, for .known
                move.l  d1,d0
                mulu    d4,d0                   ; r L
                sub.l   FX_AO(a2),d0
                move.l  d0,d4                   ; C
                move.l  FX_PD(a2),d0
                tst.w   WS_G(a0)
                beq.w   .known
                bra.s   .gk
; Where G is not 0 (#473, decision 1): PD and the anchor as above, q by
; the near rule (ymxr_mqn), WS_NEARS for the switch's test, and in a pass
; where q is 0 the switch in it. Where L is a whole word and PD is past L
; + G, q is 1 or more under the near rule as well, and the switch is left
; to the next pass.
.g:             moveq   #0,d1
                move.w  WS_LW(a0),d1
                beq.s   .gk
                moveq   #0,d3
                move.w  WS_G(a0),d3
                add.l   d1,d3
                cmp.l   d3,d0
                bhi.s   .leave
.gk:            move.l  d0,FX_PD(a2)
                move.l  d2,d3
                subq.l  #1,d3
                move.l  d3,FX_AS(a2)
                neg.l   d4
                move.l  d4,FX_AO(a2)
                move.l  d0,d3
                bsr.w   ymxr_mqn                ; q by the near rule
                move.l  a2,d1
                bsr.w   ymxr_msset
                add.l   d2,d3
                move.l  d3,FX_PF(a2)
                cmp.l   d2,d3
                bne.s   .set
                bra.s   .now
.slow:          move.l  a4,d4
                move.l  a5,d5

; The switch of ymxr_mpf by division: k, the ticks before frame a's play
; call, ceil(X / T) - 1 for X the cycles from tick 0 to that play call,
; where X is above 0, and otherwise 0; the anchor moved to frame a and
; tick k; then the tick j that reads the last row of the running source
; (ymxr_mend), PD = AO + j T past frame a's play call, and the switch
; before frame FX_PF = a + 1 + q, q PD over L rounded down (ymxr_mq).
; FX_PENDING is then $FF. Past the end of a source that plays once or with
; PD past 32 bits it is $FE, and the model leaves the start pending. E and
; RR are ymxr_mend's, and at ymxr_mpfw those of the routine at a5. d0, d1,
; d3, a1 and a5 clobbered.
ymxr_mpfs:      lea     ymxr_mend(pc),a5
ymxr_mpfw:      movem.l d2/d4-d5,-(sp)
                move.b  #$FE,FX_PENDING(a2)
                tst.b   FX_AOK(a2)
                beq.w   .out
                moveq   #7,d1                   ; T of the running source:
                and.b   FX_ASEL(a2),d1          ; the prescaler times the
                beq.w   .out                    ; count, 0 for 256
                add.w   d1,d1
                lea     ymxr_mpre-2(pc),a1
                move.w  (a1,d1.w),d5
                moveq   #0,d0
                move.b  FX_AC(a2),d0
                bne.s   .count
                move.w  #256,d0
.count:         mulu    d0,d5
                move.l  d2,d4
                subq.l  #1,d4                   ; a
                move.l  d4,d0
                sub.l   FX_AS(a2),d0            ; the frames from the anchor
                cmp.l   #65535,d0
                bhi.w   .out
                bsr.w   ymxr_mtimes             ; d1 its cycles, d2.w the
                sub.l   FX_AO(a2),d1            ; fraction: X, less 1 where
                tst.w   d2                      ; it is a whole number of
                bne.s   .whole                  ; cycles
                subq.l  #1,d1
.whole:         move.l  FX_AR(a2),d3
                tst.l   d1
                bmi.s   .none                   ; no tick before the play call
                move.l  d1,d0                   ; k and the remainder r, in
                divu    d5,d0                   ; one division where k is a
                bvs.s   .long                   ; word
                moveq   #0,d1
                move.w  d0,d1
                add.l   d1,d3                   ; the row of tick k + 1
                clr.w   d0
                swap    d0
                bra.s   .tick
.long:          move.l  d3,-(sp)
                move.l  d1,d3
                move.w  d5,d0
                bsr.w   ymxr_mfq
                add.l   (sp)+,d3
                moveq   #0,d0
                swap    d1
                move.w  d1,d0
.tick:          not.l   d0                      ; tick k at -1 - r
                bra.s   .moved
.none:          move.l  d1,d0                   ; tick 0 at -1 - X
                not.l   d0
.moved:         move.l  d0,FX_AO(a2)
                move.l  d4,FX_AS(a2)
                jsr     (a5)                    ; E in d0, RR in d1
                cmp.l   d0,d3
                bls.s   .in                     ; inside the first pass
                cmp.l   d0,d1
                bhi.s   .out                    ; ended: the source plays once
                sub.l   d1,d3                   ; RR and the rows past it
                move.l  d0,d4                   ; modulo the loop's rows,
                sub.l   d1,d4                   ; E - RR + 1
                addq.l  #1,d4
                movem.l d0-d1/d5,-(sp)
                .if     YMXR_DEFER
                bsr.w   ymxr_mpass
                .else
                bsr.w   ymxr_rem
                .endif
                movem.l (sp)+,d0-d1/d5
                add.l   d1,d3
.in:            move.l  d3,FX_AR(a2)
                sub.l   d3,d0                   ; j, E - AR + 1
                addq.l  #1,d0
                move.l  d0,d3
                move.w  d5,d1
                bsr.w   ymxr_mmul               ; j T
                bcs.s   .out
                move.l  FX_AO(a2),d0            ; PD
                bmi.s   .back
                add.l   d0,d3
                bcs.s   .out
                bra.s   .pd
.back:          add.l   d0,d3
.pd:            move.l  d3,FX_PD(a2)
                bsr.w   ymxr_mq
                tst.w   WS_G(a0)
                beq.s   .pf
                move.l  FX_PD(a2),d0            ; the near rule (#473,
                bsr.w   ymxr_mnear              ; decision 1)
                move.l  a2,d1
                bsr.w   ymxr_msset
.pf:            add.l   FX_AS(a2),d3
                addq.l  #1,d3
                move.l  d3,FX_PF(a2)
                st      FX_PENDING(a2)
.out:           movem.l (sp)+,d2/d4-d5
                rts

; The rows of the anchor's move past RR modulo the loop's rows
; (ymxr_mpfs), d3 modulo d4 into d3, as ymxr_rem makes it, and the
; quotient, the passes that end at the ticks the anchor moves over, added
; to FX_APASS of the record a2, modulo 256. Where the loop's rows are past
; a word, the quotient's bits come one a subtraction. d0 and d5
; clobbered.
                .if     YMXR_DEFER
ymxr_mpass:     cmp.l   #$FFFF,d4
                bhi.s   .long
                move.l  d3,d5
                divu    d4,d5
                bvc.s   .one
                move.l  d3,d5                   ; the quotient past a word:
                clr.w   d5                      ; the high word's remainder,
                swap    d5                      ; then the low word's, whose
                divu    d4,d5                   ; quotient has the low byte
                move.w  d3,d5
                divu    d4,d5
.one:           add.b   d5,FX_APASS(a2)
                clr.w   d5
                swap    d5                      ; the remainder
                move.l  d5,d3
                rts
.long:          moveq   #0,d0                   ; the quotient's low byte
                move.l  d4,d5                   ; the rows doubled while at
.up:            cmp.l   d3,d5                   ; or below the number
                bhi.s   .down
                add.l   d5,d5
                bcc.s   .up
                roxr.l  #1,d5                   ; the carry back as bit 31
.down:          cmp.l   d4,d5                   ; then halved back to the
                bcs.s   .quot                   ; rows, and subtracted where
                add.b   d0,d0                   ; it fits, a bit of the
                cmp.l   d5,d3                   ; quotient each
                bcs.s   .half
                sub.l   d5,d3
                addq.b  #1,d0
.half:          lsr.l   #1,d5
                bra.s   .down
.quot:          add.b   d0,FX_APASS(a2)
                rts
                .endif

; The switch of a start the pass of frame n - 1 left (FX_PENDING $81;
; ymxr_mpf), the record a2 and n in d2: as that pass predicts it, from PD
; in FX_PD (ymxr_mpfl with n - 1). With the lookup, the switch
; of a start whose running source a recut in frame n - 1 moved ($82;
; ymxr_bxrecut): as the recut predicts it, from E and RR of ymxr_mend
; before it, words in FX_PF (ymxr_mentry). The anchor moves to frame n - 1's play call
; under the running cut before the recut, tick 0 the last tick before it
; (ymxr_mpfw), and where the switch is then predictable, row AR is row F
; of the new cut where that cut excludes it, and the switch is predicted
; again under the new cut (ymxr_mpfs). With $83 a row of frame n - 1
; wrote the running timer (ymxr_mprate). FX_AOK is set, as it was at that
; pass, that recut or that row, whose frame can clear it after. d0, d1,
; d3, a1, a4 and a5 clobbered.
ymxr_mleft:     st      FX_AOK(a2)
                cmp.b   #$82,FX_PENDING(a2)
                bhi.s   ymxr_mprate
                .if     YMXR_MAP
                beq.s   .entry
                .endif
                subq.l  #1,d2
                bsr.w   ymxr_mpfl
                addq.l  #1,d2
                .if     YMXR_MAP
                rts
.entry:         lea     ymxr_mentry(pc),a5
                bsr.w   ymxr_mpfw
                cmp.b   #$FF,FX_PENDING(a2)
                bne.s   .back                   ; the switch unpredictable
                bsr.w   ymxr_bxfix
                bra.w   ymxr_mpfs
                .endif
.back:          rts

; The switch of a start pending, predicted again after a row of frame
; n - 1 that wrote the running timer (ymxr_mprow), the record a2 and n in
; d2. The anchor moves to that frame's play call at the rate before the
; row, tick 0 the last tick before it (ymxr_mpfs), so phi, the cycles
; from the play call to the next tick, is AO + T. The row's flags,
; FX_ROWF, change it as at ymxr_mnew: the timer's reset makes phi the new
; T, and a select without it scales phi by the new prescaler over the
; old; a count alone leaves it. AO is then phi less the new T, FX_AC and
; FX_ASEL the rate after the row, and AR row F of the running cut where
; the row resets the place (ymxr_bxfix). FX_T is the new T and FX_KEY -1,
; so a start computes its T. A select of 0 leaves the switch
; unpredictable. d0, d1, d3, a1 and a5 clobbered.
ymxr_mprate:    bsr.w   ymxr_mpfs
                cmp.b   #$FF,FX_PENDING(a2)
                bne.w   .back
                moveq   #7,d1                   ; P, the prescaler before
                and.b   FX_ASEL(a2),d1
                add.w   d1,d1
                lea     ymxr_mpre-2(pc),a1
                move.w  (a1,d1.w),d1
                bsr.s   .t
                move.l  d0,d3                   ; phi
                add.l   FX_AO(a2),d3
                tst.b   FX_ROWF(a2)
                bpl.s   .count                  ; the select unset
                moveq   #7,d0
                and.b   FX_SELECT(a2),d0
                move.b  d0,FX_ASEL(a2)
                beq.s   .stop
                add.w   d0,d0
                move.w  (a1,d0.w),d0            ; P', the one after
                cmp.w   d1,d0
                beq.s   .count
                mulu    d0,d3                   ; phi P' over P: 256 P' at
                divu    d1,d3                   ; most, a word
                move.w  d0,d1
                clr.w   d0
                move.w  d3,d0
                move.l  d0,d3
.count:         moveq   #$40+ROW_COUNT,d0       ; the count the row wrote
                and.b   FX_ROWF(a2),d0
                beq.s   .rate
                move.b  FX_COUNT(a2),FX_AC(a2)
.rate:          bsr.s   .t
                move.w  d0,FX_T(a2)
                moveq   #-1,d1
                move.l  d1,FX_KEY(a2)
                btst    #6,FX_ROWF(a2)
                beq.s   .phase
                move.l  d0,d3
.phase:         sub.l   d0,d3
                move.l  d3,FX_AO(a2)
                btst    #5,FX_ROWF(a2)
                beq.s   .place
                clr.l   FX_AR(a2)
                .if     YMXR_MAP
                bsr.w   ymxr_bxfix
                .endif
.place:         bra.w   ymxr_mpfs
.stop:          move.b  #$FE,FX_PENDING(a2)
.back:          rts
; T, the count FX_AC, 0 for 256, times the prescaler d1, into d0.
.t:             moveq   #0,d0
                move.b  FX_AC(a2),d0
                subq.b  #1,d0
                addq.w  #1,d0
                mulu    d1,d0
                rts
                .if     YMXR_MAP

; E and RR of the entry of ymxr_mleft, the words of FX_PF.
ymxr_mentry:    moveq   #0,d0
                move.w  FX_PF(a2),d0
                moveq   #0,d1
                move.w  FX_PF+2(a2),d1
                rts
                .endif

; The set-up of the record a3 after a drop (deferred.S, ymxr_pend), at the
; first row that reads the timer (ymxr_mat), d1 FX_ARATE plus 1. The
; arming left the following of the timer in the anchor. The record is then
; as after a switch whose rate a row wrote (ymxr_mperfr): FX_MARK
; MARK_SWITCH, or MARK_LSWITCH on a source that loops, FX_KEY the running
; rate, with no R of ymxr_mone under it, and FX_ARATE -1. Z where the
; model did not predict the switch of the dropped start: the timer is not
; followed. d0, d1 and a1 clobbered.
ymxr_mdrop:     subq.b  #DROP_LOST+1,d1
                beq.s   .back
                clr.l   FX_KEY(a3)
                move.b  FX_ASEL(a3),FX_KEY+1(a3)
                move.b  FX_AC(a3),FX_KEY+2(a3)
                moveq   #-1,d0
                move.l  d0,FX_RLIM(a3)
                move.l  d0,FX_RQ(a3)
                st      FX_ARATE(a3)
                bsr.w   ymxr_mhead
                move.l  DT_REPEAT-DT_PAYLOAD(a1),d0
                cmp.l   DT_ROWS-DT_PAYLOAD(a1),d0
                beq.s   .once
                move.b  #MARK_LSWITCH,FX_MARK(a3)
.once:          moveq   #1,d0                   ; followed
.back:          rts

; ymxr_mperf where a row wrote the rate while the start was pending
; (ymxr_mprow): the switch at the count of the start, FX_ACN, and its
; select, in FX_ACTL, which stays the record's. FX_COUNT is then the
; count the row kept, which a later row without one writes (SPEC.md 4.3
; step 4), FX_KEY the running rate, with no R of ymxr_mone under it, and
; FX_ARATE -1.
ymxr_mperfr:    move.b  FX_COUNT(a2),-(sp)
                move.b  FX_ACN(a2),FX_COUNT(a2)
                moveq   #7,d0
                and.b   FX_ACTL(a2),d0
                move.b  d0,FX_SELECT(a2)
                sf      FX_ARATE(a2)
                bsr.s   ymxr_mperf
                move.l  (a2),d0
                and.l   #$FFFF00,d0
                move.l  d0,FX_KEY(a2)
                moveq   #-1,d0
                move.l  d0,FX_RLIM(a2)
                move.l  d0,FX_RQ(a2)
                st      FX_ARATE(a2)
                move.b  (sp)+,FX_COUNT(a2)
                rts

; The switch in frame n, at or past FX_PF (ymxr_mscan), the record a2:
; the armed start copied into the record (effect.S, COPYARM), and the
; anchor at the switch, PD past frame AS's play call, with tick 1 T' past
; it where the start sets bit 6, the timer's reset, and the old count at
; the new prescaler past it otherwise, and row FX_APLACE; then, where the
; source plays once, its halt followed: the tick that reads its last row
; E, E - AR + 1 ticks past tick 0, and the halt in the first frame whose
; play call comes after it, which the pass then reads (FX_MARK 1, with
; the lookup MARK_SWITCH, whose recut reads the anchor, ymxr_bfol). With
; the lookup FX_T is T': where FX_T differs, T' goes into FX_T and FX_KEY
; is -1, so a start computes its T. E is R - 1, or row L of a running cut
; 1 to 127, or where WS_EARLY is set
; the first marked row from row AR on of the general handler's source or
; of two or three columns (ymxr_mstop). A source that loops has FX_MARK
; MARK_LSWITCH and FX_FROM its first row: a row or a recut after the
; switch reads the timer from the anchor (ymxr_mat). A select of 0 stops
; the timer at the switch, and the anchor is clear. Where the model put
; the switch near the start of frame n, d2, the frame gets its test, and
; the halt comes by the near rule (#473, decision 1). Where a row wrote
; the rate while the start was pending, the start's comes first
; (ymxr_mperfr). d0, d1, d3, a1, a4 and a5 clobbered.
ymxr_mperf:     tst.b   FX_ARATE(a2)
                bmi.s   ymxr_mperfr
                tst.b   WS_NEARS(a0)
                beq.s   .copy
                move.l  a2,d1
                bsr.w   ymxr_meff
                bclr    d1,WS_NEARS(a0)
                beq.s   .copy
                cmp.l   FX_PF(a2),d2
                bne.s   .copy
                addq.w  #4,d1
                bsr.w   ymxr_bnset
                move.b  FX_AC(a2),FX_ACN(a2)    ; the running count (ymxr_bnmove)
                .if     (FX_FIRST2<>(FX_FIRST+4))|(FX_FIRST3<>(FX_FIRST+8))|(FX_ROWS<>(FX_FIRST+12))
                .error  "the four longs the switch copies by movem are apart"
                .endif
.copy:
                .if     YMXR_PERF
                move.b  FX_LOADA(a2),FX_LOADN(a2)
                sf      FX_LOADA(a2)
                .endif
                move.b  FX_SHAPE+ARMOFF(a2),FX_SHAPE(a2)    ; COPYARM, the
                movem.l FX_FIRST+ARMOFF(a2),d0-d1/d3/a1     ; four longs
                movem.l d0-d1/d3/a1,FX_FIRST(a2)            ; from FX_FIRST
                movea.l d0,a5                               ; to FX_ROWS
                .if     YMXR_MAP                            ; by movem and
                move.b  FX_ALEVEL(a2),FX_LEVEL(a2)          ; the first in a5,
                move.b  FX_AMAP(a2),FX_RUN(a2)              ; the cut's bit
                move.b  FX_ACUT(a2),d0                      ; 7 cleared in
                and.b   #$7F,d0                             ; a register
                move.b  d0,FX_CRUN(a2)
                .endif
                move.w  FX_ABANK(a2),FX_BBANK(a2)
                .if     YMXR_MAP
                move.w  FX_BLOOK+ARMOFF(a2),FX_BLOOK(a2)
                st      WS_CDIRTY(a0)
                .endif
                clr.w   FX_PENDING(a2)          ; and FX_MARK, the low byte
                sf      FX_ARATE(a2)
                moveq   #7,d1
                and.b   FX_SELECT(a2),d1
                bne.s   .on
                sf      FX_AOK(a2)              ; a select of 0
                rts
.on:            movea.l d4,a4                   ; d4 kept
                add.w   d1,d1
                lea     ymxr_mpre-2(pc),a1
                move.w  (a1,d1.w),d1            ; P', the prescaler
                moveq   #0,d0
                move.b  FX_COUNT(a2),d0
                bne.s   .count
                move.w  #256,d0
.count:         move.l  FX_PD(a2),d3
                btst    #6,FX_ACTL(a2)
                bne.s   .reset                  ; tick 1 T' past the switch
                moveq   #0,d4
                move.b  FX_AC(a2),d4
                bne.s   .old
                move.w  #256,d4
.old:           sub.w   d0,d4                   ; the old count less the new,
                muls    d1,d4                   ; at P'
                add.l   d4,d3
.reset:         move.l  d3,FX_AO(a2)
                move.l  FX_APLACE(a2),FX_AR(a2)
                st      FX_AOK(a2)
                sf      FX_APASS(a2)            ; as the installer sets it
                mulu    d1,d0                   ; T'
                cmp.w   FX_T(a2),d0
                beq.s   .kt                     ; FX_T is T'
                move.w  d0,FX_T(a2)             ; for a resolve (ymxr_bres),
                moveq   #-1,d1                  ; and the key of a start's T
                move.l  d1,FX_KEY(a2)           ; none (ymxr_mone)
.kt:
                exg     a2,a3
                bsr.w   ymxr_mhead
                exg     a2,a3
                move.l  DT_REPEAT-DT_PAYLOAD(a1),d1
                cmp.l   DT_ROWS-DT_PAYLOAD(a1),d1
                beq.s   .once
                move.l  a5,FX_FROM(a2)          ; the source loops: the
                move.b  #MARK_LSWITCH,FX_MARK(a2)   ; anchor for a row or a
                bra.w   .back                   ; recut (ymxr_mat)
.once:
                movea.l a5,a1
                move.b  FX_SHAPE(a2),d4         ; R: the header's for the
                bmi.w   .back                   ; general handler, and the
                beq.s   .r                      ; record's for the others
                cmp.b   #1,d4
                beq.w   .back
                .if     YMXR_MAP
                moveq   #0,d1
                move.b  FX_CRUN(a2),d1
                bne.w   .cut
                .endif
                move.l  FX_ROWS(a2),d1
.r:             subq.l  #1,d1                   ; R - 1
                tst.b   WS_EARLY(a0)
                beq.s   .e
                cmp.b   #3,d4
                bhi.s   .e                      ; counted
                movem.l d0/d5/a3,-(sp)
                movea.l a2,a3
                move.l  FX_AR(a2),d5
                bsr.w   ymxr_mstop              ; a marker from row AR on
                movem.l (sp)+,d0/d5/a3
.e:             sub.l   FX_AR(a2),d1
                bcs.s   .back                   ; AR past E
                addq.l  #1,d1                   ; the tick that reads E
                cmp.l   #$FFFF,d1
                bhi.s   .long
                mulu    d1,d0
                move.l  d0,d3
                bra.s   .t
.long:          move.l  d1,d3
                move.w  d0,d1
                bsr.w   ymxr_mmul
                bcs.s   .back
.t:             add.l   FX_AO(a2),d3            ; past frame AS's play call
                tst.w   WS_G(a0)
                bne.s   .near
                moveq   #0,d1                   ; over L, by subtraction where
                move.w  WS_LW(a0),d1            ; the quotient is below 2 and
                beq.s   .div                    ; L a whole number of cycles
                moveq   #0,d0
                cmp.l   d1,d3
                bcs.s   .h
                moveq   #1,d0
                sub.l   d1,d3
                cmp.l   d1,d3
                bcs.s   .h
                add.l   d1,d3
.div:           bsr.w   ymxr_mq
                move.l  d3,d0
                bra.s   .h
.near:          bsr.w   ymxr_mqn                ; the near rule
                move.l  a2,d1
                bsr.w   ymxr_mhset
                move.l  d3,d0
.h:             add.l   FX_AS(a2),d0
                addq.l  #1,d0
                move.l  d0,FX_FHALT(a2)
                move.l  FX_FIRST(a2),FX_FROM(a2)
                move.b  #MARK_SWITCH,FX_MARK(a2)    ; for a recut (ymxr_bfol)
.back:          move.l  a4,d4
                rts
                .if     YMXR_MAP
.cut:           movea.l WS_TUNE(a0),a1          ; L of the running cut
                adda.l  TF_CUTS(a1),a1          ; (cut.S, ymxr_xrows)
                lsl.w   #3,d1
                move.l  -2(a1,d1.w),d1
                bra.s   .e
                .endif

                .endif

; The running source of the record a2: in d0 the row whose tick ends it,
; and in d1 RR, R where the source plays once (RR at R). A square ends at
; row 1, its marker, and a source of one row at each tick; every other at
; R - 1, as ymxr_mone reads R, or where it plays once and WS_EARLY is set
; at its first marked row from the anchor's, FX_AR, on (ymxr_mstop);
; under a running cut 1 to 127 at its L, with its loop row as ymxr_xpass
; has it (cut.S), and L + 1 where the source plays once. a1 clobbered.
ymxr_mend:      move.b  FX_SHAPE(a2),d0
                bmi.s   .square                 ; a square and a source of
                subq.b  #1,d0                   ; one row run on their whole
                beq.s   .one                    ; table
                .if     YMXR_MAP
                tst.b   FX_CRUN(a2)
                bne.s   .cut
                .endif
                tst.b   d0
                bmi.s   .header                 ; the general handler
                move.l  FX_ROWS(a2),d0          ; R in the record
                bra.s   .rr
.header:        movea.l FX_FIRST(a2),a1
                move.l  DT_ROWS-DT_PAYLOAD(a1),d0
.rr:            exg     a2,a3
                bsr.w   ymxr_mhead
                exg     a2,a3
                move.l  DT_REPEAT-DT_PAYLOAD(a1),d1
                cmp.l   DT_ROWS-DT_PAYLOAD(a1),d1
                bne.s   .loop                   ; the source repeats
                move.l  d0,d1                   ; RR at R
                .if     YMXR_DEFER
                tst.b   WS_EARLY(a0)
                beq.s   .loop
                movem.l d1/d5/a3,-(sp)
                subq.l  #1,d1                   ; R - 1, or a marker from
                movea.l a2,a3                   ; row AR on
                move.l  FX_AR(a2),d5
                bsr.w   ymxr_mstop
                move.l  d1,d0
                movem.l (sp)+,d1/d5/a3
                rts
                .else
                bra.s   .loop
                .endif
.one:           moveq   #1,d0
                moveq   #0,d1
                bra.s   .loop
.square:        moveq   #2,d0
                moveq   #0,d1
.loop:          subq.l  #1,d0                   ; R - 1
                rts
                .if     YMXR_MAP
; Under a running cut 1 to 127.
.cut:           exg     a2,a3
                bsr.w   ymxr_mhead
                exg     a2,a3
                move.l  DT_REPEAT-DT_PAYLOAD(a1),d1     ; RR
                cmp.l   DT_ROWS-DT_PAYLOAD(a1),d1
                bne.s   .crr
                moveq   #-1,d1                  ; the source plays once
.crr:           moveq   #0,d0
                move.b  FX_CRUN(a2),d0
                lsl.w   #3,d0
                movea.l WS_TUNE(a0),a1
                adda.l  TF_CUTS(a1),a1
                lea     -6(a1,d0.w),a1          ; F and L, as ymxr_xrows
                move.l  4(a1),d0                ; reads them
                cmp.l   (a1),d1
                bcs.s   .cfirst
                cmp.l   d0,d1
                bls.s   .cback                  ; F to L includes RR
                tst.l   d1
                bmi.s   .conce
.cfirst:        move.l  (a1),d1
.cback:         rts
.conce:         move.l  d0,d1                   ; L + 1
                addq.l  #1,d1
                rts
                .endif

                .if     YMXR_DEFER

; The first tick that reads E, the last row of a source that repeats, at
; or after a time D cycles past such a tick (ymxr_mpf, ymxr_bnarm): d0.l
; D, d3.l the loop's rows, E + 1 - RR, and d5.w T; out in d0.l the cycles
; from that time to the tick, P less D modulo P, or 0 where P divides D, P
; = (E + 1 - RR) T, a pass of the loop, and in the low byte of a1 the
; passes from that tick's to the tick, D over P rounded up, modulo 256.
; D modulo P is D less P up to three times, then one division by P where
; P is a word, and otherwise T times the quotient of D over T modulo the
; loop's rows, plus the remainder of D over T; D over P is the
; subtractions, plus that division's quotient or the quotient of D over T
; over the loop's rows. CS where RR is past E, as in a source that plays
; once, or where the loop's rows or a quotient are past a word. d1 and
; d3 clobbered.
ymxr_mloop:     tst.l   d3
                ble.s   .slow                   ; RR past E: the source
                cmp.l   #$FFFF,d3               ; plays once
                bhi.s   .slow
                move.l  d3,d1
                mulu    d5,d3                   ; P
                suba.l  a1,a1                   ; the passes
                sub.l   d3,d0                   ; D less P, up to three
                bcs.s   .less                   ; times, then a division
                addq.w  #1,a1
                sub.l   d3,d0
                bcs.s   .less
                addq.w  #1,a1
                sub.l   d3,d0
                bcs.s   .less
                addq.w  #1,a1
                cmp.l   #$FFFF,d3
                bhi.s   .wide
                divu    d3,d0
                bvs.s   .wide
                adda.w  d0,a1                   ; the quotient's low byte
                clr.w   d0
                swap    d0                      ; D modulo P, Z where 0
                bra.s   .mod
.wide:          divu    d5,d0                   ; D over T, and D modulo T:
                bvs.s   .slow                   ; D modulo P is the first
                move.l  d0,-(sp)                ; modulo the loop's rows,
                swap    d0                      ; times T, plus the second
                clr.w   d0
                swap    d0
                cmp.w   d1,d0
                bcs.s   .rows
                divu    d1,d0
                adda.w  d0,a1                   ; the quotient's low byte
                clr.w   d0
                swap    d0
.rows:          mulu    d5,d0
                move.l  (sp)+,d1
                clr.w   d1
                swap    d1
                add.l   d1,d0
                bra.s   .mod
.less:          add.l   d3,d0                   ; D modulo P
.mod:           tst.l   d0
                beq.s   .back
                addq.w  #1,a1                   ; rounded up
                sub.l   d0,d3
                move.l  d3,d0
.back:          rts
.slow:          ori.b   #1,ccr
                rts

; d3.l cycles over L, rounded down, into d3.l: in one division where L is
; a whole number of cycles below 65,536 and the quotient a word, and
; otherwise by ymxr_mfq. d0, d1 and a1 clobbered.
ymxr_mq:        moveq   #0,d0
                move.w  WS_LW(a0),d0
                beq.w   ymxr_mfq
                move.l  d3,d1
                divu    d0,d1
                bvs.w   ymxr_mfq
                moveq   #0,d3
                move.w  d1,d3
                rts

; A start at the frame (effect.S, _now), a3 the record and d2 the control
; byte. The anchor is clear, and an arming derives it (ymxr_manch). Where
; the row resets the timer and the place (bits 7, 6 and 5), FX_APASS is
; 0, as the start's writer sets the pass count (ymxr_paim), and the start
; goes on at ymxr_mlstart; otherwise, where FX_MARK is not 0, the gap and
; the end of a list of recuts follow (ymxr_mtakes). The start's path
; writes bank 0 into FX_BBANK once its writes are appended, which read
; the running handler's bank. d0 clobbered.
ymxr_banchor:   cmp.b   #$E0,d2
                bcc.s   .on
                sf      FX_AOK(a3)
                tst.b   FX_MARK(a3)
                bne.w   ymxr_mtakes
                rts
.on:            sf      FX_APASS(a3)
                .endif

; A start of source d1 whose control byte d2 is $E0 or more, on the
; record a3 (emits.S, ETAKES; ymxr_banchor): the model counts the place
; of a source that loops from the start, FX_MARK MARK_LOOP, FX_FROM the
; source's first row and FX_FSTART s + 1, s the frame (equates.S). The
; start of a source that plays once writes its mark after it (EMARK). A
; target of two columns whose second the handler writes first, setNoiseA
; to setNoiseC, has the place of that column in FX_FROM, as FX_FIRST has. A
; start of copy from frame, whose tag is -8, is followed on an effect that
; defers a start, with the place of its first column in FX_FROM
; (ymxr_bcopystart), and leaves the record as it is on another. FX_FSTOP
; goes below 0, so ymxr_mrows scans the source for its marker where
; FX_FROM is the source's first row. d0 clobbered.
ymxr_mlstart:   move.w  d1,d0
                lsl.w   #3,d0
                .if     YMXR_MAP
                cmp.b   #-8,WS_SOURCES-1(a0,d0.w)
                bne.s   .on
                tst.b   WS_SOURCES-4(a0,d0.w)   ; an address that ends in -8
                bpl.s   .on
                .if     YMXR_DEFER
                tst.b   FX_DEFERS(a3)           ; copy from frame (3.1.7)
                beq.s   .out
                .else
                bra.s   .out                    ; copy from frame (3.1.7)
                .endif
.on:
                .endif
                move.l  WS_SOURCES-8(a0,d0.w),FX_FROM(a3)
                cmp.b   #22,FX_TARGET(a3)       ; setNoiseA to setNoiseC: the
                bcs.s   .from                   ; second column, whose place
                cmp.b   #24,FX_TARGET(a3)       ; is FX_FIRST, a stride on
                bhi.s   .from
                add.w   #WS_WIDE-4,d0
                move.w  0(a0,d0.w),d0
                swap    d0
                clr.w   d0
                swap    d0
                add.l   d0,FX_FROM(a3)
ymxr_mlfrom     equ     *                       ; ymxr_mtakek enters here
.from:          st      FX_FSTOP(a3)
                move.b  #MARK_LOOP,FX_MARK(a3)
                move.l  WS_LEFT(a0),d0          ; s: minus the frames to the
                swap    d0                      ; next event, the low 24 bits
                ext.w   d0                      ; with the sign of bit 23
                swap    d0
                add.l   WS_NEXT(a0),d0
                addq.l  #1,d0
                move.l  d0,FX_FSTART(a3)
.out:           rts

; The near rule (#473, decision 1), for an event D cycles past a play
; call, D in d0.l, and q, D over L rounded down, in d3.l. Where G is 0
; or q is past a word, d0 is 0. Otherwise, where q is 1 or more and D
; less q L is at most G, the event comes within G after the play call q
; frames on and counts as before it: d3 is q - 1 and d0 is -1. Where (q
; + 1) L less D is at most G, it comes within G before the play call q +
; 1 frames on: d3 is q and d0 is -1. Otherwise d3 is q and d0 is 0. The
; flags are d0's. d1 clobbered.
ymxr_mnear:     tst.w   WS_G(a0)
                beq.s   .no
                cmp.l   #65535,d3
                bhi.s   .no
                movem.l d2-d4,-(sp)
                move.l  d0,d4                   ; D
                move.l  d3,d0
                bsr.w   ymxr_mtimes             ; q L: d1 its cycles, d2.w
                move.l  4(sp),d3                ; its fraction
                sub.l   d1,d4                   ; D less q L's cycles
                moveq   #0,d0
                move.w  WS_G(a0),d0
                tst.l   d3
                beq.s   .before
                cmp.l   d0,d4
                bhi.s   .before
                subq.l  #1,d3                   ; within G after
                bra.s   .near
.before:        move.l  WS_L(a0),d1             ; (q + 1) L less D, its
                sub.l   d4,d1                   ; cycles and fraction
                add.w   WS_LF(a0),d2
                bcc.s   .f
                addq.l  #1,d1
.f:             cmp.l   d0,d1
                bcs.s   .near                   ; within G before
                bne.s   .far
                tst.w   d2
                beq.s   .near
.far:           movem.l (sp)+,d2-d4
.no:            moveq   #0,d0
                rts
.near:          move.l  d3,4(sp)
                movem.l (sp)+,d2-d4
                moveq   #-1,d0
                rts

; q of D cycles where D has a fraction, after a row of pass 3b: d3.l q
; of the whole cycles, d5.l the whole cycles and d6.w the fraction. Where
; (q + 1) L is above the whole cycles and at most D, q + 1. Every other
; register kept.
ymxr_mqf:       tst.w   d6
                beq.s   .back
                movem.l d0-d3,-(sp)
                move.l  d3,d0
                addq.l  #1,d0
                cmp.l   #65535,d0
                bhi.s   .keep
                bsr.w   ymxr_mtimes
                cmp.l   d5,d1
                bne.s   .keep
                cmp.w   d6,d2
                bhi.s   .keep
                addq.l  #1,12(sp)
.keep:          movem.l (sp)+,d0-d3
.back:          rts

; q of D cycles, d3.l in D and out q, and the near rule (ymxr_mnear):
; d0.l -1 where the event is near the start of frame q, and 0 otherwise.
; Where L is a whole number of cycles below 65,536 and G is not 0, q is 0
; or 1 by subtraction, and otherwise the quotient of one division whose
; remainder is D less q L: the rule compares that remainder and L less
; it with G, as words. d1 and a1 clobbered.
ymxr_mqn:       moveq   #0,d1
                move.w  WS_LW(a0),d1            ; L, a word
                beq.s   .any
                tst.w   WS_G(a0)
                beq.s   .any
                moveq   #0,d0                   ; q 0
                cmp.l   d1,d3
                bcs.s   .rule
                moveq   #1,d0                   ; q 1
                sub.l   d1,d3
                cmp.l   d1,d3
                bcs.s   .rule
                add.l   d1,d3
                move.l  d3,d0                   ; q and D less q L
                divu    d1,d0
                bvs.s   .any
                move.l  d0,d3
                clr.w   d3
                swap    d3
                swap    d0
                clr.w   d0
                swap    d0
.rule:          tst.w   d0
                beq.s   .before
                cmp.w   WS_G(a0),d3
                bls.s   .after                  ; within G after frame q's
.before:        sub.w   d3,d1                   ; play call; L less D less q
                cmp.w   WS_G(a0),d1             ; L within G before frame q
                bls.s   .near                   ; + 1's
                move.l  d0,d3
                moveq   #0,d0
                rts
.after:         subq.l  #1,d0
.near:          move.l  d0,d3
                moveq   #-1,d0
                rts
.any:           move.l  d3,-(sp)
                moveq   #0,d0
                cmp.l   WS_L(a0),d3
                bcs.s   .quot                   ; D below L
                move.w  WS_LW(a0),d0
                beq.s   .fq
                move.l  d3,d1
                divu    d0,d1
                bvs.s   .fq
                move.w  d1,d0
                bra.s   .quot
.fq:            bsr.w   ymxr_mfq
                move.l  d3,d0
.quot:          move.l  d0,d3
                move.l  (sp)+,d0
                bra.w   ymxr_mnear

; The effect of the record at d1.l, 0 to 3, into d1.
ymxr_meff:      sub.l   a0,d1
                sub.l   #WS_FX,d1
                cmp.w   #FX_SIZE,d1
                bcs.s   .e0
                cmp.w   #FX_SIZE*2,d1
                bcs.s   .e1
                cmp.w   #FX_SIZE*3,d1
                bcs.s   .e2
                moveq   #3,d1
                rts
.e2:            moveq   #2,d1
                rts
.e1:            moveq   #1,d1
                rts
.e0:            moveq   #0,d1
                rts

; Bit e of WS_NEARH, the halt in FX_FHALT of the record at d1.l near the
; start of its frame, e the record's effect: set where d0.b is -1 and
; cleared where it is 0, the effect read only where d0.b is -1 or
; WS_NEARH is other than 0. d1 clobbered.
ymxr_mhset:     tst.b   d0
                bne.s   .set
                tst.b   WS_NEARH(a0)
                beq.s   .back
.set:           bsr.s   ymxr_meff
                tst.b   d0
                beq.s   .clear
                bset    d1,WS_NEARH(a0)
.back:          rts
.clear:         bclr    d1,WS_NEARH(a0)
                rts

; Bit e of WS_NEARS, the switch in FX_PF of the record at d1.l near the
; start of its frame, as ymxr_mhset. d1 clobbered.
ymxr_msset:     tst.b   d0
                bne.s   .set
                tst.b   WS_NEARS(a0)
                beq.s   .back
.set:           bsr.s   ymxr_meff
                tst.b   d0
                beq.s   .clear
                bset    d1,WS_NEARS(a0)
.back:          rts
.clear:         bclr    d1,WS_NEARS(a0)
                rts

; A halt of the record at d1.l, d0.l frames from frame n, the frame being
; prepared, 0 or below: the record's bit of WS_NEARH cleared, and where it
; was set and d0 is 0, the frame's test of the halt (ymxr_bnset). d1
; clobbered.
ymxr_mhnow:     tst.b   WS_NEARH(a0)
                beq.s   .no
                bsr.s   ymxr_meff
                bclr    d1,WS_NEARH(a0)
                beq.s   .no
                tst.l   d0
                beq.s   ymxr_bnset
.no:            rts

; The halt of a start in frame n - 1 in frame n (ymxr_mone, from
; ymxr_mfol), then the advance; ymxr_mlater goes to the advance at once.
                .if     YMXR_MAP=0
ymxr_mnow:      tst.b   WS_NEARH(a0)
                beq.w   ymxr_bmodeled
                moveq   #0,d0
                move.l  a2,d1
                bsr.s   ymxr_mhnow
                bra.w   ymxr_bmodeled
                .endif

; A test of an event near the start of the frame being prepared (#473,
; decision 1): bit d1 of WS_NEARM, bit e the halt of effect e and bit 4 +
; e its switch. The first bit of a frame writes a branch over the
; frame's last instruction (play.S, ymxr_clpast) to ymxr_bnmove, and
; clears WS_NEARW, which the rows after it set (effect.S, ENEAR): a
; switch's test comes before the frame's rows. d1 kept.
ymxr_bnset:     tst.b   WS_NEARM(a0)
                bne.s   .set
                .if     YMXR_DEFER
                clr.b   WS_NEARW(a0)
                .endif
                move.l  a1,-(sp)
                lea     ymxr_clpast(pc),a1
                move.l  ymxr_bnbra(pc),(a1)
                movea.l (sp)+,a1
.set:           bset    d1,WS_NEARM(a0)
                rts

; The frame's end where it has tests of events near its start
; (ymxr_bnset): the frame's code, from BS_CODE of the slot a2 to a6, moved
; up 6 bytes a test, and the tests at its head, the switches first, each
; the call of ymxr_pnswitch or ymxr_pnhalt, the test's value and the
; effect's offset in ymxr_timers. A switch's is the call of ymxr_pnatonce
; where the frame writes the effect's timer or vector, or tests its halt
; (#473, decision 28; WS_NEARW), its value the count of the running timer
; from before the switch, which ymxr_mperf leaves in FX_ACN, and 0
; otherwise; a halt's is the count in the effect's record. WS_NEARM and
; WS_NEARW cleared and the frame's last instruction written back, then
; made here.
ymxr_bnmove:    movem.l d0-d2/a1/a3,-(sp)
                lea     ymxr_clpast(pc),a1
                move.l  ymxr_bnend(pc),(a1)
                move.b  WS_NEARM(a0),d0
                moveq   #0,d2                   ; the tests' bytes
                moveq   #7,d1
.count:         btst    d1,d0
                beq.s   .c
                addq.w  #6,d2
.c:             dbra    d1,.count
                lea     BS_CODE(a2),a3
                move.l  a6,d1
                sub.l   a3,d1
                lsr.w   #1,d1                   ; the code's words
                movea.l a6,a3
                adda.w  d2,a6
                movea.l a6,a1
                bra.s   .next
.word:          move.w  -(a3),-(a1)
.next:          dbra    d1,.word
                lea     BS_CODE(a2),a1
                .if     YMXR_DEFER
                moveq   #$0F,d2
                and.b   d0,d2
                or.b    d2,WS_NEARW(a0)         ; a halt tested: the switch at once
                moveq   #4,d1
                lea     WS_FX+FX_ACN(a0),a3
.switch:        btst    d1,d0
                beq.s   .sn
                move.l  #$4EAC0000+((ymxr_pnswitch-ymxr_bbase)&$FFFF),(a1)+
                move.w  d1,d2
                subq.w  #4,d2
                clr.b   (a1)+
                btst    d2,WS_NEARW(a0)
                beq.s   .sv
                move.w  #(ymxr_pnatonce-ymxr_bbase)&$FFFF,-3(a1)
                move.b  (a3),-1(a1)
.sv:            lsl.w   #3,d2
                move.b  d2,(a1)+
.sn:            lea     FX_SIZE(a3),a3
                addq.w  #1,d1
                cmp.w   #8,d1
                bne.s   .switch
                .endif
                moveq   #0,d1
                lea     WS_FX+FX_COUNT(a0),a3
.halt:          btst    d1,d0
                beq.s   .hn
                move.l  #$4EAC0000+((ymxr_pnhalt-ymxr_bbase)&$FFFF),(a1)+
                .if     YMXR_DEFER
                tst.b   FX_ARATE-FX_COUNT(a3)   ; the running timer's count
                beq.s   .hc                     ; in FX_KEY (ymxr_mperfr)
                move.b  FX_KEY+2-FX_COUNT(a3),(a1)+
                bra.s   .hw
.hc:
                .endif
                move.b  (a3),(a1)+              ; the count
.hw:
                move.w  d1,d2
                lsl.w   #3,d2
                move.b  d2,(a1)+
.hn:            lea     FX_SIZE(a3),a3
                addq.w  #1,d1
                cmp.w   #4,d1
                bne.s   .halt
                clr.b   WS_NEARM(a0)
                .if     YMXR_DEFER
                clr.b   WS_NEARW(a0)
                .endif
                movem.l (sp)+,d0-d2/a1/a3
ymxr_bnend:     move.w  #$4ED5,(a6)+            ; jmp (a5), as ymxr_clpast
                bra.w   ymxr_clpast+4

                .if     YMXR_DEFER
; The switch of a start armed in frame a, the frame being prepared, where
; G is not 0 (#473, decision 1; deferred.S, ymxr_arm), and the tick of the
; running source that reads its last row E comes within G of frame a's
; play call: the tick counts as after the hook, the switch comes at frame
; a + 1, and the arming's tail is ymxr_ptailn. As in ymxr_mpf, tick j is j
; T past tick 0, tick 0 is C cycles before that play call, C = r L - AO
; rounded up, r = a - AS, and tick m = E - AR + 1 reads E. Where T less P'
; is G or more, P' the running prescaler, and a tick comes from G before
; the play call to G after it, C - G modulo T 0 or T less it at most 2 G:
; PD', the cycles from G before the play call to the first tick from there
; on that reads E, is m T less C - G, or a later pass of the loop
; (ymxr_mloop). Where PD' is at most 2 G: the anchor at frame a, FX_PD the
; tick's cycles past the play call, FX_PF a + 1 and FX_PENDING $FF. Where
; the tick comes B cycles before the play call, the call makes the start
; (ymxr_ptailn): a start that resets the timer (bit 6) starts it there,
; and FX_PD is 0; under any other the timer runs on from the tick, and
; FX_PD is less than 0 by B times the start's prescaler over P', rounded
; down, a word since B is below T. A start that keeps the prescaler has
; the model's ticks at an early and a late call. A start that changes it
; has them at a call r L past frame AS's; at a call W cycles later its
; ticks are W less W times the start's prescaler over P' past the model's,
; and a whole count at the start's prescaler more where a tick comes in
; the W cycles. The call's target is written over ymxr_ptail's, 24 bytes
; before a6, and the effect's offset in ymxr_timers and m_s are appended:
; m_s is the effect's pass count once that tick has run (ticks.S,
; PASSEND), modulo 256: FX_APASS, the count after tick 0, plus 1 for the
; pass of tick m, plus n, the passes of the loop past it, 0 where the tick
; is tick m and D over P rounded up otherwise, D the cycles from tick m to
; G before the play call and P a pass of the loop. Otherwise the record is
; as the arming left it, and the next advance's pass computes the switch
; (ymxr_mpf), as at G 0. A branch of the arming enters it, a3 the record
; and d6 the effect, and it ends at the arming's end (ymxr_armdone): d0,
; d3 to d7, a1, a4 and a5 clobbered, d1 kept.
ymxr_bnarm:     tst.b   FX_AOK(a3)
                beq.s   .far                    ; the anchor unknown
                moveq   #7,d5                   ; the running prescaler, not
                and.b   FX_ASEL(a3),d5          ; 0 at an arming
                moveq   #0,d4
                move.b  FX_AC(a3),d4
                subq.b  #1,d4                   ; the count, 256 for 0
                addq.w  #1,d4
                add.w   d5,d5
                lea     ymxr_mpre-2(pc),a1
                move.w  (a1,d5.w),d5            ; P'
                mulu    d5,d4                   ; T
                moveq   #0,d7
                move.w  WS_G(a0),d7
                move.w  d4,d0
                sub.w   d5,d0
                cmp.w   d7,d0
                bcs.s   .far                    ; T less P' below G: the hook
                move.l  WS_LEFT(a0),d3          ; a: minus the frames to the
                swap    d3                      ; next event, the low 24 bits
                ext.w   d3                      ; with the sign of bit 23,
                swap    d3                      ; and that event's frame
                add.l   WS_NEXT(a0),d3
                sub.l   FX_AS(a3),d3            ; r
                cmp.l   #65535,d3
                bhi.s   .far
                move.w  WS_LW(a0),d0
                beq.s   .part
                mulu    d0,d3                   ; r L
.c:             sub.l   FX_AO(a3),d3            ; C
                sub.l   d7,d3                   ; less G
                ble.s   .exact
                move.l  d3,d0                   ; C - G modulo T, in one
                divu    d4,d0                   ; division where the
                bvs.s   .two                    ; quotient is a word
.rem:           clr.w   d0
                swap    d0
                beq.s   .exact                  ; a tick at C - G
                sub.l   d4,d0
                add.l   d7,d0
                add.l   d7,d0
                bpl.s   .exact                  ; the next at most 2 G on
.far:           bra.w   ymxr_armdone
.two:           clr.w   d0                      ; otherwise the high word's
                swap    d0                      ; remainder, then the low
                divu    d4,d0                   ; word's
                move.w  d3,d0
                divu    d4,d0
                bra.s   .rem
.part:          move.l  d3,d0                   ; L with a fraction
                movem.l d1-d2,-(sp)
                bsr.w   ymxr_mtimes             ; d1 its cycles, d2.w the
                move.l  d1,d3                   ; fraction
                tst.w   d2
                beq.s   .whole
                addq.l  #1,d3
.whole:         movem.l (sp)+,d1-d2
                bra.s   .c
.exact:         move.l  d1,a4
                movea.l a2,a5
                movea.l a3,a2
                bsr.w   ymxr_mend               ; E in d0, RR in d1
                movea.l a5,a2
                movea.l d1,a1
                move.l  a4,d1
                sub.l   FX_AR(a3),d0
                bcs.s   .far                    ; AR past E
                addq.l  #1,d0                   ; m
                cmp.l   #$FFFF,d0
                bhi.s   .far
                movea.l d0,a5
                mulu    d4,d0                   ; m T
                tst.l   d3
                ble.s   .early
                sub.l   d3,d0                   ; PD'
                bcc.s   .first
                neg.l   d0                      ; past the first pass: the
                movea.l d1,a4                   ; loop, d1 and d3 in a4 and
                move.l  FX_AR(a3),d1            ; a5, P' in the high word of
                add.l   a5,d1                   ; d5 and T in the low
                sub.l   a1,d1
                movea.l d3,a5
                move.l  d1,d3                   ; E + 1 - RR
                swap    d5
                move.w  d4,d5
                bsr.w   ymxr_mloop              ; n in a1
                bcs.s   .out
                exg     a4,d1
                exg     a5,d3
                clr.w   d5
                swap    d5
                bra.s   .pd
.out:           bra.w   ymxr_armdone
.early:         neg.l   d3                      ; C - G at most 0: m T less
                add.l   d3,d0                   ; C - G
                bcs.s   .out
                neg.l   d3
.first:         suba.l  a1,a1                   ; n 0, the tick tick m
.pd:            sub.l   d7,d0                   ; PD' less G, from the play
                bcs.s   .before                 ; call
                cmp.l   d7,d0
                bhi.s   .out                    ; more than G after it
.at:            move.l  d0,FX_PD(a3)
                move.w  a1,d4                   ; m_s
                add.b   FX_APASS(a3),d4
                addq.b  #1,d4
                add.l   d7,d3                   ; the anchor at frame a,
                neg.l   d3                      ; tick 0 at -C
                move.l  d3,FX_AO(a3)
                move.l  WS_LEFT(a0),d3
                or.l    #$FF000000,d3
                add.l   WS_NEXT(a0),d3
                move.l  d3,FX_AS(a3)
                addq.l  #1,d3
                move.l  d3,FX_PF(a3)            ; the switch at frame a + 1
                st      FX_PENDING(a3)
                move.l  d1,a4
                moveq   #0,d0
                move.l  a3,d1
                bsr.w   ymxr_msset              ; without a test
                move.l  a4,d1
                move.w  #(ymxr_ptailn-ymxr_bbase)&$FFFF,-24(a6)
                lsl.b   #3,d6
                move.b  d6,(a6)+                ; the effect's offset
                move.b  d4,(a6)+                ; m_s
                bra.w   ymxr_armdone
.before:        moveq   #0,d4                   ; the timer reset at the call
                btst    #6,FX_ACTL(a3)
                bne.s   .minus
                neg.l   d0                      ; B
                moveq   #7,d4                   ; at the start's prescaler
                and.b   FX_SELECT(a3),d4
                add.w   d4,d4
                lea     ymxr_mpre-2(pc),a5
                mulu    (a5,d4.w),d0
                divu    d5,d0                   ; over P'
                moveq   #0,d4
                move.w  d0,d4
.minus:         move.l  d4,d0
                neg.l   d0
                bra.s   .at
                .endif

; The model at init (ymxr_bring), a6 and a0 the workspace and a3 the
; ring's header: a frame's length L in cycles and 1/65,536 of a cycle, the
; header's at 16 and 20 (#473, decision 11), or where both are 0 L0,
; MFP_CLOCK over the tune's rate; WS_EARLY set where a source that plays
; once has a marker before its last row, in the column the handler writes
; last; and the next event 65,535 frames past frame 0, the count one more
; for frame 0's advance. G, the header's word at 22 up to 32,767; the
; tests and their counts clear (#473, decision 1), and with the deferred
; start the pass counts (WS_NPASS) and WS_XPEND (ymxr_bcxon). Each
; record's timer is stopped at place 0 before its first start: FX_MARK
; MARK_STOP, FX_FROM the parked first row that init writes into FX_FIRST,
; and FX_FPH 0, a count no row has written, so the gap follows a first
; start below $E0 (ymxr_mtakes). d0 to d2 and a1 to a3 clobbered.
ymxr_minit:     moveq   #0,d0
                move.w  22(a3),d0               ; G
                cmp.w   #32767,d0
                bls.s   .g
                move.w  #32767,d0
.g:             move.w  d0,WS_G(a0)
                clr.l   WS_NEARM(a0)            ; the tests and the counts,
                clr.l   WS_NACT(a0)             ; and two pass counts after
                .if     YMXR_DEFER
                clr.w   WS_NPASS(a0)            ; and two before them
                .if     YMXR_MAP
                sf      WS_XPEND(a0)
                .endif
                .endif
                lea     WS_FX+FX_MARK(a0),a1    ; each timer stopped
                moveq   #3,d0
.fx:            move.b  #MARK_STOP,(a1)
                move.l  FX_FIRST-FX_MARK(a1),FX_FROM-FX_MARK(a1)
                .if     YMXR_DEFER
                moveq   #3,d1                   ; and whether effect 3 - d0
                sub.w   d0,d1                   ; defers a start, as init.S,
                btst    #4,WS_EFFECTS(a0)       ; ymxr_counts tests it
                beq.s   .nodefer
                btst    d1,ymxr_k_defer+1(pc)
.nodefer:       sne     FX_DEFERS-FX_MARK(a1)
                .endif
                lea     FX_SIZE(a1),a1
                dbra    d0,.fx
                lea     ymxr_clpast(pc),a1
                move.l  ymxr_bnend(pc),(a1)     ; the frame's last instruction
                move.l  16(a3),WS_L(a0)         ; the host's frame length
                move.w  20(a3),WS_LF(a0)
                bne.s   .host
                tst.l   WS_L(a0)
                bne.s   .host
                movea.l WS_TUNE(a6),a1          ; L0, divided by a word: the
                move.w  TF_RATE(a1),d1          ; high word, then the
                moveq   #MFP_CLOCK>>16,d2       ; remainder and the low word,
                divu    d1,d2                   ; then the remainder's
                move.w  d2,WS_L(a0)             ; 1/65,536
                move.w  #MFP_CLOCK&$FFFF,d2
                divu    d1,d2
                move.w  d2,WS_L+2(a0)
                clr.w   d2
                divu    d1,d2
                move.w  d2,WS_LF(a0)
.host:          sf      WS_EARLY(a6)
                movea.l WS_TUNE(a6),a1
                tst.b   TF_EFFECTS(a1)          ; a tune that runs no effect,
                beq.s   .rate                   ; whose sources init leaves
                moveq   #0,d0                   ; unresolved (init.S)
                move.b  TF_SOURCES(a1),d0
                lea     WS_SOURCES(a6),a1
                bra.s   .source
.each:          movea.l (a1)+,a3                ; row 0
                movea.l a3,a2
                move.l  (a1)+,d1                ; the loop cell, 0 where it
                beq.s   .rows                   ; plays once
                addq.l  #3,d1                   ; the tag of two columns
                beq.s   .two
                addq.l  #1,d1                   ; and of three
                bne.s   .source
                moveq   #0,d2
                move.w  WS_WIDE-WS_SOURCES-4(a1),d2 ; the stride from one
                adda.l  d2,a2                   ; column to the next
.two:           tst.l   WS_WIDE-WS_SOURCES-8(a1)
                bne.s   .source                 ; the source repeats
                moveq   #0,d2
                move.w  WS_WIDE-WS_SOURCES-4(a1),d2
                adda.l  d2,a2                   ; the last column
.rows:          move.l  DT_ROWS-DT_PAYLOAD(a3),d1
                bra.s   .row
.test:          tst.b   (a2)+                   ; rows 0 to R - 2
                bmi.s   .early
.row:           subq.l  #1,d1
                bgt.s   .test
.source:        dbra    d0,.each
                bra.s   .rate
.early:         st      WS_EARLY(a6)
.rate:          lea     ymxr_mrow(pc),a1        ; the marker's test (ymxr_mone)
                move.w  #$4E71,(a1)             ; nop
                tst.b   WS_EARLY(a6)
                beq.s   .lf
                move.w  #$6000+((ymxr_mmarker-ymxr_mrow-2)&$FF),(a1)
.lf:            clr.w   WS_LW(a0)               ; L, a whole number of cycles
                tst.w   WS_LF(a0)               ; below 65,536, or 0
                bne.s   .lw
                tst.w   WS_L(a0)
                bne.s   .lw
                move.w  WS_L+2(a0),WS_LW(a0)
.lw:            move.l  #65535,WS_NEXT(a0)      ; frame 65,535
                move.l  #-65536,WS_LEFT(a0)
                rts

; The list of recuts and its resolve (#473, decisions 18 and 19), with
; the routines the resolve shares with the model, here, before
; ymxr_lwmap, which copy.S reaches through the program counter, as the
; model above.
                .if     YMXR_MAP
; The test's values of a testing entry (PTEST), appended at a6 for the
; effect d4 (BTEST): the timer's control register, a byte for the length
; of the values, and the timer's bits, $F0 for Timer C and $0F otherwise;
; d5 the length's address, which BTLEN or BTEST writes once the values
; are appended.
ymxr_btest:     move.w  d4,d5
                add.w   d5,d5
                add.w   d5,d5
                move.l  ymxr_btests(pc,d5.w),(a6)+
                move.l  a6,d5
                subq.l  #2,d5                   ; the length's byte
                rts
; Each effect's timer: its control register, as ymxr_timers lists it, a
; byte for the length and the timer's bits.
ymxr_btests:    dc.w    $FA19,$000F
                dc.w    $FA1D,$000F
                dc.w    $FA1B,$000F
                dc.w    $FA1D,$00F0             ; Timer C's, bits 6 to 4

; The length of a testing entry's values at d5 (BTLEN), from the byte
; after the timer's bits to a6. d5 clobbered.
ymxr_btlen:     move.l  a1,-(sp)
                movea.l d5,a1
                move.l  a6,d5
                sub.l   a1,d5
                subq.l  #2,d5                   ; past the timer's bits
                move.b  d5,(a1)
                movea.l (sp)+,a1
                rts

; The tests of ymxr_bxsel where a recut joins the list: a branch to \1
; where the recut and the running cut are of cut 0, and where the recut's
; class has a writer without a testing entry. d0 clobbered.
                .if     (FX_CUT&1)|(FX_CRUN-FX_CUT-1)
                .error  "FX_CUT and FX_CRUN are not one word"
                .endif
                .macro  BXROOM  res
                tst.w   FX_CUT(a3)              ; the recut's and the
                beq.s   \res                    ; running cut, cut 0
                move.b  FX_SHAPE(a3),d0
                cmp.b   #4,d0
                blt.s   \res                    ; not a counted kind
                tst.b   FX_RUN(a3)
                bne.s   .day\~                  ; a mapping's: ymxr_pxk
                tst.b   FX_BLOOK(a3)
                beq.s   .day\~                  ; cnt: ymxr_pnc
                cmp.b   #4,d0
                beq.s   \res                    ; the lookup instance
                cmp.b   #7,d0                   ; moves to cnt
                beq.s   \res
.day\~:
                .endm

; BXROOM and the class of the recut (JCLASS) in d0 in one pass over the
; record's fields.
                .macro  BXJOIN  res
                tst.w   FX_CUT(a3)              ; the recut's and the
                beq.s   \res                    ; running cut, cut 0
                moveq   #7,d0
                move.b  FX_SHAPE(a3),d1
                cmp.b   #4,d1
                blt.s   \res                    ; not a counted kind
                tst.b   FX_RUN(a3)
                bne.s   .jd\~                   ; a mapping's: ymxr_pxk
                cmp.b   #4,d1
                beq.s   .jk\~
                cmp.b   #7,d1
                bne.s   .jd\~
.jk\~:          tst.b   FX_BLOOK(a3)            ; the lookup instance moves
                bne.s   \res                    ; to cnt
                .if     YMXR_DEFER
                tst.b   FX_PENDING(a3)
                bne.s   .jd\~                   ; ymxr_bxrecut
                .endif
                moveq   #-1,d0                  ; cnt: ymxr_blcnt
.jd\~:
                .endm

; The class of a recut that joins the list, past BXROOM, in d0: -1, cnt,
; where ymxr_brecut's .listed calls ymxr_blcnt, a shape of 4 or 7 through
; the identity without a deferred start pending; and 7 otherwise, where
; ymxr_brecut dispatches the recut. BXROOM has left a shape of 4 or more
; and the lookup instance clear on shapes 4 and 7 through the identity.
                .macro  JCLASS
                moveq   #7,d0
                .if     YMXR_DEFER
                tst.b   FX_PENDING(a3)
                bne.s   .jw\~                   ; ymxr_bxrecut
                .endif
                tst.b   FX_RUN(a3)
                bne.s   .jw\~                   ; a mapping's: ymxr_pxk
                cmp.b   #4,FX_SHAPE(a3)
                beq.s   .jc\~
                cmp.b   #7,FX_SHAPE(a3)
                bne.s   .jw\~
.jc\~:          moveq   #-1,d0                  ; cnt: ymxr_blcnt
.jw\~:
                .endm

; The frame being prepared less s, s the frame of the start the record a3
; follows (FX_FSTART, s + 1), in d1: n is the frame of the next event
; (WS_NEXT) plus the low 24 bits of WS_LEFT, minus the frames to it, at a
; row of the frame, past the model's pass.
                .macro  XDAY
                move.l  WS_LEFT(a0),d1
                or.l    #$FF000000,d1
                add.l   WS_NEXT(a0),d1          ; n
                sub.l   FX_FSTART(a3),d1
                addq.l  #1,d1
                .endm

; XC_FAR is 1 where the last entry of FX_XC is more than 127 bytes past
; the record's first byte, as in the record of a core with the deferred
; start and the lookup. The indexed mode d8(An,Xn) has a displacement of
; -128 to 127, and rmac assembles a displacement past that range as its
; low byte without an error, so there the writes of an entry (ymxr_bxsel,
; ymxr_bxrun) move a3 to FX_XC and back.
XC_FAR          equ     (FX_XC+XN_MOST-1)>127

; The delta d1, 0 to 15, of the entry d0 of the list of the record a3,
; entry 1 or later, into its nibble of FX_XDD: entries 1, 3 and 5 write
; the high nibble of their byte and clear the low one, and entries 2, 4
; and 6 add the low nibble. \base is the offset of a3 in the record, 0,
; or FX_XC where XC_FAR is 1. d0 and d1 clobbered.
                .macro  XNIB    base
                subq.b  #1,d0                   ; the byte, and the nibble
                lsr.b   #1,d0
                bcs.s   .lo\~
                lsl.b   #4,d1
                move.b  d1,FX_XDD-\base(a3,d0.w)
                bra.s   .nb\~
.lo\~:          or.b    d1,FX_XDD-\base(a3,d0.w)
.nb\~:
                .endm

; The recuts of a followed source (#473, decision 18), at a recut
; (ymxr_brecut) before it moves the running cut: where following follows
; the running source, FX_MARK 1, 3, MARK_SWITCH or MARK_RECUTS and
; FX_FROM its row 0, the record lists the recut, its frame less s, s the
; start's frame, and the kept cut, for a resolve at a later read
; (ymxr_bres). The first entry, under FX_MARK 1, 3 or MARK_SWITCH, is a
; recut on a running timer, as the select in the record answers it; the
; record keeps the cut and P0, the row the first tick reads, and FX_MARK
; becomes MARK_RECUTS. Under FX_MARK 1, a start's following, P0 is row F
; of the running cut on shapes 4 to 9 (rule 1), and row 0 otherwise: the
; record keeps that cut, or 0, in FX_XR, the resolve reads F, and FPH is
; 0. Under FX_MARK 3, a resolve's or a row's, P0 is L - J + 1 on shapes 4
; to 10, J -FX_FSTOP and L the running cut's, R - 1 under cut 0, and
; FX_RLIM has it complemented on the others (ymxr_mrow1); under
; MARK_SWITCH, a switch's (ymxr_mperf), s + 1 is AS + 1, FPH AO and P0
; AR, from the anchor (equates.S, FX_ANCHOR). Both keep P0 complemented in
; FX_FSTOP, and FX_XR $FF. A first recut 65,536 frames or more past the
; start ends the following, FX_MARK 0 and the anchor clear, and the select
; keeps its value. A later entry is a recut whose writer reads the timer
; at play (BTEST), which ymxr_bxsel appends where the list has room. A
; recut of a source that loops, bit 3 of FX_MARK, is a row of pass 3b
; without a flag on an effect that defers a start, the place and the
; anchor from the timer (ymxr_mat, ymxr_mnew), where ymxr_mrecut leaves
; it, after a switch or a kept stop; and on another it ends the
; following. a3 the record; d0, d1 and a4 clobbered.
ymxr_bfol:      btst    #5,FX_MARK(a3)          ; MARK_LATE
                beq.s   .read
                bsr.w   ymxr_mlate
.read:          move.b  FX_MARK(a3),d0
                ble.s   .out                    ; a start's control byte
                cmp.b   #MARK_RECUTS,d0
                beq.s   .out                    ; listed (ymxr_bxsel)
                btst    #3,d0                   ; a source that loops
                bne.s   .loops
                cmp.b   #MARK_STOP,d0           ; stopped, halted, or a row
                bcc.s   .out                    ; of pass 3b (ymxr_mnew)
                movea.l FX_FIRST(a3),a4
                cmpa.l  FX_FROM(a3),a4
                beq.s   .on
.out:           rts                             ; another source's start
.on:
                .if     YMXR_DEFER
                cmp.b   #MARK_SWITCH,d0
                bne.s   .day
                move.l  FX_AS(a3),d1            ; the anchor's s + 1, FPH
                addq.l  #1,d1                   ; and P0: AS + 1, AO and AR
                move.l  d1,FX_FSTART(a3)
                move.l  FX_AO(a3),FX_FPH(a3)
                clr.w   FX_FPHF(a3)
                move.l  FX_AR(a3),d1
                not.l   d1
                move.l  d1,FX_FSTOP(a3)
                st      FX_XR(a3)
.day:
                .endif
                XDAY                            ; d1 the frame less s
                cmp.l   #65535,d1
                bls.s   .first
.loops:
                .if     YMXR_DEFER
                tst.b   FX_DEFERS(a3)           ; on an effect that defers a
                beq.s   .end                    ; start a row of pass 3b
                moveq   #0,d0                   ; without a flag
                bsr.w   ymxr_mtake
                cmp.b   #MARK_ROW,FX_MARK(a3)
                beq.s   .out
                .endif
.end:           clr.b   FX_MARK(a3)             ; the following ends
                st      FX_FSTOP(a3)
                .if     YMXR_DEFER
                sf      FX_AOK(a3)              ; with the anchor
                .endif
                rts
.first:         subq.b  #1,d0
                bne.s   .again
                clr.l   FX_FPH(a3)              ; a start's: tick 0 at its
                clr.w   FX_FPHF(a3)             ; play call
                moveq   #0,d0                   ; the cut whose F
                cmp.b   #4,FX_SHAPE(a3)         ; is P0 on rule 1's shapes,
                blt.s   .row                    ; and cut 0, row 0, below
                move.b  FX_CRUN(a3),d0
.row:           move.b  d0,FX_XR(a3)
                bra.s   .listed
.again:         subq.b  #2,d0
                bne.s   .listed                 ; a switch's, P0 above
                st      FX_XR(a3)
                cmp.b   #4,FX_SHAPE(a3)
                bge.s   .cutp
                move.l  FX_RLIM(a3),FX_FSTOP(a3)    ; P0 complemented, as
                bra.s   .listed                 ; ymxr_mnew wrote it
.cutp:          move.l  d1,-(sp)
                moveq   #0,d1
                move.b  FX_CRUN(a3),d1
                beq.s   .whole
                movea.l WS_TUNE(a0),a4
                adda.l  TF_CUTS(a4),a4
                lsl.w   #3,d1
                move.l  -2(a4,d1.w),d1          ; L
                bra.s   .lj
.whole:         move.l  FX_ROWS(a3),d1
                subq.l  #1,d1                   ; R - 1
.lj:            add.l   FX_FSTOP(a3),d1         ; L - J
                addq.l  #1,d1                   ; P0
                not.l   d1
                move.l  d1,FX_FSTOP(a3)         ; P0 complemented
                move.l  (sp)+,d1
.listed:        move.b  #MARK_RECUTS,FX_MARK(a3)
                move.w  d1,FX_XD(a3)            ; the first entry, and the
                move.w  d1,FX_XE(a3)            ; last
                move.b  FX_CUT(a3),FX_XC(a3)
                move.b  #1,FX_XN(a3)
                rts

; The select a recut reads where the record a3 lists recuts (effect.S,
; _xunset), d2 the row's control byte, in d0. Where the recut joins the
; list, its frame less s goes into FX_XE and the frames past the last
; entry into the entry's nibble of FX_XDD, its kept cut into the entry of
; FX_XC, and its writer reads the timer at play; d0 is then -1 where cnt
; recuts the source (ymxr_blcnt), and 7 where ymxr_brecut dispatches the
; recut. Otherwise the list is resolved first (ymxr_bres), and d0 is the
; select in the record, in d3 too where the row resets the timer, as the
; select before the reset. A resolve comes first where the row resets the
; timer, whose stop the frame's code makes before the recut; where the
; list is full; where the recut and the last entry are of cut 0, a recut
; the plain frame leaves out where every entry applied; where the recut's
; class has a writer without a testing entry: a source of shape below 4,
; and the lookup instance of a source of shape 4 or 7 through the
; identity, which moves to cnt (ymxr_brecut, .fmove); 65,536 frames or
; more past the start, or 16 or more past the last entry; and after
; another source's start. A start the model has not read, FX_XN
; XN_START, on a running timer becomes a list where the recut joins it
; (decision 19, lazy-events.md): s + 1 into FX_FSTART, its first row
; into FX_FROM where FX_FROM is another row, with FX_FSTOP below 0
; (ymxr_mrows), its cut into FX_XR, and XN_LIST plus the entry into
; FX_XN, which the resolve reads as the start (ymxr_bres). A start on a
; stopped timer, select 0, resolves first. d1 clobbered.
ymxr_bxsel:     move.l  FX_FIRST(a3),d0
                cmp.l   FX_FROM(a3),d0
                bne.w   .other                  ; another source's start, or
                tst.b   d2                      ; a start not read
                bpl.s   .open
                btst    #6,d2
                beq.s   .open                   ; and the timer's reset:
.res:           bsr.w   ymxr_bres
                move.b  FX_SELECT(a3),d0
                tst.b   d2
                bpl.s   .kept
                btst    #6,d2
                beq.s   .kept
                move.b  d0,d3                   ; the select before the reset
.kept:          rts
.open:          move.b  FX_XN(a3),d1
                bmi.w   .raw                    ; a start not read
                and.b   #XN_LIST-1,d1           ; the entries, also of a
                cmp.b   #XN_MOST,d1             ; start's recuts
                bcc.s   .res                    ; full
                BXJOIN  .res
                swap    d0                      ; the class in the high word
                XDAY
                cmp.l   #65535,d1
                bhi.s   .res
                sub.w   FX_XE(a3),d1            ; the frames past the last
                cmp.w   #15,d1                  ; entry
                bhi.w   .res
                add.w   d1,FX_XE(a3)            ; the last entry's frame
                move.w  #XN_LIST-1,d0           ; less s
                and.b   FX_XN(a3),d0
                .if     XC_FAR
                lea     FX_XC(a3),a3            ; a3 at FX_XC
                move.b  FX_CUT-FX_XC(a3),0(a3,d0.w) ; the entry's kept cut
                XNIB    FX_XC
                lea     -FX_XC(a3),a3
                .else
                move.b  FX_CUT(a3),FX_XC(a3,d0.w)   ; the entry's kept cut
                XNIB    0
                .endif
                addq.b  #1,FX_XN(a3)
                swap    d0
                rts
.other:         tst.b   FX_XN(a3)
                bpl.s   .hres                   ; another source's start
                cmp.l   FX_XD(a3),d0            ; a start not read: its
                bne.s   .hres                   ; first row in FX_XD
                tst.b   d2
                bpl.s   .from
                btst    #6,d2
                bne.s   .hres                   ; the timer's reset
.from:          move.l  d0,FX_FROM(a3)          ; its first row, and no stop
                st      FX_FSTOP(a3)            ; row yet (ymxr_mrows)
                bra.s   .head
.raw:           cmp.l   FX_XD(a3),d0            ; its first row in FX_FROM
                beq.s   .head
.hres:          bra.w   .res
.head:          moveq   #7,d0
ymxr_bxhead     equ     *                       ; (the rig: a start not read)
                and.b   FX_SELECT(a3),d0
                beq.s   .hres                   ; on a stopped timer
                BXROOM  .hres
                move.l  FX_FHALT(a3),d0         ; s + 1: WS_LEFT and WS_NEXT
                or.l    #$FF000000,d0           ; at the start
                add.l   FX_FSTART(a3),d0
                addq.l  #1,d0
                move.l  WS_LEFT(a0),d1
                or.l    #$FF000000,d1
                add.l   WS_NEXT(a0),d1          ; n
                sub.l   d0,d1
                addq.l  #1,d1                   ; the frame less s
                cmp.l   #65535,d1
                bhi.w   .res
                move.l  d0,FX_FSTART(a3)
                move.b  FX_CRUN(a3),FX_XR(a3)   ; row F the first tick reads
                move.w  d1,FX_XD(a3)            ; the recut's frame less
                move.w  d1,FX_XE(a3)            ; s, first and last, and
                move.b  FX_CUT(a3),FX_XC(a3)    ; its kept cut
                move.b  #XN_LIST+1,FX_XN(a3)
                JCLASS
                rts

; A select the row writes without a start where the record a3 lists
; recuts (effect.S, _sel), d1 the select. Where the timer halted before
; the frame the select restarts it, and the source runs on, followed no
; longer (rule 3 of stage 2c): the list gains an entry XC_SELECT. A
; select of 0 stops the timer, and the list is resolved, for the running
; cut, as at a stop; so it is where the list is full, 65,536 frames or
; more past the start or 16 or more past the last entry, and after
; another source's start. The recuts of
; a start the model has not read, XN_LIST plus the entries (ymxr_bxsel),
; are a list as any other. d1 kept; d0 clobbered.
ymxr_bxrun:     move.l  FX_FIRST(a3),d0
                cmp.l   FX_FROM(a3),d0
                bne.s   ymxr_bres               ; another source's start
                tst.b   d1
                beq.s   ymxr_bres               ; a stop
                moveq   #XN_LIST-1,d0
                and.b   FX_XN(a3),d0            ; the entries
                cmp.b   #XN_MOST,d0
                bcc.s   ymxr_bres               ; full
                move.l  d1,-(sp)
                XDAY
                cmp.l   #65535,d1
                bhi.s   .far
                sub.w   FX_XE(a3),d1            ; the frames past the last
                cmp.w   #15,d1                  ; entry
                bhi.s   .far
                add.w   d1,FX_XE(a3)
                moveq   #XN_LIST-1,d0
                and.b   FX_XN(a3),d0
                .if     XC_FAR
                lea     FX_XC(a3),a3            ; a3 at FX_XC
                move.b  #XC_SELECT,0(a3,d0.w)
                XNIB    FX_XC
                lea     -FX_XC(a3),a3
                .else
                move.b  #XC_SELECT,FX_XC(a3,d0.w)
                XNIB    0
                .endif
                addq.b  #1,FX_XN(a3)
                move.l  (sp)+,d1
                rts
.far:           move.l  (sp)+,d1
                                        ; ymxr_bres follows

; The frames past the last entry a resolve steps k across, at most
; (ymxr_bres): past them one division needs fewer cycles.
XD_STEPS        equ     4

; The resolve of the recuts the record a3 lists (#473, decision 18), at a
; read that sets later frames (ymxr_bxsel, ymxr_bxrun; effect.S, sync.S,
; play.S): the cost study's refollow on each entry in turn, from P0 and
; s + 1, s the start's frame, to the select, the running cut and the halt
; as of frame n, the frame being prepared. An entry d frames past s is
; Y = d L - FPH cycles past tick 0, FPH 0 without the deferred start, and
; k, the ticks before its play call, is Y over T rounded up, less 1, or 0
; where Y is 0 or less. The first entry, and an entry more than XD_STEPS
; frames past the last, divides Y by T: kq the quotient, a word, r the
; remainder and f the fraction of Y, r.f in 16.16. Another adds L to Y a
; frame at a time, with L over T divided once a resolve: Lq to kq, Lr.f
; to r.f, and T less and kq 1 more where r reaches T. k is kq, less 1
; where r.f is 0. Where the quotient is past a word, k comes from
; ymxr_mfq, and the next entry divides. The halt comes before an entry's
; play call where J, the ticks from tick 0 to the halt's tick, is k or
; less. Before the first entry J of a following's list is past every k:
; the select in the record answers its first recut on a counting timer
; (ymxr_bfol). J of a start's list is the start's halt, R as ymxr_mone
; reads it: L - F + 1 under the start's cut FX_XR, and under cut 0 the
; source's R, of a counted kind, which ymxr_mrows does not scan (BXROOM);
; a start that halts before the first recut's play call leaves every
; recut out, as the plain frame does on a stopped timer. A recut's writer
; reads the timer at play, so a recut past the halt is left out, and a
; restart past it ends the following: the source runs on, the select as
; the row wrote it. A recut before the halt moves it: the next tick reads
; row p = P + k, and under its cut F' to L' (rows 0 to R - 1 under cut 0)
; J = k + L' - p + 1 where F' <= p <= L', and k + L' - F' + 1 otherwise;
; P is then p - k, p row F' where the cut excludes it. D = J T + FPH is
; the cycles from frame s's play call to the halt's tick, and the halt is
; s + 1 + q, q D over L rounded down, 0 where D is below 0, or $7FFF0000
; frames where D is 2^32 cycles or more, in FX_FHALT, with FX_FSTOP -J
; and FX_MARK 3; a halt in frame n or before it sets the select and
; FX_MARK to 0, and a halt before the next event is the next event.
; FX_CRUN is the cut of the last recut left in, and FX_XR's where FX_XR
; is a cut and every recut is left out. After another source's start
; FX_MARK is 0. Where the record lists the recuts of a start the model
; has not read, XN_LIST plus the entries (ymxr_bxsel), T is computed
; first, for the select and the count as ymxr_mone computes it under
; FX_KEY, and FPH is 0, as ymxr_bfol writes it for the first entry of a
; start's following. Each entry's frame less s goes first into a word on
; the stack: FX_XD plus the nibbles of FX_XDD up to the entry. Every
; register kept.
ymxr_bres:      movem.l d0-d7/a1-a2/a4-a5,-(sp)
                move.l  FX_FIRST(a3),d0
                tst.b   FX_XN(a3)
                bpl.s   .from
                cmp.l   FX_XD(a3),d0            ; a start not read yet: its
                beq.s   .on                     ; first row in FX_XD
                bra.s   .other
.from:          cmp.l   FX_FROM(a3),d0
                beq.s   .on
.other:         clr.b   FX_MARK(a3)             ; another source's start
                bra.w   .out
.on:            move.l  WS_LEFT(a0),d0
                or.l    #$FF000000,d0
                add.l   WS_NEXT(a0),d0
                tst.b   FX_XN(a3)
                bmi.w   .start                  ; a start not read yet
                move.l  d0,-(sp)                ; n
                cmp.b   #XN_LIST,FX_XN(a3)
                bcs.s   .tkey                   ; T known
ymxr_bstl       equ     *
                move.l  (a3),d1                 ; the select and the count
                and.l   #$FFFF00,d1             ; against FX_KEY
                cmp.l   FX_KEY(a3),d1
                beq.s   .tkey0
                move.l  d1,FX_KEY(a3)
                moveq   #-1,d1                  ; none yet
                move.l  d1,FX_RLIM(a3)
                move.l  d1,FX_RQ(a3)
                moveq   #7,d1
                and.b   FX_SELECT(a3),d1
                add.w   d1,d1
                lea     ymxr_mpre-2(pc),a1
                move.w  (a1,d1.w),d1            ; the prescaler
                moveq   #0,d2
                move.b  FX_COUNT(a3),d2         ; the count, 0 for 256
                bne.s   .tcount
                move.w  #256,d2
.tcount:        mulu    d2,d1
                move.w  d1,FX_T(a3)
.tkey0:         clr.l   FX_FPH(a3)              ; tick 0 at its play call
                clr.w   FX_FPHF(a3)
.tkey:          lea     -2*XN_MOST(sp),sp       ; each entry's frame
                movea.l sp,a4                   ; less s, a word, out of
                moveq   #XN_LIST-1,d6           ; FX_XD and the nibbles
                and.b   FX_XN(a3),d6
                subq.w  #1,d6                   ; the entries less 1
                move.w  FX_XD(a3),d0
                move.w  d0,(a4)+
                move.w  d6,d1
                beq.s   .unp
                lea     FX_XDD(a3),a5
                moveq   #0,d2
.un:            move.b  (a5),d2
                lsr.b   #4,d2                   ; the high nibble
                add.w   d2,d0
                move.w  d0,(a4)+
                subq.w  #1,d1
                beq.s   .unp
                moveq   #15,d2
                and.b   (a5)+,d2                ; the low nibble
                add.w   d2,d0
                move.w  d0,(a4)+
                subq.w  #1,d1
                bne.s   .un
.unp:           movea.l sp,a4
                moveq   #-1,d4                  ; L over T: Lq at 4(sp), -1
                move.l  d4,-(sp)                ; before its division, and
                move.l  d4,-(sp)                ; Lr.f at (sp)
                movea.l d4,a2                   ; kq, -1 before a division
                lea     FX_XC(a3),a5
                move.l  FX_FSTOP(a3),d5         ; P, P0 at first: in
                not.l   d5                      ; FX_FSTOP complemented, or
                moveq   #0,d0                   ; row F of cut FX_XR, row 0
                move.b  FX_XR(a3),d0            ; under cut 0 (ymxr_bfol)
                bmi.s   .p0                     ; J d4 past the first entry
                move.b  d0,FX_CRUN(a3)          ; the cut, every recut out
                moveq   #0,d5
                cmp.b   #XN_LIST,FX_XN(a3)
                bcs.s   .ffol                   ; a following's
                tst.b   d0                      ; a start's: J the start's
                bne.s   .scut                   ; halt
                move.l  FX_ROWS(a3),d4          ; R under cut 0
                tst.b   FX_SHAPE(a3)
                bne.s   .p0
                movea.l FX_FIRST(a3),a1
                move.l  DT_ROWS-DT_PAYLOAD(a1),d4
                bra.s   .p0
.scut:          bsr.w   ymxr_xrows              ; F and L (cut.S)
                move.l  d0,d5
                move.l  d1,d4
                sub.l   d0,d4
                addq.l  #1,d4                   ; L - F + 1
                bra.s   .p0
.ffol:          tst.b   d0
                beq.s   .p0
                bsr.w   ymxr_xrows              ; F (cut.S)
                move.l  d0,d5
.p0:            movea.l WS_TUNE(a0),a1          ; the cut index
                adda.l  TF_CUTS(a1),a1
.entry:         moveq   #0,d0
                move.w  (a4)+,d0                ; d, the frames less s
                move.l  a2,d1
                bmi.s   .div                    ; kq and r.f unknown
                sub.w   -4(a4),d0               ; the frames past the last
                beq.w   .kr                     ; entry
                cmp.w   #XD_STEPS,d0
                bhi.s   .redo
                move.l  4(sp),d2                ; Lq
                bpl.s   .lt
                addq.l  #1,d2
                bne.s   .redo                   ; Lq past a word
                moveq   #0,d3
                move.w  FX_T(a3),d3
                move.l  WS_L(a0),d1
                swap    d1
                cmp.w   d3,d1
                bcc.s   .none
                swap    d1
                divu    d3,d1                   ; Lr and Lq
                move.w  d1,d2
                move.w  WS_LF(a0),d1            ; Lr.f
                move.l  d1,(sp)
                move.l  d2,4(sp)
                bra.s   .t
.none:          moveq   #-2,d1
                move.l  d1,4(sp)
                bra.s   .redo
.lt:            move.l  (sp),d1                 ; Lr.f
.t:             move.w  FX_T(a3),d3
                swap    d3
                clr.w   d3                      ; T.0
                subq.w  #1,d0
.step:          add.l   d1,d7                   ; a frame on: r.f + Lr.f,
                bcs.s   .over                   ; less T where it reaches T,
                cmp.l   d3,d7                   ; and kq + Lq
                bcs.s   .kq
.over:          sub.l   d3,d7
                addq.l  #1,a2
.kq:            adda.l  d2,a2
                dbra    d0,.step
                bra.s   .kr
.redo:          move.w  -2(a4),d0               ; d
.div:           move.w  WS_LW(a0),d1
                beq.s   .frac
                mulu    d0,d1                   ; d L, L a whole word
                moveq   #0,d2                   ; f
                bra.s   .y
.frac:          bsr.w   ymxr_mtimes             ; d L and f
.y:             move.l  FX_FPH(a3),d3           ; Y, d L - FPH
                beq.s   .yt
                bmi.s   .early
                sub.l   d3,d1
                bcc.s   .yt
                moveq   #0,d3                   ; Y below 0: k 0
                bra.w   .lost
.early:         sub.l   d3,d1
                bcs.s   .yf
                moveq   #-1,d1                  ; Y 2^32 or more
                bra.w   .wide
.yf:            sub.w   FX_FPHF(a3),d2          ; and FPH's fraction after
                bcc.s   .yt                     ; a row of pass 3b
                subq.l  #1,d1
.yt:            moveq   #0,d3
                move.w  FX_T(a3),d3
                swap    d1
                cmp.w   d3,d1
                bcc.w   .qw                     ; kq past a word
                swap    d1
                divu    d3,d1                   ; r and kq
                moveq   #0,d3
                move.w  d1,d3
                movea.l d3,a2                   ; kq
                move.w  d2,d1
                move.l  d1,d7                   ; r.f
.kr:            move.l  a2,d3                   ; k: kq, less 1 where r.f
                tst.l   d7                      ; is 0
                bne.s   .k
                subq.l  #1,d3
                bcc.s   .k
                moveq   #0,d3
.k:             moveq   #0,d0
                move.b  (a5)+,d0                ; the cut, or XC_SELECT
                cmp.l   d3,d4
                bhi.s   .live                   ; the halt past the entry
.past:          cmp.b   #XC_SELECT,d0           ; past the halt: a recut is
                beq.s   .ends                   ; left out, and a restart
                dbra    d6,.pget                ; ends the following
                bra.s   .done
.pget:          move.b  (a5)+,d0
                bra.s   .past
.ends:          moveq   #0,d4
                bra.s   .lnext
.loose:         cmp.b   #XC_SELECT,d0
                beq.s   .lnext
                move.b  d0,FX_CRUN(a3)          ; a recut of the source that
.lnext:         dbra    d6,.lget                ; runs on
                bra.s   .done
.lget:          move.b  (a5)+,d0
                bra.s   .loose
.live:          cmp.b   #XC_SELECT,d0
                beq.s   .next                   ; a select on a counting timer
                move.b  d0,FX_CRUN(a3)          ; the recut, left in
                beq.s   .whole
                lsl.w   #3,d0                   ; F' and L' out of the cut
                move.l  -2(a1,d0.w),d1          ; index at a1, as
                move.l  -6(a1,d0.w),d0          ; ymxr_xrows reads them
                bra.s   .rows
.whole:         move.l  FX_ROWS(a3),d1
                subq.l  #1,d1                   ; L', R - 1 under cut 0, and
.rows:          move.l  d5,d2
                add.l   d3,d2                   ; p
                cmp.l   d0,d2
                blt.s   .first
                cmp.l   d1,d2
                ble.s   .inside
.first:         move.l  d0,d2                   ; p outside the cut: row F'
.inside:        sub.l   d2,d1
                add.l   d3,d1
                addq.l  #1,d1
                move.l  d1,d4                   ; J
                move.l  d2,d5
                sub.l   d3,d5                   ; P
.next:          dbra    d6,.entry
                bra.s   .done
.qw:            swap    d1
                tst.w   d2
                bne.s   .wide
                subq.l  #1,d1                   ; a tick at the play call
.wide:          move.l  d1,d3                   ; comes after it
                moveq   #0,d0
                move.w  FX_T(a3),d0
                bsr.w   ymxr_mfq                ; k
                movea.l WS_TUNE(a0),a1          ; the cut index again
                adda.l  TF_CUTS(a1),a1          ; (ymxr_mfq)
.lost:          movea.w #-1,a2                  ; kq and r.f unknown
                bra.w   .k
.done:          lea     8+(2*XN_MOST)(sp),sp    ; L over T, the frames
                move.l  (sp)+,d2                ; n
                tst.l   d4
                bne.s   .follow
                clr.b   FX_MARK(a3)             ; restarted: the source runs
                st      FX_FSTOP(a3)            ; on, its select the row's
                bra.w   .out
.follow:        move.l  d4,d0
                neg.l   d0
                move.l  d0,FX_FSTOP(a3)         ; -J
                moveq   #0,d0                   ; D = J T
                move.w  FX_T(a3),d0
                move.l  d4,d1
                swap    d1
                tst.w   d1
                beq.s   .low
                mulu    d0,d1                   ; J's high word times T
                swap    d1
                tst.w   d1
                bne.s   .far                    ; 2^32 cycles or more
                move.l  d4,d3
                mulu    d0,d3
                add.l   d1,d3
                bcs.s   .far
                bra.s   .ph
.low:           move.l  d4,d3
                mulu    d0,d3
.ph:            move.l  FX_FPH(a3),d0           ; + FPH
                beq.s   .dl
                bmi.s   .before
                add.l   d0,d3
                bcs.s   .far
                bra.s   .dl
.before:        add.l   d0,d3
                bcc.s   .zero                   ; D below 0
.dl:            move.l  d3,d5                   ; D and its fraction
                move.w  FX_FPHF(a3),d6          ; (ymxr_mqf)
                tst.w   WS_G(a0)
                bne.w   .near
                moveq   #0,d0                   ; q, D over L rounded down,
                move.w  WS_LW(a0),d0            ; in one division where L is
                beq.s   .slow                   ; a whole word and q a word
                cmp.l   d0,d3
                bcs.s   .zero                   ; D below L
                move.l  d3,d1
                divu    d0,d1
                bvs.s   .mfq
                moveq   #0,d3
                move.w  d1,d3
                bra.s   .got
.slow:          cmp.l   WS_L(a0),d3
                bcs.s   .zero
.mfq:           bsr.w   ymxr_mfq
                bsr.w   ymxr_mqf
                bra.s   .got
.far:           move.l  #$7FFF0000,d3
                bra.s   .got
.zero:          moveq   #0,d3
.got:           tst.w   WS_G(a0)
                beq.s   .gh
                moveq   #0,d0                   ; not near
.gn:            move.l  a3,d1
                bsr.w   ymxr_mhset
.gh:            add.l   FX_FSTART(a3),d3        ; the halt
                move.l  d3,FX_FHALT(a3)
                move.b  #3,FX_MARK(a3)
                cmp.l   d2,d3
                bgt.s   .event
.hnow:          move.l  d3,d0                   ; its test where it is near
                sub.l   d2,d0                   ; frame n (#473, decision 1)
                move.l  a3,d1
                bsr.w   ymxr_mhnow
                clr.b   FX_SELECT(a3)           ; the halt in frame n or
                bset    #4,FX_MARK(a3)          ; before it, MARK_DONE
                bra.s   .out
.near:          move.l  a1,-(sp)                ; q by the near rule
                bsr.w   ymxr_mqn
                movea.l (sp)+,a1
                bra.s   .gn
; A start the model has not read (FX_XN XN_START; emits.S, EHEAD), d0
; n: followed from frame s + 1 (ymxr_mone), s + 1 into FX_FSTART, with
; the halt in FX_FHALT and FX_MARK 1 (ymxr_bstq), or FX_MARK 0 where the
; start ends the following (ymxr_bste). A read in frame s leaves it to a
; later read.
.start:
ymxr_bsts       equ     *
                move.l  d0,d2                   ; n
                move.l  FX_FHALT(a3),d0         ; s: WS_LEFT and WS_NEXT at
                or.l    #$FF000000,d0           ; the start
                add.l   FX_FSTART(a3),d0
                addq.l  #1,d0                   ; s + 1
                cmp.l   d2,d0
                bgt.s   .out                    ; frame s
                move.l  d0,FX_FSTART(a3)
                move.l  d2,-(sp)
                movea.l a3,a2
                lea     .ended(pc),a4
                lea     .fol(pc),a5
                bra.w   ymxr_mone
.fol:           add.l   FX_FSTART(a3),d3        ; the halt, s + 1 + q
                move.l  d3,FX_FHALT(a3)
                move.b  #1,FX_MARK(a3)
ymxr_bstq       equ     *
                move.l  (sp)+,d2                ; n
                cmp.l   d2,d3
                bgt.s   .event
                bra.s   .hnow
.ended:         move.l  FX_FSTART(a3),d0        ; the halt in frame s + 1, or
                sub.l   (sp)+,d0                ; the following ended
                move.l  a3,d1
                bsr.w   ymxr_mhnow
ymxr_bste       equ     *
                bra.s   .out
.event:         cmp.l   WS_NEXT(a0),d3
                bge.s   .out
                move.l  d3,WS_NEXT(a0)          ; before the next event
                sub.l   d3,d2                   ; minus the frames to it,
                move.b  WS_LEFT(a0),d0          ; under the high byte
                move.l  d2,WS_LEFT(a0)
                move.b  d0,WS_LEFT(a0)
.out:
ymxr_bresd:     movem.l (sp)+,d0-d7/a1-a2/a4-a5
                rts

; A stop of the record a3 where it lists recuts (effect.S, _stop): a start
; the model has not read, FX_XN XN_START, ends unread, and otherwise the
; list resolves for the running cut (ymxr_bres).
ymxr_bstop:     tst.b   FX_XN(a3)
                bpl.w   ymxr_bres
                clr.b   FX_MARK(a3)
                rts

; The resolve at a remap (effect.S, _remap), and where the row resets the
; timer, the select before the reset in d3 (_rmk).
ymxr_brest:     bsr.w   ymxr_bres
                tst.b   d2
                bpl.s   .out
                btst    #6,d2
                beq.s   .out
                move.b  FX_SELECT(a3),d3
.out:           rts
                .endif

; The advance's routines that append a start's writes to the frame's code
; at a6 (emits.S).
;
; The values ymxr_prow reads after a writer's entry that reads the row
; at play, appended at a6: the running handler of effect d5, out of the
; shape d3 the last start left, and with the lookup out of the model
; (ymxr_brun); R in d1, negated where the running handler is a square;
; and the place at row 0 out of the effect's record a3. d3 and d5
; clobbered.
ymxr_erow:
                .if     YMXR_MAP
                move.l  a5,-(sp)
                bsr.w   ymxr_brun
                move.l  a5,(a6)+                ; the running handler
                movea.l (sp)+,a5
                tst.b   FX_SHAPE(a3)
                .else
                move.l  a3,-(sp)
                ext.w   d3                      ; -1 a square, 0 the general
                add.w   d3,d3                   ; handler, 2 to 6 several
                lea     ymxr_bshapes(pc),a3     ; columns
                adda.w  2(a3,d3.w),a3
                add.w   d5,d5
                adda.w  (a3,d5.w),a3            ; the running handler
                .if     YMXR_DEFER
                move.l  (sp),d5                 ; in the bank of the model,
                exg     d5,a3                   ; out of the record
                move.w  FX_BBANK(a3),-(sp)
                exg     d5,a3
                adda.w  (sp)+,a3
                .endif
                move.l  a3,(a6)+
                movea.l (sp)+,a3
                tst.w   d3
                .endif
                bmi.s   .half
                move.l  d1,(a6)+                ; R
                move.l  FX_FIRST(a3),(a6)+      ; the place at row 0
                rts
.half:          move.l  d1,d5
                neg.l   d5
                move.l  d5,(a6)+
                rts

; The call of the several columns' writer (start.S), appended at a6: the
; entry at row 0 where the row resets the place (bit 5 of d2) or the
; running source is one row; otherwise the entry that reads the row at
; play and ymxr_erow's values, d6 the effect and R at FX_ROWS of the
; record a3. d3 and d5 clobbered.
ymxr_eat:
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)           ; an arming, a3 the mirror:
                bne.s   .arm                    ; at the place FX_APLACE
                .endif
                btst    #5,d2
                bne.s   .zero
                move.b  FX_SHAPE(a3),d3
                cmp.b   #1,d3
                beq.s   .zero
                ECALL   ymxr_pw
                move.w  d6,d5
                move.l  d1,-(sp)
                move.l  FX_ROWS(a3),d1
                bsr.s   ymxr_erow
                move.l  (sp)+,d1
                rts
.zero:          ECALL   ymxr_pw0
                rts
                .if     YMXR_DEFER
.arm:           ECALL   ymxr_pwa
                move.l  FX_APLACE-ARMOFF(a3),(a6)+
                rts
                .endif

; The handler of each shape of the running source, a table of the
; effects' handlers a shape from -1, the shape the last start left: the
; vector of the effect aims at it from that start's frame on. Shapes 7 to
; 9 are the counted ones with a marked source under a cut, as the
; identity runs them. Shape 10 is the buffered player's alone: the
; handler of a target of a sync, which the player without the ring runs
; at shape 5 (sync.S, ymxr_syncenv).
ymxr_bshapes:   dc.w    ymxr_at_square-ymxr_bshapes     ; -1
                dc.w    ymxr_at_tick-ymxr_bshapes       ; 0
                dc.w    ymxr_at_one-ymxr_bshapes        ; 1, one row
                dc.w    ymxr_at_two-ymxr_bshapes        ; 2
                dc.w    ymxr_at_three-ymxr_bshapes      ; 3
                dc.w    ymxr_at_counted-ymxr_bshapes    ; 4
                dc.w    ymxr_at_envelope-ymxr_bshapes   ; 5
                dc.w    ymxr_at_countedthree-ymxr_bshapes   ; 6
                dc.w    ymxr_at_counted-ymxr_bshapes    ; 7
                dc.w    ymxr_at_envelope-ymxr_bshapes   ; 8
                dc.w    ymxr_at_countedthree-ymxr_bshapes   ; 9
                dc.w    ymxr_at_synced-ymxr_bshapes     ; 10
SHAPE_SYNCED    equ     10

; A start of the general handler a5 at the source a4 (effect.S), the
; call of the effect's writer and the values after it, appended at a6:
; the entry that reads the row at play and ymxr_erow's values where bit
; 5 of d2, the place's reset, is 0 after a source of several rows, and
; the entry at row 0 otherwise, whose offset from ymxr_bbase is d4's
; low word, the effect in its high word; then the register
; out of the effect's record a3, the place at row 0, the loop word and
; the loop cell d0. A place and a cell of a core reading a row through
; the program counter are their displacements from the place's operand.
; d1, d3 and d5 clobbered.
ymxr_etick:     move.w  #$4EAC,(a6)+            ; jsr d16(a4)
                btst    #5,d2
                bne.s   .zero
                move.b  FX_SHAPE(a3),d3
                cmp.b   #1,d3
                beq.s   .zero
                move.w  d4,d1
                sub.w   #PT_ZERO,d1
                move.w  d1,(a6)+                ; the entry that reads the row
                move.l  DT_ROWS-DT_PAYLOAD(a4),d1
                move.l  d4,d5
                swap    d5
                bsr.w   ymxr_erow
                bra.s   .values
.zero:          move.w  d4,(a6)+
.values:
                .if     YMXR_MAP
                moveq   #0,d1
                move.b  FX_TARGET(a3),d1
                move.w  d1,FX_BLOOK(a3)         ; the model: the identity's
                .else                           ; handler and its register
                move.b  FX_TARGET(a3),d1
                .endif
                move.w  d1,(a6)+
                .if     YMXR_PCREL
                move.l  a4,d1
                sub.w   a5,d1
                sub.w   #TICK_PTR,d1
                move.w  d1,(a6)+
                .else
                move.l  a4,(a6)+
                .endif
                tst.l   d0
                bne.s   .loop
; A source that plays once: its start for the model (EMARK).
                EMARK   a4
                move.w  #TICK_ONCEW,(a6)+
                .if     YMXR_PCREL
                move.w  d0,(a6)+
                .else
                move.l  d0,(a6)+
                .endif
                rts
.loop:          move.w  #LOOPW,(a6)+
                .if     YMXR_PCREL
                move.l  d0,d1
                sub.w   a5,d1
                sub.w   #TICK_PTR,d1
                move.w  d1,(a6)+
                .else
                move.l  d0,(a6)+
                .endif
                rts

; A start of a square a5 at the source a4, the call of its writer and
; the values after it, as ymxr_etick's, with R 2, the row's parity: the
; handler, its register, the two rows' difference, the marker and the
; first row, and the vector in d4's low word. After a square of the
; effect the running handler is a5, which ymxr_psh reads at play without
; ymxr_erow's values. d0, d1, d3 and d5 clobbered.
ymxr_esquare:   btst    #5,d2
                bne.s   .zero
                move.b  FX_SHAPE(a3),d3
                .if     YMXR_DEFER
                bpl.s   .run                    ; a running square in bank 1:
                tst.w   FX_BBANK(a3)            ; ymxr_prow reads its row
                beq.s   .half
.run:
                .else
                bmi.s   .half
                .endif
                cmp.b   #1,d3
                beq.s   .zero
                ECALL   ymxr_ps
                moveq   #2,d1
                move.l  d4,d5
                swap    d5
                bsr.w   ymxr_erow
                bra.s   .values
.half:          ECALL   ymxr_psh
                bra.s   .values
.zero:          ECALL   ymxr_ps0
.values:        move.l  a5,(a6)+
                move.b  FX_TARGET(a3),(a6)+
                move.b  (a4),d0                 ; the first row
                move.b  1(a4),d1                ; the marker
                eor.b   d0,d1
                move.b  d1,(a6)+
                move.b  1(a4),(a6)+
                move.b  d0,(a6)+
                move.w  d4,(a6)+
                rts

                .if     YMXR_MAP
; The running handler of effect d5 out of the model in its record a3,
; into a5, which the advance reads in place of the vector: where
; FX_BLOOK is set and the shape steps a place, the lookup instance of the
; kind ymxr_kindof reads out of the shape and FX_BSEL; otherwise the
; effect's handler of the shape (ymxr_bshapes). With the deferred start
; the handler is in the bank FX_BBANK. d3 and d5 clobbered.
ymxr_brun:      add.w   d5,d5                   ; two bytes an effect
                move.b  FX_SHAPE(a3),d3
                bmi.s   .shape                  ; a square
                tst.b   FX_BLOOK(a3)
                bne.s   .look
.shape:         ext.w   d3
                add.w   d3,d3
                lea     ymxr_bshapes(pc),a5
                adda.w  2(a5,d3.w),a5
                adda.w  (a5,d5.w),a5
                .if     YMXR_DEFER
                adda.w  FX_BBANK(a3),a5
                .endif
                rts
.look:          movem.l d0-d1,-(sp)
                bsr.w   ymxr_kindof             ; d0 the lookup kind
                mulu    #KD_SIZE,d0
                add.w   d5,d0                   ; in its descriptor, the
                lea     ymxr_kinds(pc),a5       ; effect's instance
                move.w  KD_AT(a5,d0.w),d3
                lea     ymxr_tick0-ymxr_kinds(a5),a5    ; past the reach
                adda.w  d3,a5                           ; of pc
                .if     YMXR_DEFER
                adda.w  FX_BBANK(a3),a5
                .endif
                movem.l (sp)+,d0-d1
                rts
                .endif

                .if     YMXR_MAP
; ---------------------------------------------------------------- cut
; A start, a recut and a place's reset under a cut 1 to 127 (cut.S), as
; the player without the ring makes them: the call of a writer of the
; play call's and its values appended to the frame's code at a6, and the
; record, with the model of the running handler (ymxr_brun), as cut.S
; writes it. The counted kind of the identity runs through ymxr_pn or
; ymxr_pn0 for one column and ymxr_pwk or ymxr_pw0 for several, a
; counted lookup kind through ymxr_plk or ymxr_pl0; a recut of cnt where
; it runs through ymxr_pnc, and of another counted kind that runs through
; ymxr_pxk. Each place is written at row F, and a writer that reads the
; row at play adds the rows past F (ymxr_pcut), or leaves the place as it
; is where F to L includes the running row (ymxr_pnc, ymxr_pxk).

; A start under a cut 1 to 127 at the frame (effect.S, _xcut), ymxr_kone
; of the buffered player: through the identity the counted kind of the
; source's columns, cnt, env or cwide, its instance of the effect in bank
; 0; through a mapping ymxr_bkstart. The place is row F where the row
; resets it (bit 5 of d2) or the running source is one row, and otherwise
; the running row modulo R of this source, row F where that row is
; outside the cut. A source that plays once is marked for the model, as
; ymxr_etick marks it. a3 the record, d1 the source, d2 the control byte,
; d4 the effect and a5 its cnt (effect.S, CNTOF). d0, d1, d3 to d5, a4 and
; a5 clobbered.
ymxr_bkone:     tst.b   FX_RUN(a3)
                bne.w   ymxr_bkstart
                lsl.w   #3,d1
                movea.l WS_SOURCES-8(a0,d1.w),a4    ; its first row
                move.l  WS_SOURCES-4(a0,d1.w),d0    ; its cell, or its tag
                moveq   #7,d5                   ; marked, of one column
                cmp.l   #-2,d0
                bge.w   ymxr_bkcnt
                moveq   #4,d5                   ; counted, of one column
                cmp.l   #-5,d0
                beq.w   ymxr_bkcnt
                bra.s   ymxr_bkwide             ; two or three columns

; The record of a start through a mapping (ymxr_bkstart), d5 the shape
; and d3 the loop row, and the registers ymxr_bkstart saved back.
ymxr_bkmodel:   move.b  d5,FX_SHAPE(a3)
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                tst.l   d3
                bpl.s   .done
                EMARK   FX_FIRST(a3)            ; a source that plays once
.done:          movem.l (sp)+,d6-d7/a1-a2
                rts

; ymxr_bkone on a source of two or three columns, d0 its tag, -3, -4, -6
; or -7 (ymxr_bksrc), d1 the source times 8 and a4 its first row: env or
; cwide in bank 0 through ymxr_pwk or ymxr_pw0, with ymxr_ekput's values
; out of the target's row of the map, a column in one pass, and the
; record as ymxr_bkregs and ymxr_bkmodel write it.
ymxr_bkwide:    movem.l d2/d6-d7/a1-a2,-(sp)
                lea     WS_WIDE-4(a0),a1
                moveq   #0,d6
                move.w  (a1,d1.w),d6            ; the stride of its columns
                neg.w   d0
                moveq   #5,d5                   ; marked, 3 or 4: 8 or 9
                cmp.w   #5,d0
                bcs.s   .marked
                subq.w  #3,d0                   ; counted, 6 or 7: 5 or 6
                moveq   #2,d5
.marked:        add.w   d0,d5
                move.w  d5,-(sp)                ; the shape
                move.w  d0,d7
                subq.w  #2,d7                   ; the columns less 1
                lea     ymxr_kinds(pc),a5
                lea     14<<KD_SHIFT(a5),a2     ; env
                cmp.w   #3,d0
                beq.s   .kind
                lea     KD_SIZE(a2),a2          ; cwide
.kind:          move.w  d4,d5
                add.w   d5,d5
                move.w  KD_AT(a2,d5.w),d5
                lea     ymxr_tick0-ymxr_kinds(a5),a5    ; past the reach
                adda.w  d5,a5                   ; of pc: the instance of
                                                ; effect d4
                moveq   #0,d0
                move.b  FX_CRUN(a3),d0
                movea.l WS_TUNE(a0),a1
                adda.l  TF_CUTS(a1),a1
                lsl.w   #3,d0
                move.l  -2(a1,d0.w),d1          ; L
                move.l  -6(a1,d0.w),d0          ; F
                bsr.w   ymxr_bloop
                btst    #5,d2
                bne.s   .zero
                cmp.b   #1,FX_SHAPE(a3)
                beq.s   .zero
                ECALL   ymxr_pwk
                bsr.w   ymxr_bfl
                bra.s   .values
.zero:          ECALL   ymxr_pw0
.values:        move.l  a5,(a6)+                ; the handler
                move.w  KD_CELLS(a2),(a6)+
                move.w  #-(2*BW_BLOCK),(a6)+
                cmp.w   #1,d7
                beq.s   .two
                subi.w  #BW_BLOCK,-2(a6)        ; three columns
.two:           move.w  d4,d5
                lsl.w   #3,d5                   ; eight bytes a timer
                lea     ymxr_timers(pc),a1
                move.w  (a1,d5.w),-(sp)         ; the vector
                moveq   #0,d5
                move.b  FX_TARGET(a3),d5
                lsl.w   #3,d5
                lea     ymxr_wide-(14*8)(pc),a1
                adda.w  d5,a1                   ; the target's row of the map
                move.b  (a1),FX_BSEL(a3)        ; the first register
.col:           move.w  d7,d5
                add.w   d5,d5                   ; two bytes a column at a1
                clr.b   (a6)+
                move.b  (a1,d5.w),(a6)+         ; the register
                move.l  a4,d4
                move.b  1(a1,d5.w),d2           ; the column, 0 to 2
                beq.s   .row0
                add.l   d6,d4
                subq.b  #1,d2
                beq.s   .row0
                add.l   d6,d4
.row0:          add.w   d5,d5                   ; four in the record and the
                move.l  d4,FX_FIRST(a3,d5.w)    ; descriptor: the column's row 0
                .if     YMXR_PCREL
                sub.l   a5,d4
                sub.w   KD_PTR(a2,d5.w),d4
                .endif
                move.l  d4,d2
                add.l   d0,d2                   ; the place
                .if     YMXR_PCREL
                move.w  d2,(a6)+
                .else
                move.l  d2,(a6)+
                .endif
                moveq   #0,d2                   ; the loop cell, 0 where the
                tst.l   d3                      ; source plays once
                bmi.s   .cell
                move.l  d4,d2
                add.l   d3,d2
.cell:
                .if     YMXR_PCREL
                move.w  d2,(a6)+
                .else
                move.l  d2,(a6)+
                .endif
                dbra    d7,.col
                bsr.w   ymxr_bloopw
                move.w  KD_LASTP(a2),(a6)+
                add.w   d1,d4
                move.w  d4,(a6)+                ; the last row's place
                move.w  (sp)+,(a6)+             ; the vector
                sf      FX_LOK(a3)
                sf      FX_BLOOK(a3)            ; the identity's handler
                move.w  (sp)+,d5
                move.b  d5,FX_SHAPE(a3)
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                movem.l (sp)+,d2/d6-d7/a1-a2
                tst.l   d3
                bpl.s   .done
                EMARK   FX_FIRST(a3)            ; a source that plays once
.done:          rts

; ymxr_bkone on a source of one column, d5 its shape, 4 or 7, and a4 its
; first row: cnt, the instance a5 (effect.S, CNTOF), through ymxr_pn or
; ymxr_pn0 and their values, out of F and L, then the record as the
; path of several columns writes it.
ymxr_bkcnt:     move.w  d5,-(sp)                ; the shape
                move.l  a4,d3
                moveq   #0,d0
                move.b  FX_CRUN(a3),d0
                beq.w   .whole
                movea.l WS_TUNE(a0),a4
                adda.l  TF_CUTS(a4),a4
                lsl.w   #3,d0
                move.l  -2(a4,d0.w),d1          ; L
                move.l  -6(a4,d0.w),d0          ; F
                movea.l d3,a4
.rows:          btst    #5,d2
                bne.s   .zero
                cmp.b   #1,FX_SHAPE(a3)
                beq.s   .zero
                ECALL   ymxr_pn
                movem.l d0-d1,-(sp)
                move.l  DT_ROWS-DT_PAYLOAD(a4),d1   ; R
                move.w  d4,d5
                bsr.w   ymxr_erow
                movem.l (sp)+,d0-d1
                move.l  d0,(a6)+                ; F
                move.l  d1,(a6)+                ; L
                bra.s   .values
.zero:          ECALL   ymxr_pn0
.values:        move.l  a5,(a6)+                ; the handler
                clr.b   (a6)+
                move.b  FX_TARGET(a3),(a6)+     ; its register
                move.l  a4,d3
                .if     YMXR_PCREL
                sub.l   a5,d3
                sub.w   #TICKC_PTR,d3
                .endif
                move.l  d3,d5                   ; the place at row 0
                add.l   d0,d5                   ; and at row F
                .if     YMXR_PCREL
                move.w  d5,(a6)+
                .else
                move.l  d5,(a6)+
                .endif
                bsr.s   ymxr_bkloop
                add.w   d1,d3
                move.w  d3,(a6)+                ; the last row's place
                lea     ymxr_timers(pc),a5
                lsl.w   #3,d4
                move.w  (a5,d4.w),(a6)+         ; the vector
                move.l  a4,FX_FIRST(a3)
                move.b  FX_TARGET(a3),FX_BSEL(a3)
                sf      FX_LOK(a3)
                sf      FX_BLOOK(a3)            ; the identity's handler
                move.w  (sp)+,d0
                move.b  d0,FX_SHAPE(a3)
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                tst.l   d5
                bpl.s   .done
                EMARK   a4                      ; a source that plays once
.done:          rts
.whole:         move.l  DT_ROWS-DT_PAYLOAD(a4),d1
                subq.l  #1,d1                   ; L, R - 1, and F 0 under
                bra.w   .rows                   ; cut 0 (effect.S, _xnow)

; The loop word and the loop cell of cnt, appended at a6, under the cut
; F to L, d0 and d1, of the source a4, d3 the place at row 0: LOOPW and
; the place at the loop row (ymxr_bloop), or TICKC_ONCEW and 0 where the
; source plays once, and d5 -1 then. d5 clobbered.
ymxr_bkloop:    move.l  DT_REPEAT-DT_PAYLOAD(a4),d5     ; RR
                cmp.l   DT_ROWS-DT_PAYLOAD(a4),d5
                beq.s   .once                   ; RR at R: it plays once
                cmp.l   d0,d5
                bcs.s   .first
                cmp.l   d1,d5
                bls.s   .row                    ; F to L includes RR
.first:         move.l  d0,d5                   ; and excludes it: row F
.row:           add.l   d3,d5                   ; the place at the loop row
                move.w  #LOOPW,(a6)+
                .if     YMXR_PCREL
                move.w  d5,(a6)+
                .else
                move.l  d5,(a6)+
                .endif
                moveq   #0,d5
                rts
.once:          move.w  #TICKC_ONCEW,(a6)+
                .if     YMXR_PCREL
                clr.w   (a6)+
                .else
                clr.l   (a6)+
                .endif
                moveq   #-1,d5
                rts

; The call of a recut's writer, appended at a6, of the record a3 and the
; effect d4: where the record lists a recut before this one (FX_XN 2 or
; more, ymxr_bfol) or the recuts of a start the model has not read
; (XN_LIST, ymxr_bxsel), and where the model does not follow a source
; that plays once (FX_MARK 0), whose halt it then does not know, the
; call of its testing entry and the test's values (ymxr_btest). With a
; length the values are of that length; without one the address of the
; length's byte, or 0, goes on the stack for BTLEN. d5 clobbered.
                .macro  BTEST   writer,testing,length
                cmp.b   #MARK_RECUTS,FX_MARK(a3)
                beq.s   .ls\~
                tst.b   FX_MARK(a3)
                bne.s   .pw\~                   ; followed
                move.l  a1,-(sp)
                bsr.w   ymxr_mhead
                move.l  DT_REPEAT-DT_PAYLOAD(a1),d5
                cmp.l   DT_ROWS-DT_PAYLOAD(a1),d5
                movea.l (sp)+,a1
                beq.s   .tt\~                   ; RR at R: it plays once
                bra.s   .pw\~
.ls\~:          cmp.b   #2,FX_XN(a3)
                bcs.s   .pw\~
.tt\~:          move.l  #$4EAC0000+((\testing-ymxr_bbase)&$FFFF),(a6)+
                bsr.w   ymxr_btest
                .if     \?length
                move.b  #\length,-2(a6)
                .else
                move.l  d5,-(sp)                ; the length's byte
                .endif
                bra.s   .tw\~
.pw\~:
                .if     \?length=0
                clr.l   -(sp)                   ; no length's byte
                .endif
                move.l  #$4EAC0000+((\writer-ymxr_bbase)&$FFFF),(a6)+
.tw\~:
                .endm

; The length of the values of BTEST's testing entry, from the stack, once
; the values are appended. d5 clobbered.
                .macro  BTLEN
                move.l  (sp)+,d5
                beq.s   .nl\~
                bsr.w   ymxr_btlen
.nl\~:
                .endm

; ymxr_brecut where cnt runs, shape 4 or 7 through the identity, the
; instance a5: the call of ymxr_pnc, or of its testing entry (BTEST), and
; its values out of the running cut F to L of the running source, and
; FX_ROWS. The values are the handler, the place at row F, L - F, the
; loop word, the loop cell and the last row's place (ymxr_pnc1).
                .if     YMXR_PCREL
PNC_VALUES      equ     4+2+2+2+2+2
                .else
PNC_VALUES      equ     4+4+4+2+4+2
                .endif
ymxr_bkc:       move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs
                BTEST   ymxr_pnc,ymxr_pnct,PNC_VALUES
ymxr_bkc1:      moveq   #0,d0
                move.b  FX_CRUN(a3),d0
                movea.l WS_TUNE(a0),a4
                adda.l  TF_CUTS(a4),a4
                lsl.w   #3,d0
                move.l  -2(a4,d0.w),d1          ; L
                move.l  -6(a4,d0.w),d0          ; F
                move.l  a5,(a6)+                ; the handler
                movea.l FX_FIRST(a3),a4         ; row 0
                move.l  d3,-(sp)
                move.l  a4,d3
                .if     YMXR_PCREL
                sub.l   a5,d3
                sub.w   #TICKC_PTR,d3
                .endif
                move.l  d3,d5                   ; the place at row 0
                add.l   d0,d5                   ; and at row F
                sub.l   d0,d1                   ; L - F
                .if     YMXR_PCREL
                move.w  d5,(a6)+
                move.w  d1,(a6)+
                .else
                move.l  d5,(a6)+
                move.l  d1,(a6)+
                .endif
                add.l   d0,d1                   ; L
                bsr.w   ymxr_bkloop
                add.w   d1,d3
                move.w  d3,(a6)+                ; the last row's place
                move.l  (sp)+,d3
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                sf      FX_LOK(a3)
                rts

; ymxr_kstartr of the buffered player: a start under a cut 1 to 127
; through a mapping, the counted lookup kind of the source's columns, lc,
; le or lg, or the kind of the same columns that maps the write of the
; target the descriptor lists first, in bank 0, and the page of the
; source's form (ymxr_xfill, ymxr_xpage), whose fill comes before the
; call; then as ymxr_bkone.
ymxr_bkstart:   movem.l d6-d7/a1-a2,-(sp)
                bsr.w   ymxr_bksrc
                move.w  d5,-(sp)                ; the shape
                moveq   #1,d0                   ; lc
                cmp.w   #11,d7
                beq.s   .look
                moveq   #6,d0                   ; le, and setNoiseX's kind
                cmp.w   #14,d7                  ; past it, which maps its
                bne.s   .three                  ; first write
                cmp.b   #22,FX_TARGET(a3)
                bcs.s   .look
                addq.w  #1,d0
                bra.s   .look
.three:         moveq   #8,d0                   ; lg, and past it the kind of
                cmp.b   #21,FX_TARGET(a3)       ; every target other than
                beq.s   .look                   ; setBuzzer
                addq.w  #1,d0
.look:          move.w  d0,d7
                bsr.w   ymxr_bkind              ; a2 and a5
                movem.l d2/d4/d6,-(sp)
                move.w  d7,d2                   ; the kind
                move.w  12(sp),d0               ; the shape
                move.b  FX_TARGET(a3),d1
                bsr.w   ymxr_xfill              ; d5 the fill kind
                move.w  d4,d6                   ; the effect
                moveq   #0,d4                   ; bank 0
                bsr.w   ymxr_xpage              ; d0 the page byte
                movem.l (sp)+,d2/d4/d6
                move.w  d0,-(sp)
                bsr.w   ymxr_bkrows
                bsr.w   ymxr_bkregs
                move.w  (sp)+,d7                ; the page byte
                bsr.w   ymxr_elput
                move.w  (sp)+,d5
                st      FX_LOK(a3)              ; the instance's cache
                st      FX_BLOOK(a3)
                bra.w   ymxr_bkmodel

                .if     YMXR_DEFER
; An arming under a cut 1 to 127 (deferred.S, ymxr_arm), as ymxr_kstart
; arms it: the counted kind of the source's columns through the identity,
; cnt, env or cwide, or through the armed mapping FX_MAP, lc, le or lg, as
; ymxr_bkstart picks it, in the bank FX_ABANK; the page of the source's
; form found or filled first (ymxr_xfill, ymxr_xpage), so a fill comes
; before the arming; then the arming's head (deferred.S, ymxr_eparm)
; and the call of ymxr_pw0a or ymxr_pl0a with each place at row
; FX_APLACE of the cut FX_CUT, which the arming placed inside it; and
; the mirror as the start writes the record. WS_ARMING set, a3 the
; record, d1 the source, d2 the control byte, d4 the effect. d0, d1, d3,
; d5, a4 and a5 clobbered.
ymxr_bkarm:     movem.l d2/d4/d6-d7/a1-a2,-(sp)
                bsr.w   ymxr_bksrc
                move.w  d5,-(sp)                ; the shape
                tst.b   FX_MAP(a3)
                beq.s   .kind
                moveq   #1,d0                   ; lc
                cmp.w   #11,d7
                beq.s   .look
                moveq   #6,d0                   ; le, and setNoiseX's kind
                cmp.w   #14,d7                  ; past it
                bne.s   .three
                cmp.b   #22,FX_TARGET(a3)
                bcs.s   .look
                addq.w  #1,d0
                bra.s   .look
.three:         moveq   #8,d0                   ; lg, and past it the kind of
                cmp.b   #21,FX_TARGET(a3)       ; every target other than
                beq.s   .look                   ; setBuzzer
                addq.w  #1,d0
.look:          move.w  d0,d7
.kind:          bsr.w   ymxr_bkind              ; a2 and a5 in bank 0
                moveq   #0,d0
                tst.w   FX_ABANK(a3)
                beq.s   .bank
                adda.w  #BANK,a5
                moveq   #1,d0
.bank:          cmp.w   #LOOK_KINDS,d7
                bcc.s   .rows
                movem.l d2/d4/d6,-(sp)
                move.w  d0,-(sp)                ; the bank
                move.w  d7,d2                   ; the kind
                move.w  14(sp),d0               ; the shape
                move.b  FX_TARGET(a3),d1
                bsr.w   ymxr_xfill              ; d5 the fill kind
                move.w  d4,d6                   ; the effect
                move.w  (sp)+,d4
                bsr.w   ymxr_xpage              ; d0 the page byte
                movem.l (sp)+,d2/d4/d6
                swap    d7                      ; the kind in the high word,
                move.w  d0,d7                   ; the page byte in the low
                bra.s   .page
.rows:          swap    d7
.page:          exg     d4,d6                   ; the effect
                bsr.w   ymxr_eparm
                exg     d4,d6
                moveq   #0,d0
                move.b  FX_CUT(a3),d0
                bsr.w   ymxr_xrows              ; F and L
                bsr.w   ymxr_bloop              ; d3 the loop row
                lea     ARMOFF(a3),a3           ; the mirror
                move.l  d7,-(sp)
                bsr.w   ymxr_bkregs
                move.l  (sp)+,d7
                move.l  FX_APLACE-ARMOFF(a3),d0 ; each place at that row
                swap    d7
                cmp.w   #LOOK_KINDS,d7
                bcc.s   .ident
                swap    d7
                ECALL   ymxr_pl0a
                bsr.w   ymxr_elput              ; the page byte d7
                st      FX_BLOOK(a3)
                bra.s   .model
.ident:         ECALL   ymxr_pw0a
                bsr.w   ymxr_ekput
                sf      FX_BLOOK(a3)
.model:         move.w  (sp)+,d5
                move.b  d5,FX_SHAPE(a3)
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                lea     -ARMOFF(a3),a3          ; the record
                movem.l (sp)+,d2/d4/d6-d7/a1-a2
                rts
                .endif

; The source d1 of a start: its first row in a4, the stride of its
; columns in d6, the shape of the counted kind in d5, 4 to 6 a counted
; source of one to three columns and 7 to 9 a marked one, by the tag init
; writes (init.S), and the identity's counted kind of its columns in d7,
; cnt, env or cwide. d0, d1 and a1 clobbered.
ymxr_bksrc:     lsl.w   #3,d1
                movea.l WS_SOURCES-8(a0,d1.w),a4    ; its first row
                move.l  WS_SOURCES-4(a0,d1.w),d0    ; its cell, or its tag
                lea     WS_WIDE(a0),a1
                moveq   #0,d6
                move.w  -4(a1,d1.w),d6          ; the stride of its columns
                moveq   #7,d5                   ; marked, of one column: a
                moveq   #11,d7                  ; cell, a square or one row
                cmp.l   #-2,d0
                bge.s   .kind
                moveq   #4,d5                   ; counted, of one column
                cmp.l   #-5,d0
                beq.s   .kind
                neg.w   d0                      ; 3, 4, 6 or 7: of two or
                moveq   #5,d5                   ; three columns, marked, 8
                cmp.w   #5,d0                   ; or 9, or counted, 5 or 6
                bcs.s   .marked
                subq.w  #3,d0
                moveq   #2,d5
.marked:        add.w   d0,d5
                add.w   d0,d7                   ; env or cwide
.kind:          rts

; The descriptor of kind d7 in a2 and its instance of effect d4 in bank 0
; in a5. d5 clobbered.
ymxr_bkind:     move.w  d7,d5
                lsl.w   #KD_SHIFT,d5
                lea     ymxr_kinds(pc),a5
                lea     (a5,d5.w),a2            ; the descriptor
                move.w  d4,d5
                add.w   d5,d5
                move.w  KD_AT(a2,d5.w),d5
                lea     ymxr_tick0-ymxr_kinds(a5),a5    ; past the reach
                adda.w  d5,a5                           ; of pc
                rts

; The rows of a start through a mapping under the running cut out of the
; source a4: F and L in d0 and d1 (ymxr_xcut), the loop row in d3
; (ymxr_bloop), and the call of the writer appended at a6: ymxr_pl0, at
; row F, where the row resets the place (bit 5 of d2) or the running
; source is one row; otherwise ymxr_plk and ymxr_bfl's values. a1 and d5
; clobbered.
ymxr_bkrows:    bsr.w   ymxr_xcut               ; F and L
                bsr.s   ymxr_bloop
                btst    #5,d2
                bne.s   .zero
                cmp.b   #1,FX_SHAPE(a3)
                beq.s   .zero
                ECALL   ymxr_plk
                bra.s   ymxr_bfl
.zero:          ECALL   ymxr_pl0
                rts

; The loop row of the cut F to L, d0 and d1, of the source whose first
; row is a4, in d3 (ymxr_xpass): row RR where F to L includes it, row F
; where it excludes it, and -1 where the source plays once.
ymxr_bloop:     move.l  DT_REPEAT-DT_PAYLOAD(a4),d3     ; RR
                cmp.l   DT_ROWS-DT_PAYLOAD(a4),d3
                beq.s   .once                   ; RR at R: it plays once
                cmp.l   d0,d3
                bcs.s   .first
                cmp.l   d1,d3
                bls.s   .row
.first:         move.l  d0,d3
.row:           rts
.once:          moveq   #-1,d3
                rts

; The values ymxr_prow reads, appended at a6 after the call of a writer
; that reads the row at play: ymxr_erow's, for effect d4 and R of the
; source whose first row is a4, out of the model before the start or the
; recut writes it; then F and L, d0 and d1, as longs (ymxr_pcut). d5
; clobbered.
ymxr_bfl:       movem.l d0-d1/d3,-(sp)
                move.l  DT_ROWS-DT_PAYLOAD(a4),d1   ; R
                move.w  d4,d5
                bsr.w   ymxr_erow
                movem.l (sp)+,d0-d1/d3
                move.l  d0,(a6)+                ; F
                move.l  d1,(a6)+                ; L
                rts

; The registers of a start out of the target in the record a3: at a1,
; a register every two bytes in the order of the columns; one column's
; the target, at FX_TARGET, and the columns of several those of the
; target's row of the map (ymxr_wide), each column's row 0 at the stride
; d6 times the column the row lists past the first row a4 (ymxr_bfirst);
; and the first register in the model (FX_BSEL). d5 and d7 clobbered.
ymxr_bkregs:    tst.w   KD_COLS(a2)
                bne.s   .wide
                move.l  a4,FX_FIRST(a3)
                lea     FX_TARGET(a3),a1
                bra.s   .first
.wide:          moveq   #0,d5
                move.b  FX_TARGET(a3),d5
                lsl.w   #3,d5
                lea     ymxr_wide-(14*8)(pc),a1
                adda.w  d5,a1                   ; the target's row of the map
                bsr.s   ymxr_bfirst
.first:         move.b  (a1),FX_BSEL(a3)
                rts

; Each column's row 0 into the record a3, FX_FIRST on, out of the
; target's row of the map at a1: the first row a4 plus the stride d6 times
; the column the map lists. d5 and d7 clobbered.
ymxr_bfirst:    movem.l a1/a3,-(sp)
                move.w  KD_COLS(a2),d7
.col:           moveq   #0,d5
                move.b  1(a1),d5                ; the column, 0 to 2
                mulu    d6,d5
                add.l   a4,d5
                move.l  d5,FX_FIRST(a3)
                addq.l  #2,a1
                addq.l  #4,a3
                dbra    d7,.col
                movem.l (sp)+,a1/a3
                rts

; The values of ymxr_pw after its call, appended at a6, for the counted
; kind of the identity the descriptor a2 describes under the cut F to L,
; d0 and d1: the handler a5; the offset of its cells; -BW_BLOCK times the
; columns; from the last column to the first its register, at a1 a byte
; every two bytes, and its place and loop cell (ymxr_bpc); the loop word;
; the last row's place (ymxr_blastp) at its offset; and the vector of
; effect d4. d3 the loop row, -1 where the source plays once. d5
; clobbered. ymxr_ekblock is -BW_BLOCK times one, two and three columns.
ymxr_ekblock:   dc.w    -BW_BLOCK,-2*BW_BLOCK,-3*BW_BLOCK
ymxr_ekput:     movem.l d2/d6-d7,-(sp)
                move.l  a5,(a6)+                ; the handler
                move.w  KD_CELLS(a2),(a6)+
                move.w  KD_COLS(a2),d7          ; the columns less 1
                move.w  d7,d5
                add.w   d5,d5
                move.w  ymxr_ekblock(pc,d5.w),(a6)+
.col:           move.w  d7,d2
                add.w   d2,d2                   ; two bytes a column at a1
                moveq   #0,d5
                move.b  (a1,d2.w),d5
                move.w  d5,(a6)+                ; the register
                add.w   d2,d2                   ; four in the record and the
                bsr.s   ymxr_bpc                ; descriptor
                dbra    d7,.col
                bsr.s   ymxr_bloopw
                move.w  KD_LASTP(a2),(a6)+
                bsr.s   ymxr_blastp
                bsr.s   ymxr_bvec
                movem.l (sp)+,d2/d6-d7
                rts

; The values of ymxr_pl after its call, appended at a6, for the counted
; lookup kind the descriptor a2 describes under the cut F to L, d0 and
; d1: the offset of the descriptor from ymxr_bbase; the
; instance a5; the page byte d7 in a word's low byte; the loop word; the
; last row's place (ymxr_blastp); from the first column to the last its
; register, at a1 a byte every two bytes, and its place and loop cell
; (ymxr_bpc); and the vector of effect d4. d3 the loop row, -1 where the
; source plays once. d5 and a1 clobbered.
ymxr_elput:     movem.l d2/d6-d7,-(sp)
                pea     ymxr_bbase(pc)
                move.l  a2,d5
                sub.l   (sp)+,d5
                move.w  d5,(a6)+                ; the descriptor
                move.l  a5,(a6)+                ; the instance
                move.w  d7,(a6)+                ; the page byte
                bsr.s   ymxr_bloopw
                tst.w   KD_LASTP(a2)
                beq.s   .cols
                bsr.s   ymxr_blastp
.cols:          move.w  KD_COLS(a2),d7
                moveq   #0,d2                   ; four bytes a column
.col:           moveq   #0,d5
                move.b  (a1),d5
                addq.l  #2,a1
                move.w  d5,(a6)+                ; the register
                bsr.s   ymxr_bpc
                addq.w  #4,d2
                dbra    d7,.col
                bsr.s   ymxr_bvec
                movem.l (sp)+,d2/d6-d7
                rts

; The place at row F, d0, and the loop cell at row d3, 0 where d3 is -1,
; of the column whose offsets in the record a3 and the descriptor a2 are
; d2 bytes on, appended at a6: past the column's row 0, under YMXR_PCREL
; displacements from the column's read in the handler a5. d5 and d6
; clobbered.
ymxr_bpc:       move.l  FX_FIRST(a3,d2.w),d5    ; the column's row 0
                .if     YMXR_PCREL
                sub.l   a5,d5
                sub.w   KD_PTR(a2,d2.w),d5
                .endif
                move.l  d5,d6
                add.l   d0,d6                   ; the place
                .if     YMXR_PCREL
                move.w  d6,(a6)+
                .else
                move.l  d6,(a6)+
                .endif
                moveq   #0,d6                   ; the loop cell, 0 where the
                tst.l   d3                      ; source plays once
                bmi.s   .cell
                move.l  d5,d6
                add.l   d3,d6
.cell:
                .if     YMXR_PCREL
                move.w  d6,(a6)+
                .else
                move.l  d6,(a6)+
                .endif
                rts

; The loop word of the kind a2, appended at a6: LOOPW where d3 is the loop
; row, and the kind's word where the source plays once (KD_ONCEW).
ymxr_bloopw:    tst.l   d3
                bpl.s   .loop
                move.w  KD_ONCEW(a2),(a6)+
                rts
.loop:          move.w  #LOOPW,(a6)+
                rts

; The last row's place, row L in d1, appended at a6: the word of the
; first column's place at row L, as ymxr_xput writes it. d5 clobbered.
ymxr_blastp:    move.l  FX_FIRST(a3),d5
                .if     YMXR_PCREL
                sub.l   a5,d5
                sub.w   KD_PTR(a2),d5
                .endif
                add.w   d1,d5
                move.w  d5,(a6)+
                rts

; The word address of the vector of effect d4, appended at a6. d5
; clobbered.
ymxr_bvec:      move.l  a1,-(sp)
                move.w  d4,d5
                lsl.w   #3,d5                   ; eight bytes a timer
                lea     ymxr_timers(pc),a1
                move.w  (a1,d5.w),(a6)+
                movea.l (sp)+,a1
                rts

; A recut the list has (ymxr_bxsel) under cnt, from ymxr_brecut: the
; writer with the testing entry (BTEST), as the list has a recut before
; this one, and the lookup instance clear (BXROOM); then as ymxr_bkc.
ymxr_blcnt:
                .if     YMXR_DEFER
                adda.w  FX_BBANK(a3),a5         ; cnt in the bank it runs in
                .endif
                move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs
                move.l  #$4EAC0000+((ymxr_pnct-ymxr_bbase)&$FFFF),(a6)+
                move.w  d4,d5
                add.w   d5,d5
                add.w   d5,d5
                lea     ymxr_btests(pc),a4
                move.l  (a4,d5.w),(a6)+         ; the test's values
                move.b  #PNC_VALUES,-2(a6)
                bra.w   ymxr_bkc1

; The move of a source of one column through the identity to cnt
; (ymxr_brecut, .fmove): after the call of ymxr_pn, which .fmove appends,
; the values ymxr_pn reads, as ymxr_bkcnt appends a start's: ymxr_erow's,
; of the running handler out of the model before the move, and F and L of
; the kept cut; then the handler, the running register (FX_BSEL), the
; place at row F, the loop word and the loop cell (ymxr_bkloop), the last
; row's place and the vector, its word address 2 more with the deferred
; start, a move that keeps the effect's pass count (ymxr_paim). The record
; then has cnt's shape, 4 for a counted source and 7 otherwise, and the
; identity's handler. With the deferred start the instance is in the
; running bank where a start is pending (ymxr_bkbank), and FX_BBANK is 0
; otherwise (ymxr_bkzero). a3 the record, d4 the effect and a5 cnt in bank
; 0; d0, d1, d4, d5, a4 and a5 clobbered.
ymxr_bkmv:      move.l  d3,-(sp)
                .if     YMXR_DEFER
                bsr.w   ymxr_bkbank
                .endif
                move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs
                moveq   #0,d0
                move.b  FX_CRUN(a3),d0
                movea.l WS_TUNE(a0),a4
                adda.l  TF_CUTS(a4),a4
                lsl.w   #3,d0
                move.l  -2(a4,d0.w),d1          ; L
                move.l  -6(a4,d0.w),d0          ; F
                movea.l FX_FIRST(a3),a4         ; row 0
                movem.l d0-d1,-(sp)
                move.l  DT_ROWS-DT_PAYLOAD(a4),d1   ; R
                move.w  d4,d5
                bsr.w   ymxr_erow
                movem.l (sp)+,d0-d1
                move.l  d0,(a6)+                ; F
                move.l  d1,(a6)+                ; L
                move.l  a5,(a6)+                ; the handler
                clr.b   (a6)+
                move.b  FX_BSEL(a3),(a6)+       ; the running register
                move.l  a4,d3
                .if     YMXR_PCREL
                sub.l   a5,d3
                sub.w   #TICKC_PTR,d3
                .endif
                move.l  d3,d5                   ; the place at row 0
                add.l   d0,d5                   ; and at row F
                .if     YMXR_PCREL
                move.w  d5,(a6)+
                .else
                move.l  d5,(a6)+
                .endif
                bsr.w   ymxr_bkloop
                add.w   d1,d3
                move.w  d3,(a6)+                ; the last row's place
                lea     ymxr_timers(pc),a5
                lsl.w   #3,d4
                move.w  (a5,d4.w),(a6)+         ; the vector
                .if     YMXR_DEFER
                addq.w  #2,-2(a6)               ; a move (ymxr_paim)
                .endif
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                cmp.b   #4,FX_SHAPE(a3)         ; a counted source's shape,
                beq.s   .shape                  ; and a marked one's 7
                move.b  #7,FX_SHAPE(a3)
.shape:         sf      FX_LOK(a3)
                sf      FX_BLOOK(a3)
                .if     YMXR_DEFER
                bsr.w   ymxr_bkzero
                .endif
                move.l  (sp)+,d3
                rts

; ymxr_recut of the buffered player (effect.S, _xunset), the same
; classes: the square's handler under a cut of its two rows and the
; one-row source's under any cut run on (.fkeep); a source of one column
; through the identity moves to cnt in bank 0 (.fone), through ymxr_pn
; (ymxr_bkmv), and where cnt runs is recut in it through ymxr_pnc
; (ymxr_bkc); a marked source of two or three columns through the
; identity moves to env or cwide in bank 0 (.fwide), through ymxr_pwk; a
; source another counted kind already runs is recut in its handler
; through ymxr_pxk (.within); and every other moves to the counted lookup
; kind of its columns through ymxr_plk (.general). The place is the
; running row where the cut includes it and row F where it excludes it.
; The model's handler is the running one (ymxr_brun), its first register
; FX_BSEL, and the registers of several columns those of the target's row
; of the map with that first register (ymxr_bmap). Before a class moves
; the running cut, the record of a source following follows lists the
; recut (ymxr_bfol); on an effect that defers a start the model follows a
; source that loops past it (ymxr_mrecut). A recut after the first
; entry, or of a source that plays once and that the model does not
; follow, calls the testing entry of ymxr_pnc or ymxr_pxk, which reads
; the timer at play (BTEST). a3 the record, d4 the effect and a5 its cnt
; (effect.S, CNTOF). d0, d1, d4, d5, a4 and a5 clobbered.
ymxr_brecut:
                .if     YMXR_DEFER
                tst.b   FX_PENDING(a3)
                bne.w   ymxr_bxrecut
ymxr_brecut0:
                .endif
                cmp.b   #MARK_RECUTS,FX_MARK(a3)
                beq.w   .listed
.cut:           lea     ymxr_park(pc),a4
                cmpa.l  FX_FIRST(a3),a4
                beq.w   .none                   ; no source to cut yet
                tst.w   FX_CUT(a3)              ; FX_CUT and FX_CRUN,
                beq.w   .none                   ; cut 0 to cut 0
                move.b  FX_SHAPE(a3),d5
                bmi.w   .fwhole
                cmp.b   #1,d5
                beq.w   .fkeep
.fmark:         tst.b   FX_MARK(a3)             ; a source following
                beq.s   .fclass                 ; follows (ymxr_bfol)
                .if     YMXR_DEFER
                tst.b   FX_DEFERS(a3)           ; on a source that loops, on
                beq.s   .fol                    ; an effect that defers a
                cmp.b   #MARK_LOOP,FX_MARK(a3)  ; start, the model follows on
                beq.s   .floop                  ; after the recut
                cmp.b   #MARK_LROW,FX_MARK(a3)  ; (ymxr_mrecut)
                bne.s   .fol
.floop:         move.b  FX_CRUN(a3),-(sp)
                bsr.s   .fclass
                bsr.w   ymxr_mrecut
                addq.l  #2,sp
                rts
.fol:
                .endif
                bsr.w   ymxr_bfol
.fclass:        tst.b   FX_RUN(a3)
                bne.s   .fkind
                tst.b   d5
                beq.s   .fone
                bmi.s   .fone
                cmp.b   #7,d5
                beq.s   .fone
                cmp.b   #4,d5
                beq.s   .fone
                bcs.w   .fwide                  ; two or three columns, 2 or 3
.fkind:         cmp.b   #4,d5                   ; a counted kind, shape 4 to
                blt.w   .general                ; 10, already: .within
                bra.w   .within
; A recut the list has (ymxr_bxsel), of shape 4 to 10, which the class's
; writer with a testing entry recuts: cnt where the shape is 4 or 7
; through the identity, and .within otherwise.
.listed:        tst.b   FX_XN(a3)
                bmi.s   .cut                    ; a start in its frame
                move.b  FX_SHAPE(a3),d5
                tst.b   FX_RUN(a3)
                bne.w   .within
                cmp.b   #4,d5
                beq.w   ymxr_blcnt
                cmp.b   #7,d5
                beq.w   ymxr_blcnt
                bra.w   .within
.fwhole:        moveq   #0,d0                   ; a square's cut of rows 0
                move.b  FX_CUT(a3),d0           ; and 1, and cut 0, its whole
                beq.w   .fkeep                  ; table
                movea.l WS_TUNE(a0),a4
                adda.l  TF_CUTS(a4),a4
                lsl.w   #3,d0
                tst.l   -6(a4,d0.w)             ; F
                bne.w   .fmark
                moveq   #1,d1
                cmp.l   -2(a4,d0.w),d1          ; L
                bne.w   .fmark
.fkeep:         move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs, on the
.none:          rts                             ; handler that runs
.fone:          cmp.b   #4,d5                   ; cnt runs where the shape is
                beq.s   .fcnt                   ; 4 or 7 through the identity
                cmp.b   #7,d5
                bne.s   .fmove
.fcnt:
                .if     YMXR_DEFER
                adda.w  FX_BBANK(a3),a5         ; cnt in the bank it runs in
                .endif
                tst.b   FX_BLOOK(a3)
                beq.w   ymxr_bkc
                .if     YMXR_DEFER
                suba.w  FX_BBANK(a3),a5         ; cnt in bank 0
                .endif
.fmove:         ECALL   ymxr_pn
                bra.w   ymxr_bkmv
.fwide:         movem.l d2-d3/d6-d7/a1-a2,-(sp)
                move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs
                moveq   #14,d7                  ; env, and cwide for three
                cmp.b   #2,d5
                beq.s   .fw2
                moveq   #15,d7
.fw2:           bsr.w   ymxr_bkind
                .if     YMXR_DEFER
                bsr.w   ymxr_bkbank
                .endif
                bsr.w   ymxr_xhead              ; the source's first row
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                bsr.w   ymxr_brows
                bsr.w   ymxr_bloop
                ECALL   ymxr_pwk
                bsr.w   ymxr_bfl
                move.w  KD_COLS(a2),d5
                bsr.w   ymxr_bmap
                bsr.w   ymxr_ekput
                .if     YMXR_DEFER
                addq.w  #2,-2(a6)               ; a move (ymxr_paim)
                .endif
                moveq   #7,d5
                add.w   KD_COLS(a2),d5
                move.b  d5,FX_SHAPE(a3)         ; 8 or 9
                sf      FX_LOK(a3)
                sf      FX_BLOOK(a3)
                .if     YMXR_DEFER
                bsr.w   ymxr_bkzero
                .endif
                bra.w   .back
; The counted kind that runs, the lookup instance or the identity's
; handler by the model, through ymxr_pxk: its places, loop cells and
; counters as ymxr_xput writes them; its registers, its page byte, the
; vector and the cache keep their values.
.within:        movem.l d2-d3/d6-d7/a1-a2,-(sp)
                move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs
                bsr.w   ymxr_kindof             ; d0 the lookup kind, d1 the
                tst.b   FX_BLOOK(a3)            ; identity's
                bne.s   .wkind
                move.w  d1,d0
.wkind:         lsl.w   #KD_SHIFT,d0
                lea     ymxr_kinds(pc),a2
                adda.w  d0,a2                   ; the descriptor
                bsr.w   ymxr_xhead              ; the running source
                bsr.w   ymxr_xcut               ; F and L
                bsr.w   ymxr_bloop
                BTEST   ymxr_pxk,ymxr_pxkt
                move.l  d3,d7
                move.w  d4,d5
                bsr.w   ymxr_brun               ; a5 the running handler
                move.l  d7,d3
                pea     ymxr_bbase(pc)
                move.l  a2,d5
                sub.l   (sp)+,d5
                move.w  d5,(a6)+                ; the descriptor
                move.l  a5,(a6)+                ; the handler
                bsr.w   ymxr_bloopw
                bsr.w   ymxr_blastp
                move.l  d1,d5
                sub.l   d0,d5                   ; L - F
                .if     YMXR_PCREL
                move.w  d5,(a6)+
                .else
                move.l  d5,(a6)+
                .endif
                move.w  KD_COLS(a2),d7
                moveq   #0,d2                   ; four bytes a column
.wcol:          bsr.w   ymxr_bpc
                addq.w  #4,d2
                dbra    d7,.wcol
                BTLEN
                bra.w   .back
; A source through a mapping, shape -1, 0, 2 or 3: the counted lookup
; kind of its columns, shape 7 to 9, in bank 0, and the page of its form
; (ymxr_xfill, ymxr_xpage).
.general:       movem.l d2-d3/d6-d7/a1-a2,-(sp)
                move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs
                moveq   #7,d6                   ; a square's
                tst.b   d5
                bmi.s   .gto
                ext.w   d5
                move.b  .gtos(pc,d5.w),d6
                bra.s   .gto
.gtos:          dc.b    7,7,8,9,4,5,6,7,8,9     ; by FX_SHAPE, 0 to 9
.gto:           move.b  d6,FX_SHAPE(a3)         ; the counted kind's shape,
                bsr.w   ymxr_kindof             ; d0 its lookup kind
                move.b  d5,FX_SHAPE(a3)         ; and the running one again
                move.w  d0,d7
                bsr.w   ymxr_bkind              ; a2 and a5
                .if     YMXR_DEFER
                bsr.s   ymxr_bkbank
                .endif
                movem.l d4/d6,-(sp)
                move.w  d7,d2                   ; the kind
                moveq   #0,d0
                move.b  d6,d0                   ; the shape
                move.b  FX_BSEL(a3),d1          ; the first register
                bsr.w   ymxr_xfill              ; d5 the fill kind
                move.w  d4,d6                   ; the effect
                moveq   #0,d4                   ; bank 0
                .if     YMXR_DEFER
                tst.b   FX_PENDING(a3)          ; or the bank a start
                beq.s   .gbank                  ; pending leaves running, as
                tst.w   FX_BBANK(a3)            ; ymxr_bkbank picks a5's
                beq.s   .gbank
                moveq   #1,d4
.gbank:
                .endif
                bsr.w   ymxr_xpage              ; d0 the page byte
                movem.l (sp)+,d4/d6
                move.w  d0,-(sp)
                bsr.w   ymxr_xhead              ; the running source
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                bsr.w   ymxr_brows
                bsr.w   ymxr_bloop
                ECALL   ymxr_plk
                bsr.w   ymxr_bfl
                lea     FX_BSEL(a3),a1          ; the running register
                move.w  KD_COLS(a2),d5
                beq.s   .gput
                bsr.w   ymxr_bmap
.gput:          move.w  (sp)+,d7                ; the page byte
                bsr.w   ymxr_elput
                .if     YMXR_DEFER
                addq.w  #2,-2(a6)               ; a move (ymxr_paim)
                .endif
                move.b  d6,FX_SHAPE(a3)
                .if     YMXR_DEFER
                tst.b   FX_PENDING(a3)          ; the instance's cache, in
                bne.s   .gcache                 ; force with no start pending
                .endif
                st      FX_LOK(a3)
.gcache:        st      FX_BLOOK(a3)
                .if     YMXR_DEFER
                bsr.s   ymxr_bkzero
                .endif
.back:          movem.l (sp)+,d2-d3/d6-d7/a1-a2
                rts
                .if     YMXR_DEFER

; A class's instance a5 of bank 0 (ymxr_bkind) in the bank FX_BBANK,
; where a start is pending and the other bank has its armed handler.
ymxr_bkbank:    tst.b   FX_PENDING(a3)
                beq.s   .zero
                adda.w  FX_BBANK(a3),a5
.zero:          rts

; The model's bank 0 after a class's move with no start pending.
ymxr_bkzero:    tst.b   FX_PENDING(a3)
                bne.s   .kept
                clr.w   FX_BBANK(a3)
.kept:          rts

; Row AR of the record a2 at row F of its running cut where that cut
; excludes it, after a recut while a start is pending (ymxr_bxrecut,
; ymxr_mleft). d0, d1, d3 and a1 clobbered.
ymxr_bxfix:     moveq   #0,d0
                move.b  FX_CRUN(a2),d0
                beq.s   .back
                bsr.w   ymxr_xrows              ; F and L of the cut
                move.l  FX_AR(a2),d3
                cmp.l   d0,d3
                bcs.s   .first
                cmp.l   d1,d3
                bls.s   .back
.first:         move.l  d0,FX_AR(a2)            ; row F
.back:          rts

; ymxr_brecut while a start is pending, as ymxr_recut (cut.S) recuts then:
; one window at level 7 has the class's move in the running bank, the
; armed handler placed again at L + 1 of the new cut (ymxr_bxplace) and
; the hook moved to the handler the model then runs (ymxr_brehook). The
; model's anchor moves to this frame's play call under the running cut,
; tick 0 the last tick before it (ymxr_mpfs), where row AR is the place,
; row F of the new cut where that cut excludes the place; then the switch
; is predicted again under the new cut. The next
; advance's pass makes both (ymxr_mleft) out of an entry: FX_PENDING $82,
; and E and RR of ymxr_mend before the recut, words in FX_PF, where the
; pass left the start ($81) the words it wrote. An unpredictable switch,
; $FE, stays so. A second recut in the frame resolves
; the entry first; where E or RR is past a word the recut moves the
; anchor in its frame. a3 the record, d4 the effect and a5 its cnt; d0,
; d1, d4, d5, a4 and a5 clobbered.
ymxr_bxrecut:   movem.l d2-d3/d6/a1-a2/a5,-(sp)
                move.w  d4,-(sp)                ; the effect
                cmp.b   #$FE,FX_PENDING(a3)
                beq.s   .recut
                st      FX_AOK(a3)              ; the row can have cleared it
                cmp.b   #$81,FX_PENDING(a3)
                bne.w   .other                  ; E and RR of the pass
.entry:         move.b  #$82,FX_PENDING(a3)
                addq.b  #4,WS_LEFT(a0)          ; the next advance's pass
.recut:         ELOCK
                bsr.w   ymxr_brecut0            ; d4 the effect, a5 the cnt
; the running handler and its kind, which ymxr_brehook reads, as
; ymxr_brun and ymxr_kindof read them; a square and a source of one row
; keep the hook
.place:         move.w  (sp),d4
                bsr.w   ymxr_bxplace
                move.b  FX_SHAPE(a3),d3
                bmi.s   .keep
                cmp.b   #1,d3
                beq.s   .keep
                bsr.w   ymxr_kindof             ; d0 the lookup kind
                move.w  (sp),d6
                move.w  d6,d5
                add.w   d5,d5                   ; two bytes an effect
                tst.b   FX_BLOOK(a3)
                bne.s   .look
                move.w  d1,d0                   ; the identity kind
                ext.w   d3
                add.w   d3,d3
                lea     ymxr_bshapes(pc),a4
                adda.w  2(a4,d3.w),a4
                adda.w  (a4,d5.w),a4
                bra.s   .bank
.look:          move.w  d0,d3
                lsl.w   #KD_SHIFT,d3
                add.w   d5,d3                   ; in its descriptor, the
                lea     ymxr_kinds(pc),a4       ; effect's instance
                move.w  KD_AT(a4,d3.w),d3
                lea     ymxr_tick0-ymxr_kinds(a4),a4
                adda.w  d3,a4
.bank:          adda.w  FX_BBANK(a3),a4
                bsr.w   ymxr_brehw              ; FX_PENDING is set
                bra.s   .out
.keep:          EUNLOCK
.out:           move.w  (sp)+,d4
                movem.l (sp)+,d2-d3/d6/a1-a2/a5
                rts
.other:         movea.l a3,a2
                cmp.b   #$82,FX_PENDING(a3)
                bne.s   .end
                bsr.s   ymxr_bxn
                bsr.w   ymxr_mleft              ; a second recut in the frame
.end:           bsr.w   ymxr_mend               ; E and RR before the recut
                move.l  d0,d3
                or.l    d1,d3
                swap    d3
                tst.w   d3
                bne.s   .frame                  ; past a word
                move.w  d0,FX_PF(a3)
                move.w  d1,FX_PF+2(a3)
                move.w  (sp),d4
                movea.l 22(sp),a5               ; the cnt
                bra.w   .entry
.frame:         bsr.s   ymxr_bxn
                bsr.w   ymxr_mpfs
                movea.l a3,a2
                ELOCK
                move.w  (sp),d4
                movea.l 22(sp),a5               ; the cnt
                bsr.w   ymxr_brecut0
                cmp.b   #$FF,FX_PENDING(a3)
                bne.w   .place                  ; the switch unpredictable
                bsr.s   ymxr_bxn
                bsr.w   ymxr_bxfix
                bsr.w   ymxr_mpfs
                bra.w   .place
; n + 1 in d2, n the frame of the advance, as ymxr_banchor reads it, and
; the record in a2, for the pass that ymxr_mleft completes
ymxr_bxn:       move.l  WS_LEFT(a0),d2
                lsl.l   #8,d2
                asr.l   #8,d2
                add.l   WS_NEXT(a0),d2
                addq.l  #1,d2
                movea.l a3,a2
                rts

; The armed handler of a start pending placed again after a recut, as
; ymxr_xplace (cut.S) places it, where the start is at L + 1 of the
; running cut: FX_APLACE at L + 1 of the new cut modulo R of the armed
; source and inside the armed cut, and ymxr_pxp's call and values for a
; handler that steps a place; a square's level is left as the arming
; wrote it. a3 the record and d4 the effect; d0 to d6, a1, a2, a4 and a5
; clobbered (ymxr_bxrecut restores the ones its caller reads).
ymxr_bxplace:   btst    #7,FX_ACUT(a3)
                bne.w   .kept                   ; at its cut's first row
                move.w  d4,-(sp)
                moveq   #0,d0
                move.b  FX_CRUN(a3),d0
                beq.s   .whole
                bsr.w   ymxr_xrows              ; L of the new cut
                move.l  d1,d3
                bra.s   .l1
.whole:         move.b  FX_SHAPE(a3),d5         ; R - 1 of the running source
                cmp.b   #2,d5
                bcs.s   .header
                cmp.b   #SHAPE_SYNCED,d5
                bhi.s   .header
                move.l  FX_ROWS(a3),d3
                bra.s   .r1
.header:        movea.l FX_FIRST(a3),a4
                move.l  DT_ROWS-DT_PAYLOAD(a4),d3
.r1:            subq.l  #1,d3
.l1:            addq.l  #1,d3                   ; L + 1
                lea     ARMOFF(a3),a3           ; the mirror
                bsr.w   ymxr_xhead              ; the armed source
                move.l  DT_ROWS-DT_PAYLOAD(a4),d4
                move.l  d4,d6
                subq.l  #1,d6                   ; R - 1 of it
                bsr.w   ymxr_rem                ; modulo R
                moveq   #0,d0
                move.b  FX_ACUT-ARMOFF(a3),d0
                beq.s   .row
                bsr.w   ymxr_xrows              ; inside the armed cut
                move.l  d1,d6
                cmp.l   d0,d3
                bcs.s   .f
                cmp.l   d1,d3
                bls.s   .row
.f:             move.l  d0,d3
.row:           move.l  d3,FX_APLACE-ARMOFF(a3)
                move.b  FX_SHAPE(a3),d5
                bmi.s   .done                   ; a square
                cmp.b   #1,d5
                beq.s   .done                   ; one row, at row 0
                bsr.w   ymxr_kindof
                tst.b   FX_BLOOK(a3)
                bne.s   .look
                move.w  d1,d0
.look:          lsl.w   #KD_SHIFT,d0
                lea     ymxr_kinds(pc),a2
                adda.w  d0,a2                   ; the descriptor
                move.w  (sp),d4                 ; the effect
                add.w   d4,d4
                move.w  KD_AT(a2,d4.w),d4
                lea     ymxr_kinds(pc),a5
                lea     ymxr_tick0-ymxr_kinds(a5),a5
                adda.w  d4,a5
                adda.w  FX_ABANK-ARMOFF(a3),a5  ; the armed handler
                ECALL   ymxr_pxp
                lea     ymxr_bbase(pc),a1
                move.l  a2,d5
                sub.l   a1,d5
                move.w  d5,(a6)+
                move.l  a5,(a6)+
                move.w  KD_COLS(a2),d4
                moveq   #0,d2                   ; four bytes a column
                moveq   #0,d1
.col:           move.l  FX_FIRST(a3,d2.w),d5    ; the column's row 0
                add.l   d3,d5                   ; at the place
                .if     YMXR_PCREL
                sub.l   a5,d5
                sub.w   KD_PTR(a2,d2.w),d5
                move.w  d5,(a6)+
                .else
                move.l  d5,(a6)+
                .endif
                tst.w   d2
                bne.s   .next
                move.w  d5,d1                   ; the first place's word
.next:          addq.w  #4,d2
                dbra    d4,.col
                sub.l   d3,d6                   ; the rows past the place
                add.w   d6,d1
                move.w  d1,(a6)+                ; the last row's place
.done:          lea     -ARMOFF(a3),a3          ; the record
                addq.l  #2,sp
.kept:          rts
                .endif

; F and L of the running cut in d0 and d1 (ymxr_xcut), and under cut 0
; rows 0 to R - 1 of the source whose first row is a4. a1 clobbered.
ymxr_brows:     moveq   #0,d0
                move.l  DT_ROWS-DT_PAYLOAD(a4),d1
                subq.l  #1,d1
                tst.b   FX_CRUN(a3)
                bne.w   ymxr_xcut
                rts

; The target's row of the map (ymxr_wide) of the running source of two or
; three columns, d5 the columns less 1, in a1: the row of targets 14 to
; 24 whose first register is the model's (FX_BSEL), with a third register
; where d5 is 2.
ymxr_bmap:      movem.l d0-d1,-(sp)
                move.b  FX_BSEL(a3),d1
                lea     ymxr_wide(pc),a1
                moveq   #10,d0                  ; rows 14 to 24
.row:           cmp.b   (a1),d1
                bne.s   .next
                tst.b   4(a1)                   ; the third register
                beq.s   .two
                cmp.w   #2,d5
                beq.s   .found
                bra.s   .next
.two:           cmp.w   #1,d5
                beq.s   .found
.next:          addq.l  #8,a1
                dbra    d0,.row
.found:         movem.l (sp)+,d0-d1
                rts

; ymxr_xreset of the buffered player (effect.S, _xrow): under a cut 1 to
; 127, in one window, the place in every column at row F of the running
; cut and the last row's place at row L, in the running handler out of
; the model (ymxr_brun) at the offsets of its kind (ymxr_kindof); in the
; handler of a target of a sync the second place too, at TWS_P2, as
; ymxr_ssecond writes it; under cut 0 ymxr_widereset's; and of a source of
; one row, none. a3 the record and d3 the effect; d0 to d5, a3 and a5
; clobbered.
ymxr_bxreset:   cmp.b   #1,FX_SHAPE(a3)         ; a source of one row is at
                bne.s   .cut                    ; row 0 and moves no place
                rts
.cut:           cmp.b   #MARK_RECUTS,FX_MARK(a3)
                bne.s   .crun
                bsr.w   ymxr_bres               ; the running cut resolved
.crun:          tst.b   FX_CRUN(a3)
                beq.w   ymxr_widereset
                movem.l d6-d7/a1-a2/a4,-(sp)
                bsr.w   ymxr_xcut               ; F and L
                move.l  d0,d6                   ; row F
                move.l  d1,d7
                sub.l   d0,d7                   ; L - F, the rows past row F
                move.w  d3,d5
                bsr.w   ymxr_brun               ; a5 the running handler
                bsr.w   ymxr_kindof             ; d0 the lookup kind, d1 the
                tst.b   FX_BLOOK(a3)            ; identity's
                bne.s   .kind
                move.w  d1,d0
.kind:          lsl.w   #KD_SHIFT,d0
                lea     ymxr_kinds(pc),a2
                adda.w  d0,a2                   ; the descriptor
                ELOCK
                EHANDLER a5
                move.w  KD_COLS(a2),d4
                moveq   #0,d3                   ; four bytes a column
.col:           move.l  FX_FIRST(a3,d3.w),d0
                add.l   d6,d0                   ; the column's place at row F
                move.w  KD_PTR(a2,d3.w),d1
                .if     YMXR_PCREL
                sub.l   a5,d0
                sub.w   d1,d0
                move.w  #$337C,(a6)+            ; move.w #place,d16(a1)
                move.w  d0,(a6)+
                .else
                move.w  #$237C,(a6)+            ; move.l #place,d16(a1)
                move.l  d0,(a6)+
                .endif
                move.w  d1,(a6)+
                addq.w  #4,d3
                dbra    d4,.col
                move.l  FX_FIRST(a3),d0         ; the last row's place: the
                add.l   d6,d0                   ; first place's word at row F
                .if     YMXR_PCREL              ; plus L - F
                sub.l   a5,d0
                sub.w   KD_PTR(a2),d0
                .endif
                add.w   d7,d0
                EW1     d0,0
                move.w  KD_LASTP(a2),-2(a6)     ; at the kind's offset
                cmp.b   #SHAPE_SYNCED,FX_SHAPE(a3)
                bne.s   .unlock
                move.l  FX_FIRST2(a3),d0        ; the second place of the
                add.l   d6,d0                   ; handler of a target of a
                EPLACE0 d0,TWS_P2               ; sync, at row F
.unlock:        EUNLOCK
                movem.l (sp)+,d6-d7/a1-a2/a4
                rts
                .endif

; The bytes of a slot of the subtune, in d3: FRAME_MAX's terms for the
; paths of its frames (equates.S, SB_FRAME). An effect's longest
; path is the word of ymxr_sbe at the tune's deferred start, lookup and
; cut, bits 4 to 6 of its effects byte, in the second half where it syncs
; a voice; the near tests count where G, the word at 22 of the header a3,
; is not 0, and a3 0 is G 0. a1, d0 and d1 clobbered.
ymxr_bslot:     movea.l WS_TUNE(a6),a1
                moveq   #$70,d0
                and.b   TF_EFFECTS(a1),d0
                lsr.b   #3,d0                   ; bits 4 to 6, in words
                tst.b   TF_SYNC(a1)
                bpl.s   .longest
                add.w   #16,d0
.longest:       move.w  ymxr_sbe(pc,d0.w),d1
                moveq   #SB_FRAME,d3
                moveq   #15,d0
                and.b   TF_EFFECTS(a1),d0       ; the effects the tune runs
.count:         lsr.b   #1,d0
                bcc.s   .next
                add.w   d1,d3
                tst.b   d0
.next:          bne.s   .count
                tst.b   TF_SYNC(a1)
                bpl.s   .claims
                add.w   #SB_SYNC,d3
.claims:        btst    #5,TF_SYNC(a1)          ; a claim list
                beq.s   .copy
                add.w   #SB_CLAIMS,d3
.copy:
                .if     YMXR_MAP
                tst.b   TF_EFFECTS(a1)          ; copy from frame
                bpl.s   .near
                add.w   #FX_COPY,d3
.near:
                .endif
                move.l  a3,d0
                beq.s   .end
                tst.w   22(a3)
                beq.s   .end
                add.w   #FX_NEAR,d3
.end:           moveq   #SB_END,d0
                cmp.w   d0,d3
                bcc.s   .done
                move.w  d0,d3
.done:          rts
; An effect's longest path, FX_LONGEST's terms where the subtune has the
; deferred start \df, the lookup \lk, the cut \ct and a sync of a voice
; \sy, each 0 or 1: the stop, a recut with the cut, the start or with the
; lookup the remap, the count, the select or with a sync the sync at a
; start, and the windows of a pending start; or an arming in place of
; them; and the drop of a pending start.
                .macro  SBE     df,lk,ct,sy
                .if     YMXR_MAP
sbp\~           equ     12+(\ct*FX_RECUT)+FX_REMAP+6+6+(\sy*10)+(\df*((\lk*SB_PENDL)+(\ct*SB_PENDC)))
sba\~           equ     \df*((\lk*SB_ARML)+((1-\lk)*FX_ARM))
                .else
sbp\~           equ     12+FX_START+6+6+(\sy*10)
sba\~           equ     \df*FX_ARM
                .endif
                .if     sbp\~>sba\~
                dc.w    sbp\~+(\df*FX_DROP)
                .else
                dc.w    sba\~+(\df*FX_DROP)
                .endif
                .endm
ymxr_sbe:       SBE     0,0,0,0
                SBE     1,0,0,0
                SBE     0,1,0,0
                SBE     1,1,0,0
                SBE     0,0,1,0
                SBE     1,0,1,0
                SBE     0,1,1,0
                SBE     1,1,1,0
                SBE     0,0,0,1
                SBE     1,0,0,1
                SBE     0,1,0,1
                SBE     1,1,0,1
                SBE     0,0,1,1
                SBE     1,0,1,1
                SBE     0,1,1,1
                SBE     1,1,1,1
; The last word, every path, is FX_LONGEST, so a slot of a subtune is
; FRAME_MAX at most.
                .if     YMXR_MAP
SB_EVERY        equ     12+FX_RECUT+FX_REMAP+6+16+SB_PENDL+SB_PENDC+FX_DROP
                .else
SB_EVERY        equ     12+FX_START+6+16+FX_DROP
                .endif
                .if     SB_EVERY<>FX_LONGEST
                .error  "an effect's longest path in ymxr_sbe is other than FX_LONGEST"
                .endif

; The ring at init, a3 the host's header, or 0 for the ring of two slots
; in the workspace, a6 the workspace: the indices and busy 0; the ring
; divided into slots of the subtune's bytes (ymxr_bslot), and in each
; slot its register block's address, the word 56, a count of 0 and the
; index of the slot after it; the claims the frames leave as init leaves
; them; with the lookup each record's effect (FX_BFX); and the addresses
; of the header and the ring written into the immediates of the play call
; and the advance; the advance's branch at ymxr_bhpl (play.S); then the
; model (ymxr_minit), a0 set to the workspace. The ring in the workspace
; is two slots of the subtune's bytes, within its 2 FRAME_MAX.
; d0 -1 for a ring of fewer than two slots, and 0 otherwise. d0 to d3 and
; a1 to a4 clobbered.
ymxr_bring:     bsr.w   ymxr_bslot              ; d3 a slot's bytes
                move.l  a3,d0
                bne.s   .host
                lea     WS_BUF+BF_HEAD(a6),a3
                lea     WS_BUF+BF_RING(a6),a2
                move.l  a2,(a3)
                moveq   #0,d0
                move.w  d3,d0
                add.l   d0,d0                   ; two slots
                move.l  d0,4(a3)
                clr.l   16(a3)                  ; L0
                clr.l   20(a3)
.host:          clr.l   8(a3)                   ; the indices
                clr.l   12(a3)                  ; busy
                move.l  4(a3),d0                ; the slots, of a ring within
                cmp.l   #32766,d0               ; 32,766 bytes, the reach of a
                bls.s   .fits                   ; word's index
                move.l  #32766,d0
.fits:          divu    d3,d0
                cmp.w   #2,d0
                bcs.w   .small
                move.w  d0,d2
                movea.l (a3),a2
                moveq   #0,d1
.slot:          lea     BS_MARK(a2),a4
                move.l  a4,BS_BLOCK(a2)
                move.w  #56,(a4)
                add.w   d3,d1
                subq.w  #1,d2
                bne.s   .on
                moveq   #0,d1                   ; the last slot's next is the
.on:            move.w  d1,BS_NEXT(a2)          ; first
                clr.w   BS_COUNT(a2)
                adda.w  d3,a2
                tst.w   d1
                bne.s   .slot
                move.b  WS_CLAIM+CL_CLAIMS(a6),WS_BUF+BF_CLAIMS(a6)
                clr.b   WS_BUF+BF_ENDED(a6)
                .if     YMXR_MAP
                lea     WS_FX+FX_BFX(a6),a1     ; each record's effect
                moveq   #0,d0
.fx:            move.b  d0,(a1)
                lea     FX_SIZE(a1),a1
                addq.b  #1,d0
                cmp.b   #4,d0
                bne.s   .fx
                lea     ymxr_fv0(pc),a1         ; the advance's frame values,
                lea     ymxr_afv(pc),a2         ; as init writes ymxr_fv
                moveq   #14-1,d0                ; (copy.S, ymxr_copyinit)
.afv:           move.b  (a1)+,(a2)+
                dbra    d0,.afv
                .endif
                .if     YMXR_DEFER
                lea     ymxr_timers(pc),a2      ; each installer's last hook
                moveq   #3,d0                   ; at the installer's word
.inst:          lea     ymxr_timers(pc),a1      ; to write back, which the
                adda.w  4(a2),a1                ; stop reads (ticks.S, UNHOOK)
                pea     INST_BACKW(a1)
                move.l  (sp)+,INST_BACKA(a1)
                addq.l  #8,a2
                dbra    d0,.inst
                .endif
                lea     ymxr_bsites(pc),a2
                lea     ymxr_base(pc),a4
.site:          move.w  (a2)+,d0                ; the immediate, from the
                beq.s   .sited                  ; core's first byte, then the
                move.w  (a2)+,d1                ; header's field, -1 the ring
                bmi.s   .first
                lea     (a3,d1.w),a1
                move.l  a1,(a4,d0.w)
                bra.s   .site
.first:         move.l  (a3),(a4,d0.w)
                bra.s   .site
.sited:         move.w  #BHPL_MODEL,d0          ; the advance's branch to the
                tst.l   WS_ROWS(a6)             ; model's pass, or to the end
                bne.s   .rows                   ; of the tune where the
                move.w  #BHPL_END,d0            ; subtune has no row (play.S)
.rows:          move.w  d0,ymxr_bhpl-ymxr_base(a4)
                movea.l a6,a0                   ; the model's workspace
                bsr.w   ymxr_minit
                moveq   #0,d0
                rts
.small:         moveq   #-1,d0
                rts

; The row d3 a start's place is at (SPEC.md 1.8.4), out of the values
; at a2 after a writer's call: the running handler; R, negated where the
; running handler is a square; and the running handler's place at row 0
; where it is not a square. The row is the place against the place at
; row 0, or 1 where bit 7 of a square's immediate marks the marker,
; modulo R. A writer calls it inside the start's window. a1 and d3 to
; d5 clobbered; a2 past the values.
ymxr_prow:      movea.l (a2)+,a1
                move.l  (a2)+,d4
                bmi.s   .half
                .if     YMXR_PCREL
                move.w  TICK_PTR(a1),d3
                ext.l   d3
                lea     TICK_PTR(a1),a1
                add.l   a1,d3
                .else
                move.l  TICK_PTR(a1),d3
                .endif
                sub.l   (a2)+,d3
                bra.s   .mod
.half:          neg.l   d4
                moveq   #0,d3
                tst.b   SQ_VAL(a1)
                bpl.s   .in
                moveq   #1,d3
.mod:           cmp.l   d4,d3
                bcc.w   ymxr_rem
.in:            rts
; ymxr_prow before a window, the place read once (ymxr_ps): a1 the
; address of the running handler's place, or of a square's immediate, d0
; the word, long or byte read there, and d4 below 0 for a square. d3 and
; d5 clobbered; a2 past the values.
ymxr_prowo:     movea.l (a2)+,a1
                move.l  (a2)+,d4
                bmi.s   .half
                lea     TICK_PTR(a1),a1
                .if     YMXR_PCREL
                move.w  (a1),d0
                move.w  d0,d3
                ext.l   d3
                add.l   a1,d3
                .else
                move.l  (a1),d0
                move.l  d0,d3
                .endif
                sub.l   (a2)+,d3
                cmp.l   d4,d3
                bcc.w   ymxr_rem
                rts
.half:          lea     SQ_VAL(a1),a1
                moveq   #0,d3
                move.b  (a1),d0
                bpl.s   .in
                moveq   #1,d3
                add.l   d4,d3                   ; R is 1: row 0
                beq.s   .in
                moveq   #1,d3
.in:            rts
                .if     YMXR_MAP
; The move of a running source between the identity's handler and a
; lookup instance (lookup_remap.S, ymxr_remap), which reads the
; registers, the loop cells and the places a tick moves, so it runs at
; play: ymxr_move, with the running handler, the handler it moves to,
; the offsets of their descriptors from ymxr_bbase and the vector's
; word address after the call. d0 to d5, a1 and a2 clobbered.
ymxr_pmv:       movea.l (sp)+,a2
                movem.l d7/a4-a6,-(sp)
                movea.l a4,a1                   ; ymxr_bbase
                movea.l (a2)+,a5                ; the running handler
                movea.l (a2)+,a4                ; the handler it moves to
                move.w  (a2)+,d0
                move.w  (a2)+,d1
                movea.w (a2)+,a6                ; the vector
                move.l  a2,-(sp)                ; the return, past the values
                lea     (a1,d0.w),a2            ; the descriptors
                adda.w  d1,a1
                bsr.w   ymxr_move
                movea.l (sp)+,a2
                movem.l (sp)+,d7/a4-a6
                jmp     (a2)

; The fill of a fallback page of the lookup (lookup_pages.S, ymxr_lfill
; and ymxr_page), at play with interrupts as they are, as the player
; without the ring fills it at the frame: the page's address, then the
; transformation and the fill kind, a byte each. Play runs the frames in
; their order, so the instance reads the page the frame before this one
; aimed it at, which the advance kept apart from this page. d0, d1, d5, a1
; and a2 clobbered.
ymxr_pfill:     movea.l (sp)+,a1
                move.l  a4,-(sp)
                movea.l (a1)+,a4                ; the page
                moveq   #0,d0
                move.b  (a1)+,d0                ; the transformation
                move.b  (a1)+,d5                ; the fill kind
                move.l  a1,-(sp)                ; the return, past the values
                bsr.w   ymxr_tab
                bsr.w   ymxr_fill
                movea.l (sp)+,a1
                movea.l (sp)+,a4
                jmp     (a1)

; ------------------------------------- the end of the buffered code

; The starts through a transformation, the move of a running source, the
; place's reset and the routines of copy from frame as the advance writes
; them, at the end of the buffered code: the tables they read and the
; routines that branch to them are in cut.S and copy.S, at most 32,767
; bytes past them. ymxr_copylook (copy.S) writes the distance from
; ymxr_lwmap to ymxr_wcopy as a word.

; The values ymxr_prow reads after the call of a writer of a start
; through a transformation at the running handler's row (lookup_start.S):
; ymxr_erow's, out of the model before the start writes it, R out of the
; source a4 and the effect out of the record a3 (FX_BFX). Every register
; kept.
ymxr_elrow:     movem.l d1/d3/d5,-(sp)
                move.l  DT_ROWS-DT_PAYLOAD(a4),d1   ; R
                moveq   #0,d5
                move.b  FX_BFX(a3),d5           ; the effect
                bsr.w   ymxr_erow
                movem.l (sp)+,d1/d3/d5
                rts

; A start through a transformation (lookup_start.S, ymxr_lstart), in
; place of the window: the call of a writer and its values appended at
; a6, the entry at row 0 where the row resets the place (bit 5 of d2) or
; the running source is one row, and otherwise the entry that reads the
; row at play and ymxr_elrow's values; then the model, FX_BSEL the first
; register and FX_BLOOK set, and the record written as the window writes
; it. ymxr_elk for the general kind, through ymxr_pk and ymxr_pk0, and
; ymxr_elkind for the kind whose descriptor a2 has, through ymxr_pl and
; ymxr_pl0; a5 the instance, a4 the first row, a3 the record, d0 the
; loop cell, 0 where the source plays once, d1 the vector in its low word
; and for ymxr_elkind the stride in its high word, d2 the row's control
; byte and d5 the page byte. d3 clobbered, and by ymxr_elkind d4. An
; arming (deferred.S, ymxr_arm) reaches ymxr_elkind alone, a3 the mirror:
; ymxr_pla and the place FX_APLACE, and the record's cache as it is.
ymxr_elk:       btst    #5,d2
                bne.s   .zero
                cmp.b   #1,FX_SHAPE(a3)
                beq.s   .zero
                ECALL   ymxr_pk
                bsr.s   ymxr_elrow              ; the row, read at play
                bra.s   .values
.zero:          ECALL   ymxr_pk0
.values:        move.b  FX_TARGET(a3),d3
                move.b  d3,FX_BSEL(a3)
                st      FX_BLOOK(a3)
                move.l  a5,(a6)+
                move.w  d5,(a6)+                ; the page byte
                move.w  d3,(a6)+
                move.l  a4,FX_FIRST(a3)         ; the place at row 0
                .if     YMXR_PCREL
                move.w  a4,d3
                sub.w   a5,d3
                sub.w   #LK_PTR,d3
                move.w  d3,(a6)+
                .else
                move.l  a4,(a6)+
                .endif
                tst.l   d0
                bne.s   .loop
                EMARK   a4                      ; the model
                move.w  #LK_ONCEW,(a6)+
                .if     YMXR_PCREL
                move.w  d0,(a6)+
                .else
                move.l  d0,(a6)+
                .endif
                bra.s   .vec
.loop:          move.w  #LOOPW,(a6)+
                .if     YMXR_PCREL
                move.w  d0,d3
                sub.w   a5,d3
                sub.w   #LK_PTR,d3
                move.w  d3,(a6)+
                .else
                move.l  d0,(a6)+
                .endif
.vec:           move.w  d1,(a6)+                ; the vector
                clr.b   FX_SHAPE(a3)
                st      FX_LOK(a3)
                rts

ymxr_elkind:    movem.l d2/d6-d7/a1,-(sp)
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)           ; an arming, a3 the mirror:
                beq.s   .frame                  ; at the place FX_APLACE
                ECALL   ymxr_pla
                move.l  FX_APLACE-ARMOFF(a3),(a6)+
                bra.s   .values
.frame:
                .endif
                btst    #5,d2
                bne.s   .zero
                cmp.b   #1,FX_SHAPE(a3)
                beq.s   .zero
                cmp.l   #1,FX_ROWS(a3)          ; a source of one row, copy
                beq.s   .zero                   ; from frame's: row 0
                ECALL   ymxr_pl
                bsr.w   ymxr_elrow              ; the row, read at play
                bra.s   .values
.zero:          ECALL   ymxr_pl0
.values:        lea     ymxr_bbase(pc),a1
                move.l  a2,d3
                sub.l   a1,d3
                move.w  d3,(a6)+                ; the descriptor
                move.l  a5,(a6)+                ; the instance
                move.w  d5,(a6)+                ; the page byte
                move.l  d0,d7                   ; the loop word
                bne.s   .loop
                move.w  KD_ONCEW(a2),(a6)+      ; a source that plays once
                bra.s   .last
.loop:          move.w  #LOOPW,(a6)+
.last:          moveq   #0,d3                   ; the model: the lookup
                move.b  FX_TARGET(a3),d3        ; instance, its first register
                st      FX_BLOOK(a3)            ; the target where it is one
                tst.w   KD_COLS(a2)             ; column
                bne.s   .wide
                move.b  d3,FX_BSEL(a3)
                movea.l a6,a1                   ; the last row's place, below
                tst.w   KD_LASTP(a2)
                beq.s   .sel1
                addq.l  #2,a6
.sel1:          move.w  d3,(a6)+                ; the register
                move.l  a4,FX_FIRST(a3)         ; its place at row 0, and its
                .if     YMXR_PCREL              ; loop cell, or 0 where the
                move.w  a4,d3                   ; source plays once, as the
                sub.w   a5,d3                   ; loop below has them
                sub.w   KD_PTR(a2),d3
                move.w  d3,(a6)+
                move.l  d7,d2
                beq.s   .loop1
                sub.w   a4,d2                   ; as far past the place at
                add.w   d3,d2                   ; row 0 as the cell is
.loop1:         move.w  d2,(a6)+
                .else
                move.l  a4,(a6)+
                move.l  d7,(a6)+
                .endif
                bra.s   .placed
.wide:          move.l  a6,-(sp)                ; the last row's place, below
                tst.w   KD_LASTP(a2)
                beq.s   .map
                addq.l  #2,a6
.map:           lsl.w   #3,d3
; The map, which ymxr_copylook aims at ymxr_wcopy while it runs
; (copy.S), as at ymxr_lwmap of the player without the ring.
ymxr_lwmap      equ     *
                lea     ymxr_wide-(14*8)(pc),a1
                adda.w  d3,a1                   ; the target's row of the map
                move.b  (a1),FX_BSEL(a3)        ; and its first register
                                                ; (SPEC.md 2.1)
.cols:          swap    d1                      ; the stride
                move.w  KD_COLS(a2),d4
                moveq   #0,d6                   ; four bytes a column
.col:           moveq   #0,d3
                move.b  (a1)+,d3
                move.w  d3,(a6)+                ; the register
                moveq   #0,d3                   ; the column, a stride a
                move.b  (a1)+,d3                ; column from column 0; a
                beq.s   .c0                     ; register under ymxr_wcopy
                mulu    d1,d3
.c0:            move.l  d7,d2                   ; its loop cell, or 0 where
                beq.s   .once                   ; the source plays once
                add.l   d3,d2
.once:          add.l   a4,d3                   ; its place at row 0, kept for
                move.l  d3,FX_FIRST(a3,d6.w)    ; the place's reset
                .if     YMXR_PCREL
                sub.w   a5,d3                   ; the displacements from the
                sub.w   KD_PTR(a2,d6.w),d3      ; column's read
                move.w  d3,(a6)+
                tst.l   d2
                beq.s   .pc
                sub.w   a5,d2
                sub.w   KD_PTR(a2,d6.w),d2
.pc:            move.w  d2,(a6)+
                .else
                move.l  d3,(a6)+
                move.l  d2,(a6)+
                .endif
                addq.w  #4,d6
                dbra    d4,.col
                swap    d1
                movea.l (sp)+,a1
.placed:        tst.w   KD_LASTP(a2)            ; counted: the last row's
                beq.s   .vec                    ; place, R - 1 past the first
                move.l  FX_FIRST(a3),d3         ; place at row 0
                .if     YMXR_PCREL
                sub.l   a5,d3
                sub.l   #TICK_PTR,d3
                .endif
                add.w   FX_ROWS+2(a3),d3
                subq.w  #1,d3
                move.w  d3,(a1)
.vec:           move.w  d1,(a6)+                ; the vector
                move.b  KD_SHAPE(a2),FX_SHAPE(a3)
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)           ; the cache, the record's
                bne.s   .armed
                .endif
                st      FX_LOK(a3)
                tst.l   d7                      ; a source that plays once:
                bne.s   .armed                  ; the head of its start for
                move.l  (sp),d2                 ; the model (emits.S, EMARK),
                cmp.b   #$E0,d2                 ; d2 the row's control byte,
                bcc.s   .head                   ; past an arming
                cmp.b   #MARK_ROW,FX_MARK(a3)   ; a start of the gap
                beq.s   .armed
                clr.b   FX_MARK(a3)
                bra.s   .armed
.head:          EHEAD   FX_FIRST(a3)
.armed:         movem.l (sp)+,d2/d6-d7/a1
                rts

; A square through a transformation (ymxr_lstart): the call of a writer
; and its values appended at a6, ymxr_ps0 where the row resets the place
; or the running source is one row, ymxr_psh after a square of the
; effect, and otherwise ymxr_ps and ymxr_elrow's values, whose R is 2,
; the row's parity; then the model, a handler of the identity. a5 the
; square, a4 its first row, a3 the record, d4 row 0's level, d0 row 1's,
; d3 their difference, d1 the vector and d2 the row's control byte. d5
; clobbered.
ymxr_elsquare:  btst    #5,d2
                bne.s   .zero
                move.b  FX_SHAPE(a3),d5
                .if     YMXR_DEFER
                bpl.s   .run                    ; a running square in bank 1:
                tst.w   FX_BBANK(a3)            ; ymxr_prow reads its row
                beq.s   .half
.run:
                .else
                bmi.s   .half
                .endif
                cmp.b   #1,d5
                beq.s   .zero
                ECALL   ymxr_ps
                bsr.w   ymxr_elrow              ; the row, read at play
                bra.s   .values
.half:          ECALL   ymxr_psh
                bra.s   .values
.zero:          ECALL   ymxr_ps0
.values:        sf      FX_BLOOK(a3)
                move.l  a5,(a6)+
                move.b  FX_TARGET(a3),(a6)+
                move.b  d3,(a6)+                ; the levels' difference
                move.b  d0,(a6)+                ; row 1's, the marker's
                move.b  d4,(a6)+                ; row 0's
                move.w  d1,(a6)+                ; the vector
                rts

; A source of one row through a transformation (ymxr_lstart): the call
; of ymxr_pone and its values appended at a6, and the model, a handler
; of the identity. a5 the handler, a3 the record, d0 the row's entry and
; d1 the vector.
ymxr_elone:     sf      FX_BLOOK(a3)
                ECALL   ymxr_pone
                move.l  a5,(a6)+
                move.b  FX_TARGET(a3),(a6)+
                move.b  d0,(a6)+
                move.w  d1,(a6)+
                rts

; The move of the running source of effect d6 from the handler a5, which
; a2 describes, to the handler a4 of the same shape, which a1 describes
; (lookup_remap.S, ymxr_remap): the call of ymxr_pmv and its values
; appended at a6, the two handlers, the offsets of the two descriptors
; from ymxr_bbase and the vector's word address. The handler
; of a target of a sync moves to a handler of shape 5, which the model
; then has (ymxr_bshapes). d0 and a2 clobbered.
ymxr_emove:     ECALL   ymxr_pmv
                move.l  a5,(a6)+
                move.l  a4,(a6)+
                pea     ymxr_bbase(pc)
                move.l  a2,d0
                sub.l   (sp),d0
                move.w  d0,(a6)+
                move.l  a1,d0
                sub.l   (sp)+,d0
                move.w  d0,(a6)+
                move.w  d6,d0
                lsl.w   #3,d0                   ; eight bytes a timer
                lea     ymxr_timers(pc),a2
                move.w  (a2,d0.w),(a6)+         ; the vector
                cmp.b   #SHAPE_SYNCED,FX_SHAPE(a3)
                bne.s   .moved
                move.b  #5,FX_SHAPE(a3)
.moved:         rts

; The place's reset on a handler of several columns with the lookup in
; (effect.S, _wrow), appended to the frame's code at a6, as the player
; without the ring makes it (start.S): the running handler out of the
; model (ymxr_brun), the offsets out of the descriptor of its kind, the
; lookup instance's or the identity's (ymxr_kindof), and in one window a
; place a column, out of the places at row 0 in the record, and a counted
; kind's last row's place. d3 the effect; d0 to d5, a3 and a5 clobbered.
ymxr_widereset: move.w  d3,d4
                mulu    #FX_SIZE,d4
                lea     WS_FX(a0),a3
                adda.w  d4,a3                   ; the effect's record
                cmp.b   #1,FX_SHAPE(a3)         ; a source of one row is at
                beq.s   .moves                  ; row 0 and moves no place
                move.w  d3,d5
                bsr.w   ymxr_brun               ; a5 the running handler
                bsr.w   ymxr_kindof             ; d0 the lookup kind, d1 the
                tst.b   FX_BLOOK(a3)            ; identity's
                bne.s   .kind
                move.w  d1,d0
.kind:          mulu    #KD_SIZE,d0
                move.l  a2,-(sp)
                lea     ymxr_kinds(pc),a2
                adda.w  d0,a2                   ; the descriptor
                ELOCK
                EHANDLER a5
                move.w  KD_COLS(a2),d4
                moveq   #0,d3                   ; four bytes a column
.col:           move.l  FX_FIRST(a3,d3.w),d0    ; the column's place at row 0
                move.w  KD_PTR(a2,d3.w),d1
                .if     YMXR_PCREL
                sub.l   a5,d0
                sub.w   d1,d0
                move.w  #$337C,(a6)+            ; move.w #place,d16(a1)
                move.w  d0,(a6)+
                .else
                move.w  #$237C,(a6)+            ; move.l #place,d16(a1)
                move.l  d0,(a6)+
                .endif
                move.w  d1,(a6)+
                addq.w  #4,d3
                dbra    d4,.col
                move.w  KD_LASTP(a2),d1         ; counted: the last row's
                beq.s   .reset                  ; place, R - 1 past the first
                move.l  FX_FIRST(a3),d0         ; place at row 0
                .if     YMXR_PCREL
                sub.l   a5,d0
                sub.l   #TICK_PTR,d0
                .endif
                add.w   FX_ROWS+2(a3),d0
                subq.w  #1,d0
                EW1     d0,0
                move.w  d1,-2(a6)               ; at the kind's offset
.reset:         EUNLOCK
                movea.l (sp)+,a2
.moves:         rts

; ---------------------------------------------------------------- copy

; Copy from frame (copy.S) at the advance. The routines below go in place
; of ymxr_csome, ymxr_copywide, ymxr_copystart and ymxr_cxon, which stay
; assembled in the buffered core, so the routines below leave the bytes
; from ymxr_ref to the handlers, and the lookup instances' padding, as
; they are (YMXR.S).
;
; The advance's frame values, a byte a register, R0 to R13: those the
; frames the advance wrote leave, which the play calls write into
; ymxr_fv (emits.S, EFV). Init writes ymxr_fv0 into them (ymxr_bring).
ymxr_afv:       dcb.b   14,0
                .even

; CPUT of the buffered player (columns.S): the frame value d4 of register
; d5 appended to the frame's code at a6 as move.b #value,d16(a4), into the
; immediate ymxr_cptr names, where the register's owner is an effect whose
; vector the frames aimed at its handler of copy from frame (copy.S,
; ymxr_cxon). Where the vector is elsewhere, the next aim writes the
; immediate first, and the write is left out. d5 and a5 clobbered.
ymxr_bcput:     move.l  d6,-(sp)
                lea     ymxr_cown(pc),a5
                move.b  (a5,d5.w),d6            ; the owner, the effect plus 1
                subq.b  #1,d6
                btst    d6,ymxr_xon(pc)
                beq.s   .out                    ; its vector elsewhere
                add.w   d5,d5
                add.w   d5,d5
                lea     ymxr_cptr(pc),a5
                move.l  (a5,d5.w),d6            ; the immediate
                lea     ymxr_bbase(pc),a5
                sub.l   a5,d6
                move.w  #$197C,(a6)+            ; move.b #value,d16(a4)
                move.w  d4,(a6)+
                move.w  d6,(a6)+
.out:           move.l  (sp)+,d6
                rts

; Each effect's read at the head of the paths of a row that sets a column
; of the effect, as ymxr_csome makes it (copy.S, CSOME), with the
; vector's write back to the handler the record names appended to the
; frame's code at a6, move.l #handler,vector.w. Init writes the effect's
; read at BCSOME_READ and a bsr.w over it (play.S, ymxr_copysites). With
; the deferred start the row reads the record as the player without the
; ring reads it (deferred.S, ymxr_pend): where FX_PENDING is 0, the
; model's switch has come or no start is armed, and where it is $FE the
; model does not predict the switch, so the effect's bit of WS_XPEND is
; cleared (ymxr_bcxon); a start the model has yet to switch keeps it.
                .macro  BCSOME  i,vector
                st      WS_CDIRTY(a0)
                .if     YMXR_DEFER&YMXR_MAP
                tst.b   WS_XPEND(a0)            ; every bit clear
                beq.s   .xp\~
                move.b  WS_FX+(\i*FX_SIZE)+FX_PENDING(a0),d2
                beq.s   .xc\~                   ; switched, or none armed
                addq.b  #2,d2                   ; $FE
                bne.s   .xp\~
.xc\~:          bclr    #\i,WS_XPEND(a0)
.xp\~:
                .endif
                btst    #\i,ymxr_xon(pc)
                beq.s   .k\~
                move.w  #$21FC,(a6)+            ; move.l #handler,vector.w
                move.l  4*\i+ymxr_xback(pc),(a6)+
                move.w  #\vector,(a6)+
                move.l  a2,-(sp)
                lea     ymxr_xon(pc),a2
                bclr    #\i,(a2)
                movea.l (sp)+,a2
.k\~:           move.b  $7FFF(a1),d2
                rts
                .endm
ymxr_bcsome:    BCSOME  3,$114
ymxr_bcsome2:   BCSOME  2,$120
                BCSOME  1,$110
                BCSOME  0,$134
BCSOME_SIZE     equ     ymxr_bcsome2-ymxr_bcsome
BCSOME_READ     equ     BCSOME_SIZE-6

; ymxr_copywide of the buffered player, which init aims each effect's
; call of ymxr_widestart at in a tune that copies from frame (copy.S,
; ymxr_copyinit): copy from frame's tag starts it below, and every other
; tag goes on to ymxr_widestart.
ymxr_bcopywide: cmp.l   #-7,d0
                beq.s   ymxr_bcopystart
                bra.w   ymxr_widestart
ymxr_bcfx:      dc.w    0,FX_SIZE,FX_SIZE*2,FX_SIZE*3   ; each record past
                                                        ; WS_FX
; One column's values of a start of copy from frame (ymxr_bcopystart),
; those of EWDATA (emits.S) where the loop cell is the place at row 0:
; the register the map names for the slot, then the place of the column
; of its number, a4 and FV_STRIDE bytes a column (ymxr_bc14), as the place
; and as the loop cell, and into the effect's record. a2 the target's row of the map, a5 the
; handler, a3 the record; d4 and d5 clobbered.
                .if     FV_STRIDE<>14
                .error  "ymxr_bcopystart reads a column each 14 bytes"
                .endif
                .macro  BCDATA  ptr,first,at
                move.b  \at(a2),d4              ; the register it selects
                move.w  d4,(a6)+
                moveq   #0,d5
                move.b  ymxr_bc14(pc,d4.w),d5   ; its column's offset
                add.l   a4,d5                   ; the place at row 0, kept for
                move.l  d5,\first(a3)           ; the place's reset
                .if     YMXR_PCREL
                sub.w   a5,d5
                sub.w   #\ptr,d5
                move.w  d5,(a6)+                ; the place and the loop cell
                move.w  d5,(a6)+
                .else
                move.l  d5,(a6)+
                move.l  d5,(a6)+
                .endif
                .endm
; This effect's handler of the kind of table a5, in the bank of an armed
; start. d4 clobbered.
                .macro  BCINST
                move.w  d6,d4
                add.w   d4,d4
                adda.w  (a5,d4.w),a5
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)
                beq.s   .bank\~
                adda.w  FX_ABANK-ARMOFF(a3),a5
.bank\~:
                .endif
                .endm

; A start of copy from frame on effect d4, as ymxr_copystart makes it: the
; call of ymxr_pw0 and its values appended to the frame's code at a6, the
; counted handler of the target's columns at row 0, each column's place
; and loop cell its register's frame value; and the record as
; ymxr_copystart writes it, with the model of the running handler, the
; identity's (FX_BLOOK) and its first register (FX_BSEL). The registers
; and the return are those of ymxr_widestart (start.S), and a2 is kept.
; An arming (deferred.S, ymxr_arm) writes the mirror and the handler in
; the bank FX_ABANK.
ymxr_bcopystart:
                movem.l d6/a2,-(sp)             ; the effect, and the slot
                move.w  d4,d6
                add.w   d4,d4
                lea     WS_FX(a0),a3
                adda.w  ymxr_bcfx(pc,d4.w),a3   ; the effect's record
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)
                beq.s   .rec
                lea     ARMOFF(a3),a3
                ECALL   ymxr_pw0a               ; the writer of an armed start
                bra.s   .called
.rec:
                .endif
                ECALL   ymxr_pw0
.called:        moveq   #1,d0
                move.l  d0,FX_ROWS(a3)          ; R, one row
                sf      FX_BLOOK(a3)
                lea     ymxr_fv(pc),a4          ; row 0 of the column of each
                moveq   #0,d5                   ; register, the loop cell
                move.b  FX_TARGET(a3),d5
                cmp.w   #14,d5
                bcc.s   .wide
; A target of one register: the counted handler at its frame value, the
; place, the loop cell and the last row's place, all one row.
                move.b  d5,FX_BSEL(a3)
                lea     ymxr_at_counted(pc),a5
                BCINST
                move.l  a5,(a6)+                ; the handler
                move.l  #(TICKC_CELL<<16)|((-BW_BLOCK)&$FFFF),(a6)+
                move.w  d5,(a6)+                ; the register
                move.w  d5,d4                   ; FV_STRIDE times it, 16
                lsl.w   #4,d5                   ; less 2 times it
                add.w   d4,d4
                sub.w   d4,d5
                adda.w  d5,a4                   ; its frame value
                move.l  a4,FX_FIRST(a3)
                move.l  a4,d5
                .if     YMXR_PCREL
                sub.w   a5,d5
                sub.w   #TICKC_PTR,d5
                move.w  d5,(a6)+                ; the place
                move.w  d5,(a6)+                ; and the loop cell
                .else
                move.l  d5,(a6)+
                move.l  d5,(a6)+
                .endif
                move.w  #LOOPW,(a6)+            ; the one row repeats
                move.w  #TICKC_LASTP,(a6)+
                move.w  d5,(a6)+                ; the last row's place
                move.b  #4,FX_SHAPE(a3)
                bra.w   .aimed
; A target of several registers: the counted handler of its columns, a
; column the register of the map at its frame value (copy.S, ymxr_wcopy).
.wide:          move.w  d5,d4
                lsl.w   #3,d4
                lea     ymxr_wcopy-(14*8)(pc),a2
                adda.w  d4,a2                   ; the target's row of the map
                move.b  (a2),FX_BSEL(a3)        ; and its first register
                cmp.b   #20,d5                  ; setEnvelope: two registers
                beq.w   .two
                cmp.b   #17,d5
                bcs.w   .two
                cmp.b   #21,d5
                bhi.w   .two
                lea     ymxr_at_countedthree(pc),a5 ; setVoice and setBuzzer
                BCINST
                move.l  a5,(a6)+
                move.l  #(TWCT_CELLS<<16)|((-3*BW_BLOCK)&$FFFF),(a6)+
                BCDATA  TWCT_PTR3,FX_FIRST3,4
                BCDATA  TWCT_PTR2,FX_FIRST2,2
                BCDATA  TWCT_PTR1,FX_FIRST,0
                move.w  #LOOPW,(a6)+
                move.w  #TWCT_LASTP,(a6)+
                .if     YMXR_PCREL
                move.w  #TWCT_PTR1,d4
                .endif
                move.b  #6,FX_SHAPE(a3)
                bra.s   .last
ymxr_bc14       equ     *                       ; 14 times 0 to 13
                dc.b    0,14,28,42,56,70,84,98,112,126,140,154,168,182
.two:           lea     ymxr_at_envelope(pc),a5 ; setTone, setNoise and
                BCINST                          ; setEnvelope
                move.l  a5,(a6)+
                move.l  #(TWC_CELLS<<16)|((-2*BW_BLOCK)&$FFFF),(a6)+
                BCDATA  TWC_PTR2,FX_FIRST2,2
                BCDATA  TWC_PTR1,FX_FIRST,0
                move.w  #LOOPW,(a6)+
                move.w  #TWC_LASTP,(a6)+
                .if     YMXR_PCREL
                move.w  #TWC_PTR1,d4
                .endif
                move.b  #5,FX_SHAPE(a3)
; The last row's place, one row: the first place's word, the
; displacement from the first place's read d4 under YMXR_PCREL.
.last:          move.l  FX_FIRST(a3),d5
                .if     YMXR_PCREL
                sub.l   a5,d5
                sub.w   d4,d5
                .endif
                move.w  d5,(a6)+
.aimed:
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)
                bne.s   .left
                tst.b   FX_DEFERS(a3)           ; the model follows the
                beq.s   .left                   ; start (ymxr_mlstart) from
                move.l  FX_FIRST(a3),FX_FROM(a3) ; its first column's place
.left:
                .endif
                lea     ymxr_timers(pc),a2
                lsl.w   #3,d6                   ; the effect's, eight bytes a
                move.w  (a2,d6.w),(a6)+         ; timer
                movem.l (sp)+,d6/a2
                moveq   #1,d0                   ; NZ: several columns' return
                rts

; ymxr_cxon of the buffered player, at the advance: the test of one effect
; a frame and the aim of its vector at its handler of copy from frame, as
; ymxr_cxon makes them (copy.S), with whether the timer counts out of the
; select in the effect's record under the select mask the claims set
; (sync.S, SBUSY), each column's value out of ymxr_afv, and the handler
; ymxr_xback keeps out of the model (ymxr_brun). Where the record has a
; start pending the aim is left out, as in ymxr_cxon: the model clears
; FX_PENDING at the switch it predicts, and $FE, a switch it does not
; predict, stays until a row reads the record (ymxr_mpf), after a tick may
; have switched the timer to another source. The player without the ring
; reads the records again in each frame where a record has FX_PENDING set,
; from the arming to the effect's first row after the switch, and the read
; starts the tests again and aims no effect in the frame (play.S,
; ymxr_cregs); WS_XPEND has a bit for each such effect (deferred.S,
; ymxr_arm and ymxr_pend; BCSOME), and the frames with a bit set do the
; same here. The writes of the handler's slots and of the vector are
; appended to the frame's code at a6: a slot's move.l #$RR00VV00,d16(a4) a
; column, then move.l #entry,vector.w. a0 the workspace; d3 and a2 kept;
; d0 to d2, d4, d5, a1 and a3 to a5 clobbered.
ymxr_bcxon:     move.b  ymxr_xnew(pc),d0        ; the effects to test
                bne.s   .some
                rts
.some:          lea     ymxr_xnew(pc),a5
                bclr    #7,(a5)                 ; set where the frame read
                beq.s   .test                   ; the records
                rts
.test:
                .if     YMXR_DEFER&YMXR_MAP
                tst.b   WS_XPEND(a0)            ; a start pending in the
                beq.s   .find0                  ; player without the ring:
                move.b  #$0F,(a5)               ; the four tested again
                rts
.find0:
                .endif
                movem.l d3/a2,-(sp)             ; the block's count, the slot
                moveq   #3,d4
.find:          btst    d4,d0
                dbne    d4,.find
                bclr    d4,(a5)
                move.b  ymxr_xon-ymxr_xnew(a5),d5   ; the effects aimed
                btst    d4,d5
                bne.w   .out
                btst    d4,WS_EFFECTS(a0)
                beq.w   .out
                move.w  d4,d1
                mulu    #FX_SIZE,d1
                lea     WS_FX(a0),a1
                adda.w  d1,a1                   ; the effect's record
                cmp.b   #MARK_RECUTS,FX_MARK(a1)
                bne.s   .sel
                movea.l a1,a3                   ; its recuts resolved
                bsr.w   ymxr_bres
.sel:           tst.b   FX_SELECT(a1)           ; the select, 0 where stopped
                beq.w   .out
                lea     ymxr_timers+6(pc),a3
                move.w  d4,d1
                lsl.w   #3,d1
                tst.b   (a3,d1.w)               ; the mask, 0 where the timer
                beq.w   .out                    ; is unclaimed
                cmp.b   #25,FX_TARGET(a1)       ; a target of a sync
                bcc.w   .out
                movea.l WS_TUNE(a0),a3          ; in a tune that syncs a
                tst.b   TF_SYNC(a3)             ; voice, a target of R6 to
                bpl.s   .tone                   ; R13 but the voices' (copy.S)
                move.b  FX_TARGET(a1),d0
                cmp.b   #6,d0
                bcs.w   .out
                cmp.b   #14,d0
                bcs.s   .tone
                cmp.b   #20,d0
                bcs.w   .out
.tone:
                .if     YMXR_DEFER
                tst.b   FX_PENDING(a1)          ; a start pending: its switch
                bne.w   .out                    ; to come, or $FE
                .endif
                tst.b   FX_RUN(a1)              ; the identity
                bne.w   .out
                moveq   #0,d1
                move.b  FX_SHAPE(a1),d1
                subq.w  #4,d1                   ; the counted shapes of one to
                bcs.w   .out                    ; three columns, columns less 1
                cmp.w   #3,d1
                bcc.w   .out
                lea     ymxr_fv(pc),a4
                lea     ymxr_cown(pc),a3
                lea     FX_FIRST(a1),a2         ; a column's place, a long each
                move.w  d1,d2
.chk:           move.l  (a2)+,d0
                sub.l   a4,d0                   ; among the frame values: copy
                cmp.l   #13*FV_STRIDE,d0        ; from frame
                bhi.w   .out
                move.b  1(a4,d0.w),d0           ; the register
                moveq   #0,d3
                move.b  (a3,d0.w),d3            ; its owner
                beq.s   .free
                subq.w  #1,d3
                cmp.w   d4,d3
                beq.s   .free
                btst    d3,d5                   ; aimed: the register's
                bne.w   .out                    ; immediate is that handler's
.free:          dbra    d2,.chk
                bset    d4,ymxr_xon-ymxr_xnew(a5)
                movea.l a1,a3                   ; the record's handler, kept
                move.w  d4,d5
                bsr.w   ymxr_brun
                lea     ymxr_xback(pc),a2
                move.w  d4,d0
                add.w   d0,d0
                add.w   d0,d0
                move.l  a5,(a2,d0.w)
                move.w  d4,d2
                mulu    #CX_SIZE,d2
                lea     ymxr_cx0(pc),a4
                adda.w  d2,a4                   ; the effect's handler
                moveq   #2,d3
                sub.w   d1,d3                   ; the slots before the first
                move.w  d3,d2                   ; column's
                lsl.w   #3,d2
                lea     (a4,d2.w),a5
                adda.w  #CX_W3,a5               ; the first column's slot
                lea     FX_FIRST(a3),a2
                lea     ymxr_cown(pc),a3
                moveq   #1,d5
                add.w   d4,d5                   ; the owner, the effect plus 1
.col:           movea.l (a2)+,a1                ; the column's frame value
                moveq   #0,d2
                move.b  1(a1),d2                ; the register
                move.w  #$297C,(a6)+            ; move.l #$RR00VV00,d16(a4)
                move.b  d2,(a6)+
                clr.b   (a6)+
                lea     ymxr_afv(pc),a1
                move.b  (a1,d2.w),(a6)+         ; the value
                clr.b   (a6)+
                lea     ymxr_bbase-2(pc),a1
                move.l  a5,d0
                sub.l   a1,d0
                move.w  d0,(a6)+                ; the slot's immediate
                move.b  d5,(a3,d2.w)
                add.w   d2,d2
                add.w   d2,d2
                lea     4(a5),a1
                move.l  a1,d0
                lea     ymxr_cptr(pc),a1
                move.l  d0,(a1,d2.w)            ; the register's immediate
                addq.l  #8,a5
                dbra    d1,.col
                .if     YMXR_PERF
                mulu    #CX_ESTEP,d3
                adda.w  d3,a4
                adda.w  #CX_E3,a4
                .else
                lsl.w   #3,d3
                adda.w  d3,a4
                adda.w  #CX_W3,a4
                .endif
                move.w  #$21FC,(a6)+            ; move.l #entry,vector.w
                move.l  a4,(a6)+
                lea     ymxr_timers(pc),a3
                lsl.w   #3,d4
                move.w  (a3,d4.w),(a6)+         ; the timer's vector
.out:           movem.l (sp)+,d3/a2
                rts
                .endif

; The immediates init writes: an immediate's offset from the core's
; first byte, then the header's field it addresses, or -1 for the ring's
; first byte.
ymxr_bsites:    dc.w    ymxr_bsy1+2-ymxr_base,12
                dc.w    ymxr_bsy2+2-ymxr_base,12
                dc.w    ymxr_bsy3+2-ymxr_base,12
                dc.w    ymxr_bsy4+2-ymxr_base,12
                dc.w    ymxr_bsy5+2-ymxr_base,12
                dc.w    ymxr_bri1+2-ymxr_base,8
                dc.w    ymxr_bri3+2-ymxr_base,8
                dc.w    ymxr_bri4+4-ymxr_base,8
                dc.w    ymxr_bri5+2-ymxr_base,8
                dc.w    ymxr_bwi1+2-ymxr_base,10
                dc.w    ymxr_bwi2+4-ymxr_base,10
                dc.w    ymxr_bwi3+2-ymxr_base,10
                dc.w    ymxr_bwi4+2-ymxr_base,10
                dc.w    ymxr_bfr1+2-ymxr_base,-1
                dc.w    ymxr_bfr2+2-ymxr_base,-1
                dc.w    0
