#!/bin/sh
# splitkit.sh: -map -split of the kit and -map -split -abs of the two
# songs of ym/rhyme, on base and tree, into logs/{base,tree}-splitkit.log
# and logs/{base,tree}-splitsongs.log.
S=/Users/rapido/git/YMXR-473-work/z2
cd $S
for t in base tree; do
  TREE=$S/$t sh rig.sh -map -split $S/$t/doc/conformance/tunes/*.ymxr > logs/$t-splitkit.log 2>&1
  echo "$t kit done"
done
for t in base tree; do
  TREE=$S/$t sh rig.sh -map -split -abs $S/$t/ym/rhyme/*.ymxs > logs/$t-splitsongs.log 2>&1
  echo "$t songs done"
done
