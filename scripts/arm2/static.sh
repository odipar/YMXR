#!/bin/sh
# static.sh TAG: the static checks of arm2/tree, logs in arm2/logs/TAG-*.
A=/Users/rapido/git/YMXR-473-work/arm2
T=$A/tree
L=$A/logs
sh $A/tools/cores473.sh $T > $L/$1-cores.log 2>&1
sh $A/tools/bvar.sh $T > $L/$1-bvar.log 2>&1
sh $A/tools/reachall.sh $T > $L/$1-reach.log 2>&1
TREE=$T sh $A/tools/tails.sh > $L/$1-tails.log 2>&1
sh $A/tools/padall.sh $T > $L/$1-pad.log 2>&1
echo "cores: $(tail -1 $L/$1-cores.log)"
echo "bvar: $(grep -c FAILED $L/$1-bvar.log) failing of $(wc -l < $L/$1-bvar.log)"
echo "reach: $(wc -l < $L/$1-reach.log) lines"
echo "tails: $(grep mapdefabs $L/$1-tails.log | tr '\n' ' ')"
echo "pad: $(grep -c "padfar 0" $L/$1-pad.log) of 32 padfar 0, nearest $(sed "s/.*nearest \([0-9]*\).*/\1/" $L/$1-pad.log | sort -n | tail -1)"
