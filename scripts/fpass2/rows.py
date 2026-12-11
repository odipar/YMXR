"""The first rows of a tune's effect columns and its sources. usage:
rows.py TUNE [N]"""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/fpass2/tools')
from common import *
file, bound, tune = info(sys.argv[1])
n = int(sys.argv[2]) if len(sys.argv) > 2 else 8
print("effects %02X R %d RR %d sources %r" % (tune.effects, tune.R, tune.RR,
      [(i, s[1:3]) for i, s in enumerate(tune.sources) if s]))
for f in range(min(n, tune.R)):
    row = tune.rows[f]
    print(f, " ".join("e%d src %02X ctl %02X cnt %3d" % (e, row[t.EFFECT + 4 * e + 1],
          row[t.EFFECT + 4 * e + 2], row[t.EFFECT + 4 * e + 3]) for e in range(4)
          if tune.effects & 1 << e))
