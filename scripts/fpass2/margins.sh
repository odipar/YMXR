#!/bin/sh
# -split margins with prof3.py, the advance every frame: $1 the tree (base
# or tree), $2 the set (fixtures, or one RhYMe song's name), into
# logs/m-$1-<set>.log. -abs for the songs, as the rig's spot checks.
S=/private/tmp/claude-504/s/030295990810/scratchpad
D=$S/fpass2
export YMXR_JVM_FLAGS=-Djava.io.tmpdir=$D/tmp TMPDIR=$D/tmp DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX
export TREE=$D/$1
K=$TREE/doc/conformance/tunes
U=$S/s3b/tunes
V=$S/s3d/tunes
T=$S/s3-design/tunes
Y=$S/rhyme/out/ymxr
k=$(echo "$2" | tr -cd 'A-Za-z')
export WORK=$D/work-m-$1-$k
mkdir -p $WORK
cd $D/tools
one() { # frames map abs name path
  echo "== $4 $1"; TOP=${TOP:-3} MAP=$2 ABS=$3 python3 prof3.py $1 "$5" 2>&1 | grep -v '^model by'
}
{
case "$2" in
fixtures)
  one 40 0 0 four-timers $K/four-timers.ymxr
  one 120 0 0 counted $K/counted.ymxr
  one 120 0 0 gap $U/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr
  one 120 0 0 V9 $V/v9-four-timers-with-a-select-while-the-marked-source-plays.ymxr
  one 120 1 0 V1 $U/map-v1-remap-after-the-halt.ymxr
  one 120 1 0 V2 $U/map-v2-select-alone-on-the-halted-timer.ymxr
  one 120 1 0 V3 $U/map-v3-count-change-while-the-source-plays.ymxr
  one 120 1 0 V4 $V/map-v4-stop-then-a-select-alone.ymxr
  one 120 1 0 V5 $V/map-v5-stop-then-a-start-at-the-kept-place.ymxr
  one 120 1 0 V6 $V/map-v6-stop-and-count-then-a-select.ymxr
  one 120 1 0 V7 $V/map-v7-stop-then-a-place-reset-and-select.ymxr
  one 120 1 0 V8 $V/map-v8-reset-on-the-running-timer-then-a-kept-start.ymxr
  one 120 1 0 F1 $T/map-a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr
  one 120 1 0 F2 $T/map-starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr
  ;;
"A New Sound") one 4097 0 1 "$2" "$Y/$2.ymxr" ;;
"Deeper - DDrums") one 9985 0 1 "$2" "$Y/$2.ymxr" ;;
"En Route - Flashback"|"En Route - The players") one 11137 0 1 "$2" "$Y/$2.ymxr" ;;
"I need rest") one 10753 0 1 "$2" "$Y/$2.ymxr" ;;
Dopaminehufter) one 9955 1 1 "$2" "$Y/$2.ymxr" ;;
esac
} > $D/logs/m-$1-$k.log 2>&1
rm -rf $WORK
