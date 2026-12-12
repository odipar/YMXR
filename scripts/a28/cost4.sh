#!/bin/sh
# cost4.sh: after cost3.sh, the tree's three runs again, A's parts split
# by halt and switch.
A=/Users/rapido/git/YMXR-473-work/a28
W=/Users/rapido/git/YMXR-473-work
K=$A/tree/doc/conformance/tunes
FIX="$W/s4impl/fix/*.ymxr $K/deferred.ymxr"
L=$A/logs/cost
until [ -f $L/done3 ]; do sleep 20; done
export TREE=$A/tree
sh $A/rig.sh -map -ticked -near2048 $FIX > $L/tree-fixmap-near2048c.log 2>&1
sh $A/rig.sh -map -ticked -nearj2048 $FIX > $L/tree-fixmap-nearj2048c.log 2>&1
sh $A/rig.sh -defer -map -ticked -near16384 $K/*.ymxr > $L/tree-kitdefmap-near16384c.log 2>&1
echo done > $L/done4
