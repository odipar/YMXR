#!/bin/sh
# far.sh TREE: each of the 32 buffered SNDH cores of TREE assembled with
# its listing; the pc-relative references past 32,760 bytes (reach.py) and
# the label differences of the 68k's word immediates past 32,767 (diff.py),
# a line each; then a count.
T=${1:?tree}
R=/Users/rapido/git/YMXR-473-work/rfin
O=$R/asm/far.tmp; mkdir -p $O
cd $T/68k || exit 1
for defer in 0 1; do for map in 0 1; do for perf in 0 1; do for abs in 0 1; do for cb in 0 1; do
  d="-dYMXR_BUFFERED=1"; nm=YMXR_sndh
  [ $perf = 1 ] && { d="$d -dYMXR_PERF=1"; nm=$nm-perf; }
  [ $abs = 1 ] && { d="$d -dYMXR_PCREL=0"; nm=$nm-abs; }
  [ $defer = 1 ] && { d="$d -dYMXR_DEFER=1"; nm=$nm-defer; }
  [ $map = 1 ] && { d="$d -dYMXR_MAP=1"; nm=$nm-map; }
  [ $cb = 1 ] && { d="$d -dYMXR_CALLBACKS=1"; nm=$nm-cb; }
  nm=$nm-buf.bin
  rmac -m68000 -fr "-l*$O/l.lst" -i. $d -o $O/l.bin YMXR_sndh.S > /dev/null 2>&1 || { echo "$nm FAILED"; continue; }
  cmp -s $O/l.bin $T/go/binaries/data/$nm || echo "$nm: not the carried core"
  python3 /Users/rapido/git/YMXR-473-work/s4b/tools/reach.py $O/l.lst | grep -v "^far 0" | sed "s/^/$nm: /"
  python3 $R/tools/diff.py $O/l.lst | sed "s/^/$nm: /"
done; done; done; done; done
