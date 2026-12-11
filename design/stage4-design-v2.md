# Stage 4 of odipar/YMXR#473, second design: deferred starts, following

On 72be335 with fpass2.diff, in a copy since deleted. Following is the only
tick model (decisions 15, 17): stage4-design.md's schedule and rejection go,
its rules go into following's records. Times are MFP cycles, costs 68000
cycles; s4/dfr has defer2.py (RULES, FORCE) and forcecmp.py.

## 1. What a deferred start reads

| the plain frame reads | where | the buffered core |
|---|---|---|
| whether the timer counts | `ymxr_arm` | advance: FX_SELECT, 0 from FX_FHALT |
| a tick performed the start: the vector against FX_ARMED | `ymxr_pend` (`_pending`, `_drop`, `_retune`), `ymxr_arm` replacing, `ymxr_cread`, SKEEP, a recut, a remap | advance: FX_PF, the perform's frame (section 2); FX_PENDING $FF pending and 1 performed, a byte test for the compare |
| the running handler and its bank | the arming, a start with bit 5 at 0, a square's reset | advance: ymxr_brun and FX_BBANK, 0 at a start, the armed bank at the switch |
| R of the running source, L of its cut | the place L + 1 modulo R' | advance: the record |
| the word the hook replaces | the arming | play: the writer, into INST_BACKW and INST_BACKA |
| the source past its last row, or halted | the arming, level 7 | play: the writer's test (section 3) |

The tick's hook and installer are the plain core's. An arming emits `jsr
ymxr_parm(a4)`, a start's values for the bank FX_BBANK does not name at
FX_APLACE, the installer's count, select and skip word, the hook's address and
word, and the running handler's place operand and last row's place: one
level-7 window writes the handler, the installer and the hook, or the start as
the installer makes it where the source is past its last row. A replacement
uses a second entry, a drop `jsr ymxr_pdrop(a4)`. A perform emits no write:
the record's switch (`ymxr_take`) comes at the next row that reads it.

## 2. The four rules against following

defer2.py, the plain core under the rig's Timers, a pass and the loop:
reads where following answers otherwise. Following now is a start with bits
7, 6 and 5 (defer.py's STRICT also follows a perform with bits 6 and 5).

| tunes | reads | now | rule 4 | 1, 4 | 1, 3, 4 | 1 to 4 |
|---|---|---|---|---|---|---|
| cuts, deferred, sync, sync-copies, sync-start-copies | 1,109 | 40 | 0 | 0 | 0 | 0 |
| the rig's 20 deferred cases: performs at the predicted tick | 52 | 48 | 52 | 52 | 52 | 52 |
| 2 lookup fixtures, V2, V4, V5, V6, x2 | 91 | 14 | 14 | 4 | 0 | 0 |
| crafted-drifting | 6 | 1 | 1 | 1 | 1 | 0 |
| V8, crafted-gapped | 34 | 10 | 10 | 10 | 10 | 10 |

Mapped and 5 other sync tunes: 861 reads, 0 off; claims.ymxr's 20 are its
saves, read at play. forcecmp.py, 300 frames: under following now deferred's
chip writes differ in 54 frames (the dropped note); with rule 4 a read is
forced only in V8 (13) and crafted-gapped (74), whose writes equal run A's.

- Rule 4, in the 16 `-defer` cores. The record keeps an anchor: the frame
  of a start with bits 7, 6 and 5 of any source (EMARK in the loop branch
  too, n out of WS_NEXT and WS_LEFT, about 50 cycles), its first tick and
  row, cleared by a row that changes the timer without a start. The
  arming marks the record as EMARK does; the next advance computes D, the
  tick of the running cut's last row past the anchor (past a repeating
  source's first pass, a division by its loop's ticks times T), FX_PF by
  `ymxr_mfq`, and from D the armed source (T' after a tick with bit 6,
  else the old count at the new prescaler) and its halt: 600 to 1,000
  cycles (estimate). The perform is an event of WS_NEXT, a pass (about
  450) that sets FX_PENDING to 1 and moves the armed anchor in. Without an
  anchor, or with D past 2^32, the start stays pending: a warning.
- Rules 1 (FX_LEFT: a division at a row's stop, about 300) and 3 (the
  place modulo R', about 400) clear 14 warnings whose writes equal run A's;
  rule 2, crafted-drifting alone. Proposed: rule 4 alone.

## 3. Events near the start of a frame

As stage4-design.md section 3, choice (a) at the arming. A perform comes 176
to 590,848 after the arming's play call, within G in sync-copies (328, G 506);
a frame reads the record 41,760 or more after it. A frame with an event within
G begins with `jsr ymxr_pwait(a4)`, the vector's address and the armed
handler, or the control register and bits.

## 4. The reach of d16(a4), and FRAME_MAX

`d16(a4)` reaches furthest at the CX handlers' end. A probe, since deleted,
assembled the buffered map cores with YMXR_DEFER (the `.error` lifted, the
records 88 and 132 bytes, four branches written as words):

| core | PCREL | cb | perf | perf cb | -abs | cb | perf | perf cb |
|---|---|---|---|---|---|---|---|---|
| map | 27,068 | 27,392 | 27,328 | 27,682 | 26,368 | 26,692 | 26,628 | 26,982 |
| map, defer | 30,340 | 30,716 | 30,600 | 31,006 | 29,624 | 30,000 | 29,884 | 30,290 |

1,761 bytes remain at the least; 2c's cuts (about 600) and stage 4's code
(1,000 to 1,400) pass 32,767. Proposed: a4 32,768 bytes past the core's first
byte, the emitters' displacements less as much: `d16(a4)` spans 65,536 bytes,
at no cycle.

FRAME_MAX: the arming (88 bytes, `-abs` with the lookup) fits FX_LONGEST.
A drop adds `ymxr_pdrop` (10) and the near test (12): FX_LONGEST 118
without the lookup (548 to 636), with it 120 and 126 (832 to 880 PCREL, 856
to 904 `-abs`), before 2c's recut.

## 5. Cost against decision 2, and passes

F is 398 (`-split`, kit tunes and twins) and 358 over the twins below; a defer
core adds no work to a frame without code, so its F is its twin's. The twins
(`-split -map -abs`) and the estimate: an arming 300 in its frame (2,222 to
8,522 plain) and 600 to 1,000 in the next, a perform's pass 450:

| tune | margin avg, most | armings, performs, frames | stage 4 a frame |
|---|---|---|---|
| deferred | 165, 256 | 6, 4, 98 | about 100 |
| sync, sync-copies, sync-start-copies | 638 to 1,257, 969 to 2,385 | 2, 2, 34 to 50 | 70 to 100 |
| a loop after a loop (rig) | 111, 31 | 4, 4, 50 | about 140 |

The loop case, outside decision 2's tunes, comes within about 30 of F + 25%
either way; at most the pass follows the arming frame, deferred's largest.
Four-timers `-split -abs` is past F + 40% at most today: by 76, and 1 without
the lookup.

- 4a, the rig: bit 4 out of BUFFERED_LATER, the 16 `-defer` twins, FX_PF
  against the rig's perform. Spot: deferred `-advance`, `-ticked`.
- 4b, the core: the records (FX_SIZE 108 and 152), a4, rule 4, the arming,
  two writers. Spot: the 7 kit tunes that defer and 4 rig cases `-ticked`;
  `-split` on deferred, mapped and sync.
- 4c, near events: `ymxr_pwait` (C, then A past the bound), the arming's
  test. Spot: sync-copies `-jitter` at G 506. Then the full rig.

Questions: (1) rule 4 alone, or rules 1 and 3 too; (2) a4 moved, or the
plain `ymxr_arm` (988 bytes) left out of the defer cores; (3) the switch at
the next reading row, or at the perform's pass.

## Decided

Rule 4 alone: rules 1 and 3 clear only warnings where the chip writes
already match, which decision 17 accepts. a4 points 32,768 bytes past the
core's first byte in the buffered cores, so d16(a4) reaches 65,536
bytes. The record switches at the next row that reads it, as in the
plain frame.
