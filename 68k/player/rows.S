; rows.S - the ring of rows: the buffered player of a tune with deferred
; starts (BINARIES.md 2.12). YMXR.S includes this file if YMXR_ROWS is 1.
;
; Only the call of play can test whether the last tick of a source has come.
; The advance of this player therefore reads a row of the table into a slot,
; and does no other work of the frame. The call of play does the frame of the
; player without the ring (play.S), with the row of the slot. It arms,
; replaces and drops a deferred start as that player does (deferred.S), and a
; tick makes the start.
;
; A slot has the header of a slot with code (buffer.S), and the row at
; BS_CODE. The advance also makes the words of the register block, with the
; steps at ymxr_regs (play.S), and a host can change them before the call of
; play. Play writes the block after the effects.
;
; A sync or copy from frame can leave a register to the ticks, which only play
; can test. In a tune with one of these, play puts the words of the block back
; in the row (ymxr_bmerge) and does the register steps of that tune.
;
; For each effect that defers a start in the row, a slot also has an armed
; event (ymxr_events). Play arms the start from it, without a search for the
; source and its handler.

; The ring is empty. If an advance is running, the play call returns and
; leaves the chip and the timers as they are. If not, it runs the advance for
; one frame and plays that frame.
ymxr_bempty:
ymxr_bsy5:      tst.b   ($12345678).l           ; busy
                bne.w   ymxr_breturn
                move.l  a0,-(sp)
                bsr.w   YMXR_advance
                movea.l (sp)+,a0
                tst.l   d0
                beq.w   ymxr_breturn
ymxr_bri5:      move.w  ($12345678).l,d0
                bra.s   ymxr_bframe

; The play call. ymxr_row is the name that the SNDH core uses in every player
; (YMXR_sndh.S). a0 is the workspace. d0 returns 0, or -1 after the last row
; of a tune that plays once.
YMXR_play:
ymxr_row:
ymxr_bri3:      move.w  ($12345678).l,d0        ; the read index
ymxr_bwi4:      cmp.w   ($12345678).l,d0        ; the write index
                beq.s   ymxr_bempty
ymxr_bframe:
ymxr_bfr2:      lea     ($12345678).l,a1        ; the ring's first byte
                adda.w  d0,a1                   ; the slot
                tst.l   (a1)
                beq.w   ymxr_bover
                move.l  a6,-(sp)
                lea     BS_CODE(a1),a1          ; the row
                move.l  a1,WS_ROWAT(a0)
ymxr_bfrow:     bsr.w   ymxr_frow               ; or ymxr_bmerge
                movea.l WS_ROWAT(a0),a3
ymxr_bri4:      move.w  BS_NEXT-BS_CODE(a3),($12345678).l   ; the read index past it
                movea.l (sp)+,a6
ymxr_breturn:
                moveq   #0,d0
                rts
ymxr_bover:     moveq   #-1,d0
                rts

; The ring is full, so advance returns 0 without a frame.
ymxr_bfull:
ymxr_bsy3:      sf      ($12345678).l
                moveq   #0,d0
                rts
; The tune has played its last row. The first advance after it writes one slot
; for the end, with the address 0 for its register block, and play then
; returns -1. Every later advance returns without a frame.
ymxr_bend:      tst.b   WS_BUF+BF_ENDED(a0)
                bne.s   ymxr_bfull
                st      WS_BUF+BF_ENDED(a0)
                clr.l   BS_BLOCK(a3)
ymxr_bwi3:      move.w  d0,($12345678).l
ymxr_bsy4:      sf      ($12345678).l
                moveq   #1,d0
                rts

; An armed event for a deferred start. a1 is the row and a6 the workspace.
; The macro changes d0 to d5 and a3 to a5.
                .macro  EVENT   i,cs,cc
e\{cc}:         move.b  $7FFF(a1),d2            ; the control column
                bpl.s   .no\~
                btst    #3,d2
                beq.s   .no\~
e\{cs}          equ     *
                move.b  $7FFF(a1),d1            ; the source
                bpl.s   .no\~
                and.w   #$7F,d1
                beq.s   .no\~
                lea     8*\i+ymxr_timers(pc),a5
                lea     \i*EV_SIZE+ROW_MAX(a1),a4
                moveq   #2*\i,d4
                bsr.w   ymxr_event
.no\~:
                .endm

; YMXR_advance: copies the row that the reader has read into the slot at the
; write index, and reads the next row (BINARIES.md 2.12). a0 is the workspace.
; It returns 1 in d0.l if it wrote a frame, and 0 if the ring is full or the
; frame for the end is already there. d0-d5 and a0-a5 are clobbered; d6, d7
; and a6 are kept.
YMXR_advance:
ymxr_bsy1:      st      ($12345678).l           ; busy
ymxr_bwi1:      move.w  ($12345678).l,d0        ; the write index
ymxr_bfr1:      lea     ($12345678).l,a3        ; the ring's first byte
                adda.w  d0,a3                   ; the slot
                move.w  BS_NEXT(a3),d0          ; the ring is full where the
ymxr_bri1:      cmp.w   ($12345678).l,d0        ; slot after this one is the
                beq.s   ymxr_bfull              ; slot play reads next
ymxr_rpush:     move.l  a6,-(sp)                ; bra.s ymxr_bend after the last row
                movea.l a0,a6
                movea.l WS_STATE+IM_POINTER(a6),a1  ; the row
                lea     BS_CODE(a3),a2
ymxr_bgather:   bra.w   ymxr_bgathers           ; the live columns
ymxr_bgathers:
                .rept   ROW_MAX
                move.b  $7FFF(a1),(a2)+
                .endr
ymxr_bgathered: movea.l a3,a2                   ; the slot
                lea     BS_CODE(a2),a1
ymxr_events:
                PIECE   defer0_9
                EVENT   0,_15,_16
                ENDPIECE defer0_9
                PIECE   defer1_9
                EVENT   1,_19,_20
                ENDPIECE defer1_9
                PIECE   defer2_9
                EVENT   2,_23,_24
                ENDPIECE defer2_9
                PIECE   defer3_9
                EVENT   3,_27,_28
                ENDPIECE defer3_9
                bsr.w   ymxr_bsteps             ; the register block
ymxr_bkeep:     bsr.w   ymxr_bkept              ; or a branch to the next one
ymxr_bwi2:      move.w  BS_NEXT(a2),($12345678).l
ymxr_rcount:    subq.l  #1,WS_READS(a6)
                beq.s   ymxr_rend               ; last row of a tune played once
ymxr_rnext:     lea     WS_STATE(a6),a6
ymxr_bcall:     jsr     ($12345678).l           ; the reader's advance
ymxr_blast:     movea.l (sp)+,a6
ymxr_bsy2:      sf      ($12345678).l           ; busy
                moveq   #1,d0
                rts

ymxr_rend:      lea     ymxr_rpush(pc),a2
                move.w  #RPUSH_END,(a2)
                bra.s   ymxr_blast
RPUSH_END       equ     $6000+((ymxr_bend-ymxr_rpush-2)&$FF)
                .if     (ymxr_rpush+2-ymxr_bend)>128
                .error  "ymxr_bend is past a bra.s from ymxr_rpush"
                .endif

; One event, at a4. d1 is the source, d2 the control byte, d4 twice the effect
; and a5 its entry in ymxr_timers. A source of several columns, or one with a
; count, has the event of ymxr_arm, and the other fields are not written.
ymxr_event:     move.b  d1,EV_SOURCE(a4)
                lsl.w   #3,d1
                move.w  #ymxr_arm-ymxr_sgo,(a4)+
                move.l  WS_SOURCES-4(a6,d1.w),d0
                moveq   #-2,d3
                cmp.l   d0,d3
                bgt.s   .done
                move.w  #ymxr_sarm-ymxr_sgo,-2(a4)
                moveq   #$20,d3                 ; bit 5, at bit 7 of FX_ACUT
                and.b   d2,d3
                add.b   d3,d3
                add.b   d3,d3
                move.b  d3,(a4)+
                moveq   #7,d3
                and.b   d2,d3
                move.b  d3,(a4)+
                move.w  #INST_SEL,(a4)+
                move.b  7(a5),d5
                bpl.s   .alone
                move.w  #INSTS_SEL,-2(a4)
.alone:         and.b   #$7F,d5
                lsl.b   d5,d3
                move.b  d3,(a4)+
                addq.l  #1,a4                   ; EV_SOURCE
                move.w  #INST_SKIPW,(a4)+
                btst    #6,d2
                beq.s   .kept
                move.w  #$4E71,-2(a4)           ; a nop: the stop runs
.kept:          movea.l WS_SOURCES-8(a6,d1.w),a5
                lea     ymxr_at_tick(pc),a3
                tst.l   d0
                bpl.s   .handler
                lea     ymxr_at_square(pc),a3
                addq.l  #1,d0
                beq.s   .square
                lea     ymxr_at_one(pc),a3
.square:        subq.l  #1,d0
.handler:       adda.w  (a3,d4.w),a3
                move.l  a3,(a4)+
                move.l  d0,(a4)+
                move.l  a5,(a4)+
                move.l  DT_ROWS-DT_PAYLOAD(a5),(a4)+
                move.b  (a5),(a4)+
                move.b  1(a5),(a4)+
.done:          rts

; Play arms the event at a4, with the registers of ymxr_arm. a2 is the entry
; of the effect in ymxr_timers.
ymxr_sgo        equ     *+2
ymxr_armev:     move.w  (a4)+,d0
                jmp     ymxr_sgo(pc,d0.w)

; ymxr_sarm: ymxr_arm for a source of one column without a count, for an
; effect with no other start pending, no mapping and no cut. Any other start
; goes on at ymxr_arm.
ymxr_sarm:      tst.b   FX_PENDING(a3)
                bne.w   ymxr_arm
                .if     YMXR_MAP
                move.b  FX_MAP(a3),d0
                or.b    FX_CUT(a3),d0
                bne.w   ymxr_arm
                .endif
                movea.w 2(a2),a5
                move.b  (a5),d0
                and.b   6(a2),d0
                beq.w   .stopped
                lea     ymxr_park(pc),a5        ; no source connected before
                cmpa.l  FX_FIRST(a3),a5         ; the first start
                beq.w   .stopped
; The rate for the switch, and the installer.
                lea     ymxr_timers(pc),a1
                adda.w  4(a2),a1                ; the effect's installer
                .if     YMXR_MAP
                sf      FX_AMAP(a3)
                sf      FX_LOK(a3)
                move.b  (a4)+,FX_ACUT(a3)
                .else
                addq.l  #1,a4
                .endif
                tst.b   d1
                bne.s   .cnt
                btst    #4,d2
                bne.s   .cnt
                move.b  FX_COUNT(a3),d1
.cnt:           move.b  d1,FX_COUNT(a3)
                move.b  d1,INST_CNT(a1)
                move.b  (a4)+,FX_SELECT(a3)
                move.w  (a4)+,d0
                move.b  (a4)+,(a1,d0.w)
                addq.l  #1,a4
                move.w  (a4)+,INST_SKIP(a1)
; The row at which it starts, as in ymxr_arm.
                moveq   #0,d3
                btst    #5,d2
                beq.w   .place
; The bank to which the vector does not point. d0 is the running handler.
.placed:        moveq   #0,d4
                movea.w (a2),a5
                move.l  (a5),d0
                .if     YMXR_MAP
ymxr_sbank      equ     *
                cmp.l   #$12345678,d0           ; ymxr_bank1, from init
                .else
                lea     ymxr_bank1(pc),a5
                cmp.l   a5,d0
                .endif
                bcc.s   .bank
                move.w  #BANK,d4
.bank:          move.w  d4,FX_ABANK(a3)
                movea.l (a4)+,a5
                adda.w  d4,a5
                move.b  FX_TARGET(a3),d4
                move.b  d4,FX_TARGET+ARMOFF(a3)
                move.l  (a4)+,d1                ; the loop cell
                move.l  (a4)+,d5
                move.l  d5,FX_FIRST+ARMOFF(a3)
                move.l  (a4)+,FX_ROWS+ARMOFF(a3)
                tst.l   d1
                bmi.w   .shaped
                move.b  d4,TICK_SEL(a5)
                add.l   d5,d3
                .if     YMXR_PCREL
                lea     TICK_PTR(a5),a4
                sub.l   a4,d3
                move.w  d3,TICK_PTR(a5)
                tst.l   d1                      ; 0: the source plays once
                beq.s   .once
                sub.l   a4,d1
.once:          move.w  d1,TICK_CELL(a5)
                .else
                move.l  d3,TICK_PTR(a5)
                move.l  d1,TICK_CELL(a5)
                .endif
                LOOPHD  TICK_CELL,TICK_ONCEW
                clr.b   FX_SHAPE+ARMOFF(a3)
.armed:         move.l  a5,FX_ARMED(a3)
                move.l  a5,INST_VEC(a1)
; The hook, in the general handler. That of any other source is found in
; ymxr_arm.
                movea.l d0,a5
                move.b  FX_SHAPE(a3),d5
                .if     YMXR_MAP
                or.b    FX_RUN(a3),d5
                .endif
                bne.w   .other
                lea     TICK_LAST(a5),a5
                move.w  (a5),d4
                move.w  d4,FX_HOOKW(a3)
                move.w  d4,INST_BACKW(a1)
                move.l  a5,INST_BACKA(a1)
                move.l  a5,FX_HOOK(a3)
                movea.w 2(a2),a4
                move.b  6(a2),d4
                movea.l WS_ROWAT(a0),a1
                lea     YM_SELECT.w,a2
                move.w  sr,d5
                ori.w   #$0700,sr               ; one test and one word
                and.b   (a4),d4                 ; against a tick
                beq.s   .halted
                move.w  #TICK_HOOKW,(a5)
                st      FX_PENDING(a3)
                move.w  d5,sr
                moveq   #0,d0
                rts
; The timer has halted: the row makes a normal start.
.halted:        move.w  d5,sr
                bsr.s   .source
.stopped:       move.w  d3,d1                   ; the source
                lea     YM_SELECT.w,a2
                moveq   #1,d0
                rts
.other:         movea.l a1,a4
                movea.l WS_ROWAT(a0),a1
                bsr.s   .source
                movem.l d3/d6-d7/a6,-(sp)
                move.w  sr,-(sp)
                movea.l a2,a6
                bra.w   ymxr_arm_run
; The source again, in d3, out of the event. a1 is the row.
.source:        move.w  a3,d0
                sub.w   a0,d0
                sub.w   #WS_FX,d0
                lsr.w   #6,d0
                move.b  .events(pc,d0.w),d0
                moveq   #0,d3
                move.b  ROW_MAX+EV_SOURCE(a1,d0.w),d3
                rts
; Offsets of the four events, indexed by the record offset divided by 64.
                .if     FX_SIZE=100
.events:        dc.b    0,EV_SIZE,0,2*EV_SIZE,3*EV_SIZE,0
                .else
                .if     FX_SIZE<>64
                .error  "Check the index of the deferred events"
                .endif
.events:        dc.b    0,EV_SIZE,2*EV_SIZE,3*EV_SIZE
                .endif
; Without bit 5 it starts at the row after the last one of the running source,
; modulo R.
.place:
                .if     YMXR_MAP
                moveq   #0,d4
                move.b  FX_CRUN(a3),d4
                beq.s   .whole
                movea.l WS_TUNE(a0),a5          ; L of the running cut, out
                adda.l  TF_CUTS(a5),a5          ; of the cut index
                lsl.w   #3,d4
                move.l  -2(a5,d4.w),d3
                addq.l  #1,d3
                bra.s   .last
.whole:
                .endif
                move.b  FX_SHAPE(a3),d5
                cmp.b   #2,d5
                bcs.s   .header
                .if     YMXR_MAP
                cmp.b   #9,d5
                .else
                cmp.b   #6,d5
                .endif
                bhi.s   .header
                move.l  FX_ROWS(a3),d3
                bra.s   .last
.header:        movea.l FX_FIRST(a3),a5
                move.l  DT_ROWS-DT_PAYLOAD(a5),d3
.last:          move.l  EV_ROWS-EV_HANDLER(a4),d4
                move.l  d4,d5                   ; R a power of two: a mask
                subq.l  #1,d5
                and.l   d5,d4
                bne.s   .divide
                and.l   d5,d3
                bra.w   .placed
.divide:        move.l  EV_ROWS-EV_HANDLER(a4),d4
                pea     .placed(pc)
                bra.w   ymxr_rem
; A square and a source of one row, as in ymxr_arm.
.shaped:        addq.l  #1,d1
                bne.s   .onerow
                move.b  d4,SQ_SEL(a5)
                move.b  d4,SQ_OTHER+SQ_SEL(a5)
                move.b  (a4)+,SQ_VAL(a5)
                move.b  (a4)+,SQ_OTHER+SQ_VAL(a5)
                move.b  #$BF,FX_SHAPE+ARMOFF(a3)
                tst.l   d3
                beq.w   .armed
                lea     SQ_OTHER(a5),a5         ; the handler of row 1
                bra.w   .armed
.onerow:        move.b  d4,ONE_SEL(a5)
                move.b  (a4)+,ONE_VAL(a5)
                move.b  #1,FX_SHAPE+ARMOFF(a3)
                bra.w   .armed

; The place of the column of each register in the row of a slot.
ymxr_bplace:    dc.b    0,0,0,0,0,0,0,0,0,0,0,0,0,0
BKIND           equ     14
; For each register: the bit for a value of 0 if the column has no set bit
; (SPEC.md 1.1.2), and otherwise the mask of the marks in the column.
ymxr_bkind:     dc.b    6,$70,6,$70,6,$70,0,0,0,0,0,6,5,$60

; The advance of a tune that syncs a voice or copies from frame: copies the
; register block of the slot at a2, for ymxr_bmerge. Init writes the call only
; for such a tune. If it syncs a voice, init also writes a branch over the rts,
; to the voices of the row (sync.S, SVOICES). a1 is the row, and a3 is past the
; last word of the block. d0 to d5 and a3 to a5 are clobbered.
ymxr_bkept:     lea     BS_CODE+SR_BASE+SR_COUNT(a2),a4
                move.w  a3,d0
                lea     BS_COUNT(a2),a3
                move.w  (a3)+,(a4)+
                sub.w   a3,d0                   ; the bytes of the words
                addq.w  #2,d0
                and.w   #$FFFC,d0               ; four bytes for each two
                neg.w   d0
                move.w  d0,(a4)+
                .rept   7
                move.l  (a3)+,(a4)+
                .endr
ymxr_bvoices:   rts                             ; or a branch
                nop

; The frame of a tune that syncs a voice or copies from frame. The register
; steps of such a tune read the row and the voices of the slot (SVOICES). If a
; host has changed the register block, its words first go back into the row,
; and the voices are read again. If the tune only syncs, R6 to R13 remain in
; the block. a0 is the workspace and a1 the row. d0 to d5 and a2 to a5 are
; clobbered.
ymxr_bmerge:    lea     SR_BASE+SR_COUNT(a1),a3
                lea     BS_COUNT-BS_CODE(a1),a2
                cmpm.w  (a2)+,(a3)+
                bne.s   ymxr_bchanged
                move.w  (a3)+,d0
                jmp     .same(pc,d0.w)
                .rept   7
                cmpm.l  (a2)+,(a3)+
                bne.s   ymxr_bchanged
                .endr
.same:          bra.w   ymxr_frow
ymxr_bchanged:  lea     ymxr_bplace(pc),a4
                lea     BS_COUNT-BS_CODE(a1),a2
                move.w  (a2)+,d0                ; -6 times the words
                beq.w   ymxr_bagain             ; none: also none of R0 to R5
                movea.l a2,a3                   ; the words that remain
                moveq   #0,d3                   ; and their count
.word:          move.w  (a2)+,d1
                move.w  d1,d2
                lsr.w   #8,d2                   ; the register
ymxr_bmost      equ     *
                cmp.w   #14,d2
                bcs.s   .merge
                move.w  d1,(a3)+
                subq.w  #6,d3
                bra.s   .next
.merge:         moveq   #0,d4
                move.b  (a4,d2.w),d4
                lea     (a1,d4.w),a5            ; its column
                move.b  BKIND(a4,d2.w),d5
                beq.s   .set
                cmp.b   #$10,d5
                bcs.s   .whole
                and.b   (a5),d5                 ; the marks beside the value
                and.b   #$0F,d1
                or.b    d5,d1
.set:           or.b    #$80,d1                 ; the set bit
                move.b  d1,(a5)
                bra.s   .next
.whole:         move.b  d1,(a5)
                bne.s   .next
                addq.w  #1,d2                   ; a 0: its bit in the coarse
                cmp.w   #12,d2                  ; column, or in that of R13
                bcs.s   .mark
                moveq   #13,d2
.mark:          move.b  (a4,d2.w),d4
                bset    d5,(a1,d4.w)
.next:          addq.w  #6,d0
                bne.s   .word
                move.w  d3,BS_COUNT-BS_CODE(a1)
ymxr_bagain:    bra.w   ymxr_frow               ; or the voices again
; Writes the reads of the row into the advance. The slot of a live column is
; in the column map of the table (init.S, ymxr_col), and slot n is n strides
; after the pointer of the reader. The row in a slot of the ring has the live
; columns, one after the other. In a tune that syncs a voice or copies from
; frame, the columns of the registers that are constant come after these,
; because a host can change every register (ymxr_bmerge). In any other tune
; they have the place $FF, and ymxr_col makes their reads moves of the
; constant. The last reads of the block are used, and the branch before the
; block goes to the first of these. a0 is the payload of the table, d3 the stride, and a6 the
; workspace. d0 to d2, d4, a1 and a3 to a5 are clobbered.
ymxr_gathers:   moveq   #1,d0                   ; the map, as in ymxr_col
                add.b   DT_VARIANT-DT_PAYLOAD(a0),d0
                and.w   #2,d0
                lea     8(a0,d0.w),a3
                movea.l a3,a1
                move.w  DT_COLUMNS-DT_PAYLOAD(a0),d1
                moveq   #0,d2                   ; the live columns
                bra.s   .next
.column:        cmp.b   #$FF,(a1)+              ; a1 is then at the values of
                beq.s   .next                   ; the constant columns
                addq.w  #1,d2
.next:          dbra    d1,.column
                move.w  d2,d4                   ; the next place
                move.w  d5,-(sp)
                movea.l WS_TUNE(a6),a5
                move.b  TF_SYNC(a5),d5          ; bit 7: a sync, or copy from
                or.b    WS_EFFECTS(a6),d5       ; frame
                lea     ymxr_bplace(pc),a4
                moveq   #14-1,d1
.place:         move.b  (a3)+,d0
                cmp.b   #$FF,d0
                bne.s   .placed
                tst.b   d5
                bpl.s   .placed
                move.b  d4,d0
                addq.w  #1,d4
.placed:        move.b  d0,(a4)+
                dbra    d1,.place
                move.w  (sp)+,d5
                lea     ymxr_bgathered(pc),a4
                move.w  d4,d0
                add.w   d0,d0
                add.w   d0,d0
                suba.w  d0,a4                   ; the first read
                lea     ymxr_bgather+2(pc),a3
                move.l  a4,d0
                sub.l   a3,d0
                move.w  d0,(a3)
                sub.w   d2,d4                   ; the constant ones
                moveq   #0,d0
                bra.s   .read
.each:          move.w  #$14E9,(a4)+            ; move.b d16(a1),(a2)+
                move.w  d0,(a4)+
                add.w   d3,d0
.read:          dbra    d2,.each
                bra.s   .value
.constant:      move.w  #$14FC,(a4)+            ; move.b #value,(a2)+
                moveq   #0,d0
                move.b  (a1)+,d0
                move.w  d0,(a4)+
.value:         dbra    d4,.constant
                lea     ymxr_bkeep(pc),a3
                move.l  #$60000002,(a3)         ; bra.w to the next one
                lea     ymxr_frow(pc),a4
                lea     ymxr_bmost+2(pc),a3
                move.w  #14,(a3)
                tst.b   WS_EFFECTS(a6)          ; copy from frame
                bmi.s   .merged
                move.w  #6,(a3)
                movea.l WS_TUNE(a6),a1
                tst.b   TF_SYNC(a1)             ; a sync
                bpl.s   .aim
.merged:        lea     ymxr_bkeep(pc),a3
                move.l  #$61000000+((ymxr_bkept-ymxr_bkeep-2)&$FFFF),(a3)
                lea     ymxr_bmerge(pc),a4
.aim:           lea     ymxr_bfrow+2(pc),a3
                move.l  a4,d0
                sub.l   a3,d0
                move.w  d0,(a3)
                rts

; Sets up the ring at init. a3 is the header of the host, or 0 for the ring of
; two slots in the workspace. a6 is the workspace. d0 returns -1 for a ring of
; fewer than two slots, and otherwise 0. The addresses of the header and the
; ring are written into the immediates of the play call and the advance. d0 to
; d3 and a0 to a4 are clobbered.
ymxr_bring:     move.w  #SLOT_ROWS,d3
                move.l  a3,d0
                bne.s   .host
                lea     WS_BUF+BF_HEAD(a6),a3
                lea     WS_BUF+BF_RING(a6),a2
                move.l  a2,(a3)
                move.l  #2*SLOT_ROWS,4(a3)
                clr.l   16(a3)
                clr.l   20(a3)
.host:          clr.l   8(a3)                   ; the indices
                clr.l   12(a3)                  ; busy
                move.l  4(a3),d0                ; the slots, of a ring within
                cmp.l   #32766,d0               ; 32,766 bytes, the reach of a
                bls.s   .fits                   ; word's index
                move.l  #32766,d0
.fits:          divu    d3,d0
                cmp.w   #2,d0
                bcs.s   .small
                move.w  d0,d2
                movea.l (a3),a2
                moveq   #0,d1
.slot:          lea     BS_MARK(a2),a4
                move.l  a4,BS_BLOCK(a2)
                move.w  #56,(a4)
                add.w   d3,d1
                subq.w  #1,d2
                bne.s   .on
                moveq   #0,d1                   ; the last slot's next is the
.on:            move.w  d1,BS_NEXT(a2)          ; first
                clr.w   BS_COUNT(a2)
                adda.w  d3,a2
                tst.w   d1
                bne.s   .slot
                clr.b   WS_BUF+BF_ENDED(a6)
                lea     ymxr_rpush(pc),a2
                move.w  #$2F0E,(a2)             ; move.l a6,-(sp)
                move.l  WS_ROWS(a6),WS_READS(a6)
                bne.s   .rows
                move.w  #RPUSH_END,(a2)         ; empty subtune
.rows:          lea     ymxr_rcount(pc),a2
                move.w  #$53AE,(a2)             ; subq.l #1,d16(a6)
                move.l  WS_R(a6),d0
                cmp.l   WS_RR(a6),d0
                beq.s   .once
; On repeat, skip the count. The reader advances through the loop.
                move.w  #$6000+ymxr_rnext-ymxr_rcount-2,(a2)
.once:
                lea     ymxr_bsites(pc),a2
                lea     ymxr_bodd(pc),a4
.site:          move.w  (a2)+,d0                ; the immediate, from
                beq.s   .sited                  ; ymxr_bodd, then the
                move.w  (a2)+,d1                ; header's field, -1 the ring
                bmi.s   .first
                lea     (a3,d1.w),a1
                move.l  a1,(a4,d0.w)
                bra.s   .site
.first:         move.l  (a3),(a4,d0.w)
                bra.s   .site
.sited:         moveq   #0,d0
                rts
.small:         moveq   #-1,d0
                rts
; An odd address: the offset of an even one from it is then never 0, and a 0
; ends the table.
ymxr_bodd       equ     *+1
ymxr_bsites:    dc.w    ymxr_bsy1+2-ymxr_bodd,12
                dc.w    ymxr_bsy2+2-ymxr_bodd,12
                dc.w    ymxr_bsy3+2-ymxr_bodd,12
                dc.w    ymxr_bsy4+2-ymxr_bodd,12
                dc.w    ymxr_bsy5+2-ymxr_bodd,12
                dc.w    ymxr_bri1+2-ymxr_bodd,8
                dc.w    ymxr_bri3+2-ymxr_bodd,8
                dc.w    ymxr_bri4+4-ymxr_bodd,8
                dc.w    ymxr_bri5+2-ymxr_bodd,8
                dc.w    ymxr_bwi1+2-ymxr_bodd,10
                dc.w    ymxr_bwi2+4-ymxr_bodd,10
                dc.w    ymxr_bwi3+2-ymxr_bodd,10
                dc.w    ymxr_bwi4+2-ymxr_bodd,10
                dc.w    ymxr_bfr1+2-ymxr_bodd,-1
                dc.w    ymxr_bfr2+2-ymxr_bodd,-1
                dc.w    0
