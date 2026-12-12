#!/bin/sh
# spot.sh TAG NAME...: correctness runs of arm2/tree as runs.sh names them,
# one at a time, logs in arm2/logs/TAG-NAME.log, each summary line against
# z/logs/final's.
S=/Users/rapido/git/YMXR-473-work/arm2
W=/Users/rapido/git/YMXR-473-work
K=$S/tree/doc/conformance/tunes
Z=$W/rap/tunes/z
R="sh $S/rig.sh"
FIX="$W/s4impl/fix/*.ymxr $K/deferred.ymxr"
tag=$1; shift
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
  $R $a > $S/logs/$tag-$n.log 2>&1
  if [ "$(tail -1 $S/logs/$tag-$n.log)" = "$(tail -1 $W/z/logs/final/$n.log)" ]; then echo "$n: as z"
  else echo "$n: DIFFERS from z"; tail -2 $S/logs/$tag-$n.log | cut -c1-400; fi
done
