#!/bin/sh
# split.sh TAG TREE: the -split figures of decision 28 on the copy TREE,
# one run at a time, logs in a28/logs/split-TAG-*.log: the fix set at G
# 102 and 506, without and with -map, and the kit under -defer -map at G
# 506.
A=/Users/rapido/git/YMXR-473-work/a28
W=/Users/rapido/git/YMXR-473-work
K=$A/tree/doc/conformance/tunes
FIX="$W/s4impl/fix/*.ymxr $K/deferred.ymxr"
tag=$1; export TREE=$2
L=$A/logs/split-$tag
sh $A/rig.sh -split -near102 $FIX > $L-fix102.log 2>&1
sh $A/rig.sh -split -map -near102 $FIX > $L-fixmap102.log 2>&1
sh $A/rig.sh -split -near506 $FIX > $L-fix506.log 2>&1
sh $A/rig.sh -split -map -near506 $FIX > $L-fixmap506.log 2>&1
sh $A/rig.sh -split -defer -map -near506 $K/*.ymxr > $L-kit506.log 2>&1
echo done > $L.done
