#!/bin/sh
# The rig runs of the release, one after the other, each with -j6 (the
# tree's rig reads it as a tune-less flag and runs one process), logs in
# rpre/logs/TAG-NAME.log and a line each in rpre/logs/TAG-runs.txt.
#   runs.sh TAG [NAME ...]   the runs named, or all:
#   split     -split on the kit and the eleven of ym/test
#   splitmap  -map -split on the same tunes
#   splitdm   -defer -map -split on the seven kit tunes of performance.md
#   splitq4   -split on the eleven at YMXR_FLAGS=-period4
#   near      -ticked -near2048 on the fix set
#   nearmap   -map -ticked -near2048 on the fix set
#   slots     -map -advance on the kit, a line of each tune's slot
S=/Users/rapido/git/YMXR-473-work/rpre
T=${TREE:-$HOME/git/YMXR-473-r4}
K=$T/doc/conformance/tunes
KIT=$(ls $K/*.ymxr | grep -v wrong-version)
KIT7="$K/deferred.ymxr $K/mapped.ymxr $K/cut.ymxr $K/cuts.ymxr $K/copy-from-frame.ymxr"
KIT7="$KIT7 $K/sync.ymxr $K/sync-copies.ymxr"
FIX=$(ls /Users/rapido/git/YMXR-473-work/s4impl/fix/*.ymxr)
tag=${1:?tag}; shift
names=${*:-split splitmap splitdm splitq4 near nearmap slots}
mkdir -p $S/logs
for n in $names; do
  log=$S/logs/$tag-$n.log
  start=$(date +%s)
  case $n in
    split) sh $S/rig.sh -split -j6 $KIT "$T"/ym/test/*.ym > $log 2>&1 < /dev/null ;;
    splitmap) sh $S/rig.sh -map -split -j6 $KIT "$T"/ym/test/*.ym > $log 2>&1 < /dev/null ;;
    splitdm) sh $S/rig.sh -defer -map -split -j6 $KIT7 > $log 2>&1 < /dev/null ;;
    splitq4) YMXR_FLAGS=-period4 sh $S/rig.sh -split -j6 "$T"/ym/test/*.ym > $log 2>&1 < /dev/null ;;
    near) sh $S/rig.sh -ticked -near2048 -j6 $FIX > $log 2>&1 < /dev/null ;;
    nearmap) sh $S/rig.sh -map -ticked -near2048 -j6 $FIX > $log 2>&1 < /dev/null ;;
    slots) RIG=$S/tools/slots.py sh $S/rig.sh -map -advance -j6 $KIT > $log 2>&1 < /dev/null ;;
    *) echo "runs.sh: no run $n"; continue ;;
  esac
  code=$?
  echo "exit $code, $(( $(date +%s) - start )) s" >> $log
  echo "$n: exit $code, $(( $(date +%s) - start )) s" | tee -a $S/logs/$tag-runs.txt
done
