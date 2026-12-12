# The test of the pass after an arming at its lowest cost: mpf runs only
# with FX_PENDING $80, so its tests of $80 go; E and RR as words in FX_PF
# at every such pass, past a word ymxr_mpfs; the test PD past L + G on the
# G path it belongs to; the exit $81 sets d4 to 1, so the pass does not
# test FX_PENDING again; $FF and $FE first in the pass.
import sys
p = sys.argv[1]
s = open(p).read()
def rep(old, new, n=1):
    global s
    assert s.count(old) == n, (s.count(old), old[:80])
    s = s.replace(old, new)

rep(""".pend:          move.b  FX_PENDING(a2),d0
                cmp.b   #$FE,d0
                bcc.s   .due                    ; predicted, or unpredictable
                cmp.b   #$80,d0
                bne.s   .left
                bsr.w   ymxr_mpf
                cmp.b   #$81,FX_PENDING(a2)
                bne.s   .due
                moveq   #1,d4                   ; the next frame's pass
                bra.w   .marked
.left:          bsr.w   ymxr_mleft""", """.pend:          move.b  FX_PENDING(a2),d0
                cmp.b   #$FE,d0
                bcc.s   .due                    ; predicted, or unpredictable
                cmp.b   #$80,d0
                bne.s   .left
                bsr.w   ymxr_mpf                ; $81: d4 1, the next pass
                bra.s   .due
.left:          bsr.w   ymxr_mleft""")
rep("""                bsr.w   ymxr_mend               ; E in d0, RR in d1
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
                .endif""", """                bsr.w   ymxr_mend               ; E in d0, RR in d1
                .if     YMXR_MAP
                move.l  d0,d3                   ; E and RR as words, which a
                or.l    d1,d3                   ; recut in the frame reads
                swap    d3                      ; where the pass leaves the
                tst.w   d3                      ; switch; past a word
                bne.w   .slow                   ; ymxr_mpfs
                move.w  d0,FX_PF(a2)
                move.w  d1,FX_PF+2(a2)
                .endif""")
rep(""".pd:            cmp.b   #$80,FX_PENDING(a2)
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
                bne.w   .g
                move.l  d0,FX_PD(a2)""", """.pd:            tst.w   WS_G(a0)
                bne.w   .g
                moveq   #0,d1                   ; where L is a whole word
                move.w  WS_LW(a0),d1            ; and PD past it, the
                beq.s   .known                  ; switch after frame n, PD
                cmp.l   d1,d0                   ; for the next pass
                bhi.w   .leave
.known:         move.l  d0,FX_PD(a2)""")
rep(""".far:           move.b  #$FE,FX_PENDING(a2)
                bra.s   .back
.set:           st      FX_PENDING(a2)""", """.far:           move.b  #$FE,FX_PENDING(a2)
                bra.s   .back
.leave:         move.l  d0,FX_PD(a2)
                move.b  #$81,FX_PENDING(a2)
                moveq   #1,d4                   ; the next frame's pass
                move.l  a5,d5
                rts
.set:           st      FX_PENDING(a2)""")
rep("""                move.l  d0,d4                   ; C
                move.l  FX_PD(a2),d0
                bra.w   .known
; Where G is not 0 (#473, decision 1): PD and the anchor as above, q by
; the near rule (ymxr_mqn), WS_NEARS for the switch's test, and in a pass
; where q is 0 the switch in it.
.g:             move.l  d0,FX_PD(a2)""", """                move.l  d0,d4                   ; C
                move.l  FX_PD(a2),d0
                tst.w   WS_G(a0)
                beq.w   .known
                bra.s   .gk
; Where G is not 0 (#473, decision 1): PD and the anchor as above, q by
; the near rule (ymxr_mqn), WS_NEARS for the switch's test, and in a pass
; where q is 0 the switch in it. Where L is a whole word and PD is past L
; + G, q is 1 or more under the near rule as well, and the switch is left
; to the next pass.
.g:             moveq   #0,d1
                move.w  WS_LW(a0),d1
                beq.s   .gk
                moveq   #0,d3
                move.w  WS_G(a0),d3
                add.l   d1,d3
                cmp.l   d3,d0
                bhi.w   .leave
.gk:            move.l  d0,FX_PD(a2)""")
rep("""; performs the switch in the pass (ymxr_mscan). In the pass after the
; arming, FX_PENDING $80, where L is a whole word and PD is past L + G, q
; is 1 or more under the near rule as well: FX_PD is then PD, the anchor
; stays, FX_PENDING is $81, and the next pass predicts the switch
; (ymxr_mpfl, from ymxr_mleft). With the lookup E and RR are then words
; in FX_PF, which a recut in the frame reads (ymxr_bxrecut); where either
; is past a word the pass predicts the switch. Where""", """; performs the switch in the pass (ymxr_mscan). Where L is a whole word
; and PD is past L + G, q is 1 or more under the near rule as well: FX_PD
; is then PD, the anchor stays, FX_PENDING is $81, d4 is 1, and the next
; pass predicts the switch (ymxr_mpfl, from ymxr_mleft). With the lookup
; E and RR are words in FX_PF, which a recut in the frame reads
; (ymxr_bxrecut), and where either is past a word ymxr_mpfs computes the
; switch. Where""")
open(p, "w").write(s)
print("ok")
