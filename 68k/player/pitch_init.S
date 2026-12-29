; pitch_init.S - the code of the pitch targets that init calls (pitch.S,
; pitch_cut.S).
;
; Init aims the calls of the frame code at the pitch code, for a tune with a
; pitch source, and back for every other tune. It calculates the scales, and
; writes the parts of each source and the chains of each pair, in the workspace.
;
; This file comes before every other part of the player. In the largest cores
; the frame code has just enough reach for the handlers, and code between the
; two would put them further away. From here ymxr_frame is within reach, and
; what is after it is addressed from there.

; PITCHVOICES: that call for effect \i (ymxr_pitchaim): the effect, the
; instruction that it replaces, the routine, and the two places, of which the
; second is for a tune that copies from frame.
                .macro  PITCHVOICES at,block,i,vector,n
                PIECE   \{block}_6
                dc.w    \i,$2A78,\vector        ; movea.l (xxx).w,a5
                dc.w    \{at}_voice-ymxr_frame-2
                dc.w    ymxr_sbusy\{n}-ymxr_frame+8,ymxr_tbusy\{n}-ymxr_frame+8
                ENDPIECE \{block}_6
                .endm

; PITCHSITES: the reads of the macros above, each with its column in a table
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
                .if     YMXR_CODED
                dc.w    \{at}_cw-ymxr_frame+2,PITCH_COLUMN+4+\i
                .endif
                ENDPIECE \{block}_3
                .endm

; PCUTSITES: the read of the cut in a row that changes the note of effect \i,
; for a tune of version 13 (pitch_cut.S, PCUTROW).
                .macro  PCUTSITES at,block,i
                PIECE   \{block}_2
                dc.w    \{at}_xc-ymxr_frame+2,SITE_CUT+34+\i
                ENDPIECE \{block}_2
                .endm

                .if     YMXR_DEFER
; PWAITSITES: those of a row that defers a start of effect \i (pitch_wait.S,
; PWAITFX).
                .macro  PWAITSITES at,block,i
                PIECE   \{block}_2
                dc.w    \{at}_wd-ymxr_frame+2,PITCH_COLUMN+\i
                dc.w    \{at}_wh-ymxr_frame+2,PITCH_COLUMN+4+\i
                dc.w    \{at}_wl-ymxr_frame+2,PITCH_COLUMN+8+\i
                ENDPIECE \{block}_2
                .endm
                .endif

; PITCHAIMS: the branches in the frame code of effect \i that init aims at this
; file (ymxr_pitchaim). Each has three offsets: that of its displacement, that
; of the branch here to the place where it went before, and that of the code
; here. The number of the effect comes before them, and the displacement of the
; reset of the place after them.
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

; PCUTAIMS: the two calls of effect \i that init aims at pitch_cut.S: the offset
; of the displacement of each, those of the routines in pitch.S and in
; pitch_cut.S, and the bit of the effect.
                .macro  PCUTAIMS at,block,i
                PIECE   \{block}_3
                dc.w    \{at}_go-ymxr_frame+2,ymxr_pbegin-ymxr_frame,ymxr_qbegin-ymxr_frame,1<<\i
                dc.w    \{at}_cm-ymxr_frame+2,ymxr_pmove-ymxr_frame,\{at}_xm-ymxr_frame,1<<\i
                ENDPIECE \{block}_3
                .endm
                .if     YMXR_DEFER
; PWAITAIMS: those for a deferred start (pitch_wait.S). The second one is the
; branch of PCUTROW. The buffered player has the first one alone.
                .macro  PWAITAIMS at,block,i,tick
                PIECE   \{block}_3
                dc.w    \{tick}_dcall-ymxr_frame+2,ymxr_arm-ymxr_frame,\{at}_wa-ymxr_frame,1<<\i
                .if     YMXR_CODED=0
                dc.w    \{at}_xg-ymxr_frame+2,ymxr_qmove-ymxr_frame,ymxr_wmove-ymxr_frame,1<<\i
                .endif
                ENDPIECE \{block}_3
                .endm
; PWAITOVER: an instruction that init writes a branch over (ymxr_waim): its
; offset, its first four bytes, the branch without its displacement, and the
; offset of the code here.
                .macro  PWAITOVER at,first,second,branch,to
                dc.w    \at-ymxr_frame,\first,\second,\branch,\to-ymxr_frame
                .endm
                .if     YMXR_CODED=0
; And the one of effect \i, in the test for the sync of a voice.
                .macro  PWAITVOICE at,block,i
                PIECE   \{block}_4
                PWAITOVER \{at}_voice,$0C28,SHAPE_PITCH,$6000,\{at}_wv
                ENDPIECE \{block}_4
                .endm
                .endif
                .endif

                PIECE   pitch_8
; ymxr_pitchaim: aims the branches of the frame code at this file for the
; effects of the tune with a pitch source, and those of the other effects at
; the code without it. Init calls this for every tune, because a set uses one
; loaded player for all of them. a6 is the workspace. Every register is kept.
ymxr_pitchaim:  movem.l d0-d4/a0-a5,-(sp)
                moveq   #0,d3                   ; a bit for each such effect
                movea.l WS_TUNE(a6),a5
                cmp.w   #VERSION_PITCH,TF_VERSION(a5)
                bcs.s   .found
                movea.l a5,a0
                adda.l  TF_PITCH(a5),a0
                move.w  PB_PAIRS(a0),d1
                lea     PB_LIST(a0),a0
.pair:          move.b  (a0),d0
                bset    d0,d3
                addq.l  #PB_PAIR,a0
                subq.w  #1,d1
                bne.s   .pair
.found:         lea     ymxr_frame(pc),a4
                .if     YMXR_CODED
; The test for a move of a vector that is still to come.
                lea     ymxr_bafter(pc),a1
                lea     ymxr_pfree-2-ymxr_frame(a4),a2
                move.l  #$302B0000|BS_NEXT,d0   ; move.w BS_NEXT(a3),d0
                bsr     .branch
                .else
; The test of an effect for the sync of a voice, in a tune that syncs one.
                tst.b   TF_SYNC(a5)
                bpl.s   .unsynced
                lea     ymxr_pvoices(pc),a3
.voice:         move.w  (a3)+,d2
                move.l  (a3)+,d0
                move.w  (a3)+,d1
                lea     (a4,d1.w),a2
                bsr     .call
                tst.b   WS_EFFECTS(a6)          ; copy from frame
                bpl.s   .alone
                bsr     .call
                subq.l  #2,a3
.alone:         addq.l  #2,a3
                lea     ymxr_pvoices_end(pc),a1
                cmpa.l  a1,a3
                bcs.s   .voice
.unsynced:
                .endif
; The changes of a row come first: a branch to ymxr_pitches, or the instruction
; that the assembler wrote.
                .if     YMXR_CODED
                lea     ymxr_brow(pc),a1        ; movea.l d16(a0),a1
                move.l  #$22680000|(WS_STATE+IM_POINTER),d0
                .else
                .if     YMXR_ROWS
                lea     ymxr_frow+4(pc),a1
                .else
                lea     ymxr_row+4(pc),a1
                .endif
                move.l  #$45F80000|(YM_SELECT&$FFFF),d0 ; lea YM_SELECT.w,a2
                .endif
                lea     ymxr_pitches-2-ymxr_frame(a4),a2
                bsr     .branch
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
                btst    d2,ymxr_k_cut+1-ymxr_frame(a4)
                bra.s   .tested
.remap:         btst    d2,ymxr_k_map+1-ymxr_frame(a4)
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
; .branch: writes the instruction in d0 at a1, or a branch to the code 2 bytes
; after a2 if the tune has a pitch source. .call: the same with a call, for
; effect d2, at the place that the next word at a3 has. d1 is clobbered.
                .if     YMXR_CODED=0
.call:          move.w  (a3)+,d1
                lea     (a4,d1.w),a1
                move.l  #$61000000,d1           ; bsr.w
                btst    d2,d3
                bra.s   .put
                .endif
.branch:        move.l  #$60000000,d1           ; bra.w
                tst.b   d3
.put:           beq.s   .long
                move.l  a1,-(sp)
                suba.l  a2,a1
                sub.w   a1,d1
                movea.l (sp)+,a1
                move.l  d1,(a1)
                rts
.long:          move.l  d0,(a1)
                rts

; ymxr_pitchinit: writes the reads of the pitch columns, the scales, and the
; parts of each source and pair of a tune with a pitch source, in the workspace
; after the state block. The binder reserves the bytes for these as a part of
; the state (BINARIES.md 1.6). The size of the state block comes from the tune,
; because the image has that of another table if tunes share a reader. a0 is
; the payload of the table of the tune, d3 its stride, a4 ymxr_frame and a6 the
; workspace. Every register is kept.
ymxr_pitchinit: movem.l d0-d7/a0-a5,-(sp)
                movea.l WS_TUNE(a6),a1
                cmp.w   #VERSION_PITCH,TF_VERSION(a1)
                bcs     .unpitched
                .if     YMXR_CODED
                clr.l   ymxr_pbusy-ymxr_frame(a4)
                .endif
                lea     ymxr_psites(pc),a3
.site:          move.w  (a3)+,d4
                move.w  (a3)+,d1
                move.w  d1,d0
                cmp.w   #$100,d1                ; ymxr_xcol is only for the
                bcs.s   .column                 ; mapping and cut columns,
                and.w   #$FF,d0                 ; and these have a mark
                bsr.w   ymxr_xcol
.column:        bsr.w   ymxr_col
                lea     ymxr_psites_end(pc),a5
                cmpa.l  a5,a3
                bcs.s   .site
                movea.l WS_TUNE(a6),a1
                adda.l  TF_PITCH(a1),a1         ; the pitch block
                lea     WS_STATE(a6),a2
                adda.l  PB_STATE(a1),a2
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
                lsl.w   #3,d0
                movea.l WS_SOURCES-8(a6,d0.w),a5        ; its first row
                move.l  a5,PI_ROWS(sp)          ; its rows, with the shapes
                move.w  DT_ROWS+2-DT_PAYLOAD(a5),d7     ; and their number
                move.l  a2,WS_SOURCES-8(a6,d0.w)
                moveq   #TAG_PITCH,d1
                move.l  d1,WS_SOURCES-4(a6,d0.w)
                move.l  a2,PI_PAIRS(sp)         ; the address of the pair of
                moveq   #3,d1                   ; each effect
.effect:        clr.l   (a2)+
                dbra    d1,.effect
; The levels without the marker. The level before the first one is that of the
; last row, and the one after the last that of the first row. If all rows have
; the same level, the level before the first is one that does not exist. Row 0
; then writes the period in each pass.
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
                lea     ymxr_frame(pc),a0
                .if     YMXR_PERF
                lea     ymxr_at_phead-ymxr_frame(a0),a3
                adda.w  (a3,d1.w),a3
                addq.l  #PHEAD_ROW,a3
                .else
                lea     ymxr_timers-ymxr_frame(a0),a3
                lsl.w   #3,d0
                movea.w (a3,d0.w),a3
                .endif
                move.l  a3,PI_PLACE(sp)
                .if     PITCH_ENDS
                addq.l  #2,a3
                move.l  a3,d0
                lea     ymxr_at_tick-ymxr_frame(a0),a3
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
                ENDPIECE pitch_8
; In a tune of version 13 a chain has more bytes before its rows, and a record
; has more fields (pitch_cut.S).
                PIECE   pitchcut_1
                bsr.w   ymxr_qchains
                beq.w   .chained
                ENDPIECE pitchcut_1
                PIECE   pitch_9
                bsr     ymxr_pchain
                move.l  a5,d2                   ; the first chain
                bsr     ymxr_pchain             ; and the second one
; The record of the pair.
.chained:       moveq   #0,d0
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
                ENDPIECE pitch_9
                PIECE   pitchcut_2
                bsr.w   ymxr_qrecord
                ENDPIECE pitchcut_2
                .if     YMXR_DEFER
                PIECE   pitchwait_3
                bsr.w   ymxr_wrecord
                ENDPIECE pitchwait_3
                .endif
                PIECE   pitch_10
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

; The fill. The period is in d0 and d1 in turn, so the other one has that of
; the level above.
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
; ymxr_qchains goes on here, with the address of row 0 in d0, the bytes of a
; row in d5 and the select of the fine half in d6. d2 is on the stack.
ymxr_pchained   equ     *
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

ymxr_pcoarse    equ     *
.coarse:        move.w  #$21FC,(a2)+            ; move.l #imm,(xxx).w
                move.w  d6,(a2)
                add.w   #$0100,(a2)+
                bra.s   .value
ymxr_pfinest    equ     *
.fine:          move.w  #$21FC,(a2)+
                move.w  d6,(a2)+
.value:         clr.w   (a2)+
                move.w  #YM_SELECT&$FFFF,(a2)+
                rts
; The aim, and the end of the interrupt or the jump after it.
ymxr_pended       equ     *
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
; the low word of the vector. Then the end of the interrupt, move.b
; #imm,(xxx).w.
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
                ENDPIECE pitch_10
                PIECE   pitchcut_4
; ymxr_qaim: aims the calls in pitch.S at pitch_cut.S for each effect with a cut
; or a deferred start on a pitch source, and at pitch.S for every other one. Init
; calls this for every tune, because a set uses one loaded player for all of
; them. a6 is the workspace. Every register is kept.
ymxr_qaim:      movem.l d0-d3/a0-a5,-(sp)
                movea.l WS_TUNE(a6),a5
                moveq   #0,d2                   ; the bits of these effects
                moveq   #TF_PITCH,d3
                cmp.w   #VERSION_PCUT,TF_VERSION(a5)
                bne.s   .aim
                addq.w  #4,d3                   ; one more long in the header
                adda.l  TF_PITCH(a5),a5
                move.w  PB_PAIRS(a5),d0
                lea     PB_LIST(a5),a5
                bra.s   .next
.pair:          tst.w   PB_FLAGS(a5)
                bpl.s   .plain
                move.b  (a5),d1
                bset    d1,d2
.plain:         addq.l  #PB_PAIR,a5
.next:          dbra    d0,.pair
.aim:           lea     ymxr_frame(pc),a4
                .if     YMXR_CODED
                move.b  d3,ymxr_pindex+3-ymxr_frame(a4) ; for ymxr_pbegin
                .endif
                lea     ymxr_qaims(pc),a3
.call:          move.w  (a3)+,d0
                lea     (a4,d0.w),a0            ; the displacement
                move.w  (a3)+,d0
                move.w  (a3)+,d1
                move.w  (a3)+,d3
                and.w   d2,d3
                beq.s   .put
                move.w  d1,d0
.put:           lea     (a4,d0.w),a1
                suba.l  a0,a1
                move.w  a1,(a0)
                lea     ymxr_qaims_end(pc),a1
                cmpa.l  a1,a3
                bcs.s   .call
                movem.l (sp)+,d0-d3/a0-a5
                rts

; ymxr_qchains: writes the chains of a pair for a tune of version 13, each with
; its head and its handlers before the rows. There are three if bit 13 of the
; flags is set, and otherwise two. The registers are those of ymxr_pchain
; (pitch.S). Returns the first chain in d2 and the second one in a5, with Z set.
; CH_FROM of the second one is the third one, or 0. For every other tune this
; returns with Z clear. a3 is clobbered.
ymxr_qchains:   movea.l WS_TUNE(a6),a5
                cmp.w   #VERSION_PCUT,TF_VERSION(a5)
                bne.s   .done
                bsr.s   .chain
                move.l  a5,d2
                bsr.s   .chain
                btst    #5,PB_FLAGS(a1)
                beq.s   .laid
                move.l  a5,-(sp)
                bsr.s   .chain
                movea.l a5,a3
                movea.l (sp)+,a5
                move.l  a3,CH_FROM(a5)
.laid:          cmp.w   d0,d0
.done:          rts
.chain:         move.l  d2,-(sp)                ; for ymxr_pchained
                moveq   #PT_ROW,d5
                moveq   #0,d6
                move.b  2(a1),d6
                add.w   d6,d6
                cmp.b   #PITCH_BUZZER,2(a1)
                bne.s   .tone
                moveq   #PZ_ROW,d5
                moveq   #11,d6
.tone:          lsl.w   #8,d6                   ; the select of the fine half
                move.l  d5,d3                   ; the bytes before row 0: a row
                tst.w   PB_FLAGS(a1)            ; with the head at its end,
                bpl.s   .room
                move.w  #CH_ROOM,d3             ; or the handlers and the head
                btst    #6,PB_FLAGS(a1)
                beq.s   .room
                move.w  #CH_ROOM3,d3
; These bytes and the rows are in one block of 64 KB.
.room:          move.l  a2,d0
                add.l   d5,d0
                subq.l  #1,d0
                move.w  d5,d1
                neg.w   d1
                and.w   d1,d0
                move.w  d7,d1
                mulu    d5,d1
                add.w   d3,d1
                subq.w  #1,d1
                add.w   d0,d1
                bcc.s   .inblock
                clr.w   d0
                add.l   #$10000,d0
.inblock:       add.l   d3,d0
                movea.l d0,a5
                lea     -CH_HEAD(a5),a2
                moveq   #CH_HEAD/4-1,d1
.clear:         clr.l   (a2)+
                dbra    d1,.clear
                move.w  #CH_NONE,d1
                move.w  d1,CH_AIM(a5)
                move.w  d1,CH_AIM2(a5)
                move.w  d1,CH_FINE(a5)
                move.w  d1,CH_FINE2(a5)
                lsr.w   #6,d3                   ; 2 or 3 for the handlers
                subq.w  #1,d3
                tst.w   PB_FLAGS(a1)
                bpl.s   .rows
                lea     CH_ENTRY(a5),a2
.handler:       cmp.w   #PT_ROW,d5
                bne.s   .buzzer
                bsr.w   ymxr_pfinest
                move.w  #$FF00,PX_VALUE-PX_WRITE2(a2)
                bsr.w   ymxr_pcoarse
                bsr.w   ymxr_pfinest
                bra.s   .aim
.buzzer:        bsr.w   ymxr_pcoarse
                bsr.w   ymxr_pfinest
                move.l  #$21FC0000|(13*256),(a2)+       ; move.l #imm,(xxx).w
                move.l  #YM_SELECT&$FFFF,(a2)+
.aim:           bsr.w   ymxr_pended
                .if     PITCH_ENDS=0
                move.w  #$4E73,(a2)             ; rte
                .endif
                lea     PX_JUMP-PX_ENDED(a2),a2
                move.w  #$4EF9,(a2)+            ; jmp (xxx).l
                clr.l   (a2)+
                lea     -2*PX_SIZE(a2),a2
                dbra    d3,.handler
.rows:          move.l  a5,d0
                bra.w   ymxr_pchained

; ymxr_qrecord: writes the fields of the record of a pair that only a tune of
; version 13 has, and the pair in the head of its chains. a1 is the pair in the
; pitch block, and a2 the end of the record of version 12. a2 becomes the end
; of the record. The levels of the source are in the frame of ymxr_pitchinit.
; a3 and a5 are clobbered.
ymxr_qrecord:   movea.l WS_TUNE(a6),a5
                cmp.w   #VERSION_PCUT,TF_VERSION(a5)
                bne.s   .done
                lea     -PR_LEVELS(a2),a5
                move.l  PI_LEVELS+4(sp),(a2)+   ; PR_LEVELS
                clr.l   (a2)+                   ; PR_FIRST and PR_LAST
                move.l  #$0000FF00,(a2)+        ; PR_NEXT, and PR_CUT without a
                clr.w   (a2)+                   ; cut so far
                move.w  PB_FLAGS(a1),(a2)+      ; PR_FLAGS
                move.l  PI_ROWS+4(sp),(a2)+     ; PR_DATA
                movea.l PR_NOW(a5),a3
                move.l  a5,CH_PAIR(a3)
                movea.l PR_OTHER(a5),a3
                move.l  a5,CH_PAIR(a3)
                move.l  CH_FROM(a3),(a2)+       ; PR_THIRD
                beq.s   .done
                movea.l CH_FROM(a3),a3
                move.l  a5,CH_PAIR(a3)
.done:          rts
                ENDPIECE pitchcut_4
                .if     YMXR_DEFER
                PIECE   pitchwait_4
; ymxr_waim: writes the branches of ymxr_wovers for a tune of version 13, and the
; instructions themselves for every other tune. Init calls this for every tune.
; Without the ring the last one is in the code for a remap. For a tune without
; mappings it is left out, because a linked player for such tunes does not have
; that code. a6 is the workspace. Every register is kept.
ymxr_waim:      movem.l d0-d1/a0-a5,-(sp)
                movea.l WS_TUNE(a6),a2
                lea     ymxr_frame(pc),a4
                lea     ymxr_wovers(pc),a3
                .if     YMXR_CODED
                lea     ymxr_wovers_end(pc),a5
                .else
                lea     ymxr_wovers_map(pc),a5
                btst    #5,TF_EFFECTS(a2)
                beq.s   .over
                lea     ymxr_wovers_end(pc),a5
                .endif
.over:          move.w  (a3)+,d0
                lea     (a4,d0.w),a0
                move.l  (a3)+,d0
                move.l  (a3)+,d1
                cmp.w   #VERSION_PCUT,TF_VERSION(a2)
                bne.s   .put
                lea     -2(a4,d1.w),a1
                suba.l  a0,a1
                move.w  a1,d1
                move.l  d1,d0
.put:           move.l  d0,(a0)
                cmpa.l  a5,a3
                bcs.s   .over
                movem.l (sp)+,d0-d1/a0-a5
                rts

; ymxr_wrecord: writes the address of the installer into the two handlers of each
; chain that can have the hook. a1 is the pair in the pitch block, and a2 the end
; of its record. a3 to a5 and d0 are clobbered.
ymxr_wrecord:   btst    #6,PB_FLAGS(a1)
                beq.s   .done
                moveq   #0,d0
                move.b  (a1),d0
                lea     ymxr_frame(pc),a3       ; the rest of the player is far
                .if     YMXR_PERF               ; from here
                movea.l a3,a4
                adda.w  #ymxr_at_wj-ymxr_frame,a4
                .endif
                adda.w  #ymxr_timers-ymxr_frame,a3
                lsl.w   #3,d0
                adda.w  4(a3,d0.w),a3           ; the installer of the effect
                .if     YMXR_PERF
                lsr.w   #2,d0
                adda.w  (a4,d0.w),a4            ; with the monitor its address
                move.l  PR_PLACE-PR_SIZE(a2),6(a4)      ; is in PWAITFX
                move.l  a3,12(a4)
                movea.l a4,a3
                .endif
                movea.l PR_NOW-PR_SIZE(a2),a5
                bsr.s   .chain
                movea.l PR_OTHER-PR_SIZE(a2),a5
                bsr.s   .chain
                move.l  PR_THIRD-PR_SIZE(a2),d0
                beq.s   .done
                movea.l d0,a5
.chain:         move.l  a3,CH_END+PX_JUMP+2(a5)
                move.l  a3,CH_ENTRY+PX_JUMP+2(a5)
.done:          rts
                ENDPIECE pitchwait_4
                .endif
; The reads of each effect in pitch.S, and in pitch_cut.S.
ymxr_psites     equ     *
                PITCHSITES ymxr_p0,pitch0,0
                PITCHSITES ymxr_p1,pitch1,1
                PITCHSITES ymxr_p2,pitch2,2
                PITCHSITES ymxr_p3,pitch3,3
                PCUTSITES ymxr_p0,pitchcut0,0
                PCUTSITES ymxr_p1,pitchcut1,1
                PCUTSITES ymxr_p2,pitchcut2,2
                PCUTSITES ymxr_p3,pitchcut3,3
                .if     YMXR_DEFER
                PWAITSITES ymxr_p0,pitchwait0,0
                PWAITSITES ymxr_p1,pitchwait1,1
                PWAITSITES ymxr_p2,pitchwait2,2
                PWAITSITES ymxr_p3,pitchwait3,3
                .endif
ymxr_psites_end equ     *
; The branches of each effect in its frame code (PITCHAIMS).
ymxr_paims      equ     *
                PITCHAIMS ymxr_p0,pitch0,0,ymxr_tick0
                PITCHAIMS ymxr_p1,pitch1,1,ymxr_tick1
                PITCHAIMS ymxr_p2,pitch2,2,ymxr_tick2
                PITCHAIMS ymxr_p3,pitch3,3,ymxr_tick3
ymxr_paims_end  equ     *
                .if     YMXR_CODED=0
; The call of each effect for the sync of a voice (PITCHVOICES).
ymxr_pvoices    equ     *
                PITCHVOICES ymxr_p0,pitch0,0,PITCH_TIMER0,_0
                PITCHVOICES ymxr_p1,pitch1,1,PITCH_TIMER1,_1
                PITCHVOICES ymxr_p2,pitch2,2,PITCH_TIMER2,_2
                PITCHVOICES ymxr_p3,pitch3,3,PITCH_TIMER3,_3
ymxr_pvoices_end equ    *
                .endif
; The calls in pitch.S that init aims (PCUTAIMS, ymxr_qaim).
ymxr_qaims      equ     *
                PCUTAIMS ymxr_p0,pitchcut0,0
                PCUTAIMS ymxr_p1,pitchcut1,1
                PCUTAIMS ymxr_p2,pitchcut2,2
                PCUTAIMS ymxr_p3,pitchcut3,3
                PIECE   pitchcut_6
                .if     YMXR_CODED
                dc.w    ymxr_prow0-ymxr_frame+2,ymxr_patzero-ymxr_frame,ymxr_qzero-ymxr_frame,15
                .else
                dc.w    ymxr_prow0-ymxr_frame+2,ymxr_pzero-ymxr_frame,ymxr_qzero-ymxr_frame,15
                .endif
                ENDPIECE pitchcut_6
                .if     YMXR_DEFER
                PWAITAIMS ymxr_p0,pitchwait0,0,ymxr_tick0
                PWAITAIMS ymxr_p1,pitchwait1,1,ymxr_tick1
                PWAITAIMS ymxr_p2,pitchwait2,2,ymxr_tick2
                PWAITAIMS ymxr_p3,pitchwait3,3,ymxr_tick3
                .endif
ymxr_qaims_end  equ     *
                .if     YMXR_DEFER
; The branches that init writes over an instruction (PWAITOVER, ymxr_waim).
ymxr_wovers     equ     *
                PIECE   pitchwait_5
                .if     YMXR_CODED
; movea.l d8(a0,d3.w),a4, move.l d3,d16(a3), and ext.w d5 with add.w d5,d5, in
; ymxr_arm, and the first four bytes of move.b d16(a2),d16(a2) in ymxr_mperf.
; Then sub.l d7,d0 with bcs.s, and the first four bytes of move.w #,d16(a6), in
; ymxr_bnarm, and moveq #-32,d0 with and.b d2,d0 in ymxr_mprow. With the monitor
; also movea.w 4(a3),a5 in ymxr_pstart.
                PWAITOVER ymxr_arm_rows,$2870,$3000|(WS_SOURCES-8),$6100,ymxr_wrows
                PWAITOVER ymxr_arm_row,$2743,FX_APLACE,$6100,ymxr_wplace
                PWAITOVER ymxr_arm_shape,$4885,$DA45,$6100,ymxr_wsite
                PWAITOVER ymxr_mperf_copy,$156A,FX_SHAPE+ARMOFF,$6000,ymxr_wperf
                PWAITOVER ymxr_bnarm_pd,$9087,$6500|((ymxr_bnarm_before-ymxr_bnarm_pd-4)&$FF),$6100,ymxr_wnear
                PWAITOVER ymxr_bnarm_tail,$3D7C,(ymxr_ptailn-ymxr_bbase)&$FFFF,$6000,ymxr_wtail
                PWAITOVER ymxr_mprow,$70E0,$C002,$6100,ymxr_wreset
                .if     YMXR_PERF
                PWAITOVER ymxr_pstart_run,$3A6B,4,$6000,ymxr_whead
                .endif
                ENDPIECE pitchwait_5
                .else
; movea.l d8(a0,d3.w),a4, move.w d4,d16(a3), and movea.w (a6),a5 with movea.l
; (a5),a5, in ymxr_arm
                PWAITOVER ymxr_arm_rows,$2870,$3000|(WS_SOURCES-8),$6100,ymxr_wrows
                PWAITOVER ymxr_arm_bank,$3744,FX_ABANK,$6100,ymxr_wfill
                PWAITOVER ymxr_arm_run,$3A56,$2A55,$6100,ymxr_whook
; move.b d16(a3),d16(a3), bsr.s with bra.s, and two cmpi.b #SHAPE_PITCH,d16(a3)
                PWAITOVER ymxr_take,$176B,FX_SHAPE+ARMOFF,$6000,ymxr_wtake
                PWAITOVER ymxr_pend_take,$6100|((ymxr_take-ymxr_pend_take-2)&$FF),$6000|((ymxr_pend_done-ymxr_pend_take-4)&$FF),$6000,ymxr_wpend
                PWAITOVER ymxr_premap,$0C2B,SHAPE_PITCH,$6000,ymxr_wremap
                PWAITOVER ymxr_precut,$0C2B,SHAPE_PITCH,$6000,ymxr_wrecut
                ENDPIECE pitchwait_5
                PWAITVOICE ymxr_p0,pitchwait0,0
                PWAITVOICE ymxr_p1,pitchwait1,1
                PWAITVOICE ymxr_p2,pitchwait2,2
                PWAITVOICE ymxr_p3,pitchwait3,3
                PIECE   pitchwait_7
ymxr_wovers_map equ     *
; movea.l (a6),a5 and moveq #0,d4, in ymxr_remap
                PWAITOVER ymxr_remap_vec,$2A56,$7800,$6100,ymxr_wshape
                ENDPIECE pitchwait_7
                .endif
ymxr_wovers_end equ     *
                .endif
