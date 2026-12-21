; deferred.S - deferred starts (SPEC.md 4.8): the frame's paths that arm,
; settle and drop a pending start, and the record updated once the
; installer has performed it. YMXR.S includes it where YMXR_DEFER is 1.

; Update the record after installation (SPEC.md 4.8; effect.S, COPYARM).
; a3 is the record.
ymxr_take:      COPYARM a3
                rts

                .if     YMXR_BUFFERED
; The buffered player's deferred start (#473, stage 4): the advance arms,
; drops and replaces a start as the frame above does, with the model in
; place of the timer. The timer counts where the model's select
; (FX_SELECT) is other than 0, the running handler is the model's, in the
; bank FX_BBANK (buffer.S, ymxr_erow), and the pass of the model in the
; frame the switch comes before (FX_PF) makes the record the armed
; start's (ymxr_take; buffer.S, ymxr_mperf). An arming appends to the
; frame's code ymxr_parm, a writer of an armed start at the bank
; FX_BBANK does not name and at the place FX_APLACE, and ymxr_ptail,
; which writes the installer and the hook as the frame above writes them
; (buffer.S, ymxr_parm).

; A row that acts on an effect with a start pending (SPEC.md 4.8): where
; d5 is 1 the start is dropped, ymxr_pdrop and the effect's installer
; appended, and with the lookup the effect's bit of WS_XPEND cleared. The
; model follows the running timer on: FX_MARK is MARK_SWITCH, and the
; first row that reads the timer sets up the record, by FX_ARATE 1 less
; FX_PENDING (buffer.S, ymxr_mdrop); a start that resets the timer and
; the place replaces it first. d4 the effect, kept. Z where no start is
; pending after it. a3 the record; d5 and a5 clobbered.
ymxr_pend:      add.w   d4,d4
                lea     WS_FX(a0),a3
                adda.w  ymxr_afx(pc,d4.w),a3    ; its record
                lsr.w   #1,d4
                tst.w   d5
                beq.s   .done                   ; left pending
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
; The same of a stop, d5 1: the stop kept as ymxr_mtstop keeps one. d0
; clobbered.
ymxr_pstop:     bsr.s   ymxr_pend
                move.b  #MARK_SWITCH+MARK_LATE,FX_MARK(a3)
                bra.w   ymxr_mtlate
; Each effect's record past WS_FX, in reach of ymxr_arm's index.
ymxr_afx:       dc.w    0,FX_SIZE,FX_SIZE*2,FX_SIZE*3
; The effect's handler of the table at a5, in the bank FX_ABANK,
; appended and in a5 (ymxr_arm).
                .macro  AHANDLER
                move.w  d6,d5
                add.w   d5,d5
                adda.w  (a5,d5.w),a5
                adda.w  FX_ABANK(a3),a5
                move.l  a5,(a6)+
                .endm

; Arm a deferred start on a running timer (SPEC.md 4.8), as the frame
; above does, into the window below. d1 the count column, d2 the control
; byte, d3 the source, d4 the effect. Z where the start is pending; NZ
; where the model's timer is stopped, with the source in d1 for a start
; at the frame and FX_AOK clear: the timer can have halted after a
; switch, whose anchor the record has. d0, d3 to d5 and a3 to a5
; clobbered; a2 kept, and a6 past the code appended.
;
; With the lookup the arming captures the row's mapping and cut, as the
; frame above does. A square and a source of one row through a
; transformation write their entries into the handler; a source that
; steps a place runs the lookup instance of its kind (lookup_start.S,
; ymxr_lstart), and under a cut 1 to 127 the counted kind of its columns
; (buffer.S, ymxr_bkarm). A page either fills is filled before the
; window, at play with interrupts as they are.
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
                beq.w   .stopped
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
                tst.b   d1                      ; the rate the frame above
                bne.s   .cnt                    ; captures
                btst    #4,d2
                bne.s   .cnt
                move.b  FX_COUNT(a3),d1
.cnt:           move.b  d1,FX_COUNT(a3)
                move.b  d1,d7                   ; the count
                move.b  d2,d5
                and.b   #7,d5
                move.b  d5,FX_SELECT(a3)
                move.b  FX_TARGET(a3),FX_TARGET+ARMOFF(a3)
; The source, and the row it starts at, as above.
                move.w  2(sp),d3
                lsl.w   #3,d3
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
; the calls init aims at ymxr_copylook in a tune that copies from frame,
; equates so the local labels around them stay in scope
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
; The arming's head, then the writer of an armed start and its values,
; the handler in the bank FX_ABANK and the place at FX_APLACE. a1 is the
; effect's timer in ymxr_timers up to the arming's end (.single).
                bsr.w   ymxr_eparm
                lea     ymxr_timers(pc),a1
                move.w  d6,d5
                lsl.w   #3,d5
                adda.w  d5,a1                   ; its vector's word address
                tst.l   d0
                bmi.s   .shaped
; the general handler: the target, the place and the loop cell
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
; a square: its register, the two rows' difference, the marker, and the
; row the place is at; with the lookup the two rows' entries through the
; armed mapping, and row 0's, which the switch makes the record's
                ECALL   ymxr_ps0a
                lea     ymxr_at_square(pc),a5
                AHANDLER
                move.b  FX_TARGET(a3),(a6)+
                move.b  (a4),d5
                move.b  1(a4),d0
                .if     YMXR_MAP
                moveq   #0,d4
                move.b  d5,FX_ALEVEL(a3)
                move.b  FX_AMAP(a3),d4
                beq.s   .levels
                move.l  a2,-(sp)
                move.w  d0,-(sp)                ; row 1
                move.b  d5,d1                   ; row 0
                move.w  d4,d0
                bsr.w   ymxr_tab
                move.b  d1,d0
                bsr.w   ymxr_entry
                move.b  d0,FX_ALEVEL(a3)        ; row 0's entry
                move.w  (sp)+,d0
                bsr.w   ymxr_entry              ; row 1's
                move.b  FX_ALEVEL(a3),d5
                movea.l (sp)+,a2
.levels:        move.b  d5,d4
                eor.b   d0,d5
                move.b  d5,(a6)+
                move.b  d0,(a6)+
                btst    #0,d3                   ; the row the place is at
                bne.s   .row1
                move.b  d4,d0
.row1:          move.b  d0,(a6)+
                .else
                eor.b   d0,d5
                move.b  d5,(a6)+
                move.b  d0,(a6)+
                move.b  (a4,d3.w),(a6)+
                .endif
                st      FX_SHAPE+ARMOFF(a3)
                .if     YMXR_MAP
                sf      FX_BLOOK+ARMOFF(a3)     ; the model, the identity's
                move.b  FX_TARGET(a3),FX_BSEL+ARMOFF(a3)    ; handler
                .endif
                bra.s   .single
.notsq:         addq.l  #1,d0
                bne.s   .wide
; a source of one row, with the lookup its entry through the armed
; mapping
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
                move.l  a4,FX_FIRST+ARMOFF(a3)
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS+ARMOFF(a3)
                ECALL   ymxr_ptail
                movea.l a1,a5
                bra.s   .tail
; a source of several columns, or counted: widestart into the mirror, at
; the bank and the row above
.wide:          subq.l  #1,d0                   ; the tag as a start passes it
                move.w  d6,d4
                st      WS_ARMING(a0)
; the call init aims at ymxr_syncwide in a tune that syncs a voice, an
; equate so the local labels around it stay in scope
ymxr_arm_wide   equ     *
                bsr.w   ymxr_widestart
                sf      WS_ARMING(a0)
                lea     -ARMOFF(a3),a3          ; the record, past its mirror
; The arming's end: the installer's count, select and skip, and on the
; first arming the hook, which the next advance's pass reads (buffer.S,
; ymxr_mpf).
.armed:         ECALL   ymxr_ptail
                lea     ymxr_timers(pc),a5
                move.w  d6,d5
                lsl.w   #3,d5
                adda.w  d5,a5                   ; the effect's timer
.tail:          move.w  (a5),(a6)+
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
; The hook of the first arming, appended: the address of the word at the
; head of the path of the running handler that ends its source, the
; branch to its stub, a word other than 0 where the handler is a square,
; whose other row the hook's eori reads (SQ_HMASK), and the offset of the
; record's FX_HOOKW in the workspace, where the window keeps the branch
; for the stop (ticks.S, UNHOOK). The running handler is the model's
; (ymxr_bshapes), in the bank FX_BBANK; with the lookup, where the model
; has a lookup instance (FX_BLOOK), that instance, and the word of its
; kind (lookup_kinds.S, ymxr_hooks).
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
.hsite:         move.w  (a4)+,d0
                lea     0(a5,d0.w),a5
                move.l  a5,(a6)+                ; the word's address
                move.w  (a4),(a6)+              ; the branch
                moveq   #0,d0                   ; d5 below 0 for a square
                tst.w   d5
                smi     d0
                move.w  d0,(a6)+
                move.w  a3,d0
                sub.w   a0,d0
                add.w   #FX_HOOKW,d0
                move.w  d0,(a6)+
                move.b  #$80,FX_PENDING(a3)     ; armed: the next advance's
                addq.b  #4,WS_LEFT(a0)          ; pass predicts the switch,
                clr.b   FX_MARK(a3)             ; which replaces the halt
                tst.w   WS_G(a0)                ; or where G is not 0, the
                beq.s   .done                   ; arming (#473, decision 1),
                bra.w   ymxr_bnarm              ; which ends at ymxr_armdone
.kept:          clr.l   (a6)+                   ; the hook stays
ymxr_armdone    equ     *
.done:          movem.l (sp)+,d3/d6-d7/a1
                moveq   #0,d0
                rts
.stopped:       sf      FX_AOK(a3)              ; an arming derives it
                movem.l (sp)+,d3/d6-d7/a1
                move.w  d3,d1                   ; the source
                moveq   #1,d0
                rts
                .if     YMXR_MAP
; under a cut 1 to 127: the counted kind of its columns (buffer.S,
; ymxr_bkarm), which appends the arming's head
.xarm:          move.w  2(sp),d1                ; the source
                move.w  d6,d4
                st      WS_ARMING(a0)
                bsr.w   ymxr_bkarm
                sf      WS_ARMING(a0)
                bra.w   .armed
; The effect's timer, a5.
.vector:        lea     ymxr_timers(pc),a5
                move.w  d6,d5
                lsl.w   #3,d5
                adda.w  d5,a5
                rts
                .endif

; The head of an arming appended at a6 (buffer.S, ymxr_parm):
; the call and the effect's offset in ymxr_timers, bit 0 set where the
; record a3 arms in bank 1 and bit 1 where G is other than 0. d6 the
; effect; a6 past the code, every other register kept.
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

; The stop's write-back of a hook (ticks.S, UNHOOK), the effect d1 and
; a6 the workspace: where the word at the site of the installer's last
; hook is the branch the window wrote (buffer.S, ymxr_ptail), the start is
; pending, a3 is the site and d0 the word the hook replaced; otherwise,
; and on an effect whose installer the link left out (ymxr_k_defer), a3
; is ymxr_bunw, a word the player does not read. The caller writes d0 at
; a3 in the window of a restore (play.S, ymxr_restore0). The play call
; alone writes a branch at a site, and a tick between the test and the
; write writes the same word back (ticks.S, INSTALL), so the write leaves
; the site as a test inside the window leaves it. d1 clobbered.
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

; Each shape's hook from -1 (ymxr_bshapes): the offset of the word in
; the handler and the branch.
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

; Level 7 appended at a6 where a start is pending on the record a3, for
; a move of its running source and the move of the hook after it
; (ymxr_brehook), as the player without the ring makes both at level 7
; (lookup_remap.S, cut.S).
ymxr_belock:    tst.b   FX_PENDING(a3)
                beq.s   .none
                ELOCK
.none:          rts

; The hook of a pending start moved with the running source to the
; handler a4 of kind d0 (lookup_kinds.S, ymxr_hooks) by a remap or a
; recut, as ymxr_rehook moves it: the call of ymxr_prehook (buffer.S)
; and its values appended at a6, then the level back from ymxr_belock's
; window. a3 the record and d6 the effect; d0 clobbered.
ymxr_brehook:   tst.b   FX_PENDING(a3)
                beq.s   .none
                movem.l d1/a2,-(sp)
                bsr.s   ymxr_brehw
                movem.l (sp)+,d1/a2
.none:          rts
; The call and its values with FX_PENDING set, d1 and a2 clobbered as
; well (buffer.S, ymxr_bxrecut).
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

; A row that acts on an effect with a start pending (SPEC.md 4.8), at
; level 7, so the tick that would perform it is either before the test or
; after the row: where the vector names the armed handler, the switch has
; run and the record is the armed start's; otherwise, where d5 is 1, the
; start is dropped and the hooked word written back. d4 the effect. Z
; where no start is pending after it. a3 the record; a5 scratch.
ymxr_pend:      movem.l d4/a6,-(sp)
                lea     ymxr_timers(pc),a6
                lsl.w   #3,d4
                adda.w  d4,a6                   ; the effect's timer
                lsr.w   #3,d4
                mulu    #FX_SIZE,d4
                lea     WS_FX(a0),a3
                adda.w  d4,a3                   ; its record
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                movea.w (a6),a5
                movea.l (a5),a5                 ; the handler the vector names
                cmpa.l  FX_ARMED(a3),a5
                bne.s   .still
                bsr.s   ymxr_take
                bra.s   .done
.still:         tst.w   d5
                beq.s   .done                   ; left pending
                movea.l FX_HOOK(a3),a5          ; dropped
                move.w  FX_HOOKW(a3),(a5)
                clr.b   FX_PENDING(a3)
.done:          move.w  (sp)+,sr
                movem.l (sp)+,d4/a6
                tst.b   FX_PENDING(a3)
                rts

; Arm a deferred start on a running timer (SPEC.md 4.8). Patch the
; inactive bank's handler at the running source's row count modulo the
; new source length. Store count, select and timer reset in the
; installer; replace the running handler's end-path word with a branch
; to its hook. Replacing a pending start retains the hook and patches
; the installer at level 7.
;
; d1=count column, d2=control byte, d3=source, d4=effect. Z means
; pending; NZ means stopped, with source in d1 for an immediate start.
; Clobbers d0, d3 to d5 and a3 to a5.
;
; With lookups, capture the row's kept mapping in FX_AMAP. Squares and
; one-row sources store mapped entries as immediates. Stepping sources
; use the inactive bank's lookup instance, with its page prepared while
; interrupts remain enabled (ymxr_lstart).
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
; Replacing a pending lookup start first fills an unused page with
; interrupts enabled. If a tick installs the old pending start during
; that fill, the vector changes banks. Re-read it and fill the newly
; inactive bank once more. The old pending start has completed, so the
; bank remains stable until the new hook is installed (SPEC.md 4.8).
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
                ori.w   #$0700,sr               ; a start pending: replaced,
                movea.w (a6),a5                 ; unless the tick performed it
                movea.l (a5),a5                 ; since the frame read it
                cmpa.l  FX_ARMED(a3),a5
                bne.s   .live
                bsr.w   ymxr_take
                .if     YMXR_MAP
                move.w  (sp),sr                 ; none pending: the arming
                .endif                          ; runs with interrupts on
.first:         lea     ymxr_park(pc),a4        ; no source connected before
                cmpa.l  FX_FIRST(a3),a4         ; the first start
                beq.w   .stopped
                movea.w 2(a6),a4                ; the select bits of the
                move.b  (a4),d5                 ; timer's control register
                and.b   6(a6),d5
                beq.w   .stopped
; Capture the installation rate using frame rules (SPEC.md 4.3):
; explicit count, or kept count when the column is unset, plus select.
; Target comes from the mirror; mapping is the row's resulting kept
; mapping.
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
; The source, and the row it starts at: row 0 with bit 5, and otherwise R
; of the running source modulo R of this one, the count of the rows the
; running source played. Under a running cut 1 to 127 the count is L + 1,
; L the cut's last row, and under a cut of the start the row is inside it:
; the cut's first row where the row is outside the cut, row 0 with bit 5
; among them where the cut begins past it (4.8).
                move.w  4(sp),d3
                lsl.w   #3,d3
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
; The bank the vector does not point into.
                moveq   #0,d4
                movea.w (a6),a5
                movea.l (a5),a5                 ; the running handler
                lea     ymxr_bank1(pc),a2
                cmpa.l  a2,a5
                bcc.s   .bank
                move.w  #BANK,d4
.bank:          move.w  d4,FX_ABANK(a3)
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
; the call init aims at ymxr_copylook in a tune that copies from frame,
; an equate so the local labels around it stay in scope
ymxr_arm_look2  equ     *
                bsr.w   ymxr_lstart
                sf      WS_ARMING(a0)
                lea     -ARMOFF(a3),a3          ; the record, past its mirror
                bra.w   .armed
.ident:
                .endif
                tst.l   d0
                bmi.s   .shaped
; the general handler: the target, the place and the loop cell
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
; a square: its two rows, and the row the place is at
                move.w  d6,d5                   ; this effect's handler, out
                add.w   d5,d5                   ; of the kind's table
                lea     ymxr_at_square(pc),a5
                adda.w  (a5,d5.w),a5
                adda.w  d4,a5
                move.b  FX_TARGET(a3),SQ_SEL(a5)
                move.b  (a4),d5
                move.b  1(a4),d0
                eor.b   d0,d5
                move.b  d5,SQ_MASK(a5)
                move.b  (a4,d3.w),SQ_VAL(a5)
                st      FX_SHAPE+ARMOFF(a3)
                .if     YMXR_MAP
                move.b  (a4),FX_ALEVEL(a3)      ; row 0's level, which the
                tst.b   FX_AMAP(a3)             ; switch makes the record's;
                beq.s   .single                 ; through a transformation the
                move.b  (a4),d1                 ; entries of the two rows in
                move.b  1(a4),d4                ; their place (1.10.2)
                moveq   #0,d0
                move.b  FX_AMAP(a3),d0
                bsr.w   ymxr_tab
                move.b  d1,d0
                bsr.w   ymxr_entry
                move.b  d0,d1                   ; row 0's
                move.b  d4,d0
                bsr.w   ymxr_entry              ; row 1's
                move.b  d1,FX_ALEVEL(a3)
                move.b  d1,d5
                eor.b   d0,d5
                move.b  d5,SQ_MASK(a5)
                tst.l   d3                      ; the row the place is at
                beq.s   .row0
                move.b  d0,d1
.row0:          move.b  d1,SQ_VAL(a5)
                .endif
                bra.s   .single
.notsq:         addq.l  #1,d0
                bne.s   .wide
; a source of one row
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
; a source of several columns, or counted: widestart into the mirror, at
; the bank and the row above
.wide:          subq.l  #1,d0                   ; the tag as a start passes it
                move.w  d6,d4
                st      WS_ARMING(a0)
; the call init aims at ymxr_copywide in a tune that copies from frame,
; an equate so the local labels around it stay in scope
ymxr_arm_wide   equ     *
                bsr.w   ymxr_widestart
                sf      WS_ARMING(a0)
                lea     -ARMOFF(a3),a3          ; the record, past its mirror
; the installer: the count, the handler, the select and the timer reset
.armed:         move.l  a5,FX_ARMED(a3)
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
                bne.w   .hooked                 ; replaced: the hook stays
; the hook: the word at the head of the running handler's path that ends
; its source, by the shape it runs, and the branch to its stub
                movea.w (a6),a5
                movea.l (a5),a5                 ; the running handler
                move.b  FX_SHAPE(a3),d5
                .if     YMXR_MAP
                bmi.s   .h1                     ; a square and one row by
                cmp.b   #1,d5                   ; their handler; a handler
                beq.s   .h2                     ; that steps a place by its
                bsr.w   ymxr_kindof             ; kind, the lookup instance's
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
                move.b  SQ_MASK(a5),SQ_HMASK(a5)    ; the square's other row
                lea     SQ_LAST(a5),a2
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
.h3:            cmp.b   #2,d5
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
.hook:          move.w  (a2),FX_HOOKW(a3)       ; the word as it is, written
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
; a start under a cut 1 to 127: the counted kind of its columns, through
; the identity or the captured mapping, in the bank above and at the row
; above (ymxr_kstart); the piece cut_3 of the cut's block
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
