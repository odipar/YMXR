# Fix 2: the buffered core aims as the plain player

The tree: /Users/rapido/git/YMXR-473-aim, the worktree of branch
buffered-aim-delay at f02d05e, edited and left uncommitted. The figures
of f02d05e come from $S/aimb, a copy of that worktree made before the
first edit, `diff -rq` equal to YMXR-473-r4 but r4's stray noname.o. $S
is the scratchpad, /private/tmp/claude-504/s/030295990810/scratchpad.

## 1. The rule

The plain player reads the effects' records again in each frame where a
record has FX_PENDING set (play.S, ymxr_cregs), and keeps FX_PENDING from
the arming to the effect's first row after the switch (deferred.S,
ymxr_pend and ymxr_take). The read writes $8F to ymxr_xnew, and
ymxr_cxon then clears bit 7 and returns: no effect is aimed in the frame,
and the four are tested again from the next frame without a read.

The buffered core keeps the same span in WS_XPEND, a byte of the ring's
header, bit e for effect e:

- ymxr_arm sets bit e at each arming, the first and one that replaces a
  pending start (deferred.S, `.live`).
- ymxr_pend clears it where a row drops the start.
- BCSOME, the head of each row that sets a column of effect e in a tune
  that copies from frame, clears it where FX_PENDING is 0, the model's
  switch has come or no start is armed, or $FE, a switch the model does
  not predict; a start the model has yet to switch ($80, $81, $82, $FF)
  keeps it. The row reads the record as the plain player's row does,
  which clears FX_PENDING where the tick has made the switch: with a
  start pending, each kind of row reaches ymxr_pend on the plain player,
  a start, a stop and a new count in effect.S, a recut in cut.S
  (ymxr_recut) and a remap in ymxr_remap, since an arming clears FX_LOK.
- ymxr_bcxon, in a frame that comes to its test (ymxr_xnew other than 0
  and bit 7 clear), writes $0F to ymxr_xnew and returns where WS_XPEND is
  other than 0: the state the plain player's read and ymxr_cxon leave.
- ymxr_minit clears it with the counts, by the `clr.l WS_NACT(a0)` it
  has.

Each edit is under `YMXR_DEFER&YMXR_MAP`: a tune that copies from frame
needs the core with the lookup (init.S), so the other 24 buffered cores
keep their bytes.

The frame of the arming reads the records again on both players, a row
that sets a column: CSOME and BCSOME set WS_CDIRTY. The frame of the
effect's first row after the switch does too. Between the two the plain
player reads the records in each frame for FX_PENDING, and the buffered
core returns from ymxr_bcxon for WS_XPEND, so the two aim the same
effect in the same frame.

## 2. The form

One byte, a bit an effect, at byte 54 of the ring's header (BF_XPEND),
one of its two spare bytes: the workspace keeps its size, YMXR_FIXED its
value ($1688 in YMXR_sndh-defer-map-buf), and init already clears it.

- A count needs each site to move it once for each effect: a replacing
  arming, a drop and a row after the switch would each read whether the
  effect is counted first. bset and bclr of a bit write it without that
  read, and the test in ymxr_bcxon is one `tst.b` either way.
- Four bytes, one a record, need four tests in ymxr_bcxon, or four
  adjacent bytes for one `tst.l`. The record has no spare byte at
  FX_PENDING (FX_MAP is 21, FX_HOOKW 22), so a record byte grows FX_SIZE
  and moves every offset past the records; the header has two spare
  bytes, not four.

The cycles of each site, from the 68000's tables:

| site | when | cycles |
|---|---|---|
| ymxr_bcxon, WS_XPEND 0 | a frame that comes to the test | 22 (`tst.b d16(a0)` and a `beq.s` that branches) |
| ymxr_bcxon, WS_XPEND set | the same | 48, and the test of an effect left out |
| BCSOME, FX_PENDING 0 | a row that sets a column of the effect | 42 |
| BCSOME, FX_PENDING $FE | the same | 52 |
| BCSOME, a start to switch | the same | 34 |
| ymxr_arm | an arming | 16 (`bset d6,d16(a0)`) |
| ymxr_pend | a drop | 16 (`bclr d4,d16(a0)`) |

## 3. What the strict check finds

The check of copy from frame is copy_differs of f02d05e, without
copy_later: test_ymxr.py is as at f02d05e.

### -ticked

`-ticked -map`, with and without `-defer`, on c4b, c4d, c4w and c4p:
each run 4 tunes, 0 left out, 81,500 ticks, 0 failing lines. At
f02d05e ($S/aimb) the same runs fail c4b, c4d and c4w at frame 7:

    frame 7: the frame values and the handlers of copy from frame
    ('00000000000000f8000000000000', [None, None, None, None]) against
    ('00000000000000f8000000000000', [(2, '08000000'), None, None, None])

The plain player reads the records again in frame 7 for Timer A's
FX_PENDING, and f02d05e aims Timer A there. c4p passes at f02d05e as
well: core2's test of the record in ymxr_bcxon covers it.

### -near

$W/v40/tunes/probe/aimdiff.py runs the rig with the check of the tree,
counts each call where it fails, and lets the run go on past it.
`-ticked -near102`, `-near506` and `-near2048`, `-map`, with and without
`-defer`, on the same four: 0 calls differ in each of the 6 runs, 0
failing lines; each run has 1,500 frames with a test, 1,500 tests whose
event is to come, and 1,500 ticks the calls performed. At f02d05e, c4d
under `-ticked -near2048 -map` differs in 1,000 calls a run (frames 8 to
11 of each loop of 12), and under `-ticked -map` in 1,250 (frames 7 to
11).

Of the four, c4d alone has a row of the switching effect in the frame
of the switch's test, an arming, which keeps the start pending on both
players. Four probes in $W/v40/tunes/probe/mkc.py have a row of another
kind there or in the frame after it, each with a deferred start of copy
from frame on Timer A at row 1 that switches 96 cycles past the play
call of frame 2:

| probe | Timer A's row | -ticked, fix 2 | -ticked, f02d05e | -near, fix 2 | -near, f02d05e |
|---|---|---|---|---|---|
| c4n | a new count at row 2 | 0 | 1,250 a run | ends at frame 2 | ends at frame 2 |
| c4u | a recut at row 2 | 0 | 1,250 a run | ends at frame 2 | ends at frame 2 |
| c4t | a new count at row 3 | 0 | 0 | 0 | 0 |
| c4v | a recut at row 3 | 0 | 0 | 0 | 0 |

The figures are calls whose handlers differ, each run of `-ticked -map`
and of `-ticked -near102 -map`; c4n and c4u under `-near2048`, and c4n
with `-defer` and under `-near506`, have the same figures. At f02d05e
the 1,250 calls are frames 7 to 11 of each loop of 12: f02d05e aims
Timer A from frame 7, and the plain player, whose row 2 comes before the
tick, keeps the start pending to Timer A's row 0 of the next loop, which
drops it. At row 3 the plain player settles the record (deferred.S,
ymxr_pend), and the plain player and both cores aim Timer A in the same
frames. $W/v40/tunes/probe/pendiag.py prints the plain machine's
FX_PENDING and each machine's aim frame by frame: in c4t both machines
aim Timer A from frame 7.

Under -near a row of the switching effect in the frame of the switch's
test ends the tune's run at that frame, a new count and a recut alike
(decision 28: the call makes the switch's writes at play), and an arming
there keeps the start pending. The rig therefore compares the aim under
-near in the frames where the plain machine's row of the effect comes
after its tick, and there fix 2 aims as the plain player. A call that
makes the switch up to G early while the plain player's row comes before
its tick is in a frame whose run the rig ends: the rig counts 0 calls
whose aim differs, and has no aim to compare in that frame. core3's
window allows c4n's 2,500 calls under -ticked, with and without -defer,
and its -near runs end at frame 2 as on the other trees.

## 4. The cost

### Bytes

The 32 buffered cores of YMXR_sndh.S assembled by rmac ($S/asm.sh), at
f02d05e and with fix 2: the 8 with YMXR_DEFER and YMXR_MAP grow by 84
bytes, the other 24 keep their bytes, and YMXR_FIXED keeps $1688.

| core | f02d05e | fix 2 |
|---|---|---|
| sndh-defer-map | 63,814 | 63,898 |
| sndh-defer-map-cb | 64,790 | 64,874 |
| sndh-abs-defer-map | 63,304 | 63,388 |
| sndh-abs-defer-map-cb | 67,862 | 67,946 |
| sndh-perf-defer-map | 72,412 | 72,496 |
| sndh-perf-defer-map-cb | 73,418 | 73,502 |
| sndh-perf-abs-defer-map | 72,156 | 72,240 |
| sndh-perf-abs-defer-map-cb | 73,674 | 73,758 |

The 84 bytes: BCSOME 16 a copy, four copies; ymxr_bcxon 12; ymxr_arm and
ymxr_pend 4 each. BINARIES.md 2.1 reads 16,688 bytes between
YMXR_sndh-defer-map-buf.bin and YMXR_sndh-defer-map.bin, 16,604 at
f02d05e.

### The advance

`-map -split -j3` ($S/split.sh) on the 56 tunes of core2's notes, the
kit, ym/test, z3, p9, p10, q1 to q12, c4d and c4 (1 left out), at
f02d05e ($S/logs/aimb-split.log) and with fix 2 (aima-split.log). F is
294 cycles on both. The mean of the advance on average is 2,424 cycles
at f02d05e and 2,422 with fix 2, and its most over the 56 is 11,394 and
11,478, both in sync-start-copies. Seven tunes differ, in cycles:

| tune | plain call on average | advance on average, f02d05e | fix 2 | advance at most, f02d05e | fix 2 |
|---|---|---|---|---|---|
| cuts | 3,362 | 3,848 | 3,851 | 5,656 | 5,656 |
| deferred | 1,314 | 1,666 | 1,667 | 4,480 | 4,480 |
| sync-copies | 6,533 | 5,981 | 5,980 | 8,856 | 8,898 |
| sync-start-copies | 7,300 | 6,696 | 6,716 | 11,394 | 11,478 |
| sync | 4,248 | 4,488 | 4,444 | 7,114 | 7,114 |
| c4d | 1,969 | 2,370 | 2,260 | 5,562 | 5,620 |
| c4 | 1,668 | 2,156 | 2,176 | 5,562 | 5,620 |

c4d's play call on average is 305 cycles with fix 2, 311 at f02d05e;
every other play call keeps its figures. c4d's advance on average falls
by 110 cycles: in the frames between the switch and Timer A's row 12,
f02d05e aims Timer A and appends the writes of the handler's immediates
(ymxr_bcput), and fix 2 leaves the aim to the frame the plain player
makes it in. The other differences are within 10 to 100 cycles.

The verdict is the same at f02d05e and with fix 2: 35 tunes within F +
25% of the plain call on average and F + 40% at most, 5 within the
tolerance past it, and 16 past the bound, the same 16 (c4, p9, p10, q1
to q12 and z3).

### The ticks

$W/v40/tunes/probe/tickcyc.py counts each tick's cycles on each machine
with DTX's cycle counter (CallCycles) in a `-ticked -map` run, the copy
check left out so the run of f02d05e goes past frame 7; a line a tune, of
the run with the advance once a frame. The runs with `-defer` have the
same figures.

| tune | ticks | plain player | f02d05e | fix 2 |
|---|---|---|---|---|
| c4b | 12,500 | 1,448,500 | 1,379,500 | 1,448,500 |
| c4d | 9,000 | 1,041,500 | 972,500 | 1,041,500 |
| c4w | 12,500 | 1,448,500 | 1,379,500 | 1,448,500 |

At f02d05e the buffered core runs the handler of copy from frame from
the frame it aims Timer A, before the plain player does, and its ticks
spend 69,000 cycles less than the plain player's on each tune. With fix
2 its ticks spend the plain player's cycles.

## 5. Checks

On YMXR-473-aim with fix 2, the strict check of f02d05e:

- The quick gate: 0 cells failing, 616 s. Static: 131 compared, 2
  differing as at each gate of this branch; bvar 0 failing; far 0 in 96
  cores, the nearest 32,106 (32,098 at f02d05e); padfar 0 in 32 of 32;
  disp8 0 of 160 out of range; the cut of the 32 buffered cores, 32 cut,
  0 failed.
- `mvn -q process-classes`: exit 0. `mvn -q test
  -Dtest='BinariesTest,LinkTest,ReachTest,BufferedDocTest'`: exit 0, 77
  tests, 0 failures (BinariesTest 51, BufferedDocTest 7, LinkTest 17,
  ReachTest 2), with BINARIES.md 2.1 at 16,688.
- `sh $W/r3/cutbuf.sh` after the build: 32 cut, 0 failed.
- `-ticked -map` and `-ticked -map -defer` on the fix set, z1 to z4, p1
  to p14, q1 to q12 and n1 to n6 ($S/ends.sh): each 56 tunes, 0 left
  out, 497,750 ticks, 0 failing lines.
- `-ticked -map` and `-ticked -map -defer` on the 35 a28 probes but u2
  and c4b, c4d, c4p and c4w, 39 tunes: 16 fail each run, all of them
  probes the rig agent added to $W/v40/tunes/a28 today (n8, n10, n11, s1
  to s8, s10 to s12, s14 and s15). The same runs at f02d05e ($S/aimb)
  fail the same 16 with the same lines, and c4b, c4d and c4w with them
  at frame 7, the aim (section 3). The 16 predate fix 2: they are the
  rig agent's to explain, as u2 is. s1's tick of frame 3 writes 10 to
  register 8 on the plain machine and 5 on the buffered one (u2's writes
  10 and 15); in n8's frame 2 the plain machine writes Timer A's data
  and control registers, 255 and 7, and the buffered machine leaves
  them as they are.
- The style check: 0 hits in buffer.S, deferred.S, equates.S and
  doc/BINARIES.md, as at f02d05e, and in these notes, tickcyc.py,
  aimdiff.py, pendiag.py and mkc.py.

## 6. The edits

In YMXR-473-aim, against f02d05e:

1. 68k/player/equates.S: BF_XPEND, 54, and WS_XPEND in the ring's
   header, the second of its two spare bytes; the header's comment.
2. 68k/player/buffer.S: BCSOME, its comment and the clear of the
   effect's bit (eight lines under `YMXR_DEFER&YMXR_MAP`); ymxr_bcxon,
   its comment and the test of WS_XPEND (seven lines); the comment of
   ymxr_minit and of its `clr.l WS_NACT(a0)`.
3. 68k/player/deferred.S: ymxr_arm sets the effect's bit at `.live`;
   ymxr_pend clears it at a drop, and its comment.
4. doc/BINARIES.md 2.1: 16,688 bytes, 16,604 at f02d05e.
5. go/binaries/data: the .bin and .pieces of the 8 buffered cores with
   YMXR_DEFER and YMXR_MAP, as `mvn -q process-classes` wrote them.

test_ymxr.py is as at f02d05e: the strict copy check, without core3.

The tools, outside the tree, in $W/v40/tunes/probe: tickcyc.py (the
ticks' cycles), aimdiff.py (the calls whose handlers of copy from frame
differ, the run going on past them), pendiag.py (Timer A's pending start
and each machine's aim frame by frame), and c4n, c4t, c4u and c4v in
mkc.py, written to $W/v40/tunes/core2.

$W/v40/aim.patch is `diff -ruN --exclude=target --exclude=.git
--exclude=dist --exclude=__pycache__ --exclude=noname.o` of YMXR-473-r4
at f02d05e against YMXR-473-aim: noname.o, an untracked file of r4 that
the worktree does not have, is left out. It has 32,363 lines: 187 of
them the three player sources and BINARIES.md, the rest the 8 .pieces
files as text; the 8 .bin files show as `Binary files ... differ`, and
`mvn -q process-classes` writes them. `patch -p1 --dry-run` applies it
to $S/aimb, the copy at f02d05e.

## 7. Fix 1 or fix 2

Both fixes leave every write as f02d05e makes it: c4b, c4d and c4w
write as the plain player at f02d05e, and the difference is the state
of the handler.

| | fix 1 (core3) | fix 2 |
|---|---|---|
| the core | as at f02d05e | WS_XPEND, 84 bytes on the 8 cores with YMXR_DEFER and YMXR_MAP |
| the workspace | as at f02d05e | as at f02d05e: a spare byte of the ring's header |
| the advance | as at f02d05e | mean 2,422 against 2,424, most 11,478 against 11,394; the same verdict |
| the ticks of c4b and c4w | 1,379,500 cycles, 69,000 under the plain player | 1,448,500, the plain player's |
| the copy check | allows an aim in the window of section 6, and checks it against ymxr_cxon's | strict: each call's handler is the plain player's |
| what the check allows | 7,500 calls on the probes, 2,500 on c4n | 0 calls |

I recommend fix 2. The strict check compares the whole state of copy
from frame at each call, and a fault in the aim, c4p's or another, fails
at its frame with one rule and no window to keep in step with
FX_PENDING's span in the player. The price is 84 bytes on 8 of the 32
cores, an advance that keeps its verdict, and ticks that spend the plain
player's cycles: the 69,000 cycles a run that f02d05e saves come from
aiming copy from frame before the plain player does, in the frames
between a switch and the effect's next row. Under -near both fixes
compare the same frames: a row of the switching effect in the frame of
the switch's test ends the run, so neither needs an allowance there.

Fix 1 is the choice where the ticks' cycles of copy from frame count
for more than the check's strength: it keeps the saving and the bytes,
and its window checks the aimed handler against ymxr_cxon's.
