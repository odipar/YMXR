# What following alone sounds like on the hard subtunes (odipar/YMXR#473)

`buffered-473-wip` (46309af) in `tree/`, the prebuilt `target/` of ~/git/YMXR-473. Following
is pass 3a's rule as `survey/tools/exact.py` computes it. 1,000 frames (20 s) a tune at L0,
G 0, each machine with a separate rig `Timers` fed by the MFP writes of that machine.

1. `tools/forced.py`: run A is the plain core as exact.py runs it; run B is the same core
   where a read hook writes following's value into the control register or the vector for
   the reading instruction and writes the real value back before the next instruction (no
   reading instruction also wrote the register). `tools/analyze.py` compares the chip and
   MFP writes of each play call and each tick, and the machines (memory, chip registers,
   timers) at the end of each frame.
2. `tools/buffered.py`: the buffered core without a schedule block, so it runs following,
   the advance once a frame, against the plain core.
3. `tools/pairs.py`: each run's chip writes rendered by RhYMe's YM2149 model, mixing table and
   Authentic output stage (copied from ~/git/rhyme dd87ae24f into `render/`, a headless
   .NET 10 tool), a call's writes 32 CPU cycles apart from its start. WAV pairs and
   `out/LISTEN.md` in `out/`.

## Per tune

| tune | reads where following differs, a pass | writes that differ | runs the same again | heard |
|---|---|---|---|---|
| deferred | `ymxr_arm`, frame 12: Timer A stopped, following: counts | frames 12 to 20: the start of Timer A (TADR 200, TACR 7) and its 11 ticks, each an R8 write (10, 5, 1) | chip at 0.602 s (row 30 starts effect 0 in both); machines at frame 51 (row 3 of the next pass arms a deferred start) | voice A silent for 0.35 s in place of a note; RMS of the difference 0.021 where it differs, against 0.096 for the mix |
| sync | frame 7: 3 vector reads (`ymxr_cread`, `ymxr_sfirst`, `ymxr_p_copysync_5`, Timer B's vector moved by the perform at a tick in frame 6); frames 11, 12: 4 counts reads | frame 7: the play call's sync of voice C (R4, R5: 2, 0, 15, 50, 2) is absent | chip at 0.22 s (frame 11 writes voice C's period in both); machines at frame 11 | voice C 46 cents flat (217.2 Hz for 223.0 Hz) for 80 ms a pass, its square at another phase until the next restart in both |
| cuts | `ymxr_tick0_xunset` and `ymxr_pend` (vector), frames 3 and 8 | none | never: FX_FIRST2 and FX_FIRST3 of effect 0's record differ from frame 3 to the end | identical files |
| sync-copies | `ymxr_cread`, frames 13 to 16; 2 vector reads | none | the sync slot table differs in frames 13 to 20 | identical files |
| sync-start-copies | `ymxr_cread`, frames 9 to 13; 2 vector reads | none | the machines are equal at every frame | identical files |
| lookup: a remap and a retune on a stopped timer | `ymxr_tick2_rmk`, frame 14 | none | equal at every frame | identical files |
| lookup: starts through a new mapping, placeReset clear | `ymxr_tick0_rmk`, row 0 from the second pass | none | equal at every frame | identical files |
| map-v2, v4, v5, v6, v8 | `ymxr_tick0_rmk`, frame 3 | none | equal at every frame | identical files |
| crafted-gapped | `ymxr_tick0_remap` and `_rmk`, frames 4, 8, 12 | none | Timer A's vector and the lookup handler's pointer differ in frames 4 to 7 | identical files |
| crafted-drifting | `ymxr_tick0_remap`, each loop pass from frame 6 | none | equal at every frame | identical files |

Every counts read off is a halt following does not follow: the plain timer is stopped and
following has it counting. Forcing one kind at a time (`KINDS=counts` or `vector`): the
deferred difference comes from the counts read, the sync difference from the vector reads;
sync's counts reads alone leave every write as it was.

What one hears. deferred: at 0.256 s of each 0.96 s pass the plain player starts a 356 Hz
square on voice A whose volume steps 10, 5, 1 every 16.3 ms, then stays at 5 to 0.602 s;
under following the deferred start of row 12 is armed on a timer that has halted, never
performs, and voice A is silent over those 0.35 s: a dropped note. sync:
voice C glides 223.0 to 217.2 Hz and returns at 0.14 s with a restart of its square; under
following the return comes at 0.22 s, without the restart. An 80 ms late pitch step of
46 cents at full volume, once every 0.32 s, smaller than the dropped note (neither was
checked by ear). The waveform
difference of sync (peak 0.66, RMS 0.27 against 0.30 for the mix) is mostly the phase offset
of voice C after the step; the spectra of voice C alone differ only around the 80 ms spans.

## The buffered core without a schedule

It runs 9 of the 14 tunes (the lookup fixtures, map-v2 to v8, the two crafted tunes; the kit
tunes wait for stages 2c, 2d and 4). Its reads of a select differ from the timers at the
frames and effects of run A (42, 41, 42 five times, 249 and 332 in 1,000 frames), and its
chip and MFP writes equal the plain core's at every play call and tick; the plain runs equal
run A and the buffered runs equal run B write for write, as part 1 measures.

## Stage 4's four rules

With the rules stage4-design.md section 2 measures 0 reads off in all five kit tunes, so
both audible differences go. With rule 4 (a perform continues the phase) following follows
deferred's source 2, started at row 3 by a deferred start without bit 6, to its halt before
row 12, and follows sync's perform of row 5 at its tick, which moves the vector frame 7
reads. They also clear cuts, sync-copies, sync-start-copies, the two lookup fixtures and V2,
V4 to V6, where the files are identical already. V8 keeps its 2 reads off; forcing them
leaves the machines equal, so V8 plays as the plain player either way. The crafted tunes
are outside the design's measure. Under defer.py's pass 3a variant (STRICT=1), which follows
sync's perform, sync's vector reads match and the counts reads left leave every write as
it was: only deferred would be heard.

ST and STE: the same clocks for the YM2149 and the MFP, so the same writes and differences;
the renders model the STF's mixing, not the STE's LMC1992 or its DMA sound.
