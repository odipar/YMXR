#!/bin/sh
# The merged worktree (stage 4 with the lookup and the cost study):
# deferred, cut and refollow tunes, -ticked and -advance, PCREL and -abs.
S=/private/tmp/claude-504/s/030295990810/scratchpad
M=/private/tmp/claude-504/s/030295990810/scratchpad/s4fix/mchk
R="sh /private/tmp/claude-504/s/030295990810/scratchpad/s4fix/rig.sh"
K=$HOME/git/YMXR-473/doc/conformance/tunes
FIX="$S/s4impl/fix/*.ymxr $K/deferred.ymxr"
KIT="$K/cuts.ymxr $K/mapped.ymxr $K/sync.ymxr $K/sync-copies.ymxr $K/sync-start-copies.ymxr $K/sync-volume.ymxr $S/s4b/cuts/*.ymxr"
CUT="$S/s2c/tunes/*.ymxr $S/s2c/tunes2/x1.ymxr $S/s2c/tunes2/x2.ymxr $S/s4impl/tunes3/*.ymxr"
for r in -ticked -advance; do for a in "" -abs; do
  $R $r $a $FIX > $M/logs/fix$r$a.log 2>&1 &
  $R -map $r $a $FIX > $M/logs/fixmap$r$a.log 2>&1 &
  $R -map $r $a $KIT > $M/logs/kit$r$a.log 2>&1 &
  wait
  $R -map $r $a $CUT > $M/logs/cut$r$a.log 2>&1 &
  wait
done; done
for f in $M/logs/*.log; do echo "== $(basename $f)"; grep -v "left out:" $f | cut -c1-220 | tail -2; done > $M/summary.txt
