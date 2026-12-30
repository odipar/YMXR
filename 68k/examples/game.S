; game.S - an example of a host that loads its tunes. It uses one host player,
; made with ymxr-sndh -host, and host tunes, made with ymxr-bind -host
; (doc/BINARIES.md 7). The host loads the player once and reserves a
; workspace. It loads a tune to any even address when it needs one. Then it
; calls these routines in supervisor mode:
;
;   game_tune   from the main loop: play the tune at a0 from its first row
;   game_frame  once a frame, from the VBL or from a timer
;   game_stop   from the main loop, before the program ends
;
; To change tunes without a gap while the disk is read, use two buffers. Load
; the next tune into the free one while game_frame plays the other, and then
; call game_tune. When that returns, the previous tune has ended and its
; buffer is free. The player reads a tune at the address where it was loaded,
; so do not change the buffer of a playing tune before that.
;
; The player must be made without -callbacks and without -buffered. With
; -callbacks, init also reads a0 to a3, and with -buffered a4 (BINARIES.md
; 7.3).
;
; Source tables that several tunes share can be in a resident bank, a file
; that ymxr-sndh -bank writes. Then make the player and the tunes with
; -useFILE, in which FILE is that bank. The host loads the bank once, at a
; multiple of four, and sets G_BANK to its address. The bank must stay in
; memory while a tune plays.
;
; In each call a1 is the address of the variables, G_SIZE bytes. Before the
; first call, the host clears them and sets the first two. If it has a bank it
; also sets G_BANK.
G_PLAYER        equ     0               ; long: the host player, on an even address
G_WORK          equ     4               ; long: the workspace, a multiple of 4.
                                        ; Its size is at P_WORK in the player
G_PLAYS         equ     8               ; byte: -1 while a tune plays
G_BANK          equ     10              ; long: the resident bank
G_SIZE          equ     14

P_INIT          equ     0               ; the host player: its three entries
P_EXIT          equ     4
P_PLAY          equ     8
P_WORK          equ     20              ; the size of the workspace for the
                                        ; largest tune it was made for. A later
                                        ; tune can need more (BINARIES.md 7.5)

MAGIC           equ     $594D5852       ; 'YMXR'

                bra.w   game_tune
                bra.w   game_frame
                bra.w   game_stop

; game_tune: plays the host tune at a0. On return d0.l is 0 if it plays. It is
; -1 if init cannot play it, and then no tune plays. The tune can, for example,
; be of another release than the player, be packed for another reader, need more
; workspace, or have tables in another bank than the one at G_BANK (BINARIES.md
; 7.4). game_frame does not call play until init has returned.
game_tune:      sf      G_PLAYS(a1)
                movem.l d1-d3/a0/a5-a6,-(sp)
                movea.l a0,a5                   ; the tune
                movea.l G_WORK(a1),a6           ; the workspace
                move.l  G_BANK(a1),d3           ; the bank. Init only reads
                                                ; it for a tune that uses it
                move.l  #MAGIC,d1
                move.l  d1,d2
                movea.l G_PLAYER(a1),a0
                jsr     P_INIT(a0)
                movem.l (sp)+,d1-d3/a0/a5-a6
                tst.l   d0
                bne.s   .none
                st      G_PLAYS(a1)
.none:          rts

; game_frame: plays one frame of the tune, if one plays. The core keeps every
; register. This routine uses a0 and a1, so the interrupt that calls it saves
; those. A handler of an MFP timer also lowers the interrupt level to 5 before
; the call (BINARIES.md 5.2).
game_frame:     tst.b   G_PLAYS(a1)
                beq.s   .none
                movea.l G_PLAYER(a1),a0
                jsr     P_PLAY(a0)
.none:          rts

; game_stop: ends the tune. The voices are silent, and the host has each timer
; and vector back. a0 is clobbered.
game_stop:      sf      G_PLAYS(a1)
                movea.l G_PLAYER(a1),a0
                jmp     P_EXIT(a0)
