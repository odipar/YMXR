#!/bin/sh
# Spot runs of the tree TREE, logs tagged $1: -split of x1, x2, cut.ymxr and
# z1 to z4 under -map, PCREL and -abs; -map -ticked and -advance of y1 to
# y6, z1 to z4, x1 and x2; -map -ticked of the deferred tunes.
S=/private/tmp/claude-504/s/030295990810/scratchpad
M=$S/rapm
K=$TREE/doc/conformance/tunes
Z=$S/rap/tunes/z
Y=$S/rap/tunes/s2c3
F=$S/s4impl/fix
X="$S/s2c/tunes2/x1.ymxr $S/s2c/tunes2/x2.ymxr"
R="sh $M/scripts/rig.sh"
$R -map -split $X $K/cut.ymxr $Z/*.ymxr > $M/logs/sp-$1-xz.log 2>&1 &
$R -map -split -abs $X $K/cut.ymxr $Z/*.ymxr > $M/logs/sp-$1-xz-abs.log 2>&1 &
$R -map -ticked $Y/*.ymxr $Z/*.ymxr $X > $M/logs/tick-$1-yz.log 2>&1 &
$R -map -advance $Y/*.ymxr $Z/*.ymxr $X > $M/logs/adv-$1-yz.log 2>&1 &
$R -map -ticked $F/*.ymxr $K/deferred.ymxr > $M/logs/tick-$1-fixmap.log 2>&1 &
wait
