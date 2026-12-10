#!/bin/sh
# One structure into a tune file: $1 the .ymxs path.
D=/private/tmp/claude-504/s/030295990810/scratchpad/rhyme
export TMPDIR=$D/tmp DTX_REPO=$HOME/git/DTX DTX_WRITE=$HOME/git/DTX/bin/dtx-write
n=$(basename "$1" .ymxs)
s=$(date +%s)
$D/tree/bin/ymxs-to-ymxr < "$1" > "$D/out/ymxr/$n.ymxr" 2> "$D/out/ymxr/$n.err"
echo "$? $(( $(date +%s) - s ))s $n"
