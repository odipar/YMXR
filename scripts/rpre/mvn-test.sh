#!/bin/sh
# mvn -q test in the release tree, its output and time in rpre/logs/NAME.log.
# mvn-test.sh NAME [maven argument ...]
R=/Users/rapido/git/YMXR-473-work/rpre
name=$1; shift
mkdir -p $R/logs $R/tmp
cd $HOME/git/YMXR-473-r4 || exit 1
export DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX YMXS_REPO=$HOME/git/YMXS
start=$(date +%s)
mvn -q "$@" test > $R/logs/$name.log 2>&1 < /dev/null
code=$?
echo "exit $code, $(( $(date +%s) - start )) s" >> $R/logs/$name.log
echo "$name: exit $code, $(( $(date +%s) - start )) s"
