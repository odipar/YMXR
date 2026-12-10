# Stage 4 of odipar/YMXR#473: the deferred start, and events near the start of a frame

On `buffered-473-wip` (46309af), the survey, g-measure.md and the designs of
3c and 3e. Times are MFP cycles, costs 68000 cycles, G the subtune's
(decision 12), 0 in the rig. S: the tools write a timer schedule for a hard
subtune; R: they reject the buffered core for it. In s4-design/,
tools/defer.py runs exact.py's test with following as in section 2 and
records each deferred start; tools/armcost.py counts the plain core.

## 1. What the advance needs

| the plain frame reads | where | the advance reads instead |
|---|---|---|
| the control register: a running timer arms, a stopped one starts | the arming (SPEC.md 4.3 step 3) | the select in the record, 0 from the frame after a halt |
| the vector against the armed handler | while a start is pending: a retune, stop, start or second deferred start, copy from frame, a sync's busy voices | the frame of the event below |
| the running handler, its shape, R and cut | the frames after the perform | the armed record, from that frame |

The event is the tick that reads the last row of the running cut, at FX_END
as in stage 3: with a start pending it performs it, and otherwise it halts a
source that plays once. At the arming the advance computes FX_END of the
running source, (L - p) T past FX_TICK, p the row that tick reads and L the
cut's last row (a `divu` and a `mulu`, once). In the frame whose play call
comes after FX_END the advance copies the armed record over the running one
as `ymxr_take` does (164 cycles in the plain core), aims the model's vector
at the armed bank, and sets the place: the first row of the start's cut with
bit 5, and otherwise L + 1 modulo R' (SPEC.md 4.8), with no read at play.
With bit 6 the timer restarts at the tick; otherwise the old count runs at
the new prescaler, then T' (the rig's MFP, and Hatari's where the old count
is the last start's, decision 9). The new source is followed from the tick,
and where it plays once its halt is the next event. Until then a stop or a
start at the frame writes the hooked word back, and a second deferred start
the installer's operands.

## 2. Which deferred starts are hard

Six kit tunes defer a start: cuts, deferred, mapped, sync, sync-copies and
sync-start-copies; the rig's `deferred()` builds 20 more. No real tune
defers one. The 26 have 86 deferred starts (67 performed at a tick, 6
dropped, 6 replaced, 6 on a stopped timer, 1 pending at the end) and 1,590
frame reads of a timer's select or vector.

| following | reads off the plain core's | performs at the tick predicted | hard tunes |
|---|---|---|---|
| pass 3a's rule: a start with bits 7, 6 and 5, a perform whose start sets bits 6 and 5 | 40 (cuts 4, deferred 2, sync 12, sync-copies 10, sync-start-copies 12) | 63 of 67 | 7: those 5, and 2 rig cases without bit 5 (a loop after a loop, a square after a square) |
| with the four rules below | 0 | 67 of 67, every followed tick within a cycle of the rig's | 0 |

The rules, at a row on a followed effect or at its event: (1) a select that
starts a timer the model has as stopped restarts it, a whole period on where
the counter was loaded (a halt at a tick, a count written while stopped,
init) and FX_LEFT periods on after a row's stop; (2) a count written to a
running timer sets T from its next tick, and a select equal to the running
one leaves the phase as it was; (3) a start with bit 5 at 0 places the
source at the followed place modulo R; (4) a perform continues the phase, as
in section 1.

Of the survey's other hard tunes, none of which defers, the 2 lookup
fixtures, V2, V4, V5 and V6 follow with the rules; V8 (a reset on the
running timer, then a start at the kept place) remains hard, 2 reads off,
14,152 from the halt. Choice 1: following with the rules, about 150 cycles
at a row's stop or select (an estimate), so the schedule or the rejection
reaches V8 alone; or pass 3a's rule, which adds the 5 kit tunes and 2 rig
cases.

## 3. Events near the start of a frame

Two points meet a play call: (i) the arming, where the last-row tick is
within G of its play call: from the play call to the perform, 176 in a rig
case (G 100), 328 in sync-copies (G 506, both armings), 496 in cuts (G 100),
then 2,240 on; (ii) a frame that reads the record after the event: in the 26
tunes the first comes 41,760 or more after the perform.

(ii) is decision 1. The advance counts an event within G of a reading
frame's start, either side, as before it, and the frame's code begins with
the call of a writer with the vector's address and the armed handler after
it (for a halt, the control register and the timer's bits). The writer
compares, and compares again with interrupts at the host's level up to a
count init writes from G (2G and a tick handler's 75, at 7.4 MFP cycles a
pass of `cmpa.l` and `dbeq`); past it, A: the hooked word back, then the
installer's count, vector and select, after a stop where the start sets bit
6. Where the play call runs in an MFP handler at or above the timer's level
(a Timer C host, an effect on D), the writer reads the in-service registers
at its entry and acts at once. A frame without such an event has no test.

(i) is choice 2. (a) After: a last-row tick within G of the arming's play
call counts as after the hook. The arming's writer reads at level 7 whether
the place has left the last row (for a source that plays once, whether the
timer halted), writes the hook where it has not, and performs the start as
the installer does where it has: the tick writes the last row as on the
plain player, and the start comes up to 2G after it, the restart moved by as
much, with no wait. (b) Before, as decision 1 reads: the writer waits for
the place to leave the last row and hooks, so the start comes a pass of the
running source later, and for a source that plays once becomes a start at
the frame. (a) is the design: on an ST it moves sync-copies' starts by up to
1,012, (b) by a pass. Its test adds the place's compare to the plain core's
level-7 read before the hook, about 40 cycles.

The test marks the frame; the play call counts each wait and each act past
the bound in two workspace bytes, which the rig reports as events moved. The
band is G, one T more where a start read the source's place at play until
that frame's report reaches the advance, and the frame length's error before
the first mean (3c section 3). Cost: about 60 cycles in a frame with a test,
and on an ST a wait of up to 2G, 6.5 G cycles (650 at G 100, 3,300 at 506).
An event falls near a reading frame with chance 2G over the frame's length:
0.4% at G 100, 2% at 506.

## 4. S and R

S. A scheduled effect runs no following (3e section 3). Bit 4 + e of the
column's byte is 1 where effect e's timer performs a pending start between
play calls r - 1 and r; the advance applies it before the halt of bit e,
since a halt follows a perform in one frame 8 times (cuts 4, sync-copies 2,
sync-start-copies 2). The correction's marks (3e section 6, not built) move
to a second column, whose bits 3 to 0 mark effect e's event within G and the
band of row r's play call, from which the advance writes the test of section
3. DTX packs both as runs of 0 between events. The tools model the deferred
start as the rig's Model and Timers do. The 68k at a perform bit: the
record's copy and the vector, about 200 cycles, over 3e's 54 and 15 to 18 a
frame.

R. The tools reject a subtune where a following answer is off at a read (the
exact test at L0, with the band), with one line in place of the line of bit
4 in stage5-design.md section 3: `subtune N changes a timer the buffered
player does not follow, and the buffered cores of this release do not play
it`. Lost with the rules: no kit tune and no rig case, V8 of the stage-3
variants. With pass 3a's rule: the 5 kit tunes, the 2 rig cases, the 2
lookup fixtures and V2, V4 to V6 and V8. No real tune.

S adds bits 7 to 4, a second column, the 68k's reads of both and the tools'
marks; R adds one rejection. With the rules both play every deferring tune
measured by following, and differ on V8 alone.

## 5. Cost against decision 2, and passes

The plain core's frames that arm a start cost 2,186 to 4,824 cycles,
`ymxr_arm` alone 176 (under a cut) to 838 (a square), and `ymxr_pend` with
`ymxr_take` 292 to 552 at the first row after a perform.

| where | operation | cycles (estimates) |
|---|---|---|
| advance, arming | the values `ymxr_arm` computes, and FX_END | the plain core's, and about 250 |
| advance, arming | the writer's call and values, about 40 bytes | about 150 |
| play, arming | the handler's operands as a start's writer, the installer's six, the level-7 test and the hook | about 350 |
| advance, the event | the record's copy and the new source's following | about 300, against the plain core's 292 to 552 |

At the smallest arming frame, 2,186, decision 2 leaves F + 40%, 1,244 with F
at 370, against about 750. A deferred start's values are a start's and about
20 bytes: `FRAME_MAX` about 628 in a `-defer` core and about 700 with the
lookup, which `-advance` measures.

Passes, with spot checks, and the full rig at the stage's end:

- 4a, the rig: bit 4 out of `BUFFERED_LATER`, the 16 `-defer` twins, FX_END
  against the rig's tick, defer.py's test under `-ticked`. Spot: deferred
  `-ticked -frames60`.
- 4b, the core: the rules (choice 1), the arming, the event, the writer.
  Spot: the 6 kit tunes and 4 rig cases (a loop after a loop, a square after
  a square, a second deferred start, a stop before the switch) `-ticked` at
  G 0; `-split` on deferred and cuts at their arming frames.
- 4c, near events: the test, the bound, the arming's test (choice 2), the
  in-service read. Spot: sync-copies under `-jitter` at G 506; a rig case
  with its reading row moved to within G of the perform.
- 4d, S: bits 7 to 4 and the second column; spot: V8 with a deferred start
  added, its columns from dtx-write. R: the rejection, at stage 5.
