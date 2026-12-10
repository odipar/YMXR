#!/bin/sh
# The new probe's Hatari pass on each tune named (a path), 400 rows:
# h-NAME.jsonl, the trace's MFP lines h-NAME-mfp.txt and the output h-NAME.txt.
. /private/tmp/claude-504/s/030295990810/scratchpad/mfp/scripts/env.sh
export PROBE_STUB=${PROBE_STUB:-400} PROBE_HOME=$D/home
for t in "$@"; do
  n=$(basename "$t" | sed 's/\.[a-z]*$//' | tr ' ,' '__')
  PROBE_OUT=$D/out/h-$n.jsonl; rm -f "$PROBE_OUT"; export PROBE_OUT
  PROBE_TRACE=$D/out/h-$n-trace.txt; export PROBE_TRACE
  python3 $D/new/68k/test/emu/probe.py -hatari -onlytunes "$t" > $D/out/h-$n.txt 2>&1
  echo "$n $?"
  grep -E '^(VBL [0-9]|mfp write|mfp stop|mfp start|mfp read (AB|CD) )' "$PROBE_TRACE" \
    | grep -v 'handler=7 data=2 ctrl=1 timer_cyc=8 ' > $D/out/h-$n-mfp.txt
  rm -f "$PROBE_TRACE"
done
