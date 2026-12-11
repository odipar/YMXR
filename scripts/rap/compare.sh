#!/bin/sh
# Each log of the tag $1 against base's, the counts of the model aside.
R=/private/tmp/claude-504/s/030295990810/scratchpad/rap
cd $R/logs
norm() {
  sed 's/refollows [0-9]* \(resolves of \)\{0,1\}recuts/R/; s/[0-9]* selects\( and [0-9]* selects of a resolve\)\{0,1\} against/S against/; s/[0-9]* reads of a select by the frame code/X reads/' "$1"
}
for b in cut-base-*.log rf-base-*.log df-base-*.log; do
  t=$(echo $b | sed "s/-base-/-$1-/")
  if [ ! -s $t ]; then echo "$t missing"; continue; fi
  norm $b > $R/tmp/cmp-b; norm $t > $R/tmp/cmp-t
  if cmp -s $R/tmp/cmp-b $R/tmp/cmp-t; then echo "$t same but counts"; else echo "$t DIFFER"; fi
done
rm -f $R/tmp/cmp-b $R/tmp/cmp-t
