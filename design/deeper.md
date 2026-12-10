# Deeper - DDrums within the average bound (odipar/YMXR#473)

da5fbce in `base/`, the change in `tree/` (`deeper.diff`), both with the
rig's `-length` global renamed `HOST_LENGTH`. Cycles: `tools/prof7.py`
(each instruction, by frame) and `tools/prof3.py` (margins), -abs, the
whole tune (9,984 frames), the advance every frame, F = 398.

## Where the overhead goes (da5fbce)

The two calls cost 982 cycles a frame over the plain call, against 950
allowed. A frame without a start or a pass costs 464 over it (2,984
frames), one start 955 (3,665), two 1,459 (2,220), three 1,876 (199); a
pass of following adds about 780 (916 frames). Over every frame:

| part | cycles a frame |
|---|---|
| the fixed code of the two calls, less the plain call's | 316 |
| the register block, written at play | 123 |
| the slot's code: calls, MFP writes, `jmp (a5)` | 58 |
| `ymxr_esquare`, `ymxr_erow` | 168, 106 |
| `ymxr_ps`, `ymxr_ps0`, `ymxr_prow` | 151, 11, 61 |
| other emitters and writers | 45 |
| the effects' paths and the columns, less the plain call's | -128 |
| following's pass | 69 |

Of 9,060 starts, 8,049 are squares; 7,373 start after a square of the
effect in a row with bit 5 at 0: `ymxr_ps` with `ymxr_erow`'s values (the
running handler out of `ymxr_bshapes`, R = 2), the half read at play
through `ymxr_prow`. Such a start costs about 760 cycles over the two
calls (the effect's path 102, `ymxr_esquare` 208, `ymxr_erow` 144, the
call 18, `ymxr_ps` 204, `ymxr_prow` 82), the plain call's square 283.

## Ideas

1. Done: a writer for a square after a square (`ymxr_psh`). The start
   writes the running square (`ymxr_at_square`), so the writer tests bit
   7 of its immediate in the window after `ymxr_ps0`'s values: the
   advance saves 180 a start (`ymxr_erow`, its call), play 98
   (`ymxr_prow`, its call, the parity test), 205 a frame here. The slot's
   start is 14 bytes in place of 22; cores +50 bytes, +62 with the lookup
   (`ymxr_elsquare` too). A square after another shape costs 8 more (12
   with the lookup); every other path keeps its cycles.
2. A start that ends the following of a source that plays once: 220
   passes find only a source another start replaced, 404 cycles each, 9
   a frame. Skipping them needs a test at the 1,687 other starts (about
   3 a frame) and a new next event, the pass's loop, in the model's
   block. Not done.
3. Not done, smaller: a square writer for each effect, the handler and
   the vector as constants (about 19 a frame, +120 bytes). The register
   block (38 a frame and 20 a register over the plain writes) has the
   layout of decision 6, and the fixed code is part of F, which `-split`
   measures on the same core.

## Checks

`cores473.sh`: compared 131, differing or failing 0. `bvar2b.sh`: the 34
variants assemble. `-ticked`, output equal before and after: V1 to V8
(`-map`) and V9, gap and counted, 120 frames, four-timers 40, PCREL and
-abs; claims, preempt and synergy with and without `-map`, and squares
through a mapping (`-map`, pass 3's fixture), 400 frames, PCREL and -abs,
which start 147 squares through `ymxr_psh` from `ymxr_esquare` and 17
from `ymxr_elsquare`; A New Sound, En Route (both) and I need rest, 3,000
frames; Dopaminehufter, `-map -abs`, 3,000; Deeper - DDrums, every row,
-abs and PCREL. PCREL leaves En Route out (the plain core's init returns
-1), and `schedule_run` ends in a `ValueError` on the reason, before and
after.

## Margins (average, most)

| tune, frames | da5fbce | change |
|---|---|---|
| A New Sound, 4,096 | 277, 1,010 | 310, 1,010 |
| Deeper - DDrums, 9,984 | **-31**, 479 | 174, 1,035 |
| Deeper - DDrums, PCREL | **-29**, 526 | 176, 1,082 |
| En Route - Flashback, 11,136 | 228, 919 | 312, 1,375 |
| En Route - The players, 11,136 | 142, 592 | 227, 870 |
| I need rest, 10,752 | 157, 890 | 291, 1,446 |
| Dopaminehufter, 9,954, lookup | 136, 835 | 183, 835 |

The fixtures start no square after a square and are equal before and
after: four-timers (40 frames) 420, 3; counted 279, 214; gap 115, 226; V9
400, 3; V3 **-93**, 852; V7 **-108**, 852 (120 frames), past on average
by following's pass, 264 a frame. The patch changes the square writer and
its two emitters in `buffer.S` and the rig's `-length` global, apart from
tracking, the model's block, the schedule column and `ymxr_bsch`.
