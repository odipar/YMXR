#!/bin/sh
# bin/suite -o in the release tree, its output in rpre/logs/NAME.log with
# the exit and the time on the last line: suite.sh [NAME], suite by default.
S=/Users/rapido/git/YMXR-473-work/rpre
name=${1:-suite}
export DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX YMXS_REPO=$HOME/git/YMXS
cd $HOME/git/YMXR-473-r4 || exit 1
start=$(date +%s)
bin/suite -o > $S/logs/$name.log 2>&1 < /dev/null
code=$?
echo "exit $code, $(( $(date +%s) - start )) s" >> $S/logs/$name.log
echo "$name: exit $code, $(( $(date +%s) - start )) s"
