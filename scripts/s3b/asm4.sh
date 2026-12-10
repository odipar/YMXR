#!/bin/sh
# The four buffered builds of the worktree assembled, with their sizes.
S=/private/tmp/claude-504/s/030295990810/scratchpad
cd $HOME/git/YMXR-473/68k
for d in "-dYMXR_BUFFERED=1" "-dYMXR_BUFFERED=1 -dYMXR_MAP=1" "-dYMXR_BUFFERED=1 -dYMXR_PCREL=0" "-dYMXR_BUFFERED=1 -dYMXR_MAP=1 -dYMXR_PCREL=0"; do
  rmac -m68000 -fr -i. $d -o $S/s3b/tmp/x.bin YMXR.S 2>&1 | grep -i "error\|warn" | head -5
  echo "$d $(stat -f %z $S/s3b/tmp/x.bin 2>/dev/null)"
  rm -f $S/s3b/tmp/x.bin
done
