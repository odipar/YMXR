#!/bin/sh
# $1 tree, $2 out dir: the MAP builds, plain and buffered, each switch set
# of bvar2b.sh, with ymxr_handlers and ymxr_end.
T=$1; O=$2
for buf in 0 1; do for perf in 0 1; do for lean in 0 1; do for abs in 0 1; do for cb in 0 1; do
  d="-dYMXR_MAP=1"; nm=map
  [ $buf = 1 ] && { d="$d -dYMXR_BUFFERED=1"; nm=buf-$nm; }
  [ $perf = 1 ] && { d="$d -dYMXR_PERF=1"; nm=$nm-perf; }
  [ $lean = 1 ] && { d="$d -dYMXR_NEST=0 -dYMXR_AEOI=1"; nm=$nm-lean; }
  [ $abs = 1 ] && { d="$d -dYMXR_PCREL=0"; nm=$nm-abs; }
  [ $cb = 1 ] && { d="$d -dYMXR_CALLBACKS=1"; nm=$nm-cb; }
  $(dirname $0)/syms.sh $T $O $d | sed "s/^[^ ]*/$nm/"
done; done; done; done; done
