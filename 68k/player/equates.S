; equates.S - the raster monitor's figures, the offsets of the bound tune,
; the image, a DTX1 table and the workspace, and the addresses of the chip
; and the MFP.

MFP_VECTOR      equ     $FFFFFA17       ; bits 7 to 4 the vector's high half,
                                        ; bit 3 the software end of interrupt

; The raster monitor (load.S, ticks.S).
PERF_SYNC       equ     5400            ; the wait's ceiling, over a frame
                                        ; of turns, so a call from
                                        ; anywhere runs on
PERF_FRAME      equ     $700            ; the work of the call itself
PERF_BAR        equ     $770            ; the load of the frame ahead
PERF_COLOUR     equ     $FFFF8240       ; the background
; The colour of each effect's ticks, which a tick combines with the
; background by an exclusive or (ticks.S, MARK). Over black and white, and
; over the two colours above, the four are apart from one another and from
; those two.
PERF_FX0        equ     $473            ; green over black
PERF_FX1        equ     $047            ; blue
PERF_FX2        equ     $707            ; magenta
PERF_FX3        equ     $777            ; white
PERF_BEAM       equ     $FFFF8209       ; the video address counter's low
                                        ; byte, which moves while the chip
                                        ; fetches pixels
; What the monitor adds to the layouts below, 0 without it: the cycles
; before a handler, the load's fields of a record, of the four records, of
; those and the workspace's together, and of a slot (load.S).
                .if     YMXR_PERF
COSTW           equ     2
LOAD_FX         equ     12
LOAD_FXS        equ     48
LOAD_WS         equ     4
LOAD_BASE       equ     52
LOAD_BS         equ     8
                .else
COSTW           equ     0
LOAD_FX         equ     0
LOAD_FXS        equ     0
LOAD_WS         equ     0
LOAD_BASE       equ     0
LOAD_BS         equ     0
                .endif
; The cycles of a tick on the ST, the interrupt's entry and the rte among
; them, in the player without the monitor (doc/performance.md, The cycles
; of a tick on the ST). A handler of copy from frame writes immediates
; as a source of one row does, 24 cycles a column past the first. A tick
; of a target of a sync is at a sync length of 1.
                .if     YMXR_AEOI=0
COST_ONE        equ     140             ; a source of one row
COST_SQ         equ     164             ; a square
COST_ROW        equ     184             ; one column
COST_SYNC       equ     440             ; a target of a sync
COST_SYNCC      equ     300             ; and copy from frame on one
                .else
COST_ONE        equ     104
COST_SQ         equ     128
COST_ROW        equ     148
COST_SYNC       equ     404
COST_SYNCC      equ     280
                .endif
COST_COL        equ     64              ; each column past the first
COST_CNT        equ     20              ; counted, or under a cut
COST_KEY        equ     24              ; a transformation
COST_COPY       equ     24
COST_STEP       equ     64              ; a step of the sync length
COST_ABS        equ     12*(1-YMXR_PCREL)   ; a column read through an
                                        ; absolute address
COST_MARK       equ     40              ; the monitor's mark and its other
                                        ; end, which the bar leaves out

; The bound tune (BINARIES.md).
TF_VERSION      equ     4
TF_RATE         equ     6
TF_EFFECTS      equ     8
TF_SOURCES      equ     9
TF_SYNC         equ     10              ; bit 7: a tune that syncs a voice
TF_STATE        equ     12
TF_IMAGE        equ     16
TF_TABLE        equ     20              ; where this tune's table is in it
TF_INDEX        equ     24
                .if     YMXR_MAP
TF_TRANS        equ     24              ; version 10: the transformations'
                                        ; block, a signed long from the
                                        ; bound tune's first byte, and the
                                        ; source index 4 bytes on;
                                        ; version 11: the block, or 0
TF_CUTS         equ     28              ; version 11: the cut index, a
                                        ; signed long from the bound
                                        ; tune's first byte, and the
                                        ; source index 4 bytes on
                .endif

; The image's format block (DTX, abi.md 1), and its slots.
IM_FORMAT       equ     16
IM_VARIANT      equ     19
IM_INIT         equ     0
IM_METADATA     equ     4
IM_ADVANCE      equ     12
IM_POINTER      equ     8               ; the state block's row pointer, which
                                        ; an advance leaves at column 0's value

; A DTX1 table's header, and where a source's rows begin (DTX, SPEC.md 1).
DT_VARIANT      equ     3
DT_ROWS         equ     4
DT_COLUMNS      equ     8
DT_REPEAT       equ     10
DT_PAYLOAD      equ     16

; The distance from one register's frame value to the next (copy.S,
; ymxr_fv): a frame value, its register, and the header of the next one's
; source of one row.
FV_STRIDE       equ     14

; The workspace.
WS_TUNE         equ     0               ; the bound tune
WS_IMAGE        equ     4               ; the image in it
WS_ROWS         equ     8               ; rows to the last, or to the wrap
WS_R            equ     12
WS_RR           equ     16
WS_EFFECTS      equ     20              ; a byte: the effects the tune runs
WS_ARMING       equ     22              ; a byte: set while a deferred start
                                        ; is armed, so widestart patches the
                                        ; record's mirror and the other bank,
                                        ; and lstart with the lookup; 1 while
                                        ; lstart fills an arming's page alone
WS_VECTOR       equ     21              ; a byte: the MFP's vector register as
                                        ; init found it, kept where the player
                                        ; runs automatic end of interrupt
WS_CDIRTY       equ     23              ; a byte: set by init and by each row
                                        ; that sets a column of an effect, in a
                                        ; tune that copies from frame, so the
                                        ; frame reads the effects' records
                                        ; again (play.S, ymxr_cregs)
WS_SOURCES      equ     24              ; a source's first row and its loop
                                        ; cell, eight bytes each, resolved at
                                        ; init: the source column's seven bits
                                        ; reach 127, so the room is there whether
                                        ; the tune names that many or one. A
                                        ; start indexes it off the workspace
                                        ; with a byte's displacement, so it is
                                        ; first
WS_WIDE         equ     1040            ; a source of several columns: its loop
                                        ; cell and the stride from one column
                                        ; to the next, eight bytes each and one
                                        ; a source, resolved at init beside it
WS_FX           equ     2056            ; four effects, FX_SIZE each. The
                                        ; instances below add FX_SIZE a time
                                        ; rather than multiplying: rmac reads
                                        ; an expression left to right, so
                                        ; WS_FX+FX_SIZE*2 is (WS_FX+FX_SIZE)*2
FX_TARGET       equ     0               ; the target the player keeps
FX_SELECT       equ     1               ; the select it last read
FX_COUNT        equ     2               ; the count it last read
FX_SHAPE        equ     3               ; which handler the timer's vector
                                        ; points at: 0 the general one, $FF
                                        ; the square's, 1 the one-row
                                        ; source's. The last two encode the
                                        ; place as an immediate. 2 and 3 the
                                        ; handlers of two and three columns,
                                        ; 4 to 6 the counted ones of one to
                                        ; three, and 7 to 9 the counted ones
                                        ; with a marked source, under a cut
FX_FIRST        equ     4               ; the place at row 0: the running
                                        ; source's first row, and the first row
                                        ; of the column the running handler
                                        ; writes first where it writes several
FX_FIRST2       equ     8               ; the same for the second column a
FX_FIRST3       equ     12              ; handler of several writes, and the
                                        ; third
FX_ROWS         equ     16              ; R of the running source, where it
                                        ; has several columns or is counted
                .if     (YMXR_BUFFERED=0)|(YMXR_DEFER=0)
FX_PENDING      equ     20              ; a byte: a deferred start is armed
                                        ; and the running handler hooked
                .endif
FX_HOOKW        equ     22              ; the word the hook wrote over
FX_ARMED        equ     24              ; the handler the armed start aims at
FX_HOOK         equ     28              ; the hooked word's address
                .if     YMXR_BUFFERED
; The buffered core keeps that address in the installer.
FX_ACN          equ     28              ; a byte: the count of a pending start,
                                        ; from a row that writes the rate on
FX_ARATE        equ     29              ; a byte: whose rate the record has
                                        ; (below)
                .endif
ARMOFF          equ     32              ; the mirror: the armed start's target,
                                        ; shape, places at row 0 and R, at
                                        ; the offsets above plus ARMOFF
FX_APLACE       equ     52              ; the row the armed start is at
FX_ABANK        equ     56              ; the bank it is armed in, 0 or BANK
                .if     YMXR_MAP
; Lookup state (SPEC.md 1.10.3): kept mapping for later starts, running
; mapping for current ticks, and a square's row-0 level for place reset.
; Mapping 0 is identity; 1 to 127 select tables. Each bank records the
; fallback page it selects and each fallback page's transformation and
; fill kind: 0 plain, 1 marker mirror, 2 setR7 ports (ymxr_fill).
;
; A start and a remap into a lookup instance cache it: FX_LBYTE the
; address of its page byte, FX_LHIGH the page byte of the effect's first
; fallback page, FX_LBANK its bank and FX_LKEY the fill kind of its
; source, and FX_LOK set where the record describes the running handler
; and no start is pending. A remap between two transformations reads
; FX_LOK alone to use the cache. A start of any other handler and the
; arming of a deferred start clear FX_LOK. FX_LKEY is the transformation
; and the fill kind as one word, its first byte written before each
; compare with a page.
;
; Init writes the effect's tables (ymxr_prefill): FX_LMAPS the address 1
; below the table of each fill kind, whose byte n - 1 is the page of
; transformation n, in 256 bytes from the effect's reference (ymxr_ref),
; or 0 outside the pages init fills; and FX_LFB the page of its first
; fallback page, 0 for an effect without one. A start caches the table of
; its fill kind in FX_LMAP, whose four bytes are init's counts until
; then. FX_LCUR is the page byte a start writes.
                .if     YMXR_DEFER
FX_MAP          equ     21              ; the kept mapping
FX_AMAP         equ     33              ; an armed start's mapping and its
FX_ALEVEL       equ     34              ; square's level at row 0, in the
                                        ; mirror's bytes of FX_SELECT and
                                        ; FX_COUNT, which the arming leaves
                                        ; as they are; the switch copies the
                                        ; two into FX_RUN and FX_LEVEL
FX_LEVEL        equ     58              ; the running square's level at row 0
FX_RUN          equ     59              ; the running source's mapping
FX_USE          equ     60              ; the page in use, bank 0's then 1's
FX_LBANK        equ     62              ; the bank of the cache
FX_ACUT         equ     63              ; an armed start's cut, and bit 7
                                        ; where its place is the cut's
                                        ; first row
FX_PAGE         equ     64              ; two bytes a page, 4 a bank
FX_LBYTE        equ     72              ; the cache: the page byte's address
FX_LKEY         equ     76              ; a transformation, and the fill kind
FX_LHIGH        equ     78              ; the page byte of the first fallback
FX_LOK          equ     79              ; the cache in force
FX_LMAP         equ     80              ; the table of the cache's fill kind
FX_LN           equ     80              ; init's: an effect's pages, their
FX_LRES         equ     81              ; offset modulo 256, their fill
FX_LFORMS       equ     82              ; kinds, and its last entry plus 1
FX_LLAST        equ     83
FX_LMAPS        equ     84              ; the three fill kinds' tables
FX_LCUR         equ     96              ; the page byte a start writes
FX_LFB          equ     97              ; the page of the first fallback
FX_CUT          equ     98              ; the kept cut
FX_CRUN         equ     99              ; the running cut
                .if     YMXR_BUFFERED
; The buffered player's model of the running handler (below); the model
; of the timer's ticks (FX_MODEL); the model of an armed start's handler,
; ARMOFF past the first, which an arming writes as a start writes the
; record and the switch copies (deferred.S, ymxr_take), and the effect
; there too; a byte the arming's EMARK writes; the bank the running
; handler is in, 0 or BANK; and the anchor of rule 4 (FX_ANCHOR).
FX_BLOOK        equ     100
FX_BSEL         equ     101
FX_BFX          equ     102
FX_MODEL        equ     104
FX_AMARK        equ     FX_MODEL+1+ARMOFF
FX_DEFERS       equ     136             ; set where the effect defers a start
FX_BBANK        equ     138
FX_ANCHOR       equ     140
FX_FSTART       equ     164
FX_XD           equ     168
FX_XE           equ     170
FX_XDD          equ     172
FX_XC           equ     175
FX_XN           equ     182
FX_XR           equ     183
FX_FPH          equ     184
FX_FPHF         equ     188
FX_ROWF         equ     190
FX_APASS        equ     191
FX_SIZE         equ     192+LOAD_FX
WS_TRANS        equ     2824+LOAD_FXS
WS_BASE         equ     2828+LOAD_BASE
                .if     ((FX_BLOOK+ARMOFF)<(FX_MODEL+28))|((FX_BFX+ARMOFF)>=FX_AMARK)
                .error  "the armed start's model overlaps the record"
                .endif
                .else
FX_SIZE         equ     100+LOAD_FX
WS_TRANS        equ     2456+LOAD_FXS   ; the transformations' block, a long
WS_BASE         equ     2460+LOAD_BASE
                .endif
                .else
FX_RUN          equ     20
FX_MAP          equ     21
FX_USE          equ     22
FX_LEVEL        equ     23
FX_PAGE         equ     24
FX_LBYTE        equ     28
FX_LKEY         equ     32
FX_LHIGH        equ     34
FX_LOK          equ     35
FX_LMAP         equ     36
FX_LN           equ     36
FX_LRES         equ     37
FX_LFORMS       equ     38
FX_LLAST        equ     39
FX_LMAPS        equ     40
FX_LCUR         equ     52
FX_LFB          equ     53
FX_CUT          equ     54
FX_CRUN         equ     55
                .if     YMXR_BUFFERED
; The buffered player's model of the running handler, which the advance
; reads in place of the vector and the handler's first register (buffer.S,
; ymxr_brun; lookup_kinds.S, ymxr_kindof): $FF where the handler is the
; lookup instance of the running source's kind, 0 where it is the handler
; of FX_SHAPE through the identity, and the first register as the start
; wrote it at TICK_SEL, a word a start through the identity writes in one
; move. FX_BFX is the effect's number, 0 to 3,
; which init writes (buffer.S, ymxr_bring) for the routines of a start
; through a transformation, which keep the effect in no register. Init's
; clear of a record covers a long at a time, so the record is a long's
; multiple. The model of the timer's ticks follows (FX_MODEL).
FX_BLOOK        equ     56
FX_BSEL         equ     57
FX_BFX          equ     58
FX_MODEL        equ     60
FX_FSTART       equ     88
FX_XD           equ     92
FX_XE           equ     94
FX_XDD          equ     96
FX_XC           equ     99
FX_XN           equ     106
FX_XR           equ     107
FX_FPH          equ     108
FX_FPHF         equ     112
FX_ROWF         equ     114
FX_SIZE         equ     116+LOAD_FX
WS_TRANS        equ     2520+LOAD_FXS
WS_BASE         equ     2524+LOAD_BASE
                .else
FX_SIZE         equ     56+LOAD_FX
WS_TRANS        equ     2280+LOAD_FXS
WS_BASE         equ     2284+LOAD_BASE
                .endif
                .endif
                .if     (WS_FX+(4*FX_SIZE))<>WS_TRANS
                .error  "the transformations' long is apart from the records"
                .endif
                .if     (WS_TRANS+4+LOAD_WS)<>WS_BASE
                .error  "the claims block is apart from the transformations' long"
                .endif
                .if     (FX_SIZE&3)<>0
                .error  "an effect's record is off a long's multiple"
                .endif
                .if     YMXR_BUFFERED
                .if     FX_BFX>=FX_SIZE
                .error  "the model of the running handler is past an effect's record"
                .endif
                .endif
                .if     FX_LN<>FX_LMAP
                .error  "init's counts are apart from FX_LMAP"
                .endif
                .else
                .if     YMXR_DEFER
                .if     YMXR_BUFFERED
FX_BBANK        equ     58              ; the bank the running handler is
FX_MODEL        equ     60              ; in, 0 or BANK, and the model; a
FX_ANCHOR       equ     88              ; byte the arming's EMARK writes
FX_AMARK        equ     FX_MODEL+1+ARMOFF ; is inside the anchor (FX_AMARK)
FX_FSTART       equ     114
FX_FPH          equ     118
FX_FPHF         equ     122
FX_ROWF         equ     124
FX_APASS        equ     125
FX_SIZE         equ     126+LOAD_FX
WS_BASE         equ     2560+LOAD_BASE
                .else
FX_SIZE         equ     64+LOAD_FX
WS_BASE         equ     2312+LOAD_BASE
                .endif
                .else
                .if     YMXR_BUFFERED
FX_MODEL        equ     20              ; past FX_ROWS, the model of the
FX_FSTART       equ     48              ; timer's ticks
FX_FPH          equ     52
FX_FPHF         equ     56
FX_ROWF         equ     58
FX_SIZE         equ     60+LOAD_FX
WS_BASE         equ     2296+LOAD_BASE
                .else
FX_SIZE         equ     20+LOAD_FX      ; up to FX_ROWS, which a place's
WS_BASE         equ     2136+LOAD_BASE  ; reset on a counted source reads
                .endif
                .endif
                .if     (WS_FX+(4*FX_SIZE)+LOAD_WS)<>WS_BASE
                .error  "the claims block is apart from the records"
                .endif
                .endif

                .if     YMXR_BUFFERED
; The buffered player's model of the timer's ticks (#473; buffer.S,
; ymxr_mfol), 28 bytes of the record: the control byte of a start of a
; source that plays once, which the advance writes in the frame of the
; start, then 1 while the model follows the source and 0 otherwise; with
; the lookup MARK_RECUTS while the record lists recuts of the source, 3
; after their resolve (buffer.S, ymxr_bfol and ymxr_bres), and with the
; deferred start MARK_SWITCH while the model follows the source a switch
; started (ymxr_mperf); FX_Q; T, the prescaler times the count, in MFP
; cycles; the row that stops the timer, where WS_EARLY is set, and with
; the lookup below 0 after a start under a cut, -J after a resolve, and
; P0, the row the first tick reads, complemented while the record lists
; recuts of a resolve's or a switch's following; the frame of the halt;
; the source's first row as the start left it in FX_FIRST, where the halt
; comes past the frame after the start or WS_EARLY is set; FX_KEY, the
; select and the count (the record's first long, its first and last bytes
; 0) of the last start whose T the model computed; FX_RLIM, the largest
; R, the row that stops the timer plus 1, under that T whose halt came in
; the frame after the start; and FX_RQ, the R of the last start under
; that T whose halt came later, FX_Q frames on, at most 255. FX_RLIM and
; FX_RQ are -1 before the first under a key. With the lookup, FX_FSTART
; after them is s + 1, s the frame of the followed start, and the list of
; the recuts follows (#473, decision 18; buffer.S, ymxr_bfol): the first
; entry's frame less s, a word in FX_XD, and the last entry's in FX_XE;
; for each later entry its frame less that of the entry before, 0 to 15,
; a nibble in FX_XDD, the second entry's in the high nibble of its first
; byte; for each entry its cut in FX_XC, XC_SELECT for a select that
; restarts the timer and XC_ARM for an arming; FX_XN, the entries, up to
; XN_MOST; and FX_XR, the cut whose row F the first tick reads, or $FF
; where FX_FSTOP has that row complemented. FX_FPH and FX_FPHF are the
; cycles from frame s's play call to tick 0 and their fraction, 0 after a
; start; with the deferred start the first entry writes FX_FPH.
; A row of pass 3b, which writes the timer of a followed source without a
; start (effect.S, ETAKE), makes FX_MARK MARK_ROW until the pass of the
; next frame, FX_ROWF the row's flags and FX_FPH, FX_FPHF and FX_FHALT
; the timer at the row (buffer.S, ymxr_mat); that pass makes it 3, a
; following from the row with FX_FSTART the frame after the row, or
; MARK_STOP, a timer the row stops, FX_FPH its main counter and FX_FHALT
; its place (ymxr_mnew). A halt adds MARK_DONE to the mark of the
; following, which then records a timer the halt stopped. Init writes
; MARK_STOP, the place 0 and FX_FPH 0, a count no row has written, with
; FX_FROM the parked first row: a timer stopped before its first start
; (buffer.S, ymxr_minit).
; A count alone, other than the one the timer reloads, on a source that
; loops and an effect that defers a start adds ROW_UNREAD to FX_ROWF:
; FX_FHALT has the mark of the following in its first byte and the count
; before the row in its second, and the pass of the next frame reads the
; timer at the row from them (buffer.S, ymxr_mtcount and ymxr_mtread).
; MARK_RECUTS with FX_XN XN_START is a start the model has not read
; (#473, decision 19; emits.S, EHEAD): FX_FSTART is s + 1, s the frame of
; the start, the first long of FX_XD its source's first
; row, and the first read that sets later frames resolves it (buffer.S,
; ymxr_bres). A recut whose writer reads the timer at play lists the
; start's recuts instead (ymxr_bxsel): FX_XN XN_LIST plus the entries,
; FX_FSTART s + 1, FX_FROM the first row and FX_XR the start's cut, and
; the resolve computes T first.
; MARK_LOOP is a start of a source that loops whose row resets the timer
; and the place (emits.S, ETAKES): FX_FSTART s + 1, s the frame of the
; start; tick 1 reads row P, as under FX_MARK 1. FX_FROM is another
; source's under this mark, and the reader of the record writes it, the
; value of FX_FIRST, row 0 of the column the handler writes first
; (buffer.S, ymxr_mat and ymxr_mrecut). A
; start of a source that plays once whose row leaves the place as it is is
; a row of pass 3b, and the model reads the place there, folded into the
; loop (ymxr_mat). MARK_LROW is the following of a source that loops from
; such a row: the fields of FX_MARK 3, J the rows from the place to the end
; of the pass, FX_RLIM the place complemented, and FX_FHALT unused.
; MARK_LSWITCH is a source that loops after the switch of a deferred start,
; which the anchor below follows (ymxr_mperf).
; A stop adds MARK_LATE to the mark of a following on a counting timer:
; the record keeps the following, FX_FHALT is the frame of the stop and
; FX_ROWF the select before it, until a later row resolves the stop to
; MARK_STOP (buffer.S, ymxr_mtstop and ymxr_mlate). A row that resets the
; timer and the place of a source that loops, on an effect that defers a
; start, makes the mark MARK_LOOP as a start does (ymxr_mtakek).
; Bit 3 is set in these three marks alone. On an effect that defers a
; start, FX_DEFERS, every row on such a source is a row of pass 3b; on
; another a row that writes the timer without a start, a start of another
; source that loops whose control byte is below $E0, and a recut make
; FX_MARK 0 (ymxr_mtakes, ymxr_bfol). Init sets FX_DEFERS where the tune
; defers a start, bit 4 of the effects used, and the effect's bit of
; ymxr_k_defer is 1 (init.S, ymxr_counts).
MARK_RECUTS     equ     2
MARK_SWITCH     equ     4
MARK_STOP       equ     6
MARK_ROW        equ     7
MARK_LOOP       equ     8
MARK_LROW       equ     9
MARK_LSWITCH    equ     10
MARK_DONE       equ     $10
MARK_LATE       equ     $20
DROP_LOST       equ     3
ROW_START       equ     8
ROW_COUNT       equ     $10
ROW_UNREAD      equ     4
ROW_STOP        equ     2
XC_SELECT       equ     $FF
XC_ARM          equ     $FE
XN_MOST         equ     7
XN_START        equ     $FF
XN_LIST         equ     $40
                .if     YMXR_DEFER
FX_PENDING      equ     FX_MODEL        ; with FX_MARK a word, which the pass
FX_MARK         equ     FX_MODEL+1      ; reads at once (buffer.S, ymxr_mscan)
FX_Q            equ     20
                .else
FX_MARK         equ     FX_MODEL
FX_Q            equ     FX_MODEL+1
                .endif
FX_T            equ     FX_MODEL+2
FX_FSTOP        equ     FX_MODEL+4
FX_FHALT        equ     FX_MODEL+8
FX_FROM         equ     FX_MODEL+12
FX_KEY          equ     FX_MODEL+16
FX_RLIM         equ     FX_MODEL+20
FX_RQ           equ     FX_MODEL+24
                .if     YMXR_DEFER
; Rule 4 of stage 4 (#473; buffer.S, ymxr_mpf): a deferred start
; continues the phase of the running source. The anchor is the phase of
; the source the running handler reads: the frame FX_AS; the offset FX_AO
; in MFP cycles from that frame's play call of tick 0, a period before
; the tick that reads row FX_AR; and FX_AOK set while the record has
; those three. The switch and a recut alone of a source that loops set
; them (ymxr_mperf, ymxr_mrecut); a start and a row of pass 3b clear
; FX_AOK, and an arming after one derives them from the following of the
; timer (ymxr_manch). The arming keeps the count and the select of the
; running timer in FX_AC and FX_ASEL, and the start's control byte in
; FX_ACTL. The next advance computes FX_PD, the offset
; from frame FX_AS of the tick that reads the last row of the running
; source, and FX_PF, the first frame whose play call comes after that
; tick, the frame of the switch. FX_PENDING is $80 from the arming to
; that advance, then $FF, or $FE where the model cannot predict the
; switch and the start stays pending; the pass of frame FX_PF makes the
; record the armed start's and clears FX_PENDING (buffer.S, ymxr_mperf).
; FX_APASS is the effect's pass count (WS_NPASS) after tick 0, modulo
; 256: 0 at a start that resets the timer and the place and at the
; switch, which set the count to 0, and the passes that end at the ticks
; an anchor's move passes over added (ymxr_mpfs).
;
; While a start is pending, the count and the select a row writes are the
; running timer's, and the start keeps the ones of its row (SPEC.md 4.8).
; Such a row makes FX_PENDING $83, and the next pass predicts the switch
; at the new rate (buffer.S, ymxr_mprow and ymxr_mprate). FX_ARATE is 0
; where FX_SELECT and FX_COUNT are the running timer's; 1 from an arming
; on, where they are the pending start's; and -1 from a row that writes
; the rate while the start is pending: FX_ACN is then the count of the
; start, whose select is in FX_ACTL. At the switch it stays -1, with
; FX_COUNT the count the row kept and FX_KEY the running select and count
; (buffer.S, ymxr_mperfr), until a later row of pass 3b writes the count.
; A start that resets the timer leaves it: the timer runs at FX_COUNT, and
; FX_KEY has that count before the next read of it (ymxr_mrate and
; ymxr_mone). A row that drops the pending start makes it 1 less
; FX_PENDING, DROP_LOST where the model did not predict the switch, and
; FX_MARK MARK_SWITCH: the running rate is in FX_ASEL and FX_AC until a
; row that reads the timer has put it in FX_KEY (buffer.S, ymxr_mdrop).
; ymxr_mone). A switch whose frame tests it leaves in FX_ACN the count the
; timer ran at, which the test of that frame has (ymxr_bnmove).
                .if     YMXR_MAP
FX_AS           equ     FX_ANCHOR
FX_AO           equ     FX_ANCHOR+4
FX_AR           equ     FX_ANCHOR+8
FX_PF           equ     FX_ANCHOR+12
FX_PD           equ     FX_ANCHOR+16
FX_AC           equ     FX_ANCHOR+20
FX_ASEL         equ     FX_ANCHOR+21
FX_AOK          equ     FX_ANCHOR+22
FX_ACTL         equ     FX_ANCHOR+23
                .if     (FX_ANCHOR+24)<>FX_FSTART
                .error  "the anchor of rule 4 is apart from FX_FSTART"
                .endif
                .if     ((FX_FSTART+4)<>FX_XD)|((FX_XD+2)<>FX_XE)|((FX_XE+2)<>FX_XDD)|((FX_XDD+(XN_MOST/2))<>FX_XC)|((FX_XC+XN_MOST)<>FX_XN)
                .error  "the list of the recuts is apart from FX_FSTART"
                .endif
                .if     ((FX_XN+1)<>FX_XR)|((FX_XN+2)<>FX_FPH)|((FX_FPH+4)<>FX_FPHF)
                .error  "FX_FPH is apart from the list of the recuts or the record's end"
                .endif
                .if     ((FX_DEFERS+1)<>FX_AMARK)|((FX_AMARK+1)<>FX_BBANK)
                .error  "the arming's mark is apart from its byte"
                .endif
                .else
FX_AS           equ     FX_ANCHOR
FX_AC           equ     FX_ANCHOR+4
FX_ASEL         equ     FX_ANCHOR+6
FX_AOK          equ     FX_ANCHOR+7
FX_AO           equ     FX_ANCHOR+8
FX_AR           equ     FX_ANCHOR+12
FX_PF           equ     FX_ANCHOR+16
FX_PD           equ     FX_ANCHOR+20
FX_ACTL         equ     FX_ANCHOR+24
FX_DEFERS       equ     FX_ANCHOR+25    ; set where the effect defers a start
                .if     (FX_ANCHOR+26)<>FX_FSTART
                .error  "the anchor of rule 4 is apart from FX_FSTART"
                .endif
                .if     FX_AMARK<>(FX_ANCHOR+5)
                .error  "the arming's mark is apart from its byte"
                .endif
                .endif
                .else
                .if     YMXR_MAP
                .if     (FX_MODEL+28)<>FX_FSTART
                .error  "the model of the timer's ticks is apart from FX_FSTART"
                .endif
                .if     ((FX_FSTART+4)<>FX_XD)|((FX_XD+2)<>FX_XE)|((FX_XE+2)<>FX_XDD)|((FX_XDD+(XN_MOST/2))<>FX_XC)|((FX_XC+XN_MOST)<>FX_XN)
                .error  "the list of the recuts is apart from FX_FSTART"
                .endif
                .if     ((FX_XN+1)<>FX_XR)|((FX_XN+2)<>FX_FPH)
                .error  "the list of the recuts is apart from FX_FPH"
                .endif
                .else
                .if     (FX_MODEL+28)<>FX_FSTART
                .error  "the model of the timer's ticks is apart from FX_FSTART"
                .endif
                .endif
                .endif
                .if     FX_MODEL<(FX_ROWS+4)
                .error  "the model of the timer's ticks overlaps FX_ROWS"
                .endif
                .if     YMXR_MAP
                .if     FX_MODEL<=FX_BFX
                .error  "the model of the timer's ticks overlaps the model of the handler"
                .endif
                .endif
                .endif

                .if     YMXR_PERF
; The load (load.S), the last LOAD_FX bytes of a record: the source a row
; started in this frame, or whose place it reset, 0 without one; the
; source a pending start reads; the running source; the select and the
; count the ticks below are for; the ticks of a frame at them, in eighths;
; and the rows the running source has left, in eighths, below 0 where it
; repeats.
FX_LOADN        equ     FX_SIZE-LOAD_FX
FX_LOADA        equ     FX_LOADN+1
FX_LOADS        equ     FX_LOADN+2
FX_LOADR        equ     FX_LOADN+4
FX_LOADT        equ     FX_LOADN+6
FX_LOADL        equ     FX_LOADN+8
                .if     LOAD_FXS<>(4*LOAD_FX)
                .error  "the load's fields of four records are apart from four times one"
                .endif
; Before the claims block, a frame's length in eighths of an MFP cycle.
WS_LOADF        equ     WS_BASE-LOAD_WS
                .endif

; The claims block (SPEC.md 3.6, 4.2), past the records: 10 bytes a
; timer in effect order, the vector, the control register, the enable
; register and the mask register as a claim read them, a spare byte, and
; the host's count, a word of 0 or 1 to 256 that the host writes between
; init and stop; then the claims, bit i set while the player has the
; timer of effect i, the explicit effects, bit i where the claim list
; names effect i, and the claims at init; then the list's place, its next
; entry, the key of that entry, R less its row, the list's end, and the
; entry the wrap returns to.
CL_VEC          equ     0
CL_CTRL         equ     4
CL_IER          equ     5
CL_IMR          equ     6
CL_COUNT        equ     8
CL_STRIDE       equ     10
CL_CLAIMS       equ     40
CL_EXPLICIT     equ     41
CL_INIT         equ     42
CL_PLACE        equ     44
CL_KEY          equ     48
CL_END          equ     52
CL_WRAP         equ     56
CL_SIZE         equ     60              ; a long's multiple
CL_ENTRY        equ     6               ; an entry of the list: its row, a
                                        ; long, its effect and its change
WS_CLAIM        equ     WS_BASE
                .if     YMXR_BUFFERED
; A slot of the ring: the address of its register block, which init
; writes, and 0 in the frame of the end of the tune; the register block
; as 0.36.0 has it, the word 56, the count as -6 times the words after
; it and room for 14 words, the register in the high byte and the value
; in the low; the index of the slot after it, which init writes; then the
; 68000 code of the frame's other writes, which ends in jmp (a5).
BS_BLOCK        equ     0
BS_MARK         equ     4
BS_COUNT        equ     6
BS_WORDS        equ     8
BS_NEXT         equ     BS_WORDS+28
BS_LOAD         equ     BS_NEXT+2       ; with the monitor, the ticks of
BS_CODE         equ     BS_LOAD+LOAD_BS ; the frame, a word an effect

; A slot's bytes, the largest frame's (emits.S, buffer.S, sync.S): the
; code of each effect's longest path, the reset's stop (12 bytes), a
; start of a counted source of three columns under YMXR_PCREL=0 that
; reads the row at play (62), a count (6) and the select (6), or in a
; tune that syncs a voice the sync at a start in its place (16); the
; writes of the frame's sync, the first words of four handlers of a
; target of a sync (42) and the sync of three voices (36); the call of
; the register block before a row's claims (4) and each of the eight
; entries a row of the claim list can have (6); and the code's last
; instruction (2). The rig checks every frame against it (-advance).
;
; With the lookup, two paths of an effect go in place of the start, each
; at its longest under YMXR_PCREL=0. A start through a transformation of
; three columns that reads the row at play (buffer.S, ymxr_pl): the fill
; of a fallback page (10), the call (4), the values ymxr_prow reads (12)
; and the start's values (44). A remap from the identity to a lookup
; instance in a row that resets the place: the fill (10), the write of
; the page byte (8), the move (18) and the reset of three columns (44).
FX_START        equ     62
;
; With the deferred start, an arming in place of the reset's stop, the
; start, the count and the select (deferred.S, ymxr_arm): ymxr_parm and
; its word (6), the start of a counted source of three columns at the
; place, the call, the place and ymxr_pw's values (54), and ymxr_ptail's
; values with the test of a last-row tick near the play call (30); and a
; drop before a start, ymxr_pdrop's call and the installer (8).
                .if     YMXR_DEFER
FX_ARM          equ     6+54+30
FX_DROP         equ     8
                .else
FX_ARM          equ     0
FX_DROP         equ     0
                .endif
                .if     YMXR_MAP
FX_FILL         equ     4+4+2
FX_ROW          equ     4+4+4
FX_MOVE         equ     4+4+4+2+2+2
FX_RESET        equ     6+6+(3*(4+CELL_SIZE))+6+2
FX_LOOK         equ     FX_FILL+4+FX_ROW+2+4+2+2+2+(3*(2+(2*CELL_SIZE)))+2
FX_REMAP        equ     FX_FILL+8+FX_MOVE+FX_RESET
                .if     (FX_START>FX_REMAP)|(FX_LOOK>FX_REMAP)
                .error  "a path of an effect is past the remap's bytes"
                .endif
;
; With the cut, a recut before the remap in a row that leaves the source
; column unset (effect.S, _xunset), at its longest a marked source of
; three columns through the identity moved to cwide (buffer.S,
; ymxr_brecut): the call (4), the values ymxr_prow reads (12), F and L
; (8) and the values of ymxr_pw (46). A recut to a lookup instance, the
; fill and ymxr_plk, 8 bytes past FX_LOOK, leaves the cache in force, so
; the remap after it writes the fill and the page byte alone; a start
; under a cut through a mapping, the same 8 bytes past FX_LOOK, goes in
; place of the start.
FX_RECUT        equ     4+FX_ROW+8+4+2+2+(3*(2+(2*CELL_SIZE)))+2+2+2+2
                .if     ((FX_LOOK+8)>FX_REMAP)|((FX_LOOK+8+FX_FILL+8+FX_RESET)>(FX_RECUT+FX_REMAP))
                .error  "a path under a cut is past the bytes of a recut and a remap"
                .endif
;
; With the deferred start as well, a remap and a recut while a start is
; pending each add a window round the move with ymxr_prehook's call and
; values (lookup_remap.S; buffer.S, ymxr_bxrecut), and the recut the
; armed handler's places (ymxr_pxp). An arming through a mapping, in place
; of the start, is the fill, ymxr_parm, ymxr_pla's call, the place and
; ymxr_pl's values, and ymxr_ptail's values: 24 bytes past FX_LOOK.
                .if     YMXR_DEFER
FX_REHOOK       equ     6+2+4+4+4+2+2
FX_XPL          equ     4+2+4+(3*CELL_SIZE)+2
FX_PEND         equ     (2*FX_REHOOK)+FX_XPL
                .else
FX_REHOOK       equ     0
FX_PEND         equ     0
                .endif
FX_LONGEST      equ     12+FX_RECUT+FX_REMAP+6+16+FX_DROP+FX_PEND
                .if     YMXR_DEFER&((FX_REMAP+FX_REHOOK+FX_LOOK+24)>(FX_LONGEST-FX_DROP))
                .error  "an arming through a mapping is past the bytes of an effect's longest path"
                .endif
                .else
FX_LONGEST      equ     12+FX_START+6+16+FX_DROP
                .endif
                .if     YMXR_DEFER&(FX_ARM>(FX_LONGEST-FX_DROP))
                .error  "an arming is past the bytes of an effect's longest path"
                .endif
;
; With the lookup, the writes of copy from frame (buffer.S, play.S) as
; well: each effect's vector written back to the handler its record
; names (8), the frame values of R0 to R13 (6), the immediates of the
; twelve registers that the handlers of copy from frame of four effects
; write (6), the aim of one effect's handler of three columns, its slots
; and its vector (32), and the frame values in the first words of four
; handlers of a target of a sync (6).
                .if     YMXR_MAP
FX_COPY         equ     (4*8)+(14*6)+(12*6)+32+(4*6)
                .else
FX_COPY         equ     0
                .endif
; The tests of the events near the frame's start at the head of its code
; (#473, decision 1; buffer.S, ymxr_bnmove): a halt and a switch of each
; effect, a call and a word each (6).
FX_NEAR         equ     8*6
FRAME_MAX       equ     BS_CODE+(4*FX_LONGEST)+42+36+4+(8*6)+2+FX_COPY+FX_NEAR

; A slot of a subtune (buffer.S, ymxr_bslot): FRAME_MAX's terms for the
; paths of the subtune's frames. SB_FRAME is BS_CODE and the
; frame's last instruction; SB_SYNC the writes of the frame's sync where
; the tune syncs a voice; SB_CLAIMS the call of the register block and
; eight entries of the claim list where the tune has one; FX_COPY where a
; row starts copy from frame; FX_NEAR where G is not 0; and an effect's
; longest path (ymxr_sbe) for each effect the tune runs. A slot is
; SB_END bytes at least, the frame of the end of the tune.
SB_FRAME        equ     BS_CODE+2
SB_END          equ     BS_CODE+4
SB_SYNC         equ     42+36
SB_CLAIMS       equ     4+(8*6)
; With the deferred start and the lookup, the window of a pending start
; round a remap, and round a recut with the armed handler's places; an
; arming through a mapping after a remap (FX_LONGEST's terms).
                .if     YMXR_DEFER&YMXR_MAP
SB_PENDL        equ     FX_REHOOK
SB_PENDC        equ     FX_REHOOK+FX_XPL
SB_ARML         equ     FX_REMAP+FX_REHOOK+FX_LOOK+24
                .else
SB_PENDL        equ     0
SB_PENDC        equ     0
SB_ARML         equ     0
                .endif

; The ring's block (BINARIES.md 2.12), past the claims block: a ring
; header of 24 bytes, which init writes where the host passes none; the
; claims as the frames the advance wrote leave them, which the select
; masks read; a byte set once the advance wrote the frame of the end of
; the tune; the model's figures (buffer.S, ymxr_mfol): the fraction of a
; frame's length in 1/65,536 of a cycle; L as a word where it is a whole
; number of cycles below 65,536, and 0 otherwise; a byte set where a
; source that plays once has a marker before its last row; the effects
; whose deferred start the player without the ring keeps pending, bit e
; effect e, from the arming to the effect's first row after the switch
; (buffer.S, ymxr_bcxon); a frame's length in MFP cycles; the frame of
; the next event; minus the frames to that frame, in the low 24 bits of a
; long, whose high byte is $FF, plus 2 for each start the next advance
; reads and 1 where the count reaches the event; the figures of an event
; near the start of a frame (#473, decision 1; buffer.S, ymxr_mnear): G
; in MFP cycles, the header's word at 22; two of the pass counts; the
; tests of the frame being prepared, bit e a halt of effect e and bit 4 +
; e its switch; the halts and the switches the model put near the start
; of their frame, bit e effect e; the effects whose cell writes the timer
; or the vector after the first test of the frame being prepared, bit e
; effect e (#473, decision 28; ymxr_bnset); the acts of the tests and
; the armings that perform their start at play, a count each, which the
; play call adds to; the other two pass counts; and the ring of two slots
; behind the header of the workspace.
;
; A pass count is a byte an effect, which the end of each pass adds 1 to
; and each start sets to 0 (ticks.S, PASSEND), at WS_NPASS plus bits 5
; and 2 of the effect's vector as bits 3 and 0, (vector >> 2) & 9: 9 for
; effect 0 at $134, 0 for effect 1 at $110, 8 for effect 2 at $120 and 1
; for effect 3 at $114, so a writer that has the vector's address
; reaches the count without a table.
WS_BUF          equ     WS_BASE+CL_SIZE
BF_HEAD         equ     0
BF_CLAIMS       equ     24
BF_ENDED        equ     25
BF_LF           equ     26
BF_LW           equ     28
BF_EARLY        equ     30
BF_XPEND        equ     31
BF_L            equ     32
BF_NEXT         equ     36
BF_LEFT         equ     40
BF_G            equ     44
BF_NPASS        equ     46              ; and 47, 54 and 55
BF_NEARM        equ     48
BF_NEARH        equ     49
BF_NEARS        equ     50
BF_NEARW        equ     51
BF_NACT         equ     52
BF_NARM         equ     53
BF_RING         equ     56
BF_SIZE         equ     BF_RING+(2*FRAME_MAX)
                .if     ((BF_NPASS+2)<>BF_NEARM)|((BF_NARM+1)<>(BF_NPASS+8))|((BF_NPASS+10)<>BF_RING)
                .error  "the pass counts are apart from the bytes they are at"
                .endif
WS_LF           equ     WS_BUF+BF_LF
WS_L            equ     WS_BUF+BF_L
WS_NEXT         equ     WS_BUF+BF_NEXT
WS_LEFT         equ     WS_BUF+BF_LEFT
WS_EARLY        equ     WS_BUF+BF_EARLY
WS_LW           equ     WS_BUF+BF_LW
WS_G            equ     WS_BUF+BF_G
WS_NEARM        equ     WS_BUF+BF_NEARM
WS_NEARH        equ     WS_BUF+BF_NEARH
WS_NEARS        equ     WS_BUF+BF_NEARS
WS_NEARW        equ     WS_BUF+BF_NEARW
WS_NACT         equ     WS_BUF+BF_NACT
WS_NARM         equ     WS_BUF+BF_NARM
WS_XPEND        equ     WS_BUF+BF_XPEND
WS_NPASS        equ     WS_BUF+BF_NPASS
YMXR_FIXED      equ     WS_BASE+CL_SIZE+BF_SIZE
                .else
YMXR_FIXED      equ     WS_BASE+CL_SIZE
                .endif
WS_STATE        equ     YMXR_FIXED      ; the image's state block, on a long

; The chip.
YM_SELECT       equ     $FFFF8800
YM_PORTS        equ     $C0             ; R7's port directions, the ST's

; The MFP: the timers by effect (SPEC.md 2.3).
;                       control   data      vector  IER     bit  keep  shift
; effect 0, Timer A     $FFFA19   $FFFA1F   $134    $FFFA07 5    $F0   0
; effect 1, Timer D     $FFFA1D   $FFFA25   $110    $FFFA09 4    $F0   0
; effect 2, Timer B     $FFFA1B   $FFFA21   $120    $FFFA07 0    $F0   0
; effect 3, Timer C     $FFFA1D   $FFFA23   $114    $FFFA09 5    $0F   4
; IER+4 is the pending register, IER+8 the in-service, IER+12 the mask.
; A pending bit and an in-service bit clear on a written 0 and are unmoved
; by a written 1, so the whole byte is written rather than read and
; written back. bclr's read and its write are two bus cycles, and the MFP
; latches a tick of another timer between them where one comes: the
; write-back would carry the 0 that read had and drop it. The enable and
; the mask are written by software alone, so bclr is used there. The
; timers count the MFP's clock, MFP_CLOCK cycles a second, through the
; prescaler a select picks.
MFP_CLOCK       equ     2457600
CPU_CLOCK       equ     8021247         ; the ST's 68000, cycles a second

; A tick handler's operands, patched at a start, are at fixed offsets
; into it; the equates are below the handlers, since the raster monitor's
; marks are between the three blocks a handler is made of and the
; assembler measures the distances.
