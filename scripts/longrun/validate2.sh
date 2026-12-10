#!/bin/sh
# validate.sh's second batch: tracking on every tune (ALL=1, a schedule of
# every effect, at host lengths past tau), WS_SKIP clear in the tunes that
# sync a voice, and the following runs the first batch cut short.
L=/private/tmp/claude-504/s/030295990810/scratchpad/longrun
S=/private/tmp/claude-504/s/030295990810/scratchpad
export TMPDIR=$L/tmp DTX_REPO=$HOME/git/DTX DTX_WRITE=$HOME/git/DTX/bin/dtx-write
cd $L/tools
K=$L/tree/doc/conformance/tunes
U=$S/s3b/tunes
V=$S/s3d/tunes
T=$S/s3-design/tunes
GAP=$U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr
LOG=$L/logs/validate2.log
run() {
  t="$1"; shift
  echo "== $t" >> $LOG
  python3 validate.py "$@" 2>&1 | grep "PORT\|tunes, \|Error\|Traceback\|SystemExit\|ticked:\|advance every" \
    | sed 's/the advance once a frame.*the model of the ticks/... the model of the ticks/' \
    | cut -c1-600 >> $LOG
}
: > $LOG
run "following 50/60 Hz, PC" -ticked -frames200 $K/four-timers.ymxr $K/counted.ymxr $K/preempt.ymxr $GAP $V/v9-four-timers-with-a-select-while-the-marked-source-plays.ymxr $K/sync-starts.ymxr $K/envelope-counted.ymxr
run "following 50/60 Hz, abs" -ticked -abs -frames200 $K/four-timers.ymxr $K/counted.ymxr $GAP $K/preempt.ymxr
run "following, -length49643.52" -ticked -length49643.52 -frames200 $K/counted.ymxr $GAP $K/four-timers.ymxr
run "plays-once, 40 frames" -ticked -frames6 $K/plays-once.ymxr
export ALL=1
run "tracking all, -length54067.2" -ticked -length54067.2 -frames200 $K/four-timers.ymxr $K/counted.ymxr $K/preempt.ymxr $GAP $V/v9-four-timers-with-a-select-while-the-marked-source-plays.ymxr $K/envelope-counted.ymxr
run "tracking all, WS_SKIP clear, -length54067.2" -ticked -length54067.2 -frames200 $K/sync-starts.ymxr $K/sync-start-copies.ymxr
run "tracking all, WS_SKIP clear, -length40960 (LW)" -ticked -length40960 -frames200 $K/sync-starts.ymxr
run "tracking all, -length40960 (LW)" -ticked -length40960 -frames200 $K/four-timers.ymxr $K/counted.ymxr $GAP $U/rate60-gap.ymxr
run "tracking all, abs, -length98304" -ticked -abs -length98304 -frames200 $K/counted.ymxr $GAP $K/preempt.ymxr
run "tracking all, rates, -length44236.8" -ticked -length44236.8 -frames200 $U/rate25-gap.ymxr $U/rate70-four-timers.ymxr $U/rate200-gap.ymxr $U/rate60-four-timers.ymxr
run "tracking all, map, -length54067.2" -map -ticked -length54067.2 -frames120 $U/map-v1-remap-after-the-halt.ymxr $U/map-v2-select-alone-on-the-halted-timer.ymxr $U/map-v3-count-change-while-the-source-plays.ymxr $V/map-v4-stop-then-a-select-alone.ymxr $V/map-v5-stop-then-a-start-at-the-kept-place.ymxr $V/map-v6-stop-and-count-then-a-select.ymxr $V/map-v7-stop-then-a-place-reset-and-select.ymxr $V/map-v8-reset-on-the-running-timer-then-a-kept-start.ymxr $T/map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr $T/map-a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr $T/map-sources-that-play-once-on-seven-lookup-kinds-and-loop-on-five-two-effects.ymxr $T/map-a-place-s-reset-on-a-mapped-square-loop-and-counted-source-three-effects.ymxr
run "tracking all, map abs, -length44236.8" -map -abs -ticked -length44236.8 -frames120 $U/map-v3-count-change-while-the-source-plays.ymxr $V/map-v6-stop-and-count-then-a-select.ymxr $V/map-v8-reset-on-the-running-timer-then-a-kept-start.ymxr $T/map-sources-that-play-once-on-seven-lookup-kinds-one-effect.ymxr
run "tracking all, Dopaminehufter -map -abs -length54067.2" -map -abs -ticked -length54067.2 -frames600 $L/tree/ym/rhyme/Dopaminehufter.ymxs
echo done >> $LOG
