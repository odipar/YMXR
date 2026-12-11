#!/bin/sh
# The full check of decision 1 (s19/check.sh with one rig run at a
# time): check.sh TAG, logs in s19/TAG. tunes3 is rap/tunes/s2c3 (y1 to
# y6, the same maker); s4b/cuts and the lz runs of lazy/tunes are left
# out (not restored). Nothing edits the tree while this runs.
S=/Users/rapido/git/YMXR-473-work
T=$HOME/git/YMXR-473
O=$S/s19/$1; mkdir -p $O $O/mchk-logs
R="sh $S/s4impl/rig.sh"
RM="sh $S/rapm/rig.sh"
K=$T/doc/conformance/tunes
FIX="$S/s4impl/fix/*.ymxr $K/deferred.ymxr"
KIT="$K/cuts.ymxr $K/mapped.ymxr $K/sync.ymxr $K/sync-copies.ymxr $K/sync-start-copies.ymxr $K/sync-volume.ymxr"
CUT="$S/s2c/tunes/*.ymxr $S/s2c/tunes2/x1.ymxr $S/s2c/tunes2/x2.ymxr $S/rap/tunes/s2c3/*.ymxr"
Y=$S/rap/tunes/s2c3; Z=$S/rap/tunes/z
YZ="$Y/y1.ymxr $Y/y2.ymxr $Y/y3.ymxr $Y/y4.ymxr $Y/y5.ymxr $Y/y6.ymxr $Z/z1.ymxr $Z/z2.ymxr $Z/z3.ymxr $Z/z4.ymxr"
W=$S/rapm/tunes/w
sh $S/s4b/cores473.sh $T > $O/cores.txt 2>&1
sh $S/s4b/bvar.sh $T > $O/bvar.txt 2>&1
sh $S/s4b/reachall.sh $T > $O/reach.txt 2>&1
TREE=$T sh $S/s4fix/tails.sh > $O/tails.txt 2>&1
for f in buffer.S emits.S deferred.S effect.S play.S sync.S equates.S; do
  echo "$f $(python3 $S/stylecheck.py $T/STRUCK.md $T/68k/player/$f | tail -1)"
done > $O/style.txt
echo "test_ymxr.py $(python3 $S/stylecheck.py $T/STRUCK.md $T/68k/test/emu/test_ymxr.py | tail -1)" >> $O/style.txt
Q=$O/queue.txt; : > $Q
for r in -ticked -advance; do for a in "" -abs; do
  echo "$R -map $r $a $KIT > $O/mchk-logs/kit$r$a.log 2>&1" >> $Q
  echo "$R -map $r $a $CUT > $O/mchk-logs/cut$r$a.log 2>&1" >> $Q
  echo "$R $r $a $FIX > $O/mchk-logs/fix$r$a.log 2>&1" >> $Q
  echo "$R -map $r $a $FIX > $O/mchk-logs/fixmap$r$a.log 2>&1" >> $Q
done; done
for a in "" -abs; do
  echo "$RM -map -ticked $a $YZ > $O/yz-tick$a.log 2>&1" >> $Q
  echo "$RM -map -advance $a $YZ > $O/yz-adv$a.log 2>&1" >> $Q
  for r in -ticked -advance; do
    echo "$RM -map $r $a $W/w1.ymxr $W/w2.ymxr $W/w3.ymxr > $O/w$r$a.log 2>&1" >> $Q
  done
  echo "$RM -map -split $a $S/s2c/tunes2/x1.ymxr $S/s2c/tunes2/x2.ymxr $K/cut.ymxr $Z/z1.ymxr $Z/z2.ymxr $Z/z3.ymxr $Z/z4.ymxr > $O/sp-xz$a.log 2>&1" >> $Q
  echo "$RM -split $a $FIX > $O/sp-defer$a.log 2>&1" >> $Q
  echo "$RM -map -split $a $FIX > $O/sp-defermap$a.log 2>&1" >> $Q
done
echo "TREE=$S/d1/base $RM -map -ticked $KIT > $O/base-kit-ticked.log 2>&1" >> $Q
while read -r c; do sh -c "$c" < /dev/null; done < $Q
for f in $O/mchk-logs/*.log; do echo "== $(basename $f)"; grep -v "left out:" $f | cut -c1-220 | tail -2; done > $O/mchk-summary.txt
LOGS=$O TREE=$T sh $S/d1/lzsome.sh > /dev/null 2>&1
echo done > $O/done
