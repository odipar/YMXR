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
; The constants are in equates.S. This code is in the block pitch, and for an
; effect in pitch0 to pitch3 (doc/LINKER.md). Init aims the branches of the
; frame code at it for a tune with a pitch source (ymxr_paim).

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
                lsl.w   #3,d3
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
                bsr.w   ymxr_pbegin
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
; does not run, so this is tested. The select of the timer is \mask of the
; control register \ctrl.
                .macro  PITCHROW at,block,i,ctrl,mask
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
                moveq   #\mask,d0
                and.b   \ctrl.w,d0
                beq.s   \{at}_cx
\{at}_cf:   lea     \i*FX_SIZE+WS_FX(a0),a3
                bsr.w   ymxr_pmove
\{at}_cx:
                ENDPIECE \{block}_2
                .endm

; PITCHSITES: the reads of the two macros above, each with its column in a table
; with every group (init.S, ymxr_col).
                .macro  PITCHSITES at,block,i
                PIECE   \{block}_3
                dc.w    \{at}_nm-ymxr_frame+2,SITE_MAP+30+\i
                dc.w    \{at}_nx-ymxr_frame+2,SITE_CUT+34+\i
                dc.w    \{at}_nd-ymxr_frame+2,PITCH_COLUMN+\i
                dc.w    \{at}_nh-ymxr_frame+2,PITCH_COLUMN+4+\i
                dc.w    \{at}_nl-ymxr_frame+2,PITCH_COLUMN+8+\i
                dc.w    \{at}_ch-ymxr_frame+2,PITCH_COLUMN+4+\i
                dc.w    \{at}_cs-ymxr_frame+2,\i*4+15
                dc.w    \{at}_cl-ymxr_frame+2,PITCH_COLUMN+8+\i
                dc.w    \{at}_cd-ymxr_frame+2,PITCH_COLUMN+\i
                ENDPIECE \{block}_3
                .endm

; PITCHAIMS: the branches in the frame code of effect \i that init aims at this
; file (ymxr_paim). Each has three offsets: that of its displacement, that of
; the branch here to the place where it went before, and that of the code here.
; The number of the effect comes before them, and the displacement of the reset
; of the place after them.
                .macro  PITCHAIMS at,block,i,tick
                PIECE   \{block}_4
                dc.w    \i
                dc.w    \{tick}_nowb-ymxr_frame+2,\{at}_other-ymxr_frame+2,\{at}_now-ymxr_frame
                dc.w    \{tick}_wcall-ymxr_frame+2,ymxr_pwother-ymxr_frame+2,ymxr_pwreset-ymxr_frame
                dc.w    \{tick}_xcall-ymxr_frame+2,ymxr_pxother-ymxr_frame+2,ymxr_pxreset-ymxr_frame
                dc.w    \{tick}_rcall-ymxr_frame+2,ymxr_prother-ymxr_frame+2,ymxr_premap-ymxr_frame
                dc.w    \{tick}_ccall-ymxr_frame+2,ymxr_pcother-ymxr_frame+2,ymxr_precut-ymxr_frame
                dc.w    \{tick}_reset-ymxr_frame+1
                ENDPIECE \{block}_4
                .endm

                PITCHFX ymxr_p0,pitch0,0,ymxr_tick0,PITCH_TIMER0,PERF_FX0
                PITCHFX ymxr_p1,pitch1,1,ymxr_tick1,PITCH_TIMER1,PERF_FX1
                PITCHFX ymxr_p2,pitch2,2,ymxr_tick2,PITCH_TIMER2,PERF_FX2
                PITCHFX ymxr_p3,pitch3,3,ymxr_tick3,PITCH_TIMER3,PERF_FX3

; ymxr_pitches: the changes of the notes and the detunes of a row, before the
; rest of the frame. For a tune with a pitch source, init writes a branch to
; this into ymxr_row.
ymxr_pitches    equ     *
                PITCHROW ymxr_p0,pitch0,0,$FFFFFA19,$07
                PITCHROW ymxr_p1,pitch1,1,$FFFFFA1D,$07
                PITCHROW ymxr_p2,pitch2,2,$FFFFFA1B,$07
                PITCHROW ymxr_p3,pitch3,3,$FFFFFA1D,$70

                PIECE   pitch_4
                lea     YM_SELECT.w,a2
                bra.w   ymxr_frame

; ymxr_pbegin: starts a pitch source. a3 is the record of the effect, a4 the
; pair and a0 the workspace. d2 has twice the note column in its low word, and
; the control column in its high one, and d1 is the number of the detune. The
; low words of d0 to d5 and a3 to a6 are clobbered, and a2 is YM_SELECT.
ymxr_pbegin:    sf      FX_RUN(a3)              ; no mapping and no cut
                sf      FX_CRUN(a3)
                sf      FX_LOK(a3)
                btst    #5+16,d2                ; the reset of the place
                beq.s   ymxr_pkeep
ymxr_pfirst:    move.l  a4,FX_PAIR(a3)
                move.b  #SHAPE_PITCH,FX_SHAPE(a3)
                movea.l a4,a6
                PFILL
ymxr_pzero:     moveq   #0,d1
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
                bne.s   ymxr_pfirst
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
; The timer goes to the same row of the chain at a5. d2 is the low word of the
; chain that runs, which has as many rows. If a tick comes before the level is
; 7, the running handler is another one. The row is then read again with the
; timer masked, because at a high rate each of these calculations can meet a
; tick.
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
; The timer of the effect is masked from the read of the row to the write of
; the handler, and the ticks of the other timers go on. The place of the
; running handler in its chain, whose low word is in d2, is shifted right by
; d3. That is the index of the row in the list of the new chain, modulo d0, or
; as it is if d0 is 0.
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

; The routines that the frame code of an effect with a pitch source calls in
; place of those for its other sources (ymxr_paim). Init writes the branch to
; the other routine in each. a3 is the record of the effect.
;
; ymxr_pwreset and ymxr_pxreset: a row that resets the place and leaves the
; source as it is. d3 is the effect. In the first one a3 is not the record yet,
; and a source of one row stays at row 0.
ymxr_pwreset:   move.w  d3,d4
                mulu    #FX_SIZE,d4
                lea     WS_FX(a0),a3
                adda.w  d4,a3
                cmp.b   #1,FX_SHAPE(a3)
                beq.w   ymxr_pnone
                cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                beq.s   ymxr_preset
ymxr_pwother:   bra.w   ymxr_widereset
ymxr_pxreset:   cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                beq.s   ymxr_preset
ymxr_pxother:   bra.w   ymxr_xreset
; A pitch source writes the period of the row before row 0, unless its timer is
; stopped.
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
                bra     ymxr_pzero
; ymxr_premap: another mapping, d1. ymxr_precut: another cut, which the row has
; stored already. For a pitch source each only changes the kept one.
ymxr_premap:    cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
ymxr_prother:   bne.w   ymxr_remap
                move.b  d1,FX_MAP(a3)
                rts
ymxr_precut:    cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
ymxr_pcother:   bne.w   ymxr_recut
                rts

; ymxr_paim: aims the branches of the frame code at this file for the effects of
; the tune with a pitch source, and those of the other effects at the code
; without it. Init calls this for every tune, because a set uses one loaded
; player for all of them. a6 is the workspace. Every register is kept.
ymxr_paim:      movem.l d0-d4/a0-a5,-(sp)
                moveq   #0,d3                   ; a bit for each such effect
                movea.l WS_TUNE(a6),a0
                cmp.w   #VERSION_PITCH,TF_VERSION(a0)
                bne.s   .found
                adda.l  TF_PITCH(a0),a0
                move.w  PB_PAIRS(a0),d1
                lea     PB_LIST(a0),a0
.pair:          move.b  (a0),d0
                bset    d0,d3
                addq.l  #PB_PAIR,a0
                subq.w  #1,d1
                bne.s   .pair
; The changes of a row come first: a branch to ymxr_pitches, or the instruction
; that the assembler wrote.
.found:         lea     ymxr_row+4(pc),a1
                move.l  #$45F80000|(YM_SELECT&$FFFF),d0 ; lea YM_SELECT.w,a2
                tst.b   d3
                beq.s   .entry
                lea     ymxr_pitches-2(pc),a2
                suba.l  a1,a2
                move.l  #$60000000,d0           ; bra.w
                move.w  a2,d0
.entry:         move.l  d0,(a1)
                lea     ymxr_frame(pc),a4
                lea     ymxr_paims(pc),a3
.effect:        move.w  (a3)+,d2
                moveq   #5-1,d4
.site:          move.w  (a3)+,d0                ; the displacement
                lea     (a4,d0.w),a0
                move.w  (a3)+,d0                ; that of the branch here
                lea     (a4,d0.w),a1
                move.w  (a3)+,d0                ; and the code
                lea     (a4,d0.w),a2
; The last two are the calls for a remap and for another cut. A link can leave
; the code around each out.
                cmp.w   #1,d4
                bhi.s   .linked
                beq.s   .remap
                btst    d2,ymxr_k_cut+1(pc)
                bra.s   .tested
.remap:         btst    d2,ymxr_k_map+1(pc)
.tested:        beq.s   .next
; a5 is where the branch goes without a pitch source. If it goes to this file,
; since an earlier tune, the branch here has that.
.linked:        movea.w (a0),a5
                adda.l  a0,a5
                cmpa.l  a2,a5
                bne.s   .other
                movea.w (a1),a5
                adda.l  a1,a5
.other:         btst    d2,d3
                beq.s   .aim
                move.l  a5,d0
                sub.l   a1,d0
                move.w  d0,(a1)
                movea.l a2,a5
.aim:           move.l  a5,d0
                sub.l   a0,d0
                move.w  d0,(a0)
.next:          dbra    d4,.site
; The reset of the place then calls ymxr_pwreset, if the effect does not have
; the one for a tune with cuts, which calls ymxr_pxreset.
                move.w  (a3)+,d0
                btst    d2,d3
                beq.s   .done
                cmp.b   #RESET_X&$FF,(a4,d0.w)
                beq.s   .done
                move.b  #RESET_WIDE&$FF,(a4,d0.w)
.done:          lea     ymxr_paims_end(pc),a0
                cmpa.l  a0,a3
                bcs.s   .effect
                movem.l (sp)+,d0-d4/a0-a5
                rts

; ymxr_pinit: writes the reads of the pitch columns, the scales, and the parts
; of each source and pair of a tune with a pitch source, in the workspace after
; the state block. The binder reserves the bytes for these as a part of the
; state (BINARIES.md 1.6). a0 is the payload of the table of the tune, d3 its
; stride, a4 ymxr_frame and a6 the workspace. Every register is kept.
ymxr_pinit:     movem.l d0-d7/a0-a5,-(sp)
                movea.l WS_TUNE(a6),a1
                cmp.w   #VERSION_PITCH,TF_VERSION(a1)
                bne     .unpitched
                lea     ymxr_psites(pc),a3
.site:          move.w  (a3)+,d4
                move.w  (a3)+,d1
                move.w  d1,d0
                and.w   #$FF,d0
                bsr.w   ymxr_xcol
                bsr.w   ymxr_col
                lea     ymxr_psites_end(pc),a5
                cmpa.l  a5,a3
                bcs.s   .site
                movea.l WS_TUNE(a6),a1
                adda.l  TF_PITCH(a1),a1         ; the pitch block
                movea.l WS_IMAGE(a6),a3
                move.l  IM_FORMAT+4(a3),d0      ; the bytes of the state
                addq.l  #3,d0
                and.b   #$FC,d0
                lea     WS_STATE(a6),a2
                adda.l  d0,a2
                lea     -PI_SIZE(sp),sp
                move.l  a2,PI_TONE(sp)          ; the scale of the tones
                bsr     ymxr_pscale
                move.l  a2,PI_BUZZER(sp)        ; and that of the buzzer
                addq.l  #PB_SCALE,a1
                bsr     ymxr_pscale
                subq.l  #PB_SCALE,a1
                move.l  a1,PI_BLOCK(sp)
                clr.w   PI_SOURCE(sp)
                move.w  PB_PAIRS(a1),PI_LEFT(sp)
                lea     PB_LIST(a1),a1

; A pair. a2 is the first free byte. The pairs of a source follow each other,
; and the parts of the source come before the chains of the first.
.pair:          moveq   #0,d0
                move.b  1(a1),d0
                cmp.w   PI_SOURCE(sp),d0
                beq.w   .known
                move.w  d0,PI_SOURCE(sp)
                lsl.w   #2,d0
                movea.l WS_TUNE(a6),a3
                move.l  TF_PITCH(a3,d0.w),d1    ; its entry in the index,
                add.l   d1,d1
                asr.l   #1,d1
                adda.l  d1,a3                   ; which begins 4 bytes on:
                move.w  DT_ROWS+2(a3),d7        ; the offset of its table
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
; The levels without the marker. The level before the first one is that of the
; last row, and the one after the last that of the first row. If all rows have
; the same level, the level before the first is one that does not exist, so that
; row 0 writes the period in each pass.
                addq.l  #2,a2
                movea.l a2,a3
                move.w  d7,d2
                subq.w  #1,d2
                moveq   #0,d3
.level:         moveq   #$7F,d1
                and.b   (a5)+,d1
                cmp.b   #PITCH_BUZZER,2(a1)
                bne.s   .plain
                lsr.b   #4,d1                   ; the shape is below the level
.plain:         move.b  d1,(a2)+
                move.b  (a3),d0
                eor.b   d1,d0
                or.b    d0,d3
                dbra    d2,.level
                move.b  -1(a2),-1(a3)
                tst.b   d3
                bne.s   .varies
                move.b  #$7F,-1(a3)
.varies:        move.b  (a3),(a2)+
                move.l  a2,d1
                addq.l  #1,d1
                and.b   #$FE,d1
                movea.l d1,a2
                bsr     ymxr_pcode
                move.l  a3,PI_LEVELS(sp)
                move.l  a4,PI_LIST(sp)
                move.l  a5,PI_FILL(sp)
                move.l  d1,PI_SHORT(sp)
; The place of the running handler for this effect, and the end of its rows,
; from the address of the aim on.
.known:         moveq   #0,d0
                move.b  (a1),d0
                move.w  d0,d1
                add.w   d1,d1
                .if     YMXR_PERF
                lea     ymxr_at_phead(pc),a3
                adda.w  (a3,d1.w),a3
                addq.l  #PHEAD_ROW,a3
                .else
                lea     ymxr_timers(pc),a3
                lsl.w   #3,d0
                movea.w (a3,d0.w),a3
                .endif
                move.l  a3,PI_PLACE(sp)
                .if     PITCH_ENDS
                addq.l  #2,a3
                move.l  a3,d0
                lea     ymxr_at_tick(pc),a3
                adda.w  (a3,d1.w),a3
                lea     TICK_SR(a3),a3
                lea     PI_ENDS(sp),a0
                .if     YMXR_PERF
                move.l  d0,(a0)
                .else
                move.w  d0,(a0)
                .endif
                move.w  #$4EF9,PI_JUMP-PI_ENDS(a0)      ; jmp (xxx).l
                move.l  a3,PI_JUMP-PI_ENDS+2(a0)
                .else
                lea     ymxr_pends(pc),a0
                .if     YMXR_AEOI=0
                lsl.w   #2,d1
                .endif
                adda.w  d1,a0
                .endif
                movea.l PI_LEVELS(sp),a3
                movea.l PI_ROWS(sp),a4
                bsr     ymxr_pchain
                move.l  a5,d2                   ; the first chain
                bsr     ymxr_pchain             ; and the second one
; The record of the pair.
                moveq   #0,d0
                move.b  (a1),d0                 ; the effect
                lsl.w   #2,d0
                movea.l PI_PAIRS(sp),a4
                move.l  a2,(a4,d0.w)
                move.l  PI_TONE(sp),d3          ; the scale
                moveq   #5,d5
                cmp.b   #PITCH_BUZZER,2(a1)
                bne.s   .scale
                move.l  PI_BUZZER(sp),d3
                moveq   #6,d5
.scale:         moveq   #0,d4
                move.w  4(a1),d4
                add.l   PI_BLOCK(sp),d4         ; the list of the detunes
                move.l  d2,(a2)+                ; PR_NOW
                move.l  PI_FILL(sp),(a2)+       ; PR_FILL
                move.l  d4,(a2)+
                move.l  d3,(a2)
                add.l   #$8000,(a2)+
                move.l  a5,(a2)+                ; PR_OTHER
                move.l  d4,(a2)+                ; PR_DETUNES
                move.l  d3,(a2)+
                move.l  PI_SHORT(sp),(a2)+      ; PR_SHORT
                move.l  PI_LIST(sp),(a2)+       ; PR_ROWS
                move.l  PI_PLACE(sp),(a2)+      ; PR_PLACE
                move.w  d7,d0
                lsl.w   d5,d0
                move.w  d0,(a2)+                ; PR_CYCLE
                move.w  d5,(a2)+                ; PR_SHIFT
                addq.l  #PB_PAIR,a1
                subq.w  #1,PI_LEFT(sp)
                bne     .pair
                lea     PI_SIZE(sp),sp
.unpitched:     movem.l (sp)+,d0-d7/a0-a5
                rts

; ymxr_pscale: makes a scale. a1 has its fields in the pitch block, and a2 its
; first byte. Returns the first byte after it in a2. d0 to d7 and a3 to a5 are
; clobbered.
;
; In the first octave 128 entries come from the ratio of 1/128 of an octave,
; with a line between two of these. Each entry of a later octave is half of the
; one an octave before it (SPEC.md 3.7).
ymxr_pscale:    move.w  PB_ENTRIES(a1),d6       ; the entries from here on
                beq     .none
                move.l  a1,-(sp)
                move.l  a2,-(sp)
                movea.l #$8000,a4               ; a half, in 16.16
                move.l  PB_PERIOD(a1),d0
                move.w  PB_OCTAVE(a1),d4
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
                beq.s   .made
                subq.w  #1,a5
                move.w  a5,d5
                beq.s   .made
                subq.w  #1,a1
                move.w  a1,d5
                bne.s   .period
                bra.s   .point
.made:          movea.l (sp)+,a2
                movea.l (sp)+,a1
                moveq   #0,d0
                move.w  PB_ENTRIES(a1),d0
                add.l   d0,d0
                adda.l  d0,a2
.none:          rts

; ymxr_pcode: writes the parts of a source. a1 is a pair in the pitch block, a3
; has the levels, with one before the first and one after the last, and d7 is
; the number of rows. a2 is the first free byte, and becomes the one after the
; parts. Returns the list of the rows in a4, the fill in a5 and the short fill
; in d1. d0 and d2 to d6 are clobbered.
;
; The list has two words for each 32 bytes of a chain, and its last entry also
; comes before the first one.
ymxr_pcode:     movem.l a0/a6,-(sp)
                lea     -PG_SIZE(sp),sp
                moveq   #PT_ROW,d0
                cmp.b   #PITCH_BUZZER,2(a1)
                bne.s   .size
                moveq   #PZ_ROW,d0
.size:          move.w  d0,PG_ROW(sp)
                addq.l  #4,a2
                movea.l a2,a4
; Two passes, because the first rows can have the level of the last one.
                moveq   #1,d6
.pass:          movea.l a4,a2
                moveq   #0,d4                   ; the row
                moveq   #0,d5                   ; its first byte in a chain
.place:         cmp.w   #PT_ROW,PG_ROW(sp)
                beq.s   .tone
                moveq   #PZ_AIM,d0
                moveq   #PZ_COARSE,d3
                add.w   d5,d0
                add.w   d5,d3
                move.w  d0,(a2)+
                move.w  d3,(a2)+
                bra.s   .placed
.tone:          move.b  (a3,d4.w),d1
                cmp.b   -1(a3,d4.w),d1
                bcs.s   .lower
                bne.s   .higher
                moveq   #PT_SAMEAIM,d0          ; d3 stays: the level before
                bra.s   .aimed
.higher:        moveq   #PT_RISEAIM,d0
                moveq   #PT_RISECOARSE,d3
                bra.s   .own
.lower:         moveq   #PT_FALLAIM,d0
                moveq   #PT_FALLCOARSE,d3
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
                cmp.w   #PT_ROW,PG_ROW(sp)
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
; subtraction leaves the result in X. For a tone the period of the level above
; is at most that of this one, and for the buzzer it can be longer.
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
                cmp.w   #PT_ROW,PG_ROW(sp)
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
                cmp.w   #PT_ROW,4+PG_ROW(sp)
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
.aligned:       move.l  #$383C0000|PT_FLIP,(a2)+        ; move.w #n,d4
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
                cmp.w   #PT_ROW,PGF+PG_ROW(sp)
                bne.s   .aim
                move.w  #$B96D,(a2)+            ; eor.w d4,d16(a5): the write
                moveq   #PT_LAST,d2             ; of the coarse half, or what
                add.w   d3,d2                   ; ends or skips it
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
; their number. a0 has the end of a row from the address of the aim on. a2 is
; the first free byte, and becomes the one after the chain. Returns the chain
; in a5. d0, d1 and d3 to d6 are clobbered.
;
; The chain begins at a multiple of the bytes of a row, and it is in one block
; of 64 KB, so that an aim writes the low word alone.
ymxr_pchain:    move.l  d2,-(sp)
                moveq   #PT_ROW,d5
                moveq   #0,d6
                move.b  2(a1),d6
                add.w   d6,d6
                cmp.b   #PITCH_BUZZER,2(a1)
                bne.s   .tone
                moveq   #PZ_ROW,d5
                moveq   #11,d6
.tone:          lsl.w   #8,d6                   ; the select of the fine half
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
                cmp.w   #PT_ROW,d5
                bne.s   .buzzer
                cmp.b   d0,d3
                beq.s   .aimed                  ; the same level: the first byte
                bcs.s   .lower
                .if     PT_RISE
                addq.w  #PT_RISE,d2
                .endif
                bra.s   .aimed
.lower:         addq.w  #PT_FALL,d2
.aimed:         cmp.b   d1,d0
                beq.s   .same
                bcs.s   .falls
                .if     PITCH_ENDS
                bsr.s   .fine
                bsr.s   .coarse
                move.w  #$6006,-8(a2)           ; a bra.s in its first word
                bra.s   .same
                .else
                .if     PT_RISE
                addq.l  #PT_RISE,a2
                .endif
                bsr.s   .aim
                bsr.s   .fine
                bsr.s   .coarse
                move.w  #$4E73,-8(a2)           ; an rte in its first word
                bra.s   .end
                .endif
.falls:         bsr.s   .coarse
                bsr.s   .fine
.same:          bsr.s   .aim
.end:
                .if     PITCH_ENDS=0
                move.w  #$4E73,(a2)             ; rte
                .endif
                move.w  d4,d0
                mulu    d5,d0
                lea     (a5,d0.w),a2
                clr.w   -2(a2)                  ; the word for a mask
                cmp.w   d7,d4
                bcs.s   .row
                move.l  (sp)+,d2
                rts

; A row for the buzzer: the coarse half, the fine half and the shape, whose
; write starts the envelope again.
.buzzer:        moveq   #PZ_FINE,d1
                cmp.b   d0,d3
                bne.s   .entry
                moveq   #PZ_SHAPE,d1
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
; The aim, and the end of the interrupt or the jump after it.
.aim:           move.w  #PITCH_AIM,(a2)+        ; move.w #imm,(xxx).w or .l
                move.w  d2,(a2)+
                .if     YMXR_AEOI&(PITCH_ENDS=0)
                move.w  (a0),(a2)+
                .else
                move.l  (a0),(a2)+
                move.l  4(a0),(a2)+
                .if     YMXR_PERF
                move.w  8(a0),(a2)+
                .endif
                .endif
                rts

                .if     PITCH_ENDS=0
; The end of a row for each effect, from the address of the aim on, which is
; the low word of the vector. Then the end of the interrupt, move.b #imm,(xxx).w.
ymxr_pends:
                .if     YMXR_AEOI
                dc.w    PITCH_TIMER0+2,PITCH_TIMER1+2,PITCH_TIMER2+2,PITCH_TIMER3+2
                .else
                dc.w    PITCH_TIMER0+2,$11FC,$00DF,$FA0F
                dc.w    PITCH_TIMER1+2,$11FC,$00EF,$FA11
                dc.w    PITCH_TIMER2+2,$11FC,$00FE,$FA0F
                dc.w    PITCH_TIMER3+2,$11FC,$00DF,$FA11
                .endif
                .endif
                .if     YMXR_PERF
; The head of each effect for the monitor.
ymxr_at_phead:  dc.w    ymxr_p0_head-ymxr_at_phead,ymxr_p1_head-ymxr_at_phead
                dc.w    ymxr_p2_head-ymxr_at_phead,ymxr_p3_head-ymxr_at_phead
                .endif
                ENDPIECE pitch_4
; The reads of each effect in this file.
ymxr_psites     equ     *
                PITCHSITES ymxr_p0,pitch0,0
                PITCHSITES ymxr_p1,pitch1,1
                PITCHSITES ymxr_p2,pitch2,2
                PITCHSITES ymxr_p3,pitch3,3
ymxr_psites_end equ     *
; The branches of each effect in its frame code.
ymxr_paims      equ     *
                PITCHAIMS ymxr_p0,pitch0,0,ymxr_tick0
                PITCHAIMS ymxr_p1,pitch1,1,ymxr_tick1
                PITCHAIMS ymxr_p2,pitch2,2,ymxr_tick2
                PITCHAIMS ymxr_p3,pitch3,3,ymxr_tick3
ymxr_paims_end  equ     *
