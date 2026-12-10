#!/bin/sh
# One rig run: $1 the log's name under out/rig, then the rig's arguments.
D=/private/tmp/claude-504/s/030295990810/scratchpad/rhyme
export TMPDIR=$D/tmp DTX_REPO=$HOME/git/DTX DTX_WRITE=$HOME/git/DTX/bin/dtx-write
mkdir -p $D/out/rig
log=$D/out/rig/$1; shift
cd $D/tree/68k/test/emu
s=$(date +%s)
python3 test_ymxr.py "$@" > "$log" 2>&1
echo "exit $? after $(( $(date +%s) - s ))s" >> "$log"
