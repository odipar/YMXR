#!/bin/sh
# prof3.py over a whole tune: $1 the log, $2 frames, $3 MAP, $4 the tune;
# TREE the tree, ABS and ALL as prof3.py.
S=/private/tmp/claude-504/s/030295990810/scratchpad
D=$S/fcost
export TMPDIR=$D/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
export WORK=$D/work-$(basename $1 .log)
mkdir -p $WORK
cd $D/tools
TOP=${TOP:-12} MAP=$3 python3 prof3.py $2 "$4" > $D/logs/$1 2>&1
rm -rf $WORK
