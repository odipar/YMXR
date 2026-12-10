# Review 3 of #473 stage 3: lazy halts, and subtunes

Copy: `review3/tree`, 863cb31 with YMXR.S and the rig of 4089b32 (same
68k/player). Tools, logs and tunes under `review3/{tools,logs,tunes}`.

## Risk 1: lazy halts and stops

Verdict: the claim is true. With WS_SKIP set, every read of a tracked
FX_SELECT comes after the row's call of ymxr_msome<e> or ymxr_mcount<e>,
and both run ymxr_mhalt first.

| read | where | before the effect's next row? |
|---|---|---|
| _remap `move.b FX_SELECT(a3),d0`, _rrun, ymxr_remap/ymxr_rmove (d0) | effect.S, lookup_remap.S | no: only reached from _some, whose first instruction is the call of ymxr_msome<e>; a row with the mapping column alone runs the halt (`FX_ST` 1) |
| _rmk `move.b \fx+FX_SELECT(a0),d3` | effect.S | no: same path |
| ymxr_brun, ymxr_kindof, FX_BSEL/FX_BLOOK, _place, ymxr_erow/elrow | buffer.S, lookup_kinds.S | not derived from the select: a halt leaves the vector and the handler |
| shared control register: _sel's `ECALL ymxr_pcd`, ESTOP's andi | effect.S, emits.S | no read of the record: ymxr_pcd reads TCDCR at play, ESTOP is a constant mask |
| SBUSY `move.b \fx+FX_SELECT(a0)` and ymxr_ssel `tst.b FX_SELECT(a3)` | sync.S | yes, any effect's, at the register steps; only in a tune that syncs, where WS_SKIP is clear and the pass halts at the frame of the event; sync code and WS_SKIP both follow TF_SYNC bit 7 of the subtune at each init |
| claim run (ymxr_clrun): a claim writes FX_SELECT 0, a restore leaves it as it is; ymxr_bclaim at play reads the MFP; SELMASK/SELBUSY read BF_CLAIMS | play.S, buffer.S | writes alone; an effect claims only its timer (SPEC.md 2.3) |
| pass `.marked` `and.b FX_SELECT(a2),d0` | buffer.S | no: in a tracked tune ymxr_mtfx sends only an effect with FX_TRK clear there, whose select is current; `.track` writes FX_SELECT |
| cut.S:1133, deferred.S:351, copy from frame | | tunes that cut, defer or copy are untracked (ymxr_mscan, $D0) |
| init; play-call code emitted from the record | init.S, effect.S | records cleared at init; emitted values are FX_TARGET, FX_FIRST, FX_LEVEL, the row's select |

`tools/stale.py`, -ticked with a read hook on each FX_SELECT: a read is
stale where the record is tracked, FX_ST 1, R = RR and FX_END is before the
frame's play call. It counts the frames where the WS_SKIP allowance flips
the compared select (both runs); NOALLOW=1 drops the allowance.

- pass tunes, -map: V1 to V8, fixture1, fixture2: `10 tunes ... FX_SELECT reads 725, stale 0`, allowance hides 1862 frames
- gap tune: `FX_SELECT reads 0, stale 0`, hides 54 frames (7-12, 20-24, 31...)
- NOALLOW=1: gap `frame 7, effect 0: the model's select 4, and the timer's 0`; V2 frame 2, V4 frame 3, fixture2 frame 2 the same
- built here (tools/mktunes.py, edited as mkvar.py edits):
  - L1 `lazy-l1-c-and-d`: D's fall halts, C's selects, a reset and a stop on TCDCR, then D's select alone: `1 tunes, 0 left out, 2064 ticks ... FX_SELECT reads 0, stale 0`, hides 200 frames; -abs the same
  - L2 `lazy-l2-lookup-after-the-halt`, L3 `lazy-l3-c-and-d-through-the-lookup` (-map): after each halt a remap alone, a reset with a remap (_rmk, row 14 edited), a remap to the identity; L3 puts D's remap in C's select row: `2 tunes, 0 left out, 3804 ticks ... FX_SELECT reads 120, stale 0`, hides 354 frames
  - S1, S2 `lazy-s1/s2-sync-starts-*` (sync-starts with B's starts at control $C1): WS_SKIP clear, B tracked: `2 tunes, 0 left out, 43380 ticks ... 40780 syncs ... FX_SELECT reads 116, stale 0`, hides 0
- negative control, ymxr_msome's `bsr.w ymxr_mhalt` made two nops: `stale read: L2 frame 6 effect 0 at ymxr_tick0_remap+6, select 4`, L3 frame 10 the same; the runs fail first at frames 36 and 12 on the model's halt, not on a write.

Notes. A stale select at _remap writes a page byte or moves a handler,
which reaches the chip only at a later tick, so -ticked alone does not test
the claim; the read hook of stale.py (about 20 lines) would make it a check
of TickModel. Residual, not run: a restore or a claim leaves FX_ST 1; the
fill of tools.md 4.8 restores only after a Stop (FX_ST 3), but an explicit
list that restores a counting tracked timer leaves the model's ticks wrong.

## Risk 2: subtunes

Bug. ymxr_mscan writes `bsr.w ymxr_msome<e>` over the opcode of the read of
the control column (c_16, c_20, c_24, c_28), and it stays there. The
next init's site loop (ymxr_col) reads that opcode, $6100, as a move into
d1 and writes `move.b d16(a1),d1`; ymxr_mscan then copies that read into
ymxr_ms<e>c. Either way d2, the control byte, is not read: every init after
the init of a tracked tune, the same subtune included, plays the effect's
control column wrong. `tools/probe.py`, effect 0's site after each init:

    assembled: c_16 1429 ms0c 1429
    init 1 gap         : c_16 6100 ms0c 1429
    init 2 four-timers : c_16 1229 ms0c 1429
    init 3 gap         : c_16 6100 ms0c 1229

A -map core of the rig passes, since ymxr_copyinit writes $1429 at SOME_AT
on every init; a linked -map player of a song without copy from frame
leaves copy_1 out and fails as the others (from LINKER's pieces, not run).

Fix, `review3.diff` (24 lines added): ymxr_mfix in buffer.S writes $1429
at each linked effect's site before the site loop, called from YMXR_init
after ymxr_syncfix, as syncfix and copyinit put back their sites. Plain
cores byte for byte as before; buffered cores 48 bytes larger; the reach
assertion of 4089b32's buffered_builds passes under -map.

`tools/multi.py`: plain and buffered core in separate machines, each
inited per subtune (stop, then init), every play call and tick compared as
-ticked does. A pass reads `3:gap-a-fall-started-at-the-loop-s rate 50
tracked T--- skip 255 L 49152: 40 frames and 233 ticks as the plain
player`.

| sequence | snapshot | fixed |
|---|---|---|
| gap 40, four-timers (60 Hz) 40, gap 40 | 2: `frame 2: ... (4294965785, 0) ... against ... (4294965791, 100)` | 3 pass |
| gap, gap (init again) | 2: frame 0 | pass |
| four-timers, gap, four-timers | 3: frame 2 | pass |
| same, init without stop | 2: frame 2 | pass |
| -abs gap, four-timers, gap | 2: frame 2 | pass |
| -map fixture2, four-timers, fixture2 | pass | pass |
| rate60-gap, rate25-four-timers, rate60-gap | 2: frame 2 | pass, L 40960, 98304 |
| rate200-gap, rate70-four-timers, rate25-gap, rate200-gap | 2: frame 2 | pass, L 12288, 35108 |
| rate70-gap, gap, rate25-gap, rate70-gap | 2: frame 0 | pass |
| gap, S1 (sync, tracked, WS_SKIP 0), L1, sync-starts, gap | 2: frame 1 | 5 pass |

(a) Sites: ymxr_mfx, ymxr_mrel and each _cnt store are written both ways
on every init, the sync's sites follow TF_SYNC; the control column's read
was the one patch left from the subtune before.
(b) Fields: init clears each record whole (FX_MODEL in FX_SIZE); minit sets
WS_L, WS_LF, WS_LW, WS_NEXT, WS_NF, WS_LEFT, WS_EARLY; .patch sets WS_SKIP
and FX_TRK; ymxr_bring sets BF_CLAIMS and clears BF_ENDED.
(c) Ring: ymxr_bring clears both indices and busy on every init.
(d) L per subtune from TF_RATE (the L column above). Decision 11's frame
length is not in the code: the header is the 16 bytes of 0.33.0 and minit
reads TF_RATE alone. G of decision 12 is stage 4's.

Rig coverage: no buffered core runs over a subtune change. buffered_pair
inits once; patched_code_follows_the_subtune and switches run the linked
SNDH cores alone. Its comparison (the code after init a then b against b
alone) on a buffered core would find c_16 at once.
