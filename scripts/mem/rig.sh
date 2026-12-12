#!/bin/sh
# The rig of the tree TREE: test_ymxr.py with the arguments, its temp
# files under mem/tmp/rig.
M=/Users/rapido/git/YMXR-473-work/mem
T=${TREE:?TREE names a tree}
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$M/tmp/rig TMPDIR=$M/tmp/rig DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $M/tmp/rig; cd $T/68k/test/emu
python3 test_ymxr.py "$@" 2>&1 | grep -v "^the run's files" | cut -c1-2000
