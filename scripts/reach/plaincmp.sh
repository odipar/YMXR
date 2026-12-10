#!/bin/sh
# The plain cores of two trees, $1 and $2, every switch set, the library
# and the SNDH core, compared byte for byte; $3 a scratch folder.
A=$1; B=$2; O=$3; mkdir -p $O
same=0; diff=0
for src in YMXR.S YMXR_sndh.S; do
for perf in 0 1; do for lean in 0 1; do for abs in 0 1; do for cb in 0 1; do for defer in 0 1; do for map in 0 1; do
  d=""
  [ $perf = 1 ] && d="$d -dYMXR_PERF=1"
  [ $lean = 1 ] && d="$d -dYMXR_NEST=0 -dYMXR_AEOI=1"
  [ $abs = 1 ] && d="$d -dYMXR_PCREL=0"
  [ $cb = 1 ] && d="$d -dYMXR_CALLBACKS=1"
  [ $defer = 1 ] && d="$d -dYMXR_DEFER=1"
  [ $map = 1 ] && d="$d -dYMXR_MAP=1"
  (cd $A/68k && rmac -m68000 -fr -i. $d -o $O/a.bin $src > $O/a.log 2>&1) || { echo "$src [$d] A FAILED"; diff=$((diff+1)); continue; }
  (cd $B/68k && rmac -m68000 -fr -i. $d -o $O/b.bin $src > $O/b.log 2>&1) || { echo "$src [$d] B FAILED"; diff=$((diff+1)); continue; }
  if cmp -s $O/a.bin $O/b.bin; then same=$((same+1)); else diff=$((diff+1)); echo "$src [$d] DIFFERS"; fi
done; done; done; done; done; done; done
echo "plain cores: $same identical, $diff differ"
rm -f $O/a.bin $O/b.bin $O/a.log $O/b.log
