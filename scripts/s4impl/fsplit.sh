#!/bin/sh
# -split of the cut tunes and of V1 to V8, V9 and square-sync, -map,
# PCREL and -abs, and V1 to V9 without -map: logs/f-split-<group><mode>.log
D=/private/tmp/claude-504/s/030295990810/scratchpad/s4impl
S=/private/tmp/claude-504/s/030295990810/scratchpad
CUTS="$(ls $S/s2c/tunes/*.ymxr | tr '\n' ' ') $S/s2c/tunes2/x1.ymxr $S/s2c/tunes2/x2.ymxr"
V="$(ls $S/s3b/tunes/map-v*.ymxr $S/s3d/tunes/map-v*.ymxr $S/s3d/tunes/v9-*.ymxr | tr '\n' ' ')"
SQ=$S/s2dimpl/tunes/square-sync.ymxr
for a in "" -abs; do
  sh $D/rig.sh -map $a -split $CUTS > $D/logs/f-split-cuts-map$a.log 2>&1 &
  sh $D/rig.sh -map $a -split $V $SQ > $D/logs/f-split-v-map$a.log 2>&1 &
  sh $D/rig.sh $a -split $V > $D/logs/f-split-v$a.log 2>&1 &
done
wait
