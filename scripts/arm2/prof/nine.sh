#!/bin/sh
# nine.sh TAG G FLAGS: the single-event fix tunes of target 1 profiled at
# G (hot.py), log in arm2/logs/nine-TAG-G<flags>.log.
A=/Users/rapido/git/YMXR-473-work/arm2
F=/Users/rapido/git/YMXR-473-work/s4impl/fix
tag=$1; g=$2; shift 2
fl="$*"; nm=$(echo "$fl" | tr -d ' -')
T=""
for t in a-fall-after-a-loop-on-imer- a-fall-after-a-loop-the-place-kept-modulo- a-fall-after-a-loop \
  a-fall-after-a-square a-fall-after-one-row a-remap-of-a-square-while-a-start-is-pending-the-frames-at-z \
  a-retune-before-the-switch a-stop-before-the-switch a-start-before-the-switch; do T="$T $F/$t.ymxr"; done
TUNES="$T" FLAGS="$fl" G=$g TOP=${TOP:-1} sh $A/prof/hot.sh > $A/logs/nine-$tag-$g$nm.log 2>&1
