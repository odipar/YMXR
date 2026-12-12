#!/bin/sh
# The checks and measurements of the release tree that pass 3b can change,
# once pass 3b is merged into ~/git/YMXR-473-r4: one heavy job at a time,
# logs in rpre/logs/TAG-NAME.log and a line each in rpre/logs/TAG-runs.txt.
#
#   rerun.sh measure [TAG]   the binaries rebuilt, their sizes listed and
#                            the two of BINARIES.md 2.1 written; the rig
#                            runs of runs.sh; the rows of -split written
#                            into performance.md, the prose figures written
#                            from the tables, and buffered.md's figures
#                            drawn again
#   rerun.sh check [TAG]     the documents' tests, the -split runs again
#                            (each reads performance.md back and exits 0),
#                            go test, go vet and gofmt, then bin/suite -o
#
# TAG is post by default. Between the two, read TAG-prose.txt: a line
# "by hand" is a sentence whose words the tables no longer bear out, to
# edit before check. TAG-compare.txt lists each figure of the tables that
# moves against the run before pass 3b (performance.md.pre, from
# logs/pre-*.log), and TAG-compare-main.txt against main.
S=/Users/rapido/git/YMXR-473-work/rpre
T=$HOME/git/YMXR-473-r4
L=$S/logs
phase=${1:?measure or check}
tag=${2:-post}
export DTX_WRITE=$HOME/git/DTX/bin/dtx-write DTX_REPO=$HOME/git/DTX YMXS_REPO=$HOME/git/YMXS
mkdir -p $L

step() {
  name=$1; shift
  start=$(date +%s)
  "$@" > $L/$tag-$name.log 2>&1 < /dev/null
  code=$?
  echo "exit $code, $(( $(date +%s) - start )) s" >> $L/$tag-$name.log
  echo "$name: exit $code, $(( $(date +%s) - start )) s" | tee -a $L/$tag-runs.txt
}

case $phase in
measure)
  # 0. The rig reads no name it does not define (notes.md, fix 1).
  python3 $S/tools/undefined.py $T/68k/test/emu/test_ymxr.py
  # 1. The binaries, as the build writes them, and BINARIES.md 2.1.
  step binaries sh -c "cd $T && mvn -q process-classes"
  sh $S/tools/sizes.sh -w > $L/$tag-sizes.txt
  awk 'NF == 4 && $3 != $4' $L/$tag-sizes.txt | sed 's/^/moved since the run before pass 3b: /'
  tail -2 $L/$tag-sizes.txt
  # 2. The rig: -split, -map -split, -defer -map -split, -period4 -split,
  # -ticked -near2048 with and without -map, -map -advance with the slots.
  sh $S/runs.sh $tag
  # 3. The documents: the rows, the prose figures, the figures of
  # buffered.md; the tables against the run before pass 3b.
  cp $T/doc/performance.md $S/tmp/performance.md.$tag-before
  python3 $S/tools/splitdocs.py $T $L/$tag-split.log $L/$tag-splitdm.log \
      $L/$tag-splitq4.log > $L/$tag-splitdocs.txt 2>&1
  python3 $S/tools/prose.py $T $L/$tag-split.log $L/$tag-splitdm.log \
      $L/$tag-splitq4.log > $L/$tag-prose.txt 2>&1
  python3 $S/tools/svgfig.py $T >> $L/$tag-prose.txt 2>&1
  python3 $S/tools/compare.py $S/performance.md.pre $T/doc/performance.md \
      > $L/$tag-compare.txt
  python3 $S/tools/compare.py $S/performance.md.main $T/doc/performance.md \
      > $L/$tag-compare-main.txt
  grep -h "^F: \|^G 2048: the play call\|^-split: \|^G 2048: [0-9]* tunes" \
      $L/$tag-split*.log $L/$tag-near*.log | cut -c1-400
  grep "^slot " $L/$tag-slots.log | sort -u | awk '{n++; s += 5 * $3; g += 5 * $6}
      END {printf "the ring 4 frames ahead with -map: %.0f bytes on average at G 0, %.0f at the tools G, %d tunes\n", s / n, g / n, n}'
  cat $L/$tag-prose.txt
  ;;
check)
  step doctests sh -c "cd $T && mvn -q test -Dtest='BufferedDocTest,BinariesTest,GlossaryTest,HouseStyleTest,ConsistencyTest,SlotTest,TickedTest'"
  sh $S/runs.sh $tag-back split splitdm splitq4
  step gotest sh -c "cd $T/go && go test -count=1 ./... && go vet ./... && test -z \"\$(gofmt -l .)\""
  step suite sh -c "cd $T && bin/suite -o"
  tail -3 $L/$tag-suite.log
  ;;
*)
  echo "rerun.sh: measure or check, and not $phase"; exit 2 ;;
esac
