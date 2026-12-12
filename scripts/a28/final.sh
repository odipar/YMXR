#!/bin/sh
# final.sh: the full runs of decision 28, one at a time. The tree's runs
# in a28/logs/final, then the G 0 runs of mbase, base with the tree's rig, in a28/logs/basefinal for the
# line by line comparison.
A=/Users/rapido/git/YMXR-473-work/a28
W=/Users/rapido/git/YMXR-473-work
K=$A/tree/doc/conformance/tunes
L=$A/logs/final; B=$A/logs/basefinal; mkdir -p $L $B
R="sh $A/rig.sh"
FIX="$W/s4impl/fix/*.ymxr $K/deferred.ymxr"
$R -map -ticked $K/*.ymxr $W/s4impl/fix/*.ymxr > $L/map-ticked.log 2>&1
$R -ticked $FIX > $L/fix-ticked.log 2>&1
$R -map -ticked -near2048 $FIX > $L/fixmap-near2048.log 2>&1
$R -ticked -near2048 $FIX > $L/fix-near2048.log 2>&1
$R -map -ticked -nearj2048 $FIX > $L/fixmap-nearj2048.log 2>&1
$R -map -ticked -neara2048 $FIX > $L/fixmap-neara2048.log 2>&1
$R -map -ticked -near2048 $K/*.ymxr > $L/kitmap-near2048.log 2>&1
$R -map -ticked -neara2048 $K/*.ymxr > $L/kitmap-neara2048.log 2>&1
$R -map -ticked -near506 $K/*.ymxr > $L/kitmap-near506.log 2>&1
$R -map -advance $K/*.ymxr $W/s4impl/fix/*.ymxr > $L/map-advance.log 2>&1
$R -map -ticked -abs $K/*.ymxr $W/s4impl/fix/*.ymxr > $L/map-ticked-abs.log 2>&1
echo done > $L/done
TREE=$A/mbase $R -map -ticked $K/*.ymxr $W/s4impl/fix/*.ymxr > $B/map-ticked.log 2>&1
TREE=$A/mbase $R -ticked $FIX > $B/fix-ticked.log 2>&1
echo done > $B/done
