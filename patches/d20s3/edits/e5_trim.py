# Fewer cycles around the pass and the recut while pending: a start the
# pass leaves sets the next event at once; ymxr_bxrecut's common path
# falls through; ymxr_bxplace keeps the effect alone, since ymxr_bxrecut
# restores the rest; ymxr_brehook's window entered past its save.
import sys
p, q = sys.argv[1], sys.argv[2]          # buffer.S, deferred.S
s = open(p).read()
def rep(old, new, n=1):
    global s
    assert s.count(old) == n, (s.count(old), old[:80])
    s = s.replace(old, new)

# the pass
rep(""".pend:          move.b  FX_PENDING(a2),d0
                cmp.b   #$FE,d0
                bcc.s   .due                    ; predicted, or unpredictable
                cmp.b   #$80,d0
                bne.s   .left
                bsr.w   ymxr_mpf
                bra.s   .due
.left:          bsr.w   ymxr_mleft
.due:           move.b  FX_PENDING(a2),d0
                cmp.b   #$FF,d0
                beq.s   .ff
                cmp.b   #$81,d0
                bne.w   .marked
                moveq   #1,d0                   ; the next frame's pass
                bra.s   .ahead
.ff:            move.l  FX_PF(a2),d0""", """.pend:          move.b  FX_PENDING(a2),d0
                cmp.b   #$FE,d0
                bcc.s   .due                    ; predicted, or unpredictable
                cmp.b   #$80,d0
                bne.s   .left
                bsr.w   ymxr_mpf
                cmp.b   #$81,FX_PENDING(a2)
                bne.s   .due
                moveq   #1,d4                   ; the next frame's pass
                bra.w   .marked
.left:          bsr.w   ymxr_mleft
.due:           cmp.b   #$FF,FX_PENDING(a2)
                bne.w   .marked
                move.l  FX_PF(a2),d0""")

# ymxr_bxrecut's head
rep("""                tst.b   FX_AOK(a3)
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
""", """                tst.b   FX_AOK(a3)
                beq.s   .none
                cmp.b   #$81,FX_PENDING(a3)
                bne.s   .other                  ; E and RR of the pass
.entry:         move.b  #$82,FX_PENDING(a3)
                addq.b  #4,WS_LEFT(a0)          ; the next advance's pass
.recut:         ELOCK
                move.w  (sp),d4
                movea.l 22(sp),a5               ; the cnt
                bsr.w   ymxr_brecut0
""")
rep(""".keep:          EUNLOCK
.out:           move.w  (sp)+,d4
                movem.l (sp)+,d2-d3/d6/a1-a2/a5
                rts
""", """.keep:          EUNLOCK
.out:           move.w  (sp)+,d4
                movem.l (sp)+,d2-d3/d6/a1-a2/a5
                rts
.none:          move.b  #$FE,FX_PENDING(a3)
                bra.s   .recut
.other:         cmp.b   #$82,FX_PENDING(a3)
                bne.s   .end
                bsr.w   .n
                bsr.w   ymxr_mleft              ; a second recut in the frame
.end:           bsr.w   ymxr_mend               ; E and RR before the recut
                move.l  d0,FX_PF(a3)
                move.l  d1,FX_PD(a3)
                bra.s   .entry
""")
rep("""                adda.w  d3,a4
.bank:          adda.w  FX_BBANK(a3),a4
                bsr.w   ymxr_brehook
                bra.s   .out""", """                adda.w  d3,a4
.bank:          adda.w  FX_BBANK(a3),a4
                bsr.w   ymxr_brehw              ; FX_PENDING is set
                bra.s   .out""")

# ymxr_bxplace
rep("""; handler that steps a place; a square's level is left as the arming
; wrote it. a3 the record and d4 the effect; d0, d1, d3, d5, a4 and a5
; clobbered.
ymxr_bxplace:   btst    #7,FX_ACUT(a3)
                bne.w   .kept                   ; at its cut's first row
                movem.l d2/d4/d6/a1-a3,-(sp)""", """; handler that steps a place; a square's level is left as the arming
; wrote it. a3 the record and d4 the effect; d0 to d6, a1, a2, a4 and a5
; clobbered (ymxr_bxrecut restores the ones its caller reads).
ymxr_bxplace:   btst    #7,FX_ACUT(a3)
                bne.w   .kept                   ; at its cut's first row
                move.w  d4,-(sp)""")
rep("""                move.w  6(sp),d4                ; the effect
                add.w   d4,d4
                move.w  KD_AT(a2,d4.w),d4""", """                move.w  (sp),d4                 ; the effect
                add.w   d4,d4
                move.w  KD_AT(a2,d4.w),d4""")
rep(""".done:          movem.l (sp)+,d2/d4/d6/a1-a3
.kept:          rts""", """.done:          lea     -ARMOFF(a3),a3          ; the record
                addq.l  #2,sp
.kept:          rts""")
open(p, "w").write(s)

d = open(q).read()
old = """ymxr_brehook:   tst.b   FX_PENDING(a3)
                beq.s   .none
                movem.l d1/a2,-(sp)
                ECALL   ymxr_prehook"""
new = """ymxr_brehook:   tst.b   FX_PENDING(a3)
                beq.s   .none
                movem.l d1/a2,-(sp)
                bsr.s   ymxr_brehw
                movem.l (sp)+,d1/a2
.none:          rts
; The call and its values with FX_PENDING set, d1 and a2 clobbered as
; well (buffer.S, ymxr_bxrecut).
ymxr_brehw:     ECALL   ymxr_prehook"""
assert d.count(old) == 1; d = d.replace(old, new)
old = """                move.w  d0,(a6)+
                EUNLOCK
                movem.l (sp)+,d1/a2
.none:          rts
                .endif"""
new = """                move.w  d0,(a6)+
                EUNLOCK
                rts
                .endif"""
assert d.count(old) == 1; d = d.replace(old, new)
open(q, "w").write(d)
print("ok")
# Applied by hand after: the branches from the head of ymxr_bxrecut to
# .none and .other, and back to .entry and .recut, are bra.w and beq.w or
# bne.w, past a short branch's reach.
