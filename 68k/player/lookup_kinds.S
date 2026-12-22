; lookup_kinds.S - the kinds of the handlers that step a place: the kind of a
; running handler, the address of a handler, and the tables of the kinds, the
; hooks and the references of the effects.

; ymxr_kindof: returns two kinds for the shape of the running source, that
; with a lookup in d0 and that without a mapping in d1. a3 is the record, and
; a5 the running handler.
;
; The lookup is for the last value of the target. In the order of the writes
; that is the first column for noise, the last one for tone, envelope and
; buzzer, and the middle one for voice (SPEC.md 1.10.1). The first register of
; the running handler, at TICK_SEL, tells these apart: R8 to R10 is noise and
; not tone or envelope, and R11 is buzzer and not voice (2.1). The target in
; the record could already be that of a later start. This is the same for a
; source with a marker and for a counted one.
;
; The buffered player reads that register from the model in the record,
; FX_BSEL, and does not use a5. There, shape 10 is the handler for a sync
; target (buffer.S, ymxr_bshapes).
ymxr_kindof:    moveq   #0,d0
                move.b  FX_SHAPE(a3),d0
                moveq   #0,d1
                move.b  .ident(pc,d0.w),d1
                move.b  .look(pc,d0.w),d0
                cmp.b   #1,d0                   ; one column
                bls.s   .kind
                cmp.b   #4,d0
                beq.s   .three
                cmp.b   #8,d0
                beq.s   .three
                .if     YMXR_BUFFERED
.two:           cmp.b   #8,FX_BSEL(a3)
                bcs.s   .kind
                cmp.b   #11,FX_BSEL(a3)
                beq.s   .kind
                addq.w  #1,d0                   ; R8 to R10: the lookup first
                rts
.three:         cmp.b   #11,FX_BSEL(a3)
                beq.s   .kind
                addq.w  #1,d0
.kind:          rts
.look:          dc.b    0,0,2,4,1,6,8,1,6,8,6   ; by FX_SHAPE, 0 to 10
.ident:         dc.b    10,0,12,13,11,14,15,11,14,15,14
                .else
.two:           cmp.b   #8,TICK_SEL(a5)
                bcs.s   .kind
                cmp.b   #11,TICK_SEL(a5)
                beq.s   .kind
                addq.w  #1,d0                   ; R8 to R10: the lookup first
                rts
.three:         cmp.b   #11,TICK_SEL(a5)
                beq.s   .kind
                addq.w  #1,d0
.kind:          rts
.look:          dc.b    0,0,2,4,1,6,8,1,6,8     ; by FX_SHAPE, 0 to 9
.ident:         dc.b    10,0,12,13,11,14,15,11,14,15
                .endif

; ymxr_at: returns in a4 the handler of effect d6 in bank d4, for the kind
; that a2 describes. d5 is clobbered. The remap and the loops over the lookup
; kinds call this, ymxr_inst and ymxr_page0. The three are in the block
; lookup, as piece lookup_6.
                PIECE   lookup_6
ymxr_at:        move.w  d6,d5
                add.w   d5,d5
                move.w  (a2,d5.w),d5            ; KD_AT, the effect's instance
                lea     ymxr_tick0(pc),a4
                adda.w  d5,a4
                .if     YMXR_DEFER
                tst.w   d4
                beq.s   .bank
                adda.w  #BANK,a4
.bank:
                .endif
                rts

                .if     KD_AT<>0
                .error  "a kind's descriptor has its instances past its first word"
                .endif

; ymxr_inst: returns in a5 the handler of effect d2 in the bank with offset
; d6, for the kind that a1 describes. It comes from KD_AT in that description.
; d0 is the effect times 2 on return, and d1 is clobbered.
ymxr_inst:      move.w  d2,d0
                add.w   d0,d0
                move.w  (a1,d0.w),d1            ; KD_AT
                lea     ymxr_tick0(pc),a5
                adda.w  d1,a5
                adda.w  d6,a5
                rts

; ymxr_page0: writes the page byte of page 0 of a handler. a3 is the address
; of that byte in the handler, and d0 the effect times 2. The byte is the
; distance from the base of the read to the reference of the effect, in pages
; of 256 bytes. It is also written to the table of page bytes at a2. d1 and a5
; are clobbered.
ymxr_page0:     lea     ymxr_refat(pc),a5
                move.w  (a5,d0.w),d1            ; the effect's reference,
                lea     ymxr_ref(pc),a5         ; past ymxr_ref
                adda.w  d1,a5
                move.l  a5,d1
                sub.l   a3,d1
                asr.l   #8,d1
                move.b  d1,(a3)
                move.b  d1,(a2)
                rts
                ENDPIECE lookup_6

; The kinds of the handlers that step a place: first the lookup kinds, in the
; order of the table of page bytes, and then the kinds without a mapping.
ymxr_kinds:     KIND    ymxr_lk,1,LK_CELL,0,LK_PAGE,0,1,LK_SEL,LK_PTR,0,0,0,0
                KIND    ymxr_lc,1,LC_CELL,LC_LASTP,LC_PAGE,4,0,LC_SEL,LC_PTR,0,0,0,0
                KIND    ymxr_lt,2,LT_CELLS,0,LT_PAGE,2,1,LT_SEL1,LT_PTR1,LT_SEL2,LT_PTR2,0,0
                KIND    ymxr_ln,2,LN_CELLS,0,LN_PAGE,2,0,LN_SEL1,LN_PTR1,LN_SEL2,LN_PTR2,0,0
                KIND    ymxr_lb,3,LB_CELLS,0,LB_PAGE,3,1,LB_SEL1,LB_PTR1,LB_SEL2,LB_PTR2,LB_SEL3,LB_PTR3
                KIND    ymxr_lv,3,LV_CELLS,0,LV_PAGE,3,0,LV_SEL1,LV_PTR1,LV_SEL2,LV_PTR2,LV_SEL3,LV_PTR3
                KIND    ymxr_le,2,LE_CELLS,LE_LASTP,LE_PAGE,5,0,LE_SEL1,LE_PTR1,LE_SEL2,LE_PTR2,0,0
                KIND    ymxr_lf,2,LF_CELLS,LF_LASTP,LF_PAGE,5,0,LF_SEL1,LF_PTR1,LF_SEL2,LF_PTR2,0,0
                KIND    ymxr_lg,3,LG_CELLS,LG_LASTP,LG_PAGE,6,0,LG_SEL1,LG_PTR1,LG_SEL2,LG_PTR2,LG_SEL3,LG_PTR3
                KIND    ymxr_lh,3,LH_CELLS,LH_LASTP,LH_PAGE,6,0,LH_SEL1,LH_PTR1,LH_SEL2,LH_PTR2,LH_SEL3,LH_PTR3
                KIND    ymxr_tick,1,TICK_CELL,0,0,0,0,TICK_SEL,TICK_PTR,0,0,0,0
                KIND    ymxr_cnt,1,TICKC_CELL,TICKC_LASTP,0,4,0,TICKC_SEL,TICKC_PTR,0,0,0,0
                KIND    ymxr_two,2,TW2_CELLS,0,0,2,0,TW2_SEL1,TW2_PTR1,TW2_SEL2,TW2_PTR2,0,0
                KIND    ymxr_three,3,TW3_CELLS,0,0,3,0,TW3_SEL1,TW3_PTR1,TW3_SEL2,TW3_PTR2,TW3_SEL3,TW3_PTR3
                KIND    ymxr_env,2,TWC_CELLS,TWC_LASTP,0,5,0,TWC_SEL1,TWC_PTR1,TWC_SEL2,TWC_PTR2,0,0
                KIND    ymxr_cwide,3,TWCT_CELLS,TWCT_LASTP,0,6,0,TWCT_SEL1,TWCT_PTR1,TWCT_SEL2,TWCT_PTR2,TWCT_SEL3,TWCT_PTR3
                .if     YMXR_DEFER
; The hook of each kind, in the same order (SPEC.md 4.8): the offset of the
; path that ends a source, and the word that a hook writes there.
ymxr_hooks:     dc.w    LK_LAST,LK_HOOKW,LC_LAST,LC_HOOKW,LT_LAST,LT_HOOKW
                dc.w    LN_LAST,LN_HOOKW,LB_LAST,LB_HOOKW,LV_LAST,LV_HOOKW
                dc.w    LE_LAST,LE_HOOKW,LF_LAST,LF_HOOKW
                dc.w    LG_LAST,LG_HOOKW,LH_LAST,LH_HOOKW
                dc.w    TICK_LAST,TICK_HOOKW,TICKC_LAST,TICKC_HOOKW
                dc.w    TW2_LAST,TW2_HOOKW,TW3_LAST,TW3_HOOKW
                dc.w    TWC_LAST,TWC_HOOKW,TWCT_LAST,TWCT_HOOKW
                .endif

; The distance of the reference of each effect from ymxr_ref, a word each. A
; link writes them for the references that it chooses (doc/LINKER.md).
ymxr_refat:     dc.w    ymxr_ref0-ymxr_ref,ymxr_ref1-ymxr_ref
                dc.w    ymxr_ref2-ymxr_ref,ymxr_ref3-ymxr_ref
; The table for a fill kind without pages. It is 0 for every transformation,
; so that a fallback page is used (ymxr_prefill). This is the piece lookup_7.
                PIECE   lookup_7
ymxr_nomap:     dcb.b   128,0
                ENDPIECE lookup_7
