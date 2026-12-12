#!/bin/sh
# final2.sh: the rest of the full runs, one at a time: the kit at G
# 16,384, where halts act, the advance, then the G 0 runs of mbase, base
# with the tree's rig, for the line by line comparison.
A=/Users/rapido/git/YMXR-473-work/a28
W=/Users/rapido/git/YMXR-473-work
K=$A/tree/doc/conformance/tunes
L=$A/logs/final; B=$A/logs/basefinal; mkdir -p $L $B
R="sh $A/rig.sh"
FIX="$W/s4impl/fix/*.ymxr $K/deferred.ymxr"
$R -map -ticked -near16384 $K/*.ymxr > $L/kitmap-near16384.log 2>&1
$R -map -ticked -neara16384 $K/*.ymxr > $L/kitmap-neara16384.log 2>&1
$R -map -ticked -nearj16384 $K/*.ymxr > $L/kitmap-nearj16384.log 2>&1
$R -map -advance $K/*.ymxr $W/s4impl/fix/*.ymxr > $L/map-advance.log 2>&1
echo done > $L/done
TREE=$A/mbase $R -map -ticked $K/*.ymxr $W/s4impl/fix/*.ymxr > $B/map-ticked.log 2>&1
TREE=$A/mbase $R -ticked $FIX > $B/fix-ticked.log 2>&1
echo done > $B/done
