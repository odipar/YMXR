#!/bin/sh
# -split of the deferred cases and deferred.ymxr (without -map), and of
# x1 and x2 (-map), PCREL and -abs: logs/sp-<tag>-<group><abs>.log
C=/private/tmp/claude-504/s/030295990810/scratchpad/s4cost
S=/private/tmp/claude-504/s/030295990810/scratchpad
F=$S/s4impl/fix
K=${TREE:-$C/tree}/doc/conformance/tunes
for a in "" -abs; do
  sh $C/rig.sh -split $a $F/*.ymxr $K/deferred.ymxr > $C/logs/sp-$1-defer$a.log 2>&1 &
  sh $C/rig.sh -map -split $a $S/s2c/tunes2/x1.ymxr $S/s2c/tunes2/x2.ymxr > $C/logs/sp-$1-x$a.log 2>&1 &
done
wait
