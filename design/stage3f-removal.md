# Stage 3f: tracking and the timer schedule removed (#473, decisions 15, 17)

Worktree ~/git/YMXR-473, uncommitted, on da5fbce. Logs, scripts: s3f/.

## What went
- Tracking: ymxr_model, mcheap, marm, the rows section (msome0-3, mcount0-3,
  mhalt, mrow, mres, mrb...), mscan, mnone, mpatch, mfix, mseed, mcols,
  msites, the `bsr ymxr_mfix` in init; FX_TRK, FX_TF, FX_SF, FX_TICK, FX_END,
  9 fields of the tracked timer, BF_NF, BF_SKIP, BF_FOLLOW. Model block 16
  bytes; FX_SIZE 56 to 36 (map 96 to 76).
- The schedule: ymxr_bsch, ymxr_bschrd, ymxr_mpath (only following remains,
  so the head is never patched and needs no write-back); init.S's skip of
  the 8-byte block (the claim list and cut index at I + 4S again) and its
  schedule-column exclusion in ymxr_col; sync.S's column offset. init.S and
  sync.S are as at 045c5ab there. No field was the schedule's alone.
- Kept: mfol, mfq, mpre, mrows, mtimes, minit. Plain cores byte for byte
  as 2628548 (cores473: compared 131, 0 differ).

## Bytes
All 34 buffered variants assemble. Non-map cores 2,938 smaller (tracking
2,788, the schedule 150): buf 18,950 to 16,012, sndh 19,754 to 16,816. Map
cores 2,962 (2,802 and 160): buf-map 38,512 to 35,550. Workspace 84 bytes
smaller (4 x 20 in the records, 4 in the ring block).

## Cycles
- Init (MAP=1): following 181,018 to 174,974 on four-timers (tracking's site
  write-backs 3,030, the schedule's test in each ymxr_col and mpath 3,014);
  V2 with its schedule 184,304, tracked at L0 + 10% 244,032, now 174,436.
- Per frame, tunes that followed before: margins (prof3, PCREL and -abs, 23
  tunes) as before, but counted (+6: three `mulu #36`) and rate 70 Hz (the
  model's worst frame +8: mfq's limit test). Map: `mulu #76` is 2 more.

## Formerly scheduled tunes, following alone (-ticked -map 120)
Each plays as the plain player, PCREL and -abs: every YM and MFP write of
each play call and tick matches, 0 left out. Margin avg (F + 25% of the plain
call less the cost over it) and both (advance and play) avg, the schedule
to following:

| tune | reads warned | margin PCREL | margin -abs | both avg PCREL |
|---|---|---|---|---|
| V2 | 5 | 69 to -98 | 76 to -91 | 2,099 to 2,266 |
| V4 | 5 | 70 to -99 | 77 to -92 | 2,105 to 2,275 |
| V5 | 5 | 46 to -141 | 51 to -135 | 2,171 to 2,358 |
| V6 | 5 | 69 to -101 | 76 to -94 | 2,108 to 2,278 |
| V8 | 5 | 45 to -141 | 50 to -136 | 2,182 to 2,368 |
| F1 | 5 | 117 to 89 | 113 to 86 | 1,505 to 1,533 |
| F2 | 4 | 57 to 112 | 50 to 105 | 1,627 to 1,572 |

Following's pass costs 264 to 280 cycles a frame on average in V2 to V8,
the schedule's read 76 to 79; F1 122 against 74, F2 28 against 62. V1, V3
and V7, which followed before, are at -90, -100 and -114 (PCREL). multi.sh,
9 subtune sequences at L0 and L0 + 10%: the same frames and ticks as the
plain player, F2, V2 and F1 with warnings.

## Formerly tracked tunes (-length54067.2, L0 + 10%, past tau)
V2, F1, F2 tracked at first, then ran the schedule written for L0; now each
follows and plays as the plain player, the same ticks (420, 1,450, 330),
with 10, 8 and 10 reads warned over the two runs. Each of the 28 spot runs
passes (V1 to V9, gap, counted, sync-starts and sync-even of version 15,
four-timers, preempt, Turrican, Dopaminehufter -map -abs 600, rates 25 to
200, -length) with the ticks of the run before; reads are warned in V2, V4,
V5, V6, V8, F1 and F2 alone.

## Rig (test_ymxr.py)
- Gone: tracking in TickModel; the stand-in (SCHEDULES, SCHEDULE_ALL,
  schedule_run, wrong_reads, schedule_of, with_schedule, scheduled,
  schedule_figures); buffered_pair's `loaded` and `length`.
- TickModel.before counts each read of a select by the frame code in every
  claimed effect, loose ones included; a read of another state than the
  timer's goes to `wrong`: a warning line per tune and a count in the
  summary, not a failure. The select check stays for followed effects.
- rows(): a row that changes the timer after a start of source 0 (V4, V6) is
  left to pass 3b, as after a source that plays once; without it check()
  fails with "a halt the model does not follow".
- `-length`'s global is `HOST_LENGTH` (the version constant 15 kept). The
  other agent's patch may need a rebase in TickModel.before (the read
  test, the loose test, the lazy block). Style check: the same 34 hits.

## Halt frame (divu)
Halt n + floor((FX_FSTOP + 1) T / L); tools/far.py, tools/mfq.py (5,015
cases, 0 wrong). Before: the divu overflow went to mfq and was exact, but D
wrapped at 2^32 (L 49,152, R 83,887: the halt at frame 100 for 87,482), and
the slow path (fractional L, or L of 65,536 or more) was far from D 2^31.
Now D of 2^32 or more is far ($7FFF0000, the select keeps its value), and
the slow path is exact to D + L + 1 < 2^32 (8 cycles, 2 bytes). Limit named
in the comments: a source past 83,886 rows at T 51,200 (1,747 s), or on the
slow path a halt 65,535 frames on (70 Hz: past 44,937 rows, 936 s). YMXS
sources (32,768 rows at most) are exact on every path.
