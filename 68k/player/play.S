; play.S - YMXR_play with the code of a frame inside it, and the tables from
; which init patches the reads of the row.

                .if     YMXR_CODED
; The model of the ticks has work to do in this frame, because the count in
; WS_LEFT is 0 or more (buffer.S, ymxr_mfol). It returns to ymxr_bmodeled.
ymxr_bmodel:    bra.w   ymxr_mfol
; The ring is full, so advance returns 0 without a frame.
ymxr_bfull:
ymxr_bsy3:      sf      ($12345678).l
                moveq   #0,d0
                rts
; The tune has played its last row. The first advance after it writes one
; frame for the end: without a register block, and with code that makes play
; return -1. Every later advance returns without a frame (buffer.S,
; ymxr_bended).
;
; a3 is the slot. d0 is the index of the slot after it, which advance has
; already compared with the read index.
ymxr_bend:      tst.b   WS_BUF+BF_ENDED(a0)
                bne.s   ymxr_bfull
                st      WS_BUF+BF_ENDED(a0)
                clr.l   BS_BLOCK(a3)
                clr.w   BS_COUNT(a3)
                move.l  #$4EEC0000+((ymxr_bended-ymxr_bbase)&$FFFF),BS_CODE(a3) ; jmp (d16,a4)
ymxr_bwi3:      move.w  d0,($12345678).l
ymxr_bsy4:      sf      ($12345678).l
                moveq   #1,d0
                rts

; YMXR_advance: prepares the frame for the next row in the slot at the write
; index (BINARIES.md 2.12). a0 is the workspace. It returns 1 in d0.l if it
; wrote a frame, and 0 if the ring is full or the frame for the end is already
; there. d0-d5 and a0-a5 are clobbered; d6, d7 and a6 are kept.
;
; The busy flag is set while this runs. A play call that interrupts it and
; finds the ring empty then does not start a second advance inside this one.
; Init writes every address of the header and the ring as an immediate
; (buffer.S, ymxr_bring).
;
; The branch at ymxr_bhpl has two forms. While there are rows left it goes to
; the model of the ticks. After the last row it goes to the end of the tune.
; Init writes the first form for each subtune (ymxr_bring), and the advance of
; the last row writes the second (ymxr_bover). The start of a frame therefore
; only tests the ring and the count of the model.
;
; For a tune with a pitch source, init writes branches to pitch.S at ymxr_bafter
; and ymxr_brow.
YMXR_advance:
ymxr_bsy1:      st      ($12345678).l           ; busy
ymxr_bwi1:      move.w  ($12345678).l,d0        ; the write index
ymxr_bfr1:      lea     ($12345678).l,a3        ; the ring's first byte
                adda.w  d0,a3                   ; the slot
ymxr_bafter:    move.w  BS_NEXT(a3),d0          ; the ring is full where the
ymxr_bri1:      cmp.w   ($12345678).l,d0        ; slot after this one is the
                beq.s   ymxr_bfull              ; slot play reads next
ymxr_bhead:     addq.l  #1,WS_LEFT(a0)          ; the frame, counted for the
ymxr_bhpl:      bpl.s   ymxr_bmodel             ; model of the ticks
ymxr_bmodeled:  move.l  a6,-(sp)
                movea.l a3,a2                   ; the slot, which the effects
                lea     BS_CODE(a3),a6          ; keep, and its code
ymxr_brow:      movea.l WS_STATE+IM_POINTER(a0),a1  ; the row
                .else
; YMXR_play: the play call of a program that has the player alone (BINARIES.md
; 5.1). a0 is the workspace. It returns 0 in d0, or -1 after the last row of a
; tune that plays once. d0-d5 and a0-a5 are clobbered; d6, d7 and a6 are kept.
; The play call of the SNDH core goes to ymxr_row directly (YMXR_sndh.S).
                .if     YMXR_ROWS=0
YMXR_play:      tst.l   WS_ROWS(a0)
                beq.s   .over
                move.l  a6,-(sp)
                bsr.s   ymxr_row
                movea.l (sp)+,a6
                moveq   #0,d0
                rts
.over:          moveq   #-1,d0
                rts

; ymxr_row: writes the row that the call before it has read, and reads the
; next one. a0 is the workspace. It ends with a jump to DTX advance, whose rts
; returns to the caller. d0-d5 and a0-a6 are clobbered.
ymxr_row:       movea.l WS_STATE+IM_POINTER(a0),a1  ; the row, where the
                lea     YM_SELECT.w,a2          ; advance of the call before
                                                ; this one left the image
                .else
; The frame of the player with a ring of rows (rows.S). The reader's advance
; is in the advance of that player, and the jumps to it at ymxr_call and
; ymxr_next go to an rts.
ymxr_frow:      movea.l WS_ROWAT(a0),a1
                lea     YM_SELECT.w,a2
                .endif
                .endif

; ---------------------------------------------------------------- frame

; The work of a frame (SPEC.md 4), as part of the call. a1 is the row, a2 the
; select register of the chip, and a0 the workspace.
ymxr_frame:
; The effects, each with its four columns (SPEC.md 4.2 step 3).
                PIECE   effect0_1
                EFFECT  WS_FX,_14,_15,_16,_17,_30,$FFFFFA19,$FFFFFA1F,$FFFFFA07,5,$F0,0,0,ymxr_tick0,ymxr_sq0,ymxr_one0,effect0,$134,ymxr_lk0,_34
                ENDPIECE effect0_11
                PIECE   effect1_1
                EFFECT  WS_FX+FX_SIZE,_18,_19,_20,_21,_31,$FFFFFA1D,$FFFFFA25,$FFFFFA09,4,$F0,0,1,ymxr_tick1,ymxr_sq1,ymxr_one1,effect1,$110,ymxr_lk1,_35
                ENDPIECE effect1_11
                PIECE   effect2_1
                EFFECT  WS_FX+FX_SIZE+FX_SIZE,_22,_23,_24,_25,_32,$FFFFFA1B,$FFFFFA21,$FFFFFA07,0,$F0,0,0,ymxr_tick2,ymxr_sq2,ymxr_one2,effect2,$120,ymxr_lk2,_36
                ENDPIECE effect2_11
                PIECE   effect3_1
                EFFECT  WS_FX+FX_SIZE+FX_SIZE+FX_SIZE,_26,_27,_28,_29,_33,$FFFFFA1D,$FFFFFA23,$FFFFFA09,5,$0F,4,1,ymxr_tick3,ymxr_sq3,ymxr_one3,effect3,$114,ymxr_lk3,_37
                ENDPIECE effect3_11
; The register columns (SPEC.md 4.4). Step 1: the tone periods. Steps 1 to 6
; are between this label and ymxr_played, where the rig counts the cycles of
; the register columns.
ymxr_regs:
                .if     YMXR_ROWS
; Play writes the register block, whose words the advance has made. In a tune
; that syncs a voice or copies from frame, init writes a branch over the first
; instruction, to the steps of that tune (sync.S, copy.S).
                movea.l WS_ROWAT(a0),a1
ymxr_bwrite:    lea     BS_COUNT-BS_CODE(a1),a1
                move.w  (a1)+,d0                ; -6 times the words
                jmp     .end(pc,d0.w)
                .rept   14
                move.w  (a1)+,d1
                movep.w d1,(a2)
                .endr
.end:           bra.w   ymxr_played
; The steps, which the advance calls. a1 is the row and a2 the slot.
ymxr_bsteps:
                .endif
                .if     YMXR_CODED|YMXR_ROWS
; The register block of the slot at a2: a3 is the next word, and d3 is -6
; times the number of words. In a tune that syncs a voice, init writes a
; branch over the lea, to the register steps of the sync (sync.S,
; ymxr_syncinit).
                lea     BS_WORDS(a2),a3
                moveq   #0,d3
                .endif
                TONE    _0,_1,$0000,$0100
                TONE    _2,_3,$0200,$0300
                TONE    _4,_5,$0400,$0500
; Steps 2 and 3: the noise period and the envelope period. After R0 to R5,
; the register steps of the sync continue here (sync.S).
;
; The bytes of the envelope period do not have a set bit. One is written if it
; is not 0, or if its bit in the shape column is set, which means that 0 is
; the value. In most rows R11, R12 and the shape are all 0, and one test covers
; the three. The test of R11 comes first, because more rows set R11 than the
; other two. d2 is the shape from here to step 6.
;
; In a tune that never sets the three, init writes branches past steps 3 and 6
; (ymxr_envinit).
ymxr_noise:     WRITE   _6,$0600
                READ2   _13
                READ    _11
                bne.s   ymxr_envfine
                QREAD   _12
                or.b    d2,d1
                beq.s   ymxr_volumes            ; the row leaves all three
                moveq   #0,d1                   ; the value, if bit 6 is set
                btst    #6,d2
                beq.s   ymxr_envcoarse
ymxr_envfine:   move.w  #$0B00,d0
                move.b  d1,d0
                YMB     d0
ymxr_envcoarse: RESERVED _12,5,$0C00
; Step 4: the volumes.
ymxr_volumes:   WRITE   _8,$0800
                WRITE   _9,$0900
                WRITE   _10,$0A00
; Step 5: the mixer, with the port directions of the host.
                READ    _7
                bpl.s   ymxr_shape
ymxr_mixer:     move.w  #$0700|YM_PORTS,d0
                or.b    d1,d0
                YMB     d0
; Step 6: the shape, which was read into d2 above. If the row leaves this
; column 0, the set bit is 0 and the register keeps its value.
ymxr_shape:     tst.b   d2
                bpl.s   ymxr_stepped
                move.w  #$0D00,d1
                move.b  d2,d1
                YMB     d1
ymxr_stepped    equ     *
                .if     YMXR_ROWS
                move.w  d3,BS_COUNT(a2)
                rts
                .endif

; The row is written. Now the claim list is handled for this row (SPEC.md 3.6,
; 4.2), and then the next row is read. The next row is read after all writes
; of this call, so that its time does not delay a write to the chip.
;
; In the player without the ring, only a tune that plays once or has a claim
; list goes through ymxr_counted, which also counts the rows to the last one.
; For every other tune init writes the address of DTX advance at ymxr_call.
;
; Init and ymxr_clkey write the first instruction at ymxr_clsite. If the list
; has an entry left, it reads the number of rows left into d0. That is
; compared with the key of the entry, which is R minus its row. If there is no
; entry left, it is a branch past the comparison.
ymxr_played:
                .if     YMXR_CODED
; The entries of the claim list for this row (ymxr_clrun). The code of the
; frame performs them at play, after its other writes. Then the code of the
; frame ends.
                PIECE   claims_1
ymxr_clsite:    bra.w   ymxr_clpast
                cmp.l   WS_CLAIM+CL_KEY(a0),d0
                bne.w   ymxr_clpast
                bsr.w   ymxr_clrun
                ENDPIECE claims_1
ymxr_clpast:    move.w  #$4ED5,(a6)+            ; jmp (a5)
; The slot is complete. Its count is stored, and the write index moves past
; it, which makes it visible to play. Then the rows left are counted, and the
; next row is read. A tune that repeats and has no claim list does not need
; that count, and init writes a branch to ymxr_bnext over the subq (init.S).
                move.w  d3,BS_COUNT(a2)
ymxr_bwi2:      move.w  BS_NEXT(a2),($12345678).l
ymxr_bcount:    subq.l  #1,WS_ROWS(a0)
                bne.s   ymxr_bnext
                move.l  WS_R(a0),d0             ; the last row: the loop's
                sub.l   WS_RR(a0),d0            ; rows, or none
                move.l  d0,WS_ROWS(a0)
                beq.s   ymxr_bover              ; none: no row to read
ymxr_bnext:     lea     WS_STATE(a0),a6
ymxr_call:      jsr     ($12345678).l           ; the advance's address,
                                                ; resolved at init
ymxr_bread:     movea.l (sp)+,a6
ymxr_bsy2:      sf      ($12345678).l           ; busy
                moveq   #1,d0
                rts
; The tune has played its last row. The branch at ymxr_bhpl goes to the end of
; the tune from the next advance on.
ymxr_bover:     lea     ymxr_bhpl(pc),a1
                move.w  #BHPL_END,(a1)
                bra.s   ymxr_bread
; The two forms of the instruction at ymxr_bcount: the first word of the subq,
; and the branch past the count.
BCOUNT_ROWS     equ     $53A8                   ; subq.l #1,d16(a0)
BCOUNT_SKIP     equ     $6000+((ymxr_bnext-ymxr_bcount-2)&$FF)
; The two forms of the branch at ymxr_bhpl: to the model of the ticks, which
; init writes for a subtune with rows (buffer.S, ymxr_bring), and to the end
; of the tune.
BHPL_MODEL      equ     $6A00+((ymxr_bmodel-ymxr_bhpl-2)&$FF)
BHPL_END        equ     $6000+((ymxr_bend-ymxr_bhpl-2)&$FF)
; The branch that ymxr_bnset writes over ymxr_clpast, from the last
; instruction of the frame to the tests of the events near its start (#473,
; decision 1; buffer.S, ymxr_bnmove).
ymxr_bnbra:     dc.w    $6000,ymxr_bnmove-ymxr_clpast-2
                .if     (ymxr_clpast-ymxr_bnmove)>32766
                .error  "ymxr_bnmove is past a bra.w from ymxr_clpast"
                .endif
                .else
                lea     WS_STATE(a0),a6         ; the state block, for DTX
ymxr_call:      jmp     ($12345678).l           ; advance (DTX, abi.md 2)
ymxr_counted:
                PIECE   claims_1
ymxr_clsite:    bra.w   ymxr_clpast
                cmp.l   WS_CLAIM+CL_KEY(a0),d0
                bne.w   ymxr_clpast
                bsr.w   ymxr_clrun
                ENDPIECE claims_1
ymxr_clpast:    subq.l  #1,WS_ROWS(a0)
                bne.s   ymxr_next
                move.l  WS_R(a0),d0             ; the last row: the loop's
                sub.l   WS_RR(a0),d0            ; rows, or none
                move.l  d0,WS_ROWS(a0)
                bne.s   ymxr_next
                rts                             ; none: no row to read
ymxr_next:      jmp     ($12345678).l           ; DTX advance
                .endif

; ymxr_clrun: performs the entries of the claim list for this row (SPEC.md
; 3.6, 4.2). a0 is the workspace. It performs each entry in the order of the
; list through ymxr_clto. Then it reads the key of the next entry
; (ymxr_clkey), and sets every select mask for the new claims. d0 to d3 and a1
; to a3 are clobbered.
                PIECE   claims_4
                .if     YMXR_CODED
; In the buffered player this runs in advance, after the register steps. It
; appends a call of ymxr_bregs (buffer.S) to the code of the frame, which
; writes the register block first. Then it appends a call of ymxr_bclaim for
; each entry, which performs it at play. It also notes which timers are
; claimed after this frame, for the select masks. A restore stops the effect in
; the model, as a row with a stop does, and drops its pending start. d3, a2 and
; a6 are kept; d0 to d2, a1 and a3 are clobbered.
ymxr_clrun:     movem.l d3/a2,-(sp)             ; the count and the slot
                move.l  #$4EAC0000+((ymxr_bregs-ymxr_bbase)&$FFFF),(a6)+ ; jsr (d16,a4)
                movea.l WS_CLAIM+CL_PLACE(a0),a1
ymxr_clentry:   moveq   #0,d1
                move.b  5(a1),d1                ; 0 a claim, 1 a restore,
                add.b   d1,d1                   ; four entries on
                add.b   d1,d1
                add.b   4(a1),d1                ; and the effect
                move.w  #$7200,d0               ; moveq #d1,d1
                move.b  d1,d0
                move.w  d0,(a6)+
                move.l  #$4EAC0000+((ymxr_bclaim-ymxr_bbase)&$FFFF),(a6)+ ; jsr (d16,a4)
                bclr    #2,d1
                bne.s   .restore
                bset    d1,WS_BUF+BF_CLAIMS(a0)
                move.w  d1,d0                   ; a claim stops the timer:
                mulu    #FX_SIZE,d0             ; the effect's select 0
                .if     YMXR_MAP
                lea     WS_FX(a0),a3            ; (sync.S, SBUSY), and ends
                adda.w  d0,a3                   ; the list of recuts with the
                cmp.b   #MARK_RECUTS,FX_MARK(a3)    ; running cut the list
                bne.s   .clear                  ; resolves, as at a stop
                bsr.w   ymxr_bstop              ; (buffer.S, ymxr_bstop)
.clear:         clr.b   FX_SELECT(a3)
                .else
                lea     WS_FX+FX_SELECT(a0),a3  ; (sync.S, SBUSY)
                clr.b   (a3,d0.w)
                .endif
                bra.s   ymxr_clback
.restore:       bclr    d1,WS_BUF+BF_CLAIMS(a0)
                move.w  d1,d0
                mulu    #FX_SIZE,d0
                lea     WS_FX(a0),a3
                adda.w  d0,a3                   ; the record of the effect
                .if     YMXR_DEFER
                move.b  FX_PENDING(a3),d0
                beq.s   .none
                cmp.b   #$80,d0                 ; a start of this row. If the
                bne.s   .drop                   ; arming did not find an
                tst.b   FX_AOK(a3)              ; anchor, the timer is not
                bne.s   .drop                   ; followed after the drop
                move.b  #$FE,FX_PENDING(a3)     ; (buffer.S, ymxr_mpf)
.drop:          movem.l d4-d5/a5,-(sp)
                move.w  d1,d4                   ; the effect
                moveq   #1,d5                   ; dropped (effect.S, _drop)
                bsr.w   ymxr_pstop
                movem.l (sp)+,d4-d5/a5
                bra.s   .select
.none:
                .endif
                move.b  FX_MARK(a3),d0          ; as ETSTOP (emits.S)
                beq.s   .select
                cmp.b   #MARK_STOP,d0
                beq.s   .select
                .if     YMXR_DEFER
                .if     YMXR_MAP                ; if this row starts it and
                cmp.b   #MARK_RECUTS,d0         ; resets the timer and the
                bne.s   .stop                   ; place, it is still at its
                moveq   #-1,d0                  ; first row. The model then
                move.w  WS_LEFT+2(a0),d0        ; stops it as a source that
                add.l   WS_NEXT(a0),d0          ; repeats (emits.S, ETAKES
                addq.l  #1,d0                   ; and EMARK)
                cmp.l   FX_FSTART(a3),d0
                beq.s   .first
                moveq   #MARK_RECUTS,d0
                bra.s   .stop
.first:
                .else
                tst.b   d0                      ; if this row starts it and
                bpl.s   .stop                   ; resets the timer and the
                .endif                          ; place, as with the lookup
                moveq   #MARK_LOOP,d0
.stop:
                .endif
                bsr.w   ymxr_mtstop
.select:        clr.b   FX_SELECT(a3)
ymxr_clback:    addq.l  #CL_ENTRY,a1
                cmpa.l  WS_CLAIM+CL_END(a0),a1
                beq.s   .key
                move.l  WS_R(a0),d0
                sub.l   (a1),d0
                cmp.l   WS_ROWS(a0),d0
                beq.w   ymxr_clentry
.key:           bsr.w   ymxr_clkey
                bsr.w   ymxr_clmasks
ymxr_clmasked:  movem.l (sp)+,d3/a2
                rts
                .else
ymxr_clrun:     move.l  a6,-(sp)
                movea.l a0,a6
                movea.l WS_CLAIM+CL_PLACE(a6),a1
ymxr_clentry:   moveq   #0,d1
                move.b  5(a1),d1                ; 0 a claim, 1 a restore,
                add.b   d1,d1                   ; four entries on
                add.b   d1,d1
                add.b   4(a1),d1                ; and the effect
                add.w   d1,d1
                lea     ymxr_clto(pc),a3
                move.w  (a3,d1.w),d1
                jsr     (a3,d1.w)
ymxr_clback:    addq.l  #CL_ENTRY,a1
                cmpa.l  WS_CLAIM+CL_END(a6),a1
                beq.s   .key
                move.l  WS_R(a6),d0
                sub.l   (a1),d0
                cmp.l   WS_ROWS(a6),d0
                beq.s   ymxr_clentry
.key:           movea.l a6,a0
                bsr.w   ymxr_clkey
                bsr.w   ymxr_clmasks
ymxr_clmasked:  movea.l (sp)+,a6
                rts
                .endif
; The routine for a claim of each effect, and then for a restore of each
; effect.
ymxr_clto:      dc.w    ymxr_claim0-ymxr_clto,ymxr_claim1-ymxr_clto
                dc.w    ymxr_claim2-ymxr_clto,ymxr_claim3-ymxr_clto
                dc.w    ymxr_restore0-ymxr_clto,ymxr_restore1-ymxr_clto
                dc.w    ymxr_restore2-ymxr_clto,ymxr_restore3-ymxr_clto
                ENDPIECE claims_4

; ymxr_clkey: makes the entry at a1 the next one of the claim list (SPEC.md
; 3.6). a0 is the workspace. It stores the key of the entry, R minus its row,
; and writes the first instruction of the comparison at ymxr_clsite: move.l
; WS_ROWS(a0),d0.
;
; At the end of the list, the next entry is the first one with a row at RR or
; later, which the loop performs again. Its key is higher than the number of
; rows left in this pass, so it can only match in the loop. If the list has no
; such entry, a branch past the comparison is written instead. d0, a2 and a3
; are clobbered.
                PIECE   claims_3
ymxr_clkey:     cmpa.l  WS_CLAIM+CL_END(a0),a1
                bne.s   .place
                movea.l WS_CLAIM+CL_WRAP(a0),a1
.place:         move.l  a1,WS_CLAIM+CL_PLACE(a0)
                lea     ymxr_clsite(pc),a2
                cmpa.l  WS_CLAIM+CL_END(a0),a1
                beq.s   .past
                move.l  WS_R(a0),d0
                sub.l   (a1),d0
                move.l  d0,WS_CLAIM+CL_KEY(a0)
                move.l  #$20280000+WS_ROWS,(a2)
                rts
.past:          lea     ymxr_clpast(pc),a3
                suba.l  a2,a3
                subq.l  #2,a3
                move.w  a3,2(a2)
                move.w  #$6000,(a2)             ; bra.w
                rts
                ENDPIECE claims_3

; The claim (ticks.S, KEEP) and the restore (ticks.S, RESTORE) of each effect.
; a0 and a6 are the workspace. Each is a piece of the block for the claims of
; that effect. A restore drops a deferred start that has not happened yet, as a
; row with a stop does (SPEC.md 4.8). The buffered player reads the installer
; before the interrupts are masked (ticks.S, UNHOOKP). d0 to d3 and a3 are
; clobbered.
                PIECE   claim0_1
ymxr_claim0:    KEEP    0,$FFFFFA19,$F0,$134,$FFFFFA07,5,ymxr_tick0
                rts
                ENDPIECE claim0_1
                PIECE   claim1_1
ymxr_claim1:    KEEP    1,$FFFFFA1D,$F0,$110,$FFFFFA09,4,ymxr_tick1
                rts
                ENDPIECE claim1_1
                PIECE   claim2_1
ymxr_claim2:    KEEP    2,$FFFFFA1B,$F0,$120,$FFFFFA07,0,ymxr_tick2
                rts
                ENDPIECE claim2_1
                PIECE   claim3_1
ymxr_claim3:    KEEP    3,$FFFFFA1D,$0F,$114,$FFFFFA09,5,ymxr_tick3
                rts
                ENDPIECE claim3_1
                PIECE   claim0_2
ymxr_restore0:  UNHOOKP 0
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                RESTORE 0,$FFFFFA19,$F0,$134,$FFFFFA07,5,$FFFFFA1F
                UNHOOKW 0
                move.w  (sp)+,sr
                UNHOOKR 0
                rts
                ENDPIECE claim0_2
                PIECE   claim1_2
ymxr_restore1:  UNHOOKP 1
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                RESTORE 1,$FFFFFA1D,$F0,$110,$FFFFFA09,4,$FFFFFA25
                UNHOOKW 1
                move.w  (sp)+,sr
                UNHOOKR 1
                rts
                ENDPIECE claim1_2
                PIECE   claim2_2
ymxr_restore2:  UNHOOKP 2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                RESTORE 2,$FFFFFA1B,$F0,$120,$FFFFFA07,0,$FFFFFA21
                UNHOOKW 2
                move.w  (sp)+,sr
                UNHOOKR 2
                rts
                ENDPIECE claim2_2
                PIECE   claim3_2
ymxr_restore3:  UNHOOKP 3
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                RESTORE 3,$FFFFFA1D,$0F,$114,$FFFFFA09,5,$FFFFFA23
                UNHOOKW 3
                move.w  (sp)+,sr
                UNHOOKR 3
                rts
                ENDPIECE claim3_2

; ymxr_clmasks: sets the select masks with which a frame reads the timers. If
; the player has the timer, its mask selects the bits of the prescaler. If the
; host has it, the mask is 0, so that a running timer of the host reads as
; stopped. a0 is the workspace; d0, d1 and a3 are clobbered.
;
; It also marks the frame, so that the frame reads the records of the effects
; again (ymxr_cregs). A register whose timer was restored is then written by
; the rows.
;
; There are three sets of masks, each in a block that is linked only if a tune
; needs it:
;
; - in the table of the timers: block claims
; - in the tests of the sync: block claimsync, for a tune with a claim list
;   that syncs a voice
; - in the tests of the sync with copy from frame, in a core with the lookup:
;   block claimcopysync, for such a tune that also copies from frame
                PIECE   claims_5
ymxr_clmasks:   st      WS_CDIRTY(a0)
                .if     YMXR_CODED
                move.b  WS_BUF+BF_CLAIMS(a0),d0
                .else
                move.b  WS_CLAIM+CL_CLAIMS(a0),d0
                .endif
                lea     ymxr_timers+6(pc),a3
                SELMASK 0,$07,0
                SELMASK 1,$07,8
                SELMASK 2,$07,16
                SELMASK 3,$70,24
                ENDPIECE claims_5
                PIECE   claimsync_1
                SELBUSY 0,$07,ymxr_sbusy_0
                SELBUSY 1,$07,ymxr_sbusy_1
                SELBUSY 2,$07,ymxr_sbusy_2
                .if     YMXR_CODED
                SELBUSY 3,$07,ymxr_sbusy_3      ; the select as the row sets it
                .else
                SELBUSY 3,$70,ymxr_sbusy_3
                .endif
                ENDPIECE claimsync_1
                .if     YMXR_MAP
                PIECE   claimcopysync_1
                SELBUSY 0,$07,ymxr_tbusy_0
                SELBUSY 1,$07,ymxr_tbusy_1
                SELBUSY 2,$07,ymxr_tbusy_2
                .if     YMXR_CODED
                SELBUSY 3,$07,ymxr_tbusy_3
                .else
                SELBUSY 3,$70,ymxr_tbusy_3
                .endif
                ENDPIECE claimcopysync_1
                .endif
                PIECE   claims_6
                rts
                ENDPIECE claims_6

                .if     YMXR_MAP
                PIECE   copy_3
; ymxr_cbit: d5 is the address of a column. If that is one of the frame
; values, its register number is read from the byte after the value, and that
; bit of d3 is set. a6 is the first frame value.
ymxr_cbit:      sub.l   a6,d5
                cmp.l   #13*FV_STRIDE,d5
                bhi.s   .out
                move.b  1(a6,d5.w),d5
                bset    d5,d3
.out:           rts

; The register steps of a frame in a tune that copies from frame (SPEC.md
; 3.1.7, 4.4). Init writes a branch to here over the first instruction of
; ymxr_regs, only for such a tune.
;
; First, d3 gets a bit for each register that the ticks of copy from frame
; write. For each effect with a running timer, this looks at the columns of its
; handler. If a column is a frame value, it sets the bit of that register. If a
; tick has already performed a deferred start, the values are in the mirror of
; the record (4.8), and the word at the hook selects the one to use
; (deferred.S, ymxr_pend).
;
; Then the registers are written. For each register that the row sets, the
; byte is masked to the width of the register and stored as the frame value.
; If the bit in d3 is 0, the frame writes it to the chip. If it is 1, the
; frame writes it into the handler that writes the register (columns.S, CPUT).
;
; The buffered player differs in these points:
;
; - It reads the select from the record of the effect, with the select mask of
;   the claims (sync.S, SBUSY).
; - Its handler for a sync target has the shape SHAPE_SYNCED (buffer.S,
;   ymxr_bshapes), which counts as two columns.
; - The bits are in the high word of d3, and the low word has the count of the
;   register block.
; - The frame values are in ymxr_afv, at a4, and each one is also appended to
;   the code of the frame (columns.S, KFV).
; - While a start is deferred, it reads the record and the select of the
;   running timer (FX_ASEL). In the frame of the switch, the model replaces
;   the record by that of the deferred start, and sets WS_CDIRTY (deferred.S,
;   ymxr_take).
ymxr_cregs:     move.l  a6,-(sp)
                lea     ymxr_fv(pc),a6
; These registers only change when a row sets a column of an effect, which
; marks the frame (copy.S, ymxr_csome), when the claim list has an entry for
; the row, which marks it too (ymxr_clmasks), or when a tick performs a
; deferred start (4.8). The records are therefore read again only in a marked
; frame, or while a start is deferred. In every other frame, d3 is the mask
; from the last time.
                tst.b   WS_CDIRTY(a0)
                bne.s   ymxr_cread
                .if     YMXR_DEFER&(YMXR_CODED=0)
                tst.b   WS_FX+FX_PENDING(a0)
                bne.s   ymxr_cread
                tst.b   WS_FX+FX_SIZE+FX_PENDING(a0)
                bne.s   ymxr_cread
                tst.b   WS_FX+FX_SIZE+FX_SIZE+FX_PENDING(a0)
                bne.s   ymxr_cread
                tst.b   WS_FX+FX_SIZE+FX_SIZE+FX_SIZE+FX_PENDING(a0)
                bne.s   ymxr_cread
                .endif
                move.w  ymxr_cmask-ymxr_fv(a6),d3
                bra.w   ymxr_csteps
                .if     YMXR_CODED
; The number of columns less 1 for each FX_SHAPE, from 0 to SHAPE_PITCH, and
; -1 for a source of one row and a pitch source.
ymxr_ccols:     dc.b    0,-1,1,2,0,1,2,0,1,2,1,-1
                .if     (SHAPE_SYNCED<>10)|(SHAPE_PITCH<>11)
                .error  "ymxr_ccols ends at SHAPE_PITCH"
                .endif
                .endif
                .if     YMXR_CODED
; A record with a list of cut changes, which the model has to resolve first
; (buffer.S), and one with a deferred start, for which the select is that of
; the running timer.
ymxr_cres:      bsr.w   ymxr_bres
                bra.s   .sel
                .if     YMXR_DEFER
.pend:          cmp.b   #MARK_RECUTS,d5
                bne.s   .asel
                bsr.w   ymxr_bres
.asel:          tst.b   FX_ASEL(a4)
                beq.s   .next
                tst.b   6(a5)
                bne.s   .rec
                bra.s   .next
                .endif
ymxr_cread      equ     *
                .else
ymxr_cread:
                .endif
                sf      WS_CDIRTY(a0)
                moveq   #0,d3
                lea     WS_FX+FX_SIZE+FX_SIZE+FX_SIZE(a0),a4    ; effect 3's
                lea     ymxr_timers+8+8+8(pc),a5                ; record, timer
                moveq   #3,d4
.fx:            btst    d4,WS_EFFECTS(a0)
                beq.s   .next
                .if     YMXR_CODED
                movea.l a4,a3
                .if     YMXR_DEFER
                move.w  FX_PENDING(a4),d5       ; and FX_MARK, the low byte
                cmp.w   #$100,d5
                bcc.s   .pend
                cmp.b   #MARK_RECUTS,d5
                .else
                cmp.b   #MARK_RECUTS,FX_MARK(a4)
                .endif
                beq.s   ymxr_cres
.sel:           tst.b   FX_SELECT(a4)           ; the select, 0 where stopped
                beq.s   .next
                tst.b   6(a5)                   ; the mask, 0 where the timer
                beq.s   .next                   ; is unclaimed
                .else
                movea.w 2(a5),a3                ; the timer's control register
                move.b  (a3),d5
                and.b   6(a5),d5                ; its select, 0 where stopped
                beq.s   .next
                movea.l a4,a3
                .endif
                .if     YMXR_DEFER&(YMXR_CODED=0)
                tst.b   FX_PENDING(a4)
                beq.s   .rec
ymxr_cpend      equ     *                       ; init: bra.w ymxr_cwait
                movea.l FX_HOOK(a4),a3          ; the word that the hook
                move.w  FX_HOOKW(a4),d5         ; replaced, back in its place
                cmp.w   (a3),d5                 ; after the switch
                movea.l a4,a3
                bne.s   .rec
                lea     ARMOFF(a4),a3           ; the start a tick performed
                .endif
.rec:
                .if     YMXR_DEFER&(YMXR_CODED=0)
ymxr_crec       equ     *
                .endif
                .if     YMXR_CODED
                moveq   #0,d5                   ; the handler's columns less
                move.b  FX_SHAPE(a3),d5         ; 1, below 0 for a square and
                bmi.s   .next                   ; a source of one row, which
                move.b  ymxr_ccols(pc,d5.w),d5  ; are never copy from frame
                beq.s   .one
                bmi.s   .next
                subq.b  #1,d5
                beq.s   .two
                .else
                move.b  FX_SHAPE(a3),d5         ; the handler's columns: 0, 4
                beq.s   .one                    ; and 7 one, 2, 5 and 8 two, 3,
                cmp.b   #4,d5                   ; 6 and 9 three, the counted
                beq.s   .one                    ; ones under a cut among them;
                cmp.b   #7,d5                   ; a square and a source of one
                beq.s   .one                    ; row are never copy from frame
                cmp.b   #2,d5
                beq.s   .two
                cmp.b   #5,d5
                beq.s   .two
                cmp.b   #8,d5
                beq.s   .two
                cmp.b   #3,d5
                beq.s   .three
                cmp.b   #6,d5
                beq.s   .three
                cmp.b   #9,d5
                bne.s   .next
                .endif
.three:         move.l  FX_FIRST3(a3),d5
                bsr.w   ymxr_cbit
.two:           move.l  FX_FIRST2(a3),d5
                bsr.w   ymxr_cbit
.one:           move.l  FX_FIRST(a3),d5
                bsr.w   ymxr_cbit
.next:          lea     -FX_SIZE(a4),a4
                subq.l  #8,a5
                dbra    d4,.fx
                .if     YMXR_DEFER
                .if     YMXR_CODED
ymxr_cdsite0    equ     *                       ; init: bsr.w ymxr_cdmarks
                .else
ymxr_cfin       equ     *                       ; ymxr_cvtest: bra.w
                .endif
                .endif
                move.w  d3,ymxr_cmask-ymxr_fv(a6)
                move.b  #$8F,ymxr_xnew-ymxr_fv(a6)  ; the effects to test
ymxr_csteps:
                .if     YMXR_CODED
                movea.l (sp)+,a6
                swap    d3
                clr.w   d3                      ; the block's count
                lea     BS_WORDS(a2),a3         ; the register block
                lea     ymxr_afv(pc),a4         ; the frame values
                .else
                movea.l a6,a3                   ; the frame values
                movea.l (sp)+,a6
                .endif
                KTONE   _0,_1,$0000,$0100,0,1
                KTONE   _2,_3,$0200,$0300,2,3
                KTONE   _4,_5,$0400,$0500,4,5
ymxr_cnoise:    KWRITE  _6,$0600,6,$1F
                KREAD2  _13
                KRESERVED _11,6,$0B00,11
                KRESERVED _12,5,$0C00,12
                KWRITE  _8,$0800,8,$1F
                KWRITE  _9,$0900,9,$1F
                KWRITE  _10,$0A00,10,$1F
                KREAD   _7
                bpl.s   .no7
                or.b    #YM_PORTS,d1
                KFV     7,d1
                KBIT    7
                beq.s   .ch7
                CPUT    7,d1
                bra.s   .no7
.ch7:           move.w  #$0700,d0
                move.b  d1,d0
                YMW     d0
.no7:           tst.b   d2
                bpl.s   .played
                move.b  d2,d0
                and.b   #$0F,d0
                KFV     13,d0
                KBIT    13
                beq.s   .ch13
                CPUT    13,d0
                bra.s   .played
.ch13:          move.w  #$0D00,d1
                move.b  d2,d1
                YMW     d1
                .if     YMXR_CODED
.played:
                .if     YMXR_DEFER
ymxr_cdsite1    equ     *                       ; init: bsr.w ymxr_cdcall
                .endif
                bsr.w   ymxr_bcxon              ; the handlers of copy from
                .else                           ; frame, after the frame values
.played:        bsr.w   ymxr_cxon
                .endif
                bra.w   ymxr_played

; ymxr_copysites: patches the reads for copy from frame. Init calls it for
; every subtune, so that each finds the same code, even after another one. a0
; is the payload of the table, d3 is the stride, a4 ymxr_frame, and a6 the
; workspace. Every register is kept.
;
; It patches the reads in ymxr_cregs in the same way as those of the frame
; (ymxr_col). It also copies the read at the head of each effect, for a row
; that sets its columns, to the stub of that effect in ymxr_csome (copy.S). In
; a tune that copies from frame, it then writes a branch to ymxr_cregs over
; the first instruction of ymxr_regs, and a bsr.w to the stub over each read
; that it copied. For the next subtune, ymxr_copyinit and ymxr_col write the
; original instructions back, when init patches the reads of the frame.
ymxr_copysites: movem.l d0-d4/a1/a3/a5,-(sp)
                lea     ymxr_kreads(pc),a3
                moveq   #0,d1
                moveq   #14-1,d2
.site:          move.w  (a3)+,d4
                move.w  d1,d0
                bsr     ymxr_col
                addq.w  #1,d1
                dbra    d2,.site
; Each effect that the link kept, beginning with effect 3, as in ymxr_overs.
; In the buffered player the stub is in buffer.S, ymxr_bcsome.
                lea     ymxr_overs(pc),a3
                .if     YMXR_CODED
                lea     ymxr_bcsome(pc),a5
                .else
                lea     ymxr_csome(pc),a5
                .endif
                moveq   #3,d2
.some:          move.w  (a3)+,d4
                btst    d2,ymxr_k_effect+1(pc)
                beq.s   .snext
                lea     (a4,d4.w),a1
                lea     SOME_AT(a1),a1          ; the read
                .if     YMXR_CODED
                move.l  (a1),BCSOME_READ(a5)
                .else
                move.l  (a1),CSOME_READ(a5)     ; the stub's read, its last
                .endif
                btst    #7,WS_EFFECTS(a6)       ; copy from frame (3.1.7)
                beq.s   .snext
                move.w  #$6100,(a1)+            ; bsr.w
                move.l  a5,d0
                sub.l   a1,d0
                move.w  d0,(a1)
                .if     YMXR_CODED
.snext:         lea     BCSOME_SIZE(a5),a5
                .else
.snext:         lea     CSOME_SIZE(a5),a5
                .endif
                dbra    d2,.some
                btst    #7,WS_EFFECTS(a6)
                beq.s   .done
                lea     ymxr_regs(pc),a1
                move.w  #$6000,(a1)+            ; bra.w
                lea     ymxr_cregs(pc),a3
                move.l  a3,d0
                sub.l   a1,d0
                move.w  d0,(a1)
                st      WS_CDIRTY(a6)           ; the first frame reads the
.done:          movem.l (sp)+,d0-d4/a1/a3/a5    ; records
                rts

; The reads in ymxr_cregs, one for each register in column order, like
; ymxr_reads for the frame.
ymxr_kreads:    dc.w    k_0-ymxr_frame+2,k_1-ymxr_frame+2,k_2-ymxr_frame+2
                dc.w    k_3-ymxr_frame+2,k_4-ymxr_frame+2,k_5-ymxr_frame+2
                dc.w    k_6-ymxr_frame+2,k_7-ymxr_frame+2,k_8-ymxr_frame+2
                dc.w    k_9-ymxr_frame+2,k_10-ymxr_frame+2,k_11-ymxr_frame+2
                dc.w    k_12-ymxr_frame+2,k_13-ymxr_frame+2
                ENDPIECE copy_3
                .endif

; ymxr_envinit: aims the branches past the steps of the envelope in a tune that
; never sets R11, R12 or R13. Init calls it for every subtune, after it has
; written the reads of the frame. In such a tune the three columns are the
; constant 0, so that their reads are now moves of it.
;
; The four places, with the code of any other tune:
;
; - The branch of a row that leaves R6 goes to the volumes, and otherwise to
;   the read of the shape.
; - That read becomes a moveq and a branch to the volumes, for a row that sets
;   R6. The moveq is there because ymxr_col reads it as a move into d2, and so
;   writes the read back for the next subtune.
; - The branch of a row that leaves R7 goes to ymxr_played, and otherwise to
;   the test of the shape.
; - That test becomes a branch to ymxr_played, for a row that sets R7.
;
; The distances from ymxr_noise to ymxr_played are bytes here. A piece between
; the two labels is therefore not possible (doc/LINKER.md).
;
; d0 to d2, d4 and a5 are clobbered.
ENV_NOISE       equ     ymxr_noise+4            ; the branch of column 6
ymxr_envinit:   lea     c_13(pc),a5
                moveq   #c_13-ENV_NOISE-2,d1
                moveq   #ymxr_shape-ymxr_mixer,d2
                move.w  #$4A02,d4               ; tst.b d2
                move.l  c_11-c_13(a5),d0
                or.l    c_12-c_13(a5),d0
                or.l    (a5),d0
                cmp.l   #$123C0000|$143C0000,d0 ; move.b #0,d1 and d2
                bne.s   .aim
                move.l  #$74006000+ymxr_volumes-c_13-4,(a5) ; moveq, bra.s
                moveq   #ymxr_volumes-ENV_NOISE-2,d1
                moveq   #ymxr_stepped-ymxr_mixer,d2
                move.w  #$6000+ymxr_stepped-ymxr_shape-2,d4  ; bra.s
.aim:           move.b  d1,ENV_NOISE+1-c_13(a5)
                move.b  d2,ymxr_mixer-1-c_13(a5)
                move.w  d4,ymxr_shape-c_13(a5)
                rts

; Where the displacement of each read is, one for each column in column order.
ymxr_reads:
                dc.w    c_0-ymxr_frame+2,c_1-ymxr_frame+2,c_2-ymxr_frame+2
                dc.w    c_3-ymxr_frame+2,c_4-ymxr_frame+2,c_5-ymxr_frame+2
                dc.w    c_6-ymxr_frame+2,c_7-ymxr_frame+2,c_8-ymxr_frame+2
                dc.w    c_9-ymxr_frame+2,c_10-ymxr_frame+2,c_11-ymxr_frame+2
                dc.w    c_12-ymxr_frame+2,c_13-ymxr_frame+2,c_14-ymxr_frame+2
                dc.w    c_15-ymxr_frame+2,c_16-ymxr_frame+2,c_17-ymxr_frame+2
                dc.w    c_18-ymxr_frame+2,c_19-ymxr_frame+2,c_20-ymxr_frame+2
                dc.w    c_21-ymxr_frame+2,c_22-ymxr_frame+2,c_23-ymxr_frame+2
                dc.w    c_24-ymxr_frame+2,c_25-ymxr_frame+2,c_26-ymxr_frame+2
                dc.w    c_27-ymxr_frame+2,c_28-ymxr_frame+2,c_29-ymxr_frame+2

; The heads of the four effects, beginning with effect 3, as offsets into the
; frame. This table and the next are in the block of the effects, since the
; loop of init over the heads reads them.
                PIECE   effects_7
ymxr_overs:
                dc.w    ymxr_tick3_over-ymxr_frame,ymxr_tick2_over-ymxr_frame
                dc.w    ymxr_tick1_over-ymxr_frame,ymxr_tick0_over-ymxr_frame

; For each effect, in the same order: where its place is reset, and the
; distance from the end of its head to each optional part of its code. These
; parts are the start of a source of one row, the cut, the remap, the deferred
; start and the rest (RES_ in start.S). Init reads the two tables side by
; side, and skips an effect that was not linked.
ymxr_resets:    dc.w    ymxr_tick3_reset-ymxr_frame+1
                dc.w    ymxr_p_one3_3-ymxr_e_effect3_1
                .if     YMXR_MAP
                dc.w    ymxr_p_cut3_1-ymxr_e_effect3_1
                dc.w    ymxr_p_map3_1-ymxr_e_effect3_1
                .endif
                .if     YMXR_DEFER
                dc.w    ymxr_p_defer3_1-ymxr_e_effect3_1
                .endif
                dc.w    ymxr_p_effect3_5-ymxr_e_effect3_1
                dc.w    ymxr_tick2_reset-ymxr_frame+1
                dc.w    ymxr_p_one2_3-ymxr_e_effect2_1
                .if     YMXR_MAP
                dc.w    ymxr_p_cut2_1-ymxr_e_effect2_1
                dc.w    ymxr_p_map2_1-ymxr_e_effect2_1
                .endif
                .if     YMXR_DEFER
                dc.w    ymxr_p_defer2_1-ymxr_e_effect2_1
                .endif
                dc.w    ymxr_p_effect2_5-ymxr_e_effect2_1
                dc.w    ymxr_tick1_reset-ymxr_frame+1
                dc.w    ymxr_p_one1_3-ymxr_e_effect1_1
                .if     YMXR_MAP
                dc.w    ymxr_p_cut1_1-ymxr_e_effect1_1
                dc.w    ymxr_p_map1_1-ymxr_e_effect1_1
                .endif
                .if     YMXR_DEFER
                dc.w    ymxr_p_defer1_1-ymxr_e_effect1_1
                .endif
                dc.w    ymxr_p_effect1_5-ymxr_e_effect1_1
                dc.w    ymxr_tick0_reset-ymxr_frame+1
                dc.w    ymxr_p_one0_3-ymxr_e_effect0_1
                .if     YMXR_MAP
                dc.w    ymxr_p_cut0_1-ymxr_e_effect0_1
                dc.w    ymxr_p_map0_1-ymxr_e_effect0_1
                .endif
                .if     YMXR_DEFER
                dc.w    ymxr_p_defer0_1-ymxr_e_effect0_1
                .endif
                dc.w    ymxr_p_effect0_5-ymxr_e_effect0_1
                .if     HEADS

; The shorter heads of an effect (tables.S, ymxr_k_target). In the tunes of the
; link, each row that sets the target or the cut of such an effect also sets
; its source, so the test of the source finds that row. Init copies one of the
; three over the first HEAD_SIZE bytes of the head, and the write of a count
; comes after it. Then init writes its branch to _done and its reads.
;
; The bytes before each head have the places of these. Init reads them from the
; last to the first: the offset of the displacement of the branch, then for
; each read its column on effect 0 and the offset of its operand, and then a 0.
;
; The first one tests the source, the control column and the mapping together,
; and then the count:
                dc.b    0,12+HEAD_MORE,17
                .if     YMXR_MAP
                dc.b    10,30
                .endif
                dc.b    6,16,2,15,16+HEAD_MORE
ymxr_head2:     move.b  $7FFF(a1),d1
                or.b    $7FFF(a1),d1
                .if     YMXR_MAP
                or.b    $7FFF(a1),d1
                .endif
                dc.b    $6B,SOME_AT-10-HEAD_MORE        ; bmi.s _some
                move.b  $7FFF(a1),d1
                dc.w    $6700,0                 ; beq.w _done
                nop
                nop
; This one tests the source and then the count. Each row that sets the control
; column also sets one of the two:
                dc.b    0,16,16,8,17,2,15,12
ymxr_head1:     move.b  $7FFF(a1),d1
                dc.b    $6B,SOME_AT-6           ; bmi.s _some
                move.b  $7FFF(a1),d1
                dc.w    $6700,0                 ; beq.w _done
                move.b  $7FFF(a1),d2
                dc.w    $6B00,SOME_AT-20        ; bmi.w _some
                .if     YMXR_MAP
                nop
                nop
                .endif
; This one tests the source alone, for rows that set the other columns only
; together with it. Init also copies what comes after the bra.s, which does not
; run:
                dc.b    0,2,15,6
ymxr_head0:     move.b  $7FFF(a1),d1
                dc.w    $6A00,0                 ; bpl.w _done
                dc.b    $60,SOME_AT-10          ; bra.s _some
                .endif
                ENDPIECE effects_7

; The other reads, each with its column and the part of the code in which it
; is. The high byte is 0 if it is in the basic code of the effect.
SITE_MAP        equ     $0100
SITE_DEFER      equ     $0200
SITE_CUT        equ     $0400
ymxr_sites:
                dc.w    q_1-ymxr_frame+2,1,q_3-ymxr_frame+2,3
                dc.w    q_5-ymxr_frame+2,5,q_12-ymxr_frame+2,12
                dc.w    q_14-ymxr_frame+2,14,q_15-ymxr_frame+2,15
                dc.w    q_16-ymxr_frame+2,16,q_17-ymxr_frame+2,17
                dc.w    q_18-ymxr_frame+2,18,q_19-ymxr_frame+2,19
                dc.w    q_20-ymxr_frame+2,20,q_21-ymxr_frame+2,21
                dc.w    q_22-ymxr_frame+2,22,q_23-ymxr_frame+2,23
                dc.w    q_24-ymxr_frame+2,24,q_25-ymxr_frame+2,25
                dc.w    q_26-ymxr_frame+2,26,q_27-ymxr_frame+2,27
                dc.w    q_28-ymxr_frame+2,28,q_29-ymxr_frame+2,29
                .if     YMXR_MAP
                dc.w    q_30-ymxr_frame+2,30,q_31-ymxr_frame+2,31
                dc.w    q_32-ymxr_frame+2,32,q_33-ymxr_frame+2,33
                dc.w    c_30-ymxr_frame+2,SITE_MAP+30,c_31-ymxr_frame+2,SITE_MAP+31
                dc.w    c_32-ymxr_frame+2,SITE_MAP+32,c_33-ymxr_frame+2,SITE_MAP+33
                dc.w    m_30-ymxr_frame+2,SITE_MAP+30,m_31-ymxr_frame+2,SITE_MAP+31
                dc.w    m_32-ymxr_frame+2,SITE_MAP+32,m_33-ymxr_frame+2,SITE_MAP+33
                dc.w    r_30-ymxr_frame+2,SITE_CUT+30,r_31-ymxr_frame+2,SITE_CUT+31
                dc.w    r_32-ymxr_frame+2,SITE_CUT+32,r_33-ymxr_frame+2,SITE_CUT+33
                dc.w    q_34-ymxr_frame+2,34,q_35-ymxr_frame+2,35
                dc.w    q_36-ymxr_frame+2,36,q_37-ymxr_frame+2,37
                dc.w    c_34-ymxr_frame+2,SITE_CUT+34,c_35-ymxr_frame+2,SITE_CUT+35
                dc.w    c_36-ymxr_frame+2,SITE_CUT+36,c_37-ymxr_frame+2,SITE_CUT+37
                dc.w    m_34-ymxr_frame+2,SITE_CUT+34,m_35-ymxr_frame+2,SITE_CUT+35
                dc.w    m_36-ymxr_frame+2,SITE_CUT+36,m_37-ymxr_frame+2,SITE_CUT+37
                .endif
                .if     YMXR_DEFER
                dc.w    d_17-ymxr_frame+2,SITE_DEFER+17,d_21-ymxr_frame+2,SITE_DEFER+21
                dc.w    d_25-ymxr_frame+2,SITE_DEFER+25,d_29-ymxr_frame+2,SITE_DEFER+29
                .if     YMXR_MAP
                dc.w    d_30-ymxr_frame+2,SITE_DEFER+30,d_31-ymxr_frame+2,SITE_DEFER+31
                dc.w    d_32-ymxr_frame+2,SITE_DEFER+32,d_33-ymxr_frame+2,SITE_DEFER+33
                dc.w    d_34-ymxr_frame+2,SITE_CUT+34,d_35-ymxr_frame+2,SITE_CUT+35
                dc.w    d_36-ymxr_frame+2,SITE_CUT+36,d_37-ymxr_frame+2,SITE_CUT+37
                .endif
                .endif
ymxr_sites_end:
