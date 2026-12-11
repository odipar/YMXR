#!/bin/sh
# -split of the deferred cases and deferred.ymxr (without -map), and of
# x1, x2 and cut.ymxr (-map), PCREL and -abs: logs/sp-<tag>-<group><abs>.log;
# TREE the tree.
R=/private/tmp/claude-504/s/030295990810/scratchpad/rap
S=/private/tmp/claude-504/s/030295990810/scratchpad
F=$S/s4impl/fix
K=${TREE:-$R/tree}/doc/conformance/tunes
for a in "" -abs; do
  sh $R/scripts/rig.sh -split $a $F/*.ymxr $K/deferred.ymxr > $R/logs/sp-$1-defer$a.log 2>&1 &
  sh $R/scripts/rig.sh -map -split $a $S/s2c/tunes2/x1.ymxr $S/s2c/tunes2/x2.ymxr $K/cut.ymxr > $R/logs/sp-$1-x$a.log 2>&1 &
done
wait
