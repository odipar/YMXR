#!/bin/sh
# The deferred cases and the kit's deferred tune, -ticked and -advance,
# PCREL and -abs, with the map flag $1 ("" or -map), into logs/s4<map><mode><abs>.log
D=/private/tmp/claude-504/s/030295990810/scratchpad/s4impl
K=$HOME/git/YMXR-473/doc/conformance/tunes
for r in -ticked -advance; do for a in "" -abs; do
  sh $D/rig.sh $1 $r $a $D/fix/*.ymxr $K/deferred.ymxr > $D/logs/s4$1$r$a.log 2>&1 &
done; done
wait
for f in $D/logs/s4$1-ticked.log $D/logs/s4$1-ticked-abs.log $D/logs/s4$1-advance.log $D/logs/s4$1-advance-abs.log; do
  echo "== $f"; grep -v "^[^ ]* *left out:" $f | cut -c1-300 | tail -3
done
