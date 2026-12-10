#!/bin/sh
# The exact test over one whole tune: $1 a label for the work folder, then the tune paths.
D=/private/tmp/claude-504/s/030295990810/scratchpad/rhyme
export TMPDIR=$D/tmp DTX_REPO=$HOME/git/DTX DTX_WRITE=$HOME/git/DTX/bin/dtx-write
w=$1; shift
cd $D/tools/survey
SET=rhyme ABS=1 W=x$w python3 exact.py 0 "$@"
