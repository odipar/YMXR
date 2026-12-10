#!/bin/sh
# The spot checks of pass 3e, -ticked, each run's lines past the notes of
# pass 3b into logs/$1; $2 the group, all where unset.
S=/private/tmp/claude-504/s/030295990810/scratchpad
export TMPDIR=$S/s3e/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $TMPDIR
cd $S/s3e/rig/68k/test/emu
T=$S/s3-design/tunes
U=$S/s3b/tunes
V=$S/s3d/tunes
K=$S/s3e/rig/doc/conformance/tunes
Y=$S/s3e/rig/ym/test
run() { # the title, then the rig's arguments
  t="$1"; shift
  case " ${ONLY:-all} " in *" all "*|*" $G "*) ;; *) return ;; esac
  echo "== $t"
  python3 test_ymxr.py "$@" 2>&1 | grep -v "^the run's files\|left to pass 3b$" | cut -c1-1200
}
{
G=map; run "fixtures, V1 to V3 -map 120" -map -ticked -frames120 $T/map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr $T/map-a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr $U/map-v1-remap-after-the-halt.ymxr $U/map-v2-select-alone-on-the-halted-timer.ymxr $U/map-v3-count-change-while-the-source-plays.ymxr
G=map; run "V4 to V8 -map 120" -map -ticked -frames120 $V/map-v4-stop-then-a-select-alone.ymxr $V/map-v5-stop-then-a-start-at-the-kept-place.ymxr $V/map-v6-stop-and-count-then-a-select.ymxr $V/map-v7-stop-then-a-place-reset-and-select.ymxr $V/map-v8-reset-on-the-running-timer-then-a-kept-start.ymxr
G=plain; run "V9, gap, counted, sync-starts 120" -ticked -frames120 $V/v9-four-timers-with-a-select-while-the-marked-source-plays.ymxr $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr $K/counted.ymxr $K/sync-starts.ymxr
G=plain; run "gap, V9 -abs 120" -ticked -abs -frames120 $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr $V/v9-four-timers-with-a-select-while-the-marked-source-plays.ymxr
G=plain; run "four-timers 40 -abs" -ticked -abs -frames40 $K/four-timers.ymxr
G=long; run "preempt 400" -ticked -frames400 $K/preempt.ymxr
G=long; run "Turrican 240" -ticked -frames240 "$Y/Turrican - world 4-3.ym"
G=long; run "Dopaminehufter -map -abs 600" -map -abs -ticked -frames600 $HOME/git/YMXR-473/ym/rhyme/Dopaminehufter.ymxs
for r in 60 200 25 70; do
  G=rates; run "rate$r four-timers, gap 120" -ticked -frames120 $U/rate$r-four-timers.ymxr $U/rate$r-gap.ymxr
  G=rates; run "rate$r four-timers, gap 120 -abs" -ticked -abs -frames120 $U/rate$r-four-timers.ymxr $U/rate$r-gap.ymxr
done
G=length; run "-length49100.24 gap 120" -ticked -length49100.24 -frames120 $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr
G=length; run "-length49643.52 gap 120 (L0 + 1%)" -ticked -length49643.52 -frames120 $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr
G=length; run "-length49100.24 four-timers 40 (a 60 Hz tune)" -ticked -length49100.24 -frames40 $K/four-timers.ymxr
G=length; run "-length41369.6 four-timers 40 (L0 + 1%)" -ticked -length41369.6 -frames40 $K/four-timers.ymxr
G=length; run "-length49100.24 V2, fixtures -map 120" -map -ticked -length49100.24 -frames120 $U/map-v2-select-alone-on-the-halted-timer.ymxr $T/map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr $T/map-a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr
G=length; run "-length49643.52 V2, fixtures -map 120 (L0 + 1%)" -map -ticked -length49643.52 -frames120 $U/map-v2-select-alone-on-the-halted-timer.ymxr $T/map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr $T/map-a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr
G=length; run "-length54067.2 V2, fixtures -map 120 (L0 + 10%, past tau: tracking)" -map -ticked -length54067.2 -frames120 $U/map-v2-select-alone-on-the-halted-timer.ymxr $T/map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr $T/map-a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr
} > $S/s3e/logs/$1 2>&1
