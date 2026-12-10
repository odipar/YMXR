#!/bin/sh
# $1 tree, $2 out file prefix, rest: defines. Assemble a copy of YMXR.S
# with a label before each top-level include and macro expansion, and
# print each part's start and size.
T=$1; O=$2; shift 2
P=$(dirname $O)/probe-src; rm -rf $P; mkdir -p $P; cp -R $T/68k/player $P/; 
awk '
/^ +\.include "player\/[a-z_]+\.S"/ { f=$2; gsub(/"|player\/|\.S/,"",f); if (f!="switches" && f!="equates" && f!="pieces" && f!="columns" && f!="emits" && f!="effect" && f!="ticks" && f!="lookup_ticks" && f!="handlers") print "zz_part_" f ":"; print; next }
/^ +(SYNCED|HANDLERS|HANDLEQU)$/ { print "zz_part_m_" $1 ":"; print; next }
/^ymxr_end:/ { print "zz_part_end:"; print; next }
{ print }' $T/68k/YMXR.S > $P/YMXR.S
cd $P
rmac -m68000 -fr -l*$O.lst -i. "$@" -o $O.bin YMXR.S > $O.log 2>&1 || { echo FAILED; head $O.log; exit 1; }
awk '{for(i=1;i+2<=NF;i+=3) if($(i+2)=="t" && length($(i+1))==16) print $i, $(i+1)}' $O.lst | sort -u > $O.syms
grep '^zz_part_\|^ymxr_base \|^ymxr_handlers ' $O.syms | while read n a; do echo "$((0x$a)) $n"; done | sort -n | awk '{if (NR>1) printf "%-26s %6d %6d\n", pn, pa, $1-pa; pn=$2; pa=$1} END {printf "%-26s %6d\n", pn, pa}'
