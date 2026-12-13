Part of #473, for 0.40.0: the cases where the buffered core can play otherwise than the core without the ring. A draft: decision 28's open cases follow in this branch.

## What changes what plays

No change here changes what a core writes. The two rig changes are to what `-advance -defer` runs before a frame's code, and the three core changes are bytes and cycles of the advance.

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

## Checks

- The quick gate on this branch (a5f6727): 0 of 10 cells failing; 32 cut, 0 failed; far 0 in 96 cores, the nearest 32,098; the 131 binaries without the ring as at 2628548 but the two `YMXR_prg` stubs, which differ in 0.39.0 as well.
- On the core's tree, which is this branch but for the rig's change: `-ticked -map` and `-ticked -map -defer` on the fix set, z1 to z4 and the probes, 56 tunes, play as the plain player; `-advance -map -defer` on the same, 0 failing lines; `cutbuf.sh` 32 cut, 0 failed; `BinariesTest`, `LinkTest`, `ReachTest` and `BufferedDocTest`, 77 tests, 0 failures.
- On the rig's tree: `-advance -defer` over 42 tunes, 42 pass (40 before); `-advance -defer -map` over 78, 77 pass (75 before), p11 the one left, which the model's change passes.
- The near sweep, `-ticked -map` at G 102, 506 and 2,048, with and without `-defer`, over 78 tunes (the kit, the fix set, z1 to z4 and the probes), on 0.39.0's player with this branch's rig: 78 of 78 pass in each of the six cells. At G 102 and 506, the G the tools write, no frame of these tunes has a near test. At G 2,048, 2,126 frames have one, and 1,500 events to come are performed at play, each with its late routine.
- `-map -split`: the advance 2,494 cycles on average over the kit and `ym/test`, 2,503 in 0.39.0; `four-timers` at its bound, 2,172 over at most; `preempt` 19 past its bound of 2,003, within the tolerance of 200.

## Still to come in this branch

- Decision 28's open cases: a switch whose frame writes the timer or the vector after the test; an arming whose start at play replaces a late routine; a call that reaches the bound of 32 runs; a claim's restore or a copy from frame that writes the vector of an effect in the frame of its switch's test; and a write of Timer D's bits of `$FFFA1D` while Timer C's late routine is pending. A probe of each at G 102, 506 and 2,048, the rig comparing every bit the plain player writes, and a fix where one departs.
- The reads the model answers otherwise than the timer, on six probes, and whether one can change a frame's writes.
- The near sweep again on this branch's player, at the end.
- The model's change ported to `Ticked.java` and `ticked.go`; RELEASES.md and the version.

Left out: the cost of the rows pass 3b leaves unfollowed (decisions 2, 3 and 6), the warning of `ymxr-prg` on an SNDH input, and the raster monitor's figures in performance.md, which go in a separate PR.

🤖 Generated with [Claude Code](https://claude.com/claude-code)
