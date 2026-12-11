# Stage 2c's cut paths within decision 2's bound (#473)

`ccost.diff`: the whole change against a712e6d, fpass2 included (buffer.S, effect.S, emits.S,
equates.S, test_ymxr.py). Built and run in `$D/tree` and snapshots of it.

## Merge
- `patch -p1` rejected one hunk, ymxr_mfol against 2c's rule 1; the merge has fpass2's side, and
  rule 1 is at the end of ymxr_mone (`.cut`): under FX_CRUN 1 to 127 on shapes 4 to 10, R is
  L - F + 1 from the cut index; FX_FSTOP is left as it is under a cut. .orig and .rej deleted.
- ymxr_bkmodel uses EMARK (2c's `move.b d4,WS_LEFT` halted x1 and x2's model). The rig's
  TickModel keeps each timer's cut for `stop_row`, and compares FX_FSTOP only without a cut.
- After the merge: cores473 compared 131, differing or failing 0; 34 buffered variants assemble;
  tail check delta 4; 2c's runs equal s2cimpl's logs; fpass2's groups equal its logs except s2d
  (FRAME_MAX 1064 and 1136, 2c's) and cuts (the cut tunes play; 05 fails at frame 13, as in 2c).

## Profile (the merge, -map PCREL, 300 frames, `tools/rprof.py`, cycles a call)
- A recut where cnt runs (cut.ymxr, 250): 2,330, advance 1,820 and play 510, against
  ymxr_recut's 900. Advance: ymxr_brecut 570, ymxr_ekput 360, ymxr_bfl 145, ymxr_erow 125,
  ymxr_bpc 125, ymxr_brun 110, ymxr_xrows 110, ymxr_bkind 100, ymxr_bvec 90, ymxr_bloop 85. Play:
  ymxr_prow 120, ymxr_pwend 110, ymxr_pwk 90, ymxr_pcut 75, ymxr_pwc0 70.
- A start under a cut through the identity: about 1,800 for one column and 2,800 for three,
  against ymxr_kone's 670 and 1,420 (tune 12, frame 36: plain 9,676, both 15,156).
- The estimate used stage 1's fit, F plus 20 a register and 8 a byte of code: it prices the code a
  frame appends, and the cut paths spend their cycles computing it. A recut called 15 general
  routines (bsr and rts, movem, descriptor reads, mulu) to append 42 bytes: 1,820 cycles against
  the fit's 336. At play the general writer read the row again (ymxr_prow, ymxr_pcut) and rewrote
  every operand of a cnt that already ran. cut.ymxr's average over: estimated 735, measured 1,741.

## Changes
1. A recut where cnt runs (shape 4 or 7, FX_BLOOK 0): ymxr_bkc appends ymxr_pnc, row F's place,
   L - F, loop word, cell and last place; at play one compare leaves the place where F <= row <= L
   and writes row F's otherwise. Register and vector keep their values.
2. A start of one column: ymxr_bkcnt, in line, through ymxr_pn or ymxr_pn0.
3. A start of two or three columns: ymxr_bkwide, one pass a column without mulu.
4. A recut in another counted kind: ymxr_pxk reads the row from the first column's place against
   row F's, in place of ymxr_prow, ymxr_pcut and ymxr_bfl; ymxr_pxw removed.
5. Four-timers: two general-handler writers per effect (PTFX), handler and vector in the
   instructions; FX_BLOOK and FX_BSEL swapped, written in one `move.w`; ymxr_pcdd and ymxr_pcdc.

Chip and MFP writes keep the plain player's order; the advance leaves the YM and MFP registers as
they are and does not read them (the -advance runs are unchanged). Core size against the merge:
+248 bytes PCREL, +272 -abs; with the lookup +944 and +958.

## Margins of the cut tunes
Avg / most in cycles: F + 25% of the plain average less the over on average, F + 40% of the plain
most less the over at most; negative is past. Rig -split -map, 300 frames, F 398 as in decision 2:
over the cut tunes the rig measures F at -526 (PCREL) and -506 (-abs) on both trees. rprof agrees
within 5 cycles.

| tune | merge PCREL | final PCREL | merge -abs | final -abs |
|---|---|---|---|---|
| 01 | -853 / -298 | 478 / 739 | -867 / -303 | 408 / 687 |
| 02 | -656 / -402 | 338 / 1169 | -669 / -461 | 288 / 1050 |
| 03 | -67 / -987 | 208 / 905 | -70 / -1023 | 195 / 798 |
| 04 | 2 / -360 | 165 / 598 | -2 / -381 | 155 / 545 |
| 05 | 59 / -335 | 195 / 668 | 58 / -316 | 189 / 633 |
| 06 | -125 / -925 | 400 / 962 | -132 / -967 | 373 / 853 |
| 07 | 38 / -378 | 195 / 579 | 35 / -398 | 187 / 526 |
| 08 | 60 / -968 | 166 / 939 | 52 / -1004 | 153 / 828 |
| 09 | -94 / -357 | 201 / 601 | -99 / -375 | 186 / 548 |
| 10 | -41 / -1066 | 173 / 827 | -46 / -1082 | 160 / 735 |
| 11 | -166 / -1342 | 166 / 576 | -175 / -1382 | 145 / 465 |
| 12 | -246 / -1208 | 187 / 1849 | -244 / -1241 | 169 / 1748 |
| 13 | 172 / 1179 | 303 / 1228 | 183 / 1258 | 306 / 1308 |
| 14 | 74 / -165 | 191 / 564 | 75 / -137 | 186 / 570 |
| 15 | -44 / -983 | 314 / 917 | -49 / -1021 | 296 / 812 |
| x1 | 35 / -335 | 240 / 668 | 33 / -316 | 230 / 633 |
| x2 | -169 / -335 | 163 / 668 | -168 / -316 | 150 / 633 |

## Four-timers, V9 and gap (rig -split, F 398)
| build | four-timers and V9 most, merge | final | gap avg / most, merge | final |
|---|---|---|---|---|
| PCREL | 83 | 163 | 152 / 266 | 156 / 286 |
| -abs | -1 | 78 | 144 / 208 | 148 / 227 |
| -map | -8 | 118 | 139 / 167 | 146 / 205 |
| -map -abs | -98 | 32 | 132 / 109 | 138 / 149 |

Change 5 brought four-timers within; EMARK is as fpass2 has it.

## Checks at the end (final tree)
- cores473: compared 131, differing or failing 0. 34 buffered variants assemble; tail check
  delta 4 on the 8 map cores, bad 0.
- 2c's runs (-ticked, -advance; PCREL and -abs) and fpass2's eight spot groups: the merge's lines,
  so 05 still fails at frame 13 under -ticked.
- Stage 2d's (square-sync -map -ticked, spot2, adv, ends; PCREL and -abs): the merge's lines;
  largest slot 312 and 344 bytes of FRAME_MAX 1064 and 1136. Pass 3f's spots: 28 runs, the lines
  of s2dimpl/logs/spots-2d.log.
- -split: V1 to V8 and square-sync (-map) equal the merge (V5 5 and V8 4 on average); the RhYMe
  songs (-map and without) within, each margin equal or larger, the smallest Deeper - DDrums 199
  on average (-map -abs). On both trees the plain PCREL core's init reports -1 for Dopaminehufter
  and the two En Route songs, so -split leaves them out there.
- Style: the 68k files 0 hits, test_ymxr.py 34. `$D/tmp`, the runs' temporary folder, emptied.
- `bin/run` ran `mvn process-classes` twice in `$D/tree`, the edited 68k sources being newer than
  `target/classes/.built`; `.built` is pinned to 2030 since, and later runs assembled with rmac.
