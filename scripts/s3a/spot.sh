#!/bin/sh
# The pass's spot checks of -ticked on the copy: $1 the output file.
S=/private/tmp/claude-504/s/030295990810/scratchpad
export TMPDIR=$S/s3a/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $TMPDIR
cd $S/s3a/tree/68k/test/emu
K=$S/s3a/tree/doc/conformance/tunes
F=$S/s3-design/tunes
{
echo "== sync-starts"
python3 test_ymxr.py -ticked -frames120 $K/sync-starts.ymxr 2>&1 | grep -v "^the run's files"
echo "== mapped fixtures"
python3 test_ymxr.py -map -ticked -frames120 $F/map-a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr $F/map-sources-that-play-once-on-seven-look*.ymxr $F/map-starts-through-a-new-mapping-with-pl*.ymxr 2>&1 | grep -v "^the run's files"
echo "== synergy"
python3 test_ymxr.py -ticked -frames60 $K/synergy.ymxr 2>&1 | grep -v "^the run's files"
} > $S/s3a/plain/$1 2>&1
