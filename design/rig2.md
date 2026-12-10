# rig2: the end of a tune that plays once, and a Timer C host (#473)

`rig2.diff` (46309af) edits `68k/test/emu/test_ymxr.py` alone, style hits
34 as before. Logs in `logs/`; `tools/rigwhole.py` lifts the 3000-frame cap.

## 1. The end

The advance writes the frame of the end (R) without the model's pass
(play.S, `ymxr_bend`): `before(R)` and a tracked `check(R - 1)` read
`heads[R]`, and a followed start in row R - 1 waits for it in `follow`.
Now `before` and `tracked` stop at the last head (asserting the end) and
a start in the last row is loose. `-ticked` plays on to the frame cap:
each frame past the end reports -1 on both and leaves every register as
it is, the ticks fire on, and the summary counts those frames.

Each run passes, -abs -ticked, 100 frames past the end: A New Sound
(4196 frames, 37 s), En Route - Flashback (11236, 125 s), I need rest
(10852, 123 s), Imperium with -hostc (17788, 163 s); plays-once.ymxr, the
kit's one tune that plays once (no effect), 3000 frames, -abs and
PC-relative. The songs' ticks (225980, 711500, 730142) equal those of
runs of R frames: every timer has stopped at the end.

## 2. -hostc[l][200]

With `-ticked` and `-split`, not with `-length`. `HostC` copies `timer_c`
(YMXR_prg.S): each tick the word accumulator adds the rate, and while it
is at least `ticks` subtracts `ticks` and plays. `stub_timer` is
Prg.timer (BINARIES.md 4.10). The header's L is 0, or L0 with `l`; `200`
arms the OS clock ($5, 192) at every rate, a host other than the stub.

- The stub runs 200 Hz only where no multiple of the rate up to 400 is an
  MFP count (70, 88 Hz). At 60 Hz it arms 240 Hz ($5, 160), a call every
  fourth tick, exactly L0 apart; uneven calls at 60 Hz need `-hostc200`.
- Both header modes give the same L (70 Hz: 2,300,875,337/65,536): the
  player computes L0 as the rig does. `-split` of Imperium reads the same
  cycles with `-hostc`, `-hostcl` and neither.
- A timer's ticks are the model's moved by the call of its last start
  less s x L. A wrong answer, listed with the model's halt from f x L and
  the timer's from the call, fails the tune.

| 3000 frames, -abs | clock | calls apart | from f x L | wrong | nearest halt, timer / model |
|---|---|---|---|---|---|
| rate60-four-timers -hostc(l) | 240 Hz | 4 x 10240 | 0 | 0 | 1920 / 1920 |
| rate60-four-timers -hostc200 | 200 Hz | 3 or 4 x 12288 | -8192 to 0 | 0 | 6016 / 1920 |
| rate60-gap -hostc(l) | 240 Hz | 4 x 10240 | 0 | 0 | 280 / 280 |
| rate60-gap -hostc200 | 200 Hz | 3 or 4 x 12288 | -8192 to 0 | 0 | 4376 / 280 |
| rate70-four-timers, each mode | 200 Hz | 2 or 3 x 12288 | -1755.4 to 8777.1 | 0 | 4576 / 9782.9 |
| rate70-gap, each mode | 200 Hz | 2 or 3 x 12288 | -1755.4 to 8777.1 | 0 | 2336 / 5000 |
| Imperium, whole, -hostc | 200 Hz | 2 or 3 x 12288 | -8936.7 to 2234.3 | 0 | no halt |

Following's answers stay right in every run above, the gap tune's
tracked effects included; PC-relative 70 Hz runs match. Imperium follows
no start (no halt), so it tests no answer. The stub clears the
accumulator at each start. At 70 Hz the loops (24, 90 rows) rotate every
start through the 7-frame pattern; starting the accumulator at 30, 60 or
130 reads 0 too. At 60 Hz with 200 Hz each start meets one phase of 3:
with the accumulator at 40 (`tools/phase.py`, a host that does not clear
it) rate60-four-timers fails at frames 7, 97, 187 and on, effect 1, the
model's halt -1920.0 cycles from f x L, the timer's +6272.0 from the
call (the frame code does not read that select). A 48 Hz clock at 70 Hz
(`tools/coarse.py`, two calls on one tick): 5 wrong in 600 frames.

Fixed besides: the `-length` global `LENGTH = None` replaced version 15's
`LENGTH = 15`, so `tune_file` read a version-15 source index at 16, not 24
(sync-even.ymxr). The global is now `HOST_LENGTH`.

## Porting onto da5fbce

The -hostc code is one new block before `ticked_runs`: `stub_timer`,
`HostC`, `HostModel(TickModel)` and `host_report` (hunk 12). Hunks in
TickModel: 4, `self.shift` in `__init__`; 5, `rows`, a start in the last
row is loose (end); 6 and 7, `play_at` and `before`, the skip past the
last head (end) and the `kept` hook (-hostc); 8 to 10, `check`, frames
from `play_at` and ticks moved by `shift` (-hostc), and the tracked branch
through `tracked` (end); 11, `tracked`, tracking alone, drops with it.
Elsewhere: 13 to 18 `ticked_runs`, 1, 2, 3, 19, 20 usage, globals,
`host_length`, `-split`'s docstring and `main`.
