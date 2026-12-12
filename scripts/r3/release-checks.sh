#!/bin/sh
# The checks of .github/workflows/test.yml (tools.md 19.2) on this machine,
# one after another, then release/publish.sh into r3/dist. Each check
# writes r3/logs/rel-NAME.log and a line of r3/logs/rel-summary.txt.
#   release-checks.sh [NAME ...]   # the checks named, or all
T=/Users/rapido/git/YMXR-473-main-s3
L=/Users/rapido/git/YMXR-473-work/r3/logs
export DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX YMXS_REPO=$HOME/git/YMXS
export SDL_VIDEODRIVER=dummy SDL_AUDIODRIVER=dummy
cd "$T" || exit 1
step() {
    name=$1; shift
    if [ -n "$ONLY" ] && ! echo " $ONLY " | grep -q " $name "; then return; fi
    start=$(date +%s)
    "$@" > "$L/rel-$name.log" 2>&1 < /dev/null
    code=$?
    echo "exit $code, $(( $(date +%s) - start )) s" >> "$L/rel-$name.log"
    echo "$name: exit $code, $(( $(date +%s) - start )) s" >> "$L/rel-summary.txt"
}
rig() { python3 68k/test/emu/test_ymxr.py "$@"; }
ONLY="$*"
echo "release checks $(date '+%Y-%m-%d %H:%M:%S')" >> "$L/rel-summary.txt"
step suite bin/suite '-Dtest=!RigCallsTest'
step stub rig -stub
step hatari rig -hatari
step clock rig -clock
step mixed-clock rig -mixed-clock
step cost rig -cost
step xpatch rig -xpatch
step refill rig -refill
step cycles-abs rig -cycles -abs
step cycles-map rig -cycles -map
step ring rig -ring
step rig-none bin/suite -Dtest=RigCallsTest -Drig.shard=none -Drig.parallel=2
step rig-cores bin/suite '-Dtest=RigCallsTest#theRigPlaysTheBuiltTunesOnEveryCore' -Drig.parallel=2
step rig-linked bin/suite '-Dtest=RigCallsTest#theRigPlaysOnLinkedPlayersOfEverySetOfSwitches' -Drig.parallel=2
step rig-generated bin/suite '-Dtest=RigCallsTest#theRigPlaysGeneratedTunesOnLinkedPlayersOfEverySetOfSwitches' -Drig.parallel=2
step publish env OUT=/Users/rapido/git/YMXR-473-work/r3/dist release/publish.sh 0.38.0
echo "release checks end $(date '+%Y-%m-%d %H:%M:%S')" >> "$L/rel-summary.txt"
