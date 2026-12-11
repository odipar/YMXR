#!/bin/sh
D=/private/tmp/claude-504/s/030295990810/scratchpad/ccost
sh $D/final.sh fin &
sh $D/final.sh merge &
TREE=$D/fin sh $D/ft.sh fin
wait
while pgrep -f "spotsall.sh fin" > /dev/null; do sleep 20; done
echo done > $D/logs/runrest.txt
