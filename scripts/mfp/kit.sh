#!/bin/sh
# The new probe over the kit and the fixtures, 400 frames each, to find the
# tunes with each kind of timer event.
. /private/tmp/claude-504/s/030295990810/scratchpad/mfp/scripts/env.sh
mkdir -p $D/out/kit
for t in $D/new/doc/conformance/tunes/*.ymxr; do
  n=$(basename "$t" .ymxr)
  [ "$n" = wrong-version ] && continue
  PROBE_OUT=$D/out/kit/$n.jsonl; rm -f "$PROBE_OUT"; export PROBE_OUT
  python3 $D/new/68k/test/emu/probe.py -kit -onlytunes -frames400 "$t" > $D/out/kit/$n.txt 2>&1
  echo "$n $?"
done
for t in $D/new/ym/test/*.ym; do
  n=$(basename "$t" .ym | tr ' ,' '__')
  PROBE_OUT=$D/out/kit/ym-$n.jsonl; rm -f "$PROBE_OUT"; export PROBE_OUT
  python3 $D/new/68k/test/emu/probe.py -onlytunes -frames400 "$t" > $D/out/kit/ym-$n.txt 2>&1
  echo "ym-$n $?"
done
