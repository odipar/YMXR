; sfx.S - an example of a sound effect with the buffered core: a tone on voice
; A. It is written through the register block of the frame that the next play
; call executes (doc/buffered.md, The register block of the next frame).
;
; In the interrupt that calls play, the host calls sfx_over immediately before
; that call and sfx_after immediately after it, in every frame. It calls
; sfx_start from the main loop. The play call writes to the chip and the MFP,
; each register at most once a call. This code only changes the block.
;
; In the frames of an effect, sfx_over puts the values of the effect in the
; block for R0, R1, R8 and R7. If the block has a word for the register, its
; low byte is replaced. If not, a word is appended.
;
; The music only writes a register in a frame where its value changes, and in
; the other frames the chip keeps the value. So sfx_over reads the values of
; the music for these four registers from the block of every frame. It needs
; them for two things. The mixer, R7, keeps the bits of the music for voices B
; and C. And in the frame after the last one of the effect, the value of the
; music is appended for each of the four registers that the block does not
; have.
;
; The advance writes the registers of a block in one order, each at most once:
; R0 to R6, R11, R12, R8, R9, R10, R7 and R13. If the block has R0, it is the
; first word, and R1 is the first or the second. From the last word back come
; R13, R7, R10, R9 and R8, each if the block has it.
;
; While an effect plays, only the host may write voice A, so the effects and
; syncs of the tune must use the other voices. If the ring is empty, the play
; call makes a frame itself and writes it at once. The frame of the effect
; then moves to the next call.

; A slot of the ring and the ring's header (BINARIES.md 2.12).
BS_BLOCK        equ     0               ; the block's address, 0 at the end
BS_COUNT        equ     6               ; -6 times the block's words
BS_WORDS        equ     8               ; the words: a register, a value
R_FIRST         equ     0               ; the ring's first byte
R_READ          equ     8               ; the read index
R_WRITE         equ     10              ; the write index

; The variables, O_SIZE bytes. The host clears them before the first play call
; of the tune, and then sets O_R7 to $FF, the value that a stop leaves in R7.
O_FRAME         equ     0               ; long: the effect's next frame, or 0
O_AFTER         equ     4               ; byte: -1 after the effect's last frame
O_EMPTY         equ     5               ; byte: -1 where the ring is empty
O_SLOT          equ     6               ; word: the read index of that call
O_R0            equ     8               ; the music's last value of R0
O_R1            equ     9               ; of R1
O_R8            equ     10              ; of R8
O_R7            equ     11              ; and of R7, $FF at first
O_SIZE          equ     12

                bra.w   sfx_over
                bra.w   sfx_after
                bra.w   sfx_start

; TONE: a frame of an effect, as the words for R0, R1 and R8. After the last
; frame comes the word -1.
                .macro  TONE    period,volume
                dc.w    (\period)&$FF,$0100|((\period)>>8),$0800|(\volume)
                .endm

; sfx_start: starts the effect at a2 from the next play call. a1 is the
; address of the variables. It is one write of a long, so an interrupt cannot
; come in the middle of it.
sfx_start:      move.l  a2,O_FRAME(a1)
                rts

; sfx_over: call this before the play call, with the header of the ring in a0
; and the variables in a1. d0 to d4 and a2 to a5 are clobbered.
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

; A frame of the effect: its R0, R1 and R8, and the mixer with the tone of
; voice A on and its noise off.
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

; The frame after the last one of the effect: the value of the music for each
; of the four registers that the block does not have.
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

; Both put the word d0 into the block of slot a3. d4.w is the offset of the
; word for that register from the slot, or 0 if the block does not have one.
; sfx_put replaces the value in that word, and sfx_add leaves the word as it
; is. If d4.w is 0, both append the word at a5. d1 is -6 times the number of
; words in the block.
sfx_put:        tst.w   d4
                beq.s   sfx_append
                move.b  d0,1(a3,d4.w)
                rts
sfx_add:        tst.w   d4
                bne.s   sfx_kept
sfx_append:     move.w  d0,(a5)+
                subq.w  #6,d1
sfx_kept:       rts

; sfx_after: call this after the play call, with the header of the ring in a0
; and the variables in a1. If the ring was empty and the play call made a
; frame itself, this reads the values of the music from the block of that
; frame. d0 to d4 and a3 to a5 are clobbered.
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

; sfx_find: finds the words for R0, R1, R8 and R7 in the block of slot a3, and
; stores the value of each word that it finds in the variables. It returns the
; offset of each word from the slot, or 0 if the block does not have the
; register:
;
; - d2: R0 in the low word and R1 in the high word
; - d3: R7 in the low word and R8 in the high word
;
; On return d1 is -6 times the number of words in the block, and a5 is after
; the last word. d0, d4 and a4 are clobbered.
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
; This goes back from the last word, and reads the high byte of each. The word
; before the first one is the count, whose high byte is $FF. That is not equal
; to any of these registers.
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

; A table to divide by 3 and multiply by 2: at 3 times the number of words in
; a block, it has 2 times that number.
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
