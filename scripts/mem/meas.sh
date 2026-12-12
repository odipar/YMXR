#!/bin/sh
# meas.sh TREE TAG: frames.sh over the kit, the eleven tunes of ym/test,
# the fix set and z1 to z4, with -map and without, PCREL and -abs; logs
# in mem/logs/TAG-frames-*.log, each tune's frames in mem/logs/TAG-seq/.
W=/Users/rapido/git/YMXR-473-work
M=$W/mem
T=$1
K=$T/doc/conformance/tunes
export TREE=$T
KIT=$(ls $K/*.ymxr | grep -v wrong-version)
ALL="$KIT $T/ym/test/*.ym $W/s4impl/fix/*.ymxr $W/rap/tunes/z/z1.ymxr $W/rap/tunes/z/z2.ymxr $W/rap/tunes/z/z3.ymxr $W/rap/tunes/z/z4.ymxr"
mkdir -p $M/logs/$2-seq/map $M/logs/$2-seq/mapabs $M/logs/$2-seq/plain $M/logs/$2-seq/abs
FRAMESEQ=$M/logs/$2-seq/map sh $M/tools/frames.sh -map -advance $ALL > $M/logs/$2-frames-map.log
FRAMESEQ=$M/logs/$2-seq/mapabs sh $M/tools/frames.sh -map -advance -abs $ALL > $M/logs/$2-frames-mapabs.log
FRAMESEQ=$M/logs/$2-seq/plain sh $M/tools/frames.sh -advance $ALL > $M/logs/$2-frames-plain.log
FRAMESEQ=$M/logs/$2-seq/abs sh $M/tools/frames.sh -advance -abs $ALL > $M/logs/$2-frames-abs.log
echo done > $M/logs/$2-frames-done
