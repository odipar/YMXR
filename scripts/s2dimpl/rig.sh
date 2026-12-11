#!/bin/sh
# The rig of the worktree: rig.sh <rig arguments>
D=/private/tmp/claude-504/s/030295990810/scratchpad/s2dimpl
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$D/tmp TMPDIR=$D/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $D/tmp
cd $HOME/git/YMXR-473/68k/test/emu
python3 test_ymxr.py "$@" 2>&1 | grep -v "^the run's files" | cut -c1-2000
