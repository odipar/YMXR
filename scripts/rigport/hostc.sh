#!/bin/sh
# The 60 and 70 Hz variants under -hostc and -hostc200, 3000 frames, -abs;
# plays-once PC-relative; then pass 3f's spots on the after tree.
D=/private/tmp/claude-504/s/030295990810/scratchpad/rigport
for t in rate60-four-timers rate60-gap rate70-four-timers rate70-gap; do
  for m in -hostc -hostc200; do
    $D/tools/rig.sh "h-$t$m.log" -abs -ticked $m "$D/tunes/$t.ymxr"
  done
done
$D/tools/rig.sh once-pc.log -ticked "$D/after/doc/conformance/tunes/plays-once.ymxr"
cd $D && ONLY="map plain long dopa rates length tau" tools/spots.sh after-all.log after
echo hostc done
