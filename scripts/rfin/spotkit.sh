#!/bin/sh
# spotkit.sh: -ticked -defer -map on the kit, with the plain core and
# three cores of the reach fix; a log a run, a line a run in spots.txt.
S=/Users/rapido/git/YMXR-473-work/rpre
R=/Users/rapido/git/YMXR-473-work/rfin
K=$HOME/git/YMXR-473-r4/doc/conformance/tunes
KIT=$(ls $K/*.ymxr | grep -v wrong-version)
for core in "" "-perf -cb" "-perf -abs -cb" "-cb"; do
  tag=kit$(echo "$core" | tr -d ' -')
  log=$R/logs/spot-$tag-ticked.log
  start=$(date +%s)
  sh $S/rig.sh -ticked $core -defer -map -j6 $KIT > $log 2>&1 < /dev/null
  echo "[$core] -defer -map -ticked, kit: exit $?, $(( $(date +%s) - start )) s, $(tail -1 $log | cut -c1-200)" >> $R/logs/spots.txt
done
tail -4 $R/logs/spots.txt
