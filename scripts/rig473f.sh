#!/bin/sh
# The buffered rig modes over the switches of stage 1's cores, a log each.
S=/private/tmp/claude-504/s/030295990810/scratchpad
export DTX_WRITE=$HOME/git/DTX/bin/dtx-write
export TMPDIR=$S/rigtmp
mkdir -p $TMPDIR
cd $HOME/git/YMXR-473/68k/test/emu
run() {
    log=$1; shift
    echo "== $*" > $S/$log
    python3 test_ymxr.py "$@" >> $S/$log 2>&1
    echo "exit $?" >> $S/$log
    echo "$log: $(tail -2 $S/$log | head -1 | cut -c1-160)"
}
sh $S/cores473.sh $HOME/git/YMXR-473 > $S/f-cores.log 2>&1; echo "cores exit $?: $(tail -1 $S/f-cores.log)"
run f-adv-pc.log -advance
run f-adv-abs.log -advance -abs
run f-adv-perf-cb.log -advance -perf -cb
run f-adv-perf-abs-cb.log -advance -perf -abs -cb
run f-tick-pc.log -ticked
run f-tick-abs.log -ticked -abs
run f-tick-cb.log -ticked -cb
run f-tick-perf-abs-cb.log -ticked -perf -abs -cb
run f-split-pc.log -split
run f-split-abs.log -split -abs
run f-tick-corpus-pc.log -ticked -corpus
run f-tick-corpus-abs.log -ticked -corpus -abs
cd $S
python3 sndh473.py $HOME/git/YMXR-473 > f-sndh-pc.log 2>&1; echo "sndh pc exit $? $(grep -c "2000 frames" f-sndh-pc.log)"
python3 sndh473.py $HOME/git/YMXR-473 abs > f-sndh-abs.log 2>&1; echo "sndh abs exit $? $(grep -c "2000 frames" f-sndh-abs.log)"
rm -rf $TMPDIR
echo done
