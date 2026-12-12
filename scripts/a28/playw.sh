#!/bin/sh
# playw.sh: the displacement of INST_PLAYW and INSTS_PLAYW in each
# buffered deferring build of the tree, from the listing's symbols.
A=/Users/rapido/git/YMXR-473-work/a28
cd $A/tree/68k
for map in 0 1; do for perf in 0 1; do for lean in 0 1; do for abs in 0 1; do for cb in 0 1; do
  d="-dYMXR_BUFFERED=1 -dYMXR_DEFER=1"; nm=bd
  [ $map = 1 ] && { d="$d -dYMXR_MAP=1"; nm=$nm-map; }
  [ $perf = 1 ] && { d="$d -dYMXR_PERF=1"; nm=$nm-perf; }
  [ $lean = 1 ] && { d="$d -dYMXR_NEST=0 -dYMXR_AEOI=1"; nm=$nm-lean; }
  [ $abs = 1 ] && { d="$d -dYMXR_PCREL=0"; nm=$nm-abs; }
  [ $cb = 1 ] && { d="$d -dYMXR_CALLBACKS=1"; nm=$nm-cb; }
  rmac -m68000 -fr "-l*$A/asm/pw.lst" -i. $d -o $A/asm/pw.bin YMXR.S > /dev/null 2>&1 || { echo "$nm FAILED"; continue; }
  python3 - $A/asm/pw.lst $nm <<'PY'
import re, sys
t = open(sys.argv[1]).read()
def sym(n):
    m = re.search(r"\b%s\s+([0-9A-F]{8,16})\b" % re.escape(n), t)
    return int(m.group(1), 16) if m else None
out = []
for i in (0, 1):
    p, s = sym("ymxr_inst%d_play" % i), sym("ymxr_inst%d_skip" % i)
    out.append(None if p is None or s is None else p - s - 2)
print(sys.argv[2], out)
PY
done; done; done; done; done
