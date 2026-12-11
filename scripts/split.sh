#!/bin/sh
# The bound set of the merged worktree, after km/runs.sh: decision 2's
# check, -map -split on every built tune, PCREL then -abs.
W=/Users/rapido/git/YMXR-473-work
L=$W/km/logs; mkdir -p $L
TREE=$HOME/git/YMXR-473 sh $W/kb/rig.sh -map -split > $L/split-map.log 2>&1
TREE=$HOME/git/YMXR-473 sh $W/kb/rig.sh -map -split -abs > $L/split-map-abs.log 2>&1
echo done > $L/split-done
