#!/bin/sh
# The port against the emulator (validate.py) over the rig's -ticked runs:
# following, the schedule and tracking, at L0 and at host lengths, PC and
# absolute cores. Each run's rig summary and the port's line into
# ../logs/validate.log.
L=/private/tmp/claude-504/s/030295990810/scratchpad/longrun
S=/private/tmp/claude-504/s/030295990810/scratchpad
export TMPDIR=$L/tmp DTX_REPO=$HOME/git/DTX DTX_WRITE=$HOME/git/DTX/bin/dtx-write
mkdir -p $L/logs $TMPDIR
cd $L/tools
K=$L/tree/doc/conformance/tunes
U=$S/s3b/tunes
V=$S/s3d/tunes
T=$S/s3-design/tunes
GAP=$U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr
SCHED="$U/map-v1-remap-after-the-halt.ymxr $U/map-v2-select-alone-on-the-halted-timer.ymxr
 $U/map-v3-count-change-while-the-source-plays.ymxr $V/map-v4-stop-then-a-select-alone.ymxr
 $V/map-v5-stop-then-a-start-at-the-kept-place.ymxr $V/map-v6-stop-and-count-then-a-select.ymxr
 $V/map-v7-stop-then-a-place-reset-and-select.ymxr $V/map-v8-reset-on-the-running-timer-then-a-kept-start.ymxr
 $T/map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr
 $T/map-a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr"
LOG=$L/logs/validate.log
run() {
  t="$1"; shift
  echo "== $t" >> $LOG
  python3 validate.py "$@" 2>&1 | grep "PORT\|tunes, \|Error\|Traceback\|SystemExit\|ticked:" \
    | sed 's/the advance once a frame.*the model of the ticks/... the model of the ticks/' \
    | cut -c1-700 >> $LOG
}
: > $LOG
run "following 50/60 Hz, PC" -ticked -frames200 $K/four-timers.ymxr $K/counted.ymxr $K/plays-once.ymxr $K/preempt.ymxr $GAP $V/v9-four-timers-with-a-select-while-the-marked-source-plays.ymxr
run "following 50/60 Hz, abs" -ticked -abs -frames200 $K/four-timers.ymxr $K/counted.ymxr $K/plays-once.ymxr $GAP
run "following, rates 25 60 70 200" -ticked -frames200 $U/rate25-four-timers.ymxr $U/rate25-gap.ymxr $U/rate60-four-timers.ymxr $U/rate60-gap.ymxr $U/rate70-four-timers.ymxr $U/rate70-gap.ymxr $U/rate200-four-timers.ymxr $U/rate200-gap.ymxr
run "following, rates, abs" -ticked -abs -frames200 $U/rate25-four-timers.ymxr $U/rate70-four-timers.ymxr $U/rate200-gap.ymxr
run "following, -length49100.24" -ticked -length49100.24 -frames200 $K/four-timers.ymxr $K/counted.ymxr $GAP $K/preempt.ymxr
run "following, -length49643.52" -ticked -length49643.52 -frames200 $K/counted.ymxr $GAP $K/plays-once.ymxr
run "following, -length41257.0508 (60 Hz tune on 59.568 Hz)" -ticked -length41257.0508 -frames200 $K/four-timers.ymxr $U/rate60-gap.ymxr
run "schedule, L0" -map -ticked -frames120 $SCHED
run "schedule, -length49100.24" -map -ticked -length49100.24 -frames120 $SCHED
run "schedule, abs, -length48660.48" -map -abs -ticked -length48660.48 -frames120 $SCHED
run "tracking, -length54067.2" -map -ticked -length54067.2 -frames120 $SCHED
run "tracking, -length40960 (whole, LW)" -map -ticked -length40960 -frames120 $SCHED
run "tracking, abs, -length98304 (above a word)" -map -abs -ticked -length98304 -frames120 $SCHED
run "tracking, -length35108.5714 (70 Hz's L0)" -map -ticked -length35108.5714 -frames120 $SCHED
run "Dopaminehufter -map -abs" -map -abs -ticked -frames600 $L/tree/ym/rhyme/Dopaminehufter.ymxs
run "Dopaminehufter -map -abs -length49100.24" -map -abs -ticked -length49100.24 -frames600 $L/tree/ym/rhyme/Dopaminehufter.ymxs
echo done >> $LOG
