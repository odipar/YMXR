# Stage 2c of odipar/YMXR#473: passes 2c-1 and 2c-2 (cuts in the buffered core)

Worktree ~/git/YMXR-473, uncommitted, on snapshot 72be335 (following alone, 2d to 2d-2).
Scratch: s2cimpl (scripts repointed, logs in s2cimpl/logs).

## Edits

- buffer.S, writers (play call): ymxr_pwk (ymxr_pw after ymxr_prow and the clamp), ymxr_pcut
  (F, L longs: rows past F where F <= row <= L, else 0), ymxr_plk (ymxr_pl the same way, entry
  ymxr_pl1 split out of ymxr_pl), ymxr_pxw (recut within the running counted kind: loop word,
  last place, each column's place and cell; registers, page byte and vector are left as they are).
  Every emitted place is at row F.
- buffer.S, advance, new "cut" section before the ring: ymxr_bkone (identity start under a cut,
  cnt/env/cwide bank 0, pwk or pw0), ymxr_bkstart (mapping start: lc/le/lg(+1), xfill/xpage fill
  first, plk or pl0), ymxr_brecut (.fkeep/.none, .fone, .fwide, .within via pxw, .general via plk
  and fill), ymxr_bxreset (one window as widereset; TWS_P2 for SHAPE_SYNCED), helpers bksrc,
  bkind, bkrows, bloop, bfl, bkregs, bfirst, ekput, elput, bpc, bloopw, blastp, bvec, brows, bmap
  (map row out of FX_BSEL and the column count). Reuses cut.S's xcut, xhead, xfill, xpage.
- Listed routine edit: ymxr_mfol, rule 1 at the FX_FSTOP site, buffer.S lines 2084-2098: the
  `beq.s .stop` after `tst.b WS_EARLY` now `beq.s .cut`, and `.cut:` plus an `.if YMXR_MAP` block
  of 10 instructions before `.stop`: under FX_CRUN other than 0 and shape 4 to 9, d3 = L - F
  (uses d1, a1; d0 kept). Self-contained: dropping the block and pointing the branch back at
  .stop removes it. The 300-frame ticked pass of the 14 fixtures (34 once-starts followed, 34
  halts) runs with it.
- effect.S (buffered only): _xunset reads FX_SELECT and masks with 7, calls ymxr_brecut; _xcut
  calls ymxr_bkone; _xcall calls ymxr_bxreset; square start writes FX_BSEL = FX_TARGET.
- lookup_start.S: square through a transformation writes FX_BSEL after ymxr_elsquare (the
  call site, not ymxr_elsquare).
- sync.S: buffered ymxr_syncxreset = cut 0 ymxr_syncreset, else ymxr_bxreset; init aims XCALL at
  ymxr_bxreset; ymxr_ssecond now assembled for the player without the ring only.
- equates.S: FX_RECUT (70 abs, 58 PCREL) and an assertion that .general plus fast remap and a start
  under a cut fit; FX_LONGEST = 12 + FX_RECUT + FX_REMAP + 6 + 16 (184 / 166): FRAME_MAX 1136 abs,
  1064 PCREL (from 856, 832).
- Rig: bit 6 out of BUFFERED_LATER with -map ("a cut is in the core with -map"); cuts.ymxr in
  UNDEFERRED; cut_cases (deferring ones as twins) in buffered_names with -map. x1, x2 not yet in
  cut_cases (2c-3).
- Untouched: cut.S, play.S, start.S, emits.S, copy.S, init.S, lookup_remap.S; following's
  routines apart from the rule 1 site; ymxr_esquare, ymxr_elsquare, ymxr_erow, ymxr_prow, ymxr_ps.

## Checks

- cores473: compared 131, differing or failing 0. bvar: every buffered variant assembles (32 +
  2 sndh). tail.py: all 8 map variants delta 4 ok (region unchanged).
- Style: buffer.S, effect.S, sync.S, equates.S, lookup_start.S 0 hits; the rig 34.
- -advance -frames300, 15 fixtures + x1 + x2, PCREL and -abs: pass, 0 left out; largest slot
  270 of 1064 (PCREL), 306 of 1136 (-abs); 168 once-source starts followed as set.
- -ticked -frames120, 17 tunes, PCREL and -abs (identical logs): all pass except
  05 (plays once, started again by a select): frame 13 a tick halts in the buffered core; the
  design's run B predicts this (rows 12-13, a select alone on a halted source is not followed,
  frames 13, 31, 49); x1, x2 differ as rule 1 alone predicts (need 2c-3's refollow).
- -ticked -frames300 PCREL on the 14 others (incl. 13, 14 through a transformation, 12 two and
  three columns, cuts-nodefer): pass, 272614 ticks, 34 once-starts followed, 34 halts as fired;
  warnings: 02-cuts-nodefer 60 reads (design: cuts.ymxr reads answered otherwise).

- -ticked -frames300 -abs on the 14: pass, figures as PCREL (272614 ticks, 34 followed, 34 halts).

## Decision 2: the bound fails (-split, PCREL, F 398)

14 of 15 tunes past F + 25% on average or F + 40% at most (cut.ymxr among them; the line was cut
off in the log). Over against the bound, in cycles: 02 cuts-nodefer avg 1686 / 954, most 2228 /
1826; 03 avg 840 / 773, most 3018 / 2032; 06 avg 972 / 846, most 3322 / 2396; 08 most 3742 /
2774; 11 avg 969 / 804, most 3562 / 2220; 12 (two and three columns) avg 1442 / 1196, most 5480 /
4268; 14 most 3212 / 3049; 15 avg 791 / 747, most 3054 / 2072. The design estimated cut.ymxr's
average over at 735 against 890. -split -abs: the same 14 past (04 also on average, 687 / 685); figures within 1% of PCREL. Per
the task, the passes stop here; the cost has not been broken down (writer, advance, mark pass).
## Not run

- Stage 2d checks (spot2.sh, adv.sh, ends.sh) and pass 3f spots (spots.sh): not run.
