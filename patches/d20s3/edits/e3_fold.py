# The pass test inside ymxr_mpf at PD, a start left by the pass or a
# recut resolved by the next pass with FX_AOK as it was (ymxr_mleft), the
# entry without n, and the tail of ymxr_bxrecut with one ymxr_kindof.
import sys, re
p = sys.argv[1]
s = open(p).read()

def rep(old, new):
    global s
    assert s.count(old) == 1, old[:80]
    s = s.replace(old, new)

def cut(start, end, new):
    """Replace from the line starting with start up to (not including) end."""
    global s
    i = s.index(start)
    j = s.index(end, i)
    s = s[:i] + new + s[j:]

# the pass
cut("; A start armed in frame n - 1 (FX_PENDING $80): where its switch can",
    ".due:           move.b  FX_PENDING(a2),d0",
"""; A start armed in frame n - 1 (FX_PENDING $80): its switch predicted,
; or where it comes after frame n, left to the next pass, $81 (ymxr_mpf).
; A start the pass of frame n - 1 left ($81), or with the lookup whose
; running source a recut in frame n - 1 moved ($82): its switch predicted
; (ymxr_mleft). A start pending whose switch the model predicts ($FF):
; the switch in frame FX_PF, an event, and from that frame on the record
; the armed start's (ymxr_mperf). Otherwise ($FE) the start stays pending
; in the model.
.pend:          move.b  FX_PENDING(a2),d0
                cmp.b   #$FE,d0
                bcc.s   .due                    ; predicted, or unpredictable
                cmp.b   #$80,d0
                bne.s   .left
                bsr.w   ymxr_mpf
                bra.s   .due
.left:          bsr.w   ymxr_mleft
""")

# ymxr_mpf: $FE at the exits that leave the start unpredictable, and the
# test at PD
rep("""ymxr_mpf:       move.b  #$FE,FX_PENDING(a2)
                tst.b   FX_AOK(a2)
                beq.s   .none
                moveq   #7,d1                   ; T of the running source:
                and.b   FX_ASEL(a2),d1          ; the prescaler times the
                bne.s   .on                     ; count, 0 for 256
.none:          rts
""", """ymxr_mpf:       tst.b   FX_AOK(a2)
                beq.s   .none
                moveq   #7,d1                   ; T of the running source:
                and.b   FX_ASEL(a2),d1          ; the prescaler times the
                bne.s   .on                     ; count, 0 for 256
.none:          move.b  #$FE,FX_PENDING(a2)
                rts
""")
rep("""                sub.l   FX_AS(a2),d4            ; r
                cmp.l   #65535,d4
                bhi.w   .back
                moveq   #0,d0                   ; r L, rounded up""",
"""                sub.l   FX_AS(a2),d4            ; r
                cmp.l   #65535,d4
                bhi.w   .far
                moveq   #0,d0                   ; r L, rounded up""")
rep(""".pd:            tst.w   WS_G(a0)
                bne.w   .g
                move.l  d0,FX_PD(a2)""", """.pd:            cmp.b   #$80,FX_PENDING(a2)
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
                bne.w   .g
                move.l  d0,FX_PD(a2)""")
rep(""".set:           st      FX_PENDING(a2)
.back:          move.l  a4,d4
                move.l  a5,d5
                rts
.now:""", """.far:           move.b  #$FE,FX_PENDING(a2)
                bra.s   .back
.set:           st      FX_PENDING(a2)
.back:          move.l  a4,d4
                move.l  a5,d5
                rts
.now:""")

# the comment of ymxr_mpf: the pass's test
rep("""; rounded down; FX_PENDING is then $FF, and where q is 0 ymxr_mperf""",
    """; rounded down; FX_PENDING is then $FF, and where q is 0 ymxr_mperf""")

# ymxr_mtest and ymxr_mres replaced by ymxr_mleft
cut("; The pass after an arming (FX_PENDING $80), the record a2 and n in d2:",
    "; E and RR of the entry of ymxr_mres: the words of FX_PD.",
"""; The switch of a start the pass of frame n - 1 left (FX_PENDING $81;
; ymxr_mpf), the record a2 and n in d2: predicted as that pass predicts
; it, ymxr_mpf with n - 1. With the lookup, the switch of a start whose
; running source a recut in frame n - 1 moved ($82; ymxr_bxrecut): as the
; recut predicts it, from the words E and RR that ymxr_mend read before
; it, in FX_PD (ymxr_mgiven). The anchor moves to frame n - 1's play call
; under the running cut before the recut, tick 0 the last tick before it
; (ymxr_mpfw), and where the switch is then predictable, row AR is row F
; of the new cut where that cut excludes it, and the switch is predicted
; again under the new cut (ymxr_mpfs). FX_AOK is set while it runs, as it
; was at that pass or that recut. d0, d1, d3, a1, a4 and a5 clobbered.
ymxr_mleft:     move.b  FX_AOK(a2),-(sp)
                st      FX_AOK(a2)
                .if     YMXR_MAP
                cmp.b   #$81,FX_PENDING(a2)
                bne.s   .entry
                .endif
                subq.l  #1,d2
                bsr.w   ymxr_mpf
                addq.l  #1,d2
                .if     YMXR_MAP
                bra.s   .back
.entry:         lea     ymxr_mgiven(pc),a5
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
                .endif
.back:          move.b  (sp)+,FX_AOK(a2)
                rts
                .if     YMXR_MAP

""")
rep("; E and RR of the entry of ymxr_mres: the words of FX_PD.",
    "; E and RR of the entry of ymxr_mleft: the words of FX_PD.")

# ymxr_bxrecut, from its comment to ymxr_bxplace's comment
cut("; ymxr_brecut while a start is pending, as ymxr_recut (cut.S) recuts then:",
    "; The armed handler of a start pending placed again after a recut, as",
"""; ymxr_brecut while a start is pending, as ymxr_recut (cut.S) recuts then:
; one window at level 7 has the class's move in the running bank, the
; armed handler placed again at L + 1 of the new cut (ymxr_bxplace) and
; the hook moved to the handler the model then runs (ymxr_brehook). The
; model's anchor moves to this frame's play call under the running cut,
; tick 0 the last tick before it (ymxr_mpfs), where row AR is the place,
; row F of the new cut where that cut excludes the place; then the switch
; is predicted again under the new cut. Where FX_AOK is set, the next
; advance's pass makes both (ymxr_mleft) out of an entry: FX_PENDING $82
; and the words E and RR of ymxr_mend before the recut in FX_PD. Where it
; is clear the switch is unpredictable, $FE. A second recut in the frame
; resolves the entry first; a recut where E or RR is past a word moves
; the anchor in the frame. a3 the record, d4 the effect and a5 its cnt;
; d0, d1, d4, d5, a4 and a5 clobbered.
ymxr_bxrecut:   movem.l d2-d3/d6/a1-a2/a5,-(sp)
                move.w  d4,-(sp)                ; the effect
                movea.l a3,a2
                cmp.b   #$82,FX_PENDING(a3)
                bne.s   .entry
                bsr.s   .n
                bsr.w   ymxr_mleft              ; a second recut in the frame
.entry:         tst.b   FX_AOK(a3)
                beq.s   .none
                bsr.w   ymxr_mend               ; E and RR before the recut
                cmp.l   #$FFFF,d0
                bhi.s   .frame
                cmp.l   #$FFFF,d1
                bhi.s   .frame
                move.w  d0,FX_PD(a3)
                move.w  d1,FX_PD+2(a3)
                move.b  #$82,FX_PENDING(a3)
                addq.b  #4,WS_LEFT(a0)          ; the next advance's pass
                bra.s   .recut
.none:          move.b  #$FE,FX_PENDING(a3)
.recut:         ELOCK
                move.w  (sp),d4
                movea.l 22(sp),a5               ; the cnt
                bsr.w   ymxr_brecut0
                bra.s   .place
.frame:         bsr.s   .n
                bsr.w   ymxr_mpfs
                movea.l a3,a2
                ELOCK
                move.w  (sp),d4
                movea.l 22(sp),a5               ; the cnt
                bsr.w   ymxr_brecut0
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
; the running handler and its kind, which ymxr_brehook reads, as
; ymxr_brun and ymxr_kindof read them; a square and a source of one row
; keep the hook
.place:         move.w  (sp),d4
                bsr.w   ymxr_bxplace
                move.b  FX_SHAPE(a3),d3
                bmi.s   .keep
                cmp.b   #1,d3
                beq.s   .keep
                bsr.w   ymxr_kindof             ; d0 the lookup kind
                move.w  (sp),d6
                move.w  d6,d5
                add.w   d5,d5                   ; two bytes an effect
                tst.b   FX_BLOOK(a3)
                bne.s   .look
                move.w  d1,d0                   ; the identity kind
                ext.w   d3
                add.w   d3,d3
                lea     ymxr_bshapes(pc),a4
                adda.w  2(a4,d3.w),a4
                adda.w  (a4,d5.w),a4
                bra.s   .bank
.look:          move.w  d0,d3
                lsl.w   #KD_SHIFT,d3
                add.w   d5,d3                   ; in its descriptor, the
                lea     ymxr_kinds(pc),a4       ; effect's instance
                move.w  KD_AT(a4,d3.w),d3
                lea     ymxr_tick0-ymxr_kinds(a4),a4
                adda.w  d3,a4
.bank:          adda.w  FX_BBANK(a3),a4
                bsr.w   ymxr_brehook
                bra.s   .out
.keep:          EUNLOCK
.out:           move.w  (sp)+,d4
                movem.l (sp)+,d2-d3/d6/a1-a2/a5
                rts
; n + 1 in d2, n the frame of the advance, as ymxr_banchor reads it, and
; the record in a2
.n:             move.l  WS_LEFT(a0),d2
                lsl.l   #8,d2
                asr.l   #8,d2
                add.l   WS_NEXT(a0),d2
                addq.l  #1,d2
                movea.l a3,a2
                rts

""")
open(p, "w").write(s)
print("ok")
