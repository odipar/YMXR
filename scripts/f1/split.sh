#!/bin/sh
# split.sh TAG [TREE]: -split of TREE (default f1/tree), one run after the
# other, as r3/run-rig.sh ran them for 0.38.0: ym/test on the cores
# without the deferred start and the lookup, and the kit's seven tunes
# under -defer -map; logs in f1/logs/split-TAG-test.log and -kit.log, the
# exit and the time on the last line.
S=/Users/rapido/git/YMXR-473-work/f1
T=${2:-$S/tree}
K=$T/doc/conformance/tunes
KIT="$K/deferred.ymxr $K/mapped.ymxr $K/cut.ymxr $K/cuts.ymxr $K/copy-from-frame.ymxr"
KIT="$KIT $K/sync.ymxr $K/sync-copies.ymxr"
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$S/tmp TMPDIR=$S/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX YMXS_REPO=$HOME/git/YMXS
mkdir -p $S/tmp
cd $T/68k/test/emu || exit 1
for run in test kit; do
  log=$S/logs/split-$1-$run.log
  start=$(date +%s)
  if [ $run = test ]; then python3 test_ymxr.py -split > $log 2>&1 < /dev/null
  else python3 test_ymxr.py -split -defer -map $KIT > $log 2>&1 < /dev/null; fi
  code=$?
  echo "exit $code, $(( $(date +%s) - start )) s" >> $log
  echo "$run: exit $code, $(( $(date +%s) - start )) s"
done
