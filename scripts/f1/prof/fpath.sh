#!/bin/sh
# fpath.sh: TUNE, FLAGS, FRAME, FRAMES and TREE as fpath.py reads them.
S=/Users/rapido/git/YMXR-473-work/f1
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$S/tmp TMPDIR=$S/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX PYTHONUNBUFFERED=1
mkdir -p $S/tmp
cd ${TREE:-$S/tree}/68k/test/emu
python3 $S/prof/fpath.py 2>&1 | grep -v "^the run's files"
