; sfx.S - an example of a sound effect on the buffered core: a tone on
; voice A, written through the register block of the frame the next play
; call executes (doc/buffered.md, The register block of the next frame).
; The host calls sfx_over in the interrupt that calls play, immediately
; before the call, and sfx_after immediately after it, every frame, and
; sfx_start from the main loop. The play call writes the chip and the MFP,
; each register at most once a call; this code writes neither.
;
; In the frames of an effect, a word of R0, R1, R8 or R7 in the block gets
; the effect's value in its low byte, and a register the block lacks gets
; a word appended to the block. The music writes a register in the frames
; where its value changes, and the chip keeps the value in the others, so
; sfx_over reads the music's values of the four registers out of the block
; of every frame: the mixer, R7, keeps the music's bits of voices B and C,
; and the frame after the effect's last appends the music's value of each
; of the four registers its block lacks.
;
; The advance writes the registers of a block in one order, R0 to R6, R11,
; R12, R8, R9, R10, R7 and R13, each at most once. R0, where the block has
; it, is the first word, and R1 the first or the second; from the last
; word back come R13, R7, R10, R9 and R8, each where the block has it.
;
; While an effect plays, the host writes voice A alone: the tune's effects
; and syncs write the other voices. Where the ring is empty the play call
; runs a frame itself and writes it as the advance makes it, and the
; effect's frame moves to the next call.

; A slot of the ring and the ring's header (BINARIES.md 2.12).
BS_BLOCK        equ     0               ; the block's address, 0 at the end
BS_COUNT        equ     6               ; -6 times the block's words
BS_WORDS        equ     8               ; the words: a register, a value
R_FIRST         equ     0               ; the ring's first byte
R_READ          equ     8               ; the read index
R_WRITE         equ     10              ; the write index

; The variables, O_SIZE bytes, which the host clears before the tune's
; first play call.
O_FRAME         equ     0               ; long: the effect's next frame, or 0
O_AFTER         equ     4               ; byte: -1 after the effect's last frame
O_EMPTY         equ     5               ; byte: -1 where the ring is empty
O_SLOT          equ     6               ; word: the read index of that call
O_R0            equ     8               ; the music's last value of R0
O_R1            equ     9               ; of R1
O_R8            equ     10              ; of R8
O_R7            equ     11              ; and of R7
O_SIZE          equ     12

                bra.w   sfx_over
                bra.w   sfx_after
                bra.w   sfx_start

; A frame of an effect: the words of R0, R1 and R8. The word -1 follows
; the last frame.
                .macro  TONE    period,volume
                dc.w    (\period)&$FF,$0100|((\period)>>8),$0800|(\volume)
                .endm

; The effect at a2 from the next play call on: a1 the variables. The
; long, one write, starts it.
sfx_start:      move.l  a2,O_FRAME(a1)
                rts

; Before the play call: a0 the ring's header, a1 the variables. d0 to d4
; and a2 to a5 clobbered.
sfx_over:       move.w  R_READ(a0),d0
                cmp.w   R_WRITE(a0),d0
                beq.s   .empty
                movea.l R_FIRST(a0),a3
                adda.w  d0,a3                   ; the slot
                tst.l   BS_BLOCK(a3)
                beq.s   .done                   ; the frame of the end
                bsr.w   sfx_find
                move.l  O_FRAME(a1),d0
                bne.s   .play
                tst.b   O_AFTER(a1)
                bne.s   .after
.done:          rts
.empty:         st      O_EMPTY(a1)
                move.w  d0,O_SLOT(a1)
                rts

; A frame of the effect: its R0, R1 and R8, and the mixer with voice A's
; tone on and its noise off.
.play:          movea.l d0,a2
                move.w  (a2)+,d0                ; R0
                move.w  d2,d4
                bsr.s   sfx_put
                move.w  (a2)+,d0                ; R1
                swap    d2
                move.w  d2,d4
                bsr.s   sfx_put
                move.w  (a2)+,d0                ; R8
                swap    d3
                move.w  d3,d4
                bsr.s   sfx_put
                move.w  #$0700,d0               ; R7
                move.b  O_R7(a1),d0
                and.b   #$FE,d0                 ; voice A's tone on
                or.b    #$08,d0                 ; and its noise off
                swap    d3
                move.w  d3,d4
                bsr.s   sfx_put
                move.w  d1,BS_COUNT(a3)
                tst.w   (a2)
                bpl.s   .next
                suba.l  a2,a2                   ; the effect's last frame
                st      O_AFTER(a1)
.next:          move.l  a2,O_FRAME(a1)
                rts

; The frame after the effect's last: the music's value of each of the
; four registers its block lacks.
.after:         sf      O_AFTER(a1)
                moveq   #0,d0
                move.b  O_R0(a1),d0
                move.w  d2,d4
                bsr.s   sfx_add
                move.w  #$0100,d0
                move.b  O_R1(a1),d0
                swap    d2
                move.w  d2,d4
                bsr.s   sfx_add
                move.w  #$0800,d0
                move.b  O_R8(a1),d0
                swap    d3
                move.w  d3,d4
                bsr.s   sfx_add
                move.w  #$0700,d0
                move.b  O_R7(a1),d0
                swap    d3
                move.w  d3,d4
                bsr.s   sfx_add
                move.w  d1,BS_COUNT(a3)
                rts

; The word d0 into the block of slot a3, d4.w the offset of the
; register's word from the slot or 0: sfx_put writes the value into that
; word, and appends the word at a5 where d4.w is 0; sfx_add appends it
; where d4.w is 0 alone. d1 -6 times the block's words.
sfx_put:        tst.w   d4
                beq.s   sfx_append
                move.b  d0,1(a3,d4.w)
                rts
sfx_add:        tst.w   d4
                bne.s   sfx_kept
sfx_append:     move.w  d0,(a5)+
                subq.w  #6,d1
sfx_kept:       rts

; After the play call: a0 the ring's header, a1 the variables. Where the
; play call ran a frame itself, the music's values of that frame. d0, d1,
; d4 and a3 to a5 clobbered.
sfx_after:      tst.b   O_EMPTY(a1)
                beq.s   .done
                sf      O_EMPTY(a1)
                move.w  O_SLOT(a1),d0
                cmp.w   R_READ(a0),d0
                beq.s   .done                   ; the call ran no frame
                movea.l R_FIRST(a0),a3
                adda.w  d0,a3
                bsr.s   sfx_find
.done:          rts

; The places of R0, R1, R8 and R7 in the block of slot a3, each an offset
; from the slot, or 0 where the block lacks the register: R0 in d2's low
; word and R1 in its high word, R7 in d3's low word and R8 in its high
; word. The value of each word found into the variables. d1 -6 times the
; block's words, a5 past the last. d0, d4 and a4 clobbered.
sfx_find:       move.w  BS_COUNT(a3),d1
                move.w  d1,d4
                neg.w   d4
                lsr.w   #1,d4                   ; 3 times the words
                lea     sfx_twice(pc),a4
                move.b  (a4,d4.w),d4            ; 2 times the words
                lea     BS_WORDS(a3,d4.w),a5
                moveq   #0,d2
                moveq   #0,d3
                lea     BS_WORDS(a3),a4
                cmpa.l  a5,a4
                beq.s   .found                  ; an empty block
                tst.b   (a4)
                bne.s   .r1
                move.b  1(a4),O_R0(a1)
                move.w  #BS_WORDS,d2
                addq.w  #2,a4
                cmpa.l  a5,a4
                beq.s   .found
.r1:            cmp.b   #1,(a4)
                bne.s   .back
                move.b  1(a4),O_R1(a1)
                move.w  a4,d0
                sub.w   a3,d0
                swap    d2
                move.w  d0,d2
                swap    d2
; From the last word back. The byte before the first word is the high
; byte of the count, $FF, which matches none of the registers.
.back:          movea.l a5,a4
                cmp.b   #13,-2(a4)
                bne.s   .r7
                subq.w  #2,a4
.r7:            cmp.b   #7,-2(a4)
                bne.s   .r10
                subq.w  #2,a4
                move.b  1(a4),O_R7(a1)
                move.w  a4,d3
                sub.w   a3,d3
.r10:           cmp.b   #10,-2(a4)
                bne.s   .r9
                subq.w  #2,a4
.r9:            cmp.b   #9,-2(a4)
                bne.s   .r8
                subq.w  #2,a4
.r8:            cmp.b   #8,-2(a4)
                bne.s   .found
                subq.w  #2,a4
                move.b  1(a4),O_R8(a1)
                move.w  a4,d0
                sub.w   a3,d0
                swap    d3
                move.w  d0,d3
                swap    d3
.found:         rts

; 2 times the words of a block, at 3 times the words.
sfx_twice:      dc.b    0,0,0,2,0,0,4,0,0,6,0,0,8,0,0,10,0,0,12,0,0,14,0,0
                dc.b    16,0,0,18,0,0,20,0,0,22,0,0,24,0,0,26,0,0,28
                even

; The effect: a falling tone that fades out over 12 frames.
sfx_tone:       TONE    $080,15
                TONE    $090,15
                TONE    $0A0,14
                TONE    $0B0,13
                TONE    $0C0,12
                TONE    $0D0,11
                TONE    $0E0,10
                TONE    $0F0,9
                TONE    $100,8
                TONE    $110,7
                TONE    $120,6
                TONE    $130,5
                dc.w    -1
