#!/bin/sh
# cmp.sh: the summary line of each final run of arm2 against z's
# (z/logs/final).
W=/Users/rapido/git/YMXR-473-work
L=$W/arm2/logs/final
for a in map-ticked map-ticked-abs map-advance map-advance-abs fix-ticked \
  fixmap-near2048 fix-near2048 fixmap-nearj2048 fixmap-neara2048 fixmap-advance \
  z-map-ticked; do
  if [ ! -f $L/$a.log ]; then echo "$a: not run"; continue; fi
  if [ "$(tail -1 $L/$a.log)" = "$(tail -1 $W/z/logs/final/$a.log)" ]; then echo "$a: as z"
  else echo "$a: DIFFERS from z"; fi
done
