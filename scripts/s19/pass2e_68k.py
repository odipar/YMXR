"""Pass 2, a recut lists a start the model has not read (#473, decision
19, as lazy-events.md has the head: a list). TREE the tree, the worktree
by default."""
import os
TREE = os.environ.get('TREE', os.path.expanduser('~/git/YMXR-473'))
P = TREE + '/68k/player/'
texts = {}


def sub(f, old, new):
    s = texts.setdefault(f, open(P + f).read())
    assert s.count(old) == 1, (f, old)
    texts[f] = s.replace(old, new)


sub('equates.S', '''; MARK_RECUTS with FX_XN XN_START is a start the model has not read
; (#473, decision 19; emits.S, EHEAD): FX_FSTART and FX_FHALT are WS_NEXT
; and WS_LEFT at the start, the first long of FX_XD its source's first
; row, and the first read that sets later frames resolves it (buffer.S,
; ymxr_bres).
''', '''; MARK_RECUTS with FX_XN XN_START is a start the model has not read
; (#473, decision 19; emits.S, EHEAD): FX_FSTART and FX_FHALT are WS_NEXT
; and WS_LEFT at the start, the first long of FX_XD its source's first
; row, and the first read that sets later frames resolves it (buffer.S,
; ymxr_bres). A recut whose writer reads the timer at play lists the
; start's recuts instead (ymxr_bxsel): FX_XN XN_LIST plus the entries,
; FX_FSTART s + 1, FX_FROM the first row and FX_XR the start's cut, and
; the resolve computes T first.
''')
sub('equates.S', '''XN_START        equ     $FF
''', '''XN_START        equ     $FF
XN_LIST         equ     $40
''')

sub('emits.S', '''; FX_FSTART and FX_FHALT, and \\from, the source's first row, in FX_XD;
; the first read that sets later frames resolves it (buffer.S, ymxr_bres).
''', '''; FX_FSTART and FX_FHALT, and \\from, the source's first row, in FX_XD;
; the first read that sets later frames resolves it (buffer.S, ymxr_bres),
; and a recut can list the start's recuts first (ymxr_bxsel).
''')

# buffer.S: bxsel
sub('buffer.S', '''; identity, which moves to cnt (ymxr_brecut, .fmove); 65,536 frames or
; more past the start; after another source's start; and where the start
; is not read yet, FX_XN XN_START, past XN_MOST. d1 clobbered.
''', '''; identity, which moves to cnt (ymxr_brecut, .fmove); 65,536 frames or
; more past the start; and after another source's start. A start the
; model has not read, FX_XN XN_START, on a running timer becomes a list
; where the recut joins it (decision 19, lazy-events.md): s + 1 into
; FX_FSTART, its first row into FX_FROM where FX_FROM is another row,
; with FX_FSTOP below 0 (ymxr_mrows), its cut into FX_XR, and XN_LIST
; into FX_XN, which the resolve reads as the start (ymxr_bres). A start
; on a stopped timer, select 0, resolves first. d1 clobbered.
''')
sub('buffer.S', '''ymxr_bxsel:     move.l  FX_FIRST(a3),d0
                cmp.l   FX_FROM(a3),d0
                bne.s   .res                    ; another source's start
                tst.b   d2
                bpl.s   .open
                btst    #6,d2
                bne.s   .res                    ; the timer's reset
.open:          cmp.b   #XN_MOST,FX_XN(a3)
                bcc.s   .res                    ; full, or a start
''', '''ymxr_bxsel:     move.l  FX_FIRST(a3),d0
                cmp.l   FX_FROM(a3),d0
                bne.w   .other                  ; another source's start, or
                tst.b   d2                      ; a start not read
                bpl.s   .open
                btst    #6,d2
                bne.s   .res                    ; the timer's reset
.open:          cmp.b   #XN_MOST,FX_XN(a3)
                bcc.s   .full                   ; full, or a start not read
''')
sub('buffer.S', '''.res:           bsr.w   ymxr_bres
                move.b  FX_SELECT(a3),d0
                tst.b   d2
                bpl.s   .kept
                btst    #6,d2
                beq.s   .kept
                move.b  d0,d3                   ; the select before the reset
.kept:          rts

; A select the row writes''', '''.res:           bsr.w   ymxr_bres
                move.b  FX_SELECT(a3),d0
                tst.b   d2
                bpl.s   .kept
                btst    #6,d2
                beq.s   .kept
                move.b  d0,d3                   ; the select before the reset
.kept:          rts
.other:         tst.b   FX_XN(a3)
                bpl.s   .res                    ; another source's start
                cmp.l   FX_XD(a3),d0            ; a start not read: its
                bne.s   .res                    ; first row in FX_XD
                tst.b   d2
                bpl.s   .from
                btst    #6,d2
                bne.s   .res                    ; the timer's reset
.from:          move.l  d0,FX_FROM(a3)          ; its first row, and no stop
                st      FX_FSTOP(a3)            ; row yet (ymxr_mrows)
                bra.s   .head
.full:          move.b  FX_XN(a3),d1
                bmi.s   .raw                    ; a start not read
                cmp.b   #XN_LIST,d1
                bcs.s   .res                    ; full
                cmp.b   #XN_LIST+XN_MOST,d1
                bcs.w   .room                   ; a start's recuts
                bra.s   .res                    ; full
.raw:           cmp.l   FX_XD(a3),d0            ; its first row in FX_FROM
                beq.s   .head
.hres:          bra.w   .res
.head:          moveq   #7,d0
                and.b   FX_SELECT(a3),d0
                beq.s   .hres                   ; on a stopped timer
                BXROOM  .hres
                move.l  FX_FHALT(a3),d0         ; s + 1: WS_LEFT and WS_NEXT
                or.l    #$FF000000,d0           ; at the start
                add.l   FX_FSTART(a3),d0
                addq.l  #1,d0
                move.l  WS_LEFT(a0),d1
                or.l    #$FF000000,d1
                add.l   WS_NEXT(a0),d1          ; n
                sub.l   d0,d1
                addq.l  #1,d1                   ; the frame less s
                cmp.l   #65535,d1
                bhi.w   .res
                move.l  d0,FX_FSTART(a3)
                move.b  FX_CRUN(a3),FX_XR(a3)   ; row F the first tick reads
                move.w  d1,FX_XD(a3)            ; the recut's frame less s
                move.b  #XN_LIST,FX_XN(a3)
                moveq   #7,d0
                rts

; A select the row writes''')
sub('buffer.S', '''; The frame being prepared less s, s the frame of the start the record a3
; follows (FX_FSTART, s + 1), in d1:''', '''; The tests of ymxr_bxsel where a recut joins the list: a branch to \\1
; where the recut and the running cut are of cut 0, and where the recut's
; class has a writer without a testing entry. d0 clobbered.
                .macro  BXROOM  res
                move.b  FX_CRUN(a3),d0
                or.b    FX_CUT(a3),d0
                beq.s   \\res                    ; cut 0 to cut 0
                move.b  FX_SHAPE(a3),d0
                cmp.b   #4,d0
                blt.s   \\res                    ; not a counted kind
                tst.b   FX_RUN(a3)
                bne.s   .day\\~                  ; a mapping's: ymxr_pxk
                tst.b   FX_BLOOK(a3)
                beq.s   .day\\~                  ; cnt: ymxr_pnc
                cmp.b   #4,d0
                beq.s   \\res                    ; the lookup instance
                cmp.b   #7,d0                   ; moves to cnt
                beq.s   \\res
.day\\~:
                .endm

; The frame being prepared less s, s the frame of the start the record a3
; follows (FX_FSTART, s + 1), in d1:''')
sub('buffer.S', '''.open:          cmp.b   #XN_MOST,FX_XN(a3)
                bcc.s   .full                   ; full, or a start not read
                move.b  FX_CRUN(a3),d0
                or.b    FX_CUT(a3),d0
                beq.s   .res                    ; cut 0 to cut 0
                move.b  FX_SHAPE(a3),d0
                cmp.b   #4,d0
                blt.s   .res                    ; not a counted kind
                tst.b   FX_RUN(a3)
                bne.s   .day                    ; a mapping's: ymxr_pxk
                tst.b   FX_BLOOK(a3)
                beq.s   .day                    ; cnt: ymxr_pnc
                cmp.b   #4,d0
                beq.s   .res                    ; the lookup instance
                cmp.b   #7,d0                   ; moves to cnt
                beq.s   .res
.day:
                XDAY
''', '''.open:          cmp.b   #XN_MOST,FX_XN(a3)
                bcc.w   .full                   ; full, or a start not read
.room:          BXROOM  .res
                XDAY
''')
sub('buffer.S', '''                moveq   #0,d0                   ; the entry's frame less s
                move.b  FX_XN(a3),d0            ; (ymxr_bfol)
                add.w   d0,d0
                move.w  d1,FX_XD(a3,d0.w)
''', '''                moveq   #XN_LIST-1,d0           ; the entry's frame less s
                and.b   FX_XN(a3),d0            ; (ymxr_bfol)
                add.w   d0,d0
                move.w  d1,FX_XD(a3,d0.w)
''')

# bfol .add: the index past XN_LIST
sub('buffer.S', '''.add:           moveq   #0,d0                   ; the entry's kept cut, after
                move.b  FX_XN(a3),d0            ; its frame less s
                bmi.s   .out                    ; a start in its frame
                move.b  FX_CUT(a3),FX_XC(a3,d0.w)
''', '''.add:           moveq   #0,d0                   ; the entry's kept cut, after
                move.b  FX_XN(a3),d0            ; its frame less s
                bmi.s   .out                    ; a start in its frame
                and.b   #XN_LIST-1,d0           ; a start's recuts
                move.b  FX_CUT(a3),FX_XC(a3,d0.w)
''')

# bxrun: the entries past XN_LIST
sub('buffer.S', '''; more past the start, and after another source's start. d1 kept; d0
; clobbered.
ymxr_bxrun:''', '''; more past the start, and after another source's start. The recuts of
; a start the model has not read, XN_LIST plus the entries (ymxr_bxsel),
; are a list as any other. d1 kept; d0 clobbered.
ymxr_bxrun:''')
sub('buffer.S', '''                cmp.b   #XN_MOST,FX_XN(a3)
                bcc.w   ymxr_bres               ; full
                move.l  d1,-(sp)
                XDAY
                cmp.l   #65535,d1
                bhi.s   .far
                moveq   #0,d0
                move.b  FX_XN(a3),d0
                move.b  #XC_SELECT,FX_XC(a3,d0.w)
''', '''                moveq   #XN_LIST-1,d0
                and.b   FX_XN(a3),d0            ; the entries
                cmp.b   #XN_MOST,d0
                bcc.w   ymxr_bres               ; full
                move.l  d1,-(sp)
                XDAY
                cmp.l   #65535,d1
                bhi.s   .far
                moveq   #XN_LIST-1,d0
                and.b   FX_XN(a3),d0
                move.b  #XC_SELECT,FX_XC(a3,d0.w)
''')


# buffer.S: the resolve computes T where the first entry is in frame s
sub('buffer.S', '''; After another source's start FX_MARK is 0. Every register kept.
ymxr_bres:''', '''; After another source's start FX_MARK is 0. Where the record lists the
; recuts of a start the model has not read, XN_LIST plus the entries
; (ymxr_bxsel), T is computed first, for the select and the count as
; ymxr_mone computes it under FX_KEY, and FPH is 0, as ymxr_bfol writes
; it for the first entry of a start's following. Every register kept.
ymxr_bres:''')
sub('buffer.S', '''                bmi.w   .start                  ; a start not read yet
                move.l  d0,-(sp)                ; n
                moveq   #-1,d0                  ; L over T: Lq at 4(sp), -1
''', '''                bmi.w   .start                  ; a start not read yet
                move.l  d0,-(sp)                ; n
                cmp.b   #XN_LIST,FX_XN(a3)
                bcs.s   .tkey                   ; T known
ymxr_bstl       equ     *
                move.l  (a3),d1                 ; the select and the count
                and.l   #$FFFF00,d1             ; against FX_KEY
                cmp.l   FX_KEY(a3),d1
                beq.s   .tkey0
                move.l  d1,FX_KEY(a3)
                moveq   #-1,d1                  ; none yet
                move.l  d1,FX_RLIM(a3)
                move.l  d1,FX_RQ(a3)
                moveq   #7,d1
                and.b   FX_SELECT(a3),d1
                add.w   d1,d1
                lea     ymxr_mpre-2(pc),a1
                move.w  (a1,d1.w),d1            ; the prescaler
                moveq   #0,d2
                move.b  FX_COUNT(a3),d2         ; the count, 0 for 256
                bne.s   .tcount
                move.w  #256,d2
.tcount:        mulu    d2,d1
                move.w  d1,FX_T(a3)
.tkey0:
                .if     YMXR_DEFER
                clr.l   FX_FPH(a3)              ; tick 0 at its play call
                .endif
.tkey:          moveq   #-1,d0                  ; L over T: Lq at 4(sp), -1
''')
sub('buffer.S', '''                moveq   #0,d6
                move.b  FX_XN(a3),d6
                subq.w  #1,d6                   ; the entries less 1
''', '''                moveq   #XN_LIST-1,d6
                and.b   FX_XN(a3),d6
                subq.w  #1,d6                   ; the entries less 1
''')


for f, s in texts.items():
    open(P + f, 'w').write(s)
