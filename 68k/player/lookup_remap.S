; lookup_remap.S - a remap. It replaces the mapping of a running source, moves
; the source between a handler with a lookup and one without, and moves the
; hook of a deferred start with it.

; The bits of the select in the control register, for the timer of each
; effect. The buffered player reads the select from the record of the effect
; instead, where it is in bits 2 to 0 for every timer (effect.S, _remap).
                .if     YMXR_BUFFERED
ymxr_sels:      dc.b    $07,$07,$07,$07
                .else
ymxr_sels:      dc.b    $07,$07,$07,$70
                .endif

; ymxr_remap: a remap (SPEC.md 1.10.2). It stores the mapping for later
; starts. If the timer is running, it also replaces the mapping of the running
; source. The place and the rate of that source do not change.
;
; - d1 is the mapping, 0 to 127, d4 the effect, a3 its record, d0 the control
;   register of its timer and d2 the control byte. If the row resets the
;   timer, d3 is the control register from before that.
; - d0, d1, d3 to d5 and a3 to a5 are clobbered. On return a2 is the select
;   register of the chip.
;
; If the cache is valid, the frame changes the page itself (the remap in
; EFFECT) and does not call this. Here, a square or a source of one row gets
; new values in its immediates. For any other source, either the page of its
; lookup handler changes (ymxr_page), or it moves between a handler with a
; lookup and one without (ymxr_move). The record then caches the lookup
; handler.
;
; A deferred start keeps the mapping that it had when it was deferred. The
; record is first updated if a tick has performed the start, and then the
; remap is done with the timer masked (effect.S, MASK), except while a page
; is filled. If the start is performed during that time, the source that is
; then running is remapped. If the source moves to another handler, the hook
; moves too (ymxr_rehook).
ymxr_remap:     move.b  d1,FX_MAP(a3)           ; the kept mapping
                .if     YMXR_DEFER&(YMXR_BUFFERED=0)
                tst.b   FX_PENDING(a3)          ; a start pending: below
                bne.w   .slow
                .endif
                tst.b   d2                      ; the select bits: 0 on a
                bpl.s   .live                   ; stopped timer, and as they
                btst    #6,d2                   ; were before the reset where
                beq.s   .live                   ; the row resets the timer
                move.b  d3,d0
.live:          and.b   ymxr_sels(pc,d4.w),d0
                beq.s   .kept
                cmp.b   FX_RUN(a3),d1           ; the mapping it runs
                bne.s   .moved
.kept:          rts
; Any other remap while the timer is running. d7 gets the running mapping, the
; record the new one, and a6 the address of the vector. The frame enters here
; if it has already stored the mapping, the timer is running and no start is
; deferred.
.moved:
ymxr_rmove      equ     *
                .if     YMXR_BUFFERED
; The buffered player finds the running handler from the model (buffer.S,
; ymxr_brun), and appends the writes of the remap to the code of the frame at
; a6. A start that is deferred in the model is also deferred at play, because
; the record changes in the pass of the frame in which the switch happens
; (buffer.S, ymxr_mperf).
                movem.l d2/d6-d7/a1,-(sp)
                move.w  d4,d6                   ; the effect
                move.b  FX_RUN(a3),d7
                move.b  d1,FX_RUN(a3)
                move.w  d4,d5
                bsr.w   ymxr_brun               ; a5 the running handler
                moveq   #0,d4                   ; and its bank
                .if     YMXR_DEFER
                tst.w   FX_BBANK(a3)
                beq.s   .bbank
                moveq   #1,d4
.bbank:
                .endif
                .else
                movem.l d2/d6-d7/a1/a6,-(sp)
                .if     YMXR_DEFER
                clr.w   -(sp)                   ; no bit to set again
                .endif
                move.w  d4,d6                   ; the effect
                move.b  FX_RUN(a3),d7
                move.b  d1,FX_RUN(a3)
                lsl.w   #3,d4
                lea     ymxr_timers(pc),a6
                movea.w (a6,d4.w),a6            ; the vector
                .if     YMXR_DEFER
                bra.s   .vec
; If a start is deferred, the record is first updated if a tick has performed
; it. Then the bits of the select are read as above.
.slow:          movem.l d2/d6-d7/a1/a6,-(sp)
                move.w  d4,d6                   ; the effect
                lea     ymxr_timers(pc),a6
                move.w  d4,d0
                lsl.w   #3,d0
                adda.w  d0,a6                   ; its timer
                movem.w ymxr_emasks-ymxr_timers(a6),d7/a2
                MASK    d7,(a2),d5
                move.w  d7,-(sp)                ; the bit to set again
                moveq   #0,d5                   ; left pending
                bsr.w   ymxr_pend
                bne.s   .on
                UNMASK  d7,(a2)                 ; the tick has performed it
                clr.w   (sp)
.on:            movea.w 2(a6),a4                ; the select bits of its
                move.b  (a4),d5                 ; control register: 0 on a
                tst.b   d2                      ; stopped timer, and as they
                bpl.s   .sel                    ; were before the reset where
                btst    #6,d2                   ; the row resets the timer
                beq.s   .sel
                move.b  d3,d5
.sel:           and.b   6(a6),d5
                movea.w (a6),a6                 ; the vector
                beq     .done
                move.b  FX_RUN(a3),d7           ; the mapping it runs
                cmp.b   d7,d1
                beq     .done
                move.b  d1,FX_RUN(a3)
                .endif
.vec:
ymxr_remap_vec  equ     *                       ; (pitch_wait.S)
                movea.l (a6),a5                 ; the running handler
                moveq   #0,d4                   ; and its bank
                .if     YMXR_DEFER
                lea     ymxr_bank1(pc),a4
                cmpa.l  a4,a5
                bcs.s   .bank
                moveq   #1,d4
.bank:
                .endif
                .endif
                move.b  FX_SHAPE(a3),d0
                bmi     .square
                cmp.b   #1,d0
                beq     .one
                .if     YMXR_BUFFERED=0
                WBASE   a5
                .endif
                bsr     ymxr_kindof
                move.w  d0,d2                   ; the lookup kind
                move.w  d1,d3                   ; the identity's
                tst.b   FX_RUN(a3)
                beq.w   .toid
                mulu    #KD_SIZE,d0
                lea     ymxr_kinds(pc),a2
                adda.w  d0,a2
                move.b  KD_FILL(a2),d5
                .if     YMXR_BUFFERED
; In the buffered player the shape SHAPE_SYNCED, the handler for a sync
; target, is above the shapes for a marked source with a cut. The first
; register of the running handler comes from the model.
                cmp.b   #7,FX_SHAPE(a3)         ; a marked source on a counted
                bcs.s   .unmarked               ; kind, under a cut
                cmp.b   #SHAPE_SYNCED,FX_SHAPE(a3)
                bcs.w   .marked
.unmarked:      cmp.w   #1,d2                   ; a counted source on setR7
                bne.s   .kind                   ; writes the ports' bits: R7
                cmp.b   #7,FX_BSEL(a3)          ; in the running handler
                bne.s   .kind
                .else
                cmp.b   #7,FX_SHAPE(a3)         ; a marked source on a counted
                bcc.w   .marked                 ; kind, under a cut
                cmp.w   #1,d2                   ; a counted source on setR7
                bne.s   .kind                   ; writes the ports' bits: R7
                cmp.b   #7,TICK_SEL(a5)         ; in the running handler, as
                bne.s   .kind                   ; ymxr_kindof reads it
                .endif
                moveq   #2,d5
.kind:
                .if     YMXR_DEFER&(YMXR_BUFFERED=0)
                tst.b   FX_PENDING(a3)
                bne     .pfill
                .endif
                bsr     ymxr_page               ; d0 the page
.cache:         moveq   #0,d1                   ; the cache: the fill kind's
                move.b  d5,d1                   ; table,
                add.w   d1,d1
                add.w   d1,d1
                move.l  FX_LMAPS(a3,d1.w),FX_LMAP(a3)
                move.b  d5,FX_LKEY+1(a3)        ; the fill kind and
                .if     YMXR_DEFER              ; the bank, in force with no
                move.b  d4,FX_LBANK(a3)         ; start pending
                tst.b   FX_PENDING(a3)
                seq     FX_LOK(a3)
                .else
                st      FX_LOK(a3)
                .endif
                .if     YMXR_DEFER              ; its page byte: bank, effect,
                move.w  d4,d1                   ; then kind
                lsl.w   #2,d1
                add.w   d6,d1
                .else
                move.w  d6,d1
                .endif
                mulu    #LOOK_KINDS,d1
                add.w   d2,d1
                lea     ymxr_htab(pc),a4
                move.b  (a4,d1.w),d5            ; the page byte of page 0
                move.b  d5,FX_LHIGH(a3)
                add.b   d5,d0
                move.w  KD_PAGE(a2),d1
                tst.b   d7
                beq.s   .tolook
                lea     0(a5,d1.w),a4           ; the page byte, cached
                move.l  a4,FX_LBYTE(a3)
                .if     YMXR_BUFFERED
                move.w  #$13FC,(a6)+            ; move.b #page,(page byte).l
                move.w  d0,(a6)+
                move.l  a4,(a6)+
                .else
                move.b  d0,(a4)                 ; one write, which no tick
                .endif
                bra     .done                   ; splits
.tolook:        bsr     ymxr_at                 ; the instance, its page byte
                lea     0(a4,d1.w),a1           ; cached, and written before
                move.l  a1,FX_LBYTE(a3)         ; the vector names it
                .if     YMXR_BUFFERED
                move.w  #$13FC,(a6)+            ; move.b #page,(page byte).l
                move.w  d0,(a6)+
                move.l  a1,(a6)+
                .else
                move.b  d0,(a1)
                .endif
                movea.l a2,a1                   ; names it
                move.w  d3,d0
                mulu    #KD_SIZE,d0
                lea     ymxr_kinds(pc),a2
                adda.w  d0,a2                   ; from the identity's handler
                .if     YMXR_DEFER
                move.w  d2,-(sp)                ; the kind, to hook after the
                .endif                          ; move writes the loop word
                .if     YMXR_BUFFERED
                st      FX_BLOOK(a3)            ; the model: the instance, and
                .if     YMXR_DEFER              ; the move appended, in one
                bsr.w   ymxr_belock             ; window with the hook's
                .endif
                bsr.w   ymxr_emove
                .else
                bsr     ymxr_move
                .endif
                .if     YMXR_DEFER
                move.w  (sp)+,d0
                .if     YMXR_BUFFERED
                bsr.w   ymxr_brehook
                .else
                bsr     ymxr_rehook
                .endif
                .endif
                bra     .done
.toid:          sf      FX_LOK(a3)              ; the identity's handler
                move.w  d3,d0
                mulu    #KD_SIZE,d0
                lea     ymxr_kinds(pc),a2
                adda.w  d0,a2
                bsr     ymxr_at                 ; the identity's handler
                movea.l a2,a1
                move.w  d2,d0
                mulu    #KD_SIZE,d0
                lea     ymxr_kinds(pc),a2
                adda.w  d0,a2                   ; from the lookup instance
                .if     YMXR_DEFER
                move.w  d3,-(sp)                ; the kind, to hook after the
                .endif                          ; move writes the loop word
                .if     YMXR_BUFFERED
                sf      FX_BLOOK(a3)            ; the model: the identity's
                .if     YMXR_DEFER              ; handler, and the move
                bsr.w   ymxr_belock             ; appended, in one window
                .endif                          ; with the hook's
                bsr.w   ymxr_emove
                .else
                bsr     ymxr_move
                .endif
                .if     YMXR_DEFER
                move.w  (sp)+,d0
                .if     YMXR_BUFFERED
                bsr.w   ymxr_brehook
                .else
                bsr     ymxr_rehook
                .endif
                .endif
                bra     .done
                .if     YMXR_DEFER&(YMXR_BUFFERED=0)
; Fills the page without the mask, and then masks the timer and reads the
; vector again. If a tick has performed the deferred start in the meantime,
; the record is updated, and the remap is done for the new source.
.pfill:         move.w  a6,d1
                IMROF   d1,a1
                move.w  (sp),d1
                UNMASK  d1,(a1)
                bsr     ymxr_page
                swap    d0                      ; the page, kept
                MASK    d1,(a1),d0
                swap    d0
                move.w  d1,(sp)
                movea.l (a6),a4
                WBASE   a4
                cmpa.l  a4,a5
                beq     .cache
                bsr.w   ymxr_take
                UNMASK  d1,(a1)
                clr.w   (sp)
                move.b  FX_MAP(a3),d1
                move.b  FX_RUN(a3),d7
                cmp.b   d7,d1
                beq     .done
                move.b  d1,FX_RUN(a3)
                bra     .vec
                .endif
                .if     YMXR_LOOPS
                ENDPIECE lookup_9
                .endif
.square:
                .if     YMXR_LOOPS<>1
                .if     YMXR_LOOPS
                PIECE   lookup_10
                .endif
; A square: maps the values of both rows, and writes each into its handler.
; The two writes have no window. A tick between them plays the old value of
; its row or the new one, as before or after the remap.
                movea.l FX_FIRST(a3),a4
                move.b  (a4),d1
                move.b  1(a4),d3
                moveq   #0,d0
                move.b  FX_RUN(a3),d0
                beq.s   .levels
                bsr     ymxr_tab
                move.b  d1,d0
                bsr     ymxr_entry
                move.b  d0,d1                   ; row 0's level
                move.b  d3,d0
                bsr     ymxr_entry
                move.b  d0,d3                   ; row 1's
.levels:
                .if     YMXR_BUFFERED
; The buffered player appends the two writes: move.b #level,(SQ_VAL).l, for
; the handler of row 0 and that of row 1.
                lea     SQ_VAL(a5),a5
                move.w  #$13FC,(a6)+
                move.w  d1,(a6)+
                move.l  a5,(a6)+
                lea     SQ_OTHER(a5),a5
                move.w  #$13FC,(a6)+
                move.w  d3,(a6)+
                move.l  a5,(a6)+
                bra.s   .done
                .else
                tst.b   SQ_VAL(a5)              ; the vector names one of the
                bpl.s   .row0                   ; two: from it to that of
                lea     -SQ_OTHER(a5),a5        ; row 0
.row0:          move.b  d1,SQ_VAL(a5)
ymxr_rlevel     equ     *                       ; between the two writes: the
                move.b  d3,SQ_OTHER+SQ_VAL(a5)  ; rig's boundary (inside)
                .if     YMXR_DEFER
                bra.s   .done
                .else
                bra.w   .done                   ; past the piece loop_6
                .endif
                .if     YMXR_LOOPS
                ENDPIECE lookup_10
                .endif
                .endif
                .endif
                .if     YMXR_LOOPS
; A short loop or a square: writes its rows again, with the new mapping. A link
; with the short loops has this piece instead of the one above. The register is
; that of the running handler, because a row can have set another target for
; the next start (SPEC.md 5.2.1).
                PIECE   loop_6
                add.w   d6,d6
                lea     ymxr_at_square(pc),a5
                adda.w  (a5,d6.w),a5            ; the handler of row 0
                movea.l FX_FIRST(a3),a4
                move.w  DT_ROWS+2-DT_PAYLOAD(a4),d0
                movep.w SQ_SEL(a5),d3
                bsr.w   ymxr_lprows
                bra.w   .done
                ENDPIECE loop_6
                PIECE   lookup_11
                .endif
; A source of one row: its value is one write.
.one:           movea.l FX_FIRST(a3),a4
                move.b  (a4),d1
                moveq   #0,d0
                move.b  FX_RUN(a3),d0
                beq.s   .put
                bsr     ymxr_tab
                move.b  d1,d0
                bsr     ymxr_entry
                move.b  d0,d1
.put:
                .if     YMXR_BUFFERED
                move.w  #$13FC,(a6)+            ; move.b #entry,(ONE_VAL).l
                move.w  d1,(a6)+
                pea     ONE_VAL(a5)
                move.l  (sp)+,(a6)+
                .else
                move.b  d1,ONE_VAL(a5)
                .endif
.done:
ymxr_remap_done equ     *
                .if     YMXR_DEFER&(YMXR_BUFFERED=0)
                move.w  (sp)+,d0                ; the bit to set again
                beq.s   .unmasked
                move.w  a6,d1
                IMROF   d1,a2
                UNMASK  d0,(a2)
.unmasked:
                .endif
                .if     YMXR_BUFFERED
                movem.l (sp)+,d2/d6-d7/a1
                .else
                movem.l (sp)+,d2/d6-d7/a1/a6
                .endif
                lea     YM_SELECT.w,a2
                rts
; A marked source with a cut uses the marked form of the page (ymxr_xfill).
; This is the piece cut_2 of the block for the cut.
                .if     YMXR_LOOPS
                ENDPIECE lookup_11
                .else
                ENDPIECE lookup_1
                .endif
                PIECE   cut_2
.marked:        moveq   #0,d0
                move.b  FX_SHAPE(a3),d0
                bsr.w   ymxr_xfill
                bra     .kind
                ENDPIECE cut_2
                PIECE   lookup_2

; ymxr_move: moves the running source from the handler at a5, which a2
; describes, to that at a4, which a1 describes. Both have the same shape.
;
; The register and the loop cell of each column are copied with interrupts
; enabled, because the vector does not point at the new handler yet. Then, at
; level 7, it copies the place of each column and that of the last row, and
; writes the vector at a6. The next tick therefore reads the row after that of
; the last tick.
;
; With YMXR_PCREL, a place and a loop cell are displacements from the read of
; their column. They are corrected for the distance between the two reads. The
; place of the last row is corrected with that of the first column. d0 to d5
; and d7 are clobbered.
ymxr_move:      move.w  KD_COLS(a2),d4
                moveq   #0,d3                   ; four bytes a column
                moveq   #0,d7                   ; CELL_STRIDE a column
.pre:           move.w  KD_SEL(a2,d3.w),d0
                move.w  KD_SEL(a1,d3.w),d1
                move.b  (a5,d0.w),(a4,d1.w)     ; the register
                move.w  KD_CELLS(a2),d0
                add.w   d7,d0
                move.w  KD_CELLS(a1),d1
                add.w   d7,d1
                .if     YMXR_PCREL
                move.w  (a5,d0.w),d0            ; the loop cell, 0 where the
                beq.s   .once                   ; source plays once
                add.w   a5,d0                   ; the row, in its low word
                add.w   KD_PTR(a2,d3.w),d0
                sub.w   a4,d0                   ; from the new read
                sub.w   KD_PTR(a1,d3.w),d0
.once:          move.w  d0,(a4,d1.w)
                .else
                move.l  (a5,d0.w),(a4,d1.w)
                .endif
                addq.w  #4,d3
                add.w   #CELL_STRIDE,d7
                dbra    d4,.pre
                move.w  KD_CELLS(a1),d1         ; the loop word, out of the
                .if     YMXR_PCREL              ; first loop cell
                tst.w   (a4,d1.w)
                .else
                tst.l   (a4,d1.w)
                .endif
                bne.s   .loop0
                move.w  KD_ONCEW(a1),-2(a4,d1.w)
                bra.s   .head
.loop0:         move.w  #LOOPW,-2(a4,d1.w)
.head:          move.w  KD_COLS(a2),d4
                moveq   #0,d3
                move.w  sr,-(sp)
                ori.w   #$0700,sr
.place:         move.w  KD_PTR(a2,d3.w),d0
                move.w  KD_PTR(a1,d3.w),d1
                .if     YMXR_PCREL
                move.w  (a5,d0.w),d2            ; the place, from the old read
                add.w   d0,d2
                add.w   a5,d2
                sub.w   d1,d2                   ; from the new read
                sub.w   a4,d2
                move.w  d2,(a4,d1.w)
                .else
                move.l  (a5,d0.w),(a4,d1.w)
                .endif
                addq.w  #4,d3
                dbra    d4,.place
                move.w  KD_LASTP(a2),d0         ; the last row's place, as
                beq.s   .aim                    ; far past the first place
                move.w  (a5,d0.w),d2
                sub.w   TICK_PTR+PLACE_LO(a5),d2
                add.w   TICK_PTR+PLACE_LO(a4),d2
                move.w  KD_LASTP(a1),d1
                move.w  d2,(a4,d1.w)
.aim:
                .if     YMXR_BUFFERED
                move.w  a6,d0                   ; bit 0: the write before the
                btst    #0,d0                   ; handler (ticks.S, TSAFE)
                beq.s   .even
                move.b  WSAFE_SEL(a5),WSAFE_SEL(a4)
                subq.l  #WSAFE,a4
                subq.l  #1,a6
.even:          move.l  a4,(a6)                 ; the vector
                .else
                move.l  (a6),d0                 ; the vector: the new handler,
                sub.l   a5,d0                   ; or the write before it, as
                beq.s   .even                   ; for the old one (ticks.S,
                move.b  WSAFE_SEL(a5),WSAFE_SEL(a4) ; TSAFE)
.even:          add.l   a4,d0
                move.l  d0,(a6)
                .endif
                move.w  (sp)+,sr
                rts
                ENDPIECE lookup_2

                .if     YMXR_DEFER
; ymxr_rehook: moves the hook of a deferred start after a remap, or puts it
; back after a cut change. a4 is the handler, d0 its kind in ymxr_kinds, a3
; the record and d6 the effect. The loop word of that handler has already been
; written. d0 is clobbered.
;
; It restores the hooked word in the old handler and writes the hook in a4.
; The word that this replaces is saved, for the installer and for a row that
; drops the start. The caller has masked the timer, so that no tick uses
; either handler before a4 has the hook.
;
; If a4 is the handler that had the hook, a cut change may have written a new
; loop word over it. That word is then saved and the hook written again. If
; the hook is still there, it stays as it is.
ymxr_rehook:    tst.b   FX_PENDING(a3)
                beq.s   .none
                movem.l d1/a1-a2,-(sp)
                lea     ymxr_hooks(pc),a2
                add.w   d0,d0
                add.w   d0,d0
                move.w  2(a2,d0.w),d1           ; the word the hook writes
                move.w  (a2,d0.w),d0
                lea     (a4,d0.w),a2            ; and where
                movea.l FX_HOOK(a3),a1
                cmpa.l  a1,a2
                bne.s   .leave
                cmp.w   (a2),d1                 ; the same handler, hooked
                beq.s   .kept                   ; still: as it is
                bra.s   .save
.leave:         move.w  FX_HOOKW(a3),(a1)       ; the handler it leaves
.save:          lea     ymxr_timers(pc),a1
                move.w  d6,d0
                lsl.w   #3,d0
                adda.w  4(a1,d0.w),a1           ; the effect's installer
                move.w  (a2),FX_HOOKW(a3)
                move.w  (a2),INST_BACKW(a1)
                move.l  a2,INST_BACKA(a1)
                move.l  a2,FX_HOOK(a3)
                move.w  d1,(a2)
.kept:          movem.l (sp)+,d1/a1-a2
.none:          rts
                .endif
