#!/bin/sh
# The kit fix set merged into the worktree: correctness runs, one at a
# time, logs in km/logs.
W=/Users/rapido/git/YMXR-473-work
K=$HOME/git/YMXR-473/doc/conformance/tunes
L=$W/km/logs; mkdir -p $L
R="sh $W/s4impl/rig.sh"
$R -map -ticked $K/*.ymxr $W/s4impl/fix/*.ymxr > $L/map-ticked.log 2>&1
$R -map -ticked -abs $K/*.ymxr $W/s4impl/fix/*.ymxr > $L/map-ticked-abs.log 2>&1
$R -map -advance $K/*.ymxr $W/s4impl/fix/*.ymxr > $L/map-advance.log 2>&1
$R -map -advance -abs $K/*.ymxr $W/s4impl/fix/*.ymxr > $L/map-advance-abs.log 2>&1
$R -ticked $W/s4impl/fix/*.ymxr $K/deferred.ymxr > $L/fix-ticked.log 2>&1
$R -map -ticked -near2048 $W/s4impl/fix/*.ymxr $K/deferred.ymxr > $L/fixmap-near.log 2>&1
echo done > $L/done
