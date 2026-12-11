# Following at the advance (#473): fpass

fpass.diff applies to buffered-473-wip at 2e06343 (`git apply --check` on a
fresh archive) and has deeper.diff's buffer.S hunks, which applied to 2a52f67
unchanged. It edits buffer.S (the emitters' marks, the model, ymxr_minit),
emits.S (EMARK) and equates.S; play.S, start.S and the copy-from-frame code
keep their text. Base: 2a52f67 with deeper's buffer.S, the rig at 2e06343.

## Profile before (fprof.py, -map, 120 frames)

The per-frame test is 32 cycles (34 taken), not 28; it is unchanged. V1 to V8:
35 starts, 5 halts; a start costs a pass over four records in the next
advance, 820 cycles where the halt is in the frame after it (30 of 35), 1026
later; a halt 462; a start not followed 394 (V5, V8). Pass 267 a frame (283 on
V5, V8). V3: seven sources on effect 0, one select and count. Dopaminehufter
(1500 frames): 94 starts, 2 to 4 sources an effect, each with its own count.

## Design

1. EMARK at the start: bits 7, 6 and 5 set write d2 at FX_MARK, add 2 to the
   high byte of WS_LEFT, and the record at WS_MREC. Otherwise ymxr_emark:
   FX_MARK 0, or for d2 1 to 127 d2 with 4 added (a scan, as base).
2. A high byte of 1 is one start and no event: ymxr_mone on WS_MREC, and
   ymxr_mlater moves the next event to its halt where that comes first. Else
   ymxr_mscan: n by the parity of the high byte, a4 and a5 set at a start.
3. Per record under FX_KEY (select, count): FX_T; FX_RLIM, the largest last
   row halting in the next frame; FX_RQ and FX_Q, the last row halting later.
4. The marker test is a `nop` or `bra.s` that ymxr_minit writes.
5. The rig reads FX_FSTOP, FX_FHALT and FX_FROM after every followed start:
   66 of the 366 cycles of the short path write fields only the rig reads.

| idea (cycles a start, by 68000 timings) | cycles | bytes |
|---|---|---|
| 1 test and record at the start | +38 in the start's advance, +74 bit 7 set; 394 pass to 0 | +16 a site (6; 8 with the lookup), +18 |
| 2 one start: no loop | -200; head +44 | pass 308 to 446, with 3 and 6 |
| 3 T under FX_KEY | -150 hit; +54, +56 a miss | RAM +4 a record |
| 4 q from the last row | -130 hit; +28 to +56, +50 a miss | RAM +8 a record |
| 5 marker test at init | -18 | +18 |
| 6 n by parity, lazy a4, a5 | -36 start and event, -16 event | in 2 |

Code +270 bytes (+302 with the lookup), workspace +52.

| pass (cycles) | base | fpass |
|---|---|---|
| start halting next frame, hit / learning FX_RLIM | 820 | 366 / 556 |
| start halting later, FX_RQ hit / new select or count | 1026 | 462 / 1000 (1230 with an event) |
| halt / event of an ended following | 462 / - | 470 / 454 |
| start not followed | 394 | 0 (98 in its advance) |

V2, V3, V7: pass 138 a frame (267). Dopaminehufter: 76 of 94 starts change
select or count; 29 events of an ended following; pass 83.4 a frame (81.2).

## Not done

- Two ways of the cache on select, count and last row: Dopaminehufter's full
  computations 79 to 39 of 94 (three ways 14), about 540 cycles each.
- A rig that checks FX_FSTOP and FX_FHALT only where the select stays: -66.
- The test in the pass (EMARK 44): start's advance -18, pass +28.
- An exact next event at a start that ends a following: ~300 at the start to
  save a 454 pass later. An unrolled scan: -40, +100 bytes.

## Checks (text identical to base)

cores473: compared 131, differing or failing 0. bvar2b: 34 variants
assemble. -ticked PCREL and -abs: V1 to V8 (-map), V9, gap, counted,
four-timers 40, F1, F2 (and two -length runs), A New Sound, I need rest,
En Route both (-abs), Dopaminehufter -map -abs, Deeper - DDrums 9984,
claims, preempt, synergy, squares through a mapping. Style check: 0 hits.

## Margins (prof3.py -split, advance every frame, F 398)

| tune | avg before, after | most before, after |
|---|---|---|
| four-timers 40; V9 | 424, 423; 402, 401 | 89, 51 |
| counted; gap | 291, 302; 122, 147 | 427, 427; 283, 209 |
| V1; V2; V3; V4 | -90, 27; -98, 20; -100, 18; -99, 18 | 812, 774 |
| V5; V8 | -141, -9; -141, -10 | 536, 774 |
| V6; V7 | -101, 17; -114, 4 | 812, 774 |
| F1; F2 | 89, 127; 112, 134 | 607, 569; 182, 182 |
| A New Sound | 310, 314 | 1010, 1010 |
| Deeper - DDrums | 174, 191 | 1035, 997 |
| En Route - Flashback; The players | 312, 312; 227, 234 | 1375, 1375; 870, 832 |
| I need rest | 291, 292 | 1446, 1446 |
| Dopaminehufter (-map) | 183, 185 | 835, 973 |

Songs -abs. Every most margin is positive; V5 and V8 stay 9 and 10 short of
F + 25% on average. A most that falls by 38 is a frame with a start (EMARK 62
cycles, base 24); gap's 74 is a start with bit 5 clear (ymxr_emark, 98).
