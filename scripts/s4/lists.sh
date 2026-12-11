#!/bin/sh
# lists.sh kit|fix|hard: one path a line
S=/private/tmp/claude-504/s/030295990810/scratchpad
K=/private/tmp/claude-504/s/030295990810/scratchpad/s4/tree/doc/conformance/tunes
case "$1" in
kit) ls $K/*.ymxr | grep -v wrong-version ;;
fix) ls /private/tmp/claude-504/s/030295990810/scratchpad/s4-design/fix/*.ymxr ;;
hard)
echo $S/audible/tunes/a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr
echo $S/audible/tunes/starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr
echo $S/s3b/tunes/map-v2-select-alone-on-the-halted-timer.ymxr
for v in v4-stop-then-a-select-alone v5-stop-then-a-start-at-the-kept-place v6-stop-and-count-then-a-select v8-reset-on-the-running-timer-then-a-kept-start; do echo $S/s3d/tunes/map-$v.ymxr; done
echo $S/sched/keep/schedule/testdata/tunes/crafted-gapped.ymxr
echo $S/sched/keep/schedule/testdata/tunes/crafted-drifting.ymxr
ls $S/s2c/tunes2/*.ymxr 2>/dev/null ;;
esac
