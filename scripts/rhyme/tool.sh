#!/bin/sh
# One pass 3e tool on one song: $1 the log under out/cost, $2 the work suffix, $3 the tool, then its arguments.
# ABS, MAP, ALL, FRAMES pass through.
D=/private/tmp/claude-504/s/030295990810/scratchpad/rhyme
export TMPDIR=$D/tmp DTX_REPO=$HOME/git/DTX DTX_WRITE=$HOME/git/DTX/bin/dtx-write
mkdir -p $D/out/cost
log=$D/out/cost/$1; W=$2; tool=$3; shift 3
export W
cd $D/tools/s3e
s=$(date +%s)
python3 $tool "$@" > "$log" 2>&1
echo "exit $? after $(( $(date +%s) - s ))s" >> "$log"
