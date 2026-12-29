; pitch.S - the pitch targets (SPEC.md 1.14, 3.7): a source of levels, whose
; tick writes the tone period of a voice, or for the buzzer the period and the
; shape of the envelope.
;
; The rows of the tune set a note, which is an entry of a scale, and a detune,
; which has the distance of each level from the note, in entries. The period of
; a level is that of the entry at the sum of the two. A scale is a table of
; periods in equal steps of pitch, which init calculates (ymxr_pscale).
;
; A source has a handler for each of its rows, a chain, in the workspace. A
; handler writes the period of its level, which is an immediate, aims the
; vector at the handler of the next row and ends the interrupt. So a tick reads
; no place, no marker and no level. A handler for a tone is 32 bytes, in one of
; three forms:
;
; - The level is lower than in the row before: the coarse half, the fine half,
;   the aim. If the coarse half stays, the row before aims past its write.
; - The level is higher: the aim, the fine half, the coarse half. If the coarse
;   half stays, the first word of its write is an rte.
; - The level is the same: the aim alone.
;
; With this order the period between the two writes is not below both the old
; and the new one. A handler for the buzzer is 64 bytes: R12, R11, R13 and the
; aim. The row before aims past the writes that stay the same.
;
; In a core with callbacks or with the raster monitor (PITCH_ENDS), a handler
; ends in a jump to the end of the general handler of its effect. The aim then
; comes after the two halves in every form. If the coarse half of a higher
; level stays, the first word of its write is a branch to the aim. With the
; monitor the vector has the head of the effect, ymxr_p0_head to 3, which marks
; the background and jumps to the handler of the row. The aim changes that
; jump.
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
; In the buffered player the advance fills the chain, and the code of the frame
; calls the routine that writes the period and moves the vector (ymxr_pswap).
; The short fill writes into the chain that runs, so that code calls it too.
; Until the code of a frame has moved the vector of an effect, the advance does
; not fill another chain for this effect. It returns 0 for a row that needs
; one, as with a full ring (ymxr_pfree).
;
; The constants are in equates.S. This code is in the block pitch, and for an
; effect in pitch0 to pitch3 (doc/LINKER.md). Init aims the branches of the
; frame code at it for a tune with a pitch source (ymxr_pitchaim).

; PLACE: reads the address of the long that has the running handler, from the
; pair at \pair into \at. That is the vector of the timer, or with the monitor
; the operand of the jump in the head of the effect.
                .macro  PLACE   pair,at
                .if     YMXR_PERF
                movea.l PR_PLACE(\pair),\at
                .else
                movea.w PR_PLACE+2(\pair),\at
                .endif
                .endm

; PFILL: fills the chain that does not run, and makes it the one that runs. d2
; is twice the note column, whose coarse bit is 1, d1 the number of the detune,
; and a6 the pair. Leaves this chain in a5, the address of the running handler
; in a3 (PLACE), YM_SELECT in a2 and the list of the rows in a4. The low words
; of d0 to d5 are clobbered.
                .macro  PFILL
                add.w   d1,d1
                movem.l (a6),d3/a2-a5           ; PR_NOW to PR_OTHER
                move.l  a5,(a6)
                move.l  d3,PR_OTHER(a6)
                adda.w  d2,a4                   ; the entry of the note
                adda.w  (a3,d1.w),a3            ; the detune
                jsr     (a2)
                lea     YM_SELECT.w,a2
                PLACE   a6,a3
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

; PWRITE: writes that period and aims the timer at the row, at level 7. The
; fine half is 255 while the coarse half changes, so the period is not below
; both the old and the new one. With the monitor a4 and a5 are clobbered.
                .macro  PWRITE
                move.l  a6,(a2)
                move.l  d4,(a2)
                move.l  d5,(a2)
                move.l  d3,(a3)
                .if     YMXR_PERF
                movea.w PHEAD_VECTOR(a3),a4
                lea     -PHEAD_ROW(a3),a5
                move.l  a5,(a4)
                .endif
                .endm

; PITCHFX: the start of a source on effect \i, whose frame code has the labels
; \tick (effect.S). Init aims the branch for a start here, and the branch below
; at the place where it went before. d1 is the number of the source, and d2 the
; control column.
;
; The mapping and the cut of the row are stored for the later starts of the
; effect, because a pitch source uses neither.
                .macro  PITCHFX at,block,i,tick,vector,colour
                PIECE   \{block}_1
\{at}_now:  move.w  d1,d3
                lsl.w   #3,d3                   ; 8 bytes a source
                cmpi.l  #TAG_PITCH,WS_SOURCES-4(a0,d3.w)
\{at}_other: bne.w  \{tick}_start
                lea     \i*FX_SIZE+WS_FX(a0),a3
                movea.l WS_SOURCES-8(a0,d3.w),a4
                movea.l \i*4(a4),a4             ; the pair
\{at}_nm:   move.b  $7FFF(a1),d1            ; the mapping
                bpl.s   \{at}_nx
                and.b   #$7F,d1
                move.b  d1,FX_MAP(a3)
\{at}_nx:   move.b  $7FFF(a1),d1            ; the cut
                bpl.s   \{at}_ns
                and.b   #$7F,d1
                move.b  d1,FX_CUT(a3)
\{at}_ns:   swap    d2
\{at}_nh:   move.b  $7FFF(a1),d2            ; the note
                lsl.w   #8,d2
\{at}_nl:   move.b  $7FFF(a1),d2
                add.w   d2,d2                   ; in bytes, the coarse bit in
                moveq   #0,d1                   ; the sign
\{at}_nd:   move.b  $7FFF(a1),d1            ; the detune
\{at}_go:   bsr.w   ymxr_pbegin
                swap    d2
                bclr    #5,d2                   ; the place is reset
                bra.w   \{tick}_rated
                .if     YMXR_PERF
; The head of the effect for the monitor, after the address of the vector.
                dc.w    \vector
\{at}_head:
                MARK    \colour
                jmp     ($12345678).l
                .endif
                ENDPIECE \{block}_1
                .endm

; PITCHROW: the change of the note or the detune in a row that leaves the
; source of effect \i as it is. A start reads the two itself. If the timer is
; stopped, a coarse half that changes would write the period of a source that
; does not run, so this is tested. The select of the timer is in the control
; register \ctrl, and its mask in ymxr_timers, which is 0 for a timer of the
; host. The buffered player reads the select in the record.
                .macro  PITCHROW at,block,i,ctrl
                PIECE   \{block}_2
\{at}_ch:   move.b  $7FFF(a1),d2            ; the set bit of the note
                bpl.s   \{at}_cx
\{at}_cs:   move.b  $7FFF(a1),d1            ; and that of the source
                bmi.s   \{at}_cx
                lsl.w   #8,d2
\{at}_cl:   move.b  $7FFF(a1),d2
                moveq   #0,d1
\{at}_cd:   move.b  $7FFF(a1),d1            ; the detune
                add.w   d2,d2
                bpl.s   \{at}_cf
                .if     YMXR_BUFFERED
\{at}_ct:   tst.b   \i*FX_SIZE+WS_FX+FX_SELECT(a0)
                .else
                move.b  \i*8+ymxr_timers+6(pc),d0
                and.b   \ctrl.w,d0
                .endif
                beq.s   \{at}_cx
\{at}_cf:   lea     \i*FX_SIZE+WS_FX(a0),a3
\{at}_cm:   bsr.w   ymxr_pmove
\{at}_cx:
                ENDPIECE \{block}_2
                .endm

; PITCHFREE: goes to the end of an advance with a full ring, if the row at a1
; needs another chain of effect \i and the code of a frame still has a move of
; its vector to come. For the buffered player.
                .macro  PITCHFREE at,block,i
                PIECE   \{block}_7
\{at}_cw:   move.b  $7FFF(a1),d1            ; the note: its set bit and
                cmp.b   #$C0,d1                 ; its coarse bit
                bcs.s   \{at}_cy
                move.b  ymxr_pbusy+\i(pc),d0
                bne.w   ymxr_bfull
\{at}_cy:
                ENDPIECE \{block}_7
                .endm

; PITCHVOICE: finds the register of the source of effect \i for the sync of a
; voice. In a tune with a pitch source on the effect, init writes a call of
; this into the test in sync.S (SBUSY), over the instruction that reads the
; vector. That test finds the register in the running handler. For a pitch
; source this returns past it, with the register in d0, which is 0 before the
; call. The buffered player has the register in the record instead.
                .macro  PITCHVOICE at,block,i,vector
                PIECE   \{block}_5
\{at}_voice: cmp.b #SHAPE_PITCH,\i*FX_SIZE+WS_FX+FX_SHAPE(a0)
                bne.s   \{at}_vo
                move.b  \i*FX_SIZE+WS_FX+FX_PITCHSEL(a0),d0
                addi.l  #ymxr_sbusyv_0-ymxr_sbusy_0-12,(sp)
                rts
\{at}_vo:   movea.l \vector.w,a5
                rts
                ENDPIECE \{block}_5
                .endm

                PITCHFX ymxr_p0,pitch0,0,ymxr_tick0,PITCH_TIMER0,PERF_FX0
                PITCHFX ymxr_p1,pitch1,1,ymxr_tick1,PITCH_TIMER1,PERF_FX1
                PITCHFX ymxr_p2,pitch2,2,ymxr_tick2,PITCH_TIMER2,PERF_FX2
                PITCHFX ymxr_p3,pitch3,3,ymxr_tick3,PITCH_TIMER3,PERF_FX3

                .if     YMXR_BUFFERED
; ymxr_pfree: the head of the advance for a tune with a pitch source, before
; the test of the ring. Init writes a branch to this into YMXR_advance. a3 is
; the slot. While the ring is empty, no move of a vector is to come, so an
; advance in the play call always goes on.
                PIECE   pitch_5
ymxr_pfree:     movea.l WS_STATE+IM_POINTER(a0),a1  ; the row
                ENDPIECE pitch_5
                PITCHFREE ymxr_p0,pitch0,0
                PITCHFREE ymxr_p1,pitch1,1
                PITCHFREE ymxr_p2,pitch2,2
                PITCHFREE ymxr_p3,pitch3,3
                PIECE   pitch_6
                move.w  BS_NEXT(a3),d0
                bra.w   ymxr_bri1
; A byte for each effect: a frame in the ring moves its vector to another
; chain.
ymxr_pbusy:     dc.b    0,0,0,0

; ymxr_pitches: the changes of the notes and the detunes of a row, before the
; rest of the frame. For a tune with a pitch source, init writes a branch to
; this into the advance.
ymxr_pitches:   movea.l WS_STATE+IM_POINTER(a0),a1  ; the row
                ENDPIECE pitch_6
                .else
                PITCHVOICE ymxr_p0,pitch0,0,PITCH_TIMER0
                PITCHVOICE ymxr_p1,pitch1,1,PITCH_TIMER1
                PITCHVOICE ymxr_p2,pitch2,2,PITCH_TIMER2
                PITCHVOICE ymxr_p3,pitch3,3,PITCH_TIMER3

; ymxr_pitches: the changes of the notes and the detunes of a row, before the
; rest of the frame. For a tune with a pitch source, init writes a branch to
; this into ymxr_row.
ymxr_pitches    equ     *
                .endif
                PITCHROW ymxr_p0,pitch0,0,$FFFFFA19
                PITCHROW ymxr_p1,pitch1,1,$FFFFFA1D
                PITCHROW ymxr_p2,pitch2,2,$FFFFFA1B
                PITCHROW ymxr_p3,pitch3,3,$FFFFFA1D

                PIECE   pitch_4
                .if     YMXR_BUFFERED=0
                lea     YM_SELECT.w,a2
                .endif
                bra.w   ymxr_frame

; ymxr_pbegin: starts a pitch source. a3 is the record of the effect, a4 the
; pair and a0 the workspace. d2 has twice the note column in its low word, and
; the control column in its high one, d1 is the number of the detune, and d3
; is 8 times the number of the source. The low words of d0 to d5 and a3 to a6
; are clobbered, and a2 is YM_SELECT. In the buffered player a2 is the slot and
; a6 the end of its code, and both keep that meaning.
ymxr_pbegin:    sf      FX_RUN(a3)              ; no mapping and no cut
                sf      FX_CRUN(a3)
                sf      FX_LOK(a3)
                moveq   #-31,d0
                add.b   FX_TARGET(a3),d0        ; the fine register of the
                add.b   d0,d0                   ; voice, and 6 for the buzzer:
                move.b  d0,FX_PITCHSEL(a3)      ; no voice has that either
                .if     YMXR_BUFFERED
; The model of the timer follows a pitch source as one of a single column that
; repeats (buffer.S, ymxr_mend).
                sf      FX_BLOOK(a3)
                sf      FX_BSAFE(a3)
                .if     YMXR_DEFER
                clr.w   FX_BBANK(a3)
                .endif
                lsr.w   #1,d3
                movea.l WS_TUNE(a0),a5
ymxr_pindex     equ     *                       ; its entry in the index, whose
                move.l  TF_PITCH(a5,d3.w),d0    ; place init writes (ymxr_qaim)
                add.l   d0,d0                   ; (ymxr_pitchinit)
                asr.l   #1,d0
                lea     DT_PAYLOAD(a5,d0.l),a5
                move.l  a5,FX_FIRST(a3)
                move.l  DT_ROWS-DT_PAYLOAD(a5),FX_ROWS(a3)
                .endif
                btst    #5+16,d2                ; the reset of the place
                beq.s   ymxr_pkeep
                .if     YMXR_BUFFERED
; The advance: the parts of the routines below that append to the code of the
; frame at a6. After a call there come the address of the running handler
; (PLACE), the list of the rows, the chain, and the words that the routine
; reads.
ymxr_pnew:      move.l  a4,FX_PAIR(a3)
                move.b  #SHAPE_PITCH,FX_SHAPE(a3)
                bsr.w   ymxr_pturn
                bsr.w   ymxr_patzero
                bra.s   ymxr_pmoves
; A start without a reset of the place.
ymxr_pkeep:     cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bne.s   ymxr_pnew
                movea.l FX_PAIR(a3),a5
                cmpa.l  a4,a5
                beq.s   ymxr_pwhole
                move.l  a4,FX_PAIR(a3)
                move.w  PR_NOW+2(a5),-(sp)      ; the chain that runs
                move.l  PR_CYCLE(a5),-(sp)      ; its size, and PR_SHIFT
                bsr.s   ymxr_pturn
                move.l  (sp)+,d3
                move.w  (sp)+,d2
                cmp.l   d0,d3
                beq.s   ymxr_palike             ; as many rows of the same size
                ECALL   ymxr_pmodulo
                bsr.s   ymxr_pvalues
                move.w  d2,(a6)+
                sub.w   d0,d3
                addq.w  #3,d3
                clr.w   d0
                swap    d0
                lsr.w   #3,d0
                move.w  d0,(a6)+
                move.w  d3,(a6)+
                bra.s   ymxr_pmoves
; Another note or detune for the pitch source that runs.
ymxr_pmove:     cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bne.s   ymxr_pnone
                movea.l FX_PAIR(a3),a4
                tst.w   d2
                bmi.s   ymxr_pwhole             ; a coarse half changes
                movem.l PR_DETUNES(a4),a3/a5    ; and PR_NOTES
                add.w   d1,d1
                adda.w  (a3,d1.w),a3
                adda.w  d2,a5
                ECALL   ymxr_pfine
                move.l  PR_SHORT(a4),(a6)+
                move.l  a3,(a6)+
                move.l  a5,(a6)+
                move.l  (a4),(a6)+              ; PR_NOW
ymxr_pnone:     rts
ymxr_pwhole:    bsr.s   ymxr_pturn
ymxr_palike:    ECALL   ymxr_pswap
                bsr.s   ymxr_pvalues
                move.w  d2,(a6)+
; The end of a call that moves the vector to another chain: clr.b d16(a4), the
; byte of the effect in ymxr_pbusy.
ymxr_pmoves:    move.w  #$422C,d4
                swap    d4
                move.l  d4,(a6)+
                rts
; The call for a start at row 0.
ymxr_patzero:   ECALL   ymxr_pstart0
ymxr_pvalues:   move.l  a3,(a6)+
                move.l  a4,(a6)+
                move.l  a5,(a6)+
                rts
; ymxr_pturn: fills the chain of the pair a4 that does not run, and makes it
; the one that runs after this frame. d1 and d2 are as for PFILL. Returns the
; values for the call in a3 to a5, the low word of the chain that ran before in
; d2, and PR_CYCLE and PR_SHIFT in d0. It sets the byte of the effect in
; ymxr_pbusy, whose distance from ymxr_bbase is in the high word of d4.
ymxr_pturn:     moveq   #0,d4
                move.b  FX_BFX(a3),d4           ; the effect
                lea     ymxr_pbusy(pc),a5
                st      (a5,d4.w)
                add.w   #(ymxr_pbusy-ymxr_bbase)&$FFFF,d4
                swap    d4                      ; a fill keeps this half
                movem.l a2/a6,-(sp)
                movea.l a4,a6
                PFILL
                move.w  PR_OTHER+2(a6),d2
                move.l  PR_CYCLE(a6),d0
                movem.l (sp)+,a2/a6
                rts

; The play call: the routines that the code of a frame calls. Each reads the
; values after the call, and returns to the code after them (buffer.S).
;
; ymxr_pfine: the short fill, with the detune, the entry of the note and the
; chain that runs.
ymxr_pfine:     movea.l (sp)+,a1
                movem.l a3-a5,-(sp)
                movem.l (a1)+,a2-a5
                jsr     (a2)
                movem.l (sp)+,a3-a5
                jmp     (a1)
; PVALUES: the values that each of the other three calls has.
                .macro  PVALUES
                movea.l (sp)+,a1
                movem.l a3-a6,-(sp)
                lea     YM_SELECT.w,a2
                movem.l (a1)+,a3-a5
                .endm
; ymxr_pstart0: row 0. ymxr_pswap: the same row of another chain (ymxr_psame).
; ymxr_pmodulo: that of a chain with another number of rows (ymxr_pmasked).
ymxr_pstart0:   PVALUES
                bsr.s   ymxr_pzero
                bra.s   ymxr_pplayed
ymxr_pmodulo:   PVALUES
                move.w  (a1)+,d2
                move.w  (a1)+,d0
                move.w  (a1)+,d3
                bsr.w   ymxr_pmasked
                bra.s   ymxr_pplayed
ymxr_pswap:     PVALUES
                move.w  (a1)+,d2
                bsr.s   ymxr_psame
ymxr_pplayed:   movem.l (sp)+,a3-a6
                jmp     (a1)

; Row 0 of the chain at a5.
ymxr_pzero:     moveq   #0,d1
; Here d1 is four times the number of the row that comes next (PBEFORE).
ymxr_pafter     equ     *
                PBEFORE
                move.w  sr,d1
                move.w  #$2700,sr
                PWRITE
                move.w  d1,sr
                rts
                .else
ymxr_pnew:      move.l  a4,FX_PAIR(a3)
                move.b  #SHAPE_PITCH,FX_SHAPE(a3)
                movea.l a4,a6
                PFILL
ymxr_pzero:     moveq   #0,d1
; Here d1 is four times the number of the row that comes next (PBEFORE).
ymxr_pafter     equ     *
                PBEFORE
                move.w  sr,d1
                move.w  #$2700,sr
                PWRITE
                move.w  d1,sr
ymxr_pnone:     rts

; A start without a reset of the place. If the source runs already, only the
; note and the detune are other ones. For another pitch source, a tick plays
; next the row with the number of the row where the running one is, modulo the
; rows of the new source (SPEC.md 1.8.4). If a pitch source is the first source
; of the effect, it starts at row 0.
ymxr_pkeep:     cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bne.s   ymxr_pnew
                movea.l FX_PAIR(a3),a5
                movea.l a4,a6
                cmpa.l  a4,a5
                beq.s   ymxr_pwhole
                move.l  a4,FX_PAIR(a3)
                move.w  PR_NOW+2(a5),-(sp)      ; the chain that runs
                move.l  PR_CYCLE(a5),-(sp)      ; its size, and PR_SHIFT
                PFILL
                move.l  (sp)+,d3
                move.w  (sp)+,d2
                move.l  PR_CYCLE(a6),d0
                cmp.l   d0,d3
                beq.s   ymxr_psame              ; as many rows of the same size
                sub.w   d0,d3
                addq.w  #3,d3
                clr.w   d0
                swap    d0
                lsr.w   #3,d0
                bra.w   ymxr_pmasked

; ymxr_pmove: another note or detune for the pitch source that runs. d2 is
; twice the note column, d1 the number of the detune and a3 the record of the
; effect. The registers are used as in ymxr_pbegin.
ymxr_pmove:     cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bne.s   ymxr_pnone
                movea.l FX_PAIR(a3),a6
                tst.w   d2
                bmi.s   ymxr_pwhole             ; a coarse half changes
                add.w   d1,d1
                movea.l (a6),a5
                movem.l PR_DETUNES(a6),a3/a4/a6 ; to PR_SHORT
                adda.w  d2,a4
                adda.w  (a3,d1.w),a3
                jmp     (a6)

ymxr_pwhole:    PFILL
                move.w  PR_OTHER+2(a6),d2       ; the chain that runs
                .endif
; ymxr_psame: the timer goes to the same row of the chain at a5. a3 is PLACE,
; and a4 the list of the rows. d2 is the low word of the chain that runs, which
; has as many rows. If a tick comes before the level is 7, the running handler
; is another one. The row is then read again with the timer masked, because at
; a high rate each of these calculations can meet a tick.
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
                moveq   #3,d3
; ymxr_pmasked: the timer of the effect is masked from the read of the row to
; the write of the handler, and the ticks of the other timers go on. The place
; of the running handler in its chain, whose low word is in d2, is shifted
; right by d3. That is the index of the row in the list of the new chain,
; modulo d0, or as it is if d0 is 0.
ymxr_pmasked:
                .if     YMXR_PERF
                movea.w PHEAD_VECTOR(a3),a6
                MASKOF  a6,d5,a2
                .else
                MASKOF  a3,d5,a2
                .endif
                MASK    d5,(a2),d4
                move.w  d5,-(sp)
                move.w  a2,-(sp)
                lea     YM_SELECT.w,a2
                moveq   #0,d1
                move.w  2(a3),d1
                sub.w   d2,d1
                lsr.w   d3,d1
                and.w   #$FFFC,d1
                tst.w   d0
                beq.s   .row
                divu    d0,d1
                swap    d1
.row:           PBEFORE
                move.w  sr,d1
                move.w  #$2700,sr
                PWRITE
                move.w  d1,sr
                UNMASKP d1,a3
                rts

; ymxr_preset: a row that resets the place and leaves the source as it is
; (pitch_row.S). A pitch source writes the period of the row before row 0,
; unless its timer is stopped. a3 is the record of the effect, and d3 the
; number of the effect.
                .if     YMXR_BUFFERED
ymxr_preset:    tst.b   FX_SELECT(a3)
                beq     ymxr_pnone
                movea.l FX_PAIR(a3),a5
                PLACE   a5,a3
                movea.l PR_ROWS(a5),a4
                movea.l (a5),a5
ymxr_prow0:     bra.w   ymxr_patzero
                .else
ymxr_preset:    lea     ymxr_timers(pc),a5
                lsl.w   #3,d3
                movea.w 2(a5,d3.w),a4           ; the control register
                move.b  6(a5,d3.w),d4           ; and the mask of its select
                and.b   (a4),d4
                beq     ymxr_pnone
                movea.l FX_PAIR(a3),a6
                movea.l (a6),a5
                movea.l PR_ROWS(a6),a4
                PLACE   a6,a3
ymxr_prow0:     bra.w   ymxr_pzero
                .endif

                .if     YMXR_BUFFERED
; The bit of each timer in its mask register, and that register, for MASKOF
; (tables.S).
ymxr_masks:     dc.w    $10,$FA15,$20,$FA15     ; $110 and $114, Timers D and C
                dc.w    0,0,0,0
                dc.w    $01,$FA13               ; $120, Timer B
                dc.w    0,0,0,0,0,0,0,0
                dc.w    $20,$FA13               ; $134, Timer A
                .endif

                .if     YMXR_PERF
; The head of each effect for the monitor.
ymxr_at_phead:  dc.w    ymxr_p0_head-ymxr_at_phead,ymxr_p1_head-ymxr_at_phead
                dc.w    ymxr_p2_head-ymxr_at_phead,ymxr_p3_head-ymxr_at_phead
                .endif
                ENDPIECE pitch_4
                .if     YMXR_BUFFERED
; The longest code of a row for an effect with a pitch source: a stop, a move
; to another chain, the reset of the place, a count and a select. A start is
; shorter than the second and the third of these. The least room for an effect
; in a slot has it (buffer.S, ymxr_sbe).
                .if     (12+22+16+6+6)>(12+FX_REMAP+6+6)
                .error  "the code of a row with a pitch source is longer than a slot has room for"
                .endif
                .endif
