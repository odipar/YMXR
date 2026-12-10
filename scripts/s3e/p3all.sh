#!/bin/sh
# prof3.py with a timer schedule of every effect (ALL=1) on the tunes
# following costs most: $1 the log's name (ABS=1 for -abs).
S=/private/tmp/claude-504/s/030295990810/scratchpad
export TMPDIR=$S/s3e/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX ALL=1
cd $S/s3e/tools
U=$S/s3b/tunes
{
echo "== gap 120 ALL"; MAP=0 python3 prof3.py 120 $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr 2>&1
echo "== V3 120 ALL"; MAP=1 python3 prof3.py 120 $U/map-v3-count-change-while-the-source-plays.ymxr 2>&1
[ "$ABS" = 1 ] && { echo "== Dopaminehufter 600 ALL"; MAP=1 python3 prof3.py 600 $HOME/git/YMXR-473/ym/rhyme/Dopaminehufter.ymxs 2>&1; }
} > $S/s3e/logs/$1 2>&1
