# The tick model's cases over every tune (odipar/YMXR#473, stage 3)

`buffered-473-wip` (4089b32) in `tree/`; `tools/classify.py` applies ymxr_mscan's rule to the
rows, `tools/exact.py` runs the plain core under the rig's `Timers`. Results: `static/`, `dyn/`
(corpus), `dyn3/` (the rest). Every file is one subtune.

## 1. The corpus

| set | where | files | kind |
|---|---|---|---|
| ym/test | tree | 9 + 2 | real excerpts (capture.ym a YM3 dump); 2 built fixtures |
| ym/rhyme | tree | 2 | real RhYMe songs; ~/git/YMXR's Dopaminehufter (YMXS 7) has the same rows and case |
| -corpus pool | ~/git/jatari/data/ym_format, top level (YM_CORPUS) | 544 | real YM dumps; `-corpus N` reads every Nth, 40 by default |
| kit, square-sync | doc/conformance/tunes, ym/square-sync | 29 + 1 | fixtures; wrong-version is rejected; 9 kit tunes convert ym/test files |
| lookup fixtures | `mapped_tunes()` | 33 | fixtures |
| stage-3 variants | scratchpad s3b, s3d, s3-design | 21 | design-pass fixtures, outside the project |

Left out: conformance-binaries (multi files and builds of kit tunes), 3,949 .ym files in
subfolders of ym_format (the rig reads the top level), ~/git/YMXR/low*.sndh, `-generated`.

## 2. Tunes per case, from the rows

| set | N | F | T |
|---|---|---|---|
| real: corpus pool (544) | 475 | 46 | 23 |
| real: ym/test (9), ym/rhyme (2) | 8 | 2 | 1 |
| real, total (555) | 483 | 48 | 24 |
| fixtures: kit (28) | 13 | 10 | 5 |
| fixtures: lookup (33) | 29 | 2 | 2 |
| fixtures: built and square-sync (3) | 2 | 1 | 0 |
| stage-3 variants (21) | 2 | 6 | 13 |

Every real F and T tune but Dopaminehufter runs Timer D alone (effects $02): digidrums. The 23
T tunes start a drum 3,339 times with bit 6 at 0, against 13,525 starts with bits 7, 6 and 5.
Dopaminehufter is T by 59 count rows and 4 control rows without a start, and 6 starts with bits
6 and 5 at 0. No real tune syncs, cuts, copies from frame or defers a start; Dopaminehufter maps
a value. The 5 kit T tunes defer a start, so ymxr_mscan leaves them as before.

## 3. What a frame of the plain core reads

Whether a timer counts: the lookup's reset and remap (`_rmk`, `_remap`), the recut (`_xunset`),
a sync's busy voices and a sync at a start (`SBUSY`, `ymxr_ssel`), copy from frame
(`ymxr_cread`, `ymxr_cregs`, `ymxr_cxon`), the arming of a deferred start. A vector: the same
paths. A place: a start with bit 5 at 0 (`_same`, `ymxr_runrow`). The stop and select of C and
D (`_stop`, `_rstop`, `_sel`) read the other timer's bits. The play call reads the last two at
play. A subtune without bits 4 to 7 of its effects byte and without a sync has no frame-time
reader of the model: 71 of the 72 real F and T tunes.

## 4. The exact test

At every frame-time read: (a) the plain answer; (b) pass 3a's: a source that plays once, started
with bits 7, 6 and 5, halts n x T after its play call (n the ticks to its first marker row),
every other timer reads as the last select its rows wrote, a frame's writes count before it;
(c) a != b; (d) MFP cycles from the read's play call to the nearest halt of that timer. Drift:
1% of the frame length times the frames since the timer's last restart, plus G (100, 506 with a
sync). Hard: a read of whether a timer counts, or of a vector, with (c). Whole passes; the
corpus pool capped at 3,000 frames (22 of 69 whole).

| real tunes | static | frames | halts | counts reads | after a halt | (c) | smallest d | drift + G there |
|---|---|---|---|---|---|---|---|---|
| corpus pool, 46 | F | 130,496 | 8,095 | 0 | 0 | 0 | - | - |
| corpus pool, 23 | T | 69,000 | 4,188 | 0 | 0 | 0 | - | - |
| Turrican 4-3, Turrican 2 (ym/test) | F | 3,866 | 234 | 0 | 0 | 0 | - | - |
| Dopaminehufter | T | 9,955 | 238 | 1,926 | 238 | 0 | 18,668 | 6,490 |

Dopaminehufter: `_rmk` 1,923, `_remap` 3; 2,578 reads of the running handler's vector (a
square's start 1,369, a start that keeps its place 1,209), none moved by a tick; 1,209 places,
read at play. Every read in real music of whether a timer counts or of a vector is further from
its tick than the drift.

| static class | tunes | hard by the test | not hard |
|---|---|---|---|
| real T | 24 | 0 | 24 |
| real F | 48 | 0 | 48 |
| project fixtures T | 7 | 7 | 0 |
| project fixtures F | 13 | 0 | 13 (sync-starts, 2 lookup, kit mapped among them) |
| stage-3 variants T | 13 | 5 | 8 (gap and its 4 rates, V3, V7, v9) |
| stage-3 variants F | 6 | 0 | 6 |

| hard tune | counts reads | (c) | after a halt | smallest d | drift + G | reads within the drift |
|---|---|---|---|---|---|---|
| kit cuts (defers) | 27 | 4 | 8 | 1,296 | 1,083 | 8 vector reads |
| kit deferred | 16 | 2 | 2 | 97,544 | 1,575 | 0 |
| kit sync | 102 | 8 | 20 | 14,784 | 4,438 | 0 |
| kit sync-copies | 116 | 8 | 14 | 4,328 | 5,913 | 6 counts, 10 vector |
| kit sync-start-copies | 296 | 10 | 26 | 5,440 | 2,964 | 10 vector |
| lookup: a remap and a retune on a stopped timer | 9 | 2 | 8 | 289,912 | 3,049 | 0 |
| lookup: starts through a new mapping, placeReset clear | 3 | 2 | 2 | 224,824 | 5,998 | 0 |
| V2, V4, V5, V6, V8 | 15 to 18 | 2 each | 14 each | 14,152 to 44,152 | 592 | 0 |

## 5. Cost per case now (68000 cycles a frame, -abs, s3d/logs/p3-abs9.log)

| case | model, average | model, most | margin to decision 2's bound |
|---|---|---|---|
| N | 28: `addq.l` and `bpl.s` (F 370 at stage 1, 398 from pass 3b) | 28 | inside F |
| F, pass 3a (four-timers, preempt, Turrican 4-3, counted, sync-starts) | 52 to 111 | 1,332 to 1,752 | average 147 to 912, most 3 to 826 |
| T, tracked at the advance (gap, V2, V3, 2 lookup, Dopaminehufter) | 150 to 476 | 1,266 to 3,342 | average -335 to 56, most -2,222 to -170 |

Dopaminehufter tracked: 444 average, 3,342 most, margins -82 and -1,145. Decision 14's columns
are not measured; the report (3c) is estimated at 700 cycles in the rig and 1,200 on an ST, every
fourth frame.

## 6. What a refusal would lose

| the tools refuse the buffered core for | real tunes | of the corpus pool | project fixtures | variants |
|---|---|---|---|---|
| T | 24 | 23 (4.2%) | 7 | 13 |
| F and T | 72 | 69 (12.7%) | 20 | 19 |
| hard by the exact test | 0 | 0 | 7 | 5 |
| F and T with a reader (bits 4 to 7 or a sync) | 1 (Dopaminehufter) | 0 | 11 | 9 |

None of the 72 real tunes a refusal of F and T would lose is hard: pass 3a's model answers every
read of every real tune. The rig's count check on tracked rows would then leave those rows out.
