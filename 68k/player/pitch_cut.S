; pitch_cut.S - a cut on a pitch source, for a bound tune of version 13
; (SPEC.md 1.11, pitch.S).
;
; With a cut a source plays rows F to L, and row F comes after row L. The rows
; of a chain are written for the row before each of them in the source, so a
; chain has more handlers before its rows:
;
; - The entry handler plays row F after row L.
; - The whole handler plays a row after one of another cut. It writes the
;   complete period, the fine half first as 255, so that the period between
;   two writes is not below both the old and the new one.
; - The end handler plays row L, with the aim after its writes. A deferred
;   start needs it, because the aim comes first in some rows.
;
; Each fill writes the values of the first and the last of these (ymxr_qfill).
; It aims row L at the entry handler, and the row before row L at the end
; handler. Before the next fill of the chain these two aims get the entries
; back that the fill needs.
;
; A row of the tune that changes the cut also sets the note, with its coarse
; bit at 1. So the other chain is filled for the new cut, and the vector moves
; to it, as for a note. If the new cut has other rows than the running one, the
; timer goes on in the whole handler, at its row or at row F. The frame then
; leaves the period to the ticks of the new cut.
;
; The head of a chain has the rows of its cut and the chain that runs before
; it. So a move finds the row that the timer plays next from the chain alone
; (ymxr_qrow). Every pitch source of an effect that has a cut or a deferred start
; on one uses this code. Init aims the calls in pitch.S at it (ymxr_qaim). The
; constants are in equates.S. This code is in the block pitchcut, and for an
; effect in pitchcut0 to pitchcut3 (doc/LINKER.md).

; PCUTROW: a row that changes the note of effect \i. If it sets the cut, that
; becomes the kept one. d1 is the number of the detune, a word, and a3 the
; record of the effect.
                .macro  PCUTROW at,block,i
                PIECE   \{block}_1
\{at}_xm:   swap    d1
\{at}_xc:   move.b  $7FFF(a1),d1            ; the cut
                bpl.s   \{at}_xk
                and.b   #$7F,d1
                move.b  d1,FX_CUT(a3)
\{at}_xk:   swap    d1
\{at}_xg:   bra.w   ymxr_qmove
                ENDPIECE \{block}_1
                .endm

                PCUTROW ymxr_p0,pitchcut0,0
                PCUTROW ymxr_p1,pitchcut1,1
                PCUTROW ymxr_p2,pitchcut2,2
                PCUTROW ymxr_p3,pitchcut3,3

                PIECE   pitchcut_3
; ymxr_qcut: sets the cut of the pair at a6 to cut d0. a0 is the workspace. d0,
; d3 to d5 and a2 are clobbered.
ymxr_qcut:      cmp.b   PR_CUT(a6),d0
                beq.s   .done
                move.b  d0,PR_CUT(a6)
                moveq   #0,d3
                move.b  d0,d3
                move.w  PR_CYCLE(a6),d5
                move.w  PR_SHIFT(a6),d4
                lsr.w   d4,d5                   ; R
                moveq   #0,d0
                tst.w   d3
                bne.s   .index
                move.w  d5,d3                   ; cut 0: rows 0 to R - 1
                subq.w  #1,d3
                bra.s   .rows
.index:         movea.l WS_TUNE(a0),a2
                adda.l  TF_CUTS(a2),a2
                lsl.w   #3,d3
                adda.w  d3,a2
                move.w  -4(a2),d0               ; F and L, the low words of
                move.w  (a2),d3                 ; two longs (cut.S)
.rows:          movea.l PR_LEVELS(a6),a2
                adda.w  d3,a2
                move.b  (a2),d4                 ; the level of row L
                cmp.b   -1(a2),d4
                seq     PR_SAME2(a6)
                suba.w  d3,a2
                cmp.b   (a2,d0.w),d4
                seq     PR_SAME(a6)
                move.w  d3,d4
                addq.w  #1,d4
                cmp.w   d5,d4
                bne.s   .part
                tst.w   d0
                bne.s   .part
                moveq   #0,d4                   ; every row
.part:          move.w  PR_SHIFT(a6),d5
                subq.w  #3,d5                   ; as indexes in the list
                lsl.w   d5,d0
                lsl.w   d5,d3
                lsl.w   d5,d4
                movem.w d0/d3-d4,PR_FIRST(a6)   ; to PR_NEXT
.done:          rts

; ymxr_qfill: fills the chain of the pair a6 that does not run, for the cut of
; the pair, and makes it the one that runs. The registers are those of PFILL
; (pitch.S), and the high word of d2 is kept. While PR_SWAP is not 0, two chains
; can be in use, and the third one is filled (pitch_wait.S).
ymxr_qfill:     add.w   d1,d1
                ENDPIECE pitchcut_3
                .if     YMXR_DEFER
                PIECE   pitchwait_8
                tst.b   PR_SWAP(a6)
                beq.s   .two
                move.b  #2,PR_SWAP(a6)
                bsr.w   ymxr_wthird
.two:
                ENDPIECE pitchwait_8
                .endif
                PIECE   pitchcut_8
                movem.l (a6),d3/a2-a5           ; PR_NOW to PR_OTHER
                move.l  a5,(a6)
                move.l  d3,PR_OTHER(a6)
                move.l  d3,CH_FROM(a5)
                adda.w  d2,a4                   ; the entry of the note
                adda.w  (a3,d1.w),a3            ; the detune
                move.w  CH_AIM(a5),d0           ; the aim of row L as it is
                move.w  CH_WORD(a5),(a5,d0.w)   ; without a cut
                ENDPIECE pitchcut_8
                .if     YMXR_DEFER
                PIECE   pitchwait_10
                move.w  CH_AIM2(a5),d0          ; and that of the row before it
                move.w  CH_WORD2(a5),(a5,d0.w)
                ENDPIECE pitchwait_10
                .endif
                PIECE   pitchcut_10
                jsr     (a2)
                move.w  #CH_NONE,CH_AIM(a5)
                move.l  PR_FIRST(a6),CH_FIRST(a5)       ; and CH_LAST
                move.w  PR_NEXT(a6),CH_NEXT(a5)
                beq.s   .whole
; Row F after row L.
                move.w  PR_LAST(a6),d0
                move.w  PR_FIRST(a6),d1
                move.b  PR_SAME(a6),d2
                lea     CH_ENTRY(a5),a2
                bsr.w   ymxr_qafter
                move.w  d3,CH_FINE(a5)
                move.w  PR_LAST(a6),d1
                move.w  (a4,d1.w),d1            ; the aim of row L
                move.w  d1,CH_AIM(a5)
                move.w  (a5,d1.w),CH_WORD(a5)
                move.w  d0,(a5,d1.w)
; The aim of the entry handler is that of row F, which can be row L.
                move.w  PR_FIRST(a6),d1
                move.w  (a4,d1.w),d1
                move.w  (a5,d1.w),CH_ENTRY+PX_AIM+2(a5)
.whole:
                ENDPIECE pitchcut_10
                .if     YMXR_DEFER
; Row L after the row before it. If the cut has one row, that is row L too.
                PIECE   pitchwait_11
                btst    #6,PR_FLAGS(a6)
                beq.s   .linked
                move.w  #CH_NONE,CH_AIM2(a5)
                .if     YMXR_BUFFERED
                move.w  #PITCH_AIM,d1           ; a hook can be left here, if
                move.w  d1,CH_ENTRY+PX_AIM(a5)  ; its start came in another
                move.w  d1,CH_END+PX_AIM(a5)    ; frame than in the model
                .endif
                move.w  PR_LAST(a6),d1
                cmp.w   PR_FIRST(a6),d1
                beq.s   .linked
                move.w  d1,d0
                subq.w  #4,d0
                move.b  PR_SAME2(a6),d2
                lea     CH_END(a5),a2
                bsr.w   ymxr_qafter
                move.w  d3,CH_FINE2(a5)
                move.w  PR_LAST(a6),d1
                move.w  -4(a4,d1.w),d3          ; the aim of the row before
                move.w  d3,CH_AIM2(a5)
                move.w  (a5,d3.w),CH_WORD2(a5)
                move.w  d0,(a5,d3.w)
                move.w  (a4,d1.w),d3
                move.w  (a5,d3.w),CH_END+PX_AIM+2(a5)
                move.w  PR_FIRST(a6),d1
                move.w  (a4,d1.w),d1
                cmp.w   CH_AIM2(a5),d1          ; row F can be that row
                bne.s   .linked
                move.w  d0,CH_ENTRY+PX_AIM+2(a5)
.linked:
                ENDPIECE pitchwait_11
                .endif
                PIECE   pitchcut_11
                lea     YM_SELECT.w,a2
                PLACE   a6,a3
                rts

; ymxr_qafter: writes the values of row d1 into the handler at a2, for a tick
; after row d0. d2 is not 0, a byte, if the two rows have one level. Returns
; the low word of its entry in d0, and the place of its fine half in the chain
; in d3. The other registers are those of ymxr_qvalues.
ymxr_qafter:    bsr.s   ymxr_qvalues
                tst.b   d2
                bne.s   .same
                move.w  2(a4,d0.w),d0           ; the coarse half of row d0
                cmp.w   (a5,d0.w),d4
                beq.s   .fine
                bcc.s   .both
                cmp.w   #PX_WRITE3+PX_VALUE,d3  ; a shorter period of a tone:
                bne.s   .both                   ; the fine half first
                move.l  d5,PX_WRITE2+PX_LONG(a2)
                move.l  d4,PX_WRITE3+PX_LONG(a2)
                moveq   #PX_WRITE2+PX_VALUE,d3
                moveq   #PX_WRITE2,d0
                bra.s   .entry
; The entries for the buzzer are one write before those for a tone, and so is
; the fine half.
.both:          moveq   #PX_WRITE2-PX_WRITE3-PX_VALUE,d0
                bra.s   .place
.fine:          moveq   #-PX_VALUE,d0
                bra.s   .place
.same:          moveq   #PX_AIM-PX_WRITE3-PX_VALUE,d0
.place:         add.w   d3,d0
.entry:         suba.l  a5,a2
                add.w   a2,d3
                add.w   a2,d0
                add.w   a5,d0
                rts

; ymxr_qvalues: writes the values of row d1 into the handler at a2: the coarse
; half and the fine half, and for the buzzer the shape after them. a4 is the
; list of the rows, a5 the chain and a6 the pair. Returns the long of the
; coarse half in d4, that of the fine half in d5, and the place of the fine
; half in the handler in d3.
ymxr_qvalues:   move.w  2(a4,d1.w),d4
                moveq   #8,d5
                eor.w   d4,d5
                move.l  -2(a5,d4.w),d4
                move.l  -2(a5,d5.w),d5
                btst    #1,PR_SHIFT+1(a6)       ; 5 for a tone, and 6
                bne.s   .buzzer
                move.l  d4,PX_WRITE2+PX_LONG(a2)
                move.l  d5,PX_WRITE3+PX_LONG(a2)
                moveq   #PX_WRITE3+PX_VALUE,d3
                rts
.buzzer:        move.l  d4,PX_WRITE1+PX_LONG(a2)
                move.l  d5,PX_WRITE2+PX_LONG(a2)
                move.w  d1,d3
                lsl.w   #3,d3
                move.l  PZ_SHAPE+2(a5,d3.w),PX_WRITE3+PX_LONG(a2)
                moveq   #PX_WRITE2+PX_VALUE,d3
                rts

; ymxr_qfine: writes the fine halves of the handlers before the rows, after a
; short fill of the chain at a5. d0, d3, a4 and a6 are clobbered.
ymxr_qfine:     movea.l CH_PAIR(a5),a6
                tst.w   PR_FLAGS(a6)
                bmi.s   .parted
                rts
.parted:        movea.l PR_ROWS(a6),a4
                move.w  CH_FIRST(a5),d0
                move.w  2(a4,d0.w),d0
                eori.w  #8,d0
                move.w  CH_FINE(a5),d3
                move.b  (a5,d0.w),(a5,d3.w)
                ENDPIECE pitchcut_11
                .if     YMXR_DEFER
                PIECE   pitchwait_12
                move.w  CH_LAST(a5),d0
                move.w  2(a4,d0.w),d0
                eori.w  #8,d0
                move.w  CH_FINE2(a5),d3
                move.b  (a5,d0.w),(a5,d3.w)
                ENDPIECE pitchwait_12
                .endif
                PIECE   pitchcut_12
                move.w  CH_ROW(a5),d0
                move.w  #CH_WHOLE+PX_WRITE3+PX_VALUE,d3
                btst    #1,PR_SHIFT+1(a6)
                beq.s   .put
                subq.w  #PX_WRITE3-PX_WRITE2,d3
.put:           move.w  2(a4,d0.w),d0
                eori.w  #8,d0
                move.b  (a5,d0.w),(a5,d3.w)
                rts

                .if     YMXR_BUFFERED=0
; ymxr_qbegin: starts a pitch source. The registers are those of ymxr_pbegin
; (pitch.S). The kept cut becomes the one that runs.
ymxr_qbegin:    sf      FX_RUN(a3)              ; no mapping
                sf      FX_LOK(a3)
                moveq   #-31,d0
                add.b   FX_TARGET(a3),d0        ; as in ymxr_pbegin
                add.b   d0,d0
                move.b  d0,FX_PITCHSEL(a3)
                movea.l a4,a6
                move.b  FX_CUT(a3),d0
                move.b  d0,FX_CRUN(a3)
                bsr     ymxr_qcut
                cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bne.s   .first
                btst    #5+16,d2                ; the reset of the place
                bne.s   .reset
                movea.l FX_PAIR(a3),a5
                move.l  a6,FX_PAIR(a3)
                move.l  (a5),-(sp)              ; the chain that runs
                bsr     ymxr_qfill
                move.l  (sp)+,CH_FROM(a5)
                lea     ymxr_qkeep(pc),a6
                bra.s   ymxr_qswap
.first:         move.b  #SHAPE_PITCH,FX_SHAPE(a3)
.reset:         move.l  a6,FX_PAIR(a3)
                bsr     ymxr_qfill
; ymxr_qzero: row F of the chain at a5, after row L (pitch.S, ymxr_pzero).
ymxr_qzero:     move.w  CH_NEXT(a5),d1
                bra.w   ymxr_pafter

; ymxr_qmove: another note, detune or cut for the pitch source that runs. The
; registers are those of ymxr_pmove (pitch.S).
ymxr_qmove:     cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bne.s   .none
                movea.l FX_PAIR(a3),a6
                tst.w   d2
                bmi.s   .coarse
                add.w   d1,d1
                movea.l (a6),a5
                movem.l PR_DETUNES(a6),a3/a4/a6 ; to PR_SHORT
                adda.w  d2,a4
                adda.w  (a3,d1.w),a3
                jsr     (a6)
                bra     ymxr_qfine
.coarse:        move.b  FX_CUT(a3),d0
                move.b  d0,FX_CRUN(a3)
                bsr     ymxr_qcut
                bsr     ymxr_qfill
                lea     ymxr_qchange(pc),a6
                bra.s   ymxr_qswap
.none:          rts
                .else
; ymxr_qbegin and ymxr_qmove: a start, and another note, detune or cut, for the
; advance. The registers are those of ymxr_pbegin and ymxr_pmove (pitch.S). Each
; appends a call to the code of the frame at a6, with the chain after it.
ymxr_qbegin:    sf      FX_RUN(a3)              ; no mapping
                sf      FX_LOK(a3)
                moveq   #-31,d0
                add.b   FX_TARGET(a3),d0        ; as in ymxr_pbegin
                add.b   d0,d0
                move.b  d0,FX_PITCHSEL(a3)
                sf      FX_BLOOK(a3)
                sf      FX_BSAFE(a3)
                .if     YMXR_DEFER
                clr.w   FX_BBANK(a3)
                .endif
                lsr.w   #1,d3
                movea.l WS_TUNE(a0),a5
                move.l  TF_PITCH+4(a5,d3.w),d0  ; its entry in the index
                add.l   d0,d0
                asr.l   #1,d0
                lea     DT_PAYLOAD(a5,d0.l),a5
                move.l  a5,FX_FIRST(a3)
                move.l  DT_ROWS-DT_PAYLOAD(a5),FX_ROWS(a3)
                bsr     ymxr_qbusy
                cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bne.s   .first
                btst    #5+16,d2                ; the reset of the place
                bne.s   .reset
                movea.l FX_PAIR(a3),a5
                move.l  a6,FX_PAIR(a3)
                move.l  (a5),-(sp)              ; the chain that runs
                .if     YMXR_DEFER
                movea.l (a5),a5
                cmp.b   #2,FX_DEFERS(a3)        ; a start waited (deferred.S)
                bne.s   .waited
                bsr.w   ymxr_qwaits
.waited:        move.w  a5,-(sp)
                bsr     ymxr_qfill
                move.w  (sp)+,CH_WAITS(a5)
                .else
                bsr     ymxr_qfill
                .endif
                move.l  (sp)+,CH_FROM(a5)
                move.w  #ymxr_qkept-ymxr_bbase,d0
                bra.s   ymxr_qemit
.first:         move.b  #SHAPE_PITCH,FX_SHAPE(a3)
.reset:         move.l  a6,FX_PAIR(a3)
                bsr     ymxr_qfill
                move.w  #ymxr_qfirst-ymxr_bbase,d0
                bra.s   ymxr_qemit
ymxr_qmove:     cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bne.s   .none
                movea.l FX_PAIR(a3),a4
                tst.w   d2
                bmi.s   .coarse
                movem.l PR_DETUNES(a4),a3/a5    ; and PR_NOTES
                add.w   d1,d1
                adda.w  (a3,d1.w),a3
                adda.w  d2,a5
                ECALL   ymxr_qshort
                move.l  PR_SHORT(a4),(a6)+
                move.l  a3,(a6)+
                move.l  a5,(a6)+
                move.l  (a4),(a6)+              ; PR_NOW
.none:          rts
.coarse:
                .if     YMXR_DEFER
                tst.b   FX_DEFERS(a3)
                beq.s   .follows
                bsr.w   ymxr_qfollow
.follows:
                .endif
                bsr.s   ymxr_qbusy
                bsr     ymxr_qfill
                move.w  #ymxr_qmoved-ymxr_bbase,d0
; ymxr_qemit: the end of both: jsr d16(a4) to the routine, whose distance from
; ymxr_bbase is d0, the chain at a5, and clr.b d16(a4) for the byte of the
; effect in ymxr_pbusy. That is the word on the stack, below a2 and a6.
ymxr_qemit:     move.w  (sp)+,d4
                movem.l (sp)+,a2/a6
                move.w  #$4EAC,(a6)+
                move.w  d0,(a6)+
                move.l  a5,(a6)+
                move.w  #$422C,(a6)+
                move.w  d4,(a6)+
                rts
; ymxr_qbusy: the kept cut becomes the running one of the effect a3 and of the
; pair at a4, which goes to a6. Leaves a2, a6 and the word for ymxr_qemit on the
; stack, and sets the byte of the effect in ymxr_pbusy.
ymxr_qbusy:     move.l  (sp)+,d5                ; where it returns
                movem.l a2/a6,-(sp)
                moveq   #0,d4
                move.b  FX_BFX(a3),d4           ; the effect
                lea     ymxr_pbusy(pc),a5
                st      (a5,d4.w)
                add.w   #(ymxr_pbusy-ymxr_bbase)&$FFFF,d4
                move.w  d4,-(sp)
                move.l  d5,-(sp)
                movea.l a4,a6
                move.b  FX_CUT(a3),d0
                move.b  d0,FX_CRUN(a3)
                bra     ymxr_qcut
; The reset of the place in a row that leaves the source as it is (pitch.S,
; ymxr_preset). d3 is the effect. If a start waits in the model, a tick can
; already have made it, and ymxr_qagain tests that.
ymxr_qzero:
                .if     YMXR_DEFER
                mulu    #FX_SIZE,d3
                lea     WS_FX(a0),a3
                adda.w  d3,a3
                tst.b   FX_PENDING(a3)
                beq.s   .first
                ECALL   ymxr_qagain
                move.l  a5,(a6)+
                bsr.s   ymxr_qwaits
                move.l  a5,(a6)+                ; that of the start
                rts
.first:
                .endif
                ECALL   ymxr_qfirst
                move.l  a5,(a6)+
                rts
                .if     YMXR_DEFER
; The chain of the start that waits, or that waited, on the record a3, in a5. It
; is 0 for a source that is not a pitch source. Only a5 is clobbered.
ymxr_qwaits:    cmp.b   #SHAPE_PITCH,FX_SHAPE+ARMOFF(a3)
                bne.s   .none
                movea.l FX_PAIR+ARMOFF(a3),a5
                tst.b   PR_SWAP(a5)
                beq.s   .now
                movea.l PR_OTHER(a5),a5         ; the pair that runs
                rts
.now:           movea.l (a5),a5
                rts
.none:          suba.l  a5,a5
                rts
                .endif

; The play call: the routines that the code of a frame calls (pitch.S). The
; first is a short fill, as ymxr_pfine is.
ymxr_qshort:    movea.l (sp)+,a1
                movem.l a3-a6,-(sp)
                movem.l (a1)+,a2-a5
                jsr     (a2)
                bsr     ymxr_qfine
                bra.w   ymxr_pplayed
; ymxr_qfirst: row F of a chain. ymxr_qmoved: the row that comes next, after
; another note, detune or cut. ymxr_qkept: that of another source.
ymxr_qfirst:    bsr.w   ymxr_qplay
                move.w  CH_NEXT(a5),d1
                bra.w   ymxr_pafter
ymxr_qmoved:    bsr.w   ymxr_qplay
                lea     ymxr_qchange(pc),a6
                bra.w   ymxr_qswap
ymxr_qkept:     bsr.w   ymxr_qplay
                lea     ymxr_qkeep(pc),a6
                bra.w   ymxr_qswap
                .if     YMXR_DEFER
; ymxr_qagain: row F of the chain that runs in the model, if the timer runs in
; it. If not, a tick has made the start that waits, and it is row F of the chain
; of that start, which comes after the first one. If that is 0, the timer goes on
; at its row.
ymxr_qagain:    bsr.w   ymxr_qplay
                addq.l  #4,a1
                lea     .row(pc),a6
                bra.w   ymxr_qswap
.row:           movea.l a5,a6
                bsr.s   ymxr_qruns
                bcs.s   .runs
                move.l  -4(a1),d1
                beq.s   .none
                movea.l d1,a5
                movea.l CH_PAIR(a5),a4
                movea.l PR_ROWS(a4),a4
.runs:          move.w  CH_FIRST(a5),d1
                bra.w   ymxr_qindex
.none:          moveq   #0,d1
                rts
; ymxr_qother: row F of the chain of a start that waits while a source that is
; not a pitch source runs, if a tick has made that start (pitch_row.S,
; ymxr_wreset). The test comes at the end of the code of the frame, after the
; reset of the source that runs. A tick after that reset does not make the
; start. a5 is where the code of the frame ends.
ymxr_qother:    movea.l (sp)+,a1
                move.l  a5,-(sp)
                move.l  a1,-(sp)                ; for ymxr_qplay
                lea     .end(pc),a5
                jmp     4(a1)
.end:           bsr.w   ymxr_qplay
                lea     .back(pc),a1
                lea     .row(pc),a6
                bra.w   ymxr_qswap
.back:          movea.l (sp)+,a5
                jmp     (a5)
.row:           movea.l a5,a6
                bsr.s   ymxr_qruns
                bcc.s   .none
                move.w  CH_FIRST(a5),d1
                bra.w   ymxr_qindex
.none:          moveq   #0,d1
                rts
; ymxr_qruns: C is set if the timer runs in the chain at a6. Returns the low word
; of its handler in d0. d1 and d3 are clobbered.
ymxr_qruns:     move.w  2(a3),d0
                .if     YMXR_PERF
; The vector of a pitch source has the head of the effect.
                moveq   #-PHEAD_ROW,d1
                add.l   a3,d1
                move.l  a6,-(sp)
                movea.w PHEAD_VECTOR(a3),a6
                sub.l   (a6),d1
                movea.l (sp)+,a6
                bne.s   .other
                .endif
                move.w  d0,d1
                sub.w   a6,d1
                sub.w   #CH_END,d1
                move.l  a6,-(sp)
                movea.l CH_PAIR(a6),a6
                move.w  PR_CYCLE(a6),d3
                movea.l (sp)+,a6
                sub.w   #CH_END,d3
                cmp.w   d3,d1
                rts
                .if     YMXR_PERF
.other:         tst.w   d1                      ; C clear
                rts
                .endif
                .endif
; ymxr_qplay: goes on after its call with the chain in a5, the list of its rows
; in a4, PLACE in a3 and YM_SELECT in a2. That code returns to ymxr_pplayed.
ymxr_qplay:     movea.l (sp)+,a2
                movea.l (sp)+,a1                ; the chain, after the call
                movem.l a3-a6,-(sp)
                movea.l (a1)+,a5
                movea.l CH_PAIR(a5),a6
                movea.l PR_ROWS(a6),a4
                PLACE   a6,a3
                pea     ymxr_pplayed(pc)
                move.l  a2,-(sp)
                lea     YM_SELECT.w,a2
                rts
                .endif

; ymxr_qswap: the timer goes on in the chain at a5, at the row that the routine
; at a6 finds: ymxr_qchange or ymxr_qkeep. a3 is PLACE and a4 the list of the
; rows. The routine returns with Z clear if a tick came in the meantime. It
; then runs again with the timer masked, and the ticks of the other timers go
; on.
ymxr_qswap:     move.l  a6,-(sp)
                jsr     (a6)
                beq.s   .done
                .if     YMXR_PERF
                movea.w PHEAD_VECTOR(a3),a6
                MASKOF  a6,d5,a2
                .else
                MASKOF  a3,d5,a2
                .endif
                MASK    d5,(a2),d4
                movea.l (sp),a6
                move.w  d5,-(sp)
                move.w  a2,-(sp)
                lea     YM_SELECT.w,a2
                jsr     (a6)
                UNMASKP d1,a3
.done:          addq.l  #4,sp
                lea     YM_SELECT.w,a2
                rts

; ymxr_qrow: finds the row that the timer plays next in the chain that runs
; before the one at a5. Returns the low word of the running handler in d0, the
; index of the row in d1, a long, and that chain in a6. C is set for its whole
; handler.
ymxr_qrow:      movea.l CH_FROM(a5),a6
ymxr_qrowof:    move.w  2(a3),d0                ; in the chain at a6
ymxr_qrowin:    moveq   #0,d1
                move.w  d0,d1
                sub.w   a6,d1
                bmi.s   .before
                lsr.w   #3,d1
                and.w   #$FFFC,d1
                rts
.before:        cmp.w   #CH_ENTRY,d1
                blt.s   .whole
                move.w  CH_FIRST(a6),d1
                rts
.whole:         cmp.w   #CH_WHOLE,d1
                blt.s   .end
                move.w  CH_ROW(a6),d1
                ori.b   #1,ccr
                rts
.end:           move.w  CH_LAST(a6),d1
                rts

; ymxr_qinside: row d1 becomes row F if it is outside the cut of the chain.
ymxr_qinside:   cmp.w   CH_FIRST(a5),d1
                bcs.s   .first
                cmp.w   CH_LAST(a5),d1
                bls.s   .in
.first:         move.w  CH_FIRST(a5),d1
.in:            rts

; ymxr_qkeep: a start without a reset of the place. The source goes on at the
; row with the number of the row where the running one is, modulo its rows, or
; at row F if that is outside the cut (SPEC.md 1.8.4). The frame writes the
; period of the row before it.
;
; In the buffered player a tick can have made a start that waited before this
; row. The running one is then the source of that start.
ymxr_qkeep:
                .if     YMXR_BUFFERED&YMXR_DEFER
                movea.l CH_FROM(a5),a6
                bsr.w   ymxr_qruns
                bcs.s   .runs
                move.l  (a3),d1
                move.w  CH_WAITS(a5),d1
                movea.l d1,a6
.runs:          bsr.s   ymxr_qrowin
                .else
                bsr.s   ymxr_qrow
                .endif
                movea.l CH_PAIR(a6),a6
                move.w  PR_SHIFT(a6),d3
                movea.l CH_PAIR(a5),a6
                sub.w   PR_SHIFT(a6),d3
                beq.s   .alike
                bcc.s   .tone
                add.w   d1,d1                   ; from 4 bytes a row to 8
                bra.s   .alike
.tone:          lsr.w   #1,d1                   ; and from 8 to 4
.alike:         move.w  PR_CYCLE(a6),d3
                lsr.w   #3,d3                   ; the end of its list
                divu    d3,d1
                swap    d1
                bsr.s   ymxr_qinside
                bra.s   ymxr_qindex

; ymxr_qchange: another note, detune or cut. With the same cut the timer goes
; on at the same row, after the row before it. With another one it goes on in
; the whole handler, and so it does if that has not played yet.
;
; In the buffered player a deferred start can come in another frame than in the
; model, if the play call is late (doc/buffered.md). The running handler is then
; in another chain. A row outside the cut becomes row F.
ymxr_qchange:   bsr.w   ymxr_qrow
                bcs.s   .whole
                move.l  CH_FIRST(a5),d3
                cmp.l   CH_FIRST(a6),d3         ; and CH_LAST
                .if     YMXR_BUFFERED&YMXR_DEFER
                bne.s   .whole
                bsr.s   ymxr_qinside
                bra.s   ymxr_qindex
                .else
                beq.s   ymxr_qindex
                .endif
.whole:         bsr.s   ymxr_qinside
                bsr.s   ymxr_qwhole
                move.w  sr,d1
                move.w  #$2700,sr
                cmp.w   2(a3),d0
                bne.s   ymxr_qlate
                move.l  a2,(a3)
                bra.s   ymxr_qdone

; ymxr_qindex: aims the timer at row d1 of the chain at a5, an index in the
; list, and writes the period of the row before it. That is row L for row F.
ymxr_qindex:    cmp.w   CH_FIRST(a5),d1
                bne.s   .row
                move.w  CH_NEXT(a5),d1
.row:           PBEFORE
                move.w  sr,d1
                move.w  #$2700,sr
                cmp.w   2(a3),d0
                bne.s   ymxr_qlate
                PWRITE
ymxr_qdone:     move.w  d1,sr
                moveq   #0,d1
                rts
ymxr_qlate:     move.w  d1,sr
                moveq   #1,d1
                rts

; ymxr_qwhole: makes the whole handler of the chain at a5 play row d1, an index
; in the list a4. Returns this handler in a2 and the pair in a6. d1 and d3 to d5
; are clobbered.
ymxr_qwhole:    move.w  d1,CH_ROW(a5)
                movea.l CH_PAIR(a5),a6
                lea     CH_WHOLE(a5),a2
                bsr     ymxr_qvalues
                move.w  d1,d3
                move.w  (a4,d1.w),d1            ; its aim is that of the row
                move.w  (a5,d1.w),PX_AIM+2(a2)
                ENDPIECE pitchcut_12
                .if     YMXR_DEFER
; For row L of a source from which a start is deferred, the aim is the one with
; the hook (pitch_wait.S).
                PIECE   pitchwait_1
                btst    #6,PR_FLAGS(a6)
                beq.s   .aimed
                move.w  #PITCH_AIM,d1
                cmp.w   CH_LAST(a5),d3
                bne.s   .aim
                move.w  #PX_TOEND,d1
                cmp.w   CH_FIRST(a5),d3
                bne.s   .aim
                move.w  #PX_TOENTRY,d1
.aim:           move.w  d1,PX_AIM(a2)
.aimed:
                ENDPIECE pitchwait_1
                .endif
                PIECE   pitchcut_7
                rts

                ENDPIECE pitchcut_7
