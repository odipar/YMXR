#!/bin/sh
# The quick gate of a 68k tree (#473): the static checks, then the rig's
# -ticked over every combination of -abs, -map and -defer on a sampler of
# one tune a feature, 300 frames, and the near and advance runs on the
# lookup-and-deferred core. One line a cell, PASS or FAIL, and a total.
# Usage: quick.sh TREE [JOBS]
W=/Users/rapido/git/YMXR-473-work; T=${1:?tree}; J=${2:-3}
K=$T/doc/conformance/tunes; Z=$W/rap/tunes/z; P=$W/z2/tunes; F=$W/s4impl/fix
L=$W/quick/logs/$(basename $T); mkdir -p $L
start=$(date +%s); bad=0
SAMPLE="$K/deferred.ymxr $K/mapped.ymxr $K/cuts.ymxr $K/copy-from-frame.ymxr $K/sync.ymxr $K/sync-copies.ymxr $K/claims.ymxr $Z/z1.ymxr $Z/z2.ymxr $Z/z3.ymxr $Z/z4.ymxr $P/p1.ymxr $P/p9.ymxr $P/p10.ymxr $F/a-start-before-the-switch.ymxr $F/a-pending-start-replaced-by-one-through-a-mapping.ymxr $W/p3b/tunes/q1.ymxr $W/p3b/tunes/q8.ymxr"
cell() { # name flags...
  nm=$1; shift
  t0=$(date +%s)
  TREE=$T sh $W/s3/rig.sh "$@" > $L/$nm.log 2>&1
  if grep -q 'Traceback\|^-ticked: \|^-advance: \|^-split: \|FAIL' $L/$nm.log; then r=FAIL; bad=$((bad+1)); else r=PASS; fi
  printf "%-22s %s %4ds  %s\n" "$nm" $r $(( $(date +%s) - t0 )) "$(grep '^-ticked: \|^-advance: ' $L/$nm.log | head -1 | cut -c1-80)"
}
if [ "${STATIC:-1}" = 1 ]; then
  t0=$(date +%s)
  s1=$(sh $W/s3/tools/cores473.sh $T 2>&1 | tail -1)
  s2=$(sh $W/s3/tools/bvar.sh $T 2>&1 | grep -ci 'fail\|error')
  sh $W/quick/tools/farall.sh $T > $L/far.log 2>&1; s3=$(tail -1 $L/far.log)
  case "$s3" in "far 0 in 96 cores"*) ;; *) bad=$((bad+1));; esac
  s4=$(sh $W/pad/padall.sh $T | grep -c 'padfar 0')
  s5=$(sh $W/quick/tools/disp8all.sh $T 2>&1 | tail -1)
  echo "static $(( $(date +%s) - t0 ))s: $s1; bvar failing $s2; $s3; padfar 0 in $s4 of 32; disp8: $s5"
  # The tables of the 32 buffered cores, cut as the build cuts them, where
  # the tree has the build's classes (r3/cutbuf.sh)
  if [ -f $T/target/classes/org/ymxr/Pieces.class ]; then
    t0=$(date +%s)
    s6=$(sh $W/r3/cutbuf.sh $T 2>&1 | grep -v ' cut$\|^exit' | tail -3 | tr '\n' ' ')
    case "$s6" in *"32 cut, 0 failed"*) ;; "0 cut, 0 failed"*|*" 0 cut, 0 failed"*|"") s6="skipped, the tree's classes lack the cut";; *) bad=$((bad+1));; esac
    echo "cut $(( $(date +%s) - t0 ))s: $s6"
  fi
fi
for a in "" -abs; do for m in "" -map; do for d in "" -defer; do
  nm=ticked$a$m$d; [ -z "$a$m$d" ] && nm=ticked-plain
  cell $nm $a $m $d -ticked -frames300 -j$J $SAMPLE
done; done; done
cell near-map-defer -map -defer -ticked -near2048 -frames300 -j$J $F/*.ymxr
cell advance-map-defer -map -defer -advance -frames300 -j$J $SAMPLE
echo "quick gate: $bad cells failing, $(( $(date +%s) - start ))s"
