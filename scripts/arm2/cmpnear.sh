#!/bin/sh
# cmpnear.sh NAME...: the summary of each near form of arm2/logs against
# arm/logs, up to the halts of a late start.
A=/Users/rapido/git/YMXR-473-work/arm2/logs
B=/Users/rapido/git/YMXR-473-work/arm/logs
for f in "$@"; do
  a=$(grep -E '^G [0-9]+|^[0-9]+ tunes' $A/$f.log | head -1 | sed 's/ of a late start.*//')
  b=$(grep -E '^G [0-9]+|^[0-9]+ tunes' $B/$f.log 2>/dev/null | head -1 | sed 's/ of a late start.*//')
  if [ -z "$a" ]; then echo "$f: no summary"; grep -iE "error|fail|traceback" $A/$f.log | head -3
  elif [ "$a" = "$b" ]; then echo "$f: as arm/logs: $(echo "$a" | cut -c1-150)"
  else echo "$f: DIFFERS"; echo "  arm2 $a"; echo "  arm  $b"; fi
done
