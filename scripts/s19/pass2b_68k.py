# Pass 2 of decision 19, the 68k half: with the lookup EMARK writes the
# head of a followed start, FX_XN XN_START, and the first read resolves it.
import os
T = os.environ.get('TREE', '/Users/rapido/git/YMXR-473') + '/68k/player/'
def load(name):
    return open(T + name).read()
def save(name, s):
    open(T + name, 'w').write(s)
def rep(s, a, b, n=1):
    assert s.count(a) == n, (s.count(a), a[:80])
    return s.replace(a, b)
def cut(s, begin, end):
    i = s.index(begin); j = s.index(end, i)
    return s[:i] + s[j:], s[i:j]

# ---------------------------------------------------------------- equates
q = load('equates.S')
q = rep(q, """; MARK_RECUTS with FX_XN 0 is a start the model has not read (#473,
; decision 19; emits.S, EMARK): FX_FROM is its source's first row, and
; FX_FSTART its frame s, with the deferred start the anchor's, and
; otherwise the frame of the next event at the start, with WS_LEFT then
; in FX_FHALT; the first read resolves it (buffer.S, ymxr_bres).
""", """; MARK_RECUTS with FX_XN XN_START is a start the model has not read
; (#473, decision 19; emits.S, EHEAD): FX_FSTART and FX_FHALT are WS_NEXT
; and WS_LEFT at the start, the first long of FX_XD its source's first
; row, and the first read that sets later frames resolves it (buffer.S,
; ymxr_bres).
""")
q = rep(q, """XN_MOST         equ     4
""", """XN_MOST         equ     4
XN_START        equ     $FF
""")
save('equates.S', q)

# ------------------------------------------------------------------ emits
m = load('emits.S')
m = rep(m, """; A start of a source that plays once, for the model (buffer.S,
; ymxr_mfol). Where the row resets the timer and the place (bits 7, 6
; and 5 of the control byte d2), the next advance reads the start: d2 at
; FX_MARK of the record a3, and 2 added to the high byte of WS_LEFT.
; Otherwise FX_MARK is 0, which ends the following of the effect.
                .macro  EMARK
                cmp.b   #$E0,d2
                bcc.s   .f\\~
                clr.b   FX_MARK(a3)
                bra.s   .m\\~
.f\\~:           move.b  d2,FX_MARK(a3)
                addq.b  #2,WS_LEFT(a0)
.m\\~:
                .endm

; The loop word of a start's values: LOOPW where d0, the loop cell, is a
; row, and \\once where the source plays once, whose start the model
; reads (EMARK).
                .macro  EWLOOP  once
                tst.l   d0
                bne.s   .l\\~
                EMARK
""", """; The head of a followed start with the lookup (EMARK; #473, decision
; 19): FX_MARK MARK_RECUTS and FX_XN XN_START, WS_NEXT and WS_LEFT in
; FX_FSTART and FX_FHALT, and \\from, the source's first row, in FX_XD;
; the first read that sets later frames resolves it (buffer.S, ymxr_bres).
                .macro  EHEAD   from
                move.b  #MARK_RECUTS,FX_MARK(a3)
                st      FX_XN(a3)
                move.l  WS_NEXT(a0),FX_FSTART(a3)
                move.l  WS_LEFT(a0),FX_FHALT(a3)
                move.l  \\from,FX_XD(a3)
                .endm

; A start of a source that plays once, for the model (buffer.S,
; ymxr_mfol), \\from its first row. Where the row resets the timer and the
; place (bits 7, 6 and 5 of the control byte d2), the next advance reads
; the start: d2 at FX_MARK of the record a3, and 2 added to the high byte
; of WS_LEFT. With the lookup the start writes the head (EHEAD), and an
; arming, a3 the mirror, writes FX_AMARK and WS_LEFT as before. Otherwise
; FX_MARK is 0, which ends the following of the effect.
                .macro  EMARK   from
                cmp.b   #$E0,d2
                bcc.s   .f\\~
                clr.b   FX_MARK(a3)
                bra.s   .m\\~
                .if     YMXR_MAP
.a\\~:           move.b  d2,FX_MARK(a3)
                addq.b  #2,WS_LEFT(a0)
                bra.s   .m\\~
.f\\~:           tst.b   WS_ARMING(a0)
                bne.s   .a\\~
                EHEAD   \\from
                .else
.f\\~:           move.b  d2,FX_MARK(a3)
                addq.b  #2,WS_LEFT(a0)
                .endif
.m\\~:
                .endm

; The loop word of a start's values: LOOPW where d0, the loop cell, is a
; row, and \\once where the source plays once, whose start the model
; reads (EMARK), \\from its first row.
                .macro  EWLOOP  once,from
                tst.l   d0
                bne.s   .l\\~
                EMARK   \\from
""")
save('emits.S', m)

# ------------------------------------------------------------------ start
s = load('start.S')
for once, frm in (('TW2_ONCEW', 'FX_FIRST(a3)'), ('TW3_ONCEW', 'FX_FIRST(a3)'),
                  ('TICKC_ONCEW', 'a4'), ('TWC_ONCEW', 'FX_FIRST(a3)'),
                  ('TWCT_ONCEW', 'FX_FIRST(a3)')):
    s = rep(s, "                EWLOOP  %s\n" % once,
            "                EWLOOP  %s,%s\n" % (once, frm))
save('start.S', s)

# ----------------------------------------------------------------- buffer
b = load('buffer.S')
# the EMARK sites, each with its first row
b = rep(b, """; A source that plays once: its start for the model (EMARK).
                EMARK
""", """; A source that plays once: its start for the model (EMARK).
                EMARK   a4
""")
b = rep(b, """                EMARK                           ; the model
                move.w  #LK_ONCEW,(a6)+
""", """                EMARK   a4                      ; the model
                move.w  #LK_ONCEW,(a6)+
""")
b = rep(b, """                move.l  d0,d7                   ; the loop word
                bne.s   .loop
                EMARK                           ; the model
                move.w  KD_ONCEW(a2),(a6)+
""", """                move.l  d0,d7                   ; the loop word
                bne.s   .loop
                move.w  KD_ONCEW(a2),(a6)+      ; a source that plays once
""")
b = rep(b, """                st      FX_LOK(a3)
.armed:         movem.l (sp)+,d2/d6-d7/a1
                rts
""", """                st      FX_LOK(a3)
                tst.l   d7                      ; a source that plays once:
                bne.s   .armed                  ; the head of its start for
                move.l  (sp),d2                 ; the model (emits.S, EMARK),
                cmp.b   #$E0,d2                 ; d2 the row's control byte,
                bcc.s   .head                   ; past an arming
                clr.b   FX_MARK(a3)
                bra.s   .armed
.head:          EHEAD   FX_FIRST(a3)
.armed:         movem.l (sp)+,d2/d6-d7/a1
                rts
""")
b = rep(b, """                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                tst.l   d3
                bpl.s   .done
                EMARK                           ; a source that plays once
.done:          movem.l (sp)+,d6-d7/a1-a2
""", """                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                tst.l   d3
                bpl.s   .done
                EMARK   FX_FIRST(a3)            ; a source that plays once
.done:          movem.l (sp)+,d6-d7/a1-a2
""")
b = rep(b, """                movem.l (sp)+,d2/d6-d7/a1-a2
                tst.l   d3
                bpl.s   .done
                EMARK                           ; a source that plays once
""", """                movem.l (sp)+,d2/d6-d7/a1-a2
                tst.l   d3
                bpl.s   .done
                EMARK   FX_FIRST(a3)            ; a source that plays once
""")
b = rep(b, """                tst.l   d5
                bpl.s   .done
                EMARK                           ; a source that plays once
""", """                tst.l   d5
                bpl.s   .done
                EMARK   a4                      ; a source that plays once
""")
import re
left = [l for l in b.splitlines() if re.match(r'\s+EMARK\s*(;.*)?$', l)]
assert not left, left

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
; and with the lookup at the first read, n then s + 1 in FX_FSTART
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

# the pass: with the lookup no start reaches it
b = rep(b, """                subq.b  #1,d0                   ; 1: one start, no event
                bne.w   ymxr_mscan
                lea     WS_FX(a0),a2            ; the start's record
""", """                subq.b  #1,d0                   ; 1: one start, no event
                .if     YMXR_MAP=0
                bne.w   ymxr_mscan
                lea     WS_FX(a0),a2            ; the start's record
""")
b = rep(b, """.one:           lea     ymxr_bmodeled(pc),a4
                lea     ymxr_mlater(pc),a5

""", """.one:           lea     ymxr_bmodeled(pc),a4
                lea     ymxr_mlater(pc),a5
                bra.w   ymxr_mone

""")
b = rep(b, """                neg.l   d1
                move.l  d1,WS_LEFT(a0)
.back:          jmp     (a4)
""", """                neg.l   d1
                move.l  d1,WS_LEFT(a0)
.back:          jmp     (a4)
                .endif
""")
b = rep(b, """                add.l   d0,d2                   ; n
                .if     YMXR_MAP
                move.l  d2,FX_FSTART(a2)        ; s + 1
                .endif
                move.l  d3,d1
""", """                add.l   d0,d2                   ; n
                move.l  d3,d1
""")
b = rep(b, """                move.b  FX_MARK(a2),d0
                beq.s   .next                   ; not followed
                bmi.s   .start
                .if     YMXR_MAP
                cmp.b   #MARK_RECUTS,d0         ; a list of recuts: its
                beq.s   .next                   ; readers resolve it
                .endif
""", """                move.b  FX_MARK(a2),d0
                beq.s   .next                   ; not followed
                .if     YMXR_MAP
                cmp.b   #MARK_RECUTS,d0         ; a list of recuts, or a
                beq.s   .next                   ; start: its readers resolve
                .else                           ; it
                bmi.s   .start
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
""", """                .if     YMXR_MAP=0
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
# comments of the pass
b = rep(b, """; count is 0. A start in frame n - 1 whose row resets the timer and the
; place (bits 7, 6 and 5) is followed from it (ymxr_mone). A start with
; bit 7, 6 or 5 clear is not followed: where a read of the select then
; differs from the timer, the tools print a warning (#473, decision 17).
; The select in the record is 0 from frame FX_FHALT on. With the lookup a
""", """; count is 0. A start in frame n - 1 whose row resets the timer and the
; place (bits 7, 6 and 5) is followed from it (ymxr_mone); with the lookup
; the start writes the head of a list (emits.S, EMARK), and the first read
; that sets later frames follows it (ymxr_bres; #473, decision 19). A
; start with bit 7, 6 or 5 clear is not followed: where a read of the
; select then differs from the timer, the tools print a warning (#473,
; decision 17). A read of the select in the record returns 0 from frame
; FX_FHALT on. With the lookup a
""")
b = rep(b, """; After one start and no event, q of the start, d3, in the record a2
; (ymxr_mfol): its halt n + q, and the next event where it comes before
; it.
""", """; After one start and no event, q of the start, d3, in the record a2
; (ymxr_mfol): its halt n + q, and the next event where it comes before
; it. Without the lookup alone.
""")
b = rep(b, """; odd where an event is due: a start in frame n - 1 (ymxr_mone), a halt in
""", """; odd where an event is due: a start in frame n - 1 without the lookup
; (ymxr_mone), a halt in
""")

# the resolve of a start the model has not read
b = rep(b, """                tst.b   FX_XN(a3)
                beq.w   .start                  ; a start not read yet
                move.l  d0,-(sp)                ; n
""", """                tst.b   FX_XN(a3)
                bmi.w   .start                  ; a start not read yet
                move.l  d0,-(sp)                ; n
""")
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
""", """; A start the model has not read (FX_XN XN_START; emits.S, EHEAD), d0
; n: followed from frame s + 1 (ymxr_mone), s + 1 into FX_FSTART, with
; the halt in FX_FHALT and FX_MARK 1 (ymxr_bstq), or FX_MARK 0 where the
; start ends the following (ymxr_bste). A read in frame s leaves it to a
; later read.
.start:
ymxr_bsts       equ     *
                move.l  d0,d2                   ; n
                move.l  FX_FHALT(a3),d0         ; s: WS_LEFT and WS_NEXT at
                or.l    #$FF000000,d0           ; the start
                add.l   FX_FSTART(a3),d0
                addq.l  #1,d0                   ; s + 1
""")
b = rep(b, """; A stop of the record a3 where it lists recuts (effect.S, _stop): a start
; the model has not read, FX_XN 0, ends unread, and otherwise the list
; resolves for the running cut (ymxr_bres).
ymxr_bstop:     tst.b   FX_XN(a3)
                bne.w   ymxr_bres
""", """; A stop of the record a3 where it lists recuts (effect.S, _stop): a start
; the model has not read, FX_XN XN_START, ends unread, and otherwise the
; list resolves for the running cut (ymxr_bres).
ymxr_bstop:     tst.b   FX_XN(a3)
                bpl.w   ymxr_bres
""")
# the full list's test reads XN_START too
b = rep(b, """; more past the start; after another source's start; and where the start
; is not read yet. d1 clobbered.
ymxr_bxsel:     tst.b   FX_XN(a3)
                beq.s   .res                    ; a start not read yet
                move.l  FX_FIRST(a3),d0
""", """; more past the start; after another source's start; and where the start
; is not read yet, FX_XN XN_START, past XN_MOST. d1 clobbered.
ymxr_bxsel:     move.l  FX_FIRST(a3),d0
""")
b = rep(b, """.open:          cmp.b   #XN_MOST,FX_XN(a3)
                bcc.s   .res                    ; full
""", """.open:          cmp.b   #XN_MOST,FX_XN(a3)
                bcc.s   .res                    ; full, or a start
""")
b = rep(b, """; more past the start, after another source's start, and where the start
; is not read yet. d1 kept; d0 clobbered.
ymxr_bxrun:     tst.b   FX_XN(a3)
                beq.w   ymxr_bres               ; a start not read yet
                move.l  FX_FIRST(a3),d0
""", """; more past the start, and after another source's start. d1 kept; d0
; clobbered.
ymxr_bxrun:     move.l  FX_FIRST(a3),d0
""")
b = rep(b, """.add:           moveq   #0,d0                   ; the entry's kept cut, after
                move.b  FX_XN(a3),d0            ; its frame less s
                move.b  FX_CUT(a3),FX_XC(a3,d0.w)
""", """.add:           moveq   #0,d0                   ; the entry's kept cut, after
                move.b  FX_XN(a3),d0            ; its frame less s
                bmi.s   .out                    ; a start in its frame
                move.b  FX_CUT(a3),FX_XC(a3,d0.w)
""")
b = rep(b, """ymxr_bres:      movem.l d0-d7/a1-a2/a4-a5,-(sp)
                move.l  FX_FIRST(a3),d0
                cmp.l   FX_FROM(a3),d0
                beq.s   .on
                clr.b   FX_MARK(a3)             ; another source's start
""", """ymxr_bres:      movem.l d0-d7/a1-a2/a4-a5,-(sp)
                move.l  FX_FIRST(a3),d0
                tst.b   FX_XN(a3)
                bpl.s   .from
                cmp.l   FX_XD(a3),d0            ; a start not read yet: its
                beq.s   .on                     ; first row in FX_XD
                bra.s   .other
.from:          cmp.l   FX_FROM(a3),d0
                beq.s   .on
.other:         clr.b   FX_MARK(a3)             ; another source's start
""")
b = rep(b, """; the advance where its count in WS_LEFT reaches 0 or more (play.S): in
; the frame of the next event, in the frame after a start the model reads
; (emits.S, EMARK), which adds 2 to the high byte of WS_LEFT, and with the
; deferred start in the frame after an arming (deferred.S), which adds 4.
""", """; the advance where its count in WS_LEFT reaches 0 or more (play.S): in
; the frame of the next event, in the frame after a start the model reads
; (emits.S, EMARK), which adds 2 to the high byte of WS_LEFT without the
; lookup and in an arming, and with the deferred start in the frame after
; an arming (deferred.S), which adds 4.
""")
b = rep(b, """; another source, which writes FX_FIRST, ends the following. After one
; start and no event, the record whose FX_MARK is negative, the halt of
; the start is the next event where it comes before it (ymxr_mlater); an
""", """; another source, which writes FX_FIRST, ends the following. Without the
; lookup, after one start and no event, the record whose FX_MARK is
; negative, the halt of the start is the next event where it comes before
; it (ymxr_mlater); an
""")
save('buffer.S', b)

# ----------------------------------------------------------------- effect
e = load('effect.S')
e = rep(e, """; One effect: the target kept, the source started or stopped, the timer's
""", """; A row that changes the timer of the record \\fx, where the record is of
; a start the model has not read (emits.S, EMARK): the start resolved
; first, at the rate it started with (#473, decision 19; buffer.S,
; ymxr_bres). a3 clobbered.
                .macro  ECOUNT  fx
                .if     YMXR_BUFFERED&YMXR_MAP
                cmp.b   #MARK_RECUTS,\\fx+FX_MARK(a0)
                bne.s   .c\\~
                tst.b   \\fx+FX_XN(a0)
                bpl.s   .c\\~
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
e = rep(e, """; Where the record lists recuts, the select joins the list as a restart
; (buffer.S, ymxr_bxrun).
                cmp.b   #MARK_RECUTS,\\fx+FX_MARK(a0)
                bne.s   .sl\\~
                lea     \\fx(a0),a3
""", """; Where the record lists recuts, the select joins the list as a restart
; (buffer.S, ymxr_bxrun). A start the model has not read, FX_XN XN_START,
; stays as it is: the select of the start's row is the start's, and a row
; without a start resolved it at _rate (ECOUNT).
                cmp.b   #MARK_RECUTS,\\fx+FX_MARK(a0)
                bne.s   .sl\\~
                tst.b   \\fx+FX_XN(a0)
                bmi.s   .sl\\~
                lea     \\fx(a0),a3
""")
e = rep(e, """\\{tick}_rate:   READ    \\cn
""", """; the count and the select of the row: a row without a start resolves a
; start the model has not read first (ECOUNT), and a start goes on at
; _rated
\\{tick}_rate:
                ECOUNT  \\fx
\\{tick}_rated:  READ    \\cn
""")
e = rep(e, """                bclr    #5,d2
                bra.w   \\{tick}_rate
""", """                bclr    #5,d2
                bra.w   \\{tick}_rated
""", n=6)
save('effect.S', e)

# ------------------------------------------------------------------- play
p = load('play.S')
p = rep(p, """                cmp.b   #MARK_RECUTS,FX_MARK(a3)    ; running cut the list
                bne.s   .clear                  ; resolves (buffer.S,
                bsr.w   ymxr_bres               ; ymxr_bres)
""", """                cmp.b   #MARK_RECUTS,FX_MARK(a3)    ; running cut the list
                bne.s   .clear                  ; resolves, as at a stop
                bsr.w   ymxr_bstop              ; (buffer.S, ymxr_bstop)
""")
save('play.S', p)
print('pass 2, 68k: applied to', T)
