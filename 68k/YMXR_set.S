; YMXR_set.S - the front, code before the core in some SNDH files
; (doc/BINARIES.md 3.5). A set needs it if its tunes need one DTX reader at
; more than one period, or if they do not all fit within reach of the
; PC-relative ticks. The core follows this code.
;
; The entries and the descriptor are those of a core (2.2), with offsets from
; this front. A host, the clock (YMXR_clock.S) and the stub of a program can
; therefore use it like a core. The writer patches the descriptor and the
; offset of the room.
;
; Init first calls exit of the core. It finds the subtune in the table and
; writes its period into its reader. If the word before the tune is not 0, it
; copies the tune into the room. Then it calls init of the core.

TUNE_PERIOD     equ     -4              ; before a bound tune: the period of
TUNE_NEAR       equ     -2              ; its reader, and the longs init
                                        ; copies into the room, or 0
TF_VERSION      equ     4               ; the bound tune (BINARIES.md 1.2)
TF_SOURCES      equ     9
TF_IMAGE        equ     16
TF_TRANS        equ     24
RD_PERIOD       equ     16+14           ; the reader's format block (DTX,
                                        ; abi.md 1)
DTX_R           equ     4               ; a source table's rows, and its
DTX_C           equ     8               ; columns, a byte each
DTX_HEAD        equ     16

front:
                bra.w   init
                bra.w   core+4
                bra.w   core+8
                dc.b    'YMXS'
                dc.w    1
                dcb.b   10,0            ; 18 to 27, from the core
subtunes:       dc.l    0               ; 28, the table of the set
                dcb.b   10,0            ; 32 to 41
                dc.w    core-front      ; 42
room:           dc.l    0               ; 44, the room's offset, or 0
table:          dc.w    1               ; 48, the core's table: one tune,
tune:           dc.l    0               ; written at init

init:
                bsr.w   core+4
                movem.l d0-d4/a0-a4,-(sp)
                lea     front(pc),a0
                movea.l a0,a1
                movea.l a0,a3
                adda.l  subtunes(pc),a1
                subq.w  #1,d0
                cmp.w   (a1)+,d0
                bcs.s   .known
                moveq   #0,d0
.known:         lsl.w   #2,d0
                adda.l  0(a1,d0.w),a0           ; the bound tune
                movea.l a0,a2
                adda.l  TF_IMAGE(a0),a2
                move.w  TUNE_PERIOD(a0),RD_PERIOD(a2)
                moveq   #0,d0
                move.w  TUNE_NEAR(a0),d0
                beq.s   .place

; Copies the tune into the room: its longs, and after them each table of a
; source that it shares with other subtunes. The offsets to the reader and to
; the transformation block then change by d2, the address of the tune in the
; file minus that of the room.
                adda.l  room(pc),a3
                movea.l a3,a4
                movea.l a0,a1
                move.l  a0,d2
                sub.l   a3,d2
                move.l  d0,d3
                lsl.l   #2,d3                   ; the bytes of the tune
                bsr.s   .copy
                add.l   d2,TF_IMAGE(a4)
                lea     TF_TRANS(a4),a2         ; the index of versions 7
                move.w  TF_VERSION(a4),d0       ; to 9, and in 10 and 11
                sub.w   #9,d0                   ; the block's offset or 0
                ble.s   .index
                tst.l   (a2)
                beq.s   .none
                add.l   d2,(a2)
.none:          lsl.w   #2,d0
                adda.w  d0,a2                   ; the index at 28 or 32
.index:         moveq   #0,d4
                move.b  TF_SOURCES(a4),d4
                bra.s   .next
.source:        move.l  (a2)+,d1
                bclr    #31,d1                  ; a counted source
                cmp.l   d3,d1
                bcs.s   .next                   ; in the bytes copied
                lea     0(a0,d1.l),a1
                move.l  a3,d0
                sub.l   a4,d0
                sub.l   d1,d0
                add.l   d0,-4(a2)               ; bit 31 keeps its value
                moveq   #1,d0                   ; each column on a word
                add.w   DTX_R+2(a1),d0
                bclr    #0,d0
                mulu    DTX_C(a1),d0
                add.l   #DTX_HEAD+3,d0
                lsr.l   #2,d0
                bsr.s   .copy
.next:          dbra    d4,.source
                movea.l a4,a0

.place:         lea     core(pc),a1
                suba.l  a1,a0
                lea     tune(pc),a1
                move.l  a0,(a1)
                movem.l (sp)+,d0-d4/a0-a4
                move.l  d0,-(sp)
                moveq   #1,d0
                bsr.s   core
                move.l  (sp)+,d0
                rts

; .copy: copies d0 longs from a1 to a3. Both then point after the copied
; longs.
.copy:          move.l  (a1)+,(a3)+
                subq.l  #1,d0
                bne.s   .copy
                rts
core:
