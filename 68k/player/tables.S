; tables.S - the timer of each effect, the registers of the targets with
; several registers, and the parked place.

; The effects for which this player has the code of the frame and the general
; handler, one bit each. Init patches and links only these. The complete core
; has all four, and a link writes the effects that the song uses
; (doc/LINKER.md).
ymxr_k_effect:  dc.w    $000F
; The effects for which this player has a handler of each kind, one bit each.
; Init links only these. A link writes the effects that start a source of that
; kind.
ymxr_k_square:  dc.w    $000F
ymxr_k_one:     dc.w    $000F
ymxr_k_counted: dc.w    $000F
ymxr_k_two:     dc.w    $000F
ymxr_k_three:   dc.w    $000F
ymxr_k_envelope: dc.w   $000F
ymxr_k_countedthree: dc.w $000F
                .if     HEADS
; What the head of an effect has to test besides the source column, one bit for
; each effect. A link reads every row that leaves the source of the effect
; unset, and sets a bit if one of these rows needs the test (doc/LINKER.md):
;
; - ymxr_k_target: a row that sets the target or the cut
; - ymxr_k_control: a row that sets the mapping, or the control column without
;   a count
; - ymxr_k_count: a row with a count
;
; If the bit in ymxr_k_target is clear, init writes a shorter head for the
; effect (play.S, ymxr_head2).
ymxr_k_target:  dc.w    $000F
ymxr_k_control: dc.w    $000F
ymxr_k_count:   dc.w    $000F
                .endif
; The effects whose code has the call of ymxr_restart (restart.S). Init writes the
; reads of that routine if the player has it.
ymxr_k_restart: dc.w    $000F
; The handlers for a sync target, in the block of that kind.
                PIECE   synced_6
ymxr_k_synced:  dc.w    $000F
                ENDPIECE synced_6
; The effects whose code has the part for the remap, for the cut and for
; deferred starts, one bit each. If the bit is set and the tune uses this
; feature, init writes the branches to it.
                .if     YMXR_MAP
ymxr_k_map:     dc.w    $000F
ymxr_k_cut:     dc.w    $000F
                .endif
                .if     YMXR_DEFER
ymxr_k_defer:   dc.w    $000F
                .endif

; For each kind, a table with the handler of each effect. A start reads its
; handler from there, because a link moves the handlers when it leaves some
; out.
                .macro  AT      kind,first
ymxr_at_\kind:  dc.w    \{first}0-ymxr_at_\kind,\{first}1-ymxr_at_\kind
                dc.w    \{first}2-ymxr_at_\kind,\{first}3-ymxr_at_\kind
                .endm
                AT      tick,ymxr_tick
                .if     YMXR_DEFER|YMXR_MAP|YMXR_CODED
                AT      square,ymxr_sq
                AT      one,ymxr_one
                .endif
                .if     YMXR_LOOPS
; The effects that use a handler for each row of a short loop (ticks.S, ROWS).
; If there is none, init does not look for short loops. A link writes the
; effects for which it keeps these handlers. The complete core has the
; handlers, and plays without them.
                PIECE   loop_2
                .if     YMXR_LOOPS=1
ymxr_k_four:    dc.w    $000F
                .else
ymxr_k_four:    dc.w    $0000
                .endif
                .if     YMXR_MAP=0
                AT      square,ymxr_sq
                .endif
                ENDPIECE loop_2
                .endif
                .if     YMXR_MAP
; The effects for which this player has a lookup handler of each kind, one bit
; each. Init links only these. A link writes the effects that map a source of
; that kind.
ymxr_k_lk:      dc.w    $000F
ymxr_k_lc:      dc.w    $000F
ymxr_k_lt:      dc.w    $000F
ymxr_k_ln:      dc.w    $000F
ymxr_k_lb:      dc.w    $000F
ymxr_k_lv:      dc.w    $000F
ymxr_k_le:      dc.w    $000F
ymxr_k_lf:      dc.w    $000F
ymxr_k_lg:      dc.w    $000F
ymxr_k_lh:      dc.w    $000F
                .endif

; What a start needs of the timer of an effect. The first word is its vector,
; through which it finds the running handler. The others are its control
; register, its installer as an offset from this table, which is 0 without
; deferred starts, the mask of the select in that register, and the shift of
; the select to that mask. Bit 7 of the shift is set if two timers share the
; register.
                .macro  TIMERAT vector,ctrl,inst,mask,shift
                .if     YMXR_DEFER
                dc.w    \vector,\ctrl,\inst-ymxr_timers
                .else
                dc.w    \vector,\ctrl,0
                .endif
                dc.b    \mask,\shift
                .endm
; The four timers, in the block of the effects.
                PIECE   effects_9
ymxr_timers:    TIMERAT $134,$FA19,ymxr_inst0,$07,$00
                TIMERAT $110,$FA1D,ymxr_inst1,$07,$80
                TIMERAT $120,$FA1B,ymxr_inst2,$07,$00
                TIMERAT $114,$FA1D,ymxr_inst3,$70,$84
; The callback of each effect, a long each. If it is 0 or higher, init ends
; every handler of the effect in a jmp (xxx).l to it. If it is negative, they
; end in an rte (init.S, ymxr_ends). Init of the SNDH core writes the four
; before that of the player runs (BINARIES.md 2.7).
                .if     YMXR_CALLBACKS
ymxr_jumps:     dc.l    -1,-1,-1,-1
                .endif
; The bit of each timer in its mask register, and the address of that register,
; for MASK (effect.S). The entry of a timer is at the address of its vector less
; $110 (MASKOF). From ymxr_emasks on, there is also one for each effect, eight
; bytes apart as in ymxr_timers. The buffered player uses only the first table,
; for a pitch source, and has it in pitch.S.
                .if     (YMXR_MAP|YMXR_DEFER)&(YMXR_CODED=0)
ymxr_masks:     dc.w    $10,$FA15,$20,$FA15     ; $110 and $114, Timers D and C
                dc.w    0,0,0,0
                dc.w    $01,$FA13               ; $120, Timer B
                dc.w    0,0,0,0,0,0,0,0
ymxr_emasks:    dc.w    $20,$FA13               ; $134, Timer A, and effect 0
                .if     YMXR_DEFER
                dc.w    0,0,$10,$FA15,0,0,$01,$FA13,0,0,$20,$FA15
                .endif
                .endif
                ENDPIECE effects_9

                PIECE   several_2
; The targets with several registers (SPEC.md 2.1), from target 14. Each has
; eight bytes, with a register and the number of its column for each write.
; The column with the marker is last, so that the move that writes it leaves
; the marker in N, where the handler tests it.
ymxr_wide:      dc.b    0,0,  1,1,  0,0,  0,0   ; 14 setToneA:     R0 R1
                dc.b    2,0,  3,1,  0,0,  0,0   ; 15 setToneB:     R2 R3
                dc.b    4,0,  5,1,  0,0,  0,0   ; 16 setToneC:     R4 R5
                dc.b    0,0,  8,2,  1,1,  0,0   ; 17 setVoiceA:    R0 R1 R8
                dc.b    2,0,  9,2,  3,1,  0,0   ; 18 setVoiceB:    R2 R3 R9
                dc.b    4,0, 10,2,  5,1,  0,0   ; 19 setVoiceC:    R4 R5 R10
                dc.b   11,0, 12,1,  0,0,  0,0   ; 20 setEnvelope:  R11 R12
                dc.b   11,0, 12,1, 13,2,  0,0   ; 21 setBuzzer:    R11 R12 R13
                dc.b    8,1,  6,0,  0,0,  0,0   ; 22 setNoiseA:    R6 R8
                dc.b    9,1,  6,0,  0,0,  0,0   ; 23 setNoiseB:    R6 R9
                dc.b   10,1,  6,0,  0,0,  0,0   ; 24 setNoiseC:    R6 R10
                ENDPIECE several_2
; The sync targets, which follow setNoiseC in the table, in the block of their
; handler (handlers.S).
                PIECE   synced_5
                dc.b    0,0,  1,1,  0,0,  0,0   ; 25 syncToneA:    R0 R1
                dc.b    2,0,  3,1,  0,0,  0,0   ; 26 syncToneB:    R2 R3
                dc.b    4,0,  5,1,  0,0,  0,0   ; 27 syncToneC:    R4 R5
                ENDPIECE synced_5
; The counted handlers. The buffered player also uses this table for a source
; with a cut (buffer.S, ymxr_bshapes). A link can need that without the start
; for several columns, so in that player the table is in the block of its kind
; (doc/LINKER.md).
                .if     YMXR_CODED
                PIECE   counted_3
                AT      counted,ymxr_cnt
                ENDPIECE counted_3
                .endif
                PIECE   several_3
                .if     YMXR_CODED=0
                AT      counted,ymxr_cnt
                .endif
                AT      two,ymxr_two
                AT      three,ymxr_three
                AT      envelope,ymxr_env
                AT      countedthree,ymxr_cwide
                ENDPIECE several_3
; The handlers for a sync target, in the block of that kind. A start compares
; the running handler with this one. For a handler that is left out, a link
; writes 0, which is the first byte of the table (doc/LINKER.md).
                PIECE   synced_2
ymxr_z_synced:
                AT      synced,ymxr_syn
                ENDPIECE synced_2

; The parked place, for a timer that a row has not started yet. It is a row
; with a marker that does not repeat. If the timer ticks, it writes $80 to R0
; and stops (SPEC.md 5.2.1).
ymxr_park:      dc.b    $80
                .even
