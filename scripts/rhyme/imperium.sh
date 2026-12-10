#!/bin/sh
# Imperium at 88 Hz: -ticked over every row at L0, 28000 and 27800 on both builds, and -split.
D=/private/tmp/claude-504/s/030295990810/scratchpad/rhyme
p="$D/out/ymxr/Imperium.ymxr"
( $D/rigw.sh imp-ticked-abs-L0.log -abs -ticked -frames17688 "$p" ) &
( $D/rigw.sh imp-ticked-abs-28000.log -abs -ticked -length28000 -frames17688 "$p" ) &
( $D/rigw.sh imp-ticked-abs-27800.log -abs -ticked -length27800 -frames17688 "$p" ) &
( $D/rigw.sh imp-ticked-pc-L0.log -ticked -frames17688 "$p" ) &
( $D/rigw.sh imp-ticked-pc-28000.log -ticked -length28000 -frames17688 "$p"; $D/rigw.sh imp-split-abs.log -abs -split -frames17689 "$p" ) &
( $D/rigw.sh imp-ticked-pc-27800.log -ticked -length27800 -frames17688 "$p"; ABS=1 $D/tool.sh imp-prof-follow.log imp prof3.py 17689 "$p" ) &
wait
echo imperium done
