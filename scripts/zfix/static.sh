#!/bin/sh
# static.sh TREE TAG: the static checks of the tree at TREE, logs in
# zfix/logs/TAG-*: the plain cores against 2628548, the buffered variants
# assembled, the pc-relative reach, the pad of Pieces.cut and the indexed
# mode's displacements.
A=/Users/rapido/git/YMXR-473-work/zfix
T=$1
L=$A/logs
sh $A/tools/cores473.sh $T > $L/$2-cores.log 2>&1
sh $A/tools/bvar.sh $T > $L/$2-bvar.log 2>&1
sh $A/tools/reachall.sh $T > $L/$2-reach.log 2>&1
sh $A/tools/padall.sh $T > $L/$2-pad.log 2>&1
sh $A/tools/disp8all.sh $T > $L/$2-disp8.log 2>&1
echo "cores: $(tail -1 $L/$2-cores.log)"
echo "bvar: $(grep -c FAILED $L/$2-bvar.log) failing of $(wc -l < $L/$2-bvar.log)"
echo "reach: $(wc -l < $L/$2-reach.log) lines"
echo "pad: $(grep -c "padfar 0" $L/$2-pad.log) of 32 padfar 0, nearest $(sed "s/.*nearest \([0-9]*\).*/\1/" $L/$2-pad.log | sort -n | tail -1)"
echo "disp8: $(tail -1 $L/$2-disp8.log)"
