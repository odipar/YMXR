#!/bin/sh
# $1 tree, $2 file under player/ to pad at its end (or "head:FILE" at its
# start), rest: defines. The largest pad, in steps of 2, that still
# assembles, by bisection up to 32766, and the first error past it.
T=$1; F=$2; shift 2
P=$D/tmp/failsrc; rm -rf $P; mkdir -p $P; cp -R $T/68k/player $T/68k/YMXR.S $P/
case $F in head:*) F=${F#head:}; head=1;; *) head=0;; esac
cp $P/player/$F $P/player/$F.orig
try() { n=$1; shift
  if [ $head = 1 ]; then { printf '                ds.b    %d\n' $n; cat $P/player/$F.orig; } > $P/player/$F
  else { cat $P/player/$F.orig; printf '                ds.b    %d\n' $n; } > $P/player/$F; fi
  (cd $P && rmac -m68000 -fr -i. "$@" -o $D/tmp/fail.bin YMXR.S > $D/tmp/fail.log 2>&1)
}
lo=0; hi=32766
try 0 "$@" || { echo "fails at 0"; exit 1; }
while [ $((hi - lo)) -gt 2 ]; do
  mid=$(( (lo + hi) / 4 * 2 ))
  if try $mid "$@"; then lo=$mid; else hi=$mid; fi
done
try $hi "$@"; err=$(grep -m2 -i 'error' $D/tmp/fail.log | tr '\n' ' ')
echo "largest pad $lo; at $hi: $err"
rm -rf $P $D/tmp/fail.bin $D/tmp/fail.log
