; play.S - YMXR_play, the frame procedure it runs inline, and the tables
; init reads to patch the frame's read sites.

                .if     YMXR_BUFFERED
; The model's pass, where the advance's count in WS_LEFT reaches 0 or
; more: following (buffer.S, ymxr_mfol), which returns to ymxr_bmodeled.
ymxr_bmodel:    bra.w   ymxr_mfol
; The ring is full: no frame.
ymxr_bfull:
ymxr_bsy3:      sf      ($12345678).l
                moveq   #0,d0
                rts
; The tune has played its last row: one frame of its end, whose register
; block's address is 0 and whose code returns -1 from the play call, then
; no frame (buffer.S, ymxr_bended). d0 is the index of the slot after a3,
; which the advance has compared with the read index.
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

; The advance (BINARIES.md 2.12): the frame procedure for the next row,
; into the slot at the write index, a0 the workspace. d0.l 1 where it
; wrote a frame, 0 where the ring is full or the frame of the end of the
; tune is written. d0-d5 and a0-a5 clobbered, d6, d7 and a6 kept. Busy
; is set for as long as it runs, so a play call that finds the ring empty
; runs no advance inside this one. Each address of the header and the
; ring is an immediate init writes (buffer.S, ymxr_bring). The branch at
; ymxr_bhpl goes to the model's pass while rows are left, and to the end
; of the tune once the last row is read: the advance of that row writes
; it (ymxr_bover), and init writes the one for the subtune (ymxr_bring),
; so the head of a frame tests the ring and the model's count alone.
YMXR_advance:
ymxr_bsy1:      st      ($12345678).l           ; busy
ymxr_bwi1:      move.w  ($12345678).l,d0        ; the write index
ymxr_bfr1:      lea     ($12345678).l,a3        ; the ring's first byte
                adda.w  d0,a3                   ; the slot
                move.w  BS_NEXT(a3),d0          ; the ring is full where the
ymxr_bri1:      cmp.w   ($12345678).l,d0        ; slot after this one is the
                beq.s   ymxr_bfull              ; slot play reads next
ymxr_bhead:     addq.l  #1,WS_LEFT(a0)          ; the frame, counted for the
ymxr_bhpl:      bpl.s   ymxr_bmodel             ; model of the ticks
ymxr_bmodeled:  move.l  a6,-(sp)
                movea.l a3,a2                   ; the slot, which the effects
                lea     BS_CODE(a3),a6          ; keep, and its code
                movea.l WS_STATE+IM_POINTER(a0),a1  ; the row
                .else
YMXR_play:
                tst.l   WS_ROWS(a0)
                beq     ymxr_over
                movea.l WS_STATE+IM_POINTER(a0),a1  ; the row this call
                lea     YM_SELECT.w,a2          ; writes, where the advance
                                                ; before it left the image
                .endif

; ---------------------------------------------------------------- frame

; The frame procedure (SPEC.md 4), inline in the call: a1 the row, a2 the
; chip's select register, a0 the workspace.
ymxr_frame:
; 1 to 3: the effects, each its four columns.
                PIECE   effect0_1
                EFFECT  WS_FX,_14,_15,_16,_17,_30,$FFFFFA19,$FFFFFA1F,$FFFFFA07,5,$F0,0,0,ymxr_tick0,ymxr_sq0,ymxr_one0,effect0,$134,ymxr_lk0,_34
                ENDPIECE effect0_5
                PIECE   effect1_1
                EFFECT  WS_FX+FX_SIZE,_18,_19,_20,_21,_31,$FFFFFA1D,$FFFFFA25,$FFFFFA09,4,$F0,0,1,ymxr_tick1,ymxr_sq1,ymxr_one1,effect1,$110,ymxr_lk1,_35
                ENDPIECE effect1_5
                PIECE   effect2_1
                EFFECT  WS_FX+FX_SIZE+FX_SIZE,_22,_23,_24,_25,_32,$FFFFFA1B,$FFFFFA21,$FFFFFA07,0,$F0,0,0,ymxr_tick2,ymxr_sq2,ymxr_one2,effect2,$120,ymxr_lk2,_36
                ENDPIECE effect2_5
                PIECE   effect3_1
                EFFECT  WS_FX+FX_SIZE+FX_SIZE+FX_SIZE,_26,_27,_28,_29,_33,$FFFFFA1D,$FFFFFA23,$FFFFFA09,5,$0F,4,1,ymxr_tick3,ymxr_sq3,ymxr_one3,effect3,$114,ymxr_lk3,_37
                ENDPIECE effect3_5
; 4: the tone periods. Steps 4 to 8 are between this label and
; ymxr_played, where the rig counts what the register columns cost.
ymxr_regs:
                .if     YMXR_BUFFERED
; The register block of the slot a2: a3 its words, d3 -6 times their
; count. In a tune that syncs a voice init writes a branch to the sync's
; register steps over the lea (sync.S, ymxr_syncinit).
                lea     BS_WORDS(a2),a3
                moveq   #0,d3
                .endif
                TONE    _0,_1,$0000,$0100
                TONE    _2,_3,$0200,$0300
                TONE    _4,_5,$0400,$0500
; 5: the noise period, and the envelope period beside the shape's bits:
;    a period byte is written where it is not 0, and a 0 where its bit in
;    the shape column is set. The sync's register steps of R0 to R5 come
;    back here (sync.S).
ymxr_noise:     WRITE   _6,$0600
                READ2   _13
                RESERVED _11,6,$0B00
                RESERVED _12,5,$0C00
; 6: the volumes.
                WRITE   _8,$0800
                WRITE   _9,$0900
                WRITE   _10,$0A00
; 7: the mixer, with the host's port directions.
                READ    _7
                bpl.s   .no7
                or.b    #YM_PORTS,d1
                move.w  #$0700,d0
                move.b  d1,d0
y_7             equ *
                YMW     d0
.no7:
; 8: the shape, read above into d2: a row that leaves the column 0
; leaves its set bit clear.
                tst.b   d2
                bpl.s   ymxr_played
                move.w  #$0D00,d1
                move.b  d2,d1
y_13            equ *
                YMW     d1

; The row is written: the claim list's entries of the row are performed
; now (SPEC.md 3.6, 4.2), and the next row is read, after every write this
; call makes, so no part of the advance's cost is between a host's clock
; and the chip. The site is a branch past the comparison where the list
; has no entry left, and the comparison's first instruction, a read of
; the rows to the last, where it has one: R less the row of this call,
; which an entry's key is for the call of its row (ymxr_clkey).
ymxr_played:
                .if     YMXR_BUFFERED
; The claim list's entries of the row, made at play from the frame's code
; after the frame's other writes in the code (ymxr_clrun); then the
; code's end.
                PIECE   claims_1
ymxr_clsite:    bra.w   ymxr_clpast
                cmp.l   WS_CLAIM+CL_KEY(a0),d0
                bne.w   ymxr_clpast
                bsr.w   ymxr_clrun
                ENDPIECE claims_1
ymxr_clpast:    move.w  #$4ED5,(a6)+            ; jmp (a5)
; The slot is written: its count, and the write index past it, which
; play reads; then the rows to the last, and the next row read.
                move.w  d3,BS_COUNT(a2)
ymxr_bwi2:      move.w  BS_NEXT(a2),($12345678).l
                subq.l  #1,WS_ROWS(a0)
                bne.s   .next
                move.l  WS_R(a0),d0             ; the last row: the loop's
                sub.l   WS_RR(a0),d0            ; rows, or none
                move.l  d0,WS_ROWS(a0)
                beq.s   ymxr_bover              ; none: no row to read
.next:          lea     WS_STATE(a0),a6
ymxr_call:      jsr     ($12345678).l           ; the advance's address,
                                                ; resolved at init
ymxr_bread:     movea.l (sp)+,a6
ymxr_bsy2:      sf      ($12345678).l           ; busy
                moveq   #1,d0
                rts
; The tune has played its last row: the branch at ymxr_bhpl goes to the
; end of the tune from the next advance on.
ymxr_bover:     lea     ymxr_bhpl(pc),a1
                move.w  #BHPL_END,(a1)
                bra.s   ymxr_bread
; The two words of the branch at ymxr_bhpl: to the model's pass, which
; init writes where the subtune has rows (buffer.S, ymxr_bring), and to
; the end of the tune.
BHPL_MODEL      equ     $6A00+((ymxr_bmodel-ymxr_bhpl-2)&$FF)
BHPL_END        equ     $6000+((ymxr_bend-ymxr_bhpl-2)&$FF)
; The branch from the frame's last instruction to the tests of events
; near its start, which ymxr_bnset writes over ymxr_clpast (#473, decision
; 1; buffer.S, ymxr_bnmove).
ymxr_bnbra:     dc.w    $6000,ymxr_bnmove-ymxr_clpast-2
                .if     (ymxr_clpast-ymxr_bnmove)>32766
                .error  "ymxr_bnmove is past a bra.w from ymxr_clpast"
                .endif
                .else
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
                beq.s   ymxr_return             ; none: no row to read
; The state block, which the advance reads from a6 (DTX, abi.md 2). This
; call restores a6 to its host, and the advance clobbers d0-d5 and
; a0-a5, so the stack is where a6 waits.
ymxr_next:      move.l  a6,-(sp)
                lea     WS_STATE(a0),a6
ymxr_call:      jsr     ($12345678).l           ; the advance's address,
                                                ; resolved at init
                movea.l (sp)+,a6
ymxr_return:
                moveq   #0,d0
                rts
ymxr_over:      moveq   #-1,d0
                rts
                .endif

; The entries of this call's row (SPEC.md 3.6, 4.2), a0 the workspace:
; each performed in the list's order through ymxr_clto, then the key of
; the next entry read (ymxr_clkey); then every select mask as the claims
; set it. d0 to d3 and a1 to a3 clobbered.
                PIECE   claims_4
                .if     YMXR_BUFFERED
; The buffered variant, from the advance after the register steps: a call
; of ymxr_bregs (buffer.S), which writes the register block first, then
; each entry appended to the frame's code as a call of ymxr_bclaim,
; which makes it at play, and the claims the frames leave kept for the
; select masks. d3, a2 and a6 kept; d0 to d2, a1 and a3 clobbered.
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
ymxr_clback:    addq.l  #CL_ENTRY,a1
                cmpa.l  WS_CLAIM+CL_END(a0),a1
                beq.s   .key
                move.l  WS_R(a0),d0
                sub.l   (a1),d0
                cmp.l   WS_ROWS(a0),d0
                beq.s   ymxr_clentry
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
; Each effect's claim, then each effect's restore, from the table.
ymxr_clto:      dc.w    ymxr_claim0-ymxr_clto,ymxr_claim1-ymxr_clto
                dc.w    ymxr_claim2-ymxr_clto,ymxr_claim3-ymxr_clto
                dc.w    ymxr_restore0-ymxr_clto,ymxr_restore1-ymxr_clto
                dc.w    ymxr_restore2-ymxr_clto,ymxr_restore3-ymxr_clto
                ENDPIECE claims_4

; The list's place at a1 (SPEC.md 3.6), a0 the workspace: the key of the
; entry there, R less its row, and the site written with the comparison's
; first instruction, move.l WS_ROWS(a0),d0. At the list's end the place
; is the first entry whose row is RR or later, which the next loop
; performs first: its key is above the rows left in this pass, so it
; matches in the loop alone. Where the list has no such entry, the site
; is written with the branch past the comparison. d0, a2 and a3
; clobbered.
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

; Each effect's claim (ticks.S, KEEP) and restore (ticks.S, RESTORE), a6
; the workspace, each a piece of the effect's claims block. A restore drops
; a pending start, as the stop does (SPEC.md 4.8); the buffered player
; reads the installer before the window (ticks.S, UNHOOKP). d0 to d3 and
; a3 clobbered.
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
                rts
                ENDPIECE claim0_2
                PIECE   claim1_2
ymxr_restore1:  UNHOOKP 1
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                RESTORE 1,$FFFFFA1D,$F0,$110,$FFFFFA09,4,$FFFFFA25
                UNHOOKW 1
                move.w  (sp)+,sr
                rts
                ENDPIECE claim1_2
                PIECE   claim2_2
ymxr_restore2:  UNHOOKP 2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                RESTORE 2,$FFFFFA1B,$F0,$120,$FFFFFA07,0,$FFFFFA21
                UNHOOKW 2
                move.w  (sp)+,sr
                rts
                ENDPIECE claim2_2
                PIECE   claim3_2
ymxr_restore3:  UNHOOKP 3
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                RESTORE 3,$FFFFFA1D,$0F,$114,$FFFFFA09,5,$FFFFFA23
                UNHOOKW 3
                move.w  (sp)+,sr
                rts
                ENDPIECE claim3_2

; Every select mask a frame reads of a timer it leaves alone as the claims
; set it: the timer's where the player has it, and 0 where the host has
; it, which reads a counting timer of the host's as stopped at the cycles
; of the mask. The writes of the masks in the timers' table are in the
; block claims, those of the masks in the sync's tests in claimsync, and
; with the lookup in, those of the masks in the tests of the sync under
; copy from frame in claimcopysync. A song links claimsync where a tune
; of it has a claim list and syncs a voice, and claimcopysync where that
; tune copies from frame as well. a0 the workspace; d0, d1 and a3
; clobbered.
                PIECE   claims_5
                .if     YMXR_BUFFERED
ymxr_clmasks:   move.b  WS_BUF+BF_CLAIMS(a0),d0
                .else
ymxr_clmasks:   move.b  WS_CLAIM+CL_CLAIMS(a0),d0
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
                .if     YMXR_BUFFERED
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
                .if     YMXR_BUFFERED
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
; The register of the frame value at d5, its bit set in d3 where d5 is
; one: a6 the frame values, each register's number in the byte after its
; value.
ymxr_cbit:      sub.l   a6,d5
                cmp.l   #13*FV_STRIDE,d5
                bhi.s   .out
                move.b  1(a6,d5.w),d5
                bset    d5,d3
.out:           rts

; The register steps of a frame of a tune that copies from frame (SPEC.md
; 3.1.7, 4.4): init writes a branch here over the first read of ymxr_regs
; for such a tune alone. d3 is the registers the ticks of copy from frame
; write: for each effect the tune runs whose timer counts, the record of
; the handler its vector names, the mirror where a tick has performed the
; start pending on it (4.8), and each column of that handler whose row 0
; is a frame value, the register of that frame value. Each register the
; row sets has the byte the frame writes, masked to the register's width,
; as its frame value, and the frame writes it to the chip where its bit of
; d3 is 0.
;
; The buffered player reads the select the frames left in the effect's
; record, under the select mask the claims set (sync.S, SBUSY), and its
; handler of a target of a sync, whose shape is SHAPE_SYNCED (buffer.S,
; ymxr_bshapes), as two columns. It keeps the registers of the ticks in
; d3's high word and the register block's count in its low word, the
; frame values in ymxr_afv at a4, and appends each frame value to the
; frame's code (columns.S, KFV). Where a start is pending it reads the
; record and the running timer's select (FX_ASEL): the pass of the frame
; of the switch makes the record the armed start's and sets WS_CDIRTY
; (deferred.S, ymxr_take).
ymxr_cregs:     move.l  a6,-(sp)
                lea     ymxr_fv(pc),a6
; The registers change with a row that sets a column of an effect, which
; marks the frame (copy.S, ymxr_csome), and with a tick that performs an
; armed start (4.8), so the records are read again where a row marked the
; frame or a start is armed: on every other frame d3 is the mask the last
; read found.
                tst.b   WS_CDIRTY(a0)
                bne.s   ymxr_cread
                .if     YMXR_DEFER&(YMXR_BUFFERED=0)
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
                .if     YMXR_BUFFERED
; The columns less 1 of the handler of each FX_SHAPE, 0 to SHAPE_SYNCED,
; and -1 for a source of one row.
ymxr_ccols:     dc.b    0,-1,1,2,0,1,2,0,1,2,1
                .even
                .if     SHAPE_SYNCED<>10
                .error  "ymxr_ccols ends at SHAPE_SYNCED"
                .endif
                .endif
                .if     YMXR_BUFFERED
; The record a3 with a list of recuts, which the model resolves
; (buffer.S), and one with a start pending, whose select is the running
; timer's.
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
                .if     YMXR_BUFFERED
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
                .if     YMXR_DEFER&(YMXR_BUFFERED=0)
                tst.b   FX_PENDING(a4)
                beq.s   .rec
                movea.w (a5),a3
                movea.l (a3),a3                 ; the handler the vector names
                cmpa.l  FX_ARMED(a4),a3
                movea.l a4,a3
                bne.s   .rec
                lea     ARMOFF(a4),a3           ; the start a tick performed
                .endif
.rec:
                .if     YMXR_BUFFERED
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
                move.w  d3,ymxr_cmask-ymxr_fv(a6)
                move.b  #$8F,ymxr_xnew-ymxr_fv(a6)  ; the effects to test
ymxr_csteps:
                .if     YMXR_BUFFERED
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
                .if     YMXR_BUFFERED
.played:        bsr.w   ymxr_bcxon              ; the handlers of copy from
                .else                           ; frame, after the frame values
.played:        bsr.w   ymxr_cxon
                .endif
                bra.w   ymxr_played

; The read sites of ymxr_cregs, as the frame's are written (ymxr_col), and
; each effect's read at the head of the paths of a row that sets its
; columns copied into its ymxr_csome (copy.S), on every init, so each
; subtune of a set finds them as it finds them alone; and for a tune that
; copies from frame the branch to ymxr_cregs over the first read of
; ymxr_regs and a bsr.w to each ymxr_csome over the read it copies, which
; ymxr_copyinit writes back as the frame's reads before init writes the
; frame's sites. a0 the table's payload, d3 N, a4 ymxr_frame, a6 the
; workspace; every register kept.
ymxr_copysites: movem.l d0-d4/a1/a3/a5,-(sp)
                lea     ymxr_kreads(pc),a3
                moveq   #0,d1
                moveq   #14-1,d2
.site:          move.w  (a3)+,d4
                move.w  d1,d0
                bsr     ymxr_col
                addq.w  #1,d1
                dbra    d2,.site
; Each effect the link kept, effect 3 first, as ymxr_overs has the heads;
; in the buffered player its stub in buffer.S, ymxr_bcsome.
                lea     ymxr_overs(pc),a3
                .if     YMXR_BUFFERED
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
                .if     YMXR_BUFFERED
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
                .if     YMXR_BUFFERED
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

; The read sites of ymxr_cregs, one a register in column order, as
; ymxr_reads has the frame's.
ymxr_kreads:    dc.w    k_0-ymxr_frame+2,k_1-ymxr_frame+2,k_2-ymxr_frame+2
                dc.w    k_3-ymxr_frame+2,k_4-ymxr_frame+2,k_5-ymxr_frame+2
                dc.w    k_6-ymxr_frame+2,k_7-ymxr_frame+2,k_8-ymxr_frame+2
                dc.w    k_9-ymxr_frame+2,k_10-ymxr_frame+2,k_11-ymxr_frame+2
                dc.w    k_12-ymxr_frame+2,k_13-ymxr_frame+2
                ENDPIECE copy_3
                .endif

; The reads' displacement words, one a column, in column order.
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

; The four effects' heads, effect 3 first, as offsets into the frame. This
; table and the next are a piece of the block of the effects, which init's
; loop over the heads reads.
                PIECE   effects_7
ymxr_overs:
                dc.w    ymxr_tick3_over-ymxr_frame,ymxr_tick2_over-ymxr_frame
                dc.w    ymxr_tick1_over-ymxr_frame,ymxr_tick0_over-ymxr_frame

; Each effect's place's reset, in the order of the heads above, effect 3
; first, and the bytes from the head's end to each piece of the frame
; code past it that the effect keeps: the start of a source of one row,
; the cut's, the remap's, the deferred start's and the rest (RES_ in
; start.S). Init reads the two tables side by side, and leaves the
; entries of an effect a link left out.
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
                ENDPIECE effects_7

; The other read sites, each with its column and the piece it needs.
; The high byte is zero for a site in the effect's base code.
SITE_MAP        equ     $0100
SITE_DEFER      equ     $0200
SITE_CUT        equ     $0400
ymxr_sites:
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

                .if     YMXR_HOST
; ---------------------------------------------------------------- host

; The registers a host writes itself (switches.S, YMXR_HOST): d0.w bit n
; set for each register Rn, 0 to 13, the host writes, a0 the workspace.
; The register steps write a register whose bit is set to its byte at
; WS_HOSTV, in place of a word of the register block: the site y_n, a
; move.w to the block and a subq of its count, becomes a move.b to that
; byte, as many bytes and as many cycles. A register whose bit is 0 gets
; its site back. Where a bit goes from 0 to 1 the byte first gets the
; value the frames last set (ymxr_hlast). That value and the site are
; written with interrupts masked, and only where the write index is the
; one the frames were read at: an advance that a play call ran on an
; empty ring in between moves it, and the frames are read again. Each
; site is one move.l, which no tick lands inside. d0 0, or -1 in a tune
; that syncs a voice or copies from frame, whose branch over the first
; instruction of the register steps leads to separate sites, every site
; left as it was. d0-d5 and a1-a4 clobbered.
YMXR_host:      move.w  ymxr_regs(pc),d1
                cmp.w   #$47EA,d1               ; lea BS_WORDS(a2),a3
                bne.w   .other
                lea     ymxr_hsites(pc),a1
                moveq   #0,d2                   ; the register
.each:          lea     ymxr_frame(pc),a2
                adda.w  (a1)+,a2                ; its site
                move.w  (a2),d3
                and.w   #$FFF8,d3
                btst    d2,d0
                bne.s   .tobyte
                cmp.w   #$1140,d3               ; the byte's site
                bne.s   .next
                move.w  (a2),d3
                and.w   #7,d3
                or.w    #$36C0,d3               ; move.w dn,(a3)+
                swap    d3
                move.w  #$5D43,d3               ; subq.w #6,d3
                move.l  d3,(a2)
                bra.s   .next
.tobyte:        cmp.w   #$36C0,d3               ; the block's site
                bne.s   .next
.read:          bsr.s   ymxr_hlast
                move.w  sr,-(sp)
                or.w    #$0700,sr
                movea.l ymxr_bwi1+2(pc),a3
                cmp.w   (a3),d5
                bne.s   .again
                lea     WS_HOSTV(a0),a3
                move.b  d4,(a3,d2.w)
                move.w  (a2),d3
                and.w   #7,d3
                or.w    #$1140,d3               ; move.b dn,WS_HOSTV+n(a0)
                swap    d3
                move.w  #WS_HOSTV,d3
                add.w   d2,d3
                move.l  d3,(a2)
                move.w  (sp)+,sr
.next:          addq.w  #1,d2
                cmp.w   #14,d2
                bne.s   .each
                moveq   #0,d0
                rts
.again:         move.w  (sp)+,sr
                bra.s   .read
.other:         moveq   #-1,d0
                rts

; The value the frames last set of register d2, into d4.w: its last
; word in the frames waiting in the ring, from the read index to the
; write index, or the chip's register where they have none, read with
; interrupts masked; d5 the write index the frames were read at. d1, d3,
; a3 and a4 clobbered.
ymxr_hlast:     movea.l ymxr_bwi1+2(pc),a3
                move.w  (a3),d5                 ; the write index
                movea.l ymxr_bri1+2(pc),a3
                move.w  (a3),d1                 ; the read index
                movea.l ymxr_bfr1+2(pc),a3      ; the ring's first byte
                moveq   #-1,d4
.slot:          cmp.w   d1,d5
                beq.s   .walked
                lea     (a3,d1.w),a4
                move.w  BS_NEXT(a4),d1
                move.w  BS_COUNT(a4),d3         ; -6 times the words
                lea     BS_WORDS(a4),a4
                bra.s   .test
.word:          cmp.b   (a4)+,d2
                bne.s   .past
                moveq   #0,d4
                move.b  (a4),d4
.past:          addq.w  #1,a4
.test:          addq.w  #6,d3
                ble.s   .word
                bra.s   .slot
.walked:        tst.w   d4
                bpl.s   .done
                move.w  sr,-(sp)
                or.w    #$0700,sr
                move.b  d2,YM_SELECT.w
                moveq   #0,d4
                move.b  YM_SELECT.w,d4
                move.w  (sp)+,sr
.done:          rts

; Each register's block write in the register steps, R0 to R13, from
; ymxr_frame.
ymxr_hsites:    dc.w    y_0-ymxr_frame,y_1-ymxr_frame,y_2-ymxr_frame
                dc.w    y_3-ymxr_frame,y_4-ymxr_frame,y_5-ymxr_frame
                dc.w    y_6-ymxr_frame,y_7-ymxr_frame,y_8-ymxr_frame
                dc.w    y_9-ymxr_frame,y_10-ymxr_frame,y_11-ymxr_frame
                dc.w    y_12-ymxr_frame,y_13-ymxr_frame
                .if     (y_13-ymxr_frame)>32767
                .error  "a register's block write is past a word from ymxr_frame"
                .endif
                .endif
