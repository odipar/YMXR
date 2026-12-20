; ticks.S - the macros of the tick handlers (SPEC.md 5): a timer claimed
; and released, the raster monitor's marks and waits, each shape of
; handler, the hook of a deferred start and the installer that performs
; it. init.S, stop.S, handlers.S and lookup_checks.S expand them.

; One timer claimed, where the tune runs its effect: stopped, aimed at
; its handler, enabled and unmasked.
                .macro  CLAIM   i,ctrl,keep,vector,ier,bit,tick
                btst    #\i,WS_EFFECTS(a6)
                beq.s   .no\~
                andi.b  #\keep,\ctrl.w
                lea     \tick(pc),a3
                move.l  a3,\vector.w
                move.b  #255-(1<<\bit),(\ier+4).w
                bset    #\bit,\ier.w
                bset    #\bit,(\ier+12).w
.no\~:
                .endm

; One timer handed back: stopped, disabled, masked, its pending dropped.
                .macro  RELEASE i,ctrl,keep,ier,bit
                btst    #\i,WS_EFFECTS(a6)
                beq.s   .no\~
                andi.b  #\keep,\ctrl.w
                bclr    #\bit,\ier.w
                bclr    #\bit,(\ier+12).w
                move.b  #255-(1<<\bit),(\ier+4).w
.no\~:
                .endm

; A claim of a timer the claim list names (SPEC.md 3.6, 4.2), a6 the
; workspace: in one window at level 7, the timer's vector, control
; register, enable register and mask register read, then the writes of
; CLAIM, the vector aimed at the handler the last restore of the timer
; replaced, or at the tick handler before the timer's first restore;
; past the window, the four stored in the timer's slot of the claims block
; and its bit of the claims set. d0 to d3 and a3 clobbered.
                .macro  KEEP    i,ctrl,keep,vector,ier,bit,tick
                movea.l \i*CL_STRIDE+WS_CLAIM(a6),a3
                move.l  a3,d0
                bne.s   .kept\~
                lea     \tick(pc),a3
.kept\~:        move.w  sr,-(sp)
                ori.w   #$0700,sr
                move.l  \vector.w,d0
                move.b  \ctrl.w,d1
                move.b  \ier.w,d2
                move.b  (\ier+12).w,d3
                andi.b  #\keep,\ctrl.w
                move.l  a3,\vector.w
                move.b  #255-(1<<\bit),(\ier+4).w
                bset    #\bit,\ier.w
                bset    #\bit,(\ier+12).w
                move.w  (sp)+,sr
                lea     \i*CL_STRIDE+WS_CLAIM(a6),a3
                move.l  d0,(a3)+
                move.b  d1,(a3)+
                move.b  d2,(a3)+
                move.b  d3,(a3)
                bset    #\i,WS_CLAIM+CL_CLAIMS(a6)
                .endm

; A restore (SPEC.md 3.6, 4.2, 4.7), a6 the workspace, at level 7, where
; the player has the timer of effect i: the timer stopped and its pending
; bit cleared; the host's count written to the stopped timer's data
; register where the host wrote one, which sets the count and the reload
; value, 256 as 0; the kept vector, and the player's handler kept in its
; place for the next claim (KEEP); the enable bit and the mask bit as the
; kept registers have them; and last the timer's bits of the control
; register as kept, the other timer's as they are, which starts the host's
; timer counting again. d0 and a3 clobbered.
                .macro  RESTORE i,ctrl,keep,vector,ier,bit,data
                btst    #\i,WS_CLAIM+CL_CLAIMS(a6)
                beq.s   .no\~
                andi.b  #\keep,\ctrl.w
                move.b  #255-(1<<\bit),(\ier+4).w
                lea     \i*CL_STRIDE+WS_CLAIM(a6),a3
                move.w  CL_COUNT(a3),d0
                beq.s   .vec\~
                move.b  d0,\data.w
.vec\~:         move.l  \vector.w,d0
                move.l  (a3),\vector.w
                move.l  d0,(a3)
                btst    #\bit,CL_IER(a3)
                bne.s   .ion\~
                bclr    #\bit,\ier.w
                bra.s   .imr\~
.ion\~:         bset    #\bit,\ier.w
.imr\~:         btst    #\bit,CL_IMR(a3)
                bne.s   .mon\~
                bclr    #\bit,(\ier+12).w
                bra.s   .ctrl\~
.mon\~:         bset    #\bit,(\ier+12).w
.ctrl\~:        move.b  CL_CTRL(a3),d0
                and.b   #255-\keep,d0
                or.b    \ctrl.w,d0
                move.b  d0,\ctrl.w
                bclr    #\i,WS_CLAIM+CL_CLAIMS(a6)
.no\~:
                .endm

; One select mask of the timers' table (tables.S) as the claims in d0 set
; it: the timer's where the player has it, 0 otherwise. a3 the table's
; first mask. d1 clobbered.
                .macro  SELMASK i,mask,at
                moveq   #0,d1
                btst    #\i,d0
                beq.s   .z\~
                moveq   #\mask,d1
.z\~:           move.b  d1,\at(a3)
                .endm

; The same for the immediate of a sync's test of the voices a counting
; timer writes (sync.S, SBUSY), at \site. a3 and d1 clobbered.
                .macro  SELBUSY i,mask,site
                moveq   #0,d1
                btst    #\i,d0
                beq.s   .z\~
                moveq   #\mask,d1
.z\~:           lea     \site+3(pc),a3
                move.b  d1,(a3)
                .endm

; A start pending at the stop has its hook in the running handler, and
; the next init of the same loaded player runs that handler: the hooked
; word is written back and the start dropped, as a row that drops it
; does (deferred.S, ymxr_pend). a3 clobbered.
                .macro  UNHOOK  i
                .if     YMXR_DEFER
                .if     YMXR_BUFFERED
; The buffered player's records run ahead of the play calls: the stop
; reads the installer (deferred.S, ymxr_bunhook). d0 and d1 clobbered.
                moveq   #\i,d1
                bsr.w   ymxr_bunhook
                move.w  d0,(a3)
                clr.b   \i*FX_SIZE+WS_FX+FX_PENDING(a6)
                .else
                tst.b   \i*FX_SIZE+WS_FX+FX_PENDING(a6)
                beq.s   .no\~
                movea.l \i*FX_SIZE+WS_FX+FX_HOOK(a6),a3
                move.w  \i*FX_SIZE+WS_FX+FX_HOOKW(a6),(a3)
                clr.b   \i*FX_SIZE+WS_FX+FX_PENDING(a6)
.no\~:
                .endif
                .endif
                .endm

; UNHOOK in two parts around the window of a restore (play.S,
; ymxr_restore0): UNHOOKP before the window and UNHOOKW in it. In the
; buffered player UNHOOKP reads the installer into d2 and d3 (deferred.S,
; ymxr_bunhook) and UNHOOKW writes the word; in the player without the
; ring UNHOOKW is UNHOOK. d0 to d3 clobbered.
                .macro  UNHOOKP i
                .if     YMXR_DEFER
                .if     YMXR_BUFFERED
                moveq   #\i,d1
                bsr.w   ymxr_bunhook
                move.l  a3,d2
                move.w  d0,d3
                clr.b   \i*FX_SIZE+WS_FX+FX_PENDING(a6)
                .endif
                .endif
                .endm
                .macro  UNHOOKW i
                .if     YMXR_DEFER&YMXR_BUFFERED
                movea.l d2,a3
                move.w  d3,(a3)
                .else
                UNHOOK  \i
                .endif
                .endm

; The monitor's mark: this handler's colour on the background by an
; exclusive or, 20 cycles.
                .macro  MARK    colour
                .if     YMXR_PERF
                eori.w  #\colour,PERF_COLOUR.w
                .endif
                .endm

; The other end of a mark: the same exclusive or, which puts the
; background back. It is after the write the tick makes and before the end
; of interrupt, so a nested tick of a higher timer marks and unmarks
; inside it.
                .macro  UNMARK  colour
                MARK    \colour
                .endm

; The word before a handler's first byte, COSTW bytes: the cycles of a
; tick of it in the player without the monitor (equates.S), which the play
; call reads through the timer's vector (load.S). Bit 15 marks a handler
; of a target of a sync, whose cycles rise with the sync length.
                .macro  COST    cycles
                .if     YMXR_PERF
                dc.w    \cycles
                .endif
                .endm

; The monitor's two waits. Every instruction a wait repeats is 4 or 8
; cycles, so a tick that comes in one starts at most 8 cycles late: a
; jmp (an) closes the loop, where a branch that branches is 10 cycles and
; a dbra 10 or 14.
;
; The wait for the display: the low byte of the video address counter
; moves while the chip fetches pixels, and PERF_SYNC turns of 36 cycles
; end the wait where the counter stays still. d0, d1, a1 and a2
; clobbered.
                .macro  BEAM
                lea     PERF_BEAM.w,a1
                lea     .turn\~(pc),a2
                move.w  #PERF_SYNC,d1
                move.b  (a1),d0
.turn\~:        cmp.b   (a1),d0
                bne.s   .shown\~
                subq.w  #1,d1
                bmi.s   .shown\~
                jmp     (a2)
.shown\~:
                .endm

; The bar: d0.w turns of 32 cycles, none where d0 is 0 or below. d0 and
; a1 clobbered.
                .macro  BURN
                lea     .turn\~(pc),a1
.turn\~:        subq.w  #1,d0
                bmi.s   .burnt\~
                nop
                nop
                nop
                jmp     (a1)
.burnt\~:
                .endm

; The end of a handler's path: an rte, and with callbacks four bytes after
; it, the room a jmp (xxx).l needs where init writes one over the rte to a
; host's callback (init.S, ymxr_ends). The label \at is the rte's.
                .macro  RETURN  at
\at:            rte
                .if     YMXR_CALLBACKS
                dc.w    0,0
                .endif
                .endm

; The end of a path that ends a pass, the loop's or the halt's. With the
; deferred start in a buffered core, a branch to the pass tail of the
; effect \inst in this bank, the general handler's (TICK), which adds 1
; to the effect's pass count before its end of interrupt, so ymxr_ptailn
; reads whether the tick that ends the running pass has come (buffer.S).
; A label of the second bank is past ymxr_bank1, and the handlers of the
; first come before it. Otherwise the end of interrupt, and the rte at
; \at.
                .macro  PASSEND inst,colour,eoi,eoir,at
                UNMARK  \colour
                .if     YMXR_BUFFERED&YMXR_DEFER
                .if     ^^defined ymxr_bank1
                bra.w   \{inst}_pass1
                .else
                bra.w   \{inst}_pass0
                .endif
                .else
                .if     YMXR_AEOI=0
                move.b  #\eoi,\eoir.w
                .endif
                RETURN  \at
                .endif
                .endm

; A tick (SPEC.md 5): the place's row to the target, the place advanced;
; on the marker, the place to row RR, or the timer stopped. No register is
; used: the place is the write's operand, stepped in place. The interrupt
; level drops once the place is stepped, so a higher timer may nest in the
; rest of the tick, and a frame that nests there reads the place at the
; next row, as after the rte (SPEC.md 5.1.2); the in-service bit is
; cleared by hand, as software end-of-interrupt mode requires. The loop
; cell, the place of row RR, is the immediate of the move at the head of
; the marker's path; a start writes a bra.s to the halt over that move's
; first word where the source plays once (TICK_ONCEW), and the move's
; first word where it repeats (LOOPW).
                .macro  TICK    name,eoi,eoir,ctrl,keep,ier,bit,colour,inst
                COST    COST_ROW+COST_ABS
\name:
                MARK    \colour
\{name}_row:    move.b  #8,YM_SELECT.w          ; +3: the target register
                .if     YMXR_PCREL
                move.b  \{name}_last(pc),YM_SELECT+2.w ; +8: the place, a
                .else                           ; displacement under YMXR_PCREL
                move.b  ($12345678).l,YM_SELECT+2.w ; +8: the place
                .endif
                bmi.s   \{name}_last
\{name}_step:
                .if     YMXR_PCREL
                addq.w  #1,($12345678).l        ; +2: the place, stepped
                .else
                addq.l  #1,($12345678).l        ; +2: the place, stepped
                .endif
                .if     YMXR_NEST
\{name}_sr:     move.w  #$2500,sr
                .endif
                UNMARK  \colour
                .if     YMXR_AEOI=0
                move.b  #\eoi,\eoir.w
                .endif
                RETURN  \{name}_x1
\{name}_last:
\{name}_mark:
                .if     YMXR_PCREL
                move.w  #0,($12345678).l        ; +2 the loop cell, +4 the
                .else                           ; place's address
                move.l  #0,($12345678).l        ; +2 the loop cell, +6 the
                .endif                          ; place's address
                .if     YMXR_BUFFERED&YMXR_DEFER
                UNMARK  \colour
                bra.w   \{name}_pass            ; as every kind's (PASSEND)
\{name}_halt:   andi.b  #\keep,\ctrl.w
                move.b  #255-(1<<\bit),(\ier+4).w ; and the latched tick
                                                ; dropped, as below
                UNMARK  \colour
; The effect's pass tail in this bank, which the halt above and every
; other handler of the effect reach at the end of a pass (PASSEND): 1
; added to the effect's pass count, a byte of WS_NPASS whose address init
; writes; then the level dropped as the step's path drops it, where init
; writes the drop or two nops; and the end of interrupt. Every write to
; the chip and to the count comes before the drop, and the in-service bit
; masks this timer and every lower one until the end of interrupt, so a
; tick of a higher timer can nest after the add, where without the drop it
; comes after the rte, and an arming in a frame that nests there reads the
; count with this tick's 1 in it. A tick of another effect leaves this
; count as it is. ymxr_ptailn reads an effect's count at an arming of the
; effect's deferred start alone: init writes the add's first word and the
; drop where the effect counts its passes (init.S, ymxr_counts), and a
; bra.s over the add and the drop to the end of interrupt for any other
; effect (TICK_PSKIP).
                .if     ^^defined ymxr_bank1
\{inst}_pass1:
                .else
\{inst}_pass0:
                .endif
\{name}_pass:
\{name}_padd:   addq.b  #1,($12345678).l        ; +2 the pass count's address
                .if     YMXR_NEST
\{name}_psr:    move.w  #$2500,sr
                .endif
\{name}_peoi:
                .if     YMXR_AEOI=0
                move.b  #\eoi,\eoir.w
                .endif
                RETURN  \{name}_x2
                .else
                UNMARK  \colour
                .if     YMXR_AEOI=0
                move.b  #\eoi,\eoir.w
                .endif
                RETURN  \{name}_x2
\{name}_halt:   andi.b  #\keep,\ctrl.w
; The timer may have counted to zero again while this handler ran, which
; latches a tick the stop above does not withdraw: at a rate whose
; period is near the handler's cost the two race, and that tick would
; read a place past the source's last row. The row that stops an effect
; drops it the same way (EFFECT, .stop).
                move.b  #255-(1<<\bit),(\ier+4).w
                UNMARK  \colour
                .if     YMXR_AEOI=0
                move.b  #\eoi,\eoir.w
                .endif
                RETURN  \{name}_x3
                .endif
                .if     YMXR_DEFER
; A start pending on the timer writes one word at the head of the last
; row's path, a bra.s here, so the source ends at its last row and the
; effect's installer performs the start (SPEC.md 4.8).
\{name}_hook:   bra.w   \inst
                .endif
                .endm

; A tick of a source whose one column fills its byte: every bit of the
; byte is the register's, so bit 7 is a value rather than a marker and
; the end of a pass is the place of the last row, an immediate the
; handler compares the place with: Z on the row last. Under YMXR_PCREL=0
; the compare reads the low word of the place's address, which differs
; between any two rows of a pass of fewer than 65,536 rows. The place is
; stepped after that test, so the last row leaves it at R - 1 (SPEC.md 5.1
; step 5), as the handler above does. The register, the place and the
; last row's place are the immediates a start patches, with the loop cell
; and the loop word as the handler above has them, so this handler uses
; no register either. A source whose column leaves bit 7 runs the
; handler above, which reads the marker and costs 20 cycles less
; (doc/performance.md).
;
; The two branch targets are named rather than local: the labels the
; patching reads are between a branch and its target, and a label ends
; the run a local one belongs to.
                .macro  TICKC   name,eoi,eoir,ctrl,keep,ier,bit,colour,inst
                COST    COST_ROW+COST_ABS+COST_CNT
\name:
                MARK    \colour
\{name}_row:    move.b  #8,YM_SELECT.w          ; +3: the target register
                .if     YMXR_PCREL
                move.b  \{name}_last(pc),YM_SELECT+2.w ; +8: the place, a
                .else                           ; displacement under YMXR_PCREL
                move.b  ($12345678).l,YM_SELECT+2.w
                .endif
\{name}_cnt:    cmpi.w  #0,($12345678).l        ; +2 the last row's place, +4
                beq.s   \{name}_last            ; the place's address
\{name}_step:
                .if     YMXR_PCREL
                addq.w  #1,($12345678).l        ; +2: the place, stepped
                .else
                addq.l  #1,($12345678).l
                .endif
                .if     YMXR_NEST
\{name}_sr:     move.w  #$2500,sr
                .endif
                UNMARK  \colour
                .if     YMXR_AEOI=0
                move.b  #\eoi,\eoir.w
                .endif
                RETURN  \{name}_x1
; The last row leaves the place where it is, so a select after this tick
; reads the last row again and stops the timer again.
\{name}_last:
\{name}_mark:
                .if     YMXR_PCREL
                move.w  #0,($12345678).l        ; +2 the loop cell, +4 the
                .else                           ; place's address
                move.l  #0,($12345678).l        ; +2 the loop cell, +6 the
                .endif                          ; place's address
                PASSEND \inst,\colour,\eoi,\eoir,\{name}_x2
\{name}_halt:   andi.b  #\keep,\ctrl.w
                move.b  #255-(1<<\bit),(\ier+4).w
                PASSEND \inst,\colour,\eoi,\eoir,\{name}_x3
                .if     YMXR_DEFER
\{name}_hook:   bra.w   \inst                   ; a pending start, as above
                .endif
                .endm

; A tick of a target that writes several registers (SPEC.md 2.1): a
; select and a value a column, a place a column stepped where the row is
; not the last, and the column the target names for the marker written
; last, so the move that writes it leaves the marker in N and this
; handler tests it as the general one does. A start puts the columns in
; that order, and the places, the registers, the loop cells and the loop
; word are the immediates it patches, so this handler uses no register
; either. A tune whose sources are one column enters none of this.
; The sync of a tick of a target of a sync (SPEC.md 1.12.3, 5.1), timed
; in steps of the tone generator, 32 cycles of an 8 MHz 68000: SYNC_STEP1
; the nops from write 1, the fine register's 2, to write 2, the coarse
; register's 0; SYNC_STEP2 those after write 2 before the branch into the
; pads; and SYNC_STEP3 those from write 3, the coarse register's 15, to
; write 4; each pad is two steps. A gap runs from one write's bus access
; to the next one's. Each write is a move of an immediate, which reaches
; the chip at the cycles of the 68000's table, 24 into a move of a long
; and 16 into a move of a byte, and under Hatari a move that writes the
; chip is 4 cycles longer: a gap is those 4, the nops, the branch into the
; pads where it is, 12 cycles on the ST's bus, the pads, and the next
; write's 24 or 16. Writes 1 and 2 are 28 cycles apart and writes 2 and 3
; 64n - 28, so write 3 comes 64n cycles, 2n steps, after write 1. The rig
; reads each gap off Hatari's trace (68k/test/emu/test_ymxr.py).
SYNC_STEP1      equ     0
SYNC_STEP2      equ     1
SYNC_STEP3      equ     0
                .macro  NOPS    n
                .if     \n>0
                .rept   \n
                nop
                .endr
                .endif
                .endm

; The pads of the frame's sync, each two steps, 64 cycles in PAD bytes:
; two shifts of 24 cycles and two adds of 8, one prefetch each. A sync
; length of n runs n - 1 of the 15. d2 clobbered.
PAD             equ     8
PADS            equ     15
                .macro  SPADS
                .rept   PADS
                lsl.l   #8,d2                   ; a pad
                addq.l  #1,d2
                lsl.l   #8,d2
                addq.l  #1,d2
                .endr
                .endm

; The pads of a tick's sync, each two steps, 64 cycles in TPAD bytes: four
; tst.l of the long of RAM at TPAD_RAM, 16 cycles each, the address and
; two reads of the long, which set the flags alone.
TPAD            equ     16
TPAD_RAM        equ     $0008                   ; the bus error vector
                .macro  TPADS
                .rept   PADS
                tst.l   TPAD_RAM.w              ; a pad
                tst.l   TPAD_RAM.w
                tst.l   TPAD_RAM.w
                tst.l   TPAD_RAM.w
                .endr
                .endm

                .macro  TICKW   name,columns,counted,eoi,eoir,ctrl,keep,ier,bit,colour,inst,sync
                .if     \sync
; With \sync, the handler of a target of a sync (SPEC.md 5.1): the head
; below, before the first byte, which the first read's slot branches to,
; and the first select's slot to that; the slot keeps the register at +3,
; where a start writes it and the remap and the recut read it. At the
; timer's level, which masks every other timer, the head writes the sync
; of SPEC.md 1.12.3 from the row at the places: 2 to the voice's fine
; register, 0 to its coarse one less than a step later, 15 to the coarse
; one 2n steps after the first write, which write 2 left selected, and
; then the row's fine and the row's coarse; it then goes on to the
; handler's test of the last row. The branch at \{name}_first runs n - 1
; pads: its displacement is the sync length, a word the frame writes, and
; after the coarse the tick writes it from the immediate at
; \{name}_rowl, the row's, which the frame writes too (sync.S,
; ymxr_sfirst). The bra.w is 10 cycles, as a bra.s is, and reaches the 15
; pads. The registers are immediates the start writes (sync.S,
; ymxr_syncwide).
;
; The head uses no register. The row's fine and coarse are immediates of
; writes 4 and 5, which a move fills from each column's place before the
; first write: the fine's in the first read's slot, its operand at
; TWC_PTR1 the first place, and the coarse's in the head, its operand the
; second place, at TWS_P2, where the start, the place's reset, the step
; and the loop write it (sync.S, init.S). A tick reads each place before
; it steps it, and a branch is between the step and the next tick's read:
; the rig's emulator translates a run of instructions up to its branch
; once, and a read later in the run of a write would read the operand as
; it was.
;
; A start of copy from frame on the handler makes it the handler of copy
; from frame on a target of a sync: the first select's slot branches to
; write 1, the branch after the coarse to the head of the path that ends
; a pass, and the loop word there is a bra.s past the loop's moves, to
; the end of interrupt. The frame writes the row's fine and coarse into
; the immediates of their writes (sync.S, ymxr_sfirst), so the tick runs
; writes 1 to 5 and the end of interrupt; a hook of a pending start
; replaces the loop word, as it replaces the general handler's. Any other
; start makes it the handler of a source's rows again, as the link does.
\{name}_pads:
                TPADS
\{name}_w3:     move.b  #15,YM_SELECT+2.w       ; 15 to the coarse register
                NOPS    SYNC_STEP3
\{name}_f2:     move.l  #$00000000,YM_SELECT.w  ; +2 the fine register, +4 the
\{name}_c2:     move.l  #$01000000,YM_SELECT.w  ; row's fine; +2 the coarse
\{name}_rowl:   move.w  #0,($12345678).l        ; register, +4 the row's coarse;
\{name}_end:    bra.w   \{name}_cnt             ; +2 the row's length, +4 the
                .if     YMXR_PCREL              ; first word's address
\{name}_head:   move.b  \{name}_head(pc),($12345678).l ; +2 the second place,
                .else                           ; +4 the coarse's immediate
\{name}_head:   move.b  ($12345678).l,($12345678).l ; +2 the second place,
                .endif                          ; +6 the coarse's immediate
\{name}_f1:     move.l  #$00000200,YM_SELECT.w  ; +2: the fine register, its 2
                NOPS    SYNC_STEP1
\{name}_c1:     move.l  #$01000000,YM_SELECT.w  ; +2: the coarse register, its 0
                NOPS    SYNC_STEP2
\{name}_first:  bra.w   \{name}_w3              ; +2: the sync length's
                COST    $8000+COST_SYNC+(2*COST_ABS)
\name:
                MARK    \colour
\{name}_sel1:   bra.s   \{name}_ptr1
                dc.b    0,8                     ; +3: the first register
                dc.w    0
; The slots of TWC's two selects and two reads: the fine's move, a bcs.s,
; the branch to the head, and four bytes at TWC_PTR2, where a start and
; the place's reset write the second place before they copy it to
; TWS_P2. The move clears C, so the bcs.s falls through, and its
; displacement is the byte at TWC_SEL2, where a start writes the second
; column's register.
                .if     YMXR_PCREL
\{name}_ptr1:   move.b  \{name}_last(pc),($12345678).l ; +2 the first place,
\{name}_bcs:    bcs.s   \{name}_ptr1            ; +4 the fine's immediate
                bra.w   \{name}_head
\{name}_p2:     dc.w    0,0
                .else
\{name}_ptr1:   move.b  ($12345678).l,($12345678).l ; +2 the first place,
\{name}_bcs:    bcs.s   \{name}_ptr1            ; +6 the fine's immediate
                bra.w   \{name}_head
\{name}_p2:     dc.l    0
                dc.w    0
                .endif
                .else
                COST    COST_ROW+((\columns-1)*COST_COL)+(\columns*COST_ABS)+(\counted*COST_CNT)
\name:
                MARK    \colour
\{name}_sel1:   move.b  #8,YM_SELECT.w          ; +3: the first register
                .if     YMXR_PCREL
\{name}_ptr1:   move.b  \{name}_last(pc),YM_SELECT+2.w ; +2: the first place
\{name}_sel2:   move.b  #8,YM_SELECT.w
\{name}_ptr2:   move.b  \{name}_last(pc),YM_SELECT+2.w
                .if     \columns=3
\{name}_sel3:   move.b  #8,YM_SELECT.w
\{name}_ptr3:   move.b  \{name}_last(pc),YM_SELECT+2.w
                .endif
                .else
\{name}_ptr1:   move.b  ($12345678).l,YM_SELECT+2.w ; +2: the first place
\{name}_sel2:   move.b  #8,YM_SELECT.w
\{name}_ptr2:   move.b  ($12345678).l,YM_SELECT+2.w
                .if     \columns=3
\{name}_sel3:   move.b  #8,YM_SELECT.w
\{name}_ptr3:   move.b  ($12345678).l,YM_SELECT+2.w
                .endif
                .endif
                .endif
                .if     \counted
\{name}_cnt:    cmpi.w  #0,($12345678).l        ; +2 the last row's place, +4
                beq.s   \{name}_last            ; the first place's address:
                .else                           ; a source of whole bytes
                bmi.s   \{name}_last            ; ends on its last row, a
                .endif                          ; marked one on the marker
                .if     YMXR_PCREL
\{name}_step1:  addq.w  #1,($12345678).l        ; a place a column, stepped
\{name}_step2:  addq.w  #1,($12345678).l
                .if     \columns=3
\{name}_step3:  addq.w  #1,($12345678).l
                .endif
                .else
\{name}_step1:  addq.l  #1,($12345678).l        ; a place a column, stepped
\{name}_step2:  addq.l  #1,($12345678).l
                .if     \columns=3
\{name}_step3:  addq.l  #1,($12345678).l
                .endif
                .endif
                .if     YMXR_NEST
\{name}_sr:     move.w  #$2500,sr
                .endif
                UNMARK  \colour
                .if     YMXR_AEOI=0
\{name}_eoi:    move.b  #\eoi,\eoir.w
                .endif
                RETURN  \{name}_x1
; The head of the path that ends a pass, as the general handler has it: a
; column's loop cell, the move's immediate, to its place, the loop word
; where the source repeats and a bra.s to the halt where it plays once.
\{name}_last:
                .if     YMXR_PCREL
\{name}_loop1:  move.w  #0,($12345678).l        ; +2 the cell, +4 the place's
\{name}_loop2:  move.w  #0,($12345678).l        ; address
                .if     \columns=3
\{name}_loop3:  move.w  #0,($12345678).l
                .endif
                .else
\{name}_loop1:  move.l  #0,($12345678).l        ; +2 the cell, +6 the place's
\{name}_loop2:  move.l  #0,($12345678).l        ; address
                .if     \columns=3
\{name}_loop3:  move.l  #0,($12345678).l
                .endif
                .endif
\{name}_lend:   PASSEND \inst,\colour,\eoi,\eoir,\{name}_x2
\{name}_halt:   andi.b  #\keep,\ctrl.w
                move.b  #255-(1<<\bit),(\ier+4).w
                PASSEND \inst,\colour,\eoi,\eoir,\{name}_x3
                .if     YMXR_DEFER
\{name}_hook:   bra.w   \inst                   ; a pending start, as above
                .endif
                .if     \sync
; The handler's end, where TWC's ends (handlers.S).
\{name}_past:
                .endif
                .endm

; A square's tick: a source of two rows that repeats to row 0 is two
; values and no more, so this handler encodes them as its immediate and
; moves between them by the difference of the two. It steps no place,
; tests no marker and reads no row. The place SPEC.md 1.9 defines for a
; square is which of the two rows the immediate is at, and bit 7 tells
; them apart, the last row of a source being its marker (3.2). The
; interrupt level drops after the move to the other row, and after the add
; to the pass count where the tick makes one, as it drops after the
; general handler's step. A source of any other shape runs the handler
; above.
                .macro  SQUARE  name,eoi,eoir,colour,inst
                COST    COST_SQ
\name:
                MARK    \colour
\{name}_sel:    move.l  #$08000F00,YM_SELECT.w  ; +2: the target register,
                                                ; +4: the row it is at
\{name}_tog:    eori.b  #$0F,($12345678).l      ; +3 the two rows' difference,
                .if     YMXR_BUFFERED&YMXR_DEFER ; +4 the row's address
; Row 0 next, bit 7 clear: the tick wrote row 1, the end of a pass, and
; adds 1 to the effect's pass count, whose address init writes (PASSEND).
; Init writes the bmi.s where the effect counts its passes (SQ_PTESTW;
; init.S, ymxr_counts), and a bra.s past the add for any other effect
; (SQ_PSKIP).
\{name}_ptest:  bmi.s   \{name}_after
\{name}_pass:   addq.b  #1,($12345678).l        ; +2 the pass count's address
                .endif
\{name}_after:
                .if     YMXR_NEST
\{name}_sr:     move.w  #$2500,sr
                .endif
                UNMARK  \colour
                .if     YMXR_AEOI=0
                move.b  #\eoi,\eoir.w
                .endif
                RETURN  \{name}_x1
                .if     YMXR_DEFER
; A start pending on the timer writes a bra.s here over the eori's first
; word: the row written last ends the source where it is the marker, row
; 1, and the installer performs the start; at row 0 the eori below moves
; to row 1 as the handler's does (SPEC.md 4.8).
\{name}_hook:   btst    #7,\{name}_sel+4(pc)
                bne.w   \inst
\{name}_htog:   eori.b  #$0F,($12345678).l      ; +3 and +4, as the eori above
                bra.s   \{name}_after
                .endif
                .endm

; A source of one row repeating writes that row on every tick and moves no
; place (SPEC.md 1.9, 3.2), so this handler encodes the row as its
; immediate and writes it. It steps no place, tests no marker, reads no
; row and reads no loop cell. The place SPEC.md 1.9 defines for such a
; source is row 0, which it is at from the start, so bit 5 of the control
; column places no requirement on it. The target belongs to the effect, as
; in the two handlers above: a start writes the register into the select,
; and the source's shape picks the handler where the register does not. In
; a buffered core with the deferred start each tick ends a pass, and on an
; effect that counts its passes init writes two nops over the drop, so the
; level drops in the general handler's tail after the add to the pass
; count (PASSEND).
                .macro  ONEROW  name,eoi,eoir,colour,inst
                COST    COST_ONE
\name:
                MARK    \colour
\{name}_sel:    move.l  #$08000F00,YM_SELECT.w  ; +2: the target register,
                                                ; +4: the source's one row
\{name}_end:
                .if     YMXR_NEST
\{name}_sr:     move.w  #$2500,sr
                .endif
                .if     YMXR_BUFFERED&YMXR_DEFER
                PASSEND \inst,\colour,\eoi,\eoir,\{name}_x1
                .else
                UNMARK  \colour
                .if     YMXR_AEOI=0
                move.b  #\eoi,\eoir.w
                .endif
                RETURN  \{name}_x1
                .endif
                .if     YMXR_DEFER
; A start pending on the timer writes a bra.s here over the first word
; after the row's write: the one row is the last (SPEC.md 4.8), and each
; tick ends a pass.
\{name}_hook:   bra.w   \inst
                .endif
                .endm

; The loop word of the handler a5, whose first loop cell is at \cell: the
; loop's first move where Z is clear, the move or test before this macro
; having read that cell, and \once, a bra.s to the halt, where Z is set
; and the source plays once. Where the source repeats, one branch runs.
                .macro  LOOPHD  cell,once
                bne.s   .l\~
                move.w  #\once,\cell-2(a5)
                bra.s   .d\~
.l\~:           move.w  #LOOPW,\cell-2(a5)
.d\~:
                .endm

; The word a hook writes: a bra.s to the stub, or a nop where the stub
; follows the word, as in a one-row handler of the lean tick, whose word
; is its rte; a bra.s of 0 would read the next word as a displacement.
                .macro  HOOKW   p
                .if     (\{p}_HOOK-\{p}_LAST-2)=0
\{p}_HOOKW      equ     $4E71
                .else
\{p}_HOOKW      equ     $6000|(\{p}_HOOK-\{p}_LAST-2)
                .endif
                .endm

; The handlers of a target that writes several registers, the same way:
; a register and a place a column, a place a column stepped, the loop
; cells written into the places, and the head of the path that ends a
; pass with the word that halts there. The two macro instances lay out
; two shapes, so a shape's offsets are its four handlers'.
                .macro  TWAT    p,name
\{p}_SEL1       equ     \{name}_sel1-\name+3
\{p}_PTR1       equ     \{name}_ptr1-\name+2
\{p}_SEL2       equ     \{name}_sel2-\name+3
\{p}_PTR2       equ     \{name}_ptr2-\name+2
\{p}_STEP1      equ     \{name}_step1-\name+2
\{p}_STEP2      equ     \{name}_step2-\name+2
\{p}_LOOP1W     equ     \{name}_loop1-\name+2+CELL_SIZE
\{p}_LOOP2W     equ     \{name}_loop2-\name+2+CELL_SIZE
\{p}_CELLS      equ     \{name}_loop1-\name+2
\{p}_LAST       equ     \{name}_last-\name
\{p}_ONCEW      equ     $6000|(\{name}_halt-\{name}_last-2)
                .if     YMXR_DEFER
\{p}_HOOK       equ     \{name}_hook-\name
                .endif
\{p}_X1         equ     \{name}_x1-\name     ; the three ends, of which
                .if     YMXR_BUFFERED&YMXR_DEFER ; the loop's and the halt's
\{p}_X2         equ     \{p}_X1              ; are the tail's (PASSEND),
\{p}_X3         equ     \{p}_X1              ; and the list names the
                .else                           ; first three times
\{p}_X2         equ     \{name}_x2-\name
\{p}_X3         equ     \{name}_x3-\name
                .endif
                .endm

; An effect's installer, which the hook of 4.8 branches to at the tick
; that reads the last row of the running source. Every operand is
; patched at the frame that arms the start: the hooked word and its
; address, the skip over the stop where the start leaves timerReset
; clear, the count, the armed handler and the select. The tick runs at
; the timer's level, so no tick of the other timer of a shared control
; register lands between the read and the write of it.
                .macro  INSTALL name,ctrl,data,keep,ier,bit,shift,shared,vector,eoi,eoir,colour
\name:
                .if     YMXR_BUFFERED
; The effect's pass count to 0, the start's (PASSEND); init writes its
; address.
\{name}_zero:   clr.b   ($12345678).l           ; +2 the pass count's address
                .endif
\{name}_back:   move.w  #$4E71,($12345678).l    ; +2 the word, +4 its address
\{name}_skip:   bra.s   \{name}_run             ; a nop where the start sets
                andi.b  #\keep,\ctrl.w          ; timerReset: the timer stopped
                move.b  #255-(1<<\bit),(\ier+4).w ; and its latched tick dropped
\{name}_run:
\{name}_cnt:    move.b  #0,\data.w              ; +3: the count
\{name}_vec:    move.l  #$12345678,\vector.w    ; +2: the armed handler
; The data register read just before the select's write, as at the
; effect's select (effect.S): Hatari restarts a select of another mode on
; a running timer from the count it kept at the last start, timeout, stop
; or read, so the read makes the restart come from the live count, as on
; the chip.
                .if     \shared
                move.w  d0,-(sp)                ; the other timer's bits kept, at
                ori.w   #$0700,sr               ; level 7 as the frame keeps them:
                move.b  \ctrl.w,d0              ; a tick of the other timer nests
                and.b   #\keep,d0               ; otherwise between read and write
\{name}_sel:    or.b    #0,d0                   ; +3: the select, shifted
                tst.b   \data.w
                move.b  d0,\ctrl.w
                move.w  (sp)+,d0                ; rte restores the level
                .else
                tst.b   \data.w
\{name}_sel:    move.b  #0,\ctrl.w              ; +3: the select
                .endif
\{name}_rest:
                UNMARK  \colour
                .if     YMXR_AEOI=0
                move.b  #\eoi,\eoir.w
                .endif
                RETURN  \{name}_x1
                .if     YMXR_BUFFERED
; The run at play of the tick that performs the start before the timer's
; tick comes (buffer.S, ymxr_pnact), where _skip branches here: the vector
; aimed at the armed handler, and the stop, the count and the select left
; to the timer's tick.
\{name}_play:   move.l  \{name}_vec+2(pc),\vector.w
                bra.s   \{name}_rest
                .endif
                .endm
