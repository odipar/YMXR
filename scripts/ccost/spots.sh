#!/bin/sh
# -ticked spot checks on $1 (base or tree), into logs/s-$1-<group>.log;
# $2 the group: fix, lk, songs, deeper, sq.
S=/private/tmp/claude-504/s/030295990810/scratchpad
D=$S/ccost
export TREE=${TREE:-$D/tree}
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
s2d)
  Z=$S/s2dimpl/tunes
  F=$S/s2cd-design/tunes
  for a in "" -abs; do
    run "square-sync -map -ticked $a" -map -ticked $a $Z/square-sync.ymxr
  done
  for m in -advance -ticked; do
    for a in "" -abs; do
      run "sync -map $m $a 300" -map $m $a -frames300 $K/sync-heads.ymxr $K/sync-targets.ymxr $F/sync-copies-nodefer.ymxr $F/sync-start-copies-nodefer.ymxr $K/sync-even.ymxr $K/sync-starts.ymxr
    done
  done
  for a in "" -abs; do
    run "-advance largest, copies $a" -map -advance $a $Z/square-sync.ymxr $K/copy-from-frame.ymxr $K/sync-copies.ymxr $K/sync-start-copies.ymxr $F/copy-copy-from-frame-on-a-register-of-each-ki.ymxr $F/copy-copy-from-frame-on-targets-of-two-and-th.ymxr $F/copy-copy-from-frame-beside-a-mapped-source-i.ymxr $F/copy-copy-from-frame-through-transformations--nodefer.ymxr $F/sync-copies-nodefer.ymxr $F/sync-start-copies-nodefer.ymxr
  done
  ;;
s2dsp)
  W=$TREE/ym
  run "sync-starts, sync-even 120" -ticked -frames120 $K/sync-starts.ymxr $K/sync-even.ymxr
  run "sync-starts, sync-even -abs 120" -ticked -abs -frames120 $K/sync-starts.ymxr $K/sync-even.ymxr
  run "preempt 400" -ticked -frames400 $K/preempt.ymxr
  run "Turrican 240 -abs" -ticked -abs -frames240 "$W/test/Turrican - world 4-3.ym"
  run "Dopaminehufter ymxs -map -abs 600" -map -abs -ticked -frames600 $W/rhyme/Dopaminehufter.ymxs
  for r in 60 200 25 70; do
    run "rate$r four-timers, gap 120" -ticked -frames120 $U/rate$r-four-timers.ymxr $U/rate$r-gap.ymxr
    run "rate$r four-timers, gap 120 -abs" -ticked -abs -frames120 $U/rate$r-four-timers.ymxr $U/rate$r-gap.ymxr
  done
  run "-length49100.24 gap, V9 120" -ticked -length49100.24 -frames120 $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr $V/v9-four-timers-with-a-select-while-the-marked-source-plays.ymxr
  run "-length49643.52 gap 120" -ticked -length49643.52 -frames120 $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr
  run "-length49100.24 four-timers 40" -ticked -length49100.24 -frames40 $K/four-timers.ymxr
  run "-length41369.6 four-timers 40 -abs" -ticked -abs -length41369.6 -frames40 $K/four-timers.ymxr
  run "-length49100.24 V3, V1, F2 -map 120" -map -ticked -length49100.24 -frames120 $U/map-v3-count-change-while-the-source-plays.ymxr $U/map-v1-remap-after-the-halt.ymxr $T/map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr
  run "-length49100.24 Dopaminehufter -map -abs 300" -map -abs -ticked -length49100.24 -frames300 $W/rhyme/Dopaminehufter.ymxs
  ;;
cuts)
  F=$S/s2cd-design/tunes
  C="$(ls $F/cut-*.ymxr $F/cuts-nodefer.ymxr $K/cut*.ymxr 2>/dev/null | tr '\n' ' ')"
  P="$K/copy-from-frame.ymxr $F/copy-copy-from-frame-on-a-register-of-each-ki.ymxr $F/copy-copy-from-frame-on-targets-of-two-and-th.ymxr $F/copy-copy-from-frame-beside-a-mapped-source-i.ymxr $F/copy-copy-from-frame-replaced-and-replacing-a-nodefer.ymxr $F/copy-copy-from-frame-through-transformations--nodefer.ymxr"
  for a in "" -abs; do
    run "cuts -map -ticked $a 120" -map -ticked $a -frames120 $C
    run "copies -map -ticked $a 60" -map -ticked $a -frames60 $P
  done
  ;;
esac
} > $D/logs/s-$1-$2.log 2>&1
