#!/bin/sh
S=/private/tmp/claude-504/s/030295990810/scratchpad
export DTX_WRITE=$HOME/git/DTX/bin/dtx-write
export TMPDIR=$S/rigtmp
mkdir -p $TMPDIR
cd $HOME/git/YMXR-473/68k/test/emu
for b in pc abs; do
    flag=""; [ $b = abs ] && flag=-abs
    echo "== -split $flag" > $S/e-split-$b.log
    python3 test_ymxr.py -split $flag >> $S/e-split-$b.log 2>&1
    echo "exit $?" >> $S/e-split-$b.log
done
rm -rf $TMPDIR
echo done
