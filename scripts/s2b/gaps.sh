#!/bin/sh
S=/private/tmp/claude-504/s/030295990810/scratchpad
K=$HOME/git/YMXR-473/doc/conformance/tunes
export DTX_WRITE=$HOME/git/DTX/bin/dtx-write
run() {
    tree=$1; log=$2; shift 2
    mkdir -p $S/rigtmp-$log
    (cd $tree/68k/test/emu && TMPDIR=$S/rigtmp-$log python3 test_ymxr.py "$@" > $S/s2b/$log.log 2>&1; echo "exit $?" >> $S/s2b/$log.log)
    rm -rf $S/rigtmp-$log
}
run $HOME/git/YMXR-473 gaps-pc -ticked $K/sync-even.ymxr $K/sync-starts.ymxr &
run $HOME/git/YMXR-473 gaps-abs -ticked -abs $K/sync-even.ymxr $K/sync-starts.ymxr &
run $S/mut1 mut1 -ticked $K/sync-starts.ymxr &
run $S/mut2 mut2 -ticked $K/sync-even.ymxr &
wait
