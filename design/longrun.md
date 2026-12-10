# Long runs of the tick model's arithmetic (#473, pass 3e)

`buffered-473-wip` at 46309af, the plain 68000; tools in `tools/`, logs in
`logs/`. Times are MFP cycles; a unit is 1/65,536 of a cycle.

## The port against the rig

`port.py` has each operation of ymxr_model to ymxr_mend0, minit, mpath
and bsch, with the buffer.S line it follows. `validate.py` runs it on the
emulator's registers at each entry of minit, the pass, msome, mcount, the
head and bsch, and compares the model's bytes at the return: 29 rig runs,
526 machines, 25 to 200 Hz, ten host lengths, the conformance, s3b, s3d
and s3-design tunes and Dopaminehufter; 98,132 returns (10,104 passes,
3,992 msome, 380 mcount, 18,815 bsch), 0 mismatches. The rig tracks no
effect in a tune that syncs a voice: `sim.py` covers WS_SKIP clear.

## Following over an hour and 24 hours

`follow.py` (about 830 halts a case, starts on each 2^32 wrap): each halt
comes floor(R T / Lq) + 1 frames past its start, Lq the model's L.
`flips.py` reads all 83,491,590 sources a start can have (R to 65,535, T
a prescaler times a count, R T below 2^31) at the true L:

| host | sources that flip | the shortest, R T | error at a play call |
|---|---|---|---|
| 1, 25, 50, 60, 200 Hz at L0; 1 Hz ±1% | 0 | - | 0 |
| 70 Hz at L0; 25 Hz ±1%; 50 Hz -1%; 60 Hz ±1% | 0 | - | 0.12 to 0.46 |
| 50 Hz +1% | 6 | 375,007,150 (153 s) | 0.46 |
| 70 Hz +1% | 20 | 267,862,250 (109 s) | 0.47 |
| 70 Hz -1% | 49 | 230,998,250 (94 s) | 0.66 |
| 200 Hz +1% | 592 | 95,762,350 (39 s) | 1.77 |
| 200 Hz -1% | 136 | 254,968,750 (104 s) | 0.83 |
| PAL, 49,100.24 | 47 | 462,376,960 (188 s) | 0.42 |
| 59.568 Hz on 60 | 69 | 106,484,448 (43 s) | 0.77 |
| 65,535 Hz at L0 | 45,278,337 | 32,888 | 436 |

The error at a play call (cycles, 24 hours) is at most 32,768 / L, from
the longest source, and does not grow with time: 0.67 at 50 Hz, 2.7 at 200
Hz, inside G (50 to 102 under Hatari), so decision 1 covers each flip. It
passes 50 above 3,750 Hz, a frame shorter than a play call. At L0 itself
155 of the rates 1 to 400 flip, from 115 Hz up (`sweep.py`). Absolute
time drifts by f (L - Lq), 177 cycles in 24 hours at 200 Hz; following
compares it with its play calls alone. WS_NEXT and FX_END wrap every 2^32
cycles (29.1 minutes; frame 87,382 at 50 Hz), and following crosses 48
wraps without a difference. WS_LEFT counts at most 65,535 frames.

Edge cases (`edges.py`), each exact: one row of 4 cycles at 1, 50 and
65,535 Hz; a start in 90% of 3,000 frames on one effect; R T of L or 3L,
the halt a frame later (decision 9); minit's L at each rate 1 to 65,535;
an init at 70 Hz 1,000 frames into 50 Hz with a start pending.

## Findings

1. **Tracking with WS_SKIP clear: ymxr_mend and ymxr_mnext compare times
   unsigned.** Where the next event lies past a multiple of 2^32 and
   FX_END before it, the halt waits for a later event: 87,381 frames at 50
   Hz, from the first start past frame 21,845 (7.3 minutes) with the far
   event alone armed; 65,521 at 200 Hz (`track.py wrap`). `bmi`/`bpl`
   fails too: the far event lies 3.2e9 ahead at 50 Hz. Fix, both times
   from c: mend `sub.l a4,d3; move.l WS_NEXT(a0),d4; sub.l a4,d4; cmp.l
   d4,d3; bcs.s ymxr_mnext` (+20 cycles); mnext opens with `move.l
   WS_NEXT(a0),d3; sub.l a4,d3; subq.l #1,d3; cmp.l WS_L(a0),d3; bls.s
   .later` and drops the compare at `.whole` (+32 cycles where it moves
   the event, -16 where not): 0 late halts in an hour at 25, 50, 200 Hz
   and PAL. Below 37.5 Hz the far event lies past 2^32; a far event of at
   most 2^31 cycles (r from a `divu` at init) keeps the fix exact.
2. **A source of 2^31 cycles or more halts at once.** Following's `.on`,
   the pass's tracked test and ymxr_mhalt test FX_END - c by its sign:
   41,943 rows of 51,200 cycles halt at the exact frame, 41,944 at the
   first pass. YMXS caps a source at 32,768 rows (1.68e9); DTX reaches
   3.36e9. Fix: list R T of 2^31 or more beside SPEC.md 8.8, the tools
   reporting it; or in following `cmp.l #$FFC00000,d0; bcc.s .halt` after
   the zero test (+12 cycles a followed source a pass).
3. **Tracking keeps R and the place as words**, the low word of DT_ROWS:
   65,536 rows track as 0 and 70,000 as 4,464. SPEC.md 8.8 allows a marked
   one-column source past 65,535 rows. Fix: add it to 8.8, or a long FX_R
   and FX_P with following's 32 by 16 multiply in mend (about +70 cycles).
4. **A tracked timer without a row for 2^31 cycles (14.6 minutes).** mrb's
   `bmi.s .done` reads the elapsed time as negative: at 43,692 frames at
   50 Hz the next tick is off by 2,147,434,496 cycles and the place by one
   (`track.py still`). Fix: `cmp.l #$FFFF0000,d3; bcc.s .done` after the
   `sub.l` (+14 cycles), exact to 2^32 cycles. In mhalt a count alone
   43,700 frames past a halt leaves the select 1, and 32 bits have one
   value for that halt and one ahead; fix: the pass applies tracked halts
   with WS_SKIP set too, the far event at most 2^31 cycles ahead.
5. **mscale's roundings add up**: the prescaler 4 and 200 on alternate
   frames moves the halt 18 to 22 units a pair, 0.94 cycles at 200 Hz over
   65,535 rows (`track.py scale`); inside G, no fix needed.
6. **Following has no tau**: map-v7 (no block) fails in the rig at
   `-length` 36,000, 40,000, 80,000 and 98,304.
7. **The Go following** uses float64 and L0 = 2,457,600 / rate; stage 5
   needs Lq in units and the sign test of 2 to match the 68000.

## A Timer C host with the accumulator (`timerc.py`)

For 363 of the rates 1 to 400 (BINARIES.md 4.10) play call k comes at
12,288 ceil(200 k / R), up to (q - 1) / q of a tick past k L0, q = R /
gcd(R, 200): a spread of 11,170.9 cycles at 88 Hz and 11,891.6 at 124,
repeating every q frames. A pair is a start's phase and a source; where
one flips, the model's halt comes a frame early or late:

| rate | play calls apart | real play call from the model's | pairs that flip |
|---|---|---|---|
| 88 Hz | 2 or 3 ticks | -8,936.7 to +2,236.4 | 14.54% |
| 124 Hz | 1 or 2 ticks | -4,756.6 to +7,139.8 | 20.64% |
| 70 Hz | 2 or 3 ticks | -1,755.4 to +8,777.7 | 11.43% |
| 50 Hz, Timer C at 150 Hz | 3 ticks | 0 | 0 |
| 50 Hz, Timer C at 200 Hz | 4 ticks | 0 | 0 |

- The host writing the pattern: exact, a change of the model, whose times
  are c = r L from one L: the header gains the tick, R and the
  accumulator, and c = 12,288 ceil((a + 200 k) / R) costs a `divu` in
  mtimes and MNOW (about 140 cycles).
- G of 12,288 covers the spread, but 2G is 88% of a frame at 88 Hz and
  more than one at 124 Hz: nearly every halt waits up to G at play
  (decision 1), 40,000 cycles of the 68000.
- Timer A or D: the nearest whole L, 28,000 (87.77 Hz, 0.26% slow) and
  19,800 (124.12 Hz, 0.10% fast), makes the model exact, on a timer the
  tune's effects leave free.
