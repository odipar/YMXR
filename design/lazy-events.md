# Reads at play and a lazy resolve for every event of following (#473)

Decision 18's method for the deferred start and the followed start,
measured in R = scratchpad/lazy (f30f521 and 0243bd7 with the cost study;
R/tools, R/logs). Over is buffered less plain; decision 2 allows F + 25 %
of the plain average and F + 40 % of its heaviest frame at most.

## One record, one resolve

A read that sets only the frame's writes moves to play and reads the
vector, the control register or the chip, as the plain frame reads them.
A read that sets later frames stays in the model: the advance appends the
event, and ymxr_bres computes the state at the first read. The record is
the list of the decision 18 build (scratchpad/rap):

- The head is the phase: rule 4's anchor (FX_AS, FX_AO, FX_AR) in the
  defer cores, FX_FSTART = s + 1 and P0 in the others. The defer layouts
  gain FX_XD, FX_XC and FX_XN, 16 bytes a record.
- An entry is a frame in FX_XD and a kind in FX_XC: a cut, XC_SELECT, or
  XC_ARM ($FE), an arming whose values are in the armed mirror. A
  followed start writes the head, FX_MARK MARK_RECUTS and FX_XN 0.
- ymxr_bres walks the entries: a cut moves the halt; XC_ARM runs ymxr_mpf
  on this record and, where FX_PF <= n, the switch without the halt, and
  the armed start's anchor becomes the head. The halt of a source that
  plays once comes last, from the final head.

## 1. The deferred start

| Read | Sets | Today | Design |
|---|---|---|---|
| vector against armed (replacement) | the frame's hook | model | play, at level 7 |
| select of the timer (start at frame) | the frame's start | model | play, 4c (i)(a), 40 cycles |
| performed or not, at a start or stop row | the frame's hook | model | play; the row replaces the list |
| copy from frame, sync's row length | the frame's values | FX_ASEL, FX_PENDING | play, vector against armed |
| recut or remap while pending | the window's handler | ymxr_mpf twice a recut | play; a cut entry |
| FX_PF, the switch, a retune while pending | later frames | passes after the arming and of FX_PF | resolve |
| the halt after the switch | later frames | switch pass, 430, and an event pass | resolve at a read |

A lazy switch fails the at-most bound: the next arming is its first read,
and without the model an arming frame is the heaviest in 14 of the 15
cases measured (lzd-*.log). The switch resolves at a read or in the
next advance whose frame has no arming, start or recut, one entry an
advance: the frame of today's pass, less the scan. A second arming before
it compares the first's switch tick, AO + J T, with its play call,
(a - AS) L: two products, about 250 cycles against 830. The halt stays
lazy. Decision 1 remains 4c (i)(a) at the arming, and the C and A test
where a resolve sets a frame's writes within G of a tick; frames between
the arming and the resolve read the vector at play and need no wait.

| Case, 0243bd7, 300 frames | Armings | Model a frame | Over avg, allowed | Over most, allowed |
|---|---|---|---|---|
| a-fall-after-a-loop | 13 | 125 to 80 | 573 to 527, 633 | 1340 to 1380, 1515 |
| a-second-deferred-start-before-the-switch | 26 | 107 to 80 | 574 to 547, 651 | 2284 to 1242, 1581 |
| a-square-after-a-fall | 13 | 136 to 73 | 585 to 522, 633 | 2326 to 1388, 1521 |
| a-start-before-the-switch | 13 | 81 to 6 | 568 to 493, 641 | 1946 to 1372, 1529 |
| two-timers-one-deferred-start-each | 26 | 273 to 172 | 772 to 671, 702 | 1864 to 774, 1950 |

A deferred start costs a switch pass, 1,422 to 2,394 (a scan 480 to 550,
ymxr_mpf 630 to 810, ymxr_mperf 490 to 920), and a halt pass, 450 to
1,180; the design keeps ymxr_mpf and ymxr_mperf and adds 140 an arming.
Design most: the heaviest frame less its model, plus 40 an arming.

- sync-copies, -map -ticked, frame 12: the buffered ymxr_sfirst (sync.S
  near line 1545, f30f521) writes the row's length after a start alone;
  the plain one near line 1654, the reference, also while a start is
  pending. A probe in R/tree4 tests the model's FX_PENDING there:
  sync-copies passes, PCREL and -abs, but sync-starts fails, an advance
  reading timer D's vector ($110); a copy with the same code shift and
  no test (R/tree5) passes it (logs/sc-*.log). The model's value at the
  advance is the wrong read; the design reads it at play.
- The cut tunes' frame 3, 14,248 and 13,584 over (allowed 5,287 and
  4,660): ymxr_mpf runs six times, twice in the pass after two armings,
  four times from ymxr_bxrecut. It, ymxr_mq, ymxr_mtimes, ymxr_mmul and
  ymxr_mend make about 10,100 of the over, the recut windows and writers
  about 4,100 (logs/cutattr.log). With cut entries frame 3 is about
  4,400 and 3,550 over, within; the averages, 1,740 and 1,629 against
  1,069 and 1,040, fall by about 400 and stay over.

## 2. The start of a followed source that plays once

EMARK writes the head instead of adding 2 to WS_LEFT, 66 cycles more. A
read of the model tests FX_MARK, 20 cycles, and resolves: one start's
pass plus 90. Select alone and count alone resolve before they write.

| Tune, -abs | Followed starts | Resolves | Model a frame | Over avg, allowed | Over most, allowed |
|---|---|---|---|---|---|
| Dopaminehufter, -map, 9,954 frames | 792 | 34 | 97 | 729 to 646, 920 | 1508 to 1596, 2565 |
| Hydrophobic Sealant; square-sync, -map | 0 | 0 | 0 | 638, 914; 454, 1130 | 820, 2600; 1734, 4034 |
| four-timers and V9, 400 | 10 | 0, 1 | 33 | 488 to 456, 835 | 2072 to 2138, 2133 |
| V1 to V8, -map, 400 | 118 | 0 to 17 | 121 | 710 to 757, less 54 to 95; 749 to 763 | 1106 to 1192, 1884 |

758 of the 792 starts end unread, 388 at another start, 370 at a stop or
claim; the 34 resolves are 27 count alone, 4 `_rmk` and 3 remaps. V5 and
V8 are 1 and 0 under their average PCREL today. four-timers -abs ends 5
over its most: the write of FX_FROM, 28 of the 66, is needed only where
a start leaves FX_MARK as it is.

Decision 13 still works: the report reads place and count at play from
the followed timers (FX_MARK nonzero, or XC_ARM of a source that plays
once) and the head, not the halt; the resolve reads L later than today's
pass, and a report past the last row ends the record without a division.

Item 3, two starts in a frame, the halt pass and the .off test: all three
go. Starts write a head each (Dopaminehufter: 8 two-start passes at
1,718, 76 with an event at 1,053). A resolved halt is a compare at the
read, n >= FX_FHALT (570 event passes at 480). The .off test, 42 cycles
a followed record a pass, runs once in ymxr_bres.

## What the design bends

The issue's reads table: the rows above move to play. Decision 18 gains
XC_ARM and an empty list; decision 13 a wider report set. Rule 4: FX_PF
as today, computed at a read or the next advance with room, the switch at
the next row that reads it (stage 4's design). Decisions 8 and 10: the
halt is no event; the per-frame test remains. Decision 1: as above.

## Build plan

1. The list in the defer layouts, XC_ARM, an empty list. Check: cores
   assemble, conformance -ticked as before.
2. EMARK writes the head; mfol, mone, mlater and the scan's start paths
   go; readers call ymxr_bres. Check: -ticked and lz.py on four-timers,
   V1 to V9, Dopaminehufter -abs, square-sync, Hydrophobic Sealant.
3. Frame-only reads to play: sync's first words, copy from frame,
   replacement. Check: sync-copies, sync-start-copies -map -ticked.
4. The switch on one record, the compare at a second arming, cut entries
   while pending. Check: s4impl/fix's 20 cases and the four cut tunes.
5. Decision 1 at the resolve and 4c (i)(a). Check: the near-start cases.
6. The rig: TickModel checks resolved records alone; the switch check
   compares FX_PF with the plain core's switch at the resolve; a read of
   the model finds a resolved record (lz.py's test). Then the full rig.

## Summary

Frame-only reads move to play; the rest append to decision 18's list for
ymxr_bres. The halt is lazy (758 of 792 Dopaminehufter starts end
unread); the deferred switch resolves in the next advance with room,
since its first read, the next arming, is the heaviest frame. sync-copies
needs the plain's pending test, read at play.
