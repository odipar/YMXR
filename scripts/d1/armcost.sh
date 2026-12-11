#!/bin/sh
# armcost.sh: TUNES, FLAGS, G and FRAMES as armcost.py reads them.
D=/Users/rapido/git/YMXR-473-work/d1
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$D/tmp TMPDIR=$D/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $D/tmp
cd ${TREE:-$HOME/git/YMXR-473}/68k/test/emu
python3 $D/armcost.py 2>&1 | grep -v "^the run's files" | cut -c1-2000
