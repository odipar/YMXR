#!/bin/sh
# frames.sh ARGS: frames.py on the tree TREE, as rig.sh runs the rig.
M=/Users/rapido/git/YMXR-473-work/mem
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$M/tmp/rig TMPDIR=$M/tmp/rig DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $M/tmp/rig
python3 $M/tools/frames.py "$@" 2>&1 | cut -c1-2000
