#!/bin/sh
# The tunes the pass bounds, each -ticked over its frames, $1 the log's
# name, A the core's flag ("-abs" or empty for PCREL).
S=/private/tmp/claude-504/s/030295990810/scratchpad
export TMPDIR=$S/s3d/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $TMPDIR
cd $S/s3d/rig/68k/test/emu
K=$S/s3d/rig/doc/conformance/tunes
Y=$S/s3d/rig/ym/test
T=$S/s3-design/tunes
U=$S/s3b/tunes
one() { # frames flags name path
  echo "== $3 $1 $2 $A"
  python3 test_ymxr.py -ticked $A $2 -frames$1 "$4" 2>&1 | grep -v "^the run's files"
}
{
one 40 "" four-timers $K/four-timers.ymxr
one 400 "" preempt $K/preempt.ymxr
one 240 "" Turrican "$Y/Turrican - world 4-3.ym"
one 120 "" counted $K/counted.ymxr
one 120 "" sync-starts $K/sync-starts.ymxr
one 120 "" gap $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr
one 120 -map V2 $U/map-v2-select-alone-on-the-halted-timer.ymxr
one 120 -map V3 $U/map-v3-count-change-while-the-source-plays.ymxr
one 120 -map fixture1 $T/map-a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr
one 120 -map fixture2 $T/map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr
} > $S/s3d/logs/$1 2>&1
