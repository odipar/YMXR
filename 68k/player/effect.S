; effect.S - EFFECT, the four columns of one effect at the frame, which
; play.S expands once an effect.

; A piece of an effect's frame code that some songs run alone: the piece
; \{kind}<e>\n of effect e, whose record is at \fx, \n the piece's number
; after its underscore, as _3 (doc/LINKER.md).
                .macro  EPIECE  kind,n,fx
                .if     (\fx-WS_FX)=0
                PIECE   \{kind}0\n
                .endif
                .if     (\fx-WS_FX)=FX_SIZE
                PIECE   \{kind}1\n
                .endif
                .if     (\fx-WS_FX)=(2*FX_SIZE)
                PIECE   \{kind}2\n
                .endif
                .if     (\fx-WS_FX)=(3*FX_SIZE)
                PIECE   \{kind}3\n
                .endif
                .endm
                .macro  EENDPIECE kind,n,fx
                .if     (\fx-WS_FX)=0
                ENDPIECE \{kind}0\n
                .endif
                .if     (\fx-WS_FX)=FX_SIZE
                ENDPIECE \{kind}1\n
                .endif
                .if     (\fx-WS_FX)=(2*FX_SIZE)
                ENDPIECE \{kind}2\n
                .endif
                .if     (\fx-WS_FX)=(3*FX_SIZE)
                ENDPIECE \{kind}3\n
                .endif
                .endm

; a5 the counted instance of one column of the effect whose record is at
; fx, in bank 0: EFFECT has rmac's twenty arguments, so the record's
; offset picks the instance.
                .if     YMXR_MAP
                .macro  CNTOF   fx
                .if     (\fx-WS_FX)/FX_SIZE=0
                lea     ymxr_cnt0(pc),a5
                .endif
                .if     (\fx-WS_FX)/FX_SIZE=1
                lea     ymxr_cnt1(pc),a5
                .endif
                .if     (\fx-WS_FX)/FX_SIZE=2
                lea     ymxr_cnt2(pc),a5
                .endif
                .if     (\fx-WS_FX)/FX_SIZE=3
                lea     ymxr_cnt3(pc),a5
                .endif
                .endm
                .endif

; The record at rec updated once the installer has performed its start
; (SPEC.md 4.8; deferred.S, ymxr_take): the armed shape, row-0 places and
; row count copied, then pending cleared. With the lookup in, the
; captured mapping runs and the kept one stays (1.10.3), the square's
; level copied for a reset; FX_USE selects the armed bank's prepared page.
                .if     YMXR_DEFER
                .macro  COPYARM rec
                .if     YMXR_PERF
                move.b  FX_LOADA(\rec),FX_LOADN(\rec)
                sf      FX_LOADA(\rec)
                .endif
                move.b  FX_SHAPE+ARMOFF(\rec),FX_SHAPE(\rec)
                move.l  FX_FIRST+ARMOFF(\rec),FX_FIRST(\rec)
                move.l  FX_FIRST2+ARMOFF(\rec),FX_FIRST2(\rec)
                move.l  FX_FIRST3+ARMOFF(\rec),FX_FIRST3(\rec)
                move.l  FX_ROWS+ARMOFF(\rec),FX_ROWS(\rec)
                .if     YMXR_MAP
                move.b  FX_ALEVEL(\rec),FX_LEVEL(\rec)
                move.b  FX_AMAP(\rec),FX_RUN(\rec)
                move.b  FX_ACUT(\rec),FX_CRUN(\rec) ; its captured cut runs
                bclr    #7,FX_CRUN(\rec)        ; (1.11.3)
                .endif
                .if     YMXR_BUFFERED           ; the model of the handler:
                move.w  FX_ABANK(\rec),FX_BBANK(\rec)   ; its bank, and with
                .if     YMXR_MAP                ; the lookup its instance and
                move.w  FX_BLOOK+ARMOFF(\rec),FX_BLOOK(\rec)    ; its first
                st      WS_CDIRTY(a0)           ; register, and the registers
                .endif                          ; of copy from frame read again
                .endif
                clr.b   FX_PENDING(\rec)
                .endm
                .endif

; One effect: the target kept, the source started or stopped, the timer's
; count and select written, with the timer's and the place's reset. Its
; frame code is pieces: the head, \{eff}_1, up to the branch that tells
; the shapes apart; the start of a square, square<e>_3; the start of a
; source of one row, one<e>_3; with the lookup in, the paths that read
; the cut column, cut<e>_1, and the start through a transformation and
; the remap, map<e>_1; with the deferred start in, the paths that arm and
; read a pending start, defer<e>_1; and the rest, \{eff}_5, which play.S
; ends. A link leaves a piece out where the effect runs none of it, and
; init reads the bytes of the pieces the effect keeps out of ymxr_resets
; wherever a branch it aims reaches past them.
                .macro  EFFECT  fx,ct,cs,cc,cn,cm,ctrl,data,ier,bit,keep,shift,shared,tick,sq,one,eff,vector,lk,cx
; The head is the effect's first read where the tune runs the effect, and
; a branch over its columns where it does not: init writes the one word
; that separates them, and the word after it has the read's
; displacement or the branch's, by which head it is.
\{tick}_over:
q\{ct}:         bra.w   \{tick}_done
                QOR     \cs                     ; the set bits at once
                QOR     \cc
                .if     YMXR_MAP
                QOR     \cm                     ; and the mapping's, or the
                .endif                          ; cut's in a tune of version
\{tick}_head:   bmi.s   \{tick}_some            ; 11 that maps no value
\{tick}_count:
                QREAD   \cn                     ; the count alone, or no column
                beq.w   \{tick}_done
                .if     YMXR_BUFFERED
                ECOUNT  \fx                     ; a row of pass 3b, which
                                                ; resolves a start the model
                                                ; has not read first
                .if     YMXR_DEFER
                ENEAR   \fx                     ; a write of the timer
                .endif
                EMB     d1,\data
                .else
                move.b  d1,\data.w              ; the count, the timer running on
                .endif
                move.b  d1,\fx+FX_COUNT(a0)
                bra.w   \{tick}_done
                .if     YMXR_MAP
; A tune of version 11 that maps a value has its cut columns past the
; mapping columns, and init aims the branch above here: the cut column's
; set bit is ored with the four (SPEC.md 3.3.5).
\{tick}_xhead:  QOR     \cx
                bpl.s   \{tick}_count
                .endif
\{tick}_some:
                READ2   \cc
                tst.b   d2                      ; the timer's reset stops the
                bpl.s   \{tick}_kept            ; timer before the source is
\{tick}_rs:     btst    #6,d2                   ; switched, so no tick of the
                beq.s   \{tick}_kept            ; old rate reads the new
\{tick}_rstop:
                .if     YMXR_BUFFERED
                .if     YMXR_DEFER
                sf      \fx+FX_AOK(a0)          ; an arming derives it
                .endif
                ESTOP   \keep,\ctrl,255-(1<<\bit),\ier+4
                .else
                andi.b  #\keep,\ctrl.w          ; source, and the tick latched
                move.b  #255-(1<<\bit),(\ier+4).w ; before the stop is dropped
                .endif
\{tick}_kept:
                READ    \ct
                bpl.s   .t\~
                and.b   #$7F,d1
                move.b  d1,\fx+FX_TARGET(a0)
.t\~:           READ    \cs
\{tick}_unset:  bpl.w   \{tick}_rate            ; _retune where a row defers
                and.w   #$7F,d1                 ; a start, and bra.w _check
\{tick}_set:    beq.w   \{tick}_stop            ; below (4.8)
; a start: the source as init resolved it, the handler aimed at its rows
\{tick}_now:
; The gap of pass 3b, and with the lookup a start whose row leaves the
; select as it is, which ends the list of recuts with the select the list
; resolves (buffer.S, ymxr_mtakes); with the deferred start ymxr_banchor
; tests them after the anchor's test of the control byte.
                .if     YMXR_PERF
                move.b  d1,\fx+FX_LOADN(a0)     ; the load's (load.S)
                .endif
                .if     YMXR_BUFFERED&YMXR_DEFER
                lea     \fx(a0),a3              ; the anchor of a start at
                bsr.w   ymxr_banchor            ; the frame (buffer.S)
                .endif
                .if     YMXR_BUFFERED&(YMXR_DEFER=0)
                ETAKES  \fx
                .endif
\{tick}_nowb:
                .if     YMXR_MAP
                bra.w   \{tick}_mapped          ; init aims it at _start in a
\{tick}_start:                                  ; tune that maps no value
                .endif
                lsl.w   #3,d1
                movea.l WS_SOURCES-8(a0,d1.w),a4    ; its first row
                move.l  WS_SOURCES-4(a0,d1.w),d0    ; the loop cell: row RR,
\{tick}_pick:   bmi.w   \{tick}_shaped  ; 0 where it plays once,
                                                    ; -1 for a square and -2
                                                    ; for a source of one row
; the handler's three operands are under one mask, since the timer may
; run: a tick between the target register and the place writes the old
; source's row to the new target, and one between the place and the loop
; cell reads the new place against the cell the old source left
\{tick}_aim:    lea     \tick(pc),a5
                .if     YMXR_BUFFERED
; The buffered player makes the same writes at play, in a window its
; writer opens before it reads the place (buffer.S, PTFX).
                lea     \fx(a0),a3
                move.l  #(((\fx-WS_FX)/FX_SIZE)<<16)|((\{tick}_pz-ymxr_bbase)&$FFFF),d4
                bsr.w   ymxr_etick
                .else
; The three behind level 7, so a tick reads none of them half made, and
; the vector's write with them, so a tick due in the window runs the new
; handler. With the window three writes wide, the ticks of a tune running
; one effect kept their period to 0.31 per cent with it and to 0.31
; without, where the reference player's keep 0.33; the vector's write
; adds 16 cycles to it. The place the row does not reset is read in the
; window too, since a tick between the read and the write steps it (1.9).
; Under YMXR_PCREL the arithmetic that turns a row's address into a
; displacement is in the window as well, a dozen instructions more.
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                move.b  \fx+FX_TARGET(a0),TICK_SEL(a5)
                move.l  a4,d1                   ; the place: the first row,
                btst    #5,d2                   ; or the row the running
                bne.s   \{tick}_put             ; handler is at, modulo R of
                move.b  \fx+FX_SHAPE(a0),d3     ; this source (1.8.4): every
                beq.s   \{tick}_tickat          ; handler that steps a place
                bpl.s   \{tick}_other           ; keeps it at one offset, a
                .if     YMXR_DEFER              ; square in bit 7 of its
                movea.l \vector.w,a3            ; immediate, and a source of
                .else                           ; one row is at row 0. With
                lea     \sq(pc),a3              ; two banks the running one
                .endif                          ; is the one the vector
                tst.b   SQ_VAL(a3)              ; names
                bpl.s   \{tick}_put
                moveq   #1,d3
                bra.s   \{tick}_putm
\{tick}_other:  cmp.b   #1,d3
                beq.s   \{tick}_put
                movea.l \vector.w,a3
                bra.s   \{tick}_same
\{tick}_tickat:
                .if     YMXR_DEFER|YMXR_MAP
                movea.l \vector.w,a3
                .else
                lea     \tick(pc),a3
                .endif
\{tick}_same:
                .if     YMXR_PCREL
                move.w  TICK_PTR(a3),d3         ; the place, a displacement
                ext.l   d3                      ; from the instruction that
                lea     TICK_PTR(a3),a3         ; reads the row
                add.l   a3,d3
                .else
                move.l  TICK_PTR(a3),d3
                .endif
                sub.l   \fx+FX_FIRST(a0),d3     ; its row number
\{tick}_putm:   move.l  DT_ROWS-DT_PAYLOAD(a4),d4   ; R, out of the source's
                cmp.l   d4,d3                       ; DTX1 header
                bcs.s   .inr\~
                bsr.w   ymxr_rem
.inr\~:         add.l   d3,d1
\{tick}_put:
                .if     YMXR_PCREL
                lea     TICK_PTR(a5),a3
                sub.l   a3,d1
                move.w  d1,TICK_PTR(a5)
                move.l  d0,d3                   ; the loop cell, 0 where the
                beq.s   .once\~                 ; source plays once
                sub.l   a3,d3
.once\~:        move.w  d3,TICK_CELL(a5)
                .else
                move.l  d1,TICK_PTR(a5)
                move.l  d0,TICK_CELL(a5)
                .endif
                LOOPHD  TICK_CELL,TICK_ONCEW
                move.l  a5,\vector.w            ; a tick due in the window
                move.w  (sp)+,sr                ; runs the new handler
                .endif
                move.l  a4,\fx+FX_FIRST(a0)
                clr.b   \fx+FX_SHAPE(a0)
; the start placed the source, so the row's place reset is made: a tick
; before the select steps the place on, and the reset below would undo it
                .if     YMXR_BUFFERED&YMXR_DEFER
                clr.w   \fx+FX_BBANK(a0)        ; bank 0 once the start's
                .endif                          ; writes are appended
                bclr    #5,d2
                bra.w   \{tick}_rated

; A start of a source of several columns (SPEC.md 3.1.3), in the routine
; every effect shares: the effect alone is here, since the branch
; above has a byte's displacement and the routine is further off than
; that. The routine aims the vector at the handler its columns pick, and
; returns Z where the source is one row.
\{tick}_widen:  moveq   #(\fx-WS_FX)/FX_SIZE,d4
                bsr.w   ymxr_widestart
                beq.w   \{tick}_one
                .if     YMXR_BUFFERED&YMXR_DEFER
                clr.w   \fx+FX_BBANK(a0)        ; bank 0 once the start's
                .endif                          ; writes are appended
                bclr    #5,d2
                bra.w   \{tick}_rated

; The cell separates the two shapes: -1 two rows alternating, -2 one
; row repeating. Init drops this test where the tune uses one of the two
; and not the other, the branch above going straight to that shape. The
; branch is a word: it reaches the start of a source of one row past the
; square's, which a link can leave out.
\{tick}_shaped: addq.l  #1,d0
\{tick}_wide:   bne.w   \{tick}_one
                ENDPIECE \{eff}_1
; A square: the two rows into the handler's immediate and the difference
; of the two into the one instruction that moves between them. The row the
; immediate is at is the place, and a start that moves no place leaves
; the half it is in, which bit 7 marks.
                EPIECE  square,_3,\fx
\{tick}_square: lea     \sq(pc),a5
                .if     YMXR_BUFFERED
                lea     \fx(a0),a3
                move.l  #(((\fx-WS_FX)/FX_SIZE)<<16)|\vector,d4
                bsr.w   ymxr_esquare
                .else
                move.b  (a4),d3                 ; the first row
                move.b  1(a4),d4                ; the marker
                move.b  d3,d5
                eor.b   d4,d5
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                move.b  \fx+FX_TARGET(a0),SQ_SEL(a5)
                move.b  d5,SQ_MASK(a5)
                btst    #5,d2
                bne.s   .first\~
                .if     YMXR_DEFER|YMXR_MAP
                movea.l \vector.w,a3            ; the running handler: a
                .endif                          ; square at the row of its
                move.b  \fx+FX_SHAPE(a0),d0     ; immediate, a source of one
                beq.s   .tick\~                 ; row at row 0, and every
                bpl.s   .other\~                ; other at its place, whose
                .if     YMXR_DEFER|YMXR_MAP     ; row number modulo 2 is the
                tst.b   SQ_VAL(a3)              ; row of the two (1.8.4).
                .else                           ; With one bank the running
                tst.b   SQ_VAL(a5)              ; square is this one
                .endif
                bmi.s   .marked\~
                bra.s   .first\~
.other\~:       cmp.b   #1,d0
                beq.s   .first\~
                .if     (YMXR_DEFER|YMXR_MAP)=0
                movea.l \vector.w,a3
                .endif
                bra.s   .fromrow\~
.tick\~:
                .if     (YMXR_DEFER|YMXR_MAP)=0
                lea     \tick(pc),a3
                .endif
.fromrow\~:
                .if     YMXR_PCREL
                move.w  TICK_PTR(a3),d0
                ext.l   d0
                add.l   a3,d0
                add.l   #TICK_PTR,d0
                .else
                move.l  TICK_PTR(a3),d0
                .endif
                sub.l   \fx+FX_FIRST(a0),d0
                btst    #0,d0
                bne.s   .marked\~
.first\~:       move.b  d3,SQ_VAL(a5)
                bra.s   .aimed\~
.marked\~:      move.b  d4,SQ_VAL(a5)
.aimed\~:       move.l  a5,\vector.w
                move.w  (sp)+,sr
                .endif
                move.l  a4,\fx+FX_FIRST(a0)
                st      \fx+FX_SHAPE(a0)
                .if     YMXR_MAP
                .if     YMXR_BUFFERED
                move.b  (a4),\fx+FX_LEVEL(a0)   ; row 0's level, for the reset
                moveq   #0,d0                   ; the identity's handler, and
                move.b  \fx+FX_TARGET(a0),d0    ; its register
                move.w  d0,\fx+FX_BLOOK(a0)
                .else
                move.b  d3,\fx+FX_LEVEL(a0)     ; row 0's level, for the reset
                .endif
                .endif
                .if     YMXR_BUFFERED&YMXR_DEFER
                clr.w   \fx+FX_BBANK(a0)        ; bank 0 once the start's
                .endif                          ; writes are appended
                bclr    #5,d2
                bra.w   \{tick}_rated
                EENDPIECE square,_3,\fx

; A source of one row: the row into the handler's immediate. The
; handler moves no place, so a start resets none.
                EPIECE  one,_3,\fx
\{tick}_one:
                .if     YMXR_BUFFERED
                ECALL   ymxr_pone_\eff          ; its writer, the register and
                move.b  \fx+FX_TARGET(a0),(a6)+ ; the row after the call
                move.b  (a4),(a6)+              ; (buffer.S)
                .else
                lea     \one(pc),a5
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                move.b  \fx+FX_TARGET(a0),ONE_SEL(a5)
                move.b  (a4),ONE_VAL(a5)
                move.l  a5,\vector.w
                move.w  (sp)+,sr
                .endif
                move.l  a4,\fx+FX_FIRST(a0)
                move.b  #1,\fx+FX_SHAPE(a0)
                .if     YMXR_BUFFERED&YMXR_MAP
                sf      \fx+FX_BLOOK(a0)        ; the identity's handler
                .endif
                .if     YMXR_BUFFERED&YMXR_DEFER
                clr.w   \fx+FX_BBANK(a0)        ; bank 0 once the start's
                .endif                          ; writes are appended
                bclr    #5,d2
                bra.w   \{tick}_rated
                EENDPIECE one,_3,\fx
                .if     YMXR_MAP
                EPIECE  cut,_1,\fx
; The paths of a tune of version 11 that read the cut column, a piece of
; the effect's cut block (doc/LINKER.md): a link keeps it where a row
; sets the effect's cut column, and keeps the remap's piece after it, into
; which the start at its end falls through.
;
; A row of version 11 that leaves the source column unset (SPEC.md 4.3.2):
; a recut where it sets the cut column, then the remap's test below. The
; player makes the recut first: the recut writes the place and the loop of
; the running handler and a remap its page, and either order leaves the
; handler the same. A timer stopped before the row keeps its running cut,
; its place and its handler; the control byte before the row's reset is in
; d3 (_rmk).
\{tick}_xunset: MREAD   \cx                     ; the cut column
                bpl.w   \{tick}_remapck
                and.b   #$7F,d1
                move.b  d1,\fx+FX_CUT(a0)       ; the kept cut
                .if     YMXR_BUFFERED
; The buffered player reads the select in the record, bits 2 to 0 for
; every timer, and appends the recut to the frame's code (buffer.S,
; ymxr_brecut). Where the record lists the recuts of a followed source,
; the recut joins the list and its writer reads the timer at play, cnt's
; through ymxr_blcnt, or the list is resolved first (#473, decision 18;
; buffer.S, ymxr_bxsel).
                cmp.b   #MARK_RECUTS,\fx+FX_MARK(a0)
                beq.s   .xsel\~
                move.b  \fx+FX_SELECT(a0),d0
                bra.s   .xread\~
.xsel\~:        lea     \fx(a0),a3
                bsr.w   ymxr_bxsel
                tst.b   d0
                bpl.s   .xread\~
                CNTOF   \fx                     ; joined, under cnt
                moveq   #(\fx-WS_FX)/FX_SIZE,d4
                bsr.w   ymxr_blcnt
                bra.w   \{tick}_remapck
.xread\~:
                .else
                move.b  \ctrl.w,d0
                .endif
                tst.b   d2
                bpl.s   .xrun\~
                btst    #6,d2
                beq.s   .xrun\~
                move.b  d3,d0
.xrun\~:
                .if     YMXR_BUFFERED
                and.b   #7,d0
                .else
                and.b   #255-\keep,d0
                .endif
                beq.w   \{tick}_remapck
                lea     \fx(a0),a3             ; the record, and the
                CNTOF   \fx                    ; counted instance of one
                moveq   #(\fx-WS_FX)/FX_SIZE,d4    ; column in bank 0
                .if     YMXR_BUFFERED
                bsr.w   ymxr_brecut
                .else
                bsr.w   ymxr_recut
                .endif
                bra.w   \{tick}_remapck
; A start under a cut 1 to 127: the mapping column, then the counted
; kind of the source's columns, through the identity or the mapping
; (ymxr_kone). The buffered player sends a start under cut 0 here too
; (_xnow), and one through a mapping on to the general lookup kind
; (_look).
\{tick}_xcut:   RREAD   \cm                     ; the mapping column
                bpl.s   .xmap\~
                and.b   #$7F,d1
                move.b  d1,\fx+FX_MAP(a0)
.xmap\~:        lea     \fx(a0),a3             ; the record
                move.b  FX_MAP(a3),FX_RUN(a3)
                .if     YMXR_BUFFERED
                beq.s   .xid\~
                tst.b   FX_CRUN(a3)
                beq.w   \{tick}_look            ; cut 0 through a mapping
.xid\~:
                .endif
                CNTOF   \fx                    ; the counted instance of
                move.w  d3,d1                   ; one column in bank 0
                moveq   #(\fx-WS_FX)/FX_SIZE,d4
                .if     YMXR_BUFFERED
                bsr.w   ymxr_bkone              ; appended (buffer.S)
                .else
                bsr.w   ymxr_kone
                .endif
                .if     YMXR_BUFFERED&YMXR_DEFER
                clr.w   \fx+FX_BBANK(a0)        ; bank 0 once the start's
                .endif                          ; writes are appended
                bclr    #5,d2
                bra.w   \{tick}_rated
                .if     YMXR_DEFER
; A start or a stop in a tune of version 11 that defers a start: a start
; reads the cut column first, so an arming captures the kept cut after
; the row (SPEC.md 4.8); a stop ignores it (4.3.2).
\{tick}_xcheck: beq.w   \{tick}_check
                move.w  d1,d3
                DREAD   \cx                     ; the cut column
                bpl.s   .xk\~
                and.b   #$7F,d1
                move.b  d1,\fx+FX_CUT(a0)
.xk\~:          move.w  d3,d1                   ; the source, other than 0
                bra.w   \{tick}_check
                .endif
; A start in a tune of version 11 (SPEC.md 4.3.2): the cut column read,
; the kept cut replaced where the row sets it, and the kept cut made the
; running cut (4.3 step 3). Under cut 0 the start is the start below, and
; under a cut 1 to 127 the start above (_xcut). d1 is the source number.
\{tick}_xnow:   move.w  d1,d3
                READ    \cx                     ; the cut column
                bpl.s   .xkept\~
                and.b   #$7F,d1
                move.b  d1,\fx+FX_CUT(a0)
.xkept\~:       move.w  d3,d1
                move.b  \fx+FX_CUT(a0),\fx+FX_CRUN(a0)  ; the kept cut runs
                bne.w   \{tick}_xcut
                .if     YMXR_BUFFERED
; Under cut 0 a source of one column that plays once starts in cnt from
; row 0 to row R - 1, as under a cut, where WS_EARLY is clear: its last
; row is then its first marked row, and a recut joins its start's list
; through ymxr_blcnt (buffer.S, ymxr_bkcnt).
                tst.b   WS_EARLY(a0)
                bne.s   .xwhole\~
                move.w  d1,d0
                lsl.w   #3,d0
                tst.l   WS_SOURCES-4(a0,d0.w)   ; 0 where it plays once
                beq.w   \{tick}_xcut
.xwhole\~:
                .endif
                EENDPIECE cut,_1,\fx
                EPIECE  map,_1,\fx
; Start with optional lookup support (SPEC.md 1.10.2). Init redirects
; _now here. A set mapping column replaces kept; an unset column reuses
; it. Identity uses the start above; a transformation uses the shared
; lookup-start routine. d1 is the source number.
\{tick}_mapped: move.w  d1,d3
                READ    \cm                     ; the mapping column
                bpl.s   .kept\~
                and.b   #$7F,d1
                move.b  d1,\fx+FX_MAP(a0)
.kept\~:        move.b  \fx+FX_MAP(a0),\fx+FX_RUN(a0)
                bne.s   \{tick}_look
                sf      \fx+FX_LOK(a0)          ; the identity's handler
                move.w  d3,d1
                bra.w   \{tick}_start
\{tick}_look:   lea     \fx(a0),a3              ; the record, the effect's
                .if     YMXR_BUFFERED&YMXR_DEFER&YMXR_MAP&YMXR_PERF
                lea     \tick(pc),a5            ; instance of the general
                adda.w  #\lk-\tick,a5           ; (past the reach of a
                .else                           ; displacement with the
                lea     \lk(pc),a5              ; monitor in)
                .endif
                move.b  ymxr_htab+(LOOK_KINDS*((\fx-WS_FX)/FX_SIZE))(pc),d5 ; lookup kind, the page byte
                move.w  #\vector,d1             ; of its page 0 and the vector
                moveq   #(\fx-WS_FX)/FX_SIZE,d4
                .if     YMXR_BUFFERED
                move.l  a2,-(sp)                ; the slot, which the routine
                .endif                          ; leaves at the chip
\{tick}_lcall   equ     *                       ; aimed at ymxr_copylook in a
                bsr.w   ymxr_lstart             ; tune that copies from frame
                .if     YMXR_BUFFERED
                movea.l (sp)+,a2
                .endif
                .if     YMXR_BUFFERED&YMXR_DEFER
                clr.w   \fx+FX_BBANK(a0)        ; bank 0 once the start's
                .endif                          ; writes are appended
                bclr    #5,d2
                bra.w   \{tick}_rated
; Remap entry (SPEC.md 1.10.2). Init redirects _unset here for a tune
; using lookups. A set mapping column changes current ticks; an unset
; one continues to rate processing.
\{tick}_remapck:
                MREAD   \cm
\{tick}_mexit:  bpl.w   \{tick}_rate            ; _retune where a row defers
                and.w   #$7F,d1                 ; a start (4.8)
; With the cache in force (FX_LOK) and the timer running, a remap between
; two transformations reads its page in the table of the instance's fill
; kind (FX_LMAP) and writes its page byte. Where the table has 0, the
; fallback page the instance does not read is compared with the new one
; and filled where it differs (ymxr_lfill). A stopped timer and the
; mapping it runs keep the mapping alone. Every other remap is
; ymxr_remap's.
\{tick}_remap:  lea     \fx(a0),a3              ; the record and the effect
                moveq   #(\fx-WS_FX)/FX_SIZE,d4
                .if     YMXR_BUFFERED
; The buffered player reads the select the frames left in the record,
; bits 2 to 0 for every timer (sync.S, SBUSY), the recuts the record
; lists resolved first (buffer.S, ymxr_bres), and with them, where the
; row resets the timer, the select before the reset (_rmk).
                cmp.b   #MARK_RECUTS,FX_MARK(a3)
                bne.s   .rsel\~
                bsr.w   ymxr_brest
.rsel\~:        move.b  FX_SELECT(a3),d0
                .else
                move.b  \ctrl.w,d0              ; the timer's control register
                .endif
                tst.b   FX_LOK(a3)
                beq.s   \{tick}_rslow
                move.b  d1,FX_MAP(a3)           ; the kept mapping
                tst.b   d2                      ; the select bits, as they were
                bmi.s   \{tick}_rreset          ; before the reset where the
                                                ; row resets the timer
                .if     YMXR_BUFFERED
\{tick}_rrun:   and.b   #7,d0
                .else
\{tick}_rrun:   and.b   #255-\keep,d0
                .endif
                beq.s   \{tick}_remapped        ; a stopped timer
                cmp.b   FX_RUN(a3),d1
                beq.s   \{tick}_remapped        ; the mapping it runs
                tst.b   d1
                beq.s   \{tick}_rid            ; to the identity
                move.b  d1,FX_RUN(a3)
                movea.l FX_LMAP(a3),a5          ; its page in the table of the
                move.b  0(a5,d1.w),d0           ; fill kind, 0 outside it
                beq.s   \{tick}_rmiss
\{tick}_rhigh:  add.b   FX_LHIGH(a3),d0         ; its page byte
                .if     YMXR_BUFFERED
; The buffered player appends the write, move.b #page,(page byte).l,
; which the play call makes.
\{tick}_rpage:  move.w  #$13FC,(a6)+
                move.w  d0,(a6)+
                move.l  FX_LBYTE(a3),(a6)+
                .else
                movea.l FX_LBYTE(a3),a5
\{tick}_rpage:  move.b  d0,(a5)                 ; one write, which no tick
                .endif
\{tick}_remapped:                               ; splits
                bra.w   \{tick}_rate
\{tick}_rreset: btst    #6,d2
                beq.s   \{tick}_rrun
                move.b  d3,d0
                bra.s   \{tick}_rrun
                .if     YMXR_BUFFERED
; The slow remap and the move to the identity are stage 2b-2's: the
; routines of the player without the ring, the slot in a2 kept around
; them.
\{tick}_rid:    move.l  a2,-(sp)
                bsr.w   ymxr_rmove              ; past the tests above
                bra.s   \{tick}_rback
\{tick}_rslow:  move.l  a2,-(sp)
                bsr.w   ymxr_remap
\{tick}_rback:  movea.l (sp)+,a2
                bra.w   \{tick}_rate
                .else
\{tick}_rid:    bsr.w   ymxr_rmove              ; past the tests above
                bra.w   \{tick}_rate
\{tick}_rslow:  bsr.w   ymxr_remap
                bra.w   \{tick}_rate
                .endif
; Outside the pages: the fallback page of the bank the instance does not
; read, filled where it has another transformation or fill kind, its
; page 2 times the bank plus the page in the bank.
\{tick}_rmiss:  move.b  d1,FX_LKEY(a3)          ; the transformation and the
                move.w  FX_LKEY(a3),d5          ; fill kind
                .if     YMXR_DEFER
                moveq   #0,d4
                move.b  FX_LBANK(a3),d4
                moveq   #1,d0
                sub.b   FX_USE(a3,d4.w),d0
                move.w  d4,d3
                add.w   d3,d3
                add.w   d0,d3
                .else
                moveq   #1,d0
                sub.b   FX_USE(a3),d0
                move.w  d0,d3
                .endif
                add.w   d3,d3                   ; its two bytes
                cmp.w   FX_PAGE(a3,d3.w),d5
                beq.s   \{tick}_rswitch
                bsr.w   ymxr_lfill
\{tick}_rswitch:
                .if     YMXR_DEFER
                move.b  d0,FX_USE(a3,d4.w)
                .else
                move.b  d0,FX_USE(a3)
                .endif
                move.w  d3,d0
                lsr.w   #1,d0
                add.b   FX_LFB(a3),d0           ; past the effect's pages
                bra.s   \{tick}_rhigh
; Timer reset with lookup support. Init redirects the reset test here.
; Preserve the pre-reset control byte in d3 so remap processing reads
; the timer's state before this row: remap precedes retune (SPEC.md
; 1.10.2). A deferred row delays reset until installation, as at _rck
; below.
\{tick}_rmk:    btst    #6,d2
                beq.w   \{tick}_kept
                .if     YMXR_BUFFERED
; Where the record lists recuts, the reader that needs the select before
; the reset resolves them and writes it into d3 (buffer.S, ymxr_bxsel;
; _remap); a start replaces the list.
                cmp.b   #MARK_RECUTS,\fx+FX_MARK(a0)
                beq.s   .mk\~
                move.b  \fx+FX_SELECT(a0),d3    ; the select in the record
.mk\~:
                .else
                move.b  \ctrl.w,d3
                .endif
                .if     YMXR_DEFER
                btst    #3,d2
                bne.w   \{tick}_kept
                .endif
                bra.w   \{tick}_rstop
                EENDPIECE map,_1,\fx
                .endif
                .if     YMXR_DEFER
                EPIECE  defer,_1,\fx
; A tune whose rows defer a start (SPEC.md 3.3, 4.8) has init aim three
; branches of each effect here: the timer's reset, which a deferred start
; makes at the switch; a start or a stop, with a start pending or one to
; arm; and a row that leaves the source column unset. Every other tune
; runs the branches the assembler wrote, and the frame of a version 7
; tune.
\{tick}_rck:    btst    #6,d2
                beq.w   \{tick}_kept
                btst    #3,d2
                bne.w   \{tick}_kept
                bra.w   \{tick}_rstop
\{tick}_check:  beq.s   \{tick}_drop            ; source 0, the and's Z: a stop
                tst.b   \fx+FX_PENDING(a0)      ; a start pending on the timer:
                bne.s   \{tick}_pending         ; switched, dropped or replaced
\{tick}_go:     tst.b   d2                      ; a deferred start
                bpl.w   \{tick}_now
                btst    #3,d2
                beq.w   \{tick}_now
; on a running timer it is armed, its rate and the handler it aims at
; written into the installer and the running handler hooked, and the row
; leaves the timer as it is; on a stopped timer it is a start at the
; frame. d1 the source.
\{tick}_defer:  move.w  d1,d3
                .if     YMXR_PERF
                move.b  d1,\fx+FX_LOADA(a0)     ; the load's (load.S)
                .endif
                .if     YMXR_MAP
                DREAD   \cm                     ; the mapping column, the
                bpl.s   .amap\~                 ; kept mapping where the row
                and.b   #$7F,d1                 ; sets it: the arming reads
                move.b  d1,\fx+FX_MAP(a0)       ; the kept mapping after the
.amap\~:                                        ; row (1.10.3)
                .endif
                DREAD   \cn                     ; the count column
                moveq   #(\fx-WS_FX)/FX_SIZE,d4
                bsr.w   ymxr_arm
                beq.w   \{tick}_done
                bclr    #3,d2                   ; the timer is stopped: d1 the
                bra.w   \{tick}_now             ; source, started at once
; the record follows a switch the tick has made, a start at the frame
; drops the pending start, and a deferred start replaces it
\{tick}_pending:
                moveq   #(\fx-WS_FX)/FX_SIZE,d4
                moveq   #1,d5                   ; dropped
                tst.b   d2
                bpl.s   .pend\~
                btst    #3,d2
                beq.s   .pend\~
                moveq   #0,d5                   ; replaced: the record settled
.pend\~:        bsr.w   ymxr_pend
                bra.s   \{tick}_go
\{tick}_drop:   tst.b   \fx+FX_PENDING(a0)      ; a stop drops a pending start
                beq.w   \{tick}_stop
                moveq   #(\fx-WS_FX)/FX_SIZE,d4
                moveq   #1,d5
                .if     YMXR_BUFFERED
                bsr.w   ymxr_pstop
                ESTOP   \keep,\ctrl,255-(1<<\bit),\ier+4
                bra.w   \{tick}_stopped
                .else
                bsr.w   ymxr_pend
                bra.w   \{tick}_stop
                .endif
; a row that leaves the source column unset leaves a pending start
; pending, and reads the record a switch has made; the buffered player's
; model reads the row's control byte (buffer.S, ymxr_mprow)
\{tick}_retune: tst.b   \fx+FX_PENDING(a0)
                beq.w   \{tick}_rate
                .if     YMXR_BUFFERED
                lea     \fx(a0),a3
                bsr.w   ymxr_mprow
                .else
                moveq   #(\fx-WS_FX)/FX_SIZE,d4
                moveq   #0,d5
                bsr.w   ymxr_pend
                .endif
                bra.w   \{tick}_rate
                EENDPIECE defer,_1,\fx
                .endif

                PIECE   \{eff}_5
\{tick}_stop:
                .if     YMXR_BUFFERED
                ESTOP   \keep,\ctrl,255-(1<<\bit),\ier+4
; A row of pass 3b, which resolves the list of recuts or a start the
; model has not read first, for the running cut (buffer.S, ymxr_mat).
; The record's select is 0 for the stopped timer (sync.S, SBUSY). A
; reset sets it at _sel, after its stop at _rstop.
                ETSTOP  \fx
\{tick}_stopped:
                clr.b   \fx+FX_SELECT(a0)
                .else
                andi.b  #\keep,\ctrl.w          ; select 0: the timer stops
                move.b  #255-(1<<\bit),(\ier+4).w ; and drops its latched tick
                .endif
; the count and the select of the row: a row without a start resolves a
; start the model has not read first (emits.S, ETAKEK), and a start goes
; on at _rated
\{tick}_rate:
                .if     YMXR_BUFFERED
                ETAKEK  \fx                     ; a row of pass 3b
                .endif
\{tick}_rated:
                .if     YMXR_BUFFERED&YMXR_DEFER
                ENEAR   \fx                     ; a write of the timer or the
                .endif                          ; vector
                READ    \cn
                tst.b   d2
                bpl.s   .live\~
                .if     YMXR_PERF
                btst    #5,d2                   ; the place's reset without a
                beq.s   .loaded\~               ; start: the load's (load.S)
                move.b  \fx+FX_LOADS(a0),\fx+FX_LOADN(a0)
.loaded\~:
                .endif
                btst    #6,d2
                beq.s   .set\~
; the timer's reset: stopped above, the count, then the select. Bit 4
; marks a count column of 0 as the value the MFP counts 256 for (1.9), so
; the kept count is used only where the row sets neither.
                tst.b   d1
                bne.s   .cnt\~
                btst    #4,d2
                bne.s   .cnt\~
                move.b  \fx+FX_COUNT(a0),d1
.cnt\~:
                .if     YMXR_BUFFERED
                EMB     d1,\data
                .else
                move.b  d1,\data.w
                .endif
                move.b  d1,\fx+FX_COUNT(a0)
                bra.s   \{tick}_sel
.live\~:        tst.b   d1
                .if     YMXR_BUFFERED
                beq.w   \{tick}_done
                ECOUNT  \fx
                EMB     d1,\data
                .else
                beq.w   \{tick}_done
                move.b  d1,\data.w            ; the count, the timer running on
                .endif
                move.b  d1,\fx+FX_COUNT(a0)
                bra.w   \{tick}_done
.set\~:
                .if     YMXR_BUFFERED&YMXR_DEFER
                sf      \fx+FX_AOK(a0)          ; a select written alone
                .endif
                tst.b   d1
                bne.s   .put\~
                btst    #4,d2                 ; a count of 0, marked a value
                beq.s   \{tick}_sel
.put\~:
                .if     YMXR_BUFFERED
; A count of a row of pass 3b, which ymxr_mnew reads where FX_MARK is
; MARK_ROW; ymxr_mat writes FX_ROWF before it makes a row MARK_ROW, so the
; bit is set without a test (buffer.S).
                bset    #4,\fx+FX_ROWF(a0)
                EMB     d1,\data
                .else
                move.b  d1,\data.w
                .endif
                move.b  d1,\fx+FX_COUNT(a0)
; The select, from bits 2 to 0 of the control column. In a tune that syncs
; a voice init writes a bsr.w and a bne.s to _done over these two
; instructions (sync.S, ymxr_ssel): where the write below starts a stopped
; timer that runs the effect's handler of a target of a sync, the routine
; performs steps 5 to 7, the write, the place's reset and the sync at a
; start (SPEC.md 4.3 step 7).
\{tick}_sel:    move.b  d2,d1
                and.b   #7,d1
                .if     YMXR_BUFFERED&YMXR_MAP
; Where the record lists recuts, the select joins the list as a restart
; (buffer.S, ymxr_bxrun). A start the model has not read, FX_XN XN_START,
; stays as it is: the select of the start's row is the start's, and a row
; without a start resolved it at _rate (ETAKEK).
                cmp.b   #MARK_RECUTS,\fx+FX_MARK(a0)
                bne.s   .sl\~
                tst.b   \fx+FX_XN(a0)
                bmi.s   .sl\~
                lea     \fx(a0),a3
                bsr.w   ymxr_bxrun
.sl\~:
                .endif
                move.b  d1,\fx+FX_SELECT(a0)
                .if     \shift
                lsl.b   #\shift,d1
                .endif
; the control register needs one write: a select written to a running
; timer neither stops nor reloads the running count (SPEC.md 1.9), and
; select 0 in front of the new select stops the timer and costs it the
; prescaler's partial count. Timer A's and Timer B's control register is
; the timer's alone, so one move writes it and no interrupt can fall
; inside an instruction; Timers C and D share theirs, and only there
; does the read, the mask and the or run at level 7.
                .if     YMXR_BUFFERED
; The buffered player reads the shared register at play (buffer.S,
; ymxr_pcdd and ymxr_pcdc).
                .if     \shared
                .if     (\ctrl)<>$FFFFFA1D
                .error  "the shared control register is apart from ymxr_pcdd's"
                .endif
                .if     \keep=$F0
                ECALL   ymxr_pcdd
                .else
                ECALL   ymxr_pcdc
                .endif
                move.w  d1,(a6)+
                .else
                EMB     d1,\ctrl
                .endif
                .else
; The data register read just before the write. On the MC68901 a read
; leaves the timer as it is and costs its cycles alone. Hatari restarts
; a select of another mode on a running timer from the count it kept at
; the last start, timeout, stop or read, so the read makes the restart
; come from the live count, as on the chip.
                .if     \shared
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                move.b  \ctrl.w,d0
                and.b   #\keep,d0
                or.b    d1,d0
                tst.b   \data.w
                move.b  d0,\ctrl.w
                move.w  (sp)+,sr
                .else
                tst.b   \data.w
                move.b  d1,\ctrl.w
                .endif
                .endif
                btst    #5,d2                 ; the place's reset, on the
                beq.s   \{tick}_done                ; handler the effect runs
                tst.b   \fx+FX_SHAPE(a0)
                beq.s   \{tick}_place
\{tick}_reset:  bpl.s   \{tick}_done    ; a source of one row is at
                .if     YMXR_BUFFERED           ; row 0 and moves no place;
                lea     \sq(pc),a5              ; with two banks the square
                .if     YMXR_DEFER              ; is in the model's bank in
                adda.w  \fx+FX_BBANK(a0),a5     ; the buffered player, and
                .endif                          ; otherwise the one the
                .else                           ; vector names
                .if     YMXR_DEFER
                movea.l \vector.w,a5
                .else
                lea     \sq(pc),a5
                .endif
                .endif
                .if     YMXR_BUFFERED
                move.w  #$13FC,(a6)+            ; move.b #row 0,(SQ_VAL).l
                .if     YMXR_MAP
                move.b  \fx+FX_LEVEL(a0),d0     ; row 0's level
                .else
                movea.l \fx+FX_FIRST(a0),a3
                move.b  (a3),d0
                .endif
                move.w  d0,(a6)+
                pea     SQ_VAL(a5)
                move.l  (sp)+,(a6)+
                .else
                .if     YMXR_MAP
                move.b  \fx+FX_LEVEL(a0),SQ_VAL(a5) ; row 0's level, one
                .else                           ; write, which no tick splits
                movea.l \fx+FX_FIRST(a0),a3
                move.b  (a3),SQ_VAL(a5)
                .endif
                .endif
                bra.s   \{tick}_done
; The place's reset on a handler of several columns, in the routine every
; effect shares: the effect alone is here, since the branch that
; reaches it has a byte's displacement and the routine is further off.
\{tick}_wrow:   moveq   #(\fx-WS_FX)/FX_SIZE,d3
\{tick}_wcall:  bsr.w   ymxr_widereset          ; ymxr_syncreset in a tune
                bra.s   \{tick}_done            ; that syncs a voice
                .if     YMXR_MAP
; The place's reset in a tune that cuts a source, through the running
; cut (ymxr_xreset, and in the buffered player ymxr_bxreset).
\{tick}_xrow:   lea     \fx(a0),a3             ; the record
                moveq   #(\fx-WS_FX)/FX_SIZE,d3
                .if     YMXR_BUFFERED
\{tick}_xcall:  bsr.w   ymxr_bxreset            ; ymxr_syncxreset in a tune
                .else
\{tick}_xcall:  bsr.w   ymxr_xreset             ; ymxr_syncxreset in a tune
                .endif
                bra.s   \{tick}_done            ; that syncs a voice
                .endif

\{tick}_place:
                .if     YMXR_BUFFERED&YMXR_MAP
                lea     \fx(a0),a3              ; the running handler, out of
                moveq   #(\fx-WS_FX)/FX_SIZE,d5 ; the model (buffer.S,
                bsr.w   ymxr_brun               ; ymxr_brun)
                .else
                .if     YMXR_BUFFERED
                lea     \tick(pc),a5            ; in the bank of the model
                .if     YMXR_DEFER
                adda.w  \fx+FX_BBANK(a0),a5
                .endif
                .else
                .if     YMXR_DEFER|YMXR_MAP
                movea.l \vector.w,a5
                .else
                lea     \tick(pc),a5
                .endif
                .endif
                .endif
                .if     YMXR_BUFFERED
                move.l  \fx+FX_FIRST(a0),d1     ; one write, which no tick
                lea     TICK_PTR(a5),a3         ; splits
                .if     YMXR_PCREL
                sub.l   a3,d1
                move.w  #$33FC,(a6)+            ; move.w #place,(TICK_PTR).l
                move.w  d1,(a6)+
                .else
                move.w  #$23FC,(a6)+            ; move.l #place,(TICK_PTR).l
                move.l  d1,(a6)+
                .endif
                move.l  a3,(a6)+
                .else
                .if     YMXR_PCREL
                move.l  \fx+FX_FIRST(a0),d1
                lea     TICK_PTR(a5),a3
                sub.l   a3,d1
                move.w  d1,TICK_PTR(a5)
                .else
                move.l  \fx+FX_FIRST(a0),TICK_PTR(a5)
                .endif
                .endif
\{tick}_done:
                .endm
