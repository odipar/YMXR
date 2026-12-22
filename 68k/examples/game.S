; game.S - an example of a host that loads its tunes: one host player,
; ymxr-sndh -host, and host tunes, ymxr-bind -host (doc/BINARIES.md 7).
; The host loads the player once, finds a workspace, and loads a tune to
; any even address whenever it needs one. Then it calls these routines in
; supervisor mode:
;
;   game_tune   from the main loop: play the tune at a0 from its first row
;   game_frame  once a frame, from the VBL or from a timer
;   game_stop   from the main loop, before the program ends
;
; To change tunes with no gap for the disk, keep two buffers: load the
; next tune into the free one while game_frame plays the other, then call
; game_tune. The tune before has ended when it returns, and its buffer is
; free. The player reads a tune where it is, so the buffer of the tune
; that plays keeps its bytes until then.
;
; The player is one without -callbacks and -buffered, whose init reads
; a0 to a4 as well (BINARIES.md 7.1).
;
; Tunes that share source tables can have them in a resident bank, a file
; of ymxr-sndh -bank. The player and the tunes are then written with
; -useFILE, which names that file. The host loads the bank once, on a long,
; sets G_BANK to its address, and keeps it in memory while a tune plays.
;
; The variables, G_SIZE bytes, at a1 in each call. The host clears them,
; and sets the first two, and G_BANK where it has a bank, before the first
; call.
G_PLAYER        equ     0               ; long: the host player, on an even address
G_WORK          equ     4               ; long: the workspace, on a long, of
                                        ; the bytes at P_WORK of the player
G_PLAYS         equ     8               ; byte: -1 while a tune plays
G_BANK          equ     10              ; long: the resident bank
G_SIZE          equ     14

P_INIT          equ     0               ; the host player: its entries, and
P_EXIT          equ     4               ; the bytes of the workspace of the
P_PLAY          equ     8               ; largest tune it is made for
P_WORK          equ     20              ; (a later tune may need more:
                                        ; BINARIES.md 7.5)

MAGIC           equ     $594D5852       ; 'YMXR'

                bra.w   game_tune
                bra.w   game_frame
                bra.w   game_stop

; Play the host tune at a0. d0.l is 0 where it plays, and -1 where it is
; not a host tune, is packed for another reader, or has tables in a bank
; other than the one at G_BANK; no tune plays then.
; game_frame leaves the play call out until init has returned.
game_tune:      sf      G_PLAYS(a1)
                movem.l d1-d3/a0/a5-a6,-(sp)
                movea.l a0,a5                   ; the tune
                movea.l G_WORK(a1),a6           ; the workspace
                move.l  G_BANK(a1),d3           ; the bank, which a tune
                                                ; without its tables ignores
                move.l  #MAGIC,d1
                move.l  d1,d2
                movea.l G_PLAYER(a1),a0
                jsr     P_INIT(a0)
                movem.l (sp)+,d1-d3/a0/a5-a6
                tst.l   d0
                bne.s   .none
                st      G_PLAYS(a1)
.none:          rts

; One frame of the tune, where one plays. The core keeps every register;
; the interrupt that calls this saves a0 and a1 for it.
game_frame:     tst.b   G_PLAYS(a1)
                beq.s   .none
                movea.l G_PLAYER(a1),a0
                jsr     P_PLAY(a0)
.none:          rts

; The end of the tune: the voices are silent and each timer and vector is
; the host's again. a0 clobbered.
game_stop:      sf      G_PLAYS(a1)
                movea.l G_PLAYER(a1),a0
                jmp     P_EXIT(a0)
