; lookup_ticks.S - the macros of the tick handlers with a lookup (SPEC.md
; 1.10), those with which init links them, the descriptions of the kinds, the
; checks of their layout, the offset of the page read in each kind, and the
; distance between the handlers of two effects.

; The lookup handlers are versions of TICK, TICKC and TICKW. The value of the
; row is the key. The tick writes it into the low byte of the displacement of
; the next instruction, whose high byte selects a page of the effect. That
; instruction reads the entry and writes it to the chip. If the column has the
; marker, page[k + 128] is page[k] with bit 7 set, so N still has the marker.
; A counted source ends at the place of its last row.
;
; Each kind uses the halt of the general handler of its effect. It has a bra.w
; to it after its loop, which the loop word branches to if the source plays
; once. The move of the key has the place at +8, as in TICK.
                .macro  LKEY    name,ptr,at,page
                .if     YMXR_PCREL
\{name}_\{ptr}: move.b  \{name}_\{at}(pc),($12345678).l ; +2 the place,
                .else                           ; +4 the key's address
\{name}_\{ptr}: move.b  ($12345678).l,($12345678).l ; +2 the place, +6 the
                .endif                          ; key's address
\{name}_key:    move.b  \{name}_key+2(pc),YM_SELECT+2.w ; init writes the page
                .endm

; A column that is written without a lookup, as in TICKW.
                .macro  LROW    name,ptr,at
                .if     YMXR_PCREL
\{name}_\{ptr}: move.b  \{name}_\{at}(pc),YM_SELECT+2.w
                .else
\{name}_\{ptr}: move.b  ($12345678).l,YM_SELECT+2.w
                .endif
                .endm

; TICKL: the general and the counted lookup handler for one column.
                .macro  TICKL   name,counted,page,halt,eoi,eoir,ctrl,keep,ier,bit,colour,inst
\name:
                MARK    \colour
\{name}_row:    move.b  #8,YM_SELECT.w          ; +3: the target register
                LKEY    \name,ptr,last,\page
                .if     \counted
\{name}_cnt:    cmpi.w  #0,($12345678).l        ; +2 the last row's place, +4
                beq.s   \{name}_last            ; the place's address
                .else
                bmi.s   \{name}_last
                .endif
\{name}_step:
                .if     YMXR_PCREL
                addq.w  #1,($12345678).l        ; +2: the place, stepped
                .else
                addq.l  #1,($12345678).l
                .endif
                .if     YMXR_NEST
\{name}_sr:     move.w  #$2500,sr
                .endif
                UNMARK  \colour
                .if     YMXR_AEOI=0
                move.b  #\eoi,\eoir.w
                .endif
                RETURN  \{name}_x1
\{name}_last:
\{name}_mark:
                .if     YMXR_PCREL
\{name}_loop:   move.w  #0,($12345678).l        ; +2 the loop cell, +4 the
                .else                           ; place's address
\{name}_loop:   move.l  #0,($12345678).l        ; +2 the loop cell, +6 the
                .endif                          ; place's address
                PASSEND \inst,\colour,\eoi,\eoir,\{name}_x2
\{name}_halt:   bra.w   \halt                   ; a source that plays once
                .if     YMXR_DEFER
\{name}_hook:   bra.w   \inst
                .endif
                .endm

; TICKWL: the lookup handler for several columns. Only column \look of
; \columns uses the transformation. The others are written as in TICKW
; (SPEC.md 1.10.1).
                .macro  TICKWL  name,columns,counted,look,page,halt,eoi,eoir,ctrl,keep,ier,bit,colour,inst
\name:
                MARK    \colour
\{name}_sel1:   move.b  #8,YM_SELECT.w          ; +3: the first register
                .if     \look=1
                LKEY    \name,ptr1,last,\page
                .else
                LROW    \name,ptr1,last
                .endif
\{name}_sel2:   move.b  #8,YM_SELECT.w
                .if     \look=2
                LKEY    \name,ptr2,last,\page
                .else
                LROW    \name,ptr2,last
                .endif
                .if     \columns=3
\{name}_sel3:   move.b  #8,YM_SELECT.w
                .if     \look=3
                LKEY    \name,ptr3,last,\page
                .else
                LROW    \name,ptr3,last
                .endif
                .endif
                .if     \counted
\{name}_cnt:    cmpi.w  #0,($12345678).l        ; +2 the last row's place, +4
                beq.s   \{name}_last            ; the place's address
                .else
                bmi.s   \{name}_last
                .endif
                .if     YMXR_PCREL
\{name}_step1:  addq.w  #1,($12345678).l
\{name}_step2:  addq.w  #1,($12345678).l
                .if     \columns=3
\{name}_step3:  addq.w  #1,($12345678).l
                .endif
                .else
\{name}_step1:  addq.l  #1,($12345678).l
\{name}_step2:  addq.l  #1,($12345678).l
                .if     \columns=3
\{name}_step3:  addq.l  #1,($12345678).l
                .endif
                .endif
                .if     YMXR_NEST
\{name}_sr:     move.w  #$2500,sr
                .endif
                UNMARK  \colour
                .if     YMXR_AEOI=0
                move.b  #\eoi,\eoir.w
                .endif
                RETURN  \{name}_x1
\{name}_last:
                .if     YMXR_PCREL
\{name}_loop1:  move.w  #0,($12345678).l
\{name}_loop2:  move.w  #0,($12345678).l
                .if     \columns=3
\{name}_loop3:  move.w  #0,($12345678).l
                .endif
                .else
\{name}_loop1:  move.l  #0,($12345678).l
\{name}_loop2:  move.l  #0,($12345678).l
                .if     \columns=3
\{name}_loop3:  move.l  #0,($12345678).l
                .endif
                .endif
                PASSEND \inst,\colour,\eoi,\eoir,\{name}_x2
\{name}_halt:   bra.w   \halt
                .if     YMXR_DEFER
\{name}_hook:   bra.w   \inst
                .endif
                .if     \columns=3
                .if     \counted=0
                ds.b    LOOK_PAD                ; the stride off 128
                .endif
                .endif
                .endm

; LPAD: padding before a handler, so that the displacement word of its page
; read, \key bytes further, is at the same address modulo 256 as \page. The
; page byte then selects a page, and the key is the index in it.
                .macro  LPAD    key,page
                ds.b    (\page-(*+\key))&255
                .endm

; LINK1 and LINKW: link the handlers of one lookup kind in bank d6, for each
; effect whose bit in the mask of that kind is set (doc/LINKER.md). \kind is
; the number of the kind in ymxr_kinds, whose description has the address of
; each handler. They write the addresses for the step, the loop, the compare
; and the key.
;
; LINKKEY then calculates the page byte of page 0 from the address of the
; handler and the reference of its effect. It is written into the handler, and
; into the table of page bytes at \kind(a4), which has LOOK_KINDS bytes for
; each effect. With callbacks, the ends of the handler are also written
; (ymxr_ends). d0 to d2, a1 to a3 and a5 are clobbered.
                .macro  LINKKEY p
                lea     \{p}_KEY(a5),a3
                move.l  a3,\{p}_KEYA(a5)
                lea     \{p}_PAGE(a5),a3
                bsr     ymxr_page0
                .endm

; LEACH: the beginning of a loop over the handlers of a kind. If the mask has
; the bit of effect d2, it returns the handler in a5, and otherwise it
; branches to \next.
                .macro  LEACH   kind,mask,next
                btst    d2,\mask+1(pc)
                beq.w   \next
                bsr     ymxr_inst
                .endm

                .macro  LINK1   p,mask,kind,counted,drop
                lea     ymxr_kinds(pc),a1       ; the kind's descriptor: rmac
                adda.w  #\kind*KD_SIZE,a1       ; reads left to right
                lea     \kind(a4),a2
                moveq   #0,d2
.l\~:           LEACH   \kind,\mask,.n\~
                lea     \{p}_PTR(a5),a3
                move.l  a3,\{p}_STEP(a5)
                move.l  a3,\{p}_LOOPW(a5)
                .if     \counted
                lea     \{p}_PTR+PLACE_LO(a5),a3
                move.l  a3,\{p}_CNTA(a5)       ; the place, compared
                .endif
                .if     \drop&YMXR_NEST
                move.l  d3,\{p}_SR(a5)
                .endif
                .if     YMXR_CALLBACKS
                bsr     ymxr_ends
                dc.w    \{p}_X1,\{p}_X2,0
                .endif
                LINKKEY \p
.n\~:           lea     LOOK_KINDS(a2),a2
                addq.w  #1,d2
                cmp.w   #4,d2
                bne.w   .l\~
                .endm

                .macro  LINKW   p,mask,kind,three,counted
                lea     ymxr_kinds(pc),a1       ; the kind's descriptor: rmac
                adda.w  #\kind*KD_SIZE,a1       ; reads left to right
                lea     \kind(a4),a2
                moveq   #0,d2
.l\~:           LEACH   \kind,\mask,.n\~
                lea     \{p}_PTR1(a5),a3
                move.l  a3,\{p}_STEP1(a5)
                move.l  a3,\{p}_LOOP1W(a5)
                lea     \{p}_PTR2(a5),a3
                move.l  a3,\{p}_STEP2(a5)
                move.l  a3,\{p}_LOOP2W(a5)
                .if     \three
                lea     \{p}_PTR3(a5),a3
                move.l  a3,\{p}_STEP3(a5)
                move.l  a3,\{p}_LOOP3W(a5)
                .endif
                .if     \counted
                lea     \{p}_PTR1+PLACE_LO(a5),a3
                move.l  a3,\{p}_CNT(a5)        ; the first place, compared
                .endif
                .if     YMXR_CALLBACKS
                bsr     ymxr_ends
                dc.w    \{p}_X1,\{p}_X2,0
                .endif
                LINKKEY \p
.n\~:           lea     LOOK_KINDS(a2),a2
                addq.w  #1,d2
                cmp.w   #4,d2
                bne.w   .l\~
                .endm

; The description of a kind of handler that steps a place:
;
; - KD_AT: the handler of each effect, a word each, counted from ymxr_tick0. A
;   link changes them if it leaves out handlers (doc/LINKER.md).
; - KD_COLS: the number of columns less 1.
; - KD_CELLS: the first loop cell. The loop word is the word before it.
; - KD_LASTP: the place of the last row in a counted kind, or 0 in a marked
;   one.
; - KD_ONCEW: the word that halts, at the beginning of the path that ends a
;   pass.
; - KD_PAGE: the page byte, or 0 in a kind without a mapping.
; - KD_SHAPE and KD_FILL: the shape and the fill kind.
; - KD_SEL and KD_PTR: the register and the place of each column.
KD_AT           equ     0
KD_COLS         equ     8
KD_CELLS        equ     10
KD_LASTP        equ     12
KD_ONCEW        equ     14
KD_PAGE         equ     16
KD_SHAPE        equ     18
KD_FILL         equ     19
KD_SEL          equ     20              ; column 1's, then 2's and 3's, four
KD_PTR          equ     22              ; bytes a column
KD_SIZE         equ     32
                .macro  KIND    first,cols,cells,lastp,page,shape,fill,s1,p1,s2,p2,s3,p3
                dc.w    \{first}0-ymxr_tick0,\{first}1-ymxr_tick0
                dc.w    \{first}2-ymxr_tick0,\{first}3-ymxr_tick0
                dc.w    \cols-1,\cells,\lastp,(\cols-1)*CELL_STRIDE+TICK_ONCEW,\page
                dc.b    \shape,\fill
                dc.w    \s1,\p1,\s2,\p2,\s3,\p3
                .endm

; The offsets in a lookup handler, measured in that of effect 0, and the
; checks that every kind has to pass.
                .macro  LOOKAT1 p,name,counted
\{p}_SEL        equ     \{name}_row-\name+3
\{p}_PTR        equ     \{name}_ptr-\name+2
\{p}_STEP       equ     \{name}_step-\name+2
\{p}_LOOPW      equ     \{name}_loop-\name+2+CELL_SIZE
\{p}_CELL       equ     \{name}_loop-\name+2
\{p}_LAST       equ     \{name}_mark-\name
\{p}_ONCEW      equ     $6000|(\{name}_halt-\{name}_mark-2)
                .if     \counted
\{p}_LASTP      equ     \{name}_cnt-\name+2
\{p}_CNTA       equ     \{name}_cnt-\name+4
                .endif
                LOOKAT  \p,\name
                .endm

                .macro  LOOKATW p,name,three,counted
\{p}_SEL1       equ     \{name}_sel1-\name+3
\{p}_PTR1       equ     \{name}_ptr1-\name+2
\{p}_STEP1      equ     \{name}_step1-\name+2
\{p}_LOOP1W     equ     \{name}_loop1-\name+2+CELL_SIZE
\{p}_SEL2       equ     \{name}_sel2-\name+3
\{p}_PTR2       equ     \{name}_ptr2-\name+2
\{p}_STEP2      equ     \{name}_step2-\name+2
\{p}_LOOP2W     equ     \{name}_loop2-\name+2+CELL_SIZE
                .if     \three
\{p}_SEL3       equ     \{name}_sel3-\name+3
\{p}_PTR3       equ     \{name}_ptr3-\name+2
\{p}_STEP3      equ     \{name}_step3-\name+2
\{p}_LOOP3W     equ     \{name}_loop3-\name+2+CELL_SIZE
                .endif
\{p}_PTR        equ     \{p}_PTR1
\{p}_CELLS      equ     \{name}_loop1-\name+2
\{p}_LAST       equ     \{name}_last-\name
\{p}_ONCEW      equ     $6000|(\{name}_halt-\{name}_last-2)
                .if     \counted
\{p}_LASTP      equ     \{name}_cnt-\name+2
\{p}_CNT        equ     \{name}_cnt-\name+4
                .endif
                LOOKAT  \p,\name
                .endm

                .macro  LOOKAT  p,name
\{p}_KEY        equ     \{name}_key-\name+3
\{p}_KEYA       equ     \{name}_key-\name-4     ; the key write's destination
\{p}_PAGE       equ     \{name}_key-\name+2
\{p}_SIZE       equ     \{name}_end-\name
\{p}_X1         equ     \{name}_x1-\name     ; the two ends, of which
                .if     YMXR_BUFFERED&YMXR_DEFER ; the loop's is the tail's
\{p}_X2         equ     \{p}_X1              ; (PASSEND), and the list
                .else                           ; names the first twice
\{p}_X2         equ     \{name}_x2-\name
                .endif
                .if     YMXR_NEST
\{p}_SR         equ     \{name}_sr-\name
                .endif
                .if     YMXR_DEFER
\{p}_HOOK       equ     \{name}_hook-\name
                .if     (\{p}_HOOK-\{p}_LAST-2)>127
                .error  "a lookup instance has its hook past a bra.s"
                .endif
                .endif
                .if     \{p}_PTR<>TICK_PTR
                .error  "a lookup instance has its place at another offset than TICK_PTR"
                .endif
                .if     (\{p}_KEY-1)<>KEY_\{p}
                .error  "a lookup instance reads its page at another offset than its KEY_ equate"
                .endif
                .if     \{p}_SIZE>256
                .error  "a lookup instance is larger than a page"
                .endif
                .endm

; LCHECK: tests that a handler reads its page at the right address modulo 256,
; and that it is inside its bank.
                .macro  LCHECK  inst,page,lo,hi
                .if     ((\page-(\{inst}_key+2))&255)<>0
                .error  "a lookup instance reads its page off the residue"
                .endif
                .if     (\inst<\lo)|(\{inst}_end>\hi)
                .error  "a lookup instance is outside its bank"
                .endif
                .endm

; LTWIN: tests that a handler in bank 1 is BANK bytes after the same one in
; bank 0.
                .macro  LTWIN   inst
                .if     (\{inst}b-\inst)<>BANK
                .error  "a lookup instance of bank 1 is apart from its twin in bank 0"
                .endif
                .endm


                .if     YMXR_MAP
; The offset of the displacement word of the page read, in a handler of each
; kind. Before it come the mark of the monitor, the write of the select, the
; writes of the columns before the one with the lookup, and the move of the
; key. rmac places a handler by these offsets before it has assembled one.
LOOK_MK         equ     6*YMXR_PERF             ; the monitor's mark
LOOK_KW         equ     10-(2*YMXR_PCREL)       ; the key's write
LOOK_RD         equ     8-(2*YMXR_PCREL)        ; a column's read
KEY_LK          equ     LOOK_MK+6+LOOK_KW+2
KEY_LC          equ     LOOK_MK+6+LOOK_KW+2
KEY_LN          equ     LOOK_MK+6+LOOK_KW+2
KEY_LT          equ     LOOK_MK+6+LOOK_RD+6+LOOK_KW+2
KEY_LV          equ     LOOK_MK+6+LOOK_RD+6+LOOK_KW+2
KEY_LE          equ     LOOK_MK+6+LOOK_RD+6+LOOK_KW+2
KEY_LF          equ     LOOK_MK+6+LOOK_KW+2
KEY_LB          equ     LOOK_MK+6+LOOK_RD+6+LOOK_RD+6+LOOK_KW+2
KEY_LG          equ     KEY_LB
KEY_LH          equ     KEY_LV
LOOK_KINDS      equ     10
; The distance between the references of two effects, modulo 256. It is the
; size of a marked handler of three columns. The padding before each handler
; puts its page read at e * LOOK_STRIDE after that of effect 0, modulo 256,
; where the pages of effect e are.
;
; With a distance of 128, two effects would have their reads at the same
; address modulo 256. If the code of such a handler is 128 bytes, it therefore
; has two bytes after its last instruction (TICKWL). In a buffered core with
; deferred starts, the path of the loop ends in a bra.w to the end of a pass
; (ticks.S, PASSEND), instead of an end of interrupt and an rte.
LOOK_CODE       equ     96+(8*YMXR_CALLBACKS)+(4*YMXR_NEST)+(12*(1-YMXR_AEOI))+(18*YMXR_PERF)+(12*(1-YMXR_PCREL))+(4*YMXR_DEFER)+((YMXR_BUFFERED&YMXR_DEFER)*(2-(6*(1-YMXR_AEOI))-(4*YMXR_CALLBACKS)))
                .if     (LOOK_CODE&127)=0
LOOK_PAD        equ     2
                .else
LOOK_PAD        equ     0
                .endif
LOOK_STRIDE     equ     LOOK_CODE+LOOK_PAD
                .endif
