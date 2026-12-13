# a1 and a2: the model follows a start below $E0 on a stopped timer

The tree: /Users/rapido/git/YMXR-473-stale, the worktree of branch
buffered-stale-select at f02d05e, edited and left uncommitted. The figures
of f02d05e come from that tree before the first edit, from
$S/stale/f02 (`git archive f02d05e`), and from the aim agent's runs of
f02d05e ($S/logs/aimb-split.log, $S/aimb-asm). $S is the scratchpad,
/private/tmp/claude-504/s/030295990810/scratchpad. The probes are in
$W/v40/tunes/a28, written by mka.py there.

## 1. The rules

**a1.** Before its first start a timer is stopped at place 0. Init
(ymxr_minit) writes each record's FX_MARK MARK_STOP and FX_FROM the
parked first row that init.S writes into FX_FIRST; FX_FHALT, the place,
and FX_FPH, the count, are 0 from init.S's clear. The gap (ETAKES,
ymxr_mtakes) then follows a first start below $E0: ymxr_mat finds
FX_FIRST equal to FX_FROM and MARK_STOP, and the next pass follows the
timer from the start (ymxr_mnew), as it follows a start of the gap after
a halt. Another source's start on a stopped timer is the gap already: at
the row FX_FIRST is the running source, and ymxr_mnew follows a new
source where FX_ROWF has bit 3. Two tests in ymxr_mnew keep the model
off a timer it cannot follow:

- before the first start, FX_FIRST the parked row, a row that starts the
  timer ends the following, and a row that leaves it stopped keeps
  MARK_STOP at its place; ymxr_mlast is not called on the parked row;
- a select without the timer's reset on a stopped timer whose count no
  row has written, FX_FPH 0, ends the following.

A start through a transformation (ymxr_elkind) cleared FX_MARK at every
start below $E0; it now keeps MARK_ROW, as EMARK does, so the gap
follows a start through a transformation too.

**a2.** ymxr_mtakes followed a start where the source's loop cell is 0.
A source of two or three columns, or a counted one, has a tag of -3 to
-7 in the cell's place and its loop cell in WS_WIDE (init.S); the gap
now reads that cell where the tag is -3 or less.

## 2. a1 alone

Edits, all in YMXR-473-stale:

- buffer.S: ymxr_minit writes MARK_STOP and FX_FROM into each record
  (six lines and four of comment, after `clr.l WS_NACT(a0)`); ymxr_mnew
  has the two tests above and five lines of comment; ymxr_elkind keeps
  MARK_ROW at a start below $E0.
- equates.S: one sentence in the comment of the model's fields.
- ticked.go and Ticked.java: the record starts at markStop; fresh, the
  two tests; gapStart, a2's condition (one to three columns, counted or
  not), in the tools from the start.
- test_ymxr.py, TickModel: each timer starts at rest at place 0, and
  follow_rows reads a stopped timer's count only where FX_FPH is not 0.
- BINARIES.md 2.1: the two figures of the buffered core.

**The probes**, `-ticked -map` with and without `-defer` (s, u and k
probes) and `-ticked` with and without `-defer` (n probes). The two runs
of each pair fail the same probes:

| run | f02d05e fails | a1 fails |
|---|---|---|
| s1 to s15, u1, u2 | s1 to s8, s10, s11, s12, s14, s15, u2 | s10, s11, s12, s14 |
| k2 to k8 | k2, k3, k6, k7, k8 | k8 |
| n8, n10, n11 | n8, n10, n11 | n10, n11 |

s10, s11, s14, k8, n10 and n11 start a counted source or one of two
columns: a2. s13 passes with 250 reads of another state before and
after, the `.head` rule left out of this branch; u1 passes with 250 such
reads at f02d05e and with none with a1. k9 passes with a1 (one run,
`-ticked -map`).

**The 56 tunes**, `-ticked -map` with and without `-defer`: 56 tunes, 0
left out, each as the plain player; the model's counts are those of
f02d05e (22,750 starts of a source that plays once, 5,000 starts of the
gap, 0 starts and rows the model does not follow).

**The risk points:**

1. The count of a timer before its first start, for a start that keeps
   the count (version 13 on): k1 is not built; the converter rejects it,
   `a start of no count, and this timer keeps none`. A first start sets
   the count column (SPEC.md 4(a)). k2, a count alone and then a first
   start that keeps it, passes. The core's test of FX_FPH 0 covers a
   file that breaks that rule.
2. A start under a cut whose kept place is outside the cut: k3 (a first
   start under the cut (5,9) at place 0) fails at f02d05e and passes
   with a1; k4 and k5 (a start under (5,9) and (1,9) after a halt at row
   2 of (0,2)) pass before and after.
3. A row of pass 3b before a first start: a row before the first start
   leaves both rate columns unset (SPEC.md 4(c)), so k6 and k9's select
   is not written and those probes test a first start after a row of no
   rate. k7, a stop before the first start, fails at f02d05e and passes
   with a1. The core's test of the parked FX_FIRST covers a file that
   breaks that rule.

**Cost.** The 16 cores without the lookup grow by 52 bytes (the loop of
ymxr_minit 24, the test of the parked row 22, the test of the count 6),
the 16 with the lookup by 60 (ymxr_elkind 8). YMXR_FIXED is as it was;
the 32 cores assemble. BINARIES.md 2.1: 5,012 is 5,064 and 16,604 is
16,664.

`-map -split -j3` on the 56 tunes, F 294 cycles: the mean of the
advance on average is 2,424 cycles at f02d05e and 2,436 with a1; the
most is 11,394 (sync-start-copies) in both. 31 tunes move, by 1 to 64
cycles on average and 0 to 726 at most. The verdict at f02d05e is 35
within, 5 within the tolerance and 16 past the bound; with a1 it is 34,
6 and 16. claims moves from within to within the tolerance: its most is
3,806 cycles at f02d05e and 4,532 with a1, 94 past F + 40% against a
tolerance of 180. c4 is 100 past F + 25% on average with a1 against 75,
within the tolerance of 100. The 16 past the bound are those of
f02d05e: c4, p9, p10, q1 to q12 and z3.
