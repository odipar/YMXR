#!/bin/sh
# spot.sh TREE TAG NAME...: single runs of runs.sh by name on the tree at
# TREE, logs in mem/logs/TAG-NAME.log, each summary line against
# arm2/logs/final's.
W=/Users/rapido/git/YMXR-473-work
M=$W/mem
T=$1; tag=$2; shift 2
K=$T/doc/conformance/tunes
Z=$W/rap/tunes/z
R="sh $M/tools/rig.sh"
export TREE=$T
FIX="$W/s4impl/fix/*.ymxr $K/deferred.ymxr"
for n in "$@"; do
  case $n in
    map-ticked) a="-map -ticked $K/*.ymxr $W/s4impl/fix/*.ymxr";;
    map-ticked-abs) a="-map -ticked -abs $K/*.ymxr $W/s4impl/fix/*.ymxr";;
    map-advance) a="-map -advance $K/*.ymxr $W/s4impl/fix/*.ymxr";;
    map-advance-abs) a="-map -advance -abs $K/*.ymxr $W/s4impl/fix/*.ymxr";;
    fix-ticked) a="-ticked $FIX";;
    fixmap-near2048) a="-map -ticked -near2048 $FIX";;
    fix-near2048) a="-ticked -near2048 $FIX";;
    fixmap-nearj2048) a="-map -ticked -nearj2048 $FIX";;
    fixmap-neara2048) a="-map -ticked -neara2048 $FIX";;
    fixmap-advance) a="-map -advance $FIX";;
    z-map-ticked) a="-map -ticked $Z/z1.ymxr $Z/z2.ymxr $Z/z3.ymxr $Z/z4.ymxr";;
    *) echo "$n: unknown"; continue;;
  esac
  $R $a > $M/logs/$tag-$n.log 2>&1
  if [ "$(tail -1 $M/logs/$tag-$n.log)" = "$(tail -1 $W/arm2/logs/final/$n.log)" ]; then echo "$n: as arm2"
  else echo "$n: DIFFERS from arm2"; tail -2 $M/logs/$tag-$n.log | cut -c1-400; fi
done
