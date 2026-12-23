; The entries of an SNDH file with subtunes at several rates. The normal core
; follows this code. The writer patches the rate of the callback at 18.
clock:
                bra.w   init
                bra.w   core+4
                bra.w   play
                dc.b    'YMXC'
                dc.w    core-clock
rate:           dc.w    0

; Reads the rate of the selected subtune from its bound tune, and starts with
; a phase of 0.
init:
                movem.l d0/a0-a1,-(sp)
                lea     core(pc),a0
                movea.l a0,a1
                adda.l  28(a0),a1
                subq.w  #1,d0
                cmp.w   (a1)+,d0
                bcs.s   .known
                moveq   #0,d0
.known:         lsl.w   #2,d0
                adda.l  0(a1,d0.w),a0
                lea     phase(pc),a1
                clr.w   (a1)
                move.w  6(a0),2(a1)
                movem.l (sp)+,d0/a0-a1
                bra.w   core

; Adds the rate of the subtune to the phase in each callback. When the phase
; reaches the rate of the callback, a row is played, and the byte at `played`
; is set. In the other callbacks it is 0 (BINARIES.md 3.4).
play:
                movem.l d0-d1/a0,-(sp)
                lea     phase(pc),a0
                clr.b   4(a0)
                moveq   #0,d0
                move.w  (a0),d0
                moveq   #0,d1
                move.w  2(a0),d1
                add.l   d1,d0
                move.w  rate(pc),d1
                cmp.l   d1,d0
                bcs.s   .wait
                sub.l   d1,d0
                move.w  d0,(a0)
                st      4(a0)
                movem.l (sp)+,d0-d1/a0
                bra.w   core+8
.wait:          move.w  d0,(a0)
                movem.l (sp)+,d0-d1/a0
                rts

phase:          dc.w    0
active:         dc.w    0
played:         dc.b    0
                .even
core:
