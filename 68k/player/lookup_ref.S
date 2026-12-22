; lookup_ref.S - the reference of each effect, and the page byte of each
; lookup handler. The handlers come after this, and lookup_checks.S after
; them.

; The reference of an effect is the address from which its pages are counted.
; It is FB_AT0 plus e * LOOK_STRIDE, modulo 256, after ymxr_ref (handlers.S,
; ymxr_look). Its address modulo 256 is that of the reads in the lookup
; handlers of the effect, and a page byte in ymxr_htab selects this page. Init
; and the routines for the pages read it from ymxr_refat, because a link can
; choose another reference (doc/LINKER.md). The pages are in the page area
; after the player (ymxr_prefill), each at a multiple of 256 bytes from the
; reference of its effect.
FB_PAGES        equ     2*(1+YMXR_DEFER)    ; an effect's fallback pages
                .if     (LOOK_STRIDE&127)=0
                .error  "two effects read their pages on one residue"
                .endif
ymxr_ref:
; The page byte for page 0 of each lookup handler, in the order of bank,
; effect, and kind as in ymxr_kinds. For the page 256 bytes further it is 1
; more. Init calculates each one from the address of the handler and the
; reference of its effect (LINKKEY), so it is also right in a linked player.
ymxr_htab:      dcb.b   4*LOOK_KINDS*(1+YMXR_DEFER),0
