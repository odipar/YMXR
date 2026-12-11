#!/bin/sh
# Every check on the copy's tree, under the tag $1.
R=/private/tmp/claude-504/s/030295990810/scratchpad/rap
export TREE=$R/tree
sh $R/scripts/cuts.sh $1 &
sh $R/scripts/refol.sh $1 &
wait
sh $R/scripts/z.sh $1 &
sh $R/scripts/defer.sh $1
wait
sh $R/scripts/split.sh $1
echo done > $R/logs/$1.done
