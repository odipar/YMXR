#!/bin/sh
# split11.sh NAME: -map -split of the eleven tunes of ym/test on TREE
# (default z2/tree), into logs/NAME-split11.log.
S=/Users/rapido/git/YMXR-473-work/z2
T=${TREE:-$S/tree}
Y=$T/ym/test
cd $S
sh rig.sh -map -split "$Y"/*.ym > logs/$1-split11.log 2>&1
tail -3 logs/$1-split11.log | cut -c1-300
