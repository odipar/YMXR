# The recut at play: a study for odipar/YMXR#473

Snapshot 0243bd7 in `rplay`; `rplay-tools/prof.sh` (rprof), 300 frames, `-map`, PCREL and `-abs`.
Logs (`rplay-tmp`): `prof3.log` today; `prof-hack.log`, `ymxr_bfol`'s call made a clear of FX_MARK.

## 1. The readers

| the read | routine | the answer sets |
|---|---|---|
| whether the timer counts | effect.S `_xunset`, the recut, with `_rmk`'s byte | later frames: FX_CRUN |
| whether the timer counts | the same, a class that moves the source (`.fone`, `.fwide`, `.general`) | later frames: FX_SHAPE, FX_ROWS, FX_LOK, FX_BLOOK, the vector |
| whether the timer counts | the same, through `ymxr_bfol` | later frames: FX_MARK, FX_FROM, FX_FSTOP, the refollow's pass |
| whether the timer counts | effect.S `_remap`, with `_rmk`'s byte | later frames: FX_RUN, FX_USE, the page byte and its fill, FX_LOK, FX_BLOOK, FX_SHAPE |
| whether the timer counts | sync.S SBUSY | the frame alone: the voices of its sync |
| whether the timer counts | sync.S `ymxr_ssel` | the frame alone: a sync at a start, or the select alone |
| whether the timer counts | play.S `ymxr_cread` | the frame alone: each frame value to the chip or to an immediate |
| whether the timer counts | the same, `ymxr_cmask` | later frames up to a row that marks the frame, as the plain player's mask |
| whether the timer counts | buffer.S `ymxr_bcxon` | later frames: `ymxr_xon`, `ymxr_xback`, the immediates of `ymxr_bcput` |
| whether the timer counts | deferred.S `ymxr_arm` (stage 4) | later frames: the record armed (FX_PENDING, the mirror, the hook) or started |
| the running cut | buffer.S `ymxr_brecut` | the frame alone: the recut is left out where it and the kept cut are 0 |
| the running cut | buffer.S `ymxr_bxreset`, sync.S `ymxr_syncxreset` | the frame alone: rows F and L of a place's reset |
| the running cut | an arming under a cut (stage 4) | later frames: FX_APLACE, L + 1 modulo R' |
| following's halt | buffer.S `ymxr_mscan` | later frames: FX_SELECT 0 from frame FX_FHALT on, read by every reader above |

FX_CUT, the kept cut, is the rows' alone. FX_MARK, FX_FSTOP, FX_FROM and FX_FHALT are following's
record (`ymxr_mfol`, `ymxr_mone`, `ymxr_mrows`, `ymxr_bfol`, `ymxr_mscan`; they read FX_CRUN for
the halt's row). deferred.S's other moves of FX_SELECT write the armed start's select.

A recut whose read needs a refollow is one of a source under a cut: `.within` or `ymxr_bkc` on a
counted kind (shapes 4 to 9), or `.fkeep`. It changes FX_CRUN alone in the record, and writes the
places, loop cells and last row's place at play. A class that moves the source is the first recut
of a source under cut 0, whose halt the start's following has.

## 2. The design

- The recut at play. `ymxr_pnc` and `ymxr_pxk` gain a testing entry: after the call, the control
  register's word address, the timer's bits and the length of the values. In the window, where the
  select bits are 0, the entry returns past the values and the handler keeps the old cut, as on the
  plain player. The advance appends it where the record's halt is open, the plain entries
  elsewhere. Whether the recut applied is then at play, in the handler's last row's place and loop
  cells; the record has FX_CRUN as if it applied, which differs where the source halted first.
- The record. Rule 1 stays: a start under a cut halts at row L. A recut of a followed source on a
  running timer adds its frame past the start and its cut to a list of four (a new FX_MARK; FX_SIZE
  20 bytes more) in place of `ymxr_bfol` and the pass; a fifth folds the first into the record
  (about 400 cycles). A select alone adds a restart: where the halt comes before it, the source
  restarts there, unfollowed (rule 3). A start, a stop and a claim end the list.
- The resolve, where the remap, SBUSY, `ymxr_ssel`, `ymxr_cread`, `ymxr_bcxon`, a place's reset or
  the arming meets a list: for each entry k (one `ymxr_mfq`) and the row p clamped to F' to L', an
  entry past the halt skipped as at play; then the halt's frame, FX_CRUN of the last entry that
  applied, and FX_SELECT 0 where the halt comes first. About 1,000 cycles for one entry and 400 for
  each further one (estimates); it replaces `ymxr_mscan`'s `.re`, and TickModel resolves alike. A
  recut and a start with bit 5 at 0 read the handler at play, and these recuts keep its model.
- The advance still needs rule 1's halt, each recut's frame and cut, and the handler's model.
- Following stays for cut sources: the remap, copy from frame's aim and the arming set later frames
  from the halt, and copy from frame's mask selects between the register block and an immediate,
  which a test at play cannot. SBUSY and `ymxr_ssel` could test the control register in their
  writers. Rule 1 adds about 40 cycles to a start's pass.
- The arming. Stage 4's window tests at play for a source past its last row or halted (designed,
  pass 4c), and makes the start as the installer does. For the switch's frame `ymxr_mpf` resolves
  the list, moves the anchor to the last entry that applied (tick k, row p) and computes D as now; a
  halt before the arming's play call makes it a start at the frame. A recut while a start is pending
  moves the switch: its entry reads the vector against the armed handler at level 7 and recuts
  either one as cut.S does (`ymxr_rehook`, `ymxr_xplace`), then joins the list for a resolve.
- R@P-0: a recut of a followed source ends the following (16 cycles), without the list. Every later
  read has the timer running, and the tools print a warning where the plain player has it stopped.

## 3. Cycles

Over the plain call on average, and the margin to F + 25% (F 398). R@P-0's advance is measured; the
entry costs 40 where it recuts and 70 where it skips, the list 50 a recut, a resolve 1,000 to 1,400.

| tune | plain | today | R@P-0 | R@P, the list | lazy refollow |
|---|---|---|---|---|---|
| x1, PCREL | 1,142 | 917, -234 | 522, 161 | 530, 153 | 606 to 640, 77 to 43 |
| x1, `-abs` | 1,138 | 929, -246 | 533, 149 | 541, 141 | 617 to 651, 65 to 31 |
| x2, PCREL | 1,171 | 650, 41 | 533, 158 | 541, 150 | 559 to 593, 132 to 98 |
| x2, `-abs` | 1,167 | 659, 31 | 544, 146 | 552, 138 | 570 to 604, 120 to 86 |
| cut.ymxr, PCREL | 1,956 | 428, 459 | as today | as today | as today |
| cut.ymxr, `-abs` | 1,924 | 491, 388 | as today | as today | as today |

- x1 spends 402 cycles a frame today on two refollows a loop (`ymxr_bfol` 354 and a pass of 2,056
  each). Under R@P the advance and the play call cost about 1,420 and 248 a frame on x1, 1,470 and
  239 on x2, and as today on cut.ymxr, 2,008 and 378 (PCREL).
- x2: R@P makes the recut at frame 5 that following skips today (54 a frame). cut.ymxr recuts a
  source that loops, with the plain entries; a testing entry on each recut would cost it 33 at play.
- At most, R@P-0's x1 is 812 over against 1,480 allowed (today 1,286). A resolve of four entries,
  about 2,200 in one frame, compares with today's pass of 2,070 after each recut.
- FRAME_MAX stays 1,064 (PCREL) and 1,136 (`-abs`) on the buffered map cores: the entry adds 6 bytes
  to a call of `ymxr_pxk`, at most 34 and 48 bytes, under FX_RECUT's 58 and 70.

## 4. What it bends

- Requirement 1 and the preference for the advance: a read and a branch move to play, about 40
  cycles a recut; the advance still prepares every value. Requirements 2 and 4 to 7 remain.
- Requirement 3 and decision 2: x1 within, about 150 cycles to spare. Requirement 8: the recut
  follows the chip's timer as the plain frame's read does, so a recut leaves out decision 1's test.
- The issue's rule for reads: the recut's read sets FX_CRUN of a halted source, which the advance
  computes at the first later frame that reads it, not at the recut; the table's row changes.
- Stage 2c's rule 2 is replaced by the resolve, with the same halts. Decision 8: a source with a
  list is followed from its readers, its halt in WS_NEXT after a resolve. Decision 13: it leaves
  the report until then. Decision 17 remains; R@P-0 bends it at every read after such a recut.
- The rig: TickModel resolves at the same reads, and the select check skips a record with a list.

## 5. Against a lazy refollow

The lazy refollow reads the recut at the advance, so a recut after a recut resolves the one before:
once a loop in x1, every frame where a followed source is recut every frame. R@P reads the recut at
play, 90 cycles a recut (50 at the advance), and resolves at the readers above alone. Both need the
resolve and its entries (one, or four), and play x1 and x2 as the plain player does; the cost
study's figure for a resolve replaces 1,000 to 1,400 here.

## Summary

The recut can read the timer at play: under a cut it changes FX_CRUN alone in the record, so a
testing entry of `ymxr_pnc` and `ymxr_pxk` makes the plain player's choice at play, and the
refollow's arithmetic moves to the readers that set later frames from the halt (the remap, copy from
frame, the syncs, a place's reset, the arming). Following stays; rule 2's eager refollow goes. x1
comes within decision 2's bound by about 150 cycles, x2 gains about 110, cut.ymxr and FRAME_MAX stay
as they are. A lazy refollow alone leaves x1 within by 30 to 80 cycles.
