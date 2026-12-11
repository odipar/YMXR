#!/bin/sh
# The final checks on $D/$1 (fin or merge), into logs/f-$1-*.log
S=/private/tmp/claude-504/s/030295990810/scratchpad
D=$S/ccost
T=$1
sh $D/s2d.sh $T &
sh $D/spots3f.sh $T &
sh $D/split.sh $T &
wait
echo done > $D/logs/f-$T-done.txt
