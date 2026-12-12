#!/bin/sh
# queue.sh PID: after the process PID ends, the runs of each tree one at
# a time: static checks of tree-core, then for each tree the -split runs
# and the correctness runs; logs in mem/logs.
W=/Users/rapido/git/YMXR-473-work
M=$W/mem
while kill -0 $1 2>/dev/null; do sleep 20; done
cd $M
sh tools/static.sh $M/tree-core core > logs/core-static.out 2>&1
sh tools/split.sh $M/tree-bound bound
K=$M/tree-bound/doc/conformance/tunes
ALL="$(ls $K/*.ymxr | grep -v wrong-version) $M/tree-bound/ym/test/*.ym $W/s4impl/fix/*.ymxr $W/rap/tunes/z/z1.ymxr $W/rap/tunes/z/z2.ymxr $W/rap/tunes/z/z3.ymxr $W/rap/tunes/z/z4.ymxr"
TREE=$M/tree-bound sh tools/frames.sh -map -advance $ALL > logs/bound-frames-map.log 2>&1
TREE=$M/tree-bound sh tools/frames.sh -map -advance -abs $ALL > logs/bound-frames-mapabs.log 2>&1
TREE=$M/tree-bound sh tools/frames.sh -advance $ALL > logs/bound-frames-plain.log 2>&1
sh tools/split.sh $M/tree-packed packed
sh tools/runs.sh $M/tree-packed packed-runs
sh tools/split.sh $M/tree-wsone wsone
sh tools/runs.sh $M/tree-wsone wsone-runs
sh tools/split.sh $M/tree-core core
sh tools/runs.sh $M/tree-core core-runs
echo done > logs/queue-done
