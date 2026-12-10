#!/bin/sh
D=/private/tmp/claude-504/s/030295990810/scratchpad/audible
export TMPDIR=$D/tmp DTX_REPO=$HOME/git/DTX DTX_WRITE=$HOME/git/DTX/bin/dtx-write
cd $D
$D/tools/list.sh | tr '\n' '\0' | xargs -0 python3 tools/forced.py $D/out/forced$FRAMES.pickle
