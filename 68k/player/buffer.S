; buffer.S - the buffered player (BINARIES.md 2.12): the play call, which
; executes one slot of the ring that the advance has written (play.S,
; YMXR_advance), the routines that the code of a slot calls, the model of the
; ticks, which YMXR_advance runs, and the part of init that sets up the ring.
;
; A slot has the address of its register block, the block, the index of
; the next slot, and the 68000 code for the other writes of the frame.
; The play call first runs that code. It then writes the block to the
; chip, in the way in which the player without the ring writes the
; registers, and moves the read index to the next slot.
;
; The code runs with these registers. A routine that it calls keeps a0, a3 and
; a4, and each one except ymxr_bregs and ymxr_pblock keeps a5:
;
; - a0 is the workspace, and a3 the slot;
; - a4 is ymxr_bbase, 32,768 bytes after the first byte of the core. The
;   code addresses the routines and the data of the core from there, so
;   that a displacement can reach 65,536 bytes of it;
; - a5 is the return address, for the jmp (a5) at the end of the code.
ymxr_bbase      equ     ymxr_base+32768
; Tables of init have the offsets of places from this odd address. The
; offset of an even address is then never 0, and a 0 ends such a table.
ymxr_bodd       equ     ymxr_bbase+1

; The ring is empty. If an advance is running, the play call returns and
; leaves the chip and the timers as they are. If not, it runs the
; advance for one frame and executes that frame.
ymxr_bempty:
ymxr_bsy5:      tst.b   ($12345678).l           ; busy
                bne.w   ymxr_breturn
                move.l  a0,-(sp)
                bsr.w   YMXR_advance
                movea.l (sp)+,a0
                tst.l   d0
                beq.w   ymxr_breturn
ymxr_bri5:      move.w  ($12345678).l,d0
                bra.w   ymxr_bframe

; The play call. ymxr_row is the name that the SNDH core uses in every player
; (YMXR_sndh.S).
YMXR_play:
ymxr_row:
ymxr_bri3:      move.w  ($12345678).l,d0        ; the read index
ymxr_bwi4:      cmp.w   ($12345678).l,d0        ; the write index
                beq.s   ymxr_bempty
ymxr_bframe:
ymxr_bfr2:      lea     ($12345678).l,a3        ; the ring's first byte
                adda.w  d0,a3                   ; the slot
                lea     ymxr_bbase(pc),a4
                lea     .back(pc),a5
                jmp     BS_CODE(a3)
.back:          lea     BS_COUNT(a3),a1
                lea     YM_SELECT.w,a2
                move.w  (a1)+,d0                ; -6 times the words
                jmp     .end(pc,d0.w)
                .rept   14
                move.w  (a1)+,d1
                movep.w d1,(a2)
                .endr
.end:
ymxr_bri4:      move.w  BS_NEXT(a3),($12345678).l   ; the read index past it
ymxr_breturn:
                moveq   #0,d0
                rts

; The code of the frame at the end of the tune. It returns -1, leaves
; the read index at this frame, and does not write a register.
ymxr_bended:
                moveq   #-1,d0
                rts

; Writes the register block of a frame with claims. The code of the
; frame calls this before its first claim (play.S, ymxr_clrun), because
; the registers come before the claims (SPEC.md 4.2, steps 4 and 5). It
; also moves a5 past the write of the block at .back, so that the block
; is not written again at the end. d0, d1, a1 and a2 are clobbered.
ymxr_bregs:     lea     BS_COUNT(a3),a1
                lea     YM_SELECT.w,a2
                move.w  (a1)+,d0                ; -6 times the words
ymxr_bregsj     equ     *                       ; (copy_ring.S)
                jmp     .end(pc,d0.w)
                .rept   14
                move.w  (a1)+,d1
                movep.w d1,(a2)
                .endr
.end:           lea     ymxr_bri4(pc),a5
                rts

; Makes a claim or a restore of the claim list at play (play.S,
; ymxr_clrun). d1 is 0 to 3 for a claim of that effect, and 4 to 7 for a
; restore of effect d1 less 4 (play.S, ymxr_clto). a0 is the workspace.
; d0 to d3 are clobbered.
ymxr_bclaim:    movem.l a3/a6,-(sp)
                movea.l a0,a6
                add.w   d1,d1
                lea     ymxr_clto(pc),a3
                move.w  (a3,d1.w),d1
                jsr     (a3,d1.w)
                movem.l (sp)+,a3/a6
                rts


; Ends a writer. It aims the vector at the handler a1, sets the level
; back, and returns to the code after the values. The word address of
; the vector is the last of the values. With the deferred start this is
; the routine ymxr_paim, which is reached from a4, ymxr_bbase.
                .macro  PAIM
                move.l  a1,d0
                movea.w (a2)+,a1
                move.l  d0,(a1)
                move.w  (sp)+,sr
                jmp     (a2)
                .endm


; The writers of a start (effect.S). The code of a frame calls one, with
; the values of the start after the call. A writer pops the address of
; the values, opens the window of the start, writes the values into the
; handler, aims the vector at it, and sets the level back.
;
; The writers for the general handler and for several columns have two
; entries. The first reads the row where the place is (ymxr_prow). The
; second, with a 0 after its name, starts the source at row 0. A square
; has a writer for the first case alone, because every other start of a
; square is code that needs no value from the play call (ymxr_esquare).
; d0, d1, d3 to d5, a1 and a2 are clobbered.

; Writes the general handler of an effect, \tick, whose vector is at
; \vector. The values are its register in the low byte of a word, its
; place at row 0, its loop word and its loop cell. If \row is 1, the row
; d3 is added to the place.
                .macro  PTICK   row,tick,vector
                lea     \tick-ymxr_bbase(a4),a1    ; past the reach of pc
                move.w  (a2)+,d0
                move.b  d0,TICK_SEL(a1)
                .if     YMXR_PCREL
                .if     \row
                move.w  (a2)+,d0
                add.w   d3,d0
                move.w  d0,TICK_PTR(a1)
                .else
                move.w  (a2)+,TICK_PTR(a1)
                .endif
                move.l  (a2)+,TICK_CELL-2(a1)   ; the loop word and the cell
                .else
                .if     \row
                move.l  (a2)+,d0
                add.l   d3,d0
                move.l  d0,TICK_PTR(a1)
                .else
                move.l  (a2)+,TICK_PTR(a1)
                .endif
                move.w  (a2)+,TICK_CELL-2(a1)
                move.l  (a2)+,TICK_CELL(a1)
                .endif
                move.l  a1,\vector.w
                move.w  d1,sr
                jmp     (a2)
                .endm
; The two entries for the general handler of an effect (effect.S).
; \{tick}_pt reads the row at play. \{tick}_pz comes PT_ZERO bytes
; later, and starts the source at row 0.
                .macro  PTFX    tick,vector
\{tick}_pt:     movea.l (sp)+,a2
                move.w  sr,d1
                ori.w   #$0700,sr
                bsr.w   ymxr_prow
                PTICK   1,\tick,\vector
\{tick}_pz:     movea.l (sp)+,a2
                move.w  sr,d1
                ori.w   #$0700,sr
                PTICK   0,\tick,\vector
                .endm
                PTFX    ymxr_tick0,$134
                PTFX    ymxr_tick1,$110
                PTFX    ymxr_tick2,$120
                PTFX    ymxr_tick3,$114
PT_ZERO         equ     ymxr_tick0_pz-ymxr_tick0_pt
                .if     ((ymxr_tick1_pz-ymxr_tick1_pt)<>PT_ZERO)|((ymxr_tick2_pz-ymxr_tick2_pt)<>PT_ZERO)|((ymxr_tick3_pz-ymxr_tick3_pt)<>PT_ZERO)
                .error  "an effect's general handler's entries are apart by another length"
                .endif

; Starts a square at the row of the running source, which is not a square.
; Its two handlers already have their rows (ymxr_esquare). The values are
; the three longs that ymxr_prow reads, the address of the handler for row
; 0, and the word address of the vector.
;
; A square has the row number modulo 2, for which the low word of the place
; is enough. In a core that reads a row through the program counter, the
; place is a displacement from an even address, with the same bit 0.
ymxr_ps:        movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                movea.l (a2)+,a1                ; the running handler
                move.w  TICK_PTR+PLACE_LO(a1),d0
                addq.l  #6,a2                   ; past R
                sub.w   (a2)+,d0                ; less its place at row 0
                movea.l (a2)+,a1                ; the square
                btst    #0,d0
                beq.s   .row0
                lea     SQ_OTHER(a1),a1         ; its handler of row 1
.row0:          PAIM

; Writes one column of a handler with several columns. \k is the number
; of the column, from 0. The values are its register in the low byte of
; a word, its place at row 0, to which the row d3 is added, and its loop
; cell. The cells are d1 bytes into the handler, and that of this column
; is \k cells further. The handler is \at bytes past a1. If that is
; WSAFE, a1 is the write before the handler (ticks.S, TSAFE), and column
; 0 also writes the coarse register there, which follows the fine one.
                .macro  PWCOL   k,at
                move.w  (a2)+,d0
                move.b  d0,(\k*BW_COL)+\at+TICK_SEL(a1)
                .if     (\at<>0)&(\k=0)
                addq.b  #1,d0
                move.b  d0,WSAFE+WSAFE_SEL(a1)
                .endif
                .if     YMXR_PCREL
                move.w  (a2)+,d0
                add.w   d3,d0
                move.w  d0,(\k*BW_COL)+\at+TICK_PTR(a1)
                move.w  (a2)+,(\k*CELL_STRIDE)(a1,d1.w)
                .else
                move.l  (a2)+,d0
                add.l   d3,d0
                move.l  d0,(\k*BW_COL)+\at+TICK_PTR(a1)
                move.l  (a2)+,(\k*CELL_STRIDE)(a1,d1.w)
                .endif
                .endm

; Writes a handler of several columns, or a counted one. The values are
; the address of the handler, the offset of its cells, -BW_BLOCK times
; the number of columns, the values of each column from the last to the
; first, the loop word, the offset for the place of the last row, or 0
; if the handler does not have one, that place, and the word address of
; the vector.
;
; If a tick begins with the write before the handler, the values are
; that address, the two offsets from there, and BW_SAFE less for the
; columns. The vector then has that address.
ymxr_pw:        movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                bsr.w   ymxr_prow
                bra.s   ymxr_pw1
ymxr_pw0:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                moveq   #0,d3
ymxr_pw1:       movea.l (a2)+,a1
                move.w  (a2)+,d1
                move.w  (a2)+,d0
                jmp     ymxr_pwend(pc,d0.w)
                PWCOL   2,WSAFE
                PWCOL   1,WSAFE
                PWCOL   0,WSAFE
                bra.s   ymxr_pwend
ymxr_pwc2:      PWCOL   2,0
                PWCOL   1,0
ymxr_pwc0:      PWCOL   0,0
ymxr_pwend:     move.w  (a2)+,-2(a1,d1.w)       ; the loop word
                move.w  (a2)+,d0
                beq.s   .aim
                move.w  (a2)+,0(a1,d0.w)        ; the last row's place
.aim:           PAIM
BW_BLOCK        equ     ymxr_pwend-ymxr_pwc0
BW_SAFE         equ     ymxr_pwc2-ymxr_pw1-10

                .if     YMXR_MAP
; A start or a recut with a cut from 1 to 127 (cut.S), on a counted kind
; of the identity. After the call come the values that ymxr_prow reads,
; F and L as longs (ymxr_pcut), and the values of ymxr_pw, with each
; place at row F.
ymxr_pwk:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                bsr.w   ymxr_prow
                bsr.s   ymxr_pcut
                bra.w   ymxr_pw1

; Applies the cut from F to L to the running row (SPEC.md 1.11.2). F and
; L are the two longs at a2, and d3 is the row. d3 becomes the number of
; rows after F, or 0 if the row is outside the cut. d4 and d5 are
; clobbered, and a2 is after the longs.
ymxr_pcut:      move.l  (a2)+,d4                ; F
                move.l  (a2)+,d5                ; L
                cmp.l   d5,d3
                bhi.s   .first
                sub.l   d4,d3
                bcc.s   .in
.first:         moveq   #0,d3
.in:            rts

; A start with a cut from 1 to 127 on cnt, the counted kind of the
; identity for one column. ymxr_pn starts at the running row, and has
; the values that ymxr_prow reads and F and L before the others
; (ymxr_pcut). ymxr_pn0 starts at row F. The other values are the
; address of the handler, its register in the low byte of a word, its
; place at row F, its loop word, its loop cell, the place of the last
; row and the word address of the vector.
;
; ymxr_pn reads the row before the window (ymxr_prowo), and the window
; reads the place again. If a tick has moved it, the row is read once
; more in the window.
ymxr_pn:        movea.l (sp)+,a2
                move.l  a2,d2                   ; the values, for a second read
                bsr.w   ymxr_prowo
                bsr.s   ymxr_pcut
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                .if     YMXR_PCREL
                cmp.w   (a1),d0
                .else
                cmp.l   (a1),d0
                .endif
                beq.s   ymxr_pn1
                movea.l d2,a2                   ; a tick has moved it
                bsr.w   ymxr_prow
                bsr.s   ymxr_pcut
                bra.s   ymxr_pn1
ymxr_pn0:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                moveq   #0,d3
ymxr_pn1:       movea.l (a2)+,a1
                move.w  (a2)+,d0
                move.b  d0,TICKC_SEL(a1)
                .if     YMXR_PCREL
                move.w  (a2)+,d0
                add.w   d3,d0
                move.w  d0,TICKC_PTR(a1)
                move.l  (a2)+,TICKC_CELL-2(a1)  ; the loop word and the cell
                .else
                move.l  (a2)+,d0
                add.l   d3,d0
                move.l  d0,TICKC_PTR(a1)
                move.w  (a2)+,TICKC_CELL-2(a1)
                move.l  (a2)+,TICKC_CELL(a1)
                .endif
                move.w  (a2)+,TICKC_LASTP(a1)
                PAIM

; Tests the timer for a recut, in the window of the recut and before the
; values of the writer (#473, decision 18). The values are the word
; address of the control register, the length of the values of the
; writer, and the bits of the timer, as a word and two bytes. If the
; timer is stopped, it keeps its handler and its cut, as in the player
; without the ring, and the entry returns to the code after the values.
; d0, d1 and a1 are clobbered.
                .macro  PTEST
                movea.w (a2)+,a1                ; the control register
                move.b  (a2)+,d1                ; the length of the values
                move.b  (a1),d0
                and.b   (a2)+,d0                ; the timer's bits
                bne.s   .on\~
                ext.w   d1
                adda.w  d1,a2
                move.w  (sp)+,sr
                jmp     (a2)
.on\~:
                .endm

; The test of PTEST before the window, at the level of the call. If the
; timer is stopped, the entry returns to the code after the values, and
; does not change a field. This has the same result as a PTEST in a
; window before every tick of the frame. The test reads one byte, so a
; tick comes either before it or after it. If the timer runs, PTEST
; tests it again in the window.
                .macro  PTESTO
                movea.w (a2),a1                 ; the control register
                move.b  (a1),d0
                and.b   3(a2),d0                ; the timer's bits
                bne.s   .run\~
                move.b  2(a2),d1                ; the length of the values
                ext.w   d1
                lea     4(a2,d1.w),a2
                jmp     (a2)
.run\~:
                .endm

; The test of PTEST in a row that resets the timer. The code of the
; frame has stopped the timer before the call. d0 is the control
; register from before that stop (ymxr_btold). A stopped timer has no
; tick, so the entry needs no window for the test.
                .macro  PTESTB
                and.b   3(a2),d0                ; the timer's bits
                bne.s   .ran\~
                move.b  2(a2),d1                ; the length of the values
                ext.w   d1
                lea     4(a2,d1.w),a2
                jmp     (a2)
.ran\~:         addq.l  #4,a2                   ; the values of the writer
                move.w  sr,-(sp)
                .endm

; A recut of a source that already runs on cnt (ymxr_brecut). The values
; are the address of the handler, its place at row F, L - F, its loop
; word, its loop cell and the place of the last row. If the running row
; is in the cut from F to L, the place stays there, and otherwise it
; moves to row F. The register and the vector stay as they are.
; ymxr_pnct also tests the timer, and has the values for that (PTEST)
; before the others. ymxr_pncr has the same values, for a row that
; resets the timer (PTESTB).
ymxr_pncr:      movea.l (sp)+,a2
                PTESTB
                bra.s   ymxr_pnc1
ymxr_pnct:      movea.l (sp)+,a2
                PTESTO
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                PTEST
                bra.s   ymxr_pnc1
ymxr_pnc:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
ymxr_pnc1:      movea.l (a2)+,a1
                .if     YMXR_PCREL
                move.w  TICKC_PTR(a1),d0
                sub.w   (a2)+,d0                ; the rows past row F
                cmp.w   (a2)+,d0
                bls.s   .in
                move.w  -4(a2),TICKC_PTR(a1)    ; row F
.in:            move.l  (a2)+,TICKC_CELL-2(a1)  ; the loop word and the cell
                .else
                move.l  TICKC_PTR(a1),d0
                sub.l   (a2)+,d0
                cmp.l   (a2)+,d0
                bls.s   .in
                move.l  -8(a2),TICKC_PTR(a1)
.in:            move.w  (a2)+,TICKC_CELL-2(a1)
                move.l  (a2)+,TICKC_CELL(a1)
                .endif
                move.w  (a2)+,TICKC_LASTP(a1)
                move.w  (sp)+,sr
                jmp     (a2)
                .endif

; Writes a handler of one row. The values are the address of the
; handler, a byte each for its register and its row, and the word
; address of the vector.
ymxr_pone:      movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                movea.l (a2)+,a1
                move.b  (a2)+,ONE_SEL(a1)
                move.b  (a2)+,ONE_VAL(a1)
                PAIM
; Writes the handler of one row of an effect (effect.S, _one). The
; values are a byte each for the register and the row. They go into the
; handler \one in bank 0, and the vector at \vector is aimed at it.
                .macro  PONE    one,vector
                movea.l (sp)+,a2
                move.w  sr,d0
                ori.w   #$0700,sr
                lea     \one-ymxr_bbase(a4),a1  ; past the reach of pc
                move.b  (a2)+,ONE_SEL(a1)
                move.b  (a2)+,ONE_VAL(a1)
                move.l  a1,\vector.w
                move.w  d0,sr
                jmp     (a2)
                .endm
ymxr_pone_effect0:
                PONE    ymxr_one0,$134
ymxr_pone_effect1:
                PONE    ymxr_one1,$110
ymxr_pone_effect2:
                PONE    ymxr_one2,$120
ymxr_pone_effect3:
                PONE    ymxr_one3,$114

ymxr_pnhalt:    moveq   #0,d5                   ; a halt
ymxr_pnh:       movea.l (sp),a1
                move.b  (a1)+,d3                ; the count
                moveq   #0,d4
                move.b  (a1)+,d4                ; the effect's offset
                move.l  a1,(sp)
                lea     ymxr_timers-ymxr_bbase(a4),a1
                adda.w  d4,a1                   ; the timer
                movea.w 2(a1),a2                ; the control register
                move.b  6(a1),d1                ; the select's bits
                move.b  (a2),d2
                and.b   d1,d2
                bne.s   ymxr_pnact
                rts

; Returns Z if the event has happened. For a halt, with 0 in d5, the
; select bits d1 of the control register at a2 must all be 0. For a
; switch, with another value in d5, the word at the hook's address a2
; must be d1, the one that the hook replaced. d2 is clobbered.
ymxr_pntest:    tst.b   d5
                bne.s   .switch
                move.b  (a2),d2
                and.b   d1,d2
                rts
.switch:        cmp.w   (a2),d1
                rts

; Makes an event at play (#473, decisions 1 and 28). It runs at level 7
; with the mask bit of the timer clear, so that a timeout of the timer
; is latched and does not interrupt. Before each run that comes before an
; arming, the level goes back to that of the call for a moment, and the
; ticks of the other timers come there.
;
; It runs the handler of the timer until the event has happened, at most
; 32 times. For each run it pushes the return address and the status
; register, as an interrupt does, and jumps to the handler to which the
; vector points. If the timer already has a latched tick, that tick is
; dropped. It is then the timeout of a run that was made too early, or
; the tick that is due, which is run now. If the timer has no latched
; tick, the run comes before its timeout, and d6 counts it.
;
; What follows depends on the event:
;
; - A halt leaves the timer stopped, with the value of the test as its
;   count, as a halt in a tick does (#473, decision 9).
; - For a switch, the installer does not write the stop, the count and
;   the select itself (ticks.S, INSTALL, _play), because the timer has
;   to keep its time. If timeouts of earlier runs are still to come, the
;   vector is aimed at the late routine of the effect (ymxr_late0 to
;   ymxr_late3). It returns from the timeouts of the runs before the
;   switch. At the timeout of the switch it makes the writes of the
;   installer, and aims the vector at the armed handler. The ticks then
;   come where the model has them. If the tick of the switch has already
;   come, the writes of the installer are made here.
; - For a switch at once, the installer makes its writes in the run,
;   before those of the frame. Before each run that comes before its
;   timeout, the timer is started again with the count that it reloads
;   (.now), as if the timeout came at the call. If the start does not
;   reset the timer, the timer goes on, and the next timeout is then a
;   period after the call. Otherwise it would be a second tick (#479).
; - ymxr_pnmake is the same with at most two runs. One run is for a tick
;   that comes a little later than in the model. If the start still waits
;   after two, the word that the hook replaced is written back, and the
;   writes of the installer are made here.
; - ymxr_pnpass is for the end of a pass, before an arming (ymxr_ptailn).
;   The event has happened if the word at a2 is d1. The first run comes
;   before the first test. The late routine then returns from the timeouts
;   of the runs, and makes one write, that of the vector.
; - ymxr_pnlast is for a halt before an arming.
;
; The last two are for ticks that come later than in the model, by less than
; a play call. That is at most three ticks at 8,000 a second, so they make at
; most five runs. A tick that the timer has lost does not come later, and so
; many runs for each of these would make the play call long.
;
; If a tick of the timer makes the event before a run, the event is left
; to that tick. Each call adds 1 to WS_NACT.
;
; The low byte of d5 is the kind: 0 for a halt, 1 for a switch, -1 for a
; switch at once, -2 for ymxr_pnmake and 2 for ymxr_pnpass. Bit 8 is set
; before an arming, for five runs, and the high word is then the status
; register of the play call. d3 is the value of the test, which
; ymxr_pnpass does not use. a1 is the entry of the effect in
; ymxr_timers, and d4 its offset. a2 and d1 are those for the test
; (ymxr_pntest). d0 to d3, a1 and a2 are clobbered.
ymxr_pnact:     addq.b  #1,WS_NACT(a0)
                movem.l d6-d7/a3/a5-a6,-(sp)
                moveq   #0,d6                   ; the runs whose timeout is to come
                move.b  d3,d7                   ; the test's value
                moveq   #31,d3
                lea     ymxr_pntab(pc),a3
                adda.w  d4,a3                   ; the effect's registers
                movea.w (a3),a5                 ; the pending register
                move.b  2(a3),d0
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                move.b  8(a5),-(sp)             ; the mask register, kept
ymxr_pnmask     equ     *                       ; (the rig: the writes of A)
                and.b   d0,8(a5)                ; the timer's bit clear
.again:         bsr.s   ymxr_pntest
                beq.s   .met
.next:          move.b  2(a3),d0
                not.b   d0
                and.b   (a5),d0                 ; the timer's tick latched
                beq.s   .ahead
ymxr_pndrop     equ     *                       ; (the rig: the acknowledge)
                move.b  2(a3),(a5)              ; and dropped
                tst.b   d6
                beq.s   .run                    ; the tick that came
                subq.b  #1,d6                   ; a run's timeout
                bra.s   .again
.ahead:
                addq.b  #1,d6
.run:           bset    #8,d6                   ; a run made
                pea     .ticked(pc)
                move.w  sr,-(sp)
                movea.w (a1),a5                 ; the vector
                move.l  (a5),-(sp)              ; the running handler
                movea.w (a3),a5
                rts
.ticked:        dbra    d3,.again
                bra.s   .out                    ; the bound
.met:           btst    #8,d6
                beq.s   .out                    ; the timer's tick made it
                tst.b   d5
                bne.s   .switch
                movea.w 4(a3),a6
ymxr_pnload     equ     *
                move.b  d7,(a6)                 ; a halt: the count reloaded
                bra.s   .done
.switch:
                bra.s   .done
.out:
.done:          move.b  2(a3),d0
                not.b   d0
                and.b   (sp)+,d0
ymxr_pnback     equ     *
                or.b    d0,8(a5)                ; the timer's bit as it was
                move.w  (sp)+,sr
                movem.l (sp)+,d6-d7/a3/a5-a6
                rts

; The other registers of each effect, beside those in ymxr_timers, in 8
; bytes: the pending register, the byte that drops the latched tick of
; the timer, the bits of the control register that a stop keeps, the
; data register, and with the deferred start the offset of the late
; routine of the effect from ymxr_pntab (ymxr_pnact).
                .macro  PNTAB   pend,drop,keep,data,late
                dc.w    \pend
                dc.b    \drop,\keep
                dc.w    \data
                dc.w    0
                .endm
ymxr_pntab:     PNTAB   $FA0B,$DF,$F0,$FA1F,ymxr_late0     ; Timer A
                PNTAB   $FA0D,$EF,$F0,$FA25,ymxr_late1     ; Timer D
                PNTAB   $FA0B,$FE,$F0,$FA21,ymxr_late2     ; Timer B
                PNTAB   $FA0D,$DF,$0F,$FA23,ymxr_late3     ; Timer C

; The late routine of each effect. ymxr_pnact aims the vector at it if
; it has run the tick of a switch before the timeout of the timer.
; ymxr_pnact first writes its values:
;
; - the number of timeouts left. The routine makes its writes at the
;   last one, and returns at once from the others;
; - the flags: bit 7 is set if the routine has to make the writes of the
;   installer, and bit 0 if it has to stop the timer first, for a start
;   that resets the timer;
; - the count;
; - the select, shifted;
; - the handler at which it aims the vector.
;
; The routine runs at the level of the timers. A tick of the other timer
; in a shared control register can therefore not come between its read
; and its write.
                .macro  LATE    name,ctrl,data,keep,ipr,bit,shared,vector
\{name}_v:      dc.b    0,0,0,0
                dc.l    0
\name:          move.l  a0,-(sp)
                lea     \{name}_v(pc),a0
                subq.b  #1,(a0)
                bne.s   \{name}_eoi             ; a run's timeout
                tst.b   1(a0)
                bpl.s   \{name}_vec
                btst    #0,1(a0)
                beq.s   \{name}_cnt
                andi.b  #\keep,\ctrl.w          ; the timer stopped
                move.b  #255-(1<<\bit),\ipr.w   ; and its latched tick dropped
\{name}_cnt:    move.b  2(a0),\data.w           ; the count
                .if     \shared
                move.w  d0,-(sp)
                move.b  \ctrl.w,d0              ; the other timer's bits kept
                and.b   #\keep,d0
                or.b    3(a0),d0
                tst.b   \data.w
                move.b  d0,\ctrl.w
                move.w  (sp)+,d0
                .else
                tst.b   \data.w
                move.b  3(a0),\ctrl.w           ; the select
                .endif
\{name}_vec:    move.l  4(a0),\vector.w         ; the armed handler
\{name}_eoi:
                .if     YMXR_AEOI=0
                move.b  #255-(1<<\bit),(\ipr+4).w
                .endif
                movea.l (sp)+,a0
                rte
                .endm

; The routines of the model, from ymxr_mtakek to ymxr_mtimes. They come before
; the routines for the lookup at play. The calls of copy.S in those go across
; the pad that the build writes after each piece.
;
; First the model at a timer change, which is pass 3b of #473. This is a
; row that writes the timer of a source that the model follows, or of
; source 0 after one, with a control byte, a count or a stop (effect.S,
; ETAKEK, ECOUNT and ETSTOP). Before the row makes its writes, the model
; calculates where the timer is at the play call of its frame, r
; (ymxr_mat). The record keeps this, with MARK_ROW in FX_MARK and the
; flags of the row in FX_ROWF. 4 is added to the high byte of WS_LEFT, so
; that the advance for frame r + 1 makes a pass. That pass follows the
; timer from there (ymxr_mnew).
;
; ymxr_mtake has the flags of the row in d0.b. If the model has already
; read the timer in this row, it only adds the flags. ymxr_mtakek reads
; the flags from bits 7 to 5 of the control byte d2: the select, the
; reset of the timer and the reset of the place. With the lookup it is
; called for every row without a start that gets to the control column
; (emits.S, ETAKEK). If the row does not set that column, it only
; resolves a start that the model has not read yet, with XN_START in
; FX_XN, at the rate with which it started (#473, decision 19;
; ymxr_bres).
;
; There is one shorter case: a row that resets both the timer and the
; place, with a select that is not 0, for a source that loops on an
; effect that defers a start. The model then follows the source as from
; a start (ymxr_mlfrom), without a read of the timer. With G this is a
; normal timer change. a3 is the record, and every register is kept.
ymxr_mtakek:
                .if     YMXR_MAP
                tst.b   d2
                bmi.s   .set
                cmp.b   #MARK_RECUTS,FX_MARK(a3)
                bne.s   .back
                tst.b   FX_XN(a3)
                bmi.w   ymxr_bres
.back:          rts
.set:
                .endif
                move.l  d0,-(sp)
                moveq   #-32,d0                 ; bits 7 to 5
                and.b   d2,d0
                bsr.s   ymxr_mtake
                move.l  (sp)+,d0
                rts

; For a count without a control byte (emits.S, ECOUNT), before the row
; writes it.
;
; For a source that loops there are two special cases. On an effect that
; does not defer a start, FX_MARK becomes 0, as in ymxr_mat. On one that
; does, with a running timer, the read of the timer is left to the pass
; of frame r + 1 (ymxr_mtread). The record stays as it is. Its mark and
; its count go into FX_FHALT, which is not used with such a mark, and
; FX_ROWF gets ROW_UNREAD.
;
; If a start is pending, this is a row for ymxr_mprow. Every other count
; is a normal timer change. d0 is clobbered.
ymxr_mtcount:
                btst    #3,FX_MARK(a3)
                beq.s   .row
                clr.b   FX_MARK(a3)
                rts
.row:           moveq   #ROW_COUNT,d0
ymxr_mtake:     cmp.b   #MARK_ROW,FX_MARK(a3)
                beq.s   .or
                btst    #5,FX_MARK(a3)          ; MARK_LATE
                beq.s   .read
                bsr.w   ymxr_mlate
.read:          movem.l d0-d7/a1-a2/a4-a5,-(sp)
                bsr.w   ymxr_mat
                movem.l (sp)+,d0-d7/a1-a2/a4-a5
                cmp.b   #MARK_ROW,FX_MARK(a3)
                bne.s   .out
.or:            or.b    d0,FX_ROWF(a3)
.out:           rts

; For a stop, which is a timer change with the flag ROW_STOP (effect.S,
; ETSTOP). a3 is the record, and FX_MARK is not 0.
;
; If the timer runs, the record stays as it is, and the stop is only
; noted: MARK_LATE is added to FX_MARK, FX_FHALT becomes r, the frame of
; the stop, FX_ROWF gets the select from before it, and the anchor is
; cleared. A stopped timer does not have an event, so the stop can wait.
; The first later row that reads the place or the count resolves it
; (ymxr_mlate). A start that resets the timer and the place replaces the
; record.
;
; A stop of a stopped timer leaves the record as it is. If the record
; has a list of recuts, or an earlier change in the same frame, this
; goes on to ymxr_mtake. d0 is clobbered.
ymxr_mtstop:    cmp.b   #MARK_LSWITCH,d0        ; halted, or stopped before
                bhi.s   .back                   ; this row
                cmp.b   #MARK_ROW,d0
                beq.s   .row
                .if     YMXR_MAP
                cmp.b   #MARK_RECUTS,d0
                beq.s   .row
                .endif
                or.b    #MARK_LATE,d0
                move.b  d0,FX_MARK(a3)
                move.b  FX_SELECT(a3),FX_ROWF(a3)
ymxr_mtlate     equ     *                       ; ymxr_pstop enters here
                move.l  WS_LEFT(a0),d0          ; r: minus the frames to the
                swap    d0                      ; next event, the low 24 bits
                ext.w   d0                      ; with the sign of bit 23
                swap    d0
                add.l   WS_NEXT(a0),d0
                move.l  d0,FX_FHALT(a3)
.back:          rts
.row:           moveq   #ROW_STOP,d0
                bra.s   ymxr_mtake

; Resolves a stop that ymxr_mtstop has noted, for a later row of the
; record a3. It calculates where the timer was at frame r, with the
; select from before the stop in FX_ROWF (ymxr_mat), and then makes the
; stop (ymxr_mnew). FX_MARK becomes MARK_STOP. In that time WS_NEXT is r
; and WS_LEFT is 0 frames, because ymxr_mat gets the frame from these.
; Every register is kept.
ymxr_mlate:     movem.l d0-d7/a1-a2/a4-a5,-(sp)
                move.l  WS_NEXT(a0),-(sp)
                move.l  WS_LEFT(a0),-(sp)
                move.b  FX_SELECT(a3),-(sp)
                bclr    #5,FX_MARK(a3)
                move.b  FX_ROWF(a3),FX_SELECT(a3)
                move.l  FX_FHALT(a3),WS_NEXT(a0)
                move.l  #$FF000000,WS_LEFT(a0)
                moveq   #ROW_STOP,d0
                bsr.w   ymxr_mat
                move.b  (sp)+,FX_SELECT(a3)
                cmp.b   #MARK_ROW,FX_MARK(a3)
                bne.s   .back                   ; not followed
                or.b    #ROW_STOP,FX_ROWF(a3)
                move.l  WS_NEXT(a0),d2
                addq.l  #1,d2
                movea.l a3,a2
                bsr.w   ymxr_mnew
.back:          move.l  (sp)+,WS_LEFT(a0)
                move.l  (sp)+,WS_NEXT(a0)
                movem.l (sp)+,d0-d7/a1-a2/a4-a5
                rts

; For a start of source d1 with a control byte d2 below $E0, on the
; record a3, with FX_MARK not 0 (emits.S, ETAKES; ymxr_banchor). Such a
; start keeps the period or the place of the timer. It is a timer change
; with the flag ROW_START, and bits 7 to 5 of the control column if the
; row sets that (ymxr_mtake).
;
; The model follows such a start in these cases:
;
; - the source plays once, so its loop cell is 0;
; - the source is a square or has one row, with tag -1 or -2, and the
;   running source plays once or the timer is stopped;
; - the effect defers a start (FX_DEFERS). It is then followed for every
;   source, because the switch of a deferred start also comes at the end
;   of a pass of a source that loops.
;
; In the other cases, FX_MARK becomes 0 after a source that loops, bit 3
; of FX_MARK. With the lookup, a list of recuts, or a start that the
; model has not read, ends with the select to which it resolves
; (ymxr_bres). The row reads that select, also if it writes another one
; (effect.S, .both; sync.S, ymxr_ssel).
;
; A source of two or three columns, or a counted one, has a tag from -3
; to -7 instead of the loop cell, and its loop cell in WS_WIDE (init.S).
; With the lookup, copy from frame has the tag -8 (copy.S). d0 is
; clobbered.
ymxr_mtakes:    btst    #5,FX_MARK(a3)          ; MARK_LATE
                beq.s   .read
                bsr.s   ymxr_mlate
.read:          move.w  d1,d0
                lsl.w   #3,d0
                tst.l   WS_SOURCES-4(a0,d0.w)   ; the loop cell, or a tag
                beq.s   .once
                cmp.l   #-3,WS_SOURCES-4(a0,d0.w)
                bgt.s   .small                  ; a cell, a square, one row
                .if     YMXR_MAP
                cmp.l   #-7,WS_SOURCES-4(a0,d0.w)
                blt.s   .other                  ; copy from frame (3.1.7)
                .endif
                add.w   #WS_WIDE-8,d0           ; the loop cell beside the
                tst.l   0(a0,d0.w)              ; tag
                bne.s   .other
.once:          moveq   #ROW_START,d0
                tst.b   d2
                bpl.w   ymxr_mtake
                moveq   #-32,d0                 ; bits 7 to 5
                and.b   d2,d0
                or.b    #ROW_START,d0
                bra.w   ymxr_mtake
.small:         tst.l   WS_SOURCES-4(a0,d0.w)
                bpl.s   .other                  ; a loop cell
                btst    #3,FX_MARK(a3)          ; a square or one row, after
                beq.s   .once                   ; a source that plays once
.other:         btst    #3,FX_MARK(a3)          ; a source that loops
                bne.s   .end
                .if     YMXR_MAP
                cmp.b   #MARK_RECUTS,FX_MARK(a3)
                beq.w   ymxr_bres
                .endif
                rts
.end:           clr.b   FX_MARK(a3)
                rts

; For a reader of the record a3 whose FX_MARK, \mark, is MARK_LOOP: sets
; the first row that the model follows. FX_FROM becomes FX_FIRST, since
; the start writes that after its mark, and FX_FSTOP becomes negative,
; so that ymxr_mrows looks for the marker of the source. With every
; other mark the two stay as they are. Every register is kept.
                .macro  MLFIRST mark
                cmp.b   #MARK_LOOP,\mark
                bne.s   .f\~
                move.l  FX_FIRST(a3),FX_FROM(a3)
                st      FX_FSTOP(a3)
.f\~:
                .endm

; Calculates where the timer of the record a3 is at the play call of
; frame r, which is the frame that is prepared. d0.b has the flags of
; the row. With the lookup, a list is resolved first (ymxr_bres).
;
; What the model follows determines a frame a, an offset O, the row P of
; tick 1, and J, the number of ticks to the one that ends the source or
; the pass. Tick i, from 1, comes O + i T after the play call of frame
; a.
;
; - FX_MARK 1 is a source that plays once, from its start in frame s. a
;   is s, FX_FSTART is s + 1, and O is 0. P is row F of the running cut
;   on shapes 4 to 10, and otherwise row 0. Tick J reads the row that
;   stops the timer: row L of the cut, or FX_FSTOP if WS_EARLY is set,
;   or R - 1.
; - FX_MARK 3 is a source that plays once, from a timer change.
;   FX_FSTART is a + 1, O is FX_FPH and FX_FPHF, and J and P come from
;   ymxr_mrow1.
; - MARK_SWITCH and MARK_LSWITCH begin at the anchor: a is FX_AS, O is
;   FX_AO and FX_AOF, P is FX_AR, and J is the number of ticks to row E
;   (ymxr_mend).
; - MARK_LOOP is the same as FX_MARK 1, and MARK_LROW the same as
;   FX_MARK 3, for a source that loops, bit 3 of FX_MARK. J is then the
;   number of ticks to E, the row whose tick ends a pass. MARK_LOOP uses
;   T for the select and the count in the record (.rate). A source that
;   loops is only followed through a start of another source
;   (ROW_START), or through every row on an effect that defers a start.
;   Any other row makes FX_MARK 0.
;
; k is the number of ticks before the play call of frame r. With Y = (r
; - a) L - O, it is Y over T, rounded up, less 1, or 0 if Y is 0 or
;   less.
;
; If k is below J, the timer runs. Its next tick comes phi after the
; play call, which is T - (Y mod T), or T - Y if k is 0. It reads row P
; + k. phi goes into FX_FPH and FX_FPHF, and the row into FX_FHALT, and
; bit 0 of FX_ROWF is set. For a source that loops, a k of J or more is
; in a later pass. The row is then P + k less RR, modulo the number of
; rows in the loop, E + 1 - RR, plus RR (ymxr_rem). With the deferred
; start, the number of passes that have ended goes into FX_APASS
; (ymxr_mpass).
;
; If the source has ended (MARK_DONE), or if k is J or more for a source
; that plays once, the timer is stopped at row P + J - 1, and FX_FPH
; gets the count from FX_KEY. With MARK_STOP it is at the place and the
; count that a row has left. A stop of a stopped timer leaves the record
; as it is.
;
; FX_MARK becomes 0 if the source is not the one that the model follows,
; or if it plays once and has been followed for 65,536 frames or more.
; With the deferred start, the row clears the anchor (FX_AOK), and an
; arming after it derives a new one (ymxr_manch). d0 to d7, a1, a2, a4
; and a5 are clobbered.
ymxr_mat:       move.b  d0,d7                   ; the flags
                move.b  FX_MARK(a3),d0
                beq.w   .back
                .if     YMXR_MAP
                cmp.b   #MARK_RECUTS,d0
                bne.s   .m
                bsr.w   ymxr_bres
                move.b  FX_MARK(a3),d0
                beq.w   .back
.m:
                .endif
                MLFIRST d0
                move.l  FX_FIRST(a3),d1
                cmp.l   FX_FROM(a3),d1
                bne.w   .off                    ; another source's start
                cmp.b   #MARK_STOP,d0
                beq.w   .stopped
                bclr    #4,d0                   ; MARK_DONE: halted
                beq.s   .live
                cmp.b   #ROW_STOP,d7            ; a stop of a halted timer
                beq.w   .back
.live:          cmp.b   #1,d0
                beq.s   .one
                cmp.b   #3,d0
                bne.w   .loop
.three:         bsr.w   ymxr_mrow1              ; J and P
                movea.l FX_FPH(a3),a4           ; O
                movea.w FX_FPHF(a3),a5
                bra.s   .at
.one:           moveq   #0,d5                   ; P
                cmp.b   #4,FX_SHAPE(a3)
                blt.s   .whole
                bsr.w   ymxr_mlast
                move.l  d0,d5
                bra.s   .j
.whole:         bsr.w   ymxr_mlastw
                tst.b   WS_EARLY(a0)
                beq.s   .j
                move.l  FX_FSTOP(a3),d0
                bmi.s   .j
                move.l  d0,d1
.j:             move.l  d1,d6                   ; J
                sub.l   d5,d6
                addq.l  #1,d6
                suba.l  a4,a4                   ; O 0
                suba.l  a5,a5
.at:            btst    #4,FX_MARK(a3)
                bne.s   .halted
                move.l  WS_LEFT(a0),d0          ; r: minus the frames to the
                swap    d0                      ; next event, the low 24 bits
                ext.w   d0                      ; with the sign of bit 23
                swap    d0
                add.l   WS_NEXT(a0),d0
                sub.l   FX_FSTART(a3),d0
                addq.l  #1,d0                   ; r - a
                cmp.l   #65535,d0
                bhi.w   .off
                bsr.w   ymxr_mtimes             ; (r - a) L: d1.d2
                move.l  a4,d3
                sub.w   a5,d2
                subx.l  d3,d1                   ; Y
                bmi.s   .early
                bne.s   .pos
                tst.w   d2
                beq.s   .early                  ; Y 0
.pos:           tst.w   d2
                bne.s   .yf
                subq.l  #1,d1                   ; Y less 1 where Y is whole
.yf:            moveq   #0,d4
                move.w  FX_T(a3),d4
                move.l  d1,d0                   ; k and the remainder: the
                clr.w   d0                      ; high word, then the low
                swap    d0
                divu    d4,d0
                move.w  d0,d3
                swap    d3
                move.w  d1,d0
                divu    d4,d0
                move.w  d0,d3                   ; k
                clr.w   d0
                swap    d0
                cmp.l   d6,d3
                bcc.w   .past
                add.l   d3,d5                   ; p = P + k
.phi:           sub.l   d0,d4
                subq.l  #1,d4                   ; phi
                neg.w   d2
                bra.s   .run
.early:         moveq   #0,d4                   ; k 0: phi = T - Y
                move.w  FX_T(a3),d4
                neg.w   d2
                negx.l  d1
                add.l   d1,d4
.run:           move.l  d4,FX_FPH(a3)
                move.w  d2,FX_FPHF(a3)
                move.l  d5,FX_FHALT(a3)
                moveq   #1,d0
                bra.s   .row
.halted:        add.l   d6,d5                   ; p = P + J - 1, and the count
                subq.l  #1,d5
                move.l  d5,FX_FHALT(a3)
                moveq   #0,d0
                move.b  FX_KEY+2(a3),d0
                bne.s   .c
                move.w  #256,d0
.c:             move.l  d0,FX_FPH(a3)
                moveq   #0,d0
                bra.s   .row
.stopped:       cmp.b   #ROW_STOP,d7
                beq.w   .back
                moveq   #0,d0
.row:           move.b  d0,FX_ROWF(a3)
                move.b  #MARK_ROW,FX_MARK(a3)
                addq.b  #4,WS_LEFT(a0)
.back:          rts
.off:           clr.b   FX_MARK(a3)
                rts
.loop:
                btst    #3,d0                   ; a source that loops
                beq.s   .off
                btst    #3,d7                   ; ROW_START
                beq.s   .off
.loops:         cmp.b   #MARK_LROW,d0
                beq.s   .lrow
                bsr.s   .rate
                beq.s   .off                    ; the timer stopped
                moveq   #0,d5                   ; P, as under FX_MARK 1
                cmp.b   #4,FX_SHAPE(a3)
                blt.s   .le
                bsr.w   ymxr_mlast
                move.l  d0,d5
.le:            movea.l a3,a2
                bsr.w   ymxr_mend               ; E, and RR into a2
                movea.l d1,a2
                move.l  d0,d1
                bra.w   .j
.lrow:          movea.l a3,a2                   ; a counting timer
                bsr.w   ymxr_mend               ; RR
                movea.l d1,a2
                bra.w   .three
; Sets FX_T to the period T for the select and the count in the record,
; and FX_KEY, as in ymxr_mone. Returns Z if the select is 0. d0, d1 and
; a1 are clobbered.
ymxr_mrate      equ     *
.rate:          move.l  (a3),d1
                and.l   #$FFFF00,d1
                cmp.l   FX_KEY(a3),d1
                beq.s   .lp
                move.l  d1,d0                   ; the select
                swap    d0
                and.w   #7,d0
                beq.s   .lr
                move.l  d1,FX_KEY(a3)
                moveq   #-1,d1                  ; none yet
                move.l  d1,FX_RLIM(a3)
                move.l  d1,FX_RQ(a3)
                add.w   d0,d0
                lea     ymxr_mpre-2(pc),a1
                move.w  (a1,d0.w),d0            ; the prescaler
                moveq   #0,d1
                move.b  FX_COUNT(a3),d1         ; the count, 0 for 256
                bne.s   .lc
                move.w  #256,d1
.lc:            mulu    d1,d0
                move.w  d0,FX_T(a3)
.lp:            moveq   #1,d0
.lr:            rts
.past:          btst    #3,FX_MARK(a3)
                beq.w   .halted
                movem.l d0/d4,-(sp)             ; a later pass: P + k past
                add.l   d5,d3                   ; RR modulo E + 1 - RR, E
                add.l   d6,d5                   ; P + J - 1
                move.l  a2,d4
                sub.l   d4,d3
                sub.l   d4,d5
                move.l  d5,d4
                bsr.w   ymxr_rem
                add.l   a2,d3
                move.l  d3,d5                   ; p
                movem.l (sp)+,d0/d4
                bra.w   .phi

; Returns row F of the running cut in d0, and the row that stops the
; timer in d1. With a cut from 1 to 127 on shapes 4 to 10, these are F
; and L of the cut. Otherwise they are 0 and R - 1 (ymxr_mlastw), where
; R is the number of rows of the source. a3 is the record, and a1 is
; clobbered.
ymxr_mlast:
                .if     YMXR_MAP
                moveq   #0,d1
                move.b  FX_CRUN(a3),d1
                beq.s   ymxr_mlastw
                cmp.b   #4,FX_SHAPE(a3)
                blt.s   ymxr_mlastw
                movea.l WS_TUNE(a0),a1
                adda.l  TF_CUTS(a1),a1
                lsl.w   #3,d1
                move.l  -6(a1,d1.w),d0          ; F
                move.l  -2(a1,d1.w),d1          ; L
                rts
                .endif
ymxr_mlastw:    moveq   #0,d0
                move.l  FX_ROWS(a3),d1
                cmp.b   #1,FX_SHAPE(a3)         ; the general handler, a
                bgt.s   .r                      ; square or one row: the
                movea.l FX_FIRST(a3),a1         ; header
                move.l  DT_ROWS-DT_PAYLOAD(a1),d1
.r:             subq.l  #1,d1
                rts

; Returns the first row of the running source of the record a3 in a1,
; with the header of the source before it. This is FX_FIRST. On shapes
; 2, 5 and 8, with two columns, it is the lower of FX_FIRST and
; FX_FIRST2, because the map of setNoiseA to setNoiseC lists the second
; column first (cut.S, ymxr_xhead). Every other register is kept.
ymxr_mhead:     move.w  d0,-(sp)
                movea.l FX_FIRST(a3),a1
                move.b  FX_SHAPE(a3),d0
                subq.b  #2,d0
                beq.s   .two
                subq.b  #3,d0
                beq.s   .two
                subq.b  #3,d0
                beq.s   .two
.back:          move.w  (sp)+,d0
                rts
.two:           cmpa.l  FX_FIRST2(a3),a1
                bls.s   .back
                movea.l FX_FIRST2(a3),a1
                bra.s   .back

; Returns J in d6 and P in d5 if the model follows the record a3 from a
; row or a resolve, with FX_MARK 3 or MARK_LROW. J is -FX_FSTOP.
;
; On shapes 4 to 10, P is the row at which the cut or the source ends,
; less J, plus 1. On the other shapes a marker before the last row can
; stop the timer, so P is the row that ymxr_mnew has kept complemented
; in FX_RLIM. d0, d1 and a1 are clobbered.
ymxr_mrow1:     move.l  FX_FSTOP(a3),d6
                neg.l   d6
                cmp.b   #4,FX_SHAPE(a3)
                blt.s   .kept
                bsr.s   ymxr_mlast
                move.l  d1,d5
                sub.l   d6,d5
                addq.l  #1,d5
                rts
.kept:          move.l  FX_RLIM(a3),d5
                not.l   d5
                rts


; Returns in d1 the row that stops the timer of the record a3 from the
; place d5, if WS_EARLY is set (ymxr_mnew). On entry d1 is R - 1
; (ymxr_mlast).
;
; It is the first row from d5 to R - 2 that has the marker, which is bit
; 7 in the column that the handler writes last (SPEC.md 3.2.2). If there
; is no such row, it is R - 1. It is also R - 1 for a counted source, a
; square and a source of one row, as in ymxr_mrows. d0 and a1 are
; clobbered.
ymxr_mstop:     moveq   #0,d0
                move.b  FX_SHAPE(a3),d0
                cmp.b   #3,d0
                bhi.s   .last                   ; counted, or a square
                movea.l FX_FIRST(a3),a1
                tst.b   d0
                beq.s   .col                    ; the general handler
                lsl.w   #2,d0                   ; the last column of two
                movea.l FX_FIRST-4(a3,d0.w),a1  ; or three
.col:           move.l  d1,d0
                sub.l   d5,d0                   ; the rows d5 to R - 2
                ble.s   .last
                adda.l  d5,a1
                subq.l  #1,d0
.row:           tst.b   (a1)+
                dbmi    d0,.row
                bmi.s   .found
                sub.l   #$10000,d0              ; the next 65,536 rows
                bpl.s   .row
.last:          rts
.found:         subq.l  #1,d1                   ; R - 2 less the rows after
                sub.l   d0,d1                   ; the marked one
                rts



; The pass after a timer change (ymxr_mscan). a2 is the record, and d2
; is n, the frame after that of the row. The flags of the row are in
; FX_ROWF:
;
; - bit 7: a select;
; - bit 6: the reset of the timer;
; - bit 5: the reset of the place;
; - bit 4: a count that is written to the timer;
; - bit 3: a start that keeps the period or the place (ymxr_mtakes);
; - bit 1: a stop;
; - bit 0: the timer ran at the row (ymxr_mat).
;
; The old prescaler comes from FX_KEY. The select and the count after
; the row are those of the record. The changes are made in the order of
; SPEC.md 4.3. c is the count at which a stopped timer is:
;
; - A stop of a running timer leaves c, which is phi over the old
;   prescaler, rounded up, and at least 1.
; - A reset with a select that is not 0 starts the timer at the row, and
;   the next tick comes T after its play call. With select 0 the timer
;   is stopped, and c is the count.
; - A select without the reset, on a running timer: select 0 stops it as
;   a stop does, the same select leaves phi as it is, and another select
;   multiplies phi by the new prescaler over the old.
; - A select without the reset, on a stopped timer: c is the count if
;   the row writes one. A select that is not 0 starts the timer at the
;   row, and the next tick comes the prescaler times c after its play
;   call.
; - A count alone on a stopped timer becomes c.
;
; The place then becomes row F of the running cut, if the row resets the
; place or if the place is outside the cut (ymxr_mlast). For a start,
; bit 3, the place is first reduced modulo R of the new source, and
; FX_FROM becomes its first row.
;
; If the timer runs, the model follows it from frame r. These fields are
; written:
;
; - FX_FSTART is n, and O is phi - T, where T is the period of the
;   select and the count;
; - FX_FSTOP is -J, where J is the row that stops the timer (ymxr_mlast,
;   and ymxr_mstop if WS_EARLY is set) less the place, plus 1;
; - FX_RLIM is the place, complemented. It is below 0, so ymxr_mone
;   reads it as no limit;
; - FX_KEY is the select and the count;
; - the halt is in frame n + q, where q is phi + (J - 1) T over L,
;   rounded down by the near rule (ymxr_mqn), or $7FFF0000 frames past
;   2^32 cycles;
; - FX_MARK is 3.
;
; For a source that loops, bit 2 of d7, J is the number of rows from the
; place to the last one of the pass. FX_MARK is then MARK_LROW, without
; a halt.
;
; If the timer is stopped, FX_MARK is MARK_STOP, with c in FX_FPH and
; the place in FX_FHALT.
;
; After a start of another source, FX_MARK becomes 0. Before the first
; start the source is the parked one (init.S). The timer then stays
; stopped at its place, and a row that starts it leaves FX_MARK 0. A
; select that starts a stopped timer at a count that a row has never
; written, so with c 0 (ymxr_minit), also leaves FX_MARK 0.
;
; With the deferred start, a start with bit 3 sets FX_APASS to 0, since
; the writer of the start sets the pass count to 0 (ymxr_paim). If a row
; has written the rate while a start was pending, so with FX_ARATE not
; 0, the count of the timer is that of FX_KEY until a row writes one
; (ymxr_mnewr). Every register is kept.
ymxr_mnew:
                movem.l d0-d7/a1-a5,-(sp)
                movea.l a2,a3
                movea.l d2,a4                   ; n
                move.b  FX_ROWF(a3),d7
                clr.b   FX_MARK(a3)
                move.l  FX_FIRST(a3),d0
                cmp.l   FX_FROM(a3),d0
                beq.s   .same
                btst    #3,d7
                beq.w   .out                    ; another source's start
.same:          moveq   #7,d0                   ; the old prescaler
                and.b   FX_KEY+1(a3),d0
                bsr.w   .pre
                move.l  d0,d6
                move.l  FX_FPH(a3),d4           ; phi or c
                move.w  FX_FPHF(a3),d3
                move.l  FX_FHALT(a3),d5         ; the place
                btst    #1,d7
                beq.s   .k
                bsr.w   .stop                   ; a stop
.k:             tst.b   d7
                bpl.w   .n
                moveq   #7,d0                   ; the select
                and.b   FX_SELECT(a3),d0
                btst    #6,d7
                beq.s   .sel
                bsr.w   .count                  ; the reset
                tst.b   d0
                beq.s   .load
                bsr.w   .pre
                mulu    d1,d0
                move.l  d0,d4
                moveq   #0,d3
                bset    #0,d7
                bra.w   .place
.load:          move.l  d1,d4
                bclr    #0,d7
                bra.w   .place
.sel:           btst    #0,d7
                beq.s   .rs
                tst.b   d0
                bne.s   .scale
                bsr.w   .stop                   ; select 0
                bra.w   .place
.scale:         moveq   #7,d1
                and.b   FX_KEY+1(a3),d1
                cmp.b   d1,d0
                beq.s   .place                  ; the same select
                bsr.w   .pre                    ; phi times the new
                move.w  d3,d2                   ; prescaler over the old
                mulu    d0,d2
                move.l  d4,d3
                move.w  d0,d1
                bsr.w   ymxr_mmul
                move.l  d2,d0
                clr.w   d0
                swap    d0
                add.l   d0,d3
                move.l  d3,d0
                clr.w   d0
                swap    d0
                divu    d6,d0
                move.w  d0,d4
                swap    d4
                move.w  d3,d0
                divu    d6,d0
                move.w  d0,d4
                move.w  d2,d0
                divu    d6,d0
                move.w  d0,d3
                bra.w   .place
.rs:            btst    #4,d7                   ; a stopped timer
                beq.s   .rs1
                bsr.w   .count
                move.l  d1,d4
.rs1:           tst.b   d0
                beq.s   .place
                tst.l   d4                      ; a count no row has written
                beq.w   .out
                bsr.w   .pre
                mulu    d4,d0
                move.l  d0,d4
                moveq   #0,d3
                bset    #0,d7
                bra.w   .place
.n:             btst    #4,d7                   ; a count alone
                beq.s   .place
                btst    #0,d7
                bne.s   .place
                bsr.w   .count
                move.l  d1,d4
.place:         btst    #3,d7                   ; a start (ymxr_mtakes): the
                beq.s   .cut                    ; place modulo R of the new
                bsr.w   ymxr_mlastw             ; source
                addq.l  #1,d1                   ; R
                cmp.l   d1,d5
                bcs.s   .cut
                cmp.l   #$FFFF,d1
                bhi.w   .out                    ; R past a word
                move.l  d5,d0
                clr.w   d0
                swap    d0
                divu    d1,d0                   ; the high word, then the low
                move.w  d5,d0
                divu    d1,d0
                clr.w   d0
                swap    d0
                move.l  d0,d5
.cut:           lea     ymxr_park(pc),a1        ; before the first start
                cmpa.l  FX_FIRST(a3),a1
                bne.s   .cuts
                btst    #0,d7
                beq.w   .stopped
                bra.w   .out
.cuts:          bsr.w   ymxr_mlast              ; F and the last row
                btst    #5,d7
                bne.s   .first
                cmp.l   d0,d5
                blt.s   .first
                cmp.l   d1,d5
                ble.s   .in
.first:         move.l  d0,d5
.in:            btst    #0,d7
                beq.w   .stopped
                bsr.w   ymxr_mhead
                move.l  DT_REPEAT-DT_PAYLOAD(a1),d0
                cmp.l   DT_ROWS-DT_PAYLOAD(a1),d0
                beq.s   .ends
                bset    #2,d7                   ; a source that loops
                bra.s   .j
.ends:          tst.b   WS_EARLY(a0)
                beq.s   .j
                bsr.w   ymxr_mstop
.j:             sub.l   d5,d1                   ; J
                addq.l  #1,d1
                movea.l d1,a5
                moveq   #7,d0                   ; T
                and.b   FX_SELECT(a3),d0
                bsr.w   .pre
                bsr.w   .count
                mulu    d1,d0
                move.w  d0,FX_T(a3)
                move.l  d4,d1                   ; O
                sub.l   d0,d1
                move.l  d1,FX_FPH(a3)
                move.w  d3,FX_FPHF(a3)
                move.l  a4,FX_FSTART(a3)
                move.l  (a3),d1                 ; the key
                and.l   #$FFFF00,d1
                move.l  d1,FX_KEY(a3)
                moveq   #-1,d1
                move.l  d1,FX_RQ(a3)
                not.l   d5                      ; the place, below 0: no R
                move.l  d5,FX_RLIM(a3)          ; of ymxr_mone
                move.l  a5,d1
                neg.l   d1
                move.l  d1,FX_FSTOP(a3)         ; -J
                move.l  FX_FIRST(a3),FX_FROM(a3)
                btst    #2,d7
                bne.s   .loops                  ; without a halt
                move.l  a5,d3                   ; phi + (J - 1) T
                subq.l  #1,d3
                move.w  d0,d1
                bsr.w   ymxr_mmul
                bcs.s   .far
                add.l   d4,d3
                bcs.s   .far
                move.l  d3,d5                   ; D and its fraction
                move.w  FX_FPHF(a3),d6
                bsr.w   ymxr_mqn
                tst.l   d0
                bne.s   .hs
                bsr.w   ymxr_mqf
.hs:            move.l  a3,d1
                bsr.w   ymxr_mhset
                bra.s   .h
.far:           move.l  #$7FFF0000,d3
.h:             add.l   a4,d3                   ; the halt
                move.l  d3,FX_FHALT(a3)
                move.b  #3,FX_MARK(a3)
                bra.s   .out
.loops:         move.b  #MARK_LROW,FX_MARK(a3)
                bra.s   .out
.stopped:       move.b  #MARK_STOP,FX_MARK(a3)
                move.l  d4,FX_FPH(a3)
                move.l  d5,FX_FHALT(a3)
                move.l  FX_FIRST(a3),FX_FROM(a3)
.out:           movem.l (sp)+,d0-d7/a1-a5
                rts
.pre:           add.w   d0,d0                   ; the select's prescaler
                lea     ymxr_mpre-2(pc),a1
                move.w  (a1,d0.w),d0
                rts
.count:         moveq   #0,d1                   ; the count
                move.b  FX_COUNT(a3),d1
                bne.s   .cr
                move.w  #256,d1
.cr:            rts
.stop:          btst    #0,d7                   ; c: phi over the old
                beq.s   .sr                     ; prescaler rounded up, at
                tst.w   d3                      ; least 1
                beq.s   .s0
                addq.l  #1,d4
.s0:            add.l   d6,d4
                subq.l  #1,d4
                divu    d6,d4
                swap    d4
                clr.w   d4
                swap    d4
                bne.s   .s1
                moveq   #1,d4
.s1:            moveq   #0,d3
                bclr    #0,d7
.sr:            rts

; Multiplies d3.l by d1.w into d3.l, with one multiplication if d3 is a
; word. Returns CS if the product is 2^32 or more. d0 is clobbered.
ymxr_mmul:      move.l  d3,d0
                swap    d0
                tst.w   d0
                bne.s   .high
                mulu    d1,d3
                rts
.high:          mulu    d1,d0
                swap    d0
                tst.w   d0
                bne.s   .far
                mulu    d1,d3
                add.l   d0,d3
                rts
.far:           ori.b   #1,ccr
                rts

; Follows a start in frame n - 1 of a source that plays once, in a row
; that resets the timer and the place. a2 is the record (ymxr_mfol).
; With the lookup this is called at the first read, and n is then s + 1
; in FX_FSTART (ymxr_bres).
;
; FX_T is T, the prescaler times the count. R is the number of ticks up
; to the one that stops the timer:
;
; - That tick reads row R - 1 of the source. If WS_EARLY is set, it can
;   be a marker before that row (ymxr_mrows, which reads FX_FSTOP if
;   FX_FROM is the first row of the source). R is then the number of
;   that row plus 1.
; - With a cut from 1 to 127 the counted kind stops at row L. R is then
;   L - F + 1, and FX_FSTOP becomes negative.
;
; The tick comes D = R T after the play call of the start. The halt is
; in the first frame whose play call comes after it, n + q, where q is D
; over L, rounded down (ymxr_mfq).
;
; FX_T, FX_RLIM, FX_RQ and FX_Q can be used again as long as the select
; and the count are those of FX_KEY. An R of at most FX_RLIM halts in
; frame n, and an R equal to FX_RQ halts in frame n + FX_Q. Neither
; needs D. If WS_EARLY is clear, init writes a nop in place of the
; branch to the test of the marker (ymxr_minit).
;
; The routine has two ends:
;
; - It jumps to a5 with q in d3.l, and with the first row of the source
;   in FX_FROM.
; - It jumps to a4 if there is no halt to come. If the timer is stopped
;   after the row, FX_MARK is then 0. If the halt is in frame n, the
;   select is then 0, and FX_MARK is MARK_DONE + 1.
;
; If D is 2^32 cycles or more, which is at least 1,747 seconds, q is
; $7FFF0000 frames, as in ymxr_mfq, and the select stays as it is. Only
; a source of one column with more than 83,886 rows at the longest
; period has such a D (SPEC.md 8.8).
;
; If G is not 0, q comes from the near rule (ymxr_mnear). The bit of the
; record in WS_NEARH is set if the halt is near the start of its frame,
; and otherwise cleared. FX_RLIM and FX_RQ only keep an R whose halt is
; not near (#473, decision 1). d0, d1, d3 and a1 are clobbered.
ymxr_mone:      tst.b   WS_NEARH(a0)
                beq.s   .key0
                move.l  a2,d1
                bsr.w   ymxr_meff
                bclr    d1,WS_NEARH(a0)
.key0:          move.l  (a2),d0                 ; the select and the count
                and.l   #$FFFF00,d0             ; against FX_KEY
                cmp.l   FX_KEY(a2),d0
                bne.s   .key
.rows:          movea.l FX_FIRST(a2),a1         ; R in the header of the
                tst.b   FX_SHAPE(a2)            ; general handler's source
                bne.s   .shaped
                move.l  DT_ROWS-DT_PAYLOAD(a1),d3
ymxr_mrow       equ     *                       ; bra.s .marker where
.last:          nop                             ; WS_EARLY is set (ymxr_minit)
.lim:           cmp.l   FX_RLIM(a2),d3
                ble.s   .now                    ; at most FX_RLIM
                cmp.l   FX_RQ(a2),d3
                bne.s   .full
                move.l  a1,FX_FROM(a2)          ; FX_RQ
                moveq   #0,d3
                move.b  FX_Q(a2),d3
                jmp     (a5)
.now:           clr.b   FX_SELECT(a2)           ; the halt in frame n, which
                move.l  FX_FIRST(a2),FX_FROM(a2)    ; the record keeps
                move.b  #MARK_DONE+1,FX_MARK(a2)    ; (ymxr_mat)
                jmp     (a4)
.off:           clr.b   FX_MARK(a2)
                jmp     (a4)
.key:           moveq   #7,d1                   ; T for the new key: the
                and.b   FX_SELECT(a2),d1        ; prescaler times the count
                beq.s   .off                    ; the timer stopped
                move.l  d0,FX_KEY(a2)
                moveq   #-1,d0                  ; none yet
                move.l  d0,FX_RLIM(a2)
                move.l  d0,FX_RQ(a2)
                moveq   #0,d0
                add.w   d1,d1
                lea     ymxr_mpre-2(pc),a1
                move.w  (a1,d1.w),d1            ; the prescaler
                move.b  FX_COUNT(a2),d0         ; the count, 0 for 256
                bne.s   .count
                move.w  #256,d0
.count:         mulu    d0,d1
                move.w  d1,FX_T(a2)
                bra.s   .rows
.shaped:        move.l  FX_ROWS(a2),d3
                .if     YMXR_MAP
                tst.b   FX_CRUN(a2)
                bne.w   .cut
                .endif
                bra.s   .last
ymxr_mmarker    equ     *
.marker:        subq.l  #1,d3                   ; R - 1, or a marker before
                bsr.w   ymxr_mrows              ; it
                movea.l FX_FIRST(a2),a1
                move.l  d3,FX_FSTOP(a2)
                move.l  a1,FX_FROM(a2)
                addq.l  #1,d3
                bra.w   .lim
.full:          move.l  a1,FX_FROM(a2)
                movea.l d3,a1                   ; R
                moveq   #0,d1
                move.w  FX_T(a2),d1
                move.l  d3,d0                   ; D = R T
                swap    d0
                tst.w   d0
                beq.s   .word
                mulu    d1,d0
                swap    d0
                tst.w   d0
                bne.s   .far                    ; 2^32 cycles or more
                mulu    d1,d3
                add.l   d0,d3
                bcc.s   .tq
.far:           move.l  #$7FFF0000,d3
                jmp     (a5)
.word:          mulu    d1,d3
.tq:            tst.w   WS_G(a0)
                bne.w   .near
                moveq   #0,d0                   ; q, D over L rounded down: a
                move.w  WS_LW(a0),d0            ; whole L below 65,536
                beq.s   .slow                   ; divides D
                cmp.l   d0,d3
                bcs.s   .rlim                   ; D below L
                move.l  d3,d1
                divu    d0,d1
                bvs.s   .mfq
                moveq   #0,d3
                move.w  d1,d3
                bra.s   .rq
.slow:          cmp.l   WS_L(a0),d3
                bcs.s   .rlim                   ; D below L
.mfq:           move.l  a1,-(sp)                ; and otherwise ymxr_mfq
                bsr.w   ymxr_mfq
                movea.l (sp)+,a1
                tst.l   d3
                beq.s   .rlim
.rq:            cmp.l   #255,d3                 ; R and q, the last so far,
                bhi.s   .later                  ; where q is a byte
                move.l  a1,FX_RQ(a2)
                move.b  d3,FX_Q(a2)
.later:         jmp     (a5)
.rlim:          move.l  a1,FX_RLIM(a2)          ; the largest R so far
                bra.w   .now
.near:          move.l  a1,-(sp)                ; R
                bsr.w   ymxr_mqn
                movea.l (sp)+,a1
                tst.l   d0
                beq.s   .nf
                move.l  a2,d1                   ; near the start of its frame
                bsr.w   ymxr_mhset
                tst.l   d3
                bne.s   .later
                bra.w   .now
.nf:            tst.l   d3
                beq.s   .rlim
                bra.w   .rq
                .if     YMXR_MAP
.cut:           cmp.b   #4,FX_SHAPE(a2)         ; under a cut 1 to 127 the
                blt.w   .last                   ; counted kind, from row F to
                moveq   #0,d1                   ; the tick that reads row L:
                move.b  FX_CRUN(a2),d1          ; R is L - F + 1 (cut.S)
                movea.l WS_TUNE(a0),a1
                adda.l  TF_CUTS(a1),a1
                lsl.w   #3,d1
                move.l  -2(a1,d1.w),d3          ; L
                sub.l   -6(a1,d1.w),d3          ; less F
                addq.l  #1,d3
                movea.l FX_FIRST(a2),a1
                st      FX_FSTOP(a2)            ; below 0: ymxr_mrows scans
                bra.w   .lim
                .endif

; The prescaler of each select, 1 to 7.
ymxr_mpre:      dc.w    4,10,16,50,64,100,200

; Returns in d3.l the row whose tick stops the timer, for a start at row
; 0 of the source of the record a2, if WS_EARLY is set (ymxr_mone). On
; entry d3.l is R - 1 and a1 is FX_FIRST.
;
; For a counted source it is R - 1. For every other source it is the
; first row that has the marker, in the column that the handler writes
; last (SPEC.md 3.2.2). This is FX_FSTOP, without a scan, if the model
; has followed the same source before and FX_FSTOP is 0 or more. A start
; with a cut, the list of recuts and its resolve write a negative
; FX_FSTOP (ymxr_mone, ymxr_bfol, ymxr_bres), and init writes 0 into
; FX_FROM. d0.w is kept. d1 and a1 are clobbered.
ymxr_mrows:     moveq   #0,d1
                move.b  FX_SHAPE(a2),d1
                cmp.b   #3,d1
                bhi.s   .done                   ; counted
                tst.b   d1
                beq.s   .marked                 ; the general handler
                lsl.w   #2,d1                   ; two or three columns: the
                movea.l FX_FIRST-4(a2,d1.w),a1  ; place of the last
.marked:        move.l  FX_FIRST(a2),d1
                cmp.l   FX_FROM(a2),d1
                bne.s   .scan
                move.l  FX_FSTOP(a2),d3
                bmi.s   .scan
.done:          rts
.scan:          move.l  a1,-(sp)                ; row 0
                move.l  a1,d1
                btst    #0,d1
                beq.s   .even
                tst.b   (a1)+                   ; at an odd address, alone
                bmi.s   .found
.even:          move.l  #$80808080,d3           ; the marker of four rows a
.long:          move.l  (a1)+,d1                ; read
                and.l   d3,d1
                beq.s   .long
                subq.l  #4,a1
.byte:          tst.b   (a1)+
                bpl.s   .byte
.found:         move.l  a1,d3
                sub.l   (sp)+,d3
                subq.l  #1,d3
                rts

; Returns q in d3.l for D cycles in d3.l, where D is L or more
; (ymxr_mone). q is D over L, rounded down. It is the number of frames
; from the play call of frame n to the first play call after a tick that
; comes D cycles after the play call of frame n - 1.
;
; If L is a whole number below 65,536, it is in d0.l. One division is
; then enough if the high word of D is below L. Otherwise there are two:
; the high word of D, and then the remainder with the low word of D.
;
; If not, d0.l is 0. q0 is then D over L + 1, rounded down, where D and
; the divisor are halved until the divisor is a word, and the divisor is
; rounded up. q0 is at most q. From q0 up, q is the last m for which m
; L, in 1/65,536 of a cycle, is at most D. If D is within L + 1 of 2^32,
; or if q0 is 65,535 or more, the result is $7FFF0000 frames, and the
; select stays as it is. d0, d1 and a1 are clobbered.
ymxr_mfq:       tst.w   d0
                beq.s   .slow
                move.l  d3,d1                   ; D's high word over L, then
                clr.w   d1                      ; the remainder and D's low
                swap    d1                      ; word
                cmp.w   d0,d1
                bcs.s   .one
                divu    d0,d1
                movea.w d1,a1
                move.w  d3,d1
                divu    d0,d1
                move.w  a1,d3
                swap    d3
                move.w  d1,d3
                rts
.one:           move.l  d3,d1                   ; a quotient below 65,536
                divu    d0,d1
                moveq   #0,d3
                move.w  d1,d3
                rts
.slow:          movea.l d3,a1                   ; D
                move.l  WS_L(a0),d0
                addq.l  #1,d0                   ; L + 1, and D + L + 1 below
                move.l  d3,d1                   ; 2^32, above each m L the
                add.l   d0,d1                   ; steps reach
                bcs.s   .far
                move.l  d3,d1
.half:          cmp.l   #$FFFF,d0
                bls.s   .div
                lsr.l   #1,d1
                addq.l  #1,d0
                lsr.l   #1,d0
                bra.s   .half
.div:           divu    d0,d1                   ; q0
                bvs.s   .far
                addq.w  #1,d1                   ; m, q0 + 1
                bcs.s   .far
                moveq   #0,d0
                move.w  d1,d0
                move.l  d2,-(sp)                ; m L: d1 its cycles and d3.w
                bsr.s   ymxr_mtimes             ; its fraction
                move.w  d2,d3
                move.l  (sp)+,d2
.up:            cmp.l   a1,d1                   ; m L at most D: m one more
                bhi.s   .last
                bcs.s   .next
                tst.w   d3
                bne.s   .last
.next:          addq.l  #1,d0
                add.w   WS_LF(a0),d3
                bcc.s   .whole
                addq.l  #1,d1
.whole:         add.l   WS_L(a0),d1
                bra.s   .up
.last:          subq.l  #1,d0
                move.l  d0,d3
                rts
.far:           move.l  #$7FFF0000,d3
                rts

; Returns the length of r frames, with r below 65,536 in d0.l: the
; cycles in d1.l and the fraction in d2.w. The fraction is 0 if WS_LW is
; L, a whole word. d3 is clobbered.
ymxr_mtimes:    moveq   #0,d2
                move.w  WS_LW(a0),d1            ; L where it is a whole word
                beq.s   .part
                mulu    d0,d1
                rts
.part:          move.w  WS_LF(a0),d2
                move.l  WS_L(a0),d1
                swap    d1
                tst.w   d1
                bne.s   .long
                swap    d1
                mulu    d0,d1                   ; r times L, a word
                bra.s   .fraction
.long:          mulu    d0,d1                   ; r times L's high word
                swap    d1
                clr.w   d1
                move.w  WS_L+2(a0),d3
                mulu    d0,d3                   ; and its low word
                add.l   d3,d1
.fraction:      mulu    d0,d2                   ; and the fraction
                move.l  d2,d3
                clr.w   d3
                swap    d3
                add.l   d3,d1
                rts

                .if     YMXR_MAP
; Writes an instance of the general lookup kind (lookup_start.S,
; ymxr_lstart). The values are the address of the instance, its page
; byte and its register, each in the low byte of a word, its place at
; row 0, its loop word, its loop cell and the word address of the
; vector. If \row is 1, the row d3 is added to the place.
                .macro  PLK     row
                movea.l (a2)+,a1
                move.w  (a2)+,d0
                move.b  d0,LK_PAGE(a1)          ; the page byte
                move.w  (a2)+,d0
                move.b  d0,LK_SEL(a1)
                .if     YMXR_PCREL
                .if     \row
                move.w  (a2)+,d0
                add.w   d3,d0
                move.w  d0,LK_PTR(a1)
                .else
                move.w  (a2)+,LK_PTR(a1)
                .endif
                move.l  (a2)+,LK_CELL-2(a1)     ; the loop word and the cell
                .else
                .if     \row
                move.l  (a2)+,d0
                add.l   d3,d0
                move.l  d0,LK_PTR(a1)
                .else
                move.l  (a2)+,LK_PTR(a1)
                .endif
                move.w  (a2)+,LK_CELL-2(a1)
                move.l  (a2)+,LK_CELL(a1)
                .endif
                PAIM
                .endm
ymxr_pk:        movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                bsr.w   ymxr_prow
                PLK     1
ymxr_pk0:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                PLK     0

; Writes a lookup instance (lookup_start.S, ymxr_lstart). The values
; are:
;
; - the offset of the descriptor of its kind (lookup_kinds.S,
;   ymxr_kinds) from ymxr_bbase, which is in a4;
; - the address of the instance;
; - its page byte, in the low byte of a word. The high byte is the
;   coarse register if a tick begins with the write before the handler
;   (ticks.S, TSAFE), and otherwise 0. The vector then has the address
;   of that write;
; - the loop word;
; - the place of the last row, if the kind counts;
; - for each column, in the order of the descriptor: its register in the
;   low byte of a word, its place at row 0 and its loop cell;
; - the word address of the vector.
;
; The offsets in the descriptor place each value in the instance. One
; writer can therefore write all ten kinds, although their columns are
; at irregular distances.
;
; If \row is 1, the row d2 is added to each place. The place of the last
; row is R - 1 past the first place at row 0 for every row. \arm is 1 in
; a writer of an armed start, which ends at ymxr_parmt and does not aim
; the vector.
                .macro  PLOOK   row,arm
                move.w  (a2)+,d3                ; the descriptor
                movea.l (a2)+,a1                ; the instance
                move.w  KD_PAGE(a4,d3.w),d0
                move.w  (a2)+,d1
                move.b  d1,(a1,d0.w)            ; the page byte
                move.w  d1,-(sp)                ; and the coarse register
                move.w  KD_CELLS(a4,d3.w),d1    ; the first loop cell
                move.w  (a2)+,-2(a1,d1.w)       ; the loop word
                move.w  KD_LASTP(a4,d3.w),d0
                beq.s   .cols\~
                move.w  (a2)+,(a1,d0.w)         ; the last row's place
.cols\~:        move.w  KD_COLS(a4,d3.w),d4     ; the columns less 1
.col\~:         move.w  KD_SEL(a4,d3.w),d0
                move.w  (a2)+,d5
                move.b  d5,(a1,d0.w)            ; the register
                move.w  KD_PTR(a4,d3.w),d0
                .if     YMXR_PCREL
                .if     \row
                move.w  (a2)+,d5
                add.w   d2,d5
                move.w  d5,(a1,d0.w)            ; the place
                .else
                move.w  (a2)+,(a1,d0.w)
                .endif
                move.w  (a2)+,(a1,d1.w)         ; the loop cell
                .else
                .if     \row
                move.l  (a2)+,d5
                add.l   d2,d5
                move.l  d5,(a1,d0.w)
                .else
                move.l  (a2)+,(a1,d0.w)
                .endif
                move.l  (a2)+,(a1,d1.w)
                .endif
                add.w   #CELL_STRIDE,d1
                addq.w  #4,d3                   ; the next column's offsets
                dbra    d4,.col\~
                move.b  (sp)+,d0                ; the coarse register, or 0
                beq.s   .even\~
                move.b  d0,WSAFE_SEL(a1)
                subq.l  #WSAFE,a1
.even\~:
                .if     \arm
                bra.w   ymxr_parmt
                .else
                PAIM
                .endif
                .endm
; ymxr_plk is for a start or a recut with a cut from 1 to 127 (cut.S) on
; a counted lookup kind. After the call come the values that ymxr_prow
; reads, F and L as longs (ymxr_pcut), and the values of ymxr_pl, with
; each place at row F.
ymxr_plk:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                bsr.w   ymxr_prow
                bsr.w   ymxr_pcut
                bra.s   ymxr_pl1
ymxr_pl:        movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                bsr.w   ymxr_prow
ymxr_pl1:       move.l  d3,d2                   ; the row
                PLOOK   1,0
ymxr_pl0:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                PLOOK   0,0

; Recuts the counted kind that already runs. Its registers, its page
; byte and the vector stay as they are (cut.S, ymxr_recut). The values
; after the call are the offset of the descriptor of the kind from
; ymxr_bbase, the address of the handler, the loop word, the place of
; the last row, L - F, which is a word with YMXR_PCREL and otherwise a
; long, and for each column, in the order of the descriptor, its place
; at row F and its loop cell.
;
; The number of rows past F comes from the place of the first column, at
; TICK_PTR. If its row is from F to L, the places move by that number of
; rows, and otherwise they go to row F. ymxr_pxkt also tests the timer,
; and has the values for that (PTEST) before the others. ymxr_pxkr has
; the same values, for a row that resets the timer (PTESTB).
ymxr_pxkr:      movea.l (sp)+,a2
                PTESTB
                bra.s   ymxr_pxk1
ymxr_pxkt:      movea.l (sp)+,a2
                PTESTO
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                PTEST
                bra.s   ymxr_pxk1
ymxr_pxk:       movea.l (sp)+,a2
                move.w  sr,-(sp)
                ori.w   #$0700,sr
ymxr_pxk1:      move.w  (a2)+,d3                ; the descriptor
                movea.l (a2)+,a1                ; the handler
                move.w  KD_CELLS(a4,d3.w),d1    ; the first loop cell
                move.w  (a2)+,-2(a1,d1.w)       ; the loop word
                move.w  KD_LASTP(a4,d3.w),d0
                move.w  (a2)+,(a1,d0.w)         ; the last row's place
                .if     YMXR_PCREL
                move.w  (a2)+,d4                ; L - F
                move.w  TICK_PTR(a1),d2
                sub.w   (a2),d2                 ; less the place at row F
                cmp.w   d4,d2
                .else
                move.l  (a2)+,d4
                move.l  TICK_PTR(a1),d2
                sub.l   (a2),d2
                cmp.l   d4,d2
                .endif
                bls.s   .cols
                moveq   #0,d2
.cols:          move.w  KD_COLS(a4,d3.w),d4     ; the columns less 1
.col:           move.w  KD_PTR(a4,d3.w),d0
                .if     YMXR_PCREL
                move.w  (a2)+,d5
                add.w   d2,d5
                move.w  d5,(a1,d0.w)            ; the place
                move.w  (a2)+,(a1,d1.w)         ; the loop cell
                .else
                move.l  (a2)+,d5
                add.l   d2,d5
                move.l  d5,(a1,d0.w)
                move.l  (a2)+,(a1,d1.w)
                .endif
                add.w   #CELL_STRIDE,d1
                addq.w  #4,d3                   ; the next column's offsets
                dbra    d4,.col
                move.w  (sp)+,sr
                jmp     (a2)

                .endif

; Writes the control register that Timers C and D share, at level 7. The
; mask of PCD keeps the bits of the other timer, and the select is or'ed
; in. The select is the low byte of the word after the call. ymxr_pcdd
; writes the select of Timer D, and ymxr_pcdc that of Timer C. d0 keeps
; the status register.
                .macro  PCD     keep,data
                movea.l (sp)+,a2
                move.w  sr,d0
                ori.w   #$0700,sr
                move.b  $FFFFFA1D.w,d1
                and.b   #\keep,d1
                or.b    1(a2),d1
                tst.b   \data.w
                move.b  d1,$FFFFFA1D.w
                move.w  d0,sr
                jmp     2(a2)
                .endm
ymxr_pcdd:      PCD     $F0,$FFFFFA25
ymxr_pcdc:      PCD     $0F,$FFFFFA23

; Writes the select of Timer A or B, after a read of the data register
; (effect.S, _sel). The select is the low byte of the word after the call,
; as with ymxr_pcdd.
                .macro  PCA     data,ctrl
                movea.l (sp)+,a2
                tst.b   \data.w
                move.b  1(a2),\ctrl.w
                jmp     2(a2)
                .endm
ymxr_pcda:      PCA     $FFFFFA1F,$FFFFFA19
ymxr_pcdb:      PCA     $FFFFFA21,$FFFFFA1B

; Writes the count and the select of Timer C or D at level 7, for a timer
; that may be running (effect.S, .both). The byte after the call is the
; select, at its place in the register, and the next one is the count.
; For Timers A and B the code of the frame has these writes itself
; (emits.S, ERATE).
                .macro  PRD     keep,data
                movea.l (sp)+,a2
                moveq   #\keep-(2*(\keep&$80)),d1
                move.w  sr,d0
                move.w  #$2700,sr
                and.b   $FFFFFA1D.w,d1
                or.b    (a2)+,d1
                move.b  (a2)+,\data.w
                tst.b   \data.w
                move.b  d1,$FFFFFA1D.w
                move.w  d0,sr
                jmp     (a2)
                .endm
                PIECE   rate1_3
ymxr_prdd:      PRD     $F0,$FFFFFA25
                ENDPIECE rate1_3
                PIECE   rate3_3
ymxr_prdc:      PRD     $0F,$FFFFFA23
                ENDPIECE rate3_3

; ---------------------------------------------------------------- the model


; Moves the frame a of the record a2, whose source loops, to frame n - 1.
; n is in d2. The model reads the timer at the play call of that frame
; (ymxr_mat), and follows it from there with MARK_LROW (ymxr_mnew), as
; for a row that leaves the timer as it is. Every register is kept.
ymxr_mmove:     movem.l d0-d7/a1-a5,-(sp)
                move.l  WS_NEXT(a0),-(sp)
                move.l  WS_LEFT(a0),-(sp)
                movea.l a2,a3
                subq.l  #1,d2
                move.l  d2,WS_NEXT(a0)
                move.l  #$FF000000,WS_LEFT(a0)
                moveq   #ROW_START,d0           ; for every effect
                bsr.w   ymxr_mat
                move.l  (sp)+,WS_LEFT(a0)
                move.l  (sp)+,WS_NEXT(a0)
                movem.l (sp)+,d0-d7/a1-a5
                cmp.b   #MARK_ROW,FX_MARK(a2)
                beq.w   ymxr_mnew
                rts

; The model of the ticks of the timers (#473). ymxr_mfol is a pass at
; the head of the advance, which runs if its count in WS_LEFT has
; reached 0 or more (play.S). That is so in the following frames:
;
; - the frame of the next event;
; - the frame after a start that the model reads (emits.S, EMARK), which
;   adds 2 to the high byte of WS_LEFT. With the lookup only a start in
;   an arming does this;
; - the frame after an arming, with the deferred start (deferred.S), and
;   the frame after a timer change (ymxr_mtake). Both add 4.
;
; The low 24 bits of WS_LEFT are minus the number of frames from the one
; that is prepared to the one of the next event. The high byte is $FF
; before a start. If no event is due, it is 1 after one start, and 3
; after one arming or two starts.
;
; a0 is the workspace. d0 to d5, a1, a2, a4 and a5 are clobbered. The
; advance sets these registers after the pass.
;
; The model counts frames. Frame 0 is the first one of the subtune, n is
; the frame that is prepared, and WS_NEXT is the frame of the next
; event, which is n if the count is 0.
;
; - A start in frame n - 1 in a row that resets the timer and the place,
;   with bits 7, 6 and 5, is followed from there (ymxr_mone). With the
;   lookup the start writes the head of a list instead (emits.S, EMARK),
;   and the first read that sets later frames follows it (ymxr_bres;
;   #473, decision 19).
; - A start with bit 7, 6 or 5 clear is not followed. If a read of the
;   select then differs from the timer, the tools print a warning (#473,
;   decision 17).
; - From frame FX_FHALT on, a read of the select in the record returns
;   0.
; - With the lookup, a recut of the source that is followed moves the
;   halt. The record then lists the recut (ymxr_bfol), and the pass
;   leaves the record as it is. The first read that sets later frames
;   resolves the list (ymxr_bres). That writes the halt, and makes it
;   the next event if it comes first.
; - A start of another source writes FX_FIRST. The model then stops
;   following the old one.
;
; Without the lookup, after one start and no event, the pass only reads
; the record whose FX_MARK is negative. The halt of that start becomes
; the next event if it comes before it (ymxr_mlater). If a start has
; ended the source of an event, the pass for that event does not halt a
; timer.
;
; In all other cases the pass reads each record, and the next event is
; the earliest FX_FHALT, at most the frames of MAGE on (ymxr_mscan). The
; pass also moves the frame a of a source that loops, if it is that many
; frames back or more (ymxr_mmove). It then returns to the advance.
ymxr_mfol:      move.b  WS_LEFT(a0),d0          ; the high byte, then $FF
                st      WS_LEFT(a0)             ; again
                subq.b  #1,d0                   ; 1: one start, no event
                .if     YMXR_MAP=0
                bne.w   ymxr_mscan
                lea     WS_FX(a0),a2            ; the start's record
                tst.b   FX_MARK(a2)
                bmi.s   .one
                lea     FX_SIZE(a2),a2
                tst.b   FX_MARK(a2)
                bmi.s   .one
                lea     FX_SIZE(a2),a2
                tst.b   FX_MARK(a2)
                bmi.s   .one
                lea     FX_SIZE(a2),a2
                tst.b   FX_MARK(a2)
                bpl.w   ymxr_bmodeled           ; a later start ended it
.one:           move.l  WS_LEFT(a0),d0          ; n, s + 1, into FX_FSTART
                add.l   WS_NEXT(a0),d0
                move.l  d0,FX_FSTART(a2)
                lea     ymxr_mnow(pc),a4
                lea     ymxr_mlater(pc),a5
                bra.w   ymxr_mone

; For the start of the record a2, after one start and no event
; (ymxr_mfol). d3 is q of the start. This writes its halt, n + q, and
; makes that the next event if it comes before it. This routine is only
; there without the lookup.
ymxr_mlater:    move.l  WS_LEFT(a0),d0          ; minus the frames to the
                move.l  WS_NEXT(a0),d2          ; next event
                add.l   d0,d2                   ; n
                move.l  d3,d1
                add.l   d2,d3
                move.l  d3,FX_FHALT(a2)         ; n + q
                move.b  #1,FX_MARK(a2)
                add.l   d1,d0                   ; q less the frames to the
                bpl.s   .back                   ; next event
                move.l  d3,WS_NEXT(a0)          ; the halt comes before it
                neg.l   d1
                move.l  d1,WS_LEFT(a0)
.back:          bra.w   ymxr_bmodeled
                .endif

; Sets \to to the most frames from one pass of the model to the next:
; 16,384, or 431 if L is 65,536 cycles or more. A pass moves the frame a
; of a source that loops if it is \to frames back or more, so a is always
; less than twice \to frames back. That is less than 2^31 cycles, for L
; up to 2,457,600 at 1 Hz.
                .macro  MAGE    to
                move.l  #16384,\to
                tst.w   WS_L(a0)
                beq.s   .f\~
                move.w  #431,\to
.f\~:
                .endm

; Reads each record (ymxr_mfol). d0.b is the high byte of WS_LEFT less
; 1, which is odd if an event is due.
;
; For each record this reads a start in frame n - 1 without the lookup
; (ymxr_mone), makes a halt in frame n, stops following a source after a
; start of another one, and finds the next event. A record that lists
; recuts is left to its readers.
ymxr_mscan:     move.l  WS_NEXT(a0),d2          ; n, the frame of the event
                lsr.b   #1,d0                   ; where it is due, and
                bcs.s   .records                ; otherwise r frames before
                add.l   WS_LEFT(a0),d2          ; it
.records:       MAGE    d4                      ; the next event, at most
                lea     WS_FX(a0),a2            ; that many frames on
                moveq   #3,d5
.fx:
.mark:          move.b  FX_MARK(a2),d0
                beq.s   .next                   ; not followed
                .if     YMXR_MAP=0
                bmi.w   .start
                .endif
                cmp.b   #MARK_STOP,d0
                bcc.s   .rest
.read:
                .if     YMXR_MAP
                cmp.b   #MARK_RECUTS,d0         ; a list of recuts, or a
                beq.s   .next                   ; start: its readers resolve
                .endif                          ; it
.on:            move.l  FX_FIRST(a2),d0
                cmp.l   FX_FROM(a2),d0
                bne.s   .off                    ; another source's start
                move.l  FX_FHALT(a2),d0         ; the frames to the halt
                sub.l   d2,d0
                ble.s   .halt
.least:         cmp.l   d4,d0                   ; the earliest
                bcc.s   .next
                move.l  d0,d4
                bra.s   .next
.halt:          move.l  a2,d1                   ; its test where it is near
                bsr.w   ymxr_mhnow              ; frame n (#473, decision 1)
                clr.b   FX_SELECT(a2)
                bset    #4,FX_MARK(a2)          ; MARK_DONE (ymxr_mat)
                bra.s   .next
.rest:
                cmp.b   #MARK_ROW,d0            ; stopped or halted, or a
                bne.w   .loops                  ; timer change
                bsr.w   ymxr_mnew
                bra.s   .mark
.off:           clr.b   FX_MARK(a2)
.next:          lea     FX_SIZE(a2),a2
                dbra    d5,.fx
                add.l   d4,d2
                move.l  d2,WS_NEXT(a0)
                neg.l   d4
                move.l  d4,WS_LEFT(a0)
                bra.w   ymxr_bmodeled
                .if     YMXR_MAP=0
.follow:        move.l  d3,d0
                add.l   d2,d3
                move.l  d3,FX_FHALT(a2)         ; n + q
                move.b  #1,FX_MARK(a2)
                bra.w   .least
.start:         move.l  d2,FX_FSTART(a2)        ; a start in frame n - 1
                lea     .now(pc),a4
                lea     .follow(pc),a5
                bra.w   ymxr_mone
.now:           moveq   #0,d0                   ; the halt in frame n
                move.l  a2,d1
                bsr.w   ymxr_mhnow
                bra.w   .next
                .endif
.loops:         subq.b  #MARK_LOOP,d0           ; a source that loops, whose
                cmp.b   #MARK_LSWITCH-MARK_LOOP,d0 ; timer runs: MARK_LOOP
                bhi.w   .next                   ; to MARK_LSWITCH
                move.l  FX_FSTART(a2),d1        ; a + 1
                sub.l   d2,d1                   ; less n
                cmp.l   #-431,d1                ; more than that: a is not
                bgt.w   .next                   ; that far back for any L
                MAGE    d0
                add.l   d0,d1                   ; more than 0: nor for this
                bgt.w   .next                   ; one
                bsr.w   ymxr_mmove
                bra.w   .next


; Returns the row whose tick ends the running source of the record a2 in
; d0, and RR in d1. If the source plays once, RR is R.
;
; - A square ends at row 1, its marker, and a source of one row at each
;   tick.
; - Every other source ends at R - 1, with R as ymxr_mone reads it. If
;   it plays once and WS_EARLY is set, it ends at its first row that has
;   the marker, from row FX_AR of the anchor on (ymxr_mstop).
; - With a running cut from 1 to 127 it ends at L. The loop row is then
;   that of ymxr_xpass (cut.S), or L + 1 if the source plays once.
;
; a1 is clobbered.
ymxr_mend:      move.b  FX_SHAPE(a2),d0
                bmi.s   .square                 ; a square and a source of
                subq.b  #1,d0                   ; one row run on their whole
                beq.s   .one                    ; table
                .if     YMXR_MAP
                tst.b   FX_CRUN(a2)
                bne.s   .cut
                .endif
                tst.b   d0
                bmi.s   .header                 ; the general handler
                move.l  FX_ROWS(a2),d0          ; R in the record
                bra.s   .rr
.header:        movea.l FX_FIRST(a2),a1
                move.l  DT_ROWS-DT_PAYLOAD(a1),d0
.rr:            exg     a2,a3
                bsr.w   ymxr_mhead
                exg     a2,a3
                move.l  DT_REPEAT-DT_PAYLOAD(a1),d1
                cmp.l   DT_ROWS-DT_PAYLOAD(a1),d1
                bne.s   .loop                   ; the source repeats
                move.l  d0,d1                   ; RR at R
                bra.s   .loop
.one:           moveq   #1,d0
                moveq   #0,d1
                bra.s   .loop
.square:        moveq   #2,d0
                moveq   #0,d1
.loop:          subq.l  #1,d0                   ; R - 1
                rts
                .if     YMXR_MAP
; With a running cut from 1 to 127.
.cut:           exg     a2,a3
                bsr.w   ymxr_mhead
                exg     a2,a3
                move.l  DT_REPEAT-DT_PAYLOAD(a1),d1     ; RR
                cmp.l   DT_ROWS-DT_PAYLOAD(a1),d1
                bne.s   .crr
                moveq   #-1,d1                  ; the source plays once
.crr:           moveq   #0,d0
                move.b  FX_CRUN(a2),d0
                lsl.w   #3,d0
                movea.l WS_TUNE(a0),a1
                adda.l  TF_CUTS(a1),a1
                lea     -6(a1,d0.w),a1          ; F and L, as ymxr_xrows
                move.l  4(a1),d0                ; reads them
                cmp.l   (a1),d1
                bcs.s   .cfirst
                cmp.l   d0,d1
                bls.s   .cback                  ; F to L includes RR
                tst.l   d1
                bmi.s   .conce
.cfirst:        move.l  (a1),d1
.cback:         rts
.conce:         move.l  d0,d1                   ; L + 1
                addq.l  #1,d1
                rts
                .endif


; The near rule (#473, decision 1), for an event D cycles after a play
; call. On entry D is in d0.l, and q, which is D over L rounded down, in
; d3.l. The result is:
;
; - d0 is 0, and d3 stays, if G is 0 or q is more than a word.
; - d0 is -1, and d3 is q - 1, if q is 1 or more and D less q L is at
;   most G. The event comes within G after the play call q frames on,
;   and counts as before it.
; - d0 is -1, and d3 is q, if (q + 1) L less D is at most G. The event
;   comes within G before the play call q + 1 frames on.
; - d0 is 0, and d3 is q, in every other case.
;
; The flags are those of d0. d1 is clobbered.
ymxr_mnear:     tst.w   WS_G(a0)
                beq.s   .no
                cmp.l   #65535,d3
                bhi.s   .no
                movem.l d2-d4,-(sp)
                move.l  d0,d4                   ; D
                move.l  d3,d0
                bsr.w   ymxr_mtimes             ; q L: d1 its cycles, d2.w
                move.l  4(sp),d3                ; its fraction
                sub.l   d1,d4                   ; D less q L's cycles
                moveq   #0,d0
                move.w  WS_G(a0),d0
                tst.l   d3
                beq.s   .before
                cmp.l   d0,d4
                bhi.s   .before
                subq.l  #1,d3                   ; within G after
                bra.s   .near
.before:        move.l  WS_L(a0),d1             ; (q + 1) L less D, its
                sub.l   d4,d1                   ; cycles and fraction
                add.w   WS_LF(a0),d2
                bcc.s   .f
                addq.l  #1,d1
.f:             cmp.l   d0,d1
                bcs.s   .near                   ; within G before
                bne.s   .far
                tst.w   d2
                beq.s   .near
.far:           movem.l (sp)+,d2-d4
.no:            moveq   #0,d0
                rts
.near:          move.l  d3,4(sp)
                movem.l (sp)+,d2-d4
                moveq   #-1,d0
                rts

; Corrects q for a D with a fraction, after a timer change. d3.l is q of
; the whole cycles, d5.l the whole cycles and d6.w the fraction. If (q +
; 1) L is above the whole cycles and at most D, q becomes q + 1. Every
; other register is kept.
ymxr_mqf:       tst.w   d6
                beq.s   .back
                movem.l d0-d3,-(sp)
                move.l  d3,d0
                addq.l  #1,d0
                cmp.l   #65535,d0
                bhi.s   .keep
                bsr.w   ymxr_mtimes
                cmp.l   d5,d1
                bne.s   .keep
                cmp.w   d6,d2
                bhi.s   .keep
                addq.l  #1,12(sp)
.keep:          movem.l (sp)+,d0-d3
.back:          rts

; Returns q of the D cycles in d3.l in d3.l, by the near rule
; (ymxr_mnear). d0.l is -1 if the event is near the start of frame q,
; and otherwise 0.
;
; If L is a whole number of cycles below 65,536 and G is not 0, a q of 0
; or 1 comes from subtraction, and any other from one division whose
; remainder is D less q L. The rule then compares that remainder, and L
; less it, with G, as words. d1 and a1 are clobbered.
ymxr_mqn:       moveq   #0,d1
                move.w  WS_LW(a0),d1            ; L, a word
                beq.s   .any
                tst.w   WS_G(a0)
                beq.s   .any
                moveq   #0,d0                   ; q 0
                cmp.l   d1,d3
                bcs.s   .rule
                moveq   #1,d0                   ; q 1
                sub.l   d1,d3
                cmp.l   d1,d3
                bcs.s   .rule
                add.l   d1,d3
                move.l  d3,d0                   ; q and D less q L
                divu    d1,d0
                bvs.s   .any
                move.l  d0,d3
                clr.w   d3
                swap    d3
                swap    d0
                clr.w   d0
                swap    d0
.rule:          tst.w   d0
                beq.s   .before
                cmp.w   WS_G(a0),d3
                bls.s   .after                  ; within G after frame q's
.before:        sub.w   d3,d1                   ; play call; L less D less q
                cmp.w   WS_G(a0),d1             ; L within G before frame q
                bls.s   .near                   ; + 1's
                move.l  d0,d3
                moveq   #0,d0
                rts
.after:         subq.l  #1,d0
.near:          move.l  d0,d3
                moveq   #-1,d0
                rts
.any:           move.l  d3,-(sp)
                moveq   #0,d0
                cmp.l   WS_L(a0),d3
                bcs.s   .quot                   ; D below L
                move.w  WS_LW(a0),d0
                beq.s   .fq
                move.l  d3,d1
                divu    d0,d1
                bvs.s   .fq
                move.w  d1,d0
                bra.s   .quot
.fq:            bsr.w   ymxr_mfq
                move.l  d3,d0
.quot:          move.l  d0,d3
                move.l  (sp)+,d0
                bra.w   ymxr_mnear

; Returns the effect of the record at d1.l, 0 to 3, in d1.
ymxr_meff:      sub.l   a0,d1
                sub.l   #WS_FX,d1
                cmp.w   #FX_SIZE,d1
                bcs.s   .e0
                cmp.w   #FX_SIZE*2,d1
                bcs.s   .e1
                cmp.w   #FX_SIZE*3,d1
                bcs.s   .e2
                moveq   #3,d1
                rts
.e2:            moveq   #2,d1
                rts
.e1:            moveq   #1,d1
                rts
.e0:            moveq   #0,d1
                rts

; Sets or clears bit e of WS_NEARH, where e is the effect of the record
; at d1.l. The bit is set if the halt in FX_FHALT is near the start of
; its frame. d0.b is -1 to set it and 0 to clear it. The effect is only
; calculated if d0.b is -1 or WS_NEARH is not 0. d1 is clobbered.
ymxr_mhset:     tst.b   d0
                bne.s   .set
                tst.b   WS_NEARH(a0)
                beq.s   .back
.set:           bsr.s   ymxr_meff
                tst.b   d0
                beq.s   .clear
                bset    d1,WS_NEARH(a0)
.back:          rts
.clear:         bclr    d1,WS_NEARH(a0)
                rts

; Sets or clears bit e of WS_NEARS in the same way, for the switch in
; FX_PF of the record at d1.l. d1 is clobbered.
ymxr_msset:     tst.b   d0
                bne.s   .set
                tst.b   WS_NEARS(a0)
                beq.s   .back
.set:           bsr.s   ymxr_meff
                tst.b   d0
                beq.s   .clear
                bset    d1,WS_NEARS(a0)
.back:          rts
.clear:         bclr    d1,WS_NEARS(a0)
                rts

; For a halt of the record at d1.l that comes d0.l frames from frame n,
; the one that is prepared, where d0.l is 0 or less. It clears the bit
; of the record in WS_NEARH. If that bit was set and d0 is 0, the frame
; gets a test of the halt (ymxr_bnset). d1 is clobbered.
ymxr_mhnow:     tst.b   WS_NEARH(a0)
                beq.s   .no
                bsr.s   ymxr_meff
                bclr    d1,WS_NEARH(a0)
                beq.s   .no
                tst.l   d0
                beq.s   ymxr_bnset
.no:            rts

; For a start in frame n - 1 whose halt is in frame n (ymxr_mone, from
; ymxr_mfol). It then goes to the advance. ymxr_mlater goes to the
; advance directly.
                .if     YMXR_MAP=0
ymxr_mnow:      tst.b   WS_NEARH(a0)
                beq.w   ymxr_bmodeled
                moveq   #0,d0
                move.l  a2,d1
                bsr.s   ymxr_mhnow
                bra.w   ymxr_bmodeled
                .endif

; Notes a test for an event near the start of the frame that is prepared
; (#473, decision 1). d1 is the bit of WS_NEARM: bit e for the halt of
; effect e, and bit 4 + e for its switch.
;
; For the first bit of a frame it writes a branch to ymxr_bnmove over
; the last instruction of the frame (play.S, ymxr_clpast), and clears
; WS_NEARW. The rows after it set WS_NEARW (effect.S, ENEAR), since the
; test of a switch comes before the rows of the frame. d1 is kept.
ymxr_bnset:     tst.b   WS_NEARM(a0)
                bne.s   .set
                move.l  a1,-(sp)
                lea     ymxr_clpast(pc),a1
                move.l  ymxr_bnbra(pc),(a1)
                movea.l (sp)+,a1
.set:           bset    d1,WS_NEARM(a0)
                rts

; The end of a frame that has tests of events near its start
; (ymxr_bnset). The code of the frame, from BS_CODE of the slot a2 to
; a6, moves up by 6 bytes for each test. The tests come at its head, the
; switches first.
;
; A test is a call of ymxr_pnswitch or ymxr_pnhalt, the value of the
; test, and the offset of the effect in ymxr_timers:
;
; - For a switch the value is 0. If the frame writes the timer or the
;   vector of the effect, or tests its halt (#473, decision 28;
;   WS_NEARW), the call is that of ymxr_pnatonce. The value is then the
;   count of the timer that ran before the switch, which ymxr_mperf
;   leaves in FX_ACN.
; - For a halt the value is the count in the record of the effect, or
;   the count in FX_KEY if FX_ARATE is not 0.
;
; WS_NEARM and WS_NEARW are then cleared. The last instruction of the
; frame is written back, and is also made here.
ymxr_bnmove:    movem.l d0-d2/a1/a3,-(sp)
                lea     ymxr_clpast(pc),a1
                move.l  ymxr_bnend(pc),(a1)
                move.b  WS_NEARM(a0),d0
                moveq   #0,d2                   ; the tests' bytes
                moveq   #7,d1
.count:         btst    d1,d0
                beq.s   .c
                addq.w  #6,d2
.c:             dbra    d1,.count
                lea     BS_CODE(a2),a3
                move.l  a6,d1
                sub.l   a3,d1
                lsr.w   #1,d1                   ; the code's words
                movea.l a6,a3
                adda.w  d2,a6
                movea.l a6,a1
                bra.s   .next
.word:          move.w  -(a3),-(a1)
.next:          dbra    d1,.word
                lea     BS_CODE(a2),a1
                moveq   #0,d1
                lea     WS_FX+FX_COUNT(a0),a3
.halt:          btst    d1,d0
                beq.s   .hn
                move.l  #$4EAC0000+((ymxr_pnhalt-ymxr_bbase)&$FFFF),(a1)+
                move.b  (a3),(a1)+              ; the count
.hw:
                move.w  d1,d2
                lsl.w   #3,d2
                move.b  d2,(a1)+
.hn:            lea     FX_SIZE(a3),a3
                addq.w  #1,d1
                cmp.w   #4,d1
                bne.s   .halt
                clr.b   WS_NEARM(a0)
                movem.l (sp)+,d0-d2/a1/a3
ymxr_bnend:     move.w  #$4ED5,(a6)+            ; jmp (a5), as ymxr_clpast
                bra.w   ymxr_clpast+4


; Sets up the model at init (ymxr_bring). a6 and a0 are the workspace,
; and a3 is the header of the ring.
;
; - L is the length of a frame, in cycles and 1/65,536 of a cycle. It
;   comes from 16 and 20 in the header (#473, decision 11). If both are
;   0, it is L0, which is MFP_CLOCK over the rate of the tune.
; - G is the word at 22 in the header, up to 32,767.
; - WS_EARLY is set if a source that plays once has a marker before its
;   last row, in the column that the handler writes last.
; - The next event is the frames of MAGE past frame 0. The count is one
;   more, for the advance of frame 0.
; - The tests and their counts are cleared (#473, decision 1), and with
;   the deferred start also the pass counts (WS_NPASS) and WS_XPEND
;   (ymxr_bcxon).
; - The timer of each record is stopped at place 0 before its first
;   start. FX_MARK is MARK_STOP, and FX_FROM is the parked first row,
;   which init writes into FX_FIRST. FX_FPH is 0, a count that a row has
;   never written, so a first start with a control byte below $E0 is a
;   timer change (ymxr_mtakes).
;
; d0 to d2 and a1 to a3 are clobbered.
ymxr_minit:     moveq   #0,d0
                move.w  22(a3),d0               ; G
                cmp.w   #32767,d0
                bls.s   .g
                move.w  #32767,d0
.g:             move.w  d0,WS_G(a0)
                clr.l   WS_NEARM(a0)            ; the tests and the counts,
                clr.l   WS_NACT(a0)             ; and two pass counts after
                lea     WS_FX+FX_MARK(a0),a1    ; each timer stopped
                moveq   #3,d0
.fx:            move.b  #MARK_STOP,(a1)
                move.l  FX_FIRST-FX_MARK(a1),FX_FROM-FX_MARK(a1)
                lea     FX_SIZE(a1),a1
                dbra    d0,.fx
                lea     ymxr_clpast(pc),a1
                move.l  ymxr_bnend(pc),(a1)     ; the frame's last instruction
                move.l  16(a3),WS_L(a0)         ; the host's frame length
                move.w  20(a3),WS_LF(a0)
                bne.s   .host
                tst.l   WS_L(a0)
                bne.s   .host
                movea.l WS_TUNE(a6),a1          ; L0, divided by a word: the
                move.w  TF_RATE(a1),d1          ; high word, then the
                moveq   #MFP_CLOCK>>16,d2       ; remainder and the low word,
                divu    d1,d2                   ; then the remainder's
                move.w  d2,WS_L(a0)             ; 1/65,536
                move.w  #MFP_CLOCK&$FFFF,d2
                divu    d1,d2
                move.w  d2,WS_L+2(a0)
                clr.w   d2
                divu    d1,d2
                move.w  d2,WS_LF(a0)
.host:          sf      WS_EARLY(a6)
                movea.l WS_TUNE(a6),a1
                tst.b   TF_EFFECTS(a1)          ; a tune that runs no effect,
                beq.s   .rate                   ; whose sources init leaves
                moveq   #0,d0                   ; unresolved (init.S)
                move.b  TF_SOURCES(a1),d0
                lea     WS_SOURCES(a6),a1
                bra.s   .source
.each:          movea.l (a1)+,a3                ; row 0
                movea.l a3,a2
                move.l  (a1)+,d1                ; the loop cell, 0 where it
                beq.s   .rows                   ; plays once
                addq.l  #3,d1                   ; the tag of two columns
                beq.s   .two
                addq.l  #1,d1                   ; and of three
                bne.s   .source
                moveq   #0,d2
                move.w  WS_WIDE-WS_SOURCES-4(a1),d2 ; the stride from one
                bclr    #0,d2                   ; column to the next, without
                adda.l  d2,a2                   ; bit 0 (init.S)
.two:           tst.l   WS_WIDE-WS_SOURCES-8(a1)
                bne.s   .source                 ; the source repeats
                moveq   #0,d2
                move.w  WS_WIDE-WS_SOURCES-4(a1),d2
                bclr    #0,d2
                adda.l  d2,a2                   ; the last column
                move.l  DT_ROWS-DT_PAYLOAD(a3),d1
                tst.b   -1(a2,d1.l)             ; for setNoiseX and setVoiceX
                bmi.s   .rows                   ; the marker is in the one
                suba.l  d2,a2                   ; before
.rows:          move.l  DT_ROWS-DT_PAYLOAD(a3),d1
                bra.s   .row
.test:          tst.b   (a2)+                   ; rows 0 to R - 2
                bmi.s   .early
.row:           subq.l  #1,d1
                bgt.s   .test
.source:        dbra    d0,.each
                bra.s   .rate
.early:         st      WS_EARLY(a6)
.rate:          lea     ymxr_mrow(pc),a1        ; the marker's test (ymxr_mone)
                move.w  #$4E71,(a1)             ; nop
                tst.b   WS_EARLY(a6)
                beq.s   .lf
                move.w  #$6000+((ymxr_mmarker-ymxr_mrow-2)&$FF),(a1)
.lf:            clr.w   WS_LW(a0)               ; L, a whole number of cycles
                tst.w   WS_LF(a0)               ; below 65,536, or 0
                bne.s   .lw
                tst.w   WS_L(a0)
                bne.s   .lw
                move.w  WS_L+2(a0),WS_LW(a0)
.lw:            MAGE    d0                      ; the first event
                move.l  d0,WS_NEXT(a0)
                not.l   d0
                move.l  d0,WS_LEFT(a0)
                rts

; The list of recuts and its resolve (#473, decisions 18 and 19), with
; the routines that the resolve shares with the model. They come here,
; before ymxr_lwmap, because copy.S reaches that through the program
; counter, as with the model above.
                .if     YMXR_MAP
; Adds the values for the test of an entry that tests the timer (PTEST)
; at a6, for the effect d4 (BTEST): the control register of the timer, a
; byte for the length of the values, and the bits of the timer, $F0 for
; Timer C and otherwise $0F. d5 returns the address of the length. BTLEN
; or BTEST writes it once the values are there.
ymxr_btest:     move.w  d4,d5
                add.w   d5,d5
                add.w   d5,d5
                move.l  ymxr_btests(pc,d5.w),(a6)+
                move.l  a6,d5
                subq.l  #2,d5                   ; the length's byte
                rts
; The timer of each effect: its control register, as in ymxr_timers, a
; byte for the length, and the bits of the timer.
ymxr_btests:    dc.w    $FA19,$000F
                dc.w    $FA1D,$000F
                dc.w    $FA1B,$000F
                dc.w    $FA1D,$00F0             ; Timer C's, bits 6 to 4

; Adds move.b ctrl.w,d0 before the stop at the end of the code of the
; frame (ESTOP), for the control register ctrl of that stop. The stop,
; and the ELOCK of ymxr_bxrecut if it follows, move up by 4 bytes. They
; do not change d0, so the entry after them reads it (PTESTB).
ymxr_btold:     move.l  a1,-(sp)
                movea.l a6,a1
.word:          move.w  -(a1),d5
                move.w  d5,4(a1)
                cmp.w   #$0238,d5               ; the andi.b of the stop
                bne.s   .word
                move.w  #$1038,(a1)+            ; move.b ctrl.w,d0
                move.w  6(a1),(a1)              ; its address, in the stop
                addq.l  #4,a6
                movea.l (sp)+,a1
                rts

; Writes the length of the values of an entry that tests the timer at d5
; (BTLEN). The length is from the byte after the bits of the timer to
; a6. d5 is clobbered.
ymxr_btlen:     move.l  a1,-(sp)
                movea.l d5,a1
                move.l  a6,d5
                sub.l   a1,d5
                subq.l  #2,d5                   ; past the timer's bits
                move.b  d5,(a1)
                movea.l (sp)+,a1
                rts

; The tests of ymxr_bxsel before a recut joins the list. They branch to
; \1 if the recut and the running cut are both cut 0, or if the writer
; for the class of the recut does not have an entry that tests the
; timer. d0 is clobbered.
                .if     (FX_CUT&1)|(FX_CRUN-FX_CUT-1)
                .error  "FX_CUT and FX_CRUN are not one word"
                .endif
                .macro  BXROOM  res
                tst.w   FX_CUT(a3)              ; the recut's and the
                beq.s   \res                    ; running cut, cut 0
                move.b  FX_SHAPE(a3),d0
                cmp.b   #4,d0
                blt.s   \res                    ; not a counted kind
                tst.b   FX_RUN(a3)
                bne.s   .day\~                  ; a mapping's: ymxr_pxk
                tst.b   FX_BLOOK(a3)
                beq.s   .day\~                  ; cnt: ymxr_pnc
                cmp.b   #4,d0
                beq.s   \res                    ; the lookup instance
                cmp.b   #7,d0                   ; moves to cnt
                beq.s   \res
.day\~:
                .endm

; Makes the tests of BXROOM and returns the class of the recut (JCLASS)
; in d0, in one pass over the fields of the record.
                .macro  BXJOIN  res
                tst.w   FX_CUT(a3)              ; the recut's and the
                beq.s   \res                    ; running cut, cut 0
                moveq   #7,d0
                move.b  FX_SHAPE(a3),d1
                cmp.b   #4,d1
                blt.s   \res                    ; not a counted kind
                tst.b   FX_RUN(a3)
                bne.s   .jd\~                   ; a mapping's: ymxr_pxk
                cmp.b   #4,d1
                beq.s   .jk\~
                cmp.b   #7,d1
                bne.s   .jd\~
.jk\~:          tst.b   FX_BLOOK(a3)            ; the lookup instance moves
                bne.s   \res                    ; to cnt
                moveq   #-1,d0                  ; cnt: ymxr_blcnt
.jd\~:
                .endm

; Returns the class of a recut that joins the list in d0, after BXROOM.
; -1 is cnt, for which .listed of ymxr_brecut calls ymxr_blcnt: a shape
; of 4 or 7 through the identity, without a pending deferred start. In
; every other case it is 7, and ymxr_brecut dispatches the recut. After
; BXROOM the shape is 4 or more, and shapes 4 and 7 through the identity
; do not run in the lookup instance.
                .macro  JCLASS
                moveq   #7,d0
                tst.b   FX_RUN(a3)
                bne.s   .jw\~                   ; a mapping's: ymxr_pxk
                cmp.b   #4,FX_SHAPE(a3)
                beq.s   .jc\~
                cmp.b   #7,FX_SHAPE(a3)
                bne.s   .jw\~
.jc\~:          moveq   #-1,d0                  ; cnt: ymxr_blcnt
.jw\~:
                .endm

; Returns the frame that is prepared less s in d1, where s is the frame
; of the start that the record a3 follows (FX_FSTART is s + 1). For a
; row of the frame, after the pass of the model, n is the frame of the
; next event (WS_NEXT) plus the low 24 bits of WS_LEFT, which are minus
; the number of frames to it.
                .macro  XDAY
                move.l  WS_LEFT(a0),d1
                or.l    #$FF000000,d1
                add.l   WS_NEXT(a0),d1          ; n
                sub.l   FX_FSTART(a3),d1
                addq.l  #1,d1
                .endm

; XC_FAR is 1 if the last entry of FX_XC is more than 127 bytes past the
; first byte of the record. That is so in a core with the deferred start
; and the lookup. The indexed mode d8(An,Xn) has a displacement from
; -128 to 127, and rmac assembles the low byte of a displacement outside
; that range without an error. The writes of an entry (ymxr_bxsel,
; ymxr_bxrun) therefore move a3 to FX_XC and back.
XC_FAR          equ     (FX_XC+XN_MOST-1)>127

; Writes the delta d1, 0 to 15, of entry d0 of the list of the record a3
; into its nibble of FX_XDD. The entry is 1 or later. Entries 1, 3 and 5
; write the high nibble of their byte and clear the low one, and entries
; 2, 4 and 6 add the low nibble. \base is the offset of a3 in the
; record: 0, or FX_XC if XC_FAR is 1. d0 and d1 are clobbered.
                .macro  XNIB    base
                subq.b  #1,d0                   ; the byte, and the nibble
                lsr.b   #1,d0
                bcs.s   .lo\~
                lsl.b   #4,d1
                move.b  d1,FX_XDD-\base(a3,d0.w)
                bra.s   .nb\~
.lo\~:          or.b    d1,FX_XDD-\base(a3,d0.w)
.nb\~:
                .endm

; For a recut of a source that the model follows (#473, decision 18).
; ymxr_brecut calls this before it moves the running cut. The model must
; follow the running source, with FX_MARK 1, 3, MARK_SWITCH or
; MARK_RECUTS, and FX_FROM must be its row 0. The record then lists the
; recut for a resolve at a later read (ymxr_bres), with its frame less
; s, where s is the frame of the start, and the kept cut.
;
; With FX_MARK 1, 3 or MARK_SWITCH this is the first entry. It is a
; recut on a running timer, as the select in the record shows. The
; record keeps the cut and P0, the row that the first tick reads, and
; FX_MARK becomes MARK_RECUTS. P0 depends on FX_MARK:
;
; - 1, from a start: P0 is row F of the running cut on shapes 4 and up
;   (rule 1), and otherwise row 0. The record keeps that cut, or 0, in
;   FX_XR, and the resolve reads F. FPH is 0.
; - 3, from a resolve or a row: on shapes 4 to 10, P0 is L - J + 1,
;   where J is -FX_FSTOP and L that of the running cut, or R - 1 with
;   cut 0. On the other shapes FX_RLIM has it complemented (ymxr_mrow1).
; - MARK_SWITCH, from a switch (ymxr_mperf): s + 1 is AS + 1, FPH is AO
;   with its fraction, and P0 is AR, from the anchor (equates.S,
;   FX_ANCHOR).
;
; The last two keep P0 complemented in FX_FSTOP, with $FF in FX_XR. If
; the first recut comes 65,536 frames or more after the start, the model
; stops following the source: FX_MARK becomes 0, the anchor is cleared,
; and the select stays as it is.
;
; A later entry is a recut whose writer reads the timer at play (BTEST).
; ymxr_bxsel adds it if the list has room.
;
; A source that loops has bit 3 of FX_MARK set. On an effect that defers
; a start its recut is a timer change without a flag, with the place and
; the anchor from the timer (ymxr_mat, ymxr_mnew). This is for the
; recuts that ymxr_mrecut does not follow, after a switch or a kept
; stop. On any other effect the model stops following the source. a3 is
; the record, and d0, d1 and a4 are clobbered.
ymxr_bfol:      btst    #5,FX_MARK(a3)          ; MARK_LATE
                beq.s   .read
                bsr.w   ymxr_mlate
.read:          move.b  FX_MARK(a3),d0
                ble.s   .out                    ; a start's control byte
                cmp.b   #MARK_RECUTS,d0
                beq.s   .out                    ; listed (ymxr_bxsel)
                btst    #3,d0                   ; a source that loops
                bne.s   .loops
                cmp.b   #MARK_STOP,d0           ; stopped, halted, or a
                bcc.s   .out                    ; timer change (ymxr_mnew)
                movea.l FX_FIRST(a3),a4
                cmpa.l  FX_FROM(a3),a4
                beq.s   .on
.out:           rts                             ; another source's start
.on:
                XDAY                            ; d1 the frame less s
                cmp.l   #65535,d1
                bls.s   .first
.loops:
.end:           clr.b   FX_MARK(a3)             ; the following ends
                st      FX_FSTOP(a3)
                rts
.first:         subq.b  #1,d0
                bne.s   .again
                clr.l   FX_FPH(a3)              ; a start's: tick 0 at its
                clr.w   FX_FPHF(a3)             ; play call
                moveq   #0,d0                   ; the cut whose F
                cmp.b   #4,FX_SHAPE(a3)         ; is P0 on rule 1's shapes,
                blt.s   .row                    ; and cut 0, row 0, below
                move.b  FX_CRUN(a3),d0
.row:           move.b  d0,FX_XR(a3)
                bra.s   .listed
.again:         subq.b  #2,d0
                bne.s   .listed                 ; a switch's, P0 above
                st      FX_XR(a3)
                cmp.b   #4,FX_SHAPE(a3)
                bge.s   .cutp
                move.l  FX_RLIM(a3),FX_FSTOP(a3)    ; P0 complemented, as
                bra.s   .listed                 ; ymxr_mnew wrote it
.cutp:          move.l  d1,-(sp)
                moveq   #0,d1
                move.b  FX_CRUN(a3),d1
                beq.s   .whole
                movea.l WS_TUNE(a0),a4
                adda.l  TF_CUTS(a4),a4
                lsl.w   #3,d1
                move.l  -2(a4,d1.w),d1          ; L
                bra.s   .lj
.whole:         move.l  FX_ROWS(a3),d1
                subq.l  #1,d1                   ; R - 1
.lj:            add.l   FX_FSTOP(a3),d1         ; L - J
                addq.l  #1,d1                   ; P0
                not.l   d1
                move.l  d1,FX_FSTOP(a3)         ; P0 complemented
                move.l  (sp)+,d1
.listed:        move.b  #MARK_RECUTS,FX_MARK(a3)
                move.w  d1,FX_XD(a3)            ; the first entry, and the
                move.w  d1,FX_XE(a3)            ; last
                move.b  FX_CUT(a3),FX_XC(a3)
                move.b  #1,FX_XN(a3)
                rts

; Returns the select that a recut reads if the record a3 lists recuts
; (effect.S, _xunset). d2 is the control byte of the row.
;
; If the recut joins the list, its frame less s goes into FX_XE, the
; number of frames after the last entry into the nibble of the entry in
; FX_XDD, and its kept cut into the entry of FX_XC. Its writer reads the
; timer at play. d0 is then -1 if cnt recuts the source (ymxr_blcnt),
; and 7 if ymxr_brecut dispatches the recut.
;
; If not, the list is resolved first (ymxr_bres), and d0 is the select
; in the record. If the row resets the timer, d3 has it too, as the
; select before the reset. The list is resolved first in these cases:
;
; - the row resets the timer, because the code of the frame makes that
;   stop before the recut;
; - the list is full;
; - the recut and the running cut are both cut 0. The player without the
;   ring leaves such a recut out if every entry was made;
; - the writer for the class of the recut does not have an entry that
;   tests the timer. That is a source with a shape below 4, and the
;   lookup instance of a source of shape 4 or 7 through the identity,
;   which moves to cnt (ymxr_brecut, .fmove);
; - 65,536 frames or more after the start, or 16 or more after the last
;   entry;
; - after a start of another source.
;
; A start that the model has not read yet, with XN_START in FX_XN,
; becomes a list on a running timer if the recut can join it (decision
; 19, lazy-events.md). FX_FSTART is s + 1. If FX_FROM is another row, it
; becomes the first row of the start, with a negative FX_FSTOP
; (ymxr_mrows). The cut of the start goes into FX_XR, and XN_LIST plus
; the entry into FX_XN, which the resolve reads as the start
; (ymxr_bres). A start on a stopped timer, with select 0, is resolved
; first. d1 is clobbered.
ymxr_bxsel:     move.l  FX_FIRST(a3),d0
                cmp.l   FX_FROM(a3),d0
                bne.w   .other                  ; another source's start, or
                tst.b   d2                      ; a start not read
                bpl.s   .open
                btst    #6,d2
                beq.s   .open                   ; and the timer's reset:
.res:           bsr.w   ymxr_bres
                move.b  FX_SELECT(a3),d0
                tst.b   d2
                bpl.s   .kept
                btst    #6,d2
                beq.s   .kept
                move.b  d0,d3                   ; the select before the reset
.kept:          rts
.open:          move.b  FX_XN(a3),d1
                bmi.w   .raw                    ; a start not read
                and.b   #XN_LIST-1,d1           ; the entries, also of a
                cmp.b   #XN_MOST,d1             ; start's recuts
                bcc.s   .res                    ; full
                BXJOIN  .res
                swap    d0                      ; the class in the high word
                XDAY
                cmp.l   #65535,d1
                bhi.s   .res
                sub.w   FX_XE(a3),d1            ; the frames past the last
                cmp.w   #15,d1                  ; entry
                bhi.w   .res
                add.w   d1,FX_XE(a3)            ; the last entry's frame
                move.w  #XN_LIST-1,d0           ; less s
                and.b   FX_XN(a3),d0
                .if     XC_FAR
                lea     FX_XC(a3),a3            ; a3 at FX_XC
                move.b  FX_CUT-FX_XC(a3),0(a3,d0.w) ; the entry's kept cut
                XNIB    FX_XC
                lea     -FX_XC(a3),a3
                .else
                move.b  FX_CUT(a3),FX_XC(a3,d0.w)   ; the entry's kept cut
                XNIB    0
                .endif
                addq.b  #1,FX_XN(a3)
                swap    d0
                rts
.other:         tst.b   FX_XN(a3)
                bpl.s   .hres                   ; another source's start
                cmp.l   FX_XD(a3),d0            ; a start not read: its
                bne.s   .hres                   ; first row in FX_XD
                tst.b   d2
                bpl.s   .from
                btst    #6,d2
                bne.s   .hres                   ; the timer's reset
.from:          move.l  d0,FX_FROM(a3)          ; its first row, and no stop
                st      FX_FSTOP(a3)            ; row yet (ymxr_mrows)
                bra.s   .head
.raw:           cmp.l   FX_XD(a3),d0            ; its first row in FX_FROM
                beq.s   .head
.hres:          bra.w   .res
.head:          moveq   #7,d0
ymxr_bxhead     equ     *                       ; (the rig: a start not read)
                and.b   FX_SELECT(a3),d0
                beq.s   .hres                   ; on a stopped timer
                BXROOM  .hres
                move.l  WS_LEFT(a0),d1
                or.l    #$FF000000,d1
                add.l   WS_NEXT(a0),d1          ; n
                sub.l   FX_FSTART(a3),d1        ; less s + 1
                addq.l  #1,d1                   ; the frame less s
                cmp.l   #65535,d1
                bhi.w   .res
                move.b  FX_CRUN(a3),FX_XR(a3)   ; row F the first tick reads
                move.w  d1,FX_XD(a3)            ; the recut's frame less
                move.w  d1,FX_XE(a3)            ; s, first and last, and
                move.b  FX_CUT(a3),FX_XC(a3)    ; its kept cut
                move.b  #XN_LIST+1,FX_XN(a3)
                JCLASS
                rts

; For a select that a row writes without a start if the record a3 lists
; recuts (effect.S, _sel). d1 is the select.
;
; If the timer has halted before the frame, the select starts it again,
; and the source goes on without the model (rule 3 of stage 2c). The
; list therefore gets an entry XC_SELECT. The list is resolved instead,
; for the running cut, in these cases: a select of 0, which stops the
; timer, a full list, 65,536 frames or more after the start, 16 or more
; after the last entry, and after a start of another source.
;
; The recuts of a start that the model has not read yet, with XN_LIST
; plus the entries (ymxr_bxsel), are a list like any other. d1 is kept,
; and d0 is clobbered.
ymxr_bxrun:     move.l  FX_FIRST(a3),d0
                cmp.l   FX_FROM(a3),d0
                bne.s   ymxr_bres               ; another source's start
                tst.b   d1
                beq.s   ymxr_bres               ; a stop
                moveq   #XN_LIST-1,d0
                and.b   FX_XN(a3),d0            ; the entries
                cmp.b   #XN_MOST,d0
                bcc.s   ymxr_bres               ; full
                move.l  d1,-(sp)
                XDAY
                cmp.l   #65535,d1
                bhi.s   .far
                sub.w   FX_XE(a3),d1            ; the frames past the last
                cmp.w   #15,d1                  ; entry
                bhi.s   .far
                add.w   d1,FX_XE(a3)
                moveq   #XN_LIST-1,d0
                and.b   FX_XN(a3),d0
                .if     XC_FAR
                lea     FX_XC(a3),a3            ; a3 at FX_XC
                move.b  #XC_SELECT,0(a3,d0.w)
                XNIB    FX_XC
                lea     -FX_XC(a3),a3
                .else
                move.b  #XC_SELECT,FX_XC(a3,d0.w)
                XNIB    0
                .endif
                addq.b  #1,FX_XN(a3)
                move.l  (sp)+,d1
                rts
.far:           move.l  (sp)+,d1
                                        ; ymxr_bres follows

; The largest number of frames after the last entry for which a resolve
; adds to k frame by frame (ymxr_bres). For more frames one division
; costs fewer cycles.
XD_STEPS        equ     4

; Resolves the recuts that the record a3 lists (#473, decision 18), at a
; read that sets later frames (ymxr_bxsel, ymxr_bxrun; effect.S, sync.S,
; play.S). It follows the source over each entry in turn, from P0 and s
; + 1, where s is the frame of the start. The result is the select, the
; running cut and the halt as of frame n, the frame that is prepared.
;
; First k, the number of ticks before the play call of an entry. An
; entry that comes d frames after s is Y = d L - FPH cycles after tick
; 0. FPH is 0 without the deferred start. k is Y over T, rounded up,
; less 1, or 0 if Y is 0 or less.
;
; - The first entry, and an entry more than XD_STEPS frames after the
;   last, divides Y by T. kq is the quotient, a word, r the remainder
;   and f the fraction of Y, so r.f is in 16.16.
; - Any other entry adds L to Y for each frame. L over T is divided once
;   in a resolve. Lq is added to kq and Lr.f to r.f, and if r reaches T,
;   T is subtracted from it and kq gets 1 more.
; - k is kq, or 1 less if r.f is 0.
; - If the quotient is more than a word, k comes from ymxr_mfq, and the
;   next entry divides again.
;
; J is the number of ticks from tick 0 to that of the halt. If J is k or
; less, the halt comes before the play call of the entry. J starts as
; follows:
;
; - For a list of a source that is followed, J is past every k before
;   the first entry, because the select in the record has shown that the
;   timer runs at the first recut (ymxr_bfol).
; - For a list of a start, J is the halt of the start, R as ymxr_mone
;   reads it: L - F + 1 with the cut of the start in FX_XR, and with cut
;   0 the R of the source. This is a counted kind, which ymxr_mrows does
;   not scan (BXROOM). If the start halts before the play call of the
;   first recut, every recut is left out, as the player without the ring
;   does on a stopped timer.
;
; The writer of a recut reads the timer at play. A recut after the halt
; is therefore left out. After a select that starts the timer again
; after the halt, the model stops following: the source goes on, and the
; select is that of the row.
;
; A recut before the halt moves it. The next tick reads row p = P + k.
; Its cut is F' to L', or rows 0 to R - 1 with cut 0. J is k + L' - p +
; 1 if p is from F' to L'. If the cut excludes p, p becomes F', and J is
; k + L' - F' + 1. P is then p - k.
;
; D = J T + FPH is the time from the play call of frame s to the tick of
; the halt. The halt is s + 1 + q, where q is D over L, rounded down, 0
; if D is below 0, and $7FFF0000 frames if D is 2^32 cycles or more.
; These fields are then written:
;
; - FX_FHALT is the halt, FX_FSTOP is -J, and FX_MARK is 3.
; - For a halt in frame n or before it, the select becomes 0, and
;   MARK_DONE is added to FX_MARK. A halt before the next event becomes
;   the next event.
; - FX_CRUN is the cut of the last recut that is not left out. If all
;   are left out and FX_XR is a cut, it is that cut.
; - After a start of another source FX_MARK is 0.
;
; If the record lists the recuts of a start that the model has not read
; yet, XN_LIST plus the entries (ymxr_bxsel), T is calculated first from
; the select and the count, with FX_KEY, as in ymxr_mone. FPH is then 0,
; as ymxr_bfol writes it for the first entry after a start.
;
; Before all this, the frame of each entry less s goes into a word on
; the stack. It is FX_XD plus the nibbles of FX_XDD up to the entry.
; Every register is kept.
ymxr_bres:      movem.l d0-d7/a1-a2/a4-a5,-(sp)
                move.l  FX_FIRST(a3),d0
                tst.b   FX_XN(a3)
                bpl.s   .from
                cmp.l   FX_XD(a3),d0            ; a start not read yet: its
                beq.s   .on                     ; first row in FX_XD
                bra.s   .other
.from:          cmp.l   FX_FROM(a3),d0
                beq.s   .on
.other:         clr.b   FX_MARK(a3)             ; another source's start
                bra.w   .out
.on:            move.l  WS_LEFT(a0),d0
                or.l    #$FF000000,d0
                add.l   WS_NEXT(a0),d0
                tst.b   FX_XN(a3)
                bmi.w   .start                  ; a start not read yet
                move.l  d0,-(sp)                ; n
                cmp.b   #XN_LIST,FX_XN(a3)
                bcs.s   .tkey                   ; T known
ymxr_bstl       equ     *
                move.l  (a3),d1                 ; the select and the count
                and.l   #$FFFF00,d1             ; against FX_KEY
                cmp.l   FX_KEY(a3),d1
                beq.s   .tkey0
                move.l  d1,FX_KEY(a3)
                moveq   #-1,d1                  ; none yet
                move.l  d1,FX_RLIM(a3)
                move.l  d1,FX_RQ(a3)
                moveq   #7,d1
                and.b   FX_SELECT(a3),d1
                add.w   d1,d1
                lea     ymxr_mpre-2(pc),a1
                move.w  (a1,d1.w),d1            ; the prescaler
                moveq   #0,d2
                move.b  FX_COUNT(a3),d2         ; the count, 0 for 256
                bne.s   .tcount
                move.w  #256,d2
.tcount:        mulu    d2,d1
                move.w  d1,FX_T(a3)
.tkey0:         clr.l   FX_FPH(a3)              ; tick 0 at its play call
                clr.w   FX_FPHF(a3)
.tkey:          lea     -2*XN_MOST(sp),sp       ; each entry's frame
                movea.l sp,a4                   ; less s, a word, out of
                moveq   #XN_LIST-1,d6           ; FX_XD and the nibbles
                and.b   FX_XN(a3),d6
                subq.w  #1,d6                   ; the entries less 1
                move.w  FX_XD(a3),d0
                move.w  d0,(a4)+
                move.w  d6,d1
                beq.s   .unp
                lea     FX_XDD(a3),a5
                moveq   #0,d2
.un:            move.b  (a5),d2
                lsr.b   #4,d2                   ; the high nibble
                add.w   d2,d0
                move.w  d0,(a4)+
                subq.w  #1,d1
                beq.s   .unp
                moveq   #15,d2
                and.b   (a5)+,d2                ; the low nibble
                add.w   d2,d0
                move.w  d0,(a4)+
                subq.w  #1,d1
                bne.s   .un
.unp:           movea.l sp,a4
                moveq   #-1,d4                  ; L over T: Lq at 4(sp), -1
                move.l  d4,-(sp)                ; before its division, and
                move.l  d4,-(sp)                ; Lr.f at (sp)
                movea.l d4,a2                   ; kq, -1 before a division
                lea     FX_XC(a3),a5
                move.l  FX_FSTOP(a3),d5         ; P, P0 at first: in
                not.l   d5                      ; FX_FSTOP complemented, or
                moveq   #0,d0                   ; row F of cut FX_XR, row 0
                move.b  FX_XR(a3),d0            ; under cut 0 (ymxr_bfol)
                bmi.s   .p0                     ; J d4 past the first entry
                move.b  d0,FX_CRUN(a3)          ; the cut, every recut out
                moveq   #0,d5
                cmp.b   #XN_LIST,FX_XN(a3)
                bcs.s   .ffol                   ; a following's
                tst.b   d0                      ; a start's: J the start's
                bne.s   .scut                   ; halt
                move.l  FX_ROWS(a3),d4          ; R under cut 0
                tst.b   FX_SHAPE(a3)
                bne.s   .p0
                movea.l FX_FIRST(a3),a1
                move.l  DT_ROWS-DT_PAYLOAD(a1),d4
                bra.s   .p0
.scut:          bsr.w   ymxr_xrows              ; F and L (start.S)
                move.l  d0,d5
                move.l  d1,d4
                sub.l   d0,d4
                addq.l  #1,d4                   ; L - F + 1
                bra.s   .p0
.ffol:          tst.b   d0
                beq.s   .p0
                bsr.w   ymxr_xrows              ; F (start.S)
                move.l  d0,d5
.p0:            movea.l WS_TUNE(a0),a1          ; the cut index
                adda.l  TF_CUTS(a1),a1
.entry:         moveq   #0,d0
                move.w  (a4)+,d0                ; d, the frames less s
                move.l  a2,d1
                bmi.s   .div                    ; kq and r.f unknown
                sub.w   -4(a4),d0               ; the frames past the last
                beq.w   .kr                     ; entry
                cmp.w   #XD_STEPS,d0
                bhi.s   .redo
                move.l  4(sp),d2                ; Lq
                bpl.s   .lt
                addq.l  #1,d2
                bne.s   .redo                   ; Lq past a word
                moveq   #0,d3
                move.w  FX_T(a3),d3
                move.l  WS_L(a0),d1
                swap    d1
                cmp.w   d3,d1
                bcc.s   .none
                swap    d1
                divu    d3,d1                   ; Lr and Lq
                move.w  d1,d2
                move.w  WS_LF(a0),d1            ; Lr.f
                move.l  d1,(sp)
                move.l  d2,4(sp)
                bra.s   .t
.none:          moveq   #-2,d1
                move.l  d1,4(sp)
                bra.s   .redo
.lt:            move.l  (sp),d1                 ; Lr.f
.t:             move.w  FX_T(a3),d3
                swap    d3
                clr.w   d3                      ; T.0
                subq.w  #1,d0
.step:          add.l   d1,d7                   ; a frame on: r.f + Lr.f,
                bcs.s   .over                   ; less T where it reaches T,
                cmp.l   d3,d7                   ; and kq + Lq
                bcs.s   .kq
.over:          sub.l   d3,d7
                addq.l  #1,a2
.kq:            adda.l  d2,a2
                dbra    d0,.step
                bra.s   .kr
.redo:          move.w  -2(a4),d0               ; d
.div:           move.w  WS_LW(a0),d1
                beq.s   .frac
                mulu    d0,d1                   ; d L, L a whole word
                moveq   #0,d2                   ; f
                bra.s   .y
.frac:          bsr.w   ymxr_mtimes             ; d L and f
.y:             move.l  FX_FPH(a3),d3           ; Y, d L - FPH
                beq.s   .yt
                bmi.s   .early
                sub.l   d3,d1
                bcc.s   .yt
                moveq   #0,d3                   ; Y below 0: k 0
                bra.w   .lost
.early:         sub.l   d3,d1
                bcs.s   .yf
                moveq   #-1,d1                  ; Y 2^32 or more
                bra.w   .wide
.yf:            sub.w   FX_FPHF(a3),d2          ; and FPH's fraction after
                bcc.s   .yt                     ; a timer change
                subq.l  #1,d1
.yt:            moveq   #0,d3
                move.w  FX_T(a3),d3
                swap    d1
                cmp.w   d3,d1
                bcc.w   .qw                     ; kq past a word
                swap    d1
                divu    d3,d1                   ; r and kq
                moveq   #0,d3
                move.w  d1,d3
                movea.l d3,a2                   ; kq
                move.w  d2,d1
                move.l  d1,d7                   ; r.f
.kr:            move.l  a2,d3                   ; k: kq, less 1 where r.f
                tst.l   d7                      ; is 0
                bne.s   .k
                subq.l  #1,d3
                bcc.s   .k
                moveq   #0,d3
.k:             moveq   #0,d0
                move.b  (a5)+,d0                ; the cut, or XC_SELECT
                cmp.l   d3,d4
                bhi.s   .live                   ; the halt past the entry
.past:          cmp.b   #XC_SELECT,d0           ; past the halt: a recut is
                beq.s   .ends                   ; left out, and a restart
                dbra    d6,.pget                ; ends the following
                bra.s   .done
.pget:          move.b  (a5)+,d0
                bra.s   .past
.ends:          moveq   #0,d4
                bra.s   .lnext
.loose:         cmp.b   #XC_SELECT,d0
                beq.s   .lnext
                move.b  d0,FX_CRUN(a3)          ; a recut of the source that
.lnext:         dbra    d6,.lget                ; runs on
                bra.s   .done
.lget:          move.b  (a5)+,d0
                bra.s   .loose
.live:          cmp.b   #XC_SELECT,d0
                beq.s   .next                   ; a select on a counting timer
                move.b  d0,FX_CRUN(a3)          ; the recut, left in
                beq.s   .whole
                lsl.w   #3,d0                   ; F' and L' out of the cut
                move.l  -2(a1,d0.w),d1          ; index at a1, as
                move.l  -6(a1,d0.w),d0          ; ymxr_xrows reads them
                bra.s   .rows
.whole:         move.l  FX_ROWS(a3),d1
                subq.l  #1,d1                   ; L', R - 1 under cut 0, and
.rows:          move.l  d5,d2
                add.l   d3,d2                   ; p
                cmp.l   d0,d2
                blt.s   .first
                cmp.l   d1,d2
                ble.s   .inside
.first:         move.l  d0,d2                   ; p outside the cut: row F'
.inside:        sub.l   d2,d1
                add.l   d3,d1
                addq.l  #1,d1
                move.l  d1,d4                   ; J
                move.l  d2,d5
                sub.l   d3,d5                   ; P
.next:          dbra    d6,.entry
                bra.s   .done
.qw:            swap    d1
                tst.w   d2
                bne.s   .wide
                subq.l  #1,d1                   ; a tick at the play call
.wide:          move.l  d1,d3                   ; comes after it
                moveq   #0,d0
                move.w  FX_T(a3),d0
                bsr.w   ymxr_mfq                ; k
                movea.l WS_TUNE(a0),a1          ; the cut index again
                adda.l  TF_CUTS(a1),a1          ; (ymxr_mfq)
.lost:          movea.w #-1,a2                  ; kq and r.f unknown
                bra.w   .k
.done:          lea     8+(2*XN_MOST)(sp),sp    ; L over T, the frames
                move.l  (sp)+,d2                ; n
                tst.l   d4
                bne.s   .follow
                clr.b   FX_MARK(a3)             ; restarted: the source runs
                st      FX_FSTOP(a3)            ; on, its select the row's
                bra.w   .out
.follow:        move.l  d4,d0
                neg.l   d0
                move.l  d0,FX_FSTOP(a3)         ; -J
                moveq   #0,d0                   ; D = J T
                move.w  FX_T(a3),d0
                move.l  d4,d1
                swap    d1
                tst.w   d1
                beq.s   .low
                mulu    d0,d1                   ; J's high word times T
                swap    d1
                tst.w   d1
                bne.s   .far                    ; 2^32 cycles or more
                move.l  d4,d3
                mulu    d0,d3
                add.l   d1,d3
                bcs.s   .far
                bra.s   .ph
.low:           move.l  d4,d3
                mulu    d0,d3
.ph:            move.l  FX_FPH(a3),d0           ; + FPH
                beq.s   .dl
                bmi.s   .before
                add.l   d0,d3
                bcs.s   .far
                bra.s   .dl
.before:        add.l   d0,d3
                bcc.s   .zero                   ; D below 0
.dl:            move.l  d3,d5                   ; D and its fraction
                move.w  FX_FPHF(a3),d6          ; (ymxr_mqf)
                tst.w   WS_G(a0)
                bne.w   .near
                moveq   #0,d0                   ; q, D over L rounded down,
                move.w  WS_LW(a0),d0            ; in one division where L is
                beq.s   .slow                   ; a whole word and q a word
                cmp.l   d0,d3
                bcs.s   .zero                   ; D below L
                move.l  d3,d1
                divu    d0,d1
                bvs.s   .mfq
                moveq   #0,d3
                move.w  d1,d3
                bra.s   .got
.slow:          cmp.l   WS_L(a0),d3
                bcs.s   .zero
.mfq:           bsr.w   ymxr_mfq
                bsr.w   ymxr_mqf
                bra.s   .got
.far:           move.l  #$7FFF0000,d3
                bra.s   .got
.zero:          moveq   #0,d3
.got:           tst.w   WS_G(a0)
                beq.s   .gh
                moveq   #0,d0                   ; not near
.gn:            move.l  a3,d1
                bsr.w   ymxr_mhset
.gh:            add.l   FX_FSTART(a3),d3        ; the halt
                move.l  d3,FX_FHALT(a3)
                move.b  #3,FX_MARK(a3)
                cmp.l   d2,d3
                bgt.w   .event
.hnow:          move.l  d3,d0                   ; its test where it is near
                sub.l   d2,d0                   ; frame n (#473, decision 1)
                move.l  a3,d1
                bsr.w   ymxr_mhnow
                clr.b   FX_SELECT(a3)           ; the halt in frame n or
                bset    #4,FX_MARK(a3)          ; before it, MARK_DONE
                bra.w   .out
.near:          move.l  a1,-(sp)                ; q by the near rule
                bsr.w   ymxr_mqn
                movea.l (sp)+,a1
                tst.l   d0
                beq.s   .gn
; The code of a frame has its recut after the tests of near events. A
; halt within G after the play call of the last entry is therefore in the
; next frame, and it is not near.
                moveq   #0,d1
                move.w  FX_XE(a3),d1            ; the last entry's frame, less
                subq.l  #1,d1                   ; s + 1
                cmp.l   d1,d3
                bne.s   .gn
                move.l  d3,-(sp)
                move.l  d5,d3                   ; q without G is one more if
                moveq   #0,d0                   ; the tick is after the play
                move.w  WS_LW(a0),d0            ; call
                bsr.w   ymxr_mfq
                bsr.w   ymxr_mqf
                cmp.l   (sp)+,d3
                sne     d0
                not.b   d0                      ; -1 if the tick is before it
                bra.w   .gn
; A start that the model has not read yet (XN_START in FX_XN; emits.S,
; EHEAD). d0 is n. It is followed from frame s + 1 in FX_FSTART
; (ymxr_mone, ETAKES). The halt goes into FX_FHALT, and FX_MARK becomes
; 1 (ymxr_bstq). If there is no halt to come, ymxr_mone has written the
; select and FX_MARK (ymxr_bste). A read in frame s leaves the start to
; a later read.
.start:
ymxr_bsts       equ     *
                move.l  d0,d2                   ; n
                cmp.l   FX_FSTART(a3),d2        ; s + 1
                blt.s   .out                    ; frame s
                move.l  d2,-(sp)
                movea.l a3,a2
                lea     .ended(pc),a4
                lea     .fol(pc),a5
                bra.w   ymxr_mone
.fol:           add.l   FX_FSTART(a3),d3        ; the halt, s + 1 + q
                move.l  d3,FX_FHALT(a3)
                move.b  #1,FX_MARK(a3)
ymxr_bstq       equ     *
                move.l  (sp)+,d2                ; n
                cmp.l   d2,d3
                bgt.s   .event
                bra.s   .hnow
.ended:         move.l  FX_FSTART(a3),d0        ; the halt in frame s + 1, or
                sub.l   (sp)+,d0                ; the following ended
                move.l  a3,d1
                bsr.w   ymxr_mhnow
ymxr_bste       equ     *
                bra.s   .out
.event:         cmp.l   WS_NEXT(a0),d3
                bge.s   .out
                move.l  d3,WS_NEXT(a0)          ; before the next event
                sub.l   d3,d2                   ; minus the frames to it,
                move.b  WS_LEFT(a0),d0          ; under the high byte
                move.l  d2,WS_LEFT(a0)
                move.b  d0,WS_LEFT(a0)
.out:
ymxr_bresd:     movem.l (sp)+,d0-d7/a1-a2/a4-a5
                rts

; For a claim that stops the timer of the record a3 while it lists recuts
; (play.S, ymxr_clentry). A start that the model has not read yet, with
; XN_START in FX_XN, is dropped. Any other list is resolved for the running cut
; (ymxr_bres).
ymxr_bstop:     tst.b   FX_XN(a3)
                bpl.w   ymxr_bres
                clr.b   FX_MARK(a3)
                rts

; Resolves the list at a remap (effect.S, _remap). If the row resets the
; timer, the select before the reset goes into d3 (_rmk).
ymxr_brest:     bsr.w   ymxr_bres
                tst.b   d2
                bpl.s   .out
                btst    #6,d2
                beq.s   .out
                move.b  FX_SELECT(a3),d3
.out:           rts
                .endif

; The routines of the advance that add the writes of a start to the code
; of the frame at a6 (emits.S).
;
; ymxr_erow adds the values that ymxr_prow reads, after the call of a
; writer that reads the row at play. These are the running handler of
; effect d5, R in d1, and the place at row 0 from the record a3 of the
; effect. The handler comes from the shape d3 that the last start has
; left, and with the lookup from the model (ymxr_brun). For a running
; square they are the address of the vector, which names the handler of
; its row, and R negated. d3 and d5 are clobbered.
ymxr_erow:      tst.b   FX_SHAPE(a3)
                bmi.s   .square
                .if     YMXR_MAP
                move.l  a5,-(sp)
                bsr.w   ymxr_brun
                move.l  a5,(a6)+                ; the running handler
                movea.l (sp)+,a5
                .else
                move.l  a3,-(sp)
                ext.w   d3                      ; 0 the general handler, 2 to
                add.w   d3,d3                   ; 6 several columns
                lea     ymxr_bshapes(pc),a3
                adda.w  2(a3,d3.w),a3
                add.w   d5,d5
                adda.w  (a3,d5.w),a3            ; the running handler
                move.l  a3,(a6)+
                movea.l (sp)+,a3
                .endif
                move.l  d1,(a6)+                ; R
                move.l  FX_FIRST(a3),(a6)+      ; the place at row 0
                rts
.square:        add.w   d5,d5
                clr.w   (a6)+
                move.w  .vectors(pc,d5.w),(a6)+
                move.l  d1,(a6)
                neg.l   (a6)+                   ; R
                rts
.vectors:       dc.w    $134,$110,$120,$114

; Adds the call of the writer for several columns at a6 (start.S). If
; the row resets the place (bit 5 of d2), or if the running source has
; one row, this is the entry for row 0. If not, it is the entry that
; reads the row at play, with the values of ymxr_erow. d6 is the effect,
; and R is FX_ROWS of the record a3. d3 and d5 are clobbered.
ymxr_eat:
                btst    #5,d2
                bne.s   .zero
                move.b  FX_SHAPE(a3),d3
                cmp.b   #1,d3
                beq.s   .zero
                ECALL   ymxr_pw
                move.w  d6,d5
                move.l  d1,-(sp)
                move.l  FX_ROWS(a3),d1
                bsr.s   ymxr_erow
                move.l  (sp)+,d1
                rts
.zero:          ECALL   ymxr_pw0
                rts

; The handlers for each shape of the running source: for each shape,
; from -1, a table with the handler of each effect. The shape is the one
; that the last start has left, and from the frame of that start on the
; vector of the effect points to the handler.
;
; Shapes 7 to 9 are the counted ones for a marked source with a cut, as
; the identity runs them. Only the buffered player has shape 10. It is
; the handler for a target of a sync, which the player without the ring
; runs at shape 5 (sync.S, ymxr_syncenv).
ymxr_bshapes:   dc.w    ymxr_at_square-ymxr_bshapes     ; -1
                dc.w    ymxr_at_tick-ymxr_bshapes       ; 0
                dc.w    ymxr_at_one-ymxr_bshapes        ; 1, one row
                dc.w    ymxr_at_two-ymxr_bshapes        ; 2
                dc.w    ymxr_at_three-ymxr_bshapes      ; 3
                dc.w    ymxr_at_counted-ymxr_bshapes    ; 4
                dc.w    ymxr_at_envelope-ymxr_bshapes   ; 5
                dc.w    ymxr_at_countedthree-ymxr_bshapes   ; 6
                dc.w    ymxr_at_counted-ymxr_bshapes    ; 7
                dc.w    ymxr_at_envelope-ymxr_bshapes   ; 8
                dc.w    ymxr_at_countedthree-ymxr_bshapes   ; 9
                dc.w    ymxr_at_synced-ymxr_bshapes     ; 10
SHAPE_SYNCED    equ     10

; Starts the general handler a5 at the source a4 (effect.S). It adds the
; call of the writer of the effect and its values at a6. The low word of
; d4 is the offset of the entry for row 0 from ymxr_bbase, and the high
; word is the effect.
;
; If bit 5 of d2, the reset of the place, is 0 and the source before has
; several rows, the call is that of the entry that reads the row at
; play, with the values of ymxr_erow. If not, it is the entry for row 0.
; Then come the register from the record a3 of the effect, the place at
; row 0, the loop word and the loop cell d0. In a core that reads a row
; through the program counter, the place and the cell are displacements
; from the operand of the place. d1, d3 and d5 are clobbered.
ymxr_etick:     move.w  #$4EAC,(a6)+            ; jsr d16(a4)
                btst    #5,d2
                bne.s   .zero
                move.b  FX_SHAPE(a3),d3
                cmp.b   #1,d3
                beq.s   .zero
                move.w  d4,d1
                sub.w   #PT_ZERO,d1
                move.w  d1,(a6)+                ; the entry that reads the row
                move.l  DT_ROWS-DT_PAYLOAD(a4),d1
                move.l  d4,d5
                swap    d5
                bsr.w   ymxr_erow
                bra.s   .values
.zero:          move.w  d4,(a6)+
.values:
                .if     YMXR_MAP
                moveq   #0,d1
                move.b  FX_TARGET(a3),d1
                move.w  d1,FX_BLOOK(a3)         ; the model: the identity's
                .else                           ; handler and its register
                move.b  FX_TARGET(a3),d1
                .endif
                move.w  d1,(a6)+
                .if     YMXR_PCREL
                move.l  a4,d1
                sub.w   a5,d1
                sub.w   #TICK_PTR,d1
                move.w  d1,(a6)+
                .else
                move.l  a4,(a6)+
                .endif
                tst.l   d0
                bne.s   .loop
; A source that plays once: marks its start for the model (EMARK).
                EMARK   a4
                move.w  #TICK_ONCEW,(a6)+
                .if     YMXR_PCREL
                move.w  d0,(a6)+
                .else
                move.l  d0,(a6)+
                .endif
                rts
.loop:          move.w  #LOOPW,(a6)+
                .if     YMXR_PCREL
                move.l  d0,d1
                sub.w   a5,d1
                sub.w   #TICK_PTR,d1
                move.w  d1,(a6)+
                .else
                move.l  d0,(a6)+
                .endif
                rts

; Starts a square at a6 in the code of the frame. The low bytes of d0 and
; d1 are row 0 and row 1, or their entries in a transformation. a5 is the
; handler of row 0 in bank 0, and a3 the record. d2 is the control byte of
; the row. The low word of d4 is the vector, and the high word the effect.
;
; The code writes the register and the row of each of the two handlers with
; one instruction (ymxr_esrows), which no tick can split. What follows
; depends on the running handler and on bit 5 of d2:
;
; - A square, with bit 5 at 0: the place is the half that the vector names,
;   and stays (SPEC.md 1.8.4). A tick between the two writes plays a row as
;   before the start or as after it, so they have no window (effect.S,
;   _square). With deferred starts, the vector moves to the same half in bank
;   0 if the square runs in bank 1. The pass count then becomes 0, in one
;   window with the rows, since a tick of row 1 adds to it.
; - A source of one row, or bit 5 at 1: the vector is aimed at the handler of
;   row 0. If a square runs, the vector already names one of the two handlers
;   while the rows are written. This needs a window, unless the row has
;   stopped the timer (bit 6).
; - Any other source: ymxr_ps aims the vector at play, by the row that the
;   place is at.
;
; At most this is 42 bytes. d0, d1, d3 and d5 are clobbered.
ymxr_esquare:   move.b  FX_SHAPE(a3),d3
                bmi.s   .square
                btst    #5,d2
                bne.s   .aim
                cmp.b   #1,d3
                beq.s   .aim
                bsr.s   ymxr_esrows
                ECALL   ymxr_ps
                moveq   #2,d1
                move.l  d4,d5
                swap    d5
                bsr.w   ymxr_erow
                move.l  a5,(a6)+
                move.w  d4,(a6)+
                rts
.square:        btst    #5,d2
                beq.s   .keep
                btst    #6,d2
                bne.s   .aim                    ; the timer is stopped
                ELOCK
                bsr.s   .aim
                EUNLOCK
                rts
.keep:
                bra.s   ymxr_esrows
.aim:           bsr.s   ymxr_esrows
                move.w  #$21FC,(a6)+            ; move.l #handler,vector.w
                move.l  a5,(a6)+
                move.w  d4,(a6)+
                rts
; Adds the writes of the rows d0 and d1 into the two handlers of the square
; a5, each with the register of the record a3: move.l #register, 0, row,
; 0,(handler).l. d0 is clobbered.
ymxr_esrows:    bsr.s   .row
                lea     SQ_OTHER(a5),a5
                move.b  d1,d0
                bsr.s   .row
                lea     -SQ_OTHER(a5),a5
                rts
.row:           move.w  #$23FC,(a6)+
                move.b  FX_TARGET(a3),(a6)+
                clr.b   (a6)+
                move.b  d0,(a6)+
                clr.b   (a6)+
                pea     SQ_SEL(a5)
                move.l  (sp)+,(a6)+
                rts



                .if     YMXR_MAP
; Returns the running handler of effect d5 in a5, from the model in its
; record a3. The advance reads this instead of the vector.
;
; If FX_BLOOK is set and the shape has a place, it is the lookup
; instance of the kind that ymxr_kindof derives from the shape and
; FX_BSEL. If not, it is the handler of the effect for that shape
; (ymxr_bshapes). With the deferred start the handler is in the bank
; FX_BBANK. d3 and d5 are clobbered.
ymxr_brun:      add.w   d5,d5                   ; two bytes an effect
                move.b  FX_SHAPE(a3),d3
                bmi.s   .shape                  ; a square
                tst.b   FX_BLOOK(a3)
                bne.s   .look
.shape:         ext.w   d3
                add.w   d3,d3
                lea     ymxr_bshapes(pc),a5
                adda.w  2(a5,d3.w),a5
                adda.w  (a5,d5.w),a5
                rts
.look:          movem.l d0-d1,-(sp)
                bsr.w   ymxr_kindof             ; d0 the lookup kind
                mulu    #KD_SIZE,d0
                add.w   d5,d0                   ; in its descriptor, the
                lea     ymxr_kinds(pc),a5       ; effect's instance
                move.w  KD_AT(a5,d0.w),d3
                lea     ymxr_tick0-ymxr_kinds(a5),a5    ; past the reach
                adda.w  d3,a5                           ; of pc
                movem.l (sp)+,d0-d1
                rts
                .endif

                .if     YMXR_MAP
; ---------------------------------------------------------------- cut
;
; A start, a recut and a reset of the place with a cut from 1 to 127
; (cut.S), as in the player without the ring. Each adds the call of a
; writer of the play call, with its values, to the code of the frame at
; a6. It writes the record, with the model of the running handler
; (ymxr_brun), as cut.S does.
;
; - The counted kind of the identity uses ymxr_pn or ymxr_pn0 for one
;   column, and ymxr_pwk or ymxr_pw0 for several.
; - A counted lookup kind uses ymxr_plk or ymxr_pl0.
; - A recut of cnt, if that already runs, uses ymxr_pnc, and a recut of
;   any other counted kind that already runs uses ymxr_pxk.
;
; Each place is written at row F. A writer that reads the row at play
; adds the rows past F (ymxr_pcut), or leaves the place as it is if the
; running row is from F to L (ymxr_pnc, ymxr_pxk).

; Starts a source with a cut from 1 to 127 at the frame (effect.S,
; _xcut), as ymxr_kone does in the player without the ring. Through the
; identity this is the counted kind for the columns of the source, cnt,
; env or cwide, in bank 0. Through a mapping it is ymxr_bkstart.
;
; The place is row F if the row resets it (bit 5 of d2) or if the
; running source has one row. If not, it is the running row modulo R of
; this source, or row F if that row is outside the cut. A source that
; plays once is marked for the model, as in ymxr_etick.
;
; a3 is the record, d1 the source, d2 the control byte, d4 the effect
; and a5 its cnt (effect.S, CNTOF). d0, d1, d3 to d5, a4 and a5 are
; clobbered.
ymxr_bkone:     tst.b   FX_RUN(a3)
                bne.w   ymxr_bkstart
                lsl.w   #3,d1
                movea.l WS_SOURCES-8(a0,d1.w),a4    ; its first row
                move.l  WS_SOURCES-4(a0,d1.w),d0    ; its cell, or its tag
                moveq   #7,d5                   ; marked, of one column
                cmp.l   #-2,d0
                bge.w   ymxr_bkcnt
                moveq   #4,d5                   ; counted, of one column
                cmp.l   #-5,d0
                beq.w   ymxr_bkcnt
                bra.s   ymxr_bkwide             ; two or three columns

; Writes the record of a start through a mapping (ymxr_bkstart), with
; the shape d5 and the loop row d3. It then restores the registers that
; ymxr_bkstart has saved.
ymxr_bkmodel:   move.b  d5,FX_SHAPE(a3)
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                tst.l   d3
                bpl.s   .done
                EMARK   FX_FIRST(a3)            ; a source that plays once
.done:          movem.l (sp)+,d6-d7/a1-a2
                rts

; ymxr_bkone for a source of two or three columns. d0 is its tag, -3,
; -4, -6 or -7 (ymxr_bksrc), d1 the source times 8 and a4 its first row.
; It starts env or cwide in bank 0 through ymxr_pwk or ymxr_pw0. The
; values are those of ymxr_ekput, from the row of the target in the map,
; one column in each pass. The record is written as ymxr_bkregs and
; ymxr_bkmodel do it.
ymxr_bkwide:    movem.l d2/d6-d7/a1-a2,-(sp)
                lea     WS_WIDE-4(a0),a1
                moveq   #0,d6
                move.w  (a1,d1.w),d6            ; the stride of its columns
                neg.w   d0
                moveq   #5,d5                   ; marked, 3 or 4: 8 or 9
                cmp.w   #5,d0
                bcs.s   .marked
                subq.w  #3,d0                   ; counted, 6 or 7: 5 or 6
                moveq   #2,d5
.marked:        add.w   d0,d5
                move.w  d5,-(sp)                ; the shape
                move.w  d0,d7
                subq.w  #2,d7                   ; the columns less 1
                lea     ymxr_kinds(pc),a5
                lea     14<<KD_SHIFT(a5),a2     ; env
                cmp.w   #3,d0
                beq.s   .kind
                lea     KD_SIZE(a2),a2          ; cwide
.kind:          move.w  d4,d5
                add.w   d5,d5
                move.w  KD_AT(a2,d5.w),d5
                lea     ymxr_tick0-ymxr_kinds(a5),a5    ; past the reach
                adda.w  d5,a5                   ; of pc: the instance of
                                                ; effect d4
                moveq   #0,d0
                move.b  FX_CRUN(a3),d0
                movea.l WS_TUNE(a0),a1
                adda.l  TF_CUTS(a1),a1
                lsl.w   #3,d0
                move.l  -2(a1,d0.w),d1          ; L
                move.l  -6(a1,d0.w),d0          ; F
                bsr.w   ymxr_bloop
                btst    #5,d2
                bne.s   .zero
                cmp.b   #1,FX_SHAPE(a3)
                beq.s   .zero
                ECALL   ymxr_pwk
                bsr.w   ymxr_bfl
                bra.s   .values
.zero:          ECALL   ymxr_pw0
.values:        move.l  a5,(a6)+                ; the handler
                move.w  KD_CELLS(a2),(a6)+
                move.w  #-(2*BW_BLOCK),(a6)+
                cmp.w   #1,d7
                beq.s   .two
                subi.w  #BW_BLOCK,-2(a6)        ; three columns
.two:           move.w  d4,d5
                lsl.w   #3,d5                   ; eight bytes a timer
                lea     ymxr_timers(pc),a1
                move.w  (a1,d5.w),-(sp)         ; the vector
                moveq   #0,d5
                move.b  FX_TARGET(a3),d5
                lsl.w   #3,d5
                lea     ymxr_wide-(14*8)(pc),a1
                adda.w  d5,a1                   ; the target's row of the map
                move.b  (a1),FX_BSEL(a3)        ; the first register
                bsr.w   ymxr_bsafe
                beq.s   .col
                bsr.w   ymxr_bsafev
.col:           move.w  d7,d5
                add.w   d5,d5                   ; two bytes a column at a1
                clr.b   (a6)+
                move.b  (a1,d5.w),(a6)+         ; the register
                move.l  a4,d4
                move.b  1(a1,d5.w),d2           ; the column, 0 to 2
                beq.s   .row0
                add.l   d6,d4
                subq.b  #1,d2
                beq.s   .row0
                add.l   d6,d4
.row0:          add.w   d5,d5                   ; four in the record and the
                move.l  d4,FX_FIRST(a3,d5.w)    ; descriptor: the column's row 0
                .if     YMXR_PCREL
                sub.l   a5,d4
                sub.w   KD_PTR(a2,d5.w),d4
                .endif
                move.l  d4,d2
                add.l   d0,d2                   ; the place
                .if     YMXR_PCREL
                move.w  d2,(a6)+
                .else
                move.l  d2,(a6)+
                .endif
                moveq   #0,d2                   ; the loop cell, 0 where the
                tst.l   d3                      ; source plays once
                bmi.s   .cell
                move.l  d4,d2
                add.l   d3,d2
.cell:
                .if     YMXR_PCREL
                move.w  d2,(a6)+
                .else
                move.l  d2,(a6)+
                .endif
                dbra    d7,.col
                bsr.w   ymxr_bloopw
                bsr.w   ymxr_blasto
                add.w   d1,d4
                move.w  d4,(a6)+                ; the last row's place
                move.w  (sp)+,(a6)+             ; the vector
                sf      FX_LOK(a3)
                sf      FX_BLOOK(a3)            ; the identity's handler
                move.w  (sp)+,d5
                move.b  d5,FX_SHAPE(a3)
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                movem.l (sp)+,d2/d6-d7/a1-a2
                tst.l   d3
                bpl.s   .done
                EMARK   FX_FIRST(a3)            ; a source that plays once
.done:          rts

; ymxr_bkone for a source of one column. d5 is its shape, 4 or 7, and a4
; its first row. It starts cnt, the instance a5 (effect.S, CNTOF),
; through ymxr_pn or ymxr_pn0, with values from F and L. The record is
; then written as for several columns.
ymxr_bkcnt:     move.w  d5,-(sp)                ; the shape
                move.l  a4,d3
                moveq   #0,d0
                move.b  FX_CRUN(a3),d0
                beq.w   .whole
                movea.l WS_TUNE(a0),a4
                adda.l  TF_CUTS(a4),a4
                lsl.w   #3,d0
                move.l  -2(a4,d0.w),d1          ; L
                move.l  -6(a4,d0.w),d0          ; F
                movea.l d3,a4
.rows:          btst    #5,d2
                bne.s   .zero
                cmp.b   #1,FX_SHAPE(a3)
                beq.s   .zero
                ECALL   ymxr_pn
                movem.l d0-d1,-(sp)
                move.l  DT_ROWS-DT_PAYLOAD(a4),d1   ; R
                move.w  d4,d5
                bsr.w   ymxr_erow
                movem.l (sp)+,d0-d1
                move.l  d0,(a6)+                ; F
                move.l  d1,(a6)+                ; L
                bra.s   .values
.zero:          ECALL   ymxr_pn0
.values:        move.l  a5,(a6)+                ; the handler
                clr.b   (a6)+
                move.b  FX_TARGET(a3),(a6)+     ; its register
                move.l  a4,d3
                .if     YMXR_PCREL
                sub.l   a5,d3
                sub.w   #TICKC_PTR,d3
                .endif
                move.l  d3,d5                   ; the place at row 0
                add.l   d0,d5                   ; and at row F
                .if     YMXR_PCREL
                move.w  d5,(a6)+
                .else
                move.l  d5,(a6)+
                .endif
                bsr.s   ymxr_bkloop
                add.w   d1,d3
                move.w  d3,(a6)+                ; the last row's place
                lea     ymxr_timers(pc),a5
                lsl.w   #3,d4
                move.w  (a5,d4.w),(a6)+         ; the vector
                move.l  a4,FX_FIRST(a3)
                move.b  FX_TARGET(a3),FX_BSEL(a3)
                sf      FX_LOK(a3)
                sf      FX_BLOOK(a3)            ; the identity's handler
                move.w  (sp)+,d0
                move.b  d0,FX_SHAPE(a3)
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                tst.l   d5
                bpl.s   .done
                EMARK   a4                      ; a source that plays once
.done:          rts
.whole:         move.l  DT_ROWS-DT_PAYLOAD(a4),d1
                subq.l  #1,d1                   ; L, R - 1, and F 0 under
                bra.w   .rows                   ; cut 0 (effect.S, _xnow)

; Adds the loop word and the loop cell of cnt at a6, for the cut from F
; to L, d0 and d1, of the source a4. d3 is the place at row 0. They are
; LOOPW and the place at the loop row (ymxr_bloop). If the source plays
; once, they are TICKC_ONCEW and 0, and d5 returns -1. d5 is clobbered.
ymxr_bkloop:    move.l  DT_REPEAT-DT_PAYLOAD(a4),d5     ; RR
                cmp.l   DT_ROWS-DT_PAYLOAD(a4),d5
                beq.s   .once                   ; RR at R: it plays once
                cmp.l   d0,d5
                bcs.s   .first
                cmp.l   d1,d5
                bls.s   .row                    ; F to L includes RR
.first:         move.l  d0,d5                   ; and excludes it: row F
.row:           add.l   d3,d5                   ; the place at the loop row
                move.w  #LOOPW,(a6)+
                .if     YMXR_PCREL
                move.w  d5,(a6)+
                .else
                move.l  d5,(a6)+
                .endif
                moveq   #0,d5
                rts
.once:          move.w  #TICKC_ONCEW,(a6)+
                .if     YMXR_PCREL
                clr.w   (a6)+
                .else
                clr.l   (a6)+
                .endif
                moveq   #-1,d5
                rts

; Adds the call of the writer of a recut at a6, for the record a3 and
; the effect d4. The call is that of the entry that tests the timer,
; with the values of the test (ymxr_btest), in these cases:
;
; - the record lists a recut before this one (FX_XN 2 or more,
;   ymxr_bfol), or the recuts of a start that the model has not read yet
;   (XN_LIST, ymxr_bxsel);
; - the source plays once and the model does not follow it, with FX_MARK 0, so
;   that its halt is not in the model.
;
; If the row resets the timer, the code of the frame has stopped it
; before the call. The call is then that of the entry \before, which
; tests the control register from before the stop (ymxr_btold). \row is
; the control byte of the row.
;
; If the macro has a length, the values are of that length. If not, the
; address of the byte for the length, or 0, goes on the stack for BTLEN.
; d5 is clobbered.
                .macro  BTEST   writer,testing,before,row,length
                cmp.b   #MARK_RECUTS,FX_MARK(a3)
                beq.s   .ls\~
                tst.b   FX_MARK(a3)
                bne.s   .pw\~                   ; followed
                move.l  a1,-(sp)
                bsr.w   ymxr_mhead
                move.l  DT_REPEAT-DT_PAYLOAD(a1),d5
                cmp.l   DT_ROWS-DT_PAYLOAD(a1),d5
                movea.l (sp)+,a1
                beq.s   .tt\~                   ; RR at R: it plays once
                bra.s   .pw\~
.ls\~:          cmp.b   #2,FX_XN(a3)
                bcs.s   .pw\~
.tt\~:          move.l  #$4EAC0000+((\testing-ymxr_bbase)&$FFFF),d5
                tst.b   \row
                bpl.s   .tc\~
                btst    #6,\row
                beq.s   .tc\~
                bsr.w   ymxr_btold
                move.l  #$4EAC0000+((\before-ymxr_bbase)&$FFFF),d5
.tc\~:          move.l  d5,(a6)+
                bsr.w   ymxr_btest
                .if     \?length
                move.b  #\length,-2(a6)
                .else
                move.l  d5,-(sp)                ; the length's byte
                .endif
                bra.s   .tw\~
.pw\~:
                .if     \?length=0
                clr.l   -(sp)                   ; no length's byte
                .endif
                move.l  #$4EAC0000+((\writer-ymxr_bbase)&$FFFF),(a6)+
.tw\~:
                .endm

; Writes the length of the values for the test, if BTEST has left its
; address on the stack. This comes after the values. d5 is clobbered.
                .macro  BTLEN
                move.l  (sp)+,d5
                beq.s   .nl\~
                bsr.w   ymxr_btlen
.nl\~:
                .endm

; ymxr_brecut if cnt already runs, with shape 4 or 7 through the
; identity. a5 is the instance. It adds the call of ymxr_pnc, or of its
; entry that tests the timer (BTEST), and writes FX_ROWS. The values
; come from the running cut, F to L, of the running source: the handler,
; the place at row F, L - F, the loop word, the loop cell and the place
; of the last row (ymxr_pnc1).
                .if     YMXR_PCREL
PNC_VALUES      equ     4+2+2+2+2+2
                .else
PNC_VALUES      equ     4+4+4+2+4+2
                .endif
ymxr_bkc:       move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs
                BTEST   ymxr_pnc,ymxr_pnct,ymxr_pncr,d2,PNC_VALUES
ymxr_bkc1:      movea.l FX_FIRST(a3),a4         ; row 0
                move.l  a1,-(sp)
                bsr.w   ymxr_brows              ; F and L
                movea.l (sp)+,a1
                move.l  a5,(a6)+                ; the handler
                move.l  d3,-(sp)
                move.l  a4,d3
                .if     YMXR_PCREL
                sub.l   a5,d3
                sub.w   #TICKC_PTR,d3
                .endif
                move.l  d3,d5                   ; the place at row 0
                add.l   d0,d5                   ; and at row F
                sub.l   d0,d1                   ; L - F
                .if     YMXR_PCREL
                move.w  d5,(a6)+
                move.w  d1,(a6)+
                .else
                move.l  d5,(a6)+
                move.l  d1,(a6)+
                .endif
                add.l   d0,d1                   ; L
                bsr.w   ymxr_bkloop
                add.w   d1,d3
                move.w  d3,(a6)+                ; the last row's place
                move.l  (sp)+,d3
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                sf      FX_LOK(a3)
                rts

; ymxr_kstartr for the buffered player: a start with a cut from 1 to 127
; through a mapping. It uses the counted lookup kind for the columns of
; the source, lc, le or lg, or the kind with the same columns that maps
; the write that the descriptor lists first for the target. The instance
; is in bank 0. The page is that of the form of the source (ymxr_xfill,
; ymxr_xpage), and it is filled before the call. The rest is as in
; ymxr_bkone.
ymxr_bkstart:   movem.l d6-d7/a1-a2,-(sp)
                bsr.w   ymxr_bksrc
                move.w  d5,-(sp)                ; the shape
                moveq   #1,d0                   ; lc
                cmp.w   #11,d7
                beq.s   .look
                moveq   #6,d0                   ; le, and setNoiseX's kind
                cmp.w   #14,d7                  ; past it, which maps its
                bne.s   .three                  ; first write
                cmp.b   #22,FX_TARGET(a3)
                bcs.s   .look
                addq.w  #1,d0
                bra.s   .look
.three:         moveq   #8,d0                   ; lg, and past it the kind of
                cmp.b   #21,FX_TARGET(a3)       ; every target other than
                beq.s   .look                   ; setBuzzer
                addq.w  #1,d0
.look:          move.w  d0,d7
                bsr.w   ymxr_bkind              ; a2 and a5
                movem.l d2/d4/d6,-(sp)
                move.w  d7,d2                   ; the kind
                move.w  12(sp),d0               ; the shape
                move.b  FX_TARGET(a3),d1
                bsr.w   ymxr_xfill              ; d5 the fill kind
                move.w  d4,d6                   ; the effect
                moveq   #0,d4                   ; bank 0
                bsr.w   ymxr_xpage              ; d0 the page byte
                movem.l (sp)+,d2/d4/d6
                move.w  d0,-(sp)
                bsr.w   ymxr_bkrows
                bsr.w   ymxr_bkregs
                move.w  (sp)+,d7                ; the page byte
                bsr.w   ymxr_elput
                move.w  (sp)+,d5
                st      FX_LOK(a3)              ; the instance's cache
                st      FX_BLOOK(a3)
                bra.w   ymxr_bkmodel


; Reads the source d1 of a start. It returns:
;
; - a4: its first row;
; - d6: the stride of its columns;
; - d5: the shape of the counted kind, from the tag that init writes
;   (init.S). It is 4 to 6 for a counted source of one to three columns,
;   and 7 to 9 for a marked one;
; - d7: the counted kind of the identity for its columns, cnt, env or
;   cwide.
;
; d0, d1 and a1 are clobbered.
ymxr_bksrc:     lsl.w   #3,d1
                movea.l WS_SOURCES-8(a0,d1.w),a4    ; its first row
                move.l  WS_SOURCES-4(a0,d1.w),d0    ; its cell, or its tag
                lea     WS_WIDE(a0),a1
                moveq   #0,d6
                move.w  -4(a1,d1.w),d6          ; the stride of its columns
                moveq   #7,d5                   ; marked, of one column: a
                moveq   #11,d7                  ; cell, a square or one row
                cmp.l   #-2,d0
                bge.s   .kind
                moveq   #4,d5                   ; counted, of one column
                cmp.l   #-5,d0
                beq.s   .kind
                neg.w   d0                      ; 3, 4, 6 or 7: of two or
                moveq   #5,d5                   ; three columns, marked, 8
                cmp.w   #5,d0                   ; or 9, or counted, 5 or 6
                bcs.s   .marked
                subq.w  #3,d0
                moveq   #2,d5
.marked:        add.w   d0,d5
                add.w   d0,d7                   ; env or cwide
.kind:          rts

; Returns the descriptor of kind d7 in a2, and its instance for effect
; d4 in bank 0 in a5. d5 is clobbered.
ymxr_bkind:     move.w  d7,d5
                lsl.w   #KD_SHIFT,d5
                lea     ymxr_kinds(pc),a5
                lea     (a5,d5.w),a2            ; the descriptor
                move.w  d4,d5
                add.w   d5,d5
                move.w  KD_AT(a2,d5.w),d5
                lea     ymxr_tick0-ymxr_kinds(a5),a5    ; past the reach
                adda.w  d5,a5                           ; of pc
                rts

; For a start through a mapping with the running cut, of the source a4.
; It returns F and L in d0 and d1 (ymxr_xcut) and the loop row in d3
; (ymxr_bloop), and adds the call of the writer at a6. If the row resets
; the place (bit 5 of d2), or if the running source has one row, that is
; ymxr_pl0, at row F. If not, it is ymxr_plk with the values of
; ymxr_bfl. a1 and d5 are clobbered.
ymxr_bkrows:    bsr.w   ymxr_xcut               ; F and L
                bsr.s   ymxr_bloop
                btst    #5,d2
                bne.s   .zero
                cmp.b   #1,FX_SHAPE(a3)
                beq.s   .zero
                ECALL   ymxr_plk
                bra.s   ymxr_bfl
.zero:          ECALL   ymxr_pl0
                rts

; Returns in d3 the loop row for the cut from F to L, d0 and d1, of the
; source whose first row is a4 (ymxr_xpass). It is row RR if that is
; from F to L, and otherwise row F. If the source plays once, it is -1.
ymxr_bloop:     move.l  DT_REPEAT-DT_PAYLOAD(a4),d3     ; RR
                cmp.l   DT_ROWS-DT_PAYLOAD(a4),d3
                beq.s   .once                   ; RR at R: it plays once
                cmp.l   d0,d3
                bcs.s   .first
                cmp.l   d1,d3
                bls.s   .row
.first:         move.l  d0,d3
.row:           rts
.once:          moveq   #-1,d3
                rts

; Adds the values that ymxr_prow reads at a6, after the call of a writer
; that reads the row at play. These are the values of ymxr_erow, for
; effect d4 and with R of the source whose first row is a4. They come
; from the model, before the start or the recut writes it. Then come F
; and L, d0 and d1, as longs (ymxr_pcut). d5 is clobbered.
ymxr_bfl:       movem.l d0-d1/d3,-(sp)
                move.l  DT_ROWS-DT_PAYLOAD(a4),d1   ; R
                move.w  d4,d5
                bsr.w   ymxr_erow
                movem.l (sp)+,d0-d1/d3
                move.l  d0,(a6)+                ; F
                move.l  d1,(a6)+                ; L
                rts

; Returns the registers of a start in a1, from the target in the record
; a3. There is a register every two bytes, in the order of the columns.
; For one column it is the target, at FX_TARGET. For several columns
; they are those in the row of the target in the map (ymxr_wide).
;
; It also writes row 0 of each column into the record. This is the first
; row a4 plus the stride d6 times the column that the map lists
; (ymxr_bfirst). The first register goes into the model (FX_BSEL). d5
; and d7 are clobbered.
ymxr_bkregs:    tst.w   KD_COLS(a2)
                bne.s   .wide
                move.l  a4,FX_FIRST(a3)
                lea     FX_TARGET(a3),a1
                bra.s   .first
.wide:          moveq   #0,d5
                move.b  FX_TARGET(a3),d5
                lsl.w   #3,d5
                lea     ymxr_wide-(14*8)(pc),a1
                adda.w  d5,a1                   ; the target's row of the map
                bsr.s   ymxr_bsafe
                bsr.s   ymxr_bfirst
.first:         move.b  (a1),FX_BSEL(a3)
                rts

; Writes FX_BSAFE of the record a3 for a start of several columns, and
; clears bit 0 of the stride d6. It is $FF if that bit is set, so that
; the second column has more than one value (init.S), and the first
; register, at a1, is that of a tone period. Otherwise it is 0, and Z is
; returned.
ymxr_bsafe:     sf      FX_BSAFE(a3)
                bclr    #0,d6
                beq.s   .even
                cmp.b   #8,(a1)
                bcc.s   .even
                st      FX_BSAFE(a3)
.even:          tst.b   FX_BSAFE(a3)
                rts

; Changes the first three values of ymxr_pw, which end at a6, to those
; for the write before the handler (ticks.S, TSAFE).
ymxr_bsafev:    subq.l  #WSAFE,-8(a6)           ; its address
                addq.w  #WSAFE,-4(a6)           ; the cells from there
                sub.w   #BW_SAFE,-2(a6)         ; and its columns
                rts

; Adds the offset for the place of the last row at a6, for the kind a2,
; from the address that the values of ymxr_pw have (ymxr_bsafev).
; FX_BSAFE is only read for several columns.
ymxr_blasto:    move.w  KD_LASTP(a2),(a6)+
                tst.w   KD_COLS(a2)
                beq.s   .back
                tst.b   FX_BSAFE(a3)
                beq.s   .back
                addq.w  #WSAFE,-2(a6)
.back:          rts

; Writes row 0 of each column into the record a3, from FX_FIRST on. It
; is the first row a4 plus the stride d6 times the column that the map
; lists. a1 is the row of the target in the map. d5 and d7 are
; clobbered.
ymxr_bfirst:    movem.l a1/a3,-(sp)
                move.w  KD_COLS(a2),d7
.col:           moveq   #0,d5
                move.b  1(a1),d5                ; the column, 0 to 2
                mulu    d6,d5
                add.l   a4,d5
                move.l  d5,FX_FIRST(a3)
                addq.l  #2,a1
                addq.l  #4,a3
                dbra    d7,.col
                movem.l (sp)+,a1/a3
                rts

; Adds the values of ymxr_pw at a6, after its call, for the counted kind
; of the identity that the descriptor a2 describes. The cut is from F to
; L, d0 and d1. The values are:
;
; - the handler a5;
; - the offset of its cells;
; - -BW_BLOCK times the number of columns;
; - for each column, from the last to the first: its register, from a
;   byte every two bytes at a1, its place and its loop cell (ymxr_bpc);
; - the loop word;
; - the offset for the place of the last row, and that place
;   (ymxr_blastp);
; - the vector of effect d4.
;
; d3 is the loop row, or -1 if the source plays once. d5 is clobbered.
; ymxr_ekblock has -BW_BLOCK times one, two and three columns.
ymxr_ekblock:   dc.w    -BW_BLOCK,-2*BW_BLOCK,-3*BW_BLOCK
ymxr_ekput:     movem.l d2/d6-d7,-(sp)
                move.l  a5,(a6)+                ; the handler
                move.w  KD_CELLS(a2),(a6)+
                move.w  KD_COLS(a2),d7          ; the columns less 1
                move.w  d7,d5
                add.w   d5,d5
                move.w  ymxr_ekblock(pc,d5.w),(a6)+
                tst.w   d7                      ; one column
                beq.s   .col
                tst.b   FX_BSAFE(a3)
                beq.s   .col
                bsr.s   ymxr_bsafev
.col:           move.w  d7,d2
                add.w   d2,d2                   ; two bytes a column at a1
                moveq   #0,d5
                move.b  (a1,d2.w),d5
                move.w  d5,(a6)+                ; the register
                add.w   d2,d2                   ; four in the record and the
                bsr.s   ymxr_bpc                ; descriptor
                dbra    d7,.col
                bsr.w   ymxr_bloopw
                bsr.w   ymxr_blasto
                bsr.w   ymxr_blastp
                bsr.w   ymxr_bvec
                movem.l (sp)+,d2/d6-d7
                rts

; Adds the values of ymxr_pl at a6, after its call, for the counted
; lookup kind that the descriptor a2 describes. The cut is from F to L,
; d0 and d1. The values are:
;
; - the offset of the descriptor from ymxr_bbase;
; - the instance a5;
; - the page byte d7, in the low byte of a word, with the coarse
;   register or 0 in the high byte (PLOOK);
; - the loop word;
; - the place of the last row (ymxr_blastp);
; - for each column, from the first to the last: its register, from a
;   byte every two bytes at a1, its place and its loop cell (ymxr_bpc);
; - the vector of effect d4.
;
; d3 is the loop row, or -1 if the source plays once. d5 and a1 are
; clobbered.
ymxr_elput:     movem.l d2/d6-d7,-(sp)
                pea     ymxr_bbase(pc)
                move.l  a2,d5
                sub.l   (sp)+,d5
                move.w  d5,(a6)+                ; the descriptor
                move.l  a5,(a6)+                ; the instance
                clr.b   (a6)+
                move.b  d7,(a6)+                ; the page byte
                tst.w   KD_COLS(a2)
                beq.s   .loop
                tst.b   FX_BSAFE(a3)
                beq.s   .loop
                move.b  (a1),d5                 ; the coarse register, past
                addq.b  #1,d5                   ; the fine one
                move.b  d5,-2(a6)
.loop:          bsr.s   ymxr_bloopw
                tst.w   KD_LASTP(a2)
                beq.s   .cols
                bsr.s   ymxr_blastp
.cols:          move.w  KD_COLS(a2),d7
                moveq   #0,d2                   ; four bytes a column
.col:           moveq   #0,d5
                move.b  (a1),d5
                addq.l  #2,a1
                move.w  d5,(a6)+                ; the register
                bsr.s   ymxr_bpc
                addq.w  #4,d2
                dbra    d7,.col
                bsr.s   ymxr_bvec
                movem.l (sp)+,d2/d6-d7
                rts

; Adds the place and the loop cell of a column at a6: the place at row
; F, d0, and the loop cell at row d3, or 0 if d3 is -1. The offsets of
; the column in the record a3 and the descriptor a2 are d2 bytes
; further. Both count from row 0 of the column. With YMXR_PCREL they are
; displacements from the read of the column in the handler a5. d5 and d6
; are clobbered.
ymxr_bpc:       move.l  FX_FIRST(a3,d2.w),d5    ; the column's row 0
                .if     YMXR_PCREL
                sub.l   a5,d5
                sub.w   KD_PTR(a2,d2.w),d5
                .endif
                move.l  d5,d6
                add.l   d0,d6                   ; the place
                .if     YMXR_PCREL
                move.w  d6,(a6)+
                .else
                move.l  d6,(a6)+
                .endif
                moveq   #0,d6                   ; the loop cell, 0 where the
                tst.l   d3                      ; source plays once
                bmi.s   .cell
                move.l  d5,d6
                add.l   d3,d6
.cell:
                .if     YMXR_PCREL
                move.w  d6,(a6)+
                .else
                move.l  d6,(a6)+
                .endif
                rts

; Adds the loop word of the kind a2 at a6. It is LOOPW if d3 is the loop
; row, and the word of the kind (KD_ONCEW) if the source plays once.
ymxr_bloopw:    tst.l   d3
                bpl.s   .loop
                move.w  KD_ONCEW(a2),(a6)+
                rts
.loop:          move.w  #LOOPW,(a6)+
                rts

; Adds the place of the last row, row L in d1, at a6. It is the word for
; the place of the first column at row L, as ymxr_xput writes it. d5 is
; clobbered.
ymxr_blastp:    move.l  FX_FIRST(a3),d5
                .if     YMXR_PCREL
                sub.l   a5,d5
                sub.w   KD_PTR(a2),d5
                .endif
                add.w   d1,d5
                move.w  d5,(a6)+
                rts

; Adds the word address of the vector of effect d4 at a6. d5 is
; clobbered.
ymxr_bvec:      move.l  a1,-(sp)
                move.w  d4,d5
                lsl.w   #3,d5                   ; eight bytes a timer
                lea     ymxr_timers(pc),a1
                move.w  (a1,d5.w),(a6)+
                movea.l (sp)+,a1
                rts

; For a recut that has joined the list (ymxr_bxsel), if cnt runs
; (ymxr_brecut). The writer is the entry that tests the timer (BTEST),
; because the list has a recut before this one. The lookup instance does
; not run (BXROOM). The rest is as in ymxr_bkc.
ymxr_blcnt:
                move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs
                move.l  #$4EAC0000+((ymxr_pnct-ymxr_bbase)&$FFFF),(a6)+
                move.w  d4,d5
                add.w   d5,d5
                add.w   d5,d5
                lea     ymxr_btests(pc),a4
                move.l  (a4,d5.w),(a6)+         ; the test's values
                move.b  #PNC_VALUES,-2(a6)
                bra.w   ymxr_bkc1

; Moves a source of one column through the identity to cnt (ymxr_brecut,
; .fmove). .fmove has added the call of ymxr_pn, and this adds the
; values that ymxr_pn reads, as ymxr_bkcnt does for a start:
;
; - the values of ymxr_erow for the running handler, from the model
;   before the move;
; - F and L of the kept cut;
; - the handler, the running register (FX_BSEL), the place at row F, the
;   loop word and the loop cell (ymxr_bkloop), and the place of the last
;   row;
; - the word address of the vector. With the deferred start it is 2
;   more, because a move does not change the pass count of the effect
;   (ymxr_paim).
;
; The record then has the shape of cnt, 4 for a counted source and
; otherwise 7, and the handler of the identity. With the deferred start,
; the instance is in the running bank if a start is pending
; (ymxr_bkbank), and otherwise FX_BBANK becomes 0 (ymxr_bkzero).
;
; a3 is the record, d4 the effect and a5 cnt in bank 0. d0, d1, d4, d5,
; a4 and a5 are clobbered.
ymxr_bkmv:      move.l  d3,-(sp)
                move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs
                movea.l FX_FIRST(a3),a4         ; row 0
                move.l  a1,-(sp)
                bsr.w   ymxr_brows              ; F and L
                movea.l (sp)+,a1
                movem.l d0-d1,-(sp)
                move.l  DT_ROWS-DT_PAYLOAD(a4),d1   ; R
                move.w  d4,d5
                bsr.w   ymxr_erow
                movem.l (sp)+,d0-d1
                move.l  d0,(a6)+                ; F
                move.l  d1,(a6)+                ; L
                move.l  a5,(a6)+                ; the handler
                clr.b   (a6)+
                move.b  FX_BSEL(a3),(a6)+       ; the running register
                move.l  a4,d3
                .if     YMXR_PCREL
                sub.l   a5,d3
                sub.w   #TICKC_PTR,d3
                .endif
                move.l  d3,d5                   ; the place at row 0
                add.l   d0,d5                   ; and at row F
                .if     YMXR_PCREL
                move.w  d5,(a6)+
                .else
                move.l  d5,(a6)+
                .endif
                bsr.w   ymxr_bkloop
                add.w   d1,d3
                move.w  d3,(a6)+                ; the last row's place
                lea     ymxr_timers(pc),a5
                lsl.w   #3,d4
                move.w  (a5,d4.w),(a6)+         ; the vector
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                cmp.b   #4,FX_SHAPE(a3)         ; a counted source's shape,
                beq.s   .shape                  ; and a marked one's 7
                move.b  #7,FX_SHAPE(a3)
.shape:         sf      FX_LOK(a3)
                sf      FX_BLOOK(a3)
                move.l  (sp)+,d3
                rts

; ymxr_recut for the buffered player (effect.S, _xunset), with the same
; classes:
;
; - The handler of a square with a cut of its two rows, and that of a
;   source of one row with any cut, go on (.fkeep).
; - A source of one column through the identity moves to cnt in bank 0
;   (.fone), through ymxr_pn (ymxr_bkmv). If cnt already runs, it is
;   recut there through ymxr_pnc (ymxr_bkc).
; - A marked source of two or three columns through the identity moves
;   to env or cwide in bank 0 (.fwide), through ymxr_pwk.
; - A source that already runs on another counted kind is recut in its
;   handler, through ymxr_pxk (.within).
; - Every other source moves to the counted lookup kind for its columns,
;   through ymxr_plk (.general).
;
; The place is the running row if that is in the cut, and otherwise row
; F. The handler of the model is the running one (ymxr_brun), and its
; first register is FX_BSEL. For several columns the registers are those
; of the row in the map that has this first register (ymxr_bmap).
;
; If the model follows the source, the record lists the recut before the
; running cut changes (ymxr_bfol). On an effect that defers a start, the
; model follows a source that loops past the recut (ymxr_mrecut). A
; recut after the first entry calls the entry of ymxr_pnc or ymxr_pxk
; that tests the timer at play (BTEST). So does a recut of a source that
; plays once and that the model does not follow.
;
; a3 is the record, d4 the effect and a5 its cnt (effect.S, CNTOF). d0,
; d1, d4, d5, a4 and a5 are clobbered.
ymxr_brecut:
                cmp.b   #MARK_RECUTS,FX_MARK(a3)
                beq.w   .listed
.cut:           lea     ymxr_park(pc),a4
                cmpa.l  FX_FIRST(a3),a4
                beq.w   .none                   ; no source to cut yet
                tst.w   FX_CUT(a3)              ; FX_CUT and FX_CRUN,
                beq.w   .none                   ; cut 0 to cut 0
                move.b  FX_SHAPE(a3),d5
                bmi.w   .fwhole
                cmp.b   #1,d5
                beq.w   .fkeep
.fmark:         tst.b   FX_MARK(a3)             ; a source following
                beq.s   .fclass                 ; follows (ymxr_bfol)
                bsr.w   ymxr_bfol
.fclass:        tst.b   FX_RUN(a3)
                bne.s   .fkind
                tst.b   d5
                beq.s   .fone
                bmi.s   .fone
                cmp.b   #7,d5
                beq.s   .fone
                cmp.b   #4,d5
                beq.s   .fone
                bcs.w   .fwide                  ; two or three columns, 2 or 3
.fkind:         cmp.b   #4,d5                   ; a counted kind, shape 4 to
                blt.w   .general                ; 10, already: .within
                bra.w   .within
; A recut that has joined the list (ymxr_bxsel), of shape 4 to 10. The
; writer of its class has an entry that tests the timer. For shape 4 or
; 7 through the identity this is cnt, and otherwise .within.
.listed:        tst.b   FX_XN(a3)
                bmi.s   .cut                    ; a start in its frame
                move.b  FX_SHAPE(a3),d5
                tst.b   FX_RUN(a3)
                bne.w   .within
                cmp.b   #4,d5
                beq.w   ymxr_blcnt
                cmp.b   #7,d5
                beq.w   ymxr_blcnt
                bra.w   .within
.fwhole:        moveq   #0,d0                   ; a square's cut of rows 0
                move.b  FX_CUT(a3),d0           ; and 1, and cut 0, its whole
                beq.w   .fkeep                  ; table
                movea.l WS_TUNE(a0),a4
                adda.l  TF_CUTS(a4),a4
                lsl.w   #3,d0
                tst.l   -6(a4,d0.w)             ; F
                bne.w   .fmark
                moveq   #1,d1
                cmp.l   -2(a4,d0.w),d1          ; L
                bne.w   .fmark
.fkeep:         move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs, on the
.none:          rts                             ; handler that runs
.fone:          cmp.b   #4,d5                   ; cnt runs where the shape is
                beq.s   .fcnt                   ; 4 or 7 through the identity
                cmp.b   #7,d5
                bne.s   .fmove
.fcnt:
                tst.b   FX_BLOOK(a3)
                beq.w   ymxr_bkc
.fmove:         ECALL   ymxr_pn
                bra.w   ymxr_bkmv
.fwide:         movem.l d2-d3/d6-d7/a1-a2,-(sp)
                move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs
                moveq   #14,d7                  ; env, and cwide for three
                cmp.b   #2,d5
                beq.s   .fw2
                moveq   #15,d7
.fw2:           bsr.w   ymxr_bkind
                bsr.w   ymxr_xhead              ; the source's first row
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                bsr.w   ymxr_brows
                bsr.w   ymxr_bloop
                ECALL   ymxr_pwk
                bsr.w   ymxr_bfl
                move.w  KD_COLS(a2),d5
                bsr.w   ymxr_bmap
                bsr.w   ymxr_ekput
                moveq   #7,d5
                add.w   KD_COLS(a2),d5
                move.b  d5,FX_SHAPE(a3)         ; 8 or 9
                sf      FX_LOK(a3)
                sf      FX_BLOOK(a3)
                bra.w   .back
; A counted kind that already runs, the lookup instance or the handler
; of the identity as the model has it. ymxr_pxk writes its places, its
; loop cells and the place of its last row, as ymxr_xput does. Its
; registers, its page byte, the vector and the cache stay as they are.
.within:        movem.l d2-d3/d6-d7/a1-a2,-(sp)
                move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs
                bsr.w   ymxr_kindof             ; d0 the lookup kind, d1 the
                tst.b   FX_BLOOK(a3)            ; identity's
                bne.s   .wkind
                move.w  d1,d0
.wkind:         lsl.w   #KD_SHIFT,d0
                lea     ymxr_kinds(pc),a2
                adda.w  d0,a2                   ; the descriptor
                bsr.w   ymxr_xhead              ; the running source
                bsr.w   ymxr_brows              ; F and L
                bsr.w   ymxr_bloop
                BTEST   ymxr_pxk,ymxr_pxkt,ymxr_pxkr,3(sp)
                move.l  d3,d7
                move.w  d4,d5
                bsr.w   ymxr_brun               ; a5 the running handler
                move.l  d7,d3
                pea     ymxr_bbase(pc)
                move.l  a2,d5
                sub.l   (sp)+,d5
                move.w  d5,(a6)+                ; the descriptor
                move.l  a5,(a6)+                ; the handler
                bsr.w   ymxr_bloopw
                bsr.w   ymxr_blastp
                move.l  d1,d5
                sub.l   d0,d5                   ; L - F
                .if     YMXR_PCREL
                move.w  d5,(a6)+
                .else
                move.l  d5,(a6)+
                .endif
                move.w  KD_COLS(a2),d7
                moveq   #0,d2                   ; four bytes a column
.wcol:          bsr.w   ymxr_bpc
                addq.w  #4,d2
                dbra    d7,.wcol
                BTLEN
                bra.w   .back
; A source through a mapping, with shape -1, 0, 2 or 3. It moves to the
; counted lookup kind for its columns, with shape 7 to 9, in bank 0, and
; to the page of its form (ymxr_xfill, ymxr_xpage).
.general:       movem.l d2-d3/d6-d7/a1-a2,-(sp)
                move.b  FX_CUT(a3),FX_CRUN(a3)  ; the kept cut runs
                moveq   #7,d6                   ; a square's
                tst.b   d5
                bmi.s   .gto
                ext.w   d5
                move.b  .gtos(pc,d5.w),d6
                bra.s   .gto
.gtos:          dc.b    7,7,8,9,4,5,6,7,8,9     ; by FX_SHAPE, 0 to 9
.gto:           move.b  d6,FX_SHAPE(a3)         ; the counted kind's shape,
                bsr.w   ymxr_kindof             ; d0 its lookup kind
                move.b  d5,FX_SHAPE(a3)         ; and the running one again
                move.w  d0,d7
                bsr.w   ymxr_bkind              ; a2 and a5
                movem.l d4/d6,-(sp)
                move.w  d7,d2                   ; the kind
                moveq   #0,d0
                move.b  d6,d0                   ; the shape
                move.b  FX_BSEL(a3),d1          ; the first register
                bsr.w   ymxr_xfill              ; d5 the fill kind
                move.w  d4,d6                   ; the effect
                moveq   #0,d4                   ; bank 0
                bsr.w   ymxr_xpage              ; d0 the page byte
                movem.l (sp)+,d4/d6
                move.w  d0,-(sp)
                bsr.w   ymxr_xhead              ; the running source
                move.l  DT_ROWS-DT_PAYLOAD(a4),FX_ROWS(a3)
                bsr.w   ymxr_brows
                bsr.w   ymxr_bloop
                ECALL   ymxr_plk
                bsr.w   ymxr_bfl
                lea     FX_BSEL(a3),a1          ; the running register
                move.w  KD_COLS(a2),d5
                beq.s   .gput
                bsr.w   ymxr_bmap
.gput:          move.w  (sp)+,d7                ; the page byte
                bsr.w   ymxr_elput
                move.b  d6,FX_SHAPE(a3)
                st      FX_LOK(a3)
.gcache:        st      FX_BLOOK(a3)
.back:          movem.l (sp)+,d2-d3/d6-d7/a1-a2
                rts

; Returns F and L of the running cut in d0 and d1 (ymxr_xcut). With cut
; 0 these are rows 0 and R - 1 of the source whose first row is a4. a1
; is clobbered.
ymxr_brows:     moveq   #0,d0
                move.l  DT_ROWS-DT_PAYLOAD(a4),d1
                subq.l  #1,d1
                tst.b   FX_CRUN(a3)
                bne.w   ymxr_xcut
                rts

; Returns in a1 the row in the map (ymxr_wide) for the running source of
; two or three columns. d5 is the number of columns less 1. It is the
; row, from targets 14 to 24, whose first register is that of the model
; (FX_BSEL), and that has a third register if d5 is 2.
ymxr_bmap:      movem.l d0-d1,-(sp)
                move.b  FX_BSEL(a3),d1
                lea     ymxr_wide(pc),a1
                moveq   #10,d0                  ; rows 14 to 24
.row:           cmp.b   (a1),d1
                bne.s   .next
                tst.b   4(a1)                   ; the third register
                beq.s   .two
                cmp.w   #2,d5
                beq.s   .found
                bra.s   .next
.two:           cmp.w   #1,d5
                beq.s   .found
.next:          addq.l  #8,a1
                dbra    d0,.row
.found:         movem.l (sp)+,d0-d1
                rts

; ymxr_xreset for the buffered player (effect.S, _xrow). With a cut from
; 1 to 127 it writes, in one window, the place of every column at row F
; of the running cut, and the place of the last row at row L. The
; handler is the running one of the model (ymxr_brun), and the offsets
; are those of its kind (ymxr_kindof). In the handler for a target of a
; sync it also writes the second place, at TWS_P2, as ymxr_ssecond does.
;
; With cut 0 it goes on to ymxr_widereset. For a source of one row it
; does not write a place. a3 is the record, and d3 the effect. d0 to d5,
; a3 and a5 are clobbered.
ymxr_bxreset:   cmp.b   #1,FX_SHAPE(a3)         ; a source of one row is at
                bne.s   .cut                    ; row 0 and moves no place
                rts
.cut:           cmp.b   #MARK_RECUTS,FX_MARK(a3)
                bne.s   .crun
                bsr.w   ymxr_bres               ; the running cut resolved
.crun:          tst.b   FX_CRUN(a3)
                beq.w   ymxr_widereset
                movem.l d6-d7/a1-a2/a4,-(sp)
                bsr.w   ymxr_xcut               ; F and L
                move.l  d0,d6                   ; row F
                move.l  d1,d7
                sub.l   d0,d7                   ; L - F, the rows past row F
                move.w  d3,d5
                bsr.w   ymxr_brun               ; a5 the running handler
                bsr.w   ymxr_kindof             ; d0 the lookup kind, d1 the
                tst.b   FX_BLOOK(a3)            ; identity's
                bne.s   .kind
                move.w  d1,d0
.kind:          lsl.w   #KD_SHIFT,d0
                lea     ymxr_kinds(pc),a2
                adda.w  d0,a2                   ; the descriptor
                ELOCK
                EHANDLER a5
                move.w  KD_COLS(a2),d4
                moveq   #0,d3                   ; four bytes a column
.col:           move.l  FX_FIRST(a3,d3.w),d0
                add.l   d6,d0                   ; the column's place at row F
                move.w  KD_PTR(a2,d3.w),d1
                .if     YMXR_PCREL
                sub.l   a5,d0
                sub.w   d1,d0
                move.w  #$337C,(a6)+            ; move.w #place,d16(a1)
                move.w  d0,(a6)+
                .else
                move.w  #$237C,(a6)+            ; move.l #place,d16(a1)
                move.l  d0,(a6)+
                .endif
                move.w  d1,(a6)+
                addq.w  #4,d3
                dbra    d4,.col
                move.l  FX_FIRST(a3),d0         ; the last row's place: the
                add.l   d6,d0                   ; first place's word at row F
                .if     YMXR_PCREL              ; plus L - F
                sub.l   a5,d0
                sub.w   KD_PTR(a2),d0
                .endif
                add.w   d7,d0
                EW1     d0,0
                move.w  KD_LASTP(a2),-2(a6)     ; at the kind's offset
                cmp.b   #SHAPE_SYNCED,FX_SHAPE(a3)
                bne.s   .unlock
                move.l  FX_FIRST2(a3),d0        ; the second place of the
                add.l   d6,d0                   ; handler of a target of a
                EPLACE0 d0,TWS_P2               ; sync, at row F
.unlock:        EUNLOCK
                movem.l (sp)+,d6-d7/a1-a2/a4
                rts
                .endif

; Returns the size in bytes of a slot for the subtune in d3, from the
; terms of FRAME_MAX for the paths that its frames can have (equates.S,
; SB_FRAME).
;
; The longest path of an effect is a word of ymxr_sbe. Its index is the
; deferred start, the lookup and the cut of the tune, bits 4 to 6 of its
; effects byte. The second half of the table is for a tune that syncs a
; voice. The tests of the near rule count if G, the word at 22 of the
; header a3, is not 0. If a3 is 0, G is 0. a1, d0 and d1 are clobbered.
ymxr_bslot:     movea.l WS_TUNE(a6),a1
                moveq   #$70,d0
                and.b   TF_EFFECTS(a1),d0
                lsr.b   #3,d0                   ; bits 4 to 6, in words
                tst.b   TF_SYNC(a1)
                bpl.s   .longest
                add.w   #16,d0
.longest:       move.w  ymxr_sbe(pc,d0.w),d1
                moveq   #SB_FRAME,d3
                moveq   #15,d0
                and.b   TF_EFFECTS(a1),d0       ; the effects the tune runs
.count:         lsr.b   #1,d0
                bcc.s   .next
                add.w   d1,d3
                tst.b   d0
.next:          bne.s   .count
                tst.b   TF_SYNC(a1)
                bpl.s   .claims
                add.w   #SB_SYNC,d3
.claims:        btst    #5,TF_SYNC(a1)          ; a claim list
                beq.s   .copy
                add.w   #SB_CLAIMS,d3
.copy:
                .if     YMXR_MAP
                tst.b   TF_EFFECTS(a1)          ; copy from frame
                bpl.s   .near
                add.w   #FX_COPY,d3
.near:
                .endif
                move.l  a3,d0
                beq.s   .end
                tst.w   22(a3)
                beq.s   .end
                add.w   #FX_NEAR,d3
.end:           moveq   #SB_END,d0
                cmp.w   d0,d3
                bcc.s   .done
                move.w  d0,d3
.done:          rts
; The longest path of an effect, from the terms of FX_LONGEST. \df is
; the deferred start of the subtune, \lk the lookup, \ct the cut and \sy
; the sync of a voice, each 0 or 1. The path is the longer one of these
; two, plus the drop of a pending start:
;
; - the stop, a recut with the cut, the start or with the lookup the
;   remap, the count, the select or with a sync the sync at a start, and
;   the windows of a pending start;
; - an arming.
                .macro  SBE     df,lk,ct,sy
                .if     YMXR_MAP
sbp\~           equ     12+(\ct*FX_RECUT)+FX_REMAP+6+6+(\sy*10)+(\df*((\lk*SB_PENDL)+(\ct*SB_PENDC)))
sba\~           equ     \df*((\lk*SB_ARML)+((1-\lk)*FX_ARM))
                .else
sbp\~           equ     12+FX_START+6+6+(\sy*10)
sba\~           equ     \df*FX_ARM
                .endif
                .if     sbp\~>sba\~
                dc.w    sbp\~+(\df*FX_DROP)
                .else
                dc.w    sba\~+(\df*FX_DROP)
                .endif
                .endm
ymxr_sbe:       SBE     0,0,0,0
                SBE     1,0,0,0
                SBE     0,1,0,0
                SBE     1,1,0,0
                SBE     0,0,1,0
                SBE     1,0,1,0
                SBE     0,1,1,0
                SBE     1,1,1,0
                SBE     0,0,0,1
                SBE     1,0,0,1
                SBE     0,1,0,1
                SBE     1,1,0,1
                SBE     0,0,1,1
                SBE     1,0,1,1
                SBE     0,1,1,1
                SBE     1,1,1,1
; The last word, with every path, is FX_LONGEST. A slot of a subtune is
; therefore at most FRAME_MAX.
                .if     YMXR_MAP
SB_EVERY        equ     12+FX_RECUT+FX_REMAP+6+16+SB_PENDL+SB_PENDC+FX_DROP
                .else
SB_EVERY        equ     12+FX_START+6+16+FX_DROP
                .endif
                .if     SB_EVERY<>FX_LONGEST
                .error  "an effect's longest path in ymxr_sbe is other than FX_LONGEST"
                .endif

; Sets up the ring at init. a3 is the header of the host, or 0 for the
; ring of two slots in the workspace. a6 is the workspace.
;
; - The indices and busy become 0.
; - The ring is divided into slots of the size that the subtune needs
;   (ymxr_bslot). Each slot gets the address of its register block, the
;   word 56, a count of 0 and the index of the next slot.
; - With the lookup, each record gets its effect (FX_BFX).
; - The addresses of the header and the ring are written into the
;   immediates of the play call and the advance, and the branch of the
;   advance at ymxr_bhpl (play.S).
; - The model is set up last (ymxr_minit), with a0 set to the workspace.
;
; The ring in the workspace is two slots of the size that the subtune
; needs, which fit in its 2 FRAME_MAX. d0 returns -1 for a ring of fewer
; than two slots, and otherwise 0. Init calls this before it claims a timer
; (init.S). d0 to d3 and a0 to a4 are clobbered.
ymxr_bring:     bsr.w   ymxr_bslot              ; d3 a slot's bytes
                move.l  a3,d0
                bne.s   .host
                lea     WS_BUF+BF_HEAD(a6),a3
                lea     WS_BUF+BF_RING(a6),a2
                move.l  a2,(a3)
                moveq   #0,d0
                move.w  d3,d0
                add.l   d0,d0                   ; two slots
                move.l  d0,4(a3)
                clr.l   16(a3)                  ; L0
                clr.l   20(a3)
.host:          clr.l   8(a3)                   ; the indices
                clr.l   12(a3)                  ; busy
                move.l  4(a3),d0                ; the slots, of a ring within
                cmp.l   #32766,d0               ; 32,766 bytes, the reach of a
                bls.s   .fits                   ; word's index
                move.l  #32766,d0
.fits:          divu    d3,d0
                cmp.w   #2,d0
                bcs.w   .small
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
                .if     YMXR_MAP
                lea     WS_FX+FX_BFX(a6),a1     ; each record's effect
                moveq   #0,d0
.fx:            move.b  d0,(a1)
                lea     FX_SIZE(a1),a1
                addq.b  #1,d0
                cmp.b   #4,d0
                bne.s   .fx
                PIECE   copy_7
                lea     ymxr_fv0(pc),a1         ; the advance's frame values,
                lea     ymxr_afv(pc),a2         ; as init writes ymxr_fv
                moveq   #14-1,d0                ; (copy.S, ymxr_copyinit)
.afv:           move.b  (a1)+,(a2)+
                dbra    d0,.afv
                ENDPIECE copy_7
                .endif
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
.sited:         move.w  #BHPL_MODEL,d0          ; the advance's branch to the
                tst.l   WS_ROWS(a6)             ; model's pass, or to the end
                bne.s   .rows                   ; of the tune where the
                move.w  #BHPL_END,d0            ; subtune has no row (play.S)
.rows:          move.w  d0,ymxr_bhpl-ymxr_bodd(a4)
                movea.l a6,a0                   ; the model's workspace
                bsr.w   ymxr_minit
                moveq   #0,d0
                rts
.small:         moveq   #-1,d0
                rts

; Returns the row for the place of a start in d3 (SPEC.md 1.8.4). A
; writer calls this inside the window of the start. The values at a2,
; after the call of the writer, are the running handler, R, and the place
; of the running handler at row 0. For a square they are the address of
; its vector, and R negated.
;
; The row is the place less the place at row 0. For a square it is 1 if
; the immediate of the handler that the vector names has the marker, bit 7,
; and otherwise 0. The row is modulo R. a1 and d3 to d5 are clobbered, and
; a2 is after the values.
ymxr_prow:      movea.l (a2)+,a1
                move.l  (a2)+,d4
                bmi.s   .half
                .if     YMXR_PCREL
                move.w  TICK_PTR(a1),d3
                ext.l   d3
                lea     TICK_PTR(a1),a1
                add.l   a1,d3
                .else
                move.l  TICK_PTR(a1),d3
                .endif
                sub.l   (a2)+,d3
                bra.s   .mod
.half:          neg.l   d4
                moveq   #0,d3
                movea.l (a1),a1                 ; the handler in the vector
                tst.b   SQ_VAL(a1)
                bpl.s   .in
                moveq   #1,d3
.mod:           cmp.l   d4,d3
                bcc.w   ymxr_rem
.in:            rts
                .if     YMXR_MAP
; ymxr_prow before a window, with one read of the place (ymxr_pn). d0
; returns the word or the long that was read there, and a1 its address.
; For a square this is the vector, or its low word in a core that reads a
; row through the program counter. d3 to d5 are clobbered, and a2 is after
; the values.
ymxr_prowo:     movea.l (a2)+,a1
                move.l  (a2)+,d4
                bmi.s   .half
                lea     TICK_PTR(a1),a1
                .if     YMXR_PCREL
                move.w  (a1),d0
                move.w  d0,d3
                ext.l   d3
                add.l   a1,d3
                .else
                move.l  (a1),d0
                move.l  d0,d3
                .endif
                sub.l   (a2)+,d3
.mod:           cmp.l   d4,d3
                bcc.w   ymxr_rem
                rts
.half:          neg.l   d4
                move.l  a1,d5
                move.l  (a1),d0
                movea.l d0,a1                   ; the handler in the vector
                moveq   #0,d3
                tst.b   SQ_VAL(a1)
                bpl.s   .at
                moveq   #1,d3
.at:            movea.l d5,a1
                .if     YMXR_PCREL
                addq.l  #2,a1
                .endif
                bra.s   .mod
; Moves a running source between the handler of the identity and a
; lookup instance (lookup_remap.S, ymxr_remap). It runs at play, because
; it reads the registers, the loop cells and the places, which a tick
; moves. It calls ymxr_move. The values after the call are the running
; handler, the handler to which it moves, the offsets of their
; descriptors from ymxr_bbase, and the word address of the vector. Bit 0
; of that word is set if a tick begins with the write before the handler
; (ticks.S, TSAFE). d0 to d5, a1 and a2 are clobbered.
ymxr_pmv:       movea.l (sp)+,a2
                movem.l d7/a4-a6,-(sp)
                movea.l a4,a1                   ; ymxr_bbase
                movea.l (a2)+,a5                ; the running handler
                movea.l (a2)+,a4                ; the handler it moves to
                move.w  (a2)+,d0
                move.w  (a2)+,d1
                movea.w (a2)+,a6                ; the vector
                move.l  a2,-(sp)                ; the return, past the values
                lea     (a1,d0.w),a2            ; the descriptors
                adda.w  d1,a1
                bsr.w   ymxr_move
                movea.l (sp)+,a2
                movem.l (sp)+,d7/a4-a6
                jmp     (a2)

; Fills a fallback page of the lookup at play (lookup_pages.S,
; ymxr_lfill and ymxr_page). Interrupts stay as they are, as in the
; player without the ring, which fills the page at the frame. The values
; are the address of the page, and a byte each for the transformation
; and the fill kind.
;
; Play runs the frames in order. The instance therefore still reads the
; page at which the frame before this one has aimed it, and the advance
; has chosen another page than that. d0, d1, d5, a1 and a2 are
; clobbered.
ymxr_pfill:     movea.l (sp)+,a1
                move.l  a4,-(sp)
                movea.l (a1)+,a4                ; the page
                moveq   #0,d0
                move.b  (a1)+,d0                ; the transformation
                move.b  (a1)+,d5                ; the fill kind
                move.l  a1,-(sp)                ; the return, past the values
                bsr.w   ymxr_tab
                bsr.w   ymxr_fill
                movea.l (sp)+,a1
                movea.l (sp)+,a4
                jmp     (a1)

; ------------------------------------- the end of the buffered code

; The end of the buffered code has the starts through a transformation,
; the move of a running source, the reset of the place and the routines
; of copy from frame, as the advance writes them. They come here because
; the tables that they read, and the routines that branch to them, are
; in cut.S and copy.S, at most 32,767 bytes further. ymxr_copylook
; (copy.S) writes the distance from ymxr_lwmap to ymxr_wcopy as a word.

; Adds the values that ymxr_prow reads after the call of a writer, for a
; start through a transformation at the row of the running handler
; (lookup_start.S). These are the values of ymxr_erow, from the model
; before the start writes it. R comes from the source a4, and the effect
; from the record a3 (FX_BFX). Every register is kept.
ymxr_elrow:     movem.l d1/d3/d5,-(sp)
                move.l  DT_ROWS-DT_PAYLOAD(a4),d1   ; R
                moveq   #0,d5
                move.b  FX_BFX(a3),d5           ; the effect
                bsr.w   ymxr_erow
                movem.l (sp)+,d1/d3/d5
                rts

; Makes a start through a transformation (lookup_start.S, ymxr_lstart),
; in place of the window. It adds the call of a writer and its values at
; a6. If the row resets the place (bit 5 of d2), or if the running
; source has one row, this is the entry for row 0. If not, it is the
; entry that reads the row at play, with the values of ymxr_elrow. The
; model gets the first register in FX_BSEL, and FX_BLOOK is set. The
; record is written as the window writes it.
;
; ymxr_elk is for the general kind, with ymxr_pk and ymxr_pk0.
; ymxr_elkind is for the kind whose descriptor is in a2, with ymxr_pl
; and ymxr_pl0. The registers are:
;
; - a5 is the instance, a4 the first row and a3 the record;
; - d0 is the loop cell, or 0 if the source plays once;
; - d1 has the vector in its low word, and for ymxr_elkind the stride in
;   its high word;
; - d2 is the control byte of the row, and d5 the page byte.
;
; d3 is clobbered, and by ymxr_elkind also d4. An arming (deferred.S,
; ymxr_arm) only calls ymxr_elkind, with the mirror in a3. It uses
; ymxr_pla and the place FX_APLACE, and leaves the cache of the record
; as it is.
ymxr_elk:       btst    #5,d2
                bne.s   .zero
                cmp.b   #1,FX_SHAPE(a3)
                beq.s   .zero
                ECALL   ymxr_pk
                bsr.s   ymxr_elrow              ; the row, read at play
                bra.s   .values
.zero:          ECALL   ymxr_pk0
.values:        move.b  FX_TARGET(a3),d3
                move.b  d3,FX_BSEL(a3)
                st      FX_BLOOK(a3)
                move.l  a5,(a6)+
                move.w  d5,(a6)+                ; the page byte
                move.w  d3,(a6)+
                move.l  a4,FX_FIRST(a3)         ; the place at row 0
                .if     YMXR_PCREL
                move.w  a4,d3
                sub.w   a5,d3
                sub.w   #LK_PTR,d3
                move.w  d3,(a6)+
                .else
                move.l  a4,(a6)+
                .endif
                tst.l   d0
                bne.s   .loop
                EMARK   a4                      ; the model
                move.w  #LK_ONCEW,(a6)+
                .if     YMXR_PCREL
                move.w  d0,(a6)+
                .else
                move.l  d0,(a6)+
                .endif
                bra.s   .vec
.loop:          move.w  #LOOPW,(a6)+
                .if     YMXR_PCREL
                move.w  d0,d3
                sub.w   a5,d3
                sub.w   #LK_PTR,d3
                move.w  d3,(a6)+
                .else
                move.l  d0,(a6)+
                .endif
.vec:           move.w  d1,(a6)+                ; the vector
                clr.b   FX_SHAPE(a3)
                st      FX_LOK(a3)
                rts

ymxr_elkind:    movem.l d2/d6-d7/a1,-(sp)
                btst    #5,d2
                bne.s   .zero
                cmp.b   #1,FX_SHAPE(a3)
                beq.s   .zero
                cmp.l   #1,FX_ROWS(a3)          ; a source of one row, copy
                beq.s   .zero                   ; from frame's: row 0
                ECALL   ymxr_pl
                bsr.w   ymxr_elrow              ; the row, read at play
                bra.s   .values
.zero:          ECALL   ymxr_pl0
.values:        lea     ymxr_bbase(pc),a1
                move.l  a2,d3
                sub.l   a1,d3
                move.w  d3,(a6)+                ; the descriptor
                move.l  a5,(a6)+                ; the instance
                clr.b   (a6)+                   ; the coarse register, below
                move.b  d5,(a6)+                ; the page byte
                move.l  d0,d7                   ; the loop word
                bne.s   .loop
                move.w  KD_ONCEW(a2),(a6)+      ; a source that plays once
                bra.s   .last
.loop:          move.w  #LOOPW,(a6)+
.last:          moveq   #0,d3                   ; the model: the lookup
                move.b  FX_TARGET(a3),d3        ; instance, its first register
                st      FX_BLOOK(a3)            ; the target where it is one
                tst.w   KD_COLS(a2)             ; column
                bne.s   .wide
                move.b  d3,FX_BSEL(a3)
                movea.l a6,a1                   ; the last row's place, below
                tst.w   KD_LASTP(a2)
                beq.s   .sel1
                addq.l  #2,a6
.sel1:          move.w  d3,(a6)+                ; the register
                move.l  a4,FX_FIRST(a3)         ; its place at row 0, and its
                .if     YMXR_PCREL              ; loop cell, or 0 where the
                move.w  a4,d3                   ; source plays once, as the
                sub.w   a5,d3                   ; loop below has them
                sub.w   KD_PTR(a2),d3
                move.w  d3,(a6)+
                move.l  d7,d2
                beq.s   .loop1
                sub.w   a4,d2                   ; as far past the place at
                add.w   d3,d2                   ; row 0 as the cell is
.loop1:         move.w  d2,(a6)+
                .else
                move.l  a4,(a6)+
                move.l  d7,(a6)+
                .endif
                bra.s   .placed
.wide:          move.l  a6,-(sp)                ; the last row's place, below
                tst.w   KD_LASTP(a2)
                beq.s   .map
                addq.l  #2,a6
.map:           lsl.w   #3,d3
; The map. ymxr_copylook aims this at ymxr_wcopy while it runs (copy.S),
; as it does at ymxr_lwmap in the player without the ring.
ymxr_lwmap      equ     *
                lea     ymxr_wide-(14*8)(pc),a1
                adda.w  d3,a1                   ; the target's row of the map
                move.b  (a1),d3                 ; and its first register
                move.b  d3,FX_BSEL(a3)          ; (SPEC.md 2.1)
.cols:          swap    d1                      ; the stride, and in bit 0
                sf      FX_BSAFE(a3)            ; whether the second column
                bclr    #0,d1                   ; changes (init.S)
                beq.s   .even
                cmp.b   #8,d3
                bcc.s   .even                   ; not a tone period
                st      FX_BSAFE(a3)
                movea.l (sp),a5                 ; the coarse register, beside
                addq.b  #1,d3                   ; the page byte (PLOOK)
                move.b  d3,-4(a5)
                movea.l -8(a5),a5               ; the instance again
.even:          move.w  KD_COLS(a2),d4
                moveq   #0,d6                   ; four bytes a column
.col:           moveq   #0,d3
                move.b  (a1)+,d3
                move.w  d3,(a6)+                ; the register
                moveq   #0,d3                   ; the column, a stride a
                move.b  (a1)+,d3                ; column from column 0; a
                beq.s   .c0                     ; register under ymxr_wcopy
                mulu    d1,d3
.c0:            move.l  d7,d2                   ; its loop cell, or 0 where
                beq.s   .once                   ; the source plays once
                add.l   d3,d2
.once:          add.l   a4,d3                   ; its place at row 0, kept for
                move.l  d3,FX_FIRST(a3,d6.w)    ; the place's reset
                .if     YMXR_PCREL
                sub.w   a5,d3                   ; the displacements from the
                sub.w   KD_PTR(a2,d6.w),d3      ; column's read
                move.w  d3,(a6)+
                tst.l   d2
                beq.s   .pc
                sub.w   a5,d2
                sub.w   KD_PTR(a2,d6.w),d2
.pc:            move.w  d2,(a6)+
                .else
                move.l  d3,(a6)+
                move.l  d2,(a6)+
                .endif
                addq.w  #4,d6
                dbra    d4,.col
                swap    d1
                movea.l (sp)+,a1
.placed:        tst.w   KD_LASTP(a2)            ; counted: the last row's
                beq.s   .vec                    ; place, R - 1 past the first
                move.l  FX_FIRST(a3),d3         ; place at row 0
                .if     YMXR_PCREL
                sub.l   a5,d3
                sub.l   #TICK_PTR,d3
                .endif
                add.w   FX_ROWS+2(a3),d3
                subq.w  #1,d3
                move.w  d3,(a1)
.vec:           move.w  d1,(a6)+                ; the vector
                move.b  KD_SHAPE(a2),FX_SHAPE(a3)
                st      FX_LOK(a3)
                tst.l   d7                      ; a source that plays once:
                bne.s   .armed                  ; the head of its start for
                move.l  (sp),d2                 ; the model (emits.S, EMARK),
                cmp.b   #$E0,d2                 ; d2 the row's control byte,
                bcc.s   .head                   ; past an arming
                cmp.b   #MARK_ROW,FX_MARK(a3)   ; a timer change
                beq.s   .armed
                clr.b   FX_MARK(a3)
                bra.s   .armed
.head:          EHEAD   FX_FIRST(a3)
.armed:         movem.l (sp)+,d2/d6-d7/a1
                rts

; Starts a square through a transformation (ymxr_lstart), as
; ymxr_esquare. The model then has a handler of the identity. a5 is the
; square and a3 the record. d4 is the level of row 0, and d0 that of row
; 1. d1 is the vector, and d2 the control byte of the row. d0, d1 and d3
; to d5 are clobbered.
ymxr_elsquare:  move.w  d1,d3
                move.b  d0,d1
                move.b  d4,d0
                moveq   #0,d4
                move.b  FX_BFX(a3),d4           ; the effect
                swap    d4
                move.w  d3,d4                   ; and its vector
                bsr.w   ymxr_esquare
                sf      FX_BLOOK(a3)
                rts

; Starts a source of one row through a transformation (ymxr_lstart). It
; adds the call of ymxr_pone and its values at a6. The model has a
; handler of the identity, and the target as its register (FX_BSEL). a5 is
; the handler, a3 the record, d0 the entry for the row and d1 the vector.
ymxr_elone:     sf      FX_BLOOK(a3)
                move.b  FX_TARGET(a3),FX_BSEL(a3)
                ECALL   ymxr_pone
                move.l  a5,(a6)+
                move.b  FX_TARGET(a3),(a6)+
                move.b  d0,(a6)+
                move.w  d1,(a6)+
                rts

; Moves the running source of effect d6 from the handler a5, which a2
; describes, to the handler a4 of the same shape, which a1 describes
; (lookup_remap.S, ymxr_remap). It adds the call of ymxr_pmv and its
; values at a6: the two handlers, the offsets of the two descriptors
; from ymxr_bbase, and the word address of the vector, with bit 0 set if
; FX_BSAFE is $FF. The handler for a target of a sync moves to a handler
; of shape 5, and the model then has that shape (ymxr_bshapes). d0 and a2
; are clobbered.
ymxr_emove:     ECALL   ymxr_pmv
                move.l  a5,(a6)+
                move.l  a4,(a6)+
                pea     ymxr_bbase(pc)
                move.l  a2,d0
                sub.l   (sp),d0
                move.w  d0,(a6)+
                move.l  a1,d0
                sub.l   (sp)+,d0
                move.w  d0,(a6)+
                move.w  d6,d0
                lsl.w   #3,d0                   ; eight bytes a timer
                lea     ymxr_timers(pc),a2
                move.w  (a2,d0.w),(a6)+         ; the vector
                tst.w   KD_COLS(a1)
                beq.s   .even
                tst.b   FX_BSAFE(a3)
                beq.s   .even
                addq.w  #1,-2(a6)               ; the write before it
.even:          cmp.b   #SHAPE_SYNCED,FX_SHAPE(a3)
                bne.s   .moved
                move.b  #5,FX_SHAPE(a3)
.moved:         rts

; Resets the place of a handler with several columns, with the lookup
; (effect.S, _wrow). It adds the writes to the code of the frame at a6,
; as the player without the ring makes them (start.S).
;
; The running handler comes from the model (ymxr_brun), and the offsets
; from the descriptor of its kind, that of the lookup instance or of the
; identity (ymxr_kindof). In one window it writes a place for each
; column, from the places at row 0 in the record, and for a counted kind
; the place of the last row. d3 is the effect. d0 to d5, a3 and a5 are
; clobbered.
ymxr_widereset: move.w  d3,d4
                mulu    #FX_SIZE,d4
                lea     WS_FX(a0),a3
                adda.w  d4,a3                   ; the effect's record
                cmp.b   #1,FX_SHAPE(a3)         ; a source of one row is at
                beq.s   .moves                  ; row 0 and moves no place
                move.w  d3,d5
                bsr.w   ymxr_brun               ; a5 the running handler
                bsr.w   ymxr_kindof             ; d0 the lookup kind, d1 the
                tst.b   FX_BLOOK(a3)            ; identity's
                bne.s   .kind
                move.w  d1,d0
.kind:          mulu    #KD_SIZE,d0
                move.l  a2,-(sp)
                lea     ymxr_kinds(pc),a2
                adda.w  d0,a2                   ; the descriptor
                ELOCK
                EHANDLER a5
                move.w  KD_COLS(a2),d4
                moveq   #0,d3                   ; four bytes a column
.col:           move.l  FX_FIRST(a3,d3.w),d0    ; the column's place at row 0
                move.w  KD_PTR(a2,d3.w),d1
                .if     YMXR_PCREL
                sub.l   a5,d0
                sub.w   d1,d0
                move.w  #$337C,(a6)+            ; move.w #place,d16(a1)
                move.w  d0,(a6)+
                .else
                move.w  #$237C,(a6)+            ; move.l #place,d16(a1)
                move.l  d0,(a6)+
                .endif
                move.w  d1,(a6)+
                addq.w  #4,d3
                dbra    d4,.col
                move.w  KD_LASTP(a2),d1         ; counted: the last row's
                beq.s   .reset                  ; place, R - 1 past the first
                move.l  FX_FIRST(a3),d0         ; place at row 0
                .if     YMXR_PCREL
                sub.l   a5,d0
                sub.l   #TICK_PTR,d0
                .endif
                add.w   FX_ROWS+2(a3),d0
                subq.w  #1,d0
                EW1     d0,0
                move.w  d1,-2(a6)               ; at the kind's offset
.reset:         EUNLOCK
                movea.l (sp)+,a2
.moves:         rts

; ---------------------------------------------------------------- copy

; Copy from frame (copy.S) at the advance. The routines below are used
; in place of ymxr_csome, ymxr_copywide, ymxr_copystart and ymxr_cxon,
; which are still assembled in the buffered core.
;
; ymxr_afv has the frame values of the advance, a byte for each register
; from R0 to R13. They are the values after the frames that the advance
; has written. The play calls write them into ymxr_fv (emits.S, EFV).
; Init copies ymxr_fv0 into them (ymxr_bring).
ymxr_afv:       dcb.b   14,0
                .even

; CPUT for the buffered player (columns.S). It adds the frame value d4
; of register d5 to the code of the frame at a6, as move.b
; #value,d16(a4), into the immediate that ymxr_cptr lists. This is only
; done if the owner of the register is an effect whose vector the frames
; have aimed at its handler of copy from frame (copy.S, ymxr_cxon). If
; the vector is elsewhere, the write is left out, because the next aim
; writes the immediate first. d5 and a5 are clobbered.
ymxr_bcput:     move.l  d6,-(sp)
                lea     ymxr_cown(pc),a5
                move.b  (a5,d5.w),d6            ; the owner, the effect plus 1
                subq.b  #1,d6
                btst    d6,ymxr_xon(pc)
                beq.s   .out                    ; its vector elsewhere
                add.w   d5,d5
                add.w   d5,d5
                lea     ymxr_cptr(pc),a5
                move.l  (a5,d5.w),d6            ; the immediate
                lea     ymxr_bbase(pc),a5
                sub.l   a5,d6
                move.w  #$197C,(a6)+            ; move.b #value,d16(a4)
                move.w  d4,(a6)+
                move.w  d6,(a6)+
.out:           move.l  (sp)+,d6
                rts

; The read of each effect at the head of the paths of a row that sets a
; column of the effect, as in ymxr_csome (copy.S, CSOME). It also adds
; the write that aims the vector back at the handler in the record,
; move.l #handler,vector.w, to the code of the frame at a6. Init writes
; the read of the effect at BCSOME_READ, and a bsr.w over the one in the
; row (play.S, ymxr_copysites).
;
; With the deferred start the row reads the record as the player without
; the ring does (deferred.S, ymxr_pend). The bit of the effect in
; WS_XPEND is cleared (ymxr_bcxon) if FX_PENDING is 0, so if the switch
; of the model has come or a start is not armed. It is also cleared if
; FX_PENDING is $FE, a switch that the model does not predict. A start
; that the model has yet to switch leaves the bit set.
                .macro  BCSOME  i,vector
                st      WS_CDIRTY(a0)
                btst    #\i,ymxr_xon(pc)
                beq.s   .k\~
                move.w  #$21FC,(a6)+            ; move.l #handler,vector.w
                move.l  4*\i+ymxr_xback(pc),(a6)+
                move.w  #\vector,(a6)+
                move.l  a2,-(sp)
                lea     ymxr_xon(pc),a2
                bclr    #\i,(a2)
                movea.l (sp)+,a2
.k\~:           move.b  $7FFF(a1),d2
                rts
                .endm
ymxr_bcsome:    BCSOME  3,$114
ymxr_bcsome2:   BCSOME  2,$120
                BCSOME  1,$110
                BCSOME  0,$134
BCSOME_SIZE     equ     ymxr_bcsome2-ymxr_bcsome
BCSOME_READ     equ     BCSOME_SIZE-6

; ymxr_copywide for the buffered player. In a tune that copies from
; frame, init aims the call of ymxr_widestart in each effect at this
; (copy.S, ymxr_copyinit). The tag of copy from frame goes on to the
; start below, and every other tag to ymxr_widestart.
ymxr_bcopywide: cmp.l   #-7,d0
                beq.s   ymxr_bcopystart
                bra.w   ymxr_widestart
ymxr_bcfx:      dc.w    0,FX_SIZE,FX_SIZE*2,FX_SIZE*3   ; each record past
                                                        ; WS_FX
; Adds the values of one column of a start of copy from frame
; (ymxr_bcopystart). They are those of EWDATA (emits.S) with a loop cell
; that is the place at row 0: the register that the map has for the
; slot, and then twice the place of the column with that number, which
; is a4 plus FV_STRIDE bytes for each column (ymxr_bc14). The place also
; goes into the record of the effect. a2 is the row of the target in the
; map, a5 the handler and a3 the record. d4 and d5 are clobbered.
                .if     FV_STRIDE<>14
                .error  "ymxr_bcopystart reads a column each 14 bytes"
                .endif
                .macro  BCDATA  ptr,first,at
                move.b  \at(a2),d4              ; the register it selects
                move.w  d4,(a6)+
                moveq   #0,d5
                move.b  ymxr_bc14(pc,d4.w),d5   ; its column's offset
                add.l   a4,d5                   ; the place at row 0, kept for
                move.l  d5,\first(a3)           ; the place's reset
                .if     YMXR_PCREL
                sub.w   a5,d5
                sub.w   #\ptr,d5
                move.w  d5,(a6)+                ; the place and the loop cell
                move.w  d5,(a6)+
                .else
                move.l  d5,(a6)+
                move.l  d5,(a6)+
                .endif
                .endm
; Adds the offset of this effect in the table a5 of its kind to a5, and
; for an armed start the offset of the bank. a5 is then the handler. d4
; is clobbered.
                .macro  BCINST
                move.w  d6,d4
                add.w   d4,d4
                adda.w  (a5,d4.w),a5
                .endm

; Starts copy from frame on effect d4, as ymxr_copystart does. It adds
; the call of ymxr_pw0 and its values to the code of the frame at a6:
; the counted handler for the columns of the target, at row 0, with the
; frame value of its register as the place and the loop cell of each
; column. The record is written as ymxr_copystart writes it. The model
; of the running handler is that of the identity (FX_BLOOK), with its
; first register in FX_BSEL.
;
; The registers and the return are those of ymxr_widestart (start.S),
; and a2 is kept. An arming (deferred.S, ymxr_arm) writes the mirror,
; and the handler in the bank FX_ABANK.
ymxr_bcopystart:
                movem.l d6/a2,-(sp)             ; the effect, and the slot
                move.w  d4,d6
                add.w   d4,d4
                lea     WS_FX(a0),a3
                adda.w  ymxr_bcfx(pc,d4.w),a3   ; the effect's record
                ECALL   ymxr_pw0
.called:        moveq   #1,d0
                move.l  d0,FX_ROWS(a3)          ; R, one row
                sf      FX_BLOOK(a3)
                lea     ymxr_fv(pc),a4          ; row 0 of the column of each
                moveq   #0,d5                   ; register, the loop cell
                move.b  FX_TARGET(a3),d5
                cmp.w   #14,d5
                bcc.s   .wide
; A target of one register: the counted handler at its frame value. The
; place, the loop cell and the place of the last row are all this one
; row.
                move.b  d5,FX_BSEL(a3)
                lea     ymxr_at_counted(pc),a5
                BCINST
                move.l  a5,(a6)+                ; the handler
                move.l  #(TICKC_CELL<<16)|((-BW_BLOCK)&$FFFF),(a6)+
                move.w  d5,(a6)+                ; the register
                move.w  d5,d4                   ; FV_STRIDE times it, 16
                lsl.w   #4,d5                   ; less 2 times it
                add.w   d4,d4
                sub.w   d4,d5
                adda.w  d5,a4                   ; its frame value
                move.l  a4,FX_FIRST(a3)
                move.l  a4,d5
                .if     YMXR_PCREL
                sub.w   a5,d5
                sub.w   #TICKC_PTR,d5
                move.w  d5,(a6)+                ; the place
                move.w  d5,(a6)+                ; and the loop cell
                .else
                move.l  d5,(a6)+
                move.l  d5,(a6)+
                .endif
                move.w  #LOOPW,(a6)+            ; the one row repeats
                move.w  #TICKC_LASTP,(a6)+
                move.w  d5,(a6)+                ; the last row's place
                move.b  #4,FX_SHAPE(a3)
                bra.w   .aimed
; A target of several registers: the counted handler for its columns.
; Each column reads the frame value of its register in the map (copy.S,
; ymxr_wcopy).
.wide:          move.w  d5,d4
                lsl.w   #3,d4
                lea     ymxr_wcopy-(14*8)(pc),a2
                adda.w  d4,a2                   ; the target's row of the map
                move.b  (a2),FX_BSEL(a3)        ; and its first register
                sf      FX_BSAFE(a3)
                cmp.b   #20,d5                  ; setEnvelope: two registers
                beq.w   .two
                cmp.b   #17,d5
                bcs.w   .two
                cmp.b   #21,d5
                bhi.w   .two
                lea     ymxr_at_countedthree(pc),a5 ; setVoice and setBuzzer
                BCINST
                move.l  a5,(a6)+
                move.l  #(TWCT_CELLS<<16)|((-3*BW_BLOCK)&$FFFF),(a6)+
                BCDATA  TWCT_PTR3,FX_FIRST3,4
                BCDATA  TWCT_PTR2,FX_FIRST2,2
                BCDATA  TWCT_PTR1,FX_FIRST,0
                move.w  #LOOPW,(a6)+
                move.w  #TWCT_LASTP,(a6)+
                .if     YMXR_PCREL
                move.w  #TWCT_PTR1,d4
                .endif
                move.b  #6,FX_SHAPE(a3)
                bra.s   .last
ymxr_bc14       equ     *                       ; 14 times 0 to 13
                dc.b    0,14,28,42,56,70,84,98,112,126,140,154,168,182
.two:           lea     ymxr_at_envelope(pc),a5 ; setTone, setNoise and
                BCINST                          ; setEnvelope
                move.l  a5,(a6)+
                move.l  #(TWC_CELLS<<16)|((-2*BW_BLOCK)&$FFFF),(a6)+
                BCDATA  TWC_PTR2,FX_FIRST2,2
                BCDATA  TWC_PTR1,FX_FIRST,0
                move.w  #LOOPW,(a6)+
                move.w  #TWC_LASTP,(a6)+
                .if     YMXR_PCREL
                move.w  #TWC_PTR1,d4
                .endif
                move.b  #5,FX_SHAPE(a3)
; The place of the last row, for one row: the word for the first place.
; With YMXR_PCREL it is the displacement from the read of the first
; place, d4.
.last:          move.l  FX_FIRST(a3),d5
                .if     YMXR_PCREL
                sub.l   a5,d5
                sub.w   d4,d5
                .endif
                move.w  d5,(a6)+
.aimed:
                cmp.b   #MARK_LOOP,FX_MARK(a3)
                bne.s   .left
                clr.b   FX_MARK(a3)
.left:
                lea     ymxr_timers(pc),a2
                lsl.w   #3,d6                   ; the effect's, eight bytes a
                move.w  (a2,d6.w),(a6)+         ; timer
                movem.l (sp)+,d6/a2
                moveq   #1,d0                   ; NZ: several columns' return
                rts

; ymxr_cxon for the buffered player, at the advance. In each frame it
; tests one effect, and aims its vector at its handler of copy from
; frame, with the tests of ymxr_cxon (copy.S). It differs in where the
; values come from:
;
; - Whether the timer runs comes from the select in the record of the
;   effect, and from the select mask that the claims set (sync.S,
;   SBUSY).
; - The value of each column comes from ymxr_afv.
; - The handler that ymxr_xback keeps comes from the model (ymxr_brun).
;
; If the record has a pending start, the vector is not aimed, as in
; ymxr_cxon. The model clears FX_PENDING at the switch that it predicts.
; $FE, a switch that it does not predict, stays until a row reads the
; record (ymxr_mpf), because a tick may have switched the timer to
; another source by then.
;
; The player without the ring reads the records again in each frame in
; which a record has FX_PENDING set, from the arming to the first row of
; the effect after the switch. That read starts the tests again, and an
; effect is not aimed in that frame (play.S, ymxr_cregs). WS_XPEND has a
; bit for each such effect (deferred.S, ymxr_arm and ymxr_pend; BCSOME),
; and the frames with a bit set do the same here.
;
; The writes of the slots of the handler and of the vector are added to
; the code of the frame at a6: move.l #$RR00VV00,d16(a4) for the slot of
; each column, and then move.l #entry,vector.w. a0 is the workspace. d3
; and a2 are kept. d0 to d2, d4, d5, a1 and a3 to a5 are clobbered.
ymxr_bcxon:     move.b  ymxr_xnew(pc),d0        ; the effects to test
                bne.s   .some
                rts
.some:          lea     ymxr_xnew(pc),a5
                bclr    #7,(a5)                 ; set where the frame read
                beq.s   .test                   ; the records
                rts
.test:
                movem.l d3/a2,-(sp)             ; the block's count, the slot
                moveq   #3,d4
.find:          btst    d4,d0
                dbne    d4,.find
                bclr    d4,(a5)
                move.b  ymxr_xon-ymxr_xnew(a5),d5   ; the effects aimed
                btst    d4,d5
                bne.w   .out
                btst    d4,WS_EFFECTS(a0)
                beq.w   .out
                move.w  d4,d1
                mulu    #FX_SIZE,d1
                lea     WS_FX(a0),a1
                adda.w  d1,a1                   ; the effect's record
                cmp.b   #MARK_RECUTS,FX_MARK(a1)
                bne.s   .sel
                movea.l a1,a3                   ; its recuts resolved
                bsr.w   ymxr_bres
.sel:           tst.b   FX_SELECT(a1)           ; the select, 0 where stopped
                beq.w   .out
                lea     ymxr_timers+6(pc),a3
                move.w  d4,d1
                lsl.w   #3,d1
                tst.b   (a3,d1.w)               ; the mask, 0 where the timer
                beq.w   .out                    ; is unclaimed
                tst.b   FX_RUN(a1)              ; the identity
                bne.w   .out
                moveq   #0,d1
                move.b  FX_SHAPE(a1),d1
                subq.w  #4,d1                   ; the counted shapes of one to
                bcs.w   .out                    ; three columns, columns less 1
                cmp.w   #3,d1
                bcc.w   .out
                lea     ymxr_fv(pc),a4
                lea     ymxr_cown(pc),a3
                lea     FX_FIRST(a1),a2         ; a column's place, a long each
                move.w  d1,d2
.chk:           move.l  (a2)+,d0
                sub.l   a4,d0                   ; among the frame values: copy
                cmp.l   #13*FV_STRIDE,d0        ; from frame
                bhi.w   .out
                move.b  1(a4,d0.w),d0           ; the register
                cmp.b   #6,d0
                bcc.s   .other
                move.l  a3,-(sp)                ; R0 to R5 in a tune that
                movea.l WS_TUNE(a0),a3          ; syncs a voice (copy.S)
                tst.b   TF_SYNC(a3)
                movea.l (sp)+,a3
                bmi.w   .out
.other:         moveq   #0,d3
                move.b  (a3,d0.w),d3            ; its owner
                beq.s   .free
                subq.w  #1,d3
                cmp.w   d4,d3
                beq.s   .free
                btst    d3,d5                   ; aimed: the register's
                bne.w   .out                    ; immediate is that handler's
.free:          dbra    d2,.chk
                bset    d4,ymxr_xon-ymxr_xnew(a5)
                movea.l a1,a3                   ; the record's handler, kept
                move.w  d4,d5
                bsr.w   ymxr_brun
                lea     ymxr_xback(pc),a2
                move.w  d4,d0
                add.w   d0,d0
                add.w   d0,d0
                move.l  a5,(a2,d0.w)
                move.w  d4,d2
                mulu    #CX_SIZE,d2
                lea     ymxr_cx0(pc),a4
                adda.w  d2,a4                   ; the effect's handler
                moveq   #2,d3
                sub.w   d1,d3                   ; the slots before the first
                move.w  d3,d2                   ; column's
                lsl.w   #3,d2
                lea     (a4,d2.w),a5
                adda.w  #CX_W3,a5               ; the first column's slot
                lea     FX_FIRST(a3),a2
                lea     ymxr_cown(pc),a3
                moveq   #1,d5
                add.w   d4,d5                   ; the owner, the effect plus 1
.col:           movea.l (a2)+,a1                ; the column's frame value
                moveq   #0,d2
                move.b  1(a1),d2                ; the register
                move.w  #$297C,(a6)+            ; move.l #$RR00VV00,d16(a4)
                move.b  d2,(a6)+
                clr.b   (a6)+
                lea     ymxr_afv(pc),a1
                move.b  (a1,d2.w),(a6)+         ; the value
                clr.b   (a6)+
                lea     ymxr_bbase-2(pc),a1
                move.l  a5,d0
                sub.l   a1,d0
                move.w  d0,(a6)+                ; the slot's immediate
                move.b  d5,(a3,d2.w)
                add.w   d2,d2
                add.w   d2,d2
                lea     4(a5),a1
                move.l  a1,d0
                bsr.w   ymxr_bcimm              ; the register's immediate
                addq.l  #8,a5
                dbra    d1,.col
                .if     YMXR_PERF
                mulu    #CX_ESTEP,d3
                adda.w  d3,a4
                adda.w  #CX_E3,a4
                .else
                lsl.w   #3,d3
                adda.w  d3,a4
                adda.w  #CX_W3,a4
                .endif
                move.w  #$21FC,(a6)+            ; move.l #entry,vector.w
                move.l  a4,(a6)+
                lea     ymxr_timers(pc),a3
                lsl.w   #3,d4
                move.w  (a3,d4.w),(a6)+         ; the timer's vector
.out:           movem.l (sp)+,d3/a2
                rts
                .endif

; The immediates that init writes. Each entry has the offset of the
; immediate from ymxr_bodd, and then the field of the header that it
; addresses, or -1 for the first byte of the ring. A 0 ends the table.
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
