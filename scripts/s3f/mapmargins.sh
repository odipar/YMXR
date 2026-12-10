#!/bin/sh
# prof3 on V1 to V8, F1 and F2 (-map), PCREL: $1 the log.
S=/private/tmp/claude-504/s/030295990810/scratchpad
D=$S/s3f
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$D/tmp TMPDIR=$D/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
export TREE=${TREE:-$D/rig}
export WORK=$D/work-$(basename $1 .log)
mkdir -p $WORK $TMPDIR
T=$S/s3-design/tunes
U=$S/s3b/tunes
V=$S/s3d/tunes
cd $D/tools
one() { echo "== $3 $1"; TOP=2 MAP=$2 python3 prof3.py $1 "$4" 2>&1; }
{
one 120 1 V1 $U/map-v1-remap-after-the-halt.ymxr
one 120 1 V2 $U/map-v2-select-alone-on-the-halted-timer.ymxr
one 120 1 V3 $U/map-v3-count-change-while-the-source-plays.ymxr
one 120 1 V4 $V/map-v4-stop-then-a-select-alone.ymxr
one 120 1 V5 $V/map-v5-stop-then-a-start-at-the-kept-place.ymxr
one 120 1 V6 $V/map-v6-stop-and-count-then-a-select.ymxr
one 120 1 V7 $V/map-v7-stop-then-a-place-reset-and-select.ymxr
one 120 1 V8 $V/map-v8-reset-on-the-running-timer-then-a-kept-start.ymxr
one 120 1 F1 $T/map-a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr
one 120 1 F2 $T/map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr
} > $D/logs/$1 2>&1
