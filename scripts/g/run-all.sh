#!/bin/sh
. /private/tmp/claude-504/s/030295990810/scratchpad/g/scripts/env.sh
for dir in "$@"; do
  for m in st ste; do
    $D/scripts/run.sh $D/work/$dir $m 800
    python3 -I $D/scripts/analyze.py $D/work/$dir $m > $D/work/$dir/an-$m.txt 2>&1
    head -1 $D/work/$dir/an-$m.txt | cut -c1-400
  done
done
