# Stage 2d of #473: copy from frame in the buffered core (2d-0, 2d-1, 2d-2)

Worktree ~/git/YMXR-473, uncommitted, on top of snapshot 2e06343. Scratch:
s2dimpl/ (logs/, tools/). No git state changed.

## What the core does now (-map, YMXR_BUFFERED=1)

- Frame values as instructions (decision 1): the advance keeps ymxr_afv
  (14 bytes, buffer.S) and appends `move.b #v,d16(a4)` into ymxr_fv for
  each frame value (emits.S EFV; columns.S KFV/KBIT/CPUT; play.S csteps,
  R7/R13 tail). d3: high word cmask, low word the block's count. Init
  copies ymxr_fv0 into ymxr_afv (ymxr_bring).
- ymxr_cread reads FX_SELECT and the claims mask, not the control
  register; SHAPE_SYNCED counts as two columns.
- buffer.S, new section before ymxr_bring: ymxr_bcput (emits a register's
  immediate only while its owner's CX handler is aimed), ymxr_bcsome stubs
  (vector write-back appended as `move.l #h,vec.w`), ymxr_bcopywide /
  ymxr_bcopystart (ECALL ymxr_pw0 + values, model FX_BLOOK/FX_BSEL),
  ymxr_bcxon (model from ymxr_brun for ymxr_xback; slots appended as
  `move.l #$RR00VV00,d16(a4)`, then `move.l #entry,vec.w`).
- The plain ymxr_csome/copywide/copystart/cxon stay assembled: copy.S is
  between ymxr_ref and the handlers, and the abs map core has 4 bytes of
  instance pad left. copy.S changes are size-neutral (copyinit's aim).
- ymxr_elkind: R = 1 takes ymxr_pl0; a column's offset is `mulu` of the
  map's column byte (ymxr_wcopy's bytes are registers, up to 13).
- sync.S: SFV writes ymxr_afv + EFV; STONE uses KBIT; copysync_5 points a3
  at the block and a4 at ymxr_afv; ymxr_syncaim and ymxr_syncwide aim at
  ymxr_bcopywide; copy on a target of a sync appends ymxr_pwsc (new
  writer, SHAPE_SYNCED); ymxr_sfirst appends ymxr_pfirstc (new, +4 bytes a
  slot: fv offset, fine, coarse) and clears d4's voice bits; ymxr_ssel
  tests FX_FIRST among the frame values and appends ymxr_pssc (new entry,
  shares ymxr_pss1 in ymxr_pss). Plain ymxr_scopy left out of the
  buffered core.
- FRAME_MAX: FX_COPY = 4*8 + 14*6 + 12*6 + 32 + 4*4 = 236 under -map:
  832 PCREL, 856 abs (was 596, 620).
- Rig (2d-0): bit 7 runs with -map ("copy from frame is in the core with
  -map"); buffered_names adds copy_cases; copy_state/copy_differs compare
  ymxr_fv and each aimed CX handler (entry, slot immediates) after every
  play call in -advance and -ticked.

## Edits near the other agent's routines

None of the listed routines changed. Nearby: ymxr_elkind (2 hunks, just
before ymxr_elsquare), ymxr_bring (bcs.w .small, the afv copy), the new
section after the map ymxr_widereset; sync.S ymxr_pss gains the label
ymxr_pss1 and ymxr_pssc after its jmp.

## Checks

- cores473: compared 131, differing or failing 0. All 34 buffered
  variants assemble (bvar). Tail check: all 8 map variants delta 4, ok.
- 2d-1, -map -frames60, -advance and -ticked, PCREL and -abs:
  copy-from-frame + 4 copy fixtures pass (the replaced/replacing one is
  left out for its cut). CX handlers aimed in 180 and 175 of 200 frames
  in the two main fixtures, plain and buffered equal.
- 2d-2 first goal: square-sync -map -ticked, 3000 frames, PCREL and -abs:
  pass, 28694 syncs with the plain gaps. sync-heads, sync-targets,
  sync-even, sync-starts, sync-copies-nodefer, sync-start-copies-nodefer
  -advance/-ticked 300 frames PCREL/-abs: pass. pwsc, pssc, pfirstc run.
- Warnings (decision 17): sync-copies-nodefer 15, sync-start-copies-
  nodefer 51 reads; every one is ymxr_cread's FX_SELECT read during the
  gap of a source that plays once (loose, pass 3b), the timer halted.
- -split (F 406): all within bound. Average margin = F + 25% P - extra:
  copy-from-frame 157 (abs 121) cycles, copy fixture 195 (abs 171),
  square-sync 684, sync-even 656, sync-starts 1032, sync-copies 1075;
  at most: 587 (505), 700 (415), 2423, 1585, 1388, 2465.
- -perf -ticked 60 frames (CX_E3 entries): copy-from-frame, 2 copy
  fixtures, sync-copies-nodefer pass.
- FRAME_MAX: largest slot 312 of 832 PCREL, 344 of 856 abs (8 tunes).
- Pass 3f spot runs: identical to s3f/logs/spots-fol.log apart from the
  rig's later clause "0 frames past the end of a tune ...".
- Style: 68k files 0 hits; the rig stays at 34.
