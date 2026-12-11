#!/bin/sh
# snap.sh NAME: a copy of the tree's 68k and doc folders under $C/NAME, the
# rest linked, for a run while the tree changes.
C=/private/tmp/claude-504/s/030295990810/scratchpad/s4cost
rm -rf $C/$1; mkdir -p $C/$1
cp -R $C/tree/68k $C/tree/doc $C/$1/
for d in bin target src; do ln -s $C/tree/$d $C/$1/$d; done
