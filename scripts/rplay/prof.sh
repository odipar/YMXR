#!/bin/sh
# The profile of a tune on the copy: prof.sh <frames> <tune> (MAP, ABS, TOP, DIFF in the environment)
S=/private/tmp/claude-504/s/030295990810/scratchpad
export TREE=$S/rplay MAP=${MAP:-1}
python3 $S/rplay-tools/rprof.py "$@"
