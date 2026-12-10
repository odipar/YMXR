; play.S - YMXR_play, the frame procedure it runs inline, and the tables
; init reads to patch the frame's read sites.

YMXR_play:
                .if     YMXR_BUFFERED
                bra.w   ymxr_bplay
; In a buffered player the frame below runs in the advance, with a6 the
; ring's write pointer: it appends the frame's commands and reads the next
; row (buffer.S, YMXR_advance). d0 is 0, or -1 where the tune has played
; its last row.
ymxr_frames:
                tst.l   WS_ROWS(a0)
                beq     ymxr_over
                .else
                tst.l   WS_ROWS(a0)
                beq     ymxr_over
                .endif
                .if     YMXR_PERF&(1-YMXR_BUFFERED)
                move.w  PERF_COLOUR.w,-(sp)     ; the background, kept
                move.b  PERF_BEAM.w,d0          ; before a tick can paint
                move.w  #PERF_SYNC,d1           ; over it; then the wait for
.beam:          cmp.b   PERF_BEAM.w,d0          ; the display, which the
                dbne    d1,.beam                ; counter marks by moving,
                                                ; and the ceiling ends where
                                                ; the counter stops
                move.w  #PERF_FRAME,PERF_COLOUR.w
                .endif
                movea.l WS_STATE+IM_POINTER(a0),a1  ; the row this call
                lea     YM_SELECT.w,a2          ; writes, where the advance
                                                ; before it left the image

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
; In a buffered player the register writes of steps 4 to 8 are the
; frame's register block: C_REGS at a6, -6 times its words, and a word a
; write, at a2, which ymxr_shut closes once the steps end. The block's
; address goes to the long at the frame's start, whose address the advance
; writes into ymxr_fat. In a frame the play call runs, a6 is ymxr_rw, 4
; past the ring's first byte, and ymxr_dshut writes the block to the chip
; (buffer.S, ymxr_bplay).
; The branch over the effects the tune does not run lands at ymxr_block,
; the block's head (init.S), which is ymxr_regs without the ring.
ymxr_block:
                .if     YMXR_BUFFERED
ymxr_fat:       move.l  a6,($12345678).l        ; the frame's long
                move.w  #C_REGS,(a6)
                lea     4(a6),a2
                .endif
; 4: the tone periods. Steps 4 to 8 are between this label and
; ymxr_played, where the rig counts what the register columns cost.
ymxr_regs:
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
                YMPUT   d0
.no7:
; 8: the shape, read above into d2: a row that leaves the column 0
; leaves its set bit clear.
                tst.b   d2
                .if     YMXR_BUFFERED
                bpl.s   ymxr_shut
                .else
                bpl.s   ymxr_played
                .endif
                move.w  #$0D00,d1
                move.b  d2,d1
                YMPUT   d1
                .if     YMXR_BUFFERED
ymxr_shut:      move.w  a6,d0                   ; the block closed: its
                addq.w  #4,d0                   ; operand at a6 plus 2, -6
                sub.w   a2,d0
                move.w  d0,d1
                add.w   d0,d0
                add.w   d1,d0
                move.w  d0,2(a6)                ; a word, and a6 past it
                movea.l a2,a6
                .endif

; The row is written: the claim list's entries of the row are performed
; now (SPEC.md 3.6, 4.2), and the next row is read, after every write this
; call makes, so no part of the advance's cost is between a host's clock
; and the chip. The site is a branch past the comparison where the list
; has no entry left, and the comparison's first instruction, a read of
; the rows to the last, where it has one: R less the row of this call,
; which an entry's key is for the call of its row (ymxr_clkey).
ymxr_played:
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
                .if     YMXR_PERF&(1-YMXR_BUFFERED)
                move.w  #PERF_BAR,PERF_COLOUR.w ; the timers' bar, burnt
                lea     ymxr_perf_acc(pc),a0    ; after the writes this call
                move.w  (a0),d0                 ; makes, so none of them
                clr.w   (a0)                    ; moves for it
.bar:           dbra    d0,.bar
                move.w  (sp)+,PERF_COLOUR.w
                .endif
                moveq   #0,d0
                rts
ymxr_over:      moveq   #-1,d0
                rts
                .if     YMXR_BUFFERED
; The block closed in a frame the play call runs, where the frame's first
; long of ymxr_shut is a branch here (buffer.S, ymxr_bplay): written to
; the chip.
ymxr_dshut:     bsr.w   ymxr_bclose
                bra.w   ymxr_played
                .endif

; The entries of this call's row (SPEC.md 3.6, 4.2), a0 the workspace:
; each performed in the list's order through ymxr_clto, then the key of
; the next entry read (ymxr_clkey); then every select mask as the claims
; set it. d0 to d3 and a1 to a3 clobbered.
                PIECE   claims_4
ymxr_clrun:
                .if     YMXR_BUFFERED
                lea     ymxr_rw(pc),a1          ; the ring pointer, where
                move.l  a6,(a1)                 ; the claims append
                .else
                move.l  a6,-(sp)
                .endif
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
ymxr_clmasked:
                .if     YMXR_BUFFERED
                movea.l ymxr_rw(pc),a6
                .else
                movea.l (sp)+,a6
                .endif
                rts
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
; a pending start, as the stop does (SPEC.md 4.8). d0 to d3 and a3
; clobbered.
                PIECE   claim0_1
ymxr_claim0:
                .if     YMXR_BUFFERED
                QKEEP   0
                .else
                KEEP    0,$FFFFFA19,$F0,$134,$FFFFFA07,5,ymxr_tick0
                .endif
                rts
                ENDPIECE claim0_1
                PIECE   claim1_1
ymxr_claim1:
                .if     YMXR_BUFFERED
                QKEEP   1
                .else
                KEEP    1,$FFFFFA1D,$F0,$110,$FFFFFA09,4,ymxr_tick1
                .endif
                rts
                ENDPIECE claim1_1
                PIECE   claim2_1
ymxr_claim2:
                .if     YMXR_BUFFERED
                QKEEP   2
                .else
                KEEP    2,$FFFFFA1B,$F0,$120,$FFFFFA07,0,ymxr_tick2
                .endif
                rts
                ENDPIECE claim2_1
                PIECE   claim3_1
ymxr_claim3:
                .if     YMXR_BUFFERED
                QKEEP   3
                .else
                KEEP    3,$FFFFFA1D,$0F,$114,$FFFFFA09,5,ymxr_tick3
                .endif
                rts
                ENDPIECE claim3_1
                PIECE   claim0_2
ymxr_restore0:
                .if     YMXR_BUFFERED
                QRESTORE 0
                .else
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                RESTORE 0,$FFFFFA19,$F0,$134,$FFFFFA07,5,$FFFFFA1F
                UNHOOK  0
                move.w  (sp)+,sr
                .endif
                rts
                ENDPIECE claim0_2
                PIECE   claim1_2
ymxr_restore1:
                .if     YMXR_BUFFERED
                QRESTORE 1
                .else
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                RESTORE 1,$FFFFFA1D,$F0,$110,$FFFFFA09,4,$FFFFFA25
                UNHOOK  1
                move.w  (sp)+,sr
                .endif
                rts
                ENDPIECE claim1_2
                PIECE   claim2_2
ymxr_restore2:
                .if     YMXR_BUFFERED
                QRESTORE 2
                .else
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                RESTORE 2,$FFFFFA1B,$F0,$120,$FFFFFA07,0,$FFFFFA21
                UNHOOK  2
                move.w  (sp)+,sr
                .endif
                rts
                ENDPIECE claim2_2
                PIECE   claim3_2
ymxr_restore3:
                .if     YMXR_BUFFERED
                QRESTORE 3
                .else
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                RESTORE 3,$FFFFFA1D,$0F,$114,$FFFFFA09,5,$FFFFFA23
                UNHOOK  3
                move.w  (sp)+,sr
                .endif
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
ymxr_clmasks:   move.b  WS_CLAIM+CL_CLAIMS(a0),d0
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
                SELBUSY 3,$70,ymxr_sbusy_3
                ENDPIECE claimsync_1
                .if     YMXR_MAP
                PIECE   claimcopysync_1
                SELBUSY 0,$07,ymxr_tbusy_0
                SELBUSY 1,$07,ymxr_tbusy_1
                SELBUSY 2,$07,ymxr_tbusy_2
                SELBUSY 3,$70,ymxr_tbusy_3
                ENDPIECE claimcopysync_1
                .endif
                PIECE   claims_6
                rts
                ENDPIECE claims_6

                .if     YMXR_MAP
                PIECE   copy_3
                .if     YMXR_BUFFERED
; The call of ymxr_copyinit at init (init.S), which a buffered core has
; past a word's displacement from init.
ymxr_cinit:     bra.w   ymxr_copyinit
                .endif
; The register of the frame value at d5, its bit set in d3 where d5 is
; one: a6 the frame values, each register's number in the byte after its
; value.
ymxr_cbit:      sub.l   a6,d5
                cmp.l   #13*FV_STRIDE,d5
                bhi.s   .out
                move.b  1(a6,d5.w),d5
                bset    d5,d3
.out:           rts

                .if     YMXR_BUFFERED&(1-YMXR_DEFER)
; The frame values the advance's register steps wrote, a bit a register
; in d5, out of WS_FVST into the ring: C_FVS, which the play call stores
; into ymxr_fv, then a C_STB to the immediate of each such register of d3
; that a handler of copy from frame writes (ymxr_cptr, other than
; ymxr_cspare), as CPUT writes it in a frame the play call runs. a0 the
; workspace, a6 the ring; d0, d1, d4, d5, a2, a3 and a5 clobbered.
ymxr_afvs:      tst.w   d5
                beq.s   .none
                move.w  #C_FVS,(a6)+
                movea.l a6,a5                   ; the count, at the end
                addq.l  #2,a6
                lea     WS_FVST(a0),a3
                moveq   #-1,d1
                moveq   #0,d0                   ; the frame value's offset
                moveq   #0,d4                   ; the register
.rgs:           btst    d4,d5
                beq.s   .rnext
                move.b  d0,(a6)+
                move.b  (a3,d0.w),(a6)+
                addq.w  #1,d1
.rnext:         add.w   #FV_STRIDE,d0
                addq.w  #1,d4
                cmp.w   #14,d4
                bne.s   .rgs
                move.w  d1,(a5)
                and.w   d3,d5                   ; those the ticks write
                beq.s   .none
                lea     ymxr_cspare(pc),a2
                moveq   #0,d4
.imm:           btst    d4,d5
                beq.s   .inext
                move.w  d4,d1
                lsl.w   #2,d1
                lea     ymxr_cptr(pc),a5
                movea.l (a5,d1.w),a5            ; the register's immediate
                cmpa.l  a2,a5
                beq.s   .inext
                move.w  #C_STB,(a6)+
                move.l  a5,(a6)+
                move.w  d4,d1
                mulu    #FV_STRIDE,d1
                move.b  (a3,d1.w),(a6)
                addq.l  #2,a6
.inext:         addq.w  #1,d4
                cmp.w   #14,d4
                bne.s   .imm
.none:          rts
                .endif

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
ymxr_cregs:     move.l  a6,-(sp)
                lea     ymxr_fv(pc),a6
; The registers change with a row that sets a column of an effect, which
; marks the frame (copy.S, ymxr_csome), and with a tick that performs an
; armed start (4.8), so the records are read again where a row marked the
; frame or a start is armed: on every other frame d3 is the mask the last
; read found.
                tst.b   WS_CDIRTY(a0)
                bne.s   ymxr_cread
                .if     YMXR_DEFER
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
ymxr_cread:     sf      WS_CDIRTY(a0)
                moveq   #0,d3
                lea     WS_FX+FX_SIZE+FX_SIZE+FX_SIZE(a0),a4    ; effect 3's
                lea     ymxr_timers+8+8+8(pc),a5                ; record, timer
                moveq   #3,d4
.fx:            btst    d4,WS_EFFECTS(a0)
                beq.s   .next
                movea.w 2(a5),a3                ; the timer's control register
                move.b  (a3),d5
                .if     YMXR_BUFFERED&(1-YMXR_DEFER)
                btst    #0,ymxr_direct(pc)      ; in the advance, the select
                bne.s   .live                   ; bits the frames wrote
                lea     WS_RUNS(a0),a3
                move.b  (a3,d4.w),d5
.live:
                .endif
                and.b   6(a5),d5                ; its select, 0 where stopped
                beq.s   .next
                movea.l a4,a3
                .if     YMXR_DEFER
                tst.b   FX_PENDING(a4)
                beq.s   .rec
                movea.w (a5),a3
                movea.l (a3),a3                 ; the handler the vector names
                cmpa.l  FX_ARMED(a4),a3
                movea.l a4,a3
                bne.s   .rec
                lea     ARMOFF(a4),a3           ; the start a tick performed
                .endif
.rec:           move.b  FX_SHAPE(a3),d5         ; the handler's columns: 0, 4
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
ymxr_csteps:    movea.l a6,a3                   ; the frame values
                movea.l (sp)+,a6
                .if     YMXR_BUFFERED&(1-YMXR_DEFER)
                moveq   #0,d5                   ; the frame values written
                btst    #0,ymxr_direct(pc)
                bne.s   .fv
                lea     WS_FVST(a0),a3          ; the advance's, stored at play
.fv:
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
                move.b  d1,7*FV_STRIDE(a3)
                FVBIT   7
                btst    #7,d3
                beq.s   .ch7
                CPUT    7,d1
                bra.s   .no7
.ch7:           move.w  #$0700,d0
                move.b  d1,d0
                YMPUT   d0
.no7:           tst.b   d2
                bpl.s   .played
                move.b  d2,d0
                and.b   #$0F,d0
                move.b  d0,13*FV_STRIDE(a3)
                FVBIT   13
                btst    #13,d3
                beq.s   .ch13
                CPUT    13,d0
                bra.s   .played
.ch13:          move.w  #$0D00,d1
                move.b  d2,d1
                YMPUT   d1
.played:
                .if     YMXR_BUFFERED
                .if     1-YMXR_DEFER
                btst    #0,ymxr_direct(pc)
                bne.s   .bd
                bsr.w   ymxr_aclose             ; the block closed, then the
                bsr.w   ymxr_afvs               ; frame values at play
                bra.s   .cx
.bd:
                .endif
                bsr.w   ymxr_bclose             ; before cxon moves a2
.cx:
                .endif
                bsr.w   ymxr_cxon               ; the handlers of copy from
                bra.w   ymxr_played             ; frame, after the frame values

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
; Each effect the link kept, effect 3 first, as ymxr_overs has the heads.
                lea     ymxr_overs(pc),a3
                lea     ymxr_csome(pc),a5
                moveq   #3,d2
.some:          move.w  (a3)+,d4
                btst    d2,ymxr_k_effect+1(pc)
                beq.s   .snext
                lea     (a4,d4.w),a1
                lea     SOME_AT(a1),a1          ; the read
                move.l  (a1),CSOME_READ(a5)     ; the stub's read, its last
                btst    #7,WS_EFFECTS(a6)       ; copy from frame (3.1.7)
                beq.s   .snext
                move.w  #$6100,(a1)+            ; bsr.w
                move.l  a5,d0
                sub.l   a1,d0
                move.w  d0,(a1)
.snext:         lea     CSOME_SIZE(a5),a5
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

                .if     YMXR_PERF&(YMXR_MAP=0)
ymxr_perf_acc:  dc.w    0                       ; the ticks' counted cost
                .endif                          ; since the last call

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
                .if     YMXR_BUFFERED&YMXR_DEFER
; The probe's sites (buffer.S, ymxr_probe), as the heads' columns.
                dc.w    p_14-ymxr_frame+2,14,p_15-ymxr_frame+2,15
                dc.w    p_16-ymxr_frame+2,16,p_18-ymxr_frame+2,18
                dc.w    p_19-ymxr_frame+2,19,p_20-ymxr_frame+2,20
                dc.w    p_22-ymxr_frame+2,22,p_23-ymxr_frame+2,23
                dc.w    p_24-ymxr_frame+2,24,p_26-ymxr_frame+2,26
                dc.w    p_27-ymxr_frame+2,27,p_28-ymxr_frame+2,28
                .if     YMXR_MAP
                dc.w    p_30-ymxr_frame+2,30,p_31-ymxr_frame+2,31
                dc.w    p_32-ymxr_frame+2,32,p_33-ymxr_frame+2,33
                dc.w    p_34-ymxr_frame+2,34,p_35-ymxr_frame+2,35
                dc.w    p_36-ymxr_frame+2,36,p_37-ymxr_frame+2,37
                .endif
                .endif
ymxr_sites_end:
