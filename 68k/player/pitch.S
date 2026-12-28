; pitch.S - the pitch table (SPEC.md 9): targets 28 to 30, whose sources
; have levels instead of register values. Only a core with YMXR_PITCH=1 has
; this file.
;
; Level v of a source moves the tone period of a voice by (v - 8) equal
; steps in pitch around the position of the note. The rows of the tune set
; that position and the depth, from which the size of a step follows. One
; table, which init makes, has the period of each position.
;
; A tick does not calculate. Init makes a chain for each pair of a source and
; an effect: a handler for each row of the source, whose operands are the
; values for the chip. When the position or the depth changes, the play call
; adds the step once for each level, reads the 16 periods from the table, and
; writes them into the handlers of that level.
;
; A chain has two copies of its handlers. The ticks run in one copy while
; the play call fills the other. The play call then moves the vector of the
; timer to the same row of the filled copy.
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
;
; The end aims the vector at the next row, ends the interrupt, and returns. A
; higher level is a shorter period, so the order of the two halves follows
; from the levels: the coarse half is first if the period becomes longer, and
; the fine half if it becomes shorter. The voice then never has a period
; below both.
;
; Most steps change only the fine half. The handler before such a row aims at
; its fine half alone, at 8 or at 32. The play call writes these aims again
; if the coarse half of a level changes.

; The pitch block of the bound tune, at TF_PITCH.
PB_CHAINS       equ     0               ; the number of chains
PB_FIRST        equ     2               ; the first index of the table
PB_ENTRIES      equ     4               ; its number of entries
PB_AREA         equ     8               ; a long: the area, from WS_STATE
PB_LIST         equ     12              ; a source, an effect, a voice and 0

; The steps of the table: 1,024 in an octave. A position is in steps of 512,
; and the sum of a level is a long, whose high word is the offset in the
; table.
PT_OCTAVE       equ     1024

; A chain: this header, the two copies, and the two routines that fill one.
CH_ROWS         equ     0               ; the first copy
CH_FILL         equ     4               ; the routine for the periods
CH_COARSE       equ     8               ; the one for a new coarse half
CH_BYTES        equ     12              ; the size of a copy
CH_COPY         equ     14              ; the copy in use: 0 or CH_BYTES
CH_LEVELS       equ     16              ; the periods of the levels, 32 bytes
                                        ; for each copy
CH_HEAD         equ     CH_LEVELS+64

PR_SIZE         equ     64              ; a handler
PR_AIM          equ     18              ; the operand of its end
PR_LEVEL        equ     30
PR_AIM2         equ     42              ; that of its second end

; ---------------------------------------------------------------- a frame

; Reads the tone columns of voice \k. If bit 4 of the coarse column is set,
; they are a position.
                .macro  PVOICE  k,fine,coarse
v\{coarse}      equ     *
                move.b  $7FFF(a1),d1
                btst    #4,d1
                beq.s   .no\~
                and.w   #$000F,d1
                lsl.w   #8,d1
v\{fine}        equ     *
                move.b  $7FFF(a1),d1
                add.w   d1,d1
                add.w   d1,d1
                move.w  d1,WS_PITCH+PW_POS+(2*\k)(a0)
                bset    #\k,d5
.no\~:
                .endm

; The pitch columns of effect \e: its target, source and control, and the
; depth. d5 has a bit for each voice with a new position.
                .macro  PEFFECT e,ct,cs,cc,cd
v\{ct}          equ     *
                move.b  $7FFF(a1),d1
                bpl.s   .same\~
                sub.b   #$80+28,d1              ; the voice
                cmp.b   #3,d1
                bcs.s   .voice\~
                moveq   #-1,d1                  ; another target
.voice\~:       lea     WS_PITCH+PW_PX+(\e*PX_SIZE)(a0),a3
                move.b  d1,PX_VOICE(a3)
                bmi.s   .next\~
                addq.b  #1,d1
                add.b   d1,d1
                subq.b  #1,d1                   ; its coarse register
                move.b  d1,PX_SELECT(a3)
.same\~:        lea     WS_PITCH+PW_PX+(\e*PX_SIZE)(a0),a3
                move.b  PX_VOICE(a3),d0
                bmi.s   .next\~
v\{cd}          equ     *
                move.b  $7FFF(a1),d1
                move.b  d1,d3
v\{cc}          equ     *
                move.b  $7FFF(a1),d2
v\{cs}          equ     *
                move.b  $7FFF(a1),d1
                bsr.w   ymxr_peffect
.next\~:
                .endm

; The first step of a frame, before the effects. a0 is the workspace, a1 the
; row, and a2 the chip.
ymxr_pitch:     moveq   #0,d5
                PVOICE  0,_0,_1
                PVOICE  1,_2,_3
                PVOICE  2,_4,_5
                move.b  d5,WS_PITCH+PW_NEW(a0)
                PEFFECT 0,_14,_15,_16,_30
                PEFFECT 1,_18,_19,_20,_31
                PEFFECT 2,_22,_23,_24,_32
                PEFFECT 3,_26,_27,_28,_33
                rts

; One effect with a pitch target. a3 is its record, d0 its voice, d1 the
; source column, d2 the control column, and d3 the depth.
ymxr_peffect:   moveq   #0,d4                   ; 1 if a value is new
                btst    d0,d5
                beq.s   .depth
                ext.w   d0
                add.w   d0,d0
                lea     WS_PITCH+PW_POS(a0),a4
                move.w  0(a4,d0.w),PX_POS(a3)
                moveq   #1,d4
.depth:         cmp.b   PX_DEPTH(a3),d3
                beq.s   .source
                move.b  d3,PX_DEPTH(a3)
; A step is D / 672 of an octave, which is D x 3.047619 bytes of the table:
; 3 in the high word and 3,121 / 65,536 in the low word.
                moveq   #0,d0
                move.b  d3,d0
                move.w  d0,d3
                add.w   d0,d3
                add.w   d0,d3
                swap    d3
                clr.w   d3
                mulu    #3121,d0
                add.l   d0,d3
                move.l  d3,PX_STEP(a3)
                lsl.l   #3,d3
                move.l  d3,PX_LOW(a3)
                moveq   #1,d4
.source:        tst.b   d1
                bpl.s   .changed
                and.w   #$7F,d1
                beq.s   .changed                ; source 0 is a stop
                lsl.w   #4,d1
                add.w   PX_EFFECT(a3),d1
                movea.l WS_PITCH+PW_INDEX(a0),a4
                movea.l -16(a4,d1.w),a4         ; the chain
                move.b  #1,PX_NEW(a3)
                cmpa.l  PX_CHAIN(a3),a4
                bne.s   .start
                tst.b   d2
                bpl.s   .changed                ; the same source goes on
                btst    #5,d2
                beq.s   .changed
.start:         move.l  a4,PX_CHAIN(a3)
                st      PX_NEW(a3)
                moveq   #1,d4
.changed:       tst.b   d4
                beq.s   .kept
                tst.l   PX_CHAIN(a3)
                bne.s   ymxr_pfill
.kept:          rts

; Fills the copy that the ticks do not use. If the source runs, its vector
; then moves to that copy. A start leaves the vector to the effect
; (ymxr_pbegin).
ymxr_pfill:     move.w  d5,-(sp)
                move.l  a3,-(sp)
                movea.l PX_CHAIN(a3),a4
                move.l  PX_POS(a3),d2
                sub.l   PX_LOW(a3),d2           ; the sum of level 0
                move.l  PX_STEP(a3),d3
                movea.l WS_PITCH+PW_TABLE(a0),a3
                movea.l CH_ROWS(a4),a5
                move.l  CH_COARSE(a4),-(sp)
                movea.l CH_FILL(a4),a6
                move.w  CH_BYTES(a4),d0
                move.w  CH_COPY(a4),d1
                eor.w   d1,d0
                move.w  d0,CH_COPY(a4)
                adda.w  d0,a5
                lea     CH_LEVELS(a4),a4
                tst.w   d0
                beq.s   .first
                lea     32(a4),a4
.first:         move.l  a4,-(sp)
                moveq   #0,d4
                moveq   #-2,d5
                jsr     (a6)
                movea.l (sp)+,a4
                movea.l (sp)+,a6
                and.w   #$FF00,d4
                beq.s   .aimed
                move.w  a5,d5
                jsr     (a6)
.aimed:         movea.l (sp)+,a3
                tst.b   PX_NEW(a3)
                bmi.s   .done
; The row that the next tick plays is the one of its vector. The period of
; the row before it goes to the chip, and its aim to the vector.
                movea.l PX_CHAIN(a3),a6
                move.w  CH_BYTES(a6),d1
                move.w  a5,d3
                add.w   d1,d3                   ; the other copy is after this
                tst.w   CH_COPY(a6)
                beq.s   .other
                sub.w   d1,d3                   ; or before it
                sub.w   d1,d3
.other:         movea.w PX_VECTOR(a3),a6
                move.w  sr,d5
                move.w  #$2700,sr
                move.w  2(a6),d0
                sub.w   d3,d0
                and.w   #-PR_SIZE,d0
                bne.s   .row
                move.w  d1,d0
.row:           lea     -PR_SIZE(a5,d0.w),a5
                bsr.s   ymxr_pchip
                move.w  d5,sr
.done:          move.w  (sp)+,d5
                rts

; Writes the period of the handler at a5 to the chip, and its aim to the
; vector at a6. a4 has the periods of the levels. The coarse register gets 15
; first, so that the voice does not have a period below both.
ymxr_pchip:     move.w  PR_LEVEL(a5),d1
                move.w  0(a4,d1.w),d1
                move.w  PX_SELECT(a3),d3        ; the coarse register
                move.w  d1,d4
                move.b  #15,d3
                movep.w d3,0(a2)
                sub.w   #$0100,d3
                move.b  d1,d3
                movep.w d3,0(a2)
                add.w   #$0100,d3
                lsr.w   #8,d4
                move.b  d4,d3
                movep.w d3,0(a2)
                move.w  PR_AIM(a5),2(a6)
                rts

; The start of an effect with a pitch target, after its timer is stopped if
; the row resets it. a3 is the record. The chip gets the period of the last
; row, and the vector goes to the first. A source that goes on keeps its
; vector.
ymxr_pbegin:    tst.b   PX_NEW(a3)
                sf      PX_NEW(a3)
                bpl.s   .on
                movea.l PX_CHAIN(a3),a6
                movea.l CH_ROWS(a6),a5
                move.l  a5,d0
                swap    d0
                adda.w  CH_BYTES(a6),a5
                lea     CH_LEVELS(a6),a4
                move.w  CH_COPY(a6),d1
                beq.s   .first
                adda.w  d1,a5
                lea     32(a4),a4
.first:         lea     -PR_SIZE(a5),a5         ; the last row
                movea.w PX_VECTOR(a3),a6
                move.w  sr,d5
                move.w  #$2700,sr
                move.w  d0,(a6)
                bsr.s   ymxr_pchip
                move.w  d5,sr
.on:            rts

; ---------------------------------------------------------------- init

; For each effect the vector, and the end of a handler: the low word of the
; vector, and the value and the address of the end of interrupt.
ymxr_pends:     dc.w    $0134,$0136,$00DF,$FA0F
                dc.w    $0110,$0112,$00EF,$FA11
                dc.w    $0120,$0122,$00FE,$FA0F
                dc.w    $0114,$0116,$00DF,$FA11

; Makes the table of periods and the chains in the pitch area. a6 is the
; workspace. Every register is kept.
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
                lea     ymxr_pends(pc),a3
                moveq   #0,d1
                moveq   #3,d0
.record:        st      PX_VOICE(a2)
                move.l  #-$10000,PX_LOW(a2)     ; half an entry, to round
                move.w  (a3),PX_VECTOR(a2)
                addq.l  #8,a3
                move.w  d1,PX_EFFECT(a2)
                addq.w  #4,d1
                lea     PX_SIZE(a2),a2
                dbra    d0,.record

; The table. The octave comes first, after its end: 1,024 words, where entry
; i is 32,768 x 2^(-i / 1,024). 45,411 is 2^26 x (1 - 2^(-1 / 1,024)).
                move.w  PB_FIRST(a1),d6
                ext.l   d6
                move.l  d6,d0
                add.l   d0,d0
                movea.l a5,a2
                suba.l  d0,a2
                move.l  a2,WS_PITCH+PW_TABLE(a6)
                moveq   #0,d7
                move.w  PB_ENTRIES(a1),d7
                movea.l a5,a3
                adda.l  d7,a5
                adda.l  d7,a5
                movea.l a5,a2
                move.l  #$80000000,d0
                move.w  #45411,d3
                move.w  #PT_OCTAVE-1,d2
.octave:        move.l  d0,d1
                swap    d1
                move.w  d1,(a2)+
                mulu    d3,d1
                lsr.l   #8,d1
                lsr.l   #2,d1
                sub.l   d1,d0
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
                lsl.w   #3,d0
                movea.l WS_SOURCES-8(a6,d0.w),a0 ; the levels
                add.w   d0,d0
                moveq   #0,d1
                move.b  1(a1),d1
                add.w   d1,d1
                add.w   d1,d1
                add.w   d1,d0
                movea.l WS_PITCH+PW_INDEX(a6),a2
                move.l  a5,-16(a2,d0.w)
                movea.l a5,a2                   ; the header
                moveq   #0,d5
                move.b  2(a1),d5
                add.w   d5,d5
                ror.l   #8,d5                   ; the fine register, bits 31-24
                add.w   d1,d1
                lea     ymxr_pends+2(pc),a1
                adda.w  d1,a1

; The two copies are in one block of 65,536 bytes, because an aim is a word.
                move.l  a2,d0
                add.l   #CH_HEAD+PR_SIZE-1,d0
                and.w   #-PR_SIZE,d0
                move.l  DT_ROWS-DT_PAYLOAD(a0),d7
                move.w  d7,d6
                lsl.w   #6,d6
                move.w  d6,CH_BYTES(a2)
                clr.w   CH_COPY(a2)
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
.near:          movea.l d0,a3
                move.l  a3,CH_ROWS(a2)
                lea     CH_LEVELS(a2),a4
                moveq   #-1,d1
                moveq   #15,d0
.unknown:       move.l  d1,(a4)+
                dbra    d0,.unknown

                movea.l a3,a5
                bsr     .copy
                movea.l a3,a5
                adda.w  d6,a5
                bsr     .copy
                adda.w  d6,a5                   ; after both copies

; The routine that fills a copy with the periods of the levels. When it runs,
; a3 is the table, a4 the periods of this copy, a5 the copy, d2 the sum of
; level 0, d3 the step, and d5 -2. It sets a bit in the high byte of d4.w if
; a coarse half is another one than before.
                move.l  a5,CH_FILL(a2)
                moveq   #0,d2                   ; the level
.level:         moveq   #0,d4                   ; 1 if a row has it
                moveq   #0,d1
                bsr     .before
.used:          bsr     .next
                cmp.b   d2,d0
                bne.s   .unlike
                tst.w   d4
                bne.s   .head
                moveq   #1,d4
                move.l  #$20024840,(a5)+        ; move.l d2,d0; swap d0
                move.l  #$C0453033,(a5)+        ; and.w d5,d0; move.w
                clr.w   (a5)+                   ; 0(a3,d0.w),d0
.head:          cmp.b   d3,d0
                beq.s   .unlike
                bcs.s   .fine
                move.w  d1,d3
                lsl.w   #6,d3
                addq.w  #4,d3
                move.w  #$1B40,(a5)+            ; move.b d0,d16(a5)
                move.w  d3,(a5)+
                add.w   #32,d3
                bra.s   .put
.fine:          move.w  d1,d3
                lsl.w   #6,d3
                add.w   #12,d3
.put:           move.w  #$1B40,(a5)+            ; move.b d0,d16(a5)
                move.w  d3,(a5)+
.unlike:        move.w  d0,d3
                addq.w  #1,d1
                cmp.w   d7,d1
                bne.s   .used
                tst.w   d4
                beq.s   .unused
                move.l  #$3214B141,(a5)+        ; move.w (a4),d1; eor.w d0,d1
                move.l  #$884138C0,(a5)+        ; or.w d1,d4; move.w d0,(a4)+
                bra.s   .step
.unused:        move.w  #$548C,(a5)+            ; addq.l #2,a4
.step:          move.w  #$D483,(a5)+            ; add.l d3,d2
                addq.w  #1,d2
                cmp.w   #16,d2
                bne.s   .level
                move.w  #$4E75,(a5)+

; The routine for a new coarse half: the coarse halves, and then the aims. d5
; is the low word of the copy when it runs. The coarse half of the row before
; is in d0 and that of the row in d2, and then the other way round.
                move.l  a5,CH_COARSE(a2)
                moveq   #0,d1
                bsr     .before
.half:          bsr     .next
                cmp.b   d3,d0
                beq.s   .halved
                shi     d4
                and.w   #8,d4                   ; second if the level rises
                move.w  d1,d2
                lsl.w   #6,d2
                add.w   d2,d4
                addq.w  #4,d4
                move.w  #$1B6C,(a5)+            ; move.b d16(a4),d16(a5)
                move.w  d0,d2
                add.w   d2,d2
                move.w  d2,(a5)+
                move.w  d4,(a5)+
.halved:        move.w  d0,d3
                addq.w  #1,d1
                cmp.w   d7,d1
                bne.s   .half
                moveq   #0,d1
                bsr     .before
                move.w  #$102C,(a5)+            ; move.b d16(a4),d0
                move.w  d3,d2
                add.w   d2,d2
                move.w  d2,(a5)+
                move.l  #$142CB002,d6           ; move.b d16(a4),d2; cmp.b d2,d0
.aim:           bsr     .next
                cmp.b   d3,d0
                beq.s   .aimed
                shi     d4
                and.w   #24,d4
                addq.w  #8,d4                   ; the fine half alone: 8 or 32
                move.w  d1,d2
                lsl.w   #6,d2
                add.w   d2,d4
                move.w  #$323C,(a5)+            ; move.w #n,d1
                move.w  d4,(a5)+
                swap    d6
                move.w  d6,(a5)+
                swap    d6
                move.w  d0,d4
                add.w   d4,d4
                move.w  d4,(a5)+
                move.w  d6,(a5)+
                eor.l   #$04000402,d6           ; and the other two registers
                move.l  #$6704323C,(a5)+        ; beq.s 4; move.w #n,d1
                move.w  d2,(a5)+
                move.l  #$D2453B41,(a5)+        ; add.w d5,d1; move.w d1,d16(a5)
                move.w  d1,-(sp)
                tst.w   d1
                bne.s   .previous
                move.w  d7,d1
.previous:      subq.w  #1,d1                   ; the row before
                move.w  d1,d2
                lsl.w   #6,d2
                add.w   #PR_AIM,d2
                move.w  d2,(a5)+
                move.w  d0,-(sp)
                move.w  d3,-(sp)
                bsr.s   .next
                bsr.s   .before
                cmp.b   d3,d0
                bls.s   .single
                add.w   #PR_AIM2-PR_AIM,d2
                move.w  #$3B41,(a5)+            ; it has two ends
                move.w  d2,(a5)+
.single:        move.w  (sp)+,d3
                move.w  (sp)+,d0
                move.w  (sp)+,d1
.aimed:         move.w  d0,d3
                addq.w  #1,d1
                cmp.w   d7,d1
                bne.s   .aim
                move.w  #$4E75,(a5)+
                move.l  a5,d0
                addq.l  #3,d0
                and.w   #-4,d0
                movea.l d0,a5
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
.last:          and.b   -1(a0,d7.w),d3
                rts

; The handlers of the copy at a5.
.copy:          movea.l a5,a4
                moveq   #0,d1
                bsr.s   .before
.handler:       bsr.s   .next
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
                cmp.b   d0,d2
                bne.s   .writes
                add.w   #16,d4
.writes:        add.w   a5,d4
                movea.l a4,a6
                move.l  d5,d2
                cmp.b   d3,d0
                beq.s   .ends
                bcs.s   .lower
                bsr.s   .write                  ; fine
                add.l   #$01000000,d2
                bsr.s   .write                  ; coarse
                lea     32(a4),a6
                move.l  d5,d2
                bsr.s   .write                  ; fine
                bsr.s   .end
                bra.s   .ends
.lower:         add.l   #$01000000,d2
                bsr.s   .write                  ; coarse
                move.l  d5,d2
                bsr.s   .write                  ; fine
.ends:          lea     16(a4),a6
                bsr.s   .end
                move.w  d0,d3
                lea     PR_SIZE(a4),a4
                addq.w  #1,d1
                cmp.w   d7,d1
                bne.s   .handler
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
