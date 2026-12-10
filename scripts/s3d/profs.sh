#!/bin/sh
# prof2.py on the tracked tunes: $1 a tag for the logs (ABS=1 set).
S=/private/tmp/claude-504/s/030295990810/scratchpad
export TMPDIR=$S/s3d/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $TMPDIR
cd $S/s3d/tools
T=$S/s3-design/tunes
U=$S/s3b/tunes
K=$S/s3d/rig/doc/conformance/tunes
one() { # name frames map path
  MAP=$3 python3 prof2.py $2 "$4" > $S/s3d/logs/prof-$1-$TAG.log 2>&1
  echo "== $1: $(tail -1 $S/s3d/logs/prof-$1-$TAG.log)"
  echo "   worst: $(grep -v total $S/s3d/logs/prof-$1-$TAG.log | sort -k3 -n -r | head -1)"
}
TAG=$1
one gap 120 0 $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr
one V2 120 1 $U/map-v2-select-alone-on-the-halted-timer.ymxr
one V3 120 1 $U/map-v3-count-change-while-the-source-plays.ymxr
one fixture1 120 1 $T/map-a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr
one fixture2 120 1 $T/map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr
one four-timers 40 0 $K/four-timers.ymxr
one preempt 400 0 $K/preempt.ymxr
one dopa 600 1 $HOME/git/YMXR-473/ym/rhyme/Dopaminehufter.ymxs
