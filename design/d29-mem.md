# The memory of the buffered player (#473, 0.39.0)

Base is `mem/base`, the main line of #473 at wip 2af55b7. Four trees,
each an rsync copy of base with one change, each with a patch beside it
(`diff -ruN --exclude=target base tree-X`):

| tree | patch | change | interface |
|---|---|---|---|
| tree-core | core.patch | 25 word branches of buffer.S as byte branches, and a branch to the next instruction cut | the same |
| tree-bound | bound.patch | a slot of each subtune's bytes, computed at init | the same header and fields; the slot's bytes change |
| tree-packed | packed.patch | frames of their bytes, one after the other in the ring | the same header; the slot's place and its next index change |
| tree-wsone | wsone.patch | the workspace's ring of one slot | YMXR_FIXED less FRAME_MAX; the workspace's ring changes |

The tools in `mem/tools` measure and check; `mem/logs` has every log.

## 1. Base, measured

### How

- Cores: each of the thirty-two buffered SNDH cores, `YMXR_sndh.S`
  assembled whole with the ring, against the same core without the ring
  (`tools/cores32.sh`). The tools on base have no `-buffered`, so the
  figures are of whole cores; a tool links fewer pieces.
- Frames: the rig's `-advance` on the kit (less wrong-version), the
  eleven tunes of ym/test, the fix set and z1 to z4, with `-map` and
  without, PCREL and `-abs`; a hook at `ymxr_clpast` records the bytes
  of each frame the advance writes, from the slot's first byte to the
  end of its code, 3,002 frames a tune (`tools/frames.sh`,
  `tools/meas.sh`). The sequences are in `logs/base-seq`.
- Workspace: `YMXR_FIXED` and the subtune's state block.
- Resident: core, workspace and the default ring of 5 slots of
  `FRAME_MAX` (decision 27). The plain twin's resident bytes are its
  core, its `YMXR_FIXED` and the state block.
- Cycles: `-split` and `-map -split` on the kit and the eleven tunes
  (`tools/split.sh`).

### The cores

| core | buffered | plain | over | `FRAME_MAX` | `YMXR_FIXED` | plain `YMXR_FIXED` | ring of 5 slots | core, `YMXR_FIXED` and ring |
|---|---|---|---|---|---|---|---|---|
| buf | 18410 | 15028 | 3382 | 600 | 3564 | 2196 | 3000 | 24974 |
| cb-buf | 19048 | 15666 | 3382 | 600 | 3564 | 2196 | 3000 | 25612 |
| abs-buf | 18192 | 14686 | 3506 | 600 | 3564 | 2196 | 3000 | 24756 |
| abs-cb-buf | 18830 | 15324 | 3506 | 600 | 3564 | 2196 | 3000 | 25394 |
| perf-buf | 20298 | 16908 | 3390 | 600 | 3564 | 2196 | 3000 | 26862 |
| perf-cb-buf | 20936 | 17546 | 3390 | 600 | 3564 | 2196 | 3000 | 27500 |
| perf-abs-buf | 20080 | 16566 | 3514 | 600 | 3564 | 2196 | 3000 | 26644 |
| perf-abs-cb-buf | 20718 | 17204 | 3514 | 600 | 3564 | 2196 | 3000 | 27282 |
| map-buf | 44912 | 34212 | 10700 | 1116 | 4840 | 2344 | 5580 | 55332 |
| map-cb-buf | 45836 | 35136 | 10700 | 1116 | 4840 | 2344 | 5580 | 56256 |
| abs-map-buf | 44410 | 33660 | 10750 | 1188 | 4984 | 2344 | 5940 | 55334 |
| abs-map-cb-buf | 45846 | 35096 | 10750 | 1188 | 4984 | 2344 | 5940 | 56770 |
| perf-map-buf | 49538 | 38828 | 10710 | 1116 | 4840 | 2344 | 5580 | 59958 |
| perf-map-cb-buf | 50508 | 39798 | 10710 | 1116 | 4840 | 2344 | 5580 | 60928 |
| perf-abs-map-buf | 49292 | 38532 | 10760 | 1188 | 4984 | 2344 | 5940 | 60216 |
| perf-abs-map-cb-buf | 50006 | 39246 | 10760 | 1188 | 4984 | 2344 | 5940 | 60930 |
| defer-buf | 25854 | 19974 | 5880 | 632 | 3892 | 2372 | 3160 | 32906 |
| defer-cb-buf | 26880 | 21000 | 5880 | 632 | 3892 | 2372 | 3160 | 33932 |
| abs-defer-buf | 25824 | 19812 | 6012 | 632 | 3892 | 2372 | 3160 | 32876 |
| abs-defer-cb-buf | 26850 | 20838 | 6012 | 632 | 3892 | 2372 | 3160 | 33902 |
| perf-defer-buf | 29406 | 23518 | 5888 | 632 | 3892 | 2372 | 3160 | 36458 |
| perf-defer-cb-buf | 30432 | 24544 | 5888 | 632 | 3892 | 2372 | 3160 | 37484 |
| perf-abs-defer-buf | 29376 | 23356 | 6020 | 632 | 3892 | 2372 | 3160 | 36428 |
| perf-abs-defer-cb-buf | 30402 | 24382 | 6020 | 632 | 3892 | 2372 | 3160 | 37454 |
| defer-map-buf | 61918 | 47210 | 14708 | 1412 | 5752 | 2520 | 7060 | 74730 |
| defer-map-cb-buf | 62894 | 48186 | 14708 | 1412 | 5752 | 2520 | 7060 | 75706 |
| abs-defer-map-buf | 61408 | 46648 | 14760 | 1508 | 5944 | 2520 | 7540 | 74892 |
| abs-defer-map-cb-buf | 65966 | 51206 | 14760 | 1508 | 5944 | 2520 | 7540 | 79450 |
| perf-defer-map-buf | 70496 | 55778 | 14718 | 1412 | 5752 | 2520 | 7060 | 83308 |
| perf-defer-map-cb-buf | 71502 | 56784 | 14718 | 1412 | 5752 | 2520 | 7060 | 84314 |
| perf-abs-defer-map-buf | 70240 | 55470 | 14770 | 1508 | 5944 | 2520 | 7540 | 83724 |
| perf-abs-defer-map-cb-buf | 71758 | 56988 | 14770 | 1508 | 5944 | 2520 | 7540 | 85242 |

The workspace of a buffered core is the plain one's, other fields of the
buffered core (112 bytes, 200 with the deferred start, 208 with the
lookup, 352 with both), and the ring's block, 56 bytes and two slots of
`FRAME_MAX`: 1,368 bytes over the plain twin, 1,520 with the deferred
start, 2,496 with the lookup, 3,232 with both.

### The core over the plain twin, by file and routine

With the lookup (map, PCREL), 10,600 bytes over the plain core in the
listing; with the deferred start and the lookup, 14,608:

| file | map | defer-map |
|---|---|---|
| buffer.S | 10,034 | 13,680 |
| play.S | +598 | +708 |
| sync.S | +442 | +610 |
| deferred.S | | +214 |
| init.S | +30 | +30 |
| lookup_start.S | -468 | -494 |
| lookup_remap.S | +20 | -118 |
| start.S | -66 | |
| stop.S | +6 | -26 |
| others | +4 | +4 |

buffer.S by role (`tools/lstsize.py`, labels by prefix):

| role | map | defer-map |
|---|---|---|
| model of the ticks (`ymxr_m*`) | 1,102 | 2,612 |
| cut writers (`ymxr_bk*`, `ymxr_brecut*`) | 1,838 | 2,188 |
| lists and the resolve (`ymxr_bx*`, `ymxr_bres`) | 1,578 | 2,182 |
| the play call and the writers it calls (`ymxr_p*`) | 1,334 | 1,814 |
| other advance writers (`ymxr_b*`) | 1,052 | 1,182 |
| copy writers (`ymxr_bc*`) | 1,108 | 1,148 |
| lookup writers (`ymxr_e*`) | 994 | 1,080 |
| init (`ymxr_bring`, `ymxr_minit`, tables) | 568 | 596 |
| near arming (`ymxr_bn*`) | 124 | 480 |
| near tests at play (`ymxr_pn*`) | 336 | 398 |

The largest routines of defer-map: `ymxr_bres` 932, `ymxr_brecut0` 642,
`ymxr_bcopystart` 492, `ymxr_mpf` 428, `ymxr_bxsel` 396, `ymxr_bcxon`
392, `ymxr_mperf` 374, `ymxr_mone` 370, `ymxr_prow` 346, `ymxr_bkwide`
340.

### The frames

| run | tunes | `FRAME_MAX` | largest frame | average frame | workspace | core | resident | plain resident |
|---|---|---|---|---|---|---|---|---|
| -map | 63 | 1,116 and 1,412 | 268 | 55.0 | 8,677 | 52,200 | 67,092 | 45,648 |
| -map -abs | 63 | 1,188 and 1,508 | 308 | 56.0 | 8,842 | 51,695 | 67,162 | 45,092 |
| without -map | 43 | 600 and 632 | 268 | 47.0 | 7,841 | 21,007 | 31,904 | 23,173 |
| without -map, -abs | 43 | 600 and 632 | 308 | 47.3 | 7,841 | 20,854 | 31,751 | 22,894 |

Workspace, core and the two resident columns are averages over the
tunes; the average frame is the average of each tune's average. Every
frame of the kit is 40 bytes at least: a frame without a write past the
block is `BS_CODE` and `jmp (a5)`. The largest frame, 268 bytes, is 24%
of the lookup core's `FRAME_MAX` of 1,116, and the average 5%: the
default ring of 5,580 bytes has room for 4 frames, which on average are
220 bytes.

Per tune, `-map`, PCREL (`tools/step1.py map`; the other runs in
`logs/base-frames-*.log`):

| tune | effects | `FRAME_MAX` | largest | average | workspace | core | resident | plain |
|---|---|---|---|---|---|---|---|---|
| chambers.ymxr | 00 | 1116 | 40 | 40.0 | 6640 | 44912 | 57132 | 38356 |
| circus.ymxr | 00 | 1116 | 40 | 40.0 | 6256 | 44912 | 56748 | 37972 |
| claims.ymxr | 0B | 1116 | 100 | 72.0 | 6364 | 44912 | 56856 | 38080 |
| copy-from-frame.ymxr | 87 | 1116 | 170 | 101.5 | 6904 | 44912 | 57396 | 38620 |
| counted.ymxr | 0F | 1116 | 228 | 54.8 | 30160 | 44912 | 80652 | 61876 |
| cut.ymxr | 41 | 1116 | 84 | 59.7 | 5772 | 44912 | 56264 | 37488 |
| cuts.ymxr | 55 | 1412 | 98 | 76.0 | 7264 | 61918 | 76242 | 51242 |
| deferred.ymxr | 19 | 1412 | 112 | 46.3 | 18976 | 61918 | 87954 | 62954 |
| envelope-counted.ymxr | 01 | 1116 | 96 | 41.8 | 14032 | 44912 | 64524 | 45748 |
| envelope.ymxr | 01 | 1116 | 94 | 41.7 | 14032 | 44912 | 64524 | 45748 |
| fine-zero.ymxr | 00 | 1116 | 40 | 40.0 | 6640 | 44912 | 57132 | 38356 |
| four-timers.ymxr | 0F | 1116 | 180 | 43.9 | 35200 | 44912 | 85692 | 66916 |
| mapped.ymxr | 3F | 1412 | 180 | 55.7 | 8888 | 61918 | 77866 | 52866 |
| plays-once.ymxr | 00 | 1116 | 40 | 40.0 | 6256 | 44912 | 56748 | 37972 |
| preempt.ymxr | 03 | 1116 | 90 | 45.9 | 7900 | 44912 | 58392 | 39616 |
| retune.ymxr | 01 | 1116 | 70 | 40.4 | 7480 | 44912 | 57972 | 39196 |
| sync-copies.ymxr | 9D | 1412 | 156 | 103.0 | 8772 | 61918 | 77750 | 52750 |
| sync-even.ymxr | 01 | 1116 | 126 | 73.1 | 6932 | 44912 | 57424 | 38648 |
| sync-heads.ymxr | 8D | 1116 | 154 | 100.9 | 7860 | 44912 | 58352 | 39576 |
| sync-start-copies.ymxr | BF | 1412 | 198 | 113.3 | 9592 | 61918 | 78570 | 53570 |
| sync-starts.ymxr | 0F | 1116 | 180 | 112.6 | 8324 | 44912 | 58816 | 40040 |
| sync-targets.ymxr | 8D | 1116 | 154 | 123.7 | 7336 | 44912 | 57828 | 39052 |
| sync-volume.ymxr | 37 | 1412 | 126 | 72.5 | 8656 | 61918 | 77634 | 52634 |
| sync.ymxr | 95 | 1412 | 136 | 67.5 | 7816 | 61918 | 76794 | 51794 |
| synergy.ymxr | 03 | 1116 | 104 | 56.4 | 9360 | 44912 | 59852 | 41076 |
| turrican-2.ymxr | 02 | 1116 | 76 | 40.1 | 6688 | 44912 | 57180 | 38404 |
| turrican.ymxr | 02 | 1116 | 76 | 43.0 | 7340 | 44912 | 57832 | 39056 |
| voices.ymxr | 0F | 1116 | 268 | 44.7 | 26128 | 44912 | 76620 | 57844 |
| Big - Samantha Fox Strip Poker 6.ym | 00 | 1116 | 40 | 40.0 | 6640 | 44912 | 57132 | 38356 |
| Chambers of Shaolin 5 - you blew it!.ym | 00 | 1116 | 40 | 40.0 | 6640 | 44912 | 57132 | 38356 |
| Circus Attractions  2.ym | 00 | 1116 | 40 | 40.0 | 6256 | 44912 | 56748 | 37972 |
| DBA 2.ym | 01 | 1116 | 78 | 47.8 | 10400 | 44912 | 60892 | 42116 |
| DBA 5.ym | 01 | 1116 | 78 | 47.5 | 10400 | 44912 | 60892 | 42116 |
| Digidrum preempt, built.ym | 03 | 1116 | 90 | 45.9 | 7900 | 44912 | 58392 | 39616 |
| Retrigger retune, built.ym | 01 | 1116 | 70 | 40.4 | 7480 | 44912 | 57972 | 39196 |
| Synergy Credits.ym | 03 | 1116 | 104 | 56.4 | 9360 | 44912 | 59852 | 41076 |
| Turrican - world 4-3.ym | 02 | 1116 | 76 | 43.0 | 7340 | 44912 | 57832 | 39056 |
| Turrican 2 - world completed 1.ym | 02 | 1116 | 76 | 40.1 | 6688 | 44912 | 57180 | 38404 |
| capture.ym | 00 | 1116 | 40 | 40.0 | 6780 | 44912 | 57272 | 38496 |
| a-deferred-start-on-a-stopped-timer.ymxr | 11 | 1412 | 76 | 42.5 | 6412 | 61918 | 75390 | 50390 |
| a-deferred-start-through-a-mapping-in-both-banks.ymxr | 31 | 1412 | 98 | 46.7 | 6568 | 61918 | 75546 | 50546 |
| a-fall-after-a-loop-on-imer-.ymxr | 18 | 1412 | 90 | 43.6 | 6412 | 61918 | 75390 | 50390 |
| a-fall-after-a-loop-the-place-kept-modulo-.ymxr | 11 | 1412 | 90 | 43.6 | 6412 | 61918 | 75390 | 50390 |
| a-fall-after-a-loop.ymxr | 11 | 1412 | 90 | 43.6 | 6412 | 61918 | 75390 | 50390 |
| a-fall-after-a-square.ymxr | 11 | 1412 | 90 | 43.7 | 6412 | 61918 | 75390 | 50390 |
| a-fall-after-one-row.ymxr | 11 | 1412 | 90 | 43.3 | 6412 | 61918 | 75390 | 50390 |
| a-loop-after-a-loop-the-general-handler-in-both-banks.ymxr | 11 | 1412 | 90 | 45.7 | 6412 | 61918 | 75390 | 50390 |
| a-pending-start-replaced-by-one-through-a-mapping.ymxr | 33 | 1412 | 148 | 52.2 | 7148 | 61918 | 76126 | 51126 |
| a-remap-before-the-switch-a-retune-after-it-a-start-that-keeps-the-mapping.ymxr | 31 | 1412 | 98 | 47.3 | 6568 | 61918 | 75546 | 50546 |
| a-remap-of-a-square-while-a-start-is-pending-the-frames-at-z.ymxr | 31 | 1412 | 84 | 43.9 | 6568 | 61918 | 75546 | 50546 |
| a-retune-before-the-switch.ymxr | 11 | 1412 | 90 | 44.1 | 6412 | 61918 | 75390 | 50390 |
| a-second-deferred-start-before-the-switch.ymxr | 11 | 1412 | 90 | 45.4 | 6412 | 61918 | 75390 | 50390 |
| a-square-after-a-fall.ymxr | 11 | 1412 | 86 | 43.4 | 6412 | 61918 | 75390 | 50390 |
| a-square-after-a-square-both-banks.ymxr | 11 | 1412 | 86 | 45.4 | 6412 | 61918 | 75390 | 50390 |
| a-start-before-the-switch.ymxr | 11 | 1412 | 90 | 45.5 | 6412 | 61918 | 75390 | 50390 |
| a-stop-before-the-switch.ymxr | 11 | 1412 | 90 | 45.9 | 6412 | 61918 | 75390 | 50390 |
| deferred-starts-through-a-mapping-of-a-square-one-row-and-three-columns.ymxr | 35 | 1412 | 156 | 53.3 | 7148 | 61918 | 76126 | 51126 |
| remaps-between-the-identity-and-a-transformation-while-a-start-is-pending.ymxr | 33 | 1412 | 156 | 52.8 | 7148 | 61918 | 76126 | 51126 |
| two-timers-one-deferred-start-each.ymxr | 13 | 1412 | 114 | 47.3 | 6844 | 61918 | 75822 | 50822 |
| z1.ymxr | 45 | 1116 | 128 | 71.2 | 6236 | 44912 | 56728 | 37952 |
| z2.ymxr | 65 | 1116 | 136 | 60.5 | 6572 | 44912 | 57064 | 38288 |
| z3.ymxr | 47 | 1116 | 172 | 80.2 | 6816 | 44912 | 57308 | 38532 |
| z4.ymxr | 49 | 1116 | 128 | 63.9 | 6236 | 44912 | 56728 | 37952 |

## 2. tree-core: the core

### The change

Twenty-five word branches of buffer.S whose displacement fits a byte in
every variant become byte branches (`bra.s`, `bsr.s`, `bcc.s`), and a
`bra.w ymxr_bres` to the instruction after it is cut: `ymxr_bres`
follows it in every variant. `tools/shortbr.py` lists the word branches
of a listing whose displacement fits a byte and whose instruction and
target are in one piece; bvar.sh and cores32.sh assemble each variant,
and rmac reports a byte branch out of reach. One branch, `bne.w .marked`
of `ymxr_mscan`, is out of reach in the deferred core without the lookup
and stays a word.

Left as they are: the branches of `ymxr_pnswitch`, `ymxr_pnhalt` and
`ymxr_mone`'s `.near`, `ymxr_bres`'s `.near` (the near rule the other
agent changes); `ymxr_bri5`'s branch, a line tree-wsone changes; the
branches inside macros (`PTFX`, the tick macros of effect.S), which the
plain cores share or whose reach differs per expansion.

### Why exact

A byte branch and a word branch to one target execute the same
instruction stream; a byte Bcc that falls through is 8 cycles against
12, and one that branches 10 against 10; `bsr.s` and `bsr.w` are 18
each. The cut `bra.w` saves 10 cycles where it runs, on the far path of
`ymxr_bxrun` into the resolve. The play call's one changed branch is
`ymxr_ptailn`'s call of `ymxr_pstart`, in a writer a frame's code
calls: a `bsr`, 18 cycles in either size. The others are in the model,
the resolve, and the cut, copy and lookup writers of the advance.

### Bytes

| core family | base | tree-core | less |
|---|---|---|---|
| buf, perf, abs, cb | 18,410 (buf) | 18,406 | 4 |
| defer | 25,854 | 25,836 | 18 |
| map | 44,912 | 44,888 | 24 |
| defer-map | 61,918 | 61,864 | 54 |

Each of the eight variants of a family is less by the same bytes
(`logs/core-cores32.log`).

### What else is in the core, and was left out

- `ymxr_bsites`, the init's table of immediates: an offset and a field
  word for each of 15 sites, 62 bytes. Grouped by field (the field, its
  offsets, 0) it is 48 bytes with a loop of the same 24 bytes: 14 bytes,
  init only. Each ring tree adds sites to this table, so the change
  waits for the choice of a ring tree.
- The four expansions of `PTFX` (76 bytes each) and the two entries of
  each writer: one routine with the tick and the vector as operands
  saves about 200 bytes at a `bsr` and an `rts`, 34 cycles, in each
  start's writer at play. A trade of play-call cycles; left as a
  proposal.
- `ymxr_clmasked` (6 bytes) and `ymxr_snew` (4 bytes) have no reference
  in the defer-map listing; whether another variant reads them is left
  to a later pass.
- Most bytes are in the model (`ymxr_m*`), the resolve and the cut
  writers, which run in the advance on each event; a cut there changes
  the advance's path, and each needs a separate proof and run of the
  rig.

### Cycles

`-split` and `-map -split`: the play call the same on every tune; the
advance the same or fewer, at most 3 cycles fewer a frame on average and
16 at most (cuts, deferred, sync, sync-copies and sync-start-copies).

The correctness runs: each of the eleven summary lines as the reference
(section 6).

## 3. tree-bound: a slot of the subtune's bytes

### The change

Init computes S, the bytes of a slot of the subtune (`ymxr_bslot`), and
divides the ring, up to 32,766 bytes, into slots of S in place of
`FRAME_MAX`; the ring in the workspace is two slots of S, inside its 2
`FRAME_MAX`. S is `FRAME_MAX`'s terms for the paths the subtune's frames
have, from the bound tune's effects byte (8), its sync byte (10) and G
(22 of the header):

    S = SB_FRAME, 40
      + E(i), each effect the subtune runs (effects bits 0 to 3)
      + SB_SYNC, 76, with bit 7 of the sync byte (a sync of a voice)
      + SB_CLAIMS, 52, with bit 5 of the sync byte (a claim list)
      + FX_COPY, 236, with the lookup and effects bit 7 (copy)
      + FX_NEAR, 48, where G is other than 0
    and SB_END, 42, where the sum is less.

    i = effects bit 4 (deferred start) + 2 effects bit 5 (the lookup)
      + 4 effects bit 6 (the cut) + 8 sync bit 7 (a sync of a voice)

SB_FRAME is 40, `BS_CODE` and the frame's last instruction. E(i) is an
effect's longest path, FX_LONGEST's terms for the features of i: the
stop, the recut with the cut, the start or with the lookup the remap,
the count, the select, with a sync the sync at a start, and with the
deferred start the windows of a pending start or an arming, and the
drop. The core has E as a table of 16 words, `ymxr_sbe`, assembled from
the same equates as FX_LONGEST; its last word, every feature, equals
FX_LONGEST or the assembly fails, so S is `FRAME_MAX` at most and equals
it for a subtune with every feature, four effects and G other than 0.

| core | `FRAME_MAX` | E(0) to E(15) |
|---|---|---|
| buf, abs | 600 | 86 for i 0 to 7, 96 for 8 to 15 |
| defer | 632 | 86, 98 alternately for 0 to 7; 96, 104 for 8 to 15 |
| map | 1,116 | 98 98 98 98 156 156 156 156 108 108 108 108 166 166 166 166 |
| abs-map | 1,188 | 104 104 104 104 174 174 174 174 114 114 114 114 184 184 184 184 |
| defer-map | 1,412 | 98 106 98 188 156 206 156 230 108 116 108 188 166 216 166 240 |
| abs-defer-map | 1,508 | 104 112 104 206 174 230 174 254 114 122 114 206 184 240 184 264 |

### Why exact

`FRAME_MAX` is the sum of one term per path a frame can write: the
slot's head and last instruction, an effect's longest path four times,
the sync, the claims, copy from frame and the near test. Each term but
the head is the path of a feature the bound tune marks in its header,
and a frame of a tune has the path only where the tune has the feature.
S keeps each term whose feature the subtune has, with the same figure,
so a frame of the subtune fits S as a frame of any tune fits
`FRAME_MAX`. The rig checks it: `buffered_pair` sizes the ring as
(frames + 1) S, with S computed in Python from the tune and the core's
`ymxr_sbe` (`slot_bytes`), and asserts that init's first slot's next
index is S; `advance_tune` asserts that the largest frame of each
subtune is S at most, and S `FRAME_MAX` at most.

The play call and the advance run the same code as base. Init runs
`ymxr_bslot`, a few hundred cycles, and `divu` by a register in place of
an immediate.

### What the tools compute

A tool that sizes a program's ring (BINARIES.md 4.11, tools.md 13.1)
computes S for each subtune of the file by the rule above, with G of
that subtune, and sizes the ring by the largest S of the file: 5 slots
of it by default, N + 1 slots for `-fillNf`, and two slots at least for
`-fillB`. Init divides the ring by each subtune's S, so a subtune of a
smaller S has more frames ahead on that ring. The figures of the rule
are the core's: the 16 words of `ymxr_sbe` and SB_FRAME, SB_SYNC,
SB_CLAIMS, FX_COPY, FX_NEAR and SB_END. Two ways to have them in the
Java and Go tools:

- a table per core family in each tool (the eight families of the table
  above, PCREL and `-abs`), and a test that reads each figure back from
  the core's assembly, as the tests read `FRAME_MAX` now; or
- a field of the descriptor with the offset of `ymxr_sbe`, the constants
  after the table, read as the tools read `FRAME_MAX` at 36 and 40: a
  change of BINARIES.md 2.2.

The tools on main are left as they are.

### Measured

| | base | tree-bound |
|---|---|---|
| core, without the lookup | 18,410 (buf) | +122 in each of the 16 cores |
| core, with the lookup | 44,912 (map) | +132 in each of the 16 cores |
| workspace | `YMXR_FIXED` | the same |
| default ring, -map, 63 tunes | 6,214 on average | 1,384 on average, 4,830 less |
| default ring, -map -abs, 63 tunes | 6,626 | 1,464, 5,162 less |
| default ring, without -map, 43 tunes | 3,056 | 805, 2,251 less |
| resident, -map, on average | 67,092 | 62,394 |
| resident, -map -abs | 67,162 | 62,132 |
| resident, without -map | 31,904 | 29,775 |
| play call and advance, `-split` and `-map -split` | | the same cycles on every tune, average and most |

S ranges from 42 (a tune that runs no effect) to 1,104
(sync-start-copies: four effects, the deferred start, the lookup, a sync
and copy from frame) with the lookup; the least saving of a tune is 5
times `FRAME_MAX` less S, 1,540 bytes there. The largest frame of a tune
is 70% of S at most where the tune runs an effect (envelope-counted, 96
of 138).

The correctness runs: each of the eleven summary lines as the reference
(section 6); the `-advance` and `-ticked` runs size each ring by S, and
`-advance` asserts each frame within S.

Per tune, `-map`, PCREL (`logs/bound-frames-map.log`):

| tune | effects | largest frame | S | ring of 5 slots | base's ring |
|---|---|---|---|---|---|
| chambers.ymxr | 00 | 40 | 42 | 210 | 5580 |
| circus.ymxr | 00 | 40 | 42 | 210 | 5580 |
| claims.ymxr | 0B | 100 | 386 | 1930 | 5580 |
| copy-from-frame.ymxr | 87 | 170 | 570 | 2850 | 5580 |
| counted.ymxr | 0F | 228 | 432 | 2160 | 5580 |
| cut.ymxr | 41 | 84 | 196 | 980 | 5580 |
| cuts.ymxr | 55 | 98 | 452 | 2260 | 7060 |
| deferred.ymxr | 19 | 112 | 252 | 1260 | 7060 |
| envelope-counted.ymxr | 01 | 96 | 138 | 690 | 5580 |
| envelope.ymxr | 01 | 94 | 138 | 690 | 5580 |
| fine-zero.ymxr | 00 | 40 | 42 | 210 | 5580 |
| four-timers.ymxr | 0F | 180 | 432 | 2160 | 5580 |
| mapped.ymxr | 3F | 180 | 792 | 3960 | 7060 |
| plays-once.ymxr | 00 | 40 | 42 | 210 | 5580 |
| preempt.ymxr | 03 | 90 | 236 | 1180 | 5580 |
| retune.ymxr | 01 | 70 | 138 | 690 | 5580 |
| sync-copies.ymxr | 9D | 156 | 700 | 3500 | 7060 |
| sync-even.ymxr | 01 | 126 | 224 | 1120 | 5580 |
| sync-heads.ymxr | 8D | 154 | 676 | 3380 | 5580 |
| sync-start-copies.ymxr | BF | 198 | 1104 | 5520 | 7060 |
| sync-starts.ymxr | 0F | 180 | 548 | 2740 | 5580 |
| sync-targets.ymxr | 8D | 154 | 676 | 3380 | 5580 |
| sync-volume.ymxr | 37 | 126 | 680 | 3400 | 7060 |
| sync.ymxr | 95 | 136 | 584 | 2920 | 7060 |
| synergy.ymxr | 03 | 104 | 236 | 1180 | 5580 |
| turrican-2.ymxr | 02 | 76 | 138 | 690 | 5580 |
| turrican.ymxr | 02 | 76 | 138 | 690 | 5580 |
| voices.ymxr | 0F | 268 | 432 | 2160 | 5580 |
| Big - Samantha Fox Strip Poker 6.ym | 00 | 40 | 42 | 210 | 5580 |
| Chambers of Shaolin 5 - you blew it!.ym | 00 | 40 | 42 | 210 | 5580 |
| Circus Attractions  2.ym | 00 | 40 | 42 | 210 | 5580 |
| DBA 2.ym | 01 | 78 | 138 | 690 | 5580 |
| DBA 5.ym | 01 | 78 | 138 | 690 | 5580 |
| Digidrum preempt, built.ym | 03 | 90 | 236 | 1180 | 5580 |
| Retrigger retune, built.ym | 01 | 70 | 138 | 690 | 5580 |
| Synergy Credits.ym | 03 | 104 | 236 | 1180 | 5580 |
| Turrican - world 4-3.ym | 02 | 76 | 138 | 690 | 5580 |
| Turrican 2 - world completed 1.ym | 02 | 76 | 138 | 690 | 5580 |
| capture.ym | 00 | 40 | 42 | 210 | 5580 |
| a-deferred-start-on-a-stopped-timer.ymxr | 11 | 76 | 146 | 730 | 7060 |
| a-deferred-start-through-a-mapping-in-both-banks.ymxr | 31 | 98 | 228 | 1140 | 7060 |
| a-fall-after-a-loop-on-imer-.ymxr | 18 | 90 | 146 | 730 | 7060 |
| a-fall-after-a-loop-the-place-kept-modulo-.ymxr | 11 | 90 | 146 | 730 | 7060 |
| a-fall-after-a-loop.ymxr | 11 | 90 | 146 | 730 | 7060 |
| a-fall-after-a-square.ymxr | 11 | 90 | 146 | 730 | 7060 |
| a-fall-after-one-row.ymxr | 11 | 90 | 146 | 730 | 7060 |
| a-loop-after-a-loop-the-general-handler-in-both-banks.ymxr | 11 | 90 | 146 | 730 | 7060 |
| a-pending-start-replaced-by-one-through-a-mapping.ymxr | 33 | 148 | 416 | 2080 | 7060 |
| a-remap-before-the-switch-a-retune-after-it-a-start-that-keeps-the-mapping.ymxr | 31 | 98 | 228 | 1140 | 7060 |
| a-remap-of-a-square-while-a-start-is-pending-the-frames-at-z.ymxr | 31 | 84 | 228 | 1140 | 7060 |
| a-retune-before-the-switch.ymxr | 11 | 90 | 146 | 730 | 7060 |
| a-second-deferred-start-before-the-switch.ymxr | 11 | 90 | 146 | 730 | 7060 |
| a-square-after-a-fall.ymxr | 11 | 86 | 146 | 730 | 7060 |
| a-square-after-a-square-both-banks.ymxr | 11 | 86 | 146 | 730 | 7060 |
| a-start-before-the-switch.ymxr | 11 | 90 | 146 | 730 | 7060 |
| a-stop-before-the-switch.ymxr | 11 | 90 | 146 | 730 | 7060 |
| deferred-starts-through-a-mapping-of-a-square-one-row-and-three-columns.ymxr | 35 | 156 | 416 | 2080 | 7060 |
| remaps-between-the-identity-and-a-transformation-while-a-start-is-pending.ymxr | 33 | 156 | 416 | 2080 | 7060 |
| two-timers-one-deferred-start-each.ymxr | 13 | 114 | 252 | 1260 | 7060 |
| z1.ymxr | 45 | 128 | 352 | 1760 | 5580 |
| z2.ymxr | 65 | 136 | 352 | 1760 | 5580 |
| z3.ymxr | 47 | 172 | 508 | 2540 | 5580 |
| z4.ymxr | 49 | 128 | 352 | 1760 | 5580 |

## 4. tree-packed: frames of their bytes

### The change

A frame is as long as its code, rounded to a word, and the next frame
begins after it. The advance:

- tests for room of `FRAME_MAX` at the write index w against the read
  index r: room where r = w (empty), where r - w > `FRAME_MAX`, and
  where r < w other than r = 0, or r = 0 with w at the ring's bytes less
  2 `FRAME_MAX` or below;
- writes the frame's first long (the address of its block) and the word
  56 after the model's pass, in place of init;
- at the end of the frame writes the index past the code as the frame's
  next index (offset 36) and the write index, or 0 where fewer than
  `FRAME_MAX` bytes are left past it; the frame of the end of the tune,
  42 bytes, moves the write index the same way.

Init writes the two limits into the advance's immediates (the ring's
bytes, up to 32,766 and even, less `FRAME_MAX`, and less 2 `FRAME_MAX`),
and no longer links slots. The play call is as on base: it runs the
frame at r and moves r to the frame's next index.

### Why the ring stays correct

A frame begins at an index of `FRAME_MAX` or more before the ring's end,
so a frame of `FRAME_MAX` bytes fits. The room test admits a frame only
where its bytes, up to `FRAME_MAX`, end before r: where r > w, r - w >
`FRAME_MAX`; where r < w and r > 0, the frame ends at the ring's end at
most and the next index, past it or 0, is other than r; where r = 0, the
frame and the next index end at the ring's bytes less `FRAME_MAX` at
most. The ring is empty where r = w, and a written frame moves w past
its bytes, other than to r: the play call and the advance tell empty
from full as on base, each writing one word.

A ring of 5 `FRAME_MAX` keeps 4 frames ahead for any frames of
`FRAME_MAX` bytes or fewer, as on base: where the advance finds no room,
either r > w and r - w is `FRAME_MAX` at most, or r = 0 and w is past
the ring's bytes less 2 `FRAME_MAX`; the bytes past the last frame
before the ring's end are fewer than `FRAME_MAX`; so the frames ahead
fill more than the ring's bytes less 2 `FRAME_MAX`, 3 `FRAME_MAX` on a
ring of 5, and are 4 or more. A smaller ring keeps fewer for some
frames: the argument reaches 4 frames from 5 `FRAME_MAX` on.
`tools/anyframes.py` checks it on random frames up to `FRAME_MAX`: 4 at
least on 5 `FRAME_MAX`, 3 on 2 bytes less.

The rig's `-advance` relaxes one assertion: the first advances on a ring
of (frames + 1) `FRAME_MAX` bytes write `BUFFERED_AHEAD` frames or more,
and where they reach the end of a short tune the test of a play call on
the empty ring with busy set comes after the end.

### Measured

| | base | tree-packed |
|---|---|---|
| core | | +42 in each of the 32 cores |
| workspace | `YMXR_FIXED` | the same |
| advance, `-split` and `-map -split`, each tune | | +80 cycles a frame (+82 at most) |
| play call | | the same cycles on every tune |
| F of `-split` (an empty frame's advance and play call) | 366 | 446 |

The rig's `-split` summary is met on both runs: 29 and 39 tunes within F
+ 25% of the plain call on average and F + 40% at most.

The ring a tune needs for 4 frames ahead, from the frames of base's
`-advance` (`tools/ringsim.py`, `logs/base-ringsim-*.log`): the least
ring, even, from which each ring up to 5 `FRAME_MAX` keeps 4 frames
ahead after each refill over the run's 3,002 frames, play reading one
frame and the advance writing until the ring is full; and the frames
ahead on the default ring of 5 `FRAME_MAX`. plays-once, 4 frames, is
left out of the averages.

| run | tunes | 4 frames in a row, average | at most | least ring, average | at most | default ring, average | frames ahead on it, average | at least |
|---|---|---|---|---|---|---|---|---|
| -map | 62 | 221 | 614 | 2,720 | 3,288 | 6,225 | 78.1 | 27 |
| -map -abs | 62 | 225 | 634 | 2,891 | 3,484 | 6,637 | 82.2 | 29 |
| without -map | 42 | 189 | 572 | 1,416 | 1,664 | 3,057 | 43.0 | 14 |
| without -map, -abs | 42 | 190 | 596 | 1,421 | 1,688 | 3,057 | 42.8 | 14 |

The least ring is about 2 `FRAME_MAX` and three frames: the room test
requires `FRAME_MAX` past the write index, and a frame begins
`FRAME_MAX` or more before the ring's end. It is a figure of the tunes
measured: for any frames up to `FRAME_MAX` bytes the ring for 4 frames
ahead is 5 `FRAME_MAX`, as on base (above). The choice of a default ring
is the user's: 5 `FRAME_MAX` keeps 4 frames ahead for any tune and 14 or
more for the tunes here; a ring of about 2 `FRAME_MAX` and a margin
keeps 4 for the tunes here and fewer for a tune of large frames.

With tree-bound's S in place of `FRAME_MAX` as the room (an estimate on
the same frames, `logs/boundpacked-ringsim-*.log`, not built), the least
ring is 782 bytes on average with the lookup (2,678 at most), 822 with
`-abs` (2,838), and 513 without the lookup (1,464).

Per tune, `-map`, PCREL:

| tune | `FRAME_MAX` | average frame | 4 frames in a row, at most | least ring | default ring | frames ahead on it, average | at least |
|---|---|---|---|---|---|---|---|
| chambers.ymxr | 1116 | 40.0 | 160 | 2352 | 5580 | 88.1 | 84 |
| circus.ymxr | 1116 | 40.0 | 160 | 2352 | 5580 | 88.1 | 84 |
| claims.ymxr | 1116 | 72.0 | 338 | 2508 | 5580 | 49.3 | 47 |
| copy-from-frame.ymxr | 1116 | 101.5 | 406 | 2570 | 5580 | 34.6 | 33 |
| counted.ymxr | 1116 | 54.8 | 348 | 2540 | 5580 | 64.4 | 60 |
| cut.ymxr | 1116 | 59.7 | 258 | 2432 | 5580 | 59.1 | 56 |
| cuts.ymxr | 1412 | 76.0 | 340 | 3100 | 7060 | 59.2 | 56 |
| deferred.ymxr | 1412 | 46.3 | 282 | 3016 | 7060 | 95.9 | 91 |
| envelope-counted.ymxr | 1116 | 41.8 | 216 | 2408 | 5580 | 84.6 | 80 |
| envelope.ymxr | 1116 | 41.7 | 214 | 2406 | 5580 | 84.6 | 80 |
| fine-zero.ymxr | 1116 | 40.0 | 160 | 2352 | 5580 | 88.1 | 84 |
| four-timers.ymxr | 1116 | 43.9 | 300 | 2476 | 5580 | 80.0 | 74 |
| mapped.ymxr | 1412 | 55.7 | 308 | 3088 | 7060 | 80.0 | 75 |
| plays-once.ymxr | 1116 | 40.0 | 160 | 2352 | 5580 | 2.5 | 1 |
| preempt.ymxr | 1116 | 45.9 | 228 | 2414 | 5580 | 76.9 | 72 |
| retune.ymxr | 1116 | 40.4 | 190 | 2382 | 5580 | 87.2 | 83 |
| sync-copies.ymxr | 1412 | 103.0 | 570 | 3258 | 7060 | 43.8 | 41 |
| sync-even.ymxr | 1116 | 73.1 | 342 | 2502 | 5580 | 48.4 | 46 |
| sync-heads.ymxr | 1116 | 100.9 | 570 | 2666 | 5580 | 35.3 | 33 |
| sync-start-copies.ymxr | 1412 | 113.3 | 614 | 3288 | 7060 | 39.7 | 36 |
| sync-starts.ymxr | 1116 | 112.6 | 572 | 2692 | 5580 | 31.7 | 29 |
| sync-targets.ymxr | 1116 | 123.7 | 534 | 2624 | 5580 | 29.1 | 27 |
| sync-volume.ymxr | 1412 | 72.5 | 386 | 3138 | 7060 | 61.4 | 58 |
| sync.ymxr | 1412 | 67.5 | 378 | 3150 | 7060 | 66.2 | 63 |
| synergy.ymxr | 1116 | 56.4 | 310 | 2464 | 5580 | 62.6 | 54 |
| turrican-2.ymxr | 1116 | 40.1 | 208 | 2388 | 5580 | 88.0 | 77 |
| turrican.ymxr | 1116 | 43.0 | 208 | 2396 | 5580 | 81.9 | 76 |
| voices.ymxr | 1116 | 44.7 | 388 | 2580 | 5580 | 79.0 | 71 |
| Big - Samantha Fox Strip Poker 6.ym | 1116 | 40.0 | 160 | 2352 | 5580 | 88.1 | 84 |
| Chambers of Shaolin 5 - you blew it!.ym | 1116 | 40.0 | 160 | 2352 | 5580 | 88.1 | 84 |
| Circus Attractions  2.ym | 1116 | 40.0 | 160 | 2352 | 5580 | 88.1 | 84 |
| DBA 2.ym | 1116 | 47.8 | 228 | 2406 | 5580 | 74.4 | 65 |
| DBA 5.ym | 1116 | 47.5 | 250 | 2408 | 5580 | 74.7 | 67 |
| Digidrum preempt, built.ym | 1116 | 45.9 | 228 | 2414 | 5580 | 76.9 | 72 |
| Retrigger retune, built.ym | 1116 | 40.4 | 190 | 2382 | 5580 | 87.2 | 83 |
| Synergy Credits.ym | 1116 | 56.4 | 310 | 2464 | 5580 | 62.6 | 54 |
| Turrican - world 4-3.ym | 1116 | 43.0 | 208 | 2396 | 5580 | 81.9 | 76 |
| Turrican 2 - world completed 1.ym | 1116 | 40.1 | 208 | 2388 | 5580 | 88.0 | 77 |
| capture.ym | 1116 | 40.0 | 160 | 2352 | 5580 | 88.1 | 84 |
| a-deferred-start-on-a-stopped-timer.ymxr | 1412 | 42.5 | 196 | 2980 | 7060 | 104.7 | 100 |
| a-deferred-start-through-a-mapping-in-both-b | 1412 | 46.7 | 218 | 3002 | 7060 | 95.7 | 90 |
| a-fall-after-a-loop-on-imer-.ymxr | 1412 | 43.6 | 246 | 2994 | 7060 | 102.0 | 97 |
| a-fall-after-a-loop-the-place-kept-modulo-.y | 1412 | 43.6 | 246 | 2994 | 7060 | 102.0 | 97 |
| a-fall-after-a-loop.ymxr | 1412 | 43.6 | 246 | 2994 | 7060 | 102.0 | 97 |
| a-fall-after-a-square.ymxr | 1412 | 43.7 | 210 | 2994 | 7060 | 102.1 | 97 |
| a-fall-after-one-row.ymxr | 1412 | 43.3 | 240 | 2994 | 7060 | 102.7 | 97 |
| a-loop-after-a-loop-the-general-handler-in-b | 1412 | 45.7 | 246 | 3030 | 7060 | 98.2 | 93 |
| a-pending-start-replaced-by-one-through-a-ma | 1412 | 52.2 | 452 | 3156 | 7060 | 85.9 | 77 |
| a-remap-before-the-switch-a-retune-after-it- | 1412 | 47.3 | 262 | 3046 | 7060 | 94.2 | 90 |
| a-remap-of-a-square-while-a-start-is-pending | 1412 | 43.9 | 254 | 3026 | 7060 | 101.7 | 97 |
| a-retune-before-the-switch.ymxr | 1412 | 44.1 | 258 | 3030 | 7060 | 100.9 | 97 |
| a-second-deferred-start-before-the-switch.ym | 1412 | 45.4 | 290 | 3038 | 7060 | 97.8 | 93 |
| a-square-after-a-fall.ymxr | 1412 | 43.4 | 242 | 3026 | 7060 | 102.0 | 97 |
| a-square-after-a-square-both-banks.ymxr | 1412 | 45.4 | 206 | 2986 | 7060 | 98.0 | 93 |
| a-start-before-the-switch.ymxr | 1412 | 45.5 | 292 | 3040 | 7060 | 97.4 | 93 |
| a-stop-before-the-switch.ymxr | 1412 | 45.9 | 266 | 3030 | 7060 | 96.9 | 92 |
| deferred-starts-through-a-mapping-of-a-squar | 1412 | 53.3 | 364 | 3058 | 7060 | 84.7 | 77 |
| remaps-between-the-identity-and-a-transforma | 1412 | 52.8 | 368 | 3140 | 7060 | 84.9 | 77 |
| two-timers-one-deferred-start-each.ymxr | 1412 | 47.3 | 334 | 3068 | 7060 | 94.2 | 89 |
| z1.ymxr | 1116 | 71.2 | 380 | 2528 | 5580 | 49.8 | 47 |
| z2.ymxr | 1116 | 60.5 | 354 | 2538 | 5580 | 58.4 | 54 |
| z3.ymxr | 1116 | 80.2 | 474 | 2616 | 5580 | 44.1 | 40 |
| z4.ymxr | 1116 | 63.9 | 380 | 2528 | 5580 | 55.4 | 51 |

The correctness runs: each of the eleven summary lines as the reference
(section 6).

## 5. tree-wsone: the workspace's ring of one slot

### The change

The ring in the workspace is one slot of `FRAME_MAX` (`BF_SIZE` less
`FRAME_MAX`, so `YMXR_FIXED` is less by `FRAME_MAX`). The index after
its one slot is that slot, so the advance's test finds it full and
returns 0. A play call on the empty ring runs the advance past that test
(`ymxr_badv0`: busy, the slot at the write index, its next) and then the
slot at the read index, which has the frame, or the frame of the end of
the tune where the advance wrote it before. On a host's ring the play
call on the empty ring runs the same entry: an empty ring has room, so
the test it skips is true there.

### Why exact

Without a ring the host calls play alone, and each play call on base
finds the ring empty, runs the advance for one frame and executes it:
the workspace's second slot is written only by an advance the host
calls. tree-wsone runs the same frame procedure into the one slot and
executes it, so each play call writes the chip, the MFP and the vectors
as on base. Past the end of the tune play returns -1 without a write
(`tools/endcheck.py`, both trees). The difference is the host's call of
the advance without a ring: on base it writes a frame ahead into the
second slot, on tree-wsone it returns 0.

### The interface

`YMXR_FIXED` changes in each buffered core, the descriptor's field at
20: 2,964 (base 3,564), 3,260 (3,892) with the deferred start, 3,724
(4,840) with the lookup, 3,796 (4,984) with ticks that read an absolute
address, 4,340 (5,752) with both, 4,436 (5,944). Each SNDH file of a
buffered core is shorter by `FRAME_MAX`, since a tool writes the
workspace's zero bytes into the file (BINARIES.md 2.6).

### Leaving the ring of the workspace out

The ring of the workspace comes before the state block, so a host that
passes a ring still has its bytes. Placing it after the state block, at
the workspace plus `YMXR_FIXED` plus the subtune's state block, rounded
to a word, makes `YMXR_FIXED` the bytes without it: a host with a ring
allocates `YMXR_FIXED` and the state block, and one without a ring
`FRAME_MAX` more (one slot as in tree-wsone, or two as on base). Init
computes the place from the state block's bytes (12 of the bound tune).
The SNDH file is played without a ring, so a tool writes the zero bytes
of the ring after the largest state block; the saving is a host's that
passes a ring and allocates the workspace, as a program of ymxr-prg
could where it puts the workspace in its BSS. This changes BINARIES.md
2.2 (field 20), 2.6 and 2.12, and the tools' workspace bytes; it is not
built here.

### Measured

| | base | tree-wsone |
|---|---|---|
| core | | +34 in each of the 32 cores |
| `YMXR_FIXED`, and each SNDH file of a buffered core | | less by `FRAME_MAX`: 600, 632, 1,116, 1,188, 1,412 or 1,508 |
| resident, -map, on average | 67,092 | 65,883 |
| resident, -map -abs | 67,162 | 65,871 |
| resident, without -map | 31,904 | 31,326 |

The resident figures keep the default ring of 5 slots; tree-wsone
changes the workspace alone. For a host without a ring, the workspace's
slot is the player's only ring, and the saving is `FRAME_MAX` of a
resident player of core and workspace.

`-split` and `-map -split`, on a host's ring: the same cycles on every
tune, average and most, and F 366 as on base. A play call on the empty
ring skips the advance's test of a full ring and the play call's test of
the advance's result; the rig times the host's ring, so this path is not
measured.

The correctness runs: each of the eleven summary lines as the reference
(section 6), the `-advance` runs with the ring in the workspace
included.

## 6. The checks

| check | base | tree-core | tree-bound | tree-packed | tree-wsone |
|---|---|---|---|---|---|
| cores473.sh, plain cores byte for byte | 0 of 131 | 0 of 131 | 0 of 131 | 0 of 131 | 0 of 131 |
| bvar.sh, every variant assembles | 0 failing of 66 | 0 of 66 | 0 of 66 | 0 of 66 | 0 of 66 |
| reachall.sh | clean | clean | clean | clean | clean |
| padall.sh, padfar | 0 in 32 | 0 in 32 | 0 in 32 | 0 in 32 | 0 in 32 |
| padall.sh, the nearest branch to 32,255 | 31,982 | 31,944 | 32,114 | 32,024 | 32,022 |
| tails.sh, buffered tail against plain (defer-map) | 19,648, 19,652 | the same | the same | the same | the same |
| style check, each file changed or written | 0 hits | 0 | 0 | 0 | 0 |

The style check reads each changed file of a tree; test_ymxr.py has 34
hits on base and the same 34 in each tree.

The correctness runs are those of `arm2/runs.sh` (`tools/runs.sh`), each
summary line against `arm2/logs/final`. On base, z-map-ticked differs
from arm2's final in two counts of the model: 1,500 selects of a resolve
against 2,000, and 3,986 starts that end unread against 3,488
(`logs/base-runs/z-map-ticked.log`); each tree is compared with base's
line for that run, and with arm2's for the other ten.

| run | tree-core | tree-bound | tree-packed | tree-wsone |
|---|---|---|---|---|
| map-ticked | as arm2 | as arm2 | as arm2 | as arm2 |
| map-ticked-abs | as arm2 | as arm2 | as arm2 | as arm2 |
| map-advance | as arm2 | as arm2 | as arm2 | as arm2 |
| map-advance-abs | as arm2 | as arm2 | as arm2 | as arm2 |
| fix-ticked | as arm2 | as arm2 | as arm2 | as arm2 |
| fixmap-near2048 | as arm2 | as arm2 | as arm2 | as arm2 |
| fix-near2048 | as arm2 | as arm2 | as arm2 | as arm2 |
| fixmap-nearj2048 | as arm2 | as arm2 | as arm2 | as arm2 |
| fixmap-neara2048 | as arm2 | as arm2 | as arm2 | as arm2 |
| fixmap-advance | as arm2 | as arm2 | as arm2 | as arm2 |
| z-map-ticked | as base | as base | as base | as base |

## 7. The sentences on main each tree changes

tree-core changes no sentence.

### tree-bound

- BINARIES.md 2.12, the header's field at 4: "the ring's bytes: 2
  `FRAME_MAX` or more; the slots are the bytes up to 32,766 divided by
  `FRAME_MAX`, rounded down" becomes two slots of S or more, divided by
  S, S the subtune's slot (defined after the table).
- 2.12: "Init without a ring uses one of two slots in the workspace"
  gains: of S bytes each, within the workspace's 2 `FRAME_MAX`.
- 2.12: "A slot is `FRAME_MAX` bytes, at the ring's first byte plus a
  multiple of `FRAME_MAX`" becomes S bytes and a multiple of S, with the
  rule of S.
- 2.12: "`FRAME_MAX` is at 36 of the descriptor, at 40 with the lookup
  in (2.2)" gains where the figures of S are, if the descriptor records
  them (2.2 then gains a field).
- 4.11, the errors of `-fill`: "N + 1 slots of M bytes, the core's
  `FRAME_MAX`" and "two slots of the core's `FRAME_MAX`" become the
  largest S of the file's subtunes.
- buffered.md: "The descriptor records `FRAME_MAX`, the bytes of a
  slot"; the header table's "two slots of `FRAME_MAX` or more"; "Init
  divides the bytes, up to 32,766, into slots of `FRAME_MAX`"; "A ring N
  frames ahead is N + 1 slots"; "4 frames ahead, five slots": each names
  S.
- tools.md 13.1: "The ring is 4 frames ahead, 5 slots of the core's
  `FRAME_MAX` (BINARIES.md 2.2)" becomes 5 slots of the largest S of the
  file's subtunes; the `-fillNf` error's "M the core's `FRAME_MAX`"
  likewise.

### tree-packed

- BINARIES.md 2.12, the header's fields at 8 and 10: "the offset of the
  slot play runs next" and "the offset of the slot the advance writes
  next" become the offset of a frame.
- 2.12: "Init writes bytes 0 to 7 and 36 of each slot" becomes: the
  advance writes them for each frame.
- 2.12: "A slot is `FRAME_MAX` bytes, at the ring's first byte plus a
  multiple of `FRAME_MAX`" becomes: a frame is its code's bytes, even,
  and begins at the write index, `FRAME_MAX` bytes or more before the
  ring's end.
- 2.12, the slot's field at 36: "the index of the slot after it; the
  last slot's is 0" becomes the index past the frame's code, or 0 where
  fewer than `FRAME_MAX` bytes are left past it.
- 2.12: "full where the slot after the write index is the read index's:
  a ring of k slots has room for k - 1 frames" becomes the room rule of
  section 4.
- 2.12, step 1 and step 4 of the advance: the test of room and the move
  of the write index past the frame.
- buffered.md: "Init divides the bytes, up to 32,766, into slots of
  `FRAME_MAX` and links each to the next, the last to the first"; "A
  ring of k slots has room for k - 1 frames"; "A ring N frames ahead is
  N + 1 slots"; and the slot's table.
- tools.md 13.1 and BINARIES.md 4.11: "The ring is 4 frames ahead, 5
  slots of the core's `FRAME_MAX`", and `-fillNf`, "a ring N frames
  ahead, N + 1 slots": a ring of 5 `FRAME_MAX` keeps 4 frames ahead for
  any frames, and 14 or more for the frames of section 4 (27 with the
  lookup); a smaller ring keeps 4 for those frames and fewer for frames
  of `FRAME_MAX`.

### tree-wsone

- BINARIES.md 2.2, the field at 20: "In a buffered core the ring's
  block, 56 bytes and two slots of `FRAME_MAX`, comes after the claims
  block ... 3,564, ..." becomes one slot, and the six figures of section
  5.
- 2.12: "Init without a ring uses one of two slots in the workspace,
  with L0 and G 0" becomes a slot, which each play call writes through
  the advance and runs; the advance called without a ring returns 0.
- 5.2 (BINARIES.md, the claims block): "the last 56 + 2 `FRAME_MAX`
  bytes" becomes 56 + `FRAME_MAX`.
- buffered.md: "Without a ring, init uses one of two slots in the
  workspace, a frame ahead, with L0 and G 0" becomes a slot, no frame
  ahead.
- tools.md: unchanged; the tools read `YMXR_FIXED` from the core.

## 8. Merging, and what is left to the user

`tools/pairs.sh` applies each two patches on base, one after the other:

| first | then | hunks that fail |
|---|---|---|
| core | bound, packed or wsone | 0 |
| bound | packed | 2 of 3 in buffer.S |
| bound | wsone | 2 of 6 in buffer.S |
| packed | wsone | 3 of 6 in buffer.S |

tree-core merges with any one ring tree. The three ring trees each
rewrite `ymxr_bring`'s division of the ring, so two of them need a merge
by hand. Their ideas compose:

- tree-bound and tree-packed: the room test and the wrap use S in place
  of `FRAME_MAX`; the limits init writes become the ring's bytes less S
  and less 2 S. Estimated on base's frames: a least ring of 782 bytes on
  average with the lookup, against 1,384 for tree-bound's 5 slots and
  2,720 for tree-packed.
- tree-bound and tree-wsone: the workspace's slot is S bytes within
  `FRAME_MAX`.
- tree-packed and tree-wsone: the ring of one slot of `FRAME_MAX` is
  below tree-packed's least ring of 2 `FRAME_MAX`, so the workspace's
  ring keeps the path of tree-wsone (the play call's advance past the
  test of room) and the host's ring the room test.

The other agent's routines (`ymxr_pnswitch`, `ymxr_pnhalt`,
`ymxr_pnact`, `ymxr_pntab`, `ymxr_minit`'s G, the fields `BF_G` to
`BF_NARM`, the rig's `near_runs`) are as on base in each tree.
tree-bound reads G at 22 of the header and adds FX_NEAR where G is other
than 0; where a28 changes the near test's bytes, FX_NEAR and so S
follow. tree-core leaves the branches of the near routines as they are.

Decisions for the user:

1. Which ring change: tree-bound (the same cycles; the tools compute S),
   tree-packed (80 cycles more a frame in the advance; the ring's
   default to choose), both, or neither.
2. For tree-packed, the default ring: 5 `FRAME_MAX` keeps 4 frames ahead
   for any frames; a ring near 2 `FRAME_MAX` and three frames keeps 4
   for the tunes measured and fewer for a tune of large frames.
3. For tree-bound, where the tools read S's figures: a table per core
   family in the tools with a test against the core, or a field of the
   descriptor (BINARIES.md 2.2).
4. tree-wsone changes the interface: `YMXR_FIXED` less `FRAME_MAX`, and
   an advance called without a ring returns 0. Moving the workspace's
   ring after the state block (section 5) saves its bytes where a host
   passes a ring, and changes BINARIES.md 2.2, 2.6 and 2.12 and the
   tools.
5. For the core: the `PTFX` writers as one routine, about 200 bytes for
   34 cycles in each start's writer at play; and `ymxr_bsites` grouped
   by field, 14 bytes, once a ring tree is chosen.