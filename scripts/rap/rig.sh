#!/bin/sh
# The rig of a copy: rig.sh <rig arguments>; TREE the tree, the copy's by
# default.
R=/private/tmp/claude-504/s/030295990810/scratchpad/rap
T=${TREE:-$R/tree}
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$R/tmp TMPDIR=$R/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $R/tmp
cd $T/68k/test/emu
python3 test_ymxr.py "$@" 2>&1 | grep -v "^the run's files" | cut -c1-2000
