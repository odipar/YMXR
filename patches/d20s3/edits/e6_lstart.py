# A start through a transformation, the buffered player alone: the kind's
# descriptor and its page bytes by shifts in place of two mulu; ymxr_elkind's
# descriptor offset through a1; the column 0 of the map without a mulu;
# FX_BSEL written once for a source of several columns.
import sys
ls, bs = sys.argv[1], sys.argv[2]        # lookup_start.S, buffer.S
s = open(ls).read()
def rep(old, new):
    global s
    assert s.count(old) == 1, (s.count(old), old[:80])
    s = s.replace(old, new)
rep(""".kind:          move.w  d5,d3
                mulu    #KD_SIZE,d3
                lea     ymxr_kinds(pc),a2
                adda.w  d3,a2                   ; the descriptor
                move.w  d4,d3
                add.w   d3,d3
                move.w  (a2,d3.w),d4            ; KD_AT, the effect's instance
                mulu    #LOOK_KINDS/2,d3        ; page bytes of this effect,
                add.w   d5,d3                   ; one a kind""",
""".kind:          move.w  d5,d3
                .if     YMXR_BUFFERED
                .if     KD_SIZE<>32
                .error  "a kind's descriptor is not 32 bytes"
                .endif
                .if     LOOK_KINDS<>10
                .error  "the lookup kinds are not 10"
                .endif
                lsl.w   #5,d3                   ; KD_SIZE
                .else
                mulu    #KD_SIZE,d3
                .endif
                lea     ymxr_kinds(pc),a2
                adda.w  d3,a2                   ; the descriptor
                move.w  d4,d3
                add.w   d3,d3
                move.w  (a2,d3.w),d4            ; KD_AT, the effect's instance
                .if     YMXR_BUFFERED
                movea.w d3,a5                   ; LOOK_KINDS / 2, 5, page
                lsl.w   #2,d3                   ; bytes of this effect, one a
                add.w   a5,d3                   ; kind
                .else
                mulu    #LOOK_KINDS/2,d3        ; page bytes of this effect,
                .endif
                add.w   d5,d3                   ; one a kind""")
open(ls, "w").write(s)

s = open(bs).read()
rep(""".values:        pea     ymxr_bbase(pc)
                move.l  a2,d3
                sub.l   (sp)+,d3
                move.w  d3,(a6)+                ; the descriptor
                move.l  a5,(a6)+                ; the instance""",
""".values:        lea     ymxr_bbase(pc),a1
                move.l  a2,d3
                sub.l   a1,d3
                move.w  d3,(a6)+                ; the descriptor
                move.l  a5,(a6)+                ; the instance""")
rep(""".map:           moveq   #0,d3                   ; the model: the lookup
                move.b  FX_TARGET(a3),d3        ; instance, its first register
                move.b  d3,FX_BSEL(a3)          ; the target where it is one
                st      FX_BLOOK(a3)            ; column
                tst.w   KD_COLS(a2)
                bne.s   .wide
                lsl.w   #8,d3                   ; one column: the target at""",
""".map:           moveq   #0,d3                   ; the model: the lookup
                move.b  FX_TARGET(a3),d3        ; instance, its first register
                st      FX_BLOOK(a3)            ; the target where it is one
                tst.w   KD_COLS(a2)             ; column
                bne.s   .wide
                move.b  d3,FX_BSEL(a3)
                lsl.w   #8,d3                   ; one column: the target at""")
rep(""".col:           moveq   #0,d3
                move.b  (a1)+,d3
                move.w  d3,(a6)+                ; the register
                moveq   #0,d3                   ; the column, a stride a
                move.b  (a1)+,d3                ; column from column 0; a
                mulu    d1,d3                   ; register under ymxr_wcopy
                move.l  d7,d2                   ; its loop cell, or 0 where""",
""".col:           moveq   #0,d3
                move.b  (a1)+,d3
                move.w  d3,(a6)+                ; the register
                moveq   #0,d3                   ; the column, a stride a
                move.b  (a1)+,d3                ; column from column 0; a
                beq.s   .c0                     ; register under ymxr_wcopy
                mulu    d1,d3
.c0:            move.l  d7,d2                   ; its loop cell, or 0 where""")
open(bs, "w").write(s)
print("ok")
