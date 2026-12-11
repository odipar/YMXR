#!/bin/sh
# Spot checks of the removal of tracking, -ticked, PCREL and -abs, on the
# rig copy TREE (s3f/rig, or s3f/rigb for the tree before): each run's
# lines past the notes of pass 3b into s3f/logs/$1; ONLY the groups to run
# (all where unset).
S=/private/tmp/claude-504/s/030295990810/scratchpad
D=/private/tmp/claude-504/s/030295990810/scratchpad/s2dimpl
R=${TREE:-$HOME/git/YMXR-473}
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$D/tmp TMPDIR=$D/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $TMPDIR $D/logs
cd $R/68k/test/emu
T=$S/s3-design/tunes
U=$S/s3b/tunes
V=$S/s3d/tunes
K=$R/doc/conformance/tunes
Y=$R/ym/test
run() { # the group, the title, then the rig's arguments
  g="$1"; t="$2"; shift 2
  case " ${ONLY:-all} " in *" all "*|*" $g "*) ;; *) return ;; esac
  echo "== $t"
  python3 test_ymxr.py "$@" 2>&1 | grep -v "^the run's files\|left to pass 3b$" | cut -c1-1500
}
F1=$T/map-a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr
F2=$T/map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr
MAPS="$U/map-v1-remap-after-the-halt.ymxr $U/map-v2-select-alone-on-the-halted-timer.ymxr $U/map-v3-count-change-while-the-source-plays.ymxr $V/map-v4-stop-then-a-select-alone.ymxr $V/map-v5-stop-then-a-start-at-the-kept-place.ymxr $V/map-v6-stop-and-count-then-a-select.ymxr $V/map-v7-stop-then-a-place-reset-and-select.ymxr $V/map-v8-reset-on-the-running-timer-then-a-kept-start.ymxr $F2 $F1"
PLAIN="$V/v9-four-timers-with-a-select-while-the-marked-source-plays.ymxr $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr $K/counted.ymxr $K/sync-starts.ymxr $K/sync-even.ymxr"
{
run map "V1 to V8, fixtures -map 120" -map -ticked -frames120 $MAPS
run map "V1 to V8, fixtures -map -abs 120" -map -abs -ticked -frames120 $MAPS
run plain "V9, gap, counted, sync-starts, sync-even 120" -ticked -frames120 $PLAIN
run plain "V9, gap, counted, sync-starts, sync-even -abs 120" -ticked -abs -frames120 $PLAIN
run plain "four-timers 40" -ticked -frames40 $K/four-timers.ymxr
run plain "four-timers 40 -abs" -ticked -abs -frames40 $K/four-timers.ymxr
run long "preempt 400" -ticked -frames400 $K/preempt.ymxr
run long "Turrican 240 -abs" -ticked -abs -frames240 "$Y/Turrican - world 4-3.ym"
run dopa "Dopaminehufter -map -abs 600" -map -abs -ticked -frames600 $R/ym/rhyme/Dopaminehufter.ymxs
for r in 60 200 25 70; do
  run rates "rate$r four-timers, gap 120" -ticked -frames120 $U/rate$r-four-timers.ymxr $U/rate$r-gap.ymxr
  run rates "rate$r four-timers, gap 120 -abs" -ticked -abs -frames120 $U/rate$r-four-timers.ymxr $U/rate$r-gap.ymxr
done
run length "-length49100.24 gap, V9 120" -ticked -length49100.24 -frames120 $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr $V/v9-four-timers-with-a-select-while-the-marked-source-plays.ymxr
run length "-length49643.52 gap 120 (L0 + 1%)" -ticked -length49643.52 -frames120 $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr
run length "-length49100.24 four-timers 40" -ticked -length49100.24 -frames40 $K/four-timers.ymxr
run length "-length41369.6 four-timers 40 -abs" -ticked -abs -length41369.6 -frames40 $K/four-timers.ymxr
run length "-length49100.24 V3, V1, F2 -map 120" -map -ticked -length49100.24 -frames120 $U/map-v3-count-change-while-the-source-plays.ymxr $U/map-v1-remap-after-the-halt.ymxr $F2
run length "-length49643.52 V2, F2, F1 -map 120 (L0 + 1%)" -map -ticked -length49643.52 -frames120 $U/map-v2-select-alone-on-the-halted-timer.ymxr $F2 $F1
run length "-length49100.24 Dopaminehufter -map -abs 300" -map -abs -ticked -length49100.24 -frames300 $R/ym/rhyme/Dopaminehufter.ymxs
for t in map-v2-select-alone-on-the-halted-timer map-v3-count-change-while-the-source-plays; do
  run tau "-length54067.2 $t -map 120 (L0 + 10%, past tau)" -map -ticked -length54067.2 -frames120 $U/$t.ymxr
done
run tau "-length54067.2 F2 -map 120 (L0 + 10%, past tau)" -map -ticked -length54067.2 -frames120 $F2
run tau "-length54067.2 F1 -map 120 (L0 + 10%, past tau)" -map -ticked -length54067.2 -frames120 $F1
} > $D/logs/$1 2>&1
