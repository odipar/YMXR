#!/bin/sh
# runs.sh TREE TAG: the correctness runs of arm2/runs.sh on the tree at
# TREE, one at a time, logs in mem/logs/TAG/, each summary line against
# arm2/logs/final's in mem/logs/TAG/cmp.
W=/Users/rapido/git/YMXR-473-work
M=$W/mem
T=$1
K=$T/doc/conformance/tunes
Z=$W/rap/tunes/z
L=$M/logs/$2; mkdir -p $L
R="sh $M/tools/rig.sh"
export TREE=$T
FIX="$W/s4impl/fix/*.ymxr $K/deferred.ymxr"
one() { n=$1; shift; $R "$@" > $L/$n.log 2>&1
  if [ "$(tail -1 $L/$n.log)" = "$(tail -1 $W/arm2/logs/final/$n.log)" ]; then echo "$n: as arm2" >> $L/cmp
  else echo "$n: DIFFERS from arm2" >> $L/cmp; fi; }
one map-ticked -map -ticked $K/*.ymxr $W/s4impl/fix/*.ymxr
one map-ticked-abs -map -ticked -abs $K/*.ymxr $W/s4impl/fix/*.ymxr
one map-advance -map -advance $K/*.ymxr $W/s4impl/fix/*.ymxr
one map-advance-abs -map -advance -abs $K/*.ymxr $W/s4impl/fix/*.ymxr
one fix-ticked -ticked $FIX
one fixmap-near2048 -map -ticked -near2048 $FIX
one fix-near2048 -ticked -near2048 $FIX
one fixmap-nearj2048 -map -ticked -nearj2048 $FIX
one fixmap-neara2048 -map -ticked -neara2048 $FIX
one fixmap-advance -map -advance $FIX
one z-map-ticked -map -ticked $Z/z1.ymxr $Z/z2.ymxr $Z/z3.ymxr $Z/z4.ymxr
echo done > $L/done
