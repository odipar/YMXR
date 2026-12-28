; emits.S - the macros with which the advance of the buffered player
; adds the writes of a frame to the code of its slot, at a6 (buffer.S).
; The play call runs that code. An MFP register is written through its
; absolute word address. The place of a handler of one column is reset at
; its absolute address. That of a handler of several columns is reset
; through a1, which the code first loads with the address of the handler.
; A start calls a writer of the play call, with the values of the start
; after the call.
;
; An immediate byte is the low byte of its word, which is the one the
; 68000 reads. The high byte is not cleared, and has the other byte of
; the register it came from.

; Sets level 7 for the writes that follow, since the player without the
; ring also makes the writes of a start in one window: move.w sr,-(sp),
; ori.w #$0700,sr.
                .macro  ELOCK
                move.l  #$40E7007C,(a6)+
                move.w  #$0700,(a6)+
                .endm

; Sets the level back: move.w (sp)+,sr.
                .macro  EUNLOCK
                move.w  #$46DF,(a6)+
                .endm

; move.b #val,addr.w: writes the low byte of data register \val to an
; MFP register.
                .macro  EMB     val,addr
                move.w  #$11FC,(a6)+
                move.w  \val,(a6)+
                move.w  #(\addr)&$FFFF,(a6)+
                .endm

; Writes the count and the select of Timer A or B at level 7, for a timer
; that may be running (effect.S, .both). \cn and \sl are data registers
; with the count and the select. The code is:
;
;   move.w sr,d0
;   move.w #$2700,sr
;   move.b #count,data.w
;   tst.b  data.w
;   move.b #select,ctrl.w
;   move.w d0,sr
                .macro  ERATE   cn,sl,data,ctrl
                move.l  #$40C046FC,(a6)+
                move.l  #$270011FC,(a6)+
                move.w  \cn,(a6)+
                move.l  #(((\data)&$FFFF)<<16)|$4A38,(a6)+
                move.l  #(((\data)&$FFFF)<<16)|$11FC,(a6)+
                move.w  \sl,(a6)+
                move.l  #(((\ctrl)&$FFFF)<<16)|$46C0,(a6)+
                .endm

; Stops a timer with andi.b #keep,ctrl.w, and drops a tick that the
; timer has latched with move.b #drop,ipr.w. This is 12 bytes, in three
; moves of a long.
                .macro  ESTOP   keep,ctrl,drop,ipr
                move.l  #$02380000|((\keep)&$FF),(a6)+
                move.l  #(((\ctrl)&$FFFF)<<16)|$11FC,(a6)+
                move.l  #(((\drop)&$FF)<<16)|((\ipr)&$FFFF),(a6)+
                .endm

; lea (handler).l,a1: loads the address of the handler, which is in
; address register \areg.
                .macro  EHANDLER areg
                move.w  #$43F9,(a6)+
                move.l  \areg,(a6)+
                .endm

; move.w #val,\at(a1).
                .macro  EW1     val,at
                move.w  #$337C,(a6)+
                move.w  \val,(a6)+
                move.w  #\at,(a6)+
                .endm

; Resets a place: sets the place at offset \at of the handler at a1 to
; row 0. \dn has the address of row 0, and is clobbered.
                .macro  EPLACE0 dn,at
                .if     YMXR_PCREL
                sub.l   a5,\dn
                sub.l   #\at,\dn
                move.w  #$337C,(a6)+
                move.w  \dn,(a6)+
                .else
                move.w  #$237C,(a6)+
                move.l  \dn,(a6)+
                .endif
                move.w  #\at,(a6)+
                .endm

; Writes a frame value of copy from frame (copy.S, ymxr_fv), the low
; byte of data register \dn for register \rn. It goes into the copy of
; the advance, ymxr_afv, which address register \at points to
; (buffer.S), and into the code as move.b #value,d16(a4), with which the
; play call writes the frame value.
                .macro  EFV     rn,dn,at
                move.b  \dn,\rn(\at)
                move.w  #$197C,(a6)+
                move.w  \dn,(a6)+
                move.w  #ymxr_fv+(\rn*FV_STRIDE)-ymxr_bbase,(a6)+
                .endm

; jsr d16(a4): calls a routine of the play call. The displacement is \to
; less ymxr_bbase (buffer.S).
                .macro  ECALL   to
                move.l  #$4EAC0000+((\to-ymxr_bbase)&$FFFF),(a6)+
                .endm

; The values of one column for the start of a source with several
; columns (start.S, WSLOT; buffer.S, ymxr_pw): the register that the map
; names for the slot, the place of the column at row 0, and its loop
; cell. The place at row 0 is also stored in the record of the effect.
; a2 is the row of the map for the target, d1 the stride, d0 the loop
; cell, a4 the first row, a5 the handler and a3 the record. d4 and d5
; are clobbered.
                .macro  EWDATA  ptr,first,at
                move.b  \at(a2),d4              ; the register it selects
                move.w  d4,(a6)+
                moveq   #0,d5
                move.b  \at+1(a2),d5            ; the column this slot writes
                mulu    d1,d5                   ; where it is from column 0
                move.l  d0,d4                   ; the column's loop cell, or
                beq.s   .none\~                 ; 0 where the source plays
                add.l   d5,d4                   ; once
.none\~:        add.l   a4,d5                   ; the place at row 0, kept for
                move.l  d5,\first(a3)           ; the place's reset
                .if     YMXR_PCREL
                sub.w   a5,d5
                sub.w   #\ptr,d5
                move.w  d5,(a6)+
                tst.l   d4
                beq.s   .once\~
                sub.w   a5,d4
                sub.w   #\ptr,d4
.once\~:        move.w  d4,(a6)+
                .else
                move.l  d5,(a6)+
                move.l  d4,(a6)+
                .endif
                .endm

; For a row that writes the timer or the vector of the effect with
; record \fx, or may do so: sets the bit of the effect in WS_NEARW. The
; first test of the frame clears the bits. The play call then makes the
; writes of a switch that the frame tests before those of the frame
; itself (#473, decision 28; buffer.S, ymxr_bnset and ymxr_bnmove).
                .macro  ENEAR   fx
                bset    #(\fx-WS_FX)/FX_SIZE,WS_NEARW(a0)
                .endm

; For a count, d1, that a row writes without a control byte, on the
; record \fx. If the timer runs and already reloads this count, its
; ticks do not change, and the model goes on as it was. That is so if
; the select is not 0, the count is that of the record, and FX_ARATE is
; 0, so that the rate in the record is that of the running timer. Every
; other count is a timer change, or with a pending start a row for
; ymxr_mprow, and clears the anchor of rule 4 (buffer.S, ymxr_mtcount).
; The rig does not count the read of the select at .alike. a3 and d0 are
; clobbered.
                .macro  ECOUNT  fx
                .if     YMXR_DEFER
                cmp.b   \fx+FX_COUNT(a0),d1
                bne.s   .new\~
.alike\~:       tst.b   \fx+FX_SELECT(a0)
                beq.s   .new\~
                tst.b   \fx+FX_ARATE(a0)
                beq.s   .on\~
.new\~:         tst.w   \fx+FX_PENDING(a0)      ; and FX_MARK, its low byte
                bne.s   .row\~
                sf      \fx+FX_AOK(a0)
                bra.s   .on\~
.row\~:
                .else
                tst.b   \fx+FX_MARK(a0)
                beq.s   .on\~
                cmp.b   \fx+FX_COUNT(a0),d1
                bne.s   .row\~
.alike\~:       tst.b   \fx+FX_SELECT(a0)
                bne.s   .on\~
.row\~:
                .endif
                lea     \fx(a0),a3
                bsr.w   ymxr_mtcount
.on\~:
                .endm

; For a stop, which is also a timer change (buffer.S, ymxr_mtstop).
                .macro  ETSTOP  fx
                move.b  \fx+FX_MARK(a0),d0
                beq.s   .e\~
                cmp.b   #MARK_STOP,d0
                beq.s   .e\~
                lea     \fx(a0),a3
                bsr.w   ymxr_mtstop
.e\~:
                .endm

; For a row that sets the control column, d2, which is also a timer
; change. Bits 7 to 5 of d2 are its flags (ymxr_mtakek). With the
; lookup, one test of FX_MARK is enough for every row without a start:
; if the control column is not set, ymxr_mtakek resolves a start that
; the model has not read yet. a3 is clobbered.
                .macro  ETAKEK  fx
                .if     YMXR_MAP=0
                tst.b   d2
                bpl.s   .e\~
                .endif
                tst.b   \fx+FX_MARK(a0)
                beq.s   .e\~
                .if     YMXR_MAP
                tst.b   d2
                bmi.s   .s\~
                cmp.b   #MARK_RECUTS,\fx+FX_MARK(a0)
                bne.s   .e\~
.s\~:
                .endif
                lea     \fx(a0),a3
                bsr.w   ymxr_mtakek
.e\~:
                .endm

; For a select, d1, that a row writes with a record that has a list of
; recuts: adds the select to the list as a restart (buffer.S,
; ymxr_bxrun). A start that the model has not read yet, with XN_START in
; FX_XN, stays as it is. The select is then that of the start itself,
; since a row without a start has already resolved it at _rate (ETAKEK).
; a3 and d0 are clobbered.
                .macro  ELISTED fx
                cmp.b   #MARK_RECUTS,\fx+FX_MARK(a0)
                bne.s   .e\~
                tst.b   \fx+FX_XN(a0)
                bmi.s   .e\~
                lea     \fx(a0),a3
                bsr.w   ymxr_bxrun
.e\~:
                .endm

; The head of a start that the model follows, with the lookup (EMARK;
; #473, decision 19). FX_MARK becomes MARK_RECUTS, FX_XN becomes
; XN_START, and \from, the first row of the source, goes into FX_XD.
; ETAKES has set FX_FSTART to s + 1, where s is the frame. The first
; read that sets later frames resolves the start (buffer.S, ymxr_bres).
; Before that, a recut can begin a list of the recuts of this start
; (ymxr_bxsel).
                .macro  EHEAD   from
                move.b  #MARK_RECUTS,FX_MARK(a3)
                st      FX_XN(a3)
                move.l  \from,FX_XD(a3)
                .endm

; For a start of source d1 with control byte d2, on the record \fx.
;
; With a control byte below $E0 the start keeps the period or the place
; of the timer. If the model follows the timer, it then reads where the
; timer is at the frame of the row (ymxr_mtakes). With the lookup, a
; start that leaves the select as it is also ends the list of recuts.
;
; A start of $E0 or more resets the timer and the place, and the model
; counts the place of a source that loops from there (equates.S,
; MARK_LOOP). This sets FX_MARK, and FX_FSTART to s + 1, where s is the
; frame. WS_LEFT is minus 1 to 16,384 frames here, so its low word is
; enough. For a source that plays once, EMARK writes its mark after this
; one. A start of copy from frame on an effect that defers no start sets
; FX_MARK to 0 (ymxr_bcopystart).
;
; a3 and d0 are clobbered.
                .macro  ETAKES  fx
                cmp.b   #$E0,d2
                bcc.s   .l\~
                tst.b   \fx+FX_MARK(a0)
                beq.s   .e\~
                lea     \fx(a0),a3
                bsr.w   ymxr_mtakes
                bra.s   .e\~
.l\~:           move.b  #MARK_LOOP,\fx+FX_MARK(a0)
                moveq   #-1,d0
                move.w  WS_LEFT+2(a0),d0
                add.l   WS_NEXT(a0),d0
                addq.l  #1,d0
                move.l  d0,\fx+FX_FSTART(a0)
.e\~:
                .endm

; For a start of a source that plays once: passes it to the model (buffer.S,
; ymxr_mfol). \from is the first row of the source.
;
; If the row resets the timer and the place, so with bits 7, 6 and 5 of
; control byte d2 set, the next advance reads the start. For that, d2
; goes into FX_MARK of the record a3, and 2 is added to the high byte of
; WS_LEFT. With the lookup the start writes the head instead (EHEAD),
; except when a start is armed. a3 is then the mirror, and FX_AMARK and
; WS_LEFT are written as without the lookup.
;
; With any other control byte FX_MARK becomes 0, and the model stops
; following the effect. Only MARK_ROW stays, from a start that the model
; has read (ETAKES).
                .macro  EMARK   from
                cmp.b   #$E0,d2
                bcc.s   .f\~
                cmp.b   #MARK_ROW,FX_MARK(a3)
                beq.s   .m\~
                clr.b   FX_MARK(a3)
                bra.s   .m\~
                .if     YMXR_MAP
                .if     YMXR_DEFER
.a\~:           move.b  d2,FX_MARK(a3)
                addq.b  #2,WS_LEFT(a0)
                bra.s   .m\~
.f\~:           tst.b   WS_ARMING(a0)
                bne.s   .a\~
                .else
.f\~:
                .endif
                EHEAD   \from
                .else
.f\~:           move.b  d2,FX_MARK(a3)
                addq.b  #2,WS_LEFT(a0)
                .endif
.m\~:
                .endm

; The loop word in the values of a start. It is LOOPW if d0, the loop
; cell, is a row, and \once if the source plays once. In that case the
; model also reads the start (EMARK). \from is the first row of the
; source.
                .macro  EWLOOP  once,from
                tst.l   d0
                bne.s   .l\~
                EMARK   \from
                move.w  #\once,(a6)+
                bra.s   .d\~
.l\~:           move.w  #LOOPW,(a6)+
.d\~:
                .endm

; Resets the place of one column (start.S, WPLACE): its place at row 0,
; from the record of the effect at a3, goes into the handler at a1. a5
; is the address of that handler. d0 is clobbered.
                .macro  EWPLACE first,ptr
                move.l  \first(a3),d0
                EPLACE0 d0,\ptr
                .endm

; The place of the last row for a counted handler at row 0 (start.S,
; WLAST): the word of the first place, as EPLACE0 writes it at TICK_PTR,
; plus R - 1. It goes into \lastp. d0 is clobbered.
                .macro  EWLAST  lastp
                move.l  FX_FIRST(a3),d0
                .if     YMXR_PCREL
                sub.l   a5,d0
                sub.l   #TICK_PTR,d0
                .endif
                add.w   FX_ROWS+2(a3),d0
                subq.w  #1,d0
                EW1     d0,\lastp
                .endm
