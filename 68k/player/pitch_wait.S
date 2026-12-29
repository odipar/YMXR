; pitch_wait.S - a deferred start from or to a pitch source, for a bound tune of
; version 13 (SPEC.md 4.8, pitch_cut.S).
;
; The tick that plays the last row of the running source goes to the installer of
; the effect, which performs the start (deferred.S). These parts differ for a
; pitch source:
;
; - The hook in a pitch source. Row L is played by the end handler, or by the
;   entry handler if the cut has one row. The aim there comes after the writes,
;   and the hook replaces its first word with a branch. That goes to a jump at
;   the end of the handler, and the jump goes to the installer. In row L the
;   whole handler goes on at the same aim (pitch_cut.S, ymxr_qwhole).
; - The start of a pitch source. The arming fills a chain that does not run,
;   with the note and the detune of its row. The handler for the installer is
;   the whole handler of that chain, at the row where the source begins. So the
;   first tick after the switch writes the complete period.
; - A deferred start of the pair that runs. Up to the switch the running chain
;   stays PR_NOW, PR_OTHER is the armed one, and PR_SWAP is below 0. Another
;   deferred start can replace this one, so such a pair has a third chain, and
;   each fill in that time writes the third one.
;
; Everything else is as for the other sources. In the buffered player the
; advance fills the chain, and the code of the frame writes the installer and
; the hook. The model of the timer performs the switch in the record (buffer.S,
; ymxr_mperf).
;
; Init writes calls of this file over some instructions of the frame code, of
; deferred.S and of buffer.S, and for every other tune the instructions
; themselves (ymxr_waim). This code is in the block pitchwait, and for an effect
; in pitchwait0 to pitchwait3 (doc/LINKER.md).

; PWAITFX: the calls that init aims here for effect \i.
;
; \at_wa: a row that defers a start (effect.S, _defer). It reads the note and
; the detune of the row. Twice the note goes into the high word of d2, and the
; number of the detune into that of d3.
;
; \at_wv: the test of an effect for the sync of a voice (pitch.S, PITCHVOICE). A
; tick can have performed a start that was pending, and the record then becomes
; that of the new source. This is not in the buffered player, whose model
; updates the record.
                .macro  PWAITFX at,block,i
                PIECE   \{block}_1
\{at}_wa:       swap    d2
\{at}_wh:       move.b  $7FFF(a1),d2            ; the note
                lsl.w   #8,d2
\{at}_wl:       move.b  $7FFF(a1),d2
                add.w   d2,d2
                swap    d2
                move.w  d1,d0                   ; the count column
                moveq   #0,d1
\{at}_wd:       move.b  $7FFF(a1),d1            ; the detune
                swap    d3
                move.w  d1,d3
                swap    d3
                move.w  d0,d1
                lea     \i*FX_SIZE+WS_FX(a0),a3
                bra.w   ymxr_warm
                .if     YMXR_BUFFERED=0
\{at}_wv:       tst.b   \i*FX_SIZE+WS_FX+FX_PENDING(a0)
                beq.s   \{at}_wt
                movem.l d4-d5/a3,-(sp)
                moveq   #\i,d4
                bsr.w   ymxr_pend0
                movem.l (sp)+,d4-d5/a3
\{at}_wt:       cmp.b   #SHAPE_PITCH,\i*FX_SIZE+WS_FX+FX_SHAPE(a0)
                bra.w   \{at}_voice+6
                .endif
                .if     YMXR_PERF
; With the monitor the jump of a chain goes here. The head of the effect gets
; the handler of the new source, which the arming writes. Init writes the other
; two addresses.
\{at}_wj:       move.l  #0,($12345678).l
                jmp     ($12345678).l
                .endif
                ENDPIECE \{block}_1
                .endm

                PWAITFX ymxr_p0,pitchwait0,0
                PWAITFX ymxr_p1,pitchwait1,1
                PWAITFX ymxr_p2,pitchwait2,2
                PWAITFX ymxr_p3,pitchwait3,3

                PIECE   pitchwait_2
                .if     YMXR_BUFFERED
; ymxr_warm: arms a deferred start as ymxr_arm does (deferred.S), with the note
; and the detune in the high words of d2 and d3. a3 is the record and d4 the
; effect.
;
; For a pitch source ymxr_wplace has set the byte of the effect in ymxr_pbusy.
; The code of the frame clears it after the arming. Up to then the advance does
; not fill another chain of this effect (pitch.S, PITCHFREE).
ymxr_warm:      move.l  a3,-(sp)
                bsr     ymxr_arm
                movea.l (sp)+,a3
                bne.s   .done                   ; the timer is stopped
                cmp.b   #SHAPE_PITCH,FX_SHAPE+ARMOFF(a3)
                bne.s   .pending
                moveq   #0,d4
                move.b  FX_BFX(a3),d4           ; the effect
                add.w   #(ymxr_pbusy-ymxr_bbase)&$FFFF,d4
                move.w  #$422C,(a6)+            ; clr.b d16(a4)
                move.w  d4,(a6)+
.pending:       moveq   #0,d0
.done:          rts
                .else
; ymxr_warm: arms a deferred start as ymxr_arm does (deferred.S), with the note
; and the detune in the high words of d2 and d3. a3 is the record and d4 the
; effect. If another start is pending, ymxr_arm masks the timer, so the chain is
; filled before that. For a third chain PR_SWAP is then 2 (ymxr_wturn).
ymxr_warm:      cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bne.s   .new
                movea.l FX_PAIR(a3),a4          ; for the number of its rows
                move.l  PR_DATA(a4),FX_FIRST(a3)
.new:           move.w  d3,d0
                lsl.w   #3,d0
                cmpi.l  #TAG_PITCH,WS_SOURCES-4(a0,d0.w)
                bne     ymxr_arm
                tst.b   FX_PENDING(a3)
                beq.s   .arm
                movea.l WS_SOURCES-8(a0,d0.w),a6
                move.w  d4,d0
                lsl.w   #2,d0
                movea.l (a6,d0.w),a6            ; the pair of the effect
                tst.b   PR_SWAP(a6)
                beq.s   .fill
                tst.l   PR_THIRD(a6)            ; none: play came too early, and
                beq.s   .arm                    ; ymxr_arm fills the armed one
.fill:          movem.l d1/d3-d4/a3,-(sp)
                swap    d3
                move.w  d3,-(sp)
                bsr.s   ymxr_wchain
                addq.l  #2,sp
                movem.l (sp)+,d1/d3-d4/a3
                bset    #31,d3                  ; the chain is filled
.arm:           move.b  FX_MAP(a3),-(sp)        ; a pitch source has no mapping
                move.l  a3,-(sp)
                sf      FX_MAP(a3)
                bsr     ymxr_arm
                movea.l (sp)+,a3
                move.b  (sp)+,FX_MAP(a3)
                tst.w   d0
                rts
                .endif

; ymxr_wchain: fills the chain of the pair a6 that does not run, for the kept cut
; of the record a3. The detune is the word on the stack above the address of the
; return, and the note is in the high word of d2. d0, d1, d3 to d5 and a2 to a5
; are clobbered.
ymxr_wchain:    move.b  FX_CUT(a3),d0
                bsr     ymxr_qcut
                move.w  4(sp),d1
                swap    d2
                bsr     ymxr_qfill
                swap    d2
                rts

; Three calls that ymxr_arm makes, each in place of one or two instructions. d6
; is the effect.
;
; ymxr_wrows: the first row of the new source, in a4.
ymxr_wrows:     movea.l WS_SOURCES-8(a0,d3.w),a4
                cmpi.l  #TAG_PITCH,WS_SOURCES-4(a0,d3.w)
                bne.s   .done
                move.w  d6,d0
                lsl.w   #2,d0
                movea.l (a4,d0.w),a4            ; the pair of the effect
                move.l  a4,FX_PAIR+ARMOFF(a3)
                movea.l PR_DATA(a4),a4
.done:          rts

                .if     YMXR_BUFFERED
; ymxr_wplace: the row where the new source begins, d3. d0 is its tag. For a
; pitch source this fills the chain, adds the head of the arming to the code and
; goes on at the installer. The detune is on the stack of ymxr_arm.
ymxr_wplace:    move.l  d3,FX_APLACE(a3)
                cmpi.l  #TAG_PITCH,d0
                beq.s   .pitch
                rts
.pitch:         addq.l  #4,sp
                sf      FX_AMAP(a3)             ; a pitch source has no mapping
                lea     ymxr_pbusy(pc),a5
                st      (a5,d6.w)
                move.w  (sp),d0
                movem.l a2-a4/a6,-(sp)
                movea.l FX_PAIR+ARMOFF(a3),a6
                move.w  d0,-(sp)
                bsr.s   ymxr_wchain
                addq.l  #2,sp
                movea.l 4(sp),a3
                bsr.s   ymxr_wready
                movea.l a2,a5
                movem.l (sp)+,a2-a4/a6
                sf      FX_BLOOK+ARMOFF(a3)     ; as in ymxr_pbegin
                sf      FX_BSAFE+ARMOFF(a3)
                bsr     ymxr_eparm
                .if     YMXR_PERF
; The vector gets the head of the effect, whose jump has the handler. If the
; running source is a pitch source, the tick of the switch writes that.
                lea     ymxr_at_wj(pc),a1
                move.w  d6,d0
                add.w   d0,d0
                adda.w  (a1,d0.w),a1
                addq.l  #2,a1
                move.w  #$23FC,d0               ; move.l #handler,(xxx).l
                move.w  d0,(a6)+
                move.l  a5,(a6)+
                move.l  a1,(a6)+
                movea.l FX_PAIR+ARMOFF(a3),a1
                movea.l PR_PLACE(a1),a1
                cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                beq.s   .head
                move.w  d0,(a6)+
                move.l  a5,(a6)+
                move.l  a1,(a6)+
.head:          lea     -PHEAD_ROW(a1),a5
                .endif
                move.w  #$297C,(a6)+            ; move.l #handler,ymxr_parmh(a4)
                move.l  a5,(a6)+
                move.w  #ymxr_parmh-ymxr_bbase,(a6)+
                lea     ymxr_timers(pc),a1
                move.w  d6,d5
                lsl.w   #3,d5
                adda.w  d5,a1                   ; the timer of the effect
                bra     ymxr_arm_put
                .else
; ymxr_wfill: the bank for the new source, d4. d0 is its tag. For a pitch source
; this writes the mirror and the chain, and goes on at the installer. a6 is the
; timer of the effect.
ymxr_wfill:     cmpi.l  #TAG_PITCH,d0
                beq.s   .pitch
                move.w  d4,FX_ABANK(a3)
                rts
.pitch:         move.l  a6,(sp)                 ; over the address of the return
                move.l  a4,FX_FIRST+ARMOFF(a3)
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS+ARMOFF(a3)
                movea.l FX_PAIR+ARMOFF(a3),a6
                move.w  6(sp),d0                ; the detune (ymxr_arm), or
                bmi.s   .filled                 ; the chain is filled
                move.l  a3,-(sp)
                move.w  d0,-(sp)
                bsr.s   ymxr_wchain
                addq.l  #2,sp
                movea.l (sp)+,a3
.filled:        bsr.s   ymxr_wready
                movea.l a2,a5
                .if     YMXR_PERF
; The vector gets the head of the effect, whose jump has the handler. If the
; running source is a pitch source, the tick of the switch writes that.
                lea     ymxr_at_wj(pc),a4
                move.w  d6,d0
                add.w   d0,d0
                adda.w  (a4,d0.w),a4
                move.l  a5,2(a4)
                movea.l PR_PLACE(a6),a5
                cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                beq.s   .head
                move.l  2(a4),(a5)
.head:          lea     -PHEAD_ROW(a5),a5
                .endif
                movea.l (sp)+,a6
                bra     ymxr_arm_armed
                .endif

; ymxr_wready: the mirror of the record a3 for a start of the pair at a6, whose
; chain is filled. Returns the handler for the installer in a2: the whole
; handler of that chain, at the row FX_APLACE. d0, d1, d3 to d5, a4 and a5 are
; clobbered.
ymxr_wready:    move.b  #SHAPE_PITCH,FX_SHAPE+ARMOFF(a3)
                moveq   #-31,d0                 ; as in ymxr_pbegin
                add.b   FX_TARGET(a3),d0
                add.b   d0,d0
                move.b  d0,FX_PITCHSEL+ARMOFF(a3)
                movea.l (a6),a5
; If the running source has the same pair, its chain stays PR_NOW up to the
; switch (ymxr_wturn).
                sf      PR_SWAP(a6)
                cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bne.s   .idle
                cmpa.l  FX_PAIR(a3),a6
                bne.s   .idle
                st      PR_SWAP(a6)
                bsr.s   ymxr_wswap
.idle:          movea.l PR_ROWS(a6),a4
                move.w  FX_APLACE+2(a3),d1
                move.w  PR_SHIFT(a6),d0
                subq.w  #3,d0
                lsl.w   d0,d1                   ; as an index in the list
                bra     ymxr_qwhole

; ymxr_wswap: PR_NOW and PR_OTHER of the pair at a6 change places. ymxr_wthird:
; PR_OTHER and PR_THIRD do, if the pair has a third chain. The rows of a tune
; use the third one only for a pair that has it (SPEC.md 6.2, rule 7(d)). If a
; host calls play faster than the rate of the tune, a start can still wait at a
; later row, and a pair of two chains comes here too.
ymxr_wswap:     move.l  (a6),-(sp)
                move.l  PR_OTHER(a6),(a6)
                move.l  (sp)+,PR_OTHER(a6)
                rts
ymxr_wthird:
                .if     YMXR_BUFFERED=0
                tst.l   PR_THIRD(a6)
                beq.s   .two
                .endif
                move.l  PR_OTHER(a6),-(sp)
                move.l  PR_THIRD(a6),PR_OTHER(a6)
                move.l  (sp)+,PR_THIRD(a6)
.two:           rts

; ymxr_wturn: the chains of the pair at a6 after the switch to it. If the pair
; ran before, the armed chain becomes PR_NOW, and the next fill writes the one
; that was free. PR_SWAP is 2 if a fill has already written that chain, which is
; then PR_NOW, for a start that ymxr_arm has yet to arm. The other chain that
; does not run becomes PR_THIRD.
ymxr_wturn:     tst.b   PR_SWAP(a6)
                beq.s   .done
                bpl.s   .filled
                bsr.s   ymxr_wswap
.filled:        sf      PR_SWAP(a6)
                bra.s   ymxr_wthird
.done:          rts

                .if     YMXR_BUFFERED
; ymxr_wsite: d5 is the shape of the running source, a byte, and becomes twice
; the shape, a word. For a pitch source this goes on at the hook, with the
; running chain in a5, and in a4 the place of the hook in it and the branch.
ymxr_wsite:     ext.w   d5
                add.w   d5,d5
                cmp.w   #2*SHAPE_PITCH,d5
                beq.s   .pitch
                rts
.pitch:         addq.l  #4,sp
                movea.l FX_PAIR(a3),a5
                movea.l (a5),a5
                lea     ymxr_whooks(pc),a4
                move.w  CH_FIRST(a5),d0
                cmp.w   CH_LAST(a5),d0
                bne.s   .site
                addq.l  #4,a4
.site:          bra     ymxr_arm_hsite
ymxr_whooks:    dc.w    CH_END+PX_AIM,PX_HOOKW,CH_ENTRY+PX_AIM,PX_HOOKW

; ymxr_wvalue: the values for ymxr_ptailp, from 2 bytes after a6 on, if the
; running source of the record a3 is a pitch source. d0 is the time from the play
; call to the next tick of its row L in the model, and d5 its prescaler. Every
; register is kept.
ymxr_wvalue:    cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bne.s   .done
                movem.l d0-d1/a4-a5,-(sp)
                movea.l FX_PAIR(a3),a4
                movea.l (a4),a5
                move.l  a5,2(a6)                ; the chain that runs
                moveq   #0,d1
                move.b  FX_AC(a3),d1
                subq.b  #1,d1
                addq.w  #1,d1                   ; its count, 256 for 0
                move.w  d1,6(a6)
                divs    d5,d0
                move.w  d0,8(a6)                ; and that time, in counts
                movem.l (sp)+,d0-d1/a4-a5
.done:          rts

; ymxr_ptailp: the end of an arming while a pitch source runs, if a tick of its
; row L is near the play call in the model (pitch_row.S, ymxr_wnear). Its
; handlers do not count the passes, so this finds the time to the next tick of
; row L, from the row that comes next and the data register of the timer. Less
; the time in the model, that is near one of these:
;
; - a pass: the tick has run, and the call makes the start;
; - 0: the tick has yet to come, and the call writes the hook;
; - minus a pass: the tick of row L before it has yet to come as well. The ticks
;   up to that one run here first (buffer.S, ymxr_pnpass), and then comes the
;   hook.
;
; This is right if the arming comes less than half a pass early or late. A pass
; is at most 64 rows of 256 counts, so twice a pass needs a long.
;
; The values are those of ymxr_ptailn (buffer.S), a branch over the rest, the
; chain that runs, the count of the timer, and the time from the play call to
; the next tick, in counts of the timer. The pass count is not used. From the
; read of the place up to the hook the MFP masks the ticks of this timer, and
; those of the other timers go on.
ymxr_ptailp:    movea.l (sp)+,a1
                movem.l d2/d6-d7/a3/a5-a6,-(sp)
                movea.l 2(a1),a2                ; the installer
                move.l  ymxr_parmh-ymxr_bbase(a4),INST_VEC(a2)
                move.b  6(a1),INST_CNT(a2)
                move.w  8(a1),d1
                move.b  7(a1),0(a2,d1.w)        ; the select
                move.w  10(a1),INST_SKIP(a2)
                movea.l 12(a1),a3               ; the hook's address
                move.l  a3,INST_BACKA(a2)
                move.w  (a3),INST_BACKW(a2)     ; the word the hook replaces
                move.w  18(a1),d1
                move.w  16(a1),0(a0,d1.w)       ; FX_HOOKW
                movea.l 22(a1),a6
                movea.l CH_PAIR(a6),a3
                move.w  PR_SHIFT(a3),d4
                subq.w  #3,d4
                PLACE   a3,a3
                move.w  CH_LAST(a6),d6
                sub.w   CH_FIRST(a6),d6
                lsr.w   d4,d6
                addq.w  #1,d6                   ; the rows of the cut
                mulu    26(a1),d6               ; a pass, in counts
                moveq   #0,d0
                move.b  (a1),d0                 ; the effect's offset
                lea     ymxr_pntab-ymxr_bbase(a4),a5
                adda.w  d0,a5
                move.b  2(a5),d2                ; every bit but the timer's
                movea.w (a5),a2                 ; its pending register
                movea.w 4(a5),a5                ; its data register
                ori.w   #$0700,sr
                move.b  8(a2),d7
ymxr_ptmask     equ     *                       ; (the rig: a write of A)
                and.b   d2,8(a2)                ; the timer masked,
                move.w  24(sp),sr               ; at the level of the call
                not.b   d2                      ; the bit of the timer
                and.b   d2,d7                   ; and that bit as it was
                bsr     ymxr_qrowof
                move.w  CH_LAST(a6),d3
                sub.w   d1,d3
                asr.w   d4,d3                   ; the rows from it to row L
                muls    26(a1),d3
.read:          moveq   #0,d1
                move.b  (a2),d5
                move.b  (a5),d1
                move.b  (a2),d0
                eor.b   d5,d0
                and.b   d2,d0
                bne.s   .read                   ; a tick in the meantime
                subq.b  #1,d1
                add.l   d1,d3
                and.b   d2,d5
                beq.s   .none
                moveq   #0,d0
                move.w  26(a1),d0
                sub.l   d0,d3                   ; a latched tick comes first
.none:          move.w  28(a1),d0
                ext.l   d0
                sub.l   d0,d3                   ; twice the time that it comes
                add.l   d3,d3                   ; later than in the model
                cmp.l   d6,d3
                bge.s   .came
                neg.l   d6
                cmp.l   d6,d3
                bge.s   .hook
; The tick of row L a pass earlier has yet to come as well. The ticks up to it
; run here, until the timer is aimed as that one aims it.
                movem.l a1-a2,-(sp)
                moveq   #0,d4
                move.b  (a1),d4
                lea     ymxr_timers-ymxr_bbase(a4),a1
                adda.w  d4,a1
                move.w  CH_END+PX_AIM+2(a6),d1
                move.w  CH_LAST(a6),d0
                cmp.w   CH_FIRST(a6),d0
                bne.s   .rows
                move.w  CH_ENTRY+PX_AIM+2(a6),d1        ; a cut of one row
.rows:          lea     2(a3),a2
                move.w  32(sp),d5               ; the level of the call
                swap    d5
                jsr     ymxr_pnpass-ymxr_bbase(a4)
                movem.l (sp)+,a1-a2
.hook:          movea.l 12(a1),a3
                move.w  16(a1),(a3)             ; the hook
                bra.s   .back
.came:          addq.b  #1,WS_NARM(a0)          ; the start at play
                moveq   #0,d1
                move.b  (a1),d1
                move.l  a1,-(sp)
                movea.l 2(a1),a1
                ori.w   #$0700,sr
                jsr     ymxr_pstart-ymxr_bbase(a4)
                movea.l (sp)+,a1
ymxr_ptback     equ     *                       ; (the rig: a write of A)
.back:          or.b    d7,8(a2)                ; the timer's bit as it was
                movem.l (sp)+,d2/d6-d7/a3/a5-a6
                move.w  (sp)+,sr
                jmp     20(a1)
                .else
; ymxr_whook: the running handler, in a5. For a pitch source this goes on at the
; hook, with its place in a2 and the branch in d4.
ymxr_whook:     cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                beq.s   .pitch
                movea.w (a6),a5
                movea.l (a5),a5
                rts
.pitch:         addq.l  #4,sp
                movea.l FX_PAIR(a3),a5
                movea.l (a5),a5                 ; the chain that runs
                lea     CH_END+PX_AIM(a5),a2
                move.w  CH_FIRST(a5),d0
                cmp.w   CH_LAST(a5),d0
                bne.s   .site
                lea     CH_ENTRY+PX_AIM(a5),a2
.site:          move.w  #PX_HOOKW,d4
                bra     ymxr_arm_hook

; ymxr_wpend: the end of ymxr_pend after a switch. No tick makes that switch
; again, and none reads the record. So this updates it at the interrupt level of
; the caller, which is on the stack.
ymxr_wpend:     move.w  (sp),sr
                bsr     ymxr_take
                bra     ymxr_pend_done

; ymxr_wtake: the update of the record a3 after the switch (deferred.S,
; ymxr_take). The branch here is over its first instruction.
ymxr_wtake:     move.b  FX_SHAPE+ARMOFF(a3),FX_SHAPE(a3)
                bsr     ymxr_take+6
                cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bne.s   ymxr_wturned
                move.l  a6,-(sp)
                movea.l FX_PAIR(a3),a6
                bsr.s   ymxr_wturn
                movea.l (sp)+,a6
ymxr_wturned:   rts
                .endif

                .if     YMXR_BUFFERED=0
; ymxr_wmove: ymxr_qmove for an effect that defers a start (pitch_cut.S,
; PCUTROW), after the update of the record as above. If the start still waits,
; play came too early (ymxr_wthird), and the note is that of the source to come.
; The running one then keeps its note, its detune and its cut.
ymxr_wmove:     tst.b   FX_PENDING(a3)
                beq     ymxr_qmove
                move.l  a3,d4
                sub.l   a0,d4
                sub.w   #WS_FX,d4
                divu    #FX_SIZE,d4             ; the effect
                bsr     ymxr_pend0
                beq     ymxr_qmove
                rts

; ymxr_wremap and ymxr_wrecut: a remap and a recut in a tune with a pitch source
; (pitch_row.S, ymxr_premap and ymxr_precut). The running source is the one
; after the last tick, so the record is first updated. For a remap ymxr_remap
; does that, with the timer masked, and calls ymxr_wshape before it changes the
; running source. d4 is the effect.
ymxr_wremap:    tst.b   FX_PENDING(a3)
                bne     ymxr_remap
                cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bra     ymxr_prother
ymxr_wshape:    movea.l (a6),a5
                moveq   #0,d4
                cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                beq.s   .pitch
                rts
.pitch:         addq.l  #4,sp                   ; only the kept mapping changes
                sf      FX_RUN(a3)
                bra     ymxr_remap_done
ymxr_wrecut:    tst.b   FX_PENDING(a3)
                beq.s   .test
                movem.l d5/a5,-(sp)
                bsr     ymxr_pend0
                movem.l (sp)+,d5/a5
.test:          cmp.b   #SHAPE_PITCH,FX_SHAPE(a3)
                bra     ymxr_pcother
                .endif
                .if     YMXR_PERF
ymxr_at_wj:     dc.w    ymxr_p0_wj-ymxr_at_wj,ymxr_p1_wj-ymxr_at_wj
                dc.w    ymxr_p2_wj-ymxr_at_wj,ymxr_p3_wj-ymxr_at_wj
                .endif
                ENDPIECE pitchwait_2
