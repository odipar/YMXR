; Experimental DTX7 player steps. Assemble once per active timer with
; the offsets from the selected core. rhyme_stream.py supplies the
; constants and connects the steps to that core in the emulator.
;
; a0 is the workspace. a1 points to the row, except during sync setup.
; a6 is the next instruction in a code slot when CODE_SLOT is set.

; d0.w is the nonzero index. The count-only path stays in the core.
; A record is control, target, source and one byte of padding.
timer_record:
                .if     RECUT
                st      DIRTY(a0)
                .endif
                .if     DOUBLE_INDEX
                add.w   d0,d0
                .endif
                movea.l #RECORD_BASE,a4
                adda.w  d0,a4
                move.b  (a4)+,d2
                btst    #6,d2
                beq.s   .target
                .if     CODE_SLOT
; Emit the MFP stop and drop the pending tick in play.
                move.l  #$023800F0,(a6)+
                move.l  #((CONTROL&$FFFF)<<16)|$11FC,(a6)+
                move.l  #(DROP<<16)|(PENDING&$FFFF),(a6)+
                .else
                andi.b  #$F0,CONTROL.w
                move.b  #DROP,PENDING.w
                .endif
.target:        move.b  (a4)+,d1
                bpl.s   .source
                and.w   #$7F,d1
                move.b  d1,EFFECT(a0)
                .if     CODE_SLOT=0
                bclr    #6,EFFECT+SHAPE(a0)
                .endif
.source:        move.b  (a4),d1
; The caller adds the branches to the source and rate paths here.

; Only a sync can start copy from frame on these inputs. Test the
; address of its fine value and the select of its timer. During
; advance the timer model supplies the select.
copy_mask:
                .if     HAS_SYNC
                cmpi.l  #FINE,EFFECT+FIRST(a0)
                bne.s   .out
                .if     CODE_SLOT
                tst.b   EFFECT+SELECT_AT(a0)
                .else
                move.b  CONTROL.w,d0
                andi.b  #7,d0
                .endif
                beq.s   .out
                ori.w   #3<<(2*VOICE),d3
.out:
                .endif

; a4 points to the tone bytes. The next three bytes are the lengths
; for this row. The previous lengths start at offset 10. The first
; displacement uses the old length unless the handler just started.
; The second displacement always uses the length of this row.
                .macro  LENGTH_INDEX offset
                moveq   #0,d1
                move.b  \offset+VOICE(a4),d1
                add.w   d1,d1
                .endm
                .macro  SYNC_WORDS table,slot,temp
                move.l  #HANDLER-2,(\slot)+
                .if     VARIABLE
                LENGTH_INDEX 6
                move.w  (\table,d1.w),\temp
                tst.b   36+TIMER_ID(\table)
                sf      36+TIMER_ID(\table)
                bne.s   .fresh
                LENGTH_INDEX 10
.fresh:         move.w  (\table,d1.w),(\slot)+
                move.w  \temp,(\slot)+
                .else
                sf      36+TIMER_ID(\table)
                move.l  #(FIXED_DISP<<16)|FIXED_DISP,(\slot)+
                .endif
                move.l  #FINE,(\slot)+
                move.w  2*VOICE-6(a4),(\slot)+
                .endm

; Play writes the two frame values under the same interrupt mask as
; the displacements. Clear the bit for the later frame update.
sync_slot:
                .if     HAS_SYNC
                .if     CODE_SLOT
                SYNC_WORDS a5,a6,d5
                move.w  2*VOICE-6(a4),2*VOICE(a3)
                .else
                SYNC_WORDS a3,a1,d6
                .endif
                andi.w  #$FFFF-($100<<VOICE),d4
                .endif

; One play routine for the ring of code. The return address points
; to the slot length. Load the first group before masking interrupts.
; Only a tune with two sync targets can have a second group.
play_sync:
                .if     CODE_SLOT
                .if     TIMER_ID=0
                .macro  FIRST_WRITES
                move.w  d0,(a3)
                move.w  d1,ROW_WORD(a3)
                move.b  d2,(a5)
                move.b  d5,STRIDE(a5)
                move.b  d2,WRITE4(a3)
                move.b  d5,WRITE5(a3)
                .endm
                .macro  FINISH_SYNC
                move.w  d6,sr
                movem.l (sp)+,d6-d7/a3/a5
                addq.l  #4,a2
                jmp     (a2)
                .endm

                movea.l (sp)+,a2
                movem.l d6-d7/a3/a5,-(sp)
                .if     TWO_SYNC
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
                .if     TWO_SYNC
                cmp.w   #GROUP_SIZE,d7
                bne.s   .both
                .endif
                move.w  d6,d7
                or.w    #$0700,d7
                move.w  d7,sr
                FIRST_WRITES
                FINISH_SYNC

                .if     TWO_SYNC
.both:          ori.w   #$0700,sr
                FIRST_WRITES
                movea.l (a2)+,a3
                move.w  (a2)+,(a3)
                move.w  (a2)+,ROW_WORD(a3)
                movea.l (a2)+,a5
                move.b  (a2),(a5)
                move.b  (a2)+,WRITE4(a3)
                move.b  (a2),STRIDE(a5)
                move.b  (a2)+,WRITE5(a3)
                FINISH_SYNC
                .endif
                .endif
                .endif
steps_end:
