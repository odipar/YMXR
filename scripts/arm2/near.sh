#!/bin/sh
# near.sh SET MODE [rig arguments]: a run of a tune set on the arm2 copy,
# its log in arm2/logs/SET-MODE.log. SET fix or fixmap; MODE e.g. near2048,
# nearj2048, neara2048, ticked, advance.
A=/Users/rapido/git/YMXR-473-work/arm2
W=/Users/rapido/git/YMXR-473-work
K=$A/tree/doc/conformance/tunes
set=$1; mode=$2; shift 2
FIX="$W/s4impl/fix/*.ymxr $K/deferred.ymxr"
case $set in
  fix) M=""; T=$FIX;;
  fixmap) M=-map; T=$FIX;;
esac
case $mode in
  ticked|advance) X="-$mode";;
  *) X="-ticked -$mode";;
esac
sh $A/rig.sh $M $X "$@" $T > $A/logs/$set-$mode$*.log 2>&1
