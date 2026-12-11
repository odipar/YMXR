#!/bin/sh
# The rig of the copy: rig.sh <rig arguments>; TREE another tree
D=/private/tmp/claude-504/s/030295990810/scratchpad/ccost
R=${TREE:-$D/tree}
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$D/tmp TMPDIR=$D/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $D/tmp
cd $R/68k/test/emu
python3 test_ymxr.py "$@" 2>&1 | grep -v "^the run's files" | cut -c1-2000
