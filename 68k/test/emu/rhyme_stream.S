; Single-tune DTX7 player. Assemble from the directory with rhyme.inc.
; The include defines the build switches, column offsets and records.
; The public entry points and registers follow YMXR.S.
                .include "rhyme.inc"
YMXR_RHYME      equ     1

; Keep the lookup and tick handlers at the same offsets as in the
; reference build. Timer records fit inside the original core limit.
                .macro  RH_LAYOUT
rh_used         equ     *-ymxr_base
                .if     rh_used>RH_LIMIT
                .error  "streamed player exceeds the core budget"
                .else
                dcb.b   RH_LIMIT-rh_used,0
                .endif
                .endm

; A live column has a byte offset from a1. A negative operand encodes
; a constant as -1 minus its value.
                .macro  RH_READ col,dest
                .if     (\col)&$8000
                move.b  #(-1-(\col))&$FF,\dest
                .else
                move.b  \col(a1),\dest
                .endif
                .endm

; Code slots only. A nonzero fourth byte selects the path for this
; timer. A start has a scaled source number. A rate change has the
; select. The other three bytes still encode the general path.
                .macro  RH_FAST i,tick,key
                moveq   #0,d1
                move.b  3(a4),d1
                beq.w   .normal\~
                move.b  (a4),d2
                lea     WS_FX+(\i*FX_SIZE)(a0),a3
                .if     RH_KIND\key<>RH_ONE
                tst.b   FX_MARK(a3)
                bne.w   .normal\~
                .endif
                .if     RH_KIND\key=RH_SQUARE
; Both handlers already run on the same register. Leave the phase
; to the vector. The slot has two writes of a long as in ymxr_esrows.
                cmpi.b  #-1,FX_SHAPE(a3)
                bne.w   .normal\~
                cmpi.b  #RH_REG\key,FX_TARGET(a3)
                bne.w   .normal\~
                movea.l WS_SOURCES-8(a0,d1.w),a4
                move.l  a4,FX_FIRST(a3)
                move.w  #RH_REG\key,FX_BLOOK(a3)
                .if     \i=0
                lea     ymxr_sq0+SQ_SEL(pc),a5
                .else
                .if     \i=1
                lea     ymxr_sq1+SQ_SEL(pc),a5
                .else
                lea     ymxr_sq2+SQ_SEL(pc),a5
                .endif
                .endif
                move.l  #$23FC0000|(RH_REG\key<<8),(a6)+
                move.b  (a4),(a6)+
                clr.b   (a6)+
                move.l  a5,(a6)+
                lea     SQ_OTHER(a5),a5
                move.l  #$23FC0000|(RH_REG\key<<8),(a6)+
                move.b  1(a4),(a6)+
                clr.b   (a6)+
                move.l  a5,(a6)+
                .endif
                .if     RH_KIND\key=RH_LOOP
; A loop of one column over another general handler. Keep the live
; place. The writer reads it at play relative to the old first row.
                tst.b   FX_SHAPE(a3)
                bne.w   .normal\~
                tst.b   FX_BLOOK(a3)
                bne.w   .normal\~
                cmpi.b  #9,FX_TARGET(a3)
                bne.w   .normal\~
                add.w   d1,d1
                movea.l WS_SOURCES-8(a0,d1.w),a4
                ECALL   \{tick}_pt
                lea     \tick(pc),a5
                move.l  a5,(a6)+
                move.l  DT_ROWS-DT_PAYLOAD(a4),(a6)+
                move.l  FX_FIRST(a3),(a6)+
                move.w  #9,(a6)+
                move.l  a4,(a6)+
                move.w  #LOOPW,(a6)+
                move.l  WS_SOURCES-4(a0,d1.w),(a6)+
                move.l  a4,FX_FIRST(a3)
                move.w  #9,FX_BLOOK(a3)
                .endif
                .if     (RH_KIND\key=RH_SQUARE)|(RH_KIND\key=RH_LOOP)
; Each control change here writes a count without a place reset.
                tst.b   d2
                bpl.w   \{tick}_done
                tst.b   FX_SELECT(a3)
                beq.w   \{tick}_rated
                RH_READ RH_COUNT\key,d3
                moveq   #7,d1
                and.b   d2,d1
                bset    #4,FX_ROWF(a3)
                move.b  d3,FX_COUNT(a3)
                move.b  d1,FX_SELECT(a3)
                .if     \i=1
                ECALL   ymxr_prdd
                move.b  d1,(a6)+
                move.b  d3,(a6)+
                .else
                .if     \i=0
                ERATE   d3,d1,$FFFFFA1F,$FFFFFA19
                .else
                ERATE   d3,d1,$FFFFFA21,$FFFFFA1B
                .endif
                .endif
                bra.w   \{tick}_done
                .endif
                .if     RH_KIND\key=RH_ONE
; Timer A starts a single row on R13 and resets the timer and place.
; Keep the frame of the start. The envelope writes still use _esel.
                cmpi.b  #13,FX_TARGET(a3)
                bne.w   .normal\~
                ESTOP   $F0,RH_CTRL\key,RH_DROP\key,RH_IPR\key
                lea     ymxr_eon(pc),a5
                bset    #0,(a5)
                move.b  #MARK_LOOP,FX_MARK(a3)
                moveq   #-1,d0
                move.w  WS_LEFT+2(a0),d0
                add.l   WS_NEXT(a0),d0
                addq.l  #1,d0
                move.l  d0,FX_FSTART(a3)
                movea.l WS_SOURCES-8(a0,d1.w),a4
                ECALL   ymxr_pone_effect0
                move.b  #13,(a6)+
                move.b  (a4),(a6)+
                move.l  a4,FX_FIRST(a3)
                move.b  #1,FX_SHAPE(a3)
                move.w  #13,FX_BLOOK(a3)
                bclr    #5,d2
                RH_READ RH_COUNT\key,d1
                EMB     d1,$FFFFFA1F
                move.b  d1,FX_COUNT(a3)
                bra.w   \{tick}_esel
                .endif
                .if     RH_KIND\key=RH_SYNC
; A reset on Timer D starts the sync of voice C. Emit the parameters
; for ymxr_pssc. The voice values and length come from this row.
                cmpi.b  #SHAPE_SYNCED,FX_SHAPE(a3)
                bne.w   .normal\~
                lea     ymxr_fv+(4*FV_STRIDE)(pc),a5
                cmpa.l  FX_FIRST(a3),a5
                bne.w   .normal\~
                ESTOP   $F0,RH_CTRL\key,RH_DROP\key,RH_IPR\key
                move.b  d1,FX_SELECT(a3)
                RH_READ RH_COUNT\key,d0
                EMB     d0,$FFFFFA25
                move.b  d0,FX_COUNT(a3)
                move.w  d1,d5
                lea     ymxr_sfv(pc),a3
                lea     ymxr_srow(pc),a4
                bsr.w   ymxr_srd2
                ECALL   ymxr_pssc
                move.w  4(a3),(a6)+
                moveq   #PADS,d0
                sub.b   8(a4),d0
                lsl.w   #3,d0
                move.w  d0,(a6)+
                move.w  #$FA1D,(a6)+
                move.b  #4,(a6)+
                move.b  d5,(a6)+
                move.w  #$F000,(a6)+
                lea     ymxr_sfresh(pc),a3
                st      1(a3)
                bra.w   \{tick}_done
                .endif
                .if     RH_KIND\key=RH_RATE
; Timer B changes the rate of a square or a pitch source. A running
; timer needs the protected pair of writes. A reset uses the writer.
                btst    #2,ymxr_eon(pc)
                bne.w   .normal\~
                cmpi.b  #SHAPE_SYNCED,FX_SHAPE(a3)
                beq.w   .normal\~
                RH_READ RH_COUNT\key,d3
                btst    #6,d2
                bne.s   .reset\~
                tst.b   FX_SELECT(a3)
                beq.s   .normal\~
                bset    #4,FX_ROWF(a3)
                move.b  d3,FX_COUNT(a3)
                move.b  d1,FX_SELECT(a3)
                ERATE   d3,d1,$FFFFFA21,$FFFFFA1B
                bra.w   \{tick}_done
.reset\~:       ESTOP   $F0,RH_CTRL\key,RH_DROP\key,RH_IPR\key
                EMB     d3,$FFFFFA21
                move.b  d3,FX_COUNT(a3)
                move.b  d1,FX_SELECT(a3)
                ECALL   ymxr_pcdb
                move.w  d1,(a6)+
                bra.w   \{tick}_done
                .endif
.normal\~:
                .endm

; d0.w indexes control, target, source and the optional tag.
; The sign bit of a pitch index marks a source change. Use the same
; count, source start, stop and rate paths for untagged records.
                .macro  RH_TIMER i,tick,key
rh_timer\key:
                moveq   #0,d0
                RH_READ RH_INDEX\key,d0
                beq.w   \{tick}_count
                .if     YMXR_CODED&RH_INLINE
                st      WS_CDIRTY(a0)
                .endif
                .if     RH_DOUBLE\key
                add.w   d0,d0
                .endif
                lea     rh_table\key-RH_BIAS\key(pc),a4
                adda.w  d0,a4
                .if     ^^defined RH_PLANS
                .if     RH_KIND\key
                RH_FAST \i,\tick,\key
                .endif
                .endif
                move.b  (a4)+,d2
                btst    #6,d2
                beq.s   .target\~
                .if     YMXR_CODED
                ESTOP   $F0,RH_CTRL\key,RH_DROP\key,RH_IPR\key
                .else
                andi.b  #$F0,RH_CTRL\{key}.w
                move.b  #RH_DROP\key,RH_IPR\{key}.w
                .endif
.target\~:      move.b  (a4)+,d1
                bpl.s   .source\~
                and.w   #$7F,d1
                move.b  d1,WS_FX+(\i*FX_SIZE)+FX_TARGET(a0)
                .if     YMXR_CODED=0
                bclr    #6,WS_FX+(\i*FX_SIZE)+FX_SHAPE(a0)
                .endif
.source\~:      move.b  (a4),d1
                bmi.w   \{tick}_sget
                bra.w   \{tick}_rate
                .endm

; A copy on these tunes can start only on a sync target. Test the
; fine value address and the select of its timer.
                .macro  RH_LOCK i,v,ctrl
                lea     ymxr_fv+(2*\v*FV_STRIDE)(pc),a5
                cmpa.l  WS_FX+(\i*FX_SIZE)+FX_FIRST(a0),a5
                bne.s   .out\~
                .if     YMXR_CODED
                tst.b   WS_FX+(\i*FX_SIZE)+FX_SELECT(a0)
                .else
                move.b  \ctrl.w,d0
                andi.b  #7,d0
                .endif
                beq.s   .out\~
                ori.w   #3<<(2*\v),d3
.out\~:
                .endm

                .macro  RH_COPY
                .if     (YMXR_CODED&RH_INLINE)=0
                .if     YMXR_CODED
                move.l  a6,-(sp)
                .endif
                moveq   #0,d3
                RH_LOCK RH_TIMER_A,RH_VOICE_A,RH_CTRL_A
                .if     RH_TWO
                RH_LOCK RH_TIMER_B,RH_VOICE_B,RH_CTRL_B
                .endif
                .if     YMXR_CODED
                bra.w   ymxr_csteps
                .else
                bra.w   ymxr_skregs
                .endif
                .endif
                .endm

; The code-slot player with recuts still needs both model checks.
                .macro  RH_FINISH
.played:
rh_finish       equ     *
                .if     YMXR_CODED&RH_INLINE
                bsr.w   ymxr_bcxon
                .endif
                bra.w   ymxr_played
                .endm

; Prepare tone periods at a3 and mark the voices in d4. In the compact
; form, zero skips both writes and a negative byte sets both registers.
                .macro  RH_PAIR fine,coarse,n
                RH_READ \coarse,d0
                move.b  d0,\n+1(a4)
                beq.s   .skip\~
                RH_READ \fine,d1
                move.b  d1,\n(a3)
                ori.w   #$100<<(\n/2),d4
                tst.b   d0
                bpl.s   .skip\~
                andi.b  #15,d0
                move.b  d0,\n+1(a3)
.skip\~:
                .endm

                .macro  RH_VALUE n,col
                btst    #\n,d5
                beq.s   .skip\~
                RH_READ \col,d0
                .if     \n&1
                andi.b  #15,d0
                .endif
                move.b  d0,\n(a3)
                ori.w   #$100<<(\n/2),d4
.skip\~:
                .endm

                .macro  RH_PREPARE
                moveq   #0,d4
                RH_READ RH_LENGTH,d1
                move.b  d1,6+RH_VARIABLE(a4)
                .if     RH_INLINE
                RH_PAIR RH_COL0,RH_COL1,0
                RH_PAIR RH_COL2,RH_COL3,2
                RH_PAIR RH_COL4,RH_COL5,4
                .else
                RH_READ RH_MASK,d5
                RH_VALUE 0,RH_COL0
                RH_VALUE 1,RH_COL1
                RH_VALUE 2,RH_COL2
                RH_VALUE 3,RH_COL3
                RH_VALUE 4,RH_COL4
                RH_VALUE 5,RH_COL5
                .endif
                .endm

; YMW writes a word to the chip or appends it to the register block.
                .macro  RH_WORD n,col
                move.w  #(\n<<8),d0
                RH_READ \col,d0
                YMW     d0
                .endm

                .macro  RH_TONES n,col
                move.b  \n+1(a4),d1
                beq.s   .out\~
                .if     \n=4
                KBIT    \n
                bne.s   .out\~
                .endif
                RH_WORD \n,\col
                tst.b   d1
                bpl.s   .out\~
                move.w  #((\n+1)<<8),d0
                move.b  d1,d0
                YMW     d0
.out\~:
                .endm

                .macro  RH_MASKED n,col
                btst    #\n,d5
                beq.s   .out\~
                .if     RH_LOCKS&(1<<\n)
                KBIT    \n
                bne.s   .out\~
                .endif
                RH_WORD \n,\col
.out\~:
                .endm

                .macro  RH_REGS
ymxr_sregs      equ     *
                .if     YMXR_ROWS
                SVOICES t,ymxr_skregs,1
                .else
ymxr_skregs:    lea     ymxr_sfv(pc),a3
                lea     ymxr_srow(pc),a4
                RH_PREPARE
                .endif
                .if     YMXR_CODED
                .if     RH_TWO=0
                cmpi.b  #SHAPE_SYNCED,WS_FX+(RH_TIMER_A*FX_SIZE)+FX_SHAPE(a0)
                bne.s   .skip\~
                .endif
                .else
                .if     RH_INLINE
                lea     ymxr_syn0(pc),a5
                cmpa.l  $134.w,a5
                bne.s   .skip\~
                .endif
                .endif
                bsr.w   ymxr_sfirst
.skip\~:
                .if     YMXR_ROWS=0
                move.b  6+RH_VARIABLE(a4),10+RH_VARIABLE(a4)
                .endif
rh_frame_values equ     *
                SFV
rh_tones        equ     *
                .if     YMXR_CODED
                lea     BS_WORDS(a2),a3
                .endif
ymxr_cstone0    equ     *
                .if     RH_INLINE
                RH_TONES 0,RH_COL0
                RH_TONES 2,RH_COL2
                RH_TONES 4,RH_COL4
                RH_READ RH_MIXER,d0
                beq.w   rh_finish
                .else
                RH_READ RH_MASK,d5
                RH_MASKED 0,RH_COL0
                RH_MASKED 1,RH_COL1
                RH_MASKED 2,RH_COL2
                RH_MASKED 3,RH_COL3
                RH_MASKED 4,RH_COL4
                RH_MASKED 5,RH_COL5
                tst.b   d5
                bpl.w   rh_finish
                .endif
                .if     YMXR_CODED
                lea     ymxr_afv(pc),a4
                .else
                lea     ymxr_fv(pc),a3
                .endif
                bra.w   ymxr_cnoise
                .endm

; A sync slot has the handler, two displacements, the fine register
; address and two frame values. Use the previous length for the first
; displacement until the source changes.
                .macro  RH_LENGTH_INDEX off,v
                moveq   #0,d1
                move.b  \off+\v(a4),d1
                add.w   d1,d1
                .endm
                .macro  RH_SLOT i,v,table,slot,temp,ptr,handler
                lea     \handler-2(pc),\ptr
                move.l  \ptr,(\slot)+
                .if     \v=RH_VARIABLE
                RH_LENGTH_INDEX 6,\v
                move.w  (\table,d1.w),\temp
                tst.b   36+\i(\table)
                sf      36+\i(\table)
                bne.s   .fresh\~
                RH_LENGTH_INDEX 10,\v
.fresh\~:       move.w  (\table,d1.w),(\slot)+
                move.w  \temp,(\slot)+
                .else
                sf      36+\i(\table)
; TWS_D1 is negative. Mask the low word before combining the pair.
rh_fixed        equ     *+2
                move.l  #(TWS_D1<<16)|(TWS_D1&$FFFF),(\slot)+
                .endif
                lea     ymxr_fv+(2*\v*FV_STRIDE)(pc),\ptr
                move.l  \ptr,(\slot)+
                move.w  2*\v-6(a4),(\slot)+
                .if     YMXR_CODED
                lea     ymxr_afv(pc),a3
                move.w  2*\v-6(a4),2*\v(a3)
                .endif
                andi.w  #$FFFF-($100<<\v),d4
                .endm

; Play tests the running vector. Advance tests the model for code slots.
                .macro  RH_ACTIVE i,v,vector,handler
                .if     YMXR_CODED
                .if     RH_TWO
                cmpi.b  #SHAPE_SYNCED,WS_FX+(\i*FX_SIZE)+FX_SHAPE(a0)
                bne.s   .next\~
                .endif
                RH_SLOT \i,\v,a5,a6,d5,a3,\handler
                .else
                .if     RH_INLINE=0
                lea     \handler(pc),a5
                cmpa.l  \vector.w,a5
                bne.s   .next\~
                .endif
                RH_SLOT \i,\v,a3,a1,d6,a5,\handler
                .endif
.next\~:
                .endm
                .macro  RH_LIVE_SYNC
                movem.l d6-d7/a1/a6,-(sp)
                lea     ymxr_slots(pc),a1
                lea     ymxr_sdisp(pc),a3
                RH_TARGETS
                .endm
                .macro  RH_EMIT_SYNC
                .if     RH_TWO
                move.l  d6,-(sp)
                .endif
                ECALL   ymxr_pfirstc
                .if     RH_TWO
                clr.w   (a6)+
                move.l  a6,d6
                .else
                move.w  #SLOT,(a6)+
                .endif
                lea     ymxr_sdisp(pc),a5
                RH_TARGETS
                .if     RH_TWO
                cmpa.l  d6,a6
                bne.s   .slots
                subq.l  #6,a6
                bra.s   .done
.slots:         move.l  a6,d0
                sub.l   d6,d0
                movea.l d6,a5
                move.w  d0,-2(a5)
                .endif
                clr.l   (a6)+
.done:          lea     ymxr_sfv(pc),a3
                .if     RH_TWO
                move.l  (sp)+,d6
                .endif
                rts
                .endm

                .macro  FIRST_WRITES
                move.w  d0,(a3)
                move.w  d1,TWS_ROWL-TWS_FIRST(a3)
                move.b  d2,(a5)
                move.b  d5,FV_STRIDE(a5)
                move.b  d2,TWS_W4-TWS_FIRST(a3)
                move.b  d5,TWS_W5-TWS_FIRST(a3)
                .endm
                .macro  FINISH_SYNC
                move.w  d6,sr
                movem.l (sp)+,d6-d7/a3/a5
                addq.l  #4,a2
                jmp     (a2)
                .endm

                .macro  RH_PLAY_SYNC
                movea.l (sp)+,a2
                movem.l d6-d7/a3/a5,-(sp)
                .if     RH_TWO
                move.w  (a2)+,d7
                .else
                addq.l  #2,a2
                .endif
                movea.l (a2)+,a3
                move.w  (a2)+,d0
                move.w  (a2)+,d1
                movea.l (a2)+,a5
                move.b  (a2)+,d2
                move.b  (a2)+,d5
                move.w  sr,d6
                .if     RH_TWO
                cmp.w   #SLOT,d7
                bne.s   .both
                .endif
                move.w  d6,d7
                or.w    #$0700,d7
                move.w  d7,sr
                FIRST_WRITES
                FINISH_SYNC

                .if     RH_TWO
.both:          ori.w   #$0700,sr
                FIRST_WRITES
                movea.l (a2)+,a3
                move.w  (a2)+,(a3)
                move.w  (a2)+,TWS_ROWL-TWS_FIRST(a3)
                movea.l (a2)+,a5
                move.b  (a2),(a5)
                move.b  (a2)+,TWS_W4-TWS_FIRST(a3)
                move.b  (a2),FV_STRIDE(a5)
                move.b  (a2)+,TWS_W5-TWS_FIRST(a3)
                FINISH_SYNC
                .endif
                .endm

                .include "YMXR.S"
