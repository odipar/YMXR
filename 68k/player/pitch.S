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
; The slot of a row has two words for the calls, and then its code. A row whose
; period is longer than that of the row before (a lower level) has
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
                movea.l PV_PROGRAM(a3),a6
                add.w   d0,d0
                bmi.s   .whole
                jmp     PP_FAST(a6)

; Otherwise the program fills the other set.
.whole:         lea     -16384(a4),a4           ; bit 6 is 16384 of d0
                adda.w  PV_OTHER(a3),a5
                move.l  a3,-(sp)
                bsr     ymxr_pfill
                movea.l (sp)+,a3
                lea     YM_SELECT.w,a2
                movea.w PV_VECTOR(a3),a6

; The ticks go on in the new set. The vector has the entry of the row that is
; next, in the old set. The words of its slot have two offsets for the row
; before that one: of its next entry, and of the period of its level. The call
; writes that period to the chip, and then aims the vector at the next row of
; the new set. The fine half is 255 between the two.
;
; A tick can come before the level is 7. Then the vector has changed, and the
; call begins again.
.again:         bsr.s   ymxr_pfind
                move.w  d3,d0
                movem.w -4(a4),d3/d4
                and.w   #$FF,d4
                bsr     ymxr_pvalues
                move.w  (a5,d3.w),d3            ; the entry in the new set
                move.w  sr,d1
                move.w  #$2700,sr
                cmp.w   2(a6),d0
                bne.s   .moved
                movep.w d5,(a2)
                movep.w d4,(a2)
                move.w  d3,2(a6)
                move.w  d1,sr
                move.l  a5,PV_SET(a3)
                neg.w   PV_OTHER(a3)
                rts
.moved:         move.w  d1,sr
                bra.s   .again

; ymxr_pfind: finds the slot of the row that comes next. a6 is the vector and a3
; the record. It returns the entry in d3, as the low word of its address, and
; the byte after the two words of the slot in a4. d4 is clobbered.
ymxr_pfind:     move.w  2(a6),d3
                move.l  PV_SET(a3),d4
                move.w  d3,d4
                movea.l d4,a4
                cmpi.w  #$31FC,(a4)             ; the write of the vector
                beq.s   .found
.write:         addq.l  #8,a4                   ; a write to the chip
                cmpi.w  #$31FC,(a4)
                bne.s   .write
                lea     -16(a4),a4
.found:         rts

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
                bne.s   .lengths
                move.b  d1,(a5)
                rts
.lengths:       movea.l PV_COUNTS(a3),a4
                move.b  d1,d0
.multiple:      move.b  d0,(a4)+                ; 256 is 0
                add.b   d1,d0
                dbra    d3,.multiple
                movea.w PV_VECTOR(a3),a6
.next:          bsr.s   ymxr_pfind
                moveq   #0,d0
                move.b  -2(a4),d0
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

; ymxr_pvalues: writes 255 to the fine half of the voice, and reads a period of
; the set at a5. d4 is its offset. It returns the words for the two halves, a
; register and its value, in d5 (coarse) and d4 (fine). d2 is clobbered.
ymxr_pvalues:   move.w  PV_COARSE(a3),d5
                move.b  (a5,d4.w),d5
                move.w  PV_FINE(a3),d2
                move.b  1(a5,d4.w),d2
                move.w  d2,d4
                st      d2
                movep.w d2,(a2)
                rts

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
; the source, and d3 the vector of the timer in the high word and 12 times the
; effect in the low one. d4 is the data register of the timer. a0 is the
; workspace, a1 the row. d0, d1, d3-d5 and a3-a6 are clobbered. d2 is kept, and
; a2 is YM_SELECT.
;
; The row also stops the timer (SPEC.md 9.3), so no tick comes until the select
; is written. The call fills the first set, writes the period of the last row
; to the chip, and aims the vector at row 0.
ymxr_pstart:    move.w  d2,-(sp)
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
                movea.l PP_PAIRS(a6,d1.w),a5    ; the sets of this pair
                move.l  a5,PV_SET(a3)
                move.l  a6,PV_PROGRAM(a3)
                move.w  d4,PV_DATA(a3)
                lea     -PAIR_COUNTS(a5),a4
                move.l  a4,PV_COUNTS(a3)
                swap    d3
                move.w  d3,PV_VECTOR(a3)
                move.w  PP_SIZE(a6),PV_OTHER(a3)
                add.w   d0,d0
                move.w  ymxr_preads(pc,d0.w),d0
                jsr     ymxr_preads(pc,d0.w)
                movea.l WS_PBASE(a0),a4
                adda.w  d0,a4
                lea     -32768(a4),a4           ; bit 5 without bit 7
                move.l  a3,-(sp)
                bsr     ymxr_pfill
                movea.l (sp)+,a3
                lea     YM_SELECT.w,a2
                movea.l PV_PROGRAM(a3),a6
                movem.w PP_LAST(a6),d3/d4
                bsr     ymxr_pvalues
                movep.w d5,(a2)
                movep.w d4,(a2)
                move.l  a5,d0
                move.w  (a5,d3.w),d0
                movea.w PV_VECTOR(a3),a6
                move.l  d0,(a6)
                move.w  (sp)+,d2
                rts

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
                bsr.s   ymxr_pset
                bsr.s   ymxr_pset
.without:       addq.w  #4,d6
                cmp.w   #48,d6
                bne.s   .pair
.tables:        dbra    d7,.table
                movem.l (sp)+,d0-d7/a0-a6
                rts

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
                movea.l a3,a4
                adda.w  PP_LEVELS(a3),a4
                move.w  PP_ROWS(a3),d2
                moveq   #15,d7
                and.b   (a4,d2.w),d7            ; the row before the first is
                move.w  PP_LAST(a3),d4          ; the last
.row:           moveq   #0,d0
                move.b  (a4)+,d0                ; 16 times the length, and the
                moveq   #15,d6                  ; level
                and.w   d0,d6
                sub.w   d6,d0
                lsl.w   #4,d0
                move.w  d7,d1
                add.w   d1,d1
                or.w    d0,d1
                move.w  d4,(a2)+
                move.w  d1,(a2)+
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
                lsr.w   #8,d0
                moveq   #0,d1
                move.b  (a4),d1                 ; after the last row the first
                lsr.b   #4,d1                   ; one is there again
                cmp.w   d0,d1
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
                dbra    d2,.row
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
