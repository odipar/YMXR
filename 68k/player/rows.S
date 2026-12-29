; rows.S - the ring of rows: the buffered player of a tune with deferred
; starts (BINARIES.md 2.12). YMXR.S includes this file if YMXR_ROWS is 1.
;
; Only the call of play can test whether the last tick of a source has come.
; The advance of this player therefore reads a row of the table into a slot,
; and does no other work of the frame. The call of play does the frame of the
; player without the ring (play.S), with the row of the slot. It arms,
; replaces and drops a deferred start as that player does (deferred.S), and a
; tick makes the start.
;
; A slot has the header of a slot with code (buffer.S), and the row at
; BS_CODE. The advance also makes the words of the register block, with the
; steps at ymxr_regs (play.S), and a host can change them before the call of
; play. Play writes the block after the effects.
;
; A sync or copy from frame can leave a register to the ticks, which only play
; can test. In a tune with one of these, play puts the words of the block back
; in the row (ymxr_bmerge) and does the register steps of that tune.

; The ring is empty. If an advance is running, the play call returns and
; leaves the chip and the timers as they are. If not, it runs the advance for
; one frame and plays that frame.
ymxr_bempty:
ymxr_bsy5:      tst.b   ($12345678).l           ; busy
                bne.w   ymxr_breturn
                move.l  a0,-(sp)
                bsr.w   YMXR_advance
                movea.l (sp)+,a0
                tst.l   d0
                beq.w   ymxr_breturn
ymxr_bri5:      move.w  ($12345678).l,d0
                bra.s   ymxr_bframe

; The play call. ymxr_row is the name that the SNDH core uses in every player
; (YMXR_sndh.S). a0 is the workspace. d0 returns 0, or -1 after the last row
; of a tune that plays once.
YMXR_play:
ymxr_row:
ymxr_bri3:      move.w  ($12345678).l,d0        ; the read index
ymxr_bwi4:      cmp.w   ($12345678).l,d0        ; the write index
                beq.s   ymxr_bempty
ymxr_bframe:
ymxr_bfr2:      lea     ($12345678).l,a1        ; the ring's first byte
                adda.w  d0,a1                   ; the slot
                tst.l   (a1)
                beq.w   ymxr_bover
                movem.l a0/a6,-(sp)
                lea     BS_CODE(a1),a1          ; the row
                move.l  a1,WS_ROWAT(a0)
ymxr_bfrow:     bsr.w   ymxr_frow               ; or ymxr_bmerge
                movea.l (sp)+,a6
                movea.l WS_ROWAT(a6),a3
ymxr_bri4:      move.w  BS_NEXT-BS_CODE(a3),($12345678).l   ; the read index past it
                movea.l (sp)+,a6
ymxr_breturn:
                moveq   #0,d0
ymxr_rts        equ     *
                rts
ymxr_bover:     moveq   #-1,d0
                rts

; The ring is full, so advance returns 0 without a frame.
ymxr_bfull:
ymxr_bsy3:      sf      ($12345678).l
                moveq   #0,d0
                rts
; The tune has played its last row. The first advance after it writes one slot
; for the end, with the address 0 for its register block, and play then
; returns -1. Every later advance returns without a frame.
ymxr_bend:      tst.b   WS_BUF+BF_ENDED(a0)
                bne.s   ymxr_bfull
                st      WS_BUF+BF_ENDED(a0)
                clr.l   BS_BLOCK(a3)
ymxr_bwi3:      move.w  d0,($12345678).l
ymxr_bsy4:      sf      ($12345678).l
                moveq   #1,d0
                rts

; YMXR_advance: copies the row that the reader has read into the slot at the
; write index, and reads the next row (BINARIES.md 2.12). a0 is the workspace.
; It returns 1 in d0.l if it wrote a frame, and 0 if the ring is full or the
; frame for the end is already there. d0-d5 and a0-a5 are clobbered; d6, d7
; and a6 are kept.
YMXR_advance:
ymxr_bsy1:      st      ($12345678).l           ; busy
ymxr_bwi1:      move.w  ($12345678).l,d0        ; the write index
ymxr_bfr1:      lea     ($12345678).l,a3        ; the ring's first byte
                adda.w  d0,a3                   ; the slot
                move.w  BS_NEXT(a3),d0          ; the ring is full where the
ymxr_bri1:      cmp.w   ($12345678).l,d0        ; slot after this one is the
                beq.s   ymxr_bfull              ; slot play reads next
                tst.l   WS_READS(a0)
                beq.s   ymxr_bend
                movem.l d0/a6,-(sp)
                movea.l a0,a6
                movea.l WS_STATE+IM_POINTER(a6),a1  ; the row
                move.l  a3,-(sp)
                lea     BS_CODE(a3),a2
ymxr_bgather:   bra.w   ymxr_bgathers           ; the live columns
ymxr_bgathers:
                .rept   ROW_MAX
                move.b  $7FFF(a1),(a2)+
                .endr
ymxr_bgathered: movea.l (sp)+,a2                ; the slot
                lea     BS_CODE(a2),a1
                bsr.w   ymxr_bsteps             ; the register block
                movem.w (sp)+,d0-d1             ; the next slot, in d1
ymxr_bwi2:      move.w  d1,($12345678).l
                subq.l  #1,WS_READS(a6)
                bne.s   .next
                move.l  WS_R(a6),d0             ; the last row: the loop's
                sub.l   WS_RR(a6),d0            ; rows, or none
                move.l  d0,WS_READS(a6)
                beq.s   ymxr_blast                   ; none: no row to read
.next:          lea     WS_STATE(a6),a6
ymxr_bcall:     jsr     ($12345678).l           ; the reader's advance
ymxr_blast:     movea.l (sp)+,a6
ymxr_bsy2:      sf      ($12345678).l           ; busy
                moveq   #1,d0
                rts
SLOT_ROWS       equ     BS_CODE+ROW_MAX

; The place of the column of each register in the row of a slot.
ymxr_bplace:    dc.b    0,0,0,0,0,0,0,0,0,0,0,0,0,0
BKIND           equ     14
; For each register: the bit for a value of 0 if the column has no set bit
; (SPEC.md 1.1.2), and otherwise the mask of the marks in the column.
ymxr_bkind:     dc.b    6,$70,6,$70,6,$70,0,0,0,0,0,6,5,$60

; Puts the words of the register block back in the row, in a tune that syncs a
; voice or copies from frame, and then does the frame. The register steps of
; such a tune read the row, so they find what a host has changed. If the tune
; only syncs, R6 to R13 remain in the block. a0 is the workspace and a1 the
; row. d0 to d5 and a2 to a5 are clobbered.
ymxr_bmerge:    lea     ymxr_bplace(pc),a4
                lea     BS_COUNT-BS_CODE(a1),a2
                move.w  (a2)+,d0                ; -6 times the words
                beq.w   ymxr_frow
                movea.l a2,a3                   ; the words that remain
                moveq   #0,d3                   ; and their count
.word:          move.w  (a2)+,d1
                move.w  d1,d2
                lsr.w   #8,d2                   ; the register
ymxr_bmost      equ     *
                cmp.w   #14,d2
                bcs.s   .merge
                move.w  d1,(a3)+
                subq.w  #6,d3
                bra.s   .next
.merge:         moveq   #0,d4
                move.b  (a4,d2.w),d4
                lea     (a1,d4.w),a5            ; its column
                move.b  BKIND(a4,d2.w),d5
                beq.s   .set
                cmp.b   #$10,d5
                bcs.s   .whole
                and.b   (a5),d5                 ; the marks beside the value
                and.b   #$0F,d1
                or.b    d5,d1
.set:           or.b    #$80,d1                 ; the set bit
                move.b  d1,(a5)
                bra.s   .next
.whole:         move.b  d1,(a5)
                bne.s   .next
                addq.w  #1,d2                   ; a 0: its bit in the coarse
                cmp.w   #12,d2                  ; column, or in that of R13
                bcs.s   .mark
                moveq   #13,d2
.mark:          move.b  (a4,d2.w),d4
                bset    d5,(a1,d4.w)
.next:          addq.w  #6,d0
                bne.s   .word
                move.w  d3,BS_COUNT-BS_CODE(a1)
                bra.w   ymxr_frow
; Writes the reads of the row into the advance. The slot of a live column is
; in the column map of the table (init.S, ymxr_col), and slot n is n strides
; after the pointer of the reader. The row in a slot of the ring has the live
; columns, one after the other. After these it has the columns of the
; registers that are constant, because a host can change every register. The
; last reads of the block are used, and the branch before the block goes to
; the first of these. a0 is the payload of the table, d3 the stride, and a6 the
; workspace. d0 to d2, d4, a1 and a3 to a5 are clobbered.
ymxr_gathers:   moveq   #1,d0                   ; the map, as in ymxr_col
                add.b   DT_VARIANT-DT_PAYLOAD(a0),d0
                and.w   #2,d0
                lea     8(a0,d0.w),a3
                movea.l a3,a1
                move.w  DT_COLUMNS-DT_PAYLOAD(a0),d1
                moveq   #0,d2                   ; the live columns
                bra.s   .next
.column:        cmp.b   #$FF,(a1)+              ; a1 is then at the values of
                beq.s   .next                   ; the constant columns
                addq.w  #1,d2
.next:          dbra    d1,.column
                move.w  d2,d4                   ; the next place
                lea     ymxr_bplace(pc),a4
                moveq   #14-1,d1
.place:         move.b  (a3)+,d0
                cmp.b   #$FF,d0
                bne.s   .placed
                move.b  d4,d0
                addq.w  #1,d4
.placed:        move.b  d0,(a4)+
                dbra    d1,.place
                lea     ymxr_bgathered(pc),a4
                move.w  d4,d0
                add.w   d0,d0
                add.w   d0,d0
                suba.w  d0,a4                   ; the first read
                lea     ymxr_bgather+2(pc),a3
                move.l  a4,d0
                sub.l   a3,d0
                move.w  d0,(a3)
                sub.w   d2,d4                   ; the constant ones
                moveq   #0,d0
                bra.s   .read
.each:          move.w  #$14E9,(a4)+            ; move.b d16(a1),(a2)+
                move.w  d0,(a4)+
                add.w   d3,d0
.read:          dbra    d2,.each
                bra.s   .value
.constant:      move.w  #$14FC,(a4)+            ; move.b #value,(a2)+
                moveq   #0,d0
                move.b  (a1)+,d0
                move.w  d0,(a4)+
.value:         dbra    d4,.constant
                lea     ymxr_frow(pc),a4
                lea     ymxr_bmost+2(pc),a3
                move.w  #14,(a3)
                tst.b   WS_EFFECTS(a6)          ; copy from frame
                bmi.s   .merged
                move.w  #6,(a3)
                movea.l WS_TUNE(a6),a1
                tst.b   TF_SYNC(a1)             ; a sync
                bpl.s   .aim
.merged:        lea     ymxr_bmerge(pc),a4
.aim:           lea     ymxr_bfrow+2(pc),a3
                move.l  a4,d0
                sub.l   a3,d0
                move.w  d0,(a3)
                rts

; Sets up the ring at init. a3 is the header of the host, or 0 for the ring of
; two slots in the workspace. a6 is the workspace. d0 returns -1 for a ring of
; fewer than two slots, and otherwise 0. The addresses of the header and the
; ring are written into the immediates of the play call and the advance. d0 to
; d3 and a0 to a4 are clobbered.
ymxr_bring:     move.w  #SLOT_ROWS,d3
                move.l  a3,d0
                bne.s   .host
                lea     WS_BUF+BF_HEAD(a6),a3
                lea     WS_BUF+BF_RING(a6),a2
                move.l  a2,(a3)
                move.l  #2*SLOT_ROWS,4(a3)
                clr.l   16(a3)
                clr.l   20(a3)
.host:          clr.l   8(a3)                   ; the indices
                clr.l   12(a3)                  ; busy
                move.l  4(a3),d0                ; the slots, of a ring within
                cmp.l   #32766,d0               ; 32,766 bytes, the reach of a
                bls.s   .fits                   ; word's index
                move.l  #32766,d0
.fits:          divu    d3,d0
                cmp.w   #2,d0
                bcs.s   .small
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
                clr.b   WS_BUF+BF_ENDED(a6)
                move.l  WS_ROWS(a6),WS_READS(a6)
                lea     ymxr_bsites(pc),a2
                lea     ymxr_bodd(pc),a4
.site:          move.w  (a2)+,d0                ; the immediate, from
                beq.s   .sited                  ; ymxr_bodd, then the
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
; An odd address: the offset of an even one from it is then never 0, and a 0
; ends the table.
ymxr_bodd       equ     *+1
ymxr_bsites:    dc.w    ymxr_bsy1+2-ymxr_bodd,12
                dc.w    ymxr_bsy2+2-ymxr_bodd,12
                dc.w    ymxr_bsy3+2-ymxr_bodd,12
                dc.w    ymxr_bsy4+2-ymxr_bodd,12
                dc.w    ymxr_bsy5+2-ymxr_bodd,12
                dc.w    ymxr_bri1+2-ymxr_bodd,8
                dc.w    ymxr_bri3+2-ymxr_bodd,8
                dc.w    ymxr_bri4+4-ymxr_bodd,8
                dc.w    ymxr_bri5+2-ymxr_bodd,8
                dc.w    ymxr_bwi1+2-ymxr_bodd,10
                dc.w    ymxr_bwi2+2-ymxr_bodd,10
                dc.w    ymxr_bwi3+2-ymxr_bodd,10
                dc.w    ymxr_bwi4+2-ymxr_bodd,10
                dc.w    ymxr_bfr1+2-ymxr_bodd,-1
                dc.w    ymxr_bfr2+2-ymxr_bodd,-1
                dc.w    0
