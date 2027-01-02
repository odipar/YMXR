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
; a phase of 0. Store phase minus the callback rate in a word.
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
                move.w  rate(pc),d0
                move.w  d0,subtract+2-phase(a1)
                neg.w   d0
                move.w  d0,(a1)
                move.w  6(a0),increment+2-phase(a1)
                movem.l (sp)+,d0/a0-a1
                bra.w   core

; Carry marks a row due. Store it at played before the branch.
play:           move.l  a0,-(sp)
                lea     phase(pc),a0
increment:      add.w   #$1234,(a0)
                scs     2(a0)
                bcc.s   .wait
subtract        equ     *
                sub.w   #$1234,(a0)
                movea.l (sp)+,a0
                bra.w   core+8
.wait:          movea.l (sp)+,a0
                rts

phase:          dc.w    0
played:         dc.b    0
                .even
core:
