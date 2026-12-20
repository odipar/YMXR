; init.S - YMXR_init, and the routines it calls to measure a source's
; reach, patch a read site and link a handler.

; A branch's displacement whose target is past the head of an effect's
; frame code, into the word at the offset of the effect's head a1: the
; displacement within the target's piece, and the bytes from the head's end
; to that piece in the effect, at \res in its record at a2 (start.S). d4
; clobbered.
                .macro  AIM     disp,at,res
                move.w  #\disp,d4
                add.w   \res(a2),d4
                move.w  d4,\at(a1)
                .endm

YMXR_init:
                cmp.l   #YMXR_MAGIC,(a0)
                bne     .bad
                move.w  TF_VERSION(a0),d0               ; version 7 to 9, a
                .if     YMXR_MAP                        ; DTX3 table (SPEC.md
                subq.w  #7,d0                           ; 3.3.5), and 10 and
                cmp.w   #4,d0                           ; 11
                .else
                subq.w  #YMXR_VERSION-2,d0
                cmp.w   #2,d0
                .endif
                bhi     .bad
                move.l  a6,-(sp)
                .if     YMXR_MAP
                move.l  a2,-(sp)                ; the page area (5.1)
                .endif
                .if     YMXR_BUFFERED
                move.l  a3,-(sp)                ; the ring's header, or 0
                .endif
                movea.l a1,a6
                move.l  a0,WS_TUNE(a6)
                movea.l a0,a2
                adda.l  TF_IMAGE(a0),a2
                move.l  a2,WS_IMAGE(a6)
                move.b  TF_EFFECTS(a0),WS_EFFECTS(a6)
                .if     YMXR_PERF
; A frame's length in eighths of an MFP cycle (load.S): 8 times MFP_CLOCK
; over the tune's rate, a long over a word in two divisions, the low word
; of the first 0.
                move.w  TF_RATE(a0),d1
                move.l  #(8*MFP_CLOCK)>>16,d2
                divu    d1,d2
                move.w  d2,WS_LOADF(a6)
                clr.w   d2
                divu    d1,d2
                move.w  d2,WS_LOADF+2(a6)
                .if     ((8*MFP_CLOCK)&$FFFF)<>0
                .error  "8 times MFP_CLOCK has a low word"
                .endif
; The claims, which the load reads: bit i where the player has the timer
; of effect i, the tune's effects. Where a link keeps the claims block,
; the block clears them and sets them again from the claim list
; (claims_2, claims_7).
                moveq   #15,d1
                and.b   WS_EFFECTS(a6),d1
                move.b  d1,WS_CLAIM+CL_CLAIMS(a6)
                .endif
                .if     YMXR_DEFER=0
                btst    #4,WS_EFFECTS(a6)       ; a tune that defers a start
                bne     .bad6                   ; needs a core with them
                .endif
                .if     YMXR_MAP=0
; A tune that copies from frame needs the core with the lookup (3.1.7):
; the block copy, which a link keeps for a song a tune of which copies
; from frame alone, and such a song links on that core (doc/LINKER.md).
                PIECE   copy_5
                tst.b   WS_EFFECTS(a6)
                bmi     .bad6
                ENDPIECE copy_5
                .endif
; The first reads of the register steps put back before the read sites
; are written, for the block sync, which a link keeps for a song a tune of
; which syncs a voice (sync.S, doc/LINKER.md).
                PIECE   sync_1
                bsr     ymxr_syncfix
                ENDPIECE sync_1
                .if     YMXR_MAP
; Version 10 bound layout: signed transformation-block offset at 24,
; source index at 28 (BINARIES.md 1.2). Version 11: the block at 24, or 0
; where the tune maps no value, the cut index at 28 and the source index
; at 32. Earlier versions use identity and a zero block pointer. Effects
; bit 5 marks the mapping columns, and bit 6 the cut columns of version
; 11 (SPEC.md 3.3.5).
                moveq   #0,d1
                subq.w  #3,d0                   ; the version less 10
                bmi.s   .v9
                beq.s   .block
                tst.l   TF_TRANS(a0)
                beq.s   .v9
.block:         move.l  a0,d1
                add.l   TF_TRANS(a0),d1
.v9:            move.l  d1,WS_TRANS(a6)
                btst    #5,WS_EFFECTS(a6)
                beq.s   .v10
                tst.l   d1
                beq     .bad6
.v10:           btst    #6,WS_EFFECTS(a6)       ; bit 6 in version 11, and
                beq.s   .uncut                  ; clear in every other
                subq.w  #1,d0
                bne     .bad6
                bra.s   .cut
.uncut:         subq.w  #1,d0
                beq     .bad6
.cut:
                .endif
                cmp.b   #3,IM_VARIANT(a2)       ; a DTX3 to DTX5 image, 3 or
                bcs     .bad6                   ; more: its rows come round
; The table to read, which the image may carry beside others: subtunes
; that agree on what an image fixes once share one, so the code in it
; appears once for them and every bound tune names its table (DTX abi.md
; 1). R and RR come out of that table's header (DTX SPEC.md 1) and not out
; of the metadata call, which returns the image's first table.
                movea.l a2,a1
                adda.l  TF_TABLE(a0),a1
                move.l  DT_ROWS(a1),d0
                move.l  DT_REPEAT(a1),d2
                move.l  d0,WS_R(a6)
                move.l  d0,WS_ROWS(a6)
                move.l  d2,WS_RR(a6)
                lea     WS_STATE(a6),a6         ; the block, in a6 (DTX,
                jsr     IM_INIT(a2)             ; abi.md 2); a1 the table's
                lea     -WS_STATE(a6),a6        ; header, and the workspace
                                                ; back at a fixed offset of it

; Every source resolved once: its first row, and its loop cell, which is
; row RR where it repeats, 0 where it plays once, -1 where it is two
; rows repeating to row 0, and -2 where it is one row repeating. The
; last two are the shapes with a separate handler. A start then
; reads two longs where it walked the index and read the source's
; header.
                movea.l WS_TUNE(a6),a1
                moveq   #0,d1
                moveq   #0,d5                   ; bit 0 a square among the
                move.b  TF_SOURCES(a1),d1       ; sources, bit 1 one row
                subq.w  #1,d1
                bmi     .resolved
; The loop is a piece of the block a link keeps for a song that runs an
; effect, as the rest of init's work for the effects is: a song that runs
; none starts no source (doc/LINKER.md).
                PIECE   effects_1
                lea     WS_SOURCES(a6),a4
                moveq   #0,d4
                .if     YMXR_MAP
                move.w  TF_VERSION(a1),d4       ; the index at 28 in version
                sub.w   #9,d4                   ; 10, and at 32 in 11
                bgt.s   .later
                moveq   #0,d4
.later:         lsl.w   #2,d4
                .endif
.source:        movea.l a1,a3
                move.l  TF_INDEX(a3,d4.w),d0
                bclr    #31,d0                  ; the index's bit 31: a source
                sne     d3                      ; whose column fills its byte
                adda.l  d0,a3                   ; the source's DTX1 table
                lea     DT_PAYLOAD(a3),a5       ; its first row
                move.l  a5,(a4)+
                .if     YMXR_PCREL
                bsr.w   ymxr_inreach
                bcs     .bad6
                .endif
                move.l  DT_ROWS(a3),d2          ; R
                move.l  DT_REPEAT(a3),d0
                sub.l   d2,d0                   ; 0 where it plays once
                beq.s   .kind
                add.l   d2,d0
                add.l   a5,d0                   ; row RR, the loop cell
.kind:          tst.b   d3
                bne.s   .counted
                cmp.w   #1,DT_COLUMNS(a3)       ; a source of several columns
                bne.s   .several                ; runs the handler its columns
                cmp.l   a5,d0                   ; pick, at any rows; and a
                bne.s   .cell                   ; source of one column
                subq.l  #3,d2                   ; repeating to row 0 of one
                bcc.s   .cell                   ; row or of two has a
                move.l  d2,d0                   ; separate handler: -2 and
                not.l   d2                      ; bit 1, or -1 and bit 0
                bset    d2,d5
                bra.s   .cell
; A source whose one column fills its byte: its rows carry no marker, so
; R is in the table beside, with its loop cell, and the tag in the
; cell's place sends a start to the routine every effect shares, which
; tells this tag from the tags of a source of several columns. A counted
; source of several columns: the stride from one column to the next and
; R are beside its loop cell (SPEC.md 3.1.6).
.counted:       move.l  d0,WS_WIDE-WS_SOURCES-4(a4)
                cmp.w   #1,DT_COLUMNS(a3)       ; a counted source of several
                bne.s   .ccolumns               ; columns
                move.w  d2,WS_WIDE-WS_SOURCES(a4)   ; R, a pass through it
                moveq   #-5,d0
                bra.s   .tagged
.ccolumns:      move.w  d2,WS_WIDE-WS_SOURCES+2(a4) ; R, beside the stride
                moveq   #-6,d0                  ; counted, two columns
                cmp.w   #2,DT_COLUMNS(a3)
                beq.s   .stride
                moveq   #-7,d0                  ; counted, three columns
                bra.s   .stride
; A source of several columns: its loop cell and the stride from one
; column to the next are in the table beside, and the tag in the cell's
; place sends a start to the handler its columns pick.
.several:       move.l  d0,WS_WIDE-WS_SOURCES-4(a4)
                moveq   #-3,d0                  ; two columns
                cmp.w   #2,DT_COLUMNS(a3)
                beq.s   .stride
                moveq   #-4,d0                  ; three
.stride:        addq.l  #1,d2                   ; DTX1 pads a column to a word
                and.w   #$FFFE,d2               ; (DTX, SPEC.md 2.2)
                move.w  d2,WS_WIDE-WS_SOURCES(a4)
.tagged:        bset    #2,d5
.cell:          move.l  d0,(a4)+
                addq.w  #4,d4
                dbra    d1,.source
                ENDPIECE effects_1
.resolved:
                .if     YMXR_MAP
; A tune that copies from frame: copy from frame as source S, and the
; start of several columns aimed at ymxr_copywide (copy.S).
                PIECE   copy_1
                bsr     ymxr_copyinit
                ENDPIECE copy_1
                .endif

; The row's columns, as the table's column map defines them (DTX, abi.md
; 2 and SPEC.md 2.4): a live column is its slot's ring, slot times N past
; the pointer, and a constant column is its value. Every read site is
; written whole, an immediate of the value where its column is constant:
; a set inits one loaded copy for each subtune, and a column live in one
; tune is constant in another. A player linked for a song has the frame
; code of the effects the song runs, and the sites of the others are
; left as they are (ymxr_kept).
                movea.l WS_IMAGE(a6),a0
                adda.l  TF_TABLE(a1),a0
                lea     DT_PAYLOAD(a0),a0       ; the table's payload
                moveq   #0,d3
                move.w  (a0),d3                 ; N, the stride from one slot
                                                ; to the next
                lea     ymxr_reads(pc),a3
                lea     ymxr_frame(pc),a4
                moveq   #0,d1
                moveq   #30-1,d2
.patch:         move.w  (a3)+,d4
                move.w  d1,d0
                bsr     ymxr_kept
                beq.s   .apart
                move.w  d1,d0
                bsr     ymxr_col
.apart:         addq.w  #1,d1
                dbra    d2,.patch
                lea     ymxr_sites(pc),a3
                moveq   #(ymxr_sites_end-ymxr_sites)/4-1,d2
.site:          move.w  (a3)+,d4
                move.w  (a3)+,d1
                move.w  d1,d0
                bsr     ymxr_kept
                beq.s   .away
                move.w  d1,d0
                and.w   #$FF,d0
                .if     YMXR_MAP
                bsr     ymxr_xcol
                .endif
                bsr     ymxr_col
.away:          dbra    d2,.site
                .if     YMXR_MAP
; And its register steps' read sites, with the branch to them (play.S).
                PIECE   copy_2
                bsr     ymxr_copysites
                ENDPIECE copy_2
                .endif
; And the sync's: its frame values, its read sites, and for a tune that
; syncs a voice the branch to its register steps (sync.S).
                PIECE   sync_2
                bsr     ymxr_syncinit
                ENDPIECE sync_2
; And each effect's start of several columns aimed at the targets of a
; sync for a tune that syncs, or back (sync.S).
                PIECE   synced_3
                bsr     ymxr_syncaim
                ENDPIECE synced_3

                .if     YMXR_AEOI
                move.b  MFP_VECTOR.w,WS_VECTOR(a6)  ; the mode kept, and the
                bclr    #3,MFP_VECTOR.w             ; the MFP ends each
                .endif

                PIECE   effects_3
                .if     YMXR_NEST
; A tune that runs one effect has no second timer to nest inside a tick,
; so the level that tick drops buys it no safety: two nops are where the
; drop would be. A tune running two or more keeps the drop. The word is
; written into the general handler, the square's and the one-row source's
; of every effect, and into the general handler's pass tail in a buffered
; core with the deferred start, where an effect that counts its passes has
; two nops in its one-row source's handler: a timer the tune does not run
; is left unclaimed, and its handlers do not run. Every handler's word is
; written on every init: a set inits one loaded copy for each subtune, and
; a subtune that ran one effect alone left its nops where the next,
; running that effect beside another, needs the drop.
                move.l  #$46FC2500,d3           ; move.w #$2500,sr, the drop,
                move.b  WS_EFFECTS(a6),d0       ; which a handler keeps unless
                and.b   #$0F,d0                 ; its effect runs alone
                move.b  d0,d1
                subq.b  #1,d1
                and.b   d1,d0                   ; more than one bit set
                bne.s   .nests
                move.l  #$4E714E71,d3           ; nop nop, for the one it runs
.nests:
                .endif

; Where deferred starts are assembled in, every handler is in two banks
; (4.8), and each bank is patched the same way: the loop below runs bank 0
; with d6 at 0 and bank 1 with d6 at BANK; otherwise it runs bank 0
; alone.
                move.l  d6,-(sp)
                moveq   #0,d6
.banks:
; The tick handlers: each one's step and loop operands name a
; separate pair of cells, its place is parked on a marker until a start,
; and the register it selects is R0 until a start aims it (SPEC.md 5.2.1).
; Each loop below walks the instances of one kind the player has, a bit
; an effect in the kind's mask: a player linked for a song has the
; instances of the effects that start a source of the kind, one after
; the other (doc/LINKER.md).
                lea     ymxr_tick0(pc),a5
                adda.w  d6,a5
                move.b  ymxr_k_effect+1(pc),d4
                moveq   #3,d2
.link:          lsr.b   #1,d4
                bcc.s   .nolink
                bsr     ymxr_link
                .if     YMXR_NEST
                move.l  d3,TICK_SR(a5)
                .if     YMXR_BUFFERED&YMXR_DEFER
                moveq   #3,d0                   ; and in the pass tail of
                sub.w   d2,d0                   ; effect 3 - d2 the add and
                bsr.w   ymxr_counts             ; the drop where it counts
                bne.s   .tcount                 ; its passes, or a bra.s
                move.w  #TICK_PSKIP,TICK_PADD(a5) ; past the two
                bra.s   .tdone
.tcount:        move.w  #TICK_PADDW,TICK_PADD(a5)
                move.l  d3,TICK_PSR(a5)
.tdone:
                .endif
                .endif
                .if     YMXR_CALLBACKS
                bsr     ymxr_ends3
                dc.w    TICK_X1,TICK_X2,TICK_X3,0
                .endif
                lea     TICK_SIZE(a5),a5
.nolink:        dbra    d2,.link
                ENDPIECE effects_3
                PIECE   counted_1
                lea     ymxr_cnt0(pc),a5
                adda.w  d6,a5
                move.b  ymxr_k_counted+1(pc),d4
                moveq   #3,d2
.linkc:         lsr.b   #1,d4
                bcc.s   .nolinkc
                bsr     ymxr_linkc
                .if     YMXR_CALLBACKS
                bsr     ymxr_ends3
                dc.w    TICKC_X1,TICKC_X2,TICKC_X3,0
                .endif
                lea     TICKC_SIZE(a5),a5
.nolinkc:       dbra    d2,.linkc
                ENDPIECE counted_1

                .if     YMXR_NEST|YMXR_CALLBACKS
                PIECE   one_1
                lea     ymxr_one0(pc),a5
                adda.w  d6,a5
                move.b  ymxr_k_one+1(pc),d4
                moveq   #3,d2
.one:           lsr.b   #1,d4
                bcc.s   .noone
                .if     YMXR_NEST
                .if     YMXR_BUFFERED&YMXR_DEFER
                moveq   #3,d0                   ; two nops where effect 3 -
                sub.w   d2,d0                   ; d2 counts its passes: its
                bsr.w   ymxr_counts             ; tail drops the level after
                beq.s   .odrop                  ; the add
                move.l  #$4E714E71,ONE_SR(a5)
                bra.s   .odone
                .endif
.odrop:         move.l  d3,ONE_SR(a5)
.odone:
                .endif
                .if     YMXR_CALLBACKS&((YMXR_BUFFERED&YMXR_DEFER)=0)
                bsr     ymxr_ends3              ; its end, which is the
                dc.w    ONE_X1,0                ; general handler's tail
                .endif                          ; otherwise (PASSEND)
                lea     ONE_SIZE(a5),a5
.noone:         dbra    d2,.one
                ENDPIECE one_1
                .endif

; A square's handler names the row it is at in the one instruction
; that moves between the two, and so does the copy of that instruction in
; its hook (4.8).
                PIECE   square_1
                lea     ymxr_sq0(pc),a5
                adda.w  d6,a5
                move.b  ymxr_k_square+1(pc),d4
                moveq   #3,d2
.sq:            lsr.b   #1,d4
                bcc.s   .nosq
                lea     SQ_VAL(a5),a3
                move.l  a3,SQ_PTR(a5)
                .if     YMXR_NEST
                move.l  d3,SQ_SR(a5)
                .endif
                .if     YMXR_DEFER
                move.l  a3,SQ_HPTR(a5)
                .endif
                .if     YMXR_BUFFERED&YMXR_DEFER
                moveq   #3,d0                   ; the pass count of effect
                sub.w   d2,d0                   ; 3 - d2 (ticks.S, SQUARE)
                bsr.w   ymxr_npass
                move.l  a3,SQ_PASSA(a5)
                move.w  #SQ_PTESTW,SQ_PTEST(a5) ; its test where the effect
                moveq   #3,d0                   ; counts its passes, or a
                sub.w   d2,d0                   ; bra.s past the add
                bsr.w   ymxr_counts
                bne.s   .sqcount
                move.w  #SQ_PSKIP,SQ_PTEST(a5)
.sqcount:
                .endif
                .if     YMXR_CALLBACKS
                bsr     ymxr_ends3
                dc.w    SQ_X1,0
                .endif
                lea     SQ_SIZE(a5),a5
.nosq:          dbra    d2,.sq
                ENDPIECE square_1

; The handlers of several columns: the places they step are in the
; handler, so one link writes every address the loop path and the step
; write, as a general handler's link does. A start writes the values,
; the loop cells and the loop word, and no timer reaches one of these
; handlers before a start has aimed its vector there.
                PIECE   two_1
                lea     ymxr_two0(pc),a5
                adda.w  d6,a5
                move.b  ymxr_k_two+1(pc),d4
                moveq   #3,d2
.linktwo:       lsr.b   #1,d4
                bcc.s   .nolinktwo
                lea     TW2_PTR1(a5),a3
                move.l  a3,TW2_STEP1(a5)
                move.l  a3,TW2_LOOP1W(a5)
                lea     TW2_PTR2(a5),a3
                move.l  a3,TW2_STEP2(a5)
                move.l  a3,TW2_LOOP2W(a5)
                .if     YMXR_CALLBACKS
                bsr     ymxr_ends3
                dc.w    TW2_X1,TW2_X2,TW2_X3,0
                .endif
                lea     TW2_SIZE(a5),a5
.nolinktwo:     dbra    d2,.linktwo
                ENDPIECE two_1
                PIECE   three_1
                .if     YMXR_BUFFERED&YMXR_DEFER&YMXR_MAP&YMXR_PERF
                lea     ymxr_tick0(pc),a5       ; ymxr_three0 is past the
                adda.w  #ymxr_three0-ymxr_tick0,a5 ; reach of a displacement
                .else
                lea     ymxr_three0(pc),a5
                .endif
                adda.w  d6,a5
                move.b  ymxr_k_three+1(pc),d4
                moveq   #3,d2
.linkthree:     lsr.b   #1,d4
                bcc.s   .nolinkthree
                lea     TW3_PTR1(a5),a3
                move.l  a3,TW3_STEP1(a5)
                move.l  a3,TW3_LOOP1W(a5)
                lea     TW3_PTR2(a5),a3
                move.l  a3,TW3_STEP2(a5)
                move.l  a3,TW3_LOOP2W(a5)
                lea     TW3_PTR3(a5),a3
                move.l  a3,TW3_STEP3(a5)
                move.l  a3,TW3_LOOP3W(a5)
                .if     YMXR_CALLBACKS
                bsr     ymxr_ends3
                dc.w    TW3_X1,TW3_X2,TW3_X3,0
                .endif
                lea     TW3_SIZE(a5),a5
.nolinkthree:   dbra    d2,.linkthree
                ENDPIECE three_1
                PIECE   envelope_1
                .if     YMXR_BUFFERED&YMXR_DEFER&YMXR_MAP&YMXR_PERF
                lea     ymxr_tick0(pc),a5       ; ymxr_env0 is past the
                adda.w  #ymxr_env0-ymxr_tick0,a5 ; reach of a displacement
                .else
                lea     ymxr_env0(pc),a5
                .endif
                adda.w  d6,a5
                move.b  ymxr_k_envelope+1(pc),d4
                moveq   #3,d2
.linkenv:       lsr.b   #1,d4
                bcc.s   .nolinkenv
                lea     TWC_PTR1(a5),a3
                move.l  a3,TWC_STEP1(a5)
                move.l  a3,TWC_LOOP1W(a5)
                lea     TWC_PTR2(a5),a3
                move.l  a3,TWC_STEP2(a5)
                move.l  a3,TWC_LOOP2W(a5)
                lea     TWC_PTR1+PLACE_LO(a5),a3
                move.l  a3,TWC_CNT(a5)          ; the first place, compared
                .if     YMXR_CALLBACKS
                bsr     ymxr_ends3
                dc.w    TWC_X1,TWC_X2,TWC_X3,0
                .endif
                lea     TWC_SIZE(a5),a5
.nolinkenv:     dbra    d2,.linkenv
                ENDPIECE envelope_1
                PIECE   countedthree_1
                .if     YMXR_BUFFERED&YMXR_MAP
                lea     ymxr_tick0(pc),a5       ; ymxr_cwide0 is past the
                adda.w  #ymxr_cwide0-ymxr_tick0,a5 ; reach of a displacement
                .else
                lea     ymxr_cwide0(pc),a5
                .endif
                adda.w  d6,a5
                move.b  ymxr_k_countedthree+1(pc),d4
                moveq   #3,d2
.linkcwide:       lsr.b   #1,d4
                bcc.s   .nolinkcwide
                lea     TWCT_PTR1(a5),a3
                move.l  a3,TWCT_STEP1(a5)
                move.l  a3,TWCT_LOOP1W(a5)
                lea     TWCT_PTR2(a5),a3
                move.l  a3,TWCT_STEP2(a5)
                move.l  a3,TWCT_LOOP2W(a5)
                lea     TWCT_PTR3(a5),a3
                move.l  a3,TWCT_STEP3(a5)
                move.l  a3,TWCT_LOOP3W(a5)
                lea     TWCT_PTR1+PLACE_LO(a5),a3
                move.l  a3,TWCT_CNT(a5)         ; the first place, compared
                .if     YMXR_CALLBACKS
                bsr     ymxr_ends3
                dc.w    TWCT_X1,TWCT_X2,TWCT_X3,0
                .endif
                lea     TWCT_SIZE(a5),a5
.nolinkcwide:     dbra    d2,.linkcwide
                ENDPIECE countedthree_1
; The handlers of a target of a sync, linked as the counted handler of two
; columns is, an instance its head and that handler, in bank 0 alone
; (handlers.S), but for the second place, which is in the head, and the
; immediates the two moves of the head write.
                PIECE   synced_1
                tst.w   d6
                bne.s   .linkedsyn
                lea     ymxr_syn0(pc),a5
                move.b  ymxr_k_synced+1(pc),d4
                moveq   #3,d2
.linksyn:       lsr.b   #1,d4
                bcc.s   .nolinksyn
                lea     TWC_PTR1(a5),a3
                move.l  a3,TWC_STEP1(a5)
                move.l  a3,TWC_LOOP1W(a5)
                lea     TWS_P2(a5),a3           ; the second place, the coarse's
                move.l  a3,TWC_STEP2(a5)        ; move's operand in the head
                move.l  a3,TWC_LOOP2W(a5)
                lea     TWC_PTR1+PLACE_LO(a5),a3
                move.l  a3,TWC_CNT(a5)          ; the first place, compared
                lea     TWS_FIRST(a5),a3
                move.l  a3,TWS_COPYA(a5)        ; the word the tick writes
                lea     TWS_W5(a5),a3           ; each move's byte, to the
                move.l  a3,TWS_V2(a5)           ; immediate of its write
                lea     TWS_W4(a5),a3
                move.l  a3,TWS_V1(a5)
                move.b  #TWS_ENTRYW,TWS_ENTRY(a5) ; the handler of a source's
                move.w  #TWS_ENDW,TWS_END(a5)   ; rows (ticks.S, TICKW)
                .if     YMXR_CALLBACKS
                bsr     ymxr_ends3
                dc.w    TWC_X1,TWC_X2,TWC_X3,0
                .endif
                lea     TWS_SIZE(a5),a5
.nolinksyn:     dbra    d2,.linksyn
.linkedsyn:
                ENDPIECE synced_1
                .if     YMXR_MAP
; Link lookup instances as above, selecting page 0 from the bank's
; page-byte table. Clearing the records below leaves every page
; uncached.
                lea     ymxr_htab(pc),a4
                tst.w   d6
                beq.s   .htab
                lea     LOOK_KINDS*4(a4),a4
.htab:
                PIECE   lk_1                    ; with the level drop the
                LINK1   LK,ymxr_k_lk,0,0,1      ; general handler has
                ENDPIECE lk_1
                PIECE   lc_1
                LINK1   LC,ymxr_k_lc,1,1,0
                ENDPIECE lc_1
                PIECE   lt_1
                LINKW   LT,ymxr_k_lt,2,0,0
                ENDPIECE lt_1
                PIECE   ln_1
                LINKW   LN,ymxr_k_ln,3,0,0
                ENDPIECE ln_1
                PIECE   lb_1
                LINKW   LB,ymxr_k_lb,4,1,0
                ENDPIECE lb_1
                PIECE   lv_1
                LINKW   LV,ymxr_k_lv,5,1,0
                ENDPIECE lv_1
                PIECE   le_1
                LINKW   LE,ymxr_k_le,6,0,1
                ENDPIECE le_1
                PIECE   lf_1
                LINKW   LF,ymxr_k_lf,7,0,1
                ENDPIECE lf_1
                PIECE   lg_1
                LINKW   LG,ymxr_k_lg,8,1,1
                ENDPIECE lg_1
                PIECE   lh_1
                LINKW   LH,ymxr_k_lh,9,1,1
                ENDPIECE lh_1
                .endif
                PIECE   effects_4
                .if     YMXR_DEFER
                tst.w   d6
                bne.s   .banked
                move.w  #BANK,d6
                bra     .banks
.banked:
                .endif
                move.l  (sp)+,d6

; The effects' records: the kept target, select, count and shape empty
; until a start, the first row the parked place, so a start that moves
; no place is at row 0 of the source it names (SPEC.md 4.1 step 4), and
; no start pending.
                lea     WS_FX(a6),a0
                lea     ymxr_park(pc),a1
                moveq   #3,d0
.clear:         movea.l a0,a2
                moveq   #FX_SIZE/4-1,d1
.zero:          clr.l   (a2)+
                dbra    d1,.zero
                move.l  a1,FX_FIRST(a0)
                move.l  a1,FX_FIRST2(a0)
                move.l  a1,FX_FIRST3(a0)
                lea     FX_SIZE(a0),a0
                dbra    d0,.clear
                .if     YMXR_DEFER
                sf      WS_ARMING(a6)
                .endif
                .if     YMXR_BUFFERED&YMXR_DEFER
; In each installer the player keeps, an effect's where it keeps its
; deferred start, the address of the effect's pass count, which the
; start sets to 0 (ticks.S, INSTALL).
                moveq   #3,d2
.npass:         btst    d2,ymxr_k_defer+1(pc)
                beq.s   .nonpass
                move.w  d2,d0
                lsl.w   #3,d0
                lea     ymxr_timers(pc),a5
                adda.w  4(a5,d0.w),a5           ; the effect's installer
                move.w  d2,d0
                bsr.w   ymxr_npass
                move.l  a3,INST_NPASS(a5)
.nonpass:       dbra    d2,.npass
                .endif
                ENDPIECE effects_4

; With callbacks, the ends of the handlers outside the loops above, in
; bank 0 alone
; (ymxr_ends): each installer the player keeps, an effect's where it
; keeps its deferred start, laid out for a control register of one timer
; on effects 0 and 2 and for a shared one on effects 1 and 3 (ticks.S,
; INSTALL); and the four handlers of copy from frame.
                .if     YMXR_CALLBACKS&YMXR_DEFER
                PIECE   effects_10
                .endif
                .if     YMXR_CALLBACKS&YMXR_DEFER
                moveq   #0,d2
.xinst:         btst    d2,ymxr_k_defer+1(pc)
                beq.s   .xnoinst
                move.w  d2,d0
                lsl.w   #3,d0
                lea     ymxr_timers(pc),a5
                adda.w  4(a5,d0.w),a5           ; the effect's installer
                btst    #0,d2
                bne.s   .xshared
                bsr     ymxr_ends
                dc.w    INST_X1,0
                bra.s   .xnoinst
.xshared:       bsr     ymxr_ends
                dc.w    INSTS_X1,0
.xnoinst:       addq.w  #1,d2
                cmp.w   #4,d2
                bne.s   .xinst
                .endif
                .if     YMXR_CALLBACKS&YMXR_DEFER
                ENDPIECE effects_10
                .endif
                .if     YMXR_CALLBACKS&YMXR_MAP
                PIECE   copy_6
                lea     ymxr_cx0(pc),a5
                moveq   #0,d2
.xcopy:         bsr     ymxr_ends
                dc.w    CX_X1,0
                lea     CX_SIZE(a5),a5
                addq.w  #1,d2
                cmp.w   #4,d2
                bne.s   .xcopy
                ENDPIECE copy_6
                .endif
                .if     YMXR_MAP
                .if     YMXR_BUFFERED
                movea.l 4(sp),a2                ; the page area, past the
                .else                           ; ring's header
                movea.l (sp),a2                 ; the page area
                .endif
                bsr     ymxr_prefill
                tst.l   d0
                bmi     .bad6
                .endif

; The start tells three shapes apart off one cell, and a tune using one
; of the two shapes with a separate handler and not the other needs no
; test: the branch that leaves the general handler's path goes straight
; to that shape's block, and the start pays no test for the shape it
; does not use. A tune using both, or neither, keeps the test. The word
; is written on every path: a tune before this one that used one shape
; wrote its block there, and a set inits one loaded copy for every
; subtune.
; Bit 16 of d1 and bit 8 of d0 mark a branch to the start of a source of
; one row, past the square's, whose bytes init adds for each effect.
                PIECE   effects_5
                move.l  #PICK_BOTH&$FFFF,d1
                move.b  d5,d0
                btst    #2,d0                   ; a tune with a source of
                bne.s   .only                   ; several columns keeps the
                tst.b   d0                      ; test in: such a source's
                beq.s   .only                   ; cell is a tag past the two
                cmp.b   #3,d0
                beq.s   .only
                move.l  #$10000|(PICK_ONE&$FFFF),d1
                btst    #0,d0
                beq.s   .only
                move.l  #PICK_SQ&$FFFF,d1
.only:          move.l  #((WIDE_ONE&$FFFF)<<16)|$100|(RESET_DONE&$FF),d0
                btst    #2,d5                   ; and the three branches that
                beq.s   .aims                   ; lie elsewhere where it has
                move.l  #((WIDE_WIDEN&$FFFF)<<16)|(RESET_WIDE&$FF),d0
.aims:

; The effects the tune runs are read every row; the others are jumped
; over by the branch at each macro's head, where the tune does not run
; its effect.
; The head of each effect: the effect's first read where the tune runs
; it, and where it does not, a branch, its displacement to the head of
; the next effect the tune does run or past the last of them. A run of
; effects the tune does not run then costs one branch. This is after the
; sites above, which write the read whole into the two words a skipped
; effect's branch occupies, so a head the tune runs is that read already.
                lea     ymxr_frame(pc),a4
                lea     ymxr_overs(pc),a3
                lea     ymxr_resets(pc),a2
                lea     ymxr_regs(pc),a5        ; past effect 3's frame code
                moveq   #3,d2
.over:          move.w  (a3)+,d4
                btst    d2,ymxr_k_effect+1(pc)  ; an effect the link left
                bne.s   .linked                 ; out: no head, and its reset
                bra.w   .unlinked               ; is not there
.linked:        lea     (a4,d4.w),a1
                btst    d2,WS_EFFECTS(a6)
                beq.s   .skip
                movea.l a1,a5                   ; the effect's first read
                bra.s   .pick
.skip:          move.w  #$6000,(a1)             ; bra.w: the head the assembler
                move.l  a5,d3                   ; wrote, which a tune before
                sub.l   a1,d3                   ; this one that ran the effect
                subq.l  #2,d3                   ; replaced with the read
                move.w  d3,2(a1)
.pick:          move.l  d0,d5
                .if     YMXR_MAP
; Bits 5 and 6 of the effects byte as the effect runs them, in d3: bit 6
; where the effect keeps the cut's piece (ymxr_k_cut), and a tune of
; version 11 otherwise as one that cuts no source. An effect that cuts
; runs the counted handler at any shape, whose place's reset reads the
; running cut.
                move.b  WS_EFFECTS(a6),d3
                and.b   #$60,d3
                btst    d2,ymxr_k_cut+1(pc)
                bne.s   .xkept
                bclr    #6,d3
.xkept:         btst    #6,d3
                beq.s   .xreset
                move.b  #RESET_X&$FF,d5
.xreset:
                .endif
                move.w  (a2),d4
                move.b  d5,(a4,d4.w)            ; the place's reset, at the site
                move.w  d1,d4                   ; the table names; a branch to
                btst    #16,d1                  ; the start of a source of one
                beq.s   .pset                   ; row is past the square's
                add.w   RES_ONE(a2),d4
.pset:          move.w  d4,PICK_AT(a1)
                swap    d5
                btst    #8,d0
                beq.s   .wset
                add.w   RES_ONE(a2),d5
.wset:          move.w  d5,WIDE_AT(a1)

                .if     YMXR_DEFER
; A tune that defers a start, bit 4 of the effects used (SPEC.md 3.3),
; aims three branches of every effect at the paths that read a pending
; start (4.8); every other tune keeps the three the assembler wrote, so
; its frame costs what it cost before deferred starts. Each is written
; on every init, as the heads are.
                btst    #4,WS_EFFECTS(a6)
                beq.s   .plain
                btst    d2,ymxr_k_defer+1(pc)   ; and an effect that keeps the
                beq.s   .plain                  ; paths, which defers one
                move.w  #$6000,RS_AT(a1)        ; bra.w
                AIM     RS_DEFER,RS_AT+2,RES_DEFER
                AIM     UNSET_DEFER,UNSET_AT,RES_DEFER
                move.w  #$6000,SET_AT(a1)       ; bra.w
                AIM     SET_DEFER,SET_AT+2,RES_DEFER
                bra.s   .aimed
.plain:         move.l  #$08020006,RS_AT(a1)    ; btst #6,d2
                AIM     UNSET_RATE,UNSET_AT,RES_TAIL
                move.w  #$6700,SET_AT(a1)       ; beq.w
                AIM     SET_STOP,SET_AT+2,RES_TAIL
.aimed:
                .endif

                .if     YMXR_MAP
; For effects bit 5, redirect each effect's start, unset-source and
; timer-reset branches to mapping-aware paths. Reset preserves the
; control byte in d3 for remaps. Other tunes use identity start and
; ordinary rate/reset paths. Rewrite every branch at each init.
;
; With deferred support, an unset mapping continues through _retune when
; the tune also defers starts. That path updates the record after a tick
; installs a pending start; other tunes continue directly to rate
; processing.
;
; For effects bit 6, version 11, in an effect that keeps the cut's
; piece, the start and the unset source are aimed at the paths that read
; the cut column first (_xnow, _xunset), and the timer's reset as for bit
; 5, at the path that keeps the control byte before the reset in d3 for
; the recut (_rmk); where the tune defers a start, the start's test as
; well, so the arming captures the kept cut after the row (_xcheck). The
; head ors the column at 30 + i, the cut column where the tune maps no
; value; where it maps one, the head's branch on the set bits is aimed
; past the count at the or of the cut column at 34 + i (_xhead). A link
; keeps the piece where a row sets the effect's cut column, and an effect
; without it runs the tune as one that cuts no source.
                move.w  #HEAD_SOME,HEAD_AT(a1)
                cmp.b   #$60,d3
                bne.s   .head
                move.w  #HEAD_X,HEAD_AT(a1)
.head:          btst    d2,ymxr_k_map+1(pc)     ; an effect that keeps the
                beq.w   .identity               ; paths, which maps one
                .if     YMXR_DEFER
                move.w  RES_MAP(a2),d4          ; the remap's exit, in its
                lea     (a1,d4.w),a0            ; piece, to the rate past the
                move.w  RES_TAIL(a2),d4         ; deferred start's piece, on
                sub.w   RES_DEFER(a2),d4        ; every init
                add.w   #REMAP_RATE,d4
                move.w  d4,REMAP_AT(a0)
                .endif
                tst.b   d3
                beq.s   .identity
                btst    #6,d3
                bne.s   .cuts
                AIM     NOW_MAP,NOW_AT,RES_MAP
                AIM     UNSET_MAP,UNSET_AT,RES_MAP
                bra.s   .reset
.cuts:          AIM     NOW_X,NOW_AT,RES_CUT
                AIM     UNSET_X,UNSET_AT,RES_CUT
                .if     YMXR_DEFER
                btst    #4,WS_EFFECTS(a6)       ; and the start that defers,
                beq.s   .reset                  ; through the cut column
                btst    d2,ymxr_k_defer+1(pc)
                beq.s   .reset
                AIM     SET_X,SET_AT+2,RES_CUT
                .endif
.reset:         move.w  #$6000,RS_AT(a1)        ; bra.w
                AIM     RS_MAP,RS_AT+2,RES_MAP
                .if     YMXR_DEFER
                btst    #4,WS_EFFECTS(a6)
                beq.s   .mapsnext
                btst    d2,ymxr_k_defer+1(pc)
                beq.s   .mapsnext
                move.w  #REMAP_RETUNE,REMAP_AT(a0)
                .endif
                bra.s   .mapsnext
.identity:      move.w  #NOW_START,NOW_AT(a1)
                .if     YMXR_DEFER=0
                AIM     UNSET_RATE,UNSET_AT,RES_TAIL
                move.l  #$08020006,RS_AT(a1)    ; btst #6,d2
                .endif
.mapsnext:
                .endif
.unlinked:      lea     RES_SIZE(a2),a2
                dbra    d2,.over
                ENDPIECE effects_5

; The advance's address, written into the call that plays: a slot is
; a bra.w (DTX, abi.md 1), so the body is two bytes past the slot
; plus the branch's displacement, and a play call reaches it in one jsr.
                movea.l WS_IMAGE(a6),a2
                lea     IM_ADVANCE(a2),a3
                move.w  2(a3),d0
                ext.l   d0
                lea     2(a3,d0.l),a3
                lea     ymxr_call+2(pc),a4
                move.l  a3,(a4)

; The first row, read here so that a call writes a row it already has
; (SPEC.md 4): the writes then leave a host's clock at one offset,
; by the advance for the next row.
                move.l  a6,-(sp)
                lea     WS_STATE(a6),a6         ; the block, in a6
                jsr     (a3)                    ; a1 the row
                movea.l (sp)+,a6

; The claim list (SPEC.md 3.6, 4.1 step 6; BINARIES.md 1.2): the claims
; block cleared; then, where bit 5 of byte 10 marks a list after the
; source index, the claims at init, the list's end, the entry the wrap
; returns to, the first whose row is RR or later, and the explicit
; effects, those the list names; and the list's place at its first entry,
; which aims the end-of-call site (play.S, ymxr_clkey).
                PIECE   claims_2
                movea.l a6,a0
                lea     WS_CLAIM(a0),a3
                moveq   #CL_SIZE/4-1,d0
.clclear:       clr.l   (a3)+
                dbra    d0,.clclear
                movea.l WS_TUNE(a0),a2
                suba.l  a1,a1                   ; no list: its place and end
                btst    #5,TF_SYNC(a2)          ; at 0
                beq.s   .clkey
                moveq   #0,d0
                move.b  TF_SOURCES(a2),d0
                lsl.w   #2,d0
                .if     YMXR_MAP
                move.w  TF_VERSION(a2),d1       ; the index at 28 in version
                sub.w   #9,d1                   ; 10, and at 32 in 11
                ble.s   .clat
                lsl.w   #2,d1
                add.w   d1,d0
.clat:
                .endif
                lea     TF_INDEX(a2,d0.w),a1    ; N, the claims at init, 0
                move.w  (a1)+,d0
                move.b  (a1)+,d1
                addq.l  #1,a1                   ; the first entry
                move.b  d1,WS_CLAIM+CL_INIT(a0)
                mulu    #CL_ENTRY,d0
                lea     (a1,d0.l),a3
                move.l  a3,WS_CLAIM+CL_END(a0)
                movea.l a3,a4                   ; the wrap: the end until an
                move.l  WS_RR(a0),d2            ; entry's row is RR or later
                movea.l a1,a2
.clscan:        cmpa.l  a3,a2
                beq.s   .clscanned
                move.b  4(a2),d0
                bset    d0,d1                   ; the explicit effects
                cmpa.l  a3,a4
                bne.s   .clnext
                cmp.l   (a2),d2
                bhi.s   .clnext
                movea.l a2,a4
.clnext:        addq.l  #CL_ENTRY,a2
                bra.s   .clscan
.clscanned:     move.l  a4,WS_CLAIM+CL_WRAP(a0)
                move.b  d1,WS_CLAIM+CL_EXPLICIT(a0)
.clkey:         bsr.w   ymxr_clkey
                ENDPIECE claims_2
; The implicit timers the tune runs, claimed, each claim a piece of its
; effect's block, and the test that leaves an explicit effect to the list
; a piece of the effect's claims block. The others are left as they are.
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                PIECE   claim0_4
                btst    #0,WS_CLAIM+CL_EXPLICIT(a6)
                bne.w   .implicit0
                ENDPIECE claim0_4
                PIECE   effect0_8
                CLAIM   0,$FFFFFA19,$F0,$134,$FFFFFA07,5,ymxr_tick0
.implicit0:
                ENDPIECE effect0_8
                PIECE   claim1_4
                btst    #1,WS_CLAIM+CL_EXPLICIT(a6)
                bne.w   .implicit1
                ENDPIECE claim1_4
                PIECE   effect1_8
                CLAIM   1,$FFFFFA1D,$F0,$110,$FFFFFA09,4,ymxr_tick1
.implicit1:
                ENDPIECE effect1_8
                PIECE   claim2_4
                btst    #2,WS_CLAIM+CL_EXPLICIT(a6)
                bne.w   .implicit2
                ENDPIECE claim2_4
                PIECE   effect2_8
                CLAIM   2,$FFFFFA1B,$F0,$120,$FFFFFA07,0,ymxr_tick2
.implicit2:
                ENDPIECE effect2_8
                PIECE   claim3_4
                btst    #3,WS_CLAIM+CL_EXPLICIT(a6)
                bne.w   .implicit3
                ENDPIECE claim3_4
                PIECE   effect3_8
                CLAIM   3,$FFFFFA1D,$0F,$114,$FFFFFA09,5,ymxr_tick3
.implicit3:
                ENDPIECE effect3_8
                move.w  (sp)+,sr
; The claims at init: each effect of the byte kept and claimed, effects 0
; to 3 (play.S, ymxr_claim0); then the implicit effects the tune runs,
; claimed above, among the claims, and every select mask as the claims
; set it.
                PIECE   claims_7
                moveq   #0,d4
.clinit:        btst    d4,WS_CLAIM+CL_INIT(a6)
                beq.s   .clnone
                move.w  d4,d1
                add.w   d1,d1
                lea     ymxr_clto(pc),a2
                move.w  (a2,d1.w),d1
                jsr     (a2,d1.w)
.clnone:        addq.w  #1,d4
                cmp.w   #4,d4
                bne.s   .clinit
                moveq   #15,d0
                and.b   WS_EFFECTS(a6),d0
                move.b  WS_CLAIM+CL_EXPLICIT(a6),d1
                not.b   d1
                and.b   d1,d0
                or.b    d0,WS_CLAIM+CL_CLAIMS(a6)
                movea.l a6,a0
                .if     YMXR_BUFFERED
                move.b  WS_CLAIM+CL_CLAIMS(a6),WS_BUF+BF_CLAIMS(a6)
                .endif
                bsr.w   ymxr_clmasks
                ENDPIECE claims_7
                .if     YMXR_BUFFERED
                movea.l (sp)+,a3
                bsr.w   ymxr_bring
                bne.s   .ringless
                .endif
                .if     YMXR_MAP
                addq.l  #4,sp
                .endif
                movea.l (sp)+,a6
                moveq   #0,d0
                rts
                .if     YMXR_BUFFERED
.ringless:
                .if     YMXR_MAP
                addq.l  #4,sp
                .endif
                movea.l (sp)+,a6
                rts
                .endif
.bad6:
                .if     YMXR_BUFFERED
                addq.l  #4,sp
                .endif
                .if     YMXR_MAP
                addq.l  #4,sp
                .endif
                movea.l (sp)+,a6
.bad:           moveq   #-1,d0
                rts

; Under YMXR_PCREL a tick reads its row through a signed word
; displacement from the instruction that reads it, so every row of every
; source is within reach of every handler. a5 the source's first row,
; a3 its DTX1 table: the rows run (C - 1) strides and R bytes from the
; first (SPEC.md 3.1.2), and the handlers run from ymxr_handlers, the
; head of the first handler of a target of a sync, to ymxr_reach. Carry
; marks a source a displacement does not reach, which init reports -1
; for. d0, d2 and a0 clobbered.
                .if     YMXR_PCREL
                PIECE   effects_2
ymxr_inreach:   move.l  DT_ROWS(a3),d0
                addq.l  #1,d0
                and.w   #$FFFE,d0               ; align(R), a column's stride
                moveq   #0,d2                   ; (DTX, SPEC.md 2.2)
                move.w  DT_COLUMNS(a3),d2
                subq.w  #1,d2
                mulu    d2,d0                   ; the columns before the last
                add.l   DT_ROWS(a3),d0
                lea     -1(a5,d0.l),a0          ; the source's last byte
                move.l  a0,d0
                lea     ymxr_handlers(pc),a0
                sub.l   a0,d0                   ; from the first handler
                cmp.l   #32767,d0
                bgt.s   .far
                lea     ymxr_tick0(pc),a0
                adda.w  #ymxr_reach-ymxr_tick0,a0
                move.l  a0,d0
                sub.l   a5,d0                   ; to the source's first byte
                cmp.l   #32768,d0
                bgt.s   .far
                andi.b  #$FE,ccr
                rts
.far:           ori.b   #1,ccr
                rts
                ENDPIECE effects_2
                .endif

; One read site written whole, of column d0, out of the payload in a0 and
; N in d3 (DTX, SPEC.md 2.4 to 2.6): the word at (a4,d4.w) is its operand
; and the word before it its opcode. The column map is at +8 of the
; payload, and at +10 under DTX5, behind D. A live column is read at its
; displacement, its slot times N, and a constant column's read is the
; same instruction with its value as an immediate, which costs 8 cycles
; to the displacement's 12 and sets the flags as the read sets them. The
; constant values follow the map in column order, so a constant column's
; value is one byte past the value of each constant column before it.
; The opcode as it is defines the read, whichever the last init wrote: an
; or into d1, its bits 14 to 12 clear; a move into d2, bit 10 set; or a
; move into d1, the head of an effect's bra.w being one. a6 the workspace;
; d0, d4, a1 and a5 clobbered.
ymxr_col:       lea     (a4,d4.w),a5            ; the operand
                .if     YMXR_MAP
                move.w  DT_COLUMNS-DT_PAYLOAD(a0),d4    ; C, less the sync
                movea.l WS_TUNE(a6),a1                  ; length columns of
                btst    #6,TF_SYNC(a1)                  ; a tune of version
                beq.s   .groups                         ; 15 (SPEC.md 1.12.2)
                subq.w  #3,d4
.groups:        cmp.w   d4,d0                   ; a column at or past those,
                bcs.s   .in                     ; a mapping column of a
                move.w  #$8000,d0               ; version 9 tune: the
                bra.s   .put                    ; constant 0
.in:
                .endif
; A sync length column's site enters here, a5 its operand (sync.S).
ymxr_colsync    equ     *
                lea     8(a0),a1                ; the map
                cmp.b   #5,DT_VARIANT-DT_PAYLOAD(a0)
                bne.s   .map
                addq.l  #2,a1                   ; DTX5's, behind D
.map:           moveq   #0,d4
                move.b  (a1,d0.w),d4            ; the column's byte of the map
                cmp.b   #$FF,d4
                beq.s   .value
                mulu.w  d3,d4                   ; its slot times N
                move.w  d4,d0
                bra.s   .put
.value:         moveq   #0,d4                   ; the constant columns before
                subq.w  #1,d0                   ; it
                bmi.s   .at
.before:        cmp.b   #$FF,(a1,d0.w)
                bne.s   .slot
                addq.w  #1,d4
.slot:          dbra    d0,.before
.at:            adda.w  d4,a1                   ; the values, behind the map
                adda.w  DT_COLUMNS-DT_PAYLOAD(a0),a1    ; of C columns
                moveq   #0,d0
                move.b  (a1),d0
                bset    #15,d0
.put:           move.w  #$7000,d4
                and.w   -2(a5),d4
                beq.s   .or
                move.w  #$0400,d4
                and.w   -2(a5),d4               ; bit 10: a move into d2
                lsr.w   #1,d4
                add.w   #$1229,d4               ; move.b d16(a1),d1 or d2
                tst.w   d0
                bpl.s   .live
                eori.w  #$0015,d4               ; move.b #v,d1 or d2
                bra.s   .immediate
.or:            move.w  #$8229,d4               ; or.b d16(a1),d1
                tst.w   d0
                bpl.s   .live
                moveq   #$0001,d4               ; or.b #v,d1
.immediate:     and.w   #$00FF,d0
.live:          move.w  d4,-2(a5)
                move.w  d0,(a5)
                rts

                .if     YMXR_MAP
; The column a site reads in a tune of version 11 (SPEC.md 3.3.5): a cut
; column, 34 + i in the table of sites, is at 30 + i where the tune maps
; no value, and a mapping column's site then reads the constant 0, past
; the table's columns. The head's or of the column at 30 + i, an entry
; without a piece's mark, reads that column: the cut column there. d0 the
; column, d1 the site's entry.
ymxr_xcol:      cmp.w   #30,d0
                bcs.s   .done                   ; a column of every version
                btst    #6,WS_EFFECTS(a6)
                beq.s   .done
                btst    #5,WS_EFFECTS(a6)
                bne.s   .done
                subq.w  #4,d0
                cmp.w   #30,d0
                bcc.s   .done                   ; a cut column, at 30 + i
                addq.w  #4,d0
                cmp.w   #$100,d1
                bcs.s   .done                   ; the head's or
                move.w  #$FF,d0                 ; a mapping column
.done:          rts
                .endif

; Z set where a link left out the read site. The low byte of d1 is
; the column, and the high byte marks an optional piece. d0 is scratch.
ymxr_kept:      and.w   #$FF,d0
                sub.w   #14,d0
                bcs.s   .register
                cmp.w   #16,d0
                bcs.s   .effect
                sub.w   #16,d0                  ; a mapping column's effect
                .if     YMXR_MAP
                and.w   #3,d0                   ; or a cut column's
                .endif
                bra.s   .at
.effect:        lsr.w   #2,d0
.at:            btst    d0,ymxr_k_effect+1(pc)
                beq.s   .done
                .if     YMXR_MAP
                btst    #8,d1
                beq.s   .map_done
                btst    d0,ymxr_k_map+1(pc)
                rts
.map_done:
                btst    #10,d1
                beq.s   .cut_done
                btst    d0,ymxr_k_cut+1(pc)
                rts
.cut_done:
                .endif
                .if     YMXR_DEFER
                btst    #9,d1
                beq.s   .kept
                btst    d0,ymxr_k_defer+1(pc)
                rts
.kept:
                .endif
.register:      moveq   #1,d0
.done:          rts

; a5 a tick handler: its operands linked, its place parked and its loop
; word the halt's, so a tick before the first start stops the timer.
                PIECE   effects_6
                .if     YMXR_BUFFERED&YMXR_DEFER
; Whether effect d0 counts its passes (ticks.S, PASSEND): Z clear where
; the tune defers a start, bit 4 of the effects used, and the effect's
; bit of ymxr_k_defer is 1, the effects whose branches init aims at the
; deferred start's piece: every effect in the carried core, and in a
; linked core each effect whose rows defer a start (doc/LINKER.md); Z set
; otherwise. ymxr_ptailn reads an effect's count at an arming of the
; effect's deferred start alone. a6 the workspace.
ymxr_counts:    btst    #4,WS_EFFECTS(a6)
                beq.s   .none
                btst    d0,ymxr_k_defer+1(pc)
.none:          rts
; The address of the pass count of effect d0 in a3, at the bits of its
; vector (equates.S, WS_NPASS), a6 the workspace. d0 clobbered.
ymxr_npass:     lsl.w   #3,d0
                lea     ymxr_timers(pc),a3
                move.w  (a3,d0.w),d0            ; the vector
                lsr.w   #2,d0
                and.w   #9,d0
                lea     WS_NPASS(a6),a3
                adda.w  d0,a3
                rts
                .endif
ymxr_link:
                .if     YMXR_BUFFERED&YMXR_DEFER
                moveq   #3,d0                   ; the pass count of effect
                sub.w   d2,d0                   ; 3 - d2, in the tail every
                bsr.s   ymxr_npass              ; handler of the effect in
                move.l  a3,TICK_PASSA(a5)       ; the bank ends a pass in
                .endif                          ; (ticks.S, PASSEND)
                lea     TICK_PTR(a5),a3
                move.l  a3,TICK_STEP(a5)
                move.l  a3,TICK_LOOPW(a5)
                move.w  #TICK_ONCEW,TICK_LAST(a5)
                .if     YMXR_PCREL
                clr.w   TICK_CELL(a5)
                lea     ymxr_park(pc),a3
                suba.l  a5,a3
                suba.w  #TICK_PTR,a3
                move.w  a3,TICK_PTR(a5)
                .else
                clr.l   TICK_CELL(a5)
                lea     ymxr_park(pc),a3
                move.l  a3,TICK_PTR(a5)
                .endif
                clr.b   TICK_SEL(a5)            ; R0, the register of the kept
                rts                             ; target init leaves (SPEC.md 5.2.1)

; The ends of the handler at a5 (ticks.S, RETURN), an offset a word in the
; list after the call and a 0 after the last: an rte at each where the
; effect's entry in ymxr_jumps is negative, and a jmp (xxx).l to the entry
; where it is 0 or above, its address in the four bytes after the rte.
; ymxr_ends writes the ends of effect d2, and ymxr_ends3 those of effect
; 3 - d2, as a loop that counts d2 down from 3 has it. The call returns
; after the list, and every register is as it was.
                .if     YMXR_CALLBACKS
ymxr_ends3:     movem.l d0-d2/a3-a4,-(sp)
                neg.w   d2
                addq.w  #3,d2
                bra.s   ymxr_endsat
ymxr_ends:      movem.l d0-d2/a3-a4,-(sp)
ymxr_endsat:    movea.l 20(sp),a4               ; the list
                add.w   d2,d2
                add.w   d2,d2
                lea     ymxr_jumps(pc),a3
                move.l  (a3,d2.w),d0            ; the callback
                move.w  #$4E73,d2               ; rte
                tst.l   d0
                bmi.s   .next
                move.w  #$4EF9,d2               ; jmp (xxx).l
                bra.s   .next
.end:           move.w  d2,(a5,d1.w)
                move.l  d0,2(a5,d1.w)
.next:          move.w  (a4)+,d1
                bne.s   .end
                move.l  a4,20(sp)               ; the return, after the list
                movem.l (sp)+,d0-d2/a3-a4
                rts
                .endif
                ENDPIECE effects_6

                PIECE   counted_2
; a5 a counted handler, the same way: its operands linked, its last
; row's place at its place, its cell at 0 and its loop word the halt's,
; so a tick before the first start writes the parked marker and stops the
; timer, as the handler above does.
ymxr_linkc:
                lea     TICKC_PTR(a5),a3
                move.l  a3,TICKC_STEP(a5)
                move.l  a3,TICKC_LOOPW(a5)
                lea     TICKC_PTR+PLACE_LO(a5),a3
                move.l  a3,TICKC_CNTA(a5)       ; the place, compared
                move.w  #TICKC_ONCEW,TICKC_LAST(a5)
                .if     YMXR_PCREL
                clr.w   TICKC_CELL(a5)
                .else
                clr.l   TICKC_CELL(a5)
                .endif
                lea     ymxr_park(pc),a3
                .if     YMXR_PCREL
                suba.l  a5,a3
                suba.w  #TICKC_PTR,a3
                move.w  a3,TICKC_PTR(a5)
                .else
                move.l  a3,TICKC_PTR(a5)
                .endif
                move.w  a3,TICKC_LASTP(a5)      ; the place's word
                clr.b   TICKC_SEL(a5)           ; R0, as init leaves the kept
                rts                             ; target (SPEC.md 5.2.1)
                ENDPIECE counted_2
