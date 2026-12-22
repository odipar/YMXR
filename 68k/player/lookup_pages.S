; lookup_pages.S - the pages that a lookup reads. The routines choose and fill
; a fallback page, find a transformation and fill a page from it, and return
; the current row of the running handler.

; ymxr_lfill: fills a fallback page for the lookup handler that is cached in
; the record at a3. Interrupts stay enabled, and every register is kept.
;
; - d3 is the offset of the two bytes of the page in FX_PAGE. There are two
;   pages for each bank, and two bytes for each page.
; - d5 has these two bytes: the transformation and the fill kind. They are
;   stored for the page.
; - The address of the page is that of the page byte in the handler, FX_LBYTE,
;   plus 256 times its number. That is FX_LHIGH, plus 2 for bank 1, plus 1 for
;   page 1 of the bank.
;
; The buffered player fills the page at play. Advance appends the call of
; ymxr_pfill to the code of the frame at a6, followed by the page, the
; transformation and the fill kind (buffer.S).
                PIECE   lookup_3
ymxr_lfill:     movem.l d0-d1/d3/a2/a4,-(sp)
                tst.b   FX_LFB(a3)              ; an effect without one: no
                beq.s   .none                   ; page written
                move.w  d5,FX_PAGE(a3,d3.w)
                lsr.w   #1,d3                   ; the page
                add.b   FX_LFB(a3),d3
                add.b   FX_LHIGH(a3),d3
                lsl.w   #8,d3
                movea.l FX_LBYTE(a3),a4         ; the page read's displacement
                adda.w  d3,a4                   ; word, the page past it
                .if     YMXR_BUFFERED
                ECALL   ymxr_pfill
                move.l  a4,(a6)+
                move.w  d5,(a6)+
                .else
                move.w  d5,d0
                lsr.w   #8,d0                   ; the transformation
                bsr     ymxr_tab
                bsr     ymxr_fill
                .endif
.none:          movem.l (sp)+,d0-d1/d3/a2/a4
                rts

; ymxr_page: finds the page for the transformation in FX_RUN. d6 is the
; effect, d4 the bank, d5 the fill kind and a3 the record. It returns in d0
; the distance from the reference of the effect to that page, in units of 256
; bytes. The other registers are kept.
;
; - If the table of the fill kind has a page for the transformation
;   (FX_LMAPS), it is that page.
; - Otherwise it is a fallback page. If the current one of the bank has this
;   transformation and fill kind, it is that one. If not, it is the other
;   page, which becomes the current one, and is filled if it does not have
;   them yet. Only a page that is not in use is filled, so interrupts stay
;   enabled.
;
; While a start is deferred, this uses the mapping of the row. FX_USE tells
; which page an earlier deferred start reads, so that page is not overwritten.
; The buffered player appends the fill to the code of the frame at a6, like
; ymxr_lfill.
ymxr_page:      movem.l d1/a4,-(sp)
                moveq   #0,d1
                move.b  FX_RUN(a3),d1
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)
                beq.s   .run
                move.b  FX_MAP(a3),d1
.run:
                .endif
                moveq   #0,d0                   ; the table of the fill kind
                move.b  d5,d0
                add.w   d0,d0
                add.w   d0,d0
                movea.l FX_LMAPS(a3,d0.w),a4
                move.b  0(a4,d1.w),d0           ; the page, or 0 outside it
                beq.s   .fall
                movem.l (sp)+,d1/a4
                rts
.fall:          move.w  d4,d0
                add.w   d0,d0
                add.w   d0,d0
                lea     FX_PAGE(a3,d0.w),a4     ; the bank's two pages
                moveq   #0,d0
                move.b  FX_USE(a3,d4.w),d0
                add.w   d0,d0                   ; two bytes a page
                cmp.b   (a4,d0.w),d1
                bne.s   .other
                cmp.b   1(a4,d0.w),d5
                beq.s   .found
.other:         eori.w  #2,d0
                cmp.b   (a4,d0.w),d1
                bne.s   .fill
                cmp.b   1(a4,d0.w),d5
                beq.s   .found
.fill:          tst.b   FX_LFB(a3)              ; an effect without one: no
                beq.s   .found                  ; page written
                move.b  d1,(a4,d0.w)
                move.b  d5,1(a4,d0.w)
                movem.l d2/a2,-(sp)
                move.w  d6,d2                   ; the page: the effect's
                add.w   d2,d2                   ; fallback pages past its
                lea     ymxr_refat(pc),a4       ; reference, 512 bytes a bank,
                move.w  (a4,d2.w),d2            ; 256 a page
                lea     ymxr_ref(pc),a4
                adda.w  d2,a4
                moveq   #0,d2
                move.b  FX_LFB(a3),d2
                add.w   d4,d2
                add.w   d4,d2
                add.w   d2,d2
                add.w   d0,d2                   ; in units of 128 bytes
                lsl.l   #7,d2
                adda.l  d2,a4
                .if     YMXR_BUFFERED
                ECALL   ymxr_pfill
                move.l  a4,(a6)+
                move.b  d1,(a6)+                ; the transformation
                move.b  d5,(a6)+                ; and the fill kind
                .else
                move.w  d0,-(sp)
                moveq   #0,d0
                move.b  d1,d0
                bsr.s   ymxr_tab
                bsr.s   ymxr_fill
                move.w  (sp)+,d0
                .endif
                movem.l (sp)+,d2/a2
.found:         lsr.w   #1,d0
                move.b  d0,FX_USE(a3,d4.w)      ; the bank's page in use
                add.b   d4,d0
                add.b   d4,d0
                add.b   FX_LFB(a3),d0           ; past the effect's pages
                movem.l (sp)+,d1/a4
                rts

; ymxr_tab: returns the address of transformation d0, 1 to 127, in a2. E is at
; offset 0, and entry k at 2 + k (SPEC.md 3.4.2). d0 is clobbered.
ymxr_tab:       movea.l WS_TRANS(a0),a2
                add.w   d0,d0
                add.w   d0,d0
                adda.l  -2(a2,d0.w),a2
                rts

; ymxr_entry: maps the byte in d0 with the table at a2. Bits 6 to 0 are the
; key and are replaced by the entry. Bit 7, the marker, stays. d5 is a scratch
; register.
ymxr_entry:     moveq   #$7F,d5
                and.b   d0,d5
                and.b   #$80,d0
                or.b    2(a2,d5.w),d0
                rts

; ymxr_fill: fills the page at a4 from the transformation at a2, for fill kind
; d5 (SPEC.md 2.1.5):
;
; - 0, plain: a copy of the entries in longs, eight with each movem.
; - 1, with the marker: up to 128 entries, and the same entries again from
;   offset 128 with bit 7 set.
; - 2, setR7: keys 0 to 63 at offset 192, with both port bits set.
;
; The last long can read and write three bytes more than there are entries,
; for which a page has room. d0, d1, a2 and a4 are clobbered.
ymxr_fill:      move.w  (a2)+,d0                ; E
                tst.b   d5
                beq.s   .plain
                cmp.b   #1,d5
                beq.s   .mirror
                cmp.w   #64,d0
                bls.s   .ports
                moveq   #64,d0
.ports:         lea     192(a4),a4
                addq.w  #3,d0
                lsr.w   #2,d0
                bra.s   .pnext
.port:          move.l  (a2)+,d1
                or.l    #$C0C0C0C0,d1
                move.l  d1,(a4)+
.pnext:         dbra    d0,.port
                rts
.mirror:        cmp.w   #128,d0
                bls.s   .half
                move.w  #128,d0
.half:          addq.w  #3,d0
                lsr.w   #2,d0
                bra.s   .mnext
.mir:           move.l  (a2)+,d1
                move.l  d1,(a4)+
                or.l    #$80808080,d1
                move.l  d1,124(a4)
.mnext:         dbra    d0,.mir
                rts
.plain:         addq.w  #3,d0
                lsr.w   #2,d0                   ; E in longs
                subq.w  #8,d0
                bcs.s   .rest
                movem.l d2-d7/a3,-(sp)
.eight:         movem.l (a2)+,d1-d7/a3
                movem.l d1-d7/a3,(a4)
                lea     32(a4),a4
                subq.w  #8,d0
                bcc.s   .eight
                movem.l (sp)+,d2-d7/a3
.rest:          addq.w  #8,d0
                bra.s   .lnext
.long:          move.l  (a2)+,(a4)+
.lnext:         dbra    d0,.long
                rts
                ENDPIECE lookup_3

; ymxr_runrow: returns in d3 the current row of the running handler. a2 is the
; address of the vector, and a3 the record of the effect. A square has its row
; in bit 7 of its immediate, and a source of one row is at row 0. For any
; other it is the place less the place for row 0. Every handler that steps a
; place has it at TICK_PTR. a2 and d5 are clobbered.
ymxr_runrow:    moveq   #0,d3
                movea.l (a2),a2                 ; the running handler
                move.b  FX_SHAPE(a3),d5
                beq.s   .steps
                bmi.s   .square
                cmp.b   #1,d5
                beq.s   .row
.steps:
                .if     YMXR_PCREL
                move.w  TICK_PTR(a2),d3
                lea     TICK_PTR(a2,d3.w),a2
                move.l  a2,d3
                .else
                move.l  TICK_PTR(a2),d3
                .endif
                sub.l   FX_FIRST(a3),d3
                rts
.square:        tst.b   SQ_VAL(a2)
                bpl.s   .row
                moveq   #1,d3
.row:           rts
