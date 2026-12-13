You are building the rig and tools part of YMXR 0.40.0 (odipar/YMXR#473, the buffered 68000 player): the rig's `-advance` with the deferred start, and the warning of the ticks for a program around an SNDH file. Release 0.39.0 is PR odipar/YMXR#475; its section "Left to a later version" lists this work.

## Background
- W=/Users/rapido/git/YMXR-473-work. $W/v40/base is the 0.39.0 tree (commit 508eeab of release-0.39.0, without target/), and $W/v40/rigtools is your copy of it. Leave base/ unchanged and edit rigtools/ only.
- **The rig's `-advance`** (advance_tune in 68k/test/emu/test_ymxr.py) runs the buffered core and the core without the ring frame by frame and fires no tick. With `-defer`, halted() runs the installer of a start the plain core has pending, through a spare vector, where the model makes the switch, and stops a timer the model has stopped. It does neither for the buffered core: the buffered core's late routine (ymxr_late0 to ymxr_late3 in 68k/player/buffer.S), which a tick runs, does not run. So `TREE=$W/v40/rigtools sh $W/s3/rig.sh -advance -defer doc/conformance/tunes/counted.ymxr` fails at frame 6: the buffered core writes Timer C and D's control register with Timer D's select 0, where the plain core writes 6. Under `-ticked -defer`, with and without `-map` and `-abs`, the same tune plays its 211,814 ticks as the plain player, and 0.38.0's rig fails `-advance -defer` the same way.
- **The warning of the ticks** (doc/tools.md 12.5, decision 30): ymxr-sndh, ymxs-to-sndh, ymxr-prg and ymxs-to-prg run each subtune on a model of the ticks (src/main/java/org/ymxr/Ticked.java, go/sndh/ticked.go) and warn of reads the model answers otherwise than the timers. tools.md 13.1: "A program around an SNDH file has no warning: the tool that wrote the file warns at L0." A program plays at the stub's L (the VBL's 49,100.24 MFP cycles, or Timer C's), not at L0, so its reads can differ.

## What to do, in order
1. **The rig.** Make `-advance` with `-defer` run what a tick runs on the buffered core where it runs the plain core's installer, so both cores' timers are as a tick leaves them before each play call. Then `-advance -defer` and `-advance -defer -map`, with and without `-abs`, `-perf` and `-callbacks`, pass on counted.ymxr. Run them on the kit, the fix set ($W/s4impl/fix), z1 to z4 ($W/rap/tunes/z) and the probes ($W/z2/tunes, $W/p3b/tunes). For each other failure, find whether the core or the rig is at fault, with `-ticked` on the same tune and core as the reference. Report a fault of the core with the frame, the writes and the routine; do not change 68k/player.
2. **The warning for a program around an SNDH file.** In ymxr-prg, Java and Go alike, run the model of 12.5 on each subtune of an SNDH file of ymxr-sndh at the L of the program (13.1), and warn as for tune files. Find first whether the file has what the model needs (the tune's rows, the claims, the core and its options); where it does not, report what is missing and stop this step. Update tools.md 13.1, the help text of ymxr-prg, and the tests (TickedTest, the Java tests that call Prg, go/sndh's tests), with a fixture where the warning differs between L0 and the program's L if the kit or the probes have one.

## Checks
- Spot checks while you work: the rig on the tunes a step concerns; `go test ./...` in go/.
- At the end: the quick gate `sh $W/quick/quick.sh $W/v40/rigtools 3`, 0 cells failing (logs in $W/quick/logs/rigtools); `go test ./...`, `go vet ./...` and `gofmt -l .`; `mvn -q test -Dtest='TickedTest,ParityTest,SlotTest'` and the test classes that call Prg, then `mvn -q test` once without DTX_WRITE.

## Rules
- **Load.** One heavy job at a time: a rig run, the quick gate or mvn. Use `-j3`. Another agent runs rigs at the same time. Do not start agents.
- **test_ymxr.py.** Another agent edits TickModel in its copy; keep your rig edits to advance_tune, halted() and the helpers they call, so the two merge.
- **No git that writes** in any repository. Edit only inside $W/v40/rigtools, and write your notes in $W/v40/rigtools-notes.md.
- **Processes.** Stop only processes you started, by id; no pkill. macOS has no `timeout`. Scripts start with `#!/bin/sh`. Use rm only on literal paths or `"${VAR:?}"`. In zsh an unquoted `$VAR` does not split into words: write `${=VAR}` or call the script with sh.
- **House style.** AGENTS.md and STRUCK.md, comments, help texts and test names included: no em dashes, no struck words. `python3 $W/stylecheck.py $W/v40/base/STRUCK.md FILE` reports 0 hits for each file you change or write.
- Songs outside the repository are not part of this work: use only the tunes named above.

## Report
$W/v40/rigtools.patch (`diff -ruN --exclude=target base rigtools`, from $W/v40) and $W/v40/rigtools-notes.md: the rig's change and the runs before and after, each other failure and its cause, the warning's change and its tests, and the doc sentences that change. End with a short report.
