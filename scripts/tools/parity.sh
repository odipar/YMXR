#!/bin/sh
# The Java and the Go tools on the same calls: exit, output and standard
# error. Arguments: the input files.
T=/Users/rapido/git/YMXR-473-work/tools
cd $T
while read -r line; do
  for f in "$@"; do
    tree/bin/$line "$f" > tmp/j.out 2> tmp/j.err; je=$?
    tmp/gobin/$line "$f" > tmp/g.out 2> tmp/g.err; ge=$?
    if cmp -s tmp/j.out tmp/g.out && cmp -s tmp/j.err tmp/g.err && [ $je = $ge ]; then
      echo "same $line $(basename "$f") exit $je warnings $(grep -c ': warning:' tmp/j.err)"
    else
      echo "DIFF $line $(basename "$f") $je $ge"; diff tmp/j.err tmp/g.err | head -10
    fi
  done
done
