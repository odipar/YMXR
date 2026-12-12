# The pass after an arming tests PD against L + G before the anchor moves,
# as e5, and writes PD for the next pass; the next pass computes C again,
# moves the anchor and computes q (ymxr_mpfl). bxrecut's common path keeps
# d4 and a5 as they came; bxplace's descriptor offset through a1.
import sys
p = sys.argv[1]
s = open(p).read()
def rep(old, new, n=1):
    global s
    assert s.count(old) == n, (s.count(old), old[:80])
    s = s.replace(old, new)

rep(""".pd:            tst.w   WS_G(a0)
                bne.w   .g""", """.pd:            cmp.b   #$80,FX_PENDING(a2)
                bne.s   .known                  ; the pass after the arming:
                moveq   #0,d3                   ; where L is a whole word
                move.w  WS_LW(a0),d3            ; and PD past L + G, the
                beq.s   .known                  ; switch after frame n, PD
                moveq   #0,d1                   ; for the next pass
                move.w  WS_G(a0),d1
                add.l   d1,d3
                cmp.l   d3,d0
                bls.s   .known
                move.l  d0,FX_PD(a2)
                move.b  #$81,FX_PENDING(a2)
                bra.s   .back
.known:         tst.w   WS_G(a0)
                bne.w   .g""")
rep("""                bcs.s   .next                   ; q 1
                add.l   d1,d0
                cmp.b   #$80,FX_PENDING(a2)     ; the pass after the arming:
                beq.s   .left                   ; the division left
.div:           move.l  d0,d3""", """                bcs.s   .next                   ; q 1
                add.l   d1,d0
.div:           move.l  d0,d3""")
rep(""".far:           move.b  #$FE,FX_PENDING(a2)
                bra.s   .back
.left:          move.b  #$81,FX_PENDING(a2)
                bra.s   .back
""", """.far:           move.b  #$FE,FX_PENDING(a2)
                bra.s   .back
""")
rep("""; ymxr_mpfl, the pass after one that left the division ($81; ymxr_mleft),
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
.gq:            move.l  d0,d3""", """; ymxr_mpfl, the pass after one that left the switch ($81; ymxr_mleft),
; with n less 1 in d2 as at that pass: C as that pass computed it, r L
; with L a whole word less AO, and PD of FX_PD, then the anchor, q and
; the switch as above.
ymxr_mpfl       equ     *
                movea.l d4,a4                   ; d4 and d5 kept
                movea.l d5,a5
                move.l  d2,d4
                subq.l  #1,d4                   ; a
                sub.l   FX_AS(a2),d4            ; r, a word at that pass
                moveq   #0,d0
                move.w  WS_LW(a0),d0
                mulu    d4,d0                   ; r L
                sub.l   FX_AO(a2),d0
                move.l  d0,d4                   ; C
                move.l  FX_PD(a2),d0
                bra.s   .known
; Where G is not 0 (#473, decision 1): PD and the anchor as above, q by
; the near rule (ymxr_mqn), WS_NEARS for the switch's test, and in a pass
; where q is 0 the switch in it.
.g:             move.l  d0,FX_PD(a2)
                move.l  d2,d3
                subq.l  #1,d3
                move.l  d3,FX_AS(a2)
                neg.l   d4
                move.l  d4,FX_AO(a2)
                move.l  d0,d3""")
rep("""; performs the switch in the pass (ymxr_mscan). In the pass after the
; arming, FX_PENDING $80, where q needs a division (L a whole word and PD
; 2 L or more), the anchor and FX_PD are written and FX_PENDING is $81:
; the next pass divides (ymxr_mpfl, from ymxr_mleft). With the lookup E
; and RR are then words in FX_PF, which a recut in the frame reads
; (ymxr_bxrecut); where either is past a word the pass divides. Where""",
"""; performs the switch in the pass (ymxr_mscan). In the pass after the
; arming, FX_PENDING $80, where L is a whole word and PD is past L + G, q
; is 1 or more under the near rule as well: FX_PD is then PD, the anchor
; stays, FX_PENDING is $81, and the next pass predicts the switch
; (ymxr_mpfl, from ymxr_mleft). With the lookup E and RR are then words
; in FX_PF, which a recut in the frame reads (ymxr_bxrecut); where either
; is past a word the pass predicts the switch. Where""")
rep("""; The switch of a start whose division the pass of frame n - 1 left
; (FX_PENDING $81; ymxr_mpf), the record a2 and n in d2: q of FX_PD as
; that pass divides it, ymxr_mpfl with n - 1.""", """; The switch of a start the pass of frame n - 1 left (FX_PENDING $81;
; ymxr_mpf), the record a2 and n in d2: as that pass predicts it, from PD
; in FX_PD (ymxr_mpfl with n - 1).""")
rep("""; and E and RR of ymxr_mend before the recut, words in FX_PF, where the
; pass left the division ($81) the words it wrote.""", """; and E and RR of ymxr_mend before the recut, words in FX_PF, where the
; pass left the start ($81) the words it wrote.""")

# ymxr_bxrecut: the common path keeps d4 and a5
rep("""ymxr_bxrecut:   movem.l d2-d3/d6/a1-a2/a5,-(sp)
                move.w  d4,-(sp)                ; the effect
                movea.l a3,a2
                tst.b   FX_AOK(a3)
                beq.w   .none
                cmp.b   #$81,FX_PENDING(a3)
                bne.w   .other                  ; E and RR of the pass
.entry:         move.b  #$82,FX_PENDING(a3)
                addq.b  #4,WS_LEFT(a0)          ; the next advance's pass
.recut:         ELOCK
                move.w  (sp),d4
                movea.l 22(sp),a5               ; the cnt
                bsr.w   ymxr_brecut0
""", """ymxr_bxrecut:   movem.l d2-d3/d6/a1-a2/a5,-(sp)
                move.w  d4,-(sp)                ; the effect
                tst.b   FX_AOK(a3)
                beq.w   .none
                cmp.b   #$81,FX_PENDING(a3)
                bne.w   .other                  ; E and RR of the pass
.entry:         move.b  #$82,FX_PENDING(a3)
                addq.b  #4,WS_LEFT(a0)          ; the next advance's pass
.recut:         ELOCK
                bsr.w   ymxr_brecut0            ; d4 the effect, a5 the cnt
""")
rep(""".other:         cmp.b   #$82,FX_PENDING(a3)
                bne.s   .end
                bsr.w   .n
                bsr.w   ymxr_mleft              ; a second recut in the frame
.end:           bsr.w   ymxr_mend               ; E and RR before the recut
                move.l  d0,d3
                or.l    d1,d3
                swap    d3
                tst.w   d3
                bne.s   .frame                  ; past a word
                move.w  d0,FX_PF(a3)
                move.w  d1,FX_PF+2(a3)
                bra.w   .entry""", """.other:         movea.l a3,a2
                cmp.b   #$82,FX_PENDING(a3)
                bne.s   .end
                bsr.w   .n
                bsr.w   ymxr_mleft              ; a second recut in the frame
.end:           bsr.w   ymxr_mend               ; E and RR before the recut
                move.l  d0,d3
                or.l    d1,d3
                swap    d3
                tst.w   d3
                bne.s   .frame                  ; past a word
                move.w  d0,FX_PF(a3)
                move.w  d1,FX_PF+2(a3)
                move.w  (sp),d4
                movea.l 22(sp),a5               ; the cnt
                bra.w   .entry""")
# bxplace
rep("""                ECALL   ymxr_pxp
                pea     ymxr_bbase(pc)
                move.l  a2,d5
                sub.l   (sp)+,d5""", """                ECALL   ymxr_pxp
                lea     ymxr_bbase(pc),a1
                move.l  a2,d5
                sub.l   a1,d5""")
open(p, "w").write(s)
print("ok")
# By hand after e8: bra.s .known in ymxr_mpfl is bra.w.
