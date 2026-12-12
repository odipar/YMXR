#!/bin/sh
# cost2.sh: after cost.sh, the fix set's near2048 runs again with the
# acting frames split by tests acting (tree) and by waits (obase).
A=/Users/rapido/git/YMXR-473-work/a28
W=/Users/rapido/git/YMXR-473-work
K=$A/tree/doc/conformance/tunes
FIX="$W/s4impl/fix/*.ymxr $K/deferred.ymxr"
L=$A/logs/cost
until [ -f $L/done ]; do sleep 20; done
for t in tree obase; do
  TREE=$A/$t sh $A/rig.sh -map -ticked -near2048 $FIX > $L/$t-fixmap-near2048b.log 2>&1
done
echo done > $L/done2
