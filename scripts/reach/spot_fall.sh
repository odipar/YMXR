#!/bin/sh
# fallback_tune under -map -ticked -frames120 with the area right after
# the core: the rig's 256-byte boundary (zz_exp_round.py) and an even
# address (zz_exp_even.py), into $1.
D=/private/tmp/claude-504/s/030295990810/scratchpad/reach
export TMPDIR=$D/tmp/rig2 DTX_REPO=$HOME/git/DTX DTX_WRITE=$HOME/git/DTX/bin/dtx-write
mkdir -p $TMPDIR
cd $D/tree/68k/test/emu
{
echo "== the area after the core, the tune on the next 256-byte boundary"
python3 zz_exp_round.py -map -ticked -frames120 fallbacks 2>&1 | tail -4
echo "== the area after the core, the tune on the next even address + 2"
python3 zz_exp_even.py -map -ticked -frames120 fallbacks 2>&1 | tail -4
} > $1 2>&1
