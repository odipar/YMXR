#!/bin/sh
# $1 tree, $2 out dir, rest: defines. Assemble YMXR.S with a listing; print
# size, ymxr_handlers, ymxr_end and ymxr_kinds.
T=$1; O=$2; shift 2
mkdir -p $O
nm=$(echo "$*" | sed 's/-dYMXR_//g; s/=/-/g; s/ /_/g'); [ -z "$nm" ] && nm=default
cd $T/68k
if rmac -m68000 -fr -l*$O/$nm.lst -i. "$@" -o $O/$nm.bin YMXR.S > $O/$nm.log 2>&1; then
  sz=$(stat -f %z $O/$nm.bin)
  h=$(awk '{for(i=1;i+2<=NF;i+=3) if($i=="ymxr_handlers" && $(i+2)=="t") print $(i+1)}' $O/$nm.lst | head -1)
  e=$(awk '{for(i=1;i+2<=NF;i+=3) if($i=="ymxr_end" && $(i+2)=="t") print $(i+1)}' $O/$nm.lst | head -1)
  echo "$nm size=$sz handlers=$((0x$h)) end=$((0x$e)) tail=$((0x$e-0x$h))"
else
  echo "$nm FAILED"; grep -m3 -i error $O/$nm.log
fi
