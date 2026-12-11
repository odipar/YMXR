"""Pass 4a: a recut of a source that plays once the model does not follow
reads the timer at play (#473, decision 20; fixture 05). TREE the tree,
the worktree by default."""
import os
TREE = os.environ.get('TREE', os.path.expanduser('~/git/YMXR-473'))
P = TREE + '/68k/player/'
texts = {}


def sub(f, old, new):
    s = texts.setdefault(f, open(P + f).read())
    assert s.count(old) == 1, (f, old)
    texts[f] = s.replace(old, new)


sub('buffer.S', '''; The call of a recut's writer, appended at a6, of the record a3 and the
; effect d4: where the record lists a recut before this one (FX_XN 2 or
; more, ymxr_bfol) or the recuts of a start the model has not read
; (XN_LIST, ymxr_bxsel), the call of its testing entry and the test's
; values (ymxr_btest). With a length the values are of that length;
; without one the address of the length's byte, or 0, goes on the stack
; for BTLEN. d5 clobbered.
                .macro  BTEST   writer,testing,length
                .if     \\?length=0
                moveq   #0,d5
                .endif
                cmp.b   #MARK_RECUTS,FX_MARK(a3)
                bne.s   .pw\\~
                cmp.b   #2,FX_XN(a3)
                bcs.s   .pw\\~
                move.l  #$4EAC0000+((\\testing-ymxr_bbase)&$FFFF),(a6)+
                bsr.w   ymxr_btest
                .if     \\?length
                move.b  #\\length,-2(a6)
                .endif
                bra.s   .tw\\~
.pw\\~:
                move.l  #$4EAC0000+((\\writer-ymxr_bbase)&$FFFF),(a6)+
.tw\\~:
                .if     \\?length=0
                move.l  d5,-(sp)                ; the length's byte, or 0
                .endif
                .endm
''', '''; The call of a recut's writer, appended at a6, of the record a3 and the
; effect d4: where the record lists a recut before this one (FX_XN 2 or
; more, ymxr_bfol) or the recuts of a start the model has not read
; (XN_LIST, ymxr_bxsel), and where the model does not follow a source
; that plays once (FX_MARK 0), whose halt it then does not know, the
; call of its testing entry and the test's values (ymxr_btest). With a
; length the values are of that length; without one the address of the
; length's byte, or 0, goes on the stack for BTLEN. d5 clobbered.
                .macro  BTEST   writer,testing,length
                cmp.b   #MARK_RECUTS,FX_MARK(a3)
                beq.s   .ls\\~
                tst.b   FX_MARK(a3)
                bne.s   .pw\\~                   ; followed
                move.l  a1,-(sp)
                movea.l FX_FIRST(a3),a1
                move.l  DT_REPEAT-DT_PAYLOAD(a1),d5
                cmp.l   DT_ROWS-DT_PAYLOAD(a1),d5
                movea.l (sp)+,a1
                beq.s   .tt\\~                   ; RR at R: it plays once
                bra.s   .pw\\~
.ls\\~:          cmp.b   #2,FX_XN(a3)
                bcs.s   .pw\\~
.tt\\~:          move.l  #$4EAC0000+((\\testing-ymxr_bbase)&$FFFF),(a6)+
                bsr.w   ymxr_btest
                .if     \\?length
                move.b  #\\length,-2(a6)
                .else
                move.l  d5,-(sp)                ; the length's byte
                .endif
                bra.s   .tw\\~
.pw\\~:
                .if     \\?length=0
                clr.l   -(sp)                   ; no length's byte
                .endif
                move.l  #$4EAC0000+((\\writer-ymxr_bbase)&$FFFF),(a6)+
.tw\\~:
                .endm
''')

sub('buffer.S', '''; of a source following follows lists the recut (ymxr_bfol), and a recut
; after the first entry calls the testing entry of ymxr_pnc or ymxr_pxk,
; which reads the timer at play (BTEST). a3 the record, d4 the effect and
; a5 its cnt (effect.S, CNTOF). d0, d1, d4, d5, a4 and a5 clobbered.
''', '''; of a source following follows lists the recut (ymxr_bfol), and a recut
; after the first entry, or of a source that plays once and that the
; model does not follow, calls the testing entry of ymxr_pnc or
; ymxr_pxk, which reads the timer at play (BTEST). a3 the record, d4 the
; effect and a5 its cnt (effect.S, CNTOF). d0, d1, d4, d5, a4 and a5
; clobbered.
''')

for f, s in texts.items():
    open(P + f, 'w').write(s)
