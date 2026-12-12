# The pass after an arming tests whether the switch can come in frame n,
# and where it cannot, the next pass predicts it (ymxr_mtest, $81).
import sys
p = sys.argv[1]
s = open(p).read()

def rep(old, new):
    global s
    assert s.count(old) == 1, old[:70]
    s = s.replace(old, new)

rep("""; A start armed in frame n - 1 (FX_PENDING $80): its switch predicted
; (ymxr_mpf). A start whose running source a recut in frame n - 1 moved
; ($82): its switch predicted from the entry (ymxr_mres). A start pending
; whose switch the model predicts ($FF): the switch in frame FX_PF, an
; event, and from that frame on the record the armed start's
; (ymxr_mperf). Otherwise ($FE) the start stays pending in the model.
.pend:          cmp.b   #$80,FX_PENDING(a2)
                bne.s   .entry
                bsr.w   ymxr_mpf
                bra.s   .due
.entry:
                .if     YMXR_MAP
                cmp.b   #$82,FX_PENDING(a2)
                bne.s   .due
                bsr.w   ymxr_mres
                .endif
.due:           cmp.b   #$FF,FX_PENDING(a2)
                bne.w   .marked
                move.l  FX_PF(a2),d0
                sub.l   d2,d0
                bgt.s   .ahead
                bsr.w   ymxr_mperf
                bra.w   .marked
.ahead:""", """; A start armed in frame n - 1 (FX_PENDING $80): where its switch can
; come in frame n, the switch predicted (ymxr_mpf), and otherwise left to
; the next pass, $81 (ymxr_mtest). A start the pass before left ($81), or
; whose running source a recut in frame n - 1 moved ($82): its switch
; predicted (ymxr_mres). A start pending whose switch the model predicts
; ($FF): the switch in frame FX_PF, an event, and from that frame on the
; record the armed start's (ymxr_mperf). Otherwise ($FE) the start stays
; pending in the model.
.pend:          move.b  FX_PENDING(a2),d0
                cmp.b   #$80,d0
                bne.s   .entry
                bsr.w   ymxr_mtest
                bra.s   .due
.entry:         cmp.b   #$81,d0
                bcs.s   .due
                cmp.b   #$82,d0
                bhi.s   .due
                bsr.w   ymxr_mres
.due:           move.b  FX_PENDING(a2),d0
                cmp.b   #$FF,d0
                beq.s   .ff
                cmp.b   #$81,d0
                bne.w   .marked
                moveq   #1,d0                   ; the next frame's pass
                bra.s   .ahead
.ff:            move.l  FX_PF(a2),d0
                sub.l   d2,d0
                bgt.s   .ahead
                bsr.w   ymxr_mperf
                bra.w   .marked
.ahead:""")

rep("""; The switch of a start pending whose running source a recut moved in
; frame n (FX_PENDING $82; ymxr_bxrecut), the record a2: as that recut
; predicted it when the frame computed it, from the entry, n + 1 in FX_PF
; and in FX_PD the words E and RR that ymxr_mend read before the recut
; (ymxr_mgiven). The anchor moves to frame n's play call under the running
; cut before the recut, tick 0 the last tick before it (ymxr_mpfw), and
; where the switch is then predictable, row AR is row F of the new cut
; where that cut excludes it, and the switch is predicted again under the
; new cut (ymxr_mpfs). d0, d1, d3, a1 and a5 clobbered.
                .if     YMXR_MAP
ymxr_mres:      move.l  d2,-(sp)
                move.l  FX_PF(a2),d2
                lea     ymxr_mgiven(pc),a5""", """; The pass after an arming (FX_PENDING $80), the record a2 and n in d2:
; where tick m = E - AR + 1, the first tick from the anchor that reads E,
; comes more than L + G after frame a = n - 1's play call, C cycles past
; tick 0 (ymxr_mpf), the switch comes at frame n + 1 or later. FX_PENDING
; is then $81 and FX_PF n, and the next pass predicts the switch
; (ymxr_mres). Otherwise, or where L has a fraction, ymxr_mpf predicts it
; now. d0, d1, d3, a1, a4 and a5 clobbered.
ymxr_mtest:     tst.b   FX_AOK(a2)
                beq.w   ymxr_mpf
                moveq   #7,d1
                and.b   FX_ASEL(a2),d1
                beq.w   ymxr_mpf
                moveq   #0,d0
                move.w  WS_LW(a0),d0            ; L, a word
                beq.w   ymxr_mpf
                movea.l d4,a4                   ; d4 and d5 kept
                movea.l d5,a5
                move.l  d2,d4
                subq.l  #1,d4                   ; a
                sub.l   FX_AS(a2),d4            ; r
                cmp.l   #65535,d4
                bhi.s   .mpf
                mulu    d4,d0                   ; r L
                sub.l   FX_AO(a2),d0            ; C
                ble.s   .mpf
                move.l  d0,d4
                add.w   d1,d1
                lea     ymxr_mpre-2(pc),a1
                move.w  (a1,d1.w),d0
                moveq   #0,d5
                move.b  FX_AC(a2),d5
                bne.s   .count
                move.w  #256,d5
.count:         mulu    d0,d5                   ; T
                bsr.w   ymxr_mend               ; E in d0
                sub.l   FX_AR(a2),d0
                bcs.s   .mpf                    ; AR past E
                addq.l  #1,d0                   ; m
                cmp.l   #$FFFF,d0
                bhi.s   .mpf
                mulu    d5,d0                   ; m T
                sub.l   d4,d0                   ; less C
                bls.s   .mpf                    ; past the first pass
                moveq   #0,d3
                move.w  WS_G(a0),d3
                add.l   WS_L(a0),d3
                cmp.l   d3,d0
                bls.s   .mpf                    ; within L + G of the call
                move.b  #$81,FX_PENDING(a2)
                move.l  d2,FX_PF(a2)
                move.l  a4,d4
                move.l  a5,d5
                rts
.mpf:           move.l  a4,d4
                move.l  a5,d5
                bra.w   ymxr_mpf

; The switch of a start the pass after its arming left (FX_PENDING $81;
; ymxr_mtest), the record a2: predicted by ymxr_mpf, with FX_PF in d2.
; With the lookup, the switch of a start pending whose running source a
; recut moved in frame n ($82; ymxr_bxrecut): as that recut predicted it
; when the frame computed it, from the entry, n + 1 in FX_PF and in FX_PD
; the words E and RR that ymxr_mend read before the recut (ymxr_mgiven).
; The anchor moves to frame n's play call under the running cut before
; the recut, tick 0 the last tick before it (ymxr_mpfw), and where the
; switch is then predictable, row AR is row F of the new cut where that
; cut excludes it, and the switch is predicted again under the new cut
; (ymxr_mpfs). d0, d1, d3, a1, a4 and a5 clobbered.
ymxr_mres:      move.l  d2,-(sp)
                move.l  FX_PF(a2),d2
                cmp.b   #$81,FX_PENDING(a2)
                bne.s   .entry
                bsr.w   ymxr_mpf
                bra.s   .back
.entry:
                .if     YMXR_MAP
                lea     ymxr_mgiven(pc),a5""")

rep("""                bsr.w   ymxr_xrows              ; F and L of the new cut
                move.l  FX_AR(a2),d3
                cmp.l   d0,d3
                bcs.s   .first
                cmp.l   d1,d3
                bls.s   .again
.first:         move.l  d0,FX_AR(a2)            ; row F
.again:         bsr.w   ymxr_mpfs
.back:          move.l  (sp)+,d2
                rts

; E and RR of the entry of ymxr_mres: the words of FX_PD.""", """                bsr.w   ymxr_xrows              ; F and L of the new cut
                move.l  FX_AR(a2),d3
                cmp.l   d0,d3
                bcs.s   .first
                cmp.l   d1,d3
                bls.s   .again
.first:         move.l  d0,FX_AR(a2)            ; row F
.again:         bsr.w   ymxr_mpfs
                .endif
.back:          move.l  (sp)+,d2
                rts
                .if     YMXR_MAP

; E and RR of the entry of ymxr_mres: the words of FX_PD.""")
open(p, "w").write(s)
print("ok")
