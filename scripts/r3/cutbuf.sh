#!/bin/sh
# Pieces.cut of each of the 32 buffered cores of TREE, one after another:
# the step of the Maven build that cuts a core's table, without its stop
# at the first failure. TREE needs its classes, from mvn compile or a run
# of mvn test that reached the binaries step. A line a core, then the exit
# and the seconds; the log is r3/logs/cut-buf-NAME.log, NAME the tree's
# folder.
#   cutbuf.sh TREE
T=${1:?cutbuf.sh TREE}
R=/Users/rapido/git/YMXR-473-work/r3
J=$(ls "$HOME"/.m2/repository/org/jspecify/jspecify/*/jspecify-*.jar | tail -1)
C=$(mktemp -d "${TMPDIR:-/tmp}/cutbuf.XXXXXX")
log=$R/logs/cut-buf-$(basename "$T").log
javac -cp "$T/target/classes:$J" -d "$C" "$R/cutbuf/org/ymxr/CutAll.java" || exit 2
start=$(date +%s)
java -cp "$C:$T/target/classes:$J" org.ymxr.CutAll "$(command -v "${RMAC:-rmac}")" "$T/68k" \
    > "$log" 2>&1
echo "exit $?, $(( $(date +%s) - start )) s" >> "$log"
rm -r "$C"
cat "$log"
