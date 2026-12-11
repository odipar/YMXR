#!/bin/sh
# fpass2's spot groups on the copy (TREE, default the copy's tree) as
# logs/s-$1-<group>.log, three at a time
D=/private/tmp/claude-504/s/030295990810/scratchpad/ccost
for g in fix lk songs deeper sq s2d s2dsp cuts; do
  sh $D/spots.sh $1 $g &
  sleep 2
  while [ $(pgrep -f "ccost/spots.sh" | wc -l) -ge ${N:-3} ]; do sleep 5; done
done
wait
echo done > $D/logs/spots-$1.txt
