; pitch.S - a pitch table (YMXR_PITCH=1, a proposal in SPEC.md 8.4): a source
; of levels that moves the tone period of a voice in each tick.
;
; A source for a pitch target has a level in each row, 0 to 15. The rows of the
; tune select a map for the depth, and the position of the note. A map has the
; distance of each level from the note, in steps of the table of periods, so
; the period of a level is one read of that table. The numbers of the maps and
; of the positions add up, and do not multiply.
;
; A tick has a handler for each row of the source, a chain, in the workspace.
; A handler writes the period of its level, aims the vector at the handler of
; the next row and ends the interrupt. So a tick reads no place, no marker and
; no level. The handler of a row has three entries:
;
; - Both halves of the period. The order of the two writes is safe for the
;   step of this row: if the level rises, the period falls, and the fine half
;   comes first. If the level falls, the coarse half comes first. No tick
;   leaves the chip with a period that is below both the old and the new one.
; - The fine half alone, if the coarse half of this level is that of the level
;   before it.
; - No write, if the level is the same as in the row before.
;
; Each pair of an effect and a source has two chains, each with a page of the
; periods of its levels. A change of the note or of the depth writes the page
; and the aims of the chain that does not run, and then moves the vector to the
; same row of that chain. So a tick reads only finished periods, and a change
; masks the interrupts for the move of the vector alone.
;
; The constants are in equates.S.

; ymxr_pstart: starts a pitch source. It fills the page of the chain that does
; not run, and aims the vector at row 0 of that chain. a4 is the record of the
; pair. The other registers are as for ymxr_pfill.
ymxr_pstart:    move.l  a4,FX_PAIR(a3)
                move.b  #SHAPE_PITCH,FX_SHAPE(a3)
                bsr.s   ymxr_pfill
                movea.w PR_VECTOR(a6),a3
                move.l  PS_CHAIN(a2),(a3)
                lea     YM_SELECT.w,a2
                rts

; ymxr_pmove: another note or depth for the pitch source that runs. It fills
; the page of the chain that does not run, and moves the vector to the same row
; there. The row is entered at both halves, because the coarse half on the chip
; is that of the old note.
ymxr_pmove:     cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bne.s   .none
                bsr.s   ymxr_pfill
                movea.w PR_VECTOR(a6),a3
                addq.l  #2,a3
                move.w  PS_LOW(a2),d0
                move.w  PR_IDLE(a6),d1          ; the part that ran until now
                sub.w   PR_SUB+PS_LOW(a6,d1.w),d0       ; from chain to chain
                moveq   #-PC_ROW,d1
                move.w  sr,d3
                move.w  #$2700,sr
                and.w   (a3),d1                 ; the row that comes next
                add.w   d0,d1
                move.w  d1,(a3)
                move.w  d3,sr
                lea     YM_SELECT.w,a2
.none:          rts

; ymxr_pfill: fills the page of the chain that does not run, and makes it the
; one that runs. d0 is the position in bytes, d1 the map, a3 the record of the
; effect and a0 the workspace. Returns the record of the pair in a6 and the
; part of the chain in a2. d0 to d5 and a3 to a6 are clobbered.
;
; The periods of a map fall as the level rises. The levels are read from the
; highest to the lowest, so the coarse half grows from one level to the next,
; and the borrow of the subtraction is the mark of a step.
ymxr_pfill:     movea.l FX_PAIR(a3),a6
                movea.l WS_PERIODS(a0),a4
                adda.w  d0,a4
                movea.l PR_LIST(a6),a3
                and.w   #$FF,d1
                add.w   d1,d1
                adda.w  (a3,d1.w),a3            ; the map
                move.w  PR_IDLE(a6),d5
                lea     PR_SUB(a6,d5.w),a2
                movea.l PS_PAGE(a2),a5
                eori.w  #PS_SIZE,PR_IDLE(a6)
                moveq   #0,d4
                moveq   #-1,d0
                moveq   #-1,d1
                move.w  PR_FILL(a6),d3
                jmp     ymxr_plevels(pc,d3.w)
; One level: its period, its two cells and the mark of a step. Each block is 16
; bytes.
PLEVEL_LEVEL    set     15
                .macro  PLEVEL  cur,prev
                adda.w  (a3)+,a4
                move.w  (a4),\cur               ; the fine and the coarse half
                move.w  \cur,PLEVEL_LEVEL*4+2(a5)
                move.b  \cur,PLEVEL_LEVEL*4+2+PG_COARSE(a5)
                sub.b   \cur,\prev
                addx.w  d4,d4
PLEVEL_LEVEL    set     PLEVEL_LEVEL-1
                .endm
ymxr_plevels:   .rept   8
                PLEVEL  d1,d0
                PLEVEL  d0,d1
                .endr
                .if     (*-ymxr_plevels)<>256
                .error  "a level of the fill is not 16 bytes"
                .endif
                move.w  PS_MARKS(a2),d3
                cmp.w   d3,d4
                bne.s   ymxr_paims
                rts

; The steps of the coarse half are between other levels than before. The rows
; that cross an old step get the entry for the fine half alone, and then the
; rows that cross a new one get the entry for both halves. A list has an index
; of 15 less its level, which is what the count of the dbcs is at that bit.
ymxr_paims:     move.w  d4,PS_MARKS(a2)
                movea.l PS_CHAIN(a2),a4
                move.w  a4,d5
                move.w  d4,d0                   ; the steps that are gone
                not.w   d0
                and.w   d3,d0
                beq.s   .set
                moveq   #15,d1
.oldbit:        lsr.w   #1,d0
                dbcs    d1,.oldbit
                bcc.s   .set
                lea     PR_HEADS(a6),a3
                adda.w  d1,a3
                adda.w  d1,a3
                adda.w  (a3),a3
                move.w  (a3)+,d3
                bmi.s   .oldnext
.old:           movea.w (a3)+,a5                ; the aim
                move.w  (a3)+,d2
                add.w   d5,d2
                move.w  d2,(a4,a5.w)
                dbra    d3,.old
.oldnext:       dbra    d1,.oldbit
.set:           moveq   #15,d1
.newbit:        lsr.w   #1,d4
                dbcs    d1,.newbit
                bcc.s   .done
                lea     PR_HEADS(a6),a3
                adda.w  d1,a3
                adda.w  d1,a3
                adda.w  (a3),a3
                move.w  (a3)+,d3
                bmi.s   .newnext
.new:           movea.w (a3)+,a5
                moveq   #-PC_ROW,d2             ; both halves: the first byte
                and.w   (a3)+,d2                ; of the row
                add.w   d5,d2
                move.w  d2,(a4,a5.w)
                dbra    d3,.new
.newnext:       dbra    d1,.newbit
.done:          rts

; The words of each effect in its chains: the low word of its vector, the end
; of its interrupt and the register for that.
ymxr_pwords:    dc.w    $134+2,$00DF,$FA0F
                dc.w    $110+2,$00EF,$FA11
                dc.w    $120+2,$00FE,$FA0F
                dc.w    $114+2,$00DF,$FA11

; ymxr_pinit: makes the table of periods and the chains of a tune with a pitch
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

; The table of periods: the first octave from the ratio of a step, and each
; later one as half of the octave before it.
                movea.l WS_IMAGE(a6),a3
                move.l  IM_FORMAT+4(a3),d0      ; the bytes of the state
                addq.l  #3,d0
                and.b   #$FC,d0
                lea     WS_STATE(a6),a2
                adda.l  d0,a2
                move.l  a2,WS_PERIODS(a6)
                move.l  PB_PERIOD(a1),d0
                move.w  PB_ENTRIES(a1),d6
                move.w  #PITCH_RATIO,d7
                move.w  #PITCH_STEPS-1,d5
.period:        move.w  d6,d2                   ; the entries from here on
                ble.s   .periods
                move.l  d0,d1
                movea.l a2,a3
.octave:        move.l  d1,d3
                add.l   #$8000,d3
                swap    d3
                rol.w   #8,d3                   ; the fine half, the coarse one
                move.w  d3,(a3)
                lea     PITCH_STEPS*2(a3),a3
                lsr.l   #1,d1
                sub.w   #PITCH_STEPS,d2
                bgt.s   .octave
                move.l  d0,d1
                swap    d1
                mulu    d7,d1
                move.w  d0,d2
                mulu    d7,d2
                clr.w   d2
                swap    d2
                add.l   d2,d1
                lsr.l   #8,d1
                lsr.l   #1,d1
                sub.l   d1,d0
                addq.l  #2,a2
                subq.w  #1,d6
                dbra    d5,.period
.periods:       movea.l WS_PERIODS(a6),a2
                moveq   #0,d0
                move.w  PB_ENTRIES(a1),d0
                add.l   d0,d0
                adda.l  d0,a2                   ; the first free byte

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
                lea     DT_PAYLOAD(a3),a3       ; its rows
; The two chains begin at a multiple of 32, in one block of 64 KB, so that an
; aim writes the low word of the vector alone.
                move.l  a2,d1
                add.l   #PC_ROW-1,d1
                and.b   #-PC_ROW,d1
                move.w  d7,d2
                lsl.w   #6,d2                   ; the bytes of both
                move.w  d1,d3
                add.w   d2,d3
                bcc.s   .inblock
                beq.s   .inblock
                clr.w   d1
                add.l   #$10000,d1
.inblock:       movea.l d1,a2                   ; the first chain
                lea     (a2,d2.w),a5            ; its page
                lea     PG_SIZE*2(a5),a4        ; the record
; The entry of the source in WS_SOURCES.
                add.w   d0,d0
                move.l  a4,WS_SOURCES-8(a6,d0.w)
                moveq   #TAG_PITCH,d1
                move.l  d1,WS_SOURCES-4(a6,d0.w)
; The selects of the two pages.
                move.l  a4,-(sp)
                moveq   #0,d0
                move.b  2(a1),d0                ; the voice
                add.w   d0,d0                   ; its fine register
                ror.w   #8,d0
                swap    d0
                movea.l a5,a4
                moveq   #2-1,d2
.page:          moveq   #16-1,d1
.fine:          move.l  d0,(a4)+
                dbra    d1,.fine
                add.l   #$01000000,d0
                moveq   #16-1,d1
.coarse:        move.l  d0,(a4)+
                dbra    d1,.coarse
                sub.l   #$01000000,d0
                dbra    d2,.page
                movea.l (sp)+,a4
; The record and the two chains.
                moveq   #0,d5
                move.b  (a1),d5                 ; the effect
                mulu    #6,d5
                lea     ymxr_pwords(pc),a3
                move.w  (a3,d5.w),d0
                subq.w  #2,d0
                clr.w   (a4)+                   ; PR_IDLE
                move.w  d0,(a4)+                ; PR_VECTOR
                moveq   #16,d0
                sub.b   3(a1),d0                ; the levels that it has not
                lsl.w   #4,d0
                move.w  d0,(a4)+                ; PR_FILL
                moveq   #0,d0
                move.w  4(a1),d0
                add.l   (sp),d0
                move.l  d0,(a4)+                ; PR_LIST
                moveq   #0,d0
                move.b  1(a1),d0
                lsl.w   #2,d0
                move.l  TF_INDEX-4(a0,d0.w),d1
                add.l   d1,d1
                asr.l   #1,d1
                lea     DT_PAYLOAD(a0,d1.l),a3  ; the rows
                moveq   #2-1,d4
.chain:         move.l  a2,(a4)+                ; PS_CHAIN
                move.l  a5,(a4)+                ; PS_PAGE
                clr.w   (a4)+                   ; PS_MARKS
                move.w  a2,(a4)+                ; PS_LOW
                bsr.s   ymxr_pchain
                lea     PG_SIZE(a5),a5
                dbra    d4,.chain
                bsr     ymxr_plists
                movea.l a4,a2                   ; the first free byte
                addq.l  #PB_PAIR,a1
.next:          dbra    d6,.pair
                addq.l  #4,sp
                movem.l (sp)+,d0-d7/a0-a5
                rts

; ymxr_pchain: writes one chain, of the fine half alone in each row. a2 is its
; first byte, and a5 its page. a3 has the levels, d7 is their number, and d5 the
; offset of the effect in ymxr_pwords. Returns the end of the chain in a2.
ymxr_pchain:    movem.l d0-d6/a3-a4,-(sp)
                lea     ymxr_pwords(pc),a4
                adda.w  d5,a4
                move.w  a2,d6                   ; the first row
                moveq   #$7F,d3
                and.b   -1(a3,d7.w),d3          ; the level before row 0
                move.w  d7,d4
.row:           moveq   #$7F,d0
                and.b   (a3)+,d0                ; the level
                move.w  d0,d1
                add.w   d1,d1
                add.w   d1,d1
                add.w   a5,d1
                sub.w   a2,d1                   ; its fine half, from the row
                moveq   #PC_ROW,d5
                add.w   a2,d5                   ; the next row
                move.w  #$21FA,(a2)+            ; move.l d16(pc),(xxx).w
                cmp.w   d3,d0
                bcs.s   .falls
                subq.w  #2,d1
                move.w  d1,(a2)+                ; the fine half,
                move.w  #YM_SELECT&$FFFF,(a2)+
                move.w  #$21FA,(a2)+
                add.w   #PG_COARSE-6,d1
                move.w  d1,(a2)+                ; the coarse one
                move.w  #YM_SELECT&$FFFF,(a2)+
                move.w  #$21FA,(a2)+
                sub.w   #PG_COARSE+6,d1
                bra.s   .last
.falls:         add.w   #PG_COARSE-2,d1
                move.w  d1,(a2)+                ; the coarse half
                move.w  #YM_SELECT&$FFFF,(a2)+
                move.w  #$21FA,(a2)+
                sub.w   #PG_COARSE+6,d1
.last:          move.w  d1,(a2)+                ; and the fine one, the last
                move.w  #YM_SELECT&$FFFF,(a2)+
; The aim: the entry of the next row without the coarse half.
                move.w  d0,d3
                subq.w  #1,d4
                bne.s   .inside
                move.w  d6,d5                   ; after the last row the first
                suba.w  d7,a3
.inside:        moveq   #$7F,d2
                and.b   (a3),d2
                cmp.w   d3,d2
                bhi.s   .rises
                beq.s   .equal
                addq.w  #PC_RISE,d5
                bra.s   .aim
.equal:         add.w   #PC_NONE,d5
                bra.s   .aim
.rises:         add.w   #PC_FALL,d5
.aim:           move.w  #$31FC,(a2)+            ; move.w #imm,(xxx).w
                move.w  d5,(a2)+
                move.w  (a4),(a2)+
                move.w  #$11FC,(a2)+            ; move.b #imm,(xxx).w
                move.l  2(a4),(a2)+
                move.w  #$4E73,(a2)+            ; rte
                moveq   #PC_ROW-1,d1            ; to the next multiple of 32
                move.l  a2,d2
                add.l   d1,d2
                and.b   #-PC_ROW,d2
                movea.l d2,a2
                tst.w   d4
                bne     .row
                movem.l (sp)+,d0-d6/a3-a4
                rts

; ymxr_plists: writes the heads and the lists of a pair. a4 is the place of the
; heads, a3 has the levels, and d7 is their number. Returns the end in a4.
ymxr_plists:    movem.l d0-d6/a0-a2,-(sp)
                lea     32(a4),a2
                moveq   #15,d6                  ; the level below the step
.head:          move.l  a2,d0
                sub.l   a4,d0
                move.w  d0,(a4)+                ; the list, from its head
                movea.l a2,a1
                move.w  #-1,(a2)+               ; its rows less 1
                movea.l a3,a0
                moveq   #$7F,d2
                and.b   -1(a3,d7.w),d2          ; the last level
                moveq   #$7F,d3
                and.b   -2(a3,d7.w),d3          ; and the one before it
                move.w  d7,d4
                subq.w  #1,d4
                lsl.w   #5,d4
                add.w   #PC_AIMF,d4
                cmp.w   d3,d2
                bcc.s   .aimed
                subq.w  #PC_AIMF-PC_AIMR,d4     ; the aim of the last row
.aimed:         moveq   #0,d5
.scan:          moveq   #$7F,d0
                and.b   (a0)+,d0
                cmp.w   d6,d2
                shi     d1
                cmp.w   d6,d0
                shi     d3
                cmp.b   d1,d3
                beq.s   .apart
                addq.w  #1,(a1)
                move.w  d4,(a2)+                ; the aim at this row
                moveq   #PC_RISE,d1
                cmp.w   d2,d0
                bcs.s   .entry
                moveq   #PC_FALL,d1
.entry:         add.w   d5,d1
                move.w  d1,(a2)+
.apart:         move.w  d5,d4
                add.w   #PC_AIMF,d4
                cmp.w   d2,d0
                bcc.s   .own
                subq.w  #PC_AIMF-PC_AIMR,d4
.own:           move.w  d0,d2
                add.w   #PC_ROW,d5
                move.w  d5,d1
                lsr.w   #5,d1
                cmp.w   d7,d1
                bcs.s   .scan
                dbra    d6,.head
                movea.l a2,a4
                movem.l (sp)+,d0-d6/a0-a2
                rts
