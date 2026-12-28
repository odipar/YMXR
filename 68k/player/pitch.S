; pitch.S - the pitch table (SPEC.md 9): targets 28 to 30, whose sources
; have levels instead of register values. Only a core with YMXR_PITCH=1 has
; this file.
;
; Level v of a source moves the tone period of a voice by (v - 8) equal
; steps in pitch around the position of the note. The rows of the tune set
; that position and the depth, which is the size of a step. One table, which
; init makes, has the period of each position.
;
; A tick does not calculate. Init makes a chain for each pair of a source and
; an effect: a handler for each row of the source, whose operands are the
; values for the chip. When the position or the depth changes, the play call
; reads the period of each level from the table and writes it into the
; handlers of that level.
;
; A handler is 64 bytes, at a multiple of 64:
;
;   level below that of the     level above that of the    the same level
;   row before
;    0  coarse                   0  fine
;    8  fine                     8  coarse
;   16  the end                 16  the end                16  the end
;   30  2 x its level           30  2 x its level          30  2 x its level
;                               32  fine
;                               40  the end
;   54  the distance to the byte with the fine half that the chip has
;
; The end aims the vector at the next row, ends the interrupt, and returns. A
; higher level is a shorter period, so the order of the two halves follows
; from the levels: the coarse half is first if the period becomes longer, and
; the fine half if it becomes shorter. The voice then never has a period
; below both.
;
; Most steps change only the fine half. The handler before such a row aims at
; its fine half alone, at 8 or at 32. The two aims at a row differ only in
; their low byte.
;
; A chain has two copies of its handlers, and the routines that fill them.
; The first routine works in the copy that runs. For a level with the same
; coarse half as before it writes the fine halves: a tick then plays either
; the old period or the new one. For a level with another coarse half it also
; writes that half and the aims beside its rows, with the interrupts off. If
; the position moves far, or more than three levels have another coarse half,
; or one of these is in more than two places of the source, the second routine
; fills the other copy, and the vector then moves to the same row there.

; The pitch block of the bound tune, at TF_PITCH.
PB_CHAINS       equ     0               ; the number of chains
PB_FIRST        equ     2               ; the first index of the table
PB_ENTRIES      equ     4               ; its number of entries
PB_DEPTHS       equ     6               ; the number of depths
PB_AREA         equ     8               ; a long: the area, from WS_STATE
PB_LIST         equ     12              ; for each chain a source, an effect,
                                        ; a voice and 0, and then the depths

; The steps of the table: 1,024 in an octave. A position is in steps of 512.
PT_OCTAVE       equ     1024

; A chain: this header, and from CH_HEAD on the first routine, the second one
; and the two copies. The offsets are from the first routine.
CH_HEAD         equ     60
CH_ROWS         equ     -60             ; the first copy
CH_ALL          equ     -56             ; the second routine
CH_OPERAND      equ     -52             ; where the first one has its copy
CH_BYTES        equ     -48             ; the size of a copy
CH_COPY         equ     -46             ; the copy that runs: 0 or CH_SECOND
CH_SECOND       equ     -44             ; the distance of the copies
CH_POS          equ     -42             ; the last position, in table bytes
CH_DEPTH        equ     -40             ; 2 x the last depth
CH_BUDGET       equ     -38             ; the levels that can have another
                                        ; coarse half: 3, or 0 at a start
CH_VECTOR       equ     -36             ; the address of the vector
CH_SELECT       equ     -34             ; the coarse register x 256
CH_LEVELS       equ     -32             ; the coarse half of each level, in the
                                        ; high byte of a word
PT_FAR          equ     96              ; a far move, in bytes of the table
PT_BUDGET       equ     3
PT_RUNS         equ     2               ; the most runs of rows with one level
                                        ; that get another coarse half in place

PR_SIZE         equ     64              ; a handler
PR_AIM          equ     18              ; the operand of its end
PR_LEVEL        equ     30
PR_AIM2         equ     42              ; that of its second end
PR_FINE         equ     54

; ---------------------------------------------------------------- a frame

; A start of effect \e: if its target is a pitch target, the chain of its
; source runs on that voice from now on.
                .macro  PSTART  e,ct,cs,cc
v\{cs}          equ     *
                move.b  $7FFF(a1),d1
                bpl.s   .next\~
                and.w   #$7F,d1
                beq.s   .next\~                 ; source 0 is a stop
                move.w  d1,d0
v\{ct}          equ     *
                move.b  $7FFF(a1),d1
                bmi.s   .set\~
                move.b  WS_FX+(\e*FX_SIZE)+FX_TARGET(a0),d1
.set\~:         and.w   #$7F,d1
                sub.w   #28,d1                  ; the voice
                bcs.s   .next\~
v\{cc}          equ     *
                move.b  $7FFF(a1),d2
                lea     WS_PITCH+PW_PX+(\e*PX_SIZE)(a0),a3
                bsr.w   ymxr_pstart
.next\~:
                .endm

; The tone columns and the depth of a voice, whose chain is at \runs. If bit 4
; of the coarse column is set, they are a position.
                .macro  PVOICE  fine,coarse,depth,runs
v\{coarse}      equ     *
                move.b  $7FFF(a1),d1
                btst    #4,d1
                beq.s   .no\~
                move.b  d1,-(sp)
                move.w  (sp)+,d0                ; the coarse column x 256
v\{fine}        equ     *
                move.b  $7FFF(a1),d1
                move.b  d1,d0
                moveq   #0,d1
v\{depth}       equ     *
                move.b  $7FFF(a1),d1
                movea.l \runs(a0),a3
                bsr.w   ymxr_pmove
.no\~:
                .endm

; The tone columns of one voice in such a row, unless they are a position.
                .macro  PTONE   fine,coarse,fsel,csel
w\{coarse}      equ     *
                move.b  $7FFF(a1),d2
                btst    #4,d2
                bne.s   .nc\~
w\{fine}        equ     *
                move.b  $7FFF(a1),d1
                bne.s   .go\~
                btst    #6,d2
                beq.s   .nf\~
.go\~:          move.w  #\fsel,d0
                move.b  d1,d0
                movep.w d0,0(a2)
.nf\~:          tst.b   d2
                bpl.s   .nc\~
                move.w  #\csel,d0
                move.b  d2,d0
                movep.w d0,0(a2)
.nc\~:
                .endm
ymxr_ptones:    PTONE   _0,_1,$0000,$0100
                PTONE   _2,_3,$0200,$0300
                PTONE   _4,_5,$0400,$0500
                bra.w   ymxr_noise

; A row with a position for one or more voices, before the effects. a0 is the
; workspace, a1 the row, and a2 the chip.
ymxr_pitch:
c2_15           equ     *
                move.b  $7FFF(a1),d1
c2_19           equ     *
                or.b    $7FFF(a1),d1
c2_23           equ     *
                or.b    $7FFF(a1),d1
c2_27           equ     *
                or.b    $7FFF(a1),d1
                bpl.w   ymxr_pmoves
                PSTART  0,_14,_15,_16
                PSTART  1,_18,_19,_20
                PSTART  2,_22,_23,_24
                PSTART  3,_26,_27,_28
ymxr_pmoves:    move.w  #$00FF,d5
                move.w  sr,d3
                PVOICE  _0,_1,_30,WS_PITCH+PW_RUNS
                PVOICE  _2,_3,_31,WS_PITCH+PW_RUNS+4
                PVOICE  _4,_5,_32,WS_PITCH+PW_RUNS+8
                movea.w #1,a6                   ; for the tone columns
                bra.w   ymxr_pitched

; The start of source d0 on voice d1. a3 is the record of the effect, and d2
; its control column. If the row does not reset the place, the source begins
; at the place in the cycle that the one before it has reached (PX_FROM), and
; the same source goes on.
ymxr_pstart:    lsl.w   #4,d0
                add.w   PX_EFFECT(a3),d0
                movea.l WS_PITCH+PW_INDEX(a0),a5
                movea.l -16(a5,d0.w),a5         ; the chain
                clr.l   PX_FROM(a3)
                tst.b   d2
                bpl.s   .place
                btst    #5,d2
                bne.s   .start
.place:         move.b  #1,PX_NEW(a3)
                movea.l PX_CHAIN(a3),a4
                cmpa.l  a4,a5
                beq.s   .goes
                move.l  a4,PX_FROM(a3)
.start:         move.l  a5,PX_CHAIN(a3)
                st      PX_NEW(a3)
                clr.w   CH_BUDGET(a5)
                add.w   d1,d1
                add.w   d1,d1
                lea     WS_PITCH+PW_RUNS(a0),a4
                move.l  a5,0(a4,d1.w)
.goes:          rts

; Moves the chain at a3 to the position d0 and the depth d1. d5 is 255 and d3
; the status register. In the position, bits 15 to 12 are those of the coarse
; column, 1001. PW_TABLE leaves room for them.
;
; While the first routine runs, a tick can play a level that has moved after
; one that has not. The order of its two halves follows from the levels, so
; in place every level moves less than the distance of two levels. With
; another depth, level 0 moves the furthest.
ymxr_pmove:     add.w   d0,d0
                add.w   d0,d0
                add.w   d1,d1
                movea.l WS_PITCH+PW_DEPTHS(a0),a6
                adda.w  0(a6,d1.w),a6           ; the distances of the levels
                move.w  d0,d2
                sub.w   CH_POS(a3),d2
                bpl.s   .moved
                neg.w   d2
.moved:         move.w  d0,CH_POS(a3)
                cmp.w   CH_DEPTH(a3),d1
                beq.s   .depth
                movea.l WS_PITCH+PW_DEPTHS(a0),a4
                movea.l a4,a5
                adda.w  CH_DEPTH(a3),a5
                adda.w  (a5),a4                 ; those of the last depth
                move.w  d1,CH_DEPTH(a3)
                move.w  (a6),d4
                sub.w   (a4),d4
                bpl.s   .wider
                neg.w   d4
.wider:         add.w   d4,d2
.depth:         cmp.w   2(a6),d2
                bcc.s   ymxr_pwhole
                cmp.w   #PT_FAR,d2
                bhi.s   ymxr_pwhole
                move.w  CH_BUDGET(a3),d4
                jmp     (a3)                    ; the first routine

; Fills the other copy of the chain at a3 for CH_POS and CH_DEPTH. The first
; routine continues here too, if too many levels have another coarse half.
ymxr_pwhole:    move.w  CH_POS(a3),d0
                move.w  CH_DEPTH(a3),d1
                movea.l WS_PITCH+PW_DEPTHS(a0),a6
                adda.w  0(a6,d1.w),a6
                movea.l CH_ROWS(a3),a5
                move.w  a5,d4
                move.w  CH_COPY(a3),d1
                add.w   d1,d4                   ; where the ticks run now
                move.w  CH_SECOND(a3),d2
                eor.w   d2,d1
                move.w  d1,CH_COPY(a3)
                adda.w  d1,a5
                movea.l CH_OPERAND(a3),a4
                move.l  a5,(a4)
                lea     CH_LEVELS(a3),a4
                movea.l CH_ALL(a3),a2
                move.l  a3,-(sp)
                movea.l WS_PITCH+PW_TABLE(a0),a3
                adda.w  d0,a3                   ; the entry of the position
                jsr     (a2)
                movea.l (sp)+,a3
                lea     YM_SELECT.w,a2
                tst.w   CH_BUDGET(a3)
                beq.s   .start                  ; ymxr_pbegin sets the vector
; The row that the next tick plays is the one of its vector. The period of
; the row before it goes to the chip, and its aim to the vector.
                movea.w CH_VECTOR(a3),a6
                move.w  #$2700,sr
                move.w  2(a6),d0
                sub.w   d4,d0
                and.w   #-PR_SIZE,d0
                bne.s   .row
                move.w  CH_BYTES(a3),d0
.row:           lea     -PR_SIZE(a5,d0.w),a5
                bsr.s   ymxr_pchip
                move.w  d3,sr
.start:         rts

; Writes the period of the handler at a5 to the chip, and its aim to the
; vector at a6. a3 is the chain. The coarse register gets 15 first, so that
; the voice does not have a period below both.
ymxr_pchip:     move.w  CH_SELECT(a3),d2        ; the coarse register
                move.b  #15,d2
                move.w  PR_LEVEL(a5),d1
                move.b  CH_LEVELS(a3,d1.w),d0
                move.w  PR_FINE(a5),d1
                move.b  0(a5,d1.w),d1
                movep.w d2,0(a2)
                sub.w   #$0100,d2
                move.b  d1,d2
                movep.w d2,0(a2)
                add.w   #$0100,d2
                move.b  d0,d2
                movep.w d2,0(a2)
                move.w  PR_AIM(a5),2(a6)
                rts

; The start of an effect with a pitch target, after its timer is stopped if
; the row resets it. a3 is the record. The vector goes to the first row, or to
; the row at the place of the source before, and the chip gets the period of
; the row before that one. A source that goes on keeps its vector. d2 is kept.
ymxr_pbegin:    tst.b   PX_NEW(a3)
                sf      PX_NEW(a3)
                bpl.s   .on
                move.w  d2,-(sp)
                move.l  PX_FROM(a3),d1
                movea.l PX_CHAIN(a3),a3
                move.w  #PT_BUDGET,CH_BUDGET(a3)
                movea.w CH_VECTOR(a3),a6
                movea.l CH_ROWS(a3),a5
                move.l  a5,d4
                swap    d4
                adda.w  CH_COPY(a3),a5
                moveq   #0,d0                   ; the first row
                move.w  sr,d3
                tst.l   d1
                bne.s   .place
                move.w  #$2700,sr
.row:           tst.w   d0
                bne.s   .inside
                move.w  CH_BYTES(a3),d0
.inside:        lea     -PR_SIZE(a5,d0.w),a5    ; the row before
                move.w  d4,(a6)
                bsr.s   ymxr_pchip
                move.w  d3,sr
                move.w  (sp)+,d2
.on:            rts
; The place in the other source: the same row if both have the same number of
; rows, and else the same part of the cycle, rounded down. d2 is the whole part
; of L2 / L1, and d1 the rest as a part of 65,536, rounded up. That is exact
; for up to 256 rows. divu is too long for a time with the interrupts off.
.place:         movea.l d1,a4
                moveq   #1,d2
                moveq   #0,d1
                move.w  CH_BYTES(a3),d0
                cmp.w   CH_BYTES(a4),d0
                beq.s   .ratio                  ; as many rows
                moveq   #0,d2
                move.w  d0,d2
                divu    CH_BYTES(a4),d2
                move.l  d2,d1
                move.w  CH_BYTES(a4),d1
                subq.w  #1,d1
                divu    CH_BYTES(a4),d1
.ratio:         move.w  #$2700,sr
                move.w  2(a6),d0
                sub.w   CH_COPY(a4),d0
                sub.w   CH_ROWS+2(a4),d0
                cmp.w   CH_BYTES(a4),d0
                bcs.s   .running
                moveq   #0,d0                   ; it does not run
.running:       and.w   #-PR_SIZE,d0
                mulu    d0,d1
                mulu    d0,d2
                swap    d1
                move.w  d2,d0
                add.w   d1,d0
                and.w   #-PR_SIZE,d0
                bra.s   .row

; ---------------------------------------------------------------- init

; For each effect the vector, and the end of a handler: the low word of the
; vector, and the value and the address of the end of interrupt.
ymxr_pends:     dc.w    $0134,$0136,$00DF,$FA0F
                dc.w    $0110,$0112,$00EF,$FA11
                dc.w    $0120,$0122,$00FE,$FA0F
                dc.w    $0114,$0116,$00DF,$FA11

; Makes the table of periods, the distances for each depth, and the chains in
; the pitch area. a6 is the workspace. Every register is kept.
ymxr_pinit:     movem.l d0-d7/a0-a6,-(sp)
                lea     WS_PITCH(a6),a5
                moveq   #PITCH_SIZE/4-1,d0
.clear:         clr.l   (a5)+
                dbra    d0,.clear
                movea.l WS_TUNE(a6),a1
                adda.l  TF_PITCH(a1),a1         ; the pitch block
                lea     WS_STATE(a6),a5
                adda.l  PB_AREA(a1),a5
                lea     WS_PITCH+PW_PX(a6),a2
                moveq   #0,d1
                moveq   #3,d0
.record:        move.w  d1,PX_EFFECT(a2)
                addq.w  #4,d1
                lea     PX_SIZE(a2),a2
                dbra    d0,.record

; The table. The octave comes first, after its end: 1,024 words, where entry
; i is 32,768 x 2^(-i / 1,024). 45,411 is 2^26 x (1 - 2^(-1 / 1,024)). mulu
; leaves out the low word of the last value, and each step subtracts 16 for
; that. With this start, every entry of the table is the nearest whole number.
                move.w  PB_FIRST(a1),d6
                ext.l   d6
                move.l  d6,d0
                add.l   d0,d0
                movea.l a5,a2
                suba.l  d0,a2
                suba.w  #$4000,a2               ; bit 4 of the coarse column
                move.l  a2,WS_PITCH+PW_TABLE(a6)
                moveq   #0,d7
                move.w  PB_ENTRIES(a1),d7
                movea.l a5,a3
                adda.l  d7,a5
                adda.l  d7,a5
                movea.l a5,a2
                move.l  #$80000190,d0
                move.w  #45411,d3
                move.w  #PT_OCTAVE-1,d2
.octave:        move.l  d0,d1
                swap    d1
                move.w  d1,(a2)+
                mulu    d3,d1
                lsr.l   #8,d1
                lsr.l   #2,d1
                sub.l   d1,d0
                subq.l  #8,d0
                subq.l  #8,d0
                dbra    d2,.octave
; An entry is 4,096 x 2^(-i / 1,024), rounded, and at most 4,095.
                move.w  #4095,d2
                moveq   #0,d5
.part:          tst.l   d6
                bmi.s   .long
                move.w  d6,d0
                and.w   #PT_OCTAVE-1,d0
                move.w  #PT_OCTAVE,d1
                sub.w   d0,d1                   ; to the end of the octave
                cmp.w   d7,d1
                bls.s   .count
                move.w  d7,d1
.count:         sub.w   d1,d7
                move.w  d6,d4
                lsr.w   #8,d4
                lsr.w   #2,d4
                addq.w  #3,d4
                add.w   d1,d6
                add.w   d0,d0
                lea     0(a5,d0.w),a2
                subq.w  #1,d1
.shift:         move.w  (a2)+,d0
                lsr.w   d4,d0
                addx.w  d5,d0
                cmp.w   d2,d0
                bls.s   .put
                move.w  d2,d0
.put:           move.w  d0,(a3)+
                dbra    d1,.shift
                bra.s   .more
.long:          move.w  d2,(a3)+
                addq.l  #1,d6
                subq.w  #1,d7
.more:          tst.w   d7
                bne.s   .part

; The distances of the levels, for each depth of the tune: 16 words, of which
; the first is from the position to level 0, and each other one from the level
; before. A level is D / 672 of an octave, or D x 3.047619 bytes of the
; table: 3 in the high word and 3,121 / 65,536 in the low word. The sum
; begins with half an entry, to round. An index has the offset for each
; depth.
                move.l  a5,WS_PITCH+PW_DEPTHS(a6)
                movea.l a5,a4
                lea     512(a5),a5
                move.w  #512,(a4)               ; CH_DEPTH is 0 at first
                move.w  PB_CHAINS(a1),d0
                add.w   d0,d0
                add.w   d0,d0
                lea     PB_LIST(a1,d0.w),a2
                move.w  PB_DEPTHS(a1),d7
                bra.s   .depths
.depth:         moveq   #0,d0
                move.b  (a2)+,d0
                move.w  d0,d3
                add.w   d3,d3
                move.l  a5,d1
                sub.l   a4,d1
                move.w  d1,0(a4,d3.w)
                add.w   d0,d3
                swap    d3
                clr.w   d3
                mulu    #3121,d0
                add.l   d0,d3                   ; the distance of two levels
                move.l  d3,d2
                lsl.l   #3,d2
                neg.l   d2
                add.l   #$10000,d2
                moveq   #0,d4
                moveq   #15,d6
.distance:      move.l  d2,d0
                swap    d0
                and.w   #-2,d0
                move.w  d0,d1
                sub.w   d4,d0
                move.w  d0,(a5)+
                move.w  d1,d4
                add.l   d3,d2
                dbra    d6,.distance
.depths:        dbra    d7,.depth

; The index of the chains: a long for each effect, for each source.
                move.l  a5,WS_PITCH+PW_INDEX(a6)
                movea.l WS_TUNE(a6),a2
                moveq   #0,d0
                move.b  TF_SOURCES(a2),d0
                lsl.w   #2,d0
                bra.s   .index
.none:          clr.l   (a5)+
.index:         dbra    d0,.none
                move.w  PB_CHAINS(a1),d0
                lea     PB_LIST(a1),a1
                bra.s   .chain
.make:          movem.l d0/a1/a6,-(sp)
                bsr.s   ymxr_pchain
                movem.l (sp)+,d0/a1/a6
                addq.l  #4,a1
.chain:         dbra    d0,.make
                movem.l (sp)+,d0-d7/a0-a6
                rts

; Makes the chain of one entry of the list at a1: the source, the effect and
; the voice. a5 is where it begins, and then its end. a6 is the workspace.
; Every other register is clobbered.
ymxr_pchain:    moveq   #0,d0
                move.b  (a1),d0
                lsl.w   #2,d0
; The table comes from the index of the tune. WS_SOURCES has the two values
; instead of the address for a source of two rows (SQ_ROWS).
                movea.l WS_TUNE(a6),a0
                move.l  TF_INDEX-4(a0,d0.w),d1
                add.l   d1,d1                   ; without bit 31
                asr.l   #1,d1
                lea     DT_PAYLOAD(a0,d1.l),a0  ; the levels
                add.w   d0,d0
                add.w   d0,d0
                moveq   #0,d1
                move.b  1(a1),d1
                add.w   d1,d1
                add.w   d1,d1
                add.w   d1,d0
                lea     CH_HEAD(a5),a2          ; the chain
                movea.l WS_PITCH+PW_INDEX(a6),a5
                move.l  a2,-16(a5,d0.w)
                moveq   #0,d5
                move.b  2(a1),d5
                add.w   d5,d5
                ror.l   #8,d5                   ; the fine register, bits 31-24
                add.w   d1,d1
                lea     ymxr_pends(pc),a1
                adda.w  d1,a1
                move.w  (a1)+,CH_VECTOR(a2)
                move.l  d5,d0
                swap    d0
                add.w   #$0100,d0
                move.w  d0,CH_SELECT(a2)
                clr.w   CH_POS(a2)
                clr.w   CH_DEPTH(a2)
                clr.w   CH_COPY(a2)
                move.w  #PT_BUDGET,CH_BUDGET(a2)
                move.l  DT_ROWS-DT_PAYLOAD(a0),d7
; If all rows have one level, bit 31 of d7 is set, and row 0 is as a row with
; another level than the row before.
                moveq   #0,d1
                bsr     .next
                move.w  d7,d1
.level_of:      subq.w  #1,d1
                bmi.s   .flat
                move.b  0(a0,d1.w),d6
                eor.b   d0,d6
                and.b   #15,d6
                beq.s   .level_of
                bra.s   .varied
.flat:          bset    #31,d7
.varied:        move.w  d7,d6
                lsl.w   #6,d6
                move.w  d6,CH_BYTES(a2)
                add.w   #255,d6
                clr.b   d6
                move.w  d6,CH_SECOND(a2)
                lea     CH_LEVELS(a2),a4
                moveq   #15,d0
.unknown:       move.w  #$8000,(a4)+            ; no period has this half
                dbra    d0,.unknown

; The first routine. When it runs, d0 is the position, a6 the distances of the
; levels, d5 is 255, d4 the budget and d3 the status register.
                movea.l a2,a5
                move.w  #$267C,(a5)+            ; movea.l #table,a3
                move.l  WS_PITCH+PW_TABLE(a6),(a5)+
                move.l  #$D6C0287C,(a5)+        ; adda.w d0,a3
                lea     CH_LEVELS(a2),a4        ; movea.l #levels,a4
                move.l  a4,(a5)+
                move.w  #$2A7C,(a5)+            ; movea.l #copy,a5
                move.l  a5,CH_OPERAND(a2)
                clr.l   (a5)+
                lea     -128(sp),sp             ; for each level where it has
                movea.l sp,a4                   ; its branch, and where that
                moveq   #0,d2                   ; returns
.level:         move.w  #$D6DE,(a5)+            ; adda.w (a6)+,a3
                bsr     .uses
                bne.s   .used
                move.w  #$548C,(a5)+            ; addq.l #2,a4
                clr.l   (a4)+
                bra.s   .step
.used:          move.l  #$3013905C,(a5)+        ; move.w (a3),d0
                move.l  #$B0456200,(a5)+        ; sub.w (a4)+,d0; cmp.w d5,d0
                move.l  a5,(a4)+                ; bhi.w
                clr.w   (a5)+
                bsr     .fines
.step:          move.l  a5,(a4)+
                addq.w  #1,d2
                cmp.w   #16,d2
                bne.s   .level
                move.w  #$4E75,(a5)+

; After a level with another coarse half, with the interrupts off: the vector
; gets the aim of the row that played last. If that row has this level (d2 is
; 2 x the level), the chip gets the new period: d0, with its coarse half in d1.
                movea.l a5,a3
                move.w  #$3A38,(a5)+            ; move.w (vector+2).w,d5
                move.w  (a1),(a5)+
                move.l  #$9A4DCA7C,(a5)+        ; sub.w a5,d5; and.w #-64,d5
                move.l  #$FFC06604,(a5)+        ; bne.s 4
                move.w  #$3A3C,(a5)+            ; move.w #size,d5
                move.w  CH_BYTES(a2),(a5)+
                move.l  #$31F55000+((PR_AIM-PR_SIZE)&$FF),(a5)+
                move.w  (a1),(a5)+              ; move.w -46(a5,d5.w),(vector+2)
                move.l  #$B4355000+((PR_LEVEL+1-PR_SIZE)&$FF),(a5)+
                move.l  #$67063A3C,(a5)+        ; cmp.b -33(a5,d5.w),d2
                move.l  #$00FF4E75,(a5)+        ; beq.s 6; move.w #255,d5; rts
                move.w  CH_SELECT(a2),d0
                move.b  #15,d0
                bsr     .select
                sub.w   #$010F,d0
                bsr     .choose
                move.w  #$1A00,(a5)+            ; move.b d0,d5
                bsr     .period
                add.w   #$0100,d0
                bsr     .choose
                move.w  #$1A01,(a5)+            ; move.b d1,d5
                bsr     .period
                move.l  #$3A3C00FF,(a5)+        ; move.w #255,d5
                move.w  #$4E75,(a5)+

; Too many levels with another coarse half: the other copy.
                movea.l a5,a6
                move.w  #$267C,(a5)+            ; movea.l #chain,a3
                move.l  a2,(a5)+
                move.w  #$4EF9,(a5)+            ; jmp ymxr_pwhole
                lea     ymxr_pwhole(pc),a4
                move.l  a4,(a5)+

; Each level with another coarse half: d0 is its period less the old half.
                movea.l sp,a4
                moveq   #0,d2
.other:         move.l  (a4)+,d0                ; its branch
                move.l  (a4)+,d6                ; where that returns
                tst.l   d0
                beq     .most
                move.l  a4,-(sp)
                movea.l d0,a4
; The interrupts are off for all runs of the level, so a level with many runs
; goes to the other copy.
                moveq   #0,d4
                moveq   #0,d1
.runs:          bsr     .next
                cmp.b   d2,d0
                bne.s   .not_a_run
                bsr     .before
                cmp.b   d3,d0
                beq.s   .not_a_run
                addq.w  #1,d4
.not_a_run:     addq.w  #1,d1
                cmp.w   d7,d1
                bne.s   .runs
                move.l  a6,d1
                cmp.w   #PT_RUNS,d4
                bhi.s   .many
                move.l  a5,d1
.many:          sub.l   a4,d1
                move.w  d1,(a4)
                cmp.w   #PT_RUNS,d4
                bhi     .done
                move.l  #$53446B00,(a5)+        ; subq.w #1,d4; bmi.w
                move.l  a6,d0
                sub.l   a5,d0
                move.w  d0,(a5)+
                move.l  #$D06CFFFE,(a5)+        ; add.w -2(a4),d0
                move.l  #$32004201,(a5)+        ; move.w d0,d1; clr.b d1
                move.l  #$3941FFFE,(a5)+        ; move.w d1,-2(a4)
                move.l  #$122CFFFE,(a5)+        ; move.b -2(a4),d1
                move.l  #$46FC2700,(a5)+        ; move.w #$2700,sr
                bsr     .fines
                moveq   #0,d1
.run:           bsr     .next                   ; each run of rows with it
                cmp.b   d2,d0
                bne.s   .ran
                bsr     .before
                cmp.b   d3,d0
                beq.s   .ran
                shi     d4
                and.w   #8,d4                   ; second if the level rises
                addq.w  #4,d4
                move.w  d1,d0
                lsl.w   #6,d0
                add.w   d0,d4
                move.w  #$1B41,(a5)+            ; move.b d1,d16(a5)
                move.w  d4,(a5)+
                move.w  d3,d4                   ; the level before
                bsr     .aims
                move.w  d1,-(sp)
.end_of_run:    addq.w  #1,d1
                cmp.w   d7,d1
                bne.s   .in_run
                moveq   #0,d1
                tst.l   d7
                bmi.s   .alone                  ; the run has every row
.in_run:        bsr     .next
                cmp.b   d2,d0
                beq.s   .end_of_run
; The row after this run gets its coarse half too: the second routine leaves
; it out where the aim is at the fine half alone.
                move.w  #$1B6C,(a5)+            ; move.b d16(a4),d16(a5)
                move.w  d0,d4                   ; the level after
                sub.w   d2,d4
                add.w   d4,d4
                subq.w  #2,d4
                move.w  d4,(a5)+
                cmp.b   d2,d0
                shi     d4
                and.w   #8,d4
                addq.w  #4,d4
                move.w  d1,d3
                lsl.w   #6,d3
                add.w   d3,d4
                move.w  d4,(a5)+
                move.w  d0,d4
                bsr     .aims
.alone:         move.w  (sp)+,d1
.ran:           addq.w  #1,d1
                cmp.w   d7,d1
                bne.s   .run
                move.w  d2,d0
                add.w   d0,d0
                add.w   #$7400,d0               ; moveq #2 x the level,d2
                move.w  d0,(a5)+
                move.w  #$6100,(a5)+            ; bsr.w
                move.l  a3,d0
                sub.l   a5,d0
                move.w  d0,(a5)+
                move.l  #$46C36000,(a5)+        ; move.w d3,sr; bra.w
                move.l  d6,d0
                sub.l   a5,d0
                move.w  d0,(a5)+
.done:          movea.l (sp)+,a4
.most:          addq.w  #1,d2
                cmp.w   #16,d2
                bne     .other
                lea     128(sp),sp

; The second routine. When it runs, a3 is the entry of the position, a4 the
; coarse halves, a5 the copy and a6 the distances. First the levels: the fine
; halves, and the coarse half for the rows.
                move.l  a5,CH_ALL(a2)
                moveq   #0,d2
.whole:         move.w  #$D6DE,(a5)+            ; adda.w (a6)+,a3
                bsr     .uses
                bne.s   .has
                move.w  #$548C,(a5)+            ; addq.l #2,a4
                bra.s   .then
.has:           move.w  #$3013,(a5)+            ; move.w (a3),d0
                bsr     .fines
                move.l  #$420038C0,(a5)+        ; clr.b d0; move.w d0,(a4)+
.then:          addq.w  #1,d2
                cmp.w   #16,d2
                bne.s   .whole
; Then each row whose level is another one than before. Its coarse half is in
; d0 and that of the row before in d2, and then the other way round. If they
; are the same, the row before aims at the fine half alone.
                moveq   #0,d1
                bsr     .before
                move.w  #$142C,(a5)+            ; move.b d16(a4),d2
                bsr     .half
                bsr     .before
                moveq   #0,d6                   ; 0: the half goes to d0
.aim:           bsr     .next
                cmp.b   d3,d0
                beq     .aimed
                move.w  d3,-(sp)
                move.w  #$102C,d2               ; move.b d16(a4),d0
                tst.w   d6
                beq.s   .even
                move.w  #$142C,d2
.even:          move.w  d2,(a5)+
                move.w  d3,d4
                move.w  d0,d3
                bsr     .half
                cmp.b   d4,d0
                shi     d2                      ; $FF if the level rises
                moveq   #24,d4
                and.b   d2,d4
                addq.b  #8,d4                   ; the fine half alone: 8 or 32
                move.w  d1,d3
                lsl.w   #6,d3
                add.b   d3,d4
                add.w   #$7200,d4
                move.w  d4,(a5)+                ; moveq #n,d1
                move.w  #$B002,d4               ; cmp.b d2,d0
                tst.w   d6
                beq.s   .same
                move.w  #$B400,d4               ; cmp.b d0,d2
.same:          move.w  d4,(a5)+
                move.w  #$6706,(a5)+            ; beq.s 6
                move.w  #$1B40,d4               ; move.b d0,d16(a5)
                or.w    d6,d4
                move.w  d4,(a5)+
                and.w   #8,d2                   ; second if the level rises
                addq.w  #4,d2
                add.w   d3,d2
                move.w  d2,(a5)+
                move.w  #$7200,d4
                move.b  d3,d4
                move.w  d4,(a5)+                ; moveq #n,d1
                move.w  (sp)+,d3
                move.w  d1,-(sp)
                move.w  d0,-(sp)
                tst.w   d1
                bne.s   .previous
                move.w  d7,d1
.previous:      subq.w  #1,d1                   ; the row before
                move.w  d1,d2
                lsl.w   #6,d2
                add.w   #PR_AIM+1,d2
                move.w  #$1B41,(a5)+            ; move.b d1,d16(a5)
                move.w  d2,(a5)+
                bsr     .next
                bsr     .before
                cmp.b   d3,d0
                bls.s   .single
                add.w   #PR_AIM2-PR_AIM,d2
                move.w  #$1B41,(a5)+            ; it has two ends
                move.w  d2,(a5)+
.single:        move.w  (sp)+,d0
                move.w  (sp)+,d1
                eor.w   #2,d6                   ; the other register
.aimed:         move.w  d0,d3
                addq.w  #1,d1
                cmp.w   d7,d1
                bne     .aim
                move.w  #$4E75,(a5)+

; The two copies. Each begins at a multiple of 256, so that the low byte of an
; aim is the same in both. They are in one block of 65,536 bytes, because an
; aim is a word.
                move.w  CH_SECOND(a2),d6
                move.l  a5,d0
                add.l   #255,d0
                clr.b   d0
                moveq   #0,d1
                move.w  d6,d1
                add.l   d1,d1
                subq.l  #1,d1
                add.l   d0,d1
                eor.l   d0,d1
                swap    d1
                tst.w   d1
                beq.s   .near
                or.l    #$FFFF,d0
                addq.l  #1,d0
.near:          move.l  d0,CH_ROWS(a2)
                movea.l CH_OPERAND(a2),a4
                move.l  d0,(a4)
                movea.l d0,a5
                bsr     .copy
                adda.w  d6,a5
                bsr     .copy
                adda.w  d6,a5                   ; after both copies
                rts

; The aim at row d1, the first of a run: at its fine half alone if the coarse
; half of level d4 is the one in d1. a4 is after the level d2 in the array.
.aims:          movem.w d1-d2,-(sp)
                bsr     .next
                bsr     .before
                add.w   d4,d4
                sub.w   d2,d4
                sub.w   d2,d4
                subq.w  #2,d4
                cmp.b   d3,d0
                shi     d3
                and.w   #24,d3
                addq.w  #8,d3                   ; the fine half: 8 or 32
                move.w  d1,d0
                lsl.w   #6,d0
                add.b   d0,d3
                add.w   #$7400,d3
                move.w  d3,(a5)+                ; moveq #n,d2
                move.w  #$B22C,(a5)+            ; cmp.b d16(a4),d1
                move.w  d4,(a5)+
                move.w  #$6702,(a5)+            ; beq.s 2
                move.w  #$7400,d3
                move.b  d0,d3
                move.w  d3,(a5)+                ; moveq #n,d2
                tst.w   d1
                bne.s   .aiming
                move.w  d7,d1
.aiming:        subq.w  #1,d1                   ; the row before
                move.w  d1,d2
                lsl.w   #6,d2
                add.w   #PR_AIM+1,d2
                move.w  #$1B42,(a5)+            ; move.b d2,d16(a5)
                move.w  d2,(a5)+
                bsr     .next
                bsr     .before
                cmp.b   d3,d0
                bls.s   .one_end
                add.w   #PR_AIM2-PR_AIM,d2
                move.w  #$1B42,(a5)+
                move.w  d2,(a5)+
.one_end:       movem.w (sp)+,d1-d2
                rts
; A register of the chip and its value.
.select:        bsr.s   .choose
.period:        move.l  #$0B8A0000,(a5)+        ; movep.w d5,0(a2)
                rts
.choose:        move.w  #$3A3C,(a5)+            ; move.w #n,d5
                move.w  d0,(a5)+
                rts

; .next: d0 is the level of row d1. .before: d3 is the level of the row before
; row d1. d7 is the number of rows.
.next:          moveq   #15,d0
                and.b   0(a0,d1.w),d0
                rts
.before:        moveq   #15,d3
                tst.w   d1
                beq.s   .last
                and.b   -1(a0,d1.w),d3
                rts
.last:          tst.l   d7
                bmi.s   .any
                and.b   -1(a0,d7.w),d3
                rts
.any:           moveq   #16,d3                  ; not a level
                rts
; Z is clear if a row has level d2.
.uses:          move.w  d7,d1
.search:        subq.w  #1,d1
                bmi.s   .absent
                bsr.s   .next
                cmp.b   d2,d0
                bne.s   .search
                moveq   #1,d0
                rts
.absent:        moveq   #0,d0
                rts
; The displacement of the coarse half of level d3, from the end of the array.
.half:          add.w   d3,d3
                sub.w   #32,d3
                move.w  d3,(a5)+
                rts
; The writes of the fine half to the handlers of level d2.
.fines:         moveq   #0,d1
.fine:          bsr.s   .next
                cmp.b   d2,d0
                bne.s   .unlike
                bsr.s   .before
                cmp.b   d3,d0
                beq.s   .unlike
                bcs.s   .lower
                moveq   #4,d3
                bsr.s   .to
                moveq   #36,d3
                bra.s   .rises
.lower:         moveq   #12,d3
.rises:         bsr.s   .to
.unlike:        addq.w  #1,d1
                cmp.w   d7,d1
                bne.s   .fine
                rts
.to:            move.w  #$1B40,(a5)+            ; move.b d0,d16(a5)
                move.w  d1,d4
                lsl.w   #6,d4
                add.w   d3,d4
                move.w  d4,(a5)+
                rts

; The handlers of the copy at a5.
.copy:          movea.l a5,a4
                moveq   #0,d1
                bsr.s   .before
.handler:       bsr     .next
                move.w  d0,d4
                add.w   d4,d4
                move.w  d4,PR_LEVEL(a4)
                move.w  d1,d4                   ; the aim: the next row, or
                addq.w  #1,d4                   ; its end if it has the same
                cmp.w   d7,d4                   ; level
                bne.s   .later
                moveq   #0,d4
.later:         moveq   #15,d2
                and.b   0(a0,d4.w),d2
                lsl.w   #6,d4
                bne.s   .inner
                tst.l   d7
                bmi.s   .writes                 ; row 0, and all have one level
.inner:         cmp.b   d0,d2
                bne.s   .writes
                add.w   #16,d4
.writes:        add.w   a5,d4
                movea.l a4,a6
                move.l  d5,d2
                cmp.b   d3,d0
                beq.s   .ends
                bcs.s   .below
                bsr.s   .write                  ; fine
                add.l   #$01000000,d2
                bsr.s   .write                  ; coarse
                lea     32(a4),a6
                move.l  d5,d2
                bsr.s   .write                  ; fine
                bsr.s   .end
                move.w  #4,PR_FINE(a4)
                bra.s   .ends
.below:         add.l   #$01000000,d2
                bsr.s   .write                  ; coarse
                move.l  d5,d2
                bsr.s   .write                  ; fine
                move.w  #12,PR_FINE(a4)
.ends:          lea     16(a4),a6
                bsr.s   .end
                move.w  d0,d3
                lea     PR_SIZE(a4),a4
                addq.w  #1,d1
                cmp.w   d7,d1
                bne.s   .handler
; A row with the level of the row before has the fine half of that one. The
; second pass is for such rows at the start of the source.
                moveq   #1,d2
.pass:          moveq   #0,d1
                movea.l a5,a4
.repeats:       bsr     .next
                bsr     .before
                cmp.b   d3,d0
                bne.s   .writer
                move.w  #-PR_SIZE,d4
                tst.w   d1
                bne.s   .above
                move.w  d7,d4
                subq.w  #1,d4
                lsl.w   #6,d4
.above:         move.w  PR_FINE(a4,d4.w),d3
                add.w   d4,d3
                move.w  d3,PR_FINE(a4)
.writer:        lea     PR_SIZE(a4),a4
                addq.w  #1,d1
                cmp.w   d7,d1
                bne.s   .repeats
                dbra    d2,.pass
                rts
.write:         move.w  #$21FC,(a6)+            ; move.l #n,YM_SELECT.w
                move.l  d2,(a6)+
                move.w  #YM_SELECT&$FFFF,(a6)+
                rts
.end:           move.w  #$31FC,(a6)+            ; move.w #aim,(vector+2).w
                move.w  d4,(a6)+
                move.w  (a1),(a6)+
                .if     YMXR_AEOI=0
                move.w  #$11FC,(a6)+            ; move.b #n,(end of interrupt).w
                move.l  2(a1),(a6)+
                .endif
                move.w  #$4E73,(a6)+            ; rte
                rts
