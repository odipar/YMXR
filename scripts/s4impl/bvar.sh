#!/bin/sh
# The buffered library variants of the tree at $1, without and with the
# lookup (YMXR_MAP=1), and the buffered SNDH cores: assembled, with their
# sizes.
cd $1/68k
O=/private/tmp/claude-504/s/030295990810/scratchpad/s4impl/bvar.tmp; mkdir -p $O
for defer in 0 1; do for map in 0 1; do for perf in 0 1; do for lean in 0 1; do for abs in 0 1; do for cb in 0 1; do
  [ $defer = 1 ] && [ $map = 1 ] && continue
  d="-dYMXR_BUFFERED=1"; nm=buf
  [ $defer = 1 ] && { d="$d -dYMXR_DEFER=1"; nm=$nm-defer; }
  [ $map = 1 ] && { d="$d -dYMXR_MAP=1"; nm=$nm-map; }
  [ $perf = 1 ] && { d="$d -dYMXR_PERF=1"; nm=$nm-perf; }
  [ $lean = 1 ] && { d="$d -dYMXR_NEST=0 -dYMXR_AEOI=1"; nm=$nm-lean; }
  [ $abs = 1 ] && { d="$d -dYMXR_PCREL=0"; nm=$nm-abs; }
  [ $cb = 1 ] && { d="$d -dYMXR_CALLBACKS=1"; nm=$nm-cb; }
  if rmac -m68000 -fr -i. $d -o $O/$nm.bin YMXR.S > $O/$nm.log 2>&1; then
    echo "$nm $(stat -f %z $O/$nm.bin)"
  else
    echo "$nm FAILED: $(grep -m3 Error $O/$nm.log | tr '\n' ' ')"
  fi
done; done; done; done; done; done
for map in 0 1; do
  d="-dYMXR_BUFFERED=1"; nm=sndh
  [ $map = 1 ] && { d="$d -dYMXR_MAP=1"; nm=$nm-map; }
  if rmac -m68000 -fr -i. $d -o $O/$nm.bin YMXR_sndh.S > $O/$nm.log 2>&1; then
    echo "$nm $(stat -f %z $O/$nm.bin)"
  else
    echo "$nm FAILED: $(grep -m3 Error $O/$nm.log | tr '\n' ' ')"
  fi
done
rm -rf $O
