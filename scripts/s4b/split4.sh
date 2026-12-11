#!/bin/sh
# -split -map of every deferred tune: the 20 cases, the kit's 7 tunes with
# deferred starts and the 4 deferring cut cases, PCREL and -abs, into
# logs/split4<abs>.log
D=/private/tmp/claude-504/s/030295990810/scratchpad/s4b
K=$HOME/git/YMXR-473/doc/conformance/tunes
T="$D/fix/*.ymxr $K/deferred.ymxr $K/cuts.ymxr $K/mapped.ymxr $K/sync.ymxr $K/sync-copies.ymxr $K/sync-start-copies.ymxr $K/sync-volume.ymxr $D/cuts/*.ymxr"
for a in "" -abs; do
  sh $D/rig.sh -map -split $a $T > $D/logs/split4$a.log 2>&1 &
done
wait
