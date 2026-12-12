# E and RR as longs in FX_PF and FX_PD: the pass's ymxr_mpf stores them
# for a start armed in the frame before, and a recut of a start the pass
# left ($81) reads them in place of ymxr_mend; the entry stores longs, so
# a recut moves the anchor in the frame only for a second entry.
import sys
p = sys.argv[1]
s = open(p).read()
def rep(old, new, n=1):
    global s
    assert s.count(old) == n, (s.count(old), old[:80])
    s = s.replace(old, new)

# ymxr_mpf: the store after ymxr_mend
rep(""".c:             sub.l   FX_AO(a2),d0
                move.l  d0,d4                   ; C
                bsr.w   ymxr_mend               ; E in d0, RR in d1
                move.l  FX_AR(a2),d3""", """.c:             sub.l   FX_AO(a2),d0
                move.l  d0,d4                   ; C
                bsr.w   ymxr_mend               ; E in d0, RR in d1
                .if     YMXR_MAP
                cmp.b   #$80,FX_PENDING(a2)
                bne.s   .e
                move.l  d0,FX_PF(a2)            ; E and RR, which a recut in
                move.l  d1,FX_PD(a2)            ; the frame reads where the
.e:                                             ; pass leaves the start
                .endif
                move.l  FX_AR(a2),d3""")
rep("""; arming, FX_PENDING $80, where L is a whole word and PD is past L + G, q
; is 1 or more under the near rule as well: FX_PENDING is then $81, the
; anchor stays, and the next pass predicts the switch (ymxr_mleft). Where""",
"""; arming, FX_PENDING $80, where L is a whole word and PD is past L + G, q
; is 1 or more under the near rule as well: FX_PENDING is then $81, the
; anchor stays, and the next pass predicts the switch (ymxr_mleft); with
; the lookup E and RR are then in FX_PF and FX_PD (ymxr_bxrecut). Where""")

# ymxr_mleft's comment and ymxr_mentry: longs
rep("""; running source a recut in frame n - 1 moved ($82; ymxr_bxrecut): as the
; recut predicts it, from the words E and RR that ymxr_mend read before
; it, in FX_PD (ymxr_mentry). The anchor moves to frame n - 1's play call""",
"""; running source a recut in frame n - 1 moved ($82; ymxr_bxrecut): as the
; recut predicts it, from E and RR of ymxr_mend before it, in FX_PF and
; FX_PD (ymxr_mentry). The anchor moves to frame n - 1's play call""")
rep("""; E and RR of the entry of ymxr_mleft: the words of FX_PD.
ymxr_mentry:    moveq   #0,d0
                move.w  FX_PD(a2),d0
                moveq   #0,d1
                move.w  FX_PD+2(a2),d1
                rts""", """; E and RR of the entry of ymxr_mleft, FX_PF and FX_PD.
ymxr_mentry:    move.l  FX_PF(a2),d0
                move.l  FX_PD(a2),d1
                rts""")

# ymxr_bxrecut's head
i = s.index("; is predicted again under the new cut. Where FX_AOK is set, the next")
j = s.index("; the running handler and its kind, which ymxr_brehook reads, as")
s = s[:i] + """; is predicted again under the new cut. Where FX_AOK is set, the next
; advance's pass makes both (ymxr_mleft) out of an entry: FX_PENDING $82,
; and E and RR of ymxr_mend before the recut in FX_PF and FX_PD, where the
; pass left the start ($81) the values it read. Where FX_AOK is clear the
; switch is unpredictable, $FE. A second recut in the frame resolves the
; entry first. a3 the record, d4 the effect and a5 its cnt; d0, d1, d4,
; d5, a4 and a5 clobbered.
ymxr_bxrecut:   movem.l d2-d3/d6/a1-a2/a5,-(sp)
                move.w  d4,-(sp)                ; the effect
                movea.l a3,a2
                tst.b   FX_AOK(a3)
                beq.s   .none
                move.b  FX_PENDING(a3),d0
                cmp.b   #$81,d0
                beq.s   .entry                  ; E and RR of the pass
                cmp.b   #$82,d0
                bne.s   .end
                bsr.w   .n
                bsr.w   ymxr_mleft              ; a second recut in the frame
.end:           bsr.w   ymxr_mend               ; E and RR before the recut
                move.l  d0,FX_PF(a3)
                move.l  d1,FX_PD(a3)
.entry:         move.b  #$82,FX_PENDING(a3)
                addq.b  #4,WS_LEFT(a0)          ; the next advance's pass
                bra.s   .recut
.none:          move.b  #$FE,FX_PENDING(a3)
.recut:         ELOCK
                move.w  (sp),d4
                movea.l 22(sp),a5               ; the cnt
                bsr.w   ymxr_brecut0
""" + s[j:]
rep("""; n + 1 in d2, n the frame of the advance, as ymxr_banchor reads it, and
; the record in a2
.n:""", """; n + 1 in d2, n the frame of the advance, as ymxr_banchor reads it, and
; the record in a2, for the pass that ymxr_mleft completes
.n:""")
open(p, "w").write(s)
print("ok")
