; sync.S - the sync of a voice in a frame (SPEC.md 1.12, 4.4.1). It has the
; register steps of R0 to R5 for a tune that syncs a voice, the frame values
; of those registers, the sync lengths, the starts on a sync target, and the
; work of init for such a tune. The first part is in the block `sync`, which a
; link keeps if a tune of the song syncs a voice (doc/LINKER.md). Init aims a
; branch at it only for such a tune, so the frame of any other tune does not
; change.

                PIECE   sync_3
; The data of the sync, a byte each:
;
; - ymxr_sfv: the frame values of R0 to R5 after this row. That is the value
;   that the rows last set, masked to the width of the register, or 0 before a
;   row sets the column (SPEC.md 3.1.7, 4.1 step 4). The syncs of the frame
;   read them. In a tune that copies from frame, the frame also stores them
;   into ymxr_fv (copy.S).
; - ymxr_srow: columns 0 to 5 of the row, so that these are read only once.
; - ymxr_snew, at 6 from ymxr_srow: the sync length of the row less 1, for
;   voices A, B and C.
; - ymxr_slen, at 10 from ymxr_srow: the current sync length of each voice,
;   less 1, which the syncs of the frame read (SPEC.md 1.12.2, 4.4.1).
                .even
ymxr_sfv:       dc.b    0,0,0,0,0,0
ymxr_srow:      dc.b    0,0,0,0,0,0
ymxr_snew:      dc.b    0,0,0,0
ymxr_slen:      dc.b    0,0,0,0
; The voices whose period a target writes, for targets 0 to 27 (SPEC.md 2.1).
; Bit 0 is voice A, and bit 2 voice C. Targets 0 to 13 are also the registers,
; for the first register of a handler (SBUSY).
ymxr_svoice:    dc.b    1,1,2,2,4,4,0,0,0,0,0,0,0,0     ; setR0 to setR13
                dc.b    1,2,4,1,2,4,0,0,0,0,0           ; 14 to 24
                dc.b    1,2,4                           ; 25 to 27
                .even

; SVOICE: reads the fine and the coarse column of voice \v from the row, and
; its sync length. Init writes these read sites like those of the frame
; (ymxr_col). Their labels are \p and the column.
;
; - The two bytes go to ymxr_srow, at \ro and \ro + 1 from a4.
; - For each column that the row sets, the frame value goes to ymxr_sfv, at
;   \ro and \ro + 1 from a3. That of the coarse column is masked to four bits.
;   If \mark is 1, the bit of the voice is then also set in bits 10 to 8 of
;   d4, with bit 8 for voice A (SFV).
; - If bit 5 of the coarse column is 1, the row syncs the voice, and its bit
;   is set in d4. This is read on every row (1.12.1).
; - The sync length less 1 goes to ymxr_snew, also on every row. In a tune
;   with sync length columns (version 15, or version 16 with bit 14 of the
;   word at 10) it comes from the column of the voice, and otherwise from bit
;   4 of the coarse column (1.12.2). The site is \p\len, and its mask comes
;   after it (ymxr_syncinit).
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
                move.b  d1,6+\v(a4)             ; ymxr_snew
                .endm

; SVOICES: the voices of a row in the player with a ring of rows, from the read
; sites \p. \regs is the label of the register steps of play. a0 is the
; workspace.
;
; - \{p}voices is the read itself (SVOICE). d0 to d2 and d4 are clobbered.
; - The advance goes to \{p}adv, with the slot at a2 and the row at a1. It keeps
;   the data at ymxr_sfv from row to row, and copies it into the slot. The
;   current sync lengths there are those of the row before.
; - Play goes to \{p}again if a host has changed the row at a1. It reads the
;   voices again, over the data in the slot.
; - \regs begins with the data of the slot: ymxr_sfv is at a3, ymxr_srow at a4,
;   and d4 has the voices.
                .macro  SVOICES p,regs,m
                .if     ^^defined YMXR_RHYME
\{p}voices:     RH_PREPARE
                .else
\{p}voices:     SVOICE  \p,_0,_1,_l0,0,0,\m
                SVOICE  \p,_2,_3,_l1,1,2,\m
                SVOICE  \p,_4,_5,_l2,2,4,\m
                .endif
                rts
\{p}adv:        lea     ymxr_sfv(pc),a3
                lea     ymxr_srow(pc),a4
                moveq   #0,d4
                bsr.w   \{p}voices
                lea     BS_CODE+SR_BASE(a2),a5
                movem.l (a3),d0-d3/d5
                movem.l d0-d3/d5,(a5)
                move.w  d4,SR_BITS(a5)
                move.w  a2,d0                   ; SR_SKIP is the low word of
                addq.w  #BS_WORDS,d0            ; the address after R0 to R5
                sub.w   d0,SR_SKIP(a5)
                bsr.w   ymxr_sdisps
                SLEN
                rts
\{p}again:      lea     SR_BASE(a1),a3
                lea     SR_SROW(a3),a4
                move.w  SR_BITS(a3),d4
                clr.w   SR_SKIP(a3)             ; the block has R6 to R13
                bsr.w   \{p}voices
                move.w  d4,SR_BITS(a3)
                bra.w   ymxr_frow
                dc.w    \{p}adv-\regs,\{p}again-\regs   ; for init
\regs:          movea.l WS_ROWAT(a0),a3
                lea     SR_BASE(a3),a3
                lea     SR_SROW(a3),a4
                move.w  SR_BITS(a3),d4
                .endm

; SBUSY: removes from d4 the voices whose period effect \i is writing now
; (4.4.1). That is so if its timer runs and its running handler writes a
; register of the period. The first register of the handler selects the voice
; (ymxr_svoice). The target in the record can be that of a start which is
; still deferred, or of a row without a start (5.2.1).
;
; The player without the ring finds the handler through \vec, the vector of
; the timer. The register is at TICK_SEL. In a square and in a source of one
; row it is at SQ_SEL, after the opcode of a move.l. a5 is clobbered. In a tune
; with a pitch source on the effect, init writes a call over the read of \vec
; (pitch.S, PITCHVOICE).
;
; The buffered player does not read the timer. It reads the select in the
; record of the effect, which includes the effects of this frame. That select
; is in bits 2 to 0 for every timer, so the mask for Timer C is also $07
; (effect.S, _stop). With the lookup, the list of cut changes in the record is
; resolved first (buffer.S, ymxr_bres). The register is in FX_BSEL, and a5 is
; ymxr_svoice. The player with a ring of rows reads the timer, as the one
; without the ring does.
                .macro  SBUSY   i,fx,ctrl,mask,p,n,vec
                btst    #\i,WS_EFFECTS(a0)
                beq.s   .no\~
                .if     YMXR_CODED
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
                .else
                move.b  \ctrl.w,d0
                .endif
\{p}\{n}        equ     *                     ; the mask: 0 without a claim
                and.b   #\mask,d0
                beq.s   .no\~
                moveq   #0,d0
                .if     YMXR_CODED
                move.b  \fx+FX_BSEL(a0),d0
                .else
                movea.l \vec.w,a5
                .if     YMXR_PERF
                WBASE   a5
                .endif
                move.b  TICK_SEL(a5),d0
                cmp.w   #$21FC,SQ_SEL-2(a5)
                bne.s   .reg\~
                move.b  SQ_SEL(a5),d0
\{p}v\{n}       equ     *
.reg\~:         lea     ymxr_svoice(pc),a5
                .endif
                cmp.w   #28,d0
                bcc.s   .no\~
                move.b  (a5,d0.w),d0
                not.b   d0
                and.b   d0,d4
.no\~:
                .endm

; SAMEBUSY: an error if a test of effect \n is not as long as the first one,
; from its mask to ymxr_svoice. The code for a pitch source returns past that
; part of each (pitch.S, PITCHVOICE).
                .macro  SAMEBUSY n
                .if     (ymxr_sbusyv\n-ymxr_sbusy\n)<>(ymxr_sbusyv_0-ymxr_sbusy_0)
                .error  "SBUSY of a frame has another length for one of the effects"
                .endif
                .if     (ymxr_tbusyv\n-ymxr_tbusy\n)<>(ymxr_sbusyv_0-ymxr_sbusy_0)
                .error  "SBUSY with copy from frame has another length than without"
                .endif
                .endm

; SLEN: makes the sync lengths of the row current for the syncs of the frame,
; by a copy from ymxr_snew to ymxr_slen, at a4 (1.12.2, 4.4.1). It comes after
; ymxr_sfirst, which still reads the old ones. A tick does not read either.
                .macro  SLEN
                move.w  6(a4),10(a4)
                move.b  8(a4),12(a4)
                .endm

; SSYNC: syncs the voices that are left in d4 after the tests of the effects
; (1.12.3). SYNC1 does them one after the other, in the order A, B, C. Each
; sync is at level 7, and a tick can come between two of them (4.2.1). The
; frame values are at a3, \stride bytes apart. \p begins the labels of the
; masks in the four tests, which the claims write (ticks.S, SELBUSY).
;
; The buffered player appends a call of ymxr_psync to the code of the frame at
; a6, followed by the values of each voice, as SYNC1 appends them, and -1.
                .macro  SSYNC   stride,p
                tst.b   d4
                beq.w   .done\~
                .if     YMXR_CODED
                lea     ymxr_svoice(pc),a5
                .endif
                SBUSY   0,WS_FX,$FFFFFA19,$07,\p,_0,$134
                SBUSY   1,WS_FX+FX_SIZE,$FFFFFA1D,$07,\p,_1,$110
                SBUSY   2,WS_FX+FX_SIZE+FX_SIZE,$FFFFFA1B,$07,\p,_2,$120
                .if     YMXR_CODED
                SBUSY   3,WS_FX+FX_SIZE+FX_SIZE+FX_SIZE,$FFFFFA1D,$07,\p,_3,$114
                .else
                SBUSY   3,WS_FX+FX_SIZE+FX_SIZE+FX_SIZE,$FFFFFA1D,$70,\p,_3,$114
                .endif
                tst.b   d4
                beq.w   .done\~
                .if     YMXR_CODED
                ECALL   ymxr_psync
                SYNC1   0,\stride
                SYNC1   1,\stride
                SYNC1   2,\stride
                move.w  #-1,(a6)+
                .else
                SYNC1   0,\stride
                SYNC1   1,\stride
                SYNC1   2,\stride
                .endif
.done\~:
                .endm

; SYNC1: syncs voice \v if bit \v of d4 is 1 (1.12.3). It uses the current
; sync length and the frame values of the voice, and puts the registers and
; the values in d0 to d3 and a5 for ymxr_ssync. a2 is the select register. d0
; to d2 and a5 are clobbered.
;
; The buffered player appends the values of the voice at a6 instead: the
; number of bytes of pads to skip, as in a5, and then d0 and d1. ymxr_psync
; makes d2 and d3 from these at play. d0 and d1 are clobbered.
                .macro  SYNC1   v,stride
                btst    #\v,d4
                beq.s   .no\~
                .if     YMXR_CODED
                moveq   #PADS,d1
                sub.b   10+\v(a4),d1            ; the pads to leave out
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
                sub.b   10+\v(a4),d1            ; the pads to leave out
                lsl.w   #3,d1                   ; 8 bytes a pad, PAD
                movea.w d1,a5
                move.l  #(2*\v+1)<<24,d3        ; the coarse register and 0
                move.l  #(2*\v)<<24|$0200,d2    ; the fine register and 2
                move.l  d3,d0
                movep.w (2*\v+1)*\stride(a3),d0 ; the coarse, bits 15 to 8
                move.l  #(2*\v)<<24,d1
                movep.w 2*\v*\stride(a3),d1     ; the fine, bits 15 to 8
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                bsr.w   ymxr_ssync
                move.w  (sp)+,sr
                move.l  (sp)+,d3
                .endif
.no\~:
                .endm

; SFV: stores the frame values after the row in ymxr_fv, FV_STRIDE bytes a
; register, in step 1 of 4.4.1. It does so for the voices in bits 10
; to 8 of d4, whose period the row sets. A voice with a running handler for a
; sync target is not among them, because ymxr_sfirst has stored its two. a3 is
; ymxr_sfv. The buffered player stores them in ymxr_afv, and appends the
; writes to the code of the frame (emits.S, EFV). d0 and a5 are clobbered.
                .macro  SFV
                move.w  d4,d0
                and.w   #$0700,d0
                .if     YMXR_CODED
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

; STONE: writes the period of a voice that was not synced, from the row in
; ymxr_srow at \ro and \ro + 1 from a4, as TONE does (columns.S). If \copy is
; 1, it only writes a register whose bit in d3 is 0, as KTONE does (columns.S,
; KBIT). The buffered player appends the values to the register block at a3.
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

; ymxr_sregs: the register steps of R0 to R5 for a tune that syncs a voice
; (4.4, 4.4.1). Only for such a tune, init replaces the first read of
; ymxr_regs by a branch to here. a0 is the workspace, a1 the row and a2 the
; select register. d0 to d5 and a3 to a5 are clobbered.
;
; In the buffered player, that branch replaces the lea of the register block
; (play.S). a2 is then the slot, and a6 the end of its code. The sync is
; appended to the code. The voices without a sync go to the register block at
; a3, with its count in d3, as in the normal register steps.
                .if     YMXR_ROWS
; ymxr_sdisps: the displacements into the pads of the current sync length and
; of that of the row, for each voice. a4 is ymxr_srow and a5 the data of the
; slot. d0, d1 and a3 are clobbered.
ymxr_sdisps:    lea     ymxr_spads(pc),a3
                moveq   #0,d0
                move.b  10+0(a4),d0
                add.b   d0,d0
                move.w  (a3,d0.w),SR_DISP+(4*0)(a5)
                move.b  6+0(a4),d0
                add.b   d0,d0
                move.w  (a3,d0.w),SR_DISP+(4*0)+2(a5)
                move.b  10+1(a4),d0
                add.b   d0,d0
                move.w  (a3,d0.w),SR_DISP+(4*1)(a5)
                move.b  6+1(a4),d0
                add.b   d0,d0
                move.w  (a3,d0.w),SR_DISP+(4*1)+2(a5)
                move.b  10+2(a4),d0
                add.b   d0,d0
                move.w  (a3,d0.w),SR_DISP+(4*2)(a5)
                move.b  6+2(a4),d0
                add.b   d0,d0
                move.w  (a3,d0.w),SR_DISP+(4*2)+2(a5)
                rts
; The displacements of ymxr_sdisp, near this code.
ymxr_spads:     dc.w    TWS_D1,TWS_D1-(1*TPAD),TWS_D1-(2*TPAD),TWS_D1-(3*TPAD)
                dc.w    TWS_D1-(4*TPAD),TWS_D1-(5*TPAD),TWS_D1-(6*TPAD),TWS_D1-(7*TPAD)
                dc.w    TWS_D1-(8*TPAD),TWS_D1-(9*TPAD),TWS_D1-(10*TPAD),TWS_D1-(11*TPAD)
                dc.w    TWS_D1-(12*TPAD),TWS_D1-(13*TPAD),TWS_D1-(14*TPAD),TWS_D1-(15*TPAD)
                .endif
                .if     ^^defined YMXR_RHYME
                RH_RECORDS
                .else
                .if     YMXR_ROWS
                SVOICES s,ymxr_sregs,0
                .else
ymxr_sregs:     lea     ymxr_sfv(pc),a3
                lea     ymxr_srow(pc),a4
                moveq   #0,d4                   ; the voices the row syncs
                SVOICE  s,_0,_1,_l0,0,0,0
                SVOICE  s,_2,_3,_l1,1,2,0
                SVOICE  s,_4,_5,_l2,2,4,0
                .endif
                ENDPIECE sync_3
; In a tune that starts a source on a sync target, the handlers for these
; targets get the values of this row. This is in the block of those handlers.
                PIECE   synced_7
                bsr.w   ymxr_sfirst
                ENDPIECE synced_7
                PIECE   sync_8
                SLEN
                SSYNC   1,ymxr_sbusy
                .if     YMXR_CODED
                lea     BS_WORDS(a2),a3
                moveq   #0,d3
                .endif
                STONE   0,0,$0000,$0100,0,1,0
                STONE   1,2,$0200,$0300,2,3,0
                STONE   2,4,$0400,$0500,4,5,0
                .if     YMXR_ROWS
                movea.l WS_ROWAT(a0),a1         ; R6 to R13, in the block
                move.w  SR_BASE+SR_SKIP(a1),d1
                lea     BS_COUNT-BS_CODE(a1),a1
                move.w  (a1)+,d0
                adda.w  d1,a1
                add.w   d1,d0                   ; -6 times the other words
                add.w   d1,d0
                add.w   d1,d0
                bra.w   ymxr_bjump
                .else
                bra.w   ymxr_noise
                .endif

                .endif
; ymxr_ssync: the sync of one voice (1.12.3), at level 7. a2 is the select
; register, and d2 is clobbered. The writes are
;
; - 1: 2 to the fine register, from d2
; - 2: 0 to the coarse register, from d3, 16 cycles later
; - 3: 15 to the coarse register, which is still selected, 2n steps after
;   write 1. Between 2 and 3 are the pads for the sync length, of two steps
;   each. The jump skips a5 bytes of them (ticks.S, SPADS).
; - 4: the fine register and its value, from d1
; - 5: the coarse register and its value, from d0
;
; A step is 32 cycles. SSYNC_STEP1 to SSYNC_STEP3 are nops that set the length
; of the gaps, like SYNC_STEP1 to SYNC_STEP3 in a tick (ticks.S). A move of a
; register to the chip is 16 cycles on the bus of the ST, and the move of 15
; is 20. Writes 1 and 2 are therefore 16 cycles apart, and writes 2 and 3 are
; 64n - 16.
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

                .if     YMXR_CODED
; ymxr_psync: the sync of a frame at play (SSYNC). The code of the frame calls
; it, with the values of each voice after the call, as SYNC1 appends them, and
; -1 after the last one. For each voice it makes d3 and d2 from the registers
; in d0 and d1, with the values 0 and 2, and calls ymxr_ssync at level 7. A
; tick can come between two voices. It returns after the values. d0 to d3, a1
; and a2 are clobbered.
ymxr_psync:     movea.l (sp)+,a1
                move.l  a5,-(sp)
                lea     YM_SELECT.w,a2
.voice:         move.w  (a1)+,d1                ; the pads to leave out, or
                bmi.s   .end                    ; -1 past the last voice
                movea.w d1,a5
                move.l  (a1)+,d0                ; the coarse register and value
                move.l  (a1)+,d1                ; the fine register and value
                move.l  d0,d3
                clr.w   d3                      ; the coarse register and 0
                move.l  d1,d2
                move.w  #$0200,d2               ; the fine register and 2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                bsr.w   ymxr_ssync
                move.w  (sp)+,sr
                bra.s   .voice
.end:           movea.l (sp)+,a5
                jmp     (a1)
                .endif

                .if     YMXR_MAP
                ENDPIECE sync_8
; The block copysync, which a link keeps for a song that both copies from
; frame and syncs a voice (doc/LINKER.md).
;
; ymxr_skregs: the register steps of R0 to R5 for such a tune (play.S,
; ymxr_csteps). Only for such a tune, init replaces the first read of
; ymxr_csteps by a branch to here. d3 has the registers that the ticks of copy
; from frame write, and the frame does not write these.
;
; A tick of copy from frame reads the frame values in ymxr_fv (copy.S). Those
; of a voice with a handler for a sync target change together with the first
; word of that handler (ymxr_sfirst), and the others in step 1 of SPEC.md
; 4.4.1. In the buffered player the registers are in the high word of d3 and
; the count of the register block in its low word, and the frame values are in
; ymxr_afv (play.S, ymxr_cregs).
                PIECE   copysync_1
                .if     ^^defined YMXR_RHYME
                RH_REGS
                .else
                .if     YMXR_ROWS
                SVOICES t,ymxr_skregs,1
                .else
ymxr_skregs:    lea     ymxr_sfv(pc),a3
                lea     ymxr_srow(pc),a4
                moveq   #0,d4
                SVOICE  t,_0,_1,_l0,0,0,1
                SVOICE  t,_2,_3,_l1,1,2,1
                SVOICE  t,_4,_5,_l2,2,4,1
                .endif
                ENDPIECE copysync_1
; The handlers for a sync target get the values of this row, as in ymxr_sregs,
; here with the frame values of their voices.
                PIECE   synced_9
                bsr.w   ymxr_sfirst
                ENDPIECE synced_9
                PIECE   copysync_5
                SLEN
                SSYNC   1,ymxr_tbusy
                .if     YMXR_CODED=0
                SAMEBUSY _0
                SAMEBUSY _1
                SAMEBUSY _2
                SAMEBUSY _3
                .endif
                SFV
                .if     YMXR_CODED
                lea     BS_WORDS(a2),a3         ; the register block
                .endif
                .if     YMXR_DEFER
ymxr_cstone0    equ     *                       ; ymxr_cvoice: bra.w
                .endif
                STONE   0,0,$0000,$0100,0,1,1
                STONE   1,2,$0200,$0300,2,3,1
                STONE   2,4,$0400,$0500,4,5,1
                .if     YMXR_CODED
                lea     ymxr_afv(pc),a4         ; the frame values (play.S)
                .else
                lea     ymxr_fv(pc),a3
                .endif
                bra.w   ymxr_cnoise
; The read sites of these steps: columns 0 to 5, like ymxr_kreads for the
; steps of copy from frame, and then the sites of the sync lengths and their
; masks.
ymxr_treads:    dc.w    t_0-ymxr_frame+2,t_1-ymxr_frame+2,t_2-ymxr_frame+2
                dc.w    t_3-ymxr_frame+2,t_4-ymxr_frame+2,t_5-ymxr_frame+2
ymxr_tlreads:   dc.w    t_l0-ymxr_frame+2,t_l1-ymxr_frame+2,t_l2-ymxr_frame+2
                dc.w    t_l0m-ymxr_frame+2,t_l1m-ymxr_frame+2,t_l2m-ymxr_frame+2
                ENDPIECE copysync_5
                .endif
                PIECE   sync_4
                .endif

                .if     YMXR_BUFFERED|YMXR_MAP
; ymxr_syncfix: the work of init before it writes the read sites of the frame.
; An earlier tune that syncs a voice has a branch in the register steps. In the
; buffered player it replaced the lea of the register block (play.S), which is
; put back here. In a tune that copies from frame it replaced the first read of
; ymxr_csteps, whose opcode is put back, because ymxr_col finds the register of
; the read in it. The branch in the plain register steps does not need this:
; ymxr_col reads it as a move into d1, and the read was one. a6 is the
; workspace. Every register is kept.
ymxr_syncfix:   move.l  a5,-(sp)
                .if     YMXR_CODED
                lea     ymxr_regs(pc),a5
                move.l  #$47EA0000|BS_WORDS,(a5) ; lea BS_WORDS(a2),a3
                .endif
                .if     YMXR_ROWS
                lea     ymxr_regs(pc),a5
                move.l  #$22680000|WS_ROWAT,(a5) ; movea.l WS_ROWAT(a0),a1
                lea     ymxr_bvoices(pc),a5
                move.w  #$4E75,(a5)             ; rts
                lea     ymxr_bagain(pc),a5
                move.l  #$60000000+((ymxr_frow-ymxr_bagain-2)&$FFFF),(a5) ; bra.w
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
                .endif

; ymxr_syncinit: the work of init after it has written the read sites of the
; frame (SPEC.md 4.1 step 4). It clears the frame values of R0 to R5 and the
; sync lengths, and writes the read sites of this block. That happens on every
; init, so a subtune of a set starts in the same way as alone.
;
; If the tune syncs a voice, which is bit 7 of byte 10 in the bound tune
; (BINARIES.md 1.5), it writes the branch over the first read of the register
; steps, or over that of ymxr_csteps if the tune copies from frame. a0 is the
; payload of the table, d3 is the stride, a4 is ymxr_frame and a6 the
; workspace. Every register is kept.
ymxr_syncinit:  movem.l d0-d4/a1/a3/a5,-(sp)
                lea     ymxr_sfv(pc),a3
                moveq   #20-1,d0
.clear:         clr.b   (a3)+
                dbra    d0,.clear
                .if     YMXR_MAP
                ENDPIECE sync_5
                .else
                ENDPIECE sync_8
                .endif
; If the tune starts a source on a sync target: clears the voice and the start
; mark of each effect (ymxr_sv), and writes the read sites for the sync at a
; start (ymxr_srds). This is in the block of those handlers.
                PIECE   synced_11
                lea     ymxr_sv(pc),a3
                clr.l   (a3)+
                clr.l   (a3)
                .if     YMXR_ROWS=0
                lea     ymxr_ureads(pc),a3
                bsr.w   .sites
                .endif
                ENDPIECE synced_11
                PIECE   sync_10
                .if     ^^defined YMXR_RHYME
                .else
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
                .if     YMXR_ROWS
                lea     ymxr_bvoices(pc),a1     ; the advance's branch to the
                move.w  #$6000,(a1)+            ; voices of the row, and that
                move.w  -4(a3),d0               ; of play after a change by a
                bsr.s   .voices                 ; host
                lea     ymxr_bagain+2(pc),a1
                move.w  -2(a3),d0
                bsr.s   .voices
                .endif
.done:          movem.l (sp)+,d0-d4/a1/a3/a5
                rts
                .if     YMXR_ROWS
.voices:        ext.l   d0
                add.l   a3,d0
                sub.l   a1,d0
                move.w  d0,(a1)
                rts
                .endif
; .sites: writes one list of read sites. a3 is the list, which has the offsets
; of the displacement words. d0 to d2, d4, a1 and a5 are clobbered.
;
; First come six sites for columns 0 to 5, then three for the sync lengths,
; and then their masks. If the table has sync length columns, bit 6 of byte 10
; is set in the bound tune (BINARIES.md 1.1). These columns are the last three
; of the table, or come before the bar column if bit 4 of that byte is set,
; and the mask is 15. Otherwise the site becomes a move of the coarse column
; and a shift of its bit 4 to bit 0, and the mask is 1 (SPEC.md 1.12.2).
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

; The read sites of this block: columns 0 to 5, like ymxr_reads for the frame,
; and then the sites of the sync lengths and their masks.
                .if     ^^defined YMXR_RHYME
                .else
ymxr_sreads:    dc.w    s_0-ymxr_frame+2,s_1-ymxr_frame+2,s_2-ymxr_frame+2
                dc.w    s_3-ymxr_frame+2,s_4-ymxr_frame+2,s_5-ymxr_frame+2
                dc.w    s_l0-ymxr_frame+2,s_l1-ymxr_frame+2,s_l2-ymxr_frame+2
                dc.w    s_l0m-ymxr_frame+2,s_l1m-ymxr_frame+2,s_l2m-ymxr_frame+2
                .endif
                .if     YMXR_MAP
                ENDPIECE sync_7
                .else
                ENDPIECE sync_10
                .endif

; SECOND: copies the second place of the handler at a5 from TWC_PTR2 to the
; move for the coarse value, TWS_P2. With YMXR_PCREL that is a displacement,
; which is TWS_K2 larger there (ticks.S, TICKW). d4 is clobbered.
                .macro  SECOND
                .if     YMXR_PCREL
                move.w  TWC_PTR2(a5),d4
                add.w   #TWS_K2,d4
                move.w  d4,TWS_P2(a5)
                .else
                move.l  TWC_PTR2(a5),TWS_P2(a5)
                .endif
                .endm

; The block for the handler of a sync target (handlers.S). A link keeps it for
; a song that starts a source on one. It has the start for such a target, and
; the routine with which init aims the calls of each effect at it.
                PIECE   synced_4
; ymxr_syncwide: the start of a source of several columns in a tune that syncs
; a voice. Only for such a tune, init aims the call of ymxr_widestart in each
; effect, and that in a deferred start, at this routine.
;
; A start on a sync target uses the counted handler for two columns with the
; sync at its head, for every shape of source of two columns. The offsets of
; that handler are those of TWC. The source is copy from frame, with its frame
; values, or a source with rows, whose R is read from its header.
;
; Every other start goes to ymxr_widestart, or in a tune that copies from
; frame to ymxr_copywide. That includes a deferred one: a start on a sync
; target is never deferred (SPEC.md rule 2(k)), so the target in the mirror
; (4.8) is below 25. The registers are those of ymxr_widestart. a3 and d5 are
; clobbered before it.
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
                .if     YMXR_CODED
                bmi.w   ymxr_bcopywide          ; buffer.S
                .else
                bmi.w   ymxr_copywide
                .endif
                .endif
                bra.w   ymxr_widestart
.sync:
                .if     YMXR_CODED
; The buffered player saves the effect and the slot, as ymxr_widestart does.
; It stores the voice and the start mark of the effect. It also stores the
; address in the code of the frame at which the call of this start will come.
; ymxr_syncenv later aims that call at ymxr_pws, which writes the head of the
; handler at play.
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
                move.l  d4,d6                   ; keep it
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
; Copy from frame is a source of one row, at row 0. Its columns are the frame
; values of the registers of the target (copy.S, ymxr_copystart).
                .if     YMXR_CODED
; The buffered player appends the call of ymxr_pwsc and its values, for the
; writes of ymxr_shead and ymxr_scopy. The values are the handler, the
; displacement for the current sync length of the voice, the fine register 2v,
; the frame values of 2v and 2v + 1 (ymxr_afv), a 0 byte, the two places, and
; the address of the vector as a word. In the model, the running handler is
; that for a sync target without a mapping, SHAPE_SYNCED, with 2v as its first
; register.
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
; ymxr_syncenv: the end of the start of a counted source of two columns, in a
; tune that syncs a voice. Init aims the branch to the write of the vector at
; this routine (ymxr_syncaim). If a5 is not the handler of the effect for a
; sync target, it goes on to that write. Otherwise it writes the head of the
; handler (ymxr_shead). It copies the second place, which the start has written
; at TWC_PTR2, to the move for the coarse value. With YMXR_PCREL it also moves
; the second loop cell by the same distance. Then it makes the handler one for
; the rows of a source (ticks.S, TICKW). The start has masked the timer
; (effect.S, MASK). d4, d5 and a2 are clobbered.
;
; In the buffered player, if a5 is that handler:
;
; - The shape in the record of the effect, at a3, becomes SHAPE_SYNCED. The
;   model reads this as that handler running (buffer.S, ymxr_bshapes).
; - The call of the start, whose address ymxr_syncwide stored, is aimed at
;   ymxr_pws, or at ymxr_pws0 if it called ymxr_pw0.
; - The values for the head are appended after those of the start: the
;   displacement for the current sync length of the voice (ymxr_sdisp), the
;   fine register 2v, a 0 byte, and the address of the vector as a word, as
;   ymxr_waimed does.
;
; d4 and d5 are clobbered.
ymxr_syncenv:
                .if     YMXR_CODED
                lea     ymxr_at_synced(pc),a2
                move.w  d6,d4
                add.w   d4,d4
                adda.w  (a2,d4.w),a2
                cmpa.l  a2,a5
                bne.w   ymxr_wended
                move.b  #SHAPE_SYNCED,FX_SHAPE(a3)
; The call is changed in two steps. Each constant is a displacement from
; ymxr_bbase, which fits in a signed word in every core. The distance from
; ymxr_pw to ymxr_pws does not: it is more than 32,767 in the cores with
; deferred starts and the lookup.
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

; ymxr_pws: performs a start on the handler of the effect for a sync target,
; at play. ymxr_syncenv aims the call of the start at it. The values are those
; of ymxr_pw for two columns (buffer.S), and then those of the head. It does
; the writes of ymxr_shead and ymxr_syncenv, at level 7:
;
; - the two columns, the loop word and the place of the last row, as in
;   ymxr_pw
; - the second place in the move for the coarse value, and with YMXR_PCREL the
;   second loop cell moved by the same distance
; - the entries that make it a handler for the rows of a source
; - the displacement in the two words for the sync length, the fine register
;   in writes 1 and 4 of the head, and the coarse register in writes 2 and 5
; - the vector
;
; d0, d1, d3 to d5, a1 and a2 are clobbered.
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
                PWCOL   1,0
                PWCOL   0,0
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
; ymxr_pwsc: performs a start of copy from frame on the handler of the effect
; for a sync target, at play. ymxr_syncwide appends the call. It does the
; writes of ymxr_shead and ymxr_scopy, at level 7:
;
; - the displacement for the sync length, and the registers of the head. The
;   fine register also goes to TWC_SEL1, and the coarse one to TWC_SEL2
; - the frame values of the start, in writes 4 and 5
; - the first place, its loop cell and the place of the last row
; - the second place at TWS_P2, and its loop cell
; - the loop word and the entries of copy from frame
; - the vector
;
; d0, d1, a1 and a2 are clobbered.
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
                bne.w   ymxr_wended
                bsr.s   ymxr_shead
                SECOND
                .if     YMXR_PCREL
                add.w   #TWS_K2,TWC_CELLS+CELL_STRIDE(a5)
                .endif
                move.b  #TWS_ENTRYW,TWS_ENTRY(a5)
                move.w  #TWS_ENDW,TWS_END(a5)
                bra.w   ymxr_waimed

; ymxr_shead: writes the head of the handler for a start on a sync target. a5
; is the handler, a3 the record of the effect, and d6 the effect. For voice v
; of the target, the fine register is 2v and the coarse one 2v + 1. The two
; words for the sync length get the current one of the voice. Then the voice
; and the start mark of the effect are stored, which the register steps of the
; frame read, and there the mark is cleared (ymxr_sfirst).
;
; A tick of the running handler reads these immediates together with its
; places. The ticks of the effect therefore wait from before this until after
; the write of the vector: ymxr_widestart masks the timer, and ymxr_scopy is
; at level 7. d4, d5 and a2 are clobbered.
ymxr_shead:     moveq   #0,d5
                move.b  FX_TARGET(a3),d5
                sub.w   #25,d5                  ; the voice
                lea     ymxr_sv(pc),a2
                move.b  d5,(a2,d6.w)
                st      4(a2,d6.w)              ; ymxr_sfresh
                .if     YMXR_ROWS
                movea.l WS_ROWAT(a0),a2
                lea     SR_BASE+SR_SLEN(a2),a2
                .else
                lea     ymxr_slen(pc),a2
                .endif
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
                rts
                .endif

                .if     YMXR_MAP&(YMXR_CODED=0)
; ymxr_scopy: the start of copy from frame on a sync target. Its registers on
; entry are those of ymxr_copy_twoat, which does the same for the counted
; handler of two columns (copy.S). This makes the handler the one of copy from
; frame for a sync target (ticks.S, TICKW). Its places are at the frame
; values, the second one at TWS_P2. It writes the loop word, and the frame
; values of the start into the immediates of writes 4 and 5. After that, the
; frame writes these (ymxr_sfirst). From the first write to that of the
; vector, the level is 7.
ymxr_scopy:     move.w  d6,d4
                add.w   d4,d4
                adda.w  (a5,d4.w),a5            ; the effect's handler
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                WSLOT   TWC_SEL1,TWC_PTR1,TWC_CELLS,FX_FIRST,0
                WSLOT   TWC_SEL2,TWS_P2,TWC_CELLS+CELL_STRIDE,FX_FIRST2,2
                bsr.w   ymxr_shead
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

; ymxr_syncreset: the reset of the place for a source of several columns, in a
; tune that syncs a voice. Init aims the call of each effect at it
; (ymxr_syncaim). It calls ymxr_widereset. With the lookup, ymxr_syncxreset
; calls ymxr_xreset instead, the reset for an effect with cuts. If the timer
; runs the handler of the effect for a sync target, it then copies the second
; place, which the reset has written at TWC_PTR2, to the move for the coarse
; value. The level is 7 from before the reset until after this copy. d3 is the
; effect, and for ymxr_xreset a3 is its record. d0 to d5, a3 and a5 are
; clobbered, as in the reset.
;
; The buffered player appends the writes to the code of the frame at a6, as
; ymxr_widereset does (start.S, or buffer.S with the lookup). If the handler
; for a sync target is running in the model, which is shape SHAPE_SYNCED in
; the record (buffer.S, ymxr_bshapes), these are the reset of its two places
; and of the place of its last row, and the second place at TWS_P2, calculated
; from the place for row 0. All are done together at level 7. Otherwise it
; goes to ymxr_widereset.
ymxr_syncreset:
                .if     YMXR_CODED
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
; For the buffered player: with cut 0 this goes to ymxr_syncreset. With cuts 1
; to 127 it goes to ymxr_bxreset, which also writes the second place of the
; handler for a sync target (buffer.S).
                .if     YMXR_MAP
ymxr_syncxreset:
                .if     YMXR_CODED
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
                .if     YMXR_CODED=0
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
; The displacement of each of the two calls, from the branch for the reset of
; the place. ymxr_resets has the place of the displacement byte of that
; branch, which is 1 after its first byte.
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

; The number of cycles from the write of the select to write 1 of the sync at
; a start, measured at the bus accesses. It is equal to the time from a
; timeout to write 1 of a tick (ticks.S, TICKW), so the sync is where a tick
; at the start of the period would have it. For a tick that time is:
;
; - about 20 cycles, because a 68000 first completes the current instruction
; - 44 for the interrupt
; - 104 from the slot of the first select to write 1, in Hatari, for a row
;   that is read relative to the program counter
; - 20 for the mark of the raster monitor, if it is there
;
; With absolute addresses the head is 8 cycles longer. The wait is the same
; there, so that the code has the same bytes in both cases. The rig measures
; the cycles in the trace of Hatari (68k/test/emu/test_ymxr.py).
SSTART_CYCLES   equ     168+(20*YMXR_PERF)
; A tick of copy from frame has a branch to write 1 at the head of its handler
; (TWS_ENTRYC). It leaves out the read of a row, which is about 64 cycles. The
; wait after its start is therefore SSTART_COPY turns of the loop shorter.
SSTART_COPY     equ     5
SSTART_COPIED   equ     SSTART_CYCLES-(12*SSTART_COPY)
; SWAIT: waits SSTART_CYCLES, or SSTART_COPIED for copy from frame. The upper
; word of \turns is the number of turns, SSTART_K or SSTART_K-SSTART_COPY. It
; is written before the select, so that the wait is the same on both paths. On
; the bus of the ST, an instruction is rounded up to a multiple of 4 cycles.
; The swap is 4, the dbra 12 for each turn and 16 at the end, a nop 4, and from
; the bsr.w to the bus access of write 1 there are 36. \turns is clobbered.
SSTART_X        equ     SSTART_CYCLES-36-16-4
SSTART_K        equ     SSTART_X/12
SSTART_M        equ     (SSTART_X-(12*SSTART_K))/4
                .if     (SSTART_X-(12*SSTART_K)-(4*SSTART_M))<>0
                .error  "the wait of the sync at a start is no whole loop and nops"
                .endif
                .macro  SWAIT   turns
                swap    \turns
.turn\~:        dbra    \turns,.turn\~
                NOPS    SSTART_M
                .endm

; ymxr_ssel0 to ymxr_ssel3: the sync at a start (SPEC.md 4.3 step 7; YMXS,
; SPEC.md 3.9.5). In a tune that syncs a voice, the code for the select of
; each effect calls its entry here (effect.S, _sel; ymxr_syncaim). d2 is the
; control column, a0 the workspace, a1 the row and a2 the select register of
; the chip. d0 to d5 and a3 to a5 are clobbered.
;
; Bits 2 to 0 of d2 go to d1, as in the two instructions that the call
; replaces. If the timer is running, or its vector does not point at the
; handler of the effect for a sync target, the routine returns Z, and the
; effect continues with the write of the select.
;
; Otherwise that write would start the timer with a complete period, and the
; routine does steps 5 to 7 itself:
;
; - It stores the select.
; - If bit 5 of d2 is 1, it resets the place (step 6).
; - It reads the columns of the voice from the row, and its sync length
;   (ymxr_srds).
; - At level 7 it writes the select, and SSTART_CYCLES later write 1 of the
;   sync (ymxr_ssync), or SSTART_COPIED later for copy from frame. The sync has
;   the length from this row. Its values are those that the next tick writes:
;   the row at the places, or for copy from frame the frame values of the voice
;   after this row.
; - It marks the start, so that the first tick after the register steps of the
;   frame uses the sync length of this row (ymxr_sfirst).
;
; It then returns NZ, and the effect branches to _done.
;
; The buffered player reads the model instead of the timer. The handler for a
; sync target is running if the shape in the record is SHAPE_SYNCED (buffer.S,
; ymxr_bshapes). The timer is stopped if this row resets it, if the select
; mask from the claims is 0, or if the select in the record is 0 (effect.S,
; _stop). With the lookup, the list of cut changes in the record is resolved
; first (buffer.S, ymxr_bres). For steps 5 to 7 it stores the select, appends
; the reset of the place (ymxr_syncreset), reads the columns of the voice, and
; appends the call of ymxr_pss with its values, or of ymxr_pssc if the handler
; runs copy from frame. These do the writes at play. Then it marks the start.
; a1, a2 and a6 are kept.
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
                .if     YMXR_CODED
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
                sub.b   6(a4,d5.w),d0           ; the row's sync length less 1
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

; ymxr_pss: the sync at a start, at play (ymxr_ssel). The code of the frame
; calls it, with these values after the call: the handler of the effect for a
; sync target, the number of bytes of pads to skip, the control register of
; the timer, the fine register, the select at its place in the register, the
; bits of the other timer to keep, or 0 if the register is only for this
; timer, and a 0 byte. It does the same writes as ymxr_ssel below in the
; player without the ring. It reads the row at the two places of the handler,
; and makes the registers for ymxr_ssync. Then, at level 7, it does the write
; that starts the timer, and SSTART_CYCLES later write 1 of the sync. After
; ymxr_pssc, for copy from frame, that is SSTART_COPIED later. d0 to d5, a1 and
; a2 are clobbered.
ymxr_pss:       movea.l (sp)+,a1
                movem.l a4-a5,-(sp)
                moveq   #SSTART_K,d5
                swap    d5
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
                SWAIT   d5
                bsr.w   ymxr_ssync
                move.w  (sp)+,sr
                movem.l (sp)+,a4-a5
                jmp     (a1)
                .if     YMXR_MAP
; ymxr_pssc: the same if the handler runs copy from frame. Instead of the
; handler, the first values are the frame values of the voice after the row,
; fine and coarse. The other values are those of ymxr_pss.
ymxr_pssc:      movea.l (sp)+,a1
                movem.l a4-a5,-(sp)
                moveq   #SSTART_K-SSTART_COPY,d5
                swap    d5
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
                moveq   #SSTART_K,d7
                swap    d7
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
                .if     YMXR_ROWS
                movea.l WS_ROWAT(a0),a4         ; the data in the slot
                lea     SR_BASE+SR_SROW(a4),a4
                .else
                lea     ymxr_sfv(pc),a3
                lea     ymxr_srow(pc),a4
                lea     ymxr_srds(pc),a5
                move.w  d5,d0
                add.w   d0,d0
                adda.w  (a5,d0.w),a5
                jsr     (a5)                    ; its read of the row
                .endif
                moveq   #PADS,d0
                sub.b   6(a4,d5.w),d0           ; the row's sync length less 1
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
.copy:          swap    d7
                subq.w  #SSTART_COPY,d7
                swap    d7
                .if     YMXR_ROWS
                lea     -SR_SROW(a4),a4
                .else
                lea     ymxr_sfv(pc),a4         ; the frame values after
                .endif
                move.w  d5,d0                   ; the row
                add.w   d0,d0
                move.b  (a4,d0.w),d1            ; the fine
                move.b  1(a4,d0.w),d4           ; the coarse
; The registers for ymxr_ssync: the fine register with 2, the coarse register
; with 0, the fine register with its value, and the coarse register with its
; value.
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
                SWAIT   d7
                bsr.w   ymxr_ssync
                move.w  (sp)+,sr
                lea     ymxr_sfresh(pc),a3
                st      (a3,d6.w)               ; the mark of a start
                movem.l (sp)+,d6-d7/a6
                moveq   #1,d0                   ; NZ
                rts
                .endif

                .if     YMXR_ROWS=0
; ymxr_srds: for each voice the offset of a routine that reads its columns and
; its sync length from the row, into ymxr_sfv, ymxr_srow and ymxr_snew, at a3
; and a4. The sync at a start needs these before the register steps of the
; frame read them (SVOICE). Reading a row twice does not change the result.
; Init writes the read sites (ymxr_syncinit). d0 to d2 and d4 are clobbered.
ymxr_srds:      dc.w    ymxr_srd0-ymxr_srds,ymxr_srd1-ymxr_srds,ymxr_srd2-ymxr_srds
ymxr_srd0:      SVOICE  u,_0,_1,_l0,0,0,0
                rts
ymxr_srd1:      SVOICE  u,_2,_3,_l1,1,2,0
                rts
ymxr_srd2:      SVOICE  u,_4,_5,_l2,2,4,0
                rts
; The read sites of these routines, like ymxr_sreads for the frame.
ymxr_ureads:    dc.w    u_0-ymxr_frame+2,u_1-ymxr_frame+2,u_2-ymxr_frame+2
                dc.w    u_3-ymxr_frame+2,u_4-ymxr_frame+2,u_5-ymxr_frame+2
                dc.w    u_l0-ymxr_frame+2,u_l1-ymxr_frame+2,u_l2-ymxr_frame+2
                dc.w    u_l0m-ymxr_frame+2,u_l1m-ymxr_frame+2,u_l2m-ymxr_frame+2
                .if     (u_l2m-ymxr_frame)>32767
                .error  "a site of the read of the row is past a word from ymxr_frame"
                .endif
                .endif
; The code for the select of each effect, where init writes the call of its
; entry. The first word is the distance back from the branch for the reset of
; the place, whose displacement byte is in ymxr_resets. The second is the
; bne.s to _done after the call.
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

; Three tables:
;
; - ymxr_sdisp: the displacement of the bra.w into the pads, in a handler for
;   a sync target, for sync lengths less 1 of 0 to 15 (ticks.S, TICKW). With
;   it, n - 1 pads run before the write of 15 to the coarse register.
; - ymxr_sv, 32 bytes further: for each effect the voice, 0 to 2, if its last
;   start was on a sync target.
; - ymxr_sfresh, 36 bytes further: for each effect the mark of that start. It
;   stays set until the register steps of the next frame, whose first tick
;   uses the sync length of the row (SPEC.md 5.1).
                .even
ymxr_sdisp:     dc.w    TWS_D1,TWS_D1-(1*TPAD),TWS_D1-(2*TPAD),TWS_D1-(3*TPAD)
                dc.w    TWS_D1-(4*TPAD),TWS_D1-(5*TPAD),TWS_D1-(6*TPAD),TWS_D1-(7*TPAD)
                dc.w    TWS_D1-(8*TPAD),TWS_D1-(9*TPAD),TWS_D1-(10*TPAD),TWS_D1-(11*TPAD)
                dc.w    TWS_D1-(12*TPAD),TWS_D1-(13*TPAD),TWS_D1-(14*TPAD),TWS_D1-(15*TPAD)
ymxr_sv:        dc.b    0,0,0,0
ymxr_sfresh:    dc.b    0,0,0,0
                .if     YMXR_MAP
; 40 bytes further, for each voice the offset of its fine frame value in
; ymxr_fv.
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
; ymxr_slots: a slot for each running handler for a sync target. It is filled
; at the level of the frame and written at level 7 (ymxr_sfirst). It has the
; address of the first word in the handler, that word, and the immediate from
; which the tick later writes it. In a core with the lookup, it also has the
; address of the fine frame value of the voice in ymxr_fv, and the two frame
; values after the row.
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
                .if     YMXR_CODED
; In the buffered player, instead of the slots: the address in the code of the
; frame of the call for a start on a sync target. ymxr_syncwide writes it and
; ymxr_syncenv reads it.
ymxr_scall:     dc.l    0
                .else
ymxr_slots:     ds.b    4*SLOT
                .endif

; SFIRST: fills the slot of effect \i for ymxr_sfirst, in the player with a
; ring of rows. \vec is the vector of its timer. a1 is the slot, a3 ymxr_sdisp,
; a4 ymxr_srow, a6 ymxr_at_synced and d7 the effects of the tune. The high
; bytes of d0 are 0. d1, d5, d6 and a5 are clobbered.
                .if     YMXR_ROWS
                .macro  SFIRST  i,vec
                btst    #\i,d7
                beq.w   .no\~
                movea.w 2*\i(a6),a5
                adda.l  a6,a5
                cmpa.l  \vec.w,a5
                bne.w   .no\~
                lea     TWS_FIRST(a5),a5
                move.l  a5,(a1)+                ; SLOT_FIRST
                move.b  32+\i(a3),d0            ; its voice
                add.w   d0,d0
                add.w   d0,d0
                move.l  SR_DISP-SR_SROW(a4,d0.w),d6
                tst.b   36+\i(a3)               ; a start since the frame before,
                bne.s   .fresh\~                ; or one that is pending: the
                tst.b   WS_FX+(\i*FX_SIZE)+FX_PENDING(a0) ; row's length
                beq.s   .now\~
.fresh\~:       sf      36+\i(a3)
                move.w  d6,d1
                swap    d6
                move.w  d1,d6
.now\~:         move.l  d6,(a1)+                ; SLOT_F and SLOT_R
                .if     YMXR_MAP
                tst.b   d7                      ; copy from frame
                bpl.s   .nofv\~
                lsr.w   #2,d0
                moveq   #0,d5
                move.b  40(a3,d0.w),d5          ; ymxr_sfvat
                lea     ymxr_fv(pc),a5
                adda.w  d5,a5
                move.l  a5,(a1)+                ; SLOT_FV
                add.w   d0,d0
                move.w  -SR_SROW(a4,d0.w),(a1)+ ; SLOT_FINE and SLOT_COARSE
                lsr.w   #1,d0
                addq.w  #8,d0
                bclr    d0,d4                   ; its frame values written here
                bra.s   .no\~
.nofv\~:        addq.l  #SLOT-SLOT_FV,a1
                .endif
.no\~:
                .endm
                .endif

; ymxr_sfirst: writes the values of this row to the running handlers for a sync
; target (SPEC.md 4.4.1, 5.1). It comes before the sync lengths of the row
; become current for the syncs of the frame (SLEN).
;
; It does this for each effect whose vector points at its handler for a sync
; target:
;
; - The first word gets the sync length for the next tick. That is the current
;   one of the voice. If the source started after the previous frame, or if a
;   start is deferred, it is that of this row.
; - The immediate from which the tick then writes that word gets the sync
;   length of this row.
; - In a tune that copies from frame, the frame values of the period of the
;   voice, which the tick reads, get their values after this row (ymxr_sfv).
;
; All these writes are done together at level 7, so that a tick cannot come
; between them. To keep that time short, the frame first fills a slot for each
; effect at its normal level. The values of the first slot are then written
; from registers, and those of the others from ymxr_slots.
;
; a0 is the workspace and a4 ymxr_srow. Bits 10 to 8 of d4 are the voices that
; SFV will write, and those with a slot are cleared. On return a3 is ymxr_sfv.
; d0 to d2, d5 and a5 are clobbered.
;
; The buffered player finds this handler by the shape SHAPE_SYNCED in the
; record of the effect (buffer.S, ymxr_bshapes), and does the writes at play.
; It appends to the code of the frame at a6 a call of ymxr_pfirst, the number
; of bytes in the slots, the slots as above, and a 0. If there are no slots, it
; does not append the call.
;
; - In a tune that copies from frame, the call is of ymxr_pfirstc. Each slot
;   then also has the address of the fine frame value and the two frame
;   values, which are also stored in ymxr_afv. In other tunes a slot ends at
;   SLOT_FV.
;
; a1, a2 and a4 are kept.
ymxr_sfirst:
                .if     YMXR_CODED
                .if     ^^defined YMXR_RHYME
                RH_EMIT_SYNC
ymxr_pfirstc:   RH_PLAY_SYNC
                .else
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
                move.b  6(a4,d0.w),d1           ; the row's length less 1
                add.w   d1,d1
                move.w  (a5,d1.w),d5            ; its displacement
                tst.b   36(a5,d2.w)             ; a start since the frame before:
                sf      36(a5,d2.w)             ; the row's length, in d1
                bne.s   .first
.now:           move.b  10(a4,d0.w),d1          ; the current length less 1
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

; ymxr_pfirst: the writes of ymxr_sfirst, at play. The code of the frame calls
; it, with the number of bytes in the slots after the call, then each slot,
; and a 0 after the last one. The writes are done at level 7, with the same
; instructions as in the player without the ring, so that this lasts equally
; long: the first slot from registers and the others from the list. d0 to d2,
; d5, a1 and a2 are clobbered.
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
                .if     YMXR_MAP
; ymxr_pfirstc: the same in a tune that copies from frame. After its two
; words, each slot has the address of the fine frame value, and the fine and
; the coarse value. They go to the frame values and to the immediates of
; writes 4 and 5. d0 to d2, d5, a1 and a2 are clobbered.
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
                .endif
                .endif
                .else
                .if     ^^defined YMXR_RHYME
                RH_LIVE_SYNC
                .else
                .if     YMXR_ROWS
; With the ring of rows, the displacements and the frame values come from the
; slot (SVOICES). a4 is there. a6 is the table of the handlers.
                movem.l d6-d7/a1/a6,-(sp)
                lea     ymxr_at_synced(pc),a6
                lea     ymxr_sdisp(pc),a3
                lea     ymxr_slots(pc),a1
                move.b  WS_EFFECTS(a0),d7
                moveq   #0,d0
                SFIRST  0,$134
                SFIRST  1,$110
                SFIRST  2,$120
                SFIRST  3,$114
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
                move.b  6(a4,d0.w),d1           ; the row's length less 1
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
                move.b  10(a4,d0.w),d1          ; the current length less 1
                add.w   d1,d1
.first:         move.w  (a5,d1.w),(a1)+         ; SLOT_F
                move.w  d6,(a1)+                ; SLOT_R
                .if     YMXR_MAP
; In a tune that copies from frame, also the frame values of the voice.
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
                .endif
                .endif
; The writes. The level is 7 from the move that raises it to the move that
; restores it.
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
; Two slots or more: the first from registers, the others from the list.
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
.done:
                .if     YMXR_ROWS
                lea     -SR_SROW(a4),a3
                .else
                lea     ymxr_sfv(pc),a3
                .endif
                movem.l (sp)+,d6-d7/a1/a6
                rts
                .endif

; ymxr_syncaim: aims the calls that depend on whether the tune syncs a voice,
; which is bit 7 of byte 10 in the bound tune (BINARIES.md 1.5). Init does
; this for every tune. a6 is the workspace, and every register is kept.
;
; First, the call of ymxr_widestart in each effect that the link kept, and
; that in a deferred start. For a tune that syncs a voice they go to
; ymxr_syncwide. Otherwise they go to ymxr_widestart, or in a tune that copies
; from frame to ymxr_copywide, as ymxr_copyinit does, which in the buffered
; player is ymxr_bcopywide.
ymxr_syncaim:   movem.l d1-d2/d4/a1-a5,-(sp)
                lea     ymxr_widestart(pc),a3
                .if     YMXR_MAP
                tst.b   WS_EFFECTS(a6)          ; copy from frame
                bpl.s   .tune
                .if     YMXR_CODED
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
                adda.w  GENERAL_AT(a2),a1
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
; The branch to the end of a counted start: to ymxr_syncenv for a tune that
; syncs a voice, and otherwise to ymxr_wended (start.S).
                lea     ymxr_wended(pc),a3
                movea.l WS_TUNE(a6),a1
                tst.b   TF_SYNC(a1)
                bpl.s   .env
                lea     ymxr_syncenv(pc),a3
.env:           lea     ymxr_wenv+2(pc),a1
                move.l  a3,d1
                sub.l   a1,d1
                move.w  d1,(a1)
; The call of the reset for several columns in each effect, and with the
; lookup that of the reset for a cut. For a tune that syncs a voice they go to
; ymxr_syncreset and ymxr_syncxreset, and otherwise to ymxr_widereset and
; ymxr_xreset, which in the buffered player is ymxr_bxreset.
                lea     ymxr_widereset(pc),a3
                .if     YMXR_MAP
                .if     YMXR_CODED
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
; The code for the select of each effect (effect.S, _sel). For a tune that
; syncs a voice it becomes a bsr.w to the entry of the effect in ymxr_ssel and
; a bne.s to _done, and otherwise the two instructions that the assembler
; wrote.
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
