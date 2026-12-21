; sync.S - the sync of a voice at a frame (SPEC.md 1.12, 4.4.1): the
; register steps of R0 to R5 of a tune that syncs a voice, the frame values
; of those registers, the sync lengths, and init's work for such a tune.
; Every part is a piece of the block `sync`, which a link keeps for a song
; a tune of which syncs a voice (doc/LINKER.md), and init aims a branch at
; it for such a tune alone, so a tune that syncs no voice runs the frame it
; ran before.

                PIECE   sync_3
; The frame values of R0 to R5 after the row, a byte each: the value the
; rows last set, masked to the register's width, 0 before a row sets the
; column (SPEC.md 3.1.7, 4.1 step 4), which the frame's syncs read, and in
; a tune that copies from frame the values the frame stores into ymxr_fv
; (copy.S); the row's bytes of columns 0 to 5, read once; with the
; deferred start, the target each effect's running handler writes, which
; step 4 of every frame keeps: the kept target, other than while a
; deferred start is armed and no tick has performed it, when the running
; handler writes the target it wrote before the row that armed it, whose
; target column moves the kept target first (effect.S); the row's sync
; length less 1 of each voice, A, B and C, at 10 from ymxr_srow; and at
; 14 from it each voice's current one, which the frame's syncs read
; (SPEC.md 1.12.2, 4.4.1).
                .even
ymxr_sfv:       dc.b    0,0,0,0,0,0
ymxr_srow:      dc.b    0,0,0,0,0,0
ymxr_srun:      dc.b    0,0,0,0
ymxr_snew:      dc.b    0,0,0,0
ymxr_slen:      dc.b    0,0,0,0
; The voices whose period a target writes, bit 0 voice A to bit 2 voice C,
; targets 0 to 27 (SPEC.md 2.1).
ymxr_svoice:    dc.b    1,1,2,2,4,4,0,0,0,0,0,0,0,0     ; setR0 to setR13
                dc.b    1,2,4,1,2,4,0,0,0,0,0           ; 14 to 24
                dc.b    1,2,4                           ; 25 to 27
                .even

; A row's fine and coarse column of a voice, each at a site init writes as
; it writes the frame's (ymxr_col), labelled \p and the column: the two
; bytes into ymxr_srow at a4, \ro and \ro + 1; the frame value of each
; column the row sets into ymxr_sfv at a3, \ro and \ro + 1, the coarse one
; masked to its four bits, and with \mark at 1 the voice's bit into bits
; 10 to 8 of d4, bit 8 voice A (SFV); the voice's bit into d4 where bit 5
; of the coarse column is 1, read on every row (1.12.1); and the voice's
; sync length less 1 into ymxr_snew, read on every row at the site \p\len,
; whose mask follows it (ymxr_syncinit): the voice's sync length column in
; a tune of version 15, and bit 4 of the coarse column otherwise (1.12.2).
                .macro  SVOICE  p,fine,coarse,len,v,ro,mark
\{p}\{coarse}:  move.b  $7FFF(a1),d2
\{p}\{fine}:    move.b  $7FFF(a1),d1
                bne.s   .fs\~
                btst    #6,d2
                beq.s   .nf\~
.fs\~:          move.b  d1,\ro(a3)
                .if     \mark
                or.w    #$100<<\v,d4
                .endif
.nf\~:          move.b  d1,\ro(a4)
                move.b  d2,\ro+1(a4)
                bpl.s   .nc\~
                move.b  d2,d0
                and.b   #$0F,d0
                move.b  d0,\ro+1(a3)
                .if     \mark
                or.w    #$100<<\v,d4
                .endif
.nc\~:          btst    #5,d2
                beq.s   .ns\~
                bset    #\v,d4
.ns\~:
\{p}\{len}:     move.b  $7FFF(a1),d1
\{p}\{len}m:    and.b   #15,d1                  ; +2: the mask
                move.b  d1,10+\v(a4)            ; ymxr_snew
                .endm

; With the deferred start, effect i's running target into ymxr_srun, at
; 6 + i from a4: the kept target where no start is armed or a tick has
; performed it, the vector naming the armed handler (deferred.S). In the
; buffered player a start pending in the model is pending at play, and
; the pass of its switch clears FX_PENDING (buffer.S, ymxr_mperf).
                .macro  SKEEP   i,fx,vector
                btst    #\i,WS_EFFECTS(a0)
                beq.s   .no\~
                tst.b   \fx+FX_PENDING(a0)
                .if     YMXR_BUFFERED
                bne.s   .no\~
                .else
                beq.s   .set\~
                move.l  \vector.w,d0
                cmp.l   \fx+FX_ARMED(a0),d0
                bne.s   .no\~
                .endif
.set\~:         move.b  \fx+FX_TARGET(a0),6+\i(a4)
.no\~:
                .endm

; The voices of d4 less those on a register of whose period effect i
; runs: its timer counts, and its running target writes the register
; (4.4.1). a5 ymxr_svoice. The buffered player reads the select in the
; effect's record as the frames left it, this frame's effects included:
; bits 2 to 0 for every timer, so Timer C's mask is $07 (effect.S, _stop);
; where a start is pending, the running timer's (FX_ASEL); with the
; lookup, the recuts the record lists resolved first (buffer.S,
; ymxr_bres).
                .macro  SBUSY   i,fx,ctrl,mask,p,n
                btst    #\i,WS_EFFECTS(a0)
                beq.s   .no\~
                .if     YMXR_BUFFERED
                .if     YMXR_MAP
                cmp.b   #MARK_RECUTS,\fx+FX_MARK(a0)
                bne.s   .r\~
                move.l  a3,-(sp)
                lea     \fx(a0),a3
                bsr.w   ymxr_bres
                movea.l (sp)+,a3
.r\~:
                .endif
                move.b  \fx+FX_SELECT(a0),d0
                .if     YMXR_DEFER
                tst.b   \fx+FX_PENDING(a0)
                beq.s   .sel\~
                move.b  \fx+FX_ASEL(a0),d0
.sel\~:
                .endif
                .else
                move.b  \ctrl.w,d0
                .endif
\{p}\{n}        equ     *                     ; the mask: 0 before a lazy claim
                and.b   #\mask,d0
                beq.s   .no\~
                moveq   #0,d0
                .if     YMXR_DEFER
                move.b  6+\i(a4),d0
                .else
                move.b  \fx+FX_TARGET(a0),d0
                .endif
                cmp.w   #28,d0
                bcc.s   .no\~
                move.b  (a5,d0.w),d0
                not.b   d0
                and.b   d0,d4
.no\~:
                .endm

; The row's sync lengths made current for the frame's syncs, ymxr_snew to
; ymxr_slen at a4 (1.12.2, 4.4.1), after the first words (ymxr_sfirst),
; which read the lengths before them; and with the deferred start, the
; running targets, the frame's part of SBUSY. A tick reads neither. d0
; clobbered.
                .macro  SLEN
                move.w  10(a4),14(a4)
                move.b  12(a4),16(a4)
                .if     YMXR_DEFER
                SKEEP   0,WS_FX,$134
                SKEEP   1,WS_FX+FX_SIZE,$110
                SKEEP   2,WS_FX+FX_SIZE+FX_SIZE,$120
                SKEEP   3,WS_FX+FX_SIZE+FX_SIZE+FX_SIZE,$114
                .endif
                .endm

; The sync of the voices of d4 an effect leaves (1.12.3), one after
; another in the order A, B, C at level 7: each as SYNC1 writes it, with
; the frame values at a3, \stride bytes apart. \p names the labels of the
; four tests' masks, which a lazy core writes (ticks.S, LZBUSY). The
; buffered player appends the call of ymxr_psync to the frame's code at
; a6, each voice's values after it as SYNC1 appends them, and -1.
                .macro  SSYNC   stride,p
                tst.b   d4
                beq.w   .done\~
                lea     ymxr_svoice(pc),a5
                SBUSY   0,WS_FX,$FFFFFA19,$07,\p,_0
                SBUSY   1,WS_FX+FX_SIZE,$FFFFFA1D,$07,\p,_1
                SBUSY   2,WS_FX+FX_SIZE+FX_SIZE,$FFFFFA1B,$07,\p,_2
                .if     YMXR_BUFFERED
                SBUSY   3,WS_FX+FX_SIZE+FX_SIZE+FX_SIZE,$FFFFFA1D,$07,\p,_3
                .else
                SBUSY   3,WS_FX+FX_SIZE+FX_SIZE+FX_SIZE,$FFFFFA1D,$70,\p,_3
                .endif
                tst.b   d4
                beq.w   .done\~
                .if     YMXR_BUFFERED
                ECALL   ymxr_psync
                SYNC1   0,\stride
                SYNC1   1,\stride
                SYNC1   2,\stride
                move.w  #-1,(a6)+
                .else
                move.w  sr,-(sp)
                move.w  #$2700,sr
                SYNC1   0,\stride
                SYNC1   1,\stride
                SYNC1   2,\stride
                move.w  (sp)+,sr
                .endif
.done\~:
                .endm

; The sync of voice \v where bit \v of d4 is 1 (1.12.3), with its current
; sync length, to its frame values: the registers and the values in d0 to
; d3 and a5 as ymxr_ssync reads them. a2 the select register; d0 to d2
; and a5 clobbered. The buffered player appends the voice's values at a6
; instead: the pads to leave out, as a5 has them, then d0 and d1, from
; which ymxr_psync makes d2 and d3 at play; d0 and d1 clobbered.
                .macro  SYNC1   v,stride
                btst    #\v,d4
                beq.s   .no\~
                .if     YMXR_BUFFERED
                moveq   #PADS,d1
                sub.b   14+\v(a4),d1            ; the pads to leave out
                lsl.w   #3,d1                   ; 8 bytes a pad, PAD
                move.w  d1,(a6)+
                move.l  #(2*\v+1)<<24,d0        ; the coarse register
                movep.w (2*\v+1)*\stride(a3),d0 ; the coarse, bits 15 to 8
                move.l  d0,(a6)+
                move.l  #(2*\v)<<24,d1          ; the fine register
                movep.w 2*\v*\stride(a3),d1     ; the fine, bits 15 to 8
                move.l  d1,(a6)+
                .else
                move.l  d3,-(sp)
                moveq   #PADS,d1
                sub.b   14+\v(a4),d1            ; the pads to leave out
                lsl.w   #3,d1                   ; 8 bytes a pad, PAD
                movea.w d1,a5
                move.l  #(2*\v+1)<<24,d3        ; the coarse register and 0
                move.l  #(2*\v)<<24|$0200,d2    ; the fine register and 2
                move.l  d3,d0
                movep.w (2*\v+1)*\stride(a3),d0 ; the coarse, bits 15 to 8
                move.l  #(2*\v)<<24,d1
                movep.w 2*\v*\stride(a3),d1     ; the fine, bits 15 to 8
                bsr.w   ymxr_ssync
                move.l  (sp)+,d3
                .endif
.no\~:
                .endm

; The frame values after the row of each voice of bits 10 to 8 of d4,
; ymxr_sfv at a3, into ymxr_fv, FV_STRIDE bytes a register, at step 1
; (4.4): the voices whose period the row sets, but those of a handler of
; a target of a sync, whose two ymxr_sfirst wrote. The buffered player
; writes them into ymxr_afv and appends them to the frame's code (emits.S,
; EFV). d0 and a5 clobbered.
                .macro  SFV
                move.w  d4,d0
                and.w   #$0700,d0
                .if     YMXR_BUFFERED
                beq.w   .no\~
                lea     ymxr_afv(pc),a5
                btst    #8,d4
                beq.s   .b\~
                move.b  (a3),d0
                EFV     0,d0,a5
                move.b  1(a3),d0
                EFV     1,d0,a5
.b\~:           btst    #9,d4
                beq.s   .c\~
                move.b  2(a3),d0
                EFV     2,d0,a5
                move.b  3(a3),d0
                EFV     3,d0,a5
.c\~:           btst    #10,d4
                beq.s   .no\~
                move.b  4(a3),d0
                EFV     4,d0,a5
                move.b  5(a3),d0
                EFV     5,d0,a5
                .else
                beq.s   .no\~
                lea     ymxr_fv(pc),a5
                btst    #8,d4
                beq.s   .b\~
                move.b  (a3),(a5)
                move.b  1(a3),FV_STRIDE(a5)
.b\~:           btst    #9,d4
                beq.s   .c\~
                move.b  2(a3),2*FV_STRIDE(a5)
                move.b  3(a3),3*FV_STRIDE(a5)
.c\~:           btst    #10,d4
                beq.s   .no\~
                move.b  4(a3),4*FV_STRIDE(a5)
                move.b  5(a3),5*FV_STRIDE(a5)
                .endif
.no\~:
                .endm

; A voice the sync left out: the row's columns of its period out of
; ymxr_srow at a4, \ro and \ro + 1, as TONE writes them (columns.S), and,
; with \copy at 1, as KTONE does, to the chip where the register's bit of
; d3 is 0 (columns.S, KBIT). The buffered player appends them to the
; register block at a3.
                .macro  STONE   v,ro,fsel,csel,fn,cn,copy
                btst    #\v,d4
                bne.s   .nc\~
                move.b  \ro(a4),d1
                move.b  \ro+1(a4),d2
                tst.b   d1
                bne.s   .go\~
                tst.b   d2
                beq.s   .nc\~
                btst    #6,d2
                beq.s   .nf\~
.go\~:
                .if     \copy
                KBIT    \fn
                bne.s   .nf\~
                .endif
                move.w  #\fsel,d0
                move.b  d1,d0
                YMW     d0
.nf\~:          tst.b   d2
                bpl.s   .nc\~
                .if     \copy
                KBIT    \cn
                bne.s   .nc\~
                .endif
                move.w  #\csel,d1
                move.b  d2,d1
                YMW     d1
.nc\~:
                .endm

; The register steps of R0 to R5 of a frame of a tune that syncs a voice
; (4.4, 4.4.1): init writes a branch here over the first read of
; ymxr_regs for such a tune alone. a0 the workspace, a1 the row, a2 the
; select register; d0 to d5 and a3 to a5 clobbered. The buffered
; player's branch is over the lea of the register block (play.S), a2 is
; the slot and a6 the end of its code: the sync is appended to the code,
; and the voices it leaves out go into the register block at a3, d3 its
; count, as the frame's register steps write them.
ymxr_sregs:     lea     ymxr_sfv(pc),a3
                lea     ymxr_srow(pc),a4
                moveq   #0,d4                   ; the voices the row syncs
                SVOICE  s,_0,_1,_l0,0,0,0
                SVOICE  s,_2,_3,_l1,1,2,0
                SVOICE  s,_4,_5,_l2,2,4,0
                ENDPIECE sync_3
; The row made current at the handlers of a target of a sync, in a tune
; that starts a source on one: a piece of that handler's block.
                PIECE   synced_7
                bsr.w   ymxr_sfirst
                ENDPIECE synced_7
                PIECE   sync_8
                SLEN
                SSYNC   1,ymxr_sbusy
                .if     YMXR_BUFFERED
                lea     BS_WORDS(a2),a3
                moveq   #0,d3
                .endif
                STONE   0,0,$0000,$0100,0,1,0
                STONE   1,2,$0200,$0300,2,3,0
                STONE   2,4,$0400,$0500,4,5,0
                bra.w   ymxr_noise

; The sync of a voice (1.12.3), at level 7: 2 to the fine register, d2,
; and 16 cycles later 0 to the coarse one, d3; then a5 bytes into the
; frame's pads (ticks.S, SPADS), the sync length's, each two steps, and 15
; to the coarse register, which write 2 left selected, 2n steps after
; write 1; then the fine register and its value, d1, and the coarse
; register and its value, d0. A step is 32 cycles, and SSYNC_STEP1 to
; SSYNC_STEP3 are the nops that time the gaps as SYNC_STEP1 to SYNC_STEP3
; time a tick's (ticks.S): a move of a register to the chip is 16 cycles
; on the ST's bus and the move of 15 20, so writes 1 and 2 are 16 cycles
; apart and writes 2 and 3 64n - 16. a2 the select register; d2
; clobbered.
SSYNC_STEP1     equ     0
SSYNC_STEP2     equ     3
SSYNC_STEP3     equ     0
                .if     PAD<>8
                .error  "SYNC1 counts 8 bytes a pad"
                .endif
ymxr_ssync:     move.l  d2,(a2)                 ; the fine register's 2
                NOPS    SSYNC_STEP1
                move.l  d3,(a2)                 ; the coarse register's 0
                NOPS    SSYNC_STEP2
                jmp     .pads(pc,a5.w)
.pads:          SPADS
                move.b  #15,2(a2)               ; 15 to the coarse register
                NOPS    SSYNC_STEP3
                move.l  d1,(a2)                 ; the fine register and value
                move.l  d0,(a2)                 ; the coarse register and value
                rts

                .if     YMXR_BUFFERED
; The frame's sync at play (SSYNC), which the frame's code calls with
; each voice's values after the call, as SYNC1 appends them, and -1 past
; the last voice: in one window at level 7, the sync of each voice by
; ymxr_ssync, as SYNC1 makes it, d3 and d2 the registers of d0 and d1
; with the values 0 and 2; then the return past the values. d0 to d3, a1
; and a2 clobbered.
ymxr_psync:     movea.l (sp)+,a1
                move.l  a5,-(sp)
                lea     YM_SELECT.w,a2
                move.w  sr,-(sp)
                move.w  #$2700,sr
.voice:         move.w  (a1)+,d1                ; the pads to leave out, or
                bmi.s   .end                    ; -1 past the last voice
                movea.w d1,a5
                move.l  (a1)+,d0                ; the coarse register and value
                move.l  (a1)+,d1                ; the fine register and value
                move.l  d0,d3
                clr.w   d3                      ; the coarse register and 0
                move.l  d1,d2
                move.w  #$0200,d2               ; the fine register and 2
                bsr.w   ymxr_ssync
                bra.s   .voice
.end:           move.w  (sp)+,sr
                movea.l (sp)+,a5
                jmp     (a1)
                .endif

                .if     YMXR_MAP
                ENDPIECE sync_8
; The block copysync, which a link keeps for a song that copies from frame
; and syncs a voice (doc/LINKER.md): the register steps of R0 to R5 of a
; frame of a tune that syncs a voice and copies from frame (play.S,
; ymxr_csteps), where init writes a branch over the first read of
; ymxr_csteps for such a tune alone. d3 the registers the ticks of copy
; from frame write, which the frame leaves to them. A tick of copy from
; frame reads the frame values of ymxr_fv (copy.S): those of the voice
; of a handler of a target of a sync become the row's with its first
; words (ymxr_sfirst), and the rest at step 1 (SPEC.md 4.4, 4.4.1). The
; buffered player keeps those registers in d3's high word and the
; register block's count in its low word, and the frame values in
; ymxr_afv (play.S, ymxr_cregs).
                PIECE   copysync_1
ymxr_skregs:    lea     ymxr_sfv(pc),a3
                lea     ymxr_srow(pc),a4
                moveq   #0,d4
                SVOICE  t,_0,_1,_l0,0,0,1
                SVOICE  t,_2,_3,_l1,1,2,1
                SVOICE  t,_4,_5,_l2,2,4,1
                ENDPIECE copysync_1
; The row made current as in ymxr_sregs, with the frame values of each
; voice of a handler of a target of a sync.
                PIECE   synced_9
                bsr.w   ymxr_sfirst
                ENDPIECE synced_9
                PIECE   copysync_5
                SLEN
                SSYNC   1,ymxr_tbusy
                SFV
                .if     YMXR_BUFFERED
                lea     BS_WORDS(a2),a3         ; the register block
                .endif
                STONE   0,0,$0000,$0100,0,1,1
                STONE   1,2,$0200,$0300,2,3,1
                STONE   2,4,$0400,$0500,4,5,1
                .if     YMXR_BUFFERED
                lea     ymxr_afv(pc),a4         ; the frame values (play.S)
                .else
                lea     ymxr_fv(pc),a3
                .endif
                bra.w   ymxr_cnoise
; Its read sites, columns 0 to 5, as ymxr_kreads has those of the steps
; of copy from frame, and its sites of the sync lengths and their masks.
ymxr_treads:    dc.w    t_0-ymxr_frame+2,t_1-ymxr_frame+2,t_2-ymxr_frame+2
                dc.w    t_3-ymxr_frame+2,t_4-ymxr_frame+2,t_5-ymxr_frame+2
ymxr_tlreads:   dc.w    t_l0-ymxr_frame+2,t_l1-ymxr_frame+2,t_l2-ymxr_frame+2
                dc.w    t_l0m-ymxr_frame+2,t_l1m-ymxr_frame+2,t_l2m-ymxr_frame+2
                ENDPIECE copysync_5
                PIECE   sync_4
                .endif

; Init's work before it writes the frame's read sites: the first read of
; the register steps put back, and in a tune that copies from frame the
; first read of those of copy from frame, since ymxr_col reads which
; register a site moves into off the instruction there, over which the
; init of a tune that syncs wrote a branch. In the buffered player the
; branch is over the lea of the register block (play.S), which is put
; back. a6 the workspace; every register kept.
ymxr_syncfix:   move.l  a5,-(sp)
                lea     ymxr_regs(pc),a5
                .if     YMXR_BUFFERED
                move.l  #$47EA0000|BS_WORDS,(a5) ; lea BS_WORDS(a2),a3
                .else
                move.w  #$1429,(a5)             ; move.b d16(a1),d2
                .endif
                .if     YMXR_MAP
                ENDPIECE sync_4
                PIECE   copysync_2
                lea     k_1(pc),a5
                move.w  #$1429,(a5)
                ENDPIECE copysync_2
                PIECE   sync_5
                .endif
                movea.l (sp)+,a5
                rts

; Init's work after the frame's read sites (SPEC.md 4.1 step 4): the frame
; values of R0 to R5, the running targets and the sync lengths 0, and the
; block's read sites, on every init, so each subtune of a set finds them
; as it finds them alone; and for a tune that syncs a voice, bit 7 of byte
; 10 of the bound tune (BINARIES.md 1.5), a branch over the first read of
; the frame's register steps, or of those of copy from frame where the
; tune copies from frame. a0 the table's payload, d3 N, a4 ymxr_frame, a6
; the workspace; every register kept.
ymxr_syncinit:  movem.l d0-d4/a1/a3/a5,-(sp)
                lea     ymxr_sfv(pc),a3
                moveq   #24-1,d0
.clear:         clr.b   (a3)+
                dbra    d0,.clear
                .if     YMXR_MAP
                ENDPIECE sync_5
                .else
                ENDPIECE sync_8
                .endif
; In a tune that starts a source on a target of a sync, each effect's
; voice and mark of a start 0 (ymxr_sv), and the read sites of the sync at
; a start (ymxr_srds): a piece of that handler's block.
                PIECE   synced_11
                lea     ymxr_sv(pc),a3
                clr.l   (a3)+
                clr.l   (a3)
                lea     ymxr_ureads(pc),a3
                bsr.w   .sites
                ENDPIECE synced_11
                PIECE   sync_10
                lea     ymxr_sreads(pc),a3
                bsr.w   .sites
                .if     YMXR_MAP
                ENDPIECE sync_10
                PIECE   copysync_3
                lea     ymxr_treads(pc),a3
                bsr.w   .sites
                ENDPIECE copysync_3
                PIECE   sync_6
                .endif
                movea.l WS_TUNE(a6),a1
                tst.b   TF_SYNC(a1)
                bpl.w   .done
                lea     ymxr_regs(pc),a1
                lea     ymxr_sregs(pc),a3
                .if     YMXR_MAP
                ENDPIECE sync_6
                PIECE   copysync_4
                tst.b   WS_EFFECTS(a6)          ; copy from frame
                bpl.w   .aim
                lea     k_1(pc),a1
                lea     ymxr_skregs(pc),a3
                ENDPIECE copysync_4
                PIECE   sync_7
                .endif
.aim:           move.w  #$6000,(a1)+            ; bra.w
                move.l  a3,d0
                sub.l   a1,d0
                move.w  d0,(a1)
.done:          movem.l (sp)+,d0-d4/a1/a3/a5
                rts
; Six read sites, columns 0 to 5, the offsets of their displacement words
; at a3; then three of the sync lengths and their masks, the offsets after
; them: in a tune of version 15, bit 6 of byte 10 of the bound tune
; (BINARIES.md 1.2), each its voice's column, the last three of the table
; before the bar column where bit 4 marks one, and the mask 15; otherwise
; a move of the coarse column and a shift that brings its bit 4 to bit 0,
; and the mask 1 (SPEC.md 1.12.2). d0 to d2, d4, a1 and a5 clobbered.
.sites:         moveq   #0,d1
                moveq   #6-1,d2
.site:          move.w  (a3)+,d4
                move.w  d1,d0
                bsr     ymxr_col
                addq.w  #1,d1
                dbra    d2,.site
                move.w  DT_COLUMNS-DT_PAYLOAD(a0),d1
                subq.w  #3,d1                   ; voice A's sync length column
                movea.l WS_TUNE(a6),a5
                btst    #4,TF_SYNC(a5)          ; before the bar column
                beq.s   .lengths
                subq.w  #1,d1
.lengths:       moveq   #3-1,d2
.lsite:         move.w  (a3)+,d4
                movea.l WS_TUNE(a6),a5
                btst    #6,TF_SYNC(a5)
                beq.s   .bit4
                move.w  d1,d0
                lea     (a4,d4.w),a5
                bsr     ymxr_colsync
                moveq   #15,d0
                bra.s   .mask
.bit4:          lea     (a4,d4.w),a5
                move.l  #$1202E809,-2(a5)       ; move.b d2,d1 and lsr.b #4,d1
                moveq   #1,d0
.mask:          move.w  4(a3),d4
                move.w  d0,(a4,d4.w)
                addq.w  #1,d1
                dbra    d2,.lsite
                rts

; The read sites of the block, columns 0 to 5, as ymxr_reads has the
; frame's, and its sites of the sync lengths and their masks.
ymxr_sreads:    dc.w    s_0-ymxr_frame+2,s_1-ymxr_frame+2,s_2-ymxr_frame+2
                dc.w    s_3-ymxr_frame+2,s_4-ymxr_frame+2,s_5-ymxr_frame+2
                dc.w    s_l0-ymxr_frame+2,s_l1-ymxr_frame+2,s_l2-ymxr_frame+2
                dc.w    s_l0m-ymxr_frame+2,s_l1m-ymxr_frame+2,s_l2m-ymxr_frame+2
                .if     YMXR_MAP
                ENDPIECE sync_7
                .else
                ENDPIECE sync_10
                .endif

; The second place of the handler a5 at TWC_PTR2 to the operand of the
; coarse's move, TWS_P2, under YMXR_PCREL a displacement TWS_K2 bytes
; longer (ticks.S, TICKW). d4 clobbered.
                .macro  SECOND
                .if     YMXR_PCREL
                move.w  TWC_PTR2(a5),d4
                add.w   #TWS_K2,d4
                move.w  d4,TWS_P2(a5)
                .else
                move.l  TWC_PTR2(a5),TWS_P2(a5)
                .endif
                .endm

; The block of the handler of a target of a sync (handlers.S), which a
; link keeps for a song that starts a source on one: the start of several
; columns that sends a start on a target of a sync to that handler, and
; init's aim of each effect's call at it.
                PIECE   synced_4
; The start of several columns of a tune that syncs a voice: init aims
; each effect's call of ymxr_widestart and the arming's here for such a
; tune alone, so every other tune runs the start it ran before. A start
; on a target of a sync runs the counted handler of two columns with the
; sync at its head, whose offsets are TWC_'s, at every shape of source of
; two columns: copy from frame's frame values, or the source's rows, R out
; of its header. Such a start is not deferred (SPEC.md rule 2(k)): an
; arming reads the target of the mirror (4.8), which is below 25, and
; goes on with every other start to ymxr_widestart, or in a tune that
; copies from frame to ymxr_copywide. The registers are those of
; ymxr_widestart; a2, a3, d4 and d5 clobbered before it.
ymxr_syncwide:  move.w  d4,d5
                mulu    #FX_SIZE,d5
                lea     WS_FX(a0),a3
                adda.w  d5,a3                   ; the effect's record
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)
                beq.s   .rec
                lea     ARMOFF(a3),a3
.rec:
                .endif
                cmp.b   #25,FX_TARGET(a3)       ; a target of a sync (SPEC.md
                bcc.s   .sync                   ; 5.1)
                .if     YMXR_MAP
                tst.b   WS_EFFECTS(a0)          ; copy from frame
                .if     YMXR_BUFFERED
                bmi.w   ymxr_bcopywide          ; buffer.S
                .else
                bmi.w   ymxr_copywide
                .endif
                .endif
                bra.w   ymxr_widestart
.sync:
                .if     YMXR_BUFFERED
; The buffered player keeps the effect and the slot as ymxr_widestart
; keeps them, writes the effect's voice and its mark of a start, and
; records where the start's call goes in the frame's code: ymxr_syncenv
; aims that call at ymxr_pws, which makes the writes below at play.
                movem.l d6/a2,-(sp)
                move.w  d4,d6
                moveq   #0,d5
                move.b  FX_TARGET(a3),d5
                sub.w   #25,d5                  ; the voice
                lea     ymxr_sv(pc),a2
                move.b  d5,(a2,d6.w)
                st      4(a2,d6.w)              ; ymxr_sfresh
                lea     ymxr_scall(pc),a2
                move.l  a6,(a2)
                .else
                move.l  d6,-(sp)                ; the effect, as the two starts
                move.w  d4,d6                   ; keep it
; The handler's registers, immediates its head reads: the target's voice
; v, its fine register 2v and coarse 2v + 1. Its two words of the sync
; length, the voice's current one, and the effect's voice and its mark of
; a start, which the frame reads and clears at its register steps
; (ymxr_sfirst). At level 7, as a tick of the running handler reads them.
                lea     ymxr_at_synced(pc),a5
                move.w  d6,d5
                add.w   d5,d5
                adda.w  (a5,d5.w),a5
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                moveq   #0,d5
                move.b  FX_TARGET(a3),d5
                sub.w   #25,d5                  ; the voice
                lea     ymxr_sv(pc),a2
                move.b  d5,(a2,d6.w)
                st      4(a2,d6.w)              ; ymxr_sfresh
                lea     ymxr_slen(pc),a2
                moveq   #0,d4
                move.b  (a2,d5.w),d4            ; the current sync length less 1
                lea     ymxr_sdisp(pc),a2
                add.w   d4,d4
                move.w  (a2,d4.w),d4
                move.w  d4,TWS_FIRST(a5)
                move.w  d4,TWS_ROWL(a5)
                add.w   d5,d5                   ; the fine register
                move.b  d5,TWS_F1(a5)
                move.b  d5,TWS_F2(a5)
                addq.b  #1,d5                   ; the coarse register
                move.b  d5,TWS_C1(a5)
                move.b  d5,TWS_C2(a5)
                move.w  (sp)+,sr
                .endif
                .if     YMXR_MAP
                cmp.l   #-7,d0                  ; copy from frame
                beq.s   .copy
                .endif
                lea     WS_WIDE(a0),a2
                move.l  -8(a2,d1.w),d5          ; the source's loop cell
                moveq   #4,d4                   ; the counted shape of two
                lea     ymxr_at_synced(pc),a5   ; columns
                move.w  DT_ROWS-DT_PAYLOAD+2(a4),-(sp)  ; R
                move.w  -4(a2,d1.w),d1          ; the stride
                bra.w   ymxr_wstart_handler
                .if     YMXR_MAP
; Copy from frame, a source of one row at row 0 whose columns are the
; frame values of the target's registers (copy.S, ymxr_copystart).
                .if     YMXR_BUFFERED
; The buffered player appends the call of ymxr_pwsc and its values, the
; writes of ymxr_syncwide and ymxr_scopy: the handler, the displacement
; of the voice's current sync length, the fine register 2v, the frame
; values of 2v and 2v + 1 (ymxr_afv) and a 0 byte, the two places, and
; the vector's word address. The model: the identity's handler of a
; target of a sync, SHAPE_SYNCED, its first register 2v.
.copy:          moveq   #1,d0
                move.l  d0,FX_ROWS(a3)          ; R, one row
                sf      FX_BLOOK(a3)
                move.b  #SHAPE_SYNCED,FX_SHAPE(a3)
                add.w   d5,d5                   ; the fine register
                move.b  d5,FX_BSEL(a3)
                ECALL   ymxr_pwsc
                lea     ymxr_at_synced(pc),a5
                move.w  d6,d4
                add.w   d4,d4
                adda.w  (a5,d4.w),a5            ; the effect's handler
                move.l  a5,(a6)+
                move.w  d5,d4
                lsr.w   #1,d4                   ; the voice
                lea     ymxr_slen(pc),a2
                moveq   #0,d0
                move.b  (a2,d4.w),d0            ; the current sync length less 1
                lea     ymxr_sdisp(pc),a2
                add.w   d0,d0
                move.w  (a2,d0.w),(a6)+
                move.b  d5,(a6)+
                lea     ymxr_afv(pc),a2
                move.b  (a2,d5.w),(a6)+
                move.b  1(a2,d5.w),(a6)+
                clr.b   (a6)+
                mulu    #FV_STRIDE,d5
                lea     ymxr_fv(pc),a4
                adda.w  d5,a4                   ; the fine's frame value
                lea     FV_STRIDE(a4),a2        ; and the coarse's
                move.l  a4,FX_FIRST(a3)
                move.l  a2,FX_FIRST2(a3)
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)
                bne.s   .left
                tst.b   FX_DEFERS(a3)           ; the model follows the start
                bne.s   .left                   ; on an effect that defers one
                .endif                          ; alone (ymxr_bcopystart)
                cmp.b   #MARK_LOOP,FX_MARK(a3)
                bne.s   .left
                clr.b   FX_MARK(a3)
.left:
                move.l  a4,d0
                move.l  a2,d4
                .if     YMXR_PCREL
                sub.l   a5,d0
                sub.w   #TWC_PTR1,d0
                move.w  d0,(a6)+                ; the first place
                sub.l   a5,d4
                sub.w   #TWS_P2,d4
                move.w  d4,(a6)+                ; the second, at TWS_P2
                .else
                move.l  d0,(a6)+
                move.l  d4,(a6)+
                .endif
                lea     ymxr_timers(pc),a2
                lsl.w   #3,d6                   ; the effect's, eight bytes a
                move.w  (a2,d6.w),(a6)+         ; timer
                movem.l (sp)+,d6/a2
                moveq   #1,d0                   ; NZ: several columns' return
                rts
                .else
.copy:          moveq   #1,d0
                move.l  d0,FX_ROWS(a3)
                lea     ymxr_fv(pc),a4
                move.l  a4,d0                   ; the loop cell
                moveq   #0,d3                   ; the place, row 0
                moveq   #FV_STRIDE,d1
                moveq   #0,d5
                move.b  FX_TARGET(a3),d5
                move.w  d5,d4
                sub.w   #25,d4                  ; the row of setToneA to setToneC
                lsl.w   #3,d4                   ; in the map, whose registers
                lea     ymxr_wcopy(pc),a2       ; are the target's (copy.S)
                adda.w  d4,a2
                lea     ymxr_at_synced(pc),a5
                bra.w   ymxr_scopy
                .endif
                .endif
; The end of the start of a counted source of two columns in a tune that
; syncs a voice, which init aims the start's branch to the vector's write
; at (ymxr_syncaim): where a5 is the effect's handler of a target of a
; sync, the second place, which the start wrote at TWC_PTR2, copied to
; the coarse's move, and under YMXR_PCREL the second loop cell moved by
; the same distance; and the handler of a source's rows (ticks.S, TICKW).
; At level 7, in the start's window. d4 clobbered.
;
; The buffered player, where a5 is that handler: the shape SHAPE_SYNCED
; in the effect's record a3, which the model reads as that handler
; running (buffer.S, ymxr_bshapes); the start's call, which ymxr_syncwide
; recorded, aimed at ymxr_pws, or at ymxr_pws0 where it calls ymxr_pw0;
; then the values of the head after the start's: the displacement of the
; voice's current sync length (ymxr_sdisp), the fine register 2v, a 0
; byte, and the vector's word address, as ymxr_waimed appends it. d4 and
; d5 clobbered.
ymxr_syncenv:
                .if     YMXR_BUFFERED
                lea     ymxr_at_synced(pc),a2
                move.w  d6,d4
                add.w   d4,d4
                adda.w  (a2,d4.w),a2
                cmpa.l  a2,a5
                bne.w   ymxr_waimed
                move.b  #SHAPE_SYNCED,FX_SHAPE(a3)
; The writer of this handler in two words, each the displacement of a
; call from ymxr_bbase, a signed word in every core: ymxr_pws less
; ymxr_pw is past 32,767 in the cores with the deferred start and the
; lookup.
                movea.l ymxr_scall(pc),a2
                sub.w   #ymxr_pw-ymxr_bbase,2(a2)
                add.w   #ymxr_pws-ymxr_bbase,2(a2)
                moveq   #0,d5
                move.b  FX_TARGET(a3),d5
                sub.w   #25,d5                  ; the voice
                lea     ymxr_slen(pc),a2
                moveq   #0,d4
                move.b  (a2,d5.w),d4            ; the current sync length less 1
                lea     ymxr_sdisp(pc),a2
                add.w   d4,d4
                move.w  (a2,d4.w),(a6)+
                add.b   d5,d5                   ; the fine register
                move.b  d5,(a6)+
                clr.b   (a6)+
                lea     ymxr_timers(pc),a2
                lsl.w   #3,d6                   ; the effect's, eight bytes a
                move.w  (a2,d6.w),(a6)+         ; timer
                movem.l (sp)+,d6/a2
                moveq   #1,d0                   ; a source of several columns
                rts

; The writer of a start on the effect's handler of a target of a sync
; (buffer.S), which ymxr_syncenv aims the start's call at: with the
; values of ymxr_pw for two columns and the head's after them, in the
; start's window, the writes of ymxr_syncwide and ymxr_syncenv above.
; The two columns, the loop word and the last row's place, as ymxr_pw
; writes them; the second place copied to the coarse's move, and under
; YMXR_PCREL the second loop cell moved by the same distance; the
; handler of a source's rows; the displacement into the head's two words
; of the sync length, the fine register into its writes 1 and 4 and the
; coarse register into its writes 2 and 5; then the vector. d0, d1, d3
; to d5, a1 and a2 clobbered.
ymxr_pws:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                bsr.w   ymxr_prow
                bra.s   ymxr_pws1
ymxr_pws0:      movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                moveq   #0,d3
                .if     (ymxr_pws0-ymxr_pws)<>(ymxr_pw0-ymxr_pw)
                .error  "ymxr_pws lays out its two entries apart from ymxr_pw"
                .endif
ymxr_pws1:      movea.l (a2)+,a1                ; the handler
                move.w  (a2)+,d1                ; the offset of its cells
                addq.l  #2,a2                   ; two columns
                PWCOL   1
                PWCOL   0
                move.w  (a2)+,-2(a1,d1.w)       ; the loop word
                addq.l  #2,a2
                move.w  (a2)+,TWC_LASTP(a1)     ; the last row's place
                .if     YMXR_PCREL
                move.w  TWC_PTR2(a1),d0
                add.w   #TWS_K2,d0
                move.w  d0,TWS_P2(a1)
                add.w   #TWS_K2,TWC_CELLS+CELL_STRIDE(a1)
                .else
                move.l  TWC_PTR2(a1),TWS_P2(a1)
                .endif
                move.b  #TWS_ENTRYW,TWS_ENTRY(a1)
                move.w  #TWS_ENDW,TWS_END(a1)
                move.w  (a2)+,d0                ; the sync length's
                move.w  d0,TWS_FIRST(a1)        ; displacement
                move.w  d0,TWS_ROWL(a1)
                move.b  (a2)+,d0                ; the fine register
                move.b  d0,TWS_F1(a1)
                move.b  d0,TWS_F2(a1)
                addq.b  #1,d0                   ; the coarse register
                move.b  d0,TWS_C1(a1)
                move.b  d0,TWS_C2(a1)
                addq.l  #1,a2
                PAIM
                .if     YMXR_MAP
; The writer of a start of copy from frame on the effect's handler of a
; target of a sync, which ymxr_syncwide appends the call of: in one
; window, the writes of ymxr_syncwide and ymxr_scopy. The head's
; displacement of the sync length and its registers, the fine register
; also at TWC_SEL1 and the coarse at TWC_SEL2; the frame values of the
; start into writes 4 and 5; the first place, its loop cell and the last
; row's place; the second at TWS_P2 and its loop cell; the loop word and
; the entries of copy from frame; then the vector. d0, d1, a1 and a2
; clobbered.
ymxr_pwsc:      movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                movea.l (a2)+,a1                ; the handler
                move.w  (a2)+,d0                ; the sync length's
                move.w  d0,TWS_FIRST(a1)        ; displacement
                move.w  d0,TWS_ROWL(a1)
                move.b  (a2)+,d0                ; the fine register
                move.b  d0,TWS_F1(a1)
                move.b  d0,TWS_F2(a1)
                move.b  d0,TWC_SEL1(a1)
                addq.b  #1,d0                   ; the coarse register
                move.b  d0,TWS_C1(a1)
                move.b  d0,TWS_C2(a1)
                move.b  d0,TWC_SEL2(a1)
                move.b  (a2)+,TWS_W4(a1)        ; the frame values
                move.b  (a2)+,TWS_W5(a1)
                addq.l  #1,a2
                .if     YMXR_PCREL
                move.w  (a2)+,d0                ; the first place
                move.w  d0,TWC_PTR1(a1)
                move.w  d0,TWC_CELLS(a1)
                move.w  d0,TWC_LASTP(a1)
                move.w  (a2)+,d0                ; the second
                move.w  d0,TWS_P2(a1)
                move.w  d0,TWC_CELLS+CELL_STRIDE(a1)
                .else
                move.l  (a2)+,d0
                move.l  d0,TWC_PTR1(a1)
                move.l  d0,TWC_CELLS(a1)
                move.w  d0,TWC_LASTP(a1)
                move.l  (a2)+,d0
                move.l  d0,TWS_P2(a1)
                move.l  d0,TWC_CELLS+CELL_STRIDE(a1)
                .endif
                move.w  #TWS_COPYW,TWC_LAST(a1) ; one row, repeating
                move.b  #TWS_ENTRYC,TWS_ENTRY(a1)
                move.w  #TWS_ENDC,TWS_END(a1)
                PAIM
                .endif
                .else
                move.l  a2,-(sp)
                lea     ymxr_at_synced(pc),a2
                move.w  d6,d4
                add.w   d4,d4
                adda.w  (a2,d4.w),a2
                cmpa.l  a2,a5
                movea.l (sp)+,a2
                bne.w   ymxr_waimed
                SECOND
                .if     YMXR_PCREL
                add.w   #TWS_K2,TWC_CELLS+CELL_STRIDE(a5)
                .endif
                move.b  #TWS_ENTRYW,TWS_ENTRY(a5)
                move.w  #TWS_ENDW,TWS_END(a5)
                bra.w   ymxr_waimed
                .endif

                .if     YMXR_MAP&(YMXR_BUFFERED=0)
; The start of copy from frame on a target of a sync, as ymxr_copy_twoat
; starts it on the counted handler of two columns, with the registers it
; is entered with (copy.S): the handler of copy from frame on a target of
; a sync (ticks.S, TICKW), its places at the frame values, the second at
; TWS_P2, its loop word, and the frame values of the start in the
; immediates of the fine's write and the coarse's, which the frame writes
; from then on (ymxr_sfirst). At level 7 from the first write to the
; vector's.
ymxr_scopy:     move.w  d6,d4
                add.w   d4,d4
                adda.w  (a5,d4.w),a5            ; the effect's handler
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                WSLOT   TWC_SEL1,TWC_PTR1,TWC_CELLS,FX_FIRST,0
                WSLOT   TWC_SEL2,TWS_P2,TWC_CELLS+CELL_STRIDE,FX_FIRST2,2
                move.w  TWC_PTR1+PLACE_LO(a5),TWC_LASTP(a5) ; one row,
                move.w  #TWS_COPYW,TWC_LAST(a5) ; repeating
                move.b  #5,FX_SHAPE(a3)
                move.b  #TWS_ENTRYC,TWS_ENTRY(a5)
                move.w  #TWS_ENDC,TWS_END(a5)
                movea.l FX_FIRST(a3),a2
                move.b  (a2),TWS_W4(a5)
                movea.l FX_FIRST2(a3),a2
                move.b  (a2),TWS_W5(a5)
                .if     YMXR_DEFER
                tst.b   WS_ARMING(a0)           ; an armed start, which
                bne.s   .level                  ; rule 2(k) excludes (4.8)
                .endif
                lea     ymxr_timers(pc),a2
                lsl.w   #3,d6                   ; the effect's, eight bytes a
                movea.w (a2,d6.w),a2            ; timer
                move.l  a5,(a2)
.level:         move.w  (sp)+,sr
                lea     YM_SELECT.w,a2          ; the chip's select register,
                move.l  (sp)+,d6                ; which the frame reads it in
                moveq   #1,d0                   ; NZ: several columns' return
                rts
                .endif

; The place's reset of a source of several columns in a tune that syncs
; a voice, which init aims each effect's call at (ymxr_syncaim):
; ymxr_widereset's, or with the lookup in ymxr_xreset's, the reset where
; the effect cuts; and where the timer runs the effect's handler of a
; target of a sync, the second place the reset wrote at TWC_PTR2 copied
; to the coarse's move. At level 7 from before the reset to after the
; copy. d3 the effect, and for ymxr_xreset a3 the record; d0 to d5, a3
; and a5 clobbered, as the reset clobbers them.
;
; The buffered player appends the writes to the frame's code at a6, as
; ymxr_widereset appends them (start.S, and buffer.S with the lookup):
; where the model has the effect's handler of a target of a sync
; running, the shape SHAPE_SYNCED in its record (buffer.S,
; ymxr_bshapes), the reset of that handler's two places and its last
; row's place, and the second place written at TWS_P2 out of the place
; at row 0, in one window; otherwise ymxr_widereset's.
ymxr_syncreset:
                .if     YMXR_BUFFERED
                move.w  d3,d4
                mulu    #FX_SIZE,d4
                lea     WS_FX(a0),a3
                adda.w  d4,a3                   ; the effect's record
                cmp.b   #SHAPE_SYNCED,FX_SHAPE(a3)
                bne.w   ymxr_widereset
                lea     ymxr_at_synced(pc),a5
                add.w   d3,d3
                adda.w  (a5,d3.w),a5            ; the effect's handler of a
                ELOCK                           ; target of a sync
                EHANDLER a5
                EWPLACE FX_FIRST2,TWC_PTR2
                EWPLACE FX_FIRST,TWC_PTR1
                EWLAST  TWC_LASTP
                EWPLACE FX_FIRST2,TWS_P2
                EUNLOCK
                rts
                .else
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                move.w  d3,-(sp)
                bsr.w   ymxr_widereset
                .if     YMXR_MAP
                bra.s   ymxr_ssecond
                .endif
                .endif
; The buffered player's reset of a cut: under cut 0 ymxr_syncreset's, and
; under a cut 1 to 127 ymxr_bxreset's, which writes the second place of
; the effect's handler of a target of a sync in its window (buffer.S).
                .if     YMXR_MAP
ymxr_syncxreset:
                .if     YMXR_BUFFERED
                cmp.b   #MARK_RECUTS,FX_MARK(a3)
                bne.s   .crun
                bsr.w   ymxr_bres               ; the running cut resolved
.crun:          tst.b   FX_CRUN(a3)
                beq.w   ymxr_syncreset
                bra.w   ymxr_bxreset
                .else
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                move.w  d3,-(sp)
                bsr.w   ymxr_xreset
                .endif
                .endif
                .if     YMXR_BUFFERED=0
ymxr_ssecond:   move.w  (sp)+,d3
                lea     ymxr_timers(pc),a5
                move.w  d3,d0
                lsl.w   #3,d0
                movea.w (a5,d0.w),a5
                movea.l (a5),a5                 ; the running handler
                lea     ymxr_at_synced(pc),a3
                add.w   d3,d3
                adda.w  (a3,d3.w),a3            ; the effect's handler of a
                cmpa.l  a3,a5                   ; target of a sync
                bne.s   .other
                SECOND
.other:         move.w  (sp)+,sr
                rts
                .endif
; The displacement of each call, from the site of the place's reset
; ymxr_resets has an effect, the site's word less 1.
WCALL           equ     ymxr_tick0_wcall-ymxr_tick0_reset+2
                .if     (ymxr_tick3_wcall-ymxr_tick3_reset+2)<>WCALL
                .error  "effect 3 lays its reset of several columns out apart from effect 0"
                .endif
                .if     YMXR_MAP
XCALL           equ     ymxr_tick0_xcall-ymxr_tick0_reset+2
                .if     (ymxr_tick3_xcall-ymxr_tick3_reset+2)<>XCALL
                .error  "effect 3 lays its reset of a cut out apart from effect 0"
                .endif
                .endif

; The cycles from the bus access of the select's write to that of write 1
; of the sync at a start: those from a timeout to a tick's write 1
; (ticks.S, TICKW), so the sync is a tick's at the start of the period. A
; 68000 serves an interrupt after the instruction it runs, about 20
; cycles, then the interrupt's 44, and the head's path from the first
; select's slot to write 1 is 104 under Hatari reading a row through the
; program counter; the raster monitor's mark adds 20. Through an absolute
; address the head is 8 cycles longer and the wait the same, so a core has
; the same bytes either way. The rig reads the cycles back off Hatari's
; trace (68k/test/emu/test_ymxr.py).
SSTART_CYCLES   equ     168+(20*YMXR_PERF)
; SSTART_CYCLES as the loop runs them on the ST's bus, which rounds an
; instruction up to whole 4 cycles: the moveq's 4, the dbra's 12 a turn
; and 16 to leave, a nop's 4, and 36 from the bsr.w to write 1's bus
; access. d4 clobbered.
SSTART_X        equ     SSTART_CYCLES-36-16-4
SSTART_K        equ     SSTART_X/12
SSTART_M        equ     (SSTART_X-(12*SSTART_K))/4
                .if     (SSTART_X-(12*SSTART_K)-(4*SSTART_M))<>0
                .error  "the wait of the sync at a start is no whole loop and nops"
                .endif
                .macro  SWAIT
                moveq   #SSTART_K,d4
.turn\~:        dbra    d4,.turn\~
                NOPS    SSTART_M
                .endm

; The sync at a start (SPEC.md 4.3 step 7; YMXS, SPEC.md 3.9.5). In a tune
; that syncs a voice, each effect's select site calls its entry below
; (effect.S, _sel; ymxr_syncaim), d2 the control column, a0 the workspace,
; a1 the row and a2 the chip's select register; the routine writes bits 2
; to 0 of d2 into d1, as the two instructions of the site do. Where the
; timer counts, or its vector is a handler other than the effect's handler
; of a target of a sync, the routine returns Z, and the site goes on to
; the write of the select. Otherwise that write starts the timer on a whole
; period, and the routine performs steps 5 to 7 and returns NZ, and the
; site branches to _done: it keeps the select, resets the place where bit
; 5 of d2 is 1 (step 6), and reads the voice's columns of the row and its
; sync length (ymxr_srds); then at level 7 it writes the select, and
; SSTART_CYCLES later write 1 of the voice's sync (ymxr_ssync), at the
; voice's sync length in the row, to the values the next tick writes: the
; row at the places, or of copy from frame the voice's frame values after
; the row. It marks the start, so the first tick after the frame's register
; steps has the row's sync length (ymxr_sfirst). d0 to d5 and a3 to a5
; clobbered.
;
; The buffered player reads the model: the shape SHAPE_SYNCED in the
; effect's record for its handler of a target of a sync running
; (buffer.S, ymxr_bshapes), and the select the frames left in the record
; (effect.S, _stop) under the select mask the claims set, or the row's
; reset, with the lookup once the recuts the record lists are resolved
; (buffer.S, ymxr_bres). Where it performs steps 5 to 7, it keeps the
; select, appends the place's reset (ymxr_syncreset), reads the voice's
; row and appends the call of ymxr_pss with its values, which make the
; writes at play, or of ymxr_pssc where the handler runs copy from frame;
; then it marks the start. a1, a2 and a6 kept.
ymxr_ssel0:     moveq   #0,d3                   ; the effect
                bra.s   ymxr_ssel
ymxr_ssel1:     moveq   #1,d3
                bra.s   ymxr_ssel
ymxr_ssel2:     moveq   #2,d3
                bra.s   ymxr_ssel
ymxr_ssel3:     moveq   #3,d3
                .if     (ymxr_ssel3-ymxr_ssel0)<>12
                .error  "the entries of ymxr_ssel are apart from 4 bytes an effect"
                .endif
ymxr_ssel:
                .if     YMXR_BUFFERED
                move.b  d2,d1
                and.b   #7,d1                   ; the select
                move.w  d3,d0
                mulu    #FX_SIZE,d0
                lea     WS_FX(a0),a3
                adda.w  d0,a3                   ; the effect's record
                cmp.b   #SHAPE_SYNCED,FX_SHAPE(a3) ; its handler of a target of
                bne.s   .plain                  ; a sync
                .if     YMXR_MAP
                cmp.b   #MARK_RECUTS,FX_MARK(a3)
                bne.s   .listed
                bsr.w   ymxr_bres               ; the recuts it lists resolved
.listed:
                .endif
                lea     ymxr_timers(pc),a5
                move.w  d3,d0
                lsl.w   #3,d0
                adda.w  d0,a5                   ; the effect's timer
                btst    #6,d2                   ; a reset stopped the timer
                bne.s   .start                  ; (effect.S, _rstop)
                tst.b   6(a5)                   ; the select mask, 0 where
                beq.s   .start                  ; the timer is unclaimed
                tst.b   FX_SELECT(a3)           ; the select, 0 where stopped
                beq.s   .start
.plain:         cmp.b   d0,d0                   ; Z
                rts
.start:         movem.l d6-d7,-(sp)
                move.w  d3,d6                   ; the effect
                move.b  d1,FX_SELECT(a3)        ; kept
                moveq   #0,d7                   ; the other timer's bits kept
                move.b  7(a5),d0                ; bit 7: two timers share the
                bpl.s   .alone                  ; register; bit 2: the shift
                move.w  #$F000,d7               ; Timer C's
                btst    #2,d0
                beq.s   .alone
                lsl.b   #4,d1                   ; Timer C's bits 6 to 4, and
                move.w  #$0F00,d7               ; Timer D's kept
.alone:         move.b  d1,d7                   ; the select as placed
                btst    #5,d2                   ; the place's reset, and its
                beq.s   .placed                 ; copy to TWS_P2
                bsr.w   ymxr_syncreset
.placed:        lea     ymxr_sv(pc),a3
                moveq   #0,d5
                move.b  (a3,d6.w),d5            ; the voice
                lea     ymxr_sfv(pc),a3
                lea     ymxr_srow(pc),a4
                lea     ymxr_srds(pc),a5
                move.w  d5,d0
                add.w   d0,d0
                adda.w  (a5,d0.w),a5
                jsr     (a5)                    ; its read of the row
                .if     YMXR_MAP
                move.w  d6,d0                   ; copy from frame, its place
                mulu    #FX_SIZE,d0             ; among the frame values: the
                lea     WS_FX(a0),a5            ; voice's frame values after
                move.l  FX_FIRST(a5,d0.w),d0    ; the row, ymxr_sfv at a3
                lea     ymxr_fv(pc),a5
                sub.l   a5,d0
                cmp.l   #13*FV_STRIDE,d0
                bhi.s   .rows
                ECALL   ymxr_pssc
                move.w  d5,d0
                add.w   d0,d0
                move.b  (a3,d0.w),(a6)+         ; the fine
                move.b  1(a3,d0.w),(a6)+        ; the coarse
                bra.s   .pads
.rows:
                .endif
                ECALL   ymxr_pss
                lea     ymxr_at_synced(pc),a3
                move.w  d6,d0
                add.w   d0,d0
                adda.w  (a3,d0.w),a3
                move.l  a3,(a6)+                ; the handler
.pads:          moveq   #PADS,d0
                sub.b   10(a4,d5.w),d0          ; the row's sync length less 1
                lsl.w   #3,d0                   ; 8 bytes a pad, PAD
                move.w  d0,(a6)+                ; the pads to leave out
                lea     ymxr_timers(pc),a3
                move.w  d6,d0
                lsl.w   #3,d0
                move.w  2(a3,d0.w),(a6)+        ; the control register
                add.b   d5,d5
                move.b  d5,(a6)+                ; the fine register
                move.b  d7,(a6)+                ; the select
                lsr.w   #8,d7
                move.b  d7,(a6)+                ; the other timer's bits kept
                clr.b   (a6)+
                lea     ymxr_sfresh(pc),a3
                st      (a3,d6.w)               ; the mark of a start
                movem.l (sp)+,d6-d7
                moveq   #1,d0                   ; NZ
                rts

; The sync at a start at play (ymxr_ssel), which the frame's code calls
; with its values after the call: the effect's handler of a target of a
; sync, the pads to leave out, the timer's control register, the fine
; register, the select as the register places it, the other timer's bits
; the write keeps, 0 where the register is the timer's alone, and a 0
; byte. As ymxr_ssel writes it below: the row at the handler's two
; places, ymxr_ssync's registers, then at level 7 the write that starts
; the timer and SSTART_CYCLES later write 1 of the sync. d0 to d5, a1 and
; a2 clobbered.
ymxr_pss:       movea.l (sp)+,a1
                movem.l a4-a5,-(sp)
                movea.l (a1)+,a2                ; the handler
                .if     YMXR_PCREL
                move.w  TWC_PTR1(a2),d0         ; the row at the first place
                lea     TWC_PTR1(a2,d0.w),a4
                move.b  (a4),d1                 ; the fine
                move.w  TWS_P2(a2),d0           ; and at the second
                lea     TWS_P2(a2,d0.w),a4
                move.b  (a4),d4                 ; the coarse
                .else
                movea.l TWC_PTR1(a2),a4         ; the row at the first place
                move.b  (a4),d1                 ; the fine
                movea.l TWS_P2(a2),a4           ; and at the second
                move.b  (a4),d4                 ; the coarse
                .endif
ymxr_pss1:      movea.w (a1)+,a5                ; the pads to leave out
                movea.w (a1)+,a4                ; the control register
                moveq   #0,d2
                move.b  (a1)+,d2
                ror.l   #8,d2                   ; the fine register and 0
                move.l  d2,d3
                add.l   #$01000000,d3           ; the coarse register and 0
                move.l  d3,d0
                move.b  d4,d0
                lsl.w   #8,d0                   ; the coarse register and value
                move.b  d1,d4
                move.l  d2,d1
                move.b  d4,d1
                lsl.w   #8,d1                   ; the fine register and value
                move.w  #$0200,d2               ; the fine register and 2
                move.b  (a1)+,d4                ; the select
                move.b  (a1)+,d5                ; the other timer's bits
                addq.l  #1,a1
                lea     YM_SELECT.w,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                tst.b   d5
                beq.s   .alone
                and.b   (a4),d5
                or.b    d5,d4
.alone:         move.b  d4,(a4)                 ; the timer starts its period
                SWAIT
                bsr.w   ymxr_ssync
                move.w  (sp)+,sr
                movem.l (sp)+,a4-a5
                jmp     (a1)
                .if     YMXR_MAP
; The same for copy from frame on the handler: the voice's frame values
; after the row, the fine and the coarse, in place of the handler, then
; the values of ymxr_pss that follow it.
ymxr_pssc:      movea.l (sp)+,a1
                movem.l a4-a5,-(sp)
                move.b  (a1)+,d1                ; the fine
                move.b  (a1)+,d4                ; the coarse
                bra.s   ymxr_pss1
                .endif
                .else
                move.b  d2,d1
                and.b   #7,d1                   ; the select
                lea     ymxr_timers(pc),a5
                move.w  d3,d0
                lsl.w   #3,d0
                adda.w  d0,a5                   ; the effect's timer
                movea.w (a5),a3
                movea.l (a3),a3                 ; the running handler
                lea     ymxr_at_synced(pc),a4
                add.w   d3,d3
                adda.w  (a4,d3.w),a4            ; the effect's handler of a
                lsr.w   #1,d3                   ; target of a sync
                cmpa.l  a4,a3
                bne.s   .plain
                movea.w 2(a5),a3                ; the control register
                move.b  (a3),d0
                and.b   6(a5),d0                ; the select, 0 where stopped
                beq.s   .start
.plain:         cmp.b   d0,d0                   ; Z
                rts
.start:         movem.l d6-d7/a6,-(sp)
                movea.l a5,a6                   ; the timer
                move.w  d3,d6                   ; the effect
                move.b  d1,d7                   ; the select
                move.w  d3,d0
                mulu    #FX_SIZE,d0
                lea     WS_FX(a0),a3
                move.b  d1,FX_SELECT(a3,d0.w)   ; kept
                btst    #5,d2                   ; the place's reset, and its
                beq.s   .placed                 ; copy to TWS_P2
                bsr.w   ymxr_syncreset
.placed:        lea     ymxr_sv(pc),a3
                moveq   #0,d5
                move.b  (a3,d6.w),d5            ; the voice
                lea     ymxr_sfv(pc),a3
                lea     ymxr_srow(pc),a4
                lea     ymxr_srds(pc),a5
                move.w  d5,d0
                add.w   d0,d0
                adda.w  (a5,d0.w),a5
                jsr     (a5)                    ; its read of the row
                moveq   #PADS,d0
                sub.b   10(a4,d5.w),d0          ; the row's sync length less 1
                lsl.w   #3,d0                   ; 8 bytes a pad, PAD
                movea.w d0,a5                   ; the pads to leave out
                lea     ymxr_at_synced(pc),a3
                move.w  d6,d0
                add.w   d0,d0
                adda.w  (a3,d0.w),a3            ; the handler
                cmp.b   #TWS_ENTRYW,TWS_ENTRY(a3)
                bne.s   .copy                   ; copy from frame
                .if     YMXR_PCREL
                move.w  TWC_PTR1(a3),d0         ; the row at the first place
                lea     TWC_PTR1(a3,d0.w),a4
                move.b  (a4),d1                 ; the fine
                move.w  TWS_P2(a3),d0           ; and at the second
                lea     TWS_P2(a3,d0.w),a4
                move.b  (a4),d4                 ; the coarse
                .else
                movea.l TWC_PTR1(a3),a4         ; the row at the first place
                move.b  (a4),d1                 ; the fine
                movea.l TWS_P2(a3),a4           ; and at the second
                move.b  (a4),d4                 ; the coarse
                .endif
                bra.s   .values
.copy:          lea     ymxr_sfv(pc),a4         ; the frame values after
                move.w  d5,d0                   ; the row
                add.w   d0,d0
                move.b  (a4,d0.w),d1            ; the fine
                move.b  1(a4,d0.w),d4           ; the coarse
; ymxr_ssync's registers: the fine register and 2, the coarse register
; and 0, the fine register and value, and the coarse register and value.
.values:        moveq   #0,d2
                move.b  d5,d2
                add.b   d2,d2                   ; 2v
                ror.l   #8,d2                   ; the fine register and 0
                move.l  d2,d3
                add.l   #$01000000,d3           ; the coarse register and 0
                move.l  d3,d0
                move.b  d4,d0
                lsl.w   #8,d0                   ; the coarse register and value
                move.b  d1,d4
                move.l  d2,d1
                move.b  d4,d1
                lsl.w   #8,d1                   ; the fine register and value
                move.w  #$0200,d2               ; the fine register and 2
                movea.w 2(a6),a4                ; the control register
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                move.b  7(a6),d4                ; bit 7: two timers share the
                bpl.s   .alone                  ; register; bit 2: the shift
                btst    #2,d4
                beq.s   .low
                lsl.b   #4,d7                   ; Timer C's bits 6 to 4, and
                move.b  (a4),d4                 ; Timer D's kept
                and.b   #$0F,d4
                bra.s   .both
.low:           move.b  (a4),d4                 ; Timer D's bits 2 to 0, and
                and.b   #$F0,d4                 ; Timer C's kept
.both:          or.b    d4,d7
.alone:         move.b  d7,(a4)                 ; the timer starts its period
                SWAIT
                bsr.w   ymxr_ssync
                move.w  (sp)+,sr
                lea     ymxr_sfresh(pc),a3
                st      (a3,d6.w)               ; the mark of a start
                movem.l (sp)+,d6-d7/a6
                moveq   #1,d0                   ; NZ
                rts
                .endif

; A voice's columns of the row and its sync length into ymxr_sfv,
; ymxr_srow and ymxr_snew at a3 and a4, as the frame's register steps read
; them (SVOICE), at sites init writes (ymxr_syncinit), for the sync at a
; start before those steps: a read a voice, ymxr_srds the offset of each.
; A second read of a row leaves the three as the first left them. d0 to d2
; and d4 clobbered.
ymxr_srds:      dc.w    ymxr_srd0-ymxr_srds,ymxr_srd1-ymxr_srds,ymxr_srd2-ymxr_srds
ymxr_srd0:      SVOICE  u,_0,_1,_l0,0,0,0
                rts
ymxr_srd1:      SVOICE  u,_2,_3,_l1,1,2,0
                rts
ymxr_srd2:      SVOICE  u,_4,_5,_l2,2,4,0
                rts
; Their read sites, as ymxr_sreads has the frame's.
ymxr_ureads:    dc.w    u_0-ymxr_frame+2,u_1-ymxr_frame+2,u_2-ymxr_frame+2
                dc.w    u_3-ymxr_frame+2,u_4-ymxr_frame+2,u_5-ymxr_frame+2
                dc.w    u_l0-ymxr_frame+2,u_l1-ymxr_frame+2,u_l2-ymxr_frame+2
                dc.w    u_l0m-ymxr_frame+2,u_l1m-ymxr_frame+2,u_l2m-ymxr_frame+2
                .if     (u_l2m-ymxr_frame)>32767
                .error  "a site of the read of the row is past a word from ymxr_frame"
                .endif
; Each effect's select site, where init writes a call of its entry: the
; bytes from its site of the place's reset in ymxr_resets, past the
; reset's opcode byte, back to it; and the bne.s to _done after the call.
                .macro  SSITE   tick
                dc.w    \{tick}_reset+1-\{tick}_sel
                dc.w    $6600|(\{tick}_done-\{tick}_sel-6)
                .if     (\{tick}_done-\{tick}_sel-6)>127
                .error  "an effect's _done is past a bne.s from its select site"
                .endif
                .endm
ymxr_ssites:    SSITE   ymxr_tick0
                SSITE   ymxr_tick1
                SSITE   ymxr_tick2
                SSITE   ymxr_tick3

; The displacement word of the bra.w into the pads of a handler of a
; target of a sync, for each sync length less 1, 0 to 15 (ticks.S,
; TICKW): n - 1 pads before the fine's write; 32 bytes on, each effect's
; voice, 0 to 2, where its last start was on a target of a sync; and 36
; bytes on, each effect's mark of that start, set until the next frame
; makes its row current, whose first tick has the row's sync length
; (SPEC.md 5.1).
                .even
ymxr_sdisp:     dc.w    TWS_D1,TWS_D1-(1*TPAD),TWS_D1-(2*TPAD),TWS_D1-(3*TPAD)
                dc.w    TWS_D1-(4*TPAD),TWS_D1-(5*TPAD),TWS_D1-(6*TPAD),TWS_D1-(7*TPAD)
                dc.w    TWS_D1-(8*TPAD),TWS_D1-(9*TPAD),TWS_D1-(10*TPAD),TWS_D1-(11*TPAD)
                dc.w    TWS_D1-(12*TPAD),TWS_D1-(13*TPAD),TWS_D1-(14*TPAD),TWS_D1-(15*TPAD)
ymxr_sv:        dc.b    0,0,0,0
ymxr_sfresh:    dc.b    0,0,0,0
                .if     YMXR_MAP
; 40 bytes on, each voice's offset of its fine frame value in ymxr_fv.
ymxr_sfvat:     dc.b    0,2*FV_STRIDE,4*FV_STRIDE,0
                .if     (ymxr_sfvat-ymxr_sdisp)<>40
                .error  "ymxr_sfvat is apart from ymxr_sdisp"
                .endif
                .endif
                .if     ((ymxr_sv-ymxr_sdisp)<>32)|((ymxr_sfresh-ymxr_sdisp)<>36)
                .error  "ymxr_sv and ymxr_sfresh are apart from ymxr_sdisp"
                .endif
                .if     PADS<>15
                .error  "ymxr_sdisp has 16 sync lengths, 15 pads"
                .endif
; A slot for each handler of a target of a sync that runs, filled at the
; frame's level and written out at level 7 (ymxr_sfirst): the address of
; the handler's first word; the first word, and the immediate the tick
; writes it from after that tick; and in a core with the lookup, the
; address of the voice's fine frame value in ymxr_fv, and the fine and
; coarse frame values after the row.
SLOT_FIRST      equ     0
SLOT_F          equ     4
SLOT_R          equ     6
                .if     YMXR_MAP
SLOT_FV         equ     8
SLOT_FINE       equ     12
SLOT_COARSE     equ     13
SLOT            equ     14
                .else
SLOT            equ     8
                .endif
                .even
                .if     YMXR_BUFFERED
; The buffered player's in place of the slots: the address in the
; frame's code of the call of a start on a target of a sync, which
; ymxr_syncwide writes and ymxr_syncenv reads.
ymxr_scall:     dc.l    0
                .else
ymxr_slots:     ds.b    4*SLOT
                .endif

; The row made current at the handlers of a target of a sync (SPEC.md
; 4.4.1, 5.1), before the row's sync lengths become current for the
; frame's syncs (SLEN), in one stretch at level 7 against a tick. Of each
; effect whose vector is its handler of a target of a sync: the first
; word, the sync length of its first tick after the stretch, the voice's
; current one, or the row's where the start was since the frame before
; or a start is pending on the timer; the immediate the tick writes it
; from after that tick, the row's; and in a tune that copies from frame,
; the frame values of the voice's period after the row (ymxr_sfv), which
; the tick reads. The frame fills a slot an effect at its level, and the
; stretch makes the writes alone: those of one slot out of registers, of
; the rest out of ymxr_slots. a0 the workspace, a4 ymxr_srow, bits 10
; to 8 of d4 the voices SFV writes, those of each slot cleared; a3
; ymxr_sfv on return; d0 to d2, d5 and a5 clobbered.
;
; The buffered player reads the shape SHAPE_SYNCED in the effect's
; record for its handler of a target of a sync running (buffer.S,
; ymxr_bshapes) and makes the stretch at play: it appends the call of
; ymxr_pfirst to the frame's code at a6, the slots' bytes after it, each
; slot as a slot of ymxr_slots in the player without the ring, and 0
; after the last, or no call where no slot is filled. In a tune that
; copies from frame the call is of ymxr_pfirstc, and each slot has the
; address of the voice's fine frame value and the two frame values,
; which go into ymxr_afv as well; otherwise a slot ends at SLOT_FV.
; Where the model has a start pending on the timer, the slot's address
; has bit 0 set, and the vector, the current length's word and the row's
; come before the immediate, and the call is of ymxr_pfirstp, or
; ymxr_pfirstcp: the vector read at play picks the row's while it names
; this handler, the start not performed, as the frame above, and the
; current one otherwise (#473, decision 19). a1, a2 and a4 kept.
ymxr_sfirst:
                .if     YMXR_BUFFERED
                move.l  d6,-(sp)
                .if     YMXR_MAP
                tst.b   WS_EFFECTS(a0)          ; copy from frame
                bpl.s   .rows
                ECALL   ymxr_pfirstc
                bra.s   .called
.rows:
                .endif
                ECALL   ymxr_pfirst
.called:        clr.w   (a6)+                   ; the slots' bytes, below
                move.l  a6,d6                   ; past them
                lea     WS_FX(a0),a3            ; the effect's record
                moveq   #0,d2                   ; the effect
.each:          btst    d2,WS_EFFECTS(a0)
                beq.w   .next
                cmp.b   #SHAPE_SYNCED,FX_SHAPE(a3) ; its handler of a target of
                bne.w   .next                   ; a sync
                lea     ymxr_at_synced(pc),a5
                move.w  d2,d0
                add.w   d0,d0
                adda.w  (a5,d0.w),a5
                lea     TWS_FIRST(a5),a5
                move.l  a5,(a6)+                ; the first word's address
                lea     ymxr_sdisp(pc),a5
                moveq   #0,d0
                move.b  32(a5,d2.w),d0          ; its voice
                moveq   #0,d1
                move.b  10(a4,d0.w),d1          ; the row's length less 1
                add.w   d1,d1
                move.w  (a5,d1.w),d5            ; its displacement
                tst.b   36(a5,d2.w)             ; a start since the frame before:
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
                bpl.s   .next                   ; voice's frame values
                moveq   #0,d1
                move.b  40(a5,d0.w),d1          ; ymxr_sfvat
                lea     ymxr_fv(pc),a5
                adda.w  d1,a5
                move.l  a5,(a6)+                ; SLOT_FV
                lea     ymxr_sfv(pc),a5
                add.w   d0,d0
                move.b  (a5,d0.w),d1            ; the fine
                move.b  1(a5,d0.w),d5           ; the coarse
                move.b  d1,(a6)+
                move.b  d5,(a6)+
                lea     ymxr_afv(pc),a5
                move.b  d1,(a5,d0.w)
                move.b  d5,1(a5,d0.w)
                lsr.w   #1,d0
                addq.w  #8,d0
                bclr    d0,d4                   ; its frame values written here
                .endif
.next:          lea     FX_SIZE(a3),a3
                addq.w  #1,d2
                cmp.w   #4,d2
                bne.w   .each
                cmpa.l  d6,a6
                bne.s   .slots
                subq.l  #6,a6                   ; no slot: no call
                bra.s   .done
.slots:         move.l  a6,d0
                sub.l   d6,d0
                movea.l d6,a5
                move.w  d0,-2(a5)               ; the slots' bytes
                clr.l   (a6)+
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
                move.w  #(ymxr_pfirstp-ymxr_bbase)&$FFFF,-4(a5)
                .if     YMXR_MAP
                tst.b   WS_EFFECTS(a0)          ; copy from frame
                bpl.s   .vec
                move.w  #(ymxr_pfirstcp-ymxr_bbase)&$FFFF,-4(a5)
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

; The stretch of ymxr_sfirst at play, which the frame's code calls with
; the slots' bytes after the call, then each slot, and 0 after the last:
; the writes in one window at level 7, with the instructions of the
; window of the player without the ring, the first slot out of registers
; and the rest out of the list, so that the window is as long. d0 to d2,
; d5, a1 and a2 clobbered.
ymxr_pfirst:    movea.l (sp)+,a2
                movem.l d6-d7/a3/a6,-(sp)
                move.w  (a2)+,d7                ; the slots' bytes
                lea     (a2,d7.w),a6            ; past the last slot
                movea.l (a2)+,a3                ; the first slot's first word
                move.w  (a2)+,d0
                move.w  (a2)+,d1
                move.w  sr,d6
                cmp.w   #SLOT_R+2,d7
                bne.s   .many
                move.w  d6,d7
                or.w    #$0700,d7
                move.w  d7,sr
                move.w  d0,(a3)
                move.w  d1,TWS_ROWL-TWS_FIRST(a3)
                move.w  d6,sr
                bra.s   .done
.many:          ori.w   #$0700,sr
                move.w  d0,(a3)
                move.w  d1,TWS_ROWL-TWS_FIRST(a3)
.slot:          movea.l (a2)+,a3
                move.w  (a2)+,(a3)
                move.w  (a2)+,TWS_ROWL-TWS_FIRST(a3)
                cmpa.l  a6,a2
                bne.s   .slot
                move.w  d6,sr
.done:          movem.l (sp)+,d6-d7/a3/a6
                addq.l  #4,a2                   ; the 0 after the last
                jmp     (a2)
                .if     YMXR_DEFER
; The same where the model has a start pending: a slot whose address has
; bit 0 set has the vector and two first words (ymxr_ppend).
ymxr_pfirstp:   movea.l (sp)+,a2
                addq.l  #2,a2                   ; past the slots' bytes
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
; values after its two words: the address of the fine frame value, then
; the fine and the coarse, into the frame values and the immediates of
; writes 4 and 5. d0 to d2, d5, a1 and a2 clobbered.
ymxr_pfirstc:   movea.l (sp)+,a2
                movem.l d6-d7/a3/a5-a6,-(sp)
                move.w  (a2)+,d7                ; the slots' bytes
                lea     (a2,d7.w),a6            ; past the last slot
                movea.l (a2)+,a3                ; the first slot's first word
                move.w  (a2)+,d0
                move.w  (a2)+,d1
                movea.l (a2)+,a5                ; its fine frame value
                move.b  (a2)+,d2
                move.b  (a2)+,d5
                move.w  sr,d6
                cmp.w   #SLOT,d7
                bne.s   .many
                move.w  d6,d7
                or.w    #$0700,d7
                move.w  d7,sr
                move.w  d0,(a3)
                move.w  d1,TWS_ROWL-TWS_FIRST(a3)
                move.b  d2,(a5)
                move.b  d5,FV_STRIDE(a5)
                move.b  d2,TWS_W4-TWS_FIRST(a3)
                move.b  d5,TWS_W5-TWS_FIRST(a3)
                move.w  d6,sr
                bra.s   .done
.many:          ori.w   #$0700,sr
                move.w  d0,(a3)
                move.w  d1,TWS_ROWL-TWS_FIRST(a3)
                move.b  d2,(a5)
                move.b  d5,FV_STRIDE(a5)
                move.b  d2,TWS_W4-TWS_FIRST(a3)
                move.b  d5,TWS_W5-TWS_FIRST(a3)
.cslot:         movea.l (a2)+,a3
                move.w  (a2)+,(a3)
                move.w  (a2)+,TWS_ROWL-TWS_FIRST(a3)
                movea.l (a2)+,a5
                move.b  (a2),(a5)
                move.b  (a2)+,TWS_W4-TWS_FIRST(a3)
                move.b  (a2),FV_STRIDE(a5)
                move.b  (a2)+,TWS_W5-TWS_FIRST(a3)
                cmpa.l  a6,a2
                bne.s   .cslot
                move.w  d6,sr
.done:          movem.l (sp)+,d6-d7/a3/a5-a6
                addq.l  #4,a2                   ; the 0 after the last
                jmp     (a2)
                .if     YMXR_DEFER
; The same where the model has a start pending (ymxr_pfirstp). a3
; kept.
ymxr_pfirstcp:  movea.l (sp)+,a2
                addq.l  #2,a2                   ; past the slots' bytes
                move.l  a3,-(sp)
                move.w  sr,-(sp)
                ori.w   #$0700,sr
.slot:          move.l  (a2)+,d0
                beq.s   .end
                movea.l d0,a1
                lsr.b   #1,d0
                bcs.s   .pend
                move.w  (a2)+,(a1)
.imm:           move.w  (a2)+,TWS_ROWL-TWS_FIRST(a1)
                movea.l (a2)+,a3                ; the fine frame value
                move.b  (a2),TWS_W4-TWS_FIRST(a1)
                move.b  (a2)+,(a3)
                move.b  (a2),TWS_W5-TWS_FIRST(a1)
                move.b  (a2)+,FV_STRIDE(a3)
                bra.s   .slot
.pend:          bsr.w   ymxr_ppend
                bra.s   .imm
.end:           move.w  (sp)+,sr
                movea.l (sp)+,a3
                jmp     (a2)
                .endif
                .endif
                .else
                movem.l d6-d7/a1/a6,-(sp)
                lea     ymxr_timers(pc),a6
                lea     ymxr_slots(pc),a1
                moveq   #0,d2                   ; the effect
.each:          btst    d2,WS_EFFECTS(a0)
                beq.w   .next
                movea.w (a6),a5
                movea.l (a5),a5                 ; the running handler
                lea     ymxr_at_synced(pc),a3
                move.w  d2,d0
                add.w   d0,d0
                adda.w  (a3,d0.w),a3            ; the effect's handler of a
                cmpa.l  a3,a5                   ; target of a sync
                bne.s   .next
                lea     TWS_FIRST(a3),a3
                move.l  a3,(a1)+                ; SLOT_FIRST
                lea     ymxr_sdisp(pc),a5
                moveq   #0,d0
                move.b  32(a5,d2.w),d0          ; its voice
                moveq   #0,d1
                move.b  10(a4,d0.w),d1          ; the row's length less 1
                add.w   d1,d1
                move.w  (a5,d1.w),d6            ; its displacement
                tst.b   36(a5,d2.w)             ; a start since the frame before:
                sf      36(a5,d2.w)             ; the row's length, in d1
                bne.s   .first
                .if     YMXR_DEFER
                move.w  d2,d5
                mulu    #FX_SIZE,d5
                lea     WS_FX(a0),a3
                tst.b   FX_PENDING(a3,d5.w)     ; a start pending: the row's
                bne.s   .first
                .endif
                move.b  14(a4,d0.w),d1          ; the current length less 1
                add.w   d1,d1
.first:         move.w  (a5,d1.w),(a1)+         ; SLOT_F
                move.w  d6,(a1)+                ; SLOT_R
                .if     YMXR_MAP
; The voice's frame values, in a tune that copies from frame.
                tst.b   WS_EFFECTS(a0)          ; copy from frame
                bpl.s   .nofv
                moveq   #0,d5
                move.b  40(a5,d0.w),d5          ; ymxr_sfvat
                lea     ymxr_fv(pc),a3
                adda.w  d5,a3
                move.l  a3,(a1)+                ; SLOT_FV
                lea     ymxr_sfv(pc),a3
                add.w   d0,d0
                move.b  (a3,d0.w),(a1)+         ; SLOT_FINE
                move.b  1(a3,d0.w),(a1)+        ; SLOT_COARSE
                lsr.w   #1,d0
                addq.w  #8,d0
                bclr    d0,d4                   ; its frame values written here
                bra.s   .next
.nofv:          addq.l  #SLOT-SLOT_FV,a1
                .endif
.next:          addq.l  #8,a6
                addq.w  #1,d2
                cmp.w   #4,d2
                bne.w   .each
; The stores, at level 7 from the move into SR that raises the level to
; the move that restores it.
                move.l  a1,d7
                lea     ymxr_slots(pc),a1
                sub.l   a1,d7                   ; the slots' bytes
                beq.w   .done
                movea.l (a1)+,a3                ; the first slot's first word
                move.w  (a1)+,d0
                move.w  (a1)+,d1
                .if     YMXR_MAP
                movea.l (a1)+,a5                ; its fine frame value
                move.b  (a1)+,d2
                move.b  (a1)+,d5
                .endif
                move.w  sr,d6
                cmp.w   #SLOT,d7
                bne.s   .many
                move.w  d6,d7
                or.w    #$0700,d7
                .if     YMXR_MAP
                tst.b   WS_EFFECTS(a0)          ; copy from frame
                bmi.s   .copy
                .endif
                move.w  d7,sr
                move.w  d0,(a3)
                move.w  d1,TWS_ROWL-TWS_FIRST(a3)
                move.w  d6,sr
                bra.s   .done
                .if     YMXR_MAP
.copy:          move.w  d7,sr
                move.w  d0,(a3)
                move.w  d1,TWS_ROWL-TWS_FIRST(a3)
                move.b  d2,(a5)
                move.b  d5,FV_STRIDE(a5)
                move.b  d2,TWS_W4-TWS_FIRST(a3)
                move.b  d5,TWS_W5-TWS_FIRST(a3)
                move.w  d6,sr
                bra.s   .done
                .endif
; Two slots or more: the first out of registers, the rest out of the list.
.many:          lea     ymxr_slots(pc),a6
                adda.w  d7,a6                   ; past the last slot
                .if     YMXR_MAP
                tst.b   WS_EFFECTS(a0)
                bmi.s   .copies
                .endif
                ori.w   #$0700,sr
                move.w  d0,(a3)
                move.w  d1,TWS_ROWL-TWS_FIRST(a3)
.slot:          movea.l (a1)+,a3
                move.w  (a1)+,(a3)
                move.w  (a1)+,TWS_ROWL-TWS_FIRST(a3)
                .if     YMXR_MAP
                addq.l  #SLOT-SLOT_FV,a1
                .endif
                cmpa.l  a6,a1
                bne.s   .slot
                move.w  d6,sr
                bra.s   .done
                .if     YMXR_MAP
.copies:        ori.w   #$0700,sr
                move.w  d0,(a3)
                move.w  d1,TWS_ROWL-TWS_FIRST(a3)
                move.b  d2,(a5)
                move.b  d5,FV_STRIDE(a5)
                move.b  d2,TWS_W4-TWS_FIRST(a3)
                move.b  d5,TWS_W5-TWS_FIRST(a3)
.cslot:         movea.l (a1)+,a3
                move.w  (a1)+,(a3)
                move.w  (a1)+,TWS_ROWL-TWS_FIRST(a3)
                movea.l (a1)+,a5
                move.b  (a1),(a5)
                move.b  (a1)+,TWS_W4-TWS_FIRST(a3)
                move.b  (a1),FV_STRIDE(a5)
                move.b  (a1)+,TWS_W5-TWS_FIRST(a3)
                cmpa.l  a6,a1
                bne.s   .cslot
                move.w  d6,sr
                .endif
.done:          lea     ymxr_sfv(pc),a3
                movem.l (sp)+,d6-d7/a1/a6
                rts
                .endif

; Init's aim of each effect's call of ymxr_widestart that the link kept,
; and the arming's: ymxr_syncwide for a tune that syncs a voice, bit 7 of
; byte 10 of its bound tune (BINARIES.md 1.5), and otherwise ymxr_widestart,
; or ymxr_copywide for a tune that copies from frame, as ymxr_copyinit
; aims them, on every init; in the buffered player ymxr_bcopywide. a6
; the workspace; every register kept.
ymxr_syncaim:   movem.l d1-d2/d4/a1-a5,-(sp)
                lea     ymxr_widestart(pc),a3
                .if     YMXR_MAP
                tst.b   WS_EFFECTS(a6)          ; copy from frame
                bpl.s   .tune
                .if     YMXR_BUFFERED
                lea     ymxr_bcopywide(pc),a3
                .else
                lea     ymxr_copywide(pc),a3
                .endif
.tune:
                .endif
                movea.l WS_TUNE(a6),a1
                tst.b   TF_SYNC(a1)
                bpl.s   .aim
                lea     ymxr_syncwide(pc),a3
.aim:           lea     ymxr_frame(pc),a4
                lea     ymxr_overs(pc),a2
                moveq   #3,d2
.each:          move.w  (a2)+,d4
                btst    d2,ymxr_k_effect+1(pc)
                beq.s   .next
                lea     (a4,d4.w),a1            ; the effect's head
                lea     WIDEN_CALL(a1),a1
                move.l  a3,d1
                sub.l   a1,d1
                move.w  d1,(a1)
.next:          dbra    d2,.each
                .if     YMXR_DEFER
                lea     ymxr_arm_wide+2(pc),a1  ; the arming's (deferred.S)
                move.l  a3,d1
                sub.l   a1,d1
                move.w  d1,(a1)
                .endif
; And the counted start's branch to the vector's write at ymxr_syncenv
; for a tune that syncs a voice, and otherwise at the write.
                lea     ymxr_waimed(pc),a3
                movea.l WS_TUNE(a6),a1
                tst.b   TF_SYNC(a1)
                bpl.s   .env
                lea     ymxr_syncenv(pc),a3
.env:           lea     ymxr_wenv+2(pc),a1
                move.l  a3,d1
                sub.l   a1,d1
                move.w  d1,(a1)
; And each effect's call of the place's reset of several columns, and
; with the lookup in its call of the reset of a cut, at ymxr_syncreset
; and ymxr_syncxreset for a tune that syncs a voice, and otherwise at
; ymxr_widereset and ymxr_xreset, ymxr_bxreset in the buffered player.
                lea     ymxr_widereset(pc),a3
                .if     YMXR_MAP
                .if     YMXR_BUFFERED
                lea     ymxr_bxreset(pc),a5
                .else
                lea     ymxr_xreset(pc),a5
                .endif
                .endif
                movea.l WS_TUNE(a6),a1
                tst.b   TF_SYNC(a1)
                bpl.s   .resets
                lea     ymxr_syncreset(pc),a3
                .if     YMXR_MAP
                lea     ymxr_syncxreset(pc),a5
                .endif
.resets:        lea     ymxr_resets(pc),a2
                moveq   #3,d2
.reset:         btst    d2,ymxr_k_effect+1(pc)
                beq.s   .rnext
                move.w  (a2),d4                 ; the site of the reset
                lea     (a4,d4.w),a1
                lea     WCALL-1(a1),a1
                move.l  a3,d1
                sub.l   a1,d1
                move.w  d1,(a1)
                .if     YMXR_MAP
                lea     (a4,d4.w),a1
                lea     XCALL-1(a1),a1
                move.l  a5,d1
                sub.l   a1,d1
                move.w  d1,(a1)
                .endif
.rnext:         lea     RES_SIZE(a2),a2
                dbra    d2,.reset
; And each effect's select site (effect.S, _sel): a bsr.w to the effect's
; entry of ymxr_ssel and a bne.s to _done for a tune that syncs a voice,
; and otherwise the two instructions of the site.
                lea     ymxr_resets(pc),a2
                lea     ymxr_ssites(pc),a3
                moveq   #3,d2
.sel:           btst    d2,ymxr_k_effect+1(pc)
                beq.s   .snext
                move.w  (a2),d4                 ; the site of the reset, past
                lea     (a4,d4.w),a1            ; its opcode byte
                move.w  d2,d1
                lsl.w   #2,d1                   ; 4 bytes an effect
                suba.w  (a3,d1.w),a1            ; the select's site
                movea.l WS_TUNE(a6),a5
                tst.b   TF_SYNC(a5)
                bpl.s   .site
                move.w  #$6100,(a1)+            ; bsr.w
                lea     ymxr_ssel0(pc),a5
                adda.w  d1,a5                   ; the entry, 4 bytes an effect
                move.l  a5,d4
                sub.l   a1,d4
                move.w  d4,(a1)+
                move.w  2(a3,d1.w),(a1)         ; bne.s _done
                bra.s   .snext
.site:          move.w  #$1202,(a1)+            ; move.b d2,d1
                move.l  #$C23C0007,(a1)         ; and.b #7,d1
.snext:         lea     RES_SIZE(a2),a2
                dbra    d2,.sel
                movem.l (sp)+,d1-d2/d4/a1-a5
                rts
                ENDPIECE synced_4
