#!/bin/sh
# y1 to y6, x1 and x2, -map -ticked and -advance, PCREL and -abs:
# logs/rf-<tag>-<run><abs>.log; TREE the tree.
R=/private/tmp/claude-504/s/030295990810/scratchpad/rap
S=/private/tmp/claude-504/s/030295990810/scratchpad
Y=$R/tunes/s2c3
T="$Y/y1.ymxr $Y/y2.ymxr $Y/y3.ymxr $Y/y4.ymxr $Y/y5.ymxr $Y/y6.ymxr $S/s2c/tunes2/x1.ymxr $S/s2c/tunes2/x2.ymxr"
for a in "" -abs; do
  sh $R/scripts/rig.sh -map -ticked $a $T > $R/logs/rf-$1-tick$a.log 2>&1 &
  sh $R/scripts/rig.sh -map -advance $a $T > $R/logs/rf-$1-adv$a.log 2>&1 &
done
wait
