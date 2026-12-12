#!/bin/sh
# cores32.sh TREE: each buffered SNDH core of the tree and its plain twin,
# with the bytes of each, the buffered core's FRAME_MAX and YMXR_FIXED and
# the plain core's YMXR_FIXED: name, buffered bytes, plain bytes, over,
# FRAME_MAX, YMXR_FIXED buffered, YMXR_FIXED plain.
cd $1/68k || exit 1
O=/Users/rapido/git/YMXR-473-work/mem/tmp/$(basename $1)-c32; mkdir -p $O
eq() { v=$(grep -o " $1 [0-9A-F]\{16\} " $2 | head -1 | awk '{print $2}'); echo $((0x$v)); }
for defer in 0 1; do for map in 0 1; do for perf in 0 1; do for abs in 0 1; do for cb in 0 1; do
  d=""; nm=""
  [ $perf = 1 ] && { d="$d -dYMXR_PERF=1"; nm=$nm-perf; }
  [ $abs = 1 ] && { d="$d -dYMXR_PCREL=0"; nm=$nm-abs; }
  [ $defer = 1 ] && { d="$d -dYMXR_DEFER=1"; nm=$nm-defer; }
  [ $map = 1 ] && { d="$d -dYMXR_MAP=1"; nm=$nm-map; }
  [ $cb = 1 ] && { d="$d -dYMXR_CALLBACKS=1"; nm=$nm-cb; }
  rmac -m68000 -fr "-l*$O/b.lst" -i. $d -dYMXR_BUFFERED=1 -o $O/b.bin YMXR_sndh.S > /dev/null 2>&1 || { echo "$nm FAILED"; continue; }
  rmac -m68000 -fr "-l*$O/p.lst" -i. $d -o $O/p.bin YMXR_sndh.S > /dev/null 2>&1 || { echo "$nm plain FAILED"; continue; }
  b=$(wc -c < $O/b.bin); p=$(wc -c < $O/p.bin)
  echo "YMXR_sndh$nm-buf $b $p $((b - p)) $(eq FRAME_MAX $O/b.lst) $(eq YMXR_FIXED $O/b.lst) $(eq YMXR_FIXED $O/p.lst)"
done; done; done; done; done
