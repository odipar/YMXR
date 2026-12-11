# Pass 3 of decision 19, the 68k half: the sync's first word at play
# where the model has a start pending, and the model moved before
# ymxr_lwmap.
import os
T = os.environ.get('TREE', '/Users/rapido/git/YMXR-473') + '/68k/player/'
def load(name):
    return open(T + name).read()
def save(name, s):
    open(T + name, 'w').write(s)
def rep(s, a, b, n=1):
    assert s.count(a) == n, (s.count(a), a[:80])
    return s.replace(a, b)

# ----------------------------------------------------------------- buffer
b = load('buffer.S')
i = b.index('; ---------------------------------------------------------------- the model\n')
model, rest = b[i:], b[:i]
j = rest.index('; The list of recuts and its resolve (#473, decisions 18 and 19), with\n')
b = rest[:j] + model.rstrip('\n') + '\n\n' + rest[j:]
b = b.rstrip('\n') + '\n'
b = rep(b, """; The list of recuts and its resolve (#473, decisions 18 and 19), with
; the routines the resolve shares with the model, here, before
; ymxr_lwmap, which copy.S reaches through the program counter.
""", """; The list of recuts and its resolve (#473, decisions 18 and 19), with
; the routines the resolve shares with the model, here, before
; ymxr_lwmap, which copy.S reaches through the program counter, as the
; model above.
""")
save('buffer.S', b)

# ------------------------------------------------------------------- sync
y = load('sync.S')
y = rep(y, """; ymxr_bbase and the two frame values after it, which go into
; ymxr_afv as well. a1, a2 and a4 kept.
""", """; ymxr_bbase and the two frame values after it, which go into
; ymxr_afv as well. Where the model has a start pending on the timer, the
; slot's address has bit 0 set, and the vector, the current length's
; word and the row's come before the immediate, and the call is of
; ymxr_pfirstp, or ymxr_pfirstcp: the vector read at play picks the row's
; while it names this handler, the start not performed, as the frame
; above, and the current one otherwise (#473, decision 19). a1, a2 and
; a4 kept.
""")
y = rep(y, """                tst.b   36(a5,d2.w)             ; a start since the frame before:
                sf      36(a5,d2.w)             ; the row's length, in d1
                bne.s   .first
                move.b  14(a4,d0.w),d1          ; the current length less 1
                add.w   d1,d1
.first:         move.w  (a5,d1.w),(a6)+         ; the first word
                move.w  d5,(a6)+                ; and its immediate
                .if     YMXR_MAP
                tst.b   WS_EFFECTS(a0)          ; copy from frame: the
""", """                tst.b   36(a5,d2.w)             ; a start since the frame before:
                sf      36(a5,d2.w)             ; the row's length, in d1
                bne.s   .first
                .if     YMXR_DEFER
                tst.b   FX_PENDING(a3)
                bne.s   .pend
                .endif
.now:           move.b  14(a4,d0.w),d1          ; the current length less 1
                add.w   d1,d1
.first:         move.w  (a5,d1.w),(a6)+         ; the first word
                move.w  d5,(a6)+                ; and its immediate
                .if     YMXR_MAP
                tst.b   WS_EFFECTS(a0)          ; copy from frame: the
""")
y = rep(y, """                cmpa.l  d6,a6
                bne.s   .slots
                subq.l  #4,a6                   ; no slot: no call
                bra.s   .done
.slots:         clr.l   (a6)+
.done:          lea     ymxr_sfv(pc),a3
                move.l  (sp)+,d6
                rts
""", """                cmpa.l  d6,a6
                bne.s   .slots
                subq.l  #4,a6                   ; no slot: no call
                bra.s   .done
.slots:         clr.l   (a6)+
.done:          lea     ymxr_sfv(pc),a3
                move.l  (sp)+,d6
                rts
                .if     YMXR_DEFER
; A start pending in the model: the slot marked, the vector, and the
; current length's first word before the row's (ymxr_ppend), and the call
; aimed at the routine that reads them.
.pend:          bset    #0,-1(a6)
                move.l  a5,-(sp)
                movea.l d6,a5
                move.w  #(ymxr_pfirstp-ymxr_bbase)&$FFFF,-2(a5)
                .if     YMXR_MAP
                tst.b   WS_EFFECTS(a0)          ; copy from frame
                bpl.s   .vec
                move.w  #(ymxr_pfirstcp-ymxr_bbase)&$FFFF,-2(a5)
.vec:
                .endif
                lea     ymxr_timers(pc),a5
                lsl.w   #3,d2
                move.w  (a5,d2.w),(a6)+         ; the vector
                lsr.w   #3,d2
                movea.l (sp)+,a5
                move.w  d1,-(sp)                ; the row's
                moveq   #0,d1
                move.b  14(a4,d0.w),d1          ; the current length less 1
                add.w   d1,d1
                move.w  (a5,d1.w),(a6)+         ; its first word
                move.w  (sp)+,d1
                bra.w   .first
                .endif
""")
y = rep(y, """.end:           move.w  (sp)+,sr
                jmp     (a2)
                .if     YMXR_MAP
; The same in a tune that copies from frame, with each slot's frame
""", """.end:           move.w  (sp)+,sr
                jmp     (a2)
                .if     YMXR_DEFER
; The same where the model has a start pending: a slot whose address has
; bit 0 set has the vector and two first words (ymxr_ppend).
ymxr_pfirstp:   movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
.slot:          move.l  (a2)+,d0
                beq.s   .end
                movea.l d0,a1
                lsr.b   #1,d0
                bcs.s   .pend
                move.w  (a2)+,(a1)
.imm:           move.w  (a2)+,TWS_ROWL-TWS_FIRST(a1)
                bra.s   .slot
.pend:          bsr.s   ymxr_ppend
                bra.s   .imm
.end:           move.w  (sp)+,sr
                jmp     (a2)

; A slot of a start pending in the model, a1 the address with bit 0 set
; and a2 at the vector: the row's first word where the vector names this
; handler, the start not performed, and otherwise the current length's,
; written; a2 past both words. d0 clobbered.
ymxr_ppend:     subq.l  #1,a1                   ; the first word's address
                move.l  a1,-(sp)
                movea.w (a2)+,a1                ; the vector
                move.l  (a1),d0                 ; the handler it names
                movea.l (sp)+,a1
                sub.l   a1,d0
                add.l   #TWS_FIRST,d0
                beq.s   .row                    ; this handler's
                move.w  (a2),(a1)               ; performed: the current
                addq.l  #4,a2                   ; length's
                rts
.row:           move.w  2(a2),(a1)              ; pending: the row's
                addq.l  #4,a2
                rts
                .endif
                .if     YMXR_MAP
; The same in a tune that copies from frame, with each slot's frame
""")
y = rep(y, """                move.b  (a2)+,FV_STRIDE(a4,d0.w)
                bra.s   .slot
.end:           move.w  (sp)+,sr
                jmp     (a2)
                .endif
""", """                move.b  (a2)+,FV_STRIDE(a4,d0.w)
                bra.s   .slot
.end:           move.w  (sp)+,sr
                jmp     (a2)
                .if     YMXR_DEFER
; The same where the model has a start pending (ymxr_pfirstp).
ymxr_pfirstcp:  movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
.slot:          move.l  (a2)+,d0
                beq.s   .end
                movea.l d0,a1
                lsr.b   #1,d0
                bcs.s   .pend
                move.w  (a2)+,(a1)
.imm:           move.w  (a2)+,TWS_ROWL-TWS_FIRST(a1)
                move.w  (a2)+,d0                ; the fine frame value
                move.b  (a2),TWS_W4-TWS_FIRST(a1)
                move.b  (a2)+,(a4,d0.w)
                move.b  (a2),TWS_W5-TWS_FIRST(a1)
                move.b  (a2)+,FV_STRIDE(a4,d0.w)
                bra.s   .slot
.pend:          bsr.w   ymxr_ppend
                bra.s   .imm
.end:           move.w  (sp)+,sr
                jmp     (a2)
                .endif
                .endif
""")
y = rep(y, """.each:          btst    d2,WS_EFFECTS(a0)
                beq.s   .next
                cmp.b   #SHAPE_SYNCED,FX_SHAPE(a3) ; its handler of a target of
                bne.s   .next                   ; a sync
                lea     ymxr_at_synced(pc),a5
""", """.each:          btst    d2,WS_EFFECTS(a0)
                beq.w   .next
                cmp.b   #SHAPE_SYNCED,FX_SHAPE(a3) ; its handler of a target of
                bne.w   .next                   ; a sync
                lea     ymxr_at_synced(pc),a5
""")
save('sync.S', y)
# ----------------------------------------------------------------- effect
e = load('effect.S')
e = rep(e, """\\{tick}_reset:  bpl.s   \\{tick}_done    ; a source of one row is at
                .if     YMXR_DEFER              ; row 0 and moves no place;
                movea.l \\vector.w,a5            ; with two banks the square
                .else                           ; is the one the vector
                lea     \\sq(pc),a5              ; names
                .endif
""", """\\{tick}_reset:  bpl.s   \\{tick}_done    ; a source of one row is at
                .if     YMXR_BUFFERED           ; row 0 and moves no place;
                lea     \\sq(pc),a5              ; with two banks the square
                .if     YMXR_DEFER              ; is in the model's bank in
                adda.w  \\fx+FX_BBANK(a0),a5     ; the buffered player, and
                .endif                          ; otherwise the one the
                .else                           ; vector names
                .if     YMXR_DEFER
                movea.l \\vector.w,a5
                .else
                lea     \\sq(pc),a5
                .endif
                .endif
""")
save('effect.S', e)
print('pass 3, 68k: applied to', T)
