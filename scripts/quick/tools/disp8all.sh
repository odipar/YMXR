#!/bin/sh
# Every core of the tree at $1 scanned by disp8.py: YMXR.S under the 64
# switch sets, plain and buffered, and the buffered YMXR_sndh.S under
# its 32. A line for each core with an operand out of range, and a count.
cd $1/68k || exit 1
O=/Users/rapido/git/YMXR-473-work/quick/disp8.tmp; mkdir -p $O
n=0; bad=0
one() { # source name defines...
  src=$1; nm=$2; shift 2
  if ! rmac -m68000 -fr "-l*$O/l.lst" -i. "$@" -o $O/l.bin $src > /dev/null 2>&1; then
    echo "$nm FAILED"; bad=$((bad+1)); return
  fi
  n=$((n+1))
  r=$(python3 /Users/rapido/git/YMXR-473-work/quick/tools/disp8.py $O/l.lst $O/l.bin)
  echo "$r" | tail -1 | grep -q "differing 0, not evaluated 0" || { echo "== $nm"; echo "$r"; bad=$((bad+1)); }
}
for buf in 0 1; do for defer in 0 1; do for map in 0 1; do for perf in 0 1; do for lean in 0 1; do for abs in 0 1; do for cb in 0 1; do
  d=""; nm=ymxr
  [ $buf = 1 ] && { d="$d -dYMXR_BUFFERED=1"; nm=$nm-buf; }
  [ $defer = 1 ] && { d="$d -dYMXR_DEFER=1"; nm=$nm-defer; }
  [ $map = 1 ] && { d="$d -dYMXR_MAP=1"; nm=$nm-map; }
  [ $perf = 1 ] && { d="$d -dYMXR_PERF=1"; nm=$nm-perf; }
  [ $lean = 1 ] && { d="$d -dYMXR_NEST=0 -dYMXR_AEOI=1"; nm=$nm-lean; }
  [ $abs = 1 ] && { d="$d -dYMXR_PCREL=0"; nm=$nm-abs; }
  [ $cb = 1 ] && { d="$d -dYMXR_CALLBACKS=1"; nm=$nm-cb; }
  one YMXR.S $nm $d
done; done; done; done; done; done; done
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
echo "scanned $n, with an operand out of range or failing $bad"
