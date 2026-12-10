#!/bin/sh
# -abs -ticked over each whole RhYMe tune and 100 frames past its end, and
# Imperium whole under -hostc.
D=/private/tmp/claude-504/s/030295990810/scratchpad/rigport
$D/tools/rig.sh whole-ANewSound.log -abs -ticked -frames4196 "$D/tunes/A New Sound.ymxr" &
$D/tools/rig.sh whole-Flashback.log -abs -ticked -frames11236 "$D/tunes/En Route - Flashback.ymxr" &
$D/tools/rig.sh whole-Ineedrest.log -abs -ticked -frames10852 "$D/tunes/I need rest.ymxr" &
$D/tools/rig.sh whole-Imperium-hostc.log -abs -ticked -hostc -frames17788 "$D/tunes/Imperium.ymxr" &
wait
echo whole done
