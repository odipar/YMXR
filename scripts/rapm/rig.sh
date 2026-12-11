#!/bin/sh
# The rig of a tree: rig.sh <rig arguments>; TREE the tree, the worktree
# by default.
M=/private/tmp/claude-504/s/030295990810/scratchpad/rapm
T=${TREE:-$HOME/git/YMXR-473}
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$M/tmp TMPDIR=$M/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $M/tmp
cd $T/68k/test/emu
python3 test_ymxr.py "$@" 2>&1 | grep -v "^the run's files" | cut -c1-2000
