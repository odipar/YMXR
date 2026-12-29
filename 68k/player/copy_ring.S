; copy_ring.S - a deferred start on an effect with copy from frame (SPEC.md
; 3.1.7, 4.4, 4.8), in the buffered player. buffer.S includes this file in a
; core with the lookup and the deferred start, at a place that both the play
; call and the register steps reach. The player without the ring has
; copy_wait.S for this.
;
; It is the block `copydefer`, which a link keeps if an effect of a tune has
; both, and the block `copysyncdefer` if that tune also syncs a voice
; (doc/LINKER.md).
;
; A tick can make a deferred start while play runs a frame. From then on the
; timer copies other registers. If a running source copies a register, the
; frame only changes the frame value, and otherwise it writes the register.
; For two kinds of registers this is only known at play:
;
; - The running source copies the register, and the source of the deferred
;   start does not. The frame writes it if a tick has made the start.
; - The source of the deferred start copies the register, and the running one
;   does not. The frame writes it if the start is still to come.
;
; If a frame sets such a register, and the start can come during its play
; call, advance adds a call of ymxr_pblock to the code of the frame, after
; the frame values. This routine writes the register block, and just before
; each of these registers it tests whether the start has been made. The
; registers are therefore written in the order of SPEC.md 4.4, and each one
; by the source that runs at that moment. The ticks are as long as before,
; and interrupts stay enabled.
;
; Advance finds these registers in the register steps. Init writes calls of
; the routines below into those steps, only for a tune with copy from frame
; and deferred starts (ymxr_cdinit).

                PIECE   copydefer_6
; ymxr_pblock: writes the register block at play in a frame with registers
; that need a test. The code of the frame calls it after the frame values.
; ymxr_bregs (buffer.S) writes the words after the last of these registers,
; and also those that the host has added. It then aims a5 past the write of
; the block in the play call. A frame with claims calls ymxr_bregs once more,
; and that finds a count of 0.
;
; After the call come the entries, three words for each register, in the
; order of the registers:
;
; - -6 times the number of words of the block that come before the register;
; - the offset of the word INST_BACKW of the installer of the effect
;   (handlers.S) from ymxr_timers;
; - if the running source copies the register, the number of the register and
;   its value. The frame writes this if the start has been made. If only the
;   source of the deferred start copies it, this word is -1, and the next word
;   of the block is that of the register. The frame writes it if the start is
;   still to come.
;
; The start has been made if the word that the hook replaced is back in its
; place. The installer has both that word and its address.
;
; If a register depends on two or more effects, PB_SOME is the first word. The
; second one is then -6 times the number of words, as a byte, and a byte with
; two bits for each effect. The frame writes the register if every start of
; bits 3 to 0 has been made, and every start of bits 7 to 4 is still to come.
; The last word is as above, and it is -1 if bits 3 to 0 are 0.
;
; PB_REST ends the list. d0 to d5, a1 and a2 are clobbered.
ymxr_pblock:    movea.l (sp)+,a5
                move.l  a3,d3                   ; the slot
                lea     BS_COUNT(a3),a1
                lea     YM_SELECT.w,a2
                move.w  (a1),d2                 ; the count of the words left
                clr.w   (a1)+
.next:          move.w  (a5)+,d0
                sub.w   d0,d2
                jmp     .end(pc,d0.w)
                .rept   14
                move.w  (a1)+,d1
                movep.w d1,(a2)
                .endr
.end:
ymxr_pbend      equ     *
                lea     ymxr_timers-ymxr_bbase(a4),a3
                adda.w  (a5)+,a3
                move.w  (a3)+,d0                ; the word that was replaced
                movea.l (a3),a3                 ; and its address
                move.w  (a5)+,d1
                bmi.s   .block
                cmp.w   (a3),d0
                bne.s   .next                   ; left to the ticks
.write:         movep.w d1,(a2)
                bra.s   .next
.block:         move.w  (a1)+,d1
                addq.w  #6,d2
.last:          cmp.w   (a3),d0
                beq.s   .next                   ; left to the ticks
                movep.w d1,(a2)
                bra.w   .next
; Several effects. First come the words before the register, and then a test
; for each bit.
ymxr_pbsome     equ     *
                add.w   #PB_SOME,d2
                move.b  (a5)+,d0
                ext.w   d0
                sub.w   d0,d2
                bra.s   .words
.word:          move.w  (a1)+,d1
                movep.w d1,(a2)
.words:         addq.w  #6,d0
                ble.s   .word
                move.b  (a5)+,d4
                move.w  (a5)+,d1
                bpl.s   .value
                move.w  (a1)+,d1
                addq.w  #6,d2
.value:         moveq   #-8,d5                  ; eight times the bit
.bit:           addq.w  #8,d5
                lsr.b   #1,d4
                bcc.s   .bit
                moveq   #$18,d0
                and.w   d5,d0
                lea     ymxr_timers-ymxr_bbase(a4),a3
                adda.w  4(a3,d0.w),a3           ; the installer
                move.w  INST_BACKW(a3),d0
                movea.l INST_BACKA(a3),a3
                btst    #5,d5
                bne.s   .high
                cmp.w   (a3),d0
                bne.w   .next                   ; left to the ticks
                tst.b   d4
                beq.s   .write
                bra.s   .bit
.high:          tst.b   d4
                beq.s   .last
                cmp.w   (a3),d0
                bne.s   .bit
                bra.w   .next                   ; left to the ticks
ymxr_pbrest     equ     *
                move.w  d2,d0
                add.w   #PB_REST,d0
                movea.l d3,a3
                move.l  a5,-(sp)                ; ymxr_bregs returns there
                bra.w   ymxr_bregsj
PB_SOME         equ     ymxr_pbsome-ymxr_pbend
PB_REST         equ     ymxr_pbrest-ymxr_pbend

; Exchanges an instruction of the register steps with a call of a routine
; below, in four places. It only does so if the subtune needs the other ones
; than the last subtune: the calls in a tune with copy from frame and deferred
; starts. ymxr_bring (buffer.S) calls this for every subtune. a6 is the
; workspace. d0, d1, a1 and a2 are clobbered.
ymxr_cdinit:    lea     ymxr_cdtab(pc),a1
                btst    #4,WS_EFFECTS(a6)       ; deferred starts
                sne     d0
                tst.b   WS_EFFECTS(a6)          ; copy from frame
                smi     d1
                and.b   d1,d0
                cmp.b   (a1),d0
                beq.s   .done
                move.b  d0,(a1)
                addq.l  #2,a1
.site:          move.w  (a1)+,d0
                beq.s   .done
                lea     ymxr_bodd(pc),a2
                adda.w  d0,a2
                move.l  (a1),d1
                move.l  (a2),(a1)+
                move.l  d1,(a2)
                bra.s   .site
.done:          rts
; The first byte is $FF while the calls are in place. Then comes the offset of
; each place from ymxr_bodd (buffer.S), and the four bytes that are not there
; now. A 0 ends the table.
                .macro  CDSITE  site,to
                dc.w    \site-ymxr_bodd
                dc.w    $6100,\to-\site-2       ; bsr.w
                .endm
ymxr_cdtab:     dc.w    0
                CDSITE  ymxr_cdsite0,ymxr_cdmarks
                CDSITE  ymxr_cdsite1,ymxr_cdcall
                CDSITE  ymxr_cdsite2,ymxr_cdput
                ENDPIECE copydefer_6
                PIECE   copysyncdefer_3
                CDSITE  ymxr_cdsite3,ymxr_cdfar
                ENDPIECE copysyncdefer_3
                PIECE   copydefer_7
                dc.w    0

; The variables of advance:
;
; - ymxr_cdmark: a bit for each register with a mark in ymxr_cown (copy.S).
;   The high four bits of a mark are the effects whose deferred start selects
;   who writes the register. The low four are those of them whose running
;   source copies it. A mark is 16 or more, and an owner is at most 4.
; - ymxr_cdlist: the number of bytes of the entries of this frame, the count
;   of the register block after the last entry, and then the entries
;   (ymxr_pblock).
ymxr_cdmark:    dc.w    0
ymxr_cdlist:    dc.w    0,0
                dcb.b   14*6,0

; Sets the marks after ymxr_cread has read the records (play.S). d3 has the
; registers that the running sources copy, and a6 is ymxr_fv. A register that
; only a deferred start copies also gets its bit in d3, so that its step goes
; to CPUT. A register that is left to the ticks both before and after every
; deferred start does not get a mark. d0 to d2, d4, d5 and a3 to a5 are
; clobbered.
ymxr_cdmarks:   move.w  d3,ymxr_cmask-ymxr_fv(a6) ; the instruction replaced
                lea     ymxr_cdmark(pc),a5
                lea     ymxr_cown-ymxr_fv(a6),a4
                move.w  (a5),d0                 ; the marks of the last time
                beq.s   .none
                clr.w   (a5)
.old:           lsr.w   #1,d0
                bcc.s   .kept
                sf      (a4)
.kept:          addq.l  #1,a4
                bne.s   .old
.none:          move.b  WS_FX+FX_PENDING(a0),d0
                or.b    WS_FX+FX_SIZE+FX_PENDING(a0),d0
                or.b    WS_FX+FX_SIZE+FX_SIZE+FX_PENDING(a0),d0
                or.b    WS_FX+FX_SIZE+FX_SIZE+FX_SIZE+FX_PENDING(a0),d0
                bne.s   .pending
                rts
.pending:       movem.l d3/d6-d7/a1-a2,-(sp)
                moveq   #0,d6                   ; the registers left to the
                moveq   #0,d7                   ; ticks, the effects pushed
                moveq   #3,d4
                lea     WS_FX+FX_SIZE+FX_SIZE+FX_SIZE(a0),a4
                lea     ymxr_timers+8+8+8-ymxr_fv(a6),a1
.fx:            btst    d4,WS_EFFECTS(a0)
                beq.s   .next
                tst.b   6(a1)                   ; the mask, 0 where the timer
                beq.s   .next                   ; is unclaimed
                movea.l a4,a3
                tst.b   FX_PENDING(a4)
                bne.s   .pend
                tst.b   FX_SELECT(a4)           ; 0 where stopped
                beq.s   .next
                bsr.s   ymxr_cdcols
                or.w    d3,d6
                bra.s   .next
.pend:          tst.b   FX_ASEL(a4)             ; the running timer's select
                beq.s   .next
                bsr.s   ymxr_cdcols             ; the running source
                move.w  d3,d2
                lea     ARMOFF(a4),a3
                bsr.s   ymxr_cdcols             ; that of the deferred start
                move.w  d2,d0
                and.w   d3,d0
                or.w    d0,d6                   ; both copy it
                eor.w   d0,d2                   ; the running one alone
                eor.w   d0,d3                   ; the other one alone
                movem.w d2-d4,-(sp)
                addq.w  #1,d7
.next:          lea     -FX_SIZE(a4),a4
                subq.l  #8,a1
                dbra    d4,.fx
                not.w   d6
                moveq   #0,d1                   ; the registers with a mark
                lea     ymxr_cown-ymxr_fv(a6),a4
                bra.s   .pushed
.mark:          movem.w (sp)+,d2-d4
                moveq   #$10,d0
                lsl.b   d4,d0
                bsr.s   .each
                move.w  d2,d3
                moveq   #$11,d0
                lsl.b   d4,d0
                bsr.s   .each
.pushed:        dbra    d7,.mark
                move.w  d1,(a5)
                movem.l (sp)+,d3/d6-d7/a1-a2
                or.w    d1,d3
                move.w  d3,ymxr_cmask-ymxr_fv(a6)
                rts
; Adds the bits d0 to the mark of each register of d3 that is also in d6.
.each:          and.w   d6,d3
                moveq   #0,d5
.bit:           lsr.w   #1,d3
                bcc.s   .not
                bset    d5,d1
                bne.s   .add
                sf      (a4,d5.w)               ; the owner of an earlier aim
.add:           or.b    d0,(a4,d5.w)
.not:           addq.w  #1,d5
                tst.w   d3
                bne.s   .bit
                rts

; Returns a bit in d3 for each register that the source of the record a3
; copies from frame. For the source of a deferred start, a3 is the mirror of
; the record. a6 is ymxr_fv. d1, d5 and a2 are clobbered.
ymxr_cdcols:    moveq   #0,d3
                moveq   #0,d5
                move.b  FX_SHAPE(a3),d5
                bmi.s   .none                   ; a square
                lea     ymxr_ccols-ymxr_fv(a6),a2
                move.b  (a2,d5.w),d5
                bmi.s   .none                   ; one row, or a pitch source
                move.w  d5,d1
                lea     FX_FIRST(a3),a2
.col:           move.l  (a2)+,d5
                bsr.w   ymxr_cbit
                dbra    d1,.col
.none:          rts

; The read of the owner in ymxr_bcput (buffer.S). For a mark this returns to
; the register step instead, after ymxr_cdadd.
ymxr_cdput:     move.b  (a5,d5.w),d6            ; the instruction replaced
                cmp.b   #$10,d6
                bcc.s   .mark
                rts
.mark:          addq.l  #4,sp
                bsr.s   ymxr_cdadd
                move.l  (sp)+,d6                ; pushed by ymxr_bcput
                rts

; The step of a register with a mark. d5 is the register, d4 its value and d6
; the mark. a3 and d3 are the end and the count of the register block. Every
; other register is kept.
;
; If the model has predicted the switch of an effect for a later frame than
; the next one, the start cannot come in this play call. That effect is then
; not tested. If its running source copies the register, the ticks write it,
; and there is no entry. If no effect is left to test, the register goes into
; the block as any other.
ymxr_cdadd:     movem.l d0-d2/d4-d6/a1/a4-a5,-(sp)
                move.l  WS_LEFT(a0),d0          ; n + 1, where n is this
                swap    d0                      ; frame (buffer.S, ymxr_bnarm)
                ext.w   d0
                swap    d0
                add.l   WS_NEXT(a0),d0
                addq.l  #1,d0
                moveq   #0,d1
                move.b  d6,d1
                lsr.w   #4,d1                   ; the effects
                and.w   #$0F,d6                 ; whose running source copies
                lea     WS_FX(a0),a4            ; it
                moveq   #0,d2
.fx:            btst    d2,d1
                beq.s   .next
                cmp.b   #$FF,FX_PENDING(a4)
                bne.s   .next
                cmp.l   FX_PF(a4),d0
                bcc.s   .next
                btst    d2,d6
                bne.s   .out
                bclr    d2,d1
.next:          lea     FX_SIZE(a4),a4
                addq.w  #1,d2
                cmp.w   #4,d2
                bne.s   .fx
                lsl.w   #8,d5
                move.b  d4,d5                   ; the word for the chip
                tst.w   d1
                bne.s   .entry
                YMW     d5
                bra.s   .out
; An entry of three words (ymxr_pblock).
.entry:         lea     ymxr_cdlist(pc),a5
                move.w  (a5),d0
                addq.w  #6,(a5)+
                lea     2(a5,d0.w),a4
                move.w  d3,d2
                sub.w   (a5),d2                 ; -6 times the words since the
                move.w  d1,d0                   ; last entry
                subq.w  #1,d0
                and.w   d1,d0
                bne.s   .several
                move.w  d2,(a4)+
                moveq   #-8,d0
.bit:           addq.w  #8,d0
                lsr.w   #1,d1
                bcc.s   .bit
                lea     ymxr_bbase(pc),a1
                lea     ymxr_timers+4-ymxr_bbase(a1),a1
                move.w  (a1,d0.w),d0            ; the installer of the effect
                add.w   #INST_BACKW,d0
                move.w  d0,(a4)+
                bra.s   .value
.several:       move.w  #PB_SOME,(a4)+
                move.b  d2,(a4)+
                eor.w   d6,d1
                lsl.w   #4,d1
                or.w    d6,d1
                move.b  d1,(a4)+
.value:         tst.w   d6
                bne.s   .alone
                YMW     d5                      ; also in the block
                moveq   #-1,d5
.alone:         move.w  d5,(a4)+
                move.w  d3,(a5)
.out:           movem.l (sp)+,d0-d2/d4-d6/a1/a4-a5
                rts

; The end of the register steps (play.S). If the frame has entries, this adds
; the call of ymxr_pblock with them to the code of the frame at a6. d3 and a2
; are kept.
ymxr_cdcall:    bsr.w   ymxr_bcxon              ; the instruction replaced
                lea     ymxr_cdlist(pc),a5
                move.w  (a5),d0
                beq.s   .none
                clr.l   (a5)+
                ECALL   ymxr_pblock
                lsr.w   #1,d0
.copy:          move.w  (a5)+,(a6)+
                subq.w  #1,d0
                bne.s   .copy
                move.w  #PB_REST,(a6)+
.none:          rts
                ENDPIECE copydefer_7

                PIECE   copysyncdefer_4
; The end of the steps of R0 to R5 in a tune that syncs a voice (sync.S,
; ymxr_skregs), which ymxr_cdfar calls. STONE leaves out a register with a
; mark. If there is one, the steps of the three voices are made again here,
; from the start of the register block. Bits 2 to 0 of d4 are the voices that
; the frame syncs, and a4 is ymxr_srow. a3 and d3 are the end and the count of
; the block. On return a4 is ymxr_afv. d0 to d2, d4, d5 and a5 are clobbered.
ymxr_cdtone:    moveq   #$3F,d0
                and.w   ymxr_cdmark(pc),d0
                beq.s   .done
                move.l  d6,-(sp)
                lea     BS_WORDS(a2),a3
                clr.w   d3
                move.w  d4,d2
                moveq   #0,d5
.voice:         lsr.w   #1,d2
                bcs.s   .next                   ; synced
                move.b  1(a4,d5.w),d1
                move.b  (a4,d5.w),d4
                bne.s   .fine
                btst    #6,d1                   ; a fine half of 0
                beq.s   .coarse
.fine:          bsr.s   .one
.coarse:        tst.b   d1
                bpl.s   .next
                moveq   #$0F,d4
                and.b   d1,d4
                addq.w  #1,d5
                bsr.s   .one
                subq.w  #1,d5
.next:          addq.w  #2,d5
                cmp.w   #6,d5
                bne.s   .voice
                move.l  (sp)+,d6
.done:          lea     ymxr_afv(pc),a4         ; the instruction replaced
                rts
; The step of register d5, with the value d4. d0, d6 and a5 are clobbered.
.one:           lea     ymxr_cown-ymxr_srow(a4),a5
                move.b  (a5,d5.w),d6
                cmp.b   #$10,d6
                bcc.w   ymxr_cdadd
                moveq   #16,d0
                add.w   d5,d0
                btst    d0,d3
                bne.s   .ticks
                move.w  d5,d0
                lsl.w   #8,d0
                move.b  d4,d0
                YMW     d0
.ticks:         rts
                ENDPIECE copysyncdefer_4
