"""A tune's sources and the effect columns of chosen rows: usage rows.py tune [row...]"""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3-design/tools')
from common import *
file, bound, tune = info(sys.argv[1])
print('R %d RR %d rate %d effects %s sync %s' % (tune.R, tune.RR, tune.rate, format(tune.effects, '08b'), tune.syncs))
for n, s in enumerate(tune.sources):
    if s is None:
        continue
    at, r, rr, cols = s
    print('  source %d: R %d RR %d %s cols %d counted %s' % (n, r, rr, 'ONCE' if rr == r else 'loop', len(cols) if cols else 0, tune.counted[n]))
for a in sys.argv[2:]:
    row = tune.rows[int(a)]
    eff = []
    for i in range(4):
        c = 14 + 4 * i
        tg, src, ctl, cnt = row[c:c + 4]
        if tg or src or ctl or cnt:
            eff.append('e%d tgt %02x src %02x ctl %02x cnt %02x' % (i, tg, src, ctl, cnt))
    print('row %s: %s' % (a, '; '.join(eff)))
