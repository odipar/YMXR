You are building the core part of YMXR 0.40.0 (odipar/YMXR#473, the buffered 68000 player): the decisions that pass 3b left, its cheaper start test, and the margin of the sync's writer. Release 0.39.0 is PR odipar/YMXR#475; its section "Left to a later version" lists this work.

## Background
- W=/Users/rapido/git/YMXR-473-work. $W/v40/base is the 0.39.0 tree (commit 508eeab of release-0.39.0, without target/), and $W/v40/core is your copy of it. Leave base/ unchanged and edit core/ only.
- **Pass 3b** made the model of the ticks (following) follow a row that changes a timer without a start, and the gap. Its rules, costs and the decisions it left are in $W/p3b/notes.md ("Decisions left", 1 to 6). The rig's model is TickModel in 68k/test/emu/test_ymxr.py; the core's is in 68k/player/buffer.S (ymxr_mat, ymxr_mnew and the routines near them).
- **Tunes.** The kit (doc/conformance/tunes), the eleven of ym/test, the fix set ($W/s4impl/fix), z1 to z4 ($W/rap/tunes/z), the probes p1 to p14 ($W/z2/tunes), q1 to q12 ($W/p3b/tunes, made by $W/p3b/probe/mkq.py). Make new probes the same way, under $W/v40/tunes.
- **The rig and the gate.** `TREE=$W/v40/core sh $W/s3/rig.sh ARGS` runs the rig of your tree. `sh $W/quick/quick.sh $W/v40/core 3` is the quick gate: static checks (the 160 cores against a reference, far references, pads, displacements, the table cut where the tree has the build's classes) and `-ticked` on the eight sets of `-abs`, `-map` and `-defer`, `-near2048` and `-advance -map -defer`. Its logs are in $W/quick/logs/core.

## What to do, in order
1. **The cheaper start test** (decision 5). Test the control byte first (`cmp.b #$E0,d2`, a start of $E0 or more skips the rest) and fold the tests into the tests the record has today, as decision 5 describes. $W/p3b/tmp/check.patch is a diff of the pass's tree while it had the test; use what is there. Target: four-timers about 16 cycles over 0.39.0's base at most, within decision 2's bound, and a row without a start of a timer the model does not follow at or below 0.38.0's cost.
2. **The sync's writer** (sync.S, ymxr_syncenv): `add.w #ymxr_pws-ymxr_pw,2(a2)` is 32,590 and 32,612 bytes in the cores with the deferred start and the lookup without callbacks, 155 bytes from the link's signed word. Use the two-word form of the cores with callbacks in every buffered core where the difference can pass 32,767, or a form whose immediates stay well within a signed word in every core. The 64 cores without the ring keep their bytes.
3. **A near halt at a row** (decision 1). Make a probe with G not 0 (`-near`) and a row of pass 3b whose timer halts within G after the row's play call, and check it with `-ticked -near102`, `-near506` and `-near2048`, with and without `-defer`. The model's reading at the row has to agree with the timer, which has one tick left there. Prefer the answer that follows the timer exactly; where that costs too much, the row leaves FX_MARK 0 with a test of WS_NEARH, so the frame's code reads the timer at play. Report which you built and why.
4. **The rows that stay unfollowed** (decisions 2, 3 and 6): the gap to a square or a source of one row (loop cell -1 or -2); a deferred start after a row of pass 3b, which needs an anchor out of the row's following; and a source with a marker before its last row. For each: a probe, a rule in the core and in TickModel, and `-ticked` with and without `-defer`, `-map` and `-near`. Where a rule costs more than it is worth (bytes, the advance's cycles), leave the row unfollowed and say so with figures.

Correctness first: every `-ticked` run plays as the plain player, every row of your probes is followed or reads the timer at play. Then the cost: for each step, the advance with `-map -split -j3` on the kit and ym/test before and after, on average and at most, as $W/p3b/notes.md tables it, and the bytes of each buffered core (`YMXR_FIXED` and the size). A difference of 100 cycles or less is not a finding; decision 2's bound and its tolerance (the larger of 100 cycles and 10% of the bound) are the limit.

The Java and Go tools model the ticks as the core does (src/main/java/org/ymxr/Ticked.java, go/sndh/ticked.go). Do not port your rules there: another agent ports them from your notes. List, for each rule, what changes in TickModel, precisely enough to port.

## Checks
- Spot checks while you work: the rig on the tunes a step concerns.
- At the end of each step: the quick gate on $W/v40/core, 0 cells failing, and `-ticked -map` and `-ticked -map -defer` on the fix set, z1 to z4 and the probes.
- At the end: `mvn -q process-classes` (assembles the cores into go/binaries/data), then `mvn -q test -Dtest='BinariesTest,LinkTest,ReachTest,BufferedDocTest'`, and `sh $W/r3/cutbuf.sh $W/v40/core`: 32 cut, 0 failed.
- Leave the docs (doc/) unchanged except the sentences that describe a rule you change; list those sentences in your notes.

## Rules
- **Load.** One heavy job at a time: a rig run, the quick gate or mvn. Use `-j3`. Another agent runs rigs at the same time. Do not start agents.
- **test_ymxr.py.** Another agent edits advance_tune and halted() in its copy; keep your rig edits to TickModel and the code it calls, so the two merge.
- **No git that writes** in any repository. Edit only inside $W/v40/core and $W/v40/tunes, and write your notes in $W/v40/core-notes.md.
- **68000 only**: no 68020 instruction or addressing mode. No divu or divs in the advance's loop or other hot code; a division at a row or a start is cold.
- **Processes.** Stop only processes you started, by id; no pkill. macOS has no `timeout`. Scripts start with `#!/bin/sh`. Use rm only on literal paths or `"${VAR:?}"`. In zsh an unquoted `$VAR` does not split into words: write `${=VAR}` or call the script with sh.
- **House style.** AGENTS.md and STRUCK.md, comments included: no em dashes, no struck words. `python3 $W/stylecheck.py $W/v40/base/STRUCK.md FILE` reports 0 hits for each file you change or write.
- **rmac** truncates a d8(An,Xn) displacement past 127 and a d16 of lea or pea past 32,767 without an error. The quick gate's far and displacement checks catch both; read them.

## Report
$W/v40/core.patch (`diff -ruN --exclude=target base core`, from $W/v40) and $W/v40/core-notes.md: each step, the probes, the rule in the core and in TickModel, the checks and their results, the cost tables before and after, the bytes, and the doc sentences that change. End with a short report.
