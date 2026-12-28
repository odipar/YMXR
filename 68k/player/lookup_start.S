; lookup_start.S - a start with a mapping. YMXR.S includes this and the other
; lookup files after it if YMXR_MAP is 1.

; ymxr_lstart: starts a source with a mapping (SPEC.md 1.10.2).
;
; - a3 is the record, whose FX_RUN has the number of the transformation. d3 is
;   the source, d2 the control byte and d4 the effect.
; - A frame also passes a5, the general lookup handler of the effect, d5, the
;   page byte of page 0, and d1, the address of the vector. It has these as
;   constants.
; - d0, d1, d3 to d5 and a3 to a5 are clobbered. On return a2 is the select
;   register of the chip.
;
; A source that steps a place gets the lookup handler of its kind, in bank 0.
; For the general kind the offsets are constants. For every other kind, the
; description, which has the address of the handler, is read from ymxr_kinds,
; and the page byte from ymxr_htab. The page is the one that the table for the
; fill kind has for the transformation (FX_LMAPS). If there is none, it is the
; fallback page that has it. If neither has it, the one that is not in use is
; filled, with interrupts enabled (ymxr_lfill). The record caches the handler
; (FX_LOK). A square and a source of one row have the mapped values in the
; immediates of their normal handler.
;
; The operands and the vector are written while no tick of the effect can come:
; at level 7 for the general kind, and with the timer masked for the others
; (effect.S, MASK). If the row does not reset the place, the current row is
; also read there, and calculated modulo the length of the new source, because
; a tick could step the place between the read and the write (1.8.4).
;
; For a deferred start (SPEC.md 4.8), ymxr_arm calls this without the
; constants of the frame. It then uses the bank in FX_ABANK, the mapping in
; FX_MAP and the row in FX_APLACE, writes to the mirror of the record, and
; leaves the vector to the installer. It returns the handler in a5 and the
; mirror in a3. If WS_ARMING is 1, it only fills the page, and returns the
; record in a3.
;
; The code of the lookup is in the pieces lookup_1 to lookup_7 of the block
; lookup, and in a player with YMXR_LOOPS in lookup_1 to lookup_11. There the
; start and the remap of a square are lookup_8 and lookup_10, and the code
; after them is lookup_9 and lookup_11. doc/LINKER.md has the contents of each
; piece. A link keeps the block if a tune is of version 10 or has mappings. A
; link with the short loops has loop_4 and loop_6 instead of lookup_8 and
; lookup_10.
                PIECE   lookup_1
ymxr_lstart:    lsl.w   #3,d3                   ; the source's entry
                movea.l WS_SOURCES-8(a0,d3.w),a4    ; its first row
                move.l  WS_SOURCES-4(a0,d3.w),d0    ; its loop cell, or a tag
                bmi.w   .tagged
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)
                bne.w   .armlk
                .endif
; A marked source of one column, in a frame. It uses the general kind and the
; page with entries for the marker. The loop cell becomes a displacement from
; the read of the place. The cache is only written if it was for another
; handler.
.general:       lea     LK_PAGE(a5),a2          ; the page byte's address
                cmpa.l  FX_LBYTE(a3),a2
                beq.s   .lcached
                move.l  a2,FX_LBYTE(a3)
                move.b  d5,FX_LHIGH(a3)
                move.b  #1,FX_LKEY+1(a3)
                move.l  FX_LMAPS+4(a3),FX_LMAP(a3)  ; the marked kind's table
                .if     YMXR_DEFER
                sf      FX_LBANK(a3)
                .endif
.lcached:       move.b  FX_RUN(a3),d4           ; d4.w is this byte: d4 was
                                                ; the effect, which is below
                                                ; 256
                movea.l FX_LMAP(a3),a2
                move.b  0(a2,d4.w),d4           ; its page in the table, or
                beq.s   .lfall                  ; 0 for the fallback
.lpage:         add.b   d4,d5                   ; the page byte
                move.b  d5,FX_LCUR(a3)
                .if     YMXR_BUFFERED
; The buffered player appends the start to the code of the frame (buffer.S,
; ymxr_elk), and that routine returns to the caller.
                bra.w   ymxr_elk
                .else
                .if     YMXR_PCREL              ; the loop cell, 0 where the
                tst.l   d0                      ; source plays once
                beq.s   .lonce
                sub.w   a5,d0
                sub.w   #LK_PTR,d0
.lonce:
                .endif
                move.w  sr,-(sp)
                ori.w   #$0700,sr
ymxr_lkwindow   equ     *                       ; inside the window: the rig's
                                                ; boundary (inside)
                moveq   #0,d3                   ; the place: row 0, or the
                btst    #5,d2                   ; row the running handler is
                bne.s   .lfirst                 ; at modulo R of this source
                movea.w d1,a2
                bsr     ymxr_runrow
                move.l  DT_ROWS-DT_PAYLOAD(a4),d4
                bsr     ymxr_rem
                move.b  FX_LCUR(a3),d5          ; the page byte again
.lfirst:        move.b  FX_TARGET(a3),LK_SEL(a5)
                move.l  a4,FX_FIRST(a3)         ; the place at row 0
                .if     YMXR_PCREL
                move.w  a4,d4
                add.w   d3,d4                   ; the row the place is at
                sub.w   a5,d4
                sub.w   #LK_PTR,d4
                move.w  d4,LK_PTR(a5)
                move.w  d0,LK_CELL(a5)
                .else
                adda.l  d3,a4                   ; the row the place is at
                move.l  a4,LK_PTR(a5)
                move.l  d0,LK_CELL(a5)
                .endif
                LOOPHD  LK_CELL,LK_ONCEW
                move.b  d5,LK_PAGE(a5)          ; the page byte
                movea.w d1,a4
                move.l  a5,(a4)                 ; the vector
                move.w  (sp)+,sr
                clr.b   FX_SHAPE(a3)
                st      FX_LOK(a3)
                lea     YM_SELECT.w,a2          ; past the table's read
                rts
                .endif
; Not in the table: the fallback page in use if it has this transformation
; with entries for the marker, or otherwise the other one, which is filled if
; it does not have it either.
.lfall:         move.b  FX_RUN(a3),FX_LKEY(a3)
                move.w  FX_LKEY(a3),d3
                move.b  FX_USE(a3),d4           ; d4.w is this byte, as above
                add.w   d4,d4
                cmp.w   FX_PAGE(a3,d4.w),d3
                beq.s   .lfound
                eori.w  #2,d4
                cmp.w   FX_PAGE(a3,d4.w),d3
                beq.s   .lfound
                move.l  d5,-(sp)
                move.w  d3,d5
                move.w  d4,d3
                bsr     ymxr_lfill
                move.l  (sp)+,d5
.lfound:        lsr.w   #1,d4
                move.b  d4,FX_USE(a3)
                add.b   FX_LFB(a3),d4           ; past the effect's pages
                bra.w   .lpage
                .if     YMXR_DEFER
.armlk:         moveq   #0,d5                   ; an arming of the general kind
                bra.s   .kind
                .endif
.tagged:        addq.l  #1,d0
                beq     .square
                addq.l  #1,d0
                beq     .one
                exg     d0,d3                   ; d0 the entry, d3 the tag
                lea     WS_WIDE(a0),a2          ; a source of several columns,
                swap    d1                      ; or counted: the stride from
                move.w  -4(a2,d0.w),d1          ; one column to the next, in
                swap    d1                      ; the high word of d1, and its
                move.l  -8(a2,d0.w),d0          ; loop cell
                moveq   #2,d5
                addq.l  #1,d3
                beq.s   .two
                moveq   #4,d5
                addq.l  #1,d3
                beq.s   .three
                moveq   #1,d5                   ; counted, of one column
                addq.l  #1,d3
                beq.s   .kind
                moveq   #6,d5                   ; counted, of two
                addq.l  #1,d3
                beq.s   .two
                moveq   #8,d5                   ; counted, of three
                bra.s   .three
.two:           cmp.b   #22,FX_TARGET(a3)       ; setNoiseX maps its first
                bcs.s   .kind                   ; write, the volume, marked
                addq.w  #1,d5                   ; or counted
                bra.s   .kind
.three:         cmp.b   #21,FX_TARGET(a3)       ; setVoiceX maps its middle
                beq.s   .kind                   ; column, the volume
                addq.w  #1,d5
; d5 is the kind, d0 the loop cell, a4 the first row, and the high word of d1
; the distance between two columns. This finds the description and the
; handler, and stores the page byte of page 0 for this handler in the cache.
;
; ymxr_copylook also enters here, with d5, a4 and d0 (copy.S). Its label is an
; equate, so that the local labels before and after it stay valid.
ymxr_lkind      equ     *
.kind:          move.w  d5,d3
                .if     YMXR_BUFFERED
                .if     KD_SIZE<>32
                .error  "a kind's descriptor is not 32 bytes"
                .endif
                .if     LOOK_KINDS<>10
                .error  "the lookup kinds are not 10"
                .endif
                lsl.w   #5,d3                   ; KD_SIZE
                .else
                mulu    #KD_SIZE,d3
                .endif
                lea     ymxr_kinds(pc),a2
                adda.w  d3,a2                   ; the descriptor
                move.w  d4,d3
                add.w   d3,d3
                move.w  (a2,d3.w),d4            ; KD_AT, the effect's instance
                .if     YMXR_BUFFERED
                movea.w d3,a5                   ; LOOK_KINDS / 2, 5, page
                lsl.w   #2,d3                   ; bytes of this effect, one a
                add.w   a5,d3                   ; kind
                .else
                mulu    #LOOK_KINDS/2,d3        ; page bytes of this effect,
                .endif
                add.w   d5,d3                   ; one a kind
                .if     YMXR_DEFER
                sf      FX_LBANK(a3)            ; bank 0, or an arming's
                tst.b   WS_ARMING(a0)
                beq.s   .bank
                tst.w   FX_ABANK(a3)
                beq.s   .bank
                add.w   #BANK,d4
                add.w   #4*LOOK_KINDS,d3                  ; bank 1's page bytes
                move.b  #1,FX_LBANK(a3)
.bank:
                .endif
                lea     ymxr_htab(pc),a5
                move.b  (a5,d3.w),FX_LHIGH(a3)
                move.l  a1,d3                   ; a1 kept
                lea     ymxr_tick0(pc),a5
                adda.w  d4,a5                   ; the instance
                move.w  KD_PAGE(a2),d4
                lea     0(a5,d4.w),a1
                move.l  a1,FX_LBYTE(a3)         ; its page byte, cached
; The fill kind, which for a counted source on setR7 is the one with the port
; bits, and then the page.
                move.b  KD_FILL(a2),d4
                subq.w  #1,d5
                bne.s   .fill
                cmp.b   #7,FX_TARGET(a3)
                bne.s   .fill
                moveq   #2,d4
.fill:          move.b  d4,FX_LKEY+1(a3)        ; the fill kind, cached
                add.w   d4,d4
                add.w   d4,d4
                movea.l FX_LMAPS(a3,d4.w),a1    ; its table, cached
                move.l  a1,FX_LMAP(a3)
                moveq   #0,d5
                move.b  FX_RUN(a3),d5
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)           ; an arming's captured mapping
                beq.s   .run
                move.b  FX_MAP(a3),d5
.run:
                .endif
                move.b  0(a1,d5.w),d4           ; the page, or 0 for the
                movea.l d3,a1                   ; fallback
                beq.w   .kfall
.kpage:         move.b  FX_LHIGH(a3),d5
                add.b   d4,d5                   ; the page byte
                move.b  d5,FX_LCUR(a3)
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)           ; an arming writes the mirror,
                beq.s   .rec                    ; and at 1 the page alone
                bgt.w   .started
                lea     ARMOFF(a3),a3
.rec:
                .endif
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)  ; R
                .if     YMXR_BUFFERED
; The buffered player appends the start to the code of the frame (buffer.S,
; ymxr_elkind), and that routine returns to the caller.
                bra.w   ymxr_elkind
                .if     YMXR_DEFER
.started:       lea     YM_SELECT.w,a2          ; an arming's page alone
                rts
                .endif
                .else
; For one column, the loop cell becomes a displacement from the read of the
; place with YMXR_PCREL. That read is at TICK_PTR in every lookup kind. For
; several columns, this saves the registers that the loop below uses, and
; loads the loop cell, the entry of the target in the map, eight bytes each
; from target 14 (SPEC.md 2.1), and the offset of the loop cells.
                move.w  KD_COLS(a2),d4
                bne.s   .wide
                .if     YMXR_PCREL
                tst.l   d0
                beq.s   .level
                sub.w   a5,d0
                sub.w   #TICK_PTR,d0
                .endif
                bra.s   .level
.wide:          movem.l d2/d6-d7/a1/a6,-(sp)
                movea.l d0,a6
                moveq   #0,d6
                move.b  FX_TARGET(a3),d6
                lsl.w   #3,d6
ymxr_lwmap      equ     *                       ; ymxr_copylook's map instead
                lea     ymxr_wide-(14*8)(pc),a1
                adda.w  d6,a1
                move.w  KD_CELLS(a2),d7
; An arming writes the bank that does not run, so it does not mask the timer.
; Its place is at FX_APLACE.
.level:
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)
                beq.s   .now
                move.l  FX_APLACE-ARMOFF(a3),d3
                bra.s   .first
.now:
                .endif
                move.l  a2,d3                   ; the descriptor, kept
                MASKOF  d1,d4,a2
                swap    d5                      ; and the page byte
                MASK    d4,(a2),d5
                swap    d5
                move.w  d4,-(sp)                ; for UNMASKP
                move.w  a2,-(sp)
                movea.l d3,a2
ymxr_lwindow    equ     *                       ; inside the window: the rig's
                                                ; boundary (inside)
                moveq   #0,d3                   ; the place: row 0, or the row
                btst    #5,d2                   ; the running handler is at
                bne.s   .first                  ; modulo R of this source, out
                                                ; of the record before the
                                                ; columns below write it
                move.l  a2,-(sp)
                movea.w d1,a2
                bsr     ymxr_runrow
                move.l  DT_ROWS-DT_PAYLOAD(a4),d4
                bsr     ymxr_rem
                movea.l (sp)+,a2
                move.b  FX_LCUR(a3),d5          ; the page byte again
.first:         move.w  KD_PAGE(a2),d4
                move.b  d5,(a5,d4.w)            ; the page byte
                move.w  KD_COLS(a2),d4
                bne.s   .cols
; One column: the register of the target at TICK_SEL and the place at
; TICK_PTR, as in every lookup kind, the loop cell, and for a counted source
; the place of the last row.
                move.b  FX_TARGET(a3),TICK_SEL(a5)
                .if     YMXR_PCREL
                move.w  a4,d4
                add.w   d3,d4                   ; the row the place is at
                sub.w   a5,d4
                sub.w   #TICK_PTR,d4
                move.w  d4,TICK_PTR(a5)
                move.w  KD_CELLS(a2),d4
                move.w  d0,(a5,d4.w)
                .else
                move.l  a4,d4
                add.l   d3,d4                   ; the row the place is at
                move.l  d4,TICK_PTR(a5)
                move.w  KD_CELLS(a2),d4
                move.l  d0,(a5,d4.w)
                .endif
                bne.s   .oloop                  ; the loop word, before the
                move.w  KD_ONCEW(a2),-2(a5,d4.w) ; loop cell
                bra.s   .ohead
.oloop:         move.w  #LOOPW,-2(a5,d4.w)
.ohead:
                move.w  KD_LASTP(a2),d4
                beq.s   .one1
                move.w  FX_ROWS+2(a3),d5        ; R less 1 less the place: the
                subq.w  #1,d5                   ; rows past it
                sub.w   d3,d5
                add.w   TICK_PTR+PLACE_LO(a5),d5
                move.w  d5,(a5,d4.w)            ; the last row's place
.one1:          move.l  a4,FX_FIRST(a3)         ; the place at row 0
                move.b  KD_SHAPE(a2),FX_SHAPE(a3)
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)           ; the installer writes an
                bne.s   .armed1                 ; armed start's vector
                .endif
                movea.w d1,a4
                move.l  a5,(a4)                 ; the vector
                UNMASKP d4,a4
                st      FX_LOK(a3)
.armed1:        lea     YM_SELECT.w,a2
                rts
; Several columns: a register, a place and a loop cell for each, as in a start
; without a mapping.
.cols:          move.l  a6,d2                   ; the loop word, before the
                bne.s   .wloop                  ; first loop cell
                move.w  KD_ONCEW(a2),-2(a5,d7.w)
                bra.s   .whead
.wloop:         move.w  #LOOPW,-2(a5,d7.w)
.whead:         swap    d1                      ; the stride, and in its bit
                move.w  d1,-(sp)                ; 0 that the coarse half
                bclr    #0,d1                   ; changes (init.S)
                moveq   #0,d6                   ; four bytes a column
.col:           move.w  KD_SEL(a2,d6.w),d2
                move.b  (a1)+,(a5,d2.w)         ; the register
                moveq   #0,d5
                move.b  (a1)+,d5
                mulu    d1,d5                   ; the column it writes
                add.l   a4,d5                   ; at row 0, kept for the
                move.l  d5,FX_FIRST(a3,d6.w)    ; place's reset
                move.w  KD_PTR(a2,d6.w),d0      ; the column's read
                .if     YMXR_PCREL
                sub.w   a5,d5                   ; row 0 as a displacement
                sub.w   d0,d5                   ; from the read
                move.l  a6,d2                   ; the column's loop cell, or
                beq.s   .none                   ; 0 where the source plays once
                sub.w   a4,d2
                add.w   d5,d2
.none:          move.w  d2,(a5,d7.w)
                add.w   d3,d5                   ; the row the place is at
                move.w  d5,(a5,d0.w)
                .else
                move.l  a6,d2                   ; the column's loop cell, or
                beq.s   .none                   ; 0 where the source plays once
                sub.l   a4,d2
                add.l   d5,d2
.none:          move.l  d2,(a5,d7.w)
                add.l   d3,d5                   ; the row the place is at
                move.l  d5,(a5,d0.w)
                .endif
                addq.w  #4,d6                   ; the next column
                add.w   #CELL_STRIDE,d7
                dbra    d4,.col
                swap    d1
                move.w  KD_LASTP(a2),d4         ; counted: the last row's
                beq.s   .aim                    ; place, R less 1 less the
                move.w  FX_ROWS+2(a3),d0        ; place past the first place
                subq.w  #1,d0
                sub.w   d3,d0
                add.w   TICK_PTR+PLACE_LO(a5),d0
                move.w  d0,(a5,d4.w)
; The vector, which for a deferred start the installer writes, and the shape.
.aim:           move.w  (sp)+,d4
                lsr.w   #1,d4
                bcc.s   .even
                WSTART  d4
.even:
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)
                bne.s   .armed
                .endif
                movea.w d1,a4
                move.l  a5,(a4)                 ; the vector
                UNMASKP d4,a4
                st      FX_LOK(a3)
.armed:         move.b  KD_SHAPE(a2),FX_SHAPE(a3)
                movem.l (sp)+,d2/d6-d7/a1/a6
.started:       lea     YM_SELECT.w,a2
                rts
                .endif
; Not in the table: the fallback page in use in this bank if it has this
; transformation and fill kind, or otherwise the other one, which is filled if
; it does not have it either.
.kfall:         move.b  d5,FX_LKEY(a3)
                move.w  FX_LKEY(a3),d5
                .if     YMXR_DEFER
                moveq   #0,d4
                move.b  FX_LBANK(a3),d4
                moveq   #0,d3
                move.b  FX_USE(a3,d4.w),d3
                add.w   d4,d4
                add.w   d4,d3
                .else
                moveq   #0,d3
                move.b  FX_USE(a3),d3
                .endif
                add.w   d3,d3                   ; four bytes a bank, two a page
                cmp.w   FX_PAGE(a3,d3.w),d5
                beq.s   .found
                eori.w  #2,d3
                cmp.w   FX_PAGE(a3,d3.w),d5
                beq.s   .found
                bsr     ymxr_lfill
.found:         moveq   #2,d4
                and.w   d3,d4
                lsr.w   #1,d4                   ; the page in the bank
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)           ; at 1 the page alone
                bgt.s   .started
                moveq   #0,d5
                move.b  FX_LBANK(a3),d5
                move.b  d4,FX_USE(a3,d5.w)
                .else
                move.b  d4,FX_USE(a3)
                .endif
                move.w  d3,d4
                lsr.w   #1,d4                   ; 2 a bank, and the page,
                add.b   FX_LFB(a3),d4           ; past the effect's pages
                bra.w   .kpage
                .if     YMXR_LOOPS
                ENDPIECE lookup_1
                .endif
.square:
                .if     YMXR_LOOPS<>1
                .if     YMXR_LOOPS
                PIECE   lookup_8
                .endif
; A square: the entries for the values of its two rows, the second one with
; the marker, go into its two handlers. ymxr_arm does not start a square here,
; so d1 is the vector that the frame writes.
                add.w   d4,d4                   ; the effect's square, out of
                lea     ymxr_at_square(pc),a5   ; the kind's table
                adda.w  (a5,d4.w),a5
                moveq   #0,d0
                move.b  FX_RUN(a3),d0
                bsr     ymxr_tab
                move.b  (a4),d0
                bsr     ymxr_entry
                move.b  d0,d4                   ; row 0's level
                move.b  1(a4),d0
                bsr     ymxr_entry              ; row 1's
                .if     YMXR_BUFFERED
                bsr.w   ymxr_elsquare           ; appended (buffer.S), and
                move.b  FX_TARGET(a3),FX_BSEL(a3)   ; the model's register
                .else
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                move.b  FX_TARGET(a3),SQ_SEL(a5)
                move.b  FX_TARGET(a3),SQ_OTHER+SQ_SEL(a5)
                move.b  d4,SQ_VAL(a5)
                move.b  d0,SQ_OTHER+SQ_VAL(a5)
                btst    #5,d2                   ; row 0, or the row of the
                bne.s   .row0                   ; two the running handler is
                movea.w d1,a2                   ; at, its row number modulo 2
                bsr     ymxr_runrow             ; (1.8.4)
                btst    #0,d3
                beq.s   .row0
                lea     SQ_OTHER(a5),a5
.row0:          movea.w d1,a2
                move.l  a5,(a2)
                move.w  (sp)+,sr
                .endif
                move.l  a4,FX_FIRST(a3)
                st      FX_SHAPE(a3)
                sf      FX_LOK(a3)
                lea     YM_SELECT.w,a2
                rts
                .if     YMXR_LOOPS
                ENDPIECE lookup_8
                .endif
                .endif
                .if     YMXR_LOOPS
; A short loop or a square, in the routine for these (loops.S). A link with
; the short loops has this piece instead of the one above. A source with more
; rows than the effect has handlers for gets its loop cell, the address of row
; 0, and goes to the general kind.
                PIECE   loop_4
                add.w   d4,d4
                lea     ymxr_at_square(pc),a2
                adda.w  (a2,d4.w),a2            ; the handler of row 0
                move.w  DT_ROWS+2-DT_PAYLOAD(a4),d0
                subq.w  #1,d0
                cmp.w   LP_MOST(a2),d0
                bgt.s   .most
                movea.l a2,a5
                sf      FX_LOK(a3)
                bra.w   ymxr_lpstart
.most:          move.l  a4,d0
                bra.w   .general
                ENDPIECE loop_4
                PIECE   lookup_9
                .endif
; A source of one row: the entry for its value. ymxr_arm does not start such a
; source here, so d1 is the vector that the frame writes.
.one:           moveq   #0,d0
                move.b  FX_RUN(a3),d0
                bsr     ymxr_tab
                move.b  (a4),d0
                bsr     ymxr_entry
                add.w   d4,d4                   ; the effect's source of one
                lea     ymxr_at_one(pc),a5      ; row, out of the kind's table
                adda.w  (a5,d4.w),a5
                .if     YMXR_BUFFERED
                bsr.w   ymxr_elone              ; appended (buffer.S)
                .else
                movea.w d1,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                move.b  FX_TARGET(a3),ONE_SEL(a5)
                move.b  d0,ONE_VAL(a5)
                move.l  a5,(a2)
                move.w  (sp)+,sr
                .endif
                move.l  a4,FX_FIRST(a3)
                move.b  #1,FX_SHAPE(a3)
                sf      FX_LOK(a3)
                lea     YM_SELECT.w,a2
                rts
