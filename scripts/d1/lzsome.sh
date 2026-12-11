#!/bin/sh
# lazy/lzall.sh without the tunes of lazy/tunes (not restored), one run
# at a time (PCREL, then -abs), logs in LOGS as lz-<name><abs>.log;
# TREE the tree.
R=/Users/rapido/git/YMXR-473-work/lazy
S=/Users/rapido/git/YMXR-473-work
L=${LOGS:-$R/logs}
export TREE=${TREE:-$HOME/git/YMXR-473}
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$R/tmp TMPDIR=$R/tmp
mkdir -p $L $R/tmp
K=$TREE/doc/conformance/tunes
U=$S/s3b/tunes
V=$S/s3d/tunes
one() { # frames map name path
  for a in 0 1; do
    s=""; [ $a = 1 ] && s=-abs
    k=$(echo "$3" | tr -cd 'A-Za-z0-9')
    ( WORK=$R/tmp/w-$k$s; mkdir -p $WORK; export WORK
      MAP=$2 ABS=$a python3 $R/tools/lz.py $1 "$4" > $L/lz-$k$s.log 2>&1; rm -rf $WORK )
  done
}
one 400 0 fourtimers $K/four-timers.ymxr
one 400 0 V9 $V/v9-four-timers-with-a-select-while-the-marked-source-plays.ymxr
one 400 0 gap $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr
for v in $U/map-v1-remap-after-the-halt.ymxr $U/map-v2-select-alone-on-the-halted-timer.ymxr $U/map-v3-count-change-while-the-source-plays.ymxr $V/map-v4-stop-then-a-select-alone.ymxr $V/map-v5-stop-then-a-start-at-the-kept-place.ymxr $V/map-v6-stop-and-count-then-a-select.ymxr $V/map-v7-stop-then-a-place-reset-and-select.ymxr $V/map-v8-reset-on-the-running-timer-then-a-kept-start.ymxr; do
  n=$(basename $v .ymxr | cut -c5-6); one 400 1 $n $v
done
echo done
