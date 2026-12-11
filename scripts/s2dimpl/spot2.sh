#!/bin/sh
D=/private/tmp/claude-504/s/030295990810/scratchpad/s2dimpl
K=/Users/rapido/git/YMXR-473/doc/conformance/tunes
F=/private/tmp/claude-504/s/030295990810/scratchpad/s2cd-design/tunes
for a in "" -abs; do
  echo "== square-sync -ticked $a"
  sh $D/rig.sh -map -ticked $a $D/tunes/square-sync.ymxr 2>&1 | tail -4
done
for m in -advance -ticked; do
  for a in "" -abs; do
    echo "== sync $m $a"
    sh $D/rig.sh -map $m $a -frames300 $K/sync-heads.ymxr $K/sync-targets.ymxr $F/sync-copies-nodefer.ymxr $F/sync-start-copies-nodefer.ymxr $K/sync-even.ymxr $K/sync-starts.ymxr 2>&1 | tail -8
  done
done
