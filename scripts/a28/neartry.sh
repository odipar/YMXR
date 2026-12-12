#!/bin/sh
# neartry.sh TAG MODE [rig arguments]: one -ticked near run of the fix set
# with -map, MODE near, nearj or neara with G, log in a28/logs/TAG.log.
A=/Users/rapido/git/YMXR-473-work/a28
W=/Users/rapido/git/YMXR-473-work
K=$A/tree/doc/conformance/tunes
tag=$1; mode=$2; shift 2
sh $A/rig.sh -ticked -$mode "$@" $W/s4impl/fix/*.ymxr $K/deferred.ymxr > $A/logs/$tag.log 2>&1
echo end >> $A/logs/$tag.log
