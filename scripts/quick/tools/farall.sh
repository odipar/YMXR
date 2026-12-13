#!/bin/sh
# farall.sh TREE: the pc-relative references past 32,760 bytes (reach.py)
# and the word immediates of a label difference past 32,767 (imm.py) in
# the 64 buffered library variants of YMXR.S and the 32 buffered SNDH
# cores of YMXR_sndh.S, a line each; then the count, and the reference
# or immediate nearest the reach outside ymxr_bbase.
T=${1:?tree}
W=/Users/rapido/git/YMXR-473-work
O=$W/quick/far.tmp; mkdir -p $O
cd $T/68k || exit 1
far=0; n=0; near=0; nearat=
scan() {
  rmac -m68000 -fr "-l*$O/l.lst" -i. $2 -o $O/l.bin $1 > /dev/null 2>&1 || { echo "$3 FAILED"; far=$((far+1)); return; }
  n=$((n+1))
  python3 $W/quick/tools/imm.py $O/l.lst > $O/imm.txt
  r=$( { python3 $W/s4b/tools/reach.py $O/l.lst | grep -v '^far '; grep -v '^imm ' $O/imm.txt; } )
  [ -n "$r" ] && { echo "$r" | sed "s/^/$3: /"; far=$((far+$(echo "$r" | wc -l))); }
  sm=$(python3 $W/rfin/tools/margin.py $O/l.lst | grep ' at ' | grep -v ' ymxr_bbase ' | sort -n | tail -1)
  sd=${sm%% *}
  [ "$sd" -gt "$near" ] && { near=$sd; nearat="$3 ${sm#* }"; }
  si=$(tail -1 $O/imm.txt | sed 's/^imm [0-9]*, largest -*//'); sd=${si%% *}
  [ "$sd" -gt "$near" ] && { near=$sd; nearat="$3 ${si#* }"; }
}
for defer in 0 1; do for map in 0 1; do for perf in 0 1; do for abs in 0 1; do for cb in 0 1; do
  d="-dYMXR_BUFFERED=1"; nm=sndh
  [ $perf = 1 ] && { d="$d -dYMXR_PERF=1"; nm=$nm-perf; }
  [ $abs = 1 ] && { d="$d -dYMXR_PCREL=0"; nm=$nm-abs; }
  [ $defer = 1 ] && { d="$d -dYMXR_DEFER=1"; nm=$nm-defer; }
  [ $map = 1 ] && { d="$d -dYMXR_MAP=1"; nm=$nm-map; }
  [ $cb = 1 ] && { d="$d -dYMXR_CALLBACKS=1"; nm=$nm-cb; }
  scan YMXR_sndh.S "$d" $nm-buf
  for lean in 0 1; do
    dl="$d"; nl=lib${nm#sndh}
    [ $lean = 1 ] && { dl="$dl -dYMXR_NEST=0 -dYMXR_AEOI=1"; nl=$nl-lean; }
    scan YMXR.S "$dl" $nl-buf
  done
done; done; done; done; done
rm -rf "${O:?}"
echo "far $far in $n cores; nearest $near: $nearat"
