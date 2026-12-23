; pieces.S - PIECE and ENDPIECE, the bounds of a piece. A piece is a part of
; the code or the data that a link leaves out if no tune of the song needs its
; block (doc/LINKER.md). Its name is that of the block and a number, for
; example square_1. The bounds are the labels ymxr_p_<name> and ymxr_e_<name>.
;
; The macros normally do not add a byte. If the assembly defines
; YMXR_PAD_<name> (rmac -dYMXR_PAD_square_1=1 -dYMXR_PADSIZE=2), ENDPIECE adds
; YMXR_PADSIZE zero bytes after the piece. The tool that makes the library
; assembles the player with this padding after a set of pieces. If the value
; of a field changes, that field refers to something across the end of one of
; them.
;
; Both labels are equates of the location counter, so that a local label from
; before a piece is still valid after it.
;
; The SNDH core includes this file before its code. A player that is assembled
; alone includes it in 68k/YMXR.S.
YMXR_PIECES     equ     1

                .macro  PIECE   name
ymxr_p_\name    equ     *
                .endm

; A piece in the second bank (deferred.S), which is a copy of a piece in the
; first. The two banks have the same layout, so the tool pads both pieces at
; once, and a link leaves both out. The label ymxr_t_<name>__<twin> connects
; it to the first one.
                .macro  PIECE2  name,twin
ymxr_p_\name    equ     *
ymxr_t_\{name}__\{twin} equ   *
                .endm

                .macro  ENDPIECE name
ymxr_e_\name    equ     *
                .if     ^^defined YMXR_PAD_\name
                ds.b    YMXR_PADSIZE
                .endif
                .endm
