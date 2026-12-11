#!/bin/sh
# The buffered variants of the tree $1 assembled into the folder $2, as
# s4b/bvar.sh builds them, for a comparison byte for byte.
cd $1/68k
O=$2; mkdir -p $O
for defer in 0 1; do for map in 0 1; do for perf in 0 1; do for lean in 0 1; do for abs in 0 1; do for cb in 0 1; do
  d="-dYMXR_BUFFERED=1"; nm=buf
  [ $defer = 1 ] && { d="$d -dYMXR_DEFER=1"; nm=$nm-defer; }
  [ $map = 1 ] && { d="$d -dYMXR_MAP=1"; nm=$nm-map; }
  [ $perf = 1 ] && { d="$d -dYMXR_PERF=1"; nm=$nm-perf; }
  [ $lean = 1 ] && { d="$d -dYMXR_NEST=0 -dYMXR_AEOI=1"; nm=$nm-lean; }
  [ $abs = 1 ] && { d="$d -dYMXR_PCREL=0"; nm=$nm-abs; }
  [ $cb = 1 ] && { d="$d -dYMXR_CALLBACKS=1"; nm=$nm-cb; }
  rmac -m68000 -fr -i. $d -o $O/$nm.bin YMXR.S > $O/$nm.log 2>&1 || echo "$nm fails"
done; done; done; done; done; done
for map in 0 1; do
  d="-dYMXR_BUFFERED=1"; nm=sndh
  [ $map = 1 ] && { d="$d -dYMXR_MAP=1"; nm=$nm-map; }
  rmac -m68000 -fr -i. $d -o $O/$nm.bin YMXR_sndh.S > $O/$nm.log 2>&1 || echo "$nm fails"
done
