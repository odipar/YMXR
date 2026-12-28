; cut.S - sources that run under a cut (SPEC.md 1.11): the rows of the
; running cut, the loop of the counted handler, and a start, a recut and
; a reset of the place with a cut. YMXR.S includes this file if YMXR_MAP
; is 1.
;
; With a cut from 1 to 127, a start or a recut runs the counted kind for
; the columns of the source, through the identity or the mapping. Such a
; handler does not test a marker. It ends a pass when its place is at
; the last row, which is the last row L of the cut here, and its loop
; cells are at the loop row of the cut (TICKC and TICKW, ticks.S; the
; counted kinds of the lookup, lookup_ticks.S). It writes each byte of a
; marked source as it is, with its marker bit. Through a mapping it
; therefore reads the page of the marked form. In the record, a marked
; source on a counted kind has shape 7 to 9, for one to three columns
; (equates.S).

; These routines are the piece cut_1 of the cut block. A link keeps it
; if it keeps the cut piece of an effect (doc/LINKER.md).
                PIECE   cut_1

; The descriptor of a kind has KD_SIZE bytes. This is 32, so that a
; shift can multiply by it.
KD_SHIFT        equ     5
                .if     KD_SIZE<>(1<<KD_SHIFT)
                .error  "a kind's descriptor is not 1 << KD_SHIFT bytes"
                .endif

; Returns the rows F and L of a cut in d0 and d1. ymxr_xcut does this
; for the running cut of the record a3, and ymxr_xrows for cut d0. The
; rows come from the cut index, which the bound tune has at the offset
; in its field at 28 (BINARIES.md 1.2): a word U, and then for each cut
; a long for the first row and a long for the last. a1 is clobbered.
ymxr_xcut:      moveq   #0,d0
                move.b  FX_CRUN(a3),d0
ymxr_xrows:     movea.l WS_TUNE(a0),a1
                adda.l  TF_CUTS(a1),a1
                lsl.w   #3,d0
                move.l  -2(a1,d0.w),d1          ; L, at 8n - 2 for cut n
                move.l  -6(a1,d0.w),d0          ; F
                rts

; Returns the first row of the running source in a4, from the record a3.
; It is the lowest of the addresses of row 0 of its columns, FX_FIRST to
; FX_FIRST3, as many as the shape has. It need not be FX_FIRST, because
; a handler of several columns writes the columns in the order of the
; map of the target. d0 is clobbered.
ymxr_xhead:     movea.l FX_FIRST(a3),a4
                moveq   #0,d0
                move.b  FX_SHAPE(a3),d0
                bmi.s   .one                    ; a square
                move.b  .cols(pc,d0.w),d0       ; the columns less 1
                beq.s   .one
                cmpa.l  FX_FIRST2(a3),a4
                bls.s   .two
                movea.l FX_FIRST2(a3),a4
.two:           subq.b  #1,d0
                beq.s   .one
                cmpa.l  FX_FIRST3(a3),a4
                bls.s   .one
                movea.l FX_FIRST3(a3),a4
.one:           rts
                .if     YMXR_BUFFERED
.cols:          dc.b    0,0,1,2,0,1,2,0,1,2,1   ; by FX_SHAPE, 0 to 10, 10
                                                ; the buffered player's
                                                ; target of a sync
                .even
                .else
.cols:          dc.b    0,0,1,2,0,1,2,0,1,2     ; by FX_SHAPE, 0 to 9
                .endif

; Returns the loop row for the cut from F to L, in d0 and d1, of the
; source whose first row is a4 (SPEC.md 1.11.4). d3 becomes row RR if
; that is in the cut, and row F if it is not, or -1 if the source plays
; once.
ymxr_xpass:     move.l  DT_REPEAT-DT_PAYLOAD(a4),d3     ; RR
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

; Writes the operands of a counted kind for a cut. The caller has masked
; the timer of the effect (effect.S, MASK). a5 is the handler, and the
; descriptor a2 describes it.
;
; Each column gets its place at row d3 and its loop cell at row d5, or 0
; if d5 is -1. They are counted from row 0 of the column, which is in
; the record a3 (FX_FIRST, FX_FIRST2, FX_FIRST3). The handler also gets
; the place of the last row, row d1. This is the word of the first place
; plus d1 less d3. With YMXR_PCREL, a place and a cell are displacements
; from the instruction that reads the column. d0, d4, d6, d7 and a1 are
; clobbered.
ymxr_xput:      movem.l d2/a2,-(sp)
                move.w  KD_COLS(a2),d7
                move.w  KD_CELLS(a2),d4
                lea     FX_FIRST(a3),a1
.col:           move.l  (a1)+,d2                ; the column's row 0
                .if     YMXR_PCREL
; A displacement is a word: row 0 of the column less the address of its
; read. The loop row and the place are added to that.
                move.w  KD_PTR(a2),d0           ; its read
                sub.w   a5,d2
                sub.w   d0,d2
                moveq   #0,d6
                tst.l   d5
                bmi.s   .cell                   ; 0 where it plays once
                move.w  d2,d6
                add.w   d5,d6                   ; the loop row
.cell:          move.w  d6,(a5,d4.w)
                add.w   d3,d2                   ; the place
                move.w  d2,(a5,d0.w)
                .else
                moveq   #0,d0
                move.w  KD_PTR(a2),d0           ; its read
                moveq   #0,d6
                tst.l   d5
                bmi.s   .cell                   ; 0 where it plays once
                move.l  d2,d6
                add.l   d5,d6                   ; the loop row
.cell:          move.l  d6,(a5,d4.w)
                add.l   d3,d2                   ; the place
                move.l  d2,(a5,d0.w)
                .endif
                addq.l  #4,a2
                add.w   #CELL_STRIDE,d4
                dbra    d7,.col
                movea.l 4(sp),a2                ; the descriptor
                move.w  KD_LASTP(a2),d4
                move.w  d1,d0
                sub.w   d3,d0
                add.w   TICK_PTR+PLACE_LO(a5),d0
                move.w  d0,(a5,d4.w)            ; the last row's place
                move.w  KD_CELLS(a2),d4         ; the loop word, before the
                tst.l   d5                      ; first loop cell
                bpl.s   .loop
                move.w  KD_ONCEW(a2),-2(a5,d4.w)
                bra.s   .head
.loop:          move.w  #LOOPW,-2(a5,d4.w)
.head:          movem.l (sp)+,d2/a2
                rts

; Returns the fill kind for lookup kind d2 in d5. d0 is the shape in the
; record, and d1 the first register. For a marked source, shape 7 to 9,
; it is the form with the marker if the kind maps the column of the
; marker, as in the marked kind for these columns. For a counted source
; it is the plain page, or the one with the bits of the ports on setR7
; (ymxr_lstart).
ymxr_xfill:     moveq   #0,d5
                cmp.b   #7,d0
                bcs.s   .counted
                move.b  .mirror(pc,d2.w),d5
                rts
.counted:       cmp.w   #1,d2
                bne.s   .done
                cmp.b   #7,d1
                bne.s   .done
                moveq   #2,d5
.done:          rts
.mirror:        dc.b    0,1,0,0,0,0,1,0,1,0     ; lc, le and lg map the marker

; Finds the page byte for the lookup instance a5 of kind d2, which the
; descriptor a2 describes, in bank d4 of effect d6, for fill kind d5.
; ymxr_page finds the page or fills one. Its number is added to the page byte
; of page 0 of the instance. The result goes into d0 and FX_LCUR. This also
; sets the cache in the record, which a remap from one transformation to
; another reads (equates.S). a3 is the record.
ymxr_xpage:     movem.l d1/a4,-(sp)
                bsr     ymxr_page               ; d0 the page
                moveq   #0,d1
                move.b  d5,d1
                add.w   d1,d1
                add.w   d1,d1
                move.l  FX_LMAPS(a3,d1.w),FX_LMAP(a3)
                move.b  d5,FX_LKEY+1(a3)
                .if     YMXR_DEFER
                move.b  d4,FX_LBANK(a3)
                move.w  d4,d1
                lsl.w   #2,d1
                add.w   d6,d1
                .else
                move.w  d6,d1
                .endif
                mulu    #LOOK_KINDS,d1
                add.w   d2,d1
                lea     ymxr_htab(pc),a4
                move.b  (a4,d1.w),d1
                move.b  d1,FX_LHIGH(a3)
                add.b   d1,d0                   ; the page byte
                move.b  d0,FX_LCUR(a3)
                move.w  KD_PAGE(a2),d1
                lea     (a5,d1.w),a4
                move.l  a4,FX_LBYTE(a3)
                movem.l (sp)+,d1/a4
                rts

; Writes the operands of the counted kind of one column for a cut, as
; ymxr_xput does. In the instance a5, the place becomes row d0 and the
; loop cell row d3, or 0 if d3 is -1. Row 0 is at a4. The place of the
; last row becomes that of row L, which is in d1. d1 and d4 are
; clobbered.
                .macro  KPUT1
                sub.l   d0,d1                   ; the rows past the place
                move.l  a4,d4
                add.l   d0,d4                   ; the place
                .if     YMXR_PCREL
                sub.l   a5,d4
                sub.w   #TICKC_PTR,d4
                move.w  d4,TICKC_PTR(a5)
                .else
                move.l  d4,TICKC_PTR(a5)
                .endif
                add.w   d4,d1
                move.w  d1,TICKC_LASTP(a5)      ; the last row's place
                moveq   #0,d1                   ; the loop cell, 0 where the
                tst.l   d3                      ; source plays once
                bmi.s   .cell\~
                move.l  a4,d1
                add.l   d3,d1
                .if     YMXR_PCREL
                sub.l   a5,d1
                sub.w   #TICKC_PTR,d1
                .endif
.cell\~:
                .if     YMXR_PCREL
                move.w  d1,TICKC_CELL(a5)
                .else
                move.l  d1,TICKC_CELL(a5)
                .endif
                LOOPHD  TICKC_CELL,TICKC_ONCEW
                .endm

; Returns the rows F and L of the running cut of the record a3 in d0 and
; d1, from the cut index, as ymxr_xcut does. The cut is 1 to 127, because
; the index does not have rows for cut 0. a2 is clobbered.
                .macro  XROWS
                moveq   #0,d0
                move.b  FX_CRUN(a3),d0
                movea.l WS_TUNE(a0),a2
                adda.l  TF_CUTS(a2),a2
                lsl.w   #3,d0
                move.l  -2(a2,d0.w),d1          ; L
                move.l  -6(a2,d0.w),d0          ; F
                .endm

; Returns the loop row in d3 for the cut from F to L, in d0 and d1, or
; -1 if the source plays once (ymxr_xpass). Row 0 of the source is at
; a2.
                .macro  XLOOP
                move.l  DT_REPEAT-DT_PAYLOAD(a2),d3     ; RR
                cmp.l   DT_ROWS-DT_PAYLOAD(a2),d3
                beq.s   .once\~
                cmp.l   d0,d3
                bcs.s   .first\~
                cmp.l   d1,d3
                bls.s   .loop\~
.first\~:       move.l  d0,d3
                bra.s   .loop\~
.once\~:        moveq   #-1,d3
.loop\~:
                .endm

; The next four routines are for the player without the ring. The
; buffered player has routines of buffer.S instead.
                .if     YMXR_BUFFERED=0

; Starts a source with a cut from 1 to 127, for the frame code of an
; effect (_xcut). a3 is the record, which already has the running cut
; and the running mapping. a5 is the counted instance of the effect for
; one column in bank 0, d1 the source and d2 the control byte. d4 has
; the address of the vector in its high word and the effect in its low
; word.
;
; A source of one column through the identity runs that instance. A
; source of two or three columns through the identity runs env or cwide,
; the counted kinds of the identity for these. Their instance for the
; effect, in bank 0, comes from the descriptor of the kind (.wide).
; Every other source is started by ymxr_kstartr.
;
; If the row sets bit 5, the place is row F. Otherwise it is the row
; where the running handler is, modulo R, or row F if that row is
; outside the cut. The timer is masked (effect.S, MASK) from the read of
; that row to the write of the vector.
;
; Returns the handler in a5, the record in a3, and the address of the
; select register of the YM in a2. d0, d1, d3 to d5 and a4 are
; clobbered.
ymxr_kone:      tst.b   FX_RUN(a3)
                bne.w   ymxr_kstartr            ; through the mapping
                move.w  d1,d0
                lsl.w   #3,d0
                move.l  WS_SOURCES-4(a0,d0.w),d3    ; the cell, or the tag
                moveq   #7,d5                   ; marked: a cell, a square,
                cmp.l   #-2,d3                  ; -1, or one row, -2
                bge.s   .one
                moveq   #4,d5                   ; counted, of one column
                cmp.l   #-5,d3
                bne.w   .wide                   ; several columns
.one:           movea.l WS_SOURCES-8(a0,d0.w),a4    ; its first row
.rows:          XROWS
                movea.l a4,a2
                XLOOP
                swap    d4                      ; the vector's address, and
                lea     ymxr_masks-$110(pc),a2  ; then the bit of its timer
                adda.w  d4,a2                   ; (MASKOF)
                swap    d4
                move.w  (a2)+,d4
                movea.w (a2),a2
                swap    d5                      ; the shape, kept
                MASK    d4,(a2),d5
                swap    d5
                move.w  d4,-(sp)                ; for UNMASKP
                move.w  a2,-(sp)
                swap    d4
                movea.w d4,a2                   ; the vector's address
                btst    #5,d2
                bne.s   .placed                 ; row F
                movem.l d0-d1/d3/d5/a2,-(sp)
                bsr     ymxr_runrow             ; the running row
                move.l  DT_ROWS-DT_PAYLOAD(a4),d4
                bsr     ymxr_rem                ; modulo R
                move.l  d3,d4
                movem.l (sp)+,d0-d1/d3/d5/a2
                cmp.l   d0,d4
                bcs.s   .placed                 ; outside the cut: row F
                cmp.l   d1,d4
                bhi.s   .placed
                move.l  d4,d0
.placed:        tst.b   d5
                bmi.w   .columns                ; several columns
                move.b  FX_TARGET(a3),TICKC_SEL(a5)
                KPUT1
                move.l  a5,(a2)                 ; the vector
                UNMASKP d4,a2
                move.l  a4,FX_FIRST(a3)
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                move.b  d5,FX_SHAPE(a3)
                sf      FX_LOK(a3)
                lea     YM_SELECT.w,a2
                rts
; A source of several columns. d3 is the tag from init.S: -3 or -4 for a
; marked source of two or three columns, and -6 or -7 for a counted one.
; This sets the shape in d5 with bit 7 set, the number of columns less 1
; in d7, the stride in d6, the descriptor of the kind in a6, the
; instance in a5, and the row of ymxr_wide for the target in a1. It then
; goes on with the rows and the place above.
.wide:          movem.l d6-d7/a1/a6,-(sp)
                neg.w   d3                      ; 3, 4, 6 or 7
                move.w  d3,d5
                add.w   #$85,d5                 ; marked: the shape, 8 or 9
                cmp.w   #5,d3
                bcs.s   .marked
                subq.w  #6,d5                   ; counted: 5 or 6
                subq.w  #3,d3
.marked:        moveq   #0,d7
                move.w  d3,d7
                subq.w  #2,d7                   ; the columns less 1
                movea.l WS_SOURCES-8(a0,d0.w),a4    ; its first row
                lea     WS_WIDE(a0),a1
                moveq   #0,d6
                move.w  -4(a1,d0.w),d6          ; the stride of its columns;
                bclr    #0,d6                   ; its bit 0, the coarse half
                beq.s   .even                   ; changes (init.S), in bit 31
                bset    #31,d7                  ; of d7
.even:
                lea     ymxr_kinds+(14<<KD_SHIFT)(pc),a6    ; env's
                cmp.w   #1,d7                   ; descriptor, and cwide's
                beq.s   .kind                   ; past it
                lea     KD_SIZE(a6),a6
.kind:          move.w  d4,d1
                add.w   d1,d1
                move.w  KD_AT(a6,d1.w),d1       ; the effect's instance
                lea     ymxr_tick0(pc),a5
                adda.w  d1,a5
                moveq   #0,d1
                move.b  FX_TARGET(a3),d1
                sub.w   #14,d1                  ; the targets of several
                lsl.w   #3,d1                   ; registers begin at 14
                lea     ymxr_wide(pc),a1
                adda.w  d1,a1                   ; the target's row
                bra.w   .rows
; For each column, the register and the column to read come from the row
; for the target. Row 0 of the column is at the first row of the source
; plus the stride times the number of the column. The place, the loop
; cell and the place of the last row are written as in ymxr_xput. For
; the last row, first the number of rows after the place is written, and
; the word of the first place is added to it at the end.
.columns:       and.b   #$7F,d5
                move.b  d5,FX_SHAPE(a3)
                sub.l   d0,d1                   ; the rows past the place
                move.w  KD_LASTP(a6),d5
                move.w  d1,(a5,d5.w)
                move.l  a2,-(sp)                ; the vector's address
                move.w  d5,-(sp)
                lea     FX_FIRST(a3),a2
                move.w  KD_CELLS(a6),d4
                tst.l   d3                      ; the loop word, before the
                bpl.s   .loop                   ; first loop cell
                move.w  KD_ONCEW(a6),-2(a5,d4.w)
                bra.s   .col
.loop:          move.w  #LOOPW,-2(a5,d4.w)
.col:           move.w  KD_SEL(a6),d5
                move.b  (a1)+,(a5,d5.w)         ; the register
                move.b  (a1)+,d5                ; the column it writes, 0
                move.l  a4,d1                   ; to 2, by the stride
                subq.b  #1,d5
                bcs.s   .row0
                add.l   d6,d1
                subq.b  #1,d5
                bcs.s   .row0
                add.l   d6,d1
.row0:          move.l  d1,(a2)+                ; the column's row 0
                move.w  KD_PTR(a6),d5           ; its read
                .if     YMXR_PCREL
                sub.l   a5,d1                   ; a place and a cell are
                sub.w   d5,d1                   ; displacements from the read
                .endif
                add.l   d0,d1                   ; the place
                .if     YMXR_PCREL
                move.w  d1,(a5,d5.w)
                .else
                move.l  d1,(a5,d5.w)
                .endif
                moveq   #0,d5                   ; the loop cell, 0 where the
                tst.l   d3                      ; source plays once
                bmi.s   .cell
                move.l  d1,d5
                sub.l   d0,d5
                add.l   d3,d5
.cell:
                .if     YMXR_PCREL
                move.w  d5,(a5,d4.w)
                .else
                move.l  d5,(a5,d4.w)
                .endif
                add.w   #CELL_STRIDE,d4
                addq.l  #4,a6
                dbra    d7,.col
                move.w  (sp)+,d5
                move.w  TICK_PTR+PLACE_LO(a5),d1
                add.w   d1,(a5,d5.w)            ; the last row's place
                movea.l (sp)+,a2
                tst.l   d7                      ; the coarse half changes
                bpl.s   .aimed
                WSTART  d5
.aimed:         move.l  a5,(a2)                 ; the vector
                UNMASKP d4,a2
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                sf      FX_LOK(a3)
                movem.l (sp)+,d6-d7/a1/a6
                lea     YM_SELECT.w,a2
                rts

; Starts a source with a cut from 1 to 127 (SPEC.md 4.3 step 3). It uses
; the counted kind for the columns of the source, through the identity
; or the mapping, with the kept target and the rows of the cut.
;
; If the row sets bit 5, the place is row F of the cut. Otherwise it is
; the row where the running handler is, modulo R of this source, or row
; F if that row is outside the cut. ymxr_xput writes the operands. For a
; start in the frame, the running cut is the kept one (_xnow), and the
; mapping is the running one. It uses the handler in bank 0. The timer
; is masked from the read of the place to the write of the vector, as in
; ymxr_kone.
;
; If WS_ARMING is set, this is the armed start (4.8). It then uses the
; cut FX_CUT, the mapping FX_MAP, the place FX_APLACE and the bank
; FX_ABANK, and writes into the mirror of the record. The installer aims
; the vector later, and the timer is not masked.
;
; d1 is the source, d2 the control byte and d4 the effect. Returns the
; handler in a5, the record in a3, and the address of the select
; register of the YM in a2. d0, d1, d3 to d5 and a4 are clobbered.
XS_SHAPE        equ     -2                      ; the shape, 4 to 9
XS_KIND         equ     -4                      ; the kind, in ymxr_kinds
XS_STRIDE       equ     -6                      ; the stride of the columns
XS_PAGE         equ     -8                      ; the page byte
XS_VECTOR       equ     -10                     ; the vector's address
XS_SAFE         equ     -12                     ; $FF: the coarse half changes
ymxr_kstart:    move.w  d4,d0
                mulu    #FX_SIZE,d0
                lea     WS_FX(a0),a3
                adda.w  d0,a3                   ; its record
ymxr_kstartr:   movem.l d2/d6-d7/a1/a6,-(sp)    ; with the record in a3
                link    a6,#XS_SAFE
                move.w  d4,d6                   ; the effect
                lea     ymxr_timers(pc),a2
                move.w  d6,d0
                lsl.w   #3,d0
                move.w  (a2,d0.w),XS_VECTOR(a6)
                lsl.w   #3,d1
                movea.l WS_SOURCES-8(a0,d1.w),a4    ; the source's first row
                move.l  WS_SOURCES-4(a0,d1.w),d0    ; its cell, or its tag
                lea     WS_WIDE(a0),a2
                move.w  -4(a2,d1.w),XS_STRIDE(a6)
; The shape, from the tag that init wrote (init.S): 4 to 6 for a counted
; source of one to three columns, and 7 to 9 for a marked one.
                moveq   #7,d4
                tst.l   d0
                bpl.s   .shaped                 ; marked, of one column
                neg.l   d0
                subq.w  #3,d0
                bmi.s   .shaped                 ; a square, one row
                cmp.w   #2,d0
                bcc.s   .counted
                add.w   d0,d4                   ; marked, of two or three
                addq.w  #1,d4
                bra.s   .shaped
.counted:       subq.w  #3,d4                   ; counted, of one to three
                subq.w  #2,d0
                add.w   d0,d4
.shaped:        move.w  d4,XS_SHAPE(a6)
; The kind: the counted kind of the identity for these columns, or that
; of the lookup, which depends on the target if the source has several
; columns (ymxr_kindof).
                moveq   #0,d0
                move.b  FX_RUN(a3),d0
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)
                beq.s   .run
                move.b  FX_MAP(a3),d0
.run:
                .endif
                move.w  d4,d7
                subq.w  #4,d7
                cmp.w   #3,d7
                bcs.s   .cols
                subq.w  #3,d7                   ; the columns less 1
.cols:          moveq   #0,d5
                tst.b   d0
                bne.s   .look
                move.b  .ident(pc,d7.w),d5
                bra.s   .kind
.look:          move.b  .lookup(pc,d7.w),d5
                cmp.w   #1,d7
                bcs.s   .kind                   ; one column
                bne.s   .three
                cmp.b   #22,FX_TARGET(a3)       ; setNoiseX maps its first
                bcs.s   .kind                   ; write
                addq.w  #1,d5
                bra.s   .kind
.three:         cmp.b   #21,FX_TARGET(a3)       ; setVoiceX its middle one
                beq.s   .kind
                addq.w  #1,d5
                bra.s   .kind
.ident:         dc.b    11,14,15,0              ; cnt, env, cwide
.lookup:        dc.b    1,6,8,0                 ; lc, le, lg
.kind:          move.w  d5,XS_KIND(a6)
                move.w  d5,d0
                lsl.w   #KD_SHIFT,d0
                lea     ymxr_kinds(pc),a2
                adda.w  d0,a2                   ; its descriptor
                move.w  d6,d0
                add.w   d0,d0
                move.w  (a2,d0.w),d0            ; KD_AT, the effect's instance
                lea     ymxr_tick0(pc),a5
                adda.w  d0,a5
                moveq   #0,d4                   ; in bank 0, or the arming's
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)
                beq.s   .bank
                tst.w   FX_ABANK(a3)
                beq.s   .bank
                adda.w  #BANK,a5
                moveq   #1,d4
.bank:
                .endif
                sf      FX_LOK(a3)
                cmp.w   #LOOK_KINDS,d5
                bcc.s   .paged                  ; through the identity
                move.l  d2,-(sp)
                move.w  d5,d2
                move.w  XS_SHAPE(a6),d0
                move.b  FX_TARGET(a3),d1
                bsr     ymxr_xfill
                bsr     ymxr_xpage
                move.b  d0,XS_PAGE(a6)
                move.l  (sp)+,d2
; The rows F and L of the cut, and its loop.
.paged:         moveq   #0,d0
                move.b  FX_CRUN(a3),d0
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)
                beq.s   .cut
                move.b  FX_CUT(a3),d0
.cut:
                .endif
                movea.l WS_TUNE(a0),a1          ; F and L (ymxr_xrows)
                adda.l  TF_CUTS(a1),a1
                lsl.w   #3,d0
                move.l  -2(a1,d0.w),d1
                move.l  -6(a1,d0.w),d0
                move.l  DT_REPEAT-DT_PAYLOAD(a4),d5 ; the loop row
                cmp.l   DT_ROWS-DT_PAYLOAD(a4),d5   ; (ymxr_xpass)
                beq.s   .xonce
                cmp.l   d0,d5
                bcs.s   .xfirst
                cmp.l   d1,d5
                bls.s   .xrow
.xfirst:        move.l  d0,d5
.xrow:          bra.s   .xpass
.xonce:         moveq   #-1,d5
.xpass:         move.l  d0,d3                   ; row F where the row resets
                .if     YMXR_DEFER              ; the place, or the arming's
                tst.b   WS_ARMING(a0)
                beq.s   .now
                move.l  FX_APLACE(a3),d3
                lea     ARMOFF(a3),a3           ; into the mirror
                bra.s   .placed
.now:
                .endif
                move.w  XS_VECTOR(a6),d4
                MASKOF  d4,d4,a1
                MASK    d4,(a1),d6
                move.w  d4,-(sp)                ; for UNMASKP
                move.w  a1,-(sp)
                btst    #5,d2
                bne.s   .placed
                movem.l d0/d5/a2,-(sp)
                movea.w XS_VECTOR(a6),a2
                bsr     ymxr_runrow             ; the running row
                move.l  DT_ROWS-DT_PAYLOAD(a4),d4
                bsr     ymxr_rem                ; modulo R
                movem.l (sp)+,d0/d5/a2
                cmp.l   d0,d3
                bcs.s   .outside
                cmp.l   d1,d3
                bls.s   .placed
.outside:       move.l  d0,d3
; The register and row 0 of each column, from the row for the target in
; ymxr_wide if the source has several, and then ymxr_xput.
.placed:        sf      XS_SAFE(a6)
                tst.w   d7
                bne.s   .several
                move.b  FX_TARGET(a3),TICK_SEL(a5)
                move.l  a4,FX_FIRST(a3)
                bra.s   .put
.several:       bclr    #0,XS_STRIDE+1(a6)      ; as init found it
                sne     XS_SAFE(a6)
                moveq   #0,d0
                move.b  FX_TARGET(a3),d0
                sub.w   #14,d0
                lsl.w   #3,d0
                lea     ymxr_wide(pc),a1
                adda.w  d0,a1
                moveq   #0,d2                   ; four bytes a column
.col:           move.w  KD_SEL(a2,d2.w),d0
                move.b  (a1)+,(a5,d0.w)         ; the register
                moveq   #0,d0
                move.b  (a1)+,d0                ; the column it writes, 0 to
                beq.s   .c0                     ; 2, by the stride
                moveq   #0,d4
                move.w  XS_STRIDE(a6),d4
                subq.b  #1,d0
                beq.s   .c1
                add.l   d4,d4
.c1:            move.l  d4,d0
.c0:            add.l   a4,d0
                move.l  d0,FX_FIRST(a3,d2.w)
                addq.w  #4,d2
                dbra    d7,.col
.put:           bsr     ymxr_xput
                cmp.w   #LOOK_KINDS,XS_KIND(a6)
                bcc.s   .aim
                move.w  KD_PAGE(a2),d0
                move.b  XS_PAGE(a6),(a5,d0.w)   ; the page byte
.aim:           tst.b   XS_SAFE(a6)
                beq.s   .first
                WSTART  d0
.first:
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)
                bne.s   .armed
                .endif
                movea.w XS_VECTOR(a6),a1
                move.l  a5,(a1)                 ; the vector
                UNMASKP d4,a1
                cmp.w   #LOOK_KINDS,XS_KIND(a6) ; the cache of a lookup
                scs     FX_LOK(a3)              ; instance in force
.armed:         move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                move.b  XS_SHAPE+1(a6),FX_SHAPE(a3)
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)
                beq.s   .record
                lea     -ARMOFF(a3),a3          ; the record, past its mirror
.record:
                .endif
                unlk    a6
                movem.l (sp)+,d2/d6-d7/a1/a6
                lea     YM_SELECT.w,a2
                rts

; Changes the cut of a running source (SPEC.md 4.3.2). The kept cut
; becomes the running one. The source moves to the counted kind for its
; columns, with its running mapping and registers. It goes on at the row
; where it is if the new cut has that row, and at row F otherwise.
; ymxr_xput writes the operands. With cut 0 the rows are 0 to R - 1. A
; recut from cut 0 to cut 0 leaves the handler as it is, and before the
; first start there is no source to cut.
;
; The timer is masked (effect.S, MASK) from the read of the running row
; to the write of the vector, except in .fone, which is short and runs
; at level 7.
;
; If a start is still pending after ymxr_pend has settled the record,
; the timer is masked from then on, even if the recut has to fill a
; page. The switch is then either before the recut or after it. The hook
; (ymxr_rehook) and the armed place (ymxr_xplace) follow the new cut.
;
; If no start is pending, these cases are faster:
;
; - a square with a cut of both its rows, and a source of one row with
;   any cut, keep their handler, and only the running cut changes
;   (.fkeep);
; - a source of one column through the identity moves to the instance in
;   a5 (.fone);
; - a marked source of two or three columns through the identity moves
;   to env or cwide, the counted kinds of the identity for these
;   (.fwide);
; - a source that already runs a counted kind is changed in its handler
;   (.within).
;
; .fone and .fwide use bank 0, as a start in the frame does, since the
; other bank does not have an armed handler then. Every other recut uses
; the running bank (.general).
;
; This is for the frame code of an effect (_xunset). a3 is the record,
; a5 the counted instance of the effect for one column in bank 0, and d4
; the effect. d0, d1, d4, d5, a4 and a5 are clobbered, and a2 is the
; address of the select register of the YM on return.
XR_EFFECT       equ     -2                      ; the effect
XR_VECTOR       equ     -4                      ; its vector's address
XR_OLD          equ     -5                      ; the running shape
XR_SHAPE        equ     -6                      ; the counted kind's shape
XR_KIND         equ     -8                      ; the counted kind
XR_RUNNING      equ     -10                     ; the running kind, or -1
XR_PAGE         equ     -12                     ; the page byte
XR_BANK         equ     -14                     ; the running bank, 0 or 1
XR_MASK         equ     -18                     ; the bit to set again, and the
                                                ; mask register
ymxr_recut:     lea     ymxr_park(pc),a4
                cmpa.l  FX_FIRST(a3),a4
                beq.w   .none                   ; no source to cut yet
                .if     YMXR_DEFER
                tst.b   FX_PENDING(a3)
                bne.w   .general                ; a start pending
                .endif
                move.b  FX_CRUN(a3),d0
                or.b    FX_CUT(a3),d0
                beq.w   .none                   ; cut 0 to cut 0
                move.b  FX_SHAPE(a3),d5         ; the square's handler and
                bmi.s   .fwhole                 ; the one-row source's stay
                cmp.b   #1,d5                   ; where the cut is the whole
                beq.s   .fkeep                  ; table, which every cut of a
.fclass:        tst.b   FX_RUN(a3)              ; source of one row is
                bne.s   .fkind                  ; through the mapping
                tst.b   d5                      ; one column: the general
                beq.s   .fone                   ; handler, a square, and the
                bmi.s   .fone                   ; counted kind of one column,
                cmp.b   #7,d5                   ; marked or counted
                beq.s   .fone
                cmp.b   #4,d5
                beq.s   .fone
                bcs.w   .fwide                  ; two or three columns, 2 or 3
.fkind:         cmp.b   #4,d5                   ; a counted kind, shape 4 to
                blt.w   .general                ; 9, already: .within; a
                                                ; square is -1
                bra.w   .within
.fwhole:        moveq   #0,d0                   ; a square's cut of rows 0
                move.b  FX_CUT(a3),d0           ; and 1, and cut 0, its whole
                beq.s   .fkeep                  ; table
                movea.l WS_TUNE(a0),a4
                adda.l  TF_CUTS(a4),a4
                lsl.w   #3,d0
                tst.l   -6(a4,d0.w)             ; F
                bne.s   .fclass
                moveq   #1,d1
                cmp.l   -2(a4,d0.w),d1          ; L
                bne.s   .fclass
.fkeep:         move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs, on the
                rts                             ; handler that runs
.fone:          move.l  d3,-(sp)
                move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs
                lea     ymxr_timers(pc),a4
                lsl.w   #3,d4
                move.w  (a4,d4.w),d4            ; the vector's address
                movea.w d4,a4
                movea.l (a4),a4                 ; the running handler
                XROWS
                movea.l FX_FIRST(a3),a2         ; row 0
                move.l  DT_ROWS-DT_PAYLOAD(a2),FX_ROWS(a3)
                tst.b   FX_CRUN(a3)
                bne.s   .fcut
                moveq   #0,d0                   ; cut 0: rows 0 to R - 1
                move.l  FX_ROWS(a3),d1
                subq.l  #1,d1
.fcut:          XLOOP
                move.w  d4,-(sp)                ; the vector's address
                move.w  sr,-(sp)
                ori.w   #$0700,sr
; The running row and register. A square has its row in bit 7 of its
; immediate. Every other handler has them at TICK_PTR and TICK_SEL.
                moveq   #0,d4
                tst.b   d5
                bpl.s   .fsteps
.fsquare:       move.b  SQ_SEL(a4),TICKC_SEL(a5)
                tst.b   SQ_VAL(a4)
                bpl.s   .frow
                moveq   #1,d4
                bra.s   .frow
.fsteps:        move.b  TICK_SEL(a4),TICKC_SEL(a5)
                .if     YMXR_PCREL
                move.w  TICK_PTR(a4),d4
                lea     TICK_PTR(a4,d4.w),a4
                move.l  a4,d4
                .else
                move.l  TICK_PTR(a4),d4
                .endif
                sub.l   FX_FIRST(a3),d4         ; its row number
.frow:          cmp.l   d0,d4                   ; the place: the running
                bcs.s   .fplaced                ; row where the cut includes
                cmp.l   d1,d4                   ; it, and row F where it
                bhi.s   .fplaced                ; excludes it
                move.l  d4,d0
.fplaced:       movea.l FX_FIRST(a3),a4         ; row 0
                KPUT1
                movea.w 2(sp),a2
                move.l  a5,(a2)                 ; the vector
                move.w  (sp)+,sr
                addq.l  #2,sp
                cmp.b   #4,d5                   ; a counted source's shape,
                beq.s   .fshape                 ; and a marked one's 7
                moveq   #7,d5
.fshape:        move.b  d5,FX_SHAPE(a3)
                sf      FX_LOK(a3)
                move.l  (sp)+,d3
                lea     YM_SELECT.w,a2
.none:          rts
; Moves a marked source of two or three columns through the identity,
; shape 2 or 3, from the handler for its columns to env or cwide in bank
; 0, as .general would. The register of each column comes from the
; running handler, at the offsets in the descriptor of the running kind.
; The place, the loop cell and the place of the last row are written as
; in ymxr_xput.
.fwide:         movem.l d2-d3/d6-d7/a1/a6,-(sp)
                move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs
                lea     ymxr_kinds+(12<<KD_SHIFT)(pc),a1    ; two's, the
                lea     ymxr_kinds+(14<<KD_SHIFT)(pc),a6    ; running kind,
                moveq   #1,d7                   ; and env's; the columns less 1
                cmp.b   #2,d5
                beq.s   .fw2
                lea     KD_SIZE(a1),a1          ; three's and cwide's
                lea     KD_SIZE(a6),a6
                moveq   #2,d7
.fw2:           add.w   d4,d4
                move.w  KD_AT(a6,d4.w),d0       ; the effect's instance
                lea     ymxr_tick0(pc),a5
                adda.w  d0,a5
                lea     ymxr_timers(pc),a2
                add.w   d4,d4
                add.w   d4,d4
                move.w  (a2,d4.w),d2            ; the vector's address
                bsr     ymxr_xhead              ; the source's first row
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                moveq   #0,d0                   ; rows 0 to R - 1 under cut
                move.l  DT_ROWS-DT_PAYLOAD(a4),d1   ; 0, and F to L of the
                subq.l  #1,d1                   ; cut under another
                tst.b   FX_CRUN(a3)
                beq.s   .fwrows
                XROWS
.fwrows:        bsr     ymxr_xpass              ; the loop row
                MASKOF  d2,d6,a2                ; d6 keeps the bit to set
                MASK    d6,(a2),d4              ; again
                move.l  d3,-(sp)
                movea.w d2,a2
                bsr     ymxr_runrow             ; the running row
                move.l  d3,d4
                move.l  (sp)+,d3
                cmp.l   d0,d4                   ; the place: the running row
                bcs.s   .fwplace                ; where the cut includes it,
                cmp.l   d1,d4                   ; and row F where it excludes
                bhi.s   .fwplace                ; it
                move.l  d4,d0
.fwplace:       moveq   #7,d5
                add.b   d7,d5
                move.b  d5,FX_SHAPE(a3)         ; 8 or 9
                sub.l   d0,d1                   ; the rows past the place, to
                move.w  KD_LASTP(a6),d5         ; which the first place's word
                move.w  d1,(a5,d5.w)            ; adds below
                move.w  d5,-(sp)
                movea.w d2,a2
                movea.l (a2),a2                 ; the running handler
                WBASE   a2
                lea     FX_FIRST(a3),a4
                move.w  KD_CELLS(a6),d4
                tst.l   d3                      ; the loop word, before the
                bpl.s   .fwloop                 ; first loop cell
                move.w  KD_ONCEW(a6),-2(a5,d4.w)
                bra.s   .fwcol
.fwloop:        move.w  #LOOPW,-2(a5,d4.w)
.fwcol:         move.w  KD_SEL(a1),d5
                move.b  (a2,d5.w),d1            ; the column's register
                move.w  KD_SEL(a6),d5
                move.b  d1,(a5,d5.w)
                move.l  (a4)+,d1                ; the column's row 0
                move.w  KD_PTR(a6),d5           ; its read
                .if     YMXR_PCREL
                sub.l   a5,d1                   ; a place and a cell are
                sub.w   d5,d1                   ; displacements from the read
                .endif
                add.l   d0,d1                   ; the place
                .if     YMXR_PCREL
                move.w  d1,(a5,d5.w)
                .else
                move.l  d1,(a5,d5.w)
                .endif
                moveq   #0,d5                   ; the loop cell, 0 where the
                tst.l   d3                      ; source plays once
                bmi.s   .fwcell
                move.l  d1,d5
                sub.l   d0,d5
                add.l   d3,d5
.fwcell:
                .if     YMXR_PCREL
                move.w  d5,(a5,d4.w)
                .else
                move.l  d5,(a5,d4.w)
                .endif
                add.w   #CELL_STRIDE,d4
                addq.l  #4,a1
                addq.l  #4,a6
                dbra    d7,.fwcol
                move.w  (sp)+,d5
                move.w  TICK_PTR+PLACE_LO(a5),d1
                add.w   d1,(a5,d5.w)            ; the last row's place
                movea.w d2,a2
                WKEEP   a2,a5,a4                ; the vector
                IMROF   d2,a2
                UNMASK  d6,(a2)
                sf      FX_LOK(a3)
                movem.l (sp)+,d2-d3/d6-d7/a1/a6
                lea     YM_SELECT.w,a2
                rts
; Changes the cut of a source that already runs a counted kind, shape 4
; to 9. The handler stays the same, so only its places, its loop cells
; and the place of its last row are written (ymxr_xput). Its registers,
; its page byte, the vector and the cache stay as they are.
.within:        movem.l d3/d6-d7/a1,-(sp)
                move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs
                lea     ymxr_timers(pc),a4
                lsl.w   #3,d4
                move.w  (a4,d4.w),d4            ; the vector's address
                movea.w d4,a4
                movea.l (a4),a5                 ; the running handler
                WBASE   a5
                MASKOF  d4,d7,a1
                bsr     ymxr_kindof             ; d0 the lookup kind, d1 the
                tst.b   FX_RUN(a3)              ; identity's
                bne.s   .wkind
                move.w  d1,d0
.wkind:         move.w  d0,d4
                bsr     ymxr_xhead              ; the running source
                XROWS
                movea.l a4,a2
                tst.b   FX_CRUN(a3)
                bne.s   .wcut
                moveq   #0,d0                   ; cut 0: rows 0 to R - 1
                move.l  DT_ROWS-DT_PAYLOAD(a2),d1
                subq.l  #1,d1
.wcut:          XLOOP
                move.l  d3,d5                   ; the loop row
                lsl.w   #KD_SHIFT,d4
                lea     ymxr_kinds(pc),a2
                adda.w  d4,a2                   ; the descriptor
                MASK    d7,(a1),d3
                .if     YMXR_PCREL              ; the running row, at the
                move.w  TICK_PTR(a5),d3         ; first column's place
                lea     TICK_PTR(a5,d3.w),a4
                move.l  a4,d3
                .else
                move.l  TICK_PTR(a5),d3
                .endif
                sub.l   FX_FIRST(a3),d3
                cmp.l   d0,d3                   ; the place: the running
                bcs.s   .wout                   ; row where the cut includes
                cmp.l   d1,d3                   ; it, and row F where it
                bls.s   .wput                   ; excludes it
.wout:          move.l  d0,d3
.wput:          movea.l a1,a4                   ; ymxr_xput keeps a4
                move.w  d7,-(sp)
                bsr     ymxr_xput
                move.w  (sp)+,d7
                UNMASK  d7,(a4)
                movem.l (sp)+,d3/d6-d7/a1
                lea     YM_SELECT.w,a2
                rts
.general:       movem.l d2-d3/d6-d7/a1-a2/a6,-(sp)
                link    a6,#XR_MASK
                move.w  d4,XR_EFFECT(a6)
                lea     ymxr_timers(pc),a4
                move.w  d4,d0
                lsl.w   #3,d0
                movea.w (a4,d0.w),a4            ; the vector's address
                move.w  a4,XR_VECTOR(a6)
                .if     YMXR_DEFER
; With a start pending, the tick of the switch comes before the test of
; the hook in ymxr_pend, or after the recut. The record may only now have
; its running cut, so the test for cut 0 to cut 0 is here again.
                tst.b   FX_PENDING(a3)
                beq.s   .settled
                move.w  sr,d3
                move.w  #$2700,sr
                moveq   #0,d5
                bsr.w   ymxr_pend
                bne.s   .waits
                move.w  d3,sr                   ; the tick has performed it
.waits:         move.b  FX_CRUN(a3),d0
                or.b    FX_CUT(a3),d0
                beq.w   .same                   ; cut 0 to cut 0
                tst.b   FX_PENDING(a3)
                beq.s   .settled
                move.w  a4,d0
                MASKOF  d0,d0,a1
                MASK    d0,(a1),d5
                movem.w d0/a1,XR_MASK(a6)
                move.w  d3,sr
.settled:
                .endif
                move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs
                movea.l (a4),a4                 ; the running handler
                clr.w   XR_BANK(a6)
                .if     YMXR_DEFER
                lea     ymxr_bank1(pc),a5
                cmpa.l  a5,a4
                bcs.s   .bank
                move.w  #1,XR_BANK(a6)
.bank:
                .endif
; The shape for the counted kind: 7 to 9 for a marked source, and
; unchanged for a counted one. ymxr_kindof then finds the kind for that
; shape. It also finds the running kind, if the running handler steps a
; place, because the registers are read from that.
                moveq   #0,d0
                move.b  FX_SHAPE(a3),d0
                move.b  d0,XR_OLD(a6)
                moveq   #7,d2                   ; a square
                tst.b   d0
                bmi.s   .to
                move.b  .tos(pc,d0.w),d2
                cmp.b   #1,d0
                beq.s   .to
                WBASE   a4
                bra.s   .to
.tos:           dc.b    7,7,8,9,4,5,6,7,8,9
.to:            move.b  d2,XR_SHAPE(a6)
                move.b  d2,FX_SHAPE(a3)
                movea.l a4,a5
                bsr     ymxr_kindof
                tst.b   FX_RUN(a3)
                bne.s   .k1
                move.w  d1,d0
.k1:            move.w  d0,XR_KIND(a6)
                move.b  XR_OLD(a6),FX_SHAPE(a3)
                move.w  #-1,XR_RUNNING(a6)
                move.b  XR_OLD(a6),d0
                bmi.s   .k0                     ; a square, and one row, have
                cmp.b   #1,d0                   ; one register at its select
                beq.s   .k0
                bsr     ymxr_kindof
                tst.b   FX_RUN(a3)
                bne.s   .k0l
                move.w  d1,d0
.k0l:           move.w  d0,XR_RUNNING(a6)
.k0:            move.w  XR_KIND(a6),d0
                lsl.w   #KD_SHIFT,d0
                lea     ymxr_kinds(pc),a2
                adda.w  d0,a2                   ; the descriptor
                move.w  XR_EFFECT(a6),d0
                add.w   d0,d0
                move.w  (a2,d0.w),d0
                lea     ymxr_tick0(pc),a5
                adda.w  d0,a5                   ; the instance
                .if     YMXR_DEFER
                tst.w   XR_BANK(a6)
                beq.s   .inst
                adda.w  #BANK,a5
.inst:
                .endif
                move.b  TICK_SEL(a4),d7         ; the first register: at
                move.b  XR_OLD(a6),d0           ; TICK_SEL where the handler
                bpl.s   .one                    ; steps a place, and at the
                move.b  SQ_SEL(a4),d7           ; select of a square and of
                bra.s   .rsel                   ; one row
.one:           cmp.b   #1,d0
                bne.s   .rsel
                move.b  ONE_SEL(a4),d7
; With a mapping, the page for the form of the source (ymxr_xpage),
; which the instance reads if it is a lookup kind.
.rsel:          cmp.w   #LOOK_KINDS,XR_KIND(a6)
                bcc.s   .paged
                move.w  XR_KIND(a6),d2
                moveq   #0,d0
                move.b  XR_SHAPE(a6),d0
                move.b  d7,d1
                bsr     ymxr_xfill
                move.w  XR_BANK(a6),d4
                move.w  XR_EFFECT(a6),d6
                bsr     ymxr_xpage
                move.w  d0,XR_PAGE(a6)
; The rows F and L of the cut, or 0 and R - 1 for cut 0, and the loop.
.paged:         move.l  a4,-(sp)                ; the running handler
                bsr     ymxr_xhead              ; the running source
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                moveq   #0,d0
                move.l  DT_ROWS-DT_PAYLOAD(a4),d1
                subq.l  #1,d1
                tst.b   FX_CRUN(a3)
                beq.s   .rows
                bsr.w   ymxr_xcut
.rows:          bsr.w   ymxr_xpass              ; the loop row
                move.l  d3,d5
                movea.l (sp)+,a4
                .if     YMXR_DEFER
                tst.b   FX_PENDING(a3)          ; masked above
                bne.s   .masked
                .endif
                move.w  XR_VECTOR(a6),d4
                MASKOF  d4,d4,a1
                MASK    d4,(a1),d6
                movem.w d4/a1,XR_MASK(a6)
.masked:        movem.l d0/d5/a2,-(sp)
                movea.w XR_VECTOR(a6),a2
                bsr     ymxr_runrow             ; the running row
                movem.l (sp)+,d0/d5/a2
                cmp.l   d0,d3                   ; the place: the running row
                bcs.s   .outside                ; where the cut includes it,
                cmp.l   d1,d3                   ; and row F where it excludes
                bls.s   .placed                 ; it
.outside:       move.l  d0,d3
; The registers: the first one, or that of each column from the running
; kind.
.placed:        move.w  KD_COLS(a2),d4
                bne.s   .several
                move.b  d7,TICK_SEL(a5)
                bra.s   .put
.several:       move.w  XR_RUNNING(a6),d0
                lsl.w   #KD_SHIFT,d0
                lea     ymxr_kinds(pc),a1
                adda.w  d0,a1                   ; the running kind's
                moveq   #0,d2                   ; four bytes a column
.col:           move.w  KD_SEL(a1,d2.w),d0
                move.b  (a4,d0.w),d7            ; its register
                move.w  KD_SEL(a2,d2.w),d0
                move.b  d7,(a5,d0.w)
                addq.w  #4,d2
                dbra    d4,.col
.put:           bsr     ymxr_xput
                cmp.w   #LOOK_KINDS,XR_KIND(a6)
                bcc.s   .id
                move.w  KD_PAGE(a2),d0
                move.b  XR_PAGE+1(a6),(a5,d0.w) ; the page byte
.id:
                .if     YMXR_DEFER
                tst.b   FX_PENDING(a3)
                beq.s   .aim
                movea.l a5,a4                   ; the hook on the counted
                move.w  XR_EFFECT(a6),d6        ; kind
                move.w  XR_KIND(a6),d0
                bsr.w   ymxr_rehook
                bsr.w   ymxr_xplace             ; the armed place
.aim:
                .endif
                movea.w XR_VECTOR(a6),a1
                tst.w   KD_COLS(a2)
                beq.s   .column
                WKEEP   a1,a5,a4                ; the vector
                bra.s   .aimed
.column:        move.l  a5,(a1)
.aimed:         movem.w XR_MASK(a6),d0/a1
                UNMASK  d0,(a1)
                move.b  XR_SHAPE(a6),FX_SHAPE(a3)
                sf      FX_LOK(a3)
                cmp.w   #LOOK_KINDS,XR_KIND(a6) ; a lookup instance's cache,
                bcc.s   .kept                   ; in force with no start
                .if     YMXR_DEFER              ; pending
                tst.b   FX_PENDING(a3)
                bne.s   .kept
                .endif
                st      FX_LOK(a3)
.kept:          unlk    a6
                movem.l (sp)+,d2-d3/d6-d7/a1-a2/a6
                rts
                .if     YMXR_DEFER
.same:          move.w  d3,sr
                bra.s   .kept
                .endif

                .if     YMXR_DEFER
; For a recut while a start is pending: moves the place of the armed
; handler (SPEC.md 4.8). Without a reset, that start begins at L + 1 of
; the running cut, so it is now L + 1 of the new cut, modulo R of the
; armed source and inside the armed cut. d1 is L of the new cut. This
; writes the place of each column, and the place of the last row for a
; counted kind. For a square, the installer gets the handler of the row. a3
; is the record, and d6 the effect. The timer of the effect is masked.
ymxr_xplace:    btst    #7,FX_ACUT(a3)
                bne.w   .kept                   ; at its cut's first row
                movem.l d0-d5/a1-a2/a4-a5,-(sp)
                move.l  d1,d3
                addq.l  #1,d3                   ; L + 1
                move.l  FX_ROWS+ARMOFF(a3),d4
                bsr.w   ymxr_rem                ; modulo R of the armed source
                moveq   #0,d0
                move.b  FX_ACUT(a3),d0
                beq.s   .whole
                bsr.w   ymxr_xrows              ; inside its cut
                cmp.l   d0,d3
                bcs.s   .first
                cmp.l   d1,d3
                bls.s   .row
.first:         move.l  d0,d3
                bra.s   .row
.whole:         move.l  d4,d1                   ; rows 0 to R - 1
                subq.l  #1,d1
.row:           move.l  d3,FX_APLACE(a3)
                movea.l FX_ARMED(a3),a5
                move.b  FX_SHAPE+ARMOFF(a3),d5
                bpl.s   .steps
                tst.b   SQ_VAL(a5)              ; a square: the handler of
                bpl.s   .row0                   ; row 0, and from it that of
                lea     -SQ_OTHER(a5),a5        ; the row
.row0:          btst    #0,d3
                beq.s   .sq
                lea     SQ_OTHER(a5),a5
.sq:            move.l  a5,FX_ARMED(a3)
                lea     ymxr_timers(pc),a1
                move.w  d6,d0
                lsl.w   #3,d0
                adda.w  4(a1,d0.w),a1           ; the effect's installer
                move.l  a5,INST_VEC(a1)
                bra.s   .done
.steps:         cmp.b   #1,d5
                beq.w   .done                   ; a source of one row is at 0
                WBASE   a5
                movem.l d1/a3,-(sp)
                lea     ARMOFF(a3),a3           ; the mirror, its kind
                bsr     ymxr_kindof
                tst.b   FX_SELECT(a3)           ; the armed mapping (FX_AMAP)
                bne.s   .kind
                move.w  d1,d0
.kind:          movem.l (sp)+,d1/a3
                lsl.w   #KD_SHIFT,d0
                lea     ymxr_kinds(pc),a2
                adda.w  d0,a2
                move.w  KD_LASTP(a2),d5
                move.w  KD_COLS(a2),d4
                lea     FX_FIRST+ARMOFF(a3),a1
.col:           moveq   #0,d0
                move.w  KD_PTR(a2),d0
                move.l  (a1)+,d2
                add.l   d3,d2                   ; the column's place
                .if     YMXR_PCREL
                sub.l   a5,d2
                sub.l   d0,d2
                move.w  d2,(a5,d0.w)
                .else
                move.l  d2,(a5,d0.w)
                .endif
                addq.l  #4,a2
                dbra    d4,.col
                tst.w   d5
                beq.s   .done
                sub.l   d3,d1                   ; the rows past the place
                add.w   TICK_PTR+PLACE_LO(a5),d1
                move.w  d1,(a5,d5.w)            ; the last row's place
.done:          movem.l (sp)+,d0-d5/a1-a2/a4-a5
.kept:          rts
                .endif
                .endif

; Resets the place in a tune that cuts a source (SPEC.md 4.3 step 6).
; With a cut from 1 to 127, the place of every column becomes row F of
; the running cut, and the place of the last row that of row L, at the
; offsets for the kind of the running handler. With cut 0 it goes on to
; ymxr_widereset. A source of one row does not have a place to reset. a3
; is the record and d3 the effect. d0 to d5, a3 and a5 are clobbered.
ymxr_xreset:    cmp.b   #1,FX_SHAPE(a3)         ; a source of one row is at
                bne.s   .cut                    ; row 0 and moves no place
                rts
.cut:           tst.b   FX_CRUN(a3)
                beq.w   ymxr_widereset
                tst.b   FX_RUN(a3)              ; the counted kind of one
                bne.s   .kinds                  ; column through the
                move.b  FX_SHAPE(a3),d0         ; identity, marked or
                cmp.b   #7,d0                   ; counted
                beq.s   .one
                cmp.b   #4,d0
                bne.s   .kinds
.one:           XROWS
                sub.l   d0,d1                   ; L - F, the rows past row F
                add.l   FX_FIRST(a3),d0         ; row F
                lea     ymxr_timers(pc),a5
                lsl.w   #3,d3
                movea.w (a5,d3.w),a5
                movea.l (a5),a5                 ; the running handler
                .if     YMXR_PCREL
                sub.l   a5,d0
                sub.w   #TICKC_PTR,d0
                .endif
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                .if     YMXR_PCREL
                move.w  d0,TICKC_PTR(a5)
                .else
                move.l  d0,TICKC_PTR(a5)
                .endif
                add.w   d0,d1
                move.w  d1,TICKC_LASTP(a5)      ; the last row's place
                move.w  (sp)+,sr
                lea     YM_SELECT.w,a2
                rts
.kinds:         movem.l d6-d7/a1-a2,-(sp)
                bsr.w   ymxr_xcut               ; F and L
                move.l  d0,d6                   ; row F
                move.l  d1,d7
                sub.l   d0,d7                   ; L - F, the rows past row F
                lea     ymxr_timers(pc),a5
                lsl.w   #3,d3
                movea.w (a5,d3.w),a5
                movea.l (a5),a5                 ; the running handler
                WBASE   a5
                bsr     ymxr_kindof             ; d0 the lookup kind, d1 the
                tst.b   FX_RUN(a3)              ; identity's
                bne.s   .kind
                move.w  d1,d0
.kind:          lsl.w   #KD_SHIFT,d0
                lea     ymxr_kinds(pc),a2
                adda.w  d0,a2
                move.w  KD_LASTP(a2),d5
                move.w  KD_COLS(a2),d4
                lea     FX_FIRST(a3),a1         ; a column's place at row 0
                move.w  sr,-(sp)
                ori.w   #$0700,sr
.col:           moveq   #0,d1
                move.w  KD_PTR(a2),d1
                move.l  (a1)+,d0
                add.l   d6,d0                   ; at row F
                .if     YMXR_PCREL
                sub.l   a5,d0
                sub.l   d1,d0
                move.w  d0,(a5,d1.w)
                .else
                move.l  d0,(a5,d1.w)
                .endif
                addq.l  #4,a2
                dbra    d4,.col
                add.w   TICK_PTR+PLACE_LO(a5),d7 ; every kind a cut runs
                move.w  d7,(a5,d5.w)            ; counts: the last row's place
                move.w  (sp)+,sr
                movem.l (sp)+,d6-d7/a1-a2
                rts
                ENDPIECE cut_1
