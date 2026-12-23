; loops.S - the start of a short loop, and of a square in a player that uses
; short loops (YMXR_LOOPS). A short loop has a handler for each row (ticks.S,
; ROWS), and a square is the short loop of two rows.
;
; The handlers of an effect are those for the longest short loop that it can
; run. Each aims the vector at the next one. The one for the last row of the
; running source aims it at the handler of row 0 instead. If a start needs
; another row for that, it exchanges the two writes: the handler that was the
; last gets its write back from LP_AIM, and that of the new last row goes
; there.
;
; A start and a remap write the rows while the timer runs, in the order in
; which the ticks play them. A row costs 42 cycles, or 64 through a
; transformation, which is less than a tick alone. So after the first tick that
; plays a new row, every tick finds its row written, and the change comes
; between two ticks. Only if other handlers use all the time between two ticks
; could the second one still play an old row.

                PIECE   loop_6
; ymxr_lpstart: starts a short loop or a square.
;
; - a0 is the workspace, a3 the record of the effect and a4 the first row.
; - a5 is the handler of row 0, d0 the number of the last row, d1 the address
;   of the vector and d2 the control byte.
; - With the lookup, FX_RUN has the mapping, which can be the identity.
; - d0, d1, d3 to d5, a4 and a5 are clobbered. On return a2 is the select
;   register of the chip.
;
; If a short loop with the same number of rows is running, and the start does
; not reset the place, the vector stays as it is, and the rows are written from
; row 0 on.
;
; Any other start finds the place at level 7: row 0, or the row of the running
; handler, modulo R (SPEC.md 1.8.4). It aims the last row at row 0, and the
; vector at the handler of the place. It writes the row there and the one that
; a tick plays after it, because a tick that was due at level 7 comes directly
; after the window. Then come the other rows up to the last one, and those
; before the place.
ymxr_lpstart:   btst    #5,d2
                bne.s   .start
                cmp.w   LP_COUNT(a5),d0
                bne.s   .start
                tst.b   FX_SHAPE(a3)
                bpl.s   .start
                move.l  a4,FX_FIRST(a3)
                move.w  (a3),d3                 ; FX_TARGET
                addq.w  #1,d0
                bra.w   ymxr_lprows
.start:         moveq   #0,d3
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                btst    #5,d2
                bne.s   .at
                movea.w d1,a2
                bsr.w   ymxr_runrow
                moveq   #1,d4
                add.w   d0,d4
                bsr.w   ymxr_rem
.at:            cmp.w   LP_COUNT(a5),d0
                beq.s   .closed
                move.w  d0,LP_COUNT(a5)
                moveq   #SQ_OTHER,d4
                mulu    d0,d4                   ; from row 0 to the last row
                move.w  LP_LAST(a5),d5
                move.w  d4,LP_LAST(a5)
                lea     SQ_AIM+2(a5),a2
                move.l  (a2,d5.w),-(sp)         ; the write for row 0
                move.l  LP_AIM(a5),(a2,d5.w)
                move.l  (a2,d4.w),LP_AIM(a5)
                move.l  (sp)+,(a2,d4.w)
.closed:        move.l  a4,FX_FIRST(a3)
                movea.w d1,a2
                tst.w   d3
                bne.s   .inside
                move.l  a5,(a2)                 ; at row 0
                move.w  d0,d5
                subq.w  #1,d5                   ; the rows after the first two
                move.w  (a3),d3                 ; FX_TARGET
                moveq   #2,d0
                bsr.s   ymxr_lprows
                move.w  (sp)+,sr
                st      FX_SHAPE(a3)
                move.w  d5,d0
                bra.s   ymxr_lprows
.inside:        move.l  a5,d1                   ; the handler of row 0
                move.w  d3,d5                   ; the rows before the place,
                swap    d5
                sub.w   d3,d0
                move.w  d0,d5                   ; and those after it
                adda.w  d3,a4
                mulu    #SQ_OTHER,d3
                adda.l  d3,a5
                move.l  a5,(a2)
                move.w  (a3),d3                 ; FX_TARGET
                moveq   #2,d0
                subq.w  #1,d5
                bcc.s   .two
                moveq   #1,d0                   ; the last row, and then row 0
.two:           bsr.s   ymxr_lprows
                tst.w   d5
                bpl.s   .written
                movea.l d1,a5
                movea.l FX_FIRST(a3),a4
                moveq   #1,d0
                bsr.s   ymxr_lprows
                sub.l   #$10000,d5
.written:       move.w  (sp)+,sr
                st      FX_SHAPE(a3)
                move.w  d5,d0
                bmi.s   .before                 ; from row 1 on
                bsr.s   ymxr_lprows
                movea.l d1,a5
                movea.l FX_FIRST(a3),a4
.before:        swap    d5
                move.w  d5,d0
; ymxr_lprows: writes d0 rows from a4 on, each with the register, into the
; handlers from a5 on. The register is in the high byte of d3. A mapped row
; keeps its marker (SPEC.md 2.1.5). a0 is the workspace and a3 the record of
; the effect. d0, d4, a4, a5 and the low byte of d3 are clobbered. On return a2
; is the select register of the chip.
ymxr_lprows:
                .if     YMXR_MAP
                moveq   #0,d4
                move.b  FX_RUN(a3),d4
                bne.s   .mapped
                .endif
                bra.s   .next
.row:           move.b  (a4)+,d3
                movep.w d3,SQ_SEL(a5)
                lea     SQ_OTHER(a5),a5
.next:          dbra    d0,.row
.done:          lea     YM_SELECT.w,a2
                rts
                .if     YMXR_MAP
.mapped:        movea.l WS_TRANS(a0),a2         ; as in ymxr_tab
                add.w   d4,d4
                add.w   d4,d4
                adda.l  -2(a2,d4.w),a2
                moveq   #0,d4
                bra.s   .mnext
.mrow:          move.b  (a4)+,d4
                bmi.s   .marked
                move.b  2(a2,d4.w),d3
.mput:          movep.w d3,SQ_SEL(a5)
                lea     SQ_OTHER(a5),a5
.mnext:         dbra    d0,.mrow
                bra.s   .done
.marked:        and.w   #$7F,d4
                move.b  2(a2,d4.w),d3
                tas     d3
                bra.s   .mput
                .else
                RUNROW
                .endif
                ENDPIECE loop_6
