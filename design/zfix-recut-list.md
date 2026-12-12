# The failure of z2 and z3 on the core with the lookup and the deferred start

z2 and z3 fail the rig's `-ticked` run on the buffered core with the
lookup and the deferred start (`-map -defer`) and pass on the core with
the lookup alone (`-map`). base/ is the worktree with the 0.39.0 changes
so far, tree/ the same with the fix, and zfix.patch the change (`diff
-ruN --exclude=target base tree`: 68k/player/buffer.S).

The tools in this folder:

- rig.sh: the rig of a tree (TREE, default tree/), its temp files under
  tmp/.
- runs.sh: the correctness runs, one at a time, logs in logs/final.
- static.sh TREE TAG: cores473.sh, bvar.sh, reachall.sh, padall.sh and
  disp8all.sh, logs in logs/TAG-*.
- dump.py TREE EFFECTS FLAGS... TUNE: a rig run that prints the record
  of each effect named at the head of each advance (logs/dump-*.log).
- tools/disp8.py LISTING BINARY: each operand of the indexed modes
  d8(An,Xn) and d8(PC,Xn) of a listing, its displacement evaluated from
  the listing's equates and labels against the byte of its extension
  word in the binary; tools/disp8all.sh TREE runs it on the 64 cores of
  YMXR.S, plain and buffered, and the 32 buffered cores of YMXR_sndh.S.
- tools/same.sh A B: the 96 buffered cores of two trees, byte for byte.

## The cause

The core is wrong; the rig's model and the rules of decisions 17 to 19
are not at fault.

The list of the recuts (decision 18) has the frame of each entry after
the first as a nibble of FX_XDD and the cut of each entry as a byte of
FX_XC. ymxr_bxsel (a recut that joins the list) and ymxr_bxrun (a select
that joins it) write entry i, 1 to 6, with the indexed mode:
`FX_XC(a3,d0.w)` for the cut and XNIB's `FX_XDD(a3,d0.w)` for the
nibble, d0 the entry. The displacement of that mode is a signed byte,
-128 to 127. In the record of the buffered core with the lookup and the
deferred start FX_XDD is byte 172 and FX_XC byte 175; with the lookup
alone they are bytes 96 and 99. rmac assembles 172 and 175 as their low
bytes, $AC and $AF, without an error or a warning, so the core writes
-84 and -81 past a3, 256 bytes before the fields:

| listing of base, -defer-map | extension word | displacement |
|---|---|--:|
| ymxr_bxsel: `move.b FX_CUT(a3),FX_XC(a3,d0.w)` | $00AF | -81 |
| ymxr_bxsel, XNIB: `move.b d1,FX_XDD(a3,d0.w)` | $00AC | -84 |
| ymxr_bxsel, XNIB: `or.b d1,FX_XDD(a3,d0.w)` | $00AC | -84 |
| ymxr_bxrun: `move.b #XC_SELECT,FX_XC(a3,d0.w)` | $00AF | -81 |
| ymxr_bxrun, XNIB: `move.b d1,FX_XDD(a3,d0.w)` | $00AC | -84 |
| ymxr_bxrun, XNIB: `or.b d1,FX_XDD(a3,d0.w)` | $00AC | -84 |

The record is 188 bytes. An entry of effect 1, 2 or 3 writes its nibble
into bytes 104 to 106 of the record before it, FX_MARK, FX_Q and the
high byte of FX_T, and its cut into bytes 108 to 113, FX_FSTOP and the
first half of FX_FHALT. An entry of effect 0 writes into the workspace
at WS_FX - 84 to WS_FX - 75, the entries of sources 117 and 118 in
WS_WIDE. The first entry is written with a word displacement
(ymxr_bfol, and the start's list in ymxr_bxsel), at FX_XD and FX_XC. The
resolve (ymxr_bres) reads the list through `lea FX_XDD(a3),a5` and `lea
FX_XC(a3),a5`, a word displacement, so it reads each later entry as
init cleared it: cut 0, the source's rows 0 to R - 1, and 0 frames past
the entry before.

z2, effect 0 (logs/dump-z2-defer.log against logs/dump-z2-map.log): the
start in frame 0 is not read, frame 1's recut makes the start's list
with entry 0, cut 3, and frame 2's recut to cut 4 joins it as entry 1.
In the head of frame 3 the core with the lookup alone has FX_XC 03 04
and FX_XDD $10; the core with the deferred start has 03 00 and $00. The
remap of frame 3 resolves the list. With entry 1 read as cut 0 the
resolve computes J 15 and the halt in frame 13; with cut 4, J 9 and the
halt in frame 8, the rig's figures and the -map core's.

z3 (logs/dump-z3-defer.log against logs/dump-z3-map.log): in frame 2
the recuts of effects 0, 1 and 2 join their lists as entry 1. Effect
2's entry writes its nibble $10 into FX_MARK of effect 1 and its cut 8
into the first byte of effect 1's FX_FSTOP, and effect 1's entry writes
$10 and its cut 9 into effect 0's: in the head of frame 3 both records
have FX_MARK $10 and FX_FSTOP $09000000 and $08000000, where the -map
core has MARK_RECUTS and $FF000000. This is the mark $10 of the other
agent's dumps. With FX_MARK other than MARK_RECUTS, the core reads
effect 1's record as a record without a list: the start of frame 3
reads its select, 6, without a resolve, where the rig's timer has
stopped (the rig's warning), and the rig's check of the head's select
fails.

The check that finds it: tools/disp8.py reads 440 indexed operands in
the -defer-map core of base. The six above are the only ones out of
range, in each of the 24 buffered cores with the lookup and the
deferred start (logs/disp8-base.log); the other 136 cores have none.

0.38.0 (ddf8122, rel038/ as git archive writes it) has the same fault in
its list of four entries: ymxr_bfol's and ymxr_bxrun's
`FX_XC(a3,d0.w)` at 176 and ymxr_bxsel's and ymxr_bxrun's `move.w
d1,FX_XD(a3,d0.w)` at 168, in the same 24 cores (logs/disp8-rel038.log),
the eight `YMXR_sndh-*defer-map*-buf.bin` of the release among them.

## The fix

buffer.S: XC_FAR is 1 where the last entry of FX_XC is more than 127
bytes past the record's first byte, `(FX_XC+XN_MOST-1)>127`. There
ymxr_bxsel and ymxr_bxrun write a later entry with a3 at FX_XC:

    lea     FX_XC(a3),a3
    move.b  FX_CUT-FX_XC(a3),0(a3,d0.w)     ; ymxr_bxrun: #XC_SELECT
    XNIB    FX_XC                          ; FX_XDD-FX_XC(a3,d0.w), -3
    lea     -FX_XC(a3),a3

XNIB has the offset of a3 in the record as a parameter, 0 or FX_XC.
Where XC_FAR is 0 the instructions are as before.

Why it is exact:

- The cut goes to a3 + FX_XC + d0 and the nibble to a3 + FX_XDD + (d0 -
  1) / 2, the bytes the -map core writes and ymxr_bres reads.
  disp8.py reads the extension words: 0 and -3 (logs/disp8-tree.log, 0
  operands out of range in the 160 cores).
- `lea` leaves the condition codes as they are, and a3 is the record
  again before `addq.b #1,FX_XN(a3)`; the registers and the flags at
  each `rts` are as before.
- Every other buffered core is byte for byte as base (tools/same.sh, 96
  compared, logs/same.log): the 24 cores with the lookup and the
  deferred start differ, each 16 bytes larger. The plain cores are as at
  2628548 (cores473).
- The cost: two `lea`, 16 cycles, a recut or a select that joins a list
  on those 24 cores. z3 joins 2,500 recuts in 3,000 frames, about 13
  cycles a frame, below decision 21's 100.

## Checks

Static checks of tree/ (static.sh, logs/tree-*.log):

- cores473: 131 compared, 0 differing.
- bvar: 66 variants, 0 failing.
- reachall: no reference past 32,760 bytes.
- padall: padfar 0 in the 32 cores. The nearest is ymxr_banchor's call
  of ymxr_xrows in buf-defer-map-perf-cb, 32,138 bytes from its target,
  against 32,122 at base: the 16 bytes of the fix, 117 bytes to the
  limit of 32,255.
- disp8all: 160 cores, 0 operands out of range (base: the 24 cores with
  the lookup and the deferred start, six operands each).
- same.sh: 96 buffered cores, the 24 with the lookup and the deferred
  start differ from base, each 16 bytes larger.
- The patch adds no `divu` or `divs`.
- style: 0 hits on buffer.S and this file.

The rig runs (runs.sh and runs2.sh, logs in logs/final), one at a time.
The kit is the 29 tunes of tree/doc/conformance/tunes, of which the rig
leaves out wrong-version; the probes are p1 to p14 of z2/tunes, and the
fix set the 20 tunes of s4impl/fix.

| run | set | base | tree |
|---|---|---|---|
| `-map -defer -ticked` | z1 to z4 | z2 and z3 fail | 4 pass |
| `-map -defer -ticked` | the probes | 14 pass | the log of base |
| `-map -defer -ticked` | the fix set | 20 pass | the log of base |
| `-map -defer -ticked` | the kit | 28 pass | the log of base |
| `-map -ticked` | z1 to z4 | 4 pass | the log of base |
| `-map -ticked` | the probes | 14 pass | the log of base |
| `-map -ticked` | the fix set | 20 pass | the log of base |
| `-map -ticked` | the kit | 28 pass | the log of base |
| `-map -ticked -near2048` | the fix set | m5/near.log | the log of m5 |
| `-map -advance` | the kit | m5/adv.log | the log of m5 |

"The log of base" is the same file, byte for byte. On tree each set's
`-map -defer -ticked` log is also the same file as its `-map -ticked`
log, z1 to z4 included: each count of the model on the core with the
deferred start is now the count on the core with the lookup alone.

## Other tunes

Across the four sets, z2 and z3 are the only tunes that fail on `-map
-defer` and pass on `-map`, at base; on tree none fails. The fault
reaches more tunes than the two that fail. A dump of base's -defer core
(logs/dump-*-defer.log, 12 frames each) shows a second entry lost, its
cut and nibble 0, in z1 and z4 and in the probes p1, p4, p5 and p6; the
kit and the fix set resolve no list (0 selects of a resolve). They pass
for three reasons:

- a joined recut's writer reads the timer at play (decision 18), so the
  frame's writes to the chip do not depend on the list;
- the stray bytes land where no source of theirs is: an entry of effect
  0 writes into WS_WIDE past the sources these tunes have, and an entry
  of effect 2 or 3 into a record that runs no source, whose FX_MARK
  becomes $10 or $11 (effect 1 of z1 and p6, effect 2 of z4);
- no head of theirs in those frames has FX_MARK 3, the state in which
  the rig reads a resolve against its refollow.

A comparison of the list's bytes with the core with the lookup alone
finds the lost entries in these tunes (the dumps), and disp8all.sh finds
the fault in the cores; the rig has neither, and disp8all.sh is in
tools/.

## The docs on main

- BINARIES.md 2.1: "`YMXR_sndh-defer-map-buf.bin` 14,218 bytes larger
  than `YMXR_sndh-defer-map.bin`". base has 15,264 (62,474 against
  47,210); with the fix 15,280.
- go/binaries/data on main: the eight `YMXR_sndh-*defer-map*-buf.bin`
  and their `.pieces`, which the build writes, are 16 bytes larger.
- RELEASES.md, 0.39.0, a sentence of the release:

  > In 0.38.0 the eight buffered cores with the lookup and the deferred
  > start wrote the later entries of a list of recuts 256 bytes before
  > the list, into the record of the effect before or the table of
  > sources of several columns: rmac assembled the displacement, past
  > 127, as its low byte. A resolve then read those entries as init
  > cleared them, and on two test tunes the model's halt or select
  > differed from the timers'. With the fix those cores are 16 bytes
  > larger.

No other sentence of the docs on main changes: buffered.md and tools.md
describe the rig's checks and the model, not the encoding of the list.
