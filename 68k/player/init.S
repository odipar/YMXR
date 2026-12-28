; init.S - YMXR_init, and the routines with which it measures the distance to
; a source, patches a read site and links a handler.

; AIM: writes the displacement of a branch from the head of an effect to code
; in another piece of that effect. a1 is the head, and \at the offset of the
; word in it. The displacement is that within the piece, \disp, plus the
; distance from the end of the head to that piece, which is at \res in the
; record of the effect at a2 (start.S). d4 is clobbered.
                .macro  AIM     disp,at,res
                move.w  #\disp,d4
                add.w   \res(a2),d4
                move.w  d4,\at(a1)
                .endm

; LEVEL: writes the instruction that lowers the interrupt level to \to. With
; callbacks it is in ymxr_level, because init can replace it by two nops.
                .macro  LEVEL   to
                .if     YMXR_CALLBACKS
                move.l  ymxr_level(pc),\to
                .else
                move.l  #DROPW,\to
                .endif
                .endm

; ENDS3: writes the ends of a handler with a place, of kind \p, for effect 3 -
; d2 (ymxr_ends3, ymxr_tail3). In a buffered core with deferred starts, the
; end of a pass is only in the general handler (ticks.S, PASSEND).
                .macro  ENDS3   p
                .if     YMXR_CALLBACKS&((YMXR_BUFFERED&YMXR_DEFER)=0)
                bsr     ymxr_ends3
                dc.w    \{p}_X2,\{p}_X3,0
                .endif
                .if     YMXR_NEST|YMXR_CALLBACKS
                bsr     ymxr_tail3
                dc.w    \{p}_SR
                .endif
                .endm

YMXR_init:
                cmp.l   #YMXR_MAGIC,(a0)
                bne     .bad
                move.w  TF_VERSION(a0),d0               ; version 7 to 9, and
                .if     YMXR_MAP                        ; with a mapping 10
                subq.w  #7,d0                           ; and 11 (SPEC.md
                cmp.w   #4,d0                           ; 3.3.5)
                .else
                .if     YMXR_ARRAYS
                subq.w  #7,d0
                cmp.w   #5,d0                   ; version 12, with arrays
                beq.s   .arrays
                cmp.w   #2,d0
                .else
                subq.w  #YMXR_VERSION-2,d0
                cmp.w   #2,d0
                .endif
                .endif
                bhi     .bad
                .if     YMXR_ARRAYS
.arrays:
                .endif
                move.l  a6,-(sp)
                .if     YMXR_MAP
                move.l  a2,-(sp)                ; the page area (5.1)
                .endif
                .if     YMXR_BUFFERED
                move.l  a3,-(sp)                ; the ring's header, or 0
                .endif
                movea.l a1,a6
                move.l  a0,WS_TUNE(a6)
                movea.l a0,a2
                adda.l  TF_IMAGE(a0),a2
                move.l  a2,WS_IMAGE(a6)
                move.b  TF_EFFECTS(a0),WS_EFFECTS(a6)
                .if     YMXR_DEFER=0
                btst    #4,WS_EFFECTS(a6)       ; a tune that defers a start
                bne     .bad6                   ; needs a core with them
                .endif
                .if     YMXR_MAP=0
; A tune that copies from frame needs the core with the lookup (3.1.7), and so
; the block copy. A link only keeps that block for a song that copies from
; frame, and links such a song on that core (doc/LINKER.md).
                PIECE   copy_5
                tst.b   WS_EFFECTS(a6)
                bmi     .bad6
                ENDPIECE copy_5
                .endif
                .if     YMXR_BUFFERED|YMXR_MAP
; For a sync, instructions of the register steps are put back here, before the
; read sites are written. This is in the block sync, which a link keeps for a
; song that syncs a voice (sync.S, doc/LINKER.md).
                PIECE   sync_1
                bsr     ymxr_syncfix
                ENDPIECE sync_1
                .endif
                .if     YMXR_MAP
; Where the transformations are in the bound tune (BINARIES.md 1.2):
;
; - Version 10 has the signed offset of the transformation block at 24, and
;   the source index at 28.
; - Version 11 has the block at 24, or 0 if the tune does not map a value, the
;   cut index at 28 and the source index at 32.
; - Earlier versions do not have a block. Their pointer is 0, and they use the
;   identity.
;
; Bit 5 of the effects byte is set if there are mapping columns, and bit 6 if
; there are cut columns, only in version 11 (SPEC.md 3.3.5).
                moveq   #0,d1
                subq.w  #3,d0                   ; the version less 10
                bmi.s   .v9
                beq.s   .block
                tst.l   TF_TRANS(a0)
                beq.s   .v9
.block:         move.l  a0,d1
                add.l   TF_TRANS(a0),d1
.v9:            move.l  d1,WS_TRANS(a6)
                btst    #5,WS_EFFECTS(a6)
                beq.s   .v10
                tst.l   d1
                beq     .bad6
.v10:           btst    #6,WS_EFFECTS(a6)       ; bit 6 in version 11, and
                beq.s   .uncut                  ; clear in every other
                subq.w  #1,d0
                bne     .bad6
                bra.s   .cut
.uncut:         subq.w  #1,d0
                beq     .bad6
.cut:
                .endif
                cmp.b   #3,IM_VARIANT(a2)       ; a DTX3 to DTX7 image, 3 or
                bcs     .bad6                   ; more: its rows come round
; The table to read. An image can have more than one table: subtunes for which
; the fixed parts of the image are the same share one image, so that its code
; is in the file once, and each bound tune has the offset of the table that it
; uses (DTX abi.md 1). R and RR are therefore read from the header of that
; table (DTX SPEC.md 1). The metadata call would return those of the first
; table.
                movea.l a2,a1
                adda.l  TF_TABLE(a0),a1
                move.l  DT_ROWS(a1),d0
                move.l  DT_REPEAT(a1),d2
                move.l  d0,WS_R(a6)
                move.l  d0,WS_ROWS(a6)
                move.l  d2,WS_RR(a6)
                lea     WS_STATE(a6),a6         ; the block, in a6 (DTX,
                jsr     IM_INIT(a2)             ; abi.md 2); a1 the table's
                lea     -WS_STATE(a6),a6        ; header, and the workspace
                                                ; back at a fixed offset of it

; Init resolves every source once, so that a start only has to read two longs:
; the first row, and the loop cell. The loop cell is
;
; - the address of row RR, if the source repeats
; - 0, if it plays once
; - -1 for two rows that repeat from row 0, and -2 for one row that repeats.
;   These two have separate handlers. With SQ_ROWS, the first long of a source
;   with -1 is its two rows instead, in the form in which a start writes them:
;   row 1, 1, row 0, 0.
; - -3 to -7 for a source of several columns or a counted source. Its loop
;   cell is then in the second table, WS_WIDE.
                movea.l WS_TUNE(a6),a1
                moveq   #0,d1
                moveq   #0,d5                   ; bit 0 a square among the
                move.b  TF_SOURCES(a1),d1       ; sources, bit 1 one row
                subq.w  #1,d1
                bmi     .resolved
; This loop is in the block that a link keeps for a song with effects, like
; the rest of the work for effects in init. A song without effects does not
; start a source (doc/LINKER.md).
                PIECE   effects_1
                lea     WS_SOURCES(a6),a4
                moveq   #0,d4
                .if     YMXR_MAP
                move.w  TF_VERSION(a1),d4       ; the index at 28 in version
                sub.w   #9,d4                   ; 10, and at 32 in 11
                bgt.s   .later
                moveq   #0,d4
.later:         lsl.w   #2,d4
                .endif
.source:        movea.l a1,a3
                move.l  TF_INDEX(a3,d4.w),d0
                add.l   d0,d0                   ; bit 31 of the entry: a counted
                scs     d3                      ; source, with 8-bit values
                asr.l   #1,d0                   ; bits 30 to 0 are signed, since
                                                ; the table can be before the
                                                ; tune (BINARIES.md 7.7)
                adda.l  d0,a3                   ; the source's DTX1 table
                .if     YMXR_ARRAYS
                cmp.l   #ARRAY_MAGIC,(a3)
                beq.w   .array
                .endif
                lea     DT_PAYLOAD(a3),a5       ; its first row
                move.l  a5,(a4)+
                .if     YMXR_PCREL
                bsr.w   ymxr_inreach
                bcs     .bad6
                .endif
                move.l  DT_ROWS(a3),d2          ; R
                move.l  DT_REPEAT(a3),d0
                sub.l   d2,d0                   ; 0 where it plays once
                beq.s   .kind
                add.l   d2,d0
                add.l   a5,d0                   ; row RR, the loop cell
.kind:          tst.b   d3
                bne.s   .counted
                cmp.w   #1,DT_COLUMNS(a3)       ; a source of several columns
                bne.s   .several                ; runs the handler its columns
                cmp.l   a5,d0                   ; pick, at any rows; and a
                bne.s   .cell                   ; source of one column
                subq.l  #3,d2                   ; repeating to row 0 of one
                bcc.s   .cell                   ; row or of two has a
                move.l  d2,d0                   ; separate handler: -2 and
                not.l   d2                      ; bit 1, or -1 and bit 0
                bset    d2,d5
                .if     SQ_ROWS
                tst.w   d2
                bne.s   .cell
                clr.l   -(a4)
                move.b  1(a5),(a4)+             ; row 1
                addq.b  #1,(a4)+                ; and its number (SQ_ROW)
                move.b  (a5),(a4)+              ; row 0
                addq.w  #1,a4
                .endif
                bra.s   .cell
; A counted source of one column uses all bits of its byte, so its rows do not
; have a marker. R and its loop cell are in the second table. Its tag, -5,
; sends a start to the routine for several columns, which tests the tag.
;
; A counted source of several columns also has the distance between two
; columns there (SPEC.md 3.1.6).
.counted:       move.l  d0,WS_WIDE-WS_SOURCES-4(a4)
                cmp.w   #1,DT_COLUMNS(a3)       ; a counted source of several
                bne.s   .ccolumns               ; columns
                move.w  d2,WS_WIDE-WS_SOURCES(a4)   ; R, a pass through it
                moveq   #-5,d0
                bra.s   .tagged
.ccolumns:      move.w  d2,WS_WIDE-WS_SOURCES+2(a4) ; R, beside the stride
                moveq   #-6,d0                  ; counted, two columns
                cmp.w   #2,DT_COLUMNS(a3)
                beq.s   .stride
                moveq   #-7,d0                  ; counted, three columns
                bra.s   .stride
; A source of several columns. Its loop cell and the distance between two
; columns are in the second table, and the tag sends a start to the handler
; for its number of columns.
.several:       move.l  d0,WS_WIDE-WS_SOURCES-4(a4)
                moveq   #-3,d0                  ; two columns
                cmp.w   #2,DT_COLUMNS(a3)
                beq.s   .stride
                moveq   #-4,d0                  ; three
.stride:        addq.l  #1,d2                   ; DTX1 pads a column to a word
                and.w   #$FFFE,d2               ; (DTX, SPEC.md 2.2)
                move.w  d2,WS_WIDE-WS_SOURCES(a4)
.tagged:        bset    #2,d5
.cell:          move.l  d0,(a4)+
                addq.w  #4,d4
                dbra    d1,.source
                .if     YMXR_ARRAYS
                bra.w   .listed
; An array of sources. A start needs its first column, the distance from the
; handlers of the player to those in the room of the array (0 for an array
; without a room), its rows, the bytes of a column if a member has three, and
; the tag. The tag is negative, as that of a source of several columns, and its
; low word is not. Every row must be within reach of the handlers. init returns
; -1 if one is not.
.array:         movea.l a3,a5
                adda.l  AR_FIRST(a3),a5
                lea     -TW2_PTR1(a5),a5
                move.l  a5,(a4)+
                moveq   #0,d2
                clr.l   WS_WIDE-WS_SOURCES-4(a4)
                move.l  #4*RN_SIZE,d3
                lea     ymxr_per0(pc),a5
                cmp.b   #1,AR_COLUMNS(a3)       ; a first column and a list of
                beq.s   .room                   ; runs
                cmp.b   #3,AR_COLUMNS(a3)
                bne.s   .pairs
                move.b  AR_SHIFT(a3),d3
                bset    d3,d2
                lea     ymxr_three0(pc),a5
                move.l  #4*TW3_SIZE,d3          ; the bytes of the handlers
                bra.s   .handlers
.pairs:         move.l  #ARRAY_ROOM,d3
                lea     ymxr_two0(pc),a5
.room:          move.l  AR_ROOM(a3),d0
                beq.s   .handlers
                add.l   a3,d0
                sub.l   a5,d0
                move.l  d0,WS_WIDE-WS_SOURCES-4(a4)
                adda.l  d0,a5
.handlers:      move.l  AR_HIGH(a3),d0
                add.l   a3,d0
                sub.l   a5,d0
                cmp.l   #32767,d0
                bgt     .bad6
                move.l  AR_LOW(a3),d0
                add.l   a3,d0
                sub.l   a5,d0
                sub.l   d3,d0
                cmp.l   #-32768,d0
                blt     .bad6
                move.w  d2,WS_WIDE-WS_SOURCES+2(a4)
                moveq   #0,d0
                move.b  AR_ROWS(a3),d0
                move.w  d0,WS_WIDE-WS_SOURCES(a4)
                move.w  #$8000,d0
                move.b  AR_SHIFT(a3),d0
                swap    d0
                move.w  #SHAPE_ARRAY<<8,d0
                move.b  AR_CLASS(a3),d0
                cmp.b   #1,AR_COLUMNS(a3)
                bne.s   .columned
                bset    #9,d0                   ; a list of runs, in the shape
.columned:      tst.w   d2
                beq.w   .tagged
                bset    #8,d0                   ; three columns, in the shape
                bra.w   .tagged
.listed:
                .endif
                ENDPIECE effects_1
                .if     YMXR_LOOPS
; A short loop gets the tag of a square, -1: a source of one column with a
; marker that repeats from row 0, with 3 to 16 rows. The start of an effect
; compares the number of its rows with that of the handlers of the effect
; (LP_MOST). A tune with cuts keeps its loop cells, because the code for a cut
; reads the tag -1 as that of two rows.
;
; With SQ_ROWS, the loop above has replaced the address of a square by its two
; rows. The start of a short loop reads the address, so it is calculated again.
                PIECE   loop_1
                move.w  ymxr_k_four(pc),d0
                beq.s   .unshaped
                .if     YMXR_MAP
                btst    #6,WS_EFFECTS(a6)
                bne.s   .unshaped
                .endif
                lea     WS_SOURCES(a6),a4
                .if     SQ_ROWS
                lea     TF_INDEX(a1),a2
                .endif
                moveq   #0,d1
                move.b  TF_SOURCES(a1),d1       ; 1 or more
                moveq   #16,d3
.shape:         movea.l (a4)+,a3                ; its first row
                .if     SQ_ROWS
                move.l  (a2)+,d0                ; as above
                addq.l  #1,(a4)
                bne.s   .keep
                add.l   d0,d0
                asr.l   #1,d0
                lea     DT_PAYLOAD(a1,d0.l),a3
                move.l  a3,-4(a4)
.keep:          subq.l  #1,(a4)
                .endif
                cmpa.l  (a4)+,a3                ; and row RR, if it repeats
                bne.s   .shaped
                cmp.l   DT_ROWS-DT_PAYLOAD(a3),d3
                bcs.s   .shaped
                moveq   #-1,d0
                move.l  d0,-4(a4)
                bset    #0,d5
.shaped:        subq.w  #1,d1
                bne.s   .shape
.unshaped:
                ENDPIECE loop_1
                .endif
.resolved:
                .if     YMXR_MAP
; For a tune that copies from frame: copy from frame becomes source S, and the
; start for several columns is aimed at ymxr_copywide (copy.S).
                PIECE   copy_1
                bsr     ymxr_copyinit
                ENDPIECE copy_1
                .endif

; The reads of the row, as the column map of the table defines them (DTX,
; abi.md 2 and SPEC.md 2.4). A live column is read from the ring of its slot,
; slot times the stride after the pointer. For a constant column the read
; becomes an immediate with its value.
;
; The stride of a DTX7 table is that of the reader, which has it in its format
; block (DTX, abi.md 1): 256, or 128 with two rings a page. The stride of the
; other tables is N. It comes from the table, because the tables of a set can
; have different rings and one reader.
;
; Init writes every read completely, because a set uses one loaded copy for
; all of its subtunes, and a column that is live in one can be constant in
; another. A linked player only has the code for the effects of its song, so
; the reads of the others are skipped (ymxr_kept).
                movea.l WS_IMAGE(a6),a0
                move.l  IM_STRIDE(a0),d3        ; the stride for DTX7
                adda.l  TF_TABLE(a1),a0
                lea     DT_PAYLOAD(a0),a0       ; the table's payload
                cmp.b   #7,DT_VARIANT-DT_PAYLOAD(a0)
                beq.s   .strided
                moveq   #0,d3
                move.w  (a0),d3                 ; N, for the others
.strided:
                lea     ymxr_reads(pc),a3
                lea     ymxr_frame(pc),a4
                moveq   #0,d1
                moveq   #30-1,d2
.patch:         move.w  (a3)+,d4
                move.w  d1,d0
                bsr     ymxr_kept
                beq.s   .apart
                move.w  d1,d0
                bsr     ymxr_col
.apart:         addq.w  #1,d1
                dbra    d2,.patch
                lea     ymxr_sites(pc),a3
                moveq   #(ymxr_sites_end-ymxr_sites)/4-1,d2
.site:          move.w  (a3)+,d4
                move.w  (a3)+,d1
                move.w  d1,d0
                bsr     ymxr_kept
                beq.s   .away
                move.w  d1,d0
                and.w   #$FF,d0
                .if     YMXR_MAP
                bsr     ymxr_xcol
                .endif
                bsr     ymxr_col
.away:          dbra    d2,.site
; The branches past the steps of the envelope, for a tune that never sets it
; (play.S).
                bsr     ymxr_envinit
                .if     HEADS
; A link can find in the rows of its tunes that an effect needs fewer tests
; (tables.S, ymxr_k_target). This loop then copies a shorter head over that of
; the effect (play.S, ymxr_head2). It also writes the reads of the new head,
; and its branch to _done, which goes to the same place as the branch after the
; write of a count. d5 has the kinds of the sources and must keep its value.
                PIECE   effects_12
                lea     ymxr_overs(pc),a2
                moveq   #3,d2
.test:          move.w  (a2)+,d1                ; the head, from ymxr_frame
                btst    d2,ymxr_k_effect+1(pc)
                beq.s   .tested
                btst    d2,ymxr_k_target+1(pc)
                bne.s   .tested
                lea     ymxr_head2(pc),a3
                btst    d2,ymxr_k_control+1(pc)
                bne.s   .shorter
                lea     ymxr_head1(pc),a3
                btst    d2,ymxr_k_count+1(pc)
                bne.s   .shorter
                lea     ymxr_head0(pc),a3
.shorter:       movea.l a3,a1
                lea     (a4,d1.w),a5
                moveq   #HEAD_SIZE/2-1,d4
.word:          move.w  (a1)+,(a5)+
                dbra    d4,.word
                move.w  LEFT_AT-HEAD_SIZE(a5),d4
                moveq   #0,d0
                move.b  -(a3),d0                ; the branch to _done
                sub.w   d0,d4
                add.w   #LEFT_AT,d4
                move.w  d4,-HEAD_SIZE(a5,d0.w)
.column:        moveq   #0,d0
                move.b  -(a3),d0                ; a column of effect 0, or 0
                beq.s   .tested
                move.w  d2,d4
                .if     YMXR_MAP
                cmp.w   #30,d0                  ; one mapping column for each
                beq.s   .mapping                ; effect, and four others
                .endif
                add.w   d4,d4
                add.w   d4,d4
.mapping:       add.w   d4,d0
                moveq   #0,d4
                move.b  -(a3),d4                ; its operand in the head
                add.w   d1,d4
                bsr     ymxr_col
                bra.s   .column
.tested:        dbra    d2,.test
                ENDPIECE effects_12
                .endif
                .if     YMXR_MAP
; The same for the register steps of copy from frame, and the branch to them
; (play.S).
                PIECE   copy_2
                bsr     ymxr_copysites
                ENDPIECE copy_2
                .endif
; The same for the sync: its frame values, its reads, and for a tune that
; syncs a voice the branch to its register steps (sync.S).
                PIECE   sync_2
                bsr     ymxr_syncinit
                ENDPIECE sync_2
; The start for several columns of each effect: aimed at the code for the sync
; targets in a tune that syncs, and otherwise back (sync.S).
                PIECE   synced_3
                bsr     ymxr_syncaim
                ENDPIECE synced_3

                PIECE   effects_3
                .if     YMXR_NEST
; d3 is the highest effect of the tune, the one with the highest priority. The
; MFP has the four timers in the order of effects 0, 2, 3 and 1. No timer of
; the tune can interrupt a tick of the highest effect, so these ticks do not
; lower the interrupt level. The ticks of every other effect do.
;
; ymxr_tail writes the end of a handler with or without that instruction.
; Init writes every handler for every subtune, because another subtune of the
; set can have another highest effect. For a timer that the tune does not use
; it does not matter, since its handlers do not run.
;
; In two cases d3 is -1, and the end of every handler has the instruction:
;
; - A handler of the host has interrupted a tick of that effect, after the
;   level was lowered, and calls init for another subtune. The tick goes on
;   in the end of its handler, which therefore has to stay at the same
;   address. The timer is then still in service. If the end of interrupt is
;   already done, the tick goes on at an rte, which a shorter end leaves
;   there.
; - The effect has a callback, which can be long (BINARIES.md 2.11).
                moveq   #0,d3
                moveq   #5,d1                   ; the bit of its timer in the
                lea     MFP_ISRA.w,a0           ; in-service register
                move.b  WS_EFFECTS(a6),d0
                btst    d3,d0
                bne.s   .first
                moveq   #2,d3
                moveq   #0,d1
                btst    d3,d0
                bne.s   .first
                addq.w  #2,a0                   ; ISRB
                moveq   #3,d3
                moveq   #5,d1
                btst    d3,d0
                bne.s   .first
                moveq   #1,d3
                moveq   #4,d1
.first:         btst    d1,(a0)
                .if     YMXR_CALLBACKS
                bne.s   .whole
                lea     ymxr_jumps(pc),a0
                move.w  d3,d1
                add.w   d1,d1
                add.w   d1,d1
                tst.l   (a0,d1.w)
                bmi.s   .short                  ; no callback
.whole:
                .else
                beq.s   .short
                .endif
                moveq   #-1,d3
.short:
                .if     YMXR_CALLBACKS
; If the tune has only one effect, the instruction is replaced by two nops, so
; its callback runs at the level of the tick.
                lea     ymxr_level(pc),a0
                move.l  #DROPW,(a0)
                and.b   #$0F,d0
                move.b  d0,d1
                subq.b  #1,d1
                and.b   d0,d1                   ; more than one bit set
                bne.s   .nests
                move.l  #NODROPW,(a0)
.nests:
                .endif
                .endif

; With deferred starts there are two banks with every handler (4.8), and both
; are patched in the same way. The loop below runs for bank 0 with 0 in d6,
; and for bank 1 with BANK in d6. Otherwise it runs only for bank 0.
                move.l  d6,-(sp)
                moveq   #0,d6
.banks:
; The tick handlers. In each one, init writes the addresses of its cells into
; the instructions that step the place and that repeat the source. Until a
; start, the place is the parked one with a marker, and the register is R0
; (SPEC.md 5.2.1).
;
; Each loop below goes through the handlers of one kind that this player has,
; one bit for each effect in the mask of that kind. In a linked player, these
; are the effects that start a source of that kind, one after the other
; (doc/LINKER.md).
                lea     ymxr_tick0(pc),a5
                adda.w  d6,a5
                move.b  ymxr_k_effect+1(pc),d4
                moveq   #3,d2
.link:          lsr.b   #1,d4
                bcc.s   .nolink
                bsr     ymxr_link
                .if     YMXR_NEST&YMXR_BUFFERED&YMXR_DEFER
                moveq   #3,d0                   ; in the pass tail of effect
                sub.w   d2,d0                   ; 3 - d2 the add and the drop
                bsr.w   ymxr_counts             ; where it counts its passes,
                bne.s   .tcount                 ; or a bra.s past the two
                move.w  #TICK_PSKIP,TICK_PADD(a5)
                bra.s   .tdone
.tcount:        move.w  #TICK_PADDW,TICK_PADD(a5)
                LEVEL   TICK_PSR(a5)
                cmp.w   d3,d0                   ; the highest effect has two
                bne.s   .tdone                  ; nops in place of the drop
                move.l  #NODROPW,TICK_PSR(a5)
.tdone:
                .endif
                .if     YMXR_CALLBACKS
                bsr     ymxr_ends3
                .if     YMXR_BUFFERED&YMXR_DEFER
                dc.w    TICK_X2,0               ; the halt has the same end
                .else
                dc.w    TICK_X2,TICK_X3,0
                .endif
                .endif
                .if     YMXR_NEST|YMXR_CALLBACKS
                bsr     ymxr_tail3
                dc.w    TICK_SR
                .endif
                lea     TICK_SIZE(a5),a5
.nolink:        dbra    d2,.link
                ENDPIECE effects_3
                PIECE   counted_1
                lea     ymxr_cnt0(pc),a5
                adda.w  d6,a5
                move.b  ymxr_k_counted+1(pc),d4
                moveq   #3,d2
.linkc:         lsr.b   #1,d4
                bcc.s   .nolinkc
                bsr     ymxr_linkc
                ENDS3   TICKC
                lea     TICKC_SIZE(a5),a5
.nolinkc:       dbra    d2,.linkc
                ENDPIECE counted_1

                .if     YMXR_NEST|YMXR_CALLBACKS
                PIECE   one_1
                lea     ymxr_one0(pc),a5
                adda.w  d6,a5
                move.b  ymxr_k_one+1(pc),d4
                moveq   #3,d2
.one:           lsr.b   #1,d4
                bcc.s   .noone
                .if     (YMXR_BUFFERED&YMXR_DEFER)=0
                bsr     ymxr_tail3
                dc.w    ONE_SR
                .endif
; In a buffered core with deferred starts, this handler ends in the pass tail
; of the general one (PASSEND). It has two nops in place of the drop for the
; highest effect, and for one that counts its passes, since the tail then
; lowers the level after the add.
                .if     YMXR_NEST&YMXR_BUFFERED&YMXR_DEFER
                move.l  #NODROPW,ONE_SR(a5)
                moveq   #3,d0
                sub.w   d2,d0
                cmp.w   d3,d0
                beq.s   .odone
                bsr.w   ymxr_counts
                bne.s   .odone
                LEVEL   ONE_SR(a5)
.odone:
                .endif
                lea     ONE_SIZE(a5),a5
.noone:         dbra    d2,.one
                ENDPIECE one_1
                .endif

                .if     YMXR_LOOPS
; In a player with the short loops, up to 14 more handlers follow the two of a
; square (ticks.S, ROWS). Each aims the vector at the next one, and the last
; one at row 0. A start changes the last row (loops.S), so all of them have the
; same form of that write. An effect without short loops, as each effect of the
; complete core, uses the first two alone.
;
; A start of another source without a place reset reads the row of a running
; square from its marker. For an effect with a handler for each row of a short
; loop, it reads the number of the row in the handler instead.
;
; This replaces the code for a square below, which steps from the handlers of
; one effect to those of the next by the size of two.
                PIECE   loop_3
                move.b  ymxr_k_square+1(pc),d4
                moveq   #3,d2
.chain:         lsr.b   #1,d4
                bcc.s   .unchained
                moveq   #3,d0
                sub.w   d2,d0                   ; the effect
                move.w  d0,d1
                add.w   d1,d1
                lea     ymxr_at_square(pc),a5
                adda.w  (a5,d1.w),a5            ; its handler of row 0
                moveq   #SQ_OTHER,d1
                btst    d0,ymxr_k_four+1(pc)
                beq.s   .two
                move.w  LP_ROWS(a5),d1
.two:           lea     (a5,d1.w),a1            ; that of the last row
                move.w  d1,LP_LAST(a5)
                ext.l   d1
                divu    #SQ_OTHER,d1
                move.w  d1,LP_MOST(a5)
                move.w  d1,LP_COUNT(a5)
                movea.l a5,a2
.rowlink:       lea     SQ_OTHER(a5),a4         ; the next row
                cmpa.l  a1,a5
                bcs.s   .aimrow
                movea.l a2,a4                   ; row 0, after the last
.aimrow:        lea     SQ_AIM(a5),a0
                move.l  a1,d0
                move.l  a2,d1
                bsr.w   .sqform
                lea     SQ_OTHER(a5),a5
                cmpa.l  a1,a5
                bls.s   .rowlink
                moveq   #3,d0
                sub.w   d2,d0
                btst    d0,ymxr_k_four+1(pc)
                beq.s   .unchained
                move.w  d2,d0
                add.w   d0,d0
                lea     ymxr_overs(pc),a5       ; effect 3 is the first
                move.w  (a5,d0.w),d0
                lea     ymxr_frame(pc),a5
                adda.w  d0,a5
                move.l  #$7600162B,ROW_AT(a5)   ; moveq #0,d3, and move.b
                                                ; SQ_ROW(a3),d3
                move.l  #(SQ_ROW<<16)|$6700|(ROW_PUT&$FF),ROW_AT+4(a5)  ; beq.s
.unchained:     dbra    d2,.chain
                bra.w   .sqdone
                ENDPIECE loop_3
                .endif

; Each of the two handlers of a square aims the vector at the other one
; (ticks.S, SQUARE).
                PIECE   square_1
                lea     ymxr_sq0(pc),a5
                adda.w  d6,a5
                move.b  ymxr_k_square+1(pc),d4
                moveq   #3,d2
.sq:            lsr.b   #1,d4
                bcc.s   .nosq
                lea     SQ_OTHER(a5),a4
                bsr.s   .sqrow
                exg     a4,a5
                bsr.s   .sqrow
                exg     a4,a5
                lea     SQ_SIZE(a5),a5
.nosq:          dbra    d2,.sq
                bra.s   .sqdone
; Writes the rest of the handler at a5, one of the two of effect 3 - d2: the
; write that aims the vector at the other one, a4, and the end (ymxr_tailto).
; A write of the low word is enough if both are in one block of 64 KB. If not,
; the whole address is written.
.sqrow:         lea     SQ_AIM(a5),a0
                move.l  a4,d0
                move.l  a5,d1
.sqform:        eor.l   d0,d1
                swap    d1
                tst.w   d1
                bne.s   .sqfar
                move.w  #$31FC,(a0)+            ; move.w #low word,vector+2.w
                move.w  a4,(a0)+
                moveq   #2,d1
                bra.s   .sqvec
.sqfar:         move.w  #$21FC,(a0)+            ; move.l #address,vector.w
                move.l  a4,(a0)+
                moveq   #0,d1
.sqvec:         moveq   #3,d0
                sub.w   d2,d0
                lsl.w   #3,d0
                lea     ymxr_timers(pc),a3
                add.w   (a3,d0.w),d1            ; the address of the vector
                move.w  d1,(a0)+
                lsr.w   #3,d0
                .if     YMXR_BUFFERED&YMXR_DEFER
; The handler of row 1, the second one, ends a pass. If the effect counts its
; passes, it adds 1 to the count before the end: addq.b #1,(count).l.
                cmpa.l  a5,a4
                bcc.s   .sqend
                bsr.w   ymxr_counts
                beq.s   .sqend
                move.w  d0,d1
                bsr.w   ymxr_npass
                move.w  #$5239,(a0)+
                move.l  a3,(a0)+
                move.w  d1,d0
.sqend:
                .endif
                bra.w   ymxr_tailto
.sqdone:
                ENDPIECE square_1

; The handlers for several columns. The places are in the handler, so init
; writes the addresses that the step and the repeat use, as for the general
; handler. A start writes the values, the loop cells and the loop word. A
; timer only reaches one of these handlers after a start has aimed its vector
; at it.
                PIECE   two_1
                lea     ymxr_two0(pc),a5
                adda.w  d6,a5
                move.b  ymxr_k_two+1(pc),d4
                moveq   #3,d2
.linktwo:       lsr.b   #1,d4
                bcc.s   .nolinktwo
                lea     TW2_PTR1(a5),a3
                move.l  a3,TW2_STEP1(a5)
                move.l  a3,TW2_LOOP1W(a5)
                lea     TW2_PTR2(a5),a3
                move.l  a3,TW2_STEP2(a5)
                move.l  a3,TW2_LOOP2W(a5)
                ENDS3   TW2
                lea     TW2_SIZE(a5),a5
.nolinktwo:     dbra    d2,.linktwo
                .if     YMXR_ARRAYS
; Copies the handlers for two columns into the room of each group of arrays,
; and writes the addresses of the places of each copy. The arrays of a group
; are one after the other.
                movea.l WS_TUNE(a6),a1
                moveq   #0,d4
                move.b  TF_SOURCES(a1),d4
                lea     WS_SOURCES+4(a6),a4
                lea     ymxr_two0(pc),a2
                movea.l a2,a0                   ; the last room
                bra.s   .nextarray
.eacharray:     move.l  (a4),d0                 ; its tag
                bpl.s   .copied
                tst.w   d0
                bmi.s   .copied
                btst    #9,d0                   ; an array with lists of runs
                bne.s   .copied                 ; has its handlers below
                move.l  WS_WIDE-WS_SOURCES-4(a4),d0
                beq.s   .copied                 ; an array without a room
                lea     (a2,d0.l),a5
                cmpa.l  a0,a5                   ; the room before it
                beq.s   .copied
                movea.l a5,a0
                movea.l a2,a3
                move.w  #4*TW2_SIZE/2-1,d0
.copy:          move.w  (a3)+,(a5)+
                dbra    d0,.copy
                movea.l a0,a5
                move.w  d3,-(sp)
                move.b  ymxr_k_two+1(pc),d3
                moveq   #3,d2
.linkcopy:      lsr.b   #1,d3
                bcc.s   .nolinkcopy
                lea     TW2_PTR1(a5),a3
                move.l  a3,TW2_STEP1(a5)
                move.l  a3,TW2_LOOP1W(a5)
                lea     TW2_PTR2(a5),a3
                move.l  a3,TW2_STEP2(a5)
                move.l  a3,TW2_LOOP2W(a5)
                lea     TW2_SIZE(a5),a5
.nolinkcopy:    dbra    d2,.linkcopy
                move.w  (sp)+,d3
.copied:        addq.l  #8,a4
.nextarray:     dbra    d4,.eacharray
                .endif
                ENDPIECE two_1
                .if     YMXR_ARRAYS
; The same for the handlers of members with a list of runs: those of the
; player, and a copy in the room of each group.
                lea     ymxr_per0(pc),a5
                bsr.w   ymxr_perlink
                lea     ymxr_per0(pc),a5
                moveq   #3,d2
.endlist:       bsr     ymxr_tail3
                dc.w    RN_SR
                bsr     ymxr_tail3
                dc.w    RN_SR2
                lea     RN_SIZE(a5),a5
                dbra    d2,.endlist
                movea.l WS_TUNE(a6),a1
                moveq   #0,d4
                move.b  TF_SOURCES(a1),d4
                lea     WS_SOURCES+4(a6),a4
                lea     ymxr_per0(pc),a2
                movea.l a2,a0
                bra.s   .nextlist
.eachlist:      move.l  (a4),d0                 ; its tag
                bpl.s   .listed2
                tst.w   d0
                bmi.s   .listed2
                btst    #9,d0
                beq.s   .listed2
                move.l  WS_WIDE-WS_SOURCES-4(a4),d0
                beq.s   .listed2
                lea     (a2,d0.l),a5
                cmpa.l  a0,a5                   ; the room before it
                beq.s   .listed2
                movea.l a5,a0
                movea.l a2,a3
                move.w  #4*RN_SIZE/2-1,d0
.copylist:      move.w  (a3)+,(a5)+
                dbra    d0,.copylist
                movea.l a0,a5
                bsr.w   ymxr_perlink
.listed2:       addq.l  #8,a4
.nextlist:      dbra    d4,.eachlist
                .endif
                PIECE   three_1
                .if     YMXR_BUFFERED&YMXR_DEFER&YMXR_MAP&YMXR_PERF
                lea     ymxr_tick0(pc),a5       ; ymxr_three0 is past the
                adda.w  #ymxr_three0-ymxr_tick0,a5 ; reach of a displacement
                .else
                lea     ymxr_three0(pc),a5
                .endif
                adda.w  d6,a5
                move.b  ymxr_k_three+1(pc),d4
                moveq   #3,d2
.linkthree:     lsr.b   #1,d4
                bcc.s   .nolinkthree
                lea     TW3_PTR1(a5),a3
                move.l  a3,TW3_STEP1(a5)
                move.l  a3,TW3_LOOP1W(a5)
                lea     TW3_PTR2(a5),a3
                move.l  a3,TW3_STEP2(a5)
                move.l  a3,TW3_LOOP2W(a5)
                lea     TW3_PTR3(a5),a3
                move.l  a3,TW3_STEP3(a5)
                move.l  a3,TW3_LOOP3W(a5)
                ENDS3   TW3
                lea     TW3_SIZE(a5),a5
.nolinkthree:   dbra    d2,.linkthree
                ENDPIECE three_1
                PIECE   envelope_1
                .if     YMXR_BUFFERED&YMXR_DEFER&YMXR_MAP&YMXR_PERF
                lea     ymxr_tick0(pc),a5       ; ymxr_env0 is past the
                adda.w  #ymxr_env0-ymxr_tick0,a5 ; reach of a displacement
                .else
                lea     ymxr_env0(pc),a5
                .endif
                adda.w  d6,a5
                move.b  ymxr_k_envelope+1(pc),d4
                moveq   #3,d2
.linkenv:       lsr.b   #1,d4
                bcc.s   .nolinkenv
                lea     TWC_PTR1(a5),a3
                move.l  a3,TWC_STEP1(a5)
                move.l  a3,TWC_LOOP1W(a5)
                lea     TWC_PTR2(a5),a3
                move.l  a3,TWC_STEP2(a5)
                move.l  a3,TWC_LOOP2W(a5)
                lea     TWC_PTR1+PLACE_LO(a5),a3
                move.l  a3,TWC_CNT(a5)          ; the first place, compared
                ENDS3   TWC
                lea     TWC_SIZE(a5),a5
.nolinkenv:     dbra    d2,.linkenv
                ENDPIECE envelope_1
                PIECE   countedthree_1
                .if     YMXR_BUFFERED&YMXR_MAP
                lea     ymxr_tick0(pc),a5       ; ymxr_cwide0 is past the
                adda.w  #ymxr_cwide0-ymxr_tick0,a5 ; reach of a displacement
                .else
                lea     ymxr_cwide0(pc),a5
                .endif
                adda.w  d6,a5
                move.b  ymxr_k_countedthree+1(pc),d4
                moveq   #3,d2
.linkcwide:       lsr.b   #1,d4
                bcc.s   .nolinkcwide
                lea     TWCT_PTR1(a5),a3
                move.l  a3,TWCT_STEP1(a5)
                move.l  a3,TWCT_LOOP1W(a5)
                lea     TWCT_PTR2(a5),a3
                move.l  a3,TWCT_STEP2(a5)
                move.l  a3,TWCT_LOOP2W(a5)
                lea     TWCT_PTR3(a5),a3
                move.l  a3,TWCT_STEP3(a5)
                move.l  a3,TWCT_LOOP3W(a5)
                lea     TWCT_PTR1+PLACE_LO(a5),a3
                move.l  a3,TWCT_CNT(a5)         ; the first place, compared
                ENDS3   TWCT
                lea     TWCT_SIZE(a5),a5
.nolinkcwide:     dbra    d2,.linkcwide
                ENDPIECE countedthree_1
; The handlers for a sync target. Each has a head, and then the counted
; handler for two columns, which is linked in the same way as above. They are
; only in bank 0 (handlers.S). Two things differ: the second place is in the
; head, and init writes the addresses of the immediates that the two moves in
; the head write.
                PIECE   synced_1
                tst.w   d6
                bne.s   .linkedsyn
                lea     ymxr_syn0(pc),a5
                move.b  ymxr_k_synced+1(pc),d4
                moveq   #3,d2
.linksyn:       lsr.b   #1,d4
                bcc.s   .nolinksyn
                lea     TWC_PTR1(a5),a3
                move.l  a3,TWC_STEP1(a5)
                move.l  a3,TWC_LOOP1W(a5)
                lea     TWS_P2(a5),a3           ; the second place, the coarse's
                move.l  a3,TWC_STEP2(a5)        ; move's operand in the head
                move.l  a3,TWC_LOOP2W(a5)
                lea     TWC_PTR1+PLACE_LO(a5),a3
                move.l  a3,TWC_CNT(a5)          ; the first place, compared
                lea     TWS_FIRST(a5),a3
                move.l  a3,TWS_COPYA(a5)        ; the word the tick writes
                lea     TWS_W5(a5),a3           ; each move's byte, to the
                move.l  a3,TWS_V2(a5)           ; immediate of its write
                lea     TWS_W4(a5),a3
                move.l  a3,TWS_V1(a5)
                move.b  #TWS_ENTRYW,TWS_ENTRY(a5) ; the handler of a source's
                move.w  #TWS_ENDW,TWS_END(a5)   ; rows (ticks.S, TICKW)
                ENDS3   TWC
                lea     TWS_SIZE(a5),a5
.nolinksyn:     dbra    d2,.linksyn
.linkedsyn:
                ENDPIECE synced_1
                .if     YMXR_MAP
; The lookup handlers, linked as above. Each begins with page 0, from the
; table with the page bytes of its bank. The records are cleared below, so no
; page counts as filled.
                lea     ymxr_htab(pc),a4
                tst.w   d6
                beq.s   .htab
                lea     LOOK_KINDS*4(a4),a4
.htab:
                PIECE   lk_1
                LINK1   LK,ymxr_k_lk,0,0
                ENDPIECE lk_1
                PIECE   lc_1
                LINK1   LC,ymxr_k_lc,1,1
                ENDPIECE lc_1
                PIECE   lt_1
                LINKW   LT,ymxr_k_lt,2,0,0
                ENDPIECE lt_1
                PIECE   ln_1
                LINKW   LN,ymxr_k_ln,3,0,0
                ENDPIECE ln_1
                PIECE   lb_1
                LINKW   LB,ymxr_k_lb,4,1,0
                ENDPIECE lb_1
                PIECE   lv_1
                LINKW   LV,ymxr_k_lv,5,1,0
                ENDPIECE lv_1
                PIECE   le_1
                LINKW   LE,ymxr_k_le,6,0,1
                ENDPIECE le_1
                PIECE   lf_1
                LINKW   LF,ymxr_k_lf,7,0,1
                ENDPIECE lf_1
                PIECE   lg_1
                LINKW   LG,ymxr_k_lg,8,1,1
                ENDPIECE lg_1
                PIECE   lh_1
                LINKW   LH,ymxr_k_lh,9,1,1
                ENDPIECE lh_1
                .endif
                PIECE   effects_4
                .if     YMXR_DEFER
                tst.w   d6
                bne.s   .banked
                move.w  #BANK,d6
                bra     .banks
.banked:
                .endif
                move.l  (sp)+,d6

; The records of the effects. Until a start, the target, the select, the count
; and the shape are 0, the first row is the parked place, and no start is
; deferred. A start that does not reset the place therefore begins at row 0 of
; its source (SPEC.md 4.1 step 4).
                lea     WS_FX(a6),a0
                lea     ymxr_park(pc),a1
                moveq   #3,d0
.clear:         movea.l a0,a2
                moveq   #FX_SIZE/4-1,d1
.zero:          clr.l   (a2)+
                dbra    d1,.zero
                move.l  a1,FX_FIRST(a0)
                move.l  a1,FX_FIRST2(a0)
                move.l  a1,FX_FIRST3(a0)
                lea     FX_SIZE(a0),a0
                dbra    d0,.clear
                .if     YMXR_DEFER
                sf      WS_ARMING(a6)
                .endif
                .if     YMXR_BUFFERED&YMXR_DEFER
; Each installer gets the address of the pass count of its effect, which the
; start sets to 0 (ticks.S, INSTALL). The player has an installer for each
; effect with deferred starts.
                moveq   #3,d2
.npass:         btst    d2,ymxr_k_defer+1(pc)
                beq.s   .nonpass
                move.w  d2,d0
                lsl.w   #3,d0
                lea     ymxr_timers(pc),a5
                adda.w  4(a5,d0.w),a5           ; the effect's installer
                move.w  d2,d0
                bsr.w   ymxr_npass
                move.l  a3,INST_NPASS(a5)
.nonpass:       dbra    d2,.npass
                .endif
                ENDPIECE effects_4

; The ends of the handlers that are not in the loops above, and only in bank
; 0:
;
; - With callbacks, the installer of each effect with deferred starts
;   (ymxr_ends). It has one layout for effects 0 and 2, whose timers have a
;   control register each, and another for effects 1 and 3, which share one
;   (ticks.S, INSTALL).
; - The handler of copy from frame of each effect in the player (ymxr_tail).
;   Without the blocks of an effect, there is no general handler from which
;   its end could be copied.
                .if     YMXR_CALLBACKS&YMXR_DEFER
                PIECE   effects_10
                .endif
                .if     YMXR_CALLBACKS&YMXR_DEFER
                moveq   #0,d2
.xinst:         btst    d2,ymxr_k_defer+1(pc)
                beq.s   .xnoinst
                move.w  d2,d0
                lsl.w   #3,d0
                lea     ymxr_timers(pc),a5
                adda.w  4(a5,d0.w),a5           ; the effect's installer
                btst    #0,d2
                bne.s   .xshared
                bsr     ymxr_ends
                dc.w    INST_X1,0
                bra.s   .xnoinst
.xshared:       bsr     ymxr_ends
                dc.w    INSTS_X1,0
.xnoinst:       addq.w  #1,d2
                cmp.w   #4,d2
                bne.s   .xinst
                .endif
                .if     YMXR_CALLBACKS&YMXR_DEFER
                ENDPIECE effects_10
                .endif
                .if     (YMXR_NEST|YMXR_CALLBACKS)&YMXR_MAP
                PIECE   copy_6
                lea     ymxr_cx0(pc),a5
                moveq   #0,d2
.xcopy:         btst    d2,ymxr_k_effect+1(pc)
                beq.s   .xnocopy
                bsr     ymxr_tail
                dc.w    CX_SR
.xnocopy:       lea     CX_SIZE(a5),a5
                addq.w  #1,d2
                cmp.w   #4,d2
                bne.s   .xcopy
                ENDPIECE copy_6
                .endif
                .if     YMXR_MAP
                .if     YMXR_BUFFERED
                movea.l 4(sp),a2                ; the page area, past the
                .else                           ; ring's header
                movea.l (sp),a2                 ; the page area
                .endif
                bsr     ymxr_prefill
                tst.l   d0
                bmi     .bad6
                .endif

; One cell marks a source as a square, as one of one row, or as neither, and a
; start tests it. If the tune has squares but no sources of one row, or the
; other way round, one test is enough: the branch out of the path for the
; general handler then goes directly to that shape. A tune with both, or with
; neither, keeps both tests.
;
; Init writes the branch for every subtune, because a set uses one loaded copy
; for all of them. Bit 16 of d1 and bit 8 of d0 mark a branch to the start for
; a source of one row. That is after the start for a square, so init adds the
; size of that part for each effect.
                PIECE   effects_5
                move.l  #PICK_BOTH&$FFFF,d1
                move.b  d5,d0
                btst    #2,d0                   ; a tune with a source of
                bne.s   .only                   ; several columns keeps the
                tst.b   d0                      ; test in: such a source's
                beq.s   .only                   ; cell is a tag past the two
                cmp.b   #3,d0
                beq.s   .only
                move.l  #$10000|(PICK_ONE&$FFFF),d1
                btst    #0,d0
                beq.s   .only
                move.l  #PICK_SQ&$FFFF,d1
.only:          move.l  #((WIDE_ONE&$FFFF)<<16)|$100|(RESET_DONE&$FF),d0
                btst    #2,d5                   ; and the two branches that go
                beq.s   .aims                   ; elsewhere for such a source
                move.l  #((WIDE_WIDEN&$FFFF)<<16)|(RESET_WIDE&$FF),d0
.aims:

; Every frame reads the columns of the effects that the tune uses. The code of
; the other effects is skipped by a branch at its head. That branch goes to
; the head of the next effect that is used, or past the last one, so several
; unused effects in a row cost one branch.
;
; For an effect that is used, the head is its first read. The sites above have
; just been written, and that writes this read back completely over a branch
; of an earlier subtune.
                lea     ymxr_frame(pc),a4
                lea     ymxr_overs(pc),a3
                lea     ymxr_resets(pc),a2
                lea     ymxr_regs(pc),a5        ; past effect 3's frame code
                moveq   #3,d2
.over:          move.w  (a3)+,d4
                btst    d2,ymxr_k_effect+1(pc)  ; an effect the link left
                bne.s   .linked                 ; out: no head, and its reset
                bra.w   .unlinked               ; is not there
.linked:        lea     (a4,d4.w),a1
                btst    d2,WS_EFFECTS(a6)
                beq.s   .skip
                movea.l a1,a5                   ; the effect's first read
                bra.s   .pick
.skip:          move.w  #$6000,(a1)             ; bra.w: the head the assembler
                move.l  a5,d3                   ; wrote, which a tune before
                sub.l   a1,d3                   ; this one that ran the effect
                subq.l  #2,d3                   ; replaced with the read
                move.w  d3,2(a1)
.pick:          move.l  d0,d5
                .if     YMXR_MAP
; d3 has bits 5 and 6 of the effects byte, as they are for this effect. Bit 6
; is only kept if the player has the code for the cut of this effect
; (ymxr_k_cut). Otherwise the effect behaves as in a tune without cuts. An
; effect with cuts uses the counted handler for every shape, and a reset of
; its place reads the running cut.
                move.b  WS_EFFECTS(a6),d3
                and.b   #$60,d3
                btst    d2,ymxr_k_cut+1(pc)
                bne.s   .xkept
                bclr    #6,d3
.xkept:         btst    #6,d3
                beq.s   .xreset
                move.b  #RESET_X&$FF,d5
.xreset:
                .endif
                move.w  (a2),d4
                move.b  d5,(a4,d4.w)            ; the place's reset, at the site
                move.w  d1,d4                   ; the table names; a branch to
                btst    #16,d1                  ; the start of a source of one
                beq.s   .pset                   ; row is past the square's
                add.w   RES_ONE(a2),d4
.pset:          move.w  d4,PICK_AT(a1)
                swap    d5
                btst    #8,d0
                beq.s   .wset
                add.w   RES_ONE(a2),d5
.wset:          move.w  d5,WIDE_AT(a1)

                .if     YMXR_DEFER
; If the tune defers starts, which is bit 4 of the effects byte (SPEC.md 3.3),
; three branches of each effect are aimed at the code for a deferred start
; (4.8). In every other tune they are the ones that the assembler wrote, so
; that its frame does not cost more. Init writes them for every subtune, like
; the heads.
                btst    #4,WS_EFFECTS(a6)
                beq.s   .plain
                btst    d2,ymxr_k_defer+1(pc)   ; and an effect that keeps the
                beq.s   .plain                  ; paths, which defers one
                move.w  #$6000,RS_AT(a1)        ; bra.w
                AIM     RS_DEFER,RS_AT+2,RES_DEFER
                AIM     UNSET_DEFER,UNSET_AT,RES_DEFER
                move.w  #$6000,SET_AT(a1)       ; bra.w
                AIM     SET_DEFER,SET_AT+2,RES_DEFER
                bra.s   .aimed
.plain:         move.l  #$08020006,RS_AT(a1)    ; btst #6,d2
                AIM     UNSET_RATE,UNSET_AT,RES_TAIL
                move.w  #$6700,SET_AT(a1)       ; beq.w
                AIM     SET_STOP,SET_AT+2,RES_TAIL
.aimed:
                .endif

                .if     YMXR_MAP
; If the tune has mappings, which is bit 5 of the effects byte, the branches
; of an effect for a start, for a row without a source and for a reset of the
; timer are aimed at the code that reads the mapping. The reset then keeps the
; control byte in d3 for a remap. For other tunes they go to the start without
; a mapping and to the normal code for the rate and the reset. Init writes
; every branch for every subtune.
;
; If the tune also defers starts, a row without a new mapping goes through
; _retune. That updates the record after a tick has performed a deferred
; start. In other tunes it goes directly to the code for the rate.
;
; If the tune has cuts, which is bit 6 in version 11, and the player has the
; code for the cut of this effect:
;
; - A start and a row without a source go to the code that reads the cut
;   column first (_xnow, _xunset).
; - The reset of the timer goes to the code that keeps the control byte in d3
;   (_rmk), as with mappings, for the cut change.
; - If the tune defers starts, the test for one is replaced as well, so that
;   the deferred start uses the cut after this row (_xcheck).
;
; The head tests whether any column of the effect is set. It includes the
; column at 30 + i, which is the cut column if the tune does not have
; mappings. If it has both, the branch of the head goes to code that also
; includes the cut column at 34 + i (_xhead).
;
; A link keeps the code for the cut if a row sets the cut column of the
; effect. An effect without that code runs as in a tune without cuts.
                .if     HEADS
                btst    d2,ymxr_k_target+1(pc)  ; a shorter head has its branch
                beq.s   .head
                .endif
                move.w  #HEAD_SOME,HEAD_AT(a1)
                cmp.b   #$60,d3
                bne.s   .head
                move.w  #HEAD_X,HEAD_AT(a1)
.head:          btst    d2,ymxr_k_map+1(pc)     ; an effect that keeps the
                beq.w   .identity               ; paths, which maps one
                .if     YMXR_DEFER
                move.w  RES_MAP(a2),d4          ; the remap's exit, in its
                lea     (a1,d4.w),a0            ; piece, to the rate past the
                move.w  RES_TAIL(a2),d4         ; deferred start's piece, on
                sub.w   RES_DEFER(a2),d4        ; every init
                add.w   #REMAP_RATE,d4
                move.w  d4,REMAP_AT(a0)
                .endif
                tst.b   d3
                beq.s   .identity
                btst    #6,d3
                bne.s   .cuts
                AIM     NOW_MAP,NOW_AT,RES_MAP
                AIM     UNSET_MAP,UNSET_AT,RES_MAP
                bra.s   .reset
.cuts:          AIM     NOW_X,NOW_AT,RES_CUT
                AIM     UNSET_X,UNSET_AT,RES_CUT
                .if     YMXR_DEFER
                btst    #4,WS_EFFECTS(a6)       ; and the start that defers,
                beq.s   .reset                  ; through the cut column
                btst    d2,ymxr_k_defer+1(pc)
                beq.s   .reset
                AIM     SET_X,SET_AT+2,RES_CUT
                .endif
.reset:         move.w  #$6000,RS_AT(a1)        ; bra.w
                AIM     RS_MAP,RS_AT+2,RES_MAP
                .if     YMXR_DEFER
                btst    #4,WS_EFFECTS(a6)
                beq.s   .mapsnext
                btst    d2,ymxr_k_defer+1(pc)
                beq.s   .mapsnext
                move.w  #REMAP_RETUNE,REMAP_AT(a0)
                .endif
                bra.s   .mapsnext
.identity:      move.w  #NOW_START,NOW_AT(a1)
                .if     YMXR_DEFER=0
                AIM     UNSET_RATE,UNSET_AT,RES_TAIL
                move.l  #$08020006,RS_AT(a1)    ; btst #6,d2
                .endif
.mapsnext:
                .endif
.unlinked:      lea     RES_SIZE(a2),a2
                dbra    d2,.over
                ENDPIECE effects_5

; The address of DTX advance, written into play. The routine in the image
; begins with a bra.w (DTX, abi.md 1). Its target is two bytes after that
; instruction begins, plus the displacement, so play goes to it directly.
                movea.l WS_IMAGE(a6),a2
                lea     IM_ADVANCE(a2),a3
                move.w  2(a3),d0
                ext.l   d0
                lea     2(a3,d0.l),a3
                lea     ymxr_call+2(pc),a4
                move.l  a3,(a4)
; A tune that plays once, and one with a claim list, counts its rows. Play then
; goes through ymxr_counted, and the advance of the buffered player has the
; subq at ymxr_bcount (play.S).
                .if     YMXR_BUFFERED
                lea     ymxr_bcount(pc),a4
                move.w  #BCOUNT_SKIP,(a4)
                .else
                lea     ymxr_next+2(pc),a0
                move.l  a3,(a0)
                .endif
                movea.l WS_TUNE(a6),a0
                btst    #5,TF_SYNC(a0)
                bne.s   .counts
                move.l  WS_RR(a6),d0
                cmp.l   WS_R(a6),d0
                bne.s   .repeats
.counts:
                .if     YMXR_BUFFERED
                move.w  #BCOUNT_ROWS,(a4)
                .else
                lea     ymxr_counted(pc),a0
                move.l  a0,(a4)
                .endif
.repeats:

; The first row is read here, because a call of play writes a row that was
; read before (SPEC.md 4). The time that a read costs then does not change the
; moment of the writes.
                move.l  a6,-(sp)
                lea     WS_STATE(a6),a6         ; the block, in a6
                jsr     (a3)                    ; a1 the row
                movea.l (sp)+,a6

; The claim list (SPEC.md 3.6, 4.1 step 6; BINARIES.md 1.2). The claims block
; is cleared. If bit 5 of byte 10 is set, there is a list after the source
; index. From that, init stores the claims at init, the end of the list, the
; effects in the list, and the entry to which the loop returns, which is the
; first one with a row at RR or later. The next entry is the first one of the
; list, and ymxr_clkey (play.S) writes the test for it at the end of the call.
                PIECE   claims_2
                movea.l a6,a0
                lea     WS_CLAIM(a0),a3
                moveq   #CL_SIZE/4-1,d0
.clclear:       clr.l   (a3)+
                dbra    d0,.clclear
                movea.l WS_TUNE(a0),a2
                suba.l  a1,a1                   ; no list: its place and end
                btst    #5,TF_SYNC(a2)          ; at 0
                beq.s   .clkey
                moveq   #0,d0
                move.b  TF_SOURCES(a2),d0
                lsl.w   #2,d0
                .if     YMXR_MAP
                move.w  TF_VERSION(a2),d1       ; the index at 28 in version
                sub.w   #9,d1                   ; 10, and at 32 in 11
                ble.s   .clat
                lsl.w   #2,d1
                add.w   d1,d0
.clat:
                .endif
                lea     TF_INDEX(a2,d0.w),a1    ; N, the claims at init, 0
                move.w  (a1)+,d0
                move.b  (a1)+,d1
                addq.l  #1,a1                   ; the first entry
                move.b  d1,WS_CLAIM+CL_INIT(a0)
                mulu    #CL_ENTRY,d0
                lea     (a1,d0.l),a3
                move.l  a3,WS_CLAIM+CL_END(a0)
                movea.l a3,a4                   ; the wrap: the end until an
                move.l  WS_RR(a0),d2            ; entry's row is RR or later
                movea.l a1,a2
.clscan:        cmpa.l  a3,a2
                beq.s   .clscanned
                move.b  4(a2),d0
                bset    d0,d1                   ; the explicit effects
                cmpa.l  a3,a4
                bne.s   .clnext
                cmp.l   (a2),d2
                bhi.s   .clnext
                movea.l a2,a4
.clnext:        addq.l  #CL_ENTRY,a2
                bra.s   .clscan
.clscanned:     move.l  a4,WS_CLAIM+CL_WRAP(a0)
                move.b  d1,WS_CLAIM+CL_EXPLICIT(a0)
.clkey:         bsr.w   ymxr_clkey
                ENDPIECE claims_2
                .if     YMXR_BUFFERED
                movea.l (sp),a3                 ; the ring's header
                bsr.w   ymxr_bring
                bne.w   .bad6
                .endif
; All tests of init come before this point. An init that returns -1 therefore
; leaves the MFP and the vectors as the host had them (SPEC.md 4.1).
                .if     YMXR_AEOI
                move.b  MFP_VECTOR.w,WS_VECTOR(a6)  ; the mode kept, and the
                bclr    #3,MFP_VECTOR.w             ; the MFP ends each
                .endif
; Claims the implicit timers that the tune uses. Each claim is in the block of
; its effect. An effect that is in the claim list is skipped by a test, in the
; block for the claims of the effect. Other timers stay as they are.
                move.w  sr,-(sp)
                ori.w   #$0700,sr
                PIECE   claim0_4
                btst    #0,WS_CLAIM+CL_EXPLICIT(a6)
                bne.w   .implicit0
                ENDPIECE claim0_4
                PIECE   effect0_8
                CLAIM   0,$FFFFFA19,$F0,$134,$FFFFFA07,5,ymxr_tick0
.implicit0:
                ENDPIECE effect0_8
                PIECE   claim1_4
                btst    #1,WS_CLAIM+CL_EXPLICIT(a6)
                bne.w   .implicit1
                ENDPIECE claim1_4
                PIECE   effect1_8
                CLAIM   1,$FFFFFA1D,$F0,$110,$FFFFFA09,4,ymxr_tick1
.implicit1:
                ENDPIECE effect1_8
                PIECE   claim2_4
                btst    #2,WS_CLAIM+CL_EXPLICIT(a6)
                bne.w   .implicit2
                ENDPIECE claim2_4
                PIECE   effect2_8
                CLAIM   2,$FFFFFA1B,$F0,$120,$FFFFFA07,0,ymxr_tick2
.implicit2:
                ENDPIECE effect2_8
                PIECE   claim3_4
                btst    #3,WS_CLAIM+CL_EXPLICIT(a6)
                bne.w   .implicit3
                ENDPIECE claim3_4
                PIECE   effect3_8
                CLAIM   3,$FFFFFA1D,$0F,$114,$FFFFFA09,5,ymxr_tick3
.implicit3:
                ENDPIECE effect3_8
                move.w  (sp)+,sr
; The claims at init: each of these effects is saved and claimed, from 0 to 3
; (play.S, ymxr_claim0). Then the implicit effects from above are added to the
; claims, and every select mask is set for them.
                PIECE   claims_7
                moveq   #0,d4
.clinit:        btst    d4,WS_CLAIM+CL_INIT(a6)
                beq.s   .clnone
                move.w  d4,d1
                add.w   d1,d1
                lea     ymxr_clto(pc),a2
                move.w  (a2,d1.w),d1
                jsr     (a2,d1.w)
.clnone:        addq.w  #1,d4
                cmp.w   #4,d4
                bne.s   .clinit
                moveq   #15,d0
                and.b   WS_EFFECTS(a6),d0
                move.b  WS_CLAIM+CL_EXPLICIT(a6),d1
                not.b   d1
                and.b   d1,d0
                or.b    d0,WS_CLAIM+CL_CLAIMS(a6)
                movea.l a6,a0
                .if     YMXR_BUFFERED
                move.b  WS_CLAIM+CL_CLAIMS(a6),WS_BUF+BF_CLAIMS(a6)
                .endif
                bsr.w   ymxr_clmasks
                ENDPIECE claims_7
                .if     YMXR_BUFFERED
                addq.l  #4,sp
                .endif
                .if     YMXR_MAP
                addq.l  #4,sp
                .endif
                movea.l (sp)+,a6
                moveq   #0,d0
                rts
.bad6:
                .if     YMXR_BUFFERED
                addq.l  #4,sp
                .endif
                .if     YMXR_MAP
                addq.l  #4,sp
                .endif
                movea.l (sp)+,a6
.bad:           moveq   #-1,d0
                rts

; ymxr_inreach: tests whether every row of a source is within reach of every
; handler. With YMXR_PCREL a tick reads its row with a signed word
; displacement from the instruction. a5 is the first row of the source, and a3
; its DTX1 table. The rows are (C - 1) columns, each padded to a word, and R
; bytes (SPEC.md 3.1.2). The handlers are from ymxr_handlers, which is the
; head of the first handler for a sync target, to ymxr_reach. Carry is set if
; the source is too far away, and init then returns -1. d0, d2 and a0 are
; clobbered.
                .if     YMXR_PCREL
                PIECE   effects_2
ymxr_inreach:   move.l  DT_ROWS(a3),d0
                addq.l  #1,d0
                and.w   #$FFFE,d0               ; align(R), a column's stride
                moveq   #0,d2                   ; (DTX, SPEC.md 2.2)
                move.w  DT_COLUMNS(a3),d2
                subq.w  #1,d2
                mulu    d2,d0                   ; the columns before the last
                add.l   DT_ROWS(a3),d0
                lea     -1(a5,d0.l),a0          ; the source's last byte
                move.l  a0,d0
                lea     ymxr_handlers(pc),a0
                sub.l   a0,d0                   ; from the first handler
                cmp.l   #32767,d0
                bgt.s   .far
                lea     ymxr_tick0(pc),a0
                adda.w  #ymxr_reach-ymxr_tick0,a0
                move.l  a0,d0
                sub.l   a5,d0                   ; to the source's first byte
                cmp.l   #32768,d0
                bgt.s   .far
                andi.b  #$FE,ccr
                rts
.far:           ori.b   #1,ccr
                rts
                ENDPIECE effects_2
                .endif

; ymxr_col: writes one read site for column d0 (DTX, SPEC.md 2.4 to 2.8). a0
; is the payload of the table, d3 is the stride, and a4 plus d4 is the
; operand, with the opcode in the word before it. a6 is the workspace. d0, d4,
; a1 and a5 are clobbered.
;
; The column map is at +8 of the payload, or at +10 for DTX5 and DTX6, which
; have D before it. A live column is read with a displacement, its slot times
; the stride. For a constant column, the same instruction gets the value as an
; immediate. That costs 8 cycles instead of 12, and sets the flags in the same
; way. The constant values come after the map, in column order, so the value
; of a column is found by counting the constant columns before it.
;
; The old opcode identifies the kind of read, in each form that init wrote
; before: an or into d1, with bits 14 to 12 clear; a move into d2, with bit 10
; set; or otherwise a move into d1. A bra.w at the head of an effect or of the
; register steps also counts as the last one.
ymxr_col:       lea     (a4,d4.w),a5            ; the operand
                .if     YMXR_MAP
                move.w  DT_COLUMNS-DT_PAYLOAD(a0),d4    ; C, less the sync
                movea.l WS_TUNE(a6),a1                  ; length columns of
                btst    #6,TF_SYNC(a1)                  ; a tune of version
                beq.s   .groups                         ; 15 (SPEC.md 1.12.2)
                subq.w  #3,d4
.groups:        btst    #4,TF_SYNC(a1)                  ; and the bar column,
                beq.s   .barred                         ; the last (SPEC.md
                subq.w  #1,d4                           ; 1.13)
.barred:        cmp.w   d4,d0                   ; a column at or past those,
                bcs.s   .in                     ; a mapping column of a
                move.w  #$8000,d0               ; version 9 tune: the
                bra.s   .put                    ; constant 0
.in:
                .endif
; A read of a sync length column enters here, with its operand at a5 (sync.S).
ymxr_colsync    equ     *
                moveq   #1,d4                   ; bit 1 of the variant plus 1
                add.b   DT_VARIANT-DT_PAYLOAD(a0),d4    ; is set for DTX5 and
                and.w   #2,d4                   ; DTX6, and clear for DTX3,
                lea     8(a0,d4.w),a1           ; DTX4 and DTX7: the map
                moveq   #0,d4
                move.b  (a1,d0.w),d4            ; the column's byte of the map
                cmp.b   #$FF,d4
                beq.s   .value
                mulu.w  d3,d4                   ; its slot times the stride
                move.w  d4,d0
                bra.s   .put
.value:         moveq   #0,d4                   ; the constant columns before
                subq.w  #1,d0                   ; it
                bmi.s   .at
.before:        cmp.b   #$FF,(a1,d0.w)
                bne.s   .slot
                addq.w  #1,d4
.slot:          dbra    d0,.before
.at:            adda.w  d4,a1                   ; the values, behind the map
                adda.w  DT_COLUMNS-DT_PAYLOAD(a0),a1    ; of C columns
                moveq   #0,d0
                move.b  (a1),d0
                bset    #15,d0
.put:           move.w  #$7000,d4
                and.w   -2(a5),d4
                beq.s   .or
                move.w  #$0400,d4
                and.w   -2(a5),d4               ; bit 10: a move into d2
                lsr.w   #1,d4
                add.w   #$1229,d4               ; move.b d16(a1),d1 or d2
                tst.w   d0
                bpl.s   .live
                eori.w  #$0015,d4               ; move.b #v,d1 or d2
                bra.s   .immediate
.or:            move.w  #$8229,d4               ; or.b d16(a1),d1
                tst.w   d0
                bpl.s   .live
                moveq   #$0001,d4               ; or.b #v,d1
.immediate:     and.w   #$00FF,d0
.live:          move.w  d4,-2(a5)
                move.w  d0,(a5)
                rts

                .if     YMXR_MAP
; ymxr_xcol: changes the column of a read site in a tune of version 11
; (SPEC.md 3.3.5). d0 is the column, and d1 the entry in the table of sites.
;
; The table has the cut columns at 34 + i. If the tune does not have mappings,
; they are at 30 + i. A read of a mapping column then gets column $FF, which
; is after the columns of the table, so that it reads the constant 0. The or
; in the head for the column at 30 + i does need the cut column. Its entry is
; not marked as part of an optional piece, which is how it is recognized.
ymxr_xcol:      cmp.w   #30,d0
                bcs.s   .done                   ; a column of every version
                btst    #6,WS_EFFECTS(a6)
                beq.s   .done
                btst    #5,WS_EFFECTS(a6)
                bne.s   .done
                subq.w  #4,d0
                cmp.w   #30,d0
                bcc.s   .done                   ; a cut column, at 30 + i
                addq.w  #4,d0
                cmp.w   #$100,d1
                bcs.s   .done                   ; the head's or
                move.w  #$FF,d0                 ; a mapping column
.done:          rts
                .endif

; ymxr_kept: sets Z if a link has left out this read site. The low byte of d0
; is the column, and the high byte of d1 marks the optional piece of which it
; is a part. d0 is changed.
ymxr_kept:      and.w   #$FF,d0
                sub.w   #14,d0
                bcs.s   .register
                cmp.w   #16,d0
                bcs.s   .effect
                sub.w   #16,d0                  ; a mapping column's effect
                .if     YMXR_MAP
                and.w   #3,d0                   ; or a cut column's
                .endif
                bra.s   .at
.effect:        lsr.w   #2,d0
.at:            btst    d0,ymxr_k_effect+1(pc)
                beq.s   .done
                .if     YMXR_MAP
                btst    #8,d1
                beq.s   .map_done
                btst    d0,ymxr_k_map+1(pc)
                rts
.map_done:
                btst    #10,d1
                beq.s   .cut_done
                btst    d0,ymxr_k_cut+1(pc)
                rts
.cut_done:
                .endif
                .if     YMXR_DEFER
                btst    #9,d1
                beq.s   .kept
                btst    d0,ymxr_k_defer+1(pc)
                rts
.kept:
                .endif
.register:      moveq   #1,d0
.done:          rts

; ymxr_link: links the tick handler at a5. It writes the addresses of its
; operands, the parked place, and the loop word that goes to the halt. A tick
; before the first start therefore stops the timer.
                PIECE   effects_6
                .if     YMXR_BUFFERED&YMXR_DEFER
; ymxr_counts: tests whether effect d0 counts its passes (ticks.S, PASSEND). a6
; is the workspace. Z is clear if the tune defers starts, which is bit 4 of the
; effects byte, and the bit of the effect in ymxr_k_defer is 1. In the complete
; core that is so for every effect, and in a linked core for each effect whose
; rows defer a start (doc/LINKER.md). Otherwise Z is set. The count is only
; read when a start of that effect is deferred (ymxr_ptailn).
ymxr_counts:    btst    #4,WS_EFFECTS(a6)
                beq.s   .none
                btst    d0,ymxr_k_defer+1(pc)
.none:          rts
; ymxr_npass: returns the address of the pass count of effect d0 in a3. It is
; found from bits of the vector (equates.S, WS_NPASS). a6 is the workspace,
; and d0 is clobbered.
ymxr_npass:     lsl.w   #3,d0
                lea     ymxr_timers(pc),a3
                move.w  (a3,d0.w),d0            ; the vector
                lsr.w   #2,d0
                and.w   #9,d0
                lea     WS_NPASS(a6),a3
                adda.w  d0,a3
                rts
                .endif
ymxr_link:
                .if     YMXR_BUFFERED&YMXR_DEFER
                moveq   #3,d0                   ; the pass count of effect
                sub.w   d2,d0                   ; 3 - d2, in the tail every
                bsr.s   ymxr_npass              ; handler of the effect in
                move.l  a3,TICK_PASSA(a5)       ; the bank ends a pass in
                .endif                          ; (ticks.S, PASSEND)
                lea     TICK_PTR(a5),a3
                move.l  a3,TICK_STEP(a5)
                move.l  a3,TICK_LOOPW(a5)
                move.w  #TICK_ONCEW,TICK_LAST(a5)
                .if     YMXR_PCREL
                clr.w   TICK_CELL(a5)
                lea     ymxr_park(pc),a3
                suba.l  a5,a3
                suba.w  #TICK_PTR,a3
                move.w  a3,TICK_PTR(a5)
                .else
                clr.l   TICK_CELL(a5)
                lea     ymxr_park(pc),a3
                move.l  a3,TICK_PTR(a5)
                .endif
                clr.b   TICK_SEL(a5)            ; R0, the register of the kept
                rts                             ; target init leaves (SPEC.md 5.2.1)

                .if     YMXR_NEST|YMXR_CALLBACKS
; ymxr_tail: writes the end of the handler at a5 for effect d2: the
; instructions that a tick runs after its writes. The word after the call is
; the offset of that end.
;
; It is a copy of the end of a pass in the general handler of the effect
; (ticks.S, TICK): the end of the mark of the raster monitor, the end of
; interrupt, and the rte, or the jmp to the callback that ymxr_ends has written
; there. The instruction that lowers the interrupt level comes first, unless
; the effect is d3. d0 returns twice the effect, and a0 and a3 are clobbered.
;
; ymxr_tail3 does the same for effect 3 - d2, for a loop that counts d2 down
; from 3. ymxr_tailto writes the end of effect d0 at a0.
ymxr_tail3:     moveq   #3,d0
                sub.w   d2,d0
                .if     YMXR_MAP
                bra.s   ymxr_tailat
ymxr_tail:      move.w  d2,d0
ymxr_tailat:
                .endif
                movea.l (sp)+,a3
                movea.l a5,a0
                adda.w  (a3)+,a0
                move.l  a3,-(sp)
                .endif
ymxr_tailto:
                .if     YMXR_NEST
                cmp.w   d3,d0
                beq.s   .first
                LEVEL   (a0)+
.first:
                .endif
                add.w   d0,d0
                lea     ymxr_at_tick(pc),a3
                adda.w  (a3,d0.w),a3
                lea     TICK_TAIL(a3),a3
                .rept   TAIL_SIZE/4
                move.l  (a3)+,(a0)+
                .endr
                .if     TAIL_SIZE&2
                move.w  (a3),(a0)
                .endif
                rts

; ymxr_ends: writes the ends of the handler at a5 for effect d2 (ticks.S,
; RETURN). The offsets of the ends are in a list after the call, a word each,
; with a 0 after the last. The call returns after the list, and every register
; is kept.
;
; If the entry of the effect in ymxr_jumps is negative, each end becomes an
; rte, and the four bytes after it become two more. If ymxr_tail then writes
; an end that begins 4 bytes earlier, there is still an rte at the place of
; this one. Otherwise the end becomes a jmp (xxx).l to that entry, whose
; address is in the four bytes.
;
; ymxr_ends3 does the same for effect 3 - d2, for a loop that counts d2 down
; from 3.
                .if     YMXR_CALLBACKS
ymxr_ends3:     movem.l d0-d2/a3-a4,-(sp)
                neg.w   d2
                addq.w  #3,d2
                bra.s   ymxr_endsat
ymxr_ends:      movem.l d0-d2/a3-a4,-(sp)
ymxr_endsat:    movea.l 20(sp),a4               ; the list
                add.w   d2,d2
                add.w   d2,d2
                lea     ymxr_jumps(pc),a3
                move.l  (a3,d2.w),d0            ; the callback
                bmi.s   .none
                move.w  #$4EF9,d2               ; jmp (xxx).l
                bra.s   .next
.none:          move.l  #$4E734E73,d0           ; rte, three times
                move.w  d0,d2
                bra.s   .next
.end:           move.w  d2,(a5,d1.w)
                move.l  d0,2(a5,d1.w)
.next:          move.w  (a4)+,d1
                bne.s   .end
                move.l  a4,20(sp)               ; the return, after the list
                movem.l (sp)+,d0-d2/a3-a4
                rts
                .if     YMXR_NEST
ymxr_level:     dc.l    DROPW                   ; for LEVEL
                .endif
                .endif
                ENDPIECE effects_6

                PIECE   counted_2
; ymxr_linkc: links the counted handler at a5 in the same way. The place of
; the last row is equal to its place, the loop cell is 0, and the loop word
; goes to the halt. A tick before the first start therefore writes the parked
; marker and stops the timer, as in the handler above.
ymxr_linkc:
                lea     TICKC_PTR(a5),a3
                move.l  a3,TICKC_STEP(a5)
                move.l  a3,TICKC_LOOPW(a5)
                lea     TICKC_PTR+PLACE_LO(a5),a3
                move.l  a3,TICKC_CNTA(a5)       ; the place, compared
                move.w  #TICKC_ONCEW,TICKC_LAST(a5)
                .if     YMXR_PCREL
                clr.w   TICKC_CELL(a5)
                .else
                clr.l   TICKC_CELL(a5)
                .endif
                lea     ymxr_park(pc),a3
                .if     YMXR_PCREL
                suba.l  a5,a3
                suba.w  #TICKC_PTR,a3
                move.w  a3,TICKC_PTR(a5)
                .else
                move.l  a3,TICKC_PTR(a5)
                .endif
                move.w  a3,TICKC_LASTP(a5)      ; the place's word
                clr.b   TICKC_SEL(a5)           ; R0, as init leaves the kept
                rts                             ; target (SPEC.md 5.2.1)
                ENDPIECE counted_2
