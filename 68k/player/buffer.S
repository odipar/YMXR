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

; The ring's write pointer between advances and the last address a
; frame starts at with room for it (ymxr_room), 0 where the room is to be
; read again, are immediates of the advance (ymxr_wat, ymxr_lim): a play
; call only moves the read index on, which leaves the room at least as
; large. The workspace's ring header, its address fields and its base are
; immediates of the advance and the play call as well, which init writes
; (ymxr_ring); and ymxr_dpatch the branch to ymxr_dshut (play.S) that a
; frame the play call runs writes over the first long of ymxr_shut, and
; ymxr_dorig that long as init reads it, which the frame writes back.
ymxr_dpatch:    dc.l    0
ymxr_dorig:     dc.l    0

; A frame the play call runs (ymxr_bplay) is direct: a byte set while it
; runs (ymxr_direct, in tables.S), and each write is made as the frame
; reaches it (puts.S), with the workspace and the row the last C_ROW
; read, where a player without the ring makes it. The frame's register
; block goes 4 past the ring's first byte and is written to the chip as it
; closes (ymxr_bclose).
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
; columns, 6 of three, and under a cut 7 to 9 as 4 to 6. A reset reads
; the running handler here, at the shape's word less 4.
ymxr_shapes:    dc.w    ymxr_at_two-ymxr_shapes,ymxr_at_three-ymxr_shapes
                dc.w    ymxr_at_counted-ymxr_shapes
                dc.w    ymxr_at_envelope-ymxr_shapes
                dc.w    ymxr_at_countedthree-ymxr_shapes
                .if     YMXR_MAP&(1-YMXR_DEFER)
                dc.w    ymxr_at_counted-ymxr_shapes     ; a marked source
                dc.w    ymxr_at_envelope-ymxr_shapes    ; under a cut, 7 to
                dc.w    ymxr_at_countedthree-ymxr_shapes ; 9
                .endif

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

; The register block closed in the advance, as ymxr_shut closes it (play.S):
; its operand at a6 plus 2, -6 a word, and a6 past it. d0 and d1
; clobbered.
ymxr_aclose:    move.w  a6,d0
                addq.w  #4,d0
                sub.w   a2,d0
                move.w  d0,d1
                add.w   d0,d0
                add.w   d1,d0
                move.w  d0,2(a6)
                movea.l a2,a6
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
; first byte, where init appends its claims; the immediates of the
; advance and the play call written from the header, and ymxr_dpatch from
; the distance to ymxr_dshut. d0 0, or -1 where the host's ring is under
; RING_LEAST bytes or over 65,536, which the word indices do not reach. a1
; clobbered.
ymxr_ring:      move.l  a3,d0
                bne.s   .host
                lea     WS_RHEAD(a6),a3
                lea     WS_RBODY(a6),a1
                move.l  a1,RG_BASE(a3)
                move.l  #FRAME_MAX+4,RG_BYTES(a3)
.host:          move.l  RG_BYTES(a3),d0
                cmp.l   #RING_LEAST,d0
                bcs.w   .bad
                cmp.l   #$10000,d0
                bhi.w   .bad
                move.l  a3,WS_RING(a6)
                clr.l   RG_READ(a3)
                clr.b   RG_BUSY(a3)
                clr.b   WS_PLAYED(a6)
                lea     ymxr_rw(pc),a1
                move.l  RG_BASE(a3),(a1)
                clr.w   ymxr_live-ymxr_rw(a1)
                move.l  a6,ymxr_dws-ymxr_rw(a1)
                move.l  RG_BASE(a3),d0
                lea     ymxr_wat(pc),a1
                move.l  d0,(a1)
                lea     ymxr_pbase+2(pc),a1
                move.l  d0,(a1)
                addq.l  #4,(a1)                 ; past the frame's long
                lea     ymxr_obase+2(pc),a1
                move.w  d0,(a1)
                lea     ymxr_abase+2(pc),a1
                move.w  d0,(a1)
                lea     ymxr_pread+2(pc),a1
                move.w  d0,(a1)
                lea     ymxr_lim(pc),a1
                clr.l   (a1)
                lea     ymxr_alim+2(pc),a1
                clr.l   (a1)
                lea     ymxr_aws+2(pc),a1
                move.l  a6,(a1)
                lea     ymxr_phead+2(pc),a1
                move.l  a3,(a1)
                moveq   #RG_WRITE,d0
                add.l   a3,d0
                lea     ymxr_owrite+2(pc),a1
                move.l  d0,(a1)
                lea     ymxr_awrite+2(pc),a1
                move.l  d0,(a1)
                addq.l  #RG_BUSY-RG_WRITE,d0
                lea     ymxr_obusy+2(pc),a1
                move.l  d0,(a1)
                lea     ymxr_abusy+2(pc),a1
                move.l  d0,(a1)
                lea     ymxr_oidle+2(pc),a1
                move.l  d0,(a1)
                lea     ymxr_aidle+2(pc),a1
                move.l  d0,(a1)
                lea     ymxr_dshut(pc),a1       ; bra.w ymxr_dshut, at
                move.l  a1,d0                   ; ymxr_shut
                lea     ymxr_shut+2(pc),a1
                sub.l   a1,d0
                swap    d0
                move.w  #$6000,d0
                swap    d0
                lea     ymxr_dpatch(pc),a1
                move.l  d0,(a1)
                move.l  ymxr_shut(pc),4(a1)     ; ymxr_dorig
                moveq   #0,d0
                rts
.bad:           moveq   #-1,d0
                rts

; The room for the next frame, a5 the ring header and a6 the write
; pointer, where a6 is past ymxr_lim: ymxr_fat the address of the frame's
; long, a6 where its commands go, ymxr_lim the last address a frame starts
; at with room for it, and d0 0; or ymxr_lim 0 and d0 -1 where the ring
; has no room; the condition codes from d0. A frame and the long after it
; are at most FRAME_MAX bytes. A frame goes at the write index where
; FRAME_MAX bytes and the two of a later C_WRAP are free up to the ring's
; end and the write index is at or past the read index; otherwise its long
; goes at the write index, then a C_WRAP, and its commands at the ring's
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
                move.w  #C_WRAP,4(a6)           ; past the frame's long
                add.l   a1,d2
                move.l  a1,d1
                lea     ymxr_fat+2(pc),a1
                move.l  a6,(a1)
                movea.l d1,a6                   ; the commands
                bra.s   .limit
.behind:        move.l  d0,d2
                subi.l  #FRAME_MAX+1,d2
                bcs.s   .full
                cmp.l   d1,d2
                bcs.s   .full
.room:          add.l   a1,d2
                lea     ymxr_fat+2(pc),a1
                move.l  a6,(a1)                 ; the frame's long, then its
                addq.l  #4,a6                   ; commands
.limit:         lea     ymxr_lim(pc),a1
                move.l  d2,(a1)
                lea     ymxr_alim+2(pc),a1
                move.l  d2,(a1)
                moveq   #0,d0
                rts
.full:          lea     ymxr_lim(pc),a1
                clr.l   (a1)
                lea     ymxr_alim+2(pc),a1
                clr.l   (a1)
                moveq   #-1,d0
                rts

; ---------------------------------------------------------- the advance

; The advance's return where it runs no frame: d0 0.
ymxr_none:      moveq   #0,d0
                rts
; WS_LEFT not 0: -1 at the end, or 1 for the next frame tested first.
ymxr_atest:     bmi.s   ymxr_none
                move.w  d0,-(sp)
                movea.l WS_RING(a0),a5
.test:          move.b  #1,RG_BUSY(a5)
                bsr     ymxr_needs
                cmpi.b  #1,RG_BUSY(a5)
                beq.s   .tested
                move.b  #1,WS_LEFT(a0)          ; a frame played meanwhile
                bra.s   .test
.tested:        clr.b   RG_BUSY(a5)
                move.w  (sp)+,d0
                tst.b   WS_LEFT(a0)
                beq.s   ymxr_aknown
                moveq   #0,d0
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
;
; The advance of one frame and the advance of more each read immediates
; of the header's fields, the base, the workspace and the limit, which
; init writes (ymxr_ring) and ymxr_room writes the limit of; the write
; pointer is the immediate at ymxr_wat, which the advance writes as it
; returns; and ymxr_omode and ymxr_amode are by WS_MODE (ymxr_modes).
YMXR_advance:   move.b  WS_LEFT(a0),d1          ; -1 as well at the end
                bne.s   ymxr_atest
ymxr_aknown:    move.l  a6,-(sp)
                subq.w  #1,d0
                bne.s   ymxr_amany
; One frame, the most often: d7 is left as it is.
ymxr_obusy:     st      ($12345678).l           ; RG_BUSY
ymxr_owat:      movea.l #$12345678,a6           ; the write pointer
ymxr_olim:      cmpa.l  #$12345678,a6
                bhi.s   ymxr_oroom
                lea     ymxr_fat+2(pc),a1       ; the frame's long, then its
                move.l  a6,(a1)                 ; commands
                addq.l  #4,a6
ymxr_oframe:    bsr     ymxr_frames             ; the condition codes from
                bmi.s   ymxr_oended             ; d0
                move.w  #C_END,(a6)+
                move.w  a6,d0                   ; the write index past the
ymxr_obase:     sub.w   #$1234,d0               ; frame, in one word write;
ymxr_owrite:    move.w  d0,($12345678).l        ; RG_WRITE
ymxr_omode:     moveq   #1,d0                   ; the frames added
ymxr_odone:
ymxr_oidle:     sf      ($12345678).l           ; RG_BUSY
                lea     ymxr_wat(pc),a1
                move.l  a6,(a1)
                movea.l (sp)+,a6
                rts
ymxr_oroom:     movea.l ymxr_phead+2(pc),a5
                bsr     ymxr_room
                bpl.s   ymxr_oframe
                moveq   #0,d0
                bra.s   ymxr_odone
ymxr_oended:    bsr.w   ymxr_aend
                moveq   #0,d0
                bra.s   ymxr_odone
; The next frame tested, where WS_MODE is not 0.
ymxr_oneeds:    movea.l ymxr_aws+2(pc),a0
                bsr     ymxr_needs
ymxr_oone:      moveq   #1,d0
                bra.s   ymxr_odone
; More than one frame, or as many as the ring has room for: d7 counts
; them down from the most.
ymxr_amany:     move.l  d7,-(sp)
                addq.w  #1,d0
                move.w  d0,-(sp)
                move.w  d0,d7
ymxr_abusy:     st      ($12345678).l           ; RG_BUSY
                movea.l ymxr_wat(pc),a6
ymxr_anext:
ymxr_aws:       movea.l #$12345678,a0           ; the workspace
ymxr_alim:      cmpa.l  #$12345678,a6
                bhi.s   ymxr_aroom
                lea     ymxr_fat+2(pc),a1
                move.l  a6,(a1)
                addq.l  #4,a6
ymxr_aframe:    bsr     ymxr_frames
                bmi.s   ymxr_aended
                move.w  #C_END,(a6)+
                move.w  a6,d0
ymxr_abase:     sub.w   #$1234,d0
ymxr_awrite:    move.w  d0,($12345678).l
ymxr_amode:     subq.w  #1,d7
                bne.s   ymxr_anext              ; WS_LEFT stays 0
ymxr_adone:
ymxr_aidle:     sf      ($12345678).l           ; RG_BUSY
                lea     ymxr_wat(pc),a1
                move.l  a6,(a1)
                moveq   #0,d0                   ; the frames added
                move.w  (sp)+,d0
                sub.w   d7,d0
                move.l  (sp)+,d7
                movea.l (sp)+,a6
                rts
ymxr_aroom:     movea.l ymxr_phead+2(pc),a5
                bsr     ymxr_room
                bpl.s   ymxr_aframe
                bra.s   ymxr_adone
ymxr_aended:    bsr.s   ymxr_aend
                bra.s   ymxr_adone
; The next frame tested before the count ends, where WS_MODE is not 0.
ymxr_aneeds:    movea.l ymxr_aws+2(pc),a0
                bsr     ymxr_needs              ; Z where WS_LEFT is 0
                bne.s   ymxr_aleft
                subq.w  #1,d7
                bne.s   ymxr_anext
                bra.s   ymxr_adone
ymxr_aleft:     subq.w  #1,d7
                bra.s   ymxr_adone
; C_ENDED appended, its frame's long 0, and the write index moved past it.
ymxr_aend:      move.w  #C_ENDED,(a6)+
                movea.l ymxr_fat+2(pc),a1
                clr.l   (a1)
                movea.l ymxr_aws+2(pc),a0
                st      WS_LEFT(a0)
                move.w  a6,d0
                sub.w   ymxr_obase+2(pc),d0
                movea.l ymxr_owrite+2(pc),a1
                move.w  d0,(a1)
                rts
ymxr_wat        equ     ymxr_owat+2
ymxr_lim        equ     ymxr_olim+2

; WS_LEFT for the next frame, a0 the workspace: set where the play call
; runs it, by WS_MODE: 0, none; 1, in a player with the deferred start, a
; frame whose row reaches a path that writes a handler or a timer directly
; (ymxr_probe); 2, every frame. The condition codes from WS_LEFT; d0, d1
; and a1 clobbered.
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
                .if     YMXR_DEFER
                movea.l WS_STATE+IM_POINTER(a0),a1
                bsr.s   ymxr_probe
                tst.b   d1
                bmi.s   .yes
                .endif
                .if     YMXR_MAP&(1-YMXR_DEFER)
                bsr     ymxr_gres               ; a guard the play call has
                bne.s   .wait                   ; not run yet
                .endif
                moveq   #0,d0
                bra.s   .set
                .if     YMXR_MAP&(1-YMXR_DEFER)
.wait:          moveq   #1,d0
                bra.s   .set
                .endif
.yes:           st      d0
.set:           move.b  d0,WS_LEFT(a0)
                rts

                .if     YMXR_DEFER
; The columns of the row at a1 that send a frame to the play call, or'ed
; into d1, whose bit 7 is then set where the row sets one: each a read
; site init writes as it writes the frame's (play.S, ymxr_sites). A
; frame is left to play where the row sets the target, the source, the
; control, the mapping or the cut column of an effect the tune runs.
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

; WS_MODE and WS_LEFT at init, a6 the workspace: in a player with the
; deferred start, 2 for a tune that copies from frame or syncs a voice,
; and 1 for any other, some of whose paths write a handler or a timer
; directly (ymxr_probe); without it, 1 with the lookup, whose advance
; waits on a guard (tables.S, ymxr_gres), and 0 otherwise. ymxr_omode and ymxr_amode the
; instructions at ymxr_oone and ymxr_aleft where WS_MODE is 0, and short
; branches to ymxr_oneeds and ymxr_aneeds where it is not. Every register
; kept.
ymxr_modes:     movem.l d0-d1/a0-a1,-(sp)
                movea.l a6,a0
                movea.l WS_TUNE(a0),a1
                moveq   #2,d0
                .if     YMXR_DEFER
                tst.b   WS_EFFECTS(a0)          ; bit 7: copy from frame
                bmi.s   .mode
                tst.b   TF_SYNC(a1)             ; bit 7: a sync
                bmi.s   .mode
                .else
                clr.b   WS_SYNCED(a0)           ; each vector at init's handler
                .endif
                moveq   #YMXR_DEFER|YMXR_MAP,d0
.mode:          move.b  d0,WS_MODE(a0)
                .if     YMXR_MAP&(1-YMXR_DEFER)
                clr.l   WS_RUNS(a0)             ; every timer stopped
                clr.l   WS_RTGT(a0)
                clr.l   WS_GUARD(a0)
                clr.l   WS_GWAIT(a0)            ; no guard waits
                .endif
                lea     ymxr_amode(pc),a1
                move.w  ymxr_aleft(pc),(a1)
                lea     ymxr_omode(pc),a1
                move.w  ymxr_oone(pc),(a1)
                tst.b   d0
                beq.s   .count
                move.w  #$6000|((ymxr_oneeds-ymxr_omode-2)&$FF),(a1)
                lea     ymxr_amode(pc),a1
                move.w  #$6000|((ymxr_aneeds-ymxr_amode-2)&$FF),(a1)
                .if     (ymxr_aneeds-ymxr_amode-2)>127
                .error  "ymxr_aneeds is past the reach of a short branch"
                .endif
                .if     (ymxr_oneeds-ymxr_omode-2)>127
                .error  "ymxr_oneeds is past the reach of a short branch"
                .endif
.count:
                bsr.w   ymxr_needs
                movem.l (sp)+,d0-d1/a0-a1
                rts

; ------------------------------------------------------------- the play

; The jump to the next command (ymxr_exec).
                .macro  NEXT
                move.w  (a1)+,d0
                jmp     (a2,d0.w)
                .endm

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
ymxr_phead      equ     *
                movea.l #$12345678,a5           ; the ring header
                moveq   #0,d1                   ; the read index
                move.w  RG_READ(a5),d1
                cmp.w   RG_WRITE(a5),d1
                beq.s   .empty
ymxr_pbase      equ     *
                movea.l #$12345678,a1           ; RG_BASE, and 4: the long
                adda.l  d1,a1
                lea     ymxr_xat(pc),a2
                suba.l  a4,a4
                .if     YMXR_PERF
                pea     .out(pc)                ; the return of C_END and
                .endif                          ; C_ENDED
                NEXT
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
                bmi.w   .out
; A direct frame (ymxr_direct), whose writes are made as it runs, with its
; long at the ring's first byte and its register block past it, a6 while
; the frame runs, and
; ymxr_dpatch over the first long of ymxr_shut, which writes the block to
; the chip as it closes; the frame keeps d6, d7 and a6, as without the
; ring. WS_LEFT is then 1, for the advance to test the next frame, and a
; busy byte of 1 is 2. The ring is left empty; where the tune has played
; its last row, it is a long of 0 and C_ENDED at the ring's first byte,
; with the read index at the long and the write index past C_ENDED in one
; write.
                move.l  a6,-(sp)
                movea.l RG_BASE(a5),a6
                lea     ymxr_fat+2(pc),a1
                move.l  a6,(a1)                 ; the frame's long, then its
                addq.l  #4,a6                   ; block
                lea     ymxr_rw(pc),a1
                move.l  a6,(a1)
                st      ymxr_direct-ymxr_rw(a1)
                lea     ymxr_shut(pc),a1
                move.l  ymxr_dpatch(pc),(a1)
                .if     YMXR_MAP&(1-YMXR_DEFER)
                bsr     ymxr_gres               ; the ring's guards, all run
                .endif
                bsr     ymxr_frames
                lea     ymxr_shut(pc),a1
                move.l  ymxr_dorig(pc),(a1)
                movea.l (sp)+,a6
                lea     ymxr_rw(pc),a1
                sf      ymxr_direct-ymxr_rw(a1)
                movea.l ymxr_dws-ymxr_rw(a1),a0
                movea.l WS_RING(a0),a5
                tst.l   d0
                bmi.s   .ended
                move.b  #1,WS_LEFT(a0)
                tst.b   RG_BUSY(a5)
                beq.w   .out
                move.b  #2,RG_BUSY(a5)
                bra.w   .out
.ended:         movea.l RG_BASE(a5),a1
                clr.l   (a1)+                   ; the frame's long
                move.w  #C_ENDED,(a1)
                st      WS_LEFT(a0)
                moveq   #6,d1
                move.l  d1,RG_READ(a5)
                bra.w   .out

; One frame's commands from a1, past its C_END: a0 the workspace, a2 the
; table of the commands (ymxr_xat), a5 the ring header, a4 the row the
; last C_ROW read. Each command ends with the jump to the next (NEXT).
; C_END writes the read index past it and returns with d0 0; C_ENDED
; returns with d0 -1 and a1 at it. d0 to d5 and a3 clobbered.
ymxr_exec:      NEXT
ymxr_xat:       bra.w   ymxr_bend               ; C_END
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
                .if     YMXR_MAP&(1-YMXR_DEFER)
                bra.w   .fill
                bra.w   .crow
                bra.w   .copyb
                bra.w   .move
                bra.w   .ifrun
                bra.w   .saveb
                bra.w   .fvs
                .else
                .rept   7
                bra.w   ymxr_bend
                .endr
                .endif
                bra.w   .movb
                bra.w   .movl
                bra.w   .movw
                .if     YMXR_DEFER
                .rept   5
                bra.w   ymxr_bend
                .endr
                .else
                bra.w   ymxr_xsfirst
                .if     YMXR_MAP
                bra.w   ymxr_xsfirstc
                .else
                bra.w   ymxr_bend
                .endif
                bra.w   ymxr_xsync
                bra.w   ymxr_xssel
                bra.w   ymxr_xssync
                .endif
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
; A byte and a long from one address to another (C_MOVB, C_MOVL).
.movb:          movea.l (a1)+,a3
                move.b  (a3),d1
                movea.l (a1)+,a3
                move.b  d1,(a3)
                NEXT
.movl:          movea.l (a1)+,a3
                move.l  (a3),d1
                movea.l (a1)+,a3
                move.l  d1,(a3)
                NEXT
; A word from one address, plus a word, to another (C_MOVW).
.movw:          movea.l (a1)+,a3
                move.w  (a3),d1
                movea.l (a1)+,a3
                add.w   (a1)+,d1
                move.w  d1,(a3)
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
                .if     YMXR_MAP&(1-YMXR_DEFER)
; The row under a cut (C_CROW): the row ROWAT reads, and row F where it is
; outside the cut F to L.
.crow:          movea.l (a1)+,a3
                move.w  (a1)+,d0
                move.l  (a1)+,d5
                move.l  (a1)+,d4
                ROWAT
                cmp.l   (a1)+,d3                ; F
                bcs.s   .cf
                cmp.l   (a1),d3                 ; L
                bls.s   .cin
.cf:            move.l  -4(a1),d3
.cin:           addq.l  #4,a1
                movea.l d3,a4
                NEXT
; The frame values of a frame (C_FVS): each value at its offset into
; ymxr_fv (copy.S).
.fvs:           move.w  (a1)+,d1
                HLEA    ymxr_fv,a3
                moveq   #0,d0
.fvl:           move.b  (a1)+,d0
                move.b  (a1)+,(a3,d0.w)
                dbra    d1,.fvl
                NEXT
; A register of the running handler (C_COPYB): the byte at the offset into
; the handler the vector names, to the address.
.copyb:         movea.w (a1)+,a3
                movea.l (a3),a3
                adda.w  (a1)+,a3
                move.b  (a3),d0
                movea.l (a1)+,a3
                move.b  d0,(a3)
                NEXT
                .endif
                .if     YMXR_MAP&(1-YMXR_DEFER)
; A running source moved to another handler (C_MOVE): the vector, the
; handler, and the descriptors of the running handler's kind and of the
; handler's, ymxr_move's operands, the running handler the one the
; vector names at play.
.move:          movem.l d7/a1-a2/a4-a6,-(sp)
                movea.w (a1)+,a6                ; the vector
                movea.l (a1)+,a4                ; the handler
                movea.l (a1)+,a2                ; the running kind
                movea.l (a1),a1                 ; and the handler's
                movea.l (a6),a5                 ; the running handler
                bsr     ymxr_move
                movem.l (sp)+,d7/a1-a2/a4-a6
                lea     14(a1),a1
                NEXT
; A guard (C_IFRUN): the commands of its span run where the timer counts
; at the select bits of its control register, read now or before the
; row's reset (C_SAVEB), and are skipped where it has stopped.
.ifrun:         movea.w (a1)+,a3                ; the control register
                move.b  1(a1),d1                ; the effect, bits 6 and 7
                bmi.s   .iflater
                move.b  (a3),d0
                btst    #6,d1
                beq.s   .ifat
                move.b  ymxr_ran(pc),d0         ; before the row's reset
.ifat:          and.w   #3,d1
                bset    d1,WS_GDONE(a0)
                and.b   (a1),d0
                addq.l  #2,a1
                bne.s   .ifruns
                bset    d1,WS_GSKIP(a0)         ; stopped: past the span
.ifpast:        adda.w  (a1),a1
                addq.l  #2,a1
                NEXT
.ifruns:        bclr    d1,WS_GSKIP(a0)
                addq.l  #2,a1
                NEXT
; A later guard of the frame (bit 7) skips as the effect's first did, or
; where bit 5 is set, where the first ran.
.iflater:       addq.l  #2,a1
                move.b  d1,d0
                and.w   #3,d1
                btst    d1,WS_GSKIP(a0)
                beq.s   .ifran
                btst    #5,d0
                beq.s   .ifpast                 ; skipped
                addq.l  #2,a1
                NEXT
.ifran:         btst    #5,d0
                bne.s   .ifpast
                addq.l  #2,a1
                NEXT
; The control register before a row's reset (C_SAVEB), which a guard of
; the row reads.
.saveb:         movea.w (a1)+,a3
                move.b  (a3),d0
                lea     ymxr_ran(pc),a3
                move.b  d0,(a3)
                NEXT
                .endif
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
                .if     YMXR_MAP&(1-YMXR_DEFER)
; A fallback page filled through a transformation (C_FILL), with
; interrupts on: the page, the transformation and the fill kind
; (lookup_pages.S, ymxr_lfill).
.fill:          movea.l (a1)+,a4
                moveq   #0,d0
                move.b  (a1)+,d0
                move.b  (a1)+,d5
                movem.l a1-a2,-(sp)
                bsr     ymxr_tab
                bsr     ymxr_fill
                movem.l (sp)+,a1-a2
                suba.l  a4,a4
                NEXT
                .endif
; The register block (C_REGS), and the exit at C_END, which follows it
; in most frames.
.more:          jmp     (a2,d0.w)
.regs:          move.w  (a1)+,d1                ; -6 a word
                lea     YM_SELECT.w,a3
                jmp     .written(pc,d1.w)
                YMWRITES a1,a3
.written:       move.w  (a1)+,d0                ; C_END, most often
                bne.s   .more
ymxr_bend:                                      ; C_END
ymxr_pread:     suba.w  #$1234,a1               ; RG_BASE's low word
                move.w  a1,RG_READ(a5)
                moveq   #0,d0
                rts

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
                clr.l   RG_READ(a5)             ; as C_END moved it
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
                lea     ymxr_alim+2(pc),a1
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
