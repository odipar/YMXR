#!/bin/sh
# -abs -ticked over every row of each F and T song (-frames R: the rig's ticked check indexes past its heads at the end frame of a tune that plays once).
D=/private/tmp/claude-504/s/030295990810/scratchpad/rhyme
one() { k=$(echo "$1" | tr -cd 'A-Za-z'); $D/rigw.sh "$k-ticked-abs-rows.log" -abs -ticked $3 -frames$2 "$D/out/ymxr/$1.ymxr"; }
( one "A New Sound" 4096; one "I need rest" 10752; one "En Route - Flashback" 11136 ) &
( one "Deeper - DDrums" 9984; one "En Route - The players" 11136; one "Dopaminehufter" 9954 -map ) &
wait
echo ticked done
