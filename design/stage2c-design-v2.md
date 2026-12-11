# Stage 2c of odipar/YMXR#473: cuts in the buffered core, under following

2e06343, a copy since removed; `s2c/tools` (`cutfol.py`, `cost.py`); `s2c/tunes`: cut.ymxr,
`cut_cases`, no-defer twins of cuts.ymxr and of the 4 that defer; `s2c/tunes2`: x1, x2. Figures:
the plain map core (byte for byte 2628548), ticks fired as `-ticked` fires them.

## 1. What a cut reads at the frame

| read | plain frame | buffered core |
|---|---|---|
| whether the timer counts: `_xunset`, and `_rmk`'s byte before a reset | control register | FX_SELECT, 0 from following's FX_FHALT on; on a stopped timer the advance writes FX_CUT alone |
| the end of a source that plays once: the tick that reads row L (SPEC.md 1.11.4) | the counted kind's last row's place | following: FX_FSTOP = L - F, and a refollow at a recut (section 2) |
| the running handler: kone at bit 5 = 0, a recut, xreset | vector | ymxr_brun; ymxr_bshapes has shapes 7 to 9 |
| the running registers: `.fone` TICK_SEL or SQ_SEL, `.fwide` KD_SEL, `.general` kindof | handler operands | FX_BSEL, which 2c writes at a square's start too; several columns out of FX_BSEL, the shape and ymxr_wide |
| the place, or a square's half: kone at bit 5 = 0, every recut | handler, level 7 | at play: ymxr_prow, then the clamp: the row where F <= row <= L, row F otherwise |
| the page: kstartr, `.general` | ymxr_page, ymxr_lfill | the advance picks it, ymxr_pfill fills it at play (2b) |

The advance emits: for a start under a cut, ymxr_pw0 or ymxr_pl0 at row F where the row sets bit 5,
otherwise ymxr_pwk or ymxr_plk, ymxr_pw's or ymxr_pl's values after ymxr_erow's and F and L as
longs, and FX_MARK for a source that plays once; for a recut on a running timer, the same writers
(ymxr_pfill before where the page fills), and FX_CRUN alone for `.none` and `.fkeep`; for a place's
reset under a cut (xreset, ymxr_syncxreset), one window of writes as 2b's ymxr_widereset. The last
row's place, row 0 plus L, does not depend on the place, so a writer reads the place alone at play.
The rig leaves cuts out today: bit 6 is in BUFFERED_LATER, and the cut paths assemble as in the
plain core: `_xunset` reads the control register, kone and the recut read and write the vector and
the handler at the advance (check 1), and they use a2, the slot, and a6, the code pointer.

## 2. Following under a cut

1. A start under cut n with bits 7, 6 and 5 of a source that plays once runs a counted kind from
   row F, and the tick that reads row L halts it: the mark pass writes FX_FSTOP = L - F for shapes
   4 to 9 under FX_CRUN other than 0, and R - 1 under cut 0 as now.
2. A recut of a followed source on a running timer moves the halt. The frame code writes P0 = L -
   FX_FSTOP, L of the old cut, into FX_FSTOP (the row the first tick reads), FX_MARK 2 and the byte
   over WS_LEFT. The next pass, frame n: k = ceil((n - 1 - s) L / T) - 1 ticks before the recut's
   play call, p = P0 + k; J = k + L' - p + 1 where F' <= p <= L', k + L' - F' + 1 otherwise;
   FX_FSTOP = J - 1, FX_FHALT = s + 1 + floor(J T / L), s the start's frame in a new long,
   FX_FSTART. A pass at a marked row, as at a start, and not decision 15's model from row to row.
3. As now, a start with bit 6 or 5 at 0, and a select alone on a halted source, are not followed.

`cutfol.py` runs the plain core twice: run A as it is, run B where each frame-time read of a control
register returns following's answer (audible.md part 1 found the buffered core equal to run B write
for write). Following is the tree's (R - 1 or the marker), rule 1 alone, or rules 1 and 2:

| tunes | reads | where following answers otherwise: tree, 1, 1 and 2 | run B's writes |
|---|---|---|---|
| cut.ymxr and 11 fixtures | 319 | 0, 0, 0 | as A |
| a cut and the whole table (no-defer) | 18 | 4, 0, 0 | as A |
| cuts.ymxr (no-defer) | 27 | 6, 6, 6 | as A |
| a source that plays once under a cut, started again by a select | 13 | 9, 9, 9 | 3 frames |
| x1: start (2, 5), recuts to (0, 12) at 2 and to (0, 9) at 6 | 10 | 3, 3, 0 | as A; rule 1 alone 9 frames |
| x2: start (2, 12), recuts to (0, 4) at 2 and (0, 9) at 5, a select alone at 7 | 13 | 9, 6, 3 | as A; rule 1 alone 15 frames |

Following's halts are the handlers' to the MFP cycle: the 8 starts followed in the fixtures, and
the 6 halts of the 9 refollows of x1 and x2. No kit tune or fixture recuts a followed source.

- Counting for a halted timer: the recut's writer writes a stopped handler and the vector; the chip
  differs from a later select alone or a start at the kept place. Plays-once, frames 13, 31, 49:
  row 13's select restarts the handler row 12's recut left at row 9 with L 12, and the ticks write
  R8 6, 5, 4, 3 for 6: voice A at volume 3 for 6 for 5 frames. Row 8's select alone is stage 4's
  rule 1, which YMXS's check warns of. cuts.ymxr: a start without bit 6 (rule 3), then a recut;
  a stop and a start come before a tick.
- Stopped for a counting timer, x1 under rule 1 alone: row 6's recut is skipped, and the ticks
  write R8 5, 4, 3 past the plain core's halt at row 9. The tree's following plays x1 as A by
  chance: its halt at R - 1 is past both recuts.
- A recut that ends the following plays x1 as A and x2 as rule 1 does; a sync's busy voices and
  copy from frame read the same select and write the chip in that frame.

## 3. Passes, cost and FRAME_MAX

- 2c-1, the identity: `_xunset` on FX_SELECT, kone, recut `.fkeep` to `.within`, xreset, ymxr_pwk,
  FX_BSEL at square starts, a2 and a6, FX_MARK, rule 1; bit 6 out of BUFFERED_LATER with `-map`.
  Spot: `-map -advance -frames60`, `-ticked -frames120` on the fixtures; `-split` on cut.ymxr.
- 2c-2, the mapping: kstartr, `.general`, `.within` of a lookup kind, ymxr_plk, the fill, (b)
  below; 2c-3, rule 2, and the rig's TickModel refollowing from the record after the pass. Spot:
  the transformation fixtures and x1, x2 `-ticked`. The stage's end: the full rig.

Decision 2 with F 398 (3f's map logs); the over by stage 1's fit (F, 20 a register, 8 a byte of
code) is an estimate, the plain figures measured (`cost.py`, 300 frames):

| tune | plain avg, most (PCREL) | -abs | bytes a frame | over, avg | F + 25% | margin |
|---|---|---|---|---|---|---|
| cut.ymxr: 250 recuts, 25 starts | 1,967, 2,750 | 1,935, 2,726 | 42, 46 | 735, 765 | 890, 882 | 155, 117 |
| cuts.ymxr (no-defer) | 2,037, 3,570 | 2,018, 3,506 | 28, 30 | 619, 638 | 907, 903 | 288, 265 |
| plays once, started again | 971, 2,704 | 971, 2,696 | 3 and the mark pass | 467 | 641 | 174 |
| two and three columns | 3,204, 9,676 | 3,192, 9,640 | 45, 53 | 766, 828 | 1,199, 1,196 | 433, 368 |
| through a transformation | 2,650, 9,886 | 2,646, 9,886 | 22, 26 | 576, 608 | 1,061, 1,060 | 485, 452 |

At most, a writer of 46 to 78 bytes costs 368 to 624 over F, against 40% of the largest plain call,
1,082 to 3,954 (estimate). Rule 1 adds about 40 to a mark pass; rule 2 about 16 at a recut, and at
one of a followed source 110, then about 800 in the next pass (a mulu and two divu).

FRAME_MAX: a start under a cut fits FX_LONGEST (stop 12, ymxr_plk with the fill 78 under `-abs`,
count 6, a sync's select 16: 112 against 114). A row that recuts three columns (70), remaps (fill,
page byte and move, 36) and resets the place (44): 184 bytes under `-abs`, 166 under PCREL. (a) The
plain order: FRAME_MAX 900 and 828, for 620 and 596. (b) In a row that resets the place, the
recut's writer at row F' and no reset after it, the same handler (on an ST a tick between the two
writes reads row F' for the kept row): 724 and 676. (c) Also a remap made in the model first, one
writer through the new mapping ("either order leaves the handler the same", effect.S): 620 and 596.
Proposed: (b). The cut code comes before ymxr_handlers, so the tail's 4 bytes of room stay; about
600 bytes more.

## 4. Against stage2c-design.md, and the other agents

- A halt under a cut was stage 3's (its question 1), planned through the timer schedule; now
  following answers it (decision 17) by rule 1, and rule 2, which the earlier design lacked.
- cuts.ymxr (no-defer) and the plays-once fixture play in 2c, with the warnings above; F 398 for
  370; FX_FSTART, FX_SIZE 76 to 80 on buffered map cores; FRAME_MAX about 820 then.
- Following's pass (buffer.S): FX_FSTOP of shapes 4 to 9 from FX_CRUN, FX_FSTART at the mark, mark
  2 and its pass, one routine from D to FX_FHALT for both, WS_NEXT as for a start.
- Stage 2d: copy from frame reads the same FX_SELECT (`ymxr_cread`, `ymxr_cregs`, `ymxr_cxon`), so
  rules 1 and 2 answer its reads; a CX handler replaces the vector at play until the next row's
  head, and the writers read the place of ymxr_brun's handler; the copy fixture that cuts ($D7)
  defers too. Stage 5's tools follow with rules 1 and 2.

Questions: (1) rule 2, or a recut that ends the following (16 cycles; x2, syncs and copy from
frame then read otherwise)? (2) FRAME_MAX (a), (b) or (c)? (3) x1, x2 in cut_cases?

## 5. Decided

Rule 2, the refollow. FRAME_MAX (a), the plain order: the buffered
writes come as close to the plain player's as they can, and FRAME_MAX
bounds a frame, not the ring. x1 and x2 join the cut cases.
