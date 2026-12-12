#!/bin/sh
# split2.sh: after final3.sh, -split where tests come often: the fix set
# with -map at G 2048, and the kit under -defer -map at G 16,384, on
# mbase and on the tree; logs in a28/logs/split-TAG-*.log.
A=/Users/rapido/git/YMXR-473-work/a28
W=/Users/rapido/git/YMXR-473-work
K=$A/tree/doc/conformance/tunes
FIX="$W/s4impl/fix/*.ymxr $K/deferred.ymxr"
until [ -f $A/logs/final/done3 ]; do sleep 20; done
for t in mbase tree; do
  export TREE=$A/$t
  sh $A/rig.sh -split -map -near2048 $FIX > $A/logs/split-$t-fixmap2048.log 2>&1
  sh $A/rig.sh -split -defer -map -near16384 $K/*.ymxr > $A/logs/split-$t-kit16384.log 2>&1
done
echo done > $A/logs/split2.done
