#!/bin/sh
# runs2.sh: after runs.sh, base's -map -ticked on the same four sets, for
# the comparison set by set; logs in zfix/logs/final.
S=/Users/rapido/git/YMXR-473-work/zfix
W=/Users/rapido/git/YMXR-473-work
K=$S/tree/doc/conformance/tunes
Z=$W/rap/tunes/z
L=$S/logs/final
R="sh $S/rig.sh"
set_z="$Z/z1.ymxr $Z/z2.ymxr $Z/z3.ymxr $Z/z4.ymxr"
set_p=$(ls $W/z2/tunes/p*.ymxr | sort -V | tr '\n' ' ')
set_f=$(ls $W/s4impl/fix/*.ymxr | tr '\n' ' ')
set_k=$(ls $K/*.ymxr | tr '\n' ' ')
for s in z p f k; do
  eval "tunes=\$set_$s"
  TREE=$S/base $R -map -ticked $tunes > $L/base-map-$s.log 2>&1
done
echo done > $L/done2
