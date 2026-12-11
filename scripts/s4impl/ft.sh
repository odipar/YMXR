#!/bin/sh
# -split of four-timers, V9 and gap with and without -map, PCREL and -abs,
# into logs/ft<map><abs>.log
D=/private/tmp/claude-504/s/030295990810/scratchpad/s4impl
S=/private/tmp/claude-504/s/030295990810/scratchpad
K=$HOME/git/YMXR-473/doc/conformance/tunes
T="$K/four-timers.ymxr $S/s3d/tunes/v9-four-timers-with-a-select-while-the-marked-source-plays.ymxr $S/s3b/tunes/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr"
for m in "" -map; do for a in "" -abs; do
  sh $D/rig.sh $m $a -split $T > $D/logs/ft$m$a.log 2>&1 &
done; done
wait
