; deferred.S - deferred starts (SPEC.md 4.8): the parts of the frame
; code that arm a pending start, settle it or drop it, and the update of
; the record after the installer has made the start. YMXR.S includes
; this file if YMXR_DEFER is 1.

; Updates the record after the installer has made a start (SPEC.md 4.8;
; effect.S, COPYARM). a3 is the record.
ymxr_take:      COPYARM a3
                rts

                .if     YMXR_BUFFERED
; The deferred start of the buffered player (#473, stage 4). The advance
; arms, drops and replaces a start in the same way as the frame of the
; player without the ring, which is in the second half of this file. It
; reads the model instead of the timer. The timer runs if the select of
; the model (FX_SELECT) is not 0. The running handler is that of the
; model, in bank FX_BBANK (buffer.S, ymxr_erow). The pass of the model
; in the frame after the switch (FX_PF) changes the record into that of
; the armed start (ymxr_take; buffer.S, ymxr_mperf).
;
; An arming adds two calls to the code of the frame (buffer.S,
; ymxr_parm). ymxr_parm, with a writer of an armed start, writes the
; handler in the bank that is not FX_BBANK, at the place FX_APLACE.
; ymxr_ptail writes the installer and the hook, with the same values as
; the player without the ring.

; For a row that uses an effect with a pending start (SPEC.md 4.8). If
; d5 is 1 the start is dropped: a call of ymxr_pdrop and the installer
; of the effect are added to the code, and with the lookup the bit of
; the effect in WS_XPEND is cleared. The model then follows the running
; timer again, with MARK_SWITCH in FX_MARK. The first row that reads the
; timer sets up the record for that, from FX_ARATE, which is 1 less
; FX_PENDING (buffer.S, ymxr_mdrop). A start that resets the timer and
; the place replaces the record before that.
;
; d4 is the effect, and is kept. Returns Z if no start is pending after
; it, and a3 is the record. d5 and a5 are clobbered.
ymxr_pend:      add.w   d4,d4
                lea     WS_FX(a0),a3
                adda.w  ymxr_afx(pc,d4.w),a3    ; its record
                lsr.w   #1,d4
                tst.w   d5
                beq.s   .done                   ; left pending
                move.b  #2,FX_DEFERS(a3)        ; for a square (buffer.S)
                ECALL   ymxr_pdrop
                lea     ymxr_timers(pc),a5
                lsl.w   #3,d4
                adda.w  4(a5,d4.w),a5           ; the effect's installer
                lsr.w   #3,d4
                move.l  a5,(a6)+
                sub.b   FX_PENDING(a3),d5       ; FX_ARATE: DROP_LOST where
                move.b  d5,FX_ARATE(a3)         ; FX_PENDING is $FE
                move.w  #MARK_SWITCH,FX_PENDING(a3)     ; 0, and FX_MARK
                .if     YMXR_MAP
                bclr    d4,WS_XPEND(a0)         ; dropped (ymxr_bcxon)
                .endif
.done:          tst.b   FX_PENDING(a3)
                rts
; The same for a stop, with 1 in d5. The model keeps the stop as
; ymxr_mtstop does. d0 is clobbered.
ymxr_pstop:     bsr.s   ymxr_pend
                move.b  #MARK_SWITCH+MARK_LATE,FX_MARK(a3)
                bra.w   ymxr_mtlate
; The offset of the record of each effect from WS_FX, close enough for
; the index in ymxr_arm.
ymxr_afx:       dc.w    0,FX_SIZE,FX_SIZE*2,FX_SIZE*3
; Adds the address of the handler of the effect to the code, and leaves
; it in a5. The table at a5 has the handler in bank 0, and FX_ABANK is
; the offset of the bank (ymxr_arm).
                .macro  AHANDLER
                move.w  d6,d5
                add.w   d5,d5
                adda.w  (a5,d5.w),a5
                adda.w  FX_ABANK(a3),a5
                move.l  a5,(a6)+
                .endm

; Arms a deferred start on a running timer (SPEC.md 4.8), as ymxr_arm of
; the player without the ring does below. The writes go into the code of
; the frame. d1 is the count column, d2 the control byte, d3 the source
; and d4 the effect.
;
; Returns Z if the start is pending. Returns NZ if the timer is stopped
; in the model. d1 is then the source, for a start in this frame, and
; FX_AOK is cleared, because the timer can have stopped after a switch
; whose anchor is still in the record. d0, d1, d4, d5 and a3 to a5 are
; clobbered. a2 is kept, and a6 is after the added code.
;
; With the lookup, the arming captures the mapping and the cut of the
; row. For a square and a source of one row, the entries of a
; transformation are written into the handler. A source that steps a
; place runs the lookup instance of its kind (lookup_start.S,
; ymxr_lstart). With a cut from 1 to 127 it runs the counted kind for
; its columns (buffer.S, ymxr_bkarm). If one of these has to fill a
; page, that is done before the window, at play, with interrupts enabled
; as they are.
ymxr_arm:       movem.l d3/d6-d7/a1,-(sp)       ; the source at 2(sp)
                move.w  d4,d6                   ; the effect
                add.w   d4,d4
                lea     WS_FX(a0),a3
                adda.w  ymxr_afx(pc,d4.w),a3    ; its record
                tst.b   FX_PENDING(a3)
                bne.s   .live                   ; replaced: the hook stays
                lea     ymxr_park(pc),a4        ; no source connected before
                cmpa.l  FX_FIRST(a3),a4         ; the first start
                beq.w   .stopped
                .if     YMXR_MAP
                cmp.b   #MARK_RECUTS,FX_MARK(a3)    ; the recuts the record
                bne.s   .sel                    ; lists resolved (buffer.S,
                bsr.w   ymxr_bres               ; ymxr_bres)
.sel:
                .endif
                moveq   #7,d5                   ; the model's select, 0 where
                and.b   FX_SELECT(a3),d5        ; the timer is stopped
                beq.w   .halted
                move.b  d5,FX_ASEL(a3)          ; the anchor, and the running
                bsr.w   ymxr_manch              ; rate, for the model
                move.b  FX_COUNT(a3),FX_AC(a3)  ; (buffer.S, ymxr_mpf)
                tst.b   FX_ARATE(a3)            ; the record's count another
                beq.s   .rate                   ; than the running timer's,
                move.b  FX_KEY+2(a3),FX_AC(a3)  ; which FX_KEY has
.rate:
                move.w  #BANK,d4                ; the bank the running
                sub.w   FX_BBANK(a3),d4         ; handler is not in
                move.w  d4,FX_ABANK(a3)
.live:          move.b  d2,FX_ACTL(a3)
                move.b  #1,FX_ARATE(a3)         ; the record's rate the start's
                .if     YMXR_MAP
                bset    d6,WS_XPEND(a0)         ; armed (buffer.S, ymxr_bcxon)
                move.b  FX_MAP(a3),FX_AMAP(a3)
                sf      FX_LOK(a3)              ; the cache, until a remap
                move.b  FX_CUT(a3),FX_ACUT(a3)  ; the kept cut, and bit 7
                btst    #5,d2                   ; where the start is at its
                beq.s   .acut                   ; first row (1.11.3)
                bset    #7,FX_ACUT(a3)
.acut:
                .endif
                tst.b   d1                      ; the count, as the player
                bne.s   .cnt                    ; without the ring reads it
                btst    #4,d2
                bne.s   .cnt
                move.b  FX_COUNT(a3),d1
.cnt:           move.b  d1,FX_COUNT(a3)
                move.b  d1,d7                   ; the count
                move.b  d2,d5
                and.b   #7,d5
                move.b  d5,FX_SELECT(a3)
                move.b  FX_TARGET(a3),FX_TARGET+ARMOFF(a3)
; The source and the row at which it starts, as in the player without
; the ring below.
                move.w  2(sp),d3
                lsl.w   #3,d3
                .if     YMXR_MAP
; In a tune of version 13 init writes a call or a branch over this instruction
; and over two more below, and labels two places where those routines go on
; (pitch_wait.S, ymxr_waim). The labels are equates, as those above.
ymxr_arm_rows   equ     *
                .endif
                movea.l WS_SOURCES-8(a0,d3.w),a4    ; its first row
                move.l  WS_SOURCES-4(a0,d3.w),d0    ; its cell
                move.w  d3,d1                   ; its entry, for widestart
                moveq   #0,d3
                btst    #5,d2
                bne.s   .placed
                .if     YMXR_MAP
                moveq   #0,d4
                move.b  FX_CRUN(a3),d4
                beq.s   .whole
                movea.l WS_TUNE(a0),a5          ; L of the running cut, out
                adda.l  TF_CUTS(a5),a5          ; of the cut index (cut.S,
                lsl.w   #3,d4                   ; ymxr_xrows)
                move.l  -2(a5,d4.w),d3
                addq.l  #1,d3
                bra.s   .last
.whole:
                .endif
                move.b  FX_SHAPE(a3),d5         ; R of a running source of
                cmp.b   #2,d5                   ; several columns, or of a
                bcs.s   .header                 ; counted one, in the record;
                cmp.b   #SHAPE_SYNCED,d5        ; of any other, in the header
                bhi.s   .header                 ; before its first row
                move.l  FX_ROWS(a3),d3
                bra.s   .last
.header:        movea.l FX_FIRST(a3),a5
                move.l  DT_ROWS-DT_PAYLOAD(a5),d3
.last:          move.l  DT_ROWS-DT_PAYLOAD(a4),d4
                bsr.w   ymxr_rem
.placed:
                .if     YMXR_MAP
                moveq   #0,d4
                move.b  FX_CUT(a3),d4
                beq.s   .xdone
                movea.l WS_TUNE(a0),a5          ; F and L of the start's cut,
                adda.l  TF_CUTS(a5),a5          ; row 0 with bit 5 at F
                lsl.w   #3,d4
                cmp.l   -6(a5,d4.w),d3
                bcs.s   .xfirst
                cmp.l   -2(a5,d4.w),d3
                bls.s   .xdone
.xfirst:        move.l  -6(a5,d4.w),d3
.xdone:
ymxr_arm_row    equ     *
                .endif
                move.l  d3,FX_APLACE(a3)
                .if     YMXR_MAP
                tst.w   d4                      ; under a cut 1 to 127, the
                bne.w   .xarm                   ; counted kind
                tst.b   FX_AMAP(a3)             ; a source that steps a place,
                beq.s   .ident                  ; through a transformation
                move.l  d0,d5
                addq.l  #2,d5
                cmp.l   #1,d5
                bls.s   .ident
                move.l  a2,-(sp)
                move.w  6(sp),d3
                move.w  d6,d4
                move.b  #1,WS_ARMING(a0)        ; the page alone
; Init aims these calls at ymxr_copylook in a tune that copies from
; frame. The labels are equates, so that the local labels around them
; stay in scope.
ymxr_arm_look1  equ     *
                bsr.w   ymxr_lstart
                bsr.w   ymxr_eparm
                bsr.w   .vector
                move.w  (a5),d1                 ; the vector, for the start
                move.w  6(sp),d3
                move.w  d6,d4
                st      WS_ARMING(a0)
ymxr_arm_look2  equ     *
                bsr.w   ymxr_lstart
                sf      WS_ARMING(a0)
                movea.l (sp)+,a2
                lea     -ARMOFF(a3),a3          ; the record, past its mirror
                bra.w   .armed
.ident:
                .endif
; The head of the arming, and then the writer of an armed start with its
; values: the handler in bank FX_ABANK, at the place FX_APLACE. Until
; the end of the arming (.single), a1 is the entry of the effect in
; ymxr_timers.
                bsr.w   ymxr_eparm
                lea     ymxr_timers(pc),a1
                move.w  d6,d5
                lsl.w   #3,d5
                adda.w  d5,a1                   ; its vector's word address
                tst.l   d0
                bmi.s   .shaped
; The general handler: the target, the place and the loop cell.
                ECALL   ymxr_pga
                lea     ymxr_at_tick(pc),a5
                AHANDLER
                moveq   #0,d5
                move.b  FX_TARGET(a3),d5
                move.w  d5,(a6)+
                add.l   a4,d3                   ; the row the place is at
                .if     YMXR_PCREL
                lea     TICK_PTR(a5),a5
                sub.l   a5,d3
                move.w  d3,(a6)+
                .else
                move.l  d3,(a6)+
                .endif
                tst.l   d0                      ; 0: the source plays once
                bne.s   .loop
                move.w  #TICK_ONCEW,(a6)+
                bra.s   .cell
.loop:          move.w  #LOOPW,(a6)+
                .if     YMXR_PCREL
                sub.l   a5,d0
                .endif
.cell:
                .if     YMXR_PCREL
                move.w  d0,(a6)+
                .else
                move.l  d0,(a6)+
                .endif
                clr.b   FX_SHAPE+ARMOFF(a3)
                .if     YMXR_MAP
                move.w  d5,FX_BLOOK+ARMOFF(a3)  ; the model: the identity's
                .endif                          ; handler and the target
                bra.w   .single
.shaped:        addq.l  #1,d0
                bne.w   .notsq
; A square: the code writes the register and the two rows into its two
; handlers (buffer.S, ymxr_esrows), or with the lookup their entries in the
; armed mapping. The handler of the row where the place is goes into
; ymxr_parmh, as a writer stores it.
                move.w  d6,d5
                add.w   d5,d5
                lea     ymxr_at_square(pc),a5
                adda.w  (a5,d5.w),a5
                adda.w  FX_ABANK(a3),a5         ; the handler of row 0
                move.b  1(a4),d0                ; row 1
                .if     YMXR_MAP
                moveq   #0,d4
                move.b  FX_AMAP(a3),d4
                beq.s   .levels
                move.l  a2,-(sp)
                move.b  d0,d1
                move.w  d4,d0
                bsr.w   ymxr_tab
                move.b  d1,d0
                bsr.w   ymxr_entry
                move.b  d0,d1                   ; row 1's entry
                move.b  (a4),d0
                bsr.w   ymxr_entry              ; row 0's
                movea.l (sp)+,a2
                bra.s   .rows
.levels:
                .endif
                move.b  d0,d1
                move.b  (a4),d0                 ; row 0
.rows:          bsr.w   ymxr_esrows
                btst    #0,d3                   ; the row the place is at
                beq.s   .half
                lea     SQ_OTHER(a5),a5
.half:          move.w  #$297C,(a6)+            ; move.l #handler,ymxr_parmh(a4)
                move.l  a5,(a6)+
                move.w  #ymxr_parmh-ymxr_bbase,(a6)+
                st      FX_SHAPE+ARMOFF(a3)
                .if     YMXR_MAP
                sf      FX_BLOOK+ARMOFF(a3)     ; the model, the identity's
                move.b  FX_TARGET(a3),FX_BSEL+ARMOFF(a3)    ; handler
                .endif
                bra.s   .put
.notsq:         addq.l  #1,d0
                bne.s   .wide
; A source of one row. With the lookup it is the entry of that row in
; the armed mapping.
                ECALL   ymxr_ponea
                lea     ymxr_at_one(pc),a5
                AHANDLER
                move.b  FX_TARGET(a3),(a6)+
                .if     YMXR_MAP
                move.b  (a4),d0
                moveq   #0,d4
                move.b  FX_AMAP(a3),d4
                beq.s   .oneid
                move.l  a2,-(sp)
                move.w  d0,-(sp)
                move.w  d4,d0
                bsr.w   ymxr_tab
                move.w  (sp)+,d0
                bsr.w   ymxr_entry
                movea.l (sp)+,a2
.oneid:         move.b  d0,(a6)+
                sf      FX_BLOOK+ARMOFF(a3)     ; the model, the identity's
                move.b  FX_TARGET(a3),FX_BSEL+ARMOFF(a3)    ; handler
                .else
                move.b  (a4),(a6)+
                .endif
                move.b  #1,FX_SHAPE+ARMOFF(a3)
.single:        move.w  (a1),(a6)+              ; which the writer aims
.put:
                .if     YMXR_MAP
ymxr_arm_put    equ     *
                .endif
                move.l  a4,FX_FIRST+ARMOFF(a3)
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS+ARMOFF(a3)
                ECALL   ymxr_ptail
                movea.l a1,a5
                bra.s   .tail
; A source with several columns, or a counted one: ymxr_widestart writes
; the mirror, for the bank and the row above.
.wide:          subq.l  #1,d0                   ; the tag as a start passes it
                move.w  d6,d4
                st      WS_ARMING(a0)
; Init aims this call at ymxr_syncwide in a tune that syncs a voice. The
; label is an equate, so that the local labels around it stay in scope.
ymxr_arm_wide   equ     *
                bsr.w   ymxr_widestart
                sf      WS_ARMING(a0)
                lea     -ARMOFF(a3),a3          ; the record, past its mirror
; The end of the arming: the count, the select and the skip word for the
; installer. The first arming also adds the hook, and the pass of the
; next advance reads that (buffer.S, ymxr_mpf).
.armed:         ECALL   ymxr_ptail
                lea     ymxr_timers(pc),a5
                move.w  d6,d5
                lsl.w   #3,d5
                adda.w  d5,a5                   ; the effect's timer
.tail:          move.w  d6,d0
                lsl.w   #3,d0
                move.b  d0,(a6)+                ; the effect's offset, and a
                sf      (a6)+                   ; byte for ymxr_bnarm
                lea     ymxr_timers(pc),a4
                adda.w  4(a5),a4                ; the effect's installer
                move.l  a4,(a6)+
                move.b  d7,(a6)+                ; the count
                move.b  FX_SELECT(a3),d5
                move.b  7(a5),d0                ; the shift, bit 7 set where
                lsl.b   d0,d5                   ; the timer shares its register:
                move.b  d5,(a6)+                ; at the timer's bits, the
                move.w  #INST_SEL,d5            ; count of lsl.b d0's bits 0
                tst.b   d0                      ; to 5
                bpl.s   .alone
                move.w  #INSTS_SEL,d5
.alone:         move.w  d5,(a6)+
                move.w  #INST_SKIPW,d5
                btst    #6,d2
                beq.s   .reset
                move.w  #$4E71,d5               ; a nop: the stop runs
.reset:         move.w  d5,(a6)+
                tst.b   FX_PENDING(a3)
                bne.w   .kept
; The values for the hook of the first arming:
;
; - the address of the word that the hook replaces, which is where the
;   running handler begins the path that ends its source;
; - the branch to the stub of that handler;
; - the offset in the workspace of FX_HOOKW of the record, where the
;   window keeps the branch for a stop (ticks.S, UNHOOK).
;
; The running handler is that of the model (ymxr_bshapes), in bank
; FX_BBANK. If the model has a lookup instance (FX_BLOOK), it is that
; instance, with the word for its kind (lookup_kinds.S, ymxr_hooks).
                move.b  FX_SHAPE(a3),d5
                .if     YMXR_MAP
                bmi.s   .hshape                 ; a square and one row run
                cmp.b   #1,d5                   ; the identity's handler
                beq.s   .hshape
                tst.b   FX_BLOOK(a3)
                beq.s   .hshape
                move.w  d6,d5
                bsr.w   ymxr_brun               ; a5 the instance
                bsr.w   ymxr_kindof             ; d0 its kind
                lea     ymxr_hooks(pc),a4
                add.w   d0,d0
                add.w   d0,d0
                adda.w  d0,a4
                bra.s   .hsite
.hshape:
ymxr_arm_shape  equ     *
                .endif
                ext.w   d5
                add.w   d5,d5
                lea     ymxr_bshapes(pc),a5
                adda.w  2(a5,d5.w),a5
                move.w  d6,d0
                add.w   d0,d0
                adda.w  (a5,d0.w),a5
                adda.w  FX_BBANK(a3),a5         ; the running handler
                add.w   d5,d5
                lea     ymxr_bhooks+4(pc),a4
                adda.w  d5,a4
.hsite:
                .if     YMXR_MAP
ymxr_arm_hsite  equ     *
                .endif
                move.w  (a4)+,d0
                lea     0(a5,d0.w),a5
                move.l  a5,(a6)+                ; the word's address
                move.w  (a4),(a6)+              ; the branch
                move.w  a3,d0
                sub.w   a0,d0
                add.w   #FX_HOOKW,d0
                move.w  d0,(a6)+
                move.b  #$80,FX_PENDING(a3)     ; armed: the next advance's
                addq.b  #4,WS_LEFT(a0)          ; pass predicts the switch,
                clr.b   FX_MARK(a3)             ; which replaces the halt, or
                bra.w   ymxr_bnarm              ; which ends at ymxr_armdone
.kept:          clr.l   (a6)+                   ; the hook stays
ymxr_armdone    equ     *
.done:          movem.l (sp)+,d3/d6-d7/a1
                moveq   #0,d0
                rts
; A source that plays once can have ended just before this call in the
; model. In play its last tick can come later, and would run the handler of
; the new start. ymxr_pnlast runs that tick first (buffer.S). These 6 bytes
; are in the part of the slot for the drop of a start.
.halted:        ECALL   ymxr_pnlast
                move.b  FX_COUNT(a3),(a6)+
                move.b  d6,d5
                lsl.b   #3,d5
                move.b  d5,(a6)+
.stopped:       sf      FX_AOK(a3)              ; an arming derives it
                movem.l (sp)+,d3/d6-d7/a1
                move.w  d3,d1                   ; the source
                moveq   #1,d0
                rts
                .if     YMXR_MAP
; With a cut from 1 to 127: the counted kind for the columns of the
; source (buffer.S, ymxr_bkarm), which also adds the head of the arming.
.xarm:          move.w  2(sp),d1                ; the source
                move.w  d6,d4
                st      WS_ARMING(a0)
                bsr.w   ymxr_bkarm
                sf      WS_ARMING(a0)
                bra.w   .armed
; Returns the entry of the effect in ymxr_timers, in a5.
.vector:        lea     ymxr_timers(pc),a5
                move.w  d6,d5
                lsl.w   #3,d5
                adda.w  d5,a5
                rts
                .endif

; Adds the head of an arming to the code at a6 (buffer.S, ymxr_parm):
; the call, and the offset of the effect in ymxr_timers. Bit 0 of the
; offset is set if the record a3 arms in bank 1, and bit 1 if G is not
; 0. d6 is the effect. a6 is after the code, and every other register is
; kept.
ymxr_eparm:     ECALL   ymxr_parm
                move.w  d0,-(sp)
                move.w  d6,d0
                lsl.w   #3,d0
                tst.w   FX_ABANK(a3)
                beq.s   .b0
                addq.w  #1,d0                   ; bank 1
.b0:            tst.w   WS_G(a0)
                beq.s   .g0
                addq.w  #2,d0                   ; G
.g0:            move.w  d0,(a6)+
                move.w  (sp)+,d0
                rts

; Finds the word that a stop has to write back at a hook (ticks.S,
; UNHOOK). d1 is the effect, and a6 the workspace.
;
; If the word at the site of the last hook of the installer is the
; branch that the window wrote (buffer.S, ymxr_ptail), the start is
; still pending. a3 is then the site, and d0 the word that the hook
; replaced. If not, or if the link left out the installer of the effect
; (ymxr_k_defer), a3 is ymxr_bunw, a word that the player does not read.
;
; The caller writes d0 at a3, in the window of a restore (play.S,
; ymxr_restore0). The test does not have to be in that window. Only the
; play call writes a branch at a site, and a tick between the test and
; the write would write the same word back (ticks.S, INSTALL). d1 is
; clobbered.
ymxr_bunhook:   move.l  a2,-(sp)
                btst    d1,ymxr_k_defer+1(pc)
                beq.s   .none
                lea     ymxr_timers(pc),a3
                lsl.w   #3,d1
                adda.w  4(a3,d1.w),a3           ; the installer
                lsr.w   #3,d1
                mulu    #FX_SIZE,d1
                lea     WS_FX+FX_HOOKW(a6),a2
                move.w  (a2,d1.w),d1            ; the branch the window wrote
                movea.l INST_BACKA(a3),a2       ; the site of its last hook
                move.w  INST_BACKW(a3),d0
                cmp.w   (a2),d1
                beq.s   .site
.none:          lea     ymxr_bunw(pc),a2
.site:          movea.l a2,a3
                movea.l (sp)+,a2
                rts
ymxr_bunw:      dc.w    0

; The hook of each shape, from shape -1 (ymxr_bshapes): the offset of
; the word in the handler, and the branch.
ymxr_bhooks:    dc.w    SQ_LAST,SQ_HOOKW        ; -1
                dc.w    TICK_LAST,TICK_HOOKW
                dc.w    ONE_LAST,ONE_HOOKW
                dc.w    TW2_LAST,TW2_HOOKW
                dc.w    TW3_LAST,TW3_HOOKW
                dc.w    TICKC_LAST,TICKC_HOOKW
                dc.w    TWC_LAST,TWC_HOOKW
                dc.w    TWCT_LAST,TWCT_HOOKW    ; 6
                dc.w    TICKC_LAST,TICKC_HOOKW  ; 7 to 9, under a cut
                dc.w    TWC_LAST,TWC_HOOKW
                dc.w    TWCT_LAST,TWCT_HOOKW
                dc.w    TWC_LAST,TWC_HOOKW      ; 10, laid out as TWC
                .if     YMXR_MAP

; If a start is pending on the record a3, adds level 7 to the code at
; a6. This is for a move of the running source, after which the hook is
; moved too (ymxr_brehook). The player without the ring does both with
; the timer masked (lookup_remap.S, cut.S).
ymxr_belock:    tst.b   FX_PENDING(a3)
                beq.s   .none
                ELOCK
.none:          rts

; Moves the hook of a pending start when a remap or a recut moves the
; running source to the handler a4, of kind d0 (lookup_kinds.S,
; ymxr_hooks), as ymxr_rehook does. It adds the call of ymxr_prehook
; (buffer.S) with its values to the code at a6, and then the end of the
; window that ymxr_belock began. a3 is the record and d6 the effect. d0
; is clobbered.
ymxr_brehook:   tst.b   FX_PENDING(a3)
                beq.s   .none
                movem.l d1/a2,-(sp)
                bsr.s   ymxr_brehw
                movem.l (sp)+,d1/a2
.none:          rts
; Adds the call and its values. FX_PENDING must be set, and d1 and a2
; are also clobbered (buffer.S, ymxr_bxrecut).
ymxr_brehw:     ECALL   ymxr_prehook
                move.w  d6,d1
                lsl.w   #3,d1                   ; eight bytes a timer
                lea     ymxr_timers(pc),a2
                adda.w  4(a2,d1.w),a2           ; the effect's installer
                move.l  a2,(a6)+
                lea     ymxr_hooks(pc),a2
                add.w   d0,d0
                add.w   d0,d0
                move.w  (a2,d0.w),d1            ; the site in the handler
                pea     0(a4,d1.w)
                move.l  (sp)+,(a6)+
                move.w  2(a2,d0.w),(a6)+        ; the branch
                move.l  a3,d0
                sub.l   a0,d0
                add.w   #FX_HOOKW,d0
                move.w  d0,(a6)+
                EUNLOCK
                rts
                .endif
                .else

; For a row that uses an effect with a pending start (SPEC.md 4.8). It
; runs at level 7, so that the tick that would make the start comes
; before the test or after the row. If the word that the hook replaced is
; back in its place, the installer has made the switch, and the record
; becomes that of the armed start. If not, and d5 is 1, the start is
; dropped, and the word is written back here.
;
; d4 is the effect. Returns Z if no start is pending after it, and a3 is
; the record. a5 is clobbered. ymxr_pend0 is the same with 0 in d5.
; ymxr_pendm first masks the timer (effect.S, MASK). It gets the mask
; register and the bit in d3 as ymxr_widestart does (start.S), and
; returns the bit to set again.
ymxr_pendm:     swap    d3
                movea.w d3,a5
                swap    d3
                MASK    d3,(a5),d5
ymxr_pend0:     moveq   #0,d5
ymxr_pend:      move.w  d4,-(sp)
                mulu    #FX_SIZE,d4
                lea     WS_FX(a0),a3
                adda.w  d4,a3                   ; its record
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                movea.l FX_HOOK(a3),a5
                move.w  FX_HOOKW(a3),d4
                cmp.w   (a5),d4
                bne.s   .still
; In a tune that defers a start from or to a pitch source, init writes a branch
; over the next two instructions (pitch_wait.S, ymxr_wpend).
ymxr_pend_take  equ     *
                bsr.s   ymxr_take
                bra.s   .done
.still:         tst.w   d5
                beq.s   .done                   ; left pending
                move.w  d4,(a5)                 ; dropped
                clr.b   FX_PENDING(a3)
ymxr_pend_done  equ     *
.done:          move.w  (sp)+,sr
                move.w  (sp)+,d4
                tst.b   FX_PENDING(a3)
                rts

; Resets the place of a running square (effect.S, _reset). It aims the
; vector at the handler of row 0, in the bank of the handler that the
; vector names. A tick between the read and the write also aims it at
; that handler. a5 is the address of the vector, and a4 is clobbered.
ymxr_sqreset:   movea.l (a5),a4
                tst.b   SQ_VAL(a4)
                bpl.s   .out                    ; at row 0
                lea     -SQ_OTHER(a4),a4
                move.l  a4,(a5)
.out:           rts

; Arms a deferred start on a running timer (SPEC.md 4.8). It writes the
; handler in the bank that does not run, at the row count of the running
; source modulo the length of the new one. The count, the select and the
; reset of the timer go into the installer. The word where the running
; handler begins the path that ends its source is replaced by a branch
; to its hook. If another start was pending, its hook stays, and the
; installer is changed with the timer masked (effect.S, MASK). The bit
; to set again is then in the high word of d7.
;
; d1 is the count column, d2 the control byte, d3 the source and d4 the
; effect. Returns Z if the start is pending. Returns NZ if the timer is
; stopped. d1 is then the source, for a start in this frame. d0, d1, d4,
; d5 and a3 to a5 are clobbered, and a2 becomes the address of the YM
; again.
;
; With the lookup, the kept mapping of the row is captured in FX_AMAP.
; For a square and a source of one row, the mapped entries are written
; into the handler as immediates. A source that steps a place uses the
; lookup instance in the bank that does not run. Its page is prepared
; while interrupts are still enabled (ymxr_lstart).
ymxr_arm:       movem.l d3/d6-d7/a6,-(sp)       ; the source at 4(sp) below
                move.w  sr,-(sp)
                move.w  d4,d6                   ; the effect
                lea     ymxr_timers(pc),a6
                lsl.w   #3,d4
                adda.w  d4,a6                   ; its timer
                move.w  d6,d4
                mulu    #FX_SIZE,d4
                lea     WS_FX(a0),a3
                adda.w  d4,a3                   ; its record
                tst.b   FX_PENDING(a3)
                beq.s   .first
                .if     YMXR_MAP
; If a start with a lookup replaces a pending one, a page that is not in
; use is filled first, with interrupts enabled. A tick can install the
; old pending start during that. The vector then points to the other
; bank, so the bank is determined again, and its page is filled once
; more. This can happen only once, because the old start is then done,
; and the bank stays the same until the new hook is installed (SPEC.md
; 4.8).
                tst.b   FX_MAP(a3)              ; the start's mapping
                beq.s   .filled
                move.w  d3,d0
                lsl.w   #3,d0
                move.l  WS_SOURCES-4(a0,d0.w),d0    ; its cell: -1 a square
                addq.l  #2,d0                   ; and -2 one row, whose
                cmp.l   #1,d0                   ; entries are in the handler
                bls.s   .filled
                moveq   #0,d4
                movea.w (a6),a5
                movea.l (a5),a5
                lea     ymxr_bank1(pc),a2
                cmpa.l  a2,a5
                bcc.s   .fbank
                move.w  #BANK,d4
.fbank:         move.w  d4,FX_ABANK(a3)
                move.w  d1,-(sp)                ; the count column
                move.w  d6,d4
                move.b  #1,WS_ARMING(a0)        ; the page alone
ymxr_arm_look1  equ     *                       ; aimed as ymxr_arm_look2
                bsr.w   ymxr_lstart
                sf      WS_ARMING(a0)
                move.w  (sp)+,d1
.filled:
                .endif
                movem.w ymxr_emasks-ymxr_timers(a6),d7/a2
                MASK    d7,(a2),d5
                swap    d7
                movea.l FX_HOOK(a3),a5          ; a start pending: replaced,
                move.w  FX_HOOKW(a3),d5         ; unless the tick performed it
                cmp.w   (a5),d5                 ; since the frame read it
                bne.s   .live                   ; (ymxr_pend)
                bsr.w   ymxr_take
                swap    d7
                UNMASK  d7,(a2)
.first:         lea     ymxr_park(pc),a4        ; no source connected before
                cmpa.l  FX_FIRST(a3),a4         ; the first start
                beq.w   .stopped
                movea.w 2(a6),a4                ; the select bits of the
                move.b  (a4),d5                 ; timer's control register
                and.b   6(a6),d5
                beq.w   .stopped
; Captures the rate for the switch by the rules of the frame (SPEC.md
; 4.3): the count of the row, or the kept count if the column is not
; set, and the select. The target comes from the mirror. The mapping is
; the one that is kept after the row.
.live:
                .if     YMXR_MAP
                move.b  FX_MAP(a3),FX_AMAP(a3)
                sf      FX_LOK(a3)              ; the cache, until a remap
                move.b  FX_CUT(a3),FX_ACUT(a3)  ; the kept cut, and bit 7
                btst    #5,d2                   ; where the start is at its
                beq.s   .acut                   ; first row (1.11.3)
                bset    #7,FX_ACUT(a3)
.acut:
                .endif
                tst.b   d1
                bne.s   .cnt
                btst    #4,d2
                bne.s   .cnt
                move.b  FX_COUNT(a3),d1
.cnt:           move.b  d1,FX_COUNT(a3)
                move.b  d1,d7                   ; the count
                move.b  d2,d5
                and.b   #7,d5
                move.b  d5,FX_SELECT(a3)
                move.b  FX_TARGET(a3),FX_TARGET+ARMOFF(a3)
; The source and the row at which it starts (SPEC.md 4.8). With bit 5
; this is row 0. Without it, it is the number of rows that the running
; source has played, modulo R of the new source. That number is R of the
; running source, or L + 1 if it runs a cut from 1 to 127, where L is
; the last row of the cut. If the new source has a cut and the row is
; outside it, it starts at the first row of the cut. This also applies
; to row 0 with bit 5, if the cut begins after it.
                move.w  4(sp),d3
                lsl.w   #3,d3
; In a tune that defers a start from or to a pitch source, init writes a call
; over the next instruction, and over two more below (pitch_wait.S).
ymxr_arm_rows   equ     *
                movea.l WS_SOURCES-8(a0,d3.w),a4    ; its first row
                move.l  WS_SOURCES-4(a0,d3.w),d0    ; its cell
                move.w  d3,d1                   ; its entry, for widestart
                moveq   #0,d3
                btst    #5,d2
                bne.s   .placed
                .if     YMXR_MAP
                moveq   #0,d4
                move.b  FX_CRUN(a3),d4
                beq.s   .whole
                movea.l WS_TUNE(a0),a5          ; L of the running cut, out
                adda.l  TF_CUTS(a5),a5          ; of the cut index (cut.S,
                lsl.w   #3,d4                   ; ymxr_xrows)
                move.l  -2(a5,d4.w),d3
                addq.l  #1,d3
                bra.s   .last
.whole:
                .endif
                move.b  FX_SHAPE(a3),d5         ; R of a running source of
                cmp.b   #2,d5                   ; several columns, or of a
                bcs.s   .header                 ; counted one, in the record;
                .if     YMXR_MAP                ; of any other, in the header
                cmp.b   #9,d5                   ; before its first row
                .else
                cmp.b   #6,d5
                .endif
                bhi.s   .header
                move.l  FX_ROWS(a3),d3
                bra.s   .last
.header:        movea.l FX_FIRST(a3),a5
                move.l  DT_ROWS-DT_PAYLOAD(a5),d3
.last:          move.l  DT_ROWS-DT_PAYLOAD(a4),d4
                bsr.w   ymxr_rem
.placed:
                .if     YMXR_MAP
                moveq   #0,d4
                move.b  FX_CUT(a3),d4
                beq.s   .xdone
                movea.l WS_TUNE(a0),a5          ; F and L of the start's cut,
                adda.l  TF_CUTS(a5),a5          ; row 0 with bit 5 at F
                lsl.w   #3,d4
                cmp.l   -6(a5,d4.w),d3
                bcs.s   .xfirst
                cmp.l   -2(a5,d4.w),d3
                bls.s   .xdone
.xfirst:        move.l  -6(a5,d4.w),d3
.xdone:
                .endif
                move.l  d3,FX_APLACE(a3)
; The bank to which the vector does not point.
                moveq   #0,d4
                movea.w (a6),a5
                movea.l (a5),a5                 ; the running handler
                lea     ymxr_bank1(pc),a2
                cmpa.l  a2,a5
                bcc.s   .bank
                move.w  #BANK,d4
.bank:
ymxr_arm_bank   equ     *
                move.w  d4,FX_ABANK(a3)
                .if     YMXR_MAP
                tst.b   FX_CUT(a3)              ; under a cut 1 to 127, the
                bne.w   .xarm                   ; counted kind
                tst.b   FX_AMAP(a3)             ; a source that steps a place,
                beq.s   .ident                  ; through a transformation: the
                move.l  d0,d5                   ; lookup instance of its shape
                addq.l  #2,d5                   ; in that bank, at the row
                cmp.l   #1,d5                   ; above, written into the
                bls.s   .ident                  ; mirror
                move.w  4(sp),d3
                move.w  d6,d4
                st      WS_ARMING(a0)
; Init aims this call at ymxr_copylook in a tune that copies from frame.
; The label is an equate, so that the local labels around it stay in
; scope.
ymxr_arm_look2  equ     *
                bsr.w   ymxr_lstart
                sf      WS_ARMING(a0)
                lea     -ARMOFF(a3),a3          ; the record, past its mirror
                bra.w   .armed
.ident:
                .endif
                tst.l   d0
                bmi.s   .shaped
; The general handler: the target, the place and the loop cell.
                move.w  d6,d5                   ; this effect's handler, out
                add.w   d5,d5                   ; of the kind's table
                lea     ymxr_at_tick(pc),a5
                adda.w  (a5,d5.w),a5
                adda.w  d4,a5
                move.b  FX_TARGET(a3),TICK_SEL(a5)
                add.l   a4,d3                   ; the row the place is at
                .if     YMXR_PCREL
                lea     TICK_PTR(a5),a2
                sub.l   a2,d3
                move.w  d3,TICK_PTR(a5)
                tst.l   d0                      ; 0: the source plays once
                beq.s   .once
                sub.l   a2,d0
.once:          move.w  d0,TICK_CELL(a5)
                .else
                move.l  d3,TICK_PTR(a5)
                move.l  d0,TICK_CELL(a5)
                .endif
                LOOPHD  TICK_CELL,TICK_ONCEW
                clr.b   FX_SHAPE+ARMOFF(a3)
                .if     YMXR_MAP
                bra.w   .single
                .else
                bra.s   .single
                .endif
.shaped:        addq.l  #1,d0
                bne.s   .notsq
; A square: its two rows go into its two handlers, or with a
; transformation their entries (1.10.2). The switch aims the vector at the
; handler of the row where the place is. Bit 6 of the shape is 0, because
; that handler can be in bank 1 (effect.S, _square).
                move.w  d6,d5                   ; this effect's handlers, out
                add.w   d5,d5                   ; of the kind's table
                lea     ymxr_at_square(pc),a5
                adda.w  (a5,d5.w),a5
                adda.w  d4,a5
                move.b  FX_TARGET(a3),SQ_SEL(a5)
                move.b  FX_TARGET(a3),SQ_OTHER+SQ_SEL(a5)
                move.b  (a4),SQ_VAL(a5)
                move.b  1(a4),SQ_OTHER+SQ_VAL(a5)
                move.b  #$BF,FX_SHAPE+ARMOFF(a3)
                .if     YMXR_MAP
                moveq   #0,d0
                move.b  FX_AMAP(a3),d0
                beq.s   .half
                bsr.w   ymxr_tab
                move.b  (a4),d0
                bsr.w   ymxr_entry
                move.b  d0,SQ_VAL(a5)
                move.b  1(a4),d0
                bsr.w   ymxr_entry
                move.b  d0,SQ_OTHER+SQ_VAL(a5)
.half:
                .endif
                tst.l   d3
                beq.s   .single
                lea     SQ_OTHER(a5),a5         ; the handler of row 1
                bra.s   .single
.notsq:         addq.l  #1,d0
                bne.s   .wide
; A source of one row.
                move.w  d6,d5                   ; this effect's handler, out
                add.w   d5,d5                   ; of the kind's table
                lea     ymxr_at_one(pc),a5
                adda.w  (a5,d5.w),a5
                adda.w  d4,a5
                move.b  FX_TARGET(a3),ONE_SEL(a5)
                move.b  (a4),ONE_VAL(a5)
                .if     YMXR_MAP
                moveq   #0,d0                   ; through a transformation,
                move.b  FX_AMAP(a3),d0          ; its entry
                beq.s   .oneid
                bsr.w   ymxr_tab
                move.b  (a4),d0
                bsr.w   ymxr_entry
                move.b  d0,ONE_VAL(a5)
.oneid:
                .endif
                move.b  #1,FX_SHAPE+ARMOFF(a3)
.single:        move.l  a4,FX_FIRST+ARMOFF(a3)
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS+ARMOFF(a3)
                bra.s   .armed
; A source with several columns, or a counted one: ymxr_widestart writes
; the mirror, for the bank and the row above.
.wide:          subq.l  #1,d0                   ; the tag as a start passes it
                move.w  d6,d4
                st      WS_ARMING(a0)
; Init aims this call at ymxr_copywide in a tune that copies from frame.
; The label is an equate, so that the local labels around it stay in
; scope.
ymxr_arm_wide   equ     *
                bsr.w   ymxr_widestart
                sf      WS_ARMING(a0)
                lea     -ARMOFF(a3),a3          ; the record, past its mirror
; The installer: the count, the handler, the select and the reset of the
; timer.
.armed:
ymxr_arm_armed  equ     *
                move.l  a5,FX_ARMED(a3)
                lea     ymxr_timers(pc),a4
                adda.w  4(a6),a4                ; the effect's installer
                move.b  d7,INST_CNT(a4)
                move.l  a5,INST_VEC(a4)
                move.b  FX_SELECT(a3),d5
                move.b  7(a6),d0
                and.b   #$7F,d0
                lsl.b   d0,d5                   ; at the timer's bits
                tst.b   7(a6)
                bmi.s   .shares
                move.b  d5,INST_SEL(a4)
                bra.s   .sel
.shares:        move.b  d5,INSTS_SEL(a4)
.sel:           move.w  #INST_SKIPW,INST_SKIP(a4)
                btst    #6,d2
                beq.s   .reset
                move.w  #$4E71,INST_SKIP(a4)    ; a nop: the stop runs
.reset:         tst.b   FX_PENDING(a3)
                beq.s   .unhooked
                movea.w ymxr_emasks-ymxr_timers+2(a6),a2
                swap    d7                      ; replaced: the hook stays
                UNMASK  d7,(a2)
                bra.w   .hooked
.unhooked:
; The hook: the word where the running handler begins the path that ends
; its source, which depends on its shape, and the branch to its stub.
ymxr_arm_run    equ     *
                movea.w (a6),a5
                movea.l (a5),a5                 ; the running handler
                move.b  FX_SHAPE(a3),d5
                .if     YMXR_MAP
                bmi.s   .h1                     ; a square and one row by
                cmp.b   #1,d5                   ; their handler; a handler
                beq.s   .h2                     ; that steps a place by its
                WBASE   a5                      ; kind, the lookup instance's
                bsr.w   ymxr_kindof
                tst.b   FX_RUN(a3)              ; where the source runs
                bne.s   .hk                     ; through a transformation
                move.w  d1,d0
.hk:            add.w   d0,d0
                add.w   d0,d0
                lea     ymxr_hooks(pc),a2
                move.w  2(a2,d0.w),d4
                move.w  (a2,d0.w),d0
                lea     (a5,d0.w),a2
                bra.s   .hook
                .else
                bne.s   .h1
                lea     TICK_LAST(a5),a2
                move.w  #TICK_HOOKW,d4
                bra.s   .hook
                .endif
.h1:            bpl.s   .h2
                tst.b   SQ_VAL(a5)              ; a square: from the handler
                bpl.s   .hrow0                  ; that the vector names to that
                lea     -SQ_OTHER(a5),a5        ; of row 0
.hrow0:         lea     SQ_LAST(a5),a2
                move.w  #SQ_HOOKW,d4
                bra.s   .hook
.h2:
                .if     YMXR_MAP
                lea     ONE_LAST(a5),a2
                move.w  #ONE_HOOKW,d4
                .else
                cmp.b   #1,d5
                bne.s   .h3
                lea     ONE_LAST(a5),a2
                move.w  #ONE_HOOKW,d4
                bra.s   .hook
.h3:            WBASE   a5
                cmp.b   #2,d5
                bne.s   .h4
                lea     TW2_LAST(a5),a2
                move.w  #TW2_HOOKW,d4
                bra.s   .hook
.h4:            cmp.b   #3,d5
                bne.s   .h5
                lea     TW3_LAST(a5),a2
                move.w  #TW3_HOOKW,d4
                bra.s   .hook
.h5:            cmp.b   #4,d5
                bne.s   .h6
                lea     TICKC_LAST(a5),a2
                move.w  #TICKC_HOOKW,d4
                bra.s   .hook
.h6:            cmp.b   #6,d5
                beq.s   .h7
                lea     TWC_LAST(a5),a2
                move.w  #TWC_HOOKW,d4
                bra.s   .hook
.h7:            lea     TWCT_LAST(a5),a2
                move.w  #TWCT_HOOKW,d4
                .endif
.hook:
ymxr_arm_hook   equ     *
                move.w  (a2),FX_HOOKW(a3)       ; the word as it is, written
                move.w  (a2),INST_BACKW(a4)     ; back at the switch or the
                move.l  a2,INST_BACKA(a4)       ; drop
                move.l  a2,FX_HOOK(a3)
                ori.w   #$0700,sr               ; the timer still running, and
                movea.w 2(a6),a5                ; the hook in place: one test
                move.b  (a5),d5                 ; and one word against a tick
                and.b   6(a6),d5
                beq.s   .stopped
                move.w  d4,(a2)
                st      FX_PENDING(a3)
.hooked:        move.w  (sp)+,sr
                movem.l (sp)+,d3/d6-d7/a6
                lea     YM_SELECT.w,a2
                moveq   #0,d0
                rts
.stopped:       move.w  (sp)+,sr
                movem.l (sp)+,d3/d6-d7/a6
                move.w  d3,d1                   ; the source
                lea     YM_SELECT.w,a2
                moveq   #1,d0
                rts
                .if     YMXR_MAP
; A start with a cut from 1 to 127: the counted kind for the columns of
; the source, through the identity or the captured mapping, in the bank
; and at the row above (ymxr_kstart). This is the piece cut_3 of the cut
; block.
                PIECE   cut_3
.xarm:          move.w  4(sp),d1                ; the source
                move.w  d6,d4
                st      WS_ARMING(a0)
                bsr.w   ymxr_kstart
                sf      WS_ARMING(a0)
                bra.w   .armed
                ENDPIECE cut_3
                .endif
                .endif
