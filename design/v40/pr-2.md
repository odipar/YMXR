Part of #473, for 0.40.0: the cases where the buffered core can play otherwise than the core without the ring. A draft: decision 28's open cases follow in this branch.

## What changes what plays

Part 3 fixes a fault: a buffered core with the deferred start and the lookup wrote R8 0 from a tick where the plain player writes 7, on a probe of copy from frame beside a pending start. The other changes leave what a core writes as it was. The two rig changes are to what `-advance -defer` runs before a frame's code, and the three core changes are bytes and cycles of the advance.

## The rig

- **`-advance` with `-defer`.** The rig fires no tick under `-advance`, and before each frame it ran the installer of a pending switch and the stop of a timer the model has stopped on the core without the ring alone. The buffered core kept its timers as its frames left them, so the two cores wrote different bytes of `$FFFA1D`, the control register of Timers C and D: `counted.ymxr` in frame 6, `four-timers.ymxr` in frame 100. The rig now stops the buffered core's play call at the frame code and runs both there.
- **A deferred start on a stopped timer.** `TickModel` left a deferred start unfollowed where it begins at once, on a timer that is stopped. The rig then left the core's timer counting under `-advance`, and p11 of the probes failed `-advance -defer -map` in frame 2. `TickModel` now follows a deferred start of a source that plays once where its timer is stopped, as a start: its halt is in `start_halts`, and a recut moves it. With the ticks fired, p11 played as the plain player before and after, and its 1,000 starts and 1,000 halts are now compared.

## The core

- **A near halt at a row** (pass 3b, decision 1): the core is unchanged. At G 0 the model reads the timer counting at the row, its next tick 96 cycles past the play call. At G 102 to 2,048 the model counts the halt as that frame's, and a halt test at the head of the frame's code stops the timer before the row's writes, where the plain player plays the tick up to G later, as decision 1 defines. Six probes of the case play as the plain player under `-ticked` at G 102, 506 and 2,048, with and without `-defer` and `-map`.
- **The start test** (decision 5): at a start the advance tests the control byte before `FX_MARK`, and with the lookup one test of `FX_MARK` serves every row without a start. 14 to 320 bytes less in each buffered core.
- **The sync's writer:** every buffered core writes the call's displacement as two words from `ymxr_bbase`, each a signed word. 0.39.0 wrote one word, 32,590 or 32,612 in the cores with the deferred start and the lookup, within 155 of the word's limit. 6 bytes more in 28 cores, 20 cycles more at a sync's start.

| buffered cores | bytes against 0.39.0 |
|---|---|
| without the deferred start or the lookup | -8 |
| with the deferred start | -80 |
| with the lookup | -308 |
| with both | -314 |
| with both and callbacks | -320 |

The 64 cores without the ring are 0.39.0's, byte for byte.

## Part 3: an aim over a pending start

The aim of copy from frame points an effect's vector at a faster handler that writes the same registers and frame values. The plain player's aim (`ymxr_cxon`) leaves out an effect with a start pending; the buffered core's (`ymxr_bcxon`) did not test it. On a probe (copy from frame on Timer A, a new count that clears the anchor, then a deferred start of a loop) the model leaves the start pending at `$FE`, a tick performs it, and in frame 6 the buffered core aimed Timer A at its handler of copy from frame over the loop's handler: a tick wrote R8 0 where the plain player writes 7. `ymxr_bcxon` now tests `FX_PENDING` under `YMXR_DEFER`: 8 bytes more in each of the 8 buffered cores with the deferred start and the lookup, the advance the same on average over 56 tunes. The probe plays 13,500 ticks as the plain player.

Two rules of the rig's model come with it: a read of the select in the frame of a start the model has not read is the start's, which is the timer's (a probe of copy from frame failed in frame 0 without it); and the check of a switch's frame is left out where the model leaves the switch at `$FE`.

## Part 4: the aim of copy from frame as the plain player makes it

The plain player reads the effects' records again in each frame where a record has `FX_PENDING` set, from the arming to the effect's first row after the switch, and aims no effect in such a frame. The buffered core cleared its pending byte at the switch the model predicts, so it could aim an effect up to 4 frames sooner: the handler differed in 1,250 to 2,500 calls a run on probes of copy from frame beside a pending start, with the same writes. `WS_XPEND`, a spare byte of the ring's header, now has a bit for each such effect, and `ymxr_bcxon` returns before an aim in a frame with a bit set. The rig's copy check stays exact. 84 bytes more in each of the 8 buffered cores with the deferred start and the lookup; the advance's verdict against decision 2's bound is the same; the ticks of copy from frame cost what the plain player's cost.

## Found, not yet fixed: a remap after the halt of a start the model does not follow

A probe (u2) plays otherwise on the buffered core, on 0.39.0 and on this branch, with and without `-defer`: in frame 3 a tick writes R8 15 where the plain player writes 10. A start whose control byte is below `$E0` leaves the record unfollowed (`FX_MARK` 0), and its timer halts in frame 0. The remap of row 1 reads the record's select, still the start's 4, so the advance appends the move from the lookup's handler to the identity's (`ymxr_rmove`), and play makes it. The plain player reads the control register, finds the timer stopped, and records the new mapping alone. Row 2 restarts the timer, and the tick plays through the identity on the buffered core and through the lookup on the plain player. The tools warn of this tune: the read is one of the reads the model answers otherwise than the timer. A recut in its place (u1) writes as the plain player, since the recut's code tests the timer at play. The audit of every such read and the fix are to come.

## Decision 28's open cases

A probe of each puts a switch 96 MFP cycles past the play call of frame 2, within each G, and runs at G 102, 506 and 2,048, with and without `-defer`.

1. **A frame that writes the timer or the vector after the switch's test**, a stop among them: reached at each G. The restart comes up to G early, and the timer's later ticks move by as much, within G of the model's. The rig ends the run at that frame. By the code, a later switch of this kind restarts the timer at its call again, so the distance stays within G and does not add up; no run checks the frames after the switch, and that check is left out of this PR.
2. **An arming whose start at play replaces a late routine:** does not occur. In the frame of a switch's test, the running source's first tick that reads a row is more than G and the prescaler past the call, so the arming's tail is the one that keeps the late routine on the vector. The probes count 0 armings of the other tail.
3. **A call that reaches the bound of 32 runs:** needs a period under G / 32. At G 102 that is under the MFP's shortest, 4 MFP cycles. At G 506 it is 4 to 12 MFP cycles, under the 64 cycles of an interrupt's entry and `rte`, so the plain player loses those ticks as well. Only the rig's G 2,048 reaches it. The core is unchanged; a fix is left open.
4. **A claim's restore or a copy from frame that writes an effect's vector in the frame of its switch's test:** does not occur. A restore comes with a stop, and a start of copy from frame at once ends at `_rated`: both are case 1. A deferred start of copy from frame does not mark the frame, and the frame of a switch's test does not aim: its test sets `WS_CDIRTY` (`ymxr_mperf`), so that frame's aim only clears bit 7 of `ymxr_xnew`. Two probes at G 2,048 count 501 frames with a test and 500 aims each, and no aim falls in a frame that tests the same effect's switch; each plays as the plain player at every G. The probe's first failure was the model's, fixed in part 3.
5. **Timer D's bits of `$FFFFFA1D` written while Timer C's late routine is pending:** reached at each G. The frame keeps C's old select, and the late routine writes the new one at C's tick. The rig compared the register with C's bits left out; it now compares them with the register before the call (part 2). The probe passes at each G, with and without `-defer`.

## Checks

- The quick gate on part 1 (a5f6727): 0 of 10 cells failing; 32 cut, 0 failed; far 0 in 96 cores, the nearest 32,098; the 131 binaries without the ring as at 2628548 but the two `YMXR_prg` stubs, which differ in 0.39.0 as well.
- Part 4 (2cfa886): the quick gate on its tree, which equals this branch, 0 of 10 cells failing, 32 cut; `-ticked -map` with and without `-defer` on 56 tunes, 0 failing; `BinariesTest`, `LinkTest`, `ReachTest` and `BufferedDocTest`, 77 tests, 0 failures; on this branch, four probes of copy from frame under the exact check, 74,500 ticks, 0 failing.
- Part 3 (f02d05e): the quick gate on the core's tree, which equals this branch, 0 of 10 cells failing, 32 cut; `-ticked -map` with and without `-defer` on 56 tunes, 497,750 ticks, 0 failing; `BinariesTest`, `LinkTest`, `ReachTest` and `BufferedDocTest`, 77 tests, 0 failures; the probe of the fault on this branch, 13,500 ticks as the plain player.
- Part 2 (56866fe): the quick gate on the rig's tree, which is this branch but for the warning of `ymxr-prg`, 0 of 10 cells failing; the probe of case 5 on this branch at G 102, 506 with `-defer` and 2,048, 8 tests acting each, no failure.
- On the core's tree, which is this branch but for the rig's change: `-ticked -map` and `-ticked -map -defer` on the fix set, z1 to z4 and the probes, 56 tunes, play as the plain player; `-advance -map -defer` on the same, 0 failing lines; `cutbuf.sh` 32 cut, 0 failed; `BinariesTest`, `LinkTest`, `ReachTest` and `BufferedDocTest`, 77 tests, 0 failures.
- On the rig's tree: `-advance -defer` over 42 tunes, 42 pass (40 before); `-advance -defer -map` over 78, 77 pass (75 before), p11 the one left, which the model's change passes.
- The near sweep, `-ticked -map` at G 102, 506 and 2,048, with and without `-defer`, over 78 tunes (the kit, the fix set, z1 to z4 and the probes), on 0.39.0's player with this branch's rig: 78 of 78 pass in each of the six cells. At G 102 and 506, the G the tools write, no frame of these tunes has a near test. At G 2,048, 2,126 frames have one, and 1,500 events to come are performed at play, each with its late routine.
- `-map -split`: the advance 2,494 cycles on average over the kit and `ym/test`, 2,503 in 0.39.0; `four-timers` at its bound, 2,172 over at most; `preempt` 19 past its bound of 2,003, within the tolerance of 200.

## Still to come in this branch

- The remap of u2 above: the audit of every read of a select the advance can find stale, and the fix.
- The reads the model answers otherwise than the timer, on six probes: each is the read of a recut of a start the model has not read, whose select is the start's, at a timer that has halted. It decides no write: with a select other than 0 the recut appends its testing entry, which reads the timer at play and leaves a stopped timer as it is, as the plain player does. Six more probes of the path play as the plain player. Whether these reads leave the tools' warning waits for the fix of u2.
- The model's rule for p11 ported to `Ticked.java` and `ticked.go`; the near sweep again on this branch's player; `mvn -q test`; RELEASES.md and the version.

Left out: the rig's check of case 1 past the switch, the cost of the rows pass 3b leaves unfollowed (decisions 2, 3 and 6), the warning of `ymxr-prg` on an SNDH input, and the raster monitor's figures in performance.md, which go in a separate PR.

🤖 Generated with [Claude Code](https://claude.com/claude-code)
