; YMXR_host.S - the entries of a host player: one player for tunes a host
; loads at any address (doc/BINARIES.md 7). The core follows this code,
; then its page area, the room and one DTX reader. The writer patches the
; fields at 18 to 39 and the core's table offset. Entries:
;
;   +0   init  a5 a host tune, on an even address; a6 the workspace, on a
;              long; d1.l and d2.l both 'YMXR'. a0 to a3 are the callbacks
;              and a4 the ring's header where the core reads them. d0.l is
;              0 where the tune plays and -1 otherwise, and a0 the address
;              of the advance in a core with the ring.
;   +4   exit
;   +8   play  one tune row
;
; Every other register keeps its value. An init while a tune plays exits
; that tune first, through the workspace of its init.
;
; YMXR_BANK=1 assembles the front of a player with a resident bank, the
; source tables several tunes share (issue 543). Init then reads the
; address of the bank in d3.l, on a long, for a host tune of version 2,
; whose header is 40 bytes. The list after the near part of that tune has
; two longs a bank table: the entry of the source index, from the near
; part, and the table's offset in the bank.

                .if     ^^defined YMXR_BANK
                .else
YMXR_BANK       equ     0
                .endif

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
                .if     YMXR_BANK
HT_BANK         equ     28              ; version 2: the id of the bank,
HT_ROOM         equ     32              ; the near part's bytes with the
                                        ; bank tables of the tune,
HT_LISTED       equ     36              ; and the entries of the list
HT_HEAD2        equ     40

BK_VERSION      equ     4               ; the bank: its version, a word,
BK_ID           equ     8               ; and its id

DTX_R           equ     4               ; a source table's rows, and its
DTX_C           equ     8               ; columns, a byte each
DTX_HEAD        equ     16
MAGIC_YMXI      equ     $594D5849
                .endif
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
                .if     YMXR_BANK
                movem.l d0-d4/a0-a4,-(sp)
                .else
                movem.l d0-d1/a0-a3,-(sp)
                .endif
                cmp.l   #MAGIC_YMXT,(a5)
                bne     .bad
                .if     YMXR_BANK
                move.w  HT_VERSION(a5),d0
                subq.w  #1,d0                   ; version 1, or 2 with a bank
                cmp.w   #1,d0
                bhi     .bad
                .else
                cmp.w   #1,HT_VERSION(a5)
                bne     .bad
                .endif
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

; The near part copied into the room, within reach of the ticks. Each of
; its offsets counts from its first byte, so the copy is a bound tune at
; any address. Where the room is smaller the core reads the near part in
; the host tune, and its init tests the reach of each source.
                .if     YMXR_BANK
                lea     HT_HEAD(a5),a0
                move.l  HT_NEAR(a5),d0
                move.l  d0,d1                   ; the bytes it needs of the
                moveq   #0,d2                   ; room, and the bank tables
                cmp.w   #1,HT_VERSION(a5)
                beq.s   .sized
                movea.l d3,a3
                cmp.l   #MAGIC_YMXI,(a3)
                bne     .bad
                cmp.w   #1,BK_VERSION(a3)
                bne     .bad
                move.l  BK_ID(a3),d1
                cmp.l   HT_BANK(a5),d1
                bne     .bad
                lea     HT_HEAD2(a5),a0
                move.l  HT_ROOM(a5),d1
                move.l  HT_LISTED(a5),d2
.sized:         lea     0(a0,d0.l),a4           ; the list
                moveq   #-1,d4                  ; -1 in the host tune
                cmp.l   room_bytes(pc),d1
                bhi.s   .banked
                moveq   #0,d4                   ; 0 in the room
                adda.l  room(pc),a1
                move.l  a1,-(sp)
                lsr.l   #2,d0
                bsr.s   .longs
                movea.l (sp)+,a0

; Each entry of the index that has a bank table: its offset, from the near
; part to the table in the bank, or to a copy past the near part in the
; room. Bit 31 of the entry keeps its value, so a second init of the same
; host tune writes the same entries. a0 the near part, a1 the end of it in
; the room.
.banked:        bra.s   .next
.entry:         move.l  (a4)+,d1
                movea.l (a4)+,a3
                adda.l  d3,a3
                move.l  a3,d0
                tst.w   d4
                bne.s   .from
                move.l  a1,d0
.from:          sub.l   a0,d0
                bclr    #31,d0
                tst.b   0(a0,d1.l)              ; a counted source
                bpl.s   .write
                bset    #31,d0
.write:         move.l  d0,0(a0,d1.l)
                tst.w   d4
                bne.s   .next
                moveq   #1,d0                   ; the table's longs, each
                add.w   DTX_R+2(a3),d0          ; column on a word
                bclr    #0,d0
                mulu    DTX_C(a3),d0
                add.l   #DTX_HEAD+3,d0
                lsr.l   #2,d0
                move.l  a0,-(sp)
                movea.l a3,a0
                bsr.s   .longs
                movea.l (sp)+,a0
.next:          subq.l  #1,d2
                bcc.s   .entry
                bra.s   .place

; d0 longs from a0 to a1, both past them after it.
.longs:         move.l  (a0)+,(a1)+
                subq.l  #1,d0
                bne.s   .longs
                rts
                .else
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
                .endif

; a0 the near part, a2 the reader: the three offsets between them, the
; packed table and the transformation block.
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
                .if     YMXR_BANK
                movem.l (sp)+,d0-d4/a0-a4
                .else
                movem.l (sp)+,d0-d1/a0-a3
                .endif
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
                .if     YMXR_BANK
.bad:           movem.l (sp)+,d0-d4/a0-a4
                .else
.bad:           movem.l (sp)+,d0-d1/a0-a3
                .endif
.none:          moveq   #-1,d0
                rts
core:
