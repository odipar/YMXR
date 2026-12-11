#!/bin/sh
# Every check of fpass2 on the tree against base0, and the margins of
# base0, fp1 (fpass) and the tree.
E=/private/tmp/claude-504/s/030295990810/scratchpad/fpass2
cd $E
( $E/cores473.sh $E/tree > $E/logs/cores473.log 2>&1
  $E/bvar2b.sh $E/base0 > $E/logs/bvar-base0.log 2>&1
  $E/bvar2b.sh $E/tree > $E/logs/bvar-tree.log 2>&1 ) &
for g in fix lk songs deeper sq s2d s2dsp; do
  $E/spots.sh tree $g &
  while [ $(pgrep -f "spots.sh" | wc -l) -ge 7 ]; do sleep 3; done
done
wait
for t in base0 fp1 tree; do
  for s in fixtures "A New Sound" "Deeper - DDrums" "En Route - Flashback" "En Route - The players" "I need rest" Dopaminehufter; do
    printf '%s\t%s\n' "$t" "$s"
  done
done | while IFS="$(printf '\t')" read t s; do
  while [ $(pgrep -f prof3.py | wc -l) -ge 7 ]; do sleep 5; done
  $E/margins.sh "$t" "$s" &
  sleep 2
done
wait
echo done > $E/logs/runall2.txt
