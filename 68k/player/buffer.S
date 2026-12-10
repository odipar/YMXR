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
                move.l  a4,d1
                .if     YMXR_PCREL
                sub.w   a5,d1
                sub.w   #TICK_PTR,d1
                move.w  d1,(a6)+
                .else
                move.l  d1,(a6)+
                .endif
                tst.l   d0
                bne.s   .loop
                move.w  #TICK_ONCEW,(a6)+
                .if     YMXR_PCREL
                move.w  d0,(a6)+
                .else
                move.l  d0,(a6)+
                .endif
                move.w  d4,(a6)+
                rts
.loop:          move.w  #LOOPW,(a6)+
                move.l  d0,d1
                .if     YMXR_PCREL
                sub.w   a5,d1
                sub.w   #TICK_PTR,d1
                move.w  d1,(a6)+
                .else
                move.l  d1,(a6)+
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
.sited:         moveq   #0,d0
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
