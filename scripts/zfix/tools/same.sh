#!/bin/sh
# Every buffered core of the trees at $1 and $2 against each other, byte
# for byte: YMXR.S under the 64 switch sets and YMXR_sndh.S under its 32.
# A line for each core that differs, with the two sizes, and a count.
O=/Users/rapido/git/YMXR-473-work/zfix/same.tmp; mkdir -p $O
n=0; diff=0
one() { # source name defines...
  src=$1; nm=$2; shift 2
  rmac -m68000 -fr -i$A/68k "$@" -o $O/a.bin $A/68k/$src > /dev/null 2>&1 || { echo "$nm FAILED in $A"; return; }
  rmac -m68000 -fr -i$B/68k "$@" -o $O/b.bin $B/68k/$src > /dev/null 2>&1 || { echo "$nm FAILED in $B"; return; }
  n=$((n+1))
  cmp -s $O/a.bin $O/b.bin || { echo "$nm $(wc -c < $O/a.bin) $(wc -c < $O/b.bin)"; diff=$((diff+1)); }
}
A=$1; B=$2
for defer in 0 1; do for map in 0 1; do for perf in 0 1; do for lean in 0 1; do for abs in 0 1; do for cb in 0 1; do
  d="-dYMXR_BUFFERED=1"; nm=buf
  [ $defer = 1 ] && { d="$d -dYMXR_DEFER=1"; nm=$nm-defer; }
  [ $map = 1 ] && { d="$d -dYMXR_MAP=1"; nm=$nm-map; }
  [ $perf = 1 ] && { d="$d -dYMXR_PERF=1"; nm=$nm-perf; }
  [ $lean = 1 ] && { d="$d -dYMXR_NEST=0 -dYMXR_AEOI=1"; nm=$nm-lean; }
  [ $abs = 1 ] && { d="$d -dYMXR_PCREL=0"; nm=$nm-abs; }
  [ $cb = 1 ] && { d="$d -dYMXR_CALLBACKS=1"; nm=$nm-cb; }
  one YMXR.S $nm $d
done; done; done; done; done; done
for defer in 0 1; do for map in 0 1; do for perf in 0 1; do for abs in 0 1; do for cb in 0 1; do
  d="-dYMXR_BUFFERED=1"; nm=sndh-buf
  [ $defer = 1 ] && { d="$d -dYMXR_DEFER=1"; nm=$nm-defer; }
  [ $map = 1 ] && { d="$d -dYMXR_MAP=1"; nm=$nm-map; }
  [ $perf = 1 ] && { d="$d -dYMXR_PERF=1"; nm=$nm-perf; }
  [ $abs = 1 ] && { d="$d -dYMXR_PCREL=0"; nm=$nm-abs; }
  [ $cb = 1 ] && { d="$d -dYMXR_CALLBACKS=1"; nm=$nm-cb; }
  one YMXR_sndh.S $nm $d
done; done; done; done; done
rm -rf $O
echo "compared $n, differing $diff"
