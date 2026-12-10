# Following's cost (odipar/YMXR#473, after pass 3e)

46309af in `base/`, the change in `tree/` (`fcost.diff`). Cycles from
`tools/prof3.py`: `-split`'s run (the advance a frame before each play
call) with the pass's share. Margins are decision 2's bound, F = 398, less
the cost over the plain call: average, most. "Floor" aims the pass's call
at a `rts` and keeps the per-frame test: following at no cost.

## Where following's cycles go (46309af)

- The per-frame test (`addq.l #1,WS_LEFT(a0)`, `bpl.s`): 32 in every frame.
- A mark pass, the frame after a start of a source that plays once: 1,392
  on V3 (PCREL): 230 moving WS_NEXT back to frame n (`ymxr_mrel`,
  `ymxr_mtimes`), 166 the loop over four records, 590 the start
  (`ymxr_mrows` 104, three `mulu`), 86 a followed record, 162 the arm
  (`ymxr_marm`), 346 where the halt is a later frame (a `divu`).
- An event pass, the frame of a halt: about 400, the loop and the arm. V3
  and V7 start a source in most frames and halt it there: 421 a frame.
- Dopaminehufter's worst frames (6,698 to 6,716 of the whole tune,
  101 of 600 frames) are heavy frame code (plain 4,684 at 6,714) with a
  mark pass of 1,502 to 1,656 whose halt is a later frame.
- Deeper - DDrums: 98 a frame, the floor 35. Of 513 followed starts, 47
  halt in the start's frame; of the 466 later, 183 halt in an event pass
  and 221 end at a start of another source on the effect, read by the next
  pass (25 event passes of 404 in 600 frames, each such an end).

## The change

Following counts frames. WS_NEXT is the frame of the next event; a
followed record has FX_FSTOP, the row that stops the timer, and FX_FHALT,
the frame of the halt, n + q, q = D over L rounded down, D = (FX_FSTOP + 1)
T. A pass compares frame indices: no time of frame n, no `ymxr_marm`, no
fraction word. One `divu` where L is a whole number below 65,536 (50 and
60 Hz at L0), otherwise `ymxr_mfq` (a two-step division, or an estimate
corrected with `ymxr_mtimes`). R - 1 is inline; `ymxr_mrows` runs only
where a source has a marker before its last row and reads FX_FSTOP back on
a restart of the same source (a `divu` before). `play.S` assembles the
call of following's pass; tracking patches it and keeps its times.

A mark pass: V3 1,392 to 854 (halt in frame n, PCREL); Dopaminehufter
1,502 to 1,656 before, 1,012 to 1,134 after (later halt, -abs). The pass a
frame over the whole tune: Dopaminehufter 140 to 98, Deeper - DDrums 98 to
68. Bytes: +200 in each of the 34 variants, 6 of them for tracking's three
branches kept `.w`, so its code is unchanged.

## Checks (snapshot `t3/`, binary equal to the patch)

`cores473.sh`: compared 131, differing or failing 0. `bvar2b.sh`: all 34
variants assemble. `spots.sh` (`-ticked`, pass 3e's 24 groups, PCREL and
-abs, 40 to 600 frames): equal to 46309af's output line for line.
`multi.sh`: 8 sequences of subtunes in one loaded player, each as the
plain player. `tools/mfq.py`: `ymxr_mfq` against floor(D / L) on 4,009
cases, L 1,000 to 400,000: 0 wrong. `-ticked` Dopaminehufter at host
lengths 49,643.52 and 98,304 (the slow quotient): as the plain player.

## Margins (average, most)

| tune, frames | core | 46309af | change | floor | schedule forced |
|---|---|---|---|---|---|
| four-timers, 40 | -abs | 388, 3 | 420, 3 | 485, 3 | 474, 307 |
| counted, 120 | -abs | 255, 214 | 279, 214 | 316, 214 | 289, 376 |
| gap, 120 | -abs | 90, 226 | 115, 226 | 140, 226 | 69, 288 |
| V9, 120 | -abs | 384, 3 | 400, 3 | 435, 3 | 375, 307 |
| V3, 120 | -abs | **-256**, 852 | **-93**, 852 | 157, 852 | 77, 910 |
| V7, 120 | -abs | **-271**, 852 | **-108**, 852 | 142, 852 | 65, 910 |
| Dopaminehufter, 600 | -abs | 252, **-211** | 286, 297 | 363, 845 | 308, 535 |
| Dopaminehufter, 9,954 | -abs | 92, 299 | 136, 835 | 231, 1,085 | 187, 27 |
| Deeper - DDrums, 9,984 | -abs | **-62**, 479 | **-31**, 479 | 35, 479 | 4, **-387** |
| four-timers, 40 | PCREL | 392, 89 | 424, 89 | 489, 89 | 478, 393 |
| counted, 120 | PCREL | 267, 421 | 291, 421 | 328, 421 | 301, 583 |
| gap, 120 | PCREL | 97, 283 | 122, 283 | 148, 283 | 76, 329 |
| V9, 120 | PCREL | 385, 89 | 402, 89 | 437, 89 | 377, 393 |
| V3, 120 | PCREL | **-263**, 812 | **-100**, 812 | 150, 812 | 70, 870 |
| V7, 120 | PCREL | **-277**, 812 | **-114**, 812 | 136, 812 | 59, 870 |

V4, V5, V6 and V8 bind a schedule (following answers a read wrong): the
same in every column, -abs 77, 51, 76, 50 and 842; PCREL 70, 46, 69, 45
and 802. What remains: Dopaminehufter is within over both spans. V3 and
V7, fixtures with a start in most frames, are 93 to 114 past on average
(the pass 255 a frame); the schedule is within. Deeper - DDrums is 31 past
on average: the pass costs 66 a frame and the floor is 35.

## Dopaminehufter: one figure

Only -abs with the lookup core plays it: without the lookup the rig leaves
it out (1,209 places), and PCREL's init returns -1 on both cores, its
sources ending past 32,767 bytes from the handlers (`ymxr_inreach`). Pass
3e's -211 and RhYMe's +299 are one core and cadence over two spans. The
rule at most compares the largest frame with the largest plain call, on
other frames: over 600 frames the plain call peaks at 3,792 (allowed
1,915) and frame 101 costs 5,918; over the whole tune it peaks at 5,418
(frame 9,054, allowed 2,565) and frame 6,714 costs 7,684. On average the
cost over the plain call outside the pass grows from 508 to 688 a frame
and the pass from 112 to 140, against 48 more of allowance: 252 to 92.

The advance every other frame (two in one frame, ring of 2), whole tune:
92, -4,985 before; 136, -3,919 after; 187, -2,487 schedule; -1,929 at most
with the pass removed (600 frames: 252, -3,893 and 286, -3,355). The
average is unchanged and the bound at most is for the advance every frame.
One figure: the whole tune, the advance every frame: 92, 299 before; 136,
835 after; 187, 27 schedule.

## Not done, with estimates

A cache of q on a restart of the source last followed on the effect at
the same T (one word): about 240 a mark pass. The four records unrolled:
76 a pass, about 120 bytes. The count in a word (`addq.w`, the next event
at most 255 frames on): 8 a frame. On Deeper - DDrums the three come to
24 a frame at most, short of 31; its event passes that find the source
replaced (17 a frame) need each start of a looping source to end the
following, a write in every start emitter.

## For the removal of tracking

After this patch these are tracking's alone as well: `ymxr_model` (the
tracking pass), `ymxr_marm`, WS_NF, FX_TF, FX_TICK and FX_END as times, the
`.times` arm in `ymxr_minit`, WS_FOLLOW, and in `ymxr_mpatch` the restore
of following's call and the `bsr.w` to `ymxr_model`; `play.S` keeps `bra.w
ymxr_mfol`. `ymxr_mtimes` stays for `ymxr_mfq`.
