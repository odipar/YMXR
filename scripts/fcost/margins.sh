#!/bin/sh
# -split margins of every tune of the pass (prof3.py): $1 the log, TREE the
# tree, ABS=1 for -abs, ALL=1 for the schedule forced on, NODOPA=1 to skip
# Dopaminehufter.
S=/private/tmp/claude-504/s/030295990810/scratchpad
D=$S/fcost
export TMPDIR=$D/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
export WORK=$D/work-$(basename $1 .log)
mkdir -p $WORK $D/logs
R=${TREE:-$D/tree}
K=$R/doc/conformance/tunes
U=$S/s3b/tunes
V=$S/s3d/tunes
cd $D/tools
one() { # frames map name path
  echo "== $3 $1"; TOP=${TOP:-2} MAP=$2 python3 prof3.py $1 "$4" 2>&1 | grep -v '^model by'
}
{
one 40 0 four-timers $K/four-timers.ymxr
one 120 0 counted $K/counted.ymxr
one 120 0 gap $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr
one 120 0 V9 $V/v9-four-timers-with-a-select-while-the-marked-source-plays.ymxr
one 120 1 V3 $U/map-v3-count-change-while-the-source-plays.ymxr
one 120 1 V4 $V/map-v4-stop-then-a-select-alone.ymxr
one 120 1 V5 $V/map-v5-stop-then-a-start-at-the-kept-place.ymxr
one 120 1 V6 $V/map-v6-stop-and-count-then-a-select.ymxr
one 120 1 V7 $V/map-v7-stop-then-a-place-reset-and-select.ymxr
one 120 1 V8 $V/map-v8-reset-on-the-running-timer-then-a-kept-start.ymxr
[ "$NODOPA" = 1 ] || one 600 1 Dopaminehufter $R/ym/rhyme/Dopaminehufter.ymxs
} > $D/logs/$1 2>&1
rm -rf $WORK
