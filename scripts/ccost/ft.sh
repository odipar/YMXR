#!/bin/sh
# -split of four-timers, V9 and gap with and without -map, PCREL and -abs:
# ft.sh TAG (TREE the tree), into logs/ft-TAG-<map><abs>.log
D=/private/tmp/claude-504/s/030295990810/scratchpad/ccost
S=/private/tmp/claude-504/s/030295990810/scratchpad
R=${TREE:-$D/tree}
K=$R/doc/conformance/tunes
T="$K/four-timers.ymxr $S/s3d/tunes/v9-four-timers-with-a-select-while-the-marked-source-plays.ymxr $S/s3b/tunes/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr"
for m in "" -map; do for a in "" -abs; do
  TREE=$R sh $D/rig.sh $m $a -split $T > $D/logs/ft-$1$m$a.log 2>&1 &
done; done
wait
