#!/bin/sh
# Plain-mode spot checks of the tunes whose rows a timer convention moves:
# $1 names the output file.
S=/private/tmp/claude-504/s/030295990810/scratchpad
export TMPDIR=$S/s3a/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $TMPDIR
cd $S/s3a/tree/68k/test/emu
K=$S/s3a/tree/doc/conformance/tunes
Y=$S/s3a/tree/ym/test
F=$S/s3-design/tunes
{
python3 test_ymxr.py -onlytunes -frames200 $K/four-timers.ymxr $K/counted.ymxr $K/voices.ymxr
python3 test_ymxr.py -onlytunes -frames400 $K/synergy.ymxr
python3 test_ymxr.py -onlytunes -frames120 "$Y/DBA 5.ym" $K/sync-starts.ymxr $K/deferred.ymxr
python3 test_ymxr.py -onlytunes -map -frames120 $F/map-a-place-s-reset-on-a-mapped-square-loop-*.ymxr $F/map-a-marked-source-on-setenvelope-*.ymxr $F/map-counted-sources-of-two-columns-*.ymxr
python3 test_ymxr.py -onlytunes -cycles -frames200 $K/four-timers.ymxr $K/synergy.ymxr
python3 test_ymxr.py -onlyswitches
} > $S/s3a/plain/$1 2>&1
