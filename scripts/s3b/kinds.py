"""The kinds of rows on each effect of a tune, the first n rows: usage kinds.py tune n (MAP=1)."""
import sys, collections
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3b/tools')
from common import *
file, bound, tune = info(sys.argv[1])
n = int(sys.argv[2])
for e in range(4):
    if not tune.effects & 1 << e:
        continue
    k = collections.Counter()
    for f in range(min(n, tune.R)):
        row = tune.rows[f]
        c = 14 + 4 * e
        tg, src, ctl, cnt = row[c:c + 4]
        if src & 0x80:
            m = src & 0x7F
            if m == 0:
                k['stop' + (' ctl' if ctl & 0x80 else '') + (' cnt' if cnt else '')] += 1
            else:
                s = tune.sources[m]
                once = s[2] == s[1]
                k['start %s ctl %s' % ('once' if once else 'loop', '%02X' % (ctl & 0xE0) if ctl & 0x80 else 'unset')] += 1
        elif ctl & 0x80:
            k['control %02X%s' % (ctl & 0xE0, ' cnt' if cnt else '')] += 1
        elif cnt:
            k['count'] += 1
        elif tg & 0x80:
            k['target'] += 1
    print('effect', e, dict(k))
