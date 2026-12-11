#!/bin/sh
# Every check and margin of the pass, base and tree: logs/ in $D.
D=/private/tmp/claude-504/s/030295990810/scratchpad/fpass
cd $D
date > $D/logs/runall.txt
( $D/cores473.sh $D/tree > $D/logs/cores473.log 2>&1
  $D/bvar2b.sh $D/base > $D/logs/bvar-base.log 2>&1
  $D/bvar2b.sh $D/tree > $D/logs/bvar-tree.log 2>&1 ) &
for t in base tree; do for g in songs deeper sq; do $D/spots.sh $t $g & done; done
wait
date >> $D/logs/runall.txt
for t in base tree; do
  for s in fixtures "A New Sound" "Deeper - DDrums" "En Route - Flashback" "En Route - The players" "I need rest" Dopaminehufter; do
    printf '%s\t%s\n' "$t" "$s"
  done
done | while IFS="$(printf '\t')" read t s; do
  while [ $(pgrep -f prof3.py | wc -l) -ge 7 ]; do sleep 5; done
  $D/margins.sh "$t" "$s" &
  sleep 2
done
wait
date >> $D/logs/runall.txt
