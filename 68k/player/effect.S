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
                HLEA    ymxr_cnt0,a5
                .endif
                .if     (\fx-WS_FX)/FX_SIZE=1
                HLEA    ymxr_cnt1,a5
                .endif
                .if     (\fx-WS_FX)/FX_SIZE=2
                HLEA    ymxr_cnt2,a5
                .endif
                .if     (\fx-WS_FX)/FX_SIZE=3
                HLEA    ymxr_cnt3,a5
                .endif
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
                PUTBA   d1,\data              ; the count, the timer running on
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
\{tick}_rstop:  STOPB   \keep,\ctrl            ; source, and the tick latched
                PUTBA   #255-(1<<\bit),(\ier+4) ; before the stop is dropped
                .if     YMXR_BUFFERED&YMXR_MAP&(1-YMXR_DEFER)
                clr.b   WS_RUNS+((\fx-WS_FX)/FX_SIZE)(a0)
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
                .if     YMXR_BUFFERED&YMXR_MAP&(1-YMXR_DEFER)
                move.b  \fx+FX_TARGET(a0),WS_RTGT+((\fx-WS_FX)/FX_SIZE)(a0)
                .endif                          ; the start's target, which
                                                ; a remap in the advance reads
                .if     YMXR_BUFFERED&(1-YMXR_DEFER)
; Each start clears the effect's bits of WS_SYNCED, and the start of a
; sync sets them again (sync.S, ymxr_syncwide).
                and.b   #$FF-($11<<((\fx-WS_FX)/FX_SIZE)),WS_SYNCED(a0)
                .endif
; a start: the source as init resolved it, the handler aimed at its rows
\{tick}_now:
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
\{tick}_aim:    HLEA    \tick,a5
; The three behind level 7, so a tick reads none of them half made, and
; the vector's write with them, so a tick due in the window runs the new
; handler. With the window three writes wide, the ticks of a tune running
; one effect kept their period to 0.31 per cent with it and to 0.31
; without, where the reference player's keep 0.33; the vector's write
; adds 16 cycles to it. The place the row does not reset is read in the
; window too, since a tick between the read and the write steps it (1.9).
; Under YMXR_PCREL the arithmetic that turns a row's address into a
; displacement is in the window as well, a dozen instructions more.
                .if     YMXR_BUFFERED
                btst    #0,ymxr_direct(pc)      ; the advance: one command
                beq.w   \{tick}_aimq
YMXR_DSITE      set     1                       ; a frame the play call runs
                .endif
                LOCK
                PUTB    \fx+FX_TARGET(a0),TICK_SEL(a5)
                move.l  a4,d1                   ; the place: the first row,
                btst    #5,d2                   ; or the row the running
                .if     YMXR_BUFFERED
                bne.w   \{tick}_put
                .else
                bne.s   \{tick}_put             ; handler is at, modulo R of
                .endif
                .if     YMXR_BUFFERED
; In a buffered player the advance knows the running handler by its
; shape, and the play call reads its place (C_ROW): the advance aims at
; row 0, and the place's command adds the row the play call read.
                move.b  \fx+FX_SHAPE(a0),d3
                cmp.b   #1,d3
                beq.w   \{tick}_put
                .if     YMXR_DEFER|YMXR_MAP
                movea.w #\vector,a3             ; the running handler, as
                .else                           ; the path below reads it
                HLEA    \tick,a3
                tst.b   d3
                beq.s   .h\~
                HLEA    \sq,a3
                bmi.s   .h\~
                movea.w #\vector,a3
                .endif
.h\~:           ROWQ    a3,d3,\fx+FX_FIRST(a0),DT_ROWS-DT_PAYLOAD(a4)
                bra.w   \{tick}_put
                .endif
                move.b  \fx+FX_SHAPE(a0),d3     ; this source (1.8.4): every
                beq.s   \{tick}_tickat          ; handler that steps a place
                bpl.s   \{tick}_other           ; keeps it at one offset, a
                .if     YMXR_DEFER              ; square in bit 7 of its
                movea.l \vector.w,a3            ; immediate, and a source of
                .else                           ; one row is at row 0. With
                HLEA    \sq,a3                  ; two banks the running one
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
                HLEA    \tick,a3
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
                PUTPW   d1,TICK_PTR(a5)
                move.l  d0,d3                   ; the loop cell, 0 where the
                beq.s   .once\~                 ; source plays once
                sub.l   a3,d3
.once\~:        PUTW    d3,TICK_CELL(a5)
                .else
                PUTPL   d1,TICK_PTR(a5)
                PUTL    d0,TICK_CELL(a5)
                .endif
                LOOPHD  TICK_CELL,TICK_ONCEW
                PUTL    a5,\vector.w            ; a tick due in the window
                UNLOCK                          ; runs the new handler
                .if     YMXR_BUFFERED
YMXR_DSITE      set     0
                .endif
\{tick}_placed: move.l  a4,\fx+FX_FIRST(a0)
                clr.b   \fx+FX_SHAPE(a0)
; the start placed the source, so the row's place reset is made: a tick
; before the select steps the place on, and the reset below would undo it
                bclr    #5,d2
                bra.w   \{tick}_rate
                .if     YMXR_BUFFERED
; In the advance the start is one command, which the play call executes
; behind level 7 (C_TICK): the handler, the vector, the target register;
; the running handler as C_ROW reads it, its shape, the place at row 0 of
; its source and R, or 0 for row 0; the place and the loop cell of row 0;
; and the loop word.
\{tick}_aimq:   move.w  #C_TICK,(a6)+
                move.l  a5,(a6)+
                move.w  #\vector,(a6)+
                move.b  \fx+FX_TARGET(a0),(a6)
                addq.l  #2,a6
                btst    #5,d2
                bne.s   .q0\~
                move.b  \fx+FX_SHAPE(a0),d3
                cmp.b   #1,d3
                beq.s   .q0\~
                .if     YMXR_DEFER|YMXR_MAP
                movea.w #\vector,a3             ; the handler the vector names
                .else                           ; at play
                HLEA    \tick,a3
                tst.b   d3
                beq.s   .qh\~
                HLEA    \sq,a3
                bmi.s   .qh\~
                movea.w #\vector,a3
                .endif
.qh\~:          move.l  a3,(a6)+
                move.b  d3,(a6)
                addq.l  #2,a6
                move.l  \fx+FX_FIRST(a0),(a6)+
                move.l  DT_ROWS-DT_PAYLOAD(a4),(a6)+
                bra.s   .qp\~
.q0\~:          clr.l   (a6)+                   ; row 0
                lea     10(a6),a6
.qp\~:          move.l  a4,d1
                .if     YMXR_PCREL
                lea     TICK_PTR(a5),a3
                sub.l   a3,d1
                move.w  d1,(a6)+
                move.l  d0,d3
                beq.s   .qo\~
                sub.l   a3,d3
.qo\~:          move.w  d3,(a6)+
                .else
                move.l  d1,(a6)+
                move.l  d0,(a6)+
                .endif
                bne.s   .ql\~                   ; 0: the source plays once
                move.w  #TICK_ONCEW,(a6)+
                bra.w   \{tick}_placed
.ql\~:          move.w  #LOOPW,(a6)+
                bra.w   \{tick}_placed
                .endif

; A start of a source of several columns (SPEC.md 3.1.3), in the routine
; every effect shares: the effect alone is here, since the branch
; above has a byte's displacement and the routine is further off than
; that. The routine aims the vector at the handler its columns pick, and
; returns Z where the source is one row.
\{tick}_widen:  moveq   #(\fx-WS_FX)/FX_SIZE,d4
                bsr.w   ymxr_widestart
                beq.w   \{tick}_one
                bclr    #5,d2
                bra.w   \{tick}_rate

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
\{tick}_square: HLEA    \sq,a5
                move.b  (a4),d3                 ; the first row
                move.b  1(a4),d4                ; the marker
                move.b  d3,d5
                eor.b   d4,d5
                .if     YMXR_BUFFERED
                btst    #0,ymxr_direct(pc)      ; the advance: one command
                beq.w   \{tick}_sqq
YMXR_DSITE      set     1                       ; a frame the play call runs
                .endif
                LOCK
                PUTB    \fx+FX_TARGET(a0),SQ_SEL(a5)
                PUTB    d5,SQ_MASK(a5)
                btst    #5,d2
                .if     YMXR_BUFFERED
; In a buffered player the play call reads the half or the place the
; running handler is at (C_ROW) and writes the row of its parity
; (C_PICK).
                bne.w   .first\~
                move.b  \fx+FX_SHAPE(a0),d0
                cmp.b   #1,d0
                beq.w   .first\~
                .if     YMXR_DEFER|YMXR_MAP
                movea.w #\vector,a3
                .else
                HLEA    \tick,a3
                tst.b   d0
                beq.s   .h\~
                movea.l a5,a3                   ; this square
                bmi.s   .h\~
                movea.w #\vector,a3
                .endif
.h\~:           ROWQ    a3,d0,\fx+FX_FIRST(a0),#0
                PICKQ   d3,d4,SQ_VAL(a5)
                bra.w   .aimed\~
                .else
                bne.s   .first\~
                .endif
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
                HLEA    \tick,a3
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
.first\~:       PUTB    d3,SQ_VAL(a5)
                bra.s   .aimed\~
.marked\~:      PUTB    d4,SQ_VAL(a5)
.aimed\~:       PUTL    a5,\vector.w
                UNLOCK
                .if     YMXR_BUFFERED
YMXR_DSITE      set     0
                .endif
\{tick}_sqset:  move.l  a4,\fx+FX_FIRST(a0)
                st      \fx+FX_SHAPE(a0)
                .if     YMXR_MAP
                move.b  d3,\fx+FX_LEVEL(a0)     ; row 0's level, for the reset
                .endif
                bclr    #5,d2
                bra.w   \{tick}_rate
                .if     YMXR_BUFFERED
; In the advance the start is one command (C_SQUARE): the square, the
; vector, the target register, the mask, the two rows; the running
; handler as C_ROW reads it, its shape and the place at row 0 of its
; source, or 0 for the first row.
\{tick}_sqq:    move.w  #C_SQUARE,(a6)+
                move.l  a5,(a6)+
                move.w  #\vector,(a6)+
                move.b  \fx+FX_TARGET(a0),(a6)+
                move.b  d5,(a6)+
                move.b  d3,(a6)+
                move.b  d4,(a6)+
                btst    #5,d2
                bne.s   .s0\~
                move.b  \fx+FX_SHAPE(a0),d0
                cmp.b   #1,d0
                beq.s   .s0\~
                .if     YMXR_DEFER|YMXR_MAP
                movea.w #\vector,a3
                .else
                HLEA    \tick,a3
                tst.b   d0
                beq.s   .sh\~
                movea.l a5,a3                   ; this square
                bmi.s   .sh\~
                movea.w #\vector,a3
                .endif
.sh\~:          move.l  a3,(a6)+
                move.b  d0,(a6)
                addq.l  #2,a6
                move.l  \fx+FX_FIRST(a0),(a6)+
                bra.w   \{tick}_sqset
.s0\~:          clr.l   (a6)+                   ; the first row
                addq.l  #6,a6
                bra.w   \{tick}_sqset
                .endif
                EENDPIECE square,_3,\fx

; A source of one row: the row into the handler's immediate. The
; handler moves no place, so a start resets none.
                EPIECE  one,_3,\fx
\{tick}_one:    HLEA    \one,a5
                .if     YMXR_BUFFERED
                btst    #0,ymxr_direct(pc)      ; the advance: one command
                beq.s   .oq\~                   ; (C_ONE)
YMXR_DSITE      set     1                       ; a frame the play call runs
                .endif
                LOCK
                PUTB    \fx+FX_TARGET(a0),ONE_SEL(a5)
                PUTB    (a4),ONE_VAL(a5)
                PUTL    a5,\vector.w
                UNLOCK
                .if     YMXR_BUFFERED
YMXR_DSITE      set     0
                bra.s   .os\~
.oq\~:          move.w  #C_ONE,(a6)+
                move.l  a5,(a6)+
                move.w  #\vector,(a6)+
                move.b  \fx+FX_TARGET(a0),(a6)+
                move.b  (a4),(a6)+
.os\~:
                .endif
                move.l  a4,\fx+FX_FIRST(a0)
                move.b  #1,\fx+FX_SHAPE(a0)
                bclr    #5,d2
                bra.w   \{tick}_rate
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
                move.b  \ctrl.w,d0
                .if     YMXR_BUFFERED&(1-YMXR_DEFER)
                btst    #0,ymxr_direct(pc)      ; in the advance, the select
                bne.s   .xd\~                   ; bits the frames wrote
                move.b  WS_RUNS+((\fx-WS_FX)/FX_SIZE)(a0),d0
.xd\~:
                .endif
                tst.b   d2
                bpl.s   .xrun\~
                btst    #6,d2
                beq.s   .xrun\~
                move.b  d3,d0
.xrun\~:        and.b   #255-\keep,d0
                beq.w   \{tick}_remapck
                lea     \fx(a0),a3             ; the record, and the
                CNTOF   \fx                    ; counted instance of one
                moveq   #(\fx-WS_FX)/FX_SIZE,d4    ; column in bank 0
                .if     YMXR_BUFFERED&(1-YMXR_DEFER)
                move.l  #(((\ctrl)&$FFFF)<<16)|(255-\keep),d0
                bsr     ymxr_gopen              ; a source that plays once
                .endif
                bsr.w   ymxr_recut
                .if     YMXR_BUFFERED&(1-YMXR_DEFER)
                bsr     ymxr_gclose
                .endif
                bra.w   \{tick}_remapck
; A start under a cut 1 to 127: the mapping column, then the counted
; kind of the source's columns, through the identity or the mapping
; (ymxr_kone).
\{tick}_xcut:   RREAD   \cm                     ; the mapping column
                bpl.s   .xmap\~
                and.b   #$7F,d1
                move.b  d1,\fx+FX_MAP(a0)
.xmap\~:        lea     \fx(a0),a3             ; the record
                move.b  FX_MAP(a3),FX_RUN(a3)
                CNTOF   \fx                    ; the counted instance of
                move.w  d3,d1                   ; one column in bank 0
                moveq   #(\fx-WS_FX)/FX_SIZE,d4
                bsr.w   ymxr_kone
                bclr    #5,d2
                bra.w   \{tick}_rate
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
                HLEA    \lk,a5                  ; instance of the general
                move.b  ymxr_htab+(LOOK_KINDS*((\fx-WS_FX)/FX_SIZE))(pc),d5 ; lookup kind, the page byte
                move.w  #\vector,d1             ; of its page 0 and the vector
                moveq   #(\fx-WS_FX)/FX_SIZE,d4
\{tick}_lcall   equ     *                       ; aimed at ymxr_copylook in a
                bsr.w   ymxr_lstart             ; tune that copies from frame
                bclr    #5,d2
                bra.w   \{tick}_rate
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
                .if     YMXR_BUFFERED&(1-YMXR_DEFER)
                move.l  #(((\ctrl)&$FFFF)<<16)|(255-\keep),d0
                bsr     ymxr_gopen              ; a source that plays once
                .endif
                move.b  \ctrl.w,d0              ; the timer's control register
                .if     YMXR_BUFFERED&(1-YMXR_DEFER)
                btst    #0,ymxr_direct(pc)      ; in the advance, the select
                bne.s   .md\~                   ; bits the frames wrote
                move.b  WS_RUNS+((\fx-WS_FX)/FX_SIZE)(a0),d0
.md\~:
                .endif
                tst.b   FX_LOK(a3)
                beq.s   \{tick}_rslow
                move.b  d1,FX_MAP(a3)           ; the kept mapping
                tst.b   d2                      ; the select bits, as they were
                bmi.s   \{tick}_rreset          ; before the reset where the
                                                ; row resets the timer
\{tick}_rrun:   and.b   #255-\keep,d0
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
                movea.l FX_LBYTE(a3),a5
                .if     YMXR_BUFFERED&(1-YMXR_DEFER)
\{tick}_rpage:  PUTB    d0,(a5)                 ; one write, which no tick
                .else                           ; splits
\{tick}_rpage:  move.b  d0,(a5)
                .endif
\{tick}_remapped:
                .if     YMXR_BUFFERED&(1-YMXR_DEFER)
                bsr     ymxr_gclose
                .endif
                bra.w   \{tick}_rate
\{tick}_rreset: btst    #6,d2
                beq.s   \{tick}_rrun
                move.b  d3,d0
                bra.s   \{tick}_rrun
                .if     YMXR_BUFFERED&(1-YMXR_DEFER)
\{tick}_rid:    bsr.w   ymxr_rmove              ; past the tests above
                bra.w   \{tick}_remapped        ; and the guard's close
\{tick}_rslow:  bsr.w   ymxr_remap
                bra.w   \{tick}_remapped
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
                move.b  \ctrl.w,d3
                .if     YMXR_BUFFERED&(1-YMXR_DEFER)
                btst    #0,ymxr_direct(pc)      ; in the advance, the select
                bne.s   .rd\~                   ; bits the frames wrote
                move.b  WS_RUNS+((\fx-WS_FX)/FX_SIZE)(a0),d3
                move.l  #(((\ctrl)&$FFFF)<<16)|((\fx-WS_FX)/FX_SIZE),-(sp)
                bsr     ymxr_gsave              ; a source that plays once
                addq.l  #4,sp
.rd\~:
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
                bsr.w   ymxr_pend
                bra.w   \{tick}_stop
; a row that leaves the source column unset leaves a pending start
; pending, and reads the record a switch has made
\{tick}_retune: tst.b   \fx+FX_PENDING(a0)
                beq.w   \{tick}_rate
                moveq   #(\fx-WS_FX)/FX_SIZE,d4
                moveq   #0,d5
                bsr.w   ymxr_pend
                bra.w   \{tick}_rate
                EENDPIECE defer,_1,\fx
                .endif

                PIECE   \{eff}_5
\{tick}_stop:   STOPB   \keep,\ctrl            ; select 0: the timer stops
                PUTBA   #255-(1<<\bit),(\ier+4) ; and drops its latched tick
                .if     YMXR_BUFFERED&YMXR_MAP&(1-YMXR_DEFER)
                clr.b   WS_RUNS+((\fx-WS_FX)/FX_SIZE)(a0)
                .endif
\{tick}_rate:   READ    \cn
                tst.b   d2
                bpl.s   .live\~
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
.cnt\~:         PUTBA   d1,\data
                move.b  d1,\fx+FX_COUNT(a0)
                bra.s   \{tick}_sel
.live\~:        tst.b   d1
                .if     YMXR_BUFFERED
                beq.w   \{tick}_done
                .else
                beq.s   \{tick}_done
                .endif
                PUTBA   d1,\data            ; the count, the timer running on
                move.b  d1,\fx+FX_COUNT(a0)
                BRS     ra,\{tick}_done
.set\~:         tst.b   d1
                bne.s   .put\~
                btst    #4,d2                 ; a count of 0, marked a value
                beq.s   \{tick}_sel
.put\~:         PUTBA   d1,\data
                move.b  d1,\fx+FX_COUNT(a0)
; The select, from bits 2 to 0 of the control column. In a tune that syncs
; a voice init writes a bsr.w and a bne.s to _done over these two
; instructions (sync.S, ymxr_ssel): where the write below starts a stopped
; timer that runs the effect's handler of a target of a sync, the routine
; performs steps 5 to 7, the write, the place's reset and the sync at a
; start (SPEC.md 4.3 step 7).
\{tick}_sel:    move.b  d2,d1
                and.b   #7,d1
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
                .if     \shared
                .if     YMXR_BUFFERED
                SELQ    \keep,d1,\ctrl.w        ; the read, the mask and the or
                .else                           ; at play, at level 7
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                move.b  \ctrl.w,d0
                and.b   #\keep,d0
                or.b    d1,d0
                move.b  d0,\ctrl.w
                move.w  (sp)+,sr
                .endif
                .else
                PUTBA   d1,\ctrl
                .endif
                .if     YMXR_BUFFERED&YMXR_MAP&(1-YMXR_DEFER)
                move.b  d1,WS_RUNS+((\fx-WS_FX)/FX_SIZE)(a0) ; the select bits, which
                .endif                          ; the advance reads
                btst    #5,d2                 ; the place's reset, on the
                BRS     eq,\{tick}_done             ; handler the effect runs
                .if     YMXR_BUFFERED&YMXR_MAP&(1-YMXR_DEFER)
                btst    #(\fx-WS_FX)/FX_SIZE,WS_GWAIT(a0)
                bne.w   \{tick}_twin            ; a guard in the frame
\{tick}_preset:
                .endif
                tst.b   \fx+FX_SHAPE(a0)
                beq.s   \{tick}_place
\{tick}_reset:  bpl.s   \{tick}_done    ; a source of one row is at
                .if     YMXR_DEFER              ; row 0 and moves no place;
                movea.l \vector.w,a5            ; with two banks the square
                .else                           ; is the one the vector
                HLEA    \sq,a5                  ; names
                .endif
                .if     YMXR_MAP
                .if     YMXR_BUFFERED&(1-YMXR_DEFER)
                PUTB    \fx+FX_LEVEL(a0),SQ_VAL(a5) ; row 0's level
                .else
                move.b  \fx+FX_LEVEL(a0),SQ_VAL(a5) ; row 0's level, one
                .endif                          ; write, which no tick splits
                .else
                movea.l \fx+FX_FIRST(a0),a3
                PUTB    (a3),SQ_VAL(a5)
                .endif
\{tick}_near:   bra.s   \{tick}_done
; The place's reset on a handler of several columns, in the routine every
; effect shares: the effect alone is here, since the branch that
; reaches it has a byte's displacement and the routine is further off.
\{tick}_wrow:   moveq   #(\fx-WS_FX)/FX_SIZE,d3
\{tick}_wcall:  bsr.w   ymxr_widereset          ; ymxr_syncreset in a tune
                bra.s   \{tick}_done            ; that syncs a voice
                .if     YMXR_MAP
; The place's reset in a tune that cuts a source, through the running
; cut (ymxr_xreset).
\{tick}_xrow:   lea     \fx(a0),a3             ; the record
                moveq   #(\fx-WS_FX)/FX_SIZE,d3
\{tick}_xcall:  bsr.w   ymxr_xreset             ; ymxr_syncxreset in a tune
                bra.s   \{tick}_done            ; that syncs a voice
                .endif

\{tick}_place:
                .if     YMXR_MAP&YMXR_BUFFERED&(1-YMXR_DEFER)
; In a buffered player the running handler is the identity's, or the
; general lookup instance where the source runs through a mapping: the
; vector is written at play.
                HLEA    \tick,a5
                tst.b   \fx+FX_RUN(a0)
                beq.s   .pl\~
                HLEA    \lk,a5
.pl\~:
                .else
                .if     YMXR_DEFER|YMXR_MAP
                movea.l \vector.w,a5
                .else
                lea     \tick(pc),a5
                .endif
                .endif
                .if     YMXR_PCREL
                move.l  \fx+FX_FIRST(a0),d1
                lea     TICK_PTR(a5),a3
                sub.l   a3,d1
                PUTW    d1,TICK_PTR(a5)
                .else
                PUTL    \fx+FX_FIRST(a0),TICK_PTR(a5)
                .endif
\{tick}_done:
                .if     YMXR_BUFFERED&YMXR_MAP&(1-YMXR_DEFER)
; Where a guard of the effect is in the frame, the place's reset runs
; twice: behind a guard that runs it where the effect's guard skipped,
; with the record before the guard, then behind one that runs it where
; the guard ran (ymxr_twin).
                tst.b   WS_TWIN(a0)
                beq.s   \{tick}_out
                bsr     ymxr_twin
                bne.w   \{tick}_preset
                bra.s   \{tick}_out
\{tick}_twin:   moveq   #(\fx-WS_FX)/FX_SIZE,d4
                bsr     ymxr_twin
                bra.w   \{tick}_preset
\{tick}_out:
                .endif
                .endm
