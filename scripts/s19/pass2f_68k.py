"""Pass 2, the cost of a testing entry (#473, decisions 18 and 19): the
test's values from a table of the four timers, and ymxr_bkc's length of
the values as a constant. TREE the tree, the worktree by default."""
import os
TREE = os.environ.get('TREE', os.path.expanduser('~/git/YMXR-473'))
P = TREE + '/68k/player/'
texts = {}


def sub(f, old, new):
    s = texts.setdefault(f, open(P + f).read())
    assert s.count(old) == 1, (f, old)
    texts[f] = s.replace(old, new)


sub('buffer.S', '''; The test's values of a testing entry (PTEST), appended at a6 for the
; effect d4 (BTEST): the timer's control register, a byte for the length
; of the values, and the timer's bits, $F0 for Timer C and $0F otherwise;
; d5 the length's address, which BTLEN writes once the values are
; appended.
ymxr_btest:     move.l  a1,-(sp)
                lea     ymxr_timers(pc),a1
                move.w  d4,d5
                lsl.w   #3,d5
                adda.w  d5,a1
                move.w  2(a1),(a6)+             ; the control register
                move.l  a6,d5                   ; the length's byte
                addq.l  #1,a6
                move.b  #$0F,(a6)+
                btst    #2,7(a1)                ; the select's shift
                beq.s   .bits
                move.b  #$F0,-1(a6)             ; Timer C's, bits 6 to 4
.bits:          movea.l (sp)+,a1
                rts
''', '''; The test's values of a testing entry (PTEST), appended at a6 for the
; effect d4 (BTEST): the timer's control register, a byte for the length
; of the values, and the timer's bits, $F0 for Timer C and $0F otherwise;
; d5 the length's address, which BTLEN or BTEST writes once the values
; are appended.
ymxr_btest:     move.w  d4,d5
                add.w   d5,d5
                add.w   d5,d5
                move.l  .tests(pc,d5.w),(a6)+
                move.l  a6,d5
                subq.l  #2,d5                   ; the length's byte
                rts
; Each effect's timer: its control register, as ymxr_timers lists it, a
; byte for the length and the timer's bits.
.tests:         dc.w    $FA19,$000F
                dc.w    $FA1D,$000F
                dc.w    $FA1B,$000F
                dc.w    $FA1D,$00F0             ; Timer C's, bits 6 to 4
''')

sub('buffer.S', '''; The call of a recut's writer \\1, appended at a6, of the record a3 and
; the effect d4: where the record lists a recut before this one (FX_XN 2
; or more, ymxr_bfol), the call of its testing entry \\2 and the test's
; values (ymxr_btest). The address of the length's byte of the values,
; or 0, goes on the stack for BTLEN. d5 clobbered.
                .macro  BTEST
                moveq   #0,d5
                cmp.b   #MARK_RECUTS,FX_MARK(a3)
                bne.s   .pw\\~
                cmp.b   #2,FX_XN(a3)
                bcs.s   .pw\\~
                move.l  #$4EAC0000+((\\2-ymxr_bbase)&$FFFF),(a6)+
                bsr.w   ymxr_btest
                bra.s   .tw\\~
.pw\\~:
                move.l  #$4EAC0000+((\\1-ymxr_bbase)&$FFFF),(a6)+
.tw\\~:
                move.l  d5,-(sp)                ; the length's byte, or 0
                .endm
''', '''; The call of a recut's writer, appended at a6, of the record a3 and the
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
''')

sub('buffer.S', '''; ymxr_brecut where cnt runs, shape 4 or 7 through the identity, the
; instance a5: the call of ymxr_pnc, or of its testing entry (BTEST), and
; its values out of the running cut F to L of the running source, and
; FX_ROWS.
ymxr_bkc:       move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs
                BTEST   ymxr_pnc,ymxr_pnct
''', '''; ymxr_brecut where cnt runs, shape 4 or 7 through the identity, the
; instance a5: the call of ymxr_pnc, or of its testing entry (BTEST), and
; its values out of the running cut F to L of the running source, and
; FX_ROWS. The values are the handler, the place at row F, L - F, the
; loop word, the loop cell and the last row's place (ymxr_pnc1).
                .if     YMXR_PCREL
PNC_VALUES      equ     4+2+2+2+2+2
                .else
PNC_VALUES      equ     4+4+4+2+4+2
                .endif
ymxr_bkc:       move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs
                BTEST   ymxr_pnc,ymxr_pnct,PNC_VALUES
''')
sub('buffer.S', '''                move.w  d3,(a6)+                ; the last row's place
                move.l  (sp)+,d3
                BTLEN
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)''', '''                move.w  d3,(a6)+                ; the last row's place
                move.l  (sp)+,d3
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)''')

for f, s in texts.items():
    open(P + f, 'w').write(s)
