#!/bin/sh
# The stop_row check on the tree (core as fpass leaves it, FX_FSTOP written
# at each start), and every group on base0 for the reference.
E=/private/tmp/claude-504/s/030295990810/scratchpad/fpass2
for g in fix lk songs deeper sq s2d s2dsp; do
  YMXR_ROW_CHECK=1 TAG=-rc $E/spots.sh tree $g &
  $E/spots.sh base0 $g &
  while [ $(pgrep -f "spots.sh" | wc -l) -ge 8 ]; do sleep 3; done
done
wait
echo done > $E/logs/rcall.txt
