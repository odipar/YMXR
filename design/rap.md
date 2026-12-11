# Decision 18: a recut that reads at play whether its timer counts

Patch rap/rap.diff on 0243bd7 with s4cost.diff (rap/base); copy rap/tree;
the resolve's spot tunes rap/tunes/z (scripts/mkz.py).

## The rule

- ymxr_bfol lists the recuts of a followed source. The first entry, under
  FX_MARK 1 or 3, is a recut on a running timer; P0 goes into FX_FSTOP
  complemented, FX_MARK becomes MARK_RECUTS (2). An entry is its frame
  less s (FX_XD, a word) and the kept cut (FX_XC, XC_SELECT for a
  restart), XN_MOST (4) at most: FX_SIZE 92 to 108.
- A later recut calls the testing entry of its writer (BTEST, ymxr_pnct
  or ymxr_pxkt): its values start with the control register, their
  length and the timer's bits ($F0 Timer C, $0F otherwise), and inside
  the window it returns past them where the bits are 0 (PTEST).
- ymxr_bres (registers kept) runs the study's refollow on each entry, X
  its cycles from s's play call less 1 where whole: past the halt (D, J T,
  at most X) a recut is left out and a restart ends the following; before
  it k = X / T, p = P + k, J and P as in the study. Then FX_CRUN the last
  cut left in, FX_FHALT s + 1 + D / L, FX_FSTOP -J, FX_MARK 3; a halt by
  frame n clears the select and FX_MARK, and an earlier halt becomes the
  next event. After another source's start FX_MARK is 0.
- ymxr_bxsel (from _xunset) joins a recut to the list with select 7, or
  resolves first on a reset row, a full list, cut 0 to cut 0, a writer
  without a testing entry (shape below 4; .fmove), 65,536 frames past the
  start, or another source's start. ymxr_bxrun (from _sel) adds a restart
  entry; a select of 0, a full list or a far frame resolves.
- ymxr_mscan skips a listed record; ymxr_bref and FX_MARK $80 are gone.
  Readers that resolve: ymxr_bxsel, _remap, _now (a start whose row leaves
  the select), _stop, the claim, SBUSY, ymxr_ssel, ymxr_cread, ymxr_bcxon,
  ymxr_bxreset, ymxr_syncxreset, the buffered ymxr_arm (not built on this
  base). _rmk leaves d3 to ymxr_bxsel and _remap under a list.

## Routines changed

- equates.S: FX_XD, FX_XC, FX_XN, FX_SIZE, WS_TRANS, WS_BASE,
  MARK_RECUTS, XC_SELECT, XN_MOST, the model's comment, the checks.
- buffer.S: PTICK (lea through a4, as in f30f521: the growth put the
  tick past the reach of pc); macros PTEST, BTEST, BTLEN, XDAY (new);
  ymxr_pnct, ymxr_pxkt, ymxr_btest, ymxr_btlen, ymxr_bxsel, ymxr_bxrun,
  ymxr_bres and ymxr_bresd (new; ymxr_bref and ymxr_bone removed);
  ymxr_bkc, ymxr_brecut (.within, comment), ymxr_bfol (rewritten),
  ymxr_bcxon, ymxr_bxreset, ymxr_mfol, ymxr_mscan, ymxr_mrows (comment).
- effect.S: _xunset, _remap, _rmk, _now, _stop, _sel. sync.S: SBUSY,
  ymxr_ssel, ymxr_syncxreset. play.S: ymxr_clentry, ymxr_cread.
  deferred.S: buffered ymxr_arm (the resolve call).
- test_ymxr.py, TickModel: __init__, _resolve and row_of (new), rows,
  read_row, before, follow, refollow, summary.

## Stage 4 (f30f521)

- ymxr_bxrecut and ymxr_pxp need no change: the arming clears FX_MARK
  after its resolve, so a pending start lists no recut. Were the following
  to survive it, ymxr_bxrecut would resolve before ymxr_mpf, its recut a
  first entry on the plain ymxr_pxp (a testing ymxr_pxp: PTEST's values
  before the window's writes). The pass needs no resolve.
- The mperf gap: ymxr_mperf sets FX_MARK 1 without FX_FSTART, FX_T or P0,
  which ymxr_bfol and ymxr_bres read. Tick 0 of a switched source is
  FX_AO cycles past frame FX_AS's play call, tick 1 reads FX_AR, T is T'.
  The fix, in mperf: FX_FSTART = FX_AS + 1; FX_T = T' (d0 after mulu
  d1,d0, below 65,536); a long FX_FPH = FX_AO, 0 where ymxr_mone starts a
  following; FX_MARK 3 with FX_FSTOP = -(L - FX_AR + 1), L the running
  cut's last row (R - 1 under cut 0), so ymxr_bfol reads P0 = FX_AR (the
  pass reads marks 1 and 3 alike). ymxr_bres subtracts FX_FPH from X (X
  below 0 is k 0) and sets the halt FX_FSTART + (D + FX_FPH) / L. Ending
  the following instead leaves select 7 after the halt for a later read.

## Checks

- cores473 on the copy: compared 131, differing or failing 0.
- Cut cases, x1, x2, y1 to y6, -map, -ticked and -advance, PCREL and
  -abs: all play as the plain player; logs as base's but the model's
  counts, and x2's warnings of a select of another state (9, 24, 249)
  gone. Fixture 05 fails at frame 13 under -ticked, as on base. z1 to z4
  read open lists: 1000 resolves, 3000 selects of a resolve, 0 of another
  state (-ticked); 500 (-advance). Deferred: 15 pass, 21 left out (-map).

## Cost

- Map core 40620 to 41764 bytes PCREL, 40074 to 41218 -abs, other cores
  as base; a record 16 bytes more. The longest recut with a testing entry
  is 32 bytes PCREL, 46 -abs, within FX_RECUT (58, 70); FRAME_MAX and the
  largest slot as base. At play a testing entry costs 52 cycles.
- -split, F 398, advance average/most, base then copy (PCREL): x1
  1706/3348, 1556/3600; x2 1522/3026, 1621/3600; cut 2008/3018,
  2097/3082. Base: x1 past F + 25% on average (803, bound 684; -abs 814,
  683). Copy: x2 past it (698, 691; -abs 710, 690); all within F + 40%.
  Base's refollow finds a halted timer and drops later recuts; a listed
  recut appends its writer (BTEST 64 cycles, the entry about 190).
- z1 to z4, average over, base then copy: 1319/1918, 1562/1733,
  1954/1989, 1116/1430; z1 at most 3534/7160, two full lists resolved in
  a frame (ymxr_bres 5880, about 650 an entry). Deferred tunes as base.
- divu: ymxr_bres has one a live entry (k) and one for the halt; base's
  refollow has two a recut, but a full list puts four in one frame,
  against the rule of no divu in a loop. L / T once a resolve, then k
  advanced between entries by subtraction, removes the loop's division
  for a branch on long gaps. Left open.
