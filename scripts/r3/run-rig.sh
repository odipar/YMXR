#!/bin/sh
# One rig run from ~/git/YMXR-473-main-s3, its output and time under r3/logs.
# run-rig.sh NAME ARGS...   (YMXR_FLAGS passes through)
name=$1
shift
cd /Users/rapido/git/YMXR-473-main-s3 || exit 1
log=/Users/rapido/git/YMXR-473-work/r3/logs/$name.log
start=$(date +%s)
DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX YMXS_REPO=$HOME/git/YMXS \
    python3 68k/test/emu/test_ymxr.py "$@" > "$log" 2>&1 < /dev/null
code=$?
echo "exit $code, $(( $(date +%s) - start )) s" >> "$log"
echo "$name: exit $code, $(( $(date +%s) - start )) s"
