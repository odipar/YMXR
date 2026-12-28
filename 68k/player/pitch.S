; pitch.S - pitch tables (doc/SPEC.md 9, a proposal). A source of levels moves
; the tone period of a voice. The play call calculates the periods when the
; note or the depth changes, and the ticks only write them.
;
; A pitch table has a handler for each row, with the values as immediates
; (PV_SET). The handlers of all rows are a set, and there are two sets for each
; pair of a table and a voice, so that a call can fill one set while the ticks
; run the other. The tool writes 68000 code for each table, its program, which
; calculates the periods and writes them into a set (doc/BINARIES.md 1.6).
;
; The slot of a row has a word for the calls, four times the number of the row,
; and then its code. A row whose period is longer than that of the row before (a lower level) has
;
;   move.l #$rr00cc00,$FFFF8800.w      the coarse half
;   move.l #$rr00ff00,$FFFF8800.w      the fine half
;   move.w #next,vector+2.w            the entry of the next row
;   move.b #end,in-service.w           not with lean ticks
;   rte
;
; and the row before enters it at the first write if the coarse half changes,
; and at the second if it does not. A row with a shorter period has
;
;   move.w #next,vector+2.w
;   move.b #end,in-service.w           not with lean ticks
;   move.l #$rr00ff00,$FFFF8800.w      the fine half
;   move.l #$rr00cc00,$FFFF8800.w      the coarse half
;   rte
;
; and if the coarse half does not change, the first word of its last write is
; an rte. So the period on the chip between two writes is at no time below both
; periods. A row with the level of the row before writes neither half.
;
; A row can last up to 8 periods of the timer. The data register of the timer
; has the length of the interval that begins at the next tick. So a row before
; a row of another length also has, after the end of interrupt,
;
;   move.b multiple(pc),data.w         the count, times that length

SL_NEXT         equ     2                       ; the next entry, from the
                                                ; write of the vector

; PNEXT reads which row comes next. a6 is the vector. It returns the vector in
; d0, and in d4 four times the number of the row. a4 is clobbered. The vector
; has the entry of that row, and the word before the slot has the number. If the
; entry is after the write of the coarse half, the word before the entry is the
; address of the chip, which is negative.
                .macro  PNEXT
                move.l  (a6),d0
                movea.l d0,a4
                move.w  -2(a4),d4
                bpl.s   .pn\~
                move.w  -10(a4),d4
.pn\~:
                .endm

; PAIM aims the vector at a row of the set at a5, and returns from the call. d4
; is four times the number of the row, and d0 the vector as it was before that
; number was read. a1 is the list of the rows in the program, a2 YM_SELECT, and
; a6 the vector. The high bytes of d5 and d2 are the registers of the coarse and
; the fine half. d1, d3 and d4 are clobbered.
;
; The list has the place in a set of the next entry, and twice the level of the
; row before. The call writes the period of that level to the chip, with 255 in
; the fine half between the two halves. A tick can come before the level is 7.
; Then the vector has changed, and the call goes back to again. In a call for a
; new note, PNEXT and PAIM are 152 cycles up to the level 7, and then 104.
                .macro  PAIM    again,all
                movem.w (a1,d4.w),d3/d4
                move.b  (a5,d4.w),d5
                move.b  1(a5,d4.w),d2
                move.w  d2,d4
                st      d4
                move.w  (a5,d3.w),d3
                move.w  sr,d1
                move.w  #$2700,sr
                cmp.w   2(a6),d0
                bne.s   .pa\~
                movep.w d4,(a2)
                movep.w d5,(a2)
                movep.w d2,(a2)
                .if     \all
                move.l  a5,d0                   ; another table can be in another
                move.w  d3,d0                   ; block of 64 KB
                move.l  d0,(a6)
                .else
                move.w  d3,2(a6)
                .endif
                move.w  d1,sr
                rts
.pa\~:          move.w  d1,sr
                bra.s   \again
                .endm

; ymxr_pmove: a row changes the note or the depth of a pitch table. a0 is the
; workspace, and a3 the record of the voice. d0 has the two tone columns, the
; coarse one in the high byte, and d1 the depth column. d0-d5 and a3-a6 are
; clobbered, and a2 is YM_SELECT again.
;
; If bit 6 of the coarse column is 0, the coarse half of every level is that of
; the update before. The program then writes the fine halves into the set that
; the ticks run, one byte each.
ymxr_pmove:     movea.l WS_PBASE(a0),a4
                adda.w  d0,a4                   ; the note in the period table
                movea.l PV_SET(a3),a5
                add.w   d0,d0
                bmi.s   .whole
                movea.l PV_FAST(a3),a6
                jmp     (a6)

; Otherwise the program fills the other set, and the ticks go on in that one.
.whole:         lea     -16384(a4),a4           ; bit 6 is 16384 of d0
                movea.l PV_PROGRAM(a3),a6
                adda.w  PV_OTHER(a3),a5
                neg.w   PV_OTHER(a3)
                move.l  a5,PV_SET(a3)
                movem.l a1/a3,-(sp)
                lea     PP_LIST(a6),a1
                bsr     ymxr_pfill
                movea.l 4(sp),a3
                lea     YM_SELECT.w,a2
                movea.w PV_VECTOR(a3),a6
                move.w  PV_COARSE(a3),d5
                move.w  PV_FINE(a3),d2
                bsr.s   .again
                movem.l (sp)+,a1/a3
                rts
.again:         PNEXT
                PAIM    .again,0

; ymxr_pcount: a row writes the count of a timer that runs a pitch table. d1 is
; the count, and d0 the voice. a0 is the workspace. d0, d3-d5 and a3-a6 are
; clobbered.
;
; A tick reads the multiples of the count, so these are written first. The data
; register then gets the multiple for the interval that begins at the next
; tick.
ymxr_pcount:    and.w   #3,d0
                lsl.w   #5,d0                   ; PV_SIZE is 32
                lea     WS_PITCH(a0),a3
                adda.w  d0,a3
                movea.w PV_DATA(a3),a5
                movea.l PV_PROGRAM(a3),a6
                move.w  PP_LONGEST(a6),d3
                bgt.s   .lengths
                move.b  d1,(a5)
                rts
.lengths:       movea.l PV_COUNTS(a3),a4
                move.b  d1,d0
.multiple:      move.b  d0,(a4)+                ; 256 is 0
                add.b   d1,d0
                dbra    d3,.multiple
                movea.w PV_VECTOR(a3),a6
.next:
                PNEXT
                lsr.w   #2,d4
                movea.l PV_PROGRAM(a3),a4
                add.w   PP_LENGTHS(a4),d4
                move.w  d0,d3
                moveq   #0,d0
                move.b  (a4,d4.w),d0            ; the length of the next row
                movea.l PV_COUNTS(a3),a4
                move.w  sr,d5
                move.w  #$2700,sr
                cmp.w   2(a6),d3
                bne.s   .passed
                move.b  -1(a4,d0.w),(a5)
                move.w  d5,sr
                rts
.passed:        move.w  d5,sr
                bra.s   .next

; ymxr_pfill: fills the set at a5 with the periods of a note and a depth. a4 is
; the note in the period table, d1 the depth, a6 the program, and a0 the
; workspace. d0, d3-d5 and a2-a6 are clobbered, except a5.
;
; First the rows that wrote the coarse half in this set enter at the last write
; again. Their code is at the offsets in the list of the set. The program then
; writes the new list, and returns through the code for the new rows.
ymxr_pfill:     move.w  a5,d5
                lea     SET_LIST(a5),a2
                bra.s   .first
.old:           jsr     (a6,d0.w)
.first:         move.w  (a2)+,d0
                bne.s   .old
                lea     SET_LIST(a5),a2
                lea     WS_PBOUND(a0),a3
                move.w  #$0100,d3
                moveq   #0,d4
                adda.w  PP_FULL(a6),a6
                jmp     (a6)

; ymxr_pstart: a row starts a pitch table. d0 is the voice, d1 the number of
; the source, d2 the control column, and d3 the vector of the timer in the high
; word and 12 times the effect in the low one. d4 is the data register of the
; timer. a0 is the workspace, a1 the row. d0, d1, d3-d5 and a3-a6 are
; clobbered. d2 is kept, and a2 is YM_SELECT.
;
; The call fills a set that the ticks do not run, and aims the vector at row 0.
; If the row does not reset the place, a pitch table already runs on this timer
; and voice. The new table then continues at the same place in the cycle: if the
; next row is k of R, it is k * R'/R of the R' rows of the new table.
ymxr_pstart:    move.w  d2,-(sp)
                moveq   #0,d2
                lsl.w   #3,d1
                movea.l WS_SOURCES-8(a0,d1.w),a6        ; the program
                and.w   #3,d0
                move.w  d0,d1
                lsl.w   #2,d1
                move.w  d1,d2
                lsl.w   #3,d2                   ; PV_SIZE is 32
                lea     WS_PITCH(a0),a3
                adda.w  d2,a3
                add.w   d3,d1
                swap    d3
                move.w  d3,PV_VECTOR(a3)
                move.w  d4,PV_DATA(a3)
                move.w  PP_SIZE(a6),d2
                movea.l PP_PAIRS(a6,d1.w),a5    ; the sets of this pair
                lea     -PAIR_COUNTS(a5),a4
                move.l  a4,PV_COUNTS(a3)
                cmpa.l  PV_SET(a3),a5           ; the ticks can run this set
                bne.s   .free
                adda.w  d2,a5
                neg.w   d2
.free:          move.w  d2,PV_OTHER(a3)
                move.l  a5,PV_SET(a3)
                movea.l PV_PROGRAM(a3),a4       ; the table before
                move.l  a6,PV_PROGRAM(a3)
                moveq   #0,d1
                move.w  PP_FAST(a6),d1
                add.l   a6,d1
                move.l  d1,PV_FAST(a3)
                moveq   #-1,d5                  ; the place is reset
                move.w  (sp),d2
                btst    #5,d2
                bne.s   .place
                moveq   #0,d5                   ; the place as it is
                moveq   #0,d1
                move.w  PP_ROWS(a6),d1
                move.w  PP_ROWS(a4),d2
                cmp.w   d1,d2
                beq.s   .place
                move.l  d1,d5                   ; 4096 times R'/R, rounded up
                swap    d5
                lsr.l   #4,d5
                add.l   d2,d5                   ; the high word of d2 is 0
                subq.l  #1,d5
                divu    d2,d5
.place:         move.w  d5,-(sp)
                add.w   d0,d0
                lea     ymxr_preads(pc),a4
                move.w  (a4,d0.w),d0
                jsr     (a4,d0.w)
                movea.l WS_PBASE(a0),a4
                adda.w  d0,a4
                lea     -32768(a4),a4           ; bit 5 without bit 7
                movem.l a1/a3,-(sp)
                lea     PP_LIST(a6),a1
                bsr     ymxr_pfill
                movea.l 4(sp),a3
                lea     YM_SELECT.w,a2
                movea.w PV_VECTOR(a3),a6
                move.w  PV_COARSE(a3),d5
                move.w  PV_FINE(a3),d2
                bsr.s   .aim
                movem.l (sp)+,a1/a3
                addq.l  #2,sp
                move.w  (sp)+,d2
                rts

.aim:           move.w  12(sp),d1               ; after the return and a1/a3
                bmi.s   .first
                PNEXT
                tst.w   d1
                beq.s   .same
                lsl.w   #4,d4
                mulu    d1,d4
                swap    d4
                and.w   #$FFFC,d4
.same:          PAIM    .aim,1
.first:         move.l  (a6),d0
                moveq   #0,d4
                PAIM    .first,1

; The columns of a voice at a start. a1 is the row. They return the two tone
; columns in d0, the coarse one in the high byte, and the depth in d1.
                .macro  PREAD   fine,coarse,depth
q\{coarse}:
                move.b  $7FFF(a1),d1
                move.b  d1,-(sp)
                move.w  (sp)+,d0
p\{fine}:
                move.b  $7FFF(a1),d1
                move.b  d1,d0
                moveq   #0,d1
p\{depth}:
                move.b  $7FFF(a1),d1
                rts
                .endm
ymxr_preads:    dc.w    ymxr_pread0-ymxr_preads,ymxr_pread1-ymxr_preads
                dc.w    ymxr_pread2-ymxr_preads
ymxr_pread0:    PREAD   _0,_1,_30
ymxr_pread1:    PREAD   _2,_3,_31
ymxr_pread2:    PREAD   _4,_5,_32

; An envelope table is a source of four rows, or of another number, for a timer
; at that many times the frequency of the note. Each row writes the envelope
; period and then the shape, which starts the envelope again. The period of a row
; is that of the note times a fixed factor. As in a pitch table, a factor is a
; distance in a table of periods, here with 48 words an octave.
;
; There is one set of handlers, and the program has a copy of it. A handler is
;
;   move.w #next,vector+2.w
;   move.b #end,in-service.w           not with lean ticks
;   move.l #$0B00ll00,$FFFF8800.w      the low byte of the period
;   move.l #$0C00hh00,$FFFF8800.w      the high byte
;   move.l #$0D00ss00,$FFFF8800.w      the shape
;   rte
;
; If every period of a note is below 256, its table has no write of the high
; byte. The start then writes a 0 to it.

; ymxr_emove: a row changes the note or the depth of an envelope table. d2 is
; the shape column, with bit 4 set. a0 is the workspace, a1 the row, and a2
; YM_SELECT. The program writes the periods into the handlers. If a period has
; two bytes, it writes them at level 7, 60 cycles for each row.
ymxr_emove:     tst.b   d2
                bpl.s   .out                    ; the start has read the columns
                lea     WS_ESHAPE(a0),a3
                bsr.s   ymxr_eperiods
.out:           moveq   #0,d2                   ; the row does not write R13
                bra     ymxr_volumes

; Runs the program of the record at a3 for the envelope columns of the row. d2
; is the shape column. a4 becomes the note in the table of periods, and a6 the
; note with the depth. d0, d1, d3 and a3-a6 are clobbered.
ymxr_eperiods:  moveq   #3,d0
                and.w   d2,d0
                lsl.w   #8,d0
e_11:
                move.b  $7FFF(a1),d1
                move.b  d1,d0
                add.w   d0,d0
                movea.l WS_EBASE(a0),a4
                movea.l a4,a6
                adda.w  d0,a4
                moveq   #12,d0
                and.w   d2,d0
                lsl.w   #6,d0
e_12:
                move.b  $7FFF(a1),d1
                move.b  d1,d0
                add.w   d0,d0
                adda.w  d0,a6
                movea.l PV_SET(a3),a5
                movea.l PV_FAST(a3),a3
                jmp     (a3)

; ymxr_estart: a row starts an envelope table. The registers are those of
; ymxr_pstart. The call writes the periods into the handlers, plays the last row,
; and aims the vector at row 0. If the row does not reset the place, another
; envelope table runs on this timer, with the same number of rows and handlers of
; the same size. The next row is then that of the new table, and the chip keeps
; its values until it comes.
ymxr_estart:    move.w  d2,-(sp)
                lsl.w   #3,d1
                movea.l WS_SOURCES-8(a0,d1.w),a6        ; the program
                lea     WS_ESHAPE(a0),a3
                movea.l PP_PAIRS(a6,d3.w),a5
                move.l  PV_SET(a3),-(sp)
                move.l  a5,PV_SET(a3)
                move.l  a6,PV_PROGRAM(a3)
                move.w  d4,PV_DATA(a3)
                swap    d3
                move.w  d3,PV_VECTOR(a3)
                moveq   #0,d0
                move.w  PP_FAST(a6),d0
                add.l   a6,d0
                move.l  d0,PV_FAST(a3)
e_13:
                move.b  $7FFF(a1),d2
                bsr.s   ymxr_eperiods
                lea     WS_ESHAPE(a0),a3
                move.l  (sp)+,d0
                move.w  (sp),d2
                btst    #5,d2
                beq.s   .keep
                movea.l PV_PROGRAM(a3),a6
                move.l  #$0C000000,(a2)
                movea.l a5,a4
                adda.w  PP_FULL(a6),a4          ; the writes of the last row
.write:         move.l  2(a4),(a2)
                addq.l  #8,a4
                cmpi.w  #$21FC,(a4)
                beq.s   .write
                movea.w PV_VECTOR(a3),a6
                move.l  a5,(a6)
                move.w  (sp)+,d2
                rts
.keep:          movea.w PV_VECTOR(a3),a6
                sub.l   a5,d0                   ; from the new set to the old
                move.w  sr,d1
                move.w  #$2700,sr
                move.l  (a6),d3
                sub.l   d0,d3
                move.l  d3,(a6)
                move.w  d1,sr
                move.w  (sp)+,d2
                rts

; ymxr_pinit: makes the period table and the sets of a tune. a6 is the
; workspace. Every register is kept.
;
; The table comes after the state block of the reader, and the sets after the
; table. Position n of the table is a period of 2^(12 - n/672), which is the
; product of a word of ymxr_psteps and one of ymxr_pparts. The table only has
; the low bytes. WS_PBOUND has the first position of each lower high byte,
; from 15 on in the last long to 1 in the first.
ymxr_pinit:     movem.l d0-d7/a0-a6,-(sp)
                movea.l WS_TUNE(a6),a0
                movea.l a0,a1
                adda.l  TF_PITCH(a0),a1         ; the pitch block
                lea     WS_PITCH(a6),a2
                moveq   #0,d0
                moveq   #2,d1
.voice:         move.w  d0,PV_FINE(a2)
                add.w   #$0100,d0
                move.w  d0,PV_COARSE(a2)
                add.w   #$0100,d0
                lea     PV_SIZE(a2),a2
                dbra    d1,.voice

                lea     WS_STATE(a6),a2
                move.l  TF_STATE(a0),d0
                addq.l  #3,d0
                and.b   #$FC,d0
                adda.l  d0,a2                   ; the period table
                moveq   #0,d3
                move.w  PB_LOW(a1),d3
                move.l  a2,d0
                sub.l   d3,d0
                add.l   #24576,d0               ; bits 7 and 5 of the coarse
                move.l  d0,WS_PBASE(a6)         ; column, as a signed word
                lea     WS_PBOUND(a6),a5
                divu    #PT_PARTS,d3
                move.l  d3,d4
                swap    d4
                and.l   #$FFFF,d3
                divu    #PT_STEPS,d3
                move.w  d3,d5
                addq.w  #3,d5                   ; the octave, as a shift
                swap    d3
                lea     ymxr_pparts(pc),a4
                adda.w  d4,a4
                adda.w  d4,a4
                lea     ymxr_psteps(pc),a3
                adda.w  d3,a3
                adda.w  d3,a3
                move.w  PB_COUNT(a1),d6
                subq.w  #1,d6
                moveq   #15,d7
.period:        move.w  (a4)+,d1
                mulu    (a3),d1
                swap    d1
                moveq   #0,d0
                lsr.w   d5,d1
                addx.w  d0,d1                   ; rounded
                move.b  d1,(a2)+
                lsr.w   #8,d1
.lower:         cmp.w   d7,d1
                bcc.s   .bounded
                move.w  d7,d0
                lsl.w   #2,d0
                move.l  a2,d2
                subq.l  #1,d2
                move.l  d2,-4(a5,d0.w)
                subq.w  #1,d7
                bra.s   .lower
.bounded:       addq.w  #1,d4
                cmp.w   #PT_PARTS,d4
                bne.s   .next
                moveq   #0,d4
                lea     ymxr_pparts(pc),a4
                addq.l  #2,a3
                addq.w  #1,d3
                cmp.w   #PT_STEPS,d3
                bne.s   .next
                moveq   #0,d3
                lea     ymxr_psteps(pc),a3
                addq.w  #1,d5
.next:          dbra    d6,.period
                clr.l   60(a5)                  ; after 15: below every address
                moveq   #-1,d0                  ; high bytes that every position
                bra.s   .least                  ; of the table has
.passed:        move.l  d0,(a5)+
.least:         dbra    d7,.passed

                move.l  a2,d0
                addq.l  #1,d0
                and.b   #$FE,d0
                movea.l d0,a2

; The envelope periods: position n is 2^(15 - n/48), a word.
                moveq   #0,d3
                move.w  PB_ELOW(a1),d3
                move.l  a2,d0
                sub.l   d3,d0
                sub.l   d3,d0
                move.l  d0,WS_EBASE(a6)
                divu    #48,d3
                move.w  d3,d5                   ; the octave
                swap    d3
                add.w   d3,d3
                move.w  PB_ECOUNT(a1),d6
                bra.s   .envelope
.eperiod:       move.w  d3,d4
                lsr.w   #2,d4
                add.w   d4,d4
                lea     ymxr_psteps(pc),a4
                move.w  (a4,d4.w),d1
                btst    #1,d3
                beq.s   .half
                mulu    #45677,d1               ; 2^(15.5 - 1/48)
                bra.s   .whole
.half:          mulu    #46341,d1
.whole:         swap    d1
                moveq   #0,d0
                lsr.w   d5,d1
                addx.w  d0,d1
                bne.s   .put
                moveq   #1,d1
.put:           move.w  d1,(a2)+
                addq.w  #2,d3
                cmp.w   #96,d3
                bne.s   .envelope
                moveq   #0,d3
                addq.w  #1,d5
.envelope:      dbra    d6,.eperiod

                lea     PB_NUMBERS(a1),a4
                move.w  PB_TABLES(a1),d7
                bra.s   .tables
.table:         move.w  (a4)+,d0
                lsl.w   #3,d0
                movea.l WS_SOURCES-8(a6,d0.w),a3
                moveq   #0,d6
.pair:          tst.l   PP_PAIRS(a3,d6.w)
                beq.s   .without
                moveq   #0,d0                   ; the vector gets a low word at
                move.w  PP_SIZE(a3),d0          ; each tick, so the two sets are
                add.l   d0,d0                   ; in one block of 64 KB
                addq.l  #PAIR_COUNTS,d0
                move.l  a2,d1
                add.l   d1,d0
                subq.l  #1,d0
                swap    d0
                swap    d1
                cmp.w   d0,d1
                beq.s   .fits
                move.w  d0,d1
                swap    d1
                clr.w   d1
                movea.l d1,a2
.fits:          movea.l a2,a0                   ; the multiples of the count
                clr.l   (a2)+
                clr.l   (a2)+
                move.l  a2,PP_PAIRS(a3,d6.w)
                tst.w   PP_LONGEST(a3)
                bmi.s   .shapes
                bsr     ymxr_pset
                bsr     ymxr_pset
.without:       addq.w  #4,d6
                cmp.w   #48,d6
                bne.s   .pair
.tables:        dbra    d7,.table
                movem.l (sp)+,d0-d7/a0-a6
                rts
; The handlers of an envelope table: a copy, with the address of the next one in
; each. They have one size.
.shapes:        lea     PP_LIST(a3),a0
                movea.l a2,a5
                move.w  PP_SIZE(a3),d0
                lsr.w   #1,d0
                subq.w  #1,d0
.copy:          move.w  (a0)+,(a2)+
                dbra    d0,.copy
                move.l  a5,d1
                move.w  PP_ROWS(a3),d2
                subq.w  #2,d2
.aim:           add.w   PP_LENGTHS(a3),d1
                move.w  d1,2(a5)
                adda.w  PP_LENGTHS(a3),a5
                dbra    d2,.aim
                move.w  PP_PAIRS+2(a3,d6.w),2(a5)
                bra.s   .without

; ymxr_pset: makes a set at a2, and returns the byte after it. a3 is the
; program, a0 has the multiples of the count, and d6 is 12 times the effect plus
; 4 times the voice. Every row only writes the fine half, and the first fill
; writes the values. d0-d5 and a5 are clobbered.
ymxr_pset:      movem.l d6-d7/a4/a6,-(sp)
                movea.l a2,a5
                moveq   #SET_ROWS/4-1,d1
.clear:         clr.l   (a2)+
                dbra    d1,.clear
                moveq   #0,d0
                move.w  d6,d0
                divu    #12,d0
                move.w  d0,d1
                lsl.w   #2,d1
                add.w   d0,d1
                add.w   d1,d1
                lea     ymxr_pends(pc),a6
                adda.w  d1,a6
                swap    d0
                lsl.w   #7,d0
                move.w  d0,d5                   ; the fine register, times 256
                lea     PP_LIST(a3),a4
                move.w  (a4)+,d4                ; the row before the first is
                move.w  (a4)+,d7                ; the last: twice its level
                moveq   #0,d2
.row:           move.w  d2,(a2)+
                addq.l  #2,a4
                move.w  (a4)+,d6                ; twice the level of the row
                cmp.w   d7,d6
                bcc.s   .entry
                bsr.s   .coarse
                move.w  a2,(a5,d4.w)
                bsr.s   .fine
                bra.s   .tail
.entry:         move.w  a2,(a5,d4.w)
.tail:          move.w  #$31FC,(a2)+
                move.l  a2,d4
                sub.l   a5,d4                   ; the next row writes this word
                addq.l  #2,a2
                move.w  (a6),(a2)+
                .if     YMXR_NEST
                move.l  2(a6),(a2)+
                move.w  6(a6),(a2)+
                .endif
                move.w  d2,d1
                lsr.w   #2,d1
                add.w   PP_LENGTHS(a3),d1
                move.b  (a3,d1.w),d0
                move.b  1(a3,d1.w),d1           ; the length of the next row
                and.w   #15,d1
                cmp.b   d0,d1
                beq.s   .counted
                move.w  #$11FA,(a2)+            ; move.b multiple(pc),data.w
                move.l  a0,d3
                add.l   d1,d3
                subq.l  #1,d3
                sub.l   a2,d3
                move.w  d3,(a2)+
                move.w  8(a6),(a2)+
.counted:       cmp.w   d7,d6
                bls.s   .end
                bsr.s   .fine
                bsr.s   .coarse
                move.w  #$4E73,-8(a2)           ; an rte over its first word
.end:           move.w  #$4E73,(a2)+
                move.w  d6,d7
                addq.w  #4,d2
                move.w  PP_ROWS(a3),d1
                lsl.w   #2,d1
                cmp.w   d1,d2
                bne.s   .row
                movem.l (sp)+,d6-d7/a4/a6
                rts
.coarse:        move.w  d5,d1
                add.w   #$0100,d1
                bra.s   .put
.fine:          move.w  d5,d1
.put:           move.w  #$21FC,(a2)+            ; move.l #value,YM_SELECT.w
                move.w  d1,(a2)+
                move.w  #$FF00,(a2)+
                move.w  #YM_SELECT&$FFFF,(a2)+
                rts

; For each effect the low word of its vector, its end of interrupt, and its
; data register.
ymxr_pends:     dc.w    $136,$11FC,$DF,$FA0F,$FA1F
                dc.w    $112,$11FC,$EF,$FA11,$FA25
                dc.w    $122,$11FC,$FE,$FA0F,$FA21
                dc.w    $116,$11FC,$DF,$FA11,$FA23

; 2^(15.5 - i/24) and 2^(15.5 - j/672).
PT_STEPS        equ     24
PT_PARTS        equ     28
ymxr_psteps:    dc.w    46341,45022,43740,42495,41285,40110,38968,37859
                dc.w    36781,35734,34716,33728,32768,31835,30929,30048
                dc.w    29193,28362,27554,26770,26008,25268,24548,23849
ymxr_pparts:    dc.w    46341,46293,46245,46198,46150,46103,46055,46008
                dc.w    45960,45913,45865,45818,45771,45724,45677,45629
                dc.w    45582,45535,45489,45442,45395,45348,45301,45255
                dc.w    45208,45161,45115,45068
