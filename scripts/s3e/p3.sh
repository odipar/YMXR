#!/bin/sh
# prof3.py on every tune of the pass: $1 the log's name (ABS=1 for -abs).
S=/private/tmp/claude-504/s/030295990810/scratchpad
export TMPDIR=$S/s3e/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
mkdir -p $TMPDIR
cd $S/s3e/tools
K=$S/s3e/rig/doc/conformance/tunes
Y=$S/s3e/rig/ym/test
T=$S/s3-design/tunes
U=$S/s3b/tunes
one() { # frames map name path; ONLY the names to run, all where unset
  case " ${ONLY:-$3} " in *" $3 "*) ;; *) return ;; esac
  echo "== $3 $1"; MAP=$2 python3 prof3.py $1 "$4" 2>&1
}
{
one 40 0 four-timers $K/four-timers.ymxr
one 400 0 preempt $K/preempt.ymxr
one 240 0 Turrican "$Y/Turrican - world 4-3.ym"
one 120 0 counted $K/counted.ymxr
one 120 0 sync-starts $K/sync-starts.ymxr
one 120 0 gap $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr
one 120 1 V2 $U/map-v2-select-alone-on-the-halted-timer.ymxr
one 120 1 V3 $U/map-v3-count-change-while-the-source-plays.ymxr
one 120 1 fixture1 $T/map-a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr
one 120 1 fixture2 $T/map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr
[ "$ABS" = 1 ] && one 600 1 Dopaminehufter $HOME/git/YMXR-473/ym/rhyme/Dopaminehufter.ymxs
} > $S/s3e/logs/$1 2>&1
