# s4cost: the advance after a model event (#473, stage 4)
Patch s4cost/s4cost.diff on 0243bd7. -split, 3000 frames, F 398; bound:
average <= F + 25% of plain, at most <= F + 40% of plain; `*` past.
PCREL, over on average and at most, 0243bd7 / now (bound):

| tune | average | bound | at most | bound |
|---|---|---|---|---|
| a-deferred-start-on-a-stopped-timer | 446 / 446 | 632 | 353 / 353 | 1594 |
| a-fall-after-a-loop-on-imer- | 611 / 562 | 633 | 1917* / 1346 | 1529 |
| a-fall-after-a-loop-the-place-kept | 609 / 561 | 634 | 1790* / 1332 | 1579 |
| a-fall-after-a-loop | 612 / 564 | 632 | 2035* / 1340 | 1514 |
| a-fall-after-a-square | 645* / 605 | 632 | 1330 / 1330 | 1607 |
| a-fall-after-one-row | 619 / 566 | 632 | 2190* / 1305 | 1540 |
| a-loop-after-a-loop-the-general-handler | 725* / 655 | 656 | 1415 / 1203 | 1706 |
| a-retune-before-the-switch | 628 / 596 | 638 | 1380 / 1331 | 1529 |
| a-second-deferred-start-before-the-switch | 595 / 565 | 649 | 2860* / 2283* | 1581 |
| a-square-after-a-fall | 598 / 579 | 632 | 2325* / 2325* | 1521 |
| a-square-after-a-square-both-banks | 722* / 639 | 656 | 1342 / 1243 | 1771 |
| a-start-before-the-switch | 586 / 561 | 639 | 2522* / 1945* | 1529 |
| a-stop-before-the-switch | 587 / 563 | 641 | 1490 / 1331 | 1529 |
| two-timers-one-deferred-start-each | 845* / 757* | 700 | 2863* / 1862 | 1950 |
| deferred.ymxr | 672 / 633 | 716 | 1865* / 1315 | 1855 |
| x1 (-map) | 916* / 803* | 684 | 1287 / 830 | 1479 |
| x2 (-map) | 649 / 581 | 691 | 1284 / 811 | 1479 |

-abs (logs sp-base-*-abs, sp-v7-*-abs): the same past, a-second 2320/1570,
a-square-after-a-fall 2325/1521, a-start 1967/1520, two-timers 761/699,
a-loop-after-a-loop 660/655 on average; x1 927 -> 813 (683).

## Built
- ymxr_mpf without k: C = r L - AO, m = E - AR + 1, PD = m T - C, in a loop
  P less D modulo P (three subtractions, then one divu); ymxr_mpfs (the old
  routine) where a value leaves a word. q 0 or 1 by subtraction in mpf and
  mperf; at q 0 mpf runs mperf in its pass. a-fall-after-a-loop's switch
  pass: advance 4640 -> 3494; mpf, mperf and calls 2780 -> 1696.
- COPYARM (effect.S): the armed start copied inline in mperf; ymxr_mfq:
  one divu where D's high word is below the divisor. unicorn: 8000 random
  cases, 0 differ.

## Recuts
The plain player writes the counted handler's operands and its tick
handler meets the end; the advance runs ahead of the play call and needs
the select for the rows that read it. Before: ymxr_bfol 334, then a full
pass, 1930 over F (scan 406, .re 570, mlim 146, .full 372, mfq 206,
mtimes 120, xrows 98; divu 420).
(1) Readers: a recut (_xunset), a retune or remap (_rmk, _remap), the claims
reads (ymxr_cread, ymxr_clentry, ymxr_bcxon), sync (SBUSY), and the pass of
the halt's frame. x1: the recut of frame 14 is read by the recut of frame
18 (halt 21), that one by the start of frame 24 (halt 19).
(2) Lazy, not built: every recut in x1 reads the select, so the count of
refollows stays; a read that only compares J T with the elapsed cycles
saves the divu by L (about 210), and each of 7 reader sites gains a test.
(3) Built: FX_FSTART (s + 1, from ymxr_mlater and .follow) replaces the
recovery of s; ymxr_bfol keeps P0 only (250); after one recut and no
event the pass runs ymxr_bone on that record (70 to find it, 208, or 550
with the minimum of the four FX_FHALT), then ymxr_bref (882; one divu for
k, one for q). x1 per 12 frames over F: refollow passes 1930/1934 ->
1612/1272, recut frames 346/350 -> 258/266, the start's pass 982 -> 662
(FX_RQ is no longer overwritten). Run in the recut's advance instead, x1
gave 807 on average but 2141 at most (its recut frames are the heaviest).
Bytes: map core 40,386 -> 40,620, record 88 -> 92; deferred core +466.

## Other events: estimates
- Arming (+4, other agent's code): the mpf pass scans four records (582,
  a-second frame 3); a one-record path costs about 130, -450 a pass, two
  passes a start: a-start about 1500 (within), a-second about 1830 (past),
  two-timers about 690 (within).
- Two starts a frame: not measured (no such tune here); halt pass: none in
  x1; the .off test: 42 a followed record a pass.

## Offline (tools), measured on the cores before the refollow rewrite
A: arithmetic on tune data (T, E, RR, loop, cut, T', J' T'); B: on a
runtime value (L, phase AO, place AR); P: the scan. Per deferred start A
270 to 700, B 560 to 1170; per x1 refollow A 190, B 800. S1 (A as
constants, 100 a pass to read): averages -0 to -40, at most about -170
(a-second 2116, a-start 1778 past; two-timers 1666); x1 879. S2 (also no
pass, B in the arming or recut frame): two-timers 693, x1 811, but at most
past in 10 of 17 tunes (a-square-after-a-fall 3226, x1 1588). Data: about
18 bytes a deferred start, 16 a recut, in DTX columns (as decision 14's
dropped timer schedule) or an event table: a format change. L stays
runtime.

## Divisions: none replaced (only where it counts)
| site | runs | divu | fixed point |
|---|---|---|---|
| ymxr_bring, ymxr_minit (4) | init | 560 | constant, rate table |
| .full, R T / L | start off the cache | 140 | ~300, 1/L from host |
| ymxr_mfq (1 or 2) | overflow | 140/280 | ~650, 1/T table |
| ymxr_mfq .slow | L with a fraction | 140 | 1/L from host |
| ymxr_mpfs k | rare | 140 | ~650 |
| ymxr_mpf loop (3) | D >= 3 P; never here | 140 | 1/rows from tools |
| ymxr_mq, PD / L | switch with q >= 2 | 140 | ~300, 1/L from host |
| ymxr_bref k, q | each refollow | 140 each | ~650, ~300 |
A 32-bit dividend needs 2 or 3 mulu (38 + 2 a set bit) plus a correction
mulu. Divu: switch pass 420 of 2780, x1 refollow 420 of 2462; now 0, 280.
## Checks (final tree)
Deferred tunes, deferred.ymxr, cut cases, x1, x2, y1 to y6: -ticked and
-advance, PCREL and -abs, as before (05 fails at frame 13 in both).
cores473: compared 131, differing or failing 0. Style: 0 hits.
