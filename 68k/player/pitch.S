; pitch.S - a pitch table (YMXR_PITCH=1, a proposal in SPEC.md 8.11): a source
; of levels that moves the tone period of a voice in each tick.
;
; A source for a pitch target has a level in each row. The rows of the tune
; select a map for the depth, and the position of the note. A map has the
; distance of each level from the note, in steps of the table of periods. So
; the period of a level is one read of that table, at the sum of the two.
;
; A tick has a handler for each row of the source, a chain, in the workspace.
; A handler writes the period of its level, aims the vector at the handler of
; the next row and ends the interrupt. The period is an immediate of the
; handler. So a tick reads no place, no marker and no level. A handler for a
; voice is 32 bytes, in one of three forms:
;
; - The level is lower than in the row before: the coarse half, the fine half,
;   the aim. If the coarse half stays, the row before aims past its write.
; - The level is higher: the aim, the fine half, the coarse half. If the coarse
;   half stays, the first word of its write is an rte.
; - The level is the same: the aim alone.
;
; With this order the period between the two writes is not below both the old
; and the new one. A handler for the envelope is 64 bytes: R12, R11, R13 and the
; aim. The row before aims past the writes that stay the same.
;
; Init writes three parts for each source, which all chains of that source
; share. In the first two, a5 is the chain:
;
; - The fill reads the period of each level, and writes it into the handlers of
;   the rows with that level. For each two levels that follow each other in the
;   source it compares the coarse halves, and shifts the result into a mask. A
;   chain has the mask of its last fill. For each bit that differs from it, the
;   fill changes the handlers where one of the two levels follows the other.
; - The short fill writes the fine halves alone.
; - The list of the rows has the place of the aim in each handler, and that of
;   the coarse half of its level.
;
; Each pair of an effect and a source has two chains. If a row of the tune
; changes the coarse half of a level, the fill writes the chain that does not
; run. The call then writes the period of the row before to the chip and moves
; the vector to the same row of that chain, with the interrupts masked. So
; each tick follows a row of the same note. If every coarse half stays, the row
; of the tune marks that, and the short fill writes into the chain that runs.
;
; The constants are in equates.S.

; PFILL: fills the chain that does not run, and makes it the one that runs. d2
; is twice the position column, whose bit for the coarse halves is 1, d1 the
; number of the map, and a6 the pair. Leaves this chain in a5, the vector in
; a3, YM_SELECT in a2 and the list of the rows in a4. d0 to d5 are clobbered.
                .macro  PFILL
                add.w   d1,d1
                movem.l (a6),d3/a2-a5           ; PR_NOW to PR_OTHER
                move.l  a5,(a6)
                move.l  d3,PR_OTHER(a6)
                adda.w  d2,a4                   ; the entry of the note
                adda.w  (a3,d1.w),a3            ; the map
                jsr     (a2)
                lea     YM_SELECT.w,a2
                movea.w PR_VECTOR(a6),a3
                .endm

; PBEFORE: the period that the chip has before the row that comes next. d1 is
; four times the number of that row, a4 the list of the rows and a5 the chain.
; Leaves the entry of the row in d3, and what PWRITE writes in a6, d4 and d5.
; d1 is clobbered.
                .macro  PBEFORE
                movem.w -4(a4,d1.w),d1/d4
                move.l  a5,d3
                move.w  (a5,d1.w),d3
                moveq   #8,d5
                eor.w   d4,d5
                move.l  -2(a5,d4.w),d4          ; the coarse half
                move.l  -2(a5,d5.w),d5          ; the fine one
                move.l  d5,d1
                move.w  #$FF00,d1
                movea.l d1,a6                   ; and 255 in its place
                .endm

; PWRITE: writes that period and the vector, at level 7. The fine half is 255
; while the coarse half changes, so the period is not below both the old and
; the new one.
                .macro  PWRITE
                move.l  a6,(a2)
                move.l  d4,(a2)
                move.l  d5,(a2)
                move.l  d3,(a3)
                .endm

; ymxr_pstart: starts a pitch source at row 0. d2 is twice the position column,
; d1 the map, a3 the record of the effect, a4 that of the pair and a0 the
; workspace. The low words of d0 to d5 and a3 to a6 are clobbered, and a2 is
; YM_SELECT.
ymxr_pstart:    move.l  a4,FX_PAIR(a3)
                move.b  #SHAPE_PITCH,FX_SHAPE(a3)
                movea.l a4,a6
                PFILL
ymxr_pzero:     moveq   #0,d1
                PBEFORE
                move.w  sr,d1
                move.w  #$2700,sr
                PWRITE
                move.w  d1,sr
                rts

; ymxr_preset: a row that resets the place of a pitch source, and starts none.
; a3 is the record of the effect.
ymxr_preset:    movea.l FX_PAIR(a3),a6
                movea.l (a6),a5
                movea.l PR_ROWS(a6),a4
                movea.w PR_VECTOR(a6),a3
                bra.s   ymxr_pzero

; ymxr_pmove: another note or depth for the pitch source that runs. d2 is the
; position column, d1 the map, a3 the record of the effect and a0 the
; workspace. The registers are used as in ymxr_pstart.
ymxr_pmove:     cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bne.s   ymxr_pnone
                movea.l FX_PAIR(a3),a6
                add.w   d2,d2                   ; bytes, without the set bit
                bmi.s   ymxr_pwhole             ; a coarse half changes
                add.w   d1,d1
                movea.l (a6),a5
                movem.l PR_MAPS(a6),a3/a4/a6    ; to PR_SHORT
                adda.w  d2,a4
                adda.w  (a3,d1.w),a3
                jmp     (a6)
ymxr_pnone:     rts

ymxr_pwhole:    PFILL
                move.w  PR_OTHER+2(a6),d2       ; the chain that runs
; The vector goes to the same row of the chain at a5. d2 is the low word of the
; chain that runs, which has as many rows. If a tick comes before the level is
; 7, the vector is another one. The row is then read again with the timer
; masked, because at a high rate each of these calculations can meet a tick.
ymxr_psame:     move.w  2(a3),d0
                move.w  d0,d1
                sub.w   d2,d1
                lsr.w   #3,d1
                and.w   #$FFFC,d1
                PBEFORE
                move.w  sr,d1
                move.w  #$2700,sr
                cmp.w   2(a3),d0
                bne.s   .late
                PWRITE
                move.w  d1,sr
                rts
.late:          move.w  d1,sr
                moveq   #0,d0
                moveq   #4,d1
                moveq   #-4,d3
                bra.s   ymxr_pmasked

; ymxr_pkeep: starts a pitch source without a reset of the place. The registers
; are those of ymxr_pstart. If the source runs already, only the note and the
; depth are other ones. For another pitch source, a tick plays next the row at
; the same part of the cycle: row n of L rows becomes row n * M / L of M rows.
;
; That row is n times a factor, M / L * 2^12 rounded up, shifted right by 12.
; It is exact, because n * L is less than 2^12. If M / L is 16 or more, L is at
; most 4, and the shift is 9.
ymxr_pkeep:     cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bne.w   ymxr_pstart             ; another kind of source ran
                movea.l FX_PAIR(a3),a5
                movea.l a4,a6
                cmpa.l  a4,a5
                beq.w   ymxr_pwhole
                move.w  PR_NOW+2(a5),-(sp)      ; the chain that runs
                move.w  PR_CYCLE(a5),-(sp)      ; and the bytes of its rows
                move.l  a4,FX_PAIR(a3)
                PFILL
                move.w  (sp)+,d3
                move.w  (sp)+,d2
                moveq   #0,d1
                move.w  PR_CYCLE(a6),d1
                cmp.w   d3,d1
                beq.w   ymxr_psame
                moveq   #12-2,d0                ; four times the row
                swap    d1
                lsr.l   #4,d1
                divu    d3,d1
                bvc.s   .factor
                subq.w  #3,d0
                lsr.l   #3,d1
                divu    d3,d1
.factor:        addq.w  #1,d1
                move.w  PR_UNIT(a6),d3
; The timer of the effect is masked from the read of the row to the write of the
; vector, about 400 cycles, and the ticks of the other timers go on. Four times
; the new row is the row times d1, shifted right by d0. The mask in d3 rounds it
; down to an entry of the list.
ymxr_pmasked:   MASKOF  a3,d5,a2
                MASK    d5,(a2),d4
                move.w  d5,-(sp)
                move.w  a2,-(sp)
                lea     YM_SELECT.w,a2
                move.w  2(a3),d4
                sub.w   d2,d4
                lsr.w   #5,d4                   ; n, or 2 n for the envelope
                mulu    d4,d1
                lsr.l   d0,d1
                and.w   d3,d1
                PBEFORE
                move.w  sr,d1
                move.w  #$2700,sr
                PWRITE
                move.w  d1,sr
                UNMASKP d1,a3
                rts

; The words of each effect in its chains: the low word of its vector, the end
; of its interrupt and the register for that.
ymxr_pwords:    dc.w    $134+2,$00DF,$FA0F
                dc.w    $110+2,$00EF,$FA11
                dc.w    $120+2,$00FE,$FA0F
                dc.w    $114+2,$00DF,$FA11

; ymxr_pinit: makes the tables of periods and the parts of each source and pair
; of a tune with a pitch block, in the workspace after the state block. The
; binder reserves the bytes for these as a part of the state (BINARIES.md 1.6).
; a6 is the workspace. Every register is kept.
ymxr_pinit:     movem.l d0-d7/a0-a5,-(sp)
                movea.l WS_TUNE(a6),a0
                moveq   #0,d0
                move.b  TF_SOURCES(a0),d0
                lsl.w   #2,d0
                add.w   #TF_INDEX,d0
                btst    #5,TF_SYNC(a0)          ; the claims
                beq.s   .block
                move.w  (a0,d0.w),d1
                mulu    #CL_ENTRY,d1
                addq.w  #4+3,d1
                and.w   #$FFFC,d1
                add.w   d1,d0
.block:         lea     (a0,d0.w),a1            ; the pitch block
                movea.l WS_IMAGE(a6),a3
                move.l  IM_FORMAT+4(a3),d0      ; the bytes of the state
                addq.l  #3,d0
                and.b   #$FC,d0
                lea     WS_STATE(a6),a2
                adda.l  d0,a2
                lea     -PI_SIZE(sp),sp
                move.l  a2,PI_VOICES(sp)        ; the table of the voices
                bsr     ymxr_ptable
                move.l  a2,PI_ENVELOPE(sp)      ; and that of the envelope
                addq.l  #PB_TABLE,a1
                bsr     ymxr_ptable
                subq.l  #PB_TABLE,a1
                move.l  a1,PI_BLOCK(sp)
                clr.w   PI_SOURCE(sp)
                move.w  PB_PAIRS(a1),PI_LEFT(sp)
                lea     PB_LIST(a1),a1
                bra     .next

; A pair. a2 is the first free byte. The pairs of a source follow each other,
; and the parts of the source come before the chains of the first.
.pair:          moveq   #0,d0
                move.b  1(a1),d0
                cmp.w   PI_SOURCE(sp),d0
                beq.s   .known
                move.w  d0,PI_SOURCE(sp)
                lsl.w   #2,d0
                move.l  TF_INDEX-4(a0,d0.w),d1
                add.l   d1,d1
                asr.l   #1,d1
                movea.l a0,a3
                adda.l  d1,a3                   ; its DTX1 table
                move.w  DT_ROWS+2(a3),d7
                lea     DT_PAYLOAD(a3),a5
                move.l  a5,PI_ROWS(sp)          ; its rows, with the shapes
                add.w   d0,d0
                move.l  a2,WS_SOURCES-8(a6,d0.w)
                moveq   #TAG_PITCH,d1
                move.l  d1,WS_SOURCES-4(a6,d0.w)
                move.l  a2,PI_PAIRS(sp)         ; the address of the pair of
                moveq   #3,d1                   ; each effect
.effect:        clr.l   (a2)+
                dbra    d1,.effect
; The levels without the marker, with the last two before them and the first
; after them.
                addq.l  #2,a2
                movea.l a2,a3
                move.w  d7,d2
                subq.w  #1,d2
.level:         moveq   #$7F,d1
                and.b   (a5)+,d1
                cmp.b   #PITCH_ENVELOPE,2(a1)
                bne.s   .plain
                lsr.b   #4,d1                   ; the shape is below the level
.plain:         move.b  d1,(a2)+
                dbra    d2,.level
                move.b  -1(a2),-1(a3)
                move.b  -2(a2),-2(a3)
                move.b  (a3),(a2)+
                move.l  a2,d1
                addq.l  #1,d1
                and.b   #$FE,d1
                movea.l d1,a2
                bsr     ymxr_pcode
                move.l  a3,PI_LEVELS(sp)
                move.l  a4,PI_LIST(sp)
                move.l  a5,PI_FILL(sp)
                move.l  d1,PI_SHORT(sp)
.known:         movea.l PI_LEVELS(sp),a3
                movea.l PI_ROWS(sp),a4
                bsr     ymxr_pchain
                move.l  a5,d2                   ; the first chain
                bsr     ymxr_pchain             ; and the second one
; The record of the pair.
                moveq   #0,d0
                move.b  (a1),d0                 ; the effect
                move.w  d0,d1
                lsl.w   #2,d1
                movea.l PI_PAIRS(sp),a4
                move.l  a2,(a4,d1.w)
                move.l  PI_VOICES(sp),d3        ; the periods
                moveq   #PV_ROW,d5
                cmp.b   #PITCH_ENVELOPE,2(a1)
                bne.s   .table
                move.l  PI_ENVELOPE(sp),d3
                moveq   #PE_ROW,d5
.table:         moveq   #0,d4
                move.w  4(a1),d4
                add.l   PI_BLOCK(sp),d4         ; the list of the maps
                move.l  d2,(a2)+                ; PR_NOW
                move.l  PI_FILL(sp),(a2)+       ; PR_FILL
                move.l  d4,(a2)+
                move.l  d3,(a2)
                add.l   #$8000,(a2)+            ; PR_TABLE
                move.l  a5,(a2)+                ; PR_OTHER
                move.l  d4,(a2)+                ; PR_MAPS
                move.l  d3,(a2)+
                move.l  PI_SHORT(sp),(a2)+      ; PR_SHORT
                move.l  PI_LIST(sp),(a2)+       ; PR_ROWS
                mulu    #6,d0
                lea     ymxr_pwords(pc),a4
                move.w  (a4,d0.w),d1
                subq.w  #2,d1
                move.w  d1,(a2)+                ; PR_VECTOR
                move.w  d7,d0
                mulu    d5,d0
                move.w  d0,(a2)+                ; PR_CYCLE
                lsr.w   #3,d5
                neg.w   d5
                move.w  d5,(a2)+                ; PR_UNIT
                addq.l  #PB_PAIR,a1
.next:          subq.w  #1,PI_LEFT(sp)
                bcc     .pair
                lea     PI_SIZE(sp),sp
                movem.l (sp)+,d0-d7/a0-a5
                rts

; ymxr_ptable: makes a table of periods. a1 has its fields in the pitch block,
; and a2 its first byte. Returns the first byte after it in a2. d0 to d7 and a3
; to a5 are clobbered.
;
; In the first octave 128 entries come from the ratio of 1/128 of an octave,
; with a line between two of these. Each entry of a later octave is half of the
; one an octave before it. The line is at most 1/270,000 of a period away from
; the curve.
ymxr_ptable:    move.w  PB_ENTRIES(a1),d6       ; the entries from here on
                beq     .none
                move.l  a1,-(sp)
                move.l  a2,-(sp)
                movea.l #$8000,a4               ; a half, in 16.16
                move.l  PB_PERIOD(a1),d0
                move.w  PB_STEPS(a1),d4
                movea.w d4,a5                   ; those of the first octave
                move.w  d4,d7
                lsr.w   #7,d7                   ; and those of a line, 2^n
                move.w  d7,d5
                swap    d7
                move.w  #7,d7                   ; the shift, 7 + n
.line:          lsr.w   #1,d5
                beq.s   .point
                addq.w  #1,d7
                bra.s   .line
.point:         move.l  d0,d1
                swap    d1
                mulu    #PITCH_RATIO,d1
                move.w  d0,d2
                mulu    #PITCH_RATIO,d2
                clr.w   d2
                swap    d2
                add.l   d2,d1
                lsr.l   d7,d1                   ; the slope of the line
                move.l  d7,d5
                swap    d5
                movea.w d5,a1
.period:        move.l  d0,d2
                movea.l a2,a3
                move.w  d6,d3
.octave:        move.l  d2,d5
                add.l   a4,d5
                swap    d5
                rol.w   #8,d5                   ; the fine half, the coarse one
                move.w  d5,(a3)
                adda.w  d4,a3
                adda.w  d4,a3
                lsr.l   #1,d2
                sub.w   d4,d3
                bgt.s   .octave
                addq.l  #2,a2
                sub.l   d1,d0
                subq.w  #1,d6
                beq.s   .periods
                subq.w  #1,a5
                move.w  a5,d5
                beq.s   .periods
                subq.w  #1,a1
                move.w  a1,d5
                bne.s   .period
                bra.s   .point
.periods:       movea.l (sp)+,a2
                movea.l (sp)+,a1
                moveq   #0,d0
                move.w  PB_ENTRIES(a1),d0
                add.l   d0,d0
                adda.l  d0,a2
.none:          rts

; ymxr_pcode: writes the parts of a source. a1 is a pair in the pitch block, a3
; has the levels, with the last two before them and the first after them, and d7
; is their number. a2 is the first free byte, and becomes the one after the
; parts. Returns the list of the rows in a4, the fill in a5 and the short fill
; in d1. d0 and d2 to d6 are clobbered.
;
; The list has two words for each 32 bytes of a chain, and its last entry also
; comes before the first one.
ymxr_pcode:     movem.l a0/a6,-(sp)
                lea     -PG_SIZE(sp),sp
                moveq   #PV_ROW,d0
                cmp.b   #PITCH_ENVELOPE,2(a1)
                bne.s   .size
                moveq   #PE_ROW,d0
.size:          move.w  d0,PG_ROW(sp)
                addq.l  #4,a2
                movea.l a2,a4
; Two passes, because the first rows can have the level of the last one.
                moveq   #1,d6
.pass:          movea.l a4,a2
                moveq   #0,d4                   ; the row
                moveq   #0,d5                   ; its first byte in a chain
.place:         cmp.w   #PV_ROW,PG_ROW(sp)
                beq.s   .voice
                moveq   #PE_AIM,d0
                moveq   #PE_COARSE,d3
                add.w   d5,d0
                add.w   d5,d3
                move.w  d0,(a2)+
                move.w  d3,(a2)+
                bra.s   .placed
.voice:         move.b  (a3,d4.w),d1
                cmp.b   -1(a3,d4.w),d1
                bcs.s   .lower
                bne.s   .higher
                moveq   #PV_SAMEAIM,d0          ; d3 stays: the level before
                bra.s   .aimed
.higher:        moveq   #PV_RISEAIM,d0
                moveq   #PV_RISECOARSE,d3
                bra.s   .own
.lower:         moveq   #PV_FALLAIM,d0
                moveq   #PV_FALLCOARSE,d3
.own:           add.w   d5,d3
.aimed:         add.w   d5,d0
.placed:        move.w  d0,(a2)+
                move.w  d3,(a2)+
                add.w   PG_ROW(sp),d5
                addq.w  #1,d4
                cmp.w   d7,d4
                bcs.s   .place
                dbra    d6,.pass
                move.l  -4(a2),-4(a4)

; The fill. The period is in d0 and d1 in turn, so the other one has that of the
; level above.
                move.l  a2,PG_FILL(sp)
                move.w  PG_ROW(sp),d0
                subq.w  #2,d0
                move.w  d0,PG_WORD(sp)
                movea.l sp,a6                   ; the comparisons
                moveq   #0,d6
                move.b  3(a1),d6
                subq.w  #1,d6                   ; the level
                moveq   #0,d3                   ; the register
.level:         move.w  #$D8DB,(a2)+            ; adda.w (a3)+,a4
                move.w  d3,d0
                ror.w   #7,d0
                or.w    #$3014,d0
                move.w  d0,(a2)+                ; move.w (a4),d0
                moveq   #0,d5                   ; the levels above it that are
                                                ; next to it in the source
                moveq   #0,d4                   ; the row
.row:           moveq   #0,d0
                move.b  (a3,d4.w),d0
                moveq   #0,d1
                move.b  -1(a3,d4.w),d1
                cmp.w   d6,d0
                bne.s   .other
                cmp.w   d0,d1
                bne.s   .halves
                cmp.w   #PV_ROW,PG_ROW(sp)
                beq.s   .nextrow
.halves:        move.w  d4,d2
                mulu    PG_ROW(sp),d2
                lsr.w   #3,d2
                move.w  2(a4,d2.w),d2           ; its coarse half
                eori.w  #8,d2
                move.w  #$3B40,(a2)             ; move.w d0,d16(a5): the fine
                or.w    d3,(a2)+
                move.w  d2,(a2)+
                eori.w  #8,d2
                move.w  #$1B40,(a2)             ; move.b d0,d16(a5)
                or.w    d3,(a2)+
                move.w  d2,(a2)+
.other:         cmp.w   d1,d0
                beq.s   .nextrow
                bcc.s   .ordered
                exg     d0,d1
.ordered:       cmp.w   d6,d1                   ; the lower one of the two
                bne.s   .nextrow
                bset    d0,d5
.nextrow:       addq.w  #1,d4
                cmp.w   d7,d4
                bcs.s   .row
; The comparisons of the coarse half with that of each such level. A
; subtraction leaves the result in X. For a voice the period of the level above
; is at most that of this one, and for the envelope it can be longer.
                move.w  d6,d0
.above:         addq.w  #1,d0
                cmp.w   #16,d0
                bcc.s   .below
                btst    d0,d5
                beq.s   .above
                moveq   #1,d1
                eor.w   d3,d1                   ; the period of the level above
                move.w  d0,d2
                sub.w   d6,d2
                subq.w  #1,d2
                beq.s   .compare
                moveq   #-1,d4                  ; a level further up: it is in
.find:          addq.w  #1,d4                   ; a handler already
                cmp.b   (a3,d4.w),d0
                bne.s   .find
                mulu    PG_ROW(sp),d4
                lsr.w   #3,d4
                move.w  #$142D,(a2)+            ; move.b d16(a5),d2
                move.w  2(a4,d4.w),(a2)+
                moveq   #2,d1
.compare:       cmpa.l  sp,a6                   ; the first one of a group
                bne.s   .subtract
                move.w  #$7600,(a2)+            ; moveq #0,d3
.subtract:      move.w  d1,d2
                ror.w   #7,d2
                or.w    #$9000,d2
                or.w    d3,d2
                move.w  d2,(a2)+                ; sub.b d0,d1
                cmp.w   #PV_ROW,PG_ROW(sp)
                beq.s   .shift
                or.w    #$4400,d1
                move.w  d1,(a2)+                ; neg.b d1
.shift:         move.w  #$D743,(a2)+            ; addx.w d3,d3
                move.b  d6,(a6)+
                move.b  d0,(a6)+
                lea     PG_STEPS+32(sp),a0
                cmpa.l  a0,a6
                bne.s   .above
                bsr     ymxr_pchange
                bra.s   .above
.below:         eori.w  #1,d3
                dbra    d6,.level
                cmpa.l  sp,a6
                beq.s   .filled
                bsr     ymxr_pchange
.filled:        move.w  #$49FA,(a2)+            ; lea d16(pc),a4
                move.l  a4,d0
                sub.l   a2,d0
                move.w  d0,(a2)+
                move.w  #$4E75,(a2)+            ; rts

; The short fill.
                move.l  a2,-(sp)
                moveq   #0,d6
                move.b  3(a1),d6
                subq.w  #1,d6
.short:         move.w  #$D8DB,(a2)+            ; adda.w (a3)+,a4
                movea.l a2,a0
                addq.l  #2,a2
                moveq   #0,d4
                moveq   #0,d5
.fine:          cmp.b   (a3,d4.w),d6
                bne.s   .nextfine
                cmp.b   -1(a3,d4.w),d6
                bne.s   .put
                cmp.w   #PV_ROW,4+PG_ROW(sp)
                beq.s   .nextfine
.put:           move.w  d5,d0
                lsr.w   #3,d0
                move.w  2(a4,d0.w),d0
                eori.w  #8,d0
                move.w  #$1B40,(a2)+            ; move.b d0,d16(a5)
                move.w  d0,(a2)+
.nextfine:      add.w   4+PG_ROW(sp),d5
                addq.w  #1,d4
                cmp.w   d7,d4
                bcs.s   .fine
                move.w  #$1014,(a0)             ; move.b (a4),d0
                move.l  a2,d0
                sub.l   a0,d0
                subq.w  #6,d0
                bne.s   .several
                move.w  #$1B54,(a0)+            ; one handler alone: move.b
                move.w  2(a0),(a0)              ; (a4),d16(a5)
                subq.l  #2,a2
.several:       dbra    d6,.short
                move.w  #$4E75,(a2)+            ; rts
                move.l  (sp)+,d1
                movea.l PG_FILL(sp),a5
                lea     PG_SIZE(sp),sp
                movem.l (sp)+,a0/a6
                rts

; ymxr_pchange: ends a group of 1 to 16 comparisons in the fill. The code that
; it writes compares the mask in d3 with the word of the chain, and changes the
; handlers for each bit that differs. The levels of the comparisons are at
; PG_STEPS of the caller, up to a6. a6 is the first of these again. d0, d3, d5
; and d6 are kept, and d1, d2, d4, a0 and a5 are clobbered.
ymxr_pchange:   movem.l d0/d3/d5/d6,-(sp)
PGF             equ     20                      ; from here to the caller's
                move.w  PGF+PG_WORD(sp),d0
                move.w  #$342D,(a2)+            ; move.w d16(a5),d2
                move.w  d0,(a2)+
                move.w  #$3B43,(a2)+            ; move.w d3,d16(a5)
                move.w  d0,(a2)+
                move.l  #$B7426700,(a2)+        ; eor.w d3,d2 and beq.w
                move.l  a2,PGF+PG_SKIP(sp)
                addq.l  #2,a2
; The first comparison goes to the highest bit, of a byte for up to 8.
                lea     PGF+PG_STEPS(sp),a5
                move.l  a6,d0
                sub.l   a5,d0
                lsr.w   #1,d0
                moveq   #16,d1
                move.w  #$D442,PGF+PG_ADD(sp)   ; add.w d2,d2
                move.w  #$E14A,d2               ; lsl.w #n,d2
                cmp.w   #8,d0
                bhi.s   .size
                moveq   #8,d1
                move.w  #$D402,PGF+PG_ADD(sp)   ; add.b d2,d2
                move.w  #$E10A,d2               ; lsl.b #n,d2
.size:          sub.w   d0,d1
                beq.s   .aligned
                ror.w   #7,d1
                or.w    d2,d1
                move.w  d1,(a2)+
.aligned:       move.l  #$383C0000|PV_FLIP,(a2)+        ; move.w #n,d4
                move.w  #$7A08,(a2)+            ; moveq #8,d5
.step:          move.b  (a5)+,d5                ; the lower level
                move.b  (a5)+,d6                ; and the higher one
                move.w  PGF+PG_ADD(sp),(a2)+
                move.w  #$6400,(a2)+            ; bcc.w
                movea.l a2,a0
                addq.l  #2,a2
                moveq   #0,d4                   ; the row
                moveq   #0,d3                   ; its first byte in a chain
.row:           move.b  (a3,d4.w),d0
                move.b  -1(a3,d4.w),d1
                cmp.b   d5,d0
                bne.s   .up
                cmp.b   d6,d1
                beq.s   .aim
.up:            cmp.b   d6,d0
                bne.s   .nextrow
                cmp.b   d5,d1
                bne.s   .nextrow
                cmp.w   #PV_ROW,PGF+PG_ROW(sp)
                bne.s   .aim
                move.w  #$B96D,(a2)+            ; eor.w d4,d16(a5): the write
                moveq   #PV_LAST,d2             ; of the coarse half or rte
                add.w   d3,d2
                bra.s   .change
.aim:           move.w  #$BB2D,(a2)+            ; eor.b d5,d16(a5): the aim in
                move.w  d3,d2                   ; the row before
                lsr.w   #3,d2
                move.w  -4(a4,d2.w),d2
                addq.w  #1,d2
.change:        move.w  d2,(a2)+
.nextrow:       add.w   PGF+PG_ROW(sp),d3
                addq.w  #1,d4
                cmp.w   d7,d4
                bcs.s   .row
                move.l  a2,d0
                sub.l   a0,d0
                move.w  d0,(a0)
                cmpa.l  a6,a5
                bcs.s   .step
                movea.l PGF+PG_SKIP(sp),a0
                move.l  a2,d0
                sub.l   a0,d0
                move.w  d0,(a0)
                move.w  PGF+PG_ROW(sp),d0
                add.w   d0,PGF+PG_WORD(sp)
                lea     PGF+PG_STEPS(sp),a6
                movem.l (sp)+,d0/d3/d5/d6
                rts

; ymxr_pchain: writes a chain, in which every coarse half stays. a1 is the pair
; in the pitch block, a3 has the levels, a4 the rows of the source, and d7 is
; their number. a2 is the first free byte, and becomes the one after the chain.
; Returns the chain in a5. d2 is kept, and d0, d1 and d3 to d6 are clobbered.
;
; The chain begins at a multiple of the bytes of a row, and it is in one block
; of 64 KB, so that an aim writes the low word of the vector alone.
ymxr_pchain:    movem.l d2/a0,-(sp)
                moveq   #PV_ROW,d5
                moveq   #0,d6
                move.b  2(a1),d6
                add.w   d6,d6
                cmp.b   #PITCH_ENVELOPE,2(a1)
                bne.s   .voice
                moveq   #PE_ROW,d5
                moveq   #11,d6
.voice:         lsl.w   #8,d6                   ; the select of the fine half
                move.l  a2,d0
                add.l   d5,d0
                subq.l  #1,d0
                move.w  d5,d1
                neg.w   d1
                and.w   d1,d0
                move.w  d7,d1
                mulu    d5,d1
                subq.w  #1,d1
                add.w   d0,d1
                bcc.s   .inblock
                clr.w   d0
                add.l   #$10000,d0
.inblock:       movea.l d0,a5
                moveq   #0,d0
                move.b  (a1),d0                 ; the effect
                mulu    #6,d0
                lea     ymxr_pwords(pc),a0
                adda.w  d0,a0
                moveq   #0,d4                   ; the row
                movea.l a5,a2
.row:           move.b  (a3,d4.w),d0            ; its level
                move.b  -1(a3,d4.w),d1          ; and the one before it
; The aim: the entry of the next row without the coarse half.
                move.w  a2,d2
                add.w   d5,d2
                addq.w  #1,d4
                cmp.w   d7,d4
                bcs.s   .in
                move.w  a5,d2                   ; after the last row the first
.in:            move.b  (a3,d4.w),d3
                cmp.w   #PV_ROW,d5
                bne.s   .envelope
                cmp.b   d0,d3
                beq.s   .aimed                  ; the same level: the first byte
                bcs.s   .lower
                .if     PV_RISE
                addq.w  #PV_RISE,d2
                .endif
                bra.s   .aimed
.lower:         addq.w  #PV_FALL,d2
.aimed:         cmp.b   d1,d0
                beq.s   .same
                bcs.s   .falls
                .if     PV_RISE
                addq.l  #PV_RISE,a2
                .endif
                bsr.s   .aim
                bsr.s   .fine
                bsr.s   .coarse
                move.w  #$4E73,-8(a2)           ; an rte over its first word
                bra.s   .end
.falls:         bsr.s   .coarse
                bsr.s   .fine
.same:          bsr.s   .aim
.end:           move.w  #$4E73,(a2)             ; rte
                move.w  d4,d0
                mulu    d5,d0
                lea     (a5,d0.w),a2
                clr.w   -2(a2)                  ; the word for a mask
                cmp.w   d7,d4
                bcs.s   .row
                movem.l (sp)+,d2/a0
                rts

; A row for the envelope: the coarse half, the fine half and the shape, whose
; write starts the envelope again.
.envelope:      moveq   #PE_FINE,d1
                cmp.b   d0,d3
                bne.s   .entry
                moveq   #PE_SHAPE,d1
.entry:         add.w   d1,d2
                bsr.s   .coarse
                bsr.s   .fine
                move.w  #$21FC,(a2)+
                move.w  #13*256,(a2)+
                moveq   #15,d0
                and.b   -1(a4,d4.w),d0
                lsl.w   #8,d0
                move.w  d0,(a2)+
                move.w  #YM_SELECT&$FFFF,(a2)+
                bra.s   .same

.coarse:        move.w  #$21FC,(a2)+            ; move.l #imm,(xxx).w
                move.w  d6,(a2)
                add.w   #$0100,(a2)+
                bra.s   .value
.fine:          move.w  #$21FC,(a2)+
                move.w  d6,(a2)+
.value:         clr.w   (a2)+
                move.w  #YM_SELECT&$FFFF,(a2)+
                rts
.aim:           move.w  #$31FC,(a2)+            ; move.w #imm,(xxx).w
                move.w  d2,(a2)+
                move.w  (a0),(a2)+
                .if     YMXR_AEOI=0
                move.w  #$11FC,(a2)+            ; move.b #imm,(xxx).w
                move.l  2(a0),(a2)+
                .endif
                rts
