#!/bin/sh
# After queue2.sh, one at a time: the bound set of base, PCREL then -abs;
# hot.py at G 512 -map on the near case and the replaced start, tree then
# base; fix -advance of base, for FRAME_MAX.
A=/Users/rapido/git/YMXR-473-work/arm2
W=/Users/rapido/git/YMXR-473-work
F=$W/s4impl/fix
TREE=$A/base sh $A/rig.sh -map -split > $A/logs/base-bound-map.log 2>&1
TREE=$A/base sh $A/rig.sh -map -split -abs > $A/logs/base-bound-map-abs.log 2>&1
T="$F/a-deferred-start-through-a-mapping-in-both-banks.ymxr $F/a-pending-start-replaced-by-one-through-a-mapping.ymxr"
TUNES="$T" G=512 TOP=1 SHOW=24 sh $A/prof/hot.sh > $A/logs/two-tree-512map.log 2>&1
TREE=$A/base TUNES="$T" G=512 TOP=1 SHOW=24 sh $A/prof/hot.sh > $A/logs/two-base-512map.log 2>&1
TREE=$A/base sh $A/rig.sh -advance $F/*.ymxr $A/base/doc/conformance/tunes/deferred.ymxr > $A/logs/base-fix-advance.log 2>&1
