#!/bin/sh
# near.sh SET MODE [rig arguments]: a -near run of a tune set, its log in
# d1/logs/SET-MODE.log. SET fix, fixmap, kit or cut; MODE e.g. near2048,
# nearj2048, neara2048.
W=/Users/rapido/git/YMXR-473-work
K=$HOME/git/YMXR-473/doc/conformance/tunes
set=$1; mode=$2; shift 2
FIX="$W/s4impl/fix/*.ymxr $K/deferred.ymxr"
KIT="$K/cuts.ymxr $K/mapped.ymxr $K/sync.ymxr $K/sync-copies.ymxr $K/sync-start-copies.ymxr $K/sync-volume.ymxr"
CUT="$W/s2c/tunes/*.ymxr $W/s2c/tunes2/x1.ymxr $W/s2c/tunes2/x2.ymxr $W/rap/tunes/s2c3/*.ymxr"
case $set in
  fix) A=""; T=$FIX;;
  fixmap) A=-map; T=$FIX;;
  kit) A=-map; T=$KIT;;
  cut) A=-map; T=$CUT;;
esac
sh $W/s4impl/rig.sh $A -ticked -$mode "$@" $T > $W/d1/logs/$set-$mode$*.log 2>&1
