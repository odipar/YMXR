#!/bin/sh
# Stage 2d's spot2, adv and ends on TREE ($1 the tag): logs/f-s2d.log
S=/private/tmp/claude-504/s/030295990810/scratchpad
D=/private/tmp/claude-504/s/030295990810/scratchpad/s4impl
R=$HOME/git/YMXR-473
K=$R/doc/conformance/tunes
F=$S/s2cd-design/tunes
Q=$S/s2dimpl/tunes
{
for a in "" -abs; do
  echo "== square-sync -ticked $a"
  sh $D/rig.sh -map -ticked $a $Q/square-sync.ymxr 2>&1 | tail -4
done
for m in -advance -ticked; do
  for a in "" -abs; do
    echo "== sync $m $a"
    sh $D/rig.sh -map $m $a -frames300 $K/sync-heads.ymxr $K/sync-targets.ymxr $F/sync-copies-nodefer.ymxr $F/sync-start-copies-nodefer.ymxr $K/sync-even.ymxr $K/sync-starts.ymxr 2>&1 | tail -8
  done
done
for a in "" -abs; do
  echo "== -advance largest $a"
  sh $D/rig.sh -map -advance $a $Q/square-sync.ymxr $K/copy-from-frame.ymxr $F/copy-copy-from-frame-on-a-register-of-each-ki.ymxr $F/copy-copy-from-frame-on-targets-of-two-and-th.ymxr $F/copy-copy-from-frame-beside-a-mapped-source-i.ymxr $F/copy-copy-from-frame-through-transformations--nodefer.ymxr $F/sync-copies-nodefer.ymxr $F/sync-start-copies-nodefer.ymxr 2>&1 | grep "tunes, " | cut -c1-260
done
for a in "" -abs; do
  echo "== -advance ends $a"
  sh $D/rig.sh -map -advance $a $Q/square-sync.ymxr $K/copy-from-frame.ymxr $K/sync-copies.ymxr $K/sync-start-copies.ymxr $F/copy-copy-from-frame-on-a-register-of-each-ki.ymxr $F/copy-copy-from-frame-on-targets-of-two-and-th.ymxr $F/copy-copy-from-frame-beside-a-mapped-source-i.ymxr $F/copy-copy-from-frame-through-transformations--nodefer.ymxr $F/sync-copies-nodefer.ymxr $F/sync-start-copies-nodefer.ymxr 2>&1 | grep -v "left to pass 3b$" | tail -6
done
} > $D/logs/f-s2d.log 2>&1
