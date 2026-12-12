#!/bin/sh
# final3.sh: after final2.sh, the -neara runs again with the ticks before
# a latched tick fired, then the -split figures of mbase and tree.
A=/Users/rapido/git/YMXR-473-work/a28
W=/Users/rapido/git/YMXR-473-work
K=$A/tree/doc/conformance/tunes
L=$A/logs/final
R="sh $A/rig.sh"
FIX="$W/s4impl/fix/*.ymxr $K/deferred.ymxr"
until [ -f $A/logs/basefinal/done ]; do sleep 20; done
$R -map -ticked -neara16384 $K/*.ymxr > $L/kitmap-neara16384.log 2>&1
$R -map -ticked -neara2048 $FIX > $L/fixmap-neara2048.log 2>&1
sh $A/split.sh mbase $A/mbase
sh $A/split.sh tree $A/tree
echo done > $L/done3
