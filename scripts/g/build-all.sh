#!/bin/sh
. /private/tmp/claude-504/s/030295990810/scratchpad/g/scripts/env.sh
cd $D/work
K=$T/doc/conformance/tunes
while read name tune host; do
  python3 -I $D/scripts/make.py "$tune" "$host" 400 "$D/work/$name-$host" || echo "FAIL $name $host"
done <<LIST
four-timers $K/four-timers.ymxr vbl
sync-starts $K/sync-starts.ymxr vbl
dopamine tunes/dopamine.ymxr vbl
dopamine tunes/dopamine.ymxr tc
dba5 tunes/DBA_5.ymxr vbl
synergy tunes/Synergy_Credits.ymxr vbl
synergy tunes/Synergy_Credits.ymxr tc
sync $K/sync.ymxr tc
sync $K/sync.ymxr vbl
preempt tunes/Digidrum_preempt__built.ymxr tc
LIST
