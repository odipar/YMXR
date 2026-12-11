#!/bin/sh
# The checks after a pass of decision 19 on the worktree: check.sh TAG,
# logs in s19/TAG. Nothing edits the tree while this runs.
S=/private/tmp/claude-504/s/030295990810/scratchpad
T=$HOME/git/YMXR-473
M=$S/rapm
O=$S/s19/$1; mkdir -p $O
R="sh $M/scripts/rig.sh"
W=$M/tunes/w
sh $S/s4b/cores473.sh $T > $O/cores.txt 2>&1
sh $S/s4b/bvar.sh $T > $O/bvar.txt 2>&1
sh $S/s4b/reachall.sh $T > $O/reach.txt 2>&1
TREE=$T sh $S/s4fix/tails.sh > $O/tails.txt 2>&1
for f in buffer.S emits.S deferred.S effect.S play.S sync.S equates.S; do
  echo "$f $(python3 $S/stylecheck.py $T/STRUCK.md $T/68k/player/$f | tail -1)"
done > $O/style.txt
echo "test_ymxr.py $(python3 $S/stylecheck.py $T/STRUCK.md $T/68k/test/emu/test_ymxr.py | tail -1)" >> $O/style.txt
sh $S/mchk/run.sh
cp $S/mchk/summary.txt $O/mchk-summary.txt; rm -rf $O/mchk-logs; cp -R $S/mchk/logs $O/mchk-logs
sh $M/scripts/yz.sh $1 &
for a in "" -abs; do for r in -ticked -advance; do
  $R -map $r $a $W/w1.ymxr $W/w2.ymxr $W/w3.ymxr > $O/w$r$a.log 2>&1 &
done; done
wait
for f in $M/logs/yz-$1-*.log; do cp $f $O/; done
sh $M/scripts/split.sh $1
for f in $M/logs/sp-$1-*.log; do cp $f $O/; done
LOGS=$O TREE=$T sh $S/lazy/lzall.sh > /dev/null 2>&1
echo done > $O/done
