#!/bin/sh
# figs.sh: the -split figures of mbase and tree side by side, the test
# frames' line and F of each run.
L=/Users/rapido/git/YMXR-473-work/a28/logs
for r in fix102 fixmap102 fix506 fixmap506 kit506 fixmap2048 kit16384; do
  for t in mbase tree; do
    f=$L/split-$t-$r.log
    [ -f $f ] || { echo "$t $r: not run"; continue; }
    echo "$t $r: $(grep '^G ' $f | cut -c1-200) | $(grep '^F:' $f | cut -c1-60) | $(tail -1 $f | cut -c1-160)"
  done
done
