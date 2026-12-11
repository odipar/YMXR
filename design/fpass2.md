# fpass2: following without the rig's fields (#473)

fpass2.diff (against 72be335, fpass.diff included) edits buffer.S, emits.S,
equates.S and test_ymxr.py; `git apply --check` passes on a fresh archive.

## Rig (TickModel)
- stop_row(n, shape): R - 1 for a shape past 3, otherwise the first row of
  the last column with bit 7 set, R - 1 at the latest; pending has n.
- FX_MARK 1 (select stays on): FX_FHALT against the halt, FX_FROM against
  FX_FIRST. Otherwise the halt must be frame f + 1. FX_FSTOP against
  stop_row only where WS_EARLY is set.
- Validated on the fpass core (FX_FSTOP on every start): stop_row equal to
  FX_FSTOP on every followed start, all logs identical to base0.

## Core
- A q = 0 start writes FX_SELECT and FX_MARK only; FX_FHALT for q > 0;
  FX_FROM on the RQ hit, .full and the marker path; FX_FSTOP on the marker
  path only (ymxr_mrows' cache; WS_EARLY is fixed per tune and init
  clears the records). n is computed in ymxr_mlater only.
- FX_RLIM and FX_RQ cache R, not the row: subq only on the marker path.
- WS_MREC dropped (RAM -4): the fast path tests FX_MARK for the negative
  record, 30 cycles for effect 0 to 114 for effect 3, against 16; none
  negative (a later start ended it) returns.
- EMARK inline, ymxr_emark gone: 46 cycles followed (fpass 62, base 24),
  42 unfollowed, which clears FX_MARK as base does.
- Pass (V5 fprof, fpass to fpass2): q = 0 hit 366 to 298, RQ hit 462 to
  456, learning 556 to 504, key miss 1000 to 994, halt 470.
- Code +320 bytes against 72be335 (+356 with the lookup), as fpass, all
  34 variants; workspace +48 (fpass +52).

## Margins avg / most (prof3)
| tune | 72be335 | fpass | fpass2 |
|---|---|---|---|
| V1 | -102 / 760 | 16 / 722 | 41 / 738 |
| V2 to V4 | -111 to -109 / 760 | 7 to 9 / 722 | 31 to 33 / 738 |
| V5, V8 | -152 / 484 | -21 / 722 | 6 / 738 |
| V6, V7 | -112, -125 / 760 | 6, -7 / 722 | 30, 17 / 738 |
| four-timers, V9 most | 89 | 51 | 67 |
| gap | 122 / 283 | 147 / 209 | 152 / 265 |
| Dopaminehufter | 136 / 835 | 185 / 973 | 186 / 1011 |
| Deeper - DDrums | -31 / 479 | 191 / 997 | 192 / 1013 |
| The players | 142 / 592 | 234 / 832 | 234 / 848 |

V5 and V8 are within F + 25% on average (+6). Start frames recover 16 of
fpass's 38 cycles (gap 56 of 74); the other 22 are EMARK's test of bits
7, 6 and 5 and its add to WS_LEFT. Other songs equal fpass.

## Checks
cores473 131/0; bvar2b 34 variants assemble; spots identical to base0
(ticks, halts, warned reads): fix, lk, songs, deeper, sq, s2d (square-sync
and sync tunes -map -ticked PCREL and -abs, copies), s2dsp, cuts. The rig
leaves out all 20 cut tunes under -map -ticked; the copy tunes follow 0
starts. Two-way cache not done: V hits, Dopaminehufter has room.
Stage 2c: FX_FSTOP is read only where WS_EARLY is set, and a followed
start then rewrites it; the write under a cut may be unneeded.
