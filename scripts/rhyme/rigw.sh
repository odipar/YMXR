#!/bin/sh
# One rig run past its cap of 3000 frames: $1 the log's name under out/rig, then the rig's arguments.
D=/private/tmp/claude-504/s/030295990810/scratchpad/rhyme
export TMPDIR=$D/tmp DTX_REPO=$HOME/git/DTX DTX_WRITE=$HOME/git/DTX/bin/dtx-write
mkdir -p $D/out/rig
log=$D/out/rig/$1; shift
s=$(date +%s)
python3 $D/tools/rigwhole.py "$@" > "$log" 2>&1
echo "exit $? after $(( $(date +%s) - s ))s" >> "$log"
