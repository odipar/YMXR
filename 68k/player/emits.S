; emits.S - the macros of the buffered player's advance that append one
; of a frame's writes to the code of the slot it writes, at a6 (buffer.S).
; The play call runs that code inside its call: an MFP register through
; its absolute word address, a place's reset through a1, which the code
; loads with the handler's address first, and a start through the call
; of a writer of the play call's, with the start's values after the
; call. A byte's immediate is the low byte of its word, which the 68000
; reads; the high byte is the register's other byte and is not read.

; Level 7 for the writes that follow, as the player without the ring
; makes a start's writes in one window: move.w sr,-(sp), ori.w #$0700,sr.
                .macro  ELOCK
                move.l  #$40E7007C,(a6)+
                move.w  #$0700,(a6)+
                .endm

; The level back: move.w (sp)+,sr.
                .macro  EUNLOCK
                move.w  #$46DF,(a6)+
                .endm

; move.b #val,addr.w: the low byte of data register \val into an MFP
; register.
                .macro  EMB     val,addr
                move.w  #$11FC,(a6)+
                move.w  \val,(a6)+
                move.w  #(\addr)&$FFFF,(a6)+
                .endm

; A timer's stop, andi.b #keep,ctrl.w, then move.b #drop,ipr.w, which
; drops the tick the timer latched: 12 bytes, three moves of a long.
                .macro  ESTOP   keep,ctrl,drop,ipr
                move.l  #$02380000|((\keep)&$FF),(a6)+
                move.l  #(((\ctrl)&$FFFF)<<16)|$11FC,(a6)+
                move.l  #(((\drop)&$FF)<<16)|((\ipr)&$FFFF),(a6)+
                .endm

; lea (handler).l,a1, the handler's address in address register \areg.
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

; A place at \at of the handler at a1 at its row 0, which a place's reset
; writes: row 0's address in \dn, clobbered.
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

; A frame value of copy from frame (copy.S, ymxr_fv): the low byte of
; data register \dn into the advance's copy at register \rn, ymxr_afv at
; address register \at (buffer.S), and as move.b #value,d16(a4) into the
; frame value, which the play call writes.
                .macro  EFV     rn,dn,at
                move.b  \dn,\rn(\at)
                move.w  #$197C,(a6)+
                move.w  \dn,(a6)+
                move.w  #ymxr_fv+(\rn*FV_STRIDE)-ymxr_bbase,(a6)+
                .endm

; jsr d16(a4): a routine of the play call's, \to less ymxr_bbase (buffer.S).
                .macro  ECALL   to
                move.l  #$4EAC0000+((\to-ymxr_bbase)&$FFFF),(a6)+
                .endm

; One column's values of a start of a source of several columns
; (start.S, WSLOT; buffer.S, ymxr_pw): the register the map names for the
; slot, the column's place at row 0, and its loop cell; its place at row
; 0 into the effect's record. a2 the target's row of the map, d1 the
; stride, d0 the loop cell, a4 the first row, a5 the handler, a3 the
; record; d4 and d5 clobbered.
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

; A row that writes the timer or the vector of the effect of the record
; \fx, or may: the effect's bit of WS_NEARW set, which the frame's first
; test clears, so the play call makes the writes of a switch the frame
; tests before the frame's (#473, decision 28; buffer.S, ymxr_bnset and
; ymxr_bnmove).
                .macro  ENEAR   fx
                bset    #(\fx-WS_FX)/FX_SIZE,WS_NEARW(a0)
                .endm

; A row of pass 3b, which writes the timer of the record \fx without a
; start, where the model follows it: the model reads the timer at the
; row's frame (buffer.S, ymxr_mtake), \flags the row's flags. a3 the
; record; d0 clobbered.
                .macro  ETAKE   fx,flags
                tst.b   \fx+FX_MARK(a0)
                beq.s   .e\~
                lea     \fx(a0),a3
                moveq   #\flags,d0
                bsr.w   ymxr_mtake
.e\~:
                .endm

; A count the row writes without a control byte, d1, on the record \fx. A
; counting timer that reloads this count already keeps its ticks, and the
; record its following: the select is other than 0 and the count is the
; record's, with FX_ARATE 0, the record's rate the running timer's. Every
; other count is a row of pass 3b, or with a start pending a row of
; ymxr_mprow, and clears the anchor of rule 4 (buffer.S, ymxr_mtcount).
; The rig leaves the read of the select at .alike out of its count. a3 and
; d0 clobbered.
                .macro  ECOUNT  fx
                .if     YMXR_DEFER
                cmp.b   \fx+FX_COUNT(a0),d1
                bne.s   .new\~
.alike\~:       tst.b   \fx+FX_SELECT(a0)
                beq.s   .new\~
                tst.b   \fx+FX_ARATE(a0)
                beq.s   .on\~
.new\~:         tst.w   \fx+FX_PENDING(a0)      ; and FX_MARK, the low byte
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

; The same of a stop (buffer.S, ymxr_mtstop).
                .macro  ETSTOP  fx
                move.b  \fx+FX_MARK(a0),d0
                beq.s   .e\~
                cmp.b   #MARK_STOP,d0
                beq.s   .e\~
                lea     \fx(a0),a3
                bsr.w   ymxr_mtstop
.e\~:
                .endm

; The same where the row sets the control column, d2: its bits 7 to 5
; the flags (ymxr_mtakek). With the lookup one test of FX_MARK serves
; every row without a start, and ymxr_mtakek resolves a start the model
; has not read at a row that leaves the control column unset. a3
; clobbered.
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

; The head of a followed start with the lookup (EMARK; #473, decision
; 19): FX_MARK MARK_RECUTS and FX_XN XN_START, WS_NEXT and WS_LEFT in
; FX_FSTART and FX_FHALT, and \from, the source's first row, in FX_XD;
; the first read that sets later frames resolves it (buffer.S, ymxr_bres),
; and a recut can list the start's recuts first (ymxr_bxsel).
                .macro  EHEAD   from
                move.b  #MARK_RECUTS,FX_MARK(a3)
                st      FX_XN(a3)
                move.l  WS_NEXT(a0),FX_FSTART(a3)
                move.l  WS_LEFT(a0),FX_FHALT(a3)
                move.l  \from,FX_XD(a3)
                .endm

; A start of source d1 with the control byte d2 below $E0 where the model
; follows the timer of the record \fx (ymxr_mtakes): at the gap the model
; reads the timer at the row's frame, and with the lookup a start that
; leaves the select as it is ends the list of recuts. The control byte
; comes first: a start of $E0 or more resets the timer and the place,
; the model counts the place of a source that loops from it
; (equates.S, MARK_LOOP): FX_MARK, and s + 1 in FX_FSTART, s the frame.
; WS_LEFT is minus 1 to 65,535 frames here, so its low word is enough of
; it. The EMARK of a source that plays once writes its mark after it, and
; a start of copy from frame on an effect that defers no start makes
; FX_MARK 0 (ymxr_bcopystart). a3 and d0 clobbered.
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

; A start of a source that plays once, for the model (buffer.S,
; ymxr_mfol), \from its first row. Where the row resets the timer and the
; place (bits 7, 6 and 5 of the control byte d2), the next advance reads
; the start: d2 at FX_MARK of the record a3, and 2 added to the high byte
; of WS_LEFT. With the lookup the start writes the head (EHEAD), and an
; arming, a3 the mirror, writes FX_AMARK and WS_LEFT as before. Otherwise
; FX_MARK is 0, which ends the following of the effect, but at a start
; of the gap the model reads (ETAKES), MARK_ROW.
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

; The loop word of a start's values: LOOPW where d0, the loop cell, is a
; row, and \once where the source plays once, whose start the model
; reads (EMARK), \from its first row.
                .macro  EWLOOP  once,from
                tst.l   d0
                bne.s   .l\~
                EMARK   \from
                move.w  #\once,(a6)+
                bra.s   .d\~
.l\~:           move.w  #LOOPW,(a6)+
.d\~:
                .endm

; The place's reset of one column (start.S, WPLACE): its place at row 0,
; out of the effect's record at a3, into the handler at a1, a5 its
; address. d0 clobbered.
                .macro  EWPLACE first,ptr
                move.l  \first(a3),d0
                EPLACE0 d0,\ptr
                .endm

; The last row's place of a counted handler at row 0 (start.S, WLAST):
; the first place's word, as EPLACE0 writes it at TICK_PTR, plus R - 1,
; into \lastp. d0 clobbered.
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
