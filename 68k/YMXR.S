; YMXR.S - the player. It writes one row of a tune to the YM2149 and the MFP
; in each frame, and the rows of a source to a target at the rate of a timer.
;
; doc/SPEC.md defines what it does: section 4 is YMXR_play, and section 5 the
; tick handlers. The player reads the bound tune of doc/BINARIES.md. That is
; made by a tool from the tables of a tune file, without any code, and the
; image that DTX made for its table. The player calls the routines of that
; image (DTX, doc/abi.md), and reads the row that they return.
;
; These are the calls, in the order of the jump table at the start of the
; binary:
;
;   YMXR_init   a0 is the bound tune, on an even address; a1 is the
;               workspace, on a long. In a player with the lookup, a2 is
;               the page area, on an even address (BINARIES.md 5.1).
;               Returns 0 in d0, or -1 for a tune that this player cannot
;               read.
;   YMXR_play   a0 is the workspace. Plays one row. Returns 0 in d0, or
;               -1 without a write to a register, if the tune has played
;               its last row and does not repeat.
;   YMXR_stop   a0 is the workspace. Releases the implicit timers, restores
;               the explicit timers that the player still has, and writes
;               every register of the chip, so that it is silent (SPEC.md
;               4.7).
;
; The buffered player has a fourth, YMXR_advance (player/play.S), and its
; other calls are described in player/buffer.S.
;
; Every call clobbers d0-d5 and a0-a5, and keeps d6, d7 and a6. YMXR_play runs
; in supervisor mode, at interrupt level 5 or lower (BINARIES.md 5.2). It
; writes a register number and its value with one movep, so a tick cannot come
; between the two.
;
; A call writes the row that the call before it has read, and then reads the
; next one. The time to read a row differs, because DTX sometimes has to
; refill its ring. In this order that does not change the moment of the
; writes. Init reads the first row.
;
; The workspace is YMXR_FIXED bytes, and after it the state block of the DTX
; image. The bound tune has the size of that block at offset 12 (BINARIES.md),
; so a host allocates YMXR_FIXED plus that size. The row to write is at
; IM_POINTER in the state block (DTX, abi.md 3). An advance leaves it at the
; value of column 0, so the player does not need a copy.
;
; The host has the machine. The player saves and restores the vector, the
; control register and the enable and mask bits of an explicit timer (SPEC.md
; 3.6), but not those of an implicit timer. Before init, and after stop, the
; host saves and restores what it needs of the implicit timers of the tune:
; the vectors at $134, $120, $114 and $110, TACR, TBCR and both nibbles of
; TCDCR, bits 5 and 0 of IERA and IMRA, and bits 5 and 4 of IERB and IMRB. The
; player does not change a timer that no effect uses. It assumes that the MFP
; is in software end-of-interrupt mode, as under TOS, and that the vector
; table is at address 0.
;
; While this player runs, the host also needs a handler at $60, which can be
; an rte. The player sometimes clears a pending, an enable or a mask bit just
; after the MFP has raised that interrupt, and before the 68000 acknowledges
; it. The MFP then has no vector to put on the bus, and the 68000 runs
; exception 24 instead of the handler of the timer. An rte is enough: a tick
; whose pending or enable bit is cleared is cancelled, and that of a masked
; timer comes when the bit is 1 again. YMXR_sndh.S puts an rte there while a
; tune plays, and restores the vector of the host afterwards.
;
; The player patches itself. Init writes the displacements in the row, and
; branches over the effects that the tune does not use. Every start writes the
; operands of a tick handler. The player must therefore run from RAM, and one
; loaded copy can only play with one workspace.
;
; YMXR_PERF equ 1 adds the raster monitor. Each tick changes the background
; colour with an exclusive or at its start, and changes it back at its end
; (player/ticks.S, MARK). This costs 40 cycles a tick. The call of play does
; not change the background. A program that shows the work of the call and the
; load of the ticks reads that load from the bar column of the tune (SPEC.md
; 1.13). With the switch off, the default, the monitor does not add a byte or
; a cycle.

YMXR_MAGIC      equ     $594D5842       ; YMXB, the bound tune

; The parts of the player are in player/. They are included below, in the
; order in which rmac assembles them. A file inside an .if is only assembled
; with that switch.
                .include "player/switches.S"
                .include "player/equates.S"

; ---------------------------------------------------------------- macros

                .if     ^^defined YMXR_PIECES
                .else
                .include "player/pieces.S"
                .endif
                .include "player/columns.S"
                .if     YMXR_CODED
                .include "player/emits.S"
                .endif
                .include "player/effect.S"
                .include "player/ticks.S"
                .include "player/lookup_ticks.S"

; ---------------------------------------------------------------- calls

ymxr_base:      bra.w   YMXR_init
                bra.w   YMXR_play
                bra.w   YMXR_stop
                .if     YMXR_BUFFERED
                bra.w   YMXR_advance
                .endif

; In an SNDH core the main loop calls ymxr_bwi1 for each frame and
; clears busy after the batch. Play on an empty ring still calls
; YMXR_advance for one frame. In the separate player the three returns
; clear busy inline.
                .macro  BSTART
YMXR_advance:
ymxr_bsy1:      st      ($12345678).l
                .if     ^^defined sndh_core
                bsr.s   ymxr_bwi1
ymxr_bsy2:      sf      ($12345678).l
                rts
                .endif
                .endm
                .macro  BIDLE   site
                .if     ^^defined sndh_core
                .else
\site:          sf      ($12345678).l
                .endif
                .endm
                .macro  BSITES
                dc.w    ymxr_bsy1+2-ymxr_bodd,12
                dc.w    ymxr_bsy2+2-ymxr_bodd,12
                .if     ^^defined sndh_core
                .else
                dc.w    ymxr_bsy3+2-ymxr_bodd,12
                dc.w    ymxr_bsy4+2-ymxr_bodd,12
                .endif
                dc.w    ymxr_bsy5+2-ymxr_bodd,12
                .endm

; The pitch targets come before the rest, so that the distances between the
; other parts stay as they are in a core without this code. In the buffered
; player only the part of init does. The other part comes before the handlers
; there, because a branch from here does not reach every part.
                .if     YMXR_MAP
                .include "player/pitch_init.S"
                .endif
; For the same reason the ring of rows is here, and a deferred start that waits
; on copy from frame.
                .if     YMXR_ROWS
                .include "player/rows.S"
                .endif
; The code for the start of the envelope comes before the code that waits on
; copy from frame, because that reads a word near the end of the player.
                .include "player/buzzer.S"
                .if     YMXR_MAP&YMXR_DEFER
                .include "player/copy_wait.S"
                .endif
                .if     YMXR_MAP&(YMXR_CODED=0)
                .include "player/pitch.S"
                .include "player/pitch_cut.S"
                .if     YMXR_DEFER
                .include "player/pitch_wait.S"
                .endif
                .endif
                .if     YMXR_CODED
                .include "player/buffer.S"
                .endif

                .if     YMXR_MAP
                .include "player/buzzer_copy.S"
                .endif
                .include "player/init.S"
                .include "player/stop.S"
                .include "player/play.S"
                .if     YMXR_MAP
                .include "player/pitch_row.S"
                .endif

; The macros with the handlers and their offsets. Without the lookup they are
; used here. With it, they come after the lookup routines below, so that the
; handlers and their padding are together, from ymxr_handlers on, where the
; distance is measured. Except in the buffered core, the installers are there
; too. The offsets come after the labels, because rmac needs these to be
; defined first.
                .include "player/handlers.S"

                .if     YMXR_MAP=0
                SYNCED
                HANDLERS
                HANDLEQU
                .endif

                .include "player/start.S"
                .if     YMXR_LOOPS
                .include "player/loops.S"
                .endif

                .if     YMXR_DEFER
                .include "player/deferred.S"
                .endif

                .include "player/tables.S"
                .include "player/sync.S"

                .if     YMXR_MAP
                .include "player/lookup_start.S"
                .include "player/lookup_remap.S"
                .include "player/lookup_pages.S"
                .include "player/lookup_prefill.S"
                .include "player/lookup_kinds.S"
; Every page of the lookup must be within 32,767 bytes of ymxr_handlers. The
; same is true for every row of a source, on a core whose ticks read the row
; relative to the program counter. The page area begins at ymxr_end. Every
; byte between ymxr_handlers and ymxr_end therefore leaves a tune less room
; after the core.
;
; For that reason the code of the buffered player and its installers come
; before ymxr_handlers, since they do not read a row or a page. Only the pass
; counts for the deferred starts are inside the ticks (ticks.S, PASSEND). A
; run of the rig with -map fails if the buffered core has more bytes from
; ymxr_handlers to its end than the plain core (buffered_builds). The rig
; builds the buffered cores without the lean tick, as the tools have them
; (BINARIES.md 2.1).
;
; The lookup handlers are padded to match the position of their pages modulo
; 256, counted from ymxr_ref. In the buffered core that position begins at the
; page read of the first handler (handlers.S, FB_AT0). The number of bytes
; between ymxr_ref and the handlers therefore does not change that padding.
                .include "player/lookup_ref.S"
                .include "player/cut.S"
                .include "player/copy.S"
                .if     YMXR_CODED
                .include "player/pitch.S"
                .include "player/pitch_cut.S"
                .endif
                SYNCED
                HANDLERS
                HANDLEQU
                .include "player/lookup_checks.S"
                .endif

; The end of the player. A page area begins here or later (5.1).
ymxr_end:
