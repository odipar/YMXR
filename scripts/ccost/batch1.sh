#!/bin/sh
D=/private/tmp/claude-504/s/030295990810/scratchpad/ccost
export TREE=$D/$1
sh $D/c1.sh tick pc -$1 &
sh $D/c1.sh tick abs -$1 &
sh $D/spots.sh $1 cuts &
wait
echo done > $D/logs/batch-$1.txt
