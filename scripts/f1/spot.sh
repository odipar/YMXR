#!/bin/sh
# spot.sh TAG NAME...: correctness runs of f1/tree (TREE, default
# f1/tree) as runs.sh names them, one at a time, logs in
# f1/logs/TAG-NAME.log, each summary line against the reference: base's
# in f1/logs/ref, or z/logs/final's where base's is absent. TAG ref runs
# TREE f1/base and writes the reference.
S=/Users/rapido/git/YMXR-473-work/f1
W=/Users/rapido/git/YMXR-473-work
K=$S/tree/doc/conformance/tunes
Z=$W/rap/tunes/z
P=$W/z2/tunes
R="sh $S/rig.sh"
FIX="$W/s4impl/fix/*.ymxr $K/deferred.ymxr"
ZS="$Z/z1.ymxr $Z/z2.ymxr $Z/z3.ymxr $Z/z4.ymxr"
PS="$P/p1.ymxr $P/p2.ymxr $P/p3.ymxr $P/p4.ymxr $P/p5.ymxr $P/p6.ymxr $P/p7.ymxr"
PS="$PS $P/p8.ymxr $P/p9.ymxr $P/p10.ymxr $P/p11.ymxr $P/p12.ymxr $P/p13.ymxr $P/p14.ymxr"
tag=$1; shift
mkdir -p $S/logs/ref
for n in "$@"; do
  case $n in
    map-ticked) a="-map -ticked $K/*.ymxr $W/s4impl/fix/*.ymxr";;
    map-ticked-abs) a="-map -ticked -abs $K/*.ymxr $W/s4impl/fix/*.ymxr";;
    map-advance) a="-map -advance $K/*.ymxr $W/s4impl/fix/*.ymxr";;
    map-advance-abs) a="-map -advance -abs $K/*.ymxr $W/s4impl/fix/*.ymxr";;
    fix-ticked) a="-ticked $FIX";;
    fixmap-near2048) a="-map -ticked -near2048 $FIX";;
    fix-near2048) a="-ticked -near2048 $FIX";;
    fixmap-nearj2048) a="-map -ticked -nearj2048 $FIX";;
    fixmap-neara2048) a="-map -ticked -neara2048 $FIX";;
    fixmap-advance) a="-map -advance $FIX";;
    z-map-ticked) a="-map -ticked $ZS";;
    z-map-ticked-abs) a="-map -ticked -abs $ZS";;
    p-map-ticked) a="-map -ticked $PS";;
    p-map-ticked-abs) a="-map -ticked -abs $PS";;
    *) echo "$n: unknown"; continue;;
  esac
  start=$(date +%s)
  if [ "$tag" = ref ]; then
    log=$S/logs/ref/$n.log
    TREE=$S/base $R $a > $log 2>&1
    echo "$n: reference written, $(( $(date +%s) - start )) s"
    continue
  fi
  log=$S/logs/$tag-$n.log
  $R $a > $log 2>&1
  t=$(( $(date +%s) - start ))
  ref=$S/logs/ref/$n.log
  [ -f $ref ] || ref=$W/z/logs/final/$n.log
  if [ ! -f $ref ]; then echo "$n: no reference, $t s"
  elif [ "$(tail -1 $log)" = "$(tail -1 $ref)" ]; then echo "$n: as the reference, $t s"
  else echo "$n: DIFFERS from the reference, $t s"; tail -2 $log | cut -c1-400; fi
done
