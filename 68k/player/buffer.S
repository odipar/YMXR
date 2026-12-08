; buffer.S - the buffered player (BINARIES.md 2.12): the advance, which
; runs the frame procedure ahead of play into a ring of frame commands,
; the routines the frame's writes call there (puts.S), and the play call,
; which executes one frame of commands.

; The ring's write pointer while the advance runs a frame, and a word set
; where a C_ROW of the open window has read a row, so the places after it
; add the row.
ymxr_rw:        dc.l    0
ymxr_live:      dc.w    0

; A frame the play call runs (ymxr_inline) is direct: a byte set while it
; runs, and each command executed as the frame appends it, from the
; frame's first byte in the ring, with the workspace and the row the last
; C_ROW read, so the frame makes each write where a player without the
; ring makes it.
ymxr_direct:    dc.w    0
ymxr_dbase:     dc.l    0
ymxr_dws:       dc.l    0
ymxr_drow:      dc.l    0

; A command just appended, a1 at ymxr_rw: executed now in a direct frame.
                .macro  DEXEC
                tst.b   ymxr_direct-ymxr_rw(a1)
                beq.s   .d\~
                bsr.w   ymxr_dexec
.d\~:
                .endm

; Each kind's table of handlers, by shape: 2 the handler of two columns,
; 3 of three, 4 the counted handler, 5 the counted handler of two
; columns, 6 of three. A reset reads the running handler here, at the
; shape's word less 4.
ymxr_shapes:    dc.w    ymxr_at_two-ymxr_shapes,ymxr_at_three-ymxr_shapes
                dc.w    ymxr_at_counted-ymxr_shapes
                dc.w    ymxr_at_envelope-ymxr_shapes
                dc.w    ymxr_at_countedthree-ymxr_shapes

; ------------------------------------------------------------ the writes

; Each routine appends one command at ymxr_rw and moves it past the
; command. The operands are on the stack above the return address, as the
; macros of puts.S push them, and each register is kept. A store sets the
; condition codes from its value, as the move it replaces does: the loop
; heads branch on the cell's store (LOOPHD).
ymxr_putb:      movem.l a0-a1,-(sp)
                lea     ymxr_rw(pc),a1
                tst.b   ymxr_direct-ymxr_rw(a1)
                bne.s   .direct
                movea.l (a1),a0
                move.w  #C_STB,(a0)+
                move.l  12(sp),(a0)+
                move.w  16(sp),(a0)+
                move.l  a0,(a1)
                movem.l (sp)+,a0-a1
                tst.b   8(sp)
                rts
.direct:        movea.l 12(sp),a0
                move.b  16(sp),(a0)
                movem.l (sp)+,a0-a1
                tst.b   8(sp)
                rts

ymxr_putw:      movem.l a0-a1,-(sp)
                lea     ymxr_rw(pc),a1
                tst.b   ymxr_direct-ymxr_rw(a1)
                bne.s   .direct
                movea.l (a1),a0
                move.w  #C_STW,(a0)+
                move.l  12(sp),(a0)+
                move.w  16(sp),(a0)+
                move.l  a0,(a1)
                movem.l (sp)+,a0-a1
                tst.w   8(sp)
                rts
.direct:        movea.l 12(sp),a0
                move.w  16(sp),(a0)
                movem.l (sp)+,a0-a1
                tst.w   8(sp)
                rts

ymxr_putl:      movem.l a0-a1,-(sp)
                lea     ymxr_rw(pc),a1
                tst.b   ymxr_direct-ymxr_rw(a1)
                bne.s   .direct
                movea.l (a1),a0
                move.w  #C_STL,(a0)+
                move.l  12(sp),(a0)+
                move.l  16(sp),(a0)+
                move.l  a0,(a1)
                movem.l (sp)+,a0-a1
                tst.l   8(sp)
                rts
.direct:        movea.l 12(sp),a0
                move.l  16(sp),(a0)
                movem.l (sp)+,a0-a1
                tst.l   8(sp)
                rts

; A place: C_PLACEW or C_PLACEL where a C_ROW of the window has read a
; row, a store otherwise.
ymxr_putpw:     movem.l a0-a1,-(sp)
                lea     ymxr_rw(pc),a1
                movea.l (a1),a0
                move.w  #C_STW,(a0)+
                tst.w   ymxr_live-ymxr_rw(a1)
                beq.s   .store
                move.w  #C_PLACEW,-2(a0)
.store:         move.l  12(sp),(a0)+
                move.w  16(sp),(a0)+
                move.l  a0,(a1)
                DEXEC
                movem.l (sp)+,a0-a1
                tst.w   8(sp)
                rts

ymxr_putpl:     movem.l a0-a1,-(sp)
                lea     ymxr_rw(pc),a1
                movea.l (a1),a0
                move.w  #C_STL,(a0)+
                tst.w   ymxr_live-ymxr_rw(a1)
                beq.s   .store
                move.w  #C_PLACEL,-2(a0)
.store:         move.l  12(sp),(a0)+
                move.l  16(sp),(a0)+
                move.l  a0,(a1)
                DEXEC
                movem.l (sp)+,a0-a1
                tst.l   8(sp)
                rts

; A control register's bits: the or in the high byte, the and in the low.
ymxr_putmod:    movem.l a0-a1,-(sp)
                lea     ymxr_rw(pc),a1
                movea.l (a1),a0
                move.w  #C_MODB,(a0)+
                move.l  12(sp),(a0)+
                move.w  16(sp),(a0)+
                move.l  a0,(a1)
                DEXEC
                movem.l (sp)+,a0-a1
                rts

; C_ROW: R, the first place, the shape's word and the handler or vector,
; from 12(sp) up past the registers kept; the places after it add the row.
ymxr_putrow:    movem.l a0-a1,-(sp)
                lea     ymxr_rw(pc),a1
                movea.l (a1),a0
                move.w  #C_ROW,(a0)+
                move.l  22(sp),(a0)+
                move.w  20(sp),(a0)+
                move.l  16(sp),(a0)+
                move.l  12(sp),(a0)+
                move.l  a0,(a1)
                st      ymxr_live-ymxr_rw(a1)
                DEXEC
                movem.l (sp)+,a0-a1
                rts

; C_PICK: the address, then the even row's byte and the odd row's, each
; the high byte of its word.
ymxr_putpick:   movem.l a0-a1,-(sp)
                lea     ymxr_rw(pc),a1
                movea.l (a1),a0
                move.w  #C_PICK,(a0)+
                move.l  12(sp),(a0)+
                move.w  16(sp),(a0)+
                move.w  18(sp),(a0)+
                move.l  a0,(a1)
                DEXEC
                movem.l (sp)+,a0-a1
                rts

; A command of a long: its word and an effect (QKEEP, QRESTORE).
ymxr_emitl:     movem.l a0-a1,-(sp)
                lea     ymxr_rw(pc),a1
                movea.l (a1),a0
                move.l  12(sp),(a0)+
                move.l  a0,(a1)
                DEXEC
                movem.l (sp)+,a0-a1
                rts

; A window: C_LOCK and C_UNLOCK, and in a direct frame the level itself,
; kept in the word LOCK reserves at 4(sp).
ymxr_lock:      movem.l a0-a1,-(sp)
                lea     ymxr_rw(pc),a1
                tst.b   ymxr_direct-ymxr_rw(a1)
                bne.s   .direct
                movea.l (a1),a0
                move.w  #C_LOCK,(a0)+
                move.l  a0,(a1)
                movem.l (sp)+,a0-a1
                rts
.direct:        movem.l (sp)+,a0-a1
                move.w  sr,4(sp)
                ori.w   #$0700,sr
                rts

ymxr_unlock:    movem.l a0-a1,-(sp)
                lea     ymxr_rw(pc),a1
                clr.w   ymxr_live-ymxr_rw(a1)
                tst.b   ymxr_direct-ymxr_rw(a1)
                bne.s   .direct
                movea.l (a1),a0
                move.w  #C_UNLOCK,(a0)+
                move.l  a0,(a1)
                movem.l (sp)+,a0-a1
                rts
.direct:        movem.l (sp)+,a0-a1
                move.w  4(sp),sr
                rts

; In a direct frame the commands from ymxr_dbase to ymxr_rw executed now,
; and ymxr_rw back at ymxr_dbase. Every register kept.
ymxr_dexec:     movem.l d0-d7/a0-a6,-(sp)
                lea     ymxr_rw(pc),a0
                movea.l (a0),a1
                move.w  #C_END,(a1)
                movea.l ymxr_dbase-ymxr_rw(a0),a1
                move.l  a1,(a0)
                movea.l ymxr_dws-ymxr_rw(a0),a6
                movea.l WS_RING(a6),a5
                lea     YM_SELECT.w,a2
                move.l  ymxr_drow-ymxr_rw(a0),d7
                bsr     ymxr_exec
                lea     ymxr_drow(pc),a0
                move.l  d7,(a0)
                movem.l (sp)+,d0-d7/a0-a6
                rts

; The frame's register block closed, a2 past its last word: its count
; written and ymxr_rw moved past it, and in a direct frame the block
; executed. d0 clobbered.
ymxr_bclose:    movem.l a2-a3,-(sp)
                lea     ymxr_rw(pc),a3
                move.l  a2,d0
                movea.l (a3),a2                 ; the block's C_REGS
                move.l  d0,(a3)
                sub.l   a2,d0
                subq.l  #4,d0
                lsr.w   #1,d0
                move.w  d0,2(a2)
                tst.b   ymxr_direct-ymxr_rw(a3)
                beq.s   .out
                bsr.s   ymxr_dexec
.out:           movem.l (sp)+,a2-a3
                rts

; ------------------------------------------------------------- the ring

; The ring at init, a6 the workspace: a3 the host's ring header, or 0 for
; the workspace's ring of one frame. The ring emptied, and ymxr_rw at its
; first byte. d0 0, or -1 where the host's ring is under RING_LEAST bytes
; or over 65,536, which the word indices do not reach.
ymxr_ring:      move.l  a3,d0
                bne.s   .host
                lea     WS_RHEAD(a6),a3
                lea     WS_RBODY(a6),a1
                move.l  a1,RG_BASE(a3)
                move.l  #FRAME_MAX+4,RG_BYTES(a3)
.host:          move.l  RG_BYTES(a3),d0
                cmp.l   #RING_LEAST,d0
                bcs.s   .bad
                cmp.l   #$10000,d0
                bhi.s   .bad
                move.l  a3,WS_RING(a6)
                clr.l   RG_READ(a3)
                clr.b   RG_BUSY(a3)
                clr.w   WS_BEND(a6)
                lea     ymxr_rw(pc),a1
                move.l  RG_BASE(a3),(a1)
                clr.w   ymxr_live-ymxr_rw(a1)
                moveq   #0,d0
                rts
.bad:           moveq   #-1,d0
                rts

; The room for one frame, a5 the ring header: ymxr_rw where the frame
; goes, and d0 0; or -1 where the ring has no room. A frame goes at the
; write index where FRAME_MAX bytes and the two of a later C_WRAP are free
; up to the ring's end and the write index is at or past the read index;
; otherwise past a C_WRAP at the ring's first byte, where the read index
; is past FRAME_MAX; and behind the read index where more than FRAME_MAX
; bytes are free up to it. An empty ring is moved to its first byte in
; one write of both indices, which a play call reads as empty throughout.
; d0 to d2 and a1 clobbered.
ymxr_room:      move.l  RG_READ(a5),d0          ; the read index, then the
                move.w  d0,d1                   ; write index
                swap    d0
                cmp.w   d0,d1
                bne.s   .held
                clr.l   RG_READ(a5)             ; empty
                moveq   #0,d0
                moveq   #0,d1
.held:          andi.l  #$FFFF,d0
                andi.l  #$FFFF,d1
                movea.l RG_BASE(a5),a1
                cmp.l   d0,d1
                bcs.s   .behind
                move.l  RG_BYTES(a5),d2
                sub.l   d1,d2
                cmp.l   #FRAME_MAX+2,d2
                bcc.s   .here
                cmp.l   #FRAME_MAX,d0
                bls.s   .full
                move.w  #C_WRAP,(a1,d1.l)
                moveq   #0,d1
                bra.s   .here
.behind:        sub.l   d1,d0
                cmp.l   #FRAME_MAX,d0
                bls.s   .full
.here:          adda.l  d1,a1
                move.l  a1,d2
                lea     ymxr_rw(pc),a1
                move.l  d2,(a1)
                moveq   #0,d0
                rts
.full:          moveq   #-1,d0
                rts

; ---------------------------------------------------------- the advance

; The advance (BINARIES.md 2.12), a0 the workspace and d0.w the most
; frames, 0 for as many as the ring has room for: each frame of the tune
; run into the ring and its write index moved past it, until the ring is
; full, the next frame is left to the play call (WS_LEFT), or the tune has
; played its last row, which is C_ENDED in the ring. d0.l the frames
; added. Every other register kept. Where the next frame runs in the play
; call the advance returns before it sets the busy byte, and it reads the
; byte again once the busy byte is set: a play call between the two runs
; that frame.
YMXR_advance:   movem.l d1-d7/a0-a6,-(sp)
                movea.l WS_RING(a0),a5
                moveq   #0,d7
                tst.b   WS_LEFT(a0)
                bne.s   .out
                st      RG_BUSY(a5)
                move.w  d0,d6
.frame:         tst.b   WS_LEFT(a0)
                bne.s   .done
                tst.b   WS_BEND(a0)
                bne.s   .done
                tst.w   d6
                beq.s   .room
                cmp.w   d6,d7
                beq.s   .done
.room:          bsr     ymxr_room
                tst.l   d0
                bmi.s   .done
                bsr.s   ymxr_one
                bmi.s   .done
                addq.w  #1,d7
                bra.s   .frame
.done:          sf      RG_BUSY(a5)
.out:           moveq   #0,d0
                move.w  d7,d0
                movem.l (sp)+,d1-d7/a0-a6
                rts

; One frame into the ring at ymxr_rw, a0 the workspace and a5 the ring
; header: the frame and C_END, or C_ENDED where the tune has played its
; last row; the write index moved past it, and WS_LEFT set for the frame
; after it. d0 0, or -1 for C_ENDED, and the condition codes from it.
; d1 to d5, a1 to a4 and a6 clobbered.
ymxr_one:       movem.l d6-d7/a0/a5,-(sp)
                bsr     ymxr_frames
                movem.l (sp)+,d6-d7/a0/a5
                movea.l ymxr_rw(pc),a1
                tst.l   d0
                bmi.s   .ended
                move.w  #C_END,(a1)+
                bsr.s   .publish
                bsr.s   ymxr_needs
                moveq   #0,d0
                rts
.ended:         move.w  #C_ENDED,(a1)+
                st      WS_BEND(a0)
                bsr.s   .publish
                moveq   #-1,d0
                rts
; The write index past the frame, a1 its end, in one word write.
.publish:       move.l  a1,d0
                sub.l   RG_BASE(a5),d0
                move.w  d0,RG_WRITE(a5)
                rts

; WS_LEFT for the next frame, a0 the workspace: set where the play call
; runs it, by WS_MODE: 0, none; 1, a frame with a start pending or whose
; row sets a target, a source, a control, a mapping or a cut column of an
; effect the tune runs (ymxr_probe); 2, every frame. d0, d1 and a1
; clobbered.
ymxr_needs:     move.b  WS_MODE(a0),d0
                beq.s   .set
                subq.b  #1,d0
                bne.s   .yes
                .if     YMXR_DEFER
                move.b  WS_FX+FX_PENDING(a0),d0
                or.b    WS_FX+FX_SIZE+FX_PENDING(a0),d0
                or.b    WS_FX+FX_SIZE+FX_SIZE+FX_PENDING(a0),d0
                or.b    WS_FX+FX_SIZE+FX_SIZE+FX_SIZE+FX_PENDING(a0),d0
                bne.s   .yes
                .endif
                .if     YMXR_DEFER|YMXR_MAP
                movea.l WS_STATE+IM_POINTER(a0),a1
                bsr.s   ymxr_probe
                tst.b   d1
                bmi.s   .yes
                .endif
                moveq   #0,d0
                bra.s   .set
.yes:           st      d0
.set:           move.b  d0,WS_LEFT(a0)
                rts

                .if     YMXR_DEFER|YMXR_MAP
; The columns of the row at a1 that send a frame to the play call, or'ed
; into d1, whose bit 7 is then set where the row sets one: each a read
; site init writes as it writes the frame's (play.S, ymxr_sites).
                .macro  PROBE   col
p\{col}:
                or.b    $7FFF(a1),d1
                .endm
; An effect's columns, where the tune runs it; the sites' labels end the
; scope of a local one, so the branch past them is to ymxr_pn and the
; effect.
                .macro  PROBEFX eff,ct,cs,cc,cm,cx
                btst    #\eff,WS_EFFECTS(a0)
                beq.s   ymxr_pn\eff
                PROBE   \ct
                PROBE   \cs
                PROBE   \cc
                .if     YMXR_MAP
                PROBE   \cm
                PROBE   \cx
                .endif
ymxr_pn\eff:
                .endm
ymxr_probe:     moveq   #0,d1
                PROBEFX 0,_14,_15,_16,_30,_34
                PROBEFX 1,_18,_19,_20,_31,_35
                PROBEFX 2,_22,_23,_24,_32,_36
                PROBEFX 3,_26,_27,_28,_33,_37
                rts
                .endif

; WS_MODE and WS_LEFT at init, a6 the workspace: 2 for a tune that copies
; from frame or syncs a voice; 1 for any other in a player with the
; deferred start or the lookup, whose frame reads the vector to find the
; running handler and writes a square's level as the frame runs; 0 for
; any other. Every register kept.
ymxr_modes:     movem.l d0-d1/a0-a1,-(sp)
                movea.l a6,a0
                movea.l WS_TUNE(a0),a1
                moveq   #2,d0
                tst.b   WS_EFFECTS(a0)          ; bit 7: copy from frame
                bmi.s   .mode
                tst.b   TF_SYNC(a1)             ; bit 7: a sync
                bmi.s   .mode
                moveq   #YMXR_DEFER|YMXR_MAP,d0
.mode:          move.b  d0,WS_MODE(a0)
                bsr.w   ymxr_needs
                movem.l (sp)+,d0-d1/a0-a1
                rts

; One frame run in the play call, a0 the workspace, into the empty ring:
; a direct frame (ymxr_direct), whose writes are made as it runs, so the
; ring has its C_END or C_ENDED alone. Every register kept.
ymxr_inline:    movem.l d0-d7/a0-a6,-(sp)
                movea.l WS_RING(a0),a5
                bsr     ymxr_room
                lea     ymxr_rw(pc),a1
                move.l  (a1),ymxr_dbase-ymxr_rw(a1)
                move.l  a0,ymxr_dws-ymxr_rw(a1)
                clr.l   ymxr_drow-ymxr_rw(a1)
                st      ymxr_direct-ymxr_rw(a1)
                bsr     ymxr_one
                lea     ymxr_rw(pc),a1
                sf      ymxr_direct-ymxr_rw(a1)
                movem.l (sp)+,d0-d7/a0-a6
                rts

; ------------------------------------------------------------- the play

; The play call of a buffered player (YMXR_play), a0 the workspace: one
; frame of the ring executed and the read index moved past it. An empty
; ring runs the next frame in the play call first (ymxr_inline), unless
; an advance is running, which the play call leaves to finish: the chip
; and the timers are then left as they are. d0 0, or -1 where the tune
; has played its last row.
ymxr_bplay:     movem.l d6-d7/a6,-(sp)
                .if     YMXR_PERF
                move.w  PERF_COLOUR.w,-(sp)     ; as the frame's call marks
                move.b  PERF_BEAM.w,d0          ; itself (play.S)
                move.w  #PERF_SYNC,d1
.beam:          cmp.b   PERF_BEAM.w,d0
                dbne    d1,.beam
                move.w  #PERF_FRAME,PERF_COLOUR.w
                .endif
                movea.l a0,a6
                movea.l WS_RING(a6),a5
                move.l  RG_READ(a5),d0
                move.w  d0,d1
                swap    d0
                cmp.w   d0,d1
                bne.s   .run
                moveq   #0,d2
                tst.b   RG_BUSY(a5)
                bne.s   .out
                tst.b   WS_BEND(a6)
                bne.s   .out
                movea.l a6,a0
                bsr     ymxr_inline
                move.l  RG_READ(a5),d0
                move.w  d0,d1
                swap    d0
                cmp.w   d0,d1
                beq.s   .out
.run:           andi.l  #$FFFF,d0
                movea.l RG_BASE(a5),a1
                adda.l  d0,a1
                lea     YM_SELECT.w,a2
                moveq   #0,d7
                bsr.s   ymxr_exec
                move.l  d0,d2
                bmi.s   .out                    ; C_ENDED, left in the ring
                move.l  a1,d0
                sub.l   RG_BASE(a5),d0
                move.w  d0,RG_READ(a5)
.out:
                .if     YMXR_PERF
                move.w  #PERF_BAR,PERF_COLOUR.w ; the timers' bar
                lea     ymxr_perf_acc(pc),a0
                move.w  (a0),d0
                clr.w   (a0)
.bar:           dbra    d0,.bar
                move.w  (sp)+,PERF_COLOUR.w
                .endif
                move.l  d2,d0
                movem.l (sp)+,d6-d7/a6
                rts

; One frame's commands from a1, past its C_END: a2 the chip's select
; register, a5 the ring header, a6 the workspace, d7 the row the last
; C_ROW read. d0 0, or -1 at C_ENDED, with a1 at it. d0 to d5, a3 and a4
; clobbered.
ymxr_exec:      move.w  (a1)+,d0
                jmp     .at(pc,d0.w)
.at:            bra.w   .end
                bra.w   .wrap
                bra.w   .stb
                bra.w   .stw
                bra.w   .stl
                bra.w   .modb
                bra.w   .lock
                bra.w   .unlock
                bra.w   .row
                bra.w   .placew
                bra.w   .placel
                bra.w   .pick
                bra.w   .keep
                bra.w   .restore
                bra.w   .regs
                subq.l  #2,a1                   ; C_ENDED
                moveq   #-1,d0
                rts
.end:           moveq   #0,d0
                rts
.wrap:          movea.l RG_BASE(a5),a1
                bra.s   ymxr_exec
.stb:           movea.l (a1)+,a3
                move.b  (a1),(a3)
                addq.l  #2,a1
                bra.s   ymxr_exec
.stw:           movea.l (a1)+,a3
                move.w  (a1)+,(a3)
                bra.s   ymxr_exec
.stl:           movea.l (a1)+,a3
                move.l  (a1)+,(a3)
                bra.s   ymxr_exec
.modb:          movea.l (a1)+,a3
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                move.b  (a3),d0
                and.b   1(a1),d0
                or.b    (a1),d0
                move.b  d0,(a3)
                move.w  (sp)+,sr
                addq.l  #2,a1
                bra.s   ymxr_exec
.lock:          move.w  sr,-(sp)
                ori.w   #$0700,sr
                bra.w   ymxr_exec
.unlock:        move.w  (sp)+,sr
                bra.w   ymxr_exec
; The row the running handler is at: a square's from the half its
; immediate's bit 7 marks, every other's from its place against the
; first, modulo R where R is not 0 and the row is R or more.
.row:           movea.l (a1)+,a3
                cmpa.w  #$400,a3
                bcc.s   .handler
                movea.l (a3),a3                 ; through the vector
.handler:       move.w  (a1)+,d0
                move.l  (a1)+,d5
                move.l  (a1)+,d4
                tst.w   d0
                bmi.s   .square
                .if     YMXR_PCREL
                move.w  TICK_PTR(a3),d3
                ext.l   d3
                lea     TICK_PTR(a3),a3
                add.l   a3,d3
                .else
                move.l  TICK_PTR(a3),d3
                .endif
                sub.l   d5,d3
                bra.s   .mod
.square:        moveq   #0,d3
                tst.b   SQ_VAL(a3)
                bpl.s   .mod
                moveq   #1,d3
.mod:           tst.l   d4
                beq.s   .rowed
                bsr     ymxr_rem
.rowed:         move.l  d3,d7
                bra.w   ymxr_exec
.placew:        movea.l (a1)+,a3
                move.w  (a1)+,d0
                add.w   d7,d0
                move.w  d0,(a3)
                bra.w   ymxr_exec
.placel:        movea.l (a1)+,a3
                move.l  (a1)+,d0
                add.l   d7,d0
                move.l  d0,(a3)
                bra.w   ymxr_exec
.pick:          movea.l (a1)+,a3
                btst    #0,d7
                beq.s   .even
                move.b  2(a1),(a3)
                bra.s   .picked
.even:          move.b  (a1),(a3)
.picked:        addq.l  #4,a1
                bra.w   ymxr_exec
.keep:          move.w  (a1)+,d0
                add.w   d0,d0
                lea     ymxr_xkeeps(pc),a3
                move.w  (a3,d0.w),d0
                jsr     (a3,d0.w)
                bra.w   ymxr_exec
.restore:       move.w  (a1)+,d0
                add.w   d0,d0
                lea     ymxr_xrests(pc),a3
                move.w  (a3,d0.w),d0
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                jsr     (a3,d0.w)
                move.w  (sp)+,sr
                bra.w   ymxr_exec
.regs:          move.w  (a1)+,d1
                bra.s   .counted
.write:         move.w  (a1)+,d0
                movep.w d0,(a2)
.counted:       dbra    d1,.write
                bra.w   ymxr_exec

; The commands init appends, the claims at init, executed at init: the
; ring is left empty and ymxr_rw at its first byte. a6 the workspace;
; every register kept.
ymxr_initrun:   movem.l d0-d7/a0-a6,-(sp)
                movea.l ymxr_rw(pc),a1
                move.w  #C_END,(a1)
                movea.l WS_RING(a6),a5
                movea.l RG_BASE(a5),a1
                lea     ymxr_rw(pc),a0
                move.l  a1,(a0)
                lea     YM_SELECT.w,a2
                moveq   #0,d7
                bsr     ymxr_exec
                movem.l (sp)+,d0-d7/a0-a6
                rts

; The ring emptied at stop, a6 the workspace. d0 clobbered.
ymxr_unring:    move.l  WS_RING(a6),d0
                beq.s   .none
                exg     d0,a6
                clr.l   RG_READ(a6)
                exg     d0,a6
.none:          rts

; ------------------------------------------------- the claims at play

; Each effect's claim and restore as the play call performs them (C_KEEP,
; C_RESTORE), a6 the workspace, with the claims the play call has made in
; WS_PLAYED: stop restores the timers of these (stop.S). A restore runs
; at level 7. d0 to d3 and a3 clobbered.
                PIECE   claims_9
ymxr_xkeeps:    dc.w    ymxr_xkeep0-ymxr_xkeeps,ymxr_xkeep1-ymxr_xkeeps
                dc.w    ymxr_xkeep2-ymxr_xkeeps,ymxr_xkeep3-ymxr_xkeeps
ymxr_xrests:    dc.w    ymxr_xrest0-ymxr_xrests,ymxr_xrest1-ymxr_xrests
                dc.w    ymxr_xrest2-ymxr_xrests,ymxr_xrest3-ymxr_xrests
                ENDPIECE claims_9
                PIECE   claim0_5
ymxr_xkeep0:    KEEP    0,$FFFFFA19,$F0,$134,$FFFFFA07,5,ymxr_tick0
                bset    #0,WS_PLAYED(a6)
                rts
ymxr_xrest0:    btst    #0,WS_PLAYED(a6)
                beq.s   .no
                RESTORE 0,$FFFFFA19,$F0,$134,$FFFFFA07,5,$FFFFFA1F
                bclr    #0,WS_PLAYED(a6)
.no:            rts
                ENDPIECE claim0_5
                PIECE   claim1_5
ymxr_xkeep1:    KEEP    1,$FFFFFA1D,$F0,$110,$FFFFFA09,4,ymxr_tick1
                bset    #1,WS_PLAYED(a6)
                rts
ymxr_xrest1:    btst    #1,WS_PLAYED(a6)
                beq.s   .no
                RESTORE 1,$FFFFFA1D,$F0,$110,$FFFFFA09,4,$FFFFFA25
                bclr    #1,WS_PLAYED(a6)
.no:            rts
                ENDPIECE claim1_5
                PIECE   claim2_5
ymxr_xkeep2:    KEEP    2,$FFFFFA1B,$F0,$120,$FFFFFA07,0,ymxr_tick2
                bset    #2,WS_PLAYED(a6)
                rts
ymxr_xrest2:    btst    #2,WS_PLAYED(a6)
                beq.s   .no
                RESTORE 2,$FFFFFA1B,$F0,$120,$FFFFFA07,0,$FFFFFA21
                bclr    #2,WS_PLAYED(a6)
.no:            rts
                ENDPIECE claim2_5
                PIECE   claim3_5
ymxr_xkeep3:    KEEP    3,$FFFFFA1D,$0F,$114,$FFFFFA09,5,ymxr_tick3
                bset    #3,WS_PLAYED(a6)
                rts
ymxr_xrest3:    btst    #3,WS_PLAYED(a6)
                beq.s   .no
                RESTORE 3,$FFFFFA1D,$0F,$114,$FFFFFA09,5,$FFFFFA23
                bclr    #3,WS_PLAYED(a6)
.no:            rts
                ENDPIECE claim3_5
