#!/bin/sh
D=/private/tmp/claude-504/s/030295990810/scratchpad/ccost
export TREE=$D/fin
for k in tick tick14 adv; do for m in pc abs; do sh $D/c1.sh $k $m -fin & done; done
wait
N=3 sh $D/spotsall.sh fin
sh $D/final.sh fin &
sh $D/final.sh merge &
TREE=$D/fin sh $D/ft.sh fin
wait
echo done > $D/logs/runall.txt
