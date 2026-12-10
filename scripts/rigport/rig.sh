#!/bin/sh
# One rig run on rigport/$TREE (after where unset): $1 the log's name
# under logs, then the rig's arguments.
D=/private/tmp/claude-504/s/030295990810/scratchpad/rigport
export TREE=$D/${TREE:-after}
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$D/tmp TMPDIR=$D/tmp DTX_REPO=$HOME/git/DTX DTX_WRITE=$HOME/git/DTX/bin/dtx-write
log=$D/logs/$1; shift
s=$(date +%s)
{ python3 $D/tools/rigwhole.py "$@" 2>&1; echo "exit $? after $(( $(date +%s) - s ))s"; } | grep -v "^the run's files" > "$log"
