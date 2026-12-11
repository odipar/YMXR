#!/bin/sh
# A snapshot of the tree for runs: snap.sh NAME, into $D/NAME
D=/private/tmp/claude-504/s/030295990810/scratchpad/ccost
rm -rf $D/$1; mkdir -p $D/$1
for d in 68k doc ym bin; do cp -R $D/tree/$d $D/$1/; done
ln -s $D/tree/target $D/$1/target
