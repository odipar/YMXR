#!/bin/sh
# -ticked spot checks on $1 (base or tree), into logs/s-$1-<group>.log;
# $2 the group: fix, lk, songs, deeper, sq.
S=/private/tmp/claude-504/s/030295990810/scratchpad
D=$S/fpass
export TREE=$D/$1
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$D/tmp TMPDIR=$D/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
cd $TREE/68k/test/emu
U=$S/s3b/tunes
V=$S/s3d/tunes
T=$S/s3-design/tunes
K=$TREE/doc/conformance/tunes
Y=$S/rhyme/out/ymxr
run() { # the title, then the rig's arguments
  t="$1"; shift
  echo "== $t"
  python3 test_ymxr.py "$@" 2>&1 | grep -v "^the run's files" | cut -c1-2000
}
whole() {
  t="$1"; shift
  echo "== $t"
  python3 $D/tools/rigwhole.py "$@" 2>&1 | grep -v "^the run's files" | cut -c1-2000
}
MAPS="$U/map-v1-remap-after-the-halt.ymxr $U/map-v2-select-alone-on-the-halted-timer.ymxr $U/map-v3-count-change-while-the-source-plays.ymxr $V/map-v4-stop-then-a-select-alone.ymxr $V/map-v5-stop-then-a-start-at-the-kept-place.ymxr $V/map-v6-stop-and-count-then-a-select.ymxr $V/map-v7-stop-then-a-place-reset-and-select.ymxr $V/map-v8-reset-on-the-running-timer-then-a-kept-start.ymxr"
PLAIN="$V/v9-four-timers-with-a-select-while-the-marked-source-plays.ymxr $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr $K/counted.ymxr"
LK="$T/map-a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr $T/map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr"
{
case $2 in
fix)
  run "V1 to V8 -map 120" -map -ticked -frames120 $MAPS
  run "V1 to V8 -map -abs 120" -map -abs -ticked -frames120 $MAPS
  run "V9, gap, counted 120" -ticked -frames120 $PLAIN
  run "V9, gap, counted -abs 120" -ticked -abs -frames120 $PLAIN
  run "four-timers 40" -ticked -frames40 $K/four-timers.ymxr
  run "four-timers 40 -abs" -ticked -abs -frames40 $K/four-timers.ymxr
  ;;
lk)
  run "F1, F2 -map 120" -map -ticked -frames120 $LK
  run "F1, F2 -map -abs 120" -map -abs -ticked -frames120 $LK
  run "-length54067.2 V2, V3, F1, F2 -map 120" -map -ticked -length54067.2 -frames120 $U/map-v2-select-alone-on-the-halted-timer.ymxr $U/map-v3-count-change-while-the-source-plays.ymxr $LK
  run "-length49100.24 V3, V8, gap, F2 -map 120" -map -ticked -length49100.24 -frames120 $U/map-v3-count-change-while-the-source-plays.ymxr $V/map-v8-reset-on-the-running-timer-then-a-kept-start.ymxr $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr $T/map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr
  ;;
songs)
  for n in "A New Sound" "I need rest"; do
    run "$n" -ticked "$Y/$n.ymxr"
    run "$n -abs" -ticked -abs "$Y/$n.ymxr"
  done
  for n in "En Route - Flashback" "En Route - The players"; do
    run "$n -abs" -ticked -abs "$Y/$n.ymxr"
  done
  run "Dopaminehufter -map -abs" -map -abs -ticked $Y/Dopaminehufter.ymxr
  ;;
deeper)
  whole "Deeper - DDrums 9984 -abs" -ticked -abs -frames9984 "$Y/Deeper - DDrums.ymxr"
  whole "Deeper - DDrums 9984" -ticked -frames9984 "$Y/Deeper - DDrums.ymxr"
  ;;
sq)
  Q="$K/claims.ymxr $K/preempt.ymxr $K/synergy.ymxr"
  M=$T/map-squares-and-a-loop-started-through-a-new-mapping-with-placereset-clear.ymxr
  run "claims, preempt, synergy 400" -ticked -frames400 $Q
  run "claims, preempt, synergy 400 -abs" -ticked -abs -frames400 $Q
  run "claims, preempt, synergy, squares through a mapping -map 400" -map -ticked -frames400 $Q $M
  run "claims, preempt, synergy, squares through a mapping -map -abs 400" -map -abs -ticked -frames400 $Q $M
  ;;
esac
} > $D/logs/s-$1-$2.log 2>&1
