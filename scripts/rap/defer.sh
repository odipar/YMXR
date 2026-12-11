#!/bin/sh
# The deferred cases and the kit's deferred tune, -ticked and -advance,
# PCREL and -abs, with and without -map: logs/df-<tag><map><run><abs>.log;
# TREE the tree.
R=/private/tmp/claude-504/s/030295990810/scratchpad/rap
F=/private/tmp/claude-504/s/030295990810/scratchpad/s4impl/fix
K=${TREE:-$R/tree}/doc/conformance/tunes
for m in "" -map; do for r in -ticked -advance; do for a in "" -abs; do
  sh $R/scripts/rig.sh $m $r $a $F/*.ymxr $K/deferred.ymxr > $R/logs/df-$1$m$r$a.log 2>&1 &
done; done; done
wait
