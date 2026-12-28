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
; handler. So a tick reads no place, no marker and no level. The handler of a
; row has these entries:
;
; - Both halves of the period. The order of the two writes is safe for the
;   step of this row: if the level rises, the period falls, and the fine half
;   comes first. If the level falls, the coarse half comes first. So the chip
;   never has a period that is below both the old and the new one.
; - The fine half alone, if the coarse half of this level is that of the level
;   before it.
; - No write, if the level is that of the row before.
;
; The writes of the frame are in the instructions of a chain as well, so init
; writes that code too: the fill of a chain. For each level it reads the
; period, and writes it into the handlers of the rows with that level. For each
; two levels that follow each other in the source it compares the coarse
; halves. If the result is another one than before, the fill changes the aims
; of the rows where one of the two follows the other, and also the condition of
; the branch that made the comparison.
;
; Each pair of an effect and a source has two chains. A change of the note or
; of the depth fills the chain that does not run, and then moves the vector to
; the same row of that chain. So a tick reads only finished periods, and a
; change masks the interrupts for the move of the vector alone.
;
; The constants are in equates.S.

; PFILL: fills the chain that does not run, and makes it the one that runs. d2
; is the position with bit 15 set, d1 the map, a3 the record of the effect and
; a0 the workspace. Leaves the record of the pair in a6, this chain in a5 and
; the other one in d4. d0 to d3 and a3 to a6 are clobbered.
                .macro  PFILL
                movea.l FX_PAIR(a3),a6
                movea.l PR_TABLE(a6),a4
                add.w   d2,d2                   ; bytes, without the set bit
                adda.w  d2,a4
                movea.l PR_LIST(a6),a3
                add.w   d1,d1
                adda.w  (a3,d1.w),a3            ; the map
                movem.l (a6),d4/a5              ; PR_NOW and PR_IDLE
                move.l  a5,(a6)
                move.l  d4,PR_IDLE(a6)
                move.w  PR_CODE(a6),d3
                jsr     (a5,d3.w)
                movea.w PR_VECTOR(a6),a3
                .endm

; ymxr_pstart: starts a pitch source, at row 0 of the chain that does not run.
; a4 is the record of the pair, and the other registers are as for PFILL.
ymxr_pstart:    move.l  a4,FX_PAIR(a3)
                move.b  #SHAPE_PITCH,FX_SHAPE(a3)
                PFILL
                move.l  a5,(a3)
                rts

; ymxr_pkeep: starts a pitch source without a reset of the place. a4 is the
; record of the pair, and the other registers are as for PFILL. If the source
; runs already, only the note and the depth are other ones. For another pitch
; source, a tick plays next the row at the same part of the cycle: row n of L
; rows becomes row n * M / L of M rows. A tick can come during the calculation
; of that row. The vector is another one then, and the row is calculated once
; more, with the interrupts masked (about 300 cycles). At 20,000 ticks in a
; second there can be a tick in every such calculation.
ymxr_pkeep:     cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bne.s   ymxr_pstart             ; another kind of source ran
                movea.l FX_PAIR(a3),a5
                cmpa.l  a4,a5
                beq.s   ymxr_pmove
                move.l  (a5),-(sp)              ; the chain that runs
                move.w  PR_CODE(a5),-(sp)       ; and the bytes of its rows
                move.l  a4,FX_PAIR(a3)
                PFILL
                addq.l  #2,a3
                move.w  PR_CODE(a6),d0
                move.w  sr,d3
.again:         move.w  (a3),d2
                moveq   #-PC_ROW,d1
                and.w   d2,d1
                sub.w   4(sp),d1                ; the row in the old chain
                cmp.w   (sp),d0
                beq.s   .row                    ; as many rows
                mulu    d0,d1
                divu    (sp),d1
                and.w   #-PC_ROW,d1
.row:           lea     (a5,d1.w),a4
                move.w  #$2700,sr
                cmp.w   (a3),d2
                bne.s   .again
                move.l  a4,-2(a3)
                move.w  d3,sr
                addq.l  #6,sp
                rts

; ymxr_pmove: another note or depth for the pitch source that runs. The row
; that comes next is entered at both halves, because the coarse half on the
; chip is that of the old note.
ymxr_pmove:     cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bne.s   .none
                PFILL
                addq.l  #2,a3
                move.w  a5,d0
                sub.w   d4,d0                   ; from chain to chain
                moveq   #-PC_ROW,d1
                move.w  sr,d3
                move.w  #$2700,sr
                and.w   (a3),d1                 ; the row that comes next
                add.w   d0,d1
                move.w  d1,(a3)
                move.w  d3,sr
.none:          rts

; ymxr_preset: a row that resets the place of a pitch source, and starts none.
; a3 is the record of the effect.
ymxr_preset:    movea.l FX_PAIR(a3),a5
                movea.w PR_VECTOR(a5),a3
                move.l  (a5),(a3)
                rts

; The words of each effect in its chains: the low word of its vector, the end
; of its interrupt and the register for that.
ymxr_pwords:    dc.w    $134+2,$00DF,$FA0F
                dc.w    $110+2,$00EF,$FA11
                dc.w    $120+2,$00FE,$FA0F
                dc.w    $114+2,$00DF,$FA11

; ymxr_pinit: makes the tables of periods and the chains of a tune with a pitch
; block, in the workspace after the state block. The binder reserves the bytes
; for these as a part of the state (BINARIES.md 1.6). a6 is the workspace.
; Every register is kept.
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
                subq.l  #8,sp
                move.l  a2,(sp)                 ; the table of the voices
                bsr     ymxr_ptable
                move.l  a2,4(sp)                ; and that of the envelope
                addq.l  #PB_TABLE,a1
                bsr     ymxr_ptable
                subq.l  #PB_TABLE,a1

; The pairs. a2 is the first free byte.
                move.w  PB_PAIRS(a1),d6
                move.l  a1,-(sp)                ; the block
                lea     PB_LIST(a1),a1
                bra     .next
.pair:          moveq   #0,d0
                move.b  1(a1),d0                ; the source
                lsl.w   #2,d0
                move.l  TF_INDEX-4(a0,d0.w),d1
                add.l   d1,d1
                asr.l   #1,d1
                movea.l a0,a3
                adda.l  d1,a3                   ; its DTX1 table
                move.w  DT_ROWS+2(a3),d7
                lea     DT_PAYLOAD(a3),a5       ; its rows
; The levels without the marker, with the last two before them and the first
; after them. The address of the rows is before these, for the shapes.
                move.l  a5,(a2)+
                movea.l a2,a3
                addq.l  #2,a3
                move.w  d7,d2
                subq.w  #1,d2
                movea.l a3,a4
.level:         moveq   #$7F,d1
                and.b   (a5)+,d1
                cmp.b   #PITCH_ENVELOPE,2(a1)
                bne.s   .plain
                lsr.b   #4,d1                   ; the shape is below the level
.plain:         move.b  d1,(a4)+
                dbra    d2,.level
                move.b  (a3),(a4)
                move.b  -1(a4),-1(a3)
                move.b  -2(a4),-2(a3)
; The chains begin at a multiple of 64. The rows of the two are in one block of
; 64 KB, so that an aim writes the low word of the vector alone. If they are
; not, the chain is written again at the next block.
                move.l  a4,d1
                add.l   #PC_ROW,d1
                and.b   #-PC_ROW,d1
.first:         movea.l d1,a2                   ; the first chain
                bsr     ymxr_pchain             ; a5 is its end
                move.l  a5,d1
                sub.l   a2,d1
                move.w  d1,d2
                lsr.w   #1,d2
                subq.w  #1,d2                   ; its words, for the copy
                add.w   #PC_ROW-1,d1
                and.w   #-PC_ROW,d1             ; the bytes of a chain
                move.w  d7,d3
                lsl.w   #6,d3
                add.w   d1,d3                   ; to the end of the rows of
                subq.w  #1,d3                   ; the second
                add.w   a2,d3
                bcc.s   .inblock
                move.l  a2,d1
                clr.w   d1
                add.l   #$10000,d1
                bra.s   .first
; The second chain is a copy, with its aims in itself.
.inblock:
                movea.l a2,a4
                lea     (a2,d1.w),a5
.copy:          move.w  (a4)+,(a5)+
                dbra    d2,.copy
                lea     (a2,d1.w),a5
                moveq   #0,d2
.row:           moveq   #PC_AIMSHAPE,d4
                cmp.b   #PITCH_ENVELOPE,2(a1)
                beq.s   .one
                move.b  (a3,d2.w),d3
                moveq   #PC_AIM,d4
                cmp.b   -1(a3,d2.w),d3
                bcs.s   .one
                beq.s   .same
                add.w   d1,PC_RISE+PC_AIM-8(a5) ; the aim of the fine half
                bra.s   .one
.same:          moveq   #PC_SAME+2,d4
.one:           add.w   d1,(a5,d4.w)
                lea     PC_ROW(a5),a5
                addq.w  #1,d2
                cmp.w   d7,d2
                bcs.s   .row
; The record of the pair.
                lea     (a2,d1.w),a5
                lea     (a5,d1.w),a4
                move.l  a4,d3                   ; for WS_SOURCES
                move.l  a2,(a4)+                ; PR_NOW
                move.l  a5,(a4)+                ; PR_IDLE
                moveq   #0,d1
                move.w  4(a1),d1
                add.l   (sp),d1
                move.l  d1,(a4)+                ; PR_LIST
                move.w  d7,d1
                lsl.w   #6,d1
                move.w  d1,(a4)+                ; PR_CODE, after the rows
                moveq   #0,d1
                move.b  (a1),d1
                mulu    #6,d1
                lea     ymxr_pwords(pc),a3
                move.w  (a3,d1.w),d1
                subq.w  #2,d1
                move.w  d1,(a4)+                ; PR_VECTOR
                move.l  4(sp),d1
                cmp.b   #PITCH_ENVELOPE,2(a1)
                bne.s   .voice
                move.l  8(sp),d1
.voice:         move.l  d1,(a4)+                ; PR_TABLE
                add.w   d0,d0
                move.l  d3,WS_SOURCES-8(a6,d0.w)
                moveq   #TAG_PITCH,d1
                move.l  d1,WS_SOURCES-4(a6,d0.w)
                movea.l a4,a2                   ; the first free byte
                addq.l  #PB_PAIR,a1
.next:          dbra    d6,.pair
                lea     12(sp),sp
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

; ymxr_pchain: writes one chain and its fill. a2 is its first byte, a3 has the
; levels, with the last two before them and the first after them. d7 is their
; number, and a1 the pair in the pitch block. Returns the end in a5.
ymxr_pchain:    movem.l d0-d6/a0/a4/a6,-(sp)
                moveq   #0,d5
                move.b  (a1),d5                 ; the effect
                mulu    #6,d5
                lea     ymxr_pwords(pc),a4
                adda.w  d5,a4
                moveq   #11,d6
                cmp.b   #PITCH_ENVELOPE,2(a1)
                beq.s   .register
                moveq   #0,d6
                move.b  2(a1),d6                ; the voice
                add.w   d6,d6
.register:      lsl.w   #8,d6                   ; the select of the fine half
; A row that has the level of the row before it reads the two halves from the
; last row that has them as immediates. a0 is the coarse half there, and a6 the
; fine one. For row 0 that can be one of the last rows. A row for the envelope
; always has the two as immediates.
                cmp.b   #PITCH_ENVELOPE,2(a1)
                beq.s   .halves
                move.w  d7,d0
.back:          subq.w  #1,d0
                move.b  (a3,d0.w),d1
                sub.b   -1(a3,d0.w),d1
                beq.s   .back
                scs     d1                      ; it falls
                lsl.w   #6,d0
                lea     2(a2,d0.w),a0
                lea     10(a2,d0.w),a6
                tst.b   d1
                bne.s   .halves
                exg     a0,a6
.halves:        movea.l a2,a5
                moveq   #0,d4                   ; the row
.row:           move.b  (a3,d4.w),d0            ; its level
                move.b  -1(a3,d4.w),d3          ; and the one before it
; The aim: the entry of the next row without the coarse half.
                moveq   #PC_ROW,d1
                add.w   a5,d1
                addq.w  #1,d4
                cmp.w   d7,d4
                bcs.s   .in
                move.w  a2,d1                   ; after the last row the first
.in:            cmp.b   #PITCH_ENVELOPE,2(a1)
                bne.s   .tone
                moveq   #PC_SHAPE,d2
                cmp.b   (a3,d4.w),d0
                beq.s   .entry
                bra.s   .lower
.tone:          moveq   #PC_SAME,d2
                cmp.b   (a3,d4.w),d0
                beq.s   .entry
                bhi.s   .lower
                moveq   #PC_RISE,d2
                bra.s   .entry
.lower:         moveq   #PC_FALL,d2
.entry:         add.w   d2,d1
                cmp.b   #PITCH_ENVELOPE,2(a1)
                beq     .envelope
                cmp.b   d3,d0
                beq.s   .same
                bcs.s   .falls
                lea     2(a5),a6
                lea     10(a5),a0
                bsr.s   .fine
                bsr.s   .coarse
                bsr     .last
                addq.l  #2,a5                   ; PC_RISE
                bsr.s   .fine
                bsr.s   .last
                bra.s   .pad
.falls:         lea     2(a5),a0
                lea     10(a5),a6
                bsr.s   .coarse
                bsr.s   .fine                   ; PC_FALL
                bsr.s   .last
                bra.s   .pad
.same:          move.l  a0,d2
                bsr.s   .read
                move.l  a6,d2
                bsr.s   .read
                bsr.s   .last                   ; PC_SAME
.pad:           move.l  a5,d2                   ; to the next multiple of 64
                add.l   #PC_ROW-1,d2
                and.b   #-PC_ROW,d2
                movea.l d2,a5
                cmp.w   d7,d4
                bcs     .row
                bra     .fill

; A row for the envelope: both halves in one order, because the write of the
; shape starts the envelope again.
.envelope:      bsr.s   .coarse
                bsr.s   .fine                   ; PC_FALL
                move.w  #$21FC,(a5)+            ; PC_SHAPE
                move.w  #13*256,(a5)+
                movea.l -6(a3),a0
                moveq   #15,d2
                and.b   -1(a0,d4.w),d2
                lsl.w   #8,d2
                move.w  d2,(a5)+
                move.w  #YM_SELECT&$FFFF,(a5)+
                bsr.s   .last
                bra.s   .pad

.coarse:        move.w  #$21FC,(a5)+            ; move.l #imm,(xxx).w
                move.w  d6,(a5)
                add.w   #$0100,(a5)+
                bra.s   .value
.fine:          move.w  #$21FC,(a5)+
                move.w  d6,(a5)+
.value:         clr.w   (a5)+
                move.w  #YM_SELECT&$FFFF,(a5)+
                rts
.read:          move.w  #$21FA,(a5)+            ; move.l d16(pc),(xxx).w
                sub.l   a5,d2
                move.w  d2,(a5)+
                move.w  #YM_SELECT&$FFFF,(a5)+
                rts
.last:          move.w  #$31FC,(a5)+            ; move.w #imm,(xxx).w
                move.w  d1,(a5)+
                move.w  (a4),(a5)+
                .if     YMXR_AEOI=0
                move.w  #$11FC,(a5)+            ; move.b #imm,(xxx).w
                move.l  2(a4),(a5)+
                .endif
                move.w  #$4E73,(a5)+            ; rte
                .if     YMXR_AEOI
                addq.l  #6,a5                   ; the copy is at PC_RISE
                .endif
                rts

; The fill, after the rows. a3 is there the map, a4 the period, and a5 the
; chain. The period is in d0 and d1 in turn, so the other one has that of the
; level above.
.fill:          lea     -32(sp),sp
                movea.l sp,a4                   ; the coarse half of each level
                moveq   #0,d6
                move.b  3(a1),d6
                subq.w  #1,d6                   ; the level
                moveq   #0,d3                   ; the register
.level:         move.w  #$D8DB,(a5)+            ; adda.w (a3)+,a4
                move.w  d3,d0
                ror.w   #7,d0
                or.w    #$3014,d0
                move.w  d0,(a5)+                ; move.w (a4),d0
                moveq   #0,d5                   ; the levels above it that are
                                                ; next to it in the source
                moveq   #0,d4                   ; the row
                moveq   #0,d2                   ; its first byte
.rows:          moveq   #0,d0
                move.b  (a3,d4.w),d0
                moveq   #0,d1
                move.b  -1(a3,d4.w),d1
                cmp.b   #PITCH_ENVELOPE,2(a1)
                bne.s   .sound
                cmp.w   d6,d0
                bne.s   .steps
                move.w  d1,-(sp)
                bra.s   .falling
.sound:         cmp.w   d0,d1
                beq.s   .nextrow
                cmp.w   d6,d0
                bne.s   .steps
                move.w  d1,-(sp)
                cmp.w   d0,d1
                bcs.s   .rising
.falling:       moveq   #PC_FALL+4,d1
                bsr     .putfine
                moveq   #4,d1
                bra.s   .putcoarse
.rising:        moveq   #4,d1
                bsr     .putfine
                moveq   #PC_RISE+4,d1
                bsr     .putfine
                moveq   #12,d1
.putcoarse:     add.w   d2,d1
                move.w  #$1B40,(a5)             ; move.b d0,d16(a5)
                or.w    d3,(a5)+
                move.w  d1,(a5)+
                move.w  d6,d0
                add.w   d0,d0
                move.w  d1,(a4,d0.w)
                move.w  d6,d0
                move.w  (sp)+,d1
.steps:         cmp.w   d1,d0
                bcc.s   .ordered
                exg     d0,d1
.ordered:       cmp.w   d6,d1
                bne.s   .nextrow
                bset    d0,d5
.nextrow:       add.w   #PC_ROW,d2
                addq.w  #1,d4
                cmp.w   d7,d4
                bcs     .rows
; The comparisons of the coarse half with that of each such level.
                move.w  d6,d0
.above:         addq.w  #1,d0
                cmp.w   #16,d0
                bcc.s   .below
                btst    d0,d5
                beq.s   .above
                move.w  d3,d1
                ror.w   #7,d1
                move.w  d0,d2
                sub.w   d6,d2
                subq.w  #1,d2
                bne.s   .far
                or.w    #$B001,d1               ; cmp.b d1,d0: the level above
                eor.w   d3,d1
                move.w  d1,(a5)+
                bra.s   .branch
.far:           or.w    #$B02D,d1               ; cmp.b d16(a5),d0
                move.w  d1,(a5)+
                move.w  d0,d2
                add.w   d2,d2
                move.w  (a4,d2.w),(a5)+
.branch:        move.l  a5,-(sp)
                move.w  #$6600,(a5)+            ; bne.w
                move.b  d6,(a5)+                ; the two levels, for the loop
                move.b  d0,(a5)+                ; below
                bra.s   .above
.below:         eori.w  #1,d3
                dbra    d6,.level
                move.w  #$4E75,(a5)+            ; rts
                bra.s   .toggle

.putfine:       add.w   d2,d1
                move.w  #$3B40,(a5)             ; move.w d0,d16(a5)
                or.w    d3,(a5)+
                move.w  d1,(a5)+
                rts

; For each comparison the code that changes the aims between the two entries of
; a row, and the condition of its branch: eori.b #imm,d16(a5) for each.
.toggle:        cmpa.l  a4,sp
                beq     .built
                movea.l (sp)+,a0                ; the branch
                move.b  2(a0),d5                ; the lower level
                move.b  3(a0),d6                ; and the higher one
                move.w  a5,d0
                sub.w   a0,d0
                subq.w  #2,d0
                move.w  d0,2(a0)
                moveq   #0,d4                   ; the row
                move.w  d7,d2
                subq.w  #1,d2                   ; and the one before it
.step:          lsl.w   #6,d2
                move.b  (a3,d4.w),d0
                move.b  -1(a3,d4.w),d1
                moveq   #PC_FALL,d3
                cmp.b   d0,d1
                bhi.s   .down
                exg     d0,d1
                moveq   #PC_RISE,d3
.down:          cmp.b   d0,d5
                bne.s   .other
                cmp.b   d1,d6
                bne.s   .other
                cmp.b   #PITCH_ENVELOPE,2(a1)
                bne.s   .before
                moveq   #PC_FALL,d3
                moveq   #PC_AIMSHAPE+1,d1
                bra.s   .aim
.before:        move.b  -1(a3,d4.w),d0          ; the row before
                cmp.b   -2(a3,d4.w),d0
                beq.s   .aimsame
                bcs.s   .aimone
                moveq   #PC_RISE+PC_AIM-8+1,d1
                bsr.s   .change
.aimone:        moveq   #PC_AIM+1,d1
                bra.s   .aim
.aimsame:       moveq   #PC_SAME+2+1,d1
.aim:           bsr.s   .change
.other:         move.w  d4,d2
                addq.w  #1,d4
                cmp.w   d7,d4
                bcs.s   .step
                moveq   #1,d3                   ; bne.w or beq.w
                move.w  a0,d2
                sub.w   a2,d2
                moveq   #0,d1
                bsr.s   .change
                move.w  #$6000,(a5)+            ; bra.w
                move.w  a0,d0
                addq.w  #4,d0
                sub.w   a5,d0
                move.w  d0,(a5)+
                bra     .toggle
.change:        move.w  #$0A2D,(a5)+
                move.w  d3,(a5)+
                add.w   d2,d1
                move.w  d1,(a5)+
                rts

.built:         lea     32(sp),sp
                movem.l (sp)+,d0-d6/a0/a4/a6
                rts
