#!/bin/sh
# spot.sh NAME: -map -ticked of z1 to z4 on z2/tree, then the profile at
# 600 frames; logs/NAME-ticked.log and logs/NAME-hot.log.
W=/Users/rapido/git/YMXR-473-work
Z=$W/rap/tunes/z
cd $W/z2
sh rig.sh -map -ticked $Z/z1.ymxr $Z/z2.ymxr $Z/z3.ymxr $Z/z4.ymxr > logs/$1-ticked.log 2>&1
tail -1 logs/$1-ticked.log | cut -c1-400
env TUNES="$Z/z1.ymxr $Z/z2.ymxr $Z/z3.ymxr $Z/z4.ymxr" FRAMES=600 SUM=30 TOP=2 sh prof/hot.sh > logs/$1-hot.log 2>&1
grep "G 0" logs/$1-hot.log
