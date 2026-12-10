#!/bin/sh
# The split margins of the tunes with an effect init tracks: $1 the output file.
S=/private/tmp/claude-504/s/030295990810/scratchpad
export TMPDIR=$S/s3b/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $TMPDIR
cd $S/s3b/tools
T=$S/s3-design/tunes
U=$S/s3b/tunes
{
for x in $T/map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr $T/map-a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr $U/map-v2-select-alone-on-the-halted-timer.ymxr $U/map-v3-count-change-while-the-source-plays.ymxr; do
echo "== $(basename $x) -map -abs 120"; F=398 ABS=1 MAP=1 python3 split1.py 120 $x
done
echo "== gap tune -abs 120"; F=398 ABS=1 python3 split1.py 120 $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr
} > $S/s3b/logs/$1 2>&1
