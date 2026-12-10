#!/bin/sh
# The unicorn probe runs: each tree's probe.py on each tune, 400 frames.
. /private/tmp/claude-504/s/030295990810/scratchpad/mfp/scripts/env.sh
K=doc/conformance/tunes
for tree in old new; do
  for t in counted four-timers preempt synergy; do
    PROBE_OUT=$D/out/uni-$tree-$t.jsonl
    rm -f "$PROBE_OUT"
    export PROBE_OUT
    python3 $D/$tree/68k/test/emu/probe.py -kit -onlytunes -frames400 $D/$tree/$K/$t.ymxr > $D/out/uni-$tree-$t.txt 2>&1
    echo "$tree $t $?"
  done
  PROBE_OUT=$D/out/uni-$tree-dba5.jsonl
  rm -f "$PROBE_OUT"
  export PROBE_OUT
  python3 $D/$tree/68k/test/emu/probe.py -onlytunes -frames400 "$D/$tree/ym/test/DBA 5.ym" > $D/out/uni-$tree-dba5.txt 2>&1
  echo "$tree dba5 $?"
done
