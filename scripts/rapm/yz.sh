#!/bin/sh
# y1 to y6 and z1 to z4, -map -ticked and -advance, PCREL and -abs:
# logs/yz-<tag>-<run><abs>.log; TREE the tree.
M=/private/tmp/claude-504/s/030295990810/scratchpad/rapm
R=/private/tmp/claude-504/s/030295990810/scratchpad/rap
Y=$R/tunes/s2c3; Z=$R/tunes/z
T="$Y/y1.ymxr $Y/y2.ymxr $Y/y3.ymxr $Y/y4.ymxr $Y/y5.ymxr $Y/y6.ymxr $Z/z1.ymxr $Z/z2.ymxr $Z/z3.ymxr $Z/z4.ymxr"
for a in "" -abs; do
  sh $M/scripts/rig.sh -map -ticked $a $T > $M/logs/yz-$1-tick$a.log 2>&1 &
  sh $M/scripts/rig.sh -map -advance $a $T > $M/logs/yz-$1-adv$a.log 2>&1 &
done
wait
