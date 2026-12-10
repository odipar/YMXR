#!/bin/sh
# The default run's check runs beside one tune, on the copy: $1 the output.
S=/private/tmp/claude-504/s/030295990810/scratchpad
export TMPDIR=$S/s3a/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $TMPDIR
cd $S/s3a/tree/68k/test/emu
python3 test_ymxr.py -frames400 $S/s3a/tree/doc/conformance/tunes/synergy.ymxr > $S/s3a/plain/$1 2>&1
