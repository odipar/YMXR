#!/bin/sh
# The checks at the end of pass 2c-3 on the worktree, in waves
D=/private/tmp/claude-504/s/030295990810/scratchpad/s4impl
for r in tick tick14 adv; do for m in pc abs; do sh $D/c1.sh $r $m & done; done
sh $D/cores473.sh $HOME/git/YMXR-473 > $D/logs/cores473.log 2>&1 &
wait
sh $D/s2d.sh &
sh $D/spots3f.sh &
sh $D/ft.sh
sh $D/fsplit.sh
wait
sh $D/rig.sh -map -ticked -frames120 $D/tunes3/*.ymxr > $D/logs/spot-y-pc.log 2>&1 &
sh $D/rig.sh -map -ticked -abs -frames120 $D/tunes3/*.ymxr > $D/logs/spot-y-abs.log 2>&1 &
wait
echo finished
