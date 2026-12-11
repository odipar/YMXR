# Pass 2c-3: the refollow (#473, rule 2 of stage 2c)

Worktree ~/git/YMXR-473, uncommitted on the code of a585798. Scratch s2c3.

## The core (buffer.S, equates.S)
- ymxr_brecut calls ymxr_bfol before a class moves the running cut. Where
  following follows the source (FX_MARK 1 or 3, FX_FROM its row 0), it
  writes J0 into FX_FROM, P0 into FX_FSTOP and $80 into FX_MARK, and adds 4
  to WS_LEFT's high byte. Cut 0 to cut 0 and the kept handlers (square,
  one row) leave the following as it is.
- The next pass refollows (ymxr_mscan, .re): s + 1 = FX_FHALT - q0 (FX_RQ
  cache); k = ceil((n - 1 - s) L / T) - 1; p = P0 + k; J = k + L' - p + 1,
  or k + L' - F' + 1 where p is outside F' to L' (0 to R - 1 under cut 0);
  the halt s + 1 + q(J); FX_FSTOP -J, FX_MARK 3. No new field.
- ymxr_mrows' cache requires FX_FSTOP 0 or more; rule 1 now writes -1.
  Before, rule 1 left a stale FX_FSTOP for a later cut-0 start of the same
  source under WS_EARLY. The FX_T test is gone (init zeroes FX_FROM).
- Size against a585798: +328 bytes on the 17 lookup variants, -4 on the
  other 17. A recut whose row also writes a select or a count is still left
  to pass 3b.

## -split's F (split_tune)
With no tick fired, the plain core runs a timer on past following's halt,
and its frame code writes the handler (x1 frame 6: a 1120, b 186, p 1832,
F -526) while the buffered slot is empty. F's frames now also require the
plain call to leave the MFP, the vectors and the core as they are: F 398.

## The rig
- TickModel.refollow mirrors ymxr_bfol; follow checks the next head (mark
  3, FX_FHALT, FX_FROM, FX_FSTOP -J, or mark 0 and select 0).
- cut_cases has x1 and x2 (12 rows, x2 warned), so the counts change:
  performance.md (nine to eleven; costliest calls 2600 / 1970 each),
  LINKER.md and RigCallsTest.java (13 to 15; the Java test not run, mvn).
- -cycles -map: the cut section matches. One stale sentence is left, the
  dense columns of ym/test (reads 0, 40, 0, 92; rig 10, 50, 10, 70); this
  pass leaves that code as it was; not checked at a585798.

## Checks (final code)
- cores473 compared 131, differing or failing 0; 34 variants assemble;
  tail delta 4, bad 0. Style: 68k 0, rig 34, docs 0.
- Cut tunes -ticked and -advance, PCREL and -abs: ccost's lines; x1 and x2
  now pass; 05 fails at frame 13 as before. -advance checks 150 refollows.
- Stage 2d's runs and pass 3f's 28 spots: ccost's lines.
- Spot fixtures y1 to y6 (s2c3/tunes3, not in the rig): 360 refollows pass,
  -ticked PCREL and -abs, also -length49100.24 and -abs -length41369.6.
- -split against ccost's final: four-timers, V9, gap equal (within 2); V1
  to V8, V9 and square-sync (-map) equal; without -map the rig leaves V1 to
  V8 out. Cut tunes 01 to 15 within, 0 to 21 below ccost's.

## Past the bound: x1 on average
| tune | PCREL avg / most | -abs | ccost PCREL |
|---|---|---|---|
| x1 | -232 / 192 | -245 / 182 | 240 / 668 |
| x2 | 42 / 195 | 32 / 185 | 163 / 668 |

ccost's x1 margin came from the wrong halt: its recut at frame 6 ran on a
stopped timer (over -526). A 12-frame loop now runs two recuts on a running
timer, each ymxr_bfol about 390 cycles and a pass about 2,070 (ymxr_mscan
930, ymxr_mlim 520, ymxr_mfq 340, ymxr_mtimes 120, ymxr_xrows 100). The
bound allows about 1,000 a refollow. A refollow at the recut, with no pass,
one divu for k and J T / L in line, counts to about 1,400: not done.

## Process
An edit to buffer.S (ymxr_xrows) landed while a batch ran: stopped, and
every final check rerun on the final code. bin/run's rebuild left eight
ymxr68k folders in /var/folders: deleted. s2c3/tmp emptied.
