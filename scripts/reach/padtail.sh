#!/bin/sh
# $1 tree, $2 the file under player/ to pad at its end, rest: defines.
# For pads of 0 to 254 bytes: ymxr_handlers and the tail ymxr_end less it.
T=$1; F=$2; shift 2
P=$D/tmp/padsrc; rm -rf $P; mkdir -p $P; cp -R $T/68k/player $T/68k/YMXR.S $P/
cp $P/player/$F $P/player/$F.orig
for n in $(seq 0 2 254); do
  { cat $P/player/$F.orig; printf '                ds.b    %d\n' $n; } > $P/player/$F
  (cd $P && rmac -m68000 -fr -l*$D/tmp/pad.lst -i. "$@" -o $D/tmp/pad.bin YMXR.S > /dev/null 2>&1) || { echo "$n FAILED"; continue; }
  h=$(awk '{for(i=1;i+2<=NF;i+=3) if($i=="ymxr_handlers" && $(i+2)=="t") print $(i+1)}' $D/tmp/pad.lst | head -1)
  echo "$n $((0x$h)) $(( $(stat -f %z $D/tmp/pad.bin) - 0x$h ))"
done
rm -rf $P $D/tmp/pad.lst $D/tmp/pad.bin
