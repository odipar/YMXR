#!/bin/sh
# size2.sh: the buffered SNDH cores of base and tree, four switch sets.
A=/Users/rapido/git/YMXR-473-work/a28
for t in base tree; do
  cd $A/$t/68k
  for v in "b:-dYMXR_BUFFERED=1" "d:-dYMXR_BUFFERED=1 -dYMXR_DEFER=1" "dm:-dYMXR_BUFFERED=1 -dYMXR_DEFER=1 -dYMXR_MAP=1" "dmpc:-dYMXR_BUFFERED=1 -dYMXR_DEFER=1 -dYMXR_MAP=1 -dYMXR_PERF=1 -dYMXR_CALLBACKS=1"; do
    n=${v%%:*}; d=${v#*:}
    rmac -m68000 -fr -i. $d -o $A/asm/$t-$n.bin YMXR_sndh.S >/dev/null 2>&1
    echo "$t $n $(wc -c < $A/asm/$t-$n.bin)"
  done
done
