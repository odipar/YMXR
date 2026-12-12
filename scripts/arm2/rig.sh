#!/bin/sh
# The rig of the copy TREE (default arm2/tree): test_ymxr.py with the
# arguments, its temp files under arm2/tmp.
S=/Users/rapido/git/YMXR-473-work/arm2
T=${TREE:-$S/tree}
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$S/tmp TMPDIR=$S/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $S/tmp; cd $T/68k/test/emu
python3 test_ymxr.py "$@" 2>&1 | grep -v "^the run's files" | cut -c1-2000
