#!/bin/sh
# The sixteen buffered library variants and the buffered SNDH core of the
# tree at $1: assembled, with their sizes.
cd $1/68k
O=/private/tmp/claude-504/s/030295990810/scratchpad/bvar; mkdir -p $O
for perf in 0 1; do for lean in 0 1; do for abs in 0 1; do for cb in 0 1; do
  d="-dYMXR_BUFFERED=1"; nm=buf
  [ $perf = 1 ] && { d="$d -dYMXR_PERF=1"; nm=$nm-perf; }
  [ $lean = 1 ] && { d="$d -dYMXR_NEST=0 -dYMXR_AEOI=1"; nm=$nm-lean; }
  [ $abs = 1 ] && { d="$d -dYMXR_PCREL=0"; nm=$nm-abs; }
  [ $cb = 1 ] && { d="$d -dYMXR_CALLBACKS=1"; nm=$nm-cb; }
  if rmac -m68000 -fr -i. $d -o $O/$nm.bin YMXR.S > $O/$nm.log 2>&1; then
    echo "$nm $(stat -f %z $O/$nm.bin)"
  else
    echo "$nm FAILED: $(grep -m3 Error $O/$nm.log | tr '\n' ' ')"
  fi
done; done; done; done
rmac -m68000 -fr -i. -dYMXR_BUFFERED=1 -o $O/sndh.bin YMXR_sndh.S > $O/sndh.log 2>&1 && echo "sndh $(stat -f %z $O/sndh.bin)" || { echo "sndh FAILED"; grep -m5 Error $O/sndh.log; }
rm -f $O/*.bin
