#!/bin/sh
# after.sh: the runs after the final set, one at a time.
S=/Users/rapido/git/YMXR-473-work/z2
Z=/Users/rapido/git/YMXR-473-work/rap/tunes/z
T=$S/tunes
cd $S
P="$T/p1.ymxr $T/p2.ymxr $T/p3.ymxr $T/p4.ymxr $T/p5.ymxr $T/p6.ymxr $T/p7.ymxr $T/p8.ymxr $T/p9.ymxr $T/p10.ymxr $T/p11.ymxr $T/p12.ymxr $T/p13.ymxr $T/p14.ymxr"
sh rig.sh -map -ticked $T/p13.ymxr $T/p14.ymxr > logs/probe-1314.log 2>&1
TREE=$S/base sh rig.sh -map -ticked $T/p13.ymxr $T/p14.ymxr > logs/probe-base1314.log 2>&1
sh rig.sh -map -ticked -abs $P > logs/probe-abs.log 2>&1
echo probes done
env TUNES="$Z/z1.ymxr $Z/z2.ymxr $Z/z3.ymxr $Z/z4.ymxr" FRAMES=3000 SUM=90 TOP=2 sh prof/hot.sh > logs/final-hot.log 2>&1
echo hot done
env TREE=$S/tb TUNES="$Z/z4.ymxr" FRAMES=24 SUM=12 TOP=2 TRACE=1 sh prof/hot.sh > logs/tb-z4-frames.log 2>&1
echo tb done
TREE=$S/base sh split11.sh base
sh split11.sh tree
echo all done
