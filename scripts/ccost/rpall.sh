#!/bin/sh
# rprof.py on the cut tunes: rpall.sh TAG [ABS]; TREE the tree; logs/rp-TAG-<n>.log
D=/private/tmp/claude-504/s/030295990810/scratchpad/ccost
S=/private/tmp/claude-504/s/030295990810/scratchpad
for p in $S/s2c/tunes/*.ymxr $S/s2c/tunes2/x1.ymxr $S/s2c/tunes2/x2.ymxr; do
  n=$(basename $p | cut -c1-2)
  ( cd $D/tools && WORK=$D/work-rp-$1-$n MAP=1 ABS=$2 TOP=${TOP:-2} FR=${FR:-300} python3 rprof.py ${FR:-300} $p > $D/logs/rp-$1-$n.log 2>&1; rm -rf $D/work-rp-$1-$n ) &
  sleep 1
  while [ $(pgrep -f "rprof.py" | wc -l) -ge ${N:-3} ]; do sleep 3; done
done
wait
