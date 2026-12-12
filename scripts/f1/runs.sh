#!/bin/sh
# The correctness runs of f1/tree, one at a time, logs in f1/logs/final:
# arm2/runs.sh's set, and z1 to z4 and the probes p1 to p14, PC-relative
# and -abs, each summary line against the reference as spot.sh reads it.
S=/Users/rapido/git/YMXR-473-work/f1
mkdir -p $S/logs/final
sh $S/spot.sh final/f map-ticked map-ticked-abs map-advance map-advance-abs fix-ticked \
  fixmap-near2048 fix-near2048 fixmap-nearj2048 fixmap-neara2048 fixmap-advance \
  z-map-ticked z-map-ticked-abs p-map-ticked p-map-ticked-abs > $S/logs/final/summary.txt 2>&1
echo done >> $S/logs/final/summary.txt
