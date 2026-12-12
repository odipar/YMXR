#!/bin/sh
# static.sh TREE TAG: the five static checks of the tree at TREE, logs in
# mem/logs/TAG-*.
M=/Users/rapido/git/YMXR-473-work/mem
T=$1
L=$M/logs
sh $M/tools/cores473.sh $T > $L/$2-cores.log 2>&1
sh $M/tools/bvar.sh $T > $L/$2-bvar.log 2>&1
sh $M/tools/reachall.sh $T > $L/$2-reach.log 2>&1
TREE=$T sh $M/tools/tails.sh > $L/$2-tails.log 2>&1
sh $M/tools/padall.sh $T > $L/$2-pad.log 2>&1
echo "cores: $(tail -1 $L/$2-cores.log)"
echo "bvar: $(grep -c FAILED $L/$2-bvar.log) failing of $(wc -l < $L/$2-bvar.log)"
echo "reach: $(wc -l < $L/$2-reach.log) lines"
echo "tails: $(grep mapdef $L/$2-tails.log | tr '\n' ' ')"
echo "pad: $(grep -c "padfar 0" $L/$2-pad.log) of 32 padfar 0, nearest $(sed "s/.*nearest \([0-9]*\).*/\1/" $L/$2-pad.log | sort -n | tail -1)"
