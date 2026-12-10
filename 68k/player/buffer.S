; buffer.S - the buffered player's play call (BINARIES.md 2.12), which
; executes one slot of the ring the advance (play.S, YMXR_advance) wrote,
; the routines a slot's code calls, and init's set-up of the ring.
;
; A slot is the address of its register block, the index of the slot
; after it, the block, and the 68000 code of the frame's other writes.
; The play call runs the code with a0 the workspace, a3 the slot, a4 the
; core's first byte, which the code addresses the handlers from, and a5
; the address the code's last instruction, jmp (a5), returns to; a
; routine the code calls keeps a0 and a3 to a5. Then it writes the block
; to the chip, as the player without the ring writes the register steps,
; and moves the read index to the slot after it.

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
                move.b  PERF_BEAM.w,d0          ; before a tick can paint
                move.w  #PERF_SYNC,d1           ; over it; then the wait for
.beam:          cmp.b   PERF_BEAM.w,d0          ; the display
                dbne    d1,.beam
                move.w  #PERF_FRAME,PERF_COLOUR.w
                .endif
ymxr_bri3:      move.w  ($12345678).l,d0        ; the read index
ymxr_bwi4:      cmp.w   ($12345678).l,d0        ; the write index
                beq.s   ymxr_bempty
ymxr_bframe:
ymxr_bfr2:      lea     ($12345678).l,a3        ; the ring's first byte
                adda.w  d0,a3                   ; the slot
                lea     ymxr_base(pc),a4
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
ymxr_breturn:
                .if     YMXR_PERF
                move.w  #PERF_BAR,PERF_COLOUR.w ; the timers' bar, burnt
                lea     ymxr_perf_acc(pc),a0    ; after the writes this call
                move.w  (a0),d0                 ; makes
                clr.w   (a0)
.bar:           dbra    d0,.bar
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

; The end of a writer: the vector, at the word address after the values,
; aimed at the handler a1, the level back, and the return past the
; values.
                .macro  PAIM
                move.l  a1,d0
                movea.w (a2)+,a1
                move.l  d0,(a1)
                move.w  (sp)+,sr
                jmp     (a2)
                .endm

; The writers of a start (effect.S), which a frame's code calls with the
; start's values after the call. A writer pops the address of the
; values, opens the start's window, writes the values into the handler,
; aims the vector at it and puts the level back. The general handler's,
; a square's and the several columns' writers have two entries: the
; first reads the row the place is at (ymxr_prow), and the second, with
; a 0 after its name, writes the source from row 0. d0, d1, d3 to d5,
; a1 and a2 clobbered.

; The general handler: the handler's address, its register in a word's
; low byte, its place at row 0, its loop word, its loop cell and the
; vector's word address. \row is 1 where the row d3 is added to the
; place.
                .macro  PTICK   row
                movea.l (a2)+,a1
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
                PAIM
                .endm
ymxr_pt:        movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                bsr.w   ymxr_prow
                PTICK   1
ymxr_pt0:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                PTICK   0

; A square: the handler's address, its register and the two rows'
; difference, a byte each, the marker and the first row, a byte each,
; of which an odd row selects the marker, and the vector's word address.
ymxr_ps:        movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                bsr.w   ymxr_prow
                movea.l (a2)+,a1
                move.b  (a2)+,SQ_SEL(a1)
                move.b  (a2)+,SQ_MASK(a1)
                btst    #0,d3
                beq.s   .first
                move.b  (a2),SQ_VAL(a1)
                addq.l  #2,a2
                PAIM
.first:         move.b  1(a2),SQ_VAL(a1)
                addq.l  #2,a2
                PAIM
ymxr_ps0:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                movea.l (a2)+,a1
                move.b  (a2)+,SQ_SEL(a1)
                move.b  (a2)+,SQ_MASK(a1)
                move.b  1(a2),SQ_VAL(a1)
                addq.l  #2,a2
                PAIM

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

; The handler of one row: the handler's address, its register and the
; row, a byte each, and the vector's word address.
ymxr_pone:      movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                movea.l (a2)+,a1
                move.b  (a2)+,ONE_SEL(a1)
                move.b  (a2)+,ONE_VAL(a1)
                PAIM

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
; kind's descriptor (lookup_kinds.S, ymxr_kinds) from the core's first
; byte, which a4 has; the instance's address; its page byte in a word's
; low byte; the loop word; the last row's place where the kind counts;
; each column's register in a word's low byte, its place at row 0 and its
; loop cell, in the descriptor's order of the columns; and the vector's
; word address. The descriptor's offsets place each value in the
; instance, so one writer covers the ten kinds, whose columns are
; irregular distances apart. \row is 1 where the row d2 is added to each
; place. The last row's place is R - 1 past the first place at row 0 at
; any row.
                .macro  PLOOK   row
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
                PAIM
                .endm
ymxr_pl:        movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                bsr.w   ymxr_prow
                move.l  d3,d2                   ; the row
                PLOOK   1
ymxr_pl0:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                PLOOK   0

; The move of a running source between the identity's handler and a
; lookup instance (lookup_remap.S, ymxr_remap), which reads the
; registers, the loop cells and the places a tick moves, so it runs at
; play: ymxr_move, with the running handler, the handler it moves to,
; the offsets of their descriptors from the core's first byte and the
; vector's word address after the call. d0 to d5, a1 and a2 clobbered.
ymxr_pmv:       movea.l (sp)+,a2
                movem.l d7/a4-a6,-(sp)
                movea.l a4,a1                   ; the core's first byte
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

; The remap of a square (lookup_remap.S, ymxr_remap): the mask and the
; level of the row the square is at, which bit 7 of its immediate marks,
; at level 7. The values: the square's address, the mask and row 1's
; level, a byte each, and row 0's level in a word's low byte. d0, a1 and
; a2 clobbered.
ymxr_psq:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                movea.l (a2)+,a1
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
                .endif

; The control register Timers C and D share, at level 7: the bits of
; the other timer kept and the select or'ed in. The values: the mask of
; the bits kept and the select, a byte each.
ymxr_pcd:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                move.b  $FFFFFA1D.w,d0
                and.b   (a2)+,d0
                or.b    (a2)+,d0
                move.b  d0,$FFFFFA1D.w
                move.w  (sp)+,sr
                jmp     (a2)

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
; play and ymxr_erow's values, d4 the effect and d1 R. d3 and d5
; clobbered.
ymxr_eat:       btst    #5,d2
                bne.s   .zero
                move.b  FX_SHAPE(a3),d3
                cmp.b   #1,d3
                beq.s   .zero
                ECALL   ymxr_pw
                move.w  d4,d5
                bra.s   ymxr_erow
.zero:          ECALL   ymxr_pw0
                rts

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
; call of its writer and the values after it, appended at a6: the entry
; that reads the row at play and ymxr_erow's values where the row keeps
; the place (bit 5 of d2 at 0) after a source of several rows, and the
; entry at row 0 otherwise; then the handler, its register out of the
; effect's record a3, its place at row 0, its loop word, its loop cell
; d0, and the vector in d4's low word, the effect in its high word. A
; place and a cell of a core reading a row through the program counter
; are their displacements from the place's operand. d1, d3 and d5
; clobbered.
ymxr_etick:     btst    #5,d2
                bne.s   .zero
                move.b  FX_SHAPE(a3),d3
                cmp.b   #1,d3
                beq.s   .zero
                ECALL   ymxr_pt
                move.l  DT_ROWS-DT_PAYLOAD(a4),d1
                move.l  d4,d5
                swap    d5
                bsr.w   ymxr_erow
                bra.s   .values
.zero:          ECALL   ymxr_pt0
.values:
                .if     YMXR_MAP
                move.b  FX_TARGET(a3),FX_BSEL(a3)   ; the model: the
                sf      FX_BLOOK(a3)            ; identity's handler
                .endif
                move.l  a5,(a6)+
                move.b  FX_TARGET(a3),d1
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
; A source that plays once: its start for the model in the next advance
; (ymxr_mfol), the row's control byte and the vector's low byte.
                move.b  d2,FX_MARK(a3)
                move.b  d4,WS_LEFT(a0)
                move.w  #TICK_ONCEW,(a6)+
                .if     YMXR_PCREL
                move.w  d0,(a6)+
                .else
                move.l  d0,(a6)+
                .endif
                move.w  d4,(a6)+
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
                move.w  d4,(a6)+
                rts

; A start of a square a5 at the source a4, the call of its writer and
; the values after it, as ymxr_etick's, with R 2, the row's parity: the
; handler, its register, the two rows' difference, the marker and the
; first row, and the vector in d4's low word. d0, d1, d3 and d5
; clobbered.
ymxr_esquare:   btst    #5,d2
                bne.s   .zero
                move.b  FX_SHAPE(a3),d3
                cmp.b   #1,d3
                beq.s   .zero
                ECALL   ymxr_ps
                moveq   #2,d1
                move.l  d4,d5
                swap    d5
                bsr.w   ymxr_erow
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

; The aim of the handler of one row a5 at the source a4: the call of its
; writer and the values after it, its register d1 and the row, and the
; vector at d4.
ymxr_eone:      ECALL   ymxr_pone
                move.l  a5,(a6)+
                move.b  d1,(a6)+
                move.b  (a4),(a6)+
                move.w  d4,(a6)+
                rts

                .if     YMXR_MAP
; The running handler of effect d5 out of the model in its record a3,
; into a5, which the advance reads in place of the vector: where
; FX_BLOOK is set and the shape steps a place, the lookup instance of the
; kind ymxr_kindof reads out of the shape and FX_BSEL; otherwise the
; effect's handler of the shape (ymxr_bshapes). d3 and d5 clobbered.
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
                rts
.look:          movem.l d0-d1,-(sp)
                bsr.w   ymxr_kindof             ; d0 the lookup kind
                mulu    #KD_SIZE,d0
                lea     ymxr_kinds(pc),a5
                adda.w  d0,a5                   ; its descriptor
                move.w  KD_AT(a5,d5.w),d3       ; the effect's instance
                lea     ymxr_tick0(pc),a5
                adda.w  d3,a5
                movem.l (sp)+,d0-d1
                rts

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
; byte and d5 the page byte. d3 clobbered, and by ymxr_elkind d4.
ymxr_elk:       btst    #5,d2
                bne.s   .zero
                cmp.b   #1,FX_SHAPE(a3)
                beq.s   .zero
                ECALL   ymxr_pk
                bsr.w   ymxr_elrow              ; the row, read at play
                bra.s   .values
.zero:          ECALL   ymxr_pk0
.values:        move.b  FX_TARGET(a3),FX_BSEL(a3)
                st      FX_BLOOK(a3)
                move.l  a5,(a6)+
                move.w  d5,(a6)+                ; the page byte
                move.b  FX_TARGET(a3),d3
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
                move.b  d2,FX_MARK(a3)          ; the model, as ymxr_etick
                move.b  d1,WS_LEFT(a0)          ; marks it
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
                btst    #5,d2
                bne.s   .zero
                cmp.b   #1,FX_SHAPE(a3)
                beq.s   .zero
                ECALL   ymxr_pl
                bsr.w   ymxr_elrow              ; the row, read at play
                bra.s   .values
.zero:          ECALL   ymxr_pl0
.values:        pea     ymxr_base(pc)
                move.l  a2,d3
                sub.l   (sp)+,d3
                move.w  d3,(a6)+                ; the descriptor
                move.l  a5,(a6)+                ; the instance
                move.w  d5,(a6)+                ; the page byte
                move.l  d0,d7                   ; the loop word
                bne.s   .loop
                move.b  d2,FX_MARK(a3)          ; the model, as ymxr_etick
                move.b  d1,WS_LEFT(a0)          ; marks it
                move.w  KD_ONCEW(a2),(a6)+
                bra.s   .last
.loop:          move.w  #LOOPW,(a6)+
.last:          move.l  a6,-(sp)                ; the last row's place, below
                tst.w   KD_LASTP(a2)
                beq.s   .map
                addq.l  #2,a6
.map:           moveq   #0,d3                   ; the model: the lookup
                move.b  FX_TARGET(a3),d3        ; instance, its first register
                move.b  d3,FX_BSEL(a3)          ; the target where it is one
                st      FX_BLOOK(a3)            ; column
                tst.w   KD_COLS(a2)
                bne.s   .wide
                lsl.w   #8,d3                   ; one column: the target at
                move.w  d3,-(sp)                ; column 0, as a row of the
                movea.l sp,a1                   ; map has it
                bra.s   .cols
.wide:          lsl.w   #3,d3
; The map, which ymxr_copylook aims at ymxr_wcopy while it runs
; (copy.S), as at ymxr_lwmap of the player without the ring.
ymxr_lwmap      equ     *
                lea     ymxr_wide-(14*8)(pc),a1
                adda.w  d3,a1                   ; the target's row of the map
                move.b  (a1),FX_BSEL(a3)        ; and its first register
                subq.l  #2,sp                   ; (SPEC.md 2.1)
.cols:          swap    d1                      ; the stride
                move.w  KD_COLS(a2),d4
                moveq   #0,d6                   ; four bytes a column
.col:           moveq   #0,d3
                move.b  (a1)+,d3
                move.w  d3,(a6)+                ; the register
                moveq   #0,d3                   ; the column, 0 to 2, from
                move.b  (a1)+,d2                ; column 0: a stride a column
                beq.s   .first
                move.w  d1,d3
                subq.b  #1,d2
                beq.s   .first
                add.l   d3,d3
.first:         move.l  d7,d2                   ; its loop cell, or 0 where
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
                addq.l  #2,sp
                movea.l (sp)+,a1
                tst.w   KD_LASTP(a2)            ; counted: the last row's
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
                st      FX_LOK(a3)
                movem.l (sp)+,d2/d6-d7/a1
                rts

; A square through a transformation (ymxr_lstart): the call of a writer
; and its values appended at a6, ymxr_ps0 where the row resets the place
; or the running source is one row, and otherwise ymxr_ps and
; ymxr_elrow's values, whose R is 2, the row's parity; then the model, a
; handler of the identity. a5 the square, a4 its first row, a3 the
; record, d4 row 0's level, d0 row 1's, d3 their difference, d1 the
; vector and d2 the row's control byte.
ymxr_elsquare:  btst    #5,d2
                bne.s   .zero
                cmp.b   #1,FX_SHAPE(a3)
                beq.s   .zero
                ECALL   ymxr_ps
                bsr.w   ymxr_elrow              ; the row, read at play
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
; from the core's first byte and the vector's word address. The handler
; of a target of a sync moves to a handler of shape 5, which the model
; then has (ymxr_bshapes). d0 and a2 clobbered.
ymxr_emove:     ECALL   ymxr_pmv
                move.l  a5,(a6)+
                move.l  a4,(a6)+
                pea     ymxr_base(pc)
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
                beq.w   .moves                  ; row 0 and moves no place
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
                .endif

; The ring at init, a3 the host's header, or 0 for the ring of two slots
; in the workspace, a6 the workspace: the indices and busy 0; in each
; slot its register block's address, the word 56, a count of 0 and the
; index of the slot after it; the claims the frames leave as init leaves
; them; with the lookup each record's effect (FX_BFX); and the addresses
; of the header and the ring written into the immediates of the play call
; and the advance. d0 -1 for a ring of fewer than two slots, and 0
; otherwise. d0 to d2 and a1 to a4 clobbered.
ymxr_bring:     move.l  a3,d0
                bne.s   .host
                lea     WS_BUF+BF_HEAD(a6),a3
                lea     WS_BUF+BF_RING(a6),a2
                move.l  a2,(a3)
                move.l  #2*FRAME_MAX,4(a3)
                clr.l   16(a3)                  ; L0
                clr.l   20(a3)
.host:          clr.l   8(a3)                   ; the indices
                clr.l   12(a3)                  ; busy
                move.l  4(a3),d0                ; the slots, of a ring within
                cmp.l   #32766,d0               ; 32,766 bytes, the reach of a
                bls.s   .fits                   ; word's index
                move.l  #32766,d0
.fits:          divu    #FRAME_MAX,d0
                cmp.w   #2,d0
                bcs.s   .small
                move.w  d0,d2
                movea.l (a3),a2
                moveq   #0,d1
.slot:          lea     BS_MARK(a2),a4
                move.l  a4,BS_BLOCK(a2)
                move.w  #56,(a4)
                add.w   #FRAME_MAX,d1
                subq.w  #1,d2
                bne.s   .on
                moveq   #0,d1                   ; the last slot's next is the
.on:            move.w  d1,BS_NEXT(a2)          ; first
                clr.w   BS_COUNT(a2)
                lea     FRAME_MAX(a2),a2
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
.sited:         bsr.w   ymxr_minit
                moveq   #0,d0
                rts
.small:         moveq   #-1,d0
                rts

; The immediates init writes: an immediate's offset from the core's
; first byte, then the header's field it addresses, or -1 for the ring's
; first byte.
ymxr_bsites:    dc.w    ymxr_bsy1+2-ymxr_base,12
                dc.w    ymxr_bsy2+2-ymxr_base,12
                dc.w    ymxr_bsy3+2-ymxr_base,12
                dc.w    ymxr_bsy4+2-ymxr_base,12
                dc.w    ymxr_bsy5+2-ymxr_base,12
                dc.w    ymxr_bri1+2-ymxr_base,8
                dc.w    ymxr_bri2+2-ymxr_base,8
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

; ---------------------------------------------------------------- the model

; The model of the timers' ticks (#473), a pass at the head of the advance
; where its count in WS_LEFT reaches 0 or more (play.S): in the frame of
; the next event, and in the frame after a start of a source that plays
; once, whose emitter writes the row's control byte at FX_MARK and a byte
; of 0 to 127 over the high byte of WS_LEFT. The low 24 bits of WS_LEFT
; are minus the frames from the frame being prepared to the frame of the
; next event. Init writes the call of the pass (ymxr_mpatch): following
; (ymxr_mfol) where it tracks no effect, and tracking's pass (ymxr_model)
; otherwise. a0 the workspace; d0 to d5, a1 and a2 clobbered, registers
; the advance sets after the pass.
;
; Following counts frames: frame 0 is the subtune's first, n the frame
; being prepared, and WS_NEXT the frame of the next event, n where the
; count is 0. A start in frame n - 1 whose row resets the timer and the
; place (bits 7, 6 and 5) is followed from it: FX_T is T, the prescaler
; times the count; FX_FSTOP the row that stops the timer (ymxr_mrows),
; whose tick is D = (FX_FSTOP + 1) T past the start's play call; FX_FHALT
; the first frame whose play call comes after that tick, n + q with q D
; over L rounded down (ymxr_mfq); FX_FROM the source's first row. A start
; with bit 6 or bit 5 clear is left to a later pass. The select in the
; record is 0 from frame FX_FHALT on. A start of another source, which
; writes FX_FIRST, ends the following. Then the next event: the earliest
; FX_FHALT, 65,535 frames on at most. D is a long: the pass assumes a
; halt within 2^32 MFP cycles of the start, 1,747 seconds. The pass
; returns to the advance.
ymxr_mfol:      move.l  WS_LEFT(a0),d0          ; n, r frames before the
                neg.l   d0                      ; frame of the next event
                and.l   #$FFFFFF,d0
                move.l  WS_NEXT(a0),d2
                sub.l   d0,d2
                moveq   #-1,d4                  ; the earliest halt: none yet
                lea     WS_FX(a0),a2
                moveq   #3,d5
.fx:            move.b  FX_MARK(a2),d0
                beq.w   .next                   ; not followed
                bpl.w   .on                     ; followed
                clr.b   FX_MARK(a2)             ; a start in frame n - 1,
                not.b   d0                      ; followed where it sets bits
                and.b   #$60,d0                 ; 6 and 5
                bne.w   .next
                moveq   #7,d0
                and.b   FX_SELECT(a2),d0
                beq.w   .next                   ; the timer stopped
                movea.l FX_FIRST(a2),a1         ; the row that stops it:
                tst.b   FX_SHAPE(a2)            ; R - 1, R in the header of
                bne.s   .rows                   ; the general handler's
                move.l  DT_ROWS-DT_PAYLOAD(a1),d3   ; source
                bra.s   .last
.rows:          move.l  FX_ROWS(a2),d3
.last:          subq.l  #1,d3
                tst.b   WS_EARLY(a0)
                beq.s   .stop
                bsr.w   ymxr_mrows              ; or a marker before it
.stop:          move.l  d3,FX_FSTOP(a2)
                add.w   d0,d0
                lea     ymxr_mpre-2(pc),a1
                move.w  (a1,d0.w),d1            ; the prescaler
                moveq   #0,d0
                move.b  FX_COUNT(a2),d0         ; the count, 0 for 256
                bne.s   .count
                move.w  #256,d0
.count:         mulu    d0,d1                   ; T
                move.w  d1,FX_T(a2)
                addq.l  #1,d3                   ; D = (FX_FSTOP + 1) T, the
                move.l  d3,d0                   ; tick of that row from the
                swap    d0                      ; start's play call
                tst.w   d0
                beq.s   .word
                mulu    d1,d0
                swap    d0
                clr.w   d0
                mulu    d1,d3
                add.l   d0,d3
                bra.s   .tq
.word:          mulu    d1,d3
.tq:            moveq   #0,d0                   ; q, D over L rounded down: a
                move.w  WS_LW(a0),d0            ; whole L below 65,536
                beq.s   .slow                   ; divides D
                cmp.l   d0,d3
                bcs.s   .now                    ; D below L
                move.l  d3,d1
                divu    d0,d1
                bvs.s   .mfq
                moveq   #0,d3
                move.w  d1,d3
                bra.s   .later
.slow:          cmp.l   WS_L(a0),d3
                bcs.s   .now                    ; D below L
.mfq:           bsr.w   ymxr_mfq                ; and otherwise ymxr_mfq
                tst.l   d3
                beq.s   .now
.later:         move.l  FX_FIRST(a2),FX_FROM(a2)
                move.l  d3,d0
                add.l   d2,d3
                move.l  d3,FX_FHALT(a2)
                move.b  #1,FX_MARK(a2)
                bra.s   .least
.now:           move.l  FX_FIRST(a2),FX_FROM(a2)    ; the halt in frame n
                move.l  d2,FX_FHALT(a2)
                clr.b   FX_SELECT(a2)
                bra.s   .next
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
.halt:          clr.b   FX_SELECT(a2)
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

; q, d3.l in D and out q, for D of L or more (ymxr_mfol): D over L rounded
; down, the frames from frame n's play call to the first play call after
; a tick D cycles past frame n - 1's. A whole L below 65,536, d0.l,
; divides in two steps, D's high word and then the remainder and D's low
; word. Otherwise, d0.l 0, q0, D over L + 1 rounded down, D and the
; divisor halved until the divisor is a word and the divisor rounded up,
; is at most q, and q is the last m from q0 up whose m L, in 1/65,536 of
; a cycle, is at most D. There a D of 2^31 or more or a q0 of 65,535 or
; more, a halt 873 seconds or 65,535 frames past the start at the least,
; is $7FFF0000 frames, and the select keeps its value. d0, d1 and a1
; clobbered.
ymxr_mfq:       tst.w   d0
                beq.s   .slow
                move.l  d3,d1                   ; D's high word over L, then
                clr.w   d1                      ; the remainder and D's low
                swap    d1                      ; word
                divu    d0,d1
                movea.w d1,a1
                move.w  d3,d1
                divu    d0,d1
                move.w  a1,d3
                swap    d3
                move.w  d1,d3
                rts
.slow:          tst.l   d3
                bmi.s   .far
                movea.l d3,a1                   ; D
                move.l  WS_L(a0),d0
                addq.l  #1,d0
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
                bsr.w   ymxr_mtimes             ; its fraction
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

; The pass of tracking, in a subtune where init tracks an effect from row
; to row (FX_TRK, ymxr_mscan): every effect that starts a source that
; plays once is tracked, and the pass of a mark alone returns with the
; count kept. Times are longs of MFP cycles, each with a word of 1/65,536
; of a cycle: frame 0's play call at 0, and a frame WS_L long. WS_NEXT is
; the time of the play call of the frame of the next event. The frame
; code reads each row on a tracked effect into the record as it reads the
; row (ymxr_msome, ymxr_mcount). A counting source that plays once halts
; in the frame whose play call comes after FX_END: in the next row on the
; effect that reads the record (ymxr_mhalt) where WS_SKIP is set, and
; otherwise in the pass of that frame. Then the next event (ymxr_marm).
ymxr_model:     move.l  WS_LEFT(a0),d0          ; the frames to the frame of
                and.l   #$FFFFFF,d0             ; WS_NEXT, 0 there
                bne.s   ymxr_mcheap             ; a mark alone
                moveq   #-1,d4                  ; the earliest halt: none yet
                lea     WS_FX(a0),a2
                moveq   #3,d5
.fx:            tst.b   FX_TRK(a2)
                beq.s   .next                   ; not tracked
; A tracked effect: the row that stops the source a row of the frame before
; started (FX_RP, ymxr_mend0), then the halt of a counting source that
; plays once where FX_END is before this frame's play call, at the row
; that stops it, which a select reads again.
.track:         sf      FX_MARK(a2)             ; a start's mark: the row
                tst.b   FX_RP(a2)               ; has the start too
                beq.s   .counts
                sf      FX_RP(a2)               ; S out of the start's handler
                bsr.w   ymxr_mend0
.counts:        tst.b   WS_SKIP(a0)             ; the halt left to the next
                bne.w   .next                   ; row on the effect
                cmp.b   #1,FX_ST(a2)
                bne.s   .next
                move.w  FX_R(a2),d0             ; 0 before the first start
                cmp.w   FX_RR(a2),d0
                bne.s   .next                   ; the source repeats
                move.l  FX_END(a2),d0
                sub.l   WS_NEXT(a0),d0
                bmi.s   .stops
                bne.w   .least
                move.w  WS_NF(a0),d1
                cmp.w   FX_TF(a2),d1
                bls.w   .least
.stops:         move.b  #2,FX_ST(a2)
                move.w  FX_LEFT(a2),FX_P(a2)
                clr.w   FX_LEFT(a2)
                clr.b   FX_SELECT(a2)
                bra.s   .next
.least:         cmp.l   d4,d0                   ; the earliest
                bcc.s   .next
                move.l  d0,d4
.next:          lea     FX_SIZE(a2),a2
                dbra    d5,.fx
                bra.w   ymxr_marm
ymxr_mcheap:    st      WS_LEFT(a0)             ; the count kept
                rts

; The prescaler of each select, 1 to 7.
ymxr_mpre:      dc.w    4,10,16,50,64,100,200

; The row whose tick stops the timer of the source the record a2 starts
; at row 0, where WS_EARLY is set (ymxr_mfol), d3.l R - 1 on entry, a1
; FX_FIRST, and on return the row: R - 1 for a counted source; and
; otherwise the first row whose marker is set, in the column the handler
; writes last, FX_FSTOP where the following before is of this source
; (SPEC.md 3.2.2). d0.w kept; d1 and a1 clobbered.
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
                tst.w   FX_T(a2)
                beq.s   .scan                   ; no following before
                move.l  FX_FSTOP(a2),d3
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

; The next event, WS_NEXT and WS_NF the play call of the frame being
; prepared, d4 the cycles from there to the earliest halt, or -1 for
; none: r frames on, the least r whose frames pass the halt, 65,535 at
; most. Where a frame has a fraction of a cycle, or is 65,536 cycles or
; more, r is that or less, and a pass that finds no halt sets the event
; again. d0 to d4 clobbered.
;
; A frame of a whole number of cycles below 65,536, as at 50 and 60 Hz,
; leaves every time a whole number too: D = qL + m, r = q + 1, and the
; next event's play call is D - m + L past WS_NEXT, and 65,535 frames
; are (L << 16) - L.
ymxr_marm:      move.l  WS_L(a0),d1
                tst.w   WS_LF(a0)
                bne.s   .slow
                cmp.l   #$FFFF,d1
                bhi.s   .slow
                moveq   #-1,d0
                cmp.l   d0,d4
                beq.s   .wfar
                move.l  d4,d0
                divu    d1,d0
                bvs.s   .wfar
                cmp.w   #-1,d0
                beq.s   .wfar                   ; q 65,535
                moveq   #0,d2
                swap    d0
                move.w  d0,d2                   ; m
                sub.l   d2,d4
                add.l   d1,d4
                add.l   d4,WS_NEXT(a0)
                swap    d0
                moveq   #0,d1
                move.w  d0,d1
                not.l   d1                      ; -(q + 1)
                move.l  d1,WS_LEFT(a0)
                rts
.wfar:          move.l  d1,d2
                swap    d2
                clr.w   d2
                sub.l   d1,d2
                add.l   d2,WS_NEXT(a0)
                move.l  #-65535,WS_LEFT(a0)
                rts
.slow:          moveq   #-1,d0
                cmp.l   d0,d4
                beq.s   .far
                tst.w   WS_LF(a0)               ; the divisor: L, or L + 1
                beq.s   .word                   ; past a time one cycle
                addq.l  #1,d1                   ; earlier where L has a
                subq.l  #1,d4                   ; fraction
                bcs.s   .one
.word:          cmp.l   #$FFFF,d1               ; a divisor of a word: both
                bls.s   .div                    ; halved and the divisor
                lsr.l   #1,d4                   ; rounded up
                addq.l  #1,d1
                lsr.l   #1,d1
                bra.s   .word
.div:           divu    d1,d4
                bvs.s   .far
                moveq   #0,d0
                move.w  d4,d0
                addq.l  #1,d0
                cmp.l   #65535,d0
                bls.s   .arm
.far:           move.l  #65535,d0
                bra.s   .arm
.one:           moveq   #1,d0
.arm:           move.l  d0,-(sp)
                bsr.w   ymxr_mtimes             ; WS_NEXT r frames on
                add.w   d2,WS_NF(a0)
                move.l  WS_NEXT(a0),d2
                addx.l  d1,d2
                move.l  d2,WS_NEXT(a0)
                move.l  (sp)+,d0
                neg.l   d0
                move.l  d0,WS_LEFT(a0)
                rts

; r frames, d0.l r below 65,536: d1.l the cycles and d2.w the fraction.
; d3 clobbered.
ymxr_mtimes:    moveq   #0,d2
                move.w  WS_LF(a0),d2
                move.l  WS_L(a0),d1
                swap    d1
                tst.w   d1
                bne.s   .long
                swap    d1
                mulu    d0,d1                   ; r times L, a word
                tst.w   d2
                bne.s   .fraction
                rts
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

; The model at init (ymxr_bring), a6 and a0 the workspace and a3 the
; ring's header: a frame's length L in cycles and 1/65,536 of a cycle, the
; header's at 16 and 20 (#473, decision 11), or where both are 0 L0,
; MFP_CLOCK over the tune's rate; the path of the timers' halts
; (ymxr_mpath); WS_EARLY set where a source that plays once has a marker
; before its last row, in the column the handler writes last; and the
; next event 65,535 frames past frame 0, the count one more for frame 0's
; advance. d0 to d2 and a1 to a4 clobbered.
ymxr_minit:     movem.l d3-d4,-(sp)
                move.l  16(a3),WS_L(a0)         ; the host's frame length
                move.w  20(a3),WS_LF(a0)
                movea.l WS_TUNE(a6),a1
                move.w  TF_RATE(a1),d1
                move.l  #MFP_CLOCK,d0           ; divided by a word: the
                moveq   #0,d2                   ; high word, then the
                swap    d0                      ; remainder and the low word
                move.w  d0,d2
                divu    d1,d2
                move.w  d2,d3
                swap    d3
                swap    d0
                move.w  d0,d2
                divu    d1,d2
                move.w  d2,d3                   ; L0's cycles
                clr.w   d2                      ; and the remainder's
                divu    d1,d2                   ; 1/65,536
                tst.l   WS_L(a0)
                bne.s   .host
                tst.w   WS_LF(a0)
                bne.s   .host
                move.l  d3,WS_L(a0)
                move.w  d2,WS_LF(a0)
.host:          bsr.w   ymxr_mpath
                sf      WS_EARLY(a6)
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
.rate:          clr.w   WS_LW(a0)               ; L, a whole number of cycles
                tst.w   WS_LF(a0)               ; below 65,536, or 0
                bne.s   .lw
                tst.w   WS_L(a0)
                bne.s   .lw
                move.w  WS_L+2(a0),WS_LW(a0)
.lw:            tst.b   WS_FOLLOW(a0)
                beq.s   .times
                move.l  #65535,WS_NEXT(a0)      ; following: frame 65,535
                move.l  #-65536,WS_LEFT(a0)
                bra.s   .armed
.times:         clr.l   WS_NEXT(a0)             ; frame 0's play call
                clr.w   WS_NF(a0)
                moveq   #-1,d4
                bsr.w   ymxr_marm
                subq.l  #1,WS_LEFT(a0)
.armed:         movem.l (sp)+,d3-d4
                rts

; The path of the timers' halts (#473), out of the bound tune's schedule
; block, which bit 4 of byte 10 marks, 8 bytes past the source index:
; without a block, following (ymxr_mfol), every site written as in a
; tune without tracking (ymxr_mnone); with one, the timer schedule
; (ymxr_bsch) in place of following, its byte 0 the scheduled effects
; (FX_TRK $80), where bit 0 of its byte 1 is clear (the loop's halts are
; those of the first pass) and L is within tau of L0, the word at 4 in
; 1/16 of a cycle; otherwise tracking (ymxr_mscan), the fallback. d3 and
; d2.w L0. d0 to d4 and a1 to a4 clobbered.
ymxr_mpath:     lea     ymxr_bhead(pc),a1       ; the head's count
                move.l  #$52A80000|WS_LEFT,(a1) ; addq.l #1,WS_LEFT(a0)
                lea     ymxr_bschrd(pc),a1      ; the schedule column's read
                move.l  #$12297FFF,(a1)         ; as assembled
                movea.l WS_TUNE(a6),a2
                btst    #4,TF_SYNC(a2)
                beq.w   ymxr_mnone
                moveq   #0,d0
                move.b  TF_SOURCES(a2),d0
                lsl.w   #2,d0
                .if     YMXR_MAP
                move.w  TF_VERSION(a2),d1       ; the index at 28 in version
                sub.w   #9,d1                   ; 10, and at 32 in 11
                ble.s   .at
                lsl.w   #2,d1
                add.w   d1,d0
.at:
                .endif
                lea     TF_INDEX(a2,d0.w),a2    ; the block
                btst    #0,1(a2)
                bne.w   ymxr_mscan
                move.w  WS_LF(a0),d1            ; L less L0, in 1/65,536 of a
                sub.w   d2,d1                   ; cycle, a long where it is
                move.l  WS_L(a0),d0             ; below 32,768 cycles
                subx.l  d3,d0
                add.l   #32768,d0
                cmp.l   #65535,d0
                bhi.w   ymxr_mscan
                swap    d0
                move.w  d1,d0
                eori.l  #$80000000,d0
                bpl.s   .abs
                neg.l   d0
.abs:           moveq   #0,d1
                move.w  4(a2),d1                ; tau
                lsl.l   #8,d1
                lsl.l   #4,d1
                cmp.l   d1,d0
                bhi.w   ymxr_mscan
                move.b  (a2),d4                 ; the scheduled effects
                bsr.w   ymxr_mnone
                move.b  d4,d0
                lea     WS_FX+FX_TRK(a6),a1
                moveq   #3,d1
.trk:           lsr.b   #1,d0
                bcc.s   .fx
                move.b  #$80,(a1)
.fx:            lea     FX_SIZE(a1),a1
                dbra    d1,.trk
                lea     ymxr_bhead(pc),a1
                move.w  #$6100,(a1)+            ; bsr.w
                move.w  #ymxr_bsch-ymxr_bhead-2,(a1)
                movem.l d3/a0/a5,-(sp)          ; the schedule column's read:
                movea.l WS_TUNE(a6),a1          ; column C - 1, the table's last
                movea.l WS_IMAGE(a6),a0         ; (init.S, ymxr_col)
                adda.l  TF_TABLE(a1),a0
                lea     DT_PAYLOAD(a0),a0
                moveq   #0,d3
                move.w  (a0),d3
                move.w  DT_COLUMNS-DT_PAYLOAD(a0),d0
                subq.w  #1,d0
                lea     ymxr_bschrd+2(pc),a5
                bsr     ymxr_colsync
                movem.l (sp)+,d3/a0/a5
                rts

; The schedule column, at the head of the advance in a subtune with a
; schedule (ymxr_mpath), in place of the model's count: the row's byte,
; bit e set where effect e's timer halts before the play call of the frame
; being prepared, that select cleared. The flags it returns are those of
; a count below 0, so the model's pass does not run: the schedule halts
; every effect whose select a frame reads. d1 and a1 clobbered.
ymxr_bsch:      movea.l WS_STATE+IM_POINTER(a0),a1
ymxr_bschrd:    move.b  $7FFF(a1),d1
                bne.s   .halts
.count:         moveq   #-1,d1
                rts
.halts:         lea     WS_FX+FX_SELECT(a0),a1
.fx:            lsr.b   #1,d1
                bcc.s   .next
                clr.b   (a1)
.next:          lea     FX_SIZE(a1),a1
                tst.b   d1
                bne.s   .fx
                bra.s   .count

; ---------------------------------------------------------------- the rows

; A row of an effect the model tracks (FX_TRK, ymxr_mscan), read in the
; frame code of its frame at the read of the control column
; (ymxr_msome<e>) or at the store of a count the row sets alone
; (ymxr_mcount<e>): its writes to the timer in the order the frame code
; makes them, against the timer as the model has it at the frame's play
; call c (MNOW). A counting timer whose source plays once first halts
; where FX_END is before c (ymxr_mhalt), in a row that sets a column of
; the timer or the mapping column. A counting timer is then moved on to
; its first tick at or past c (ymxr_mrb), except in a row that resets the
; timer and the place, which sets every field it reads. Then the reset stops
; the timer; a stop stops it (ymxr_mstop); a start places the source at
; row 0 where the row resets the place, and otherwise at the row the
; timer is at modulo R of the source (SPEC.md 1.8.4), R and RR out of its
; table's header; a count written loads a stopped timer and is the period
; of a counting one from its next tick on (1.9); and the select starts a
; stopped timer FX_LEFT or the count's periods of the prescaler past c,
; rescales a counting timer's time to its next tick where the prescaler
; changes (ymxr_mscale), and stops it where it is 0. Last the place's
; reset, and the halt of a counting source that plays once (ymxr_mend).
;
; ymxr_msome<e> makes the frame code's read of the control column into
; d2, then reads the count column into d1 and the source column into d0;
; init copies the three reads from the frame code's read sites
; (ymxr_mscan). ymxr_mcount<e> makes the store of the count d1 it is
; called in place of. d2, d6, d7, a0 to a2 and a6 kept; the frame code
; sets every other register before it reads it.

; c, the play call of the frame the advance prepares: a4 its cycles and
; d5.w its fraction, WS_NEXT less r frames, r the frames the low 24 bits
; of WS_LEFT count to it. WS_LW is L where a frame is a whole number of
; cycles below 65,536, and 0 otherwise (ymxr_mc). d3 and d4 clobbered.
                .macro  MNOW
                moveq   #0,d4
                sub.w   WS_LEFT+2(a0),d4        ; r, 65,535 at most
                move.w  WS_LW(a0),d3
                beq.s   .mc\~
                mulu    d3,d4
                move.l  WS_NEXT(a0),d3
                sub.l   d4,d3
                movea.l d3,a4
                move.w  WS_NF(a0),d5
                bra.s   .now\~
.mc\~:          bsr.w   ymxr_mc
.now\~:
                .endm

ymxr_msome0:    lea     WS_FX(a0),a3
ymxr_ms0c:      move.b  $7FFF(a1),d2            ; the control column
ymxr_ms0n:      move.b  $7FFF(a1),d1            ; the count column
ymxr_ms0s:      move.b  $7FFF(a1),d0            ; the source column
                bra.s   ymxr_msome
ymxr_msome1:    lea     WS_FX+FX_SIZE(a0),a3
ymxr_ms1c:      move.b  $7FFF(a1),d2
ymxr_ms1n:      move.b  $7FFF(a1),d1
ymxr_ms1s:      move.b  $7FFF(a1),d0
                bra.s   ymxr_msome
ymxr_msome2:    lea     WS_FX+FX_SIZE+FX_SIZE(a0),a3
ymxr_ms2c:      move.b  $7FFF(a1),d2
ymxr_ms2n:      move.b  $7FFF(a1),d1
ymxr_ms2s:      move.b  $7FFF(a1),d0
                bra.s   ymxr_msome
ymxr_msome3:    lea     WS_FX+FX_SIZE+FX_SIZE+FX_SIZE(a0),a3
ymxr_ms3c:      move.b  $7FFF(a1),d2
ymxr_ms3n:      move.b  $7FFF(a1),d1
ymxr_ms3s:      move.b  $7FFF(a1),d0
ymxr_msome:     move.b  d2,d3                   ; the source or the control
                or.b    d0,d3                   ; column set, or a count
                bmi.s   .some
                tst.b   d1
                bne.s   .some
                cmp.b   #1,FX_ST(a3)            ; the mapping column alone:
                beq.s   .some                   ; the halt of a counting timer
                rts
.some:          MNOW
                cmp.b   #1,FX_ST(a3)
                bne.s   .rows
                move.w  FX_R(a3),d3
                cmp.w   FX_RR(a3),d3
                bne.s   .rows
                bsr.w   ymxr_mhalt
.rows:          tst.b   d2
                bmi.s   .control
                tst.b   d0
                bmi.w   ymxr_mrow               ; the source column alone
                tst.b   d1
                bne.w   ymxr_mcnt               ; a count beside the mapping
                rts                             ; column
.control:       moveq   #$60,d3                 ; a row that resets the timer
                and.b   d2,d3                   ; and the place
                cmp.b   #$60,d3
                bne.w   ymxr_mrow
; The timer's reset and the place's reset: the timer stopped, the place at
; row 0, the source's R and RR where the row starts one, the count the
; reset writes, and the select a start of the timer T past c.
                tst.b   d0
                bpl.s   .count
                and.w   #$7F,d0
                beq.s   .count                  ; a stop
                lsl.w   #3,d0
                movea.l WS_SOURCES-8(a0,d0.w),a5    ; its first row
                move.w  DT_ROWS-DT_PAYLOAD+2(a5),FX_R(a3)
                move.w  DT_REPEAT-DT_PAYLOAD+2(a5),FX_RR(a3)
.count:         tst.b   d1                      ; the column, its 0 marked a
                bne.s   .put                    ; value by bit 4, or the kept
                btst    #4,d2                   ; count
                bne.s   .put
                move.b  FX_COUNT(a3),d1
.put:           move.b  d1,FX_MC(a3)
                clr.w   FX_LEFT(a3)
                clr.w   FX_P(a3)
                sf      FX_PEND(a3)
                moveq   #7,d3
                and.b   d2,d3
                bne.s   .select
                tst.b   FX_ST(a3)               ; select 0: the timer stopped,
                beq.s   .idle                   ; and at 0 before its first
                move.b  #3,FX_ST(a3)            ; row
.idle:          rts
.select:        move.b  d3,FX_PS(a3)
                add.w   d3,d3
                lea     ymxr_mpre-2(pc),a5
                move.w  (a5,d3.w),d3            ; the prescaler
                moveq   #0,d4
                move.b  d1,d4
                bne.s   .t
                move.w  #256,d4
.t:             mulu    d3,d4                   ; T
                move.w  d4,FX_T(a3)
                add.l   a4,d4                   ; the first tick
                move.l  d4,FX_TICK(a3)
                move.w  d5,FX_TF(a3)
                move.b  #1,FX_ST(a3)
                bra.w   ymxr_mend

ymxr_mcount0:   lea     WS_FX(a0),a3
                bra.s   ymxr_mcount
ymxr_mcount1:   lea     WS_FX+FX_SIZE(a0),a3
                bra.s   ymxr_mcount
ymxr_mcount2:   lea     WS_FX+FX_SIZE+FX_SIZE(a0),a3
                bra.s   ymxr_mcount
ymxr_mcount3:   lea     WS_FX+FX_SIZE+FX_SIZE+FX_SIZE(a0),a3
ymxr_mcount:    move.b  d1,FX_COUNT(a3)
                cmp.b   #1,FX_ST(a3)
                bne.s   ymxr_mcnt
                MNOW
                move.w  FX_R(a3),d3
                cmp.w   FX_RR(a3),d3
                bne.s   ymxr_mcnt
                bsr.s   ymxr_mhalt
; A count of d1, not 0, without the control and the source column: it
; loads a stopped timer, and is the period of a counting one from its
; next tick on. c in a4 and d5.w where the timer counts.
ymxr_mcnt:      move.b  d1,FX_MC(a3)
                cmp.b   #1,FX_ST(a3)
                beq.s   .counting
                clr.w   FX_LEFT(a3)
                rts
.counting:      bsr.w   ymxr_mrb
                bsr.w   ymxr_mperiod
                bra.w   ymxr_mend

; The halt of the counting timer of the record a3 at c (a4, d5.w), its
; source one that plays once, where FX_END is before c: the state 2, FX_P
; the row that stops it, and the select 0, as the pass writes them where
; WS_SKIP is clear. d3 clobbered.
ymxr_mhalt:     move.l  FX_END(a3),d3
                sub.l   a4,d3
                bmi.s   .halt
                bne.s   .on
                cmp.w   FX_TF(a3),d5
                bls.s   .on
.halt:          move.b  #2,FX_ST(a3)
                move.w  FX_LEFT(a3),FX_P(a3)
                clr.w   FX_LEFT(a3)
                clr.b   FX_SELECT(a3)
.on:            rts

; c where a frame is not a whole number of cycles below 65,536 (MNOW): a4
; its cycles and d5.w its fraction, WS_NEXT less r frames, d4 r. d3
; clobbered.
ymxr_mc:        movem.l d0-d2,-(sp)
                move.l  d4,d0
                bsr.w   ymxr_mtimes             ; d1 the cycles, d2 the
                move.l  WS_NEXT(a0),d3          ; fraction
                move.w  WS_NF(a0),d5
                sub.w   d2,d5
                subx.l  d1,d3
                movea.l d3,a4
                movem.l (sp)+,d0-d2
                rts

; The general row: d0 the source column, d1 the count column and d2 the
; control column; d6 and d7 kept on the stack.
ymxr_mrow:      movem.l d6-d7,-(sp)
                move.b  d0,d6                   ; the source column
                move.b  d1,d7                   ; the count column
                cmp.b   #1,FX_ST(a3)
                bne.s   .writes
                tst.b   d2                      ; a reset or a stop stops the
                bpl.s   .run                    ; timer first, which leaves
                btst    #6,d2                   ; the timer at c to the row
                bne.s   .writes                 ; that reads it (ymxr_mstop)
.run:           cmp.b   #$80,d6
                beq.s   .writes
                bsr.w   ymxr_mrb                ; the timer at c
.writes:        tst.b   d2
                bpl.s   .source
                btst    #6,d2
                beq.s   .source
                bsr.w   ymxr_mstop              ; the timer's reset stops it,
                clr.w   FX_LEFT(a3)             ; and the count it writes
.source:        tst.b   d6                      ; after loads it
                bpl.s   .count
                moveq   #$7F,d0
                and.b   d6,d0
                bne.s   .start
                bsr.w   ymxr_mstop              ; a stop
                bra.s   .count
.start:         tst.b   FX_PEND(a3)             ; a stop's place, of the
                beq.s   .src                    ; source before
                bsr.w   ymxr_mres
.src:           lsl.w   #3,d0
                movea.l WS_SOURCES-8(a0,d0.w),a5    ; its first row
                move.w  DT_ROWS-DT_PAYLOAD+2(a5),d1 ; R
                move.w  DT_REPEAT-DT_PAYLOAD+2(a5),FX_RR(a3)
                moveq   #0,d0                   ; row 0 where the row resets
                tst.b   d2                      ; the place, and before the
                bpl.s   .kept                   ; first start
                btst    #5,d2
                bne.s   .placed
.kept:          tst.b   FX_ST(a3)
                beq.s   .placed
                move.w  FX_P(a3),d0             ; the row the timer is at,
                cmp.w   d1,d0                   ; modulo R
                bcs.s   .placed
                divu    d1,d0
                swap    d0
.placed:        move.w  d0,FX_P(a3)
                move.w  d1,FX_R(a3)
.count:         tst.b   d7                      ; a count written: the column
                bne.s   .counted                ; set, its 0 marked a value by
                tst.b   d2                      ; bit 4, or the kept count a
                bpl.s   .select                 ; reset writes
                btst    #4,d2
                bne.s   .counted
                btst    #6,d2
                beq.s   .select
                move.b  FX_COUNT(a3),d7
.counted:       move.b  d7,FX_MC(a3)
                cmp.b   #1,FX_ST(a3)
                beq.s   .pending
                clr.w   FX_LEFT(a3)
                bra.s   .select
.pending:       bsr.w   ymxr_mperiod
.select:        tst.b   d2
                bpl.s   .place
                moveq   #7,d0
                and.b   d2,d0
                bne.s   .sel
                bsr.w   ymxr_mstop
                bra.s   .place
.sel:           move.b  FX_PS(a3),d1            ; the select before
                cmp.b   #1,FX_ST(a3)
                beq.s   .running
                tst.b   FX_PEND(a3)             ; the periods left at a stop,
                beq.s   .new                    ; of the select of the stop
                bsr.w   ymxr_mres
.new:           move.b  d0,FX_PS(a3)
                bsr.w   ymxr_mperiod            ; d3 the prescaler
                move.w  FX_LEFT(a3),d4
                bne.s   .first
                move.b  FX_MC(a3),d4
                bne.s   .first
                move.w  #256,d4
.first:         mulu    d3,d4
                add.l   a4,d4
                move.l  d4,FX_TICK(a3)
                move.w  d5,FX_TF(a3)
                move.b  #1,FX_ST(a3)
                bra.s   .place
.running:       move.b  d0,FX_PS(a3)
                cmp.b   d0,d1
                beq.s   .place
                bsr.w   ymxr_mscale
.place:         tst.b   d6                      ; a start placed the source
                bpl.s   .reset5
                moveq   #$7F,d0
                and.b   d6,d0
                bne.s   .end
.reset5:        tst.b   d2
                bpl.s   .end
                btst    #5,d2
                beq.s   .end
                tst.b   FX_PEND(a3)             ; the stop's periods left
                beq.s   .zero
                bsr.w   ymxr_mres
.zero:          clr.w   FX_P(a3)
.end:           movem.l (sp)+,d6-d7
                cmp.b   #1,FX_ST(a3)
                beq.w   ymxr_mend
                rts

; T of the record a3, the prescaler of FX_PS times the count FX_MC, into
; FX_T, and d3.w the prescaler. d4 and a5 clobbered.
ymxr_mperiod:   moveq   #7,d3
                and.b   FX_PS(a3),d3
                add.w   d3,d3
                lea     ymxr_mpre-2(pc),a5
                move.w  (a5,d3.w),d3
                moveq   #0,d4
                move.b  FX_MC(a3),d4
                bne.s   .count
                move.w  #256,d4
.count:         mulu    d3,d4
                move.w  d4,FX_T(a3)
                rts

; The counting timer of the record a3 moved on to its first tick at or
; past c (a4, d5.w): FX_TICK that tick, n periods on, n the ticks before
; c, and FX_P the row it reads, n rows on: below R, and past it RR plus
; the rest modulo R - RR where the source repeats and R - 1 where it
; plays once. d0, d1, d3 and d4 clobbered.
;
; With X the time from FX_TICK to c, less a cycle where the fractions
; leave it whole, X = (n - 1)T + m, and the tick is X - m + T past
; FX_TICK: c, or c less the cycle, less m plus T. Up to n of 3, T is
; subtracted from X, and past it X is divided.
ymxr_mrb:       move.l  a4,d4                   ; c, less the cycle
                cmp.w   FX_TF(a3),d5
                bhi.s   .frac
                subq.l  #1,d4
.frac:          move.l  d4,d3
                sub.l   FX_TICK(a3),d3          ; X
                bmi.s   .done                   ; FX_TICK is at or past c
                moveq   #0,d1
                move.w  FX_T(a3),d1
                moveq   #1,d0                   ; n
                cmp.l   d1,d3
                bcs.s   .tick
                sub.l   d1,d3
                moveq   #2,d0
                cmp.l   d1,d3
                bcs.s   .tick
                sub.l   d1,d3
                moveq   #3,d0
                cmp.l   d1,d3
                bcs.s   .tick
                divu    d1,d3                   ; the rest's periods, and m
                bvs.s   .long                   ; above them
                add.w   d3,d0
                bcc.s   .m
                add.l   #$10000,d0
.m:             swap    d3
                and.l   #$FFFF,d3
.tick:          add.l   d1,d4
                sub.l   d3,d4
                move.l  d4,FX_TICK(a3)
                move.l  d0,d3                   ; n
                moveq   #0,d4
                move.w  FX_P(a3),d4
                add.l   d4,d3                   ; the row n on
                move.w  FX_R(a3),d1
                cmp.l   d1,d3
                bcs.s   .put                    ; below R
                sub.l   d1,d3                   ; past it: the rest from R
                sub.w   FX_RR(a3),d1            ; the loop's rows
                beq.s   .last
                cmp.w   #1,d1
                beq.s   .one
                cmp.l   d1,d3
                bcs.s   .in
                divu    d1,d3                   ; below 2^17 over 2 or more
                clr.w   d3
                swap    d3
.in:            add.w   FX_RR(a3),d3
.put:           move.w  d3,FX_P(a3)
.done:          rts
.one:           moveq   #0,d3
                bra.s   .in
.last:          move.w  FX_R(a3),d3
                beq.s   .put                    ; no source: row 0
                subq.w  #1,d3
                bra.s   .put
; Past 65,535 periods: the long division, d2 kept. A divu that overflows
; leaves the rest in d3.
.long:          move.l  d2,-(sp)
                move.l  d0,-(sp)                ; 3
                move.l  d3,d0
                bsr.w   ymxr_mdiv               ; d0 the rest's periods, d2 m
                add.l   d1,d4
                sub.l   d2,d4
                move.l  d4,FX_TICK(a3)
                add.l   (sp)+,d0                ; n
                moveq   #0,d1
                move.w  FX_P(a3),d1
                add.l   d1,d0
                bsr.w   ymxr_mwrap
                move.w  d0,FX_P(a3)
                move.l  (sp)+,d2
                rts

; d0.l divided by d1.w, both unsigned and d1 above 0: d0.l the quotient
; and d2.l the remainder. d3 clobbered.
ymxr_mdiv:      move.l  d0,d2
                clr.w   d2
                swap    d2                      ; the high word
                cmp.w   d1,d2
                bcc.s   .long
                move.l  d0,d2                   ; below the divisor: one
                divu    d1,d2                   ; divu
                moveq   #0,d0
                move.w  d2,d0
                clr.w   d2
                swap    d2
                rts
.long:          divu    d1,d2
                move.w  d2,d3
                move.w  d0,d2                   ; its remainder, the low word
                divu    d1,d2
                move.w  d3,d0
                swap    d0
                move.w  d2,d0
                clr.w   d2
                swap    d2
                rts

; d0.l times d1.w, unsigned: d2.l the product's low long. d3 clobbered.
ymxr_mmul:      move.l  d0,d2
                swap    d2
                tst.w   d2
                bne.s   .long
                move.l  d0,d2                   ; a word: one mulu
                mulu    d1,d2
                rts
.long:          mulu    d1,d2
                swap    d2
                clr.w   d2
                move.l  d0,d3
                mulu    d1,d3
                add.l   d3,d2
                rts

; The row q, d0.l, of the source of the record a3 that a step on from row
; 0 reaches: q below R; past it, RR plus q - R modulo R - RR where the
; source repeats, and R - 1 where it plays once. d0.w the row; d1 to d3
; clobbered.
ymxr_mwrap:     moveq   #0,d1
                move.w  FX_R(a3),d1
                beq.s   .zero                   ; no source
                cmp.l   d1,d0
                bcs.s   .in
                sub.l   d1,d0
                sub.w   FX_RR(a3),d1            ; the loop's rows
                beq.s   .last
                bsr.s   ymxr_mdiv
                move.w  FX_RR(a3),d0
                add.w   d2,d0
.in:            rts
.last:          move.w  FX_R(a3),d0
                subq.w  #1,d0
                rts
.zero:          moveq   #0,d0
                rts

; The stop of the timer of the record a3 at c (a4, d5.w): a counting
; timer keeps the stop's time in FX_END and FX_SF, and $FFFF in FX_LEFT,
; and the row that reads its place or the periods left at the stop moves
; it on to the stop (FX_PEND, ymxr_mres). The state 3 for a stopped
; timer, and a timer before its first row remains at 0. d3 clobbered.
ymxr_mstop:     move.b  FX_ST(a3),d3
                beq.s   .idle
                subq.b  #1,d3
                bne.s   .stopped
                move.l  a4,FX_END(a3)
                move.w  d5,FX_SF(a3)
                st      FX_PEND(a3)
                move.w  #-1,FX_LEFT(a3)
.stopped:       move.b  #3,FX_ST(a3)
.idle:          rts

; The stop the record a3 leaves to a later row (ymxr_mstop): FX_TICK and
; FX_P moved on to the stop, then, where FX_LEFT is $FFFF, the periods of
; the prescaler of FX_PS from the stop to the next tick in FX_LEFT, a
; cycle more where its fraction is past the stop's, rounded up and 1 at
; least (SPEC.md 1.9). d3, d4 and a5 clobbered.
ymxr_mres:      sf      FX_PEND(a3)
                movem.l d0-d1/d5/a4,-(sp)
                movea.l FX_END(a3),a4
                move.w  FX_SF(a3),d5
                bsr.w   ymxr_mrb
                cmp.w   #-1,FX_LEFT(a3)
                bne.s   .kept
                moveq   #7,d3
                and.b   FX_PS(a3),d3
                add.w   d3,d3
                lea     ymxr_mpre-2(pc),a5
                move.w  (a5,d3.w),d3
                move.l  FX_TICK(a3),d4
                sub.l   a4,d4
                cmp.w   FX_TF(a3),d5
                bcc.s   .whole
                addq.l  #1,d4
.whole:         add.l   d3,d4
                subq.l  #1,d4
                divu    d3,d4
                bne.s   .left
                moveq   #1,d4
.left:          move.w  d4,FX_LEFT(a3)
.kept:          movem.l (sp)+,d0-d1/d5/a4
                rts

; The select d0.b written to the counting timer of the record a3 over the
; select d1.b, at c (a4, d5.w): T of the new prescaler, and the time x to
; the next tick times the prescaler after over the one before, in 1/65,536
; of a cycle rounded to the nearest: the whole cycles X times it divided,
; then the remainder and the fraction f times it, past c's fraction. X is
; below T, a word. d0, d1, d3, d4 and a5 clobbered.
ymxr_mscale:    move.l  d2,-(sp)
                and.w   #7,d1
                add.w   d1,d1
                lea     ymxr_mpre-2(pc),a5
                move.w  (a5,d1.w),-(sp)         ; the prescaler before
                bsr.w   ymxr_mperiod            ; d3 the prescaler after
                move.w  d3,-(sp)
                move.l  FX_TICK(a3),d0          ; X
                sub.l   a4,d0
                move.w  FX_TF(a3),d4            ; f
                sub.w   d5,d4
                bcc.s   .cycles
                subq.l  #1,d0
.cycles:        mulu    (sp),d4                 ; f times the prescaler after
                mulu    (sp)+,d0                ; X times it
                move.w  (sp)+,d1                ; over the one before
                bsr.w   ymxr_mdiv
                move.l  d0,-(sp)                ; the whole cycles
                swap    d2                      ; the remainder's 1/65,536
                add.l   d4,d2
                moveq   #0,d0                   ; rounded to the nearest
                move.w  d1,d0
                lsr.w   #1,d0
                add.l   d2,d0
                bsr.w   ymxr_mdiv
                move.w  d0,d4                   ; the fraction
                clr.w   d0
                swap    d0                      ; past a whole cycle
                add.l   (sp)+,d0
                add.w   d5,d4                   ; past c
                bcc.s   .tf
                addq.l  #1,d0
.tf:            move.w  d4,FX_TF(a3)
                add.l   a4,d0
                move.l  d0,FX_TICK(a3)
                move.l  (sp)+,d2
                rts

; The halt of the counting source of the record a3 where it plays once,
; or of the parked place before the first start: the row that stops it,
; S, in FX_LEFT, and in FX_END the tick that reads it, S - p periods past
; FX_TICK, p in FX_P. Where the pass halts a tracked timer (WS_SKIP
; clear) and FX_END is before WS_NEXT, the next event the frame
; after c's (ymxr_mnext), whose pass sets the event again. With a marker
; before a source's last row (WS_EARLY), the record has the start's
; handler from the frame code's start on, after this read: the pass of
; the next frame finds S (FX_RP set, ymxr_mend0). d3 and d4 clobbered.
ymxr_mend:      move.w  FX_R(a3),d3
                cmp.w   FX_RR(a3),d3
                bne.s   .none
                tst.b   WS_EARLY(a0)
                bne.s   .early
                subq.w  #1,d3                   ; R - 1
                bcc.s   .last
                moveq   #0,d3                   ; the parked place, row 0
.last:          move.w  d3,FX_LEFT(a3)
                sub.w   FX_P(a3),d3
                mulu    FX_T(a3),d3
                add.l   FX_TICK(a3),d3
                move.l  d3,FX_END(a3)
                tst.b   WS_SKIP(a0)             ; the halt left to the next
                bne.s   .none                   ; row on the effect
                cmp.l   WS_NEXT(a0),d3
                bcs.s   ymxr_mnext
.none:          rts
.early:         st      FX_RP(a3)
; The next event the frame after c's where WS_NEXT is past it: WS_NEXT
; c + L and the low 24 bits of WS_LEFT -1, its high byte kept. d3 and d4
; clobbered.
ymxr_mnext:     move.l  a4,d3
                add.l   WS_L(a0),d3
                move.w  d5,d4
                add.w   WS_LF(a0),d4
                bcc.s   .whole
                addq.l  #1,d3
.whole:         cmp.l   WS_NEXT(a0),d3
                bcc.s   .later
                move.l  d3,WS_NEXT(a0)
                move.w  d4,WS_NF(a0)
                move.w  #-1,WS_LEFT+2(a0)
                st      WS_LEFT+1(a0)
.later:         rts

; The halt of the counting source of the record a2 that plays once, in
; the pass: as ymxr_mend, S out of the markers of the column the handler
; writes last where WS_EARLY is set (SPEC.md 3.2.2), the first marker at
; row p or past it. d0, d1, d3 and a1 clobbered.
ymxr_mend0:     move.w  FX_R(a2),d0
                beq.s   .last                   ; the parked place, row 0
                cmp.w   FX_RR(a2),d0
                bne.s   .none
                subq.w  #1,d0                   ; R - 1, where every source
                tst.b   WS_EARLY(a0)            ; that plays once has its
                beq.s   .last                   ; markers in its last row, and
                moveq   #0,d1                   ; for a counted source
                move.b  FX_SHAPE(a2),d1
                cmp.b   #3,d1
                bhi.s   .last
                movea.l FX_FIRST(a2),a1
                tst.b   d1
                beq.s   .col
                lsl.w   #2,d1                   ; the column the handler
                movea.l FX_FIRST-4(a2,d1.w),a1  ; writes last
.col:           move.w  FX_P(a2),d1             ; otherwise the first marker
                adda.w  d1,a1                   ; at row p or past it
                move.l  a1,d3
                sub.w   d1,d0
.scan:          tst.b   (a1)+
                dbmi    d0,.scan
                move.l  a1,d0
                sub.l   d3,d0
                subq.w  #1,d0
                add.w   d1,d0
.last:          move.w  d0,FX_LEFT(a2)
                sub.w   FX_P(a2),d0
                mulu    FX_T(a2),d0
                add.l   FX_TICK(a2),d0
                move.l  d0,FX_END(a2)
.none:          rts

; The effects the model tracks from row to row (ymxr_mrow), out of every
; row of the tune, read at init (ymxr_minit), a6 the workspace: an effect
; where a row starts a source that plays once with the control column
; unset or bit 6 or bit 5 of it at 0, the timer's phase or place at the
; start the one before it; or where a row sets the control column or a
; count without a start while the source the effect last started plays
; once; and in a tune with such an effect, each effect a row starts a
; source that plays once on. Each column is read as its read site defines it
; (init.S, ymxr_col). The rows are read from row 0 to R - 1, then from RR
; on for an effect whose last source at R - 1 plays once, up to a start
; on it; a tune without a source that plays once is not read, and a tune
; that defers a start, cuts a source or copies from frame runs as before.
; The image is then seeded again and row 0 read, as init leaves it. On
; every init, the head of the model's pass and each effect's sites are
; written (ymxr_mpatch). d0 to d2 and a1 to a4 clobbered.
ymxr_mscan:     movem.l d3-d7/a0/a5,-(sp)
                moveq   #0,d6                   ; bit e: effect e tracked
                move.b  WS_EFFECTS(a6),d7
                move.b  d7,d0                   ; a tune that defers a start,
                and.b   #$D0,d0                 ; cuts a source or copies
                bne.w   ymxr_mpatch             ; from frame runs as before
                and.b   ymxr_k_effect+1(pc),d7
                and.w   #$0F,d7                 ; the effects the tune runs
                beq.w   ymxr_mpatch
                movea.l WS_TUNE(a6),a1
                moveq   #0,d0
                move.b  TF_SOURCES(a1),d0
                beq.w   ymxr_mpatch
                subq.w  #1,d0
                lea     WS_SOURCES(a6),a1
.once:          movea.l (a1),a2                 ; a source that plays once
                addq.l  #8,a1
                move.l  DT_ROWS-DT_PAYLOAD(a2),d1
                cmp.l   DT_REPEAT-DT_PAYLOAD(a2),d1
                dbeq    d0,.once
                bne.w   ymxr_mpatch
; Each effect's source, control and count columns as a word: the
; displacement into the row, or $8000 and a constant's value; and past
; them the effects the tune runs in the low byte, and in the high byte
; the effects a row starts a source that plays once on.
                move.w  d7,-(sp)
                lea     -24(sp),sp
                lea     ymxr_mcols(pc),a2
                lea     ymxr_base(pc),a3
                movea.l sp,a4
                moveq   #3,d0
.fxcols:        moveq   #2,d2
.site:          move.w  (a2)+,d1
                lea     (a3,d1.w),a5
                moveq   #$3F,d1
                and.w   (a5),d1
                cmp.b   #$3C,d1
                bne.s   .live
                moveq   #0,d1
                move.b  3(a5),d1
                bset    #15,d1
                bra.s   .put
.live:          move.w  2(a5),d1
.put:           move.w  d1,(a4)+
                dbra    d2,.site
                addq.l  #6,a2                   ; past the effect's three
                dbra    d0,.fxcols              ; reads in ymxr_msome<e>
                bsr.w   ymxr_mseed
                move.l  WS_R-WS_STATE(a6),d7    ; rows 0 to R - 1
.row:           bsr.s   .read
                subq.l  #1,d7
                bne.s   .row
                move.l  d6,d0                   ; then from RR on, for each
                lsr.w   #8,d0                   ; effect whose last source
                move.w  d6,d1                   ; plays once and is not
                not.w   d1                      ; tracked
                and.w   d1,d0
                and.w   #$0F,d0
                swap    d0
                or.l    d0,d6
                move.l  WS_R-WS_STATE(a6),d7
                sub.l   WS_RR-WS_STATE(a6),d7
                beq.s   .seed
.again:         move.l  d6,d0
                swap    d0
                move.w  d6,d1
                not.w   d1
                and.w   d1,d0
                and.w   #$0F,d0
                beq.s   .seed
                bsr.s   .read
                subq.l  #1,d7
                bne.s   .again
.seed:          lea     -WS_STATE(a6),a6
                bsr.w   ymxr_mseed              ; the image as init leaves it
                movea.l ymxr_call+2(pc),a0
                jsr     (a0)
                lea     -WS_STATE(a6),a6
                moveq   #0,d0                   ; bits 24 + e: the effects
                move.b  24(sp),d0               ; that start a source that
                ror.l   #8,d0                   ; plays once
                or.l    d0,d6
                lea     26(sp),sp
                bra.w   ymxr_mpatch
; One row: its columns of each effect the tune runs into d6: bit e the
; effect tracked, bit 8 + e its last source plays once, and bit 16 + e
; its rows read again from RR up to a start.
.read:          movea.l ymxr_call+2(pc),a0      ; a1 the row
                jsr     (a0)
                lea     -WS_STATE(a6),a5        ; the workspace
                moveq   #3,d5
.fx:            btst    d5,4+25(sp)
                beq.s   .fxnext
                move.w  d5,d0
                add.w   d0,d0
                move.w  d0,d1
                add.w   d0,d0
                add.w   d1,d0
                lea     4(sp,d0.w),a4           ; the effect's three words
                move.w  (a4)+,d0
                bmi.s   .src
                move.b  (a1,d0.w),d0            ; the source column
.src:           move.w  (a4)+,d1
                bmi.s   .ctl
                move.b  (a1,d1.w),d1            ; the control column
.ctl:           move.w  (a4)+,d2
                bmi.s   .cnt
                move.b  (a1,d2.w),d2            ; the count column
.cnt:           moveq   #8,d3
                add.w   d5,d3
                tst.b   d0
                bpl.s   .rest
                and.w   #$7F,d0
                beq.s   .fxnext                 ; a stop: the source is kept
                moveq   #16,d4
                add.w   d5,d4
                bclr    d4,d6                   ; a start ends the second read
                lsl.w   #3,d0
                movea.l WS_SOURCES-8(a5,d0.w),a0
                move.l  DT_ROWS-DT_PAYLOAD(a0),d0
                cmp.l   DT_REPEAT-DT_PAYLOAD(a0),d0
                beq.s   .plays
                bclr    d3,d6
                bra.s   .fxnext
.plays:         bset    d3,d6
                bset    d5,4+24(sp)             ; the effect starts one
                and.b   #$E0,d1
                cmp.b   #$E0,d1
                beq.s   .fxnext
                bset    d5,d6                   ; the gap
                bra.s   .fxnext
.rest:          btst    d3,d6
                beq.s   .fxnext
                tst.b   d1
                bmi.s   .track
                tst.b   d2
                beq.s   .fxnext
.track:         bset    d5,d6
.fxnext:        dbra    d5,.fx
                rts

; Every site written as in a subtune without tracking, for following and
; the timer schedule (ymxr_mpath); then as ymxr_mscan.
ymxr_mnone:     movem.l d3-d7/a0/a5,-(sp)
                moveq   #0,d6
; The call of the model's pass, following's (ymxr_mfol) as play.S
; assembles it with WS_FOLLOW set, or tracking's (ymxr_model) where an
; effect is tracked; each effect's frame code's sites: where it is
; tracked, the reads of its three columns copied into ymxr_msome<e> and
; the calls, and otherwise those reads and the count's store as the
; assembler wrote them (init writes the read of the control column).
ymxr_mpatch:    lea     ymxr_bmodel(pc),a0      ; following's pass, a bra.w
                move.w  #$6000,(a0)+            ; as assembled
                move.w  #ymxr_mfol-ymxr_bmodel-2,(a0)
                sf      WS_SKIP(a6)
                st      WS_FOLLOW(a6)
                tst.b   d6
                beq.s   .heads
                move.w  #$6100,-2(a0)           ; or tracking's, a bsr.w
                move.w  #ymxr_model-ymxr_bmodel-2,(a0)
                sf      WS_FOLLOW(a6)
                move.l  d6,d0                   ; each effect that starts a
                rol.l   #8,d0                   ; source that plays once is
                and.b   #$0F,d0                 ; tracked too, and the pass
                or.b    d0,d6                   ; of a mark alone returns;
                movea.l WS_TUNE(a6),a2          ; WS_SKIP set in a tune that
                tst.b   TF_SYNC(a2)             ; syncs no voice, where the
                bmi.s   .heads                  ; frame code reads a select
                st      WS_SKIP(a6)             ; after the row on its effect
.heads:         lea     WS_FX(a6),a1
                lea     ymxr_msites(pc),a2
                lea     ymxr_mcols(pc),a3
                lea     ymxr_base(pc),a4
                moveq   #0,d2
.fxsite:        sf      FX_TRK(a1)
                btst    d2,ymxr_k_effect+1(pc)
                beq.w   .nextsite               ; an effect the link left out
                move.w  4(a2),d0
                lea     (a4,d0.w),a0            ; the count's store
                btst    d2,d6
                beq.s   .plain
                move.b  #1,FX_TRK(a1)
                move.w  #$6100,(a0)             ; bsr.w ymxr_mcount<e>
                move.w  6(a2),d0
                sub.w   4(a2),d0
                subq.w  #2,d0
                move.w  d0,2(a0)
                moveq   #2,d1                   ; the reads
.copy:          move.w  (a3)+,d0
                move.l  (a4,d0.w),d0
                move.w  4(a3),d4
                move.l  d0,(a4,d4.w)
                dbra    d1,.copy
                move.w  (a3),d0                 ; the source's read into d0
                and.w   #$F1FF,(a4,d0.w)
                subq.l  #6,a3
                move.w  (a2),d0
                lea     (a4,d0.w),a0            ; the read of the control
                move.w  #$6100,(a0)             ; column: bsr.w ymxr_msome<e>
                move.w  2(a2),d0
                sub.w   (a2),d0
                subq.w  #2,d0
                move.w  d0,2(a0)
                bra.s   .nextsite
.plain:         move.w  2(a2),d0                ; the reads of ymxr_msome<e>
                lea     4(a4,d0.w),a5           ; as assembled
                move.l  #$14297FFF,(a5)+
                move.l  #$12297FFF,(a5)+
                move.l  #$10297FFF,(a5)
                move.w  #$1141,(a0)             ; move.b d1,d16(a0), the
                move.w  d2,d0                   ; count's store
                mulu    #FX_SIZE,d0
                add.w   #WS_FX+FX_COUNT,d0
                move.w  d0,2(a0)
.nextsite:      lea     FX_SIZE(a1),a1
                addq.l  #8,a2
                lea     12(a3),a3
                addq.w  #1,d2
                cmp.w   #4,d2
                bne.w   .fxsite
                movem.l (sp)+,d3-d7/a0/a5
                rts

; Init's work before it writes the frame's read sites (init.S): the read
; of each effect's control column the link kept written back as the move
; into d2 that READ2 assembles, where the init of a tune before this one
; wrote a call of ymxr_msome<e> over it (ymxr_mscan), since ymxr_col
; reads the opcode. Every register kept.
ymxr_mfix:      movem.l d0-d1/a0-a1,-(sp)
                lea     ymxr_msites(pc),a0
                lea     ymxr_base(pc),a1
                moveq   #0,d1
.fx:            btst    d1,ymxr_k_effect+1(pc)
                beq.s   .next                   ; an effect the link left out
                move.w  (a0),d0
                move.w  #$1429,(a1,d0.w)        ; move.b d16(a1),d2
.next:          addq.l  #8,a0
                addq.w  #1,d1
                cmp.w   #4,d1
                bne.s   .fx
                movem.l (sp)+,d0-d1/a0-a1
                rts

; The image seeded on the tune's table (DTX, abi.md 2), as init seeds it,
; a6 the workspace on entry and the state block on return. d0 to d5 and
; a0 to a5 clobbered.
ymxr_mseed:     movea.l WS_TUNE(a6),a0
                movea.l WS_IMAGE(a6),a2
                movea.l a2,a1
                adda.l  TF_TABLE(a0),a1
                lea     WS_STATE(a6),a6
                jmp     IM_INIT(a2)

; The read sites of each effect's source, control and count columns
; (play.S, effect.S), then the reads in ymxr_msome<e> they are copied
; into, from the core's first byte.
ymxr_mcols:     dc.w    c_15-ymxr_base,c_16-ymxr_base,c_17-ymxr_base
                dc.w    ymxr_ms0s-ymxr_base,ymxr_ms0c-ymxr_base,ymxr_ms0n-ymxr_base
                dc.w    c_19-ymxr_base,c_20-ymxr_base,c_21-ymxr_base
                dc.w    ymxr_ms1s-ymxr_base,ymxr_ms1c-ymxr_base,ymxr_ms1n-ymxr_base
                dc.w    c_23-ymxr_base,c_24-ymxr_base,c_25-ymxr_base
                dc.w    ymxr_ms2s-ymxr_base,ymxr_ms2c-ymxr_base,ymxr_ms2n-ymxr_base
                dc.w    c_27-ymxr_base,c_28-ymxr_base,c_29-ymxr_base
                dc.w    ymxr_ms3s-ymxr_base,ymxr_ms3c-ymxr_base,ymxr_ms3n-ymxr_base

; Each effect's two sites of a call init writes (ymxr_mscan) and the
; routines they call, from the core's first byte: the read of the control
; column at _some and ymxr_msome<e>, then the count's store and
; ymxr_mcount<e>.
ymxr_msites:    dc.w    c_16-ymxr_base,ymxr_msome0-ymxr_base
                dc.w    ymxr_tick0_cnt-ymxr_base,ymxr_mcount0-ymxr_base
                dc.w    c_20-ymxr_base,ymxr_msome1-ymxr_base
                dc.w    ymxr_tick1_cnt-ymxr_base,ymxr_mcount1-ymxr_base
                dc.w    c_24-ymxr_base,ymxr_msome2-ymxr_base
                dc.w    ymxr_tick2_cnt-ymxr_base,ymxr_mcount2-ymxr_base
                dc.w    c_28-ymxr_base,ymxr_msome3-ymxr_base
                dc.w    ymxr_tick3_cnt-ymxr_base,ymxr_mcount3-ymxr_base
