#!/bin/sh
# spots.sh: the six cores the reach fix changes, each under -advance on
# the kit and under -ticked on the fix set; a log a run in rfin/logs and
# a line a run in rfin/logs/spots.txt.
S=/Users/rapido/git/YMXR-473-work/rpre
R=/Users/rapido/git/YMXR-473-work/rfin
T=$HOME/git/YMXR-473-r4
K=$T/doc/conformance/tunes
KIT=$(ls $K/*.ymxr | grep -v wrong-version)
FIX=$(ls /Users/rapido/git/YMXR-473-work/s4impl/fix/*.ymxr)
: > $R/logs/spots.txt
for core in "-perf" "-cb" "-abs -cb" "-perf -cb" "-perf -abs" "-perf -abs -cb"; do
  tag=$(echo "$core" | tr -d ' -')
  for mode in advance ticked; do
    log=$R/logs/spot-$tag-$mode.log
    start=$(date +%s)
    if [ $mode = advance ]; then
      sh $S/rig.sh -advance $core -defer -map -j6 $KIT > $log 2>&1 < /dev/null
    else
      sh $S/rig.sh -ticked $core -defer -map -j6 $FIX > $log 2>&1 < /dev/null
    fi
    echo "$core -defer -map -$mode: exit $?, $(( $(date +%s) - start )) s, $(tail -1 $log | cut -c1-160)" >> $R/logs/spots.txt
  done
done
cat $R/logs/spots.txt
