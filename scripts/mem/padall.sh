#!/bin/sh
# Every buffered SNDH core of the tree at $1 scanned by padreach.py: a
# pc-relative word reference across a piece's end past 32,255 bytes
# fails Pieces.cut's pad of 512 bytes. padall.sh TREE
cd $1/68k || exit 1
O=/Users/rapido/git/YMXR-473-work/mem/tmp/$(basename $1)-pad; mkdir -p $O
for defer in 0 1; do for map in 0 1; do for perf in 0 1; do for abs in 0 1; do for cb in 0 1; do
  d="-dYMXR_BUFFERED=1"; nm=buf
  [ $defer = 1 ] && { d="$d -dYMXR_DEFER=1"; nm=$nm-defer; }
  [ $map = 1 ] && { d="$d -dYMXR_MAP=1"; nm=$nm-map; }
  [ $perf = 1 ] && { d="$d -dYMXR_PERF=1"; nm=$nm-perf; }
  [ $abs = 1 ] && { d="$d -dYMXR_PCREL=0"; nm=$nm-abs; }
  [ $cb = 1 ] && { d="$d -dYMXR_CALLBACKS=1"; nm=$nm-cb; }
  rmac -m68000 -fr "-l*$O/l.lst" -i. $d -o $O/l.bin YMXR_sndh.S > /dev/null 2>&1 || { echo "$nm FAILED"; continue; }
  echo "$nm $(python3 /Users/rapido/git/YMXR-473-work/pad/padreach.py $O/l.lst | tail -1)"
done; done; done; done; done
