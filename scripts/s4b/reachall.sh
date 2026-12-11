#!/bin/sh
# Every buffered variant of the tree at $1 scanned for pc-relative
# references past 32,760 bytes (tools/reach.py).
cd $1/68k
O=/private/tmp/claude-504/s/030295990810/scratchpad/s4b/reach.tmp; mkdir -p $O
for defer in 0 1; do for map in 0 1; do for perf in 0 1; do for lean in 0 1; do for abs in 0 1; do for cb in 0 1; do
  d="-dYMXR_BUFFERED=1"; nm=buf
  [ $defer = 1 ] && { d="$d -dYMXR_DEFER=1"; nm=$nm-defer; }
  [ $map = 1 ] && { d="$d -dYMXR_MAP=1"; nm=$nm-map; }
  [ $perf = 1 ] && { d="$d -dYMXR_PERF=1"; nm=$nm-perf; }
  [ $lean = 1 ] && { d="$d -dYMXR_NEST=0 -dYMXR_AEOI=1"; nm=$nm-lean; }
  [ $abs = 1 ] && { d="$d -dYMXR_PCREL=0"; nm=$nm-abs; }
  [ $cb = 1 ] && { d="$d -dYMXR_CALLBACKS=1"; nm=$nm-cb; }
  rmac -m68000 -fr "-l*$O/l.lst" -i. $d -o $O/l.bin YMXR.S > /dev/null 2>&1 || { echo "$nm FAILED"; continue; }
  r=$(python3 /private/tmp/claude-504/s/030295990810/scratchpad/s4b/tools/reach.py $O/l.lst)
  echo "$r" | grep -q "^far 0" || { echo "== $nm"; echo "$r"; }
done; done; done; done; done; done
rm -rf $O
