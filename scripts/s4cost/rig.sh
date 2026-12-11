#!/bin/sh
# The rig of the copy: rig.sh <rig arguments>; TREE another tree.
C=/private/tmp/claude-504/s/030295990810/scratchpad/s4cost
T=${TREE:-$C/tree}
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$C/tmp TMPDIR=$C/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $C/tmp
cd $T/68k/test/emu
python3 test_ymxr.py "$@" 2>&1 | grep -v "^the run's files" | cut -c1-2000
