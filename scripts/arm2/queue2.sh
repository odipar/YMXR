#!/bin/sh
# The runs after runs.sh, one at a time: the near forms of arm/logs not in
# runs.sh, the fix set's -split -map at G 512, 100 and 0 of base and
# tree, the fix tunes' profiles at G 100 and G 0, and the bound set of
# tree, PCREL then -abs.
A=/Users/rapido/git/YMXR-473-work/arm2
W=/Users/rapido/git/YMXR-473-work
FIX="$W/s4impl/fix/*.ymxr"
L=$A/logs
for m in "fix near8192" "fixmap near8192" "fix nearj2048" "fix neara2048" "fix advance" "fixmap ticked"; do
  sh $A/near.sh $m
done
for g in 512 100 0; do
  n=""; [ $g != 0 ] && n=-near$g
  sh $A/rig.sh -map -split $n $FIX $A/tree/doc/conformance/tunes/deferred.ymxr > $L/tree-split$g.log 2>&1
  TREE=$A/base sh $A/rig.sh -map -split $n $FIX $A/base/doc/conformance/tunes/deferred.ymxr > $L/base-split$g.log 2>&1
done
cd $A
for g in 100 0; do
  FRAMES=300 sh prof/nine.sh fin $g
  FRAMES=300 sh prof/nine.sh fin $g -map
done
sh $A/rig.sh -map -split > $L/bound-map.log 2>&1
sh $A/rig.sh -map -split -abs > $L/bound-map-abs.log 2>&1
echo done > $L/queue2-done
