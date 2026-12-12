#!/bin/sh
# The rig of the release tree TREE (default ~/git/YMXR-473-r4):
# test_ymxr.py, or the script RIG names, with the arguments, its temp
# files under rpre/tmp, and the rig's exit.
S=/Users/rapido/git/YMXR-473-work/rpre
T=${TREE:-$HOME/git/YMXR-473-r4}
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$S/tmp TMPDIR=$S/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $S/tmp; cd $T/68k/test/emu || exit 1
python3 ${RIG:-test_ymxr.py} "$@" 2>&1
