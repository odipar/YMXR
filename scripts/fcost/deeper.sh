#!/bin/sh
# Deeper - DDrums, the whole tune (9,984 frames), prof3.py: $1 the log, TREE
# the tree, ABS, ALL as prof3.py.
S=/private/tmp/claude-504/s/030295990810/scratchpad
D=$S/fcost
export TMPDIR=$D/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
export WORK=$D/work-$(basename $1 .log)
mkdir -p $WORK
cd $D/tools
TOP=${TOP:-20} MAP=0 python3 prof3.py ${FRAMES:-9984} "$D/tunes/Deeper - DDrums.ymxr" > $D/logs/$1 2>&1
rm -rf $WORK
