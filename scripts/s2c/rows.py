"""The effect columns of each row of a tune: per effect target, source,
control, count, and the mapping and cut columns; and its sources and cuts."""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *
file, bound, tune = info(sys.argv[1])
print('rate', tune.rate, 'effects %02X' % tune.effects, 'R', tune.R, 'RR', tune.RR, 'cuts', tune.cuts)
for n, s in enumerate(tune.sources):
    if s:
        print(' source', n, 'R', s[1], 'RR', s[2], 'counted', tune.counted[n], 'cols', len(s[3] or []),
              [c[:20] for c in (s[3] or [])][:1])
for f, r in enumerate(tune.rows):
    cells = []
    for e in range(4):
        if tune.effects & 1 << e:
            c = 14 + 4 * e
            tg, src, ctl, cnt = r[c:c + 4]
            mp = r[tune.mapping_at + e] if tune.mapping_at is not None else 0
            cx = r[tune.cut_at + e] if tune.cut_at is not None else 0
            if tg or src or ctl or cnt or mp or cx:
                cells.append('%d: t%02X s%02X c%02X n%d m%02X x%02X' % (e, tg, src, ctl, cnt, mp, cx))
    print('%3d %s' % (f, ' | '.join(cells)))
