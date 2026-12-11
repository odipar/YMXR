#!/bin/sh
D=/private/tmp/claude-504/s/030295990810/scratchpad/s2dimpl
K=/Users/rapido/git/YMXR-473/doc/conformance/tunes
F=/private/tmp/claude-504/s/030295990810/scratchpad/s2cd-design/tunes
for m in -advance -ticked; do
  for a in "" -abs; do
    echo "== $m $a"
    sh $D/rig.sh -map $m $a -frames60 $K/copy-from-frame.ymxr $F/copy-copy-from-frame-on-a-register-of-each-ki.ymxr $F/copy-copy-from-frame-on-targets-of-two-and-th.ymxr $F/copy-copy-from-frame-beside-a-mapped-source-i.ymxr $F/copy-copy-from-frame-replaced-and-replacing-a-nodefer.ymxr $F/copy-copy-from-frame-through-transformations--nodefer.ymxr 2>&1 | tail -9
  done
done
