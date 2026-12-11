#!/bin/sh
# run.sh: defer.py with the four rules and with the current following (STRICT=1)
D=/private/tmp/claude-504/s/030295990810/scratchpad/s4
export TMPDIR=$D/tmp YMXR_JVM_FLAGS=-Djava.io.tmpdir=$D/tmp DTX_REPO=$HOME/git/DTX DTX_WRITE=$HOME/git/DTX/bin/dtx-write
cd $D/dfr
for l in kit fix hard; do
  $D/dfr/lists.sh $l | tr '\n' '\0' | W=$l xargs -0 python3 $D/dfr/defer.py 0 > $D/out/rules-$l.jsonl 2> $D/out/rules-$l.err
  $D/dfr/lists.sh $l | tr '\n' '\0' | W=$l STRICT=1 xargs -0 python3 $D/dfr/defer.py 0 > $D/out/strict-$l.jsonl 2> $D/out/strict-$l.err
done
echo done
