; load.S - with the raster monitor in, the load of a frame: the cycles its
; ticks need, which the play call burns as a yellow bar (play.S,
; buffer.S). No tick counts for it. Once a frame, after the advance, the
; load is computed from what the player has: each running timer's select
; and count set its ticks a frame, a source that plays once has no more
; ticks than rows left, and the word before the handler the timer's
; vector is aimed at is the cycles of a tick (ticks.S, COST).
;
; Where the load is an estimate: a source that plays once counts from row
; 0 at a start without the place's reset, to its last row where a marker
; comes before it, and the rows of the cut it started under where a row
; changes the cut; and the frame of a deferred start's switch counts at the
; source and the rate before it.
;
; The fields of a record are FX_LOADN to FX_LOADL (equates.S). The ticks
; are in eighths, rounded down, so a timer slower than the frame adds its
; share of a tick to each frame.
;
; The ticks come inside the bar as well, and each makes it longer. Where
; they need a share r of the frame, their marks among them, they need r of
; the bar, so a bar as long as the load S is S (1 - r) of the turns the
; call burns (BURN), and none with r at 1 or above. A frame at 50 Hz is
; 5,013 turns, and the mark of a tick of one column is 40 cycles on 184, so
; r is S over 4,118, and S over 4,096 here: one multiplication. For the
; other ticks, at 50 Hz, r is at most 12 in a hundred below the share they
; need, and 22 above.
;
; The routines below run before the bar, with the background put back, so
; neither the red band nor the yellow one has their cycles in it.
                .if     (CPU_CLOCK/(32*50))<>5013
                .error  "a frame at 50 Hz is other than 5,013 turns"
                .endif

; Each effect's timer: its vector, its control register, the mask of its
; select in that register and the shift to bits 2 to 0.
TIMER_VEC       equ     0
TIMER_CTRL      equ     2
TIMER_MASK      equ     4
TIMER_SHIFT     equ     5
TIMER_SIZE      equ     6
ymxr_loadv:     dc.w    $134,$FA19
                dc.b    $07,0
                dc.w    $110,$FA1D
                dc.b    $07,0
                dc.w    $120,$FA1B
                dc.b    $07,0
                dc.w    $114,$FA1D
                dc.b    $70,4
; The prescaler of each select, 1 to 7.
ymxr_loadp:     dc.w    4,10,16,50,64,100,200

; The cycles of d0.l ticks, below 65,536, of the handler the vector at
; \vec is aimed at added to d4: the word before the handler; on a target
; of a sync, bit 15 set, the pads its sync runs past the first as well, and
; with copy from frame, the loop word TWS_COPYW, COST_SYNCC in place of
; COST_SYNC. d1, d2 and a1 clobbered.
                .macro  LOADSUM vec
                movea.w \vec,a1
                movea.l (a1),a1
                move.w  -COSTW(a1),d1
                bpl.s   .cost\~
                and.w   #$7FFF,d1
                cmp.w   #TWS_COPYW,TWC_LAST(a1)
                bne.s   .row\~
                sub.w   #COST_SYNC-COST_SYNCC+(2*COST_ABS),d1
.row\~:         move.w  #TWS_D1,d2              ; TPAD bytes a pad, COST_STEP
                sub.w   TWS_FIRST(a1),d2        ; cycles each
                add.w   d2,d2
                add.w   d2,d2
                add.w   d2,d1
.cost\~:        mulu    d0,d1
                add.l   d1,d4
                .endm
; The turns of the bar in d0.w, out of the load d4.l, eighths of a cycle.
                .macro  LOADBAR
                move.l  d4,d0                   ; no tick: no turn
                beq.s   .set\~
                lsr.l   #6,d4                   ; 4 S, S in turns of 32 cycles
                move.w  d4,d1
                mulu    d1,d1
                swap    d1                      ; S over 4,096 of S
                move.w  d4,d0
                lsr.w   #2,d0
                sub.w   d1,d0
                bcc.s   .set\~
                moveq   #0,d0                   ; r at 1 or above
.set\~:
                .endm
                .if     COST_STEP<>(4*TPAD)
                .error  "a pad of a tick's sync is apart from 4 cycles a byte"
                .endif

; The load of the frame ahead. In the player without the ring, a0 the
; workspace, d0.w on return the turns of the bar (BURN). In the buffered
; player, which the advance calls with a0 the workspace and a2 the slot,
; the ticks of the frame, a word an effect at BS_LOAD(a2). d0 to d5, a1
; and a3 to a5 clobbered.
ymxr_load:      lea     WS_FX(a0),a3
                .if     YMXR_BUFFERED
                lea     BS_LOAD(a2),a5
                .else
                lea     ymxr_loadv(pc),a5
                moveq   #0,d4
                .endif
                moveq   #0,d5
.effect:
                .if     YMXR_BUFFERED
                moveq   #0,d0                   ; no tick
                btst    d5,WS_EFFECTS(a0)
                beq.w   .next
                moveq   #7,d1                   ; the select, 0 where a row
                and.b   FX_SELECT(a3),d1        ; stopped the timer
                beq.w   .next
                .else
                btst    d5,WS_CLAIM+CL_CLAIMS(a0)   ; the host has the timer
                beq.w   .next
                movea.w TIMER_CTRL(a5),a1
                moveq   #0,d1
                move.b  (a1),d1
                and.b   TIMER_MASK(a5),d1
                beq.w   .next                   ; stopped
                move.b  TIMER_SHIFT(a5),d2
                lsr.b   d2,d1
                .endif
                moveq   #0,d0
                move.b  FX_LOADN(a3),d0
                beq.s   .started
                bsr.w   ymxr_loadn
.started:
                .if     YMXR_DEFER
                tst.b   FX_PENDING(a3)
                bne.w   .pending
                .endif
.rate:          lsl.w   #8,d1
                move.b  FX_COUNT(a3),d1
                cmp.w   FX_LOADR(a3),d1
                bne.w   .new
.same:          moveq   #0,d0
                move.w  FX_LOADT(a3),d0
                move.l  FX_LOADL(a3),d2
                bmi.s   .ticks                  ; the source repeats
                cmp.l   d0,d2
                bcc.s   .left
                move.l  d2,d0
.left:          sub.l   d0,d2
                move.l  d2,FX_LOADL(a3)
.ticks:
                .if     YMXR_BUFFERED=0
                LOADSUM TIMER_VEC(a5)
                .endif
.next:
                .if     YMXR_BUFFERED
                move.w  d0,(a5)+
                .else
                addq.l  #TIMER_SIZE,a5
                .endif
                lea     FX_SIZE(a3),a3
                addq.w  #1,d5
                cmp.w   #4,d5
                bne.w   .effect
                .if     YMXR_BUFFERED=0
                LOADBAR
                .endif
                rts
; Another rate: the ticks of a frame, its length over the prescaler times
; the count, a count of 0 for 256; $FFFF where they are more.
.new:           move.w  d1,FX_LOADR(a3)
                moveq   #0,d2
                move.b  d1,d2
                bne.s   .count
                move.w  #256,d2
.count:         lsr.w   #8,d1
                add.w   d1,d1
                lea     ymxr_loadp-2(pc),a1
                move.w  (a1,d1.w),d1
                mulu    d1,d2
                move.l  WS_LOADF(a0),d0
                divu    d2,d0
                bvc.s   .fits
                moveq   #-1,d0
.fits:          move.w  d0,FX_LOADT(a3)
                bra.w   .same
                .if     YMXR_DEFER
; A start pending: the timer runs at the rate before it, until the switch.
.pending:
                .if     YMXR_BUFFERED
                tst.b   FX_ARATE(a3)            ; a row wrote the running
                bmi.w   .rate                   ; timer's rate since
                bra.w   .same
                .else
                movea.w TIMER_VEC(a5),a1        ; the switch aims the vector
                movea.l (a1),a1                 ; at the armed handler, and
                cmpa.l  FX_ARMED(a3),a1         ; the record follows in a
                bne.w   .same                   ; later row
                moveq   #0,d0
                move.b  FX_LOADA(a3),d0
                beq.w   .rate
                sf      FX_LOADA(a3)
                bsr.s   ymxr_loadn
                bra.w   .rate
                .endif
                .endif

; The source d0 started at row 0 in the record a3: its rows, or those of
; the running cut, where it plays once, and below 0 where it repeats. d0,
; d2, a1 and a4 clobbered.
ymxr_loadn:     sf      FX_LOADN(a3)
                move.b  d0,FX_LOADS(a3)
                lsl.w   #3,d0
                lea     WS_SOURCES-8(a0),a4
                adda.w  d0,a4
                movea.l (a4)+,a1                ; row 0
                move.l  (a4),d0                 ; the loop cell, 0 where it
                beq.s   .once                   ; plays once, or a tag
                moveq   #-1,d2
                cmp.l   #-2,d0
                bge.s   .rows
                cmp.l   #-8,d0                  ; copy from frame
                beq.s   .rows
                tst.l   WS_WIDE-WS_SOURCES-4(a4)    ; the cell of a tagged one
                bne.s   .rows
.once:          move.l  DT_ROWS-DT_PAYLOAD(a1),d2
                .if     YMXR_MAP
                moveq   #0,d0
                move.b  FX_CRUN(a3),d0
                beq.s   .whole
                movea.l WS_TUNE(a0),a1          ; the cut's rows F to L, as
                adda.l  TF_CUTS(a1),a1          ; cut.S, XROWS
                lsl.w   #3,d0
                move.l  -2(a1,d0.w),d2
                sub.l   -6(a1,d0.w),d2
                addq.l  #1,d2
.whole:
                .endif
                lsl.l   #3,d2
.rows:          move.l  d2,FX_LOADL(a3)
                rts

                .if     YMXR_BUFFERED
; The load of the frame of the slot a3, which the play call has run, a0
; the workspace: its ticks by the handlers the vectors are aimed at now,
; d0.w the turns of the bar (BURN). d1 to d5, a1, a4 and a5 clobbered.
ymxr_loadb:     lea     BS_LOAD(a3),a4
                lea     ymxr_loadv(pc),a5
                moveq   #0,d4
                moveq   #0,d5
.effect:        moveq   #0,d0
                move.w  (a4)+,d0
                beq.s   .next
                btst    d5,WS_CLAIM+CL_CLAIMS(a0)   ; the host has the timer
                beq.s   .next
                LOADSUM TIMER_VEC(a5)
.next:          addq.l  #TIMER_SIZE,a5
                addq.w  #1,d5
                cmp.w   #4,d5
                bne.s   .effect
                LOADBAR
                rts
                .endif
