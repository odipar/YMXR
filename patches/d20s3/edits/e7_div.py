# The pass after an arming computes the anchor and PD as at b802d41 and
# leaves to the next pass only q where it needs a division (PD 2 L or
# more, L a whole word): FX_PENDING $81, PD in FX_PD, the anchor moved,
# and with the lookup E.w:RR.w in FX_PF for a recut in the frame. The
# next pass divides alone (ymxr_mpfl). The entry of a recut is E.w:RR.w
# in FX_PF; past a word the recut moves the anchor in its frame.
import sys
p = sys.argv[1]
s = open(p).read()
def rep(old, new, n=1):
    global s
    assert s.count(old) == n, (s.count(old), old[:80])
    s = s.replace(old, new)

rep("""                bsr.w   ymxr_mend               ; E in d0, RR in d1
                .if     YMXR_MAP
                cmp.b   #$80,FX_PENDING(a2)
                bne.s   .e
                move.l  d0,FX_PF(a2)            ; E and RR, which a recut in
                move.l  d1,FX_PD(a2)            ; the frame reads where the
.e:                                             ; pass leaves the start
                .endif
                move.l  FX_AR(a2),d3""", """                bsr.w   ymxr_mend               ; E in d0, RR in d1
                .if     YMXR_MAP
                cmp.b   #$80,FX_PENDING(a2)
                bne.s   .e
                move.l  d0,d3                   ; E and RR as words, which a
                or.l    d1,d3                   ; recut in the frame reads
                swap    d3                      ; where the pass leaves the
                tst.w   d3                      ; start; past a word the
                bne.s   .wide                   ; pass divides
                move.w  d0,FX_PF(a2)
                move.w  d1,FX_PF+2(a2)
                bra.s   .e
.wide:          move.b  #$83,FX_PENDING(a2)
.e:
                .endif
                move.l  FX_AR(a2),d3""")
rep(""".pd:            cmp.b   #$80,FX_PENDING(a2)
                bne.s   .known                  ; the pass after the arming:
                moveq   #0,d3                   ; where L is a whole word
                move.w  WS_LW(a0),d3            ; and PD past L + G, the
                beq.s   .known                  ; switch after frame n, left
                moveq   #0,d1                   ; to the next pass
                move.w  WS_G(a0),d1
                add.l   d1,d3
                cmp.l   d3,d0
                bls.s   .known
                move.b  #$81,FX_PENDING(a2)
                bra.s   .back
.known:         tst.w   WS_G(a0)
                bne.w   .g""", """.pd:            tst.w   WS_G(a0)
                bne.w   .g""")
rep("""                bcs.s   .next                   ; q 1
                add.l   d1,d0
.div:           move.l  d0,d3""", """                bcs.s   .next                   ; q 1
                add.l   d1,d0
                cmp.b   #$80,FX_PENDING(a2)     ; the pass after the arming:
                beq.s   .left                   ; the division left
.div:           move.l  d0,d3""")
rep(""".far:           move.b  #$FE,FX_PENDING(a2)
                bra.s   .back
.set:           st      FX_PENDING(a2)""", """.far:           move.b  #$FE,FX_PENDING(a2)
                bra.s   .back
.left:          move.b  #$81,FX_PENDING(a2)
                bra.s   .back
.set:           st      FX_PENDING(a2)""")
rep("""                bra.w   ymxr_mperf              ; FX_PENDING 0
; Where G is not 0 (#473, decision 1): PD and the anchor as above, q by
; the near rule (ymxr_mqn), WS_NEARS for the switch's test, and in a pass
; where q is 0 the switch in it.
.g:             move.l  d0,FX_PD(a2)
                move.l  d2,d3
                subq.l  #1,d3
                move.l  d3,FX_AS(a2)
                neg.l   d4
                move.l  d4,FX_AO(a2)
                move.l  d0,d3
                bsr.w   ymxr_mqn                ; q by the near rule""",
"""                bra.w   ymxr_mperf              ; FX_PENDING 0
; ymxr_mpfl, the pass after one that left the division ($81; ymxr_mleft),
; with n less 1 in d2 as at that pass: q of FX_PD, and the anchor as that
; pass moved it.
ymxr_mpfl       equ     *
                movea.l d4,a4                   ; d4 and d5 kept
                movea.l d5,a5
                move.l  FX_PD(a2),d0
                tst.w   WS_G(a0)
                beq.s   .div
                bra.s   .gq
; Where G is not 0 (#473, decision 1): PD and the anchor as above, q by
; the near rule (ymxr_mqn), WS_NEARS for the switch's test, and in a pass
; where q is 0 the switch in it. In the pass after the arming, where L is
; a whole word and PD is 2 L or more, q is 1 or more under the near rule
; as well, and the division is left to the next pass.
.g:             move.l  d0,FX_PD(a2)
                move.l  d2,d3
                subq.l  #1,d3
                move.l  d3,FX_AS(a2)
                neg.l   d4
                move.l  d4,FX_AO(a2)
                cmp.b   #$80,FX_PENDING(a2)
                bne.s   .gq
                moveq   #0,d1
                move.w  WS_LW(a0),d1
                beq.s   .gq
                add.l   d1,d1
                cmp.l   d1,d0
                bcc.s   .left                   ; PD 2 L or more
.gq:            move.l  d0,d3
                bsr.w   ymxr_mqn                ; q by the near rule""")
rep("""; performs the switch in the pass (ymxr_mscan). In the pass after the
; arming, FX_PENDING $80, where L is a whole word and PD is past L + G, q
; is 1 or more under the near rule as well: FX_PENDING is then $81, the
; anchor stays, and the next pass predicts the switch (ymxr_mleft); with
; the lookup E and RR are then in FX_PF and FX_PD (ymxr_bxrecut). Where""",
"""; performs the switch in the pass (ymxr_mscan). In the pass after the
; arming, FX_PENDING $80, where q needs a division (L a whole word and PD
; 2 L or more), the anchor and FX_PD are written and FX_PENDING is $81:
; the next pass divides (ymxr_mpfl, from ymxr_mleft). With the lookup E
; and RR are then words in FX_PF, which a recut in the frame reads
; (ymxr_bxrecut); where either is past a word the pass divides. Where""")

# ymxr_mleft
rep("""; The switch of a start the pass of frame n - 1 left (FX_PENDING $81;
; ymxr_mpf), the record a2 and n in d2: predicted as that pass predicts
; it, ymxr_mpf with n - 1. With the lookup, the switch of a start whose
; running source a recut in frame n - 1 moved ($82; ymxr_bxrecut): as the
; recut predicts it, from E and RR of ymxr_mend before it, in FX_PF and
; FX_PD (ymxr_mentry).""", """; The switch of a start whose division the pass of frame n - 1 left
; (FX_PENDING $81; ymxr_mpf), the record a2 and n in d2: q of FX_PD as
; that pass divides it, ymxr_mpfl with n - 1. With the lookup, the switch
; of a start whose running source a recut in frame n - 1 moved ($82;
; ymxr_bxrecut): as the recut predicts it, from E and RR of ymxr_mend
; before it, words in FX_PF (ymxr_mentry).""")
rep("""                subq.l  #1,d2
                bsr.w   ymxr_mpf
                addq.l  #1,d2""", """                subq.l  #1,d2
                bsr.w   ymxr_mpfl
                addq.l  #1,d2""")
rep("""; E and RR of the entry of ymxr_mleft, FX_PF and FX_PD.
ymxr_mentry:    move.l  FX_PF(a2),d0
                move.l  FX_PD(a2),d1
                rts""", """; E and RR of the entry of ymxr_mleft, the words of FX_PF.
ymxr_mentry:    moveq   #0,d0
                move.w  FX_PF(a2),d0
                moveq   #0,d1
                move.w  FX_PF+2(a2),d1
                rts""")

# ymxr_bxrecut
rep("""; is predicted again under the new cut. Where FX_AOK is set, the next
; advance's pass makes both (ymxr_mleft) out of an entry: FX_PENDING $82,
; and E and RR of ymxr_mend before the recut in FX_PF and FX_PD, where the
; pass left the start ($81) the values it read. Where FX_AOK is clear the
; switch is unpredictable, $FE. A second recut in the frame resolves the
; entry first. a3 the record, d4 the effect and a5 its cnt; d0, d1, d4,
; d5, a4 and a5 clobbered.""", """; is predicted again under the new cut. Where FX_AOK is set, the next
; advance's pass makes both (ymxr_mleft) out of an entry: FX_PENDING $82,
; and E and RR of ymxr_mend before the recut, words in FX_PF, where the
; pass left the division ($81) the words it wrote. Where FX_AOK is clear
; the switch is unpredictable, $FE. A second recut in the frame resolves
; the entry first; where E or RR is past a word the recut moves the
; anchor in its frame. a3 the record, d4 the effect and a5 its cnt; d0,
; d1, d4, d5, a4 and a5 clobbered.""")
rep(""".end:           bsr.w   ymxr_mend               ; E and RR before the recut
                move.l  d0,FX_PF(a3)
                move.l  d1,FX_PD(a3)
                bra.w   .entry""", """.end:           bsr.w   ymxr_mend               ; E and RR before the recut
                move.l  d0,d3
                or.l    d1,d3
                swap    d3
                tst.w   d3
                bne.s   .frame                  ; past a word
                move.w  d0,FX_PF(a3)
                move.w  d1,FX_PF+2(a3)
                bra.w   .entry
.frame:         bsr.w   .n
                bsr.w   ymxr_mpfs
                movea.l a3,a2
                ELOCK
                move.w  (sp),d4
                movea.l 22(sp),a5               ; the cnt
                bsr.w   ymxr_brecut0
                cmp.b   #$FF,FX_PENDING(a3)
                bne.w   .place                  ; the switch unpredictable
                bsr.w   .n
                bsr.w   ymxr_bxfix
                bsr.w   ymxr_mpfs
                bra.w   .place""")
open(p, "w").write(s)
print("ok")
