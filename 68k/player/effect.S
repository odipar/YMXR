; effect.S - EFFECT, which does the work of one frame for the columns of
; one effect (SPEC.md 1.8.1). play.S expands it once for each effect.

; Begins a piece: a part of the frame code of an effect that only some
; songs run. The piece is \{kind}<e>\n for effect e, whose record is at
; \fx. \n is the number of the piece with an underscore before it, such
; as _3 (doc/LINKER.md).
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

; Before a start of another kind over a member of an array: stores the first
; row of the running member in the record, where that start reads it. A start
; within a class does not store it.
                .macro  SETTLE  fx,vector
                .if     YMXR_ARRAYS
                cmp.b   #SHAPE_MOVED,\fx+FX_SHAPE(a0)
                blt.s   .none\~
                lea     \fx(a0),a3
                move.l  a2,-(sp)
                movea.l \vector.w,a2
                bsr.w   ymxr_settle
                movea.l (sp)+,a2
.none\~:
                .endif
                .endm

; Masks the timer of one effect while the frame changes what its ticks
; read. The ticks of the other timers go on. The MFP still latches a
; timeout of the masked timer, so that tick comes once its mask bit is
; set again.
;
; MASK clears the mask bit. bit is a data register with that bit as a
; word, imr the operand of IMRA or IMRB, and old a data register for the
; level. If the bit was 0 already, bit is 0 afterwards, so that a timer
; which the host has masked stays masked. The level is 7 for this only,
; so that the 68000 does not begin an interrupt that the MFP then drops
; (a spurious one, SPEC.md 2.3.4).
;
; UNMASK sets the bit again. UNMASKP first pops the address of the mask
; register and the bit, two words. The rig leaves the writes at the two
; labels out of its comparisons.
                .macro  MASK    bit,imr,old
                move.w  sr,\old
                move.w  #$2700,sr
                and.b   \imr,\bit
ymxr_mask\~     equ     *
                eor.b   \bit,\imr
                move.w  \old,sr
                .endm
                .macro  UNMASK  bit,imr
ymxr_unmask\~   equ     *
                or.b    \bit,\imr
                .endm
                .macro  UNMASKP bit,imr
                movea.w (sp)+,\imr
                move.w  (sp)+,\bit
                UNMASK  \bit,(\imr)
                .endm
; MASKOF reads both operands of MASK from the table by vector (tables.S,
; ymxr_masks), for code that all effects share. vector is a data register
; with the address of the vector as a word.
                .macro  MASKOF  vector,bit,imr
                lea     ymxr_masks-$110(pc),\imr
                movem.w (\imr,\vector.w),\bit/\imr
                .endm
; IMROF reads the mask register only, for an UNMASK.
                .macro  IMROF   vector,imr
                lea     ymxr_masks-$110+2(pc),\imr
                movea.w (\imr,\vector.w),\imr
                .endm

; Loads a5 with the counted instance for one column of the effect with
; its record at fx, in bank 0. The offset of the record selects the
; instance, since EFFECT already has the twenty arguments that rmac
; allows.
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

; Updates the record at rec after the installer has made its deferred
; start (SPEC.md 4.8; deferred.S, ymxr_take). It copies the armed shape,
; the places at row 0 and the row count, and then clears the pending
; start. With the lookup, the mapping that was captured at the arming
; now runs, and the kept one stays (1.10.3). FX_USE selects the prepared
; page of the armed bank.
                .if     YMXR_DEFER
                .macro  COPYARM rec
                move.b  FX_SHAPE+ARMOFF(\rec),FX_SHAPE(\rec)
                .if     YMXR_BUFFERED&(YMXR_MAP=0)
                move.b  FX_TARGET+ARMOFF(\rec),FX_BSEL(\rec)
                .endif
                move.l  FX_FIRST+ARMOFF(\rec),FX_FIRST(\rec)
                move.l  FX_FIRST2+ARMOFF(\rec),FX_FIRST2(\rec)
                move.l  FX_FIRST3+ARMOFF(\rec),FX_FIRST3(\rec)
                move.l  FX_ROWS+ARMOFF(\rec),FX_ROWS(\rec)
                .if     YMXR_MAP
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

; The frame code of one effect. It keeps the target, starts or stops the
; source, writes the count and the select of the timer, and resets the
; timer and the place.
;
; It has these pieces:
;
; - the head, \{eff}_1, up to the branch that separates the shapes;
; - the start of a square, square<e>_3;
; - with the short loops, the start of a short loop or a square, loop<e>_2;
; - the start of a source of one row, one<e>_3;
; - with the lookup, the code that reads the cut column, cut<e>_1, and
;   the start through a transformation with the remap, map<e>_1;
; - with the deferred start, the code that arms and reads a pending
;   start, defer<e>_1;
; - the rest, \{eff}_5, which play.S ends.
;
; A link leaves out a piece that the effect does not run. If a branch
; that init aims has to reach past pieces that stay, init reads how many
; bytes these have from ymxr_resets.
                .macro  EFFECT  fx,ct,cs,cc,cn,cm,ctrl,data,ier,bit,keep,shift,shared,tick,sq,one,eff,vector,lk,cx
; If the tune runs the effect, the head is its first read. If not, it is
; a branch over its columns. Init writes the word that makes the
; difference. The word after it is the displacement of the read or of
; the branch.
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
\{tick}_alone:
                .if     YMXR_BUFFERED
                ECOUNT  \fx                     ; a timer change: first it
                                                ; resolves a start that the
                                                ; model has not read yet
                .if     YMXR_DEFER
                ENEAR   \fx                     ; a write of the timer
                .endif
                EMB     d1,\data
                .else
                move.b  d1,\data.w              ; the count, the timer running on
                .endif
                move.b  d1,\fx+FX_COUNT(a0)
\{tick}_left:   bra.w   \{tick}_done
                .if     YMXR_MAP
; A tune of version 11 that maps a value has its cut columns after the
; mapping columns. For such a tune init aims the branch above here, and
; the set bit of the cut column is added to the other four (SPEC.md
; 3.3.5).
\{tick}_xhead:  QOR     \cx
                bpl.s   \{tick}_count
                .endif
\{tick}_some:
; Bits 6 to 0 of an unset control column can have any value (SPEC.md 1.1.1).
; The code below tests them without bit 7, so an unset column counts as 0.
                READ2   \cc
                bmi.s   \{tick}_rs
                moveq   #0,d2
                bra.s   \{tick}_kept
\{tick}_rs:     btst    #6,d2                   ; the timer's reset stops the
                beq.s   \{tick}_kept            ; timer before the source is
                                                ; switched, so no tick of the
                                                ; old rate reads the new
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
                .if     YMXR_ARRAYS
                cmp.b   \fx+FX_TARGET(a0),d1    ; the same target again, as at
                beq.s   .t\~                    ; the repeat row
                .endif
                move.b  d1,\fx+FX_TARGET(a0)
                .if     YMXR_BUFFERED=0
                bclr    #6,\fx+FX_SHAPE(a0)     ; a running square has the old
                .endif                          ; register (_square)
.t\~:           READ    \cs
\{tick}_unset:  bpl.w   \{tick}_rate            ; _retune where a row defers
                and.w   #$7F,d1                 ; a start, and bra.w _check
\{tick}_set:    beq.w   \{tick}_stop            ; below (4.8)
; A start: uses the source as init has resolved it, and aims the handler
; at its rows.
\{tick}_now:
                .if     YMXR_BUFFERED&(YMXR_MAP=0)
                move.b  \fx+FX_TARGET(a0),\fx+FX_BSEL(a0)   ; for SBUSY
                .endif
; This passes a start that keeps the period or the place to the model
; (buffer.S, ymxr_mtakes). With the lookup, a start that leaves the select as
; it is also ends the list of recuts, with the select to which the list
; resolves. With the deferred start, ymxr_banchor does this, after it has
; tested the control byte for the anchor.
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
; The three operands of the handler are written in one window with
; interrupts masked, since the timer may be running. Without it, a tick
; between the target register and the place would write a row of the old
; source to the new target. A tick between the place and the loop cell
; would compare the new place with the cell of the old source.
\{tick}_aim:
                SETTLE  \fx,\vector
                lea     \tick(pc),a5
                .if     YMXR_BUFFERED
; The buffered player makes the same writes at play. Its writer opens
; the window before it reads the place (buffer.S, PTFX).
                lea     \fx(a0),a3
                move.l  #(((\fx-WS_FX)/FX_SIZE)<<16)|((\{tick}_pz-ymxr_bbase)&$FFFF),d4
                bsr.w   ymxr_etick
                .else
; The three operands are written at level 7, so that a tick cannot read
; some old and some new ones. The vector is written in the same window,
; so that a tick that comes due in it runs the new handler. This was
; measured on a tune with one effect: its ticks kept their period to
; 0.31 per cent with the three writes in a window, and also to 0.31
; without it. The reference player keeps 0.33. The write of the vector
; makes the window 16 cycles longer.
;
; If the row does not reset the place, the place is also read in the
; window, since a tick between the read and the write would step it
; (1.9). With YMXR_PCREL, the window also has the calculation from the
; address of a row to a displacement, which is at most eight
; instructions more.
;
; The place is the first row, or the row where the running handler is,
; modulo R of this source (1.8.4). Every handler that steps a place has
; it at the same offset. A square has it in bit 7 of its immediate, and
; a source of one row is always at row 0. For a square, and with two
; banks, the running handler is the one that the vector points to.
                move.w  sr,-(sp)
                move.w  #$2700,sr
                move.b  \fx+FX_TARGET(a0),TICK_SEL(a5)
                move.l  a4,d1                   ; the first row
                btst    #5,d2
                bne.s   \{tick}_put
                move.b  \fx+FX_SHAPE(a0),d3
                beq.s   \{tick}_tickat
                bpl.s   \{tick}_other
                movea.l \vector.w,a3
\{tick}_sqat:   tst.b   SQ_VAL(a3)              ; with the short loops, init
                bpl.s   \{tick}_put             ; can write a read of SQ_ROW
                moveq   #1,d3                   ; over these three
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
; The start has set the place, so the place reset of the row is already
; done, and its bit is cleared. A tick before the select can step the
; place, and the reset below would undo that.
                .if     YMXR_BUFFERED&YMXR_DEFER
                clr.w   \fx+FX_BBANK(a0)        ; bank 0 once the start's
                .endif                          ; writes are appended
                bclr    #5,d2
                bra.w   \{tick}_rated

; The start of a source with several columns (SPEC.md 3.1.3), in a
; routine that all effects share. Only the number of the effect is
; loaded here. Init aims the branch at _wide below at this place, if the
; tune has such a source. The routine aims the vector at the handler for
; these columns. It returns Z if the source has one row.
;
; It masks the timer of the effect (MASK), whose mask register and bit
; it gets in d3. The high word of d4 has the address of the vector.
\{tick}_widen:
                SETTLE  \fx,\vector
                .if     YMXR_BUFFERED
                moveq   #(\fx-WS_FX)/FX_SIZE,d4
                .else
                move.l  #(\vector<<16)|((\fx-WS_FX)/FX_SIZE),d4
                move.l  #(((\ier+12)&$FFFF)<<16)|(1<<\bit),d3
                .endif
\{tick}_wstart  equ     *                       ; aimed at ymxr_copywide in a
                bsr.w   ymxr_widestart          ; tune that copies from frame
                beq.w   \{tick}_one
                .if     YMXR_BUFFERED&YMXR_DEFER
                clr.w   \fx+FX_BBANK(a0)        ; bank 0 once the start's
                .endif                          ; writes are appended
                bclr    #5,d2
                bra.w   \{tick}_rated

                .if     YMXR_ARRAYS
; The start of a member of an array. a4 is its first column less
; TW2_PTR1, and d0 has the shift of a member in its high word, and the shape
; and the class in its low word.
;
; If the timer has a member of an array of the same class on the same
; target, only two places and two loop cells change, each by the distance
; between the old and the new column. The place in the source stays
; (SPEC.md 1.8.4). A row that resets the place writes row 0 of both columns
; to the places and to the cells. The four words are written at level 7, so
; that a tick does not read one column of each source.
\{tick}_array:  cmp.w   \fx+FX_SHAPE(a0),d0
                bne.w   \{tick}_first
                moveq   #0,d1
                READ    \cm                     ; the member
                move.w  d1,d4
                add.w   d4,d4
                neg.w   d4
                btst    #9,d0
                bne.w   \{tick}_runs
                move.w  TW2_PTR1-2(a4,d4.w),d4  ; its second column
                swap    d0
                lsl.w   d0,d1                   ; its first column
                movea.l \vector.w,a5            ; the running handler
                suba.l  a5,a4
                add.w   a4,d1                   ; the new loop cells
                add.w   a4,d4
                subi.w  #TW2_PTR2-TW2_PTR1,d4
                btst    #5,d2
                bne.s   \{tick}_row0
                sub.w   TW2_CELLS(a5),d1        ; less the old ones
                sub.w   TW2_CELLS+CELL_STRIDE(a5),d4
                move.w  sr,d5
                move.w  #$2700,sr
                add.w   d1,TW2_PTR1(a5)
                add.w   d4,TW2_PTR2(a5)
                add.w   d1,TW2_CELLS(a5)
                add.w   d4,TW2_CELLS+CELL_STRIDE(a5)
                move.w  d5,sr
                bra.w   \{tick}_rated
\{tick}_row0:   move.w  sr,d5
                move.w  #$2700,sr
                move.w  d1,TW2_PTR1(a5)
                move.w  d4,TW2_PTR2(a5)
                move.w  d1,TW2_CELLS(a5)
                move.w  d4,TW2_CELLS+CELL_STRIDE(a5)
                move.w  d5,sr
                bclr    #5,d2
                bra.w   \{tick}_rated
; The same for a member with a list of runs.
\{tick}_runs:   move.w  TW2_PTR1-2(a4,d4.w),d4
                movea.l \vector.w,a5            ; the running handler
                add.w   a4,d4
                sub.w   a5,d4
                lea     TW2_PTR1(a5,d4.w),a3    ; its list
                move.w  d1,d4
                swap    d0
                lsl.w   d0,d1
                add.w   d4,d1                   ; a column has one more byte
                lea     TW2_PTR1(a4,d1.w),a4    ; its first column
                bsr.w   ymxr_runs
                bclr    #5,d2
                bra.w   \{tick}_rated
; Any other start of a member, in a routine that all effects share (start.S).
\{tick}_first:  move.w  d1,d5                   ; the number of its array
                moveq   #0,d1
                MREAD   \cm                     ; the member
                move.l  #(\vector<<16)|((\fx-WS_FX)/FX_SIZE),d4
                move.l  #(((\ier+12)&$FFFF)<<16)|(1<<\bit),d3
                bsr.w   ymxr_arraystart
                bclr    #5,d2
                bra.w   \{tick}_rated
                .endif

; The loop cell separates the two shapes: -1 is a square, with two rows
; in turn, and -2 is a source of one row, which repeats. If the tune
; uses only one of the two, init removes this test, and the branch above
; goes straight to that shape. The branch has a word displacement,
; because the start of a source of one row comes after that of the
; square, which a link can leave out.
\{tick}_shaped:
                .if     YMXR_ARRAYS
                tst.w   d0                      ; the tag of an array
                bpl.w   \{tick}_array
                .endif
                addq.l  #1,d0
\{tick}_wide:   bne.w   \{tick}_one
                ENDPIECE \{eff}_1
; A square: its two rows go into the immediates of its two handlers
; (ticks.S, SQUARE). The place is the row that a tick plays next, which is
; that of the handler that the vector names. A start that does not reset
; the place keeps the half in which the square is.
                .if     YMXR_LOOPS<>1
                EPIECE  square,_3,\fx
\{tick}_square:
                SETTLE  \fx,\vector
                lea     \sq(pc),a5
                .if     YMXR_BUFFERED
                lea     \fx(a0),a3
                move.l  #(((\fx-WS_FX)/FX_SIZE)<<16)|\vector,d4
                move.b  (a4),d0                 ; row 0
                move.b  1(a4),d1                ; row 1
                bsr.w   ymxr_esquare
                .else
; Over a running square with the same register, only the rows are
; written. The vector stays, and with it the half in which the square is.
; The two writes have no window. A tick between them plays a row of the
; old source or of the new one, as before or after the start. Only a
; second tick there could play a row of the old source after one of the
; new. For that, another handler has to delay the first tick by almost a
; whole period of the timer.
;
; Bit 6 of the shape is 0 if a row has set the target since the last start,
; or if a deferred start has left the square in the other bank (deferred.S).
;
; With SQ_ROWS, a4 has the two rows, as init prepared them: row 0 in its low
; word, and row 1 in its high word, each before its number. Otherwise it is
; their address, and any other start below puts them in that form into d4.
; Without SQ_NUMBERS, the number of row 1 is 0 as well.
                .if     SQ_ROWS
                move.l  a4,d4
                .endif
                btst    #5,d2
                bne.s   .mask\~
                move.b  \fx+FX_SHAPE(a0),d3
                addq.b  #1,d3
                bne.s   .mask\~
                .if     SQ_ROWS
                move.w  d4,SQ_VAL(a5)
                swap    d4
                move.w  d4,SQ_OTHER+SQ_VAL(a5)
                .else
                move.b  (a4),SQ_VAL(a5)
                move.b  1(a4),SQ_OTHER+SQ_VAL(a5)
                move.l  a4,\fx+FX_FIRST(a0)
                .endif
                bra.w   \{tick}_rated
; Any other start writes the register and a row into each of the two
; handlers with one instruction, which no tick can split.
.mask\~:
                .if     SQ_ROWS=0
                .if     SQ_NUMBERS
                move.w  (a4),d4
                lsl.w   #8,d4
                addq.b  #1,d4
                .else
                move.b  1(a4),d4
                lsl.w   #8,d4
                .endif
                swap    d4
                move.w  (a4),d4
                clr.b   d4
                .endif
                move.w  \fx+FX_TARGET(a0),d3
                clr.b   d3
                swap    d3
                move.w  d4,d3                   ; the register, 0, row 0, 0
                swap    d4
                move.w  sr,d5
                move.w  #$2700,sr
                move.l  d3,SQ_SEL(a5)
                move.w  d4,d3
                move.l  d3,SQ_OTHER+SQ_SEL(a5)
; The square starts at the row of the two where the running handler is
; (1.8.4). For a running square the vector has it, and it stays as it is,
; unless a deferred start has left the square in the other bank. A source of
; one row is at row 0. For every other handler it is its row number modulo
; 2, for which the low word of the place is enough.
                btst    #5,d2
                bne.s   .first\~
                movea.l \vector.w,a3
                move.b  \fx+FX_SHAPE(a0),d0
                .if     YMXR_DEFER
                bpl.s   .other\~
                tst.b   SQ_VAL(a3)
                bmi.s   .second\~
                bra.s   .first\~
.other\~:
                .else
                bmi.s   .same\~
                .endif
                cmp.b   #1,d0
                beq.s   .first\~
                move.w  TICK_PTR+PLACE_LO(a3),d0
                sub.w   \fx+FX_FIRST+2(a0),d0
                btst    #0,d0
                beq.s   .first\~
.second\~:      lea     SQ_OTHER(a5),a5
.first\~:       move.l  a5,\vector.w
.same\~:        move.w  d5,sr
                .endif
                .if     SQ_ROWS=0
                move.l  a4,\fx+FX_FIRST(a0)
                .endif
                st      \fx+FX_SHAPE(a0)
                .if     YMXR_MAP&YMXR_BUFFERED
                moveq   #0,d0                   ; the identity's handler, and
                move.b  \fx+FX_TARGET(a0),d0    ; its register
                move.w  d0,\fx+FX_BLOOK(a0)
                .endif
                .if     YMXR_BUFFERED&YMXR_DEFER
                clr.w   \fx+FX_BBANK(a0)        ; bank 0 once the start's
                .endif                          ; writes are appended
                bclr    #5,d2
                bra.w   \{tick}_rated
                EENDPIECE square,_3,\fx
                .endif
                .if     YMXR_LOOPS
; A short loop or a square, in a routine that all effects share (loops.S). A
; link with the short loops has this piece instead of the one above. A source
; with more rows than the effect has handlers for goes to the general one, and
; its loop cell is the address of row 0.
                EPIECE  loop,_2,\fx
                lea     \sq(pc),a5
                move.w  DT_ROWS+2-DT_PAYLOAD(a4),d0
                subq.w  #1,d0
                cmp.w   LP_MOST(a5),d0
                bgt.s   .most\~
                lea     \fx(a0),a3
                move.w  #\vector,d1
                bsr.w   ymxr_lpstart
                bclr    #5,d2
                bra.w   \{tick}_rated
.most\~:        move.l  a4,d0
                bra.w   \{tick}_aim
                EENDPIECE loop,_2,\fx
                .endif

; A source of one row: the row goes into the immediate of the handler.
; The handler does not move a place, so a start does not reset one.
                EPIECE  one,_3,\fx
\{tick}_one:
                .if     YMXR_BUFFERED
                ECALL   ymxr_pone_\eff          ; its writer, the register and
                move.b  \fx+FX_TARGET(a0),(a6)+ ; the row after the call
                move.b  (a4),(a6)+              ; (buffer.S)
                .else
; The register and the row are one write, and the vector is another. A
; tick between the two plays the old source, or this one if its handler
; ran already.
                lea     \one(pc),a5
                move.w  \fx+FX_TARGET(a0),d3
                clr.b   d3
                swap    d3
                move.w  (a4),d3
                clr.b   d3
                move.l  d3,ONE_SEL(a5)
                move.l  a5,\vector.w
                .endif
                move.l  a4,\fx+FX_FIRST(a0)
                move.b  #1,\fx+FX_SHAPE(a0)
                .if     YMXR_BUFFERED&YMXR_MAP
                moveq   #0,d0                   ; the identity's handler, and
                move.b  \fx+FX_TARGET(a0),d0    ; its register
                move.w  d0,\fx+FX_BLOOK(a0)
                .endif
                .if     YMXR_BUFFERED&YMXR_DEFER
                clr.w   \fx+FX_BBANK(a0)        ; bank 0 once the start's
                .endif                          ; writes are appended
                bclr    #5,d2
                bra.w   \{tick}_rated
                EENDPIECE one,_3,\fx
                .if     YMXR_MAP
                EPIECE  cut,_1,\fx
; The code that reads the cut column, for a tune of version 11. It is a
; piece of the cut block of the effect (doc/LINKER.md). A link keeps it
; if a row sets the cut column of the effect. It then also keeps the
; piece of the remap after it, because the start at the end of this
; piece falls through into that one.
;
; First a row that leaves the source column unset (SPEC.md 4.3.2). If it
; sets the cut column, it is a recut. After that comes the test for a
; remap below. The recut comes first (SPEC.md 1.10.2). A tick between the
; two plays the new cut with the old mapping (4.2.1). If the timer was
; stopped before the row, its running cut, its place and its handler stay
; as they are. If the row resets the timer, d3 has the control register
; from before that (_rmk).
\{tick}_xunset: MREAD   \cx                     ; the cut column
                bpl.w   \{tick}_remapck
                and.b   #$7F,d1
                move.b  d1,\fx+FX_CUT(a0)       ; the kept cut
                .if     YMXR_BUFFERED
; The buffered player reads the select from the record, where it is in
; bits 2 to 0 for every timer, and adds the recut to the code of the
; frame (buffer.S, ymxr_brecut). If the record has a list of the recuts
; of a source that the model follows, there are two cases (#473,
; decision 18; buffer.S, ymxr_bxsel). The recut goes into the list, and
; its writer reads the timer at play, with ymxr_blcnt for cnt. Or the
; list is resolved first.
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
; A start with a cut from 1 to 127. It reads the mapping column, and
; then uses the counted kind for the columns of the source, through the
; identity or the mapping (ymxr_kone). The buffered player also uses
; this for a start with cut 0 (_xnow). If that has a mapping, it goes on
; to the general kind of the lookup (_look).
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
                .if     YMXR_BUFFERED
                moveq   #(\fx-WS_FX)/FX_SIZE,d4
                bsr.w   ymxr_bkone              ; appended (buffer.S)
                .else
                move.l  #(\vector<<16)|((\fx-WS_FX)/FX_SIZE),d4
                bsr.w   ymxr_kone
                .endif
                .if     YMXR_BUFFERED&YMXR_DEFER
                clr.w   \fx+FX_BBANK(a0)        ; bank 0 once the start's
                .endif                          ; writes are appended
                bclr    #5,d2
                bra.w   \{tick}_rated
                .if     YMXR_DEFER
; A start or a stop in a tune of version 11 that defers a start. A start
; reads the cut column first, so that an arming captures the cut that is
; kept after the row (SPEC.md 4.8). A stop does not read it (4.3.2).
\{tick}_xcheck: beq.w   \{tick}_check
                move.w  d1,d3
                DREAD   \cx                     ; the cut column
                bpl.s   .xk\~
                and.b   #$7F,d1
                move.b  d1,\fx+FX_CUT(a0)
.xk\~:          move.w  d3,d1                   ; the source, other than 0
                bra.w   \{tick}_check
                .endif
; A start in a tune of version 11 (SPEC.md 4.3.2). If the row sets the
; cut column, that becomes the kept cut. The kept cut then becomes the
; running cut (4.3 step 3). With cut 0 the start goes on below, and with
; a cut from 1 to 127 it is the one above (_xcut). d1 is the number of
; the source.
\{tick}_xnow:   move.w  d1,d3
                READ    \cx                     ; the cut column
                bpl.s   .xkept\~
                and.b   #$7F,d1
                move.b  d1,\fx+FX_CUT(a0)
.xkept\~:       move.w  d3,d1
                move.b  \fx+FX_CUT(a0),\fx+FX_CRUN(a0)  ; the kept cut runs
                bne.w   \{tick}_xcut
                .if     YMXR_BUFFERED
; With cut 0, a source of one column that plays once can also start in
; cnt, from row 0 to row R - 1, as it would with a cut. This needs
; WS_EARLY to be clear, because its last row is then its first marked
; one. A recut can then join the list of its start through ymxr_blcnt
; (buffer.S, ymxr_bkcnt).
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
; A start with the lookup (SPEC.md 1.10.2). Init aims _now here. If the
; row sets the mapping column, that becomes the kept mapping, and
; otherwise the kept one is used. For the identity, the start above is
; used, and for a transformation the shared routine that starts a
; lookup. d1 is the number of the source.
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
; The remap (SPEC.md 1.10.2). Init aims _unset here for a tune with
; lookups. If the row sets the mapping column, the ticks of the running
; source change. If not, it goes on to the rate.
\{tick}_remapck:
                MREAD   \cm
\{tick}_mexit:  bpl.w   \{tick}_rate            ; _retune where a row defers
                and.w   #$7F,d1                 ; a start (4.8)
; A remap from one transformation to another is fast if the cache is
; valid (FX_LOK) and the timer runs. It then looks up its page in the
; table for the fill kind of the instance (FX_LMAP), and writes its page
; byte. If the table has 0 there, it uses the fallback page that the
; instance does not read, and fills that first if it has another
; transformation (ymxr_lfill). If the timer is stopped, or already runs
; this mapping, only the kept mapping changes. ymxr_remap does every
; other remap.
\{tick}_remap:  lea     \fx(a0),a3              ; the record and the effect
                moveq   #(\fx-WS_FX)/FX_SIZE,d4
                .if     YMXR_BUFFERED
; The buffered player reads the select that the frames have left in the
; record, in bits 2 to 0 for every timer (sync.S, SBUSY). If the record
; has a list of recuts, it is resolved first (buffer.S, ymxr_bres). If
; the row resets the timer, this also resolves the select from before
; the reset (_rmk).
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
; The buffered player adds this write to the code of the frame: move.b
; #page,(page byte).l.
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
; The slow remap and the move to the identity are routines that all
; effects share. a2, the slot, is saved around them.
\{tick}_rid:    move.l  a2,-(sp)
                bsr.w   ymxr_rmove              ; past the tests above
                bra.s   \{tick}_rback
\{tick}_rslow:  move.l  a2,-(sp)
                bsr.w   ymxr_remap
                .if     YMXR_DEFER
; If a start is pending, the model reads the control byte of the row, as
; at _retune. Such a row always comes here, because an arming clears
; FX_LOK (deferred.S), and FX_LOK stays clear until the switch.
                lea     \fx(a0),a3
                tst.b   FX_PENDING(a3)
                beq.s   \{tick}_rback
                bsr.w   ymxr_mprow
                .endif
\{tick}_rback:  movea.l (sp)+,a2
                bra.w   \{tick}_rate
                .else
\{tick}_rid:    bsr.w   ymxr_rmove              ; past the tests above
                bra.w   \{tick}_rate
\{tick}_rslow:  bsr.w   ymxr_remap
                bra.w   \{tick}_rate
                .endif
; For a transformation outside the pages: uses the fallback page of the
; bank that the instance does not read. The page is filled if it has
; another transformation or fill kind. Its number is 2 times the bank
; plus the page in the bank.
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
; The reset of the timer with the lookup. Init aims the test for a reset
; here. A remap comes before the rate (SPEC.md 1.10.2), so it needs the
; state of the timer from before this row. The control register is
; therefore saved in d3 before the reset. A row with a deferred start
; does not reset here, but when the start is installed, as at _rck
; below.
\{tick}_rmk:    btst    #6,d2
                beq.w   \{tick}_kept
                .if     YMXR_BUFFERED
; If the record has a list of recuts, the code that needs the select
; from before the reset resolves the list, and writes the select into d3
; (buffer.S, ymxr_bxsel; _remap). A start replaces the list.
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
; For a tune with deferred starts (SPEC.md 3.3, 4.8), init aims three
; branches of each effect here: the reset of the timer, which a deferred
; start only makes at its switch; a start or a stop, since a start may
; be pending or may have to be armed; and a row that leaves the source
; column unset. Every other tune runs the branches as they were
; assembled, and with them the frame of a version 7 tune.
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
; A deferred start. If the timer runs, the start is armed: its rate and
; its handler are written into the installer, the running handler is
; hooked, and the row leaves the timer as it is. If the timer is
; stopped, it becomes a normal start in this frame. d1 is the source.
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
; A start while another one is pending. If a tick has already made the
; switch, the record is updated first. A normal start drops the pending
; one, and a deferred start replaces it.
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
; A row that leaves the source column unset. A pending start stays
; pending, and if a tick has made the switch, the record is updated. In
; the buffered player the model reads the control byte of the row
; (buffer.S, ymxr_mprow).
\{tick}_retune: tst.b   \fx+FX_PENDING(a0)
                beq.w   \{tick}_rate
                .if     YMXR_BUFFERED
                lea     \fx(a0),a3
                bsr.w   ymxr_mprow
                .else
                moveq   #(\fx-WS_FX)/FX_SIZE,d4
                bsr.w   ymxr_pend0
                .endif
                bra.w   \{tick}_rate
                EENDPIECE defer,_1,\fx
                .endif

                PIECE   \{eff}_5
\{tick}_stop:
                .if     YMXR_BUFFERED
                ESTOP   \keep,\ctrl,255-(1<<\bit),\ier+4
; A stop is a timer change. It first resolves the list of recuts, or a
; start that the model has not read yet, because it needs the running
; cut (buffer.S, ymxr_mat). The select in the record becomes 0, since
; the timer is stopped (sync.S, SBUSY). A row with a reset stops the
; timer at _rstop and writes the select at _sel.
                ETSTOP  \fx
\{tick}_stopped:
                clr.b   \fx+FX_SELECT(a0)
                .else
                andi.b  #\keep,\ctrl.w          ; select 0: the timer stops
                move.b  #255-(1<<\bit),(\ier+4).w ; and drops its latched tick
                .endif
; The count and the select of the row. In the buffered player with the
; lookup, a row without a start first resolves a start that the model has not
; read yet (emits.S, ETAKEK). A start continues at _rated.
\{tick}_rate:
                .if     YMXR_BUFFERED
                ETAKEK  \fx                     ; a timer change
                .endif
\{tick}_rated:
                .if     YMXR_BUFFERED&YMXR_DEFER
                ENEAR   \fx                     ; a write of the timer or the
                .endif                          ; vector
                READ    \cn
                tst.b   d2
                bpl.s   .live\~
                btst    #6,d2
                beq.s   .set\~
; A reset of the timer. It was stopped above, and now gets its count and
; then its select. A count column of 0 is a value if bit 4 is set, with
; which the MFP counts 256 (1.9). The kept count is only used if the
; count is 0 and bit 4 is not set.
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
                sf      \fx+FX_AOK(a0)          ; a select alone
                .endif
                tst.b   d1
                bne.s   .put\~
                btst    #4,d2                 ; a count of 0, as a value
                bne.s   .put\~
; The count is unset. A running timer continues with its count. A stopped one
; starts with a complete period of the kept count (SPEC.md 4.3, step 5), and
; for that the kept count is written again.
                .if     YMXR_BUFFERED
                tst.b   \fx+FX_SELECT(a0)
                .else
                .if     \shared
                move.b  \ctrl.w,d0
                and.b   #255-\keep,d0
                .else
                tst.b   \ctrl.w
                .endif
                .endif
                bne.s   \{tick}_sel
                move.b  \fx+FX_COUNT(a0),d1
.put\~:
                .if     YMXR_BUFFERED
; This is a timer change with a count, which ymxr_mnew reads if FX_MARK
; is MARK_ROW. The bit can be set without a test, because ymxr_mat
; writes FX_ROWF before it sets MARK_ROW (buffer.S).
                bset    #4,\fx+FX_ROWF(a0)
                EMB     d1,\data
                .else
                move.b  d1,\data.w
                .endif
                move.b  d1,\fx+FX_COUNT(a0)
; The select, from bits 2 to 0 of the control column. If the tune syncs
; a voice, init writes a bsr.w and a bne.s to _done over these two
; instructions (sync.S, ymxr_ssel). If the write below then starts a
; stopped timer whose handler has a target of a sync, the routine does
; steps 5 to 7: the write, the reset of the place, and the sync at a
; start (SPEC.md 4.3 step 7).
\{tick}_sel:    move.b  d2,d1
                and.b   #7,d1
                .if     YMXR_BUFFERED&YMXR_MAP
; If the record has a list of recuts, the select is added to it as a
; restart (buffer.S, ymxr_bxrun). A start that the model has not read
; yet, with XN_START in FX_XN, stays as it is. The select is then that
; of the start itself, since a row without a start has already resolved
; it at _rate (ETAKEK).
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
; The control register is written once. A new select on a running timer
; does not stop it and does not reload its count (SPEC.md 1.9). A select
; of 0 before the new one would stop the timer, and it would lose the
; part that the prescaler has counted.
;
; Timers A and B each have a control register to themselves. One move
; writes it, and an interrupt cannot come inside an instruction. Timers
; C and D share a register, so for these the read, the mask and the or
; are done at level 7.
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
                .if     (\ctrl)=$FFFFFA19
                ECALL   ymxr_pcda
                .else
                ECALL   ymxr_pcdb
                .endif
                move.w  d1,(a6)+
                .endif
                .else
; The data register is read just before the write. On the MC68901 such a
; read only costs its cycles, and does not change the timer. It is here
; for Hatari. When the select of a running timer changes, Hatari
; continues from the count that it kept at the last start, timeout, stop
; or read. After this read that is the current count, as on the chip.
                .if     \shared
                move.w  sr,d3
                move.w  #$2700,sr
                move.b  \ctrl.w,d0
                and.b   #\keep,d0
                or.b    d1,d0
                tst.b   \data.w
                move.b  d0,\ctrl.w
                move.w  d3,sr
                .else
                tst.b   \data.w
                move.b  d1,\ctrl.w
                .endif
                .endif
                btst    #5,d2                 ; resets the place of the
                beq.s   \{tick}_done                ; handler that runs
                .if     YMXR_DEFER&(YMXR_BUFFERED=0)
; A tick can make a pending start after the row has tested for one
; (_retune). The reset is then for the new source. So with a start
; pending, the row tests the record again here, and the timer is masked
; from before this test to the end of the reset (_rend).
                clr.w   -(sp)                   ; no bit to set again
                tst.b   \fx+FX_PENDING(a0)
                beq.s   .now\~
                move.l  #(((\ier+12)&$FFFF)<<16)|(1<<\bit),d3
                moveq   #(\fx-WS_FX)/FX_SIZE,d4
                bsr.w   ymxr_pendm
                move.w  d3,(sp)
.now\~:
                .endif
                tst.b   \fx+FX_SHAPE(a0)
                beq.s   \{tick}_place
\{tick}_reset:  bpl.s   \{tick}_rend    ; a source of one row is at
                                                ; row 0 and moves no place
                .if     YMXR_DEFER&(YMXR_BUFFERED=0)
                lea     \vector.w,a5
                bsr.w   ymxr_sqreset            ; in the bank of the square
                .else                           ; (deferred.S)
                lea     \sq(pc),a5              ; the handler of row 0
                .if     YMXR_BUFFERED
                .if     YMXR_DEFER
                adda.w  \fx+FX_BBANK(a0),a5     ; in the bank of the model
                .endif
                move.w  #$21FC,(a6)+            ; move.l #handler,vector.w
                move.l  a5,(a6)+
                move.w  #\vector,(a6)+
                .else
                move.l  a5,\vector.w
                .endif
                .endif
                bra.s   \{tick}_rend
; The reset of the place for a handler with several columns, in a
; routine that all effects share. Only the number of the effect is
; loaded here. The branch to this has a displacement of one byte, and
; could not reach the routine itself.
\{tick}_wrow:   moveq   #(\fx-WS_FX)/FX_SIZE,d3
\{tick}_wcall:  bsr.w   ymxr_widereset          ; ymxr_syncreset in a tune
                bra.s   \{tick}_rend            ; that syncs a voice
                .if     YMXR_MAP
; The reset of the place in a tune that cuts a source. It uses the
; running cut (ymxr_xreset, or ymxr_bxreset in the buffered player).
\{tick}_xrow:   lea     \fx(a0),a3             ; the record
                moveq   #(\fx-WS_FX)/FX_SIZE,d3
                .if     YMXR_BUFFERED
\{tick}_xcall:  bsr.w   ymxr_bxreset            ; ymxr_syncxreset in a tune
                .else
\{tick}_xcall:  bsr.w   ymxr_xreset             ; ymxr_syncxreset in a tune
                .endif
                bra.s   \{tick}_rend            ; that syncs a voice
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
\{tick}_rend:
                .if     YMXR_DEFER&(YMXR_BUFFERED=0)
                move.w  (sp)+,d3
                UNMASK  d3,(\ier+12).w
                .endif
\{tick}_done:
                .endm
