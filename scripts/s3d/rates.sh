#!/bin/sh
# The model at 60, 200, 25 and 70 Hz: each variant -ticked -frames120 on
# the PCREL core and with -abs, a summary line each, into logs/$1.
S=/private/tmp/claude-504/s/030295990810/scratchpad
export TMPDIR=$S/s3d/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $TMPDIR
cd $S/s3d/rig/68k/test/emu
{
for r in 60 200 25 70; do
for n in four-timers gap; do
for a in "" "-abs"; do
echo "== rate$r-$n -ticked $a -frames120"
python3 test_ymxr.py -ticked $a -frames120 $S/s3b/tunes/rate$r-$n.ymxr 2>&1 | grep -v "^the run's files"
done
done
done
} > $S/s3d/logs/$1 2>&1
