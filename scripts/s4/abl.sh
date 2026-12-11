#!/bin/sh
# abl.sh: defer2.py on the tunes where the current following answers a read otherwise, by rule set
D=/private/tmp/claude-504/s/030295990810/scratchpad/s4
S=/private/tmp/claude-504/s/030295990810/scratchpad
K=$D/tree/doc/conformance/tunes
export TMPDIR=$D/tmp YMXR_JVM_FLAGS=-Djava.io.tmpdir=$D/tmp DTX_REPO=$HOME/git/DTX DTX_WRITE=$HOME/git/DTX/bin/dtx-write
cd $D/dfr
{
for n in cuts deferred sync sync-copies sync-start-copies; do echo $K/$n.ymxr; done
echo $S/s4-design/fix/a-loop-after-a-loop-the-general-handler-in-both-banks.ymxr
echo $S/s4-design/fix/a-square-after-a-square-both-banks.ymxr
$D/dfr/lists.sh hard | grep -v "v8-\|gapped\|x1"
} > $D/out/abl-list.txt
for r in none 4 14 24 34 124 134 234 123 1234; do
  rr=$r; [ $r = none ] && rr=x
  tr '\n' '\0' < $D/out/abl-list.txt | W=abl RULES=$rr xargs -0 python3 $D/dfr/defer2.py 0 > $D/out/abl-$r.jsonl 2> $D/out/abl-$r.err
done
echo done
