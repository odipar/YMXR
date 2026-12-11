#!/bin/sh
# Every check on the base tree, the summaries before the change.
R=/private/tmp/claude-504/s/030295990810/scratchpad/rap
export TREE=$R/base
sh $R/scripts/cuts.sh base &
sh $R/scripts/refol.sh base &
wait
sh $R/scripts/defer.sh base
sh $R/scripts/split.sh base
echo done > $R/logs/base.done
