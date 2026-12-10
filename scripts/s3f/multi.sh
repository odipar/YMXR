#!/bin/sh
# Subtune changes on one loaded player (tools/multi.py) on TREE (s3f/rig,
# or s3f/rigb), into s3f/logs/$1.
S=/private/tmp/claude-504/s/030295990810/scratchpad
D=$S/s3f
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$D/tmp TMPDIR=$D/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
export TREE=${TREE:-$D/rig}
export WORK=$D/work-$(basename $1 .log)
mkdir -p $WORK $TMPDIR
cd $D/tools
T=$S/s3-design/tunes
U=$S/s3b/tunes
K=$TREE/doc/conformance/tunes
F2=$T/map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr
F1=$T/map-a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr
V2=$U/map-v2-select-alone-on-the-halted-timer.ymxr
V3=$U/map-v3-count-change-while-the-source-plays.ymxr
G=$U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr
FT=$K/four-timers.ymxr
one() { echo "== $*"; python3 multi.py "$@" 2>&1 | grep -v "^the run's files"; }
{
one -map $F2:60 $FT:40 $F2:60
one -map $V2:60 $V3:60 $F1:60 $V2:60
one -map -abs $F1:60 $FT:40 $F1:60
one -map -nostop $V2:40 $V2:40
one -map -length54067.2 $F2:60 $FT:40 $F2:60
one -map -length54067.2 $V2:40 $V3:40 $F1:40 $V2:40
one $G:40 $FT:40 $G:40
one $U/rate70-gap.ymxr:40 $G:40 $U/rate25-four-timers.ymxr:40 $U/rate70-gap.ymxr:40
one $K/sync-starts.ymxr:40 $G:40 $K/sync-starts.ymxr:40
} > $D/logs/$1 2>&1
rm -rf $WORK
