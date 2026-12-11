#!/bin/sh
# -split, PCREL and -abs: x1, x2, cut.ymxr and z1 to z4 under -map; the
# deferred tunes with and without -map: logs/sp-<tag>-<group><abs>.log;
# TREE the tree.
M=/private/tmp/claude-504/s/030295990810/scratchpad/rapm
S=/private/tmp/claude-504/s/030295990810/scratchpad
Z=$S/rap/tunes/z
F=$S/s4impl/fix
K=${TREE:-$HOME/git/YMXR-473}/doc/conformance/tunes
for a in "" -abs; do
  sh $M/scripts/rig.sh -map -split $a $S/s2c/tunes2/x1.ymxr $S/s2c/tunes2/x2.ymxr $K/cut.ymxr $Z/z1.ymxr $Z/z2.ymxr $Z/z3.ymxr $Z/z4.ymxr > $M/logs/sp-$1-xz$a.log 2>&1 &
  sh $M/scripts/rig.sh -split $a $F/*.ymxr $K/deferred.ymxr > $M/logs/sp-$1-defer$a.log 2>&1 &
  sh $M/scripts/rig.sh -map -split $a $F/*.ymxr $K/deferred.ymxr > $M/logs/sp-$1-defermap$a.log 2>&1 &
done
wait
