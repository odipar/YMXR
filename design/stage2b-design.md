# Stage 2b: the lookup in the buffered core

Scope: cores with YMXR_BUFFERED=1, YMXR_MAP=1, YMXR_DEFER=0, and tunes with
the lookup (effects bit 5) without a cut (bit 6, stage 2c) or a copy from a
frame (bit 7, stage 2d). Figures are measured on ~/git/YMXR-473 with the
plain map core unless marked as an estimate.

## 1. Frame-time paths

"Read at the advance" lists what a tick changes or what only an emitted
frame writes; each such read moves to play or to the model (section 3).
Line numbers are of the current files.

| Path | Read at the advance | Written | Buffered form |
|---|---|---|---|
| `_remap`, `_rmk` (effect.S) | MFP control `\ctrl.w` | d3, FX_RUN test | FX_SELECT, mask $07 for every timer |
| `_rrun` | control & 255-keep | - | `and.b #7` on FX_SELECT |
| `_rpage`, fast remap | - | page byte of the instance | inline `move.b #page,(a).l`, 8 bytes |
| `_rmiss` | - | fallback fill, ymxr_lfill | section 2 |
| `_rid`, ymxr_rmove | vector | registers, loop cells; places, LASTP, vector at level 7 (lookup_remap.S 316) | writer calling ymxr_move at play |
| `_rslow`, ymxr_remap | vector; TICK_SEL of the running handler (kindof, setR7 test) | page byte, move as above; ends `lea YM_SELECT.w,a2` (257) | model for the reads, writers for the writes |
| ymxr_remap .square, ymxr_rlevel | SQ_VAL bit 7 at level 7 (229) | SQ_MASK, SQ_VAL | square remap writer, bit 7 read at play |
| ymxr_remap .one | - | ONE_VAL | inline `move.b #v,(ONE_VAL).l` |
| `_look`, ymxr_lstart cached or paged | - | page byte; LK window at level 7 (lookup_start.S 74); ends at 106 | lookup start writer |
| ymxr_lkwindow, place kept | running row by ymxr_runrow: vector, TICK_PTR or SQ_VAL | place of the new handler | row read at play, as ymxr_prow |
| ymxr_lkind, ymxr_lwindow, one column | - | TICK_SEL, TICK_PTR, cell, loop word, KD_LASTP, vector at level 7 (256); ends 321, 325, 387 | lookup start writer |
| ymxr_lwindow, several columns | - | KD_SEL, KD_PTR a column, irregular distances | same writer, offsets from the descriptor |
| lstart .square | runrow parity | SQ_SEL, SQ_MASK, SQ_VAL at level 7 (444); ends 461 | ymxr_ps, ymxr_ps0 with mapped values |
| lstart .one | - | ONE_SEL, ONE_VAL at level 7 (475); ends 483 | ymxr_pone with the mapped value |
| `.lfall`, `.kfall` | - | fallback fill | section 2 |
| `_reset`, square under MAP | - | SQ_VAL from FX_LEVEL | 2a square writer with FX_LEVEL |
| `_place` under MAP | vector | TICK_PTR of the running handler | handler address from the model |
| `_tickat` | vector | - | handler address from the model |
| ymxr_widereset (start.S, MAP) | vector, kindof; TICK_PTR (WLAST) | places at KD_PTR, KD_LASTP | buffered widereset with descriptor offsets |
| ymxr_page, ymxr_tab, ymxr_entry | workspace only | FX_USE, FX_PAGE | at the advance, unchanged |
| init, ymxr_prefill | - | pages k.., FX_LFB | unchanged (section 2) |

The workspace fields (FX_LBYTE, FX_LMAP, FX_LKEY, FX_LOK, FX_LCUR,
FX_RUN, FX_MAP, FX_LEVEL, FX_SHAPE) remain at the advance. Each level-7
window writes handler memory, so it runs at play inside a writer. Each
lookup routine ends with `lea YM_SELECT.w,a2`; in the advance a2 is the
slot pointer, so `_look`, `_rslow`, `_rid` and `_rmiss` save and restore
a2 (cut and copy add sites in 2c and 2d).

## 2. Pages

A frame fills a page only for an effect with FX_LFB set: init sets it where
entries k.. of the bound list (BINARIES.md 5.6) fall outside the reach. A
start or remap whose table is not in FX_LMAPS then fills the page not in
use of FB_PAGES = 2. Every page of a list that fits is filled at init:
Dopaminehufter (26 pages) and every mapped fixture run without a fill.
fallback_tune (FALLBACK_SIZES) is the only tune of the rig that fills.

With S slots up to S-2 unplayed frames precede the frame being made, so
a page the advance fills can be the page of an unplayed frame.

(i) Fill at the advance into S fallback pages, each with a 32-bit stamp of
the last frame that aims it; a page is free where its stamp is at most
serial-(S-1) (strict rotation fails where a remap reuses a page). The rig
ring (5 slots) needs FB_PAGES = 5, and init reports -1 for a larger ring.
Host cost: k drops by 3 pages a falling effect, and a tune whose fallback
fits 2 pages and not 5 fails init. BINARIES.md 5.6 and 3.1, go/sndh
Fallback, Sndh.java fallback and the rig fallback_of change. FRAME_MAX 556.

(iii) Fill at play. The advance runs ymxr_page against FX_USE and FX_PAGE
as the plain frame does and emits a fill writer, ymxr_pfill (page, entries,
count, fill kind; about 14 bytes), in place of the call to ymxr_lfill.
Play runs frames in order, so at the fill the page in use is the page of
the frame played last, as at the plain frame. FB_PAGES remains 2; host
sizes, tools and BINARIES.md are unchanged. The copy (374 to 2228 cycles,
performance.md) moves from the frame to the play call of a fill frame;
advance plus play is the plain frame plus about 60 cycles. FRAME_MAX 612.

(iv) The first implementation (b6a9758): fill at the advance where the
ring is empty, else a C_FILL record run at play. A host with frames ahead
runs the play path each time: the code of two paths for no gain.

Recommendation: (iii). Fills are rare, the plain page model applies
unchanged, and no host or tool changes. The advance needs no record of
the pages play reads: frame order makes the fill safe. The issue text ("A
page the advance fills ... room for the fills of the frames in the ring")
describes (i): question 1.

Reach is 32K less the code after handlers.S. 2b code after the handlers
(start.S, sync.S, lookup_*.S) shrinks it by its size; code in buffer.S
leaves it as it is. The tools measure reach per core (go/sndh AreaOf), but
a tune at the edge can fall back on the buffered core only. Init and
prefill are unchanged under (iii).

## 3. The running handler

The advance reads the vector (section 1), TICK_SEL of the running
handler (ymxr_kindof, setR7 test) and the control register.

- FX_BKIND, a workspace byte an effect on buffered cores: 0 to 15 a kind
  of ymxr_kinds, then square, one-row, sync target, none; written at every
  start, remap, claim and stop. FX_SIZE 56 becomes 58 on buffered map
  cores. The handler address is ymxr_at of FX_BKIND, and ymxr_kindof
  reads FX_BKIND in place of TICK_SEL.
- FX_SELECT replaces `\ctrl.w`, mask $07 for every timer, as in 2a SBUSY.
- Shape 7: 2a writes FX_SHAPE 7 for a sync target; under MAP shapes 7-9
  are counted shapes marked under a cut, and ymxr_remap (`cmp.b #7,
  FX_SHAPE; bcc .marked`) and the kindof tables index by shape. A sync
  target with a mapping reads as a marked shape. Either the sync target
  moves to shape 10 (one more table entry) or FX_BKIND marks it:
  question 2.
- Plays-once halt (model in stage 3): a remap after a tick stopped its
  timer emits handler writes that plain skips; the chip differs where a
  later select restarts the timer without a start. A guard testing the
  control at play, as C_IFRUN (d606e6c): 10 bytes, 20 cycles. Question 3.

## 4. Writers

Values follow the call, as in buffer.S.

| Writer | Values | Bytes | At play |
|---|---|---|---|
| ymxr_pl, ymxr_pl0: lookup start | descriptor, instance, page byte, vector; row-0 place | 16-22 | per column KD_SEL, KD_PTR, cell, loop word; KD_LASTP, vector at level 7 |
| ymxr_pl, place kept | as above | +2 | running row mod R by ymxr_rem |
| fast remap | inline | 8 | the page byte |
| ymxr_pmv: identity to lookup, lookup to identity | old and new handler, old and new descriptor, page byte, vector | about 20 | ymxr_move |
| ymxr_psq: square remap | handler, mask, two levels | about 12 | SQ_VAL bit 7 at level 7 |
| one-row remap | inline | 8 | ONE_VAL |
| lookup square or one-row start | ymxr_ps, ymxr_ps0, ymxr_pone | as 2a | as 2a |
| ymxr_pfill, option (iii) | page, entries, count, fill kind | about 14 | ymxr_fill |
| place reset of a lookup kind | EW1 at KD_PTR, KD_LASTP | 6 + 8 a column | as identity |

Lookup kinds of several columns have irregular column distances, so
ymxr_pw (fixed BW_COL) does not fit them; one writer reads KD_SEL and
KD_PTR from ymxr_kinds at play for the ten kinds. A move reads registers
and loop cells a tick changes, so it runs at play; the table search, the
page choice and the workspace fields remain at the advance.

## 5. Test tunes

| Tune | What it reaches | Build |
|---|---|---|
| mapped_tunes(), 33 fixtures, version 10 | kinds lk lc lt ln lb lv le lf; squares; one-row; rpage; rid and ymxr_move; rslow; ymxr_page from the table; runrow (3 fixtures); widereset; place reset; rlevel | -map |
| fallback_tune (fallbacks, refused) | ymxr_lfill, the only fill | -map |
| mapped-nodefer, 400 frames | look 76, lkwindow 25, remap 239 (rpage 122, rid 47, rslow 48), move 47, rlevel 47 | -map |
| sync-volume-nodefer, 400 frames | look 68 (lk), rmk 102; shape 7 under MAP | -map |
| Dopaminehufter (ym/rhyme), 9955 frames | 299 lookup starts (lk, row 0), rpage 3, rmk 2512; 26 pages of form 1 | -map -abs |

Gaps: no fixture reaches kinds lg and lh. No kit tune is a 2b tune
(mapped and sync-volume defer, sync-start-copies sets bit 7); version 11
always sets bit 6; the .ym tunes and the corpus have no transformation.
The variants clear the defer bit 3 of control columns 16, 20, 24, 28 by
the DTX3 table edit and bit 4 of the effects byte (mapped row 8 column 24
$AC to $A4, sync-volume row 3 column 20 $EB to $E3; s2b-design/
mkvariant.py). Dopaminehufter (80 KB) fails init on the PCREL map core.

## 6. Rig changes

- buffered_builds allows MAP; BUFFERED_LATER leaves out bit 5 only on
  builds without MAP.
- buffered_names under -map adds the mapped_tunes() files, the two
  variants (a defer-bit edit at run time) and fallback_tune; ym/rhyme runs
  with -abs, or buffered_pair skips a tune whose plain init reports -1.
- fallbacks and refused run on the buffered core (fallback_of reads
  FB_PAGES under (i)).
- Check 1 adds the vectors $110, $114, $120, $134 to YM and MFP. A read of
  a place a tick moves shows only under -ticked.

## 7. Cost

Measured, plain map core, cycles a frame (average/most): Dopaminehufter
2027/4560 (lookup frames 2957 average); mapped-nodefer 2239/5856;
sync-volume-nodefer 3621/6516; fixtures most 8136 (four sources through
256 entries remapped in a row). 2a without MAP (-split): counted
+29.4%/+39.2%, synergy +39.3%/+37.7%, F = 366, against F + 25% average
and F + 40% most (decision 2).

Estimates: a lookup start costs a 2a identity start plus about 30 cycles
(page byte); a fast remap +64; a move remap about 150 at the advance and
80 for the writer around ymxr_move (462-990); a square remap +60; a fill
at play +60: within the bound. Moves (up to four of 990) and fills (up to
2228 each) run in the play call: about 4000 to 5000 cycles at play for the
"four sources" fixture.

FRAME_MAX = BS_CODE + 4*FX_LONGEST + 126. FX_LONGEST 96 becomes 98 under (i)
(remap row: move writer 20, place reset of three columns 44) and 112 under
(iii) (the same row with a fill writer 14). FRAME_MAX 548 becomes 556 or
612; the 5-slot ring of the rig 2740 bytes becomes 2780 or 3060. With
FX_LONGEST under `.if YMXR_MAP`, cores without MAP keep 548.

Code, estimate: 700 to 1000 bytes on buffered cores, before handlers.S.

## 8. Size and risks

2b exceeds one pass, in order of size:

1. ymxr_remap splits into an advance part and three play writers (move,
   square, one-row): five entry paths, levels, page choice.
2. The lookup start writer for ten kinds with irregular column layouts.
3. The model byte, the record growth and the shape 7 renumbering.
4. Place-kept starts read the row at play; three fixtures reach them.
5. The a2 saves at four call sites.

Split: 2b-1 the model, fast remap, lookup, square and one-row starts,
square reset and place reset (Dopaminehufter, most fixtures); 2b-2 the
slow remap, the move at play, place-kept starts, the fallback fill.

Risks: the plays-once halt; a smaller reach; kinds lg and lh untested;
check 1 does not detect handler reads; a longer play call.

## 9. Verification

While developing: one tune named on the command line, one mode,
`test_ymxr.py -map -advance -frames60 <tune>`, then `-ticked` for the
model, `-split` on mapped-nodefer for cost. Order: a one-column lk
fixture, le and lf, square and one-row, rpage, rid, rslow, runrow,
fallback_tune, the two variants, Dopaminehufter with -abs -frames300. At
the end of the stage only: the full -advance, -ticked and -split with
-map, and -map -abs for ym/rhyme.

## 10. Questions for the user

1. Page fill at play (iii, recommended; no host or tool change) or at the
   advance into S pages (i, the issue text; FB_PAGES 5, BINARIES.md and
   tools change, k drops by 3 a falling effect).
2. Sync target shape: 10, or marked by FX_BKIND. Does SPEC.md allow a
   mapping on a sync target?
3. The plays-once guard in remap writers in 2b, or in stage 3.
4. FRAME_MAX by build (map 556 or 612, others 548) or one value.
5. 2b in two passes (2b-1, 2b-2) as in section 8.
6. The no-defer variants as files under ym/test, or made by the rig.
7. A fixture for kinds lg and lh.
8. The rhyme songs under -map: -abs, or skipped where plain init fails.
