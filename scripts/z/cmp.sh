#!/bin/sh
# cmp.sh: the summary line of each final run of z against step 3's
# (s3/logs/final).
W=/Users/rapido/git/YMXR-473-work
L=$W/z/logs/final
for a in map-ticked map-ticked-abs map-advance map-advance-abs fix-ticked \
  fixmap-near2048 fix-near2048 fixmap-nearj2048 fixmap-neara2048 fixmap-advance \
  z-map-ticked; do
  if [ ! -f $L/$a.log ]; then echo "$a: not run"; continue; fi
  if [ "$(tail -1 $L/$a.log)" = "$(tail -1 $W/s3/logs/final/$a.log)" ]; then echo "$a: as s3"
  else echo "$a: DIFFERS from s3"; fi
done
