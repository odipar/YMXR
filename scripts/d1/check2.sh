#!/bin/sh
# The rest of check.sh d1, trimmed: queue items 9 to 20 and 24 to 27
# (without the -split runs and the 867626a kit run), and -split of
# deferred.ymxr and four-timers at G 512 and at G 0. One rig run at a time
# while the kit study runs from kb, two after it.
S=/Users/rapido/git/YMXR-473-work
T=$HOME/git/YMXR-473
O=$S/s19/d1
K=$T/doc/conformance/tunes
RM="sh $S/rapm/rig.sh"
while kill -0 41796 2>/dev/null; do sleep 10; done
Q=$O/queue2.txt
echo "$RM -map -split -near512 $K/deferred.ymxr $K/four-timers.ymxr > $O/split-near512.log 2>&1" > $Q
echo "$RM -map -split $K/deferred.ymxr $K/four-timers.ymxr > $O/split-g0.log 2>&1" >> $Q
sed -n '9,20p;24,27p' $O/queue.txt >> $Q
mine() { n=0; for p in $(cat $O/pids 2>/dev/null); do kill -0 $p 2>/dev/null && n=$((n + 1)); done; echo $n; }
: > $O/pids
while read -r c; do
  while :; do
    limit=2
    pgrep -f '[t]est_ymxr.*YMXR-473-work/kb/' > /dev/null && limit=1
    [ "$(mine)" -lt $limit ] && break
    sleep 10
  done
  sh -c "$c" < /dev/null &
  echo $! >> $O/pids
  sleep 2
done < $Q
wait
for f in $O/mchk-logs/*.log; do echo "== $(basename $f)"; grep -v "left out:" $f | cut -c1-220 | tail -2; done > $O/mchk-summary.txt
LOGS=$O TREE=$T sh $S/d1/lzsome.sh > /dev/null 2>&1
echo done > $O/done
