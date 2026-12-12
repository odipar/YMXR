# Fix 0 at 4e601f9

## What was wrong

ymxr_bxsel turns the first recut of a start the model has not read into
the start's list (XN_LIST plus the entry), on the condition that the
timer counts at the recut's play call. ymxr_bres then began the list
with J, the ticks to the halt, at -1, so the first entry was always
left in. A start that halts before the first recut's play call, as in
p7 (a start under cut (0, 3) at 100 Hz, recut in frame 1), resolves to
the recut's cut, select 6 and a halt two frames late, where the plain
frame finds the timer stopped and leaves the recut out.

The fix sets J for a start's list to the start's halt, R as ymxr_mone
reads it: L - F + 1 under the start's cut FX_XR, and under cut 0 the
source's R (of a counted kind; BXROOM keeps a start of a shape below 4
out of a list). FX_CRUN becomes FX_XR first, so a list whose entries
are all past the halt leaves the start's cut running, as the plain
player leaves it. A following's list keeps J at -1: its first entry is
on a counting timer (ymxr_bfol).

## What the chip plays

In p7 at 4e601f9 the wrong select changes only the model. relfix/chk
is base with both model checks of the rig reporting and going on:
every frame and every tick of p7's 3,000 frames, in both advance
patterns, play as the plain player, and the reports are the model's
select 6 against a stopped timer in the frame of each pass's resolve
and the frame after it, with the halt in frame 4 for J 16, against 4
ticks and frame 1 (relfix/logs/chk-p7.log). The recut's writer reads
the timer at play and skips its writes on the stopped timer. Whether
a later read of the wrong select changes a write in another tune,
through a writer that does not read the timer at play, is open: the
probes do not show one.

## Checks

- p1 to p7, deferred, cuts and claims, -map -ticked: each frame, each
  tick and 300 values play as the plain player, 2,500 selects of a
  resolve against the timers (logs/fix-pcrel.log). p1 to p7 -abs the
  same (logs/fix-abs.log). p1, p2, p3, p5, p6 and p7 keep the warning
  of 250 reads of a select of another state than the timer's, from
  ymxr_bxsel's read of the record before the join, as at 4e601f9.
- Unpatched, p7 fails in frame 2: the select 6 of a resolve of recuts,
  and the timer's 0 (logs/base-p7-ticked.log).
- cores473: 131 compared, 0 differing. bvar: every variant assembles.
  reachall: far 0 everywhere.
- padall: padfar 0 in all 32 cores; the nearest call is 32,126 bytes
  (buf-defer-map-perf-cb, bsr.w ymxr_xrows in ymxr_bres), up from
  32,076, against the limit of 32,255.
- Style check of buffer.S: 0 hits.
