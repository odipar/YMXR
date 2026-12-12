#!/bin/sh
# The analysis of pass 3b on the scan copy: -map -ticked (and with -defer)
# on z1 to z4, the probes, the fix set and the kit, each row that starts
# or changes a timer logged into logs/scan-NAME.txt.
W=/Users/rapido/git/YMXR-473-work; P=$W/p3b
K=$P/scan/doc/conformance/tunes; Z=$W/rap/tunes/z
SET="$Z/z1.ymxr $Z/z2.ymxr $Z/z3.ymxr $Z/z4.ymxr $W/z2/tunes/p*.ymxr $W/s4impl/fix/*.ymxr $K/*.ymxr"
for d in "" -defer; do
  rm -f $P/logs/scan-map$d.txt
  SCAN_OUT=$P/logs/scan-map$d.txt TREE=$P/scan sh $P/rig.sh -map $d -ticked -frames600 -j3 $SET > $P/logs/scan-map$d.log 2>&1
done
echo done > $P/logs/scan.done
