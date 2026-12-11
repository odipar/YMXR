#!/bin/sh
# sz.sh "defines"...: the size of YMXR.S of the worktree under each set
D=/private/tmp/claude-504/s/030295990810/scratchpad/s4impl
cd $HOME/git/YMXR-473/68k
for d in "$@"; do
  if rmac -m68000 -fr -i. $d -o $D/asm/sz.bin YMXR.S > $D/asm/sz.log 2>&1; then
    echo "$d: $(stat -f %z $D/asm/sz.bin)"
  else
    echo "$d: FAIL $(grep -m3 -i error $D/asm/sz.log | tr '\n' ' ')"
  fi
done
