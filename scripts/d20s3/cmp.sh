#!/bin/sh
# cmp.sh: the summary line of each final run against its baseline.
W=/Users/rapido/git/YMXR-473-work
L=$W/s3/logs/final
for p in map-ticked:km/logs/map-ticked map-ticked-abs:km/logs/map-ticked-abs \
  map-advance:km/logs/map-advance map-advance-abs:km/logs/map-advance-abs \
  fix-ticked:km/logs/fix-ticked fixmap-near2048:km/logs/fixmap-near \
  fix-near2048:arm/logs/fix-near2048 fixmap-nearj2048:arm/logs/fixmap-nearj2048 \
  fixmap-neara2048:arm/logs/fixmap-neara2048 fixmap-advance:arm/logs/fixmap-advance; do
  a=${p%%:*}; b=${p#*:}
  if [ ! -f $L/$a.log ]; then echo "$a: not run"; continue; fi
  if [ "$(tail -1 $L/$a.log)" = "$(tail -1 $W/$b.log)" ]; then echo "$a: as $b"
  else echo "$a: DIFFERS from $b"; fi
done
