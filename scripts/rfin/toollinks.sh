#!/bin/sh
# toollinks.sh TOOL TUNE...: TOOL (ymxr-sndh) on each tune alone with each
# switch set of a buffered core, a line for each run that fails.
T=$1; shift
O=/Users/rapido/git/YMXR-473-work/rfin/tooltest
for f in "$@"; do
  for flags in "-buffered" "-buffered -perf" "-buffered -abs" "-buffered -perf -abs" "-buffered -callbacks" "-buffered -perf -callbacks" "-buffered -abs -callbacks" "-buffered -perf -abs -callbacks"; do
    $T $flags "$f" > $O/o.sndh 2> $O/e.txt
    c=$?
    [ $c != 0 ] && echo "$(basename "$f") [$flags]: exit $c: $(grep -v '^ ' $O/e.txt | head -1 | cut -c1-100)"
  done
done
exit 0
