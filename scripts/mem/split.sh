#!/bin/sh
# split.sh TREE TAG [FLAGS]: -split on the kit and the eleven tunes of
# ym/test, without the lookup and with it (-map), logs in
# mem/logs/TAG-split.log and TAG-split-map.log; FLAGS go to both runs.
W=/Users/rapido/git/YMXR-473-work
M=$W/mem
T=$1; tag=$2; shift 2
K=$T/doc/conformance/tunes
export TREE=$T
KIT=$(ls $K/*.ymxr | grep -v wrong-version)
sh $M/tools/rig.sh -split "$@" $KIT $T/ym/test/*.ym > $M/logs/$tag-split.log 2>&1
sh $M/tools/rig.sh -map -split "$@" $KIT $T/ym/test/*.ym > $M/logs/$tag-split-map.log 2>&1
echo done > $M/logs/$tag-split-done
