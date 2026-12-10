#!/bin/sh
# The cost runs of one F or T song over its whole length: $1 the song's name under out/ymxr, $2 its frames, $3 1 for the lookup.
D=/private/tmp/claude-504/s/030295990810/scratchpad/rhyme
n="$1"; F=$2; M=$3
p="$D/out/ymxr/$n.ymxr"
k=$(echo "$n" | tr -cd 'A-Za-z')
map=""; [ "$M" = 1 ] && map=-map
$D/rigw.sh "$k-split-abs-whole.log" -abs -split $map -frames$F "$p"
$D/rigw.sh "$k-ticked-abs-whole.log" -abs -ticked $map -frames$F "$p"
ABS=1 MAP=$M $D/tool.sh "$k-prof-follow.log" "$k" prof3.py $F "$p"
ABS=1 MAP=$M ALL=1 $D/tool.sh "$k-prof-all.log" "$k" prof3.py $F "$p"
ABS=1 MAP=$M ALL=1 FRAMES=$F $D/tool.sh "$k-sizes.log" "$k" sizes.py "$p"
ABS=1 MAP=$M ALL=1 FRAMES=600 $D/tool.sh "$k-init.log" "$k" initcost.py "$p"
ABS=1 MAP=$M $D/tool.sh "$k-colcost.log" "$k" colcost.py $F "$p"
echo "done $n"
