Next task, in the same tree: the cases where the buffered core can play otherwise than the plain player, which decision 28 left open. The PR for 0.40.0 focuses on the buffered core playing as the plain player; this is its main part.

## Background
- $W/a28/notes.md, section "Open", lists five cases of decision 28 (a play call that performs a near event at once, up to G MFP cycles early). In short:
  1. A switch whose frame writes the effect's timer or vector after the test, or tests its halt: the installer's writes come at play, a restart comes up to G early, and the timer's later ticks move from the model's by as much. The rig ends the tune's run there and counts it.
  2. An arming of the same effect whose tail is ymxr_ptailn and whose count test finds the tick to come: its start at play through ymxr_pstart replaces the late routine on the vector, and the switch's writes at its tick are lost.
  3. A call that reaches the bound of 32 runs: the event is left to the tick, the runs' timeouts reach the running handler, and each run's tick plays a second time. It needs a timer whose period is under G / 32.
  4. A claim's restore or a copy from frame that writes an effect's vector in the frame of its switch's test is not marked by ENEAR, so the late routine would be replaced.
  5. Timer C and D's shared control register ($FFFA1D): a frame that writes Timer D's bits while Timer C's late routine is pending keeps C's old bits until C's tick. The rig compares the other timer's bits only.
- The runs so far met none of these. The tools write G 102, or 506 for a subtune that syncs a voice; the rig's `-near2048` widens the window.
- The model's reads: the probes p1 to p3 and p5 to p7 ($W/z2/tunes) have 250 reads each that the model answers otherwise than the timer, reads of an effect's select by the frame code before the frame writes it ($W/p3b/notes.md, "Reads the tools warn of"). Those probes still play as the plain player.

## What to do, in order
1. For each case 1 to 5, make a probe that reaches it (under $W/v40/tunes, as $W/p3b/probe/mkq.py and $W/z2/mkp.py make probes), at G 102, 506 and 2048. Run `-ticked -near<G>` with and without `-defer` and `-map`, with your rig change from the first task in place. Where the rig compares less than the plain player writes (case 5: both timers' bits of $FFFA1D; the vector and the timer registers where a case moves them), make it compare all of it, and say what it then allows that the near window requires: an event up to G MFP cycles early, as decision 28 defines.
2. For each case that departs from the plain player past what decision 28 allows, fix the core (68k/player) so it plays as the plain player, with the cost in cycles of the play call and the advance (`-map -split -j3` before and after) and in bytes. Where a case cannot come from a tune the tools write (case 3's period, for example, against the G the tools write), say so with the figures and leave a fix to the user's decision, with the fix's cost if you built it.
3. The reads of p1 to p3 and p5 to p7: find why the model answers them otherwise than the timer, and whether such a read can change what a frame writes in another tune; build a probe where it does if one exists. Report the rule that would make the model answer them as the timer, and its cost.

## Checks
- At the end of each case: the quick gate `sh $W/quick/quick.sh $W/v40/rigtools 3`, 0 cells failing.
- At the end: `mvn -q process-classes`, `mvn -q test -Dtest='BinariesTest,LinkTest,ReachTest,BufferedDocTest'`, and `sh $W/r3/cutbuf.sh $W/v40/rigtools` (32 cut, 0 failed) where you changed 68k/player.
- The 64 cores without the ring keep their bytes (the quick gate's static step compares them).

## Rules
The rules of your first brief apply: load, no git that writes, processes, house style, the tunes named. The other agent edits 68k/player/buffer.S (the model's routines ymxr_mat and ymxr_mnew and the start test) and TickModel in its copy; keep your edits to the late routines, the near test and the arming, and say in your notes which routines you changed, so the two merge. 68000 only; no divu or divs in hot code. rmac truncates a d8(An,Xn) displacement past 127 and a d16 of lea or pea past 32,767 without an error; the quick gate's far and displacement checks catch both.

## Report
Append to $W/v40/rigtools-notes.md a section for this task: each case, its probe, whether it departs from the plain player and by what, the fix, or why it has no fix, the costs, and the doc sentences that change (buffered.md, The ticks between the two calls; $W/a28/notes.md's "Open" as it then reads). Write $W/v40/rigtools.patch again. End with a short report.
