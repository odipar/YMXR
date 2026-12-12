# ymxr_bxfix shared by ymxr_mleft and ymxr_bxrecut, within reach of
# ymxr_xrows; ymxr_mgiven renamed ymxr_mentry; bsr.w to .n.
import sys
p = sys.argv[1]
s = open(p).read()
def rep(old, new, n=1):
    global s
    assert s.count(old) == n, (s.count(old), old[:80])
    s = s.replace(old, new)
rep("ymxr_mgiven", "ymxr_mentry", 3)
rep(""".entry:         lea     ymxr_mentry(pc),a5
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
""", """.entry:         lea     ymxr_mentry(pc),a5
                bsr.w   ymxr_mpfw
                cmp.b   #$FF,FX_PENDING(a2)
                bne.s   .back                   ; the switch unpredictable
                bsr.w   ymxr_bxfix
                bsr.w   ymxr_mpfs
""")
rep("""                bsr.w   ymxr_brecut0
                cmp.b   #$FF,FX_PENDING(a3)
                bne.s   .place                  ; the switch unpredictable
                moveq   #0,d0
                move.b  FX_CRUN(a3),d0
                beq.s   .again
                bsr.w   ymxr_xrows              ; F and L of the new cut
                move.l  FX_AR(a3),d3
                cmp.l   d0,d3
                bcs.s   .first
                cmp.l   d1,d3
                bls.s   .again
.first:         move.l  d0,FX_AR(a3)            ; row F
.again:         bsr.s   .n
                movea.l a3,a2
                bsr.w   ymxr_mpfs
""", """                bsr.w   ymxr_brecut0
                cmp.b   #$FF,FX_PENDING(a3)
                bne.s   .place                  ; the switch unpredictable
                bsr.w   .n
                bsr.w   ymxr_bxfix
                bsr.w   ymxr_mpfs
""")
rep("""                bne.s   .entry
                bsr.s   .n
                bsr.w   ymxr_mleft              ; a second recut in the frame""",
"""                bne.s   .entry
                bsr.w   .n
                bsr.w   ymxr_mleft              ; a second recut in the frame""")
rep(""".frame:         bsr.s   .n
                bsr.w   ymxr_mpfs""", """.frame:         bsr.w   .n
                bsr.w   ymxr_mpfs""")
rep("""; ymxr_brecut while a start is pending, as ymxr_recut (cut.S) recuts then:""",
"""; Row AR of the record a2 at row F of its running cut where that cut
; excludes it, after a recut while a start is pending (ymxr_bxrecut,
; ymxr_mleft). d0, d1, d3 and a1 clobbered.
ymxr_bxfix:     moveq   #0,d0
                move.b  FX_CRUN(a2),d0
                beq.s   .back
                bsr.w   ymxr_xrows              ; F and L of the cut
                move.l  FX_AR(a2),d3
                cmp.l   d0,d3
                bcs.s   .first
                cmp.l   d1,d3
                bls.s   .back
.first:         move.l  d0,FX_AR(a2)            ; row F
.back:          rts

; ymxr_brecut while a start is pending, as ymxr_recut (cut.S) recuts then:""")
open(p, "w").write(s)
print("ok")
