#!/bin/sh
# cost3.sh: after cost2.sh, base's three runs again, other timers' ticks
# inside a wait left out of the wait's cost.
A=/Users/rapido/git/YMXR-473-work/a28
W=/Users/rapido/git/YMXR-473-work
K=$A/tree/doc/conformance/tunes
FIX="$W/s4impl/fix/*.ymxr $K/deferred.ymxr"
L=$A/logs/cost
until [ -f $L/done2 ]; do sleep 20; done
export TREE=$A/obase
sh $A/rig.sh -map -ticked -near2048 $FIX > $L/obase-fixmap-near2048c.log 2>&1
sh $A/rig.sh -map -ticked -nearj2048 $FIX > $L/obase-fixmap-nearj2048c.log 2>&1
sh $A/rig.sh -defer -map -ticked -near16384 $K/*.ymxr > $L/obase-kitdefmap-near16384c.log 2>&1
echo done > $L/done3
