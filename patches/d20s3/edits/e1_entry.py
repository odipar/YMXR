# A recut while a start is pending: an entry in place of the model's two
# predictions in the recut's frame; the next pass predicts the switch from
# it (ymxr_mres).
import sys
p = sys.argv[1]
s = open(p).read()

def rep(old, new):
    global s
    assert s.count(old) == 1, old[:70]
    s = s.replace(old, new)

# the pass
rep("""; A start armed in frame n - 1 (FX_PENDING $80): its switch predicted
; (ymxr_mpf). A start pending whose switch the model predicts ($FF): the
; switch in frame FX_PF, an event, and from that frame on the record the
; armed start's (ymxr_mperf). Otherwise ($FE) the start stays pending in
; the model.
.pend:          cmp.b   #$80,FX_PENDING(a2)
                bne.s   .due
                bsr.w   ymxr_mpf
.due:""", """; A start armed in frame n - 1 (FX_PENDING $80): its switch predicted
; (ymxr_mpf). A start whose running source a recut in frame n - 1 moved
; ($82): its switch predicted from the entry (ymxr_mres). A start pending
; whose switch the model predicts ($FF): the switch in frame FX_PF, an
; event, and from that frame on the record the armed start's
; (ymxr_mperf). Otherwise ($FE) the start stays pending in the model.
.pend:          cmp.b   #$80,FX_PENDING(a2)
                bne.s   .entry
                bsr.w   ymxr_mpf
                bra.s   .due
.entry:         cmp.b   #$82,FX_PENDING(a2)
                bne.s   .due
                bsr.w   ymxr_mres
.due:""")

# ymxr_mpfs: E and RR through a5
rep("""; FX_PENDING is then $FF. Past the end of a source that plays once or with
; PD past 32 bits it is $FE, and the model leaves the start pending. d0,
; d1, d3 and a1 clobbered.
ymxr_mpfs:      movem.l d2/d4-d5,-(sp)""", """; FX_PENDING is then $FF. Past the end of a source that plays once or with
; PD past 32 bits it is $FE, and the model leaves the start pending. E and
; RR are ymxr_mend's, and at ymxr_mpfw those of the routine at a5. d0, d1,
; d3, a1 and a5 clobbered.
ymxr_mpfs:      lea     ymxr_mend(pc),a5
ymxr_mpfw:      movem.l d2/d4-d5,-(sp)""")
rep(""".moved:         move.l  d0,FX_AO(a2)
                move.l  d4,FX_AS(a2)
                bsr.w   ymxr_mend               ; E in d0, RR in d1
                cmp.l   d0,d3""", """.moved:         move.l  d0,FX_AO(a2)
                move.l  d4,FX_AS(a2)
                jsr     (a5)                    ; E in d0, RR in d1
                cmp.l   d0,d3""")

# ymxr_mres and ymxr_mgiven, after ymxr_mpfs
rep(""".out:           movem.l (sp)+,d2/d4-d5
                rts

; The switch in frame n, at or past FX_PF (ymxr_mscan), the record a2:""", """.out:           movem.l (sp)+,d2/d4-d5
                rts

; The switch of a start pending whose running source a recut moved in
; frame n (FX_PENDING $82; ymxr_bxrecut), the record a2: as that recut
; predicted it when the frame computed it, from the entry, n + 1 in FX_PF
; and in FX_PD the words E and RR that ymxr_mend read before the recut
; (ymxr_mgiven). The anchor moves to frame n's play call under the running
; cut before the recut, tick 0 the last tick before it (ymxr_mpfw), and
; where the switch is then predictable, row AR is row F of the new cut
; where that cut excludes it, and the switch is predicted again under the
; new cut (ymxr_mpfs). d0, d1, d3, a1 and a5 clobbered.
ymxr_mres:      move.l  d2,-(sp)
                move.l  FX_PF(a2),d2
                lea     ymxr_mgiven(pc),a5
                bsr.w   ymxr_mpfw
                cmp.b   #$FF,FX_PENDING(a2)
                bne.s   .back                   ; the switch unpredictable
                moveq   #0,d0
                move.b  FX_CRUN(a2),d0
                beq.s   .again
                bsr.w   ymxr_xrows              ; F and L of the new cut
                move.l  FX_AR(a2),d3
                cmp.l   d0,d3
                bcs.s   .first
                cmp.l   d1,d3
                bls.s   .again
.first:         move.l  d0,FX_AR(a2)            ; row F
.again:         bsr.w   ymxr_mpfs
.back:          move.l  (sp)+,d2
                rts

; E and RR of the entry of ymxr_mres: the words of FX_PD.
ymxr_mgiven:    moveq   #0,d0
                move.w  FX_PD(a2),d0
                moveq   #0,d1
                move.w  FX_PD+2(a2),d1
                rts

; The switch in frame n, at or past FX_PF (ymxr_mscan), the record a2:""")

# ymxr_bxrecut
rep("""; ymxr_brecut while a start is pending, as ymxr_recut (cut.S) recuts then:
; one window at level 7 has the class's move in the running bank, the
; armed handler placed again at L + 1 of the new cut (ymxr_bxplace) and
; the hook moved to the handler the model then runs (ymxr_brehook). The
; model's anchor first moves to this frame's play call under the running
; cut, tick 0 the last tick before it (ymxr_mpfs), where row AR is the
; place, row F of the new cut where that cut excludes the place; then the
; switch is predicted again under the new cut. a3 the record, d4 the
; effect and a5 its cnt; d0, d1, d4, d5, a4 and a5 clobbered.
ymxr_bxrecut:   movem.l d2-d3/d6/a1-a2/a5,-(sp)
                move.w  d4,-(sp)                ; the effect
                movea.l a3,a2
                move.l  WS_LEFT(a0),d2          ; n, as ymxr_banchor reads
                lsl.l   #8,d2                   ; it, and the anchor at its
                asr.l   #8,d2                   ; play call
                add.l   WS_NEXT(a0),d2
                addq.l  #1,d2
                move.l  d2,-(sp)
                bsr.w   ymxr_mpfs""", """; ymxr_brecut while a start is pending, as ymxr_recut (cut.S) recuts then:
; one window at level 7 has the class's move in the running bank, the
; armed handler placed again at L + 1 of the new cut (ymxr_bxplace) and
; the hook moved to the handler the model then runs (ymxr_brehook). The
; model's anchor moves to this frame's play call under the running cut,
; tick 0 the last tick before it (ymxr_mpfs), where row AR is the place,
; row F of the new cut where that cut excludes the place; then the switch
; is predicted again under the new cut. The recut appends an entry for
; that: FX_PENDING $82, n + 1 in FX_PF and the words E and RR of
; ymxr_mend before the recut in FX_PD, which the next advance's pass reads
; (ymxr_mres). A second recut in the frame resolves the entry first and
; moves the anchor in the frame, as does a recut where E or RR is past a
; word. a3 the record, d4 the effect and a5 its cnt; d0, d1, d4, d5, a4
; and a5 clobbered.
ymxr_bxrecut:   movem.l d2-d3/d6/a1-a2/a5,-(sp)
                move.w  d4,-(sp)                ; the effect
                movea.l a3,a2
                move.l  WS_LEFT(a0),d2          ; n, as ymxr_banchor reads
                lsl.l   #8,d2                   ; it, and the anchor at its
                asr.l   #8,d2                   ; play call
                add.l   WS_NEXT(a0),d2
                addq.l  #1,d2
                move.l  d2,-(sp)
                cmp.b   #$82,FX_PENDING(a3)
                bne.s   .entry
                bsr.w   ymxr_mres               ; a second recut in the frame
                bra.s   .frame
.entry:         bsr.w   ymxr_mend               ; E and RR before the recut
                cmp.l   #$FFFF,d0
                bhi.s   .frame
                cmp.l   #$FFFF,d1
                bhi.s   .frame
                move.w  d0,FX_PD(a3)
                move.w  d1,FX_PD+2(a3)
                move.l  (sp),FX_PF(a3)          ; n + 1
                move.b  #$82,FX_PENDING(a3)
                addq.b  #4,WS_LEFT(a0)          ; the next advance's pass
                ELOCK
                move.w  4(sp),d4
                movea.l 26(sp),a5               ; the cnt
                bsr.w   ymxr_brecut0
                bra.s   .place
.frame:         move.l  (sp),d2
                movea.l a3,a2
                bsr.w   ymxr_mpfs""")
open(p, "w").write(s)
print("ok")
