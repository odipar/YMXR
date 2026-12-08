; puts.S - the frame's writes to the MFP, the vectors and the handlers,
; and the windows at level 7 around them. In a player without
; YMXR_BUFFERED each macro is the instruction it replaces. In a buffered
; player (BINARIES.md 2.12) the advance runs the frame, and each macro
; appends a command to the ring, which the play call executes (buffer.S):
; the frame then leaves every MFP register, vector and handler as it is.

; The commands, a word each: an offset into the play call's table of
; them (buffer.S, ymxr_exec).
C_END           equ     0               ; the frame's last command
C_WRAP          equ     4               ; the next frame at the ring's first byte
C_STB           equ     8               ; address.l, value.w: a byte, the high one
C_STW           equ     12              ; address.l, value.w
C_STL           equ     16              ; address.l, value.l
C_MODB          equ     20              ; address.l, or.b, and.b: at level 7
C_LOCK          equ     24              ; level 7 to the next C_UNLOCK
C_UNLOCK        equ     28
C_ROW           equ     32              ; where.l, shape.w, first.l, R.l
C_PLACEW        equ     36              ; address.l, value.w: the value
C_PLACEL        equ     40              ; address.l, value.l: plus the row
C_PICK          equ     44              ; address.l, even.w, odd.w
C_KEEP          equ     48              ; effect.w
C_RESTORE       equ     52              ; effect.w
C_REGS          equ     56              ; count.w, then a word a register
C_ENDED         equ     60              ; the tune has played its last row

; A short branch, long in a buffered player, whose macros lengthen the
; code it crosses.
                .macro  BRS     cc,to
                .if     YMXR_BUFFERED
                b\cc.w   \to
                .else
                b\cc.s   \to
                .endif
                .endm

; The reach of a displacement of a word from a site to a label: an error
; where the label is more than 32,767 bytes from the site either way, which
; rmac itself leaves unreported (YMXR.S, at its end).
; The test is unsigned, as rmac compares: a distance of -32,768 to 32,767
; is 0 to 65,535 once 32,768 is added, and any other is above.
                .macro  BREACH  site,to
                .if     ((\to)-(\site)+32768)>65535
                .error  "a displacement of the ring's routines reaches past 32767 bytes"
                .endif
                .endm

; A handler's address to an address register. In a buffered core with
; the lookup in the code before the handlers is past the reach of a word
; from its first bytes to the handlers, so the address is that of
; ymxr_played, the end of the frame's register steps, plus the distance
; from there: a field the link moves as any other. Each use is at init,
; in the advance or in a command of a claim.
                .macro  HLEA    to,an
                .if     YMXR_BUFFERED&YMXR_MAP
                lea     ymxr_played(pc),\an
                adda.w  #\to-ymxr_played,\an
                .else
                lea     \to(pc),\an
                .endif
                .endm

; A byte, a word or a long to the destination.
                .macro  PUTB    src,dst
                .if     YMXR_BUFFERED
                move.b  \src,-(sp)
                pea     \dst
                bsr.w   ymxr_putb
                addq.l  #6,sp
                .else
                move.b  \src,\dst
                .endif
                .endm
                .macro  PUTW    src,dst
                .if     YMXR_BUFFERED
                move.w  \src,-(sp)
                pea     \dst
                bsr.w   ymxr_putw
                addq.l  #6,sp
                .else
                move.w  \src,\dst
                .endif
                .endm
                .macro  PUTL    src,dst
                .if     YMXR_BUFFERED
                move.l  \src,-(sp)
                pea     \dst
                bsr.w   ymxr_putl
                addq.l  #8,sp
                .else
                move.l  \src,\dst
                .endif
                .endm

; A place, a word or a long: in a buffered player the row a C_ROW read
; is added to it at play where the window has one (buffer.S, ymxr_live).
                .macro  PUTPW   src,dst
                .if     YMXR_BUFFERED
                move.w  \src,-(sp)
                pea     \dst
                bsr.w   ymxr_putpw
                addq.l  #6,sp
                .else
                move.w  \src,\dst
                .endif
                .endm
                .macro  PUTPL   src,dst
                .if     YMXR_BUFFERED
                move.l  \src,-(sp)
                pea     \dst
                bsr.w   ymxr_putpl
                addq.l  #8,sp
                .else
                move.l  \src,\dst
                .endif
                .endm

; A timer stopped: its bits of the control register cleared, keep the
; other timer's.
                .macro  STOPB   keep,ctrl
                .if     YMXR_BUFFERED
                move.w  #\keep,-(sp)
                pea     \ctrl
                bsr.w   ymxr_putmod
                addq.l  #6,sp
                .else
                andi.b  #\keep,\ctrl
                .endif
                .endm

; A window at level 7, and its end. In a buffered player the advance
; leaves the status register as it is, since a host may call it in user
; mode, and a word is reserved where the level is pushed, so the stack is
; the same inside the window.
                .macro  LOCK
                .if     YMXR_BUFFERED
                lea     -2(sp),sp
                bsr.w   ymxr_lock
                .else
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                .endif
                .endm
                .macro  UNLOCK
                .if     YMXR_BUFFERED
                bsr.w   ymxr_unlock
                lea     2(sp),sp
                .else
                move.w  (sp)+,sr
                .endif
                .endm

; A register write of the frame's steps 4 to 8, the select in the high
; byte and the value in the low: one movep to the chip, or under
; YMXR_BUFFERED the word into the frame's register block at a2.
                .macro  YMPUT   word
                .if     YMXR_BUFFERED
                move.w  \word,(a2)+
                .else
                movep.w \word,(a2)
                .endif
                .endm

; A claim and a restore of the claim list in a buffered player: the
; claims bit set or cleared at the advance, and the hardware's writes a
; command the play call performs (buffer.S, KEEP and RESTORE). a6 the
; workspace.
                .macro  QKEEP   i
                bset    #\i,WS_CLAIM+CL_CLAIMS(a6)
                move.l  #(C_KEEP<<16)|\i,-(sp)
                bsr.w   ymxr_emitl
                addq.l  #4,sp
                .endm
                .macro  QRESTORE i
                bclr    #\i,WS_CLAIM+CL_CLAIMS(a6)
                beq.s   .no\~
                move.l  #(C_RESTORE<<16)|\i,-(sp)
                bsr.w   ymxr_emitl
                addq.l  #4,sp
.no\~:
                .endm

; The row the running handler is at, read at play (C_ROW): the handler,
; or the vector of its timer where the address is below $400, the
; exception vectors; its shape, a negative one a square's; the place at
; row 0 of its source; and R of the new source, or 0 for the row alone.
; The places written after it in the window add the row (PUTPW, PUTPL).
                .macro  ROWQ    where,shape,first,rows
                move.l  \where,-(sp)
                move.b  \shape,-(sp)
                move.l  \first,-(sp)
                move.l  \rows,-(sp)
                bsr.w   ymxr_putrow
                lea     14(sp),sp
                .endm

; A square's row by the parity of the row C_ROW read: even, the first
; row; odd, the second (C_PICK).
                .macro  PICKQ   even,odd,dst
                move.b  \odd,-(sp)
                move.b  \even,-(sp)
                pea     \dst
                bsr.w   ymxr_putpick
                addq.l  #8,sp
                .endm

; A select into a control register two timers share: the register read,
; its bits of the other timer kept, the select or'ed in and the register
; written, at level 7 at play (C_MODB).
                .macro  SELQ    keep,sel,ctrl
                move.w  #\keep,-(sp)
                move.b  \sel,(sp)
                pea     \ctrl
                bsr.w   ymxr_putmod
                addq.l  #6,sp
                .endm
