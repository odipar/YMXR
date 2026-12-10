# #473 stage 2 plan (working notes, 2026-12-10)

Stage 1 done in ~/git/YMXR-473 (uncommitted). Checks passed after the start
rework: cores 131/0, -advance x4 (largest slot 268 pc / 308 abs, FRAME_MAX
432), -ticked x4, -split pc all 27 within F+25%/F+40%. Skipped on the user's
word: -split abs (four-timers abs passed alone), -ticked -corpus, SNDH twins.

Stage 2 in #473: the state the frames write into the model (select bits,
vectors, banks); then the lookup, cuts, copy from frame and syncs.

Order:
- 2a. Syncs on the 8 cores without the lookup. The model: FX_SELECT for
  whether a timer counts (verify it mirrors every select write, stops
  included), FX_SHAPE (+ bshapes) for the running handler. sync.S reads to
  convert: SBUSY (ctrl, whether another timer writes the voice), ymxr_ssel
  (vector, ctrl, places TWC_PTR1/TWS_P2 + row bytes, $FA1D RMW, ymxr_ssync
  timed YM writes), ymxr_sfirst (vector; writes TWS_FIRST/ROWL), ymxr_ssecond
  (vector, TWC_PTR2 -> TWS_P2 at level 7), ymxr_syncwide / ymxr_syncenv
  (TWS_* writes, add.w into a cell). Tunes: sync-even, sync-starts.
  Bug to fix on the way: BUF .aimed in ymxr_widestart pops d6/a2 (8 bytes)
  where ymxr_syncwide pushed d6 only.
  Trap: routines ending in `lea YM_SELECT.w,a2` clobber the slot (a2) in the
  advance.
- 2b. The lookup cores (YMXR_MAP): running handler as an address + kind
  model (kindof reads TICK_SEL of the running handler: frame-written, so
  read the model), runrow (vector + place/half -> model + read at play),
  lstart/kone/kstartr writes -> writers, page bytes, page fills with room
  for the ring, remap (ctrl -> model), read-backs of operands the frame
  has only emitted (compute from the values).
- 2c. Cuts (cut.S): recut, xreset, xput, kone.
- 2d. Copy from frame (copy.S, columns.S fv writes and CPUT at play, CX
  handlers, ymxr_cxon reads ctrl + vector). Tunes incl. square-sync.

Open: a play-once source ending changes whether its timer counts at a
tick; the model learns it only with stage 3's tick model. Tunes that read
"counts" after a play-once end stay left out until stage 3.
