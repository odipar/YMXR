#!/bin/sh
# The margins before (pass 3b's sources, rig0) and after, PCREL and -abs.
S=/private/tmp/claude-504/s/030295990810/scratchpad
cd $S/s3d
TREE=$S/s3d/rig0 ./p3.sh p3-pc0.log
./p3.sh p3-pc1.log
ABS=1 ./p3.sh p3-abs8.log
