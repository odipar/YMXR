; switches.S - the switches with which the player is assembled, and the values
; that depend on them. Each has its default, unless rmac defines it
; (-dNAME=value).

; The raster monitor. It is off by default (rmac -dYMXR_PERF=1 turns it on).
                .if     ^^defined YMXR_PERF
                .else
YMXR_PERF       equ     0
                .endif
; Two switches for how a tick ends. By default, a tick lowers the interrupt
; level after its writes, so that a faster timer can interrupt a slower one.
; Only the ticks of the effect with the highest priority in the tune do not
; (init.S, ymxr_tail). A tick also clears its in-service bit, because TOS runs
; the MFP in software end-of-interrupt mode.
;
; With YMXR_NEST=0 and YMXR_AEOI=1 (rmac -dYMXR_NEST=0 -dYMXR_AEOI=1) a tick
; does neither. This saves 16 cycles in every tick, and 16 more in one that
; lowers the level. The host must then accept two things: no MFP
; interrupt can interrupt another one, and the player sets the vector register
; of the MFP, which it restores at stop.
;
; YMXR_AEOI=1 needs YMXR_NEST=0. In automatic end-of-interrupt mode there is
; no in-service bit, so only the interrupt level of the tick keeps out a timer
; with a lower priority.
                .if     ^^defined YMXR_NEST
                .else
YMXR_NEST       equ     1
                .endif
                .if     ^^defined YMXR_AEOI
                .else
YMXR_AEOI       equ     0
                .endif
                .if     YMXR_AEOI&YMXR_NEST
                .error  "YMXR_AEOI=1 requires YMXR_NEST=0"
                .endif
; Callbacks to the host (BINARIES.md 2.11), off by default (rmac
; -dYMXR_CALLBACKS=1 turns them on). Each path of a timer handler then ends in
; an rte with four bytes after it. Init can write a jmp (xxx).l to the
; callback of the host over that. A player without callbacks ends each path in
; an rte alone, and its init does not change it.
                .if     ^^defined YMXR_CALLBACKS
                .else
YMXR_CALLBACKS  equ     0
                .endif
; Deferred starts (SPEC.md 4.8), off by default (rmac -dYMXR_DEFER=1 turns
; them on). They add a second bank of handlers, an installer for each effect,
; and the code of the frame that defers, performs and drops a start.
;
; A core without them returns -1 at init for a tune with bit 4 of the effects
; byte set. The tools put such a tune on a core with them (BINARIES.md 2.1).
; Every other tune can use a core without them, which does not have the size
; or the cycles of this code.
                .if     ^^defined YMXR_DEFER
                .else
YMXR_DEFER      equ     0
                .endif
; The lookup, for transformations (SPEC.md 1.10, 3.4), off by default (rmac
; -dYMXR_MAP=1 turns it on). It only changes the last value of a target.
; Mapping 0 writes the values of the source unchanged. A remap changes the
; values, but not the place or the timing of the source.
;
; A mapping is a page of 256 bytes. A tick writes the value of the source into
; the low byte of the displacement of its next read, and the high byte of that
; displacement selects the page. That read then writes the mapped value.
;
; The bound tune lists the pages that it needs, and init fills these in the
; page area after the core (ymxr_prefill, BINARIES.md 1.2 and 3.1). A start or
; a remap then only writes the page byte. If a page is not in the list or does
; not fit in the area, the frame fills it in the fallback, which has two pages
; of an effect in each bank (ymxr_lfill). ymxr_fill also writes the entries
; for values with a marker, and the port bits of setR7.
;
; With the lookup, init reads bound tunes of version 7 to 13. Version 11 adds
; the cut (SPEC.md 1.11), version 12 the pitch targets (SPEC.md 1.14,
; pitch.S), and version 13 a cut on a pitch source (pitch_cut.S). The
; descriptor of the core has the highest version that init reads (BINARIES.md
; 2.2). Without the lookup, init reads versions 7 to 9, and returns -1 for 10
; to 13.
;
; The handlers, the installers and the padding begin at ymxr_handlers. The
; tools measure the distance to a source from there (BINARIES.md 2.1).
                .if     ^^defined YMXR_MAP
                .else
YMXR_MAP        equ     0
                .endif
                .if     YMXR_MAP
YMXR_VERSION    equ     $000D           ; the descriptor's version:
                                        ; versions 7 to 13, including
                                        ; mapping, cut and pitch
                                        ; columns
                .else
YMXR_VERSION    equ     $0009           ; the version it reads, a bound tune
                                        ; with a table in DTX3 to DTX7
                                        ; (SPEC.md 3.3.5), and 8, read as 9,
                                        ; and 7, whose control columns have
                                        ; bit 3 at 0
                .endif
; How a tick reads its row, relative to the program counter by default. The
; place is then a displacement in the instruction that reads the row. The read
; costs 4 cycles less than one with an absolute address, and the step to the
; next row 8 less.
;
; The displacement is a signed word, so every row of every source must be
; within 32,767 bytes of the handlers. Init measures each source, and returns
; -1 if one is further away. The handlers for a square and for a source of one
; row have the values in their immediates, so for these the cost is the same.
;
; If the host has the tune further away, assemble the player with YMXR_PCREL=0
; (rmac -dYMXR_PCREL=0). Its ticks read an absolute address, at any distance.
                .if     ^^defined YMXR_PCREL
                .else
YMXR_PCREL      equ     1
                .endif
; The size of a loop cell, which has the row to which a handler repeats: the
; displacement of that row from the instruction that reads it, or its address.
                .if     YMXR_PCREL
CELL_SIZE       equ     2
                .else
CELL_SIZE       equ     4
                .endif
; Where the word is that a counted handler compares with the place of the last
; row: the displacement itself, or the low word of the address.
PLACE_LO        equ     CELL_SIZE-2
; The loop cell of a handler is the immediate in a move to the place of the
; column, with which the end of a pass begins. The loop word is the first word
; of that move if the source repeats, and a bra.s to the halt if it plays once
; (ticks.S, TICK). The distance from the cell of one column to that of the
; next is the size of this move.
                .if     YMXR_PCREL
LOOPW           equ     $33FC           ; move.w #imm,abs.l
                .else
LOOPW           equ     $23FC           ; move.l #imm,abs.l
                .endif
CELL_STRIDE     equ     6+CELL_SIZE
; The buffered player (BINARIES.md 2.12), off by default (rmac
; -dYMXR_BUFFERED=1 turns it on). Its advance does the work of a frame before
; the call of play, and stores the frame in a slot of a ring. A slot has the
; register block, and 68000 code for the other writes. The call of play then
; runs one slot. This player can have the lookup (YMXR_MAP=1) and deferred
; starts (YMXR_DEFER=1) as well.
                .if     ^^defined YMXR_BUFFERED
                .else
YMXR_BUFFERED   equ     0
                .endif
; The two forms of the ring. A tune that does not defer a start has a ring of
; code: advance prepares the writes of a frame, and models the ticks for that
; (buffer.S). With deferred starts the ring has rows: advance reads a row into
; a slot, and play does the frame of the player without the ring (rows.S).
YMXR_CODED      equ     YMXR_BUFFERED&(YMXR_DEFER=0)
YMXR_ROWS       equ     YMXR_BUFFERED&YMXR_DEFER
; Short loops, off by default. A source of one column with a marker that
; repeats from row 0, with 3 to 16 rows, then has a handler for each row, as a
; square has (ticks.S, ROWS). A tick of such a source costs what a tick of a
; square costs. That is 24 cycles less than with the general handler, and 48
; less through a transformation.
;
; - rmac -dYMXR_LOOPS=1 turns them on for every effect.
; - With 2, the player has the code for them in pieces, and does not use it. A
;   link uses these pieces instead of the start of a square, for the effects of
;   a song that gain from them (doc/LINKER.md). The SNDH core has this value,
;   unless it is buffered or defers starts (YMXR_sndh.S).
                .if     ^^defined YMXR_LOOPS
                .else
YMXR_LOOPS      equ     0
                .endif
                .if     (YMXR_LOOPS<>0)&(YMXR_DEFER|YMXR_CODED)
                .error  "YMXR_LOOPS requires YMXR_DEFER=0 and YMXR_CODED=0"
                .endif
; Whether init stores the two rows of a square in the table of the sources, in
; the form in which a start writes them (init.S). In a player with the lookup,
; with deferred starts or with the ring, that table has the address of the rows
; instead, because other code reads it.
                .if     YMXR_MAP|YMXR_DEFER|YMXR_CODED
SQ_ROWS         equ     0
                .else
SQ_ROWS         equ     1
                .endif
; Whether each handler of a square has the number of its row (ticks.S, SQROW).
; A start of another source without a place reset then reads the row of a
; running square from it. The player with deferred starts and the one with the
; ring read the marker of the row instead.
                .if     YMXR_DEFER|YMXR_CODED
SQ_NUMBERS      equ     0
                .else
SQ_NUMBERS      equ     1
                .endif
; Whether init can write a shorter head for an effect (tables.S,
; ymxr_k_target). The buffered player always has the complete one.
                .if     YMXR_CODED
HEADS           equ     0
                .else
HEADS           equ     1
                .endif
; The room in the workspace for sources, for each 16 bytes in two tables. A
; source column has seven bits, so by default there is room for all 127 (rmac
; -dYMXR_SOURCES=n changes it). With copy from frame that is one source more
; than the tables of the tune. The linker reduces it to the largest number of
; sources in a tune (doc/LINKER.md).
                .if     ^^defined YMXR_SOURCES
                .else
YMXR_SOURCES    equ     127
                .endif
