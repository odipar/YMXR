#!/bin/sh
# margins.sh TREE: the 8 buffered SNDH cores with the deferred start and
# the lookup, the 5 pc-relative references nearest the reach of each.
T=${1:?tree}
R=/Users/rapido/git/YMXR-473-work/rfin
O=$R/asm/far.tmp; mkdir -p $O
cd $T/68k || exit 1
for perf in 0 1; do for abs in 0 1; do for cb in 0 1; do
  d="-dYMXR_BUFFERED=1 -dYMXR_DEFER=1 -dYMXR_MAP=1"; nm=YMXR_sndh
  [ $perf = 1 ] && { d="$d -dYMXR_PERF=1"; nm=$nm-perf; }
  [ $abs = 1 ] && { d="$d -dYMXR_PCREL=0"; nm=$nm-abs; }
  nm=$nm-defer-map
  [ $cb = 1 ] && { d="$d -dYMXR_CALLBACKS=1"; nm=$nm-cb; }
  nm=$nm-buf.bin
  rmac -m68000 -fr "-l*$O/l.lst" -i. $d -o $O/l.bin YMXR_sndh.S > /dev/null 2>&1 || { echo "$nm FAILED"; continue; }
  echo "$nm $(wc -c < $O/l.bin | tr -d ' ') bytes"
  python3 $R/tools/margin.py $O/l.lst | sed 's/^/  /'
done; done; done
