; tables.S - each effect's timer, the registers of the targets that write
; several, and the parked place.

; The effects whose frame code and general handler a player has, a bit
; an effect: init writes the read sites, the head and the reset of these
; effects alone, and links their handlers. A core as carried has all
; four, and a link writes the effects of the song (doc/LINKER.md).
ymxr_k_effect:  dc.w    $000F
; The instances of each kind of handler a player has, a bit an effect,
; which init links: a link writes the effects that start a source of the
; kind.
ymxr_k_square:  dc.w    $000F
ymxr_k_one:     dc.w    $000F
ymxr_k_counted: dc.w    $000F
ymxr_k_two:     dc.w    $000F
ymxr_k_three:   dc.w    $000F
ymxr_k_envelope: dc.w   $000F
ymxr_k_countedthree: dc.w $000F
; The handlers of a target of a sync, a piece of their kind's block.
                PIECE   synced_6
ymxr_k_synced:  dc.w    $000F
                ENDPIECE synced_6
; The effects that keep the remap's piece, the cut's and the deferred
; start's of their frame code, a bit an effect: init aims an effect's
; branches at the three where its bit is set and the tune maps a value,
; is of version 11 or defers a start.
                .if     YMXR_MAP
ymxr_k_map:     dc.w    $000F
ymxr_k_cut:     dc.w    $000F
                .endif
                .if     YMXR_DEFER
ymxr_k_defer:   dc.w    $000F
                .endif

; Each effect's handler of a kind, from the kind's table: a start reads
; the instance there, which a link moves as it leaves instances out.
                .macro  AT      kind,first
ymxr_at_\kind:  dc.w    \{first}0-ymxr_at_\kind,\{first}1-ymxr_at_\kind
                dc.w    \{first}2-ymxr_at_\kind,\{first}3-ymxr_at_\kind
                .endm
                .if     YMXR_DEFER|YMXR_MAP
                AT      tick,ymxr_tick
                AT      square,ymxr_sq
                AT      one,ymxr_one
                .endif
                .if     YMXR_MAP
; The instances of each lookup kind a player has, a bit an effect, which
; init links: a link writes the effects that map a source of the kind.
ymxr_k_lk:      dc.w    $000F
ymxr_k_lc:      dc.w    $000F
ymxr_k_lt:      dc.w    $000F
ymxr_k_ln:      dc.w    $000F
ymxr_k_lb:      dc.w    $000F
ymxr_k_lv:      dc.w    $000F
ymxr_k_le:      dc.w    $000F
ymxr_k_lf:      dc.w    $000F
ymxr_k_lg:      dc.w    $000F
ymxr_k_lh:      dc.w    $000F
                .endif
                .if     YMXR_BUFFERED
; The byte a frame the play call runs sets (buffer.S), here in the middle
; of the player, so each test of it through the program counter is a
; word's displacement from the frame code, the lookup's and the cut's
; routines.
ymxr_direct:    dc.w    0
                .endif
                .if     YMXR_BUFFERED&YMXR_MAP&(1-YMXR_DEFER)
; A source that plays once stops its timer at the tick that reads its
; last row, which the advance does not see, and a recut or a remap on a
; stopped timer changes the kept cut or mapping alone (SPEC.md 1.10.2,
; 4.3.2). In the advance, where the running source plays once, the
; commands of a recut or a remap follow a guard (C_IFRUN), which the play
; call reads: it runs them where the timer counts and skips them where
; it has stopped. The advance's record follows the recut or the remap
; either way, and once the timer stops it stays stopped to the next
; start, which writes the handler whole: a later guard skips its span as
; well.
;
; The guard's open, where the running source plays once and the frame
; is the advance's: d0 the control register in its high word and the
; timer's select bits in its low byte, a3 the record, d4 the effect and
; d2 the row's control byte. The first guard of the effect in the frame
; copies the record to WS_SNAP and sets the effect's bit of WS_GWAIT, and
; reads the register before the row's reset where the row resets the
; timer (bit 6); a later one skips as the first did (bit 7). Every
; register but d0 preserved.
ymxr_gopen:     btst    #0,ymxr_direct(pc)
                bne.s   .none
                movem.l d1/a2,-(sp)
                movea.l FX_FIRST(a3),a2
                move.l  DT_REPEAT-DT_PAYLOAD(a2),d1
                cmp.l   DT_ROWS-DT_PAYLOAD(a2),d1
                bne.s   .repeats
                move.w  #C_IFRUN,(a6)+
                swap    d0
                move.w  d0,(a6)+                ; the control register
                swap    d0
                move.b  d0,(a6)+                ; the select bits
                move.b  d4,d1                   ; the effect
                btst    d4,WS_GWAIT(a0)
                bne.s   .later                  ; a later guard of the frame
                bsr.s   ymxr_gsnap
                bset    d4,WS_GWAIT(a0)
                bclr    d4,WS_GDONE(a0)
                tst.b   d2
                bpl.s   .now
                btst    #6,d2
                beq.s   .now
                bset    #6,d1                   ; the byte read before the
                bra.s   .now                    ; row's reset
.later:         bset    #7,d1
.now:           move.b  d1,(a6)+
                move.l  a6,WS_GUARD(a0)
                clr.w   (a6)+                   ; the span, at the close
.repeats:       movem.l (sp)+,d1/a2
.none:          rts

; The record a3 of effect d4 to its copy at WS_SNAP. Every register
; preserved.
ymxr_gsnap:     movem.l d1/a2-a3,-(sp)
                move.w  d4,d1
                mulu    #FX_SIZE,d1
                lea     WS_SNAP(a0),a2
                adda.w  d1,a2
                moveq   #FX_SIZE/4-1,d1
.copy:          move.l  (a3)+,(a2)+
                dbra    d1,.copy
                movem.l (sp)+,d1/a2-a3
                rts

; The guard's close: the span past its word. Every register preserved.
ymxr_gclose:    move.l  d0,-(sp)
                move.l  WS_GUARD(a0),d0
                beq.s   .none
                clr.l   WS_GUARD(a0)
                move.l  a2,-(sp)
                movea.l d0,a2
                move.l  a6,d0
                sub.l   a2,d0
                subq.l  #2,d0
                move.w  d0,(a2)
                movea.l (sp)+,a2
.none:          move.l  (sp)+,d0
                rts

; The record of effect d4 and its copy at WS_SNAP exchanged. Every
; register preserved.
ymxr_gswap:     movem.l d0-d1/a2-a3,-(sp)
                move.w  d4,d1
                and.w   #3,d1
                mulu    #FX_SIZE,d1
                lea     WS_FX(a0),a2
                adda.w  d1,a2
                lea     WS_SNAP(a0),a3
                adda.w  d1,a3
                moveq   #(FX_SIZE/4)-1,d1
.swap:          move.l  (a2),d0
                move.l  (a3),(a2)+
                move.l  d0,(a3)+
                dbra    d1,.swap
                movem.l (sp)+,d0-d1/a2-a3
                rts

; The place's reset for each outcome of the guard of effect d4 (WS_TWIN):
; with WS_TWIN 0, the record and its copy exchanged, WS_TWIN set and a
; guard opened that runs its span where the effect's guard skipped; in
; the first pass, the guard closed, the record back, and a guard opened
; that runs its span where the effect's guard ran, NZ; in the second, the
; guard closed and WS_TWIN 0, Z. d0 and d4 clobbered.
ymxr_twin:      move.b  WS_TWIN(a0),d0
                bmi.s   .pass
                bsr.s   ymxr_gswap
                move.b  d4,d0
                or.b    #$80,d0
                move.b  d0,WS_TWIN(a0)
                or.b    #$A0,d0                 ; where it skipped
                bra.s   .open
.pass:          bsr     ymxr_gclose
                moveq   #3,d4
                and.b   d0,d4
                bset    #6,WS_TWIN(a0)
                bne.s   .end
                bsr.s   ymxr_gswap
                move.b  d4,d0
                or.b    #$80,d0                 ; where it ran
.open:          move.w  #C_IFRUN,(a6)+
                clr.l   (a6)+                   ; no register: the outcome
                move.b  d0,-1(a6)
                move.l  a6,WS_GUARD(a0)
                clr.w   (a6)+                   ; the span, at the close
                moveq   #1,d0
                rts
.end:           clr.b   WS_TWIN(a0)
                rts

; The guards the play call ran, a0 the workspace: each effect of
; WS_GWAIT whose bit of WS_GDONE is set leaves WS_GWAIT, and where its
; guard skipped its span, the fields of its record the recut and the
; remap write are those of its copy, as before the guard: the running
; source, its mapping and cut, and the page byte's cache. The kept cut and
; mapping, the target, the rate and the pages' fills remain. Z where no
; guard waits. d0 and d1 clobbered.
ymxr_gres:      move.b  WS_GWAIT(a0),d0
                beq.w   .none
                movem.l d2/a2-a3,-(sp)
                moveq   #3,d1
.each:          btst    d1,d0
                beq.s   .next
                btst    d1,WS_GDONE(a0)
                beq.s   .next
                bclr    d1,WS_GWAIT(a0)
                btst    d1,WS_GSKIP(a0)
                beq.s   .next
                move.w  d1,d2
                mulu    #FX_SIZE,d2
                lea     WS_FX(a0),a3
                adda.w  d2,a3
                lea     WS_SNAP(a0),a2
                adda.w  d2,a2
                move.b  FX_SHAPE(a2),FX_SHAPE(a3)
                move.l  FX_FIRST(a2),FX_FIRST(a3)
                move.l  FX_FIRST+4(a2),FX_FIRST+4(a3)
                move.l  FX_FIRST+8(a2),FX_FIRST+8(a3)
                move.l  FX_ROWS(a2),FX_ROWS(a3)
                move.b  FX_RUN(a2),FX_RUN(a3)
                move.b  FX_USE(a2),FX_USE(a3)
                move.b  FX_LEVEL(a2),FX_LEVEL(a3)
                move.l  FX_LBYTE(a2),FX_LBYTE(a3)
                move.l  FX_LKEY(a2),FX_LKEY(a3)
                move.l  FX_LMAP(a2),FX_LMAP(a3)
                move.b  FX_LCUR(a2),FX_LCUR(a3)
                move.b  FX_CRUN(a2),FX_CRUN(a3)
.next:          dbra    d1,.each
                movem.l (sp)+,d2/a2-a3
                tst.b   WS_GWAIT(a0)
.none:          rts

; At a row's reset, where the running source plays once, the control
; register before the reset (C_SAVEB), which a guard of the row reads:
; on the stack the control register in the high word and the effect in
; the low one. Every register preserved.
ymxr_gsave:     movem.l d0/a2,-(sp)
                move.w  14(sp),d0               ; the effect
                mulu    #FX_SIZE,d0
                lea     WS_FX(a0),a2
                adda.w  d0,a2
                movea.l FX_FIRST(a2),a2
                move.l  DT_REPEAT-DT_PAYLOAD(a2),d0
                cmp.l   DT_ROWS-DT_PAYLOAD(a2),d0
                bne.s   .repeats
                move.w  #C_SAVEB,(a6)+
                move.w  12(sp),(a6)+            ; the control register
.repeats:       movem.l (sp)+,d0/a2
                rts

; A page's fill in the advance (C_FILL): page a4, transformation d0 and
; fill kind d5, appended, or before the open guard, so the play call
; fills the page where it skips the guard's span. Every register but a6
; preserved.
ymxr_afill:     movem.l d1/a1-a3,-(sp)
                move.l  WS_GUARD(a0),d1
                beq.s   .append
                movea.l d1,a3
                subq.l  #6,a3                   ; the guard's first byte
                movea.l a6,a2                   ; the span's end
                addq.l  #8,a6
                movea.l a6,a1
.move:          move.w  -(a2),-(a1)             ; the guard and its span
                cmpa.l  a3,a2                   ; past the fill
                bhi.s   .move
                addq.l  #8,d1
                move.l  d1,WS_GUARD(a0)
                move.w  #C_FILL,(a3)+
                move.l  a4,(a3)+
                move.b  d0,(a3)+
                move.b  d5,(a3)
                bra.s   .done
.append:        move.w  #C_FILL,(a6)+
                move.l  a4,(a6)+
                move.b  d0,(a6)+
                move.b  d5,(a6)+
.done:          movem.l (sp)+,d1/a1-a3
                rts

; The control register before a row's reset (C_SAVEB).
ymxr_ran:       dc.w    0
                .endif

; Each effect's timer, as a start reads it: its vector, by which a start
; finds the running handler, and where deferred starts are assembled in,
; its control register, its installer from this table, the select bits of
; that register, and the shift of the select into them, bit 7 set where
; two timers share the register.
                .macro  TIMERAT vector,ctrl,inst,mask,shift
                .if     YMXR_DEFER
                dc.w    \vector,\ctrl,\inst-ymxr_timers
                .else
                dc.w    \vector,\ctrl,0
                .endif
                dc.b    \mask,\shift
                .endm
; The four timers, a piece of the block of the effects.
                PIECE   effects_9
ymxr_timers:    TIMERAT $134,$FA19,ymxr_inst0,$07,$00
                TIMERAT $110,$FA1D,ymxr_inst1,$07,$80
                TIMERAT $120,$FA1B,ymxr_inst2,$07,$00
                TIMERAT $114,$FA1D,ymxr_inst3,$70,$84
; Each effect's callback, a long an effect: init ends every handler of
; the effect in a jmp (xxx).l to it where it is 0 or above, and in an rte
; where it is negative (init.S, ymxr_ends). The SNDH core's init writes
; the four before the player's (BINARIES.md 2.7).
                .if     YMXR_CALLBACKS
ymxr_jumps:     dc.l    -1,-1,-1,-1
                .endif
                ENDPIECE effects_9

                PIECE   several_2
; The targets that write several registers (SPEC.md 2.1): a register and
; the column that writes it, one slot a column and eight bytes a target,
; from target 14. The column the marker is in comes last, so the move
; that writes it leaves the marker in N and the handler tests it there.
ymxr_wide:      dc.b    0,0,  1,1,  0,0,  0,0   ; 14 setToneA:     R0 R1
                dc.b    2,0,  3,1,  0,0,  0,0   ; 15 setToneB:     R2 R3
                dc.b    4,0,  5,1,  0,0,  0,0   ; 16 setToneC:     R4 R5
                dc.b    0,0,  8,2,  1,1,  0,0   ; 17 setVoiceA:    R0 R1 R8
                dc.b    2,0,  9,2,  3,1,  0,0   ; 18 setVoiceB:    R2 R3 R9
                dc.b    4,0, 10,2,  5,1,  0,0   ; 19 setVoiceC:    R4 R5 R10
                dc.b   11,0, 12,1,  0,0,  0,0   ; 20 setEnvelope:  R11 R12
                dc.b   11,0, 12,1, 13,2,  0,0   ; 21 setBuzzer:    R11 R12 R13
                dc.b    8,1,  6,0,  0,0,  0,0   ; 22 setNoiseA:    R6 R8
                dc.b    9,1,  6,0,  0,0,  0,0   ; 23 setNoiseB:    R6 R9
                dc.b   10,1,  6,0,  0,0,  0,0   ; 24 setNoiseC:    R6 R10
                ENDPIECE several_2
; The targets of a sync, the map's rows after setNoiseC, a piece of the
; block of their handler (handlers.S).
                PIECE   synced_5
                dc.b    0,0,  1,1,  0,0,  0,0   ; 25 syncToneA:    R0 R1
                dc.b    2,0,  3,1,  0,0,  0,0   ; 26 syncToneB:    R2 R3
                dc.b    4,0,  5,1,  0,0,  0,0   ; 27 syncToneC:    R4 R5
                ENDPIECE synced_5
                PIECE   several_3
                AT      counted,ymxr_cnt
                AT      two,ymxr_two
                AT      three,ymxr_three
                AT      envelope,ymxr_env
                AT      countedthree,ymxr_cwide
                ENDPIECE several_3
; The handler of a target of a sync, a piece of its kind's block.
                PIECE   synced_2
                AT      synced,ymxr_syn
                ENDPIECE synced_2

; A parked place: a marker with no loop cell, so a tick of a timer no row
; has started writes $80 to R0 and stops its timer (SPEC.md 5.2.1).
ymxr_park:      dc.b    $80
                .even
