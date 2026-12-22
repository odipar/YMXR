; YMXR_host.S - the entries of a host player: one player for tunes that a host
; loads at any address (doc/BINARIES.md 7). After this code come the core, its
; page area, the room, and one DTX reader. The tool that writes the file fills
; in the fields at 18 to 39 and the offset of the table in the core. The
; entries:
;
;   +0   init  a5 is a host tune, at an even address. a6 is the workspace,
;              at a multiple of four. d1.l and d2.l are both 'YMXR'. a0 to
;              a3 are the callbacks and a4 the header of the ring, if the
;              core uses them. On return, d0.l is 0 if the tune plays, and
;              otherwise -1. In a core with the ring, a0 is the address of
;              advance.
;   +4   exit
;   +8   play  one row of the tune
;
; Every other register is kept. If a tune is playing, init first exits that
; one, with the workspace of its init.

HT_VERSION      equ     4               ; the host tune (BINARIES.md 7.2):
HT_VARIANT      equ     6               ; its version, the reader it needs,
HT_UNIT         equ     7
HT_PERIOD       equ     8               ; the period of its table,
HT_NEAR         equ     12              ; the near part's bytes,
HT_TABLE        equ     16              ; the packed table's offset and the
HT_TRANS        equ     20              ; transformation block's, or 0
HT_MEMORY       equ     24              ; the tune's bytes of the workspace
HT_HEAD         equ     28              ; the near part, a bound tune's
                                        ; header, index, claims, cuts and
                                        ; sources
TF_IMAGE        equ     16              ; the bound tune's offsets of the
TF_TABLE        equ     20              ; reader, of the table from the
TF_TRANS        equ     24              ; reader, and of the block

RD_VARIANT      equ     16+3            ; the reader's format block (DTX,
RD_PERIOD       equ     16+14           ; abi.md 1)
RD_UNIT         equ     16+18

CORE_STATE      equ     24              ; the core's descriptor (YMXR_sndh.S)
CORE_WORK       equ     32

MAGIC_YMXR      equ     $594D5852
MAGIC_YMXT      equ     $594D5854

host:
                bra.w   init
                bra.w   core+4
                bra.w   core+8
                dc.b    'YMXH'
                dc.w    1
                dc.w    core-host
work:           dc.l    0               ; the workspace's bytes
room:           dc.l    0               ; the room's offset, and its bytes
room_bytes:     dc.l    0
reader:         dc.l    0               ; the reader's offset
fixed:          dc.l    0               ; the player's bytes of the workspace
table:          dc.w    1               ; the core's subtune table: one tune,
tune:           dc.l    0               ; written at init

init:
                cmp.l   #MAGIC_YMXR,d1
                bne     .none
                cmp.l   #MAGIC_YMXR,d2
                bne     .none
                bsr.w   core+4
                movem.l d0-d1/a0-a3,-(sp)
                cmp.l   #MAGIC_YMXT,(a5)
                bne     .bad
                cmp.w   #1,HT_VERSION(a5)
                bne     .bad
                lea     host(pc),a2
                movea.l a2,a1
                adda.l  reader(pc),a2
                move.b  RD_VARIANT(a2),d0
                cmp.b   HT_VARIANT(a5),d0
                bne     .bad
                move.b  RD_UNIT(a2),d0
                cmp.b   HT_UNIT(a5),d0
                bne     .bad
                move.l  fixed(pc),d0            ; the player's bytes and the
                add.l   HT_MEMORY(a5),d0        ; tune's, within the workspace
                cmp.l   work(pc),d0
                bhi     .bad
                move.w  HT_PERIOD(a5),RD_PERIOD(a2)

; Copies the near part into the room, within reach of the ticks. All its
; offsets are from its first byte, so the copy is a bound tune at any address.
; If the room is too small, the core reads the near part in the host tune, and
; its init tests the reach of each source.
                lea     HT_HEAD(a5),a0
                move.l  HT_NEAR(a5),d0
                cmp.l   room_bytes(pc),d0
                bhi.s   .place
                adda.l  room(pc),a1
                movea.l a1,a3
                lsr.l   #2,d0
.copy:          move.l  (a0)+,(a1)+
                subq.l  #1,d0
                bne.s   .copy
                movea.l a3,a0

; a0 is the near part and a2 the reader. This writes the three offsets that
; depend on where they are: those of the reader, the packed table and the
; transformation block.
.place:
                move.l  a2,d0
                sub.l   a0,d0
                move.l  d0,TF_IMAGE(a0)
                move.l  a5,d0
                add.l   HT_TABLE(a5),d0
                sub.l   a2,d0
                move.l  d0,TF_TABLE(a0)
                move.l  HT_TRANS(a5),d0
                beq.s   .unmapped
                add.l   a5,d0
                sub.l   a0,d0
                move.l  d0,TF_TRANS(a0)
.unmapped:
                lea     core(pc),a1
                lea     tune(pc),a3
                move.l  a0,d0
                sub.l   a1,d0
                move.l  d0,(a3)
                move.l  a6,d0
                sub.l   a1,d0
                move.l  d0,CORE_WORK(a1)
                movem.l (sp)+,d0-d1/a0-a3
                moveq   #1,d0
                bsr.w   core
                move.l  a1,-(sp)
                lea     core(pc),a1
                adda.w  CORE_STATE(a1),a1
                btst    #0,(a1)                 ; 1 while a tune plays
                movea.l (sp)+,a1
                beq.s   .none
                moveq   #0,d0
                rts
.bad:           movem.l (sp)+,d0-d1/a0-a3
.none:          moveq   #-1,d0
                rts
core:
