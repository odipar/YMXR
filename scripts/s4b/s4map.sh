#!/bin/sh
# The kit's tunes with deferred starts that need -map and the deferring
# cut cases, -map, -ticked and -advance, PCREL and -abs, into
# logs/m4<mode><abs>.log
D=/private/tmp/claude-504/s/030295990810/scratchpad/s4b
K=$HOME/git/YMXR-473/doc/conformance/tunes
T="$K/cuts.ymxr $K/mapped.ymxr $K/sync.ymxr $K/sync-copies.ymxr $K/sync-start-copies.ymxr $K/sync-volume.ymxr $D/cuts/*.ymxr"
for r in -ticked -advance; do for a in "" -abs; do
  sh $D/rig.sh -map $r $a $T > $D/logs/m4$r$a.log 2>&1 &
done; done
wait
for f in $D/logs/m4-ticked.log $D/logs/m4-ticked-abs.log $D/logs/m4-advance.log $D/logs/m4-advance-abs.log; do
  echo "== $f"; grep -v "^[^ ]* *left out:" $f | cut -c1-300 | tail -3
done
