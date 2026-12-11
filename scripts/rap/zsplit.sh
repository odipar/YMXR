#!/bin/sh
# -map -split of the resolve's spot tunes, PCREL and -abs, on base and
# tree: logs/sp-<tree>-z<abs>.log.
R=/private/tmp/claude-504/s/030295990810/scratchpad/rap
Z="$R/tunes/z/z1.ymxr $R/tunes/z/z2.ymxr $R/tunes/z/z3.ymxr $R/tunes/z/z4.ymxr"
for t in base tree; do for a in "" -abs; do
  TREE=$R/$t sh $R/scripts/rig.sh -map -split $a $Z > $R/logs/sp-$t-z$a.log 2>&1 &
done; done
wait
