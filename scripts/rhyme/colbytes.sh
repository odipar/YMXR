#!/bin/sh
# The schedule's bytes of every F and T song but A New Sound.
D=/private/tmp/claude-504/s/030295990810/scratchpad/rhyme
one() { k=$(echo "$1" | tr -cd 'A-Za-z'); ABS=1 MAP=$3 $D/tool.sh "$k-colbytes.log" "${k}B" colbytes.py $2 "$D/out/ymxr/$1.ymxr"; }
one "I need rest" 10753 0
one "Deeper - DDrums" 9985 0
one "En Route - Flashback" 11137 0
one "En Route - The players" 11137 0
one "Dopaminehufter" 9955 1
echo colbytes done
