#!/bin/sh
D=/private/tmp/claude-504/s/030295990810/scratchpad/s2dimpl
K=/Users/rapido/git/YMXR-473/doc/conformance/tunes
F=/private/tmp/claude-504/s/030295990810/scratchpad/s2cd-design/tunes
for a in "" -abs; do
  echo "== -advance largest $a"
  sh $D/rig.sh -map -advance $a $D/tunes/square-sync.ymxr $K/copy-from-frame.ymxr $K/sync-copies.ymxr $K/sync-start-copies.ymxr $F/copy-copy-from-frame-on-a-register-of-each-ki.ymxr $F/copy-copy-from-frame-on-targets-of-two-and-th.ymxr $F/copy-copy-from-frame-beside-a-mapped-source-i.ymxr $F/copy-copy-from-frame-through-transformations--nodefer.ymxr $F/sync-copies-nodefer.ymxr $F/sync-start-copies-nodefer.ymxr 2>&1 | grep -v "left to pass 3b$" | tail -6
done
sh $D/spots.sh spots-2d.log
