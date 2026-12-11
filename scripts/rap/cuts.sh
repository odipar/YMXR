#!/bin/sh
# The cut cases, x1 and x2, -map -ticked (and -advance), PCREL and -abs:
# logs/cut-<tag>-<run><abs>.log; TREE the tree.
R=/private/tmp/claude-504/s/030295990810/scratchpad/rap
S=/private/tmp/claude-504/s/030295990810/scratchpad
ALL="$(ls $S/s2c/tunes/*.ymxr | tr '\n' ' ') $S/s2c/tunes2/x1.ymxr $S/s2c/tunes2/x2.ymxr"
O14="$(ls $S/s2c/tunes/*.ymxr | grep -v /05- | tr '\n' ' ') $S/s2c/tunes2/x1.ymxr $S/s2c/tunes2/x2.ymxr"
for a in "" -abs; do
  sh $R/scripts/rig.sh -map -ticked $a -frames120 $ALL > $R/logs/cut-$1-tick$a.log 2>&1 &
  sh $R/scripts/rig.sh -map -ticked $a -frames300 $O14 > $R/logs/cut-$1-tick300$a.log 2>&1 &
  sh $R/scripts/rig.sh -map -advance $a -frames300 $ALL > $R/logs/cut-$1-adv$a.log 2>&1 &
done
wait
