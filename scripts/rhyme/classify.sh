#!/bin/sh
# The static case of every converted song and of square-sync.
D=/private/tmp/claude-504/s/030295990810/scratchpad/rhyme
export TMPDIR=$D/tmp DTX_REPO=$HOME/git/DTX DTX_WRITE=$HOME/git/DTX/bin/dtx-write
cd $D/tools/survey
W=c python3 classify.py rhyme $D/out/ymxr/*.ymxr $D/tree/ym/square-sync/square-sync.ymxr > $D/out/classify.jsonl 2> $D/out/classify.err
echo "exit $?"
