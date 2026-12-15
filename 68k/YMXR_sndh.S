; YMXR_sndh.S - SNDH host for the player (doc/BINARIES.md).
; Tools append bound tunes and patch the descriptor's table and workspace
; offsets, and with lookup support the page area's, which init passes the
; player. Entries preserve all registers:
;
;   +0   init  d0.w=subtune, numbered from 1; out of range selects 1
;   +4   exit
;   +8   play  one tune row
;
; With callbacks (YMXR_CALLBACKS=1), init also installs them where d1.l
; and d2.l are both 'YMXR': a0, a1, a2 and a3 are addresses for Timers A,
; B, C and D, and init writes a jmp to each address of 0 or above over the
; rte of every handler of that timer where the bound tune runs an effect
; on it. A negative address leaves the timer's handlers ending in rte. A
; callback ends in rte. An init without the magic writes the rte back.
;
; With the ring (YMXR_BUFFERED=1, BINARIES.md 2.12), init where d1.l and
; d2.l are both 'YMXR' reads a4 as the ring's header, 24 bytes, the
; host's frame length at 16 and 20 of it and G at 22, and returns in a0
; the address of the advance, which a host calls with d0.w the most
; frames, 0 for as many as the ring has room for: the advance appends
; each where the ring has room and returns in d0.l the frames appended,
; and preserves every other register. Without the magic the ring is two
; slots in the workspace.
;
; Init saves timer vectors, control and interrupt bits, and vector $60.
; Exit restores vector $60 and the implicit timers claimed by this tune.
; Timers outside the tune remain available to the host. Data registers
; read the live count rather than the reload value, so a host restores
; reloads separately when required. The player keeps each explicit timer
; at its claim and restores it at stop (SPEC.md 3.6), before exit
; restores vector $60.
;
; Descriptor offsets from the core's first byte:
;
;   +12  'YMXS'
;   +16  descriptor version, 1
;   +18  highest supported bound version: 9, or 10 with lookup support
;   +20  fixed workspace bytes before DTX state, YMXR_FIXED
;   +22  flags, a word:
;          bit 0  raster monitor, YMXR_PERF=1
;          bit 1  lean ticks, YMXR_NEST=0 and YMXR_AEOI=1
;          bit 2  program-counter source reads, YMXR_PCREL=1
;          bit 3  deferred starts, YMXR_DEFER=1; required by effects bit 4
;          bit 4  optional lookups, YMXR_MAP=1; required by effects bit 5
;          bit 5  0; lazy claims, YMXR_LAZY=1, in release 0.26.0
;          bit 6  callbacks, YMXR_CALLBACKS=1
;          bit 7  the ring, YMXR_BUFFERED=1
;   +24  state-byte offset: bit 0 while playing, bit 1 after a tune ends
;   +26  source-reach origin: first handler with lookup support or the
;        ring, else 0
;   +28  patched subtune-table offset: word count, then one long per tune
;   +32  patched workspace offset
;   +36  with lookup support, the patched page area's offset, or 0 where
;        the file reserves no area; with the ring, the bytes of a slot,
;        FRAME_MAX, a word after it
;
; Lean ticks require host MFP handlers without nesting and player control
; of the vector register. Program-counter reads require sources within
; signed-word reach of the origin at +26. Init aligns workspace to four
; bytes; tools reserve two extra bytes for an SNDH loaded even.

; The lookup and callback switches, read before the player is included
; below.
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

; The bounds of a piece, for the pieces of this code before the player's:
; each effect's claim of its timer and its put-back (doc/LINKER.md).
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
                                        ; flags: monitor, lean, PC-relative,
                                        ; deferred start, optional lookup,
                                        ; callbacks, the ring
                dc.w    sndh_state-sndh_core
                dc.w    (ymxr_handlers-sndh_core)*(YMXR_MAP|YMXR_BUFFERED)
                                        ; where the reach is measured from
sndh_table:     dc.l    0
sndh_work:      dc.l    0
                .if     YMXR_MAP
sndh_pages:     dc.l    0               ; the page area (BINARIES.md 3.1)
                .endif
                .if     YMXR_BUFFERED
                dc.w    FRAME_MAX       ; a slot of the ring, in bytes
                .endif

; The kept state of the timers, in timer order A, B, C, D.
SAV_VEC         equ     0               ; four vectors
SAV_CTRL        equ     16              ; TACR, TBCR, TCDCR
SAV_IER         equ     19              ; IERA, IERB
SAV_IMR         equ     21              ; IMRA, IMRB
SAV_SPUR        equ     24              ; the vector at $60
SAV_SIZE        equ     28

; A timer restored where d2 has its bit: its vector, its bits of its
; control register (keep is the other timer's), and its enable and mask
; bits as they were kept. slot is its byte's place in the kept control
; bytes, and ier the enable register, IERA or IERB, with the kept byte at
; kept: the mask register and its kept byte are 12 and 2 on.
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
                bclr    #\bit,(\ier+4).w
                btst    #\bit,\kept(a5)
                beq.s   .ier\~
                bset    #\bit,\ier.w
.ier\~:         btst    #\bit,\kept+2(a5)
                beq.s   .no\~
                bset    #\bit,(\ier+12).w
.no\~:
                .endm

; 'YMXR', the magic init reads in d1.l and d2.l before it reads callbacks.
MAGIC_YMXR      equ     $594D5852

; The callback of the bound tune's effect i, where the tune runs it: the
; address in the register at slot bytes into init's saved registers.
                .macro  JUMP    i,slot
                btst    #\i,d6
                beq.s   .no\~
                move.l  \slot(sp),\i*4(a3)
.no\~:
                .endm

; The bound tune's effect i runs the timer with bit t in the claims.
                .macro  CLAIMS  i,t
                btst    #\i,d6
                beq.s   .no\~
                bset    #\t,d2
.no\~:
                .endm

; Exit, play and the state come first, init and stop last: each effect's
; claim and put-back are pieces of init and stop a link leaves out, and
; the entries' branches and the state's offset in the descriptor refer
; across none of them (doc/LINKER.md).

; ------------------------------------------------------------------ exit

sndh_exit:
                movem.l d0-d7/a0-a6,-(sp)
                lea     sndh_state(pc),a6
                btst    #0,(a6)
                beq.s   .done
                bsr     sndh_stop
.done:          movem.l (sp)+,d0-d7/a0-a6
                rts

; a1 the workspace: the patched offset from the core, rounded up to a
; long. d0 clobbered.
sndh_workspace:
                lea     sndh_core(pc),a1
                adda.l  sndh_work(pc),a1
                move.l  a1,d0
                addq.l  #3,d0
                and.b   #$FC,d0
                movea.l d0,a1
                rts

; ------------------------------------------------------------------ play

; A host that calls play from its Timer C handler in software
; end-of-interrupt mode leaves Timer C's in-service bit set until that
; handler ends, and the MFP serves Timer D, which ranks below Timer C,
; once the bit is clear. Play clears the bit first, so that Timer D ticks
; through the row; $DF clears bit 5 of ISRB, and a 1 written to an
; in-service bit leaves it as it is. A host that clears the bit after
; play writes a bit already clear.
sndh_play:
                movem.l d0-d7/a0-a6,-(sp)
                lea     sndh_state(pc),a6
                btst    #0,(a6)
                beq.s   .done
                move.b  #$DF,$FFFFFA11.w
                bsr     sndh_workspace
                movea.l a1,a0
                bsr     YMXR_play
                tst.l   d0
                bpl.s   .done
                bset    #1,(a6)                 ; the last row has played
.done:          movem.l (sp)+,d0-d7/a0-a6
                rts

                .if     YMXR_BUFFERED
; The advance, from the host's main loop: d0.w the most frames, 0 for as
; many as the ring has room for, each appended to the ring where it has
; room, while the tune plays; d0.l the frames appended. Every other
; register is preserved. A host's loop calls the advance at every pass,
; and the ring is full at nearly every pass, so the test of the ring comes
; before the save of the registers the advance writes: a tick waits for
; the instruction it lands in to finish, and the test saves two registers
; and runs instructions of 16 cycles at most, where the save of fourteen
; is 120 cycles and their restore 124. Busy is -1 from the test on, as in
; the advance (BINARIES.md 2.12).
sndh_advance:
                move.l  a0,-(sp)
                move.l  d1,-(sp)
                lea     sndh_state(pc),a0
                btst    #0,(a0)
                beq.s   .none
                movea.l ymxr_bri1+2(pc),a0      ; the header's read index
                st      4(a0)                   ; busy, at 12 of the header
                move.w  2(a0),d1                ; the write index
                movea.l ymxr_bfr1+2(pc),a0      ; the ring's first byte
                move.w  BS_NEXT(a0,d1.w),d1     ; the slot after the write
                movea.l ymxr_bri1+2(pc),a0      ; index's, which is the read
                cmp.w   (a0),d1                 ; index's where the ring is
                bne.s   .room                   ; full
                sf      4(a0)                   ; busy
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
.frame:         bsr     sndh_workspace
                movea.l a1,a0
                bsr     YMXR_advance            ; keeps d6, d7 and a6
                add.l   d0,d6
                tst.l   d0
                beq.s   .done
                subq.l  #1,d7
                bne.s   .frame
.done:          move.l  d6,d0
                movem.l (sp)+,d1-d7/a0-a6
                rts
                .endif

; Exception 24, for as long as a tune plays: the acknowledge found no
; vector, and the tick it belonged to is one the player already cancelled.
sndh_spurious:  rte

sndh_state:     dc.b    0
sndh_claims:    dc.b    0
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
; The vector at $60, the 68000's spurious interrupt, before the player's
; init claims a timer. The MFP raises an interrupt and the 68000
; acknowledges it an instruction or more later, and a write of the
; player's that clears the pending bit or the enable bit inside that
; window leaves the MFP with no vector to place on the bus: the 68000
; runs exception 24 rather than the timer's handler. The handler above
; returns from it, since the tick it would have run is the one the write
; cancelled. Raising the interrupt level around the write is no
; substitute: an acknowledge the 68000 has begun runs to its end at any
; level. The host's vector is back at exit.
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

; The subtune's bound tune, and the workspace.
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

; The callbacks, a long an effect (tables.S, ymxr_jumps), which the
; player's init writes over the end of each handler: where d1.l and d2.l
; were both MAGIC_YMXR at the call, a0 to a3 were the addresses for Timers
; A to D, and each effect the bound tune runs has its timer's address.
; Every other entry is -1, an rte, so an init without the magic writes
; the rte back where an earlier one wrote a jmp.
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
; The ring's header: a4 where d1.l and d2.l were both MAGIC_YMXR at the
; call, and otherwise 0, the ring of two slots in the workspace.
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

; The implicit timers the player claimed: effects 0 to 3 run Timers A, D,
; B, C. The player restores each explicit timer itself (SPEC.md 4.7), and
; the test that leaves them out is a piece of the claims block.
.playing:
                PIECE   claims_8
                bsr     sndh_workspace
                move.b  WS_CLAIM+CL_EXPLICIT(a1),d0
                not.b   d0
                and.b   d0,d6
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
                move.b  #1,(a6)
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

; a6 the state byte: the player stopped, the claimed timers put back as
; they were kept.
sndh_stop:
                clr.b   (a6)
                bsr     sndh_workspace
                movea.l a1,a0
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
                PUTBACK 2,$114,$FFFFFA1D,$0F,2,$FFFFFA09,5,SAV_IER+1
                ENDPIECE effect3_7
                PIECE   effect1_7
                PUTBACK 3,$110,$FFFFFA1D,$F0,2,$FFFFFA09,4,SAV_IER+1
                ENDPIECE effect1_7
                move.w  (sp)+,sr
                rts

; ---------------------------------------------------------------- player

                .include "YMXR.S"
