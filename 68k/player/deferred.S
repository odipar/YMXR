; deferred.S - deferred starts (SPEC.md 4.8): the parts of the frame
; code that arm a pending start, settle it or drop it, and the update of
; the record after the installer has made the start. YMXR.S includes
; this file if YMXR_DEFER is 1.

; Updates the record after the installer has made a start (SPEC.md 4.8;
; effect.S, COPYARM). a3 is the record.
ymxr_take:      COPYARM a3
                rts


; For a row that uses an effect with a pending start (SPEC.md 4.8). It
; runs at level 7, so that the tick that would make the start comes
; before the test or after the row. If the word that the hook replaced is
; back in its place, the installer has made the switch, and the record
; becomes that of the armed start. If not, and d5 is 1, the start is
; dropped, and the word is written back here.
;
; d4 is the effect. Returns Z if no start is pending after it, and a3 is
; the record. a5 is clobbered. ymxr_pend0 is the same with 0 in d5.
; ymxr_pendr and ymxr_pendr0 have the record in a3 already, and do not read
; d4. ymxr_pendm is ymxr_pendr0, but first masks the timer (effect.S, MASK).
; It gets the mask register and the bit in d3 as ymxr_widestart does
; (start.S), and returns the bit to set again.
ymxr_pend0:     moveq   #0,d5
ymxr_pend:      move.w  d4,-(sp)
                mulu    #FX_SIZE,d4
                lea     WS_FX(a0),a3
                adda.w  d4,a3                   ; its record
                bra.s   ymxr_pendrec
ymxr_pendm:     swap    d3
                movea.w d3,a5
                swap    d3
                MASK    d3,(a5),d5
ymxr_pendr0:    moveq   #0,d5
ymxr_pendr:     move.w  d4,-(sp)
ymxr_pendrec:   move.w  sr,-(sp)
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
; d1 is the count column, d2 the control byte, d3 the source, d4 the
; effect and a3 its record. Returns Z if the start is pending. Returns NZ if the timer is
; stopped. d1 is then the source, for a start in this frame. d0, d1, d4,
; d5 and a3 to a5 are clobbered, and a2 becomes the address of the YM
; again.
;
; With the lookup, the kept mapping of the row is captured in FX_AMAP.
; For a square and a source of one row, the mapped entries are written
; into the handler as immediates. A source that steps a place uses the
; lookup instance in the bank that does not run. Its page is prepared
; while interrupts are still enabled (ymxr_lstart).
                .if     YMXR_ROWS=0
ymxr_armev:
                .endif
ymxr_arm:       movem.l d3/d6-d7/a6,-(sp)       ; the source at 4(sp) below
                move.w  sr,-(sp)
                move.w  d4,d6                   ; the effect
                lea     ymxr_timers(pc),a6
                lsl.w   #3,d4
                adda.w  d4,a6                   ; its timer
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
                moveq   #0,d0                   ; kind, the lookup instance's
                moveq   #10,d1
                tst.b   d5                      ; the general handler, as
                beq.s   .kind                   ; ymxr_kindof returns it
                WBASE   a5
                bsr.w   ymxr_kindof
.kind:          tst.b   FX_RUN(a3)              ; where the source runs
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
