#!/bin/sh
# The final checks: the rate variants, the bounded set -ticked under both
# cores, Dopaminehufter -ticked, and the margins under both cores.
S=/private/tmp/claude-504/s/030295990810/scratchpad
export TMPDIR=$S/s3d/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $TMPDIR
cd $S/s3d
./rates.sh rates3.log
A=-abs ./set.sh set-abs2.log
A= ./set.sh set-pc2.log
cd $S/s3d/rig/68k/test/emu
python3 test_ymxr.py -ticked -map -abs -frames600 "$S/s3d/rig/ym/rhyme/Dopaminehufter.ymxs" > $S/s3d/logs/dopa-ticked2.log 2>&1
cd $S/s3d
./p3.sh p3-pc2.log
ABS=1 ./p3.sh p3-abs9.log
