#!/bin/sh
# The split margins of the tunes the pass bounds: $1 the output file.
S=/private/tmp/claude-504/s/030295990810/scratchpad
export TMPDIR=$S/s3b/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $TMPDIR
cd $S/s3b/tools
K=$S/s3b/rig/doc/conformance/tunes
Y=$S/s3b/rig/ym/test
{
echo "== four-timers -abs 40"; F=398 ABS=1 python3 split1.py 40 $K/four-timers.ymxr
echo "== preempt -abs 400"; F=398 ABS=1 python3 split1.py 400 $K/preempt.ymxr
echo "== Turrican -abs 240"; F=398 ABS=1 python3 split1.py 240 "$Y/Turrican - world 4-3.ym"
echo "== turrican.ymxr -abs 240"; F=398 ABS=1 python3 split1.py 240 $K/turrican.ymxr
} > $S/s3b/logs/$1 2>&1
