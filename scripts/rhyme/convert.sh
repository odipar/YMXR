#!/bin/sh
# Every exported structure into a tune file through the tree's ymxs-to-ymxr, four at a time.
D=/private/tmp/claude-504/s/030295990810/scratchpad/rhyme
mkdir -p $D/out/ymxr
ls $D/out/ymxs/*.ymxs | tr '\n' '\0' | xargs -0 -n 1 -P 4 $D/convert1.sh
