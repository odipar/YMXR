; YMXR_sndh.S - the player as an SNDH file (doc/BINARIES.md). The tools append
; the bound tunes, and write the offsets of the table of subtunes, of the
; workspace and, with the lookup, of the page area into the descriptor. Init
; passes that area to the player.
;
; The entries, which keep every register:
;
;   +0   init  d0.w is the subtune, from 1. Any other number selects 1
;   +4   exit
;   +8   play  one row of the tune
;
; With callbacks (YMXR_CALLBACKS=1), init installs them if d1.l and d2.l are
; both 'YMXR'. a0, a1, a2 and a3 are then the addresses for Timers A, B, C and
; D. For each timer with an effect in the bound tune, init replaces the rte of
; its handlers by a jmp to that address. A callback ends in rte. If an address
; is negative, the handlers of that timer end in rte. An init without 'YMXR'
; writes every rte back.
;
; With the ring (YMXR_BUFFERED=1, BINARIES.md 2.12) and both 'YMXR', a4 is the
; header of the ring. It has 24 bytes, with the length of a frame of the host
; at 16 and 20, and G at 22. Init then returns the address of advance in a0. A
; host calls advance with the highest number of frames in d0.w, or 0 for as
; many as fit in the ring. It appends each frame for which the ring has room,
; and returns their number in d0.l. Every other register is kept. An interrupt
; must not call init or exit while advance is busy (BINARIES.md 2.12). Without
; 'YMXR' the ring has two slots in the workspace.
;
; Init saves the vectors, the control and the interrupt bits of the timers,
; and the vector at $60. Exit restores that vector and the implicit timers
; that this tune claimed. The host can use any timer that the tune does not
; use. The player saves an explicit timer when it claims it, and restores it
; at stop (SPEC.md 3.6), before exit restores the vector at $60.
;
; Timers C and D get their counts back too. Under TOS those are the 200 Hz
; clock and the speed of the serial port. A read of a data register returns
; the current count and not the value that is loaded for the next period. For
; Timer D, init reads the register many times, and the largest value is the
; count. Timer C gets the count 192, if its prescaler is that of the 200 Hz
; clock. A host that has another count in Timer C, or uses Timer A or B,
; restores that count itself.
;
; The player writes only registers 0 to 13 of the YM2149, and bits 6 and 7 of
; register 7 are always 1. The ports of the chip, with the lines of the floppy
; drives, the serial port and the printer, stay as they are. In the MFP it
; writes the registers and the bits of its timers, and with the lean tick the
; vector register.
;
; The descriptor, with offsets from the first byte of the core:
;
;   +12  'YMXS'
;   +16  the version of the descriptor, 1
;   +18  the highest version of a bound tune: 9, or 11 with the lookup
;   +20  the fixed bytes of the workspace, before the state of DTX: YMXR_FIXED
;   +22  flags, a word:
;          bit 0  the raster monitor, YMXR_PERF=1
;          bit 1  the lean tick, YMXR_NEST=0 and YMXR_AEOI=1
;          bit 2  rows read relative to the program counter, YMXR_PCREL=1
;          bit 3  deferred starts, YMXR_DEFER=1. Bit 4 of the effects byte
;                 needs it
;          bit 4  the lookup, YMXR_MAP=1. Bits 5, 6 and 7 of the effects byte
;                 need it
;          bit 5  0. In release 0.26.0 it was lazy claims, YMXR_LAZY=1
;          bit 6  callbacks, YMXR_CALLBACKS=1
;          bit 7  the ring, YMXR_BUFFERED=1
;   +24  the offset of the state byte. Its bit 0 is set while a tune plays,
;        and bit 1 after a tune has ended
;   +26  the offset from which the reach of a source is measured: the first
;        handler with the lookup or the ring, and otherwise 0
;   +28  the offset of the table of subtunes, which the tools write: a word
;        with their number, and a long for each
;   +32  the offset of the workspace, which the tools write
;   +36  with the lookup, the offset of the page area, which the tools
;        write, or 0 if the file does not have one
;   then with the ring, the size of a slot in bytes, FRAME_MAX, a word
;
; With the lean tick, the MFP handlers of the host must not be interrupted by
; another one, and the player sets the vector register. With reads relative to
; the program counter, every source has to be within reach of a signed word
; from the offset at +26. Init rounds the address of the workspace up to a
; multiple of four. The tools reserve two bytes more, for an SNDH file that is
; loaded at an even address.

; The switches that this file itself needs, before it includes the player
; below.
                .if     ^^defined YMXR_NEST
                .else
YMXR_NEST       equ     1
                .endif
                .if     ^^defined YMXR_MAP
                .else
YMXR_MAP        equ     0
                .endif
                .if     ^^defined YMXR_CALLBACKS
                .else
YMXR_CALLBACKS  equ     0
                .endif
                .if     ^^defined YMXR_BUFFERED
                .else
YMXR_BUFFERED   equ     0
                .endif
                .if     ^^defined YMXR_DEFER
                .else
YMXR_DEFER      equ     0
                .endif
; The pieces for the short loops, in every core that can have them
; (switches.S).
                .if     ^^defined YMXR_LOOPS
                .else
                .if     YMXR_BUFFERED|YMXR_DEFER
YMXR_LOOPS      equ     0
                .else
YMXR_LOOPS      equ     2
                .endif
                .endif

; The macros for the pieces, for the code here that comes before the player:
; for each effect the claim of its timer and its restore (doc/LINKER.md).
                .include "player/pieces.S"

sndh_core:
                bra.w   sndh_init
                bra.w   sndh_exit
                bra.w   sndh_play
                dc.b    'YMXS'
                dc.w    1
                dc.w    YMXR_VERSION
                dc.w    YMXR_FIXED
                dc.w    YMXR_PERF|(YMXR_AEOI<<1)|(YMXR_PCREL<<2)|(YMXR_DEFER<<3)|(YMXR_MAP<<4)|(YMXR_CALLBACKS<<6)|(YMXR_BUFFERED<<7)
                                        ; the flags, in the order of their
                                        ; bits
                dc.w    sndh_state-sndh_core
                dc.w    (ymxr_handlers-sndh_core)*(YMXR_MAP|YMXR_BUFFERED)
                                        ; from where the reach is measured
sndh_table:     dc.l    0
sndh_work:      dc.l    0
                .if     YMXR_MAP
sndh_pages:     dc.l    0               ; the page area (BINARIES.md 3.1)
                .endif
                .if     YMXR_BUFFERED
                dc.w    FRAME_MAX       ; a slot of the ring, in bytes
                .endif

; The saved state of the timers, in the order A, B, C, D.
SAV_VEC         equ     0               ; four vectors
SAV_CTRL        equ     16              ; TACR, TBCR, TCDCR
SAV_IER         equ     19              ; IERA, IERB
SAV_IMR         equ     21              ; IMRA, IMRB
SAV_COUNT       equ     23              ; the count of Timer D
SAV_SPUR        equ     24              ; the vector at $60
SAV_SIZE        equ     28
; The 200 Hz clock of TOS: the prescaler of Timer C in TCDCR, 64, and its
; count.
CLOCK_CTRL      equ     $50
CLOCK_COUNT     equ     192

; PUTBACK: restores timer \i, if its bit in d2 is set: its vector, its bits in
; the control register, and its enable and mask bits. \keep has the bits of
; the other timer in the control register, \slot is the index in the saved
; control bytes, and \ier is the enable register, IERA or IERB, whose saved
; byte is at \kept. The mask register is 12 bytes after \ier, and its saved
; byte 2 after \kept. The pending register is 4 bytes after \ier. A bclr on it
; can lose an interrupt (SPEC.md 2.3.2).
                .macro  PUTBACK i,vector,ctrl,keep,slot,ier,bit,kept
                btst    #\i,d2
                beq.s   .no\~
                move.l  SAV_VEC+\i*4(a5),\vector.w
                move.b  \ctrl.w,d0
                and.b   #\keep,d0
                move.b  SAV_CTRL+\slot(a5),d1
                and.b   #$FF-\keep,d1
                or.b    d1,d0
                move.b  d0,\ctrl.w
                move.b  #255-(1<<\bit),(\ier+4).w
                btst    #\bit,\kept(a5)
                beq.s   .ier\~
                bset    #\bit,\ier.w
.ier\~:         btst    #\bit,\kept+2(a5)
                beq.s   .no\~
                bset    #\bit,(\ier+12).w
.no\~:
                .endm

; ONCLOCK: branches to \other if the saved prescaler of Timer C is not that of
; the 200 Hz clock. a5 is sndh_saved. d0 is clobbered.
                .macro  ONCLOCK other
                moveq   #$70,d0
                and.b   SAV_CTRL+2(a5),d0
                cmp.b   #CLOCK_CTRL,d0
                bne.s   \other
                .endm

; 'YMXR'. Init only reads the callbacks if d1.l and d2.l have this value.
MAGIC_YMXR      equ     $594D5852

; JUMP: stores the callback for effect \i, if the bound tune uses it. The
; address is that of the register at offset \slot in the registers that init
; saved.
                .macro  JUMP    i,slot
                btst    #\i,d6
                beq.s   .no\~
                move.l  \slot(sp),\i*4(a3)
.no\~:
                .endm

; CLAIMS: sets the bit of timer \t, if the bound tune uses effect \i.
                .macro  CLAIMS  i,t
                btst    #\i,d6
                beq.s   .no\~
                bset    #\t,d2
.no\~:
                .endm

; Exit, play and the state come first, and init and stop last. The claim and
; the restore of each effect are pieces of init and stop that a link can leave
; out. In this order, the branches of the entries and the offset of the state
; in the descriptor do not have to cross such a piece (doc/LINKER.md).

; ------------------------------------------------------------------ exit

sndh_exit:
                movem.l d0-d7/a0-a6,-(sp)
                lea     sndh_state(pc),a6
                btst    #0,(a6)
                beq.s   .done
                bsr     sndh_stop
.done:          movem.l (sp)+,d0-d7/a0-a6
                rts

; sndh_workspace: returns the address of the workspace in a1. That is the core
; plus the offset that the tools have written, rounded up to a long. d0 is
; clobbered.
sndh_workspace:
                lea     sndh_core(pc),a1
                adda.l  sndh_work(pc),a1
                move.l  a1,d0
                addq.l  #3,d0
                and.b   #$FC,d0
                movea.l d0,a1
                rts

; ------------------------------------------------------------------ play

; While no tune plays, the first word of play is an rts, and play returns at
; once. Init writes four things here, so that a call does not have to look
; them up: the first word of the movem, the address of the workspace, the
; byte for ISRB (see below), and the routine for a row. That is ymxr_row of
; the player, or sndh_once for a tune that plays once.
;
; Play saves the registers that the player clobbers. With the ring the player
; keeps a6 as well.
;
; A host can call play from its handler of Timer C. In software end of
; interrupt mode, the in-service bit of Timer C then stays set until that
; handler ends. Timer D has a lower priority, so it would have to wait until
; then. Play therefore clears the bit first, and Timer D also ticks during the
; row. $DF clears bit 5 of ISRB. A 1 that is written to an in-service bit does
; not change it. If the host clears the bit again after play, that has no
; effect.
;
; If the tune uses Timer C, the host calls play from another handler. One of
; Timer A or B can have interrupted a tick of Timer C, and that tick still
; needs its bit. In such a tune init writes $FF here, which leaves every bit.
PLAY_ON         equ     $48E7                   ; movem.l registers,-(sp)
PLAY_OFF        equ     $4E75                   ; rts
sndh_play:      dc.w    PLAY_OFF
                .if     YMXR_BUFFERED
                dc.w    $FCFC                   ; d0-d5/a0-a5
                .else
                dc.w    $FCFE                   ; d0-d5/a0-a6
                .endif
sndh_pwork:     lea     ($12345678).l,a0        ; the workspace
                move.b  #$DF,$FFFFFA11.w
sndh_prow:      jsr     ($12345678).l           ; ymxr_row, or sndh_once
                .if     YMXR_BUFFERED
                movem.l (sp)+,d0-d5/a0-a5
                .else
                movem.l (sp)+,d0-d5/a0-a6
                .endif
                rts

; A row of a tune that plays once. After the last row, each call sets bit 1 of
; the state, and leaves the chip and the MFP as they are.
sndh_once:
                .if     YMXR_BUFFERED
                bsr     YMXR_play
                tst.l   d0                      ; -1 after the last row
                bpl.s   .played
                .else
                tst.l   WS_ROWS(a0)             ; 0 after the last row
                bne     ymxr_row
                .endif
                lea     sndh_state(pc),a0
                bset    #1,(a0)
.played:        rts

                .if     YMXR_BUFFERED
; sndh_advance: advance, for the main loop of the host. d0.w is the highest
; number of frames, or 0 for as many as fit. While the tune plays, it appends
; each frame for which the ring has room, and returns their number in d0.l.
; Every other register is kept.
;
; A host calls this in every pass of its loop, and in nearly every pass the
; ring is full. The test for that therefore comes before the registers are
; saved. A tick has to wait for the end of the current instruction. The test
; only saves two registers, and its instructions are at most 16 cycles, but
; saving fourteen registers is 120 cycles and restoring them 124. Busy is -1
; from this test through the last frame (BINARIES.md 2.12).
;
; A stop between the active test and the write of busy clears sndh_pending.
; Check it after the write, when an interrupt can no longer change the tune.
; The old header remains reserved until this call returns.
; While busy is set, play cannot call advance on an empty ring. Skip
; the three clears of busy in the player for the duration of this batch.
; Restore each sf before play can prepare a frame again.
                .macro  BUSYEND word
                move.w  #\word,d1
                lea     ymxr_bsy3(pc),a0
                move.w  d1,(a0)
                move.w  d1,ymxr_bsy4-ymxr_bsy3(a0)
                move.w  d1,ymxr_bsy2-ymxr_bsy3(a0)
                .endm
sndh_advance:
                move.l  a0,-(sp)
                move.l  d1,-(sp)
                lea     sndh_state(pc),a0
                st      sndh_pending-sndh_state(a0)
                btst    #0,(a0)
                beq.s   .none
                movea.l ymxr_bri1+2(pc),a0      ; the header's read index
sndh_mark       equ     *
                st      4(a0)                   ; busy, at 12 of the header
                move.b  sndh_pending(pc),d1
                beq.s   .clear
                move.w  2(a0),d1                ; the write index
                movea.l ymxr_bfr1+2(pc),a0      ; the ring's first byte
                move.w  BS_NEXT(a0,d1.w),d1     ; the slot after the write
                movea.l ymxr_bri1+2(pc),a0      ; index's, which is the read
                cmp.w   (a0),d1                 ; index's where the ring is
                bne.s   .room                   ; full
.clear:         sf      4(a0)                   ; busy
.none:          move.l  (sp)+,d1
                movea.l (sp)+,a0
                moveq   #0,d0
                rts
.room:          move.l  (sp)+,d1
                movea.l (sp)+,a0
                movem.l d1-d7/a0-a6,-(sp)
                moveq   #0,d7
                move.w  d0,d7                   ; 0 counts down from 2^32
                moveq   #0,d6
                BUSYEND $6004                   ; bra.s over sf
.frame:         movea.l sndh_pwork+2(pc),a0     ; the workspace
                bsr     ymxr_bwi1               ; one frame with busy set
                add.l   d0,d6
                tst.l   d0
                beq.s   .done
                subq.l  #1,d7
                bne.s   .frame
.done:          BUSYEND $51F9                   ; sf absolute long
                movea.l ymxr_bri1+2(pc),a0
                sf      4(a0)
                move.l  d6,d0
                movem.l (sp)+,d1-d7/a0-a6
                rts
                .endif

; Exception 24, while a tune plays. The MFP did not have a vector at the
; acknowledge, because the player had already dropped the tick.
sndh_spurious:  rte

sndh_state:     dc.b    0
sndh_claims:    dc.b    0
                .if     YMXR_BUFFERED
sndh_pending:   dc.b    0
                .endif
                .even
sndh_saved:     dcb.b   SAV_SIZE,0

; ------------------------------------------------------------------ init

sndh_init:
                movem.l d0-d7/a0-a6,-(sp)
                move.w  d0,d7                   ; the subtune, kept through the stop
                lea     sndh_state(pc),a6
                btst    #0,(a6)
                beq.s   .fresh
                bsr     sndh_stop               ; an init without an exit
.fresh:
; Installs a handler for the vector at $60, the spurious interrupt of the
; 68000, before the player claims a timer.
;
; The 68000 acknowledges an interrupt one or more instructions after the MFP
; requests it. If the player clears the pending or the enable bit in between,
; the MFP does not have a vector to put on the bus. The 68000 then runs
; exception 24 instead of the handler of the timer. The handler above only
; returns, because the tick was the one that the player dropped. A higher
; interrupt level around the write would not help, since an acknowledge that
; has begun is always completed. Exit restores the vector of the host.
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                lea     sndh_saved(pc),a5
                move.l  $134.w,SAV_VEC(a5)
                move.l  $120.w,SAV_VEC+4(a5)
                move.l  $114.w,SAV_VEC+8(a5)
                move.l  $110.w,SAV_VEC+12(a5)
                move.b  $FFFFFA19.w,SAV_CTRL(a5)
                move.b  $FFFFFA1B.w,SAV_CTRL+1(a5)
                move.b  $FFFFFA1D.w,SAV_CTRL+2(a5)
                move.b  $FFFFFA07.w,SAV_IER(a5)
                move.b  $FFFFFA09.w,SAV_IER+1(a5)
                move.b  $FFFFFA13.w,SAV_IMR(a5)
                move.b  $FFFFFA15.w,SAV_IMR+1(a5)
                move.l  $60.w,SAV_SPUR(a5)
                lea     sndh_spurious(pc),a1
                move.l  a1,$60.w
                move.w  (sp)+,sr

; The bound tune of the subtune, and the workspace.
                lea     sndh_core(pc),a0
                movea.l a0,a1
                adda.l  sndh_table(pc),a1
                subq.w  #1,d7
                cmp.w   (a1)+,d7
                bcs.s   .known
                moveq   #0,d7
.known:         add.w   d7,d7
                add.w   d7,d7
                adda.l  0(a1,d7.w),a0
                bsr     sndh_workspace
                moveq   #0,d6
                move.b  TF_EFFECTS(a0),d6       ; kept through the call

; The count of Timer D, if the tune uses effect 1. The register returns the
; count down, so its largest value is the count. It is the largest one if 32
; times as many reads do not return a larger one. That is long enough for each
; prescaler, and for each speed of the serial port the reads do not keep in
; step with the timer. At 9,600 baud the count is 2, and this is about 2,200
; cycles. In the comparison a value is one less, so that 0, for 256, is the
; largest. If the timer is stopped, one read returns the count.
                PIECE   effect1_10
                btst    #1,d6
                beq.s   .counted_d
                lea     $FFFFFA25.w,a2
                move.b  (a2),d1
                moveq   #7,d0
                and.b   SAV_CTRL+2(a5),d0
                beq.s   .count_d
                moveq   #0,d2
.larger:        move.b  d2,d1
                moveq   #0,d0
                move.b  d1,d0
                addq.w  #1,d0
                lsl.w   #5,d0
.again:         move.b  (a2),d2
                subq.b  #1,d2
                cmp.b   d2,d1
                dbcs    d0,.again
                bcs.s   .larger
                addq.b  #1,d1
.count_d:       move.b  d1,SAV_COUNT(a5)
.counted_d:
                ENDPIECE effect1_10

; The callbacks, a long for each effect (tables.S, ymxr_jumps), which the init
; of the player writes at the end of each handler. If d1.l and d2.l were both
; MAGIC_YMXR, a0 to a3 were the addresses for Timers A to D, and each effect
; of the bound tune gets that of its timer. Every other entry is -1, for an
; rte. An init without 'YMXR' therefore also writes the rte back over an
; earlier jmp.
                .if     YMXR_CALLBACKS
                PIECE   effects_11
                .if     YMXR_BUFFERED
                lea     YMXR_init(pc),a3        ; in two steps: ymxr_jumps is
                lea     ymxr_jumps-YMXR_init(a3),a3 ; past 32,767 bytes from
                .else                           ; here, which rmac wraps
                lea     ymxr_jumps(pc),a3
                .endif
                moveq   #-1,d0
                move.l  d0,(a3)
                move.l  d0,4(a3)
                move.l  d0,8(a3)
                move.l  d0,12(a3)
                cmpi.l  #MAGIC_YMXR,4(sp)       ; d1
                bne.s   .plain
                cmpi.l  #MAGIC_YMXR,8(sp)       ; d2
                bne.s   .plain
                JUMP    0,32                    ; effect 0, Timer A, a0
                JUMP    1,44                    ; effect 1, Timer D, a3
                JUMP    2,36                    ; effect 2, Timer B, a1
                JUMP    3,40                    ; effect 3, Timer C, a2
.plain:
                ENDPIECE effects_11
                .endif
                .if     YMXR_MAP
                suba.l  a2,a2                   ; the page area, or 0 where
                move.l  sndh_pages(pc),d0       ; the tool reserved none
                beq.s   .area
                lea     sndh_core(pc),a2
                adda.l  d0,a2
.area:
                .endif
                .if     YMXR_BUFFERED
; The header of the ring. It is a4, if d1.l and d2.l were both MAGIC_YMXR.
; Otherwise it is 0, for the ring of two slots in the workspace.
                suba.l  a3,a3
                cmpi.l  #MAGIC_YMXR,4(sp)       ; d1
                bne.s   .ring
                cmpi.l  #MAGIC_YMXR,8(sp)       ; d2
                bne.s   .ring
                movea.l 48(sp),a3               ; a4
.ring:
                .endif
                bsr     YMXR_init
                tst.l   d0
                bpl.s   .playing
                lea     sndh_saved(pc),a5       ; no tune: the host's $60
                move.l  SAV_SPUR(a5),$60.w      ; back
                bra.w   .done

; The implicit timers that the player has claimed. Effects 0 to 3 use Timers
; A, D, B and C. The player restores each explicit timer itself (SPEC.md 4.7).
; The instructions that leave these out are a piece of the claims block.
.playing:       bsr     sndh_workspace
                .if     YMXR_NEST
                moveq   #-33,d3                 ; $DF, for the write in play
                btst    #3,d6
                beq.s   .clears
                moveq   #-1,d3                  ; the tune uses Timer C
.clears:
                .endif
                PIECE   claims_8
                move.b  WS_CLAIM+CL_EXPLICIT(a1),d0
                not.b   d0
                and.b   d0,d6
; The counts of Timers C and D for the restores of the player, each a word of 1
; to 256 (BINARIES.md 5.2). An implicit timer does not use its word.
                lea     sndh_saved(pc),a5
                ONCLOCK .count_d2
                move.w  #CLOCK_COUNT,3*CL_STRIDE+WS_CLAIM+CL_COUNT(a1)
.count_d2:      moveq   #0,d0
                move.b  SAV_COUNT(a5),d0
                subq.b  #1,d0
                addq.w  #1,d0
                move.w  d0,1*CL_STRIDE+WS_CLAIM+CL_COUNT(a1)
                ENDPIECE claims_8
                moveq   #0,d2
                PIECE   effect0_6
                CLAIMS  0,0
                ENDPIECE effect0_6
                PIECE   effect1_6
                CLAIMS  1,3
                ENDPIECE effect1_6
                PIECE   effect2_6
                CLAIMS  2,1
                ENDPIECE effect2_6
                PIECE   effect3_6
                CLAIMS  3,2
                ENDPIECE effect3_6
                move.b  d2,sndh_claims-sndh_state(a6)
; The play call: the workspace, the routine for a row, and last the movem over
; the rts.
                lea     sndh_play(pc),a2
                move.l  a1,sndh_pwork+2-sndh_play(a2)
                .if     YMXR_NEST
                move.b  d3,sndh_pwork+9-sndh_play(a2)
                .endif
                lea     ymxr_row(pc),a3
                move.l  WS_RR(a1),d0
                cmp.l   WS_R(a1),d0             ; RR is R where a tune plays
                bne.s   .repeats                ; once
                lea     sndh_once(pc),a3
.repeats:       move.l  a3,sndh_prow+2-sndh_play(a2)
                move.b  #1,(a6)
                move.w  #PLAY_ON,(a2)
                .if     YMXR_BUFFERED
                cmpi.l  #MAGIC_YMXR,4(sp)       ; the advance's address in a0
                bne.s   .done                   ; where the call passed the
                cmpi.l  #MAGIC_YMXR,8(sp)       ; magic
                bne.s   .done
                lea     sndh_advance(pc),a1
                move.l  a1,32(sp)
                .endif
.done:          movem.l (sp)+,d0-d7/a0-a6
                rts

; ------------------------------------------------------------------ stop

; sndh_stop: stops the player, and restores the timers that it had claimed. a6
; is the state byte.
sndh_stop:
                lea     sndh_play(pc),a0
                move.w  #PLAY_OFF,(a0)
                clr.b   (a6)
                .if     YMXR_BUFFERED
                clr.b   sndh_pending-sndh_state(a6)
                .endif
                movea.l sndh_pwork+2(pc),a0     ; the workspace
                bsr     YMXR_stop
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                moveq   #0,d2
                move.b  sndh_claims-sndh_state(a6),d2
                lea     sndh_saved(pc),a5
                move.l  SAV_SPUR(a5),$60.w
                PIECE   effect0_7
                PUTBACK 0,$134,$FFFFFA19,$F0,0,$FFFFFA07,5,SAV_IER
                ENDPIECE effect0_7
                PIECE   effect2_7
                PUTBACK 1,$120,$FFFFFA1B,$F0,1,$FFFFFA07,0,SAV_IER
                ENDPIECE effect2_7
                PIECE   effect3_7
; The stop of the player has stopped the timer, so this write to its data
; register sets both the count and the value for the next periods. So does the
; one for Timer D below.
                btst    #2,d2
                beq.s   .counted_c
                ONCLOCK .counted_c
                move.b  #CLOCK_COUNT,$FFFFFA23.w
.counted_c:
                PUTBACK 2,$114,$FFFFFA1D,$0F,2,$FFFFFA09,5,SAV_IER+1
                ENDPIECE effect3_7
                PIECE   effect1_7
                btst    #3,d2
                beq.s   .counted_d2
                move.b  SAV_COUNT(a5),$FFFFFA25.w
.counted_d2:
                PUTBACK 3,$110,$FFFFFA1D,$F0,2,$FFFFFA09,4,SAV_IER+1
                ENDPIECE effect1_7
                move.w  (sp)+,sr
                rts

; ---------------------------------------------------------------- player

                .include "YMXR.S"
