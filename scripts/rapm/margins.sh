#!/bin/sh
# The displacements of copy.S line 290 (ymxr_lwmap from ymxr_wcopy) and of
# cut.S line 1176 (beq.w ymxr_widereset), and their margins, in the
# buffered deferred map cores of f810440 (rapm/before) and the worktree.
M=/private/tmp/claude-504/s/030295990810/scratchpad/rapm
mkdir -p $M/tmp/reach
for tr in before after; do
  T=$M/before; [ $tr = after ] && T=$HOME/git/YMXR-473
  for v in "dm:" "dmcb:-dYMXR_CALLBACKS=1" "dmabs:-dYMXR_PCREL=0" "dmcbabs:-dYMXR_CALLBACKS=1 -dYMXR_PCREL=0"; do
    n=${v%%:*}; d=${v#*:}
    rmac -m68000 -fr "-l*$M/tmp/reach/$tr-$n.lst" -i$T/68k -dYMXR_BUFFERED=1 -dYMXR_MAP=1 -dYMXR_DEFER=1 $d -o $M/tmp/reach/$tr-$n.bin $T/68k/YMXR.S > $M/tmp/reach/$tr-$n.out 2>&1 || echo "$tr $n fails"
    python3 - $M/tmp/reach/$tr-$n.lst $tr $n $(wc -c < $M/tmp/reach/$tr-$n.bin) <<'PY'
import re, sys
L = open(sys.argv[1], errors='replace').read()
def disp(pat):
    m = re.search(r'^\s*(\d+)\s+[0-9A-F]{8}\s+[0-9A-F]{4}([0-9A-F]{4})\s+' + pat, L, re.M)
    v = int(m.group(2), 16)
    v = v - 65536 if v >= 32768 else v
    return v, (32767 - v if v >= 0 else 32768 + v)
a = disp(r'lea\s+ymxr_lwmap\+2-ymxr_wcopy')
b = disp(r'beq\.w\s+ymxr_widereset\s*$')
print(sys.argv[2], sys.argv[3], 'size', sys.argv[4], 'copy.S 290', a, 'cut.S 1176', b)
PY
  done
done
