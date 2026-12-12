#!/bin/sh
# runs.sh: the correctness runs, one at a time, logs in zfix/logs/final:
# -map -defer -ticked of the tree and of base on z1 to z4, the probes,
# the fix set and the kit; then the tree's -map -ticked on the same sets,
# -map -ticked -near2048 on the fix set and -map -advance on the kit.
S=/Users/rapido/git/YMXR-473-work/zfix
W=/Users/rapido/git/YMXR-473-work
K=$S/tree/doc/conformance/tunes
Z=$W/rap/tunes/z
L=$S/logs/final; mkdir -p $L
R="sh $S/rig.sh"
set_z="$Z/z1.ymxr $Z/z2.ymxr $Z/z3.ymxr $Z/z4.ymxr"
set_p=$(ls $W/z2/tunes/p*.ymxr | sort -V | tr '\n' ' ')
set_f=$(ls $W/s4impl/fix/*.ymxr | tr '\n' ' ')
set_k=$(ls $K/*.ymxr | tr '\n' ' ')
for tree in tree base; do
  for s in z p f k; do
    eval "tunes=\$set_$s"
    TREE=$S/$tree $R -map -defer -ticked $tunes > $L/$tree-defer-$s.log 2>&1
  done
done
for s in z p f k; do
  eval "tunes=\$set_$s"
  $R -map -ticked $tunes > $L/tree-map-$s.log 2>&1
done
$R -map -ticked -near2048 $set_f > $L/tree-near-f.log 2>&1
$R -map -advance $set_k > $L/tree-advance-k.log 2>&1
echo done > $L/done
