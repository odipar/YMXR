#!/bin/sh
# The six refollow tunes, x1 and x2, -map -ticked and -advance, PCREL and
# -abs: logs/rf-<tag>-<run><abs>.log; TREE the tree.
C=/private/tmp/claude-504/s/030295990810/scratchpad/s4cost
S=/private/tmp/claude-504/s/030295990810/scratchpad
T="$C/s2c3/y1.ymxr $C/s2c3/y2.ymxr $C/s2c3/y3.ymxr $C/s2c3/y4.ymxr $C/s2c3/y5.ymxr $C/s2c3/y6.ymxr $S/s2c/tunes2/x1.ymxr $S/s2c/tunes2/x2.ymxr"
for a in "" -abs; do
  sh $C/rig.sh -map -ticked $a $T > $C/logs/rf-$1-tick$a.log 2>&1 &
  sh $C/rig.sh -map -advance $a $T > $C/logs/rf-$1-adv$a.log 2>&1 &
done
wait
