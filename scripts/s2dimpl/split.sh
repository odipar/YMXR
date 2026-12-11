#!/bin/sh
D=/private/tmp/claude-504/s/030295990810/scratchpad/s2dimpl
K=/Users/rapido/git/YMXR-473/doc/conformance/tunes
for a in "" -abs; do
  echo "== -split $a"
  sh $D/rig.sh -map -split $a $D/tunes/square-sync.ymxr $K/sync-even.ymxr $K/sync-starts.ymxr $K/copy-from-frame.ymxr /private/tmp/claude-504/s/030295990810/scratchpad/s2cd-design/tunes/copy-copy-from-frame-on-a-register-of-each-ki.ymxr /private/tmp/claude-504/s/030295990810/scratchpad/s2cd-design/tunes/sync-copies-nodefer.ymxr 2>&1 | tail -14
done
