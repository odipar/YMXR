#!/bin/sh
# Stage 2a's checks, a log each under s2a/, in parallel.
S=/private/tmp/claude-504/s/030295990810/scratchpad
L=$S/s2b
export DTX_WRITE=$HOME/git/DTX/bin/dtx-write
export TMPDIR=$S/rigtmp
mkdir -p $TMPDIR
cd $HOME/git/YMXR-473/68k/test/emu
run() {
    log=$1; shift
    echo "== $*" > $L/$log
    python3 test_ymxr.py "$@" >> $L/$log 2>&1
    echo "exit $?" >> $L/$log
}
sh $S/cores473.sh $HOME/git/YMXR-473 > $L/cores.log 2>&1 &
sh $S/bvar.sh $HOME/git/YMXR-473 > $L/bvar.log 2>&1 &
run adv-pc.log -advance &
run adv-abs.log -advance -abs &
run tick-pc.log -ticked &
run tick-abs.log -ticked -abs &
run split-pc.log -split &
run split-abs.log -split -abs &
wait
echo done > $L/all.done
