; ticks.S - the macros for the ticks (SPEC.md 5): the claim and the release of
; a timer, the marks of the raster monitor, the tick handlers without a
; lookup, the hook of a deferred start, and the installer that performs that
; start. The handlers with a lookup are in lookup_ticks.S, and the handler of
; copy from frame is in copy.S.

; CLAIM: claims the timer of effect \i, if the tune uses that effect. The
; timer is stopped, its vector aimed at its handler, and its interrupt enabled
; and unmasked.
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

; RELEASE: releases the timer of effect \i, if the tune uses that effect. It
; is stopped, disabled and masked, and a pending tick is dropped.
                .macro  RELEASE i,ctrl,keep,ier,bit
                btst    #\i,WS_EFFECTS(a6)
                beq.s   .no\~
                andi.b  #\keep,\ctrl.w
                bclr    #\bit,\ier.w
                bclr    #\bit,(\ier+12).w
                move.b  #255-(1<<\bit),(\ier+4).w
.no\~:
                .endm

; KEEP: claims a timer that is in the claim list, and saves what the host had
; there (SPEC.md 3.6, 4.2). a6 is the workspace. d0 to d3 and a3 are
; clobbered.
;
; At level 7, it reads the vector and the control, enable and mask registers
; of the timer. Then it does what CLAIM does. The vector is that of the
; handler which the last restore of this timer replaced, or of the tick
; handler if there was no restore yet. After that, back at the old level, it
; stores the four values in the slot of the timer in the claims block, and
; sets its bit in the claims.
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

; RESTORE: restores the timer of effect \i for the host, if the player has it
; (SPEC.md 3.6, 4.2, 4.7). a6 is the workspace, and the level is 7. d0 and a3
; are clobbered. In this order:
;
; - The timer is stopped, and its pending bit cleared.
; - If the host wrote a count, it goes to the data register of the stopped
;   timer. That sets both the count and the value for the next periods. 256 is
;   written as 0.
; - The saved vector is written. The vector of the player is saved in its
;   place, for the next claim (KEEP).
; - The enable bit and the mask bit get their saved values.
; - The bits of this timer in the control register get their saved value,
;   which starts the timer of the host again. The bits of the other timer stay
;   as they are.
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

; SELMASK: writes one select mask in the table of the timers (tables.S). It is
; \mask if the player has the timer, which is bit \i of d0, and otherwise 0.
; a3 is the address of the first mask of the table. d1 is clobbered.
                .macro  SELMASK i,mask,at
                moveq   #0,d1
                btst    #\i,d0
                beq.s   .z\~
                moveq   #\mask,d1
.z\~:           move.b  d1,\at(a3)
                .endm

; SELBUSY: the same for an immediate at \site. That is the test of a sync for
; the voices that a running timer writes (sync.S, SBUSY). a3 and d1 are
; clobbered.
                .macro  SELBUSY i,mask,site
                moveq   #0,d1
                btst    #\i,d0
                beq.s   .z\~
                moveq   #\mask,d1
.z\~:           lea     \site+3(pc),a3
                move.b  d1,(a3)
                .endm

; UNHOOK: drops a deferred start when the player stops. Its hook is in the
; running handler, and the next init of the same loaded player would use that
; handler. The hooked word is therefore written back, as in a row that drops
; the start (deferred.S, ymxr_pend). a3 is clobbered.
                .macro  UNHOOK  i
                .if     YMXR_DEFER
                .if     YMXR_BUFFERED
; In the buffered player the records are ahead of the calls of play, so the
; stop reads the installer instead (deferred.S, ymxr_bunhook). d0 and d1 are
; clobbered.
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

; UNHOOKP, UNHOOKW and UNHOOKR: drop a deferred start at a restore, after which
; the effect can start again (play.S, ymxr_restore0). UNHOOKP is before the part
; at level 7, UNHOOKW in it, and UNHOOKR after it. a0 and a6 are the workspace.
; d0 to d3 and a3 are clobbered.
;
; In the player without the ring, UNHOOKR is the drop of a row with a stop
; (deferred.S, ymxr_pend). If a tick has made the start already, the record
; becomes that of the new source. A later start without a reset of the place
; needs this record to read the place. By then the host has the timer again, so
; another tick of the effect cannot come in between.
;
; In the buffered player, UNHOOKP reads the installer into d2 and d3
; (deferred.S, ymxr_bunhook), and UNHOOKW writes the word. The advance has
; dropped the start in the record already (play.S, ymxr_clrun). FX_PENDING can
; now be that of a start in a later row, so it stays as it is.
                .macro  UNHOOKP i
                .if     YMXR_DEFER
                .if     YMXR_BUFFERED
                moveq   #\i,d1
                bsr.w   ymxr_bunhook
                move.l  a3,d2
                move.w  d0,d3
                .endif
                .endif
                .endm
                .macro  UNHOOKW i
                .if     YMXR_DEFER&YMXR_BUFFERED
                movea.l d2,a3
                move.w  d3,(a3)
                .endif
                .endm
                .macro  UNHOOKR i
                .if     YMXR_DEFER&(YMXR_BUFFERED=0)
                tst.b   \i*FX_SIZE+WS_FX+FX_PENDING(a6)
                beq.s   .no\~
                movem.l d4-d5/a5,-(sp)
                moveq   #\i,d4
                moveq   #1,d5                   ; dropped
                bsr.w   ymxr_pend
                movem.l (sp)+,d4-d5/a5
.no\~:
                .endif
                .endm

; MARK: combines the background colour with the colour of this handler, by an
; exclusive or, for the raster monitor. 20 cycles.
                .macro  MARK    colour
                .if     YMXR_PERF
                eori.w  #\colour,PERF_COLOUR.w
                .endif
                .endm

; UNMARK: the same exclusive or again, which restores the background. It comes
; after the writes of the tick and before the end of interrupt, so the marks
; of a nested tick of a higher timer are inside those of this one.
;
; DROP: lowers the interrupt level after the writes of a tick, so that a timer
; of higher priority can interrupt the rest of it (SPEC.md 5.1.2). It is the
; first instruction of the end of a handler, at the label \at. For the effect
; with the highest priority in the tune, init leaves it out, with two
; exceptions (init.S, YMXR_init). A lean tick does not have it.
                .macro  UNMARK  colour
                MARK    \colour
                .endm
                .macro  DROP    at
\at:
                .if     YMXR_NEST
                move.w  #$2500,sr
                .endif
                .endm
DROPW           equ     $46FC2500               ; that instruction
NODROPW         equ     $4E714E71               ; two nops in its place

; RETURN: the end of a path through a handler, an rte with the label \at. With
; callbacks, there are four more bytes. Init can then replace the rte by a jmp
; (xxx).l to a callback of the host (init.S, ymxr_ends). Until then the four
; bytes are two more rtes, as init writes them, because a handler that ends
; without the drop leaves its last four bytes as they are.
                .macro  RETURN  at
\at:            rte
                .if     YMXR_CALLBACKS
                rte
                rte
                .endif
                .endm
; TAIL_SIZE: the bytes of the end of a tick after the drop. That is the end of
; the mark, the end of interrupt, and the rte with the four bytes after it.
                .if     YMXR_AEOI
TAIL_SIZE       equ     YMXR_PERF*6+(YMXR_CALLBACKS*4)+2
                .else
TAIL_SIZE       equ     YMXR_PERF*6+(YMXR_CALLBACKS*4)+8
                .endif

; PASSEND: the end of a path that ends a pass, because the source repeats or
; halts.
;
; In a buffered core with deferred starts, it is a branch to code in the
; general handler of the effect, \inst, in the same bank (TICK). That adds 1 to
; the pass count of the effect before the end of interrupt, so ymxr_ptailn can
; read whether the tick that ends the running pass has already happened
; (buffer.S). The second bank comes after ymxr_bank1, so that label marks the
; bank for which this is assembled.
;
; In any other core it is the end of interrupt and the rte, at \at.
                .macro  PASSEND inst,colour,eoi,eoir,at
                .if     YMXR_BUFFERED&YMXR_DEFER
                .if     ^^defined ymxr_bank1
                bra.w   \{inst}_pass1
                .else
                bra.w   \{inst}_pass0
                .endif
                .else
                UNMARK  \colour
                .if     YMXR_AEOI=0
                move.b  #\eoi,\eoir.w
                .endif
                RETURN  \at
                .endif
                .endm

; TICK: the general tick handler (SPEC.md 5). It writes the row at the place
; to the target and advances the place. If the row has the marker, the place
; goes to row RR, or the timer is stopped.
;
; The handler does not use a register. The place is the operand of the
; instruction that writes the row, and the step changes it there. After the
; step the interrupt level is lowered, so that a higher timer can interrupt
; the rest of the tick. If that timer calls the frame, the frame reads the
; place at the next row, as it would after the rte. A frame from the VBL waits,
; because the VBL has a lower level (SPEC.md 5.1.2). The handler clears the
; in-service bit itself, as the MFP requires with software end of interrupt.
;
; The end of a tick that writes a row is at \{name}_sr, and that of a tick that
; ends a pass at \{name}_tail. Init copies the second to the first in every
; handler of the effect (init.S, ymxr_tail).
;
; The path for the marker begins with a move whose immediate is the loop cell,
; the place of row RR. If the source plays once, a start replaces the first
; word of that move by a bra.s to the halt (TICK_ONCEW). If it repeats, the
; start writes the first word of the move (LOOPW).
                .macro  TICK    name,eoi,eoir,ctrl,keep,ier,bit,colour,inst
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
                DROP    \{name}_sr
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
                bra.w   \{name}_pass            ; as every kind's (PASSEND)
\{name}_halt:   andi.b  #\keep,\ctrl.w
                move.b  #255-(1<<\bit),(\ier+4).w ; and the latched tick
                                                ; is dropped, as below
; The end of a pass, for this effect in this bank. The halt above and every
; other handler of the effect branch to it (PASSEND). It adds 1 to the pass
; count, a byte in WS_NPASS whose address init writes. Then it lowers the
; interrupt level, or has two nops there, which init selects, and ends the
; interrupt.
;
; The writes to the chip and to the count all come before the level is
; lowered. Until the end of interrupt, the in-service bit masks this timer and
; every lower one. A tick of a higher timer can therefore only interrupt after
; the add. Without the lower level it comes after the rte. In both cases a
; start that is deferred in a frame which interrupts there reads a count that
; includes this tick. A tick of another effect does not change this count.
;
; The count of an effect is only read when a start of that effect is deferred
; (ymxr_ptailn). For an effect that counts its passes, init writes the first
; word of the add and the instruction for the level (init.S, ymxr_counts). For
; any other effect it writes a bra.s past both, to the end of interrupt
; (TICK_PSKIP).
                .if     ^^defined ymxr_bank1
\{inst}_pass1:
                .else
\{inst}_pass0:
                .endif
\{name}_pass:
\{name}_padd:   addq.b  #1,($12345678).l        ; +2 the pass count's address
                DROP    \{name}_psr
\{name}_tail:   UNMARK  \colour
                .if     YMXR_AEOI=0
                move.b  #\eoi,\eoir.w
                .endif
                RETURN  \{name}_x2
                .else
\{name}_tail:   UNMARK  \colour
                .if     YMXR_AEOI=0
                move.b  #\eoi,\eoir.w
                .endif
                RETURN  \{name}_x2
\{name}_halt:   andi.b  #\keep,\ctrl.w
; The timer can reach zero again while this handler runs. That leaves a
; pending tick, which stopping the timer does not remove. It can happen at a
; rate whose period is about the length of the handler. The place is still that
; of the last row, so such a tick would write this row again and stop the timer
; again. It is therefore dropped here. The row that stops an effect does the
; same (effect.S, _stop).
                move.b  #255-(1<<\bit),(\ier+4).w
                UNMARK  \colour
                .if     YMXR_AEOI=0
                move.b  #\eoi,\eoir.w
                .endif
                RETURN  \{name}_x3
                .endif
                .if     YMXR_DEFER
; For a deferred start, the first word of the path for the last row is
; replaced by a bra.s to here. The source then ends at its last row, and the
; installer of the effect performs the start (SPEC.md 4.8).
\{name}_hook:   bra.w   \inst
                .endif
                .endm

; TICKC: a tick of a counted source of one column. All eight bits of a byte
; are for the register, so bit 7 is a value and not a marker. Instead, the
; handler compares the place with that of the last row, which is an immediate.
; Z is set on the last row.
;
; - With YMXR_PCREL=0 the compare reads the low word of the address. That
;   differs between any two rows of a pass of fewer than 65,536 rows.
; - The place is stepped after that test, so it stays at R - 1 after the last
;   row (SPEC.md 5.1 step 5), as in the handler above.
; - A start patches the register, the place, that of the last row, the loop
;   cell and the loop word, so this handler does not use a register either.
; - A source that does not need bit 7 uses the handler above, which costs 20
;   cycles less (doc/performance.md).
;
; The two branch targets have full names. The labels for the patches are
; between a branch and its target, and a local label is only valid up to the
; next full one.
                .macro  TICKC   name,eoi,eoir,ctrl,keep,ier,bit,colour,inst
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
                DROP    \{name}_sr
                UNMARK  \colour
                .if     YMXR_AEOI=0
                move.b  #\eoi,\eoir.w
                .endif
                RETURN  \{name}_x1
; The last row does not change the place. After a select, the next tick
; therefore reads the last row again, and stops the timer again.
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

; TICKW, below: a tick for a target with several registers (SPEC.md 2.1). For
; each column it writes a select and a value, and steps a place if this is not
; the last row. The column with the marker is written last. N then has the
; marker, and the handler tests it as the general one does. A start puts the
; columns in that order. It patches the places, the registers, the loop cells
; and the loop word, so this handler does not use a register either. It is not
; used in a tune whose sources have one column.
;
; First, the timing of the sync in a tick for a sync target (SPEC.md 1.12.3,
; 5.1). Its unit is a step of the tone generator, 32 cycles of an 8 MHz 68000.
; A pad is two steps. The nops are
;
; - SYNC_STEP1: from write 1, 2 to the fine register, to write 2, 0 to the
;   coarse register
; - SYNC_STEP2: after write 2, before the branch into the pads
; - SYNC_STEP3: from write 3, 15 to the coarse register, to write 4
;
; A gap is the time between the bus accesses of two writes. Each write is a
; move of an immediate, which reaches the chip after the cycles in the table
; of the 68000: 24 for a move of a long and 16 for a move of a byte. In Hatari
; a move that writes the chip is 4 cycles longer. A gap is therefore those 4,
; the nops, the branch into the pads if it is there, 12 cycles on the bus of
; the ST, the pads, and the 24 or 16 of the next write. Writes 1 and 2 are 28
; cycles apart, and writes 2 and 3 are 64n - 28, so write 3 comes 64n cycles,
; or 2n steps, after write 1. The rig measures each gap in the trace of Hatari
; (68k/test/emu/test_ymxr.py).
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

; SPADS: the pads for the sync in a frame. Each is two steps, 64 cycles, in
; PAD bytes: two shifts of 24 cycles and two adds of 8, with one prefetch
; each. A sync length of n uses n - 1 of the 15. d2 is clobbered.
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

; TPADS: the pads for the sync in a tick. Each is two steps, 64 cycles, in
; TPAD bytes: four times a tst.l of the long at TPAD_RAM. That is 16 cycles
; each, for the address and two reads, and it only changes the flags.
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

; TSAFE: the write before a handler of several columns, for a tone period whose
; coarse half changes from row to row (SPEC.md 5.1.3). It writes 15 to the
; coarse register. Until the write of the new coarse half, the period is then
; at least $F00, and the square does not flip early. The vector has the
; address of this write, and the tick continues at the handler. That costs 24
; cycles. For every other source the vector has the address of the handler.
;
; WSAFE is the distance to the handler, and WSAFE_SEL the offset of the coarse
; register from the handler, where a start writes it.
WSAFE           equ     8
WSAFE_SEL       equ     2-WSAFE
                .macro  TSAFE   name
\{name}_safe:   move.l  #$01000F00,YM_SELECT.w  ; +2: the coarse register, its 15
                .endm

; WBASE: the handler of several columns or with a marker, from the address that
; the vector has in \at. Only the write before a handler has the address of the
; chip in its fourth word. A handler of one row and that of a square also have
; it there, so the shape is one of the others.
                .macro  WBASE   at
                cmpi.w  #YM_SELECT&$FFFF,WSAFE-2(\at)
                bne.s   .base\~
                addq.l  #WSAFE,\at
.base\~:
                .endm

; WCOARSE: the end of a start whose ticks begin with the write before the
; handler. That write gets the coarse register, which follows the first one of
; the handler at a5. a5 becomes the address of the write. \scratch is a data
; register.
                .macro  WCOARSE scratch
                move.b  TICK_SEL(a5),\scratch
                addq.b  #1,\scratch
                move.b  \scratch,WSAFE_SEL(a5)
                subq.l  #WSAFE,a5
                .endm

; WSTART: the end of a start of several columns whose second column has more
; than one value, as init found it (init.S). If the handler at a5 writes a tone
; period, its first register is the fine one, R0, R2 or R4, and WCOARSE
; follows. \scratch is a data register.
                .macro  WSTART  scratch
                cmp.b   #8,TICK_SEL(a5)         ; R8 to R11: another target
                bcc.s   .start\~
                WCOARSE \scratch
.start\~:
                .endm

; WKEEP: aims the vector at \vec at another handler of the running source of
; several columns, \new. If the vector has the address of the write before the
; running handler, it gets that of the write before the new one, for the same
; register. \old is clobbered.
                .macro  WKEEP   vec,new,old
                movea.l (\vec),\old
                cmpi.w  #YM_SELECT&$FFFF,WSAFE-2(\old)
                bne.s   .keep\~
                move.b  WSAFE+WSAFE_SEL(\old),WSAFE_SEL(\new)
                subq.l  #WSAFE,\new
.keep\~:        move.l  \new,(\vec)
                .endm

                .macro  TICKW   name,columns,counted,eoi,eoir,ctrl,keep,ier,bit,colour,inst,sync
                .if     \sync
; If \sync is 1, this is the handler for a sync target (SPEC.md 5.1). It has a
; head before its first byte. The slot for the first select has a branch to
; the first read, and that has one to the head. The register stays at +3 of
; the slot, where a start writes it and where a remap and a cut change read
; it.
;
; The head does the sync of SPEC.md 1.12.3 for the row at the places. The
; level of the timer masks every other timer. The writes are
;
; - 1: 2 to the fine register of the voice
; - 2: 0 to its coarse register, less than one step later
; - 3: 15 to the coarse register, which is still selected, 2n steps after the
;   first write
; - 4: the fine value of the row
; - 5: the coarse value of the row
;
; After that it continues at the test for the last row. The branch at
; \{name}_first goes into the pads, so that n - 1 of them run. Its
; displacement is the sync length, a word that the frame writes. After write
; 5, the tick writes it from the immediate at \{name}_rowl, which is the
; length of the row and is also written by the frame (sync.S, ymxr_sfirst).
; The bra.w costs 10 cycles, the same as a bra.s, and reaches all 15 pads. The
; registers are immediates that the start writes (sync.S, ymxr_shead).
;
; The head does not use a register. The values of the row are the immediates
; of writes 4 and 5. Before the first write, a move fills each of them from
; the place of its column:
;
; - The move for the fine value is in the slot of the first read. Its operand,
;   at TWC_PTR1, is the first place.
; - The move for the coarse value is in the head. Its operand, at TWS_P2, is
;   the second place. The start, the reset of the place, the step and the loop
;   write it there (sync.S, init.S).
;
; A tick reads each place before it steps it, and there is a branch between
; the step and the read by the next tick. The emulator of the rig needs that
; branch. It translates all instructions up to a branch at once, so a read
; later in the same part would still use the old operand.
;
; After a start of copy from frame, this is the handler of copy from frame for
; a sync target. The slot of the first select then branches to write 1, and
; the branch after write 5 goes to the path that ends a pass. The loop word
; there is a bra.s past the moves of the loop, to the end of interrupt. The
; frame writes the two values into the immediates (sync.S, ymxr_sfirst), so
; the tick only does writes 1 to 5 and the end of interrupt. The hook of a
; deferred start replaces the loop word, as in the general handler. Any other
; start makes it a handler for the rows of a source again, as init did.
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
\name:
                MARK    \colour
\{name}_sel1:   bra.s   \{name}_ptr1
                dc.b    0,8                     ; +3: the first register
                dc.w    0
; These are the slots that TWC has for two selects and two reads. Here they
; have the move for the fine value, a bcs.s, the branch to the head, and four
; bytes at TWC_PTR2. A start and a reset of the place write the second place
; there, before they copy it to TWS_P2.
;
; The move clears C, so the bcs.s never branches. Its displacement is the byte
; at TWC_SEL2, where a start writes the register of the second column.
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
                TSAFE   \name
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
                DROP    \{name}_sr
                UNMARK  \colour
                .if     YMXR_AEOI=0
\{name}_eoi:    move.b  #\eoi,\eoir.w
                .endif
                RETURN  \{name}_x1
; The path that ends a pass, as in the general handler. The loop cell of each
; column, an immediate, goes to its place. If the source repeats, the first
; word is the loop word, and if it plays once, a bra.s to the halt.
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
; The end of the handler, at the offset where TWC ends (handlers.S).
\{name}_past:
                .endif
                .endm

; SQUARE: the ticks for a square, a source of two rows that repeats from row
; 0. There are two handlers, one for each row (SQROW). Each has the value of
; its row as an immediate. It writes that row, and then aims the vector at the
; other handler. It does not have to step a place, test a marker or read a
; row. For any other source one of the handlers above is used.
;
; The place that SPEC.md 1.9 defines is the row of the handler that the vector
; names. Bit 7 of the immediate of that handler also identifies the row,
; because the last row of a source has the marker (3.2). The interrupt level is
; lowered after the write of the vector.
;
; With SQ_NUMBERS, the handler also has the number of its row, in the low byte
; of the word with the row (SQ_ROW). The chip ignores this byte.
;
; In a buffered core with deferred starts, the handler of row 1 ends a pass.
; If the effect counts its passes (PASSEND), init writes the add to the pass
; count after the write of the vector, and otherwise the end follows directly.
; The second handler has room for that (init.S, .sqrow).
                .macro  SQROW   name,row,eoi,eoir,colour
\name:
                MARK    \colour
\{name}_sel:
                .if     SQ_NUMBERS
                move.l  #$08000F00|\row,YM_SELECT.w    ; +5: its number
                .else
                move.l  #$08000F00,YM_SELECT.w  ; +2: the target register,
                .endif                          ; +4: the row
\{name}_aim:    move.w  #$1234,$1234.w          ; the vector (init.S, .sqrow)
                DROP    \{name}_sr
                UNMARK  \colour
                .if     YMXR_AEOI=0
                move.b  #\eoi,\eoir.w
                .endif
                RETURN  \{name}_x1
                ds.b    2                       ; room for a move.l above
                .endm

                .macro  SQUARE  name,eoi,eoir,colour,inst
                SQROW   \name,0,\eoi,\eoir,\colour
                SQROW   \{name}_other,1,\eoi,\eoir,\colour
                .if     YMXR_BUFFERED&YMXR_DEFER
                ds.b    6                       ; room for the add
                .endif
                .if     YMXR_DEFER
; For a deferred start, the first word of the write of the vector in the
; handler of row 1 is replaced by a bra.s to here. That row is the last one, so
; the source ends and the installer performs the start (SPEC.md 4.8).
\{name}_hook:   bra.w   \inst
                .endif
                .endm

; ROWS: the handlers of one effect for the rows of a square. With YMXR_LOOPS,
; the handlers for the rows of a short loop from row 2 on come after them, up
; to 16 in all, and then each aims the vector at the next one. The last row of
; the running source aims it at row 0 again (loops.S). The rows from 2 on are
; in four pieces, so that a link can keep as many as the longest short loop of
; the effect needs.
;
; The twelve bytes before the handler of row 0 are the state of the chain:
;
; - LP_ROWS, the distance from that handler to that of the last row in this
;   player. A link corrects it.
; - LP_MOST, the number of the last row that the effect uses. Init writes it
;   for an effect with handlers for a square or a short loop. It is 1 if the
;   effect has squares alone, and 0 if it has none of these handlers.
; - LP_COUNT, the number of the row that now aims at row 0.
; - LP_LAST, the distance to the handler of that row.
; - LP_AIM, the address of the next handler for that row, in the form of the
;   others: the long from SQ_AIM+2 on.
                .macro  ROWS    name,loop,square,four,eight,twelve,sixteen,eoi,eoir,colour,inst
                .if     YMXR_LOOPS
                PIECE   \{loop}_1
                dc.w    \{name}_end-\name-SQ_OTHER,0
                ds.b    8
                ENDPIECE \{loop}_1
                .endif
                PIECE   \{square}_1
                SQUARE  \name,\eoi,\eoir,\colour,\inst
                ENDPIECE \{square}_1
                .if     YMXR_LOOPS
                PIECE   \{four}_1
                SQROW   \{name}_r2,2,\eoi,\eoir,\colour
                SQROW   \{name}_r3,3,\eoi,\eoir,\colour
                ENDPIECE \{four}_1
                PIECE   \{eight}_1
                SQROW   \{name}_r4,4,\eoi,\eoir,\colour
                SQROW   \{name}_r5,5,\eoi,\eoir,\colour
                SQROW   \{name}_r6,6,\eoi,\eoir,\colour
                SQROW   \{name}_r7,7,\eoi,\eoir,\colour
                ENDPIECE \{eight}_1
                PIECE   \{twelve}_1
                SQROW   \{name}_r8,8,\eoi,\eoir,\colour
                SQROW   \{name}_r9,9,\eoi,\eoir,\colour
                SQROW   \{name}_r10,10,\eoi,\eoir,\colour
                SQROW   \{name}_r11,11,\eoi,\eoir,\colour
                ENDPIECE \{twelve}_1
                PIECE   \{sixteen}_1
                SQROW   \{name}_r12,12,\eoi,\eoir,\colour
                SQROW   \{name}_r13,13,\eoi,\eoir,\colour
                SQROW   \{name}_r14,14,\eoi,\eoir,\colour
                SQROW   \{name}_r15,15,\eoi,\eoir,\colour
                ENDPIECE \{sixteen}_1
\{name}_end:
                .endif
                .endm

; ONEROW: a tick for a source of one row that repeats (SPEC.md 1.9, 3.2). The
; handler has the row as its immediate and writes it. It does not have to step
; a place, test a marker, or read a row or a loop cell. The place of such a
; source is always row 0, so bit 5 of the control column does not change
; anything. As in the handlers above, a start writes the register into the
; select. The shape of the source, and not the register, selects the handler.
;
; In a buffered core with deferred starts, every tick ends a pass. For an
; effect that counts its passes, init writes two nops here instead of lowering
; the level. The level is then lowered in the general handler, after the add
; to the pass count (PASSEND).
                .macro  ONEROW  name,eoi,eoir,colour,inst
\name:
                MARK    \colour
\{name}_sel:    move.l  #$08000F00,YM_SELECT.w  ; +2: the target register,
                                                ; +4: the source's one row
\{name}_end:
                DROP    \{name}_sr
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
; For a deferred start, the first word after the write of the row is replaced
; by a bra.s to here. The only row is also the last one (SPEC.md 4.8), and
; every tick ends a pass.
\{name}_hook:   bra.w   \inst
                .endif
                .endm

; LOOPHD: writes the loop word of the handler at a5, whose first loop cell is
; at \cell. The instruction before this macro has moved or tested that cell.
; If it is not 0 the source repeats, and the loop word is the first word of
; the move. If it is 0 the source plays once, and the word is \once, a bra.s
; to the halt. For a source that repeats only one branch runs.
                .macro  LOOPHD  cell,once
                bne.s   .l\~
                move.w  #\once,\cell-2(a5)
                bra.s   .d\~
.l\~:           move.w  #LOOPW,\cell-2(a5)
.d\~:
                .endm

; HOOKW: the word that a hook writes, a bra.s to the code for a deferred
; start. If that code comes directly after the word, it is a nop instead,
; because a bra.s with 0 would use the next word as its displacement. That is
; so in a one-row handler of the lean tick, whose word is its rte.
                .macro  HOOKW   p
                .if     (\{p}_HOOK-\{p}_LAST-2)=0
\{p}_HOOKW      equ     $4E71
                .else
\{p}_HOOKW      equ     $6000|(\{p}_HOOK-\{p}_LAST-2)
                .endif
                .endm

; TWAT: the offsets in the handlers for a target with several registers. There
; is a register and a place for each column, a step for each place, the loop
; cells that are written to the places, and the word that begins the path at
; the end of a pass, which can halt instead. handlers.S uses it for each kind
; of these handlers. The four handlers of a kind have the same offsets.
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
\{p}_SR         equ     \{name}_sr-\name     ; the end after a row
                .if     (YMXR_BUFFERED&YMXR_DEFER)=0
\{p}_X2         equ     \{name}_x2-\name     ; those of a pass and of a
\{p}_X3         equ     \{name}_x3-\name     ; halt (PASSEND)
                .endif
                .endm

; INSTALL: the installer of an effect, which performs a deferred start. The
; hook branches to it in the tick that reads the last row of the running
; source (4.8). The frame that defers the start patches every operand: the
; hooked word and its address, the branch past the stop, for a start without
; timerReset, the count, the new handler and the select. The tick runs at the
; level of its timer, so a tick of the other timer cannot come between the
; read and the write of a shared control register.
                .macro  INSTALL name,ctrl,data,keep,ier,bit,shift,shared,vector,eoi,eoir,colour
\name:
                .if     YMXR_BUFFERED
; A start sets the pass count of the effect to 0 (PASSEND). Init writes the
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
; The data register is read just before the select is written, as in effect.S.
; If a running timer gets a select of another mode, Hatari continues from the
; count that it stored at the last start, timeout, stop or read. After this
; read that is the current count, as on the chip.
                .if     \shared
                move.w  d0,-(sp)
                move.b  \ctrl.w,d0              ; the other timer's bits
                and.b   #\keep,d0               ; are kept
\{name}_sel:    or.b    #0,d0                   ; +3: the select, shifted
                tst.b   \data.w
                move.b  d0,\ctrl.w
                move.w  (sp)+,d0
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
; A call of play can perform the start itself, before the tick of the timer
; comes (buffer.S, ymxr_pnact). _skip then branches to here. Only the vector
; is aimed at the new handler. The stop, the count and the select are left to
; the tick of the timer.
\{name}_play:   move.l  \{name}_vec+2(pc),\vector.w
                bra.s   \{name}_rest
                .endif
                .endm
