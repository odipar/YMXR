#!/bin/sh
# pairs.sh: for each two of the four patches, the hunks of the second
# that fail on base with the first applied, in mem/tmp/merge.
M=/Users/rapido/git/YMXR-473-work/mem
cd $M
fix() { sed 's#^--- base/#--- a/#; s#^+++ tree-[a-z]*/#+++ b/#' $M/$1.patch; }
for pair in "core bound" "core packed" "core wsone" "bound packed" "bound wsone" "packed wsone"; do
  set -- $pair
  rm -rf $M/tmp/merge/m; mkdir -p $M/tmp/merge/m
  rsync -a --exclude=target base/68k $M/tmp/merge/m/
  cd $M/tmp/merge/m
  fix $1 | patch -p1 -s
  n=$(fix $2 | patch -p1 --dry-run 2>&1 | grep -c "FAILED\|fuzz\|failed")
  echo "$1 then $2: $n failing or fuzzed hunks"
  fix $2 | patch -p1 --dry-run 2>&1 | grep "FAILED\|fuzz\|failed" | sed 's/^/  /'
  cd $M
done
