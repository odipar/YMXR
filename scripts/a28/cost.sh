#!/bin/sh
# cost.sh: the play call's cycles in the frames with a test, from the
# -ticked near runs: the tree's core with its rig, and base's core with
# base's rig and the same counter (obase); one run at a time.
A=/Users/rapido/git/YMXR-473-work/a28
W=/Users/rapido/git/YMXR-473-work
K=$A/tree/doc/conformance/tunes
FIX="$W/s4impl/fix/*.ymxr $K/deferred.ymxr"
L=$A/logs/cost
mkdir -p $L
for t in tree obase; do
  TREE=$A/$t sh $A/rig.sh -map -ticked -near2048 $FIX > $L/$t-fixmap-near2048.log 2>&1
done
for t in tree obase; do
  TREE=$A/$t sh $A/rig.sh -map -ticked -nearj2048 $FIX > $L/$t-fixmap-nearj2048.log 2>&1
done
for t in tree obase; do
  TREE=$A/$t sh $A/rig.sh -defer -map -ticked -near16384 $K/*.ymxr > $L/$t-kitdefmap-near16384.log 2>&1
done
echo done > $L/done
