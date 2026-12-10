#!/bin/sh
# The spot checks of the reach design on the tree at $1, into $2.
D=/private/tmp/claude-504/s/030295990810/scratchpad/reach
export TMPDIR=$D/tmp/rig DTX_REPO=$HOME/git/DTX DTX_WRITE=$HOME/git/DTX/bin/dtx-write
mkdir -p $TMPDIR
cd $1/68k/test/emu
F1=a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start
F2=a-place-s-reset-on-a-mapped-square-loop-and-counted-source-three-effects
{
echo "== -map -ticked -frames120, two mapped fixtures and fallback_tune"
python3 test_ymxr.py -map -ticked -frames120 $F1 $F2 fallbacks 2>&1
echo "exit $?"
echo "== -map -split -frames120, one fixture"
python3 test_ymxr.py -map -split -frames120 $F1 2>&1
echo "exit $?"
} > $2 2>&1
