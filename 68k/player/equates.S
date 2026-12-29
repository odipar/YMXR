; equates.S - constants of the player: the colours of the raster monitor, the
; offsets in the bound tune, the DTX image, a DTX1 table and the workspace,
; and the addresses of the chip and the MFP.

MFP_VECTOR      equ     $FFFFFA17       ; bits 7 to 4 the vector's high half,
                                        ; bit 3 the software end of interrupt
MFP_ISRA        equ     $FFFFFA0F       ; the in-service bits of Timers A and B,
                                        ; and 2 bytes further those of C and D

; The raster monitor (ticks.S, MARK).
PERF_COLOUR     equ     $FFFF8240       ; the background
; The colour of the ticks of each effect. A tick combines it with the
; background by an exclusive or (ticks.S, MARK). Over black the result is the
; colour below. A program paints the work of the call of play in red and
; yellow. Over black and these two, the four colours differ from each other
; and from the background. The text of a program is white (YMXR_prg.S, INK),
; so none of them is white over black.
PERF_FX0        equ     $130            ; Timer A: dark green over black
PERF_FX1        equ     $747            ; Timer D: pink
PERF_FX2        equ     $750            ; Timer B: orange
PERF_FX3        equ     $077            ; Timer C: cyan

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
TF_PITCH        equ     32              ; version 12: the pitch block, a
                                        ; signed long, and the source
                                        ; index 4 bytes on
                .endif

; The format block of the image (DTX, abi.md 1), and its routines.
IM_FORMAT       equ     16
IM_VARIANT      equ     19
IM_STRIDE       equ     40              ; a long, from one column to the next
IM_INIT         equ     0
IM_METADATA     equ     4
IM_ADVANCE      equ     12
IM_POINTER      equ     8               ; the state block's row pointer, which
                                        ; an advance leaves at column 0's value

; The header of a DTX1 table, and where the rows of a source begin (DTX,
; SPEC.md 1).
DT_VARIANT      equ     3
DT_ROWS         equ     4
DT_COLUMNS      equ     8
DT_REPEAT       equ     10
DT_PAYLOAD      equ     16

; The distance between the frame values of two registers (copy.S, ymxr_fv).
; This is the frame value, the number of its register, and the header of the
; next one, which is a source of one row.
FV_STRIDE       equ     14

; The workspace.
WS_TUNE         equ     0               ; the bound tune
WS_IMAGE        equ     4               ; the image in it
WS_ROWS         equ     8               ; rows to the last, or to the wrap
WS_R            equ     12
WS_RR           equ     16
WS_EFFECTS      equ     20              ; a byte: the effects the tune runs
WS_ARMING       equ     22              ; a byte: 0 except while a deferred
                                        ; start is prepared. widestart, and
                                        ; with the lookup lstart, then patch
                                        ; the mirror of the record and the
                                        ; other bank. It is 1 while lstart
                                        ; only fills a page for that start
WS_VECTOR       equ     21              ; a byte: vector register of the MFP
                                        ; as init found it. Used only with
                                        ; automatic end of interrupt
WS_CDIRTY       equ     23              ; a byte: set by init, by each row
                                        ; with an entry of the claim list, and
                                        ; in a tune that copies from frame by
                                        ; each row that sets a column of an
                                        ; effect. The frame then reads the
                                        ; records of the effects again
                                        ; (play.S, ymxr_cregs)
WS_SOURCES      equ     24              ; for each source its first row and its
                                        ; loop cell, eight bytes each, which
                                        ; init writes. With SQ_ROWS, a square
                                        ; has its two rows there instead of
                                        ; the address of the first (init.S),
                                        ; unless the tune has short loops.
                                        ; A source column has seven bits, so
                                        ; there is always room for 127
                                        ; sources. A start reads this with the
                                        ; displacement of one byte, so it has
                                        ; to come first
WS_WIDE         equ     1040            ; for each source of several columns its
                                        ; loop cell and the distance between
                                        ; two columns, eight bytes each, which
                                        ; init also writes
WS_FX           equ     2056            ; four effects, FX_SIZE each. The
                                        ; records are reached by adding
                                        ; FX_SIZE more than once, because rmac
                                        ; reads an expression from left to
                                        ; right: WS_FX+FX_SIZE*2 is
                                        ; (WS_FX+FX_SIZE)*2
FX_TARGET       equ     0               ; the current target
FX_SELECT       equ     1               ; the current select
FX_COUNT        equ     2               ; the current count
FX_SHAPE        equ     3               ; which handler the vector of the timer
                                        ; points at. 0 is the general one. $FF
                                        ; is that for a square, and 1 that for
                                        ; a source of one row; these two have
                                        ; their values as immediates. 2 and 3
                                        ; are those for two and three columns.
                                        ; 4 to 6 are the counted ones for one
                                        ; to three columns, and 7 to 9 these
                                        ; for a marked source with a cut. In
                                        ; the buffered player, 10 is the one
                                        ; for a sync target (SHAPE_SYNCED).
                                        ; Without the ring, bit 6 is clear for
                                        ; a square if a row has set the target
                                        ; after its start, or if a deferred
                                        ; start has aimed the vector at it. The
                                        ; next start then writes the register
                                        ; and the vector too (effect.S)
FX_FIRST        equ     4               ; the first row of the running source,
                                        ; in the column that the handler
                                        ; writes first
FX_FIRST2       equ     8               ; the same for the second and the
FX_FIRST3       equ     12              ; third column of a handler with
                                        ; several writes
FX_ROWS         equ     16              ; R of the running source, if it
                                        ; has several columns or is counted
                .if     (YMXR_CODED=0)|(YMXR_DEFER=0)
FX_PENDING      equ     20              ; a byte: a start is deferred, and the
                                        ; running handler has a hook
                .endif
FX_HOOKW        equ     22              ; the word that the hook replaced
FX_ARMED        equ     24              ; the handler for the deferred start, of
                                        ; the two of a square that of its row
FX_HOOK         equ     28              ; the address of that word
                .if     YMXR_CODED
; The buffered core has that address in the installer instead.
FX_ACN          equ     28              ; a byte: the count of a deferred start,
                                        ; after a row has changed the rate, or
                                        ; the count before a switch (below)
FX_ARATE        equ     29              ; a byte: whose rate is in the record
                                        ; (below)
FX_AOF          equ     30              ; a word: the fraction of FX_AO (below)
                .endif
ARMOFF          equ     32              ; the mirror, for a deferred start: its
                                        ; target, its shape, its first rows
                                        ; and R, at the offsets above plus
                                        ; ARMOFF
FX_APLACE       equ     52              ; the row of the deferred start
FX_ABANK        equ     56              ; the bank of its handler, 0 or BANK
                .if     YMXR_MAP
; The state of the lookup (SPEC.md 1.10.3). There are two mappings: the current
; one, for later starts, and that of the running source, for its ticks. Mapping
; 0 is the identity, and 1 to 127 are tables. For each bank, FX_USE is the
; fallback page that it uses. FX_PAGE has the transformation in each fallback
; page and how it was filled: 0 plain, 1 with entries for the marker, 2 with
; the port bits of setR7 (ymxr_fill).
;
; A start or a remap to a lookup handler fills a cache, so that a later remap
; from one transformation to another is fast:
;
; - FX_LBYTE is the address of the page byte in the handler.
; - FX_LHIGH is the page byte of page 0.
; - FX_LBANK is the bank.
; - FX_LKEY is the transformation and the kind of fill as one word. A remap
;   writes the first byte before it compares the word with a page.
; - FX_LOK is set if the cache is valid: the record describes the running
;   handler, and no start is deferred. A remap only tests this. A start of
;   another kind of handler clears it, and so does a deferred start.
;
; Init writes the tables of the effect (ymxr_prefill). FX_LMAPS has, for each
; kind of fill, the address 1 below its table. Byte n - 1 of the table is the
; page of transformation n, in the 256 bytes from the reference of the effect
; (ymxr_ref), or 0 if init did not fill that page. FX_LFB is the first
; fallback page, or 0 for an effect without one. A start copies the address
; for its kind of fill to FX_LMAP. Until then init uses those four bytes for
; its counts. FX_LCUR is the page byte that a start writes.
                .if     YMXR_DEFER
FX_MAP          equ     21              ; the current mapping
FX_AMAP         equ     33              ; the mapping of a deferred start, in
                                        ; the byte of the mirror for FX_SELECT,
                                        ; which a deferred start does not use.
                                        ; The switch copies it to FX_RUN
FX_RUN          equ     59              ; the mapping of the running source
FX_USE          equ     60              ; the page in use, for bank 0 and 1
FX_LBANK        equ     62              ; the bank of the cache
FX_ACUT         equ     63              ; the cut of a deferred start; bit 7 is
                                        ; set if it begins at the first row of
                                        ; the cut
FX_PAGE         equ     64              ; two bytes a page, 4 a bank
FX_LBYTE        equ     72              ; the cache: the page byte's address
FX_LKEY         equ     76              ; a transformation, and the fill kind
FX_LHIGH        equ     78              ; the page byte of page 0
FX_LOK          equ     79              ; the cache is valid
FX_LMAP         equ     80              ; the table for the kind of fill
FX_LN           equ     80              ; for init: the number of pages of an
FX_LRES         equ     81              ; effect, their offset modulo 256,
FX_LFORMS       equ     82              ; their fill kinds, the last entry + 1
FX_LLAST        equ     83
FX_LMAPS        equ     84              ; the tables of the three fill kinds
FX_LCUR         equ     96              ; the page byte that a start writes
FX_LFB          equ     97              ; the page of the first fallback
FX_CUT          equ     98              ; the current cut, for later starts
FX_CRUN         equ     99              ; the cut of the running source
                .if     YMXR_CODED
; The additions of the buffered player:
;
; - FX_BLOOK, FX_BSEL, FX_BFX and FX_BSAFE: the model of the running handler
;   (below).
; - FX_MODEL: the model of the ticks of the timer.
; - The same four as the first item for the handler of a deferred start,
;   ARMOFF bytes further, with the number of the effect there too. The
;   deferred start writes these as a start writes the record, and the switch
;   copies them as one long (deferred.S, ymxr_take).
; - FX_AMARK: a byte that EMARK writes for a deferred start.
; - FX_BBANK: the bank of the running handler, 0 or BANK.
; - FX_ANCHOR: the anchor of rule 4.
FX_BLOOK        equ     100
FX_BSEL         equ     101
FX_BFX          equ     102
FX_BSAFE        equ     103
FX_MODEL        equ     104
FX_AMARK        equ     FX_MODEL+1+ARMOFF
FX_DEFERS       equ     136             ; not 0 if the effect defers starts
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
FX_SIZE         equ     192
WS_TRANS        equ     2824
WS_BASE         equ     2828
                .if     ((FX_BLOOK+ARMOFF)<(FX_MODEL+28))|((FX_BSAFE+ARMOFF)>=FX_DEFERS)
                .error  "the armed start's model overlaps the record"
                .endif
                .else
FX_SIZE         equ     100
WS_TRANS        equ     2456            ; the block of the transformations
WS_BASE         equ     2460
                .endif
                .else
FX_RUN          equ     20
FX_MAP          equ     21
FX_USE          equ     22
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
                .if     YMXR_CODED
; The buffered player's model of the running handler. Advance reads it instead
; of the vector and the first register in the handler (buffer.S, ymxr_brun;
; lookup_kinds.S, ymxr_kindof).
;
; - FX_BLOOK is $FF if the handler is the lookup handler for the kind of the
;   running source, and 0 if it is the handler of FX_SHAPE without a mapping.
; - FX_BSEL is the first register, as the start wrote it at TICK_SEL. A start
;   without a mapping writes the two with one move of a word.
; - FX_BFX is the number of the effect, 0 to 3. Init writes it (buffer.S,
;   ymxr_bring) for the routines of a start with a mapping, which do not have
;   the effect in a register.
; - FX_BSAFE is $FF if a tick of a source of several columns begins with the
;   write before the handler (ticks.S, TSAFE), and otherwise 0. A start of a
;   source of one column leaves it as it is.
;
; Init clears a record in longs, so its size is a multiple of 4. The model of
; the ticks follows (FX_MODEL).
FX_BLOOK        equ     56
FX_BSEL         equ     57
FX_BFX          equ     58
FX_BSAFE        equ     59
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
FX_SIZE         equ     116
WS_TRANS        equ     2520
WS_BASE         equ     2524
                .else
FX_SIZE         equ     56
WS_TRANS        equ     2280
WS_BASE         equ     2284
                .endif
                .endif
                .if     (WS_FX+(4*FX_SIZE))<>WS_TRANS
                .error  "the transformations' long is apart from the records"
                .endif
                .if     (WS_TRANS+4)<>WS_BASE
                .error  "the claims block is apart from the transformations' long"
                .endif
                .if     (FX_SIZE&3)<>0
                .error  "an effect's record is off a long's multiple"
                .endif
                .if     YMXR_CODED
                .if     FX_BSAFE>=FX_SIZE
                .error  "the model of the running handler is past an effect's record"
                .endif
                .endif
                .if     FX_LN<>FX_LMAP
                .error  "init's counts are apart from FX_LMAP"
                .endif
                .else
                .if     YMXR_DEFER
                .if     YMXR_CODED
FX_BSEL         equ     34              ; the target of the running handler, in
                                        ; the byte of the mirror for FX_COUNT,
                                        ; which a deferred start does not use
FX_BBANK        equ     58              ; the bank of the running handler, 0
FX_MODEL        equ     60              ; or BANK, and the model. The byte
FX_ANCHOR       equ     88              ; that EMARK writes for a deferred
FX_AMARK        equ     FX_MODEL+1+ARMOFF ; start is inside the anchor
FX_FSTART       equ     114
FX_FPH          equ     118
FX_FPHF         equ     122
FX_ROWF         equ     124
FX_APASS        equ     125
FX_SIZE         equ     126
WS_BASE         equ     2560
                .else
FX_SIZE         equ     64
WS_BASE         equ     2312
                .endif
                .else
                .if     YMXR_CODED
FX_MODEL        equ     20              ; after FX_ROWS: the model of the
FX_FSTART       equ     48              ; ticks of the timer
FX_FPH          equ     52
FX_FPHF         equ     56
FX_ROWF         equ     58
FX_BSEL         equ     59              ; the target of the running handler
FX_SIZE         equ     60
WS_BASE         equ     2296
                .else
FX_SIZE         equ     20              ; up to and with FX_ROWS, which a reset
WS_BASE         equ     2136            ; of the place reads, if counted
                .endif
                .endif
                .if     (WS_FX+(4*FX_SIZE))<>WS_BASE
                .error  "the claims block is apart from the records"
                .endif
                .endif

                .if     YMXR_CODED
; The buffered player's model of the ticks of a timer (#473; buffer.S,
; ymxr_mfol), 28 bytes of the record. In this text, a timer change is a row
; that changes the timer of a source without a start that resets both its
; period and its place. The code calls it a row of pass 3b (effect.S, ETAKEK,
; ECOUNT and ETSTOP).
;
; FX_MARK is the state of the effect in the model:
;
;   0            the model does not follow this effect
;   1            a source that plays once, from its start. In the frame of
;                the start, advance first writes its control byte here
;   MARK_RECUTS  with the lookup: the record has a list of cut changes, or
;                a start that is not read yet
;   3            a source that plays once, after its cut changes are
;                resolved (buffer.S, ymxr_bfol and ymxr_bres), or from a
;                timer change
;   MARK_SWITCH  a source that plays once, from the switch of a deferred
;                start (ymxr_mperf)
;   MARK_STOP    a stopped timer
;   MARK_ROW     a timer change in this frame
;   MARK_LOOP    a source that repeats, from a start that resets the
;                period and the place
;   MARK_LROW    a source that repeats, from a timer change
;   MARK_LSWITCH a source that repeats, from the switch of a deferred
;                start. The model uses the anchor below (ymxr_mperf)
;   MARK_DONE    added to a mark after the source has stopped its timer
;   MARK_LATE    added to a mark after a row has stopped the timer
;
; The other fields, where J is the number of rows up to the one that stops the
; timer:
;
;   FX_T      the period: the prescaler times the count, in MFP cycles
;   FX_FSTOP  if WS_EARLY is set, the row that stops the timer. With the
;             lookup it is negative after a start with a cut, and -J after
;             the cut changes are resolved. While the list follows such a
;             resolve or a switch, it is the complement of P0, the row of
;             the first tick
;   FX_FHALT  the frame in which the source stops the timer
;   FX_FROM   the first row of the source, as the start wrote it in
;             FX_FIRST, if it ends later than the frame after the start, or
;             if WS_EARLY is set
;   FX_KEY    the select and the count for which FX_T was last computed
;             for a start: the first long of the record, with 0 in its
;             first and last byte
;   FX_RLIM   the highest R, which is the row that stops the timer plus 1,
;             for which a source with this FX_T ended in the frame after
;             its start
;   FX_RQ     the R of the last source with this FX_T that ended later
;   FX_Q      after how many frames that was, at most 255
;
; FX_RLIM and FX_RQ are -1 until there is such a source for the key.
;
; With the lookup, the list of cut changes follows (#473, decision 18;
; buffer.S, ymxr_bfol). s is the frame of the start that the model follows:
;
;   FX_FSTART s + 1
;   FX_XD     the frame of the first entry less s, a word
;   FX_XE     the same for the last entry
;   FX_XDD    for each later entry, the number of frames after the entry
;             before it, 0 to 15, in four bits. The second entry is in the
;             high half of the first byte
;   FX_XC     the cut of each entry, or XC_SELECT for a select that starts
;             the timer again
;   FX_XN     the number of entries, at most XN_MOST
;   FX_XR     the cut whose first row the first tick reads, or $FF if
;             FX_FSTOP has the complement of that row
;   FX_FPH    the cycles from the call of play in frame s to tick 0, which
;             is one period before the first tick, and FX_FPHF their
;             fraction. Both are 0 after a start. With deferred starts, the
;             first entry writes FX_FPH
;
; A timer change makes FX_MARK MARK_ROW until the pass of the next frame.
; FX_ROWF then has the flags of the row, and FX_FPH, FX_FPHF and FX_FHALT have
; the state of the timer at the row (buffer.S, ymxr_mat). The pass makes the
; mark 3, with the frame after the row in FX_FSTART. If the row stops the
; timer, it makes the mark MARK_STOP, with the count in FX_FPH and the place in
; FX_FHALT (ymxr_mnew). Init also writes MARK_STOP, for a timer that is stopped
; until its first start: place 0, FX_FPH 0, which means a count that no row has
; written, and the parked row in FX_FROM (buffer.S, ymxr_minit).
;
; One kind of timer change is not calculated at once: a row that only writes
; the count, and not the count that the timer already has, for a source that
; repeats on an effect with deferred starts. It adds ROW_UNREAD to FX_ROWF.
; FX_FHALT then has the old mark in its first byte and the old count in its
; second. The pass of the next frame calculates from these where the timer was
; (buffer.S, ymxr_mtcount and ymxr_mtread).
;
; MARK_RECUTS with XN_START in FX_XN is a start that the model has not read
; yet (#473, decision 19; emits.S, EHEAD). FX_FSTART is s + 1, and the first
; long of FX_XD is the first row of its source. The first read that affects
; later frames resolves it (buffer.S, ymxr_bres). A cut change that reads the
; timer at play begins a list for this start instead (ymxr_bxsel). FX_XN is
; then XN_LIST plus the number of entries, FX_FSTART s + 1, FX_FROM the first
; row, and FX_XR the cut of the start. When this list is resolved, FX_T is
; computed first.
;
; After MARK_LOOP (emits.S, ETAKES), FX_FSTART is s + 1, and the first tick
; reads the first row, as with mark 1. The first reader of the record copies
; FX_FIRST to FX_FROM (buffer.S, MLFIRST). If a source that plays once starts
; after a source that repeats, and its row does not reset the place, this is a
; timer change. The model then calculates the place within the loop
; (ymxr_mat).
;
; MARK_LROW has the fields of mark 3, except that J is the number of rows to
; the end of the pass, FX_RLIM is the complement of the place, and FX_FHALT is
; not used.
;
; MARK_LATE is for a stop on a running timer. The record keeps what the model
; followed. FX_FHALT is the frame of the stop, and FX_ROWF the select before
; it. A later row then changes this to MARK_STOP (buffer.S, ymxr_mtstop and
; ymxr_mlate).
;
; On an effect with deferred starts, a row that resets the timer and the place
; of a source that repeats makes the mark MARK_LOOP, like a start
; (ymxr_mtakek).
;
; Bit 3 is only set in the three marks for a source that repeats. On an effect
; with deferred starts (FX_DEFERS), every row for such a source is a timer
; change. On another effect the model stops following, with mark 0, after a
; row that writes the timer without a start, after a cut change, and after a
; start of another source that repeats with a control byte below $E0
; (ymxr_mtakes, ymxr_bfol). Init sets FX_DEFERS if the tune defers starts,
; which is bit 4 of the effects byte, and the bit of the effect in
; ymxr_k_defer is 1 (init.S, ymxr_counts).
;
; FX_DEFERS is 0 on an effect without deferred starts. On the others it is:
;
; - $FF, unless one of the next two cases applies.
; - 1 from the pass in which the model makes a deferred start (buffer.S,
;   ymxr_mperf) to the next row of the effect. That row tests at play whether
;   the tick has made the start (ymxr_emake).
; - 2 in a row that has dropped a deferred start (deferred.S, ymxr_pend). If
;   the row starts a square without a reset of the place, the vector is set
;   at play from the running handler (ymxr_esquare).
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
XN_MOST         equ     7
XN_START        equ     $FF
XN_LIST         equ     $40
                .if     YMXR_DEFER
FX_PENDING      equ     FX_MODEL        ; one word with FX_MARK, which the
FX_MARK         equ     FX_MODEL+1      ; pass reads at once (ymxr_mscan)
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
; A deferred start continues the phase of the running source, so the model has
; to predict the tick in which it happens (rule 4 of stage 4, #473; buffer.S,
; ymxr_mpf).
;
; The anchor is a moment from which the phase of the running source is known.
; FX_AS is a frame. FX_AO is the time from the call of play in that frame to
; tick 0, in MFP cycles, and FX_AOF is its fraction in 1/65,536 of a cycle.
; Tick 0 is one period before the tick that reads row FX_AR. FX_AOK is set
; while the record has these four.
;
; - A switch sets the anchor, and so does a cut change alone for a source that
;   repeats (ymxr_mperf, ymxr_mrecut).
; - A start and a timer change clear FX_AOK. A deferred start after a timer
;   change calculates the anchor from what the model follows (ymxr_manch).
;
; The deferred start saves the count and the select of the running timer in
; FX_AC and FX_ASEL, and the control byte of the start in FX_ACTL. The next
; advance computes when the last row of the running source is read. FX_PD is
; the time of that tick, from the call of play in frame FX_AS. FX_PF is the
; first frame whose call of play comes after it, which is the frame of the
; switch.
;
; FX_PENDING is $80 until that advance. After that it is $FF, or $FE if the
; model cannot predict the switch, and the start is still deferred. The pass
; of frame FX_PF replaces the record by that of the deferred start, and clears
; FX_PENDING (buffer.S, ymxr_mperf).
;
; FX_APASS is the pass count of the effect (WS_NPASS) after tick 0, modulo
; 256. It is 0 at a start that resets the timer and the place, and at the
; switch, since these set the count to 0. When the anchor moves over ticks
; that end a pass, those passes are added (ymxr_mpfs).
;
; While a start is deferred, a row that writes the count or the select changes
; the running timer, and the start keeps its values (SPEC.md 4.8). Such a row
; makes FX_PENDING $83, and the next pass predicts the switch at the new rate
; (buffer.S, ymxr_mprow and ymxr_mprate). FX_ARATE marks what FX_SELECT and
; FX_COUNT belong to:
;
; - 0: the running timer.
; - 1: the deferred start, from the row that defers it.
; - -1: a row has changed the rate while the start is deferred. FX_ACN is then
;   the count of the start, whose select is in FX_ACTL. After the switch it
;   stays -1 until a later timer change writes the count. FX_COUNT is then the
;   count of the row, and FX_KEY has the select and the count of the timer
;   (buffer.S, ymxr_mperfr). A start that resets the timer does not change it.
;   The timer then runs at FX_COUNT, and FX_KEY gets that count before it is
;   read again (ymxr_mrate and ymxr_mone).
;
; A row that drops the deferred start sets FX_ARATE to 1 less FX_PENDING,
; which is DROP_LOST if the model did not predict the switch. It sets FX_MARK
; to MARK_SWITCH. The rate of the timer is in FX_ASEL and FX_AC, until a row
; that reads the timer copies it to FX_KEY (buffer.S, ymxr_mdrop).
;
; From a switch to the next row of the effect, FX_ACN has the count at which
; the timer ran before the switch. The code that tests at play whether the
; switch has happened has this count as a value (ymxr_bnmove, ymxr_emake).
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
FX_DEFERS       equ     FX_ANCHOR+25    ; not 0 if the effect defers starts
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
                .if     FX_MODEL<=FX_BSAFE
                .error  "the model of the timer's ticks overlaps the model of the handler"
                .endif
                .endif
                .endif

; The claims block (SPEC.md 3.6, 4.2), after the records:
;
; - For each timer 10 bytes, in the order of the effects: the vector, the
;   control register, the enable register and the mask register, as they were
;   when it was claimed, a spare byte, and the count of the host. That is a
;   word, 0 or 1 to 256, which the host writes between init and stop.
; - Three bytes with a bit for each effect: the timers that the player has
;   now, the effects in the claim list, and the claims at init.
; - The next entry of the claim list, the key of that entry, which is R minus
;   its row, the end of the list, and the entry to which the loop returns.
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
; A slot of the ring:
;
; - The address of its register block, which init writes. It is 0 in the frame
;   for the end of the tune.
; - The register block, as in 0.36.0: the word 56, the count, which is -6
;   times the number of words, and room for 14 words, with the register in the
;   high byte and the value in the low byte.
; - The index of the next slot, which init writes.
; - The 68000 code for the other writes of the frame, which ends in jmp (a5).
BS_BLOCK        equ     0
BS_MARK         equ     4
BS_COUNT        equ     6
BS_WORDS        equ     8
BS_NEXT         equ     BS_WORDS+28
BS_CODE         equ     BS_NEXT+2

; The size of a slot is that of the largest frame (emits.S, buffer.S, sync.S).
; The rig checks every frame against it (-advance). These are the parts, in
; bytes.
;
; For each effect, the code of its longest path:
;
; - the stop for a reset (12)
; - a start of a counted source of three columns with YMXR_PCREL=0, which
;   reads the row at play (62)
; - a count (6)
; - the select (6), or in a tune that syncs a voice the sync at a start (16)
;
; A row without a reset can write the count and the select together (emits.S,
; ERATE). These are 24 bytes, as many as the stop, the count and the select.
;
; For the frame:
;
; - the sync: the first words of the four handlers for a sync target (42), and
;   the sync of three voices (36)
; - the call that writes the register block before the claims (4), and the
;   eight entries that a row can have in the claim list (6 each)
; - the last instruction of the code (2)
;
; With the lookup, two other paths of an effect are possible instead of the
; start, both longest with YMXR_PCREL=0:
;
; - A start with a mapping of three columns, which reads the row at play
;   (buffer.S, ymxr_pl): the fill of a fallback page (10), the call (4), the
;   values that ymxr_prow reads (12), and those of the start (44).
; - A remap from the identity to a lookup handler, in a row that resets the
;   place: the fill (10), the write of the page byte (8), the move (18), and
;   the reset of three columns (44).
FX_START        equ     62
; With deferred starts, a row can defer a start instead of the stop, the
; start, the count and the select (deferred.S, ymxr_arm). That is ymxr_parm
; and its word (6), the start of a counted source of three columns at the
; place, with the call, the place and the values of ymxr_pw (54), and at most
; 30 bytes for ymxr_ptail: the call and its values with the test for a last
; row near the call of play. A drop before a start is the call of ymxr_pdrop
; and the installer (8). A row has at most one of these: that drop, the test of
; ymxr_emake (6), and the call of ymxr_pother or ymxr_qother (8). A row that
; defers a start on a halted timer can have ymxr_pnlast (6) and ymxr_emake. It is
; a start in the same frame, which fits with both.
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
; With a cut, a row that does not start a source can have a cut change before
; the remap (effect.S, _xunset). It is longest for a marked source of three
; columns without a mapping, which moves to cwide (buffer.S, ymxr_brecut): the
; call (4), the values that ymxr_prow reads (12), F and L (8), and the values
; of ymxr_pw (46).
;
; A cut change to a lookup handler, the fill and ymxr_plk, is 8 bytes longer
; than FX_LOOK. It leaves the cache valid, so the remap after it only writes
; the fill and the page byte. A start with a cut and a mapping is also 8 bytes
; longer than FX_LOOK, and comes instead of the start.
FX_RECUT        equ     4+FX_ROW+8+4+2+2+(3*(2+(2*CELL_SIZE)))+2+2+2+2
                .if     ((FX_LOOK+8)>FX_REMAP)|((FX_LOOK+8+FX_FILL+8+FX_RESET)>(FX_RECUT+FX_REMAP))
                .error  "a path under a cut is past the bytes of a recut and a remap"
                .endif
; With deferred starts as well, a remap and a cut change while a start is
; deferred each add a part around the move, with the call of ymxr_prehook and
; its values (lookup_remap.S; buffer.S, ymxr_bxrecut). The cut change also
; adds the places in the handler of the deferred start (ymxr_pxp). A deferred
; start with a mapping comes instead of the start: the fill, ymxr_parm, the
; call of ymxr_pla, the place, the values of ymxr_pl and those of ymxr_ptail,
; 24 bytes longer than FX_LOOK.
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
; With the lookup, copy from frame also adds writes (buffer.S, play.S):
;
; - for each effect, the vector back to the handler in its record (8)
; - the frame values of R0 to R13 (6 each)
; - the immediates of the twelve registers that the handlers of copy from
;   frame of four effects can write (6 each)
; - the aim of the handler of one effect with three columns, with its slots
;   and its vector (32)
; - the frame values in the first words of four handlers for a sync target (6
;   each)
;
; If a frame has registers that wait on a deferred start, it also has the call
; of ymxr_pblock (copy_ring.S). That is 6 bytes, and 6 for each of these
; registers, which do not get an immediate. The call fits in the parts above:
;
; - Without an aim, the registers with an immediate and those that wait are at
;   most 14. That is 90 bytes, and the parts of the immediates and the aim are
;   104.
; - With an aim, the vector of the effect that it is for and that of each
;   effect with a deferred start are not written back, and the parts of these
;   vectors are also left. For one, two and three deferred starts, the call,
;   the immediates and the aim are at most 110, 122 and 104 bytes, of 120, 128
;   and 136.
                .if     YMXR_MAP
FX_COPY         equ     (4*8)+(14*6)+(12*6)+32+(4*6)
                .else
FX_COPY         equ     0
                .endif
; The tests for the events near the start of the frame, at the head of its
; code (#473, decision 1; buffer.S, ymxr_bnmove): a halt and a switch for each
; effect, with a call and a word each (6).
FX_NEAR         equ     8*6
                .if     YMXR_ROWS
ROW_MAX         equ     54                      ; the most columns
FRAME_MAX       equ     BS_CODE+ROW_MAX
                .else
FRAME_MAX       equ     BS_CODE+(4*FX_LONGEST)+42+36+4+(8*6)+2+FX_COPY+FX_NEAR
                .endif

; The size of a slot for one subtune (buffer.S, ymxr_bslot). It has the parts
; of FRAME_MAX that the frames of this subtune can need:
;
; - SB_FRAME: BS_CODE and the last instruction of the frame.
; - SB_SYNC: the writes of the sync, if the tune syncs a voice.
; - SB_CLAIMS: the call for the register block and eight entries, if the tune
;   has a claim list.
; - FX_COPY, if a row starts copy from frame.
; - FX_NEAR, if G is not 0.
; - The longest path of each effect that the tune uses (ymxr_sbe).
;
; A slot is at least SB_END bytes, for the frame at the end of the tune.
SB_FRAME        equ     BS_CODE+2
SB_END          equ     BS_CODE+4
SB_SYNC         equ     42+36
SB_CLAIMS       equ     4+(8*6)
; With deferred starts and the lookup: the part around a remap while a start
; is deferred, the same around a cut change with the places in the other
; handler, and a deferred start with a mapping after a remap. These are parts
; of FX_LONGEST.
                .if     YMXR_DEFER&YMXR_MAP
SB_PENDL        equ     FX_REHOOK
SB_PENDC        equ     FX_REHOOK+FX_XPL
SB_ARML         equ     FX_REMAP+FX_REHOOK+FX_LOOK+24
                .else
SB_PENDL        equ     0
SB_PENDC        equ     0
SB_ARML         equ     0
                .endif

; The block for the ring (BINARIES.md 2.12), after the claims block:
;
; - BF_HEAD: a ring header of 24 bytes, which init writes if the host does not
;   pass one.
; - BF_CLAIMS: the claims after the last frame that advance wrote, for the
;   select masks.
; - BF_ENDED: set after advance has written the frame for the end of the tune.
;
; The figures of the model (buffer.S, ymxr_mfol):
;
; - BF_LF: the fraction of the length of a frame, in 1/65,536 of a cycle.
; - BF_LW: the length L as a word, if it is a whole number of cycles below
;   65,536, and otherwise 0.
; - BF_EARLY: set if a source that plays once has a marker before its last
;   row.
; - BF_XPEND: bit e is set while the player without the ring still has a
;   deferred start for effect e. That is from the row that defers it to the
;   first row of the effect after the switch (buffer.S, ymxr_bcxon).
; - BF_L: the length of a frame in MFP cycles.
; - BF_NEXT: the frame of the next event.
; - BF_LEFT: minus the number of frames to that frame, in the low 24 bits of a
;   long, whose high byte is $FF. Each start that the next advance has to read
;   adds 2, and reaching the event adds 1.
;
; The figures for an event near the start of a frame (#473, decision 1;
; buffer.S, ymxr_mnear):
;
; - BF_G: G in MFP cycles, the word at 22 of the header.
; - BF_NPASS: two of the pass counts. The other two are at BF_NPASS + 8.
; - BF_NEARM: the tests of the frame that is prepared: bit e for a halt of
;   effect e, and bit 4 + e for its switch.
; - BF_NEARH and BF_NEARS: the halts and the switches that the model found
;   near the start of their frame, bit e for effect e.
; - BF_NEARW: the effects whose code writes the timer or the vector after the
;   first test of the frame that is prepared, bit e for effect e (#473,
;   decision 28; ymxr_bnset).
; - BF_NACT and BF_NARM: how often a test had to act, and how often a deferred
;   start happened at play. The call of play adds to these.
; - BF_RING: the ring of two slots, for the header in the workspace.
;
; A pass count is a byte for each effect. The end of each pass adds 1 to it,
; and each start sets it to 0 (ticks.S, PASSEND). Its place is WS_NPASS plus
; (vector >> 2) & 9, which moves bits 5 and 2 of the vector to bits 3 and 0: 9
; for effect 0 at $134, 0 for effect 1 at $110, 8 for effect 2 at $120, and 1
; for effect 3 at $114. Code that has the address of the vector therefore
; finds the count without a table.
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
; The ring of rows (rows.S): the rows that advance has to read until the end
; of the tune or of its loop, and the row that play plays.
WS_READS        equ     WS_BUF+BF_LEFT
WS_ROWAT        equ     WS_BUF+BF_NEXT
YMXR_FIXED      equ     WS_BASE+CL_SIZE+BF_SIZE
                .else
YMXR_FIXED      equ     WS_BASE+CL_SIZE
                .endif
WS_STATE        equ     YMXR_FIXED      ; the state block, on a long

; The chip.
YM_SELECT       equ     $FFFF8800
YM_PORTS        equ     $C0             ; the port directions of R7 on the ST

; The MFP: the timers by effect (SPEC.md 2.3).
;                       control   data      vector  IER     bit  keep  shift
; effect 0, Timer A     $FFFA19   $FFFA1F   $134    $FFFA07 5    $F0   0
; effect 1, Timer D     $FFFA1D   $FFFA25   $110    $FFFA09 4    $F0   0
; effect 2, Timer B     $FFFA1B   $FFFA21   $120    $FFFA07 0    $F0   0
; effect 3, Timer C     $FFFA1D   $FFFA23   $114    $FFFA09 5    $0F   4
;
; IER+4 is the pending register, IER+8 the in-service register, and IER+12 the
; mask. In a pending and an in-service register, a written 0 clears a bit, and
; a written 1 leaves it. The player therefore writes the whole byte. A bclr
; reads and writes in two bus cycles. If the MFP gets a tick of another timer
; between these, the bclr would write back a 0 for it, and that tick would be
; lost. Only software writes the enable and the mask registers, so there bclr
; is safe.
;
; The timers count the clock of the MFP, MFP_CLOCK cycles a second, through
; the prescaler that the select chooses.
MFP_CLOCK       equ     2457600
CPU_CLOCK       equ     8021247         ; the ST's 68000, cycles a second

; The operands of a tick handler, which a start patches, are at fixed offsets
; in it. Their equates come after the handlers, because the assembler measures
; them from labels, with the code of the raster monitor in between.

                .if     YMXR_MAP
; The pitch targets (pitch.S).
VERSION_PITCH   equ     $000C           ; a bound tune with a pitch block, and
                                        ; the first version that has one
SHAPE_PITCH     equ     11              ; FX_SHAPE of a pitch source
FX_PAIR         equ     FX_FIRST3       ; its pair. Only a source of three
                                        ; columns uses this long otherwise
                .if     YMXR_CODED
FX_PITCHSEL     equ     FX_BSEL         ; the register that it writes, for the
                .else                   ; sync of a voice (sync.S, SBUSY)
FX_PITCHSEL     equ     FX_FIRST2
                .endif
TAG_PITCH       equ     -9              ; its tag in WS_SOURCES, after the
                                        ; address of its four pairs. -8 is
                                        ; that of copy from frame (copy.S)
PITCH_COLUMN    equ     38              ; the first pitch column in a table
PITCH_COLUMNS   equ     12              ; with every group, and their number
PITCH_BUZZER    equ     3               ; the target of a pair for the buzzer
PITCH_RATIO     equ     45303           ; 65536 * 128 * (1 - 2^(-1/128))
; The vector of the timer of each effect.
PITCH_TIMER0    equ     $134
PITCH_TIMER1    equ     $110
PITCH_TIMER2    equ     $120
PITCH_TIMER3    equ     $114

; The pitch block (BINARIES.md 1.6).
PB_PERIOD       equ     0               ; the scale of the tones: the period
                                        ; of entry 0, 16.16
PB_ENTRIES      equ     4               ; the number of its entries, or 0
PB_OCTAVE       equ     6               ; and of those in an octave, 128 * 2^n
PB_SCALE        equ     8               ; that of the buzzer has the same
PB_PAIRS        equ     16              ; the number of pairs
PB_STATE        equ     20              ; the bytes of the state block of the
                                        ; tune's table, a multiple of 4
PB_LIST         equ     24              ; the pairs
PB_PAIR         equ     8               ; the size of a pair: the effect, the
                                        ; source, the target less 31, the
                                        ; number of levels, and a word with
                                        ; the offset of its list of detunes

; Whether a handler ends in a jump to the end of the general handler of its
; effect, which can call the host or end the mark of the monitor.
PITCH_ENDS      equ     YMXR_CALLBACKS|YMXR_PERF
; A handler for a tone, 32 bytes at a multiple of 32. The fine half is at the
; place of the coarse one, exclusive or 8.
PT_ROW          equ     32
PT_FALL         equ     8               ; a lower level: the entry for the fine
                                        ; half alone. That of both is 0
PT_FALLCOARSE   equ     4               ; the coarse half there
PT_FALLAIM      equ     18              ; and the aim
                .if     PITCH_ENDS
PT_RISE         equ     0               ; a higher level: its entry
PT_LAST         equ     8               ; the write of the coarse half, or a
PT_RISECOARSE   equ     12              ; bra.s in its first word
PT_FLIP         equ     $21FC^$6006     ; from one to the other
PT_RISEAIM      equ     18
                .else
                .if     YMXR_AEOI
PT_RISE         equ     6
                .else
PT_RISE         equ     0
                .endif
PT_LAST         equ     20              ; the same with an rte
PT_RISECOARSE   equ     24
PT_FLIP         equ     $21FC^$4E73
PT_RISEAIM      equ     PT_RISE+2
                .endif
PT_SAMEAIM      equ     2               ; the same level: the aim. Its entry is
                                        ; 0
; A handler for the buzzer, 64 bytes at a multiple of 64.
PZ_ROW          equ     64
PZ_COARSE       equ     4               ; the coarse half. Its entry is 0
PZ_FINE         equ     8               ; the entry for the fine half and R13
PZ_SHAPE        equ     16              ; and that for R13 alone
PZ_AIM          equ     26              ; the aim
; The last word of row k has the mask of the comparisons 16 k to 16 k + 15.
;
; The aim is move.w #entry,(xxx).w to the low word of the vector. With the
; monitor it is move.w #entry,(xxx).l, to that of the operand of the jump in
; the head of the effect.
                .if     YMXR_PERF
PITCH_AIM       equ     $33FC
                .else
PITCH_AIM       equ     $31FC
                .endif
; That operand is at PHEAD_ROW in the head. The word before the head, with the
; address of the vector, is at PHEAD_VECTOR from the operand.
PHEAD_ROW       equ     8
PHEAD_VECTOR    equ     -10

; The record of a pair, after its two chains. A fill reads the first five with
; one instruction, and a short fill the next three.
PR_NOW          equ     0               ; the chain that runs
PR_FILL         equ     4               ; the fill
PR_LIST         equ     8               ; the list of the detunes
PR_SCALE        equ     12              ; the scale, and 32,768
PR_OTHER        equ     16              ; the chain that does not run
PR_DETUNES      equ     20              ; the list of the detunes
PR_NOTES        equ     24              ; the scale
PR_SHORT        equ     28              ; the short fill
PR_ROWS         equ     32              ; the list of the rows
PR_PLACE        equ     36              ; the address of the long that has the
                                        ; running handler (PLACE)
PR_CYCLE        equ     40              ; the bytes of a chain, a word
PR_SHIFT        equ     42              ; those of a row, 2^5 or 2^6, a word

; A tune of version 13 has a cut or a deferred start on a pitch source
; (pitch_cut.S). In its pitch block the last word of a pair has three bits above
; the number of the detunes. Bit 15 is set for a pair with a cut or a deferred
; start, bit 14 for one that runs while a deferred start waits, and bit 13 for
; one that runs while a deferred start of the same pair waits.
VERSION_PCUT    equ     $000D
PB_FLAGS        equ     6
; Its records have more fields. A row of a source is an index in the list
; of the rows here, 4 or 8 bytes a row.
PR_LEVELS       equ     44              ; the level of row 0, and those of the
                                        ; other rows after it
PR_FIRST        equ     48              ; the first row of the cut, a word,
PR_LAST         equ     50              ; the last one, a word,
PR_NEXT         equ     52              ; and the index after it, a word. It is
                                        ; 0 for a cut with every row
PR_CUT          equ     54              ; the number of the cut, a byte
PR_SAME         equ     55              ; not 0 if the first row has the level
                                        ; of the last one, a byte
PR_SAME2        equ     56              ; and if the last row has that of the
                                        ; row before it, a byte
PR_SWAP         equ     57              ; below 0 if a deferred start has
                                        ; PR_OTHER, and PR_NOW runs until its
                                        ; switch (pitch_wait.S)
PR_FLAGS        equ     58              ; PB_FLAGS of the pair, a word
PR_DATA         equ     60              ; the first row of the source in the tune
PR_THIRD        equ     64              ; the third chain of a pair with bit 13
PR_SIZE         equ     68
; A chain of such a tune has its head in the 32 bytes before row 0.
CH_HEAD         equ     32
CH_PAIR         equ     -32             ; the pair, a long
CH_FROM         equ     -28             ; the chain that runs before this one,
                                        ; a long
CH_FIRST        equ     -24             ; PR_FIRST, PR_LAST and PR_NEXT of its
CH_LAST         equ     -22             ; last fill, a word each
CH_NEXT         equ     -20
CH_ROW          equ     -18             ; the row of its whole handler, a word
CH_AIM          equ     -16             ; the aim of the last row: its place,
CH_WORD         equ     -14             ; and the entry that it has without the
                                        ; cut, a word each
CH_AIM2         equ     -12             ; and the same for the aim of the row
CH_WORD2        equ     -10             ; before that
CH_FINE         equ     -8              ; the place of the fine half in its
CH_FINE2        equ     -6              ; first handler and in its last one
CH_NONE         equ     -4              ; a word for a place that it lacks
CH_WAITS        equ     -2              ; the low word of the chain of a
                                        ; deferred start that waited when this
                                        ; one started, a word
; Before the head it has two or three more handlers of 48 bytes, if bit 15 or
; bit 14 of the flags is set.
CH_ENTRY        equ     -80             ; row F after row L
CH_WHOLE        equ     -128            ; a row after a row of another cut
CH_END          equ     -176            ; row L with its aim last
CH_ROOM         equ     128             ; the bytes before row 0 for two of
CH_ROOM3        equ     192             ; them, and for three
; Such a handler has three writes of 8 bytes, the aim, the end of a row and a
; jump, which a deferred start uses. Its entry is at one of the writes or at
; the aim.
PX_WRITE1       equ     0
PX_WRITE2       equ     8
PX_WRITE3       equ     16
PX_AIM          equ     24
PX_JUMP         equ     42
PX_SIZE         equ     48
                .if     YMXR_AEOI&(PITCH_ENDS=0)
PX_ENDED        equ     PX_AIM+6        ; the end of what ymxr_pended writes
                .else
PX_ENDED        equ     PX_AIM+12+(2*YMXR_PERF)
                .endif
; In a write, the long with the register and the value, and the value alone.
PX_LONG         equ     2
PX_VALUE        equ     4
; Three branches that can be in the first word of an aim. The hook of a deferred
; start goes to the jump of the same handler. The whole handler of row L goes on
; at the aim of the end handler, or at that of the entry handler if the cut has
; one row.
PX_HOOKW        equ     $6000|(PX_JUMP-PX_AIM-2)
PX_TOEND        equ     $6000|((CH_END-CH_WHOLE-2)&$FF)
PX_TOENTRY      equ     $6000|(CH_ENTRY-CH_WHOLE-2)

; The frame of ymxr_pitchinit on the stack.
PI_TONE         equ     0               ; the scale of the tones
PI_BUZZER       equ     4               ; and that of the buzzer
PI_BLOCK        equ     8               ; the pitch block
PI_ROWS         equ     12              ; of the source: its rows in the tune,
PI_LEVELS       equ     16              ; its levels,
PI_PAIRS        equ     20              ; the addresses of its pairs,
PI_LIST         equ     24              ; the list of its rows,
PI_FILL         equ     28              ; its fill
PI_SHORT        equ     32              ; and its short fill
PI_PLACE        equ     36              ; PR_PLACE of the pair
PI_SOURCE       equ     40              ; the number of the source, a word
PI_LEFT         equ     42              ; the pairs that are left, a word
                .if     PITCH_ENDS
PI_ENDS         equ     44              ; the end of a row from the address of
PI_JUMP         equ     46+(2*YMXR_PERF) ; the aim on, and the jump in it
PI_SIZE         equ     52+(2*YMXR_PERF)
                .else
PI_SIZE         equ     44
                .endif
; And that of ymxr_pcode.
PG_STEPS        equ     0               ; up to 16 comparisons, two levels each
PG_WORD         equ     32              ; the place of their mask in a chain
PG_ROW          equ     34              ; the bytes of a row
PG_FILL         equ     36              ; the fill
PG_SKIP         equ     40              ; a branch in it
PG_ADD          equ     44              ; the instruction for the next bit
PG_SIZE         equ     46
                .endif
