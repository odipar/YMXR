#!/bin/sh
# Imperium's 5 places where the cheap model differs, plain against buffered, at three host lengths.
D=/private/tmp/claude-504/s/030295990810/scratchpad/rhyme
export TMPDIR=$D/tmp DTX_REPO=$HOME/git/DTX DTX_WRITE=$HOME/git/DTX/bin/dtx-write
cd $D/tools/s3e
for L in 0 28000 27800; do
  ( W=pc$L python3 placecheck.py $L 17688 "$D/out/ymxr/Imperium.ymxr" 9480:1 9522:1 9565:1 9608:1 11544:2 > $D/out/rig/imp-places-$L.log 2>&1 ) &
done
wait
echo places done
