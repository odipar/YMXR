#!/bin/sh
# The bytes from ymxr_handlers to the end, plain and buffered, of each
# -map core of the tree (TREE).
T=${TREE:?TREE names a tree}
W=/Users/rapido/git/YMXR-473-work/mem/tmp/$(basename $T)-asm; mkdir -p $W
for v in "map:-dYMXR_MAP=1" "mapabs:-dYMXR_MAP=1 -dYMXR_PCREL=0" "mapdef:-dYMXR_MAP=1 -dYMXR_DEFER=1" "mapdefabs:-dYMXR_MAP=1 -dYMXR_DEFER=1 -dYMXR_PCREL=0"; do
  n=${v%%:*}; d=${v#*:}
  for b in plain buf; do
    x=""; [ $b = buf ] && x="-dYMXR_BUFFERED=1"
    rmac -m68000 -fr "-l*$W/$n-$b.lst" -i$T/68k $d $x -o $W/$n-$b.bin $T/68k/YMXR.S > $W/$n-$b.out 2>&1 || { echo "$n $b fails"; cat $W/$n-$b.out | head -3; continue; }
    sz=$(wc -c < $W/$n-$b.bin)
    h=$(grep -o " ymxr_handlers [0-9A-F]\{16\} " $W/$n-$b.lst | head -1 | awk '{print $2}')
    r=$(grep -o " ymxr_ref [0-9A-F]\{16\} " $W/$n-$b.lst | head -1 | awk '{print $2}')
    echo "$n $b size $sz handlers $((0x$h)) ref $((0x$r)) tail $((sz - 0x$h)) ref-to-handlers $((0x$h - 0x$r))"
  done
done
