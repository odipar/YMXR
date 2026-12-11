#!/bin/sh
# -split margins on TREE $D/$1: the cut tunes, the V fixtures, the RhYMe
# songs and square-sync, -map PCREL and -abs, and the songs without -map
# too: logs/f-$1-split-<group><mode>.log
S=/private/tmp/claude-504/s/030295990810/scratchpad
D=$S/ccost
R=$D/$1
CUTS="$(ls $S/s2c/tunes/*.ymxr | tr '\n' ' ') $S/s2c/tunes2/x1.ymxr $S/s2c/tunes2/x2.ymxr"
V="$(ls $S/s3b/tunes/map-v*.ymxr $S/s3d/tunes/map-v*.ymxr $S/s3d/tunes/v9-*.ymxr | tr '\n' ' ')"
SQ=$S/s2dimpl/tunes/square-sync.ymxr
for a in "" -abs; do
  TREE=$R sh $D/rig.sh -map $a -split $CUTS > $D/logs/f-$1-split-cuts-map$a.log 2>&1 &
  TREE=$R sh $D/rig.sh -map $a -split $V $SQ > $D/logs/f-$1-split-v-map$a.log 2>&1 &
  wait
  TREE=$R sh $D/rig.sh -map $a -split "$S/rhyme/out/ymxr/"*.ymxr > $D/logs/f-$1-split-rhyme-map$a.log 2>&1 &
  TREE=$R sh $D/rig.sh $a -split "$S/rhyme/out/ymxr/"*.ymxr > $D/logs/f-$1-split-rhyme$a.log 2>&1 &
  wait
done
