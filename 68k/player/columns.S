; columns.S - the macros that read a column of the row and write it to the
; chip. The frame (play.S) and EFFECT (effect.S) use them.

; Reads a column into d1, or into d2. The displacement is i strides, which
; init writes. The placeholder is not 0, because rmac would leave out a
; displacement of 0.
                .macro  READ    col
c\{col}:
                move.b  $7FFF(a1),d1
                .endm

                .macro  READ2   col
c\{col}:
                move.b  $7FFF(a1),d2
                .endm

; A second read of a column, or a column ORed into d1. It has a separate
; label, which init finds in the table of sites (ymxr_sites).
                .macro  QREAD   col
q\{col}:
                move.b  $7FFF(a1),d1
                .endm

; A third read of a column: the mapping column, in the code for a cut
; (effect.S).
                .macro  RREAD   col
r\{col}:
                move.b  $7FFF(a1),d1
                .endm

; The read of the count column by a deferred start (SPEC.md 4.8), and in a
; core with the lookup also that of the mapping column. Init patches both from
; the table of sites.
                .macro  DREAD   col
d\{col}:
                move.b  $7FFF(a1),d1
                .endm

; The read of the mapping column by a remap (SPEC.md 1.10.2), which init
; patches from the table of sites.
                .macro  MREAD   col
m\{col}:
                move.b  $7FFF(a1),d1
                .endm

                .macro  QOR     col
q\{col}:
                or.b    $7FFF(a1),d1
                .endm

; Writes a register: the word in d0 or d1 has its number in the high byte and
; the value in the low byte. One movep writes both to the chip at a2. The
; buffered player adds the word to the register block at a3 instead, and
; subtracts 6 from the count of the block in d3.
                .macro  YMW     word
                .if     YMXR_BUFFERED
                move.w  \word,(a3)+
                subq.w  #6,d3
                .else
                movep.w \word,(a2)
                .endif
                .endm

; A column with a set bit: writes the value to its register if that bit is 1.
; The register number goes above the value, so that one movep writes both.
                .macro  WRITE   col,select
                READ    \col
                bpl.s   .no\~
                move.w  #\select,d0
                move.b  d1,d0
                YMW     d0
.no\~:
                .endm

; A column that uses all bits of its byte, so that it does not have a set
; bit, and 0 means that the row leaves the register. It is written if it is
; not 0, or if its bit in d2 is set, which means that 0 is the value.
                .macro  RESERVED col,bit,select
                READ    \col
                bne.s   .go\~
                btst    #\bit,d2
                beq.s   .no\~
.go\~:          move.w  #\select,d0
                move.b  d1,d0
                YMW     d0
.no\~:
                .endm

; A tone period. The fine column comes first, since most rows that set the
; period set only that one. If it is 0, the coarse column shows whether the row
; leaves both, or whether bit 6 marks a fine value of 0. The second read of the
; coarse column tests its set bit. The two reads of the coarse column are named
; with equ, because a label with a colon would end the scope of the labels that
; begin with a dot.
                .if     YMXR_PITCH
; PTONE: the same, in a player with pitch tables. If bit 5 of the coarse column
; is set, the two columns have the note of a pitch table on this voice, and
; bit 7 is 1 if this row changes the note or the depth (SPEC.md 9.3). rec is
; the record of the voice.
                .macro  PTONE   fine,coarse,fsel,csel,depth,rec
                READ    \fine
c\{coarse}      equ     *
                move.b  $7FFF(a1),d2
                beq.s   .fo\~                   ; the coarse half is unset
                btst    #5,d2
                bne.s   .pt\~
                tst.b   d1
                bne.s   .go\~
                btst    #6,d2
                beq.s   .nf\~
.go\~:          move.w  #\fsel,d0
                move.b  d1,d0
                YMW     d0
.nf\~:          tst.b   d2
                bpl.s   .nc\~
                move.w  #\csel,d0
                move.b  d2,d0
                YMW     d0
                bra.s   .nc\~
.pt\~:          tst.b   d2
                bpl.s   .nc\~                   ; the start has read them
                move.b  d2,-(sp)
                move.w  (sp)+,d0
                move.b  d1,d0
                moveq   #0,d1
c\{depth}       equ     *
                move.b  $7FFF(a1),d1
                lea     \rec(a0),a3
                bsr.w   ymxr_pmove
                bra.s   .nc\~
.fo\~:          tst.b   d1
                beq.s   .nc\~
                move.w  #\fsel,d0
                move.b  d1,d0
                YMW     d0
.nc\~:
                .endm
                .endif

                .macro  TONE    fine,coarse,fsel,csel
                READ    \fine
                bne.s   .go\~
c\{coarse}      equ     *
                move.b  $7FFF(a1),d2
                beq.s   .nc\~                   ; the row leaves both
                btst    #6,d2
                beq.s   .nf\~
.go\~:
                .if     \fsel
                move.w  #\fsel,d0
                .else
                moveq   #0,d0
                .endif
                move.b  d1,d0
                YMW     d0
.nf\~:
q\{coarse}      equ     *
                move.b  $7FFF(a1),d1
                bpl.s   .nc\~
                move.w  #\csel,d0
                move.b  d1,d0
                YMW     d0
.nc\~:
                .endm

; The register steps of a frame in a tune that copies from frame (play.S,
; ymxr_cregs). The reads have separate labels, k_n, which init patches like
; c_n.
;
; Each value is masked to the width of the register, and stored as its frame
; value, FV_STRIDE bytes apart from a3. d3 has a bit for each register that
; the ticks of copy from frame write. If the bit is 0, the frame writes the
; value to the chip. If it is 1, it writes the value into the handler that
; writes this register (SPEC.md 3.1.7, 4.4).
                .macro  KREAD   col
k\{col}:
                move.b  $7FFF(a1),d1
                .endm
                .macro  KREAD2  col
k\{col}:
                move.b  $7FFF(a1),d2
                .endm
; Writes the frame value \dn of register \rn into the handler of copy from
; frame that writes this register. ymxr_cptr (copy.S) has the address of the
; immediate in its move.l, or that of ymxr_cspare if there is no such handler.
; a5 is clobbered.
;
; If the register has an owner, the buffered player appends this write to the
; code of the frame (buffer.S, ymxr_bcput). d4, d5 and a5 are then clobbered.
                .macro  CPUT    rn,dn
                .if     YMXR_BUFFERED
                move.b  ymxr_cown+\rn(pc),d5    ; its owner
                beq.s   .co\~
                move.b  \dn,d4
                moveq   #\rn,d5
                bsr.w   ymxr_bcput
.co\~:
                .else
                movea.l \rn*4+ymxr_cptr(pc),a5
                move.b  \dn,(a5)
                .endif
                .endm
; Stores the frame value \dn of register \rn in ymxr_fv, at a3. The buffered
; player stores it in ymxr_afv, at a4, and also appends it to the code of the
; frame (emits.S, EFV).
                .macro  KFV     rn,dn
                .if     YMXR_BUFFERED
                EFV     \rn,\dn,a4
                .else
                move.b  \dn,\rn*FV_STRIDE(a3)
                .endif
                .endm
; Sets Z if the frame has to write register \rn itself, because its bit of d3
; is 0. In the buffered player the bits are in the high word of d3, since the
; low word is the count of the register block.
                .macro  KBIT    rn
                .if     YMXR_BUFFERED
                btst    #\rn+16,d3
                .else
                btst    #\rn,d3
                .endif
                .endm
                .macro  KWRITE  col,select,rn,mask
                KREAD   \col
                bpl.s   .no\~
                move.b  d1,d0
                and.b   #\mask,d0
                KFV     \rn,d0
                KBIT    \rn
                beq.s   .ch\~
                CPUT    \rn,d0
                bra.s   .no\~
.ch\~:          move.w  #\select,d0
                move.b  d1,d0
                YMW     d0
.no\~:
                .endm
                .macro  KRESERVED col,bit,select,rn
                KREAD   \col
                bne.s   .go\~
                btst    #\bit,d2
                beq.s   .no\~
.go\~:          KFV     \rn,d1
                KBIT    \rn
                beq.s   .ch\~
                CPUT    \rn,d1
                bra.s   .no\~
.ch\~:          move.w  #\select,d0
                move.b  d1,d0
                YMW     d0
.no\~:
                .endm
                .macro  KTONE   fine,coarse,fsel,csel,fn,cn
                KREAD2  \coarse
                KREAD   \fine
                bne.s   .go\~
                tst.b   d2
                beq.s   .nc\~
                btst    #6,d2
                beq.s   .nf\~
.go\~:          KFV     \fn,d1
                KBIT    \fn
                beq.s   .cf\~
                CPUT    \fn,d1
                bra.s   .nf\~
.cf\~:          move.w  #\fsel,d0
                move.b  d1,d0
                YMW     d0
.nf\~:          tst.b   d2
                bpl.s   .nc\~
                move.b  d2,d0
                and.b   #$0F,d0
                KFV     \cn,d0
                KBIT    \cn
                beq.s   .cc\~
                CPUT    \cn,d0
                bra.s   .nc\~
.cc\~:          move.w  #\csel,d1
                move.b  d2,d1
                YMW     d1
.nc\~:
                .endm
