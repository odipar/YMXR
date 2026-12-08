; buffer.S - the buffered player (BINARIES.md 2.12): the advance, which
; runs the frame procedure ahead of play into a ring of frame commands,
; the routines the rare writes of a frame the play call runs call
; (puts.S), and the play call, which executes one frame of commands.

; The register block of a frame the play call runs, and the pointer the
; claims append at (QKEEP, ymxr_emitl); and a word set where a C_ROW of
; the open window has read a row in a frame the play call runs, so the
; places after it add the row.
ymxr_rw:        dc.l    0
ymxr_live:      dc.w    0

; The ring's write pointer between advances, and the last address a frame
; starts at with room for it (ymxr_room), 0 where the room is to be read
; again: a play call only moves the read index on, which leaves the room
; at least as large.
ymxr_wat:       dc.l    0
ymxr_lim:       dc.l    0

; A frame the play call runs (ymxr_bplay) is direct: a byte set while it
; runs, and each write is made as the frame reaches it (puts.S), with the
; workspace and the row the last C_ROW read, where a player without the
; ring makes it. The frame's register block goes at the ring's first byte
; and is written to the chip as it closes (ymxr_bclose).
ymxr_direct:    dc.w    0
ymxr_dws:       dc.l    0
ymxr_drow:      dc.l    0

; The row the running handler is at, as C_ROW reads it: a3 the handler,
; or the vector of its timer where the address is below $400; d0.w the
; shape, a negative one a square's; d5 the place at row 0 of its source;
; d4 R of the new source, or 0 for the row alone. d3 the row: a square's
; from the half its immediate's bit 7 marks, every other's from its place
; against the first, modulo R where R is not 0 and the row is R or more.
; d5 and a3 clobbered.
                .macro  ROWAT
                cmpa.w  #$400,a3
                bcc.s   .h\~
                movea.l (a3),a3                 ; through the vector
.h\~:           tst.w   d0
                bmi.s   .q\~
                .if     YMXR_PCREL
                move.w  TICK_PTR(a3),d3
                ext.l   d3
                lea     TICK_PTR(a3),a3
                add.l   a3,d3
                .else
                move.l  TICK_PTR(a3),d3
                .endif
                sub.l   d5,d3
                bra.s   .m\~
.q\~:           moveq   #0,d3
                tst.b   SQ_VAL(a3)
                bpl.s   .m\~
                moveq   #1,d3
.m\~:           tst.l   d4
                beq.s   .r\~
                bsr     ymxr_rem
.r\~:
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

; The writes a frame the play call runs makes through a routine (puts.S):
; the operands are on the stack above the return address, as the macros
; push them, and each register is kept. A place sets the condition codes
; from its value, as the move it replaces does.

; A place, the value plus the row the last C_ROW of the window read,
; where one is read.
ymxr_putpw:     movem.l d0/a0-a1,-(sp)          ; the operands from 16(sp)
                lea     ymxr_rw(pc),a1
                movea.l 16(sp),a0
                move.w  20(sp),d0
                tst.w   ymxr_live-ymxr_rw(a1)
                beq.s   .placed
                add.w   ymxr_drow+2-ymxr_rw(a1),d0
.placed:        move.w  d0,(a0)
                movem.l (sp)+,d0/a0-a1
                tst.w   8(sp)
                rts

ymxr_putpl:     movem.l d0/a0-a1,-(sp)          ; the operands from 16(sp)
                lea     ymxr_rw(pc),a1
                movea.l 16(sp),a0
                move.l  20(sp),d0
                tst.w   ymxr_live-ymxr_rw(a1)
                beq.s   .placed
                add.l   ymxr_drow-ymxr_rw(a1),d0
.placed:        move.l  d0,(a0)
                movem.l (sp)+,d0/a0-a1
                tst.l   8(sp)
                rts

; A control register's bits, the or in the high byte and the and in the
; low: the register read, and'ed, or'ed and written at level 7, as C_MODB.
ymxr_putmod:    movem.l d0/a0,-(sp)             ; the operands from 12(sp)
                movea.l 12(sp),a0
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                move.b  (a0),d0
                and.b   19(sp),d0
                or.b    18(sp),d0
                move.b  d0,(a0)
                move.w  (sp)+,sr
                movem.l (sp)+,d0/a0
                rts

; The row of C_ROW read now, into ymxr_drow, for the places after it in
; the window: R, the first place, the shape's word and the handler or
; vector from 4(sp) up.
ymxr_putrow:    movem.l d0/d3-d5/a1/a3,-(sp)    ; the operands from 28(sp)
                lea     ymxr_rw(pc),a1
                st      ymxr_live-ymxr_rw(a1)
                movea.l 38(sp),a3
                move.w  36(sp),d0
                move.l  32(sp),d5
                move.l  28(sp),d4
                ROWAT
                move.l  d3,ymxr_drow-ymxr_rw(a1)
                movem.l (sp)+,d0/d3-d5/a1/a3
                rts

; C_PICK's byte, of the row in ymxr_drow: the address, then the even
; row's byte and the odd row's, each the high byte of its word.
ymxr_putpick:   movem.l a0-a1,-(sp)             ; the operands from 12(sp)
                lea     ymxr_rw(pc),a1
                movea.l 12(sp),a0
                btst    #0,ymxr_drow+3-ymxr_rw(a1)
                beq.s   .even
                move.b  18(sp),(a0)
                movem.l (sp)+,a0-a1
                rts
.even:          move.b  16(sp),(a0)
                movem.l (sp)+,a0-a1
                rts

; The end of a window in a frame the play call runs: the row of its C_ROW
; dropped, so a place after it is the value. Every register kept.
ymxr_unlive:    move.l  a1,-(sp)
                lea     ymxr_live(pc),a1
                clr.w   (a1)
                movea.l (sp)+,a1
                rts

; A command of a long: its word and an effect (QKEEP, QRESTORE), appended
; at ymxr_rw, where the claim code and init have it, a6 being the
; workspace there; in a frame the play call runs the claim or the restore
; performed now, a restore at level 7, as C_KEEP and C_RESTORE.
ymxr_emitl:     movem.l a0-a1,-(sp)
                lea     ymxr_rw(pc),a1
                tst.b   ymxr_direct-ymxr_rw(a1)
                bne.s   .direct
                movea.l (a1),a0
                move.l  12(sp),(a0)+
                move.l  a0,(a1)
                movem.l (sp)+,a0-a1
                rts
.direct:        movem.l d0-d3/a3/a6,-(sp)       ; the long at 36(sp)
                movea.l ymxr_dws-ymxr_rw(a1),a6
                move.w  38(sp),d0
                add.w   d0,d0
                cmpi.w  #C_KEEP,36(sp)
                bne.s   .restore
                lea     ymxr_xkeeps(pc),a3
                move.w  (a3,d0.w),d0
                jsr     (a3,d0.w)
                bra.s   .done
.restore:       lea     ymxr_xrests(pc),a3
                move.w  (a3,d0.w),d0
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                jsr     (a3,d0.w)
                move.w  (sp)+,sr
.done:          movem.l (sp)+,d0-d3/a3/a6
                movem.l (sp)+,a0-a1
                rts

; The register block of a frame the play call runs closed, a2 past its
; last word: each word of the block at ymxr_rw written to the chip, by a
; jump into the writes (YMWRITES) 6 bytes before their end a word. The
; advance closes its block at ymxr_shut (play.S). d0, d1, a2 and a3
; clobbered.
ymxr_bclose:    movea.l ymxr_rw(pc),a3
                addq.l  #4,a3                   ; the block's first word
                move.w  a3,d0
                sub.w   a2,d0                   ; -2 a word
                move.w  d0,d1
                add.w   d0,d0
                add.w   d1,d0
                lea     YM_SELECT.w,a2
                jmp     .written(pc,d0.w)
                YMWRITES a3,a2
.written:       rts

; ------------------------------------------------------------- the ring

; The ring at init, a6 the workspace: a3 the host's ring header, or 0 for
; the workspace's ring of one frame. The ring emptied, and ymxr_rw at its
; first byte, where init appends its claims. d0 0, or -1 where the host's
; ring is under RING_LEAST bytes or over 65,536, which the word indices do
; not reach.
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
                clr.b   WS_PLAYED(a6)
                lea     ymxr_rw(pc),a1
                move.l  RG_BASE(a3),(a1)
                move.l  RG_BASE(a3),ymxr_wat-ymxr_rw(a1)
                clr.l   ymxr_lim-ymxr_rw(a1)
                clr.w   ymxr_live-ymxr_rw(a1)
                move.l  a6,ymxr_dws-ymxr_rw(a1)
                moveq   #0,d0
                rts
.bad:           moveq   #-1,d0
                rts

; The room for the next frame, a5 the ring header and a6 the write
; pointer, where a6 is past ymxr_lim: a6 where the frame goes and
; ymxr_lim the last address a frame starts at with room for it, and d0 0;
; or ymxr_lim 0 and d0 -1 where the ring has no room; the condition codes
; from d0. A frame goes at the write index where FRAME_MAX bytes and the
; two of a later C_WRAP are free up to the ring's end and the write index
; is at or past the read index; otherwise past a C_WRAP at the ring's
; first byte, where the read index is past FRAME_MAX; and behind the read
; index where more than FRAME_MAX bytes are free up to it. An empty ring
; is moved to its first byte in one write of both indices, which a play
; call reads as empty throughout. d1, d2 and a1 clobbered.
ymxr_room:      move.l  RG_READ(a5),d0          ; the read index, then the
                moveq   #0,d1                   ; write index
                move.w  d0,d1
                clr.w   d0
                swap    d0
                movea.l RG_BASE(a5),a1
                cmp.l   d0,d1
                bne.s   .held
                clr.l   RG_READ(a5)             ; empty
                moveq   #0,d0
                moveq   #0,d1
                movea.l a1,a6
.held:          bcs.s   .behind                 ; the flags of the compare
                move.l  RG_BYTES(a5),d2
                subi.l  #FRAME_MAX+2,d2         ; the last start up to the
                cmp.l   d1,d2                   ; end
                bcc.s   .room
                move.l  d0,d2                   ; the last start behind the
                subi.l  #FRAME_MAX+1,d2         ; read index, from the
                bcs.s   .full                   ; first byte
                move.w  #C_WRAP,(a6)
                movea.l a1,a6
                bra.s   .room
.behind:        move.l  d0,d2
                subi.l  #FRAME_MAX+1,d2
                bcs.s   .full
                cmp.l   d1,d2
                bcs.s   .full
.room:          add.l   a1,d2
                lea     ymxr_lim(pc),a1
                move.l  d2,(a1)
                moveq   #0,d0
                rts
.full:          lea     ymxr_lim(pc),a1
                clr.l   (a1)
                moveq   #-1,d0
                rts

; ---------------------------------------------------------- the advance

; The advance's return where it runs no frame: d0 0.
ymxr_none:      moveq   #0,d0
                rts

; The advance (BINARIES.md 2.12), a0 the workspace and d0.w the most
; frames, 0 for as many as the ring has room for: each frame of the tune
; run into the ring at a6 and the write index moved past it, until the
; ring is full, the next frame is left to the play call (WS_LEFT), or the
; tune has played its last row, which is C_ENDED in the ring. d0.l the
; frames added, the frame of C_ENDED not among them. d6, d7 and a6 kept,
; as every call of the library keeps them (YMXR.S). Where the tune has
; played its last row or the next frame is left to play, the advance
; returns at its first tests.
;
; After a frame the play call ran, WS_LEFT is 1: the advance first tests
; the next frame (ymxr_needs) with the busy byte 1, and a play call that
; runs a frame meanwhile writes 2 there and 1 to WS_LEFT, so the advance
; tests again. Where the next frame runs in the play call the advance
; returns before it sets the busy byte to -1, and it reads WS_LEFT again
; once the byte is set: a play call between the two runs that frame.
YMXR_advance:   move.b  WS_LEFT(a0),d1          ; -1 as well at the end
                bmi.s   ymxr_none
                movem.l d7/a6,-(sp)
                move.w  d0,-(sp)                ; the most frames, 0 for as
                move.w  d0,d7                   ; many as fit, d7 counting
                movea.l WS_RING(a0),a5          ; down
                tst.b   d1
                beq.s   .known
.test:          move.b  #1,RG_BUSY(a5)
                bsr     ymxr_needs
                cmpi.b  #1,RG_BUSY(a5)
                beq.s   .tested
                move.b  #1,WS_LEFT(a0)          ; a frame played meanwhile
                bra.s   .test
.tested:        clr.b   RG_BUSY(a5)
                tst.b   WS_LEFT(a0)
                bne.s   .out
.known:         st      RG_BUSY(a5)
                movea.l ymxr_wat(pc),a6
.next:          cmpa.l  ymxr_lim(pc),a6
                bls.s   .room
                bsr     ymxr_room
                bmi.s   .done
.room:          bsr     ymxr_frames             ; d7 kept (start.S)
                movea.l ymxr_dws(pc),a0
                movea.l WS_RING(a0),a5
                tst.l   d0
                bmi.s   .ended
                move.w  #C_END,(a6)+
                move.l  a6,d0                   ; the write index past the
                sub.l   RG_BASE(a5),d0          ; frame, in one word write
                move.w  d0,RG_WRITE(a5)
                tst.b   WS_MODE(a0)             ; the next frame tested
                bne.s   .needs                  ; before the count ends
                subq.w  #1,d7
                bne.s   .next                   ; WS_LEFT stays 0
                bra.s   .done
.needs:         bsr     ymxr_needs              ; Z where WS_LEFT is 0
                bne.s   .left
                subq.w  #1,d7
                bne.s   .next
                bra.s   .done
.left:          subq.w  #1,d7
                bra.s   .done
.ended:         move.w  #C_ENDED,(a6)+
                st      WS_LEFT(a0)
                move.l  a6,d0
                sub.l   RG_BASE(a5),d0
                move.w  d0,RG_WRITE(a5)
.done:          sf      RG_BUSY(a5)
                lea     ymxr_wat(pc),a1
                move.l  a6,(a1)
.out:           moveq   #0,d0                   ; the frames added
                move.w  (sp)+,d0
                sub.w   d7,d0
                movem.l (sp)+,d7/a6
                rts

; WS_LEFT for the next frame, a0 the workspace: set where the play call
; runs it, by WS_MODE: 0, none; 1, a frame with a start pending or whose
; row sets a target, a source, a control, a mapping or a cut column of an
; effect the tune runs (ymxr_probe); 2, every frame. The condition codes
; from WS_LEFT; d0, d1 and a1 clobbered.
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

; ------------------------------------------------------------- the play

; The play call of a buffered player (YMXR_play), a0 the workspace: one
; frame of the ring executed and the read index moved past it. On an empty
; ring the play call runs the next frame itself, unless an advance is
; running, which the play call leaves to finish: the chip and the timers
; are then left as they are. d0 0, or -1 where the tune has played its
; last row.
ymxr_bplay:
                .if     YMXR_PERF
                move.w  PERF_COLOUR.w,-(sp)     ; as the frame's call marks
                move.b  PERF_BEAM.w,d0          ; itself (play.S)
                move.w  #PERF_SYNC,d1
.beam:          cmp.b   PERF_BEAM.w,d0
                dbne    d1,.beam
                move.w  #PERF_FRAME,PERF_COLOUR.w
                .endif
                movea.l WS_RING(a0),a5
                moveq   #0,d1                   ; the read index
                move.w  RG_READ(a5),d1
                cmp.w   RG_WRITE(a5),d1
                beq.s   .empty
                movea.l RG_BASE(a5),a1
                adda.l  d1,a1
                lea     ymxr_xat(pc),a2
                suba.l  a4,a4
                bsr.w   ymxr_exec               ; the condition codes from d0
                bmi.s   .out                    ; C_ENDED, left in the ring
                suba.l  RG_BASE(a5),a1
                move.w  a1,RG_READ(a5)
.out:
                .if     YMXR_PERF
                move.l  d0,d2
                move.w  #PERF_BAR,PERF_COLOUR.w ; the timers' bar
                HLEA    ymxr_perf_acc,a0
                move.w  (a0),d0
                clr.w   (a0)
.bar:           dbra    d0,.bar
                move.w  (sp)+,PERF_COLOUR.w
                move.l  d2,d0
                .endif
                rts
.empty:         moveq   #0,d0
                tst.b   RG_BUSY(a5)
                bmi.s   .out
; A direct frame (ymxr_direct), whose writes are made as it runs, with its
; register block at the ring's first byte; the frame keeps d6, d7 and a6,
; as without the ring. WS_LEFT is then 1, for the advance to test the next
; frame, and a busy byte of 1 is 2. The ring is left empty; where the tune
; has played its last row, it is C_ENDED at the ring's first byte, with
; the read index at it and the write index past it in one write.
                lea     ymxr_rw(pc),a1
                move.l  RG_BASE(a5),(a1)
                st      ymxr_direct-ymxr_rw(a1)
                bsr     ymxr_frames
                lea     ymxr_rw(pc),a1
                sf      ymxr_direct-ymxr_rw(a1)
                movea.l ymxr_dws-ymxr_rw(a1),a0
                movea.l WS_RING(a0),a5
                tst.l   d0
                bmi.s   .ended
                move.b  #1,WS_LEFT(a0)
                tst.b   RG_BUSY(a5)
                beq.s   .out
                move.b  #2,RG_BUSY(a5)
                bra.s   .out
.ended:         movea.l RG_BASE(a5),a1
                move.w  #C_ENDED,(a1)
                st      WS_LEFT(a0)
                moveq   #2,d1
                move.l  d1,RG_READ(a5)
                bra.s   .out

; One frame's commands from a1, past its C_END: a0 the workspace, a2 the
; table of the commands (ymxr_xat), a5 the ring header, a4 the row the
; last C_ROW read. Each command ends with the jump to the next (NEXT).
; d0 0, or -1 at C_ENDED, with a1 at it. d0 to d5 and a3 clobbered.
                .macro  NEXT
                move.w  (a1)+,d0
                jmp     (a2,d0.w)
                .endm
ymxr_exec:      NEXT
ymxr_xat:       rts                             ; C_END, d0 0
                nop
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
                bra.w   .ended
                bra.w   .square
                bra.w   .tick
                bra.w   .one
.ended:         subq.l  #2,a1
                moveq   #-1,d0
                rts
.wrap:          movea.l RG_BASE(a5),a1
                NEXT
.stb:           movea.l (a1)+,a3
                move.b  (a1),(a3)
                addq.l  #2,a1
                NEXT
.stw:           movea.l (a1)+,a3
                move.w  (a1)+,(a3)
                NEXT
.stl:           movea.l (a1)+,a3
                move.l  (a1)+,(a3)
                NEXT
.modb:          movea.l (a1)+,a3
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                move.b  (a3),d0
                and.b   1(a1),d0
                or.b    (a1),d0
                move.b  d0,(a3)
                move.w  (sp)+,sr
                addq.l  #2,a1
                NEXT
.lock:          move.w  sr,-(sp)
                ori.w   #$0700,sr
                NEXT
.unlock:        move.w  (sp)+,sr
                suba.l  a4,a4                   ; a place after the window
                NEXT                            ; is its value
; The row the running handler is at (ROWAT).
.row:           movea.l (a1)+,a3
                move.w  (a1)+,d0
                move.l  (a1)+,d5
                move.l  (a1)+,d4
                ROWAT
                movea.l d3,a4
                NEXT
.placew:        movea.l (a1)+,a3
                move.w  (a1)+,d0
                add.w   a4,d0
                move.w  d0,(a3)
                NEXT
.placel:        movea.l (a1)+,a3
                move.l  (a1)+,d0
                add.l   a4,d0
                move.l  d0,(a3)
                NEXT
.pick:          movea.l (a1)+,a3
                move.w  a4,d0
                btst    #0,d0
                beq.s   .even
                move.b  2(a1),(a3)
                bra.s   .picked
.even:          move.b  (a1),(a3)
.picked:        addq.l  #4,a1
                NEXT
.keep:          move.w  (a1)+,d0
                add.w   d0,d0
                lea     ymxr_xkeeps(pc),a3
                move.w  (a3,d0.w),d0
                move.l  a6,-(sp)                ; the workspace, a6 kept
                movea.l a0,a6
                jsr     (a3,d0.w)
                movea.l (sp)+,a6
                NEXT
.restore:       move.w  (a1)+,d0
                add.w   d0,d0
                lea     ymxr_xrests(pc),a3
                move.w  (a3,d0.w),d0
                move.l  a6,-(sp)
                movea.l a0,a6
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                jsr     (a3,d0.w)
                move.w  (sp)+,sr
                movea.l (sp)+,a6
                NEXT
.regs:          move.w  (a1)+,d1                ; -6 a word
                lea     YM_SELECT.w,a3
                jmp     .written(pc,d1.w)
                YMWRITES a1,a3
.written:       move.w  (a1)+,d0                ; C_END, d0 0, most often
                bne.s   .more
                rts
.more:          jmp     (a2,d0.w)
; A start (C_SQUARE, C_TICK, C_ONE) behind level 7, as the window of the
; frame procedure: the handler's operands, in their order there, then the
; vector aimed at the handler.
.one:           move.w  sr,-(sp)
                ori.w   #$0700,sr
                movea.l (a1)+,a4                ; the handler
                move.w  (a1)+,d1                ; the vector
                move.b  (a1)+,ONE_SEL(a4)
                move.b  (a1)+,ONE_VAL(a4)
                bra.w   .aim
.tick:          move.w  sr,-(sp)
                ori.w   #$0700,sr
                movea.l (a1)+,a4
                move.w  (a1)+,d1
                move.b  (a1),TICK_SEL(a4)
                addq.l  #2,a1
                moveq   #0,d3                   ; the row
                move.l  (a1)+,d0                ; where, 0 for row 0
                beq.s   .row0
                movea.l d0,a3
                move.w  (a1)+,d0
                move.l  (a1)+,d5
                move.l  (a1)+,d4
                ROWAT
                bra.s   .place
.row0:          lea     10(a1),a1
.place:
                .if     YMXR_PCREL
                move.w  (a1)+,d0
                add.w   d3,d0
                move.w  d0,TICK_PTR(a4)
                move.w  (a1)+,TICK_CELL(a4)
                .else
                move.l  (a1)+,d0
                add.l   d3,d0
                move.l  d0,TICK_PTR(a4)
                move.l  (a1)+,TICK_CELL(a4)
                .endif
                move.w  (a1)+,TICK_CELL-2(a4)   ; the loop word
                bra.s   .aim
.square:        move.w  sr,-(sp)
                ori.w   #$0700,sr
                movea.l (a1)+,a4
                move.w  (a1)+,d1
                move.b  (a1)+,SQ_SEL(a4)
                move.b  (a1)+,SQ_MASK(a4)
                move.w  (a1)+,d2                ; the first row, the second
                move.l  (a1)+,d0                ; where, 0 for the first row
                beq.s   .first
                movea.l d0,a3
                move.w  (a1)+,d0
                move.l  (a1)+,d5
                moveq   #0,d4
                ROWAT
                btst    #0,d3
                beq.s   .even2
                move.b  d2,SQ_VAL(a4)
                bra.s   .aim
.first:         addq.l  #6,a1
.even2:         lsr.w   #8,d2
                move.b  d2,SQ_VAL(a4)
.aim:           movea.w d1,a3
                move.l  a4,(a3)
                move.w  (sp)+,sr
                suba.l  a4,a4
                NEXT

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
                lea     ymxr_xat(pc),a2
                suba.l  a4,a4
                movea.l a6,a0
                bsr     ymxr_exec
                movem.l (sp)+,d0-d7/a0-a6
                rts

; The ring emptied at stop, a6 the workspace, and its room read again at
; the next advance. d0 clobbered.
ymxr_unring:    move.l  WS_RING(a6),d0
                beq.s   .none
                move.l  a1,-(sp)
                movea.l d0,a1
                clr.l   RG_READ(a1)
                lea     ymxr_lim(pc),a1
                clr.l   (a1)
                movea.l (sp)+,a1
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
