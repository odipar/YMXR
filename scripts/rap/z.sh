#!/bin/sh
# The resolve's spot tunes, -map -ticked and -advance, PCREL and -abs:
# logs/z-<tag>-<run><abs>.log; TREE the tree.
R=/private/tmp/claude-504/s/030295990810/scratchpad/rap
Z="$R/tunes/z/z1.ymxr $R/tunes/z/z2.ymxr $R/tunes/z/z3.ymxr $R/tunes/z/z4.ymxr"
for a in "" -abs; do
  sh $R/scripts/rig.sh -map -ticked $a $Z > $R/logs/z-$1-tick$a.log 2>&1 &
  sh $R/scripts/rig.sh -map -advance $a $Z > $R/logs/z-$1-adv$a.log 2>&1 &
done
wait
