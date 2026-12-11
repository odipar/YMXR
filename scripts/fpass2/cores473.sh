#!/bin/sh
# Every plain core of the tree at $1 against commit 2628548, byte for
# byte: YMXR_sndh.S and YMXR.S under the 64 switch sets, the two program
# stubs and the clock. cores473.sh TREE
TREE=$1
S=/private/tmp/claude-504/s/030295990810/scratchpad
REF=$S/ref2628548
if [ ! -d $REF ]; then
  echo "no reference"; exit 1
fi
OUT=/private/tmp/claude-504/s/030295990810/scratchpad/fpass2/cores.out.$$; rm -rf $OUT; mkdir -p $OUT
bad=0; n=0
one() { # source name defines...
  src=$1; name=$2; shift 2
  rmac -m68000 -fr -i$TREE/68k "$@" -o $OUT/new.bin $TREE/68k/$src >$OUT/new.log 2>&1 || { echo "FAIL assemble new $name"; cat $OUT/new.log | head -5; bad=$((bad+1)); return; }
  rmac -m68000 -fr -i$REF/68k "$@" -o $OUT/ref.bin $REF/68k/$src >$OUT/ref.log 2>&1 || { echo "FAIL assemble ref $name"; bad=$((bad+1)); return; }
  n=$((n+1))
  cmp -s $OUT/new.bin $OUT/ref.bin || { echo "DIFF $name"; bad=$((bad+1)); }
}
for cb in 0 1; do for map in 0 1; do for defer in 0 1; do for abs in 0 1; do for lean in 0 1; do for perf in 0 1; do
  d=""; nm=""
  [ $perf = 1 ] && { d="$d -dYMXR_PERF=1"; nm="$nm-perf"; }
  [ $lean = 1 ] && { d="$d -dYMXR_NEST=0 -dYMXR_AEOI=1"; nm="$nm-lean"; }
  [ $abs = 1 ] && { d="$d -dYMXR_PCREL=0"; nm="$nm-abs"; }
  [ $defer = 1 ] && { d="$d -dYMXR_DEFER=1"; nm="$nm-defer"; }
  [ $map = 1 ] && { d="$d -dYMXR_MAP=1"; nm="$nm-map"; }
  [ $cb = 1 ] && { d="$d -dYMXR_CALLBACKS=1"; nm="$nm-cb"; }
  one YMXR_sndh.S "YMXR_sndh$nm" $d
  one YMXR.S "YMXR$nm" $d
done; done; done; done; done; done
one YMXR_prg.S YMXR_prg
one YMXR_prg.S YMXR_prg-mixed -dYMXR_MIXED=1
one YMXR_clock.S YMXR_clock
rm -rf $OUT
echo "compared $n, differing or failing $bad"
