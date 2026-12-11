#!/bin/sh
# The deferred cases and the kit's deferred tune, -ticked and -advance,
# PCREL and -abs, without -map, into logs/s4<tag><mode><abs>.log; $1 the tag.
C=/private/tmp/claude-504/s/030295990810/scratchpad/s4cost
F=/private/tmp/claude-504/s/030295990810/scratchpad/s4impl/fix
K=${TREE:-$C/tree}/doc/conformance/tunes
for r in -ticked -advance; do for a in "" -abs; do
  sh $C/rig.sh $r $a $F/*.ymxr $K/deferred.ymxr > $C/logs/s4$1$r$a.log 2>&1 &
done; done
wait
for f in $C/logs/s4$1-ticked.log $C/logs/s4$1-ticked-abs.log $C/logs/s4$1-advance.log $C/logs/s4$1-advance-abs.log; do
  echo "== $f"; grep -v "^[^ ]* *left out:" $f | cut -c1-300 | tail -3
done
