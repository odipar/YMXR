#!/bin/sh
# The spot checks of pass 3b, each run's summary line into logs/$1.
S=/private/tmp/claude-504/s/030295990810/scratchpad
export TMPDIR=$S/s3d/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $TMPDIR
cd $S/s3d/rig/68k/test/emu
T=$S/s3-design/tunes
U=$S/s3b/tunes
K=$S/s3d/rig/doc/conformance/tunes
{
echo "== fixtures -map -ticked -frames120"
python3 test_ymxr.py -map -ticked -frames120 $T/map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr $T/map-a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr 2>&1 | grep -v "^the run's files"
echo "== V1 V2 V3 -map -ticked -frames60"
python3 test_ymxr.py -map -ticked -frames60 $U/map-v1-remap-after-the-halt.ymxr $U/map-v2-select-alone-on-the-halted-timer.ymxr $U/map-v3-count-change-while-the-source-plays.ymxr 2>&1 | grep -v "^the run's files"
echo "== V4 to V8 -map -ticked -frames60"
python3 test_ymxr.py -map -ticked -frames60 $S/s3d/tunes/map-v[4-8]*.ymxr 2>&1 | grep -v "^the run's files"
echo "== gap tune -ticked -frames60"
python3 test_ymxr.py -ticked -frames60 $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr 2>&1 | grep -v "^the run's files"
echo "== gap tune -ticked -abs -frames60"
python3 test_ymxr.py -ticked -abs -frames60 $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr 2>&1 | grep -v "^the run's files"
echo "== four-timers counted -ticked -abs -frames60"
python3 test_ymxr.py -ticked -abs -frames60 $K/four-timers.ymxr $K/counted.ymxr 2>&1 | grep -v "^the run's files"
} > $S/s3d/logs/$1 2>&1
