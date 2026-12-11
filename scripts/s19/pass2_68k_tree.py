# Pass 2 of decision 19, the 68k half: with the lookup the pass after a
# start records it (ymxr_mlazy), and the first read resolves it.
T = '/private/tmp/claude-504/s/030295990810/scratchpad/s19/tree/68k/player/'
def load(name):
    return open(T + name).read()
def save(name, s):
    open(T + name, 'w').write(s)
def rep(s, a, b, name=''):
    assert s.count(a) == 1, (name, s.count(a), a[:70])
    return s.replace(a, b)
def cut(s, begin, end):
    i = s.index(begin); j = s.index(end, i)
    return s[:i] + s[j:], s[i:j]

b = load('buffer.S')
# the model's start routines move before ymxr_lwmap: the resolve calls them
b, mone = cut(b, "; A start in frame n - 1 of a source that plays once, whose row resets\n",
              "; After one start and no event, q of the start, d3, in the record a2\n")
b, mpre = cut(b, "; The prescaler of each select, 1 to 7.\n", "; The row whose tick stops")
b, mrows = cut(b, "; The row whose tick stops the timer of the source the record a2 starts\n",
               "                .if     YMXR_DEFER\n; Rule 4 of stage 4 (#473)")
mone = rep(mone, """; A start in frame n - 1 of a source that plays once, whose row resets
; the timer and the place, followed from it: the record a2 (ymxr_mfol).
""", """; A start in frame n - 1 of a source that plays once, whose row resets
; the timer and the place, followed from it: the record a2 (ymxr_mfol),
; or with the lookup at the first read, n then s + 1 in FX_FSTART
; (ymxr_bres).
""")
b = rep(b, """; q, d3.l in D and out q, for D of L or more (ymxr_mone): D over L rounded
""", mone + mpre + mrows + """; q, d3.l in D and out q, for D of L or more (ymxr_mone): D over L rounded
""")
b = rep(b, """; The list of recuts and its resolve (#473, decision 18), with the
; divisions the resolve shares with the model, here, before ymxr_lwmap,
; which copy.S reaches through the program counter.
""", """; The list of recuts and its resolve (#473, decisions 18 and 19), with
; the routines the resolve shares with the model, here, before
; ymxr_lwmap, which copy.S reaches through the program counter.
""")
# the pass after one start
b = rep(b, """                bpl.w   ymxr_bmodeled           ; a later start ended it
.one:           lea     ymxr_bmodeled(pc),a4
                lea     ymxr_mlater(pc),a5

""", """                bpl.w   ymxr_bmodeled           ; a later start ended it
.one:
                .if     YMXR_MAP
                move.l  WS_LEFT(a0),d0          ; n, s + 1
                add.l   WS_NEXT(a0),d0
                bsr.w   ymxr_mlazy              ; for the first read
                bra.w   ymxr_bmodeled
                .else
                lea     ymxr_bmodeled(pc),a4
                lea     ymxr_mlater(pc),a5
                bra.w   ymxr_mone
                .endif

""")
b = rep(b, """; After one start and no event, q of the start, d3, in the record a2
; (ymxr_mfol): its halt n + q, and the next event where it comes before
; it.
ymxr_mlater:""", """; After one start and no event, q of the start, d3, in the record a2
; (ymxr_mfol): its halt n + q, and the next event where it comes before
; it. With the lookup the pass records the start (ymxr_mlazy).
                .if     YMXR_MAP=0
ymxr_mlater:""")
b = rep(b, """                add.l   d0,d2                   ; n
                .if     YMXR_MAP
                move.l  d2,FX_FSTART(a2)        ; s + 1
                .endif
                move.l  d3,d1
""", """                add.l   d0,d2                   ; n
                move.l  d3,d1
""")
b = rep(b, """                neg.l   d1
                move.l  d1,WS_LEFT(a0)
.back:          jmp     (a4)
""", """                neg.l   d1
                move.l  d1,WS_LEFT(a0)
.back:          jmp     (a4)
                .endif
""")
b = rep(b, """.follow:        move.l  d3,d0
                .if     YMXR_MAP
                move.l  d2,FX_FSTART(a2)        ; s + 1
                .endif
                add.l   d2,d3
                move.l  d3,FX_FHALT(a2)         ; n + q
                move.b  #1,FX_MARK(a2)
                bra.s   .least
.start:         lea     .next(pc),a4            ; a start in frame n - 1
                lea     .follow(pc),a5
                bra.w   ymxr_mone
""", """                .if     YMXR_MAP
.start:         move.l  d2,d0                   ; a start in frame n - 1,
                bsr.w   ymxr_mlazy              ; for the first read
                bra.s   .next
                .else
.follow:        move.l  d3,d0
                add.l   d2,d3
                move.l  d3,FX_FHALT(a2)         ; n + q
                move.b  #1,FX_MARK(a2)
                bra.s   .least
.start:         lea     .next(pc),a4            ; a start in frame n - 1
                lea     .follow(pc),a5
                bra.w   ymxr_mone
                .endif
""")
b = rep(b, """; odd where an event is due: a start in frame n - 1 (ymxr_mone), a halt in
""", """; odd where an event is due: a start in frame n - 1 (ymxr_mone, with the
; lookup ymxr_mlazy), a halt in
""")
b = rep(b, """; count is 0. A start in frame n - 1 whose row resets the timer and the
; place (bits 7, 6 and 5) is followed from it (ymxr_mone). A start with
; bit 7, 6 or 5 clear is not followed: where a read of the select then
; differs from the timer, the tools print a warning (#473, decision 17).
; The select in the record is 0 from frame FX_FHALT on. With the lookup a
; recut of the followed source moves the halt: the record lists the recut
; (ymxr_bfol), the pass leaves the record as it is, and the first read
; that sets later frames resolves the list (ymxr_bres), which writes the
; halt and makes it the next event where it comes first. A start of
; another source, which writes FX_FIRST, ends the following. After one
; start and no event, the record whose FX_MARK is negative, the halt of
; the start is the next event where it comes before it (ymxr_mlater); an
; event whose halt a start ended is a pass that halts no timer. Otherwise
""", """; count is 0. A start in frame n - 1 whose row resets the timer and the
; place (bits 7, 6 and 5) is followed from it (ymxr_mone); with the lookup
; the pass records the start, and the first read that sets later frames
; follows it (ymxr_mlazy, ymxr_bres; #473, decision 19). A start with bit
; 7, 6 or 5 clear is not followed: where a read of the select then
; differs from the timer, the tools print a warning (#473, decision 17).
; A read of the select in the record returns 0 from frame FX_FHALT on.
; With the lookup a recut of the followed source moves the halt: the
; record lists the recut (ymxr_bfol), the pass leaves the record as it
; is, and the first read that sets later frames resolves the list
; (ymxr_bres), which writes the halt and makes it the next event where it
; comes first. A start of another source, which writes FX_FIRST, ends the
; following. After one start and no event, the record whose FX_MARK is
; negative, the halt of the start is the next event where it comes before
; it (ymxr_mlater); an event whose halt a start ended is a pass that halts
; no timer. Otherwise
""")
# the resolve of a start the model has not read: s + 1 from the pass
b = rep(b, """; A start the model has not read (FX_XN 0; emits.S, EMARK), d0 n: as the
; pass after a start reads it (ymxr_mone), from frame s + 1, s its frame
; in FX_FSTART, and with the halt in FX_FHALT and FX_MARK 1 (ymxr_bstq),
; or FX_MARK 0 where the start ends the following (ymxr_bste). A read in
; frame s leaves it to a later read.
.start:         move.l  d0,d2                   ; n
                .if     YMXR_DEFER
                move.l  FX_FSTART(a3),d0        ; s, the anchor's
                .else
                move.l  FX_FHALT(a3),d0         ; s: the next event at the
                or.l    #$FF000000,d0           ; start less the frames to
                add.l   FX_FSTART(a3),d0        ; it
                .endif
                addq.l  #1,d0                   ; s + 1
                cmp.l   d2,d0
                bgt.s   .out                    ; frame s
                move.l  d0,FX_FSTART(a3)
                move.l  d2,-(sp)
                movea.l a3,a2
""", """; A start the model has not read (FX_XN 0; ymxr_mlazy), d0 n: followed
; from frame s + 1 in FX_FSTART (ymxr_mone), with the halt in FX_FHALT
; and FX_MARK 1 (ymxr_bstq), or FX_MARK 0 where the start ends the
; following (ymxr_bste).
.start:
ymxr_bsts       equ     *
                move.l  d0,-(sp)                ; n
                movea.l a3,a2
""")
b = rep(b, """ymxr_bstop:     tst.b   FX_XN(a3)
                bne.w   ymxr_bres
                clr.b   FX_MARK(a3)
                rts
""", """ymxr_bstop:     tst.b   FX_XN(a3)
                bne.w   ymxr_bres
                clr.b   FX_MARK(a3)
                rts

; A start in frame n - 1 for the first read that sets later frames
; (#473, decision 19; ymxr_bres), the record a2 and n, s + 1, in d0: n in
; FX_FSTART, the source's first row in FX_FROM, FX_FSTOP below 0 where
; the following before is of another source (ymxr_mrows), and FX_MARK
; MARK_RECUTS with FX_XN 0. d0 clobbered.
ymxr_mlazy:     move.l  d0,FX_FSTART(a2)
                move.l  FX_FIRST(a2),d0
                cmp.l   FX_FROM(a2),d0
                beq.s   .same
                move.l  d0,FX_FROM(a2)
                st      FX_FSTOP(a2)
.same:          clr.b   FX_XN(a2)
                move.b  #MARK_RECUTS,FX_MARK(a2)
                rts
""")
save('buffer.S', b)

q = load('equates.S')
q = rep(q, """; MARK_RECUTS with FX_XN 0 is a start the model has not read (#473,
; decision 19; emits.S, EMARK): FX_FROM is its source's first row, and
; FX_FSTART its frame s, with the deferred start the anchor's, and
; otherwise the frame of the next event at the start, with WS_LEFT then
; in FX_FHALT; the first read resolves it (buffer.S, ymxr_bres).
""", """; MARK_RECUTS with FX_XN 0 is a start the model has not read (#473,
; decision 19): the pass after the start writes FX_FROM, its source's
; first row, and FX_FSTART, s + 1, and the first read resolves it
; (buffer.S, ymxr_mlazy and ymxr_bres).
""")
save('equates.S', q)


e = load('effect.S')
e = rep(e, """; One effect: the target kept, the source started or stopped, the timer's
""", """; A row that changes the timer of the record \\fx, where the record is of
; a start the model has not read (buffer.S, ymxr_mlazy): the start
; resolved first, at the rate it started with (#473, decision 19;
; ymxr_bres). a3 clobbered.
                .macro  ECOUNT  fx
                .if     YMXR_BUFFERED&YMXR_MAP
                cmp.b   #MARK_RECUTS,\\fx+FX_MARK(a0)
                bne.s   .c\\~
                tst.b   \\fx+FX_XN(a0)
                bne.s   .c\\~
                lea     \\fx(a0),a3
                bsr.w   ymxr_bres
.c\\~:
                .endif
                .endm

; One effect: the target kept, the source started or stopped, the timer's
""")
e = rep(e, """                QREAD   \\cn                     ; the count alone, or no column
                beq.w   \\{tick}_done
""", """                QREAD   \\cn                     ; the count alone, or no column
                beq.w   \\{tick}_done
                ECOUNT  \\fx
""")
e = rep(e, """; reset sets it at _sel, after its stop at _rstop. A stop ends the list
; of recuts with the running cut the list resolves (buffer.S, ymxr_bres).
                .if     YMXR_MAP
                cmp.b   #MARK_RECUTS,\\fx+FX_MARK(a0)
                bne.s   .ssel\\~
                lea     \\fx(a0),a3
                bsr.w   ymxr_bres
.ssel\\~:
""", """; reset sets it at _sel, after its stop at _rstop. A stop resolves the
; list of recuts for the running cut, and ends a start the model has not
; read (buffer.S, ymxr_bstop).
                .if     YMXR_MAP
                cmp.b   #MARK_RECUTS,\\fx+FX_MARK(a0)
                bne.s   .ssel\\~
                lea     \\fx(a0),a3
                bsr.w   ymxr_bstop
.ssel\\~:
""")
e = rep(e, """\\{tick}_rate:   READ    \\cn
""", """; the count and the select of a row: a start the model has not read
; resolved first (ECOUNT)
\\{tick}_rate:
                ECOUNT  \\fx
                READ    \\cn
""")
save('effect.S', e)
print('pass 2, 68k: applied')
