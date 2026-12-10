"""A tune's rows that set an effect's columns: usage erows.py tune first last"""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3b/tools')
from common import *
file, bound, tune = info(sys.argv[1])
print('R', tune.R, 'RR', tune.RR, 'rate', tune.rate, 'effects', hex(tune.effects))
for n, s in enumerate(tune.sources):
    if s: print('source', n, 'R', s[1], 'RR', s[2], 'columns', len(s[3]) if s[3] else None,
                'counted', tune.counted[n - 1] if n - 1 < len(tune.counted) else None)
for k in range(int(sys.argv[2]), min(int(sys.argv[3]), tune.R)):
    row = tune.rows[k]
    out = []
    for e in range(4):
        c = 14 + 4*e
        m = row[tune.mapping_at + e] if tune.mapping_at is not None else 0
        if row[c] | row[c+1] | row[c+2] | row[c+3] | (m & 0x80):
            out.append('e%d t%02x s%02x c%02x n%d%s' % (e, row[c], row[c+1], row[c+2], row[c+3], ' m%02x' % m if m & 0x80 else ''))
    if out: print(k, ' | '.join(out))
