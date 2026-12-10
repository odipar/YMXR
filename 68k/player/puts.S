; puts.S - the frame's writes to the MFP, the vectors and the handlers,
; and the windows at level 7 around them. In a player without
; YMXR_BUFFERED each macro is the instruction it replaces. In a buffered
; player (BINARIES.md 2.12) the advance runs the frame, and each macro
; appends a command to the ring inline, which the play call executes
; (buffer.S): the frame then leaves every MFP register, vector and handler
; as it is.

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
C_REGS          equ     56              ; -6n.w, then n words, a register each
C_ENDED         equ     60              ; the tune has played its last row
C_SQUARE        equ     64              ; a square's start, 22 bytes
C_TICK          equ     68              ; a general handler's start, 30 or 34
C_ONE           equ     72              ; a start of one row, 10 bytes
C_FILL          equ     76              ; page.l, transformation.b, kind.b
C_CROW          equ     80              ; where.l, shape.w, first.l, R.l, F.l, L.l
C_COPYB         equ     84              ; vector.w, offset.w, address.l
C_MOVE          equ     88              ; vector.w, handler.l, kind.l, kind.l
C_IFRUN         equ     92              ; control.w, mask.b, before.b, span.w
C_SAVEB         equ     96              ; control.w: before a row's reset
C_FVS           equ     100             ; n-1.w, n pairs: offset.b, value.b
C_MOVB          equ     104             ; from.l, to.l: a byte
C_MOVL          equ     108             ; from.l, to.l: a long
C_MOVW          equ     112             ; from.l, to.l, add.w: a word plus add
C_SFIRST        equ     116             ; n-1.w, n entries: the sync's first words
C_SFIRSTC       equ     120             ; as C_SFIRST, with copy from frame's values
C_SYNC          equ     124             ; the syncs of a row and its writes of R0 to R5
C_SSEL          equ     128             ; a select where a start may sync
C_SSYNC         equ     132             ; the sync at a start

; 1 around the writes of code that runs in a frame the play call runs
; alone, a start of the deferred player or the lookup, copy from frame and
; a sync: there PUTB to PUTPL are the instruction each replaces, the
; write a frame the play call runs makes.
YMXR_DSITE      set     0
; 1 around the writes of code the advance alone runs: there PUTB to PUTPL
; are the append alone.
YMXR_ASITE      set     0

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

; The address of a handler, the monitor's count, the frame values or the
; frame to an address register. In a buffered core with the lookup in,
; the code before the handlers is past the reach of a word from its first
; bytes to the handlers, so the address is that of ymxr_direct, a word in
; the middle of the player, plus the distance from there: a field the
; link moves as any other. Each use is at init, in the advance, or at
; play in a command of a claim or of the frame values.
                .macro  HLEA    to,an
                .if     YMXR_BUFFERED&YMXR_MAP
                lea     ymxr_direct(pc),\an
                adda.w  #\to-ymxr_direct,\an
                .else
                lea     \to(pc),\an
                .endif
                .endm

; In a buffered player a6 is the ring's write pointer while the advance
; runs a frame, and each macro below appends its command at (a6)+. In a
; frame the play call runs (ymxr_direct set, buffer.S) each macro makes
; its write as the instruction it replaces in a player without the ring,
; or through a routine of buffer.S for a place, a row, a pick and a
; select, and a6 is left as it is. Each macro tests ymxr_direct first, and
; the advance branches to the append. YMXR_DSITE leaves the test and the
; append out, and YMXR_ASITE the test and the write.

; A byte, a word or a long to the destination. A command of a byte has
; the byte as the high byte of its value word. Each sets the condition
; codes from the value, as the move it replaces does.
                .macro  PUTB    src,dst
                .if     YMXR_ASITE
                APB     \src,\dst
                .else
                .if     YMXR_BUFFERED&(1-YMXR_DSITE)
                btst    #0,ymxr_direct(pc)
                beq.s   .a\~
                move.b  \src,\dst
                bra.s   .x\~
.a\~:           move.w  #C_STB,(a6)+
                pea     \dst
                move.l  (sp)+,(a6)+
                move.b  \src,(a6)
                addq.l  #2,a6
.x\~:
                .else
                move.b  \src,\dst
                .endif
                .endif
                .endm
; A byte to an absolute short address, its operand without the .w: the
; command's address a long immediate.
                .macro  PUTBA   src,addr
                .if     YMXR_BUFFERED&(1-YMXR_DSITE)
                btst    #0,ymxr_direct(pc)
                beq.s   .a\~
                move.b  \src,\addr.w
                bra.s   .x\~
.a\~:           move.w  #C_STB,(a6)+
                move.l  #\addr,(a6)+
                move.b  \src,(a6)
                addq.l  #2,a6
.x\~:
                .else
                move.b  \src,\addr.w
                .endif
                .endm
                .macro  PUTW    src,dst
                .if     YMXR_ASITE
                APW     \src,\dst
                .else
                .if     YMXR_BUFFERED&(1-YMXR_DSITE)
                btst    #0,ymxr_direct(pc)
                beq.s   .a\~
                move.w  \src,\dst
                bra.s   .x\~
.a\~:           move.w  #C_STW,(a6)+
                pea     \dst
                move.l  (sp)+,(a6)+
                move.w  \src,(a6)+
.x\~:
                .else
                move.w  \src,\dst
                .endif
                .endif
                .endm
                .macro  PUTL    src,dst
                .if     YMXR_ASITE
                APL     \src,\dst
                .else
                .if     YMXR_BUFFERED&(1-YMXR_DSITE)
                btst    #0,ymxr_direct(pc)
                beq.s   .a\~
                move.l  \src,\dst
                bra.s   .x\~
.a\~:           move.w  #C_STL,(a6)+
                pea     \dst
                move.l  (sp)+,(a6)+
                move.l  \src,(a6)+
.x\~:
                .else
                move.l  \src,\dst
                .endif
                .endif
                .endm

; A place, a word or a long: in a buffered player the row the last C_ROW
; of the window read is added to it at play (C_PLACEW, C_PLACEL), and
; the play call adds the row itself in a frame it runs (buffer.S,
; ymxr_putpw).
                .macro  PUTPW   src,dst
                .if     YMXR_ASITE
                APPW    \src,\dst
                .else
                .if     YMXR_BUFFERED&(1-YMXR_DSITE)
                btst    #0,ymxr_direct(pc)
                beq.s   .a\~
                move.w  \src,-(sp)
                pea     \dst
                bsr.w   ymxr_putpw
                addq.l  #6,sp
                bra.s   .x\~
.a\~:           move.w  #C_PLACEW,(a6)+
                pea     \dst
                move.l  (sp)+,(a6)+
                move.w  \src,(a6)+
.x\~:
                .else
                move.w  \src,\dst
                .endif
                .endif
                .endm
                .macro  PUTPL   src,dst
                .if     YMXR_ASITE
                APPL    \src,\dst
                .else
                .if     YMXR_BUFFERED&(1-YMXR_DSITE)
                btst    #0,ymxr_direct(pc)
                beq.s   .a\~
                move.l  \src,-(sp)
                pea     \dst
                bsr.w   ymxr_putpl
                addq.l  #8,sp
                bra.s   .x\~
.a\~:           move.w  #C_PLACEL,(a6)+
                pea     \dst
                move.l  (sp)+,(a6)+
                move.l  \src,(a6)+
.x\~:
                .else
                move.l  \src,\dst
                .endif
                .endif
                .endm

; A timer stopped: its bits of the control register cleared, keep the
; other timer's (C_MODB, with an or of 0).
                .macro  STOPB   keep,addr
                .if     YMXR_BUFFERED
                btst    #0,ymxr_direct(pc)
                beq.s   .a\~
                andi.b  #\keep,\addr.w
                bra.s   .x\~
.a\~:           move.w  #C_MODB,(a6)+
                move.l  #\addr,(a6)+
                move.w  #\keep,(a6)+
.x\~:
                .else
                andi.b  #\keep,\addr.w
                .endif
                .endm

; A window at level 7, and its end. In a buffered player the advance
; leaves the status register as it is, since a host may call it in user
; mode, and the word of the level is reserved on the stack, so the stack is
; the same inside the window; the play call writes the level there in a
; frame it runs.
                .macro  LOCK
                .if     YMXR_BUFFERED&(1-YMXR_DSITE)
                subq.l  #2,sp
                btst    #0,ymxr_direct(pc)
                bne.s   .d\~
                move.w  #C_LOCK,(a6)+
                bra.s   .x\~
.d\~:           move.w  sr,(sp)
                ori.w   #$0700,sr
.x\~:
                .else
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                .endif
                .endm
                .macro  UNLOCK
                .if     YMXR_BUFFERED&(1-YMXR_DSITE)
                btst    #0,ymxr_direct(pc)
                bne.s   .d\~
                move.w  #C_UNLOCK,(a6)+
                bra.s   .x\~
.d\~:           bsr.w   ymxr_unlive
                move.w  (sp),sr
.x\~:           addq.l  #2,sp
                .else
                .if     YMXR_BUFFERED
                bsr.w   ymxr_unlive
                .endif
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

; The writes of a register block to the chip, a word from \from each,
; \sel the select register: 14 writes, the most a frame makes, each 6
; bytes, so a jump to 6 bytes a word before their end writes the block.
; d0 clobbered.
                .macro  YMWRITES from,sel
                .rept   14
                move.w  (\from)+,d0
                movep.w d0,0(\sel)
                .endr
                .endm

; A claim and a restore of the claim list in a buffered player: the
; claims bit set or cleared at the advance, and the hardware's writes a
; command the play call performs (buffer.S, KEEP and RESTORE), appended at
; ymxr_rw (buffer.S, ymxr_emitl), since a6 is the workspace here. a6 the
; workspace.
                .macro  QKEEP   i
                .if     YMXR_MAP&(1-YMXR_DEFER)
                clr.b   WS_RUNS+\i(a6)          ; the timer stopped
                .endif
                bset    #\i,WS_CLAIM+CL_CLAIMS(a6)
                move.l  #(C_KEEP<<16)|\i,-(sp)
                bsr.w   ymxr_emitl
                addq.l  #4,sp
                .endm
                .macro  QRESTORE i
                .if     YMXR_MAP&(1-YMXR_DEFER)
                clr.b   WS_RUNS+\i(a6)
                .endif
                bclr    #\i,WS_CLAIM+CL_CLAIMS(a6)
                beq.s   .no\~
                move.l  #(C_RESTORE<<16)|\i,-(sp)
                bsr.w   ymxr_emitl
                addq.l  #4,sp
.no\~:
                .endm

; The advance's appends, in a path the advance alone runs: a command and
; an address in a data register, the value after them the caller's
; (APAT); a byte, a word and a long (C_STB, C_STW, C_STL); and a place
; to which the row of C_ROW or C_CROW adds (C_PLACEW, C_PLACEL).
                .macro  APAT    code,addr
                move.w  #\code,(a6)+
                move.l  \addr,(a6)+
                .endm
                .macro  APB     src,dst
                move.w  #C_STB,(a6)+
                pea     \dst
                move.l  (sp)+,(a6)+
                move.b  \src,(a6)
                addq.l  #2,a6
                .endm
                .macro  APW     src,dst
                move.w  #C_STW,(a6)+
                pea     \dst
                move.l  (sp)+,(a6)+
                move.w  \src,(a6)+
                .endm
                .macro  APL     src,dst
                move.w  #C_STL,(a6)+
                pea     \dst
                move.l  (sp)+,(a6)+
                move.l  \src,(a6)+
                .endm
                .macro  APPW    src,dst
                move.w  #C_PLACEW,(a6)+
                pea     \dst
                move.l  (sp)+,(a6)+
                move.w  \src,(a6)+
                .endm
                .macro  APPL    src,dst
                move.w  #C_PLACEL,(a6)+
                pea     \dst
                move.l  (sp)+,(a6)+
                move.l  \src,(a6)+
                .endm

; The row the running handler is at, read at play (C_ROW): the handler,
; or the vector of its timer where the address is below $400, the
; exception vectors; its shape, a negative one a square's; the place at
; row 0 of its source; and R of the new source, or 0 for the row alone.
; The places written after it in the window add the row (PUTPW, PUTPL).
; The play call reads the row itself in a frame it runs (ymxr_putrow).
                .macro  ROWQ    where,shape,first,rows
                .if     YMXR_DSITE=0
                btst    #0,ymxr_direct(pc)
                bne.s   .d\~
                move.w  #C_ROW,(a6)+
                move.l  \where,(a6)+
                move.b  \shape,(a6)
                addq.l  #2,a6
                move.l  \first,(a6)+
                move.l  \rows,(a6)+
                bra.s   .x\~
.d\~:
                .endif
                move.l  \where,-(sp)
                move.b  \shape,-(sp)
                move.l  \first,-(sp)
                move.l  \rows,-(sp)
                bsr.w   ymxr_putrow
                lea     14(sp),sp
.x\~:
                .endm

; A square's row by the parity of the row C_ROW read: even, the first
; row; odd, the second (C_PICK).
                .macro  PICKQ   even,odd,dst
                .if     YMXR_DSITE=0
                btst    #0,ymxr_direct(pc)
                bne.s   .d\~
                move.w  #C_PICK,(a6)+
                pea     \dst
                move.l  (sp)+,(a6)+
                move.b  \even,(a6)
                addq.l  #2,a6
                move.b  \odd,(a6)
                addq.l  #2,a6
                bra.s   .x\~
.d\~:
                .endif
                move.b  \odd,-(sp)
                move.b  \even,-(sp)
                pea     \dst
                bsr.w   ymxr_putpick
                addq.l  #8,sp
.x\~:
                .endm

; A select into a control register two timers share: the register read,
; its bits of the other timer kept, the select or'ed in and the register
; written, at level 7 at play (C_MODB).
                .macro  SELQ    keep,sel,ctrl
                btst    #0,ymxr_direct(pc)
                bne.s   .d\~
                move.w  #C_MODB,(a6)+
                pea     \ctrl
                move.l  (sp)+,(a6)+
                move.b  \sel,(a6)+
                move.b  #\keep,(a6)+
                bra.s   .x\~
.d\~:           move.w  #\keep,-(sp)
                move.b  \sel,(sp)
                pea     \ctrl
                bsr.w   ymxr_putmod
                addq.l  #6,sp
.x\~:
                .endm
