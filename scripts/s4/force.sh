#!/bin/sh
# force.sh: forcecmp.py with the current following (STRICT=1) and the four rules
D=/private/tmp/claude-504/s/030295990810/scratchpad/s4
S=/private/tmp/claude-504/s/030295990810/scratchpad
K=$D/tree/doc/conformance/tunes
export TMPDIR=$D/tmp YMXR_JVM_FLAGS=-Djava.io.tmpdir=$D/tmp DTX_REPO=$HOME/git/DTX DTX_WRITE=$HOME/git/DTX/bin/dtx-write
cd $D/dfr
{
for n in cuts deferred sync sync-copies sync-start-copies; do echo $K/$n.ymxr; done
$D/dfr/lists.sh hard
} > $D/out/force-list.txt
tr '\n' '\0' < $D/out/force-list.txt | W=fs STRICT=1 xargs -0 python3 $D/dfr/forcecmp.py 300 > $D/out/force-strict.jsonl 2> $D/out/force-strict.err
tr '\n' '\0' < $D/out/force-list.txt | W=fr xargs -0 python3 $D/dfr/forcecmp.py 300 > $D/out/force-rules.jsonl 2> $D/out/force-rules.err
echo done
