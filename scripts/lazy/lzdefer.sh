#!/bin/sh
# lz.py over the deferred cases and deferred.ymxr without -map on $TREE
# (tree: 0243bd7 and the cost study), PCREL: logs/lzd-<name>.log
R=/private/tmp/claude-504/s/030295990810/scratchpad/lazy
F=/private/tmp/claude-504/s/030295990810/scratchpad/s4impl/fix
export TREE=${TREE:-$R/tree} YMXR_JVM_FLAGS=-Djava.io.tmpdir=$R/tmp TMPDIR=$R/tmp
for f in $F/*.ymxr $TREE/doc/conformance/tunes/deferred.ymxr; do
  k=$(basename $f .ymxr | cut -c1-40)
  ( WORK=$R/tmp/wd-$k; mkdir -p $WORK; export WORK; MAP=0 python3 $R/tools/lz.py 300 $f > $R/logs/lzd-$k.log 2>&1; rm -rf $WORK ) &
done
wait
