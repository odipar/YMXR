#!/bin/sh
# The correctness runs of arm2/tree, one at a time, logs in arm2/logs/final;
# km/runs.sh's set plus the near forms of arm/near.sh and z1 to z4.
S=/Users/rapido/git/YMXR-473-work/arm2
W=/Users/rapido/git/YMXR-473-work
K=$S/tree/doc/conformance/tunes
Z=$W/rap/tunes/z
L=$S/logs/final; mkdir -p $L
R="sh $S/rig.sh"
FIX="$W/s4impl/fix/*.ymxr $K/deferred.ymxr"
$R -map -ticked $K/*.ymxr $W/s4impl/fix/*.ymxr > $L/map-ticked.log 2>&1
$R -map -ticked -abs $K/*.ymxr $W/s4impl/fix/*.ymxr > $L/map-ticked-abs.log 2>&1
$R -map -advance $K/*.ymxr $W/s4impl/fix/*.ymxr > $L/map-advance.log 2>&1
$R -map -advance -abs $K/*.ymxr $W/s4impl/fix/*.ymxr > $L/map-advance-abs.log 2>&1
$R -ticked $FIX > $L/fix-ticked.log 2>&1
$R -map -ticked -near2048 $FIX > $L/fixmap-near2048.log 2>&1
$R -ticked -near2048 $FIX > $L/fix-near2048.log 2>&1
$R -map -ticked -nearj2048 $FIX > $L/fixmap-nearj2048.log 2>&1
$R -map -ticked -neara2048 $FIX > $L/fixmap-neara2048.log 2>&1
$R -map -advance $FIX > $L/fixmap-advance.log 2>&1
$R -map -ticked $Z/z1.ymxr $Z/z2.ymxr $Z/z3.ymxr $Z/z4.ymxr > $L/z-map-ticked.log 2>&1
echo done > $L/done
