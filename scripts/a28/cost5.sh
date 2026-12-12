#!/bin/sh
# cost5.sh: after cost4.sh, base's kit run again, the instructions of
# other timers' ticks inside a wait left out of its instructions.
A=/Users/rapido/git/YMXR-473-work/a28
K=$A/tree/doc/conformance/tunes
L=$A/logs/cost
until [ -f $L/done4 ]; do sleep 20; done
TREE=$A/obase sh $A/rig.sh -defer -map -ticked -near16384 $K/*.ymxr > $L/obase-kitdefmap-near16384d.log 2>&1
echo done > $L/done5
