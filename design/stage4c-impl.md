# Stage 4 of odipar/YMXR#473: the -map half of pass 4b

Uncommitted in ~/git/YMXR-473 (snapshot 0243bd7 plus this pass); scratch
scratchpad/s4b. Done: the deferred start on the buffered core with YMXR_MAP
and YMXR_DEFER; every deferred tune plays as the plain player except
sync-copies -ticked. Pass 4c and rule 1 not started (decision 18).

## In the tree

- switches.S: the error for BUFFERED with MAP and DEFER is gone. Rig:
  BUFFERED_DEFER and its exclusion are gone; with -map the deferring cut
  cases play beside their -nodefer twins.
- Buffered ymxr_arm (deferred.S): captures FX_AMAP and FX_ACUT; the place
  under a running cut is L + 1 of FX_CRUN's cut, clamped into FX_CUT.
  Under a cut, ymxr_bkarm (buffer.S) arms the counted kind in bank
  FX_ABANK. A stepping source through a mapping runs ymxr_lstart twice
  (the page, then the place through the new writer ymxr_pla). A square or
  one row writes its entries through the armed mapping. ymxr_bhook hooks a
  lookup instance through ymxr_hooks. FX_BBANK in ymxr_brun, ymxr_elsquare.
- Remap while pending (lookup_remap.S): the move and the new writer
  ymxr_prehook (hook to the new site) in one level-7 window.
- Recut while pending (ymxr_bxrecut): the anchor moves to this frame's
  play call, AR is clamped into the new cut, ymxr_mpf predicts again; the
  move in the running bank, the armed handler placed again at L + 1
  (ymxr_bxplace, new writer ymxr_pxp) and the hook moved, in one window.
- play.S ymxr_cregs, sync.S SKEEP and SBUSY (a deviation): the buffered
  core reads the model (the record; FX_ASEL while pending), not the vector.
- Reach: rmac assembles an out-of-range `lea d16(pc)` without an error.
  PTICK, ymxr_brun, ymxr_bkwide, ymxr_bkind, the perf bar and two copy.S
  leas (buffered only, same byte count) reach through a4 or a near base.
  tools/reach.py: 0 far references in 64 variants; tools/tail.py: the
  tail rule is met on 16 map cores.
- equates.S: FX_PEND in FX_LONGEST and a fit check. FRAME_MAX of the map
  defer core 1360 PCREL, 1456 -abs (1096, 1168 without FX_PEND); the
  rig's -advance line reports the core without DEFER (1064, 1136).

## Routines of the cost study (correctness only)

- ymxr_take: `st WS_CDIRTY(a0)` under BUFFERED and MAP (sync-copies).
- ymxr_mend: under FX_CRUN, E is L of the cut, RR its loop row or L + 1.
- ymxr_banchor: AR is F of FX_CUT under a cut (was row 0).
- ymxr_mpf, ymxr_mperf, refollow unchanged; ymxr_bxrecut calls ymxr_mpf.

## Divisions and deviations

- No divu added. ymxr_rem (divu) runs once per arming where L + 1 is at
  or past R' (as before), once per recut while pending (ymxr_bxplace).
- A square armed while a recut moves its source keeps its armed level.

## Checks (all after the last 68k edit)

- cores473: compared 131, differing or failing 0. bvar: 64 + 2 assemble.
  Style: 26 68k player files 0 hits; test_ymxr.py 34.
- s4spot -map, 21 tunes: -ticked 219634 ticks and -advance pass (slot
  156 PCREL, 168 -abs). Without -map, 15 tunes (6 left out): pass.
- m4 (kit cuts, mapped, sync, sync-copies, sync-start-copies, sync-volume,
  4 deferring cut cases) -map: -advance pass; -ticked 9 of 10 pass.
  sync-copies FAILS, PCREL and -abs: frame 12, a Timer A tick, the gap
  between sync writes 2 and 3 is 486 cycles buffered, 38 plain (another
  sync length). Lead, unverified: sync.S line 1654 writes the row's
  length where FX_PENDING is set, and the buffered FX_PENDING is the
  model's at advance.
- s2d: 10 runs pass. spots3f: 28 runs pass.
- Fixture 05 -map -ticked: fails at frame 13 as before (rule 1).
- -split -map: 11 of 31 within (PCREL), 12 (-abs). Past, PCREL (-abs in
  logs/bound4.txt, within 95 cycles; mapped is within at most there):

| tune | avg | F+25% | most | F+40% |
|---|--:|--:|--:|--:|
| a-deferred-start-through-a-mapping | 816 | 696 | 1866 | 2477 |
| a-fall-after-a-loop-on-imer- | 615 | 639 | 1704 | 1679 |
| a-fall-after-a-loop | 616 | 638 | 1821 | 1665 |
| a-fall-after-a-square | 655 | 637 | 1374 | 1686 |
| a-fall-after-one-row | 632 | 636 | 2176 | 1610 |
| a-loop-after-a-loop-the-general-ha | 737 | 664 | 1306 | 1806 |
| a-pending-start-replaced-by-one-th | 895 | 815 | 5418 | 3974 |
| a-remap-before-the-switch-a-retune | 687 | 693 | 2691 | 2146 |
| a-second-deferred-start-before-the | 598 | 658 | 2851 | 1679 |
| a-square-after-a-fall | 602 | 639 | 2270 | 1682 |
| a-square-after-a-square-both-banks | 741 | 663 | 1299 | 1874 |
| a-start-before-the-switch | 586 | 646 | 2252 | 1679 |
| deferred-starts-through-a-mapping- | 1144 | 825 | 3998 | 3415 |
| remaps-between-the-identity-and-a- | 984 | 808 | 4635 | 3313 |
| two-timers-one-deferred-start-each | 860 | 710 | 3117 | 1972 |
| mapped | 681 | 971 | 2940 | 2900 |
| deferred-starts-between-a-cut-and- | 845 | 842 | 1129 | 2530 |
| deferred-starts-under-a-cut-at-1-o | 1001 | 849 | 328 | 2874 |
| deferred-starts-under-a-cut-throug | 1717 | 1062 | 14250 | 5286 |
| recuts-while-a-start-is-pending-th | 1607 | 1035 | 13586 | 4660 |

avg, most: cycles over the plain call. Pass 4b without -map had the falls
past at most (stage4-impl.md: ymxr_mpf and ymxr_mperf in the frame after
the arming). The two cut tunes 9,000 cycles past at most: not attributed.

## Not done

sync-copies -ticked -map (above); pass 4c and rule 1 (decision 18
replaces them). copy.S's last edit was made while one -ticked run was
going; every check above ran after it. Scripts: s4b/*.sh, s4b/tools.
