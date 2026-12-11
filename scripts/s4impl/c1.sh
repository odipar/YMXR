#!/bin/sh
# 2c's runs on the worktree: c1.sh tick|tick14|adv pc|abs, into logs/c1-<run>-<mode>.log
D=/private/tmp/claude-504/s/030295990810/scratchpad/s4impl
S=/private/tmp/claude-504/s/030295990810/scratchpad
A=""; [ "$2" = abs ] && A=-abs
ALL="$(ls $S/s2c/tunes/*.ymxr | tr '\n' ' ') $S/s2c/tunes2/x1.ymxr $S/s2c/tunes2/x2.ymxr"
O14="$(ls $S/s2c/tunes/*.ymxr | grep -v /05- | tr '\n' ' ')"
case $1 in
tick) sh $D/rig.sh -map -ticked $A -frames120 $ALL ;;
tick14) sh $D/rig.sh -map -ticked $A -frames300 $O14 ;;
adv) sh $D/rig.sh -map -advance $A -frames300 $ALL ;;
esac > $D/logs/c1-$1-$2.log 2>&1
