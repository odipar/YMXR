#!/bin/sh
# fprof.py on the V fixtures: $1 the tree, $2 the log's tag, ABS for -abs.
S=/private/tmp/claude-504/s/030295990810/scratchpad
D=$S/fpass
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$D/tmp TMPDIR=$D/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
export TREE=$1; TAG=$2
U=$S/s3b/tunes
V=$S/s3d/tunes
cd $D/tools
for v in "1 $U/map-v1-remap-after-the-halt" "2 $U/map-v2-select-alone-on-the-halted-timer" "3 $U/map-v3-count-change-while-the-source-plays" "4 $V/map-v4-stop-then-a-select-alone" "5 $V/map-v5-stop-then-a-start-at-the-kept-place" "6 $V/map-v6-stop-and-count-then-a-select" "7 $V/map-v7-stop-then-a-place-reset-and-select" "8 $V/map-v8-reset-on-the-running-timer-then-a-kept-start"; do
  set -- $v
  ( mkdir -p $D/work-f$1-$TAG; WORK=$D/work-f$1-$TAG MAP=1 python3 fprof.py 120 $2.ymxr $D/logs/v$1-$TAG.csv > $D/logs/fprof-v$1-$TAG.log 2>&1; rm -rf $D/work-f$1-$TAG ) &
done
wait
