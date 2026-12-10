"""The rows of each effect of a tune: usage rowsof.py tune n (MAP=1): frame, effect, target,
source (R, RR), control, count."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3d/tools')
from common import *
file, bound, tune = info(sys.argv[1])
n = int(sys.argv[2])
print('R %d RR %d rate %d effects %x sources %r' % (tune.R, tune.RR, tune.rate, tune.effects,
      [(k, s[1], s[2]) if s else None for k, s in enumerate(tune.sources)]))
for f in range(n):
    if f >= tune.R and tune.R == tune.RR:
        break
    r = f if f < tune.R else tune.RR + (f - tune.R) % (tune.R - tune.RR)
    row = tune.rows[r]
    out = []
    for e in range(4):
        if not tune.effects & 1 << e:
            continue
        c = 14 + 4 * e
        tg, src, ctl, cnt = row[c:c + 4]
        if src & 0x80 or ctl & 0x80 or cnt:
            out.append('e%d src %s ctl %02X cnt %d' % (e, ('%d' % (src & 0x7F)) if src & 0x80 else '-', ctl, cnt))
    if out:
        print(f, r, '; '.join(out))
