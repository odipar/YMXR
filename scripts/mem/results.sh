#!/bin/sh
# results.sh TAG: a tree's figures against base, from mem/logs: the
# correctness runs against arm2, the static checks, the cores' bytes, and
# the -split tables' changes.
M=/Users/rapido/git/YMXR-473-work/mem
t=$1
echo "== runs"; cat $M/logs/$t-runs/cmp 2>/dev/null
echo "== static"; cat $M/logs/$t-static.out 2>/dev/null || grep -A5 "== $t" $M/logs/q2.out
echo "== cores"; paste -d' ' $M/logs/base-cores32.log $M/logs/$t-cores32.log | awk '{print $1, $2, $9, $9-$2, $6, $13, $13-$6}'
for s in split split-map; do
  echo "== $s"; [ -f $M/logs/$t-$s.log ] && python3 $M/tools/splitcmp.py $M/logs/base-$s.log $M/logs/$t-$s.log | tail -1
  tail -1 $M/logs/$t-$s.log 2>/dev/null
done
