#!/bin/sh
# The probes named at G 102, 506 and 2048, -ticked with and without
# -defer, -map unless MAP is set empty, one line a run: the counts of the
# near summary, or the failure.
# Usage: run.sh NAME...
W=/Users/rapido/git/YMXR-473-work
for n in "$@"; do for g in ${GS:-102 506 2048}; do for d in "" -defer; do
  out=$(TREE=${TREE:-$W/v40/rigtools} sh $W/s3/rig.sh -ticked ${MAP--map} $d -near$g ${FRAMES:--frames48} $W/v40/tunes/a28/$n.ymxr 2>&1)
  line=$(echo "$out" | grep "AssertionError\|^-ticked: \|Error\|left out:" | head -1 | cut -c1-300)
  [ -z "$line" ] && line=$(echo "$out" | grep "^G $g: 1 tunes" | sed 's/.*ticks; //' | cut -c1-400)
  printf "%-4s G%-5s %-5s %-7s %s\n" $n $g "${MAP--map}" "$d" "$line"
done; done; done
